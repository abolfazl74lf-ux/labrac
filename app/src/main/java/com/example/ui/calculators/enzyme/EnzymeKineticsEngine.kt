package com.example.ui.calculators.enzyme

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

enum class EnzymeModelType(
    val displayName: String,
    val shortName: String,
    val paramCount: Int,
    val equationLabel: String
) {
    MICHAELIS_MENTEN(
        displayName = "Michaelis–Menten",
        shortName = "MM",
        paramCount = 2,
        equationLabel = "v₀ = Vmax·[S] / (Km + [S])"
    ),
    HILL(
        displayName = "Hill (Allosteric)",
        shortName = "Hill",
        paramCount = 3,
        equationLabel = "v₀ = Vmax·[S]^nH / (K0.5^nH + [S]^nH)"
    ),
    SUBSTRATE_INHIBITION(
        displayName = "Substrate Inhibition (Haldane)",
        shortName = "Haldane",
        paramCount = 3,
        equationLabel = "v₀ = Vmax·[S] / (Km + [S]·(1 + [S]/Ksi))"
    )
}

data class EnzymeCurvePoint(val s: Double, val v: Double)
data class EnzymeResidualPoint(val s: Double, val vObs: Double, val vPred: Double, val residual: Double)

data class EnzymeFitResult(
    val model: EnzymeModelType,
    val succeeded: Boolean,
    val failureReason: String? = null,
    val rawParams: Map<String, Double> = emptyMap(),
    val primaryPreview: String = "",
    val rss: Double = Double.POSITIVE_INFINITY,
    val r2: Double = Double.NaN,
    val adjR2: Double = Double.NaN,
    val rmse: Double = Double.POSITIVE_INFINITY,
    val aic: Double = Double.POSITIVE_INFINITY,
    val aicc: Double = Double.POSITIVE_INFINITY,
    val deltaAicc: Double = Double.POSITIVE_INFINITY,
    val akaikeWeightPct: Double = 0.0,
    val residuals: List<EnzymeResidualPoint> = emptyList(),
    val curvePoints: List<EnzymeCurvePoint> = emptyList(),
    val sOpt: Double? = null
)

data class EnzymeFitSuite(
    val dataSignature: String,
    val nPoints: Int,
    val substrateUnit: SubstrateUnit,
    val velocityUnit: VelocityUnit,
    val results: List<EnzymeFitResult>,
    val bestModel: EnzymeFitResult?,
    val errorMessage: String? = null
)

object EnzymeKineticsEngine {
    private const val CURVE_POINTS = 120
    private const val LOG_MIN = -35.0
    private const val LOG_MAX = 35.0

    fun buildDataSignature(assay: EnzymeAssay): String {
        val sb = StringBuilder()
        sb.append(assay.id).append('|')
        sb.append(assay.substrateUnit).append('|').append(assay.velocityUnit).append('|')
        assay.rows.forEach { sb.append(it.sText).append(',').append(it.vText).append(';') }
        return sb.toString()
    }

    fun fitAllModels(assay: EnzymeAssay): EnzymeFitSuite {
        val sig = buildDataSignature(assay)
        val subUnit = assay.substrateUnitEnum()
        val velUnit = assay.velocityUnitEnum()
        val points = EnzymeMath.computeValidPoints(assay)
        if (points.size < 4) {
            return EnzymeFitSuite(
                dataSignature = sig,
                nPoints = points.size,
                substrateUnit = subUnit,
                velocityUnit = velUnit,
                results = emptyList(),
                bestModel = null,
                errorMessage = "Enter at least 4 valid ([S], v₀) points with [S] > 0 to fit Michaelis–Menten, Hill, and Haldane models (currently ${points.size})."
            )
        }
        return fitAllModelsFromArrays(
            dataSignature = sig,
            s = DoubleArray(points.size) { points[it].s },
            v = DoubleArray(points.size) { points[it].v },
            substrateUnit = subUnit,
            velocityUnit = velUnit
        )
    }

