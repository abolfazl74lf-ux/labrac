package com.example.ui.calculators.physical.kissinger

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

enum class IsoMethod(
    val shortLabel: String,
    val displayLabel: String,
    val tempExponent: Double,
    val divisor: Double,
    val yAxisLabel: String
) {
    STARINK("Starink", "Starink (ICTAC)", 1.92, 1.0008, "ln(β / T¹·⁹²)"),
    KAS("KAS", "KAS", 2.0, 1.0, "ln(β / T²)"),
    OFW("OFW", "OFW", 0.0, 1.052, "ln(β)")
}

enum class IsoChartMode(val label: String) {
    EA_PROFILE("Ea(α) Profile"),
    ISO_LINES("Isoconversional Lines")
}

enum class IctacMechanismDiagnosis(val badgeLabel: String, val explanation: String) {
    SINGLE_STEP(
        "Single-Step Mechanism",
        "CV < 10%: Constant Ea(α) supports a single dominant kinetic step."
    ),
    MODERATE(
        "Moderately Varying",
        "10% ≤ CV < 20%: Competing or overlapping reaction steps are likely."
    ),
    MULTI_STEP(
        "Complex Multi-Step",
        "CV ≥ 20%: Distinct degradation stages — single-step Arrhenius is inadequate."
    )
}

data class IsoLinePoint(
    val betaCPerMin: Double,
    val tempK: Double,
    val invT1000: Double,
    val yValue: Double
)

data class IsoSliceMethodFit(
    val method: IsoMethod,
    val eaKjPerMol: Double,
    val eaStdErrKj: Double?,
    val slopeK: Double,
    val slopePer1000: Double,
    val intercept: Double,
    val rSquared: Double,
    val points: List<IsoLinePoint>
)

data class IsoSliceResult(
    val alpha: Double,
    val fits: Map<IsoMethod, IsoSliceMethodFit>
)

data class IsoMethodSummary(
    val method: IsoMethod,
    val meanEaKj: Double,
    val sdEaKj: Double,
    val cvPercent: Double,
    val meanRSquared: Double,
    val diagnosis: IctacMechanismDiagnosis
)

data class IsoAnalysisResult(
    val slices: List<IsoSliceResult>,
    val summaries: Map<IsoMethod, IsoMethodSummary>,
    val heatingRatesCPerMin: List<Double>,
    val medianT50K: Double?,
    val errorMessage: String? = null
)

data class IsoLifetimeResult(
    val alphaFail: Double,
    val eaKjPerMol: Double,
    val refBetaCPerMin: Double,
    val refTempC: Double,
    val serviceTempC: Double,
    val minutesToFail: Double?,
    val formattedDuration: String
)

object IsoconversionalThermalEngine {
    const val R_J_MOL_K = 8.314462618
    const val KJ_TO_KCAL = 1.0 / 4.184

    /**
     * Senum–Yang 4th-order rational approximation for ln(p(x)), where
     * p(x) = e^(-x) / x^2 * (x^4 + 18x^3 + 86x^2 + 96x) / (x^4 + 20x^3 + 120x^2 + 240x + 120)
     *      = e^(-x) / x * (x^3 + 18x^2 + 86x + 96) / (x^4 + 20x^3 + 120x^2 + 240x + 120).
     * Computed in log space to prevent underflow/overflow across extreme service temperatures.
     */
    fun lnTemperatureIntegralP(x: Double): Double {
        val safeX = x.coerceAtLeast(1.0)
        val num = ((safeX + 18.0) * safeX + 86.0) * safeX + 96.0
        val den = (((safeX + 20.0) * safeX + 120.0) * safeX + 240.0) * safeX + 120.0
        return -safeX - ln(safeX) + ln(num / den)
    }

    /** Solves ln(p(x)) = targetLnP for x > 1 via monotonic bisection (since ln p(x) strictly decreases). */
    private fun solveXForLnP(targetLnP: Double): Double {
        var lo = 2.0
        var hi = 120.0
        repeat(80) {
            val mid = 0.5 * (lo + hi)
            if (lnTemperatureIntegralP(mid) > targetLnP) lo = mid else hi = mid
        }
        return 0.5 * (lo + hi)
    }

