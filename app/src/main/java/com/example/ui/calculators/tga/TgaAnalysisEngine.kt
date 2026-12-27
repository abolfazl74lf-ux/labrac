package com.example.ui.calculators.tga

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Uniformly resampled thermogram sample with smoothed mass and derivative curves.
 */
data class TgaResampledPoint(
    val temperatureC: Double,
    val rawWeightPct: Double,
    val smoothedWeightPct: Double,
    /** Positive peak convention: -dW/dT in %/°C */
    val negDwDtPerC: Double,
    /** Positive peak convention: -dW/dt in %/min using heating rate β */
    val negDwDtPerMin: Double
) {
    fun dtgValue(convention: TgaDtgConvention): Double = when (convention) {
        TgaDtgConvention.NEG_DW_DT -> negDwDtPerC
        TgaDtgConvention.POS_DW_DT -> -negDwDtPerC
        TgaDtgConvention.NEG_DW_DT_MIN -> negDwDtPerMin
    }
}

/**
 * Complete mathematical analysis output produced by [TgaAnalysisEngine].
 * Also carries global thermal stability benchmarks consumed by Tab 3.
 */
data class TgaAnalysisResult(
    val gridPoints: List<TgaResampledPoint> = emptyList(),
    val steps: List<TgaDegradationStep> = emptyList(),
    val t5PctC: Double? = null,
    val t10PctC: Double? = null,
    val t50PctC: Double? = null,
    val tInitialC: Double = 0.0,
    val tFinalC: Double = 0.0,
    val residualPct: Double? = null,
    val residualMg: Double? = null,
    val aStar: Double? = null,
    val kStar: Double? = null,
    val ipdtC: Double? = null,
    val maxNegDwDtPerC: Double = 0.0,
    val maxNegDwDtPerMin: Double = 0.0
)

/**
 * Pure Kotlin TGA / DTG signal-processing, step-segmentation, and thermal stability engine.
 * Zero Android dependencies so it executes safely on Dispatchers.Default and JVM unit tests.
 */
object TgaAnalysisEngine {

    private const val UNIFORM_GRID_COUNT = 250
    private const val MIN_STEP_HEIGHT_FRACTION = 0.05
    private const val MIN_STEP_SPAN_FRACTION = 0.03

