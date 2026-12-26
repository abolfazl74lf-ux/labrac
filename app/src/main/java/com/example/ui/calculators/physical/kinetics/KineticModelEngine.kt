package com.example.ui.calculators.physical.kinetics

import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Identifier and metadata for each of the 12 supported kinetic models.
 */
enum class KineticModelType(
    val displayName: String,
    val shortName: String,
    val category: String,
    val parameterCount: Int
) {
    ZERO_ORDER("Zero-Order", "0th-Order", "Classical", 2),
    FIRST_ORDER("First-Order / PFO (Lagergren)", "1st / PFO", "Classical", 2),
    SECOND_ORDER("Second-Order / PSO (Ho–McKay)", "2nd / PSO", "Classical", 2),
    NTH_ORDER("General n-th Order", "n-th Order", "Classical", 3),
    REVERSIBLE_FIRST_ORDER("Reversible First-Order (A ⇌ B)", "Rev. 1st", "Classical", 3),
    AVRAMI("Avrami / JMAEK (KWW)", "Avrami", "Solid-State", 3),
    ELOVICH("Elovich (Chemisorption)", "Elovich", "Adsorption", 2),
    WEBER_MORRIS("Weber–Morris / Higuchi (√t)", "Weber–Morris", "Diffusion", 2),
    KORSMEYER_PEPPAS("Korsmeyer–Peppas (Power Law)", "Korsmeyer–P.", "Release", 2),
    HIXSON_CROWELL("Hixson–Crowell (Cube-Root)", "Hixson–C.", "Dissolution", 2),
    AUTOCATALYTIC("Autocatalytic (Prout–Tompkins)", "Autocatalytic", "Sigmoidal", 3),
    LANGMUIR_HINSHELWOOD("Langmuir–Hinshelwood / MM", "Langmuir–H.", "Catalysis", 3)
}

data class KineticParameterResult(
    val name: String,
    val symbol: String,
    val value: Double,
    val unit: String
)

data class CurveSamplePoint(
    val t: Double,
    val y: Double
)

data class KineticModelFitResult(
    val modelType: KineticModelType,
    val equationText: String,
    val parameters: List<KineticParameterResult>,
    val parameterValues: DoubleArray,
    val rss: Double,
    val tss: Double,
    val rSquared: Double,
    val rSquaredAdjusted: Double,
    val rmse: Double,
    val aic: Double,
    val aicc: Double,
    val deltaAicc: Double,
    val akaikeWeightPercent: Double,
    val halfLife: Double?,
    val t90: Double?,
    val initialRate: Double?,
    val residuals: List<Double>,
    val curvePoints: List<CurveSamplePoint>,
    val interpretationNote: String? = null
) {
    val parameterCount: Int get() = modelType.parameterCount

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is KineticModelFitResult) return false
        return modelType == other.modelType &&
            equationText == other.equationText &&
            parameters == other.parameters &&
            parameterValues.contentEquals(other.parameterValues) &&
            rss == other.rss &&
            tss == other.tss &&
            rSquared == other.rSquared &&
            rSquaredAdjusted == other.rSquaredAdjusted &&
            rmse == other.rmse &&
            aic == other.aic &&
            aicc == other.aicc &&
            deltaAicc == other.deltaAicc &&
            akaikeWeightPercent == other.akaikeWeightPercent &&
            halfLife == other.halfLife &&
            t90 == other.t90 &&
            initialRate == other.initialRate &&
            residuals == other.residuals &&
            curvePoints == other.curvePoints &&
            interpretationNote == other.interpretationNote
    }

    override fun hashCode(): Int {
        var result = modelType.hashCode()
        result = 31 * result + parameterValues.contentHashCode()
        result = 31 * result + aicc.hashCode()
        return result
    }
}

sealed class KineticFitSuiteResult {
    data class InsufficientData(
        val validPoints: Int,
        val minimumRequired: Int = MINIMUM_POINTS,
        val message: String = "Enter at least $minimumRequired valid (t, Y) data points to fit all 12 kinetic models."
    ) : KineticFitSuiteResult()

    data class Success(
        val mode: KineticDataMode,
        val timeUnit: KineticTimeUnit,
        val yUnit: KineticYUnit,
        val rawTimes: List<Double>,
        val rawValues: List<Double>,
        val modelsRankedByAicc: List<KineticModelFitResult>,
        val minAicc: Double,
        val warnings: List<String> = emptyList()
    ) : KineticFitSuiteResult() {
        val bestModel: KineticModelFitResult? get() = modelsRankedByAicc.firstOrNull()
    }

    companion object {
        const val MINIMUM_POINTS = 4
    }
}

/**
 * Pure, zero-external-dependency Kotlin Non-Linear Least Squares (NLLS) fitting engine
 * for 12 classical, adsorption, diffusion, drug-release, dissolution, sigmoidal, and catalytic
 * kinetic models on the untransformed raw Y scale.
 */
object KineticModelEngine {

    private const val CURVE_SAMPLES = 120
    private const val VARIANCE_FLOOR = 1e-15
    private const val LN2 = 0.6931471805599453
    private const val LN9 = 2.1972245773362196
    private const val LN10 = 2.302585092994046
    private val CBRT_HALF = cbrt(0.5)
    private val CBRT_TENTH = cbrt(0.1)

    /**
     * Fits all 12 kinetic models to [experiment] on the untransformed raw Y scale,
     * computing R², R²_adj, RMSE, AIC, AICc, ΔAICc, Akaike weights (wᵢ), t₁/₂, t₉₀%, r₀,
     * residuals, and 120-point fitted curves.
     */
    fun fitAllModels(experiment: KineticExperiment): KineticFitSuiteResult {
        val pairs = experiment.points
            .mapNotNull { pt ->
                val t = pt.timeValue
                val y = pt.yValue
                if (t != null && y != null && t.isFinite() && y.isFinite()) t to y else null
            }
            .sortedBy { it.first }

        return fitAllModels(
            times = pairs.map { it.first },
            values = pairs.map { it.second },
            mode = experiment.mode,
            timeUnit = experiment.timeUnit,
            yUnit = experiment.yUnit
        )
    }