    /**
     * Generates a physically exact 4-heating-rate matrix for a given Ea(α) profile (kJ/mol)
     * by inverting the Senum–Yang temperature integral so Starink recovers the exact target Ea(α).
     */
    private fun buildSyntheticMatrix(
        betas: List<Double>,
        eaProfileKj: List<Double>,
        tRefAt10CPerMinC: List<Double>
    ): TgaIsoMatrix {
        val alphas = TgaMathEngine.ICTAC_ALPHAS
        val betaRef = 10.0
        val rows = betas.map { beta ->
            val mapK = linkedMapOf<Double, Double>()
            alphas.forEachIndexed { idx, alpha ->
                val eaJ = eaProfileKj[idx] * 1000.0
                val tRefK = tRefAt10CPerMinC[idx] + 273.15
                val xRef = eaJ / (R_J_MOL_K * tRefK)
                // p(x)/beta = p(xRef)/betaRef => ln p(x) = ln p(xRef) + ln(beta / betaRef)
                val targetLnP = lnTemperatureIntegralP(xRef) + ln(beta / betaRef)
                val x = solveXForLnP(targetLnP)
                val tK = eaJ / (R_J_MOL_K * x)
                mapK[alpha] = tK
            }
            val tpK = mapK[0.50]
            TgaIsoRow(betaCPerMin = beta, tempsAtAlphaK = mapK, dtgPeakTempK = tpK)
        }
        return TgaIsoMatrix(tempUnitName = TgaTempUnit.CELSIUS.name, alphas = alphas, rows = rows)
    }

    /** Sample 1: Single-step polymer pyrolysis (constant Ea ≈ 168 kJ/mol, 4 heating rates). */
    fun sampleSingleStepPolymer(): TgaIsoMatrix = buildSyntheticMatrix(
        betas = listOf(5.0, 10.0, 15.0, 20.0),
        eaProfileKj = List(9) { 168.0 },
        tRefAt10CPerMinC = listOf(342.0, 355.0, 364.0, 372.0, 379.0, 386.0, 394.0, 404.0, 419.0)
    )

    /** Sample 2: Multi-step hydrogel / composite degradation (rising Ea: 95 → 185 kJ/mol, 4 rates). */
    fun sampleMultiStepComposite(): TgaIsoMatrix = buildSyntheticMatrix(
        betas = listOf(5.0, 10.0, 15.0, 20.0),
        eaProfileKj = listOf(95.0, 108.0, 122.0, 136.0, 150.0, 162.0, 172.0, 180.0, 185.0),
        tRefAt10CPerMinC = listOf(225.0, 260.0, 290.0, 318.0, 344.0, 368.0, 392.0, 418.0, 452.0)
    )

    fun computeAnalysis(matrix: TgaIsoMatrix?): IsoAnalysisResult {
        if (matrix == null || matrix.rows.size < 2) {
            return IsoAnalysisResult(
                slices = emptyList(),
                summaries = emptyMap(),
                heatingRatesCPerMin = matrix?.rows?.map { it.betaCPerMin }.orEmpty(),
                medianT50K = null,
                errorMessage = "Provide at least 2 (ideally ≥ 3) distinct heating rates β with T(α) values."
            )
        }

        val sortedRows = matrix.rows.filter { it.betaCPerMin > 0.0 }.sortedBy { it.betaCPerMin }
        if (sortedRows.map { it.betaCPerMin }.distinct().size < 2) {
            return IsoAnalysisResult(
                slices = emptyList(),
                summaries = emptyMap(),
                heatingRatesCPerMin = sortedRows.map { it.betaCPerMin },
                medianT50K = null,
                errorMessage = "Heating rates β must be distinct."
            )
        }

        val slices = mutableListOf<IsoSliceResult>()
        val t50Vals = mutableListOf<Double>()

        for (alpha in matrix.alphas.sorted()) {
            val validPairs = sortedRows.mapNotNull { row ->
                val tK = row.tempsAtAlphaK[alpha] ?: return@mapNotNull null
                if (!tK.isFinite() || tK <= 0.0) return@mapNotNull null
                if (abs(alpha - 0.50) < 1e-4) t50Vals += tK
                row.betaCPerMin to tK
            }
            if (validPairs.size < 2) continue

            val methodFits = linkedMapOf<IsoMethod, IsoSliceMethodFit>()
            for (method in IsoMethod.entries) {
                val fit = regressSlice(validPairs, method) ?: continue
                methodFits[method] = fit
            }
            if (methodFits.isNotEmpty()) {
                slices += IsoSliceResult(alpha = alpha, fits = methodFits)
            }
        }

        if (slices.isEmpty()) {
            return IsoAnalysisResult(
                slices = emptyList(),
                summaries = emptyMap(),
                heatingRatesCPerMin = sortedRows.map { it.betaCPerMin },
                medianT50K = null,
                errorMessage = "No conversion slices α have enough valid T(α, β) temperatures."
            )
        }

        val summaries = linkedMapOf<IsoMethod, IsoMethodSummary>()
        for (method in IsoMethod.entries) {
            val fits = slices.mapNotNull { it.fits[method] }
            if (fits.isEmpty()) continue
            val eas = fits.map { it.eaKjPerMol }
            val meanEa = eas.average()
            val variance = if (eas.size >= 2) {
                eas.sumOf { (it - meanEa) * (it - meanEa) } / (eas.size - 1)
            } else 0.0
            val sdEa = sqrt(variance.coerceAtLeast(0.0))
            val cv = if (abs(meanEa) > 1e-9) (sdEa / abs(meanEa)) * 100.0 else 0.0
            val meanR2 = fits.map { it.rSquared }.average()
            val diagnosis = when {
                cv < 10.0 -> IctacMechanismDiagnosis.SINGLE_STEP
                cv < 20.0 -> IctacMechanismDiagnosis.MODERATE
                else -> IctacMechanismDiagnosis.MULTI_STEP
            }
            summaries[method] = IsoMethodSummary(
                method = method,
                meanEaKj = meanEa,
                sdEaKj = sdEa,
                cvPercent = cv,
                meanRSquared = meanR2,
                diagnosis = diagnosis
            )
        }

        val medianT50 = if (t50Vals.isNotEmpty()) {
            val s = t50Vals.sorted()
            s[s.size / 2]
        } else null

        return IsoAnalysisResult(
            slices = slices,
            summaries = summaries,
            heatingRatesCPerMin = sortedRows.map { it.betaCPerMin },
            medianT50K = medianT50
        )
    }

