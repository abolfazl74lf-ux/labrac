package com.example.ui.calculators.physical.eyring

import com.example.ui.calculators.physical.arrhenius.ArrheniusFitQuality
import com.example.ui.calculators.physical.arrhenius.ArrheniusInputMode
import com.example.ui.calculators.physical.arrhenius.ArrheniusTempUnit
import com.example.ui.calculators.physical.arrhenius.RateConstantUnit
import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt

data class EyringDataRow(
    val id: String,
    val tempText: String,
    val valueText: String
)

data class EyringEvaluatedPoint(
    val id: String,
    val tempK: Double,
    val invT1000: Double,
    val rawValue: Double,
    val kPerSecond: Double,
    val lnKOverT: Double,
    val fittedLnKOverT: Double
)

enum class EyringMechanismInsight(val badge: String, val description: String) {
    ASSOCIATIVE(
        badge = "Associative / Ordered TS",
        description = "Strongly negative ΔS‡ indicates significant ordering or bond formation in the transition state."
    ),
    CONCERTED(
        badge = "Moderate / Concerted TS",
        description = "Small |ΔS‡| suggests a unimolecular rearrangement or concerted transition state with minor solvent/order change."
    ),
    DISSOCIATIVE(
        badge = "Dissociative / Fragmentation TS",
        description = "Positive ΔS‡ indicates bond cleavage, ligand loss, or solvent release increasing disorder at the transition state."
    );

    companion object {
        fun fromDeltaS(deltaSJPerMolK: Double): EyringMechanismInsight = when {
            deltaSJPerMolK < -20.0 -> ASSOCIATIVE
            deltaSJPerMolK > 20.0 -> DISSOCIATIVE
            else -> CONCERTED
        }
    }
}

data class EyringRegressionResult(
    val points: List<EyringEvaluatedPoint>,
    val slopeK: Double,
    val slopePer1000: Double,
    val intercept: Double,
    val deltaHKjPerMol: Double,
    val deltaHStdErrKj: Double?,
    val deltaSJPerMolK: Double,
    val deltaSStdErrJ: Double?,
    val deltaGKjPerMol: Double,
    val tRefKelvin: Double,
    val rSquared: Double,
    val fitQuality: ArrheniusFitQuality,
    val mechanismInsight: EyringMechanismInsight,
    val isProxy: Boolean
)

object EyringMathEngine {
    const val BOLTZMANN_KB = 1.380649e-23 // J/K
    const val PLANCK_H = 6.62607015e-34 // J·s
    const val GAS_CONSTANT_R = 8.314462618 // J/(mol·K)

    fun normalizeToPerSecond(value: Double, rateUnit: RateConstantUnit): Double = when (rateUnit) {
        RateConstantUnit.PER_SECOND -> value
        RateConstantUnit.PER_MINUTE -> value / 60.0
        RateConstantUnit.PER_HOUR -> value / 3600.0
        RateConstantUnit.PER_MOLAR_SECOND -> value
        RateConstantUnit.PER_MOLAR2_SECOND -> value
    }

