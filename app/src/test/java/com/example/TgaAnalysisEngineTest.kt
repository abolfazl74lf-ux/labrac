package com.example

import com.example.ui.calculators.tga.TgaAnalysisEngine
import com.example.ui.calculators.tga.TgaDtgConvention
import com.example.ui.calculators.tga.TgaDtgEngine
import com.example.ui.calculators.tga.TgaDtgPoint
import com.example.ui.calculators.tga.TgaDtgSamplePreset
import com.example.ui.calculators.tga.TgaSmoothingLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TgaAnalysisEngineTest {

    @Test
    fun calciumOxalate_detectsThreeStoichiometricStepsAndAsh() {
        val points = TgaDtgEngine.generateSamplePoints(TgaDtgSamplePreset.CALCIUM_OXALATE, pointCount = 140)
        val res = TgaAnalysisEngine.analyze(
            rawPoints = points,
            heatingRateCPerMin = 10.0,
            initialMassMg = 10.0,
            smoothingLevel = TgaSmoothingLevel.MEDIUM,
            autoDetect = true
        )

        assertEquals(250, res.gridPoints.size)
        assertEquals("Expected 3 stoichiometric steps for CaC2O4·H2O", 3, res.steps.size)

        // -H2O (~12.3%), -CO (~19.2%), -CO2 (~30.1%)
        assertEquals(12.3, res.steps[0].weightLossPct, 1.5)
        assertEquals(19.2, res.steps[1].weightLossPct, 1.8)
        assertEquals(30.1, res.steps[2].weightLossPct, 2.0)

        // CaO residual ash (~38.4%)
        assertNotNull(res.residualPct)
        assertEquals(38.4, res.residualPct!!, 0.8)
        assertEquals(3.84, res.residualMg!!, 0.1)

        // Peak temperatures near 185, 475, 715 °C
        assertEquals(185.0, res.steps[0].tPeakC, 12.0)
        assertEquals(475.0, res.steps[1].tPeakC, 12.0)
        assertEquals(715.0, res.steps[2].tPeakC, 12.0)

        // ISO 11358 T_onset must lie cleanly within [tStart, tPeak]
        res.steps.forEach { step ->
            assertTrue("T_onset (${step.tOnsetC}) < T_start (${step.tStartC})", step.tOnsetC >= step.tStartC)
            assertTrue("T_onset (${step.tOnsetC}) > T_peak (${step.tPeakC})", step.tOnsetC <= step.tPeakC)
        }
    }

    @Test
    fun hydrogelNanocomposite_detectsThreeStepsAndValidBenchmarks() {
        val points = TgaDtgEngine.generateSamplePoints(TgaDtgSamplePreset.HYDROGEL_NANOCOMPOSITE, pointCount = 120)
        val res = TgaAnalysisEngine.analyze(
            rawPoints = points,
            heatingRateCPerMin = 10.0,
            initialMassMg = 12.0,
            smoothingLevel = TgaSmoothingLevel.MEDIUM,
            autoDetect = true
        )

        assertEquals(3, res.steps.size)
        assertEquals(11.0, res.steps[0].weightLossPct, 2.0)
        assertEquals(24.0, res.steps[1].weightLossPct, 2.5)
        assertEquals(51.0, res.steps[2].weightLossPct, 3.0)
        assertEquals(14.0, res.residualPct!!, 1.0)
        assertEquals(12.0 * 0.14, res.residualMg!!, 0.15)

        // Benchmarks ordered properly: T5% < T10% < T50%
        assertNotNull(res.t5PctC)
        assertNotNull(res.t10PctC)
        assertNotNull(res.t50PctC)
        assertTrue(res.t5PctC!! < res.t10PctC!!)
        assertTrue(res.t10PctC!! < res.t50PctC!!)

        // Doyle's IPDT must be finite and above initial temperature
        assertNotNull(res.ipdtC)
        assertTrue("IPDT (${res.ipdtC}) should be within physical range", res.ipdtC!! in 200.0..950.0)
        assertTrue(res.aStar!! in 0.0..1.0)
        assertTrue(res.kStar!! >= 1.0)
    }

    @Test
    fun dtgConventions_andHeatingRateScalingWorkCorrectly() {
        val points = TgaDtgEngine.generateSamplePoints(TgaDtgSamplePreset.FLAME_RETARDANT_POLYMER)
        val res = TgaAnalysisEngine.analyze(
            rawPoints = points,
            heatingRateCPerMin = 20.0,
            initialMassMg = 10.0,
            smoothingLevel = TgaSmoothingLevel.LIGHT,
            autoDetect = true
        )
        val sample = res.gridPoints.maxByOrNull { it.negDwDtPerC }!!
        assertEquals(-sample.negDwDtPerC, sample.dtgValue(TgaDtgConvention.POS_DW_DT), 1e-9)
        assertEquals(sample.negDwDtPerC * 20.0, sample.dtgValue(TgaDtgConvention.NEG_DW_DT_MIN), 1e-9)
    }

    @Test
    fun analyze_handlesDuplicatesSparsePointsAndNaN() {
        val messy = listOf(
            TgaDtgPoint(temperatureC = 25.0, weightPct = 100.0),
            TgaDtgPoint(temperatureC = 25.0, weightPct = 99.6), // duplicate T
            TgaDtgPoint(temperatureC = Double.NaN, weightPct = 50.0), // NaN row
            TgaDtgPoint(temperatureC = 120.0, weightPct = 96.0),
            TgaDtgPoint(temperatureC = 280.0, weightPct = 94.0),
            TgaDtgPoint(temperatureC = 360.0, weightPct = 62.0),
            TgaDtgPoint(temperatureC = 480.0, weightPct = 58.0),
            TgaDtgPoint(temperatureC = 700.0, weightPct = 56.0)
        )
        val res = TgaAnalysisEngine.analyze(
            rawPoints = messy,
            heatingRateCPerMin = 10.0,
            initialMassMg = 10.0,
            smoothingLevel = TgaSmoothingLevel.MEDIUM,
            autoDetect = true
        )
        assertEquals(250, res.gridPoints.size)
        assertTrue(res.gridPoints.all { it.smoothedWeightPct.isFinite() && it.negDwDtPerC.isFinite() })
        // Residue stays at 56% -> T50% must be null
        assertNull(res.t50PctC)
        assertTrue(res.steps.isNotEmpty())
    }

    @Test
    fun suggestAssignments_matchesAllTemperatureRegimes() {
        assertTrue(TgaAnalysisEngine.suggestAssignments(95.0).contains("Adsorbed Moisture"))
        assertTrue(TgaAnalysisEngine.suggestAssignments(190.0).contains("Bound / Crystal Water"))
        assertTrue(TgaAnalysisEngine.suggestAssignments(360.0).contains("Polymer Backbone"))
        assertTrue(TgaAnalysisEngine.suggestAssignments(680.0).contains("Carbonate (−CO₂)"))
    }
}
