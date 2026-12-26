package com.example.ui.chemschem

import androidx.compose.ui.geometry.Offset
import com.example.model.ChemicalTool
import com.example.model.ToolCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VectorArrowModelsTest {

    @Test
    fun arrowsCategoryContainsExpectedTenFullHeadedArrowsAndExcludesMechanismFishhooks() {
        val arrowTools = ChemicalTool.ALL_TOOLS.filter { it.category == ToolCategory.ARROWS }
        assertEquals(10, arrowTools.size)

        val expectedIds = setOf(
            "arrow_right",
            "double_arrow",
            "equilibrium",
            "dashed_flow",
            "bold_arrow",
            "open_head_arrow",
            "callout_arrow",
            "curved_arrow",
            "elbow_arrow",
            "four_pt_arrow"
        )
        assertEquals(expectedIds, arrowTools.map { it.id }.toSet())

        // Ensure no radical / fishhook / organic mech arrows appear in LabSetup
        val names = ChemicalTool.ALL_TOOLS.map { it.name.lowercase() }
        assertFalse(names.any { it.contains("radical") || it.contains("1e") || it.contains("fishhook") || it.contains("mech arrow") || it.contains("smart mech") })

        // Ensure none leak into LAB_TOOLS_92
        assertFalse(ChemicalTool.LAB_TOOLS_92.any { it.category == ToolCategory.ARROWS })

        // Every tool in ARROWS maps to a unique ArrowType
        val mappedTypes = arrowTools.mapNotNull { it.toVectorArrowType() }
        assertEquals(10, mappedTypes.toSet().size)
    }

    @Test
    fun arrowTypesHaveExpectedDefaultHeadStylesAndStrokeWidths() {
        assertEquals(ArrowheadStyle.OPEN, ArrowType.OPEN_HEAD.defaultArrowheadStyle())
        assertEquals(ArrowheadStyle.STEALTH, ArrowType.CALLOUT.defaultArrowheadStyle())
        assertEquals(ArrowheadStyle.FILLED, ArrowType.REACTION_STRAIGHT.defaultArrowheadStyle())
        assertEquals(ArrowheadStyle.FILLED, ArrowType.DOUBLE_ARROW.defaultArrowheadStyle())
        assertEquals(ArrowheadStyle.FILLED, ArrowType.DASHED_FLOW.defaultArrowheadStyle())
        assertEquals(ArrowheadStyle.FILLED, ArrowType.BOLD_ARROW.defaultArrowheadStyle())
        assertEquals(ArrowheadStyle.FILLED, ArrowType.MECHANISM_CURVED.defaultArrowheadStyle())
        assertEquals(ArrowheadStyle.FILLED, ArrowType.ELBOW.defaultArrowheadStyle())
        assertEquals(ArrowheadStyle.FILLED, ArrowType.MANUAL_4PT.defaultArrowheadStyle())

        assertTrue(ArrowType.BOLD_ARROW.defaultStrokeWidth() > ArrowType.REACTION_STRAIGHT.defaultStrokeWidth())
        assertFalse(ArrowType.REACTION_EQUILIBRIUM.supportsCustomArrowheadStyle)
        assertTrue(ArrowType.MANUAL_4PT.supportsCustomArrowheadStyle)
    }

    @Test
    fun hitTestElbowArrowDetectsBothOrthogonalLegs() {
        // Horizontal-first (dx=200 >= dy=100): corner at (200, 0)
        val elbowH = VectorArrow(
            start = Offset(0f, 0f),
            end = Offset(200f, 100f),
            type = ArrowType.ELBOW
        )
        assertEquals(Offset(200f, 0f), elbowCornerPoint(elbowH.start, elbowH.end, elbowH.elbowHorizontalFirst))
        assertTrue(hitTestVectorArrow(Offset(100f, 5f), elbowH, threshold = 20f))
        assertTrue(hitTestVectorArrow(Offset(200f, 50f), elbowH, threshold = 20f))
        assertFalse(hitTestVectorArrow(Offset(20f, 90f), elbowH, threshold = 20f))

        // Vertical-first (dx=80 < dy=200): corner at (0, 200)
        val elbowV = VectorArrow(
            start = Offset(0f, 0f),
            end = Offset(80f, 200f),
            type = ArrowType.ELBOW
        )
        assertEquals(Offset(0f, 200f), elbowCornerPoint(elbowV.start, elbowV.end, elbowV.elbowHorizontalFirst))
        assertTrue(hitTestVectorArrow(Offset(5f, 100f), elbowV, threshold = 20f))
        assertTrue(hitTestVectorArrow(Offset(40f, 200f), elbowV, threshold = 20f))
        assertFalse(hitTestVectorArrow(Offset(75f, 20f), elbowV, threshold = 20f))
    }

    @Test
    fun fourPtArrowCatmullRomPassesThroughAnchorsAndSupportsTransformAndShift() {
        val pts = listOf(
            Offset(0f, 0f),
            Offset(100f, -80f),
            Offset(200f, 80f),
            Offset(300f, 0f)
        )
        val arrow = VectorArrow(
            start = pts.first(),
            end = pts.last(),
            type = ArrowType.MANUAL_4PT,
            controlPoints = pts
        )

        val segs = computeCatmullRomSegments(pts)
        assertEquals(3, segs.size)
        assertEquals(pts[0], segs[0].p0)
        assertEquals(pts[1], segs[0].p1)
        assertEquals(pts[2], segs[1].p1)
        assertEquals(pts[3], segs[2].p1)

        // Hit testing detects points on the S-curve and misses points far away
        assertTrue(hitTestVectorArrow(Offset(100f, -80f), arrow, threshold = 20f))
        assertTrue(hitTestVectorArrow(Offset(200f, 80f), arrow, threshold = 20f))
        assertFalse(hitTestVectorArrow(Offset(150f, 250f), arrow, threshold = 20f))

        // Shifting updates start, end, and all 4 controlPoints
        val shifted = shiftVectorArrow(arrow, Offset(25f, -15f))
        assertEquals(Offset(25f, -15f), shifted.start)
        assertEquals(Offset(325f, -15f), shifted.end)
        assertEquals(4, shifted.controlPoints.size)
        assertEquals(Offset(125f, -95f), shifted.controlPoints[1])

        // Rotating 90 deg preserves 4 controlPoints and updates start/end
        val rotated = transformVectorArrowAroundCenter(arrow, rotationDeltaDeg = 90f, scaleFactor = 1f)
        assertNotNull(rotated)
        assertEquals(4, rotated.controlPoints.size)
        assertEquals(rotated.controlPoints.first(), rotated.start)
        assertEquals(rotated.controlPoints.last(), rotated.end)
        // Midpoint center is (150, 0); (0,0) rotated 90 deg around (150,0) -> (150, -150)
        assertEquals(150f, rotated.start.x, 0.5f)
        assertEquals(-150f, rotated.start.y, 0.5f)
    }

    @Test
    fun snapArrowEndpointLeavesCurvedElbowAnd4PtUnconstrained() {
        val start = Offset(0f, 0f)
        val slightAngle = Offset(100f, 5f) // ~2.86 deg
        val snappedStraight = snapArrowEndpoint(start, slightAngle, ArrowType.REACTION_STRAIGHT)
        assertEquals(0f, snappedStraight.y, 0.01f)

        val snappedDouble = snapArrowEndpoint(start, slightAngle, ArrowType.DOUBLE_ARROW)
        assertEquals(0f, snappedDouble.y, 0.01f)

        assertEquals(slightAngle, snapArrowEndpoint(start, slightAngle, ArrowType.MECHANISM_CURVED))
        assertEquals(slightAngle, snapArrowEndpoint(start, slightAngle, ArrowType.ELBOW))
        assertEquals(slightAngle, snapArrowEndpoint(start, slightAngle, ArrowType.MANUAL_4PT))
    }
}
