package com.example

import com.example.data.reagents.ReagentRepository
import com.example.ui.calculators.reagentselector.FunctionalGroupMotif
import com.example.ui.calculators.reagentselector.TransformationSchemeMapper
import com.example.ui.calculators.reagentselector.buildMotifGraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated organic chemistry scheme audit across ALL curated transformations in LabRAC.
 * Enforces zero identity schemes, zero raw empirical formulas, zero truncated conditions,
 * and textbook-accurate reactant -> product motifs and arrow reagents.
 */
class OrganicSchemeAuditTest {

    private val repository = ReagentRepository()
    private val reagentsMap = repository.reagents.associateBy { it.id }

    private fun scheme(id: String) = TransformationSchemeMapper.resolveScheme(
        repository.transformations.first { it.id == id },
        reagentsMap
    )

    @Test
    fun allTransformationsHaveNoIdentitySchemesAndRenderableMotifs() {
        val violations = mutableListOf<String>()
        for (t in repository.transformations) {
            val spec = TransformationSchemeMapper.resolveScheme(t, reagentsMap)
            if (spec.reactantMotif == spec.productMotif) {
                violations += "${t.id} (${t.title}): identity scheme ${spec.reactantMotif} -> ${spec.productMotif}"
            }
            if (spec.reactantMotif !is FunctionalGroupMotif.GENERIC_SUBSTRATE) {
                val g = buildMotifGraph(spec.reactantMotif)
                if (g == null || (g.atoms.isEmpty() && g.hexagons.isEmpty())) {
                    violations += "${t.id} (${t.title}): reactant motif ${spec.reactantMotif} produced empty graph"
                }
            }
            if (spec.productMotif !is FunctionalGroupMotif.GENERIC_SUBSTRATE) {
                val g = buildMotifGraph(spec.productMotif)
                if (g == null || (g.atoms.isEmpty() && g.hexagons.isEmpty())) {
                    violations += "${t.id} (${t.title}): product motif ${spec.productMotif} produced empty graph"
                }
            }
        }
        assertTrue(
            "Identity or unrenderable scheme violations found:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
        assertTrue("Repository should contain >= 100 transformations", repository.transformations.size >= 100)
    }

    @Test
    fun noRawEmpiricalFormulasAboveAnyArrow() {
        val bannedPatterns = listOf(
            Regex("""^C\d+H\d+"""),
            Regex("""^\(C\d+H\d+\)"""),
            Regex("""LiN\(CH"""),
            Regex("""R2CuLi"""),
            Regex("""\[\(CH3\)2CHCH2\]"""),
            Regex("""\bC\d+H\d+[A-Za-z0-9]*""")
        )
        val violations = mutableListOf<String>()
        for (t in repository.transformations) {
            val spec = TransformationSchemeMapper.resolveScheme(t, reagentsMap)
            val above = spec.reagentAboveArrow.trim()
            if (above.isBlank()) {
                violations += "${t.id} (${t.title}): reagentAboveArrow is blank"
                continue
            }
            for (regex in bannedPatterns) {
                if (regex.containsMatchIn(above)) {
                    violations += "${t.id} (${t.title}): raw formula '$above' matched ${regex.pattern}"
                }
            }
        }
        assertTrue(
            "Raw empirical formula violations above arrows:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun noTruncatedOrBlankConditionsBelowAnyArrow() {
        val forbiddenExact = setOf("1.", "1", "2.", "2", "3.", "3", "Conc", "conc", "Aq", "aq", "Cat", "cat")
        val trailingStepRegex = Regex("""(?:^|\s)\d+\.$""")
        val bareDigitsRegex = Regex("""^\d+$""")

        val violations = mutableListOf<String>()
        for (t in repository.transformations) {
            val spec = TransformationSchemeMapper.resolveScheme(t, reagentsMap)
            val below = spec.conditionsBelowArrow.trim()
            when {
                below.isBlank() ->
                    violations += "${t.id} (${t.title}): conditionsBelowArrow is blank"
                below in forbiddenExact ->
                    violations += "${t.id} (${t.title}): conditionsBelowArrow truncated to '$below'"
                trailingStepRegex.containsMatchIn(below) ->
                    violations += "${t.id} (${t.title}): conditionsBelowArrow ends with lone step number '$below'"
                bareDigitsRegex.matches(below) ->
                    violations += "${t.id} (${t.title}): conditionsBelowArrow is bare digits '$below'"
            }
        }
        assertTrue(
            "Truncated/blank conditions below arrows:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun allKeyOrganicSchemeSpotChecksPass() {
        // Aromatic Diazotization
        val diazo = scheme("t45")
        assertEquals(FunctionalGroupMotif.ANILINE, diazo.reactantMotif)
        assertEquals(FunctionalGroupMotif.DIAZONIUM, diazo.productMotif)
        assertEquals("NaNO₂, HCl", diazo.reagentAboveArrow)

        // Birch Reduction
        val birch = scheme("t56")
        assertEquals(FunctionalGroupMotif.BENZENE, birch.reactantMotif)
        assertEquals(FunctionalGroupMotif.CYCLOHEXADIENE_1_4, birch.productMotif)
        assertNotEquals(birch.reactantMotif, birch.productMotif)

        // Aromatic Hydrogenation
        val ptHydro = scheme("t87")
        assertEquals(FunctionalGroupMotif.BENZENE, ptHydro.reactantMotif)
        assertEquals(FunctionalGroupMotif.CYCLOHEXANE, ptHydro.productMotif)
        assertEquals("H₂, PtO₂", ptHydro.reagentAboveArrow)

        // Halogens & leaving groups
        val socl2 = scheme("t96")
        assertEquals(FunctionalGroupMotif.PRIMARY_ALCOHOL, socl2.reactantMotif)
        assertEquals(FunctionalGroupMotif.PRIMARY_ALKYL_HALIDE("Cl"), socl2.productMotif)

        val sobr2 = scheme("t95")
        assertEquals(FunctionalGroupMotif.PRIMARY_ALKYL_HALIDE("Br"), sobr2.productMotif)

        val mscl = scheme("t62")
        assertEquals(FunctionalGroupMotif.SULFONATE_ESTER("OMs"), mscl.productMotif)

        val pcl5 = scheme("t84")
        assertEquals(FunctionalGroupMotif.GEM_DIHALIDE_PARAM("Cl"), pcl5.productMotif)

        val hi = scheme("t43")
        assertEquals(FunctionalGroupMotif.ETHER_CLEAVAGE_PRODUCT("I"), hi.productMotif)

        val antiMark = scheme("t93")
        assertEquals(FunctionalGroupMotif.PRIMARY_ALKYL_HALIDE("Br"), antiMark.productMotif)
        assertEquals("HBr, RO–OR", antiMark.reagentAboveArrow)

        // Clemmensen & Tin/HCl
        val clemmensen = scheme("t104")
        assertEquals(FunctionalGroupMotif.ACYL_ARENE, clemmensen.reactantMotif)
        assertEquals(FunctionalGroupMotif.ETHYL_BENZENE, clemmensen.productMotif)
        assertEquals("Zn(Hg), HCl", clemmensen.reagentAboveArrow)
        assertNotEquals("Conc", clemmensen.conditionsBelowArrow)
        assertFalse(clemmensen.conditionsBelowArrow.trim() == "Conc.")

        val tin = scheme("t97")
        assertEquals("Sn, HCl", tin.reagentAboveArrow)
        assertNotEquals("Conc", tin.conditionsBelowArrow)
        assertFalse(tin.conditionsBelowArrow.trim() == "Conc.")

        // Simmons–Smith
        val simmons = scheme("t103")
        assertEquals(FunctionalGroupMotif.SUBSTITUTED_CYCLOPROPANE, simmons.productMotif)
        assertEquals("CH₂I₂, Zn(Cu)", simmons.reagentAboveArrow)

        // Gabriel & Wittig
        val gabriel = scheme("t54")
        assertTrue(gabriel.reagentAboveArrow.contains("K-Phthalimide"))
        assertTrue(gabriel.conditionsBelowArrow.contains("N₂H₄"))
        assertNotEquals("1.", gabriel.conditionsBelowArrow)

        for (wittigId in listOf("t7", "t90")) {
            val wittig = scheme(wittigId)
            assertEquals("Ph₃P=CHR''", wittig.reagentAboveArrow)
            assertNotEquals("1.", wittig.conditionsBelowArrow)
        }

        // Standard chemist abbreviations
        assertTrue(scheme("t98").reagentAboveArrow.contains("TBAF"))
        assertTrue(scheme("t91").reagentAboveArrow.contains("TsCl"))
        assertTrue(scheme("t100").reagentAboveArrow.contains("TsCl"))
        assertTrue(scheme("t101").reagentAboveArrow.contains("TsOH"))
        assertTrue(scheme("t99").reagentAboveArrow.contains("TMSCl"))
        for (mcpbaId in listOf("t6", "t59", "t60")) {
            assertTrue(scheme(mcpbaId).reagentAboveArrow.contains("m-CPBA"))
        }
        for (nbsId in listOf("t72", "t73")) {
            assertTrue(scheme(nbsId).reagentAboveArrow.contains("NBS"))
        }
        assertTrue(scheme("t55").reagentAboveArrow.contains("LDA"))

        // Alkyne Hydration & Haloform
        val hydration = scheme("t42")
        assertEquals(FunctionalGroupMotif.METHYL_KETONE, hydration.productMotif)
        assertTrue(hydration.reagentAboveArrow.contains("HgSO₄"))

        val haloform = scheme("t50")
        assertEquals(FunctionalGroupMotif.HALOFORM_PRODUCT, haloform.productMotif)
        assertEquals("I₂, NaOH", haloform.reagentAboveArrow)

        // Diol Cleavage & Ozonolysis
        for (cleavageId in listOf("t44", "t68", "t81", "t77", "t102")) {
            assertEquals("Expected DUAL_ALDEHYDE for $cleavageId", FunctionalGroupMotif.DUAL_ALDEHYDE, scheme(cleavageId).productMotif)
        }

        // Gilman 1,4-Addition
        val gilman = scheme("t78")
        assertEquals(FunctionalGroupMotif.BETA_SUBSTITUTED_KETONE, gilman.productMotif)
        assertEquals("R₂CuLi", gilman.reagentAboveArrow)

        // Reductive Amination
        for (redAmId in listOf("t65", "t66")) {
            assertEquals("Expected BRANCHED_SECONDARY_AMINE for $redAmId", FunctionalGroupMotif.BRANCHED_SECONDARY_AMINE, scheme(redAmId).productMotif)
        }
    }
}
