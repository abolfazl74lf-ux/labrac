package com.example.ui.calculators.xrd

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class BroadeningModel(val shortLabel: String, val formulaLabel: String) {
    GAUSSIAN("Gaussian", "√(β²_obs − β²_inst)"),
    LORENTZIAN("Lorentzian", "β_obs − β_inst")
}

enum class CrystallinityMethod(val label: String) {
    AREA_RATIO("Area Ratio"),
    SEGAL("Segal Peak-Height")
}

data class ScherrerInputPeak(
    val id: String,
    val twoThetaDeg: Double,
    val fwhmObsDeg: Double,
    val isFromTab1: Boolean = false
)

data class ScherrerPeakResult(
    val id: String,
    val twoThetaDeg: Double,
    val thetaRad: Double,
    val fwhmObsDeg: Double,
    val betaCorrDeg: Double,
    val betaCorrRad: Double,
    val isOverCorrected: Boolean,
    val crystalliteSizeNm: Double?,
    val dislocationDensityM2: Double?,
    val microstrainSingle: Double?,
    val whX: Double,
    val whY: Double
)

data class WilliamsonHallResult(
    val validPeakCount: Int,
    val slope: Double,
    val intercept: Double,
    val rSquared: Double,
    val crystalliteSizeNm: Double?,
    val microstrain: Double?,
    val equationText: String,
    val warningMessage: String?
)

data class ScherrerAnalysisResult(
    val peakResults: List<ScherrerPeakResult>,
    val validCount: Int,
    val overCorrectedCount: Int,
    val meanSizeNm: Double?,
    val sdSizeNm: Double?,
    val meanDislocationM2: Double?,
    val whResult: WilliamsonHallResult?
)

data class CrystallinityResult(
    val method: CrystallinityMethod,
    val ciPct: Double,
    val summaryText: String
)

/**
 * Pure Kotlin microstructure engine for XRD Phase Analyzer Tab 3:
 * - Scherrer crystallite size D (nm), dislocation density δ (lines/m²), single-peak microstrain ε
 * - Gaussian & Lorentzian instrumental broadening subtraction
 * - Uniform Deformation Model (UDM) Williamson–Hall OLS linear regression
 * - Crystallinity Index (Area Ratio & Segal peak-height methods)
 */
object XrdScherrerEngine {

    /**
     * 5 realistic nanocrystalline wurtzite ZnO peaks (Cu Kα, λ = 1.5406 Å)
     * exhibiting D ≈ 25 nm and slight tensile microstrain ε ≈ +0.20% for W–H testing
     * (assuming typical instrumental broadening β_inst ≈ 0.08° Gaussian).
     */
    val SAMPLE_ZNO_WH_PEAKS: List<ScherrerInputPeak> = listOf(
        ScherrerInputPeak(id = "zno_100", twoThetaDeg = 31.77, fwhmObsDeg = 0.47, isFromTab1 = false),
        ScherrerInputPeak(id = "zno_002", twoThetaDeg = 34.42, fwhmObsDeg = 0.48, isFromTab1 = false),
        ScherrerInputPeak(id = "zno_101", twoThetaDeg = 36.25, fwhmObsDeg = 0.49, isFromTab1 = false),
        ScherrerInputPeak(id = "zno_102", twoThetaDeg = 47.54, fwhmObsDeg = 0.56, isFromTab1 = false),
        ScherrerInputPeak(id = "zno_110", twoThetaDeg = 56.60, fwhmObsDeg = 0.61, isFromTab1 = false)
    )

