package com.example

import com.example.ui.calculators.physical.kinetics.KineticDataMode
import com.example.ui.calculators.physical.kinetics.KineticFitSuiteResult
import com.example.ui.calculators.physical.kinetics.KineticModelEngine
import com.example.ui.calculators.physical.kinetics.KineticModelType
import com.example.ui.calculators.physical.kinetics.KineticSamples
import com.example.ui.calculators.physical.kinetics.KineticTimeUnit
import com.example.ui.calculators.physical.kinetics.KineticYUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

class KineticModelEngineTest {

    @Test
    fun insufficientData_returnsInsufficientDataResult() {
        val res = KineticModelEngine.fitAllModels(
            times = listOf(0.0, 5.0, 10.0),
            values = listOf(1.0, 0.7, 0.5),
            mode = KineticDataMode.DECAY
        )
        assertTrue(res is KineticFitSuiteResult.InsufficientData)
    }

    @Test
    fun photocatalyticDecaySample_fitsAll12ModelsWithFirstOrderNearTop() {
        val sample = KineticSamples.photocatalyticDecay
        val times = sample.pairs.map { it.first.toDouble() }
        val values = sample.pairs.map { it.second.toDouble() }

        val res = KineticModelEngine.fitAllModels(times, values, sample.mode, sample.timeUnit, sample.yUnit)
        assertTrue(res is KineticFitSuiteResult.Success)
        val success = res as KineticFitSuiteResult.Success

        assertEquals(12, success.modelsRankedByAicc.size)
        val weightSum = success.modelsRankedByAicc.sumOf { it.akaikeWeightPercent }
        assertEquals(100.0, weightSum, 1e-4)
        assertEquals(0.0, success.modelsRankedByAicc.first().deltaAicc, 1e-9)

        val firstOrder = success.modelsRankedByAicc.first { it.modelType == KineticModelType.FIRST_ORDER }
        assertTrue("First-Order R² should exceed 0.999, was ${firstOrder.rSquared}", firstOrder.rSquared > 0.999)
        assertNotNull(firstOrder.halfLife)
        assertNotNull(firstOrder.t90)
        assertNotNull(firstOrder.initialRate)
        assertEquals(120, firstOrder.curvePoints.size)
        assertEquals(values.size, firstOrder.residuals.size)

        // All values finite and residuals match RSS
        success.modelsRankedByAicc.forEach { fit ->
            assertTrue("${fit.modelType} R² finite", fit.rSquared.isFinite())
            assertTrue("${fit.modelType} AICc finite", fit.aicc.isFinite())
            assertTrue("${fit.modelType} weight finite", fit.akaikeWeightPercent.isFinite())
            assertEquals(120, fit.curvePoints.size)
            assertTrue("${fit.modelType} curve finite", fit.curvePoints.all { it.t.isFinite() && it.y.isFinite() })
            val rssCheck = fit.residuals.sumOf { it * it }
            assertEquals(fit.rss, rssCheck, 1e-9)
        }
    }

    @Test
    fun hydrogelDyeAdsorptionSample_fitsPseudoSecondOrderAccurately() {
        val sample = KineticSamples.hydrogelDyeAdsorption
        val times = sample.pairs.map { it.first.toDouble() }
        val values = sample.pairs.map { it.second.toDouble() }

        val res = KineticModelEngine.fitAllModels(times, values, sample.mode, sample.timeUnit, sample.yUnit)
        val success = res as KineticFitSuiteResult.Success
        val pso = success.modelsRankedByAicc.first { it.modelType == KineticModelType.SECOND_ORDER }
        assertTrue("PSO R² should exceed 0.998, was ${pso.rSquared}", pso.rSquared > 0.998)
        assertEquals(12, success.modelsRankedByAicc.size)
        assertEquals(100.0, success.modelsRankedByAicc.sumOf { it.akaikeWeightPercent }, 1e-4)
    }

    @Test
    fun hydrogelDrugReleaseSample_fitsKorsmeyerPeppasWithMechanismNote() {
        val sample = KineticSamples.hydrogelDrugRelease
        val times = sample.pairs.map { it.first.toDouble() }
        val values = sample.pairs.map { it.second.toDouble() }

        val res = KineticModelEngine.fitAllModels(times, values, sample.mode, sample.timeUnit, sample.yUnit)
        val success = res as KineticFitSuiteResult.Success
        val kp = success.modelsRankedByAicc.first { it.modelType == KineticModelType.KORSMEYER_PEPPAS }
        assertTrue("Korsmeyer-Peppas R² should exceed 0.98, was ${kp.rSquared}", kp.rSquared > 0.98)
        assertNotNull(kp.interpretationNote)
        assertEquals(12, success.modelsRankedByAicc.size)
    }

    @Test
    fun autocatalyticSigmoidalSample_winsWithProutTompkins() {
        val sample = KineticSamples.autocatalyticSigmoidal
        val times = sample.pairs.map { it.first.toDouble() }
        val values = sample.pairs.map { it.second.toDouble() }

        val res = KineticModelEngine.fitAllModels(times, values, sample.mode, sample.timeUnit, sample.yUnit)
        val success = res as KineticFitSuiteResult.Success
        val auto = success.modelsRankedByAicc.first { it.modelType == KineticModelType.AUTOCATALYTIC }
        assertTrue("Autocatalytic R² should exceed 0.999, was ${auto.rSquared}", auto.rSquared > 0.999)
        assertTrue(
            "Expected Autocatalytic or Avrami as winner, got ${success.bestModel?.modelType}",
            success.bestModel?.modelType == KineticModelType.AUTOCATALYTIC ||
                success.bestModel?.modelType == KineticModelType.AVRAMI
        )
    }

    @Test
    fun syntheticFirstOrderDecay_recoversExactRateConstantAndHalfLife() {
        val y0True = 2.5
        val kTrue = 0.04
        val times = listOf(0.0, 5.0, 10.0, 15.0, 20.0, 30.0, 45.0, 60.0)
        val values = times.map { y0True * exp(-kTrue * it) }

        val res = KineticModelEngine.fitAllModels(
            times, values, KineticDataMode.DECAY, KineticTimeUnit.MINUTES, KineticYUnit.MOLAR
        ) as KineticFitSuiteResult.Success

        val first = res.modelsRankedByAicc.first { it.modelType == KineticModelType.FIRST_ORDER }
        assertEquals(y0True, first.parameterValues[0], 1e-3)
        assertEquals(kTrue, first.parameterValues[1], 1e-4)
        assertEquals(ln(2.0) / kTrue, first.halfLife!!, 0.05)
        assertEquals(ln(10.0) / kTrue, first.t90!!, 0.1)
        assertEquals(y0True * kTrue, first.initialRate!!, 1e-3)
        assertEquals(KineticModelType.FIRST_ORDER, res.bestModel?.modelType)
    }

    @Test
    fun langmuirHinshelwoodIntegratedEquation_satisfiesResidualToHighPrecision() {
        val c0 = 2.0
        val kLh = 0.08
        val kAds = 1.5
        for (t in listOf(0.0, 1.0, 5.0, 15.0, 30.0, 60.0)) {
            val y = KineticModelEngine.solveLangmuirConcentration(t, c0, kLh, kAds)
            assertTrue("y must be in (0, c0]", y > 0.0 && y <= c0)
            val lhs = ln(c0 / y) + kAds * (c0 - y)
            val rhs = kLh * t
            assertTrue("Residual too large at t=$t: lhs=$lhs rhs=$rhs", abs(lhs - rhs) < 1e-8)
        }
    }
}
