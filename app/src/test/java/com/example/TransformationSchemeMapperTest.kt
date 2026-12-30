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
        assertEquals(FunctionalGroupMotif.CYCLOHEXADIENE_1_4, TransformationSchemeMapper.resolveScheme(birch, reagentsMap).productMotif)
    }

    @Test
    fun correctedSchemeMappingsMatchExactMotifs() {
        val repository = ReagentRepository()
        val reagentsMap = repository.reagents.associateBy { it.id }
        fun scheme(id: String) = TransformationSchemeMapper.resolveScheme(
            repository.transformations.first { it.id == id },
            reagentsMap
        )

        // 1. Aromatic ring schemes
        assertEquals(FunctionalGroupMotif.ANILINE, scheme("t45").reactantMotif)
        assertEquals(FunctionalGroupMotif.DIAZONIUM, scheme("t45").productMotif)
        assertEquals(FunctionalGroupMotif.BENZENE, scheme("t56").reactantMotif)
        assertEquals(FunctionalGroupMotif.CYCLOHEXADIENE_1_4, scheme("t56").productMotif)
        assertEquals(FunctionalGroupMotif.BENZENE, scheme("t87").reactantMotif)
        assertEquals(FunctionalGroupMotif.CYCLOHEXANE, scheme("t87").productMotif)

        // 2. Functional groups, degrees, halogens & leaving groups
        assertEquals(FunctionalGroupMotif.PRIMARY_ALKYL_HALIDE("Cl"), scheme("t96").productMotif)
        assertEquals(FunctionalGroupMotif.PRIMARY_ALKYL_HALIDE("Br"), scheme("t95").productMotif)
        assertEquals(FunctionalGroupMotif.SULFONATE_ESTER("OMs"), scheme("t62").productMotif)
        assertEquals(FunctionalGroupMotif.SECONDARY_ALCOHOL, scheme("t82").reactantMotif)
        assertEquals(FunctionalGroupMotif.SECONDARY_ALKYL_HALIDE("Br"), scheme("t82").productMotif)
        assertEquals(FunctionalGroupMotif.SECONDARY_ALKYL_HALIDE("Br"), scheme("t71").reactantMotif)
        assertEquals(FunctionalGroupMotif.ALKENE, scheme("t71").productMotif)
        assertEquals(FunctionalGroupMotif.GEM_DIHALIDE_PARAM("Cl"), scheme("t84").productMotif)
        assertEquals(FunctionalGroupMotif.ETHER_CLEAVAGE_PRODUCT("I"), scheme("t43").productMotif)
        assertEquals(FunctionalGroupMotif.PRIMARY_ALKYL_HALIDE("Br"), scheme("t93").productMotif)

        // 3. Cleavage, addition & rearrangement skeletons
        assertEquals(FunctionalGroupMotif.ACYL_ARENE, scheme("t104").reactantMotif)
        assertEquals(FunctionalGroupMotif.ETHYL_BENZENE, scheme("t104").productMotif)
        for (id in listOf("t44", "t68", "t81", "t77", "t102")) {
            assertEquals("Expected DUAL_ALDEHYDE for $id", FunctionalGroupMotif.DUAL_ALDEHYDE, scheme(id).productMotif)
        }
        assertEquals(FunctionalGroupMotif.TERMINAL_ALKYNE, scheme("t42").reactantMotif)
        assertEquals(FunctionalGroupMotif.METHYL_KETONE, scheme("t42").productMotif)
        assertEquals(FunctionalGroupMotif.METHYL_KETONE, scheme("t50").reactantMotif)
        assertEquals(FunctionalGroupMotif.HALOFORM_PRODUCT, scheme("t50").productMotif)
        assertEquals(FunctionalGroupMotif.BETA_SUBSTITUTED_KETONE, scheme("t78").productMotif)
        assertEquals(FunctionalGroupMotif.BRANCHED_SECONDARY_AMINE, scheme("t65").productMotif)
        assertEquals(FunctionalGroupMotif.BRANCHED_SECONDARY_AMINE, scheme("t66").productMotif)
        assertEquals(FunctionalGroupMotif.SUBSTITUTED_CYCLOPROPANE, scheme("t103").productMotif)
        assertEquals(FunctionalGroupMotif.ALKOXIDE_SALT, scheme("t67").productMotif)
        assertEquals(FunctionalGroupMotif.TOLUENE, scheme("t72").reactantMotif)
        assertEquals(FunctionalGroupMotif.BENZYL_HALIDE, scheme("t72").productMotif)
    }

    @Test
    fun arrowFormattingAndCategoryFixesVerified() {
        val repository = ReagentRepository()
        val reagentsMap = repository.reagents.associateBy { it.id }
        fun scheme(id: String) = TransformationSchemeMapper.resolveScheme(
            repository.transformations.first { it.id == id },
            reagentsMap
        )
        fun category(id: String) = com.example.ui.calculators.reagentselector.inferTransformationCategory(
            repository.transformations.first { it.id == id }
        )

        val bannedEmpirical = listOf(
            "C7H5ClO3", "C4H4BrNO2", "C8H4KNO2", "C5H5N", "C7H7ClO2S", "C7H8O3S",
            "(C4H9)4NF", "(CH3)3SiCl", "LiN(CH(CH3)2)2", "R2CuLi",
            "C13H13IO8", "C11H13IO8", "C13H22N2", "C8H12N4", "C2H6S"
        )
        val brokenTruncations = setOf("1.", "1", "2.", "2", "Conc", "conc", "Aq", "aq", "Cat", "cat")

        for (t in repository.transformations) {
            val s = TransformationSchemeMapper.resolveScheme(t, reagentsMap)
            for (bad in bannedEmpirical) {
                assertFalse(
                    "Transformation ${t.id} still shows raw formula '$bad' above arrow: ${s.reagentAboveArrow}",
                    s.reagentAboveArrow.contains(bad)
                )
            }
            assertFalse(
                "Transformation ${t.id} has truncated conditionsBelowArrow: '${s.conditionsBelowArrow}'",
                s.conditionsBelowArrow.trim() in brokenTruncations
            )
            assertTrue(
                "Transformation ${t.id} conditionsBelowArrow exceeds 34 chars (${s.conditionsBelowArrow.length}): '${s.conditionsBelowArrow}'",
                s.conditionsBelowArrow.length <= 34
            )
        }

        // Essential co-reagents & abbreviations
        assertEquals("m-CPBA", scheme("t6").reagentAboveArrow)
        assertEquals("m-CPBA", scheme("t59").reagentAboveArrow)
        assertEquals("m-CPBA", scheme("t60").reagentAboveArrow)
        assertEquals("NBS, hν", scheme("t72").reagentAboveArrow)
        assertEquals("NBS, H₂O", scheme("t73").reagentAboveArrow)
        assertEquals("1. K-Phthalimide", scheme("t54").reagentAboveArrow)
        assertEquals("2. N₂H₄, EtOH", scheme("t54").conditionsBelowArrow)
        assertEquals("TsCl, Pyridine", scheme("t91").reagentAboveArrow)
        assertEquals("TsCl, Pyridine", scheme("t100").reagentAboveArrow)
        assertEquals("HOCH₂CH₂OH, cat. TsOH", scheme("t101").reagentAboveArrow)
        assertEquals("TBAF", scheme("t98").reagentAboveArrow)
        assertEquals("TMSCl, Et₃N", scheme("t99").reagentAboveArrow)
        assertEquals("LDA", scheme("t55").reagentAboveArrow)
        assertEquals("R₂CuLi", scheme("t78").reagentAboveArrow)
        assertEquals("NaNO₂, HCl", scheme("t45").reagentAboveArrow)
        assertEquals("H₂O, 0–5 °C", scheme("t45").conditionsBelowArrow)
        assertEquals("Li, NH₃(l)", scheme("t56").reagentAboveArrow)
        assertEquals("THF, t-BuOH, −33 °C", scheme("t56").conditionsBelowArrow)
        assertEquals("Sn, HCl", scheme("t97").reagentAboveArrow)
        assertEquals("Zn(Hg), HCl", scheme("t104").reagentAboveArrow)
        assertEquals("CH₂I₂, Zn(Cu)", scheme("t103").reagentAboveArrow)
        assertEquals("Ph₃P=CHR''", scheme("t7").reagentAboveArrow)
        assertEquals("THF", scheme("t7").conditionsBelowArrow)
        assertEquals("Ph₃P=CHR''", scheme("t90").reagentAboveArrow)
        assertEquals("THF", scheme("t90").conditionsBelowArrow)
        assertEquals("H₂, Lindlar cat.", scheme("t57").reagentAboveArrow)
        assertEquals("H₂, Pd/C", scheme("t34").reagentAboveArrow)
        assertEquals("H₂, Pd/C", scheme("t86").reagentAboveArrow)
        assertEquals("H₂, PtO₂", scheme("t87").reagentAboveArrow)
        assertEquals("HBr, RO–OR", scheme("t93").reagentAboveArrow)
        assertEquals("CCl₄ or heptane, hν", scheme("t93").conditionsBelowArrow)
        assertEquals("HgSO₄, H₂SO₄", scheme("t42").reagentAboveArrow)
        assertEquals("Aq. H₂O", scheme("t42").conditionsBelowArrow)
        assertEquals("I₂, NaOH", scheme("t50").reagentAboveArrow)
        assertEquals("H₂O, then H₃O⁺", scheme("t50").conditionsBelowArrow)
        assertEquals("H₂O₂, NaOH", scheme("t47").reagentAboveArrow)
        assertEquals("OsO₄ (cat.), NMO", scheme("t80").reagentAboveArrow)
        assertEquals("1. O₃, −78 °C", scheme("t77").reagentAboveArrow)
        assertEquals("2. Me₂S or Zn/AcOH", scheme("t77").conditionsBelowArrow)
        assertEquals("1. O₃, −78 °C", scheme("t102").reagentAboveArrow)
        assertEquals("2. Me₂S or Zn/AcOH", scheme("t102").conditionsBelowArrow)
        assertEquals("R''NH₂, NaBH(OAc)₃", scheme("t65").reagentAboveArrow)
        assertEquals("R''NH₂, NaBH₃CN", scheme("t66").reagentAboveArrow)

        // Abbreviation-safe shortener directly
        assertTrue(TransformationSchemeMapper.conciseConditions("1. THF, BH3·THF (1.0 eq), 0 °C; 2. H2O2").startsWith("1. THF"))
        assertTrue(TransformationSchemeMapper.conciseConditions("Conc. aq. HCl / toluene, Zn(Hg)").startsWith("Conc. aq. HCl"))
        assertEquals("0.5 eq. cat. Pd/C, RT", TransformationSchemeMapper.conciseConditions("0.5 eq. cat. Pd/C, RT"))

        // 4 fixed category tags
        assertEquals("Acid / Base", category("t71"))
        assertEquals("Halogenation", category("t93"))
        assertEquals("C–C Coupling", category("t79"))
        assertEquals("Synthesis", category("t94"))
        // Legitimate oxidations still remain Oxidation
        for (id in listOf("t4", "t28", "t40", "t51", "t60", "t80", "t88")) {
            assertEquals("Expected Oxidation for $id", "Oxidation", category(id))
        }
    }
}
