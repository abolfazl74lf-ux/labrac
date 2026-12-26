package com.example.ui.calculators.isotherms

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

enum class IsothermModelType(
    val displayName: String,
    val shortName: String,
    val categoryTag: String,
    val paramCount: Int,
    val equationLabel: String
) {
    LANGMUIR(
        displayName = "Langmuir",
        shortName = "Langmuir",
        categoryTag = "Monolayer",
        paramCount = 2,
        equationLabel = "qe = qmax·KL·Ce / (1 + KL·Ce)"
    ),
    FREUNDLICH(
        displayName = "Freundlich",
        shortName = "Freundlich",
        categoryTag = "Heterogeneous",
        paramCount = 2,
        equationLabel = "qe = KF·Ce^(1/nF)"
    ),
    TEMKIN(
        displayName = "Temkin",
        shortName = "Temkin",
        categoryTag = "Energetic",
        paramCount = 2,
        equationLabel = "qe = (R·T / bT)·ln(AT·Ce)"
    ),
    DUBININ_RADUSHKEVICH(
        displayName = "Dubinin–Radushkevich",
        shortName = "D–R",
        categoryTag = "Energetic",
        paramCount = 2,
        equationLabel = "qe = qs·exp(−βDR·ε²)"
    ),
    SIPS(
        displayName = "Sips (Langmuir–Freundlich)",
        shortName = "Sips",
        categoryTag = "3-Param Hybrid",
        paramCount = 3,
        equationLabel = "qe = qmax·(KS·Ce)^nS / (1 + (KS·Ce)^nS)"
    ),
    REDLICH_PETERSON(
        displayName = "Redlich–Peterson",
        shortName = "Redlich–Peterson",
        categoryTag = "3-Param Hybrid",
        paramCount = 3,
        equationLabel = "qe = KRP·Ce / (1 + aRP·Ce^g)"
    ),
    TOTH(
        displayName = "Toth",
        shortName = "Toth",
        categoryTag = "3-Param Hybrid",
        paramCount = 3,
        equationLabel = "qe = qmax·KT·Ce / [1 + (KT·Ce)^nT]^(1/nT)"
    ),
    JOVANOVIC(
        displayName = "Jovanovic",
        shortName = "Jovanovic",
        categoryTag = "Monolayer",
        paramCount = 2,
        equationLabel = "qe = qmax·(1 − exp(−KJ·Ce))"
    )
}

enum class IsothermFitSortBy(val label: String) {
    AICC("AICc (Best)"),
    AIC("AIC"),
    R2("R²"),
    RMSE("RMSE"),
    CHI_SQ("χ²")
}

data class IsothermCurvePoint(
    val ce: Double,
    val qe: Double
)

data class IsothermResidualPoint(
    val ce: Double,
    val qeObserved: Double,
    val qePredicted: Double,
    val residual: Double
)

data class IsothermParam(
    val symbol: String,
    val label: String,
    val value: Double,
    val unit: String,
    val formattedValue: String
)

data class IsothermFitResult(
    val model: IsothermModelType,
    val succeeded: Boolean,
    val failureReason: String? = null,
    val params: List<IsothermParam> = emptyList(),
    val rawParams: Map<String, Double> = emptyMap(),
    val primaryPreview: String = "",
    val rss: Double = Double.POSITIVE_INFINITY,
    val r2: Double = Double.NaN,
    val adjR2: Double = Double.NaN,
    val rmse: Double = Double.POSITIVE_INFINITY,
    val chiSq: Double = Double.POSITIVE_INFINITY,
    val aic: Double = Double.POSITIVE_INFINITY,
    val aicc: Double = Double.POSITIVE_INFINITY,
    val deltaAicc: Double = Double.POSITIVE_INFINITY,
    val akaikeWeightPct: Double = 0.0,
    val residuals: List<IsothermResidualPoint> = emptyList(),
    val curvePoints: List<IsothermCurvePoint> = emptyList(),
    val derivedNote: String? = null,
    val drExactMolarUnits: Boolean = false,
    val drEnergyKjMol: Double? = null,
    val headlineCapacity: Double? = null,
    val headlineCapacitySymbol: String? = null
)

data class IsothermFitSuite(
    val dataSignature: String,
    val nPoints: Int,
    val temperatureK: Double,
    val concUnit: IsothermConcUnit,
    val capacityUnit: IsothermCapacityUnit,
    val molarMassGmol: Double?,
    val results: List<IsothermFitResult>,
    val bestModel: IsothermFitResult?,
    val drExactMolarUnits: Boolean,
    val errorMessage: String? = null
)

object AdsorptionIsothermEngine {

    const val GAS_CONSTANT_J_MOL_K = 8.3144626
    const val GAS_CONSTANT_KJ_MOL_K = 8.3144626e-3
    private const val CURVE_SAMPLE_COUNT = 120
    private const val LOG_MIN = -35.0
    private const val LOG_MAX = 35.0

    fun buildDataSignature(exp: IsothermExperiment): String {
        val sb = StringBuilder()
        sb.append(exp.id).append('|')
        sb.append(exp.inputMode).append('|')
        sb.append(exp.volumeText).append('|').append(exp.volumeUnit).append('|')
        sb.append(exp.massText).append('|').append(exp.massUnit).append('|')
        sb.append(exp.concUnit).append('|').append(exp.capacityUnit).append('|')
        sb.append(exp.tempText).append('|').append(exp.tempUnit).append('|')
        sb.append(exp.molarMassText).append('|')
        exp.rows.forEach { r ->
            sb.append(r.c0Text).append(',').append(r.ceText).append(',').append(r.qeText).append(';')
        }
        return sb.toString()
    }

    fun concBindingUnit(concUnit: IsothermConcUnit): String = when (concUnit) {
        IsothermConcUnit.MG_L -> "L/mg"
        IsothermConcUnit.MMOL_L -> "L/mmol"
        IsothermConcUnit.MOL_L -> "L/mol"
    }

    fun fitAllModels(exp: IsothermExperiment): IsothermFitSuite {
        val sig = buildDataSignature(exp)
        val concUnit = exp.concUnitEnum()
        val capUnit = exp.capacityUnitEnum()
        val rawTemp = IsothermMath.parseDouble(exp.tempText) ?: 25.0
        val tempK = exp.tempUnitEnum().toKelvin(rawTemp).coerceIn(1.0, 2000.0)
        val mw = IsothermMath.parseDouble(exp.molarMassText)?.takeIf { it > 0.0 }
        val validPoints = IsothermMath.computeSortedPoints(exp).filter { it.ce > 0.0 && it.qe >= 0.0 }

        if (validPoints.size < 4) {
            return IsothermFitSuite(
                dataSignature = sig,
                nPoints = validPoints.size,
                temperatureK = tempK,
                concUnit = concUnit,
                capacityUnit = capUnit,
                molarMassGmol = mw,
                results = emptyList(),
                bestModel = null,
                drExactMolarUnits = concUnit != IsothermConcUnit.MG_L || mw != null,
                errorMessage = "Enter at least 4 valid equilibrium points with Ce > 0 to fit all 8 isotherm models (currently ${validPoints.size})."
            )
        }

        val ceArr = DoubleArray(validPoints.size) { validPoints[it].ce }
        val qeArr = DoubleArray(validPoints.size) { validPoints[it].qe }

        return fitAllModelsFromArrays(
            dataSignature = sig,
            ce = ceArr,
            qe = qeArr,
            temperatureK = tempK,
            concUnit = concUnit,
            capacityUnit = capUnit,
            molarMassGmol = mw
        )
    }

