package com.example.ui.calculators.xrd

import android.content.Context
import com.google.gson.Gson
import com.google.gson.stream.JsonReader
import java.io.BufferedInputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

data class RefPeak(
    val dSpacing: Float,
    val intensity: Float,
    val hkl: String
)

data class XrdReferencePhase(
    val id: String,
    val name: String,
    val formula: String,
    val elements: List<String>,
    val crystalSystem: String,
    val spaceGroup: String,
    val source: String = "Offline DB",
    val peaks: List<RefPeak>
) {
    /** Strongest peak d-spacing used for Hanawalt d1 bucketing. */
    val strongestD: Float
        get() = peaks.maxByOrNull { it.intensity }?.dSpacing ?: peaks.firstOrNull()?.dSpacing ?: 0f
}

enum class ElementFilterState {
    NEUTRAL,
    INCLUDE,
    EXCLUDE
}

enum class PhaseSourceTab(val label: String) {
    OFFLINE("Offline Database"),
    ONLINE_COD("Online COD")
}

data class XrdPeakMatchRow(
    val refTwoThetaDeg: Double,
    val expPeakId: String?,
    val expTwoThetaDeg: Double?,
    val deltaTwoThetaDeg: Double?,
    val dSpacingA: Double,
    val refIntensity: Float,
    val hkl: String
)

data class XrdPhaseMatchResult(
    val phase: XrdReferencePhase,
    val scorePct: Int,
    val matchedCount: Int,
    val totalInRange: Int,
    val rows: List<XrdPeakMatchRow>,
    val explainedPeakIds: Set<String>
)

data class XrdLoadedDatabase(
    val phases: List<XrdReferencePhase>,
    val d1Buckets: Map<Int, List<XrdReferencePhase>>,
    val sourceDescription: String
) {
    val size: Int get() = phases.size
}

/**
 * Asset-first scalable XRD reference database & Hanawalt Search–Match scoring engine.
 * Checks `assets/xrd_phases.json.gz` (3x higher capacity) and `assets/xrd_phases.json` first
 * using streaming Gson JsonReader, falling back cleanly to the curated 100-phase starter library.
 */
object XrdPhaseDatabase {
    val OVERLAY_COLORS: List<Long> = listOf(
        0xFF059669L, // Emerald
        0xFFDB2777L, // Magenta
        0xFF0891B2L  // Cyan
    )

    val PERIODIC_FILTER_ELEMENTS: List<String> = listOf(
        "H", "Li", "B", "C", "N", "O", "F", "Na",
        "Mg", "Al", "Si", "P", "S", "Cl", "K", "Ca",
        "Ti", "V", "Cr", "Mn", "Fe", "Co", "Ni", "Cu",
        "Zn", "Br", "Sr", "Zr", "Mo", "Pd", "Ag", "Cd",
        "Sn", "Ba", "W", "Pt", "Au", "Bi", "Ce", "Pb"
    )

    fun loadDatabase(context: Context): XrdLoadedDatabase {
        val assetManager = context.applicationContext.assets
        val gson = Gson()

        // 1. Check gzip-compressed large offline pack first
        val gzPhases = runCatching {
            assetManager.open("xrd_phases.json.gz").use { raw ->
                GZIPInputStream(BufferedInputStream(raw)).use { gz ->
                    streamParsePhases(InputStreamReader(gz, Charsets.UTF_8), gson)
                }
            }
        }.getOrNull()
        if (!gzPhases.isNullOrEmpty()) {
            return buildIndex(gzPhases, "Offline DB Pack (.gz)")
        }

        // 2. Check uncompressed JSON pack
        val jsonPhases = runCatching {
            assetManager.open("xrd_phases.json").use { raw ->
                streamParsePhases(InputStreamReader(BufferedInputStream(raw), Charsets.UTF_8), gson)
            }
        }.getOrNull()
        if (!jsonPhases.isNullOrEmpty()) {
            return buildIndex(jsonPhases, "Offline DB Pack (.json)")
        }

        // 3. Built-in 100 essential lab phases starter library
        return buildIndex(XrdBuiltinPhases.ALL, "Offline DB")
    }

    fun builtInDatabase(): XrdLoadedDatabase = buildIndex(XrdBuiltinPhases.ALL, "Offline DB")

    fun databaseFromPhases(phases: List<XrdReferencePhase>, desc: String): XrdLoadedDatabase =
        buildIndex(phases, desc)