    fun parseDouble(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()

    fun computeEyringRegression(
        rows: List<EyringDataRow>,
        tempUnit: ArrheniusTempUnit,
        inputMode: ArrheniusInputMode,
        rateUnit: RateConstantUnit,
        kappa: Double,
        tRefKelvin: Double
    ): Result<EyringRegressionResult> {
        if (!kappa.isFinite() || kappa <= 0.0) {
            return Result.failure(IllegalArgumentException("Transmission coefficient κ must be positive."))
        }
        if (!tRefKelvin.isFinite() || tRefKelvin <= 0.0) {
            return Result.failure(IllegalArgumentException("Reference temperature T_ref must be > 0 K."))
        }

        data class Parsed(val id: String, val tempK: Double, val rawVal: Double, val kSec: Double, val invT: Double, val y: Double)

        val parsed = rows.mapNotNull { row ->
            val tVal = parseDouble(row.tempText) ?: return@mapNotNull null
            val raw = parseDouble(row.valueText) ?: return@mapNotNull null
            val tK = tempUnit.toKelvin(tVal)
            if (!tK.isFinite() || tK <= 0.0 || !raw.isFinite() || raw <= 0.0) return@mapNotNull null
            val effectiveRate = if (inputMode == ArrheniusInputMode.INVERSE_TIME) 1.0 / raw else raw
            val kSec = if (inputMode.isProxy) effectiveRate else normalizeToPerSecond(effectiveRate, rateUnit)
            if (!kSec.isFinite() || kSec <= 0.0) return@mapNotNull null
            Parsed(
                id = row.id,
                tempK = tK,
                rawVal = raw,
                kSec = kSec,
                invT = 1.0 / tK,
                y = ln(kSec / tK)
            )
        }

        if (parsed.size < 2) {
            return Result.failure(IllegalArgumentException("Enter at least 2 valid points (T > 0 K, positive rate)."))
        }

        val n = parsed.size
        val meanX = parsed.sumOf { it.invT } / n
        val meanY = parsed.sumOf { it.y } / n

        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (p in parsed) {
            val dx = p.invT - meanX
            val dy = p.y - meanY
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }

        if (sxx <= 1e-18) {
            return Result.failure(IllegalArgumentException("At least two distinct temperatures are required."))
        }

        val slopeK = sxy / sxx
        val intercept = meanY - slopeK * meanX

        val deltaHJ = -GAS_CONSTANT_R * slopeK
        val deltaHKj = deltaHJ / 1000.0

        val eyringConst = ln((kappa * BOLTZMANN_KB) / PLANCK_H)
        val deltaSJ = GAS_CONSTANT_R * (intercept - eyringConst)
        val deltaGKj = deltaHKj - (tRefKelvin * deltaSJ) / 1000.0

        var sse = 0.0
        val evaluated = parsed.sortedBy { it.invT }.map { p ->
            val fittedY = slopeK * p.invT + intercept
            val err = p.y - fittedY
            sse += err * err
            EyringEvaluatedPoint(
                id = p.id,
                tempK = p.tempK,
                invT1000 = p.invT * 1000.0,
                rawValue = p.rawVal,
                kPerSecond = p.kSec,
                lnKOverT = p.y,
                fittedLnKOverT = fittedY
            )
        }

        val rSquared = if (syy <= 1e-18) 1.0 else (1.0 - sse / syy).coerceIn(0.0, 1.0)

        val (seH, seS) = if (n >= 3) {
            val residualVar = (sse / (n - 2)).coerceAtLeast(0.0)
            val seSlope = sqrt(residualVar / sxx)
            val seIntercept = sqrt(residualVar * ((1.0 / n) + (meanX * meanX) / sxx))
            ((GAS_CONSTANT_R * seSlope) / 1000.0) to (GAS_CONSTANT_R * seIntercept)
        } else {
            null to null
        }

        return Result.success(
            EyringRegressionResult(
                points = evaluated,
                slopeK = slopeK,
                slopePer1000 = slopeK / 1000.0,
                intercept = intercept,
                deltaHKjPerMol = deltaHKj,
                deltaHStdErrKj = seH,
                deltaSJPerMolK = deltaSJ,
                deltaSStdErrJ = seS,
                deltaGKjPerMol = deltaGKj,
                tRefKelvin = tRefKelvin,
                rSquared = rSquared,
                fitQuality = ArrheniusFitQuality.fromRSquared(rSquared),
                mechanismInsight = EyringMechanismInsight.fromDeltaS(deltaSJ),
                isProxy = inputMode.isProxy
            )
        )
    }

    fun defaultSampleRows(): List<EyringDataRow> = listOf(
        EyringDataRow("e1", "25", "1.20e-4"),
        EyringDataRow("e2", "35", "2.52e-4"),
        EyringDataRow("e3", "45", "5.30e-4"),
        EyringDataRow("e4", "55", "1.02e-3"),
        EyringDataRow("e5", "65", "1.95e-3")
    )

    fun buildShareSummary(
        result: EyringRegressionResult?,
        tempUnit: ArrheniusTempUnit,
        inputMode: ArrheniusInputMode,
        rateUnit: RateConstantUnit,
        kappa: Double
    ): String = buildString {
        appendLine("Eyring-Polanyi Transition State Analysis")
        appendLine("========================================")
        if (result == null) {
            appendLine("No valid regression results available.")
            return@buildString
        }
        appendLine("Input Mode: ${inputMode.label} (rate unit: ${rateUnit.label}, κ = $kappa)")
        appendLine(
            String.format(
                Locale.US,
                "ΔH‡ = %.2f kJ/mol%s",
                result.deltaHKjPerMol,
                result.deltaHStdErrKj?.let { String.format(Locale.US, " ± %.2f", it) } ?: ""
            )
        )
        if (!result.isProxy) {
            appendLine(
                String.format(
                    Locale.US,
                    "ΔS‡ = %.2f J/(mol·K)%s",
                    result.deltaSJPerMolK,
                    result.deltaSStdErrJ?.let { String.format(Locale.US, " ± %.2f", it) } ?: ""
                )
            )
            appendLine(
                String.format(
                    Locale.US,
                    "ΔG‡ (%.2f K) = %.2f kJ/mol",
                    result.tRefKelvin,
                    result.deltaGKjPerMol
                )
            )
            appendLine("Insight: ${result.mechanismInsight.badge}")
        } else {
            appendLine("Note: Proxy mode — ΔH‡ is exact; absolute ΔS‡ and ΔG‡ require true k in s⁻¹.")
        }
        appendLine(String.format(Locale.US, "R² = %.4f (%s)", result.rSquared, result.fitQuality.label))
        appendLine()
        appendLine("CSV Data:")
        appendLine("T_${tempUnit.label},T_K,1000_over_T_Kinv,k_or_proxy,k_norm_s_inv,ln_k_over_T,Fitted_y")
        result.points.forEach { p ->
            appendLine(
                String.format(
                    Locale.US,
                    "%.2f,%.2f,%.4f,%.6g,%.6g,%.4f,%.4f",
                    tempUnit.fromKelvin(p.tempK), p.tempK, p.invT1000, p.rawValue, p.kPerSecond, p.lnKOverT, p.fittedLnKOverT
                )
            )
        }
    }
}