    /**
     * Full pipeline: clean/dedupe -> uniform resample -> smooth -> DTG -> steps -> benchmarks.
     * When [existingSteps] is provided and [autoDetect] is false, preserves user step windows
     * and assignments while recomputing exact ΔW, Δm, T_max, T_onset, and max rates live.
     */
    fun analyze(
        rawPoints: List<TgaDtgPoint>,
        heatingRateCPerMin: Double,
        initialMassMg: Double,
        smoothingLevel: TgaSmoothingLevel = TgaSmoothingLevel.MEDIUM,
        existingSteps: List<TgaDegradationStep> = emptyList(),
        autoDetect: Boolean = existingSteps.isEmpty()
    ): TgaAnalysisResult {
        val beta = heatingRateCPerMin.takeIf { it.isFinite() && it > 0.0 } ?: 10.0
        val m0 = initialMassMg.takeIf { it.isFinite() && it > 0.0 } ?: 10.0

        val cleaned = cleanAndDeduplicate(rawPoints)
        if (cleaned.size < 2) {
            return TgaAnalysisResult()
        }

        val tMin = cleaned.first().first
        val tMax = cleaned.last().first
        if (!tMin.isFinite() || !tMax.isFinite() || tMax - tMin < 1e-3) {
            return TgaAnalysisResult()
        }

        // 1. Uniform resampling (250 evenly spaced points using monotone cubic Hermite)
        val gridT = DoubleArray(UNIFORM_GRID_COUNT) { i ->
            tMin + (i.toDouble() / (UNIFORM_GRID_COUNT - 1)) * (tMax - tMin)
        }
        val rawW = interpolateMonotoneCubic(cleaned, gridT)

        // 2. Smooth curve for clean noise-free derivative while preserving sharp real steps
        val smoothW = applySmoothing(rawW, smoothingLevel)

        // 3. Central-difference derivative DTG = -dW/dT (%/°C) and -dW/dt (%/min)
        val negDwDtRaw = computeCentralDerivative(gridT, smoothW)
        // Mild secondary smoothing on derivative only when smoothing is active to eliminate jaggedness
        val negDwDt = when (smoothingLevel) {
            TgaSmoothingLevel.OFF -> negDwDtRaw
            TgaSmoothingLevel.LIGHT -> applyGaussianSmooth(negDwDtRaw, sigma = 1.0)
            TgaSmoothingLevel.MEDIUM -> applyGaussianSmooth(negDwDtRaw, sigma = 1.6)
            TgaSmoothingLevel.STRONG -> applyGaussianSmooth(negDwDtRaw, sigma = 2.6)
        }

        val gridPoints = ArrayList<TgaResampledPoint>(UNIFORM_GRID_COUNT)
        var maxRate = 0.0
        for (i in 0 until UNIFORM_GRID_COUNT) {
            val r = negDwDt[i].takeIf { it.isFinite() } ?: 0.0
            if (r > maxRate) maxRate = r
            gridPoints.add(
                TgaResampledPoint(
                    temperatureC = gridT[i],
                    rawWeightPct = rawW[i].takeIf { it.isFinite() } ?: rawW.first(),
                    smoothedWeightPct = smoothW[i].takeIf { it.isFinite() } ?: rawW.first(),
                    negDwDtPerC = r,
                    negDwDtPerMin = r * beta
                )
            )
        }

        // 4. Detect or refresh degradation steps
        val steps = if (autoDetect) {
            detectSteps(gridPoints, beta, m0)
        } else {
            existingSteps.mapIndexed { idx, step ->
                computeStepMetrics(
                    stepId = step.id,
                    label = step.label.ifBlank { "Step ${idx + 1}" },
                    tStartInput = step.tStartC,
                    tEndInput = step.tEndC,
                    componentAssignment = step.componentAssignment,
                    grid = gridPoints,
                    beta = beta,
                    initialMassMg = m0
                )
            }.sortedBy { it.tStartC }
        }

        // 5. Global thermal stability benchmarks (T5%, T10%, T50%, Residue, Doyle's IPDT)
        val t5 = interpolateTempAtWeight(gridPoints, 95.0)
        val t10 = interpolateTempAtWeight(gridPoints, 90.0)
        val t50 = interpolateTempAtWeight(gridPoints, 50.0)
        val residualPct = gridPoints.last().smoothedWeightPct.coerceAtLeast(0.0)
        val residualMg = (residualPct / 100.0) * m0

        val ipdt = computeDoyleIpdt(gridPoints)

        return TgaAnalysisResult(
            gridPoints = gridPoints,
            steps = steps,
            t5PctC = t5,
            t10PctC = t10,
            t50PctC = t50,
            tInitialC = tMin,
            tFinalC = tMax,
            residualPct = residualPct,
            residualMg = residualMg,
            aStar = ipdt?.aStar,
            kStar = ipdt?.kStar,
            ipdtC = ipdt?.ipdtC,
            maxNegDwDtPerC = maxRate,
            maxNegDwDtPerMin = maxRate * beta
        )
    }

