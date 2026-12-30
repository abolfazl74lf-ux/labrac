package com.example

import com.example.data.reagents.ReagentRepository
import com.example.ui.calculators.synthesisexplorer.ChReactivityType
import com.example.ui.calculators.synthesisexplorer.CompatibilityVerdict
import com.example.ui.calculators.synthesisexplorer.EasFavoredLevel
import com.example.ui.calculators.synthesisexplorer.FeasibilityLevel
import com.example.ui.calculators.synthesisexplorer.FunctionalGroupType
import com.example.ui.calculators.synthesisexplorer.MolecularReactivityAdvisor
import com.example.ui.calculators.synthesisexplorer.ReagentCompatibilityClass
import com.example.ui.calculators.synthesisexplorer.SampleMolecules
import com.example.ui.calculators.synthesisexplorer.SelectivityStatus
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

/**
 * Step 10 of 10 — Comprehensive 30-Molecule Real-World Organic Chemistry Audit.
 *
 * Tests realistic MolSketch-style 2D molecular graphs (Kekulé & explicit aromatic rings,
 * fused bicyclics, heterocycles, polyfunctional drug-like molecules, charged nitro groups,
 * steric edge cases, and invalid 5-bond carbon drawings) end-to-end through
 * [MolecularReactivityAdvisor].
 */
class OrganicChemistryVerificationTest {

    private val reagents = ReagentRepository().reagents

    private fun ring6(
        startId: Int = 1,
        cx: Float = 0f,
        cy: Float = 0f,
        r: Float = 60f,
        explicitAromatic: Boolean = false
    ): Pair<List<SynthesisAtom>, List<SynthesisBond>> {
        val atoms = (0 until 6).map { i ->
            val ang = (-90.0 + i * 60.0) * PI / 180.0
            SynthesisAtom(
                id = startId + i,
                element = "C",
                x = cx + (r * cos(ang)).toFloat(),
                y = cy + (r * sin(ang)).toFloat()
            )
        }
        val bonds = (0 until 6).map { i ->
            val order = when {
                explicitAromatic -> SynthesisBondOrder.AROMATIC
                i % 2 == 0 -> SynthesisBondOrder.DOUBLE
                else -> SynthesisBondOrder.SINGLE
            }
            SynthesisBond(
                id = startId + i,
                atom1Id = startId + i,
                atom2Id = startId + ((i + 1) % 6),
                order = order
            )
        }
        return atoms to bonds
    }

    private fun analyze(name: String, atoms: List<SynthesisAtom>, bonds: List<SynthesisBond>) =
        MolecularReactivityAdvisor.analyze(SynthesisMolecule(atoms = atoms, bonds = bonds, title = name), reagents)

