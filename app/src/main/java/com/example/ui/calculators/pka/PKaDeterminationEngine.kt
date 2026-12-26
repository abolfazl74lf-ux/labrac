package com.example.ui.calculators.pka

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow

enum class ElectrolyteType(val label: String, val shortLabel: String) {
    WEAK_ACID("Weak Acid (HA)", "Acid (HA)"),
    WEAK_BASE("Weak Base (B)", "Base (B)")
}

enum class ConductivityInputMode(val label: String) {
    MOLAR("Enter Λₘ (S·cm²/mol)"),
    METER("Enter κ (Meter Reading)")
}

enum class ConductivityMeterUnit(val label: String, val toSPerCm: Double) {
    MICRO_S_CM("µS/cm", 1e-6),
    MILLI_S_CM("mS/cm", 1e-3)
}

enum class ThermoInputMode(val label: String) {
    DIRECT_DG("Direct ΔG°"),
    FROM_DH_DS("From ΔH° & ΔS°")
}

enum class EnergyUnit(val label: String, val toKjPerMol: Double) {
    KJ_MOL("kJ/mol", 1.0),
    KCAL_MOL("kcal/mol", 4.184)
}

object PKaDeterminationEngine {

    const val GAS_CONSTANT_KJ = 8.314462618e-3 // kJ / (mol · K)
    const val STANDARD_PKW_25C = 14.00
    const val STANDARD_KW_25C = 1.0e-14
    const val KCAL_TO_KJ = 4.184

    /**
     * Compute Kw and pKw at temperature (°C).
     * Strictly pKw = 14.00 (Kw = 1.0e-14, pKw = -log10(Kw)) at 25.0 °C standard conditions.
     */
    fun getKwAtTemperature(tempC: Double = 25.0): Pair<Double, Double> {
        if (abs(tempC - 25.0) < 0.05) {
            return Pair(STANDARD_KW_25C, STANDARD_PKW_25C)
        }
        val T = (tempC + 273.15).coerceAtLeast(1.0) // Kelvin
        val T0 = 298.15 // 25.0 °C reference in Kelvin
        // Temperature-dependent empirical relation anchored at pKw(25.0 °C) = 14.00:
        val pKwFromTemp = STANDARD_PKW_25C + 4470.99 * ((1.0 / T) - (1.0 / T0)) + 0.01706 * (T - T0)
        val Kw = 10.0.pow(-pKwFromTemp)
        val pKw = -log10(Kw)
        return Pair(Kw, pKw)
    }

    fun pow10(exponent: Double): Double = 10.0.pow(exponent)

    fun formatScientific(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "N/A"
        if (value == 0.0) return "0.0"
        return if (value < 0.001 || value >= 10000.0) {
            String.format(Locale.US, "%.3e", value).replace("e-0", "e-").replace("e+0", "e+")
        } else {
            String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        }
    }

    /**
     * Fractional species distribution at a given pH for a monoprotic equilibrium (HA ⇌ H⁺ + A⁻).
     * Returns Pair(α₀, α₁) where α₀ is the protonated species fraction and α₁ is deprotonated.
     */
    fun speciesFractions(pH: Double, pKa: Double): Pair<Double, Double> {
        val diff = (pH - pKa).coerceIn(-30.0, 30.0)
        val alpha0 = 1.0 / (1.0 + 10.0.pow(diff))
        val alpha1 = 1.0 - alpha0
        return alpha0 to alpha1
    }

    /** Finds the closest literature reference compound within ±[maxDelta] pKa units. */
    fun findClosestReference(pKa: Double, maxDelta: Double = 0.5): PKaPreset? {
        if (!pKa.isFinite()) return null
        return PKA_REFERENCE_PRESETS
            .minByOrNull { abs(it.expectedPka - pKa) }
            ?.takeIf { abs(it.expectedPka - pKa) <= maxDelta }
    }

