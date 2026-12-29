package com.example

import com.example.data.reagents.ReagentRepository
import com.example.data.reagents.SyntheticTransformation
import com.example.data.reagents.TransformationReagentChoice
import com.example.ui.calculators.reagentselector.FunctionalGroupMotif
import com.example.ui.calculators.reagentselector.TransformationSchemeMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransformationSchemeMapperTest {

    @Test
    fun allRepositoryTransformationsResolveCleanly() {
        val repository = ReagentRepository()
        val reagentsMap = repository.reagents.associateBy { it.id }

        assertTrue("Repository should contain curated transformations", repository.transformations.size >= 100)

        for (transformation in repository.transformations) {
            val spec = TransformationSchemeMapper.resolveScheme(transformation, reagentsMap)
            assertFalse(
                "Transformation ${transformation.id} (${transformation.title}) must have a non-blank reagentAboveArrow",
                spec.reagentAboveArrow.isBlank()
            )
            // Verify explicit entries resolve to real skeletal motifs (except t26/t67 intentional salt/deuterium labels)
            if (transformation.id !in setOf("t26", "t67")) {
                assertFalse(
                    "Transformation ${transformation.id} reactant should map to a skeletal motif",
                    spec.reactantMotif is FunctionalGroupMotif.GENERIC_SUBSTRATE
                )
                assertFalse(
                    "Transformation ${transformation.id} product should map to a skeletal motif",
                    spec.productMotif is FunctionalGroupMotif.GENERIC_SUBSTRATE
                )
            }
        }
    }

    @Test
    fun keywordFallbackResolvesFutureTransformation() {
        val custom = SyntheticTransformation(
            id = "custom_future_1",
            title = "Alkene Epoxidation Test",
            description = "Converts an alkene to an epoxide.",
            sourceFunctionalGroup = "Alkene",
            targetFunctionalGroup = "Epoxide",
            recommendedReagents = listOf(
                TransformationReagentChoice(
                    reagentId = "mcpba",
                    recommendedConditions = "CH2Cl2, 0 °C",
                    selectivityNotes = "syn stereospecific",
                    isFirstChoice = true
                )
            )
        )
        val spec = TransformationSchemeMapper.resolveScheme(custom, emptyMap())
        assertEquals(FunctionalGroupMotif.ALKENE, spec.reactantMotif)
        assertEquals(FunctionalGroupMotif.EPOXIDE, spec.productMotif)
        assertTrue(spec.reagentAboveArrow.isNotBlank())
        assertTrue(spec.conditionsBelowArrow.isNotBlank())
    }

    @Test
    fun stereoAndEquilibriumFlagsPreserved() {
        val repository = ReagentRepository()
        val reagentsMap = repository.reagents.associateBy { it.id }

        val fischer = repository.transformations.first { it.id == "t49" }
        assertTrue(TransformationSchemeMapper.resolveScheme(fischer, reagentsMap).isEquilibrium)

        val synDiol = repository.transformations.first { it.id == "t51" }
        assertEquals("syn", TransformationSchemeMapper.resolveScheme(synDiol, reagentsMap).stereoBadge)

        val lindlar = repository.transformations.first { it.id == "t57" }
        assertEquals(FunctionalGroupMotif.CIS_ALKENE, TransformationSchemeMapper.resolveScheme(lindlar, reagentsMap).productMotif)

        val birch = repository.transformations.first { it.id == "t56" }
        assertEquals(FunctionalGroupMotif.CYCLOHEXADIENE, TransformationSchemeMapper.resolveScheme(birch, reagentsMap).productMotif)
    }
}
