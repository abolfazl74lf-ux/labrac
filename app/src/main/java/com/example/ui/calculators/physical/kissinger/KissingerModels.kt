package com.example.ui.calculators.physical.kissinger

import com.example.ui.calculators.physical.arrhenius.ArrheniusFitQuality
import com.example.ui.calculators.physical.arrhenius.ArrheniusTempUnit
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

enum class HeatingRateUnit(val label: String) {
    C_PER_MIN("°C/min"),
    K_PER_S("K/s");

    fun toKelvinPerSecond(value: Double): Double = when (this) {
        C_PER_MIN -> value / 60.0
        K_PER_S -> value
    }

    fun fromKelvinPerSecond(valueKPerS: Double): Double = when (this) {
        C_PER_MIN -> valueKPerS * 60.0
        K_PER_S -> valueKPerS
    }
}

data class KissingerRunRow(
    val id: String,
    val betaText: String,
    val peakTempText: String
)

data class KissingerEvaluatedPoint(
    val id: String,
    val betaInput: Double,
    val betaKPerS: Double,
    val peakTempK: Double,
    val invTp1000: Double,
    val yValue: Double, // ln(beta / Tp^2) with beta in K/s
    val fittedY: Double
)

data class KissingerRegressionResult(
    val points: List<KissingerEvaluatedPoint>,
    val slopeK: Double,
    val slopePer1000: Double,
    val intercept: Double,
    val eaKjPerMol: Double,
    val eaKcalPerMol: Double,
    val eaStdErrKj: Double?,
    val preExpFactorAPerSec: Double?,
    val preExpFactorAPerMin: Double?,
    val lnASec: Double,
    val meanPeakTempK: Double,
    val rSquared: Double,
    val fitQuality: ArrheniusFitQuality
)

object KissingerMathEngine {
    const val GAS_CONSTANT_R = 8.314462618 // J / (mol·K)
    const val KJ_TO_KCAL = 1.0 / 4.184