    /**
     * Direct array-friendly entry point suitable for unit testing and background coroutines.
     */
    fun fitAllModels(
        times: List<Double>,
        values: List<Double>,
        mode: KineticDataMode,
        timeUnit: KineticTimeUnit = KineticTimeUnit.MINUTES,
        yUnit: KineticYUnit = mode.defaultYUnit
    ): KineticFitSuiteResult {
        val validPairs = times.zip(values)
            .filter { (t, y) -> t.isFinite() && y.isFinite() && t >= 0.0 }
            .sortedBy { it.first }

        if (validPairs.size < KineticFitSuiteResult.MINIMUM_POINTS) {
            return KineticFitSuiteResult.InsufficientData(validPoints = validPairs.size)
        }

        val tArr = DoubleArray(validPairs.size) { validPairs[it].first }
        val yArr = DoubleArray(validPairs.size) { validPairs[it].second }
        val stats = DataStats.from(tArr, yArr, mode, yUnit)
        val warnings = mutableListOf<String>()
        if (stats.tSpan <= 1e-12) {
            return KineticFitSuiteResult.InsufficientData(
                validPoints = validPairs.size,
                message = "Time values must span more than a single instant."
            )
        }
        if (stats.ySpan <= 1e-12) {
            warnings += "All Y measurements are nearly identical; model ranking may not be informative."
        }

        // Fit foundational models first so dependent multi-parameter models can warm-start from them.
        val zeroFit = fitZeroOrder(tArr, yArr, mode, stats, timeUnit, yUnit)
        val firstFit = fitFirstOrder(tArr, yArr, mode, stats, timeUnit, yUnit)
        val secondFit = fitSecondOrder(tArr, yArr, mode, stats, timeUnit, yUnit)
        val nthFit = fitNthOrder(tArr, yArr, mode, stats, timeUnit, yUnit, firstFit, secondFit)
        val reversibleFit = fitReversibleFirstOrder(tArr, yArr, mode, stats, timeUnit, yUnit, firstFit)
        val avramiFit = fitAvrami(tArr, yArr, mode, stats, timeUnit, yUnit, firstFit)
        val elovichFit = fitElovich(tArr, yArr, mode, stats, timeUnit, yUnit)
        val weberFit = fitWeberMorris(tArr, yArr, mode, stats, timeUnit, yUnit)
        val kpFit = fitKorsmeyerPeppas(tArr, yArr, mode, stats, timeUnit, yUnit)
        val hcFit = fitHixsonCrowell(tArr, yArr, mode, stats, timeUnit, yUnit)
        val autoFit = fitAutocatalytic(tArr, yArr, mode, stats, timeUnit, yUnit)
        val lhFit = fitLangmuirHinshelwood(tArr, yArr, mode, stats, timeUnit, yUnit, firstFit)

        val rawResults = listOfNotNull(
            zeroFit,
            firstFit,
            secondFit,
            nthFit,
            reversibleFit,
            avramiFit,
            elovichFit,
            weberFit,
            kpFit,
            hcFit,
            autoFit,
            lhFit
        ).filter { it.aicc.isFinite() && it.rss.isFinite() }

        if (rawResults.isEmpty()) {
            return KineticFitSuiteResult.InsufficientData(
                validPoints = validPairs.size,
                message = "Could not converge any kinetic model on this dataset."
            )
        }

        val minAicc = rawResults.minOf { it.aicc }
        val expTerms = rawResults.map { result ->
            val delta = max(0.0, result.aicc - minAicc)
            exp((-0.5 * delta).coerceAtLeast(-700.0))
        }
        val expSum = max(expTerms.sum(), 1e-300)

        val ranked = rawResults.zip(expTerms) { result, term ->
            val delta = max(0.0, result.aicc - minAicc)
            val weightPct = (term / expSum) * 100.0
            result.copy(
                deltaAicc = delta,
                akaikeWeightPercent = weightPct
            )
        }.sortedBy { it.aicc }

        return KineticFitSuiteResult.Success(
            mode = mode,
            timeUnit = timeUnit,
            yUnit = yUnit,
            rawTimes = tArr.toList(),
            rawValues = yArr.toList(),
            modelsRankedByAicc = ranked,
            minAicc = minAicc,
            warnings = warnings
        )
    }

    /**
     * Exact integrated Langmuir–Hinshelwood / Michaelis–Menten solver in log-ratio variable
     * `u = ln(C0 / C) >= 0`:
     *   `g(u) = u + K * C0 * (1 - exp(-u)) - kLH * t = 0`
     * Strictly monotonic with `g'(u) >= 1` for all `u >= 0`, guaranteed root in
     * `[max(0, kLH * t - K * C0), kLH * t]`.
     */
    internal fun solveLangmuirConcentration(
        t: Double,
        c0: Double,
        kLH: Double,
        kAds: Double
    ): Double {
        if (t <= 0.0 || kLH <= 0.0 || c0 <= 0.0) return max(0.0, c0)
        val kc = max(0.0, kAds * c0)
        val rhs = kLH * t
        if (!rhs.isFinite()) return 0.0
        if (kc <= 1e-12) {
            return c0 * exp((-rhs).coerceAtLeast(-700.0))
        }

        var lo = max(0.0, rhs - kc)
        var hi = rhs
        var u = 0.5 * (lo + hi)

        for (iter in 0 until 24) {
            val expNegU = exp((-u).coerceAtLeast(-700.0))
            val g = u + kc * (1.0 - expNegU) - rhs
            if (abs(g) <= 1e-11 * max(1.0, rhs)) break
            if (g < 0.0) lo = u else hi = u
            val dg = 1.0 + kc * expNegU
            val candidate = u - g / dg
            u = if (candidate > lo && candidate < hi) candidate else 0.5 * (lo + hi)
            if (abs(hi - lo) <= 1e-11 * max(1.0, u)) break
        }
        return c0 * exp((-u).coerceAtLeast(-700.0))
    }

    /**
     * Evaluates any fitted model at an arbitrary non-negative time `t` (useful for
     * residual checks and Step 4 predictor queries).
     */
    fun evaluateModel(
        modelType: KineticModelType,
        mode: KineticDataMode,
        params: DoubleArray,
        t: Double,
        fixedY0: Double = 1.0
    ): Double {
        val ts = max(0.0, t)
        val isDecay = mode == KineticDataMode.DECAY
        return when (modelType) {
            KineticModelType.ZERO_ORDER -> {
                val y0 = params[0]
                val k0 = params[1]
                if (isDecay) max(0.0, y0 - k0 * ts) else y0 + k0 * ts
            }

            KineticModelType.FIRST_ORDER -> {
                val amp = params[0]
                val k1 = params[1]
                val e = exp((-k1 * ts).coerceIn(-700.0, 700.0))
                if (isDecay) amp * e else amp * (1.0 - e)
            }

            KineticModelType.SECOND_ORDER -> {
                val amp = params[0]
                val k2 = params[1]
                val denom = 1.0 + amp * k2 * ts
                if (denom <= 1e-15) return if (isDecay) amp else 0.0
                if (isDecay) amp / denom else (k2 * amp * amp * ts) / denom
            }

            KineticModelType.NTH_ORDER -> {
                val amp = params[0]
                val kn = params[1]
                val n = params[2]
                if (abs(n - 1.0) < 1e-4) {
                    val e = exp((-kn * ts).coerceIn(-700.0, 700.0))
                    if (isDecay) amp * e else amp * (1.0 - e)
                } else {
                    val oneMinusN = 1.0 - n
                    if (isDecay) {
                        if (amp <= 0.0) return 0.0
                        val term = amp.pow(oneMinusN) + (n - 1.0) * kn * ts
                        if (term <= 0.0 || !term.isFinite()) 0.0 else term.pow(1.0 / oneMinusN)
                    } else {
                        if (amp <= 0.0) return 0.0
                        val arg = 1.0 + (n - 1.0) * kn * amp.pow(n - 1.0) * ts
                        if (arg <= 0.0 || !arg.isFinite()) amp else amp * (1.0 - arg.pow(1.0 / oneMinusN))
                    }
                }
            }

            KineticModelType.REVERSIBLE_FIRST_ORDER -> {
                val y0 = params[0]
                val yEq = params[1]
                val kObs = params[2]
                val e = exp((-kObs * ts).coerceIn(-700.0, 700.0))
                if (isDecay) yEq + (y0 - yEq) * e else y0 + (yEq - y0) * (1.0 - e)
            }

            KineticModelType.AVRAMI -> {
                val amp = params[0]
                val kAv = params[1]
                val nAv = params[2]
                val kt = max(0.0, kAv * ts)
                val power = if (kt == 0.0) 0.0 else kt.pow(nAv).coerceAtMost(700.0)
                val e = exp(-power)
                if (isDecay) amp * e else amp * (1.0 - e)
            }

            KineticModelType.ELOVICH -> {
                val alpha = params[0]
                val beta = params[1]
                val arg = 1.0 + alpha * beta * ts
                val delta = if (arg <= 0.0 || beta <= 1e-15) 0.0 else ln(arg) / beta
                if (isDecay) max(0.0, fixedY0 - delta) else delta
            }

            KineticModelType.WEBER_MORRIS -> {
                val p0 = params[0]
                val kId = params[1]
                val rootT = sqrt(ts)
                if (isDecay) max(0.0, p0 - kId * rootT) else kId * rootT + p0
            }

            KineticModelType.KORSMEYER_PEPPAS -> {
                val kKp = params[0]
                val nKp = params[1]
                val power = if (ts == 0.0) 0.0 else ts.pow(nKp)
                val term = kKp * power
                if (isDecay) max(0.0, fixedY0 * (1.0 - term)) else term
            }

            KineticModelType.HIXSON_CROWELL -> {
                val amp = params[0]
                val kHc = params[1]
                val inner = max(0.0, 1.0 - kHc * ts)
                val cubed = inner * inner * inner
                if (isDecay) amp * cubed else amp * (1.0 - cubed)
            }

            KineticModelType.AUTOCATALYTIC -> {
                val amp = params[0]
                val kAc = params[1]
                val tHalf = params[2]
                val expArg = if (isDecay) kAc * (ts - tHalf) else -kAc * (ts - tHalf)
                amp / (1.0 + exp(expArg.coerceIn(-700.0, 700.0)))
            }

            KineticModelType.LANGMUIR_HINSHELWOOD -> {
                val amp = params[0]
                val kLh = params[1]
                val kAds = params[2]
                if (isDecay) {
                    solveLangmuirConcentration(ts, amp, kLh, kAds)
                } else {
                    val cFrac = solveLangmuirConcentration(ts, 1.0, kLh, kAds)
                    amp * (1.0 - cFrac)
                }
            }
        }
    }

