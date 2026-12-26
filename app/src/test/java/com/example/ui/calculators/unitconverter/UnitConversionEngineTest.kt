package com.example.ui.calculators.unitconverter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitConversionEngineTest {

    @Test
    fun testAllDefaultMultiUnitSetsReferenceValidUnits() {
        for (category in UnitConverterDatabase.categories) {
            val defaultSets = UnitConverterDatabase.defaultMultiUnitSets(category.categoryName)
            assertTrue(
                "Category ${category.categoryName} should have at least one default starter set",
                defaultSets.isNotEmpty()
            )
            val validSymbols = category.units.map { it.symbol }.toSet()
            for (set in defaultSets) {
                assertTrue(
                    "Set ${set.name} must contain at least 2 units",
                    set.unitSymbols.size >= 2
                )
                for (symbol in set.unitSymbols) {
                    assertTrue(
                        "Symbol '$symbol' in '${set.name}' does not exist in ${category.categoryName}",
                        symbol in validSymbols
                    )
                }
            }
        }
    }

    @Test
    fun testBidirectionalMultiUnitConversionLength() {
        val length = UnitConverterDatabase.categories.first { it.categoryName == "Length" }
        val symbols = listOf("km", "m", "cm", "mm")

        val fromMeters = UnitConversionEngine.computeMultiUnitValues(
            category = length,
            unitSymbols = symbols,
            activeUnitSymbol = "m",
            activeRawInput = "1.5"
        )
        assertEquals("1.5", fromMeters["m"])
        assertEquals("0.0015", fromMeters["km"])
        assertEquals("150", fromMeters["cm"])
        assertEquals("1,500", fromMeters["mm"])

        val fromKm = UnitConversionEngine.computeMultiUnitValues(
            category = length,
            unitSymbols = symbols,
            activeUnitSymbol = "km",
            activeRawInput = "2"
        )
        assertEquals("2", fromKm["km"])
        assertEquals("2,000", fromKm["m"])
        assertEquals("2E5", fromKm["cm"])
        assertEquals("2E6", fromKm["mm"])
    }

    @Test
    fun testActiveRawInputPreservedDuringPartialTyping() {
        val mass = UnitConverterDatabase.categories.first { it.categoryName == "Mass / Weight" }
        val symbols = listOf("kg", "g", "mg")

        for (partial in listOf("", ".", "-", "-.")) {
            val result = UnitConversionEngine.computeMultiUnitValues(
                category = mass,
                unitSymbols = symbols,
                activeUnitSymbol = "g",
                activeRawInput = partial
            )
            assertEquals(partial, result["g"])
            assertEquals("", result["kg"])
            assertEquals("", result["mg"])
        }
    }

    @Test
    fun testScientificNotationAndDecimalFormatting() {
        assertEquals("0", UnitConversionEngine.formatResult(0.0))
        assertEquals("1.25E-5", UnitConversionEngine.formatResult(0.0000125))
        assertEquals("1.25E5", UnitConversionEngine.formatResult(125000.0))
        assertEquals("1,234.5678", UnitConversionEngine.formatResult(1234.5678))
    }
}
