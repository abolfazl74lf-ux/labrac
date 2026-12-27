package com.example.ui.calculators.physical.shelflife

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure Kotlin mathematical engine for **Kinetic Shelf-Life & Stability**.
 *
 * Zero Android dependencies so every model runs cleanly on `Dispatchers.Default`
 * and JVM unit tests. All functions guard against empty/invalid inputs and avoid
 * propagating `NaN` or `Infinity`.
 */
object ShelfLifeEngine {

    /** Molar gas constant in J/(mol·K). */
    const val GAS_CONSTANT_J_PER_MOL_K: Double = 8.314462618

    /** Thermochemical kilocalorie conversion factor: 1 kcal = 4.184 kJ. */
    const val KJ_PER_KCAL: Double = 4.184

    /** Default USP <1079> activation energy for Mean Kinetic Temperature (83.144 kJ/mol). */
    const val DEFAULT_USP_MKT_EA_KJ: Double = 83.144

    private val SENSITIVITY_TEMPS_C = listOf(4.0, 15.0, 25.0, 30.0, 40.0)

    // -----------------------------------------------------------------------
    // Student's t-critical lookup tables (exact values for df = 1..30 + sparse 35..60)
    // -----------------------------------------------------------------------

    private val T_ONE_SIDED_95_TABLE: List<Pair<Int, Double>> = listOf(
        1 to 6.3138, 2 to 2.9200, 3 to 2.3534, 4 to 2.1318, 5 to 2.0150,
        6 to 1.9432, 7 to 1.8946, 8 to 1.8595, 9 to 1.8331, 10 to 1.8125,
        11 to 1.7959, 12 to 1.7823, 13 to 1.7709, 14 to 1.7613, 15 to 1.7531,
        16 to 1.7459, 17 to 1.7396, 18 to 1.7341, 19 to 1.7291, 20 to 1.7247,
        21 to 1.7207, 22 to 1.7171, 23 to 1.7139, 24 to 1.7109, 25 to 1.7081,
        26 to 1.7056, 27 to 1.7033, 28 to 1.7011, 29 to 1.6991, 30 to 1.6973,
        35 to 1.6896, 40 to 1.6839, 45 to 1.6794, 50 to 1.6759, 55 to 1.6730,
        60 to 1.6706
    )

    private val T_TWO_SIDED_95_TABLE: List<Pair<Int, Double>> = listOf(
        1 to 12.7062, 2 to 4.3027, 3 to 3.1824, 4 to 2.7764, 5 to 2.5706,
        6 to 2.4469, 7 to 2.3646, 8 to 2.3060, 9 to 2.2622, 10 to 2.2281,
        11 to 2.2010, 12 to 2.1788, 13 to 2.1604, 14 to 2.1448, 15 to 2.1314,
        16 to 2.1199, 17 to 2.1098, 18 to 2.1009, 19 to 2.0930, 20 to 2.0860,
        21 to 2.0796, 22 to 2.0739, 23 to 2.0687, 24 to 2.0639, 25 to 2.0595,
        26 to 2.0555, 27 to 2.0518, 28 to 2.0484, 29 to 2.0452, 30 to 2.0423,
        35 to 2.0301, 40 to 2.0211, 45 to 2.0141, 50 to 2.0086, 55 to 2.0040,
        60 to 2.0003
    )

    /** One-sided 95% Student's t-critical value (`t_{0.95, df}`) used for ICH Q1E LCB. */
    fun tCriticalOneSided95(df: Int): Double = interpolateTCritical(df, T_ONE_SIDED_95_TABLE, z = 1.6448536)

    /** Two-sided 95% Student's t-critical value (`t_{0.975, df}`) used for CLSI EP25 drift bands. */
    fun tCriticalTwoSided95(df: Int): Double = interpolateTCritical(df, T_TWO_SIDED_95_TABLE, z = 1.9599640)

    private fun interpolateTCritical(df: Int, table: List<Pair<Int, Double>>, z: Double): Double {
        val safeDf = df.coerceAtLeast(1)
        table.firstOrNull { it.first == safeDf }?.let { return it.second }
        if (safeDf > 60) {
            // Cornish-Fisher expansion accurate to <0.0002 for df > 60
            return z + (z * z * z + z) / (4.0 * safeDf)
        }
        for (i in 0 until table.lastIndex) {
            val (d0, t0) = table[i]
            val (d1, t1) = table[i + 1]
            if (safeDf in (d0 + 1) until d1) {
                val inv0 = 1.0 / d0
                val inv1 = 1.0 / d1
                val invX = 1.0 / safeDf
                val frac = (invX - inv0) / (inv1 - inv0)
                return t0 + frac * (t1 - t0)
            }
        }
        return table.last().second
    }

    // -----------------------------------------------------------------------
    // 1. Isothermal 0th / 1st / 2nd-Order Fitter + ICH Q1E / CLSI EP25 95% CI
    // -----------------------------------------------------------------------

    /**
     * Fits 0th, 1st, and 2nd order kinetic models to isothermal `(t, C)` data,
     * selects the best model by lowest `AICc`, and computes point shelf-life plus
     * conservative 95% confidence bound shelf-life (one-sided ICH Q1E or two-sided CLSI EP25).
     */
    fun analyzeIsothermal(
        points: List<DataPoint>,
        specLowerValue: Double,
        specUpperValue: Double? = null,
        isTwoSided: Boolean = false
    ): IsothermalAnalysisResult {
        val cleaned = points
            .filter { it.time.isFinite() && it.value.isFinite() && it.time >= 0.0 }
            .sortedBy { it.time }

        val effectiveUpper = if (isTwoSided && specUpperValue != null && specUpperValue.isFinite()) {
            specUpperValue
        } else {
            null
        }

        val rawFits = KineticOrder.entries.map { order ->
            fitSingleOrder(
                points = cleaned,
                order = order,
                specLowerValue = specLowerValue,
                specUpperValue = effectiveUpper,
                isTwoSided = isTwoSided
            )
        }

        val validFits = rawFits.filter { it.isValid }
        val bestOrder = validFits.minWithOrNull(
            compareBy<OrderFitResult>(
                { if (it.aicc.isFinite()) it.aicc else Double.MAX_VALUE },
                { -it.rSquared }
            )
        )?.order

        val markedFits = rawFits.map { fit ->
            fit.copy(isRecommended = bestOrder != null && fit.order == bestOrder && fit.isValid)
        }

        return IsothermalAnalysisResult(
            fits = markedFits,
            bestOrder = bestOrder,
            specLowerValue = specLowerValue,
            specUpperValue = effectiveUpper,
            isTwoSided = isTwoSided
        )
    }

