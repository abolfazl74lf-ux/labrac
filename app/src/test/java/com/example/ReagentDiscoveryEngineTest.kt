package com.example

import com.example.data.reagents.ReagentRepository
import com.example.ui.calculators.reagentselector.ReagentDiscoveryEngine
import com.example.ui.calculators.reagentselector.ReagentLinker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReagentDiscoveryEngineTest {

    private val repository = ReagentRepository()

    @Test
    fun chemoselectivity_ketoneLeavingEster_includesNaBH4_excludesLiAlH4() {
        val matches = ReagentDiscoveryEngine.filterReagentsByChemoselectivity(
            reagents = repository.reagents,
            mustReactWith = "Ketone",
            mustLeaveUntouched = "Ester"
        )
        val ids = matches.map { it.id }.toSet()
        assertTrue("Expected NaBH4 in matches, got: $ids", "nabh4" in ids)
        assertFalse("Expected LiAlH4 to be excluded, got: $ids", "lialh4" in ids)
    }

    @Test
    fun canonicalGroups_acidChloride_doesNotMatchCarboxylicAcid() {
        val groups = ReagentDiscoveryEngine.extractCanonicalGroups("Acid Chloride")
        assertTrue("Acid Chloride" in groups)
        assertFalse("Acid Chloride must not falsely match Carboxylic Acid", "Carboxylic Acid" in groups)
    }

    @Test
    fun fromToFinder_ketoneToSecondaryAlcohol_returnsMatchesAndReachableTargets() {
        val reachable = ReagentDiscoveryEngine.reachableTargetGroups(
            transformations = repository.transformations,
            fromGroup = "Ketone"
        )
        assertTrue("Secondary Alcohol should be reachable from Ketone: $reachable", "Secondary Alcohol" in reachable)

        val filtered = ReagentDiscoveryEngine.filterTransformations(
            transformations = repository.transformations,
            selectedCategory = null,
            fromGroup = "Ketone",
            toGroup = "Secondary Alcohol"
        )
        assertTrue("Expected at least one Ketone -> Secondary Alcohol transformation", filtered.isNotEmpty())
        assertTrue(filtered.any { it.id == "t1" })
    }

    @Test
    fun reagentLinker_resolvesAliasesAndReverseLinks() {
        val lah = ReagentLinker.findMatchingReagent("LAH", repository.reagents)
        assertNotNull("Expected LAH alias to resolve", lah)
        assertEquals("lialh4", lah?.id)

        val dmp = ReagentLinker.findMatchingReagent("DMP", repository.reagents)
        assertNotNull("Expected DMP alias to resolve", dmp)
        assertEquals("dmp", dmp?.id)

        val nabh4 = ReagentLinker.findMatchingReagent("NaBH₄", repository.reagents)
        assertNotNull("Expected NaBH₄ formula to resolve", nabh4)
        assertEquals("nabh4", nabh4?.id)

        val mcpba = ReagentLinker.findMatchingReagent("mCPBA", repository.reagents)
        assertNotNull("Expected mCPBA alias to resolve", mcpba)
        assertEquals("mcpba", mcpba?.id)

        val usedIn = ReagentLinker.findTransformationsUsingReagent(nabh4!!, repository.transformations)
        assertTrue("Expected NaBH4 to be referenced by curated transformations", usedIn.isNotEmpty())
    }
}