    /**
     * Merges user-saved custom/COD phases into the base offline database, deduplicating by ID
     * (custom phases keep the base slot clean and remain permanently searchable offline).
     */
    fun withAdditionalPhases(
        base: XrdLoadedDatabase,
        extra: List<XrdReferencePhase>
    ): XrdLoadedDatabase {
        if (extra.isEmpty()) return base
        val mergedMap = LinkedHashMap<String, XrdReferencePhase>(base.phases.size + extra.size)
        base.phases.forEach { mergedMap[it.id] = it }
        extra.forEach { if (it.peaks.isNotEmpty()) mergedMap[it.id] = it }
        val desc = if (base.sourceDescription.contains("+")) {
            base.sourceDescription.substringBefore(" +").trim()
        } else {
            base.sourceDescription
        }
        val addedCount = mergedMap.size - base.phases.size
        val nextDesc = if (addedCount > 0) "$desc + $addedCount saved" else desc
        return buildIndex(mergedMap.values.toList(), nextDesc)
    }

    private fun streamParsePhases(reader: InputStreamReader, gson: Gson): List<XrdReferencePhase> {
        val list = mutableListOf<XrdReferencePhase>()
        JsonReader(reader).use { jr ->
            jr.beginArray()
            while (jr.hasNext()) {
                val phase: XrdReferencePhase? = gson.fromJson(jr, XrdReferencePhase::class.java)
                if (phase != null && phase.peaks.isNotEmpty()) {
                    list += phase
                }
            }
            jr.endArray()
        }
        return list
    }

    private fun buildIndex(phases: List<XrdReferencePhase>, desc: String): XrdLoadedDatabase {
        val buckets = HashMap<Int, MutableList<XrdReferencePhase>>()
        phases.forEach { phase ->
            val key = (phase.strongestD * 10f).toInt()
            buckets.getOrPut(key) { mutableListOf() }.add(phase)
        }
        return XrdLoadedDatabase(phases = phases, d1Buckets = buckets, sourceDescription = desc)
    }

    /**
     * Converts a reference phase's wavelength-independent d-spacings into an XrdOverlayPhase
     * with exact 2θ positions for the currently selected X-ray anode wavelength λ.
     */
    fun toOverlayPhase(
        phase: XrdReferencePhase,
        wavelengthA: Double,
        colorArgb: Long
    ): XrdOverlayPhase {
        val sticks = phase.peaks.mapNotNull { rp ->
            val tt = XrdMathEngine.twoThetaFromDSpacing(rp.dSpacing.toDouble(), wavelengthA)
                ?: return@mapNotNull null
            XrdOverlayStick(
                twoThetaDeg = tt,
                relIntensity = rp.intensity.toDouble().coerceIn(0.0, 100.0),
                hklLabel = if (rp.intensity >= 20f) rp.hkl else ""
            )
        }
        return XrdOverlayPhase(
            id = phase.id,
            phaseName = "${phase.name} (${phase.formula})",
            colorArgb = colorArgb,
            sticks = sticks
        )
    }

