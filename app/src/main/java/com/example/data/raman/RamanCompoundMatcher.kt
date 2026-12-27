package com.example.data.raman

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Source mode for Tab 3 (`Compound Match`).
 */
enum class RamanMatchSourceMode(
    val label: String,
    val chipLabel: String
) {
    PHOTO_PINS("From Photo Pins", "Photo Pins"),
    RAW_XY_HQI("Full Spectrum (Raw XY · HQI)", "Raw XY · HQI")
}

/**
 * Domain filter chips for Raman compound matching.
 */
enum class RamanDomainFilter(
    val label: String,
    val chipLabel: String
) {
    ALL("All", "All"),
    MINERALS_INORGANICS_ROD("Minerals & Inorganics (ROD)", "Minerals / ROD"),
    POLYMERS_ORGANICS_OPEN_SPECY("Polymers & Organics (Open Specy)", "Polymers / Open Specy")
}

/**
 * Spectral region weighting and filtering modes tuned for sharp Raman scattering bands.
 */
enum class RamanRegionMode(
    val label: String,
    val chipLabel: String
) {
    FULL_SPECTRUM("Full Spectrum", "Full"),
    LATTICE_LOW("Lattice / Low (< 500 cm⁻¹)", "< 500"),
    FINGERPRINT("Fingerprint (500–1800 cm⁻¹)", "500–1800"),
    HIGH_SHIFT("High Shift (> 1800 cm⁻¹)", "> 1800")
}

/**
 * Parsed raw 2-column Raman spectrum data point (`raman_shift`, `intensity`).
 */
data class RamanXyPoint(
    val shift: Float,
    val intensity: Float
)

/**
 * Validated, ascending-sorted raw XY spectrum ready for 1st-derivative HQI matching.
 */
data class RamanParsedXySpectrum(
    val sourceLabel: String,
    val points: List<RamanXyPoint>,
    val minShift: Float,
    val maxShift: Float
)

/**
 * Single row inside the expandable peak-by-peak Raman comparison table.
 */
data class RamanPeakComparisonRow(
    val refShift: Float,
    val refIntensity: Float,
    val userShift: Float?,
    val deltaShift: Float?,
    val userIntensityPct: Float? = null
) {
    val isMatched: Boolean get() = userShift != null
    val isMajor: Boolean get() = refIntensity >= RamanCompoundMatcher.MAJOR_PEAK_INTENSITY_THRESHOLD
}

/**
 * Ranked candidate match returned by [RamanCompoundMatcher].
 */
data class RamanMatchResult(
    val compound: RamanReferenceCompound,
    val scorePct: Int,
    val matchedUserPeaks: Int,
    val totalUserPeaks: Int,
    val peakMatches: List<RamanPeakComparisonRow>,
    val hqiPct: Float? = null
)

/**
 * Pure-Kotlin sharp-peak and full-spectrum 1st-derivative HQI Raman matching engine.
 *
 * Designed with zero Android SDK imports so unit tests execute directly on the JVM.
 */
object RamanCompoundMatcher {

    const val FINGERPRINT_BOOST_WEIGHT = 1.35
    const val MID_SHIFT_WEIGHT = 1.15
    const val HIGH_CH_WEIGHT = 1.0
    const val MAJOR_PEAK_INTENSITY_THRESHOLD = 30f
    const val MAJOR_REF_INTENSITY_2D_THRESHOLD = 40f
    const val USER_COVERAGE_WEIGHT = 0.72
    const val REF_RECALL_WEIGHT = 0.28
    const val MAX_RESULTS = 40

    // Exact grid specification from assets/raman_library.json.gz ("grid": [150, 3350, 16], "d1_len": 200)
    const val HQI_GRID_START = 150
    const val HQI_GRID_STEP = 16
    const val HQI_GRID_COUNT = 200
    const val HQI_GRID_END = HQI_GRID_START + HQI_GRID_STEP * (HQI_GRID_COUNT - 1) // 3334 cm⁻¹
    const val HQI_LATTICE_MAX_CM = 502
    const val HQI_FINGERPRINT_MAX_CM = 1814

    private data class CandidatePair(
        val userIndex: Int,
        val refIndex: Int,
        val delta: Float,
        val signedDelta: Float
    )

