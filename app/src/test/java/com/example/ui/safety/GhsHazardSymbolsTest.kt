package com.example.ui.safety

import com.example.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GhsHazardSymbolsTest {

    @Test
    fun testAllNineGhsSymbolsPresent() {
        assertEquals("Standard GHS must have exactly 9 pictograms", 9, standardGhsHazardItems.size)

        // Verify each icon type is unique and represented
        val iconTypes = standardGhsHazardItems.map { it.iconType }.toSet()
        assertEquals(9, iconTypes.size)

        // Verify codes GHS01 through GHS09 exist
        val codes = standardGhsHazardItems.map { it.code }.toSet()
        for (i in 1..9) {
            val code = "GHS0$i"
            assertTrue("Expected code $code to be present", codes.contains(code))
        }
    }

    @Test
    fun testAllNineOfficialDrawableMappings() {
        val expected = mapOf(
            "GHS01" to R.drawable.ic_ghs01,
            "GHS02" to R.drawable.ic_ghs02,
            "GHS03" to R.drawable.ic_ghs03,
            "GHS04" to R.drawable.ic_ghs04,
            "GHS05" to R.drawable.ic_ghs05,
            "GHS06" to R.drawable.ic_ghs06,
            "GHS07" to R.drawable.ic_ghs07,
            "GHS08" to R.drawable.ic_ghs08,
            "GHS09" to R.drawable.ic_ghs09
        )
        standardGhsHazardItems.forEach { item ->
            assertEquals("Expected exact official drawable for ${item.code}", expected[item.code], item.drawableRes)
        }
    }

    @Test
    fun testGhsMetadataCompleteness() {
        standardGhsHazardItems.forEach { item ->
            assertNotNull(item.id)
            assertTrue(item.titleEn.isNotBlank())
            assertTrue(item.title.isNotBlank())
            assertTrue(item.overviewEn.isNotBlank())
            assertTrue(item.overview.isNotBlank())
            assertTrue(item.hazardClasses.isNotEmpty())
            assertTrue(item.precautionaryActions.isNotEmpty())
            assertTrue(item.signalWord == GhsSignalWord.DANGER || item.signalWord == GhsSignalWord.WARNING)
        }
    }
}
