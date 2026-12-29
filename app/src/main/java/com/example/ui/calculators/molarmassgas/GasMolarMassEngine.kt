package com.example.ui.calculators.molarmassgas

import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

const val R_L_ATM = 0.082057366080960
const val R_J_MOL_K = 8.31446261815324
const val AIR_MOLAR_MASS = 28.965
const val MMHG_PER_ATM = 760.0
const val BAR_PER_ATM = 1.01325

enum class GasCalcMode(val label: String) {
    IDEAL_DUMAS("Ideal / Dumas"),
    GRAHAMS_LAW("Graham's Law"),
    GAS_MIXTURE("Gas Mixture")
}

enum class DumasInputStyle(val label: String) {
    MASS_VOLUME("Mass & Volume (m, V)"),
    DENSITY("Direct Density (ρ)")
}

enum class MassUnit(val label: String, val toGrams: Double) {
    MG("mg", 0.001),
    G("g", 1.0),
    KG("kg", 1000.0),
    OZ("oz", 28.349523125),
    LB("lb", 453.59237)
}

enum class GasVolUnit(val label: String, val toLiters: Double) {
    UL("µL", 1e-6),
    ML("mL", 0.001),
    L("L", 1.0),
    M3("m³", 1000.0),
    FT3("ft³", 28.316846592)
}

enum class GasDensityUnit(val label: String, val toGramsPerLiter: Double) {
    G_PER_L("g/L", 1.0),
    KG_PER_M3("kg/m³", 1.0),
    MG_PER_ML("mg/mL", 1.0),
    G_PER_CM3("g/cm³", 1000.0)
}

enum class PressureUnit(val label: String, val toAtm: Double) {
    ATM("atm", 1.0),
    BAR("bar", 1.0 / 1.01325),
    MBAR("mbar", 1.0 / 1013.25),
    PA("Pa", 1.0 / 101325.0),
    KPA("kPa", 1.0 / 101.325),
    MPA("MPa", 1.0 / 0.101325),
    MMHG("mmHg", 1.0 / 760.0),
    TORR("Torr", 1.0 / 760.0),
    PSI("psi", 1.0 / 14.69594877551345)
}

enum class GasTempUnit(val label: String) {
    CELSIUS("°C"),
    KELVIN("K"),
    FAHRENHEIT("°F");

    fun toKelvin(value: Double): Double = when (this) {
        CELSIUS -> value + 273.15
        KELVIN -> value
        FAHRENHEIT -> (value - 32.0) * 5.0 / 9.0 + 273.15
    }

    fun fromKelvin(kelvin: Double): Double = when (this) {
        CELSIUS -> kelvin - 273.15
        KELVIN -> kelvin
        FAHRENHEIT -> (kelvin - 273.15) * 9.0 / 5.0 + 32.0
    }
}

enum class GrahamMeasureMode(val label: String) {
    TIME("Effusion Time (t)"),
    RATE("Effusion Rate (r)")
}

enum class TimeUnit(val label: String, val toSeconds: Double) {
    S("s", 1.0),
    MIN("min", 60.0)
}

enum class GasConditionPreset(
    val label: String,
    val tempC: Double,
    val pressureValue: Double,
    val pressureUnit: PressureUnit
) {
    STP_BAR("STP (0 °C, 1 bar)", 0.0, 1.0, PressureUnit.BAR),
    OLD_STP("Old STP (0 °C, 1 atm)", 0.0, 1.0, PressureUnit.ATM),
    SATP("SATP (25 °C, 1 bar)", 25.0, 1.0, PressureUnit.BAR),
    NTP("NTP (20 °C, 1 atm)", 20.0, 1.0, PressureUnit.ATM)
}

enum class GrahamRefGas(val label: String, val molarMass: Double?) {
    N2("N₂ (28.01)", 28.014),
    O2("O₂ (32.00)", 31.999),
    HE("He (4.003)", 4.0026),
    AR("Ar (39.95)", 39.948),
    CO2("CO₂ (44.01)", 44.009),
    AIR("Air (28.97)", 28.965),
    CUSTOM("Custom", null)
}

