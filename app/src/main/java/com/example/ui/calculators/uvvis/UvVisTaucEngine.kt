package com.example.ui.calculators.uvvis

import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Tauc exponent n in (α·hν)^n vs. hν.
 */
enum class TaucTransitionType(
    val chipLabel: String,
    val shortName: String,
    val exponent: Double,
    val exponentFraction: String,
    val superscript: String
) {
    DIRECT_ALLOWED(
        chipLabel = "Direct Allowed (n = 2)",
        shortName = "Direct Allowed",
        exponent = 2.0,
        exponentFraction = "2",
        superscript = "²"
    ),
    INDIRECT_ALLOWED(
        chipLabel = "Indirect Allowed (n = ½)",
        shortName = "Indirect Allowed",
        exponent = 0.5,
        exponentFraction = "½",
        superscript = "¹/²"
    ),
    DIRECT_FORBIDDEN(
        chipLabel = "Direct Forbidden (n = ⅔)",
        shortName = "Direct Forbidden",
        exponent = 2.0 / 3.0,
        exponentFraction = "⅔",
        superscript = "²/³"
    ),
    INDIRECT_FORBIDDEN(
        chipLabel = "Indirect Forbidden (n = ⅓)",
        shortName = "Indirect Forbidden",
        exponent = 1.0 / 3.0,
        exponentFraction = "⅓",
        superscript = "¹/³"
    );

    fun yAxisLabel(quantity: YAxisQuantity): String {
        val factor = if (quantity == YAxisQuantity.REFLECTANCE) "F(R)" else "α"
        return "($factor·hν)$superscript"
    }
}

/**
 * Spectral classification of the optical absorption edge wavelength λg.
 */
enum class SpectralRegion(val label: String, val colorArgb: Long) {
    UV("UV", 0xFF6A1B9A),
    VIOLET("Violet", 0xFF7B1FA2),
    BLUE("Blue", 0xFF1565C0),
    GREEN("Green", 0xFF2E7D32),
    YELLOW("Yellow", 0xFFF9A825),
    ORANGE("Orange", 0xFFEF6C00),
    RED("Red", 0xFFC62828),
    NEAR_IR("Near-IR", 0xFF880E4F);

    companion object {
        fun fromWavelengthNm(lambdaNm: Double): SpectralRegion {
            return when {
                lambdaNm < 380.0 -> UV
                lambdaNm < 450.0 -> VIOLET
                lambdaNm < 495.0 -> BLUE
                lambdaNm < 570.0 -> GREEN
                lambdaNm < 590.0 -> YELLOW
                lambdaNm < 620.0 -> ORANGE
                lambdaNm < 750.0 -> RED
                else -> NEAR_IR
            }
        }
    }
}

/** Quality label derived from the linear fit coefficient of determination R². */
enum class TaucFitQuality(val label: String) {
    EXCELLENT("Excellent"),
    GOOD("Good"),
    REFINE("Refine Range");

    companion object {
        fun fromRSquared(rSquared: Double): TaucFitQuality {
            return when {
                rSquared >= 0.99 -> EXCELLENT
                rSquared >= 0.97 -> GOOD
                else -> REFINE
            }
        }
    }
}

/** Single converted Tauc plot coordinate derived from a digitized UV-Vis sample. */
data class TaucPoint(
    val wavelengthNm: Double,
    val rawYValue: Double,
    val alphaRel: Double,
    val photonEnergyEv: Double,
    val taucY: Double
)

/** Ordinary least-squares linear fit over [eLow, eHigh] in the Tauc plot. */
data class TaucLinearFit(
    val eLow: Double,
    val eHigh: Double,
    val slope: Double,
    val intercept: Double,
    val rSquared: Double,
    val bandGapEv: Double?,
    val absorptionEdgeNm: Double?,
    val pointCount: Int
) {
    val isValid: Boolean
        get() = pointCount >= 2 &&
            slope.isFinite() && slope > 0.0 &&
            intercept.isFinite() &&
            rSquared.isFinite() &&
            bandGapEv != null && bandGapEv.isFinite() && bandGapEv > 0.0

    val quality: TaucFitQuality
        get() = if (isValid) TaucFitQuality.fromRSquared(rSquared) else TaucFitQuality.REFINE
}

/**
 * Pure Kotlin scientific engine for Step 3 of UV-Vis Band Gap:
 * - Converts calibrated (λ, Y) points into photon energy (hν) and Tauc ordinate ((α·hν)^n or (F(R)·hν)^n).
 * - Performs ordinary least-squares regression and extrapolates Eg = -b / m.
 * - Automatically detects the steepest high-R² linear absorption edge window.
 * - Formats scientific reports with optional CSV export for Android Share Sheet.
 */