    fun fitAllModelsFromArrays(
        dataSignature: String,
        ce: DoubleArray,
        qe: DoubleArray,
        temperatureK: Double,
        concUnit: IsothermConcUnit,
        capacityUnit: IsothermCapacityUnit,
        molarMassGmol: Double?
    ): IsothermFitSuite {
        require(ce.size == qe.size) { "Ce and qe arrays must have equal length" }
        val validIndices = ce.indices.filter {
            ce[it].isFinite() && ce[it] > 0.0 && qe[it].isFinite() && qe[it] >= 0.0
        }.sortedBy { ce[it] }

        val n = validIndices.size
        val drExact = concUnit != IsothermConcUnit.MG_L || (molarMassGmol != null && molarMassGmol > 0.0)
        if (n < 4) {
            return IsothermFitSuite(
                dataSignature = dataSignature,
                nPoints = n,
                temperatureK = temperatureK,
                concUnit = concUnit,
                capacityUnit = capacityUnit,
                molarMassGmol = molarMassGmol,
                results = emptyList(),
                bestModel = null,
                drExactMolarUnits = drExact,
                errorMessage = "At least 4 valid points with Ce > 0 are required for non-linear fitting."
            )
        }

        val x = DoubleArray(n) { ce[validIndices[it]] }
        val y = DoubleArray(n) { qe[validIndices[it]] }
        val tempK = temperatureK.coerceIn(1.0, 2000.0)

        val langmuir = fitLangmuir(x, y, concUnit, capacityUnit)
        val qMaxL = langmuir.rawParams["qmax"]
        val kLL = langmuir.rawParams["KL"]

        val freundlich = fitFreundlich(x, y, concUnit, capacityUnit)
        val temkin = fitTemkin(x, y, tempK, concUnit, capacityUnit)
        val dr = fitDubininRadushkevich(x, y, tempK, concUnit, capacityUnit, molarMassGmol, drExact)
        val sips = fitSips(x, y, concUnit, capacityUnit, qMaxL, kLL)
        val rp = fitRedlichPeterson(x, y, concUnit, capacityUnit, qMaxL, kLL, freundlich.rawParams["KF"], freundlich.rawParams["nF"])
        val toth = fitToth(x, y, concUnit, capacityUnit, qMaxL, kLL)
        val jovanovic = fitJovanovic(x, y, concUnit, capacityUnit, qMaxL, kLL)

        val rawList = listOf(langmuir, freundlich, temkin, dr, sips, rp, toth, jovanovic)
        val minAicc = rawList.filter { it.succeeded && it.aicc.isFinite() }.minOfOrNull { it.aicc }

        val weightDenom = if (minAicc != null) {
            rawList.filter { it.succeeded && it.aicc.isFinite() }.sumOf {
                val delta = (it.aicc - minAicc).coerceAtLeast(0.0)
                if (delta > 700.0) 0.0 else exp(-0.5 * delta)
            }
        } else 0.0

        val weighted = rawList.map { res ->
            if (!res.succeeded || minAicc == null || !res.aicc.isFinite()) {
                res
            } else {
                val delta = (res.aicc - minAicc).coerceAtLeast(0.0)
                val wPct = if (weightDenom > 0.0 && delta <= 700.0) {
                    (exp(-0.5 * delta) / weightDenom) * 100.0
                } else 0.0
                res.copy(deltaAicc = delta, akaikeWeightPct = wPct)
            }
        }.sortedWith(
            compareBy<IsothermFitResult> { if (it.succeeded) 0 else 1 }
                .thenBy { if (it.aicc.isFinite()) it.aicc else Double.POSITIVE_INFINITY }
                .thenBy { if (it.rss.isFinite()) it.rss else Double.POSITIVE_INFINITY }
        )

        return IsothermFitSuite(
            dataSignature = dataSignature,
            nPoints = n,
            temperatureK = tempK,
            concUnit = concUnit,
            capacityUnit = capacityUnit,
            molarMassGmol = molarMassGmol,
            results = weighted,
            bestModel = weighted.firstOrNull { it.succeeded },
            drExactMolarUnits = drExact
        )
    }

    fun sortResults(results: List<IsothermFitResult>, sortBy: IsothermFitSortBy): List<IsothermFitResult> {
        return results.sortedWith(
            compareBy<IsothermFitResult> { if (it.succeeded) 0 else 1 }
                .thenComparator { a, b ->
                    when (sortBy) {
                        IsothermFitSortBy.AICC -> compareAscFinite(a.aicc, b.aicc)
                        IsothermFitSortBy.AIC -> compareAscFinite(a.aic, b.aic)
                        IsothermFitSortBy.R2 -> compareDescFinite(a.r2, b.r2)
                        IsothermFitSortBy.RMSE -> compareAscFinite(a.rmse, b.rmse)
                        IsothermFitSortBy.CHI_SQ -> compareAscFinite(a.chiSq, b.chiSq)
                    }
                }
        )
    }

    private fun compareAscFinite(a: Double, b: Double): Int {
        val fa = if (a.isFinite()) a else Double.POSITIVE_INFINITY
        val fb = if (b.isFinite()) b else Double.POSITIVE_INFINITY
        return fa.compareTo(fb)
    }

    private fun compareDescFinite(a: Double, b: Double): Int {
        val fa = if (a.isFinite()) a else Double.NEGATIVE_INFINITY
        val fb = if (b.isFinite()) b else Double.NEGATIVE_INFINITY
        return fb.compareTo(fa)
    }

