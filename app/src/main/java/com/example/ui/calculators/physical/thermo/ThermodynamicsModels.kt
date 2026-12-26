package com.example.ui.calculators.physical.thermo

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

const val GAS_CONSTANT_J_PER_MOL_K = 8.314462618
const val KJ_PER_KCAL = 4.184

enum class ThermoEnergyUnit(
    val enthalpyLabel: String,
    val entropyLabel: String,
    val shortLabel: String
) {
    KJ_PER_MOL(enthalpyLabel = "kJ/mol", entropyLabel = "J/(mol·K)", shortLabel = "kJ/mol"),
    KCAL_PER_MOL(enthalpyLabel = "kcal/mol", entropyLabel = "cal/(mol·K)", shortLabel = "kcal/mol");

    fun toKj(value: Double): Double = when (this) {
        KJ_PER_MOL -> value
        KCAL_PER_MOL -> value * KJ_PER_KCAL
    }

    fun fromKj(kjValue: Double): Double = when (this) {
        KJ_PER_MOL -> kjValue
        KCAL_PER_MOL -> kjValue / KJ_PER_KCAL
    }

    fun entropyToJ(value: Double): Double = toKj(value)
    fun entropyFromJ(jValue: Double): Double = fromKj(jValue)
}

enum class ThermoTempUnit(val label: String) {
    KELVIN("K"),
    CELSIUS("°C");

    fun toKelvin(value: Double): Double = when (this) {
        KELVIN -> value
        CELSIUS -> value + 273.15
    }

    fun fromKelvin(kelvin: Double): Double = when (this) {
        KELVIN -> kelvin
        CELSIUS -> kelvin - 273.15
    }
}

enum class KeqDirectionMode(val label: String) {
    DELTA_G_TO_KEQ("ΔG° → Keq"),
    KEQ_TO_DELTA_G("Keq → ΔG°")
}

enum class SpontaneityStatus(val label: String) {
    SPONTANEOUS("Spontaneous"),
    NON_SPONTANEOUS("Non-Spontaneous"),
    EQUILIBRIUM("At Equilibrium")
}

enum class ReactionDirection(val label: String) {
    FORWARD("Forward Shift (→ Products)"),
    REVERSE("Reverse Shift (← Reactants)"),
    EQUILIBRIUM("At Dynamic Equilibrium (⇌)")
}

data class ThermoPreset(
    val id: String,
    val label: String,
    val deltaHKj: Double,
    val deltaSJ: Double,
    val tempK: Double
)

object ThermoPresets {
    val haberAmmonia = ThermoPreset(
        id = "haber_ammonia",
        label = "Haber Ammonia",
        deltaHKj = -92.2,
        deltaSJ = -198.7,
        tempK = 298.15
    )
    val waterEvaporation = ThermoPreset(
        id = "water_evaporation",
        label = "Water Evaporation",
        deltaHKj = 40.65,
        deltaSJ = 108.9,
        tempK = 298.15
    )
    val endothermicAdsorption = ThermoPreset(
        id = "endothermic_adsorption",
        label = "Endothermic Adsorption",
        deltaHKj = 28.5,
        deltaSJ = 115.0,
        tempK = 298.15
    )
    val caco3Decomposition = ThermoPreset(
        id = "caco3_decomposition",
        label = "CaCO₃ Decomposition",
        deltaHKj = 178.3,
        deltaSJ = 160.5,
        tempK = 1150.0
    )

    val all: List<ThermoPreset> = listOf(
        haberAmmonia,
        waterEvaporation,
        endothermicAdsorption,
        caco3Decomposition
    )
}

data class GibbsCalculationResult(
    val deltaHKj: Double,
    val deltaSJ: Double,
    val tempK: Double,
    val deltaGKj: Double,
    val spontaneity: SpontaneityStatus,
    val drivingForceLabel: String,
    val crossoverTempK: Double?,
    val crossoverSummary: String,
    val plotMinTempK: Double,
    val plotMaxTempK: Double,
    val stepByStepMath: String
)

data class KeqCalculationResult(
    val deltaG0Kj: Double,
    val keq: Double,
    val lnKeq: Double,
    val pK: Double,
    val tempK: Double,
    val positionBadge: String,
    val stepByStepMath: String,
    // Non-standard reaction quotient Q results
    val qValue: Double? = null,
    val actualDeltaGKj: Double? = null,
    val direction: ReactionDirection? = null,
    val qStepByStepMath: String? = null
)

object ThermodynamicsEngine {