object UvVisTaucEngine {

    /** Planck's constant × speed of light in eV·nm. */
    const val HC_EV_NM: Double = 1239.84193

    /**
     * Converts digitized `(wavelengthNm, yValue)` points into Tauc plot coordinates sorted by ascending hν.
     */
    fun computeTaucCurve(
        sampledPoints: List<UvVisDataPoint>,
        yAxisQuantity: YAxisQuantity,
        transitionType: TaucTransitionType
    ): List<TaucPoint> {
        if (sampledPoints.isEmpty()) return emptyList()

        return sampledPoints
            .filter { it.wavelengthNm.isFinite() && it.wavelengthNm > 0.0 && it.yValue.isFinite() }
            .map { pt ->
                val hv = HC_EV_NM / pt.wavelengthNm
                val alphaRel = computeAlphaRel(pt.yValue, yAxisQuantity)
                val product = alphaRel * hv
                val taucY = if (product <= 0.0) 0.0 else product.pow(transitionType.exponent)
                TaucPoint(
                    wavelengthNm = pt.wavelengthNm,
                    rawYValue = pt.yValue,
                    alphaRel = alphaRel,
                    photonEnergyEv = hv,
                    taucY = if (taucY.isFinite()) taucY else 0.0
                )
            }
            .sortedBy { it.photonEnergyEv }
    }

    /** Computes relative optical absorption factor α_rel from the selected Y-axis quantity. */
    fun computeAlphaRel(yValue: Double, quantity: YAxisQuantity): Double {
        return when (quantity) {
            YAxisQuantity.ABSORBANCE -> max(yValue, 0.0)
            YAxisQuantity.TRANSMITTANCE -> {
                val t = yValue.coerceIn(0.01, 100.0)
                val a = -log10(t / 100.0)
                max(a, 0.0)
            }
            YAxisQuantity.REFLECTANCE -> {
                val r = (yValue / 100.0).coerceIn(0.001, 0.9999)
                // Kubelka–Munk remission function F(R) = (1 - R)² / (2R)
                ((1.0 - r) * (1.0 - r)) / (2.0 * r)
            }
        }
    }

    /**
     * Fits `y = m * (hν) + b` by ordinary least squares over points inside `[eLow, eHigh]`.
     * Returns null if fewer than 2 points fall inside the window.
     */
    fun fitLinearRegion(
        points: List<TaucPoint>,
        eLow: Double,
        eHigh: Double
    ): TaucLinearFit? {
        val lo = min(eLow, eHigh)
        val hi = max(eLow, eHigh)
        val subset = points.filter { it.photonEnergyEv in lo..hi }
        if (subset.size < 2) return null

        val n = subset.size.toDouble()
        var sumX = 0.0
        var sumY = 0.0
        for (p in subset) {
            sumX += p.photonEnergyEv
            sumY += p.taucY
        }
        val meanX = sumX / n
        val meanY = sumY / n

        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (p in subset) {
            val dx = p.photonEnergyEv - meanX
            val dy = p.taucY - meanY
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }
        if (sxx < 1e-12) return null

        val slope = sxy / sxx
        val intercept = meanY - slope * meanX

        val rSquared = if (syy < 1e-12) {
            0.0
        } else {
            var ssRes = 0.0
            for (p in subset) {
                val pred = slope * p.photonEnergyEv + intercept
                val err = p.taucY - pred
                ssRes += err * err
            }
            (1.0 - ssRes / syy).coerceIn(0.0, 1.0)
        }

        val bandGap = if (slope > 0.0) {
            val eg = -intercept / slope
            if (eg.isFinite() && eg > 0.0) eg else null
        } else {
            null
        }
        val edgeNm = bandGap?.let { HC_EV_NM / it }

        return TaucLinearFit(
            eLow = lo,
            eHigh = hi,
            slope = slope,
            intercept = intercept,
            rSquared = rSquared,
            bandGapEv = bandGap,
            absorptionEdgeNm = edgeNm,
            pointCount = subset.size
        )
    }

