package com.example.ui.calculators.solvent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SolventViewModelTest {

    private val viewModel = SolventViewModel()

    @Test
    fun all31ExistingSolventsAreRetainedWithRichMetadata() {
        assertEquals(31, viewModel.solvents.size)
        viewModel.solvents.forEach { solvent ->
            assertTrue("Density should be positive for ${solvent.name}", solvent.density > 0.0)
            assertTrue("Dielectric constant should be positive for ${solvent.name}", solvent.dielectricConstant > 0.0)
            assertTrue("Aliases should be populated for ${solvent.name}", solvent.aliases.isNotEmpty())
        }
    }

    @Test
    fun searchMatchesNameAliasesAndSolventClass() {
        val byAlias = viewModel.filterAndSort("DCM", null, SolventSortOption.NAME)
        assertEquals(listOf("Dichloromethane"), byAlias.map { it.name })

        val byEtOAc = viewModel.filterAndSort("etoac", null, SolventSortOption.NAME)
        assertEquals(listOf("Ethyl Acetate"), byEtOAc.map { it.name })

        val byClass = viewModel.filterAndSort("Polar Protic", null, SolventSortOption.NAME)
        assertTrue(byClass.any { it.name == "Water" })
        assertTrue(byClass.any { it.name == "Ethanol" })
        assertFalse(byClass.any { it.name == "Hexane" })
    }

    @Test
    fun sortingAndClassFilteringWorkAsExpected() {
        val byPolarity = viewModel.filterAndSort("", null, SolventSortOption.POLARITY)
        assertEquals("Water", byPolarity.first().name)

        val byBoilingPoint = viewModel.filterAndSort("", null, SolventSortOption.BOILING_POINT)
        assertEquals("Di-Ethyl Ether", byBoilingPoint.first().name)

        val byDensity = viewModel.filterAndSort("", null, SolventSortOption.DENSITY)
        assertEquals("Pentane", byDensity.first().name)
        assertEquals("Carbon Tetrachloride", byDensity.last().name)

        val byUv = viewModel.filterAndSort("", null, SolventSortOption.UV_CUTOFF)
        assertEquals("Acetonitrile", byUv.first().name)

        val nonPolar = viewModel.filterAndSort("", SolventClass.NON_POLAR, SolventSortOption.NAME)
        assertTrue(nonPolar.all { it.solventClass == SolventClass.NON_POLAR })
        assertTrue(nonPolar.any { it.name == "Toluene" })
    }

    @Test
    fun miscibilityStatusAndSwapWorkCorrectly() {
        val byName = viewModel.solvents.associateBy { it.name }
        val water = byName.getValue("Water")
        val etoac = byName.getValue("Ethyl Acetate")
        val dcm = byName.getValue("Dichloromethane")
        val etoh = byName.getValue("Ethanol")
        val mek = byName.getValue("Methyl Ethyl Ketone")

        assertEquals(MiscibilityStatus.IMMISCIBLE, viewModel.getMiscibilityStatus(water, etoac))
        assertEquals(MiscibilityStatus.IMMISCIBLE, viewModel.getMiscibilityStatus(dcm, water))
        assertEquals(MiscibilityStatus.MISCIBLE, viewModel.getMiscibilityStatus(water, etoh))
        assertEquals(MiscibilityStatus.PARTIALLY_MISCIBLE, viewModel.getMiscibilityStatus(water, mek))

        viewModel.setSolventA(water)
        viewModel.setSolventB(dcm)
        viewModel.swapSolvents()
        assertEquals("Dichloromethane", viewModel.solventA.value?.name)
        assertEquals("Water", viewModel.solventB.value?.name)
    }

    @Test
    fun extractionLayersDetectTopBottomAndCloseDensityWarning() {
        val byName = viewModel.solvents.associateBy { it.name }
        val water = byName.getValue("Water")
        val etoac = byName.getValue("Ethyl Acetate")
        val dcm = byName.getValue("Dichloromethane")
        val dmso = byName.getValue("Dimethyl Sulfoxide")
        val dioxane = byName.getValue("Dioxane")

        val etoacWater = computeExtractionLayers(water, etoac)
        assertEquals("Ethyl Acetate", etoacWater.topLayer.name)
        assertEquals("Water", etoacWater.bottomLayer.name)
        assertFalse(etoacWater.isEmulsionRisk)

        val dcmWater = computeExtractionLayers(water, dcm)
        assertEquals("Water", dcmWater.topLayer.name)
        assertEquals("Dichloromethane", dcmWater.bottomLayer.name)
        assertFalse(dcmWater.isEmulsionRisk)

        // Close density check (Δρ < 0.05 g/mL)
        val close = computeExtractionLayers(dmso.copy(density = 0.960), water)
        assertTrue(close.isEmulsionRisk)

        // Verify symmetric azeotrope lookup
        val az1 = viewModel.getAzeotropeInfo(water, dioxane)
        val az2 = viewModel.getAzeotropeInfo(dioxane, water)
        assertNotNull(az1)
        assertEquals(az1, az2)
        assertNotNull(viewModel.getAzeotropeInfo(byName.getValue("Ethanol"), water))
        assertNull(viewModel.getAzeotropeInfo(water, water))
    }

    @Test
    fun allAzeotropeKeysAreAlphabeticallySorted() {
        SolventViewModel.binaryAzeotropes.keys.forEach { (first, second) ->
            assertTrue("Key ($first, $second) must be sorted alphabetically", first < second)
        }
    }
}
