package com.example

import com.example.ui.safety.cleaning.CleaningProtocolRepository
import com.example.ui.safety.cleaning.LabwareType
import com.example.ui.safety.cleaning.ResidueType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CleaningProtocolRepositoryTest {

    private val repository = CleaningProtocolRepository()

    @Test
    fun all140CombinationsProduceCompleteProtocols() {
        assertEquals(14, ResidueType.entries.size)
        assertEquals(10, LabwareType.entries.size)

        for (residue in ResidueType.entries) {
            for (labware in LabwareType.entries) {
                val protocol = repository.getProtocol(residue, labware)
                assertTrue("PPE missing for $residue / $labware", protocol.ppeAndSafety.isNotEmpty())
                assertTrue("Critical warnings missing for $residue / $labware", protocol.criticalWarnings.isNotEmpty())
                assertTrue("Steps missing for $residue / $labware", protocol.steps.isNotEmpty())
                assertTrue("Drying/Verification missing for $residue / $labware", protocol.dryingAndVerification.isNotEmpty())
                assertTrue("Waste disposal missing for $residue / $labware", protocol.wasteDisposal.isNotEmpty())
            }
        }
    }

    @Test
    fun volumetricAndFrittedGlassWarningsAreEnforced() {
        val volumetricGrease = repository.getProtocol(ResidueType.ORGANIC_GREASE, LabwareType.VOLUMETRIC_GLASS)
        val joinedVolWarnings = volumetricGrease.criticalWarnings.joinToString(" ")
        assertTrue(joinedVolWarnings.contains("110°C"))
        assertTrue(joinedVolWarnings.contains("base bath", ignoreCase = true))
        assertTrue(volumetricGrease.steps.any { it.contains("2% phosphate-free detergent", ignoreCase = true) })

        val frittedP2O5 = repository.getProtocol(ResidueType.PHOSPHATE_SULFUR_P2O5, LabwareType.FRITTED_GLASS)
        assertTrue(frittedP2O5.reagentRecipes.any { it.contains("1:7") && it.contains("0.4 L") && it.contains("2.8 L") })
        assertTrue(frittedP2O5.criticalWarnings.any { it.contains("base bath", ignoreCase = true) })
        assertTrue(frittedP2O5.dryingAndVerification.any { it.contains("3×", ignoreCase = true) && it.contains("air dry", ignoreCase = true) })
    }

    @Test
    fun chlorideAndUltraTraceOrganicsRulesHold() {
        val chloride = repository.getProtocol(ResidueType.CHLORIDE_PREP, LabwareType.BOROSILICATE_GLASS)
        assertTrue(chloride.criticalWarnings.any { it.contains("HCl") })
        assertFalse(
            "CHLORIDE_PREP should not trigger strong-acid BUDDY RULE",
            chloride.criticalWarnings.any { it.contains("BUDDY RULE", ignoreCase = true) }
        )

        val lcms = repository.getProtocol(ResidueType.ULTRA_TRACE_ORGANICS, LabwareType.BOROSILICATE_GLASS)
        assertTrue(lcms.dryingAndVerification.any { it.contains("Air dry", ignoreCase = true) })
        assertFalse(lcms.dryingAndVerification.any { it.startsWith("Oven dry", ignoreCase = true) })
    }

    @Test
    fun carbonizedAndStubbornMetalHazardsAreMaterialAware() {
        val nochromixGlass = repository.getProtocol(ResidueType.CARBONIZED_ORGANIC, LabwareType.BOROSILICATE_GLASS)
        assertTrue(nochromixGlass.reagentRecipes.any { it.contains("Nochromix") })
        assertTrue(nochromixGlass.wasteDisposal.any { it.contains("bicarbonate", ignoreCase = true) })
        assertTrue(nochromixGlass.criticalWarnings.any { it.contains("BUDDY RULE", ignoreCase = true) })

        val nochromixPlastic = repository.getProtocol(ResidueType.CARBONIZED_ORGANIC, LabwareType.PLASTICWARE)
        assertTrue(nochromixPlastic.criticalWarnings.any { it.contains("Do NOT use Nochromix", ignoreCase = true) })

        val aquaRegiaGlass = repository.getProtocol(ResidueType.STUBBORN_METALS, LabwareType.BOROSILICATE_GLASS)
        assertTrue(aquaRegiaGlass.criticalWarnings.any { it.contains("acetone", ignoreCase = true) })
        assertTrue(aquaRegiaGlass.criticalWarnings.any { it.contains("BUDDY RULE", ignoreCase = true) })
        assertTrue(aquaRegiaGlass.wasteDisposal.any { it.contains("vented", ignoreCase = true) })
    }

    @Test
    fun specializedLabwareMaterialOverridesAreEnforced() {
        val pipettes = repository.getProtocol(ResidueType.GENERAL_ROUTINE, LabwareType.GLASS_PIPETTES)
        assertTrue(pipettes.steps.any { it.contains("10–12 warm tap water cycles") })
        assertTrue(pipettes.dryingAndVerification.any { it.contains("tips pointing up", ignoreCase = true) })

        val nmrEpr = repository.getProtocol(ResidueType.STUBBORN_METALS, LabwareType.NMR_EPR_TUBES)
        assertTrue(nmrEpr.steps.any { it.contains("OFF the NMR tube cleaner") })
        assertTrue(nmrEpr.steps.any { it.contains("EPR tubes") && it.contains("do NOT force", ignoreCase = true) })

        val syringes = repository.getProtocol(ResidueType.ORGANIC_GREASE, LabwareType.GLASS_SYRINGE_BARRELS)
        assertTrue(syringes.criticalWarnings.any { it.contains("non-interchangeable", ignoreCase = true) })
        assertTrue(syringes.criticalWarnings.any { it.contains("OVEN SAFETY", ignoreCase = true) })

        val ptfe = repository.getProtocol(ResidueType.ORGANIC_GREASE, LabwareType.PTFE_AND_SEALS)
        assertTrue(ptfe.criticalWarnings.any { it.contains("isopropanol", ignoreCase = true) })
        assertTrue(ptfe.dryingAndVerification.any { it.contains("75°C") })

        val washer = repository.getProtocol(ResidueType.PHOSPHATE_SULFUR_P2O5, LabwareType.AUTOMATED_WASHER)
        assertTrue(washer.reagentRecipes.any { it.contains("Tergajet") && it.contains("Solujet") && it.contains("Citrajet") })
        assertTrue(washer.criticalWarnings.any { it.contains("Jet-Dry") })

        val optics = repository.getProtocol(ResidueType.GENERAL_ROUTINE, LabwareType.DELICATE_METALS_OPTICS)
        assertTrue(optics.reagentRecipes.any { it.contains("Luminox") && it.contains("Detergent 8") })
        assertTrue(optics.criticalWarnings.any { it.contains("KBr") })
    }
}
