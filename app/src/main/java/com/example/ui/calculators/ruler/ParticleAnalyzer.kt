package com.example.ui.calculators.ruler

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Data model representing an individual detected or manually lassoed nanoparticle.
 *
 * @param id Sequential identifier for the particle
 * @param x Centroid X coordinate in bitmap pixel space
 * @param y Centroid Y coordinate in bitmap pixel space
 * @param radiusPx Equivalent radius in bitmap pixels (`Equivalent Diameter / 2`)
 * @param diameterRealWorld Real-world Equivalent Diameter calculated from [pixelsPerUnit] (`2 * sqrt(Area_nm2 / PI)`)
 * @param isManual True if manually drawn via the Freehand Lasso tool or touch-placed by the user
 * @param areaPx Exact contour area in square pixels from `Imgproc.contourArea(contour)`
 * @param contourPoints Ordered irregular polygon outline vertices in bitmap pixel space
 * @param circularity Shape circularity (`4 * PI * Area / Perimeter^2`)
 * @param solidity Shape solidity (`Area / ConvexHullArea`)
 * @param manualShapeType Origin shape type: `"CONTOUR"`, `"LASSO"`, `"LINE"`, or `"CIRCLE"`
 * @param lineStart Optional start endpoint in bitmap pixel space for `"LINE"` measurements
 * @param lineEnd Optional end endpoint in bitmap pixel space for `"LINE"` measurements
 */
data class ParticleRecord(
    val id: Int,
    val x: Float,
    val y: Float,
    val radiusPx: Float,
    val diameterRealWorld: Float,
    val isManual: Boolean = false,
    val areaPx: Float = (PI * radiusPx * radiusPx).toFloat(),
    val contourPoints: List<Offset> = emptyList(),
    val circularity: Float = 1.0f,
    val solidity: Float = 1.0f,
    val manualShapeType: String = "CONTOUR",
    val lineStart: Offset? = null,
    val lineEnd: Offset? = null
)

/**
 * Parameters for the ImageJ-style "Binary -> Fill Holes -> Distance Transform Watershed -> Analyze Particles" pipeline.
 */
data class ParticleDetectionParams(
    val minRadiusPx: Float = 4f,
    val maxRadiusPx: Float = 60f,
    val sensitivity: Float = 0.5f,           // 0.0 (strict/darker) to 1.0 (lenient/lighter)
    val separationFactor: Float = 0.50f,     // Cluster Separation slider (0.1f to 0.9f) for NMS peak merging
    val circularityThreshold: Float = 0.55f, // Minimum Circularity filter (4 * PI * Area / Perimeter^2)
    val solidityThreshold: Float = 0.65f,    // Minimum Solidity filter (ContourArea / ConvexHullArea)
    val exclusionZones: List<RectF> = emptyList(), // Exclusion zones (e.g., scale bar / metadata overlays) in bitmap coordinates
    val darknessThreshold: Int? = null,      // Direct grayscale threshold (0..255)
    val claheClipLimit: Double = 2.0,
    val adaptiveBlockSize: Int = 35,
    val adaptiveC: Double = 12.0,
    val detectBrightParticles: Boolean = false, // false = TEM dark particles; true = SEM bright particles
    val excludeEdges: Boolean = true,           // Reject half-cut border particles touching image edges
    val useLocalAdaptive: Boolean = false       // false = illumination-flattened global threshold (default)
)

/**
 * Summary statistics for a nanoparticle detection session.
 */
data class ParticleAnalysisSummary(
    val particles: List<ParticleRecord>,
    val count: Int,
    val meanDiameter: Float,
    val stdDevDiameter: Float,
    val minDiameter: Float,
    val maxDiameter: Float,
    val unit: String,
    val pixelsPerUnit: Float
)

/**
 * OpenCV + Pure-Kotlin TEM/SEM Nanoparticle Analyzer:
 * 1. Background Flattening & Binarization: Grayscale (+ invert for bright SEM particles), illumination shading correction, global/Otsu thresholding, morphological open/close & hole-filling.
 * 2. True Local Maxima Peak Finding: 2D Euclidean distance transform -> 3x3 smoothing -> 5x5 local maxima -> descending-radius greedy NMS.
 * 3. Distance-Guided Priority Watershed: Seed compact peak disks and flood strictly by `-dist` inside mask.
 * 4. Fast Single-Pass BBox Extraction & Filtering: Single pass bounding boxes -> tiny ROI `findContours` -> edge exclusion, exact circularity, solidity, and exclusion zones.
 */
object ParticleAnalyzer {

    private data class PeakCandidate(val x: Int, val y: Int, val r: Float)

    /**
     * Computes the optimal Otsu reference threshold (0..255) for initial slider calibration.
     */
    fun computeOtsuThreshold(bitmap: Bitmap): Int {
        val width = bitmap.width
        val height = bitmap.height
        val totalPixels = width * height
        if (totalPixels <= 0) return 128

        val pixels = IntArray(totalPixels)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val lum = IntArray(totalPixels)
        for (i in 0 until totalPixels) {
            val color = pixels[i]
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            lum[i] = (0.299 * r + 0.587 * g + 0.114 * b).toInt().coerceIn(0, 255)
        }
        return computeOtsuFromArray(lum)
    }

    private fun computeOtsuFromArray(values: IntArray): Int {
        val totalPixels = values.size
        if (totalPixels <= 0) return 128
        val histogram = IntArray(256)
        for (v in values) {
            histogram[v.coerceIn(0, 255)]++
        }

        var sum = 0.0
        for (i in 0..255) sum += i * histogram[i]

        var sumB = 0.0
        var wB = 0
        var varMax = 0.0
        var tStart = 127
        var tEnd = 127

        for (t in 0..255) {
            wB += histogram[t]
            if (wB == 0) continue
            val wF = totalPixels - wB
            if (wF == 0) break

            sumB += (t * histogram[t]).toDouble()
            val mB = sumB / wB
            val mF = (sum - sumB) / wF

            val varBetween = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (varBetween > varMax + 1e-4) {
                varMax = varBetween
                tStart = t
                tEnd = t
            } else if (kotlin.math.abs(varBetween - varMax) <= 1e-4 && varMax > 0.0) {
                tEnd = t
            }
        }
        return if (varMax > 0.0) ((tStart + tEnd) / 2).coerceIn(10, 245) else 128
    }