    /**
     * Fits a single kinetic order (`ZERO`, `FIRST`, or `SECOND`) to `(t, C)` data.
     */
    fun fitSingleOrder(
        points: List<DataPoint>,
        order: KineticOrder,
        specLowerValue: Double,
        specUpperValue: Double? = null,
        isTwoSided: Boolean = false
    ): OrderFitResult {
        val cleaned = points
            .filter { it.time.isFinite() && it.value.isFinite() && it.time >= 0.0 }
            .sortedBy { it.time }

        if (cleaned.size < 3) {
            return OrderFitResult(
                order = order,
                isValid = false,
                errorMessage = "At least 3 data points are required."
            )
        }

        if (order != KineticOrder.ZERO && cleaned.any { it.value <= 0.0 }) {
            return OrderFitResult(
                order = order,
                isValid = false,
                errorMessage = "${order.label} requires all values > 0."
            )
        }

        val ts = cleaned.map { it.time }
        val cs = cleaned.map { it.value }
        val ys = when (order) {
            KineticOrder.ZERO -> cs
            KineticOrder.FIRST -> cs.map { ln(it) }
            KineticOrder.SECOND -> cs.map { 1.0 / it }
        }

        val ols = simpleLinearRegression(ts, ys)
            ?: return OrderFitResult(
                order = order,
                isValid = false,
                errorMessage = "Time values must span more than one distinct point."
            )

        val a = ols.intercept
        val b = ols.slope
        val fittedC0 = when (order) {
            KineticOrder.ZERO -> a
            KineticOrder.FIRST -> exp(a)
            KineticOrder.SECOND -> if (abs(a) > 1e-18) 1.0 / a else return OrderFitResult(
                order = order,
                isValid = false,
                errorMessage = "Fitted intercept is too close to zero for 2nd order."
            )
        }

        if (!fittedC0.isFinite() || (order != KineticOrder.ZERO && fittedC0 <= 0.0)) {
            return OrderFitResult(
                order = order,
                isValid = false,
                errorMessage = "Invalid fitted initial value C₀."
            )
        }

        // Sign convention: k > 0 for downward degradation, k < 0 for upward drift
        val k = when (order) {
            KineticOrder.ZERO, KineticOrder.FIRST -> -b
            KineticOrder.SECOND -> b
        }

        if (!k.isFinite()) {
            return OrderFitResult(
                order = order,
                isValid = false,
                errorMessage = "Non-finite rate constant."
            )
        }

        // Original-scale residuals, RMSE, R², and AICc
        val n = cleaned.size
        val cBar = cs.average()
        var rssC = 0.0
        var sstC = 0.0
        for (i in 0 until n) {
            val cHat = predictConcentration(order, fittedC0, k, ts[i])
            if (!cHat.isFinite()) {
                return OrderFitResult(
                    order = order,
                    isValid = false,
                    errorMessage = "Model prediction diverged on original concentration scale."
                )
            }
            val err = cs[i] - cHat
            rssC += err * err
            val dev = cs[i] - cBar
            sstC += dev * dev
        }

        val rmse = sqrt(rssC / n)
        val rSquared = if (sstC > 1e-18) (1.0 - rssC / sstC).coerceIn(-1.0, 1.0) else 1.0

        val p = 3.0 // intercept, slope, residual variance
        val mseSafe = max(rssC / n, 1e-18)
        val aic = n * ln(mseSafe) + 2.0 * p
        val aicc = if (n > 4) {
            aic + (2.0 * p * (p + 1.0)) / (n - p - 1.0)
        } else {
            // Safe fallback when N <= 4 where the small-sample denominator vanishes
            aic
        }

        val halfLife = if (k > 1e-15) {
            when (order) {
                KineticOrder.ZERO -> if (fittedC0 > 0.0) fittedC0 / (2.0 * k) else null
                KineticOrder.FIRST -> ln(2.0) / k
                KineticOrder.SECOND -> if (fittedC0 > 0.0) 1.0 / (k * fittedC0) else null
            }?.takeIf { it.isFinite() && it >= 0.0 }
        } else null

        val effectiveUpper = if (isTwoSided) specUpperValue else null
        val shelfLifePoint = computePointShelfLife(
            order = order,
            c0 = fittedC0,
            k = k,
            specLower = specLowerValue,
            specUpper = effectiveUpper,
            isTwoSided = isTwoSided
        )

        val df = n - 2
        val sY = sqrt(max(ols.rss, 0.0) / df)
        val tCrit = if (isTwoSided) tCriticalTwoSided95(df) else tCriticalOneSided95(df)

        val shelfLifeLcb95 = findConfidenceBoundCrossing(
            order = order,
            a = a,
            b = b,
            tMean = ols.xMean,
            sxx = ols.sxx,
            n = n,
            sY = sY,
            tCrit = tCrit,
            specLower = specLowerValue,
            specUpper = effectiveUpper,
            isTwoSided = isTwoSided,
            tDataMax = ts.maxOrNull() ?: 1.0,
            tPointEstimate = shelfLifePoint
        )

        return OrderFitResult(
            order = order,
            k = k,
            fittedC0 = fittedC0,
            rSquared = rSquared,
            rmse = rmse,
            aicc = aicc,
            halfLife = halfLife,
            shelfLifePoint = shelfLifePoint,
            shelfLifeLcb95 = shelfLifeLcb95,
            isValid = true
        )
    }

    /** Evaluates `C(t)` for a fitted kinetic model at time `t`. */
    fun predictConcentration(order: KineticOrder, c0: Double, k: Double, t: Double): Double {
        return when (order) {
            KineticOrder.ZERO -> c0 - k * t
            KineticOrder.FIRST -> {
                val exponent = (-k * t).coerceIn(-700.0, 700.0)
                c0 * exp(exponent)
            }
            KineticOrder.SECOND -> {
                if (c0 <= 0.0) return Double.NaN
                val denom = (1.0 / c0) + k * t
                if (denom <= 1e-18) Double.NaN else 1.0 / denom
            }
        }
    }

