package com.example.ui.calculators.ir

import com.example.data.ir.IrPeakLookupRepository
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class IrWorkspaceStoreTest {

    @Test
    fun saveAndLoadIndex_roundTripsFullProfileIncludingSplitCalibrationAndNotes() {
        val tempDir = Files.createTempDirectory("ftir_store_test").toFile()
        try {
            val store = IrWorkspaceStore(tempDir)
            val profile = IrSpectrumProfile(
                id = "ir-prof-1",
                title = "Hydrogel Film",
                samplingMode = "ATR",
                yAxisMode = "Abs",
                notes = "32 scans, 4 cm⁻¹ resolution, dried 24 h",
                imageFileName = "img_ir-prof-1.png",
                isSampleChart = false,
                calibration = IrCalibrationRecord(
                    startX = 0.08f,
                    startWavenumber = 4000f,
                    endX = 0.95f,
                    endWavenumber = 400f,
                    midX = 0.54f,
                    midWavenumber = 2000f,
                    axisY = 0.86f
                ),
                peaks = listOf(
                    IrPeakRecord(
                        id = "pk-1",
                        normalizedX = 0.22f,
                        normalizedY = 0.35f,
                        wavenumber = 3350f,
                        transmission = 42f,
                        assignmentNote = "Broad O–H stretch"
                    ),
                    IrPeakRecord(
                        id = "pk-2",
                        normalizedX = 0.62f,
                        normalizedY = 0.28f,
                        wavenumber = 1685f,
                        transmission = 18f,
                        assignmentNote = "Conjugated C=O"
                    )
                ),
                toleranceCm = 30f,
                createdAtMillis = 1000L,
                updatedAtMillis = 2000L
            )
            store.saveIndex(IrWorkspaceIndex(activeProfileId = "ir-prof-1", profiles = listOf(profile)))

            val loaded = store.loadIndex()
            assertEquals("ir-prof-1", loaded.activeProfileId)
            assertEquals(1, loaded.profiles.size)

            val p = loaded.profiles.first()
            assertEquals("Hydrogel Film", p.title)
            assertEquals("ATR", p.samplingMode)
            assertEquals("Abs", p.yAxisMode)
            assertEquals(30f, p.toleranceCm, 0.001f)
            assertNotNull(p.calibration.midX)
            assertEquals(2000f, p.calibration.midWavenumber ?: 0f, 0.001f)
            assertEquals(2, p.peaks.size)
            assertEquals("Broad O–H stretch", p.peaks[0].assignmentNote)
            assertEquals(0.35f, p.peaks[0].normalizedY, 0.001f)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun loadIndex_handlesMinimalLegacyJsonSafely() {
        val tempDir = Files.createTempDirectory("ftir_legacy_test").toFile()
        try {
            val indexFile = File(tempDir, IrWorkspaceStore.INDEX_FILE_NAME)
            indexFile.writeText(
                Gson().toJson(mapOf("profiles" to listOf(mapOf("id" to "legacy-1", "title" to "Old KBr Pellet")))),
                Charsets.UTF_8
            )
            val store = IrWorkspaceStore(tempDir)
            val loaded = store.loadIndex()
            assertEquals("legacy-1", loaded.activeProfileId)
            val p = loaded.profiles.first()
            assertEquals("ATR", p.samplingMode)
            assertEquals("%T", p.yAxisMode)
            assertEquals(25f, p.toleranceCm, 0.001f)
            assertEquals(4000f, p.calibration.startWavenumber, 0.001f)
            assertEquals(400f, p.calibration.endWavenumber, 0.001f)
            assertTrue(p.peaks.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun deleteImage_removesPersistedFileCleanly() {
        val tempDir = Files.createTempDirectory("ftir_delete_img_test").toFile()
        try {
            val store = IrWorkspaceStore(tempDir)
            val imgFile = store.imageFile("img_ftir_test.png")
            imgFile.writeBytes(byteArrayOf(1, 2, 3, 4))
            assertTrue(imgFile.exists())

            store.deleteImage("img_ftir_test.png")
            assertFalse(imgFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun irRepository_usesUnicodeChemicalNotationAndMatchesAsciiQueries() {
        val repo = IrPeakLookupRepository()
        val combined = repo.getAllFunctionalGroups().joinToString(" | ") { "${it.name} ${it.assignment}" }

        listOf("O–H", "C–H", "N–H", "C–N", "C–O", "C–Cl", "C–Br", "C–I", "sp²", "sp³", "CH₃", "CH₂", "NH₂", "NO₂").forEach { token ->
            assertTrue("Expected Unicode token '$token' in FT-IR repository", combined.contains(token))
        }

        listOf("CH3", "CH2", "NH2", "NO2", "O-H", "C-H", "C=O", "N-H", "C-Cl", "sp2", "sp3").forEach { ascii ->
            val results = repo.searchGroups(ascii)
            assertTrue("Expected ASCII query '$ascii' to match FT-IR repository", results.isNotEmpty())
        }
    }

    @Test
    fun scienceInfoSections_containCoreFtirTheory() {
        val text = IrScienceInfoSections.joinToString("\n") { "${it.first}: ${it.second}" }
        assertTrue(text.contains("dipole moment", ignoreCase = true))
        assertTrue(text.contains("Hooke", ignoreCase = true))
        assertTrue(text.contains("Fingerprint", ignoreCase = true))
        assertTrue(text.contains("O–H"))
        assertTrue(text.contains("NO₂"))
        assertTrue(text.contains("cm⁻¹"))
    }

    @Test
    fun calibrationRecord_roundTripsIndependent2DAnchorYAndSupportsLegacyFallback() {
        val tilted = IrCalibrationRecord(
            startX = 0.10f,
            startWavenumber = 4000f,
            endX = 0.90f,
            endWavenumber = 400f,
            midX = 0.50f,
            midWavenumber = 2000f,
            axisY = 0.80f,
            startY = 0.72f,
            endY = 0.88f,
            midY = 0.79f
        )
        val axis = tilted.toAxis()
        assertEquals(0.72f, axis.resolvedStartY(), 0.001f)
        assertEquals(0.88f, axis.resolvedEndY(), 0.001f)
        assertEquals(0.79f, axis.resolvedMidY(), 0.001f)
        assertEquals(0.79f, axis.baselineYAt(0.50f), 0.001f)

        val roundTripped = axis.toIrRecord()
        assertEquals(0.72f, roundTripped.startY ?: 0f, 0.001f)
        assertEquals(0.88f, roundTripped.endY ?: 0f, 0.001f)
        assertEquals(0.79f, roundTripped.midY ?: 0f, 0.001f)

        // Legacy JSON record missing startY/endY/midY falls back cleanly to axisY
        val legacy = IrCalibrationRecord(
            startX = 0.08f,
            startWavenumber = 4000f,
            endX = 0.95f,
            endWavenumber = 400f,
            axisY = 0.86f
        )
        val legacyAxis = legacy.toAxis()
        assertEquals(0.86f, legacyAxis.resolvedStartY(), 0.001f)
        assertEquals(0.86f, legacyAxis.resolvedEndY(), 0.001f)
    }
}