data class KnownGas(
    val formula: String,
    val name: String,
    val molarMass: Double,
    val isVolatileLiquid: Boolean = false
)

val COMMON_LAB_GASES: List<KnownGas> = listOf(
    KnownGas("H₂", "Hydrogen", 2.016),
    KnownGas("He", "Helium", 4.0026),
    KnownGas("CH₄", "Methane", 16.043),
    KnownGas("NH₃", "Ammonia", 17.031),
    KnownGas("Ne", "Neon", 20.180),
    KnownGas("C₂H₂", "Acetylene", 26.038),
    KnownGas("CO", "Carbon Monoxide", 28.010),
    KnownGas("N₂", "Nitrogen", 28.014),
    KnownGas("C₂H₄", "Ethylene", 28.054),
    KnownGas("Dry Air", "Dry Air", 28.965),
    KnownGas("NO", "Nitric Oxide", 30.006),
    KnownGas("C₂H₆", "Ethane", 30.070),
    KnownGas("O₂", "Oxygen", 31.999),
    KnownGas("H₂S", "Hydrogen Sulfide", 34.081),
    KnownGas("HCl", "Hydrogen Chloride", 36.461),
    KnownGas("Ar", "Argon", 39.948),
    KnownGas("CO₂", "Carbon Dioxide", 44.009),
    KnownGas("N₂O", "Nitrous Oxide", 44.013),
    KnownGas("C₃H₈", "Propane", 44.097),
    KnownGas("C₃H₆O", "Acetone", 58.080, isVolatileLiquid = true),
    KnownGas("C₄H₁₀", "Butane", 58.122),
    KnownGas("SO₂", "Sulfur Dioxide", 64.066),
    KnownGas("Cl₂", "Chlorine", 70.906),
    KnownGas("C₅H₁₂", "Pentane", 72.149, isVolatileLiquid = true),
    KnownGas("C₄H₁₀O", "Diethyl Ether", 74.122, isVolatileLiquid = true),
    KnownGas("CH₂Cl₂", "Dichloromethane", 84.933, isVolatileLiquid = true),
    KnownGas("C₆H₁₄", "Hexane", 86.175, isVolatileLiquid = true),
    KnownGas("CHCl₃", "Chloroform", 119.378, isVolatileLiquid = true),
    KnownGas("SF₆", "Sulfur Hexafluoride", 146.055),
    KnownGas("CCl₄", "Carbon Tetrachloride", 153.823, isVolatileLiquid = true)
)

data class GasMatch(
    val gas: KnownGas,
    val percentError: Double
)

data class GasMixtureComponent(
    val id: String,
    val name: String,
    val molarMassInput: String,
    val fractionInput: String
)

data class MixtureComponentBreakdown(
    val name: String,
    val molarMass: Double,
    val inputFraction: Double,
    val normalizedMoleFractionPct: Double,
    val massFractionPct: Double
)

enum class GasMixturePreset(
    val label: String,
    val shortLabel: String,
    val components: List<GasMixtureComponent>
) {
    DRY_AIR(
        label = "Dry Air",
        shortLabel = "Dry Air",
        components = listOf(
            GasMixtureComponent("air_n2", "N₂", "28.014", "78.08"),
            GasMixtureComponent("air_o2", "O₂", "31.999", "20.95"),
            GasMixtureComponent("air_ar", "Ar", "39.948", "0.93"),
            GasMixtureComponent("air_co2", "CO₂", "44.009", "0.04")
        )
    ),
    FORMING_GAS(
        label = "Forming Gas (5% H₂ / 95% N₂)",
        shortLabel = "Forming Gas",
        components = listOf(
            GasMixtureComponent("fg_n2", "N₂", "28.014", "95"),
            GasMixtureComponent("fg_h2", "H₂", "2.016", "5")
        )
    ),
    P5_GAS(
        label = "95% Ar / 5% CH₄ (P-5)",
        shortLabel = "P-5 Gas",
        components = listOf(
            GasMixtureComponent("p5_ar", "Ar", "39.948", "95"),
            GasMixtureComponent("p5_ch4", "CH₄", "16.043", "5")
        )
    )
}

