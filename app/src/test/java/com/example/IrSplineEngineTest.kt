package com.example

import com.example.data.ir.CalibrationAnchor
import com.example.data.ir.IrCalibration2D
import com.example.data.ir.IrCalibrationAxis
import com.example.data.ir.IrControlNode
import com.example.data.ir.IrSplineEngine
import com.example.data.ir.NormalizedPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp

class IrSplineEngineTest {

    private fun standardAxis(
        leftX: Float = 0.08f,
        rightX: Float = 0.95f,
        bottomY: Float = 0.86f,
        leftWn: Float = 4000f,
        rightWn: Float = 500f
    ): IrCalibrationAxis = IrCalibrationAxis(
        startAnchor = CalibrationAnchor(leftX, leftWn, normalizedY = bottomY),
        endAnchor = CalibrationAnchor(rightX, rightWn, normalizedY = bottomY),
        midAnchor = null,
        axisY = bottomY
    )

    @Test
    fun calibration2D_mapsReversedWavenumberAndTransmittanceCorrectly() {
        val axis = standardAxis()
        val cal2d = IrCalibration2D(
            yMin = 0f,
            yMaxVal = 100f,
            yMaxAnchorX = 0.08f,
            yMaxAnchorY = 0.08f,
            yAxisMode = "%T"
        )

        // Origin (bottom-left) -> 4000 cm⁻¹, 0%T -> 100% absorption intensity
        val origin = NormalizedPoint(0.08f, 0.86f)
        assertEquals(4000f, IrSplineEngine.calculateWavenumber2D(origin, axis, cal2d), 0.5f)
        assertEquals(0f, IrSplineEngine.calculateYValue(origin, axis, cal2d), 0.5f)
        assertEquals(100f, IrSplineEngine.calculateRelativeIntensity(origin, axis, cal2d), 0.5f)

        // X-Max (bottom-right) -> 500 cm⁻¹, 0%T
        val xMax = NormalizedPoint(0.95f, 0.86f)
        assertEquals(500f, IrSplineEngine.calculateWavenumber2D(xMax, axis, cal2d), 0.5f)
        assertEquals(0f, IrSplineEngine.calculateYValue(xMax, axis, cal2d), 0.5f)

        // Y-Max (top-left) -> 4000 cm⁻¹, 100%T -> 0% absorption intensity
        val yMax = NormalizedPoint(0.08f, 0.08f)
        assertEquals(4000f, IrSplineEngine.calculateWavenumber2D(yMax, axis, cal2d), 0.5f)
        assertEquals(100f, IrSplineEngine.calculateYValue(yMax, axis, cal2d), 0.5f)
        assertEquals(0f, IrSplineEngine.calculateRelativeIntensity(yMax, axis, cal2d), 0.5f)

        // Midpoint -> 2250 cm⁻¹, 50%T -> 50% absorption intensity
        val mid = NormalizedPoint((0.08f + 0.95f) / 2f, (0.08f + 0.86f) / 2f)
        assertEquals(2250f, IrSplineEngine.calculateWavenumber2D(mid, axis, cal2d), 1.0f)
        assertEquals(50f, IrSplineEngine.calculateYValue(mid, axis, cal2d), 0.5f)
        assertEquals(50f, IrSplineEngine.calculateRelativeIntensity(mid, axis, cal2d), 0.5f)
    }

    @Test
    fun calibration2D_handlesCroppedTransmittanceAndAbsorbanceMode() {
        val axis = standardAxis()
        val croppedT = IrCalibration2D(
            yMin = 65f,
            yMaxVal = 100f,
            yMaxAnchorX = 0.08f,
            yMaxAnchorY = 0.08f,
            yAxisMode = "%T"
        )
        // Halfway vertically -> 82.5%T -> 50% relative intensity
        val midY = NormalizedPoint(0.50f, (0.08f + 0.86f) / 2f)
        assertEquals(82.5f, IrSplineEngine.calculateYValue(midY, axis, croppedT), 0.5f)
        assertEquals(50f, IrSplineEngine.calculateRelativeIntensity(midY, axis, croppedT), 0.5f)

        // Round-trip normalizedYForIntensity in %T
        val backY = IrSplineEngine.normalizedYForIntensity(0.50f, 80f, axis, croppedT)
        assertEquals(80f, IrSplineEngine.calculateRelativeIntensity(NormalizedPoint(0.50f, backY), axis, croppedT), 0.8f)

        // Absorbance mode: top = high intensity (100%), bottom = low intensity (0%)
        val absCal = IrCalibration2D.defaultForMode("Abs", leftX = 0.08f, topY = 0.08f)
        assertEquals(0f, IrSplineEngine.calculateRelativeIntensity(NormalizedPoint(0.50f, 0.86f), axis, absCal), 0.5f)
        assertEquals(100f, IrSplineEngine.calculateRelativeIntensity(NormalizedPoint(0.50f, 0.08f), axis, absCal), 0.5f)
        assertEquals(1.0f, IrSplineEngine.calculateYValue(midY, axis, absCal), 0.05f)
    }

