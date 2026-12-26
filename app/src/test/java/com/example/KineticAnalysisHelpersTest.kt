package com.example

import com.example.ui.calculators.physical.kinetics.KineticDataMode
import com.example.ui.calculators.physical.kinetics.KineticExperiment
import com.example.ui.calculators.physical.kinetics.KineticFitSuiteResult
import com.example.ui.calculators.physical.kinetics.KineticModelEngine
import com.example.ui.calculators.physical.kinetics.KineticModelType
import com.example.ui.calculators.physical.kinetics.KineticSamples
import com.example.ui.calculators.physical.kinetics.KineticTimeUnit
import com.example.ui.calculators.physical.kinetics.KineticYUnit
import com.example.ui.calculators.physical.kinetics.TheoreticalRateOrder
import com.example.ui.calculators.physical.kinetics.buildKineticShareReport
import com.example.ui.calculators.physical.kinetics.buildMechanisticInterpretation
import com.example.ui.calculators.physical.kinetics.computeTheoreticalRateLaw
import com.example.ui.calculators.physical.kinetics.extractPrimaryRateConstant
import com.example.ui.calculators.physical.kinetics.formatSecondaryTimeConversion
import com.example.ui.calculators.physical.kinetics.predictFromFittedModel
import com.example.ui.calculators.physical.kinetics.solveTimeForConversion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.ln

class KineticAnalysisHelpersTest {

    @Test
    fun predictorForwardAndInverse_matchAnalyticalHalfLifeAndT90() {
        val sample = KineticSamples.photocatalyticDecay
        val exp = KineticExperiment(
            name = sample.experimentName,
            mode = sample.mode,
            timeUnit = sample.timeUnit,
            yUnit = sample.yUnit,
            tempText = "25",
            points = sample.toDataPoints()
        )
        val fitResult = KineticModelEngine.fitAllModels(exp) as KineticFitSuiteResult.Success
        val firstOrder = fitResult.modelsRankedByAicc.first { it.modelType == KineticModelType.FIRST_ORDER }
        val rawFirst = fitResult.rawValues.first()
        val rawMax = fitResult.rawValues.maxOrNull()!!
        val rawMaxT = fitResult.rawTimes.maxOrNull()!!

        val predAtHalf = predictFromFittedModel(
            firstOrder, fitResult.mode, fitResult.yUnit, rawFirst, rawMax, firstOrder.halfLife!!
        )
        assertNotNull(predAtHalf)
        assertEquals(50.0, predAtHalf!!.conversionPercent, 0.5)

        val tFor90 = solveTimeForConversion(
            firstOrder, fitResult.mode, fitResult.yUnit, rawFirst, rawMax, rawMaxT, 90.0
        )
        assertNotNull(tFor90)
        assertEquals(firstOrder.t90!!, tFor90!!, 0.25)
    }

    @Test
    fun mechanisticInterpretations_tailorToModelParameters() {
        val kpSample = KineticSamples.hydrogelDrugRelease
        val kpRes = KineticModelEngine.fitAllModels(
            kpSample.pairs.map { it.first.toDouble() },
            kpSample.pairs.map { it.second.toDouble() },
            kpSample.mode,
            kpSample.timeUnit,
            kpSample.yUnit
        ) as KineticFitSuiteResult.Success
        val kp = kpRes.modelsRankedByAicc.first { it.modelType == KineticModelType.KORSMEYER_PEPPAS }
        val kpText = buildMechanisticInterpretation(kp, kpSample.mode)
        assertTrue(kpText.contains("nₖₚ"))

        val wm = kpRes.modelsRankedByAicc.first { it.modelType == KineticModelType.WEBER_MORRIS }
        val wmText = buildMechanisticInterpretation(wm, kpSample.mode)
        assertTrue(wmText.contains("diffusion", ignoreCase = true))

        val av = kpRes.modelsRankedByAicc.first { it.modelType == KineticModelType.AVRAMI }
        val avText = buildMechanisticInterpretation(av, kpSample.mode)
        assertTrue(avText.contains("Avrami exponent"))
    }

    @Test
    fun secondaryTimeConversion_formatsHumanFriendlyUnits() {
        assertEquals("852 s", formatSecondaryTimeConversion(14.2, KineticTimeUnit.MINUTES))
        assertEquals("2.000 h", formatSecondaryTimeConversion(120.0, KineticTimeUnit.MINUTES))
        assertEquals("1.500 min", formatSecondaryTimeConversion(90.0, KineticTimeUnit.SECONDS))
        assertEquals("90.00 min", formatSecondaryTimeConversion(1.5, KineticTimeUnit.HOURS))
    }

    @Test
    fun shareReportAndPrimaryRateExtraction_containAllSections() {
        val sample = KineticSamples.hydrogelDyeAdsorption
        val exp = KineticExperiment(
            name = sample.experimentName,
            mode = sample.mode,
            timeUnit = sample.timeUnit,
            yUnit = sample.yUnit,
            tempText = "25",
            points = sample.toDataPoints()
        )
        val fitResult = KineticModelEngine.fitAllModels(exp) as KineticFitSuiteResult.Success
        val pso = fitResult.modelsRankedByAicc.first { it.modelType == KineticModelType.SECOND_ORDER }
        val primaryK = extractPrimaryRateConstant(pso)
        assertNotNull(primaryK)
        assertEquals("k₂", primaryK!!.symbol)

        val report = buildKineticShareReport(exp, fitResult, pso)
        assertTrue(report.contains("Experiment: ${exp.name}"))
        assertTrue(report.contains("=== Ranked 12-Model Comparison"))
        assertTrue(report.contains("=== Selected Model Details ==="))
        assertTrue(report.contains("t, y_exp, y_fit, residual"))
    }

    @Test
    fun classicTheoreticalCalculator_matchesAnalyticalEquations() {
        val r0 = computeTheoreticalRateLaw(TheoreticalRateOrder.ZERO, a0 = 10.0, k = 0.5, t = 4.0)!!
        assertEquals(8.0, r0.remainingA, 1e-9)
        assertEquals(20.0, r0.conversionPercent, 1e-9)
        assertEquals(10.0, r0.halfLife!!, 1e-9)

        val r1 = computeTheoreticalRateLaw(TheoreticalRateOrder.FIRST, a0 = 2.0, k = 0.1, t = 10.0)!!
        assertEquals(2.0 * exp(-1.0), r1.remainingA, 1e-9)
        assertEquals(ln(2.0) / 0.1, r1.halfLife!!, 1e-9)

        val r2 = computeTheoreticalRateLaw(TheoreticalRateOrder.SECOND, a0 = 2.0, k = 0.25, t = 2.0)!!
        assertEquals(1.0, r2.remainingA, 1e-9)
        assertEquals(50.0, r2.conversionPercent, 1e-9)
        assertEquals(2.0, r2.halfLife!!, 1e-9)
    }
}
