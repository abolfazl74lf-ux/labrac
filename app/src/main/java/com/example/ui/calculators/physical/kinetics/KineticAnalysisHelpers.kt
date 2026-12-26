package com.example.ui.calculators.physical.kinetics

import com.example.ui.calculators.physical.arrhenius.RateConstantUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * Generates a concise, chemistry-accurate mechanistic interpretation tailored to the
 * fitted parameters of [fit].
 */
fun buildMechanisticInterpretation(
    fit: KineticModelFitResult,
    mode: KineticDataMode
): String {
    val p = fit.parameterValues
    return when (fit.modelType) {
        KineticModelType.ZERO_ORDER ->
            "Constant reaction rate independent of remaining concentration or uptake (slope k₀ = ${formatKineticValue(p[1])}), typical of surface-saturated catalysis or controlled constant-flux release."

        KineticModelType.FIRST_ORDER -> if (mode == KineticDataMode.DECAY) {
            "Rate scales linearly with remaining species concentration (constant half-life t½ independent of y₀), consistent with unimolecular decay or pseudo-first-order excess-reagent kinetics."
        } else {
            "Lagergren pseudo-first-order behavior implies uptake rate is proportional to the remaining unfilled equilibrium capacity (qₑ − q(t)), characteristic of rapid initial physisorption."
        }

        KineticModelType.SECOND_ORDER -> if (mode == KineticDataMode.DECAY) {
            "Rate scales with concentration squared (t½ grows longer as species depletes), characteristic of bimolecular collisions or homodimerization."
        } else {
            "Ho–McKay pseudo-second-order kinetics often indicates chemisorption or valence-force sharing/exchange between adsorbate and surface active sites."
        }

        KineticModelType.NTH_ORDER -> {
            val n = p[2]
            val regime = when {
                n < 0.65 -> "near zero-order (surface/supply limited)"
                n < 1.35 -> "near first-order exponential decay/growth"
                n < 2.35 -> "near second-order bimolecular/chemisorption"
                else -> "high-order multi-species or complex coupled"
            }
            "Fitted apparent reaction order n = ${String.format(Locale.US, "%.2f", n)} suggests $regime behavior."
        }

        KineticModelType.REVERSIBLE_FIRST_ORDER ->
            "Approach to a nonzero equilibrium state (${formatKineticValue(p[1])}) reflects opposing forward and reverse first-order steps (kₒᵦₛ = k_f + k_r)."

        KineticModelType.AVRAMI -> {
            val nAv = p[2]
            val dim = when {
                nAv < 0.85 -> "diffusion-controlled, retarded, or heterogeneous nucleation (n < 1)"
                nAv < 1.35 -> "1D needle/rod growth or simple first-order exponential relaxation (n ≈ 1)"
                nAv < 2.35 -> "2D plate/disk nucleation & growth (n ≈ 2)"
                nAv < 3.45 -> "3D spherical/isotropic nucleation & growth (n ≈ 3)"
                else -> "rapidly accelerating autocatalytic or multi-stage 3D growth (n > 3.5)"
            }
            "Avrami exponent nₐᵥ = ${String.format(Locale.US, "%.2f", nAv)} indicates $dim."
        }

        KineticModelType.ELOVICH ->
            "Strong logarithmic tailing (αₑ = ${formatKineticValue(p[0])}, βₑ = ${formatKineticValue(p[1])}) reflects heterogeneous chemisorption where activation energy rises linearly with surface coverage."

        KineticModelType.WEBER_MORRIS -> {
            val intercept = p[0]
            val hasFilmLayer = abs(intercept) > 1e-3
            if (mode == KineticDataMode.DECAY) {
                "√t dependence reflects intraparticle or Fickian diffusion control governing depletion."
            } else if (hasFilmLayer) {
                "Nonzero intercept I = ${formatKineticValue(intercept)} indicates boundary-layer / film-diffusion resistance contributes alongside intraparticle diffusion (not sole rate-limiting step)."
            } else {
                "Intercept I ≈ 0 indicates intraparticle diffusion passes near the origin and dominates the sorption rate."
            }
        }

        KineticModelType.KORSMEYER_PEPPAS -> {
            val nKp = p[1]
            when {
                nKp <= 0.45 ->
                    "Release exponent nₖₚ = ${String.format(Locale.US, "%.2f", nKp)} (≤ 0.45) indicates Fickian diffusion (Case I) controlled transport through the matrix."
                nKp < 0.89 ->
                    "Release exponent nₖₚ = ${String.format(Locale.US, "%.2f", nKp)} (0.45–0.89) indicates Anomalous (non-Fickian) transport coupling diffusion and polymer relaxation."
                nKp <= 1.05 ->
                    "Release exponent nₖₚ = ${String.format(Locale.US, "%.2f", nKp)} (≈ 0.89–1.0) indicates Case-II zero-order swelling/relaxation-controlled release."
                else ->
                    "Release exponent nₖₚ = ${String.format(Locale.US, "%.2f", nKp)} (> 1.0) indicates Super Case-II accelerated relaxation/erosion release."
            }
        }

        KineticModelType.HIXSON_CROWELL ->
            "Cube-root law assumes uniform particle dissolution or shrinking-core geometry where surface area decreases proportionally to volume²/³."

        KineticModelType.AUTOCATALYTIC ->
            "Sigmoidal induction period peaking at t₁/₂ = ${formatKineticValue(p[2])} reflects product-catalyzed acceleration (Prout–Tompkins / autocatalytic feedback)."

        KineticModelType.LANGMUIR_HINSHELWOOD -> {
            val kAds = p[2]
            val regime = if (kAds > 0.5) {
                "strong surface saturation (transitioning from zero-order at high C to first-order at low C)"
            } else {
                "weak adsorption saturation (approximating first-order surface kinetics)"
            }
            "Saturation constant K = ${formatKineticValue(kAds)} indicates $regime."
        }
    }
}