    /** Evaluates the lower and upper 95% confidence bounds on the regression curve at time `t`. */
    fun predictConfidenceBounds(
        order: KineticOrder,
        fit: OrderFitResult,
        points: List<DataPoint>,
        t: Double,
        isTwoSided: Boolean = false
    ): Pair<Double, Double>? {
        val cleaned = points.filter { it.time.isFinite() && it.value.isFinite() && it.time >= 0.0 }
        if (cleaned.size < 3 || !fit.isValid) return null
        if (order != KineticOrder.ZERO && cleaned.any { it.value <= 0.0 }) return null

        val ts = cleaned.map { it.time }
        val ys = when (order) {
            KineticOrder.ZERO -> cleaned.map { it.value }
            KineticOrder.FIRST -> cleaned.map { ln(it.value) }
            KineticOrder.SECOND -> cleaned.map { 1.0 / it.value }
        }
        val ols = simpleLinearRegression(ts, ys) ?: return null
        val df = cleaned.size - 2
        val sY = sqrt(max(ols.rss, 0.0) / df)
        val tCrit = if (isTwoSided) tCriticalTwoSided95(df) else tCriticalOneSided95(df)
        val se = sY * sqrt((1.0 / cleaned.size) + ((t - ols.xMean) * (t - ols.xMean)) / ols.sxx)
        val yHat = ols.intercept + ols.slope * t
        val yLo = yHat - tCrit * se
        val yHi = yHat + tCrit * se
        return transformBoundsToConcentration(order, yLo, yHi)
    }

    private fun transformBoundsToConcentration(
        order: KineticOrder,
        yLo: Double,
        yHi: Double
    ): Pair<Double, Double> = when (order) {
        KineticOrder.ZERO -> yLo to yHi
        KineticOrder.FIRST -> exp(yLo.coerceIn(-700.0, 700.0)) to exp(yHi.coerceIn(-700.0, 700.0))
        KineticOrder.SECOND -> {
            // Inverse transform reverses lower and upper bounds
            val cLo = if (yHi > 1e-18) 1.0 / yHi else Double.POSITIVE_INFINITY
            val cHi = if (yLo > 1e-18) 1.0 / yLo else Double.POSITIVE_INFINITY
            cLo to cHi
        }
    }

    private fun computePointShelfLife(
        order: KineticOrder,
        c0: Double,
        k: Double,
        specLower: Double,
        specUpper: Double?,
        isTwoSided: Boolean
    ): Double? {
        val candidates = mutableListOf<Double>()

        // Downward crossing of specLower
        if (k > 1e-15 && c0 > specLower) {
            val tLow = when (order) {
                KineticOrder.ZERO -> (c0 - specLower) / k
                KineticOrder.FIRST -> if (specLower > 0.0) ln(c0 / specLower) / k else null
                KineticOrder.SECOND -> if (specLower > 0.0) (1.0 / specLower - 1.0 / c0) / k else null
            }
            if (tLow != null && tLow.isFinite() && tLow >= 0.0) candidates.add(tLow)
        } else if (c0 <= specLower) {
            candidates.add(0.0)
        }

        // Upward crossing of specUpper (two-sided drift mode only)
        if (isTwoSided && specUpper != null) {
            if (c0 >= specUpper) {
                candidates.add(0.0)
            } else if (k < -1e-15) {
                val tHigh = when (order) {
                    KineticOrder.ZERO -> (c0 - specUpper) / k
                    KineticOrder.FIRST -> if (specUpper > 0.0) ln(c0 / specUpper) / k else null
                    KineticOrder.SECOND -> if (specUpper > 0.0) (1.0 / specUpper - 1.0 / c0) / k else null
                }
                if (tHigh != null && tHigh.isFinite() && tHigh >= 0.0) candidates.add(tHigh)
            }
        }

        return candidates.minOrNull()
    }

    private fun findConfidenceBoundCrossing(
        order: KineticOrder,
        a: Double,
        b: Double,
        tMean: Double,
        sxx: Double,
        n: Int,
        sY: Double,
        tCrit: Double,
        specLower: Double,
        specUpper: Double?,
        isTwoSided: Boolean,
        tDataMax: Double,
        tPointEstimate: Double?
    ): Double? {
        fun isOutOfSpec(t: Double): Boolean {
            val se = sY * sqrt((1.0 / n) + ((t - tMean) * (t - tMean)) / sxx)
            val yHat = a + b * t
            val (cLo, cHi) = transformBoundsToConcentration(order, yHat - tCrit * se, yHat + tCrit * se)
            if (cLo <= specLower) return true
            if (isTwoSided && specUpper != null && cHi >= specUpper) return true
            return false
        }

        if (isOutOfSpec(0.0)) return 0.0

        val baseHorizon = when {
            tPointEstimate != null && tPointEstimate > 0.0 -> max(tPointEstimate * 1.25, tDataMax * 2.0)
            else -> max(tDataMax * 10.0, 100.0)
        }

        val steps = 500
        val dt = baseHorizon / steps
        var prevT = 0.0
        for (i in 1..steps) {
            val currT = i * dt
            if (isOutOfSpec(currT)) {
                return bisectCrossing(prevT, currT, ::isOutOfSpec)
            }
            prevT = currT
        }

        // Geometric expansion if no crossing found yet inside baseHorizon (when slope != 0 or wide CI)
        var tLo = baseHorizon
        var tHi = baseHorizon * 2.0
        for (j in 0 until 20) {
            if (tHi > 1e8) break
            if (isOutOfSpec(tHi)) {
                return bisectCrossing(tLo, tHi, ::isOutOfSpec)
            }
            tLo = tHi
            tHi *= 2.0
        }

        return null
    }

    private fun bisectCrossing(loStart: Double, hiStart: Double, isOut: (Double) -> Boolean): Double {
        var lo = loStart
        var hi = hiStart
        repeat(60) {
            val mid = 0.5 * (lo + hi)
            if (isOut(mid)) hi = mid else lo = mid
        }
        return 0.5 * (lo + hi)
    }

    // -----------------------------------------------------------------------
    // 2. Arrhenius Extrapolation
    // -----------------------------------------------------------------------

