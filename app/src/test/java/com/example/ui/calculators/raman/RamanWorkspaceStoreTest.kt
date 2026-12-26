package com.example.ui.calculators.raman

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RamanWorkspaceStoreTest {

    @Test
    fun saveAndLoadIndex_roundTripsFullProfileIncludingSplitCalibrationAndNotes() {
        val tempDir = Files.createTempDirectory("raman_store_test").toFile()
        try {
            val store = RamanWorkspaceStore(tempDir)
            val profile = RamanSpectrumProfile(
                id = "prof-1",
                title = "Graphene Oxide Film",
                laserWavelengthNm = 532,
                sampleState = "Film",
                notes = "10% laser power, 5 s integration",
                imageFileName = "img_prof-1.png",
                isSampleChart = false,
                calibration = RamanCalibrationRecord(
                    startX = 0.08f,
                    startWavenumber = 0f,
                    endX = 0.94f,
                    endWavenumber = 3500f,
                    midX = 0.52f,
                    midWavenumber = 1800f,
                    axisY = 0.85f
                ),
                peaks = listOf(
                    RamanPeakRecord(
                        id = "pk-1",
                        normalizedX = 0.42f,
                        normalizedY = 0.30f,
                        wavenumber = 1350f,
                        transmission = 100f,
                        assignmentNote = "D-band defect"
                    ),
                    RamanPeakRecord(
                        id = "pk-2",
                        normalizedX = 0.48f,
                        normalizedY = 0.25f,
                        wavenumber = 1585f,
                        transmission = 100f,
                        assignmentNote = "G-band sp²"
                    )
                ),
                toleranceCm = 30f,
                createdAtMillis = 1000L,
                updatedAtMillis = 2000L
            )
            val index = RamanWorkspaceIndex(activeProfileId = "prof-1", profiles = listOf(profile))
            store.saveIndex(index)

            val loaded = store.loadIndex()
            assertEquals("prof-1", loaded.activeProfileId)
            assertEquals(1, loaded.profiles.size)

            val p = loaded.profiles.first()
            assertEquals("Graphene Oxide Film", p.title)
            assertEquals(532, p.laserWavelengthNm)
            assertEquals("Film", p.sampleState)
            assertEquals(30f, p.toleranceCm, 0.001f)
            assertNotNull(p.calibration.midX)
            assertEquals(1800f, p.calibration.midWavenumber ?: 0f, 0.001f)
            assertEquals(2, p.peaks.size)
            assertEquals("D-band defect", p.peaks[0].assignmentNote)
            assertEquals(0.30f, p.peaks[0].normalizedY, 0.001f)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun loadIndex_handlesMinimalLegacyJsonSafely() {
        val tempDir = Files.createTempDirectory("raman_legacy_test").toFile()
        try {
            val indexFile = File(tempDir, RamanWorkspaceStore.INDEX_FILE_NAME)
            indexFile.writeText(
                Gson().toJson(mapOf("profiles" to listOf(mapOf("id" to "legacy-1", "title" to "Old Sample")))),
                Charsets.UTF_8
            )
            val store = RamanWorkspaceStore(tempDir)
            val loaded = store.loadIndex()
            assertEquals("legacy-1", loaded.activeProfileId)
            val p = loaded.profiles.first()
            assertEquals(532, p.laserWavelengthNm)
            assertEquals("Powder", p.sampleState)
            assertEquals(25f, p.toleranceCm, 0.001f)
            assertTrue(p.peaks.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun deleteImage_removesPersistedFileCleanly() {
        val tempDir = Files.createTempDirectory("raman_delete_img_test").toFile()
        try {
            val store = RamanWorkspaceStore(tempDir)
            val imgFile = store.imageFile("img_test.png")
            imgFile.writeBytes(byteArrayOf(1, 2, 3, 4))
            assertTrue(imgFile.exists())

            store.deleteImage("img_test.png")
            assertFalse(imgFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun ramanDatabase_usesUnicodeChemicalNotationAndMatchesAsciiQueries() {
        val db = RamanAnalyzerViewModel.DEFAULT_RAMAN_DATABASE
        val allBonds = db.joinToString(" | ") { it.bond }
        val allGroups = db.joinToString(" | ") { it.functionalGroup }
        val combined = "$allBonds | $allGroups"

        // Confirm proper Unicode subscripts, superscripts, and en-dashes
        listOf("PO₄³⁻", "SO₄²⁻", "CO₃²⁻", "NO₃⁻", "ClO₄⁻", "CH₂", "CH₃", "NH₂", "SiO₂", "TiO₂", "Fe₃O₄", "H₂O", "sp²", "sp³", "S–S", "C–F", "C–O–C").forEach { token ->
            assertTrue("Expected Unicode token '$token' in Raman database", combined.contains(token))
        }

        // Confirm ASCII queries normalize cleanly to match Unicode database entries
        listOf("PO4", "SO4", "CO3", "NO3", "ClO4", "TiO2", "SiO2", "Fe3O4", "H2O", "CH2", "CH3", "NH2", "sp2", "sp3", "C-F", "S-S").forEach { ascii ->
            val q = RamanAnalyzerViewModel.normalizeChemicalText(ascii)
            val hit = db.any {
                RamanAnalyzerViewModel.normalizeChemicalText(it.bond).contains(q) ||
                    RamanAnalyzerViewModel.normalizeChemicalText(it.functionalGroup).contains(q)
            }
            assertTrue("Expected ASCII query '$ascii' to match Raman database", hit)
        }
    }

    @Test
    fun scienceInfoSections_containCoreRamanTheory() {
        val text = RamanScienceInfoSections.joinToString("\n") { "${it.first}: ${it.second}" }
        assertTrue(text.contains("polarizability", ignoreCase = true))
        assertTrue(text.contains("mutual exclusion", ignoreCase = true))
        assertTrue(text.contains("Stokes", ignoreCase = true))
        assertTrue(text.contains("785 nm"))
        assertTrue(text.contains("1064 nm"))
        assertTrue(text.contains("PO₄³⁻"))
    }

    @Test
    fun calibration2dAnchors_roundTripIndependentYAndInterpolateTilt() {
        val tempDir = Files.createTempDirectory("raman_2d_anchors_test").toFile()
        try {
            val store = RamanWorkspaceStore(tempDir)
            val tiltedAxis = com.example.data.ir.IrCalibrationAxis(
                startAnchor = com.example.data.ir.CalibrationAnchor(normalizedX = 0.10f, wavenumber = 0f, normalizedY = 0.72f),
                endAnchor = com.example.data.ir.CalibrationAnchor(normalizedX = 0.90f, wavenumber = 3500f, normalizedY = 0.88f),
                midAnchor = com.example.data.ir.CalibrationAnchor(normalizedX = 0.50f, wavenumber = 1800f, normalizedY = 0.76f),
                axisY = 0.80f
            )
            val profile = RamanSpectrumProfile(
                id = "tilt-raman",
                title = "Tilted Photo Raman",
                calibration = tiltedAxis.toRamanRecord()
            )
            store.saveIndex(RamanWorkspaceIndex(activeProfileId = "tilt-raman", profiles = listOf(profile)))

            val reloadedAxis = store.loadIndex().profiles.single().calibration.toAxis()
            assertEquals(0.72f, reloadedAxis.resolvedStartY(), 0.001f)
            assertEquals(0.88f, reloadedAxis.resolvedEndY(), 0.001f)
            assertEquals(0.76f, reloadedAxis.resolvedMidY(), 0.001f)

            assertEquals(0.72f, reloadedAxis.baselineYAt(0.10f), 0.001f)
            assertEquals(0.74f, reloadedAxis.baselineYAt(0.30f), 0.001f)
            assertEquals(0.76f, reloadedAxis.baselineYAt(0.50f), 0.001f)
            assertEquals(0.82f, reloadedAxis.baselineYAt(0.70f), 0.001f)
            assertEquals(0.88f, reloadedAxis.baselineYAt(0.90f), 0.001f)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun legacyRamanCalibrationWithoutAnchorY_fallsBackToAxisY() {
        val legacyRecord = RamanCalibrationRecord(
            startX = 0.08f,
            startWavenumber = 0f,
            endX = 0.95f,
            endWavenumber = 3500f,
            midX = 0.52f,
            midWavenumber = 1800f,
            axisY = 0.84f,
            startY = null,
            endY = null,
            midY = null
        )
        val restored = legacyRecord.toAxis()
        assertEquals(0.84f, restored.resolvedStartY(), 0.001f)
        assertEquals(0.84f, restored.resolvedEndY(), 0.001f)
        assertEquals(0.84f, restored.resolvedMidY(), 0.001f)
        assertEquals(0.84f, restored.baselineYAt(0.35f), 0.001f)
    }
}

