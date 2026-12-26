package com.example.ui.calculators.physical.arrhenius

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

enum class ArrheniusInputMode(
    val label: String,
    val valueColumnLabel: String,
    val yAxisLabel: String,
    val isProxy: Boolean
) {
    RATE_CONSTANT(
        label = "Rate Constant (k)",
        valueColumnLabel = "k",
        yAxisLabel = "ln(k)",
        isProxy = false
    ),
    INVERSE_TIME(
        label = "Time / t½ (1/t)",
        valueColumnLabel = "t (time)",
        yAxisLabel = "ln(1/t)",
        isProxy = true
    ),
    INITIAL_RATE(
        label = "Initial Rate (r₀ / ΔA/Δt)",
        valueColumnLabel = "r₀",
        yAxisLabel = "ln(r₀)",
        isProxy = true
    )
}

enum class RateConstantUnit(val label: String) {
    PER_SECOND("s⁻¹"),
    PER_MINUTE("min⁻¹"),
    PER_HOUR("h⁻¹"),
    PER_MOLAR_SECOND("M⁻¹·s⁻¹"),
    PER_MOLAR2_SECOND("M⁻²·s⁻¹")
}

enum class ArrheniusTempUnit(val label: String) {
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

enum class ArrheniusTwoPointMode(val label: String) {
    CALCULATE_EA("Calculate Ea & A"),
    PREDICT_K2("Predict k₂ at T₂")
}

enum class ArrheniusFitQuality(val label: String) {
    EXCELLENT("Excellent"),
    GOOD("Good"),
    CHECK_OUTLIERS("Check Outliers");

    companion object {
        fun fromRSquared(rSquared: Double): ArrheniusFitQuality = when {
            rSquared >= 0.995 -> EXCELLENT
            rSquared >= 0.98 -> GOOD
            else -> CHECK_OUTLIERS
        }
    }
}

data class ArrheniusDataPoint(
    val id: String,
    val tempText: String,
    val valueText: String
)

data class ArrheniusPointEvaluated(
    val id: String,
    val tempK: Double,
    val invT1000: Double,
    val rawValue: Double,
    val effectiveRate: Double,
    val lnRate: Double,
    val fittedLnRate: Double
)

data class ArrheniusRegressionResult(
    val points: List<ArrheniusPointEvaluated>,
    val slopeK: Double,
    val slopePer1000: Double,
    val intercept: Double,
    val eaJPerMol: Double,
    val eaKjPerMol: Double,
    val eaKcalPerMol: Double,
    val eaEv: Double,
    val eaStandardErrorKj: Double?,
    val lnA: Double,
    val preExpFactorA: Double?,
    val rSquared: Double,
    val fitQuality: ArrheniusFitQuality,
    val q10At25C: Double
)

data class TwoPointEaResult(
    val t1K: Double,
    val t2K: Double,
    val eaKjPerMol: Double,
    val eaKcalPerMol: Double,
    val eaEv: Double,
    val lnA: Double,
    val preExpFactorA: Double?,
    val explanation: String
)

data class PredictK2Result(
    val t1K: Double,
    val t2K: Double,
    val eaKjPerMol: Double,
    val predictedK2: Double,
    val ratio: Double,
    val lnA: Double,
    val preExpFactorA: Double?,
    val explanation: String
)

object ArrheniusMathEngine {
    const val GAS_CONSTANT_R = 8.314462618 // J / (mol·K)
    const val KJ_TO_KCAL = 1.0 / 4.184
    const val KJ_TO_EV = 1.0 / 96.48533212

