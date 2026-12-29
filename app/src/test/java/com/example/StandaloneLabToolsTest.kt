package com.example

import com.example.ui.calculators.labtape.STANDALONE_LAB_TOOLS
import com.example.ui.calculators.labtape.STANDALONE_LAB_TOOL_SECTIONS
import com.example.ui.calculators.labtape.resolveTapeUnit
import org.junit.Assert.*
import org.junit.Test

class StandaloneLabToolsTest {

    @Test
    fun testStandaloneLabToolsCuratedToScalarCalculators() {
        assertEquals("Should contain exactly 29 quantitative calculators", 29, STANDALONE_LAB_TOOLS.size)

        val expectedCategories = listOf(
            "Solutions & pH",
            "Stoichiometry & Reactions",
            "Physical Chemistry & Optics",
            "Unit Conversion"
        )
        assertEquals(expectedCategories, STANDALONE_LAB_TOOL_SECTIONS)
        assertEquals(expectedCategories, STANDALONE_LAB_TOOLS.map { it.category }.distinct())

        // Verify IDs are all unique
        val ids = STANDALONE_LAB_TOOLS.map { it.id }
        assertEquals("All tool IDs should be unique", ids.size, ids.distinct().size)

        // Verify non-formula / drawing / safety / digitizer / duplicate tools are removed
        val removedIds = listOf(
            "chem_sketch", "structure_analyzer", "project_workflow",
            "tlc_analyzer", "nmr_analyzer", "carbon_nmr_analyzer", "heteroatom_nmr_analyzer",
            "ir_lookup", "raman_analyzer", "eds_analyzer", "ph_strip_analyzer",
            "color_meter", "color_difference", "calibration_curve", "digital_ruler",
            "nanoparticle_analyzer", "solubility_predictor", "chemical_equation_balancer",
            "solvent_miscibility", "material_analysis", "chemical_databases",
            "offline_sds", "chemical_incompatibility", "emergency_first_aid", "nfpa_704",
            "ghs_symbols", "labware_cleaning", "waste_disposal", "spill_neutralization",
            "periodic_table", "lab_calc_sheet", "stopwatch", "multitimer",
            "my_materials", "notebook", "scientific_reference_center", "osmotic_pressure"
        )
        removedIds.forEach { removed ->
            assertFalse("Non-scalar tool '$removed' must be removed", ids.contains(removed))
        }

        // Verify test tags and routes are valid
        STANDALONE_LAB_TOOLS.forEach { tool ->
            assertTrue("Tool ${tool.id} has empty title", tool.title.isNotBlank())
            assertTrue("Tool ${tool.id} has empty subtitle", tool.subtitle.isNotBlank())
            assertTrue("Tool ${tool.id} has empty route", tool.route.isNotBlank())
            assertTrue("Tool ${tool.id} has empty testTag", tool.testTag.isNotBlank())
            assertTrue("Tool ${tool.id} route should indicate importMode", tool.route.contains("importMode=true"))
        }
    }

    @Test
    fun testResolveTapeUnitExplicitAndFallback() {
        assertEquals("M", resolveTapeUnit("M", "Molarity"))
        assertEquals("m", resolveTapeUnit("m", "Length"))
        assertEquals("mL", resolveTapeUnit("mL", "Volume"))
        assertEquals("g/mol", resolveTapeUnit("g/mol", "MW(H2O)"))
        assertEquals("kJ/mol", resolveTapeUnit("kJ/mol", "Delta G"))
        assertEquals("M", resolveTapeUnit(null, "Molarity (M)"))
        assertEquals("g", resolveTapeUnit("", "Mass of NaCl (g)"))
        assertEquals("g/mol", resolveTapeUnit("none", "Molar Mass (g/mol)"))
        assertEquals("mL", resolveTapeUnit(null, "Stock Vol of HCl for 1 N (mL)"))
        assertEquals("none", resolveTapeUnit(null, "MW(H2O)"))
        assertEquals("none", resolveTapeUnit(null, "Calculation"))
        assertEquals("pKa", resolveTapeUnit("pKa", "Acid pKa"))
        assertEquals("s⁻¹", resolveTapeUnit("s⁻¹", "Rate constant k"))
        assertEquals("h⁻¹", resolveTapeUnit("h⁻¹", "Decay rate"))
        assertEquals("C", resolveTapeUnit("C", "Charge Q"))
        assertEquals("mol/kg", resolveTapeUnit("mol/kg", "Molality"))
        assertEquals("M⁻¹·cm⁻¹", resolveTapeUnit("M⁻¹·cm⁻¹", "Molar absorptivity"))
        assertEquals("kDa", resolveTapeUnit("kDa", "Protein MW"))
        assertEquals("mOsm/L", resolveTapeUnit("mOsm/L", "Osmolarity"))
        assertEquals("eq", resolveTapeUnit("eq", "Electrons transferred"))
        assertEquals("M⁻¹·cm⁻¹", resolveTapeUnit(null, "Epsilon (M⁻¹·cm⁻¹)"))
    }
}
