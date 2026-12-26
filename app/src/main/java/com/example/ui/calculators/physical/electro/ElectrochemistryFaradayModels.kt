package com.example.ui.calculators.physical.electro

import java.util.Locale
import kotlin.math.abs

const val ELECTRO_STP_MOLAR_VOL_ML = 22414.0 // mL/mol at STP (0 °C, 1 atm)
const val ELECTRO_C_PER_MAH = 3.6 // 1 mAh = 3.6 C

enum class FaradaySolveMode(val label: String) {
    MASS_THICKNESS("Mass & Thickness"),
    TIME_REQUIRED("Time Required"),
    CURRENT_REQUIRED("Current Required")
}

enum class CurrentUnit(val label: String, val toAmpsFactor: Double) {
    MILLIAMPS("mA", 1e-3),
    AMPS("A", 1.0);

    fun toAmps(value: Double): Double = value * toAmpsFactor
    fun fromAmps(amps: Double): Double = amps / toAmpsFactor
}

enum class TimeUnit(val label: String, val toSecondsFactor: Double) {
    SECONDS("s", 1.0),
    MINUTES("min", 60.0),
    HOURS("h", 3600.0);

    fun toSeconds(value: Double): Double = value * toSecondsFactor
    fun fromSeconds(seconds: Double): Double = seconds / toSecondsFactor
}

enum class MassUnit(val label: String, val toGramsFactor: Double) {
    MILLIGRAMS("mg", 1e-3),
    GRAMS("g", 1.0);

    fun toGrams(value: Double): Double = value * toGramsFactor
    fun fromGrams(grams: Double): Double = grams / toGramsFactor
}

enum class PotentialUnit(val label: String, val toVoltsFactor: Double) {
    VOLTS("V", 1.0),
    MILLIVOLTS("mV", 1e-3);

    fun toVolts(value: Double): Double = value * toVoltsFactor
    fun fromVolts(volts: Double): Double = volts / toVoltsFactor
}

data class FaradaySpecies(
    val id: String,
    val chipLabel: String,
    val fullName: String,
    val symbol: String,
    val molarMass: Double, // g/mol
    val electrons: Int,
    val densityGCm3: Double, // g/cm³ (0 for gases / custom placeholder)
    val isGas: Boolean = false,
    val isCustom: Boolean = false
)

val FARADAY_SPECIES_PRESETS = listOf(
    FaradaySpecies("cu", "Cu (Cu²⁺)", "Copper (Cu²⁺ → Cu)", "Cu", 63.546, 2, 8.96),
    FaradaySpecies("ag", "Ag (Ag⁺)", "Silver (Ag⁺ → Ag)", "Ag", 107.868, 1, 10.49),
    FaradaySpecies("au", "Au (Au³⁺)", "Gold (Au³⁺ → Au)", "Au", 196.967, 3, 19.30),
    FaradaySpecies("ni", "Ni (Ni²⁺)", "Nickel (Ni²⁺ → Ni)", "Ni", 58.693, 2, 8.90),
    FaradaySpecies("zn", "Zn (Zn²⁺)", "Zinc (Zn²⁺ → Zn)", "Zn", 65.380, 2, 7.14),
    FaradaySpecies("cr", "Cr (Cr³⁺)", "Chromium (Cr³⁺ → Cr)", "Cr", 51.996, 3, 7.19),
    FaradaySpecies("pt", "Pt (Pt⁴⁺)", "Platinum (Pt⁴⁺ → Pt)", "Pt", 195.084, 4, 21.45),
    FaradaySpecies("fe", "Fe (Fe²⁺)", "Iron (Fe²⁺ → Fe)", "Fe", 55.845, 2, 7.87),
    FaradaySpecies("sn", "Sn (Sn²⁺)", "Tin (Sn²⁺ → Sn)", "Sn", 118.710, 2, 7.31),
    FaradaySpecies("h2", "H₂ Gas (n=2)", "Hydrogen Gas (2H⁺ → H₂)", "H₂", 2.016, 2, 0.0, isGas = true),
    FaradaySpecies("o2", "O₂ Gas (n=4)", "Oxygen Gas (2H₂O → O₂)", "O₂", 31.998, 4, 0.0, isGas = true),
    FaradaySpecies("custom", "Custom", "Custom Species", "X", 63.546, 2, 8.96, isCustom = true)
)