    fun fitAllModelsFromArrays(
        dataSignature: String,
        s: DoubleArray,
        v: DoubleArray,
        substrateUnit: SubstrateUnit,
        velocityUnit: VelocityUnit
    ): EnzymeFitSuite {
        require(s.size == v.size) { "[S] and v₀ arrays must have equal length" }
        val indices = s.indices.filter { s[it].isFinite() && s[it] > 0.0 && v[it].isFinite() && v[it] >= 0.0 }
            .sortedBy { s[it] }
        val n = indices.size
        if (n < 4) {
            return EnzymeFitSuite(
                dataSignature = dataSignature,
                nPoints = n,
                substrateUnit = substrateUnit,
                velocityUnit = velocityUnit,
                results = emptyList(),
                bestModel = null,
                errorMessage = "At least 4 valid points with [S] > 0 are required."
            )
        }

        val x = DoubleArray(n) { s[indices[it]] }
        val y = DoubleArray(n) { v[indices[it]] }

        val mm = fitMichaelisMenten(x, y, substrateUnit, velocityUnit)
        val vMaxSeed = mm.rawParams["Vmax"]
        val kmSeed = mm.rawParams["Km"]
        val hill = fitHill(x, y, substrateUnit, velocityUnit, vMaxSeed, kmSeed)
        val haldane = fitHaldane(x, y, substrateUnit, velocityUnit, vMaxSeed, kmSeed)

        val rawList = listOf(mm, hill, haldane)
        val minAicc = rawList.filter { it.succeeded && it.aicc.isFinite() }.minOfOrNull { it.aicc }
        val denom = if (minAicc != null) {
            rawList.filter { it.succeeded && it.aicc.isFinite() }.sumOf {
                val d = (it.aicc - minAicc).coerceAtLeast(0.0)
                if (d > 700.0) 0.0 else exp(-0.5 * d)
            }
        } else 0.0

        val weighted = rawList.map { res ->
            if (!res.succeeded || minAicc == null || !res.aicc.isFinite()) res
            else {
                val delta = (res.aicc - minAicc).coerceAtLeast(0.0)
                val wPct = if (denom > 0.0 && delta <= 700.0) (exp(-0.5 * delta) / denom) * 100.0 else 0.0
                res.copy(deltaAicc = delta, akaikeWeightPct = wPct)
            }
        }.sortedWith(
            compareBy<EnzymeFitResult> { if (it.succeeded) 0 else 1 }
                .thenBy { if (it.aicc.isFinite()) it.aicc else Double.POSITIVE_INFINITY }
                .thenBy { if (it.rss.isFinite()) it.rss else Double.POSITIVE_INFINITY }
        )

        return EnzymeFitSuite(
            dataSignature = dataSignature,
            nPoints = n,
            substrateUnit = substrateUnit,
            velocityUnit = velocityUnit,
            results = weighted,
            bestModel = weighted.firstOrNull { it.succeeded }
        )
    }

    fun evalModel(model: EnzymeModelType, rawParams: Map<String, Double>, s: Double): Double {
        if (!s.isFinite() || s <= 0.0) return Double.NaN
        return when (model) {
            EnzymeModelType.MICHAELIS_MENTEN -> {
                val vMax = rawParams["Vmax"] ?: return Double.NaN
                val km = rawParams["Km"] ?: return Double.NaN
                (vMax * s) / (km + s)
            }
            EnzymeModelType.HILL -> {
                val vMax = rawParams["Vmax"] ?: return Double.NaN
                val k05 = rawParams["K05"] ?: return Double.NaN
                val nh = rawParams["nH"] ?: return Double.NaN
                val sn = s.pow(nh)
                val kn = k05.pow(nh)
                if (!sn.isFinite() || !kn.isFinite()) return if (s >= k05) vMax else 0.0
                (vMax * sn) / (kn + sn)
            }
            EnzymeModelType.SUBSTRATE_INHIBITION -> {
                val vMax = rawParams["Vmax"] ?: return Double.NaN
                val km = rawParams["Km"] ?: return Double.NaN
                val ksi = rawParams["Ksi"] ?: return Double.NaN
                val denom = km + s * (1.0 + s / ksi)
                if (denom <= 0.0 || !denom.isFinite()) Double.NaN else (vMax * s) / denom
            }
        }
    }

