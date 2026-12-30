package com.example

import com.example.ui.calculators.synthesisexplorer.FunctionalGroupRegistryEngine
import com.example.ui.calculators.synthesisexplorer.FunctionalGroupType
import com.example.ui.calculators.synthesisexplorer.RingSystemType
import com.example.ui.calculators.synthesisexplorer.SynthesisAtom
import com.example.ui.calculators.synthesisexplorer.SynthesisBond
import com.example.ui.calculators.synthesisexplorer.SynthesisBondOrder
import com.example.ui.calculators.synthesisexplorer.SynthesisMolecule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FunctionalGroupRegistryTest {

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
    fun paracetamol_detectsPhenolSecondaryAmideAndBenzene_zeroFalsePositives() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val paracetamol = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "O", 0f, 10f),   // C1-OH (phenol)
                SynthesisAtom(8, "N", 40f, 10f),  // C4-NH-C(=O)-CH3
                SynthesisAtom(9, "C", 50f, 10f),
                SynthesisAtom(10, "O", 50f, 20f),
                SynthesisAtom(11, "C", 60f, 10f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 4, 8, SynthesisBondOrder.SINGLE),
                SynthesisBond(9, 8, 9, SynthesisBondOrder.SINGLE),
                SynthesisBond(10, 9, 10, SynthesisBondOrder.DOUBLE),
                SynthesisBond(11, 9, 11, SynthesisBondOrder.SINGLE)
            ),
            title = "Paracetamol"
        )

        val report = FunctionalGroupRegistryEngine.analyze(paracetamol)
        assertEquals("C₈H₉NO₂", report.perceivedMolecule.molecularFormulaUnicode)
        assertEquals("Expected exactly 2 groups, got: ${report.groups}", 2, report.groups.size)
        assertEquals(1, report.groups.count { it.type == FunctionalGroupType.PHENOL })
        assertEquals(1, report.groups.count { it.type == FunctionalGroupType.SECONDARY_AMIDE })
        assertEquals(1, report.aromaticRings.count { it.type == RingSystemType.BENZENE_RING })

        assertTrue(report.groups.none { it.type == FunctionalGroupType.KETONE })
        assertTrue(report.groups.none { it.type == FunctionalGroupType.ANILINE })
        assertTrue(report.groups.none {
            it.type == FunctionalGroupType.PRIMARY_ALCOHOL ||
                it.type == FunctionalGroupType.SECONDARY_ALCOHOL ||
                it.type == FunctionalGroupType.TERTIARY_ALCOHOL
        })
    }

    @Test
    fun fourBromostyrene_detectsArylHalideAndTerminalStyreneAlkene_zeroAlkylHalides() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val mol = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "Br", 40f, 10f),
                SynthesisAtom(8, "C", 0f, 10f),
                SynthesisAtom(9, "C", -10f, 15f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 4, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 1, 8, SynthesisBondOrder.SINGLE),
                SynthesisBond(9, 8, 9, SynthesisBondOrder.DOUBLE)
            ),
            title = "4-Bromostyrene"
        )

        val report = FunctionalGroupRegistryEngine.analyze(mol)
        assertEquals("C₈H₇Br", report.perceivedMolecule.molecularFormulaUnicode)
        assertEquals(2, report.groups.size)
        val arylHal = report.groups.single { it.type == FunctionalGroupType.ARYL_HALIDE }
        assertTrue(arylHal.displayName.contains("Br"))
        val alkene = report.groups.single { it.type == FunctionalGroupType.ALKENE }
        assertTrue("Expected Styrene tag in $alkene", alkene.displayName.contains("Styrene"))
        assertTrue(report.groups.none { it.type == FunctionalGroupType.ALKYL_HALIDE })
    }

    @Test
    fun halides_tertButylBenzylAndVinylBromide_accuratelyClassified() {
        // tert-Butyl bromide -> 3° Alkyl Halide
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
        val tBuReport = FunctionalGroupRegistryEngine.analyze(tBuBr)
        val tBuHal = tBuReport.groups.single()
        assertEquals(FunctionalGroupType.ALKYL_HALIDE, tBuHal.type)
        assertTrue(tBuHal.subClass?.contains("3°") == true)

        // Benzyl bromide -> 1° Alkyl Halide (Benzylic)
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val benzylBr = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "C", 0f, 10f),
                SynthesisAtom(8, "Br", 0f, 20f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.SINGLE)
            )
        )
        val bzReport = FunctionalGroupRegistryEngine.analyze(benzylBr)
        val bzHal = bzReport.groups.single()
        assertEquals(FunctionalGroupType.ALKYL_HALIDE, bzHal.type)
        assertTrue(bzHal.subClass?.contains("1°") == true)
        assertTrue(bzHal.subClass?.contains("Benzylic") == true)

        // Vinyl bromide -> Vinyl Halide
        val vinylBr = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "C", 10f, 0f),
                SynthesisAtom(3, "Br", 20f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE)
            )
        )
        val vReport = FunctionalGroupRegistryEngine.analyze(vinylBr)
        assertEquals(1, vReport.groups.count { it.type == FunctionalGroupType.VINYL_HALIDE })
        assertEquals(1, vReport.groups.count { it.type == FunctionalGroupType.ALKENE })
    }

    @Test
    fun fourNitrobenzonitrile_detectsAromaticNitroAndArylNitrile_zeroAminesAndAlkynes() {
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val mol = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                // C1-N(=O)=O
                SynthesisAtom(7, "N", 0f, 10f),
                SynthesisAtom(8, "O", -10f, 20f),
                SynthesisAtom(9, "O", 10f, 20f),
                // C4-C≡N
                SynthesisAtom(10, "C", 40f, 10f),
                SynthesisAtom(11, "N", 50f, 10f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
                SynthesisBond(9, 7, 9, SynthesisBondOrder.DOUBLE),
                SynthesisBond(10, 4, 10, SynthesisBondOrder.SINGLE),
                SynthesisBond(11, 10, 11, SynthesisBondOrder.TRIPLE)
            )
        )
        val report = FunctionalGroupRegistryEngine.analyze(mol)
        assertEquals(2, report.groups.size)
        val nitro = report.groups.single { it.type == FunctionalGroupType.NITRO }
        assertTrue(nitro.subClass?.contains("Aromatic") == true)
        val nitrile = report.groups.single { it.type == FunctionalGroupType.NITRILE }
        assertTrue(nitrile.subClass?.contains("Aryl") == true)
        assertTrue(report.groups.none { it.type == FunctionalGroupType.ANILINE || it.type == FunctionalGroupType.PRIMARY_AMINE })
        assertTrue(report.groups.none { it.type == FunctionalGroupType.TERMINAL_ALKYNE || it.type == FunctionalGroupType.INTERNAL_ALKYNE })
    }

    @Test
    fun heterocycles_indolePyridineAnd2Methylthiophene_zeroFalseAlkenesOrAmines() {
        // Indole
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
        val rIndole = FunctionalGroupRegistryEngine.analyze(indole)
        assertEquals(1, rIndole.aromaticRings.count { it.type == RingSystemType.INDOLE_RING })
        assertTrue("Indole must have zero false alkenes/amines: ${rIndole.groups}", rIndole.groups.isEmpty())

        // Pyridine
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
        val rPyr = FunctionalGroupRegistryEngine.analyze(pyridine)
        assertEquals(1, rPyr.aromaticRings.count { it.type == RingSystemType.PYRIDINE_RING })
        assertTrue("Pyridine must have zero false alkenes/amines: ${rPyr.groups}", rPyr.groups.isEmpty())

        // 2-Methylthiophene
        val methylThiophene = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "S", 0f, 0f),
                SynthesisAtom(2, "C", 1f, 0f),
                SynthesisAtom(3, "C", 2f, 0f),
                SynthesisAtom(4, "C", 3f, 0f),
                SynthesisAtom(5, "C", 4f, 0f),
                SynthesisAtom(6, "C", 1f, 10f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.DOUBLE),
                SynthesisBond(3, 3, 4, SynthesisBondOrder.SINGLE),
                SynthesisBond(4, 4, 5, SynthesisBondOrder.DOUBLE),
                SynthesisBond(5, 5, 1, SynthesisBondOrder.SINGLE),
                SynthesisBond(6, 2, 6, SynthesisBondOrder.SINGLE)
            )
        )
        val rThi = FunctionalGroupRegistryEngine.analyze(methylThiophene)
        assertEquals(1, rThi.aromaticRings.count { it.type == RingSystemType.THIOPHENE_RING })
        assertTrue("2-Methylthiophene must have zero false alkenes/thioethers: ${rThi.groups}", rThi.groups.isEmpty())
    }

    @Test
    fun extraGroups_sulfonamideBoronicAcidAndTerminalAlkyne() {
        // Methanesulfonamide: CH3-SO2-NH2
        val sulfonamide = SynthesisMolecule(
            atoms = listOf(
                SynthesisAtom(1, "C", 0f, 0f),
                SynthesisAtom(2, "S", 10f, 0f),
                SynthesisAtom(3, "O", 10f, 10f),
                SynthesisAtom(4, "O", 10f, -10f),
                SynthesisAtom(5, "N", 20f, 0f)
            ),
            bonds = listOf(
                SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
                SynthesisBond(2, 2, 3, SynthesisBondOrder.DOUBLE),
                SynthesisBond(3, 2, 4, SynthesisBondOrder.DOUBLE),
                SynthesisBond(4, 2, 5, SynthesisBondOrder.SINGLE)
            )
        )
        val rSulf = FunctionalGroupRegistryEngine.analyze(sulfonamide)
        assertEquals(1, rSulf.groups.size)
        assertEquals(FunctionalGroupType.SULFONAMIDE, rSulf.groups.single().type)

        // Phenylboronic acid: Ph-B(OH)2
        val (ringAtoms, ringBonds) = benzeneAtomsAndBonds()
        val boronic = SynthesisMolecule(
            atoms = ringAtoms + listOf(
                SynthesisAtom(7, "B", 0f, 10f),
                SynthesisAtom(8, "O", -10f, 15f),
                SynthesisAtom(9, "O", 10f, 15f)
            ),
            bonds = ringBonds + listOf(
                SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
                SynthesisBond(8, 7, 8, SynthesisBondOrder.SINGLE),
                SynthesisBond(9, 7, 9, SynthesisBondOrder.SINGLE)
            )
        )
        val rBor = FunctionalGroupRegistryEngine.analyze(boronic)
        assertEquals(1, rBor.groups.size)
        assertEquals(FunctionalGroupType.BORONIC_ACID, rBor.groups.single().type)

        // 1-Propyne -> Terminal Alkyne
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
        val rProp = FunctionalGroupRegistryEngine.analyze(propyne)
        assertEquals(1, rProp.groups.size)
        assertEquals(FunctionalGroupType.TERMINAL_ALKYNE, rProp.groups.single().type)
    }
}
