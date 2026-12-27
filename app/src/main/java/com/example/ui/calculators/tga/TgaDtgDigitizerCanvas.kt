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
private val CurveTeal = Color(0xFF0F766E)
private val CurveTealFill = Color(0x1C0F766E)
private val NodeSelectedPurple = Color(0xFF5E35B1)

private enum class TgaDragTarget {
    NONE,
    PAN_CANVAS,
    PIN_ORIGIN,
    PIN_X_MAX,
    PIN_Y_MAX,
    CURVE_NODE,
    BG_OR_TAP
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
 * Precision 2D TGA Digitizer Canvas:
 * - Free 2D draggable calibration crosshairs (Origin, X-Max, Y-Max) with inverse-scale hairlines & grid
 * - Dual source rendering: photographed TGA bitmap OR crisp vector curve from CSV/TXT
 * - 2-finger pinch-to-zoom (1×–6×) & pan across all modes
 * - Circular ~96.dp Magnifier Loupe (2.5× extra zoom) pinned in opposite upper corner during drags
 * - Trace Curve mode: tap along the thermogram curve to place connected points
 * - Adjust mode: drag any node cleanly to refine curve fidelity
 */
@Composable
fun TgaDtgDigitizerCanvas(
    bitmap: Bitmap?,
    points: List<TgaDtgPoint>,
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
    onAddPointAtNorm: (TgaDtgNormPoint) -> Unit,
    onMovePointToNorm: (String, TgaDtgNormPoint) -> Unit,
    onSelectPoint: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val baseHitRadiusPx = with(density) { 26.dp.toPx() }
    val minHitRadiusPx = with(density) { 16.dp.toPx() }
    val tapSlopPx = with(density) { 9.dp.toPx() }

    var activeFingerPosPx by remember { mutableStateOf<Offset?>(null) }
    var activeLoupeNorm by remember { mutableStateOf<TgaDtgNormPoint?>(null) }
    var activeLoupeLabel by remember { mutableStateOf<String?>(null) }

    val safeBitmap = if (sourceMode == TgaDtgSourceMode.PHOTO) bitmap?.takeUnless { it.isRecycled } else null
    val imageBitmap = remember(safeBitmap) { safeBitmap?.asImageBitmap() }

    val curMode by rememberUpdatedState(mode)
    val curCal by rememberUpdatedState(calibration)
    val curPoints by rememberUpdatedState(points)
    val curYUnit by rememberUpdatedState(yUnit)
    val curMassMg by rememberUpdatedState(initialMassMg)
    val curLocked by rememberUpdatedState(isZoomPanLocked)
    val curSourceMode by rememberUpdatedState(sourceMode)
    val curOnCheckpoint by rememberUpdatedState(onDragStartCheckpoint)
    val curOnSelectCorner by rememberUpdatedState(onSelectCorner)
    val curOnMoveCorner by rememberUpdatedState(onMoveCorner)
    val curOnAddPoint by rememberUpdatedState(onAddPointAtNorm)
    val curOnMovePoint by rememberUpdatedState(onMovePointToNorm)
    val curOnSelectPoint by rememberUpdatedState(onSelectPoint)

    val cornerTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val loupeTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 9.sp.toPx() }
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
    val pillOrange = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(235, 230, 81, 0) } }
    val loupeBadgeBg = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(226, 20, 24, 34) } }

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

        fun pointNorm(pt: TgaDtgPoint, cal: TgaDtgCalibration2D, unit: TgaDtgYUnit, m0: Double, src: TgaDtgSourceMode): TgaDtgNormPoint {
            val u = pt.normU
            val v = pt.normV
            return if (src == TgaDtgSourceMode.PHOTO && u != null && v != null) {
                TgaDtgNormPoint(u, v)
            } else {
                cal.dataToNorm(pt.temperatureC, pt.displayY(unit, m0)) ?: TgaDtgNormPoint(u ?: 0.5f, v ?: 0.5f)
            }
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

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("tga_digitizer_canvas")
                .pointerInput(baseLeft, baseTop, baseWidth, baseHeight, sourceMode) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val modeNow = curMode
                        val cal = curCal
                        val unitNow = curYUnit
                        val massNow = curMassMg
                        val srcNow = curSourceMode
                        val zNow = viewportState.zoomScale
                        val hitPx = (baseHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)

                        var target = TgaDragTarget.NONE
                        var draggedPointId: String? = null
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
                                if (nearest <= hitPx) {
                                    activeFingerPosPx = down.position
                                    target = when (nearest) {
                                        dO -> {
                                            curOnSelectCorner(TgaDtgCalCorner.ORIGIN)
                                            activeLoupeNorm = cal.origin
                                            activeLoupeLabel = "Origin"
                                            TgaDragTarget.PIN_ORIGIN
                                        }
                                        dX -> {
                                            curOnSelectCorner(TgaDtgCalCorner.X_MAX)
                                            activeLoupeNorm = cal.xMax
                                            activeLoupeLabel = "T Max"
                                            TgaDragTarget.PIN_X_MAX
                                        }
                                        else -> {
                                            curOnSelectCorner(TgaDtgCalCorner.Y_MAX)
                                            activeLoupeNorm = cal.yMax
                                            activeLoupeLabel = "Y Max"
                                            TgaDragTarget.PIN_Y_MAX
                                        }
                                    }
                                } else if (!curLocked && zNow > 1.02f) {
                                    target = TgaDragTarget.PAN_CANVAS
                                }
                            }

                            TgaDtgDigitizerMode.TRACE_CURVE -> {
                                val hitPt = curPoints.minByOrNull { pt ->
                                    (normToScreenLive(pointNorm(pt, cal, unitNow, massNow, srcNow)) - down.position).getDistance()
                                }
                                val dist = hitPt?.let {
                                    (normToScreenLive(pointNorm(it, cal, unitNow, massNow, srcNow)) - down.position).getDistance()
                                } ?: Float.MAX_VALUE
                                if (hitPt != null && dist <= hitPx * 0.72f) {
                                    draggedPointId = hitPt.id
                                    curOnSelectPoint(hitPt.id)
                                    activeFingerPosPx = down.position
                                    activeLoupeNorm = pointNorm(hitPt, cal, unitNow, massNow, srcNow)
                                    activeLoupeLabel = formatLoupeData(hitPt.temperatureC, hitPt.displayY(unitNow, massNow), unitNow)
                                    target = TgaDragTarget.CURVE_NODE
                                } else {
                                    target = TgaDragTarget.BG_OR_TAP
                                }
                            }

                            TgaDtgDigitizerMode.ADJUST -> {
                                val hitPt = curPoints.minByOrNull { pt ->
                                    (normToScreenLive(pointNorm(pt, cal, unitNow, massNow, srcNow)) - down.position).getDistance()
                                }
                                val dist = hitPt?.let {
                                    (normToScreenLive(pointNorm(it, cal, unitNow, massNow, srcNow)) - down.position).getDistance()
                                } ?: Float.MAX_VALUE
                                if (hitPt != null && dist <= hitPx) {
                                    draggedPointId = hitPt.id
                                    curOnSelectPoint(hitPt.id)
                                    activeFingerPosPx = down.position
                                    activeLoupeNorm = pointNorm(hitPt, cal, unitNow, massNow, srcNow)
                                    activeLoupeLabel = formatLoupeData(hitPt.temperatureC, hitPt.displayY(unitNow, massNow), unitNow)
                                    target = TgaDragTarget.CURVE_NODE
                                } else {
                                    target = TgaDragTarget.PAN_CANVAS
                                }
                            }
                        }

                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2) {
                                activeFingerPosPx = null
                                activeLoupeNorm = null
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
                                val norm = screenToNorm(change.position)
                                when (target) {
                                    TgaDragTarget.PIN_ORIGIN -> {
                                        if (movedBeyondSlop) ensureCheckpoint()
                                        activeFingerPosPx = change.position
                                        activeLoupeNorm = norm
                                        curOnMoveCorner(TgaDtgCalCorner.ORIGIN, norm)
                                        change.consume()
                                    }
                                    TgaDragTarget.PIN_X_MAX -> {
                                        if (movedBeyondSlop) ensureCheckpoint()
                                        activeFingerPosPx = change.position
                                        activeLoupeNorm = norm
                                        curOnMoveCorner(TgaDtgCalCorner.X_MAX, norm)
                                        change.consume()
                                    }
                                    TgaDragTarget.PIN_Y_MAX -> {
                                        if (movedBeyondSlop) ensureCheckpoint()
                                        activeFingerPosPx = change.position
                                        activeLoupeNorm = norm
                                        curOnMoveCorner(TgaDtgCalCorner.Y_MAX, norm)
                                        change.consume()
                                    }
                                    TgaDragTarget.CURVE_NODE -> {
                                        if (movedBeyondSlop) ensureCheckpoint()
                                        activeFingerPosPx = change.position
                                        activeLoupeNorm = norm
                                        draggedPointId?.let { id ->
                                            curOnMovePoint(id, norm)
                                            curCal.normToData(norm.u, norm.v)?.let { (tVal, yVal) ->
                                                activeLoupeLabel = formatLoupeData(tVal, yVal, unitNow)
                                            }
                                        }
                                        change.consume()
                                    }
                                    TgaDragTarget.BG_OR_TAP, TgaDragTarget.PAN_CANVAS -> {
                                        val z = viewportState.zoomScale
                                        if (movedBeyondSlop && !curLocked && z > 1.02f && delta != Offset.Zero) {
                                            viewportState.updateTransform(z, clampPan(viewportState.panOffset + delta, z))
                                            change.consume()
                                        }
                                    }
                                    TgaDragTarget.NONE -> Unit
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (!isMultiTouch && !movedBeyondSlop && target == TgaDragTarget.BG_OR_TAP) {
                            if (modeNow == TgaDtgDigitizerMode.TRACE_CURVE) {
                                curOnAddPoint(screenToNorm(startPos))
                            }
                        }

                        activeFingerPosPx = null
                        activeLoupeNorm = null
                        activeLoupeLabel = null
                    }
                }
        ) {
            val invScale = 1f / zoomScale.coerceAtLeast(1f)
            val hairlinePx = 1.5f.dp.toPx() * invScale.coerceIn(0.4f, 1f)

            // 1. Draw Photo Bitmap OR Crisp Vector TGA Plot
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
            } else if (points.isNotEmpty()) {
                drawVectorTgaPlot(
                    points = points,
                    calibration = calibration,
                    yUnit = yUnit,
                    initialMassMg = initialMassMg,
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

            // 2. Subtle Calibrated Grid Overlay (in Photo or Calibrate mode)
            if (mode == TgaDtgDigitizerMode.CALIBRATE || imageBitmap != null) {
                val gridColor = if (mode == TgaDtgDigitizerMode.CALIBRATE) {
                    CrosshairAmber.copy(alpha = 0.28f)
                } else {
                    Color(0xFF64748B).copy(alpha = 0.14f)
                }
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                for (step in 0..4) {
                    val f = step / 4.0
                    val xData = calibration.tMinC + f * (calibration.tMaxC - calibration.tMinC)
                    val yData = calibration.yMin + f * (calibration.yMaxVal - calibration.yMin)
                    val bx = calibration.dataToNorm(xData, calibration.yMin)?.let(::normToScreen)
                    val tx = calibration.dataToNorm(xData, calibration.yMaxVal)?.let(::normToScreen)
                    if (bx != null && tx != null) drawLine(gridColor, bx, tx, strokeWidth = 1f, pathEffect = dash)
                    val ly = calibration.dataToNorm(calibration.tMinC, yData)?.let(::normToScreen)
                    val ry = calibration.dataToNorm(calibration.tMaxC, yData)?.let(::normToScreen)
                    if (ly != null && ry != null) drawLine(gridColor, ly, ry, strokeWidth = 1f, pathEffect = dash)
                }
            }

            // 3. Connected Traced / Imported Curve Overlay on Photo mode (Vector mode already draws curve)
            val sortedPts = points.sortedBy { it.temperatureC }
            if (imageBitmap != null && sortedPts.size >= 2) {
                val path = Path()
                sortedPts.forEachIndexed { i, pt ->
                    val sp = normToScreen(pointNorm(pt, calibration, yUnit, initialMassMg, sourceMode))
                    if (i == 0) path.moveTo(sp.x, sp.y) else path.lineTo(sp.x, sp.y)
                }
                drawPath(
                    path = path,
                    color = Color(0xFF6D28D9).copy(alpha = 0.85f),
                    style = Stroke(width = 2.2f.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
                )
            }

            // 4. Curve Node Dots (always shown in Trace/Adjust; ultra-clean sizing for dense curves)
            if (sortedPts.isNotEmpty() && mode != TgaDtgDigitizerMode.CALIBRATE) {
                val isDense = sortedPts.size > 48
                val stride = if (isDense && mode == TgaDtgDigitizerMode.TRACE_CURVE) 3 else 1
                sortedPts.forEachIndexed { idx, pt ->
                    val isSelected = pt.id == selectedPointId
                    if (!isSelected && stride > 1 && idx % stride != 0 && idx != sortedPts.lastIndex) return@forEachIndexed
                    val sp = normToScreen(pointNorm(pt, calibration, yUnit, initialMassMg, sourceMode))
                    val outerR = when {
                        isSelected -> 7.5.dp.toPx()
                        isDense -> 3.0.dp.toPx()
                        else -> 5.0.dp.toPx()
                    }
                    val innerR = when {
                        isSelected -> 5.0.dp.toPx()
                        isDense -> 2.0.dp.toPx()
                        else -> 3.5.dp.toPx()
                    }
                    val dotColor = if (isSelected) NodeSelectedPurple else CurveTeal
                    if (isSelected || !isDense) {
                        drawCircle(Color.White, radius = outerR, center = sp)
                    }
                    drawCircle(dotColor, radius = innerR, center = sp)
                }
            }

            // 5. Free 2D Calibration Crosshairs (shown in Calibrate mode)
            if (mode == TgaDtgDigitizerMode.CALIBRATE) {
                val corners = listOf(
                    Triple(TgaDtgCalCorner.ORIGIN, calibration.origin, "Origin"),
                    Triple(TgaDtgCalCorner.X_MAX, calibration.xMax, "T Max"),
                    Triple(TgaDtgCalCorner.Y_MAX, calibration.yMax, "Y Max")
                )
                corners.forEach { (corner, norm, label) ->
                    val pt = normToScreen(norm)
                    val isSel = selectedCorner == corner
                    val cColor = if (isSel) CrosshairAmberDark else CrosshairAmber
                    val arm = (if (isSel) 18.dp else 14.dp).toPx()
                    drawLine(cColor, pt.copy(x = pt.x - arm), pt.copy(x = pt.x + arm), strokeWidth = hairlinePx * 1.4f)
                    drawLine(cColor, pt.copy(y = pt.y - arm), pt.copy(y = pt.y + arm), strokeWidth = hairlinePx * 1.4f)
                    drawCircle(Color.White, radius = (if (isSel) 9.dp else 7.dp).toPx(), center = pt)
                    drawCircle(cColor, radius = (if (isSel) 6.dp else 4.5.dp).toPx(), center = pt)

                    val tw = cornerTextPaint.measureText(label)
                    val lx = (pt.x + 12.dp.toPx()).coerceAtMost(canvasW - tw - 14.dp.toPx())
                    val ly = (pt.y - 10.dp.toPx()).coerceAtLeast(18.dp.toPx())
                    drawContext.canvas.nativeCanvas.drawRoundRect(
                        lx - 5.dp.toPx(), ly - 11.dp.toPx(), lx + tw + 5.dp.toPx(), ly + 4.dp.toPx(), 4.dp.toPx(), 4.dp.toPx(), pillOrange
                    )
                    drawContext.canvas.nativeCanvas.drawText(label, lx, ly, cornerTextPaint)
                }
            }

            // 6. Circular Magnifier Loupe (~96.dp, 2.5× extra zoom) in opposite upper corner during drag
            val finger = activeFingerPosPx
            val loupeNorm = activeLoupeNorm
            if (finger != null && loupeNorm != null) {
                val loupeRadius = 48.dp.toPx()
                val margin = 12.dp.toPx()
                val loupeCenter = Offset(
                    x = if (finger.x < canvasW / 2f) canvasW - loupeRadius - margin else loupeRadius + margin,
                    y = loupeRadius + margin
                )
                val targetScreen = normToScreen(loupeNorm)
                val extraZoom = 2.5f
                val clipCircle = Path().apply {
                    addOval(
                        Rect(
                            loupeCenter.x - loupeRadius,
                            loupeCenter.y - loupeRadius,
                            loupeCenter.x + loupeRadius,
                            loupeCenter.y + loupeRadius
                        )
                    )
                }
                drawCircle(Color.White, radius = loupeRadius, center = loupeCenter)
                clipPath(clipCircle) {
                    if (imageBitmap != null) {
                        val imgTL = normToScreen(TgaDtgNormPoint(0f, 0f))
                        val imgBR = normToScreen(TgaDtgNormPoint(1f, 1f))
                        val dstLeft = loupeCenter.x + (imgTL.x - targetScreen.x) * extraZoom
                        val dstTop = loupeCenter.y + (imgTL.y - targetScreen.y) * extraZoom
                        val dstW = (imgBR.x - imgTL.x) * extraZoom
                        val dstH = (imgBR.y - imgTL.y) * extraZoom
                        drawImage(
                            image = imageBitmap,
                            dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
                            dstSize = IntSize(dstW.roundToInt().coerceAtLeast(1), dstH.roundToInt().coerceAtLeast(1))
                        )
                    } else if (sortedPts.size >= 2) {
                        val path = Path()
                        sortedPts.forEachIndexed { idx, pt ->
                            val sp = normToScreen(pointNorm(pt, calibration, yUnit, initialMassMg, sourceMode))
                            val lx = loupeCenter.x + (sp.x - targetScreen.x) * extraZoom
                            val ly = loupeCenter.y + (sp.y - targetScreen.y) * extraZoom
                            if (idx == 0) path.moveTo(lx, ly) else path.lineTo(lx, ly)
                        }
                        drawPath(path, CurveTeal, style = Stroke(width = 2.6f.dp.toPx(), join = StrokeJoin.Round))
                    }
                    // Precision crosshair inside loupe
                    drawLine(CrosshairAmberDark, Offset(loupeCenter.x - loupeRadius, loupeCenter.y), Offset(loupeCenter.x + loupeRadius, loupeCenter.y), strokeWidth = 1.dp.toPx())
                    drawLine(CrosshairAmberDark, Offset(loupeCenter.x, loupeCenter.y - loupeRadius), Offset(loupeCenter.x, loupeCenter.y + loupeRadius), strokeWidth = 1.dp.toPx())
                }
                drawCircle(CrosshairAmberDark, radius = loupeRadius, center = loupeCenter, style = Stroke(width = 2.5.dp.toPx()))
                activeLoupeLabel?.let { lbl ->
                    val tw = cornerTextPaint.measureText(lbl) + 12.dp.toPx()
                    val by = loupeCenter.y + loupeRadius - 10.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawRoundRect(
                        loupeCenter.x - tw / 2f, by - 9.dp.toPx(), loupeCenter.x + tw / 2f, by + 6.dp.toPx(), 5.dp.toPx(), 5.dp.toPx(), loupeBadgeBg
                    )
                    drawContext.canvas.nativeCanvas.drawText(lbl, loupeCenter.x, by + 2.dp.toPx(), loupeTextPaint)
                }
            }
        }
    }
}