    fun parseDouble(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()

    fun computeKissingerRegression(
        runs: List<KissingerRunRow>,
        betaUnit: HeatingRateUnit,
        tempUnit: ArrheniusTempUnit
    ): Result<KissingerRegressionResult> {
        data class Parsed(val id: String, val betaInput: Double, val betaKS: Double, val tpK: Double, val invTp: Double, val y: Double)

        val parsed = runs.mapNotNull { row ->
            val betaVal = parseDouble(row.betaText) ?: return@mapNotNull null
            val tpVal = parseDouble(row.peakTempText) ?: return@mapNotNull null
            val betaKS = betaUnit.toKelvinPerSecond(betaVal)
            val tpK = tempUnit.toKelvin(tpVal)
            if (!betaKS.isFinite() || betaKS <= 0.0 || !tpK.isFinite() || tpK <= 0.0) return@mapNotNull null
            Parsed(
                id = row.id,
                betaInput = betaVal,
                betaKS = betaKS,
                tpK = tpK,
                invTp = 1.0 / tpK,
                y = ln(betaKS / (tpK * tpK))
            )
        }

        if (parsed.size < 2) {
            return Result.failure(IllegalArgumentException("Enter at least 2 valid runs (β > 0, Tp > 0 K)."))
        }

        val n = parsed.size
        val meanX = parsed.sumOf { it.invTp } / n
        val meanY = parsed.sumOf { it.y } / n
        val meanTpK = parsed.sumOf { it.tpK } / n

        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (p in parsed) {
            val dx = p.invTp - meanX
            val dy = p.y - meanY
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }

        if (sxx <= 1e-18) {
            return Result.failure(IllegalArgumentException("Peak temperatures Tp must differ across heating rates."))
        }

        val slopeK = sxy / sxx
        val intercept = meanY - slopeK * meanX
        val eaJ = -GAS_CONSTANT_R * slopeK
        val eaKj = eaJ / 1000.0
        val eaKcal = eaKj * KJ_TO_KCAL

        // From ln(beta/Tp^2) = -Ea/(R*Tp) + ln(A*R/Ea) => A = (Ea/R) * exp(intercept)
        val lnASec = if (eaJ > 0.0) ln(eaJ / GAS_CONSTANT_R) + intercept else Double.NaN
        val aPerSec = if (lnASec.isFinite() && lnASec in -709.0..709.0) exp(lnASec) else null
        val aPerMin = aPerSec?.let { val m = it * 60.0; if (m.isFinite()) m else null }

        var sse = 0.0
        val evaluated = parsed.sortedBy { it.invTp }.map { p ->
            val fittedY = slopeK * p.invTp + intercept
            val err = p.y - fittedY
            sse += err * err
            KissingerEvaluatedPoint(
                id = p.id,
                betaInput = p.betaInput,
                betaKPerS = p.betaKS,
                peakTempK = p.tpK,
                invTp1000 = p.invTp * 1000.0,
                yValue = p.y,
                fittedY = fittedY
            )
        }

        val rSquared = if (syy <= 1e-18) 1.0 else (1.0 - sse / syy).coerceIn(0.0, 1.0)
        val eaStdErrKj = if (n >= 3) {
            val residualVar = (sse / (n - 2)).coerceAtLeast(0.0)
            val seSlope = sqrt(residualVar / sxx)
            (GAS_CONSTANT_R * seSlope) / 1000.0
        } else {
            null
        }

        return Result.success(
            KissingerRegressionResult(
                points = evaluated,
                slopeK = slopeK,
                slopePer1000 = slopeK / 1000.0,
                intercept = intercept,
                eaKjPerMol = eaKj,
                eaKcalPerMol = eaKcal,
                eaStdErrKj = eaStdErrKj,
                preExpFactorAPerSec = aPerSec,
                preExpFactorAPerMin = aPerMin,
                lnASec = lnASec,
                meanPeakTempK = meanTpK,
                rSquared = rSquared,
                fitQuality = ArrheniusFitQuality.fromRSquared(rSquared)
            )
        )
    }

    /** Realistic 4-rate DSC/TGA decomposition peak shift (Ea ≈ 140 kJ/mol). */
    fun defaultSampleRuns(): List<KissingerRunRow> = listOf(
        KissingerRunRow("k1", "2", "218.5"),
        KissingerRunRow("k2", "5", "233.2"),
        KissingerRunRow("k3", "10", "245.1"),
        KissingerRunRow("k4", "20", "257.8")
    )

    fun buildShareSummary(
        result: KissingerRegressionResult?,
        betaUnit: HeatingRateUnit,
        tempUnit: ArrheniusTempUnit
    ): String = buildString {
        appendLine("Kissinger Thermal Kinetics Analysis")
        appendLine("===================================")
        if (result == null) {
            appendLine("No valid regression results available.")
            return@buildString
        }
        appendLine(
            String.format(
                Locale.US,
                "Ea = %.2f kJ/mol%s (%.2f kcal/mol)",
                result.eaKjPerMol,
                result.eaStdErrKj?.let { String.format(Locale.US, " ± %.2f", it) } ?: "",
                result.eaKcalPerMol
            )
        )
        if (result.preExpFactorAPerSec != null && result.preExpFactorAPerMin != null) {
            appendLine(String.format(Locale.US, "A = %.3e s⁻¹ (%.3e min⁻¹)", result.preExpFactorAPerSec, result.preExpFactorAPerMin))
        }
        appendLine(String.format(Locale.US, "R² = %.4f (%s)", result.rSquared, result.fitQuality.label))
        appendLine(String.format(Locale.US, "Mean Tp = %.2f K (%.2f °C)", result.meanPeakTempK, result.meanPeakTempK - 273.15))
        appendLine()
        appendLine("CSV Data:")
        appendLine("beta_${betaUnit.label},beta_K_s,Tp_${tempUnit.label},Tp_K,1000_over_Tp_Kinv,ln_beta_over_Tp2,Fitted_y")
        result.points.forEach { p ->
            appendLine(
                String.format(
                    Locale.US,
                    "%.4f,%.6f,%.2f,%.2f,%.4f,%.4f,%.4f",
                    p.betaInput, p.betaKPerS, tempUnit.fromKelvin(p.peakTempK), p.peakTempK, p.invTp1000, p.yValue, p.fittedY
                )
            )
        }
    }
}