    /**
     * Fits the Arrhenius equation `ln k = ln A - (Ea / R) * (1 / T)` to `(T °C, k)` pairs.
     *
     * @param points Temperature (°C) and positive rate constant `k` pairs.
     * @param storageTempC Target storage temperature (°C) for extrapolation.
     * @param order Kinetic order used to convert `k(T)` into predicted shelf-life.
     * @param c0 Initial concentration/potency (default `100.0` %).
     * @param specFraction Lower specification fraction of `c0` (default `0.90` for `t₉₀`).
     * @param rateTimeUnit Time unit of the supplied rate constants `k` (default `DAYS`).
     */
    fun analyzeArrhenius(
        points: List<ArrheniusPoint>,
        storageTempC: Double = 25.0,
        order: KineticOrder = KineticOrder.FIRST,
        c0: Double = 100.0,
        specFraction: Double = 0.90,
        rateTimeUnit: TimeUnitOption = TimeUnitOption.DAYS
    ): ArrheniusResult {
        val valid = points.filter {
            it.tempC.isFinite() && it.tempC > -273.15 && it.rateK.isFinite() && it.rateK > 0.0
        }
        if (valid.size < 2) {
            return ArrheniusResult(
                isValid = false,
                errorMessage = "At least 2 valid (T °C, k > 0) points are required."
            )
        }
        if (!storageTempC.isFinite() || storageTempC <= -273.15) {
            return ArrheniusResult(
                isValid = false,
                errorMessage = "Storage temperature must be above -273.15 °C."
            )
        }

        val invT = valid.map { 1.0 / (it.tempC + 273.15) }
        val lnK = valid.map { ln(it.rateK) }

        val ols = simpleLinearRegression(invT, lnK)
            ?: return ArrheniusResult(
                isValid = false,
                errorMessage = "Arrhenius fit requires at least 2 distinct temperatures."
            )

        val lnA = ols.intercept
        val slope = ols.slope
        val eaJ = -slope * GAS_CONSTANT_J_PER_MOL_K
        val eaKj = eaJ / 1000.0
        val eaKcal = eaKj / KJ_PER_KCAL
        val preExpA = exp(lnA.coerceIn(-700.0, 700.0))

        val seEaKj = if (valid.size >= 3) {
            val sY = sqrt(max(ols.rss, 0.0) / (valid.size - 2))
            val seSlope = sY / sqrt(ols.sxx)
            (seSlope * GAS_CONSTANT_J_PER_MOL_K) / 1000.0
        } else null

        val kAtStorage = exp((lnA + slope / (storageTempC + 273.15)).coerceIn(-700.0, 700.0))
        val cSpec = c0 * specFraction.coerceIn(1e-6, 0.9999)

        val shelfLifeDays = shelfLifeInDaysFromK(
            k = kAtStorage,
            order = order,
            c0 = c0,
            cSpec = cSpec,
            rateTimeUnit = rateTimeUnit
        )

        val effectiveQ10 = computeQ10FromEa(eaKj, 25.0, 35.0)
        val kAt25 = exp((lnA + slope / (25.0 + 273.15)).coerceIn(-700.0, 700.0))

        val sensitivityTable = SENSITIVITY_TEMPS_C.map { tC ->
            val kT = exp((lnA + slope / (tC + 273.15)).coerceIn(-700.0, 700.0))
            val slDays = shelfLifeInDaysFromK(kT, order, c0, cSpec, rateTimeUnit)
            val accel = if (kAt25 > 1e-30 && kT.isFinite()) kT / kAt25 else null
            TempSensitivityRow(
                tempC = tC,
                rateK = kT,
                shelfLifeDays = slDays,
                accelerationVs25C = accel
            )
        }

        val regressionPts = valid.sortedBy { it.tempC }.map { pt ->
            val invT1000 = 1000.0 / (pt.tempC + 273.15)
            invT1000 to ln(pt.rateK)
        }

        return ArrheniusResult(
            eaKjPerMol = eaKj,
            eaKcalPerMol = eaKcal,
            eaStandardErrorKj = seEaKj,
            lnA = lnA,
            preExponentialA = preExpA,
            rSquared = ols.rSquared,
            kAtStorage = kAtStorage,
            shelfLifeDays = shelfLifeDays,
            effectiveQ10 = effectiveQ10,
            sensitivityTable = sensitivityTable,
            regressionPoints = regressionPts,
            isValid = true
        )
    }

    /**
     * Two-stage helper: fits `k(T)` from each [TempGroupDataset] using [order],
     * then feeds the positive degradation rates into [analyzeArrhenius].
     */
    fun analyzeArrheniusFromGroups(
        groups: List<TempGroupDataset>,
        order: KineticOrder = KineticOrder.FIRST,
        storageTempC: Double = 25.0,
        specFraction: Double = 0.90,
        rateTimeUnit: TimeUnitOption = TimeUnitOption.DAYS
    ): ArrheniusResult {
        val arrPts = mutableListOf<ArrheniusPoint>()
        var c0Sum = 0.0
        var c0Count = 0

        for (group in groups) {
            val dummySpec = if (group.points.isNotEmpty()) {
                (group.points.firstOrNull()?.value ?: 100.0) * specFraction
            } else 90.0
            val fit = fitSingleOrder(
                points = group.points,
                order = order,
                specLowerValue = dummySpec
            )
            if (fit.isValid && fit.k > 0.0) {
                arrPts.add(ArrheniusPoint(id = "grp_${group.id}", tempC = group.tempC, rateK = fit.k))
                c0Sum += fit.fittedC0
                c0Count++
            }
        }

        if (arrPts.size < 2) {
            return ArrheniusResult(
                isValid = false,
                errorMessage = "Need at least 2 temperature groups with positive degradation rates."
            )
        }

        val avgC0 = if (c0Count > 0) c0Sum / c0Count else 100.0
        return analyzeArrhenius(
            points = arrPts,
            storageTempC = storageTempC,
            order = order,
            c0 = avgC0,
            specFraction = specFraction,
            rateTimeUnit = rateTimeUnit
        )
    }