data class DerivedGasProperties(
    val moles: Double?,
    val densityGPerL: Double,
    val densityKgPerM3: Double,
    val molarVolumeLPerMol: Double,
    val specificGravityVsAir: Double,
    val isLighterThanAir: Boolean,
    val vRmsMetersPerSec: Double
)

data class GasCalculationResult(
    val mode: GasCalcMode,
    val molarMassGPerMol: Double,
    val candidateMatches: List<GasMatch>,
    val derivedProperties: DerivedGasProperties? = null,
    val relativeRateRatio: Double? = null,
    val waterVaporPressureMmHg: Double? = null,
    val waterVaporPressureAtm: Double? = null,
    val waterVaporOutOfRange: Boolean = false,
    val dryPressureAtm: Double? = null,
    val mixtureFractionSumPct: Double? = null,
    val mixtureNormalizedWarning: Boolean = false,
    val mixtureBreakdown: List<MixtureComponentBreakdown> = emptyList(),
    val stepByStepLines: List<String> = emptyList(),
    val equationLine: String = "",
    val inputSummaryLines: List<String> = emptyList()
)

sealed class GasCalculationOutcome {
    object Empty : GasCalculationOutcome()
    data class Warning(val message: String, val waterVaporMmHg: Double? = null) : GasCalculationOutcome()
    data class Success(val result: GasCalculationResult) : GasCalculationOutcome()
}

object GasMolarMassEngine {

    /**
     * Antoine equation for saturated liquid water vapor pressure (valid ~1–100 °C).
     * log10(P_mmHg) = 8.07131 - 1730.63 / (233.426 + T_C)
     */
    fun waterVaporPressureMmHg(tempC: Double): Double {
        if (!tempC.isFinite()) return 0.0
        val exponent = 8.07131 - (1730.63 / (233.426 + tempC))
        return 10.0.pow(exponent)
    }

    fun matchCandidateGases(
        molarMass: Double,
        tolerancePercent: Double = 5.0,
        maxMatches: Int = 2
    ): List<GasMatch> {
        if (!molarMass.isFinite() || molarMass <= 0.0) return emptyList()
        return COMMON_LAB_GASES
            .map { gas ->
                val pctErr = ((molarMass - gas.molarMass) / gas.molarMass) * 100.0
                GasMatch(gas, pctErr)
            }
            .filter { abs(it.percentError) <= tolerancePercent }
            .sortedBy { abs(it.percentError) }
            .take(maxMatches)
    }

