package com.example

import com.example.ui.calculators.synthesisexplorer.CarbonylOxygenRules
import com.example.ui.calculators.synthesisexplorer.ElectronicSiteEngine
import com.example.ui.calculators.synthesisexplorer.FeasibilityLevel
import com.example.ui.calculators.synthesisexplorer.FunctionalGroupType
import com.example.ui.calculators.synthesisexplorer.ReagentCompatibilityClass
import com.example.ui.calculators.synthesisexplorer.SynthesisAtom
import com.example.ui.calculators.synthesisexplorer.SynthesisBond
import com.example.ui.calculators.synthesisexplorer.SynthesisBondOrder
import com.example.ui.calculators.synthesisexplorer.SynthesisMolecule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarbonylOxygenRulesTest {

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
    fun phenolAndTertiaryAlcohol_neverSuggestAliphaticOxidation() {
        // Phenol
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val phenolMol = SynthesisMolecule(
            atoms = ringAtoms + SynthesisAtom(7, "O", 0f, 10f),
            bonds = ringBonds + SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE)
        )
        val pReport = ElectronicSiteEngine.analyze(phenolMol)
        val phenol = pReport.functionalGroupReport.groups.single { it.type == FunctionalGroupType.PHENOL }
        val pOptions = CarbonylOxygenRules.rulesForGroup(phenol, pReport)

        assertTrue("Phenol must not suggest DMP/PCC oxidation", pOptions.none {
            it.primaryReagent.contains("DMP", ignoreCase = true) ||
                it.primaryReagent.contains("PCC", ignoreCase = true) ||
                it.compatibilityClass == ReagentCompatibilityClass.MILD_OXIDANT_DMP_SWERN ||
                it.title.contains("Oxidation", ignoreCase = true)
        })
        assertTrue(pOptions.any { it.compatibilityClass == ReagentCompatibilityClass.MILD_BASE_K2CO3 })

        // tert-Butanol (3° Alcohol)
        val tBuOH = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", -10f, 0f),
                SynthesisAtom(3, "C", 10f, 0f),
                SynthesisAtom(4, "C", 0f, -10f),
                SynthesisAtom(5, "O", 0f, 10f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 1, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 1, 4, SynthesisBondOrder.SINGLE),
                SynthesisBond(4, 1, 5, SynthesisBondOrder.SINGLE)
            )
        )
        val tbReport = ElectronicSiteEngine.analyze(tBuOH)
        val alcohol3 = tbReport.functionalGroupReport.groups.single { it.type == FunctionalGroupType.TERTIARY_ALCOHOL }
        val tbOptions = CarbonylOxygenRules.rulesForGroup(alcohol3, tbReport)

        assertTrue("3° Alcohol must NEVER suggest oxidation to ketone/aldehyde", tbOptions.none {
            it.compatibilityClass == ReagentCompatibilityClass.MILD_OXIDANT_DMP_SWERN ||
                it.compatibilityClass == ReagentCompatibilityClass.STRONG_OXIDANT_JONES_KMNO4 ||
                it.productSummary.contains("Ketone", ignoreCase = true) ||
                it.productSummary.contains("Aldehyde", ignoreCase = true)
        })
        assertTrue(tbOptions.any { it.id == "oh3_dehyd" })
        assertTrue(tbOptions.any { it.id == "oh3_sn1_hal" })
    }

    @Test
    fun conjugatedEnone_returnsLuche12AndGilman14Addition() {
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
        val report = ElectronicSiteEngine.analyze(mvk)
        val ketone = report.functionalGroupReport.groups.single { it.type == FunctionalGroupType.KETONE }
        val options = CarbonylOxygenRules.rulesForGroup(ketone, report)

        val luche = options.firstOrNull { it.compatibilityClass == ReagentCompatibilityClass.LUCHE_NABH4_CECL3 }
        val gilman = options.firstOrNull { it.compatibilityClass == ReagentCompatibilityClass.GILMAN_CUPRATE }
        val epox = options.firstOrNull { it.compatibilityClass == ReagentCompatibilityClass.NUCLEOPHILIC_EPOXIDATION_H2O2_OH }

        assertNotNull("Expected Luche 1,2-Reduction on enone", luche)
        assertNotNull("Expected Gilman 1,4-Addition on enone", gilman)
        assertNotNull("Expected nucleophilic epoxidation on enone", epox)
        assertTrue(luche!!.title.contains("Luche", ignoreCase = true))
        assertTrue(gilman!!.title.contains("1,4", ignoreCase = true))
    }

    @Test
    fun acetal_returnsAcidDeprotectionAndNotesBaseStability() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val acetalMol = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "C", 0f, 10f),
                SynthesisAtom(8, "O", -8f, 18f),
                SynthesisAtom(9, "C", -5f, 28f),
                SynthesisAtom(10, "C", 5f, 28f),
                SynthesisAtom(11, "O", 8f, 18f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.SINGLE),
                SynthesisBond(9, 8, 9, SynthesisBondOrder.SINGLE),
                SynthesisBond(10, 9, 10, SynthesisBondOrder.SINGLE),
                SynthesisBond(11, 10, 11, SynthesisBondOrder.SINGLE),
                SynthesisBond(12, 11, 7, SynthesisBondOrder.SINGLE)
            )
        )
        val report = ElectronicSiteEngine.analyze(acetalMol)
        val acetal = report.functionalGroupReport.groups.single { it.type == FunctionalGroupType.ACETAL }
        val options = CarbonylOxygenRules.rulesForGroup(acetal, report)

        val deprot = options.single()
        assertEquals(ReagentCompatibilityClass.STRONG_ACID_H2SO4, deprot.compatibilityClass)
        assertTrue(deprot.primaryReagent.contains("H₃O⁺"))
        val note = deprot.regioOrStereoNote.orEmpty()
        assertTrue("Expected stability to bases noted: $note", note.contains("bases", ignoreCase = true))
        assertTrue("Expected stability to hydrides/Grignards noted: $note", note.contains("hydrides", ignoreCase = true))
    }

    @Test
    fun carboxylicAcid_explicitlyBlocksNaBH4() {
        val aceticAcid = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", 10f, 0f),
                SynthesisAtom(3, "O", 10f, -10f),
                SynthesisAtom(4, "O", 20f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.DOUBLE),
                SynthesisBond(3, 2, 4, SynthesisBondOrder.SINGLE)
            )
        )
        val report = ElectronicSiteEngine.analyze(aceticAcid)
        val acid = report.functionalGroupReport.groups.single { it.type == FunctionalGroupType.CARBOXYLIC_ACID }
        val options = CarbonylOxygenRules.rulesForGroup(acid, report)

        val nabh4 = options.firstOrNull { it.compatibilityClass == ReagentCompatibilityClass.MILD_HYDRIDE_NABH4 }
        assertNotNull(nabh4)
        assertEquals(FeasibilityLevel.UNFAVORABLE_BLOCKED, nabh4!!.intrinsicFeasibility)
    }
}