    // --- Individual Model Fitters ---

    private fun fitZeroOrder(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            if (isDecay) max(0.0, p[0] - p[1] * ts) else p[0] + p[1] * ts
        }
        val lin = linearRegression(t, y)
        val y0Init = if (lin != null && lin.intercept.isFinite()) {
            max(0.0, lin.intercept)
        } else {
            if (isDecay) stats.yFirst else stats.yFirst
        }
        val kInit = if (lin != null && lin.slope.isFinite()) {
            max(1e-8, if (isDecay) -lin.slope else lin.slope)
        } else {
            stats.ySpan / stats.tSpan
        }
        val lower = doubleArrayOf(if (isDecay) 0.0 else -0.5 * stats.ySpan, 0.0)
        val upper = doubleArrayOf(stats.yMax * 2.0 + 1e-6, (stats.ySpan / stats.tSpan) * 20.0 + 1e-6)
        val starts = listOf(
            doubleArrayOf(y0Init, kInit),
            doubleArrayOf(if (isDecay) stats.yMax else stats.yMin, stats.ySpan / stats.tSpan)
        )
        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val y0 = best[0]
        val k0 = best[1]
        val targetChange = if (isDecay) y0 else max(stats.targetEnd - y0, stats.ySpan)
        val tHalf = if (k0 > 1e-15 && targetChange > 0.0) 0.5 * targetChange / k0 else null
        val t90 = if (k0 > 1e-15 && targetChange > 0.0) 0.9 * targetChange / k0 else null
        val r0 = k0
        val eq = if (isDecay) "ŷ = max(0, y₀ − k₀t)" else "ŷ = y₀ + k₀t"
        val kUnit = "${yUnit.label}/${timeUnit.label}"
        return buildResult(
            type = KineticModelType.ZERO_ORDER,
            equation = eq,
            params = listOf(
                KineticParameterResult("Initial value", "y₀", y0, yUnit.label),
                KineticParameterResult("Rate constant", "k₀", k0, kUnit)
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = tHalf,
            t90 = t90,
            initialRate = r0,
            evaluator = { ts -> eval(best, ts) }
        )
    }

    private fun fitFirstOrder(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            val e = exp((-p[1] * ts).coerceIn(-700.0, 700.0))
            if (isDecay) p[0] * e else p[0] * (1.0 - e)
        }
        val lower = doubleArrayOf(max(1e-9, stats.yMax * 0.25), 1e-9 / stats.tSpan)
        val upper = doubleArrayOf(stats.yMax * 4.0 + 1e-6, 100.0 / stats.tSpan)
        val starts = mutableListOf<DoubleArray>()

        if (isDecay) {
            val tx = mutableListOf<Double>()
            val ly = mutableListOf<Double>()
            for (i in t.indices) {
                if (y[i] > 1e-12) {
                    tx += t[i]
                    ly += ln(y[i])
                }
            }
            if (tx.size >= 2) {
                linearRegression(tx.toDoubleArray(), ly.toDoubleArray())?.let { lr ->
                    val y0g = exp(lr.intercept.coerceIn(-40.0, 40.0))
                    val kg = max(1e-6 / stats.tSpan, -lr.slope)
                    starts += doubleArrayOf(y0g, kg)
                }
            }
            starts += doubleArrayOf(stats.yMax, 1.5 / stats.tSpan)
            starts += doubleArrayOf(stats.yFirst.coerceAtLeast(stats.yMax * 0.8), 3.0 / stats.tSpan)
        } else {
            for (mult in doubleArrayOf(1.03, 1.15, 1.45)) {
                val qeGuess = max(stats.targetEnd, stats.yMax * mult)
                val tx = mutableListOf<Double>()
                val ly = mutableListOf<Double>()
                for (i in t.indices) {
                    val frac = 1.0 - y[i] / qeGuess
                    if (frac > 1e-6 && t[i] > 0.0) {
                        tx += t[i]
                        ly += ln(frac)
                    }
                }
                if (tx.size >= 2) {
                    linearRegression(tx.toDoubleArray(), ly.toDoubleArray())?.let { lr ->
                        starts += doubleArrayOf(qeGuess, max(1e-6 / stats.tSpan, -lr.slope))
                    }
                }
            }
            starts += doubleArrayOf(max(stats.yMax * 1.05, stats.targetEnd), 2.0 / stats.tSpan)
        }

        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val amp = best[0]
        val k1 = best[1]
        val eq = if (isDecay) "ŷ = y₀ · e^(−k₁t)" else "ŷ = qₑ · (1 − e^(−k₁t))"
        val ampName = if (isDecay) "Initial value" else "Equilibrium limit"
        val ampSym = if (isDecay) "y₀" else "qₑ"
        return buildResult(
            type = KineticModelType.FIRST_ORDER,
            equation = eq,
            params = listOf(
                KineticParameterResult(ampName, ampSym, amp, yUnit.label),
                KineticParameterResult("Rate constant", "k₁", k1, "${timeUnit.label}⁻¹")
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = if (k1 > 1e-15) LN2 / k1 else null,
            t90 = if (k1 > 1e-15) LN10 / k1 else null,
            initialRate = amp * k1,
            evaluator = { ts -> eval(best, ts) }
        )
    }

    private fun fitSecondOrder(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            val denom = 1.0 + p[0] * p[1] * ts
            if (denom <= 1e-15) {
                if (isDecay) p[0] else 0.0
            } else {
                if (isDecay) p[0] / denom else (p[1] * p[0] * p[0] * ts) / denom
            }
        }
        val ampLower = max(1e-9, stats.yMax * 0.25)
        val ampUpper = stats.yMax * 4.5 + 1e-6
        val kScale = 1.0 / (max(stats.yMax, 1e-9) * stats.tSpan)
        val lower = doubleArrayOf(ampLower, 1e-9 * kScale)
        val upper = doubleArrayOf(ampUpper, 200.0 * kScale)
        val starts = mutableListOf<DoubleArray>()

        if (isDecay) {
            val tx = mutableListOf<Double>()
            val invY = mutableListOf<Double>()
            for (i in t.indices) {
                if (y[i] > 1e-9) {
                    tx += t[i]
                    invY += 1.0 / y[i]
                }
            }
            if (tx.size >= 2) {
                linearRegression(tx.toDoubleArray(), invY.toDoubleArray())?.let { lr ->
                    if (lr.intercept > 1e-12 && lr.slope > 0.0) {
                        starts += doubleArrayOf(1.0 / lr.intercept, lr.slope)
                    }
                }
            }
            starts += doubleArrayOf(stats.yMax, 2.0 * kScale)
        } else {
            // Classic Ho–McKay linearization: t/q = (1/qe)*t + 1/(k2*qe²)
            val tx = mutableListOf<Double>()
            val tOverQ = mutableListOf<Double>()
            for (i in t.indices) {
                if (t[i] > 0.0 && y[i] > 1e-9) {
                    tx += t[i]
                    tOverQ += t[i] / y[i]
                }
            }
            if (tx.size >= 2) {
                linearRegression(tx.toDoubleArray(), tOverQ.toDoubleArray())?.let { lr ->
                    if (lr.slope > 1e-12 && lr.intercept > 1e-12) {
                        val qeG = 1.0 / lr.slope
                        val k2G = (lr.slope * lr.slope) / lr.intercept
                        starts += doubleArrayOf(qeG, k2G)
                    }
                }
            }
            starts += doubleArrayOf(stats.yMax * 1.15, 3.0 * kScale)
            starts += doubleArrayOf(stats.yMax * 1.4, 1.0 * kScale)
        }

        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val amp = best[0]
        val k2 = best[1]
        val eq = if (isDecay) "ŷ = y₀ / (1 + y₀k₂t)" else "ŷ = (k₂qₑ²t) / (1 + k₂qₑt)"
        val ampName = if (isDecay) "Initial value" else "Equilibrium limit"
        val ampSym = if (isDecay) "y₀" else "qₑ"
        val kUnit = "${yUnit.label}⁻¹·${timeUnit.label}⁻¹"
        return buildResult(
            type = KineticModelType.SECOND_ORDER,
            equation = eq,
            params = listOf(
                KineticParameterResult(ampName, ampSym, amp, yUnit.label),
                KineticParameterResult("Rate constant", "k₂", k2, kUnit)
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = if (k2 * amp > 1e-15) 1.0 / (k2 * amp) else null,
            t90 = if (k2 * amp > 1e-15) 9.0 / (k2 * amp) else null,
            initialRate = k2 * amp * amp,
            evaluator = { ts -> eval(best, ts) }
        )
    }

