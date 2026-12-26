package com.example.data.ir

import java.util.UUID

/**
 * Normalized coordinate point where x and y are within the range 0.0f .. 1.0f,
 * representing content-locked positions relative to the image dimension.
 */
data class NormalizedPoint(
    val x: Float,
    val y: Float
)

/**
 * Calibration anchor pinning a normalized 2D (X, Y) position to a known spectroscopic wavenumber (cm⁻¹).
 * When [normalizedY] is NaN (legacy records or FT-IR 1D callers), helpers fall back to [IrCalibrationAxis.axisY].
 */
data class CalibrationAnchor(
    val normalizedX: Float,
    val wavenumber: Float,
    val normalizedY: Float = Float.NaN
) {
    fun resolvedY(fallbackY: Float): Float =
        if (normalizedY.isFinite()) normalizedY.coerceIn(0.03f, 0.97f) else fallbackY.coerceIn(0.03f, 0.97f)
}

/**
 * Calibration pin handle types available for selection and micro-tuning.
 */
enum class CalibrationPinType {
    START, // Left Calibration
    END,   // Right Calibration
    MID    // Piecewise Split Pin
}

/**
 * Calibration axis configuration representing the wavenumber baseline.
 *
 * @property startAnchor Left-side reference anchor (defaults to 4000 cm⁻¹ at 5% width)
 * @property endAnchor Right-side reference anchor (defaults to 400 cm⁻¹ at 95% width)
 * @property midAnchor Optional piecewise split point (e.g. classic split chart calibration)
 * @property axisY Fallback normalized vertical position of the baseline guide (0.0 to 1.0, defaults to 0.90)
 */
data class IrCalibrationAxis(
    val startAnchor: CalibrationAnchor = CalibrationAnchor(0.05f, 4000f),
    val endAnchor: CalibrationAnchor = CalibrationAnchor(0.95f, 400f),
    val midAnchor: CalibrationAnchor? = null,
    val axisY: Float = 0.90f
) {
    fun resolvedStartY(): Float = startAnchor.resolvedY(axisY)

    fun resolvedEndY(): Float = endAnchor.resolvedY(axisY)

    fun resolvedMidY(): Float =
        midAnchor?.resolvedY(
            IrCalibrationEngine.interpolateSegmentY(
                normalizedX = midAnchor.normalizedX,
                x1 = startAnchor.normalizedX,
                y1 = resolvedStartY(),
                x2 = endAnchor.normalizedX,
                y2 = resolvedEndY()
            )
        ) ?: axisY.coerceIn(0.03f, 0.97f)

    fun baselineYAt(normalizedX: Float): Float =
        IrCalibrationEngine.calculateBaselineY(normalizedX, this)
}

/**
 * Spectroscopic marker pin / peak placed on the baseline pointing up to an IR absorbance/transmittance peak.
 *
 * Each peak has:
 * @property id Unique identifier
 * @property wavenumber Position in wavenumber (cm⁻¹), strictly between 400 and 4000 cm⁻¹
 * @property transmission Transmission percentage (0f .. 100f)
 * @property normalizedX Normalized horizontal coordinate on the image (0.0f .. 1.0f)
 * @property isSelected Whether this peak marker is currently selected for micro-adjusting or removal
 */
data class IrMarker(
    val id: String = UUID.randomUUID().toString(),
    val normalizedX: Float = 0.5f,
    val wavenumber: Float,
    val isSelected: Boolean = false,
    val transmission: Float = 100f
)

/**
 * FT-IR Peak Pin Digitizer Peak data model.
 */
data class FtIrPeak(
    val id: String = UUID.randomUUID().toString(),
    val wavenumber: Float,
    val transmission: Float = 100f
)

typealias Peak = FtIrPeak

/**
 * Functional group FTIR characteristic absorption entry.
 */
data class IrFunctionalGroup(
    val name: String,
    val minWavenumber: Float,
    val maxWavenumber: Float,
    val intensity: String,
    val assignment: String
) {
    val centerWavenumber: Float get() = (minWavenumber + maxWavenumber) / 2f
}

/**
 * Peak match linking an IR marker to identified candidate functional groups.
 */
data class IrPeakMatch(
    val marker: IrMarker,
    val matchedGroups: List<IrFunctionalGroup>
)