    // --- 1. Aspirin (2-acetoxybenzoic acid) ---
    @Test
    fun m01_aspirin_carboxylicAcidAndEsterOnly_lialh4FlagsAcid() {
        val (ra, rb) = ring6()
        val extraAtoms = listOf(
            // -COOH at C1
            SynthesisAtom(7, "C", 0f, -120f),
            SynthesisAtom(8, "O", -52f, -150f),
            SynthesisAtom(9, "O", 52f, -150f),
            // -O-C(=O)CH3 at C2
            SynthesisAtom(10, "O", 104f, -30f),
            SynthesisAtom(11, "C", 156f, 0f),
            SynthesisAtom(12, "O", 156f, 60f),
            SynthesisAtom(13, "C", 208f, -30f)
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
            SynthesisBond(9, 7, 9, SynthesisBondOrder.SINGLE),
            SynthesisBond(10, 2, 10, SynthesisBondOrder.SINGLE),
            SynthesisBond(11, 10, 11, SynthesisBondOrder.SINGLE),
            SynthesisBond(12, 11, 12, SynthesisBondOrder.DOUBLE),
            SynthesisBond(13, 11, 13, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("Aspirin", ra + extraAtoms, rb + extraBonds)
        val types = report.functionalGroups.map { it.type }.toSet()

        assertTrue("Expected CARBOXYLIC_ACID, got $types", FunctionalGroupType.CARBOXYLIC_ACID in types)
        assertTrue(
            "Expected ESTER or PHENYL_ESTER, got $types",
            FunctionalGroupType.ESTER in types || FunctionalGroupType.PHENYL_ESTER in types
        )
        assertFalse("No false KETONE in Aspirin", FunctionalGroupType.KETONE in types)
        assertFalse("No false PHENOL in Aspirin", FunctionalGroupType.PHENOL in types)
        assertFalse("No false PRIMARY_ALCOHOL in Aspirin", FunctionalGroupType.PRIMARY_ALCOHOL in types)
        assertFalse("No false SECONDARY_ALCOHOL in Aspirin", FunctionalGroupType.SECONDARY_ALCOHOL in types)
        assertFalse("No false TERTIARY_ALCOHOL in Aspirin", FunctionalGroupType.TERTIARY_ALCOHOL in types)

        val esterBundle = report.siteBundles.first {
            it.functionalGroup?.type == FunctionalGroupType.ESTER || it.functionalGroup?.type == FunctionalGroupType.PHENYL_ESTER
        }
        val lah = esterBundle.options.firstOrNull {
            it.option.compatibilityClass == ReagentCompatibilityClass.STRONG_HYDRIDE_LAH
        }
        assertNotNull("Expected LiAlH4 option on ester", lah)
        assertTrue(
            "Ester + LiAlH4 must warn about competing Carboxylic Acid, got conflicts=${lah!!.conflicts}",
            lah.conflicts.any { it.otherGroupType == FunctionalGroupType.CARBOXYLIC_ACID }
        )
    }

    // --- 2. Paracetamol (4-acetamidophenol) ---
    @Test
    fun m02_paracetamol_phenolAndSecondaryAmideOnly_noPhenolOxidation() {
        val (ra, rb) = ring6()
        val extraAtoms = listOf(
            // -OH at C1
            SynthesisAtom(7, "O", 0f, -120f),
            // -NH-C(=O)CH3 at C4
            SynthesisAtom(8, "N", 0f, 120f),
            SynthesisAtom(9, "C", 52f, 150f),
            SynthesisAtom(10, "O", 52f, 210f),
            SynthesisAtom(11, "C", 104f, 120f)
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 4, 8, SynthesisBondOrder.SINGLE),
            SynthesisBond(9, 8, 9, SynthesisBondOrder.SINGLE),
            SynthesisBond(10, 9, 10, SynthesisBondOrder.DOUBLE),
            SynthesisBond(11, 9, 11, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("Paracetamol", ra + extraAtoms, rb + extraBonds)
        val types = report.functionalGroups.map { it.type }.toSet()

        assertEquals(setOf(FunctionalGroupType.PHENOL, FunctionalGroupType.SECONDARY_AMIDE), types)
        assertFalse("No false KETONE", FunctionalGroupType.KETONE in types)
        assertFalse("No false ANILINE", FunctionalGroupType.ANILINE in types)

        val phenolBundle = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.PHENOL }
        assertTrue(
            "Phenol must NOT offer DMP/PCC oxidation",
            phenolBundle.options.none {
                it.option.primaryReagent.contains("DMP", ignoreCase = true) ||
                    it.option.primaryReagent.contains("PCC", ignoreCase = true)
            }
        )
    }

    // --- 3. Vanillin (4-hydroxy-3-methoxybenzaldehyde) ---
    @Test
    fun m03_vanillin_aldehydePhenolArylEther_grignardClashesWithPhenol() {
        val (ra, rb) = ring6()
        val extraAtoms = listOf(
            // -CHO at C1
            SynthesisAtom(7, "C", 0f, -120f),
            SynthesisAtom(8, "O", -52f, -150f),
            // -OCH3 at C3
            SynthesisAtom(9, "O", 104f, 30f),
            SynthesisAtom(10, "C", 156f, 0f),
            // -OH at C4
            SynthesisAtom(11, "O", 0f, 120f)
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
            SynthesisBond(9, 3, 9, SynthesisBondOrder.SINGLE),
            SynthesisBond(10, 9, 10, SynthesisBondOrder.SINGLE),
            SynthesisBond(11, 4, 11, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("Vanillin", ra + extraAtoms, rb + extraBonds)
        val types = report.functionalGroups.map { it.type }.toSet()

        assertEquals(
            setOf(FunctionalGroupType.ALDEHYDE, FunctionalGroupType.PHENOL, FunctionalGroupType.ARYL_ETHER),
            types
        )
        val aldBundle = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ALDEHYDE }
        val grignard = aldBundle.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD }
        assertTrue(
            "Aldehyde + Grignard must flag protic Phenol clash",
            grignard.conflicts.any { it.otherGroupType == FunctionalGroupType.PHENOL && it.verdict == CompatibilityVerdict.INCOMPATIBLE_QUENCHED }
        )
        assertTrue(
            "Aldehyde + Grignard must suggest protecting Phenol",
            grignard.protectingSuggestions.any { it.targetGroupType == FunctionalGroupType.PHENOL }
        )
    }

    // --- 4. Ibuprofen ---
    @Test
    fun m04_ibuprofen_carboxylicAcid_bothBenzylicCh_andIsobutyl3DegCh() {
        val (ra, rb) = ring6()
        val extraAtoms = listOf(
            // Propionic acid at C1: C7(CH)(CH3)-C9(=O)OH
            SynthesisAtom(7, "C", 0f, -120f),
            SynthesisAtom(8, "C", -52f, -150f),
            SynthesisAtom(9, "C", 52f, -150f),
            SynthesisAtom(10, "O", 52f, -210f),
            SynthesisAtom(11, "O", 104f, -120f),
            // Isobutyl at C4: C12(CH2)-C13(CH)(CH3)2
            SynthesisAtom(12, "C", 0f, 120f),
            SynthesisAtom(13, "C", 0f, 180f),
            SynthesisAtom(14, "C", -52f, 210f),
            SynthesisAtom(15, "C", 52f, 210f)
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.SINGLE),
            SynthesisBond(9, 7, 9, SynthesisBondOrder.SINGLE),
            SynthesisBond(10, 9, 10, SynthesisBondOrder.DOUBLE),
            SynthesisBond(11, 9, 11, SynthesisBondOrder.SINGLE),
            SynthesisBond(12, 4, 12, SynthesisBondOrder.SINGLE),
            SynthesisBond(13, 12, 13, SynthesisBondOrder.SINGLE),
            SynthesisBond(14, 13, 14, SynthesisBondOrder.SINGLE),
            SynthesisBond(15, 13, 15, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("Ibuprofen", ra + extraAtoms, rb + extraBonds)

        assertTrue(report.functionalGroups.any { it.type == FunctionalGroupType.CARBOXYLIC_ACID })
        val benzylicIds = report.electronicReport.chSites
            .filter { it.type == ChReactivityType.BENZYLIC_CH || it.isBenzylic }
            .map { it.atomId }
            .toSet()
        assertTrue("Expected BOTH benzylic carbons (7 and 12), got $benzylicIds", 7 in benzylicIds && 12 in benzylicIds)

        val iso3 = report.electronicReport.chSites.firstOrNull { it.atomId == 13 }
        assertNotNull("Expected isobutyl methine C13 in C-H sites", iso3)
        assertEquals("3°", iso3!!.degreeLabel)
        assertEquals(ChReactivityType.ALIPHATIC_CH, iso3.type)
    }

    // --- 5. 4-sec-Butylphenol ---
    @Test
    fun m05_fourSecButylphenol_phenolBenzylicOrthoMajorNoOxidation() {
        val report = MolecularReactivityAdvisor.analyze(SampleMolecules.fourSecButylphenol(), reagents)
        assertTrue(report.functionalGroups.any { it.type == FunctionalGroupType.PHENOL })
        assertTrue(report.electronicReport.chSites.any { it.atomId == 8 && it.type == ChReactivityType.BENZYLIC_CH })

        val ortho2 = report.electronicReport.easPositions.first { it.atomId == 2 }
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, ortho2.favoredLevel)

        val phenolBundle = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.PHENOL }
        assertTrue(phenolBundle.options.none {
            it.option.primaryReagent.contains("DMP", true) || it.option.primaryReagent.contains("PCC", true)
        })
    }

    // --- 6. Ethyl 4-oxopentanoate ---
    @Test
    fun m06_ethyl4Oxopentanoate_chemoselectiveNaBH4_lahWarns_acetalTip() {
        val report = MolecularReactivityAdvisor.analyze(SampleMolecules.ethyl4Oxopentanoate(), reagents)
        val ketone = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.KETONE }
        val ester = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ESTER }

