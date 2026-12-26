package com.example.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Offset
import com.example.ui.calculators.ruler.RulerZoomTransform
import com.example.ui.calculators.ruler.ViewportZoomState
import com.example.ui.calculators.ruler.calculateSnappedEndPoint
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

enum class MeasurementMode { LINE, CIRCLE, MASK_ERASER, CALIBRATE }
enum class MaskState { DEFINING_RECT, ERASING }

class MeasurementCanvasView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var currentMode: MeasurementMode = MeasurementMode.LINE
    var onMeasurementUpdated: ((length: Float?, area: Float?) -> Unit)? = null
    var lastMaskResetTrigger: Int = 0
    var lastDraftClearTrigger: Int = 0
    var onCalibrationLineDrawn: ((pixelDistance: Float) -> Unit)? = null
    var onCalibrationLineCoords: ((startX: Float, startY: Float, endX: Float, endY: Float) -> Unit)? = null
    var onDraftLineChanged: ((start: Offset, end: Offset, pixelLength: Float) -> Unit)? = null
    var onDraftLineFinished: ((start: Offset, end: Offset, pixelLength: Float) -> Unit)? = null
    var onDraftCircleChanged: ((center: Offset, radiusPx: Float) -> Unit)? = null
    var onDraftCircleFinished: ((center: Offset, radiusPx: Float) -> Unit)? = null
    var customPixelsPerUnit: Float? = null
    var measurementUnit: String = "mm"
    
    var imageRotation: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    var backgroundImage: android.graphics.Bitmap? = null
        set(value) {
            field = value
            invalidate()
        }

    var zoomState: ViewportZoomState = ViewportZoomState()
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /**
     * When true, touches are routed externally by the unified Compose `pointerInput`
     * gesture handler (`awaitEachGesture`) so 2-finger pinch-to-zoom never conflicts
     * with 1-finger caliper drawing/dragging.
     */
    var externalGestureHandlingEnabled: Boolean = false

    private val isImageSpace: Boolean
        get() = backgroundImage != null

    var isAxisLocked: Boolean = false
        set(value) {
            field = value
            if (value && isLineDrawn) {
                lockedAngle = kotlin.math.atan2((currentY - startY).toDouble(), (currentX - startX).toDouble()).toFloat()
            }
            invalidate()
        }

    var isShiftModifierActive: Boolean = false
        set(value) {
            field = value
            if (value && hasLine && isLineDrawn) {
                val snapped = calculateSnappedEndPoint(
                    start = Offset(startX, startY),
                    current = Offset(currentX, currentY)
                )
                currentX = snapped.x
                currentY = snapped.y
                if (currentMode == MeasurementMode.LINE) {
                    val dist = hypot(currentX - startX, currentY - startY)
                    onDraftLineChanged?.invoke(Offset(startX, startY), Offset(currentX, currentY), dist)
                }
            }
            invalidate()
        }
    private var lockedAngle = 0f

    private var startX = 0f
    private var startY = 0f
    private var currentX = 0f
    private var currentY = 0f
    private var isDrawing = false
    private var hasLine = false
    
    // Line mode dragging state
    private var isLineDrawn = false
    private var isDraggingStart = false
    private var isDraggingEnd = false
    private var isDraggingLineBody = false
    private var isDraggingHandleOffset = false
    private var dragOffsetX = 0f
    private var dragOffsetY = 0f
    private var lockedCaliperSide: Float? = null
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private val TOUCH_TOLERANCE = 80f

    // Snapshot captured at single-pointer ACTION_DOWN so a 2nd finger landing
    // cleanly reverts any tentative 1-finger draw/drag before entering pinch-to-zoom.
    private data class GestureSnapshot(
        val hasLine: Boolean,
        val isLineDrawn: Boolean,
        val isCircleDrawn: Boolean,
        val startX: Float,
        val startY: Float,
        val currentX: Float,
        val currentY: Float,
        val circleRadius: Float,
        val lockedCaliperSide: Float?,
        val lockedAngle: Float,
        val rectStartX: Float,
        val rectStartY: Float,
        val rectEndX: Float,
        val rectEndY: Float
    )

    private var preGestureSnapshot: GestureSnapshot? = null

    // Circle mode dragging state
    private var isCircleDrawn = false
    private var isDraggingCenter = false
    private var isDraggingRadius = false
    private var circleRadius = 0f

    // Mask Eraser state
    var eraserRadius: Float = 50f
    private var maskBitmap: android.graphics.Bitmap? = null
    private var maskCanvas: Canvas? = null
    private var calculatedAreaMm2 = 0f
    
    private var currentMaskState = MaskState.DEFINING_RECT
    private val rectStartPoint = PointF()
    private val rectEndPoint = PointF()
    private val ERASER_HANDLE_OFFSET = 150f
    
    private val maskBounds = android.graphics.RectF()
    private val handlePosition = PointF()
    private val eraserPosition = PointF()
    
    private val BROOM_LENGTH = 200f
    
    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#880099FF")
        style = Paint.Style.FILL
    }
    
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
    }
    
    private val eraserIndicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    
    private val eraserPath = Path()

    private val calibrateLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFC107") // Amber
        strokeWidth = 10f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val calibrateDashedLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFC107") // Amber
        strokeWidth = 5f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(15f, 15f), 0f)
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E676") // High-contrast Emerald
        strokeWidth = 10f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val dashedLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E676") // High-contrast Emerald
        strokeWidth = 5f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(15f, 15f), 0f)
    }

    private val caliperHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AA000000")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val caliperBridgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B3FFFFFF")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val caliperHandleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E61C2229")
        style = Paint.Style.FILL
    }

    private val caliperHandleActiveFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFF9800")
        style = Paint.Style.FILL
    }

    private val caliperHandleRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val caliperHandleGlyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E676") // High-contrast Emerald
        strokeWidth = 10f
        style = Paint.Style.STROKE
    }

    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F44336") // Red
        style = Paint.Style.FILL
    }
    private val activeMarkerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF9800") // Orange
        style = Paint.Style.FILL
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#44FF9800") // Semi-transparent Orange glow
        style = Paint.Style.FILL
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 50f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val textBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#88000000") // Semi-transparent black
        style = Paint.Style.FILL
    }

    private val lockIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF9800")
        style = Paint.Style.FILL
    }

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFilterBitmap = true
    }

    private val anchorDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val anchorRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF9800")
        style = Paint.Style.STROKE
    }

    private val shiftRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2196F3")
        style = Paint.Style.STROKE
    }

    private val caliperGripPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#DD1C2229")
        style = Paint.Style.FILL
    }

    private val caliperGripPillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CCFFFFFF")
        style = Paint.Style.STROKE
    }

    private val caliperTipFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val caliperTipPath1 = Path()
    private val caliperTipPath2 = Path()
    private val tempRectF = android.graphics.RectF()

    internal data class CaliperGeometry(
        val ux: Float,          // Unit vector along P1 -> P2
        val uy: Float,
        val px: Float,          // Unit perpendicular vector toward offset handles
        val py: Float,
        val sideSign: Float,
        val pixelDistance: Float,
        val jaw1TopX: Float,
        val jaw1TopY: Float,
        val jaw1BottomX: Float,
        val jaw1BottomY: Float,
        val jaw2TopX: Float,
        val jaw2TopY: Float,
        val jaw2BottomX: Float,
        val jaw2BottomY: Float,
        val handle1X: Float,
        val handle1Y: Float,
        val handle2X: Float,
        val handle2Y: Float
    )

    private val densityPx: Float
        get() = resources.displayMetrics.density.coerceAtLeast(1f)

    internal val caliperHandleOffsetPx: Float
        get() = 56f * densityPx

    internal val caliperJawUpperExtPx: Float
        get() = 8f * densityPx

    internal val caliperJawLowerExtPx: Float
        get() = caliperHandleOffsetPx + 14f * densityPx

    private val handleHitRadiusPx: Float
        get() = 26f * densityPx // 52dp diameter >= 44dp touch target

    private val bridgeHitRadiusPx: Float
        get() = 22f * densityPx

    private val directEndpointTolerancePx: Float
        get() = 22f * densityPx

    internal fun computeCaliperGeometry(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        forcedSideSign: Float? = null
    ): CaliperGeometry {
        val dx = x2 - x1
        val dy = y2 - y1
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val ux = if (dist > 0.001f) dx / dist else 1f
        val uy = if (dist > 0.001f) dy / dist else 0f
        val basePx = -uy
        val basePy = ux

        val sideSign = if (forcedSideSign != null) {
            forcedSideSign
        } else {
            // Prefer downward/rightward side so fingers never cover the top of the particle
            var sign = if (basePy < -0.001f || (abs(basePy) <= 0.001f && basePx < 0f)) -1f else 1f
            if (width > 0 && height > 0) {
                val margin = 20f * densityPx
                val offset = caliperHandleOffsetPx
                val candOut = countOutsideBounds(
                    x1 + basePx * sign * offset, y1 + basePy * sign * offset,
                    x2 + basePx * sign * offset, y2 + basePy * sign * offset,
                    margin
                )
                if (candOut > 0) {
                    val oppSign = -sign
                    val oppOut = countOutsideBounds(
                        x1 + basePx * oppSign * offset, y1 + basePy * oppSign * offset,
                        x2 + basePx * oppSign * offset, y2 + basePy * oppSign * offset,
                        margin
                    )
                    if (oppOut < candOut) {
                        sign = oppSign
                    }
                }
            }
            sign
        }

        val px = basePx * sideSign
        val py = basePy * sideSign
        val upper = caliperJawUpperExtPx
        val lower = caliperJawLowerExtPx
        val offset = caliperHandleOffsetPx

        return CaliperGeometry(
            ux = ux,
            uy = uy,
            px = px,
            py = py,
            sideSign = sideSign,
            pixelDistance = dist,
            jaw1TopX = x1 - px * upper,
            jaw1TopY = y1 - py * upper,
            jaw1BottomX = x1 + px * lower,
            jaw1BottomY = y1 + py * lower,
            jaw2TopX = x2 - px * upper,
            jaw2TopY = y2 - py * upper,
            jaw2BottomX = x2 + px * lower,
            jaw2BottomY = y2 + py * lower,
            handle1X = x1 + px * offset,
            handle1Y = y1 + py * offset,
            handle2X = x2 + px * offset,
            handle2Y = y2 + py * offset
        )
    }

    private fun countOutsideBounds(
        hx1: Float,
        hy1: Float,
        hx2: Float,
        hy2: Float,
        margin: Float
    ): Int {
        var count = 0
        if (hx1 < margin || hx1 > width - margin || hy1 < margin || hy1 > height - margin) count++
        if (hx2 < margin || hx2 > width - margin || hy2 < margin || hy2 > height - margin) count++
        return count
    }

    private fun isTouchInsideCaliperBand(
        touchX: Float,
        touchY: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        geo: CaliperGeometry
    ): Boolean {
        if (geo.pixelDistance <= 1f) return false
        val relX = touchX - x1
        val relY = touchY - y1
        val along = relX * geo.ux + relY * geo.uy
        val perp = relX * geo.px + relY * geo.py
        val alongMargin = 10f * densityPx
        val minPerp = -14f * densityPx
        val maxPerp = caliperJawLowerExtPx + 10f * densityPx
        return along in -alongMargin..(geo.pixelDistance + alongMargin) && perp in minPerp..maxPerp
    }

    /**
     * Computes the scale ratio between the original Bitmap and the rendered Canvas image bounds
     * (`bitmap.width.toFloat() / renderedImageWidth` assuming ContentScale.Fit).
     */
    fun getImageScaleRatio(): Float {
        val bmp = backgroundImage ?: return 1f
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        if (viewWidth <= 0f || viewHeight <= 0f) return 1f
        val bmpWidth = bmp.width.toFloat()
        val bmpHeight = bmp.height.toFloat()
        val rotatedBmpWidth = if (imageRotation % 180f != 0f) bmpHeight else bmpWidth
        val rotatedBmpHeight = if (imageRotation % 180f != 0f) bmpWidth else bmpHeight
        if (rotatedBmpWidth <= 0f || rotatedBmpHeight <= 0f) return 1f

        val fitScale = kotlin.math.min(viewWidth / rotatedBmpWidth, viewHeight / rotatedBmpHeight)
        val renderedImageWidth = rotatedBmpWidth * fitScale
        return if (renderedImageWidth > 0f) rotatedBmpWidth / renderedImageWidth else 1f
    }

    private fun toScreenPoint(storedX: Float, storedY: Float): Offset {
        val bmp = backgroundImage ?: return Offset(storedX, storedY)
        return RulerZoomTransform.bitmapToScreen(
            bitmapPoint = Offset(storedX, storedY),
            viewWidth = width.toFloat(),
            viewHeight = height.toFloat(),
            bitmapWidth = bmp.width.toFloat(),
            bitmapHeight = bmp.height.toFloat(),
            imageRotation = imageRotation,
            zoomState = zoomState
        )
    }

    private fun toStoredPoint(screenX: Float, screenY: Float, coerceToBounds: Boolean = false): Offset {
        val bmp = backgroundImage ?: return Offset(screenX, screenY)
        return RulerZoomTransform.screenToBitmap(
            screenPoint = Offset(screenX, screenY),
            viewWidth = width.toFloat(),
            viewHeight = height.toFloat(),
            bitmapWidth = bmp.width.toFloat(),
            bitmapHeight = bmp.height.toFloat(),
            imageRotation = imageRotation,
            zoomState = zoomState,
            coerceToBounds = coerceToBounds
        ) ?: Offset(screenX, screenY)
    }

    private fun effectiveImageScale(): Float {
        val bmp = backgroundImage ?: return 1f
        val baseFit = RulerZoomTransform.fitScale(
            viewWidth = width.toFloat(),
            viewHeight = height.toFloat(),
            bitmapWidth = bmp.width.toFloat(),
            bitmapHeight = bmp.height.toFloat(),
            imageRotation = imageRotation
        )
        return (baseFit * zoomState.zoomScale).coerceAtLeast(0.0001f)
    }

    private fun storedDistanceToUnit(storedDistance: Float): Float {
        return if (customPixelsPerUnit != null) {
            if (isImageSpace) {
                storedDistance / customPixelsPerUnit!!
            } else {
                val trueBitmapLength = storedDistance * getImageScaleRatio()
                trueBitmapLength / customPixelsPerUnit!!
            }
        } else {
            val screenDist = if (isImageSpace) storedDistance * effectiveImageScale() else storedDistance
            val xdpi = resources.displayMetrics.xdpi
            (screenDist / xdpi) * 25.4f
        }
    }

    private fun pixelDistanceToUnit(pixelDistance: Float): Float {
        return if (customPixelsPerUnit != null) {
            val trueBitmapLength = pixelDistance * getImageScaleRatio()
            trueBitmapLength / customPixelsPerUnit!!
        } else {
            val xdpi = resources.displayMetrics.xdpi
            (pixelDistance / xdpi) * 25.4f
        }
    }

    private fun pixelAreaToMm2(pixels: Int): Float {
        return if (customPixelsPerUnit != null) {
            val imageScaleRatio = getImageScaleRatio()
            val sideUnit = imageScaleRatio / customPixelsPerUnit!!
            pixels * (sideUnit * sideUnit)
        } else {
            val pixelWidthMm = 25.4f / resources.displayMetrics.xdpi
            val pixelHeightMm = 25.4f / resources.displayMetrics.ydpi
            pixels * pixelWidthMm * pixelHeightMm
        }
    }

    private val touchTolerancePx: Float
        get() = 32f * resources.displayMetrics.density

    private val corridorTolerancePx: Float
        get() = 180f * resources.displayMetrics.density

    private fun isTouchInCaliperCorridor(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float, maxDist: Float): Boolean {
        val l2 = (x1 - x2) * (x1 - x2) + (y1 - y2) * (y1 - y2)
        if (l2 == 0f) return false
        val t = ((px - x1) * (x2 - x1) + (py - y1) * (y2 - y1)) / l2
        if (t < 0f || t > 1f) return false
        val projX = x1 + t * (x2 - x1)
        val projY = y1 + t * (y2 - y1)
        return hypot(px - projX, py - projY) <= maxDist
    }

    private fun distanceToSegment(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val l2 = (x1 - x2) * (x1 - x2) + (y1 - y2) * (y1 - y2)
        if (l2 == 0f) return hypot(px - x1, py - y1)
        var t = ((px - x1) * (x2 - x1) + (py - y1) * (y2 - y1)) / l2
        t = max(0f, kotlin.math.min(1f, t))
        val projX = x1 + t * (x2 - x1)
        val projY = y1 + t * (y2 - y1)
        return hypot(px - projX, py - projY)
    }

    fun resetMaskArea() {
        if (width <= 0 || height <= 0) return
        
        if (maskBitmap == null) {
            maskBitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
            maskCanvas = Canvas(maskBitmap!!)
        }
        
        maskCanvas?.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        
        currentMaskState = MaskState.DEFINING_RECT
        calculatedAreaMm2 = 0f
        
        invalidate()
    }

    /**
     * Clears any active draft line or circle overlay after manual logging or mode changes.
     */
    fun clearActiveDraftShape() {
        hasLine = false
        isLineDrawn = false
        isCircleDrawn = false
        isDrawing = false
        isDraggingStart = false
        isDraggingEnd = false
        isDraggingLineBody = false
        isDraggingHandleOffset = false
        dragOffsetX = 0f
        dragOffsetY = 0f
        lockedCaliperSide = null
        isDraggingCenter = false
        isDraggingRadius = false
        circleRadius = 0f
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && maskBitmap == null) {
            resetMaskArea()
        }
    }

    private fun updatePositions(touchX: Float, touchY: Float) {
        handlePosition.set(touchX, touchY)
        val maskCenterX = maskBounds.centerX()
        val maskCenterY = maskBounds.centerY()
        val dx = maskCenterX - touchX
        val dy = maskCenterY - touchY
        val angle = kotlin.math.atan2(dy.toDouble(), dx.toDouble())
        val eraserX = touchX + (kotlin.math.cos(angle) * BROOM_LENGTH).toFloat()
        val eraserY = touchY + (kotlin.math.sin(angle) * BROOM_LENGTH).toFloat()
        eraserPosition.set(eraserX, eraserY)
    }

    fun beginSinglePointerGesture(touchX: Float, touchY: Float) {
        preGestureSnapshot = GestureSnapshot(
            hasLine = hasLine,
            isLineDrawn = isLineDrawn,
            isCircleDrawn = isCircleDrawn,
            startX = startX,
            startY = startY,
            currentX = currentX,
            currentY = currentY,
            circleRadius = circleRadius,
            lockedCaliperSide = lockedCaliperSide,
            lockedAngle = lockedAngle,
            rectStartX = rectStartPoint.x,
            rectStartY = rectStartPoint.y,
            rectEndX = rectEndPoint.x,
            rectEndY = rectEndPoint.y
        )

        isDrawing = true
        hasLine = true

        if (currentMode == MeasurementMode.LINE || currentMode == MeasurementMode.CALIBRATE) {
            if (isLineDrawn) {
                // Perform all hit-testing in zoom-invariant screen coordinates!
                val sP1 = toScreenPoint(startX, startY)
                val sP2 = toScreenPoint(currentX, currentY)
                val geo = computeCaliperGeometry(sP1.x, sP1.y, sP2.x, sP2.y)
                val distHandle1 = hypot(touchX - geo.handle1X, touchY - geo.handle1Y)
                val distHandle2 = hypot(touchX - geo.handle2X, touchY - geo.handle2Y)
                val distStart = hypot(touchX - sP1.x, touchY - sP1.y)
                val distEnd = hypot(touchX - sP2.x, touchY - sP2.y)
                val distBridge = distanceToSegment(
                    touchX, touchY,
                    geo.handle1X, geo.handle1Y,
                    geo.handle2X, geo.handle2Y
                )

                // Priority 1: offset caliper thumb-grip handles (finger-free precision alignment)
                if (distHandle1 <= handleHitRadiusPx && distHandle1 <= distHandle2) {
                    if (!isAxisLocked) {
                        isDraggingStart = true
                        isDraggingHandleOffset = true
                        dragOffsetX = sP1.x - touchX
                        dragOffsetY = sP1.y - touchY
                        lockedCaliperSide = geo.sideSign
                    }
                } else if (distHandle2 <= handleHitRadiusPx) {
                    isDraggingEnd = true
                    isDraggingHandleOffset = true
                    dragOffsetX = sP2.x - touchX
                    dragOffsetY = sP2.y - touchY
                    lockedCaliperSide = geo.sideSign
                } else if (distBridge <= bridgeHitRadiusPx) {
                    // Priority 2: offset bridge/rail between handles translates entire caliper
                    if (!isAxisLocked) {
                        isDraggingLineBody = true
                        lastTouchX = touchX
                        lastTouchY = touchY
                        lockedCaliperSide = geo.sideSign
                    }
                } else if (distStart <= directEndpointTolerancePx) {
                    // Priority 3: direct endpoint fallback
                    if (!isAxisLocked) {
                        isDraggingStart = true
                        isDraggingHandleOffset = false
                        dragOffsetX = 0f
                        dragOffsetY = 0f
                        lockedCaliperSide = geo.sideSign
                    }
                } else if (distEnd <= directEndpointTolerancePx) {
                    isDraggingEnd = true
                    isDraggingHandleOffset = false
                    dragOffsetX = 0f
                    dragOffsetY = 0f
                    lockedCaliperSide = geo.sideSign
                } else if (isTouchInsideCaliperBand(touchX, touchY, sP1.x, sP1.y, sP2.x, sP2.y, geo)) {
                    // Priority 4: caliper corridor drag translates entire caliper
                    if (!isAxisLocked) {
                        isDraggingLineBody = true
                        lastTouchX = touchX
                        lastTouchY = touchY
                        lockedCaliperSide = geo.sideSign
                    }
                } else {
                    val p = toStoredPoint(touchX, touchY)
                    startX = p.x
                    startY = p.y
                    currentX = p.x
                    currentY = p.y
                    isDraggingEnd = true
                    isDraggingHandleOffset = false
                    dragOffsetX = 0f
                    dragOffsetY = 0f
                    lockedCaliperSide = null
                    isLineDrawn = false
                }
            } else {
                val p = toStoredPoint(touchX, touchY)
                startX = p.x
                startY = p.y
                currentX = p.x
                currentY = p.y
                isDraggingEnd = true
                isDraggingHandleOffset = false
                dragOffsetX = 0f
                dragOffsetY = 0f
                lockedCaliperSide = null
                isLineDrawn = false
            }
        } else if (currentMode == MeasurementMode.CIRCLE) {
            if (isCircleDrawn) {
                val sCenter = toScreenPoint(startX, startY)
                val sRadius = if (isImageSpace) circleRadius * effectiveImageScale() else circleRadius
                val distCenter = hypot(touchX - sCenter.x, touchY - sCenter.y)

                val angle = Math.PI / 4
                val handleX = sCenter.x + sRadius * cos(angle).toFloat()
                val handleY = sCenter.y + sRadius * sin(angle).toFloat()
                val distHandle = hypot(touchX - handleX, touchY - handleY)

                val tolerance = touchTolerancePx

                if (distHandle <= tolerance) {
                    isDraggingRadius = true
                } else if (distCenter <= sRadius + tolerance) {
                    isDraggingCenter = true
                    lastTouchX = touchX
                    lastTouchY = touchY
                } else {
                    val p = toStoredPoint(touchX, touchY)
                    startX = p.x
                    startY = p.y
                    circleRadius = 0f
                    isDraggingRadius = true
                    isCircleDrawn = false
                }
            } else {
                val p = toStoredPoint(touchX, touchY)
                startX = p.x
                startY = p.y
                circleRadius = 0f
                isDraggingRadius = true
                isCircleDrawn = false
            }
        } else if (currentMode == MeasurementMode.MASK_ERASER) {
            currentX = touchX
            currentY = touchY
            if (currentMaskState == MaskState.DEFINING_RECT) {
                rectStartPoint.set(touchX, touchY)
                rectEndPoint.set(touchX, touchY)
            } else if (currentMaskState == MaskState.ERASING) {
                eraserPaint.strokeWidth = eraserRadius * 2
                eraserPath.reset()
                updatePositions(touchX, touchY)
                eraserPath.moveTo(eraserPosition.x, eraserPosition.y)
            }
        }

        invalidate()
    }

    fun updateSinglePointerGesture(touchX: Float, touchY: Float) {
        if (!isDrawing) return
        if (currentMode == MeasurementMode.LINE || currentMode == MeasurementMode.CALIBRATE) {
            if (isDraggingStart) {
                val targetScreenX = touchX + dragOffsetX
                val targetScreenY = touchY + dragOffsetY
                val targetStored = toStoredPoint(targetScreenX, targetScreenY)
                if (isShiftModifierActive) {
                    val anchorScreen = toScreenPoint(currentX, currentY)
                    val snappedScreen = calculateSnappedEndPoint(
                        start = anchorScreen,
                        current = Offset(targetScreenX, targetScreenY)
                    )
                    val snappedStored = toStoredPoint(snappedScreen.x, snappedScreen.y)
                    startX = snappedStored.x
                    startY = snappedStored.y
                } else {
                    startX = targetStored.x
                    startY = targetStored.y
                }
            } else if (isDraggingEnd) {
                val targetScreenX = touchX + dragOffsetX
                val targetScreenY = touchY + dragOffsetY
                val targetStored = toStoredPoint(targetScreenX, targetScreenY)
                if (isShiftModifierActive) {
                    val anchorScreen = toScreenPoint(startX, startY)
                    val snappedScreen = calculateSnappedEndPoint(
                        start = anchorScreen,
                        current = Offset(targetScreenX, targetScreenY)
                    )
                    val snappedStored = toStoredPoint(snappedScreen.x, snappedScreen.y)
                    currentX = snappedStored.x
                    currentY = snappedStored.y
                } else if (isAxisLocked) {
                    val dx = targetStored.x - startX
                    val dy = targetStored.y - startY
                    val dirX = kotlin.math.cos(lockedAngle.toDouble()).toFloat()
                    val dirY = kotlin.math.sin(lockedAngle.toDouble()).toFloat()
                    val t = dx * dirX + dy * dirY
                    currentX = startX + t * dirX
                    currentY = startY + t * dirY
                } else {
                    currentX = targetStored.x
                    currentY = targetStored.y
                }
            } else if (isDraggingLineBody) {
                val prevStored = toStoredPoint(lastTouchX, lastTouchY)
                val currStored = toStoredPoint(touchX, touchY)
                val dx = currStored.x - prevStored.x
                val dy = currStored.y - prevStored.y
                startX += dx
                startY += dy
                currentX += dx
                currentY += dy
                lastTouchX = touchX
                lastTouchY = touchY
            }
            if (currentMode == MeasurementMode.LINE) {
                val dist = hypot(currentX - startX, currentY - startY)
                onDraftLineChanged?.invoke(Offset(startX, startY), Offset(currentX, currentY), dist)
            }
        } else if (currentMode == MeasurementMode.CIRCLE) {
            if (isDraggingCenter) {
                val prevStored = toStoredPoint(lastTouchX, lastTouchY)
                val currStored = toStoredPoint(touchX, touchY)
                startX += currStored.x - prevStored.x
                startY += currStored.y - prevStored.y
                lastTouchX = touchX
                lastTouchY = touchY
            } else if (isDraggingRadius) {
                val edgeStored = toStoredPoint(touchX, touchY)
                circleRadius = hypot(edgeStored.x - startX, edgeStored.y - startY)
            }
            onDraftCircleChanged?.invoke(Offset(startX, startY), circleRadius)
        } else if (currentMode == MeasurementMode.MASK_ERASER) {
            currentX = touchX
            currentY = touchY
            if (currentMaskState == MaskState.DEFINING_RECT) {
                rectEndPoint.set(touchX, touchY)
            } else if (currentMaskState == MaskState.ERASING) {
                updatePositions(touchX, touchY)
                eraserPath.lineTo(eraserPosition.x, eraserPosition.y)
                maskCanvas?.drawPath(eraserPath, eraserPaint)
                eraserPath.reset()
                eraserPath.moveTo(eraserPosition.x, eraserPosition.y)
            }
        }

        invalidate()
    }

    fun finishSinglePointerGesture(touchX: Float, touchY: Float) {
        if (!isDrawing) return
        if (currentMode == MeasurementMode.LINE || currentMode == MeasurementMode.CALIBRATE) {
            isDraggingStart = false
            isDraggingEnd = false
            isDraggingLineBody = false
            isDraggingHandleOffset = false
            dragOffsetX = 0f
            dragOffsetY = 0f
            lockedCaliperSide = null
            val storedDistance = hypot((currentX - startX).toDouble(), (currentY - startY).toDouble()).toFloat()
            val screenDist = if (isImageSpace) storedDistance * effectiveImageScale() else storedDistance
            isLineDrawn = screenDist > 2f
            if (currentMode == MeasurementMode.CALIBRATE) {
                if (storedDistance > 0f && screenDist > 2f) {
                    onCalibrationLineDrawn?.invoke(storedDistance)
                    onCalibrationLineCoords?.invoke(startX, startY, currentX, currentY)
                }
            } else if (screenDist > 2f) {
                val s = Offset(startX, startY)
                val e = Offset(currentX, currentY)
                onDraftLineChanged?.invoke(s, e, storedDistance)
                onDraftLineFinished?.invoke(s, e, storedDistance)
            } else {
                hasLine = false
                onDraftLineChanged?.invoke(Offset.Zero, Offset.Zero, 0f)
            }
        } else if (currentMode == MeasurementMode.CIRCLE) {
            isDraggingCenter = false
            isDraggingRadius = false
            val screenRadius = if (isImageSpace) circleRadius * effectiveImageScale() else circleRadius
            isCircleDrawn = screenRadius > 2f
            if (screenRadius > 2f) {
                val c = Offset(startX, startY)
                onDraftCircleChanged?.invoke(c, circleRadius)
                onDraftCircleFinished?.invoke(c, circleRadius)
            } else {
                hasLine = false
                onDraftCircleChanged?.invoke(Offset.Zero, 0f)
            }
        } else if (currentMode == MeasurementMode.MASK_ERASER) {
            currentX = touchX
            currentY = touchY
            if (currentMaskState == MaskState.DEFINING_RECT) {
                rectEndPoint.set(touchX, touchY)
                val left = Math.min(rectStartPoint.x, rectEndPoint.x)
                val top = Math.min(rectStartPoint.y, rectEndPoint.y)
                val right = Math.max(rectStartPoint.x, rectEndPoint.x)
                val bottom = Math.max(rectStartPoint.y, rectEndPoint.y)
                maskBounds.set(left, top, right, bottom)
                maskCanvas?.drawRect(maskBounds, maskPaint)
                currentMaskState = MaskState.ERASING
                calculatePixelArea()
            } else if (currentMaskState == MaskState.ERASING) {
                updatePositions(touchX, touchY)
                eraserPath.lineTo(eraserPosition.x, eraserPosition.y)
                maskCanvas?.drawPath(eraserPath, eraserPaint)
                eraserPath.reset()
                calculatePixelArea()
            }
        }
        isDrawing = false
        preGestureSnapshot = null
        invalidate()
    }

    /**
     * Cleanly cancels an in-progress 1-finger action and restores the pre-gesture caliper/circle
     * snapshot so transitioning into a 2-finger pinch-to-zoom never spawns or shifts measurements.
     */
    fun cancelAndRevertSinglePointerGesture() {
        val snap = preGestureSnapshot
        if (snap != null) {
            hasLine = snap.hasLine
            isLineDrawn = snap.isLineDrawn
            isCircleDrawn = snap.isCircleDrawn
            startX = snap.startX
            startY = snap.startY
            currentX = snap.currentX
            currentY = snap.currentY
            circleRadius = snap.circleRadius
            lockedCaliperSide = snap.lockedCaliperSide
            lockedAngle = snap.lockedAngle
            rectStartPoint.set(snap.rectStartX, snap.rectStartY)
            rectEndPoint.set(snap.rectEndX, snap.rectEndY)
            if (currentMode == MeasurementMode.LINE) {
                val dist = if (hasLine && isLineDrawn) hypot(currentX - startX, currentY - startY) else 0f
                onDraftLineChanged?.invoke(Offset(startX, startY), Offset(currentX, currentY), dist)
            } else if (currentMode == MeasurementMode.CIRCLE) {
                val rad = if (hasLine && isCircleDrawn) circleRadius else 0f
                onDraftCircleChanged?.invoke(Offset(startX, startY), rad)
            }
        }
        isDraggingStart = false
        isDraggingEnd = false
        isDraggingLineBody = false
        isDraggingHandleOffset = false
        dragOffsetX = 0f
        dragOffsetY = 0f
        isDraggingCenter = false
        isDraggingRadius = false
        isDrawing = false
        preGestureSnapshot = null
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (externalGestureHandlingEnabled) {
            return false
        }
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                beginSinglePointerGesture(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                updateSinglePointerGesture(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                finishSinglePointerGesture(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                cancelAndRevertSinglePointerGesture()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun calculatePixelArea() {
        val bitmap = maskBitmap ?: return
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        
        var coloredPixelCount = 0
        for (color in pixels) {
            if (Color.alpha(color) > 0) {
                coloredPixelCount++
            }
        }
        
        val pixelArea: Float
        if (customPixelsPerUnit != null) {
            val imageScaleRatio = getImageScaleRatio()
            val pixelSize = imageScaleRatio / customPixelsPerUnit!!
            pixelArea = pixelSize * pixelSize
        } else {
            val pixelWidthMm = 25.4f / resources.displayMetrics.xdpi
            val pixelHeightMm = 25.4f / resources.displayMetrics.ydpi
            pixelArea = pixelWidthMm * pixelHeightMm
        }
        
        calculatedAreaMm2 = coloredPixelCount * pixelArea
        onMeasurementUpdated?.invoke(null, calculatedAreaMm2)
    }

    private val imageMatrix = android.graphics.Matrix()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())

        backgroundImage?.let { bmp ->
            val viewWidth = width.toFloat()
            val viewHeight = height.toFloat()
            val bmpWidth = bmp.width.toFloat()
            val bmpHeight = bmp.height.toFloat()
            
            val rotatedBmpWidth = if (imageRotation % 180 != 0f) bmpHeight else bmpWidth
            val rotatedBmpHeight = if (imageRotation % 180 != 0f) bmpWidth else bmpHeight
            
            if (rotatedBmpWidth > 0 && rotatedBmpHeight > 0) {
                val baseFit = kotlin.math.min(viewWidth / rotatedBmpWidth, viewHeight / rotatedBmpHeight)
                val effectiveScale = baseFit * zoomState.zoomScale
                
                imageMatrix.reset()
                imageMatrix.postTranslate(-bmpWidth / 2f, -bmpHeight / 2f)
                imageMatrix.postRotate(imageRotation)
                imageMatrix.postScale(effectiveScale, effectiveScale)
                imageMatrix.postTranslate(
                    viewWidth / 2f + zoomState.panOffset.x,
                    viewHeight / 2f + zoomState.panOffset.y
                )
                
                canvas.drawBitmap(bmp, imageMatrix, backgroundPaint)
            }
        }

        if (!hasLine) {
            canvas.restore()
            return
        }

        if (currentMode == MeasurementMode.LINE || currentMode == MeasurementMode.CALIBRATE) {
            val useCalibrateColor = currentMode == MeasurementMode.CALIBRATE
            val accentColor = if (useCalibrateColor) Color.parseColor("#FFC107") else Color.parseColor("#00E676")
            val activeAccent = Color.parseColor("#FF9800")
            val d = densityPx
            val currentLinePaint = if (useCalibrateColor) calibrateLinePaint else linePaint
            val currentDashedPaint = if (useCalibrateColor) calibrateDashedLinePaint else dashedLinePaint
            currentLinePaint.strokeWidth = 2.4f * d
            currentDashedPaint.strokeWidth = 1.6f * d

            // Project stored bitmap coordinates -> zoom-invariant screen coordinates
            val sP1 = toScreenPoint(startX, startY)
            val sP2 = toScreenPoint(currentX, currentY)
            val drawStartX = sP1.x
            val drawStartY = sP1.y
            val drawEndX = sP2.x
            val drawEndY = sP2.y
            val storedDistance = hypot(currentX - startX, currentY - startY)

            val geo = computeCaliperGeometry(drawStartX, drawStartY, drawEndX, drawEndY, lockedCaliperSide)
            val pixelDistance = geo.pixelDistance

            // 1. Parallel caliper jaws: comfortable handle-side stems + short tapered vernier tips at P1–P2
            if (pixelDistance > 1f) {
                caliperTipPath1.reset()
                caliperTipPath1.moveTo(
                    drawStartX + geo.ux * 0.5f * d + geo.px * 1.2f * d,
                    drawStartY + geo.uy * 0.5f * d + geo.py * 1.2f * d
                )
                caliperTipPath1.lineTo(
                    drawStartX - geo.ux * 3.8f * d + geo.px * 1.2f * d,
                    drawStartY - geo.uy * 3.8f * d + geo.py * 1.2f * d
                )
                caliperTipPath1.lineTo(
                    geo.jaw1TopX + geo.ux * 0.25f * d,
                    geo.jaw1TopY + geo.uy * 0.25f * d
                )
                caliperTipPath1.close()

                caliperTipPath2.reset()
                caliperTipPath2.moveTo(
                    drawEndX - geo.ux * 0.5f * d + geo.px * 1.2f * d,
                    drawEndY - geo.uy * 0.5f * d + geo.py * 1.2f * d
                )
                caliperTipPath2.lineTo(
                    drawEndX + geo.ux * 3.8f * d + geo.px * 1.2f * d,
                    drawEndY + geo.uy * 3.8f * d + geo.py * 1.2f * d
                )
                caliperTipPath2.lineTo(
                    geo.jaw2TopX - geo.ux * 0.25f * d,
                    geo.jaw2TopY - geo.uy * 0.25f * d
                )
                caliperTipPath2.close()

                // Dark halo behind jaw stems & tapered tips for crisp contrast on bright or dark micrographs
                caliperHaloPaint.strokeWidth = 3.6f * d
                canvas.drawLine(drawStartX, drawStartY, geo.jaw1BottomX, geo.jaw1BottomY, caliperHaloPaint)
                canvas.drawLine(drawEndX, drawEndY, geo.jaw2BottomX, geo.jaw2BottomY, caliperHaloPaint)
                caliperHaloPaint.strokeWidth = 2.2f * d
                canvas.drawPath(caliperTipPath1, caliperHaloPaint)
                canvas.drawPath(caliperTipPath2, caliperHaloPaint)

                // Crisp caliper jaw stems + tapered vernier tips
                val jawStrokeWidth = 1.8f * d
                caliperHandleRingPaint.color = accentColor
                caliperHandleRingPaint.strokeWidth = jawStrokeWidth
                canvas.drawLine(drawStartX, drawStartY, geo.jaw1BottomX, geo.jaw1BottomY, caliperHandleRingPaint)
                canvas.drawLine(drawEndX, drawEndY, geo.jaw2BottomX, geo.jaw2BottomY, caliperHandleRingPaint)

                caliperTipFillPaint.color = accentColor
                canvas.drawPath(caliperTipPath1, caliperTipFillPaint)
                canvas.drawPath(caliperTipPath2, caliperTipFillPaint)

                // Slightly brighter stem connecting P1->Handle1 and P2->Handle2
                if (isDraggingStart) {
                    caliperHandleRingPaint.color = activeAccent
                    caliperHandleRingPaint.strokeWidth = 2.4f * d
                    canvas.drawLine(drawStartX, drawStartY, geo.handle1X, geo.handle1Y, caliperHandleRingPaint)
                }
                if (isDraggingEnd) {
                    caliperHandleRingPaint.color = activeAccent
                    caliperHandleRingPaint.strokeWidth = 2.4f * d
                    canvas.drawLine(drawEndX, drawEndY, geo.handle2X, geo.handle2Y, caliperHandleRingPaint)
                }

                // 2. Offset bridge/rail connecting the two thumb-grip handles (drag rail to translate whole caliper)
                caliperHaloPaint.strokeWidth = 3.2f * d
                canvas.drawLine(geo.handle1X, geo.handle1Y, geo.handle2X, geo.handle2Y, caliperHaloPaint)
                caliperBridgePaint.strokeWidth = 1.5f * d
                caliperBridgePaint.color = if (isDraggingLineBody) activeAccent else Color.parseColor("#B3FFFFFF")
                canvas.drawLine(geo.handle1X, geo.handle1Y, geo.handle2X, geo.handle2Y, caliperBridgePaint)

                // Subtle center grip pill on the bridge rail when wide enough
                if (pixelDistance >= 72f * d) {
                    val railMidX = (geo.handle1X + geo.handle2X) * 0.5f
                    val railMidY = (geo.handle1Y + geo.handle2Y) * 0.5f
                    val angleDeg = Math.toDegrees(kotlin.math.atan2(geo.uy.toDouble(), geo.ux.toDouble())).toFloat()
                    val halfW = 12f * d
                    val halfH = 3.5f * d
                    canvas.save()
                    canvas.translate(railMidX, railMidY)
                    canvas.rotate(angleDeg)
                    tempRectF.set(-halfW, -halfH, halfW, halfH)
                    canvas.drawRoundRect(tempRectF, halfH, halfH, caliperGripPillPaint)
                    caliperGripPillBorderPaint.strokeWidth = 1f * d
                    caliperGripPillBorderPaint.color = if (isDraggingLineBody) activeAccent else Color.parseColor("#CCFFFFFF")
                    canvas.drawRoundRect(tempRectF, halfH, halfH, caliperGripPillBorderPaint)
                    canvas.restore()
                }
            }

            // 3. Main measurement line straight across the nanoparticle + crisp perpendicular end ticks
            caliperHaloPaint.strokeWidth = 4.4f * d
            canvas.drawLine(drawStartX, drawStartY, drawEndX, drawEndY, caliperHaloPaint)
            canvas.drawLine(drawStartX, drawStartY, drawEndX, drawEndY, currentLinePaint)

            if (pixelDistance > 1f) {
                val tickHalf = 6f * d
                caliperHaloPaint.strokeWidth = 4f * d
                canvas.drawLine(
                    drawStartX - geo.px * tickHalf, drawStartY - geo.py * tickHalf,
                    drawStartX + geo.px * tickHalf, drawStartY + geo.py * tickHalf,
                    caliperHaloPaint
                )
                canvas.drawLine(
                    drawEndX - geo.px * tickHalf, drawEndY - geo.py * tickHalf,
                    drawEndX + geo.px * tickHalf, drawEndY + geo.py * tickHalf,
                    caliperHaloPaint
                )
                canvas.drawLine(
                    drawStartX - geo.px * tickHalf, drawStartY - geo.py * tickHalf,
                    drawStartX + geo.px * tickHalf, drawStartY + geo.py * tickHalf,
                    currentLinePaint
                )
                canvas.drawLine(
                    drawEndX - geo.px * tickHalf, drawEndY - geo.py * tickHalf,
                    drawEndX + geo.px * tickHalf, drawEndY + geo.py * tickHalf,
                    currentLinePaint
                )
            }

            // Tiny precision anchor dots right on P1 and P2 so the particle edge stays unobstructed
            anchorDotPaint.color = Color.WHITE
            canvas.drawCircle(drawStartX, drawStartY, 3.2f * d, anchorDotPaint)
            canvas.drawCircle(drawEndX, drawEndY, 3.2f * d, anchorDotPaint)
            anchorDotPaint.color = accentColor
            canvas.drawCircle(drawStartX, drawStartY, 2f * d, anchorDotPaint)
            canvas.drawCircle(drawEndX, drawEndY, 2f * d, anchorDotPaint)

            // 4. Offset caliper thumb-grip handles (drag along the side lines without covering the particle)
            if (pixelDistance > 1f) {
                val handleRadius = 13.5f * d
                val haloRadius = 15.5f * d
                val activeGlowRadius = 22f * d
                val angleDeg = Math.toDegrees(kotlin.math.atan2(geo.uy.toDouble(), geo.ux.toDouble())).toFloat()

                fun drawCaliperHandle(hx: Float, hy: Float, isActive: Boolean, showLock: Boolean) {
                    if (isActive) {
                        canvas.drawCircle(hx, hy, activeGlowRadius, highlightPaint)
                    }
                    if (showLock) {
                        anchorRingPaint.strokeWidth = 3f * d
                        canvas.drawCircle(hx, hy, handleRadius + 4.5f * d, anchorRingPaint)
                    }
                    if (isShiftModifierActive) {
                        shiftRingPaint.strokeWidth = 2.5f * d
                        canvas.drawCircle(hx, hy, handleRadius + 3f * d, shiftRingPaint)
                    }
                    // Subtle dark shadow halo
                    canvas.drawCircle(hx, hy, haloRadius, caliperHaloPaint.apply { strokeWidth = 2.5f * d })
                    // Handle body
                    canvas.drawCircle(
                        hx, hy, handleRadius,
                        if (isActive) caliperHandleActiveFillPaint else caliperHandleFillPaint
                    )
                    // Outer accent ring
                    caliperHandleRingPaint.color = if (isActive) Color.WHITE else accentColor
                    caliperHandleRingPaint.strokeWidth = 2.4f * d
                    canvas.drawCircle(hx, hy, handleRadius, caliperHandleRingPaint)
                    // Parallel Vernier grip ticks rotated to match the measurement axis
                    canvas.save()
                    canvas.translate(hx, hy)
                    canvas.rotate(angleDeg)
                    caliperHandleGlyphPaint.strokeWidth = 1.6f * d
                    val tickOffset = 2.6f * d
                    val tickLen = 5f * d
                    canvas.drawLine(-tickOffset, -tickLen, -tickOffset, tickLen, caliperHandleGlyphPaint)
                    canvas.drawLine(tickOffset, -tickLen, tickOffset, tickLen, caliperHandleGlyphPaint)
                    canvas.restore()
                }

                drawCaliperHandle(geo.handle1X, geo.handle1Y, isDraggingStart, isAxisLocked)
                drawCaliperHandle(geo.handle2X, geo.handle2Y, isDraggingEnd, false)
            }

            if (currentMode == MeasurementMode.LINE) {
                val isImageLoaded = backgroundImage != null
                val xdpi = resources.displayMetrics.xdpi
                fun pxToMm(px: Float): Float = (px / xdpi) * 25.4f

                if (isImageLoaded) {
                    val lengthInUnit = storedDistanceToUnit(storedDistance)
                    onMeasurementUpdated?.invoke(lengthInUnit, null)
                } else {
                    val mm = pxToMm(pixelDistance)
                    onMeasurementUpdated?.invoke(mm, null)
                }
            } else if (currentMode == MeasurementMode.CALIBRATE) {
                if (storedDistance > 0f) {
                    onCalibrationLineDrawn?.invoke(storedDistance)
                    onCalibrationLineCoords?.invoke(startX, startY, currentX, currentY)
                }
            }
        } else if (currentMode == MeasurementMode.CIRCLE) {
            val d = densityPx
            val sCenter = toScreenPoint(startX, startY)
            val drawCenterX = sCenter.x
            val drawCenterY = sCenter.y
            val drawRadius = if (isImageSpace) circleRadius * effectiveImageScale() else circleRadius

            // Draw high-contrast hollow circle with subtle dark halo
            caliperHaloPaint.strokeWidth = 4f * d
            canvas.drawCircle(drawCenterX, drawCenterY, drawRadius, caliperHaloPaint)
            circlePaint.strokeWidth = 2.4f * d
            canvas.drawCircle(drawCenterX, drawCenterY, drawRadius, circlePaint)

            val angle = Math.PI / 4
            val handleX = drawCenterX + drawRadius * cos(angle).toFloat()
            val handleY = drawCenterY + drawRadius * sin(angle).toFloat()

            // Draw dashed radius line
            dashedLinePaint.strokeWidth = 1.6f * d
            canvas.drawLine(drawCenterX, drawCenterY, handleX, handleY, dashedLinePaint)

            // Subtle center dot and crisp resize knob so the nanoparticle remains visible
            if (isDraggingCenter) canvas.drawCircle(drawCenterX, drawCenterY, 18f * d, highlightPaint)
            if (isDraggingRadius) canvas.drawCircle(handleX, handleY, 20f * d, highlightPaint)

            anchorDotPaint.color = Color.WHITE
            canvas.drawCircle(drawCenterX, drawCenterY, 4.5f * d, anchorDotPaint)
            anchorDotPaint.color = if (isDraggingCenter) Color.parseColor("#FF9800") else Color.parseColor("#00E676")
            canvas.drawCircle(drawCenterX, drawCenterY, 3f * d, anchorDotPaint)

            val knobRadius = 11f * d
            canvas.drawCircle(
                handleX, handleY, knobRadius,
                if (isDraggingRadius) caliperHandleActiveFillPaint else caliperHandleFillPaint
            )
            caliperHandleRingPaint.color = if (isDraggingRadius) Color.WHITE else Color.parseColor("#00E676")
            caliperHandleRingPaint.strokeWidth = 2.2f * d
            canvas.drawCircle(handleX, handleY, knobRadius, caliperHandleRingPaint)

            val isImageLoaded = backgroundImage != null
            val xdpi = resources.displayMetrics.xdpi
            fun pxToMm(px: Float): Float = (px / xdpi) * 25.4f

            if (isImageLoaded) {
                val radiusUnit = storedDistanceToUnit(circleRadius)
                val areaUnit2 = (Math.PI * radiusUnit * radiusUnit).toFloat()
                onMeasurementUpdated?.invoke(null, areaUnit2)
            } else {
                val radiusMm = pxToMm(drawRadius)
                val areaMm2 = (Math.PI * radiusMm * radiusMm).toFloat()
                onMeasurementUpdated?.invoke(null, areaMm2)
            }
        } else if (currentMode == MeasurementMode.MASK_ERASER) {
            maskBitmap?.let {
                canvas.drawBitmap(it, 0f, 0f, null)
            }
            
            if (currentMaskState == MaskState.DEFINING_RECT) {
                if (isDrawing) {
                    val left = Math.min(rectStartPoint.x, currentX)
                    val top = Math.min(rectStartPoint.y, currentY)
                    val right = Math.max(rectStartPoint.x, currentX)
                    val bottom = Math.max(rectStartPoint.y, currentY)
                    
                    // Draw a preview rectangle outline
                    val strokePaint = Paint(linePaint).apply {
                        color = Color.parseColor("#4CAF50")
                    }
                    canvas.drawRect(left, top, right, bottom, strokePaint)
                }
            } else if (currentMaskState == MaskState.ERASING) {
                if (isDrawing) {
                    val eraserX = eraserPosition.x
                    val eraserY = eraserPosition.y
                    
                    // 1. Draw the handle
                    canvas.drawCircle(handlePosition.x, handlePosition.y, 25f, markerPaint)
                    canvas.drawCircle(handlePosition.x, handlePosition.y, 25f, linePaint)
                    
                    // 2. Draw connector & eraser preview
                    canvas.drawLine(handlePosition.x, handlePosition.y, eraserX, eraserY, dashedLinePaint)
                    canvas.drawCircle(eraserX, eraserY, eraserRadius, eraserIndicatorPaint)
                }
            }
            
            if (currentMaskState == MaskState.ERASING) {
                val textLine = String.format("Area: %.1f %s²", calculatedAreaMm2, measurementUnit)
                
                val fontMetrics = textPaint.fontMetrics
                val textHeight = fontMetrics.bottom - fontMetrics.top
                val textWidth = textPaint.measureText(textLine)
                
                val paddingX = 40f
                val paddingY = 25f
                
                val midX = width / 2f
                val midY = 150f
                
                val bgLeft = midX - textWidth / 2 - paddingX
                val bgRight = midX + textWidth / 2 + paddingX
                val bgTop = midY - textHeight / 2 - paddingY
                val bgBottom = midY + textHeight / 2 + paddingY
                
                canvas.drawRoundRect(bgLeft, bgTop, bgRight, bgBottom, 20f, 20f, textBgPaint)
                
                val textBaselineY = midY - (fontMetrics.descent + fontMetrics.ascent) / 2
                canvas.drawText(textLine, midX, textBaselineY, textPaint)
            }
        }
        canvas.restore()
    }
}