    private data class ScoredEntry(
        val result: RamanMatchResult,
        val sortScore: Float,
        val avgAbsDelta: Float
    )

    data class NormalizedGridResult(
        val values: DoubleArray,
        val validMask: BooleanArray
    )

    fun isMineralOrInorganic(compound: RamanReferenceCompound): Boolean {
        if (compound.source.contains("ROD", ignoreCase = true)) return true
        val cat = compound.category.lowercase(Locale.US)
        return cat.contains("mineral") ||
            cat.contains("inorganic") ||
            cat.contains("oxide") ||
            cat.contains("carbonate") ||
            cat.contains("sulfate") ||
            cat.contains("phosphate") ||
            cat.contains("semiconductor") ||
            cat.contains("2d material") ||
            cat.contains("carbon") ||
            cat.contains("sulfide") ||
            cat.contains("ceramic")
    }

    fun matchesDomain(compound: RamanReferenceCompound, domainFilter: RamanDomainFilter): Boolean = when (domainFilter) {
        RamanDomainFilter.ALL -> true
        RamanDomainFilter.MINERALS_INORGANICS_ROD -> isMineralOrInorganic(compound)
        RamanDomainFilter.POLYMERS_ORGANICS_OPEN_SPECY -> !isMineralOrInorganic(compound)
    }

    fun isInActiveRegion(shift: Float, regionMode: RamanRegionMode): Boolean = when (regionMode) {
        RamanRegionMode.FULL_SPECTRUM -> true
        RamanRegionMode.LATTICE_LOW -> shift < 500f
        RamanRegionMode.FINGERPRINT -> shift in 500f..1800f
        RamanRegionMode.HIGH_SHIFT -> shift > 1800f
    }

    fun isGridShiftInHqiRegion(shiftCm: Int, regionMode: RamanRegionMode): Boolean = when (regionMode) {
        RamanRegionMode.FULL_SPECTRUM -> true
        RamanRegionMode.LATTICE_LOW -> shiftCm <= HQI_LATTICE_MAX_CM
        RamanRegionMode.FINGERPRINT -> shiftCm in HQI_LATTICE_MAX_CM..HQI_FINGERPRINT_MAX_CM
        RamanRegionMode.HIGH_SHIFT -> shiftCm > HQI_FINGERPRINT_MAX_CM
    }

    fun regionWeight(shift: Float, regionMode: RamanRegionMode): Double = when (regionMode) {
        RamanRegionMode.FULL_SPECTRUM -> when {
            shift <= 1800f -> FINGERPRINT_BOOST_WEIGHT
            shift <= 2700f -> MID_SHIFT_WEIGHT
            else -> HIGH_CH_WEIGHT
        }
        RamanRegionMode.LATTICE_LOW,
        RamanRegionMode.FINGERPRINT,
        RamanRegionMode.HIGH_SHIFT -> 1.0
    }

