package com.example

import com.example.ui.calculators.physical.kissinger.TgaCalibration2D
import com.example.ui.calculators.physical.kissinger.TgaKineticsSplineEngine
import com.example.ui.calculators.physical.kissinger.TgaNormPoint
import com.example.ui.calculators.physical.kissinger.TgaTracePoint
import com.example.ui.calculators.voltammetry.CvCalibration2D
import com.example.ui.calculators.voltammetry.CvDataPoint
import com.example.ui.calculators.voltammetry.CvNormPoint
import com.example.ui.calculators.voltammetry.CvTraceNode
import com.example.ui.calculators.voltammetry.VoltammetrySplineEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

class SplineTracingEnginesTest {

    private val tgaCal = TgaCalibration2D(
        origin = TgaNormPoint(0.10, 0.90),
        xMax = TgaNormPoint(0.90, 0.90),
        yMax = TgaNormPoint(0.10, 0.10),
        tMin = 100.0,
        tMax = 600.0,
        yMin = 0.0,
        yMaxVal = 100.0
    )

    private val cvCal = CvCalibration2D(
        origin = CvNormPoint(0.10f, 0.90f),
        xMax = CvNormPoint(0.90f, 0.90f),
        yMax = CvNormPoint(0.10f, 0.10f),
        eMin = 0.0,
        eMax = 1.0,
        iMin = -10.0,
        iMax = 10.0
    )

