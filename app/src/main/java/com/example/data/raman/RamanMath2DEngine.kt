package com.example.data.raman

import com.example.data.ir.IrCalibrationAxis
import kotlin.math.abs

/**
 * 2D Y-axis calibration parameters layered cleanly on top of the shared [IrCalibrationAxis]
 * without modifying any shared IR model classes.
 *
 * Uses a 3-point affine frame matching XRD Phase Analyzer:
 * - Origin: (axis.startAnchor.normalizedX, axis.resolvedStartY()) -> (leftShift, iMin)
 * - X-Max:  (axis.endAnchor.normalizedX,   axis.resolvedEndY())   -> (rightShift, iMin)
 * - Y-Max:  (yMaxAnchorX,                  yMaxAnchorY)           -> (leftShift, iMax)
 */
data class RamanCalibration2D(
    val iMin: Float = 0f,
    val iMax: Float = 100f,
    val yMaxAnchorX: Float = 0.08f,
    val yMaxAnchorY: Float = 0.08f,
    val autoNormalize: Boolean = true
) {
    /** Safe non-zero intensity span (`iMax - iMin`). */
    val intensitySpan: Float
        get() = (iMax - iMin).takeIf { it.isFinite() && abs(it) > 1e-4f } ?: 100f

    /** True when the user customized `I Min` or `I Max` away from the default 0..100% scale. */
    val isCustomCountsScale: Boolean
        get() = abs(iMin) > 0.01f || abs(iMax - 100f) > 0.01f
}

/**
 * Selectable calibration crosshair handle in Raman 2D Calibrate mode.
 */
enum class RamanCalHandle2D(val label: String) {
    ORIGIN("Origin"),
    X_MAX("X-Max"),
    Y_MAX("Y-Max"),
    SPLIT("Split")
}

/**
 * Sort order for the Extracted Peaks Summary table below the Raman digitizer canvas.
 */
enum class RamanPeakSortMode(val label: String) {
    SHIFT_ASC("cm⁻¹"),
    INTENSITY_DESC("I/I₀ %")
}

/**
 * Resolved 2D Raman peak pin containing calibrated shift, raw intensity, and relative I/I₀ %.
 */
data class RamanPeakPin(
    val id: String,
    val shift: Float,
    val intensity: Float,
    val relIntensity: Float,
    val normX: Float,
    val normY: Float
)

/**
 * Pure-Kotlin 3-point affine geometry engine for Raman 2D axis calibration,
 * apex peak-tip intensity extraction, and calibrated overlay stick projection.
 */
object RamanCalibration2DEngine {

    private const val MIN_DET = 1e-6f

    /**
     * Converts normalized image coordinates `(nx, ny)` into plot-frame coordinates `(u, v)`
     * where:
     * - `(0, 0)` is Origin `(Left, I Min)`
     * - `(1, 0)` is X-Max `(Right, I Min)`
     * - `(0, 1)` is Y-Max `(Left, I Max)`
     */
    fun normToPlot(
        nx: Float,
        ny: Float,
        axis: IrCalibrationAxis,
        cal2d: RamanCalibration2D
    ): Pair<Float, Float> {
        val ox = axis.startAnchor.normalizedX
        val oy = axis.resolvedStartY()
        val xx = axis.endAnchor.normalizedX - ox
        val xy = axis.resolvedEndY() - oy
        val yx = cal2d.yMaxAnchorX - ox
        val yy = cal2d.yMaxAnchorY - oy

        val det = xx * yy - xy * yx
        val dx = nx - ox
        val dy = ny - oy

        return if (abs(det) > MIN_DET && det.isFinite()) {
            val u = (dx * yy - dy * yx) / det
            val v = (xx * dy - xy * dx) / det
            Pair(
                if (u.isFinite()) u else 0f,
                if (v.isFinite()) v else 0f
            )
        } else {
            val fallbackU = if (abs(xx) > 1e-5f) dx / xx else 0f
            val fallbackV = if (abs(yy) > 1e-5f) dy / yy else 0f
            Pair(
                if (fallbackU.isFinite()) fallbackU else 0f,
                if (fallbackV.isFinite()) fallbackV else 0f
            )
        }
    }