    private fun regressSlice(pairs: List<Pair<Double, Double>>, method: IsoMethod): IsoSliceMethodFit? {
        val n = pairs.size
        if (n < 2) return null

        val points = pairs.map { (betaCMin, tK) ->
            val betaKS = betaCMin / 60.0
            val y = if (method.tempExponent == 0.0) {
                ln(betaKS)
            } else {
                ln(betaKS / tK.pow(method.tempExponent))
            }
            IsoLinePoint(
                betaCPerMin = betaCMin,
                tempK = tK,
                invT1000 = 1000.0 / tK,
                yValue = y
            )
        }

        val xs = points.map { 1.0 / it.tempK }
        val ys = points.map { it.yValue }
        val meanX = xs.average()
        val meanY = ys.average()

        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (i in 0 until n) {
            val dx = xs[i] - meanX
            val dy = ys[i] - meanY
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }
        if (sxx <= 1e-18) return null

        val slopeK = sxy / sxx
        val intercept = meanY - slopeK * meanX
        var sse = 0.0
        for (i in 0 until n) {
            val err = ys[i] - (slopeK * xs[i] + intercept)
            sse += err * err
        }
        val rSquared = if (syy <= 1e-18) 1.0 else (1.0 - sse / syy).coerceIn(0.0, 1.0)
        val eaKj = (-R_J_MOL_K * slopeK) / (method.divisor * 1000.0)
        val seEaKj = if (n >= 3) {
            val seSlope = sqrt((sse / (n - 2)).coerceAtLeast(0.0) / sxx)
            (R_J_MOL_K * seSlope) / (method.divisor * 1000.0)
        } else null

        if (!eaKj.isFinite()) return null

        return IsoSliceMethodFit(
            method = method,
            eaKjPerMol = eaKj,
            eaStdErrKj = seEaKj,
            slopeK = slopeK,
            slopePer1000 = slopeK / 1000.0,
            intercept = intercept,
            rSquared = rSquared,
            points = points
        )
    }