    fun analyze(
        peaks: List<ScherrerInputPeak>,
        wavelengthA: Double,
        shapeFactorK: Double,
        betaInstDeg: Double,
        broadeningModel: BroadeningModel
    ): ScherrerAnalysisResult {
        val safeLambda = wavelengthA.coerceAtLeast(0.05)
        val safeK = shapeFactorK.coerceIn(0.5, 1.5)
        val safeInst = betaInstDeg.coerceAtLeast(0.0)

        val results = peaks.sortedBy { it.twoThetaDeg }.map { pk ->
            val thetaRad = (pk.twoThetaDeg * 0.5) * (PI / 180.0)
            val cosTheta = cos(thetaRad).coerceAtLeast(1e-9)
            val sinTheta = sin(thetaRad).coerceAtLeast(1e-9)
            val tanTheta = tan(thetaRad).coerceAtLeast(1e-9)

            val overCorrected = pk.fwhmObsDeg <= safeInst || pk.fwhmObsDeg <= 0.0
            val betaCorrDeg = if (overCorrected) {
                0.0
            } else {
                when (broadeningModel) {
                    BroadeningModel.GAUSSIAN ->
                        sqrt(max(0.0, pk.fwhmObsDeg * pk.fwhmObsDeg - safeInst * safeInst))
                    BroadeningModel.LORENTZIAN ->
                        max(0.0, pk.fwhmObsDeg - safeInst)
                }
            }
            val betaCorrRad = betaCorrDeg * (PI / 180.0)

            val sizeNm = if (!overCorrected && betaCorrRad > 1e-7) {
                // (K * λ[Å]) / (β[rad] * cosθ) yields Å; divide by 10 for nm
                (safeK * safeLambda) / (betaCorrRad * cosTheta) / 10.0
            } else null

            val dislocationM2 = sizeNm?.takeIf { it > 1e-6 }?.let { dNm ->
                val dMeters = dNm * 1e-9
                1.0 / (dMeters * dMeters)
            }

            val microstrainSingle = if (!overCorrected && betaCorrRad > 1e-7) {
                betaCorrRad / (4.0 * tanTheta)
            } else null

            ScherrerPeakResult(
                id = pk.id,
                twoThetaDeg = pk.twoThetaDeg,
                thetaRad = thetaRad,
                fwhmObsDeg = pk.fwhmObsDeg,
                betaCorrDeg = betaCorrDeg,
                betaCorrRad = betaCorrRad,
                isOverCorrected = overCorrected || sizeNm == null,
                crystalliteSizeNm = sizeNm,
                dislocationDensityM2 = dislocationM2,
                microstrainSingle = microstrainSingle,
                whX = 4.0 * sinTheta,
                whY = betaCorrRad * cosTheta
            )
        }

        val valid = results.filter { !it.isOverCorrected && it.crystalliteSizeNm != null }
        val overCorrectedCount = results.size - valid.size

        val meanSize = if (valid.isNotEmpty()) {
            valid.mapNotNull { it.crystalliteSizeNm }.average()
        } else null

        val sdSize = if (valid.size >= 2 && meanSize != null) {
            val variance = valid.mapNotNull { it.crystalliteSizeNm }
                .sumOf { (it - meanSize) * (it - meanSize) } / (valid.size - 1)
            sqrt(variance)
        } else null

        val meanDislocation = if (valid.isNotEmpty()) {
            valid.mapNotNull { it.dislocationDensityM2 }.average()
        } else null

        val whResult = if (valid.size >= 3) {
            computeWilliamsonHall(valid, safeK, safeLambda)
        } else null

        return ScherrerAnalysisResult(
            peakResults = results,
            validCount = valid.size,
            overCorrectedCount = overCorrectedCount,
            meanSizeNm = meanSize,
            sdSizeNm = sdSize,
            meanDislocationM2 = meanDislocation,
            whResult = whResult
        )
    }