    /**
     * Parses a 2-column Raman XY / CSV / TXT spectrum (`raman_shift, intensity`).
     * Automatically skips blank lines, comments (`#`, `//`), and header lines.
     */
    fun parseRawXySpectrum(
        rawText: String,
        sourceLabel: String = "Pasted XY"
    ): Result<RamanParsedXySpectrum> {
        val rawPoints = ArrayList<RamanXyPoint>()
        val delimiterRegex = Regex("[,;\\t\\s]+")

        for (rawLine in rawText.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue
            val parts = line.split(delimiterRegex).filter { it.isNotEmpty() }
            if (parts.size < 2) continue
            val x = parts[0].toFloatOrNull()
            val y = parts[1].toFloatOrNull()
            if (x == null || y == null || !x.isFinite() || !y.isFinite()) continue
            if (x < 0f || x > 6000f) continue
            rawPoints.add(RamanXyPoint(shift = x, intensity = y))
        }

        if (rawPoints.size < 8) {
            return Result.failure(
                IllegalArgumentException("Found ${rawPoints.size} valid numeric XY rows. Paste at least 8 (raman_shift, intensity) pairs.")
            )
        }

        rawPoints.sortBy { it.shift }

        // Deduplicate identical/near-identical shifts by averaging intensity
        val merged = ArrayList<RamanXyPoint>(rawPoints.size)
        var i = 0
        while (i < rawPoints.size) {
            val baseShift = rawPoints[i].shift
            var sumY = rawPoints[i].intensity.toDouble()
            var count = 1
            var j = i + 1
            while (j < rawPoints.size && abs(rawPoints[j].shift - baseShift) < 0.05f) {
                sumY += rawPoints[j].intensity.toDouble()
                count++
                j++
            }
            merged.add(
                RamanXyPoint(
                    shift = baseShift,
                    intensity = (sumY / count).toFloat()
                )
            )
            i = j
        }

        if (merged.size < 8) {
            return Result.failure(
                IllegalArgumentException("Need at least 8 distinct Raman shift points for HQI correlation.")
            )
        }

        val minShift = merged.first().shift
        val maxShift = merged.last().shift
        if (maxShift - minShift < 100f) {
            return Result.failure(
                IllegalArgumentException("Spectral span is only ${(maxShift - minShift).roundToInt()} cm⁻¹. Provide at least a 100 cm⁻¹ window.")
            )
        }

        return Result.success(
            RamanParsedXySpectrum(
                sourceLabel = sourceLabel.ifBlank { "Pasted XY" },
                points = merged,
                minShift = minShift,
                maxShift = maxShift
            )
        )
    }

    /**
     * Subtracts the 5th-percentile baseline floor (clamped >= 0), normalizes to 0–100,
     * and linearly interpolates onto the exact library grid (`150..3334 cm⁻¹`, step `16 cm⁻¹`, 200 pts).
     */
    fun computeNormalizedIntensityGrid(spectrum: RamanParsedXySpectrum): NormalizedGridResult {
        val pts = spectrum.points
        val sortedIntensities = FloatArray(pts.size) { idx -> pts[idx].intensity }
        sortedIntensities.sort()
        val p5Idx = floor(0.05 * (sortedIntensities.size - 1)).toInt().coerceIn(0, sortedIntensities.lastIndex)
        val baselineFloor = sortedIntensities[p5Idx]

        var maxVal = 0f
        val shiftedY = FloatArray(pts.size) { idx ->
            val v = (pts[idx].intensity - baselineFloor).coerceAtLeast(0f)
            if (v > maxVal) maxVal = v
            v
        }
        val scale = if (maxVal > 1e-6f) 100f / maxVal else 0f

        val values = DoubleArray(HQI_GRID_COUNT)
        val validMask = BooleanArray(HQI_GRID_COUNT)

        var pIdx = 0
        for (g in 0 until HQI_GRID_COUNT) {
            val gridShift = (HQI_GRID_START + g * HQI_GRID_STEP).toFloat()
            if (gridShift < spectrum.minShift - 0.5f || gridShift > spectrum.maxShift + 0.5f) {
                validMask[g] = false
                continue
            }
            while (pIdx < pts.lastIndex - 1 && pts[pIdx + 1].shift < gridShift) {
                pIdx++
            }
            val p0 = pts[pIdx]
            val p1 = pts[(pIdx + 1).coerceAtMost(pts.lastIndex)]
            val y0 = shiftedY[pIdx] * scale
            val y1 = shiftedY[(pIdx + 1).coerceAtMost(pts.lastIndex)] * scale
            val dx = p1.shift - p0.shift
            val interp = if (dx > 1e-5f) {
                val t = ((gridShift - p0.shift) / dx).coerceIn(0f, 1f)
                y0 + t * (y1 - y0)
            } else {
                y0
            }
            values[g] = interp.toDouble()
            validMask[g] = true
        }

        return NormalizedGridResult(values = values, validMask = validMask)
    }

    /**
     * Computes central finite-difference 1st derivative (`d1_user`) on a uniformly spaced array.
     * Matches the exact sign convention stored in `assets/raman_library.json.gz`.
     */
    fun computeFirstDerivative(y: DoubleArray): DoubleArray {
        val n = y.size
        val d1 = DoubleArray(n)
        if (n < 2) return d1
        d1[0] = y[1] - y[0]
        for (i in 1 until n - 1) {
            d1[i] = 0.5 * (y[i + 1] - y[i - 1])
        }
        d1[n - 1] = y[n - 1] - y[n - 2]
        return d1
    }