    // ==========================================
    // 1. Direct Equilibrium & pH Method
    //    (Exact charge balance with water autoionization)
    // ==========================================
    data class DirectPHResult(
        val Ka: Double,
        val pKa: Double,
        val pKb: Double,
        val hConc: Double,
        val ionizationDegreePct: Double,
        val pKw: Double,
        val electrolyteType: ElectrolyteType = ElectrolyteType.WEAK_ACID,
        val ohConc: Double = 0.0,
        val Kb: Double = 0.0,
        val waterAutoionizationSignificant: Boolean = false
    )

    fun calcPkaFromPH(
        initialConcentration: Double,
        measuredPH: Double,
        tempC: Double = 25.0,
        electrolyteType: ElectrolyteType = ElectrolyteType.WEAK_ACID
    ): Result<DirectPHResult> {
        if (!initialConcentration.isFinite() || initialConcentration <= 0.0) {
            return Result.failure(IllegalArgumentException("Initial concentration C₀ must be greater than 0."))
        }
        if (!measuredPH.isFinite()) {
            return Result.failure(IllegalArgumentException("Please enter a valid numeric pH value."))
        }

        val (kw, pKw) = getKwAtTemperature(tempC)
        val hConc = 10.0.pow(-measuredPH)
        val ohConc = kw / hConc
        if (!hConc.isFinite() || !ohConc.isFinite() || hConc <= 0.0 || ohConc <= 0.0) {
            return Result.failure(IllegalArgumentException("Measured pH is out of computable equilibrium range."))
        }

        return when (electrolyteType) {
            ElectrolyteType.WEAK_ACID -> {
                // Exact charge balance: [A⁻] = [H⁺] - Kw/[H⁺]
                val aMinus = hConc - ohConc
                if (aMinus <= 0.0) {
                    return Result.failure(
                        IllegalArgumentException(
                            "For a weak acid (HA), pH must be below neutral (${String.format(Locale.US, "%.2f", pKw / 2.0)} at ${String.format(Locale.US, "%.1f", tempC)} °C) so [H⁺] > [OH⁻]."
                        )
                    )
                }
                if (aMinus >= initialConcentration) {
                    return Result.failure(
                        IllegalArgumentException(
                            "Dissociated concentration [A⁻] (${formatScientific(aMinus)} M) equals or exceeds C₀ (${formatScientific(initialConcentration)} M). The acid appears fully dissociated or C₀ is too low."
                        )
                    )
                }
                val Ka = (hConc * aMinus) / (initialConcentration - aMinus)
                if (!Ka.isFinite() || Ka <= 0.0) {
                    return Result.failure(IllegalArgumentException("Unable to compute a valid Kₐ from these inputs."))
                }
                val pKa = -log10(Ka)
                val pKb = pKw - pKa
                val Kb = 10.0.pow(-pKb)
                val alphaPct = (aMinus / initialConcentration) * 100.0
                val autoIonSig = (ohConc / hConc) > 0.01

                Result.success(
                    DirectPHResult(
                        Ka = Ka,
                        pKa = pKa,
                        pKb = pKb,
                        hConc = hConc,
                        ionizationDegreePct = alphaPct,
                        pKw = pKw,
                        electrolyteType = ElectrolyteType.WEAK_ACID,
                        ohConc = ohConc,
                        Kb = Kb,
                        waterAutoionizationSignificant = autoIonSig
                    )
                )
            }

            ElectrolyteType.WEAK_BASE -> {
                // Exact charge balance: [BH⁺] = [OH⁻] - [H⁺], where [OH⁻] = Kw / [H⁺]
                val bhPlus = ohConc - hConc
                if (bhPlus <= 0.0) {
                    return Result.failure(
                        IllegalArgumentException(
                            "For a weak base (B), pH must be above neutral (${String.format(Locale.US, "%.2f", pKw / 2.0)} at ${String.format(Locale.US, "%.1f", tempC)} °C) so [OH⁻] > [H⁺]."
                        )
                    )
                }
                if (bhPlus >= initialConcentration) {
                    return Result.failure(
                        IllegalArgumentException(
                            "Protonated concentration [BH⁺] (${formatScientific(bhPlus)} M) equals or exceeds C₀ (${formatScientific(initialConcentration)} M). The base appears fully dissociated or C₀ is too low."
                        )
                    )
                }
                val Kb = (ohConc * bhPlus) / (initialConcentration - bhPlus)
                if (!Kb.isFinite() || Kb <= 0.0) {
                    return Result.failure(IllegalArgumentException("Unable to compute a valid Kb from these inputs."))
                }
                val pKb = -log10(Kb)
                val pKa = pKw - pKb
                val Ka = 10.0.pow(-pKa)
                val alphaPct = (bhPlus / initialConcentration) * 100.0
                val autoIonSig = (hConc / ohConc) > 0.01

                Result.success(
                    DirectPHResult(
                        Ka = Ka,
                        pKa = pKa,
                        pKb = pKb,
                        hConc = hConc,
                        ionizationDegreePct = alphaPct,
                        pKw = pKw,
                        electrolyteType = ElectrolyteType.WEAK_BASE,
                        ohConc = ohConc,
                        Kb = Kb,
                        waterAutoionizationSignificant = autoIonSig
                    )
                )
            }
        }
    }

