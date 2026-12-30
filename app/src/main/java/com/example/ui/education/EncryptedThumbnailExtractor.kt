package com.example.ui.education

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Result returned by [EncryptedThumbnailExtractor] for a single lesson card.
 */
data class LessonThumbnailResult(
    val bitmap: Bitmap? = null,
    val durationLabel: String = ""
)

/**
 * Random-access [MediaDataSource] that decrypts AES-128-CTR `.enc` lesson videos purely in RAM
 * using the exact same [AesCtrRandomAccessDecryptor] block-counter logic as [EncryptedFileDataSource].
 */
class EncryptedMediaDataSource(
    file: File,
    keyBytes: ByteArray = AesCtrRandomAccessDecryptor.DEFAULT_KEY_BYTES,
    ivBytes: ByteArray = AesCtrRandomAccessDecryptor.DEFAULT_IV_BYTES
) : MediaDataSource() {

    private val decryptor = AesCtrRandomAccessDecryptor(file, keyBytes, ivBytes)
    private var opened = false
    private var closed = false
    private var currentPosition = 0L

    private fun ensureOpen() {
        if (closed) throw IOException("EncryptedMediaDataSource is closed")
        if (!opened) {
            decryptor.open(0L)
            opened = true
            currentPosition = 0L
        }
    }

    @Synchronized
    override fun getSize(): Long {
        if (closed) return -1L
        return runCatching {
            ensureOpen()
            decryptor.fileLength
        }.getOrDefault(-1L)
    }

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed || position < 0L) return -1
        if (size == 0) return 0
        ensureOpen()
        val totalSize = decryptor.fileLength
        if (position >= totalSize) return -1

        if (position != currentPosition) {
            decryptor.seek(position)
            currentPosition = position
        }

        val maxReadable = min(size.toLong(), totalSize - position).toInt()
        val read = decryptor.read(buffer, offset, maxReadable)
        if (read > 0) {
            currentPosition += read
        }
        return read
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        opened = false
        decryptor.close()
    }
}

/**
 * Extracts and caches 16:9 JPEG first-frame thumbnails and durations from AES-128-CTR encrypted
 * `.enc` lesson files purely in RAM — zero unencrypted `.mp4` files are ever written to disk.
 */
object EncryptedThumbnailExtractor {

    private const val CACHE_DIR_NAME = "edu_thumbs"
    private const val MAX_THUMB_WIDTH_PX = 640
    private const val JPEG_QUALITY = 82
    private const val PRIMARY_FRAME_TIME_US = 1_000_000L
    private const val MEMORY_CACHE_ENTRIES = 24

    // Cap concurrent MediaMetadataRetriever instances to keep scrolling smooth and RAM bounded.
    private val extractionPermits = Semaphore(permits = 2)

    private val memoryCache = LruCache<String, LessonThumbnailResult>(MEMORY_CACHE_ENTRIES)

    private fun cacheDir(context: Context): File =
        File(context.applicationContext.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }

