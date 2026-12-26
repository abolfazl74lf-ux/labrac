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
    onAddTracePoint: (TgaNormPoint) -> Unit,
    onMoveTracePoint: (String, TgaNormPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 26.dp.toPx() }
    val dragSlopPx = with(density) { 5.dp.toPx() }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var activeDrag by remember { mutableStateOf<TgaActiveDrag?>(null) }

    val latestCal by rememberUpdatedState(calibration)
    val latestCurves by rememberUpdatedState(curves)
    val latestActiveCurveId by rememberUpdatedState(activeCurveId)
    val latestToolMode by rememberUpdatedState(toolMode)
    val latestLocked by rememberUpdatedState(isZoomPanLocked)
    val latestOnCorner by rememberUpdatedState(onUpdateCorner)
    val latestOnAddPoint by rememberUpdatedState(onAddTracePoint)
    val latestOnMovePoint by rememberUpdatedState(onMoveTracePoint)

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
                    val contentHitR = hitRadiusPx / viewport.scale
                    val cal = latestCal
                    val mode = latestToolMode
                    val activeCurve = latestCurves.firstOrNull { it.id == latestActiveCurveId }

                    // Check hit targets depending on mode
                    var grabbedCorner: TgaCalCorner? = null
                    var grabbedNodeId: String? = null

                    if (mode == TgaToolMode.CALIBRATE) {
                        val candidates = listOf(
                            TgaCalCorner.ORIGIN to normToContent(cal.origin, rect),
                            TgaCalCorner.X_MAX to normToContent(cal.xMax, rect),
                            TgaCalCorner.Y_MAX to normToContent(cal.yMax, rect)
                        )
                        val nearest = candidates.minByOrNull { hypot(it.second.x - contentDown.x, it.second.y - contentDown.y) }
                        if (nearest != null && hypot(nearest.second.x - contentDown.x, nearest.second.y - contentDown.y) <= contentHitR) {
                            grabbedCorner = nearest.first
                        }
                    } else if (mode == TgaToolMode.ADJUST && activeCurve != null) {
                        val nearestNode = activeCurve.points.minByOrNull { p ->
                            val c = normToContent(TgaNormPoint(p.nx, p.ny), rect)
                            hypot(c.x - contentDown.x, c.y - contentDown.y)
                        }
                        if (nearestNode != null) {
                            val c = normToContent(TgaNormPoint(nearestNode.nx, nearestNode.ny), rect)
                            if (hypot(c.x - contentDown.x, c.y - contentDown.y) <= contentHitR) {
                                grabbedNodeId = nearestNode.id
                            }
                        }
                    }

                    val startPos = down.position
                    var movedBeyondSlop = false
                    var multiTouch = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            multiTouch = true
                            activeDrag = null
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

                        if (grabbedCorner != null) {
                            val norm = contentToNorm(viewport.viewToContent(change.position, canvasSize), rect)
                            latestOnCorner(grabbedCorner, norm)
                            val accent = when (grabbedCorner) {
                                TgaCalCorner.ORIGIN -> ColorOrigin
                                TgaCalCorner.X_MAX -> ColorXMax
                                TgaCalCorner.Y_MAX -> ColorYMax
                            }
                            activeDrag = TgaActiveDrag(grabbedCorner.label, norm, accent, change.position)
                            change.consume()
                        } else if (grabbedNodeId != null && activeCurve != null) {
                            val norm = contentToNorm(viewport.viewToContent(change.position, canvasSize), rect)
                            latestOnMovePoint(grabbedNodeId, norm)
                            activeDrag = TgaActiveDrag("${activeCurve.betaText}°/m", norm, Color(activeCurve.colorHex), change.position)
                            change.consume()
                        } else if (movedBeyondSlop && !latestLocked && viewport.scale > 1.001f) {
                            val pan = event.calculatePan()
                            if (pan != Offset.Zero) {
                                viewport.panBy(pan, canvasSize)
                                change.consume()
                            }
                        }
                    }

                    activeDrag = null

                    // Pure tap in TRACE mode drops a connected node on the active β curve
                    if (!movedBeyondSlop && !multiTouch && mode == TgaToolMode.TRACE) {
                        val norm = contentToNorm(contentDown, rect)
                        latestOnAddPoint(norm)
                    }
                }
            }
            .testTag("tga_digitizer_canvas")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rect = imageRectFor(canvasSize)
            if (rect.width <= 1f || rect.height <= 1f) return@Canvas
            val invScale = 1f / viewport.scale

            withTransform({
                val cx = size.width / 2f
                val cy = size.height / 2f
                translate(left = cx + viewport.offsetX, top = cy + viewport.offsetY)
                scale(scaleX = viewport.scale, scaleY = viewport.scale, pivot = Offset.Zero)
                translate(left = -cx, top = -cy)
            }) {
                // Draw image bitmap
                if (imageBitmap != null) {
                    drawImage(
                        image = imageBitmap,
                        dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                        dstSize = IntSize(rect.width.roundToInt(), rect.height.roundToInt())
                    )
                }

                // Draw calibrated subtle affine grid
                drawCalibratedGrid(calibration, rect, invScale)

                // Draw inactive curves faintly in their own colors
                curves.forEach { curve ->
                    if (curve.id != activeCurveId && curve.points.isNotEmpty()) {
                        drawCurveOverlay(
                            curve = curve,
                            rect = rect,
                            invScale = invScale,
                            isActive = false,
                            showNodes = false
                        )
                    }
                }

                // Draw active curve crisply on top
                curves.firstOrNull { it.id == activeCurveId }?.let { active ->
                    drawCurveOverlay(
                        curve = active,
                        rect = rect,
                        invScale = invScale,
                        isActive = true,
                        showNodes = toolMode != TgaToolMode.CALIBRATE
                    )
                }

                // Draw 2D calibration crosshairs
                val calAlpha = if (toolMode == TgaToolMode.CALIBRATE) 1f else 0.45f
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
                    val loupeZoom = 2.5f
                    val imgRect = imageRectFor(canvasSize)
                    val targetContentX = imgRect.left + drag.normPoint.x.toFloat() * imgRect.width
                    val targetContentY = imgRect.top + drag.normPoint.y.toFloat() * imgRect.height

                    clipPath(clipCircle) {
                        drawRect(Color(0xFFF8FAFC))
                        if (imageBitmap != null) {
                            withTransform({
                                translate(left = center.x, top = center.y)
                                scale(scaleX = loupeZoom, scaleY = loupeZoom, pivot = Offset.Zero)
                                translate(left = -targetContentX, top = -targetContentY)
                            }) {
                                drawImage(
                                    image = imageBitmap,
                                    dstOffset = IntOffset(imgRect.left.roundToInt(), imgRect.top.roundToInt()),
                                    dstSize = IntSize(imgRect.width.roundToInt(), imgRect.height.roundToInt())
                                )
                            }
                        }
                        // Crisp crosshair inside loupe
                        drawLine(drag.accentColor, Offset(center.x - r, center.y), Offset(center.x + r, center.y), 1.5.dp.toPx())
                        drawLine(drag.accentColor, Offset(center.x, center.y - r), Offset(center.x, center.y + r), 1.5.dp.toPx())
                        drawCircle(drag.accentColor, radius = 4.dp.toPx(), center = center, style = Stroke(1.5.dp.toPx()))
                    }
                    drawCircle(drag.accentColor, radius = r - 1.5.dp.toPx(), center = center, style = Stroke(3.dp.toPx()))
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = drag.accentColor.copy(alpha = 0.9f),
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

private fun DrawScope.drawCurveOverlay(
    curve: TgaCurve,
    rect: Rect,
    invScale: Float,
    isActive: Boolean,
    showNodes: Boolean
) {
    if (curve.points.isEmpty()) return
    val color = Color(curve.colorHex).copy(alpha = if (isActive) 0.95f else 0.42f)
    val sortedPts = curve.points.sortedBy { it.nx }
    if (sortedPts.size >= 2) {
        val path = Path()
        sortedPts.forEachIndexed { idx, p ->
            val off = Offset(rect.left + p.nx.toFloat() * rect.width, rect.top + p.ny.toFloat() * rect.height)
            if (idx == 0) path.moveTo(off.x, off.y) else path.lineTo(off.x, off.y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = (if (isActive) 2.8.dp.toPx() else 1.8.dp.toPx()) * invScale)
        )
    }
    if (showNodes) {
        val outerR = 5.5.dp.toPx() * invScale
        val innerR = 3.5.dp.toPx() * invScale
        sortedPts.forEach { p ->
            val off = Offset(rect.left + p.nx.toFloat() * rect.width, rect.top + p.ny.toFloat() * rect.height)
            drawCircle(Color.White, radius = outerR, center = off)
            drawCircle(color, radius = innerR, center = off)
        }
    }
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
