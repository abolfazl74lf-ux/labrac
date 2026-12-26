package com.example.ui.calculators.ruler

import androidx.compose.ui.geometry.Offset
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Viewport zoom & pan state anchored around the center of the image container.
 *
 * Forward transform (original bitmap pixel -> viewport screen pixel):
 * 1. Translate relative to bitmap center: `(bx - bmpW/2, by - bmpH/2)`
 * 2. Rotate by `imageRotation` degrees: `(rx, ry)`
 * 3. Scale by `fitScale * zoomScale`
 * 4. Translate by `(viewW/2, viewH/2) + panOffset`
 */
data class ViewportZoomState(
    val zoomScale: Float = RulerZoomTransform.MIN_ZOOM_SCALE,
    val panOffset: Offset = Offset.Zero
) {
    val isZoomed: Boolean
        get() = zoomScale > RulerZoomTransform.ZOOM_PILL_THRESHOLD
}

/**
 * Pure, unit-testable coordinate math for 2-finger centroid-anchored pinch-to-zoom & pan
 * shared across [com.example.ui.components.MeasurementCanvasView], the particle overlay Canvas,
 * Touch Fix, Freehand Lasso, and calibration logic.
 */
object RulerZoomTransform {
    const val MIN_ZOOM_SCALE = 1.0f
    const val MAX_ZOOM_SCALE = 10.0f
    const val ZOOM_PILL_THRESHOLD = 1.05f

    fun fitScale(
        viewWidth: Float,
        viewHeight: Float,
        bitmapWidth: Float,
        bitmapHeight: Float,
        imageRotation: Float = 0f
    ): Float {
        if (viewWidth <= 0f || viewHeight <= 0f || bitmapWidth <= 0f || bitmapHeight <= 0f) return 1f
        val rotatedW = if (imageRotation % 180f != 0f) bitmapHeight else bitmapWidth
        val rotatedH = if (imageRotation % 180f != 0f) bitmapWidth else bitmapHeight
        if (rotatedW <= 0f || rotatedH <= 0f) return 1f
        return min(viewWidth / rotatedW, viewHeight / rotatedH)
    }

    fun bitmapToScreen(
        bitmapPoint: Offset,
        viewWidth: Float,
        viewHeight: Float,
        bitmapWidth: Float,
        bitmapHeight: Float,
        imageRotation: Float = 0f,
        zoomState: ViewportZoomState = ViewportZoomState()
    ): Offset {
        val baseFit = fitScale(viewWidth, viewHeight, bitmapWidth, bitmapHeight, imageRotation)
        val effectiveScale = baseFit * zoomState.zoomScale
        val rotRad = Math.toRadians(imageRotation.toDouble())
        val cosRot = cos(rotRad).toFloat()
        val sinRot = sin(rotRad).toFloat()

        val dx0 = bitmapPoint.x - bitmapWidth / 2f
        val dy0 = bitmapPoint.y - bitmapHeight / 2f
        val rx = dx0 * cosRot - dy0 * sinRot
        val ry = dx0 * sinRot + dy0 * cosRot
        return Offset(
            x = rx * effectiveScale + viewWidth / 2f + zoomState.panOffset.x,
            y = ry * effectiveScale + viewHeight / 2f + zoomState.panOffset.y
        )
    }

    fun screenToBitmap(
        screenPoint: Offset,
        viewWidth: Float,
        viewHeight: Float,
        bitmapWidth: Float,
        bitmapHeight: Float,
        imageRotation: Float = 0f,
        zoomState: ViewportZoomState = ViewportZoomState(),
        coerceToBounds: Boolean = true
    ): Offset? {
        if (viewWidth <= 0f || viewHeight <= 0f || bitmapWidth <= 0f || bitmapHeight <= 0f) return null
        val baseFit = fitScale(viewWidth, viewHeight, bitmapWidth, bitmapHeight, imageRotation)
        val effectiveScale = baseFit * zoomState.zoomScale
        if (effectiveScale <= 0f) return null

        val rotRad = Math.toRadians(imageRotation.toDouble())
        val cosRot = cos(rotRad).toFloat()
        val sinRot = sin(rotRad).toFloat()

        val rx = (screenPoint.x - viewWidth / 2f - zoomState.panOffset.x) / effectiveScale
        val ry = (screenPoint.y - viewHeight / 2f - zoomState.panOffset.y) / effectiveScale
        val dx0 = rx * cosRot + ry * sinRot
        val dy0 = -rx * sinRot + ry * cosRot
        val bx = dx0 + bitmapWidth / 2f
        val by = dy0 + bitmapHeight / 2f
        return if (coerceToBounds) {
            Offset(
                x = bx.coerceIn(0f, bitmapWidth),
                y = by.coerceIn(0f, bitmapHeight)
            )
        } else {
            Offset(x = bx, y = by)
        }
    }