    /**
     * Automatically segments significant DTG peaks (≥ 5% of max height, valley-separated)
     * into non-overlapping degradation steps with ISO 11358 T_onset and ΔW / Δm.
     */
    fun detectSteps(
        grid: List<TgaResampledPoint>,
        heatingRateCPerMin: Double,
        initialMassMg: Double
    ): List<TgaDegradationStep> {
        if (grid.size < 10) return emptyList()
        val n = grid.size
        val dtg = DoubleArray(n) { max(0.0, grid[it].negDwDtPerC) }
        val maxPeak = dtg.maxOrNull() ?: 0.0
        if (maxPeak < 1e-4) return emptyList()

        val threshold = maxPeak * MIN_STEP_HEIGHT_FRACTION
        val tSpan = (grid.last().temperatureC - grid.first().temperatureC).coerceAtLeast(1.0)
        val minIndexGap = max(4, (n * MIN_STEP_SPAN_FRACTION).toInt())

        // Candidate local maxima above threshold (strictly >= neighbors over window radius 2)
        val rawPeaks = mutableListOf<Int>()
        for (i in 2 until n - 2) {
            val v = dtg[i]
            if (v < threshold) continue
            val isLocalMax = v >= dtg[i - 1] && v >= dtg[i + 1] &&
                v >= dtg[i - 2] && v >= dtg[i + 2] &&
                (v > dtg[i - 1] || v > dtg[i + 1])
            if (isLocalMax) rawPeaks.add(i)
        }

        if (rawPeaks.isEmpty()) {
            // Fallback: pick global max if monotonic drop sits near an edge
            val bestIdx = dtg.indices.maxByOrNull { dtg[it] } ?: return emptyList()
            if (dtg[bestIdx] < threshold) return emptyList()
            rawPeaks.add(bestIdx)
        }

        // Merge overly close peaks or shallow shoulder ripples lacking a real valley between them
        val mergedPeaks = mutableListOf<Int>()
        for (idx in rawPeaks.sortedBy { it }) {
            val prev = mergedPeaks.lastOrNull()
            if (prev == null) {
                mergedPeaks.add(idx)
            } else {
                val valleyIdx = (prev..idx).minByOrNull { dtg[it] } ?: prev
                val valleyHeight = dtg[valleyIdx]
                val smallerPeak = min(dtg[prev], dtg[idx])
                val hasClearValley = valleyHeight < smallerPeak * 0.80
                if (idx - prev >= minIndexGap && hasClearValley) {
                    mergedPeaks.add(idx)
                } else if (dtg[idx] > dtg[prev]) {
                    mergedPeaks[mergedPeaks.lastIndex] = idx
                }
            }
        }

        // Determine boundaries [startIdx, endIdx] at local valleys or baseline crossings
        val baselineCut = maxPeak * 0.025
        val steps = mutableListOf<TgaDegradationStep>()

        mergedPeaks.forEachIndexed { k, peakIdx ->
            val leftLimit = if (k == 0) 0 else {
                ((mergedPeaks[k - 1])..peakIdx).minByOrNull { dtg[it] } ?: 0
            }
            val rightLimit = if (k == mergedPeaks.lastIndex) n - 1 else {
                (peakIdx..(mergedPeaks[k + 1])).minByOrNull { dtg[it] } ?: (n - 1)
            }

            var startIdx = peakIdx
            while (startIdx > leftLimit && dtg[startIdx] > baselineCut) {
                startIdx--
            }
            var endIdx = peakIdx
            while (endIdx < rightLimit && dtg[endIdx] > baselineCut) {
                endIdx++
            }

            // Guarantee non-degenerate window around peak
            if (endIdx - startIdx < 3) {
                startIdx = max(0, peakIdx - 2)
                endIdx = min(n - 1, peakIdx + 2)
            }

            val tStart = grid[startIdx].temperatureC
            val tEnd = grid[endIdx].temperatureC
            if (tEnd - tStart < tSpan * 0.005) return@forEachIndexed

            val step = computeStepMetrics(
                stepId = "step_${k + 1}",
                label = "Step ${steps.size + 1}",
                tStartInput = tStart,
                tEndInput = tEnd,
                componentAssignment = "",
                grid = grid,
                beta = heatingRateCPerMin,
                initialMassMg = initialMassMg
            )
            // Keep real steps (>= 0.8% weight loss)
            if (step.weightLossPct >= 0.8) {
                steps.add(step)
            }
        }

        return steps.mapIndexed { i, s -> s.copy(label = "Step ${i + 1}") }
    }

