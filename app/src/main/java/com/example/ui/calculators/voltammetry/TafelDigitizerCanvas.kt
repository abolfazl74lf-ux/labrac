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
import androidx.compose.runtime.getValue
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

private val TafelTeal = Color(0xFF0D9488)
private val TafelOrigin = Color(0xFF0F766E)
private val TafelXMax = Color(0xFF2563EB)
private val TafelYMax = Color(0xFF7C3AED)

private data class TafelDragState(
    val label: String,
    val normPoint: CvNormPoint,
    val accent: Color,
    val pointerViewPos: Offset
)

@Composable
fun TafelImageDigitizerCanvas(
    bitmap: Bitmap?,
    calibration: CvCalibration2D,
    pickedPoints: List<CvNormPoint>,
    toolMode: TafelToolMode,
    plotType: TafelPlotType,
    viewport: CvViewportState,
    isZoomPanLocked: Boolean,
    onCanvasSizeChanged: (IntSize) -> Unit,
    onUpdateCorner: (CvCalibrationCorner, CvNormPoint) -> Unit,
    onAddPoint: (CvNormPoint) -> Unit,
    onMovePoint: (Int, CvNormPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 22.dp.toPx() }
    val dragSlopPx = with(density) { 6.dp.toPx() }
    val loupeDiameterPx = with(density) { 96.dp.toPx() }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var activeDrag by remember { mutableStateOf<TafelDragState?>(null) }

    val latestCal by rememberUpdatedState(calibration)
    val latestPts by rememberUpdatedState(pickedPoints)
    val latestMode by rememberUpdatedState(toolMode)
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

    fun normToContent(p: CvNormPoint, rect: Rect) =
        Offset(rect.left + p.u * rect.width, rect.top + p.v * rect.height)

    fun contentToNorm(pt: Offset, rect: Rect) = CvNormPoint(
        u = ((pt.x - rect.left) / rect.width.coerceAtLeast(1f)).coerceIn(0f, 1f),
        v = ((pt.y - rect.top) / rect.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(270.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF8FAFC))
            .clipToBounds()
            .onSizeChanged { size ->
                canvasSize = size
                onCanvasSizeChanged(size)
            }
            .testTag("tafel_digitizer_canvas")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startView = down.position
                    val rect = computePlotRect(canvasSize)
                    val startContent = viewport.viewToContent(startView, canvasSize)
                    val hitR = hitRadiusPx / viewport.scale
                    val mode = latestMode

                    var hitCorner: CvCalibrationCorner? = null
                    var hitPtIdx = -1
                    var grabOffset = Offset.Zero

                    if (mode == TafelToolMode.CALIBRATE) {
                        val corners = listOf(
                            CvCalibrationCorner.ORIGIN to latestCal.origin,
                            CvCalibrationCorner.X_MAX to latestCal.xMax,
                            CvCalibrationCorner.Y_MAX to latestCal.yMax
                        )
                        val best = corners.map { (c, norm) ->
                            val pos = normToContent(norm, rect)
                            Triple(c, pos, hypot(startContent.x - pos.x, startContent.y - pos.y))
                        }.minByOrNull { it.third }
                        if (best != null && best.third <= hitR) {
                            hitCorner = best.first
                            grabOffset = best.second - startContent
                        }
                    } else {
                        val best = latestPts.mapIndexed { idx, norm ->
                            val pos = normToContent(norm, rect)
                            Triple(idx, pos, hypot(startContent.x - pos.x, startContent.y - pos.y))
                        }.minByOrNull { it.third }
                        if (best != null && best.third <= hitR) {
                            hitPtIdx = best.first
                            grabOffset = best.second - startContent
                        }
                    }

                    var multiTouch = false
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            multiTouch = true
                            activeDrag = null
                            if (!latestLocked) {
                                val z = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = pressed.fold(Offset.Zero) { a, c -> a + c.position } / pressed.size.toFloat()
                                if (abs(z - 1f) > 0.002f) viewport.zoomBy(z, canvasSize, centroid)
                                if (pan != Offset.Zero) viewport.panBy(pan, canvasSize)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                            continue
                        }

                        val ch = pressed.first()
                        if (hypot(ch.position.x - startView.x, ch.position.y - startView.y) > dragSlopPx) {
                            moved = true
                        }
                        if (!multiTouch && (hitCorner != null || hitPtIdx >= 0)) {
                            val norm = contentToNorm(viewport.viewToContent(ch.position, canvasSize) + grabOffset, rect)
                            if (hitCorner != null) {
                                onUpdateCorner(hitCorner, norm)
                                val cColor = when (hitCorner) {
                                    CvCalibrationCorner.ORIGIN -> TafelOrigin
                                    CvCalibrationCorner.X_MAX -> TafelXMax
                                    CvCalibrationCorner.Y_MAX -> TafelYMax
                                }
                                activeDrag = TafelDragState(hitCorner.label, norm, cColor, ch.position)
                            } else {
                                onMovePoint(hitPtIdx, norm)
                                activeDrag = TafelDragState("P${hitPtIdx + 1}", norm, TafelTeal, ch.position)
                            }
                            ch.consume()
                        } else if (!multiTouch && !latestLocked && viewport.scale > 1.001f && moved) {
                            viewport.panBy(ch.position - ch.previousPosition, canvasSize)
                            ch.consume()
                        }
                    }

                    activeDrag = null
                    if (!multiTouch && !moved && hitPtIdx < 0 && mode == TafelToolMode.PICK_POINTS) {
                        onAddPoint(contentToNorm(startContent, rect))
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
                drawTafelScene(imageBitmap, rect, calibration, pickedPoints, toolMode, 1f / viewport.scale.coerceAtLeast(1f))
            }

            activeDrag?.let { drag ->
                val radius = loupeDiameterPx / 2f
                val margin = 12.dp.toPx()
                val placeLeft = drag.pointerViewPos.x > size.width * 0.5f
                val lc = Offset(if (placeLeft) margin + radius else size.width - margin - radius, margin + radius)
                val target = normToContent(drag.normPoint, rect)
                val lZoom = 2.5f
                drawCircle(Color.Black.copy(alpha = 0.2f), radius + 3.dp.toPx(), lc + Offset(0f, 2.dp.toPx()))
                drawCircle(Color.White, radius, lc)
                val clip = Path().apply { addOval(Rect(lc.x - radius, lc.y - radius, lc.x + radius, lc.y + radius)) }
                clipPath(clip) {
                    withTransform({
                        translate(left = lc.x, top = lc.y)
                        scale(scaleX = lZoom, scaleY = lZoom, pivot = Offset.Zero)
                        translate(left = -target.x, top = -target.y)
                    }) {
                        drawTafelScene(imageBitmap, rect, calibration, pickedPoints, toolMode, 1f / lZoom)
                    }
                    val ch = 11.dp.toPx()
                    drawLine(drag.accent, Offset(lc.x - ch, lc.y), Offset(lc.x + ch, lc.y), 1.6.dp.toPx())
                    drawLine(drag.accent, Offset(lc.x, lc.y - ch), Offset(lc.x, lc.y + ch), 1.6.dp.toPx())
                }
                drawCircle(drag.accent, radius, lc, style = Stroke(width = 2.4.dp.toPx()))
                val dPt = calibration.normToData(drag.normPoint)
                val text = dPt?.let {
                    if (plotType == TafelPlotType.TAFEL_E_VS_LOGJ) {
                        "log|j| ${VoltammetryMathEngine.formatCompact(it.e, 2)}, ${VoltammetryMathEngine.formatCompact(it.i, 3)} V"
                    } else {
                        "${VoltammetryMathEngine.formatCompact(it.e, 3)} V, ${VoltammetryMathEngine.formatCompact(it.i, 2)}"
                    }
                } ?: drag.label
                val tp = android.graphics.Paint().apply {
                    color = android.graphics.Color.WHITE
                    textSize = 9.5.sp.toPx()
                    isAntiAlias = true
                    isFakeBoldText = true
                    textAlign = android.graphics.Paint.Align.CENTER
                }
                val pw = max(loupeDiameterPx, tp.measureText(text) + 14.dp.toPx())
                val ph = 20.dp.toPx()
                val pl = (lc.x - pw / 2f).coerceIn(4.dp.toPx(), size.width - pw - 4.dp.toPx())
                val ptTop = min(size.height - ph - 4.dp.toPx(), lc.y + radius + 6.dp.toPx())
                val bg = android.graphics.Paint().apply { color = android.graphics.Color.argb(235, 15, 23, 42); isAntiAlias = true }
                drawContext.canvas.nativeCanvas.drawRoundRect(pl, ptTop, pl + pw, ptTop + ph, ph / 2f, ph / 2f, bg)
                drawContext.canvas.nativeCanvas.drawText(text, pl + pw / 2f, ptTop + ph * 0.68f, tp)
            }
        }

        if (imageBitmap == null && pickedPoints.isEmpty()) {
            Surface(
                color = Color.White.copy(alpha = 0.92f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No Tafel / LSV Image", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Tap Sample Tafel or Import Image above", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
                }
            }
        }
    }
}