    fun evalModel(
        model: IsothermModelType,
        rawParams: Map<String, Double>,
        ce: Double,
        temperatureK: Double,
        concUnit: IsothermConcUnit,
        molarMassGmol: Double?
    ): Double {
        if (!ce.isFinite() || ce <= 0.0) return Double.NaN
        return when (model) {
            IsothermModelType.LANGMUIR -> {
                val qmax = rawParams["qmax"] ?: return Double.NaN
                val kl = rawParams["KL"] ?: return Double.NaN
                (qmax * kl * ce) / (1.0 + kl * ce)
            }
            IsothermModelType.FREUNDLICH -> {
                val kf = rawParams["KF"] ?: return Double.NaN
                val nf = rawParams["nF"] ?: return Double.NaN
                if (nf <= 0.0) return Double.NaN
                kf * ce.pow(1.0 / nf)
            }
            IsothermModelType.TEMKIN -> {
                val at = rawParams["AT"] ?: return Double.NaN
                val bt = rawParams["bT"] ?: return Double.NaN
                if (at <= 0.0 || bt <= 0.0) return Double.NaN
                val prod = at * ce
                if (prod <= 0.0) return Double.NaN
                (GAS_CONSTANT_J_MOL_K * temperatureK / bt) * ln(prod)
            }
            IsothermModelType.DUBININ_RADUSHKEVICH -> {
                val qs = rawParams["qs"] ?: return Double.NaN
                val beta = rawParams["betaDR"] ?: return Double.NaN
                val ceMolL = toMolarConcentration(ce, concUnit, molarMassGmol)
                val eps = GAS_CONSTANT_KJ_MOL_K * temperatureK * ln(1.0 + 1.0 / ceMolL)
                val arg = (-beta * eps * eps).coerceIn(-700.0, 50.0)
                qs * exp(arg)
            }
            IsothermModelType.SIPS -> {
                val qmax = rawParams["qmax"] ?: return Double.NaN
                val ks = rawParams["KS"] ?: return Double.NaN
                val ns = rawParams["nS"] ?: return Double.NaN
                val term = (ks * ce).pow(ns)
                if (!term.isFinite()) return qmax
                (qmax * term) / (1.0 + term)
            }
            IsothermModelType.REDLICH_PETERSON -> {
                val krp = rawParams["KRP"] ?: return Double.NaN
                val arp = rawParams["aRP"] ?: return Double.NaN
                val g = rawParams["g"] ?: return Double.NaN
                val denom = 1.0 + arp * ce.pow(g)
                if (denom <= 0.0 || !denom.isFinite()) return Double.NaN
                (krp * ce) / denom
            }
            IsothermModelType.TOTH -> {
                val qmax = rawParams["qmax"] ?: return Double.NaN
                val kt = rawParams["KT"] ?: return Double.NaN
                val nt = rawParams["nT"] ?: return Double.NaN
                if (nt <= 0.0) return Double.NaN
                val kc = kt * ce
                val inner = 1.0 + kc.pow(nt)
                if (!inner.isFinite() || inner <= 0.0) return qmax
                (qmax * kc) / inner.pow(1.0 / nt)
            }
            IsothermModelType.JOVANOVIC -> {
                val qmax = rawParams["qmax"] ?: return Double.NaN
                val kj = rawParams["KJ"] ?: return Double.NaN
                qmax * (1.0 - exp((-kj * ce).coerceIn(-700.0, 50.0)))
            }
        }
    }

    private fun toMolarConcentration(
        ce: Double,
        concUnit: IsothermConcUnit,
        molarMassGmol: Double?
    ): Double = when (concUnit) {
        IsothermConcUnit.MOL_L -> ce
        IsothermConcUnit.MMOL_L -> ce / 1000.0
        IsothermConcUnit.MG_L -> {
            val mw = molarMassGmol?.takeIf { it > 0.0 }
            if (mw != null) ce / (1000.0 * mw) else ce / 1000.0
        }
    }

    // -------------------------------------------------------------------------
    // 1. Langmuir: qe = qmax * KL * Ce / (1 + KL * Ce)
    // -------------------------------------------------------------------------
    private fun fitLangmuir(
        x: DoubleArray,
        y: DoubleArray,
        concUnit: IsothermConcUnit,
        capUnit: IsothermCapacityUnit
    ): IsothermFitResult {
        val qMaxObs = max(y.maxOrNull() ?: 1.0, 1e-6)
        val medCe = median(x).coerceAtLeast(1e-9)
        val starts = mutableListOf<DoubleArray>()

        // Hanes-Woolf linearization: Ce/qe = 1/(qmax*KL) + (1/qmax)*Ce
        val hw = linearRegression(x, DoubleArray(x.size) { i -> if (y[i] > 1e-12) x[i] / y[i] else Double.NaN })
        if (hw != null && hw.slope > 0.0 && hw.intercept > 0.0) {
            val q0 = 1.0 / hw.slope
            val k0 = hw.slope / hw.intercept
            if (q0.isFinite() && k0.isFinite() && q0 > 0.0 && k0 > 0.0) {
                starts.add(doubleArrayOf(safeLn(q0), safeLn(k0)))
            }
        }
        // Lineweaver-Burk linearization: 1/qe = 1/qmax + 1/(qmax*KL) * (1/Ce)
        val lb = linearRegression(
            DoubleArray(x.size) { 1.0 / x[it] },
            DoubleArray(x.size) { i -> if (y[i] > 1e-12) 1.0 / y[i] else Double.NaN }
        )
        if (lb != null && lb.intercept > 0.0 && lb.slope > 0.0) {
            val q0 = 1.0 / lb.intercept
            val k0 = lb.intercept / lb.slope
            if (q0.isFinite() && k0.isFinite() && q0 > 0.0 && k0 > 0.0) {
                starts.add(doubleArrayOf(safeLn(q0), safeLn(k0)))
            }
        }
        for (qMult in listOf(1.1, 1.4, 2.0, 3.2)) {
            for (kMult in listOf(0.15, 0.7, 2.5, 8.0)) {
                starts.add(doubleArrayOf(safeLn(qMaxObs * qMult), safeLn(kMult / medCe)))
            }
        }

        val best = multiStartMinimize(starts, maxIter = 700) { u ->
            val qmax = safeExp(u[0])
            val kl = safeExp(u[1])
            computeRss(x, y) { ce -> (qmax * kl * ce) / (1.0 + kl * ce) }
        } ?: return failedResult(IsothermModelType.LANGMUIR, "Optimizer did not converge")

        val qmax = safeExp(best[0])
        val kl = safeExp(best[1])
        val kUnit = concBindingUnit(concUnit)
        val params = listOf(
            IsothermParam("qmax", "Max Monolayer Capacity", qmax, capUnit.label, formatParam(qmax)),
            IsothermParam("KL", "Langmuir Affinity Constant", kl, kUnit, formatParam(kl))
        )
        val raw = mapOf("qmax" to qmax, "KL" to kl)
        val preview = "qmax = ${formatParam(qmax)} ${capUnit.label} · KL = ${formatParam(kl)} $kUnit"
        return buildSuccessResult(
            model = IsothermModelType.LANGMUIR,
            x = x,
            y = y,
            params = params,
            rawParams = raw,
            preview = preview,
            temperatureK = 298.15,
            concUnit = concUnit,
            molarMassGmol = null,
            headlineCapacity = qmax,
            headlineCapacitySymbol = "qmax"
        )
    }

