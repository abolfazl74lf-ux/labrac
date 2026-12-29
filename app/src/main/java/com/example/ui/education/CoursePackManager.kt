package com.example.ui.education

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Handles offline `.zip` / `.labrac` course pack extraction, video + English subtitle (`.srt`/`.vtt`)
 * discovery, and timed subtitle cue parsing for local playback.
 */
object CoursePackManager {

    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "m4v")
    private val SUBTITLE_EXTENSIONS = setOf("srt", "vtt")
    private val gson = Gson()

    private data class PackManifest(
        val lessons: List<ManifestLesson> = emptyList()
    )

    private data class ManifestLesson(
        val id: String? = null,
        val order: Int? = null,
        val title: String? = null,
        val durationLabel: String? = null,
        val videoFileName: String? = null,
        val subtitleFileName: String? = null
    )

    private fun packsRootDir(context: Context): File =
        File(context.applicationContext.filesDir, "education_packs")

    fun resolvePackDir(context: Context, courseId: String): File =
        File(packsRootDir(context), sanitizeCourseId(courseId))

    fun resolveLessonFile(pack: InstalledCoursePack, relativePath: String?): File? {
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
     * Extracts a `.zip` or `.labrac` course pack into app-private storage, safely blocking Zip Slip,
     * and discovers video files along with matching English `.srt` / `.vtt` subtitle tracks.
     */
    suspend fun importCoursePack(
        context: Context,
        courseId: String,
        sourceUri: Uri
    ): Result<InstalledCoursePack> = withContext(Dispatchers.IO) {
        val safeCourseId = sanitizeCourseId(courseId)
        val targetDir = resolvePackDir(context, safeCourseId)
        val stagingDir = File(packsRootDir(context), "${safeCourseId}_staging_${System.currentTimeMillis()}")

        runCatching {
            stagingDir.mkdirs()
            val inputStream = context.contentResolver.openInputStream(sourceUri)
                ?: error("Unable to open the selected file.")

            val stagingCanonical = stagingDir.canonicalPath + File.separator
            var extractedEntries = 0

            inputStream.use { rawStream ->
                ZipInputStream(BufferedInputStream(rawStream)).use { zip ->
                    var entry = zip.nextEntry
                    val buffer = ByteArray(16 * 1024)
                    while (entry != null) {
                        val entryName = entry.name
                        if (!entry.isDirectory && entryName.isNotBlank() && !entryName.startsWith("__MACOSX/")) {
                            val outFile = File(stagingDir, entryName)
                            val outCanonical = outFile.canonicalPath
                            if (!outCanonical.startsWith(stagingCanonical)) {
                                error("Course pack contains an unsafe file path.")
                            }
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                var read = zip.read(buffer)
                                while (read > 0) {
                                    fos.write(buffer, 0, read)
                                    read = zip.read(buffer)
                                }
                            }
                            extractedEntries++
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }

            if (extractedEntries == 0) {
                error("Selected archive is empty or not a valid ZIP/.labrac course pack.")
            }

            val discoveredLessons = discoverLessons(safeCourseId, stagingDir, readDuration = { file ->
                extractDurationLabel(file)
            })
            if (discoveredLessons.isEmpty()) {
                error("No playable lesson videos (.mp4, .mkv, .webm, .mov) were found inside this pack.")
            }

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
                lessons = discoveredLessons,
                importedAtMs = System.currentTimeMillis()
            )
        }.onFailure {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    suspend fun deleteCoursePack(context: Context, courseId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val dir = resolvePackDir(context, courseId)
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
    }

    /**
     * Discovers lessons inside an extracted directory from an optional `manifest.json`,
     * or by scanning video files and pairing matching `.srt` / `.vtt` subtitle files.
     */
    internal fun discoverLessons(
        courseId: String,
        rootDir: File,
        readDuration: (File) -> String = { "" }
    ): List<LessonItem> {
        val allFiles = rootDir.walkTopDown()
            .filter { it.isFile }
            .toList()

        val manifestFile = allFiles.firstOrNull { it.name.equals("manifest.json", ignoreCase = true) }
        if (manifestFile != null) {
            val manifest = runCatching {
                gson.fromJson(manifestFile.readText(Charsets.UTF_8), PackManifest::class.java)
            }.getOrNull()
            if (manifest != null && manifest.lessons.isNotEmpty()) {
                val mapped = manifest.lessons.mapIndexedNotNull { idx, item ->
                    val videoName = item.videoFileName?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
                    val videoFile = allFiles.firstOrNull {
                        relativeUnixPath(rootDir, it).equals(videoName.replace('\\', '/'), ignoreCase = true) ||
                            it.name.equals(videoName.substringAfterLast('/'), ignoreCase = true)
                    } ?: return@mapIndexedNotNull null

                    val subtitleFile = item.subtitleFileName?.trim()?.takeIf { it.isNotEmpty() }?.let { subName ->
                        allFiles.firstOrNull {
                            relativeUnixPath(rootDir, it).equals(subName.replace('\\', '/'), ignoreCase = true) ||
                                it.name.equals(subName.substringAfterLast('/'), ignoreCase = true)
                        }
                    } ?: findMatchingSubtitleFile(videoFile, allFiles)

                    val order = item.order ?: (idx + 1)
                    val videoRel = relativeUnixPath(rootDir, videoFile)
                    val subRel = subtitleFile?.let { relativeUnixPath(rootDir, it) }
                    LessonItem(
                        id = item.id?.takeIf { it.isNotBlank() } ?: "${courseId}_lesson_$order",
                        order = order,
                        title = item.title?.takeIf { it.isNotBlank() } ?: humanizeFileName(videoFile.nameWithoutExtension),
                        durationLabel = item.durationLabel?.takeIf { it.isNotBlank() } ?: readDuration(videoFile),
                        videoFileName = videoRel,
                        subtitleFileName = subRel
                    )
                }.sortedBy { it.order }

                if (mapped.isNotEmpty()) return mapped
            }
        }

        val videoFiles = allFiles
            .filter { it.extension.lowercase(Locale.ROOT) in VIDEO_EXTENSIONS }
            .sortedWith(compareBy({ naturalSortKey(it.name) }, { it.name.lowercase(Locale.ROOT) }))

        return videoFiles.mapIndexed { idx, videoFile ->
            val order = idx + 1
            val subtitleFile = findMatchingSubtitleFile(videoFile, allFiles)
            LessonItem(
                id = "${courseId}_lesson_$order",
                order = order,
                title = humanizeFileName(videoFile.nameWithoutExtension),
                durationLabel = readDuration(videoFile),
                videoFileName = relativeUnixPath(rootDir, videoFile),
                subtitleFileName = subtitleFile?.let { relativeUnixPath(rootDir, it) }
            )
        }
    }

    private fun findMatchingSubtitleFile(videoFile: File, allFiles: List<File>): File? {
        val baseName = videoFile.nameWithoutExtension.lowercase(Locale.ROOT)
        val candidates = allFiles.filter { it.extension.lowercase(Locale.ROOT) in SUBTITLE_EXTENSIONS }
        // Exact match in same directory first (e.g., 01.mp4 -> 01.srt / 01.vtt)
        candidates.firstOrNull {
            it.parentFile == videoFile.parentFile && it.nameWithoutExtension.equals(baseName, ignoreCase = true)
        }?.let { return it }
        // English suffix match (e.g., 01.en.srt, 01_en.srt, 01.eng.vtt)
        candidates.firstOrNull { file ->
            val subBase = file.nameWithoutExtension.lowercase(Locale.ROOT)
            subBase == "$baseName.en" || subBase == "${baseName}_en" || subBase == "$baseName-en" ||
                subBase == "$baseName.eng" || subBase == "${baseName}_eng" || subBase == "$baseName.english"
        }?.let { return it }
        // Fallback match anywhere in pack by exact base name
        return candidates.firstOrNull { it.nameWithoutExtension.equals(baseName, ignoreCase = true) }
    }

    /**
     * Parses `.srt` or `.vtt` subtitle text into time-ordered [SubtitleCue] items.
     */
    fun parseSubtitles(rawText: String): List<SubtitleCue> {
        val cleaned = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        if (cleaned.isBlank()) return emptyList()

        val timeRegex = Regex(
            """((?:\d{1,2}:)?\d{2}:\d{2}[,.]\d{3})\s*-->\s*((?:\d{1,2}:)?\d{2}:\d{2}[,.]\d{3})"""
        )
        val htmlTagRegex = Regex("<[^>]+>")

        val blocks = cleaned.split(Regex("\n{2,}"))
        val cues = mutableListOf<SubtitleCue>()
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty() || lines.first().startsWith("WEBVTT", ignoreCase = true)) continue
            val timeLineIndex = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeLineIndex < 0) continue
            val match = timeRegex.find(lines[timeLineIndex]) ?: continue
            val startMs = parseTimestampMs(match.groupValues[1]) ?: continue
            val endMs = parseTimestampMs(match.groupValues[2]) ?: continue
            if (endMs <= startMs) continue
            val textLines = lines.drop(timeLineIndex + 1)
                .map { line -> line.replace(htmlTagRegex, "").trim() }
                .filter { it.isNotEmpty() }
            if (textLines.isNotEmpty()) {
                cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = textLines.joinToString("\n")))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun findActiveSubtitleCue(cues: List<SubtitleCue>, positionMs: Long): String? {
        if (cues.isEmpty() || positionMs < 0L) return null
        return cues.firstOrNull { positionMs in it.startMs..it.endMs }?.text
    }

    private fun parseTimestampMs(timestamp: String): Long? {
        val normalized = timestamp.trim().replace(',', '.')
        val parts = normalized.split(':')
        return runCatching {
            when (parts.size) {
                3 -> {
                    val h = parts[0].toLong()
                    val m = parts[1].toLong()
                    val secParts = parts[2].split('.')
                    val s = secParts[0].toLong()
                    val ms = secParts.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLong() ?: 0L
                    (((h * 60L) + m) * 60L + s) * 1000L + ms
                }
                2 -> {
                    val m = parts[0].toLong()
                    val secParts = parts[1].split('.')
                    val s = secParts[0].toLong()
                    val ms = secParts.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLong() ?: 0L
                    (m * 60L + s) * 1000L + ms
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun extractDurationLabel(file: File): String {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: return ""
            val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        } catch (_: Exception) {
            ""
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun relativeUnixPath(root: File, file: File): String =
        file.relativeTo(root).path.replace(File.separatorChar, '/')

    private fun sanitizeCourseId(courseId: String): String =
        courseId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "course" }

    private fun naturalSortKey(name: String): String {
        val leadingNum = Regex("^(\\d+)").find(name)?.groupValues?.get(1)?.toIntOrNull()
        return if (leadingNum != null) String.format(Locale.US, "%05d_%s", leadingNum, name.lowercase(Locale.ROOT))
        else "99999_${name.lowercase(Locale.ROOT)}"
    }

    private fun humanizeFileName(stem: String): String {
        val cleaned = stem
            .replace(Regex("[_-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.ifBlank { "Lesson" }
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }
}