    /**
     * Fast separable 3x3 Gaussian blur `[1, 2, 1] / 4` on an `IntArray` grayscale buffer.
     */
    private fun gaussianSmooth3x3(src: IntArray, width: Int, height: Int): IntArray {
        val tmp = IntArray(width * height)
        val dst = IntArray(width * height)
        for (y in 0 until height) {
            val rowOff = y * width
            for (x in 0 until width) {
                val xm = if (x > 0) x - 1 else 0
                val xp = if (x + 1 < width) x + 1 else width - 1
                tmp[rowOff + x] = (src[rowOff + xm] + 2 * src[rowOff + x] + src[rowOff + xp] + 2) shr 2
            }
        }
        for (y in 0 until height) {
            val ym = (if (y > 0) y - 1 else 0) * width
            val y0 = y * width
            val yp = (if (y + 1 < height) y + 1 else height - 1) * width
            for (x in 0 until width) {
                dst[y0 + x] = (tmp[ym + x] + 2 * tmp[y0 + x] + tmp[yp + x] + 2) shr 2
            }
        }
        return dst
    }

    /**
     * Fast separable 3x3 Gaussian smooth `[1, 2, 1] / 4` on float distance map.
     */
    private fun smoothFloat3x3(src: FloatArray, width: Int, height: Int): FloatArray {
        val tmp = FloatArray(width * height)
        val dst = FloatArray(width * height)
        for (y in 0 until height) {
            val rowOff = y * width
            for (x in 0 until width) {
                val xm = if (x > 0) x - 1 else 0
                val xp = if (x + 1 < width) x + 1 else width - 1
                tmp[rowOff + x] = (src[rowOff + xm] + 2f * src[rowOff + x] + src[rowOff + xp]) * 0.25f
            }
        }
        for (y in 0 until height) {
            val ym = (if (y > 0) y - 1 else 0) * width
            val y0 = y * width
            val yp = (if (y + 1 < height) y + 1 else height - 1) * width
            for (x in 0 until width) {
                dst[y0 + x] = (tmp[ym + x] + 2f * tmp[y0 + x] + tmp[yp + x]) * 0.25f
            }
        }
        return dst
    }

    /**
     * Estimates smooth bright background illumination using Morphological Closing (`MORPH_CLOSE` with an elliptical
     * structuring element spanning ~2x scaled max particle radius) on a ~128px downscaled image, followed by
     * smoothing and bilinear upsampling. Replicate-padding avoids `Imgproc.erode` border-zero artifacts.
     * Returns `null` if the background is already uniform (range < 18) so synthetic/flat images remain untouched.
     */
    private fun estimateUnevenBackground(gray: IntArray, width: Int, height: Int, maxRadiusPx: Float): IntArray? {
        val minDim = kotlin.math.min(width, height)
        val maxDim = max(width, height)
        if (minDim < 24 || maxDim <= 0) return null

        val ds = max(1, (maxDim + 127) / 128)
        val dw = max(2, (width + ds - 1) / ds)
        val dh = max(2, (height + ds - 1) / ds)
        val dsGray = IntArray(dw * dh)

        for (dy in 0 until dh) {
            val y0 = dy * ds
            val y1 = kotlin.math.min(height, y0 + ds)
            for (dx in 0 until dw) {
                val x0 = dx * ds
                val x1 = kotlin.math.min(width, x0 + ds)
                var sum = 0
                var cnt = 0
                for (y in y0 until y1) {
                    val rowOff = y * width
                    for (x in x0 until x1) {
                        sum += gray[rowOff + x]
                        cnt++
                    }
                }
                dsGray[dy * dw + dx] = if (cnt > 0) sum / cnt else 0
            }
        }

        // Kernel diameter covers ~2x scaled maxRadiusPx so dark particles/clusters are closed out cleanly
        val rawKSize = (max(maxRadiusPx * 2.2f, minDim * 0.12f) / ds).roundToInt()
        val kSize = (if (rawKSize % 2 == 0) rawKSize + 1 else rawKSize).coerceIn(5, 51)
        val pad = kSize / 2 + 1
        val paddedW = dw + 2 * pad
        val paddedH = dh + 2 * pad

        val paddedMat = Mat(paddedH, paddedW, CvType.CV_8UC1)
        val closedMat = Mat()
        val ellipseKernel = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size(kSize.toDouble(), kSize.toDouble())
        )
        var bgLow = IntArray(dw * dh)

        try {
            val pBytes = paddedMat.byteData
            for (py in 0 until paddedH) {
                val sy = (py - pad).coerceIn(0, dh - 1)
                val pRow = py * paddedW
                val sRow = sy * dw
                for (px in 0 until paddedW) {
                    val sx = (px - pad).coerceIn(0, dw - 1)
                    pBytes[pRow + px] = dsGray[sRow + sx].coerceIn(0, 255).toByte()
                }
            }

            Imgproc.morphologyEx(paddedMat, closedMat, Imgproc.MORPH_CLOSE, ellipseKernel)
            val cBytes = closedMat.byteData
            for (dy in 0 until dh) {
                val cRow = (dy + pad) * paddedW + pad
                val dRow = dy * dw
                for (dx in 0 until dw) {
                    bgLow[dRow + dx] = cBytes[cRow + dx].toInt() and 0xFF
                }
            }
        } finally {
            paddedMat.release()
            closedMat.release()
            ellipseKernel.release()
        }

