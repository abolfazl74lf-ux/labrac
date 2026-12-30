package com.example

import com.example.data.reagents.ReagentRepository
import com.example.ui.calculators.synthesisexplorer.AdvisoryReactionOption
import com.example.ui.calculators.synthesisexplorer.ChemoselectivityMatrixEngine
import com.example.ui.calculators.synthesisexplorer.CompatibilityVerdict
import com.example.ui.calculators.synthesisexplorer.FunctionalGroupType
import com.example.ui.calculators.synthesisexplorer.MolecularReactivityAdvisor
import com.example.ui.calculators.synthesisexplorer.ReagentCompatibilityClass
import com.example.ui.calculators.synthesisexplorer.SelectivityStatus
import com.example.ui.calculators.synthesisexplorer.SynthesisAtom
import com.example.ui.calculators.synthesisexplorer.SynthesisBond
import com.example.ui.calculators.synthesisexplorer.SynthesisBondOrder
import com.example.ui.calculators.synthesisexplorer.SynthesisMolecule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChemoselectivityMatrixTest {

    private val reagents = ReagentRepository().reagents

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
    fun fourHydroxy2Butanone_grignardQuenchedByAlcohol_suggestsTbsProtection() {
        // CH3(1)-C(2)(=O(3))-CH2(4)-CH2(5)-OH(6)
        val mol = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", 10f, 0f),
                SynthesisAtom(3, "O", 10f, -10f),
                SynthesisAtom(4, "C", 20f, 0f),
                SynthesisAtom(5, "C", 30f, 0f),
                SynthesisAtom(6, "O", 40f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.DOUBLE),
                SynthesisBond(3, 2, 4, SynthesisBondOrder.SINGLE),
                SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
                SynthesisBond(5, 5, 6, SynthesisBondOrder.SINGLE)
            ),
            title = "4-Hydroxy-2-butanone"
        )

        val report = MolecularReactivityAdvisor.analyze(mol, reagents)
        val ketoneBundle = report.siteBundles.single { it.functionalGroup?.type == FunctionalGroupType.KETONE }
        val grignard = ketoneBundle.options.single { it.option.compatibilityClass == ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD }

        assertEquals(SelectivityStatus.CAUTION_COMPETING_GROUP, grignard.selectivityStatus)
        assertTrue(grignard.conflicts.any {
            it.otherGroupType == FunctionalGroupType.PRIMARY_ALCOHOL &&
                it.verdict == CompatibilityVerdict.INCOMPATIBLE_QUENCHED
        })
        assertTrue(
            "Expected TBS silyl ether protection tip, got: ${grignard.protectingSuggestions}",
            grignard.protectingSuggestions.any { it.strategyTitle.contains("TBS", ignoreCase = true) }
        )
    }

    @Test
    fun ethyl4Oxopentanoate_nabh4Chemoselective_lialh4WarnsAndSuggestsProtection() {
        val mol = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", 10f, 0f),
                SynthesisAtom(3, "O", 10f, -10f),
                SynthesisAtom(4, "C", 20f, 0f),
                SynthesisAtom(5, "C", 30f, 0f),
                SynthesisAtom(6, "C", 40f, 0f),
                SynthesisAtom(7, "O", 40f, -10f),
                SynthesisAtom(8, "O", 50f, 0f),
                SynthesisAtom(9, "C", 60f, 0f),
                SynthesisAtom(10, "C", 70f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.DOUBLE),
                SynthesisBond(3, 2, 4, SynthesisBondOrder.SINGLE),
                SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
                SynthesisBond(5, 5, 6, SynthesisBondOrder.SINGLE),
                SynthesisBond(6, 6, 7, SynthesisBondOrder.DOUBLE),
                SynthesisBond(7, 6, 8, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 8, 9, SynthesisBondOrder.SINGLE),
                SynthesisBond(9, 9, 10, SynthesisBondOrder.SINGLE)
            ),
            title = "Ethyl 4-oxopentanoate"
        )

        val report = MolecularReactivityAdvisor.analyze(mol, reagents)

        // 1. Targeting Ketone with NaBH4 -> CHEMOSELECTIVE!
        val ketoneBundle = report.siteBundles.single { it.functionalGroup?.type == FunctionalGroupType.KETONE }
        val nabh4 = ketoneBundle.options.single { it.option.compatibilityClass == ReagentCompatibilityClass.MILD_HYDRIDE_NABH4 }
        assertEquals(SelectivityStatus.CHEMOSELECTIVE, nabh4.selectivityStatus)
        assertTrue(nabh4.conflicts.isEmpty())
        assertEquals("NaBH4 option should be sorted first", "ketone_nabh4", ketoneBundle.options.first().option.id)

        // 2. Ketone + LiAlH4 -> CAUTION (also reduces Ester) + suggests switching to NaBH4
        val syntheticLah = AdvisoryReactionOption(
            id = "test_ketone_lah",
            title = "LiAlH4 Reduction",
            productSummary = "2° Alcohol",
            primaryReagent = "LiAlH₄",
            conditions = "THF",
            mechanismTag = "Hydride Reduction",
            compatibilityClass = ReagentCompatibilityClass.STRONG_HYDRIDE_LAH
        )
        val lahEval = ChemoselectivityMatrixEngine.evaluateOption(
            option = syntheticLah,
            targetGroupType = FunctionalGroupType.KETONE,
            targetGroupId = ketoneBundle.id,
            allGroups = report.functionalGroups
        )
        assertEquals(SelectivityStatus.CAUTION_COMPETING_GROUP, lahEval.selectivityStatus)
        assertTrue(lahEval.protectingSuggestions.any { it.strategyTitle.contains("NaBH₄", ignoreCase = true) })

        // 3. Targeting Ester with LiAlH4 -> CAUTION (also reduces Ketone) + suggests Cyclic Acetal protection!
        val esterBundle = report.siteBundles.single { it.functionalGroup?.type == FunctionalGroupType.ESTER }
        val esterLah = esterBundle.options.single { it.option.compatibilityClass == ReagentCompatibilityClass.STRONG_HYDRIDE_LAH }
        assertEquals(SelectivityStatus.CAUTION_COMPETING_GROUP, esterLah.selectivityStatus)
        assertTrue(
            "Expected Cyclic Acetal protection suggestion for Ketone, got: ${esterLah.protectingSuggestions}",
            esterLah.protectingSuggestions.any { it.strategyTitle.contains("Acetal", ignoreCase = true) }
        )
    }

    @Test
    fun fiveBromopentanal_nabh4IsChemoselectiveOverPrimaryBromide() {
        // O(1)=CH(2)-CH2(3)-CH2(4)-CH2(5)-CH2(6)-Br(7)
        val mol = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "O", 0f, -10f),
                SynthesisAtom(2, "C", 0f, 0f),
                SynthesisAtom(3, "C", 10f, 0f),
                SynthesisAtom(4, "C", 20f, 0f),
                SynthesisAtom(5, "C", 30f, 0f),
                SynthesisAtom(6, "C", 40f, 0f),
                SynthesisAtom(7, "Br", 50f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 3, 4, SynthesisBondOrder.SINGLE),
                SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
                SynthesisBond(5, 5, 6, SynthesisBondOrder.SINGLE),
                SynthesisBond(6, 6, 7, SynthesisBondOrder.SINGLE)
            ),
            title = "5-Bromopentanal"
        )
        val report = MolecularReactivityAdvisor.analyze(mol, reagents)
        val aldBundle = report.siteBundles.single { it.functionalGroup?.type == FunctionalGroupType.ALDEHYDE }
        val nabh4 = aldBundle.options.single { it.option.compatibilityClass == ReagentCompatibilityClass.MILD_HYDRIDE_NABH4 }

        assertEquals(SelectivityStatus.CHEMOSELECTIVE, nabh4.selectivityStatus)
        assertTrue("NaBH4 must leave 1° bromide intact: ${nabh4.conflicts}", nabh4.conflicts.isEmpty())
        assertNotNull("Expected curated DB link for NaBH4", nabh4.linkedReagentId)
    }

    @Test
    fun fourNitrostyrene_h2PdCWarnsAboutNitroReduction() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val mol = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                // C1-NO2
                SynthesisAtom(7, "N", 0f, 10f),
                SynthesisAtom(8, "O", -8f, 18f),
                SynthesisAtom(9, "O", 8f, 18f),
                // C4-CH=CH2
                SynthesisAtom(10, "C", 40f, 10f),
                SynthesisAtom(11, "C", 50f, 15f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
                SynthesisBond(9, 7, 9, SynthesisBondOrder.DOUBLE),
                SynthesisBond(10, 4, 10, SynthesisBondOrder.SINGLE),
                SynthesisBond(11, 10, 11, SynthesisBondOrder.DOUBLE)
            ),
            title = "4-Nitrostyrene"
        )
        val report = MolecularReactivityAdvisor.analyze(mol, reagents)
        val alkeneBundle = report.siteBundles.single { it.functionalGroup?.type == FunctionalGroupType.ALKENE }
        val h2 = alkeneBundle.options.single { it.option.compatibilityClass == ReagentCompatibilityClass.CATALYTIC_HYDROGENATION_PD_C }

        assertEquals(SelectivityStatus.CAUTION_COMPETING_GROUP, h2.selectivityStatus)
        assertTrue(h2.conflicts.any { it.otherGroupType == FunctionalGroupType.NITRO })
        assertTrue(h2.summaryNote.contains("Nitro", ignoreCase = true))
    }
}
