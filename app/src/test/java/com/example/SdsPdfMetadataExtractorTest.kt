package com.example

import com.example.ui.safety.sds.FileNameUtils
import com.example.ui.safety.sds.SdsPdfMetadataExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class SdsPdfMetadataExtractorTest {

    @Test
    fun extractsSigmaAldrichSameLineProductNameCasAndSignalWord() {
        val text = """
            SAFETY DATA SHEET
            SECTION 1: Identification of the substance/mixture and of the company/undertaking
            1.1 Product identifiers
            Product name : Acetone
            Product Number : 179124
            Brand : Sigma-Aldrich
            CAS-No. : 67-64-1
            SECTION 2: Hazards identification
            2.2 GHS Label elements
            Signal Word Danger
        """.trimIndent()

        val result = SdsPdfMetadataExtractor.extractMetadataFromPagesText(
            pagesText = text,
            fallbackFileName = "179124_SDS_EN.pdf"
        )

        assertTrue(result.extractedFromPdfText)
        assertEquals("Acetone", result.chemicalName)
        assertEquals("67-64-1", result.casNumber)
        assertEquals("Danger", result.signalWord)
    }

    @Test
    fun extractsFisherOptimaGradeAllCapsIntoCleanTitleCase() {
        val text = """
            SAFETY DATA SHEET
            1. Identification
            Product Name ACETONE, OPTIMA™ GRADE
            Cat No. : A18-4; A18-500
            CAS No 67-64-1
            2. Hazard(s) identification
            Label Elements
            Signal Word Danger
        """.trimIndent()

        val result = SdsPdfMetadataExtractor.extractMetadataFromPagesText(
            pagesText = text,
            fallbackFileName = "ACETONE-OPTIMA-GRADE-12345.pdf"
        )

        assertEquals("Acetone", result.chemicalName)
        assertEquals("67-64-1", result.casNumber)
        assertEquals("Danger", result.signalWord)
    }

    @Test
    fun extractsNextLineTabularProductIdentifierCasAndWarning() {
        val text = """
            SECTION 1: Identification
            1.1. Product identifier
            SODIUM HYDROXIDE, ACS reagent, >=97.0%
            CAS Number
            1310-73-2
            SECTION 2: Hazards identification
            Signal word:
            Warning
        """.trimIndent()

        val result = SdsPdfMetadataExtractor.extractMetadataFromPagesText(
            pagesText = text,
            fallbackFileName = "scan_0042.pdf"
        )

        assertEquals("Sodium Hydroxide", result.chemicalName)
        assertEquals("1310-73-2", result.casNumber)
        assertEquals("Warning", result.signalWord)
    }

    @Test
    fun extractsCasFromSection3TableWhenOmittedInSection1() {
        val text = """
            SECTION 1: Identification of the substance
            Trade name : ETHANOL, HPLC GRADE
            SECTION 2: Hazards identification
            Signal Word: Danger
            SECTION 3: Composition/information on ingredients
            Component CAS-No. Concentration
            Ethanol 64-17-5 <= 100 %
        """.trimIndent()

        val result = SdsPdfMetadataExtractor.extractMetadataFromPagesText(
            pagesText = text,
            fallbackFileName = "vwr_eth.pdf"
        )

        assertEquals("Ethanol", result.chemicalName)
        assertEquals("64-17-5", result.casNumber)
        assertEquals("Danger", result.signalWord)
    }

    @Test
    fun scannedPdfWithoutTextFallsBackToCleanSanitizedFilename() {
        val result1 = SdsPdfMetadataExtractor.extractMetadataFromPagesText(
            pagesText = "   \n  ",
            fallbackFileName = "ACETONE-OPTIMA-GRADE-12345.pdf"
        )
        assertFalse(result1.extractedFromPdfText)
        assertEquals("Acetone", result1.chemicalName)
        assertNull(result1.casNumber)
        assertNull(result1.signalWord)

        assertEquals(
            "Hydrochloric Acid",
            FileNameUtils.sanitizeFallbackTitle("Hydrochloric_Acid_SDS_EN_US.pdf")
        )
        assertEquals(
            "Sodium Chloride",
            FileNameUtils.sanitizeFallbackTitle("SODIUM_CHLORIDE_ACS_REAGENT_MSDS.pdf")
        )
    }

    @Test
    fun generateFileNameFromTitleAvoidsCollisions() {
        val tempDir = Files.createTempDirectory("sds_test").toFile()
        try {
            val first = FileNameUtils.generateFileNameFromTitle("Acetone", tempDir)
            assertEquals("Acetone.pdf", first)
            tempDir.resolve(first).writeText("pdf1")

            val second = FileNameUtils.generateFileNameFromTitle("Acetone", tempDir)
            assertEquals("Acetone (1).pdf", second)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
