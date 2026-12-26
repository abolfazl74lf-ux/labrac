package com.example.ui.calculators.uvvis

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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Size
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

internal const val UVVIS_MIN_ZOOM = 1f
internal const val UVVIS_MAX_ZOOM = 6f

private val CrosshairOrange = Color(0xFFFF9800)
private val CrosshairOrangeDark = Color(0xFFE65100)
private val TraceCyan = Color(0xFF00ACC1)
private val TraceCyanBright = Color(0xFF00E5FF)
private val SelectedNodeAccent = Color(0xFFD81B60)
private val PeakPinTeal = Color(0xFF00695C)
private val PeakPinSelected = Color(0xFF5E35B1)

private enum class UvVisDragTarget {
    NONE,
    PAN_CANVAS,
    PIN_ORIGIN,
    PIN_X_MAX,
    PIN_Y_MAX,
    TRACE_STROKE,
    CONTROL_NODE,
    ADJUST_BG_OR_TAP,
    PEAK_BG_OR_TAP
}

/**
 * Shared zoom/pan state so the sleek toolbar above the canvas frame can control
 * `-`, `100%` / `1×`, and `+` while keeping gestures synchronized in real time.
 */
@Stable
class UvVisViewportState {
    var zoomScale by mutableFloatStateOf(UVVIS_MIN_ZOOM)
        private set
    var panOffset by mutableStateOf(Offset.Zero)
        private set

    fun updateTransform(newScale: Float, newPan: Offset) {
        zoomScale = newScale.coerceIn(UVVIS_MIN_ZOOM, UVVIS_MAX_ZOOM)
        panOffset = if (zoomScale <= 1.001f) Offset.Zero else newPan
    }

    fun stepZoom(factor: Float) {
        val target = (zoomScale * factor).coerceIn(UVVIS_MIN_ZOOM, UVVIS_MAX_ZOOM)
        val ratio = if (zoomScale > 0f) target / zoomScale else 1f
        zoomScale = target
        panOffset = if (target <= 1.001f) Offset.Zero else panOffset * ratio
    }

    fun reset() {
        zoomScale = UVVIS_MIN_ZOOM
        panOffset = Offset.Zero
    }
}

@Composable
fun rememberUvVisViewportState(): UvVisViewportState = remember { UvVisViewportState() }

/**
 * Interactive UV-Vis digitizer viewport supporting:
 * - Simultaneous 2-finger pinch-to-zoom (1×–6×, centroid-anchored) & pan in all modes.
 * - 1-finger drag on a node or pin drags it; 1-finger drag on empty space pans when zoomed (> 1.02×).
 * - Inverse-scale hairline rendering for spline stroke, nodes, and crosshairs when zoomed in.
 * - Crisp circular 96.dp Magnifier Loupe (2.5× extra zoom + central crosshair) opposite the finger while dragging.
 * - No internal floating lock/badge overlays so 100% of the spectrum canvas stays unobstructed.
 */