    private fun fitNthOrder(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit,
        firstFit: KineticModelFitResult,
        secondFit: KineticModelFitResult
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            evaluateModel(KineticModelType.NTH_ORDER, mode, p, ts)
        }
        val ampLower = max(1e-9, stats.yMax * 0.3)
        val ampUpper = stats.yMax * 4.5 + 1e-6
        val kRef = firstFit.parameterValues[1].coerceAtLeast(1e-6 / stats.tSpan)
        val lower = doubleArrayOf(ampLower, 1e-12, 0.1)
        val upper = doubleArrayOf(ampUpper, 1e6, 4.0)

        fun kForOrder(amp: Double, n: Double, k1: Double): Double =
            k1 / max(amp, 1e-9).pow(n - 1.0)

        val starts = listOf(
            doubleArrayOf(firstFit.parameterValues[0], kRef, 1.0),
            doubleArrayOf(secondFit.parameterValues[0], secondFit.parameterValues[1], 2.0),
            doubleArrayOf(firstFit.parameterValues[0], kForOrder(firstFit.parameterValues[0], 0.5, kRef), 0.5),
            doubleArrayOf(firstFit.parameterValues[0], kForOrder(firstFit.parameterValues[0], 1.5, kRef), 1.5),
            doubleArrayOf(secondFit.parameterValues[0], kForOrder(secondFit.parameterValues[0], 2.8, kRef), 2.8)
        )
        // Adjust upper bound dynamically when amp is tiny or huge so k_n never hits the wall.
        val maxSuggestedK = starts.maxOf { it[1] } * 500.0
        upper[1] = max(upper[1], maxSuggestedK)

        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val amp = best[0]
        val kn = best[1]
        val n = best[2]
        val (tHalf, t90) = if (abs(n - 1.0) < 1e-4) {
            (if (kn > 1e-15) LN2 / kn else null) to (if (kn > 1e-15) LN10 / kn else null)
        } else {
            val denom = (n - 1.0) * kn
            if (abs(denom) <= 1e-20 || amp <= 0.0) {
                null to null
            } else {
                val factor = if (isDecay) amp.pow(1.0 - n) else 1.0 / amp.pow(n - 1.0)
                val h = factor * (2.0.pow(n - 1.0) - 1.0) / denom
                val ninety = factor * (10.0.pow(n - 1.0) - 1.0) / denom
                (h.takeIf { it.isFinite() && it > 0.0 }) to (ninety.takeIf { it.isFinite() && it > 0.0 })
            }
        }
        val r0 = kn * max(amp, 0.0).pow(n)
        val eq = if (isDecay) {
            "ŷ = [y₀^(1−n) + (n−1)kₙt]^(1/(1−n))"
        } else {
            "ŷ = qₑ·(1 − [1 + (n−1)kₙqₑ^(n−1)t]^(1/(1−n)))"
        }
        val ampName = if (isDecay) "Initial value" else "Equilibrium limit"
        val ampSym = if (isDecay) "y₀" else "qₑ"
        return buildResult(
            type = KineticModelType.NTH_ORDER,
            equation = eq,
            params = listOf(
                KineticParameterResult(ampName, ampSym, amp, yUnit.label),
                KineticParameterResult("Rate constant", "kₙ", kn, "${yUnit.label}^(1−n)·${timeUnit.label}⁻¹"),
                KineticParameterResult("Reaction order", "n", n, "—")
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = tHalf,
            t90 = t90,
            initialRate = r0.takeIf { it.isFinite() },
            evaluator = { ts -> eval(best, ts) }
        )
    }

    private fun fitReversibleFirstOrder(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit,
        firstFit: KineticModelFitResult
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            val e = exp((-p[2] * ts).coerceIn(-700.0, 700.0))
            if (isDecay) p[1] + (p[0] - p[1]) * e else p[0] + (p[1] - p[0]) * (1.0 - e)
        }
        val k1 = firstFit.parameterValues[1].coerceAtLeast(1e-6 / stats.tSpan)
        val lower: DoubleArray
        val upper: DoubleArray
        val starts: List<DoubleArray>

        if (isDecay) {
            lower = doubleArrayOf(max(0.0, stats.yMax * 0.4), 0.0, 1e-8 / stats.tSpan)
            upper = doubleArrayOf(stats.yMax * 2.5 + 1e-6, stats.yMax + 1e-6, 100.0 / stats.tSpan)
            starts = listOf(
                doubleArrayOf(firstFit.parameterValues[0], stats.yMin * 0.85, k1),
                doubleArrayOf(stats.yFirst, stats.yLast, k1 * 1.3),
                doubleArrayOf(stats.yMax, 0.0, k1)
            )
        } else {
            lower = doubleArrayOf(-0.2 * stats.ySpan, stats.yMax * 0.4, 1e-8 / stats.tSpan)
            upper = doubleArrayOf(stats.yMax + 1e-6, stats.yMax * 3.5 + 1e-6, 100.0 / stats.tSpan)
            starts = listOf(
                doubleArrayOf(stats.yFirst, firstFit.parameterValues[0], k1),
                doubleArrayOf(0.0, stats.yMax * 1.05, k1),
                doubleArrayOf(stats.yMin, stats.yLast * 1.1, k1 * 1.2)
            )
        }
        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val y0 = best[0]
        val yEq = best[1]
        val kObs = best[2]
        val eq = if (isDecay) {
            "ŷ = y∞ + (y₀ − y∞)·e^(−kₒᵦₛt)"
        } else {
            "ŷ = y₀ + (qₑ − y₀)·(1 − e^(−kₒᵦₛt))"
        }
        val eqName = if (isDecay) "Equilibrium floor" else "Equilibrium limit"
        val eqSym = if (isDecay) "y∞" else "qₑ"
        return buildResult(
            type = KineticModelType.REVERSIBLE_FIRST_ORDER,
            equation = eq,
            params = listOf(
                KineticParameterResult("Initial value", "y₀", y0, yUnit.label),
                KineticParameterResult(eqName, eqSym, yEq, yUnit.label),
                KineticParameterResult("Observed rate", "kₒᵦₛ", kObs, "${timeUnit.label}⁻¹")
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = if (kObs > 1e-15) LN2 / kObs else null,
            t90 = if (kObs > 1e-15) LN10 / kObs else null,
            initialRate = kObs * abs(y0 - yEq),
            evaluator = { ts -> eval(best, ts) }
        )
    }

