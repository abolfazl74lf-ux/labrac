package com.example.ui.calculators.voltammetry

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.nativeCanvas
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
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Stable
class CvViewportState(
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
        val newOffsetX = px - (px - offsetX) * actualFactor
        val newOffsetY = py - (py - offsetY) * actualFactor
        scale = newScale
        offsetX = newOffsetX
        offsetY = newOffsetY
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

    fun contentToView(contentPoint: Offset, canvasSize: IntSize): Offset {
        val cx = canvasSize.width / 2f
        val cy = canvasSize.height / 2f
        return Offset(
            x = (contentPoint.x - cx) * scale + cx + offsetX,
            y = (contentPoint.y - cy) * scale + cy + offsetY
        )
    }
}

@Composable
fun rememberCvViewportState(): CvViewportState = remember { CvViewportState() }

private data class CvActiveDrag(
    val label: String,
    val normPoint: CvNormPoint,
    val accentColor: Color,
    val pointerViewPos: Offset
)

private val ColorOrigin = Color(0xFF0F766E)
private val ColorXMax = Color(0xFF2563EB)
private val ColorYMax = Color(0xFF7C3AED)
private val ColorTrace = Color(0xFF4F46E5)
private val ColorTraceBright = Color(0xFF6366F1)
private val ColorSelectedNode = Color(0xFFD81B60)
private val ColorEpa = Color(0xFFEA580C)
private val ColorEpc = Color(0xFF0284C7)
private val ColorBlA = Color(0xFF64748B)
private val ColorBlC = Color(0xFF9333EA)

fun cvPeakColor(kind: CvPeakKind): Color = when (kind) {
    CvPeakKind.ANODIC_PEAK -> ColorEpa
    CvPeakKind.CATHODIC_PEAK -> ColorEpc
    CvPeakKind.ANODIC_BASELINE -> ColorBlA
    CvPeakKind.CATHODIC_BASELINE -> ColorBlC
}

