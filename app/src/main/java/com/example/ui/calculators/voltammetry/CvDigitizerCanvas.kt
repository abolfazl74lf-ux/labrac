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
import androidx.compose.foundation.layout.size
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
    onAddTraceVertex: (CvNormPoint) -> Unit,
    onSelectNode: (String?) -> Unit,
    onMoveTraceNode: (String, CvNormPoint, Boolean) -> Unit,
    onPlacePeakPin: (CvPeakKind, CvNormPoint) -> Unit,
    onSelectPeak: (String?) -> Unit,
    onMovePeakPin: (String, CvNormPoint, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 22.dp.toPx() }
    val dragSlopPx = with(density) { 6.dp.toPx() }
    val loupeSizePx = with(density) { 96.dp.toPx() }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var activeDrag by remember { mutableStateOf<CvActiveDrag?>(null) }

    val latestProfile by rememberUpdatedState(profile)
    val latestMode by rememberUpdatedState(toolMode)
    val latestPeakKind by rememberUpdatedState(activePeakKind)
    val latestLocked by rememberUpdatedState(isZoomPanLocked)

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
                    val hitRadiusContent = hitRadiusPx / viewport.scale
                    val p = latestProfile
                    val mode = latestMode

                    // Hit-test active interactive element in content space
                    var hitCorner: CvCalibrationCorner? = null
                    var hitNodeId: String? = null
                    var hitPeakId: String? = null
                    var grabOffsetContent = Offset.Zero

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
                        CvToolMode.ADJUST -> {
                            val best = p.traceNodes
                                .map { node ->
                                    val cPos = normToContent(node.point, rect)
                                    Triple(node.id, cPos, hypot(startContent.x - cPos.x, startContent.y - cPos.y))
                                }
                                .minByOrNull { it.third }
                            if (best != null && best.third <= hitRadiusContent) {
                                hitNodeId = best.first
                                grabOffsetContent = best.second - startContent
                                onSelectNode(hitNodeId)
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
                        CvToolMode.TRACE_LOOP -> Unit
                    }

                    var isMultiTouch = false
                    var movedBeyondSlop = false
                    var draggingPin = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            isMultiTouch = true
                            activeDrag = null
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

                        val hasDraggableHit = hitCorner != null || hitNodeId != null || hitPeakId != null
                        if (!isMultiTouch && hasDraggableHit) {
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
                                    activeDrag = CvActiveDrag("Node", norm, ColorTrace, change.position)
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

                    // Persist on finger lift
                    val lastDrag = activeDrag
                    activeDrag = null
                    if (draggingPin && lastDrag != null) {
                        when {
                            hitCorner != null -> onUpdateCorner(hitCorner, lastDrag.normPoint, true)
                            hitNodeId != null -> onMoveTraceNode(hitNodeId, lastDrag.normPoint, true)
                            hitPeakId != null -> onMovePeakPin(hitPeakId, lastDrag.normPoint, true)
                        }
                    } else if (!isMultiTouch && !movedBeyondSlop) {
                        // Clean single tap
                        val tapNorm = contentToNorm(startContent, rect)
                        when (mode) {
                            CvToolMode.TRACE_LOOP -> onAddTraceVertex(tapNorm)
                            CvToolMode.PEAKS -> if (hitPeakId == null) onPlacePeakPin(latestPeakKind, tapNorm)
                            else -> Unit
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
                    toolMode = toolMode,
                    selectedCorner = selectedCorner,
                    selectedNodeId = selectedNodeId,
                    selectedPeakId = selectedPeakId,
                    invScale = 1f / viewport.scale.coerceAtLeast(1f)
                )
            }

            // Circular Magnifier Loupe while dragging any pin/node
            activeDrag?.let { drag ->
                drawMagnifierLoupe(
                    drag = drag,
                    imageBitmap = imageBitmap,
                    plotRect = rect,
                    profile = profile,
                    toolMode = toolMode,
                    selectedCorner = selectedCorner,
                    selectedNodeId = selectedNodeId,
                    selectedPeakId = selectedPeakId,
                    loupeDiameterPx = loupeSizePx
                )
            }
        }

        // Empty canvas placeholder hint when no image and no trace
        if (imageBitmap == null && profile.traceNodes.isEmpty()) {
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
    toolMode: CvToolMode,
    selectedCorner: CvCalibrationCorner?,
    selectedNodeId: String?,
    selectedPeakId: String?,
    invScale: Float
) {
    // White chart background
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
        drawLine(
            color = strokeColor,
            start = o + vx * frac,
            end = o + vx * frac + vy,
            strokeWidth = if (isBorder) gridStroke * 1.4f else gridStroke,
            pathEffect = pe
        )
        drawLine(
            color = strokeColor,
            start = o + vy * frac,
            end = o + vy * frac + vx,
            strokeWidth = if (isBorder) gridStroke * 1.4f else gridStroke,
            pathEffect = pe
        )
    }

    // Closed CV loop polygon with shaded interior (∮ I dE)
    if (profile.traceNodes.isNotEmpty()) {
        val traceOffsets = profile.traceNodes.map { pt(it.point) }
        if (traceOffsets.size >= 3) {
            val fillPath = Path().apply {
                moveTo(traceOffsets.first().x, traceOffsets.first().y)
                for (i in 1 until traceOffsets.size) lineTo(traceOffsets[i].x, traceOffsets[i].y)
                close()
            }
            drawPath(fillPath, color = ColorTrace.copy(alpha = 0.14f))
            drawPath(
                fillPath,
                color = ColorTrace.copy(alpha = 0.90f),
                style = Stroke(width = 2.4f * invScale)
            )
        } else if (traceOffsets.size == 2) {
            drawLine(
                color = ColorTrace,
                start = traceOffsets[0],
                end = traceOffsets[1],
                strokeWidth = 2.4f * invScale
            )
        }

        // Draw trace vertex nodes (prominent in Adjust/Trace mode)
        val nodeRadius = (if (toolMode == CvToolMode.ADJUST || toolMode == CvToolMode.TRACE_LOOP) 5.5f else 3.2f) * invScale
        profile.traceNodes.forEachIndexed { idx, node ->
            val center = traceOffsets[idx]
            val isSelected = node.id == selectedNodeId
            drawCircle(
                color = Color.White,
                radius = (if (isSelected) nodeRadius * 1.65f else nodeRadius * 1.35f),
                center = center
            )
            drawCircle(
                color = if (isSelected) Color(0xFFF59E0B) else ColorTrace,
                radius = if (isSelected) nodeRadius * 1.25f else nodeRadius,
                center = center
            )
        }
    }

    // Baseline correction connectors (Epa <-> BL-a, Epc <-> BL-c)
    val epaPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.ANODIC_PEAK }
    val blAPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.ANODIC_BASELINE }
    if (epaPin != null && blAPin != null) {
        drawLine(
            color = ColorEpa.copy(alpha = 0.85f),
            start = pt(epaPin.point),
            end = pt(blAPin.point),
            strokeWidth = 2.0f * invScale,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * invScale, 6f * invScale))
        )
    }
    val epcPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.CATHODIC_PEAK }
    val blCPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.CATHODIC_BASELINE }
    if (epcPin != null && blCPin != null) {
        drawLine(
            color = ColorEpc.copy(alpha = 0.85f),
            start = pt(epcPin.point),
            end = pt(blCPin.point),
            strokeWidth = 2.0f * invScale,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * invScale, 6f * invScale))
        )
    }

    // Calibration crosshair pins
    val showCalLarge = toolMode == CvToolMode.CALIBRATE
    drawCrosshairPin(
        center = o,
        label = "Origin",
        color = ColorOrigin,
        isSelected = selectedCorner == CvCalibrationCorner.ORIGIN,
        isPrimary = showCalLarge,
        invScale = invScale
    )
    drawCrosshairPin(
        center = xEnd,
        label = "E Max",
        color = ColorXMax,
        isSelected = selectedCorner == CvCalibrationCorner.X_MAX,
        isPrimary = showCalLarge,
        invScale = invScale
    )
    drawCrosshairPin(
        center = yEnd,
        label = "I Max",
        color = ColorYMax,
        isSelected = selectedCorner == CvCalibrationCorner.Y_MAX,
        isPrimary = showCalLarge,
        invScale = invScale
    )

    // Peak & baseline pins
    val showPeaksLarge = toolMode == CvToolMode.PEAKS
    profile.peakPins.forEach { pin ->
        drawCrosshairPin(
            center = pt(pin.point),
            label = pin.kind.shortLabel,
            color = cvPeakColor(pin.kind),
            isSelected = selectedPeakId == pin.id,
            isPrimary = showPeaksLarge,
            invScale = invScale
        )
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

    drawCircle(
        color = Color.White.copy(alpha = 0.88f),
        radius = outerR,
        center = center
    )
    drawCircle(
        color = color,
        radius = outerR,
        center = center,
        style = Stroke(width = strokeW)
    )
    // Precision crosshair hairlines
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
            this.color = android.graphics.Color.argb(
                235,
                (color.red * 255).toInt(),
                (color.green * 255).toInt(),
                (color.blue * 255).toInt()
            )
            isAntiAlias = true
        }
        drawContext.canvas.nativeCanvas.drawRoundRect(
            lx,
            ly,
            lx + labelWidth,
            ly + labelHeight,
            6f * invScale,
            6f * invScale,
            bgPaint
        )
        drawContext.canvas.nativeCanvas.drawText(
            label,
            center.x,
            ly + labelHeight * 0.74f,
            textPaint
        )
    }
}