    fun parseNumber(raw: String): Double? {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun calculateGibbs(
        deltaHKj: Double,
        deltaSJ: Double,
        tempK: Double,
        energyUnit: ThermoEnergyUnit,
        tempUnit: ThermoTempUnit
    ): GibbsCalculationResult? {
        if (!deltaHKj.isFinite() || !deltaSJ.isFinite() || !tempK.isFinite() || tempK <= 0.0) {
            return null
        }

        val tDeltaSKj = tempK * (deltaSJ / 1000.0)
        val deltaGKj = deltaHKj - tDeltaSKj

        val spontaneity = when {
            abs(deltaGKj) <= 1e-4 -> SpontaneityStatus.EQUILIBRIUM
            deltaGKj < 0.0 -> SpontaneityStatus.SPONTANEOUS
            else -> SpontaneityStatus.NON_SPONTANEOUS
        }

        val drivingForce = when {
            deltaHKj < 0.0 && deltaSJ > 0.0 -> "Both favorable"
            deltaHKj > 0.0 && deltaSJ < 0.0 -> "Both unfavorable"
            deltaHKj < 0.0 && deltaSJ < 0.0 -> "Enthalpy-driven"
            else -> "Entropy-driven"
        }

        val rawTeqK = if (abs(deltaSJ) > 1e-6) (deltaHKj * 1000.0) / deltaSJ else null
        val crossoverTempK = rawTeqK?.takeIf { it.isFinite() && it > 0.0 }

        val crossoverSummary = when {
            deltaHKj < 0.0 && deltaSJ > 0.0 -> "Always spontaneous (all T)"
            deltaHKj > 0.0 && deltaSJ < 0.0 -> "Never spontaneous (all T)"
            crossoverTempK != null -> {
                val tDisplay = tempUnit.fromKelvin(crossoverTempK)
                val otherUnit = if (tempUnit == ThermoTempUnit.KELVIN) ThermoTempUnit.CELSIUS else ThermoTempUnit.KELVIN
                val tOther = otherUnit.fromKelvin(crossoverTempK)
                "${formatFixed(tDisplay, 1)} ${tempUnit.label} (${formatFixed(tOther, 1)} ${otherUnit.label})"
            }
            else -> "Undefined (ΔS ≈ 0)"
        }

        // Choose a clean plot & slider range spanning active T and crossover T_eq (if positive)
        val (plotMinK, plotMaxK) = computeTemperatureRangeK(tempK, crossoverTempK)

        val dHDisp = energyUnit.fromKj(deltaHKj)
        val dSDisp = energyUnit.entropyFromJ(deltaSJ)
        val tDeltaSDisp = energyUnit.fromKj(tDeltaSKj)
        val dGDisp = energyUnit.fromKj(deltaGKj)
        val stepMath = buildString {
            appendLine("ΔG = ΔH − T · ΔS")
            appendLine("T = ${formatFixed(tempK, 2)} K (${formatFixed(tempK - 273.15, 2)} °C)")
            appendLine("ΔH = ${formatFixed(dHDisp, 3)} ${energyUnit.enthalpyLabel}")
            appendLine("ΔS = ${formatFixed(dSDisp, 2)} ${energyUnit.entropyLabel}")
            appendLine("T · ΔS = ${formatFixed(tempK, 2)} × (${formatFixed(dSDisp, 2)} / 1000) = ${formatFixed(tDeltaSDisp, 3)} ${energyUnit.enthalpyLabel}")
            appendLine("ΔG = ${formatFixed(dHDisp, 3)} − (${formatFixed(tDeltaSDisp, 3)}) = ${formatFixed(dGDisp, 3)} ${energyUnit.enthalpyLabel}")
            if (crossoverTempK != null) {
                appendLine("Crossover Tₑq = ΔH / ΔS = ${formatFixed(crossoverTempK, 2)} K (${formatFixed(crossoverTempK - 273.15, 2)} °C)")
            } else {
                appendLine("Crossover Tₑq: $crossoverSummary")
            }
        }.trimEnd()

        return GibbsCalculationResult(
            deltaHKj = deltaHKj,
            deltaSJ = deltaSJ,
            tempK = tempK,
            deltaGKj = deltaGKj,
            spontaneity = spontaneity,
            drivingForceLabel = drivingForce,
            crossoverTempK = crossoverTempK,
            crossoverSummary = crossoverSummary,
            plotMinTempK = plotMinK,
            plotMaxTempK = plotMaxK,
            stepByStepMath = stepMath
        )
    }

    fun computeTemperatureRangeK(tempK: Double, crossoverTempK: Double?): Pair<Double, Double> {
        val anchorLow = if (crossoverTempK != null) min(tempK, crossoverTempK) else tempK
        val anchorHigh = if (crossoverTempK != null) max(tempK, crossoverTempK) else tempK
        val span = max(anchorHigh - anchorLow, 300.0)
        val rawMin = max(100.0, anchorLow - span * 0.45)
        val rawMax = anchorHigh + span * 0.45
        val finalMax = max(rawMax, rawMin + 300.0)
        return rawMin to finalMax
    }

    fun calculateEquilibrium(
        mode: KeqDirectionMode,
        deltaG0InputKj: Double?,
        keqInput: Double?,
        tempK: Double?,
        qInput: Double?,
        energyUnit: ThermoEnergyUnit
    ): KeqCalculationResult? {
        if (tempK == null || !tempK.isFinite() || tempK <= 0.0) return null
        val rtJ = GAS_CONSTANT_J_PER_MOL_K * tempK
        val rtKj = rtJ / 1000.0

        val (deltaG0Kj, keq, lnKeq) = when (mode) {
            KeqDirectionMode.DELTA_G_TO_KEQ -> {
                val dg = deltaG0InputKj ?: return null
                if (!dg.isFinite()) return null
                val lnK = -dg / rtKj
                val k = when {
                    lnK > 700.0 -> Double.POSITIVE_INFINITY
                    lnK < -700.0 -> 0.0
                    else -> exp(lnK)
                }
                Triple(dg, k, lnK)
            }
            KeqDirectionMode.KEQ_TO_DELTA_G -> {
                val k = keqInput ?: return null
                if (!k.isFinite() || k <= 0.0) return null
                val lnK = ln(k)
                val dg = -rtKj * lnK
                Triple(dg, k, lnK)
            }
        }

        val pK = -lnKeq / ln(10.0)
        val positionBadge = when {
            lnKeq > 6.9 -> "Strongly Product-Favored"
            lnKeq > 0.25 -> "Product-Favored"
            lnKeq >= -0.25 -> "Balanced (K ≈ 1)"
            lnKeq >= -6.9 -> "Reactant-Favored"
            else -> "Strongly Reactant-Favored"
        }

        val dgDisp = energyUnit.fromKj(deltaG0Kj)
        val rtDisp = energyUnit.fromKj(rtKj)
        val stepMath = buildString {
            appendLine("RT = ${formatFixed(GAS_CONSTANT_J_PER_MOL_K, 3)} × ${formatFixed(tempK, 2)} = ${formatFixed(rtJ, 1)} J/mol (${formatFixed(rtDisp, 3)} ${energyUnit.enthalpyLabel})")
            if (mode == KeqDirectionMode.DELTA_G_TO_KEQ) {
                appendLine("ln(Kₑq) = −ΔG° / RT = −(${formatFixed(dgDisp, 3)}) / ${formatFixed(rtDisp, 3)} = ${formatFixed(lnKeq, 4)}")
                appendLine("Kₑq = exp(${formatFixed(lnKeq, 4)}) = ${formatScientificCompact(keq)}")
            } else {
                appendLine("ln(Kₑq) = ln(${formatScientificCompact(keq)}) = ${formatFixed(lnKeq, 4)}")
                appendLine("ΔG° = −RT · ln(Kₑq) = −${formatFixed(rtDisp, 3)} × (${formatFixed(lnKeq, 4)}) = ${formatFixed(dgDisp, 3)} ${energyUnit.enthalpyLabel}")
            }
            appendLine("pK = −log₁₀(Kₑq) = ${formatFixed(pK, 3)}")
        }.trimEnd()

        // Optional non-standard reaction quotient Q
        var actualDeltaGKj: Double? = null
        var direction: ReactionDirection? = null
        var qMath: String? = null
        if (qInput != null && qInput.isFinite() && qInput > 0.0) {
            val lnQ = ln(qInput)
            val rtLnQKj = rtKj * lnQ
            val dGActual = deltaG0Kj + rtLnQKj
            actualDeltaGKj = dGActual
            direction = when {
                abs(lnQ - lnKeq) <= 0.02 || abs(dGActual) <= 0.05 -> ReactionDirection.EQUILIBRIUM
                dGActual < 0.0 -> ReactionDirection.FORWARD
                else -> ReactionDirection.REVERSE
            }
            val rtLnQDisp = energyUnit.fromKj(rtLnQKj)
            val dGActualDisp = energyUnit.fromKj(dGActual)
            qMath = buildString {
                appendLine("ΔG = ΔG° + RT · ln(Q)")
                appendLine("ln(Q) = ln(${formatScientificCompact(qInput)}) = ${formatFixed(lnQ, 4)}")
                appendLine("RT · ln(Q) = ${formatFixed(rtDisp, 3)} × (${formatFixed(lnQ, 4)}) = ${formatFixed(rtLnQDisp, 3)} ${energyUnit.enthalpyLabel}")
                appendLine("ΔG = ${formatFixed(dgDisp, 3)} + (${formatFixed(rtLnQDisp, 3)}) = ${formatFixed(dGActualDisp, 3)} ${energyUnit.enthalpyLabel}")
                appendLine("Comparison: Q ${when (direction) {
                    ReactionDirection.FORWARD -> "< Kₑq → shifts forward toward products"
                    ReactionDirection.REVERSE -> "> Kₑq → shifts reverse toward reactants"
                    ReactionDirection.EQUILIBRIUM -> "≈ Kₑq → dynamic equilibrium"
                }}")
            }.trimEnd()
        }

        return KeqCalculationResult(
            deltaG0Kj = deltaG0Kj,
            keq = keq,
            lnKeq = lnKeq,
            pK = pK,
            tempK = tempK,
            positionBadge = positionBadge,
            stepByStepMath = stepMath,
            qValue = qInput?.takeIf { it.isFinite() && it > 0.0 },
            actualDeltaGKj = actualDeltaGKj,
            direction = direction,
            qStepByStepMath = qMath
        )
    }