/**
 * Formats an automatic secondary human-friendly time conversion (e.g., "852 s" for "14.2 min").
 */
fun formatSecondaryTimeConversion(value: Double?, unit: KineticTimeUnit): String? {
    val v = value ?: return null
    if (!v.isFinite() || v <= 0.0) return null
    fun fmt(n: Double): String =
        if (n >= 100.0 && abs(n - kotlin.math.round(n)) < 0.05) {
            kotlin.math.round(n).toInt().toString()
        } else {
            formatKineticValue(n)
        }
    return when (unit) {
        KineticTimeUnit.SECONDS -> when {
            v >= 3600.0 -> "${fmt(v / 3600.0)} h"
            v >= 60.0 -> "${fmt(v / 60.0)} min"
            else -> null
        }
        KineticTimeUnit.MINUTES -> when {
            v >= 1440.0 -> "${fmt(v / 1440.0)} day"
            v >= 60.0 -> "${fmt(v / 60.0)} h"
            else -> "${fmt(v * 60.0)} s"
        }
        KineticTimeUnit.HOURS -> when {
            v >= 24.0 -> "${fmt(v / 24.0)} day"
            else -> "${fmt(v * 60.0)} min"
        }
        KineticTimeUnit.DAYS -> "${fmt(v * 24.0)} h"
    }
}

data class KineticPredictionAtTime(
    val predictedY: Double,
    val conversionPercent: Double
)

/**
 * Evaluates predicted Y(t) and % conversion from any fitted kinetic model.
 */
fun predictFromFittedModel(
    fit: KineticModelFitResult,
    mode: KineticDataMode,
    yUnit: KineticYUnit,
    rawFirstY: Double,
    rawMaxY: Double,
    targetTime: Double
): KineticPredictionAtTime? {
    if (!targetTime.isFinite() || targetTime < 0.0) return null
    val fixedY0 = rawFirstY.coerceAtLeast(rawMaxY * 0.5)
    val yHat = KineticModelEngine.evaluateModel(
        modelType = fit.modelType,
        mode = mode,
        params = fit.parameterValues,
        t = targetTime,
        fixedY0 = fixedY0
    )
    if (!yHat.isFinite()) return null
    val conversion = computeConversionPercent(fit, mode, yUnit, rawFirstY, rawMaxY, yHat)
    return KineticPredictionAtTime(predictedY = yHat, conversionPercent = conversion)
}

/**
 * Finds the exact time `t` required to reach [targetConversionPercent] (0..100%)
 * using fast monotonic bisection over the fitted model curve.
 */
fun solveTimeForConversion(
    fit: KineticModelFitResult,
    mode: KineticDataMode,
    yUnit: KineticYUnit,
    rawFirstY: Double,
    rawMaxY: Double,
    rawMaxTime: Double,
    targetConversionPercent: Double
): Double? {
    if (!targetConversionPercent.isFinite() || targetConversionPercent <= 0.0 || targetConversionPercent >= 100.0) {
        return null
    }
    val fixedY0 = rawFirstY.coerceAtLeast(rawMaxY * 0.5)
    fun convAt(t: Double): Double {
        val yHat = KineticModelEngine.evaluateModel(
            modelType = fit.modelType,
            mode = mode,
            params = fit.parameterValues,
            t = t,
            fixedY0 = fixedY0
        )
        return computeConversionPercent(fit, mode, yUnit, rawFirstY, rawMaxY, yHat)
    }

    val startConv = convAt(0.0)
    if (targetConversionPercent <= startConv) return 0.0

    var lo = 0.0
    var hi = max(rawMaxTime, 1.0)
    var convHi = convAt(hi)
    var expandCount = 0
    while (convHi < targetConversionPercent && expandCount < 28 && hi < 1e9) {
        hi *= 2.0
        convHi = convAt(hi)
        expandCount++
    }
    if (convHi < targetConversionPercent) return null

    for (iter in 0 until 48) {
        val mid = 0.5 * (lo + hi)
        val cMid = convAt(mid)
        if (abs(cMid - targetConversionPercent) <= 1e-4) return mid
        if (cMid < targetConversionPercent) lo = mid else hi = mid
        if (abs(hi - lo) <= 1e-6 * max(1.0, mid)) break
    }
    return 0.5 * (lo + hi)
}

