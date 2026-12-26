package com.example

import com.example.ui.calculators.physical.realgas.COMMON_LIQUIDS_CC
import com.example.ui.calculators.physical.realgas.COMMON_VDW_GASES
import com.example.ui.calculators.physical.realgas.CcMode
import com.example.ui.calculators.physical.realgas.CcPressureUnit
import com.example.ui.calculators.physical.realgas.ClausiusClapeyronEngine
import com.example.ui.calculators.physical.realgas.GasPhaseBadge
import com.example.ui.calculators.physical.realgas.GasPressureUnit
import com.example.ui.calculators.physical.realgas.GasTempUnit
import com.example.ui.calculators.physical.realgas.GasVolumeUnit
import com.example.ui.calculators.physical.realgas.RealGasesEngine
import com.example.ui.calculators.physical.realgas.RealGasesViewModel
import com.example.ui.calculators.physical.realgas.VdwSolveMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RealGasesEngineTest {

    @Test
    fun vdwPressureAndCubicMolesRoundTripForCO2() {
        val co2 = COMMON_VDW_GASES.first { it.id == "co2" }
        val (pRes, pErr) = RealGasesEngine.solvePressure(
            gas = co2,
            a = co2.a,
            b = co2.b,
            nMol = 1.0,
            vLiters = 1.0,
            tKelvin = 300.0
        )
        assertNull(pErr)
        assertNotNull(pRes)
        // P_vdw = 0.083144626 * 300 / (1 - 0.0429) - 3.658 = 22.4035 bar
        assertEquals(22.4035, pRes!!.pRealBar, 0.01)
        assertTrue(pRes.compressibilityZ < 1.0)
        assertTrue(pRes.percentDeviation < 0.0)

        // Solve backwards from P_real for cylinder moles n
        val (nRes, nErr) = RealGasesEngine.solveMoles(
            gas = co2,
            a = co2.a,
            b = co2.b,
            pMeasBar = pRes.pRealBar,
            vLiters = 1.0,
            tKelvin = 300.0
        )
        assertNull(nErr)
        assertNotNull(nRes)
        assertEquals(1.0, nRes!!.nMol, 1e-4)
        assertEquals(44.01, nRes.gasMassGrams!!, 0.05)
    }

    @Test
    fun vdwPhaseBadge_detectsSupercriticalAndRejectsExcludedVolume() {
        val co2 = COMMON_VDW_GASES.first { it.id == "co2" }
        val (scRes, _) = RealGasesEngine.solveMoles(
            gas = co2,
            a = co2.a,
            b = co2.b,
            pMeasBar = 100.0,
            vLiters = 1.0,
            tKelvin = 320.0
        )
        assertNotNull(scRes)
        assertEquals(GasPhaseBadge.SUPERCRITICAL, scRes!!.phaseBadge)

        val (badRes, badErr) = RealGasesEngine.solvePressure(
            gas = co2,
            a = co2.a,
            b = co2.b,
            nMol = 10.0,
            vLiters = 0.4, // 10 * 0.0429 = 0.429 L > 0.4 L
            tKelvin = 300.0
        )
        assertNull(badRes)
        assertNotNull(badErr)
        assertTrue(badErr!!.contains("n·b"))
    }

    @Test
    fun viewModel_unitConversionsPreservePhysicalResults() {
        val vm = RealGasesViewModel()
        val pBefore = vm.uiState.value.vdwResult!!.pRealBar

        vm.setTempUnit(GasTempUnit.CELSIUS)
        assertEquals(26.85, vm.uiState.value.tempText.toDouble(), 0.05)
        vm.setVolumeUnit(GasVolumeUnit.MILLILITERS)
        assertEquals(1000.0, vm.uiState.value.volumeText.toDouble(), 0.5)
        vm.setPressureUnit(GasPressureUnit.PSI)
        assertEquals(pBefore, vm.uiState.value.vdwResult!!.pRealBar, 1e-3)

        // Switching to Cylinder/Vessel Moles mode computes valid n & mass
        vm.setVdwSolveMode(VdwSolveMode.MOLES)
        assertNotNull(vm.uiState.value.vdwResult)
        assertTrue(vm.uiState.value.vdwResult!!.nMol > 0.5)
        assertNotNull(vm.uiState.value.vdwResult!!.gasMassGrams)
    }

    @Test
    fun gasPresets_includeAllRequestedGasesPlusCustom() {
        val ids = COMMON_VDW_GASES.map { it.id }.toSet()
        listOf("co2", "n2", "o2", "he", "h2", "ar", "ch4", "nh3", "h2o", "cl2", "custom").forEach {
            assertTrue("Missing preset: $it", ids.contains(it))
        }
    }

    @Test
    fun ccSolventPresets_coverAllRequestedSolventsAndRoundTripVacuumBp() {
        val ids = COMMON_LIQUIDS_CC.map { it.id }.toSet()
        listOf(
            "water", "methanol", "ethanol", "ipa", "acetone", "acn", "dcm",
            "chloroform", "etoac", "thf", "hexane", "ether", "toluene", "dmf", "dmso", "custom"
        ).forEach {
            assertTrue("Missing solvent: $it", ids.contains(it))
        }

        val water = COMMON_LIQUIDS_CC.first { it.id == "water" }
        val (bpRes, bpErr) = ClausiusClapeyronEngine.solveVacuumBoilingPoint(
            deltaHvapKj = water.deltaHvapKj,
            p1Mbar = 1013.25,
            t1K = water.normalTbC + 273.15,
            p2Mbar = 53.3
        )
        assertNull(bpErr)
        assertNotNull(bpRes)
        // With constant ΔHvap = 40.66 kJ/mol, water boils at 31.53 °C at 53.3 mbar
        assertEquals(31.53, bpRes!!.t2K - 273.15, 0.5)
        assertEquals((bpRes.t2K - 273.15) + 20.0, bpRes.rotavapGuide.bathTempC, 1e-4)

        // Round-trip back via Target Vacuum (P2)
        val (pRes, pErr) = ClausiusClapeyronEngine.solveTargetVacuum(
            deltaHvapKj = water.deltaHvapKj,
            p1Mbar = 1013.25,
            t1K = water.normalTbC + 273.15,
            t2K = bpRes.t2K
        )
        assertNull(pErr)
        assertEquals(53.3, pRes!!.p2Mbar, 0.05)

        // Sub-zero condenser warning check for volatile solvent at low vacuum
        val dcm = COMMON_LIQUIDS_CC.first { it.id == "dcm" }
        val (dcmRes, _) = ClausiusClapeyronEngine.solveVacuumBoilingPoint(
            deltaHvapKj = dcm.deltaHvapKj,
            p1Mbar = 1013.25,
            t1K = dcm.normalTbC + 273.15,
            p2Mbar = 150.0
        )
        assertTrue(dcmRes!!.rotavapGuide.needsSubzeroChiller)
    }

    @Test
    fun ccOlsFit_recoversEnthalpyAndShareSummariesWork() {
        val sample = ClausiusClapeyronEngine.sampleFitPoints(GasTempUnit.CELSIUS, CcPressureUnit.MBAR)
        val parsed = sample.map {
            (it.tempText.toDouble() + 273.15) to it.pressureText.toDouble()
        }
        val (fit, err) = ClausiusClapeyronEngine.fitEnthalpyOfVaporization(parsed)
        assertNull(err)
        assertNotNull(fit)
        assertEquals(5, fit!!.points.size)
        assertTrue(fit.rSquared > 0.999)
        assertTrue(fit.deltaHvapKj in 38.0..44.0)
        assertEquals(78.4, fit.predictedNormalBpC!!, 1.5)

        val vm = RealGasesViewModel()
        val t2Before = vm.uiState.value.ccResult!!.t2K
        vm.setCcPressureUnit(CcPressureUnit.MMHG)
        vm.setCcTempUnit(GasTempUnit.KELVIN)
        assertEquals(t2Before, vm.uiState.value.ccResult!!.t2K, 0.2)

        vm.setSelectedTab(0)
        assertTrue(vm.buildShareSummary().contains("Van der Waals"))
        vm.setSelectedTab(1)
        assertTrue(vm.buildShareSummary().contains("Rotavap Delta-20 Rule"))
        vm.setCcMode(CcMode.FIT_DHVAP)
        assertTrue(vm.buildShareSummary().contains("ΔHvap Fit"))
    }
}
