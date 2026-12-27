package com.example.ui.calculators.physical.kissinger

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

@Stable
class TgaViewportState(
    val minZoom: Float = 1f,
    val maxZoom: Float = 6f
) {
    var scale by mutableFloatStateOf(1f)
        private set
    var offsetX by mutableFloatStateOf(0f)
        private set
    var offsetY by mutableFloatStateOf(0f)
        private set

    fun zoomBy(factor: Float, canvasSize: IntSize, pivot: Offset = Offset(canvasSize.width / 2f, canvasSize.height / 2f)) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return
        val newScale = (scale * factor).coerceIn(minZoom, maxZoom)
        val actualFactor = newScale / scale
        val cx = canvasSize.width / 2f
        val cy = canvasSize.height / 2f
        val px = pivot.x - cx
        val py = pivot.y - cy
        offsetX = px - (px - offsetX) * actualFactor
        offsetY = py - (py - offsetY) * actualFactor
        scale = newScale
        clampOffsets(canvasSize)
    }

    fun panBy(delta: Offset, canvasSize: IntSize) {
        if (scale <= 1.001f) {
            offsetX = 0f
            offsetY = 0f
            return
        }
        offsetX += delta.x
        offsetY += delta.y
        clampOffsets(canvasSize)
    }

    fun reset() {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
    }

    private fun clampOffsets(canvasSize: IntSize) {
        val maxX = (canvasSize.width * (scale - 1f)) * 0.5f
        val maxY = (canvasSize.height * (scale - 1f)) * 0.5f
        offsetX = offsetX.coerceIn(-maxX, maxX)
        offsetY = offsetY.coerceIn(-maxY, maxY)
    }

    fun viewToContent(viewPoint: Offset, canvasSize: IntSize): Offset {
        val cx = canvasSize.width / 2f
        val cy = canvasSize.height / 2f
        return Offset(
            x = (viewPoint.x - cx - offsetX) / scale + cx,
            y = (viewPoint.y - cy - offsetY) / scale + cy
        )
    }
}

@Composable
fun rememberTgaViewportState(): TgaViewportState = remember { TgaViewportState() }

private data class TgaActiveDrag(
    val label: String,
    val normPoint: TgaNormPoint,
    val accentColor: Color,
    val pointerViewPos: Offset
)

private val ColorOrigin = Color(0xFF0F766E)
private val ColorXMax = Color(0xFF2563EB)
private val ColorYMax = Color(0xFF7C3AED)
private val SelectedNodeAccent = Color(0xFFD81B60)

