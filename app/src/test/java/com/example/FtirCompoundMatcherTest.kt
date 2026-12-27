package com.example

import com.example.data.ir.FtirCompoundDatabase
import com.example.data.ir.FtirCompoundMatcher
import com.example.data.ir.FtirRefPeak
import com.example.data.ir.FtirReferenceCompound
import com.example.data.ir.FtirRegionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FtirCompoundMatcherTest {

    @Test
    fun starterLibrary_has30UniqueCompoundsWithValidPeaks() {
        val lib = FtirCompoundDatabase.starterLibrary()
        assertEquals(30, lib.compounds.size)
        assertEquals(30, lib.compounds.map { it.id }.toSet().size)
        assertTrue(lib.statusLabel.contains("Starter DB: 30 spectra"))
        lib.compounds.forEach { compound ->
            assertTrue("Empty peaks for ${compound.name}", compound.peaks.isNotEmpty())
            compound.peaks.forEach { peak ->
                assertTrue("Invalid wn for ${compound.name}: ${peak.wavenumber}", peak.wavenumber in 400f..4000f)
                assertTrue("Invalid intensity for ${compound.name}: ${peak.intensity}", peak.intensity in 0f..100f)
            }
        }
    }

    @Test
    fun fewerThanTwoPins_returnsEmptyList() {
        val lib = FtirCompoundDatabase.STARTER_COMPOUNDS
        assertTrue(FtirCompoundMatcher.matchCompounds(emptyList(), lib).isEmpty())
        assertTrue(FtirCompoundMatcher.matchCompounds(listOf(1685f), lib).isEmpty())
    }

    @Test
    fun acetophenonePeaks_rankAcetophenoneFirst() {
        val acetophenonePins = listOf(3060f, 2965f, 1685f, 1265f, 760f, 690f)
        val results = FtirCompoundMatcher.matchCompounds(
            userPinWavenumbers = acetophenonePins,
            library = FtirCompoundDatabase.STARTER_COMPOUNDS,
            toleranceCm = 25f
        )
        assertTrue(results.isNotEmpty())
        assertEquals("Acetophenone", results.first().compound.name)
        assertTrue(results.first().scorePct >= 75)
        assertEquals(6, results.first().matchedUserPeaks)
        assertEquals(3, results.first().matchedFingerprintCount)
    }

    @Test
    fun fullFpWeighted_prioritizesFingerprintMatchesOverFunctionalGroupMatches() {
        val compoundFpMatch = FtirReferenceCompound(
            id = "T-FP",
            name = "Fingerprint Match",
            category = "Test",
            source = "Unit",
            peaks = listOf(FtirRefPeak(1200f, 80f), FtirRefPeak(800f, 80f))
        )
        val compoundFgMatch = FtirReferenceCompound(
            id = "T-FG",
            name = "Functional Group Match",
            category = "Test",
            source = "Unit",
            peaks = listOf(FtirRefPeak(1710f, 80f), FtirRefPeak(2950f, 80f))
        )
        // Two FG pins + two FP pins; each compound explains exactly two pins with exact Δν = 0
        val pins = listOf(2950f, 1710f, 1200f, 800f)
        val results = FtirCompoundMatcher.matchCompounds(
            userPinWavenumbers = pins,
            library = listOf(compoundFgMatch, compoundFpMatch),
            toleranceCm = 20f,
            regionMode = FtirRegionMode.FULL_FP_WEIGHTED
        )
        assertEquals(2, results.size)
        assertEquals("T-FP", results[0].compound.id)
        assertTrue(results[0].scorePct > results[1].scorePct)
    }

    @Test
    fun fingerprintOnly_ignoresFunctionalGroupPins() {
        val compound = FtirReferenceCompound(
            id = "T-1",
            name = "Mixed",
            category = "Test",
            source = "Unit",
            peaks = listOf(FtirRefPeak(3300f, 90f), FtirRefPeak(1700f, 90f), FtirRefPeak(1050f, 90f))
        )
        val onlyFgPins = listOf(3300f, 1700f)
        assertTrue(
            FtirCompoundMatcher.matchCompounds(
                userPinWavenumbers = onlyFgPins,
                library = listOf(compound),
                regionMode = FtirRegionMode.FINGERPRINT_ONLY
            ).isEmpty()
        )
    }

    @Test
    fun functionalGroupOnly_ignoresFingerprintPins() {
        val compound = FtirReferenceCompound(
            id = "T-2",
            name = "Mixed",
            category = "Test",
            source = "Unit",
            peaks = listOf(FtirRefPeak(3300f, 90f), FtirRefPeak(1700f, 90f), FtirRefPeak(1050f, 90f), FtirRefPeak(750f, 90f))
        )
        val onlyFpPins = listOf(1050f, 750f)
        assertTrue(
            FtirCompoundMatcher.matchCompounds(
                userPinWavenumbers = onlyFpPins,
                library = listOf(compound),
                regionMode = FtirRegionMode.FUNCTIONAL_GROUP_ONLY
            ).isEmpty()
        )
    }

    @Test
    fun gaussianDecay_prefersCloserPeakWithinTolerance() {
        val exact = FtirReferenceCompound(
            id = "EXACT", name = "Exact", category = "Test", source = "Unit",
            peaks = listOf(FtirRefPeak(1700f, 90f), FtirRefPeak(1050f, 90f))
        )
        val shifted = FtirReferenceCompound(
            id = "SHIFT", name = "Shifted", category = "Test", source = "Unit",
            peaks = listOf(FtirRefPeak(1718f, 90f), FtirRefPeak(1068f, 90f))
        )
        val results = FtirCompoundMatcher.matchCompounds(
            userPinWavenumbers = listOf(1700f, 1050f),
            library = listOf(shifted, exact),
            toleranceCm = 25f
        )
        assertEquals("EXACT", results[0].compound.id)
        assertEquals(100, results[0].scorePct)
        assertTrue(results[1].scorePct < 100)
    }

    @Test
    fun refMajorRecall_respectsAxisBounds() {
        // Compound has a huge major peak at 500 cm⁻¹ outside [900, 3500]
        val compound = FtirReferenceCompound(
            id = "BOUNDS", name = "Bounds Test", category = "Test", source = "Unit",
            peaks = listOf(
                FtirRefPeak(1700f, 80f),
                FtirRefPeak(1200f, 80f),
                FtirRefPeak(500f, 100f)
            )
        )
        val resultsInNarrowWindow = FtirCompoundMatcher.matchCompounds(
            userPinWavenumbers = listOf(1700f, 1200f),
            library = listOf(compound),
            toleranceCm = 20f,
            minWn = 900f,
            maxWn = 3500f
        )
        val resultsInWideWindow = FtirCompoundMatcher.matchCompounds(
            userPinWavenumbers = listOf(1700f, 1200f),
            library = listOf(compound),
            toleranceCm = 20f,
            minWn = 400f,
            maxWn = 4000f
        )
        assertEquals(100, resultsInNarrowWindow.first().scorePct)
        assertTrue(resultsInWideWindow.first().scorePct < 100)
    }

    @Test
    fun top40Cap_isEnforced() {
        val many = (1..60).map { i ->
            FtirReferenceCompound(
                id = "C-$i",
                name = "Compound $i",
                category = "Polymer",
                source = "Unit",
                peaks = listOf(FtirRefPeak(1700f, 90f), FtirRefPeak(1200f, 90f))
            )
        }
        val results = FtirCompoundMatcher.matchCompounds(
            userPinWavenumbers = listOf(1700f, 1200f),
            library = many
        )
        assertEquals(40, results.size)
    }

    @Test
    fun parseRawXySpectrum_autoDetectsTransmittanceAndAbsorbanceAndSkipsHeaders() {
        val sampleCsv = FtirCompoundMatcher.buildSamplePpXyCsv()
        val parsedT = FtirCompoundMatcher.parseRawXySpectrum(sampleCsv, "Sample PP")
        assertTrue(parsedT != null)
        assertTrue(parsedT!!.detectedTransmittance)
        assertTrue(parsedT.skippedHeaderLines >= 1)
        assertTrue(parsedT.points.first().wavenumber < parsedT.points.last().wavenumber)
        assertTrue(parsedT.points.size >= 200)

        val absCsv = buildString {
            appendLine("cm-1\tAbsorbance")
            for (wn in 500..3700 step 16) {
                val d = (wn - 1700.0) / 35.0
                val a = 0.02 + 0.9 * kotlin.math.exp(-0.5 * d * d)
                appendLine("$wn\t$a")
            }
        }
        val parsedA = FtirCompoundMatcher.parseRawXySpectrum(absCsv, "Sample A")
        assertTrue(parsedA != null)
        assertTrue(!parsedA!!.detectedTransmittance)
        assertEquals(1, parsedA.skippedHeaderLines)
    }

    @Test
    fun matchFullSpectrumHqi_isBaselineDriftImmuneAndHandlesTransmittance() {
        // Build a synthetic compound with both FP and FG bands
        val fpCenter = 1200.0
        val fgCenter = 2900.0
        val cleanAbs = DoubleArray(FtirCompoundMatcher.HQI_GRID_COUNT) { i ->
            val wn = (FtirCompoundMatcher.HQI_GRID_START + i * FtirCompoundMatcher.HQI_GRID_STEP).toDouble()
            val d1 = (wn - fpCenter) / 48.0
            val d2 = (wn - fgCenter) / 56.0
            0.8 * kotlin.math.exp(-0.5 * d1 * d1) + 0.7 * kotlin.math.exp(-0.5 * d2 * d2)
        }
        val refD1Double = FtirCompoundMatcher.computeFirstDerivative(cleanAbs)
        val maxAbsD1 = refD1Double.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-9)
        val refD1Bytes = ByteArray(FtirCompoundMatcher.HQI_GRID_COUNT) { i ->
            ((refD1Double[i] / maxAbsD1) * 99.0).toInt().coerceIn(-99, 99).toByte()
        }
        val refCompound = FtirReferenceCompound(
            id = "SYN-1",
            name = "Synthetic Standard",
            category = "Test",
            source = "Unit",
            peaks = listOf(FtirRefPeak(2900f, 85f), FtirRefPeak(1200f, 100f)),
            d1 = refD1Bytes
        )

        // Create a %T CSV with a strong linear baseline drift
        val driftedPercentT = buildString {
            appendLine("wn,%T")
            for (i in 0 until FtirCompoundMatcher.HQI_GRID_COUNT) {
                val wn = FtirCompoundMatcher.HQI_GRID_START + i * FtirCompoundMatcher.HQI_GRID_STEP
                val a = cleanAbs[i] + 0.08 + 0.00004 * (wn - 500)
                val pctT = (Math.pow(10.0, -a) * 100.0).coerceIn(1.0, 100.0)
                appendLine("$wn,$pctT")
            }
        }
        val parsed = FtirCompoundMatcher.parseRawXySpectrum(driftedPercentT)!!
        val results = FtirCompoundMatcher.matchFullSpectrumHqi(
            spectrum = parsed,
            library = listOf(refCompound),
            regionMode = FtirRegionMode.FULL_FP_WEIGHTED
        )
        assertEquals(1, results.size)
        val hqi = results.first().hqiPct ?: 0f
        assertTrue("Expected high HQI despite drift, got $hqi", hqi >= 95f)
    }

    @Test
    fun matchFullSpectrumHqi_respectsFingerprintAndFunctionalGroupMasks() {
        val fpBandOnly = DoubleArray(FtirCompoundMatcher.HQI_GRID_COUNT) { i ->
            val wn = (FtirCompoundMatcher.HQI_GRID_START + i * FtirCompoundMatcher.HQI_GRID_STEP).toDouble()
            val d = (wn - 1100.0) / 48.0
            kotlin.math.exp(-0.5 * d * d)
        }
        val fgBandOnly = DoubleArray(FtirCompoundMatcher.HQI_GRID_COUNT) { i ->
            val wn = (FtirCompoundMatcher.HQI_GRID_START + i * FtirCompoundMatcher.HQI_GRID_STEP).toDouble()
            val d = (wn - 2900.0) / 48.0
            kotlin.math.exp(-0.5 * d * d)
        }

        fun toD1Bytes(y: DoubleArray): ByteArray {
            val d1 = FtirCompoundMatcher.computeFirstDerivative(y)
            val m = d1.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-9)
            return ByteArray(d1.size) { ((d1[it] / m) * 99.0).toInt().coerceIn(-99, 99).toByte() }
        }

        val cFp = FtirReferenceCompound("FP-ONLY", "FP Match", "Test", "Unit", listOf(FtirRefPeak(1100f, 100f)), toD1Bytes(fpBandOnly))
        val cFg = FtirReferenceCompound("FG-ONLY", "FG Match", "Test", "Unit", listOf(FtirRefPeak(2900f, 100f)), toD1Bytes(fgBandOnly))

        val bothCsv = buildString {
            for (i in 0 until FtirCompoundMatcher.HQI_GRID_COUNT) {
                val wn = FtirCompoundMatcher.HQI_GRID_START + i * FtirCompoundMatcher.HQI_GRID_STEP
                appendLine("$wn,${fpBandOnly[i] + fgBandOnly[i]}")
            }
        }
        val parsed = FtirCompoundMatcher.parseRawXySpectrum(bothCsv)!!
        val fpHits = FtirCompoundMatcher.matchFullSpectrumHqi(parsed, listOf(cFp, cFg), FtirRegionMode.FINGERPRINT_ONLY)
        val fgHits = FtirCompoundMatcher.matchFullSpectrumHqi(parsed, listOf(cFp, cFg), FtirRegionMode.FUNCTIONAL_GROUP_ONLY)

        assertEquals("FP-ONLY", fpHits.first().compound.id)
        assertEquals("FG-ONLY", fgHits.first().compound.id)
    }

    @Test
    fun matchTracedCurve_toleratesPlus16CmLagAndTransmittanceInversion() {
        val fpCenter = 1200.0
        val fgCenter = 1700.0
        val cleanAbs = DoubleArray(FtirCompoundMatcher.HQI_GRID_COUNT) { i ->
            val wn = (FtirCompoundMatcher.HQI_GRID_START + i * FtirCompoundMatcher.HQI_GRID_STEP).toDouble()
            val d1 = (wn - fpCenter) / 48.0
            val d2 = (wn - fgCenter) / 48.0
            0.9 * kotlin.math.exp(-0.5 * d1 * d1) + 0.7 * kotlin.math.exp(-0.5 * d2 * d2)
        }
        val refD1Double = FtirCompoundMatcher.computeFirstDerivative(cleanAbs)
        val maxAbsD1 = refD1Double.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-9)
        val refD1Bytes = ByteArray(FtirCompoundMatcher.HQI_GRID_COUNT) { i ->
            ((refD1Double[i] / maxAbsD1) * 99.0).toInt().coerceIn(-99, 99).toByte()
        }
        val target = FtirReferenceCompound(
            id = "TR-TARGET",
            name = "Target Carbonyl",
            category = "Ketone",
            source = "Unit",
            peaks = listOf(FtirRefPeak(1700f, 78f), FtirRefPeak(1200f, 100f)),
            d1 = refD1Bytes
        )
        val decoy = FtirReferenceCompound(
            id = "TR-DECOY",
            name = "Decoy Alkane",
            category = "Polymer",
            source = "Unit",
            peaks = listOf(FtirRefPeak(2920f, 95f), FtirRefPeak(1456f, 80f)),
            d1 = ByteArray(FtirCompoundMatcher.HQI_GRID_COUNT) { i ->
                val wn = (FtirCompoundMatcher.HQI_GRID_START + i * FtirCompoundMatcher.HQI_GRID_STEP).toDouble()
                val raw = -(wn - 2920.0) / 30.0 * kotlin.math.exp(-0.5 * ((wn - 2920.0) / 30.0).let { it * it })
                (raw * 90.0).toInt().coerceIn(-99, 99).toByte()
            }
        )

        // Simulate a hand-traced %T curve shifted by +16 cm⁻¹ with baseline offset
        val tracedShift = 16.0
        val tracedPts = (0 until FtirCompoundMatcher.HQI_GRID_COUNT).map { i ->
            val wn = FtirCompoundMatcher.HQI_GRID_START + i * FtirCompoundMatcher.HQI_GRID_STEP
            val shiftedWn = wn - tracedShift
            val a = 0.9 * kotlin.math.exp(-0.5 * ((shiftedWn - fpCenter) / 48.0).let { it * it }) +
                0.7 * kotlin.math.exp(-0.5 * ((shiftedWn - fgCenter) / 48.0).let { it * it })
            val pctT = (90.0 - a * 68.0).coerceIn(5.0, 100.0).toFloat()
            com.example.data.ir.IrCurvePoint(wn.toFloat(), pctT)
        }

        val results = FtirCompoundMatcher.matchTracedCurve(
            tracedPoints = tracedPts,
            isTransmittance = true,
            yMaxVal = 100f,
            library = listOf(decoy, target),
            regionMode = FtirRegionMode.FULL_FP_WEIGHTED
        )
        assertTrue(results.isNotEmpty())
        assertEquals("TR-TARGET", results.first().compound.id)
        assertTrue("Expected composite score >= 80, got ${results.first().scorePct}", results.first().scorePct >= 80)
        assertEquals(-16, results.first().bestLagCm)
    }

    @Test
    fun matchCompounds_2dIntensitiesPreferMatchingHeightsAndPenalizeQuietUnpinnedPeaks() {
        val matchingHeights = FtirReferenceCompound(
            id = "INT-MATCH",
            name = "Matching Heights",
            category = "Test",
            source = "Unit",
            peaks = listOf(FtirRefPeak(1700f, 95f), FtirRefPeak(1200f, 40f))
        )
        val invertedHeights = FtirReferenceCompound(
            id = "INT-INVERT",
            name = "Inverted Heights",
            category = "Test",
            source = "Unit",
            peaks = listOf(FtirRefPeak(1700f, 25f), FtirRefPeak(1200f, 98f))
        )
        val extraQuietPeak = FtirReferenceCompound(
            id = "QUIET-MISS",
            name = "Extra Unpinned Strong Peak",
            category = "Test",
            source = "Unit",
            peaks = listOf(FtirRefPeak(1700f, 95f), FtirRefPeak(1200f, 40f), FtirRefPeak(3300f, 90f))
        )

        val results = FtirCompoundMatcher.matchCompounds(
            userPinWavenumbers = listOf(1700f, 1200f),
            userPinIntensities = listOf(95f, 40f),
            library = listOf(invertedHeights, extraQuietPeak, matchingHeights),
            toleranceCm = 20f
        )
        assertEquals(3, results.size)
        assertEquals("INT-MATCH", results[0].compound.id)
        assertTrue(results[0].scorePct > results[1].scorePct)
        assertTrue(results[0].peakMatches.first { it.refWn == 1700f }.userIntensityPct == 95f)
        // Quiet-region penalty should push extraQuietPeak strictly below exact matchingHeights
        val quietScore = results.first { it.compound.id == "QUIET-MISS" }.scorePct
        assertTrue("Expected quiet-region penalty to lower score below 100, got $quietScore", quietScore < results[0].scorePct)
    }
}
