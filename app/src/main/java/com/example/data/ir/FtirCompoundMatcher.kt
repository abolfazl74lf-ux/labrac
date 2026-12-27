package com.example.data.ir

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Source mode for FT-IR compound matching in Tab 3.
 */
enum class FtirMatchSourceMode(val label: String, val shortLabel: String) {
    TRACED_CURVE_HQI("From Traced Curve (Best)", "Traced Curve"),
    PHOTO_PINS("From 2D Photo Pins", "2D Pins"),
    RAW_XY_HQI("Raw XY / CSV", "Raw XY")
}

/**
 * Active spectral region weighting modes for FT-IR compound matching.
 */
enum class FtirRegionMode(
    val label: String,
    val chipLabel: String
) {
    FULL_FP_WEIGHTED(
        label = "Full (FP-Weighted)",
        chipLabel = "Full (FP-Weighted)"
    ),
    FINGERPRINT_ONLY(
        label = "Fingerprint Only (400–1500 cm⁻¹)",
        chipLabel = "Fingerprint (400–1500)"
    ),
    FUNCTIONAL_GROUP_ONLY(
        label = "Functional Group (> 1500 cm⁻¹)",
        chipLabel = "Func. Group (> 1500)"
    )
}

/**
 * Single `(wavenumber, intensity)` data point parsed from raw CSV/TXT spectrum text.
 */
data class FtirXyPoint(
    val wavenumber: Float,
    val value: Float
)

/**
 * Parsed raw XY FT-IR spectrum ready for 1st-derivative HQI correlation.
 */
data class FtirParsedXySpectrum(
    val points: List<FtirXyPoint>,
    val detectedTransmittance: Boolean,
    val minWn: Float,
    val maxWn: Float,
    val skippedHeaderLines: Int,
    val sourceLabel: String
)

/**
 * Row in the expandable peak-by-peak comparison table for a candidate match.
 */
data class PeakComparisonRow(
    val refWn: Float,
    val refIntensity: Float,
    val userWn: Float?,
    val deltaWn: Float?,
    val isFingerprint: Boolean,
    val userIntensityPct: Float? = null
) {
    val isMatched: Boolean get() = userWn != null
    val isMajor: Boolean get() = refIntensity >= FtirCompoundMatcher.MAJOR_PEAK_INTENSITY_THRESHOLD
}

/**
 * Ranked compound match result returned by [FtirCompoundMatcher].
 *
 * In 2D Photo Pins mode [hqiPct] is `null` and [scorePct] is the intensity- & fingerprint-weighted score.
 * In Traced Curve mode [hqiPct] holds the lag-tolerant 1st-derivative Pearson HQI % (`bestR` over `{-1,0,+1}` steps)
 * and [scorePct] holds `0.70 * HQI + 0.30 * intensityWeightedPeakAgreement`.
 * In Raw XY mode [hqiPct] holds the exact 1-decimal Pearson 1st-derivative HQI %.
 */
data class FtirMatchResult(
    val compound: FtirReferenceCompound,
    val scorePct: Int,
    val matchedUserPeaks: Int,
    val totalUserPeaks: Int,
    val matchedFingerprintCount: Int,
    val peakMatches: List<PeakComparisonRow>,
    val hqiPct: Float? = null,
    val bestLagCm: Int? = null
)

/**
 * Pure-Kotlin fingerprint-weighted FT-IR peak matcher and 1st-derivative Pearson HQI engine.
 *
 * Designed with zero Android SDK imports so unit tests run directly on the JVM.
 */
object FtirCompoundMatcher {

    const val FINGERPRINT_CUTOFF_CM = 1500f
    const val FINGERPRINT_MIN_CM = 400f
    const val FINGERPRINT_WEIGHT = 1.6
    const val FUNCTIONAL_GROUP_WEIGHT = 1.0
    const val MAJOR_PEAK_INTENSITY_THRESHOLD = 35f
    const val USER_COVERAGE_WEIGHT = 0.72
    const val REF_RECALL_WEIGHT = 0.28
    const val MAX_RESULTS = 40

    // Exact Open Specy asset grid: [500, 3700, 16] -> 200 points (500, 516, ..., 3684 cm⁻¹)
    const val HQI_GRID_START = 500
    const val HQI_GRID_STEP = 16
    const val HQI_GRID_COUNT = 200
    const val HQI_FINGERPRINT_MAX_CM = 1508

    private val DELIMITER_REGEX = Regex("[,;\\t ]+")

    private data class CandidatePair(
        val userIndex: Int,
        val refIndex: Int,
        val delta: Float,
        val signedDelta: Float
    )

    private data class ScoredEntry(
        val result: FtirMatchResult,
        val sortScore: Double,
        val avgAbsDelta: Float
    )

