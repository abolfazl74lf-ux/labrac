package com.example.ui.calculators.uvvis

import android.graphics.Bitmap
import kotlin.math.abs

/** Top-level tabs for the UV-Vis Analyzer tool. */
enum class UvVisTab(val title: String) {
    DIGITIZER("UV-Vis Digitizer"),
    TAUC_PLOT("Tauc Plot & Eg"),
    LIBRARY("UV-Vis Library")
}

/** Interactive canvas modes on Tab 1. */
enum class UvVisMode(val label: String) {
    CALIBRATE("Calibrate"),
    TRACE("Trace"),
    ADJUST("Adjust"),
    PEAKS("Peaks")
}

/** Physical quantity represented on the spectrum image's Y-axis. */
enum class YAxisQuantity(
    val chipLabel: String,
    val shortSymbol: String,
    val unitLabel: String,
    val defaultMin: Double,
    val defaultMax: Double
) {
    ABSORBANCE("Absorbance (A)", "A", "", 0.0, 2.0),
    TRANSMITTANCE("Transmittance (%T)", "%T", "%", 0.0, 100.0),
    REFLECTANCE("Reflectance (%R)", "%R", "%", 0.0, 100.0)
}

/** Editable bounds for the 2D UV-Vis axis calibration dialog. */
enum class AxisBoundField(val title: String, val unitSuffix: String) {
    LAMBDA_MIN("Minimum Wavelength (λ Min)", "nm"),
    LAMBDA_MAX("Maximum Wavelength (λ Max)", "nm"),
    Y_MIN("Minimum Y Value (Y Min)", ""),
    Y_MAX("Maximum Y Value (Y Max)", "")
}

/** The 3 linked draggable calibration pins defining the 2D plot rectangle. */
enum class CalibrationCorner(val shortLabel: String) {
    ORIGIN("Origin"),
    X_MAX("X-Max"),
    Y_MAX("Y-Max")
}

/** Normalized image coordinates in [0f, 1f] relative to the loaded bitmap bounds. */
data class UvVisNormalizedPoint(
    val u: Float,
    val v: Float
)

/** Calibrated data-space point converted from the image canvas. */
data class UvVisDataPoint(
    val wavelengthNm: Double,
    val yValue: Double
)

/**
 * 2D axis calibration stored in normalized bitmap coordinates (u = horizontal 0..1, v = vertical 0..1 top-to-bottom).
 *
 * The 3 linked pins define:
 * - [origin]: (λ Min, Y Min) at the bottom-left corner of the axes.
 * - [xMax]:   (λ Max, Y Min) at the bottom-right end of the X-axis.
 * - [yMax]:   (λ Min, Y Max) at the top-left end of the Y-axis.
 *
 * Using vector projection along (xMax - origin) and (yMax - origin) allows exact conversion
 * of any image pixel (u, v) into (wavelength_nm, y_value) even if a scanned photo is slightly tilted.
 */