private fun DrawScope.drawMagnifierLoupe(
    drag: CvActiveDrag,
    imageBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    plotRect: Rect,
    profile: VoltammetryScanProfile,
    toolMode: CvToolMode,
    selectedCorner: CvCalibrationCorner?,
    selectedNodeId: String?,
    selectedPeakId: String?,
    loupeDiameterPx: Float
) {
    val radius = loupeDiameterPx / 2f
    val margin = 12.dp.toPx()
    // Place loupe in the opposite upper corner from the user's finger
    val placeOnLeft = drag.pointerViewPos.x > size.width * 0.5f
    val loupeCenter = Offset(
        x = if (placeOnLeft) margin + radius else size.width - margin - radius,
        y = margin + radius
    )
    val targetContent = Offset(
        plotRect.left + drag.normPoint.u * plotRect.width,
        plotRect.top + drag.normPoint.v * plotRect.height
    )
    val loupeZoom = 2.5f

    // Subtle drop shadow ring
    drawCircle(
        color = Color.Black.copy(alpha = 0.20f),
        radius = radius + 3.dp.toPx(),
        center = loupeCenter + Offset(0f, 2.dp.toPx())
    )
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
                toolMode = toolMode,
                selectedCorner = selectedCorner,
                selectedNodeId = selectedNodeId,
                selectedPeakId = selectedPeakId,
                invScale = 1f / loupeZoom
            )
        }
        // Central crosshair inside loupe
        val ch = 12.dp.toPx()
        drawLine(drag.accentColor, Offset(loupeCenter.x - ch, loupeCenter.y), Offset(loupeCenter.x + ch, loupeCenter.y), strokeWidth = 1.6.dp.toPx())
        drawLine(drag.accentColor, Offset(loupeCenter.x, loupeCenter.y - ch), Offset(loupeCenter.x, loupeCenter.y + ch), strokeWidth = 1.6.dp.toPx())
    }

    drawCircle(
        color = drag.accentColor,
        radius = radius,
        center = loupeCenter,
        style = Stroke(width = 2.5.dp.toPx())
    )

    // Calibrated readout pill directly beneath the loupe
    val dataPt = profile.calibration.normToData(drag.normPoint)
    val readout = if (dataPt != null) {
        val eUnit = profile.potentialUnitEnum().label
        val iUnit = profile.currentUnitEnum().label
        "${VoltammetryMathEngine.formatCompact(dataPt.e, 3)} $eUnit, ${VoltammetryMathEngine.formatCompact(dataPt.i, 1)} $iUnit"
    } else {
        drag.label
    }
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
    drawContext.canvas.nativeCanvas.drawRoundRect(
        pillLeft,
        pillTop,
        pillLeft + pillW,
        pillTop + pillH,
        pillH / 2f,
        pillH / 2f,
        bgPaint
    )
    drawContext.canvas.nativeCanvas.drawText(
        readout,
        pillLeft + pillW / 2f,
        pillTop + pillH * 0.68f,
        textPaint
    )
}