    /**
     * ASTM E1641 / Flynn–Wall isothermal lifetime estimator in log space:
     * t_fail(T_service) = [Ea / (β_ref * R)] * p(Ea / (R * T_ref)) * exp(Ea / (R * T_service))
     */
    fun computeLifetime(
        matrix: TgaIsoMatrix?,
        analysis: IsoAnalysisResult,
        method: IsoMethod,
        alphaFail: Double,
        serviceTempC: Double
    ): IsoLifetimeResult? {
        if (matrix == null || matrix.rows.isEmpty()) return null
        val refRow = matrix.rows.sortedBy { it.betaCPerMin }.firstOrNull { row ->
            row.tempsAtAlphaK[alphaFail] != null
        } ?: matrix.rows.first()

        // Find nearest slice Ea(α) for selected failure conversion
        val nearestSlice = analysis.slices.minByOrNull { abs(it.alpha - alphaFail) } ?: return null
        val fit = nearestSlice.fits[method] ?: return null
        val eaKj = fit.eaKjPerMol
        if (eaKj <= 0.0 || !eaKj.isFinite()) return null

        val refTempK = refRow.tempsAtAlphaK[alphaFail] ?: refRow.tempsAtAlphaK[nearestSlice.alpha] ?: return null
        val serviceTempK = serviceTempC + 273.15
        if (serviceTempK <= 0.0 || refTempK <= 0.0 || refRow.betaCPerMin <= 0.0) return null

        val eaJ = eaKj * 1000.0
        val xRef = eaJ / (R_J_MOL_K * refTempK)
        val xServ = eaJ / (R_J_MOL_K * serviceTempK)
        val lnMinutes = ln(eaJ / (refRow.betaCPerMin * R_J_MOL_K)) + lnTemperatureIntegralP(xRef) + xServ

        val minutes = if (lnMinutes < 700.0 && lnMinutes > -700.0) exp(lnMinutes) else null
        return IsoLifetimeResult(
            alphaFail = alphaFail,
            eaKjPerMol = eaKj,
            refBetaCPerMin = refRow.betaCPerMin,
            refTempC = refTempK - 273.15,
            serviceTempC = serviceTempC,
            minutesToFail = minutes,
            formattedDuration = formatLifetime(lnMinutes)
        )
    }

    fun formatLifetime(lnMinutes: Double): String {
        val years = exp((lnMinutes - ln(525960.0)).coerceAtMost(700.0))
        if (lnMinutes - ln(525960.0) > 20.0) {
            return String.format(Locale.US, "> 10^%.1f years", (lnMinutes - ln(525960.0)) / ln(10.0))
        }
        if (years >= 1.0) return String.format(Locale.US, "%.2f years", years)
        val days = exp(lnMinutes - ln(1440.0))
        if (days >= 1.0) return String.format(Locale.US, "%.1f days", days)
        val hours = exp(lnMinutes - ln(60.0))
        if (hours >= 1.0) return String.format(Locale.US, "%.1f hours", hours)
        val mins = exp(lnMinutes.coerceAtLeast(-50.0))
        return if (mins >= 0.01) String.format(Locale.US, "%.2f min", mins) else "< 0.01 min"
    }

    /**
     * Parses CSV rows of: alpha, T(beta1), T(beta2), ...
     * Optional header row containing beta values (e.g. "alpha,5,10,15,20").
     */
    fun parseIsoMatrixCsv(csv: String, tempUnit: TgaTempUnit): TgaIsoMatrix? {
        val lines = csv.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size < 2) return null

        var betas: List<Double>? = null
        val sliceRows = mutableListOf<Pair<Double, List<Double>>>()

        lines.forEachIndexed { idx, line ->
            val parts = line.split(',', ';', '\t').map { it.trim() }
            if (parts.size < 3) return@forEachIndexed
            val firstNum = parts[0].toDoubleOrNull()
            val restNums = parts.drop(1).map { token ->
                Regex("[-+]?[0-9]*\\.?[0-9]+").find(token)?.value?.toDoubleOrNull()
            }
            if (idx == 0 && firstNum == null && restNums.all { it != null && it > 0.0 }) {
                betas = restNums.filterNotNull()
                return@forEachIndexed
            }
            if (firstNum != null && firstNum in 0.01..0.99 && restNums.all { it != null && it.isFinite() }) {
                sliceRows += firstNum to restNums.filterNotNull()
            }
        }

        if (sliceRows.isEmpty()) return null
        val colCount = sliceRows.first().second.size
        if (colCount < 2) return null
        val resolvedBetas = betas?.takeIf { it.size == colCount }
            ?: List(colCount) { i -> listOf(5.0, 10.0, 15.0, 20.0, 30.0, 40.0).getOrElse(i) { (i + 1) * 5.0 } }