    // ==========================================
    // 1b. Titration Half-Neutralization Point Helper
    // ==========================================
    data class TitrationHalfPointResult(
        val halfVolume: Double,
        val pKa: Double,
        val Ka: Double,
        val pKb: Double,
        val pKw: Double = STANDARD_PKW_25C
    )

    fun calcPkaFromTitrationHalfPoint(
        vEquiv: Double,
        halfV_pH: Double,
        tempC: Double = 25.0
    ): Result<TitrationHalfPointResult> {
        if (!vEquiv.isFinite() || vEquiv <= 0.0) {
            return Result.failure(IllegalArgumentException("Equivalence volume Veq must be greater than 0 mL."))
        }
        if (!halfV_pH.isFinite()) {
            return Result.failure(IllegalArgumentException("Please enter a valid pH at Veq / 2."))
        }
        val halfVolume = vEquiv / 2.0
        val pKa = halfV_pH
        val Ka = 10.0.pow(-pKa)
        val (_, pKw) = getKwAtTemperature(tempC)
        val pKb = pKw - pKa

        return Result.success(
            TitrationHalfPointResult(
                halfVolume = halfVolume,
                pKa = pKa,
                Ka = Ka,
                pKb = pKb,
                pKw = pKw
            )
        )
    }

    // ==========================================
    // 2. Spectrophotometric (UV-Vis) Method
    //    pKa = pH - log₁₀((A - A(HA)) / (A(A⁻) - A))
    // ==========================================
    data class UVVisResult(
        val pKa: Double,
        val Ka: Double,
        val pKb: Double,
        val logRatio: Double,
        val alphaPct: Double,
        val pKw: Double = STANDARD_PKW_25C
    )

    fun calcPkaFromSpectrophotometry(
        pH: Double,
        absorbanceHA: Double,
        absorbanceAminus: Double,
        absorbanceIntermediate: Double,
        tempC: Double = 25.0
    ): Result<UVVisResult> {
        if (!pH.isFinite() || !absorbanceHA.isFinite() || !absorbanceAminus.isFinite() || !absorbanceIntermediate.isFinite()) {
            return Result.failure(IllegalArgumentException("Please enter valid numeric values for pH and all absorbances."))
        }
        if (absorbanceHA == absorbanceAminus) {
            return Result.failure(IllegalArgumentException("A(HA) and A(A⁻) cannot be identical (no spectral difference)."))
        }

        // Bidirectional range check: min(A(HA), A(A⁻)) < A < max(A(HA), A(A⁻))
        val minAbs = minOf(absorbanceHA, absorbanceAminus)
        val maxAbs = maxOf(absorbanceHA, absorbanceAminus)
        if (absorbanceIntermediate <= minAbs || absorbanceIntermediate >= maxAbs) {
            return Result.failure(
                IllegalArgumentException(
                    "Intermediate absorbance A ($absorbanceIntermediate) must lie strictly between A(HA) ($absorbanceHA) and A(A⁻) ($absorbanceAminus)."
                )
            )
        }

        val num = absorbanceIntermediate - absorbanceHA
        val den = absorbanceAminus - absorbanceIntermediate
        val ratio = num / den
        val logRatio = log10(ratio)
        val pKa = pH - logRatio
        val Ka = 10.0.pow(-pKa)
        val (_, pKw) = getKwAtTemperature(tempC)
        val pKb = pKw - pKa
        val totalDelta = absorbanceAminus - absorbanceHA
        val alphaPct = ((absorbanceIntermediate - absorbanceHA) / totalDelta).coerceIn(0.0, 1.0) * 100.0

        return Result.success(
            UVVisResult(
                pKa = pKa,
                Ka = Ka,
                pKb = pKb,
                logRatio = logRatio,
                alphaPct = alphaPct,
                pKw = pKw
            )
        )
    }

