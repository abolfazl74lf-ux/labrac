package com.example.ui.calculators.physical.arrhenius

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp

class ArrheniusMathEngineTest {

    @Test
    fun multiPointRegressionRecoversExactEaAndAFromSyntheticData() {
        val trueEaKj = 60.0
        val trueA = 1.5e8
        val tempsC = listOf(20.0, 30.0, 40.0, 50.0, 60.0)
        val rows = tempsC.mapIndexed { idx, tC ->
            val tK = tC + 273.15
            val k = trueA * exp(-(trueEaKj * 1000.0) / (ArrheniusMathEngine.GAS_CONSTANT_R * tK))
            ArrheniusDataPoint("p$idx", tC.toString(), k.toString())
        }

        val res = ArrheniusMathEngine.computeMultiPointRegression(
            rows = rows,
            tempUnit = ArrheniusTempUnit.CELSIUS,
            inputMode = ArrheniusInputMode.RATE_CONSTANT
        ).getOrThrow()

        assertEquals(trueEaKj, res.eaKjPerMol, 0.01)
        assertEquals(trueEaKj / 4.184, res.eaKcalPerMol, 0.01)
        assertEquals(trueEaKj / 96.48533212, res.eaEv, 0.002)
        assertNotNull(res.preExpFactorA)
        assertEquals(trueA, res.preExpFactorA!!, trueA * 1e-3)
        assertEquals(1.0, res.rSquared, 1e-6)
        assertEquals(ArrheniusFitQuality.EXCELLENT, res.fitQuality)
        assertNotNull(res.eaStandardErrorKj)
        assertEquals(0.0, res.eaStandardErrorKj!!, 0.01)
        assertTrue(res.q10At25C > 2.0)
    }

    @Test
    fun inverseTimeProxyModeRecoversSameEaAndHidesAbsoluteA() {
        val trueEaKj = 52.0
        val factor = 1234.0
        val tempsK = listOf(293.15, 303.15, 313.15, 323.15)
        val rows = tempsK.mapIndexed { idx, tK ->
            val kProxy = factor * exp(-(trueEaKj * 1000.0) / (ArrheniusMathEngine.GAS_CONSTANT_R * tK))
            val timeVal = 1.0 / kProxy
            ArrheniusDataPoint("t$idx", tK.toString(), timeVal.toString())
        }

        val res = ArrheniusMathEngine.computeMultiPointRegression(
            rows = rows,
            tempUnit = ArrheniusTempUnit.KELVIN,
            inputMode = ArrheniusInputMode.INVERSE_TIME
        ).getOrThrow()

        assertEquals(trueEaKj, res.eaKjPerMol, 0.01)
        assertNull(res.preExpFactorA)
        assertEquals(ArrheniusFitQuality.EXCELLENT, res.fitQuality)
    }

    @Test
    fun initialRateProxyModeComputesEaAndHidesAbsoluteA() {
        val rows = listOf(
            ArrheniusDataPoint("p1", "25", "0.0182"),
            ArrheniusDataPoint("p2", "32", "0.0279"),
            ArrheniusDataPoint("p3", "40", "0.0445"),
            ArrheniusDataPoint("p4", "48", "0.0680"),
            ArrheniusDataPoint("p5", "55", "0.0985")
        )
        val res = ArrheniusMathEngine.computeMultiPointRegression(
            rows = rows,
            tempUnit = ArrheniusTempUnit.CELSIUS,
            inputMode = ArrheniusInputMode.INITIAL_RATE
        ).getOrThrow()

        assertTrue("Expected realistic Ea near 45 kJ/mol", res.eaKjPerMol in 42.0..49.0)
        assertNull(res.preExpFactorA)
        assertTrue(res.rSquared > 0.99)
    }

    @Test
    fun twoPointCalculationAndPredictK2MatchUnitsAndInverse() {
        val eaRes = ArrheniusMathEngine.computeTwoPointEa(
            t1Raw = "25",
            k1Raw = "1.2e-4",
            t2Raw = "45",
            k2Raw = "4.8e-4",
            tempUnit = ArrheniusTempUnit.CELSIUS,
            rateUnit = RateConstantUnit.PER_MOLAR_SECOND
        ).getOrThrow()

        assertTrue(eaRes.explanation.contains("M⁻¹·s⁻¹"))
        assertEquals(54.58, eaRes.eaKjPerMol, 0.1)

        val pred = ArrheniusMathEngine.predictK2(
            t1Raw = "25",
            k1Raw = "1.2e-4",
            t2Raw = "45",
            eaKjRaw = eaRes.eaKjPerMol.toString(),
            tempUnit = ArrheniusTempUnit.CELSIUS,
            rateUnit = RateConstantUnit.PER_MOLAR_SECOND
        ).getOrThrow()

        assertEquals(4.8e-4, pred.predictedK2, 1e-6)
        assertEquals(4.0, pred.ratio, 0.01)
    }

    @Test
    fun invalidInputsReturnFailuresCleanly() {
        val singleRow = listOf(ArrheniusDataPoint("p1", "25", "1e-4"))
        assertTrue(
            ArrheniusMathEngine.computeMultiPointRegression(
                singleRow, ArrheniusTempUnit.CELSIUS, ArrheniusInputMode.RATE_CONSTANT
            ).isFailure
        )

        val sameTemp = listOf(
            ArrheniusDataPoint("p1", "25", "1e-4"),
            ArrheniusDataPoint("p2", "25", "2e-4")
        )
        assertTrue(
            ArrheniusMathEngine.computeMultiPointRegression(
                sameTemp, ArrheniusTempUnit.CELSIUS, ArrheniusInputMode.RATE_CONSTANT
            ).isFailure
        )
    }

    @Test
    fun shareSummaryIncludesCsvHeaderAndEa() {
        val vm = ArrheniusViewModel()
        val summary = ArrheniusMathEngine.buildShareSummary(vm.uiState.value)
        assertTrue(summary.contains("Arrhenius & Activation Energy Summary"))
        assertTrue(summary.contains("CSV Data:"))
        assertTrue(summary.contains("1000_over_T_Kinv"))
        assertTrue(summary.contains("kJ/mol"))
    }
}
