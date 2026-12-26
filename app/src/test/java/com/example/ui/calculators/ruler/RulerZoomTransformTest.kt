package com.example.ui.calculators.ruler

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulerZoomTransformTest {

    private val viewW = 1000f
    private val viewH = 800f
    private val bmpW = 2000f
    private val bmpH = 1000f

    @Test
    fun centroidAnchoredZoom_keepsPointUnderFingersPinned() {
        val initial = ViewportZoomState(zoomScale = 1.0f, panOffset = Offset.Zero)
        val centroid = Offset(x = 680f, y = 460f)

        val bmpUnderCentroid = RulerZoomTransform.screenToBitmap(
            screenPoint = centroid,
            viewWidth = viewW,
            viewHeight = viewH,
            bitmapWidth = bmpW,
            bitmapHeight = bmpH,
            imageRotation = 0f,
            zoomState = initial,
            coerceToBounds = false
        )
        assertNotNull(bmpUnderCentroid)

        val zoomed = RulerZoomTransform.applyZoomPan(
            current = initial,
            centroid = centroid,
            panDelta = Offset.Zero,
            zoomFactor = 3.5f,
            viewWidth = viewW,
            viewHeight = viewH,
            bitmapWidth = bmpW,
            bitmapHeight = bmpH,
            imageRotation = 0f
        )

        val projectedAfter = RulerZoomTransform.bitmapToScreen(
            bitmapPoint = bmpUnderCentroid!!,
            viewWidth = viewW,
            viewHeight = viewH,
            bitmapWidth = bmpW,
            bitmapHeight = bmpH,
            imageRotation = 0f,
            zoomState = zoomed
        )

        assertEquals(3.5f, zoomed.zoomScale, 0.001f)
        assertEquals(centroid.x, projectedAfter.x, 0.5f)
        assertEquals(centroid.y, projectedAfter.y, 0.5f)
    }

    @Test
    fun zoomScale_clampsBetweenOneAndTen() {
        val initial = ViewportZoomState(zoomScale = 1.0f, panOffset = Offset.Zero)

        val zoomedIn = RulerZoomTransform.applyZoomPan(
            current = initial,
            centroid = Offset(viewW / 2f, viewH / 2f),
            panDelta = Offset.Zero,
            zoomFactor = 25f,
            viewWidth = viewW,
            viewHeight = viewH,
            bitmapWidth = bmpW,
            bitmapHeight = bmpH
        )
        assertEquals(10.0f, zoomedIn.zoomScale, 0.001f)

        val zoomedOut = RulerZoomTransform.applyZoomPan(
            current = zoomedIn,
            centroid = Offset(viewW / 2f, viewH / 2f),
            panDelta = Offset(120f, -90f),
            zoomFactor = 0.01f,
            viewWidth = viewW,
            viewHeight = viewH,
            bitmapWidth = bmpW,
            bitmapHeight = bmpH
        )
        assertEquals(1.0f, zoomedOut.zoomScale, 0.001f)
        assertEquals(0f, zoomedOut.panOffset.x, 0.001f)
        assertEquals(0f, zoomedOut.panOffset.y, 0.001f)
    }

    @Test
    fun panClamp_preventsDraggingImageOffScreen() {
        // At 1x fitScale = 0.5, displayedW = 1000, displayedH = 500
        // At 4x zoom, displayedW = 4000, displayedH = 2000
        // maxPanX = (4000 - 1000)/2 = 1500, maxPanY = (2000 - 800)/2 = 600
        val clamped = RulerZoomTransform.clampPan(
            zoomScale = 4.0f,
            panOffset = Offset(5000f, -3000f),
            viewWidth = viewW,
            viewHeight = viewH,
            bitmapWidth = bmpW,
            bitmapHeight = bmpH,
            imageRotation = 0f
        )
        assertEquals(1500f, clamped.x, 0.01f)
        assertEquals(-600f, clamped.y, 0.01f)

        val recentered = RulerZoomTransform.clampPan(
            zoomScale = 1.0f,
            panOffset = Offset(200f, 150f),
            viewWidth = viewW,
            viewHeight = viewH,
            bitmapWidth = bmpW,
            bitmapHeight = bmpH,
            imageRotation = 0f
        )
        assertEquals(Offset.Zero, recentered)
    }

    @Test
    fun bitmapScreenRoundTrip_isExactAcrossRotationsAndZooms() {
        val rotations = listOf(0f, 90f, 180f, 270f)
        val states = listOf(
            ViewportZoomState(1.0f, Offset.Zero),
            ViewportZoomState(3.5f, Offset(120f, -80f)),
            ViewportZoomState(10.0f, Offset(-450f, 260f))
        )
        val sampleBmpPt = Offset(x = 735.5f, y = 412.25f)

        for (rot in rotations) {
            for (state in states) {
                val screen = RulerZoomTransform.bitmapToScreen(
                    bitmapPoint = sampleBmpPt,
                    viewWidth = viewW,
                    viewHeight = viewH,
                    bitmapWidth = bmpW,
                    bitmapHeight = bmpH,
                    imageRotation = rot,
                    zoomState = state
                )
                val backToBmp = RulerZoomTransform.screenToBitmap(
                    screenPoint = screen,
                    viewWidth = viewW,
                    viewHeight = viewH,
                    bitmapWidth = bmpW,
                    bitmapHeight = bmpH,
                    imageRotation = rot,
                    zoomState = state,
                    coerceToBounds = false
                )
                assertNotNull(backToBmp)
                assertEquals("rot=$rot zoom=${state.zoomScale} x", sampleBmpPt.x, backToBmp!!.x, 0.05f)
                assertEquals("rot=$rot zoom=${state.zoomScale} y", sampleBmpPt.y, backToBmp.y, 0.05f)
            }
        }
    }

    @Test
    fun zoomPillVisibilityAndFormatting() {
        assertFalse(ViewportZoomState(1.0f).isZoomed)
        assertFalse(ViewportZoomState(1.05f).isZoomed)
        assertTrue(ViewportZoomState(1.06f).isZoomed)

        assertEquals("1.0×", RulerZoomTransform.formatZoomLabel(1.0f))
        assertEquals("3.5×", RulerZoomTransform.formatZoomLabel(3.5f))
        assertEquals("10×", RulerZoomTransform.formatZoomLabel(10.0f))
        assertEquals("10×", RulerZoomTransform.formatZoomLabel(9.98f))
    }
}