        val nabh4 = ketone.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.MILD_HYDRIDE_NABH4 }
        assertEquals(SelectivityStatus.CHEMOSELECTIVE, nabh4.selectivityStatus)

        val ketoneLah = ketone.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.STRONG_HYDRIDE_LAH }
        assertEquals(SelectivityStatus.CAUTION_COMPETING_GROUP, ketoneLah.selectivityStatus)
        assertTrue(ketoneLah.conflicts.any { it.otherGroupType == FunctionalGroupType.ESTER })

        val esterLah = ester.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.STRONG_HYDRIDE_LAH }
        assertTrue(
            "Ester + LiAlH4 must suggest cyclic acetal protection of ketone, got ${esterLah.protectingSuggestions}",
            esterLah.protectingSuggestions.any {
                it.targetGroupType == FunctionalGroupType.KETONE &&
                    it.strategyTitle.contains("acetal", ignoreCase = true)
            }
        )
    }

    // --- 7. 4-Hydroxy-2-butanone ---
    @Test
    fun m07_fourHydroxy2Butanone_grignardClashesWithAlcohol_tbsTip_dmpSafe() {
        val report = MolecularReactivityAdvisor.analyze(SampleMolecules.fourHydroxy2Butanone(), reagents)
        val ketone = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.KETONE }
        val alc = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.PRIMARY_ALCOHOL }

        val grignard = ketone.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD }
        assertTrue(grignard.conflicts.any { it.otherGroupType == FunctionalGroupType.PRIMARY_ALCOHOL })
        assertTrue(grignard.protectingSuggestions.any {
            it.targetGroupType == FunctionalGroupType.PRIMARY_ALCOHOL &&
                (it.strategyTitle.contains("TBS", true) || it.reagentLabel.contains("TBS", true))
        })

        val dmp = alc.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.MILD_OXIDANT_DMP_SWERN }
        assertEquals(SelectivityStatus.CHEMOSELECTIVE, dmp.selectivityStatus)
    }

    // --- 8. Methyl Vinyl Ketone (enone) ---
    @Test
    fun m08_methylVinylKetone_conjugatedEnone_luche_mcpbaConditional_cuprate() {
        val report = MolecularReactivityAdvisor.analyze(SampleMolecules.methylVinylKetone(), reagents)
        assertTrue("Expected Michael acceptor", report.michaelAcceptors.isNotEmpty())
        assertTrue("Expected Michael β-Carbon bundle", report.siteBundles.any { it.michaelInfo != null })

        val ketone = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.KETONE }
        assertTrue("Enone ketone must offer Luche 1,2-reduction", ketone.options.any {
            it.option.compatibilityClass == ReagentCompatibilityClass.LUCHE_NABH4_CECL3
        })

        val alkene = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ALKENE }
        val mcpba = alkene.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.ELECTROPHILIC_PERACID_MCPBA }
        assertEquals(FeasibilityLevel.CONDITIONAL, mcpba.finalFeasibility)
        assertTrue(alkene.options.any { it.option.compatibilityClass == ReagentCompatibilityClass.NUCLEOPHILIC_EPOXIDATION_H2O2_OH })
        assertTrue(alkene.options.any { it.option.compatibilityClass == ReagentCompatibilityClass.GILMAN_CUPRATE })
    }

    // --- 9. 2-Cyclohexenone (cyclic enone) ---
    @Test
    fun m09_twoCyclohexenone_cyclicEnone_allylicC4_alphaC6() {
        val atoms = (0 until 6).map { i ->
            val ang = (-90.0 + i * 60.0) * PI / 180.0
            SynthesisAtom(id = i + 1, element = "C", x = (60f * cos(ang)).toFloat(), y = (60f * sin(ang)).toFloat())
        } + listOf(SynthesisAtom(7, "O", 0f, -120f))
        // C1=O, C2=C3, C4 allylic, C5 aliphatic, C6 alpha-carbonyl
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.DOUBLE),
            SynthesisBond(3, 3, 4, SynthesisBondOrder.SINGLE),
            SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
            SynthesisBond(5, 5, 6, SynthesisBondOrder.SINGLE),
            SynthesisBond(6, 6, 1, SynthesisBondOrder.SINGLE),
            SynthesisBond(7, 1, 7, SynthesisBondOrder.DOUBLE)
        )
        val report = analyze("2-Cyclohexenone", atoms, bonds)
        assertTrue("Expected conjugated enone", report.michaelAcceptors.isNotEmpty())
        assertTrue("Expected Michael β-carbon at C3", report.michaelAcceptors.any { it.betaCarbonId == 3 })

        val c4 = report.electronicReport.chSites.first { it.atomId == 4 }
        assertEquals(ChReactivityType.ALLYLIC_CH, c4.type)
        val c6 = report.electronicReport.chSites.first { it.atomId == 6 }
        assertEquals(ChReactivityType.ALPHA_ACIDIC_CH, c6.type)
    }

    // --- 10. Diethyl Malonate ---
    @Test
    fun m10_diethylMalonate_twoEsters_activeMethylenePka13() {
        val atoms = listOf(
            SynthesisAtom(1, "C", 0f, 0f),     // CH3
            SynthesisAtom(2, "C", 52f, -30f),  // CH2
            SynthesisAtom(3, "O", 104f, 0f),   // -O-
            SynthesisAtom(4, "C", 156f, -30f), // C=O
            SynthesisAtom(5, "O", 156f, -90f), // =O
            SynthesisAtom(6, "C", 208f, 0f),   // central CH2
            SynthesisAtom(7, "C", 260f, -30f), // C=O
            SynthesisAtom(8, "O", 260f, -90f), // =O
            SynthesisAtom(9, "O", 312f, 0f),   // -O-
            SynthesisAtom(10, "C", 364f, -30f),// CH2
            SynthesisAtom(11, "C", 416f, 0f)   // CH3
        )
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
            SynthesisBond(3, 2, 4, SynthesisBondOrder.SINGLE).copy(atom1Id = 3, atom2Id = 4),
            SynthesisBond(4, 4, 5, SynthesisBondOrder.DOUBLE),
            SynthesisBond(5, 4, 6, SynthesisBondOrder.SINGLE),
            SynthesisBond(6, 6, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(7, 7, 8, SynthesisBondOrder.DOUBLE),
            SynthesisBond(8, 7, 9, SynthesisBondOrder.SINGLE),
            SynthesisBond(9, 9, 10, SynthesisBondOrder.SINGLE),
            SynthesisBond(10, 10, 11, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("Diethyl Malonate", atoms, bonds)
        assertEquals(2, report.functionalGroups.count { it.type == FunctionalGroupType.ESTER })

        val ch6 = report.electronicReport.chSites.first { it.atomId == 6 }
        assertEquals(ChReactivityType.ACTIVE_METHYLENE_CH, ch6.type)
        assertTrue("Expected pKa ≈ 13, got ${ch6.estimatedPkaRange}", ch6.estimatedPkaRange.contains("13"))

        val bundle = report.siteBundles.first { it.chSite?.atomId == 6 }
        assertTrue(
            "Expected mild base alkylation (NaOEt/K2CO3)",
            bundle.options.any { it.option.compatibilityClass == ReagentCompatibilityClass.MILD_BASE_K2CO3 }
        )
    }

    // --- 11. Acetophenone ---
    @Test
    fun m11_acetophenone_ketoneAlphaChMetaRingFcBlocked() {
        val report = MolecularReactivityAdvisor.analyze(SampleMolecules.acetophenone(), reagents)
        assertTrue(report.functionalGroups.any { it.type == FunctionalGroupType.KETONE })
        assertTrue(report.electronicReport.chSites.any { it.atomId == 9 && it.type == ChReactivityType.ALPHA_ACIDIC_CH })

        val meta3 = report.electronicReport.easPositions.first { it.atomId == 3 }
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, meta3.favoredLevel)
        assertTrue("Friedel-Crafts must be blocked on acetophenone", meta3.friedelCraftsBlocked)
    }

    // --- 12. Nitrobenzene (Kekulé pentavalent N(=O)=O) ---
    @Test
    fun m12_nitrobenzeneKekule_aromaticNitro_zeroAlkenes_fcBlocked_metaFavored() {
        val (ra, rb) = ring6(explicitAromatic = false)
        val extraAtoms = listOf(
            SynthesisAtom(7, "N", 0f, -120f),
            SynthesisAtom(8, "O", -52f, -150f),
            SynthesisAtom(9, "O", 52f, -150f)
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
            SynthesisBond(9, 7, 9, SynthesisBondOrder.DOUBLE)
        )
        val report = analyze("Nitrobenzene", ra + extraAtoms, rb + extraBonds)
        assertTrue(report.functionalGroups.any { it.type == FunctionalGroupType.NITRO })
        assertEquals(0, report.functionalGroups.count { it.type == FunctionalGroupType.ALKENE })
        assertEquals(0, report.valenceWarnings.size)

        val meta3 = report.electronicReport.easPositions.first { it.atomId == 3 }
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, meta3.favoredLevel)
        assertTrue(meta3.friedelCraftsBlocked)
        val metaBundle = report.siteBundles.first { it.easPosition?.atomId == 3 }
        assertTrue(metaBundle.options.any { it.option.title.contains("Nitration", true) && it.finalFeasibility == FeasibilityLevel.FAVORED })
    }

    // --- 13. Aniline ---
    @Test
    fun m13_aniline_classifiedAsAniline_diazotization_fcBlocked() {
        val (ra, rb) = ring6()
        val extraAtoms = listOf(SynthesisAtom(7, "N", 0f, -120f))
        val extraBonds = listOf(SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE))
        val report = analyze("Aniline", ra + extraAtoms, rb + extraBonds)

        assertTrue(report.functionalGroups.any { it.type == FunctionalGroupType.ANILINE })
        assertFalse("Must NOT classify aniline as aliphatic amine", report.functionalGroups.any { it.type == FunctionalGroupType.PRIMARY_AMINE })

        val anilineBundle = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ANILINE }
        assertTrue(
            "Aniline must offer diazotization (NaNO2/HCl)",
            anilineBundle.options.any { it.option.primaryReagent.contains("NaNO₂", true) || it.option.title.contains("Diazot", true) }
        )

        val ortho2 = report.electronicReport.easPositions.first { it.atomId == 2 }
        assertTrue("Friedel-Crafts must be blocked on aniline (AlCl3 complexation)", ortho2.friedelCraftsBlocked)
    }

    // --- 14. 4-Nitrophenol ---
    @Test
    fun m14_fourNitrophenol_ohBeatsNo2_orthoMajor_fcBlocked() {
        val report = MolecularReactivityAdvisor.analyze(SampleMolecules.fourNitrophenol(), reagents)
        val c2 = report.electronicReport.easPositions.first { it.atomId == 2 }
        val c6 = report.electronicReport.easPositions.first { it.atomId == 6 }
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, c2.favoredLevel)
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, c6.favoredLevel)
        assertTrue("Friedel-Crafts must be blocked by -NO2", c2.friedelCraftsBlocked)
    }

    // --- 15. 1,3-Dimethylbenzene (m-Xylene) ---
    @Test
    fun m15_mXylene_c4c6Major_c2StericallyCrowded() {
        val (ra, rb) = ring6()
        val extraAtoms = listOf(
            SynthesisAtom(7, "C", 0f, -120f),    // CH3 at C1
            SynthesisAtom(8, "C", 104f, 60f)     // CH3 at C3
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 3, 8, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("m-Xylene", ra + extraAtoms, rb + extraBonds)
        val c2 = report.electronicReport.easPositions.first { it.atomId == 2 }
        val c4 = report.electronicReport.easPositions.first { it.atomId == 4 }
        val c6 = report.electronicReport.easPositions.first { it.atomId == 6 }

        assertTrue("C2 between both methyls must be flagged sterically crowded", c2.isStericallyCrowded)
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, c4.favoredLevel)
        assertEquals(EasFavoredLevel.MAJOR_FAVORED, c6.favoredLevel)
    }

    // --- 16. 4-Bromostyrene ---
    @Test
    fun m16_fourBromostyrene_arylHalideAndAlkene_pdCoupling_h2WarnsDehalogenation() {
        val report = MolecularReactivityAdvisor.analyze(SampleMolecules.fourBromostyrene(), reagents)
        val arylBr = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ARYL_HALIDE }
        val alkene = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ALKENE }

        val sn2 = arylBr.options.firstOrNull { it.option.compatibilityClass == ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2 }
        assertNotNull("Expected explicit blocked SN2 entry on aryl bromide", sn2)
        assertEquals(FeasibilityLevel.UNFAVORABLE_BLOCKED, sn2!!.finalFeasibility)
        assertTrue(arylBr.options.any { it.option.title.contains("Suzuki", true) })
        assertTrue(arylBr.options.any { it.option.title.contains("Heck", true) })
        assertTrue(arylBr.options.any { it.option.title.contains("Sonogashira", true) })

        val h2 = alkene.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.CATALYTIC_HYDROGENATION_PD_C }
        assertTrue(
            "Alkene + H2/Pd-C must warn about aryl-Br dehalogenation risk, got conflicts=${h2.conflicts}",
            h2.conflicts.any { it.otherGroupType == FunctionalGroupType.ARYL_HALIDE }
        )
    }

    // --- 17. tert-Butyl Bromide ---
    @Test
    fun m17_tertButylBromide_sn2Blocked_e2Sn1Favored() {
        val atoms = listOf(
            SynthesisAtom(1, "C", 0f, 0f),
            SynthesisAtom(2, "C", -52f, -30f),
            SynthesisAtom(3, "C", 52f, -30f),
            SynthesisAtom(4, "C", 0f, 60f),
            SynthesisAtom(5, "Br", 0f, -60f)
        )
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
            SynthesisBond(2, 1, 3, SynthesisBondOrder.SINGLE),
            SynthesisBond(3, 1, 4, SynthesisBondOrder.SINGLE),
            SynthesisBond(4, 1, 5, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("tert-Butyl Bromide", atoms, bonds)
        val halide = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ALKYL_HALIDE }

        val sn2 = halide.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2 }
        assertEquals(FeasibilityLevel.UNFAVORABLE_BLOCKED, sn2.finalFeasibility)
        assertTrue(halide.options.any { it.option.title.contains("E2", true) && it.finalFeasibility == FeasibilityLevel.FAVORED })
        assertTrue(halide.options.any { it.option.title.contains("Sₙ1", true) && it.finalFeasibility == FeasibilityLevel.FAVORED })
    }

    // --- 18. Neopentyl Bromide ---
    @Test
    fun m18_neopentylBromide_sn2Blocked_zeroBetaH_noE2() {
        val atoms = listOf(
            SynthesisAtom(1, "Br", 0f, 0f),
            SynthesisAtom(2, "C", 52f, 0f),      // alpha CH2
            SynthesisAtom(3, "C", 104f, 0f),     // quaternary beta C (0 beta-H!)
            SynthesisAtom(4, "C", 134f, -52f),
            SynthesisAtom(5, "C", 134f, 52f),
            SynthesisAtom(6, "C", 156f, 0f)
        )
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
            SynthesisBond(3, 3, 4, SynthesisBondOrder.SINGLE),
            SynthesisBond(4, 3, 5, SynthesisBondOrder.SINGLE),
            SynthesisBond(5, 3, 6, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("Neopentyl Bromide", atoms, bonds)
        val halide = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ALKYL_HALIDE }
        val sn2 = halide.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2 }
        assertEquals(FeasibilityLevel.UNFAVORABLE_BLOCKED, sn2.finalFeasibility)
        assertTrue("Neopentyl bromide has 0 β-H — E2 must NOT be offered", halide.options.none { it.option.title.contains("E2", true) })
    }

    // --- 19. Bromomethane (CH3Br) ---
    @Test
    fun m19_bromomethane_sn2Favored_zeroBetaH_noE2() {
        val atoms = listOf(
            SynthesisAtom(1, "C", 0f, 0f),
            SynthesisAtom(2, "Br", 60f, 0f)
        )
        val bonds = listOf(SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE))
        val report = analyze("Bromomethane", atoms, bonds)
        val halide = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ALKYL_HALIDE }
        val sn2 = halide.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2 }
        assertEquals(FeasibilityLevel.FAVORED, sn2.finalFeasibility)
        assertTrue("CH3Br has 0 β-H — E2 must NOT be offered", halide.options.none { it.option.title.contains("E2", true) })
    }

    // --- 20. Benzyl Bromide ---
    @Test
    fun m20_benzylBromide_sn2Favored_zeroBetaH_noE2() {
        val (ra, rb) = ring6()
        val extraAtoms = listOf(
            SynthesisAtom(7, "C", 0f, -120f),
            SynthesisAtom(8, "Br", 52f, -150f)
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("Benzyl Bromide", ra + extraAtoms, rb + extraBonds)
        val halide = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ALKYL_HALIDE }
        val sn2 = halide.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2 }
        assertEquals(FeasibilityLevel.FAVORED, sn2.finalFeasibility)
        assertTrue("Benzyl bromide has 0 β-H — E2 must NOT be offered", halide.options.none { it.option.title.contains("E2", true) })
    }

    // --- 21. Vinyl Bromide ---
    @Test
    fun m21_vinylBromide_sn2Blocked_offersPdCrossCoupling() {
        val atoms = listOf(
            SynthesisAtom(1, "C", 0f, 0f),
            SynthesisAtom(2, "C", 52f, -30f),
            SynthesisAtom(3, "Br", 104f, 0f)
        )
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.DOUBLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("Vinyl Bromide", atoms, bonds)
        val vinylBr = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.VINYL_HALIDE }
        val sn2 = vinylBr.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2 }
        assertEquals(FeasibilityLevel.UNFAVORABLE_BLOCKED, sn2.finalFeasibility)
        assertTrue(vinylBr.options.any { it.option.title.contains("Suzuki", true) })
        assertTrue(vinylBr.options.any { it.option.title.contains("Heck", true) })
    }

    // --- 22. 5-Bromopentanal ---
    @Test
    fun m22_fiveBromopentanal_nabh4ChemoselectiveLeavesPrimaryBr() {
        val atoms = listOf(
            SynthesisAtom(1, "Br", 0f, 0f),
            SynthesisAtom(2, "C", 52f, -30f),
            SynthesisAtom(3, "C", 104f, 0f),
            SynthesisAtom(4, "C", 156f, -30f),
            SynthesisAtom(5, "C", 208f, 0f),
            SynthesisAtom(6, "C", 260f, -30f),
            SynthesisAtom(7, "O", 260f, -90f)
        )
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
            SynthesisBond(3, 3, 4, SynthesisBondOrder.SINGLE),
            SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
            SynthesisBond(5, 5, 6, SynthesisBondOrder.SINGLE),
            SynthesisBond(6, 6, 7, SynthesisBondOrder.DOUBLE)
        )
        val report = analyze("5-Bromopentanal", atoms, bonds)
        val ald = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ALDEHYDE }
        val nabh4 = ald.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.MILD_HYDRIDE_NABH4 }
        assertEquals(SelectivityStatus.CHEMOSELECTIVE, nabh4.selectivityStatus)
        assertTrue(nabh4.conflicts.isEmpty())
    }

    // --- 23. 2-Methyl-2-propanol (tert-Butanol) ---
    @Test
    fun m23_tertButanol_zeroOxidation_offersHbrAndDehydration() {
        val atoms = listOf(
            SynthesisAtom(1, "C", 0f, 0f),
            SynthesisAtom(2, "C", -52f, -30f),
            SynthesisAtom(3, "C", 52f, -30f),
            SynthesisAtom(4, "C", 0f, 60f),
            SynthesisAtom(5, "O", 0f, -60f)
        )
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
            SynthesisBond(2, 1, 3, SynthesisBondOrder.SINGLE),
            SynthesisBond(3, 1, 4, SynthesisBondOrder.SINGLE),
            SynthesisBond(4, 1, 5, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("tert-Butanol", atoms, bonds)
        val alc = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.TERTIARY_ALCOHOL }
        assertTrue(
            "3° alcohol must have ZERO oxidation options (DMP/PCC/Jones)",
            alc.options.none {
                it.option.primaryReagent.contains("DMP", true) ||
                    it.option.primaryReagent.contains("PCC", true) ||
                    it.option.title.contains("Oxidation", true)
            }
        )
        assertTrue(alc.options.any { it.option.primaryReagent.contains("HBr", true) })
        assertTrue(alc.options.any { it.option.title.contains("Dehydration", true) })
    }

    // --- 24. Propylene Oxide ---
    @Test
    fun m24_propyleneOxide_epoxideOnly_regioselectiveOpeningNotes() {
        val atoms = listOf(
            SynthesisAtom(1, "C", 0f, 0f),     // CH2 (less substituted)
            SynthesisAtom(2, "C", 60f, 0f),    // CH (more substituted)
            SynthesisAtom(3, "O", 30f, -52f),  // epoxide O
            SynthesisAtom(4, "C", 112f, 30f)   // CH3
        )
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.SINGLE),
            SynthesisBond(3, 3, 1, SynthesisBondOrder.SINGLE),
            SynthesisBond(4, 2, 4, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("Propylene Oxide", atoms, bonds)
        val types = report.functionalGroups.map { it.type }.toSet()
        assertEquals(setOf(FunctionalGroupType.EPOXIDE), types)
        val epox = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.EPOXIDE }
        val combinedText = epox.options.joinToString(" ") { "${it.option.title} ${it.option.regioOrStereoNote.orEmpty()}" }
        assertTrue("Expected basic/nucleophilic less-substituted attack note", combinedText.contains("less-substituted", true) || combinedText.contains("less substituted", true))
        assertTrue("Expected acidic more-substituted attack note", combinedText.contains("more-substituted", true) || combinedText.contains("more substituted", true))
    }

    // --- 25. Benzaldehyde Ethylene Acetal ---
    @Test
    fun m25_benzaldehydeEthyleneAcetal_acetalOnly_acidLabileAndBaseStable() {
        val (ra, rb) = ring6()
        val extraAtoms = listOf(
            SynthesisAtom(7, "C", 0f, -120f),    // acetal C
            SynthesisAtom(8, "O", -45f, -165f),
            SynthesisAtom(9, "O", 45f, -165f),
            SynthesisAtom(10, "C", -30f, -215f),
            SynthesisAtom(11, "C", 30f, -215f)
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.SINGLE),
            SynthesisBond(9, 7, 9, SynthesisBondOrder.SINGLE),
            SynthesisBond(10, 8, 10, SynthesisBondOrder.SINGLE),
            SynthesisBond(11, 9, 11, SynthesisBondOrder.SINGLE),
            SynthesisBond(12, 10, 11, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("Benzaldehyde Ethylene Acetal", ra + extraAtoms, rb + extraBonds)
        assertTrue(report.functionalGroups.any { it.type == FunctionalGroupType.ACETAL })
        assertFalse("Must NOT report regular dialkyl ether", report.functionalGroups.any { it.type == FunctionalGroupType.DIALKYL_ETHER })
        assertFalse("Must NOT report cyclic ether", report.functionalGroups.any { it.type == FunctionalGroupType.CYCLIC_ETHER })

        val acetal = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.ACETAL }
        val text = acetal.options.joinToString(" ") {
            "${it.option.title} ${it.option.primaryReagent} ${it.option.regioOrStereoNote.orEmpty()} ${it.option.intrinsicNote.orEmpty()}"
        }
        assertTrue("Expected acid-labile H3O+ deprotection", text.contains("H₃O⁺", true) || text.contains("deprotection", true))
        assertTrue("Expected stability to bases/hydrides note", text.contains("stable", true) && (text.contains("base", true) || text.contains("hydride", true)))
    }

    // --- 26. Phenylacetylene ---
    @Test
    fun m26_phenylacetylene_terminalAlkyne_deprotonationSonogashiraClickLindlar() {
        val (ra, rb) = ring6()
        val extraAtoms = listOf(
            SynthesisAtom(7, "C", 0f, -120f),
            SynthesisAtom(8, "C", 0f, -180f)
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.TRIPLE)
        )
        val report = analyze("Phenylacetylene", ra + extraAtoms, rb + extraBonds)
        val alkyne = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.TERMINAL_ALKYNE }
        val allTitles = alkyne.options.joinToString(" | ") { "${it.option.title} (${it.option.primaryReagent})" }

        assertTrue("Expected n-BuLi/NaNH2 deprotonation, got $allTitles", allTitles.contains("NaNH₂", true) || allTitles.contains("BuLi", true))
        assertTrue("Expected Sonogashira, got $allTitles", allTitles.contains("Sonogashira", true))
        assertTrue("Expected CuAAC/Click, got $allTitles", allTitles.contains("CuAAC", true) || allTitles.contains("Click", true))
        assertTrue("Expected Lindlar, got $allTitles", allTitles.contains("Lindlar", true))
    }

    // --- 27. 4-Nitrobenzonitrile ---
    @Test
    fun m27_fourNitrobenzonitrile_h2PdCWarnsNitrile_selectiveFeOrSnCl2() {
        val (ra, rb) = ring6()
        val extraAtoms = listOf(
            SynthesisAtom(7, "N", 0f, -120f, formalCharge = 1),
            SynthesisAtom(8, "O", -52f, -150f),
            SynthesisAtom(9, "O", 52f, -150f, formalCharge = -1),
            SynthesisAtom(10, "C", 0f, 120f),
            SynthesisAtom(11, "N", 0f, 180f)
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
            SynthesisBond(9, 7, 9, SynthesisBondOrder.SINGLE),
            SynthesisBond(10, 4, 10, SynthesisBondOrder.SINGLE),
            SynthesisBond(11, 10, 11, SynthesisBondOrder.TRIPLE)
        )
        val report = analyze("4-Nitrobenzonitrile", ra + extraAtoms, rb + extraBonds)
        assertTrue(report.functionalGroups.any { it.type == FunctionalGroupType.NITRO })
        assertTrue(report.functionalGroups.any { it.type == FunctionalGroupType.NITRILE })

        val nitro = report.siteBundles.first { it.functionalGroup?.type == FunctionalGroupType.NITRO }
        val h2 = nitro.options.first { it.option.compatibilityClass == ReagentCompatibilityClass.CATALYTIC_HYDROGENATION_PD_C }
        assertTrue(
            "H2/Pd-C on 4-nitrobenzonitrile must warn about competing Nitrile reduction, got ${h2.conflicts}",
            h2.conflicts.any { it.otherGroupType == FunctionalGroupType.NITRILE }
        )
        assertTrue(
            "Nitro should also offer selective Fe/HCl or SnCl2 reduction",
            nitro.options.any { it.option.primaryReagent.contains("Fe", true) || it.option.primaryReagent.contains("SnCl₂", true) }
        )
    }

    // --- 28. Pyridine ---
    @Test
    fun m28_pyridine_aromaticC5H5N_zeroAlkenesOrAmines_snarC2C4_sluggishC3() {
        val atoms = (0 until 6).map { i ->
            val ang = (-90.0 + i * 60.0) * PI / 180.0
            SynthesisAtom(
                id = i + 1,
                element = if (i == 0) "N" else "C",
                x = (60f * cos(ang)).toFloat(),
                y = (60f * sin(ang)).toFloat()
            )
        }
        val bonds = (0 until 6).map { i ->
            SynthesisBond(
                id = i + 1,
                atom1Id = i + 1,
                atom2Id = ((i + 1) % 6) + 1,
                order = if (i % 2 == 0) SynthesisBondOrder.DOUBLE else SynthesisBondOrder.SINGLE
            )
        }
        val report = analyze("Pyridine", atoms, bonds)
        assertEquals("C₅H₅N", report.formula)
        assertEquals(0, report.functionalGroups.count { it.type == FunctionalGroupType.ALKENE })
        assertEquals(0, report.functionalGroups.count { it.type in setOf(FunctionalGroupType.PRIMARY_AMINE, FunctionalGroupType.SECONDARY_AMINE, FunctionalGroupType.TERTIARY_AMINE) })

        val c2 = report.electronicReport.easPositions.first { it.atomId == 2 }
        val c3 = report.electronicReport.easPositions.first { it.atomId == 3 }
        assertTrue("Pyridine C2 should be SₙAr favored", c2.isSnArSite)
        assertTrue(
            "Pyridine C3 EAS should be marked sluggish/harsh",
            c3.directingSummary.contains("sluggish", true) || c3.reactionNote.contains("harsh", true) || c3.ringElectronicState.label.contains("Deficient", true)
        )
    }

    // --- 29. Indole ---
    @Test
    fun m29_indole_fusedC8H7N_c3FavoredMajorEas() {
        // Benzene ring (1..6) fused on C5(4)-C6(5) to pyrrole (4, 5, 7(N), 8(C2), 9(C3))
        val r = 60f
        val (ra, rb) = ring6(startId = 1, explicitAromatic = true)
        // Put indole pyrrole ring fused on C2(id=2) and C3(id=3)
        val pyrroleAtoms = listOf(
            SynthesisAtom(7, "N", 110f, -50f),  // N1 bonded to C2(id=2)
            SynthesisAtom(8, "C", 145f, 0f),    // C2 bonded to N1 and C3
            SynthesisAtom(9, "C", 110f, 50f)    // C3 bonded to C2(8) and C3a(id=3)
        )
        val pyrroleBonds = listOf(
            SynthesisBond(7, 2, 7, SynthesisBondOrder.AROMATIC),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.AROMATIC),
            SynthesisBond(9, 8, 9, SynthesisBondOrder.AROMATIC),
            SynthesisBond(10, 9, 3, SynthesisBondOrder.AROMATIC)
        )
        val report = analyze("Indole", ra + pyrroleAtoms, rb + pyrroleBonds)
        assertEquals("C₈H₇N", report.formula)

        val c3 = report.electronicReport.easPositions.firstOrNull { it.atomId == 9 }
        assertNotNull("Expected Indole C3 EAS position", c3)
        assertEquals("Indole C3 must be Major/Favored EAS site", EasFavoredLevel.MAJOR_FAVORED, c3!!.favoredLevel)
    }

    // --- 30. Invalid 5-Bond Carbon Drawing ---
    @Test
    fun m30_fiveBondCarbon_doesNotCrash_reportsValenceWarning() {
        val atoms = listOf(
            SynthesisAtom(1, "C", 0f, 0f),
            SynthesisAtom(2, "C", 60f, 0f),
            SynthesisAtom(3, "C", -60f, 0f),
            SynthesisAtom(4, "C", 0f, 60f),
            SynthesisAtom(5, "C", 0f, -60f),
            SynthesisAtom(6, "O", 45f, 45f)
        )
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
            SynthesisBond(2, 1, 3, SynthesisBondOrder.SINGLE),
            SynthesisBond(3, 1, 4, SynthesisBondOrder.SINGLE),
            SynthesisBond(4, 1, 5, SynthesisBondOrder.SINGLE),
            SynthesisBond(5, 1, 6, SynthesisBondOrder.SINGLE)
        )
        val report = analyze("Invalid Pentavalent Carbon", atoms, bonds)
        assertTrue(
            "Expected a ValenceWarning for 5-bond carbon",
            report.valenceWarnings.any { it.atomId == 1 && it.observedBondOrderSum >= 5.0 }
        )
    }
}
