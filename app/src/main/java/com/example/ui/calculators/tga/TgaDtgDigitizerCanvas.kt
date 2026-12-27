package com.example.ui.calculators.tga

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

internal const val TGA_MIN_ZOOM = 1f
internal const val TGA_MAX_ZOOM = 6f

private val CrosshairAmber = Color(0xFFFF9800)
private val CrosshairAmberDark = Color(0xFFE65100)
private val TraceCyan = Color(0xFF00ACC1)
private val TraceCyanBright = Color(0xFF00E5FF)
private val CurveTealFill = Color(0x1C00ACC1)
private val NodeSelectedAccent = Color(0xFF5E35B1)

private enum class TgaDragTarget {
    NONE,
    PAN_CANVAS,
    PIN_ORIGIN,
    PIN_X_MAX,
    PIN_Y_MAX,
    TRACE_STROKE,
    CONTROL_NODE,
    ADJUST_BG_OR_TAP
}

@Stable
class TgaDtgViewportState {
    var zoomScale by mutableFloatStateOf(TGA_MIN_ZOOM)
        private set
    var panOffset by mutableStateOf(Offset.Zero)
        private set

    fun updateTransform(newScale: Float, newPan: Offset) {
        zoomScale = newScale.coerceIn(TGA_MIN_ZOOM, TGA_MAX_ZOOM)
        panOffset = if (zoomScale <= 1.001f) Offset.Zero else newPan
    }

    fun stepZoom(factor: Float) {
        val target = (zoomScale * factor).coerceIn(TGA_MIN_ZOOM, TGA_MAX_ZOOM)
        val ratio = if (zoomScale > 0f) target / zoomScale else 1f
        zoomScale = target
        panOffset = if (target <= 1.001f) Offset.Zero else panOffset * ratio
    }

    fun reset() {
        zoomScale = TGA_MIN_ZOOM
        panOffset = Offset.Zero
    }
}

@Composable
fun rememberTgaDtgViewportState(): TgaDtgViewportState = remember { TgaDtgViewportState() }

/**
 * Precision 2D TGA Digitizer Canvas — matching UV-Vis Analyzer's exact Trace & Adjust experience:
 * - Simultaneous 2-finger pinch-to-zoom (1×–6×, centroid-anchored) & pan across ALL modes.
 * - Calibrate mode: 3 linked draggable orange/amber crosshair pins with inverse-scale hairlines.
 * - Trace mode: 1-finger continuous freehand drawing with smooth bright cyan preview stroke and
 *   ZERO cluttering node dots; auto-simplifies via slope-weighted RDP into ~12–28 nodes on lift.
 * - Adjust mode: Fritsch–Carlson monotone cubic Hermite spline (zero overshoot on flat plateaus)
 *   with crisp inverse-scaled hollow circular node handles, live bending + dashed guides + 96.dp
 *   2.5× Magnifier Loupe in opposite upper corner, and tap-on-curve node insertion.
 */