    private fun fitMichaelisMenten(
        x: DoubleArray,
        y: DoubleArray,
        subUnit: SubstrateUnit,
        velUnit: VelocityUnit
    ): EnzymeFitResult {
        val vMaxObs = max(y.maxOrNull() ?: 1.0, 1e-9)
        val medS = median(x).coerceAtLeast(1e-9)
        val starts = mutableListOf<DoubleArray>()

        // Hanes-Woolf linearization: [S]/v = Km/Vmax + [S]/Vmax
        val hw = linearRegression(x, DoubleArray(x.size) { i -> if (y[i] > 1e-12) x[i] / y[i] else Double.NaN })
        if (hw != null && hw.slope > 0.0 && hw.intercept > 0.0) {
            starts.add(doubleArrayOf(safeLn(1.0 / hw.slope), safeLn(hw.intercept / hw.slope)))
        }
        // Lineweaver-Burk linearization: 1/v = 1/Vmax + (Km/Vmax)*(1/[S])
        val lb = linearRegression(
            DoubleArray(x.size) { 1.0 / x[it] },
            DoubleArray(x.size) { i -> if (y[i] > 1e-12) 1.0 / y[i] else Double.NaN }
        )
        if (lb != null && lb.intercept > 0.0 && lb.slope > 0.0) {
            starts.add(doubleArrayOf(safeLn(1.0 / lb.intercept), safeLn(lb.slope / lb.intercept)))
        }
        for (vMult in listOf(1.05, 1.35, 1.9, 3.0)) {
            for (kMult in listOf(0.2, 0.7, 2.0, 6.0)) {
                starts.add(doubleArrayOf(safeLn(vMaxObs * vMult), safeLn(medS * kMult)))
            }
        }

        val best = multiStartMinimize(starts, maxIter = 700) { u ->
            val vMax = safeExp(u[0])
            val km = safeExp(u[1])
            computeRss(x, y) { s -> (vMax * s) / (km + s) }
        } ?: return failedResult(EnzymeModelType.MICHAELIS_MENTEN, "Optimizer did not converge")

        val vMax = safeExp(best[0])
        val km = safeExp(best[1])
        val raw = mapOf("Vmax" to vMax, "Km" to km)
        val preview = "Vmax = ${formatParam(vMax)} ${velUnit.label} · Km = ${formatParam(km)} ${subUnit.label}"
        return buildSuccessResult(EnzymeModelType.MICHAELIS_MENTEN, x, y, raw, preview)
    }