data class FaradayResult(
    val mode: FaradaySolveMode,
    val massGrams: Double,
    val timeSeconds: Double,
    val currentAmps: Double,
    val chargeCoulombs: Double,
    val chargeMah: Double,
    val molesElectrons: Double,
    val molesDeposited: Double,
    val efficiencyPercent: Double,
    val areaCm2: Double?,
    val currentDensityMaCm2: Double?,
    val thicknessNm: Double?,
    val thicknessUm: Double?,
    val stpGasVolumeMl: Double?,
    val stepByStepMath: String
) {
    fun formattedThickness(): String {
        val um = thicknessUm ?: return "—"
        val nm = thicknessNm ?: return "—"
        return if (um < 1.0) {
            "${ElectrochemistryEngine.formatFixed(nm, if (nm < 10.0) 2 else 1)} nm"
        } else {
            "${ElectrochemistryEngine.formatFixed(um, if (um < 10.0) 3 else 2)} µm"
        }
    }
}

data class ReferenceElectrode(
    val id: String,
    val label: String,
    val shortLabel: String,
    val offsetVsSheV: Double, // E_vs_SHE = E_vs_ref + offsetVsSheV (at 25 °C)
    val isRhe: Boolean = false,
    val isCustom: Boolean = false,
    val showInQuickTable: Boolean = false
) {
    fun effectiveOffsetVsShe(pH: Double, tempK: Double, customOffsetV: Double): Double = when {
        isRhe -> -nernstSlopePerPh(tempK) * pH
        isCustom -> customOffsetV
        else -> offsetVsSheV
    }
}

val REFERENCE_ELECTRODES = listOf(
    ReferenceElectrode("rhe", "RHE (pH-dependent)", "RHE", 0.0, isRhe = true, showInQuickTable = true),
    ReferenceElectrode("she", "SHE / NHE", "SHE", 0.000, showInQuickTable = true),
    ReferenceElectrode("agcl_sat", "Ag/AgCl (sat. KCl)", "Ag/AgCl sat.", 0.197, showInQuickTable = true),
    ReferenceElectrode("agcl_3_5m", "Ag/AgCl (3.5 M KCl)", "Ag/AgCl 3.5M", 0.205, showInQuickTable = false),
    ReferenceElectrode("agcl_3m", "Ag/AgCl (3 M KCl)", "Ag/AgCl 3M", 0.210, showInQuickTable = true),
    ReferenceElectrode("agcl_1m", "Ag/AgCl (1 M KCl)", "Ag/AgCl 1M", 0.235, showInQuickTable = false),
    ReferenceElectrode("sce", "SCE (sat. KCl)", "SCE", 0.241, showInQuickTable = true),
    ReferenceElectrode("hghgo_1m", "Hg/HgO (1 M NaOH/KOH)", "Hg/HgO 1M", 0.098, showInQuickTable = true),
    ReferenceElectrode("hghgo_0_1m", "Hg/HgO (0.1 M NaOH)", "Hg/HgO 0.1M", 0.165, showInQuickTable = false),
    ReferenceElectrode("hg2so4", "Hg/Hg₂SO₄ (sat. K₂SO₄)", "Hg/Hg₂SO₄", 0.640, showInQuickTable = true),
    ReferenceElectrode("li", "Li/Li⁺ (non-aq ref)", "Li/Li⁺", -3.040, showInQuickTable = false),
    ReferenceElectrode("custom", "Custom Reference", "Custom", 0.000, isCustom = true, showInQuickTable = false)
)

val DEFAULT_FROM_REF_INDEX: Int = REFERENCE_ELECTRODES.indexOfFirst { it.id == "agcl_sat" }.coerceAtLeast(0)
val DEFAULT_TO_REF_INDEX: Int = REFERENCE_ELECTRODES.indexOfFirst { it.id == "rhe" }.coerceAtLeast(0)

fun nernstSlopePerPh(tempK: Double): Double =
    (ELECTRO_LN_10 * ELECTRO_R_GAS_J * tempK) / ELECTRO_FARADAY_C

data class RefConversionRow(
    val electrode: ReferenceElectrode,
    val potentialV: Double,
    val potentialMv: Double
)

data class RefConversionResult(
    val fromRef: ReferenceElectrode,
    val toRef: ReferenceElectrode,
    val inputPotentialV: Double,
    val potentialVsSheV: Double,
    val convertedPotentialV: Double,
    val convertedPotentialMv: Double,
    val pH: Double,
    val tempK: Double,
    val nernstSlopeV: Double,
    val formulaApplied: String,
    val quickTable: List<RefConversionRow>
)

object FaradayAndRefEngine {