    /**
     * Computes exact step parameters for a given temperature window [tStartInput, tEndInput],
     * including ISO 11358 extrapolated onset temperature (T_onset).
     */
    fun computeStepMetrics(
        stepId: String,
        label: String,
        tStartInput: Double,
        tEndInput: Double,
        componentAssignment: String,
        grid: List<TgaResampledPoint>,
        beta: Double,
        initialMassMg: Double
    ): TgaDegradationStep {
        if (grid.size < 2) {
            return TgaDegradationStep(
                id = stepId,
                label = label,
                tStartC = tStartInput,
                tEndC = tEndInput,
                componentAssignment = componentAssignment
            )
        }

        val minT = grid.first().temperatureC
        val maxT = grid.last().temperatureC
        val tStart = min(tStartInput, tEndInput).coerceIn(minT, maxT - 0.5)
        val tEnd = max(tStartInput, tEndInput).coerceIn(tStart + 0.5, maxT)

        val startIdx = nearestIndex(grid, tStart)
        val endIdx = nearestIndex(grid, tEnd).coerceAtLeast(startIdx + 1).coerceAtMost(grid.lastIndex)

        var peakIdx = startIdx
        var peakRate = Double.NEGATIVE_INFINITY
        for (i in startIdx..endIdx) {
            val r = grid[i].negDwDtPerC
            if (r > peakRate) {
                peakRate = r
                peakIdx = i
            }
        }
        val safePeakRate = peakRate.coerceAtLeast(0.0)
        val tPeak = grid[peakIdx].temperatureC

        val wStart = interpolateWeightAtTemp(grid, tStart)
        val wEnd = interpolateWeightAtTemp(grid, tEnd)
        val lossPct = (wStart - wEnd).coerceAtLeast(0.0)
        val lossMg = (lossPct / 100.0) * initialMassMg.coerceAtLeast(0.0)

        // ISO 11358 extrapolated onset temperature:
        // Intersect pre-step baseline tangent near tStart with steepest inflection tangent at tPeak.
        val tOnset = computeIso11358Onset(grid, startIdx, peakIdx, tStart, tPeak)

        return TgaDegradationStep(
            id = stepId,
            label = label,
            tStartC = tStart,
            tEndC = tEnd,
            tOnsetC = tOnset,
            tPeakC = tPeak,
            maxRatePerC = safePeakRate,
            maxRatePerMin = safePeakRate * beta,
            startWeightPct = wStart,
            endWeightPct = wEnd,
            weightLossPct = lossPct,
            massLossMg = lossMg,
            componentAssignment = componentAssignment
        )
    }

    /**
     * ISO 11358 tangent intersection for T_onset:
     * Line 1 (baseline): passes through (T_start, W_start) with slope m1 = avg dW/dT in pre-step region
     * Line 2 (inflection): passes through (T_peak, W_peak) with slope m2 = -max(-dW/dT) at peak
     */
    private fun computeIso11358Onset(
        grid: List<TgaResampledPoint>,
        startIdx: Int,
        peakIdx: Int,
        tStart: Double,
        tPeak: Double
    ): Double {
        if (peakIdx <= startIdx) return tStart

        val basePt = grid[startIdx]
        val peakPt = grid[peakIdx]

        // Baseline slope from a short pre-step window (startIdx .. startIdx + up to 5 points)
        val bEnd = min(peakIdx, startIdx + 5)
        val dtBase = grid[bEnd].temperatureC - grid[startIdx].temperatureC
        val mBase = if (dtBase > 1e-4) {
            // Keep baseline gentle so it represents the plateau prior to rapid loss
            ((grid[bEnd].smoothedWeightPct - grid[startIdx].smoothedWeightPct) / dtBase)
                .coerceIn(-0.08, 0.02)
        } else 0.0

        val mInflection = -peakPt.negDwDtPerC
        val denom = mBase - mInflection
        if (abs(denom) < 1e-5 || mInflection >= -1e-5) {
            return tStart + (tPeak - tStart) * 0.35
        }

        // mBase*(T - t0) + w0 = mInflection*(T - tp) + wp
        val tInt = (peakPt.smoothedWeightPct - basePt.smoothedWeightPct + mBase * basePt.temperatureC - mInflection * peakPt.temperatureC) / denom
        return if (tInt.isFinite()) tInt.coerceIn(tStart, tPeak) else tStart + (tPeak - tStart) * 0.35
    }