    private fun fitAvrami(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit,
        firstFit: KineticModelFitResult
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            val kt = max(0.0, p[1] * ts)
            val powTerm = if (kt == 0.0) 0.0 else kt.pow(p[2]).coerceAtMost(700.0)
            val e = exp(-powTerm)
            if (isDecay) p[0] * e else p[0] * (1.0 - e)
        }
        val ampLower = max(1e-9, stats.yMax * 0.3)
        val ampUpper = stats.yMax * 3.5 + 1e-6
        val k1 = firstFit.parameterValues[1].coerceAtLeast(1e-6 / stats.tSpan)
        val lower = doubleArrayOf(ampLower, 1e-8 / stats.tSpan, 0.2)
        val upper = doubleArrayOf(ampUpper, 100.0 / stats.tSpan, 5.0)
        val starts = listOf(
            doubleArrayOf(firstFit.parameterValues[0], k1, 1.0),
            doubleArrayOf(stats.yMax, k1 * 1.1, 0.65),
            doubleArrayOf(stats.yMax, 1.5 / stats.tSpan, 1.8),
            doubleArrayOf(stats.yMax, 2.0 / stats.tSpan, 2.8)
        )
        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val amp = best[0]
        val kAv = best[1]
        val nAv = best[2]
        val tHalf = if (kAv > 1e-15) LN2.pow(1.0 / nAv) / kAv else null
        val t90 = if (kAv > 1e-15) LN10.pow(1.0 / nAv) / kAv else null
        // Exact limit of |dŷ/dt| as t -> 0+: 0 for n > 1, amp*k for n == 1, divergent (null) for n < 1.
        val r0 = when {
            abs(nAv - 1.0) < 1e-3 -> amp * kAv
            nAv > 1.0 -> 0.0
            else -> null
        }
        val eq = if (isDecay) "ŷ = y₀ · e^(−(kₐᵥt)^nₐᵥ)" else "ŷ = qₑ · (1 − e^(−(kₐᵥt)^nₐᵥ))"
        val ampName = if (isDecay) "Initial value" else "Equilibrium limit"
        val ampSym = if (isDecay) "y₀" else "qₑ"
        return buildResult(
            type = KineticModelType.AVRAMI,
            equation = eq,
            params = listOf(
                KineticParameterResult(ampName, ampSym, amp, yUnit.label),
                KineticParameterResult("Avrami rate", "kₐᵥ", kAv, "${timeUnit.label}⁻¹"),
                KineticParameterResult("Avrami exponent", "nₐᵥ", nAv, "—")
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = tHalf?.takeIf { it.isFinite() },
            t90 = t90?.takeIf { it.isFinite() },
            initialRate = r0,
            evaluator = { ts -> eval(best, ts) }
        )
    }

    private fun fitElovich(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val fixedY0 = stats.yFirst.coerceAtLeast(stats.yMax * 0.5)
        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            val arg = 1.0 + p[0] * p[1] * ts
            val delta = if (arg <= 0.0 || p[1] <= 1e-15) 0.0 else ln(arg) / p[1]
            if (isDecay) max(0.0, fixedY0 - delta) else delta
        }
        val betaRef = 3.0 / max(stats.ySpan, 1e-9)
        val alphaRef = stats.ySpan / max(stats.tSpan * 0.2, 1e-9)
        val lower = doubleArrayOf(1e-9 * alphaRef, 1e-4 * betaRef)
        val upper = doubleArrayOf(1e4 * alphaRef, 50.0 * betaRef)
        val starts = listOf(
            doubleArrayOf(alphaRef, betaRef),
            doubleArrayOf(alphaRef * 0.25, betaRef * 0.5),
            doubleArrayOf(alphaRef * 3.0, betaRef * 1.6),
            doubleArrayOf(alphaRef * 10.0, betaRef * 2.5)
        )
        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val alpha = best[0]
        val beta = best[1]
        val targetTotal = if (isDecay) fixedY0 else max(stats.targetEnd, stats.yMax)
        val tHalf = elovichTimeForDelta(0.5 * targetTotal, alpha, beta)
        val t90 = elovichTimeForDelta(0.9 * targetTotal, alpha, beta)
        val eq = if (isDecay) {
            "ŷ = max(0, y₀ − (1/βₑ)·ln(1 + αₑβₑt))"
        } else {
            "ŷ = (1/βₑ)·ln(1 + αₑβₑt)"
        }
        return buildResult(
            type = KineticModelType.ELOVICH,
            equation = eq,
            params = listOf(
                KineticParameterResult("Initial adsorption rate", "αₑ", alpha, "${yUnit.label}/${timeUnit.label}"),
                KineticParameterResult("Desorption constant", "βₑ", beta, "${yUnit.label}⁻¹")
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = tHalf,
            t90 = t90,
            initialRate = alpha,
            evaluator = { ts -> eval(best, ts) }
        )
    }

    private fun elovichTimeForDelta(delta: Double, alpha: Double, beta: Double): Double? {
        if (delta <= 0.0 || alpha <= 1e-15 || beta <= 1e-15) return null
        val exponent = beta * delta
        if (exponent > 50.0) return null
        val time = (exp(exponent) - 1.0) / (alpha * beta)
        return time.takeIf { it.isFinite() && it > 0.0 }
    }

    private fun fitWeberMorris(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val sqrtT = DoubleArray(t.size) { sqrt(max(0.0, t[it])) }
        val lin = linearRegression(sqrtT, y)
        val sqrtSpan = max(sqrt(stats.tMax) - sqrt(stats.tMin), 1e-9)

        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            val rt = sqrt(max(0.0, ts))
            if (isDecay) max(0.0, p[0] - p[1] * rt) else p[1] * rt + p[0]
        }

        val p0Init = lin?.intercept?.takeIf { it.isFinite() } ?: if (isDecay) stats.yMax else 0.0
        val kInit = lin?.slope?.takeIf { it.isFinite() }?.let {
            max(1e-8, if (isDecay) -it else it)
        } ?: (stats.ySpan / sqrtSpan)

        val lower = doubleArrayOf(if (isDecay) 0.0 else -stats.yMax, 0.0)
        val upper = doubleArrayOf(stats.yMax * 2.0 + 1e-6, (stats.ySpan / sqrtSpan) * 10.0 + 1e-6)
        val starts = listOf(
            doubleArrayOf(p0Init, kInit),
            doubleArrayOf(if (isDecay) stats.yFirst else stats.yMin, stats.ySpan / sqrtSpan)
        )
        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val p0 = best[0]
        val kId = best[1]

        val (tHalf, t90) = if (isDecay) {
            if (kId > 1e-15 && p0 > 0.0) {
                val h = (0.5 * p0 / kId).let { it * it }
                val n90 = (0.9 * p0 / kId).let { it * it }
                h.takeIf { it.isFinite() } to n90.takeIf { it.isFinite() }
            } else {
                null to null
            }
        } else {
            val target = max(stats.targetEnd, stats.yMax)
            val h = if (kId > 1e-15 && 0.5 * target > p0) ((0.5 * target - p0) / kId).let { it * it } else null
            val n90 = if (kId > 1e-15 && 0.9 * target > p0) ((0.9 * target - p0) / kId).let { it * it } else null
            h?.takeIf { it.isFinite() } to n90?.takeIf { it.isFinite() }
        }

        val eq = if (isDecay) "ŷ = max(0, y₀ − kᵢd√t)" else "ŷ = kᵢd√t + I"
        val p0Name = if (isDecay) "Initial value" else "Boundary intercept"
        val p0Sym = if (isDecay) "y₀" else "I"
        val kUnit = "${yUnit.label}·${timeUnit.label}^−½"
        return buildResult(
            type = KineticModelType.WEBER_MORRIS,
            equation = eq,
            params = listOf(
                KineticParameterResult(p0Name, p0Sym, p0, yUnit.label),
                KineticParameterResult("Diffusion rate", "kᵢd", kId, kUnit)
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = tHalf,
            t90 = t90,
            initialRate = null, // d(√t)/dt diverges as t → 0⁺
            evaluator = { ts -> eval(best, ts) }
        )
    }

    private fun fitKorsmeyerPeppas(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val fixedY0 = stats.yFirst.coerceAtLeast(stats.yMax * 0.5)
        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            val power = if (ts <= 0.0) 0.0 else ts.pow(p[1])
            val term = p[0] * power
            if (isDecay) max(0.0, fixedY0 * (1.0 - term)) else term
        }
        val starts = mutableListOf<DoubleArray>()

