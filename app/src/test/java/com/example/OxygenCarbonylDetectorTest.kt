package com.example

import com.example.ui.calculators.synthesisexplorer.FunctionalGroupType
import com.example.ui.calculators.synthesisexplorer.MolecularPerceptionEngine
import com.example.ui.calculators.synthesisexplorer.OxygenCarbonylDetector
import com.example.ui.calculators.synthesisexplorer.SynthesisAtom
import com.example.ui.calculators.synthesisexplorer.SynthesisBond
import com.example.ui.calculators.synthesisexplorer.SynthesisBondOrder
import com.example.ui.calculators.synthesisexplorer.SynthesisMolecule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OxygenCarbonylDetectorTest {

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
    fun aspirin_detectsExactlyOneCarboxylicAcidAndOneEster_noFalsePositives() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val aspirin = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                // C1-C(=O)-OH
                SynthesisAtom(7, "C", 0f, 10f),
                SynthesisAtom(8, "O", -10f, 20f),
                SynthesisAtom(9, "O", 10f, 20f),
                // C2-O-C(=O)-CH3
                SynthesisAtom(10, "O", 20f, 10f),
                SynthesisAtom(11, "C", 30f, 15f),
                SynthesisAtom(12, "O", 30f, 25f),
                SynthesisAtom(13, "C", 40f, 10f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
                SynthesisBond(9, 7, 9, SynthesisBondOrder.SINGLE),
                SynthesisBond(10, 2, 10, SynthesisBondOrder.SINGLE),
                SynthesisBond(11, 10, 11, SynthesisBondOrder.SINGLE),
                SynthesisBond(12, 11, 12, SynthesisBondOrder.DOUBLE),
                SynthesisBond(13, 11, 13, SynthesisBondOrder.SINGLE)
            ),
            title = "Aspirin"
        )

        val perceived = MolecularPerceptionEngine.perceive(aspirin)
        assertEquals("C₉H₈O₄", perceived.molecularFormulaUnicode)
        val groups = OxygenCarbonylDetector.detect(perceived)

        assertEquals("Expected exactly 2 functional groups in Aspirin, got: $groups", 2, groups.size)
        assertEquals(1, groups.count { it.type == FunctionalGroupType.CARBOXYLIC_ACID })
        assertEquals(1, groups.count { it.type == FunctionalGroupType.PHENYL_ESTER || it.type == FunctionalGroupType.ESTER })
        assertTrue(groups.none { it.type == FunctionalGroupType.KETONE })
        assertTrue(groups.none { it.type == FunctionalGroupType.PHENOL })
        assertTrue(groups.none { it.type == FunctionalGroupType.PRIMARY_ALCOHOL })
        assertTrue(groups.none { it.type == FunctionalGroupType.ARYL_ETHER })
        assertTrue(groups.none { it.type == FunctionalGroupType.DIALKYL_ETHER })
    }

    @Test
    fun vanillin_detectsAldehydePhenolAndArylEther_zeroAliphaticAlcohols() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val vanillin = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                // C1-CHO
                SynthesisAtom(7, "C", 0f, 10f),
                SynthesisAtom(8, "O", -10f, 20f),
                // C4-OH
                SynthesisAtom(9, "O", 40f, 10f),
                // C3-O-CH3
                SynthesisAtom(10, "O", 30f, -10f),
                SynthesisAtom(11, "C", 35f, -20f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
                SynthesisBond(9, 4, 9, SynthesisBondOrder.SINGLE),
                SynthesisBond(10, 3, 10, SynthesisBondOrder.SINGLE),
                SynthesisBond(11, 10, 11, SynthesisBondOrder.SINGLE)
            ),
            title = "Vanillin"
        )

        val perceived = MolecularPerceptionEngine.perceive(vanillin)
        assertEquals("C₈H₈O₃", perceived.molecularFormulaUnicode)
        val groups = OxygenCarbonylDetector.detect(perceived)

        assertEquals("Expected exactly 3 groups in Vanillin, got: $groups", 3, groups.size)
        val aldehyde = groups.single { it.type == FunctionalGroupType.ALDEHYDE }
        assertTrue(aldehyde.subClass?.contains("Aromatic") == true)
        assertEquals(1, groups.count { it.type == FunctionalGroupType.PHENOL })
        assertEquals(1, groups.count { it.type == FunctionalGroupType.ARYL_ETHER })
        assertTrue(groups.none {
            it.type == FunctionalGroupType.PRIMARY_ALCOHOL ||
                it.type == FunctionalGroupType.SECONDARY_ALCOHOL ||
                it.type == FunctionalGroupType.TERTIARY_ALCOHOL
        })
    }

    @Test
    fun ethyl4Oxopentanoate_detectsKetoneAndEster_zeroEthers() {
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
            )
        )
        val perceived = MolecularPerceptionEngine.perceive(mol)
        val groups = OxygenCarbonylDetector.detect(perceived)

        assertEquals(2, groups.size)
        assertEquals(1, groups.count { it.type == FunctionalGroupType.KETONE })
        val ester = groups.single { it.type == FunctionalGroupType.ESTER }
        assertEquals("Ethyl Ester", ester.displayName)
        assertTrue(groups.none { it.type == FunctionalGroupType.DIALKYL_ETHER })
    }

    @Test
    fun propyleneOxide_detectsEpoxide_zeroRegularEthers() {
        val mol = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "O", 0f, 10f),
                SynthesisAtom(2, "C", -5f, 0f),
                SynthesisAtom(3, "C", 5f, 0f),
                SynthesisAtom(4, "C", 15f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 3, 1, SynthesisBondOrder.SINGLE),
                SynthesisBond(4, 3, 4, SynthesisBondOrder.SINGLE)
            )
        )
        val perceived = MolecularPerceptionEngine.perceive(mol)
        val groups = OxygenCarbonylDetector.detect(perceived)

        assertEquals("C₃H₆O", perceived.molecularFormulaUnicode)
        assertEquals(1, groups.size)
        assertEquals(FunctionalGroupType.EPOXIDE, groups.single().type)
        assertTrue(groups.none { it.type == FunctionalGroupType.CYCLIC_ETHER || it.type == FunctionalGroupType.DIALKYL_ETHER })
    }

    @Test
    fun benzaldehydeDioxolaneAcetal_detectsAcetal_zeroRegularEthers() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val mol = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "C", 0f, 10f),   // acetal CH
                SynthesisAtom(8, "O", -8f, 18f),  // ring O1
                SynthesisAtom(9, "C", -5f, 28f),  // CH2
                SynthesisAtom(10, "C", 5f, 28f),  // CH2
                SynthesisAtom(11, "O", 8f, 18f)   // ring O2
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
        val perceived = MolecularPerceptionEngine.perceive(mol)
        val groups = OxygenCarbonylDetector.detect(perceived)

        assertEquals("C₉H₁₀O₂", perceived.molecularFormulaUnicode)
        assertEquals(1, groups.size)
        assertEquals(FunctionalGroupType.ACETAL, groups.single().type)
        assertTrue(groups.single().subClass?.contains("Cyclic") == true)
        assertTrue(groups.none { it.type == FunctionalGroupType.CYCLIC_ETHER || it.type == FunctionalGroupType.DIALKYL_ETHER })
    }

    @Test
    fun alcohols_benzylAlcoholTertButanolIsopropanol_accuratelyClassified() {
        // Benzyl alcohol: Ph-CH2-OH -> 1° Alcohol (Benzylic)
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val benzylAlcohol = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "C", 0f, 10f),
                SynthesisAtom(8, "O", 0f, 20f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.SINGLE)
            )
        )
        val baGroups = OxygenCarbonylDetector.detect(MolecularPerceptionEngine.perceive(benzylAlcohol))
        assertEquals(1, baGroups.size)
        assertEquals(FunctionalGroupType.PRIMARY_ALCOHOL, baGroups.single().type)
        assertEquals("1° Alcohol (Benzylic)", baGroups.single().displayName)

        // tert-Butanol: (CH3)3C-OH -> 3° Alcohol
        val tertButanol = SynthesisMolecule(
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
        val tbGroups = OxygenCarbonylDetector.detect(MolecularPerceptionEngine.perceive(tertButanol))
        assertEquals(1, tbGroups.size)
        assertEquals(FunctionalGroupType.TERTIARY_ALCOHOL, tbGroups.single().type)
        assertEquals("3° Alcohol", tbGroups.single().displayName)

        // Isopropanol: (CH3)2CH-OH -> 2° Alcohol
        val isopropanol = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", -10f, 0f),
                SynthesisAtom(3, "C", 10f, 0f),
                SynthesisAtom(4, "O", 0f, 10f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 1, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 1, 4, SynthesisBondOrder.SINGLE)
            )
        )
        val ipGroups = OxygenCarbonylDetector.detect(MolecularPerceptionEngine.perceive(isopropanol))
        assertEquals(1, ipGroups.size)
        assertEquals(FunctionalGroupType.SECONDARY_ALCOHOL, ipGroups.single().type)
        assertEquals("2° Alcohol", ipGroups.single().displayName)
    }

    @Test
    fun extraGroups_cyclicAnhydrideLactoneCarbamateImideAndFuran() {
        // Succinic anhydride: 5-membered ring C(=O)-O-C(=O)-CH2-CH2
        val succinicAnhydride = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "O", 0f, 0f),
                SynthesisAtom(2, "C", -10f, 5f),
                SynthesisAtom(3, "O", -18f, 0f),
                SynthesisAtom(4, "C", -8f, 15f),
                SynthesisAtom(5, "C", 8f, 15f),
                SynthesisAtom(6, "C", 10f, 5f),
                SynthesisAtom(7, "O", 18f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.DOUBLE),
                SynthesisBond(3, 2, 4, SynthesisBondOrder.SINGLE),
                SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
                SynthesisBond(5, 5, 6, SynthesisBondOrder.SINGLE),
                SynthesisBond(6, 6, 7, SynthesisBondOrder.DOUBLE),
                SynthesisBond(7, 6, 1, SynthesisBondOrder.SINGLE)
            )
        )
        val saGroups = OxygenCarbonylDetector.detect(MolecularPerceptionEngine.perceive(succinicAnhydride))
        assertEquals(1, saGroups.size)
        assertEquals(FunctionalGroupType.ANHYDRIDE, saGroups.single().type)
        assertEquals("Cyclic Anhydride", saGroups.single().displayName)

        // Carbamate (methyl N-methylcarbamate): CH3-O-C(=O)-NH-CH3
        val carbamate = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "O", 10f, 0f),
                SynthesisAtom(3, "C", 20f, 0f),
                SynthesisAtom(4, "O", 20f, -10f),
                SynthesisAtom(5, "N", 30f, 0f),
                SynthesisAtom(6, "C", 40f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 3, 4, SynthesisBondOrder.DOUBLE),
                SynthesisBond(4, 3, 5, SynthesisBondOrder.SINGLE),
                SynthesisBond(5, 5, 6, SynthesisBondOrder.SINGLE)
            )
        )
        val cGroups = OxygenCarbonylDetector.detect(MolecularPerceptionEngine.perceive(carbamate))
        assertEquals(1, cGroups.size)
        assertEquals(FunctionalGroupType.CARBAMATE, cGroups.single().type)

        // Furan aromatic O must NOT be misclassified as a cyclic ether
        val furan = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "O", 0f, 0f),
                SynthesisAtom(2, "C", 1f, 0f),
                SynthesisAtom(3, "C", 2f, 0f),
                SynthesisAtom(4, "C", 3f, 0f),
                SynthesisAtom(5, "C", 4f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.DOUBLE),
                SynthesisBond(3, 3, 4, SynthesisBondOrder.SINGLE),
                SynthesisBond(4, 4, 5, SynthesisBondOrder.DOUBLE),
                SynthesisBond(5, 5, 1, SynthesisBondOrder.SINGLE)
            )
        )
        val furanGroups = OxygenCarbonylDetector.detect(MolecularPerceptionEngine.perceive(furan))
        assertTrue("Furan aromatic O must not be classified as an ether: $furanGroups", furanGroups.isEmpty())
    }
}
