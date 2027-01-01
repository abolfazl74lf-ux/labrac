package com.example.ui.education

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Generic, secure `.zip` course pack importer for LabRAC Education.
 *
 * Extracts encrypted lesson videos (`.enc`), bilingual WebVTT subtitles (`_en.vtt` / `_fa.vtt`),
 * and optional `manifest.json` metadata into app-private storage (`filesDir/education/courses/<id>/`),
 * protecting against Zip-Slip path traversal and keeping no unencrypted video files on disk.
 */
object CoursePackImporter {

    private val ALLOWED_EXTENSIONS = setOf("enc", "vtt", "json")
    private val LESSON_FILE_REGEX = Regex(
        """(?:^|[_-])lesson[_-]?(\d{1,3})$|^(\d{1,3})(?:[_-].*)?$""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_NUM_REGEX = Regex("""(\d{1,3})$""")
    private val SUBTITLE_LANG_REGEX = Regex(
        """^(.+?)[._-](en|eng|english|fa|fas|per|persian)$""",
        RegexOption.IGNORE_CASE
    )
    private val SUBTITLE_NUM_LANG_REGEX = Regex(
        """(?:lesson[_-]?|^|[_-])(\d{1,3})[._-](en|eng|english|fa|fas|per|persian)$""",
        RegexOption.IGNORE_CASE
    )

    private val gson = Gson()

    private data class CourseManifest(
        val lessons: List<ManifestLesson> = emptyList()
    )

    private data class ManifestLesson(
        val id: String? = null,
        val order: Int? = null,
        val title: String? = null,
        val persianTitle: String? = null,
        val durationLabel: String? = null,
        val videoFileName: String? = null,
        val subtitleEnFileName: String? = null,
        val subtitleFaFileName: String? = null,
        val subtitleFileName: String? = null
    )

    /** Curated bilingual titles for `excel_fundamentals` lessons 01..09. */
    val EXCEL_LESSON_TITLES: Map<Int, Pair<String, String>> = mapOf(
        1 to ("Importing Data" to "وارد کردن دیتا"),
        2 to ("Plotting Charts — Method 1" to "رسم نمودار (روش اول)"),
        3 to ("Plotting Charts — Method 2" to "رسم نمودار (روش دوم)"),
        4 to ("Linear Regression & Fit Chart" to "نمودار برازش خطی"),
        5 to ("Double Y-Axis Chart" to "نمودار دابل وای"),
        6 to ("Comparative Chart" to "نمودار مقایسه‌ای"),
        7 to ("Calculations in Excel" to "محاسبات با اکسل"),
        8 to ("Chart Styling & Formatting" to "تنظیمات ظاهری"),
        9 to ("Exporting High-Quality Output" to "گرفتن خروجی")
    )

    /** Curated English titles for `mahlul_sazi` (`solution_prep`) lessons 01..09. */
    val MAHLUL_SAZI_LESSON_TITLES: Map<Int, String> = mapOf(
        1 to "Preparing Solutions",
        2 to "Solubility",
        3 to "Molarity vs. Molality",
        4 to "Percent Concentration",
        5 to "Normality",
        6 to "Dilution Factor Method",
        7 to "Mixing Parts or Volumes",
        8 to "Serial Dilution & Calculations",
        9 to "Solution Stoichiometry"
    )

    private val RAW_MAHLUL_FALLBACK_REGEX = Regex(
        """^mahlul[\s._-]+lesson[\s._-]*\d{1,3}$""",
        RegexOption.IGNORE_CASE
    )

    private fun coursesRootDir(context: Context): File =
        File(context.applicationContext.filesDir, "education/courses")

    fun resolveCourseDir(context: Context, courseId: String): File =
        File(coursesRootDir(context), sanitizeCourseId(courseId))

    /**
     * Resolves a lesson asset relative path safely inside [pack]'s directory.
     */
    fun resolveCourseFile(pack: InstalledCoursePack, relativePath: String?): File? {
        if (relativePath.isNullOrBlank()) return null
        val root = File(pack.directoryPath)
        val candidate = File(root, relativePath)
        return runCatching {
            val rootCanonical = root.canonicalPath + File.separator
            val candidateCanonical = candidate.canonicalPath
            if (candidateCanonical.startsWith(rootCanonical) && candidate.exists() && candidate.isFile) {
                candidate
            } else {
                null
            }
        }.getOrNull()
    }

    /**
     * Extracts a user-selected `.zip` archive into app-private storage on [Dispatchers.IO].
     *
     * Supports files placed at the ZIP root OR nested inside a subfolder (e.g., `excel/`).
     * Emits human-readable live progress via [onProgress].
     */
    suspend fun importCoursePack(
        context: Context,
        courseId: String,
        sourceUri: Uri,
        onProgress: (currentLesson: Int, totalLessons: Int, message: String) -> Unit = { _, _, _ -> }
    ): Result<InstalledCoursePack> = withContext(Dispatchers.IO) {
        val safeCourseId = sanitizeCourseId(courseId)
        val targetDir = resolveCourseDir(context, safeCourseId)
        val stagingDir = File(coursesRootDir(context), "${safeCourseId}_staging_${System.currentTimeMillis()}")

        runCatching {
            stagingDir.mkdirs()
            onProgress(0, 0, "Inspecting course pack...")

            // Fast header-only pass to know how many `.enc` lessons exist for accurate progress labels.
            val totalEncEstimate = countEncEntries(context, sourceUri)

            val inputStream = context.contentResolver.openInputStream(sourceUri)
                ?: error("Unable to open the selected ZIP file.")

            val stagingCanonical = stagingDir.canonicalPath + File.separator
            var extractedEncCount = 0
            var extractedTotalFiles = 0

            inputStream.use { rawStream ->
                ZipInputStream(BufferedInputStream(rawStream)).use { zip ->
                    var entry = zip.nextEntry
                    val buffer = ByteArray(32 * 1024)
                    while (entry != null) {
                        val rawName = entry.name.replace('\\', '/')
                        val fileName = rawName.substringAfterLast('/')
                        val isHiddenOrMeta = rawName.startsWith("__MACOSX/") ||
                            rawName.contains("/__MACOSX/") ||
                            fileName.startsWith("._")

                        if (!entry.isDirectory && rawName.isNotBlank() && !isHiddenOrMeta) {
                            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            val isManifest = fileName.equals("manifest.json", ignoreCase = true)
                            if (ext in ALLOWED_EXTENSIONS && (ext != "json" || isManifest)) {
                                // Validate strictly against Zip-Slip before creating directories or writing bytes.
                                val outFile = File(stagingDir, rawName)
                                val outCanonical = outFile.canonicalPath
                                if (!outCanonical.startsWith(stagingCanonical)) {
                                    error("Blocked unsafe path in archive: $fileName")
                                }

                                if (ext == "enc") {
                                    extractedEncCount++
                                    val msg = if (totalEncEstimate > 0) {
                                        "Extracting lesson $extractedEncCount of $totalEncEstimate..."
                                    } else {
                                        "Extracting lesson $extractedEncCount..."
                                    }
                                    onProgress(extractedEncCount, totalEncEstimate, msg)
                                }

                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    var read = zip.read(buffer)
                                    while (read > 0) {
                                        fos.write(buffer, 0, read)
                                        read = zip.read(buffer)
                                    }
                                }
                                extractedTotalFiles++
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }

            if (extractedTotalFiles == 0 || extractedEncCount == 0) {
                error("No encrypted lesson videos (.enc) were found inside this ZIP pack.")
            }

            onProgress(extractedEncCount, totalEncEstimate.coerceAtLeast(extractedEncCount), "Indexing lessons & subtitles...")

            val lessons = buildOrderedLessons(safeCourseId, stagingDir)
            if (lessons.isEmpty()) {
                error("No valid lessons could be indexed from this course pack.")
            }

            // Replace existing pack atomically after full extraction succeeds.
            if (targetDir.exists()) {
                targetDir.deleteRecursively()
            }
            targetDir.parentFile?.mkdirs()
            if (!stagingDir.renameTo(targetDir)) {
                stagingDir.copyRecursively(targetDir, overwrite = true)
                stagingDir.deleteRecursively()
            }

            InstalledCoursePack(
                courseId = safeCourseId,
                directoryPath = targetDir.absolutePath,
                lessons = lessons,
                importedAtMs = System.currentTimeMillis()
            )
        }.onFailure {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    /**
     * Deletes the extracted course directory from app-private storage (including any legacy path).
     */
    suspend fun deleteCoursePack(context: Context, courseId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val safeId = sanitizeCourseId(courseId)
            val newDir = resolveCourseDir(context, safeId)
            if (newDir.exists()) newDir.deleteRecursively()
            val legacyDir = File(context.applicationContext.filesDir, "education_packs/$safeId")
            if (legacyDir.exists()) legacyDir.deleteRecursively()
            EncryptedThumbnailExtractor.clearCourseThumbnails(context, safeId)
        }
    }

    /**
     * Attempts to delete the original user-picked ZIP document to reclaim device storage.
     * Returns `true` only if the provider confirmed deletion.
     */
    suspend fun deleteSourceZip(context: Context, zipUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            DocumentsContract.deleteDocument(context.contentResolver, zipUri)
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Validates a candidate ZIP entry path against a root extraction directory (Zip-Slip guard).
     */
    internal fun isSafeZipEntryPath(rootDir: File, entryName: String): Boolean {
        val normalized = entryName.replace('\\', '/')
        if (normalized.isBlank()) return false
        return runCatching {
            val rootCanonical = rootDir.canonicalPath + File.separator
            val outCanonical = File(rootDir, normalized).canonicalPath
            outCanonical.startsWith(rootCanonical)
        }.getOrDefault(false)
    }

    /**
     * Builds numerically sorted [LessonItem] entries from extracted `.enc`, `_en.vtt`, `_fa.vtt`,
     * and optional `manifest.json` files anywhere inside [rootDir].
     */
    internal fun buildOrderedLessons(courseId: String, rootDir: File): List<LessonItem> {
        val allFiles = rootDir.walkTopDown()
            .filter { it.isFile }
            .toList()

        val manifestByOrder = mutableMapOf<Int, ManifestLesson>()
        val manifestByVideoName = mutableMapOf<String, ManifestLesson>()

        val manifestFile = allFiles.firstOrNull { it.name.equals("manifest.json", ignoreCase = true) }
        if (manifestFile != null) {
            val manifest = runCatching {
                gson.fromJson(manifestFile.readText(Charsets.UTF_8), CourseManifest::class.java)
            }.getOrNull()
            manifest?.lessons.orEmpty().forEach { item ->
                item.order?.let { manifestByOrder[it] = item }
                item.videoFileName?.substringAfterLast('/')?.lowercase(Locale.ROOT)?.let {
                    manifestByVideoName[it] = item
                }
            }
        }

        val encFiles = allFiles.filter { it.extension.equals("enc", ignoreCase = true) }
        val vttFiles = allFiles.filter { it.extension.equals("vtt", ignoreCase = true) }

        val indexedPairs = encFiles.mapIndexed { idx, encFile ->
            val extractedNum = extractLessonNumber(encFile.nameWithoutExtension)
            Triple(extractedNum ?: (idx + 1), idx, encFile)
        }.sortedWith(compareBy({ it.first }, { it.third.name.lowercase(Locale.ROOT) }))

        return indexedPairs.mapIndexed { position, (detectedNumber, _, encFile) ->
            val order = if (detectedNumber > 0) detectedNumber else (position + 1)
            val manifestItem = manifestByVideoName[encFile.name.lowercase(Locale.ROOT)]
                ?: manifestByOrder[order]

            val enSub = resolveSubtitle(
                rootDir = rootDir,
                encFile = encFile,
                lessonNumber = order,
                language = "en",
                allFiles = allFiles,
                vttFiles = vttFiles,
                manifestHint = manifestItem?.subtitleEnFileName ?: manifestItem?.subtitleFileName
            )
            val faSub = resolveSubtitle(
                rootDir = rootDir,
                encFile = encFile,
                lessonNumber = order,
                language = "fa",
                allFiles = allFiles,
                vttFiles = vttFiles,
                manifestHint = manifestItem?.subtitleFaFileName
            )

            val curatedTitlePair = resolveCuratedTitle(courseId, encFile.nameWithoutExtension, order)
            val englishTitle = manifestItem?.title
                ?.takeIf { it.isNotBlank() && !(curatedTitlePair != null && isRawMahlulFallbackTitle(it)) }
                ?: curatedTitlePair?.first
                ?: humanizeFallbackTitle(encFile.nameWithoutExtension, order)
            val persianTitle = manifestItem?.persianTitle?.takeIf { it.isNotBlank() }
                ?: curatedTitlePair?.second

            val lessonId = manifestItem?.id?.takeIf { it.isNotBlank() }
                ?: "${courseId}_lesson_${String.format(Locale.US, "%02d", order)}"

            LessonItem(
                id = lessonId,
                order = order,
                title = englishTitle,
                persianTitle = persianTitle,
                durationLabel = manifestItem?.durationLabel.orEmpty(),
                videoFileName = relativeUnixPath(rootDir, encFile),
                subtitleFileName = enSub?.let { relativeUnixPath(rootDir, it) },
                subtitleEnFileName = enSub?.let { relativeUnixPath(rootDir, it) },
                subtitleFaFileName = faSub?.let { relativeUnixPath(rootDir, it) },
                isEncrypted = true
            )
        }
    }

    private fun resolveSubtitle(
        rootDir: File,
        encFile: File,
        lessonNumber: Int,
        language: String,
        allFiles: List<File>,
        vttFiles: List<File>,
        manifestHint: String?
    ): File? {
        if (!manifestHint.isNullOrBlank()) {
            val normalizedHint = manifestHint.trim().replace('\\', '/')
            allFiles.firstOrNull {
                relativeUnixPath(rootDir, it).equals(normalizedHint, ignoreCase = true) ||
                    it.name.equals(normalizedHint.substringAfterLast('/'), ignoreCase = true)
            }?.let { return it }
        }

        val encStem = encFile.nameWithoutExtension.lowercase(Locale.ROOT)
        val langAliases = if (language == "en") setOf("en", "eng", "english") else setOf("fa", "fas", "per", "persian")

        // 1. Exact stem match with language suffix (e.g., excel_lesson_01_en.vtt)
        vttFiles.firstOrNull { vtt ->
            val match = SUBTITLE_LANG_REGEX.matchEntire(vtt.nameWithoutExtension) ?: return@firstOrNull false
            val stem = match.groupValues[1].lowercase(Locale.ROOT)
            val lang = match.groupValues[2].lowercase(Locale.ROOT)
            lang in langAliases && stem == encStem
        }?.let { return it }

        // 2. Match by lesson number and language suffix (e.g., excel_01_en.vtt paired with excel_lesson_01.enc)
        vttFiles.firstOrNull { vtt ->
            val match = SUBTITLE_NUM_LANG_REGEX.find(vtt.nameWithoutExtension) ?: return@firstOrNull false
            val num = match.groupValues[1].toIntOrNull() ?: return@firstOrNull false
            val lang = match.groupValues[2].lowercase(Locale.ROOT)
            lang in langAliases && num == lessonNumber
        }?.let { return it }

        return null
    }

    internal fun resolveCuratedTitle(courseId: String, stem: String, order: Int): Pair<String, String?>? {
        val lowerStem = stem.lowercase(Locale.ROOT)
        val isExcel = courseId.equals("excel_fundamentals", ignoreCase = true) ||
            lowerStem.startsWith("excel")
        if (isExcel) {
            return EXCEL_LESSON_TITLES[order]
        }
        val isMahlulSazi = courseId.equals("mahlul_sazi", ignoreCase = true) ||
            courseId.equals("solution_prep", ignoreCase = true) ||
            lowerStem.startsWith("mahlul")
        if (isMahlulSazi) {
            return MAHLUL_SAZI_LESSON_TITLES[order]?.let { it to null }
        }
        return null
    }

    internal fun isRawMahlulFallbackTitle(title: String): Boolean =
        RAW_MAHLUL_FALLBACK_REGEX.matches(title.trim())

    internal fun extractLessonNumber(stem: String): Int? {
        val cleaned = stem.trim()
        LESSON_FILE_REGEX.find(cleaned)?.let { match ->
            val numStr = match.groupValues[1].ifEmpty { match.groupValues[2] }
            numStr.toIntOrNull()?.let { return it }
        }
        return TRAILING_NUM_REGEX.find(cleaned)?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun humanizeFallbackTitle(stem: String, order: Int): String {
        val stripped = stem
            .replace(Regex("[._-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (stripped.isBlank()) return "Lesson $order"
        return stripped.split(' ').joinToString(" ") { word ->
            word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
        }
    }

    private fun countEncEntries(context: Context, sourceUri: Uri): Int = runCatching {
        context.contentResolver.openInputStream(sourceUri)?.use { raw ->
            ZipInputStream(BufferedInputStream(raw)).use { zip ->
                var count = 0
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.replace('\\', '/')
                    val fileName = name.substringAfterLast('/')
                    if (!entry.isDirectory &&
                        !name.startsWith("__MACOSX/") &&
                        !fileName.startsWith("._") &&
                        fileName.endsWith(".enc", ignoreCase = true)
                    ) {
                        count++
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
                count
            }
        } ?: 0
    }.getOrDefault(0)

    private fun relativeUnixPath(root: File, file: File): String =
        file.relativeTo(root).path.replace(File.separatorChar, '/')

    private fun sanitizeCourseId(courseId: String): String =
        courseId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "course" }
}
