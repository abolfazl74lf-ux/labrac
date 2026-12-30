package com.example

import com.example.ui.calculators.synthesisexplorer.ChReactivityType
import com.example.ui.calculators.synthesisexplorer.EasFavoredLevel
import com.example.ui.calculators.synthesisexplorer.ElectronicSiteEngine
import com.example.ui.calculators.synthesisexplorer.RingElectronicState
import com.example.ui.calculators.synthesisexplorer.StericHindrance
import com.example.ui.calculators.synthesisexplorer.SynthesisAtom
import com.example.ui.calculators.synthesisexplorer.SynthesisBond
import com.example.ui.calculators.synthesisexplorer.SynthesisBondOrder
import com.example.ui.calculators.synthesisexplorer.SynthesisMolecule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElectronicSiteEngineTest {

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
    fun methylVinylKetone_detectsMichaelAcceptorBetaCarbonAndAlphaCh() {
        // CH2(1)=CH(2)-C(3)(=O(4))-CH3(5)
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
            ),
            title = "Methyl Vinyl Ketone"
        )
        val report = ElectronicSiteEngine.analyze(mvk)
        assertEquals(1, report.michaelAcceptors.size)
        val michael = report.michaelAcceptors.single()
        assertEquals(2, michael.alphaCarbonId)
        assertEquals(1, michael.betaCarbonId)
        assertTrue(1 in report.michaelBetaAtomIds)
        assertTrue(3 in report.conjugatedCarbonylAtomIds)

        val alphaCh = report.chSites.firstOrNull { it.atomId == 5 }
        assertNotNull("Expected α-Acidic C-H on methyl group (id=5)", alphaCh)
        assertEquals(ChReactivityType.ALPHA_ACIDIC_CH, alphaCh!!.type)
        assertTrue(alphaCh.estimatedPkaRange.contains("19"))
    }

    @Test
    fun fourNitrophenol_ohDominatesDirectingAndNitroBlocksFriedelCrafts() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val mol = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "O", 0f, 10f),    // C1-OH (Tier +3)
                SynthesisAtom(8, "N", 40f, 10f),   // C4-NO2 (Tier -3)
                SynthesisAtom(9, "O", 35f, 20f),
                SynthesisAtom(10, "O", 45f, 20f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 4, 8, SynthesisBondOrder.SINGLE),
                SynthesisBond(9, 8, 9, SynthesisBondOrder.DOUBLE),
                SynthesisBond(10, 8, 10, SynthesisBondOrder.DOUBLE)
            ),
            title = "4-Nitrophenol"
        )
        val report = ElectronicSiteEngine.analyze(mol)
        val c2 = report.easPositions.single { it.atomId == 2 }
        val c6 = report.easPositions.single { it.atomId == 6 }
        val c3 = report.easPositions.single { it.atomId == 3 }
        val c5 = report.easPositions.single { it.atomId == 5 }

        assertEquals(EasFavoredLevel.MAJOR_FAVORED, c2.favoredLevel)
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, c6.favoredLevel)
        assertEquals(EasFavoredLevel.DISFAVORED, c3.favoredLevel)
        assertEquals(EasFavoredLevel.DISFAVORED, c5.favoredLevel)
        assertTrue("Friedel-Crafts must be blocked due to -NO2", c2.friedelCraftsBlocked)
        assertEquals("Phenol (Ar–OH)", report.mostAcidicProton?.groupLabel)
    }

    @Test
    fun metaXylene_c4c6MajorAndC2StericallyCrowded() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val mXylene = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "C", 0f, 10f),   // C1-CH3
                SynthesisAtom(8, "C", 20f, 10f)   // C3-CH3
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 3, 8, SynthesisBondOrder.SINGLE)
            ),
            title = "m-Xylene"
        )
        val report = ElectronicSiteEngine.analyze(mXylene)
        val c2 = report.easPositions.single { it.atomId == 2 }
        val c4 = report.easPositions.single { it.atomId == 4 }
        val c6 = report.easPositions.single { it.atomId == 6 }
        val c5 = report.easPositions.single { it.atomId == 5 }

        assertTrue("C2 must be flagged sterically crowded", c2.isStericallyCrowded)
        assertEquals(EasFavoredLevel.MINOR_COMPETING, c2.favoredLevel)
        assertTrue(c2.directingSummary.contains("Crowded", ignoreCase = true))

        assertFalse(c4.isStericallyCrowded)
        assertFalse(c6.isStericallyCrowded)
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, c4.favoredLevel)
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, c6.favoredLevel)
        assertEquals(EasFavoredLevel.DISFAVORED, c5.favoredLevel)
    }

    @Test
    fun diethylMalonate_centralCh2IsActiveMethylenePka13() {
        // EtO-C(=O)-CH2(5)-C(=O)-OEt
        val mol = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", 10f, 0f),
                SynthesisAtom(3, "O", 20f, 0f),
                SynthesisAtom(4, "C", 30f, 0f),
                SynthesisAtom(11, "O", 30f, -10f),
                SynthesisAtom(5, "C", 40f, 0f), // central active methylene CH2
                SynthesisAtom(6, "C", 50f, 0f),
                SynthesisAtom(12, "O", 50f, -10f),
                SynthesisAtom(7, "O", 60f, 0f),
                SynthesisAtom(8, "C", 70f, 0f),
                SynthesisAtom(9, "C", 80f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 3, 4, SynthesisBondOrder.SINGLE),
                SynthesisBond(4, 4, 11, SynthesisBondOrder.DOUBLE),
                SynthesisBond(5, 4, 5, SynthesisBondOrder.SINGLE),
                SynthesisBond(6, 5, 6, SynthesisBondOrder.SINGLE),
                SynthesisBond(7, 6, 12, SynthesisBondOrder.DOUBLE),
                SynthesisBond(8, 6, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(9, 7, 8, SynthesisBondOrder.SINGLE),
                SynthesisBond(10, 8, 9, SynthesisBondOrder.SINGLE)
            ),
            title = "Diethyl Malonate"
        )
        val report = ElectronicSiteEngine.analyze(mol)
        val ch2 = report.chSites.single { it.atomId == 5 }
        assertEquals(ChReactivityType.ACTIVE_METHYLENE_CH, ch2.type)
        assertTrue("Expected pKa ≈ 13, got: ${ch2.estimatedPkaRange}", ch2.estimatedPkaRange.contains("13"))
        assertEquals("Active Methylene C–H", report.mostAcidicProton?.groupLabel)
    }

    @Test
    fun neopentylBromide_flaggedStericallyHinderedDespitePrimaryDegree() {
        // (CH3)3C(2)-CH2(1)-Br(6)
        val mol = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),    // reactive -CH2-Br carbon
                SynthesisAtom(2, "C", 10f, 0f),   // quaternary beta carbon
                SynthesisAtom(3, "C", 20f, 10f),
                SynthesisAtom(4, "C", 20f, -10f),
                SynthesisAtom(5, "C", 10f, 15f),
                SynthesisAtom(6, "Br", -10f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 2, 4, SynthesisBondOrder.SINGLE),
                SynthesisBond(4, 2, 5, SynthesisBondOrder.SINGLE),
                SynthesisBond(5, 1, 6, SynthesisBondOrder.SINGLE)
            ),
            title = "Neopentyl Bromide"
        )
        val report = ElectronicSiteEngine.analyze(mol)
        assertEquals(StericHindrance.HINDERING_TERTIARY_OR_NEOPENTYL, report.stericByAtomId[1])
    }

    @Test
    fun heterocycles_indoleC3MajorEas_pyridineC3EasAndC2C4SnAr() {
        // Indole: N(7), C2(8) adjacent to N, C3(9) adjacent to C3a(5)
        val indole = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", 1f, 0f),
                SynthesisAtom(3, "C", 2f, 0f),
                SynthesisAtom(4, "C", 3f, 0f),
                SynthesisAtom(5, "C", 4f, 0f),
                SynthesisAtom(6, "C", 5f, 0f),
                SynthesisAtom(7, "N", 6f, 0f),
                SynthesisAtom(8, "C", 7f, 0f),
                SynthesisAtom(9, "C", 8f, 0f)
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
        val iReport = ElectronicSiteEngine.analyze(indole)
        val c3 = iReport.easPositions.single { it.atomId == 9 }
        val c2 = iReport.easPositions.single { it.atomId == 8 }
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, c3.favoredLevel)
        assertEquals("C3", c3.positionLabel)
        assertEquals(EasFavoredLevel.MINOR_COMPETING, c2.favoredLevel)

        // Pyridine: N(1), C2(2), C3(3), C4(4), C5(5), C6(6)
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
        val pReport = ElectronicSiteEngine.analyze(pyridine)
        val p2 = pReport.easPositions.single { it.atomId == 2 }
        val p3 = pReport.easPositions.single { it.atomId == 3 }
        val p4 = pReport.easPositions.single { it.atomId == 4 }
        assertEquals(RingElectronicState.ELECTRON_DEFICIENT_HETEROCYCLE, p2.ringElectronicState)
        assertTrue(p2.isSnArSite)
        assertTrue(p4.isSnArSite)
        assertFalse(p3.isSnArSite)
        assertEquals(EasFavoredLevel.SNAR_FAVORED, p2.favoredLevel)
        assertEquals(EasFavoredLevel.MINOR_COMPETING, p3.favoredLevel)
    }

    @Test
    fun butadiene_detectsConjugatedDiene() {
        val butadiene = SynthesisMolecule(
            atoms = (1..4).map { SynthesisAtom(it, "C", it * 10f, 0f) },
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
                SynthesisBond(3, 3, 4, SynthesisBondOrder.DOUBLE)
            )
        )
        val report = ElectronicSiteEngine.analyze(butadiene)
        assertEquals(1, report.conjugatedDienes.size)
        assertEquals(0, report.michaelAcceptors.size)
    }
}
