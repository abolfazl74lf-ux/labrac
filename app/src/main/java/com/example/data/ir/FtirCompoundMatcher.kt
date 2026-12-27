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
    PHOTO_PINS("From Photo Pins", "Photo Pins"),
    RAW_XY_HQI("Full Spectrum (Raw XY · HQI)", "Raw XY · HQI")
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
    val isFingerprint: Boolean
) {
    val isMatched: Boolean get() = userWn != null
    val isMajor: Boolean get() = refIntensity >= FtirCompoundMatcher.MAJOR_PEAK_INTENSITY_THRESHOLD
}

/**
 * Ranked compound match result returned by [FtirCompoundMatcher].
 *
 * In Photo Pins mode [hqiPct] is `null` and [scorePct] is the fingerprint-weighted peak score.
 * In Full-Spectrum Raw XY mode [hqiPct] holds the exact 1-decimal Pearson 1st-derivative HQI %.
 */
data class FtirMatchResult(
    val compound: FtirReferenceCompound,
    val scorePct: Int,
    val matchedUserPeaks: Int,
    val totalUserPeaks: Int,
    val matchedFingerprintCount: Int,
    val peakMatches: List<PeakComparisonRow>,
    val hqiPct: Float? = null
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
     */
    fun matchCompounds(
        userPinWavenumbers: List<Float>,
        library: List<FtirReferenceCompound>,
        toleranceCm: Float = 25f,
        minWn: Float = 400f,
        maxWn: Float = 4000f,
        regionMode: FtirRegionMode = FtirRegionMode.FULL_FP_WEIGHTED,
        maxResults: Int = MAX_RESULTS
    ): List<FtirMatchResult> {
        if (library.isEmpty() || userPinWavenumbers.size < 2) return emptyList()

        val tol = toleranceCm.coerceAtLeast(1f)
        val sigma = 0.6 * tol
        val twoSigmaSq = 2.0 * sigma * sigma
        val lo = minOf(minWn, maxWn)
        val hi = maxOf(minWn, maxWn)

        val activeUserPins = userPinWavenumbers.filter { isInActiveRegion(it, regionMode) }
        if (activeUserPins.isEmpty()) return emptyList()

        val userWeights = DoubleArray(activeUserPins.size) { i ->
            regionWeight(activeUserPins[i], regionMode)
        }
        val totalUserWeight = userWeights.sum()
        if (totalUserWeight <= 0.0) return emptyList()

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
                val uWn = activeUserPins[pair.userIndex]

                weightedUserScoreSum += userWeights[pair.userIndex] * closeness
                matchedRefToUser[pair.refIndex] = pair.userIndex
                matchedRefCloseness[pair.refIndex] = closeness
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
            for (rPos in activeRefIndices.indices) {
                val refPeak = allPeaks[activeRefIndices[rPos]]
                val inBounds = refPeak.wavenumber in lo..hi
                if (inBounds && refPeak.intensity >= MAJOR_PEAK_INTENSITY_THRESHOLD) {
                    val w = refPeak.intensity.toDouble()
                    majorRefWeightSum += w
                    if (refMatched[rPos]) {
                        matchedMajorRefWeightSum += w * matchedRefCloseness[rPos]
                    }
                }
            }

            val refMajorRecall = if (majorRefWeightSum > 0.0) {
                (matchedMajorRefWeightSum / majorRefWeightSum).coerceIn(0.0, 1.0)
            } else {
                userCoverage
            }

            val rawScore = (USER_COVERAGE_WEIGHT * userCoverage + REF_RECALL_WEIGHT * refMajorRecall) * 100.0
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
                        isFingerprint = refPeak.wavenumber <= FINGERPRINT_CUTOFF_CM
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
