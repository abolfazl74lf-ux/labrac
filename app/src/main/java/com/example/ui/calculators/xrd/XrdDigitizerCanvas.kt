package com.example.ui.calculators.xrd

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
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

internal const val XRD_MIN_ZOOM = 1f
internal const val XRD_MAX_ZOOM = 6f

private val CrosshairOrange = Color(0xFFFF9800)
private val CrosshairOrangeDark = Color(0xFFE65100)
private val CurveBlue = Color(0xFF1E40AF)
private val CurveFillBlue = Color(0x1C2563EB)
private val PeakTeal = Color(0xFF00695C)
private val PeakSelectedPurple = Color(0xFF5E35B1)
private val FwhmMagenta = Color(0xFFD81B60)

private enum class XrdDragTarget {
    NONE,
    PAN_CANVAS,
    PIN_ORIGIN,
    PIN_X_MAX,
    PIN_Y_MAX,
    PEAK_PIN,
    FWHM_LEFT,
    FWHM_RIGHT,
    PEAK_BG_OR_TAP
}

@Stable
class XrdViewportState {
    var zoomScale by mutableFloatStateOf(XRD_MIN_ZOOM)
        private set
    var panOffset by mutableStateOf(Offset.Zero)
        private set

    fun updateTransform(newScale: Float, newPan: Offset) {
        zoomScale = newScale.coerceIn(XRD_MIN_ZOOM, XRD_MAX_ZOOM)
        panOffset = if (zoomScale <= 1.001f) Offset.Zero else newPan
    }

    fun stepZoom(factor: Float) {
        val target = (zoomScale * factor).coerceIn(XRD_MIN_ZOOM, XRD_MAX_ZOOM)
        val ratio = if (zoomScale > 0f) target / zoomScale else 1f
        zoomScale = target
        panOffset = if (target <= 1.001f) Offset.Zero else panOffset * ratio
    }

    fun reset() {
        zoomScale = XRD_MIN_ZOOM
        panOffset = Offset.Zero
    }
}

@Composable
fun rememberXrdViewportState(): XrdViewportState = remember { XrdViewportState() }

/**
 * Precision 2D XRD Digitizer Canvas matching UV-Vis Band Gap ergonomics:
 * - Free 2D draggable crosshairs (Origin, X-Max, Y-Max) with calibrated grid overlay
 * - Dual source rendering: Photo bitmap OR crisp vector Raw XY diffractogram
 * - 2-finger pinch-to-zoom (1×–6×) & pan across all modes
 * - Circular 96.dp Magnifier Loupe (2.5×) in opposite upper corner during drags
 * - Pick Peaks mode: tap to drop numbered pins capturing exact 2θ and I; drag to fine-tune
 * - Measure FWHM mode: draggable horizontal half-maximum calipers to measure peak width β (°)
 * - Reserved `overlayPhases` hook for Step 2 color-coded reference stick patterns (hkl)
 */
