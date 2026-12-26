package com.example.ui.calculators.adsorption

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure, unit-testable pharmaceutical math & regression engine for Tab 2:
 * - Encapsulation Efficiency (EE%) & Drug Loading Capacity (DL%)
 * - Cumulative release with exact sampling-volume replacement correction
 * - Zero-Order, First-Order, Higuchi, and Korsmeyer–Peppas model fitting
 * - Ritger–Peppas geometry-aware mechanism classification
 */
object DrugReleaseMathEngine {

    /**
     * Computes EE%, DL%, and loaded drug mass.
     * Note: 1 mg/L == 1 µg/mL == 0.001 mg/mL, so C_sup(mg/L) * (V_sup_mL / 1000) yields mg.
     */
    fun computeDrugLoading(
        initialDrugInput: Double?,
        carrierMassMg: Double?,
        drugMassUnit: DrugMassUnit,
        freeDrugMode: FreeDrugMode,
        freeDrugDirectInput: Double?,
        supVolumeMl: Double?,
        supMeasuredRaw: Double?,
        supDfOverride: Double?,
        dlDenominatorMode: DlDenominatorMode,
        calibration: CalibrationConfig
    ): DrugLoadingResult {
        val mInitialMg = initialDrugInput?.takeIf { it.isFinite() && it >= 0.0 }?.let { drugMassUnit.toMg(it) }
        val mCarrierMg = carrierMassMg?.takeIf { it.isFinite() && it >= 0.0 }

        var resolvedSupConc: Double? = null
        val mFreeMg: Double? = when (freeDrugMode) {
            FreeDrugMode.DIRECT_MASS -> {
                freeDrugDirectInput?.takeIf { it.isFinite() && it >= 0.0 }?.let { drugMassUnit.toMg(it) }
            }
            FreeDrugMode.SUPERNATANT_CONC -> {
                val (cMgPerL, _) = AdsorptionMathEngine.resolveConcentration(
                    rawValue = supMeasuredRaw,
                    dfOverride = supDfOverride,
                    calibration = calibration
                )
                resolvedSupConc = cMgPerL
                val vMl = supVolumeMl?.takeIf { it.isFinite() && it >= 0.0 }
                if (cMgPerL != null && vMl != null) {
                    cMgPerL * (vMl / 1000.0)
                } else null
            }
        }

        val mLoadedMg = if (mInitialMg != null && mFreeMg != null) {
            max(0.0, mInitialMg - mFreeMg)
        } else null

        val eePercent = if (mLoadedMg != null && mInitialMg != null && mInitialMg > 0.0) {
            (mLoadedMg / mInitialMg) * 100.0
        } else null

        val dlPercent = if (mLoadedMg != null && mCarrierMg != null) {
            val denom = when (dlDenominatorMode) {
                DlDenominatorMode.TOTAL_LOADED_CARRIER -> mCarrierMg + mLoadedMg
                DlDenominatorMode.DRY_CARRIER_ONLY -> mCarrierMg
            }
            if (denom > 0.0) (mLoadedMg / denom) * 100.0 else null
        } else null

        return DrugLoadingResult(
            mInitialMg = mInitialMg,
            mCarrierMg = mCarrierMg,
            mFreeMg = mFreeMg,
            mLoadedMg = mLoadedMg,
            eePercent = eePercent,
            dlPercent = dlPercent,
            resolvedSupConcMgPerL = resolvedSupConc
        )
    }