private fun DrawScope.drawTafelScene(
    imageBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    plotRect: Rect,
    calibration: CvCalibration2D,
    pickedPoints: List<CvNormPoint>,
    toolMode: TafelToolMode,
    invScale: Float
) {
    drawRect(Color.White, plotRect.topLeft, Size(plotRect.width, plotRect.height))
    imageBitmap?.let {
        drawImage(
            image = it,
            dstOffset = IntOffset(plotRect.left.roundToInt(), plotRect.top.roundToInt()),
            dstSize = IntSize(plotRect.width.roundToInt().coerceAtLeast(1), plotRect.height.roundToInt().coerceAtLeast(1))
        )
    }

    fun pt(n: CvNormPoint) = Offset(plotRect.left + n.u * plotRect.width, plotRect.top + n.v * plotRect.height)
    val o = pt(calibration.origin)
    val vx = pt(calibration.xMax) - o
    val vy = pt(calibration.yMax) - o
    val dashed = PathEffect.dashPathEffect(floatArrayOf(6f * invScale, 6f * invScale))
    for (k in 0..4) {
        val f = k / 4f
        val border = k == 0 || k == 4
        val c = Color(0xFF0F766E).copy(alpha = if (border) 0.42f else 0.16f)
        drawLine(c, o + vx * f, o + vx * f + vy, strokeWidth = (if (border) 1.6f else 1f) * invScale, pathEffect = if (border) null else dashed)
        drawLine(c, o + vy * f, o + vy * f + vx, strokeWidth = (if (border) 1.6f else 1f) * invScale, pathEffect = if (border) null else dashed)
    }

    // Draw line connecting picked points in Tafel region
    if (pickedPoints.size >= 2) {
        val sorted = pickedPoints.map { pt(it) }.sortedBy { it.x }
        for (i in 0 until sorted.lastIndex) {
            drawLine(TafelTeal.copy(alpha = 0.8f), sorted[i], sorted[i + 1], strokeWidth = 2.2f * invScale)
        }
    }

    pickedPoints.forEach { norm ->
        val c = pt(norm)
        drawCircle(Color.White, 7.5f * invScale, c)
        drawCircle(TafelTeal, 5.2f * invScale, c)
    }

    val isCal = toolMode == TafelToolMode.CALIBRATE
    drawTafelPin(o, "Origin", TafelOrigin, isCal, invScale)
    drawTafelPin(pt(calibration.xMax), "X Max", TafelXMax, isCal, invScale)
    drawTafelPin(pt(calibration.yMax), "Y Max", TafelYMax, isCal, invScale)
}