@Composable
fun CvDigitizerCanvas(
    bitmap: Bitmap?,
    profile: VoltammetryScanProfile,
    toolMode: CvToolMode,
    activePeakKind: CvPeakKind,
    selectedCorner: CvCalibrationCorner?,
    selectedNodeId: String?,
    selectedPeakId: String?,
    viewport: CvViewportState,
    isZoomPanLocked: Boolean,
    onCanvasSizeChanged: (IntSize) -> Unit,
    onSelectCorner: (CvCalibrationCorner?) -> Unit,
    onUpdateCorner: (CvCalibrationCorner, CvNormPoint, Boolean) -> Unit,
    onBeginTraceUndo: () -> Unit,
    onCommitTraceStroke: (List<CvNormPoint>) -> Unit,
    onInsertTraceNode: (Int, CvNormPoint) -> Boolean,
    onSelectNode: (String?) -> Unit,
    onMoveTraceNode: (String, CvNormPoint, Boolean) -> Unit,
    onPlacePeakPin: (CvPeakKind, CvNormPoint) -> Unit,
    onSelectPeak: (String?) -> Unit,
    onMovePeakPin: (String, CvNormPoint, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 24.dp.toPx() }
    val minHitRadiusPx = with(density) { 15.dp.toPx() }
    val dragSlopPx = with(density) { 7.dp.toPx() }
    val loupeSizePx = with(density) { 96.dp.toPx() }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var activeDrag by remember { mutableStateOf<CvActiveDrag?>(null) }
    var draggingNodeId by remember { mutableStateOf<String?>(null) }
    var liveTraceStroke by remember { mutableStateOf<List<CvNormPoint>>(emptyList()) }

    val latestProfile by rememberUpdatedState(profile)
    val latestMode by rememberUpdatedState(toolMode)
    val latestPeakKind by rememberUpdatedState(activePeakKind)
    val latestLocked by rememberUpdatedState(isZoomPanLocked)
    val latestOnBeginTraceUndo by rememberUpdatedState(onBeginTraceUndo)
    val latestOnCommitTraceStroke by rememberUpdatedState(onCommitTraceStroke)
    val latestOnInsertTraceNode by rememberUpdatedState(onInsertTraceNode)

    // Precompute closed centripetal Catmull–Rom spline (α = 0.5) for smooth organic CV loops
    val closedSplineNorm = remember(profile.traceNodes) {
        if (profile.traceNodes.size >= 3) {
            VoltammetrySplineEngine.evaluateClosedCatmullRom(
                nodes = profile.traceNodes.map { it.point },
                totalTargetSamples = 240
            )
        } else {
            profile.traceNodes.map { it.point }
        }
    }

    fun computePlotRect(size: IntSize): Rect {
        val w = size.width.toFloat().coerceAtLeast(1f)
        val h = size.height.toFloat().coerceAtLeast(1f)
        val bmp = imageBitmap ?: return Rect(w * 0.04f, h * 0.06f, w * 0.96f, h * 0.94f)
        val imgAspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
        val boxAspect = w / h
        return if (imgAspect > boxAspect) {
            val drawW = w
            val drawH = w / imgAspect
            val top = (h - drawH) * 0.5f
            Rect(0f, top, drawW, top + drawH)
        } else {
            val drawH = h
            val drawW = h * imgAspect
            val left = (w - drawW) * 0.5f
            Rect(left, 0f, left + drawW, drawH)
        }
    }

    fun normToContent(p: CvNormPoint, rect: Rect): Offset =
        Offset(rect.left + p.u * rect.width, rect.top + p.v * rect.height)

    fun contentToNorm(pt: Offset, rect: Rect): CvNormPoint =
        CvNormPoint(
            u = ((pt.x - rect.left) / rect.width.coerceAtLeast(1f)).coerceIn(0f, 1f),
            v = ((pt.y - rect.top) / rect.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
        )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(290.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF8FAFC))
            .clipToBounds()
            .onSizeChanged { size ->
                canvasSize = size
                onCanvasSizeChanged(size)
            }
            .testTag("cv_digitizer_canvas")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val startView = firstDown.position
                    val rect = computePlotRect(canvasSize)
                    val startContent = viewport.viewToContent(startView, canvasSize)
                    val zNow = viewport.scale.coerceAtLeast(1f)
                    val hitRadiusContent = (hitRadiusPx / zNow).coerceAtLeast(minHitRadiusPx / zNow)
                    val p = latestProfile
                    val mode = latestMode

                    var hitCorner: CvCalibrationCorner? = null
                    var hitNodeId: String? = null
                    var hitPeakId: String? = null
                    var grabOffsetContent = Offset.Zero
                    var isTracing = false
                    var adjustBgOrTap = false

                    when (mode) {
                        CvToolMode.CALIBRATE -> {
                            val corners = listOf(
                                CvCalibrationCorner.ORIGIN to p.calibration.origin,
                                CvCalibrationCorner.X_MAX to p.calibration.xMax,
                                CvCalibrationCorner.Y_MAX to p.calibration.yMax
                            )
                            val best = corners
                                .map { (c, norm) ->
                                    val cPos = normToContent(norm, rect)
                                    Triple(c, cPos, hypot(startContent.x - cPos.x, startContent.y - cPos.y))
                                }
                                .minByOrNull { it.third }
                            if (best != null && best.third <= hitRadiusContent) {
                                hitCorner = best.first
                                grabOffsetContent = best.second - startContent
                                onSelectCorner(hitCorner)
                            }
                        }
                        CvToolMode.TRACE_LOOP -> {
                            // 1-finger drag continuously traces the closed CV loop
                            isTracing = true
                            liveTraceStroke = listOf(contentToNorm(startContent, rect))
                        }
                        CvToolMode.ADJUST -> {
                            val best = p.traceNodes
                                .map { node ->
                                    val cPos = normToContent(node.point, rect)
                                    Triple(node.id, cPos, hypot(startContent.x - cPos.x, startContent.y - cPos.y))
                                }
                                .minByOrNull { it.third }
                            if (best != null && best.third <= hitRadiusContent) {
                                hitNodeId = best.first
                                draggingNodeId = hitNodeId
                                grabOffsetContent = best.second - startContent
                                latestOnBeginTraceUndo()
                                onSelectNode(hitNodeId)
                            } else {
                                adjustBgOrTap = true
                            }
                        }
                        CvToolMode.PEAKS -> {
                            val best = p.peakPins
                                .map { pin ->
                                    val cPos = normToContent(pin.point, rect)
                                    Triple(pin, cPos, hypot(startContent.x - cPos.x, startContent.y - cPos.y))
                                }
                                .minByOrNull { it.third }
                            if (best != null && best.third <= hitRadiusContent) {
                                hitPeakId = best.first.id
                                grabOffsetContent = best.second - startContent
                                onSelectPeak(hitPeakId)
                            }
                        }
                    }

                    var isMultiTouch = false
                    var movedBeyondSlop = false
                    var draggingPin = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            if (isTracing) {
                                isTracing = false
                                liveTraceStroke = emptyList()
                            }
                            isMultiTouch = true
                            activeDrag = null
                            draggingNodeId = null
                            hitCorner = null
                            hitNodeId = null
                            hitPeakId = null
                            if (!latestLocked) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = pressed.fold(Offset.Zero) { acc, ch -> acc + ch.position } / pressed.size.toFloat()
                                if (abs(zoomChange - 1f) > 0.002f) {
                                    viewport.zoomBy(zoomChange, canvasSize, centroid)
                                }
                                if (panChange != Offset.Zero) {
                                    viewport.panBy(panChange, canvasSize)
                                }
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                            continue
                        }

                        val change = pressed.first()
                        val distFromStart = hypot(change.position.x - startView.x, change.position.y - startView.y)
                        if (distFromStart > dragSlopPx) movedBeyondSlop = true

                        if (isTracing) {
                            val norm = contentToNorm(viewport.viewToContent(change.position, canvasSize), rect)
                            val prev = liveTraceStroke.lastOrNull()
                            if (prev == null || hypot(norm.u - prev.u, norm.v - prev.v) >= 0.003f) {
                                liveTraceStroke = liveTraceStroke + norm
                            }
                            change.consume()
                        } else if (!isMultiTouch && (hitCorner != null || hitNodeId != null || hitPeakId != null)) {
                            draggingPin = true
                            val newContent = viewport.viewToContent(change.position, canvasSize) + grabOffsetContent
                            val norm = contentToNorm(newContent, rect)
                            when {
                                hitCorner != null -> {
                                    onUpdateCorner(hitCorner, norm, false)
                                    val color = when (hitCorner) {
                                        CvCalibrationCorner.ORIGIN -> ColorOrigin
                                        CvCalibrationCorner.X_MAX -> ColorXMax
                                        CvCalibrationCorner.Y_MAX -> ColorYMax
                                    }
                                    activeDrag = CvActiveDrag(hitCorner.label, norm, color, change.position)
                                }
                                hitNodeId != null -> {
                                    onMoveTraceNode(hitNodeId, norm, false)
                                    activeDrag = CvActiveDrag("Node", norm, ColorSelectedNode, change.position)
                                }
                                hitPeakId != null -> {
                                    val pk = latestProfile.peakPins.firstOrNull { it.id == hitPeakId }
                                    onMovePeakPin(hitPeakId, norm, false)
                                    activeDrag = CvActiveDrag(
                                        pk?.kind?.shortLabel ?: "Pin",
                                        norm,
                                        pk?.let { cvPeakColor(it.kind) } ?: ColorEpa,
                                        change.position
                                    )
                                }
                            }
                            change.consume()
                        } else if (!isMultiTouch && !latestLocked && viewport.scale > 1.001f && movedBeyondSlop) {
                            val pan = change.position - change.previousPosition
                            viewport.panBy(pan, canvasSize)
                            change.consume()
                        }
                    }

                    // Persist/finalize on finger lift
                    val finishedStroke = liveTraceStroke
                    liveTraceStroke = emptyList()
                    val lastDrag = activeDrag
                    activeDrag = null
                    draggingNodeId = null

                    if (!isMultiTouch) {
                        if (isTracing && finishedStroke.size >= 3) {
                            latestOnCommitTraceStroke(finishedStroke)
                        } else if (draggingPin && lastDrag != null) {
                            when {
                                hitCorner != null -> onUpdateCorner(hitCorner, lastDrag.normPoint, true)
                                hitNodeId != null -> onMoveTraceNode(hitNodeId, lastDrag.normPoint, true)
                                hitPeakId != null -> onMovePeakPin(hitPeakId, lastDrag.normPoint, true)
                            }
                        } else if (!movedBeyondSlop) {
                            val tapNorm = contentToNorm(startContent, rect)
                            when (mode) {
                                CvToolMode.ADJUST -> if (adjustBgOrTap) {
                                    val hit = VoltammetrySplineEngine.findClosedLoopInsertion(tapNorm, latestProfile.traceNodes)
                                    if (hit != null) {
                                        latestOnInsertTraceNode(hit.first, hit.second)
                                    } else {
                                        onSelectNode(null)
                                    }
                                }
                                CvToolMode.PEAKS -> if (hitPeakId == null) onPlacePeakPin(latestPeakKind, tapNorm)
                                else -> Unit
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rect = computePlotRect(IntSize(size.width.roundToInt(), size.height.roundToInt()))
            val cx = size.width / 2f
            val cy = size.height / 2f

            withTransform({
                translate(left = cx + viewport.offsetX, top = cy + viewport.offsetY)
                scale(scaleX = viewport.scale, scaleY = viewport.scale, pivot = Offset.Zero)
                translate(left = -cx, top = -cy)
            }) {
                drawSceneContent(
                    imageBitmap = imageBitmap,
                    plotRect = rect,
                    profile = profile,
                    closedSplineNorm = closedSplineNorm,
                    liveTraceStroke = liveTraceStroke,
                    toolMode = toolMode,
                    selectedCorner = selectedCorner,
                    selectedNodeId = selectedNodeId,
                    draggingNodeId = draggingNodeId,
                    selectedPeakId = selectedPeakId,
                    invScale = 1f / viewport.scale.coerceAtLeast(1f)
                )
            }

            activeDrag?.let { drag ->
                drawMagnifierLoupe(
                    drag = drag,
                    imageBitmap = imageBitmap,
                    plotRect = rect,
                    profile = profile,
                    closedSplineNorm = closedSplineNorm,
                    toolMode = toolMode,
                    selectedCorner = selectedCorner,
                    selectedNodeId = selectedNodeId,
                    selectedPeakId = selectedPeakId,
                    loupeDiameterPx = loupeSizePx,
                    baseZoom = viewport.scale
                )
            }
        }

        if (imageBitmap == null && profile.traceNodes.isEmpty() && liveTraceStroke.isEmpty()) {
            Surface(
                color = Color.White.copy(alpha = 0.90f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No CV Plot Loaded",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B)
                    )
                    Text(
                        text = "Tap Sample CV, Import Image, or Paste CSV above",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawSceneContent(
    imageBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    plotRect: Rect,
    profile: VoltammetryScanProfile,
    closedSplineNorm: List<CvNormPoint>,
    liveTraceStroke: List<CvNormPoint>,
    toolMode: CvToolMode,
    selectedCorner: CvCalibrationCorner?,
    selectedNodeId: String?,
    draggingNodeId: String?,
    selectedPeakId: String?,
    invScale: Float
) {
    drawRect(
        color = Color.White,
        topLeft = plotRect.topLeft,
        size = Size(plotRect.width, plotRect.height)
    )

    if (imageBitmap != null) {
        drawImage(
            image = imageBitmap,
            dstOffset = IntOffset(plotRect.left.roundToInt(), plotRect.top.roundToInt()),
            dstSize = IntSize(plotRect.width.roundToInt().coerceAtLeast(1), plotRect.height.roundToInt().coerceAtLeast(1))
        )
    }

    val cal = profile.calibration
    fun pt(norm: CvNormPoint): Offset =
        Offset(plotRect.left + norm.u * plotRect.width, plotRect.top + norm.v * plotRect.height)

    // Subtle calibrated affine grid overlay (4 x 4 divisions)
    val o = pt(cal.origin)
    val xEnd = pt(cal.xMax)
    val yEnd = pt(cal.yMax)
    val vx = xEnd - o
    val vy = yEnd - o
    val gridColor = if (toolMode == CvToolMode.CALIBRATE) {
        Color(0xFF0F766E).copy(alpha = 0.28f)
    } else {
        Color(0xFF64748B).copy(alpha = 0.14f)
    }
    val gridStroke = (1.1f * invScale).dp.toPx() * 0.45f
    val dashed = PathEffect.dashPathEffect(floatArrayOf(6f * invScale, 6f * invScale))
    for (k in 0..4) {
        val frac = k / 4f
        val isBorder = k == 0 || k == 4
        val alphaFactor = if (isBorder) 1.5f else 1f
        val strokeColor = gridColor.copy(alpha = (gridColor.alpha * alphaFactor).coerceAtMost(0.55f))
        val pe = if (isBorder) null else dashed
        drawLine(strokeColor, o + vx * frac, o + vx * frac + vy, strokeWidth = if (isBorder) gridStroke * 1.4f else gridStroke, pathEffect = pe)
        drawLine(strokeColor, o + vy * frac, o + vy * frac + vx, strokeWidth = if (isBorder) gridStroke * 1.4f else gridStroke, pathEffect = pe)
    }

    // Closed centripetal Catmull–Rom CV loop with subtle translucent interior fill (∮ I dE)
    if (closedSplineNorm.size >= 3) {
        val curveAlpha = when (toolMode) {
            CvToolMode.ADJUST -> 0.96f
            CvToolMode.TRACE_LOOP -> if (liveTraceStroke.isNotEmpty()) 0.25f else 0.92f
            CvToolMode.PEAKS -> 0.85f
            CvToolMode.CALIBRATE -> 0.48f
        }
        val fillPath = Path().apply {
            val first = pt(closedSplineNorm.first())
            moveTo(first.x, first.y)
            for (i in 1 until closedSplineNorm.size) {
                val p = pt(closedSplineNorm[i])
                lineTo(p.x, p.y)
            }
            close()
        }
        drawPath(fillPath, color = ColorTrace.copy(alpha = 0.14f * curveAlpha))
        val strokePx = (2.6.dp.toPx() * invScale).coerceAtLeast(1.0.dp.toPx())
        drawPath(
            path = fillPath,
            color = Color.White.copy(alpha = 0.82f * curveAlpha),
            style = Stroke(width = (strokePx * 1.85f).coerceAtLeast(1.8.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = fillPath,
            color = ColorTrace.copy(alpha = curveAlpha),
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    } else if (closedSplineNorm.size == 2) {
        drawLine(ColorTrace, pt(closedSplineNorm[0]), pt(closedSplineNorm[1]), strokeWidth = 2.4f * invScale)
    }

    // Live freehand CV closed-loop trace preview (NO node dots while tracing!)
    if (liveTraceStroke.size >= 2) {
        val livePath = Path().apply {
            val first = pt(liveTraceStroke.first())
            moveTo(first.x, first.y)
            for (i in 1 until liveTraceStroke.size) {
                val p = pt(liveTraceStroke[i])
                lineTo(p.x, p.y)
            }
        }
        if (liveTraceStroke.size >= 6) {
            val previewFill = Path().apply {
                addPath(livePath)
                close()
            }
            drawPath(previewFill, color = ColorTraceBright.copy(alpha = 0.12f))
        }
        drawPath(
            path = livePath,
            color = Color.White.copy(alpha = 0.88f),
            style = Stroke(width = (6.0.dp.toPx() * invScale).coerceAtLeast(2.2.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = livePath,
            color = ColorTraceBright,
            style = Stroke(width = (3.2.dp.toPx() * invScale).coerceAtLeast(1.2.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // Crisp hollow circular node handles ONLY in Adjust mode (UV-Vis style, inverse-scaled)
    if (toolMode == CvToolMode.ADJUST && profile.traceNodes.isNotEmpty()) {
        val nodeR = (6.0.dp.toPx() * invScale).coerceAtLeast(2.4.dp.toPx())
        val selNodeR = (7.4.dp.toPx() * invScale).coerceAtLeast(3.1.dp.toPx())
        val strokeW = (2.1.dp.toPx() * invScale).coerceAtLeast(0.85.dp.toPx())
        val selStrokeW = (2.6.dp.toPx() * invScale).coerceAtLeast(1.05.dp.toPx())
        val haloR = (14.dp.toPx() * invScale).coerceAtLeast(6.5.dp.toPx())
        val dotR = (2.3.dp.toPx() * invScale).coerceAtLeast(1.0.dp.toPx())

        profile.traceNodes.forEach { node ->
            val center = pt(node.point)
            val isSelected = node.id == selectedNodeId
            val isDragging = node.id == draggingNodeId

            if (isDragging) {
                val guideDash = PathEffect.dashPathEffect(floatArrayOf(6f * invScale, 6f * invScale))
                drawLine(ColorSelectedNode.copy(alpha = 0.6f), Offset(plotRect.left, center.y), Offset(plotRect.right, center.y), 0.9.dp.toPx() * invScale, pathEffect = guideDash)
                drawLine(ColorSelectedNode.copy(alpha = 0.6f), Offset(center.x, plotRect.top), Offset(center.x, plotRect.bottom), 0.9.dp.toPx() * invScale, pathEffect = guideDash)
            }
            if (isSelected) {
                drawCircle(ColorSelectedNode.copy(alpha = 0.24f), radius = haloR, center = center)
            }
            val r = if (isSelected) selNodeR else nodeR
            drawCircle(Color.White.copy(alpha = 0.94f), radius = r, center = center)
            drawCircle(
                color = if (isSelected) ColorSelectedNode else ColorTrace,
                radius = r,
                center = center,
                style = Stroke(width = if (isSelected) selStrokeW else strokeW)
            )
            if (isSelected) {
                drawCircle(ColorSelectedNode, radius = dotR, center = center)
            }
        }
    }

    // Baseline correction connectors (Epa <-> BL-a, Epc <-> BL-c)
    val epaPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.ANODIC_PEAK }
    val blAPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.ANODIC_BASELINE }
    if (epaPin != null && blAPin != null) {
        drawLine(ColorEpa.copy(alpha = 0.85f), pt(epaPin.point), pt(blAPin.point), strokeWidth = 2.0f * invScale, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * invScale, 6f * invScale)))
    }
    val epcPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.CATHODIC_PEAK }
    val blCPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.CATHODIC_BASELINE }
    if (epcPin != null && blCPin != null) {
        drawLine(ColorEpc.copy(alpha = 0.85f), pt(epcPin.point), pt(blCPin.point), strokeWidth = 2.0f * invScale, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * invScale, 6f * invScale)))
    }

    // Calibration crosshair pins
    val showCalLarge = toolMode == CvToolMode.CALIBRATE
    drawCrosshairPin(o, "Origin", ColorOrigin, selectedCorner == CvCalibrationCorner.ORIGIN, showCalLarge, invScale)
    drawCrosshairPin(xEnd, "E Max", ColorXMax, selectedCorner == CvCalibrationCorner.X_MAX, showCalLarge, invScale)
    drawCrosshairPin(yEnd, "I Max", ColorYMax, selectedCorner == CvCalibrationCorner.Y_MAX, showCalLarge, invScale)

    // Peak & baseline pins
    val showPeaksLarge = toolMode == CvToolMode.PEAKS
    profile.peakPins.forEach { pin ->
        drawCrosshairPin(pt(pin.point), pin.kind.shortLabel, cvPeakColor(pin.kind), selectedPeakId == pin.id, showPeaksLarge, invScale)
    }
}

private fun DrawScope.drawCrosshairPin(
    center: Offset,
    label: String,
    color: Color,
    isSelected: Boolean,
    isPrimary: Boolean,
    invScale: Float
) {
    val outerR = (if (isPrimary) 14f else 9f) * invScale
    val innerR = (if (isPrimary) 3.8f else 2.6f) * invScale
    val strokeW = (if (isSelected) 3.0f else 2.0f) * invScale

    drawCircle(color = Color.White.copy(alpha = 0.88f), radius = outerR, center = center)
    drawCircle(color = color, radius = outerR, center = center, style = Stroke(width = strokeW))
    val arm = outerR * 1.35f
    drawLine(color, Offset(center.x - arm, center.y), Offset(center.x - innerR * 1.4f, center.y), strokeWidth = 1.6f * invScale)
    drawLine(color, Offset(center.x + innerR * 1.4f, center.y), Offset(center.x + arm, center.y), strokeWidth = 1.6f * invScale)
    drawLine(color, Offset(center.x, center.y - arm), Offset(center.x, center.y - innerR * 1.4f), strokeWidth = 1.6f * invScale)
    drawLine(color, Offset(center.x, center.y + innerR * 1.4f), Offset(center.x, center.y + arm), strokeWidth = 1.6f * invScale)
    drawCircle(color = color, radius = innerR, center = center)

    if (isPrimary || isSelected) {
        val textPaint = android.graphics.Paint().apply {
            this.color = android.graphics.Color.WHITE
            textSize = 11f.sp.toPx() * invScale
            isAntiAlias = true
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
        val labelWidth = textPaint.measureText(label) + 12f * invScale
        val labelHeight = 16f * invScale
        val lx = center.x - labelWidth / 2f
        val ly = center.y - outerR - labelHeight - 6f * invScale
        val bgPaint = android.graphics.Paint().apply {
            this.color = android.graphics.Color.argb(235, (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt())
            isAntiAlias = true
        }
        drawContext.canvas.nativeCanvas.drawRoundRect(lx, ly, lx + labelWidth, ly + labelHeight, 6f * invScale, 6f * invScale, bgPaint)
        drawContext.canvas.nativeCanvas.drawText(label, center.x, ly + labelHeight * 0.74f, textPaint)
    }
}

private fun DrawScope.drawMagnifierLoupe(
    drag: CvActiveDrag,
    imageBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    plotRect: Rect,
    profile: VoltammetryScanProfile,
    closedSplineNorm: List<CvNormPoint>,
    toolMode: CvToolMode,
    selectedCorner: CvCalibrationCorner?,
    selectedNodeId: String?,
    selectedPeakId: String?,
    loupeDiameterPx: Float,
    baseZoom: Float
) {
    val radius = loupeDiameterPx / 2f
    val margin = 12.dp.toPx()
    val placeOnLeft = drag.pointerViewPos.x > size.width * 0.5f
    val loupeCenter = Offset(
        x = if (placeOnLeft) margin + radius else size.width - margin - radius,
        y = margin + radius
    )
    val targetContent = Offset(
        plotRect.left + drag.normPoint.u * plotRect.width,
        plotRect.top + drag.normPoint.v * plotRect.height
    )
    val loupeZoom = (baseZoom * 2.5f).coerceAtLeast(2.5f)

    drawCircle(color = Color.Black.copy(alpha = 0.20f), radius = radius + 3.dp.toPx(), center = loupeCenter + Offset(0f, 2.dp.toPx()))
    drawCircle(color = Color.White, radius = radius, center = loupeCenter)

    val clipCircle = Path().apply {
        addOval(Rect(loupeCenter.x - radius, loupeCenter.y - radius, loupeCenter.x + radius, loupeCenter.y + radius))
    }
    clipPath(clipCircle) {
        withTransform({
            translate(left = loupeCenter.x, top = loupeCenter.y)
            scale(scaleX = loupeZoom, scaleY = loupeZoom, pivot = Offset.Zero)
            translate(left = -targetContent.x, top = -targetContent.y)
        }) {
            drawSceneContent(
                imageBitmap = imageBitmap,
                plotRect = plotRect,
                profile = profile,
                closedSplineNorm = closedSplineNorm,
                liveTraceStroke = emptyList(),
                toolMode = toolMode,
                selectedCorner = selectedCorner,
                selectedNodeId = selectedNodeId,
                draggingNodeId = null,
                selectedPeakId = selectedPeakId,
                invScale = 1f / loupeZoom
            )
        }
        val ch = 12.dp.toPx()
        drawLine(drag.accentColor, Offset(loupeCenter.x - ch, loupeCenter.y), Offset(loupeCenter.x + ch, loupeCenter.y), strokeWidth = 1.6.dp.toPx())
        drawLine(drag.accentColor, Offset(loupeCenter.x, loupeCenter.y - ch), Offset(loupeCenter.x, loupeCenter.y + ch), strokeWidth = 1.6.dp.toPx())
    }

    drawCircle(color = drag.accentColor, radius = radius, center = loupeCenter, style = Stroke(width = 2.5.dp.toPx()))

    val dataPt = profile.calibration.normToData(drag.normPoint)
    val readout = if (dataPt != null) {
        val eUnit = profile.potentialUnitEnum().label
        val iUnit = profile.currentUnitEnum().label
        "${VoltammetryMathEngine.formatCompact(dataPt.e, 3)} $eUnit, ${VoltammetryMathEngine.formatCompact(dataPt.i, 1)} $iUnit"
    } else drag.label

    val textPaint = android.graphics.Paint().apply {
        color = android.graphics.Color.WHITE
        textSize = 10.sp.toPx()
        isAntiAlias = true
        isFakeBoldText = true
        textAlign = android.graphics.Paint.Align.CENTER
    }
    val pillW = max(loupeDiameterPx, textPaint.measureText(readout) + 14.dp.toPx())
    val pillH = 20.dp.toPx()
    val pillLeft = (loupeCenter.x - pillW / 2f).coerceIn(margin / 2f, size.width - pillW - margin / 2f)
    val pillTop = min(size.height - pillH - 4.dp.toPx(), loupeCenter.y + radius + 6.dp.toPx())
    val bgPaint = android.graphics.Paint().apply {
        color = android.graphics.Color.argb(235, 15, 23, 42)
        isAntiAlias = true
    }
    drawContext.canvas.nativeCanvas.drawRoundRect(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH, pillH / 2f, pillH / 2f, bgPaint)
    drawContext.canvas.nativeCanvas.drawText(readout, pillLeft + pillW / 2f, pillTop + pillH * 0.68f, textPaint)
}
