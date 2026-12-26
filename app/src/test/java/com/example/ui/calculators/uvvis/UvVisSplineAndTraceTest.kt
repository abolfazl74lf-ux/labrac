package com.example.ui.calculators.uvvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.tanh

class UvVisSplineAndTraceTest {

    private val defaultCalibration = UvVisCalibration2D(
        origin = UvVisNormalizedPoint(0.15f, 0.85f),
        xMax = UvVisNormalizedPoint(0.95f, 0.85f),
        yMax = UvVisNormalizedPoint(0.15f, 0.15f),
        lambdaMinNm = 200.0,
        lambdaMaxNm = 800.0,
        yMin = 0.0,
        yMaxVal = 2.0
    )

    /** Builds a realistic TiO2-like UV-Vis absorbance curve with a steep absorption edge near 385 nm. */
    private fun generateTiO2NormalizedTrace(
        count: Int = 140,
        reversed: Boolean = false,
        addOutOfBounds: Boolean = false
    ): List<UvVisNormalizedPoint> {
        val pts = mutableListOf<UvVisNormalizedPoint>()
        if (addOutOfBounds) {
            pts.add(UvVisNormalizedPoint(0.02f, 0.50f))
            pts.add(UvVisNormalizedPoint(0.99f, 0.98f))
        }
        for (i in 0 until count) {
            val t = i.toDouble() / (count - 1).toDouble()
            val lambda = 220.0 + t * (760.0 - 220.0)
            // High UV absorbance (~1.55) dropping sharply around 385 nm to flat visible baseline (~0.06)
            val absVal = 0.06 + 0.745 * (1.0 - tanh((lambda - 385.0) / 14.0))
            val norm = defaultCalibration.dataToNormalized(lambda, absVal)!!
            pts.add(norm)
        }
        return if (reversed) pts.reversed() else pts
    }

    @Test
    fun simplifyAndResampleTrace_produces12To18MonotonicNodes_andClampsOutOfBounds() {
        val raw = generateTiO2NormalizedTrace(count = 160, reversed = true, addOutOfBounds = true)
        val nodes = UvVisSplineEngine.simplifyAndResampleTrace(raw, defaultCalibration)

        assertTrue("Expected 12..18 nodes, got ${nodes.size}", nodes.size in 12..18)

        // All nodes must stay inside calibrated plot area and increase monotonically along X
        for (i in nodes.indices) {
            val p = nodes[i].point
            assertTrue("Node u out of plot bounds: ${p.u}", p.u in 0.149f..0.951f)
            assertTrue("Node v out of plot bounds: ${p.v}", p.v in 0.149f..0.851f)
            if (i > 0) {
                assertTrue(
                    "Nodes must be monotonically increasing in u: ${nodes[i - 1].point.u} >= ${p.u}",
                    p.u > nodes[i - 1].point.u
                )
            }
        }
    }

    @Test
    fun simplifyAndResampleTrace_mergesDuplicateXValuesSmoothly() {
        val raw = mutableListOf<UvVisNormalizedPoint>()
        // Create 30 points sharing almost identical X around 300 nm, plus a full curve
        repeat(15) { idx ->
            raw.add(defaultCalibration.dataToNormalized(300.0, 1.0 + idx * 0.02)!!)
        }
        raw.addAll(generateTiO2NormalizedTrace(count = 80))

        val nodes = UvVisSplineEngine.simplifyAndResampleTrace(raw, defaultCalibration)
        assertTrue(nodes.size in 12..18)
        for (i in 1 until nodes.size) {
            assertTrue(nodes[i].point.u > nodes[i - 1].point.u)
        }
    }

    @Test
    fun simplifyAndResampleTrace_keepsDenserNodesAlongSteepEdge() {
        val raw = generateTiO2NormalizedTrace(count = 200)
        val nodes = UvVisSplineEngine.simplifyAndResampleTrace(raw, defaultCalibration)

        val edgeNodes = nodes.count { node ->
            val data = defaultCalibration.normalizedToData(node.point.u, node.point.v)!!
            data.wavelengthNm in 340.0..440.0
        }
        val flatTailNodes = nodes.count { node ->
            val data = defaultCalibration.normalizedToData(node.point.u, node.point.v)!!
            data.wavelengthNm in 560.0..660.0
        }
        assertTrue(
            "Expected denser nodes on steep edge (340-440 nm: $edgeNodes) than flat tail (560-660 nm: $flatTailNodes)",
            edgeNodes >= flatTailNodes
        )
    }

    @Test
    fun evaluateMonotoneCubicSpline_noOvershootOnSharpStep() {
        // Sharp step dropping from y = 1.6 (small v) to y = 0.05 (large v)
        val stepCoords = listOf(
            250.0 to 1.60,
            320.0 to 1.60,
            360.0 to 1.55,
            385.0 to 0.80,
            410.0 to 0.08,
            460.0 to 0.05,
            600.0 to 0.05
        )
        val nodes = stepCoords.map { (wl, y) ->
            UvVisControlNode(point = defaultCalibration.dataToNormalized(wl, y)!!)
        }
        val minV = nodes.minOf { it.point.v }
        val maxV = nodes.maxOf { it.point.v }

        val splinePts = UvVisSplineEngine.evaluateMonotoneCubicSpline(nodes, samplesPerSegment = 20)
        assertTrue(splinePts.size > nodes.size)

        splinePts.forEach { pt ->
            assertTrue(
                "Spline overshot above max absorbance: v=${pt.v} < minV=$minV",
                pt.v >= minV - 1e-4f
            )
            assertTrue(
                "Spline overshot below min absorbance: v=${pt.v} > maxV=$maxV",
                pt.v <= maxV + 1e-4f
            )
        }
    }