@Composable
fun TgaDtgDigitizerCanvas(
    bitmap: Bitmap?,
    points: List<TgaDtgPoint>,
    activeTraceStroke: List<TgaDtgNormPoint>,
    sourceMode: TgaDtgSourceMode,
    calibration: TgaDtgCalibration2D,
    yUnit: TgaDtgYUnit,
    initialMassMg: Double,
    mode: TgaDtgDigitizerMode,
    selectedCorner: TgaDtgCalCorner?,
    selectedPointId: String?,
    isZoomPanLocked: Boolean,
    viewportState: TgaDtgViewportState,
    onDragStartCheckpoint: () -> Unit,
    onSelectCorner: (TgaDtgCalCorner?) -> Unit,
    onMoveCorner: (TgaDtgCalCorner, TgaDtgNormPoint) -> Unit,
    onStartTrace: (TgaDtgNormPoint) -> Unit,
    onAppendTrace: (TgaDtgNormPoint) -> Unit,
    onFinishTrace: () -> Unit,
    onCancelTrace: () -> Unit,
    onMovePointToNorm: (String, TgaDtgNormPoint) -> Unit,
    onSelectPoint: (String?) -> Unit,
    onInsertNodeOnCurve: (TgaDtgNormPoint) -> Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val basePinHitRadiusPx = with(density) { 26.dp.toPx() }
    val baseNodeHitRadiusPx = with(density) { 22.dp.toPx() }
    val minHitRadiusPx = with(density) { 16.dp.toPx() }
    val tapSlopPx = with(density) { 9.dp.toPx() }

    var activelyDraggingPointId by remember { mutableStateOf<String?>(null) }
    var activelyDraggingCorner by remember { mutableStateOf<TgaDtgCalCorner?>(null) }
    var activeFingerPosPx by remember { mutableStateOf<Offset?>(null) }

    val safeBitmap = if (sourceMode == TgaDtgSourceMode.PHOTO) bitmap?.takeUnless { it.isRecycled } else null
    val imageBitmap = remember(safeBitmap) { safeBitmap?.asImageBitmap() }

    // Precompute sorted control nodes in normalized space and their smooth monotone cubic spline
    val sortedPoints = remember(points) { points.sortedBy { it.temperatureC } }
    val controlNorms = remember(sortedPoints, calibration, yUnit, initialMassMg, sourceMode) {
        sortedPoints.map { pt -> resolvePointNorm(pt, calibration, yUnit, initialMassMg, sourceMode) }
    }
    val splineNorms = remember(controlNorms) {
        when {
            controlNorms.size < 2 -> emptyList()
            controlNorms.size > 220 -> controlNorms
            else -> {
                val samplesPerSeg = if (controlNorms.size <= 48) 18 else 6
                TgaSplineEngine.evaluateMonotoneCubicSpline(controlNorms, samplesPerSegment = samplesPerSeg)
            }
        }
    }

    val curMode by rememberUpdatedState(mode)
    val curCal by rememberUpdatedState(calibration)
    val curPoints by rememberUpdatedState(sortedPoints)
    val curYUnit by rememberUpdatedState(yUnit)
    val curMassMg by rememberUpdatedState(initialMassMg)
    val curLocked by rememberUpdatedState(isZoomPanLocked)
    val curSourceMode by rememberUpdatedState(sourceMode)
    val curOnCheckpoint by rememberUpdatedState(onDragStartCheckpoint)
    val curOnSelectCorner by rememberUpdatedState(onSelectCorner)
    val curOnMoveCorner by rememberUpdatedState(onMoveCorner)
    val curOnStartTrace by rememberUpdatedState(onStartTrace)
    val curOnAppendTrace by rememberUpdatedState(onAppendTrace)
    val curOnFinishTrace by rememberUpdatedState(onFinishTrace)
    val curOnCancelTrace by rememberUpdatedState(onCancelTrace)
    val curOnMovePoint by rememberUpdatedState(onMovePointToNorm)
    val curOnSelectPoint by rememberUpdatedState(onSelectPoint)
    val curOnInsertNode by rememberUpdatedState(onInsertNodeOnCurve)

    val cornerTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 10.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val loupeBadgePaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val axisTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(51, 65, 85)
            textSize = with(density) { 9.sp.toPx() }
            textAlign = Paint.Align.CENTER
        }
    }
    val axisYTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(51, 65, 85)
            textSize = with(density) { 8.5.sp.toPx() }
            textAlign = Paint.Align.RIGHT
        }
    }
    val pillOrange = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(230, 230, 81, 0)
            style = Paint.Style.FILL
        }
    }
    val pillOrangeSelected = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(245, 191, 54, 12)
            style = Paint.Style.FILL
        }
    }
    val loupeBadgeBg = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(220, 25, 25, 32)
            style = Paint.Style.FILL
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .clipToBounds()
            .testTag("tga_digitizer_canvas_container")
    ) {
        val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val frame = remember(safeBitmap, canvasW, canvasH) {
            if (safeBitmap != null && safeBitmap.width > 0 && safeBitmap.height > 0) {
                val scale = min(canvasW / safeBitmap.width, canvasH / safeBitmap.height)
                val bw = safeBitmap.width * scale
                val bh = safeBitmap.height * scale
                floatArrayOf((canvasW - bw) / 2f, (canvasH - bh) / 2f, bw, bh)
            } else {
                val aspect = 1200f / 720f
                val bw = min(canvasW, canvasH * aspect)
                val bh = bw / aspect
                floatArrayOf((canvasW - bw) / 2f, (canvasH - bh) / 2f, bw, bh)
            }
        }
        val baseLeft = frame[0]
        val baseTop = frame[1]
        val baseWidth = frame[2]
        val baseHeight = frame[3]
        val center = Offset(canvasW / 2f, canvasH / 2f)

        fun clampPan(offset: Offset, scale: Float): Offset {
            if (scale <= 1.001f) return Offset.Zero
            val maxX = ((baseWidth * scale - canvasW) / 2f).coerceAtLeast(0f) + canvasW * 0.25f
            val maxY = ((baseHeight * scale - canvasH) / 2f).coerceAtLeast(0f) + canvasH * 0.25f
            return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
        }

        val zoomScale = viewportState.zoomScale
        val panOffset = clampPan(viewportState.panOffset, zoomScale)

        fun normToScreen(p: TgaDtgNormPoint): Offset {
            val cx = baseLeft + p.u * baseWidth
            val cy = baseTop + p.v * baseHeight
            return Offset(
                center.x + (cx - center.x) * zoomScale + panOffset.x,
                center.y + (cy - center.y) * zoomScale + panOffset.y
            )
        }

        fun normToScreenLive(p: TgaDtgNormPoint): Offset {
            val z = viewportState.zoomScale
            val pOff = clampPan(viewportState.panOffset, z)
            val cx = baseLeft + p.u * baseWidth
            val cy = baseTop + p.v * baseHeight
            return Offset(
                center.x + (cx - center.x) * z + pOff.x,
                center.y + (cy - center.y) * z + pOff.y
            )
        }

        fun screenToNorm(screenPos: Offset): TgaDtgNormPoint {
            val z = viewportState.zoomScale
            val pOff = clampPan(viewportState.panOffset, z)
            val cx = center.x + (screenPos.x - center.x - pOff.x) / z
            val cy = center.y + (screenPos.y - center.y - pOff.y) / z
            val u = ((cx - baseLeft) / baseWidth).coerceIn(0f, 1f)
            val v = ((cy - baseTop) / baseHeight).coerceIn(0f, 1f)
            return TgaDtgNormPoint(u, v)
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("tga_digitizer_canvas")
                .pointerInput(baseLeft, baseTop, baseWidth, baseHeight, sourceMode) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val modeNow = curMode
                        val cal = curCal
                        val pointsNow = curPoints
                        val unitNow = curYUnit
                        val massNow = curMassMg
                        val srcNow = curSourceMode
                        val zNow = viewportState.zoomScale

                        // Inverse-scaled hit radii so closely spaced zoomed nodes stay sharply selectable
                        val nodeHitPx = (baseNodeHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)
                        val pinHitPx = (basePinHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)

                        var target = TgaDragTarget.NONE
                        var draggedPointId: String? = null
                        var nodeDragOffsetPx = Offset.Zero
                        var isMultiTouch = false
                        var movedBeyondSlop = false
                        var checkpointRecorded = false
                        val startPos = down.position

                        fun ensureCheckpoint() {
                            if (!checkpointRecorded) {
                                checkpointRecorded = true
                                curOnCheckpoint()
                            }
                        }

                        when (modeNow) {
                            TgaDtgDigitizerMode.CALIBRATE -> {
                                val dO = (normToScreenLive(cal.origin) - down.position).getDistance()
                                val dX = (normToScreenLive(cal.xMax) - down.position).getDistance()
                                val dY = (normToScreenLive(cal.yMax) - down.position).getDistance()
                                val nearest = min(dO, min(dX, dY))
                                if (nearest <= pinHitPx) {
                                    activeFingerPosPx = down.position
                                    target = when (nearest) {
                                        dO -> {
                                            curOnSelectCorner(TgaDtgCalCorner.ORIGIN)
                                            activelyDraggingCorner = TgaDtgCalCorner.ORIGIN
                                            TgaDragTarget.PIN_ORIGIN
                                        }
                                        dX -> {
                                            curOnSelectCorner(TgaDtgCalCorner.X_MAX)
                                            activelyDraggingCorner = TgaDtgCalCorner.X_MAX
                                            TgaDragTarget.PIN_X_MAX
                                        }
                                        else -> {
                                            curOnSelectCorner(TgaDtgCalCorner.Y_MAX)
                                            activelyDraggingCorner = TgaDtgCalCorner.Y_MAX
                                            TgaDragTarget.PIN_Y_MAX
                                        }
                                    }
                                } else if (!curLocked && zNow > 1.02f) {
                                    target = TgaDragTarget.PAN_CANVAS
                                }
                            }

                            TgaDtgDigitizerMode.TRACE_CURVE -> {
                                // Match UV-Vis Analyzer: 1-finger drag continuously traces freehand stroke
                                target = TgaDragTarget.TRACE_STROKE
                                curOnStartTrace(screenToNorm(down.position))
                            }

                            TgaDtgDigitizerMode.ADJUST -> {
                                val hitPt = pointsNow.minByOrNull { pt ->
                                    (normToScreenLive(resolvePointNorm(pt, cal, unitNow, massNow, srcNow)) - down.position).getDistance()
                                }
                                val hitDist = hitPt?.let { pt ->
                                    (normToScreenLive(resolvePointNorm(pt, cal, unitNow, massNow, srcNow)) - down.position).getDistance()
                                } ?: Float.MAX_VALUE

                                if (hitPt != null && hitDist <= nodeHitPx) {
                                    val ptScreen = normToScreenLive(resolvePointNorm(hitPt, cal, unitNow, massNow, srcNow))
                                    draggedPointId = hitPt.id
                                    // Preserve finger offset so the node never jumps beneath the finger
                                    nodeDragOffsetPx = ptScreen - down.position
                                    activelyDraggingPointId = hitPt.id
                                    activeFingerPosPx = down.position
                                    curOnSelectPoint(hitPt.id)
                                    target = TgaDragTarget.CONTROL_NODE
                                } else {
                                    target = TgaDragTarget.ADJUST_BG_OR_TAP
                                }
                            }
                        }

                        var wasTracing = target == TgaDragTarget.TRACE_STROKE

                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }

                            if (pressed.size >= 2) {
                                // Simultaneous 2-finger pinch-to-zoom & pan ALWAYS active across all modes
                                if (wasTracing) {
                                    curOnCancelTrace()
                                    wasTracing = false
                                }
                                activelyDraggingPointId = null
                                activelyDraggingCorner = null
                                activeFingerPosPx = null
                                draggedPointId = null
                                isMultiTouch = true
                                target = TgaDragTarget.NONE

                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val oldScale = viewportState.zoomScale
                                val oldPan = clampPan(viewportState.panOffset, oldScale)
                                val newScale = (oldScale * zoomChange).coerceIn(TGA_MIN_ZOOM, TGA_MAX_ZOOM)
                                val ratio = newScale / oldScale
                                val nextPan = if (centroid != Offset.Unspecified) {
                                    val d = centroid - center
                                    Offset(
                                        oldPan.x * ratio + d.x * (1f - ratio) + panChange.x,
                                        oldPan.y * ratio + d.y * (1f - ratio) + panChange.y
                                    )
                                } else oldPan + panChange
                                viewportState.updateTransform(newScale, clampPan(nextPan, newScale))
                                event.changes.forEach { it.consume() }
                            } else if (!isMultiTouch && pressed.size == 1) {
                                val change = pressed.first()
                                val delta = change.positionChange()
                                if ((change.position - startPos).getDistance() > tapSlopPx) {
                                    movedBeyondSlop = true
                                }

                                when (target) {
                                    TgaDragTarget.PIN_ORIGIN -> {
                                        if (movedBeyondSlop) ensureCheckpoint()
                                        activeFingerPosPx = change.position
                                        curOnMoveCorner(TgaDtgCalCorner.ORIGIN, screenToNorm(change.position))
                                        change.consume()
                                    }
                                    TgaDragTarget.PIN_X_MAX -> {
                                        if (movedBeyondSlop) ensureCheckpoint()
                                        activeFingerPosPx = change.position
                                        curOnMoveCorner(TgaDtgCalCorner.X_MAX, screenToNorm(change.position))
                                        change.consume()
                                    }
                                    TgaDragTarget.PIN_Y_MAX -> {
                                        if (movedBeyondSlop) ensureCheckpoint()
                                        activeFingerPosPx = change.position
                                        curOnMoveCorner(TgaDtgCalCorner.Y_MAX, screenToNorm(change.position))
                                        change.consume()
                                    }
                                    TgaDragTarget.TRACE_STROKE -> {
                                        curOnAppendTrace(screenToNorm(change.position))
                                        change.consume()
                                    }
                                    TgaDragTarget.CONTROL_NODE -> {
                                        if (movedBeyondSlop) ensureCheckpoint()
                                        activeFingerPosPx = change.position
                                        draggedPointId?.let { id ->
                                            curOnMovePoint(id, screenToNorm(change.position + nodeDragOffsetPx))
                                        }
                                        change.consume()
                                    }
                                    TgaDragTarget.ADJUST_BG_OR_TAP,
                                    TgaDragTarget.PAN_CANVAS -> {
                                        val z = viewportState.zoomScale
                                        if (movedBeyondSlop && !curLocked && z > 1.02f && delta != Offset.Zero) {
                                            viewportState.updateTransform(
                                                z,
                                                clampPan(clampPan(viewportState.panOffset, z) + delta, z)
                                            )
                                            change.consume()
                                        }
                                    }
                                    TgaDragTarget.NONE -> Unit
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        // Finger lift finalization
                        if (!isMultiTouch) {
                            if (wasTracing) {
                                curOnFinishTrace()
                            } else if (target == TgaDragTarget.ADJUST_BG_OR_TAP && !movedBeyondSlop) {
                                val tapNorm = screenToNorm(startPos)
                                val inserted = curOnInsertNode(tapNorm)
                                if (!inserted) {
                                    curOnSelectPoint(null)
                                }
                            }
                        }

                        activelyDraggingPointId = null
                        activelyDraggingCorner = null
                        activeFingerPosPx = null
                    }
                }
        ) {
            // Inverse-scale visual factor so zooming 4x–6x keeps spline, nodes & crosshairs hairline-sharp
            val invZoom = 1f / zoomScale.coerceAtLeast(1f)
            val splineStrokePx = (2.8.dp.toPx() * invZoom).coerceAtLeast(1.0.dp.toPx())
            val splineHaloPx = (splineStrokePx * 1.9f).coerceAtLeast(2.0.dp.toPx())
            val nodeRadiusPx = (6.0.dp.toPx() * invZoom).coerceAtLeast(2.4.dp.toPx())
            val selectedNodeRadiusPx = (7.4.dp.toPx() * invZoom).coerceAtLeast(3.1.dp.toPx())
            val nodeStrokePx = (2.1.dp.toPx() * invZoom).coerceAtLeast(0.85.dp.toPx())
            val nodeSelectedStrokePx = (2.6.dp.toPx() * invZoom).coerceAtLeast(1.05.dp.toPx())
            val selectedHaloRadiusPx = (14.dp.toPx() * invZoom).coerceAtLeast(6.5.dp.toPx())
            val selectedDotPx = (2.3.dp.toPx() * invZoom).coerceAtLeast(1.0.dp.toPx())
            val gridStrokePx = (1.1.dp.toPx() * invZoom).coerceAtLeast(0.55.dp.toPx())
            val axisStrokePx = (2.2.dp.toPx() * invZoom).coerceAtLeast(0.95.dp.toPx())

            // 1. Photo Bitmap OR Clean Vector TGA Axes Frame
            if (imageBitmap != null) {
                val topLeft = normToScreen(TgaDtgNormPoint(0f, 0f))
                val bottomRight = normToScreen(TgaDtgNormPoint(1f, 1f))
                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
                    dstSize = IntSize(
                        (bottomRight.x - topLeft.x).roundToInt().coerceAtLeast(1),
                        (bottomRight.y - topLeft.y).roundToInt().coerceAtLeast(1)
                    )
                )
            } else if (sortedPoints.isNotEmpty()) {
                drawVectorTgaAxesAndFill(
                    splineNorms = splineNorms,
                    calibration = calibration,
                    yUnit = yUnit,
                    normToScreen = ::normToScreen,
                    axisTextPaint = axisTextPaint,
                    axisYTextPaint = axisYTextPaint
                )
            } else {
                val o = normToScreen(calibration.origin)
                val xEnd = normToScreen(calibration.xMax)
                val yEnd = normToScreen(calibration.yMax)
                drawLine(Color(0xFFCBD5E1), o, xEnd, strokeWidth = 2f)
                drawLine(Color(0xFFCBD5E1), o, yEnd, strokeWidth = 2f)
                drawContext.canvas.nativeCanvas.drawText(
                    "Tap Sample TGA, Import Photo, or Import / Paste CSV",
                    canvasW / 2f,
                    canvasH / 2f,
                    axisTextPaint
                )
            }

            // 2. Calibrated 2D Coordinate Grid & Orange/Amber Axes Overlay
            val originPx = normToScreen(calibration.origin)
            val xMaxPx = normToScreen(calibration.xMax)
            val yMaxPx = normToScreen(calibration.yMax)
            val topRightPx = normToScreen(
                TgaDtgNormPoint(
                    u = calibration.xMax.u + calibration.yMax.u - calibration.origin.u,
                    v = calibration.xMax.v + calibration.yMax.v - calibration.origin.v
                )
            )
            val isCalibrate = mode == TgaDtgDigitizerMode.CALIBRATE
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

            if (isCalibrate || imageBitmap != null) {
                val gridAlpha = if (isCalibrate) 0.28f else 0.09f
                val axisAlpha = if (isCalibrate) 0.95f else 0.36f
                val vSteps = 5
                for (i in 1 until vSteps) {
                    val frac = i / vSteps.toFloat()
                    drawLine(
                        color = CrosshairAmber.copy(alpha = gridAlpha),
                        start = Offset(originPx.x + (xMaxPx.x - originPx.x) * frac, originPx.y + (xMaxPx.y - originPx.y) * frac),
                        end = Offset(yMaxPx.x + (topRightPx.x - yMaxPx.x) * frac, yMaxPx.y + (topRightPx.y - yMaxPx.y) * frac),
                        strokeWidth = gridStrokePx
                    )
                }
                val hSteps = 4
                for (i in 1 until hSteps) {
                    val frac = i / hSteps.toFloat()
                    drawLine(
                        color = CrosshairAmber.copy(alpha = gridAlpha),
                        start = Offset(originPx.x + (yMaxPx.x - originPx.x) * frac, originPx.y + (yMaxPx.y - originPx.y) * frac),
                        end = Offset(xMaxPx.x + (topRightPx.x - xMaxPx.x) * frac, xMaxPx.y + (topRightPx.y - xMaxPx.y) * frac),
                        strokeWidth = gridStrokePx
                    )
                }
                drawLine(
                    color = CrosshairAmber.copy(alpha = if (isCalibrate) 0.55f else 0.22f),
                    start = yMaxPx,
                    end = topRightPx,
                    strokeWidth = gridStrokePx * 1.15f,
                    pathEffect = dashEffect
                )
                drawLine(
                    color = CrosshairAmber.copy(alpha = if (isCalibrate) 0.55f else 0.22f),
                    start = xMaxPx,
                    end = topRightPx,
                    strokeWidth = gridStrokePx * 1.15f,
                    pathEffect = dashEffect
                )
                drawLine(
                    color = CrosshairAmber.copy(alpha = axisAlpha),
                    start = originPx,
                    end = xMaxPx,
                    strokeWidth = if (isCalibrate) axisStrokePx else gridStrokePx * 1.25f,
                    cap = StrokeCap.Round,
                    pathEffect = if (isCalibrate) null else dashEffect
                )
                drawLine(
                    color = CrosshairAmber.copy(alpha = axisAlpha),
                    start = originPx,
                    end = yMaxPx,
                    strokeWidth = if (isCalibrate) axisStrokePx else gridStrokePx * 1.25f,
                    cap = StrokeCap.Round,
                    pathEffect = if (isCalibrate) null else dashEffect
                )
            }

            // 3. Smooth Fritsch–Carlson Monotone Cubic Spline Curve Overlay (ZERO jagged polylines)
            if (splineNorms.size >= 2) {
                val splinePath = Path().apply {
                    splineNorms.forEachIndexed { idx, p ->
                        val s = normToScreen(p)
                        if (idx == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
                    }
                }
                val curveAlpha = when (mode) {
                    TgaDtgDigitizerMode.ADJUST -> 0.96f
                    TgaDtgDigitizerMode.TRACE_CURVE -> if (activeTraceStroke.isNotEmpty()) 0.24f else 0.72f
                    TgaDtgDigitizerMode.CALIBRATE -> 0.45f
                }
                drawPath(
                    path = splinePath,
                    color = Color.White.copy(alpha = curveAlpha * 0.85f),
                    style = Stroke(width = splineHaloPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = splinePath,
                    color = TraceCyan.copy(alpha = curveAlpha),
                    style = Stroke(width = splineStrokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 4. Live Freehand Trace Preview Stroke (Trace mode — NO cluttering dots!)
            if (activeTraceStroke.size >= 2) {
                val livePath = buildSmoothPreviewPath(activeTraceStroke, ::normToScreen)
                drawPath(
                    path = livePath,
                    color = Color.White.copy(alpha = 0.88f),
                    style = Stroke(
                        width = (6.0.dp.toPx() * invZoom).coerceAtLeast(2.2.dp.toPx()),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                drawPath(
                    path = livePath,
                    color = TraceCyanBright,
                    style = Stroke(
                        width = (3.3.dp.toPx() * invZoom).coerceAtLeast(1.2.dp.toPx()),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // 5. Crisp Hollow Circular Node Handles (Adjust mode ONLY — Trace stays dot-free!)
            if (mode == TgaDtgDigitizerMode.ADJUST && sortedPoints.isNotEmpty()) {
                val isUltraDense = sortedPoints.size > 120
                sortedPoints.forEachIndexed { idx, pt ->
                    val isSelected = pt.id == selectedPointId
                    if (isUltraDense && !isSelected && idx % 6 != 0 && idx != sortedPoints.lastIndex) return@forEachIndexed
                    val nodePx = normToScreen(controlNorms[idx])
                    val isDraggingThis = pt.id == activelyDraggingPointId

                    if (isDraggingThis) {
                        val guideDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        drawLine(
                            color = NodeSelectedAccent.copy(alpha = 0.65f),
                            start = Offset(0f, nodePx.y),
                            end = Offset(size.width, nodePx.y),
                            strokeWidth = 0.8.dp.toPx(),
                            pathEffect = guideDash
                        )
                        drawLine(
                            color = NodeSelectedAccent.copy(alpha = 0.65f),
                            start = Offset(nodePx.x, 0f),
                            end = Offset(nodePx.x, size.height),
                            strokeWidth = 0.8.dp.toPx(),
                            pathEffect = guideDash
                        )
                    }

                    if (isSelected) {
                        drawCircle(
                            color = NodeSelectedAccent.copy(alpha = 0.22f),
                            radius = selectedHaloRadiusPx,
                            center = nodePx
                        )
                    }

                    val r = if (isSelected) selectedNodeRadiusPx else nodeRadiusPx
                    drawCircle(
                        color = Color.White.copy(alpha = 0.95f),
                        radius = r,
                        center = nodePx
                    )
                    drawCircle(
                        color = if (isSelected) NodeSelectedAccent else TraceCyan,
                        radius = r,
                        center = nodePx,
                        style = Stroke(width = if (isSelected) nodeSelectedStrokePx else nodeStrokePx)
                    )
                    if (isSelected) {
                        drawCircle(
                            color = NodeSelectedAccent,
                            radius = selectedDotPx,
                            center = nodePx
                        )
                    }
                }
            }

            // 6. 3 Linked Draggable Orange/Amber Crosshair Pins (Calibrate mode, inverse-scaled)
            if (isCalibrate) {
                val tMinStr = TgaDtgEngine.formatCompact(calibration.tMinC, 0)
                val tMaxStr = TgaDtgEngine.formatCompact(calibration.tMaxC, 0)
                val yMinStr = TgaDtgEngine.formatCompact(calibration.yMin, 1)
                val yMaxStr = TgaDtgEngine.formatCompact(calibration.yMaxVal, 1)

                drawTgaCrosshairPin(
                    center = originPx,
                    label = "Origin ($tMinStr, $yMinStr)",
                    isSelected = selectedCorner == TgaDtgCalCorner.ORIGIN,
                    invZoom = invZoom,
                    labelAbove = false,
                    alignRight = false,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = cornerTextPaint,
                    pillPaint = if (selectedCorner == TgaDtgCalCorner.ORIGIN) pillOrangeSelected else pillOrange
                )
                drawTgaCrosshairPin(
                    center = xMaxPx,
                    label = "T-Max ($tMaxStr, $yMinStr)",
                    isSelected = selectedCorner == TgaDtgCalCorner.X_MAX,
                    invZoom = invZoom,
                    labelAbove = false,
                    alignRight = true,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = cornerTextPaint,
                    pillPaint = if (selectedCorner == TgaDtgCalCorner.X_MAX) pillOrangeSelected else pillOrange
                )
                drawTgaCrosshairPin(
                    center = yMaxPx,
                    label = "Y-Max ($tMinStr, $yMaxStr)",
                    isSelected = selectedCorner == TgaDtgCalCorner.Y_MAX,
                    invZoom = invZoom,
                    labelAbove = true,
                    alignRight = false,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = cornerTextPaint,
                    pillPaint = if (selectedCorner == TgaDtgCalCorner.Y_MAX) pillOrangeSelected else pillOrange
                )
            }

            // 7. Precision Circular Magnifier Loupe (~96.dp, 2.5× extra zoom) during node or pin drag
            val loupeTargetNorm: TgaDtgNormPoint? = when {
                activelyDraggingPointId != null -> {
                    val idx = sortedPoints.indexOfFirst { it.id == activelyDraggingPointId }
                    if (idx >= 0) controlNorms[idx] else null
                }
                activelyDraggingCorner != null -> when (activelyDraggingCorner) {
                    TgaDtgCalCorner.ORIGIN -> calibration.origin
                    TgaDtgCalCorner.X_MAX -> calibration.xMax
                    TgaDtgCalCorner.Y_MAX -> calibration.yMax
                    null -> null
                }
                else -> null
            }

            if (loupeTargetNorm != null) {
                val loupeAccent = if (activelyDraggingPointId != null) NodeSelectedAccent else CrosshairAmberDark
                val fingerX = activeFingerPosPx?.x ?: normToScreen(loupeTargetNorm).x
                val placeOnRight = fingerX < size.width / 2f
                val readout = if (activelyDraggingPointId != null) {
                    val pt = sortedPoints.firstOrNull { it.id == activelyDraggingPointId }
                    pt?.let {
                        String.format(
                            Locale.US,
                            "%.0f °C · %.1f%s",
                            it.temperatureC,
                            it.displayY(yUnit, initialMassMg),
                            yUnit.unitSuffix
                        )
                    }.orEmpty()
                } else {
                    when (activelyDraggingCorner) {
                        TgaDtgCalCorner.ORIGIN -> "Origin"
                        TgaDtgCalCorner.X_MAX -> "T Max"
                        TgaDtgCalCorner.Y_MAX -> "Y Max"
                        null -> ""
                    }
                }

                drawTgaMagnifierLoupe(
                    targetNorm = loupeTargetNorm,
                    placeOnRight = placeOnRight,
                    imageBitmap = imageBitmap,
                    baseWidth = baseWidth,
                    baseHeight = baseHeight,
                    currentZoom = zoomScale,
                    splineNorms = splineNorms,
                    nodeNorms = if (sortedPoints.size <= 120) controlNorms else emptyList(),
                    calibration = calibration,
                    isCalibrateMode = isCalibrate,
                    accentColor = loupeAccent,
                    readoutText = readout,
                    badgePaint = loupeBadgePaint,
                    badgeBgPaint = loupeBadgeBg
                )
            }
        }
    }
}

private fun resolvePointNorm(
    pt: TgaDtgPoint,
    cal: TgaDtgCalibration2D,
    unit: TgaDtgYUnit,
    m0: Double,
    src: TgaDtgSourceMode
): TgaDtgNormPoint {
    val u = pt.normU
    val v = pt.normV
    return if (src == TgaDtgSourceMode.PHOTO && u != null && v != null) {
        TgaDtgNormPoint(u, v)
    } else {
        cal.dataToNorm(pt.temperatureC, pt.displayY(unit, m0)) ?: TgaDtgNormPoint(u ?: 0.5f, v ?: 0.5f)
    }
}

private fun buildSmoothPreviewPath(
    stroke: List<TgaDtgNormPoint>,
    normToScreen: (TgaDtgNormPoint) -> Offset
): Path {
    val path = Path()
    if (stroke.isEmpty()) return path
    val first = normToScreen(stroke[0])
    path.moveTo(first.x, first.y)
    if (stroke.size == 2) {
        val last = normToScreen(stroke[1])
        path.lineTo(last.x, last.y)
        return path
    }
    for (i in 1 until stroke.size - 1) {
        val curr = normToScreen(stroke[i])
        val next = normToScreen(stroke[i + 1])
        val mid = Offset((curr.x + next.x) * 0.5f, (curr.y + next.y) * 0.5f)
        path.quadraticTo(curr.x, curr.y, mid.x, mid.y)
    }
    val end = normToScreen(stroke.last())
    path.lineTo(end.x, end.y)
    return path
}

private fun DrawScope.drawTgaMagnifierLoupe(
    targetNorm: TgaDtgNormPoint,
    placeOnRight: Boolean,
    imageBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    baseWidth: Float,
    baseHeight: Float,
    currentZoom: Float,
    splineNorms: List<TgaDtgNormPoint>,
    nodeNorms: List<TgaDtgNormPoint>,
    calibration: TgaDtgCalibration2D,
    isCalibrateMode: Boolean,
    accentColor: Color,
    readoutText: String,
    badgePaint: Paint,
    badgeBgPaint: Paint
) {
    val loupeRadius = 48.dp.toPx() // 96.dp diameter
    val margin = 12.dp.toPx()
    val cx = if (placeOnRight) size.width - loupeRadius - margin else loupeRadius + margin
    val cy = loupeRadius + margin
    val loupeCenter = Offset(cx, cy)

    val extraZoom = 2.5f
    val totalMag = (currentZoom * extraZoom).coerceAtLeast(2.5f)
    val magW = baseWidth * totalMag
    val magH = baseHeight * totalMag

    fun normToLoupe(p: TgaDtgNormPoint): Offset = Offset(
        x = loupeCenter.x + (p.u - targetNorm.u) * magW,
        y = loupeCenter.y + (p.v - targetNorm.v) * magH
    )

    val clipCircle = Path().apply {
        addOval(Rect(center = loupeCenter, radius = loupeRadius))
    }

    // Soft outer shadow
    drawCircle(
        color = Color.Black.copy(alpha = 0.25f),
        radius = loupeRadius + 3.dp.toPx(),
        center = Offset(cx, cy + 2.dp.toPx())
    )

    clipPath(clipCircle) {
        drawCircle(color = Color.White, radius = loupeRadius, center = loupeCenter)

        if (imageBitmap != null) {
            val tl = normToLoupe(TgaDtgNormPoint(0f, 0f))
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                dstSize = IntSize(magW.roundToInt().coerceAtLeast(1), magH.roundToInt().coerceAtLeast(1))
            )
        }

        if (isCalibrateMode) {
            val o = normToLoupe(calibration.origin)
            val xm = normToLoupe(calibration.xMax)
            val ym = normToLoupe(calibration.yMax)
            drawLine(color = CrosshairAmber, start = o, end = xm, strokeWidth = 1.8.dp.toPx())
            drawLine(color = CrosshairAmber, start = o, end = ym, strokeWidth = 1.8.dp.toPx())
        }

        if (!isCalibrateMode && splineNorms.size >= 2) {
            val path = Path().apply {
                splineNorms.forEachIndexed { idx, pt ->
                    val lp = normToLoupe(pt)
                    if (idx == 0) moveTo(lp.x, lp.y) else lineTo(lp.x, lp.y)
                }
            }
            drawPath(
                path = path,
                color = Color.White.copy(alpha = 0.85f),
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = path,
                color = TraceCyan,
                style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            nodeNorms.forEach { npNorm ->
                val np = normToLoupe(npNorm)
                if ((np - loupeCenter).getDistance() <= loupeRadius + 8f) {
                    drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = np)
                    drawCircle(
                        color = TraceCyan,
                        radius = 3.5.dp.toPx(),
                        center = np,
                        style = Stroke(width = 1.3.dp.toPx())
                    )
                }
            }
        }

        // Precision central crosshair
        val crossArm = 14.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.9f), Offset(loupeCenter.x - crossArm, loupeCenter.y), Offset(loupeCenter.x + crossArm, loupeCenter.y), strokeWidth = 2.4.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.9f), Offset(loupeCenter.x, loupeCenter.y - crossArm), Offset(loupeCenter.x, loupeCenter.y + crossArm), strokeWidth = 2.4.dp.toPx())
        drawLine(accentColor, Offset(loupeCenter.x - crossArm, loupeCenter.y), Offset(loupeCenter.x + crossArm, loupeCenter.y), strokeWidth = 1.1.dp.toPx())
        drawLine(accentColor, Offset(loupeCenter.x, loupeCenter.y - crossArm), Offset(loupeCenter.x, loupeCenter.y + crossArm), strokeWidth = 1.1.dp.toPx())
        drawCircle(color = accentColor, radius = 2.2.dp.toPx(), center = loupeCenter)
    }

    // Crisp dual rim
    drawCircle(Color.White, radius = loupeRadius, center = loupeCenter, style = Stroke(width = 3.5.dp.toPx()))
    drawCircle(accentColor, radius = loupeRadius + 1.5.dp.toPx(), center = loupeCenter, style = Stroke(width = 1.8.dp.toPx()))

    if (readoutText.isNotEmpty()) {
        val tw = badgePaint.measureText(readoutText)
        val pillW = tw + 14.dp.toPx()
        val pillH = 18.dp.toPx()
        val left = (cx - pillW / 2f).coerceIn(4.dp.toPx(), (size.width - pillW - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
        val top = (cy + loupeRadius + 5.dp.toPx()).coerceAtMost(size.height - pillH - 2.dp.toPx())
        drawContext.canvas.nativeCanvas.drawRoundRect(
            left, top, left + pillW, top + pillH, pillH / 2f, pillH / 2f, badgeBgPaint
        )
        val fm = badgePaint.fontMetrics
        drawContext.canvas.nativeCanvas.drawText(
            readoutText,
            left + pillW / 2f,
            top + (pillH - (fm.descent + fm.ascent)) / 2f,
            badgePaint
        )
    }
}

private fun DrawScope.drawTgaCrosshairPin(
    center: Offset,
    label: String,
    isSelected: Boolean,
    invZoom: Float,
    labelAbove: Boolean,
    alignRight: Boolean,
    canvasW: Float,
    canvasH: Float,
    textPaint: Paint,
    pillPaint: Paint
) {
    val outerRadius = ((if (isSelected) 15.dp else 12.dp).toPx() * invZoom).coerceAtLeast(7.dp.toPx())
    val ringRadius = (9.5.dp.toPx() * invZoom).coerceAtLeast(4.5.dp.toPx())
    val tickLen = (14.dp.toPx() * invZoom).coerceAtLeast(7.dp.toPx())
    val strokeW = ((if (isSelected) 2.5.dp else 2.0.dp).toPx() * invZoom).coerceAtLeast(0.9.dp.toPx())
    val crossW = (1.5.dp.toPx() * invZoom).coerceAtLeast(0.75.dp.toPx())

    drawCircle(CrosshairAmber.copy(alpha = if (isSelected) 0.28f else 0.15f), radius = outerRadius, center = center)
    drawLine(Color.White, Offset(center.x - tickLen, center.y), Offset(center.x + tickLen, center.y), strokeWidth = crossW * 2f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(center.x, center.y - tickLen), Offset(center.x, center.y + tickLen), strokeWidth = crossW * 2f, cap = StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = 0.88f), radius = ringRadius, center = center)
    drawCircle(if (isSelected) CrosshairAmberDark else CrosshairAmber, radius = ringRadius, center = center, style = Stroke(width = strokeW))
    drawLine(if (isSelected) CrosshairAmberDark else CrosshairAmber, Offset(center.x - tickLen, center.y), Offset(center.x + tickLen, center.y), strokeWidth = crossW, cap = StrokeCap.Round)
    drawLine(if (isSelected) CrosshairAmberDark else CrosshairAmber, Offset(center.x, center.y - tickLen), Offset(center.x, center.y + tickLen), strokeWidth = crossW, cap = StrokeCap.Round)
    drawCircle(CrosshairAmberDark, radius = (2.4.dp.toPx() * invZoom).coerceAtLeast(1.1.dp.toPx()), center = center)

    val padH = 5.5.dp.toPx()
    val padV = 3.dp.toPx()
    val textW = textPaint.measureText(label)
    val fm = textPaint.fontMetrics
    val textH = fm.descent - fm.ascent
    val pillW = textW + padH * 2f
    val pillH = textH + padV * 2f

    val rawLeft = if (alignRight) center.x - pillW else center.x - 10.dp.toPx()
    val rawTop = if (labelAbove) center.y - outerRadius - pillH - 4.dp.toPx() else center.y + outerRadius + 4.dp.toPx()
    val clampedLeft = rawLeft.coerceIn(4.dp.toPx(), (canvasW - pillW - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
    val clampedTop = rawTop.coerceIn(4.dp.toPx(), (canvasH - pillH - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))

    val cornerR = 6.dp.toPx()
    drawContext.canvas.nativeCanvas.drawRoundRect(
        clampedLeft, clampedTop, clampedLeft + pillW, clampedTop + pillH, cornerR, cornerR, pillPaint
    )
    drawContext.canvas.nativeCanvas.drawText(
        label,
        clampedLeft + padH,
        clampedTop + padV - fm.ascent,
        textPaint
    )
}

private fun DrawScope.drawVectorTgaAxesAndFill(
    splineNorms: List<TgaDtgNormPoint>,
    calibration: TgaDtgCalibration2D,
    yUnit: TgaDtgYUnit,
    normToScreen: (TgaDtgNormPoint) -> Offset,
    axisTextPaint: Paint,
    axisYTextPaint: Paint
) {
    val o = normToScreen(calibration.origin)
    val xEnd = normToScreen(calibration.xMax)
    val yEnd = normToScreen(calibration.yMax)
    val topRight = calibration.dataToNorm(calibration.tMaxC, calibration.yMaxVal)?.let(normToScreen)
        ?: Offset(xEnd.x, yEnd.y)

    val borderPath = Path().apply {
        moveTo(o.x, o.y)
        lineTo(xEnd.x, xEnd.y)
        lineTo(topRight.x, topRight.y)
        lineTo(yEnd.x, yEnd.y)
        close()
    }
    drawPath(borderPath, Color(0xFF334155), style = Stroke(width = 1.6f.dp.toPx()))

    val gridDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
    for (step in 0..5) {
        val f = step / 5.0
        val xv = calibration.tMinC + f * (calibration.tMaxC - calibration.tMinC)
        val bp = calibration.dataToNorm(xv, calibration.yMin)?.let(normToScreen)
        val tp = calibration.dataToNorm(xv, calibration.yMaxVal)?.let(normToScreen)
        if (bp != null && tp != null && step in 1..4) {
            drawLine(Color(0xFFE2E8F0), bp, tp, strokeWidth = 1.dp.toPx(), pathEffect = gridDash)
        }
        if (bp != null) {
            drawLine(Color(0xFF334155), bp, Offset(bp.x, bp.y + 4.dp.toPx()), strokeWidth = 1.2f.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.0f", xv), bp.x, bp.y + 15.dp.toPx(), axisTextPaint)
        }

        val yv = calibration.yMin + f * (calibration.yMaxVal - calibration.yMin)
        val lp = calibration.dataToNorm(calibration.tMinC, yv)?.let(normToScreen)
        val rp = calibration.dataToNorm(calibration.tMaxC, yv)?.let(normToScreen)
        if (lp != null && rp != null && step in 1..4) {
            drawLine(Color(0xFFE2E8F0), lp, rp, strokeWidth = 1.dp.toPx(), pathEffect = gridDash)
        }
        if (lp != null) {
            drawLine(Color(0xFF334155), Offset(lp.x - 4.dp.toPx(), lp.y), lp, strokeWidth = 1.2f.dp.toPx())
            val yLbl = if (yUnit == TgaDtgYUnit.WEIGHT_PCT) {
                String.format(Locale.US, "%.0f%%", yv)
            } else {
                String.format(Locale.US, "%.1f", yv)
            }
            drawContext.canvas.nativeCanvas.drawText(yLbl, lp.x - 6.dp.toPx(), lp.y + 3.dp.toPx(), axisYTextPaint)
        }
    }

    // Subtle shaded area beneath the smooth Fritsch–Carlson spline
    if (splineNorms.size >= 2) {
        val fillPath = Path().apply {
            val firstNorm = splineNorms.first()
            val lastNorm = splineNorms.last()
            val firstBase = normToScreen(TgaDtgNormPoint(firstNorm.u, calibration.origin.v))
            val lastBase = normToScreen(TgaDtgNormPoint(lastNorm.u, calibration.origin.v))
            moveTo(firstBase.x, firstBase.y)
            splineNorms.forEach { p ->
                val sp = normToScreen(p)
                lineTo(sp.x, sp.y)
            }
            lineTo(lastBase.x, lastBase.y)
            close()
        }
        drawPath(fillPath, CurveTealFill)
    }

    drawContext.canvas.nativeCanvas.drawText(
        "Temperature (°C)",
        (o.x + xEnd.x) / 2f,
        o.y + 28.dp.toPx(),
        axisTextPaint
    )
}