    /**
     * Sorts rows by ascending time t and calculates exact cumulative mass Q_i with sampling replacement:
     * Q_i = C_i * V_total + V_sample * sum_{j=1}^{i-1} C_j
     * F_i (%) = (Q_i / M_0) * 100
     *
     * Note: C is in mg/L (== µg/mL), volumes converted from mL to L, giving Q_i in mg.
     */
    fun computeReleaseRows(
        inputs: List<ReleaseRowInput>,
        m0Display: Double?,
        drugMassUnit: DrugMassUnit,
        vTotalMl: Double,
        vSampleMl: Double,
        calibration: CalibrationConfig
    ): List<ComputedReleaseRow> {
        val m0Mg = m0Display?.takeIf { it.isFinite() && it > 0.0 }?.let { drugMassUnit.toMg(it) }
        val vTotalL = if (vTotalMl.isFinite() && vTotalMl > 0.0) vTotalMl / 1000.0 else 0.0
        val vSampleL = if (vSampleMl.isFinite() && vSampleMl > 0.0) vSampleMl / 1000.0 else 0.0

        val parsed = inputs.map { row ->
            val t = row.timeInput.toDoubleOrNull()
            val measured = row.measuredInput.toDoubleOrNull()
            val dfOverride = row.dfOverrideInput.toDoubleOrNull()
            val (cMgPerL, dfUsed) = AdsorptionMathEngine.resolveConcentration(
                rawValue = measured,
                dfOverride = dfOverride,
                calibration = calibration
            )
            val isValid = t != null && t.isFinite() && t >= 0.0 && cMgPerL != null && cMgPerL.isFinite()
            Triple(row, t ?: Double.MAX_VALUE, Triple(measured ?: Double.NaN, dfUsed, Pair(cMgPerL, isValid)))
        }.sortedBy { it.second }

        var runningSampleConcSum = 0.0
        return parsed.map { (row, sortTime, data) ->
            val (measured, dfUsed, cAndValid) = data
            val (cMgPerL, isValid) = cAndValid
            if (isValid && cMgPerL != null && vTotalL > 0.0) {
                val qMg = (cMgPerL * vTotalL) + (vSampleL * runningSampleConcSum)
                runningSampleConcSum += cMgPerL
                val qDisplay = drugMassUnit.fromMg(qMg)
                val fPercent = if (m0Mg != null && m0Mg > 0.0) (qMg / m0Mg) * 100.0 else null
                ComputedReleaseRow(
                    id = row.id,
                    time = sortTime,
                    measuredValue = measured,
                    dfUsed = dfUsed,
                    concMgPerL = cMgPerL,
                    cumulativeMassMg = qMg,
                    cumulativeMassDisplay = qDisplay,
                    releasePercent = fPercent,
                    exceeds100 = fPercent != null && fPercent > 100.0001,
                    isValid = true
                )
            } else {
                ComputedReleaseRow(
                    id = row.id,
                    time = if (sortTime == Double.MAX_VALUE) Double.NaN else sortTime,
                    measuredValue = measured,
                    dfUsed = dfUsed,
                    concMgPerL = cMgPerL ?: Double.NaN,
                    cumulativeMassMg = Double.NaN,
                    cumulativeMassDisplay = Double.NaN,
                    releasePercent = null,
                    exceeds100 = false,
                    isValid = false
                )
            }
        }
    }

