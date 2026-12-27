package com.example

import com.example.ui.calculators.tga.TgaAnalysisEngine
import com.example.ui.calculators.tga.TgaDtgEngine
import com.example.ui.calculators.tga.TgaDtgNormPoint
import com.example.ui.calculators.tga.TgaDtgSamplePreset
import com.example.ui.calculators.tga.TgaDtgYUnit
import com.example.ui.calculators.tga.TgaSmoothingLevel
import com.example.ui.calculators.tga.TgaSplineEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class TgaSplineEngineTest {

    @Test
    fun simplifyAndResampleTrace_simplifiesDenseStrokeIntoMonotonicBoundedNodes() {
        val cal = TgaDtgEngine.defaultCalibration(tMinC = 25.0, tMaxC = 800.0, yUnit = TgaDtgYUnit.WEIGHT_PCT)
        // Simulate a 160-point slightly shaky finger stroke extending slightly past the edge ticks
        val rawStroke = (0 until 160).mapNotNull { i ->
            val frac = -0.02 + (i / 159.0) * 1.04
            val t = cal.tMinC + frac * (cal.tMaxC - cal.tMinC)
            val w = TgaDtgEngine.evaluateSampleWeightPct(TgaDtgSamplePreset.HYDROGEL_NANOCOMPOSITE, t)
            val wobble = sin(i * 0.65) * 0.35
            cal.dataToNorm(t, (w + wobble).coerceIn(0.0, 105.0))
        }

        val nodes = TgaSplineEngine.simplifyAndResampleTrace(
            rawPoints = rawStroke,
            calibration = cal,
            targetMinNodes = 12,
            targetMaxNodes = 28
        )
        assertTrue("Expected 12..28 nodes, got ${nodes.size}", nodes.size in 12..28)

        val calibrated = TgaSplineEngine.nodesToCalibratedPoints(nodes, cal, TgaDtgYUnit.WEIGHT_PCT, 10.0)
        assertEquals(nodes.size, calibrated.size)

        // Strictly clamped inside [tMinC, tMaxC] — no "-2–756 °C" overshoot
        assertTrue("tMin ${calibrated.first().temperatureC} below bound", calibrated.first().temperatureC >= cal.tMinC)
        assertTrue("tMax ${calibrated.last().temperatureC} above bound", calibrated.last().temperatureC <= cal.tMaxC)

        // Strictly monotonic non-decreasing temperatures
        for (i in 0 until calibrated.lastIndex) {
            assertTrue(
                "Expected monotonic T at $i: ${calibrated[i].temperatureC} <= ${calibrated[i + 1].temperatureC}",
                calibrated[i].temperatureC <= calibrated[i + 1].temperatureC
            )
        }
    }

    @Test
    fun monotoneCubicSpline_hasZeroOvershootOnFlatPlateaus() {
        val controlPts = listOf(
            25.0 to 100.0,
            100.0 to 100.0,
            200.0 to 100.0,
            300.0 to 80.0,
            360.0 to 32.0,
            420.0 to 14.0,
            550.0 to 14.0,
            800.0 to 14.0
        )
        val gridT = DoubleArray(250) { i -> 25.0 + (i / 249.0) * (800.0 - 25.0) }
        val vals = TgaSplineEngine.evaluateMonotoneCubicAtX(controlPts, gridT)

        val minVal = vals.minOrNull()!!
        val maxVal = vals.maxOrNull()!!
        assertTrue("Undershoot below 14% plateau: $minVal", minVal >= 14.0 - 1e-6)
        assertTrue("Overshoot above 100% plateau: $maxVal", maxVal <= 100.0 + 1e-6)
    }

    @Test
    fun findCurveInsertionPoint_hitsNearbySegmentAndRejectsFarTap() {
        val nodes = listOf(
            TgaDtgNormPoint(0.15f, 0.20f),
            TgaDtgNormPoint(0.45f, 0.35f),
            TgaDtgNormPoint(0.85f, 0.80f)
        )
        val near = TgaSplineEngine.findCurveInsertionPoint(TgaDtgNormPoint(0.30f, 0.28f), nodes)
        assertNotNull(near)
        assertTrue(near!!.u in 0.20f..0.40f)

        val far = TgaSplineEngine.findCurveInsertionPoint(TgaDtgNormPoint(0.80f, 0.12f), nodes)
        assertNull(far)
    }

    @Test
    fun sparseTracedNodes_produceSmoothDtgPeaksThroughAnalysisEngine() {
        val cal = TgaDtgEngine.defaultCalibration(tMinC = 25.0, tMaxC = 800.0, yUnit = TgaDtgYUnit.WEIGHT_PCT)
        val raw = (0 until 120).mapNotNull { i ->
            val t = 25.0 + (i / 119.0) * 775.0
            val w = TgaDtgEngine.evaluateSampleWeightPct(TgaDtgSamplePreset.HYDROGEL_NANOCOMPOSITE, t)
            cal.dataToNorm(t, w)
        }
        val simplified = TgaSplineEngine.simplifyAndResampleTrace(raw, cal, targetMinNodes = 12, targetMaxNodes = 24)
        val tracedPoints = TgaSplineEngine.nodesToCalibratedPoints(simplified, cal, TgaDtgYUnit.WEIGHT_PCT, 10.0)

        val result = TgaAnalysisEngine.analyze(
            rawPoints = tracedPoints,
            heatingRateCPerMin = 10.0,
            initialMassMg = 10.0,
            smoothingLevel = TgaSmoothingLevel.MEDIUM,
            autoDetect = true
        )
        assertEquals(250, result.gridPoints.size)
        assertTrue("Expected at least 2 clean degradation steps, got ${result.steps.size}", result.steps.size >= 2)
        assertTrue(result.gridPoints.all { it.smoothedWeightPct.isFinite() && it.negDwDtPerC.isFinite() })
        assertEquals(14.0, result.residualPct ?: -1.0, 2.5)
    }
}