    fun formatFixed(value: Double, decimals: Int = 2): String {
        if (!value.isFinite()) return "—"
        val pattern = "%.${decimals}f"
        return String.format(Locale.US, pattern, value)
    }

    fun formatScientificCompact(value: Double): String {
        if (value.isNaN()) return "—"
        if (value.isInfinite()) return if (value > 0) "> 1e300" else "0"
        val a = abs(value)
        return when {
            a == 0.0 -> "0"
            a >= 10_000.0 || a < 0.001 -> String.format(Locale.US, "%.3e", value)
            a >= 100.0 -> String.format(Locale.US, "%.1f", value)
            a >= 10.0 -> String.format(Locale.US, "%.2f", value)
            a >= 1.0 -> String.format(Locale.US, "%.3f", value)
            else -> String.format(Locale.US, "%.4f", value)
        }
    }

    fun formatLog10Safe(value: Double): String {
        if (!value.isFinite() || value <= 0.0) return "—"
        return formatFixed(log10(value), 2)
    }

    // --- Van 't Hoff Multi-Point OLS & 2-Point Engine ---

    fun fitVanTHoff(
        points: List<VanTHoffPointK>,
        refTempK: Double,
        energyUnit: ThermoEnergyUnit,
        tempUnit: ThermoTempUnit
    ): VanTHoffRegressionResult? {
        val valid = points.filter {
            it.tempK.isFinite() && it.tempK > 0.0 && it.keq.isFinite() && it.keq > 0.0
        }.sortedBy { it.tempK }

        val n = valid.size
        if (n < 2 || !refTempK.isFinite() || refTempK <= 0.0) return null

        // Regression uses x = 1/T (K^-1) and y = ln(Keq) so:
        // slope m = -ΔH° / R, intercept b = ΔS° / R
        val xs = valid.map { 1.0 / it.tempK }
        val ys = valid.map { ln(it.keq) }
        val xMean = xs.average()
        val yMean = ys.average()

        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (i in 0 until n) {
            val dx = xs[i] - xMean
            val dy = ys[i] - yMean
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }
        if (sxx <= 1e-18 || !sxx.isFinite()) return null

        val slope = sxy / sxx
        val intercept = yMean - slope * xMean

        var rss = 0.0
        for (i in 0 until n) {
            val yHat = slope * xs[i] + intercept
            val err = ys[i] - yHat
            rss += err * err
        }

        val rSquared = if (syy > 1e-18) {
            (1.0 - rss / syy).coerceIn(0.0, 1.0)
        } else {
            1.0
        }

        var slopeSe: Double? = null
        var interceptSe: Double? = null
        if (n >= 3) {
            val variance = (rss / (n - 2)).coerceAtLeast(0.0)
            val sRes = kotlin.math.sqrt(variance)
            slopeSe = sRes / kotlin.math.sqrt(sxx)
            val meanXSq = xMean * xMean
            interceptSe = sRes * kotlin.math.sqrt((1.0 / n) + (meanXSq / sxx))
        }

        val deltaHKj = (-slope * GAS_CONSTANT_J_PER_MOL_K) / 1000.0
        val deltaHKjSe = slopeSe?.let { (it * GAS_CONSTANT_J_PER_MOL_K) / 1000.0 }
        val deltaSJ = intercept * GAS_CONSTANT_J_PER_MOL_K
        val deltaSJSe = interceptSe?.let { it * GAS_CONSTANT_J_PER_MOL_K }
        val deltaGRefKj = deltaHKj - refTempK * (deltaSJ / 1000.0)

        val qualityLabel = when {
            rSquared >= 0.995 -> "Excellent"
            rSquared >= 0.98 -> "Good"
            else -> "Check Points"
        }

        val thermicityLabel = when {
            abs(deltaHKj) < 0.05 -> "Athermal (ΔH° ≈ 0)"
            deltaHKj > 0.0 -> "Endothermic (ΔH° > 0)"
            else -> "Exothermic (ΔH° < 0)"
        }

        val entropyLabel = when {
            abs(deltaSJ) < 0.1 -> "Minimal Entropy Change"
            deltaSJ > 0.0 -> "Entropy Gain (ΔS° > 0)"
            else -> "Entropy Loss (ΔS° < 0)"
        }

        // Slope and intercept in 1000/T display coordinates:
        // y = (slope / 1000) * (1000/T) + intercept
        val slopePer1000 = slope / 1000.0
        val fittedPoints = valid.map { p ->
            val x1000 = 1000.0 / p.tempK
            VanTHoffFittedPoint(
                tempK = p.tempK,
                invT1000 = x1000,
                keq = p.keq,
                lnKeq = ln(p.keq),
                fittedLnKeq = slopePer1000 * x1000 + intercept
            )
        }

        val dHDisp = energyUnit.fromKj(deltaHKj)
        val dSDisp = energyUnit.entropyFromJ(deltaSJ)
        val dGRefDisp = energyUnit.fromKj(deltaGRefKj)
        val tRefDisp = tempUnit.fromKelvin(refTempK)
        val stepMath = buildString {
            appendLine("Linear form: ln(Kₑq) = (−ΔH°/R)·(1/T) + ΔS°/R")
            appendLine("Plot coords: ln(Kₑq) = ${formatFixed(slopePer1000, 4)}·(1000/T) + (${formatFixed(intercept, 4)})")
            appendLine("R = ${formatFixed(GAS_CONSTANT_J_PER_MOL_K, 7)} J/(mol·K), N = $n")
            appendLine("Slope m (in 1/T) = ${formatFixed(slope, 2)} K")
            appendLine("Intercept b = ${formatFixed(intercept, 4)}")
            appendLine("ΔH° = −m·R = ${formatFixed(dHDisp, 2)}${deltaHKjSe?.let { " ± ${formatFixed(energyUnit.fromKj(it), 2)}" } ?: ""} ${energyUnit.enthalpyLabel}")
            appendLine("ΔS° = b·R = ${formatFixed(dSDisp, 2)}${deltaSJSe?.let { " ± ${formatFixed(energyUnit.entropyFromJ(it), 2)}" } ?: ""} ${energyUnit.entropyLabel}")
            appendLine("ΔG°(Tref = ${formatFixed(tRefDisp, 2)} ${tempUnit.label}) = ΔH° − Tref·ΔS° = ${formatFixed(dGRefDisp, 2)} ${energyUnit.enthalpyLabel}")
            appendLine("R² = ${formatFixed(rSquared, 5)} ($qualityLabel)")
        }.trimEnd()

        return VanTHoffRegressionResult(
            n = n,
            slopePerK = slope,
            slopePer1000 = slopePer1000,
            intercept = intercept,
            rSquared = rSquared,
            deltaHKj = deltaHKj,
            deltaHKjSe = deltaHKjSe,
            deltaSJ = deltaSJ,
            deltaSJSe = deltaSJSe,
            refTempK = refTempK,
            deltaGRefKj = deltaGRefKj,
            qualityLabel = qualityLabel,
            thermicityLabel = thermicityLabel,
            entropyLabel = entropyLabel,
            points = fittedPoints,
            stepByStepMath = stepMath
        )
    }

