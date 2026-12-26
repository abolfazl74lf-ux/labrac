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

fun gcdPinColor(kind: GcdPinKind): Color = when (kind) {
    GcdPinKind.T_START -> Color(0xFF059669)
    GcdPinKind.V_PEAK -> Color(0xFF4F46E5)
    GcdPinKind.V_IR_DROP -> Color(0xFFDC2626)
    GcdPinKind.T_END -> Color(0xFF0284C7)
}

private data class GcdDragInfo(
    val label: String,
    val normPoint: CvNormPoint,
    val accent: Color,
    val pointerViewPos: Offset
)

@Composable
fun GcdDigitizerCanvas(
    bitmap: Bitmap?,
    calibration: CvCalibration2D,
    pins: Map<GcdPinKind, CvNormPoint>,
    isCalibrateMode: Boolean,
    activePinKind: GcdPinKind,
    viewport: CvViewportState,
    isZoomLocked: Boolean,
    onCanvasSizeChanged: (IntSize) -> Unit,
    onUpdateCorner: (CvCalibrationCorner, CvNormPoint) -> Unit,
    onPlacePin: (GcdPinKind, CvNormPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 22.dp.toPx() }
    val dragSlopPx = with(density) { 6.dp.toPx() }
    val loupeDiameterPx = with(density) { 96.dp.toPx() }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var activeDrag by remember { mutableStateOf<GcdDragInfo?>(null) }

    val latestCal by rememberUpdatedState(calibration)
    val latestPins by rememberUpdatedState(pins)
    val latestCalMode by rememberUpdatedState(isCalibrateMode)
    val latestActivePin by rememberUpdatedState(activePinKind)
    val latestLocked by rememberUpdatedState(isZoomLocked)

    fun computePlotRect(size: IntSize): Rect {
        val w = size.width.toFloat().coerceAtLeast(1f)
        val h = size.height.toFloat().coerceAtLeast(1f)
        val bmp = imageBitmap ?: return Rect(w * 0.04f, h * 0.06f, w * 0.96f, h * 0.94f)
        val imgAspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
        val boxAspect = w / h
        return if (imgAspect > boxAspect) {
            val drawW = w; val drawH = w / imgAspect; val top = (h - drawH) * 0.5f
            Rect(0f, top, drawW, top + drawH)
        } else {
            val drawH = h; val drawW = h * imgAspect; val left = (w - drawW) * 0.5f
            Rect(left, 0f, left + drawW, drawH)
        }
    }

    fun normToContent(p: CvNormPoint, rect: Rect) = Offset(rect.left + p.u * rect.width, rect.top + p.v * rect.height)
    fun contentToNorm(pt: Offset, rect: Rect) = CvNormPoint(
        ((pt.x - rect.left) / rect.width.coerceAtLeast(1f)).coerceIn(0f, 1f),
        ((pt.y - rect.top) / rect.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF8FAFC))
            .clipToBounds()
            .onSizeChanged { s -> canvasSize = s; onCanvasSizeChanged(s) }
            .testTag("gcd_digitizer_canvas")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startView = down.position
                    val rect = computePlotRect(canvasSize)
                    val startContent = viewport.viewToContent(startView, canvasSize)
                    val hitR = hitRadiusPx / viewport.scale
                    val calMode = latestCalMode

                    var hitCorner: CvCalibrationCorner? = null
                    var hitPin: GcdPinKind? = null
                    var grabOffset = Offset.Zero

                    if (calMode) {
                        val corners = listOf(
                            CvCalibrationCorner.ORIGIN to latestCal.origin,
                            CvCalibrationCorner.X_MAX to latestCal.xMax,
                            CvCalibrationCorner.Y_MAX to latestCal.yMax
                        )
                        val best = corners.map { (c, n) ->
                            val p = normToContent(n, rect)
                            Triple(c, p, hypot(startContent.x - p.x, startContent.y - p.y))
                        }.minByOrNull { it.third }
                        if (best != null && best.third <= hitR) {
                            hitCorner = best.first
                            grabOffset = best.second - startContent
                        }
                    } else {
                        val best = latestPins.entries.map { (k, n) ->
                            val p = normToContent(n, rect)
                            Triple(k, p, hypot(startContent.x - p.x, startContent.y - p.y))
                        }.minByOrNull { it.third }
                        if (best != null && best.third <= hitR) {
                            hitPin = best.first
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
                        if (hypot(ch.position.x - startView.x, ch.position.y - startView.y) > dragSlopPx) moved = true
                        if (!multiTouch && (hitCorner != null || hitPin != null)) {
                            val norm = contentToNorm(viewport.viewToContent(ch.position, canvasSize) + grabOffset, rect)
                            if (hitCorner != null) {
                                onUpdateCorner(hitCorner, norm)
                                activeDrag = GcdDragInfo(hitCorner.label, norm, Color(0xFF0F766E), ch.position)
                            } else if (hitPin != null) {
                                onPlacePin(hitPin, norm)
                                activeDrag = GcdDragInfo(hitPin.shortLabel, norm, gcdPinColor(hitPin), ch.position)
                            }
                            ch.consume()
                        } else if (!multiTouch && !latestLocked && viewport.scale > 1.001f && moved) {
                            viewport.panBy(ch.position - ch.previousPosition, canvasSize)
                            ch.consume()
                        }
                    }

                    activeDrag = null
                    if (!multiTouch && !moved && hitPin == null && !calMode) {
                        onPlacePin(latestActivePin, contentToNorm(startContent, rect))
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rect = computePlotRect(IntSize(size.width.roundToInt(), size.height.roundToInt()))
            val cx = size.width / 2f; val cy = size.height / 2f

            withTransform({
                translate(left = cx + viewport.offsetX, top = cy + viewport.offsetY)
                scale(scaleX = viewport.scale, scaleY = viewport.scale, pivot = Offset.Zero)
                translate(left = -cx, top = -cy)
            }) {
                drawGcdScene(imageBitmap, rect, calibration, pins, isCalibrateMode, 1f / viewport.scale.coerceAtLeast(1f))
            }

            activeDrag?.let { drag ->
                val radius = loupeDiameterPx / 2f; val margin = 10.dp.toPx()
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
                        drawGcdScene(imageBitmap, rect, calibration, pins, isCalibrateMode, 1f / lZoom)
                    }
                    val ch = 10.dp.toPx()
                    drawLine(drag.accent, Offset(lc.x - ch, lc.y), Offset(lc.x + ch, lc.y), 1.6.dp.toPx())
                    drawLine(drag.accent, Offset(lc.x, lc.y - ch), Offset(lc.x, lc.y + ch), 1.6.dp.toPx())
                }
                drawCircle(drag.accent, radius, lc, style = Stroke(width = 2.4.dp.toPx()))
                val dPt = calibration.normToData(drag.normPoint)
                val text = dPt?.let { "${VoltammetryMathEngine.formatCompact(it.e, 1)} s, ${VoltammetryMathEngine.formatCompact(it.i, 3)} V" } ?: drag.label
                val tp = android.graphics.Paint().apply {
                    color = android.graphics.Color.WHITE; textSize = 9.5.sp.toPx(); isAntiAlias = true; isFakeBoldText = true; textAlign = android.graphics.Paint.Align.CENTER
                }
                val pw = max(loupeDiameterPx, tp.measureText(text) + 12.dp.toPx()); val ph = 18.dp.toPx()
                val pl = (lc.x - pw / 2f).coerceIn(4.dp.toPx(), size.width - pw - 4.dp.toPx())
                val ptTop = min(size.height - ph - 4.dp.toPx(), lc.y + radius + 5.dp.toPx())
                val bg = android.graphics.Paint().apply { color = android.graphics.Color.argb(235, 15, 23, 42); isAntiAlias = true }
                drawContext.canvas.nativeCanvas.drawRoundRect(pl, ptTop, pl + pw, ptTop + ph, ph / 2f, ph / 2f, bg)
                drawContext.canvas.nativeCanvas.drawText(text, pl + pw / 2f, ptTop + ph * 0.68f, tp)
            }
        }

        if (imageBitmap == null && pins.isEmpty()) {
            Surface(color = Color.White.copy(alpha = 0.92f), shape = RoundedCornerShape(12.dp), modifier = Modifier.align(Alignment.Center)) {
                Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No GCD Photo Loaded", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Tap Sample GCD or Import Image above", style = MaterialTheme.typography.bodySmall, color = Color(0xFF64748B))
                }
            }
        }
    }
}