    // -------------------------------------------------------------------------
    // 2. Freundlich: qe = KF * Ce^(1/nF)
    // -------------------------------------------------------------------------
    private fun fitFreundlich(
        x: DoubleArray,
        y: DoubleArray,
        concUnit: IsothermConcUnit,
        capUnit: IsothermCapacityUnit
    ): IsothermFitResult {
        val starts = mutableListOf<DoubleArray>()
        val reg = linearRegression(
            DoubleArray(x.size) { ln(x[it]) },
            DoubleArray(x.size) { i -> if (y[i] > 1e-12) ln(y[i]) else Double.NaN }
        )
        if (reg != null && reg.slope > 0.02 && reg.slope < 10.0) {
            val kf0 = exp(reg.intercept.coerceIn(-25.0, 25.0))
            val invN0 = reg.slope.coerceIn(0.05, 5.0)
            starts.add(doubleArrayOf(safeLn(kf0), safeLn(invN0)))
            starts.add(doubleArrayOf(safeLn(kf0 * 1.15), safeLn((invN0 * 0.85).coerceIn(0.05, 5.0))))
            starts.add(doubleArrayOf(safeLn(kf0 * 0.85), safeLn((invN0 * 1.15).coerceIn(0.05, 5.0))))
        }
        val medCe = median(x).coerceAtLeast(1e-9)
        val medQe = median(y).coerceAtLeast(1e-9)
        for (invN in listOf(0.25, 0.45, 0.65, 0.85)) {
            val kfGuess = medQe / medCe.pow(invN)
            if (kfGuess.isFinite() && kfGuess > 0.0) {
                starts.add(doubleArrayOf(safeLn(kfGuess), safeLn(invN)))
            }
        }

        val best = multiStartMinimize(starts, maxIter = 700) { u ->
            val kf = safeExp(u[0])
            val invN = u[1].let { safeExp(it.coerceIn(ln(0.02), ln(5.0))) }
            computeRss(x, y) { ce -> kf * ce.pow(invN) }
        } ?: return failedResult(IsothermModelType.FREUNDLICH, "Optimizer did not converge")

        val kf = safeExp(best[0])
        val invN = safeExp(best[1].coerceIn(ln(0.02), ln(5.0)))
        val nF = 1.0 / invN
        val kfUnit = "${capUnit.label}·(${concBindingUnit(concUnit)})^(1/nF)"
        val params = listOf(
            IsothermParam("KF", "Freundlich Constant", kf, kfUnit, formatParam(kf)),
            IsothermParam("nF", "Freundlich Exponent", nF, "—", formatParam(nF)),
            IsothermParam("1/nF", "Heterogeneity Factor", invN, "—", formatParam(invN))
        )
        val raw = mapOf("KF" to kf, "nF" to nF, "invNF" to invN)
        val preview = "KF = ${formatParam(kf)} · nF = ${formatParam(nF)} (1/nF = ${formatParam(invN)})"
        return buildSuccessResult(
            model = IsothermModelType.FREUNDLICH,
            x = x,
            y = y,
            params = params,
            rawParams = raw,
            preview = preview,
            temperatureK = 298.15,
            concUnit = concUnit,
            molarMassGmol = null
        )
    }

    // -------------------------------------------------------------------------
    // 3. Temkin: qe = (R*T / bT) * ln(AT * Ce)
    // -------------------------------------------------------------------------
    private fun fitTemkin(
        x: DoubleArray,
        y: DoubleArray,
        tempK: Double,
        concUnit: IsothermConcUnit,
        capUnit: IsothermCapacityUnit
    ): IsothermFitResult {
        val rt = GAS_CONSTANT_J_MOL_K * tempK
        val starts = mutableListOf<DoubleArray>()
        val reg = linearRegression(DoubleArray(x.size) { ln(x[it]) }, y)
        if (reg != null && reg.slope > 1e-9) {
            val bt0 = rt / reg.slope
            val lnAt0 = (reg.intercept / reg.slope).coerceIn(-25.0, 25.0)
            starts.add(doubleArrayOf(lnAt0, safeLn(bt0)))
            starts.add(doubleArrayOf(lnAt0 + 0.5, safeLn(bt0 * 0.9)))
            starts.add(doubleArrayOf(lnAt0 - 0.5, safeLn(bt0 * 1.1)))
        }
        val minCe = x.minOrNull()?.coerceAtLeast(1e-9) ?: 1.0
        val maxQe = max(y.maxOrNull() ?: 1.0, 1e-6)
        for (aMult in listOf(0.5, 1.5, 5.0, 20.0)) {
            val bGuess = (rt * 3.0) / maxQe
            starts.add(doubleArrayOf(safeLn(aMult / minCe), safeLn(bGuess)))
        }

        val best = multiStartMinimize(starts, maxIter = 700) { u ->
            val at = safeExp(u[0])
            val bt = safeExp(u[1])
            val coef = rt / bt
            computeRss(x, y) { ce ->
                val prod = at * ce
                if (prod <= 0.0 || !prod.isFinite()) Double.NaN else coef * ln(prod)
            }
        } ?: return failedResult(IsothermModelType.TEMKIN, "Optimizer did not converge")

        val at = safeExp(best[0])
        val bt = safeExp(best[1])
        val bFactor = rt / bt
        val atUnit = concBindingUnit(concUnit)
        val params = listOf(
            IsothermParam("AT", "Temkin Binding Constant", at, atUnit, formatParam(at)),
            IsothermParam("bT", "Heat of Sorption Constant", bt, "J/mol", formatParam(bt)),
            IsothermParam("BT", "RT / bT Slope Factor", bFactor, capUnit.label, formatParam(bFactor))
        )
        val raw = mapOf("AT" to at, "bT" to bt, "BT" to bFactor)
        val preview = "AT = ${formatParam(at)} $atUnit · bT = ${formatParam(bt)} J/mol"
        return buildSuccessResult(
            model = IsothermModelType.TEMKIN,
            x = x,
            y = y,
            params = params,
            rawParams = raw,
            preview = preview,
            temperatureK = tempK,
            concUnit = concUnit,
            molarMassGmol = null
        )
    }