    /**
     * Clamps pan so the micrograph can be explored edge-to-edge when zoomed in
     * without ever being dragged completely off-screen, and auto-recenters at 1x.
     */
    fun clampPan(
        zoomScale: Float,
        panOffset: Offset,
        viewWidth: Float,
        viewHeight: Float,
        bitmapWidth: Float,
        bitmapHeight: Float,
        imageRotation: Float = 0f
    ): Offset {
        if (zoomScale <= MIN_ZOOM_SCALE + 0.001f || viewWidth <= 0f || viewHeight <= 0f) {
            return Offset.Zero
        }
        val baseFit = fitScale(viewWidth, viewHeight, bitmapWidth, bitmapHeight, imageRotation)
        val rotatedW = if (imageRotation % 180f != 0f) bitmapHeight else bitmapWidth
        val rotatedH = if (imageRotation % 180f != 0f) bitmapWidth else bitmapHeight
        val displayedW = rotatedW * baseFit * zoomScale
        val displayedH = rotatedH * baseFit * zoomScale
        val maxPanX = max((displayedW - viewWidth) / 2f, 0f)
        val maxPanY = max((displayedH - viewHeight) / 2f, 0f)
        return Offset(
            x = panOffset.x.coerceIn(-maxPanX, maxPanX),
            y = panOffset.y.coerceIn(-maxPanY, maxPanY)
        )
    }

    /**
     * Applies a 2-finger pinch-to-zoom and pan delta anchored around [centroid] so the
     * exact nanoparticle between the user's fingers stays pinned under their fingers.
     */
    fun applyZoomPan(
        current: ViewportZoomState,
        centroid: Offset,
        panDelta: Offset,
        zoomFactor: Float,
        viewWidth: Float,
        viewHeight: Float,
        bitmapWidth: Float,
        bitmapHeight: Float,
        imageRotation: Float = 0f
    ): ViewportZoomState {
        if (viewWidth <= 0f || viewHeight <= 0f || bitmapWidth <= 0f || bitmapHeight <= 0f) {
            return current
        }
        val safeZoomFactor = if (zoomFactor.isFinite() && zoomFactor > 0f) zoomFactor else 1f
        val newZoom = (current.zoomScale * safeZoomFactor).coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
        if (newZoom <= MIN_ZOOM_SCALE + 0.001f) {
            return ViewportZoomState(zoomScale = MIN_ZOOM_SCALE, panOffset = Offset.Zero)
        }
        val effectiveFactor = newZoom / current.zoomScale
        val viewCenter = Offset(viewWidth / 2f, viewHeight / 2f)
        val c = centroid - viewCenter
        val rawPan = Offset(
            x = (current.panOffset.x - c.x) * effectiveFactor + c.x + panDelta.x,
            y = (current.panOffset.y - c.y) * effectiveFactor + c.y + panDelta.y
        )
        val clampedPan = clampPan(
            zoomScale = newZoom,
            panOffset = rawPan,
            viewWidth = viewWidth,
            viewHeight = viewHeight,
            bitmapWidth = bitmapWidth,
            bitmapHeight = bitmapHeight,
            imageRotation = imageRotation
        )
        return ViewportZoomState(zoomScale = newZoom, panOffset = clampedPan)
    }

    fun formatZoomLabel(zoomScale: Float): String {
        val clamped = zoomScale.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
        return if (clamped >= 9.95f) {
            "10×"
        } else {
            String.format(Locale.US, "%.1f×", clamped)
        }
    }
}