    // ==========================================
    // 3. Conductometric Method (Ostwald Dilution Law)
    //    Λₘ = (1000 · κ_S/cm) / C_mol/L
    //    α = Λₘ / Λ₀
    //    Kₐ = (C · α²) / (1 - α)
    // ==========================================
    data class ConductometryResult(
        val alpha: Double,
        val dissociationPercent: Double,
        val Ka: Double,
        val pKa: Double,
        val pKb: Double,
        val pKw: Double = STANDARD_PKW_25C,
        val molarConductivity: Double = 0.0
    )

    fun kappaToMolarConductivity(
        kappaValue: Double,
        unit: ConductivityMeterUnit,
        concentrationMolPerL: Double
    ): Result<Double> {
        if (!concentrationMolPerL.isFinite() || concentrationMolPerL <= 0.0) {
            return Result.failure(IllegalArgumentException("Concentration C must be greater than 0."))
        }
        if (!kappaValue.isFinite() || kappaValue <= 0.0) {
            return Result.failure(IllegalArgumentException("Conductivity reading κ must be positive."))
        }
        val kappaSPerCm = kappaValue * unit.toSPerCm
        val lambdaM = (1000.0 * kappaSPerCm) / concentrationMolPerL
        if (!lambdaM.isFinite() || lambdaM <= 0.0) {
            return Result.failure(IllegalArgumentException("Computed Λₘ is out of valid range."))
        }
        return Result.success(lambdaM)
    }

    fun calcPkaFromConductivity(
        concentration: Double,
        molarConductivity: Double,
        limitingConductivity: Double,
        tempC: Double = 25.0
    ): Result<ConductometryResult> {
        if (!concentration.isFinite() || concentration <= 0.0) {
            return Result.failure(IllegalArgumentException("Concentration must be greater than 0."))
        }
        if (!molarConductivity.isFinite() || !limitingConductivity.isFinite() || molarConductivity <= 0.0 || limitingConductivity <= 0.0) {
            return Result.failure(IllegalArgumentException("Conductivity values must be positive numbers."))
        }
        if (molarConductivity >= limitingConductivity) {
            return Result.failure(
                IllegalArgumentException(
                    "Molar conductivity (Λₘ = ${String.format(Locale.US, "%.2f", molarConductivity)}) must be strictly less than limiting molar conductivity (Λ₀ = ${String.format(Locale.US, "%.2f", limitingConductivity)})."
                )
            )
        }

        val alpha = molarConductivity / limitingConductivity
        val Ka = (concentration * alpha * alpha) / (1.0 - alpha)
        val pKa = -log10(Ka)
        val (_, pKw) = getKwAtTemperature(tempC)
        val pKb = pKw - pKa

        return Result.success(
            ConductometryResult(
                alpha = alpha,
                dissociationPercent = alpha * 100.0,
                Ka = Ka,
                pKa = pKa,
                pKb = pKb,
                pKw = pKw,
                molarConductivity = molarConductivity
            )
        )
    }