private fun DrawScope.drawTafelPin(center: Offset, label: String, color: Color, primary: Boolean, invScale: Float) {
    val r = (if (primary) 13f else 8f) * invScale
    drawCircle(Color.White.copy(alpha = 0.88f), r, center)
    drawCircle(color, r, center, style = Stroke(width = 2f * invScale))
    drawCircle(color, 3f * invScale, center)
    if (primary) {
        val arm = r * 1.35f
        drawLine(color, Offset(center.x - arm, center.y), Offset(center.x - 4f * invScale, center.y), 1.4f * invScale)
        drawLine(color, Offset(center.x + 4f * invScale, center.y), Offset(center.x + arm, center.y), 1.4f * invScale)
        drawLine(color, Offset(center.x, center.y - arm), Offset(center.x, center.y - 4f * invScale), 1.4f * invScale)
        drawLine(color, Offset(center.x, center.y + 4f * invScale), Offset(center.x, center.y + arm), 1.4f * invScale)
        val tp = android.graphics.Paint().apply {
            this.color = android.graphics.Color.WHITE
            textSize = 10.sp.toPx() * invScale
            isAntiAlias = true
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
        val w = tp.measureText(label) + 10f * invScale
        val h = 15f * invScale
        val bg = android.graphics.Paint().apply {
            this.color = android.graphics.Color.argb(235, (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt())
            isAntiAlias = true
        }
        drawContext.canvas.nativeCanvas.drawRoundRect(center.x - w / 2f, center.y - r - h - 5f * invScale, center.x + w / 2f, center.y - r - 5f * invScale, 5f * invScale, 5f * invScale, bg)
        drawContext.canvas.nativeCanvas.drawText(label, center.x, center.y - r - 8.5f * invScale, tp)
    }
}