    private fun shelfLifeInDaysFromK(
        k: Double,
        order: KineticOrder,
        c0: Double,
        cSpec: Double,
        rateTimeUnit: TimeUnitOption
    ): Double? {
        if (!k.isFinite() || k <= 1e-24 || c0 <= cSpec) return null
        val tInUnits = when (order) {
            KineticOrder.ZERO -> (c0 - cSpec) / k
            KineticOrder.FIRST -> if (cSpec > 0.0) ln(c0 / cSpec) / k else return null
            KineticOrder.SECOND -> if (cSpec > 0.0) (1.0 / cSpec - 1.0 / c0) / k else return null
        }
        return rateTimeUnit.toDays(tInUnits).takeIf { it.isFinite() && it >= 0.0 }
    }

    // -----------------------------------------------------------------------
    // 3. Q10 (ASTM F1980) & Humidity-Modified ASAP (Waterman)
    // -----------------------------------------------------------------------

    /**
     * Converts activation energy `Eₐ` (kJ/mol) to an effective `Q₁₀` between `t1C` and `t2C`:
     * `Q₁₀ = exp((Eₐ / R) * (10 / (T₁ · T₂)))`.
     */
    fun computeQ10FromEa(
        eaKjPerMol: Double,
        t1C: Double = 25.0,
        t2C: Double = 35.0
    ): Double {
        if (!eaKjPerMol.isFinite() || t1C <= -273.15 || t2C <= -273.15) return 0.0
        val t1K = t1C + 273.15
        val t2K = t2C + 273.15
        val exponent = ((eaKjPerMol * 1000.0) / GAS_CONSTANT_J_PER_MOL_K) * (10.0 / (t1K * t2K))
        return exp(exponent.coerceIn(-700.0, 700.0))
    }

    /**
     * Bidirectional ASTM F1980 Q₁₀ accelerated aging calculator.
     *
     * - When [predictRealTimeFromAccel] is `true`, [inputDurationDays] is the accelerated test time
     *   and `resultDurationDays = inputDurationDays * AF` (estimated real-time shelf-life).
     * - When [predictRealTimeFromAccel] is `false`, [inputDurationDays] is the desired real-time
     *   shelf-life and `resultDurationDays = inputDurationDays / AF` (required accelerated test time).
     */
    fun calculateQ10(
        q10: Double,
        accelTempC: Double,
        storageTempC: Double,
        inputDurationDays: Double,
        domain: StabilityDomain = StabilityDomain.PHARMA,
        predictRealTimeFromAccel: Boolean = true
    ): Q10Result {
        if (!q10.isFinite() || q10 <= 0.0) {
            return Q10Result(isValid = false, errorMessage = "Q₁₀ must be greater than 0.")
        }
        if (!accelTempC.isFinite() || !storageTempC.isFinite()) {
            return Q10Result(isValid = false, errorMessage = "Temperatures must be valid numbers.")
        }
        if (!inputDurationDays.isFinite() || inputDurationDays < 0.0) {
            return Q10Result(isValid = false, errorMessage = "Duration must be non-negative.")
        }

        val af = q10.pow((accelTempC - storageTempC) / 10.0)
        if (!af.isFinite() || af <= 1e-18) {
            return Q10Result(isValid = false, errorMessage = "Acceleration factor overflowed or vanished.")
        }

        val resultDays = if (predictRealTimeFromAccel) {
            inputDurationDays * af
        } else {
            inputDurationDays / af
        }

        val cautionLimit = if (domain == StabilityDomain.SENSOR_KIT) 45.0 else 60.0
        val isCaution = accelTempC > cautionLimit
        val cautionMsg = if (isCaution) {
            when (domain) {
                StabilityDomain.SENSOR_KIT ->
                    "Caution: >45 °C may denature enzymes, swell hydrogels, or cause non-Arrhenius failure."
                StabilityDomain.PHARMA ->
                    "Caution: >60 °C can trigger phase changes, melting, or alternative degradation pathways."
                StabilityDomain.FOOD ->
                    "Caution: >60 °C can cause Maillard browning, lipid oxidation, or texture collapse."
            }
        } else null

        return Q10Result(
            accelerationFactor = af,
            resultDurationDays = resultDays,
            isHighTempCaution = isCaution,
            cautionMessage = cautionMsg,
            isValid = resultDays.isFinite()
        )
    }

    /**
     * Fits Waterman's Humidity-Modified Arrhenius (ASAP) equation via 3×3 OLS:
     * `ln k = ln A - Ea / (R·T) + B · RH`.
     */
    fun analyzeAsapRegression(
        points: List<AsapPoint>,
        storageTempC: Double = 25.0,
        storageRhPercent: Double = 60.0,
        order: KineticOrder = KineticOrder.FIRST,
        c0: Double = 100.0,
        specFraction: Double = 0.90,
        rateTimeUnit: TimeUnitOption = TimeUnitOption.DAYS
    ): AsapResult {
        val valid = points.filter {
            it.tempC.isFinite() && it.tempC > -273.15 &&
                it.rhPercent.isFinite() && it.rhPercent in 0.0..100.0 &&
                it.rateK.isFinite() && it.rateK > 0.0
        }
        if (valid.size < 3) {
            return AsapResult(
                isValid = false,
                errorMessage = "At least 3 valid (T °C, RH %, k > 0) points are required."
            )
        }

        // Center predictors (1000/T and RH) for numerical stability in normal equations
        val x1Raw = valid.map { 1000.0 / (it.tempC + 273.15) }
        val x2Raw = valid.map { it.rhPercent }
        val yRaw = valid.map { ln(it.rateK) }

        val x1Mean = x1Raw.average()
        val x2Mean = x2Raw.average()
        val yMean = yRaw.average()

        var s11 = 0.0
        var s22 = 0.0
        var s12 = 0.0
        var s1y = 0.0
        var s2y = 0.0

        for (i in valid.indices) {
            val dx1 = x1Raw[i] - x1Mean
            val dx2 = x2Raw[i] - x2Mean
            val dy = yRaw[i] - yMean
            s11 += dx1 * dx1
            s22 += dx2 * dx2
            s12 += dx1 * dx2
            s1y += dx1 * dy
            s2y += dx2 * dy
        }

        val matrix = arrayOf(
            doubleArrayOf(s11, s12),
            doubleArrayOf(s12, s22)
        )
        val rhs = doubleArrayOf(s1y, s2y)
        val coeffs = solveLinearSystem(matrix, rhs)
            ?: return AsapResult(
                isValid = false,
                errorMessage = "ASAP points are collinear; vary both temperature and RH%."
            )

        val slopeInvT1000 = coeffs[0] // d(ln k) / d(1000/T) = -Ea / R (with Ea in kJ/mol!)
        val coeffB = coeffs[1]
        val lnA = yMean - slopeInvT1000 * x1Mean - coeffB * x2Mean
        val eaKj = -slopeInvT1000 * GAS_CONSTANT_J_PER_MOL_K

        // Compute R² in ln(k) space
        var rss = 0.0
        var sst = 0.0
        for (i in valid.indices) {
            val yHat = lnA + slopeInvT1000 * x1Raw[i] + coeffB * x2Raw[i]
            val err = yRaw[i] - yHat
            val dev = yRaw[i] - yMean
            rss += err * err
            sst += dev * dev
        }
        val rSquared = if (sst > 1e-18) (1.0 - rss / sst).coerceIn(-1.0, 1.0) else 1.0

        return predictAsapDirect(
            lnA = lnA,
            eaKjPerMol = eaKj,
            humidityCoeffB = coeffB,
            storageTempC = storageTempC,
            storageRhPercent = storageRhPercent,
            order = order,
            c0 = c0,
            specFraction = specFraction,
            rateTimeUnit = rateTimeUnit,
            rSquared = rSquared
        )
    }