        val lx = mutableListOf<Double>()
        val ly = mutableListOf<Double>()
        for (i in t.indices) {
            if (t[i] > 0.0) {
                val ratio = if (isDecay) 1.0 - y[i] / fixedY0 else y[i]
                if (ratio > 1e-6 && ratio.isFinite()) {
                    lx += ln(t[i])
                    ly += ln(ratio)
                }
            }
        }
        if (lx.size >= 2) {
            linearRegression(lx.toDoubleArray(), ly.toDoubleArray())?.let { lr ->
                val nG = lr.slope.coerceIn(0.05, 2.0)
                val kG = exp(lr.intercept.coerceIn(-40.0, 40.0))
                starts += doubleArrayOf(kG, nG)
            }
        }

        val scale = if (isDecay) 1.0 / max(stats.tMax.pow(0.5), 1e-6) else stats.yMax / max(stats.tMax.pow(0.5), 1e-6)
        starts += doubleArrayOf(scale, 0.5)
        starts += doubleArrayOf(scale * 0.5, 0.85)
        val maxK = max(starts.maxOf { it[0] } * 50.0, if (isDecay) 20.0 else stats.yMax * 20.0)
        val lower = doubleArrayOf(1e-9, 0.05)
        val upper = doubleArrayOf(maxK, 2.0)

        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val kKp = best[0]
        val nKp = best[1]

        val (tHalf, t90) = if (kKp > 1e-15 && nKp > 0.0) {
            val targetFrac = if (isDecay) 1.0 else max(stats.targetEnd, stats.yMax)
            val h = (0.5 * targetFrac / kKp).pow(1.0 / nKp)
            val n90 = (0.9 * targetFrac / kKp).pow(1.0 / nKp)
            h.takeIf { it.isFinite() && it > 0.0 } to n90.takeIf { it.isFinite() && it > 0.0 }
        } else {
            null to null
        }

        val amp = if (isDecay) fixedY0 else 1.0
        val r0 = when {
            abs(nKp - 1.0) < 1e-3 -> amp * kKp
            nKp > 1.0 -> 0.0
            else -> null
        }

        val mechanism = when {
            nKp <= 0.45 -> "n ≤ 0.45 · Fickian diffusion (Case I)"
            nKp < 0.89 -> "0.45 < n < 0.89 · Anomalous (non-Fickian) transport"
            nKp <= 1.0 -> "0.89 ≤ n ≤ 1.0 · Case-II (zero-order swelling) transport"
            else -> "n > 1.0 · Super Case-II transport"
        }

        val eq = if (isDecay) "ŷ = max(0, y₀·(1 − kₖₚt^nₖₚ))" else "ŷ = kₖₚ·t^nₖₚ"
        val kUnit = if (isDecay) "${timeUnit.label}^−n" else "${yUnit.label}·${timeUnit.label}^−n"
        return buildResult(
            type = KineticModelType.KORSMEYER_PEPPAS,
            equation = eq,
            params = listOf(
                KineticParameterResult("Release constant", "kₖₚ", kKp, kUnit),
                KineticParameterResult("Transport exponent", "nₖₚ", nKp, "—")
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = tHalf,
            t90 = t90,
            initialRate = r0,
            evaluator = { ts -> eval(best, ts) },
            interpretationNote = mechanism
        )
    }

    private fun fitHixsonCrowell(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            val inner = max(0.0, 1.0 - p[1] * ts)
            val cubed = inner * inner * inner
            if (isDecay) p[0] * cubed else p[0] * (1.0 - cubed)
        }
        val lower = doubleArrayOf(max(1e-9, stats.yMax * 0.3), 1e-8 / stats.tSpan)
        val upper = doubleArrayOf(stats.yMax * 3.5 + 1e-6, 10.0 / stats.tSpan)
        val starts = mutableListOf<DoubleArray>()

        val tx = mutableListOf<Double>()
        val cbrtY = mutableListOf<Double>()
        val yRef = if (isDecay) stats.yFirst.coerceAtLeast(stats.yMax * 0.8) else max(stats.targetEnd, stats.yMax * 1.05)
        for (i in t.indices) {
            val frac = if (isDecay) y[i] / yRef else 1.0 - y[i] / yRef
            if (frac > 1e-6) {
                tx += t[i]
                cbrtY += cbrt(frac)
            }
        }
        if (tx.size >= 2) {
            linearRegression(tx.toDoubleArray(), cbrtY.toDoubleArray())?.let { lr ->
                starts += doubleArrayOf(yRef, max(1e-6 / stats.tSpan, -lr.slope))
            }
        }
        starts += doubleArrayOf(yRef, 0.5 / stats.tSpan)
        starts += doubleArrayOf(stats.yMax * 1.2, 0.8 / stats.tSpan)

        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val amp = best[0]
        val kHc = best[1]
        val tHalf = if (kHc > 1e-15) (1.0 - CBRT_HALF) / kHc else null
        val t90 = if (kHc > 1e-15) (1.0 - CBRT_TENTH) / kHc else null
        val eq = if (isDecay) "ŷ = y₀·(max(0, 1 − kₕc·t))³" else "ŷ = qₑ·[1 − (max(0, 1 − kₕc·t))³]"
        val ampName = if (isDecay) "Initial value" else "Equilibrium limit"
        val ampSym = if (isDecay) "y₀" else "qₑ"
        return buildResult(
            type = KineticModelType.HIXSON_CROWELL,
            equation = eq,
            params = listOf(
                KineticParameterResult(ampName, ampSym, amp, yUnit.label),
                KineticParameterResult("Cube-root constant", "kₕc", kHc, "${timeUnit.label}⁻¹")
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = tHalf,
            t90 = t90,
            initialRate = 3.0 * amp * kHc,
            evaluator = { ts -> eval(best, ts) }
        )
    }

    private fun fitAutocatalytic(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            val expArg = if (isDecay) p[1] * (ts - p[2]) else -p[1] * (ts - p[2])
            p[0] / (1.0 + exp(expArg.coerceIn(-700.0, 700.0)))
        }
        val ampLower = max(1e-9, stats.yMax * 0.4)
        val ampUpper = stats.yMax * 3.0 + 1e-6
        val kLower = 1e-4 / stats.tSpan
        val kUpper = 100.0 / stats.tSpan
        val thLower = -stats.tSpan
        val thUpper = stats.tMax * 2.5 + 1e-6
        val lower = doubleArrayOf(ampLower, kLower, thLower)
        val upper = doubleArrayOf(ampUpper, kUpper, thUpper)

        // Estimate t1/2 where y crosses 50% of yMax
        val targetMid = 0.5 * stats.yMax
        var tMidGuess = stats.tMin + 0.5 * stats.tSpan
        var bestDiff = Double.POSITIVE_INFINITY
        for (i in t.indices) {
            val d = abs(y[i] - targetMid)
            if (d < bestDiff) {
                bestDiff = d
                tMidGuess = t[i]
            }
        }
        val starts = listOf(
            doubleArrayOf(stats.yMax, 6.0 / stats.tSpan, tMidGuess),
            doubleArrayOf(stats.yMax * 1.05, 10.0 / stats.tSpan, tMidGuess),
            doubleArrayOf(stats.yMax * 1.15, 3.0 / stats.tSpan, stats.tMin + 0.35 * stats.tSpan),
            doubleArrayOf(stats.yMax, 2.0 / stats.tSpan, stats.tMin + 0.65 * stats.tSpan)
        )
        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val amp = best[0]
        val kAc = best[1]
        val tHalfParam = best[2]
        val tHalf = tHalfParam.takeIf { it.isFinite() && it > 0.0 }
        val t90 = if (kAc > 1e-15) (tHalfParam + LN9 / kAc).takeIf { it.isFinite() && it > 0.0 } else null
        val e0 = exp((-kAc * tHalfParam).coerceIn(-700.0, 700.0))
        val r0 = (amp * kAc * e0) / ((1.0 + e0) * (1.0 + e0))
        val eq = if (isDecay) {
            "ŷ = y₀ / (1 + e^(kₐc(t − t₁/₂)))"
        } else {
            "ŷ = qₑ / (1 + e^(−kₐc(t − t₁/₂)))"
        }
        val ampName = if (isDecay) "Initial value" else "Equilibrium limit"
        val ampSym = if (isDecay) "y₀" else "qₑ"
        return buildResult(
            type = KineticModelType.AUTOCATALYTIC,
            equation = eq,
            params = listOf(
                KineticParameterResult(ampName, ampSym, amp, yUnit.label),
                KineticParameterResult("Autocatalytic rate", "kₐc", kAc, "${timeUnit.label}⁻¹"),
                KineticParameterResult("Inflection time", "t₁/₂", tHalfParam, timeUnit.label)
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = tHalf,
            t90 = t90,
            initialRate = r0.takeIf { it.isFinite() },
            evaluator = { ts -> eval(best, ts) }
        )
    }