@Composable
fun UvVisDigitizerCanvas(
    bitmap: Bitmap?,
    calibration: UvVisCalibration2D,
    mode: UvVisMode,
    yAxisQuantity: YAxisQuantity,
    selectedCorner: CalibrationCorner?,
    controlNodes: List<UvVisControlNode>,
    activeTraceStroke: List<UvVisNormalizedPoint>,
    selectedNodeId: String?,
    isZoomPanLocked: Boolean,
    viewportState: UvVisViewportState,
    onSelectCorner: (CalibrationCorner?) -> Unit,
    onMovePin: (CalibrationCorner, UvVisNormalizedPoint) -> Unit,
    onStartTrace: (UvVisNormalizedPoint) -> Unit,
    onAppendTrace: (UvVisNormalizedPoint) -> Unit,
    onFinishTrace: () -> Unit,
    onCancelTrace: () -> Unit,
    onSelectNode: (String?) -> Unit,
    onMoveNode: (String, UvVisNormalizedPoint) -> Unit,
    onInsertNodeOnCurve: (UvVisNormalizedPoint) -> Boolean,
    peaks: List<UvVisPeak> = emptyList(),
    selectedPeakId: String? = null,
    onPinPeakAtNormalized: (UvVisNormalizedPoint) -> Unit = {},
    onSelectPeak: (String?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val basePinHitRadiusPx = with(density) { 26.dp.toPx() }
    val baseNodeHitRadiusPx = with(density) { 22.dp.toPx() }
    val minHitRadiusPx = with(density) { 16.dp.toPx() }
    val tapSlopPx = with(density) { 9.dp.toPx() }

    var activelyDraggingNodeId by remember { mutableStateOf<String?>(null) }
    var activelyDraggingCorner by remember { mutableStateOf<CalibrationCorner?>(null) }
    var activeFingerPosPx by remember { mutableStateOf<Offset?>(null) }

    val safeBitmap = bitmap?.takeUnless { it.isRecycled }
    val imageBitmap = remember(safeBitmap) { safeBitmap?.asImageBitmap() }
    val splinePoints = remember(controlNodes) {
        UvVisSplineEngine.evaluateMonotoneCubicSpline(controlNodes, samplesPerSegment = 18)
    }

    val currentCalibration by rememberUpdatedState(calibration)
    val currentMode by rememberUpdatedState(mode)
    val currentNodes by rememberUpdatedState(controlNodes)
    val currentPeaks by rememberUpdatedState(peaks)
    val currentLocked by rememberUpdatedState(isZoomPanLocked)
    val currentOnSelectCorner by rememberUpdatedState(onSelectCorner)
    val currentOnMovePin by rememberUpdatedState(onMovePin)
    val currentOnStartTrace by rememberUpdatedState(onStartTrace)
    val currentOnAppendTrace by rememberUpdatedState(onAppendTrace)
    val currentOnFinishTrace by rememberUpdatedState(onFinishTrace)
    val currentOnCancelTrace by rememberUpdatedState(onCancelTrace)
    val currentOnSelectNode by rememberUpdatedState(onSelectNode)
    val currentOnMoveNode by rememberUpdatedState(onMoveNode)
    val currentOnInsertNode by rememberUpdatedState(onInsertNodeOnCurve)
    val currentOnPinPeak by rememberUpdatedState(onPinPeakAtNormalized)
    val currentOnSelectPeak by rememberUpdatedState(onSelectPeak)

    val labelTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 10.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val peakTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 9.5.sp.toPx() }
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
    val pillBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(230, 230, 81, 0)
            style = Paint.Style.FILL
        }
    }
    val pillBgSelectedPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(245, 191, 54, 12)
            style = Paint.Style.FILL
        }
    }
    val peakPillBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(232, 0, 105, 92)
            style = Paint.Style.FILL
        }
    }
    val peakPillSelectedPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(245, 94, 53, 177)
            style = Paint.Style.FILL
        }
    }
    val loupeBadgeBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(215, 25, 25, 32)
            style = Paint.Style.FILL
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clipToBounds()
            .testTag("uvvis_digitizer_canvas_container")
    ) {
        val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val frame = remember(safeBitmap, canvasW, canvasH) {
            if (safeBitmap != null && safeBitmap.width > 0 && safeBitmap.height > 0) {
                val scale = min(canvasW / safeBitmap.width, canvasH / safeBitmap.height)
                val bw = safeBitmap.width * scale
                val bh = safeBitmap.height * scale
                val bl = (canvasW - bw) / 2f
                val bt = (canvasH - bh) / 2f
                floatArrayOf(bl, bt, bw, bh)
            } else {
                val aspect = 1200f / 720f
                val bw = min(canvasW, canvasH * aspect)
                val bh = bw / aspect
                val bl = (canvasW - bw) / 2f
                val bt = (canvasH - bh) / 2f
                floatArrayOf(bl, bt, bw, bh)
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
            return Offset(
                x = offset.x.coerceIn(-maxX, maxX),
                y = offset.y.coerceIn(-maxY, maxY)
            )
        }

        val zoomScale = viewportState.zoomScale
        val panOffset = clampPan(viewportState.panOffset, zoomScale)

        fun normToScreen(p: UvVisNormalizedPoint): Offset {
            val cx = baseLeft + p.u * baseWidth
            val cy = baseTop + p.v * baseHeight
            return Offset(
                x = center.x + (cx - center.x) * zoomScale + panOffset.x,
                y = center.y + (cy - center.y) * zoomScale + panOffset.y
            )
        }

        fun screenToNorm(screenPos: Offset): UvVisNormalizedPoint {
            val z = viewportState.zoomScale
            val pOff = clampPan(viewportState.panOffset, z)
            val cx = center.x + (screenPos.x - center.x - pOff.x) / z
            val cy = center.y + (screenPos.y - center.y - pOff.y) / z
            val u = ((cx - baseLeft) / baseWidth).coerceIn(0f, 1f)
            val v = ((cy - baseTop) / baseHeight).coerceIn(0f, 1f)
            return UvVisNormalizedPoint(u, v)
        }

        fun normToScreenLive(p: UvVisNormalizedPoint): Offset {
            val z = viewportState.zoomScale
            val pOff = clampPan(viewportState.panOffset, z)
            val cx = baseLeft + p.u * baseWidth
            val cy = baseTop + p.v * baseHeight
            return Offset(
                x = center.x + (cx - center.x) * z + pOff.x,
                y = center.y + (cy - center.y) * z + pOff.y
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("uvvis_digitizer_canvas")
                .pointerInput(baseLeft, baseTop, baseWidth, baseHeight) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val modeNow = currentMode
                        val cal = currentCalibration
                        val nodesNow = currentNodes
                        val zNow = viewportState.zoomScale

                        // Inverse-scaled hit radii so closely spaced zoomed nodes stay sharply selectable
                        val nodeHitPx = (baseNodeHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)
                        val pinHitPx = (basePinHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)

                        var dragTarget = UvVisDragTarget.NONE
                        var draggingNodeId: String? = null
                        var nodeDragOffsetPx = Offset.Zero
                        var isMultiTouch = false
                        var movedBeyondSlop = false
                        val startPos = down.position

                        when (modeNow) {
                            UvVisMode.CALIBRATE -> {
                                val dOrigin = (normToScreenLive(cal.origin) - down.position).getDistance()
                                val dXMax = (normToScreenLive(cal.xMax) - down.position).getDistance()
                                val dYMax = (normToScreenLive(cal.yMax) - down.position).getDistance()
                                val nearestDist = min(dOrigin, min(dXMax, dYMax))

                                if (nearestDist <= pinHitPx) {
                                    activeFingerPosPx = down.position
                                    dragTarget = when (nearestDist) {
                                        dOrigin -> {
                                            currentOnSelectCorner(CalibrationCorner.ORIGIN)
                                            activelyDraggingCorner = CalibrationCorner.ORIGIN
                                            UvVisDragTarget.PIN_ORIGIN
                                        }
                                        dXMax -> {
                                            currentOnSelectCorner(CalibrationCorner.X_MAX)
                                            activelyDraggingCorner = CalibrationCorner.X_MAX
                                            UvVisDragTarget.PIN_X_MAX
                                        }
                                        else -> {
                                            currentOnSelectCorner(CalibrationCorner.Y_MAX)
                                            activelyDraggingCorner = CalibrationCorner.Y_MAX
                                            UvVisDragTarget.PIN_Y_MAX
                                        }
                                    }
                                } else if (!currentLocked && zNow > 1.02f) {
                                    dragTarget = UvVisDragTarget.PAN_CANVAS
                                }
                            }

                            UvVisMode.TRACE -> {
                                // Keep 1-finger drag dedicated to freehand tracing
                                dragTarget = UvVisDragTarget.TRACE_STROKE
                                currentOnStartTrace(screenToNorm(down.position))
                            }

                            UvVisMode.ADJUST -> {
                                val hitNode = nodesNow.minByOrNull { node ->
                                    (normToScreenLive(node.point) - down.position).getDistance()
                                }
                                val hitDist = hitNode?.let { (normToScreenLive(it.point) - down.position).getDistance() }
                                    ?: Float.MAX_VALUE

                                if (hitNode != null && hitDist <= nodeHitPx) {
                                    dragTarget = UvVisDragTarget.CONTROL_NODE
                                    draggingNodeId = hitNode.id
                                    // Preserve finger offset so node never jumps underneath user's finger
                                    nodeDragOffsetPx = normToScreenLive(hitNode.point) - down.position
                                    activelyDraggingNodeId = hitNode.id
                                    activeFingerPosPx = down.position
                                    currentOnSelectNode(hitNode.id)
                                } else {
                                    dragTarget = UvVisDragTarget.ADJUST_BG_OR_TAP
                                }
                            }

                            UvVisMode.PEAKS -> {
                                dragTarget = UvVisDragTarget.PEAK_BG_OR_TAP
                            }
                        }

                        var wasTracing = dragTarget == UvVisDragTarget.TRACE_STROKE

                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }

                            if (pressed.size >= 2) {
                                // Simultaneous 2-finger pinch-to-zoom & pan ALWAYS active across all modes
                                if (wasTracing) {
                                    currentOnCancelTrace()
                                    wasTracing = false
                                }
                                activelyDraggingNodeId = null
                                activelyDraggingCorner = null
                                activeFingerPosPx = null
                                draggingNodeId = null
                                isMultiTouch = true
                                dragTarget = UvVisDragTarget.NONE

                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)

                                val oldScale = viewportState.zoomScale
                                val oldPan = clampPan(viewportState.panOffset, oldScale)
                                val newScale = (oldScale * zoomChange).coerceIn(UVVIS_MIN_ZOOM, UVVIS_MAX_ZOOM)
                                val scaleRatio = newScale / oldScale

                                val adjustedPan = if (centroid != Offset.Unspecified) {
                                    val deltaFromCenter = centroid - center
                                    Offset(
                                        x = oldPan.x * scaleRatio + deltaFromCenter.x * (1f - scaleRatio) + panChange.x,
                                        y = oldPan.y * scaleRatio + deltaFromCenter.y * (1f - scaleRatio) + panChange.y
                                    )
                                } else {
                                    oldPan + panChange
                                }

                                viewportState.updateTransform(newScale, clampPan(adjustedPan, newScale))
                                event.changes.forEach { it.consume() }
                            } else if (!isMultiTouch && pressed.size == 1) {
                                val change = pressed.first()
                                val delta = change.positionChange()
                                if ((change.position - startPos).getDistance() > tapSlopPx) {
                                    movedBeyondSlop = true
                                }

                                when (dragTarget) {
                                    UvVisDragTarget.PIN_ORIGIN -> {
                                        activeFingerPosPx = change.position
                                        currentOnMovePin(CalibrationCorner.ORIGIN, screenToNorm(change.position))
                                        change.consume()
                                    }
                                    UvVisDragTarget.PIN_X_MAX -> {
                                        activeFingerPosPx = change.position
                                        currentOnMovePin(CalibrationCorner.X_MAX, screenToNorm(change.position))
                                        change.consume()
                                    }
                                    UvVisDragTarget.PIN_Y_MAX -> {
                                        activeFingerPosPx = change.position
                                        currentOnMovePin(CalibrationCorner.Y_MAX, screenToNorm(change.position))
                                        change.consume()
                                    }
                                    UvVisDragTarget.TRACE_STROKE -> {
                                        currentOnAppendTrace(screenToNorm(change.position))
                                        change.consume()
                                    }
                                    UvVisDragTarget.CONTROL_NODE -> {
                                        activeFingerPosPx = change.position
                                        draggingNodeId?.let { nid ->
                                            val adjustedPos = change.position + nodeDragOffsetPx
                                            currentOnMoveNode(nid, screenToNorm(adjustedPos))
                                        }
                                        change.consume()
                                    }
                                    UvVisDragTarget.ADJUST_BG_OR_TAP,
                                    UvVisDragTarget.PEAK_BG_OR_TAP,
                                    UvVisDragTarget.PAN_CANVAS -> {
                                        val curScale = viewportState.zoomScale
                                        if (movedBeyondSlop && !currentLocked && curScale > 1.02f && delta != Offset.Zero) {
                                            val nextPan = clampPan(
                                                clampPan(viewportState.panOffset, curScale) + delta,
                                                curScale
                                            )
                                            viewportState.updateTransform(curScale, nextPan)
                                            change.consume()
                                        }
                                    }
                                    UvVisDragTarget.NONE -> Unit
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        // Finger lift finalization
                        if (!isMultiTouch) {
                            if (wasTracing) {
                                currentOnFinishTrace()
                            } else if (dragTarget == UvVisDragTarget.ADJUST_BG_OR_TAP && !movedBeyondSlop) {
                                val tapNorm = screenToNorm(startPos)
                                val inserted = currentOnInsertNode(tapNorm)
                                if (!inserted) {
                                    currentOnSelectNode(null)
                                }
                            } else if (dragTarget == UvVisDragTarget.PEAK_BG_OR_TAP && !movedBeyondSlop) {
                                val peaksNow = currentPeaks
                                val hitPeak = peaksNow.minByOrNull { pk ->
                                    val np = currentCalibration.dataToNormalized(pk.wavelengthNm, pk.yValue)
                                    if (np != null) (normToScreenLive(np) - startPos).getDistance() else Float.MAX_VALUE
                                }
                                val hitDist = hitPeak?.let { pk ->
                                    val np = currentCalibration.dataToNormalized(pk.wavelengthNm, pk.yValue)
                                    if (np != null) (normToScreenLive(np) - startPos).getDistance() else Float.MAX_VALUE
                                } ?: Float.MAX_VALUE

                                if (hitPeak != null && hitDist <= pinHitPx) {
                                    currentOnSelectPeak(hitPeak.id)
                                } else {
                                    currentOnPinPeak(screenToNorm(startPos))
                                }
                            }
                        }
                        activelyDraggingNodeId = null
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

            // 1. Aspect-fitted spectrum image (or clean blank plot frame)
            val topLeft = normToScreen(UvVisNormalizedPoint(0f, 0f))
            val bottomRight = normToScreen(UvVisNormalizedPoint(1f, 1f))
            val dstSize = IntSize(
                width = (bottomRight.x - topLeft.x).roundToInt().coerceAtLeast(1),
                height = (bottomRight.y - topLeft.y).roundToInt().coerceAtLeast(1)
            )
            val dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt())

            if (imageBitmap != null) {
                drawImage(
                    image = imageBitmap,
                    dstOffset = dstOffset,
                    dstSize = dstSize
                )
            } else {
                drawRect(
                    color = Color.White,
                    topLeft = topLeft,
                    size = Size(
                        width = bottomRight.x - topLeft.x,
                        height = bottomRight.y - topLeft.y
                    )
                )
            }

            // 2. Calibrated 2D coordinate grid & orange axes overlay
            val originPx = normToScreen(calibration.origin)
            val xMaxPx = normToScreen(calibration.xMax)
            val yMaxPx = normToScreen(calibration.yMax)
            val topRightPx = normToScreen(calibration.topRightCorner)

            val isCalibrate = mode == UvVisMode.CALIBRATE
            val gridAlpha = if (isCalibrate) 0.28f else 0.09f
            val axisAlpha = if (isCalibrate) 0.95f else 0.40f
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

            val vSteps = 5
            for (i in 1 until vSteps) {
                val frac = i / vSteps.toFloat()
                drawLine(
                    color = CrosshairOrange.copy(alpha = gridAlpha),
                    start = Offset(
                        originPx.x + (xMaxPx.x - originPx.x) * frac,
                        originPx.y + (xMaxPx.y - originPx.y) * frac
                    ),
                    end = Offset(
                        yMaxPx.x + (topRightPx.x - yMaxPx.x) * frac,
                        yMaxPx.y + (topRightPx.y - yMaxPx.y) * frac
                    ),
                    strokeWidth = gridStrokePx
                )
            }
            val hSteps = 4
            for (i in 1 until hSteps) {
                val frac = i / hSteps.toFloat()
                drawLine(
                    color = CrosshairOrange.copy(alpha = gridAlpha),
                    start = Offset(
                        originPx.x + (yMaxPx.x - originPx.x) * frac,
                        originPx.y + (yMaxPx.y - originPx.y) * frac
                    ),
                    end = Offset(
                        xMaxPx.x + (topRightPx.x - xMaxPx.x) * frac,
                        xMaxPx.y + (topRightPx.y - xMaxPx.y) * frac
                    ),
                    strokeWidth = gridStrokePx
                )
            }

            drawLine(
                color = CrosshairOrange.copy(alpha = if (isCalibrate) 0.55f else 0.24f),
                start = yMaxPx,
                end = topRightPx,
                strokeWidth = gridStrokePx * 1.15f,
                pathEffect = dashEffect
            )
            drawLine(
                color = CrosshairOrange.copy(alpha = if (isCalibrate) 0.55f else 0.24f),
                start = xMaxPx,
                end = topRightPx,
                strokeWidth = gridStrokePx * 1.15f,
                pathEffect = dashEffect
            )
            drawLine(
                color = CrosshairOrange.copy(alpha = axisAlpha),
                start = originPx,
                end = xMaxPx,
                strokeWidth = if (isCalibrate) axisStrokePx else gridStrokePx * 1.25f,
                cap = StrokeCap.Round,
                pathEffect = if (isCalibrate) null else dashEffect
            )
            drawLine(
                color = CrosshairOrange.copy(alpha = axisAlpha),
                start = originPx,
                end = yMaxPx,
                strokeWidth = if (isCalibrate) axisStrokePx else gridStrokePx * 1.25f,
                cap = StrokeCap.Round,
                pathEffect = if (isCalibrate) null else dashEffect
            )

            // 3. Monotone cubic spline curve overlay (inverse-scaled hairline-sharp at high zoom)
            if (splinePoints.size >= 2) {
                val splinePath = Path().apply {
                    splinePoints.forEachIndexed { idx, p ->
                        val s = normToScreen(p)
                        if (idx == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
                    }
                }
                val curveAlpha = when (mode) {
                    UvVisMode.ADJUST -> 0.96f
                    UvVisMode.PEAKS -> 0.92f
                    UvVisMode.TRACE -> if (activeTraceStroke.isNotEmpty()) 0.25f else 0.55f
                    UvVisMode.CALIBRATE -> 0.45f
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

            // 4. Live freehand trace preview stroke (Trace mode)
            if (activeTraceStroke.size >= 2) {
                val livePath = Path().apply {
                    activeTraceStroke.forEachIndexed { idx, p ->
                        val s = normToScreen(p)
                        if (idx == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
                    }
                }
                drawPath(
                    path = livePath,
                    color = Color.White.copy(alpha = 0.85f),
                    style = Stroke(width = (6.0.dp.toPx() * invZoom).coerceAtLeast(2.2.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = livePath,
                    color = TraceCyanBright,
                    style = Stroke(width = (3.3.dp.toPx() * invZoom).coerceAtLeast(1.2.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 5. Draggable spline control nodes (Adjust mode, inverse-scaled razor-sharp)
            if (mode == UvVisMode.ADJUST && controlNodes.isNotEmpty()) {
                controlNodes.forEach { node ->
                    val nodePx = normToScreen(node.point)
                    val isSelected = node.id == selectedNodeId
                    val isDraggingThis = node.id == activelyDraggingNodeId

                    if (isDraggingThis) {
                        val guideDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        drawLine(
                            color = SelectedNodeAccent.copy(alpha = 0.65f),
                            start = Offset(0f, nodePx.y),
                            end = Offset(size.width, nodePx.y),
                            strokeWidth = 0.8.dp.toPx(),
                            pathEffect = guideDash
                        )
                        drawLine(
                            color = SelectedNodeAccent.copy(alpha = 0.65f),
                            start = Offset(nodePx.x, 0f),
                            end = Offset(nodePx.x, size.height),
                            strokeWidth = 0.8.dp.toPx(),
                            pathEffect = guideDash
                        )
                    }

                    if (isSelected) {
                        drawCircle(
                            color = SelectedNodeAccent.copy(alpha = 0.24f),
                            radius = selectedHaloRadiusPx,
                            center = nodePx
                        )
                    }

                    val r = if (isSelected) selectedNodeRadiusPx else nodeRadiusPx
                    drawCircle(
                        color = Color.White.copy(alpha = 0.94f),
                        radius = r,
                        center = nodePx
                    )
                    drawCircle(
                        color = if (isSelected) SelectedNodeAccent else TraceCyan,
                        radius = r,
                        center = nodePx,
                        style = Stroke(width = if (isSelected) nodeSelectedStrokePx else nodeStrokePx)
                    )
                    if (isSelected) {
                        drawCircle(
                            color = SelectedNodeAccent,
                            radius = selectedDotPx,
                            center = nodePx
                        )
                    }
                }
            }

            // 5b. Pinned λmax peak markers with vertical 3-row staggering & leader lines
            if (peaks.isNotEmpty() && mode != UvVisMode.CALIBRATE) {
                val sortedPeaks = peaks.sortedBy { it.wavelengthNm }
                val padH = 5.dp.toPx()
                val padV = 2.5.dp.toPx()
                val rowGap = 20.dp.toPx()
                val baseRowLift = 16.dp.toPx()
                val minEdge = 4.dp.toPx()
                val rowRightEnds = FloatArray(3) { Float.NEGATIVE_INFINITY }

                for (peak in sortedPeaks) {
                    val normPt = calibration.dataToNormalized(peak.wavelengthNm, peak.yValue) ?: continue
                    val px = normToScreen(normPt)
                    val isSel = peak.id == selectedPeakId
                    val pinColor = if (isSel) PeakPinSelected else PeakPinTeal
                    val label = String.format(Locale.US, "%.1f nm", peak.wavelengthNm)
                    val tw = peakTextPaint.measureText(label)
                    val fm = peakTextPaint.fontMetrics
                    val pillW = tw + padH * 2f
                    val pillH = (fm.descent - fm.ascent) + padV * 2f
                    val pillLeft = (px.x - pillW / 2f).coerceIn(minEdge, (size.width - pillW - minEdge).coerceAtLeast(minEdge))

                    // Pick first row (0..2) that doesn't collide horizontally
                    var chosenRow = 0
                    for (r in 0..2) {
                        if (pillLeft > rowRightEnds[r] + 5.dp.toPx()) {
                            chosenRow = r
                            break
                        }
                        if (r == 2) {
                            chosenRow = rowRightEnds.indices.minByOrNull { rowRightEnds[it] } ?: 0
                        }
                    }
                    rowRightEnds[chosenRow] = pillLeft + pillW

                    val rawTop = px.y - baseRowLift - chosenRow * rowGap - pillH
                    val pillTop = if (rawTop >= minEdge) {
                        rawTop
                    } else {
                        (px.y + baseRowLift + chosenRow * rowGap).coerceAtMost(size.height - pillH - minEdge)
                    }
                    val pillCenterY = if (pillTop < px.y) pillTop + pillH else pillTop

                    // Leader line + dot
                    drawLine(
                        color = Color.White.copy(alpha = 0.85f),
                        start = px,
                        end = Offset(px.x, pillCenterY),
                        strokeWidth = 2.6.dp.toPx()
                    )
                    drawLine(
                        color = pinColor,
                        start = px,
                        end = Offset(px.x, pillCenterY),
                        strokeWidth = 1.4.dp.toPx()
                    )
                    if (isSel) {
                        drawCircle(
                            color = PeakPinSelected.copy(alpha = 0.25f),
                            radius = 10.dp.toPx(),
                            center = px
                        )
                    }
                    drawCircle(color = Color.White, radius = (if (isSel) 5.5.dp else 4.2.dp).toPx(), center = px)
                    drawCircle(color = pinColor, radius = (if (isSel) 3.8.dp else 2.8.dp).toPx(), center = px)

                    // Label pill
                    drawContext.canvas.nativeCanvas.drawRoundRect(
                        pillLeft,
                        pillTop,
                        pillLeft + pillW,
                        pillTop + pillH,
                        5.dp.toPx(),
                        5.dp.toPx(),
                        if (isSel) peakPillSelectedPaint else peakPillBgPaint
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        pillLeft + padH,
                        pillTop + padV - fm.ascent,
                        peakTextPaint
                    )
                }
            }

            // 6. 3 linked draggable orange crosshair pins (Calibrate mode, inverse-scaled)
            if (isCalibrate) {
                val lMinStr = UvVisBandGapViewModel.formatBound(calibration.lambdaMinNm)
                val lMaxStr = UvVisBandGapViewModel.formatBound(calibration.lambdaMaxNm)
                val yMinStr = UvVisBandGapViewModel.formatYBound(calibration.yMin)
                val yMaxStr = UvVisBandGapViewModel.formatYBound(calibration.yMaxVal)

                drawCrosshairPin(
                    center = originPx,
                    label = "Origin ($lMinStr, $yMinStr)",
                    isSelected = selectedCorner == CalibrationCorner.ORIGIN,
                    invZoom = invZoom,
                    labelAbove = false,
                    alignRight = false,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = labelTextPaint,
                    pillPaint = if (selectedCorner == CalibrationCorner.ORIGIN) pillBgSelectedPaint else pillBgPaint
                )
                drawCrosshairPin(
                    center = xMaxPx,
                    label = "X-Max ($lMaxStr, $yMinStr)",
                    isSelected = selectedCorner == CalibrationCorner.X_MAX,
                    invZoom = invZoom,
                    labelAbove = false,
                    alignRight = true,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = labelTextPaint,
                    pillPaint = if (selectedCorner == CalibrationCorner.X_MAX) pillBgSelectedPaint else pillBgPaint
                )
                drawCrosshairPin(
                    center = yMaxPx,
                    label = "Y-Max ($lMinStr, $yMaxStr)",
                    isSelected = selectedCorner == CalibrationCorner.Y_MAX,
                    invZoom = invZoom,
                    labelAbove = true,
                    alignRight = false,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = labelTextPaint,
                    pillPaint = if (selectedCorner == CalibrationCorner.Y_MAX) pillBgSelectedPaint else pillBgPaint
                )
            }

            // 7. Precision circular Magnifier Loupe (~96.dp, 2.5× extra zoom) while actively dragging a node or pin
            val loupeTargetNorm: UvVisNormalizedPoint? = when {
                activelyDraggingNodeId != null -> controlNodes.firstOrNull { it.id == activelyDraggingNodeId }?.point
                activelyDraggingCorner != null -> when (activelyDraggingCorner) {
                    CalibrationCorner.ORIGIN -> calibration.origin
                    CalibrationCorner.X_MAX -> calibration.xMax
                    CalibrationCorner.Y_MAX -> calibration.yMax
                    null -> null
                }
                else -> null
            }

            if (loupeTargetNorm != null) {
                val loupeAccent = if (activelyDraggingNodeId != null) SelectedNodeAccent else CrosshairOrangeDark
                val fingerX = activeFingerPosPx?.x ?: normToScreen(loupeTargetNorm).x
                val placeOnRight = fingerX < size.width / 2f
                val dataPt = calibration.normalizedToData(loupeTargetNorm.u, loupeTargetNorm.v)
                val readout = dataPt?.let {
                    String.format(Locale.US, "%.1f nm · %.2f", it.wavelengthNm, it.yValue)
                } ?: ""

                drawMagnifierLoupe(
                    targetNorm = loupeTargetNorm,
                    placeOnRight = placeOnRight,
                    imageBitmap = imageBitmap,
                    baseWidth = baseWidth,
                    baseHeight = baseHeight,
                    currentZoom = zoomScale,
                    splinePoints = splinePoints,
                    nodes = controlNodes,
                    calibration = calibration,
                    isCalibrateMode = isCalibrate,
                    accentColor = loupeAccent,
                    readoutText = readout,
                    badgePaint = loupeBadgePaint,
                    badgeBgPaint = loupeBadgeBgPaint
                )
            }
        }
    }
}

private fun DrawScope.drawMagnifierLoupe(
    targetNorm: UvVisNormalizedPoint,
    placeOnRight: Boolean,
    imageBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    baseWidth: Float,
    baseHeight: Float,
    currentZoom: Float,
    splinePoints: List<UvVisNormalizedPoint>,
    nodes: List<UvVisControlNode>,
    calibration: UvVisCalibration2D,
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

    fun normToLoupe(p: UvVisNormalizedPoint): Offset {
        return Offset(
            x = loupeCenter.x + (p.u - targetNorm.u) * magW,
            y = loupeCenter.y + (p.v - targetNorm.v) * magH
        )
    }

    val clipCircle = Path().apply {
        addOval(Rect(center = loupeCenter, radius = loupeRadius))
    }

    // Soft outer shadow ring
    drawCircle(
        color = Color.Black.copy(alpha = 0.25f),
        radius = loupeRadius + 3.dp.toPx(),
        center = Offset(cx, cy + 2.dp.toPx())
    )

    clipPath(clipCircle) {
        drawCircle(color = Color.White, radius = loupeRadius, center = loupeCenter)

        // Magnified spectrum bitmap
        if (imageBitmap != null) {
            val tl = normToLoupe(UvVisNormalizedPoint(0f, 0f))
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                dstSize = IntSize(magW.roundToInt().coerceAtLeast(1), magH.roundToInt().coerceAtLeast(1))
            )
        }

        // Magnified calibration axes (in Calibrate mode)
        if (isCalibrateMode) {
            val o = normToLoupe(calibration.origin)
            val xm = normToLoupe(calibration.xMax)
            val ym = normToLoupe(calibration.yMax)
            drawLine(color = CrosshairOrange, start = o, end = xm, strokeWidth = 1.8.dp.toPx())
            drawLine(color = CrosshairOrange, start = o, end = ym, strokeWidth = 1.8.dp.toPx())
        }

        // Magnified spline overlay (in Adjust mode)
        if (!isCalibrateMode && splinePoints.size >= 2) {
            val path = Path().apply {
                splinePoints.forEachIndexed { idx, pt ->
                    val lp = normToLoupe(pt)
                    if (idx == 0) moveTo(lp.x, lp.y) else lineTo(lp.x, lp.y)
                }
            }
            drawPath(
                path = path,
                color = Color.White.copy(alpha = 0.8f),
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = path,
                color = TraceCyan,
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            nodes.forEach { node ->
                val np = normToLoupe(node.point)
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

        // Razor-thin central crosshair at exact target point
        val crossArm = 14.dp.toPx()
        drawLine(
            color = Color.White.copy(alpha = 0.9f),
            start = Offset(loupeCenter.x - crossArm, loupeCenter.y),
            end = Offset(loupeCenter.x + crossArm, loupeCenter.y),
            strokeWidth = 2.4.dp.toPx()
        )
        drawLine(
            color = Color.White.copy(alpha = 0.9f),
            start = Offset(loupeCenter.x, loupeCenter.y - crossArm),
            end = Offset(loupeCenter.x, loupeCenter.y + crossArm),
            strokeWidth = 2.4.dp.toPx()
        )
        drawLine(
            color = accentColor,
            start = Offset(loupeCenter.x - crossArm, loupeCenter.y),
            end = Offset(loupeCenter.x + crossArm, loupeCenter.y),
            strokeWidth = 1.1.dp.toPx()
        )
        drawLine(
            color = accentColor,
            start = Offset(loupeCenter.x, loupeCenter.y - crossArm),
            end = Offset(loupeCenter.x, loupeCenter.y + crossArm),
            strokeWidth = 1.1.dp.toPx()
        )
        drawCircle(color = accentColor, radius = 2.2.dp.toPx(), center = loupeCenter)
    }

    // Crisp dual rim
    drawCircle(
        color = Color.White,
        radius = loupeRadius,
        center = loupeCenter,
        style = Stroke(width = 3.5.dp.toPx())
    )
    drawCircle(
        color = accentColor,
        radius = loupeRadius + 1.5.dp.toPx(),
        center = loupeCenter,
        style = Stroke(width = 1.8.dp.toPx())
    )

    // Compact readout pill anchored cleanly right beneath the loupe
    if (readoutText.isNotEmpty()) {
        val tw = badgePaint.measureText(readoutText)
        val pillW = tw + 14.dp.toPx()
        val pillH = 18.dp.toPx()
        val left = (cx - pillW / 2f).coerceIn(4.dp.toPx(), (size.width - pillW - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
        val top = (cy + loupeRadius + 5.dp.toPx()).coerceAtMost(size.height - pillH - 2.dp.toPx())
        drawContext.canvas.nativeCanvas.drawRoundRect(
            left,
            top,
            left + pillW,
            top + pillH,
            pillH / 2f,
            pillH / 2f,
            badgeBgPaint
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

private fun DrawScope.drawCrosshairPin(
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

    drawCircle(
        color = CrosshairOrange.copy(alpha = if (isSelected) 0.28f else 0.15f),
        radius = outerRadius,
        center = center
    )
    drawLine(
        color = Color.White,
        start = Offset(center.x - tickLen, center.y),
        end = Offset(center.x + tickLen, center.y),
        strokeWidth = crossW * 2f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color.White,
        start = Offset(center.x, center.y - tickLen),
        end = Offset(center.x, center.y + tickLen),
        strokeWidth = crossW * 2f,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.88f),
        radius = ringRadius,
        center = center
    )
    drawCircle(
        color = if (isSelected) CrosshairOrangeDark else CrosshairOrange,
        radius = ringRadius,
        center = center,
        style = Stroke(width = strokeW)
    )
    drawLine(
        color = if (isSelected) CrosshairOrangeDark else CrosshairOrange,
        start = Offset(center.x - tickLen, center.y),
        end = Offset(center.x + tickLen, center.y),
        strokeWidth = crossW,
        cap = StrokeCap.Round
    )
    drawLine(
        color = if (isSelected) CrosshairOrangeDark else CrosshairOrange,
        start = Offset(center.x, center.y - tickLen),
        end = Offset(center.x, center.y + tickLen),
        strokeWidth = crossW,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = CrosshairOrangeDark,
        radius = (2.4.dp.toPx() * invZoom).coerceAtLeast(1.1.dp.toPx()),
        center = center
    )

    val padH = 5.5.dp.toPx()
    val padV = 3.dp.toPx()
    val textW = textPaint.measureText(label)
    val fm = textPaint.fontMetrics
    val textH = fm.descent - fm.ascent
    val pillW = textW + padH * 2f
    val pillH = textH + padV * 2f

    val rawLeft = if (alignRight) center.x - pillW else center.x - 10.dp.toPx()
    val rawTop = if (labelAbove) {
        center.y - outerRadius - pillH - 4.dp.toPx()
    } else {
        center.y + outerRadius + 4.dp.toPx()
    }

    val clampedLeft = rawLeft.coerceIn(4.dp.toPx(), (canvasW - pillW - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
    val clampedTop = rawTop.coerceIn(4.dp.toPx(), (canvasH - pillH - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))

    val cornerR = 6.dp.toPx()
    drawContext.canvas.nativeCanvas.drawRoundRect(
        clampedLeft,
        clampedTop,
        clampedLeft + pillW,
        clampedTop + pillH,
        cornerR,
        cornerR,
        pillPaint
    )
    val baselineY = clampedTop + padV - fm.ascent
    drawContext.canvas.nativeCanvas.drawText(
        label,
        clampedLeft + padH,
        baselineY,
        textPaint
    )
}