    /** Direct ASAP prediction when `ln A`, `Eₐ (kJ/mol)`, and humidity term `B` are already known. */
    fun predictAsapDirect(
        lnA: Double,
        eaKjPerMol: Double,
        humidityCoeffB: Double,
        storageTempC: Double,
        storageRhPercent: Double,
        order: KineticOrder = KineticOrder.FIRST,
        c0: Double = 100.0,
        specFraction: Double = 0.90,
        rateTimeUnit: TimeUnitOption = TimeUnitOption.DAYS,
        rSquared: Double = 1.0
    ): AsapResult {
        if (!lnA.isFinite() || !eaKjPerMol.isFinite() || !humidityCoeffB.isFinite() ||
            !storageTempC.isFinite() || storageTempC <= -273.15 || !storageRhPercent.isFinite()
        ) {
            return AsapResult(isValid = false, errorMessage = "Invalid ASAP parameters.")
        }

        val tK = storageTempC + 273.15
        val lnKStorage = lnA - (eaKjPerMol * 1000.0) / (GAS_CONSTANT_J_PER_MOL_K * tK) +
            humidityCoeffB * storageRhPercent
        val kStorage = exp(lnKStorage.coerceIn(-700.0, 700.0))
        val cSpec = c0 * specFraction.coerceIn(1e-6, 0.9999)
        val shelfLifeDays = shelfLifeInDaysFromK(kStorage, order, c0, cSpec, rateTimeUnit)

        return AsapResult(
            lnA = lnA,
            eaKjPerMol = eaKjPerMol,
            humidityCoeffB = humidityCoeffB,
            rSquared = rSquared,
            kAtStorage = kStorage,
            shelfLifeDays = shelfLifeDays,
            isValid = true
        )
    }

    /**
     * Gaussian elimination with partial pivoting for small dense systems (`n × n`).
     * Returns `null` when the matrix is singular or ill-conditioned.
     */
    internal fun solveLinearSystem(aInput: Array<DoubleArray>, bInput: DoubleArray): DoubleArray? {
        val n = bInput.size
        val a = Array(n) { r -> aInput[r].copyOf() }
        val b = bInput.copyOf()

        for (col in 0 until n) {
            var pivotRow = col
            var maxVal = abs(a[col][col])
            for (row in (col + 1) until n) {
                val candidate = abs(a[row][col])
                if (candidate > maxVal) {
                    maxVal = candidate
                    pivotRow = row
                }
            }
            if (!maxVal.isFinite() || maxVal < 1e-18) return null

            if (pivotRow != col) {
                val tmpRow = a[col]
                a[col] = a[pivotRow]
                a[pivotRow] = tmpRow
                val tmpB = b[col]
                b[col] = b[pivotRow]
                b[pivotRow] = tmpB
            }

            val pivot = a[col][col]
            for (row in (col + 1) until n) {
                val factor = a[row][col] / pivot
                a[row][col] = 0.0
                for (k in (col + 1) until n) {
                    a[row][k] -= factor * a[col][k]
                }
                b[row] -= factor * b[col]
            }
        }

        val x = DoubleArray(n)
        for (row in (n - 1) downTo 0) {
            var sum = b[row]
            for (col in (row + 1) until n) {
                sum -= a[row][col] * x[col]
            }
            val res = sum / a[row][row]
            if (!res.isFinite()) return null
            x[row] = res
        }
        return x
    }

    // -----------------------------------------------------------------------
    // 4a. Weighted Mean Kinetic Temperature (USP <1079>)
    // -----------------------------------------------------------------------