    /**
     * Scores [library] compounds against [userPinWavenumbers] within ±[toleranceCm].
     *
     * When [userPinIntensities] is supplied (from 2D peak pin Y positions), applies:
     * - Pin weighting: `(0.35 + 0.65 * userRelIntensity / 100f)`
     * - Intensity-similarity factor on matches: `1f - 0.45f * |userInt - refInt| / 100f`
     * - Gentle quiet-region penalty for major unpinned reference peaks (`intensity >= 60%`)
     *   in empty spectral regions far from every user pin.
     */
    fun matchCompounds(
        userPinWavenumbers: List<Float>,
        library: List<FtirReferenceCompound>,
        toleranceCm: Float = 25f,
        minWn: Float = 400f,
        maxWn: Float = 4000f,
        regionMode: FtirRegionMode = FtirRegionMode.FULL_FP_WEIGHTED,
        maxResults: Int = MAX_RESULTS,
        userPinIntensities: List<Float>? = null
    ): List<FtirMatchResult> {
        if (library.isEmpty() || userPinWavenumbers.size < 2) return emptyList()

        val tol = toleranceCm.coerceAtLeast(1f)
        val sigma = 0.6 * tol
        val twoSigmaSq = 2.0 * sigma * sigma
        val lo = minOf(minWn, maxWn)
        val hi = maxOf(minWn, maxWn)
        val use2DIntensity = userPinIntensities != null && userPinIntensities.size == userPinWavenumbers.size

        val activeUserIndices = ArrayList<Int>(userPinWavenumbers.size)
        for (i in userPinWavenumbers.indices) {
            if (isInActiveRegion(userPinWavenumbers[i], regionMode)) {
                activeUserIndices.add(i)
            }
        }
        if (activeUserIndices.isEmpty()) return emptyList()

        val activeUserPins = ArrayList<Float>(activeUserIndices.size)
        val activeUserInts = FloatArray(activeUserIndices.size)
        val userWeights = DoubleArray(activeUserIndices.size)
        for (idx in activeUserIndices.indices) {
            val origIdx = activeUserIndices[idx]
            val wn = userPinWavenumbers[origIdx]
            activeUserPins.add(wn)
            val relInt = if (use2DIntensity) {
                userPinIntensities!![origIdx].coerceIn(0f, 100f)
            } else {
                100f
            }
            activeUserInts[idx] = relInt
            val intWeight = if (use2DIntensity) (0.35 + 0.65 * (relInt / 100.0)) else 1.0
            userWeights[idx] = regionWeight(wn, regionMode) * intWeight
        }
        val totalUserWeight = userWeights.sum()
        if (totalUserWeight <= 0.0) return emptyList()

        val quietGapCm = max(tol * 2.5f, 140f)
        val scored = ArrayList<ScoredEntry>(minOf(library.size, 256))

        for (compound in library) {
            val allPeaks = compound.peaks
            if (allPeaks.isEmpty()) continue

            val activeRefIndices = ArrayList<Int>(allPeaks.size)
            for (r in allPeaks.indices) {
                if (isInActiveRegion(allPeaks[r].wavenumber, regionMode)) {
                    activeRefIndices.add(r)
                }
            }
            if (activeRefIndices.isEmpty()) continue

            val pairs = ArrayList<CandidatePair>()
            for (u in activeUserPins.indices) {
                val uWn = activeUserPins[u]
                for (rPos in activeRefIndices.indices) {
                    val refPeak = allPeaks[activeRefIndices[rPos]]
                    val signed = uWn - refPeak.wavenumber
                    val d = abs(signed)
                    if (d <= tol) {
                        pairs.add(CandidatePair(u, rPos, d, signed))
                    }
                }
            }
            if (pairs.isEmpty()) continue

            if (pairs.size > 1) {
                pairs.sortBy { it.delta }
            }

            val userMatched = BooleanArray(activeUserPins.size)
            val refMatched = BooleanArray(activeRefIndices.size)
            val matchedRefToUser = IntArray(activeRefIndices.size) { -1 }
            val matchedRefCloseness = DoubleArray(activeRefIndices.size)
            val matchedRefDelta = FloatArray(activeRefIndices.size)

            var weightedUserScoreSum = 0.0
            var matchedCount = 0
            var matchedFpCount = 0
            var sumAbsDelta = 0f

            for (pair in pairs) {
                if (userMatched[pair.userIndex] || refMatched[pair.refIndex]) continue
                userMatched[pair.userIndex] = true
                refMatched[pair.refIndex] = true

                val closeness = exp(-(pair.delta.toDouble() * pair.delta.toDouble()) / twoSigmaSq)
                val refPeak = allPeaks[activeRefIndices[pair.refIndex]]
                val intSim = if (use2DIntensity) {
                    (1.0 - 0.45 * abs(activeUserInts[pair.userIndex] - refPeak.intensity) / 100.0).coerceIn(0.55, 1.0)
                } else {
                    1.0
                }
                val uWn = activeUserPins[pair.userIndex]

                weightedUserScoreSum += userWeights[pair.userIndex] * closeness * intSim
                matchedRefToUser[pair.refIndex] = pair.userIndex
                matchedRefCloseness[pair.refIndex] = closeness * intSim
                matchedRefDelta[pair.refIndex] = pair.signedDelta
                matchedCount++
                sumAbsDelta += pair.delta
                if (uWn <= FINGERPRINT_CUTOFF_CM) {
                    matchedFpCount++
                }
            }

            if (matchedCount == 0) continue

            val userCoverage = (weightedUserScoreSum / totalUserWeight).coerceIn(0.0, 1.0)

            var majorRefWeightSum = 0.0
            var matchedMajorRefWeightSum = 0.0
            var unpinnedQuietMajorCount = 0
            for (rPos in activeRefIndices.indices) {
                val refPeak = allPeaks[activeRefIndices[rPos]]
                val inBounds = refPeak.wavenumber in lo..hi
                if (inBounds && refPeak.intensity >= MAJOR_PEAK_INTENSITY_THRESHOLD) {
                    val w = refPeak.intensity.toDouble()
                    majorRefWeightSum += w
                    if (refMatched[rPos]) {
                        matchedMajorRefWeightSum += w * matchedRefCloseness[rPos]
                    } else if (use2DIntensity && refPeak.intensity >= 60f) {
                        val nearestUserDist = activeUserPins.minOfOrNull { abs(it - refPeak.wavenumber) } ?: Float.MAX_VALUE
                        if (nearestUserDist > quietGapCm) {
                            unpinnedQuietMajorCount++
                        }
                    }
                }
            }

            val refMajorRecall = if (majorRefWeightSum > 0.0) {
                (matchedMajorRefWeightSum / majorRefWeightSum).coerceIn(0.0, 1.0)
            } else {
                userCoverage
            }

            // Gentle quiet-region penalty when a compound predicts strong bands (≥60%) where the user pinned nothing
            val quietPenalty = if (use2DIntensity && unpinnedQuietMajorCount > 0) {
                (1.0 - minOf(0.28, unpinnedQuietMajorCount * 0.07))
            } else {
                1.0
            }

            val rawScore = (USER_COVERAGE_WEIGHT * userCoverage + REF_RECALL_WEIGHT * refMajorRecall) * 100.0 * quietPenalty
            val scorePct = rawScore.roundToInt().coerceIn(0, 100)
            if (scorePct <= 0) continue

            val rows = ArrayList<PeakComparisonRow>(activeRefIndices.size)
            for (rPos in activeRefIndices.indices) {
                val refPeak = allPeaks[activeRefIndices[rPos]]
                val uIdx = matchedRefToUser[rPos]
                rows.add(
                    PeakComparisonRow(
                        refWn = refPeak.wavenumber,
                        refIntensity = refPeak.intensity,
                        userWn = if (uIdx >= 0) activeUserPins[uIdx] else null,
                        deltaWn = if (uIdx >= 0) matchedRefDelta[rPos] else null,
                        isFingerprint = refPeak.wavenumber <= FINGERPRINT_CUTOFF_CM,
                        userIntensityPct = if (uIdx >= 0 && use2DIntensity) activeUserInts[uIdx] else null
                    )
                )
            }
            rows.sortByDescending { it.refWn }

            scored.add(
                ScoredEntry(
                    result = FtirMatchResult(
                        compound = compound,
                        scorePct = scorePct,
                        matchedUserPeaks = matchedCount,
                        totalUserPeaks = activeUserPins.size,
                        matchedFingerprintCount = matchedFpCount,
                        peakMatches = rows,
                        hqiPct = null
                    ),
                    sortScore = rawScore,
                    avgAbsDelta = sumAbsDelta / matchedCount
                )
            )
        }

        scored.sortWith(
            compareByDescending<ScoredEntry> { it.result.scorePct }
                .thenByDescending { it.result.matchedUserPeaks }
                .thenByDescending { it.result.matchedFingerprintCount }
                .thenBy { it.avgAbsDelta }
                .thenBy { it.result.compound.name.lowercase(Locale.US) }
        )

        return scored.take(maxResults.coerceAtLeast(1)).map { it.result }
    }