    private fun fitLangmuirHinshelwood(
        t: DoubleArray,
        y: DoubleArray,
        mode: KineticDataMode,
        stats: DataStats,
        timeUnit: KineticTimeUnit,
        yUnit: KineticYUnit,
        firstFit: KineticModelFitResult
    ): KineticModelFitResult {
        val isDecay = mode == KineticDataMode.DECAY
        val eval: (DoubleArray, Double) -> Double = { p, ts ->
            if (isDecay) {
                solveLangmuirConcentration(ts, p[0], p[1], p[2])
            } else {
                p[0] * (1.0 - solveLangmuirConcentration(ts, 1.0, p[1], p[2]))
            }
        }
        val ampLower = max(1e-9, stats.yMax * 0.35)
        val ampUpper = stats.yMax * 3.5 + 1e-6
        val k1 = firstFit.parameterValues[1].coerceAtLeast(1e-6 / stats.tSpan)
        val kAdsScale = if (isDecay) 1.0 / max(stats.yMax, 1e-9) else 1.0
        val lower = doubleArrayOf(ampLower, 1e-8 / stats.tSpan, 1e-6 * kAdsScale)
        val upper = doubleArrayOf(ampUpper, 200.0 / stats.tSpan, 200.0 * kAdsScale)

        val starts = listOf(
            doubleArrayOf(firstFit.parameterValues[0], k1, 0.05 * kAdsScale),
            doubleArrayOf(firstFit.parameterValues[0], k1 * 1.5, 0.5 * kAdsScale),
            doubleArrayOf(stats.yMax * 1.05, k1 * 2.5, 2.0 * kAdsScale),
            doubleArrayOf(stats.yMax * 1.15, k1 * 5.0, 8.0 * kAdsScale)
        )
        val best = optimizeMultiStart(t, y, lower, upper, starts, eval)
        val amp = best[0]
        val kLh = best[1]
        val kAds = best[2]
        val cRef = if (isDecay) amp else 1.0
        val tHalf = if (kLh > 1e-15) (LN2 + 0.5 * kAds * cRef) / kLh else null
        val t90 = if (kLh > 1e-15) (LN10 + 0.9 * kAds * cRef) / kLh else null
        val r0 = if (isDecay) {
            (kLh * amp) / (1.0 + kAds * amp)
        } else {
            (kLh * amp) / (1.0 + kAds)
        }
        val eq = if (isDecay) {
            "ln(y₀/ŷ) + K(y₀ − ŷ) = kₗₕ·t"
        } else {
            "ŷ = qₑ(1 − C/C₀), ln(C₀/C)+K(C₀−C)=kₗₕt"
        }
        val ampName = if (isDecay) "Initial value" else "Equilibrium limit"
        val ampSym = if (isDecay) "y₀" else "qₑ"
        val kAdsUnit = if (isDecay) "${yUnit.label}⁻¹" else "—"
        return buildResult(
            type = KineticModelType.LANGMUIR_HINSHELWOOD,
            equation = eq,
            params = listOf(
                KineticParameterResult(ampName, ampSym, amp, yUnit.label),
                KineticParameterResult("Surface rate", "kₗₕ", kLh, "${timeUnit.label}⁻¹"),
                KineticParameterResult("Adsorption constant", "K", kAds, kAdsUnit)
            ),
            paramValues = best,
            t = t,
            y = y,
            stats = stats,
            halfLife = tHalf?.takeIf { it.isFinite() && it > 0.0 },
            t90 = t90?.takeIf { it.isFinite() && it > 0.0 },
            initialRate = r0.takeIf { it.isFinite() },
            evaluator = { ts -> eval(best, ts) }
        )
    }

    // --- Statistics & Result Assembly ---

    private fun buildResult(
        type: KineticModelType,
        equation: String,
        params: List<KineticParameterResult>,
        paramValues: DoubleArray,
        t: DoubleArray,
        y: DoubleArray,
        stats: DataStats,
        halfLife: Double?,
        t90: Double?,
        initialRate: Double?,
        evaluator: (Double) -> Double,
        interpretationNote: String? = null
    ): KineticModelFitResult {
        val n = y.size
        val p = type.parameterCount
        var rss = 0.0
        val residuals = ArrayList<Double>(n)
        for (i in 0 until n) {
            val yHat = evaluator(t[i])
            val safeYHat = if (yHat.isFinite()) yHat else stats.yMean
            val r = y[i] - safeYHat
            residuals += r
            rss += r * r
        }

        val tss = stats.tss
        val r2 = if (tss <= 1e-18) {
            if (rss <= 1e-12) 1.0 else 0.0
        } else {
            (1.0 - rss / tss).coerceIn(-10.0, 1.0)
        }
        val adjDenom = max(1, n - p - 1)
        val r2Adj = 1.0 - (1.0 - r2) * (n - 1).toDouble() / adjDenom.toDouble()
        val rmse = sqrt(rss / n.toDouble())
        val k = p + 1 // Parameters + residual variance σ²
        val sigma2 = max(rss / n.toDouble(), VARIANCE_FLOOR)
        val aic = n * ln(sigma2) + 2.0 * k
        val aicc = if (n > k + 1) {
            aic + (2.0 * k * (k + 1.0)) / (n - k - 1).toDouble()
        } else {
            aic
        }

        // Dense 120-point smooth fitted curve across the observed time span
        val curve = ArrayList<CurveSamplePoint>(CURVE_SAMPLES)
        val tStart = stats.tMin
        val tEnd = stats.tMax
        val step = (tEnd - tStart) / (CURVE_SAMPLES - 1).toDouble()
        for (i in 0 until CURVE_SAMPLES) {
            val ti = tStart + i * step
            val yi = evaluator(ti)
            curve += CurveSamplePoint(t = ti, y = if (yi.isFinite()) yi else stats.yMean)
        }

        return KineticModelFitResult(
            modelType = type,
            equationText = equation,
            parameters = params,
            parameterValues = paramValues.copyOf(),
            rss = rss,
            tss = tss,
            rSquared = r2,
            rSquaredAdjusted = r2Adj,
            rmse = rmse,
            aic = aic,
            aicc = aicc,
            deltaAicc = 0.0,
            akaikeWeightPercent = 0.0,
            halfLife = halfLife?.takeIf { it.isFinite() && it >= 0.0 },
            t90 = t90?.takeIf { it.isFinite() && it >= 0.0 },
            initialRate = initialRate?.takeIf { it.isFinite() && it >= 0.0 },
            residuals = residuals,
            curvePoints = curve,
            interpretationNote = interpretationNote
        )
    }

    // --- Self-Contained Coordinate-Scaled Multi-Start Nelder–Mead Optimizer ---