    /**
     * Computes duration-weighted Mean Kinetic Temperature (Haynes / USP <1079>) using
     * numerically stable log-sum-exp evaluation so extreme `Eₐ` or sub-zero temperatures never underflow.
     */
    fun calculateWeightedMkt(
        segments: List<ExcursionSegment>,
        eaKjPerMol: Double = DEFAULT_USP_MKT_EA_KJ,
        nominalTempC: Double = 5.0,
        baselineShelfLifeDays: Double? = null
    ): MktResult {
        val valid = segments.filter {
            it.tempC.isFinite() && it.tempC > -273.15 && it.duration.isFinite() && it.duration > 0.0
        }
        if (valid.isEmpty()) {
            return MktResult(isValid = false, errorMessage = "Add at least one segment with duration > 0.")
        }
        if (!eaKjPerMol.isFinite() || eaKjPerMol <= 0.0) {
            return MktResult(isValid = false, errorMessage = "Activation energy Eₐ must be > 0 kJ/mol.")
        }
        if (!nominalTempC.isFinite() || nominalTempC <= -273.15) {
            return MktResult(isValid = false, errorMessage = "Nominal storage temperature must be > -273.15 °C.")
        }

        val weightsHours = valid.map { it.unit.toHours(it.duration) }
        val totalHours = weightsHours.sum()
        if (totalHours <= 0.0) {
            return MktResult(isValid = false, errorMessage = "Total duration must be > 0.")
        }

        val eaOverR = (eaKjPerMol * 1000.0) / GAS_CONSTANT_J_PER_MOL_K
        val exps = valid.map { -eaOverR / (it.tempC + 273.15) }
        val maxExp = exps.maxOrNull() ?: 0.0

        var weightedSumExp = 0.0
        var weightedTempSum = 0.0
        for (i in valid.indices) {
            weightedSumExp += weightsHours[i] * exp(exps[i] - maxExp)
            weightedTempSum += weightsHours[i] * valid[i].tempC
        }

        val lnMeanExp = maxExp + ln(weightedSumExp / totalHours)
        if (!lnMeanExp.isFinite() || abs(lnMeanExp) < 1e-18) {
            return MktResult(isValid = false, errorMessage = "Numerical instability computing MKT.")
        }

        val mktK = -eaOverR / lnMeanExp
        val mktC = mktK - 273.15
        val arithmeticMeanC = weightedTempSum / totalHours

        val nomK = nominalTempC + 273.15
        val equivFactor = exp((eaOverR * (1.0 / nomK - 1.0 / mktK)).coerceIn(-700.0, 700.0))
        val equivNominalDays = (totalHours / 24.0) * equivFactor
        val remainingDays = baselineShelfLifeDays?.takeIf { it.isFinite() && it >= 0.0 }?.let {
            (it - equivNominalDays).coerceAtLeast(0.0)
        }

        return MktResult(
            mktCelsius = mktC,
            arithmeticMeanCelsius = arithmeticMeanC,
            totalDurationHours = totalHours,
            equivalentNominalDays = equivNominalDays,
            remainingShelfLifeDays = remainingDays,
            isValid = mktC.isFinite() && equivNominalDays.isFinite()
        )
    }

    // -----------------------------------------------------------------------
    // 4b. Labuza Packaging WVTR Moisture Uptake
    // -----------------------------------------------------------------------

    /**
     * Labuza packaging moisture shelf-life equation:
     * `t_s = [W_s · ((M_e - M_i)/100) · (ΔRH_test/100)] / [A · WVTR · (RH_out/100 - a_w,i)] · ln((M_e - M_i)/(M_e - M_c))`.
     */
    fun calculateLabuzaWvtr(
        drySolidWeightG: Double,
        initialMoisturePct: Double,
        criticalMoisturePct: Double,
        equilibriumMoisturePct: Double,
        rhOutPercent: Double,
        rhTestDeltaPercent: Double = 90.0,
        initialAw: Double,
        packageAreaM2: Double,
        wvtrGPerM2Day: Double,
        targetShelfLifeDays: Double? = null
    ): WvtrResult {
        if (drySolidWeightG <= 0.0 || packageAreaM2 <= 0.0 || wvtrGPerM2Day <= 0.0 || rhTestDeltaPercent <= 0.0) {
            return WvtrResult(
                isValid = false,
                errorMessage = "Weight, area, WVTR, and test ΔRH must all be > 0."
            )
        }

        val awOut = rhOutPercent / 100.0
        val drivingRh = awOut - initialAw
        val meMinusMi = equilibriumMoisturePct - initialMoisturePct
        val meMinusMc = equilibriumMoisturePct - criticalMoisturePct

        if (abs(drivingRh) < 1e-9) {
            return WvtrResult(
                isValid = false,
                errorMessage = "External RH must differ from initial water activity (a_w,i)."
            )
        }

        val ratio = meMinusMi / meMinusMc
        if (!ratio.isFinite() || ratio <= 1.0) {
            return WvtrResult(
                isValid = false,
                errorMessage = "Critical moisture M_c must lie strictly between M_i and M_e."
            )
        }

        val slopeTerm = (meMinusMi / 100.0) * (rhTestDeltaPercent / 100.0)
        val capacity = drySolidWeightG * slopeTerm
        val flux = packageAreaM2 * wvtrGPerM2Day * drivingRh
        val coeff = capacity / flux
        val shelfLifeDays = coeff * ln(ratio)

        if (!shelfLifeDays.isFinite() || shelfLifeDays <= 0.0) {
            return WvtrResult(
                isValid = false,
                errorMessage = "Moisture gradient and RH driving force must have matching directions."
            )
        }

        val criticalWaterGainG = drySolidWeightG * abs(criticalMoisturePct - initialMoisturePct) / 100.0
        val requiredMaxWvtr = targetShelfLifeDays
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.let { target -> wvtrGPerM2Day * (shelfLifeDays / target) }

        val rateConst = 1.0 / coeff
        val tEnd = shelfLifeDays * 1.25
        val steps = 40
        val curve = (0..steps).map { i ->
            val t = tEnd * (i.toDouble() / steps)
            val m = equilibriumMoisturePct - meMinusMi * exp((-rateConst * t).coerceIn(-700.0, 700.0))
            t to m
        }

        return WvtrResult(
            shelfLifeDays = shelfLifeDays,
            criticalWaterGainGrams = criticalWaterGainG,
            requiredMaxWvtrForTarget = requiredMaxWvtr,
            curvePoints = curve,
            isValid = true
        )
    }

    // -----------------------------------------------------------------------
    // 4c. Weibull Failure / Sensory Rejection (Hough Method)
    // -----------------------------------------------------------------------