private fun DrawScope.drawGcdScene(
    imageBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    plotRect: Rect,
    cal: CvCalibration2D,
    pins: Map<GcdPinKind, CvNormPoint>,
    isCalMode: Boolean,
    invScale: Float
) {
    drawRect(Color.White, plotRect.topLeft, Size(plotRect.width, plotRect.height))
    imageBitmap?.let {
        drawImage(it, dstOffset = IntOffset(plotRect.left.roundToInt(), plotRect.top.roundToInt()), dstSize = IntSize(plotRect.width.roundToInt().coerceAtLeast(1), plotRect.height.roundToInt().coerceAtLeast(1)))
    }
    fun pt(n: CvNormPoint) = Offset(plotRect.left + n.u * plotRect.width, plotRect.top + n.v * plotRect.height)
    val o = pt(cal.origin); val vx = pt(cal.xMax) - o; val vy = pt(cal.yMax) - o
    val dashed = PathEffect.dashPathEffect(floatArrayOf(6f * invScale, 6f * invScale))
    for (k in 0..4) {
        val f = k / 4f; val b = k == 0 || k == 4
        val c = Color(0xFF0F766E).copy(alpha = if (b) 0.42f else 0.14f)
        drawLine(c, o + vx * f, o + vx * f + vy, (if (b) 1.5f else 1f) * invScale, pathEffect = if (b) null else dashed)
        drawLine(c, o + vy * f, o + vy * f + vx, (if (b) 1.5f else 1f) * invScale, pathEffect = if (b) null else dashed)
    }

    // Highlight IR-drop segment between Vmax and IR
    val peak = pins[GcdPinKind.V_PEAK]?.let { pt(it) }
    val ir = pins[GcdPinKind.V_IR_DROP]?.let { pt(it) }
    if (peak != null && ir != null) {
        drawLine(Color(0xFFDC2626), peak, ir, 2.8f * invScale)
    }

    pins.forEach { (kind, norm) ->
        drawGcdCrosshair(pt(norm), kind.shortLabel, gcdPinColor(kind), !isCalMode, invScale)
    }
    drawGcdCrosshair(o, "Origin", Color(0xFF0F766E), isCalMode, invScale)
    drawGcdCrosshair(pt(cal.xMax), "t Max", Color(0xFF2563EB), isCalMode, invScale)
    drawGcdCrosshair(pt(cal.yMax), "V Max", Color(0xFF7C3AED), isCalMode, invScale)
}

private fun DrawScope.drawGcdCrosshair(center: Offset, label: String, color: Color, primary: Boolean, invScale: Float) {
    val r = (if (primary) 12f else 7.5f) * invScale
    drawCircle(Color.White.copy(alpha = 0.88f), r, center)
    drawCircle(color, r, center, style = Stroke(width = 2f * invScale))
    drawCircle(color, 2.8f * invScale, center)
    if (primary) {
        val tp = android.graphics.Paint().apply {
            this.color = android.graphics.Color.WHITE; textSize = 9.5.sp.toPx() * invScale; isAntiAlias = true; isFakeBoldText = true; textAlign = android.graphics.Paint.Align.CENTER
        }
        val w = tp.measureText(label) + 10f * invScale; val h = 14f * invScale
        val bg = android.graphics.Paint().apply {
            this.color = android.graphics.Color.argb(235, (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt()); isAntiAlias = true
        }
        drawContext.canvas.nativeCanvas.drawRoundRect(center.x - w / 2f, center.y - r - h - 4f * invScale, center.x + w / 2f, center.y - r - 4f * invScale, 4f * invScale, 4f * invScale, bg)
        drawContext.canvas.nativeCanvas.drawText(label, center.x, center.y - r - 7f * invScale, tp)
    }
}