    /**
     * Extracts strong local maxima from a normalized 200-point grid for display in the peak table.
     */
    fun extractProminentPeaksFromGrid(
        gridValues: DoubleArray,
        validMask: BooleanArray,
        maxPeaks: Int = 12
    ): List<Float> {
        data class PeakCand(val shift: Float, val intensity: Double)
        val cands = ArrayList<PeakCand>()
        for (i in 1 until gridValues.size - 1) {
            if (!validMask[i] || !validMask[i - 1] || !validMask[i + 1]) continue
            val y = gridValues[i]
            if (y < 6.0) continue
            if (y >= gridValues[i - 1] && y >= gridValues[i + 1] && (y > gridValues[i - 1] || y > gridValues[i + 1])) {
                cands.add(PeakCand(shift = (HQI_GRID_START + i * HQI_GRID_STEP).toFloat(), intensity = y))
            }
        }
        cands.sortByDescending { it.intensity }
        val selected = ArrayList<PeakCand>(maxPeaks)
        for (cand in cands) {
            if (selected.size >= maxPeaks) break
            if (selected.none { abs(it.shift - cand.shift) < 28f }) {
                selected.add(cand)
            }
        }
        return selected.map { it.shift }.sorted()
    }

    /**
     * Full-spectrum 1st-derivative Pearson correlation (`HQI % = max(0, r) × 100`).
     * Immune to fluorescence background drift and broad baseline curvature.
     */
    fun matchFullSpectrumHqi(
        spectrum: RamanParsedXySpectrum,
        library: List<RamanReferenceCompound>,
        domainFilter: RamanDomainFilter = RamanDomainFilter.ALL,
        regionMode: RamanRegionMode = RamanRegionMode.FULL_SPECTRUM,
        toleranceCm: Float = 25f,
        maxResults: Int = MAX_RESULTS
    ): List<RamanMatchResult> {
        if (library.isEmpty()) return emptyList()

        val grid = computeNormalizedIntensityGrid(spectrum)
        val d1User = computeFirstDerivative(grid.values)

        // Require neighbor validity so artificial step edges do not contaminate Pearson r
        val activeIndicesList = ArrayList<Int>(HQI_GRID_COUNT)
        for (i in 0 until HQI_GRID_COUNT) {
            val neighborsValid = when (i) {
                0 -> grid.validMask[0] && grid.validMask[1]
                HQI_GRID_COUNT - 1 -> grid.validMask[i] && grid.validMask[i - 1]
                else -> grid.validMask[i - 1] && grid.validMask[i] && grid.validMask[i + 1]
            }
            if (!neighborsValid) continue
            val shiftCm = HQI_GRID_START + i * HQI_GRID_STEP
            if (isGridShiftInHqiRegion(shiftCm, regionMode)) {
                activeIndicesList.add(i)
            }
        }
        if (activeIndicesList.size < 6) return emptyList()

        val activeIndices = activeIndicesList.toIntArray()
        var userSum = 0.0
        for (idx in activeIndices) {
            userSum += d1User[idx]
        }
        val userMean = userSum / activeIndices.size
        val userCentered = DoubleArray(activeIndices.size)
        var userNormSq = 0.0
        for (k in activeIndices.indices) {
            val c = d1User[activeIndices[k]] - userMean
            userCentered[k] = c
            userNormSq += c * c
        }
        if (userNormSq <= 1e-12) return emptyList()
        val userNorm = sqrt(userNormSq)

        val extractedPeaks = extractProminentPeaksFromGrid(grid.values, grid.validMask)
        val tol = toleranceCm.coerceAtLeast(1f)
        val scored = ArrayList<ScoredEntry>(minOf(library.size, 256))

        for (compound in library) {
            if (!matchesDomain(compound, domainFilter)) continue
            val refD1 = compound.d1 ?: continue
            if (refD1.size != HQI_GRID_COUNT) continue

            var refSum = 0.0
            for (idx in activeIndices) {
                refSum += refD1[idx].toDouble()
            }
            val refMean = refSum / activeIndices.size

            var dot = 0.0
            var refNormSq = 0.0
            for (k in activeIndices.indices) {
                val rc = refD1[activeIndices[k]].toDouble() - refMean
                dot += userCentered[k] * rc
                refNormSq += rc * rc
            }
            if (refNormSq <= 1e-12) continue

            val r = dot / (userNorm * sqrt(refNormSq))
            val hqi = (r.coerceAtLeast(0.0) * 100.0).toFloat()
            val scorePct = hqi.roundToInt().coerceIn(0, 100)
            if (hqi < 1f) continue

            val (rows, matchedCount, avgDelta) = buildPeakComparisonRows(
                userShifts = extractedPeaks,
                refPeaks = compound.peaks,
                regionMode = regionMode,
                tol = tol
            )

            scored.add(
                ScoredEntry(
                    result = RamanMatchResult(
                        compound = compound,
                        scorePct = scorePct,
                        matchedUserPeaks = matchedCount,
                        totalUserPeaks = extractedPeaks.count { isInActiveRegion(it, regionMode) },
                        peakMatches = rows,
                        hqiPct = hqi
                    ),
                    sortScore = hqi,
                    avgAbsDelta = avgDelta
                )
            )
        }

        scored.sortWith(
            compareByDescending<ScoredEntry> { it.sortScore }
                .thenByDescending { it.result.matchedUserPeaks }
                .thenBy { it.avgAbsDelta }
                .thenBy { it.result.compound.name.lowercase(Locale.US) }
        )

        return scored.take(maxResults.coerceAtLeast(1)).map { it.result }
    }