    /**
     * Linearizes `ln(-ln(1 - F)) = β·ln(t) - β·ln(η)` to estimate Weibull shape (`β`),
     * characteristic life (`η`), `B₁₀`, `B₅₀`, target `t_F`, and survival curve `S(t)`.
     */
    fun analyzeWeibull(
        points: List<WeibullPoint>,
        targetFailurePercent: Double = 50.0
    ): WeibullResult {
        val valid = points.filter {
            it.time.isFinite() && it.time > 0.0 &&
                it.percentFailed.isFinite() && it.percentFailed > 0.0 && it.percentFailed < 100.0
        }
        if (valid.size < 2) {
            return WeibullResult(
                isValid = false,
                errorMessage = "At least 2 points with t > 0 and 0% < failed < 100% are required."
            )
        }

        val xs = valid.map { ln(it.time) }
        val ys = valid.map { ln(-ln(1.0 - it.percentFailed / 100.0)) }

        val ols = simpleLinearRegression(xs, ys)
            ?: return WeibullResult(
                isValid = false,
                errorMessage = "Weibull fit requires at least 2 distinct failure times."
            )

        val beta = ols.slope
        if (!beta.isFinite() || beta <= 1e-6) {
            return WeibullResult(
                isValid = false,
                errorMessage = "Failure percentage must increase with time (positive β)."
            )
        }

        val eta = exp((-ols.intercept / beta).coerceIn(-700.0, 700.0))
        if (!eta.isFinite() || eta <= 0.0) {
            return WeibullResult(isValid = false, errorMessage = "Non-finite characteristic life η.")
        }

        fun quantile(f: Double): Double = eta * (-ln(1.0 - f)).pow(1.0 / beta)

        val b10 = quantile(0.10)
        val b50 = quantile(0.50)
        val fTarget = (targetFailurePercent / 100.0).coerceIn(0.001, 0.999)
        val tTarget = quantile(fTarget)

        val modeLabel = when {
            beta < 0.9 -> "Infant Mortality (Early failure)"
            beta <= 1.1 -> "Random / Constant Rate"
            else -> "Wear-Out / Aging"
        }

        val tMaxData = valid.maxOf { it.time }
        val tEnd = max(max(eta * 1.6, tTarget * 1.4), tMaxData * 1.15)
        val steps = 40
        val survivalCurve = (0..steps).map { i ->
            val t = tEnd * (i.toDouble() / steps)
            val s = if (t <= 0.0) 100.0 else exp(-((t / eta).pow(beta)).coerceAtMost(700.0)) * 100.0
            t to s
        }

        return WeibullResult(
            beta = beta,
            eta = eta,
            rSquared = ols.rSquared,
            failureModeLabel = modeLabel,
            tTarget = tTarget,
            b10 = b10,
            b50 = b50,
            survivalCurve = survivalCurve,
            isValid = true
        )
    }

    // -----------------------------------------------------------------------
    // 4d. Microbial Spoilage (Lag + Exponential Growth)
    // -----------------------------------------------------------------------

    /**
     * Computes microbial spoilage time `t_spoil = λ + (N_max - N₀) / μ_max`.
     *
     * Supports supplying either `muMaxLogPerUnit` (in `log₁₀(CFU)/time`) directly OR
     * `doublingTime` (`μ_max = log₁₀(2) / t_d`), plus optional `Q₁₀` temperature scaling
     * from [refTempC] to [storageTempC].
     */
    fun calculateMicrobialSpoilage(
        n0LogCfu: Double,
        nMaxLogCfu: Double,
        lagPhase: Double = 0.0,
        muMaxLogPerUnit: Double? = null,
        doublingTime: Double? = null,
        q10: Double? = null,
        refTempC: Double = 4.0,
        storageTempC: Double = 4.0
    ): MicrobialResult {
        if (!n0LogCfu.isFinite() || !nMaxLogCfu.isFinite() || nMaxLogCfu <= n0LogCfu) {
            return MicrobialResult(
                isValid = false,
                errorMessage = "Spoilage threshold N_max must exceed initial load N₀."
            )
        }
        val safeLag = lagPhase.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0

        val baseMu = when {
            doublingTime != null && doublingTime.isFinite() && doublingTime > 0.0 -> log10(2.0) / doublingTime
            muMaxLogPerUnit != null && muMaxLogPerUnit.isFinite() && muMaxLogPerUnit > 0.0 -> muMaxLogPerUnit
            else -> return MicrobialResult(
                isValid = false,
                errorMessage = "Provide a positive growth rate (μ_max) or doubling time (t_d)."
            )
        }

        val af = if (q10 != null && q10.isFinite() && q10 > 0.0 && refTempC.isFinite() && storageTempC.isFinite()) {
            q10.pow((storageTempC - refTempC) / 10.0).coerceIn(1e-6, 1e6)
        } else 1.0

        val effectiveMu = baseMu * af
        val effectiveLag = safeLag / af
        val spoilageTime = effectiveLag + (nMaxLogCfu - n0LogCfu) / effectiveMu

        if (!spoilageTime.isFinite() || spoilageTime < 0.0) {
            return MicrobialResult(isValid = false, errorMessage = "Invalid microbial spoilage calculation.")
        }

        val tEnd = spoilageTime * 1.25
        val steps = 40
        val cap = nMaxLogCfu + 0.5
        val curve = (0..steps).map { i ->
            val t = tEnd * (i.toDouble() / steps)
            val n = if (t <= effectiveLag) {
                n0LogCfu
            } else {
                min(cap, n0LogCfu + effectiveMu * (t - effectiveLag))
            }
            t to n
        }

        return MicrobialResult(
            spoilageTime = spoilageTime,
            effectiveGrowthRate = effectiveMu,
            growthCurve = curve,
            isValid = true
        )
    }

    // -----------------------------------------------------------------------
    // Internal OLS Helper
    // -----------------------------------------------------------------------

    private data class LinearRegressionStats(
        val intercept: Double,
        val slope: Double,
        val xMean: Double,
        val sxx: Double,
        val rss: Double,
        val rSquared: Double
    )

    private fun simpleLinearRegression(xs: List<Double>, ys: List<Double>): LinearRegressionStats? {
        val n = xs.size
        if (n < 2 || n != ys.size) return null

        val xMean = xs.average()
        val yMean = ys.average()

        var sxx = 0.0
        var sxy = 0.0
        var sst = 0.0
        for (i in 0 until n) {
            val dx = xs[i] - xMean
            val dy = ys[i] - yMean
            sxx += dx * dx
            sxy += dx * dy
            sst += dy * dy
        }
        if (!sxx.isFinite() || sxx <= 1e-18) return null

        val slope = sxy / sxx
        val intercept = yMean - slope * xMean
        if (!slope.isFinite() || !intercept.isFinite()) return null

        var rss = 0.0
        for (i in 0 until n) {
            val err = ys[i] - (intercept + slope * xs[i])
            rss += err * err
        }
        val rSquared = if (sst > 1e-18) (1.0 - rss / sst).coerceIn(-1.0, 1.0) else 1.0

        return LinearRegressionStats(
            intercept = intercept,
            slope = slope,
            xMean = xMean,
            sxx = sxx,
            rss = rss,
            rSquared = rSquared
        )
    }
}