    fun predictK2FromVanTHoff(
        deltaHKj: Double,
        t1K: Double,
        k1: Double,
        t2K: Double,
        energyUnit: ThermoEnergyUnit,
        tempUnit: ThermoTempUnit
    ): VanTHoffPredictK2Result? {
        if (!deltaHKj.isFinite() || !t1K.isFinite() || !t2K.isFinite() || !k1.isFinite()) return null
        if (t1K <= 0.0 || t2K <= 0.0 || k1 <= 0.0) return null

        val invDiff = (1.0 / t2K) - (1.0 / t1K)
        val lnRatio = -(deltaHKj * 1000.0 / GAS_CONSTANT_J_PER_MOL_K) * invDiff
        val lnK2 = ln(k1) + lnRatio
        val k2 = when {
            lnK2 > 700.0 -> Double.POSITIVE_INFINITY
            lnK2 < -700.0 -> 0.0
            else -> exp(lnK2)
        }
        val foldChange = when {
            lnRatio > 700.0 -> Double.POSITIVE_INFINITY
            lnRatio < -700.0 -> 0.0
            else -> exp(lnRatio)
        }

        val dHDisp = energyUnit.fromKj(deltaHKj)
        val t1Disp = tempUnit.fromKelvin(t1K)
        val t2Disp = tempUnit.fromKelvin(t2K)
        val stepMath = buildString {
            appendLine("ln(K₂ / K₁) = (−ΔH° / R) · (1/T₂ − 1/T₁)")
            appendLine("  = (−(${formatFixed(dHDisp, 2)} ${energyUnit.enthalpyLabel}) / R) · (1/${formatFixed(t2K, 2)} − 1/${formatFixed(t1K, 2)})")
            appendLine("T₁ = ${formatFixed(t1Disp, 2)} ${tempUnit.label} (${formatFixed(t1K, 2)} K)")
            appendLine("T₂ = ${formatFixed(t2Disp, 2)} ${tempUnit.label} (${formatFixed(t2K, 2)} K)")
            appendLine("ln(K₂ / K₁) = ${formatFixed(lnRatio, 4)}")
            appendLine("ln(K₂) = ln(${formatScientificCompact(k1)}) + (${formatFixed(lnRatio, 4)}) = ${formatFixed(lnK2, 4)}")
            appendLine("K₂ = ${formatScientificCompact(k2)}  (×${formatScientificCompact(foldChange)} relative to K₁)")
        }.trimEnd()

        return VanTHoffPredictK2Result(
            deltaHKj = deltaHKj,
            t1K = t1K,
            k1 = k1,
            t2K = t2K,
            k2 = k2,
            lnRatio = lnRatio,
            foldChange = foldChange,
            stepByStepMath = stepMath
        )
    }