    private fun fitHill(
        x: DoubleArray,
        y: DoubleArray,
        subUnit: SubstrateUnit,
        velUnit: VelocityUnit,
        vMaxSeed: Double?,
        kmSeed: Double?
    ): EnzymeFitResult {
        val vMaxObs = max(y.maxOrNull() ?: 1.0, 1e-9)
        val medS = median(x).coerceAtLeast(1e-9)
        val vBase = vMaxSeed?.takeIf { it > 0.0 && it.isFinite() } ?: (vMaxObs * 1.15)
        val kBase = kmSeed?.takeIf { it > 0.0 && it.isFinite() } ?: medS
        val starts = mutableListOf<DoubleArray>()

        // Hill plot linearization: ln(v/(Vmax-v)) = nH*ln[S] - nH*ln(K0.5)
        val vTrial = vMaxObs * 1.08
        val reg = linearRegression(
            DoubleArray(x.size) { ln(x[it]) },
            DoubleArray(y.size) { i ->
                val f = y[i] / (vTrial - y[i])
                if (f > 1e-6 && f.isFinite()) ln(f) else Double.NaN
            }
        )
        if (reg != null && reg.slope in 0.25..5.8) {
            val k05 = exp((-reg.intercept / reg.slope).coerceIn(-25.0, 25.0))
            starts.add(doubleArrayOf(safeLn(vTrial), safeLn(k05), invBound(reg.slope, 0.2, 6.0)))
        }
        for (nh in listOf(0.6, 1.0, 1.6, 2.5, 3.6, 4.8)) {
            starts.add(doubleArrayOf(safeLn(vBase), safeLn(kBase), invBound(nh, 0.2, 6.0)))
            starts.add(doubleArrayOf(safeLn(vMaxObs * 1.05), safeLn(medS), invBound(nh, 0.2, 6.0)))
        }

        val best = multiStartMinimize(starts, maxIter = 900) { u ->
            val vMax = safeExp(u[0])
            val k05 = safeExp(u[1])
            val nh = mapBound(u[2], 0.2, 6.0)
            val kn = k05.pow(nh)
            computeRss(x, y) { s ->
                val sn = s.pow(nh)
                if (!sn.isFinite() || !kn.isFinite()) {
                    if (s >= k05) vMax else 0.0
                } else {
                    (vMax * sn) / (kn + sn)
                }
            }
        } ?: return failedResult(EnzymeModelType.HILL, "Optimizer did not converge")

        val vMax = safeExp(best[0])
        val k05 = safeExp(best[1])
        val nh = mapBound(best[2], 0.2, 6.0)
        val raw = mapOf("Vmax" to vMax, "K05" to k05, "nH" to nh)
        val preview = "Vmax = ${formatParam(vMax)} ${velUnit.label} · K0.5 = ${formatParam(k05)} ${subUnit.label} · nH = ${formatParam(nh)}"
        return buildSuccessResult(EnzymeModelType.HILL, x, y, raw, preview)
    }

    private fun fitHaldane(
        x: DoubleArray,
        y: DoubleArray,
        subUnit: SubstrateUnit,
        velUnit: VelocityUnit,
        vMaxSeed: Double?,
        kmSeed: Double?
    ): EnzymeFitResult {
        val vMaxObs = max(y.maxOrNull() ?: 1.0, 1e-9)
        val peakIdx = y.indices.maxByOrNull { y[it] } ?: 0
        val sPeak = x[peakIdx].coerceAtLeast(1e-9)
        val maxS = x.maxOrNull()?.coerceAtLeast(1e-9) ?: 1.0
        val vBase = vMaxSeed?.takeIf { it > 0.0 && it.isFinite() } ?: (vMaxObs * 1.5)
        val kBase = kmSeed?.takeIf { it > 0.0 && it.isFinite() } ?: (sPeak * 0.4)

        val starts = mutableListOf<DoubleArray>()
        for (vMult in listOf(1.2, 1.8, 2.8)) {
            for (kFrac in listOf(0.2, 0.6)) {
                for (ksiMult in listOf(0.8, 2.5, 10.0, 50.0)) {
                    starts.add(
                        doubleArrayOf(
                            safeLn(vMaxObs * vMult),
                            safeLn(sPeak * kFrac),
                            safeLn(maxS * ksiMult * 0.5)
                        )
                    )
                }
            }
        }
        starts.add(doubleArrayOf(safeLn(vBase), safeLn(kBase), safeLn(maxS * 20.0)))

        val best = multiStartMinimize(starts, maxIter = 950) { u ->
            val vMax = safeExp(u[0])
            val km = safeExp(u[1])
            val ksi = safeExp(u[2])
            computeRss(x, y) { s ->
                val denom = km + s * (1.0 + s / ksi)
                if (denom <= 0.0 || !denom.isFinite()) Double.NaN else (vMax * s) / denom
            }
        } ?: return failedResult(EnzymeModelType.SUBSTRATE_INHIBITION, "Optimizer did not converge")

        val vMax = safeExp(best[0])
        val km = safeExp(best[1])
        val ksi = safeExp(best[2])
        val sOpt = sqrt(km * ksi)
        val raw = mapOf("Vmax" to vMax, "Km" to km, "Ksi" to ksi, "Sopt" to sOpt)
        val preview = "Vmax = ${formatParam(vMax)} · Km = ${formatParam(km)} · Ksi = ${formatParam(ksi)} ${subUnit.label}"
        return buildSuccessResult(EnzymeModelType.SUBSTRATE_INHIBITION, x, y, raw, preview, sOpt = sOpt)
    }

