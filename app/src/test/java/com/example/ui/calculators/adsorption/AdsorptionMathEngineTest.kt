package com.example.ui.calculators.adsorption

import com.example.ui.calculators.calibration.CalibrationSession
import com.example.ui.calculators.calibration.DataPoint
import com.example.ui.calculators.calibration.FitType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

class AdsorptionMathEngineTest {

    @Test
    fun absorbanceToConcentration_appliesLinearEquationDfAndZeroClamp() {
        // A = 0.05 * C + 0.01 -> C = ((A - 0.01) / 0.05) * DF
        val c1 = AdsorptionMathEngine.absorbanceToConcentration(
            absorbance = 0.51,
            slope = 0.05,
            intercept = 0.01,
            dilutionFactor = 2.0
        )
        assertNotNull(c1)
        assertEquals(20.0, c1!!, 1e-6)

        val clampedZero = AdsorptionMathEngine.absorbanceToConcentration(
            absorbance = 0.002,
            slope = 0.05,
            intercept = 0.01,
            dilutionFactor = 1.0
        )
        assertEquals(0.0, clampedZero!!, 1e-6)

        val zeroSlope = AdsorptionMathEngine.absorbanceToConcentration(0.5, 0.0, 0.0, 1.0)
        assertNull(zeroSlope)
    }

    @Test
    fun extractLinearCalibration_readsSavedCalibrationSessionPoints() {
        val session = CalibrationSession(
            name = "Methylene Blue 664 nm",
            points = listOf(
                DataPoint(x = 2.0, y = 0.12),
                DataPoint(x = 4.0, y = 0.22),
                DataPoint(x = 8.0, y = 0.42),
                DataPoint(x = 10.0, y = 0.52)
            ),
            fitType = FitType.LINEAR
        )
        val extracted = AdsorptionMathEngine.extractLinearCalibration(session)
        assertNotNull(extracted)
        assertEquals("Methylene Blue 664 nm", extracted!!.name)
        assertEquals(0.05, extracted.slope, 1e-6)
        assertEquals(0.02, extracted.intercept, 1e-6)
        assertEquals(1.0, extracted.rSquared, 1e-6)
        assertEquals(false, extracted.isApproximatedLinear)
    }

    @Test
    fun kineticsPfoDecay_recoversExactKappAndHalfLife() {
        val c0 = 20.0
        val kTrue = 0.025
        val volumeL = 0.1
        val massG = 0.025

        val inputs = listOf(0.0, 15.0, 30.0, 60.0, 90.0).map { t ->
            KineticRowInput(
                timeInput = t.toString(),
                measuredInput = (c0 * exp(-kTrue * t)).toString()
            )
        }
        val rows = AdsorptionMathEngine.computeKineticRows(inputs, c0, volumeL, massG, CalibrationConfig())
        val fit = AdsorptionMathEngine.fitKineticsModels(rows, c0, massG)

        assertNotNull(fit.pfoDecay)
        assertEquals(kTrue, fit.pfoDecay!!.kApp, 1e-5)
        assertEquals(ln(2.0) / kTrue, fit.pfoDecay!!.halfLife!!, 1e-4)
        assertEquals(1.0, fit.pfoDecay!!.rSquared, 1e-6)
    }

    @Test
    fun kineticsPsoHoMcKay_recoversExactQeAndK2() {
        val qeTrue = 50.0
        val k2True = 0.004
        val c0 = 100.0
        val volumeL = 0.1
        val massG = 0.1 // (C0 - Ct) * 1.0 = qt

        val inputs = listOf(10.0, 20.0, 40.0, 80.0, 120.0).map { t ->
            val qt = (k2True * qeTrue * qeTrue * t) / (1.0 + k2True * qeTrue * t)
            val ct = c0 - qt
            KineticRowInput(timeInput = t.toString(), measuredInput = ct.toString())
        }
        val rows = AdsorptionMathEngine.computeKineticRows(inputs, c0, volumeL, massG, CalibrationConfig())
        val fit = AdsorptionMathEngine.fitKineticsModels(rows, c0, massG)

        assertNotNull(fit.psoAdsorption)
        assertEquals(qeTrue, fit.psoAdsorption!!.qeCalc!!, 1e-4)
        assertEquals(k2True, fit.psoAdsorption!!.k2!!, 1e-6)
        assertEquals(1.0, fit.psoAdsorption!!.rSquared, 1e-6)
        assertEquals(KineticsModelType.PSO_ADSORPTION, fit.bestModel)
    }