    // -------------------------------------------------------------------------
    // 4. Dubinin-Radushkevich: qe = qs * exp(-betaDR * eps^2)
    //    eps = R_kJ * T * ln(1 + 1 / Ce_mol_L)
    // -------------------------------------------------------------------------
    private fun fitDubininRadushkevich(
        x: DoubleArray,
        y: DoubleArray,
        tempK: Double,
        concUnit: IsothermConcUnit,
        capUnit: IsothermCapacityUnit,
        molarMassGmol: Double?,
        exactMolar: Boolean
    ): IsothermFitResult {
        val epsSq = DoubleArray(x.size) { i ->
            val ceMolL = toMolarConcentration(x[i], concUnit, molarMassGmol)
            val eps = GAS_CONSTANT_KJ_MOL_K * tempK * ln(1.0 + 1.0 / ceMolL)
            eps * eps
        }

        val starts = mutableListOf<DoubleArray>()
        val reg = linearRegression(
            epsSq,
            DoubleArray(y.size) { i -> if (y[i] > 1e-12) ln(y[i]) else Double.NaN }
        )
        if (reg != null && reg.slope < -1e-12) {
            val qs0 = exp(reg.intercept.coerceIn(-25.0, 25.0))
            val beta0 = (-reg.slope).coerceIn(1e-10, 100.0)
            starts.add(doubleArrayOf(safeLn(qs0), safeLn(beta0)))
            starts.add(doubleArrayOf(safeLn(qs0 * 1.2), safeLn(beta0 * 0.7)))
            starts.add(doubleArrayOf(safeLn(qs0 * 0.9), safeLn(beta0 * 1.4)))
        }

        val qMaxObs = max(y.maxOrNull() ?: 1.0, 1e-6)
        val medEpsSq = median(epsSq).coerceAtLeast(1e-6)
        for (qMult in listOf(1.1, 1.5, 2.5)) {
            for (bFactor in listOf(0.25, 0.8, 2.0, 5.0)) {
                val betaGuess = (bFactor / medEpsSq).coerceIn(1e-10, 100.0)
                starts.add(doubleArrayOf(safeLn(qMaxObs * qMult), safeLn(betaGuess)))
            }
        }

        val best = multiStartMinimize(starts, maxIter = 750) { u ->
            val qs = safeExp(u[0])
            val beta = safeExp(u[1].coerceIn(ln(1e-12), ln(1e4)))
            var rss = 0.0
            for (i in y.indices) {
                val pred = qs * exp((-beta * epsSq[i]).coerceIn(-700.0, 50.0))
                if (!pred.isFinite()) return@multiStartMinimize Double.POSITIVE_INFINITY
                val diff = y[i] - pred
                rss += diff * diff
            }
            rss
        } ?: return failedResult(IsothermModelType.DUBININ_RADUSHKEVICH, "Optimizer did not converge")

        val qs = safeExp(best[0])
        val beta = safeExp(best[1].coerceIn(ln(1e-12), ln(1e4)))
        val eDr = if (beta > 0.0) 1.0 / sqrt(2.0 * beta) else Double.NaN
        val params = mutableListOf(
            IsothermParam("qs", "Theoretical Saturation Capacity", qs, capUnit.label, formatParam(qs)),
            IsothermParam(
                "βDR",
                "Activity Coefficient",
                beta,
                if (exactMolar) "mol²/kJ²" else "approx.",
                formatScientific(beta)
            )
        )
        if (exactMolar && eDr.isFinite()) {
            params.add(IsothermParam("E_DR", "Mean Free Energy", eDr, "kJ/mol", formatParam(eDr)))
        }
        val raw = buildMap {
            put("qs", qs)
            put("betaDR", beta)
            if (exactMolar && eDr.isFinite()) put("E_DR", eDr)
        }
        val note = if (exactMolar) {
            null
        } else {
            "Enter adsorbate Mw on the Data tab to compute exact E_DR in kJ/mol."
        }
        val preview = if (exactMolar && eDr.isFinite()) {
            "qs = ${formatParam(qs)} ${capUnit.label} · E_DR = ${formatParam(eDr)} kJ/mol"
        } else {
            "qs = ${formatParam(qs)} ${capUnit.label} · βDR = ${formatScientific(beta)} (set Mw for E_DR)"
        }
        return buildSuccessResult(
            model = IsothermModelType.DUBININ_RADUSHKEVICH,
            x = x,
            y = y,
            params = params,
            rawParams = raw,
            preview = preview,
            temperatureK = tempK,
            concUnit = concUnit,
            molarMassGmol = molarMassGmol,
            derivedNote = note,
            drExactMolarUnits = exactMolar,
            drEnergyKjMol = if (exactMolar && eDr.isFinite()) eDr else null,
            headlineCapacity = qs,
            headlineCapacitySymbol = "qs"
        )
    }

    // -------------------------------------------------------------------------
    // 5. Sips (Langmuir-Freundlich): qe = qmax * (KS * Ce)^nS / (1 + (KS * Ce)^nS)
    //    nS in [0.1, 4.0]
    // -------------------------------------------------------------------------
    private fun fitSips(
        x: DoubleArray,
        y: DoubleArray,
        concUnit: IsothermConcUnit,
        capUnit: IsothermCapacityUnit,
        qMaxSeed: Double?,
        kSeed: Double?
    ): IsothermFitResult {
        val qMaxObs = max(y.maxOrNull() ?: 1.0, 1e-6)
        val medCe = median(x).coerceAtLeast(1e-9)
        val qBase = qMaxSeed?.takeIf { it > 0.0 && it.isFinite() } ?: (qMaxObs * 1.4)
        val kBase = kSeed?.takeIf { it > 0.0 && it.isFinite() } ?: (1.0 / medCe)

        val starts = mutableListOf<DoubleArray>()
        for (ns in listOf(1.0, 0.7, 0.45, 1.35, 1.9, 2.7)) {
            starts.add(doubleArrayOf(safeLn(qBase), safeLn(kBase), invBound(ns, 0.1, 4.0)))
        }
        for (qMult in listOf(1.15, 2.0)) {
            for (kMult in listOf(0.25, 1.5)) {
                starts.add(doubleArrayOf(safeLn(qMaxObs * qMult), safeLn(kMult / medCe), invBound(0.85, 0.1, 4.0)))
            }
        }

        val best = multiStartMinimize(starts, maxIter = 900) { u ->
            val qmax = safeExp(u[0])
            val ks = safeExp(u[1])
            val ns = mapBound(u[2], 0.1, 4.0)
            computeRss(x, y) { ce ->
                val kc = ks * ce
                if (kc <= 0.0 || !kc.isFinite()) Double.NaN
                else {
                    val term = kc.pow(ns)
                    if (!term.isFinite()) qmax else (qmax * term) / (1.0 + term)
                }
            }
        } ?: return failedResult(IsothermModelType.SIPS, "Optimizer did not converge")

        val qmax = safeExp(best[0])
        val ks = safeExp(best[1])
        val ns = mapBound(best[2], 0.1, 4.0)
        val kUnit = concBindingUnit(concUnit)
        val params = listOf(
            IsothermParam("qmax", "Max Capacity", qmax, capUnit.label, formatParam(qmax)),
            IsothermParam("KS", "Sips Affinity Constant", ks, kUnit, formatParam(ks)),
            IsothermParam("nS", "Heterogeneity Exponent", ns, "—", formatParam(ns))
        )
        val raw = mapOf("qmax" to qmax, "KS" to ks, "nS" to ns)
        val preview = "qmax = ${formatParam(qmax)} ${capUnit.label} · KS = ${formatParam(ks)} · nS = ${formatParam(ns)}"
        return buildSuccessResult(
            model = IsothermModelType.SIPS,
            x = x,
            y = y,
            params = params,
            rawParams = raw,
            preview = preview,
            temperatureK = 298.15,
            concUnit = concUnit,
            molarMassGmol = null,
            headlineCapacity = qmax,
            headlineCapacitySymbol = "qmax"
        )
    }