    fun calculateIdealDumas(
        inputStyle: DumasInputStyle,
        massStr: String,
        massUnit: MassUnit,
        volStr: String,
        volUnit: GasVolUnit,
        densityStr: String,
        densityUnit: GasDensityUnit,
        pressureStr: String,
        pressureUnit: PressureUnit,
        tempStr: String,
        tempUnit: GasTempUnit,
        collectedOverWater: Boolean,
        realGasEnabled: Boolean,
        zFactorStr: String
    ): GasCalculationOutcome {
        val pVal = pressureStr.parseCleanDouble()
        val tVal = tempStr.parseCleanDouble()
        val zVal = if (realGasEnabled) zFactorStr.parseCleanDouble() else 1.0

        val hasPrimaryInput = when (inputStyle) {
            DumasInputStyle.MASS_VOLUME -> massStr.isNotBlank() && volStr.isNotBlank()
            DumasInputStyle.DENSITY -> densityStr.isNotBlank()
        }
        if (!hasPrimaryInput || pressureStr.isBlank() || tempStr.isBlank()) {
            return GasCalculationOutcome.Empty
        }

        if (tVal == null) return GasCalculationOutcome.Warning("Enter a valid temperature value.")
        val tempK = tempUnit.toKelvin(tVal)
        val tempC = tempK - 273.15
        if (tempK <= 0.0) {
            return GasCalculationOutcome.Warning("Temperature must be above absolute zero (−273.15 °C / 0 K).")
        }

        if (pVal == null || pVal <= 0.0) {
            return GasCalculationOutcome.Warning("Pressure must be greater than 0.")
        }
        val totalPAtm = pVal * pressureUnit.toAtm
        val totalPPa = totalPAtm * 101325.0

        if (realGasEnabled && (zVal == null || zVal <= 0.0 || !zVal.isFinite())) {
            return GasCalculationOutcome.Warning("Compressibility factor Z must be a positive number.")
        }
        val effectiveZ = zVal ?: 1.0

        val pWaterMmHg = if (collectedOverWater) waterVaporPressureMmHg(tempC) else null
        val pWaterAtm = pWaterMmHg?.div(MMHG_PER_ATM)
        val waterOutOfRange = collectedOverWater && (tempC < 1.0 || tempC > 100.0)
        val dryPAtm = if (pWaterAtm != null) totalPAtm - pWaterAtm else totalPAtm

        if (collectedOverWater && dryPAtm <= 0.0) {
            return GasCalculationOutcome.Warning(
                message = String.format(
                    Locale.US,
                    "Total pressure (%.2f mmHg) must exceed water vapor pressure P_H₂O (%.2f mmHg at %.1f °C).",
                    totalPAtm * MMHG_PER_ATM,
                    pWaterMmHg ?: 0.0,
                    tempC
                ),
                waterVaporMmHg = pWaterMmHg
            )
        }

        val effectivePPa = dryPAtm * 101325.0
        val densityGPerL: Double
        val moles: Double?
        val molarMass: Double
        val steps = mutableListOf<String>()
        val inputSummary = mutableListOf<String>()

        when (inputStyle) {
            DumasInputStyle.MASS_VOLUME -> {
                val mVal = massStr.parseCleanDouble()
                val vVal = volStr.parseCleanDouble()
                if (mVal == null || mVal <= 0.0) {
                    return GasCalculationOutcome.Warning("Gas mass must be greater than 0.")
                }
                if (vVal == null || vVal <= 0.0) {
                    return GasCalculationOutcome.Warning("Gas volume must be greater than 0.")
                }
                val massG = mVal * massUnit.toGrams
                val volL = vVal * volUnit.toLiters
                densityGPerL = massG / volL
                moles = (dryPAtm * volL) / (effectiveZ * R_L_ATM * tempK)
                molarMass = (effectiveZ * massG * R_L_ATM * tempK) / (dryPAtm * volL)

                inputSummary += "Mass (m): ${fmtTrim(mVal)} ${massUnit.label} (${fmtSig(massG)} g)"
                inputSummary += "Volume (V): ${fmtTrim(vVal)} ${volUnit.label} (${fmtSig(volL)} L)"

                steps += "m = ${fmtSig(massG)} g"
                steps += "V = ${fmtSig(volL)} L"
            }

            DumasInputStyle.DENSITY -> {
                val rhoVal = densityStr.parseCleanDouble()
                if (rhoVal == null || rhoVal <= 0.0) {
                    return GasCalculationOutcome.Warning("Gas density must be greater than 0.")
                }
                densityGPerL = rhoVal * densityUnit.toGramsPerLiter
                moles = null
                molarMass = (effectiveZ * densityGPerL * R_L_ATM * tempK) / dryPAtm

                inputSummary += "Density (ρ): ${fmtTrim(rhoVal)} ${densityUnit.label} (${fmtSig(densityGPerL)} g/L)"
                steps += "ρ = ${fmtSig(densityGPerL)} g/L"
            }
        }

        if (!molarMass.isFinite() || molarMass <= 0.0) {
            return GasCalculationOutcome.Warning("Calculation overflowed. Check input magnitudes.")
        }

        inputSummary += "Pressure (P): ${fmtTrim(pVal)} ${pressureUnit.label} (${fmtSig(totalPAtm)} atm)"
        inputSummary += "Temperature (T): ${fmtTrim(tVal)} ${tempUnit.label} (${fmtFixed(tempK, 2)} K)"
        if (collectedOverWater && pWaterMmHg != null && pWaterAtm != null) {
            inputSummary += "Wet-gas P_H₂O(${fmtFixed(tempC, 1)} °C): ${fmtFixed(pWaterMmHg, 2)} mmHg (${fmtFixed(pWaterAtm, 5)} atm)"
            inputSummary += "Dry gas P_dry: ${fmtSig(dryPAtm)} atm"
        }
        if (realGasEnabled) {
            inputSummary += "Compressibility (Z): ${fmtTrim(effectiveZ)}"
        }

        steps += "P_total = ${fmtSig(totalPAtm)} atm = ${fmtFixed(totalPPa, 1)} Pa"
        if (collectedOverWater && pWaterMmHg != null && pWaterAtm != null) {
            steps += "P_H₂O(${fmtFixed(tempC, 1)} °C) = ${fmtFixed(pWaterMmHg, 2)} mmHg = ${fmtFixed(pWaterAtm, 5)} atm"
            steps += "P_dry = P_total − P_H₂O = ${fmtSig(dryPAtm)} atm (${fmtFixed(effectivePPa, 1)} Pa)"
        }
        steps += "T = ${fmtFixed(tempK, 2)} K (${fmtFixed(tempC, 2)} °C)"
        if (realGasEnabled) {
            steps += "Z = ${fmtTrim(effectiveZ)}"
        }

        val equation = if (inputStyle == DumasInputStyle.MASS_VOLUME) {
            val zPrefix = if (realGasEnabled) "${fmtTrim(effectiveZ)} × " else ""
            val mG = (massStr.parseCleanDouble() ?: 0.0) * massUnit.toGrams
            val vL = (volStr.parseCleanDouble() ?: 0.0) * volUnit.toLiters
            "M = ${zPrefix}mRT / (PV) = (${zPrefix}${fmtSig(mG)} × 0.082057 × ${fmtFixed(tempK, 2)}) / (${fmtSig(dryPAtm)} × ${fmtSig(vL)}) = ${fmtFixed(molarMass, 3)} g/mol"
        } else {
            val zPrefix = if (realGasEnabled) "${fmtTrim(effectiveZ)} × " else ""
            "M = ${zPrefix}ρRT / P = (${zPrefix}${fmtSig(densityGPerL)} × 0.082057 × ${fmtFixed(tempK, 2)}) / ${fmtSig(dryPAtm)} = ${fmtFixed(molarMass, 3)} g/mol"
        }

        val derived = computeDerivedProperties(
            molarMassGPerMol = molarMass,
            moles = moles,
            densityGPerL = densityGPerL,
            pressureAtm = dryPAtm,
            tempK = tempK,
            zFactor = effectiveZ
        )

        return GasCalculationOutcome.Success(
            GasCalculationResult(
                mode = GasCalcMode.IDEAL_DUMAS,
                molarMassGPerMol = molarMass,
                candidateMatches = matchCandidateGases(molarMass),
                derivedProperties = derived,
                waterVaporPressureMmHg = pWaterMmHg,
                waterVaporPressureAtm = pWaterAtm,
                waterVaporOutOfRange = waterOutOfRange,
                dryPressureAtm = dryPAtm,
                stepByStepLines = steps,
                equationLine = equation,
                inputSummaryLines = inputSummary
            )
        )
    }