    @Test
    fun kineticsLagergrenPfo_recoversK1FromObservedMaxQe() {
        val qeMax = 40.0
        val k1True = 0.05
        val c0 = 100.0
        val volumeL = 0.1
        val massG = 0.1

        // Include a very late point matching qeMax so max observed qt equals true qe
        val times = listOf(5.0, 10.0, 20.0, 40.0, 1000.0)
        val inputs = times.map { t ->
            val qt = if (t >= 1000.0) qeMax else qeMax * (1.0 - exp(-k1True * t))
            KineticRowInput(timeInput = t.toString(), measuredInput = (c0 - qt).toString())
        }
        val rows = AdsorptionMathEngine.computeKineticRows(inputs, c0, volumeL, massG, CalibrationConfig())
        val fit = AdsorptionMathEngine.fitKineticsModels(rows, c0, massG)

        assertNotNull(fit.lagergrenPfo)
        assertEquals(k1True, fit.lagergrenPfo!!.k1, 1e-4)
        assertEquals(1.0, fit.lagergrenPfo!!.rSquared, 1e-5)
    }

    @Test
    fun isothermLangmuir_recoversQmaxKlRlAndFavorability() {
        val qMaxTrue = 120.0
        val kLTrue = 0.08
        val volumeL = 0.05
        val massG = 0.02 // V/m = 2.5 L/g

        val ceValues = listOf(2.0, 5.0, 15.0, 30.0, 60.0)
        val inputs = ceValues.map { ce ->
            val qe = (qMaxTrue * kLTrue * ce) / (1.0 + kLTrue * ce)
            val c0 = ce + qe * (massG / volumeL)
            IsothermRowInput(c0Input = c0.toString(), measuredCeOrAeInput = ce.toString())
        }

        val rows = AdsorptionMathEngine.computeIsothermRows(inputs, volumeL, massG, CalibrationConfig())
        val fit = AdsorptionMathEngine.fitIsothermModels(rows, massG)

        assertNotNull(fit.langmuir)
        assertEquals(qMaxTrue, fit.langmuir!!.qMax!!, 1e-4)
        assertEquals(kLTrue, fit.langmuir!!.kL!!, 1e-5)
        assertEquals(1.0, fit.langmuir!!.rSquared, 1e-6)
        assertTrue(fit.langmuir!!.rL!! in 0.0..1.0)
        assertTrue(fit.langmuir!!.favorabilityLabel.startsWith("Favorable"))
        assertEquals(IsothermModelType.LANGMUIR, fit.bestModel)
    }

    @Test
    fun isothermFreundlich_recoversKfAndHeterogeneityFactor() {
        val kFTrue = 12.5
        val invNTrue = 0.45
        val volumeL = 0.05
        val massG = 0.02

        val ceValues = listOf(1.5, 4.0, 10.0, 25.0, 55.0)
        val inputs = ceValues.map { ce ->
            val qe = kFTrue * ce.pow(invNTrue)
            val c0 = ce + qe * (massG / volumeL)
            IsothermRowInput(c0Input = c0.toString(), measuredCeOrAeInput = ce.toString())
        }

        val rows = AdsorptionMathEngine.computeIsothermRows(inputs, volumeL, massG, CalibrationConfig())
        val fit = AdsorptionMathEngine.fitIsothermModels(rows, massG)

        assertNotNull(fit.freundlich)
        assertEquals(kFTrue, fit.freundlich!!.kF!!, 1e-3)
        assertEquals(invNTrue, fit.freundlich!!.invN, 1e-5)
        assertEquals(1.0 / invNTrue, fit.freundlich!!.n!!, 1e-4)
        assertEquals(1.0, fit.freundlich!!.rSquared, 1e-6)
        assertEquals(IsothermModelType.FREUNDLICH, fit.bestModel)
    }
}