        // Lightly smooth the closed background envelope to avoid block transitions
        repeat(2) {
            bgLow = gaussianSmooth3x3(bgLow, dw, dh)
        }

        var bgMin = 255
        var bgMax = 0
        for (v in bgLow) {
            if (v < bgMin) bgMin = v
            if (v > bgMax) bgMax = v
        }
        if (bgMax - bgMin < 18) return null

        // Bilinearly upsample to full resolution
        val bgFull = IntArray(width * height)
        for (y in 0 until height) {
            val fy = (y.toFloat() / ds).coerceIn(0f, (dh - 1).toFloat())
            val y0 = fy.toInt()
            val y1 = kotlin.math.min(dh - 1, y0 + 1)
            val wy = fy - y0
            val rowOff = y * width
            for (x in 0 until width) {
                val fx = (x.toFloat() / ds).coerceIn(0f, (dw - 1).toFloat())
                val x0 = fx.toInt()
                val x1 = kotlin.math.min(dw - 1, x0 + 1)
                val wx = fx - x0
                val v00 = bgLow[y0 * dw + x0]
                val v10 = bgLow[y0 * dw + x1]
                val v01 = bgLow[y1 * dw + x0]
                val v11 = bgLow[y1 * dw + x1]
                val top = v00 + (v10 - v00) * wx
                val bot = v01 + (v11 - v01) * wx
                bgFull[rowOff + x] = (top + (bot - top) * wy).roundToInt().coerceIn(1, 255)
            }
        }
        return bgFull
    }

    /**
     * Generates a synthetic TEM micrograph with clustered/touching nanoparticles,
     * non-spherical/elongated rods, isolated particles, background noise dots, and uneven carbon-grid shading.
     */
    fun generateSampleTemBitmap(width: Int = 600, height: Int = 600): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val bgPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(228, 230, 232)
            style = android.graphics.Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle background grain + tiny noise specks (filtered out by morphological opening & area filter)
        val noisePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(65, 65, 65)
            style = android.graphics.Paint.Style.FILL
        }
        val noiseCoords = listOf(
            45f to 60f, 120f to 40f, 520f to 80f, 490f to 220f,
            80f to 420f, 310f to 490f, 540f to 440f, 250f to 65f,
            410f to 130f, 60f to 290f, 550f to 310f, 190f to 510f
        )
        for ((nx, ny) in noiseCoords) {
            canvas.drawCircle(nx, ny, 2.0f, noisePaint)
        }

        // Draw dark TEM nanoparticles (including touching dimers, trimers, and clusters)
        val particlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(32, 35, 38)
            style = android.graphics.Paint.Style.FILL
        }
        data class SynthParticle(val x: Float, val y: Float, val r: Float)
        val synthParticles = listOf(
            // Touching dimer 1
            SynthParticle(140f, 150f, 22f),
            SynthParticle(180f, 154f, 21f),
            // Touching trimer cluster
            SynthParticle(350f, 160f, 24f),
            SynthParticle(392f, 165f, 22f),
            SynthParticle(370f, 200f, 20f),
            // Touching 4-particle chain/cluster
            SynthParticle(160f, 320f, 23f),
            SynthParticle(202f, 325f, 22f),
            SynthParticle(242f, 318f, 20f),
            SynthParticle(182f, 360f, 21f),
            // Touching dimer 2
            SynthParticle(420f, 340f, 25f),
            SynthParticle(465f, 348f, 23f),
            // Well-separated single nanoparticles
            SynthParticle(100f, 240f, 19f),
            SynthParticle(280f, 250f, 24f),
            SynthParticle(480f, 190f, 21f),
            SynthParticle(290f, 410f, 22f),
            SynthParticle(120f, 460f, 20f),
            SynthParticle(440f, 450f, 23f)
        )
        for (p in synthParticles) {
            canvas.drawCircle(p.x, p.y, p.r, particlePaint)
        }

        return bitmap
    }

    /**
     * Executes the upgraded TEM/SEM nanoparticle segmentation & watershed pipeline:
     * 1. Polarity normalization + illumination flattening + global/Otsu binarization + morphology & hole fill.
     * 2. 2D Euclidean distance transform + true local maxima + descending-radius greedy NMS.
     * 3. Priority-queue distance-guided watershed flooding inside foreground mask.
     * 4. Single-pass bounding-box ROI contour extraction, edge exclusion, exact circularity, solidity, and exclusion zones.
     */
    suspend fun autoDetectParticles(
        bitmap: Bitmap,
        pixelsPerUnit: Float,
        params: ParticleDetectionParams = ParticleDetectionParams()
    ): List<ParticleRecord> = withContext(Dispatchers.Default) {
        if (bitmap.width <= 0 || bitmap.height <= 0 || pixelsPerUnit <= 0f) {
            return@withContext emptyList()
        }

        val srcMat = Mat()
        val grayMat = Mat()
        val denoisedMat = Mat()
        val binaryMat = Mat()
        val openedMask = Mat()
        val mask = Mat()
        val dist = Mat()

        try {
            // =========================================================================
            // STEP 1: Polarity Normalization, Background Flattening, Binarize & Fill Holes
            // =========================================================================
            Utils.bitmapToMat(bitmap, srcMat)
            Imgproc.cvtColor(srcMat, grayMat, Imgproc.COLOR_RGBA2GRAY)

            val rows = grayMat.rows()
            val cols = grayMat.cols()
            val total = rows * cols
            val grayBytes = grayMat.byteData
            val rawGray = IntArray(total)
            for (i in 0 until total) {
                val lum = grayBytes[i].toInt() and 0xFF
                rawGray[i] = if (params.detectBrightParticles) 255 - lum else lum
            }

            val smoothedGray = gaussianSmooth3x3(rawGray, cols, rows)

            binaryMat.create(rows, cols, CvType.CV_8UC1)
            val binaryBytes = binaryMat.byteData

            if (!params.useLocalAdaptive) {
                val bgField = estimateUnevenBackground(smoothedGray, cols, rows, params.maxRadiusPx)
                val flatGray = if (bgField != null) {
                    IntArray(total) { i -> (smoothedGray[i] - bgField[i] + 240).coerceIn(0, 255) }
                } else {
                    smoothedGray
                }

                val otsuRaw = computeOtsuFromArray(smoothedGray)
                val otsuFlat = if (bgField != null) computeOtsuFromArray(flatGray) else otsuRaw

                val threshold = if (params.darknessThreshold != null) {
                    val userBase = if (params.detectBrightParticles) {
                        (255 - params.darknessThreshold).coerceIn(0, 255)
                    } else {
                        params.darknessThreshold.coerceIn(0, 255)
                    }
                    (userBase + (otsuFlat - otsuRaw)).coerceIn(5, 250)
                } else {
                    (otsuFlat + ((params.sensitivity - 0.5f) * 60f)).roundToInt().coerceIn(5, 250)
                }

                for (i in 0 until total) {
                    binaryBytes[i] = if (flatGray[i] < threshold) 255.toByte() else 0
                }
            } else {
                denoisedMat.create(rows, cols, CvType.CV_8UC1)
                val dBytes = denoisedMat.byteData
                for (i in 0 until total) {
                    dBytes[i] = smoothedGray[i].coerceIn(0, 255).toByte()
                }
                val dynamicBlock = max(params.adaptiveBlockSize, (params.maxRadiusPx.toInt() * 2) + 1)
                val blockSize = if (dynamicBlock % 2 == 1) dynamicBlock else dynamicBlock + 1
                val effectiveC = if (params.darknessThreshold != null) {
                    val baseVal = if (params.detectBrightParticles) 255 - params.darknessThreshold else params.darknessThreshold
                    val deltaFromMid = 128 - baseVal.coerceIn(10, 245)
                    (params.adaptiveC + deltaFromMid * 0.12).coerceIn(4.0, 45.0)
                } else {
                    (18.0 - params.sensitivity * 12.0).coerceIn(4.0, 40.0)
                }
                Imgproc.adaptiveThreshold(
                    denoisedMat,
                    binaryMat,
                    255.0,
                    Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                    Imgproc.THRESH_BINARY_INV,
                    blockSize,
                    effectiveC
                )
            }

            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(3.0, 3.0))
            Imgproc.morphologyEx(binaryMat, openedMask, Imgproc.MORPH_OPEN, kernel, Point(-1.0, -1.0), 1)
            Imgproc.morphologyEx(openedMask, mask, Imgproc.MORPH_CLOSE, kernel, Point(-1.0, -1.0), 1)

            val holeContours = ArrayList<MatOfPoint>()
            val holeHierarchy = Mat()
            Imgproc.findContours(mask, holeContours, holeHierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            if (holeContours.isNotEmpty()) {
                Imgproc.drawContours(mask, holeContours, -1, Scalar(255.0), Imgproc.FILLED)
            }
            holeHierarchy.release()
            kernel.release()

            // =========================================================================
            // STEP 2: Blob-First Connected Components, Single-Sphere Protection & Peaks
            // =========================================================================
            Imgproc.distanceTransform(mask, dist, Imgproc.DIST_L2, 5)
            val smoothDist = smoothFloat3x3(dist.floatData, cols, rows)
            val maskBytes = mask.byteData

            val blobLabelsMat = Mat()
            val numBlobs = try {
                Imgproc.connectedComponents(mask, blobLabelsMat)
            } catch (t: Throwable) {
                blobLabelsMat.release()
                throw t
            }
            val blobLabels = blobLabelsMat.intData.copyOf()
            blobLabelsMat.release()

            if (numBlobs <= 1) {
                return@withContext emptyList()
            }

            val blobAreas = IntArray(numBlobs)
            val blobMinXs = IntArray(numBlobs) { Int.MAX_VALUE }
            val blobMaxXs = IntArray(numBlobs) { Int.MIN_VALUE }
            val blobMinYs = IntArray(numBlobs) { Int.MAX_VALUE }
            val blobMaxYs = IntArray(numBlobs) { Int.MIN_VALUE }
            val blobMaxDist = FloatArray(numBlobs)
            val blobBestX = IntArray(numBlobs)
            val blobBestY = IntArray(numBlobs)

            for (y in 0 until rows) {
                val rowOff = y * cols
                for (x in 0 until cols) {
                    val idx = rowOff + x
                    val bId = blobLabels[idx]
                    if (bId > 0 && bId < numBlobs) {
                        blobAreas[bId]++
                        if (x < blobMinXs[bId]) blobMinXs[bId] = x
                        if (x > blobMaxXs[bId]) blobMaxXs[bId] = x
                        if (y < blobMinYs[bId]) blobMinYs[bId] = y
                        if (y > blobMaxYs[bId]) blobMaxYs[bId] = y
                        val d = smoothDist[idx]
                        if (d > blobMaxDist[bId]) {
                            blobMaxDist[bId] = d
                            blobBestX[bId] = x
                            blobBestY[bId] = y
                        }
                    }
                }
            }

            val minAreaPx = PI * params.minRadiusPx * params.minRadiusPx
            val maxAreaPx = PI * params.maxRadiusPx * params.maxRadiusPx * 2.5
            val minPeakDist = max(params.minRadiusPx * 0.60f, 2.5f)
            val sep = params.separationFactor.coerceIn(0.1f, 0.9f)
            val mergeRatio = 0.45f + sep * 1.10f       // 0.1 -> 0.56, 0.5 -> 1.00, 0.7 -> 1.22, 0.9 -> 1.44
            val coreSuppressRatio = 0.35f + sep * 0.35f // suppresses false internal ripples inside large disks

            // =========================================================================
            // STEP 3 & 4: Blob-Aware Seeding & Restricted Distance-Guided Watershed
            // =========================================================================
            val markerData = IntArray(total)
            for (i in 0 until total) {
                markerData[i] = if ((maskBytes[i].toInt() and 0xFF) == 0) 1 else 0
            }

            val seedPixels = ArrayList<Int>(numBlobs * 8)
            var nextParticleLabel = 2

            val preHierarchy = Mat()
            val preContours = ArrayList<MatOfPoint>()
            val preHull = MatOfInt()

            for (bId in 1 until numBlobs) {
                val bArea = blobAreas[bId]
                if (bArea < minAreaPx * 0.5) continue

                val bMinX = blobMinXs[bId]
                val bMaxX = blobMaxXs[bId]
                val bMinY = blobMinYs[bId]
                val bMaxY = blobMaxYs[bId]

                // Evaluate blob shape for Single-Sphere Protection
                val roiW = (bMaxX - bMinX + 1) + 2
                val roiH = (bMaxY - bMinY + 1) + 2
                val blobMask = Mat(roiH, roiW, CvType.CV_8UC1)
                val bMaskBytes = blobMask.byteData
                for (y in bMinY..bMaxY) {
                    val srcRow = y * cols
                    val dstRow = (y - bMinY + 1) * roiW + 1
                    for (x in bMinX..bMaxX) {
                        if (blobLabels[srcRow + x] == bId) {
                            bMaskBytes[dstRow + (x - bMinX)] = 255.toByte()
                        }
                    }
                }
                Imgproc.findContours(blobMask, preContours, preHierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
                blobMask.release()

                val mainBlobContour = preContours.maxByOrNull { Imgproc.contourArea(it) }
                var isSingleSphere = false
                if (mainBlobContour != null) {
                    val bContourPts = mainBlobContour.toList()
                    val bContourArea = max(Imgproc.contourArea(mainBlobContour), bArea.toDouble())
                    val bEqRadius = sqrt(bContourArea / PI).toFloat()
                    val bPerim = Imgproc.arcLength(mainBlobContour, true)
                    val bCirc = if (bPerim > 0.0) ((4.0 * PI * bContourArea) / (bPerim * bPerim)).coerceIn(0.0, 1.0) else 0.0
                    Imgproc.convexHull(mainBlobContour, preHull)
                    val bHullPts = preHull.toList().mapNotNull { bContourPts.getOrNull(it) }
                    val bHullArea = if (bHullPts.size >= 3) {
                        max(Imgproc.contourArea(MatOfPoint(*bHullPts.toTypedArray())), bContourArea)
                    } else {
                        bContourArea
                    }
                    val bSolid = if (bHullArea > 0.0) (bContourArea / bHullArea).coerceIn(0.0, 1.0) else 1.0
                    isSingleSphere = bCirc >= 0.76 && bSolid >= 0.90 && bEqRadius <= params.maxRadiusPx
                }

                if (isSingleSphere) {
                    // Preserve isolated round particles 1:1 without watershed over-splitting
                    val label = nextParticleLabel++
                    for (y in bMinY..bMaxY) {
                        val rowOff = y * cols
                        for (x in bMinX..bMaxX) {
                            val idx = rowOff + x
                            if (blobLabels[idx] == bId) {
                                markerData[idx] = label
                            }
                        }
                    }
                    continue
                }

                // Multi-peak search restricted to this blob's foreground pixels
                val blobCandidates = ArrayList<PeakCandidate>()
                val scanYStart = max(0, bMinY)
                val scanYEnd = kotlin.math.min(rows - 1, bMaxY)
                val scanXStart = max(0, bMinX)
                val scanXEnd = kotlin.math.min(cols - 1, bMaxX)

                for (y in scanYStart..scanYEnd) {
                    val rowOff = y * cols
                    val yMin = max(0, y - 2)
                    val yMax = kotlin.math.min(rows - 1, y + 2)
                    for (x in scanXStart..scanXEnd) {
                        val idx = rowOff + x
                        if (blobLabels[idx] != bId) continue
                        val v = smoothDist[idx]
                        if (v < minPeakDist) continue

                        var isLocalMax = true
                        val xMin = max(0, x - 2)
                        val xMax = kotlin.math.min(cols - 1, x + 2)
                        outer@ for (ny in yMin..yMax) {
                            val nRow = ny * cols
                            for (nx in xMin..xMax) {
                                if (smoothDist[nRow + nx] > v) {
                                    isLocalMax = false
                                    break@outer
                                }
                            }
                        }
                        if (isLocalMax) {
                            blobCandidates.add(PeakCandidate(x, y, v))
                        }
                    }
                }

                blobCandidates.sortByDescending { it.r }
                val blobPeaks = ArrayList<PeakCandidate>()
                for (cand in blobCandidates) {
                    var suppressed = false
                    for (acc in blobPeaks) {
                        val dx = (cand.x - acc.x).toFloat()
                        val dy = (cand.y - acc.y).toFloat()
                        val distSq = dx * dx + dy * dy
                        val minAllow = kotlin.math.min(cand.r, acc.r) * mergeRatio
                        val coreAllow = max(cand.r, acc.r) * coreSuppressRatio
                        if (distSq < minAllow * minAllow || distSq < coreAllow * coreAllow) {
                            suppressed = true
                            break
                        }
                    }
                    if (!suppressed) {
                        blobPeaks.add(cand)
                    }
                }

                // Guaranteed minimum 1 seed per valid blob so no isolated particle is ever dropped
                if (blobPeaks.isEmpty()) {
                    if (bArea >= minAreaPx) {
                        blobPeaks.add(PeakCandidate(blobBestX[bId], blobBestY[bId], blobMaxDist[bId]))
                    } else {
                        continue
                    }
                }

                if (blobPeaks.size == 1) {
                    val label = nextParticleLabel++
                    for (y in bMinY..bMaxY) {
                        val rowOff = y * cols
                        for (x in bMinX..bMaxX) {
                            val idx = rowOff + x
                            if (blobLabels[idx] == bId) {
                                markerData[idx] = label
                            }
                        }
                    }
                } else {
                    for (peak in blobPeaks) {
                        val label = nextParticleLabel++
                        val seedR = max(1, kotlin.math.min((peak.r * 0.35f).toInt(), 6))
                        val rSq = seedR * seedR
                        val yMin = max(0, peak.y - seedR)
                        val yMax = kotlin.math.min(rows - 1, peak.y + seedR)
                        val xMin = max(0, peak.x - seedR)
                        val xMax = kotlin.math.min(cols - 1, peak.x + seedR)
                        for (ny in yMin..yMax) {
                            val dy = ny - peak.y
                            val rowOff = ny * cols
                            for (nx in xMin..xMax) {
                                val dx = nx - peak.x
                                if (dx * dx + dy * dy <= rSq) {
                                    val nIdx = rowOff + nx
                                    if (blobLabels[nIdx] == bId && markerData[nIdx] == 0) {
                                        markerData[nIdx] = label
                                        seedPixels.add(nIdx)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            preHierarchy.release()

            val numParticles = nextParticleLabel - 2
            if (numParticles <= 0) {
                return@withContext emptyList()
            }

            // Primitive binary max-heap ordered by smoothDist[pixelIdx] descending
            var heap = IntArray(max(256, total / 8))
            var heapSize = 0
            val inQueue = BooleanArray(total)

            fun heapPush(pixelIdx: Int) {
                if (heapSize >= heap.size) {
                    heap = heap.copyOf(heap.size * 2)
                }
                var i = heapSize++
                val prio = smoothDist[pixelIdx]
                while (i > 0) {
                    val parent = (i - 1) ushr 1
                    val pIdx = heap[parent]
                    if (smoothDist[pIdx] >= prio) break
                    heap[i] = pIdx
                    i = parent
                }
                heap[i] = pixelIdx
            }

            fun heapPop(): Int {
                val top = heap[0]
                val last = heap[--heapSize]
                if (heapSize > 0) {
                    var i = 0
                    val prio = smoothDist[last]
                    val half = heapSize ushr 1
                    while (i < half) {
                        var child = (i shl 1) + 1
                        var cIdx = heap[child]
                        val right = child + 1
                        if (right < heapSize && smoothDist[heap[right]] > smoothDist[cIdx]) {
                            child = right
                            cIdx = heap[right]
                        }
                        if (prio >= smoothDist[cIdx]) break
                        heap[i] = cIdx
                        i = child
                    }
                    heap[i] = last
                }
                return top
            }

            fun enqueueNeighbors(idx: Int) {
                val bId = blobLabels[idx]
                val x = idx % cols
                val y = idx / cols
                if (x > 0) {
                    val n = idx - 1
                    if (blobLabels[n] == bId && markerData[n] == 0 && !inQueue[n]) {
                        inQueue[n] = true
                        heapPush(n)
                    }
                }
                if (x + 1 < cols) {
                    val n = idx + 1
                    if (blobLabels[n] == bId && markerData[n] == 0 && !inQueue[n]) {
                        inQueue[n] = true
                        heapPush(n)
                    }
                }
                if (y > 0) {
                    val n = idx - cols
                    if (blobLabels[n] == bId && markerData[n] == 0 && !inQueue[n]) {
                        inQueue[n] = true
                        heapPush(n)
                    }
                }
                if (y + 1 < rows) {
                    val n = idx + cols
                    if (blobLabels[n] == bId && markerData[n] == 0 && !inQueue[n]) {
                        inQueue[n] = true
                        heapPush(n)
                    }
                }
            }

            for (sIdx in seedPixels) {
                enqueueNeighbors(sIdx)
            }

            while (heapSize > 0) {
                val idx = heapPop()
                if (markerData[idx] != 0) continue

                val bId = blobLabels[idx]
                val x = idx % cols
                val y = idx / cols
                var foundLabel = 0
                var conflict = false

                if (x > 0 && blobLabels[idx - 1] == bId) {
                    val l = markerData[idx - 1]
                    if (l >= 2) foundLabel = l
                }
                if (x + 1 < cols && blobLabels[idx + 1] == bId) {
                    val l = markerData[idx + 1]
                    if (l >= 2) {
                        if (foundLabel == 0) foundLabel = l else if (foundLabel != l) conflict = true
                    }
                }
                if (!conflict && y > 0 && blobLabels[idx - cols] == bId) {
                    val l = markerData[idx - cols]
                    if (l >= 2) {
                        if (foundLabel == 0) foundLabel = l else if (foundLabel != l) conflict = true
                    }
                }
                if (!conflict && y + 1 < rows && blobLabels[idx + cols] == bId) {
                    val l = markerData[idx + cols]
                    if (l >= 2) {
                        if (foundLabel == 0) foundLabel = l else if (foundLabel != l) conflict = true
                    }
                }

                if (conflict) {
                    markerData[idx] = -1
                } else if (foundLabel >= 2) {
                    markerData[idx] = foundLabel
                    enqueueNeighbors(idx)
                }
            }

            // =========================================================================
            // STEP 5: Single-Pass BBox Extraction, Edge Exclusion & Shape Filters
            // =========================================================================
            val counts = IntArray(numParticles)
            val minXs = IntArray(numParticles) { Int.MAX_VALUE }
            val minYs = IntArray(numParticles) { Int.MAX_VALUE }
            val maxXs = IntArray(numParticles) { Int.MIN_VALUE }
            val maxYs = IntArray(numParticles) { Int.MIN_VALUE }

            for (y in 0 until rows) {
                val rowOff = y * cols
                for (x in 0 until cols) {
                    val lbl = markerData[rowOff + x]
                    if (lbl >= 2) {
                        val pIdx = lbl - 2
                        if (pIdx in 0 until numParticles) {
                            counts[pIdx]++
                            if (x < minXs[pIdx]) minXs[pIdx] = x
                            if (x > maxXs[pIdx]) maxXs[pIdx] = x
                            if (y < minYs[pIdx]) minYs[pIdx] = y
                            if (y > maxYs[pIdx]) maxYs[pIdx] = y
                        }
                    }
                }
            }

            val minCircularity = params.circularityThreshold.coerceIn(0.05f, 0.95f).toDouble()
            val minSolidity = params.solidityThreshold.coerceIn(0.3f, 0.95f).toDouble()

            val detectedParticles = ArrayList<ParticleRecord>()
            var nextId = 1

            val hierarchy = Mat()
            val contours = ArrayList<MatOfPoint>()
            val hullIndices = MatOfInt()

            for (pIdx in 0 until numParticles) {
                val pixelCount = counts[pIdx]
                if (pixelCount < minAreaPx * 0.5) continue

                val minX = minXs[pIdx]
                val maxX = maxXs[pIdx]
                val minY = minYs[pIdx]
                val maxY = maxYs[pIdx]

                // Strict 1px edge check (plus pre-erosion border check so 2-3px interior particles are kept)
                if (params.excludeEdges) {
                    val touchesLeft = minX <= 0 ||
                        (minX == 1 && (minY..maxY).any { y -> (binaryBytes[y * cols].toInt() and 0xFF) != 0 })
                    val touchesTop = minY <= 0 ||
                        (minY == 1 && (minX..maxX).any { x -> (binaryBytes[x].toInt() and 0xFF) != 0 })
                    val touchesRight = maxX >= cols - 1 ||
                        (maxX == cols - 2 && (minY..maxY).any { y -> (binaryBytes[y * cols + (cols - 1)].toInt() and 0xFF) != 0 })
                    val touchesBottom = maxY >= rows - 1 ||
                        (maxY == rows - 2 && (minX..maxX).any { x -> (binaryBytes[(rows - 1) * cols + x].toInt() and 0xFF) != 0 })
                    if (touchesLeft || touchesTop || touchesRight || touchesBottom) {
                        continue
                    }
                }

                val roiW = (maxX - minX + 1) + 2
                val roiH = (maxY - minY + 1) + 2
                val localMask = Mat(roiH, roiW, CvType.CV_8UC1)
                val localBytes = localMask.byteData
                val targetLabel = pIdx + 2
                for (y in minY..maxY) {
                    val srcRow = y * cols
                    val dstRow = (y - minY + 1) * roiW + 1
                    for (x in minX..maxX) {
                        if (markerData[srcRow + x] == targetLabel) {
                            localBytes[dstRow + (x - minX)] = 255.toByte()
                        }
                    }
                }

                Imgproc.findContours(
                    localMask,
                    contours,
                    hierarchy,
                    Imgproc.RETR_EXTERNAL,
                    Imgproc.CHAIN_APPROX_SIMPLE
                )
                localMask.release()

                val bestLocalContour = contours.maxByOrNull { Imgproc.contourArea(it) } ?: continue
                val offsetX = (minX - 1).toDouble()
                val offsetY = (minY - 1).toDouble()
                val contourPts = bestLocalContour.toList().map { pt ->
                    Point(pt.x + offsetX, pt.y + offsetY)
                }
                val bestContour = MatOfPoint(*contourPts.toTypedArray())

                val contourAreaPx = max(Imgproc.contourArea(bestContour), pixelCount.toDouble())
                if (contourAreaPx < minAreaPx || contourAreaPx > maxAreaPx) continue

                val equivalentDiameterPx = (2.0 * sqrt(contourAreaPx / PI)).toFloat()
                val equivalentRadiusPx = equivalentDiameterPx / 2.0f
                if (equivalentRadiusPx < params.minRadiusPx || equivalentRadiusPx > params.maxRadiusPx * 1.4f) {
                    continue
                }

                // Exact Circularity Filter: 4 * PI * Area / Perimeter^2
                val perimeter = Imgproc.arcLength(bestContour, true)
                val circularity = if (perimeter > 0.0) {
                    ((4.0 * PI * contourAreaPx) / (perimeter * perimeter)).coerceIn(0.0, 1.0)
                } else {
                    0.0
                }
                if (circularity < minCircularity) continue

                // Solidity Filter: ContourArea / ConvexHullArea
                Imgproc.convexHull(bestContour, hullIndices)
                val hullPts = hullIndices.toList().mapNotNull { contourPts.getOrNull(it) }
                val hullArea = if (hullPts.size >= 3) {
                    max(Imgproc.contourArea(MatOfPoint(*hullPts.toTypedArray())), contourAreaPx)
                } else {
                    contourAreaPx
                }
                val solidity = if (hullArea > 0.0) (contourAreaPx / hullArea).coerceIn(0.0, 1.0) else 1.0
                if (solidity < minSolidity) continue

                val m = Imgproc.moments(bestContour)
                val cx = if (m.m00 > 1e-3) (m.m10 / m.m00).toFloat() else contourPts.map { it.x }.average().toFloat()
                val cy = if (m.m00 > 1e-3) (m.m01 / m.m00).toFloat() else contourPts.map { it.y }.average().toFloat()

                val bbox = Imgproc.boundingRect(bestContour)
                val particleRect = RectF(
                    bbox.x.toFloat(),
                    bbox.y.toFloat(),
                    (bbox.x + bbox.width).toFloat(),
                    (bbox.y + bbox.height).toFloat()
                )
                val isExcluded = params.exclusionZones.any { zone ->
                    zone.contains(cx, cy) || RectF.intersects(zone, particleRect)
                }
                if (isExcluded) continue

                val pxPerNm = pixelsPerUnit.toDouble()
                val areaNm2 = contourAreaPx / (pxPerNm * pxPerNm)
                val diameterNm = (2.0 * sqrt(areaNm2 / PI)).toFloat()

                val outlineOffsets = contourPts.map { pt ->
                    Offset(pt.x.toFloat(), pt.y.toFloat())
                }

                detectedParticles.add(
                    ParticleRecord(
                        id = nextId++,
                        x = cx,
                        y = cy,
                        radiusPx = equivalentRadiusPx,
                        diameterRealWorld = diameterNm,
                        isManual = false,
                        areaPx = contourAreaPx.toFloat(),
                        contourPoints = outlineOffsets,
                        circularity = circularity.toFloat(),
                        solidity = solidity.toFloat()
                    )
                )
            }

            hierarchy.release()
            detectedParticles
        } finally {
            srcMat.release()
            grayMat.release()
            denoisedMat.release()
            binaryMat.release()
            openedMask.release()
            mask.release()
            dist.release()
        }
    }

    /**
     * STEP 5: Manual Freehand Lasso Tool Converter.
     * Converts a user-drawn closed freehand path (in bitmap coordinates) into an OpenCV `MatOfPoint` contour,
     * calculates its exact pixel area via `Imgproc.contourArea(contour)`, and computes its Equivalent Diameter:
     * `Area_nm2 = contourArea / (pxPerNm * pxPerNm)`
     * `Diameter_nm = 2 * sqrt(Area_nm2 / PI)`.
     */
    fun createParticleFromLasso(
        lassoBitmapPoints: List<Offset>,
        nextId: Int,
        pixelsPerUnit: Float
    ): ParticleRecord? {
        if (lassoBitmapPoints.size < 3 || pixelsPerUnit <= 0f) return null

        val cvPoints = lassoBitmapPoints.map { Point(it.x.toDouble(), it.y.toDouble()) }
        val contour = MatOfPoint(*cvPoints.toTypedArray())
        val contourArea = Imgproc.contourArea(contour)
        if (contourArea < 4.0) return null

        val equivalentDiameterPx = (2.0 * sqrt(contourArea / PI)).toFloat()
        val equivalentRadiusPx = equivalentDiameterPx / 2.0f

        val pxPerNm = pixelsPerUnit.toDouble()
        val areaNm2 = contourArea / (pxPerNm * pxPerNm)
        val diameterNm = (2.0 * sqrt(areaNm2 / PI)).toFloat()

        val moments = Imgproc.moments(contour)
        val cx = if (moments.m00 > 1e-3) {
            (moments.m10 / moments.m00).toFloat()
        } else {
            lassoBitmapPoints.map { it.x }.average().toFloat()
        }
        val cy = if (moments.m00 > 1e-3) {
            (moments.m01 / moments.m00).toFloat()
        } else {
            lassoBitmapPoints.map { it.y }.average().toFloat()
        }

        return ParticleRecord(
            id = nextId,
            x = cx,
            y = cy,
            radiusPx = equivalentRadiusPx,
            diameterRealWorld = diameterNm,
            isManual = true,
            areaPx = contourArea.toFloat(),
            contourPoints = lassoBitmapPoints.toList(),
            manualShapeType = "LASSO"
        )
    }

    /**
     * Computes statistics summary from a list of detected particles.
     */
    fun computeSummary(
        particles: List<ParticleRecord>,
        unit: String,
        pixelsPerUnit: Float
    ): ParticleAnalysisSummary {
        if (particles.isEmpty()) {
            return ParticleAnalysisSummary(
                particles = emptyList(),
                count = 0,
                meanDiameter = 0f,
                stdDevDiameter = 0f,
                minDiameter = 0f,
                maxDiameter = 0f,
                unit = unit,
                pixelsPerUnit = pixelsPerUnit
            )
        }

        val diameters = particles.map { it.diameterRealWorld }
        val mean = diameters.average().toFloat()
        val variance = diameters.map { (it - mean) * (it - mean) }.average()
        val stdDev = sqrt(variance).toFloat()
        val minD = diameters.minOrNull() ?: 0f
        val maxD = diameters.maxOrNull() ?: 0f

        return ParticleAnalysisSummary(
            particles = particles,
            count = particles.size,
            meanDiameter = mean,
            stdDevDiameter = stdDev,
            minDiameter = minD,
            maxDiameter = maxD,
            unit = unit,
            pixelsPerUnit = pixelsPerUnit
        )
    }

    /**
     * Generates a standard CSV report string for lab record export.
     */
    fun generateCsv(summary: ParticleAnalysisSummary): String {
        return buildString {
            appendLine("Particle_ID,Center_X_px,Center_Y_px,Radius_px,Diameter_${summary.unit},Type")
            summary.particles.forEach { p ->
                val typeStr = if (!p.isManual) {
                    "Auto"
                } else {
                    when (p.manualShapeType.uppercase()) {
                        "LINE" -> "Manual-Line"
                        "CIRCLE" -> "Manual-Circle"
                        "LASSO" -> "Manual-Lasso"
                        else -> "Manual"
                    }
                }
                appendLine("${p.id},${"%.1f".format(p.x)},${"%.1f".format(p.y)},${"%.2f".format(p.radiusPx)},${"%.3f".format(p.diameterRealWorld)},$typeStr")
            }
            appendLine()
            appendLine("# Summary Statistics")
            appendLine("# Total Count: ${summary.count}")
            appendLine("# Mean Diameter: ${"%.3f".format(summary.meanDiameter)} ${summary.unit}")
            appendLine("# Standard Deviation: ${"%.3f".format(summary.stdDevDiameter)} ${summary.unit}")
            appendLine("# Min Diameter: ${"%.3f".format(summary.minDiameter)} ${summary.unit}")
            appendLine("# Max Diameter: ${"%.3f".format(summary.maxDiameter)} ${summary.unit}")
            appendLine("# Calibration Factor: ${"%.4f".format(summary.pixelsPerUnit)} px/${summary.unit}")
        }
    }
}