data class UvVisCalibration2D(
    val origin: UvVisNormalizedPoint = UvVisNormalizedPoint(
        u = UvVisSampleSpectrumGenerator.PLOT_LEFT_NORM,
        v = UvVisSampleSpectrumGenerator.PLOT_BOTTOM_NORM
    ),
    val xMax: UvVisNormalizedPoint = UvVisNormalizedPoint(
        u = UvVisSampleSpectrumGenerator.PLOT_RIGHT_NORM,
        v = UvVisSampleSpectrumGenerator.PLOT_BOTTOM_NORM
    ),
    val yMax: UvVisNormalizedPoint = UvVisNormalizedPoint(
        u = UvVisSampleSpectrumGenerator.PLOT_LEFT_NORM,
        v = UvVisSampleSpectrumGenerator.PLOT_TOP_NORM
    ),
    val lambdaMinNm: Double = 200.0,
    val lambdaMaxNm: Double = 800.0,
    val yMin: Double = 0.0,
    val yMaxVal: Double = 2.0
) {
    /**
     * Converts a normalized bitmap point (u, v) to calibrated physical coordinates (wavelengthNm, yValue).
     * Returns null if the calibration axes are degenerate (collinear or zero-length).
     */
    fun normalizedToData(u: Float, v: Float): UvVisDataPoint? {
        val ux = (xMax.u - origin.u).toDouble()
        val uy = (xMax.v - origin.v).toDouble()
        val vx = (yMax.u - origin.u).toDouble()
        val vy = (yMax.v - origin.v).toDouble()

        val det = ux * vy - uy * vx
        if (abs(det) < 1e-7) return null

        val dx = u.toDouble() - origin.u.toDouble()
        val dy = v.toDouble() - origin.v.toDouble()

        val tx = (dx * vy - dy * vx) / det
        val ty = (ux * dy - uy * dx) / det

        val lambda = lambdaMinNm + tx * (lambdaMaxNm - lambdaMinNm)
        val y = yMin + ty * (yMaxVal - yMin)
        return UvVisDataPoint(wavelengthNm = lambda, yValue = y)
    }

    /**
     * Converts a physical data point (wavelengthNm, yValue) back into normalized bitmap coordinates (u, v).
     */
    fun dataToNormalized(wavelengthNm: Double, yValue: Double): UvVisNormalizedPoint? {
        val lambdaSpan = lambdaMaxNm - lambdaMinNm
        val ySpan = yMaxVal - yMin
        if (abs(lambdaSpan) < 1e-9 || abs(ySpan) < 1e-9) return null

        val tx = ((wavelengthNm - lambdaMinNm) / lambdaSpan).toFloat()
        val ty = ((yValue - yMin) / ySpan).toFloat()

        val u = origin.u + tx * (xMax.u - origin.u) + ty * (yMax.u - origin.u)
        val v = origin.v + tx * (xMax.v - origin.v) + ty * (yMax.v - origin.v)
        return UvVisNormalizedPoint(u, v)
    }

    /** Fourth corner of the calibrated parallelogram (λ Max, Y Max). */
    val topRightCorner: UvVisNormalizedPoint
        get() = UvVisNormalizedPoint(
            u = xMax.u + (yMax.u - origin.u),
            v = xMax.v + (yMax.v - origin.v)
        )

    /**
     * Returns an updated [UvVisCalibration2D] when moving one of the 3 linked pins,
     * keeping the calibrated plot rectangle orthogonal and preventing axis collapse.
     */
    fun withMovedPin(corner: CalibrationCorner, target: UvVisNormalizedPoint): UvVisCalibration2D {
        val u = target.u.coerceIn(0f, 1f)
        val v = target.v.coerceIn(0f, 1f)
        val minSpan = 0.08f
        return when (corner) {
            CalibrationCorner.ORIGIN -> {
                val clampedU = u.coerceAtMost((xMax.u - minSpan).coerceAtLeast(0f))
                val clampedV = v.coerceAtLeast((yMax.v + minSpan).coerceAtMost(1f))
                copy(
                    origin = UvVisNormalizedPoint(clampedU, clampedV),
                    xMax = UvVisNormalizedPoint(xMax.u, clampedV),
                    yMax = UvVisNormalizedPoint(clampedU, yMax.v)
                )
            }
            CalibrationCorner.X_MAX -> {
                val clampedU = u.coerceAtLeast((origin.u + minSpan).coerceAtMost(1f))
                copy(
                    xMax = UvVisNormalizedPoint(clampedU, origin.v)
                )
            }
            CalibrationCorner.Y_MAX -> {
                val clampedV = v.coerceAtMost((origin.v - minSpan).coerceAtLeast(0f))
                copy(
                    yMax = UvVisNormalizedPoint(origin.u, clampedV)
                )
            }
        }
    }
}

/** Draggable control node defining the traced UV-Vis curve in normalized bitmap space. */
data class UvVisControlNode(
    val id: String = java.util.UUID.randomUUID().toString(),
    val point: UvVisNormalizedPoint
)

/** Complete UI state for the UV-Vis Analyzer screen (Digitizer, Peaks, Tauc Plot & Library). */
data class UvVisUiState(
    val activeTab: UvVisTab = UvVisTab.DIGITIZER,
    val activeMode: UvVisMode = UvVisMode.CALIBRATE,
    val yAxisQuantity: YAxisQuantity = YAxisQuantity.ABSORBANCE,
    val spectrumBitmap: Bitmap? = null,
    val isSampleLoaded: Boolean = false,
    val savedImagePath: String? = null,
    val isZoomPanLocked: Boolean = false,
    val selectedCorner: CalibrationCorner? = CalibrationCorner.ORIGIN,
    val calibration: UvVisCalibration2D = UvVisCalibration2D(),
    val controlNodes: List<UvVisControlNode> = emptyList(),
    val activeTraceStroke: List<UvVisNormalizedPoint> = emptyList(),
    val selectedNodeId: String? = null,
    val peaks: List<UvVisPeak> = emptyList(),
    val selectedPeakId: String? = null,
    val peakToleranceNm: Double = 15.0,
    val transitionType: TaucTransitionType = TaucTransitionType.DIRECT_ALLOWED,
    val fitWindowLowEv: Float? = null,
    val fitWindowHighEv: Float? = null,
    val hasAutoFitRunForCurrentCurve: Boolean = false,
    val isZoomToEdgeEnabled: Boolean = false,
    val resetViewportNonce: Int = 0,
    val statusHint: String? = null,
    val activeProfileId: String? = null,
    val savedProfiles: List<UvVisSpectrumProfile> = emptyList(),
    val saveStatus: String = "Saved",
    val isWorkspaceInitialized: Boolean = false
) {
    val selectedNode: UvVisControlNode?
        get() = controlNodes.firstOrNull { it.id == selectedNodeId }

    val selectedPeak: UvVisPeak?
        get() = peaks.firstOrNull { it.id == selectedPeakId }

    val activeProfile: UvVisSpectrumProfile?
        get() = savedProfiles.firstOrNull { it.id == activeProfileId }

    val canComputeBandGap: Boolean
        get() = controlNodes.size >= 4
}