        val alphas = sliceRows.map { it.first }.distinct().sorted()
        val isoRows = resolvedBetas.mapIndexed { colIdx, beta ->
            val mapK = linkedMapOf<Double, Double>()
            sliceRows.forEach { (a, vals) ->
                vals.getOrNull(colIdx)?.let { tRaw ->
                    mapK[a] = tempUnit.toKelvin(tRaw)
                }
            }
            TgaIsoRow(betaCPerMin = beta, tempsAtAlphaK = mapK, dtgPeakTempK = mapK[0.50])
        }
        return TgaIsoMatrix(tempUnitName = tempUnit.name, alphas = alphas, rows = isoRows)
    }

    /** Upgrades Share export across all 3 tabs with publication-ready summary & CSV data. */
    fun buildThermalShareReport(state: KissingerUiState): String = buildString {
        when (state.activeTab) {
            ThermalKineticsTab.KISSINGER -> {
                append(KissingerMathEngine.buildShareSummary(state.regression, state.betaUnit, state.tempUnit))
            }

            ThermalKineticsTab.TGA_DIGITIZER -> {
                appendLine("Thermal Kinetics (TGA Digitizer) — Extracted α(T) & T(α, β)")
                appendLine("=============================================================")
                appendLine("Temperature Unit: ${state.tgaTempUnit.label} | Y-Axis: ${state.tgaYMode.label}")
                appendLine()
                appendLine("beta_C_min,DTG_Tp_${state.tgaTempUnit.label},Residual_Char_pct,T_0.1,T_0.3,T_0.5,T_0.7,T_0.9")
                state.extractedTgaCurves.filter { it.dataPoints.isNotEmpty() }.forEach { c ->
                    fun fmtT(a: Double) = c.tAtAlpha[a]?.let { String.format(Locale.US, "%.2f", it) } ?: ""
                    appendLine(
                        "${String.format(Locale.US, "%.2f", c.betaValue)}," +
                            "${c.dtgPeakTemp?.let { String.format(Locale.US, "%.2f", it) } ?: ""}," +
                            "${String.format(Locale.US, "%.2f", c.residualCharPct)}," +
                            "${fmtT(0.10)},${fmtT(0.30)},${fmtT(0.50)},${fmtT(0.70)},${fmtT(0.90)}"
                    )
                }
            }

            ThermalKineticsTab.OFW_KAS -> {
                val res = state.isoAnalysis
                val focus = state.isoFocusMethod
                appendLine("Thermal Kinetics (OFW, KAS & Starink Isoconversional Analysis)")
                appendLine("==============================================================")
                val summary = res.summaries[focus]
                if (summary != null) {
                    appendLine(
                        String.format(
                            Locale.US,
                            "Primary Method: %s | Mean Ea = %.2f ± %.2f kJ/mol (CV = %.1f%%)",
                            focus.displayLabel, summary.meanEaKj, summary.sdEaKj, summary.cvPercent
                        )
                    )
                    appendLine("ICTAC Diagnosis: ${summary.diagnosis.badgeLabel}")
                }
                state.isoLifetimeResult?.let { lt ->
                    appendLine(
                        String.format(
                            Locale.US,
                            "Est. Isothermal Lifetime (α = %.0f%% @ %.1f °C): %s",
                            lt.alphaFail * 100.0, lt.serviceTempC, lt.formattedDuration
                        )
                    )
                }
                appendLine()
                appendLine("CSV Table:")
                appendLine("alpha,Starink_Ea_kJ_mol,Starink_SE,KAS_Ea_kJ_mol,OFW_Ea_kJ_mol,Starink_R2")
                res.slices.forEach { s ->
                    val st = s.fits[IsoMethod.STARINK]
                    val ka = s.fits[IsoMethod.KAS]
                    val of = s.fits[IsoMethod.OFW]
                    appendLine(
                        String.format(
                            Locale.US,
                            "%.2f,%s,%s,%s,%s,%s",
                            s.alpha,
                            st?.let { String.format(Locale.US, "%.2f", it.eaKjPerMol) } ?: "",
                            st?.eaStdErrKj?.let { String.format(Locale.US, "%.2f", it) } ?: "",
                            ka?.let { String.format(Locale.US, "%.2f", it.eaKjPerMol) } ?: "",
                            of?.let { String.format(Locale.US, "%.2f", it.eaKjPerMol) } ?: "",
                            st?.let { String.format(Locale.US, "%.5f", it.rSquared) } ?: ""
                        )
                    )
                }
            }
        }
    }.trimEnd()
}