    /**
     * Scans from low photon energy upward to detect the first prominent fundamental absorption
     * onset with high linearity (R² >= 0.985), avoiding secondary high-energy UV rises
     * (e.g., hν > 4.2 eV) when a clear primary edge exists at lower energy.
     */
    fun autoFitLinearEdge(points: List<TaucPoint>): Pair<Double, Double>? {
        val sorted = points.sortedBy { it.photonEnergyEv }
        val n = sorted.size
        if (n < 4) {
            return if (n >= 2) sorted.first().photonEnergyEv to sorted.last().photonEnergyEv else null
        }

        val minE = sorted.first().photonEnergyEv
        val maxE = sorted.last().photonEnergyEv
        val eSpan = (maxE - minE).coerceAtLeast(1e-6)
        val maxY = sorted.maxOf { it.taucY }
        val minY = sorted.minOf { it.taucY }
        val ySpan = (maxY - minY).coerceAtLeast(1e-9)

        // Baseline floor from the lowest 12% of photon energies
        val baseCount = max(3, (n * 0.12).toInt()).coerceAtMost(n)
        val baseY = sorted.take(baseCount).map { it.taucY }.sorted()[baseCount / 2]

        // Peak smoothed positive slope across the curve for relative slope scaling
        var peakNormSlope = 1e-6
        val probe = max(3, n / 28)
        for (i in 0 until n - probe) {
            val dx = sorted[i + probe].photonEnergyEv - sorted[i].photonEnergyEv
            val dy = sorted[i + probe].taucY - sorted[i].taucY
            if (dx > 1e-6 && dy > 0.0) {
                val ns = (dy / ySpan) / (dx / eSpan)
                if (ns > peakNormSlope) peakNormSlope = ns
            }
        }

        val minWinPts = max(6, (n * 0.055).toInt()).coerceAtMost(n)
        val maxWinPts = max(minWinPts + 1, (n * 0.30).toInt()).coerceAtMost(n)
        val stepPts = max(1, n / 80)
        val winStep = max(1, (maxWinPts - minWinPts) / 10)

        data class CandidateWindow(
            val eLow: Double,
            val eHigh: Double,
            val slope: Double,
            val normSlope: Double,
            val rSquared: Double,
            val eg: Double,
            val riseFrac: Double,
            val winSize: Int,
            val meanYFrac: Double
        )

        val candidates = mutableListOf<CandidateWindow>()
        var fallbackWindow: Pair<Double, Double>? = null
        var fallbackScore = Double.NEGATIVE_INFINITY

        var winSize = minWinPts
        while (winSize <= maxWinPts) {
            var start = 0
            while (start + winSize <= n) {
                val end = start + winSize - 1
                val sub = sorted.subList(start, end + 1)
                val eLow = sub.first().photonEnergyEv
                val eHigh = sub.last().photonEnergyEv
                val winDy = sub.last().taucY - sub.first().taucY

                if (winDy > 0.0 && (eHigh - eLow) > 1e-5) {
                    val quickNormSlope = (winDy / ySpan) / ((eHigh - eLow) / eSpan)
                    val upperFrac = (sub.last().taucY - minY) / ySpan
                    val lowerFrac = (sub.first().taucY - minY) / ySpan
                    if (upperFrac >= 0.25 && lowerFrac <= 0.72 && quickNormSlope > fallbackScore) {
                        fallbackScore = quickNormSlope
                        fallbackWindow = eLow to eHigh
                    }
                }

                // Skip flat tail & regions that do not rise meaningfully above the baseline floor
                val riseFrac = winDy / ySpan
                val endAboveBase = (sub.last().taucY - baseY) / ySpan
                if (endAboveBase < 0.08 || riseFrac < 0.06) {
                    start += stepPts
                    continue
                }

                val fit = fitLinearRegion(sub, eLow, eHigh)
                if (fit != null && fit.slope > 0.0 && fit.bandGapEv != null) {
                    val eg = fit.bandGapEv
                    val egReasonable = eg >= (minE - 0.35 * eSpan) && eg < eHigh && eg > 0.1
                    val normSlope = (fit.slope * eSpan / ySpan).coerceAtLeast(0.0)
                    val meanYFrac = (sub.sumOf { it.taucY } / sub.size - baseY) / ySpan
                    if (egReasonable && fit.rSquared >= 0.88 && normSlope >= peakNormSlope * 0.18) {
                        candidates.add(
                            CandidateWindow(
                                eLow = eLow,
                                eHigh = eHigh,
                                slope = fit.slope,
                                normSlope = normSlope,
                                rSquared = fit.rSquared,
                                eg = eg,
                                riseFrac = riseFrac,
                                winSize = winSize,
                                meanYFrac = meanYFrac
                            )
                        )
                    }
                }
                start += stepPts
            }
            winSize += winStep
        }

        // Helper: pick the best window inside the lowest-energy prominent onset cluster
        fun pickFundamentalFromPool(minR2: Double, minSlopeRatio: Double): CandidateWindow? {
            val pool = candidates
                .filter { it.rSquared >= minR2 && it.normSlope >= peakNormSlope * minSlopeRatio }
                .sortedBy { it.eLow }
            if (pool.isEmpty()) return null

            // Check if a strong onset exists at lower energy (<= 4.2 eV) even if a steeper UV wall exists later
            val firstOnset = pool.firstOrNull { it.riseFrac >= 0.10 } ?: pool.first()
            val clusterEndE = firstOnset.eLow + max(0.55, eSpan * 0.18)
            val cluster = pool.filter { it.eLow <= clusterEndE && it.eg <= firstOnset.eg + 0.55 }
            if (cluster.isEmpty()) return firstOnset

            return cluster.maxByOrNull { c ->
                val slopeFactor = (c.normSlope / peakNormSlope).coerceIn(0.0, 1.5)
                val r2Weight = c.rSquared.pow(10)
                val spanBonus = 0.75 + 0.65 * c.riseFrac.coerceAtMost(0.75)
                val midEdgeBonus = if (c.meanYFrac in 0.10..0.70) 1.15 else 0.90
                val lengthBonus = 1.0 + (c.winSize.toDouble() / maxWinPts) * 0.22
                r2Weight * (0.30 + slopeFactor) * spanBonus * midEdgeBonus * lengthBonus
            }
        }

        val chosen = pickFundamentalFromPool(minR2 = 0.985, minSlopeRatio = 0.22)
            ?: pickFundamentalFromPool(minR2 = 0.96, minSlopeRatio = 0.20)
            ?: pickFundamentalFromPool(minR2 = 0.90, minSlopeRatio = 0.18)
            ?: pickFundamentalFromPool(minR2 = 0.88, minSlopeRatio = 0.18)

        return chosen?.let { it.eLow to it.eHigh }
            ?: fallbackWindow
            ?: ((minE + eSpan * 0.35) to (minE + eSpan * 0.60))
    }