    fun parseDouble(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()

    fun computeMultiPointRegression(
        rows: List<ArrheniusDataPoint>,
        tempUnit: ArrheniusTempUnit,
        inputMode: ArrheniusInputMode
    ): Result<ArrheniusRegressionResult> {
        data class RawParsed(val id: String, val tempK: Double, val rawVal: Double, val rate: Double, val invT: Double, val lnRate: Double)

        val parsed = rows.mapNotNull { row ->
            val tVal = parseDouble(row.tempText) ?: return@mapNotNull null
            val raw = parseDouble(row.valueText) ?: return@mapNotNull null
            val tempK = tempUnit.toKelvin(tVal)
            if (!tempK.isFinite() || tempK <= 0.0) return@mapNotNull null
            if (!raw.isFinite() || raw <= 0.0) return@mapNotNull null
            val effectiveRate = if (inputMode == ArrheniusInputMode.INVERSE_TIME) 1.0 / raw else raw
            if (!effectiveRate.isFinite() || effectiveRate <= 0.0) return@mapNotNull null
            RawParsed(
                id = row.id,
                tempK = tempK,
                rawVal = raw,
                rate = effectiveRate,
                invT = 1.0 / tempK,
                lnRate = ln(effectiveRate)
            )
        }

        if (parsed.size < 2) {
            return Result.failure(IllegalArgumentException("Enter at least 2 valid points (T > 0 K, positive value)."))
        }

        val n = parsed.size
        val meanX = parsed.sumOf { it.invT } / n
        val meanY = parsed.sumOf { it.lnRate } / n

        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (p in parsed) {
            val dx = p.invT - meanX
            val dy = p.lnRate - meanY
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }

        if (sxx <= 1e-18) {
            return Result.failure(IllegalArgumentException("At least two distinct temperatures are required."))
        }

        val slopeK = sxy / sxx
        val intercept = meanY - slopeK * meanX
        val eaJPerMol = -GAS_CONSTANT_R * slopeK
        val eaKjPerMol = eaJPerMol / 1000.0
        val eaKcalPerMol = eaKjPerMol * KJ_TO_KCAL
        val eaEv = eaKjPerMol * KJ_TO_EV

        var sse = 0.0
        val evaluated = parsed.sortedBy { it.invT }.map { p ->
            val fittedY = slopeK * p.invT + intercept
            val err = p.lnRate - fittedY
            sse += err * err
            ArrheniusPointEvaluated(
                id = p.id,
                tempK = p.tempK,
                invT1000 = p.invT * 1000.0,
                rawValue = p.rawVal,
                effectiveRate = p.rate,
                lnRate = p.lnRate,
                fittedLnRate = fittedY
            )
        }

        val rSquared = if (syy <= 1e-18) {
            1.0
        } else {
            (1.0 - sse / syy).coerceIn(0.0, 1.0)
        }

        val eaStandardErrorKj = if (n >= 3) {
            val residualVariance = (sse / (n - 2)).coerceAtLeast(0.0)
            val seSlope = sqrt(residualVariance / sxx)
            (GAS_CONSTANT_R * seSlope) / 1000.0
        } else {
            null
        }

        val preExpA = if (!inputMode.isProxy && intercept < 709.0 && intercept > -709.0) {
            exp(intercept)
        } else {
            null
        }

        val q10Exponent = (eaJPerMol / GAS_CONSTANT_R) * ((1.0 / 298.15) - (1.0 / 308.15))
        val q10At25C = if (q10Exponent in -700.0..700.0) exp(q10Exponent) else Double.NaN

        return Result.success(
            ArrheniusRegressionResult(
                points = evaluated,
                slopeK = slopeK,
                slopePer1000 = slopeK / 1000.0,
                intercept = intercept,
                eaJPerMol = eaJPerMol,
                eaKjPerMol = eaKjPerMol,
                eaKcalPerMol = eaKcalPerMol,
                eaEv = eaEv,
                eaStandardErrorKj = eaStandardErrorKj,
                lnA = intercept,
                preExpFactorA = preExpA,
                rSquared = rSquared,
                fitQuality = ArrheniusFitQuality.fromRSquared(rSquared),
                q10At25C = q10At25C
            )
        )
    }

    fun computeTwoPointEa(
        t1Raw: String,
        k1Raw: String,
        t2Raw: String,
        k2Raw: String,
        tempUnit: ArrheniusTempUnit,
        rateUnit: RateConstantUnit
    ): Result<TwoPointEaResult> {
        val t1 = parseDouble(t1Raw)
        val t2 = parseDouble(t2Raw)
        val k1 = parseDouble(k1Raw)
        val k2 = parseDouble(k2Raw)

        if (t1 == null || t2 == null || k1 == null || k2 == null || k1 <= 0.0 || k2 <= 0.0) {
            return Result.failure(IllegalArgumentException("Enter valid temperatures and positive rate constants k₁, k₂."))
        }
        val t1K = tempUnit.toKelvin(t1)
        val t2K = tempUnit.toKelvin(t2)
        if (t1K <= 0.0 || t2K <= 0.0) {
            return Result.failure(IllegalArgumentException("Temperatures must be above absolute zero (0 K)."))
        }
        if (abs(t1K - t2K) < 1e-6) {
            return Result.failure(IllegalArgumentException("Temperatures T₁ and T₂ must be distinct."))
        }

        val deltaInvT = (1.0 / t2K) - (1.0 / t1K)
        val lnRatio = ln(k2 / k1)
        val eaJ = -GAS_CONSTANT_R * (lnRatio / deltaInvT)
        val eaKj = eaJ / 1000.0
        val lnA = ln(k1) + (eaJ / (GAS_CONSTANT_R * t1K))
        val preExpA = if (lnA in -709.0..709.0) exp(lnA) else null

        val explanation = buildString {
            append(String.format(Locale.US, "T₁ = %.2f K, T₂ = %.2f K\n", t1K, t2K))
            append(String.format(Locale.US, "ln(k₂/k₁) = %.4f\n", lnRatio))
            append(String.format(Locale.US, "1/T₂ − 1/T₁ = %.6e K⁻¹\n", deltaInvT))
            append("Ea = −R · ln(k₂/k₁) / (1/T₂ − 1/T₁)\n")
            append(String.format(Locale.US, "Ea = %.2f kJ/mol (%.2f kcal/mol)\n", eaKj, eaKj * KJ_TO_KCAL))
            if (preExpA != null) {
                append(String.format(Locale.US, "A = %.3e %s (ln A = %.3f)", preExpA, rateUnit.label, lnA))
            } else {
                append(String.format(Locale.US, "ln A = %.3f", lnA))
            }
        }

        return Result.success(
            TwoPointEaResult(
                t1K = t1K,
                t2K = t2K,
                eaKjPerMol = eaKj,
                eaKcalPerMol = eaKj * KJ_TO_KCAL,
                eaEv = eaKj * KJ_TO_EV,
                lnA = lnA,
                preExpFactorA = preExpA,
                explanation = explanation
            )
        )
    }

    fun predictK2(
        t1Raw: String,
        k1Raw: String,
        t2Raw: String,
        eaKjRaw: String,
        tempUnit: ArrheniusTempUnit,
        rateUnit: RateConstantUnit
    ): Result<PredictK2Result> {
        val t1 = parseDouble(t1Raw)
        val t2 = parseDouble(t2Raw)
        val k1 = parseDouble(k1Raw)
        val eaKj = parseDouble(eaKjRaw)

        if (t1 == null || t2 == null || k1 == null || k1 <= 0.0 || eaKj == null) {
            return Result.failure(IllegalArgumentException("Enter valid T₁, T₂, positive k₁, and Ea (kJ/mol)."))
        }
        val t1K = tempUnit.toKelvin(t1)
        val t2K = tempUnit.toKelvin(t2)
        if (t1K <= 0.0 || t2K <= 0.0) {
            return Result.failure(IllegalArgumentException("Temperatures must be above absolute zero (0 K)."))
        }

        val eaJ = eaKj * 1000.0
        val deltaInvT = (1.0 / t2K) - (1.0 / t1K)
        val exponent = -(eaJ / GAS_CONSTANT_R) * deltaInvT
        if (exponent !in -700.0..700.0) {
            return Result.failure(IllegalArgumentException("Predicted k₂ exceeds numerical range."))
        }
        val ratio = exp(exponent)
        val k2 = k1 * ratio
        val lnA = ln(k1) + (eaJ / (GAS_CONSTANT_R * t1K))
        val preExpA = if (lnA in -709.0..709.0) exp(lnA) else null

        val explanation = buildString {
            append(String.format(Locale.US, "T₁ = %.2f K, T₂ = %.2f K, Ea = %.2f kJ/mol\n", t1K, t2K, eaKj))
            append("k₂ = k₁ · exp[−(Ea/R) · (1/T₂ − 1/T₁)]\n")
            append(String.format(Locale.US, "k₂ = %.4e %s\n", k2, rateUnit.label))
            if (ratio >= 1.0) {
                append(String.format(Locale.US, "Rate increases by %.2f× relative to T₁.", ratio))
            } else {
                append(String.format(Locale.US, "Rate decreases to %.3f× relative to T₁.", ratio))
            }
        }

        return Result.success(
            PredictK2Result(
                t1K = t1K,
                t2K = t2K,
                eaKjPerMol = eaKj,
                predictedK2 = k2,
                ratio = ratio,
                lnA = lnA,
                preExpFactorA = preExpA,
                explanation = explanation
            )
        )
    }

    fun formatScientific(value: Double): String {
        if (!value.isFinite()) return "--"
        val a = abs(value)
        return if (a in 0.001..9999.9) {
            String.format(Locale.US, "%.4f", value)
        } else {
            String.format(Locale.US, "%.3e", value)
        }
    }

    fun buildShareSummary(
        state: ArrheniusUiState
    ): String = buildString {
        appendLine("Arrhenius & Activation Energy Summary")
        appendLine("=====================================")
        if (state.selectedTab == 0 && state.regressionResult != null) {
            val res = state.regressionResult
            appendLine("Mode: Multi-Point Plot (${state.inputMode.label})")
            appendLine(
                String.format(
                    Locale.US,
                    "Ea = %.2f kJ/mol%s (%.2f kcal/mol, %.3f eV)",
                    res.eaKjPerMol,
                    res.eaStandardErrorKj?.let { String.format(Locale.US, " ± %.2f", it) } ?: "",
                    res.eaKcalPerMol,
                    res.eaEv
                )
            )
            if (!state.inputMode.isProxy && res.preExpFactorA != null) {
                appendLine(
                    String.format(
                        Locale.US,
                        "A = %.3e %s (ln A = %.3f)",
                        res.preExpFactorA,
                        state.rateUnit.label,
                        res.lnA
                    )
                )
            } else {
                appendLine(String.format(Locale.US, "Intercept (ln A′ proxy) = %.3f", res.lnA))
            }
            appendLine(String.format(Locale.US, "R² = %.4f (%s)", res.rSquared, res.fitQuality.label))
            appendLine(String.format(Locale.US, "Slope (-Ea/R) = %.2f K", res.slopeK))
            if (res.q10At25C.isFinite()) {
                appendLine(String.format(Locale.US, "Q10 (25→35 °C) = %.2f", res.q10At25C))
            }
            appendLine()
            appendLine("CSV Data:")
            appendLine("T_${state.tempUnit.label},T_K,1000_over_T_Kinv,${state.inputMode.valueColumnLabel},${state.inputMode.yAxisLabel},Fitted_y")
            res.points.forEach { p ->
                val displayT = state.tempUnit.fromKelvin(p.tempK)
                appendLine(
                    String.format(
                        Locale.US,
                        "%.2f,%.2f,%.4f,%.6g,%.4f,%.4f",
                        displayT, p.tempK, p.invT1000, p.rawValue, p.lnRate, p.fittedLnRate
                    )
                )
            }
        } else if (state.selectedTab == 1) {
            appendLine("Mode: 2-Point & Predict (${state.twoPointMode.label})")
            if (state.twoPointMode == ArrheniusTwoPointMode.CALCULATE_EA && state.twoPointEaResult != null) {
                appendLine(state.twoPointEaResult.explanation)
            } else if (state.twoPointMode == ArrheniusTwoPointMode.PREDICT_K2 && state.predictK2Result != null) {
                appendLine(state.predictK2Result.explanation)
            } else {
                appendLine("No valid 2-point calculation available.")
            }
        } else {
            appendLine("Multi-point Arrhenius analysis tool (LabRAC).")
        }
    }

    fun defaultSampleDataset(): List<ArrheniusDataPoint> = listOf(
        // Realistic first-order hydrolysis / decomposition (Ea ≈ 58.6 kJ/mol, 25–65 °C)
        ArrheniusDataPoint("p1", "25", "1.20e-4"),
        ArrheniusDataPoint("p2", "35", "2.52e-4"),
        ArrheniusDataPoint("p3", "45", "5.30e-4"),
        ArrheniusDataPoint("p4", "55", "1.02e-3"),
        ArrheniusDataPoint("p5", "65", "1.95e-3")
    )

    fun formatPowerOfTen(x: Double, exponent: Int): Double = x * 10.0.pow(exponent)
}