    fun solveTwoPointVanTHoff(
        t1K: Double,
        k1: Double,
        t2K: Double,
        k2: Double,
        energyUnit: ThermoEnergyUnit,
        tempUnit: ThermoTempUnit
    ): VanTHoffTwoPointSolveResult? {
        if (!t1K.isFinite() || !t2K.isFinite() || !k1.isFinite() || !k2.isFinite()) return null
        if (t1K <= 0.0 || t2K <= 0.0 || k1 <= 0.0 || k2 <= 0.0) return null
        val invDiff = (1.0 / t1K) - (1.0 / t2K)
        if (abs(invDiff) <= 1e-12) return null

        val lnK1 = ln(k1)
        val lnK2 = ln(k2)
        val lnRatio = lnK2 - lnK1
        val deltaHKj = (GAS_CONSTANT_J_PER_MOL_K * lnRatio) / (invDiff * 1000.0)
        val deltaG1Kj = -(GAS_CONSTANT_J_PER_MOL_K * t1K * lnK1) / 1000.0
        val deltaG2Kj = -(GAS_CONSTANT_J_PER_MOL_K * t2K * lnK2) / 1000.0
        val deltaSJ = ((deltaHKj - deltaG1Kj) * 1000.0) / t1K

        val dHDisp = energyUnit.fromKj(deltaHKj)
        val dSDisp = energyUnit.entropyFromJ(deltaSJ)
        val dG1Disp = energyUnit.fromKj(deltaG1Kj)
        val dG2Disp = energyUnit.fromKj(deltaG2Kj)
        val t1Disp = tempUnit.fromKelvin(t1K)
        val t2Disp = tempUnit.fromKelvin(t2K)

        val stepMath = buildString {
            appendLine("ΔH° = R · ln(K₂ / K₁) / (1/T₁ − 1/T₂)")
            appendLine("ln(K₂ / K₁) = ln(${formatScientificCompact(k2)} / ${formatScientificCompact(k1)}) = ${formatFixed(lnRatio, 4)}")
            appendLine("1/T₁ − 1/T₂ = 1/${formatFixed(t1K, 2)} − 1/${formatFixed(t2K, 2)} = ${String.format(Locale.US, "%.4e", invDiff)} K⁻¹")
            appendLine("ΔH° = ${formatFixed(dHDisp, 2)} ${energyUnit.enthalpyLabel}")
            appendLine("ΔG°(T₁ = ${formatFixed(t1Disp, 2)} ${tempUnit.label}) = −R·T₁·ln(K₁) = ${formatFixed(dG1Disp, 2)} ${energyUnit.enthalpyLabel}")
            appendLine("ΔG°(T₂ = ${formatFixed(t2Disp, 2)} ${tempUnit.label}) = −R·T₂·ln(K₂) = ${formatFixed(dG2Disp, 2)} ${energyUnit.enthalpyLabel}")
            appendLine("ΔS° = (ΔH° − ΔG°(T₁)) / T₁ = ${formatFixed(dSDisp, 2)} ${energyUnit.entropyLabel}")
        }.trimEnd()

        return VanTHoffTwoPointSolveResult(
            t1K = t1K,
            k1 = k1,
            t2K = t2K,
            k2 = k2,
            deltaHKj = deltaHKj,
            deltaSJ = deltaSJ,
            deltaG1Kj = deltaG1Kj,
            deltaG2Kj = deltaG2Kj,
            stepByStepMath = stepMath
        )
    }