    fun calculateFaraday(
        mode: FaradaySolveMode,
        molarMass: Double,
        electrons: Double,
        efficiencyPercent: Double,
        currentAmps: Double?,
        timeSeconds: Double?,
        massGrams: Double?,
        densityGCm3: Double?,
        areaCm2: Double?,
        isGas: Boolean
    ): FaradayResult? {
        if (!molarMass.isFinite() || !electrons.isFinite() || !efficiencyPercent.isFinite()) return null
        if (molarMass <= 0.0 || electrons <= 0.0) return null
        if (efficiencyPercent <= 0.0 || efficiencyPercent > 100.0) return null

        val eta = efficiencyPercent / 100.0
        val solvedMassG: Double
        val solvedTimeS: Double
        val solvedCurrentA: Double
        val chargeC: Double

        when (mode) {
            FaradaySolveMode.MASS_THICKNESS -> {
                val i = currentAmps ?: return null
                val t = timeSeconds ?: return null
                if (!i.isFinite() || !t.isFinite() || i < 0.0 || t < 0.0) return null
                solvedCurrentA = i
                solvedTimeS = t
                chargeC = i * t
                solvedMassG = eta * (chargeC * molarMass) / (electrons * ELECTRO_FARADAY_C)
            }
            FaradaySolveMode.TIME_REQUIRED -> {
                val m = massGrams ?: return null
                val i = currentAmps ?: return null
                if (!m.isFinite() || !i.isFinite() || m <= 0.0 || i <= 0.0) return null
                solvedMassG = m
                solvedCurrentA = i
                chargeC = (m * electrons * ELECTRO_FARADAY_C) / (molarMass * eta)
                solvedTimeS = chargeC / i
            }
            FaradaySolveMode.CURRENT_REQUIRED -> {
                val m = massGrams ?: return null
                val t = timeSeconds ?: return null
                if (!m.isFinite() || !t.isFinite() || m <= 0.0 || t <= 0.0) return null
                solvedMassG = m
                solvedTimeS = t
                chargeC = (m * electrons * ELECTRO_FARADAY_C) / (molarMass * eta)
                solvedCurrentA = chargeC / t
            }
        }

        if (!solvedMassG.isFinite() || !solvedTimeS.isFinite() || !solvedCurrentA.isFinite() || !chargeC.isFinite()) {
            return null
        }

        val chargeMah = chargeC / ELECTRO_C_PER_MAH
        val molesE = chargeC / ELECTRO_FARADAY_C
        val molesDep = solvedMassG / molarMass
        val validArea = areaCm2?.takeIf { it.isFinite() && it > 0.0 }
        val currentDensity = validArea?.let { (solvedCurrentA * 1000.0) / it }

        val validDensity = densityGCm3?.takeIf { it.isFinite() && it > 0.0 }
        val thicknessCm = if (!isGas && validDensity != null && validArea != null) {
            solvedMassG / (validDensity * validArea)
        } else null
        val thicknessUm = thicknessCm?.let { it * 1e4 }
        val thicknessNm = thicknessCm?.let { it * 1e7 }
        val stpGasMl = if (isGas) molesDep * ELECTRO_STP_MOLAR_VOL_ML else null

        val f = ElectrochemistryEngine::formatFixed
        val stepMath = buildString {
            when (mode) {
                FaradaySolveMode.MASS_THICKNESS -> {
                    appendLine("m = (η / 100) · (I · t · M) / (n · F)")
                    appendLine("Q = I · t = ${f(solvedCurrentA, 4)} A × ${f(solvedTimeS, 1)} s = ${f(chargeC, 2)} C (${f(chargeMah, 2)} mAh)")
                    appendLine("m = ${f(eta, 3)} × (${f(chargeC, 2)} × ${f(molarMass, 3)}) / (${f(electrons, 0)} × 96485.33)")
                    appendLine("m = ${f(solvedMassG, 5)} g (${f(solvedMassG * 1000.0, 2)} mg)")
                }
                FaradaySolveMode.TIME_REQUIRED -> {
                    appendLine("t = (m · n · F) / (M · I · η)")
                    appendLine("Q = (${f(solvedMassG, 4)} × ${f(electrons, 0)} × 96485.33) / (${f(molarMass, 3)} × ${f(eta, 3)}) = ${f(chargeC, 2)} C")
                    appendLine("t = Q / I = ${f(solvedTimeS, 1)} s = ${f(solvedTimeS / 60.0, 2)} min = ${f(solvedTimeS / 3600.0, 3)} h")
                }
                FaradaySolveMode.CURRENT_REQUIRED -> {
                    appendLine("I = (m · n · F) / (M · t · η)")
                    appendLine("Q = (${f(solvedMassG, 4)} × ${f(electrons, 0)} × 96485.33) / (${f(molarMass, 3)} × ${f(eta, 3)}) = ${f(chargeC, 2)} C")
                    appendLine("I = Q / t = ${f(solvedCurrentA, 4)} A (${f(solvedCurrentA * 1000.0, 2)} mA)")
                }
            }
            if (currentDensity != null && validArea != null) {
                appendLine("j = I / A = ${f(solvedCurrentA * 1000.0, 2)} mA / ${f(validArea, 2)} cm² = ${f(currentDensity, 2)} mA/cm²")
            }
            if (thicknessUm != null && thicknessNm != null && validDensity != null && validArea != null) {
                appendLine("d = m / (ρ · A) = ${f(solvedMassG, 5)} / (${f(validDensity, 2)} × ${f(validArea, 2)}) cm")
                appendLine("d = ${f(thicknessNm, 1)} nm (${f(thicknessUm, 4)} µm)")
            }
            if (stpGasMl != null) {
                appendLine("V_STP = n_gas × 22,414 mL/mol = ${f(stpGasMl, 2)} mL (0 °C, 1 atm)")
            }
        }.trimEnd()

        return FaradayResult(
            mode = mode,
            massGrams = solvedMassG,
            timeSeconds = solvedTimeS,
            currentAmps = solvedCurrentA,
            chargeCoulombs = chargeC,
            chargeMah = chargeMah,
            molesElectrons = molesE,
            molesDeposited = molesDep,
            efficiencyPercent = efficiencyPercent,
            areaCm2 = validArea,
            currentDensityMaCm2 = currentDensity,
            thicknessNm = thicknessNm,
            thicknessUm = thicknessUm,
            stpGasVolumeMl = stpGasMl,
            stepByStepMath = stepMath
        )
    }

