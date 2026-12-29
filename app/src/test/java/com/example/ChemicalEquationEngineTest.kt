package com.example

import com.example.ui.calculators.equationbalancer.AlgebraReactionStep
import com.example.ui.calculators.equationbalancer.ChemicalEquationBalancerViewModel
import com.example.ui.calculators.equationbalancer.ChemicalFormatter
import com.example.ui.calculators.equationbalancer.ChemicalSpeciesParser
import com.example.ui.calculators.equationbalancer.IonicEquationEngine
import com.example.ui.calculators.equationbalancer.ReactionAlgebraEngine
import com.example.ui.calculators.equationbalancer.balanceChemicalEquation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChemicalEquationEngineTest {

    // -----------------------------------------------------------------------
    // 1. Required Case: AgNO3 + CaCl2 -> AgCl + Ca(NO3)2 (Ionic + Net Ionic)
    // -----------------------------------------------------------------------
    @Test
    fun testAgNO3AndCaCl2CompleteAndNetIonic() {
        val result = IonicEquationEngine.generate("AgNO3 + CaCl2 -> AgCl + Ca(NO3)2")
        assertTrue(result.isApplicable)
        assertTrue("States should be auto-inferred when omitted", result.statesAutoInferred)

        // Molecular with states: 2 AgNO₃(aq) + CaCl₂(aq) → 2 AgCl(s) + Ca(NO₃)₂(aq)
        assertEquals(
            "2 AgNO₃(aq) + CaCl₂(aq) → 2 AgCl(s) + Ca(NO₃)₂(aq)",
            result.molecularUnicode
        )
        assertEquals(
            "\\ce{2 AgNO3(aq) + CaCl2(aq) -> 2 AgCl(s) + Ca(NO3)2(aq)}",
            result.molecularLatex
        )

        // Spectator ions: Ca²⁺ and NO₃⁻
        val spectatorKeys = result.spectatorIons.map { it.ionKey }.toSet()
        assertEquals(setOf("Ca|2", "NO3|-1"), spectatorKeys)

        // Net ionic reduced by GCD to minimal integers: Ag⁺(aq) + Cl⁻(aq) → AgCl(s)
        assertEquals(2, result.netIonicReactants.size)
        assertEquals(1, result.netIonicProducts.size)
        assertEquals("Ag⁺(aq) + Cl⁻(aq) → AgCl(s)", result.netIonicUnicode)
        assertEquals("\\ce{Ag^+(aq) + Cl^-(aq) -> AgCl(s)}", result.netIonicLatex)
    }

    // -----------------------------------------------------------------------
    // 2. Required Case: HCl + NaOH -> NaCl + H2O (Neutralization Net Ionic)
    // -----------------------------------------------------------------------
    @Test
    fun testHClAndNaOHNeutralizationNetIonic() {
        val result = IonicEquationEngine.generate("HCl + NaOH -> NaCl + H2O")
        assertTrue(result.isApplicable)
        assertTrue(result.statesAutoInferred)

        val spectatorKeys = result.spectatorIons.map { it.ionKey }.toSet()
        assertEquals(setOf("Na|1", "Cl|-1"), spectatorKeys)

        assertEquals("H⁺(aq) + OH⁻(aq) → H₂O(l)", result.netIonicUnicode)
        assertEquals("\\ce{H^+(aq) + OH^-(aq) -> H2O(l)}", result.netIonicLatex)
    }

    // -----------------------------------------------------------------------
    // 3. Required Case: Redox Ionic Balance (MnO4- + Fe2+ + H+ -> Mn2+ + Fe3+ + H2O)
    // -----------------------------------------------------------------------
    @Test
    fun testPermanganateIronRedoxChargeBalance() {
        val result = balanceChemicalEquation("MnO4- + Fe2+ + H+ -> Mn2+ + Fe3+ + H2O")
        assertTrue(result.isBalanced)
        assertTrue(result.hasIonicSpecies)

        assertEquals(listOf(1, 5, 8), result.reactants.map { it.coefficient })
        assertEquals(listOf(1, 5, 4), result.products.map { it.coefficient })

        assertNotNull(result.chargeCheck)
        assertEquals(17, result.chargeCheck!!.reactantCharge)
        assertEquals(17, result.chargeCheck!!.productCharge)
        assertEquals("+17", result.chargeCheck!!.reactantDisplay)
        assertEquals("+17", result.chargeCheck!!.productDisplay)
        assertTrue(result.chargeCheck!!.isBalanced)

        val chargeAudit = result.conservationAudit.find { it.label == "Charge" }
        assertNotNull(chargeAudit)
        assertTrue(chargeAudit!!.isCharge)
        assertEquals("+17", chargeAudit.reactantDisplay)
        assertEquals("+17", chargeAudit.productDisplay)

        // Unicode formatting check
        assertEquals(
            "MnO₄⁻ + 5 Fe²⁺ + 8 H⁺ → Mn²⁺ + 5 Fe³⁺ + 4 H₂O",
            result.balancedUnicode
        )
    }

    // -----------------------------------------------------------------------
    // 4. Required Case: Reaction Algebra (Hess's Law CO Formation)
    // -----------------------------------------------------------------------
    @Test
    fun testHessLawCOFormation() {
        val steps = listOf(
            AlgebraReactionStep(
                id = "1",
                equationText = "C(s) + O2(g) -> CO2(g)",
                multiplier = 1.0,
                isReversed = false,
                deltaHKj = -393.5
            ),
            AlgebraReactionStep(
                id = "2",
                equationText = "CO(g) + 0.5 O2(g) -> CO2(g)",
                multiplier = 1.0,
                isReversed = true,
                deltaHKj = -283.0
            )
        )

        val result = ReactionAlgebraEngine.combine(steps, normalizeToIntegers = false)
        assertTrue(result.isSuccess)
        assertEquals("C(s) + ½ O₂(g) → CO(g)", result.netEquationUnicode)
        assertEquals("\\ce{C(s) + 1/2 O2(g) -> CO(g)}", result.netEquationLatex)

        assertEquals(1, result.canceledIntermediates.size)
        assertEquals("CO2", result.canceledIntermediates.first().term.formula)
        assertEquals("g", result.canceledIntermediates.first().term.state)
        assertEquals(1.0, result.canceledIntermediates.first().canceledAmount, 1e-6)

        assertNotNull(result.netDeltaHKj)
        assertEquals(-110.5, result.netDeltaHKj!!, 1e-4)

        // Also check normalizeToIntegers = true -> 2 C(s) + O₂(g) → 2 CO(g), ΔH = -221.0 kJ/mol
        val normalized = ReactionAlgebraEngine.combine(steps, normalizeToIntegers = true)
        assertTrue(normalized.isSuccess)
        assertEquals(2, normalized.integerScaleFactor)
        assertEquals("2 C(s) + O₂(g) → 2 CO(g)", normalized.netEquationUnicode)
        assertEquals(-221.0, normalized.netDeltaHKj!!, 1e-4)
    }

    // -----------------------------------------------------------------------
    // 5. Additional Scientific Edge Cases
    // -----------------------------------------------------------------------
    @Test
    fun testDichromateIronRedoxWithCaretAndUnicodeCharges() {
        val caretResult = balanceChemicalEquation("Cr2O7^2- + Fe2+ + H+ -> Cr3+ + Fe3+ + H2O")
        assertTrue(caretResult.isBalanced)
        assertEquals(listOf(1, 6, 14), caretResult.reactants.map { it.coefficient })
        assertEquals(listOf(2, 6, 7), caretResult.products.map { it.coefficient })
        assertEquals(24, caretResult.chargeCheck!!.reactantCharge)
        assertEquals(24, caretResult.chargeCheck!!.productCharge)

        val unicodeResult = balanceChemicalEquation("Cr₂O₇²⁻ + Fe²⁺ + H⁺ → Cr³⁺ + Fe³⁺ + H₂O")
        assertTrue(unicodeResult.isBalanced)
        assertEquals(listOf(1, 6, 14), unicodeResult.reactants.map { it.coefficient })
        assertEquals(listOf(2, 6, 7), unicodeResult.products.map { it.coefficient })
    }

    @Test
    fun testElectronHalfReactionBalancing() {
        val half = balanceChemicalEquation("MnO4- + H+ + e- -> Mn2+ + H2O")
        assertTrue(half.isBalanced)
        assertEquals(listOf(1, 8, 5), half.reactants.map { it.coefficient })
        assertEquals(listOf(1, 4), half.products.map { it.coefficient })
        assertEquals(2, half.chargeCheck!!.reactantCharge)
        assertEquals(2, half.chargeCheck!!.productCharge)
        assertTrue(half.balancedUnicode.contains("5 e⁻"))
    }

    @Test
    fun testNonIonicMolecularCombustionNotApplicableForIonic() {
        val result = IonicEquationEngine.generate("C6H12O6 + 6 O2 -> 6 CO2 + 6 H2O")
        assertFalse(result.isApplicable)
        assertEquals(
            "Non-ionic / molecular reaction — no aqueous electrolyte dissociation.",
            result.reasonIfNotApplicable
        )
    }

    @Test
    fun testWeakAcidNeutralizationKeepsWeakAcidIntact() {
        val result = IonicEquationEngine.generate("CH3COOH(aq) + NaOH(aq) -> CH3COONa(aq) + H2O(l)")
        assertTrue(result.isApplicable)
        assertEquals(setOf("Na|1"), result.spectatorIons.map { it.ionKey }.toSet())
        assertEquals("CH₃COOH(aq) + OH⁻(aq) → CH₃COO⁻(aq) + H₂O(l)", result.netIonicUnicode)
    }

    @Test
    fun testEquilibriumConstantCombinationPreset() {
        val preset = ReactionAlgebraEngine.presets[2]
        val result = ReactionAlgebraEngine.combine(preset.steps)
        assertTrue(result.isSuccess)
        assertEquals("A(aq) ⇌ C(aq)", result.netEquationUnicode)
        assertEquals(1, result.canceledIntermediates.size)
        assertEquals("B", result.canceledIntermediates.first().term.formula)
        assertNotNull(result.netEquilibriumK)
        assertEquals(10.0, result.netEquilibriumK!!, 1e-6)
        assertNull(result.netDeltaHKj)
    }

    @Test
    fun testSpeciesParserHandlesFlexibleNotationAndStates() {
        val fe = ChemicalSpeciesParser.parseSpecies("Fe^2+(aq)")
        assertEquals("Fe", fe.coreFormula)
        assertEquals(2, fe.charge)
        assertEquals("aq", fe.state)

        val so4 = ChemicalSpeciesParser.parseSpecies("SO₄²⁻(aq)")
        assertEquals("SO4", so4.coreFormula)
        assertEquals(-2, so4.charge)
        assertEquals("aq", so4.state)
        assertEquals(mapOf("S" to 1, "O" to 4), so4.atomCounts)

        val e = ChemicalSpeciesParser.parseSpecies("e-")
        assertTrue(e.isElectron)
        assertEquals(-1, e.charge)
        assertTrue(e.atomCounts.isEmpty())

        val hydrate = ChemicalSpeciesParser.parseSpecies("CuSO4.5H2O(s)")
        assertEquals("s", hydrate.state)
        assertEquals(mapOf("Cu" to 1, "S" to 1, "O" to 9, "H" to 10), hydrate.atomCounts)
        assertEquals("CuSO₄·5H₂O", ChemicalFormatter.formatFormulaUnicode("CuSO4.5H2O"))
    }

    @Test
    fun testViewModelBackwardCompatibilityAndPresets() {
        val vm = ChemicalEquationBalancerViewModel()
        assertTrue(vm.uiState.value.isBalanced)
        assertEquals("C6H12O6 + 6 O2 -> 6 CO2 + 6 H2O", vm.uiState.value.balancedEquation)
        assertFalse(vm.uiState.value.hasIonicSpecies)
        assertNull(vm.uiState.value.chargeCheck)

        // All presets should balance cleanly
        for (preset in vm.presets) {
            vm.selectPreset(preset)
            assertTrue("Preset failed to balance: ${preset.name}", vm.uiState.value.isBalanced)
            assertNull("Unexpected error for ${preset.name}: ${vm.uiState.value.errorMessage}", vm.uiState.value.errorMessage)
        }
    }
}
