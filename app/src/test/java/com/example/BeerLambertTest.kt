package com.example

import com.example.ui.calculators.physical.spectro.BUILT_IN_CHROMOPHORES
import com.example.ui.calculators.physical.spectro.BeerLambertMath
import com.example.ui.calculators.physical.spectro.BeerLambertSolveTarget
import com.example.ui.calculators.physical.spectro.BeerLambertViewModel
import com.example.ui.calculators.physical.spectro.CalibrationPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BeerLambertTest {

    @Test
    fun opticalSync_roundTripsBetweenAbsorbanceAndTransmittance() {
        val sampleA = 0.622
        val pctT = BeerLambertMath.absorbanceToTransmittancePct(sampleA)
        assertEquals(23.878, pctT, 0.01)

        val roundTripA = BeerLambertMath.transmittancePctToAbsorbance(pctT)
        assertNotNull(roundTripA)
        assertEquals(sampleA, roundTripA!!, 1e-6)

        assertEquals(0.0, BeerLambertMath.transmittancePctToAbsorbance(100.0)!!, 1e-9)
        assertEquals(1.0, BeerLambertMath.transmittancePctToAbsorbance(10.0)!!, 1e-9)
        assertEquals(2.0, BeerLambertMath.transmittancePctToAbsorbance(1.0)!!, 1e-9)
    }

    @Test
    fun transmittanceToAbsorbance_rejectsOutOfRangeValues() {
        assertNull(BeerLambertMath.transmittancePctToAbsorbance(0.0))
        assertNull(BeerLambertMath.transmittancePctToAbsorbance(-5.0))
        assertNull(BeerLambertMath.transmittancePctToAbsorbance(100.1))
        assertNull(BeerLambertMath.transmittancePctToAbsorbance(105.0))
        assertNull(BeerLambertMath.transmittancePctToAbsorbance(Double.NaN))
        assertNull(BeerLambertMath.transmittancePctToAbsorbance(Double.POSITIVE_INFINITY))
    }

    @Test
    fun blankCorrectAbsorbance_subtractsAndClampsAtZero() {
        assertEquals(0.50, BeerLambertMath.blankCorrectAbsorbance(0.62, 0.12), 1e-9)
        assertEquals(0.0, BeerLambertMath.blankCorrectAbsorbance(0.10, 0.25), 1e-9)
        assertEquals(0.40, BeerLambertMath.blankCorrectAbsorbance(0.40, -0.05), 1e-9)
    }

    @Test
    fun evaluateLinearity_matchesLabThresholds() {
        val (lowMsg, lowColor) = BeerLambertMath.evaluateLinearity(0.03)
        assertTrue(lowMsg.contains("Low Signal", ignoreCase = true))
        assertEquals(0xFF1565C0, lowColor)

        val (marginalMsg, marginalColor) = BeerLambertMath.evaluateLinearity(0.07)
        assertTrue(marginalMsg.contains("Marginal", ignoreCase = true))
        assertEquals(0xFF0277BD, marginalColor)

        val (optLowMsg, optColor) = BeerLambertMath.evaluateLinearity(0.10)
        assertTrue(optLowMsg.contains("Optimal", ignoreCase = true))
        assertEquals(0xFF2E7D32, optColor)

        val (optHighMsg, _) = BeerLambertMath.evaluateLinearity(1.00)
        assertTrue(optHighMsg.contains("Optimal", ignoreCase = true))

        val (warnMsg, warnColor) = BeerLambertMath.evaluateLinearity(1.25)
        assertTrue(warnMsg.contains("Deviation", ignoreCase = true))
        assertEquals(0xFFE65100, warnColor)

        val (strongWarnMsg, strongWarnColor) = BeerLambertMath.evaluateLinearity(1.80)
        assertTrue(strongWarnMsg.contains("Strong Deviation", ignoreCase = true))
        assertEquals(0xFFC62828, strongWarnColor)
    }

    @Test
    fun molarToPpm_handlesValidAndInvalidMolecularWeights() {
        val ppm = BeerLambertMath.molarToPpm(concentrationMolar = 1e-4, molecularWeightGPerMol = 663.43)
        assertNotNull(ppm)
        assertEquals(66.343, ppm!!, 1e-6)

        assertNull(BeerLambertMath.molarToPpm(1e-4, null))
        assertNull(BeerLambertMath.molarToPpm(1e-4, 0.0))
        assertNull(BeerLambertMath.molarToPpm(1e-4, -100.0))
        assertNull(BeerLambertMath.molarToPpm(1e-4, Double.NaN))
    }

    @Test
    fun computeLinearFit_exactLineAndUnknownBackCalculation() {
        val pts = listOf(
            CalibrationPoint(concentrationText = "0", absorbanceText = "0.02"),
            CalibrationPoint(concentrationText = "10", absorbanceText = "0.22"),
            CalibrationPoint(concentrationText = "20", absorbanceText = "0.42"),
            CalibrationPoint(concentrationText = "30", absorbanceText = "0.62")
        )
        val fit = BeerLambertMath.computeLinearFit(pts, unknownAbsorbance = 0.52)
        assertNotNull(fit)
        assertEquals(0.02, fit!!.slope, 1e-9)
        assertEquals(0.02, fit.intercept, 1e-9)
        assertEquals(1.0, fit.rSquared, 1e-9)
        assertEquals(25.0, fit.unknownConcentration!!, 1e-9)
    }

    @Test
    fun computeLinearFit_noisyDataAndEdgeCases() {
        val noisy = listOf(
            CalibrationPoint(concentrationText = "1", absorbanceText = "0.11"),
            CalibrationPoint(concentrationText = "2", absorbanceText = "0.19"),
            CalibrationPoint(concentrationText = "3", absorbanceText = "0.31"),
            CalibrationPoint(concentrationText = "4", absorbanceText = "0.39")
        )
        val fit = BeerLambertMath.computeLinearFit(noisy)
        assertNotNull(fit)
        assertTrue(fit!!.rSquared in 0.98..1.0)
        assertTrue(fit.slope > 0.09 && fit.slope < 0.11)

        // Fewer than 2 valid points returns null
        assertNull(BeerLambertMath.computeLinearFit(listOf(CalibrationPoint(concentrationText = "1", absorbanceText = "0.2"))))

        // Identical X values (zero variance) returns null
        val sameX = listOf(
            CalibrationPoint(concentrationText = "5", absorbanceText = "0.2"),
            CalibrationPoint(concentrationText = "5", absorbanceText = "0.4")
        )
        assertNull(BeerLambertMath.computeLinearFit(sameX))
    }

    @Test
    fun builtInPresets_includeRequiredChromophores() {
        val names = BUILT_IN_CHROMOPHORES.map { it.name }
        assertTrue(names.contains("NADH"))
        assertTrue(names.contains("BSA"))
        assertTrue(names.contains("Methylene Blue"))
        assertTrue(names.contains("Rhodamine B"))
        assertTrue(names.contains("Methyl Orange"))
        assertTrue(names.contains("dsDNA A260"))
    }

    @Test
    fun viewModel_bidirectionalSyncAndStaleClearOnInvalidTransmittance() {
        val vm = BeerLambertViewModel()

        vm.onAbsorbanceChanged("1.0")
        assertEquals("10.00", vm.uiState.value.transmittancePctText)
        assertNull(vm.uiState.value.transmittanceError)

        vm.onTransmittancePctChanged("50")
        assertEquals("0.3010", vm.uiState.value.absorbanceText)
        assertNull(vm.uiState.value.transmittanceError)

        // Invalid %T must clear stale absorbance and surface an error
        vm.onTransmittancePctChanged("120")
        assertEquals("", vm.uiState.value.absorbanceText)
        assertNotNull(vm.uiState.value.transmittanceError)
        assertNull(vm.uiState.value.solvedValue)

        // Blank %T clears absorbance and error
        vm.onTransmittancePctChanged("")
        assertEquals("", vm.uiState.value.absorbanceText)
        assertNull(vm.uiState.value.transmittanceError)
    }

    @Test
    fun viewModel_dilutionFactorBlankCorrectionAndReport() {
        val vm = BeerLambertViewModel()
        vm.setSolveTarget(BeerLambertSolveTarget.CONCENTRATION)
        vm.onEpsilonChanged("1000")
        vm.onPathLengthChanged("1.0")
        vm.onAbsorbanceChanged("0.600")
        vm.onBlankAbsorbanceChanged("0.100")
        vm.onDilutionFactorChanged("10")
        vm.onMolecularWeightChanged("200")

        val state = vm.uiState.value
        assertEquals(0.500, state.correctedAbsorbance!!, 1e-9)
        // c_cuvette = 0.5 / (1000 * 1) = 5e-4 M = 0.5 mM = 500 µM = 100 mg/L
        assertEquals(5e-4, state.concentrationMolar!!, 1e-9)
        assertEquals(0.5, state.concentrationMillimolar!!, 1e-9)
        assertEquals(500.0, state.concentrationMicromolar!!, 1e-6)
        assertEquals(100.0, state.concentrationPpm!!, 1e-6)
        // Stock = cuvette * 10 = 5e-3 M = 1000 mg/L
        assertEquals(5e-3, state.stockConcentrationMolar!!, 1e-9)
        assertEquals(1000.0, state.stockConcentrationPpm!!, 1e-6)

        // Add calibration points so report includes R²
        val ptIds = state.calibrationPoints.map { it.id }
        vm.updateCalibrationPoint(ptIds[0], concentrationText = "0", absorbanceText = "0")
        vm.updateCalibrationPoint(ptIds[1], concentrationText = "250", absorbanceText = "0.25")
        vm.updateCalibrationPoint(ptIds[2], concentrationText = "500", absorbanceText = "0.50")

        val report = vm.buildLabSummaryReport()
        assertTrue(report.contains("A_raw"))
        assertTrue(report.contains("A_blank"))
        assertTrue(report.contains("A_corr"))
        assertTrue(report.contains("DF = 10"))
        assertTrue(report.contains("Original Stock c"))
        assertTrue(report.contains("R² = 1.0000"))
    }
}