    @Test
    fun simplifyAndResampleTrace_targets25To45NodesAndRetainsSharpDips() {
        val axis = standardAxis()
        val cal2d = IrCalibration2D.defaultForMode("%T", leftX = 0.08f, topY = 0.08f)
        val raw = mutableListOf<NormalizedPoint>()

        // Simulate a 220-point finger trace across 4000 -> 500 cm⁻¹ with 3 sharp FT-IR dips
        val count = 220
        for (i in 0 until count) {
            val tx = i.toDouble() / (count - 1).toDouble()
            val wn = 4000.0 - tx * 3500.0
            var pctT = 92.0
            listOf(3300.0 to 55.0, 1685.0 to 72.0, 1035.0 to 60.0).forEach { (center, depth) ->
                val d = (wn - center) / 45.0
                pctT -= depth * exp(-0.5 * d * d)
            }
            val u = (0.08 + tx * (0.95 - 0.08)).toFloat()
            val ty = (pctT / 100.0).coerceIn(0.0, 1.0)
            val v = (0.86 - ty * (0.86 - 0.08)).toFloat()
            raw.add(NormalizedPoint(u, v))
        }

        val nodes = IrSplineEngine.simplifyAndResampleTrace(raw, axis, cal2d)
        assertTrue("Expected 25..45 nodes, got ${nodes.size}", nodes.size in 25..45)
        // Nodes sorted left-to-right (increasing normX)
        for (i in 1 until nodes.size) {
            assertTrue(nodes[i].x >= nodes[i - 1].x)
        }

        // Sampled curve must be sorted ascending in wavenumber and capture the strong 1685 dip
        val sampled = IrSplineEngine.sampleCalibratedCurve(nodes, axis, cal2d, targetPointCount = 220)
        assertEquals(220, sampled.size)
        for (i in 1 until sampled.size) {
            assertTrue(sampled[i].wavenumber >= sampled[i - 1].wavenumber)
        }
        val deepestDip = sampled.minByOrNull { it.yValue }!!
        assertTrue("Expected deepest dip near 1685 cm⁻¹, got ${deepestDip.wavenumber}", abs(deepestDip.wavenumber - 1685f) < 60f)
        assertTrue("Expected deep %T near 20%, got ${deepestDip.yValue}", deepestDip.yValue < 32f)
    }

    @Test
    fun evaluateMonotoneCubicSpline_doesNotOvershootFlatBaseline() {
        val nodes = listOf(
            IrControlNode(x = 0.1f, y = 0.2f),
            IrControlNode(x = 0.3f, y = 0.2f),
            IrControlNode(x = 0.4f, y = 0.8f),
            IrControlNode(x = 0.5f, y = 0.2f),
            IrControlNode(x = 0.9f, y = 0.2f)
        )
        val spline = IrSplineEngine.evaluateMonotoneCubicSpline(nodes, samplesPerSegment = 16)
        assertTrue(spline.size > nodes.size)
        spline.forEach { pt ->
            assertTrue("Overshoot below 0.2: ${pt.y}", pt.y >= 0.1999f)
            assertTrue("Overshoot above 0.8: ${pt.y}", pt.y <= 0.8001f)
        }
    }

    @Test
    fun autoExtractPeaksFromTrace_detectsDipsInTransmittanceAndPeaksInAbsorbance() {
        val axis = standardAxis()
        val tCal = IrCalibration2D.defaultForMode("%T", leftX = 0.08f, topY = 0.08f)
        val tNodes = (0..40).map { i ->
            val tx = i / 40.0
            val wn = 4000.0 - tx * 3500.0
            val dip1 = 68.0 * exp(-0.5 * ((wn - 1685.0) / 55.0).let { it * it })
            val dip2 = 50.0 * exp(-0.5 * ((wn - 1035.0) / 55.0).let { it * it })
            val pctT = (94.0 - dip1 - dip2).coerceIn(5.0, 100.0)
            val u = (0.08 + tx * (0.95 - 0.08)).toFloat()
            val v = (0.86 - (pctT / 100.0) * (0.86 - 0.08)).toFloat()
            IrControlNode(x = u, y = v)
        }

        val tPeaks = IrSplineEngine.autoExtractPeaksFromTrace(tNodes, axis, tCal)
        assertTrue("Expected at least 2 peaks in %T trace, got ${tPeaks.size}", tPeaks.size >= 2)
        assertTrue(tPeaks.any { abs(it.wavenumber - 1685f) < 60f })
        assertTrue(tPeaks.any { abs(it.wavenumber - 1035f) < 60f })
        val strongestT = tPeaks.maxByOrNull { it.relativeIntensity }
        assertNotNull(strongestT)
        assertTrue(abs(strongestT!!.wavenumber - 1685f) < 60f)

        // Same bands pointing upward in Abs mode
        val absCal = IrCalibration2D.defaultForMode("Abs", leftX = 0.08f, topY = 0.08f)
        val aNodes = (0..40).map { i ->
            val tx = i / 40.0
            val wn = 4000.0 - tx * 3500.0
            val a1 = 1.4 * exp(-0.5 * ((wn - 1685.0) / 55.0).let { it * it })
            val a2 = 0.9 * exp(-0.5 * ((wn - 1035.0) / 55.0).let { it * it })
            val aVal = (0.1 + a1 + a2).coerceIn(0.0, 2.0)
            val u = (0.08 + tx * (0.95 - 0.08)).toFloat()
            val v = (0.86 - (aVal / 2.0) * (0.86 - 0.08)).toFloat()
            IrControlNode(x = u, y = v)
        }
        val aPeaks = IrSplineEngine.autoExtractPeaksFromTrace(aNodes, axis, absCal)
        assertTrue("Expected at least 2 peaks in Abs trace, got ${aPeaks.size}", aPeaks.size >= 2)
        assertTrue(aPeaks.any { abs(it.wavenumber - 1685f) < 60f })
        assertTrue(aPeaks.any { abs(it.wavenumber - 1035f) < 60f })
    }
}