private fun computeConversionPercent(
    fit: KineticModelFitResult,
    mode: KineticDataMode,
    yUnit: KineticYUnit,
    rawFirstY: Double,
    rawMaxY: Double,
    yHat: Double
): Double {
    val p = fit.parameterValues
    val frac = when (mode) {
        KineticDataMode.DECAY -> {
            val y0 = when (fit.modelType) {
                KineticModelType.ELOVICH, KineticModelType.KORSMEYER_PEPPAS -> rawFirstY.coerceAtLeast(rawMaxY * 0.5)
                else -> p[0]
            }
            if (y0 <= 1e-12) 0.0 else (y0 - yHat) / y0
        }
        KineticDataMode.UPTAKE, KineticDataMode.FRACTION -> {
            val refCap = when (fit.modelType) {
                KineticModelType.FIRST_ORDER,
                KineticModelType.SECOND_ORDER,
                KineticModelType.NTH_ORDER,
                KineticModelType.AVRAMI,
                KineticModelType.HIXSON_CROWELL,
                KineticModelType.AUTOCATALYTIC,
                KineticModelType.LANGMUIR_HINSHELWOOD -> p[0]
                KineticModelType.REVERSIBLE_FIRST_ORDER -> p[1]
                else -> when {
                    mode == KineticDataMode.FRACTION && yUnit == KineticYUnit.PERCENT && rawMaxY <= 105.0 -> 100.0
                    mode == KineticDataMode.FRACTION && rawMaxY <= 1.2 -> 1.0
                    else -> max(rawMaxY, 1e-9)
                }
            }
            val yStart = if (fit.modelType == KineticModelType.REVERSIBLE_FIRST_ORDER) p[0] else 0.0
            val denom = max(refCap - yStart, 1e-12)
            (yHat - yStart) / denom
        }
    }
    return (frac * 100.0).coerceIn(0.0, 100.0)
}

/**
 * Picks the primary rate constant parameter (k₀, k₁, k₂, kₙ, kₒᵦₛ, kₐᵥ, αₑ, kᵢd, kₖₚ, kₕc, kₐc, or kₗₕ)
 * for display and 1-click handoff to Arrhenius & Activation Energy.
 */
fun extractPrimaryRateConstant(fit: KineticModelFitResult): KineticParameterResult? {
    return when (fit.modelType) {
        KineticModelType.ELOVICH, KineticModelType.KORSMEYER_PEPPAS -> fit.parameters.getOrNull(0)
        KineticModelType.REVERSIBLE_FIRST_ORDER -> fit.parameters.getOrNull(2)
        else -> fit.parameters.getOrNull(1)
    }
}

fun mapKineticTimeUnitToArrheniusRateUnit(timeUnit: KineticTimeUnit): RateConstantUnit? = when (timeUnit) {
    KineticTimeUnit.SECONDS -> RateConstantUnit.PER_SECOND
    KineticTimeUnit.MINUTES -> RateConstantUnit.PER_MINUTE
    KineticTimeUnit.HOURS -> RateConstantUnit.PER_HOUR
    KineticTimeUnit.DAYS -> null
}

/**
 * Builds the full formatted report & CSV export string for Android's Share Sheet.
 */