    /**
     * Ranks [library] compounds against [userPinShifts] within ±[toleranceCm].
     * Supports single-peak matching because sharp Raman standards (e.g., Si 520.7, Diamond 1332)
     * are diagnostically identifiable from even 1–2 pins.
     */
    fun matchCompounds(
        userPinShifts: List<Float>,
        library: List<RamanReferenceCompound>,
        toleranceCm: Float = 25f,
        minShift: Float = 0f,
        maxShift: Float = 3500f,
        domainFilter: RamanDomainFilter = RamanDomainFilter.ALL,
        regionMode: RamanRegionMode = RamanRegionMode.FULL_SPECTRUM,
        maxResults: Int = MAX_RESULTS,
        userPinIntensities: List<Float>? = null
    ): List<RamanMatchResult> {
        if (library.isEmpty() || userPinShifts.isEmpty()) return emptyList()

        val useIntensities = userPinIntensities != null && userPinIntensities.size == userPinShifts.size
        val tol = toleranceCm.coerceAtLeast(1f)
        val sigma = if (useIntensities) 0.45 * tol else 0.55 * tol
        val twoSigmaSq = 2.0 * sigma * sigma
        val lo = minOf(minShift, maxShift)
        val hi = maxOf(minShift, maxShift)

        val activeIndices = ArrayList<Int>(userPinShifts.size)
        for (i in userPinShifts.indices) {
            if (isInActiveRegion(userPinShifts[i], regionMode)) {
                activeIndices.add(i)
            }
        }
        if (activeIndices.isEmpty()) return emptyList()

        val activeUserPins = activeIndices.map { userPinShifts[it] }

        // Normalize active user intensities to I_max = 100% when 2D intensities are supplied.
        val activeUserNormInt: FloatArray? = if (useIntensities) {
            val raw = FloatArray(activeIndices.size) { i ->
                val v = userPinIntensities!![activeIndices[i]]
                if (v.isFinite()) v.coerceAtLeast(0f) else 0f
            }
            val maxU = raw.maxOrNull() ?: 0f
            if (maxU > 1e-4f) {
                FloatArray(raw.size) { i -> ((raw[i] / maxU) * 100f).coerceIn(0f, 100f) }
            } else {
                null
            }
        } else {
            null
        }
        val scoringWith2D = activeUserNormInt != null

        val userWeights = DoubleArray(activeUserPins.size) { i ->
            if (scoringWith2D) {
                0.25 + 0.75 * (activeUserNormInt!![i].toDouble() / 100.0)
            } else {
                regionWeight(activeUserPins[i], regionMode)
            }
        }
        val totalUserWeight = userWeights.sum()
        if (totalUserWeight <= 0.0) return emptyList()

        val scored = ArrayList<ScoredEntry>(minOf(library.size, 256))

        for (compound in library) {
            if (!matchesDomain(compound, domainFilter)) continue
            val allPeaks = compound.peaks
            if (allPeaks.isEmpty()) continue

            val activeRefIndices = ArrayList<Int>(allPeaks.size)
            var maxRefInBounds = 0f
            for (r in allPeaks.indices) {
                val p = allPeaks[r]
                if (isInActiveRegion(p.shift, regionMode)) {
                    activeRefIndices.add(r)
                    if (p.shift in lo..hi && p.intensity.isFinite() && p.intensity > maxRefInBounds) {
                        maxRefInBounds = p.intensity
                    }
                }
            }
            if (activeRefIndices.isEmpty()) continue

            // Normalize reference peaks inside [lo, hi] & active region to 100%.
            val normRefInts = if (scoringWith2D) {
                val denom = if (maxRefInBounds > 1e-4f) {
                    maxRefInBounds
                } else {
                    activeRefIndices.maxOf { allPeaks[it].intensity }.coerceAtLeast(1e-4f)
                }
                FloatArray(activeRefIndices.size) { rPos ->
                    val rawR = allPeaks[activeRefIndices[rPos]].intensity
                    ((rawR.coerceAtLeast(0f) / denom) * 100f).coerceIn(0f, 100f)
                }
            } else {
                null
            }

            val pairs = ArrayList<CandidatePair>()
            for (u in activeUserPins.indices) {
                val uShift = activeUserPins[u]
                for (rPos in activeRefIndices.indices) {
                    val refPeak = allPeaks[activeRefIndices[rPos]]
                    val signed = uShift - refPeak.shift
                    val d = abs(signed)
                    if (d <= tol) {
                        pairs.add(CandidatePair(u, rPos, d, signed))
                    }
                }
            }
            if (pairs.isEmpty()) continue

            if (pairs.size > 1) {
                if (scoringWith2D) {
                    val uNorm = activeUserNormInt!!
                    val rNorm = normRefInts!!
                    pairs.sortWith(
                        compareByDescending<CandidatePair> { p ->
                            val pos = exp(-(p.delta.toDouble() * p.delta.toDouble()) / twoSigmaSq)
                            val inten = 1.0 - 0.55 * (abs(uNorm[p.userIndex] - rNorm[p.refIndex]).toDouble() / 100.0)
                            pos * inten
                        }.thenBy { it.delta }
                    )
                } else {
                    pairs.sortBy { it.delta }
                }
            }

            val userMatched = BooleanArray(activeUserPins.size)
            val refMatched = BooleanArray(activeRefIndices.size)
            val matchedRefToUser = IntArray(activeRefIndices.size) { -1 }
            val matchedRefCloseness = DoubleArray(activeRefIndices.size)
            val matchedRefDelta = FloatArray(activeRefIndices.size)

            var weightedUserScoreSum = 0.0
            var matchedCount = 0
            var sumAbsDelta = 0f
            var cosDot = 0.0
            var cosNormU = 0.0
            var cosNormR = 0.0

            for (pair in pairs) {
                if (userMatched[pair.userIndex] || refMatched[pair.refIndex]) continue
                userMatched[pair.userIndex] = true
                refMatched[pair.refIndex] = true

                val posScore = exp(-(pair.delta.toDouble() * pair.delta.toDouble()) / twoSigmaSq)
                val pairScore = if (scoringWith2D) {
                    val uI = activeUserNormInt!![pair.userIndex].toDouble()
                    val rI = normRefInts!![pair.refIndex].toDouble()
                    val intScore = (1.0 - 0.55 * (abs(uI - rI) / 100.0)).coerceIn(0.0, 1.0)
                    cosDot += uI * rI
                    cosNormU += uI * uI
                    cosNormR += rI * rI
                    posScore * intScore
                } else {
                    posScore
                }

                weightedUserScoreSum += userWeights[pair.userIndex] * pairScore
                matchedRefToUser[pair.refIndex] = pair.userIndex
                matchedRefCloseness[pair.refIndex] = pairScore
                matchedRefDelta[pair.refIndex] = pair.signedDelta
                matchedCount++
                sumAbsDelta += pair.delta
            }

            if (matchedCount == 0) continue

            val userCoverage = (weightedUserScoreSum / totalUserWeight).coerceIn(0.0, 1.0)

            var majorRefWeightSum = 0.0
            var matchedMajorRefWeightSum = 0.0
            val majorThreshold = if (scoringWith2D) MAJOR_REF_INTENSITY_2D_THRESHOLD else MAJOR_PEAK_INTENSITY_THRESHOLD
            for (rPos in activeRefIndices.indices) {
                val refPeak = allPeaks[activeRefIndices[rPos]]
                val inBounds = refPeak.shift in lo..hi
                val effectiveInt = if (scoringWith2D) normRefInts!![rPos] else refPeak.intensity
                if (inBounds && effectiveInt >= majorThreshold) {
                    val w = effectiveInt.toDouble()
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

            val rawScore = if (scoringWith2D) {
                val intensityCosineSim = if (cosNormU > 1e-8 && cosNormR > 1e-8) {
                    (cosDot / (sqrt(cosNormU) * sqrt(cosNormR))).coerceIn(0.0, 1.0)
                } else {
                    0.0
                }
                (0.55 * userCoverage + 0.25 * refMajorRecall + 0.20 * intensityCosineSim) * 100.0
            } else {
                (USER_COVERAGE_WEIGHT * userCoverage + REF_RECALL_WEIGHT * refMajorRecall) * 100.0
            }
            val scorePct = rawScore.roundToInt().coerceIn(0, 100)
            if (scorePct <= 0) continue

            // Sort comparison table ascending by Raman shift (standard Raman convention).
            val rows = ArrayList<RamanPeakComparisonRow>(activeRefIndices.size)
            for (rPos in activeRefIndices.indices) {
                val refPeak = allPeaks[activeRefIndices[rPos]]
                val uIdx = matchedRefToUser[rPos]
                rows.add(
                    RamanPeakComparisonRow(
                        refShift = refPeak.shift,
                        refIntensity = if (scoringWith2D) normRefInts!![rPos] else refPeak.intensity,
                        userShift = if (uIdx >= 0) activeUserPins[uIdx] else null,
                        deltaShift = if (uIdx >= 0) matchedRefDelta[rPos] else null,
                        userIntensityPct = if (scoringWith2D && uIdx >= 0) activeUserNormInt!![uIdx] else null
                    )
                )
            }
            rows.sortBy { it.refShift }

            scored.add(
                ScoredEntry(
                    result = RamanMatchResult(
                        compound = compound,
                        scorePct = scorePct,
                        matchedUserPeaks = matchedCount,
                        totalUserPeaks = activeUserPins.size,
                        peakMatches = rows
                    ),
                    sortScore = rawScore.toFloat(),
                    avgAbsDelta = sumAbsDelta / matchedCount
                )
            )
        }

        scored.sortWith(
            compareByDescending<ScoredEntry> { it.result.scorePct }
                .thenByDescending { it.result.matchedUserPeaks }
                .thenBy { it.avgAbsDelta }
                .thenBy { it.result.compound.name.lowercase(Locale.US) }
        )

        return scored.take(maxResults.coerceAtLeast(1)).map { it.result }
    }

    private fun buildPeakComparisonRows(
        userShifts: List<Float>,
        refPeaks: List<RamanRefPeak>,
        regionMode: RamanRegionMode,
        tol: Float
    ): Triple<List<RamanPeakComparisonRow>, Int, Float> {
        val activeUserPins = userShifts.filter { isInActiveRegion(it, regionMode) }
        val activeRefs = refPeaks.filter { isInActiveRegion(it.shift, regionMode) }.sortedBy { it.shift }
        if (activeRefs.isEmpty()) return Triple(emptyList(), 0, Float.MAX_VALUE)

        val pairs = ArrayList<CandidatePair>()
        for (u in activeUserPins.indices) {
            for (r in activeRefs.indices) {
                val signed = activeUserPins[u] - activeRefs[r].shift
                val d = abs(signed)
                if (d <= tol) {
                    pairs.add(CandidatePair(u, r, d, signed))
                }
            }
        }
        pairs.sortBy { it.delta }

        val userMatched = BooleanArray(activeUserPins.size)
        val refMatched = BooleanArray(activeRefs.size)
        val matchedRefToUser = IntArray(activeRefs.size) { -1 }
        val matchedRefDelta = FloatArray(activeRefs.size)
        var matchedCount = 0
        var sumAbsDelta = 0f

        for (pair in pairs) {
            if (userMatched[pair.userIndex] || refMatched[pair.refIndex]) continue
            userMatched[pair.userIndex] = true
            refMatched[pair.refIndex] = true
            matchedRefToUser[pair.refIndex] = pair.userIndex
            matchedRefDelta[pair.refIndex] = pair.signedDelta
            matchedCount++
            sumAbsDelta += pair.delta
        }

        val rows = activeRefs.mapIndexed { rIdx, ref ->
            val uIdx = matchedRefToUser[rIdx]
            RamanPeakComparisonRow(
                refShift = ref.shift,
                refIntensity = ref.intensity,
                userShift = if (uIdx >= 0) activeUserPins[uIdx] else null,
                deltaShift = if (uIdx >= 0) matchedRefDelta[rIdx] else null
            )
        }
        val avgDelta = if (matchedCount > 0) sumAbsDelta / matchedCount else Float.MAX_VALUE
        return Triple(rows, matchedCount, avgDelta)
    }

    /**
     * Generates a realistic synthetic Polystyrene Raman XY CSV (`150..3334 cm⁻¹`) with a
     * mild broad fluorescence background curve to demonstrate 1st-derivative HQI immunity.
     */
    fun buildSamplePolystyreneXyCsv(): String {
        val peaks = listOf(
            Triple(621f, 18f, 14f),
            Triple(795f, 16f, 16f),
            Triple(1001f, 100f, 13f),
            Triple(1031f, 34f, 13f),
            Triple(1155f, 18f, 14f),
            Triple(1181f, 16f, 14f),
            Triple(1450f, 20f, 16f),
            Triple(1583f, 24f, 14f),
            Triple(1602f, 48f, 14f),
            Triple(2852f, 22f, 22f),
            Triple(2906f, 42f, 24f),
            Triple(3054f, 58f, 20f)
        )
        return buildSyntheticXyCsv(peaks, fluorescenceSlope = 0.008f, fluorescenceHumpCenter = 1650f, fluorescenceHumpAmp = 18f)
    }

    /**
     * Generates a realistic synthetic Anatase TiO₂ Raman XY CSV (`150..3334 cm⁻¹`) with a
     * gentle curved fluorescence background.
     */
    fun buildSampleAnataseXyCsv(): String {
        val peaks = listOf(
            Triple(144f, 100f, 14f),
            Triple(197f, 12f, 14f),
            Triple(399f, 28f, 16f),
            Triple(516f, 26f, 16f),
            Triple(639f, 42f, 16f)
        )
        return buildSyntheticXyCsv(peaks, fluorescenceSlope = 0.005f, fluorescenceHumpCenter = 1400f, fluorescenceHumpAmp = 14f)
    }

    private fun buildSyntheticXyCsv(
        peaks: List<Triple<Float, Float, Float>>,
        fluorescenceSlope: Float,
        fluorescenceHumpCenter: Float,
        fluorescenceHumpAmp: Float
    ): String = buildString {
        appendLine("raman_shift,intensity")
        var shift = 150
        while (shift <= 3334) {
            val s = shift.toFloat()
            val humpD = (s - fluorescenceHumpCenter) / 1100f
            var intensity = 4f + fluorescenceSlope * (s - 150f) + fluorescenceHumpAmp * exp((-humpD * humpD).toDouble()).toFloat()
            for ((center, amp, width) in peaks) {
                val z = (s - center) / width
                intensity += amp * exp((-0.5 * z * z).toDouble()).toFloat()
            }
            appendLine(String.format(Locale.US, "%d,%.2f", shift, intensity))
            shift += 16
        }
    }
}