@Composable
fun TgaDigitizerCanvas(
    bitmap: Bitmap?,
    calibration: TgaCalibration2D,
    curves: List<TgaCurve>,
    activeCurveId: String,
    toolMode: TgaToolMode,
    viewport: TgaViewportState,
    isZoomPanLocked: Boolean,
    onCanvasSizeChanged: (IntSize) -> Unit,
    onUpdateCorner: (TgaCalCorner, TgaNormPoint) -> Unit,
    onCommitTraceStroke: (List<TgaNormPoint>) -> Unit,
    onBeginNodeEditUndo: () -> Unit,
    onMoveTracePoint: (String, TgaNormPoint, Boolean) -> Unit,
    onInsertTracePoint: (TgaNormPoint) -> Boolean,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 24.dp.toPx() }
    val minHitRadiusPx = with(density) { 15.dp.toPx() }
    val dragSlopPx = with(density) { 7.dp.toPx() }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var activeDrag by remember { mutableStateOf<TgaActiveDrag?>(null) }
    var draggingNodeId by remember { mutableStateOf<String?>(null) }
    var selectedNodeId by remember { mutableStateOf<String?>(null) }
    var liveTraceStroke by remember { mutableStateOf<List<TgaNormPoint>>(emptyList()) }

    val latestCal by rememberUpdatedState(calibration)
    val latestCurves by rememberUpdatedState(curves)
    val latestActiveCurveId by rememberUpdatedState(activeCurveId)
    val latestToolMode by rememberUpdatedState(toolMode)
    val latestLocked by rememberUpdatedState(isZoomPanLocked)
    val latestOnCorner by rememberUpdatedState(onUpdateCorner)
    val latestOnCommitStroke by rememberUpdatedState(onCommitTraceStroke)
    val latestOnBeginUndo by rememberUpdatedState(onBeginNodeEditUndo)
    val latestOnMovePoint by rememberUpdatedState(onMoveTracePoint)
    val latestOnInsertPoint by rememberUpdatedState(onInsertTracePoint)

    // Precompute smooth Fritsch–Carlson monotone splines for all curves
    val curveSplines = remember(curves) {
        curves.associate { curve ->
            val norms = curve.points.map { TgaNormPoint(it.nx, it.ny) }
            curve.id to TgaKineticsSplineEngine.evaluateMonotoneCubicSpline(norms, samplesPerSegment = 18)
        }
    }

    fun imageRectFor(size: IntSize): Rect {
        if (size.width <= 0 || size.height <= 0) return Rect.Zero
        val imgW = (bitmap?.width ?: TgaSampleGenerator.WIDTH_PX).toFloat()
        val imgH = (bitmap?.height ?: TgaSampleGenerator.HEIGHT_PX).toFloat()
        val scale = min(size.width / imgW, size.height / imgH)
        val drawW = imgW * scale
        val drawH = imgH * scale
        val left = (size.width - drawW) * 0.5f
        val top = (size.height - drawH) * 0.5f
        return Rect(Offset(left, top), Size(drawW, drawH))
    }

    fun normToContent(pt: TgaNormPoint, rect: Rect): Offset =
        Offset(rect.left + pt.x.toFloat() * rect.width, rect.top + pt.y.toFloat() * rect.height)

    fun contentToNorm(pt: Offset, rect: Rect): TgaNormPoint {
        val nx = ((pt.x - rect.left) / rect.width.coerceAtLeast(1f)).toDouble().coerceIn(0.0, 1.0)
        val ny = ((pt.y - rect.top) / rect.height.coerceAtLeast(1f)).toDouble().coerceIn(0.0, 1.0)
        return TgaNormPoint(nx, ny)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clipToBounds()
            .background(Color(0xFFF1F5F9))
            .onSizeChanged {
                canvasSize = it
                onCanvasSizeChanged(it)
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val rect = imageRectFor(canvasSize)
                    if (rect.width <= 1f || rect.height <= 1f) return@awaitEachGesture

                    val contentDown = viewport.viewToContent(down.position, canvasSize)
                    val contentHitR = (hitRadiusPx / viewport.scale.coerceAtLeast(1f))
                        .coerceAtLeast(minHitRadiusPx / viewport.scale.coerceAtLeast(1f))
                    val cal = latestCal
                    val mode = latestToolMode
                    val activeCurve = latestCurves.firstOrNull { it.id == latestActiveCurveId }

                    var grabbedCorner: TgaCalCorner? = null
                    var grabbedNodeId: String? = null
                    var grabOffsetContent = Offset.Zero
                    var isTracing = false
                    var adjustBgOrTap = false

                    when (mode) {
                        TgaToolMode.CALIBRATE -> {
                            val candidates = listOf(
                                TgaCalCorner.ORIGIN to normToContent(cal.origin, rect),
                                TgaCalCorner.X_MAX to normToContent(cal.xMax, rect),
                                TgaCalCorner.Y_MAX to normToContent(cal.yMax, rect)
                            )
                            val nearest = candidates.minByOrNull { hypot(it.second.x - contentDown.x, it.second.y - contentDown.y) }
                            if (nearest != null && hypot(nearest.second.x - contentDown.x, nearest.second.y - contentDown.y) <= contentHitR) {
                                grabbedCorner = nearest.first
                                grabOffsetContent = nearest.second - contentDown
                            }
                        }

                        TgaToolMode.TRACE -> {
                            // 1-finger drag continuously traces the active β curve
                            isTracing = true
                            val startNorm = contentToNorm(contentDown, rect)
                            liveTraceStroke = listOf(startNorm)
                        }

                        TgaToolMode.ADJUST -> {
                            if (activeCurve != null) {
                                val nearestNode = activeCurve.points.minByOrNull { p ->
                                    val c = normToContent(TgaNormPoint(p.nx, p.ny), rect)
                                    hypot(c.x - contentDown.x, c.y - contentDown.y)
                                }
                                if (nearestNode != null) {
                                    val c = normToContent(TgaNormPoint(nearestNode.nx, nearestNode.ny), rect)
                                    if (hypot(c.x - contentDown.x, c.y - contentDown.y) <= contentHitR) {
                                        grabbedNodeId = nearestNode.id
                                        selectedNodeId = nearestNode.id
                                        draggingNodeId = nearestNode.id
                                        grabOffsetContent = c - contentDown
                                        latestOnBeginUndo()
                                    } else {
                                        adjustBgOrTap = true
                                    }
                                } else {
                                    adjustBgOrTap = true
                                }
                            }
                        }
                    }

                    val startPos = down.position
                    var movedBeyondSlop = false
                    var multiTouch = false
                    var lastNodeNorm: TgaNormPoint? = null

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            // 2-finger pinch-to-zoom & pan always active across all modes
                            if (isTracing) {
                                isTracing = false
                                liveTraceStroke = emptyList()
                            }
                            multiTouch = true
                            activeDrag = null
                            draggingNodeId = null
                            grabbedCorner = null
                            grabbedNodeId = null
                            if (!latestLocked) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = pressed.fold(Offset.Zero) { acc, c -> acc + c.position } / pressed.size.toFloat()
                                if (zoom != 1f) viewport.zoomBy(zoom, canvasSize, centroid)
                                if (pan != Offset.Zero) viewport.panBy(pan, canvasSize)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                            continue
                        }

                        val change = pressed.first()
                        val distFromStart = hypot(change.position.x - startPos.x, change.position.y - startPos.y)
                        if (distFromStart > dragSlopPx) movedBeyondSlop = true

                        if (isTracing) {
                            val norm = contentToNorm(viewport.viewToContent(change.position, canvasSize), rect)
                            val prev = liveTraceStroke.lastOrNull()
                            if (prev == null || hypot(norm.x - prev.x, norm.y - prev.y) >= 0.003) {
                                liveTraceStroke = liveTraceStroke + norm
                            }
                            change.consume()
                        } else if (grabbedCorner != null) {
                            val norm = contentToNorm(viewport.viewToContent(change.position, canvasSize) + grabOffsetContent, rect)
                            latestOnCorner(grabbedCorner, norm)
                            val accent = when (grabbedCorner) {
                                TgaCalCorner.ORIGIN -> ColorOrigin
                                TgaCalCorner.X_MAX -> ColorXMax
                                TgaCalCorner.Y_MAX -> ColorYMax
                            }
                            val dataPt = latestCal.normToData(norm.x, norm.y)
                            val label = dataPt?.let {
                                String.format(Locale.US, "%.0f · %.1f", it.first, it.second)
                            } ?: grabbedCorner.label
                            activeDrag = TgaActiveDrag(label, norm, accent, change.position)
                            change.consume()
                        } else if (grabbedNodeId != null && activeCurve != null) {
                            val norm = contentToNorm(viewport.viewToContent(change.position, canvasSize) + grabOffsetContent, rect)
                            lastNodeNorm = norm
                            latestOnMovePoint(grabbedNodeId, norm, false)
                            val dataPt = latestCal.normToData(norm.x, norm.y)
                            val label = dataPt?.let {
                                String.format(Locale.US, "%.0f · %.1f", it.first, it.second)
                            } ?: "${activeCurve.betaText}°/m"
                            activeDrag = TgaActiveDrag(label, norm, SelectedNodeAccent, change.position)
                            change.consume()
                        } else if (movedBeyondSlop && !latestLocked && viewport.scale > 1.001f) {
                            val pan = event.calculatePan()
                            if (pan != Offset.Zero) {
                                viewport.panBy(pan, canvasSize)
                                change.consume()
                            }
                        }
                    }

                    // Finalize gesture on finger lift
                    val finishedStroke = liveTraceStroke
                    liveTraceStroke = emptyList()
                    activeDrag = null
                    draggingNodeId = null

                    if (!multiTouch) {
                        if (isTracing && finishedStroke.size >= 2) {
                            latestOnCommitStroke(finishedStroke)
                        } else if (grabbedNodeId != null && lastNodeNorm != null) {
                            latestOnMovePoint(grabbedNodeId, lastNodeNorm, true)
                        } else if (adjustBgOrTap && !movedBeyondSlop) {
                            val tapNorm = contentToNorm(contentDown, rect)
                            val inserted = latestOnInsertPoint(tapNorm)
                            if (!inserted) selectedNodeId = null
                        }
                    }
                }
            }
            .testTag("tga_digitizer_canvas")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rect = imageRectFor(canvasSize)
            if (rect.width <= 1f || rect.height <= 1f) return@Canvas
            val invScale = 1f / viewport.scale.coerceAtLeast(1f)

            withTransform({
                val cx = size.width / 2f
                val cy = size.height / 2f
                translate(left = cx + viewport.offsetX, top = cy + viewport.offsetY)
                scale(scaleX = viewport.scale, scaleY = viewport.scale, pivot = Offset.Zero)
                translate(left = -cx, top = -cy)
            }) {
                if (imageBitmap != null) {
                    drawImage(
                        image = imageBitmap,
                        dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                        dstSize = IntSize(rect.width.roundToInt(), rect.height.roundToInt())
                    )
                }

                // Subtle calibrated affine grid
                drawCalibratedGrid(calibration, rect, invScale)

                // Inactive β curves rendered faintly with smooth monotone splines (no nodes)
                curves.forEach { curve ->
                    if (curve.id != activeCurveId && curve.points.size >= 2) {
                        val spline = curveSplines[curve.id].orEmpty()
                        drawSmoothBetaCurve(
                            splinePoints = spline,
                            rect = rect,
                            invScale = invScale,
                            color = Color(curve.colorHex).copy(alpha = 0.34f),
                            strokeWidthDp = 1.9f,
                            drawHalo = false
                        )
                    }
                }

                // Active β curve rendered crisply on top using Fritsch–Carlson monotone cubic spline
                val activeCurve = curves.firstOrNull { it.id == activeCurveId }
                if (activeCurve != null && activeCurve.points.size >= 2) {
                    val spline = curveSplines[activeCurve.id].orEmpty()
                    val curveAlpha = when (toolMode) {
                        TgaToolMode.ADJUST -> 0.96f
                        TgaToolMode.TRACE -> if (liveTraceStroke.isNotEmpty()) 0.25f else 0.92f
                        TgaToolMode.CALIBRATE -> 0.45f
                    }
                    drawSmoothBetaCurve(
                        splinePoints = spline,
                        rect = rect,
                        invScale = invScale,
                        color = Color(activeCurve.colorHex).copy(alpha = curveAlpha),
                        strokeWidthDp = 2.8f,
                        drawHalo = true,
                        haloAlpha = curveAlpha * 0.85f
                    )
                }

                // Live continuous freehand trace stroke (Trace mode)
                if (liveTraceStroke.size >= 2) {
                    val activeColor = activeCurve?.let { Color(it.colorHex) } ?: ColorOrigin
                    val livePath = Path().apply {
                        liveTraceStroke.forEachIndexed { idx, p ->
                            val s = normToContent(p, rect)
                            if (idx == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
                        }
                    }
                    drawPath(
                        path = livePath,
                        color = Color.White.copy(alpha = 0.88f),
                        style = Stroke(
                            width = (6.0.dp.toPx() * invScale).coerceAtLeast(2.2.dp.toPx()),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    drawPath(
                        path = livePath,
                        color = activeColor,
                        style = Stroke(
                            width = (3.2.dp.toPx() * invScale).coerceAtLeast(1.2.dp.toPx()),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Hollow circular node handles ONLY in Adjust mode for the active β curve (UV-Vis style)
                if (toolMode == TgaToolMode.ADJUST && activeCurve != null && activeCurve.points.isNotEmpty()) {
                    val ringColor = Color(activeCurve.colorHex)
                    val nodeR = (6.0.dp.toPx() * invScale).coerceAtLeast(2.4.dp.toPx())
                    val selNodeR = (7.4.dp.toPx() * invScale).coerceAtLeast(3.1.dp.toPx())
                    val strokeW = (2.1.dp.toPx() * invScale).coerceAtLeast(0.85.dp.toPx())
                    val selStrokeW = (2.6.dp.toPx() * invScale).coerceAtLeast(1.05.dp.toPx())
                    val haloR = (14.dp.toPx() * invScale).coerceAtLeast(6.5.dp.toPx())
                    val dotR = (2.3.dp.toPx() * invScale).coerceAtLeast(1.0.dp.toPx())

                    activeCurve.points.forEach { node ->
                        val center = normToContent(TgaNormPoint(node.nx, node.ny), rect)
                        val isSelected = node.id == selectedNodeId
                        val isDragging = node.id == draggingNodeId

                        if (isDragging) {
                            val dash = PathEffect.dashPathEffect(floatArrayOf(6f * invScale, 6f * invScale))
                            drawLine(SelectedNodeAccent.copy(alpha = 0.6f), Offset(rect.left, center.y), Offset(rect.right, center.y), 0.9.dp.toPx() * invScale, pathEffect = dash)
                            drawLine(SelectedNodeAccent.copy(alpha = 0.6f), Offset(center.x, rect.top), Offset(center.x, rect.bottom), 0.9.dp.toPx() * invScale, pathEffect = dash)
                        }

                        if (isSelected) {
                            drawCircle(SelectedNodeAccent.copy(alpha = 0.22f), radius = haloR, center = center)
                        }
                        val r = if (isSelected) selNodeR else nodeR
                        drawCircle(Color.White.copy(alpha = 0.94f), radius = r, center = center)
                        drawCircle(
                            color = if (isSelected) SelectedNodeAccent else ringColor,
                            radius = r,
                            center = center,
                            style = Stroke(width = if (isSelected) selStrokeW else strokeW)
                        )
                        if (isSelected) {
                            drawCircle(SelectedNodeAccent, radius = dotR, center = center)
                        }
                    }
                }

                // 2D calibration crosshairs
                val calAlpha = if (toolMode == TgaToolMode.CALIBRATE) 1f else 0.42f
                drawCrosshair(normToContent(calibration.origin, rect), ColorOrigin.copy(alpha = calAlpha), invScale, toolMode == TgaToolMode.CALIBRATE)
                drawCrosshair(normToContent(calibration.xMax, rect), ColorXMax.copy(alpha = calAlpha), invScale, toolMode == TgaToolMode.CALIBRATE)
                drawCrosshair(normToContent(calibration.yMax, rect), ColorYMax.copy(alpha = calAlpha), invScale, toolMode == TgaToolMode.CALIBRATE)
            }
        }

        // Circular Magnifier Loupe (~96.dp, 2.5×) pinned in opposite upper corner during drag
        activeDrag?.let { drag ->
            val alignLeft = drag.pointerViewPos.x > canvasSize.width * 0.5f
            val loupeSize = 96.dp
            val loupeAlign = if (alignLeft) Alignment.TopStart else Alignment.TopEnd
            val activeCurve = curves.firstOrNull { it.id == activeCurveId }
            val activeSpline = activeCurve?.let { curveSplines[it.id].orEmpty() }.orEmpty()

            Box(
                modifier = Modifier
                    .align(loupeAlign)
                    .padding(10.dp)
                    .size(loupeSize)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val clipCircle = Path().apply {
                        addOval(Rect(Offset.Zero, size))
                    }
                    val loupeZoom = (viewport.scale * 2.5f).coerceAtLeast(2.5f)
                    val imgRect = imageRectFor(canvasSize)
                    val targetContentX = imgRect.left + drag.normPoint.x.toFloat() * imgRect.width
                    val targetContentY = imgRect.top + drag.normPoint.y.toFloat() * imgRect.height

                    clipPath(clipCircle) {
                        drawRect(Color(0xFFF8FAFC))
                        withTransform({
                            translate(left = center.x, top = center.y)
                            scale(scaleX = loupeZoom, scaleY = loupeZoom, pivot = Offset.Zero)
                            translate(left = -targetContentX, top = -targetContentY)
                        }) {
                            if (imageBitmap != null) {
                                drawImage(
                                    image = imageBitmap,
                                    dstOffset = IntOffset(imgRect.left.roundToInt(), imgRect.top.roundToInt()),
                                    dstSize = IntSize(imgRect.width.roundToInt(), imgRect.height.roundToInt())
                                )
                            }
                            if (toolMode == TgaToolMode.ADJUST && activeCurve != null && activeSpline.size >= 2) {
                                drawSmoothBetaCurve(
                                    splinePoints = activeSpline,
                                    rect = imgRect,
                                    invScale = 1f / loupeZoom,
                                    color = Color(activeCurve.colorHex),
                                    strokeWidthDp = 2.0f,
                                    drawHalo = false
                                )
                            }
                        }
                        // Crisp crosshair inside loupe
                        drawLine(drag.accentColor, Offset(center.x - 12.dp.toPx(), center.y), Offset(center.x + 12.dp.toPx(), center.y), 1.5.dp.toPx())
                        drawLine(drag.accentColor, Offset(center.x, center.y - 12.dp.toPx()), Offset(center.x, center.y + 12.dp.toPx()), 1.5.dp.toPx())
                        drawCircle(drag.accentColor, radius = 3.5.dp.toPx(), center = center, style = Stroke(1.4.dp.toPx()))
                    }
                    drawCircle(drag.accentColor, radius = r - 1.5.dp.toPx(), center = center, style = Stroke(2.8.dp.toPx()))
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xE00F172A),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp)
                ) {
                    Text(
                        text = drag.label,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawCalibratedGrid(
    cal: TgaCalibration2D,
    rect: Rect,
    invScale: Float
) {
    fun pt(fx: Double, fy: Double): Offset {
        val nx = cal.origin.x + fx * (cal.xMax.x - cal.origin.x) + fy * (cal.yMax.x - cal.origin.x)
        val ny = cal.origin.y + fx * (cal.xMax.y - cal.origin.y) + fy * (cal.yMax.y - cal.origin.y)
        return Offset(rect.left + nx.toFloat() * rect.width, rect.top + ny.toFloat() * rect.height)
    }

    val gridColor = Color(0xFF0F766E).copy(alpha = 0.22f)
    val dash = PathEffect.dashPathEffect(floatArrayOf(8f * invScale, 8f * invScale))
    for (k in 0..4) {
        val f = k / 4.0
        drawLine(gridColor, pt(f, 0.0), pt(f, 1.0), strokeWidth = 1.dp.toPx() * invScale, pathEffect = if (k in 1..3) dash else null)
        drawLine(gridColor, pt(0.0, f), pt(1.0, f), strokeWidth = 1.dp.toPx() * invScale, pathEffect = if (k in 1..3) dash else null)
    }
}

private fun DrawScope.drawSmoothBetaCurve(
    splinePoints: List<TgaNormPoint>,
    rect: Rect,
    invScale: Float,
    color: Color,
    strokeWidthDp: Float,
    drawHalo: Boolean,
    haloAlpha: Float = 0.8f
) {
    if (splinePoints.size < 2) return
    val path = Path().apply {
        splinePoints.forEachIndexed { idx, p ->
            val off = Offset(rect.left + p.x.toFloat() * rect.width, rect.top + p.y.toFloat() * rect.height)
            if (idx == 0) moveTo(off.x, off.y) else lineTo(off.x, off.y)
        }
    }
    val strokePx = (strokeWidthDp.dp.toPx() * invScale).coerceAtLeast(1.0.dp.toPx())
    if (drawHalo) {
        drawPath(
            path = path,
            color = Color.White.copy(alpha = haloAlpha),
            style = Stroke(width = (strokePx * 1.9f).coerceAtLeast(2.0.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawCrosshair(
    center: Offset,
    color: Color,
    invScale: Float,
    emphasized: Boolean
) {
    val arm = (if (emphasized) 16.dp.toPx() else 10.dp.toPx()) * invScale
    val r = (if (emphasized) 7.dp.toPx() else 4.5.dp.toPx()) * invScale
    val strokeW = (if (emphasized) 2.2.dp.toPx() else 1.4.dp.toPx()) * invScale
    drawLine(color, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y), strokeW)
    drawLine(color, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), strokeW)
    drawCircle(Color.White, radius = r + 1.2.dp.toPx() * invScale, center = center, style = Stroke(2.dp.toPx() * invScale))
    drawCircle(color, radius = r, center = center, style = Stroke(strokeW))
}