    // -------------------------------------------------------------------------
    // 6. Redlich-Peterson: qe = KRP * Ce / (1 + aRP * Ce^g), g in [0.05, 1.0]
    // -------------------------------------------------------------------------
    private fun fitRedlichPeterson(
        x: DoubleArray,
        y: DoubleArray,
        concUnit: IsothermConcUnit,
        capUnit: IsothermCapacityUnit,
        qMaxSeed: Double?,
        kSeed: Double?,
        kfSeed: Double?,
        nfSeed: Double?
    ): IsothermFitResult {
        val qMaxObs = max(y.maxOrNull() ?: 1.0, 1e-6)
        val medCe = median(x).coerceAtLeast(1e-9)
        val kRpBase = if (qMaxSeed != null && kSeed != null && qMaxSeed > 0 && kSeed > 0) {
            qMaxSeed * kSeed
        } else {
            (qMaxObs * 1.4) / medCe
        }
        val aRpBase = kSeed?.takeIf { it > 0.0 && it.isFinite() } ?: (1.0 / medCe)

        val starts = mutableListOf<DoubleArray>()
        for (g in listOf(0.99, 0.9, 0.78, 0.62, 0.45, 0.25)) {
            starts.add(doubleArrayOf(safeLn(kRpBase), safeLn(aRpBase), invBound(g, 0.05, 1.0)))
        }
        if (kfSeed != null && nfSeed != null && kfSeed > 0 && nfSeed > 1.05) {
            val gFreund = (1.0 - 1.0 / nfSeed).coerceIn(0.05, 1.0)
            val aLarge = 100.0 / medCe.pow(gFreund)
            val kLarge = kfSeed * aLarge
            if (aLarge.isFinite() && kLarge.isFinite()) {
                starts.add(doubleArrayOf(safeLn(kLarge), safeLn(aLarge), invBound(gFreund, 0.05, 1.0)))
            }
        }
        starts.add(doubleArrayOf(safeLn(kRpBase * 2.5), safeLn(aRpBase * 2.5), invBound(0.85, 0.05, 1.0)))
        starts.add(doubleArrayOf(safeLn(kRpBase * 0.6), safeLn(aRpBase * 0.6), invBound(0.7, 0.05, 1.0)))

        val best = multiStartMinimize(starts, maxIter = 900) { u ->
            val krp = safeExp(u[0])
            val arp = safeExp(u[1])
            val g = mapBound(u[2], 0.05, 1.0)
            computeRss(x, y) { ce ->
                val denom = 1.0 + arp * ce.pow(g)
                if (denom <= 0.0 || !denom.isFinite()) Double.NaN else (krp * ce) / denom
            }
        } ?: return failedResult(IsothermModelType.REDLICH_PETERSON, "Optimizer did not converge")

        val krp = safeExp(best[0])
        val arp = safeExp(best[1])
        val g = mapBound(best[2], 0.05, 1.0)
        val kUnit = "${capUnit.label}·(${concBindingUnit(concUnit)})"
        val aUnit = "(${concBindingUnit(concUnit)})^g"
        val params = listOf(
            IsothermParam("KRP", "R–P Linear Constant", krp, kUnit, formatParam(krp)),
            IsothermParam("aRP", "R–P Affinity Constant", arp, aUnit, formatParam(arp)),
            IsothermParam("g", "R–P Exponent (0.05–1.0)", g, "—", formatParam(g))
        )
        val raw = mapOf("KRP" to krp, "aRP" to arp, "g" to g)
        val preview = "KRP = ${formatParam(krp)} · aRP = ${formatParam(arp)} · g = ${formatParam(g)}"
        return buildSuccessResult(
            model = IsothermModelType.REDLICH_PETERSON,
            x = x,
            y = y,
            params = params,
            rawParams = raw,
            preview = preview,
            temperatureK = 298.15,
            concUnit = concUnit,
            molarMassGmol = null
        )
    }

    // -------------------------------------------------------------------------
    // 7. Toth: qe = qmax * KT * Ce / [1 + (KT * Ce)^nT]^(1/nT), nT in [0.1, 3.0]
    // -------------------------------------------------------------------------
    private fun fitToth(
        x: DoubleArray,
        y: DoubleArray,
        concUnit: IsothermConcUnit,
        capUnit: IsothermCapacityUnit,
        qMaxSeed: Double?,
        kSeed: Double?
    ): IsothermFitResult {
        val qMaxObs = max(y.maxOrNull() ?: 1.0, 1e-6)
        val medCe = median(x).coerceAtLeast(1e-9)
        val qBase = qMaxSeed?.takeIf { it > 0.0 && it.isFinite() } ?: (qMaxObs * 1.4)
        val kBase = kSeed?.takeIf { it > 0.0 && it.isFinite() } ?: (1.0 / medCe)

        val starts = mutableListOf<DoubleArray>()
        for (nt in listOf(1.0, 0.7, 0.4, 1.35, 2.0, 2.6)) {
            starts.add(doubleArrayOf(safeLn(qBase), safeLn(kBase), invBound(nt, 0.1, 3.0)))
        }
        for (qMult in listOf(1.2, 2.2)) {
            for (kMult in listOf(0.3, 1.8)) {
                starts.add(doubleArrayOf(safeLn(qMaxObs * qMult), safeLn(kMult / medCe), invBound(0.8, 0.1, 3.0)))
            }
        }

        val best = multiStartMinimize(starts, maxIter = 900) { u ->
            val qmax = safeExp(u[0])
            val kt = safeExp(u[1])
            val nt = mapBound(u[2], 0.1, 3.0)
            computeRss(x, y) { ce ->
                val kc = kt * ce
                if (kc <= 0.0 || !kc.isFinite()) Double.NaN
                else {
                    val inner = 1.0 + kc.pow(nt)
                    if (!inner.isFinite() || inner <= 0.0) qmax
                    else (qmax * kc) / inner.pow(1.0 / nt)
                }
            }
        } ?: return failedResult(IsothermModelType.TOTH, "Optimizer did not converge")

        val qmax = safeExp(best[0])
        val kt = safeExp(best[1])
        val nt = mapBound(best[2], 0.1, 3.0)
        val kUnit = concBindingUnit(concUnit)
        val params = listOf(
            IsothermParam("qmax", "Max Capacity", qmax, capUnit.label, formatParam(qmax)),
            IsothermParam("KT", "Toth Affinity Constant", kt, kUnit, formatParam(kt)),
            IsothermParam("nT", "Toth Heterogeneity Exponent", nt, "—", formatParam(nt))
        )
        val raw = mapOf("qmax" to qmax, "KT" to kt, "nT" to nt)
        val preview = "qmax = ${formatParam(qmax)} ${capUnit.label} · KT = ${formatParam(kt)} · nT = ${formatParam(nt)}"
        return buildSuccessResult(
            model = IsothermModelType.TOTH,
            x = x,
            y = y,
            params = params,
            rawParams = raw,
            preview = preview,
            temperatureK = 298.15,
            concUnit = concUnit,
            molarMassGmol = null,
            headlineCapacity = qmax,
            headlineCapacitySymbol = "qmax"
        )
    }