    fun calculateGrahamsLaw(
        measureMode: GrahamMeasureMode,
        refGas: GrahamRefGas,
        customRefMassStr: String,
        refValueStr: String,
        unknownValueStr: String,
        timeUnit: TimeUnit
    ): GasCalculationOutcome {
        val refMass = refGas.molarMass ?: customRefMassStr.parseCleanDouble()
        if (refGas == GrahamRefGas.CUSTOM && customRefMassStr.isBlank()) {
            return GasCalculationOutcome.Empty
        }
        if (refValueStr.isBlank() || unknownValueStr.isBlank()) {
            return GasCalculationOutcome.Empty
        }
        if (refMass == null || refMass <= 0.0) {
            return GasCalculationOutcome.Warning("Reference gas molar mass must be greater than 0.")
        }
        val refVal = refValueStr.parseCleanDouble()
        val unkVal = unknownValueStr.parseCleanDouble()
        if (refVal == null || refVal <= 0.0 || unkVal == null || unkVal <= 0.0) {
            return GasCalculationOutcome.Warning("Effusion values must be greater than 0.")
        }

        val refLabel = if (refGas == GrahamRefGas.CUSTOM) "Custom Ref (${fmtTrim(refMass)} g/mol)" else refGas.label
        val rateRatioUnknownToRef: Double // r_unk / r_ref
        val unknownMass: Double
        val steps = mutableListOf<String>()
        val inputSummary = mutableListOf<String>()
        val equation: String

        inputSummary += "Reference Gas: $refLabel (M₁ = ${fmtFixed(refMass, 3)} g/mol)"

        when (measureMode) {
            GrahamMeasureMode.TIME -> {
                val tRefSec = refVal * timeUnit.toSeconds
                val tUnkSec = unkVal * timeUnit.toSeconds
                rateRatioUnknownToRef = tRefSec / tUnkSec
                val ratio = tUnkSec / tRefSec
                unknownMass = refMass * ratio * ratio

                inputSummary += "Reference Time (t₁): ${fmtTrim(refVal)} ${timeUnit.label} (${fmtSig(tRefSec)} s)"
                inputSummary += "Unknown Time (t₂): ${fmtTrim(unkVal)} ${timeUnit.label} (${fmtSig(tUnkSec)} s)"

                steps += "t₁ (ref) = ${fmtSig(tRefSec)} s, t₂ (unknown) = ${fmtSig(tUnkSec)} s"
                steps += "Relative rate r₂ / r₁ = t₁ / t₂ = ${fmtFixed(rateRatioUnknownToRef, 4)}"
                equation = "M₂ = M₁ × (t₂ / t₁)² = ${fmtFixed(refMass, 3)} × (${fmtSig(tUnkSec)} / ${fmtSig(tRefSec)})² = ${fmtFixed(unknownMass, 3)} g/mol"
            }

            GrahamMeasureMode.RATE -> {
                rateRatioUnknownToRef = unkVal / refVal
                val invRatio = refVal / unkVal
                unknownMass = refMass * invRatio * invRatio

                inputSummary += "Reference Rate (r₁): ${fmtTrim(refVal)}"
                inputSummary += "Unknown Rate (r₂): ${fmtTrim(unkVal)}"

                steps += "r₁ (ref) = ${fmtTrim(refVal)}, r₂ (unknown) = ${fmtTrim(unkVal)}"
                steps += "Relative rate r₂ / r₁ = ${fmtFixed(rateRatioUnknownToRef, 4)}"
                equation = "M₂ = M₁ × (r₁ / r₂)² = ${fmtFixed(refMass, 3)} × (${fmtTrim(refVal)} / ${fmtTrim(unkVal)})² = ${fmtFixed(unknownMass, 3)} g/mol"
            }
        }

        if (!unknownMass.isFinite() || unknownMass <= 0.0) {
            return GasCalculationOutcome.Warning("Calculation overflowed. Check input magnitudes.")
        }

        return GasCalculationOutcome.Success(
            GasCalculationResult(
                mode = GasCalcMode.GRAHAMS_LAW,
                molarMassGPerMol = unknownMass,
                candidateMatches = matchCandidateGases(unknownMass),
                relativeRateRatio = rateRatioUnknownToRef,
                stepByStepLines = steps,
                equationLine = equation,
                inputSummaryLines = inputSummary
            )
        )
    }

