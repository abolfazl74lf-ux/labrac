package com.example

import com.example.ui.calculators.physical.electro.CellOperationStatus
import com.example.ui.calculators.physical.electro.CurrentUnit
import com.example.ui.calculators.physical.electro.ElectroTempUnit
import com.example.ui.calculators.physical.electro.ElectrochemistryEngine
import com.example.ui.calculators.physical.electro.ElectrochemistryViewModel
import com.example.ui.calculators.physical.electro.FARADAY_SPECIES_PRESETS
import com.example.ui.calculators.physical.electro.FaradayAndRefEngine
import com.example.ui.calculators.physical.electro.FaradaySolveMode
import com.example.ui.calculators.physical.electro.MassUnit
import com.example.ui.calculators.physical.electro.PotentialUnit
import com.example.ui.calculators.physical.electro.QInputMode
import com.example.ui.calculators.physical.electro.REFERENCE_ELECTRODES
import com.example.ui.calculators.physical.electro.STANDARD_HALF_CELLS
import com.example.ui.calculators.physical.electro.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElectrochemistryEngineTest {

    @Test
    fun nernstEquation_daniellCellSlopeDeltaGAndKeqAreExact() {
        val res = ElectrochemistryEngine.calculateNernst(
            e0Cell = 1.104,
            n = 2.0,
            q = 0.01,
            tempK = 298.15
        )!!
        // At 298.15 K, slope = -59.16 / 2 = -29.58 mV/decade
        assertEquals(-0.02958, res.slopePerDecadeV, 0.0002)
        // log10(0.01) = -2 -> E = 1.104 + 0.05916 = 1.16316 V
        assertEquals(1.1632, res.eCell, 0.001)
        assertEquals(CellOperationStatus.GALVANIC, res.status)
        assertTrue(res.deltaGKj < 0.0)
        assertEquals(res.deltaGKj / 4.184, res.deltaGKcal, 0.05)
        assertTrue(res.log10Keq > 35.0)
    }

    @Test
    fun halfCellLibrary_fixesIronIIAndChromiumElectronsAndCoversKeyCouples() {
        assertFalse(STANDARD_HALF_CELLS.any { it.name.contains("Iron(I):") || it.name == "Iron(I)" })
        val fe2 = STANDARD_HALF_CELLS.firstOrNull { it.name.contains("Iron(II) (Fe²⁺/Fe)") }
        assertNotNull(fe2)
        assertEquals(-0.440, fe2!!.standardPotential, 1e-6)
        assertEquals(2, fe2.electrons)

        val cr3 = STANDARD_HALF_CELLS.firstOrNull { it.name.contains("Chromium(III)") }
        assertNotNull(cr3)
        assertEquals(3, cr3!!.electrons)
        assertEquals(-0.744, cr3.standardPotential, 1e-6)

        assertTrue(STANDARD_HALF_CELLS.any { it.name.contains("Permanganate") })
        assertTrue(STANDARD_HALF_CELLS.any { it.name.contains("AgCl/Ag") })
        assertTrue(STANDARD_HALF_CELLS.any { it.name.contains("Pt²⁺/Pt") })
    }

    @Test
    fun cellBuilder_usesExactLcmElectronsGeneratesIupacAndBalancesEquation() {
        val cu = STANDARD_HALF_CELLS.first { it.name.startsWith("Copper(II)") }
        val al = STANDARD_HALF_CELLS.first { it.name.startsWith("Aluminum") }
        val built = ElectrochemistryEngine.synthesizeCell(cathode = cu, anode = al)

        assertEquals(6, built.nElectrons) // LCM(2, 3) = 6, NOT max(2, 3) = 3!
        assertEquals(0.342 - (-1.662), built.e0Cell, 1e-6)
        assertEquals(CellOperationStatus.GALVANIC, built.status)
        assertTrue(built.iupacDiagram.contains("Al(s) | Al³⁺(aq)"))
        assertTrue(built.iupacDiagram.contains("Cu²⁺(aq) | Cu(s)"))
        assertTrue(built.balancedEquation.contains("3 Cu²⁺(aq)"))
        assertTrue(built.balancedEquation.contains("2 Al(s)"))
    }

    @Test
    fun viewModel_swapPolarityAndTransferToNernstAndConcQHelper() {
        val vm = ElectrochemistryViewModel()
        val initialE0 = vm.uiState.value.builtCellResult!!.e0Cell
        vm.swapElectrodes()
        assertEquals(-initialE0, vm.uiState.value.builtCellResult!!.e0Cell, 1e-6)
        assertEquals(CellOperationStatus.ELECTROLYTIC, vm.uiState.value.builtCellResult!!.status)

        // Swap back and select Cu/Al to verify LCM n=6 transfer
        val cuIdx = STANDARD_HALF_CELLS.indexOfFirst { it.name.startsWith("Copper(II)") }
        val alIdx = STANDARD_HALF_CELLS.indexOfFirst { it.name.startsWith("Aluminum") }
        vm.setCathodeIndex(cuIdx)
        vm.setAnodeIndex(alIdx)
        assertTrue(vm.transferBuiltCellToNernst())
        assertEquals(0, vm.uiState.value.selectedTab)
        assertEquals("6", vm.uiState.value.electronsTransferredText)

        // From [Prod]/[React] helper
        vm.setQInputMode(QInputMode.FROM_CONC)
        vm.onProdConcChanged("0.1")
        vm.onProdCoeffChanged("2")
        vm.onReactConcChanged("1.0")
        vm.onReactCoeffChanged("1")
        assertEquals(0.01, vm.uiState.value.nernstResult!!.q, 1e-6)

        // Temp unit toggle preserves E_cell
        val eBefore = vm.uiState.value.nernstResult!!.eCell
        vm.setTempUnit(ElectroTempUnit.CELSIUS)
        assertEquals(25.0, vm.uiState.value.nernstTempText.toDouble(), 0.05)
        assertEquals(eBefore, vm.uiState.value.nernstResult!!.eCell, 1e-5)
    }

    @Test
    fun faraday_copperThicknessEfficiencyAndInverseRoundTrip() {
        val cu = FARADAY_SPECIES_PRESETS.first { it.id == "cu" }
        val rMass = FaradayAndRefEngine.calculateFaraday(
            mode = FaradaySolveMode.MASS_THICKNESS,
            molarMass = cu.molarMass,
            electrons = cu.electrons.toDouble(),
            efficiencyPercent = 80.0,
            currentAmps = 0.5,
            timeSeconds = 1800.0, // 30 min -> Q = 900 C = 250 mAh
            massGrams = null,
            densityGCm3 = cu.densityGCm3,
            areaCm2 = 2.0,
            isGas = false
        )!!
        assertEquals(900.0, rMass.chargeCoulombs, 1e-4)
        assertEquals(250.0, rMass.chargeMah, 1e-3)
        assertEquals(250.0, rMass.currentDensityMaCm2!!, 1e-3)
        val expectedMass = 0.8 * (900.0 * 63.546) / (2.0 * 96485.33212)
        assertEquals(expectedMass, rMass.massGrams, 1e-6)
        assertTrue(rMass.thicknessUm!! > 1.0)
        assertTrue(rMass.formattedThickness().endsWith("µm"))

        // Inverse: solve time back
        val rTime = FaradayAndRefEngine.calculateFaraday(
            mode = FaradaySolveMode.TIME_REQUIRED,
            molarMass = cu.molarMass,
            electrons = cu.electrons.toDouble(),
            efficiencyPercent = 80.0,
            currentAmps = 0.5,
            timeSeconds = null,
            massGrams = rMass.massGrams,
            densityGCm3 = cu.densityGCm3,
            areaCm2 = 2.0,
            isGas = false
        )!!
        assertEquals(1800.0, rTime.timeSeconds, 0.01)

        // Inverse: solve current back
        val rCurr = FaradayAndRefEngine.calculateFaraday(
            mode = FaradaySolveMode.CURRENT_REQUIRED,
            molarMass = cu.molarMass,
            electrons = cu.electrons.toDouble(),
            efficiencyPercent = 80.0,
            currentAmps = null,
            timeSeconds = 1800.0,
            massGrams = rMass.massGrams,
            densityGCm3 = cu.densityGCm3,
            areaCm2 = 2.0,
            isGas = false
        )!!
        assertEquals(0.5, rCurr.currentAmps, 1e-5)
    }

    @Test
    fun faraday_nmAutoFormatAndH2GasStpVolume() {
        val au = FARADAY_SPECIES_PRESETS.first { it.id == "au" }
        val thinAu = FaradayAndRefEngine.calculateFaraday(
            mode = FaradaySolveMode.MASS_THICKNESS,
            molarMass = au.molarMass,
            electrons = au.electrons.toDouble(),
            efficiencyPercent = 100.0,
            currentAmps = 0.001, // 1 mA
            timeSeconds = 60.0,
            massGrams = null,
            densityGCm3 = au.densityGCm3,
            areaCm2 = 1.0,
            isGas = false
        )!!
        assertTrue(thinAu.thicknessUm!! < 1.0)
        assertTrue(thinAu.formattedThickness().endsWith("nm"))

        val h2 = FARADAY_SPECIES_PRESETS.first { it.id == "h2" }
        val gasRes = FaradayAndRefEngine.calculateFaraday(
            mode = FaradaySolveMode.MASS_THICKNESS,
            molarMass = h2.molarMass,
            electrons = h2.electrons.toDouble(),
            efficiencyPercent = 100.0,
            currentAmps = 1.0,
            timeSeconds = 192.97066, // 0.002 mol e- -> 0.001 mol H2 -> 22.414 mL
            massGrams = null,
            densityGCm3 = null,
            areaCm2 = 1.0,
            isGas = true
        )!!
        assertEquals(22.414, gasRes.stpGasVolumeMl!!, 0.05)
    }

    @Test
    fun refElectrodes_agAgClToRheAndQuickTableAndCustom() {
        val agClSat = REFERENCE_ELECTRODES.first { it.id == "agcl_sat" }
        val rhe = REFERENCE_ELECTRODES.first { it.id == "rhe" }
        val sce = REFERENCE_ELECTRODES.first { it.id == "sce" }
        val custom = REFERENCE_ELECTRODES.first { it.id == "custom" }

        val res = FaradayAndRefEngine.convertReferencePotential(
            inputPotentialV = 0.200,
            fromRef = agClSat,
            toRef = rhe,
            pH = 7.0,
            tempK = 298.15,
            customOffsetV = 0.0
        )!!
        // 0.200 + 0.197 + 0.059159 * 7 = 0.8111 V vs. RHE
        assertEquals(0.8111, res.convertedPotentialV, 0.001)
        assertEquals(0.397, res.potentialVsSheV, 0.001)
        assertEquals(7, res.quickTable.size)

        // Reverse conversion SCE -> Ag/AgCl sat.
        val sceRow = res.quickTable.first { it.electrode.id == "sce" }
        val rev = FaradayAndRefEngine.convertReferencePotential(
            inputPotentialV = sceRow.potentialV,
            fromRef = sce,
            toRef = agClSat,
            pH = 7.0,
            tempK = 298.15,
            customOffsetV = 0.0
        )!!
        assertEquals(0.200, rev.convertedPotentialV, 0.001)

        // Custom reference offset
        val custRes = FaradayAndRefEngine.convertReferencePotential(
            inputPotentialV = 0.100,
            fromRef = custom,
            toRef = REFERENCE_ELECTRODES.first { it.id == "she" },
            pH = 7.0,
            tempK = 298.15,
            customOffsetV = -0.350
        )!!
        assertEquals(-0.250, custRes.convertedPotentialV, 1e-6)
    }

    @Test
    fun viewModel_unitSwitchingSwapAndShareSummaryAllTabs() {
        val vm = ElectrochemistryViewModel()

        // Faraday unit toggles preserve mass
        val massBefore = vm.uiState.value.faradayResult!!.massGrams
        vm.setCurrentUnit(CurrentUnit.MILLIAMPS)
        vm.setTimeUnit(TimeUnit.SECONDS)
        vm.setMassUnit(MassUnit.MILLIGRAMS)
        assertEquals(massBefore, vm.uiState.value.faradayResult!!.massGrams, 1e-5)

        // Ref unit toggle & swap preserve SHE potential
        val sheBefore = vm.uiState.value.refConversionResult!!.potentialVsSheV
        vm.setRefPotentialUnit(PotentialUnit.MILLIVOLTS)
        assertEquals(200.0, vm.uiState.value.refPotentialText.toDouble(), 0.1)
        assertEquals(sheBefore, vm.uiState.value.refConversionResult!!.potentialVsSheV, 1e-5)
        val fromBefore = vm.uiState.value.fromRefIndex
        vm.swapRefElectrodes()
        assertEquals(fromBefore, vm.uiState.value.toRefIndex)

        // Verify share summary text for all 4 tabs
        vm.setSelectedTab(0)
        assertTrue(vm.buildShareSummary().contains("Nernst Eq"))
        vm.setSelectedTab(1)
        assertTrue(vm.buildShareSummary().contains("IUPAC"))
        vm.setSelectedTab(2)
        assertTrue(vm.buildShareSummary().contains("Faraday & Plating"))
        vm.setSelectedTab(3)
        assertTrue(vm.buildShareSummary().contains("Reference Electrode Converter"))
    }
}
