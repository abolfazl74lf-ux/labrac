package com.example.ui.calculators.carbonnmr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CarbonNmrWorkspaceStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun saveAndLoadIndex_roundTripsMultipleSpectraWithSplitAnchorAndPeaks() {
        val dir = tempFolder.newFolder("carbon_nmr_spectra")
        val store = CarbonNmrWorkspaceStore(dir)

        val cal1 = CarbonNmrCalibrationAxis(
            startAnchor = CarbonNmrCalibrationAnchor(normalizedX = 0.08f, ppm = 220.0),
            endAnchor = CarbonNmrCalibrationAnchor(normalizedX = 0.94f, ppm = 0.0),
            midAnchor = CarbonNmrCalibrationAnchor(normalizedX = 0.50f, ppm = 105.0),
            axisY = 0.84f
        )
        val peak1 = Carbon13Peak(
            id = "p-1",
            ppm = 171.2,
            carbonType = CarbonType.CARBONYL,
            normalizedX = 0.25f,
            assignmentNote = "Ester C=O"
        )
        val peak2 = Carbon13Peak(
            id = "p-2",
            ppm = 60.5,
            carbonType = CarbonType.METHYLENE,
            normalizedX = 0.72f
        )

        val profileA = CarbonNmrSpectrumProfile(
            id = "spec-a",
            title = "Product 4a",
            solvent = "CDCl₃",
            frequencyMHz = 100,
            notes = "Column fraction 12",
            imageFileName = store.imageFileNameFor("spec-a"),
            isSampleChart = false,
            calibration = cal1.toRecord(),
            peaks = listOf(peak1.toRecord(), peak2.toRecord()),
            tolerancePpm = 3.5,
            createdAtMillis = 1000L,
            updatedAtMillis = 2000L
        )
        val profileB = CarbonNmrSpectrumProfile(
            id = "spec-b",
            title = "Hydrogel Crosslinker",
            solvent = "DMSO-d₆",
            frequencyMHz = 125,
            notes = "25 °C",
            imageFileName = null,
            isSampleChart = false,
            calibration = CarbonNmrCalibrationAxis().toRecord(),
            peaks = emptyList(),
            tolerancePpm = 5.0,
            createdAtMillis = 1500L,
            updatedAtMillis = 2500L
        )

        store.saveIndex(
            CarbonNmrWorkspaceIndex(
                activeProfileId = "spec-a",
                profiles = listOf(profileA, profileB)
            )
        )

        // Ensure atomic temp file was cleaned up after rename
        assertFalse(File(dir, "${CarbonNmrWorkspaceStore.INDEX_FILE_NAME}.tmp").exists())
        assertTrue(File(dir, CarbonNmrWorkspaceStore.INDEX_FILE_NAME).exists())

        val reloaded = store.loadIndex()
        assertEquals("spec-a", reloaded.activeProfileId)
        assertEquals(2, reloaded.profiles.size)

        val loadedA = reloaded.profiles.first { it.id == "spec-a" }
        assertEquals("Product 4a", loadedA.title)
        assertEquals("CDCl₃", loadedA.solvent)
        assertEquals(100, loadedA.frequencyMHz)
        assertEquals("Column fraction 12", loadedA.notes)
        assertEquals(3.5, loadedA.tolerancePpm, 0.001)

        val restoredAxis = loadedA.calibration.toAxis()
        assertEquals(220.0, restoredAxis.startAnchor.ppm, 0.001)
        assertEquals(0.0, restoredAxis.endAnchor.ppm, 0.001)
        assertNotNull(restoredAxis.midAnchor)
        assertEquals(105.0, restoredAxis.midAnchor!!.ppm, 0.001)
        assertEquals(0.84f, restoredAxis.axisY, 0.001f)

        val restoredPeaks = loadedA.peaks.map { it.toPeak() }
        assertEquals(2, restoredPeaks.size)
        assertEquals(CarbonType.CARBONYL, restoredPeaks[0].carbonType)
        assertEquals("Ester C=O", restoredPeaks[0].assignmentNote)
        assertEquals(CarbonType.METHYLENE, restoredPeaks[1].carbonType)
    }

    @Test
    fun loadIndex_handlesMissingOrCorruptJsonAndMissingActiveId() {
        val dir = tempFolder.newFolder("corrupt_dir")
        val store = CarbonNmrWorkspaceStore(dir)

        // Missing file
        val empty = store.loadIndex()
        assertNull(empty.activeProfileId)
        assertTrue(empty.profiles.isEmpty())

        // Corrupt JSON
        File(dir, CarbonNmrWorkspaceStore.INDEX_FILE_NAME).writeText("{not valid json")
        val corrupt = store.loadIndex()
        assertNull(corrupt.activeProfileId)
        assertTrue(corrupt.profiles.isEmpty())

        // Active ID points to removed profile -> falls back to first profile
        val p = CarbonNmrSpectrumProfile(id = "only-one", title = "Fallback Spectrum")
        store.saveIndex(CarbonNmrWorkspaceIndex(activeProfileId = "deleted-id", profiles = listOf(p)))
        val fallback = store.loadIndex()
        assertEquals("only-one", fallback.activeProfileId)
        assertEquals(1, fallback.profiles.size)
    }

    @Test
    fun deleteImage_removesPersistedFile() {
        val dir = tempFolder.newFolder("img_cleanup")
        val store = CarbonNmrWorkspaceStore(dir)
        val fileName = store.imageFileNameFor("spec-del")
        val dummyFile = store.imageFile(fileName)
        dummyFile.writeBytes(byteArrayOf(1, 2, 3, 4))
        assertTrue(dummyFile.exists())

        store.deleteImage(fileName)
        assertFalse(dummyFile.exists())
    }

    @Test
    fun carbonTypeFromCode_supportsLegacyAsciiAndUnicode() {
        assertEquals(CarbonType.QUATERNARY, CarbonType.fromCode("C (Quat)"))
        assertEquals(CarbonType.QUATERNARY, CarbonType.fromCode("Cq"))
        assertEquals(CarbonType.QUATERNARY, CarbonType.fromCode("C₀"))
        assertEquals(CarbonType.METHYLENE, CarbonType.fromCode("CH2"))
        assertEquals(CarbonType.METHYLENE, CarbonType.fromCode("CH₂"))
        assertEquals(CarbonType.METHYL, CarbonType.fromCode("CH3"))
        assertEquals(CarbonType.METHYL, CarbonType.fromCode("CH₃"))
        assertEquals(CarbonType.AROMATIC_OLEFINIC, CarbonType.fromCode("Arom / Olef"))
        assertEquals(CarbonType.CARBONYL, CarbonType.fromCode("C=O"))
        assertEquals(CarbonType.UNASSIGNED, CarbonType.fromCode("unknown_value"))
    }

    @Test
    fun nmrDatabase_usesUnicodeChemicalNotationAndScienceSectionsComplete() {
        val allText = CarbonNmrAnalyzerViewModel.DEFAULT_NMR_DATABASE.joinToString("\n") {
            "${it.carbonEnvironment} | ${it.functionalGroup} | ${it.notes}"
        }

        // Verify Unicode replacements exist
        assertTrue(allText.contains("R–CH₃"))
        assertTrue(allText.contains("R–CH₂–R"))
        assertTrue(allText.contains("R₃–CH"))
        assertTrue(allText.contains("R₄–C"))
        assertTrue(allText.contains("sp²"))
        assertTrue(allText.contains("R–CO–NR₂"))
        assertTrue(allText.contains("–O–CH₂–CH₂–O–"))
        assertTrue(allText.contains("C₂, C₃, C₄, C₅"))
        assertTrue(allText.contains("Anomeric (C₁)"))

        // Verify raw ASCII forms were eliminated
        assertFalse(allText.contains("R-CH3"))
        assertFalse(allText.contains("R-CH2-R"))
        assertFalse(allText.contains("R3-CH"))
        assertFalse(allText.contains("R4-C"))
        assertFalse(allText.contains("sp2"))

        // Verify migrated science info sections
        assertTrue(CarbonNmrScienceInfoSections.size >= 4)
        val combinedScience = CarbonNmrScienceInfoSections.joinToString("\n") { "${it.first}: ${it.second}" }
        assertTrue(combinedScience.contains("DEPT-135"))
        assertTrue(combinedScience.contains("CDCl₃"))
    }

    @Test
    fun calibration2dAnchors_roundTripAndInterpolateTiltedBaseline() {
        val tilted = CarbonNmrCalibrationAxis(
            startAnchor = CarbonNmrCalibrationAnchor(normalizedX = 0.10f, ppm = 220.0, normalizedY = 0.80f),
            midAnchor = CarbonNmrCalibrationAnchor(normalizedX = 0.50f, ppm = 110.0, normalizedY = 0.72f),
            endAnchor = CarbonNmrCalibrationAnchor(normalizedX = 0.90f, ppm = 0.0, normalizedY = 0.64f),
            axisY = 0.72f
        )

        val record = tilted.toRecord()
        assertEquals(0.80f, record.startY!!, 0.001f)
        assertEquals(0.72f, record.midY!!, 0.001f)
        assertEquals(0.64f, record.endY!!, 0.001f)

        val restored = record.toAxis()
        assertEquals(0.80f, restored.resolvedStartY(), 0.001f)
        assertEquals(0.72f, restored.resolvedMidY(), 0.001f)
        assertEquals(0.64f, restored.resolvedEndY(), 0.001f)

        assertEquals(0.80f, restored.baselineYAt(0.10f), 0.001f)
        assertEquals(0.76f, restored.baselineYAt(0.30f), 0.001f)
        assertEquals(0.72f, restored.baselineYAt(0.50f), 0.001f)
        assertEquals(0.68f, restored.baselineYAt(0.70f), 0.001f)
        assertEquals(0.64f, restored.baselineYAt(0.90f), 0.001f)
    }

    @Test
    fun legacyCalibrationRecord_withoutAnchorY_fallsBackToAxisY() {
        val legacy = CarbonNmrCalibrationRecord(
            startX = 0.08f,
            startPpm = 220.0,
            endX = 0.94f,
            endPpm = 0.0,
            axisY = 0.78f,
            startY = null,
            endY = null,
            midY = null
        )
        val restored = legacy.toAxis()
        assertEquals(0.78f, restored.resolvedStartY(), 0.001f)
        assertEquals(0.78f, restored.resolvedEndY(), 0.001f)
        assertEquals(0.78f, restored.baselineYAt(0.50f), 0.001f)
    }
}