    fun buildShareReport(state: ThermodynamicsUiState): Pair<String, String> {
        val eu = state.energyUnit
        val tu = state.tempUnit
        return when (state.selectedTab) {
            0 -> {
                val res = state.gibbsResult
                val body = buildString {
                    appendLine("Thermodynamics & Equilibrium — Gibbs Free Energy")
                    appendLine("==============================================")
                    if (res != null) {
                        appendLine("ΔH = ${formatFixed(eu.fromKj(res.deltaHKj), 2)} ${eu.enthalpyLabel}")
                        appendLine("ΔS = ${formatFixed(eu.entropyFromJ(res.deltaSJ), 2)} ${eu.entropyLabel}")
                        appendLine("T  = ${formatFixed(tu.fromKelvin(res.tempK), 2)} ${tu.label} (${formatFixed(res.tempK, 2)} K)")
                        appendLine("ΔG = ${formatFixed(eu.fromKj(res.deltaGKj), 2)} ${eu.enthalpyLabel}")
                        appendLine("Status: ${res.spontaneity.label}")
                        appendLine("Driving Force: ${res.drivingForceLabel}")
                        appendLine("Crossover Tₑq: ${res.crossoverSummary}")
                    } else {
                        appendLine("No valid Gibbs calculation available.")
                    }
                }.trimEnd()
                "Gibbs Free Energy Report" to body
            }
            1 -> {
                val res = state.keqResult
                val body = buildString {
                    appendLine("Thermodynamics & Equilibrium — Keq & Reaction Quotient")
                    appendLine("======================================================")
                    if (res != null) {
                        appendLine("T       = ${formatFixed(tu.fromKelvin(res.tempK), 2)} ${tu.label} (${formatFixed(res.tempK, 2)} K)")
                        appendLine("ΔG°     = ${formatFixed(eu.fromKj(res.deltaG0Kj), 2)} ${eu.enthalpyLabel}")
                        appendLine("Kₑq     = ${formatScientificCompact(res.keq)}")
                        appendLine("ln(Kₑq) = ${formatFixed(res.lnKeq, 4)}")
                        appendLine("pK      = ${formatFixed(res.pK, 3)}")
                        appendLine("Position: ${res.positionBadge}")
                        val q = res.qValue
                        val dg = res.actualDeltaGKj
                        val dir = res.direction
                        if (q != null && dg != null && dir != null) {
                            appendLine()
                            appendLine("Non-Standard Conditions:")
                            appendLine("Q        = ${formatScientificCompact(q)}")
                            appendLine("Actual ΔG = ${formatFixed(eu.fromKj(dg), 2)} ${eu.enthalpyLabel}")
                            appendLine("Direction: ${dir.label}")
                        }
                    } else {
                        appendLine("No valid equilibrium calculation available.")
                    }
                }.trimEnd()
                "Equilibrium Constant (Keq & Q) Report" to body
            }
            else -> {
                val body = buildString {
                    appendLine("Thermodynamics & Equilibrium — Van 't Hoff Analysis")
                    appendLine("===================================================")
                    when (state.vanTHoffMode) {
                        VanTHoffMode.MULTI_POINT -> {
                            val res = state.vanTHoffResult
                            if (res != null) {
                                appendLine("Mode: Multi-Point OLS Regression (N = ${res.n})")
                                val dHSe = res.deltaHKjSe?.let { " ± ${formatFixed(eu.fromKj(it), 2)}" } ?: ""
                                val dSSe = res.deltaSJSe?.let { " ± ${formatFixed(eu.entropyFromJ(it), 2)}" } ?: ""
                                appendLine("ΔH° = ${formatFixed(eu.fromKj(res.deltaHKj), 2)}$dHSe ${eu.enthalpyLabel}")
                                appendLine("ΔS° = ${formatFixed(eu.entropyFromJ(res.deltaSJ), 2)}$dSSe ${eu.entropyLabel}")
                                appendLine("ΔG°(${formatFixed(tu.fromKelvin(res.refTempK), 2)} ${tu.label}) = ${formatFixed(eu.fromKj(res.deltaGRefKj), 2)} ${eu.enthalpyLabel}")
                                appendLine("R²  = ${formatFixed(res.rSquared, 5)} (${res.qualityLabel})")
                                appendLine("Profile: ${res.thermicityLabel} · ${res.entropyLabel}")
                                appendLine()
                                appendLine("T_K, 1000/T, Keq, ln_Keq")
                                res.points.forEach { p ->
                                    appendLine("${formatFixed(p.tempK, 2)}, ${formatFixed(p.invT1000, 4)}, ${formatScientificCompact(p.keq)}, ${formatFixed(p.lnKeq, 4)}")
                                }
                            } else {
                                appendLine("No valid multi-point Van 't Hoff regression available.")
                            }
                        }
                        VanTHoffMode.TWO_POINT -> {
                            when (state.twoPointSubMode) {
                                VanTHoffTwoPointSubMode.PREDICT_K2 -> {
                                    val res = state.predictK2Result
                                    if (res != null) {
                                        appendLine("Mode: 2-Point Van 't Hoff — Predict K₂")
                                        appendLine("ΔH° = ${formatFixed(eu.fromKj(res.deltaHKj), 2)} ${eu.enthalpyLabel}")
                                        appendLine("T₁  = ${formatFixed(tu.fromKelvin(res.t1K), 2)} ${tu.label} (${formatFixed(res.t1K, 2)} K)")
                                        appendLine("K₁  = ${formatScientificCompact(res.k1)}")
                                        appendLine("T₂  = ${formatFixed(tu.fromKelvin(res.t2K), 2)} ${tu.label} (${formatFixed(res.t2K, 2)} K)")
                                        appendLine("K₂  = ${formatScientificCompact(res.k2)} (×${formatScientificCompact(res.foldChange)})")
                                        appendLine()
                                        appendLine("T_K, 1000/T, Keq, ln_Keq")
                                        listOf(res.t1K to res.k1, res.t2K to res.k2).forEach { (tk, kv) ->
                                            appendLine("${formatFixed(tk, 2)}, ${formatFixed(1000.0 / tk, 4)}, ${formatScientificCompact(kv)}, ${formatFixed(ln(kv), 4)}")
                                        }
                                    } else {
                                        appendLine("No valid 2-point K₂ prediction available.")
                                    }
                                }
                                VanTHoffTwoPointSubMode.SOLVE_DELTA_H -> {
                                    val res = state.twoPointSolveResult
                                    if (res != null) {
                                        appendLine("Mode: 2-Point Van 't Hoff — Solve ΔH° & ΔS°")
                                        appendLine("ΔH° = ${formatFixed(eu.fromKj(res.deltaHKj), 2)} ${eu.enthalpyLabel}")
                                        appendLine("ΔS° = ${formatFixed(eu.entropyFromJ(res.deltaSJ), 2)} ${eu.entropyLabel}")
                                        appendLine("ΔG°(T₁ = ${formatFixed(tu.fromKelvin(res.t1K), 2)} ${tu.label}) = ${formatFixed(eu.fromKj(res.deltaG1Kj), 2)} ${eu.enthalpyLabel}")
                                        appendLine("ΔG°(T₂ = ${formatFixed(tu.fromKelvin(res.t2K), 2)} ${tu.label}) = ${formatFixed(eu.fromKj(res.deltaG2Kj), 2)} ${eu.enthalpyLabel}")
                                        appendLine()
                                        appendLine("T_K, 1000/T, Keq, ln_Keq")
                                        listOf(res.t1K to res.k1, res.t2K to res.k2).forEach { (tk, kv) ->
                                            appendLine("${formatFixed(tk, 2)}, ${formatFixed(1000.0 / tk, 4)}, ${formatScientificCompact(kv)}, ${formatFixed(ln(kv), 4)}")
                                        }
                                    } else {
                                        appendLine("No valid 2-point Van 't Hoff solution available.")
                                    }
                                }
                            }
                        }
                    }
                }.trimEnd()
                "Van 't Hoff Analysis & CSV" to body
            }
        }
    }
}

