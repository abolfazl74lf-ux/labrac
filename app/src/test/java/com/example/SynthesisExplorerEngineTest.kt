package com.example

import com.example.data.reagents.ReagentRepository
import com.example.ui.calculators.synthesisexplorer.MolSketchGraphAdapter
import com.example.ui.calculators.synthesisexplorer.MolecularFormulaFormatter
import com.example.ui.calculators.synthesisexplorer.SampleMolecules
import com.example.ui.calculators.synthesisexplorer.SelectivityStatus
import com.example.ui.calculators.synthesisexplorer.SiteDetectorEngine
import com.example.ui.calculators.synthesisexplorer.SiteReactivityEngine
import com.example.ui.calculators.synthesisexplorer.SiteType
import com.example.ui.calculators.synthesisexplorer.SynthesisTitleFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SynthesisExplorerEngineTest {

    private val reagents = ReagentRepository().reagents

    @Test
    fun secButylphenol_detectsPhenolBenzylicAndOrthoActivatedCh() {
        val mol = SampleMolecules.fourSecButylphenol()
        val sites = SiteDetectorEngine.detectSites(mol)

        val phenol = sites.firstOrNull { it.siteType == SiteType.PHENOL }
        assertNotNull("Expected PHENOL site to be detected", phenol)
        assertTrue(sites.none { it.siteType == SiteType.PRIMARY_ALCOHOL })
        assertTrue(sites.none { it.siteType == SiteType.SECONDARY_ALCOHOL })
        assertTrue(sites.none { it.siteType == SiteType.TERTIARY_ALCOHOL })

        val phenolReactivity = SiteReactivityEngine.analyzeSite(mol, phenol!!, reagents)
        assertTrue(
            "Phenol should not suggest DMP/PCC oxidation",
            phenolReactivity.transformOptions.none {
                it.reagentLabel.contains("DMP", ignoreCase = true) ||
                    it.reagentLabel.contains("PCC", ignoreCase = true)
            }
        )

        val benzylic = sites.firstOrNull { it.siteType == SiteType.BENZYLIC_CH && it.primaryAtomId == 8 }
        assertNotNull("Expected BENZYLIC_CH on sec-butyl methine carbon (id=8)", benzylic)

        val orthoCh = sites.firstOrNull { it.siteType == SiteType.AROMATIC_CH && it.primaryAtomId == 2 }
        assertNotNull("Expected AROMATIC_CH at ortho carbon id=2", orthoCh)
        assertEquals("Ortho-Activated by -OH", orthoCh!!.easProfile?.overallStatus)
        assertTrue(orthoCh.easProfile?.isFavoredPosition == true)
    }

    @Test
    fun ketoEster_nabh4Chemoselective_lialh4WarnsAboutEster() {
        val mol = SampleMolecules.ethyl4Oxopentanoate()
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
        val mol = SampleMolecules.nitrobenzene()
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
    fun allSixSampleMolecules_haveValidFormulasSitesAndRoundTrip() {
        val samples = SampleMolecules.all
        assertEquals(6, samples.size)

        samples.forEach { entry ->
            val formula = MolecularFormulaFormatter.format(entry.molecule)
            assertTrue("Expected non-blank formula for ${entry.name}", formula.isNotBlank())
            val sites = SiteDetectorEngine.detectSites(entry.molecule)
            assertTrue("Expected reactive sites for ${entry.name}", sites.isNotEmpty())
            val roundTrip = MolSketchGraphAdapter.fromMolSketch(
                MolSketchGraphAdapter.toMolSketch(entry.molecule),
                title = entry.name
            )
            assertEquals(entry.molecule.atoms.size, roundTrip.atoms.size)
            assertEquals(entry.molecule.bonds.size, roundTrip.bonds.size)
        }
    }

    @Test
    fun titleFormatter_stripsStaleParentheticalRawFormulas() {
        assertEquals("Structure", SynthesisTitleFormatter.cleanTitle("Structure (C5H8O)"))
        assertEquals("MolSketch", SynthesisTitleFormatter.cleanTitle("MolSketch (C₁₀H₁₄O)"))
        assertEquals("4-sec-Butylphenol", SynthesisTitleFormatter.cleanTitle("4-sec-Butylphenol"))
        assertEquals("Custom Structure", SynthesisTitleFormatter.cleanTitle("   "))
    }
}