    private fun buildSuccessResult(
        model: EnzymeModelType,
        x: DoubleArray,
        y: DoubleArray,
        rawParams: Map<String, Double>,
        preview: String,
        sOpt: Double? = null
    ): EnzymeFitResult {
        val n = x.size
        val p = model.paramCount
        val yMean = y.average()
        var rss = 0.0
        var ssTot = 0.0
        val residuals = ArrayList<EnzymeResidualPoint>(n)

        for (i in 0 until n) {
            val pred = evalModel(model, rawParams, x[i])
            if (!pred.isFinite()) return failedResult(model, "Non-finite prediction")
            val r = y[i] - pred
            rss += r * r
            val dt = y[i] - yMean
            ssTot += dt * dt
            residuals.add(EnzymeResidualPoint(x[i], y[i], pred, r))
        }

        val r2 = if (ssTot > 1e-18) 1.0 - (rss / ssTot) else Double.NaN
        val adjR2 = if (r2.isFinite() && n > p + 1) {
            1.0 - (1.0 - r2) * (n - 1).toDouble() / (n - p - 1).toDouble()
        } else Double.NaN
        val rmse = sqrt(rss / n.toDouble())
        val k = p + 1
        val sigmaSq = max(rss / n.toDouble(), 1e-18)
        val aic = n * ln(sigmaSq) + 2.0 * k
        val aicc = if (n > k + 1) aic + (2.0 * k * (k + 1)) / (n - k - 1).toDouble() else aic

        val minS = x.minOrNull() ?: 1e-4
        val maxS = x.maxOrNull() ?: 1.0
        val startS = max(minS * 0.05, maxS * 0.002)
        val endS = maxS * 1.08
        val curve = ArrayList<EnzymeCurvePoint>(CURVE_POINTS)
        for (i in 0 until CURVE_POINTS) {
            val t = i.toDouble() / (CURVE_POINTS - 1).toDouble()
            val sLin = startS + t * (endS - startS)
            val sLog = startS * (endS / startS).pow(t)
            val sPt = 0.35 * sLog + 0.65 * sLin
            val vPt = evalModel(model, rawParams, sPt)
            if (vPt.isFinite()) curve.add(EnzymeCurvePoint(sPt, vPt))
        }

        return EnzymeFitResult(
            model = model,
            succeeded = true,
            rawParams = rawParams,
            primaryPreview = preview,
            rss = rss,
            r2 = r2,
            adjR2 = adjR2,
            rmse = rmse,
            aic = aic,
            aicc = aicc,
            residuals = residuals,
            curvePoints = curve,
            sOpt = sOpt
        )
    }

    private fun failedResult(model: EnzymeModelType, reason: String) =
        EnzymeFitResult(model = model, succeeded = false, failureReason = reason)

    // Zero-dependency Multi-Start Nelder-Mead Simplex Optimizer
    private fun multiStartMinimize(
        starts: List<DoubleArray>,
        maxIter: Int = 750,
        objective: (DoubleArray) -> Double
    ): DoubleArray? {
        var bestVec: DoubleArray? = null
        var bestVal = Double.POSITIVE_INFINITY
        for (start in starts) {
            if (start.any { !it.isFinite() }) continue
            val pass1 = nelderMead(start, initialStep = 0.45, maxIter = maxIter, objective = objective)
            val pass2 = nelderMead(pass1.first, initialStep = 0.08, maxIter = maxIter / 2, objective = objective)
            if (pass2.second.isFinite() && pass2.second < bestVal) {
                bestVal = pass2.second
                bestVec = pass2.first
            }
        }
        return bestVec
    }