    fun convertReferencePotential(
        inputPotentialV: Double,
        fromRef: ReferenceElectrode,
        toRef: ReferenceElectrode,
        pH: Double,
        tempK: Double,
        customOffsetV: Double
    ): RefConversionResult? {
        if (!inputPotentialV.isFinite() || !pH.isFinite() || !tempK.isFinite() || !customOffsetV.isFinite()) return null
        if (tempK <= 0.0) return null

        val clampedPh = pH.coerceIn(0.0, 14.0)
        val slope = nernstSlopePerPh(tempK)
        val fromOff = fromRef.effectiveOffsetVsShe(clampedPh, tempK, customOffsetV)
        val toOff = toRef.effectiveOffsetVsShe(clampedPh, tempK, customOffsetV)

        val eShe = inputPotentialV + fromOff
        val eConverted = eShe - toOff

        val formula = buildFormulaString(
            fromRef = fromRef,
            toRef = toRef,
            fromOff = fromOff,
            toOff = toOff,
            slope = slope
        )

        val quickTable = REFERENCE_ELECTRODES
            .filter { it.showInQuickTable }
            .map { ref ->
                val refOff = ref.effectiveOffsetVsShe(clampedPh, tempK, customOffsetV)
                val v = eShe - refOff
                RefConversionRow(
                    electrode = ref,
                    potentialV = v,
                    potentialMv = v * 1000.0
                )
            }

        return RefConversionResult(
            fromRef = fromRef,
            toRef = toRef,
            inputPotentialV = inputPotentialV,
            potentialVsSheV = eShe,
            convertedPotentialV = eConverted,
            convertedPotentialMv = eConverted * 1000.0,
            pH = clampedPh,
            tempK = tempK,
            nernstSlopeV = slope,
            formulaApplied = formula,
            quickTable = quickTable
        )
    }

    private fun buildFormulaString(
        fromRef: ReferenceElectrode,
        toRef: ReferenceElectrode,
        fromOff: Double,
        toOff: Double,
        slope: Double
    ): String {
        val f = { v: Double -> String.format(Locale.US, "%.3f", abs(v)) }
        val slopeStr = String.format(Locale.US, "%.5f", slope)
        val termFrom = when {
            fromRef.isRhe -> " − $slopeStr × pH"
            abs(fromOff) < 1e-6 -> ""
            fromOff >= 0.0 -> " + ${f(fromOff)}"
            else -> " − ${f(fromOff)}"
        }
        val termTo = when {
            toRef.isRhe -> " + $slopeStr × pH"
            abs(toOff) < 1e-6 -> ""
            toOff >= 0.0 -> " − ${f(toOff)}"
            else -> " + ${f(toOff)}"
        }
        val combined = termFrom + termTo
        return if (combined.isEmpty()) {
            "E(${toRef.shortLabel}) = E(${fromRef.shortLabel})"
        } else {
            "E(${toRef.shortLabel}) = E(${fromRef.shortLabel})$combined"
        }
    }

    fun formatSignedV(value: Double, decimals: Int = 3): String {
        if (!value.isFinite()) return "—"
        val rounded = if (abs(value) < 0.00005) 0.0 else value
        return String.format(Locale.US, "%+.${decimals}f V", rounded)
    }

    fun formatSignedMv(value: Double, decimals: Int = 1): String {
        if (!value.isFinite()) return "—"
        val rounded = if (abs(value) < 0.05) 0.0 else value
        return String.format(Locale.US, "%+.${decimals}f mV", rounded)
    }
}