private fun formatLoupeData(t: Double, yVal: Double, unit: TgaDtgYUnit): String {
    return String.format(Locale.US, "%.0f°C · %.1f%s", t, yVal, unit.unitSuffix)
}

private fun DrawScope.drawVectorTgaPlot(
    points: List<TgaDtgPoint>,
    calibration: TgaDtgCalibration2D,
    yUnit: TgaDtgYUnit,
    initialMassMg: Double,
    normToScreen: (TgaDtgNormPoint) -> Offset,
    axisTextPaint: Paint,
    axisYTextPaint: Paint
) {
    val o = normToScreen(calibration.origin)
    val xEnd = normToScreen(calibration.xMax)
    val yEnd = normToScreen(calibration.yMax)
    val topRight = calibration.dataToNorm(calibration.tMaxC, calibration.yMaxVal)?.let(normToScreen)
        ?: Offset(xEnd.x, yEnd.y)

    // Axes & frame border
    val borderPath = Path().apply {
        moveTo(o.x, o.y)
        lineTo(xEnd.x, xEnd.y)
        lineTo(topRight.x, topRight.y)
        lineTo(yEnd.x, yEnd.y)
        close()
    }
    drawPath(borderPath, Color(0xFF334155), style = Stroke(width = 1.6f.dp.toPx()))

    // Axis ticks & faint grid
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
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.0f", xv),
                bp.x,
                bp.y + 15.dp.toPx(),
                axisTextPaint
            )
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
            drawContext.canvas.nativeCanvas.drawText(
                yLbl,
                lp.x - 6.dp.toPx(),
                lp.y + 3.dp.toPx(),
                axisYTextPaint
            )
        }
    }

    // Decimate gracefully for ultra-large files
    val sorted = points.sortedBy { it.temperatureC }
    val stride = (sorted.size / 1200).coerceAtLeast(1)
    val sampled = if (stride == 1) sorted else sorted.filterIndexed { i, _ -> i % stride == 0 || i == sorted.lastIndex }

    val strokePath = Path()
    val fillPath = Path()
    var firstScreen: Offset? = null
    var lastScreen: Offset? = null
    sampled.forEach { pt ->
        val norm = calibration.dataToNorm(pt.temperatureC, pt.displayY(yUnit, initialMassMg)) ?: return@forEach
        val sp = normToScreen(norm)
        if (firstScreen == null) {
            firstScreen = sp
            strokePath.moveTo(sp.x, sp.y)
            val basePt = calibration.dataToNorm(pt.temperatureC, calibration.yMin)?.let(normToScreen) ?: o
            fillPath.moveTo(basePt.x, basePt.y)
            fillPath.lineTo(sp.x, sp.y)
        } else {
            strokePath.lineTo(sp.x, sp.y)
            fillPath.lineTo(sp.x, sp.y)
        }
        lastScreen = sp
    }
    if (lastScreen != null) {
        val lastBase = calibration.dataToNorm(sampled.last().temperatureC, calibration.yMin)?.let(normToScreen) ?: xEnd
        fillPath.lineTo(lastBase.x, lastBase.y)
        fillPath.close()
        drawPath(fillPath, CurveTealFill)
        drawPath(strokePath, CurveTeal, style = Stroke(width = 2.2f.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
    }

    // Bottom X-axis title
    drawContext.canvas.nativeCanvas.drawText(
        "Temperature (°C)",
        (o.x + xEnd.x) / 2f,
        o.y + 28.dp.toPx(),
        axisTextPaint
    )
}