    /** Formats a concise scientific report with optional CSV table for Android Share Sheet. */
    fun buildShareReport(
        yAxisQuantity: YAxisQuantity,
        transitionType: TaucTransitionType,
        taucPoints: List<TaucPoint>,
        fit: TaucLinearFit?,
        includeCsv: Boolean = true
    ): String {
        val sb = StringBuilder()
        sb.appendLine("UV-Vis Band Gap (Tauc Plot) Report")
        sb.appendLine("──────────────────────────────────")
        sb.appendLine("Quantity: ${yAxisQuantity.chipLabel}")
        sb.appendLine("Transition: ${transitionType.chipLabel}")

        if (fit != null && fit.isValid && fit.bandGapEv != null && fit.absorptionEdgeNm != null) {
            val region = SpectralRegion.fromWavelengthNm(fit.absorptionEdgeNm)
            sb.appendLine(String.format(Locale.US, "Band Gap (Eg): %.3f eV", fit.bandGapEv))
            sb.appendLine(String.format(Locale.US, "Absorption Edge (λg): %.1f nm (%s)", fit.absorptionEdgeNm, region.label))
            sb.appendLine(String.format(Locale.US, "Fit Quality (R²): %.4f (%s)", fit.rSquared, fit.quality.label))
            sb.appendLine(String.format(Locale.US, "Fit Window: %.2f – %.2f eV (%d pts)", fit.eLow, fit.eHigh, fit.pointCount))
            val sign = if (fit.intercept >= 0.0) "+" else "-"
            sb.appendLine(String.format(Locale.US, "Regression: y = %.4f·hν %s %.4f", fit.slope, sign, abs(fit.intercept)))
        } else {
            sb.appendLine("Band Gap (Eg): Not yet fitted (adjust range slider onto rising absorption edge)")
        }

        if (includeCsv && taucPoints.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Data (CSV):")
            sb.appendLine("lambda_nm,y_value,hv_eV,tauc_y")
            for (pt in taucPoints) {
                sb.appendLine(
                    String.format(
                        Locale.US,
                        "%.2f,%.4f,%.4f,%.5f",
                        pt.wavelengthNm,
                        pt.rawYValue,
                        pt.photonEnergyEv,
                        pt.taucY
                    )
                )
            }
        }
        return sb.toString().trimEnd()
    }
}