    // ==========================================
    // 4. Thermodynamic Method (Standard Gibbs Free Energy)
    //    ΔG° = ΔH° − T·ΔS°
    //    ΔG° = −RT ln(Kₐ) = 2.302585 · R · T · pKₐ
    //    pKₐ = ΔG° / (ln(10) · R · T)
    // ==========================================
    data class ThermodynamicResult(
        val pKa: Double,
        val Ka: Double,
        val pKb: Double,
        val tKelvin: Double,
        val pKw: Double = STANDARD_PKW_25C,
        val deltaGKj: Double = 0.0
    )

    fun computeDeltaGKj(
        deltaH_kJ: Double,
        deltaS_JPerMolK: Double,
        tempC: Double
    ): Result<Double> {
        if (!deltaH_kJ.isFinite() || !deltaS_JPerMolK.isFinite() || !tempC.isFinite()) {
            return Result.failure(IllegalArgumentException("Please enter valid numeric values for ΔH°, ΔS°, and temperature."))
        }
        val tKelvin = tempC + 273.15
        if (tKelvin <= 0.0) {
            return Result.failure(IllegalArgumentException("Temperature in Kelvin must be > 0 K."))
        }
        val deltaG = deltaH_kJ - tKelvin * (deltaS_JPerMolK / 1000.0)
        return Result.success(deltaG)
    }

    fun calcPkaFromThermodynamics(
        deltaG_kJ: Double,
        tempC: Double = 25.0
    ): Result<ThermodynamicResult> {
        if (!deltaG_kJ.isFinite() || !tempC.isFinite()) {
            return Result.failure(IllegalArgumentException("Please enter a valid numeric ΔG° value."))
        }
        val tKelvin = tempC + 273.15
        if (tKelvin <= 0.0) {
            return Result.failure(IllegalArgumentException("Temperature in Kelvin must be > 0 K."))
        }

        // pKa = ΔG° / (ln(10) · R · T)
        val pKa = deltaG_kJ / (ln(10.0) * GAS_CONSTANT_KJ * tKelvin)
        val Ka = 10.0.pow(-pKa)
        val (_, pKw) = getKwAtTemperature(tempC)
        val pKb = pKw - pKa

        return Result.success(
            ThermodynamicResult(
                pKa = pKa,
                Ka = Ka,
                pKb = pKb,
                tKelvin = tKelvin,
                pKw = pKw,
                deltaGKj = deltaG_kJ
            )
        )
    }
}

// Preset and benchmark models
data class PKaPreset(
    val name: String,
    val formula: String,
    val description: String,
    val expectedPka: Double
)

val PKA_REFERENCE_PRESETS = listOf(
    PKaPreset("Hydrochloric Acid", "HCl", "Strong mineral acid", -6.3),
    PKaPreset("Trifluoroacetic Acid", "CF₃COOH", "Strong organic acid", 0.23),
    PKaPreset("Phosphoric Acid (pK₁)", "H₃PO₄", "Triprotic inorganic acid", 2.15),
    PKaPreset("Formic Acid", "HCOOH", "Simple carboxylic acid", 3.75),
    PKaPreset("Lactic Acid", "C₃H₆O₃", "α-Hydroxy carboxylic acid", 3.86),
    PKaPreset("Benzoic Acid", "C₆H₅COOH", "Aromatic carboxylic acid", 4.19),
    PKaPreset("Acetic Acid", "CH₃COOH", "Standard weak carboxylic acid", 4.76),
    PKaPreset("Carbonic Acid (pK₁)", "H₂CO₃", "Bicarbonate equilibrium", 6.35),
    PKaPreset("4-Nitrophenol", "O₂N–C₆H₄–OH", "Chromophoric phenol", 7.15),
    PKaPreset("Phenol Red", "C₁₉H₁₄O₅S", "Triarylmethane pH indicator", 7.90),
    PKaPreset("Ammonium (NH₄⁺)", "NH₄⁺", "Conjugate acid of ammonia", 9.25),
    PKaPreset("Phenol", "C₆H₅OH", "Aromatic weak acid", 9.99),
    PKaPreset("Water", "H₂O", "Amphoteric solvent autoionization", 14.00)
)