    private fun computeWilliamsonHall(
        validPeaks: List<ScherrerPeakResult>,
        shapeFactorK: Double,
        wavelengthA: Double
    ): WilliamsonHallResult {
        val n = validPeaks.size
        val meanX = validPeaks.sumOf { it.whX } / n
        val meanY = validPeaks.sumOf { it.whY } / n

        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (p in validPeaks) {
            val dx = p.whX - meanX
            val dy = p.whY - meanY
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }

        val slope = if (sxx > 1e-12) sxy / sxx else 0.0
        val intercept = meanY - slope * meanX

        val ssRes = validPeaks.sumOf { p ->
            val pred = slope * p.whX + intercept
            val err = p.whY - pred
            err * err
        }
        val r2 = if (syy > 1e-15) (1.0 - ssRes / syy).coerceIn(0.0, 1.0) else 1.0

        val sizeNm = if (intercept > 1e-7) {
            (shapeFactorK * wavelengthA) / intercept / 10.0
        } else null

        val warning = when {
            intercept <= 0.0 ->
                "Negative or zero intercept (c ≤ 0): D_WH is physically undefined. This suggests instrumental broadening over-correction, peak-width scatter, or anisotropic microstrain."
            intercept < 1e-4 ->
                "Very small positive intercept yields a large crystallite size estimate; verify FWHM and β_inst."
            else -> null
        }

        val sign = if (intercept >= 0.0) "+" else "−"
        val eqText = String.format(
            Locale.US,
            "y = %.5fx %s %.5f  ·  R² = %.3f",
            slope,
            sign,
            abs(intercept),
            r2
        )

        return WilliamsonHallResult(
            validPeakCount = n,
            slope = slope,
            intercept = intercept,
            rSquared = r2,
            crystalliteSizeNm = sizeNm,
            microstrain = slope,
            equationText = eqText,
            warningMessage = warning
        )
    }

    fun calculateAreaRatioCi(ac: Double?, aa: Double?): CrystallinityResult? {
        if (ac == null || aa == null || ac < 0.0 || aa < 0.0) return null
        val total = ac + aa
        if (total <= 1e-9) return null
        val ci = (ac / total * 100.0).coerceIn(0.0, 100.0)
        return CrystallinityResult(
            method = CrystallinityMethod.AREA_RATIO,
            ciPct = ci,
            summaryText = String.format(Locale.US, "CI = %.1f%%  (Ac=%.1f, Aa=%.1f)", ci, ac, aa)
        )
    }

    fun calculateSegalCi(i200: Double?, iAm: Double?): CrystallinityResult? {
        if (i200 == null || iAm == null || i200 <= 1e-9 || iAm < 0.0) return null
        val ci = ((i200 - iAm) / i200 * 100.0).coerceIn(0.0, 100.0)
        return CrystallinityResult(
            method = CrystallinityMethod.SEGAL,
            ciPct = ci,
            summaryText = String.format(Locale.US, "CI = %.1f%%  (I₂₀₀=%.1f, I_am=%.1f)", ci, i200, iAm)
        )
    }

    /**
     * Estimates crystalline area (Ac) and amorphous halo area (Aa) from a raw XY curve
     * using a simple linear endpoint baseline + local-minimum lower envelope approximation.
     * Useful as a quick starting point in the wet-lab Crystallinity card.
     */
    fun estimateAreaRatioFromRawXy(points: List<XrdXyPoint>): Pair<Double, Double>? {
        if (points.size < 10) return null
        val sorted = points.sortedBy { it.twoTheta }
        val baseMin = sorted.minOf { it.intensity }.coerceAtLeast(0.0)
        val shifted = sorted.map { XrdXyPoint(it.twoTheta, (it.intensity - baseMin).coerceAtLeast(0.0)) }

        // Smooth lower envelope (amorphous background approximation) over a wide window (~4°)
        val window = max(4, shifted.size / 16)
        val lowerEnv = DoubleArray(shifted.size) { i ->
            val lo = max(0, i - window)
            val hi = min(shifted.lastIndex, i + window)
            var minVal = shifted[i].intensity
            for (j in lo..hi) {
                if (shifted[j].intensity < minVal) minVal = shifted[j].intensity
            }
            minVal
        }

        var ac = 0.0
        var aa = 0.0
        for (i in 0 until shifted.lastIndex) {
            val dx = (shifted[i + 1].twoTheta - shifted[i].twoTheta).coerceAtLeast(0.0)
            val yTotalAvg = 0.5 * (shifted[i].intensity + shifted[i + 1].intensity)
            val yAmAvg = 0.5 * (lowerEnv[i] + lowerEnv[i + 1])
            val yCrystAvg = max(0.0, yTotalAvg - yAmAvg)
            aa += yAmAvg * dx
            ac += yCrystAvg * dx
        }
        return if (ac + aa > 1e-6) ac to aa else null
    }

    fun formatScientific(value: Double): String = String.format(Locale.US, "%.2e", value)
}