    @Test
    fun sampleCalibratedCurve_returns180MonotonicPhysicalPoints() {
        val raw = generateTiO2NormalizedTrace(count = 150)
        val nodes = UvVisSplineEngine.simplifyAndResampleTrace(raw, defaultCalibration)
        val sampled = UvVisSplineEngine.sampleCalibratedCurve(
            nodes = nodes,
            calibration = defaultCalibration,
            targetPointCount = 180
        )

        assertEquals(180, sampled.size)
        for (i in 1 until sampled.size) {
            assertTrue(sampled[i].wavelengthNm > sampled[i - 1].wavelengthNm)
        }

        // Verify physical mapping matches expected TiO2 absorbance regions
        val uvPoint = sampled.first { it.wavelengthNm >= 260.0 }
        val visPoint = sampled.first { it.wavelengthNm >= 600.0 }
        assertTrue("Expected high UV absorbance (~1.5), got ${uvPoint.yValue}", uvPoint.yValue > 1.3)
        assertTrue("Expected low visible absorbance (~0.06), got ${visPoint.yValue}", visPoint.yValue < 0.2)
    }

    @Test
    fun findCurveInsertionPoint_hitsNearSplineAndMissesFarAway() {
        val nodes = listOf(
            250.0 to 1.0,
            450.0 to 1.0,
            650.0 to 1.0
        ).map { (wl, y) ->
            UvVisControlNode(point = defaultCalibration.dataToNormalized(wl, y)!!)
        }

        val nearTap = defaultCalibration.dataToNormalized(350.0, 1.02)!!
        val hit = UvVisSplineEngine.findCurveInsertionPoint(nearTap, nodes)
        assertNotNull("Expected tap near spline segment to return insertion point", hit)
        assertEquals(nearTap.u, hit!!.u, 0.01f)

        val farTap = defaultCalibration.dataToNormalized(350.0, 1.85)!!
        val miss = UvVisSplineEngine.findCurveInsertionPoint(farTap, nodes)
        assertNull("Expected tap far from spline to return null", miss)
    }

    @Test
    fun viewModel_traceFinish_nudge_moveClamp_andDeleteMinimumThree() {
        val vm = UvVisBandGapViewModel()
        val trace = generateTiO2NormalizedTrace(count = 120)

        vm.startFreehandTrace(trace.first())
        trace.drop(1).forEach { vm.appendFreehandTrace(it) }
        vm.finishFreehandTrace()

        val afterTrace = vm.uiState.value
        assertEquals(UvVisMode.ADJUST, afterTrace.activeMode)
        assertTrue(afterTrace.controlNodes.size in 12..18)
        assertTrue(afterTrace.canComputeBandGap)
        assertTrue(afterTrace.activeTraceStroke.isEmpty())

        // Select middle node and nudge UP -> higher Y (smaller v)
        val midIdx = afterTrace.controlNodes.size / 2
        val midNode = afterTrace.controlNodes[midIdx]
        vm.selectNode(midNode.id)
        val beforeNudgeData = vm.normalizedToData(midNode.point)!!
        vm.nudgeSelectedNode(stepXSign = 0, stepYSign = 1)
        val afterNudgeNode = vm.uiState.value.selectedNode!!
        val afterNudgeData = vm.normalizedToData(afterNudgeNode.point)!!
        assertTrue(afterNudgeData.yValue > beforeNudgeData.yValue)

        // Move clamping keeps monotonic ordering relative to neighbor nodes
        val prevNode = vm.uiState.value.controlNodes[midIdx - 1]
        vm.moveControlNode(midNode.id, UvVisNormalizedPoint(prevNode.point.u - 0.1f, afterNudgeNode.point.v))
        val clampedNode = vm.uiState.value.selectedNode!!
        assertTrue(
            "Moved node should stay strictly to the right of previous node",
            clampedNode.point.u > prevNode.point.u
        )

        // Insert node on curve increases total count
        val countBeforeInsert = vm.uiState.value.controlNodes.size
        val first = vm.uiState.value.controlNodes[0].point
        val second = vm.uiState.value.controlNodes[1].point
        val midPt = UvVisNormalizedPoint((first.u + second.u) / 2f, (first.v + second.v) / 2f)
        val inserted = vm.insertNodeOnCurve(midPt)
        if (inserted) {
            assertEquals(countBeforeInsert + 1, vm.uiState.value.controlNodes.size)
        }

        // Delete down to 3 nodes; further delete must be refused
        while (vm.uiState.value.controlNodes.size > 3) {
            val id = vm.uiState.value.controlNodes.first().id
            vm.selectNode(id)
            assertTrue(vm.deleteSelectedNode())
        }
        assertEquals(3, vm.uiState.value.controlNodes.size)
        assertFalse(vm.uiState.value.canComputeBandGap)

        vm.selectNode(vm.uiState.value.controlNodes.first().id)
        assertFalse("Must refuse deletion when only 3 nodes remain", vm.deleteSelectedNode())
        assertEquals(3, vm.uiState.value.controlNodes.size)

        // Sampled curve helper matches physical range
        val sampled = vm.getSampledCalibratedCurve(180)
        assertEquals(180, sampled.size)
        assertTrue(abs(sampled.last().wavelengthNm - sampled.first().wavelengthNm) > 100.0)

        // Clear resets nodes and selection
        vm.clearCurve()
        assertTrue(vm.uiState.value.controlNodes.isEmpty())
        assertNull(vm.uiState.value.selectedNodeId)
    }
}