    // -------------------------------------------------------------------------
    // 8. Jovanovic: qe = qmax * (1 - exp(-KJ * Ce))
    // -------------------------------------------------------------------------
    private fun fitJovanovic(
        x: DoubleArray,
        y: DoubleArray,
        concUnit: IsothermConcUnit,
        capUnit: IsothermCapacityUnit,
        qMaxSeed: Double?,
        kSeed: Double?
    ): IsothermFitResult {
        val qMaxObs = max(y.maxOrNull() ?: 1.0, 1e-6)
        val medCe = median(x).coerceAtLeast(1e-9)
        val starts = mutableListOf<DoubleArray>()
        if (qMaxSeed != null && kSeed != null && qMaxSeed > 0 && kSeed > 0) {
            starts.add(doubleArrayOf(safeLn(qMaxSeed * 0.9), safeLn(kSeed * 0.9)))
            starts.add(doubleArrayOf(safeLn(qMaxSeed), safeLn(kSeed)))
        }
        val qTrial = qMaxObs * 1.15
        val reg = linearRegression(
            x,
            DoubleArray(y.size) { i ->
                val frac = 1.0 - y[i] / qTrial
                if (frac > 1e-6) ln(frac) else Double.NaN
            }
        )
        if (reg != null && reg.slope < 0.0) {
            starts.add(doubleArrayOf(safeLn(qTrial), safeLn(-reg.slope)))
        }
        for (qMult in listOf(1.05, 1.3, 1.8, 2.6)) {
            for (kMult in listOf(0.2, 0.8, 2.2)) {
                starts.add(doubleArrayOf(safeLn(qMaxObs * qMult), safeLn(kMult / medCe)))
            }
        }

        val best = multiStartMinimize(starts, maxIter = 700) { u ->
            val qmax = safeExp(u[0])
            val kj = safeExp(u[1])
            computeRss(x, y) { ce ->
                qmax * (1.0 - exp((-kj * ce).coerceIn(-700.0, 50.0)))
            }
        } ?: return failedResult(IsothermModelType.JOVANOVIC, "Optimizer did not converge")

        val qmax = safeExp(best[0])
        val kj = safeExp(best[1])
        val kUnit = concBindingUnit(concUnit)
        val params = listOf(
            IsothermParam("qmax", "Max Capacity", qmax, capUnit.label, formatParam(qmax)),
            IsothermParam("KJ", "Jovanovic Affinity Constant", kj, kUnit, formatParam(kj))
        )
        val raw = mapOf("qmax" to qmax, "KJ" to kj)
        val preview = "qmax = ${formatParam(qmax)} ${capUnit.label} · KJ = ${formatParam(kj)} $kUnit"
        return buildSuccessResult(
            model = IsothermModelType.JOVANOVIC,
            x = x,
            y = y,
            params = params,
            rawParams = raw,
            preview = preview,
            temperatureK = 298.15,
            concUnit = concUnit,
            molarMassGmol = null,
            headlineCapacity = qmax,
            headlineCapacitySymbol = "qmax"
        )
    }

    // -------------------------------------------------------------------------
    // Result assembly & Goodness-of-Fit Statistics
    // -------------------------------------------------------------------------
    private fun buildSuccessResult(
        model: IsothermModelType,
        x: DoubleArray,
        y: DoubleArray,
        params: List<IsothermParam>,
        rawParams: Map<String, Double>,
        preview: String,
        temperatureK: Double,
        concUnit: IsothermConcUnit,
        molarMassGmol: Double?,
        derivedNote: String? = null,
        drExactMolarUnits: Boolean = false,
        drEnergyKjMol: Double? = null,
        headlineCapacity: Double? = null,
        headlineCapacitySymbol: String? = null
    ): IsothermFitResult {
        val n = x.size
        val p = model.paramCount
        val yMean = y.average()
        var rss = 0.0
        var ssTot = 0.0
        var chiSq = 0.0
        val residuals = ArrayList<IsothermResidualPoint>(n)

        for (i in 0 until n) {
            val pred = evalModel(model, rawParams, x[i], temperatureK, concUnit, molarMassGmol)
            if (!pred.isFinite()) {
                return failedResult(model, "Non-finite prediction during evaluation")
            }
            val res = y[i] - pred
            rss += res * res
            val dt = y[i] - yMean
            ssTot += dt * dt
            chiSq += (res * res) / max(pred, 1e-9)
            residuals.add(IsothermResidualPoint(x[i], y[i], pred, res))
        }

        val r2 = if (ssTot > 1e-18) 1.0 - (rss / ssTot) else Double.NaN
        val adjR2 = if (r2.isFinite() && n > p + 1) {
            1.0 - (1.0 - r2) * (n - 1).toDouble() / (n - p - 1).toDouble()
        } else Double.NaN
        val rmse = sqrt(rss / n.toDouble())
        val k = p + 1
        val sigmaSq = max(rss / n.toDouble(), 1e-18)
        val aic = n * ln(sigmaSq) + 2.0 * k
        val aicc = if (n > k + 1) {
            aic + (2.0 * k * (k + 1)) / (n - k - 1).toDouble()
        } else aic

        val minCe = x.minOrNull() ?: 1e-4
        val maxCe = x.maxOrNull() ?: 1.0
        val startCe = when (model) {
            IsothermModelType.TEMKIN -> max(minCe * 0.45, 1e-9)
            IsothermModelType.FREUNDLICH,
            IsothermModelType.DUBININ_RADUSHKEVICH -> max(minCe * 0.15, 1e-9)
            else -> max(minCe * 0.05, maxCe * 0.002)
        }
        val endCe = maxCe * 1.08
        val curve = ArrayList<IsothermCurvePoint>(CURVE_SAMPLE_COUNT)
        for (i in 0 until CURVE_SAMPLE_COUNT) {
            val t = i.toDouble() / (CURVE_SAMPLE_COUNT - 1).toDouble()
            // Blend slight log-spacing near low Ce with linear spacing across the upper range for smooth knee rendering
            val ceLin = startCe + t * (endCe - startCe)
            val ceLog = startCe * (endCe / startCe).pow(t)
            val cePt = 0.35 * ceLog + 0.65 * ceLin
            val qePt = evalModel(model, rawParams, cePt, temperatureK, concUnit, molarMassGmol)
            if (qePt.isFinite() && (model != IsothermModelType.TEMKIN || qePt >= -max(y.maxOrNull() ?: 1.0, 1.0) * 0.25)) {
                curve.add(IsothermCurvePoint(cePt, qePt))
            }
        }

        return IsothermFitResult(
            model = model,
            succeeded = true,
            params = params,
            rawParams = rawParams,
            primaryPreview = preview,
            rss = rss,
            r2 = r2,
            adjR2 = adjR2,
            rmse = rmse,
            chiSq = chiSq,
            aic = aic,
            aicc = aicc,
            residuals = residuals,
            curvePoints = curve,
            derivedNote = derivedNote,
            drExactMolarUnits = drExactMolarUnits,
            drEnergyKjMol = drEnergyKjMol,
            headlineCapacity = headlineCapacity,
            headlineCapacitySymbol = headlineCapacitySymbol
        )
    }

