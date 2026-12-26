package com.example.ui.calculators.eds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EdsViewModelTest {

    @Test
    fun energySearch_classicOverlap204keV_sortsClosestFirstAndProvidesConfirmationLines() {
        val vm = EdsViewModel()
        vm.updateTolerance("0.15")
        vm.updateInputEnergy("2.04")

        val results = vm.matchResults.value
        assertTrue(results.isNotEmpty())

        // Verify sorted strictly by ascending |deltaKeV|
        for (i in 0 until results.size - 1) {
            val a = kotlin.math.abs(results[i].deltaKeV ?: 0.0)
            val b = kotlin.math.abs(results[i + 1].deltaKeV ?: 0.0)
            assertTrue("Expected sorted by |Δ|, found $a before $b", a <= b + 1e-9)
        }

        // Confirm classic overlap elements are all present
        val symbols = results.map { it.line.symbol }.toSet()
        assertTrue(symbols.contains("Zr"))
        assertTrue(symbols.contains("Pt"))
        assertTrue(symbols.contains("P"))
        assertTrue(symbols.contains("Au"))

        // Confirm Pt Mα shows Pt Lα 9.442 keV and Pt Lβ 11.071 keV as secondary lines
        val ptMa = results.firstOrNull { it.line.symbol == "Pt" && it.line.lineType == "Mα" }
        assertNotNull(ptMa)
        val confirmMap = ptMa!!.confirmationLines.associateBy { it.lineType }
        assertEquals(9.442, confirmMap["Lα"]?.energyKeV ?: 0.0, 0.001)
        assertEquals(11.071, confirmMap["Lβ"]?.energyKeV ?: 0.0, 0.001)
        assertEquals(4.098, ptMa.line.recommendedMinKv, 0.001)
    }

    @Test
    fun elementSearch_supportsSymbolNameAndAtomicNumberWithFamilyFilter() {
        val vm = EdsViewModel()
        vm.updateSearchMode(EdsSearchMode.ELEMENT)

        vm.updateElementQuery("Pt")
        val ptLines = vm.matchResults.value
        assertTrue(ptLines.all { it.line.symbol == "Pt" })
        assertTrue(ptLines.map { it.line.lineType }.containsAll(listOf("Lα", "Lβ", "Mα", "Mβ")))

        vm.updateFamilyFilter(EdsLineFamilyFilter.L)
        val ptLOnly = vm.matchResults.value
        assertTrue(ptLOnly.isNotEmpty())
        assertTrue(ptLOnly.all { it.line.family == "L" })

        vm.updateFamilyFilter(EdsLineFamilyFilter.ALL)
        vm.updateElementQuery("Gold")
        assertTrue(vm.matchResults.value.all { it.line.symbol == "Au" })

        vm.updateElementQuery("26")
        val feLines = vm.matchResults.value
        assertTrue(feLines.isNotEmpty())
        assertTrue(feLines.all { it.line.symbol == "Fe" })
        assertTrue(feLines.map { it.line.lineType }.containsAll(listOf("Kα", "Kβ", "Lα")))
    }

    @Test
    fun artifactHints_detectSiEscapePeakAndDoubleSumPeak() {
        val vm = EdsViewModel()

        // Si escape peak of Fe Kα (6.400 - 1.740 = 4.660 keV)
        vm.updateInputEnergy("4.66")
        val escapeHints = vm.artifactHints.value
        assertTrue(escapeHints.any { it.type == EdsArtifactType.SI_ESCAPE_PEAK && it.sourceLine.symbol == "Fe" })

        // Sum peak (2×) of Si Kα (2 * 1.740 = 3.480 keV)
        vm.updateInputEnergy("3.48")
        val sumHints = vm.artifactHints.value
        assertTrue(sumHints.any { it.type == EdsArtifactType.SUM_PEAK && it.sourceLine.symbol == "Si" })

        // Below 0.5 keV should show no artifact hints
        vm.updateInputEnergy("0.28")
        assertTrue(vm.artifactHints.value.isEmpty())
    }

    @Test
    fun shareText_containsEnergyDeviationAndConfirmationLines() {
        val vm = EdsViewModel()
        vm.updateInputEnergy("2.31")
        val text = vm.generateShareText()
        assertTrue(text.contains("EDS Peak Analyzer Results"))
        assertTrue(text.contains("Sulfur (S, Z=16)"))
        assertTrue(text.contains("Molybdenum (Mo, Z=42)"))
        assertTrue(text.contains("Δ"))
        assertTrue(text.contains("Confirm:"))
    }

    @Test
    fun databaseAndScienceSheet_useGreekLineLabelsAndCoverKeyOverlaps() {
        val lineTypes = EdsViewModel.edsDatabase.map { it.lineType }.toSet()
        assertTrue(lineTypes.containsAll(listOf("Kα", "Kβ", "Lα", "Lβ", "Mα", "Mβ")))
        assertFalse(lineTypes.any { it.contains("alpha") || it.contains("beta") })

        val scienceText = EdsScienceInfoSections.joinToString("\n") { "${it.first}: ${it.second}" }
        assertTrue(scienceText.contains("Moseley"))
        assertTrue(scienceText.contains("130 eV"))
        assertTrue(scienceText.contains("Zr Lα"))
        assertTrue(scienceText.contains("Mo Lα"))
        assertTrue(scienceText.contains("Ba Lα"))
    }
}