    fun calculateGasMixture(
        components: List<GasMixtureComponent>,
        pressureStr: String,
        pressureUnit: PressureUnit,
        tempStr: String,
        tempUnit: GasTempUnit
    ): GasCalculationOutcome {
        if (components.isEmpty()) return GasCalculationOutcome.Empty

        val parsed = components.mapNotNull { comp ->
            if (comp.molarMassInput.isBlank() && comp.fractionInput.isBlank()) return@mapNotNull null
            val m = comp.molarMassInput.parseCleanDouble() ?: return GasCalculationOutcome.Warning(
                "Enter a valid molar mass for ${comp.name.ifBlank { "component" }}."
            )
            val f = comp.fractionInput.parseCleanDouble() ?: return GasCalculationOutcome.Warning(
                "Enter a valid mole/volume % for ${comp.name.ifBlank { "component" }}."
            )
            if (m <= 0.0) return GasCalculationOutcome.Warning(
                "Molar mass for ${comp.name.ifBlank { "component" }} must be greater than 0."
            )
            if (f < 0.0) return GasCalculationOutcome.Warning(
                "Fraction for ${comp.name.ifBlank { "component" }} cannot be negative."
            )
            Triple(comp.name.ifBlank { "Gas" }, m, f)
        }

        if (parsed.isEmpty()) return GasCalculationOutcome.Empty
        val sumPct = parsed.sumOf { it.third }
        if (sumPct <= 0.0) {
            return GasCalculationOutcome.Warning("Total mole/volume % must be greater than 0.")
        }

        val tVal = tempStr.parseCleanDouble() ?: return GasCalculationOutcome.Warning("Enter a valid temperature.")
        val tempK = tempUnit.toKelvin(tVal)
        if (tempK <= 0.0) {
            return GasCalculationOutcome.Warning("Temperature must be above absolute zero (−273.15 °C / 0 K).")
        }
        val pVal = pressureStr.parseCleanDouble() ?: return GasCalculationOutcome.Warning("Enter a valid pressure.")
        if (pVal <= 0.0) return GasCalculationOutcome.Warning("Pressure must be greater than 0.")
        val pressureAtm = pVal * pressureUnit.toAtm

        val normalizedWarning = abs(sumPct - 100.0) > 0.05
        val mixMolarMass = parsed.sumOf { (_, m, f) -> (f / sumPct) * m }

        val breakdown = parsed.map { (name, m, f) ->
            val yNorm = f / sumPct
            val massFrac = (yNorm * m) / mixMolarMass
            MixtureComponentBreakdown(
                name = name,
                molarMass = m,
                inputFraction = f,
                normalizedMoleFractionPct = yNorm * 100.0,
                massFractionPct = massFrac * 100.0
            )
        }

        val densityGPerL = (pressureAtm * mixMolarMass) / (R_L_ATM * tempK)
        val derived = computeDerivedProperties(
            molarMassGPerMol = mixMolarMass,
            moles = null,
            densityGPerL = densityGPerL,
            pressureAtm = pressureAtm,
            tempK = tempK,
            zFactor = 1.0
        )

        val steps = mutableListOf<String>()
        val inputSummary = mutableListOf<String>()
        inputSummary += "Conditions: ${fmtTrim(tVal)} ${tempUnit.label} (${fmtFixed(tempK, 2)} K), ${fmtTrim(pVal)} ${pressureUnit.label} (${fmtSig(pressureAtm)} atm)"
        breakdown.forEach { b ->
            val line = "${b.name}: y = ${fmtFixed(b.normalizedMoleFractionPct, 2)}%, M = ${fmtFixed(b.molarMass, 3)} g/mol, w = ${fmtFixed(b.massFractionPct, 2)}%"
            inputSummary += line
            steps += line
        }
        if (normalizedWarning) {
            steps += "Normalized from ${fmtFixed(sumPct, 2)}% total to 100.00%."
        }
        val terms = breakdown.joinToString(" + ") { b ->
            "(${fmtFixed(b.normalizedMoleFractionPct / 100.0, 4)} × ${fmtFixed(b.molarMass, 2)})"
        }
        val equation = "M_mix = Σ yᵢ Mᵢ = $terms = ${fmtFixed(mixMolarMass, 3)} g/mol"

        return GasCalculationOutcome.Success(
            GasCalculationResult(
                mode = GasCalcMode.GAS_MIXTURE,
                molarMassGPerMol = mixMolarMass,
                candidateMatches = matchCandidateGases(mixMolarMass),
                derivedProperties = derived,
                mixtureFractionSumPct = sumPct,
                mixtureNormalizedWarning = normalizedWarning,
                mixtureBreakdown = breakdown,
                stepByStepLines = steps,
                equationLine = equation,
                inputSummaryLines = inputSummary
            )
        )
    }