    private fun failedResult(model: IsothermModelType, reason: String): IsothermFitResult =
        IsothermFitResult(model = model, succeeded = false, failureReason = reason)

    // -------------------------------------------------------------------------
    // Zero-Dependency Multi-Start Nelder-Mead Simplex Optimizer
    // -------------------------------------------------------------------------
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
            val step = max(abs(v[i]) * 0.25, initialStep)
            v[i] += step
            simplex[i + 1] = v
            fVals[i + 1] = safeObj(objective, v)
        }

        val alpha = 1.0
        val gamma = 2.0
        val rho = 0.5
        val sigma = 0.5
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
                var maxSpread = 0.0
                for (j in 1 until nVert) {
                    val idx = order[j]
                    for (d in 0 until dim) {
                        maxSpread = max(maxSpread, abs(simplex[idx][d] - simplex[bestIdx][d]))
                    }
                }
                if (maxSpread < 1e-8) return simplex[bestIdx].copyOf() to fBest
            }

            // Centroid excluding worst vertex
            for (d in 0 until dim) {
                var sum = 0.0
                for (j in 0 until dim) sum += simplex[order[j]][d]
                centroid[d] = sum / dim.toDouble()
            }

            // Reflection
            for (d in 0 until dim) reflected[d] = centroid[d] + alpha * (centroid[d] - simplex[worstIdx][d])
            val fRefl = safeObj(objective, reflected)

            if (fRefl >= fBest && fRefl < fSecondWorst) {
                System.arraycopy(reflected, 0, simplex[worstIdx], 0, dim)
                fVals[worstIdx] = fRefl
            } else if (fRefl < fBest) {
                // Expansion
                for (d in 0 until dim) expanded[d] = centroid[d] + gamma * (reflected[d] - centroid[d])
                val fExp = safeObj(objective, expanded)
                if (fExp < fRefl) {
                    System.arraycopy(expanded, 0, simplex[worstIdx], 0, dim)
                    fVals[worstIdx] = fExp
                } else {
                    System.arraycopy(reflected, 0, simplex[worstIdx], 0, dim)
                    fVals[worstIdx] = fRefl
                }
            } else {
                // Contraction (outside or inside)
                var accepted = false
                if (fRefl < fWorst) {
                    for (d in 0 until dim) contracted[d] = centroid[d] + rho * (reflected[d] - centroid[d])
                    val fContr = safeObj(objective, contracted)
                    if (fContr <= fRefl) {
                        System.arraycopy(contracted, 0, simplex[worstIdx], 0, dim)
                        fVals[worstIdx] = fContr
                        accepted = true
                    }
                } else {
                    for (d in 0 until dim) contracted[d] = centroid[d] + rho * (simplex[worstIdx][d] - centroid[d])
                    val fContr = safeObj(objective, contracted)
                    if (fContr < fWorst) {
                        System.arraycopy(contracted, 0, simplex[worstIdx], 0, dim)
                        fVals[worstIdx] = fContr
                        accepted = true
                    }
                }
                if (!accepted) {
                    // Shrink toward best
                    for (j in 1 until nVert) {
                        val idx = order[j]
                        for (d in 0 until dim) {
                            simplex[idx][d] = simplex[bestIdx][d] + sigma * (simplex[idx][d] - simplex[bestIdx][d])
                        }
                        fVals[idx] = safeObj(objective, simplex[idx])
                    }
                }
            }
        }

        sortIndicesByValue(order, fVals)
        val b = order[0]
        return simplex[b].copyOf() to fVals[b]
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
        val value = objective(v)
        return if (value.isFinite() && value >= 0.0) value else Double.POSITIVE_INFINITY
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
        if (!slope.isFinite() || !intercept.isFinite()) return null
        return LinearReg(slope, intercept)
    }

    private fun median(values: DoubleArray): Double {
        if (values.isEmpty()) return 1.0
        val sorted = values.sortedArray()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) 0.5 * (sorted[mid - 1] + sorted[mid]) else sorted[mid]
    }

    private fun safeLn(v: Double): Double = ln(v.coerceAtLeast(1e-15)).coerceIn(LOG_MIN, LOG_MAX)
    private fun safeExp(u: Double): Double = exp(u.coerceIn(LOG_MIN, LOG_MAX))

    // Smooth logistic bounding for exponent parameters (prevents hitting flat walls too early)
    private fun mapBound(u: Double, minVal: Double, maxVal: Double): Double {
        val clamped = u.coerceIn(-20.0, 20.0)
        val sig = 1.0 / (1.0 + exp(-clamped))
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

    fun formatScientific(v: Double): String {
        if (!v.isFinite()) return "—"
        return String.format(Locale.US, "%.2e", v)
    }

    private fun trimZeros(s: String): String =
        if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s

    fun buildSummaryBadge(best: IsothermFitResult, capUnit: IsothermCapacityUnit): String {
        val r2Str = if (best.r2.isFinite()) String.format(Locale.US, "%.4f", best.r2) else "—"
        val capStr = best.headlineCapacity?.takeIf { it.isFinite() }?.let {
            " · ${best.headlineCapacitySymbol ?: "qmax"} ${formatParam(it)} ${capUnit.label}"
        } ?: ""
        return "${best.model.shortName}$capStr · R² $r2Str"
    }
}
