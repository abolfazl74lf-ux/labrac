package com.example.ui.calculators.materialanalysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialAnalysisViewModelTest {

    @Test
    fun `database contains 40 unique techniques with actionable prep steps`() {
        val all = AnalysisTechniqueDatabase.allTechniques
        assertEquals(40, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        all.forEach { tech ->
            assertTrue("${tech.id} should have >= 3 prep steps", tech.samplePrepSteps.size >= 3)
            assertTrue("${tech.id} should list compatible materials", tech.compatibleMaterials.isNotEmpty())
            assertTrue("${tech.id} should list compatible states", tech.compatibleStates.isNotEmpty())
        }
    }

    @Test
    fun `all pairedWith labels resolve to real techniques`() {
        val vm = MaterialAnalysisViewModel()
        AnalysisTechniqueDatabase.allTechniques.forEach { tech ->
            tech.pairedWith.forEach { label ->
                val found = vm.jumpToTechniqueByLabel(label)
                assertNotNull("Paired label '$label' from '${tech.id}' should resolve", found)
            }
        }
    }

    @Test
    fun `two-layer material and category filtering narrows recommendations`() {
        val vm = MaterialAnalysisViewModel()
        vm.setMaterial(MaterialType.HYDROGEL_POLYMER)
        val hydrogels = vm.filteredTechniques.value
        assertTrue(hydrogels.isNotEmpty())
        assertTrue(hydrogels.all { MaterialType.HYDROGEL_POLYMER in it.compatibleMaterials })

        vm.setCategory(AnalysisCategory.MECHANICAL_HYDROGEL)
        val hydrogelMech = vm.filteredTechniques.value
        assertTrue(hydrogelMech.isNotEmpty())
        assertTrue(hydrogelMech.all {
            it.category == AnalysisCategory.MECHANICAL_HYDROGEL &&
                MaterialType.HYDROGEL_POLYMER in it.compatibleMaterials
        })
    }

    @Test
    fun `non-destructive filter and ordering prioritize safe tests first`() {
        val vm = MaterialAnalysisViewModel()
        val initial = vm.filteredTechniques.value
        val firstDestructiveIdx = initial.indexOfFirst { it.destructiveness == Destructiveness.DESTRUCTIVE }
        val lastNonDestructiveIdx = initial.indexOfLast { it.destructiveness == Destructiveness.NON_DESTRUCTIVE }
        assertTrue(lastNonDestructiveIdx < firstDestructiveIdx)

        vm.toggleNonDestructiveOnly()
        val safeOnly = vm.filteredTechniques.value
        assertTrue(safeOnly.isNotEmpty())
        assertTrue(safeOnly.all { it.destructiveness == Destructiveness.NON_DESTRUCTIVE })
    }

    @Test
    fun `search finds techniques by prep keywords and jump clears conflicting filters`() {
        val vm = MaterialAnalysisViewModel()
        vm.setSearchQuery("lyophilize")
        val results = vm.filteredTechniques.value
        assertTrue(results.any { it.acronym == "SEM" })
        assertTrue(results.any { it.acronym == "BET / BJH" })

        vm.setMaterial(MaterialType.LIQUID_COLLOID)
        vm.toggleNonDestructiveOnly()
        val jumped = vm.jumpToTechniqueByLabel("TGA")
        assertNotNull(jumped)
        assertEquals("tga", jumped!!.id)
        assertFalse(vm.nonDestructiveOnly.value)
        assertEquals(MaterialType.ALL, vm.selectedMaterial.value)
        assertTrue(vm.expandedIds.value.contains("tga"))
    }

    @Test
    fun `share checklist includes active filter metadata and sample prep`() {
        val vm = MaterialAnalysisViewModel()
        vm.setMaterial(MaterialType.NANOPARTICLES)
        vm.setCategory(AnalysisCategory.MORPHOLOGY)
        val checklist = vm.buildShareChecklist()
        assertTrue(checklist.contains("Nanoparticles"))
        assertTrue(checklist.contains("Morphology & Size"))
        assertTrue(checklist.contains("Prep:"))
    }
}
