package com.example

import com.example.data.reagents.ReagentRepository
import com.example.ui.calculators.synthesisexplorer.GraphMutatorEngine
import com.example.ui.calculators.synthesisexplorer.MolSketchGraphAdapter
import com.example.ui.calculators.synthesisexplorer.SelectivityStatus
import com.example.ui.calculators.synthesisexplorer.SiteDetectorEngine
import com.example.ui.calculators.synthesisexplorer.SiteReactivityEngine
import com.example.ui.calculators.synthesisexplorer.SiteType
import com.example.ui.calculators.synthesisexplorer.SynthesisAtom
import com.example.ui.calculators.synthesisexplorer.SynthesisBond
import com.example.ui.calculators.synthesisexplorer.SynthesisBondOrder
import com.example.ui.calculators.synthesisexplorer.SynthesisMolecule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class SynthesisExplorerEngineTest {

    private val reagents = ReagentRepository().reagents

    private fun benzeneRing(startId: Int = 1, radius: Float = 60f): Pair<List<SynthesisAtom>, List<SynthesisBond>> {
        val atoms = (0 until 6).map { i ->
            val angle = (-90.0 + i * 60.0) * PI / 180.0
            SynthesisAtom(
                id = startId + i,
                element = "C",
                x = (radius * cos(angle)).toFloat(),
                y = (radius * sin(angle)).toFloat()
            )
        }
        val bonds = (0 until 6).map { i ->
            val order = if (i % 2 == 0) SynthesisBondOrder.DOUBLE else SynthesisBondOrder.SINGLE
            SynthesisBond(id = startId + i, atom1Id = startId + i, atom2Id = startId + ((i + 1) % 6), order = order)
        }
        return atoms to bonds
    }

    /** Builds 4-sec-Butylphenol: OH on C1 (id=1), sec-butyl methine on C4 (id=4). */
    private fun build4SecButylphenol(): SynthesisMolecule {
        val (ringAtoms, ringBonds) = benzeneRing(startId = 1)
        val extraAtoms = listOf(
            SynthesisAtom(id = 7, element = "O", x = 0f, y = -120f),      // -OH on C1
            SynthesisAtom(id = 8, element = "C", x = 0f, y = 120f),       // benzylic methine C on C4
            SynthesisAtom(id = 9, element = "C", x = -52f, y = 150f),     // methyl
            SynthesisAtom(id = 10, element = "C", x = 52f, y = 150f),     // ethyl C1
            SynthesisAtom(id = 11, element = "C", x = 52f, y = 210f)      // ethyl C2
        )
        val extraBonds = listOf(
            SynthesisBond(id = 7, atom1Id = 1, atom2Id = 7, order = SynthesisBondOrder.SINGLE),
            SynthesisBond(id = 8, atom1Id = 4, atom2Id = 8, order = SynthesisBondOrder.SINGLE),
            SynthesisBond(id = 9, atom1Id = 8, atom2Id = 9, order = SynthesisBondOrder.SINGLE),
            SynthesisBond(id = 10, atom1Id = 8, atom2Id = 10, order = SynthesisBondOrder.SINGLE),
            SynthesisBond(id = 11, atom1Id = 10, atom2Id = 11, order = SynthesisBondOrder.SINGLE)
        )
        return MolSketchGraphAdapter.enrichProperties(
            SynthesisMolecule(
                atoms = ringAtoms + extraAtoms,
                bonds = ringBonds + extraBonds,
                title = "4-sec-Butylphenol"
            )
        )
    }

    /** Builds methyl 4-oxopentanoate (keto-ester): CH3-CO-CH2-CH2-COOCH3. */
    private fun buildKetoEster(): SynthesisMolecule {
        val atoms = listOf(
            SynthesisAtom(1, "C", 0f, 0f),        // CH3
            SynthesisAtom(2, "C", 52f, -30f),     // ketone C=O
            SynthesisAtom(3, "O", 52f, -90f),     // ketone =O
            SynthesisAtom(4, "C", 104f, 0f),      // CH2
            SynthesisAtom(5, "C", 156f, -30f),    // CH2
            SynthesisAtom(6, "C", 208f, 0f),      // ester C=O
            SynthesisAtom(7, "O", 208f, 60f),     // ester =O
            SynthesisAtom(8, "O", 260f, -30f),    // ester -O-
            SynthesisAtom(9, "C", 312f, 0f)       // -CH3
        )
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.DOUBLE),
            SynthesisBond(3, 2, 4, SynthesisBondOrder.SINGLE),
            SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
            SynthesisBond(5, 5, 6, SynthesisBondOrder.SINGLE),
            SynthesisBond(6, 6, 7, SynthesisBondOrder.DOUBLE),
            SynthesisBond(7, 6, 8, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 8, 9, SynthesisBondOrder.SINGLE)
        )
        return MolSketchGraphAdapter.enrichProperties(
            SynthesisMolecule(atoms = atoms, bonds = bonds, title = "Methyl 4-oxopentanoate")
        )
    }

    /** Builds nitrobenzene: -NO2 on C1 (id=1). */
    private fun buildNitrobenzene(): SynthesisMolecule {
        val (ringAtoms, ringBonds) = benzeneRing(startId = 1)
        val extraAtoms = listOf(
            SynthesisAtom(7, "N", 0f, -120f, formalCharge = 1),
            SynthesisAtom(8, "O", -50f, -150f),
            SynthesisAtom(9, "O", 50f, -150f, formalCharge = -1)
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
            SynthesisBond(9, 7, 9, SynthesisBondOrder.SINGLE)
        )
        return MolSketchGraphAdapter.enrichProperties(
            SynthesisMolecule(atoms = ringAtoms + extraAtoms, bonds = ringBonds + extraBonds, title = "Nitrobenzene")
        )
    }

    @Test
    fun secButylphenol_detectsPhenolBenzylicAndOrthoActivatedCh() {
        val mol = build4SecButylphenol()
        val sites = SiteDetectorEngine.detectSites(mol)

        // 1. Detects PHENOL (and NOT aliphatic alcohol)
        val phenol = sites.firstOrNull { it.siteType == SiteType.PHENOL }
        assertNotNull("Expected PHENOL site to be detected", phenol)
        assertTrue(sites.none { it.siteType == SiteType.PRIMARY_ALCOHOL })
        assertTrue(sites.none { it.siteType == SiteType.SECONDARY_ALCOHOL })
        assertTrue(sites.none { it.siteType == SiteType.TERTIARY_ALCOHOL })

        // Verify phenol transforms do NOT suggest PCC/DMP aliphatic oxidation
        val phenolReactivity = SiteReactivityEngine.analyzeSite(mol, phenol!!, reagents)
        assertTrue(
            "Phenol should not suggest DMP/PCC oxidation",
            phenolReactivity.transformOptions.none {
                it.reagentLabel.contains("DMP", ignoreCase = true) ||
                    it.reagentLabel.contains("PCC", ignoreCase = true)
            }
        )

        // 2. Detects BENZYLIC_CH on sec-butyl methine carbon (id = 8)
        val benzylic = sites.firstOrNull { it.siteType == SiteType.BENZYLIC_CH && it.primaryAtomId == 8 }
        assertNotNull("Expected BENZYLIC_CH on sec-butyl methine carbon (id=8)", benzylic)

        // 3. Detects ortho AROMATIC_CH (id = 2) marked Ortho-Activated by -OH
        val orthoCh = sites.firstOrNull { it.siteType == SiteType.AROMATIC_CH && it.primaryAtomId == 2 }
        assertNotNull("Expected AROMATIC_CH at ortho carbon id=2", orthoCh)
        assertEquals("Ortho-Activated by -OH", orthoCh!!.easProfile?.overallStatus)
        assertTrue(orthoCh.easProfile?.isFavoredPosition == true)
    }

    @Test
    fun ketoEster_nabh4Chemoselective_lialh4WarnsAboutEster() {
        val mol = buildKetoEster()
        val sites = SiteDetectorEngine.detectSites(mol)
        val ketone = sites.firstOrNull { it.siteType == SiteType.KETONE }
        assertNotNull("Expected KETONE site in keto-ester", ketone)
        assertTrue("Expected ESTER site in keto-ester", sites.any { it.siteType == SiteType.ESTER })

        val result = SiteReactivityEngine.analyzeSite(mol, ketone!!, reagents)
        val nabh4 = result.transformOptions.firstOrNull { it.id == "ketone_nabh4" }
        val lialh4 = result.transformOptions.firstOrNull { it.id == "ketone_lialh4" }

        assertNotNull("Expected NaBH4 option", nabh4)
        assertNotNull("Expected LiAlH4 option", lialh4)
        assertEquals(SelectivityStatus.CHEMOSELECTIVE, nabh4!!.selectivityStatus)
        assertEquals(SelectivityStatus.CAUTION_COMPETING_GROUP, lialh4!!.selectivityStatus)
        assertTrue(
            "Expected LiAlH4 warning to mention Ester, got: ${lialh4.selectivityNote}",
            lialh4.selectivityNote.contains("Ester", ignoreCase = true)
        )
    }

    @Test
    fun nitrobenzene_blocksFriedelCraftsAndPrefersMeta() {
        val mol = buildNitrobenzene()
        val sites = SiteDetectorEngine.detectSites(mol)
        assertTrue("Expected NITRO site", sites.any { it.siteType == SiteType.NITRO })

        val metaCh = sites.firstOrNull { it.siteType == SiteType.AROMATIC_CH && it.primaryAtomId == 3 }
        val orthoCh = sites.firstOrNull { it.siteType == SiteType.AROMATIC_CH && it.primaryAtomId == 2 }
        assertNotNull("Expected meta C-H at id=3", metaCh)
        assertNotNull("Expected ortho C-H at id=2", orthoCh)

        assertTrue("Meta should be favored on nitrobenzene", metaCh!!.easProfile?.isFavoredPosition == true)
        assertTrue(metaCh.easProfile!!.overallStatus.contains("Meta", ignoreCase = true))
        assertFalse("Ortho should be disfavored on nitrobenzene", orthoCh!!.easProfile?.isFavoredPosition == true)

        val metaReactivity = SiteReactivityEngine.analyzeSite(mol, metaCh, reagents)
        val fcOption = metaReactivity.installOptions.firstOrNull { it.id == "eas_fc_acylation" }
        assertNotNull("Expected Friedel-Crafts option to be listed", fcOption)
        assertEquals(SelectivityStatus.BLOCKED_UNFAVORABLE, fcOption!!.selectivityStatus)

        val nitration = metaReactivity.installOptions.firstOrNull { it.id == "eas_nitration" }
        assertEquals(SelectivityStatus.CHEMOSELECTIVE, nitration!!.selectivityStatus)
    }

    @Test
    fun graphMutator_installBrAtOrthoPhenol_addsValidNonNanAtomAndBond() {
        val mol = build4SecButylphenol()
        val sites = SiteDetectorEngine.detectSites(mol)
        val orthoCh = sites.first { it.siteType == SiteType.AROMATIC_CH && it.primaryAtomId == 2 }
        val reactivity = SiteReactivityEngine.analyzeSite(mol, orthoCh, reagents)
        val brominate = reactivity.installOptions.first { it.id == "eas_bromination" }

        val mutated = GraphMutatorEngine.applyOption(mol, orthoCh, brominate)
        assertEquals(mol.atoms.size + 1, mutated.atoms.size)
        assertEquals(mol.bonds.size + 1, mutated.bonds.size)

        val newBr = mutated.atoms.firstOrNull { it.element == "Br" }
        assertNotNull("Expected newly installed Br atom", newBr)
        assertTrue("Br x coordinate must be finite", newBr!!.x.isFinite())
        assertTrue("Br y coordinate must be finite", newBr.y.isFinite())
        assertNotNull(
            "Expected bond connecting ortho C (id=2) to new Br",
            mutated.bondBetween(2, newBr.id)
        )

        // Confirm round-trip via MolSketch adapter preserves structure
        val roundTrip = MolSketchGraphAdapter.fromMolSketch(
            MolSketchGraphAdapter.toMolSketch(mutated),
            title = "2-Bromo-4-sec-butylphenol"
        )
        assertEquals(mutated.atoms.size, roundTrip.atoms.size)
        assertEquals(mutated.bonds.size, roundTrip.bonds.size)
    }

    @Test
    fun allFiveSampleMolecules_haveValidFormulasSitesAndAccurateSelectivityBadges() {
        val samples = com.example.ui.calculators.synthesisexplorer.SampleMolecules.all
        assertEquals(5, samples.size)

        samples.forEach { entry ->
            val formula = com.example.ui.calculators.synthesisexplorer.MolecularFormulaFormatter.format(entry.molecule)
            assertTrue("Expected non-blank formula for ${entry.name}", formula.isNotBlank())
            val sites = SiteDetectorEngine.detectSites(entry.molecule)
            assertTrue("Expected reactive sites for ${entry.name}", sites.isNotEmpty())
            assertTrue("Expected finite coordinates for ${entry.name}", entry.molecule.atoms.all { it.x.isFinite() && it.y.isFinite() })
        }

        // Verify Ethyl 4-Oxopentanoate: NaBH4 chemoselective vs LiAlH4 competing ester warning
        val ketoEster = com.example.ui.calculators.synthesisexplorer.SampleMolecules.ethyl4Oxopentanoate()
        val ketoSites = SiteDetectorEngine.detectSites(ketoEster)
        val ketone = ketoSites.first { it.siteType == SiteType.KETONE }
        val ketoRes = SiteReactivityEngine.analyzeSite(ketoEster, ketone, reagents)
        assertEquals(SelectivityStatus.CHEMOSELECTIVE, ketoRes.transformOptions.first { it.id == "ketone_nabh4" }.selectivityStatus)
        assertEquals(SelectivityStatus.CAUTION_COMPETING_GROUP, ketoRes.transformOptions.first { it.id == "ketone_lialh4" }.selectivityStatus)

        // Verify Acetophenone: detects ketone, α-acidic C-H, and meta-preferred aromatic C-H with FC blocked
        val aceto = com.example.ui.calculators.synthesisexplorer.SampleMolecules.acetophenone()
        val acetoSites = SiteDetectorEngine.detectSites(aceto)
        assertTrue(acetoSites.any { it.siteType == SiteType.KETONE })
        assertTrue(acetoSites.any { it.siteType == SiteType.ALPHA_ACIDIC_CH })
        val acetoMeta = acetoSites.first { it.siteType == SiteType.AROMATIC_CH && it.easProfile?.isFavoredPosition == true }
        val acetoFc = SiteReactivityEngine.analyzeSite(aceto, acetoMeta, reagents).installOptions.first { it.id == "eas_fc_acylation" }
        assertEquals(SelectivityStatus.BLOCKED_UNFAVORABLE, acetoFc.selectivityStatus)

        // Verify 4-Vinylbenzyl Alcohol: detects alkene + 1° alcohol
        val vinylBn = com.example.ui.calculators.synthesisexplorer.SampleMolecules.fourVinylbenzylAlcohol()
        val vinylSites = SiteDetectorEngine.detectSites(vinylBn)
        assertTrue(vinylSites.any { it.siteType == SiteType.ALKENE })
        assertTrue(vinylSites.any { it.siteType == SiteType.PRIMARY_ALCOHOL })
        assertTrue(vinylSites.any { it.siteType == SiteType.BENZYLIC_CH })
    }

    @Test
    fun multiStepRoute_secButylphenolBrominationThenMethylation_updatesFormulaMassDiffAndExport() {
        val start = com.example.ui.calculators.synthesisexplorer.SampleMolecules.fourSecButylphenol()
        val f0 = com.example.ui.calculators.synthesisexplorer.MolecularFormulaFormatter.format(start)
        val mw0 = com.example.ui.calculators.synthesisexplorer.SynthesisMolarMassCalculator.computeMolarMass(start)
        assertEquals("C₁₀H₁₄O", f0)
        assertEquals(150.22, mw0, 0.05)

        // Step 1: Ortho-bromination
        val sites0 = SiteDetectorEngine.detectSites(start)
        val orthoCh = sites0.first { it.siteType == SiteType.AROMATIC_CH && it.primaryAtomId == 2 }
        val brOption = SiteReactivityEngine.analyzeSite(start, orthoCh, reagents)
            .installOptions.first { it.id == "eas_bromination" }
        val afterStep1 = GraphMutatorEngine.applyOption(start, orthoCh, brOption)
        val f1 = com.example.ui.calculators.synthesisexplorer.MolecularFormulaFormatter.format(afterStep1)
        val mw1 = com.example.ui.calculators.synthesisexplorer.SynthesisMolarMassCalculator.computeMolarMass(afterStep1)
        assertEquals("C₁₀H₁₃BrO", f1)
        assertTrue("Expected mass increase after bromination", mw1 > mw0 + 78.0)

        val changed1 = com.example.ui.calculators.synthesisexplorer.SynthesisGraphDiff.modifiedAtomIds(start, afterStep1)
        assertTrue("Expected newly added Br atom to be highlighted", changed1.isNotEmpty())

        // Verify directing effects recalculated on remaining aromatic carbons (new -Br substituent detected!)
        val sites1 = SiteDetectorEngine.detectSites(afterStep1)
        assertTrue("Expected ARYL_HALIDE site after ortho-Br installation", sites1.any { it.siteType == SiteType.ARYL_HALIDE })
        val remainingArom = sites1.filter { it.siteType == SiteType.AROMATIC_CH }
        assertTrue(remainingArom.any { ch -> ch.easProfile?.effects?.any { it.substituentLabel == "-Br" } == true })

        // Step 2: Williamson O-methylation on phenol
        val phenol = sites1.first { it.siteType == SiteType.PHENOL }
        val methOption = SiteReactivityEngine.analyzeSite(afterStep1, phenol, reagents)
            .transformOptions.first { it.id == "phenol_williamson" }
        val afterStep2 = GraphMutatorEngine.applyOption(afterStep1, phenol, methOption)
        val f2 = com.example.ui.calculators.synthesisexplorer.MolecularFormulaFormatter.format(afterStep2)
        val mw2 = com.example.ui.calculators.synthesisexplorer.SynthesisMolarMassCalculator.computeMolarMass(afterStep2)
        assertEquals("C₁₁H₁₅BrO", f2)
        assertTrue("Expected mass increase after O-methylation", mw2 > mw1 + 13.5)
        assertTrue("All coordinates must remain finite", afterStep2.atoms.all { it.x.isFinite() && it.y.isFinite() })

        // Verify route formatter outputs clean Unicode for Lab Notebook & Share
        val steps = listOf(
            com.example.ui.calculators.synthesisexplorer.SynthesisPathwayStep(
                stepNumber = 1,
                beforeMolecule = start,
                afterMolecule = afterStep1,
                beforeFormula = f0,
                afterFormula = f1,
                beforeMolarMass = mw0,
                afterMolarMass = mw1,
                targetSiteLabel = orthoCh.displayName,
                reactionTitle = brOption.title,
                reagentFormatted = com.example.ui.calculators.reagentselector.formatChemicalText(brOption.reagentLabel),
                conditionsFormatted = com.example.ui.calculators.reagentselector.formatChemicalText(brOption.conditions),
                selectivityStatus = brOption.selectivityStatus,
                selectivityNote = brOption.selectivityNote,
                modifiedAtomIds = changed1
            ),
            com.example.ui.calculators.synthesisexplorer.SynthesisPathwayStep(
                stepNumber = 2,
                beforeMolecule = afterStep1,
                afterMolecule = afterStep2,
                beforeFormula = f1,
                afterFormula = f2,
                beforeMolarMass = mw1,
                afterMolarMass = mw2,
                targetSiteLabel = phenol.displayName,
                reactionTitle = methOption.title,
                reagentFormatted = com.example.ui.calculators.reagentselector.formatChemicalText(methOption.reagentLabel),
                conditionsFormatted = com.example.ui.calculators.reagentselector.formatChemicalText(methOption.conditions),
                selectivityStatus = methOption.selectivityStatus,
                selectivityNote = methOption.selectivityNote
            )
        )
        val (noteTitle, noteBody) = com.example.ui.calculators.synthesisexplorer.SynthesisRouteFormatter.formatRouteForNotebook(
            start, afterStep2, steps, "2026-12-29 03:55"
        )
        assertTrue(noteTitle.contains("2 Steps"))
        assertTrue(noteBody.contains("C₁₀H₁₄O → C₁₀H₁₃BrO"))
        assertTrue(noteBody.contains("C₁₀H₁₃BrO → C₁₁H₁₅BrO"))
        val shareText = com.example.ui.calculators.synthesisexplorer.SynthesisRouteFormatter.formatRouteForShare(
            start, afterStep2, steps
        )
        assertTrue(shareText.contains("C₁₁H₁₅BrO"))
    }
}


