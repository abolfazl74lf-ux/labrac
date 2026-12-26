package com.example.ui.calculators.nmr

import java.util.UUID

/**
 * ¹H-NMR Splitting Multiplicity (J-coupling pattern).
 */
enum class Multiplicity(val code: String, val label: String) {
    SINGLET("s", "Singlet"),
    DOUBLET("d", "Doublet"),
    TRIPLET("t", "Triplet"),
    QUARTET("q", "Quartet"),
    QUINTET("quin", "Quintet"),
    SEXTET("sex", "Sextet"),
    MULTIPLET("m", "Multiplet"),
    DOUBLET_OF_DOUBLETS("dd", "Doublet of doublets"),
    BROAD_SINGLET("br s", "Broad singlet");

    companion object {
        fun fromCode(code: String): Multiplicity =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: SINGLET
    }
}

/**
 * Digitized ¹H-NMR peak model.
 * Holds exact chemical shift (ppm), assigned multiplicity, canvas normalized coordinates,
 * and an optional user label / integration note.
 */
data class NmrPeak(
    val id: String = UUID.randomUUID().toString(),
    val ppm: Double,
    val multiplicity: Multiplicity = Multiplicity.SINGLET,
    val normalizedX: Float = 0f,
    val normalizedY: Float = 0.5f,
    val isSelected: Boolean = false,
    val assignmentNote: String = ""
)

/**
 * Reference chemical shift entry in the ¹H-NMR database.
 */
data class NmrReferenceShift(
    val minPpm: Double,
    val maxPpm: Double,
    val protonEnvironment: String,
    val functionalGroup: String,
    val notes: String
)

/**
 * Pair of a digitized peak and its matched reference shifts within tolerance.
 */
data class NmrPeakMatch(
    val peak: NmrPeak,
    val matchedShifts: List<NmrReferenceShift>
)

/**
 * Calibration anchor point for NMR spectrum axis (supports free 2D X/Y placement).
 * When normalizedY is NaN (legacy/default callers), it inherits NmrCalibrationAxis.axisY.
 */
data class NmrCalibrationAnchor(
    val normalizedX: Float,
    val ppm: Double,
    val normalizedY: Float = Float.NaN
) {
    fun resolvedY(fallbackAxisY: Float): Float =
        if (normalizedY.isFinite()) normalizedY.coerceIn(0.03f, 0.97f) else fallbackAxisY.coerceIn(0.03f, 0.97f)
}

enum class NmrCalibrationPinType {
    START, // Left anchor (downfield, e.g. 12.0 ppm)
    MID,   // Piecewise split anchor
    END    // Right anchor (upfield, e.g. 0.0 ppm TMS)
}

/**
 * Interactive canvas editing modes matching UV-Vis Band Gap & 13C-NMR Analyzer ergonomics.
 */
enum class NmrCanvasMode(val label: String) {
    CALIBRATE("Calibrate Axis"),
    PEAKS("Add / Move Peaks")
}

/**
 * Calibration axis state for 1H-NMR plots (standard left-to-right descending ppm).
 * Supports independent Y positions on start/mid/end anchors to handle arbitrary axis height or slight tilt.
 */
data class NmrCalibrationAxis(
    val startAnchor: NmrCalibrationAnchor = NmrCalibrationAnchor(normalizedX = 0.08f, ppm = 12.0, normalizedY = 0.86f),
    val endAnchor: NmrCalibrationAnchor = NmrCalibrationAnchor(normalizedX = 0.95f, ppm = 0.0, normalizedY = 0.86f),
    val midAnchor: NmrCalibrationAnchor? = null,
    val axisY: Float = 0.86f
) {
    fun resolvedStartY(): Float = startAnchor.resolvedY(axisY)
    fun resolvedEndY(): Float = endAnchor.resolvedY(axisY)
    fun resolvedMidY(): Float {
        val mid = midAnchor ?: return (resolvedStartY() + resolvedEndY()) / 2f
        return mid.resolvedY((resolvedStartY() + resolvedEndY()) / 2f)
    }

    /**
     * Returns the interpolated baseline Y (normalized 0..1) at any normalized X position,
     * smoothly following slight photo tilt or piecewise split anchor angles.
     */
    fun baselineYAt(normalizedX: Float): Float =
        NmrCalibrationEngine.calculateBaselineY(normalizedX, this)
}

/**
 * UI State for the 1H-NMR Digitizer and Peak Analyzer.
 */
data class NmrDigitizerUiState(
    val peaks: List<NmrPeak> = emptyList(),
    val peakMatches: List<NmrPeakMatch> = emptyList(),
    val selectedPeakId: String? = null,
    val selectedCalibrationPin: NmrCalibrationPinType? = null,
    val hasUnanalyzedChanges: Boolean = false,
    val isAnalyzing: Boolean = false,
    val tolerancePpm: Double = 0.20
)
