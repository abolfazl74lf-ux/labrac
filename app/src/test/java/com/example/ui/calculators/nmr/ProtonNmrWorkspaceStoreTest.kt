package com.example.ui.calculators.nmr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ProtonNmrWorkspaceStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun saveAndLoadIndex_roundTripsMultipleSpectraWithSplitAnchorAndPeaks() {
        val dir = tempFolder.newFolder("proton_nmr_spectra")
        val store = ProtonNmrWorkspaceStore(dir)

        val cal1 = NmrCalibrationAxis(
            startAnchor = NmrCalibrationAnchor(normalizedX = 0.08f, ppm = 12.0),
            endAnchor = NmrCalibrationAnchor(normalizedX = 0.94f, ppm = 0.0),
            midAnchor = NmrCalibrationAnchor(normalizedX = 0.50f, ppm = 5.8),
            axisY = 0.85f
        )
        val peak1 = NmrPeak(
            id = "hp-1",
            ppm = 1.25,
            multiplicity = Multiplicity.TRIPLET,
            normalizedX = 0.85f,
            normalizedY = 0.42f,
            assignmentNote = "3H, –CH₃"
        )
        val peak2 = NmrPeak(
            id = "hp-2",
            ppm = 2.65,
            multiplicity = Multiplicity.QUARTET,
            normalizedX = 0.74f,
            normalizedY = 0.48f
        )

        val profileA = ProtonNmrSpectrumProfile(
            id = "hspec-a",
            title = "Compound 3b",
            solvent = "CDCl₃",
            frequencyMHz = 400,
            notes = "Fraction 7, 25 °C",
            imageFileName = store.imageFileNameFor("hspec-a"),
            isSampleChart = false,
            calibration = cal1.toRecord(),
            peaks = listOf(peak1.toRecord(), peak2.toRecord()),
            tolerancePpm = 0.15,
            createdAtMillis = 1000L,
            updatedAtMillis = 2000L
        )
        val profileB = ProtonNmrSpectrumProfile(
            id = "hspec-b",
            title = "Peptide Hydrogel",
            solvent = "D₂O",
            frequencyMHz = 600,
            notes = "Water suppression",
            imageFileName = null,
            isSampleChart = false,
            calibration = NmrCalibrationAxis().toRecord(),
            peaks = emptyList(),
            tolerancePpm = 0.25,
            createdAtMillis = 1500L,
            updatedAtMillis = 2500L
        )

        store.saveIndex(
            ProtonNmrWorkspaceIndex(
                activeProfileId = "hspec-a",
                profiles = listOf(profileA, profileB)
            )
        )

        assertFalse(File(dir, "${ProtonNmrWorkspaceStore.INDEX_FILE_NAME}.tmp").exists())
        assertTrue(File(dir, ProtonNmrWorkspaceStore.INDEX_FILE_NAME).exists())

        val reloaded = store.loadIndex()
        assertEquals("hspec-a", reloaded.activeProfileId)
        assertEquals(2, reloaded.profiles.size)

        val loadedA = reloaded.profiles.first { it.id == "hspec-a" }
        assertEquals("Compound 3b", loadedA.title)
        assertEquals("CDCl₃", loadedA.solvent)
        assertEquals(400, loadedA.frequencyMHz)
        assertEquals("Fraction 7, 25 °C", loadedA.notes)
        assertEquals(0.15, loadedA.tolerancePpm, 0.001)

        val restoredAxis = loadedA.calibration.toAxis()
        assertEquals(12.0, restoredAxis.startAnchor.ppm, 0.001)
        assertEquals(0.0, restoredAxis.endAnchor.ppm, 0.001)
        assertNotNull(restoredAxis.midAnchor)
        assertEquals(5.8, restoredAxis.midAnchor!!.ppm, 0.001)
        assertEquals(0.85f, restoredAxis.axisY, 0.001f)

        val restoredPeaks = loadedA.peaks.map { it.toPeak() }
        assertEquals(2, restoredPeaks.size)
        assertEquals(Multiplicity.TRIPLET, restoredPeaks[0].multiplicity)
        assertEquals(0.42f, restoredPeaks[0].normalizedY, 0.001f)
        assertEquals("3H, –CH₃", restoredPeaks[0].assignmentNote)
        assertEquals(Multiplicity.QUARTET, restoredPeaks[1].multiplicity)
    }

    @Test
    fun loadIndex_handlesMissingOrCorruptJsonAndMissingActiveId() {
        val dir = tempFolder.newFolder("corrupt_proton_dir")
        val store = ProtonNmrWorkspaceStore(dir)

        val empty = store.loadIndex()
        assertNull(empty.activeProfileId)
        assertTrue(empty.profiles.isEmpty())

        File(dir, ProtonNmrWorkspaceStore.INDEX_FILE_NAME).writeText("{bad json")
        val corrupt = store.loadIndex()
        assertNull(corrupt.activeProfileId)
        assertTrue(corrupt.profiles.isEmpty())

        val p = ProtonNmrSpectrumProfile(id = "only-proton", title = "Fallback ¹H")
        store.saveIndex(ProtonNmrWorkspaceIndex(activeProfileId = "deleted-id", profiles = listOf(p)))
        val fallback = store.loadIndex()
        assertEquals("only-proton", fallback.activeProfileId)
        assertEquals(1, fallback.profiles.size)
    }

    @Test
    fun deleteImage_removesPersistedFile() {
        val dir = tempFolder.newFolder("proton_img_cleanup")
        val store = ProtonNmrWorkspaceStore(dir)
        val fileName = store.imageFileNameFor("hspec-del")
        val dummyFile = store.imageFile(fileName)
        dummyFile.writeBytes(byteArrayOf(9, 8, 7))
        assertTrue(dummyFile.exists())

        store.deleteImage(fileName)
        assertFalse(dummyFile.exists())
    }

    @Test
    fun nmrDatabase_usesUnicodeNotationAndNormalizedSearchMatchesAsciiAndUnicode() {
        val allText = NmrAnalyzerViewModel.DEFAULT_NMR_DATABASE.joinToString("\n") {
            "${it.protonEnvironment} | ${it.functionalGroup} | ${it.notes}"
        }

        // Verify proper Unicode formatting
        assertTrue(allText.contains("–CH₃"))
        assertTrue(allText.contains("–CH₂–"))
        assertTrue(allText.contains("R–NH₂"))
        assertTrue(allText.contains("Ac–CH₃"))
        assertTrue(allText.contains("–CH₂–CH₂–O–"))
        assertTrue(allText.contains("C=C–CH"))
        assertTrue(allText.contains("Ar–H"))
        assertTrue(allText.contains("R–CO–NH"))
        assertTrue(allText.contains("D₂O"))

        // Verify raw ASCII forms eliminated
        assertFalse(allText.contains("-CH3"))
        assertFalse(allText.contains("-CH2-"))
        assertFalse(allText.contains("R-NH2"))
        assertFalse(allText.contains("Ac-CH3"))
        assertFalse(allText.contains("C=C-CH"))
        assertFalse(allText.contains("Ar-H"))
        assertFalse(allText.contains("R-CO-NH"))
        assertFalse(allText.contains("D2O"))

        // Verify normalized search bridges ASCII queries to Unicode database text
        assertTrue(NmrAnalyzerViewModel.normalizeChemicalText("D₂O").contains(NmrAnalyzerViewModel.normalizeChemicalText("D2O")))
        assertTrue(NmrAnalyzerViewModel.normalizeChemicalText("–CH₃").contains(NmrAnalyzerViewModel.normalizeChemicalText("CH3")))
        assertTrue(NmrAnalyzerViewModel.normalizeChemicalText("Ar–H").contains(NmrAnalyzerViewModel.normalizeChemicalText("Ar-H")))
        assertTrue(NmrAnalyzerViewModel.normalizeChemicalText("CDCl₃").contains(NmrAnalyzerViewModel.normalizeChemicalText("CDCl3")))
        assertTrue(NmrAnalyzerViewModel.normalizeChemicalText("DMSO-d₆").contains(NmrAnalyzerViewModel.normalizeChemicalText("DMSO-d6")))
        assertTrue(NmrAnalyzerViewModel.normalizeChemicalText("CD₃OD").contains(NmrAnalyzerViewModel.normalizeChemicalText("CD3OD")))

        // Verify migrated science info sheet sections
        assertTrue(ProtonNmrScienceInfoSections.size >= 4)
        val combinedScience = ProtonNmrScienceInfoSections.joinToString("\n") { "${it.first}: ${it.second}" }
        assertTrue(combinedScience.contains("¹H-NMR"))
        assertTrue(combinedScience.contains("M = n + 1"))
        assertTrue(combinedScience.contains("Cu²⁺"))
        assertTrue(combinedScience.contains("CDCl₃"))
    }

    @Test
    fun calibration2dAnchors_roundTripIndependentYAndInterpolateTilt() {
        val dir = tempFolder.newFolder("proton_2d_anchors")
        val store = ProtonNmrWorkspaceStore(dir)

        val tiltedAxis = NmrCalibrationAxis(
            startAnchor = NmrCalibrationAnchor(normalizedX = 0.10f, ppm = 12.0, normalizedY = 0.72f),
            endAnchor = NmrCalibrationAnchor(normalizedX = 0.90f, ppm = 0.0, normalizedY = 0.88f),
            midAnchor = NmrCalibrationAnchor(normalizedX = 0.50f, ppm = 5.5, normalizedY = 0.76f),
            axisY = 0.80f
        )

        val profile = ProtonNmrSpectrumProfile(
            id = "tilt-test",
            title = "Tilted Photo ¹H",
            calibration = tiltedAxis.toRecord()
        )
        store.saveIndex(ProtonNmrWorkspaceIndex(activeProfileId = "tilt-test", profiles = listOf(profile)))

        val reloadedAxis = store.loadIndex().profiles.single().calibration.toAxis()
        assertEquals(0.72f, reloadedAxis.resolvedStartY(), 0.001f)
        assertEquals(0.88f, reloadedAxis.resolvedEndY(), 0.001f)
        assertEquals(0.76f, reloadedAxis.resolvedMidY()!!, 0.001f)

        // Check piecewise tilted baseline interpolation
        assertEquals(0.72f, reloadedAxis.baselineYAt(0.10f), 0.001f)
        assertEquals(0.74f, reloadedAxis.baselineYAt(0.30f), 0.001f)
        assertEquals(0.76f, reloadedAxis.baselineYAt(0.50f), 0.001f)
        assertEquals(0.82f, reloadedAxis.baselineYAt(0.70f), 0.001f)
        assertEquals(0.88f, reloadedAxis.baselineYAt(0.90f), 0.001f)
    }

    @Test
    fun legacyCalibrationRecordWithoutAnchorY_fallsBackToAxisY() {
        val legacyRecord = ProtonNmrCalibrationRecord(
            startX = 0.08f,
            startPpm = 12.0,
            endX = 0.95f,
            endPpm = 0.0,
            midX = 0.52f,
            midPpm = 6.0,
            axisY = 0.84f,
            startY = null,
            endY = null,
            midY = null
        )

        val restored = legacyRecord.toAxis()
        assertEquals(0.84f, restored.resolvedStartY(), 0.001f)
        assertEquals(0.84f, restored.resolvedEndY(), 0.001f)
        assertEquals(0.84f, restored.resolvedMidY()!!, 0.001f)
        assertEquals(0.84f, restored.baselineYAt(0.35f), 0.001f)
    }
}