fun buildKineticShareReport(
    experiment: KineticExperiment,
    fitResult: KineticFitSuiteResult.Success,
    selectedModel: KineticModelFitResult
): String = buildString {
    appendLine("LabRAC — Chemical Kinetics & Model Fitter Report")
    appendLine("Experiment: ${experiment.name}")
    appendLine("Mode: ${experiment.mode.chipLabel}")
    appendLine("Units: Y = ${experiment.yUnit.label}, Time = ${experiment.timeUnit.label}")
    experiment.formattedTemperaturePill?.let { appendLine("Temperature: $it") }
    appendLine("Data Points: ${fitResult.rawTimes.size}")
    appendLine()

    appendLine("=== Ranked 12-Model Comparison (by AICc) ===")
    appendLine("Model, R², Adj R², AIC, AICc, ΔAICc, Weight(%), RMSE, t½ (${experiment.timeUnit.label})")
    fitResult.modelsRankedByAicc.forEach { m ->
        val th = m.halfLife?.let { formatKineticValue(it) } ?: "—"
        appendLine(
            "${m.modelType.displayName}, " +
                "${String.format(Locale.US, "%.5f", m.rSquared)}, " +
                "${String.format(Locale.US, "%.5f", m.rSquaredAdjusted)}, " +
                "${String.format(Locale.US, "%.2f", m.aic)}, " +
                "${String.format(Locale.US, "%.2f", m.aicc)}, " +
                "${String.format(Locale.US, "%.2f", m.deltaAicc)}, " +
                "${String.format(Locale.US, "%.1f", m.akaikeWeightPercent)}, " +
                "${formatKineticValue(m.rmse)}, " +
                th
        )
    }
    appendLine()

    appendLine("=== Selected Model Details ===")
    appendLine("Model: ${selectedModel.modelType.displayName}")
    appendLine("Equation: ${selectedModel.equationText}")
    selectedModel.parameters.forEach { param ->
        val unitPart = if (param.unit == "—") "" else " ${param.unit}"
        appendLine("${param.symbol} (${param.name}): ${formatKineticValue(param.value)}$unitPart")
    }
    selectedModel.halfLife?.let { appendLine("Half-Life (t½): ${formatKineticValue(it)} ${experiment.timeUnit.label}") }
    selectedModel.t90?.let { appendLine("90% Time (t₉₀%): ${formatKineticValue(it)} ${experiment.timeUnit.label}") }
    selectedModel.initialRate?.let { appendLine("Initial Rate (r₀): ${formatKineticValue(it)} ${experiment.yUnit.label}/${experiment.timeUnit.label}") }
    appendLine("Interpretation: ${buildMechanisticInterpretation(selectedModel, experiment.mode)}")
    appendLine()

    appendLine("=== Raw + Fitted Data CSV (${selectedModel.modelType.shortName}) ===")
    appendLine("t, y_exp, y_fit, residual")
    val rawFirstY = fitResult.rawValues.firstOrNull() ?: 1.0
    val rawMaxY = fitResult.rawValues.maxOrNull() ?: 1.0
    val fixedY0 = rawFirstY.coerceAtLeast(rawMaxY * 0.5)
    for (i in fitResult.rawTimes.indices) {
        val ti = fitResult.rawTimes[i]
        val yi = fitResult.rawValues[i]
        val yFit = KineticModelEngine.evaluateModel(
            modelType = selectedModel.modelType,
            mode = fitResult.mode,
            params = selectedModel.parameterValues,
            t = ti,
            fixedY0 = fixedY0
        )
        val res = yi - yFit
        appendLine(
            "${formatKineticValue(ti)}, ${formatKineticValue(yi)}, ${formatKineticValue(yFit)}, ${formatKineticValue(res)}"
        )
    }
}

// --- Classic Theoretical Rate Law Quick Calculator ---

enum class TheoreticalRateOrder(val label: String, val formula: String) {
    ZERO("0th", "[A]t = max(0, [A]₀ − kt)"),
    FIRST("1st", "[A]t = [A]₀ · e^(−kt)"),
    SECOND("2nd", "[A]t = [A]₀ / (1 + k[A]₀t)")
}

data class TheoreticalRateLawResult(
    val remainingA: Double,
    val conversionPercent: Double,
    val halfLife: Double?
)

fun computeTheoreticalRateLaw(
    order: TheoreticalRateOrder,
    a0: Double,
    k: Double,
    t: Double
): TheoreticalRateLawResult? {
    if (!a0.isFinite() || !k.isFinite() || !t.isFinite() || a0 <= 0.0 || k <= 0.0 || t < 0.0) {
        return null
    }
    val remaining = when (order) {
        TheoreticalRateOrder.ZERO -> max(0.0, a0 - k * t)
        TheoreticalRateOrder.FIRST -> a0 * exp((-k * t).coerceIn(-700.0, 700.0))
        TheoreticalRateOrder.SECOND -> a0 / (1.0 + a0 * k * t)
    }
    val halfLife = when (order) {
        TheoreticalRateOrder.ZERO -> a0 / (2.0 * k)
        TheoreticalRateOrder.FIRST -> ln(2.0) / k
        TheoreticalRateOrder.SECOND -> 1.0 / (k * a0)
    }
    val conv = ((a0 - remaining) / a0 * 100.0).coerceIn(0.0, 100.0)
    return TheoreticalRateLawResult(
        remainingA = remaining,
        conversionPercent = conv,
        halfLife = halfLife.takeIf { it.isFinite() && it > 0.0 }
    )
}
