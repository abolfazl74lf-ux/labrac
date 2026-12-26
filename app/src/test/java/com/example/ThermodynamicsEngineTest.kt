package com.example

import com.example.ui.calculators.physical.thermo.KeqDirectionMode
import com.example.ui.calculators.physical.thermo.ReactionDirection
import com.example.ui.calculators.physical.thermo.SpontaneityStatus
import com.example.ui.calculators.physical.thermo.ThermoEnergyUnit
import com.example.ui.calculators.physical.thermo.ThermoPresets
import com.example.ui.calculators.physical.thermo.ThermoTempUnit
import com.example.ui.calculators.physical.thermo.ThermodynamicsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ln

class ThermodynamicsEngineTest {

    @Test
    fun haberAmmoniaPreset_computesExactGibbsAndCrossover() {
        val haber = ThermoPresets.haberAmmonia
        val res = ThermodynamicsEngine.calculateGibbs(
            deltaHKj = haber.deltaHKj,
            deltaSJ = haber.deltaSJ,
            tempK = haber.tempK,
            energyUnit = ThermoEnergyUnit.KJ_PER_MOL,
            tempUnit = ThermoTempUnit.KELVIN
        )!!
        val expectedDg = -92.2 - 298.15 * (-198.7 / 1000.0)
        assertEquals(expectedDg, res.deltaGKj, 1e-4)
        assertEquals(SpontaneityStatus.SPONTANEOUS, res.spontaneity)
        assertEquals("Enthalpy-driven", res.drivingForceLabel)
        assertEquals(92200.0 / 198.7, res.crossoverTempK!!, 0.1)
    }

    @Test
    fun oppositeSignDeltaHAndDeltaS_reportAlwaysOrNeverSpontaneous() {
        val always = ThermodynamicsEngine.calculateGibbs(
            deltaHKj = -50.0,
            deltaSJ = 80.0,
            tempK = 298.15,
            energyUnit = ThermoEnergyUnit.KJ_PER_MOL,
            tempUnit = ThermoTempUnit.CELSIUS
        )!!
        assertNull(always.crossoverTempK)
        assertTrue(always.crossoverSummary.contains("Always spontaneous"))
        assertEquals("Both favorable", always.drivingForceLabel)

        val never = ThermodynamicsEngine.calculateGibbs(
            deltaHKj = 50.0,
            deltaSJ = -80.0,
            tempK = 298.15,
            energyUnit = ThermoEnergyUnit.KJ_PER_MOL,
            tempUnit = ThermoTempUnit.KELVIN
        )!!
        assertNull(never.crossoverTempK)
        assertTrue(never.crossoverSummary.contains("Never spontaneous"))
    }

    @Test
    fun energyAndTempUnitConversions_roundTripAccurately() {
        val kj = 41.84
        assertEquals(10.0, ThermoEnergyUnit.KCAL_PER_MOL.fromKj(kj), 1e-6)
        assertEquals(kj, ThermoEnergyUnit.KCAL_PER_MOL.toKj(10.0), 1e-6)

        assertEquals(25.0, ThermoTempUnit.CELSIUS.fromKelvin(298.15), 1e-6)
        assertEquals(298.15, ThermoTempUnit.CELSIUS.toKelvin(25.0), 1e-6)
    }

    @Test
    fun bidirectionalKeqAndReactionQuotient_matchThermodynamicIdentities() {
        val forward = ThermodynamicsEngine.calculateEquilibrium(
            mode = KeqDirectionMode.DELTA_G_TO_KEQ,
            deltaG0InputKj = -32.96,
            keqInput = null,
            tempK = 298.15,
            qInput = 100.0,
            energyUnit = ThermoEnergyUnit.KJ_PER_MOL
        )!!
        assertTrue(forward.keq > 1e5)
        assertEquals(ReactionDirection.FORWARD, forward.direction)
        assertTrue(forward.actualDeltaGKj!! < 0.0)

        // Reverse direction recovers ΔG°
        val reverse = ThermodynamicsEngine.calculateEquilibrium(
            mode = KeqDirectionMode.KEQ_TO_DELTA_G,
            deltaG0InputKj = null,
            keqInput = forward.keq,
            tempK = 298.15,
            qInput = 1e10,
            energyUnit = ThermoEnergyUnit.KJ_PER_MOL
        )!!
        assertEquals(-32.96, reverse.deltaG0Kj, 0.01)
        assertEquals(ReactionDirection.REVERSE, reverse.direction)
        assertTrue(reverse.actualDeltaGKj!! > 0.0)

        // Dynamic equilibrium when Q == Keq
        val eq = ThermodynamicsEngine.calculateEquilibrium(
            mode = KeqDirectionMode.KEQ_TO_DELTA_G,
            deltaG0InputKj = null,
            keqInput = 1.8e-5,
            tempK = 298.15,
            qInput = 1.8e-5,
            energyUnit = ThermoEnergyUnit.KJ_PER_MOL
        )!!
        assertEquals(ReactionDirection.EQUILIBRIUM, eq.direction)
        assertEquals(-ln(1.8e-5) / ln(10.0), eq.pK, 1e-4)
        assertNotNull(eq.qStepByStepMath)
    }