    /**
     * Converts plot-frame coordinates `(u, v)` back to normalized image coordinates `(nx, ny)`.
     */
    fun plotToNorm(
        u: Float,
        v: Float,
        axis: IrCalibrationAxis,
        cal2d: RamanCalibration2D,
        clampToImage: Boolean = false
    ): Pair<Float, Float> {
        val ox = axis.startAnchor.normalizedX
        val oy = axis.resolvedStartY()
        val xx = axis.endAnchor.normalizedX - ox
        val xy = axis.resolvedEndY() - oy
        val yx = cal2d.yMaxAnchorX - ox
        val yy = cal2d.yMaxAnchorY - oy

        val nx = ox + u * xx + v * yx
        val ny = oy + u * xy + v * yy
        return if (clampToImage) {
            Pair(
                (if (nx.isFinite()) nx else 0.5f).coerceIn(0f, 1f),
                (if (ny.isFinite()) ny else 0.5f).coerceIn(0f, 1f)
            )
        } else {
            Pair(
                if (nx.isFinite()) nx else 0.5f,
                if (ny.isFinite()) ny else 0.5f
            )
        }
    }

    /**
     * Computes the calibrated Raman shift (`cm⁻¹`) at normalized point `(nx, ny)`.
     * Supports both 2-point linear and optional 3-point split X-axis calibration.
     */
    fun calculateShift2D(
        nx: Float,
        ny: Float,
        axis: IrCalibrationAxis,
        cal2d: RamanCalibration2D
    ): Float {
        val (uRaw, _) = normToPlot(nx, ny, axis, cal2d)
        val startShift = axis.startAnchor.wavenumber
        val endShift = axis.endAnchor.wavenumber
        val mid = axis.midAnchor

        val rawShift = if (mid != null) {
            val (uMidRaw, _) = normToPlot(mid.normalizedX, axis.resolvedMidY(), axis, cal2d)
            if (uMidRaw in 0.01f..0.99f) {
                if (uRaw <= uMidRaw) {
                    val t = uRaw / uMidRaw
                    startShift + t * (mid.wavenumber - startShift)
                } else {
                    val t = (uRaw - uMidRaw) / (1f - uMidRaw)
                    mid.wavenumber + t * (endShift - mid.wavenumber)
                }
            } else {
                startShift + uRaw * (endShift - startShift)
            }
        } else {
            startShift + uRaw * (endShift - startShift)
        }

        val minBound = minOf(startShift, endShift) - abs(endShift - startShift) * 0.1f
        val maxBound = maxOf(startShift, endShift) + abs(endShift - startShift) * 0.1f
        return if (rawShift.isFinite()) {
            rawShift.coerceIn(minBound.coerceAtLeast(0f), maxBound)
        } else {
            startShift
        }
    }

    /**
     * Converts a Raman shift (`cm⁻¹`) to plot-frame coordinate `u` in `[0, 1]` (or extrapolated),
     * honoring optional 3-point split X-axis calibration.
     */
    fun shiftToPlotU(
        shift: Float,
        axis: IrCalibrationAxis,
        cal2d: RamanCalibration2D
    ): Float {
        val startShift = axis.startAnchor.wavenumber
        val endShift = axis.endAnchor.wavenumber
        val totalSpan = endShift - startShift
        if (abs(totalSpan) < 1e-4f) return 0f

        val mid = axis.midAnchor
        if (mid != null) {
            val (uMid, _) = normToPlot(mid.normalizedX, axis.resolvedMidY(), axis, cal2d)
            val leftSpan = mid.wavenumber - startShift
            val rightSpan = endShift - mid.wavenumber
            if (uMid in 0.01f..0.99f && abs(leftSpan) > 1e-3f && abs(rightSpan) > 1e-3f) {
                val increasing = endShift > startShift
                val inFirstHalf = if (increasing) shift <= mid.wavenumber else shift >= mid.wavenumber
                return if (inFirstHalf) {
                    ((shift - startShift) / leftSpan) * uMid
                } else {
                    uMid + ((shift - mid.wavenumber) / rightSpan) * (1f - uMid)
                }
            }
        }

        return (shift - startShift) / totalSpan
    }

