package com.example.ui.calculators.eds

/**
 * Characteristic X-ray emission line for SEM-EDS / EDX microanalysis.
 */
data class EdsLine(
    val atomicNumber: Int,
    val symbol: String,
    val name: String,
    val lineType: String,
    val energyKeV: Double
) {
    /** Shell family letter: "K", "L", or "M". */
    val family: String
        get() = lineType.firstOrNull()?.uppercaseChar()?.toString() ?: ""

    /** Recommended minimum accelerating voltage using the 2× overvoltage rule. */
    val recommendedMinKv: Double
        get() = energyKeV * 2.0
}

/**
 * Lookup mode for the EDS Peak Analyzer.
 */
enum class EdsSearchMode(val label: String) {
    ENERGY("By Energy (keV)"),
    ELEMENT("By Element")
}

/**
 * Shell family filter for EDS emission lines.
 */
enum class EdsLineFamilyFilter(val label: String, val familyCode: String?) {
    ALL("All Lines", null),
    K("K (Kα/Kβ)", "K"),
    L("L (Lα/Lβ)", "L"),
    M("M (Mα/Mβ)", "M")
}

/**
 * A matched EDS line enriched with energy deviation (in Energy mode) and
 * secondary confirmation lines for the same element.
 */
data class EdsMatchResult(
    val line: EdsLine,
    val deltaKeV: Double?,
    val confirmationLines: List<EdsLine>
)

/**
 * Type of silicon drift detector (SDD) spectral artifact hint.
 */
enum class EdsArtifactType {
    SI_ESCAPE_PEAK,
    SUM_PEAK
}

/**
 * Unobtrusive artifact suggestion shown below energy-mode matches.
 */
data class EdsArtifactHint(
    val type: EdsArtifactType,
    val sourceLine: EdsLine,
    val message: String
)
