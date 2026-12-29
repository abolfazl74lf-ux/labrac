package com.example.ui.components.imageprep

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure Android (zero native/OpenCV dependencies) EXIF-safe loader, 4-corner perspective
 * straightener (`Matrix.setPolyToPoly`), fine-tilt cropper, and scientific-safe exporter.
 */
object LabImageProcessor {

    const val MAX_SOURCE_EDGE_PX = 2600
    const val MIN_OUTPUT_EDGE_PX = 300
    const val MAX_OUTPUT_EDGE_PX = 2400
    const val CACHE_SUBDIR = "labrac_prep"
    const val MAX_CACHED_FILES = 30

    private const val PREFS_NAME = "labrac_image_prep_prefs"
    private const val KEY_ASK_BEFORE_IMPORT = "ask_before_import"

    fun isAskBeforeImportEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ASK_BEFORE_IMPORT, true)
    }

    fun setAskBeforeImportEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ASK_BEFORE_IMPORT, enabled)
            .apply()
    }

    /**
     * Builds the moderate contrast (1.35×) + light background brightening [ColorMatrix]
     * used ONLY in non-color-accurate modes (`CHART_OR_SPECTRUM`, `GENERAL`).
     */
    fun buildScanEnhanceColorMatrix(): ColorMatrix {
        val contrast = 1.35f
        // Center contrast around mid-gray (128) with a gentle +18 background lift
        val translate = (-0.5f * contrast + 0.5f) * 255f + 18f
        return ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    /**
     * Loads a [Uri] upright (respecting camera EXIF orientation), safely capping the longest
     * edge at [maxEdge] and preserving sRGB `ARGB_8888`.
     */
    suspend fun loadBitmapUpright(
        context: Context,
        uri: Uri,
        maxEdge: Int = MAX_SOURCE_EDGE_PX
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > maxEdge) {
                        val scale = maxEdge.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                decodeLegacyUpright(context, uri, maxEdge)
            } ?: return@runCatching null

            ensureArgb8888(decoded)
        }.getOrNull()
    }

    private fun decodeLegacyUpright(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sampleSize = 1
        while (max(rawW / sampleSize, rawH / sampleSize) > maxEdge * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val exifOrientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        bitmap = applyExifOrientation(bitmap, exifOrientation)

        val longest = max(bitmap.width, bitmap.height)
        if (longest > maxEdge) {
            val scale = maxEdge.toFloat() / longest.toFloat()
            val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
            if (scaled !== bitmap) bitmap.recycle()
            bitmap = scaled
        }
        return bitmap
    }

    private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.preScale(-1f, 1f)
                matrix.postRotate(90f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.preScale(-1f, 1f)
                matrix.postRotate(270f)
            }
            else -> return source
        }
        val transformed = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (transformed !== source) source.recycle()
        return transformed
    }

    private fun ensureArgb8888(bitmap: Bitmap): Bitmap {
        if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return bitmap
        bitmap.recycle()
        return copy
    }

    /**
     * Rotates a bitmap clockwise by `(steps % 4) * 90` degrees.
     * Returns [source] directly when `steps % 4 == 0`.
     */
    fun rotateBitmap90(source: Bitmap, steps: Int): Bitmap {
        val normalized = ((steps % 4) + 4) % 4
        if (normalized == 0) return source
        val matrix = Matrix().apply { postRotate(normalized * 90f) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /**
     * Computes aspect-preserving output dimensions for a 4-corner perspective dewarp.
     */
    fun computePerspectiveOutputSize(
        sourceWidth: Int,
        sourceHeight: Int,
        quad: NormQuad,
        minEdge: Int = MIN_OUTPUT_EDGE_PX,
        maxEdge: Int = MAX_OUTPUT_EDGE_PX
    ): Pair<Int, Int> {
        val w = sourceWidth.toDouble()
        val h = sourceHeight.toDouble()
        val topLen = hypot((quad.tr.x - quad.tl.x) * w, (quad.tr.y - quad.tl.y) * h)
        val botLen = hypot((quad.br.x - quad.bl.x) * w, (quad.br.y - quad.bl.y) * h)
        val leftLen = hypot((quad.bl.x - quad.tl.x) * w, (quad.bl.y - quad.tl.y) * h)
        val rightLen = hypot((quad.br.x - quad.tr.x) * w, (quad.br.y - quad.tr.y) * h)

        val outW = max(topLen, botLen).roundToInt().coerceIn(minEdge, maxEdge)
        val outH = max(leftLen, rightLen).roundToInt().coerceIn(minEdge, maxEdge)
        return outW to outH
    }

    /**
     * Executes geometric transform (rotation + 4-corner perspective dewarp OR tilted rect crop)
     * plus optional scan contrast enhancement (strictly disabled in [ImagePrepMode.COLOR_ACCURATE]).
     * Caller owns recycling the returned bitmap if different from [source].
     */
    fun transformBitmap(source: Bitmap, params: ImagePrepParams): Bitmap {
        val rotated = rotateBitmap90(source, params.rotate90Steps)
        val ownsRotated = rotated !== source

        val geometryBitmap = when (params.cropMode) {
            ImageCropMode.PERSPECTIVE -> warpPerspective(rotated, params.quad)
            ImageCropMode.RECT_CROP -> cropRectangle(rotated, params.quad.toBoundingRectQuad(), params.fineTiltDeg)
        }

        if (ownsRotated && geometryBitmap !== rotated) {
            rotated.recycle()
        }

        return if (params.effectiveEnhanceScan) {
            val enhanced = applyScanEnhance(geometryBitmap)
            if (enhanced !== geometryBitmap) geometryBitmap.recycle()
            enhanced
        } else {
            geometryBitmap
        }
    }

    private fun warpPerspective(source: Bitmap, quad: NormQuad): Bitmap {
        val safeQuad = if (quad.isStrictlyConvex()) quad else NormQuad.FULL
        val (outW, outH) = computePerspectiveOutputSize(source.width, source.height, safeQuad)
        val srcW = source.width.toFloat()
        val srcH = source.height.toFloat()

        val src = floatArrayOf(
            safeQuad.tl.x * srcW, safeQuad.tl.y * srcH,
            safeQuad.tr.x * srcW, safeQuad.tr.y * srcH,
            safeQuad.br.x * srcW, safeQuad.br.y * srcH,
            safeQuad.bl.x * srcW, safeQuad.bl.y * srcH
        )
        val dst = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )

        val matrix = Matrix()
        val ok = matrix.setPolyToPoly(src, 0, dst, 0, 4)
        if (!ok) {
            return cropRectangle(source, safeQuad.toBoundingRectQuad(), 0f)
        }

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    private fun cropRectangle(source: Bitmap, rectQuad: NormQuad, fineTiltDeg: Float): Bitmap {
        val clampedTilt = fineTiltDeg.coerceIn(-15f, 15f)
        val workBitmap = if (abs(clampedTilt) > 0.05f) {
            val rotated = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(rotated)
            canvas.drawColor(Color.WHITE)
            val matrix = Matrix().apply {
                postRotate(clampedTilt, source.width * 0.5f, source.height * 0.5f)
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(source, matrix, paint)
            rotated
        } else {
            source
        }

        val leftPx = (rectQuad.tl.x * workBitmap.width).roundToInt().coerceIn(0, workBitmap.width - 1)
        val topPx = (rectQuad.tl.y * workBitmap.height).roundToInt().coerceIn(0, workBitmap.height - 1)
        val rightPx = (rectQuad.br.x * workBitmap.width).roundToInt().coerceIn(leftPx + 1, workBitmap.width)
        val bottomPx = (rectQuad.br.y * workBitmap.height).roundToInt().coerceIn(topPx + 1, workBitmap.height)
        val cropW = (rightPx - leftPx).coerceAtLeast(1)
        val cropH = (bottomPx - topPx).coerceAtLeast(1)

        var cropped = Bitmap.createBitmap(workBitmap, leftPx, topPx, cropW, cropH)
        if (workBitmap !== source && workBitmap !== cropped) {
            workBitmap.recycle()
        }

        val longest = max(cropped.width, cropped.height)
        if (longest > MAX_OUTPUT_EDGE_PX) {
            val scale = MAX_OUTPUT_EDGE_PX.toFloat() / longest.toFloat()
            val scaledW = (cropped.width * scale).roundToInt().coerceAtLeast(1)
            val scaledH = (cropped.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(cropped, scaledW, scaledH, true)
            if (scaled !== cropped) cropped.recycle()
            cropped = scaled
        }
        return cropped
    }

    private fun applyScanEnhance(source: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildScanEnhanceColorMatrix())
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return output
    }

    /**
     * Transforms [source] and saves to `cacheDir/labrac_prep/`, pruning oldest files past [MAX_CACHED_FILES].
     * Uses lossless `.png` (quality 100) for [ImagePrepMode.COLOR_ACCURATE], otherwise `.jpg` (quality 95).
     */
    suspend fun processAndSave(
        context: Context,
        source: Bitmap,
        params: ImagePrepParams
    ): Uri? = withContext(Dispatchers.IO) {
        val processed = runCatching { transformBitmap(source, params) }.getOrNull() ?: return@withContext null
        try {
            val cacheDir = File(context.cacheDir, CACHE_SUBDIR).apply {
                if (!exists()) mkdirs()
            }
            val isPng = params.mode.usesLosslessPng
            val ext = if (isPng) "png" else "jpg"
            val format = if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            val quality = if (isPng) 100 else 95
            val outFile = File(cacheDir, "prep_${System.currentTimeMillis()}_${params.mode.name.lowercase()}.$ext")

            FileOutputStream(outFile).use { fos ->
                if (!processed.compress(format, quality, fos)) {
                    return@withContext null
                }
                fos.flush()
            }
            pruneOldCacheFiles(cacheDir, MAX_CACHED_FILES)
            Uri.fromFile(outFile)
        } catch (_: Exception) {
            null
        } finally {
            if (processed !== source && !processed.isRecycled) {
                processed.recycle()
            }
        }
    }

    internal fun pruneOldCacheFiles(dir: File, maxFiles: Int = MAX_CACHED_FILES) {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        if (files.size <= maxFiles) return
        files.sortedBy { it.lastModified() }
            .take(files.size - maxFiles)
            .forEach { file -> runCatching { file.delete() } }
    }
}