    /**
     * Returns temperature-aware quick assignment suggestions tailored to a step's T_max (°C).
     */
    fun suggestAssignments(tMaxC: Double): List<String> = when {
        tMaxC < 150.0 -> listOf(
            "Adsorbed Moisture",
            "Free Water",
            "Volatile Solvent"
        )
        tMaxC < 260.0 -> listOf(
            "Bound / Crystal Water",
            "Residual Solvent (DMF/DMSO)",
            "Plasticizer / Additive"
        )
        tMaxC < 480.0 -> listOf(
            "Polymer Backbone",
            "Hydrogel Network",
            "Crosslinker / Side Chains",
            "Organic Linker (MOF)",
            "Cellulose / Polysaccharide"
        )
        else -> listOf(
            "Char Oxidation",
            "Carbonate (−CO₂)",
            "Graphitic Carbon",
            "High-T Decomposition"
        )
    }

    data class IpdtResult(val aStar: Double, val kStar: Double, val ipdtC: Double)

    /**
     * Doyle's Integral Procedural Decomposition Temperature (IPDT):
     * A* = (S1 + S2) / (S1 + S2 + S3)  [total curve area fraction over bounding box]
     * K* = (S1 + S2) / S1
     * IPDT = A* * K* * (Tf - Ti) + Ti
     */
    private fun computeDoyleIpdt(grid: List<TgaResampledPoint>): IpdtResult? {
        if (grid.size < 2) return null
        val ti = grid.first().temperatureC
        val tf = grid.last().temperatureC
        val tSpan = tf - ti
        if (tSpan <= 1e-3) return null

        val wInit = grid.first().smoothedWeightPct.coerceAtLeast(1.0)
        val wFinal = grid.last().smoothedWeightPct.coerceIn(0.0, wInit)
        val totalBoxArea = tSpan * 100.0

        var areaUnderCurve = 0.0
        for (i in 0 until grid.lastIndex) {
            val a = grid[i]
            val b = grid[i + 1]
            val ya = ((a.smoothedWeightPct / wInit) * 100.0).coerceIn(0.0, 100.0)
            val yb = ((b.smoothedWeightPct / wInit) * 100.0).coerceIn(0.0, 100.0)
            areaUnderCurve += 0.5 * (ya + yb) * (b.temperatureC - a.temperatureC)
        }

        val s1PlusS2 = areaUnderCurve.coerceIn(0.0, totalBoxArea)
        val s2 = (wFinal / wInit * 100.0).coerceIn(0.0, 100.0) * tSpan
        val s1 = s1PlusS2 - s2

        val aStar = (s1PlusS2 / totalBoxArea).coerceIn(0.0, 1.0)
        val kStar = if (s1 > 1e-3) (s1PlusS2 / s1).coerceIn(1.0, 25.0) else 1.0
        val ipdt = (aStar * kStar * tSpan + ti).coerceIn(ti, tf * 2.5)
        if (!ipdt.isFinite()) return null
        return IpdtResult(aStar = aStar, kStar = kStar, ipdtC = ipdt)
    }

    private fun cleanAndDeduplicate(rawPoints: List<TgaDtgPoint>): List<Pair<Double, Double>> {
        val valid = rawPoints.filter {
            it.temperatureC.isFinite() && it.weightPct.isFinite()
        }.sortedBy { it.temperatureC }
        if (valid.isEmpty()) return emptyList()

        // Average duplicate temperatures within 1e-4 °C
        val grouped = mutableListOf<Pair<Double, Double>>()
        var i = 0
        while (i < valid.size) {
            val tBase = valid[i].temperatureC
            var sumT = tBase
            var sumW = valid[i].weightPct
            var count = 1
            var j = i + 1
            while (j < valid.size && abs(valid[j].temperatureC - tBase) < 1e-4) {
                sumT += valid[j].temperatureC
                sumW += valid[j].weightPct
                count++
                j++
            }
            grouped.add((sumT / count) to (sumW / count))
            i = j
        }
        return grouped
    }

