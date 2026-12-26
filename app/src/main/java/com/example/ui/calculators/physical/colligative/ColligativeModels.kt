package com.example.ui.calculators.physical.colligative

import java.util.Locale
import kotlin.math.abs

const val R_GAS_L_ATM_PER_MOL_K = 0.082057338
const val MMHG_PER_ATM = 760.0
const val KPA_PER_ATM = 101.325
const val BAR_PER_ATM = 1.01325

enum class ColligativeTempUnit(val label: String) {
    CELSIUS("°C"),
    KELVIN("K");

    fun toKelvin(value: Double): Double = when (this) {
        CELSIUS -> value + 273.15
        KELVIN -> value
    }

    fun fromKelvin(kelvin: Double): Double = when (this) {
        CELSIUS -> kelvin - 273.15
        KELVIN -> kelvin
    }
}

enum class ColligativePressureUnit(val label: String, val perAtm: Double) {
    MMHG("mmHg", MMHG_PER_ATM),
    KPA("kPa", KPA_PER_ATM),
    ATM("atm", 1.0),
    BAR("bar", BAR_PER_ATM);

    fun toMmHg(value: Double): Double = value * (MMHG_PER_ATM / perAtm)
    fun fromMmHg(mmHg: Double): Double = mmHg * (perAtm / MMHG_PER_ATM)

    fun toAtm(value: Double): Double = value / perAtm
    fun fromAtm(atm: Double): Double = atm * perAtm
}

enum class OsmoticMode(val label: String) {
    CALCULATE_PI("Calculate Π"),
    DETERMINE_MW("Determine Mw")
}

enum class TonicityStatus(val label: String, val description: String) {
    HYPOTONIC("Hypotonic", "Lower than blood plasma (280–300 mOsm/L); may cause cell swelling or hemolysis."),
    ISOTONIC("Isotonic", "Matches human blood plasma (~280–300 mOsm/L); safe physiological balance."),
    HYPERTONIC("Hypertonic", "Higher than blood plasma (280–300 mOsm/L); may cause cell crenation/water efflux.")
}

enum class SoluteType(val label: String, val vanTHoffFactor: Double) {
    NON_ELECTROLYTE("Non-electrolyte i=1", 1.0),
    NACL("NaCl i=2", 2.0),
    CACL2("CaCl₂ i=3", 3.0),
    MGSO4("MgSO₄ i≈1.3", 1.3),
    AL2SO43("Al₂(SO₄)₃ i≈4.2", 4.2),
    CUSTOM("Custom i", 1.0)
}

data class SolventProperty(
    val id: String,
    val name: String,
    val shortLabel: String,
    val kf: Double, // °C · kg / mol
    val tf: Double, // °C normal freezing pt
    val kb: Double, // °C · kg / mol
    val tb: Double  // °C normal boiling pt
)

val COMMON_SOLVENTS = listOf(
    SolventProperty("water", "Water (H₂O)", "Water", 1.853, 0.0, 0.512, 100.0),
    SolventProperty("benzene", "Benzene (C₆H₆)", "Benzene", 5.12, 5.5, 2.53, 80.1),
    SolventProperty("ethanol", "Ethanol (C₂H₅OH)", "Ethanol", 1.99, -114.1, 1.22, 78.4),
    SolventProperty("acetic_acid", "Acetic Acid (CH₃COOH)", "Acetic Acid", 3.90, 16.6, 3.07, 117.9),
    SolventProperty("camphor", "Camphor (C₁₀H₁₆O)", "Camphor", 39.7, 179.8, 5.61, 204.0)
)

const val CUSTOM_SOLVENT_INDEX = -1

data class VaporPressurePreset(
    val id: String,
    val name: String,
    val p0MmHg25C: Double
)

val VAPOR_PRESSURE_PRESETS_25C = listOf(
    VaporPressurePreset("water", "Water", 23.76),
    VaporPressurePreset("ethanol", "Ethanol", 59.0),
    VaporPressurePreset("acetone", "Acetone", 231.0),
    VaporPressurePreset("hexane", "Hexane", 151.0),
    VaporPressurePreset("benzene", "Benzene", 95.2),
    VaporPressurePreset("toluene", "Toluene", 28.4)
)

object ColligativeEngine {