@Composable
fun XrdDigitizerCanvas(
    bitmap: Bitmap?,
    rawXyPoints: List<XrdXyPoint>,
    sourceMode: XrdSourceMode,
    calibration: XrdCalibration2D,
    mode: XrdDigitizerMode,
    selectedCorner: XrdCalCorner?,
    peaks: List<XrdPeak>,
    selectedPeakId: String?,
    isZoomPanLocked: Boolean,
    viewportState: XrdViewportState,
    overlayPhases: List<XrdOverlayPhase> = emptyList(),
    onSelectCorner: (XrdCalCorner?) -> Unit,
    onMoveCorner: (XrdCalCorner, XrdNormPoint) -> Unit,
    onAddPeakAtNorm: (XrdNormPoint) -> Unit,
    onMovePeakToNorm: (String, XrdNormPoint) -> Unit,
    onSelectPeak: (String?) -> Unit,
    onUpdateFwhmCalipers: (peakId: String, leftDeg: Double, rightDeg: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val baseHitRadiusPx = with(density) { 26.dp.toPx() }
    val minHitRadiusPx = with(density) { 16.dp.toPx() }
    val tapSlopPx = with(density) { 9.dp.toPx() }

    var activeFingerPosPx by remember { mutableStateOf<Offset?>(null) }
    var activeLoupeNorm by remember { mutableStateOf<XrdNormPoint?>(null) }
    var activeLoupeLabel by remember { mutableStateOf<String?>(null) }

    val safeBitmap = if (sourceMode == XrdSourceMode.PHOTO) bitmap?.takeUnless { it.isRecycled } else null
    val imageBitmap = remember(safeBitmap) { safeBitmap?.asImageBitmap() }

    val curMode by rememberUpdatedState(mode)
    val curCal by rememberUpdatedState(calibration)
    val curPeaks by rememberUpdatedState(peaks)
    val curSelectedPeakId by rememberUpdatedState(selectedPeakId)
    val curLocked by rememberUpdatedState(isZoomPanLocked)
    val curOnSelectCorner by rememberUpdatedState(onSelectCorner)
    val curOnMoveCorner by rememberUpdatedState(onMoveCorner)
    val curOnAddPeak by rememberUpdatedState(onAddPeakAtNorm)
    val curOnMovePeak by rememberUpdatedState(onMovePeakToNorm)
    val curOnSelectPeak by rememberUpdatedState(onSelectPeak)
    val curOnUpdateFwhm by rememberUpdatedState(onUpdateFwhmCalipers)

    val cornerTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val peakTextPaint = remember(density) {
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
    val stickTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 8.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val pillOrange = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(232, 230, 81, 0) } }
    val pillTeal = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(232, 0, 105, 92) } }
    val pillPurple = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(245, 94, 53, 177) } }
    val pillMagenta = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(242, 216, 27, 96) } }
    val loupeBadgeBg = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(220, 20, 24, 34) } }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .clipToBounds()
            .testTag("xrd_digitizer_canvas_container")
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

        fun normToScreenLive(p: XrdNormPoint): Offset {
            val z = viewportState.zoomScale
            val pOff = clampPan(viewportState.panOffset, z)
            val cx = baseLeft + p.u * baseWidth
            val cy = baseTop + p.v * baseHeight
            return Offset(
                center.x + (cx - center.x) * z + pOff.x,
                center.y + (cy - center.y) * z + pOff.y
            )
        }

        fun screenToNorm(screenPos: Offset): XrdNormPoint {
            val z = viewportState.zoomScale
            val pOff = clampPan(viewportState.panOffset, z)
            val cx = center.x + (screenPos.x - center.x - pOff.x) / z
            val cy = center.y + (screenPos.y - center.y - pOff.y) / z
            val u = ((cx - baseLeft) / baseWidth).coerceIn(0f, 1f)
            val v = ((cy - baseTop) / baseHeight).coerceIn(0f, 1f)
            return XrdNormPoint(u, v)
        }

        fun peakTipNorm(pk: XrdPeak, cal: XrdCalibration2D): XrdNormPoint {
            val mapped = cal.dataToNorm(pk.twoThetaDeg, cal.intensityMin + pk.rawIntensity)
            return if (pk.normU != null && pk.normV != null && sourceMode == XrdSourceMode.PHOTO) {
                XrdNormPoint(pk.normU, pk.normV)
            } else {
                mapped ?: XrdNormPoint(pk.normU ?: 0.5f, pk.normV ?: 0.5f)
            }
        }

        val zoomScale = viewportState.zoomScale
        val panOffset = clampPan(viewportState.panOffset, zoomScale)

        fun normToScreen(p: XrdNormPoint): Offset {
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
                .testTag("xrd_digitizer_canvas")
                .pointerInput(baseLeft, baseTop, baseWidth, baseHeight, sourceMode) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val modeNow = curMode
                        val cal = curCal
                        val zNow = viewportState.zoomScale
                        val hitPx = (baseHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)

                        var target = XrdDragTarget.NONE
                        var draggedPeakId: String? = null
                        var isMultiTouch = false
                        var movedBeyondSlop = false
                        val startPos = down.position

                        when (modeNow) {
                            XrdDigitizerMode.CALIBRATE -> {
                                val dO = (normToScreenLive(cal.origin) - down.position).getDistance()
                                val dX = (normToScreenLive(cal.xMax) - down.position).getDistance()
                                val dY = (normToScreenLive(cal.yMax) - down.position).getDistance()
                                val nearest = min(dO, min(dX, dY))
                                if (nearest <= hitPx) {
                                    activeFingerPosPx = down.position
                                    target = when (nearest) {
                                        dO -> {
                                            curOnSelectCorner(XrdCalCorner.ORIGIN)
                                            activeLoupeNorm = cal.origin
                                            activeLoupeLabel = "Origin"
                                            XrdDragTarget.PIN_ORIGIN
                                        }
                                        dX -> {
                                            curOnSelectCorner(XrdCalCorner.X_MAX)
                                            activeLoupeNorm = cal.xMax
                                            activeLoupeLabel = "X-Max"
                                            XrdDragTarget.PIN_X_MAX
                                        }
                                        else -> {
                                            curOnSelectCorner(XrdCalCorner.Y_MAX)
                                            activeLoupeNorm = cal.yMax
                                            activeLoupeLabel = "Y-Max"
                                            XrdDragTarget.PIN_Y_MAX
                                        }
                                    }
                                } else if (!curLocked && zNow > 1.02f) {
                                    target = XrdDragTarget.PAN_CANVAS
                                }
                            }

                            XrdDigitizerMode.PICK_PEAKS -> {
                                val hitPeak = curPeaks.minByOrNull { pk ->
                                    (normToScreenLive(peakTipNorm(pk, cal)) - down.position).getDistance()
                                }
                                val dist = hitPeak?.let {
                                    (normToScreenLive(peakTipNorm(it, cal)) - down.position).getDistance()
                                } ?: Float.MAX_VALUE
                                if (hitPeak != null && dist <= hitPx) {
                                    target = XrdDragTarget.PEAK_PIN
                                    draggedPeakId = hitPeak.id
                                    curOnSelectPeak(hitPeak.id)
                                    activeFingerPosPx = down.position
                                    activeLoupeNorm = peakTipNorm(hitPeak, cal)
                                    activeLoupeLabel = String.format(Locale.US, "%.2f°", hitPeak.twoThetaDeg)
                                } else {
                                    target = XrdDragTarget.PEAK_BG_OR_TAP
                                }
                            }

                            XrdDigitizerMode.MEASURE_FWHM -> {
                                val selPk = curPeaks.firstOrNull { it.id == curSelectedPeakId }
                                if (selPk != null) {
                                    val halfI = cal.intensityMin + selPk.rawIntensity * 0.5
                                    val leftDeg = selPk.fwhmLeftDeg ?: (selPk.twoThetaDeg - (selPk.fwhmDeg ?: 0.8) * 0.5)
                                    val rightDeg = selPk.fwhmRightDeg ?: (selPk.twoThetaDeg + (selPk.fwhmDeg ?: 0.8) * 0.5)
                                    val lNorm = cal.dataToNorm(leftDeg, halfI)
                                    val rNorm = cal.dataToNorm(rightDeg, halfI)
                                    val dL = lNorm?.let { (normToScreenLive(it) - down.position).getDistance() } ?: Float.MAX_VALUE
                                    val dR = rNorm?.let { (normToScreenLive(it) - down.position).getDistance() } ?: Float.MAX_VALUE
                                    val minHandle = min(dL, dR)
                                    if (minHandle <= hitPx * 1.15f) {
                                        draggedPeakId = selPk.id
                                        activeFingerPosPx = down.position
                                        target = if (dL <= dR) {
                                            activeLoupeNorm = lNorm
                                            activeLoupeLabel = String.format(Locale.US, "L: %.2f°", leftDeg)
                                            XrdDragTarget.FWHM_LEFT
                                        } else {
                                            activeLoupeNorm = rNorm
                                            activeLoupeLabel = String.format(Locale.US, "R: %.2f°", rightDeg)
                                            XrdDragTarget.FWHM_RIGHT
                                        }
                                    } else {
                                        target = XrdDragTarget.PEAK_BG_OR_TAP
                                    }
                                } else {
                                    target = XrdDragTarget.PEAK_BG_OR_TAP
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
                                target = XrdDragTarget.NONE

                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val oldScale = viewportState.zoomScale
                                val oldPan = clampPan(viewportState.panOffset, oldScale)
                                val newScale = (oldScale * zoomChange).coerceIn(XRD_MIN_ZOOM, XRD_MAX_ZOOM)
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
                                    XrdDragTarget.PIN_ORIGIN -> {
                                        activeFingerPosPx = change.position
                                        activeLoupeNorm = norm
                                        curOnMoveCorner(XrdCalCorner.ORIGIN, norm)
                                        change.consume()
                                    }
                                    XrdDragTarget.PIN_X_MAX -> {
                                        activeFingerPosPx = change.position
                                        activeLoupeNorm = norm
                                        curOnMoveCorner(XrdCalCorner.X_MAX, norm)
                                        change.consume()
                                    }
                                    XrdDragTarget.PIN_Y_MAX -> {
                                        activeFingerPosPx = change.position
                                        activeLoupeNorm = norm
                                        curOnMoveCorner(XrdCalCorner.Y_MAX, norm)
                                        change.consume()
                                    }
                                    XrdDragTarget.PEAK_PIN -> {
                                        activeFingerPosPx = change.position
                                        activeLoupeNorm = norm
                                        draggedPeakId?.let { id ->
                                            curOnMovePeak(id, norm)
                                            curCal.normToData(norm.u, norm.v)?.let { (tt, _) ->
                                                activeLoupeLabel = String.format(Locale.US, "%.2f°", tt)
                                            }
                                        }
                                        change.consume()
                                    }
                                    XrdDragTarget.FWHM_LEFT, XrdDragTarget.FWHM_RIGHT -> {
                                        activeFingerPosPx = change.position
                                        activeLoupeNorm = norm
                                        val selPk = curPeaks.firstOrNull { it.id == draggedPeakId }
                                        val dataPt = curCal.normToData(norm.u, norm.v)
                                        if (selPk != null && dataPt != null) {
                                            val curL = selPk.fwhmLeftDeg ?: (selPk.twoThetaDeg - 0.4)
                                            val curR = selPk.fwhmRightDeg ?: (selPk.twoThetaDeg + 0.4)
                                            val newL = if (target == XrdDragTarget.FWHM_LEFT) dataPt.first else curL
                                            val newR = if (target == XrdDragTarget.FWHM_RIGHT) dataPt.first else curR
                                            curOnUpdateFwhm(selPk.id, newL, newR)
                                            activeLoupeLabel = String.format(Locale.US, "β=%.2f°", abs(newR - newL))
                                        }
                                        change.consume()
                                    }
                                    XrdDragTarget.PEAK_BG_OR_TAP, XrdDragTarget.PAN_CANVAS -> {
                                        val z = viewportState.zoomScale
                                        if (movedBeyondSlop && !curLocked && z > 1.02f && delta != Offset.Zero) {
                                            viewportState.updateTransform(z, clampPan(viewportState.panOffset + delta, z))
                                            change.consume()
                                        }
                                    }
                                    XrdDragTarget.NONE -> Unit
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        // Handle tap actions
                        if (!isMultiTouch && !movedBeyondSlop && target == XrdDragTarget.PEAK_BG_OR_TAP) {
                            if (modeNow == XrdDigitizerMode.PICK_PEAKS) {
                                curOnAddPeak(screenToNorm(startPos))
                            } else if (modeNow == XrdDigitizerMode.MEASURE_FWHM) {
                                val hitPeak = curPeaks.minByOrNull { pk ->
                                    (normToScreenLive(peakTipNorm(pk, curCal)) - startPos).getDistance()
                                }
                                if (hitPeak != null) {
                                    curOnSelectPeak(hitPeak.id)
                                }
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

            // 1. Draw Photo Bitmap OR Raw XY Vector Diffractogram
            if (imageBitmap != null) {
                val topLeft = normToScreen(XrdNormPoint(0f, 0f))
                val bottomRight = normToScreen(XrdNormPoint(1f, 1f))
                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
                    dstSize = IntSize(
                        (bottomRight.x - topLeft.x).roundToInt().coerceAtLeast(1),
                        (bottomRight.y - topLeft.y).roundToInt().coerceAtLeast(1)
                    )
                )
            } else if (sourceMode == XrdSourceMode.RAW_XY && rawXyPoints.isNotEmpty()) {
                drawRawXyPlot(
                    rawXyPoints = rawXyPoints,
                    calibration = calibration,
                    normToScreen = ::normToScreen,
                    axisTextPaint = axisTextPaint,
                    axisYTextPaint = axisYTextPaint
                )
            } else {
                // Empty frame guide
                val o = normToScreen(calibration.origin)
                val xEnd = normToScreen(calibration.xMax)
                val yEnd = normToScreen(calibration.yMax)
                drawLine(Color(0xFFCBD5E1), o, xEnd, strokeWidth = 2f)
                drawLine(Color(0xFFCBD5E1), o, yEnd, strokeWidth = 2f)
                drawContext.canvas.nativeCanvas.drawText(
                    "Tap Sample XRD, Import Photo, or Import / Paste XY",
                    canvasW / 2f,
                    canvasH / 2f,
                    axisTextPaint
                )
            }

            // 2. Subtle Calibrated Grid Overlay (in Photo mode or Calibrate mode)
            if (mode == XrdDigitizerMode.CALIBRATE || imageBitmap != null) {
                val gridColor = if (mode == XrdDigitizerMode.CALIBRATE) {
                    CrosshairOrange.copy(alpha = 0.28f)
                } else {
                    Color(0xFF64748B).copy(alpha = 0.14f)
                }
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                for (step in 0..4) {
                    val f = step / 4.0
                    val xData = calibration.twoThetaMin + f * (calibration.twoThetaMax - calibration.twoThetaMin)
                    val yData = calibration.intensityMin + f * (calibration.intensityMax - calibration.intensityMin)
                    val bx = calibration.dataToNorm(xData, calibration.intensityMin)?.let(::normToScreen)
                    val tx = calibration.dataToNorm(xData, calibration.intensityMax)?.let(::normToScreen)
                    if (bx != null && tx != null) drawLine(gridColor, bx, tx, strokeWidth = 1f, pathEffect = dash)
                    val ly = calibration.dataToNorm(calibration.twoThetaMin, yData)?.let(::normToScreen)
                    val ry = calibration.dataToNorm(calibration.twoThetaMax, yData)?.let(::normToScreen)
                    if (ly != null && ry != null) drawLine(gridColor, ly, ry, strokeWidth = 1f, pathEffect = dash)
                }
            }

            // 3. Reserved Step 2 Hook: Color-coded Reference Phase Stick Patterns (hkl)
            overlayPhases.forEach { phase ->
                val pColor = Color(phase.colorArgb.toInt())
                stickTextPaint.color = phase.colorArgb.toInt()
                phase.sticks.forEach { stick ->
                    if (stick.twoThetaDeg !in calibration.twoThetaMin..calibration.twoThetaMax) return@forEach
                    val topVal = calibration.intensityMin + (stick.relIntensity / 100.0) * (calibration.intensityMax - calibration.intensityMin)
                    val bot = calibration.dataToNorm(stick.twoThetaDeg, calibration.intensityMin)?.let(::normToScreen)
                    val top = calibration.dataToNorm(stick.twoThetaDeg, topVal)?.let(::normToScreen)
                    if (bot != null && top != null) {
                        drawLine(pColor.copy(alpha = 0.85f), bot, top, strokeWidth = 2.6f.dp.toPx(), cap = StrokeCap.Round)
                        if (stick.hklLabel.isNotBlank()) {
                            drawContext.canvas.nativeCanvas.drawText(stick.hklLabel, top.x, top.y - 4.dp.toPx(), stickTextPaint)
                        }
                    }
                }
            }

            // 4. Numbered Peak Pins & Vertical Stems
            val sortedForPins = peaks.sortedBy { it.twoThetaDeg }
            sortedForPins.forEachIndexed { idx, pk ->
                val tipNorm = peakTipNorm(pk, calibration)
                val tip = normToScreen(tipNorm)
                val base = calibration.twoThetaToNormOnBaseline(pk.twoThetaDeg)?.let(::normToScreen)
                    ?: Offset(tip.x, normToScreen(calibration.origin).y)
                val isSelected = pk.id == selectedPeakId
                val pinColor = if (isSelected) PeakSelectedPurple else PeakTeal
                val bgPaint = if (isSelected) pillPurple else pillTeal

                drawLine(
                    color = pinColor.copy(alpha = if (isSelected) 0.9f else 0.55f),
                    start = base,
                    end = tip,
                    strokeWidth = if (isSelected) 2.2f.dp.toPx() else 1.4f.dp.toPx(),
                    pathEffect = if (isSelected) null else PathEffect.dashPathEffect(floatArrayOf(5f, 4f))
                )
                drawCircle(Color.White, radius = (if (isSelected) 7.dp else 5.5.dp).toPx(), center = tip)
                drawCircle(pinColor, radius = (if (isSelected) 5.dp else 4.dp).toPx(), center = tip)

                val badge = "${idx + 1}"
                val bw = 18.dp.toPx()
                val bh = 15.dp.toPx()
                val bx = tip.x
                val by = (tip.y - 16.dp.toPx()).coerceAtLeast(bh)
                drawContext.canvas.nativeCanvas.drawRoundRect(
                    bx - bw / 2f, by - bh / 2f, bx + bw / 2f, by + bh / 2f, 5.dp.toPx(), 5.dp.toPx(), bgPaint
                )
                drawContext.canvas.nativeCanvas.drawText(badge, bx, by + 3.dp.toPx(), peakTextPaint)
            }

            // 5. FWHM Horizontal Calipers (Measure FWHM Mode)
            if (mode == XrdDigitizerMode.MEASURE_FWHM) {
                val selPk = peaks.firstOrNull { it.id == selectedPeakId }
                if (selPk != null) {
                    val halfI = calibration.intensityMin + selPk.rawIntensity * 0.5
                    val leftDeg = selPk.fwhmLeftDeg ?: (selPk.twoThetaDeg - (selPk.fwhmDeg ?: 0.8) * 0.5)
                    val rightDeg = selPk.fwhmRightDeg ?: (selPk.twoThetaDeg + (selPk.fwhmDeg ?: 0.8) * 0.5)
                    val lPt = calibration.dataToNorm(leftDeg, halfI)?.let(::normToScreen)
                    val rPt = calibration.dataToNorm(rightDeg, halfI)?.let(::normToScreen)
                    if (lPt != null && rPt != null) {
                        drawLine(FwhmMagenta, lPt, rPt, strokeWidth = 2.6f.dp.toPx())
                        // Vertical caliper ticks
                        val tickH = 12.dp.toPx()
                        drawLine(FwhmMagenta, lPt.copy(y = lPt.y - tickH), lPt.copy(y = lPt.y + tickH), strokeWidth = 2.dp.toPx())
                        drawLine(FwhmMagenta, rPt.copy(y = rPt.y - tickH), rPt.copy(y = rPt.y + tickH), strokeWidth = 2.dp.toPx())
                        // Draggable handle circles
                        listOf(lPt, rPt).forEach { hp ->
                            drawCircle(Color.White, radius = 8.dp.toPx(), center = hp)
                            drawCircle(FwhmMagenta, radius = 6.dp.toPx(), center = hp)
                        }
                        val mid = Offset((lPt.x + rPt.x) / 2f, (lPt.y + rPt.y) / 2f - 14.dp.toPx())
                        val lbl = String.format(Locale.US, "FWHM = %.2f°", abs(rightDeg - leftDeg))
                        val w = peakTextPaint.measureText(lbl) + 14.dp.toPx()
                        drawContext.canvas.nativeCanvas.drawRoundRect(
                            mid.x - w / 2f, mid.y - 10.dp.toPx(), mid.x + w / 2f, mid.y + 8.dp.toPx(), 6.dp.toPx(), 6.dp.toPx(), pillMagenta
                        )
                        drawContext.canvas.nativeCanvas.drawText(lbl, mid.x, mid.y + 2.dp.toPx(), peakTextPaint)
                    }
                }
            }

            // 6. Free 2D Calibration Crosshairs (shown in Calibrate mode)
            if (mode == XrdDigitizerMode.CALIBRATE) {
                val corners = listOf(
                    Triple(XrdCalCorner.ORIGIN, calibration.origin, "Origin"),
                    Triple(XrdCalCorner.X_MAX, calibration.xMax, "2θ Max"),
                    Triple(XrdCalCorner.Y_MAX, calibration.yMax, "I Max")
                )
                corners.forEach { (corner, norm, label) ->
                    val pt = normToScreen(norm)
                    val isSel = selectedCorner == corner
                    val cColor = if (isSel) CrosshairOrangeDark else CrosshairOrange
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

            // 7. Circular Magnifier Loupe (~96.dp, 2.5× extra zoom) in opposite upper corner during drag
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
                    addOval(Rect(loupeCenter.x - loupeRadius, loupeCenter.y - loupeRadius, loupeCenter.x + loupeRadius, loupeCenter.y + loupeRadius))
                }
                drawCircle(Color.White, radius = loupeRadius, center = loupeCenter)
                clipPath(clipCircle) {
                    if (imageBitmap != null) {
                        val imgTL = normToScreen(XrdNormPoint(0f, 0f))
                        val imgBR = normToScreen(XrdNormPoint(1f, 1f))
                        val dstLeft = loupeCenter.x + (imgTL.x - targetScreen.x) * extraZoom
                        val dstTop = loupeCenter.y + (imgTL.y - targetScreen.y) * extraZoom
                        val dstW = (imgBR.x - imgTL.x) * extraZoom
                        val dstH = (imgBR.y - imgTL.y) * extraZoom
                        drawImage(
                            image = imageBitmap,
                            dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
                            dstSize = IntSize(dstW.roundToInt().coerceAtLeast(1), dstH.roundToInt().coerceAtLeast(1))
                        )
                    } else if (rawXyPoints.isNotEmpty()) {
                        val path = Path()
                        var started = false
                        rawXyPoints.forEach { pt ->
                            val n = calibration.dataToNorm(pt.twoTheta, pt.intensity) ?: return@forEach
                            val sp = normToScreen(n)
                            val lx = loupeCenter.x + (sp.x - targetScreen.x) * extraZoom
                            val ly = loupeCenter.y + (sp.y - targetScreen.y) * extraZoom
                            if (!started) {
                                path.moveTo(lx, ly)
                                started = true
                            } else path.lineTo(lx, ly)
                        }
                        drawPath(path, CurveBlue, style = Stroke(width = 2.5f.dp.toPx(), join = StrokeJoin.Round))
                    }
                    // Precision crosshair inside loupe
                    drawLine(CrosshairOrangeDark, Offset(loupeCenter.x - loupeRadius, loupeCenter.y), Offset(loupeCenter.x + loupeRadius, loupeCenter.y), strokeWidth = 1.dp.toPx())
                    drawLine(CrosshairOrangeDark, Offset(loupeCenter.x, loupeCenter.y - loupeRadius), Offset(loupeCenter.x, loupeCenter.y + loupeRadius), strokeWidth = 1.dp.toPx())
                }
                drawCircle(CrosshairOrangeDark, radius = loupeRadius, center = loupeCenter, style = Stroke(width = 2.5f.dp.toPx()))
                activeLoupeLabel?.let { lbl ->
                    val tw = cornerTextPaint.measureText(lbl) + 12.dp.toPx()
                    val by = loupeCenter.y + loupeRadius - 10.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawRoundRect(
                        loupeCenter.x - tw / 2f, by - 9.dp.toPx(), loupeCenter.x + tw / 2f, by + 6.dp.toPx(), 5.dp.toPx(), 5.dp.toPx(), loupeBadgeBg
                    )
                    drawContext.canvas.nativeCanvas.drawText(lbl, loupeCenter.x, by + 2.dp.toPx(), peakTextPaint)
                }
            }
        }
    }
}

private fun DrawScope.drawRawXyPlot(
    rawXyPoints: List<XrdXyPoint>,
    calibration: XrdCalibration2D,
    normToScreen: (XrdNormPoint) -> Offset,
    axisTextPaint: Paint,
    axisYTextPaint: Paint
) {
    val o = normToScreen(calibration.origin)
    val xEnd = normToScreen(calibration.xMax)
    val yEnd = normToScreen(calibration.yMax)
    val topRight = calibration.dataToNorm(calibration.twoThetaMax, calibration.intensityMax)?.let(normToScreen)
        ?: Offset(xEnd.x, yEnd.y)

    // Axes & border
    val borderPath = Path().apply {
        moveTo(o.x, o.y)
        lineTo(xEnd.x, xEnd.y)
        lineTo(topRight.x, topRight.y)
        lineTo(yEnd.x, yEnd.y)
        close()
    }
    drawPath(borderPath, Color(0xFF334155), style = Stroke(width = 1.6f.dp.toPx()))

    // Axis ticks
    for (step in 0..5) {
        val f = step / 5.0
        val xv = calibration.twoThetaMin + f * (calibration.twoThetaMax - calibration.twoThetaMin)
        val bp = calibration.dataToNorm(xv, calibration.intensityMin)?.let(normToScreen)
        if (bp != null) {
            drawLine(Color(0xFF334155), bp, Offset(bp.x, bp.y + 4.dp.toPx()), strokeWidth = 1.2f.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.0f°", xv),
                bp.x,
                bp.y + 15.dp.toPx(),
                axisTextPaint
            )
        }
        val yv = calibration.intensityMin + f * (calibration.intensityMax - calibration.intensityMin)
        val lp = calibration.dataToNorm(calibration.twoThetaMin, yv)?.let(normToScreen)
        if (lp != null) {
            drawLine(Color(0xFF334155), Offset(lp.x - 4.dp.toPx(), lp.y), lp, strokeWidth = 1.2f.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.0f", yv),
                lp.x - 6.dp.toPx(),
                lp.y + 3.dp.toPx(),
                axisYTextPaint
            )
        }
    }

    // Decimate smoothly if file is huge while keeping peaks sharp
    val stride = (rawXyPoints.size / 1400).coerceAtLeast(1)
    val sampled = if (stride == 1) rawXyPoints else rawXyPoints.filterIndexed { i, _ -> i % stride == 0 || i == rawXyPoints.lastIndex }

    val strokePath = Path()
    val fillPath = Path()
    var firstScreen: Offset? = null
    var lastScreen: Offset? = null
    sampled.forEach { pt ->
        val norm = calibration.dataToNorm(pt.twoTheta, pt.intensity) ?: return@forEach
        val sp = normToScreen(norm)
        if (firstScreen == null) {
            firstScreen = sp
            strokePath.moveTo(sp.x, sp.y)
            val basePt = calibration.dataToNorm(pt.twoTheta, calibration.intensityMin)?.let(normToScreen) ?: o
            fillPath.moveTo(basePt.x, basePt.y)
            fillPath.lineTo(sp.x, sp.y)
        } else {
            strokePath.lineTo(sp.x, sp.y)
            fillPath.lineTo(sp.x, sp.y)
        }
        lastScreen = sp
    }
    if (lastScreen != null) {
        val lastBase = calibration.dataToNorm(sampled.last().twoTheta, calibration.intensityMin)?.let(normToScreen) ?: xEnd
        fillPath.lineTo(lastBase.x, lastBase.y)
        fillPath.close()
        drawPath(fillPath, CurveFillBlue)
        drawPath(strokePath, CurveBlue, style = Stroke(width = 1.8f.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
    }

    // Bottom X-axis title
    drawContext.canvas.nativeCanvas.drawText(
        "2θ (degrees)",
        (o.x + xEnd.x) / 2f,
        o.y + 28.dp.toPx(),
        axisTextPaint
    )
}