    /**
     * Fritsch–Carlson monotone cubic Hermite interpolation (no overshoot ringing on steep TGA steps).
     */
    private fun interpolateMonotoneCubic(
        pts: List<Pair<Double, Double>>,
        gridT: DoubleArray
    ): DoubleArray {
        val n = pts.size
        val out = DoubleArray(gridT.size)
        if (n < 3) {
            for (k in gridT.indices) {
                out[k] = linearInterpolate(pts, gridT[k])
            }
            return out
        }

        val dx = DoubleArray(n - 1) { pts[it + 1].first - pts[it].first }
        val delta = DoubleArray(n - 1) {
            if (dx[it] > 1e-9) (pts[it + 1].second - pts[it].second) / dx[it] else 0.0
        }

        val m = DoubleArray(n)
        m[0] = delta[0]
        m[n - 1] = delta[n - 2]
        for (i in 1 until n - 1) {
            m[i] = if (delta[i - 1] * delta[i] <= 0.0) {
                0.0
            } else {
                0.5 * (delta[i - 1] + delta[i])
            }
        }

        // Enforce monotonicity constraint
        for (i in 0 until n - 1) {
            if (abs(delta[i]) < 1e-12) {
                m[i] = 0.0
                m[i + 1] = 0.0
            } else {
                val a = m[i] / delta[i]
                val b = m[i + 1] / delta[i]
                val s = a * a + b * b
                if (s > 9.0) {
                    val tau = 3.0 / kotlin.math.sqrt(s)
                    m[i] = tau * a * delta[i]
                    m[i + 1] = tau * b * delta[i]
                }
            }
        }

        var seg = 0
        for (k in gridT.indices) {
            val x = gridT[k]
            while (seg < n - 2 && x > pts[seg + 1].first) seg++
            val h = dx[seg]
            if (h <= 1e-9) {
                out[k] = pts[seg].second
                continue
            }
            val t = ((x - pts[seg].first) / h).coerceIn(0.0, 1.0)
            val t2 = t * t
            val t3 = t2 * t
            val h00 = 2 * t3 - 3 * t2 + 1
            val h10 = t3 - 2 * t2 + t
            val h01 = -2 * t3 + 3 * t2
            val h11 = t3 - t2
            val y = h00 * pts[seg].second + h10 * h * m[seg] + h01 * pts[seg + 1].second + h11 * h * m[seg + 1]
            out[k] = if (y.isFinite()) y else linearInterpolate(pts, x)
        }
        return out
    }