    /**
     * Computes the calibrated Y intensity at normalized image coordinates `(nx, ny)`.
     * Clamped cleanly to `[min(iMin, iMax), max(iMin, iMax)]`.
     */
    fun calculateIntensity(
        nx: Float,
        ny: Float,
        axis: IrCalibrationAxis,
        cal2d: RamanCalibration2D
    ): Float {
        val (_, vRaw) = normToPlot(nx, ny, axis, cal2d)
        val v = vRaw.coerceIn(0f, 1f)
        val value = cal2d.iMin + v * cal2d.intensitySpan
        return if (value.isFinite()) value else cal2d.iMin
    }

    /**
     * Projects a calibrated `(shift, intensity)` pair back to normalized image coordinates `(nx, ny)`.
     */
    fun projectToNormalized(
        shift: Float,
        intensity: Float,
        axis: IrCalibrationAxis,
        cal2d: RamanCalibration2D,
        clampToImage: Boolean = true
    ): Pair<Float, Float> {
        val u = shiftToPlotU(shift, axis, cal2d)
        val v = ((intensity - cal2d.iMin) / cal2d.intensitySpan).coerceIn(0f, 1f)
        return plotToNorm(u, v, axis, cal2d, clampToImage = clampToImage)
    }

    /**
     * Computes relative `I/I₀ (%)` (`0..100`) for each pin.
     * - When [autoNormalize] is `true`, the strongest peak above `iMin` becomes `100%`.
     * - When [autoNormalize] is `false`, intensities are scaled directly against `[iMin, iMax]`.
     */
    fun computeRelativeIntensities(
        rawIntensities: Map<String, Float>,
        iMin: Float,
        iMax: Float,
        autoNormalize: Boolean
    ): Map<String, Float> {
        if (rawIntensities.isEmpty()) return emptyMap()
        val span = (iMax - iMin).takeIf { it.isFinite() && abs(it) > 1e-4f } ?: 100f
        if (!autoNormalize) {
            return rawIntensities.mapValues { (_, raw) ->
                val safeRaw = if (raw.isFinite()) raw else iMin
                (((safeRaw - iMin) / span) * 100f).coerceIn(0f, 100f)
            }
        }

        val shifted = rawIntensities.mapValues { (_, raw) ->
            val safeRaw = if (raw.isFinite()) raw else iMin
            if (span > 0f) (safeRaw - iMin).coerceAtLeast(0f) else (iMin - safeRaw).coerceAtLeast(0f)
        }
        val maxVal = shifted.values.maxOrNull() ?: 0f
        if (maxVal <= 1e-4f) {
            return shifted.mapValues { 0f }
        }
        return shifted.mapValues { (_, v) ->
            ((v / maxVal) * 100f).coerceIn(0f, 100f)
        }
    }

    /**
     * Helper for building a default tilted/orthogonal Y-Max crosshair directly above the Origin anchor.
     */
    fun defaultYMaxAnchor(
        originX: Float,
        originY: Float,
        defaultTopY: Float = 0.08f
    ): Pair<Float, Float> {
        val safeX = originX.coerceIn(0.02f, 0.98f)
        val safeY = minOf(defaultTopY, originY - 0.12f).coerceIn(0.03f, 0.90f)
        return Pair(safeX, safeY)
    }

    /**
     * Formats a calibrated intensity concisely (e.g., `4850` for counts or `98%` for default 0..100%).
     */
    fun formatIntensityValue(value: Float, isCustomScale: Boolean): String {
        val safe = if (value.isFinite()) value else 0f
        return if (!isCustomScale) {
            "${safe.toInt()}%"
        } else if (abs(safe) >= 100f) {
            "%.0f".format(safe)
        } else {
            "%.1f".format(safe)
        }
    }
}
