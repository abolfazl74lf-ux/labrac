package com.example.ui.calculators.physical.thermal

import com.example.ui.calculators.physical.arrhenius.ArrheniusInputMode
import com.example.ui.calculators.physical.arrhenius.ArrheniusTempUnit
import com.example.ui.calculators.physical.arrhenius.ArrheniusViewModel
import com.example.ui.calculators.physical.arrhenius.RateConstantUnit
import com.example.ui.calculators.physical.eyring.EyringDataRow
import com.example.ui.calculators.physical.eyring.EyringMathEngine
import com.example.ui.calculators.physical.eyring.EyringMechanismInsight
import com.example.ui.calculators.physical.eyring.EyringViewModel
import com.example.ui.calculators.physical.kissinger.HeatingRateUnit
import com.example.ui.calculators.physical.kissinger.KissingerMathEngine
import com.example.ui.calculators.physical.kissinger.KissingerRunRow
import com.example.ui.calculators.physical.kissinger.KissingerViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.ln

class EyringAndKissingerEngineTest {

    @After
    fun tearDown() {
        ThermalKineticsBridge.clearEyringPayload()
        ThermalKineticsBridge.clearKissingerPayload()
        ThermalKineticsBridge.clearEyringToArrheniusPayload()
    }

    @Test
    fun eyringEngineRecoversExactDeltaHDeltaSAndDeltaG() {
        val trueDeltaHKj = 72.5
        val trueDeltaSJ = -65.0
        val kappa = 1.0
        val tRefK = 298.15
        val tempsC = listOf(20.0, 30.0, 40.0, 50.0, 60.0)

        val rows = tempsC.mapIndexed { idx, tC ->
            val tK = tC + 273.15
            val lnKOverT = -(trueDeltaHKj * 1000.0) / (EyringMathEngine.GAS_CONSTANT_R * tK) +
                ln((kappa * EyringMathEngine.BOLTZMANN_KB) / EyringMathEngine.PLANCK_H) +
                (trueDeltaSJ / EyringMathEngine.GAS_CONSTANT_R)
            val kSec = tK * exp(lnKOverT)
            EyringDataRow("r$idx", tC.toString(), kSec.toString())
        }

        val res = EyringMathEngine.computeEyringRegression(
            rows = rows,
            tempUnit = ArrheniusTempUnit.CELSIUS,
            inputMode = ArrheniusInputMode.RATE_CONSTANT,
            rateUnit = RateConstantUnit.PER_SECOND,
            kappa = kappa,
            tRefKelvin = tRefK
        ).getOrThrow()

        assertEquals(trueDeltaHKj, res.deltaHKjPerMol, 0.02)
        assertEquals(trueDeltaSJ, res.deltaSJPerMolK, 0.05)
        val expectedG = trueDeltaHKj - (tRefK * trueDeltaSJ) / 1000.0
        assertEquals(expectedG, res.deltaGKjPerMol, 0.05)
        assertEquals(EyringMechanismInsight.ASSOCIATIVE, res.mechanismInsight)
        assertNotNull(res.deltaHStdErrKj)
        assertNotNull(res.deltaSStdErrJ)
    }

    @Test
    fun eyringNormalizesPerMinuteToPerSecondIdentically() {
        val perSecRows = listOf(
            EyringDataRow("1", "25", "1.0e-3"),
            EyringDataRow("2", "45", "5.0e-3")
        )
        val perMinRows = listOf(
            EyringDataRow("1", "25", "6.0e-2"),
            EyringDataRow("2", "45", "3.0e-1")
        )
        val rSec = EyringMathEngine.computeEyringRegression(
            perSecRows, ArrheniusTempUnit.CELSIUS, ArrheniusInputMode.RATE_CONSTANT, RateConstantUnit.PER_SECOND, 1.0, 298.15
        ).getOrThrow()
        val rMin = EyringMathEngine.computeEyringRegression(
            perMinRows, ArrheniusTempUnit.CELSIUS, ArrheniusInputMode.RATE_CONSTANT, RateConstantUnit.PER_MINUTE, 1.0, 298.15
        ).getOrThrow()

        assertEquals(rSec.deltaHKjPerMol, rMin.deltaHKjPerMol, 1e-6)
        assertEquals(rSec.deltaSJPerMolK, rMin.deltaSJPerMolK, 1e-6)
        assertEquals(rSec.deltaGKjPerMol, rMin.deltaGKjPerMol, 1e-6)
    }

    @Test
    fun kissingerEngineComputesRealisticSampleAndMatchesUnitConversions() {
        val sample = KissingerMathEngine.defaultSampleRuns()
        val resMin = KissingerMathEngine.computeKissingerRegression(
            runs = sample,
            betaUnit = HeatingRateUnit.C_PER_MIN,
            tempUnit = ArrheniusTempUnit.CELSIUS
        ).getOrThrow()

        assertTrue("Expected realistic Ea", resMin.eaKjPerMol in 100.0..200.0)
        assertTrue(resMin.rSquared > 0.995)
        assertNotNull(resMin.eaStdErrKj)
        assertNotNull(resMin.preExpFactorAPerSec)
        assertEquals(resMin.preExpFactorAPerSec!! * 60.0, resMin.preExpFactorAPerMin!!, resMin.preExpFactorAPerSec!! * 1e-3)

        val sampleKS = sample.map { row ->
            val ks = row.betaText.toDouble() / 60.0
            KissingerRunRow(row.id, ks.toString(), (row.peakTempText.toDouble() + 273.15).toString())
        }
        val resKS = KissingerMathEngine.computeKissingerRegression(
            runs = sampleKS,
            betaUnit = HeatingRateUnit.K_PER_S,
            tempUnit = ArrheniusTempUnit.KELVIN
        ).getOrThrow()

        assertEquals(resMin.eaKjPerMol, resKS.eaKjPerMol, 0.05)
        assertEquals(resMin.preExpFactorAPerSec!!, resKS.preExpFactorAPerSec!!, resMin.preExpFactorAPerSec!! * 0.01)
    }

    @Test
    fun bidirectionalBridgeHandoffsWorkEndToEnd() {
        val arrVm = ArrheniusViewModel()
        val eyringPayload = arrVm.buildEyringPayloadFromMultiPoint()!!
        ThermalKineticsBridge.sendArrheniusToEyring(eyringPayload)

        val eyringVm = EyringViewModel()
        assertTrue(eyringVm.applyIncomingArrheniusPayloadIfPresent())
        assertEquals("Imported 5 points from Arrhenius", eyringVm.uiState.value.importedBannerText)

        // Return trip Eyring -> Arrhenius
        val backPayload = eyringVm.buildArrheniusPayload()!!
        ThermalKineticsBridge.sendEyringToArrhenius(backPayload)
        assertTrue(arrVm.applyIncomingEyringPayloadIfPresent())
        assertEquals(5, arrVm.uiState.value.dataPoints.size)

        // Kissinger -> Arrhenius Predictor
        val kissVm = KissingerViewModel()
        val kPayload = kissVm.buildArrheniusPayload()!!
        ThermalKineticsBridge.sendKissingerToArrhenius(kPayload)
        assertTrue(arrVm.applyKissingerPayloadIfPresent())
        assertEquals(1, arrVm.uiState.value.selectedTab)
    }
}
