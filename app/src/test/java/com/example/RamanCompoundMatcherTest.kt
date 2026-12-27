package com.example

import com.example.data.raman.RamanCompoundDatabase
import com.example.data.raman.RamanCompoundMatcher
import com.example.data.raman.RamanDomainFilter
import com.example.data.raman.RamanRefPeak
import com.example.data.raman.RamanReferenceCompound
import com.example.data.raman.RamanRegionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RamanCompoundMatcherTest {

    @Test
    fun starterLibrary_hasUniqueValidStandards() {
        val lib = RamanCompoundDatabase.starterLibrary()
        assertTrue(lib.compounds.size >= 35)
        assertEquals(lib.compounds.size, lib.compounds.map { it.id }.toSet().size)
        assertTrue(lib.statusLabel.contains("Starter DB:"))
        lib.compounds.forEach { compound ->
            assertTrue("Empty peaks for ${compound.name}", compound.peaks.isNotEmpty())
            compound.peaks.forEach { peak ->
                assertTrue("Invalid shift for ${compound.name}: ${peak.shift}", peak.shift >= 50f)
                assertTrue("Invalid intensity for ${compound.name}: ${peak.intensity}", peak.intensity in 0f..100f)
            }
        }
    }

    @Test
    fun emptyPins_returnsEmptyList() {
        assertTrue(RamanCompoundMatcher.matchCompounds(emptyList(), RamanCompoundDatabase.STARTER_COMPOUNDS).isEmpty())
    }

    @Test
    fun singleSharpPeak_identifiesSiliconAndDiamond() {
        val siHits = RamanCompoundMatcher.matchCompounds(
            userPinShifts = listOf(520.7f),
            library = RamanCompoundDatabase.STARTER_COMPOUNDS,
            toleranceCm = 15f
        )
        assertTrue(siHits.isNotEmpty())
        assertEquals("Silicon", siHits.first().compound.name)

        val diamondHits = RamanCompoundMatcher.matchCompounds(
            userPinShifts = listOf(1332f),
            library = RamanCompoundDatabase.STARTER_COMPOUNDS,
            toleranceCm = 15f
        )
        assertTrue(diamondHits.isNotEmpty())
        assertEquals("Diamond", diamondHits.first().compound.name)
    }

    @Test
    fun polystyreneAndAnatase_rankFirstOverPolymorphs() {
        val psHits = RamanCompoundMatcher.matchCompounds(
            userPinShifts = listOf(621f, 1001f, 1032f, 1602f, 3054f),
            library = RamanCompoundDatabase.STARTER_COMPOUNDS,
            toleranceCm = 20f
        )
        assertEquals("Polystyrene (PS)", psHits.first().compound.name)
        assertTrue(psHits.first().scorePct >= 85)

        val anataseHits = RamanCompoundMatcher.matchCompounds(
            userPinShifts = listOf(144f, 399f, 516f, 639f),
            library = RamanCompoundDatabase.STARTER_COMPOUNDS,
            toleranceCm = 20f
        )
        assertEquals("Anatase", anataseHits.first().compound.name)
        assertTrue(anataseHits.first().scorePct >= 90)
    }

    @Test
    fun domainFilters_separateMineralsAndPolymers() {
        val lib = RamanCompoundDatabase.STARTER_COMPOUNDS
        val minerals = RamanCompoundMatcher.matchCompounds(
            userPinShifts = listOf(1001f, 1086f, 464f),
            library = lib,
            toleranceCm = 25f,
            domainFilter = RamanDomainFilter.MINERALS_INORGANICS_ROD
        )
        assertTrue(minerals.isNotEmpty())
        assertTrue(minerals.all { RamanCompoundMatcher.isMineralOrInorganic(it.compound) })

        val polymers = RamanCompoundMatcher.matchCompounds(
            userPinShifts = listOf(1001f, 1086f, 464f),
            library = lib,
            toleranceCm = 25f,
            domainFilter = RamanDomainFilter.POLYMERS_ORGANICS_OPEN_SPECY
        )
        assertTrue(polymers.isNotEmpty())
        assertTrue(polymers.all { !RamanCompoundMatcher.isMineralOrInorganic(it.compound) })
    }

    @Test
    fun fullSpectrum_boostsFingerprintAndLatticeOverHighChBands() {
        val fpCandidate = RamanReferenceCompound(
            id = "FP", name = "Fingerprint Hit", category = "Polymer", source = "Unit",
            peaks = listOf(RamanRefPeak(450f, 90f), RamanRefPeak(1000f, 90f))
        )
        val chCandidate = RamanReferenceCompound(
            id = "CH", name = "CH Hit", category = "Polymer", source = "Unit",
            peaks = listOf(RamanRefPeak(2900f, 90f), RamanRefPeak(3050f, 90f))
        )
        val hits = RamanCompoundMatcher.matchCompounds(
            userPinShifts = listOf(450f, 1000f, 2900f, 3050f),
            library = listOf(chCandidate, fpCandidate),
            toleranceCm = 15f,
            regionMode = RamanRegionMode.FULL_SPECTRUM
        )
        assertEquals("FP", hits[0].compound.id)
        assertTrue(hits[0].scorePct > hits[1].scorePct)
    }

    @Test
    fun regionMasks_filterCorrectShiftRanges() {
        val sample = RamanReferenceCompound(
            id = "MIX", name = "Mixed", category = "Mineral", source = "ROD",
            peaks = listOf(RamanRefPeak(200f, 90f), RamanRefPeak(1000f, 90f), RamanRefPeak(2900f, 90f))
        )
        assertTrue(
            RamanCompoundMatcher.matchCompounds(
                listOf(1000f, 2900f),
                listOf(sample),
                regionMode = RamanRegionMode.LATTICE_LOW
            ).isEmpty()
        )
        assertTrue(
            RamanCompoundMatcher.matchCompounds(
                listOf(200f, 2900f),
                listOf(sample),
                regionMode = RamanRegionMode.FINGERPRINT
            ).isEmpty()
        )
        assertTrue(
            RamanCompoundMatcher.matchCompounds(
                listOf(200f, 1000f),
                listOf(sample),
                regionMode = RamanRegionMode.HIGH_SHIFT
            ).isEmpty()
        )
    }

    @Test
    fun top40Cap_isEnforced() {
        val many = (1..60).map { i ->
            RamanReferenceCompound(
                id = "R-$i", name = "Standard $i", category = "Polymer", source = "Unit",
                peaks = listOf(RamanRefPeak(1000f, 90f), RamanRefPeak(1600f, 80f))
            )
        }
        val hits = RamanCompoundMatcher.matchCompounds(
            userPinShifts = listOf(1000f, 1600f),
            library = many
        )
        assertEquals(40, hits.size)
    }

    @Test
    fun parseRawXySpectrum_skipsHeadersSortsAndRejectsShortInputs() {
        val rawCsv = buildString {
            appendLine("# Raman export")
            appendLine("shift\tintensity")
            appendLine("1200\t10.0")
            appendLine("1000\t95.0")
            appendLine("1000\t105.0")
            appendLine("800;12.0")
            appendLine("600, 15.0")
            appendLine("400, 18.0")
            appendLine("200, 20.0")
            appendLine("150, 22.0")
            appendLine("1400, 8.0")
        }
        val parsed = RamanCompoundMatcher.parseRawXySpectrum(rawCsv, "Test Export").getOrThrow()
        assertEquals("Test Export", parsed.sourceLabel)
        assertEquals(8, parsed.points.size)
        assertEquals(150f, parsed.minShift, 0.01f)
        assertEquals(1400f, parsed.maxShift, 0.01f)
        val merged1000 = parsed.points.first { it.shift == 1000f }
        assertEquals(100f, merged1000.intensity, 0.01f)

        val tooFew = RamanCompoundMatcher.parseRawXySpectrum("150,10\n500,20\n1000,30")
        assertTrue(tooFew.isFailure)

        val tooNarrow = (1..12).joinToString("\n") { i -> "${500 + i * 2},10.0" }
        assertTrue(RamanCompoundMatcher.parseRawXySpectrum(tooNarrow).isFailure)
    }

    @Test
    fun computeNormalizedIntensityGrid_subtractsFloorAndUsesExact200PointGrid() {
        val csv = RamanCompoundMatcher.buildSamplePolystyreneXyCsv()
        val parsed = RamanCompoundMatcher.parseRawXySpectrum(csv, "PS").getOrThrow()
        val grid = RamanCompoundMatcher.computeNormalizedIntensityGrid(parsed)
        assertEquals(RamanCompoundMatcher.HQI_GRID_COUNT, grid.values.size)
        assertEquals(200, grid.values.size)
        assertTrue(grid.validMask.all { it })
        assertTrue(grid.values.maxOrNull()!! in 99.5..100.5)
        assertTrue(grid.values.minOrNull()!! >= 0.0)
    }

    @Test
    fun matchFullSpectrumHqi_isImmuneToFluorescenceDrift() {
        val cleanCsv = RamanCompoundMatcher.buildSampleAnataseXyCsv()
        val cleanParsed = RamanCompoundMatcher.parseRawXySpectrum(cleanCsv).getOrThrow()
        val cleanGrid = RamanCompoundMatcher.computeNormalizedIntensityGrid(cleanParsed)
        val cleanD1 = RamanCompoundMatcher.computeFirstDerivative(cleanGrid.values)
        val maxAbs = cleanD1.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-6)
        val quantD1 = ByteArray(cleanD1.size) { i ->
            ((cleanD1[i] / maxAbs) * 99.0).toInt().coerceIn(-99, 99).toByte()
        }

        val target = RamanReferenceCompound(
            id = "ROD-ANATASE",
            name = "Anatase",
            formula = "TiO₂",
            category = "Mineral / Oxide",
            source = "ROD (CC0)",
            peaks = listOf(RamanRefPeak(144f, 100f), RamanRefPeak(399f, 28f), RamanRefPeak(639f, 42f)),
            d1 = quantD1
        )

        val distractorD1 = ByteArray(RamanCompoundMatcher.HQI_GRID_COUNT) { i ->
            if (i in 100..110) (i - 105).toByte() else 0
        }
        val distractor = RamanReferenceCompound(
            id = "OS-OTHER",
            name = "Distractor",
            category = "Polymer",
            source = "Open Specy (CC BY 4.0)",
            peaks = listOf(RamanRefPeak(1800f, 100f)),
            d1 = distractorD1
        )

        // Add strong fluorescence offset + linear drift + realistic broad Gaussian hump
        val driftedPoints = cleanParsed.points.map { pt ->
            val humpD = (pt.shift - 1800f) / 1100f
            val fluorescence = 450f + 0.08f * pt.shift + 75f * kotlin.math.exp((-humpD * humpD).toDouble()).toFloat()
            pt.copy(intensity = pt.intensity + fluorescence)
        }
        val driftedSpectrum = cleanParsed.copy(points = driftedPoints)

        val hits = RamanCompoundMatcher.matchFullSpectrumHqi(
            spectrum = driftedSpectrum,
            library = listOf(distractor, target),
            domainFilter = RamanDomainFilter.ALL,
            regionMode = RamanRegionMode.FULL_SPECTRUM
        )
        assertTrue(hits.isNotEmpty())
        assertEquals("ROD-ANATASE", hits.first().compound.id)
        val hqi = hits.first().hqiPct!!
        assertTrue("Expected HQI >= 95% despite fluorescence drift, got $hqi", hqi >= 95f)
    }

    @Test
    fun matchFullSpectrumHqi_respectsDomainFilterAndRegionMasks() {
        val psParsed = RamanCompoundMatcher.parseRawXySpectrum(RamanCompoundMatcher.buildSamplePolystyreneXyCsv()).getOrThrow()
        val psGrid = RamanCompoundMatcher.computeNormalizedIntensityGrid(psParsed)
        val psD1 = RamanCompoundMatcher.computeFirstDerivative(psGrid.values)
        val maxAbs = psD1.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-6)
        val quantD1 = ByteArray(psD1.size) { i ->
            ((psD1[i] / maxAbs) * 99.0).toInt().coerceIn(-99, 99).toByte()
        }

        val polymer = RamanReferenceCompound(
            id = "OS-PS", name = "Polystyrene", category = "Polymer",
            source = "Open Specy (CC BY 4.0)",
            peaks = listOf(RamanRefPeak(1001f, 100f), RamanRefPeak(3054f, 58f)),
            d1 = quantD1
        )
        val mineral = RamanReferenceCompound(
            id = "ROD-MIN", name = "Mineral Copy", category = "Mineral",
            source = "ROD (CC0)",
            peaks = listOf(RamanRefPeak(1001f, 100f), RamanRefPeak(3054f, 58f)),
            d1 = quantD1
        )

        val onlyMinerals = RamanCompoundMatcher.matchFullSpectrumHqi(
            spectrum = psParsed,
            library = listOf(polymer, mineral),
            domainFilter = RamanDomainFilter.MINERALS_INORGANICS_ROD
        )
        assertEquals(1, onlyMinerals.size)
        assertEquals("ROD-MIN", onlyMinerals.first().compound.id)

        val onlyPolymers = RamanCompoundMatcher.matchFullSpectrumHqi(
            spectrum = psParsed,
            library = listOf(polymer, mineral),
            domainFilter = RamanDomainFilter.POLYMERS_ORGANICS_OPEN_SPECY
        )
        assertEquals(1, onlyPolymers.size)
        assertEquals("OS-PS", onlyPolymers.first().compound.id)

        val fpHits = RamanCompoundMatcher.matchFullSpectrumHqi(
            spectrum = psParsed,
            library = listOf(polymer),
            regionMode = RamanRegionMode.FINGERPRINT
        )
        assertTrue(fpHits.isNotEmpty() && fpHits.first().hqiPct!! >= 98f)

        val highHits = RamanCompoundMatcher.matchFullSpectrumHqi(
            spectrum = psParsed,
            library = listOf(polymer),
            regionMode = RamanRegionMode.HIGH_SHIFT
        )
        assertTrue(highHits.isNotEmpty() && highHits.first().hqiPct!! >= 98f)
    }
}

