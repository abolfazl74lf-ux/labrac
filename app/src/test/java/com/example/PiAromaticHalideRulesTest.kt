package com.example

import com.example.ui.calculators.synthesisexplorer.EasFavoredLevel
import com.example.ui.calculators.synthesisexplorer.ElectronicSiteEngine
import com.example.ui.calculators.synthesisexplorer.FeasibilityLevel
import com.example.ui.calculators.synthesisexplorer.FunctionalGroupType
import com.example.ui.calculators.synthesisexplorer.PiAromaticHalideRules
import com.example.ui.calculators.synthesisexplorer.ReagentCompatibilityClass
import com.example.ui.calculators.synthesisexplorer.SynthesisAtom
import com.example.ui.calculators.synthesisexplorer.SynthesisBond
import com.example.ui.calculators.synthesisexplorer.SynthesisBondOrder
import com.example.ui.calculators.synthesisexplorer.SynthesisMolecule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PiAromaticHalideRulesTest {

    private fun benzeneAtomsAndBonds(): Pair<List<SynthesisAtom>, List<SynthesisBond>> {
        val atoms = (1..6).map { SynthesisAtom(it, "C", it * 10f, 0f) }
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
            SynthesisBond(3, 3, 4, SynthesisBondOrder.DOUBLE),
            SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
            SynthesisBond(5, 5, 6, SynthesisBondOrder.DOUBLE),
            SynthesisBond(6, 6, 1, SynthesisBondOrder.SINGLE)
        )
        return atoms to bonds
    }

    @Test
    fun tertiaryAlkylHalide_blocksSn2AndOffersE2AndSn1() {
        val tBuBr = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", -10f, 0f),
                SynthesisAtom(3, "C", 10f, 0f),
                SynthesisAtom(4, "C", 0f, -10f),
                SynthesisAtom(5, "Br", 0f, 10f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 1, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 1, 4, SynthesisBondOrder.SINGLE),
                SynthesisBond(4, 1, 5, SynthesisBondOrder.SINGLE)
            )
        )
        val report = ElectronicSiteEngine.analyze(tBuBr)
        val hal = report.functionalGroupReport.groups.single { it.type == FunctionalGroupType.ALKYL_HALIDE }
        val options = PiAromaticHalideRules.rulesForGroup(hal, report)

        val sn2 = options.firstOrNull { it.compatibilityClass == ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2 }
        assertNotNull("Expected explicit Sₙ2 blocked entry", sn2)
        assertEquals(FeasibilityLevel.UNFAVORABLE_BLOCKED, sn2!!.intrinsicFeasibility)
        assertTrue(options.any { it.id == "hal3_e2" })
        assertTrue(options.any { it.id == "hal3_sn1" })
    }

    @Test
    fun arylBromide_blocksSn2AndOffersSuzukiHeckSonogashiraGrignard() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val bromobenzene = SynthesisMolecule(
            atoms = ringAtoms + SynthesisAtom(7, "Br", 0f, 10f),
            bonds = ringBonds + SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE)
        )
        val report = ElectronicSiteEngine.analyze(bromobenzene)
        val arBr = report.functionalGroupReport.groups.single { it.type == FunctionalGroupType.ARYL_HALIDE }
        val options = PiAromaticHalideRules.rulesForGroup(arBr, report)

        val sn2 = options.firstOrNull { it.id == "sp2_hal_sn2_blocked" }
        assertNotNull(sn2)
        assertEquals(FeasibilityLevel.UNFAVORABLE_BLOCKED, sn2!!.intrinsicFeasibility)
        assertTrue(options.any { it.title.contains("Suzuki", ignoreCase = true) })
        assertTrue(options.any { it.title.contains("Heck", ignoreCase = true) })
        assertTrue(options.any { it.title.contains("Sonogashira", ignoreCase = true) })
        assertTrue(options.any { it.title.contains("Grignard", ignoreCase = true) })
        assertTrue("Unactivated bromobenzene should NOT offer SₙAr", options.none { it.id == "aryl_hal_snar" })
    }

    @Test
    fun methylHalide_zeroBetaHydrogens_neverOffersE2() {
        val methylBr = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "Br", 10f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE)
            )
        )
        val report = ElectronicSiteEngine.analyze(methylBr)
        val hal = report.functionalGroupReport.groups.single { it.type == FunctionalGroupType.ALKYL_HALIDE }
        val options = PiAromaticHalideRules.rulesForGroup(hal, report)

        assertTrue(
            "Methyl bromide has 0 β-H and MUST NEVER offer E2 elimination: $options",
            options.none { it.compatibilityClass == ReagentCompatibilityClass.BULKY_BASE_TBUOK || it.mechanismTag.contains("E2") }
        )
        assertTrue(options.any { it.compatibilityClass == ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2 && it.intrinsicFeasibility == FeasibilityLevel.FAVORED })
    }

    @Test
    fun nitrobenzene_blocksFriedelCraftsAndMarksMetaFavoredForNitration() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val nitrobenzene = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "N", 0f, 10f),
                SynthesisAtom(8, "O", -8f, 18f),
                SynthesisAtom(9, "O", 8f, 18f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
                SynthesisBond(9, 7, 9, SynthesisBondOrder.DOUBLE)
            )
        )
        val report = ElectronicSiteEngine.analyze(nitrobenzene)
        val metaPos = report.easPositions.single { it.atomId == 3 }
        val orthoPos = report.easPositions.single { it.atomId == 2 }
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, metaPos.favoredLevel)

        val metaOptions = PiAromaticHalideRules.rulesForEasPosition(metaPos)
        val fcMeta = metaOptions.single { it.id == "eas_fc_acylation" }
        assertEquals(FeasibilityLevel.UNFAVORABLE_BLOCKED, fcMeta.intrinsicFeasibility)

        val nitrationMeta = metaOptions.single { it.id == "eas_nitration" }
        assertEquals(FeasibilityLevel.FAVORED, nitrationMeta.intrinsicFeasibility)
        assertTrue(nitrationMeta.title.contains("Favored", ignoreCase = true))

        val orthoOptions = PiAromaticHalideRules.rulesForEasPosition(orthoPos)
        val nitrationOrtho = orthoOptions.single { it.id == "eas_nitration" }
        assertEquals(FeasibilityLevel.UNFAVORABLE_BLOCKED, nitrationOrtho.intrinsicFeasibility)
    }

    @Test
    fun conjugatedEnoneAlkeneAndTerminalAlkyne_returnSpecializedRules() {
        // Methyl vinyl ketone: conjugated alkene marks mCPBA CONDITIONAL
        val mvk = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", 10f, 0f),
                SynthesisAtom(3, "C", 20f, 0f),
                SynthesisAtom(4, "O", 20f, -10f),
                SynthesisAtom(5, "C", 30f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 3, 4, SynthesisBondOrder.DOUBLE),
                SynthesisBond(4, 3, 5, SynthesisBondOrder.SINGLE)
            )
        )
        val mvkReport = ElectronicSiteEngine.analyze(mvk)
        val alkene = mvkReport.functionalGroupReport.groups.single { it.type == FunctionalGroupType.ALKENE }
        val alkeneOpts = PiAromaticHalideRules.rulesForGroup(alkene, mvkReport)
        val mcpba = alkeneOpts.single { it.compatibilityClass == ReagentCompatibilityClass.ELECTROPHILIC_PERACID_MCPBA }
        assertEquals(FeasibilityLevel.CONDITIONAL, mcpba.intrinsicFeasibility)
        assertTrue(alkeneOpts.any { it.compatibilityClass == ReagentCompatibilityClass.GILMAN_CUPRATE })
        assertTrue(alkeneOpts.any { it.compatibilityClass == ReagentCompatibilityClass.CATALYTIC_HYDROGENATION_PD_C })

        // Terminal alkyne: offers Sonogashira + CuAAC Click
        val propyne = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", 10f, 0f),
                SynthesisAtom(3, "C", 20f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.TRIPLE)
            )
        )
        val pReport = ElectronicSiteEngine.analyze(propyne)
        val alkyne = pReport.functionalGroupReport.groups.single { it.type == FunctionalGroupType.TERMINAL_ALKYNE }
        val alkyneOpts = PiAromaticHalideRules.rulesForGroup(alkyne, pReport)
        assertTrue(alkyneOpts.any { it.id == "alkyne_sonogashira" })
        assertTrue(alkyneOpts.any { it.id == "alkyne_click" })
    }
}
