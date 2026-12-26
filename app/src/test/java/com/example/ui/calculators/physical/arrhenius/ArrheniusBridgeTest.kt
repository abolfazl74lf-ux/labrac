package com.example.ui.calculators.physical.arrhenius

import com.example.ui.calculators.physical.thermal.KissingerToArrheniusPayload
import com.example.ui.calculators.physical.thermal.ThermalKineticsBridge
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrheniusBridgeTest {

    @After
    fun tearDown() {
        ThermalKineticsBridge.clearEyringPayload()
        ThermalKineticsBridge.clearKissingerPayload()
    }

    @Test
    fun multiPointBridgePayloadPreservesPointsModeAndUnits() {
        val vm = ArrheniusViewModel()
        vm.setRateUnit(RateConstantUnit.PER_MINUTE)
        val payload = vm.buildEyringPayloadFromMultiPoint()
        assertNotNull(payload)
        assertEquals(5, payload!!.points.size)
        assertEquals(ArrheniusInputMode.RATE_CONSTANT, payload.inputMode)
        assertEquals(RateConstantUnit.PER_MINUTE, payload.rateUnit)
        assertEquals("Arrhenius Multi-Point", payload.sourceLabel)
        assertEquals(298.15, payload.points.first().tempKelvin, 0.01)

        ThermalKineticsBridge.sendArrheniusToEyring(payload)
        assertEquals(5, ThermalKineticsBridge.eyringPayload.value?.points?.size)
        val consumed = ThermalKineticsBridge.consumeEyringPayload()
        assertNotNull(consumed)
        assertNull(ThermalKineticsBridge.eyringPayload.value)
    }

    @Test
    fun twoPointBridgePayloadSendsTwoPoints() {
        val vm = ArrheniusViewModel()
        vm.setTwoPointMode(ArrheniusTwoPointMode.CALCULATE_EA)
        val payload = vm.buildEyringPayloadFromTwoPoint()
        assertNotNull(payload)
        assertEquals(2, payload!!.points.size)
        assertEquals("Arrhenius 2-Point", payload.sourceLabel)
    }

    @Test
    fun loadModeAndSampleSwitchesToTab0AndSetsProxyMode() {
        val vm = ArrheniusViewModel()
        vm.setSelectedTab(2)
        vm.loadModeAndSample(ArrheniusInputMode.INITIAL_RATE)
        assertEquals(0, vm.uiState.value.selectedTab)
        assertEquals(ArrheniusInputMode.INITIAL_RATE, vm.uiState.value.inputMode)
        assertEquals(5, vm.uiState.value.dataPoints.size)
        assertNotNull(vm.uiState.value.regressionResult)

        vm.setSelectedTab(2)
        vm.loadModeAndSample(ArrheniusInputMode.INVERSE_TIME)
        assertEquals(0, vm.uiState.value.selectedTab)
        assertEquals(ArrheniusInputMode.INVERSE_TIME, vm.uiState.value.inputMode)
        assertNotNull(vm.uiState.value.regressionResult)
    }

    @Test
    fun applyKissingerPayloadPopulatesPredictTabAndClearsBridge() {
        val vm = ArrheniusViewModel()
        assertFalse(vm.applyKissingerPayloadIfPresent())

        ThermalKineticsBridge.sendKissingerToArrhenius(
            KissingerToArrheniusPayload(
                eaKjPerMol = 112.4,
                preExpFactorA = 1.0e12,
                refPeakTempK = 450.15
            )
        )
        assertTrue(vm.applyKissingerPayloadIfPresent())
        assertEquals(1, vm.uiState.value.selectedTab)
        assertEquals(ArrheniusTwoPointMode.PREDICT_K2, vm.uiState.value.twoPointMode)
        assertEquals("112.40", vm.uiState.value.eaInputText)
        assertNull(ThermalKineticsBridge.kissingerPayload.value)
    }
}