    /**
     * Pure Kotlin Hanawalt Figure-of-Merit (FoM) search–match scoring (0–100%).
     * Combines weighted major-peak match ratio, Gaussian Δ2θ accuracy, intensity cosine
     * correlation, and a mild penalty for strong missing reference lines inside the scan window.
     */
    fun searchAndMatch(
        database: XrdLoadedDatabase,
        experimentalPeaks: List<XrdPeak>,
        wavelengthA: Double,
        twoThetaMin: Double,
        twoThetaMax: Double,
        toleranceDeg: Double,
        elementFilters: Map<String, ElementFilterState> = emptyMap(),
        strictElementsOnly: Boolean = false,
        maxResults: Int = 30
    ): List<XrdPhaseMatchResult> {
        val normalizedExp = XrdMathEngine.normalizePeaks(experimentalPeaks)
        val included = elementFilters.filterValues { it == ElementFilterState.INCLUDE }.keys
        val excluded = elementFilters.filterValues { it == ElementFilterState.EXCLUDE }.keys
        val safeTol = toleranceDeg.coerceIn(0.05, 1.5)

        val candidates = database.phases.filter { phase ->
            val elems = phase.elements.toSet()
            if (included.isNotEmpty() && !elems.containsAll(included)) return@filter false
            if (excluded.isNotEmpty() && elems.any { it in excluded }) return@filter false
            if (strictElementsOnly && included.isNotEmpty() && !included.containsAll(elems)) return@filter false
            true
        }

        if (normalizedExp.isEmpty()) {
            // Even before peaks are picked, let element-filtered browsing show matching phases
            return candidates.take(maxResults).map { phase ->
                val rows = phase.peaks.mapNotNull { rp ->
                    val refTt = XrdMathEngine.twoThetaFromDSpacing(rp.dSpacing.toDouble(), wavelengthA)
                        ?: return@mapNotNull null
                    XrdPeakMatchRow(refTt, null, null, null, rp.dSpacing.toDouble(), rp.intensity, rp.hkl)
                }
                XrdPhaseMatchResult(phase, 0, 0, rows.size, rows, emptySet())
            }
        }

        val scanLo = twoThetaMin - safeTol
        val scanHi = twoThetaMax + safeTol
        val results = ArrayList<XrdPhaseMatchResult>(candidates.size.coerceAtMost(128))

        for (phase in candidates) {
            val refLines = phase.peaks.mapNotNull { rp ->
                val refTt = XrdMathEngine.twoThetaFromDSpacing(rp.dSpacing.toDouble(), wavelengthA)
                    ?: return@mapNotNull null
                Triple(refTt, rp, refTt in scanLo..scanHi)
            }
            val inRangeLines = refLines.filter { it.third }
            if (inRangeLines.isEmpty()) continue

            val rows = mutableListOf<XrdPeakMatchRow>()
            val usedExpIds = mutableSetOf<String>()
            var matchedWeight = 0.0
            var totalWeight = 0.0
            var accuracySum = 0.0
            var dotProduct = 0.0
            var refNormSq = 0.0
            var expNormSq = 0.0
            var missingMajorPenalty = 0.0
            var matchedCount = 0

            val sortedRef = inRangeLines.sortedByDescending { it.second.intensity }
            for ((idx, triple) in sortedRef.withIndex()) {
                val (refTt, rp, _) = triple
                val weight = (rp.intensity.toDouble() / 100.0).coerceAtLeast(0.08) *
                    (if (idx < 3) 1.45 else if (idx < 5) 1.2 else 1.0)
                totalWeight += weight
                refNormSq += (rp.intensity * rp.intensity).toDouble()

                val bestExp = normalizedExp
                    .filter { abs(it.twoThetaDeg - refTt) <= safeTol }
                    .minByOrNull { abs(it.twoThetaDeg - refTt) }

                if (bestExp != null) {
                    val delta = bestExp.twoThetaDeg - refTt
                    matchedCount++
                    usedExpIds += bestExp.id
                    matchedWeight += weight
                    val sigma = (safeTol * 0.65).coerceAtLeast(0.05)
                    accuracySum += exp(-(delta * delta) / (2.0 * sigma * sigma))
                    dotProduct += rp.intensity.toDouble() * bestExp.relIntensity
                    expNormSq += bestExp.relIntensity * bestExp.relIntensity
                    rows += XrdPeakMatchRow(
                        refTwoThetaDeg = refTt,
                        expPeakId = bestExp.id,
                        expTwoThetaDeg = bestExp.twoThetaDeg,
                        deltaTwoThetaDeg = delta,
                        dSpacingA = rp.dSpacing.toDouble(),
                        refIntensity = rp.intensity,
                        hkl = rp.hkl
                    )
                } else {
                    if (rp.intensity >= 30f) {
                        missingMajorPenalty += if (rp.intensity >= 65f) 8.5 else 4.5
                    }
                    rows += XrdPeakMatchRow(
                        refTwoThetaDeg = refTt,
                        expPeakId = null,
                        expTwoThetaDeg = null,
                        deltaTwoThetaDeg = null,
                        dSpacingA = rp.dSpacing.toDouble(),
                        refIntensity = rp.intensity,
                        hkl = rp.hkl
                    )
                }
            }

            if (matchedCount == 0) continue

            val matchRatio = if (totalWeight > 1e-9) matchedWeight / totalWeight else 0.0
            val posAccuracy = accuracySum / matchedCount
            val cosine = if (refNormSq > 1e-9 && expNormSq > 1e-9) {
                (dotProduct / (sqrt(refNormSq) * sqrt(expNormSq))).coerceIn(0.0, 1.0)
            } else 0.0
            val explainedRatio = (usedExpIds.size.toDouble() / max(normalizedExp.size, 1)).coerceIn(0.0, 1.0)

            val rawScore = (matchRatio * 52.0) + (posAccuracy * 25.0) + (cosine * 15.0) + (explainedRatio * 8.0) -
                missingMajorPenalty.coerceAtMost(24.0)
            val scorePct = rawScore.toInt().coerceIn(1, 100)

            results += XrdPhaseMatchResult(
                phase = phase,
                scorePct = scorePct,
                matchedCount = matchedCount,
                totalInRange = inRangeLines.size,
                rows = rows.sortedBy { it.refTwoThetaDeg },
                explainedPeakIds = usedExpIds
            )
        }

        return results
            .sortedWith(compareByDescending<XrdPhaseMatchResult> { it.scorePct }.thenByDescending { it.matchedCount })
            .take(maxResults)
    }
}
