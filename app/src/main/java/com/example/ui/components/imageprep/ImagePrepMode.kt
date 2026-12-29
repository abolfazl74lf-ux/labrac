package com.example.ui.components.imageprep

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

/**
 * Scientific preprocessing mode governing color preservation, optional scan enhancement,
 * and output file format across all image-based tools in LabRAC.
 */
enum class ImagePrepMode {
    /**
     * For Colorimetry, pH strips, RGB/Lab/HSV sensors:
     * geometric crop/dewarp ONLY, strict True Color lock, lossless PNG output.
     */
    COLOR_ACCURATE,

    /**
     * For FT-IR, Raman, XRD, UV-Vis, NMR, CV charts:
     * geometric crop/dewarp + optional Scan Contrast Enhance.
     */
    CHART_OR_SPECTRUM,

    /**
     * General lab photos (microscopy, gels, samples):
     * geometric crop/dewarp + optional enhance (off by default).
     */
    GENERAL;

    val allowsScanEnhance: Boolean
        get() = this != COLOR_ACCURATE

    val usesLosslessPng: Boolean
        get() = this == COLOR_ACCURATE

    val importReviewSubtitle: String
        get() = when (this) {
            COLOR_ACCURATE -> "Crop margins or straighten angled strips/samples without altering true colors."
            CHART_OR_SPECTRUM -> "Straighten angled photos or crop margins for accurate calibration."
            GENERAL -> "Crop margins or straighten angled lab photos before analysis."
        }
}

/**
 * Interactive geometry editing mode inside [LabImageEditorDialog].
 */
enum class ImageCropMode {
    PERSPECTIVE,
    RECT_CROP
}

/**
 * Four normalized corner points (0f..1f) ordered clockwise: Top-Left, Top-Right, Bottom-Right, Bottom-Left.
 */
data class NormQuad(
    val tl: Offset = Offset(0.06f, 0.06f),
    val tr: Offset = Offset(0.94f, 0.06f),
    val br: Offset = Offset(0.94f, 0.94f),
    val bl: Offset = Offset(0.06f, 0.94f)
) {
    fun asList(): List<Offset> = listOf(tl, tr, br, bl)

    /**
     * Bilinearly interpolates a point inside the quadrilateral for perspective gridlines.
     * [u] runs left-to-right (0f..1f), [v] runs top-to-bottom (0f..1f).
     */
    fun bilerp(u: Float, v: Float): Offset {
        val topX = tl.x + (tr.x - tl.x) * u
        val topY = tl.y + (tr.y - tl.y) * u
        val botX = bl.x + (br.x - bl.x) * u
        val botY = bl.y + (br.y - bl.y) * u
        return Offset(
            x = topX + (botX - topX) * v,
            y = topY + (botY - topY) * v
        )
    }

    /**
     * Converts this quad into its axis-aligned bounding rectangle clamped to [0f..1f].
     */
    fun toBoundingRectQuad(minSpan: Float = 0.08f): NormQuad {
        val xs = listOf(tl.x, tr.x, br.x, bl.x)
        val ys = listOf(tl.y, tr.y, br.y, bl.y)
        var left = (xs.minOrNull() ?: 0f).coerceIn(0f, 1f - minSpan)
        var right = (xs.maxOrNull() ?: 1f).coerceIn(left + minSpan, 1f)
        var top = (ys.minOrNull() ?: 0f).coerceIn(0f, 1f - minSpan)
        var bottom = (ys.maxOrNull() ?: 1f).coerceIn(top + minSpan, 1f)
        if (right - left < minSpan) {
            left = 0.06f
            right = 0.94f
        }
        if (bottom - top < minSpan) {
            top = 0.06f
            bottom = 0.94f
        }
        return NormQuad(
            tl = Offset(left, top),
            tr = Offset(right, top),
            br = Offset(right, bottom),
            bl = Offset(left, bottom)
        )
    }

    /**
     * Checks whether all corners stay strictly convex in clockwise screen coordinates
     * (y pointing downward) and enclose a meaningful minimum area.
     */
    fun isStrictlyConvex(minArea: Float = 0.004f): Boolean {
        val pts = asList()
        if (pts.any { it.x !in 0f..1f || it.y !in 0f..1f }) return false

        // All consecutive edge cross products must be strictly positive in screen coordinates (CW)
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val c = pts[(i + 2) % 4]
            val abX = b.x - a.x
            val abY = b.y - a.y
            val bcX = c.x - b.x
            val bcY = c.y - b.y
            val cross = abX * bcY - abY * bcX
            if (cross <= 1e-4f) return false
        }

        // Shoelace area guard
        var sum = 0f
        for (i in 0 until 4) {
            val p1 = pts[i]
            val p2 = pts[(i + 1) % 4]
            sum += p1.x * p2.y - p2.x * p1.y
        }
        return abs(sum) * 0.5f >= minArea
    }

    companion object {
        val DEFAULT = NormQuad()
        val FULL = NormQuad(
            tl = Offset(0f, 0f),
            tr = Offset(1f, 0f),
            br = Offset(1f, 1f),
            bl = Offset(0f, 1f)
        )
    }
}

/**
 * Complete geometric and visual parameters applied by [LabImageProcessor].
 */
data class ImagePrepParams(
    val mode: ImagePrepMode = ImagePrepMode.GENERAL,
    val cropMode: ImageCropMode = ImageCropMode.PERSPECTIVE,
    val quad: NormQuad = NormQuad.DEFAULT,
    val rotate90Steps: Int = 0,
    val fineTiltDeg: Float = 0f,
    val enhanceScan: Boolean = false
) {
    /** Enforces scientific color-accuracy lock even if a caller passes `enhanceScan = true`. */
    val effectiveEnhanceScan: Boolean
        get() = mode.allowsScanEnhance && enhanceScan
}