    private fun computeDerivedProperties(
        molarMassGPerMol: Double,
        moles: Double?,
        densityGPerL: Double,
        pressureAtm: Double,
        tempK: Double,
        zFactor: Double
    ): DerivedGasProperties {
        val molarVol = (zFactor * R_L_ATM * tempK) / pressureAtm
        val specificGravity = molarMassGPerMol / AIR_MOLAR_MASS
        val mKgPerMol = molarMassGPerMol / 1000.0
        val vRms = sqrt((3.0 * R_J_MOL_K * tempK) / mKgPerMol)
        return DerivedGasProperties(
            moles = moles,
            densityGPerL = densityGPerL,
            densityKgPerM3 = densityGPerL, // 1 g/L == 1 kg/m³
            molarVolumeLPerMol = molarVol,
            specificGravityVsAir = specificGravity,
            isLighterThanAir = molarMassGPerMol < AIR_MOLAR_MASS,
            vRmsMetersPerSec = vRms
        )
    }

    fun buildFormattedReport(result: GasCalculationResult, includeTimestampHeader: Boolean = false, timestampText: String = ""): String {
        return buildString {
            append("Molar Mass of Gas — ${result.mode.label}\n")
            if (includeTimestampHeader && timestampText.isNotBlank()) {
                append("Date: $timestampText\n")
            }
            append("\nInputs:\n")
            result.inputSummaryLines.forEach { append("• $it\n") }

            append("\nResult:\n")
            append("• M = ${fmtFixed(result.molarMassGPerMol, 3)} g/mol (${fmtFixed(result.molarMassGPerMol, 3)} kg/kmol / Da)\n")

            result.relativeRateRatio?.let { ratio ->
                append("• Relative Rate Ratio (r₂/r₁) = ${fmtFixed(ratio, 4)}\n")
            }

            result.candidateMatches.firstOrNull()?.let { match ->
                val sign = if (match.percentError >= 0) "+" else ""
                append(
                    "• Closest Gas Match: ${match.gas.formula} — ${match.gas.name} " +
                        "(${fmtFixed(match.gas.molarMass, 2)} g/mol, Δ $sign${fmtFixed(match.percentError, 2)}%)\n"
                )
            }

            result.derivedProperties?.let { props ->
                append("\nDerived Gas Properties:\n")
                props.moles?.let { n ->
                    val nStr = if (n < 0.1) "${fmtFixed(n * 1000.0, 3)} mmol" else "${fmtFixed(n, 4)} mol"
                    append("• Moles (n): $nStr\n")
                }
                append("• Density (ρ): ${fmtFixed(props.densityGPerL, 4)} g/L (${fmtFixed(props.densityKgPerM3, 4)} kg/m³)\n")
                append("• Molar Volume (Vₘ): ${fmtFixed(props.molarVolumeLPerMol, 3)} L/mol\n")
                val buoyancy = if (props.isLighterThanAir) "Lighter than air ↑" else "Heavier than air ↓"
                append("• Specific Gravity vs Air: ${fmtFixed(props.specificGravityVsAir, 3)} ($buoyancy)\n")
                append("• RMS Speed (v_rms): ${fmtFixed(props.vRmsMetersPerSec, 1)} m/s\n")
            }

            if (result.equationLine.isNotBlank()) {
                append("\nEquation:\n${result.equationLine}\n")
            }
        }.trim()
    }
}

private fun String.parseCleanDouble(): Double? =
    this.trim().replace(",", "").replace("−", "-").toDoubleOrNull()?.takeIf { it.isFinite() }

fun fmtFixed(value: Double, decimals: Int): String =
    String.format(Locale.US, "%.${decimals}f", value)

fun fmtTrim(value: Double): String {
    if (!value.isFinite()) return "0"
    val str = String.format(Locale.US, "%.6f", value)
    return if (str.contains('.')) str.trimEnd('0').trimEnd('.') else str
}

fun fmtSig(value: Double): String {
    if (!value.isFinite()) return "0"
    val a = abs(value)
    return when {
        a == 0.0 -> "0"
        a >= 1000.0 -> String.format(Locale.US, "%.2f", value)
        a >= 1.0 -> String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        a >= 0.001 -> String.format(Locale.US, "%.5f", value).trimEnd('0').trimEnd('.')
        else -> String.format(Locale.US, "%.3e", value)
    }
}