    private fun linearInterpolate(pts: List<Pair<Double, Double>>, x: Double): Double {
        if (x <= pts.first().first) return pts.first().second
        if (x >= pts.last().first) return pts.last().second
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            if (x in a.first..b.first) {
                val h = b.first - a.first
                if (h <= 1e-9) return a.second
                val f = (x - a.first) / h
                return a.second + f * (b.second - a.second)
            }
        }
        return pts.last().second
    }

    private fun applySmoothing(values: DoubleArray, level: TgaSmoothingLevel): DoubleArray = when (level) {
        TgaSmoothingLevel.OFF -> values.copyOf()
        TgaSmoothingLevel.LIGHT -> applySavitzkyGolay5(values)
        TgaSmoothingLevel.MEDIUM -> applyGaussianSmooth(values, sigma = 2.0)
        TgaSmoothingLevel.STRONG -> applyGaussianSmooth(values, sigma = 4.0)
    }

    /**
     * 5-point Savitzky–Golay quadratic filter: preserves peak heights and sharpness with low lag.
     */
    private fun applySavitzkyGolay5(values: DoubleArray): DoubleArray {
        val n = values.size
        if (n < 5) return values.copyOf()
        val out = values.copyOf()
        for (i in 2 until n - 2) {
            out[i] = (-3.0 * values[i - 2] + 12.0 * values[i - 1] + 17.0 * values[i] +
                12.0 * values[i + 1] - 3.0 * values[i + 2]) / 35.0
        }
        return out
    }

    private fun applyGaussianSmooth(values: DoubleArray, sigma: Double): DoubleArray {
        val n = values.size
        if (n < 3 || sigma <= 0.1) return values.copyOf()
        val radius = (sigma * 3.0).toInt().coerceIn(1, min(14, n / 2))
        val kernel = DoubleArray(radius * 2 + 1) { k ->
            val d = k - radius
            exp(-(d * d) / (2.0 * sigma * sigma))
        }
        val out = DoubleArray(n)
        for (i in 0 until n) {
            var sum = 0.0
            var wSum = 0.0
            for (k in -radius..radius) {
                val idx = (i + k).coerceIn(0, n - 1)
                val wt = kernel[k + radius]
                sum += values[idx] * wt
                wSum += wt
            }
            out[i] = if (wSum > 0.0) sum / wSum else values[i]
        }
        return out
    }

    private fun computeCentralDerivative(gridT: DoubleArray, weight: DoubleArray): DoubleArray {
        val n = gridT.size
        val out = DoubleArray(n)
        if (n < 2) return out
        val dt0 = (gridT[1] - gridT[0]).coerceAtLeast(1e-6)
        out[0] = -(weight[1] - weight[0]) / dt0
        for (i in 1 until n - 1) {
            val dt = (gridT[i + 1] - gridT[i - 1]).coerceAtLeast(1e-6)
            out[i] = -(weight[i + 1] - weight[i - 1]) / dt
        }
        val dtLast = (gridT[n - 1] - gridT[n - 2]).coerceAtLeast(1e-6)
        out[n - 1] = -(weight[n - 1] - weight[n - 2]) / dtLast
        return out
    }

    private fun interpolateTempAtWeight(grid: List<TgaResampledPoint>, targetWeightPct: Double): Double? {
        if (grid.size < 2) return null
        if (grid.first().smoothedWeightPct < targetWeightPct) return null
        for (i in 0 until grid.lastIndex) {
            val a = grid[i]
            val b = grid[i + 1]
            if (a.smoothedWeightPct >= targetWeightPct && b.smoothedWeightPct <= targetWeightPct) {
                val denom = a.smoothedWeightPct - b.smoothedWeightPct
                if (abs(denom) < 1e-9) return a.temperatureC
                val frac = (a.smoothedWeightPct - targetWeightPct) / denom
                return a.temperatureC + frac * (b.temperatureC - a.temperatureC)
            }
        }
        return null
    }

    private fun interpolateWeightAtTemp(grid: List<TgaResampledPoint>, targetT: Double): Double {
        if (targetT <= grid.first().temperatureC) return grid.first().smoothedWeightPct
        if (targetT >= grid.last().temperatureC) return grid.last().smoothedWeightPct
        for (i in 0 until grid.lastIndex) {
            val a = grid[i]
            val b = grid[i + 1]
            if (targetT in a.temperatureC..b.temperatureC) {
                val h = b.temperatureC - a.temperatureC
                if (h <= 1e-9) return a.smoothedWeightPct
                val frac = (targetT - a.temperatureC) / h
                return a.smoothedWeightPct + frac * (b.smoothedWeightPct - a.smoothedWeightPct)
            }
        }
        return grid.last().smoothedWeightPct
    }

    private fun nearestIndex(grid: List<TgaResampledPoint>, targetT: Double): Int {
        var best = 0
        var bestDist = Double.MAX_VALUE
        for (i in grid.indices) {
            val d = abs(grid[i].temperatureC - targetT)
            if (d < bestDist) {
                bestDist = d
                best = i
            }
        }
        return best
    }
}