    private fun sanitizeKeyPart(value: String): String =
        value.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "item" }

    internal fun buildCacheKey(courseId: String, lessonId: String): String =
        "${sanitizeKeyPart(courseId)}_${sanitizeKeyPart(lessonId)}"

    private fun resolveSafeCacheFile(dir: File, fileName: String): File? = runCatching {
        val rootCanonical = dir.canonicalPath + File.separator
        val candidate = File(dir, fileName)
        if (candidate.canonicalPath.startsWith(rootCanonical)) candidate else null
    }.getOrNull()

    /**
     * Loads a cached thumbnail from memory or disk, or extracts it from the `.enc` video on [Dispatchers.IO].
     */
    suspend fun loadOrExtract(
        context: Context,
        courseId: String,
        lessonId: String,
        videoFile: File?,
        isEncrypted: Boolean,
        fallbackDurationLabel: String = ""
    ): LessonThumbnailResult = withContext(Dispatchers.IO) {
        val key = buildCacheKey(courseId, lessonId)
        memoryCache.get(key)?.let { cached ->
            if (cached.bitmap != null || cached.durationLabel.isNotBlank()) {
                return@withContext cached
            }
        }

        val dir = cacheDir(context)
        val thumbFile = resolveSafeCacheFile(dir, "$key.jpg")
        val durationFile = resolveSafeCacheFile(dir, "$key.dur")

        // Fast disk-cache hit path
        if (thumbFile != null && thumbFile.exists() && thumbFile.length() > 0L) {
            val decoded = runCatching { BitmapFactory.decodeFile(thumbFile.absolutePath) }.getOrNull()
            val cachedDur = readCachedDuration(durationFile).ifBlank { fallbackDurationLabel }
            if (decoded != null) {
                val hit = LessonThumbnailResult(bitmap = decoded, durationLabel = cachedDur)
                memoryCache.put(key, hit)
                return@withContext hit
            }
        }

        if (videoFile == null || !videoFile.exists() || !videoFile.isFile) {
            return@withContext LessonThumbnailResult(bitmap = null, durationLabel = fallbackDurationLabel)
        }

        extractionPermits.withPermit {
            // Re-check memory cache after acquiring permit in case another card finished this key.
            memoryCache.get(key)?.let { if (it.bitmap != null) return@withPermit it }

            val retriever = MediaMetadataRetriever()
            var mediaDataSource: EncryptedMediaDataSource? = null
            var extractedBitmap: Bitmap? = null
            var extractedDuration = fallbackDurationLabel

            try {
                if (isEncrypted || videoFile.extension.equals("enc", ignoreCase = true)) {
                    val dataSource = EncryptedMediaDataSource(videoFile)
                    mediaDataSource = dataSource
                    retriever.setDataSource(dataSource)
                } else {
                    retriever.setDataSource(videoFile.absolutePath)
                }

                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                if (durationMs != null && durationMs > 0L) {
                    extractedDuration = formatDurationMs(durationMs)
                }

                val targetUs = if (durationMs != null && durationMs < 1_000L) 0L else PRIMARY_FRAME_TIME_US
                val rawFrame = retriever.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L)

                if (rawFrame != null) {
                    val scaled = scaleDownToMaxWidth(rawFrame, MAX_THUMB_WIDTH_PX)
                    if (scaled !== rawFrame) {
                        rawFrame.recycle()
                    }
                    extractedBitmap = scaled
                    if (thumbFile != null) {
                        writeJpegAtomically(thumbFile, scaled)
                    }
                }

                if (durationFile != null && extractedDuration.isNotBlank()) {
                    runCatching { durationFile.writeText(extractedDuration, Charsets.UTF_8) }
                }
            } catch (_: Exception) {
                // Gracefully degrade to placeholder art if codec or file header is unavailable.
            } finally {
                runCatching { retriever.release() }
                runCatching { mediaDataSource?.close() }
            }

            val result = LessonThumbnailResult(bitmap = extractedBitmap, durationLabel = extractedDuration)
            if (extractedBitmap != null || extractedDuration.isNotBlank()) {
                memoryCache.put(key, result)
            }
            result
        }
    }

    /**
     * Removes cached thumbnails and duration sidecars for a given course.
     */
    fun clearCourseThumbnails(context: Context, courseId: String) {
        val prefix = "${sanitizeKeyPart(courseId)}_"
        runCatching {
            val snapshot = memoryCache.snapshot()
            snapshot.keys.filter { it.startsWith(prefix) }.forEach { memoryCache.remove(it) }
            val dir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
            if (dir.exists()) {
                dir.listFiles()?.forEach { file ->
                    if (file.name.startsWith(prefix)) {
                        file.delete()
                    }
                }
            }
        }
    }

    private fun readCachedDuration(file: File?): String =
        if (file != null && file.exists() && file.length() in 1..32) {
            runCatching { file.readText(Charsets.UTF_8).trim() }.getOrDefault("")
        } else {
            ""
        }

    private fun scaleDownToMaxWidth(source: Bitmap, maxWidthPx: Int): Bitmap {
        if (source.width <= maxWidthPx || source.width <= 0 || source.height <= 0) return source
        val scale = maxWidthPx.toFloat() / source.width.toFloat()
        val targetHeight = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, maxWidthPx, targetHeight, true)
    }

    private fun writeJpegAtomically(target: File, bitmap: Bitmap) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        runCatching {
            target.parentFile?.mkdirs()
            FileOutputStream(tmp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.flush()
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }.onFailure {
            runCatching { tmp.delete() }
        }
    }

    internal fun formatDurationMs(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
