package com.example

import com.example.ui.calculators.synthesisexplorer.Hybridization
import com.example.ui.calculators.synthesisexplorer.MolecularPerceptionEngine
import com.example.ui.calculators.synthesisexplorer.SiteDetectorEngine
import com.example.ui.calculators.synthesisexplorer.SiteType
import com.example.ui.calculators.synthesisexplorer.SynthesisAtom
import com.example.ui.calculators.synthesisexplorer.SynthesisBond
import com.example.ui.calculators.synthesisexplorer.SynthesisBondOrder
import com.example.ui.calculators.synthesisexplorer.SynthesisMolecule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MolecularPerceptionEngineTest {

    @Test
    fun kekuleBenzene_isAromaticWithZeroLocalizedAlkenesAndFormulaC6H6() {
        val atoms = (1..6).map { SynthesisAtom(it, "C", it * 10f, 0f) }
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
            SynthesisBond(3, 3, 4, SynthesisBondOrder.DOUBLE),
            SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
            SynthesisBond(5, 5, 6, SynthesisBondOrder.DOUBLE),
            SynthesisBond(6, 6, 1, SynthesisBondOrder.SINGLE)
        )
        val mol = SynthesisMolecule(atoms, bonds, title = "Benzene")
        val perceived = MolecularPerceptionEngine.perceive(mol)

        assertEquals(1, perceived.rings.size)
        val ring = perceived.rings.single()
        assertEquals(6, ring.size)
        assertTrue("Expected benzene ring to be aromatic", ring.isAromatic)
        assertFalse("Benzene is not a heterocycle", ring.isHeterocycle)
        assertEquals(0, perceived.localizedAlkeneBonds.size)
        assertEquals("C₆H₆", perceived.molecularFormulaUnicode)
        assertEquals(78.114, perceived.molarMass, 0.05)
        assertTrue("Expected zero valence warnings for benzene", perceived.valenceWarnings.isEmpty())
        assertTrue(perceived.atoms.all { it.isAromatic && it.implicitHydrogens == 1 && it.hybridization == Hybridization.SP2 })

        // Verify SiteDetectorEngine never emits a localized ALKENE for Kekulé benzene
        val sites = SiteDetectorEngine.detectSites(mol)
        assertTrue("Benzene must not trigger ALKENE site", sites.none { it.siteType == SiteType.ALKENE })
    }

    @Test
    fun aromaticHeterocycles_pyridineFuranThiophenePyrrole_haveExactImplicitHydrogens() {
        // Pyridine: C5H5N
        val pyridine = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "N", 0f, 0f),
                SynthesisAtom(2, "C", 1f, 0f),
                SynthesisAtom(3, "C", 2f, 0f),
                SynthesisAtom(4, "C", 3f, 0f),
                SynthesisAtom(5, "C", 4f, 0f),
                SynthesisAtom(6, "C", 5f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 3, 4, SynthesisBondOrder.DOUBLE),
                SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
                SynthesisBond(5, 5, 6, SynthesisBondOrder.DOUBLE),
                SynthesisBond(6, 6, 1, SynthesisBondOrder.SINGLE)
            )
        )
        val pPyr = MolecularPerceptionEngine.perceive(pyridine)
        assertEquals("C₅H₅N", pPyr.molecularFormulaUnicode)
        assertEquals(1, pPyr.aromaticRings.size)
        assertEquals(0, pPyr.atomById(1)?.implicitHydrogens)
        assertEquals(0, pPyr.localizedAlkeneBonds.size)
        assertTrue(pPyr.valenceWarnings.isEmpty())

        // Furan: C4H4O
        val furan = fiveMemberedHeterocycle("O")
        val pFur = MolecularPerceptionEngine.perceive(furan)
        assertEquals("C₄H₄O", pFur.molecularFormulaUnicode)
        assertEquals(1, pFur.aromaticRings.size)
        assertTrue(pFur.aromaticRings.single().isHeterocycle)
        assertEquals(0, pFur.atomById(1)?.implicitHydrogens)
        assertTrue(pFur.atomById(1)?.isLonePairDonorToAromatic == true)
        assertEquals(Hybridization.SP2, pFur.atomById(1)?.hybridization)
        assertEquals(0, pFur.localizedAlkeneBonds.size)
        assertTrue(pFur.valenceWarnings.isEmpty())

        // Thiophene: C4H4S
        val thiophene = fiveMemberedHeterocycle("S")
        val pThi = MolecularPerceptionEngine.perceive(thiophene)
        assertEquals("C₄H₄S", pThi.molecularFormulaUnicode)
        assertEquals(1, pThi.aromaticRings.size)
        assertEquals(0, pThi.atomById(1)?.implicitHydrogens)
        assertTrue(pThi.atomById(1)?.isLonePairDonorToAromatic == true)
        assertEquals(0, pThi.localizedAlkeneBonds.size)
        assertTrue(pThi.valenceWarnings.isEmpty())

        // Pyrrole: C4H5N (NH has 1 implicit H!)
        val pyrrole = fiveMemberedHeterocycle("N")
        val pPyrr = MolecularPerceptionEngine.perceive(pyrrole)
        assertEquals("C₄H₅N", pPyrr.molecularFormulaUnicode)
        assertEquals(1, pPyrr.aromaticRings.size)
        assertEquals(1, pPyrr.atomById(1)?.implicitHydrogens)
        assertTrue(pPyrr.atomById(1)?.isLonePairDonorToAromatic == true)
        assertEquals(Hybridization.SP2, pPyrr.atomById(1)?.hybridization)
        assertEquals(0, pPyrr.localizedAlkeneBonds.size)
        assertTrue(pPyrr.valenceWarnings.isEmpty())

        // Pyrrole drawn with explicit AROMATIC bonds must also give C4H5N and NH = 1 implicit H
        val pyrroleArom = SynthesisMolecule(
            atoms = pyrrole.atoms,
            bonds = pyrrole.bonds.map { it.copy(order = SynthesisBondOrder.AROMATIC) }
        )
        val pPyrrArom = MolecularPerceptionEngine.perceive(pyrroleArom)
        assertEquals("C₄H₅N", pPyrrArom.molecularFormulaUnicode)
        assertEquals(1, pPyrrArom.atomById(1)?.implicitHydrogens)
        assertTrue(pPyrrArom.valenceWarnings.isEmpty())
    }

    @Test
    fun naphthalene_detectsTwoFusedAromaticRingsAndJunctionCarbons() {
        // Symmetric Kekulé form where fusion bond 5-6 is SINGLE
        val atoms = (1..10).map { SynthesisAtom(it, "C", it * 10f, 0f) }
        val bonds = listOf(
            // Ring A: 1-2-3-4-5-6
            SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
            SynthesisBond(3, 3, 4, SynthesisBondOrder.DOUBLE),
            SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
            SynthesisBond(5, 5, 6, SynthesisBondOrder.SINGLE),
            SynthesisBond(6, 6, 1, SynthesisBondOrder.SINGLE),
            // Ring B: 5-6-7-8-9-10
            SynthesisBond(7, 6, 7, SynthesisBondOrder.DOUBLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.SINGLE),
            SynthesisBond(9, 8, 9, SynthesisBondOrder.DOUBLE),
            SynthesisBond(10, 9, 10, SynthesisBondOrder.SINGLE),
            SynthesisBond(11, 10, 5, SynthesisBondOrder.DOUBLE)
        )
        val p = MolecularPerceptionEngine.perceive(SynthesisMolecule(atoms, bonds, title = "Naphthalene"))

        assertEquals("C₁₀H₈", p.molecularFormulaUnicode)
        assertEquals(128.174, p.molarMass, 0.05)
        assertEquals(2, p.rings.size)
        assertEquals(2, p.aromaticRings.size)
        assertTrue(p.aromaticRings.all { it.size == 6 && it.isFused })
        assertEquals(0, p.localizedAlkeneBonds.size)
        assertTrue("Naphthalene must have zero valence warnings: ${p.valenceWarnings}", p.valenceWarnings.isEmpty())

        val junctions = p.atoms.filter { it.isFusedRingJunction }
        assertEquals(2, junctions.size)
        assertTrue(junctions.all { it.implicitHydrogens == 0 && it.ringIds.size == 2 })

        val outer = p.atoms.filter { !it.isFusedRingJunction }
        assertEquals(8, outer.size)
        assertTrue(outer.all { it.implicitHydrogens == 1 && it.isAromatic })
    }

    @Test
    fun nitrobenzene_bothPentavalentAndDipolarForms_parseWithZeroWarnings() {
        val ringAtoms = (1..6).map { SynthesisAtom(it, "C", it * 10f, 0f) }
        val ringBonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
            SynthesisBond(3, 3, 4, SynthesisBondOrder.DOUBLE),
            SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
            SynthesisBond(5, 5, 6, SynthesisBondOrder.DOUBLE),
            SynthesisBond(6, 6, 1, SynthesisBondOrder.SINGLE)
        )

        // Form 1: Ph-N(=O)=O
        val pentavalent = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "N", 0f, 10f, formalCharge = 0),
                SynthesisAtom(8, "O", -10f, 20f, formalCharge = 0),
                SynthesisAtom(9, "O", 10f, 20f, formalCharge = 0)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
                SynthesisBond(9, 7, 9, SynthesisBondOrder.DOUBLE)
            )
        )
        val pPenta = MolecularPerceptionEngine.perceive(pentavalent)
        assertEquals("C₆H₅NO₂", pPenta.molecularFormulaUnicode)
        assertEquals(1, pPenta.aromaticRings.size)
        assertEquals(0, pPenta.atomById(7)?.implicitHydrogens)
        assertEquals(Hybridization.SP2, pPenta.atomById(7)?.hybridization)
        assertTrue("Pentavalent nitro must have zero warnings: ${pPenta.valenceWarnings}", pPenta.valenceWarnings.isEmpty())

        // Form 2: Ph-[N+](=O)[O-]
        val dipolar = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "N", 0f, 10f, formalCharge = 1),
                SynthesisAtom(8, "O", -10f, 20f, formalCharge = 0),
                SynthesisAtom(9, "O", 10f, 20f, formalCharge = -1)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
                SynthesisBond(9, 7, 9, SynthesisBondOrder.SINGLE)
            )
        )
        val pDip = MolecularPerceptionEngine.perceive(dipolar)
        assertEquals("C₆H₅NO₂", pDip.molecularFormulaUnicode)
        assertEquals(1, pDip.aromaticRings.size)
        assertEquals(0, pDip.atomById(7)?.implicitHydrogens)
        assertEquals(0, pDip.atomById(8)?.implicitHydrogens)
        assertEquals(0, pDip.atomById(9)?.implicitHydrogens)
        assertTrue("Dipolar nitro must have zero warnings: ${pDip.valenceWarnings}", pDip.valenceWarnings.isEmpty())
    }

    @Test
    fun valenceWarnings_flagPentavalentCarbonTrivalentNeutralOxygenAndDivalentHalogen() {
        // 5-bonded carbon
        val pentacarbon = SynthesisMolecule(
            atoms = (1..6).map { SynthesisAtom(it, "C", it * 10f, 0f) },
            bonds = (2..6).mapIndexed { idx, id -> SynthesisBond(idx + 1, 1, id, SynthesisBondOrder.SINGLE) }
        )
        val pC = MolecularPerceptionEngine.perceive(pentacarbon)
        assertTrue("Expected valence warning for 5-bonded carbon", pC.valenceWarnings.any { it.atomId == 1 && it.element == "C" })
        assertTrue(pC.valenceWarnings.first().message.contains("5 bonds"))

        // 3-bonded neutral oxygen
        val badO = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "O", 0f, 0f, formalCharge = 0),
                SynthesisAtom(2, "C", 1f, 0f),
                SynthesisAtom(3, "C", -1f, 0f),
                SynthesisAtom(4, "C", 0f, 1f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 1, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 1, 4, SynthesisBondOrder.SINGLE)
            )
        )
        assertTrue(MolecularPerceptionEngine.perceive(badO).valenceWarnings.any { it.atomId == 1 && it.element == "O" })

        // 2-bonded neutral chlorine
        val badCl = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "cl", 0f, 0f, formalCharge = 0), // also tests normalization!
                SynthesisAtom(2, "C", 1f, 0f),
                SynthesisAtom(3, "C", -1f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 1, 3, SynthesisBondOrder.SINGLE)
            )
        )
        val pCl = MolecularPerceptionEngine.perceive(badCl)
        assertEquals("Cl", pCl.atomById(1)?.element)
        assertTrue(pCl.valenceWarnings.any { it.atomId == 1 && it.element == "Cl" })
    }

    @Test
    fun edgeCases_fusedIndoleNonAromaticCyclohexadieneAndMultiFragmentSalt() {
        // Indole: C8H7N (fused 6 + 5 aromatic)
        val indole = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", 1f, 0f),
                SynthesisAtom(3, "C", 2f, 0f),
                SynthesisAtom(4, "C", 3f, 0f),
                SynthesisAtom(5, "C", 4f, 0f), // junction C3a
                SynthesisAtom(6, "C", 5f, 0f), // junction C7a
                SynthesisAtom(7, "N", 6f, 0f), // NH
                SynthesisAtom(8, "C", 7f, 0f), // C2
                SynthesisAtom(9, "C", 8f, 0f)  // C3
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 3, 4, SynthesisBondOrder.DOUBLE),
                SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
                SynthesisBond(5, 5, 6, SynthesisBondOrder.DOUBLE),
                SynthesisBond(6, 6, 1, SynthesisBondOrder.SINGLE),
                SynthesisBond(7, 6, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.SINGLE),
                SynthesisBond(9, 8, 9, SynthesisBondOrder.DOUBLE),
                SynthesisBond(10, 9, 5, SynthesisBondOrder.SINGLE)
            )
        )
        val pIndole = MolecularPerceptionEngine.perceive(indole)
        assertEquals(2, pIndole.aromaticRings.size)
        assertEquals(1, pIndole.atomById(7)?.implicitHydrogens)
        assertEquals("C₈H₇N", pIndole.molecularFormulaUnicode)
        assertTrue(pIndole.valenceWarnings.isEmpty())

        // 1,3-Cyclohexadiene is NOT aromatic (2 localized alkenes!)
        val chd = SynthesisMolecule(
            atoms = (1..6).map { SynthesisAtom(it, "C", it * 10f, 0f) },
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 3, 4, SynthesisBondOrder.DOUBLE),
                SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
                SynthesisBond(5, 5, 6, SynthesisBondOrder.SINGLE),
                SynthesisBond(6, 6, 1, SynthesisBondOrder.SINGLE)
            )
        )
        val pChd = MolecularPerceptionEngine.perceive(chd)
        assertEquals(1, pChd.rings.size)
        assertEquals(0, pChd.aromaticRings.size)
        assertEquals(2, pChd.localizedAlkeneBonds.size)
        assertEquals("C₆H₈", pChd.molecularFormulaUnicode)

        // Multi-fragment drawing (e.g., acetate + Na+) keeps all fragments and counts fragmentCount == 2
        val salt = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", 1f, 0f),
                SynthesisAtom(3, "O", 2f, 0f),
                SynthesisAtom(4, "O", 2f, 1f, formalCharge = -1),
                SynthesisAtom(5, "na", 10f, 10f, formalCharge = 1)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.DOUBLE),
                SynthesisBond(3, 2, 4, SynthesisBondOrder.SINGLE)
            )
        )
        val pSalt = MolecularPerceptionEngine.perceive(salt)
        assertEquals(2, pSalt.fragmentCount)
        assertEquals("Na", pSalt.atomById(5)?.element)
        assertEquals(0, pSalt.atomById(5)?.implicitHydrogens)
    }

    private fun fiveMemberedHeterocycle(heteroElement: String): SynthesisMolecule =
        SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, heteroElement, 0f, 0f),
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
}