enum class VanTHoffMode(val label: String) {
    MULTI_POINT("Multi-Point Plot"),
    TWO_POINT("2-Point Solver")
}

enum class VanTHoffTwoPointSubMode(val label: String) {
    PREDICT_K2("Predict K₂ at T₂"),
    SOLVE_DELTA_H("Solve ΔH° from 2 Pts")
}

data class VanTHoffRow(
    val id: Long,
    val tempText: String,
    val keqText: String
)

data class VanTHoffPointK(
    val tempK: Double,
    val keq: Double
)

data class VanTHoffFittedPoint(
    val tempK: Double,
    val invT1000: Double,
    val keq: Double,
    val lnKeq: Double,
    val fittedLnKeq: Double
)

data class VanTHoffRegressionResult(
    val n: Int,
    val slopePerK: Double,
    val slopePer1000: Double,
    val intercept: Double,
    val rSquared: Double,
    val deltaHKj: Double,
    val deltaHKjSe: Double?,
    val deltaSJ: Double,
    val deltaSJSe: Double?,
    val refTempK: Double,
    val deltaGRefKj: Double,
    val qualityLabel: String,
    val thermicityLabel: String,
    val entropyLabel: String,
    val points: List<VanTHoffFittedPoint>,
    val stepByStepMath: String
)