    private fun nelderMead(
        start: DoubleArray,
        initialStep: Double,
        maxIter: Int,
        objective: (DoubleArray) -> Double
    ): Pair<DoubleArray, Double> {
        val dim = start.size
        val nVert = dim + 1
        val simplex = Array(nVert) { DoubleArray(dim) }
        val fVals = DoubleArray(nVert)
        simplex[0] = start.copyOf()
        fVals[0] = safeObj(objective, simplex[0])
        for (i in 0 until dim) {
            val v = start.copyOf()
            v[i] += max(abs(v[i]) * 0.25, initialStep)
            simplex[i + 1] = v
            fVals[i + 1] = safeObj(objective, v)
        }

        val order = IntArray(nVert) { it }
        val centroid = DoubleArray(dim)
        val reflected = DoubleArray(dim)
        val expanded = DoubleArray(dim)
        val contracted = DoubleArray(dim)

        repeat(maxIter) {
            sortIndicesByValue(order, fVals)
            val bestIdx = order[0]
            val secondWorstIdx = order[dim - 1]
            val worstIdx = order[dim]
            val fBest = fVals[bestIdx]
            val fSecondWorst = fVals[secondWorstIdx]
            val fWorst = fVals[worstIdx]

            if (fBest.isFinite() && fWorst.isFinite() && abs(fWorst - fBest) <= 1e-12 * (1.0 + abs(fBest))) {
                var spread = 0.0
                for (j in 1 until nVert) {
                    val idx = order[j]
                    for (d in 0 until dim) spread = max(spread, abs(simplex[idx][d] - simplex[bestIdx][d]))
                }
                if (spread < 1e-8) return simplex[bestIdx].copyOf() to fBest
            }

            for (d in 0 until dim) {
                var sum = 0.0
                for (j in 0 until dim) sum += simplex[order[j]][d]
                centroid[d] = sum / dim.toDouble()
            }
            for (d in 0 until dim) reflected[d] = centroid[d] + (centroid[d] - simplex[worstIdx][d])
            val fRefl = safeObj(objective, reflected)

            if (fRefl >= fBest && fRefl < fSecondWorst) {
                System.arraycopy(reflected, 0, simplex[worstIdx], 0, dim)
                fVals[worstIdx] = fRefl
            } else if (fRefl < fBest) {
                for (d in 0 until dim) expanded[d] = centroid[d] + 2.0 * (reflected[d] - centroid[d])
                val fExp = safeObj(objective, expanded)
                if (fExp < fRefl) {
                    System.arraycopy(expanded, 0, simplex[worstIdx], 0, dim)
                    fVals[worstIdx] = fExp
                } else {
                    System.arraycopy(reflected, 0, simplex[worstIdx], 0, dim)
                    fVals[worstIdx] = fRefl
                }
            } else {
                var accepted = false
                if (fRefl < fWorst) {
                    for (d in 0 until dim) contracted[d] = centroid[d] + 0.5 * (reflected[d] - centroid[d])
                    val fContr = safeObj(objective, contracted)
                    if (fContr <= fRefl) {
                        System.arraycopy(contracted, 0, simplex[worstIdx], 0, dim)
                        fVals[worstIdx] = fContr
                        accepted = true
                    }
                } else {
                    for (d in 0 until dim) contracted[d] = centroid[d] + 0.5 * (simplex[worstIdx][d] - centroid[d])
                    val fContr = safeObj(objective, contracted)
                    if (fContr < fWorst) {
                        System.arraycopy(contracted, 0, simplex[worstIdx], 0, dim)
                        fVals[worstIdx] = fContr
                        accepted = true
                    }
                }
                if (!accepted) {
                    for (j in 1 until nVert) {
                        val idx = order[j]
                        for (d in 0 until dim) {
                            simplex[idx][d] = simplex[bestIdx][d] + 0.5 * (simplex[idx][d] - simplex[bestIdx][d])
                        }
                        fVals[idx] = safeObj(objective, simplex[idx])
                    }
                }
            }
        }
        sortIndicesByValue(order, fVals)
        return simplex[order[0]].copyOf() to fVals[order[0]]
    }

    private fun sortIndicesByValue(order: IntArray, values: DoubleArray) {
        for (i in 1 until order.size) {
            val key = order[i]
            val keyVal = values[key]
            var j = i - 1
            while (j >= 0 && values[order[j]] > keyVal) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = key
        }
    }