    private fun optimizeMultiStart(
        t: DoubleArray,
        y: DoubleArray,
        lower: DoubleArray,
        upper: DoubleArray,
        starts: List<DoubleArray>,
        eval: (DoubleArray, Double) -> Double
    ): DoubleArray {
        val objective: (DoubleArray) -> Double = { params ->
            var sum = 0.0
            var invalid = false
            for (i in t.indices) {
                val pred = eval(params, t[i])
                if (!pred.isFinite()) {
                    invalid = true
                    break
                }
                val d = y[i] - pred
                sum += d * d
            }
            if (invalid || !sum.isFinite()) 1e30 else sum
        }

        var globalBest = DoubleArray(lower.size) { 0.5 * (lower[it] + upper[it]) }
        var globalBestLoss = Double.POSITIVE_INFINITY

        val validStarts = if (starts.isEmpty()) listOf(globalBest) else starts
        for (start in validStarts) {
            val clamped = clamp(start, lower, upper)
            val pass1 = nelderMead(clamped, lower, upper, objective, maxIterations = 350, stepScale = 0.25)
            val pass1Loss = objective(pass1)
            if (pass1Loss < globalBestLoss) {
                globalBestLoss = pass1Loss
                globalBest = pass1
            }
        }

        // Two tighter polish restarts from the winning candidate for high-precision convergence
        val polish1 = nelderMead(globalBest, lower, upper, objective, maxIterations = 450, stepScale = 0.08)
        if (objective(polish1) < globalBestLoss) {
            globalBest = polish1
            globalBestLoss = objective(polish1)
        }
        val polish2 = nelderMead(globalBest, lower, upper, objective, maxIterations = 450, stepScale = 0.02)
        if (objective(polish2) < globalBestLoss) {
            globalBest = polish2
        }

        return globalBest
    }

    private fun nelderMead(
        start: DoubleArray,
        lower: DoubleArray,
        upper: DoubleArray,
        objective: (DoubleArray) -> Double,
        maxIterations: Int,
        stepScale: Double
    ): DoubleArray {
        val dim = start.size
        val simplex = Array(dim + 1) { start.copyOf() }
        val values = DoubleArray(dim + 1)

        // Coordinate-scaled initial simplex so small k parameters and large qe parameters move evenly
        for (i in 0 until dim) {
            val span = max(upper[i] - lower[i], 1e-12)
            val mag = max(abs(start[i]), span * 1e-3)
            val delta = min(mag * stepScale, span * 0.25).coerceAtLeast(span * 1e-6)
            val vertex = start.copyOf()
            vertex[i] = if (vertex[i] + delta <= upper[i]) vertex[i] + delta else vertex[i] - delta
            simplex[i + 1] = clamp(vertex, lower, upper)
        }

        for (i in 0..dim) {
            values[i] = objective(simplex[i])
        }

        val alpha = 1.0 // reflection
        val gamma = 2.0 // expansion
        val rho = 0.5   // contraction
        val sigma = 0.5 // shrink

        val order = IntArray(dim + 1) { it }
        val centroid = DoubleArray(dim)
        val trial = DoubleArray(dim)

        for (iter in 0 until maxIterations) {
            // Insertion sort tiny index array (dim <= 3)
            for (i in 1..dim) {
                val key = order[i]
                var j = i - 1
                while (j >= 0 && values[order[j]] > values[key]) {
                    order[j + 1] = order[j]
                    j--
                }
                order[j + 1] = key
            }

            val bestIdx = order[0]
            val secondWorstIdx = order[dim - 1]
            val worstIdx = order[dim]

            val fBest = values[bestIdx]
            val fWorst = values[worstIdx]
            if (abs(fWorst - fBest) <= 1e-13 * max(1.0, abs(fBest))) break

            // Centroid excluding worst vertex
            for (d in 0 until dim) centroid[d] = 0.0
            for (i in 0 until dim) {
                val v = simplex[order[i]]
                for (d in 0 until dim) centroid[d] += v[d]
            }
            for (d in 0 until dim) centroid[d] /= dim.toDouble()

            // Reflection
            for (d in 0 until dim) {
                trial[d] = (centroid[d] + alpha * (centroid[d] - simplex[worstIdx][d]))
                    .coerceIn(lower[d], upper[d])
            }
            val fRefl = objective(trial)

            if (fRefl >= fBest && fRefl < values[secondWorstIdx]) {
                simplex[worstIdx] = trial.copyOf()
                values[worstIdx] = fRefl
            } else if (fRefl < fBest) {
                // Expansion
                val expanded = DoubleArray(dim) { d ->
                    (centroid[d] + gamma * (trial[d] - centroid[d])).coerceIn(lower[d], upper[d])
                }
                val fExp = objective(expanded)
                if (fExp < fRefl) {
                    simplex[worstIdx] = expanded
                    values[worstIdx] = fExp
                } else {
                    simplex[worstIdx] = trial.copyOf()
                    values[worstIdx] = fRefl
                }
            } else {
                // Contraction
                val refVec = if (fRefl < fWorst) trial else simplex[worstIdx]
                val contracted = DoubleArray(dim) { d ->
                    (centroid[d] + rho * (refVec[d] - centroid[d])).coerceIn(lower[d], upper[d])
                }
                val fCont = objective(contracted)
                if (fCont < min(fRefl, fWorst)) {
                    simplex[worstIdx] = contracted
                    values[worstIdx] = fCont
                } else {
                    // Shrink toward best
                    val bestVec = simplex[bestIdx]
                    for (i in 1..dim) {
                        val idx = order[i]
                        val shrunk = DoubleArray(dim) { d ->
                            (bestVec[d] + sigma * (simplex[idx][d] - bestVec[d])).coerceIn(lower[d], upper[d])
                        }
                        simplex[idx] = shrunk
                        values[idx] = objective(shrunk)
                    }
                }
            }
        }

        var bestIdx = 0
        for (i in 1..dim) {
            if (values[i] < values[bestIdx]) bestIdx = i
        }
        return simplex[bestIdx]
    }

    private fun clamp(values: DoubleArray, lower: DoubleArray, upper: DoubleArray): DoubleArray =
        DoubleArray(values.size) { i ->
            val v = if (values[i].isFinite()) values[i] else 0.5 * (lower[i] + upper[i])
            v.coerceIn(lower[i], upper[i])
        }

    // --- Helper Stats & Ordinary Linear Regression ---

    private data class LinearFit(val slope: Double, val intercept: Double)

    private fun linearRegression(x: DoubleArray, y: DoubleArray): LinearFit? {
        val n = min(x.size, y.size)
        if (n < 2) return null
        var sx = 0.0
        var sy = 0.0
        for (i in 0 until n) {
            sx += x[i]
            sy += y[i]
        }
        val mx = sx / n
        val my = sy / n
        var sxx = 0.0
        var sxy = 0.0
        for (i in 0 until n) {
            val dx = x[i] - mx
            sxx += dx * dx
            sxy += dx * (y[i] - my)
        }
        if (sxx <= 1e-18) return null
        val slope = sxy / sxx
        val intercept = my - slope * mx
        if (!slope.isFinite() || !intercept.isFinite()) return null
        return LinearFit(slope, intercept)
    }

    private data class DataStats(
        val tMin: Double,
        val tMax: Double,
        val tSpan: Double,
        val yMin: Double,
        val yMax: Double,
        val ySpan: Double,
        val yMean: Double,
        val tss: Double,
        val yFirst: Double,
        val yLast: Double,
        val targetEnd: Double
    ) {
        companion object {
            fun from(
                t: DoubleArray,
                y: DoubleArray,
                mode: KineticDataMode,
                yUnit: KineticYUnit
            ): DataStats {
                val tMin = t.minOrNull() ?: 0.0
                val tMax = t.maxOrNull() ?: 0.0
                val yMin = y.minOrNull() ?: 0.0
                val yMax = y.maxOrNull() ?: 0.0
                val yMean = y.average()
                var tss = 0.0
                for (yi in y) {
                    val d = yi - yMean
                    tss += d * d
                }
                val targetEnd = when (mode) {
                    KineticDataMode.DECAY -> y.first()
                    KineticDataMode.FRACTION -> when {
                        yUnit == KineticYUnit.PERCENT && yMax <= 105.0 -> 100.0
                        yMax <= 1.2 -> 1.0
                        else -> yMax
                    }
                    KineticDataMode.UPTAKE -> yMax
                }
                return DataStats(
                    tMin = tMin,
                    tMax = tMax,
                    tSpan = max(tMax - tMin, 0.0),
                    yMin = yMin,
                    yMax = yMax,
                    ySpan = max(yMax - yMin, 0.0),
                    yMean = yMean,
                    tss = tss,
                    yFirst = y.first(),
                    yLast = y.last(),
                    targetEnd = targetEnd
                )
            }
        }
    }
}