data class VanTHoffPredictK2Result(
    val deltaHKj: Double,
    val t1K: Double,
    val k1: Double,
    val t2K: Double,
    val k2: Double,
    val lnRatio: Double,
    val foldChange: Double,
    val stepByStepMath: String
)

data class VanTHoffTwoPointSolveResult(
    val t1K: Double,
    val k1: Double,
    val t2K: Double,
    val k2: Double,
    val deltaHKj: Double,
    val deltaSJ: Double,
    val deltaG1Kj: Double,
    val deltaG2Kj: Double,
    val stepByStepMath: String
)

data class VanTHoffSampleDataset(
    val id: String,
    val label: String,
    val pointsCelsius: List<Pair<String, String>>
)

object VanTHoffSamples {
    val adsorptionEndothermic = VanTHoffSampleDataset(
        id = "adsorption_endothermic",
        label = "Adsorption Equilibrium (5 pts, 25–65 °C, Endothermic)",
        pointsCelsius = listOf(
            "25" to "10.4",
            "35" to "14.8",
            "45" to "21.6",
            "55" to "29.1",
            "65" to "40.8"
        )
    )

    val bindingExothermic = VanTHoffSampleDataset(
        id = "binding_exothermic",
        label = "Binding / Exothermic Equilibrium (5 pts, 15–55 °C, Exothermic)",
        pointsCelsius = listOf(
            "15" to "1.02e4",
            "25" to "6.15e3",
            "35" to "4.12e3",
            "45" to "2.58e3",
            "55" to "1.81e3"
        )
    )

    val all: List<VanTHoffSampleDataset> = listOf(
        adsorptionEndothermic,
        bindingExothermic
    )
}

