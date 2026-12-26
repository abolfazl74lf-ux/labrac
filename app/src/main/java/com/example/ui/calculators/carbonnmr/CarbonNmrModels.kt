package com.example.ui.calculators.carbonnmr

import java.util.UUID

/**
 * 13C-NMR Carbon Substitution & DEPT Signal Classification.
 *
 * In standard 1H-decoupled 13C spectra, resonances appear as singlets.
 * Multiplicity/Substitution is elucidated via DEPT experiments:
 * - DEPT-45: CH, CH2, CH3 appear positive.
 * - DEPT-90: Only CH (methine) appears positive.
 * - DEPT-135: CH and CH3 appear positive; CH2 (methylene) appears inverted/negative.
 * - Quaternary carbons (Cq) do not appear in any DEPT experiment.
 */
enum class CarbonType(val code: String, val label: String, val deptHint: String) {
    UNASSIGNED("Unassigned", "Unassigned", "No DEPT assigned"),
    QUATERNARY("C (Quat)", "Quaternary", "No DEPT (Quaternary Cq)"),
    METHINE("CH", "Methine", "DEPT-90 & DEPT-135 (+)"),
    METHYLENE("CH₂", "Methylene", "DEPT-135 (-) inverted"),
    METHYL("CH₃", "Methyl", "DEPT-135 (+)"),
    CARBONYL("C=O", "Carbonyl", "C=O resonance (160–220 ppm)"),
    AROMATIC_OLEFINIC("Arom / Olef", "Aromatic/Alkene", "sp² Carbon (100–160 ppm)");

    companion object {
        fun fromCode(code: String): CarbonType {
            val normalized = code.trim()
            entries.firstOrNull { it.code.equals(normalized, ignoreCase = true) }?.let { return it }
            return when (normalized.lowercase()) {
                "cq", "c0", "c₀", "quat", "quaternary" -> QUATERNARY
                "methine" -> METHINE
                "ch2", "methylene" -> METHYLENE
                "ch3", "methyl" -> METHYL
                "carbonyl" -> CARBONYL
                "arom/olef", "aromatic", "alkene", "aromatic/alkene" -> AROMATIC_OLEFINIC
                else -> UNASSIGNED
            }
        }
    }
}

/**
 * Digitized ¹³C-NMR peak model.
 * Holds exact chemical shift (ppm with 1 decimal precision), assigned carbon/DEPT type,
 * canvas normalized coordinates, and an optional user assignment note.
 */
data class Carbon13Peak(
    val id: String = UUID.randomUUID().toString(),
    val ppm: Double,
    val carbonType: CarbonType = CarbonType.UNASSIGNED,
    val normalizedX: Float = 0f,
    val isSelected: Boolean = false,
    val assignmentNote: String = ""
)

/**
 * Reference chemical shift entry in the 13C-NMR database.
 */
data class CarbonNmrPeak(
    val minPpm: Double,
    val maxPpm: Double,
    val carbonEnvironment: String,
    val functionalGroup: String,
    val notes: String,
    val category: String = "Alkyl"
)

/**
 * Pair of a digitized 13C peak and its matched reference shifts within tolerance.
 */
data class Carbon13PeakMatch(
    val peak: Carbon13Peak,
    val matchedShifts: List<CarbonNmrPeak>
)

/**
 * Calibration anchor point for 13C-NMR spectrum axis (supports free 2D X/Y placement).
 * When normalizedY is NaN (legacy/default callers), it inherits CarbonNmrCalibrationAxis.axisY.
 */
data class CarbonNmrCalibrationAnchor(
    val normalizedX: Float,
    val ppm: Double,
    val normalizedY: Float = Float.NaN
) {
    fun resolvedY(fallbackAxisY: Float): Float =
        if (normalizedY.isFinite()) normalizedY.coerceIn(0.03f, 0.97f) else fallbackAxisY.coerceIn(0.03f, 0.97f)
}

enum class CarbonNmrCalibrationPinType {
    START, // Left anchor (downfield, default 220.0 ppm)
    MID,   // Piecewise split anchor (optional)
    END    // Right anchor (upfield, default 0.0 ppm TMS)
}

/**
 * Interactive canvas editing modes matching UV-Vis Band Gap ergonomics.
 */
enum class CarbonNmrCanvasMode(val label: String) {
    CALIBRATE("Calibrate Axis"),
    PEAKS("Add / Move Peaks")
}

/**
 * Calibration axis state for 13C-NMR plots (standard left-to-right descending ppm).
 * Supports independent Y positions on start/mid/end anchors to handle arbitrary axis height or slight tilt.
 */
data class CarbonNmrCalibrationAxis(
    val startAnchor: CarbonNmrCalibrationAnchor = CarbonNmrCalibrationAnchor(normalizedX = 0.08f, ppm = 220.0, normalizedY = 0.86f),
    val endAnchor: CarbonNmrCalibrationAnchor = CarbonNmrCalibrationAnchor(normalizedX = 0.95f, ppm = 0.0, normalizedY = 0.86f),
    val midAnchor: CarbonNmrCalibrationAnchor? = null,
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
        CarbonNmrCalibrationEngine.calculateBaselineY(normalizedX, this)
}

/**
 * UI State for the 13C-NMR Digitizer and Peak Analyzer.
 */
data class CarbonNmrDigitizerUiState(
    val peaks: List<Carbon13Peak> = emptyList(),
    val peakMatches: List<Carbon13PeakMatch> = emptyList(),
    val selectedPeakId: String? = null,
    val selectedCalibrationPin: CarbonNmrCalibrationPinType? = null,
    val hasUnanalyzedChanges: Boolean = false,
    val isAnalyzing: Boolean = false,
    val tolerancePpm: Double = 5.0
)