    private fun shoelaceArea(pts: List<CvDataPoint>): Double {
        if (pts.size < 3) return 0.0
        var sum = 0.0
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            sum += a.e * b.i - b.e * a.i
        }
        return abs(sum) * 0.5
    }

    // -------------------------------------------------------------------------
    // TgaKineticsSplineEngine tests
    // -------------------------------------------------------------------------

    @Test
    fun tga_simplifyAndResampleTrace_targetsNodeRangeAndMonotonicOrder() {
        val raw = (0..180).mapNotNull { idx ->
            val t = 100.0 + 500.0 * (idx / 180.0)
            // Classic sigmoidal TGA drop from 100% to 12% around 350 C
            val w = 12.0 + 88.0 / (1.0 + exp((t - 350.0) / 18.0))
            tgaCal.dataToNorm(t, w)
        }
        val nodes = TgaKineticsSplineEngine.simplifyAndResampleTrace(
            rawPoints = raw,
            calibration = tgaCal,
            targetMinNodes = 12,
            targetMaxNodes = 24
        )
        assertTrue("Expected 12..24 nodes, got ${nodes.size}", nodes.size in 12..24)
        for (i in 0 until nodes.lastIndex) {
            assertTrue("Nodes must be sorted by ascending X", nodes[i].x <= nodes[i + 1].x)
        }
    }

    @Test
    fun tga_evaluateMonotoneCubicSpline_zeroOvershootOnPlateaus() {
        // Note: in image space, lower y means higher Weight % (y=0.1 -> 100%, y=0.8 -> 12.5%)
        val nodes = listOf(
            TgaNormPoint(0.10, 0.10),
            TgaNormPoint(0.25, 0.10),
            TgaNormPoint(0.38, 0.10),
            TgaNormPoint(0.45, 0.35),
            TgaNormPoint(0.52, 0.65),
            TgaNormPoint(0.60, 0.80),
            TgaNormPoint(0.75, 0.80),
            TgaNormPoint(0.90, 0.80)
        )
        val spline = TgaKineticsSplineEngine.evaluateMonotoneCubicSpline(nodes, samplesPerSegment = 20)
        assertTrue("Spline should be dense", spline.size > 100)
        for (pt in spline) {
            assertTrue("Overshoot above 100% plateau: y=${pt.y}", pt.y >= 0.10 - 1e-6)
            assertTrue("Undershoot below 12.5% plateau: y=${pt.y}", pt.y <= 0.80 + 1e-6)
        }
    }

    @Test
    fun tga_sampleCalibratedCurve_returns200SmoothSortedSamples() {
        val pts = (0..14).mapNotNull { idx ->
            val t = 100.0 + 500.0 * (idx / 14.0)
            val w = 10.0 + 90.0 / (1.0 + exp((t - 350.0) / 22.0))
            val norm = tgaCal.dataToNorm(t, w) ?: return@mapNotNull null
            TgaTracePoint("p$idx", norm.x, norm.y)
        }
        val sampled = TgaKineticsSplineEngine.sampleCalibratedCurve(pts, tgaCal, targetPointCount = 200)
        assertEquals(200, sampled.size)
        for (i in 0 until sampled.lastIndex) {
            assertTrue("Temperatures must strictly increase", sampled[i].first < sampled[i + 1].first)
        }
        val mid = sampled.minByOrNull { abs(it.first - 350.0) }!!
        assertEquals(55.0, mid.second, 2.0)
    }

    @Test
    fun tga_findCurveInsertionPoint_detectsNearAndIgnoresFarTap() {
        val nodes = listOf(
            TgaNormPoint(0.10, 0.20),
            TgaNormPoint(0.50, 0.50),
            TgaNormPoint(0.90, 0.80)
        )
        val near = TgaKineticsSplineEngine.findCurveInsertionPoint(TgaNormPoint(0.30, 0.36), nodes)
        assertNotNull("Expected near tap to find insertion point", near)
        val far = TgaKineticsSplineEngine.findCurveInsertionPoint(TgaNormPoint(0.30, 0.80), nodes)
        assertNull("Expected far tap to return null", far)
    }

    // -------------------------------------------------------------------------
    // VoltammetrySplineEngine tests (CV closed loop + Tafel open curve)
    // -------------------------------------------------------------------------

    @Test
    fun cv_simplifyClosedLoop_preservesSweepOrderAndNodeBounds() {
        // Build a synthetic closed CV ellipse in data space (E in [0.1, 0.9], I in [-6, 6])
        val count = 160
        val rawLoop = (0..count).mapNotNull { idx ->
            val theta = 2.0 * PI * (idx.toDouble() / count.toDouble())
            val e = 0.5 + 0.4 * cos(theta)
            val i = 6.0 * sin(theta)
            cvCal.dataToNorm(e, i)
        }
        val nodes = VoltammetrySplineEngine.simplifyClosedLoop(
            rawPoints = rawLoop,
            calibration = cvCal,
            targetMinNodes = 18,
            targetMaxNodes = 32
        )
        assertTrue("Expected 18..32 loop nodes, got ${nodes.size}", nodes.size in 18..32)

        // Confirm nodes are NOT sorted by X (both increasing and decreasing U transitions exist)
        var inc = 0
        var dec = 0
        for (k in nodes.indices) {
            val du = nodes[(k + 1) % nodes.size].u - nodes[k].u
            if (du > 1e-3f) inc++
            if (du < -1e-3f) dec++
        }
        assertTrue("Closed loop must have forward sweep (inc=$inc)", inc >= 3)
        assertTrue("Closed loop must have reverse sweep (dec=$dec)", dec >= 3)
    }

    @Test
    fun cv_closedCatmullRom_matchesAnalyticalEllipseArea() {
        val a = 0.40 // V
        val b = 6.0  // mA
        val expectedArea = PI * a * b

        val loopNodes = (0 until 20).mapNotNull { idx ->
            val theta = 2.0 * PI * (idx.toDouble() / 20.0)
            val norm = cvCal.dataToNorm(0.5 + a * cos(theta), b * sin(theta)) ?: return@mapNotNull null
            CvTraceNode("n$idx", norm)
        }
        val denseData = VoltammetrySplineEngine.sampleClosedLoopDataPoints(
            nodes = loopNodes,
            calibration = cvCal,
            targetSampleCount = 240
        )
        assertTrue("Expected ~240 closed spline samples, got ${denseData.size}", denseData.size in 200..260)
        assertTrue("All spline samples must be finite", denseData.all { it.e.isFinite() && it.i.isFinite() })

        val area = shoelaceArea(denseData)
        assertEquals(expectedArea, area, expectedArea * 0.025)
    }

    @Test
    fun cv_sampleClosedLoopDataPoints_preservesExactFourNodeRectangle() {
        val rectNodes = listOf(
            CvTraceNode("r0", cvCal.dataToNorm(0.1, -5.0)!!),
            CvTraceNode("r1", cvCal.dataToNorm(0.6, -5.0)!!),
            CvTraceNode("r2", cvCal.dataToNorm(0.6, 5.0)!!),
            CvTraceNode("r3", cvCal.dataToNorm(0.1, 5.0)!!)
        )
        val pts = VoltammetrySplineEngine.sampleClosedLoopDataPoints(rectNodes, cvCal, 240)
        assertEquals(4, pts.size)
        assertEquals(5.0, shoelaceArea(pts), 1e-3)
    }

    @Test
    fun cv_findClosedLoopInsertion_returnsSequentialIndex() {
        val nodes = (0 until 8).mapNotNull { idx ->
            val theta = 2.0 * PI * (idx.toDouble() / 8.0)
            val norm = cvCal.dataToNorm(0.5 + 0.35 * cos(theta), 6.0 * sin(theta)) ?: return@mapNotNull null
            CvTraceNode("n$idx", norm)
        }
        val midSegTap = cvCal.dataToNorm(0.5 + 0.35 * cos(PI / 8.0), 6.0 * sin(PI / 8.0))!!
        val hit = VoltammetrySplineEngine.findClosedLoopInsertion(midSegTap, nodes)
        assertNotNull("Expected tap near loop branch to match", hit)
        assertEquals(1, hit!!.first)
    }

    @Test
    fun tafel_simplifyAndSampleMonotoneCurve_preservesLinearSlope() {
        val raw = (0..120).mapNotNull { idx ->
            val e = 0.10 + 0.70 * (idx / 120.0)
            val y = -6.0 + 12.0 * ((e - 0.10) / 0.70)
            cvCal.dataToNorm(e, y)
        }
        val nodes = VoltammetrySplineEngine.simplifyMonotoneCurve(
            rawPoints = raw,
            calibration = cvCal,
            targetMinNodes = 10,
            targetMaxNodes = 22
        )
        assertTrue("Expected 10..22 Tafel nodes, got ${nodes.size}", nodes.size in 10..22)

        val sampled = VoltammetrySplineEngine.sampleMonotoneCurveData(nodes, cvCal, targetSampleCount = 100)
        assertEquals(100, sampled.size)
        for (i in 0 until sampled.lastIndex) {
            assertTrue("Tafel X must strictly increase", sampled[i].e < sampled[i + 1].e)
        }
        // Check midpoint
        val mid = sampled.minByOrNull { abs(it.e - 0.45) }!!
        assertEquals(0.0, mid.i, 0.15)
    }
}