    @Test
    fun vanTHoffSamples_fitHighR2WithExpectedThermicityAndStandardErrors() {
        val endoPts = com.example.ui.calculators.physical.thermo.VanTHoffSamples.adsorptionEndothermic.pointsCelsius.map { (c, k) ->
            com.example.ui.calculators.physical.thermo.VanTHoffPointK(
                tempK = c.toDouble() + 273.15,
                keq = k.toDouble()
            )
        }
        val endoFit = ThermodynamicsEngine.fitVanTHoff(
            points = endoPts,
            refTempK = 298.15,
            energyUnit = ThermoEnergyUnit.KJ_PER_MOL,
            tempUnit = ThermoTempUnit.CELSIUS
        )!!
        assertEquals(5, endoFit.n)
        assertTrue(endoFit.deltaHKj > 25.0 && endoFit.deltaHKj < 32.0)
        assertTrue(endoFit.deltaSJ > 100.0 && endoFit.deltaSJ < 130.0)
        assertTrue(endoFit.rSquared >= 0.995)
        assertEquals("Excellent", endoFit.qualityLabel)
        assertTrue(endoFit.thermicityLabel.contains("Endothermic"))
        assertNotNull(endoFit.deltaHKjSe)
        assertNotNull(endoFit.deltaSJSe)

        val exoPts = com.example.ui.calculators.physical.thermo.VanTHoffSamples.bindingExothermic.pointsCelsius.map { (c, k) ->
            com.example.ui.calculators.physical.thermo.VanTHoffPointK(
                tempK = c.toDouble() + 273.15,
                keq = k.toDouble()
            )
        }
        val exoFit = ThermodynamicsEngine.fitVanTHoff(
            points = exoPts,
            refTempK = 298.15,
            energyUnit = ThermoEnergyUnit.KCAL_PER_MOL,
            tempUnit = ThermoTempUnit.KELVIN
        )!!
        assertTrue(exoFit.deltaHKj < -30.0 && exoFit.deltaHKj > -39.0)
        assertTrue(exoFit.rSquared >= 0.995)
        assertTrue(exoFit.thermicityLabel.contains("Exothermic"))
        assertTrue(exoFit.entropyLabel.contains("Entropy Loss"))
    }

    @Test
    fun vanTHoffTwoPoint_predictAndSolveRoundTrip() {
        val pred = ThermodynamicsEngine.predictK2FromVanTHoff(
            deltaHKj = 40.0,
            t1K = 298.15,
            k1 = 2.5,
            t2K = 338.15,
            energyUnit = ThermoEnergyUnit.KJ_PER_MOL,
            tempUnit = ThermoTempUnit.KELVIN
        )!!
        assertTrue(pred.k2 > pred.k1)

        val solved = ThermodynamicsEngine.solveTwoPointVanTHoff(
            t1K = 298.15,
            k1 = 2.5,
            t2K = 338.15,
            k2 = pred.k2,
            energyUnit = ThermoEnergyUnit.KJ_PER_MOL,
            tempUnit = ThermoTempUnit.KELVIN
        )!!
        assertEquals(40.0, solved.deltaHKj, 1e-4)

        val sameT = ThermodynamicsEngine.solveTwoPointVanTHoff(
            t1K = 298.15,
            k1 = 2.5,
            t2K = 298.15,
            k2 = 3.0,
            energyUnit = ThermoEnergyUnit.KJ_PER_MOL,
            tempUnit = ThermoTempUnit.KELVIN
        )
        assertNull(sameT)
    }

    @Test
    fun buildShareReport_producesCsvForVanTHoffTab() {
        val vm = com.example.ui.calculators.physical.thermo.ThermodynamicsViewModel()
        val (subj0, body0) = ThermodynamicsEngine.buildShareReport(vm.uiState.value)
        assertTrue(subj0.contains("Gibbs"))
        assertTrue(body0.contains("ΔG"))

        vm.setSelectedTab(1)
        val (subj1, body1) = ThermodynamicsEngine.buildShareReport(vm.uiState.value)
        assertTrue(subj1.contains("Keq"))
        assertTrue(body1.contains("ln(Kₑq)"))

        vm.setSelectedTab(2)
        val (subj2, body2) = ThermodynamicsEngine.buildShareReport(vm.uiState.value)
        assertTrue(subj2.contains("Van 't Hoff"))
        assertTrue(body2.contains("T_K, 1000/T, Keq, ln_Keq"))
        assertTrue(body2.contains("R²"))
    }
}