    /**
     * Fits all 4 pharmaceutical release kinetics models when >= 3 valid positive points exist.
     */
    fun fitReleaseModels(
        rows: List<ComputedReleaseRow>,
        geometry: ReleaseGeometry
    ): ReleaseFitSummary {
        val validWithF = rows.filter {
            it.isValid && it.time >= 0.0 && (it.releasePercent ?: 0.0) > 0.0 && it.releasePercent!!.isFinite()
        }
        if (validWithF.size < 3) return ReleaseFitSummary()

        // 1. Zero-Order: F(t) = k0 * t + b
        val zeroOrderFit: ZeroOrderFit? = AdsorptionMathEngine.linearRegression(
            xs = validWithF.map { it.time },
            ys = validWithF.map { it.releasePercent!! }
        )?.let { reg ->
            ZeroOrderFit(
                k0 = reg.slope,
                intercept = reg.intercept,
                rSquared = reg.rSquared,
                validCount = reg.count
            )
        }

        // 2. First-Order: ln(100 - F(t)) = ln(100) - k1 * t  (0 < F < 99.5%)
        val firstOrderPts = validWithF.filter { it.releasePercent!! in 0.0..99.5 && it.releasePercent > 0.0 }
        val firstOrderFit: FirstOrderFit? = if (firstOrderPts.size >= 3) {
            AdsorptionMathEngine.linearRegression(
                xs = firstOrderPts.map { it.time },
                ys = firstOrderPts.map { ln(100.0 - it.releasePercent!!) }
            )?.let { reg ->
                FirstOrderFit(
                    k1 = -reg.slope,
                    intercept = reg.intercept,
                    rSquared = reg.rSquared,
                    validCount = reg.count
                )
            }
        } else null

        // 3. Higuchi: F(t) = kH * sqrt(t) + b
        val higuchiFit: HiguchiFit? = AdsorptionMathEngine.linearRegression(
            xs = validWithF.map { sqrt(it.time) },
            ys = validWithF.map { it.releasePercent!! }
        )?.let { reg ->
            HiguchiFit(
                kH = reg.slope,
                intercept = reg.intercept,
                rSquared = reg.rSquared,
                validCount = reg.count
            )
        }

        // 4. Korsmeyer–Peppas: ln(F/100) = ln(k_KP) + n * ln(t)
        // Prefer standard <= 60% cumulative release window; fallback to < 100% if fewer than 3 early points.
        val kpStandardPts = validWithF.filter { it.time > 0.0 && it.releasePercent!! > 0.0 && it.releasePercent <= 60.0 }
        val kpFallbackPts = validWithF.filter { it.time > 0.0 && it.releasePercent!! > 0.0 && it.releasePercent < 100.0 }
        val (kpPts, usedFallback) = when {
            kpStandardPts.size >= 3 -> kpStandardPts to false
            kpFallbackPts.size >= 3 -> kpFallbackPts to true
            else -> emptyList<ComputedReleaseRow>() to false
        }

        val kpFit: KorsmeyerPeppasFit? = if (kpPts.size >= 3) {
            AdsorptionMathEngine.linearRegression(
                xs = kpPts.map { ln(it.time) },
                ys = kpPts.map { ln(it.releasePercent!! / 100.0) }
            )?.let { reg ->
                val nVal = reg.slope
                val kKp = runCatching { exp(reg.intercept) }.getOrNull()?.takeIf { it.isFinite() } ?: Double.NaN
                KorsmeyerPeppasFit(
                    kKp = kKp,
                    n = nVal,
                    interceptLnK = reg.intercept,
                    rSquared = reg.rSquared,
                    validCount = reg.count,
                    usedFallbackBeyond60 = usedFallback,
                    mechanismLabel = classifyReleaseMechanism(nVal, geometry),
                    geometry = geometry
                )
            }
        } else null

        val candidates = buildList {
            zeroOrderFit?.let { add(ReleaseModelType.ZERO_ORDER to it.rSquared) }
            firstOrderFit?.let { add(ReleaseModelType.FIRST_ORDER to it.rSquared) }
            higuchiFit?.let { add(ReleaseModelType.HIGUCHI to it.rSquared) }
            kpFit?.let { add(ReleaseModelType.KORSMEYER_PEPPAS to it.rSquared) }
        }
        val bestModel = candidates.maxByOrNull { it.second }?.first

        return ReleaseFitSummary(
            zeroOrder = zeroOrderFit,
            firstOrder = firstOrderFit,
            higuchi = higuchiFit,
            korsmeyerPeppas = kpFit,
            bestModel = bestModel
        )
    }

    /**
     * Classifies release mechanism using standard Ritger–Peppas exponent thresholds.
     */
    fun classifyReleaseMechanism(n: Double, geometry: ReleaseGeometry): String {
        if (!n.isFinite()) return "Indeterminate"
        val low = geometry.fickianThreshold
        val high = geometry.caseTwoThreshold
        return when {
            n <= low -> "Fickian Diffusion"
            abs(n - high) <= 0.03 -> "Case-II Transport (Zero-Order)"
            n < high -> "Anomalous / Non-Fickian (Diffusion + Swelling/Erosion)"
            else -> "Super Case-II Transport"
        }
    }

    fun predictZeroOrder(t: Double, fit: ZeroOrderFit): Double =
        (fit.k0 * t + fit.intercept).coerceIn(0.0, 120.0)

    fun predictFirstOrder(t: Double, fit: FirstOrderFit): Double =
        (100.0 - exp(fit.intercept - fit.k1 * t)).coerceIn(0.0, 120.0)

    fun predictHiguchi(t: Double, fit: HiguchiFit): Double? =
        if (t < 0.0) null else (fit.kH * sqrt(t) + fit.intercept).coerceIn(0.0, 120.0)

    fun predictKorsmeyerPeppas(t: Double, fit: KorsmeyerPeppasFit): Double? {
        if (t <= 0.0 || !fit.kKp.isFinite()) return null
        return (100.0 * fit.kKp * t.pow(fit.n)).takeIf { it.isFinite() }?.coerceIn(0.0, 120.0)
    }
}
