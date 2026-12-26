package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.calculators.phstrip.PhAnalyzerViewModel
import com.example.ui.calculators.phstrip.PhExcelExporter
import com.example.ui.calculators.phstrip.SavedPhMeasurement
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
class PhAnalyzerTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("ph_strip_profiles_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun testDefaultCalibrationLoaded() {
        val vm = PhAnalyzerViewModel(app)
        assertTrue(vm.profiles.isNotEmpty())
        assertTrue(vm.isCalibrated.value)
        assertTrue(vm.references.value.isNotEmpty())
    }

    @Test
    fun testLegacyMeasurementMigrationAndRenamePersistence() {
        val legacyArr = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("id", "legacy_profile")
                    put("name", "Legacy 0-7")
                    put("calibrationPoints", JSONArray())
                    put(
                        "savedMeasurements",
                        JSONArray().apply {
                            put(4.25)
                            put(6.80)
                        }
                    )
                }
            )
        }
        app.getSharedPreferences("ph_strip_profiles_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("saved_profiles_json", legacyArr.toString())
            .commit()

        val vm = PhAnalyzerViewModel(app)
        val profile = vm.profiles.first { it.id == "legacy_profile" }
        assertEquals(2, profile.savedMeasurements.size)
        assertEquals("Sample #1", profile.savedMeasurements[0].sampleName)
        assertEquals(1, profile.savedMeasurements[0].index)
        assertEquals(4.25, profile.savedMeasurements[0].predictedPh, 1e-4)
        assertEquals("Legacy 0-7", profile.savedMeasurements[0].stripProfileName)
        assertEquals("Sample #2", profile.savedMeasurements[1].sampleName)

        // Rename first measurement and save a custom-named third measurement
        vm.renameSavedMeasurement(profile, profile.savedMeasurements[0].id, "Buffer A (pH 4)")
        val third = vm.saveMeasurementToProfile(profile, 7.12, customSampleName = "Tap Water")
        assertEquals(3, third.index)
        assertEquals("Tap Water", third.sampleName)

        // Blank rename falls back cleanly to Sample #N
        vm.renameSavedMeasurement(profile, profile.savedMeasurements[1].id, "   ")
        assertEquals("Sample #2", profile.savedMeasurements[1].sampleName)

        // Reload in a fresh ViewModel instance to verify persistence
        val vmReloaded = PhAnalyzerViewModel(app)
        val reloadedProfile = vmReloaded.profiles.first { it.id == "legacy_profile" }
        assertEquals(3, reloadedProfile.savedMeasurements.size)
        assertEquals("Buffer A (pH 4)", reloadedProfile.savedMeasurements[0].sampleName)
        assertEquals("Sample #2", reloadedProfile.savedMeasurements[1].sampleName)
        assertEquals("Tap Water", reloadedProfile.savedMeasurements[2].sampleName)
        assertEquals(7.12, reloadedProfile.savedMeasurements[2].predictedPh, 1e-4)

        // Delete one and verify index continues monotonically above max
        vmReloaded.deleteSavedMeasurement(reloadedProfile, reloadedProfile.savedMeasurements[1].id)
        assertEquals(2, reloadedProfile.savedMeasurements.size)
        val fourth = vmReloaded.saveMeasurementToProfile(reloadedProfile, 5.50, customSampleName = null)
        assertEquals(4, fourth.index)
        assertEquals("Sample #4", fourth.sampleName)
    }

    @Test
    fun testXlsxExportStructureXmlEscapingAndStats() {
        val sampleMeasurements = listOf(
            SavedPhMeasurement(
                id = "m1",
                index = 1,
                sampleName = "Buffer pH 4 & <Test> \"A\"",
                predictedPh = 4.02,
                timestampMillis = 1_700_000_000_000L,
                stripProfileName = "0-7"
            ),
            SavedPhMeasurement(
                id = "m2",
                index = 2,
                sampleName = "نمونه بافر ۱",
                predictedPh = 6.98,
                timestampMillis = 1_700_000_060_000L,
                stripProfileName = "0-7"
            )
        )

        val stats = PhExcelExporter.computeStats(sampleMeasurements)
        assertEquals(2, stats.count)
        assertEquals(5.50, stats.meanPh, 1e-4)
        assertEquals(4.02, stats.minPh, 1e-4)
        assertEquals(6.98, stats.maxPh, 1e-4)
        assertEquals(1.48, stats.stdDevPh, 1e-4)

        val bytes = PhExcelExporter.buildXlsxBytes(
            measurements = sampleMeasurements,
            stripProfileName = "0-7",
            calibrationPointsCount = 8,
            exportTimestampMillis = 1_700_000_120_000L
        )
        assertTrue(bytes.isNotEmpty())

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = String(zis.readBytes(), StandardCharsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val expectedParts = listOf(
            "[Content_Types].xml",
            "_rels/.rels",
            "xl/workbook.xml",
            "xl/_rels/workbook.xml.rels",
            "xl/styles.xml",
            "xl/worksheets/sheet1.xml"
        )
        expectedParts.forEach { part ->
            assertTrue("Missing OOXML part: $part", entries.containsKey(part))
        }

        // Verify every XML part is strictly well-formed XML
        val dbFactory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        entries.forEach { (name, xml) ->
            val doc = dbFactory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))
            assertNotNull("Parsed XML document null for $name", doc)
        }

        val sheetXml = entries["xl/worksheets/sheet1.xml"]!!
        assertTrue(sheetXml.contains("Buffer pH 4 &amp; &lt;Test&gt; &quot;A&quot;"))
        assertTrue(sheetXml.contains("نمونه بافر ۱"))
        assertTrue(sheetXml.contains("""t="n"><v>4.02</v>"""))
        assertTrue(sheetXml.contains("""t="n"><v>6.98</v>"""))
        assertTrue(sheetXml.contains("""t="n"><v>5.5</v>"""))
        assertFalse(sheetXml.contains("<Test>"))

        val workbookXml = entries["xl/workbook.xml"]!!
        assertTrue(workbookXml.contains("""name="pH Measurements""""))
    }

    @Test
    fun testPlainTextReportFormatting() {
        val sampleMeasurements = listOf(
            SavedPhMeasurement(
                id = "m1",
                index = 1,
                sampleName = "Tap Water",
                predictedPh = 7.24,
                timestampMillis = 1_700_000_000_000L,
                stripProfileName = "Default Universal 0-14"
            ),
            SavedPhMeasurement(
                id = "m2",
                index = 2,
                sampleName = "Buffer 4",
                predictedPh = 4.00,
                timestampMillis = 1_700_000_060_000L,
                stripProfileName = "Default Universal 0-14"
            )
        )

        val report = PhExcelExporter.generatePlainTextReport(
            measurements = sampleMeasurements,
            stripProfileName = "Default Universal 0-14",
            calibrationPointsCount = 15,
            exportTimestampMillis = 1_700_000_120_000L
        )

        assertTrue(report.contains("Default Universal 0-14"))
        assertTrue(report.contains("Calibration Points : 15"))
        assertTrue(report.contains("Count (N) : 2"))
        assertTrue(report.contains("Mean ± SD : 5.62 ± 1.62"))
        assertTrue(report.contains("Range     : 4.00 – 7.24"))
        assertTrue(report.contains("#1 | Tap Water"))
        assertTrue(report.contains("pH 7.24"))
        assertTrue(report.contains("#2 | Buffer 4"))
        assertTrue(report.contains("pH 4.00"))
    }
}