    fun parseDouble(raw: String): Double? {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun formatClean(value: Double, decimals: Int = 2): String {
        if (!value.isFinite()) return "—"
        val s = String.format(Locale.US, "%.${decimals}f", value)
        return if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
    }

    fun formatFixed(value: Double, decimals: Int = 3): String {
        if (!value.isFinite()) return "—"
        return String.format(Locale.US, "%.${decimals}f", value)
    }

    /**
     * Exact significant-digit formatting for mole fractions & small ratios so e.g. 0.05 displays as "0.0500".
     */
    fun formatMoleFraction(value: Double): String {
        if (!value.isFinite()) return "—"
        val a = abs(value)
        return when {
            a == 0.0 -> "0.0000"
            a < 0.0001 -> String.format(Locale.US, "%.4e", value)
            else -> String.format(Locale.US, "%.4f", value)
        }
    }

    fun classifyTonicity(osmolarityOsmPerL: Double): TonicityStatus {
        val mOsm = osmolarityOsmPerL * 1000.0
        return when {
            mOsm < 270.0 -> TonicityStatus.HYPOTONIC
            mOsm > 315.0 -> TonicityStatus.HYPERTONIC
            else -> TonicityStatus.ISOTONIC
        }
    }

    /**
     * Non-volatile solute Raoult's Law calculation: ΔP = χ_solute · P°, P = P° - ΔP.
     */
    fun computeNonVolatileRaoult(
        p0: Double,
        xSolute: Double,
        unit: ColligativePressureUnit
    ): NonVolatileRaoultResult? {
        if (!p0.isFinite() || !xSolute.isFinite() || p0 < 0.0 || xSolute < 0.0 || xSolute > 1.0) {
            return null
        }
        val deltaP = xSolute * p0
        val pSolution = p0 - deltaP
        val xSolvent = 1.0 - xSolute
        val math = buildString {
            appendLine("ΔP = χ_solute · P°")
            appendLine("ΔP = ${formatMoleFraction(xSolute)} × ${formatClean(p0, 3)} = ${formatFixed(deltaP, 3)} ${unit.label}")
            appendLine("χ_solvent = 1 − ${formatMoleFraction(xSolute)} = ${formatMoleFraction(xSolvent)}")
            appendLine("P = P° − ΔP = ${formatClean(p0, 3)} − ${formatFixed(deltaP, 3)} = ${formatFixed(pSolution, 3)} ${unit.label}")
        }.trimEnd()
        return NonVolatileRaoultResult(
            deltaP = deltaP,
            pSolution = pSolution,
            xSolvent = xSolvent,
            stepByStepMath = math
        )
    }

    /**
     * Binary ideal volatile mixture Raoult's Law & Dalton's Law composition.
     */
    fun computeBinaryRaoult(
        pA0: Double,
        pB0: Double,
        xA: Double,
        unit: ColligativePressureUnit
    ): BinaryRaoultResult? {
        if (!pA0.isFinite() || !pB0.isFinite() || !xA.isFinite() || pA0 < 0.0 || pB0 < 0.0 || xA < 0.0 || xA > 1.0) {
            return null
        }
        val xB = 1.0 - xA
        val pA = xA * pA0
        val pB = xB * pB0
        val pTotal = pA + pB
        val yA = if (pTotal > 0.0) pA / pTotal else xA
        val yB = if (pTotal > 0.0) pB / pTotal else xB

        val enrichment = when {
            pA0 > pB0 + 1e-6 -> "Vapor is enriched in more volatile component A."
            pB0 > pA0 + 1e-6 -> "Vapor is enriched in more volatile component B."
            else -> "Equal volatility (P_A° = P_B°); vapor matches liquid."
        }
        val math = buildString {
            appendLine("P_A = x_A · P_A° = ${formatMoleFraction(xA)} × ${formatClean(pA0, 2)} = ${formatFixed(pA, 2)} ${unit.label}")
            appendLine("P_B = x_B · P_B° = ${formatMoleFraction(xB)} × ${formatClean(pB0, 2)} = ${formatFixed(pB, 2)} ${unit.label}")
            appendLine("P_total = P_A + P_B = ${formatFixed(pTotal, 2)} ${unit.label}")
            appendLine("y_A = P_A / P_total = ${formatFixed(yA, 4)} (${formatFixed(yA * 100.0, 1)}%)")
            appendLine("y_B = P_B / P_total = ${formatFixed(yB, 4)} (${formatFixed(yB * 100.0, 1)}%)")
            append(enrichment)
        }
        return BinaryRaoultResult(
            pA0 = pA0,
            pB0 = pB0,
            xA = xA,
            pA = pA,
            pB = pB,
            pTotal = pTotal,
            yA = yA,
            yB = yB,
            enrichmentNote = enrichment,
            stepByStepMath = math
        )
    }

    /**
     * Dew-point total pressure as a function of vapor mole fraction yA for an ideal binary mixture:
     * P(yA) = (P_A° · P_B°) / (yA · P_B° + (1 - yA) · P_A°).
     */
    fun dewPointPressure(pA0: Double, pB0: Double, yA: Double): Double {
        if (pA0 <= 0.0 || pB0 <= 0.0) {
            return yA * pA0 + (1.0 - yA) * pB0
        }
        val denom = yA * pB0 + (1.0 - yA) * pA0
        return if (denom > 1e-12) (pA0 * pB0) / denom else 0.0
    }

    fun buildShareReport(state: ColligativeUiState): Pair<String, String> {
        return when (state.selectedTab) {
            0 -> {
                val body = buildString {
                    appendLine("Colligative Properties Suite — Osmotic Pressure")
                    appendLine("===============================================")
                    if (state.osmoticMode == OsmoticMode.CALCULATE_PI) {
                        appendLine("Mode: Calculate Π (van 't Hoff)")
                        appendLine("i factor = ${state.customIFactorText}, M = ${state.molarityText} mol/L, T = ${state.osmoticTempText} ${state.osmoticTempUnit.label}")
                        if (state.osmoticPiAtm != null) {
                            appendLine("Π = ${formatFixed(state.osmoticPiAtm, 3)} atm | ${formatFixed(state.osmoticPiBar ?: 0.0, 3)} bar | ${formatFixed(state.osmoticPiKpa ?: 0.0, 1)} kPa | ${formatFixed(state.osmoticPiMmhg ?: 0.0, 1)} mmHg")
                            appendLine("Osmolarity = ${formatFixed((state.osmolarity ?: 0.0) * 1000.0, 1)} mOsm/L")
                            appendLine("Tonicity: ${state.tonicityStatus?.label ?: "—"}")
                        }
                    } else {
                        appendLine("Mode: Determine Polymer / Protein Molar Mass (Mw)")
                        appendLine("i factor = ${state.customIFactorText}, c = ${state.osmoticMassConcText} g/L, Π = ${state.osmoticMeasuredPiText} ${state.osmoticPiUnit.label}, T = ${state.osmoticTempText} ${state.osmoticTempUnit.label}")
                        state.osmoticSolvedMw?.let { mw ->
                            appendLine("Calculated Mw = ${formatFixed(mw, 1)} g/mol (${formatFixed(mw / 1000.0, 2)} kDa)")
                        }
                    }
                }.trimEnd()
                "Osmotic Pressure Summary" to body
            }
            1 -> {
                val solventName = state.activeSolvent().name
                val body = buildString {
                    appendLine("Colligative Properties Suite — Freezing & Boiling")
                    appendLine("=================================================")
                    appendLine("Solvent: $solventName")
                    if (!state.isMwSolveMode) {
                        appendLine("Mode: Calculate ΔTf & ΔTb")
                        appendLine("m = ${state.fbMolalityText} mol/kg, i = ${state.fbCustomIFactorText}")
                        if (state.deltaTf != null && state.newTf != null && state.deltaTb != null && state.newTb != null) {
                            appendLine("ΔTf = ${formatFixed(state.deltaTf, 3)} °C → New Tf = ${formatFixed(state.newTf, 3)} °C")
                            appendLine("ΔTb = ${formatFixed(state.deltaTb, 3)} °C → New Tb = ${formatFixed(state.newTb, 3)} °C")
                        }
                    } else {
                        appendLine("Mode: Determine Solute Mw (${if (state.isFreezingForMw) "Freezing Depression" else "Boiling Elevation"})")
                        appendLine("Solute = ${state.soluteMassGramsText} g, Solvent = ${state.solventMassGramsText} g, |ΔT| = ${state.measuredDeltaTText} °C, i = ${state.mwIFactorText}")
                        state.solvedMw?.let { mw ->
                            appendLine("Calculated Mw = ${formatFixed(mw, 2)} g/mol")
                        }
                    }
                }.trimEnd()
                "Freezing & Boiling Point Summary" to body
            }
            else -> {
                val u = state.raoultPressureUnit.label
                val body = buildString {
                    appendLine("Colligative Properties Suite — Raoult's Law")
                    appendLine("===========================================")
                    if (state.raoultMode == 0) {
                        appendLine("Mode: Non-volatile Solute")
                        appendLine("P° = ${state.pureVaporPressureText} $u, χ_solute = ${state.soluteMoleFractionText}")
                        if (state.loweredVaporPressure != null && state.solutionVaporPressure != null) {
                            appendLine("ΔP = ${formatFixed(state.loweredVaporPressure, 3)} $u")
                            appendLine("P_solution = ${formatFixed(state.solutionVaporPressure, 3)} $u")
                        }
                    } else {
                        appendLine("Mode: Binary Volatile Mixture")
                        appendLine("P_A° = ${state.pA0Text} $u, P_B° = ${state.pB0Text} $u, x_A = ${state.xAText}")
                        if (state.totalVaporPressure != null && state.yA != null && state.yB != null) {
                            appendLine("P_total = ${formatFixed(state.totalVaporPressure, 2)} $u")
                            appendLine("y_A = ${formatFixed(state.yA, 4)} (${formatFixed(state.yA * 100.0, 1)}%)")
                            appendLine("y_B = ${formatFixed(state.yB, 4)} (${formatFixed(state.yB * 100.0, 1)}%)")
                        }
                    }
                }.trimEnd()
                "Raoult's Law Summary" to body
            }
        }
    }
}

data class NonVolatileRaoultResult(
    val deltaP: Double,
    val pSolution: Double,
    val xSolvent: Double,
    val stepByStepMath: String
)

data class BinaryRaoultResult(
    val pA0: Double,
    val pB0: Double,
    val xA: Double,
    val pA: Double,
    val pB: Double,
    val pTotal: Double,
    val yA: Double,
    val yB: Double,
    val enrichmentNote: String,
    val stepByStepMath: String
)