    private fun safeObj(objective: (DoubleArray) -> Double, v: DoubleArray): Double {
        if (v.any { !it.isFinite() }) return Double.POSITIVE_INFINITY
        val valRes = objective(v)
        return if (valRes.isFinite() && valRes >= 0.0) valRes else Double.POSITIVE_INFINITY
    }

    private inline fun computeRss(x: DoubleArray, y: DoubleArray, predict: (Double) -> Double): Double {
        var rss = 0.0
        for (i in x.indices) {
            val pred = predict(x[i])
            if (!pred.isFinite()) return Double.POSITIVE_INFINITY
            val diff = y[i] - pred
            rss += diff * diff
        }
        return if (rss.isFinite()) rss else Double.POSITIVE_INFINITY
    }

    private data class LinearReg(val slope: Double, val intercept: Double)

    private fun linearRegression(x: DoubleArray, y: DoubleArray): LinearReg? {
        var count = 0
        var sx = 0.0
        var sy = 0.0
        for (i in x.indices) {
            if (x[i].isFinite() && y[i].isFinite()) {
                sx += x[i]
                sy += y[i]
                count++
            }
        }
        if (count < 2) return null
        val mx = sx / count
        val my = sy / count
        var num = 0.0
        var den = 0.0
        for (i in x.indices) {
            if (x[i].isFinite() && y[i].isFinite()) {
                val dx = x[i] - mx
                num += dx * (y[i] - my)
                den += dx * dx
            }
        }
        if (den <= 1e-18) return null
        val slope = num / den
        val intercept = my - slope * mx
        return if (slope.isFinite() && intercept.isFinite()) LinearReg(slope, intercept) else null
    }

    private fun median(values: DoubleArray): Double {
        val sorted = values.sortedArray()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) 0.5 * (sorted[mid - 1] + sorted[mid]) else sorted[mid]
    }

    private fun safeLn(v: Double): Double = ln(v.coerceAtLeast(1e-15)).coerceIn(LOG_MIN, LOG_MAX)
    private fun safeExp(u: Double): Double = exp(u.coerceIn(LOG_MIN, LOG_MAX))

    private fun mapBound(u: Double, minVal: Double, maxVal: Double): Double {
        val sig = 1.0 / (1.0 + exp(-u.coerceIn(-20.0, 20.0)))
        return minVal + (maxVal - minVal) * sig
    }

    private fun invBound(value: Double, minVal: Double, maxVal: Double): Double {
        val t = ((value - minVal) / (maxVal - minVal)).coerceIn(1e-4, 1.0 - 1e-4)
        return ln(t / (1.0 - t))
    }

    fun formatParam(v: Double): String {
        if (!v.isFinite()) return "—"
        val a = abs(v)
        return when {
            a == 0.0 -> "0"
            a >= 10000.0 || a < 0.001 -> formatScientific(v)
            a >= 100.0 -> trimZeros(String.format(Locale.US, "%.1f", v))
            a >= 1.0 -> trimZeros(String.format(Locale.US, "%.3f", v))
            else -> trimZeros(String.format(Locale.US, "%.4f", v))
        }
    }

    fun formatScientific(v: Double): String =
        if (!v.isFinite()) "—" else String.format(Locale.US, "%.2e", v)

    private fun trimZeros(s: String): String =
        if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s

    fun buildSummaryBadge(best: EnzymeFitResult, subUnit: SubstrateUnit, velUnit: VelocityUnit): String {
        val vMax = best.rawParams["Vmax"]?.let { formatParam(it) } ?: "—"
        val kStr = when (best.model) {
            EnzymeModelType.HILL -> best.rawParams["K05"]?.let { "K0.5 ${formatParam(it)} ${subUnit.label}" } ?: ""
            else -> best.rawParams["Km"]?.let { "Km ${formatParam(it)} ${subUnit.label}" } ?: ""
        }
        return "${best.model.shortName} · $kStr · Vmax $vMax ${velUnit.label}"
    }
}