    /**
     * Parses pasted 2-column CSV/TXT/TSV FT-IR spectrum data (`wavenumber, %T or A`).
     * Auto-skips headers/comments, sorts ascending by wavenumber, and auto-detects Transmittance vs Absorbance.
     */
    fun parseRawXySpectrum(
        rawText: String,
        sourceLabel: String = "Pasted XY"
    ): FtirParsedXySpectrum? {
        if (rawText.isBlank()) return null

        val grouped = LinkedHashMap<Float, Pair<Double, Int>>(256)
        var skippedHeaders = 0

        rawText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";") || line.startsWith("//")) {
                return@forEach
            }
            val tokens = line.split(DELIMITER_REGEX).filter { it.isNotEmpty() }
            if (tokens.size < 2) {
                skippedHeaders++
                return@forEach
            }
            val wn = tokens[0].toFloatOrNull()
            val y = tokens[1].toFloatOrNull()
            if (wn == null || y == null || !wn.isFinite() || !y.isFinite()) {
                skippedHeaders++
                return@forEach
            }
            if (wn < 100f || wn > 8000f) return@forEach

            val existing = grouped[wn]
            if (existing == null) {
                grouped[wn] = y.toDouble() to 1
            } else {
                grouped[wn] = (existing.first + y.toDouble()) to (existing.second + 1)
            }
        }

        if (grouped.size < 8) return null

        val points = grouped.entries
            .map { (wn, acc) -> FtirXyPoint(wn, (acc.first / acc.second).toFloat()) }
            .sortedBy { it.wavenumber }

        val minWn = points.first().wavenumber
        val maxWn = points.last().wavenumber
        if (maxWn - minWn < 100f) return null

        val sortedY = points.map { it.value }.sorted()
        val yMin = sortedY.first()
        val yMax = sortedY.last()
        val median = if (sortedY.size % 2 == 1) {
            sortedY[sortedY.size / 2]
        } else {
            (sortedY[sortedY.size / 2 - 1] + sortedY[sortedY.size / 2]) * 0.5f
        }
        val span = (yMax - yMin).coerceAtLeast(1e-6f)
        val medianRel = (median - yMin) / span
        val detectedTransmittance = medianRel > 0.72f

        return FtirParsedXySpectrum(
            points = points,
            detectedTransmittance = detectedTransmittance,
            minWn = minWn,
            maxWn = maxWn,
            skippedHeaderLines = skippedHeaders,
            sourceLabel = sourceLabel
        )
    }

    /**
     * Converts a parsed raw XY spectrum into normalized absorbance (`0..100`) interpolated onto the
     * exact library grid (`500..3684 cm⁻¹`, step `16`, `200` points) and computes its central
     * finite-difference 1st derivative (`d1`).
     */
    fun computeNormalizedAbsorbanceGrid(
        spectrum: FtirParsedXySpectrum
    ): Pair<DoubleArray, BooleanArray> {
        val pts = spectrum.points
        val yMax = pts.maxOf { it.value }
        val isPercentT = spectrum.detectedTransmittance && yMax > 1.5f

        val absorbance = DoubleArray(pts.size) { i ->
            val raw = pts[i].value
            if (spectrum.detectedTransmittance) {
                val tFrac = (if (isPercentT) raw / 100f else raw).coerceIn(0.001f, 1.25f)
                -log10(tFrac.toDouble())
            } else {
                raw.toDouble()
            }
        }

        val aMin = absorbance.minOrNull() ?: 0.0
        val aMax = absorbance.maxOrNull() ?: 1.0
        val aSpan = (aMax - aMin).coerceAtLeast(1e-9)
        for (i in absorbance.indices) {
            absorbance[i] = ((absorbance[i] - aMin) / aSpan) * 100.0
        }

        val gridY = DoubleArray(HQI_GRID_COUNT)
        val valid = BooleanArray(HQI_GRID_COUNT)
        val minWn = pts.first().wavenumber
        val maxWn = pts.last().wavenumber

        var seg = 0
        for (g in 0 until HQI_GRID_COUNT) {
            val targetWn = (HQI_GRID_START + g * HQI_GRID_STEP).toFloat()
            if (targetWn < minWn || targetWn > maxWn) {
                gridY[g] = if (targetWn < minWn) absorbance.first() else absorbance.last()
                valid[g] = false
                continue
            }
            valid[g] = true
            while (seg < pts.size - 2 && pts[seg + 1].wavenumber < targetWn) {
                seg++
            }
            val p0 = pts[seg]
            val p1 = pts[(seg + 1).coerceAtMost(pts.lastIndex)]
            val dx = (p1.wavenumber - p0.wavenumber).toDouble()
            val t = if (abs(dx) < 1e-6) 0.0 else ((targetWn - p0.wavenumber) / dx).coerceIn(0.0, 1.0)
            gridY[g] = absorbance[seg] + t * (absorbance[(seg + 1).coerceAtMost(pts.lastIndex)] - absorbance[seg])
        }

        return gridY to valid
    }

    /**
     * Computes central finite-difference 1st derivative (`d1`) matching Open Specy preprocessing.
     */
    fun computeFirstDerivative(y: DoubleArray): DoubleArray {
        val n = y.size
        val d1 = DoubleArray(n)
        if (n < 2) return d1
        d1[0] = y[1] - y[0]
        for (i in 1 until n - 1) {
            d1[i] = (y[i + 1] - y[i - 1]) * 0.5
        }
        d1[n - 1] = y[n - 1] - y[n - 2]
        return d1
    }

    /**
     * Ranks library compounds against a raw XY FT-IR spectrum using exact 1st-derivative Pearson
     * correlation (`HQI % = max(0, r) × 100`) respecting [regionMode].
     */
    fun matchFullSpectrumHqi(
        spectrum: FtirParsedXySpectrum,
        library: List<FtirReferenceCompound>,
        regionMode: FtirRegionMode = FtirRegionMode.FULL_FP_WEIGHTED,
        toleranceCm: Float = 25f,
        maxResults: Int = MAX_RESULTS
    ): List<FtirMatchResult> {
        if (library.isEmpty()) return emptyList()

        val (gridY, validGrid) = computeNormalizedAbsorbanceGrid(spectrum)
        val userD1 = computeFirstDerivative(gridY)
        val userPeaks = extractLocalPeakWavenumbers(gridY, validGrid)

        // Precompute active mask indices for ultra-fast correlation across 4,487+ compounds.
        val activeIndices = ArrayList<Int>(HQI_GRID_COUNT)
        for (i in 0 until HQI_GRID_COUNT) {
            if (!validGrid[i]) continue
            // Exclude edge derivatives when adjacent grid point is invalid
            if (i > 0 && !validGrid[i - 1]) continue
            if (i < HQI_GRID_COUNT - 1 && !validGrid[i + 1]) continue
            val wn = HQI_GRID_START + i * HQI_GRID_STEP
            val inMask = when (regionMode) {
                FtirRegionMode.FULL_FP_WEIGHTED -> true
                FtirRegionMode.FINGERPRINT_ONLY -> wn <= HQI_FINGERPRINT_MAX_CM
                FtirRegionMode.FUNCTIONAL_GROUP_ONLY -> wn >= HQI_FINGERPRINT_MAX_CM
            }
            if (inMask) activeIndices.add(i)
        }
        if (activeIndices.size < 10) return emptyList()

        var sumU = 0.0
        for (idx in activeIndices) {
            sumU += userD1[idx]
        }
        val meanU = sumU / activeIndices.size
        var varU = 0.0
        val centeredU = DoubleArray(activeIndices.size)
        for (k in activeIndices.indices) {
            val d = userD1[activeIndices[k]] - meanU
            centeredU[k] = d
            varU += d * d
        }
        if (varU <= 1e-12) return emptyList()

        val scored = ArrayList<ScoredEntry>(minOf(library.size, 256))
        val tol = toleranceCm.coerceAtLeast(1f)

        for (compound in library) {
            val refD1 = compound.d1 ?: continue
            if (refD1.size != HQI_GRID_COUNT) continue

            var sumR = 0.0
            for (idx in activeIndices) {
                sumR += refD1[idx].toDouble()
            }
            val meanR = sumR / activeIndices.size

            var cov = 0.0
            var varR = 0.0
            for (k in activeIndices.indices) {
                val dr = refD1[activeIndices[k]].toDouble() - meanR
                cov += centeredU[k] * dr
                varR += dr * dr
            }
            if (varR <= 1e-12) continue

            val r = cov / sqrt(varU * varR)
            val hqi = (max(0.0, r) * 100.0).coerceIn(0.0, 100.0)
            if (hqi < 5.0) continue

            val rows = buildComparisonRowsFromExtractedPeaks(
                refPeaks = compound.peaks,
                userPeaks = userPeaks,
                toleranceCm = tol,
                regionMode = regionMode
            )
            val matchedCount = rows.count { it.isMatched }
            val matchedFpCount = rows.count { it.isMatched && it.isFingerprint }

            scored.add(
                ScoredEntry(
                    result = FtirMatchResult(
                        compound = compound,
                        scorePct = hqi.roundToInt().coerceIn(0, 100),
                        matchedUserPeaks = matchedCount,
                        totalUserPeaks = rows.size.coerceAtLeast(matchedCount),
                        matchedFingerprintCount = matchedFpCount,
                        peakMatches = rows,
                        hqiPct = hqi.toFloat()
                    ),
                    sortScore = hqi,
                    avgAbsDelta = 0f
                )
            )
        }

        scored.sortWith(
            compareByDescending<ScoredEntry> { it.sortScore }
                .thenByDescending { it.result.matchedFingerprintCount }
                .thenBy { it.result.compound.name.lowercase(Locale.US) }
        )

        return scored.take(maxResults.coerceAtLeast(1)).map { it.result }
    }

    /**
     * Hand-trace resilient **Traced Curve HQI** matcher:
     * 1. Converts traced `(wavenumber, Y)` polyline into normalized absorption `0..100`
     *    (inverting `%T` via `yMax - y`, subtracting 5th-percentile baseline).
     * 2. Smoothly interpolates onto the exact Open Specy library grid (`500..3684 cm⁻¹`, step `16`, `200` pts).
     * 3. Computes central 1st derivative `d1` and gently smooths with `[0.25, 0.5, 0.25]`.
     * 4. Computes **lag-tolerant Pearson HQI** across lags `{-1, 0, +1}` grid steps (`±16 cm⁻¹`),
     *    taking `bestR = max(r(-1), r(0), r(+1))`.
     * 5. Combines into composite score (`0–100%`):
     *    `0.70 * max(0, bestR) * 100 + 0.30 * intensityWeightedPeakAgreement`.
     */
    fun matchTracedCurve(
        tracedPoints: List<IrCurvePoint>,
        isTransmittance: Boolean,
        yMaxVal: Float,
        library: List<FtirReferenceCompound>,
        regionMode: FtirRegionMode = FtirRegionMode.FULL_FP_WEIGHTED,
        toleranceCm: Float = 32f,
        maxResults: Int = MAX_RESULTS
    ): List<FtirMatchResult> {
        if (library.isEmpty() || tracedPoints.size < 6) return emptyList()

        val sorted = tracedPoints
            .filter { it.wavenumber.isFinite() && it.yValue.isFinite() }
            .sortedBy { it.wavenumber }
        if (sorted.size < 6) return emptyList()

        val normPts = IrSplineEngine.toNormalizedAbsorptionPoints(
            points = sorted,
            isTransmittance = isTransmittance,
            yMaxVal = yMaxVal
        )
        if (normPts.size < 6) return emptyList()

        val minWn = normPts.first().first
        val maxWn = normPts.last().first
        if (maxWn - minWn < 80f) return emptyList()

        // Interpolate onto exact library grid 500..3684 cm⁻¹ (step 16, 200 pts)
        val gridY = DoubleArray(HQI_GRID_COUNT)
        val valid = BooleanArray(HQI_GRID_COUNT)
        var seg = 0
        for (g in 0 until HQI_GRID_COUNT) {
            val targetWn = (HQI_GRID_START + g * HQI_GRID_STEP).toFloat()
            if (targetWn < minWn || targetWn > maxWn) {
                gridY[g] = if (targetWn < minWn) normPts.first().second else normPts.last().second
                valid[g] = false
                continue
            }
            valid[g] = true
            while (seg < normPts.size - 2 && normPts[seg + 1].first < targetWn) seg++
            val p0 = normPts[seg]
            val p1 = normPts[(seg + 1).coerceAtMost(normPts.lastIndex)]
            val dx = (p1.first - p0.first).toDouble()
            val t = if (abs(dx) < 1e-6) 0.0 else ((targetWn - p0.first) / dx).coerceIn(0.0, 1.0)
            gridY[g] = p0.second + t * (p1.second - p0.second)
        }

        // Compute central 1st derivative and smooth gently with [0.25, 0.5, 0.25]
        val rawD1 = computeFirstDerivative(gridY)
        val smoothD1 = DoubleArray(HQI_GRID_COUNT) { i ->
            when {
                !valid[i] -> 0.0
                i == 0 || i == HQI_GRID_COUNT - 1 || !valid[i - 1] || !valid[i + 1] -> rawD1[i]
                else -> 0.25 * rawD1[i - 1] + 0.5 * rawD1[i] + 0.25 * rawD1[i + 1]
            }
        }

        // Auto-detect strong peaks from the traced curve for intensity cosine agreement
        val userDetectedPeaks = ArrayList<Pair<Float, Float>>(24)
        for (i in 1 until HQI_GRID_COUNT - 1) {
            if (!valid[i] || !valid[i - 1] || !valid[i + 1]) continue
            val v = gridY[i]
            if (v >= 12.0 && v >= gridY[i - 1] && v >= gridY[i + 1] && (v > gridY[i - 1] || v > gridY[i + 1])) {
                userDetectedPeaks.add((HQI_GRID_START + i * HQI_GRID_STEP).toFloat() to v.toFloat())
            }
        }
        val activeUserPeaks = userDetectedPeaks.filter { isInActiveRegion(it.first, regionMode) }

        val activeIndices = ArrayList<Int>(HQI_GRID_COUNT)
        for (i in 0 until HQI_GRID_COUNT) {
            if (!valid[i]) continue
            if (i > 0 && !valid[i - 1]) continue
            if (i < HQI_GRID_COUNT - 1 && !valid[i + 1]) continue
            val wn = HQI_GRID_START + i * HQI_GRID_STEP
            val inMask = when (regionMode) {
                FtirRegionMode.FULL_FP_WEIGHTED -> true
                FtirRegionMode.FINGERPRINT_ONLY -> wn <= HQI_FINGERPRINT_MAX_CM
                FtirRegionMode.FUNCTIONAL_GROUP_ONLY -> wn >= HQI_FINGERPRINT_MAX_CM
            }
            if (inMask) activeIndices.add(i)
        }
        if (activeIndices.size < 8) return emptyList()

        val tol = toleranceCm.coerceAtLeast(16f)
        val lags = intArrayOf(-1, 0, 1)
        val scored = ArrayList<ScoredEntry>(minOf(library.size, 256))

        for (compound in library) {
            val refD1 = compound.d1
            val hqiBest: Double
            val bestLagStep: Int

            if (refD1 != null && refD1.size == HQI_GRID_COUNT) {
                var bestR = Double.NEGATIVE_INFINITY
                var chosenLag = 0
                for (lag in lags) {
                    var sumU = 0.0
                    var sumR = 0.0
                    var count = 0
                    for (idx in activeIndices) {
                        val rIdx = idx + lag
                        if (rIdx !in 0 until HQI_GRID_COUNT) continue
                        sumU += smoothD1[idx]
                        sumR += refD1[rIdx].toDouble()
                        count++
                    }
                    if (count < 8) continue
                    val meanU = sumU / count
                    val meanR = sumR / count
                    var cov = 0.0
                    var varU = 0.0
                    var varR = 0.0
                    for (idx in activeIndices) {
                        val rIdx = idx + lag
                        if (rIdx !in 0 until HQI_GRID_COUNT) continue
                        val du = smoothD1[idx] - meanU
                        val dr = refD1[rIdx].toDouble() - meanR
                        cov += du * dr
                        varU += du * du
                        varR += dr * dr
                    }
                    if (varU <= 1e-12 || varR <= 1e-12) continue
                    val r = cov / sqrt(varU * varR)
                    if (r > bestR) {
                        bestR = r
                        chosenLag = lag
                    }
                }
                hqiBest = if (bestR.isFinite()) (max(0.0, bestR) * 100.0).coerceIn(0.0, 100.0) else 0.0
                bestLagStep = chosenLag
            } else {
                hqiBest = 0.0
                bestLagStep = 0
            }

            // Intensity-weighted peak cosine agreement (0..100%)
            val activeRefPeaks = compound.peaks.filter { isInActiveRegion(it.wavenumber, regionMode) && it.wavenumber in minWn..maxWn }
            val peakAgreementPct = computeIntensityWeightedPeakAgreement(
                userPeaks = activeUserPeaks,
                refPeaks = activeRefPeaks,
                toleranceCm = tol
            )

            // Composite score: 0.70 * max(0, bestR) * 100 + 0.30 * intensityWeightedPeakAgreement
            val composite = if (refD1 != null && refD1.size == HQI_GRID_COUNT) {
                (0.70 * hqiBest + 0.30 * peakAgreementPct).coerceIn(0.0, 100.0)
            } else {
                peakAgreementPct.coerceIn(0.0, 100.0)
            }
            if (composite < 8.0) continue

            val rows = activeRefPeaks.map { ref ->
                val closest = activeUserPeaks.minByOrNull { abs(it.first - ref.wavenumber) }
                val matched = closest?.takeIf { abs(it.first - ref.wavenumber) <= tol }
                PeakComparisonRow(
                    refWn = ref.wavenumber,
                    refIntensity = ref.intensity,
                    userWn = matched?.first,
                    deltaWn = matched?.let { it.first - ref.wavenumber },
                    isFingerprint = ref.wavenumber <= FINGERPRINT_CUTOFF_CM,
                    userIntensityPct = matched?.second
                )
            }.sortedByDescending { it.refWn }

            val matchedCount = rows.count { it.isMatched }
            val matchedFpCount = rows.count { it.isMatched && it.isFingerprint }

            scored.add(
                ScoredEntry(
                    result = FtirMatchResult(
                        compound = compound,
                        scorePct = composite.roundToInt().coerceIn(0, 100),
                        matchedUserPeaks = matchedCount,
                        totalUserPeaks = rows.size.coerceAtLeast(matchedCount),
                        matchedFingerprintCount = matchedFpCount,
                        peakMatches = rows,
                        hqiPct = hqiBest.toFloat(),
                        bestLagCm = bestLagStep * HQI_GRID_STEP
                    ),
                    sortScore = composite,
                    avgAbsDelta = 0f
                )
            )
        }

        scored.sortWith(
            compareByDescending<ScoredEntry> { it.sortScore }
                .thenByDescending { it.result.hqiPct ?: 0f }
                .thenByDescending { it.result.matchedFingerprintCount }
                .thenBy { it.result.compound.name.lowercase(Locale.US) }
        )
        return scored.take(maxResults.coerceAtLeast(1)).map { it.result }
    }

    /**
     * Intensity cosine similarity between auto-detected traced-curve peaks and reference compound peaks.
     */
    private fun computeIntensityWeightedPeakAgreement(
        userPeaks: List<Pair<Float, Float>>,
        refPeaks: List<FtirRefPeak>,
        toleranceCm: Float
    ): Double {
        if (userPeaks.isEmpty() || refPeaks.isEmpty()) return 0.0
        val uNormSq = userPeaks.sumOf { (it.second.toDouble()) * (it.second.toDouble()) }
        val rNormSq = refPeaks.sumOf { (it.intensity.toDouble()) * (it.intensity.toDouble()) }
        if (uNormSq <= 1e-6 || rNormSq <= 1e-6) return 0.0

        val pairs = ArrayList<CandidatePair>()
        for (u in userPeaks.indices) {
            for (r in refPeaks.indices) {
                val signed = userPeaks[u].first - refPeaks[r].wavenumber
                val d = abs(signed)
                if (d <= toleranceCm) {
                    pairs.add(CandidatePair(u, r, d, signed))
                }
            }
        }
        if (pairs.isEmpty()) return 0.0
        pairs.sortBy { it.delta }

        val uUsed = BooleanArray(userPeaks.size)
        val rUsed = BooleanArray(refPeaks.size)
        val sigma = 0.7 * toleranceCm
        val twoSigmaSq = 2.0 * sigma * sigma
        var dot = 0.0
        for (p in pairs) {
            if (uUsed[p.userIndex] || rUsed[p.refIndex]) continue
            uUsed[p.userIndex] = true
            rUsed[p.refIndex] = true
            val closeness = exp(-(p.delta.toDouble() * p.delta.toDouble()) / twoSigmaSq)
            dot += userPeaks[p.userIndex].second.toDouble() * refPeaks[p.refIndex].intensity.toDouble() * closeness
        }
        return ((dot / sqrt(uNormSq * rNormSq)) * 100.0).coerceIn(0.0, 100.0)
    }

    private fun extractLocalPeakWavenumbers(gridY: DoubleArray, validGrid: BooleanArray): List<Float> {
        val peaks = ArrayList<Float>(16)
        for (i in 1 until gridY.size - 1) {
            if (!validGrid[i] || !validGrid[i - 1] || !validGrid[i + 1]) continue
            val v = gridY[i]
            if (v >= 12.0 && v >= gridY[i - 1] && v >= gridY[i + 1] && (v > gridY[i - 1] || v > gridY[i + 1])) {
                peaks.add((HQI_GRID_START + i * HQI_GRID_STEP).toFloat())
            }
        }
        return peaks
    }

    private fun buildComparisonRowsFromExtractedPeaks(
        refPeaks: List<FtirRefPeak>,
        userPeaks: List<Float>,
        toleranceCm: Float,
        regionMode: FtirRegionMode
    ): List<PeakComparisonRow> {
        val filteredRefs = refPeaks.filter { isInActiveRegion(it.wavenumber, regionMode) }
        val rows = filteredRefs.map { ref ->
            val closest = userPeaks.minByOrNull { abs(it - ref.wavenumber) }
            val matched = closest?.takeIf { abs(it - ref.wavenumber) <= toleranceCm }
            PeakComparisonRow(
                refWn = ref.wavenumber,
                refIntensity = ref.intensity,
                userWn = matched,
                deltaWn = matched?.let { it - ref.wavenumber },
                isFingerprint = ref.wavenumber <= FINGERPRINT_CUTOFF_CM
            )
        }
        return rows.sortedByDescending { it.refWn }
    }

    /**
     * Generates a realistic synthetic Polypropylene (PP) %T CSV spectrum (`4000 → 500 cm⁻¹`)
     * for instant testing of the Full-Spectrum HQI % mode.
     */
    fun buildSamplePpXyCsv(): String {
        val bands = listOf(
            Triple(2950.0, 0.42, 30.0),
            Triple(2918.0, 0.58, 28.0),
            Triple(2868.0, 0.30, 26.0),
            Triple(2838.0, 0.36, 26.0),
            Triple(1456.0, 0.34, 24.0),
            Triple(1376.0, 0.44, 22.0),
            Triple(1167.0, 0.14, 22.0),
            Triple(998.0, 0.13, 20.0),
            Triple(973.0, 0.15, 20.0),
            Triple(841.0, 0.12, 20.0),
            Triple(809.0, 0.08, 18.0)
        )
        return buildString {
            appendLine("# Sample FT-IR Spectrum: Polypropylene (PP) film")
            appendLine("Wavenumber_cm-1,Transmittance_%T")
            var wn = 4000
            while (wn >= 500) {
                var absVal = 0.02 + 0.000012 * (4000 - wn) // gentle baseline drift
                for ((center, amp, width) in bands) {
                    val d = (wn - center) / width
                    absVal += amp * exp(-0.5 * d * d)
                }
                val pctT = (Math.pow(10.0, -absVal) * 100.0).coerceIn(1.0, 100.0)
                appendLine(String.format(Locale.US, "%d,%.2f", wn, pctT))
                wn -= 16
            }
        }
    }

    fun isInActiveRegion(wavenumber: Float, mode: FtirRegionMode): Boolean = when (mode) {
        FtirRegionMode.FULL_FP_WEIGHTED -> true
        FtirRegionMode.FINGERPRINT_ONLY -> wavenumber in FINGERPRINT_MIN_CM..FINGERPRINT_CUTOFF_CM
        FtirRegionMode.FUNCTIONAL_GROUP_ONLY -> wavenumber > FINGERPRINT_CUTOFF_CM
    }

    fun regionWeight(wavenumber: Float, mode: FtirRegionMode): Double = when (mode) {
        FtirRegionMode.FULL_FP_WEIGHTED -> if (wavenumber <= FINGERPRINT_CUTOFF_CM) {
            FINGERPRINT_WEIGHT
        } else {
            FUNCTIONAL_GROUP_WEIGHT
        }
        FtirRegionMode.FINGERPRINT_ONLY -> FUNCTIONAL_GROUP_WEIGHT
        FtirRegionMode.FUNCTIONAL_GROUP_ONLY -> FUNCTIONAL_GROUP_WEIGHT
    }
}
