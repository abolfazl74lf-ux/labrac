package com.example

import com.example.ui.calculators.xrd.CifPowderSimulator
import com.example.ui.calculators.xrd.CodOnlineClient
import com.example.ui.calculators.xrd.XrdAnode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CifCodSimulatorTest {

    @Test
    fun cifParser_parsesCellWithUncertaintyAndSymOps() {
        val sampleCif = """
            data_test_nacl
            _cell_length_a 5.6402(4)
            _cell_length_b 5.6402(4)
            _cell_length_c 5.6402(4)
            _cell_angle_alpha 90
            _cell_angle_beta 90
            _cell_angle_gamma 90
            _space_group_name_H-M_alt 'F m -3 m'
            loop_
            _space_group_symop_operation_xyz
            'x, y, z'
            'x+1/2, y+1/2, z'
            loop_
            _atom_site_label
            _atom_site_type_symbol
            _atom_site_fract_x
            _atom_site_fract_y
            _atom_site_fract_z
            _atom_site_occupancy
            Na1 Na+ 0.0 0.0 0.0 1.0
            Cl1 Cl- 0.5 0.0 0.0 1.0
        """.trimIndent()

        val parsed = CifPowderSimulator.parseCif(sampleCif)
        assertNotNull(parsed)
        parsed!!
        assertEquals(5.6402, parsed.a, 1e-4)
        assertEquals("F m -3 m", parsed.spaceGroup)
        assertEquals(2, parsed.symOps.size)
        assertEquals(2, parsed.asymmetricSites.size)
        assertEquals("Na", parsed.asymmetricSites[0].element)
        assertEquals("Cl", parsed.asymmetricSites[1].element)
    }

    @Test
    fun evalSymExpr_evaluatesFractionsSignsAndWrapping() {
        assertEquals(0.75, CifPowderSimulator.evalSymExpr("1/2+x", 0.25, 0.0, 0.0), 1e-6)
        assertEquals(0.75, CifPowderSimulator.evalSymExpr("-x", 0.25, 0.0, 0.0), 1e-6)
        assertEquals(0.0, CifPowderSimulator.evalSymExpr("1/2+x+y", 0.25, 0.25, 0.0), 1e-6)
        assertEquals(0.25, CifPowderSimulator.evalSymExpr("-z+0.5", 0.0, 0.0, 0.25), 1e-6)
    }

    @Test
    fun simulator_anataseCifMatchesExpectedPeaksAndDSpacings() {
        // Anatase TiO2 (I41/amd, origin choice 2 subset generating all 4 Ti + 8 O sites)
        val anataseCif = """
            data_anatase
            _cell_length_a 3.7845(2)
            _cell_length_b 3.7845(2)
            _cell_length_c 9.5143(5)
            _cell_angle_alpha 90
            _cell_angle_beta 90
            _cell_angle_gamma 90
            _space_group_name_H-M_alt 'I 41/a m d'
            loop_
            _space_group_symop_operation_xyz
            'x, y, z'
            'x, y, -z+3/4'
            '-x, -y, -z'
            '-x, -y, z+1/4'
            'x+1/2, y+1/2, z+1/2'
            'x+1/2, y+1/2, -z+1/4'
            '-x+1/2, -y+1/2, -z+1/2'
            '-x+1/2, -y+1/2, z+3/4'
            loop_
            _atom_site_label
            _atom_site_fract_x
            _atom_site_fract_y
            _atom_site_fract_z
            Ti1 0.0 0.25 0.375
            O1 0.0 0.25 0.167
        """.trimIndent()

        val parsed = CifPowderSimulator.parseCif(anataseCif)
        assertNotNull(parsed)
        val expanded = CifPowderSimulator.expandUnitCell(parsed!!)
        assertEquals("Anatase conventional cell has 4 Ti + 8 O = 12 atoms", 12, expanded.size)

        val phase = CifPowderSimulator.simulatePowderPhase(
            structure = parsed,
            id = "COD-test-anatase",
            name = "Anatase",
            formula = "TiO2",
            source = "COD #test",
            wavelengthA = XrdAnode.CU_KA.wavelengthA,
            twoThetaMin = 10.0,
            twoThetaMax = 80.0
        )
        assertNotNull(phase)
        phase!!
        assertEquals("Tetragonal", phase.crystalSystem)
        assertEquals("COD #test", phase.source)

        // Strongest peak of Anatase is (101) at d ≈ 3.516 Å
        val strongest = phase.peaks.maxByOrNull { it.intensity }!!
        assertEquals(100f, strongest.intensity, 0.5f)
        assertEquals(3.516, strongest.dSpacing.toDouble(), 0.03)
    }

    @Test
    fun simulator_fccGoldExhibitsSystematicAbsences() {
        // Minimal explicit FCC lattice using the 4 centering translations
        val fccGoldCif = """
            data_gold
            _cell_length_a 4.0782
            _cell_length_b 4.0782
            _cell_length_c 4.0782
            _cell_angle_alpha 90
            _cell_angle_beta 90
            _cell_angle_gamma 90
            _space_group_name_H-M_alt 'F m -3 m'
            loop_
            _space_group_symop_operation_xyz
            'x, y, z'
            'x+1/2, y+1/2, z'
            'x+1/2, y, z+1/2'
            'x, y+1/2, z+1/2'
            loop_
            _atom_site_label
            _atom_site_type_symbol
            _atom_site_fract_x
            _atom_site_fract_y
            _atom_site_fract_z
            Au1 Au 0 0 0
        """.trimIndent()

        val parsed = CifPowderSimulator.parseCif(fccGoldCif)!!
        val phase = CifPowderSimulator.simulatePowderPhase(
            structure = parsed,
            id = "COD-gold",
            name = "Gold",
            formula = "Au",
            source = "COD #gold",
            wavelengthA = XrdAnode.CU_KA.wavelengthA,
            twoThetaMin = 20.0,
            twoThetaMax = 90.0
        )!!

        assertEquals("Cubic", phase.crystalSystem)
        // (100) d = 4.078 Å and (110) d = 2.884 Å MUST be absent in FCC
        assertTrue("FCC (100) must be absent", phase.peaks.none { kotlin.math.abs(it.dSpacing - 4.0782f) < 0.05f })
        assertTrue("FCC (110) must be absent", phase.peaks.none { kotlin.math.abs(it.dSpacing - 2.8837f) < 0.05f })
        // (111) d ≈ 2.355 Å must be strongest
        val strongest = phase.peaks.maxByOrNull { it.intensity }!!
        assertEquals(2.355, strongest.dSpacing.toDouble(), 0.02)
    }

    @Test
    fun codClient_buildSearchUrlWithStrictMaxAndQueries() {
        val url = CodOnlineClient.buildSearchUrl(
            includedElements = listOf("Ti", "O"),
            strictElementsOnly = true,
            textQuery = "anatase",
            formulaQuery = "Ti O2"
        )
        assertTrue(url.startsWith("https://www.crystallography.net/cod/result?format=json"))
        assertTrue(url.contains("el1=Ti"))
        assertTrue(url.contains("el2=O"))
        assertTrue(url.contains("strictmax=2"))
        assertTrue(url.contains("text=anatase"))
        assertTrue(url.contains("formula=Ti+O2") || url.contains("formula=Ti%20O2"))
    }

    @Test
    fun codClient_deduplicatesIdenticalSpaceGroupAndCellKeepingPolymorphs() {
        val json = """
            [
              {"file":"1010942","formula":"- O2 Ti -","mineral":"Anatase","sg":"I 41/a m d","a":"3.784","b":"3.784","c":"9.515"},
              {"file":"9008213","formula":"- O2 Ti -","mineral":"Anatase","sg":"I 41/a m d","a":"3.785(2)","b":"3.785(2)","c":"9.514(3)"},
              {"file":"9004141","formula":"- O2 Ti -","mineral":"Rutile","sg":"P 42/m n m","a":"4.594","b":"4.594","c":"2.959"}
            ]
        """.trimIndent()

        val candidates = CodOnlineClient.parseAndDeduplicateResults(json)
        assertEquals("Should merge duplicate Anatase entries while preserving Rutile polymorph", 2, candidates.size)
        assertEquals("1010942", candidates[0].codId)
        assertEquals("Anatase", candidates[0].name)
        assertEquals("9004141", candidates[1].codId)
        assertEquals("Rutile", candidates[1].name)
    }
}
