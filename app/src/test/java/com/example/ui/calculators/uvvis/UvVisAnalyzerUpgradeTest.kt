package com.example.ui.calculators.uvvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.math.abs
import kotlin.math.exp

class UvVisAnalyzerUpgradeTest {

    @Test
    fun workspaceStore_roundTripsProfilesSanitizesBadDataAndDeletesImages() {
        val tempDir = Files.createTempDirectory("uvvis_ws_test").toFile()
        try {
            val store = UvVisWorkspaceStore(tempDir)
            val dummyImg = File(tempDir, "img_p1.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            assertTrue(dummyImg.exists())

            val p1 = UvVisSpectrumProfile(
                id = "p1",
                title = "Au NPs 20 nm",
                yAxisQuantity = YAxisQuantity.ABSORBANCE.name,
                mediumOrSolvent = "Water",
                notes = "Citrate stabilized",
                imageFileName = "img_p1.png",
                isSampleChart = false,
                peaks = listOf(UvVisPeak(id = "pk1", wavelengthNm = 522.4, yValue = 1.12, note = "LSPR")),
                peakToleranceNm = 15.0,
                transitionType = TaucTransitionType.DIRECT_ALLOWED.name,
                fitWindowLowEv = 3.5f,
                fitWindowHighEv = 2.9f // intentionally inverted to verify sanitizer swaps
            )
            store.saveIndex(UvVisWorkspaceIndex(activeProfileId = "p1", profiles = listOf(p1)))

            val loaded = store.loadIndex()
            assertEquals("p1", loaded.activeProfileId)
            assertEquals(1, loaded.profiles.size)
            val restored = loaded.profiles.first()
            assertEquals("Au NPs 20 nm", restored.title)
            assertEquals("Water", restored.mediumOrSolvent)
            assertEquals(1, restored.peaks.size)
            assertEquals(522.4, restored.peaks.first().wavelengthNm, 1e-6)
            assertEquals(2.9f, restored.fitWindowLowEv!!, 1e-4f)
            assertEquals(3.5f, restored.fitWindowHighEv!!, 1e-4f)

            store.deleteImage("img_p1.png")
            assertFalse(dummyImg.exists())

            // Corrupt/invalid enums & NaN node filtering
            val sanitized = store.sanitizeProfile(
                UvVisSpectrumProfile(
                    id = "",
                    title = " ",
                    yAxisQuantity = "BOGUS",
                    transitionType = "BOGUS",
                    peakToleranceNm = Double.NaN,
                    controlNodes = listOf(
                        UvVisControlNode(id = "bad", point = UvVisNormalizedPoint(Float.NaN, 0.5f)),
                        UvVisControlNode(id = "good", point = UvVisNormalizedPoint(1.4f, -0.2f))
                    ),
                    peaks = listOf(
                        UvVisPeak(id = "bad_pk", wavelengthNm = -10.0, yValue = 1.0),
                        UvVisPeak(id = "ok_pk", wavelengthNm = 400.0, yValue = 0.8)
                    )
                )
            )
            assertTrue(sanitized.id.isNotBlank())
            assertEquals(YAxisQuantity.ABSORBANCE.name, sanitized.yAxisQuantity)
            assertEquals(TaucTransitionType.DIRECT_ALLOWED.name, sanitized.transitionType)
            assertEquals(15.0, sanitized.peakToleranceNm, 1e-6)
            assertEquals(1, sanitized.controlNodes.size)
            assertEquals(1.0f, sanitized.controlNodes.first().point.u, 1e-6f)
            assertEquals(0.0f, sanitized.controlNodes.first().point.v, 1e-6f)
            assertEquals(1, sanitized.peaks.size)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun detectPeaksFromCurve_findsAbsorbanceMaximaAndTransmittanceMinima() {
        // Two Gaussian Absorbance peaks at 280 nm and 525 nm
        val absCurve = (0..180).map { i ->
            val wl = 200.0 + i * 3.0
            val y = 0.05 +
                1.2 * exp(-((wl - 280.0) * (wl - 280.0)) / (2.0 * 18.0 * 18.0)) +
                0.85 * exp(-((wl - 525.0) * (wl - 525.0)) / (2.0 * 22.0 * 22.0))
            UvVisDataPoint(wavelengthNm = wl, yValue = y)
        }
        val absPeaks = detectPeaksFromCurve(absCurve, YAxisQuantity.ABSORBANCE)
        assertEquals(2, absPeaks.size)
        assertTrue(abs(absPeaks[0].wavelengthNm - 280.0) < 6.0)
        assertTrue(abs(absPeaks[1].wavelengthNm - 525.0) < 6.0)

        // Corresponding %T dips at 280 nm and 525 nm
        val tCurve = absCurve.map { pt ->
            UvVisDataPoint(wavelengthNm = pt.wavelengthNm, yValue = (100.0 - pt.yValue * 65.0).coerceIn(2.0, 99.0))
        }
        val tDips = detectPeaksFromCurve(tCurve, YAxisQuantity.TRANSMITTANCE)
        assertEquals(2, tDips.size)
        assertTrue(abs(tDips[0].wavelengthNm - 280.0) < 6.0)
        assertTrue(abs(tDips[1].wavelengthNm - 525.0) < 6.0)
    }

    @Test
    fun visibleColorPair_mapsVisibleAndReturnsNullOutside() {
        assertNull(visibleColorPair(254.0))
        assertNull(visibleColorPair(820.0))

        val violet = visibleColorPair(405.0)
        assertNotNull(violet)
        assertEquals("Violet", violet!!.absorbedName)

        val green = visibleColorPair(525.0)
        assertNotNull(green)
        assertEquals("Green", green!!.absorbedName)
        assertEquals("Magenta", green.perceivedName)

        val red = visibleColorPair(664.0)
        assertNotNull(red)
        assertEquals("Red", red!!.absorbedName)
    }

    @Test
    fun librarySearch_matchesAsciiQueriesAgainstUnicodeEntries() {
        val tio2 = UvVisLibraryRepository.search("TiO2", UvVisLibraryCategory.SEMICONDUCTOR_EG)
        assertTrue(tio2.any { it.name.contains("TiO₂") })

        val gc3n4 = UvVisLibraryRepository.search("g-C3N4", UvVisLibraryCategory.ALL)
        assertTrue(gc3n4.any { it.id == "semi_g_c3n4" })

        val fe2o3 = UvVisLibraryRepository.search("Fe2O3", UvVisLibraryCategory.ALL)
        assertTrue(fe2o3.any { it.id == "semi_fe2o3" })

        val piPi = UvVisLibraryRepository.search("pi-pi*", UvVisLibraryCategory.ORGANIC_CHROMOPHORES)
        assertTrue(piPi.size >= 5)

        val bivo4 = UvVisLibraryRepository.search("BiVO4", UvVisLibraryCategory.ALL)
        assertTrue(bivo4.any { it.id == "semi_bivo4" })

        val no2 = UvVisLibraryRepository.search("NO2", UvVisLibraryCategory.ORGANIC_CHROMOPHORES)
        assertTrue(no2.any { it.id == "org_nitro" })

        val au = UvVisLibraryRepository.search("Au", UvVisLibraryCategory.NANOMATERIALS_LSPR)
        assertTrue(au.any { it.id == "nano_au_lspr" })

        val cutoffs = UvVisLibraryRepository.search("", UvVisLibraryCategory.SOLVENT_CUTOFFS)
        assertEquals(13, cutoffs.size)
        assertTrue(cutoffs.all { !it.canPinToCanvas })
    }

    @Test
    fun peakPhotonEnergyMatchesPlanckConstantAndViewModelPinNudgeDeleteWorks() {
        val peak = UvVisPeak(wavelengthNm = 400.0, yValue = 1.0)
        assertEquals(1239.84193 / 400.0, peak.photonEnergyEv, 1e-4)

        val vm = UvVisBandGapViewModel()
        vm.pinLibraryPeakToCanvas(524.0, "Au NPs LSPR")
        assertEquals(UvVisTab.DIGITIZER, vm.uiState.value.activeTab)
        assertEquals(UvVisMode.PEAKS, vm.uiState.value.activeMode)
        assertEquals(1, vm.uiState.value.peaks.size)

        vm.nudgeSelectedPeak(5.0)
        assertEquals(529.0, vm.uiState.value.peaks.first().wavelengthNm, 1e-4)

        val report = vm.buildShareReport(includeCsv = false)
        assertNotNull(report)
        assertTrue(report!!.contains("Pinned UV-Vis Peaks (1):"))
        assertTrue(report.contains("529.0 nm"))

        vm.deleteSelectedPeak()
        assertTrue(vm.uiState.value.peaks.isEmpty())
    }

    @Test
    fun scienceInfoAndLibraryMatchesArePopulated() {
        assertTrue(UvVisScienceInfoSections.size >= 4)
        val matches = UvVisLibraryRepository.findMatches(522.0, toleranceNm = 15.0)
        assertTrue(matches.any { it.id == "nano_au_lspr" })
    }
}
