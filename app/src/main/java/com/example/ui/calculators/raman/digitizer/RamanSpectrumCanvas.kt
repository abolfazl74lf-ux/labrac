package com.example.ui.calculators.raman.digitizer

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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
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
import com.example.data.ir.CalibrationPinType
import com.example.data.ir.IrCalibrationAxis
import com.example.data.ir.IrCalibrationEngine
import com.example.data.ir.IrMarker
import com.example.data.ir.NormalizedPoint
import com.example.data.raman.RamanRefPeak
import com.example.ui.calculators.raman.RamanCanvasMode
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

const val RAMAN_MIN_ZOOM = 1f
const val RAMAN_MAX_ZOOM = 6f

val RamanOverlayColorEmerald = Color(0xFF0F766E)
val RamanOverlayColorMagenta = Color(0xFFC026D3)

data class RamanCanvasOverlay(
    val id: String,
    val name: String,
    val color: Color,
    val peaks: List<RamanRefPeak>
)

private val CrosshairOrange = Color(0xFFFF9800)
private val CrosshairOrangeDark = Color(0xFFE65100)
private val SplitPurple = Color(0xFF7B1FA2)
private val SplitPurpleDark = Color(0xFF4A148C)
private val PeakPurple = Color(0xFF6750A4)
private val SelectedAmber = Color(0xFFFFB300)

private enum class RamanDragTarget {
    NONE,
    PAN_CANVAS,
    CAL_START,
    CAL_MID,
    CAL_END,
    PEAK_PIN,
    PEAK_BG_OR_TAP
}

private data class StaggeredRamanPeakLayout(
    val marker: IrMarker,
    val stemX: Float,
    val baselineY: Float,
    val label: String,
    val pillRect: Rect,
    val isSelected: Boolean,
    val row: Int
)

/**
 * Shared zoom/pan state matching UV-Vis Band Gap, 13C-NMR, and ¹H-NMR Analyzer so the sleek
 * toolbar strip outside the canvas frame controls `-`, `1×`, and `+` in sync with pinch gestures.
 */
@Stable
class RamanViewportState {
    var zoomScale by mutableFloatStateOf(RAMAN_MIN_ZOOM)
        private set
    var panOffset by mutableStateOf(Offset.Zero)
        private set

    fun updateTransform(newScale: Float, newPan: Offset) {
        zoomScale = newScale.coerceIn(RAMAN_MIN_ZOOM, RAMAN_MAX_ZOOM)
        panOffset = if (zoomScale <= 1.001f) Offset.Zero else newPan
    }

    fun stepZoom(factor: Float) {
        val target = (zoomScale * factor).coerceIn(RAMAN_MIN_ZOOM, RAMAN_MAX_ZOOM)
        val ratio = if (zoomScale > 0f) target / zoomScale else 1f
        zoomScale = target
        panOffset = if (target <= 1.001f) Offset.Zero else panOffset * ratio
    }

    fun reset() {
        zoomScale = RAMAN_MIN_ZOOM
        panOffset = Offset.Zero
    }
}

@Composable
fun rememberRamanViewportState(): RamanViewportState = remember { RamanViewportState() }

/**
 * Precision interactive Raman Spectrum Canvas matching UV-Vis Band Gap, 13C-NMR, and ¹H-NMR:
 * - Free 2D (X & Y) draggable orange calibration crosshairs (plus optional purple 3-pt split anchor)
 *   with tilt-aware connecting baseline and vertical wavenumber gridlines extending upward.
 * - Seamless 2-finger pinch-to-zoom (1×–6×, centroid-anchored) & pan across all modes.
 * - Mode-separated 1-finger touch: `CALIBRATE` moves crosshairs cleanly without adding peaks;
 *   `PEAKS` adds/drags peak pins without moving crosshairs.
 * - Inverse-scale hairline rendering so zooming 4×–6× keeps everything razor-sharp.
 * - Circular 96.dp Magnifier Loupe (2.5× extra zoom + central crosshair) opposite the finger while dragging.
 * - Vertical staggering / collision avoidance for dark wavenumber pills clamped inside bounds.
 */
@Composable
fun RamanSpectrumCanvas(
    calibration: IrCalibrationAxis,
    markers: List<IrMarker>,
    onCalibrationChanged: (IrCalibrationAxis) -> Unit,
    onMarkerAdded: (NormalizedPoint) -> Unit,
    onMarkerMoved: (markerId: String, newNormalizedX: Float) -> Unit,
    onMarkerSelected: (markerId: String?) -> Unit,
    onMarkerDeleted: (markerId: String) -> Unit,
    modifier: Modifier = Modifier,
    bitmap: Bitmap? = null,
    selectedPeakId: String? = null,
    selectedCalibrationPin: CalibrationPinType? = null,
    onCalibrationPinSelected: ((CalibrationPinType?) -> Unit)? = null,
    mode: RamanCanvasMode = RamanCanvasMode.PEAKS,
    isZoomPanLocked: Boolean = false,
    viewportState: RamanViewportState = rememberRamanViewportState(),
    onEditCalibrationPin: ((CalibrationPinType) -> Unit)? = null,
    overlayEntries: List<RamanCanvasOverlay> = emptyList()
) {
    val density = LocalDensity.current
    val basePinHitRadiusPx = with(density) { 26.dp.toPx() }
    val basePeakHitRadiusPx = with(density) { 22.dp.toPx() }
    val minHitRadiusPx = with(density) { 16.dp.toPx() }
    val tapSlopPx = with(density) { 9.dp.toPx() }

    var activelyDraggingPin by remember { mutableStateOf<CalibrationPinType?>(null) }
    var activelyDraggingMarkerId by remember { mutableStateOf<String?>(null) }
    var activeFingerPosPx by remember { mutableStateOf<Offset?>(null) }

    val safeBitmap = bitmap?.takeUnless { it.isRecycled }
    val imageBitmap = remember(safeBitmap) { safeBitmap?.asImageBitmap() }

    val currentCalibration by rememberUpdatedState(calibration)
    val currentMarkers by rememberUpdatedState(markers)
    val currentSelectedPeakId by rememberUpdatedState(selectedPeakId)
    val currentMode by rememberUpdatedState(mode)
    val currentLocked by rememberUpdatedState(isZoomPanLocked)
    val currentOnCalibrationChanged by rememberUpdatedState(onCalibrationChanged)
    val currentOnMarkerAdded by rememberUpdatedState(onMarkerAdded)
    val currentOnMarkerMoved by rememberUpdatedState(onMarkerMoved)
    val currentOnMarkerSelected by rememberUpdatedState(onMarkerSelected)
    val currentOnCalibrationPinSelected by rememberUpdatedState(onCalibrationPinSelected)

    val calLabelPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 10.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val peakTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val peakSelectedTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(255, 224, 130)
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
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
    val stickLabelPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 8.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val stickLabelBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(225, 255, 255, 255)
            style = Paint.Style.FILL
        }
    }
    val loupeBadgeBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(225, 15, 23, 42)
            style = Paint.Style.FILL
        }
    }
    val calPillOrangePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(235, 230, 81, 0)
            style = Paint.Style.FILL
        }
    }
    val calPillPurplePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(235, 123, 31, 162)
            style = Paint.Style.FILL
        }
    }
    val calPillSelectedPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(245, 191, 54, 12)
            style = Paint.Style.FILL
        }
    }
    val gridTickPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(195, 191, 54, 12)
            textSize = with(density) { 8.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clipToBounds()
            .testTag("raman_spectrum_canvas_container")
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
                val aspect = 16f / 9f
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

        fun normToScreen(u: Float, v: Float): Offset {
            val cx = baseLeft + u * baseWidth
            val cy = baseTop + v * baseHeight
            return Offset(
                x = center.x + (cx - center.x) * zoomScale + panOffset.x,
                y = center.y + (cy - center.y) * zoomScale + panOffset.y
            )
        }

        fun normToScreenLive(u: Float, v: Float): Offset {
            val z = viewportState.zoomScale
            val pOff = clampPan(viewportState.panOffset, z)
            val cx = baseLeft + u * baseWidth
            val cy = baseTop + v * baseHeight
            return Offset(
                x = center.x + (cx - center.x) * z + pOff.x,
                y = center.y + (cy - center.y) * z + pOff.y
            )
        }

        fun screenToNorm(screenPos: Offset): NormalizedPoint {
            val z = viewportState.zoomScale
            val pOff = clampPan(viewportState.panOffset, z)
            val cx = center.x + (screenPos.x - center.x - pOff.x) / z
            val cy = center.y + (screenPos.y - center.y - pOff.y) / z
            val u = ((cx - baseLeft) / baseWidth).coerceIn(0f, 1f)
            val v = ((cy - baseTop) / baseHeight).coerceIn(0f, 1f)
            return NormalizedPoint(u, v)
        }

        val pillPadH = with(density) { 5.5.dp.toPx() }
        val pillPadV = with(density) { 2.5.dp.toPx() }
        val pillRowGap = with(density) { 4.dp.toPx() }
        val pillTopStart = with(density) { 8.dp.toPx() }
        val pillEdgeMargin = with(density) { 4.dp.toPx() }
        val pillMinHorizGap = with(density) { 5.dp.toPx() }

        fun computePeakLayouts(
            markerList: List<IrMarker>,
            cal: IrCalibrationAxis,
            selPeakId: String?,
            toScreen: (Float, Float) -> Offset
        ): List<StaggeredRamanPeakLayout> {
            if (markerList.isEmpty()) return emptyList()
            val fm = peakTextPaint.fontMetrics
            val pillH = (fm.descent - fm.ascent) + pillPadV * 2f
            val maxRows = 4
            val rowRightEnds = FloatArray(maxRows) { Float.NEGATIVE_INFINITY }

            return markerList
                .sortedBy { it.normalizedX }
                .map { marker ->
                    val isSel = marker.id == selPeakId || marker.isSelected
                    val label = "${marker.wavenumber.roundToInt()} cm⁻¹"
                    val paint = if (isSel) peakSelectedTextPaint else peakTextPaint
                    val tw = paint.measureText(label)
                    val pillW = tw + pillPadH * 2f
                    val baseYNorm = cal.baselineYAt(marker.normalizedX)
                    val baseScreen = toScreen(marker.normalizedX, baseYNorm)
                    val stemX = baseScreen.x

                    val pillLeft = (stemX - pillW / 2f).coerceIn(
                        pillEdgeMargin,
                        (canvasW - pillW - pillEdgeMargin).coerceAtLeast(pillEdgeMargin)
                    )

                    // Greedy lane allocation across up to 4 staggered rows so close wavenumber pills never collide
                    var chosenRow = 0
                    for (r in 0 until maxRows) {
                        if (pillLeft > rowRightEnds[r] + pillMinHorizGap) {
                            chosenRow = r
                            break
                        }
                        if (r == maxRows - 1) {
                            chosenRow = rowRightEnds.indices.minByOrNull { rowRightEnds[it] } ?: 0
                        }
                    }
                    rowRightEnds[chosenRow] = max(rowRightEnds[chosenRow], pillLeft + pillW)

                    val pillTop = pillTopStart + chosenRow * (pillH + pillRowGap)
                    StaggeredRamanPeakLayout(
                        marker = marker,
                        stemX = stemX,
                        baselineY = baseScreen.y,
                        label = label,
                        pillRect = Rect(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH),
                        isSelected = isSel,
                        row = chosenRow
                    )
                }
        }

        val drawPeakLayouts = computePeakLayouts(markers, calibration, selectedPeakId) { u, v ->
            normToScreen(u, v)
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("raman_spectrum_canvas")
                .pointerInput(baseLeft, baseTop, baseWidth, baseHeight) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val modeNow = currentMode
                        val cal = currentCalibration
                        val markersNow = currentMarkers
                        val zNow = viewportState.zoomScale

                        val pinHitPx = (basePinHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)
                        val peakHitPx = (basePeakHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)

                        var dragTarget = RamanDragTarget.NONE
                        var draggingPinType: CalibrationPinType? = null
                        var draggingMarkerId: String? = null
                        var dragOffsetPx = Offset.Zero
                        var isMultiTouch = false
                        var movedBeyondSlop = false
                        val startPos = down.position

                        when (modeNow) {
                            RamanCanvasMode.CALIBRATE -> {
                                val startPx = normToScreenLive(cal.startAnchor.normalizedX, cal.resolvedStartY())
                                val endPx = normToScreenLive(cal.endAnchor.normalizedX, cal.resolvedEndY())
                                val midAnchor = cal.midAnchor
                                val midPx = midAnchor?.let { normToScreenLive(it.normalizedX, cal.resolvedMidY()) }

                                val dStart = (startPx - startPos).getDistance()
                                val dEnd = (endPx - startPos).getDistance()
                                val dMid = midPx?.let { (it - startPos).getDistance() } ?: Float.MAX_VALUE
                                val nearestDist = min(dStart, min(dEnd, dMid))

                                if (nearestDist <= pinHitPx) {
                                    activeFingerPosPx = startPos
                                    when (nearestDist) {
                                        dStart -> {
                                            draggingPinType = CalibrationPinType.START
                                            dragOffsetPx = startPx - startPos
                                            dragTarget = RamanDragTarget.CAL_START
                                        }
                                        dEnd -> {
                                            draggingPinType = CalibrationPinType.END
                                            dragOffsetPx = endPx - startPos
                                            dragTarget = RamanDragTarget.CAL_END
                                        }
                                        else -> {
                                            draggingPinType = CalibrationPinType.MID
                                            dragOffsetPx = (midPx ?: startPos) - startPos
                                            dragTarget = RamanDragTarget.CAL_MID
                                        }
                                    }
                                    activelyDraggingPin = draggingPinType
                                    currentOnCalibrationPinSelected?.invoke(draggingPinType)
                                } else if (!currentLocked && zNow > 1.02f) {
                                    dragTarget = RamanDragTarget.PAN_CANVAS
                                }
                            }

                            RamanCanvasMode.PEAKS -> {
                                val liveLayouts = computePeakLayouts(
                                    markersNow,
                                    cal,
                                    currentSelectedPeakId
                                ) { u, v -> normToScreenLive(u, v) }

                                // Hit test staggered pills first, then handle / vertical dashed stem
                                val hitByPill = liveLayouts.asReversed().firstOrNull { layout ->
                                    layout.pillRect.inflate(6.dp.toPx()).contains(startPos)
                                }
                                val hitByStem = if (hitByPill == null) {
                                    liveLayouts.minByOrNull { layout ->
                                        val handleY = (layout.pillRect.bottom + 8.dp.toPx()).coerceAtMost(layout.baselineY)
                                        val dHandle = (Offset(layout.stemX, handleY) - startPos).getDistance()
                                        val dStem = if (startPos.y in layout.pillRect.bottom..(layout.baselineY + peakHitPx * 0.5f)) {
                                            abs(startPos.x - layout.stemX)
                                        } else {
                                            Float.MAX_VALUE
                                        }
                                        min(dHandle, dStem)
                                    }?.takeIf { layout ->
                                        val handleY = (layout.pillRect.bottom + 8.dp.toPx()).coerceAtMost(layout.baselineY)
                                        val dHandle = (Offset(layout.stemX, handleY) - startPos).getDistance()
                                        val dStem = if (startPos.y in layout.pillRect.bottom..(layout.baselineY + peakHitPx * 0.5f)) {
                                            abs(startPos.x - layout.stemX)
                                        } else {
                                            Float.MAX_VALUE
                                        }
                                        min(dHandle, dStem) <= peakHitPx
                                    }
                                } else null

                                val hitLayout = hitByPill ?: hitByStem
                                if (hitLayout != null) {
                                    dragTarget = RamanDragTarget.PEAK_PIN
                                    draggingMarkerId = hitLayout.marker.id
                                    dragOffsetPx = Offset(hitLayout.stemX - startPos.x, 0f)
                                    activelyDraggingMarkerId = hitLayout.marker.id
                                    activeFingerPosPx = startPos
                                    currentOnMarkerSelected(hitLayout.marker.id)
                                } else {
                                    dragTarget = RamanDragTarget.PEAK_BG_OR_TAP
                                }
                            }
                        }

                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }

                            if (pressed.size >= 2) {
                                // Simultaneous 2-finger pinch-to-zoom (1×–6×) & pan ALWAYS active across all modes
                                activelyDraggingPin = null
                                activelyDraggingMarkerId = null
                                activeFingerPosPx = null
                                draggingPinType = null
                                draggingMarkerId = null
                                isMultiTouch = true
                                dragTarget = RamanDragTarget.NONE

                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)

                                val oldScale = viewportState.zoomScale
                                val oldPan = clampPan(viewportState.panOffset, oldScale)
                                val newScale = (oldScale * zoomChange).coerceIn(RAMAN_MIN_ZOOM, RAMAN_MAX_ZOOM)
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
                                    RamanDragTarget.CAL_START,
                                    RamanDragTarget.CAL_MID,
                                    RamanDragTarget.CAL_END -> {
                                        activeFingerPosPx = change.position
                                        val norm = screenToNorm(change.position + dragOffsetPx)
                                        val newY = norm.y.coerceIn(0.03f, 0.97f)
                                        val curCal = currentCalibration
                                        val updatedCal = when (dragTarget) {
                                            RamanDragTarget.CAL_START -> {
                                                val maxLim = (curCal.midAnchor?.normalizedX ?: curCal.endAnchor.normalizedX) - 0.01f
                                                val newX = norm.x.coerceIn(0.001f, maxLim.coerceAtLeast(0.002f))
                                                val ey = curCal.resolvedEndY()
                                                curCal.copy(
                                                    startAnchor = curCal.startAnchor.copy(normalizedX = newX, normalizedY = newY),
                                                    axisY = ((newY + ey) / 2f).coerceIn(0.03f, 0.97f)
                                                )
                                            }
                                            RamanDragTarget.CAL_END -> {
                                                val minLim = (curCal.midAnchor?.normalizedX ?: curCal.startAnchor.normalizedX) + 0.01f
                                                val newX = norm.x.coerceIn(minLim.coerceAtMost(0.998f), 0.999f)
                                                val sy = curCal.resolvedStartY()
                                                curCal.copy(
                                                    endAnchor = curCal.endAnchor.copy(normalizedX = newX, normalizedY = newY),
                                                    axisY = ((sy + newY) / 2f).coerceIn(0.03f, 0.97f)
                                                )
                                            }
                                            RamanDragTarget.CAL_MID -> {
                                                val mid = curCal.midAnchor
                                                if (mid != null) {
                                                    val minLim = curCal.startAnchor.normalizedX + 0.01f
                                                    val maxLim = curCal.endAnchor.normalizedX - 0.01f
                                                    val newX = norm.x.coerceIn(minLim, maxLim.coerceAtLeast(minLim))
                                                    curCal.copy(midAnchor = mid.copy(normalizedX = newX, normalizedY = newY))
                                                } else curCal
                                            }
                                            else -> curCal
                                        }
                                        currentOnCalibrationChanged(updatedCal)
                                        change.consume()
                                    }

                                    RamanDragTarget.PEAK_PIN -> {
                                        activeFingerPosPx = change.position
                                        draggingMarkerId?.let { mid ->
                                            val norm = screenToNorm(change.position + dragOffsetPx)
                                            currentOnMarkerMoved(mid, norm.x.coerceIn(0f, 1f))
                                        }
                                        change.consume()
                                    }

                                    RamanDragTarget.PEAK_BG_OR_TAP,
                                    RamanDragTarget.PAN_CANVAS -> {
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

                                    RamanDragTarget.NONE -> Unit
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (!isMultiTouch && !movedBeyondSlop) {
                            when (dragTarget) {
                                RamanDragTarget.PEAK_BG_OR_TAP -> {
                                    val tapNorm = screenToNorm(startPos)
                                    currentOnMarkerAdded(tapNorm)
                                }
                                RamanDragTarget.CAL_START,
                                RamanDragTarget.CAL_MID,
                                RamanDragTarget.CAL_END -> {
                                    currentOnCalibrationPinSelected?.invoke(draggingPinType)
                                }
                                else -> Unit
                            }
                        }

                        activelyDraggingPin = null
                        activelyDraggingMarkerId = null
                        activeFingerPosPx = null
                    }
                }
        ) {
            // Inverse-scale hairline factor so zooming 4×–6× keeps every line & crosshair razor-sharp
            val invZoom = 1f / zoomScale.coerceAtLeast(1f)
            val axisStrokePx = (2.2.dp.toPx() * invZoom).coerceAtLeast(0.95.dp.toPx())
            val gridStrokePx = (0.95.dp.toPx() * invZoom).coerceAtLeast(0.45.dp.toPx())
            val peakLineStrokePx = (1.35.dp.toPx() * invZoom).coerceAtLeast(0.65.dp.toPx())
            val peakSelectedLinePx = (1.9.dp.toPx() * invZoom).coerceAtLeast(0.9.dp.toPx())
            val baselineDotRadiusPx = (3.4.dp.toPx() * invZoom).coerceAtLeast(1.5.dp.toPx())

            // 1. Aspect-fitted spectrum bitmap (or clean white canvas with subtle placeholder grid)
            val topLeft = normToScreen(0f, 0f)
            val bottomRight = normToScreen(1f, 1f)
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
                        width = (bottomRight.x - topLeft.x).coerceAtLeast(1f),
                        height = (bottomRight.y - topLeft.y).coerceAtLeast(1f)
                    )
                )
                drawRamanPlaceholderGrid(
                    topLeft = topLeft,
                    width = bottomRight.x - topLeft.x,
                    height = bottomRight.y - topLeft.y,
                    strokeWidth = gridStrokePx
                )
            }

            // 2. Calibrated 2D Baseline (follows tilted start -> [mid ->] end) & vertical cm⁻¹ gridlines
            val startYNorm = calibration.resolvedStartY()
            val endYNorm = calibration.resolvedEndY()
            val startPx = normToScreen(calibration.startAnchor.normalizedX, startYNorm)
            val endPx = normToScreen(calibration.endAnchor.normalizedX, endYNorm)
            val midAnchor = calibration.midAnchor
            val midPx = midAnchor?.let { normToScreen(it.normalizedX, calibration.resolvedMidY()) }

            val isCalibrate = mode == RamanCanvasMode.CALIBRATE
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            val gridAlpha = if (isCalibrate) 0.30f else 0.11f

            // Subtle vertical wavenumber gridlines extending upward from the actual baseline
            val minWn = min(calibration.startAnchor.wavenumber, calibration.endAnchor.wavenumber)
            val maxWn = max(calibration.startAnchor.wavenumber, calibration.endAnchor.wavenumber)
            val wnSpan = (maxWn - minWn).coerceAtLeast(50f)
            val gridStep = when {
                wnSpan >= 2400f -> 500f
                wnSpan >= 1000f -> 200f
                wnSpan >= 400f -> 100f
                else -> 50f
            }
            val firstTick = ceil(minWn / gridStep) * gridStep
            val lastTick = floor(maxWn / gridStep) * gridStep
            val gridTopY = max(topLeft.y, 0f)
            var tickWn = firstTick
            while (tickWn <= lastTick + 0.1f) {
                val u = IrCalibrationEngine.calculateNormalizedX(tickWn, calibration)
                val basePt = normToScreen(u, calibration.baselineYAt(u))
                drawLine(
                    color = CrosshairOrange.copy(alpha = gridAlpha),
                    start = Offset(basePt.x, gridTopY),
                    end = basePt,
                    strokeWidth = gridStrokePx,
                    pathEffect = if (isCalibrate) null else dashEffect
                )
                if (isCalibrate) {
                    val tickLen = (6.dp.toPx() * invZoom).coerceAtLeast(3.dp.toPx())
                    drawLine(
                        color = CrosshairOrangeDark.copy(alpha = 0.72f),
                        start = basePt,
                        end = Offset(basePt.x, basePt.y + tickLen),
                        strokeWidth = gridStrokePx * 1.3f
                    )
                    val nearAnchor = abs(basePt.x - startPx.x) < 40.dp.toPx() ||
                        abs(basePt.x - endPx.x) < 40.dp.toPx() ||
                        (midPx != null && abs(basePt.x - midPx.x) < 40.dp.toPx())
                    val isMajorLabel = abs((tickWn / gridStep) % 2f) < 0.01f
                    if (!nearAnchor && isMajorLabel) {
                        drawContext.canvas.nativeCanvas.drawText(
                            "${tickWn.roundToInt()}",
                            basePt.x,
                            (basePt.y + tickLen + 11.dp.toPx()).coerceAtMost(size.height - 3.dp.toPx()),
                            gridTickPaint
                        )
                    }
                }
                tickWn += gridStep
            }

            // Crisp connecting orange (and optional split purple) baseline following actual 2D anchor Y
            val baselineAlpha = if (isCalibrate) 0.95f else 0.45f
            val baselineStroke = if (isCalibrate) axisStrokePx else gridStrokePx * 1.3f
            val baselineEffect = if (isCalibrate) null else dashEffect
            if (midPx != null) {
                drawLine(Color.White.copy(alpha = baselineAlpha * 0.7f), startPx, midPx, baselineStroke * 1.9f, StrokeCap.Round)
                drawLine(CrosshairOrange.copy(alpha = baselineAlpha), startPx, midPx, baselineStroke, StrokeCap.Round, baselineEffect)
                drawLine(Color.White.copy(alpha = baselineAlpha * 0.7f), midPx, endPx, baselineStroke * 1.9f, StrokeCap.Round)
                drawLine(SplitPurple.copy(alpha = baselineAlpha), midPx, endPx, baselineStroke, StrokeCap.Round, baselineEffect)
            } else {
                drawLine(Color.White.copy(alpha = baselineAlpha * 0.7f), startPx, endPx, baselineStroke * 1.9f, StrokeCap.Round)
                drawLine(CrosshairOrange.copy(alpha = baselineAlpha), startPx, endPx, baselineStroke, StrokeCap.Round, baselineEffect)
            }

            // 2b. Live Upward Reference Stick Overlays (extending upward from the bottom tilted baseline)
            if (overlayEntries.isNotEmpty()) {
                val stickAlpha = if (isCalibrate) 0.34f else 0.80f
                val stickStrokeW = (2.1.dp.toPx() * invZoom).coerceIn(1.3.dp.toPx(), 2.8.dp.toPx())
                val haloStrokeW = stickStrokeW + 1.4.dp.toPx()
                val tipDotRadius = (2.8.dp.toPx() * invZoom).coerceIn(1.8.dp.toPx(), 3.6.dp.toPx())
                val maxUserPillBottom = drawPeakLayouts.maxOfOrNull { it.pillRect.bottom } ?: (topLeft.y + 24.dp.toPx())
                val labelCeilingY = max(maxUserPillBottom + 6.dp.toPx(), 38.dp.toPx()).coerceAtMost(size.height * 0.45f)
                val placedLabelRects = ArrayList<Rect>()

                overlayEntries.forEachIndexed { overlayIdx, overlay ->
                    val xShiftPx = if (overlayEntries.size > 1) {
                        if (overlayIdx == 0) -1.2.dp.toPx() else 1.2.dp.toPx()
                    } else 0f

                    val inBoundsPeaks = overlay.peaks.filter { peak ->
                        peak.shift in (minWn - 0.5f)..(maxWn + 0.5f)
                    }
                    if (inBoundsPeaks.isEmpty()) return@forEachIndexed

                    val topFiveShifts = inBoundsPeaks
                        .sortedByDescending { it.intensity }
                        .take(5)
                        .map { it.shift }
                        .toSet()

                    val argb = android.graphics.Color.argb(
                        (255 * stickAlpha).roundToInt().coerceIn(0, 255),
                        (overlay.color.red * 255f).roundToInt().coerceIn(0, 255),
                        (overlay.color.green * 255f).roundToInt().coerceIn(0, 255),
                        (overlay.color.blue * 255f).roundToInt().coerceIn(0, 255)
                    )
                    val stickFm = stickLabelPaint.fontMetrics

                    inBoundsPeaks.forEach { refPeak ->
                        val u = IrCalibrationEngine.calculateNormalizedX(refPeak.shift, calibration)
                        val basePt = normToScreen(u, calibration.baselineYAt(u))
                        val x = basePt.x + xShiftPx
                        if (x < -12f || x > size.width + 12f) return@forEach

                        val topBound = max(topLeft.y + 12.dp.toPx(), 12.dp.toPx())
                        val plotAvailH = (basePt.y - topBound).coerceAtLeast(36.dp.toPx())
                        val normInt = (refPeak.intensity / 100f).coerceIn(0.08f, 1f)
                        val stickHeight = (plotAvailH * 0.75f) * normInt
                        val stickTopY = (basePt.y - stickHeight).coerceAtLeast(labelCeilingY + 14.dp.toPx())

                        // Subtle white halo for instant contrast over spectrum curves
                        drawLine(
                            color = Color.White.copy(alpha = 0.72f * stickAlpha),
                            start = Offset(x, basePt.y),
                            end = Offset(x, stickTopY),
                            strokeWidth = haloStrokeW,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = overlay.color.copy(alpha = stickAlpha),
                            start = Offset(x, basePt.y),
                            end = Offset(x, stickTopY),
                            strokeWidth = stickStrokeW,
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.90f * stickAlpha),
                            radius = tipDotRadius + 0.9.dp.toPx(),
                            center = Offset(x, stickTopY)
                        )
                        drawCircle(
                            color = overlay.color.copy(alpha = (stickAlpha + 0.14f).coerceAtMost(1f)),
                            radius = tipDotRadius,
                            center = Offset(x, stickTopY)
                        )

                        // Draw subtle shift labels for the top 5 strongest bars without colliding with user pins
                        if (!isCalibrate && refPeak.shift in topFiveShifts && x in 18f..(size.width - 18f)) {
                            val labelText = refPeak.shift.roundToInt().toString()
                            val tw = stickLabelPaint.measureText(labelText)
                            val padH = 3.5.dp.toPx()
                            val padV = 1.5.dp.toPx()
                            val boxW = tw + padH * 2f
                            val boxH = (stickFm.descent - stickFm.ascent) + padV * 2f

                            var placed: Rect? = null
                            for (step in 0..3) {
                                val candidateTop = (stickTopY - boxH - 4.dp.toPx() - step * (boxH + 3.dp.toPx()))
                                    .coerceIn(labelCeilingY, (basePt.y - boxH - 6.dp.toPx()).coerceAtLeast(labelCeilingY))
                                val candidateLeft = (x - boxW / 2f)
                                    .coerceIn(4.dp.toPx(), (size.width - boxW - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
                                val rect = Rect(candidateLeft, candidateTop, candidateLeft + boxW, candidateTop + boxH)
                                if (placedLabelRects.none { it.overlaps(rect) }) {
                                    placed = rect
                                    break
                                }
                            }
                            if (placed != null) {
                                placedLabelRects.add(placed)
                                drawContext.canvas.nativeCanvas.drawRoundRect(
                                    placed.left,
                                    placed.top,
                                    placed.right,
                                    placed.bottom,
                                    3.dp.toPx(),
                                    3.dp.toPx(),
                                    stickLabelBgPaint
                                )
                                stickLabelPaint.color = argb
                                drawContext.canvas.nativeCanvas.drawText(
                                    labelText,
                                    placed.center.x,
                                    placed.top + padV - stickFm.ascent,
                                    stickLabelPaint
                                )
                            }
                        }
                    }
                }
            }

            // 3. Peak Markers with Staggered Non-Overlapping Dark Pills & Inverse-Scale Hairlines
            val peakAlpha = if (isCalibrate) 0.42f else 1.0f
            val peakDash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            val fm = peakTextPaint.fontMetrics

            val orderedLayouts = drawPeakLayouts.sortedBy { it.isSelected }
            orderedLayouts.forEach { layout ->
                val activeColor = if (layout.isSelected) SelectedAmber else PeakPurple
                val stemColor = activeColor.copy(alpha = (if (layout.isSelected) 0.95f else 0.78f) * peakAlpha)
                val pillCenterX = layout.pillRect.center.x

                // Vertical dashed line down to exact tilted baseline intersection
                drawLine(
                    color = Color.White.copy(alpha = 0.65f * peakAlpha),
                    start = Offset(layout.stemX, layout.pillRect.bottom),
                    end = Offset(layout.stemX, layout.baselineY),
                    strokeWidth = (if (layout.isSelected) peakSelectedLinePx else peakLineStrokePx) * 1.8f
                )
                drawLine(
                    color = stemColor,
                    start = Offset(layout.stemX, layout.pillRect.bottom),
                    end = Offset(layout.stemX, layout.baselineY),
                    strokeWidth = if (layout.isSelected) peakSelectedLinePx else peakLineStrokePx,
                    pathEffect = peakDash
                )

                // Angled connector if pill was horizontally clamped away from stemX
                if (abs(pillCenterX - layout.stemX) > 2.dp.toPx()) {
                    drawLine(
                        color = activeColor.copy(alpha = 0.85f * peakAlpha),
                        start = Offset(pillCenterX, layout.pillRect.bottom),
                        end = Offset(layout.stemX, layout.pillRect.bottom + 5.dp.toPx()),
                        strokeWidth = 1.1.dp.toPx()
                    )
                }

                // Exact baseline intersection dot (inverse-scaled hairline precision)
                drawCircle(
                    color = Color.White.copy(alpha = 0.95f * peakAlpha),
                    radius = baselineDotRadiusPx + 0.9.dp.toPx(),
                    center = Offset(layout.stemX, layout.baselineY)
                )
                drawCircle(
                    color = activeColor.copy(alpha = peakAlpha),
                    radius = baselineDotRadiusPx,
                    center = Offset(layout.stemX, layout.baselineY)
                )

                // Small inverse-scaled circular handle dot on the stem right below the pill
                if (!isCalibrate) {
                    val handleRadius = ((if (layout.isSelected) 5.5.dp else 4.2.dp).toPx() * invZoom).coerceAtLeast(2.4.dp.toPx())
                    val handleCenter = Offset(layout.stemX, (layout.pillRect.bottom + handleRadius * 0.55f).coerceAtMost(layout.baselineY))
                    if (layout.isSelected) {
                        drawCircle(
                            color = SelectedAmber.copy(alpha = 0.25f),
                            radius = handleRadius + (4.5.dp.toPx() * invZoom).coerceAtLeast(2.5.dp.toPx()),
                            center = handleCenter
                        )
                    }
                    drawCircle(color = Color.White, radius = handleRadius + 1.dp.toPx(), center = handleCenter)
                    drawCircle(color = activeColor, radius = handleRadius, center = handleCenter)
                }

                // Staggered dark wavenumber pill (screen-space crisp typography, clamped inside bounds)
                drawRoundRect(
                    color = Color(0xEB0F172A).copy(alpha = peakAlpha),
                    topLeft = layout.pillRect.topLeft,
                    size = layout.pillRect.size,
                    cornerRadius = CornerRadius(5.dp.toPx())
                )
                drawRoundRect(
                    color = if (layout.isSelected) SelectedAmber.copy(alpha = peakAlpha) else PeakPurple.copy(alpha = 0.9f * peakAlpha),
                    topLeft = layout.pillRect.topLeft,
                    size = layout.pillRect.size,
                    cornerRadius = CornerRadius(5.dp.toPx()),
                    style = Stroke(width = (if (layout.isSelected) 1.4.dp else 0.85.dp).toPx())
                )
                val paint = if (layout.isSelected) peakSelectedTextPaint else peakTextPaint
                val prevAlpha = paint.alpha
                paint.alpha = (255 * peakAlpha).roundToInt().coerceIn(0, 255)
                drawContext.canvas.nativeCanvas.drawText(
                    layout.label,
                    layout.pillRect.center.x,
                    layout.pillRect.top + pillPadV - fm.ascent,
                    paint
                )
                paint.alpha = prevAlpha
            }

            // 4. Free 2D Draggable Orange Calibration Crosshairs (UV-Vis style, inverse-scaled)
            if (isCalibrate) {
                val startLabel = "${calibration.startAnchor.wavenumber.roundToInt()} cm⁻¹"
                val endLabel = "${calibration.endAnchor.wavenumber.roundToInt()} cm⁻¹"
                val placeStartAbove = startPx.y > size.height * 0.78f
                val placeEndAbove = endPx.y > size.height * 0.78f

                drawRamanCrosshairPin2D(
                    center = startPx,
                    label = "Left $startLabel",
                    baseColor = CrosshairOrange,
                    selectedColor = CrosshairOrangeDark,
                    isSelected = selectedCalibrationPin == CalibrationPinType.START,
                    invZoom = invZoom,
                    labelAbove = placeStartAbove,
                    alignRight = false,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = calLabelPaint,
                    pillPaint = if (selectedCalibrationPin == CalibrationPinType.START) calPillSelectedPaint else calPillOrangePaint
                )

                if (midAnchor != null && midPx != null) {
                    val midLabel = "Split ${midAnchor.wavenumber.roundToInt()} cm⁻¹"
                    drawRamanCrosshairPin2D(
                        center = midPx,
                        label = midLabel,
                        baseColor = SplitPurple,
                        selectedColor = SplitPurpleDark,
                        isSelected = selectedCalibrationPin == CalibrationPinType.MID,
                        invZoom = invZoom,
                        labelAbove = midPx.y > size.height * 0.55f,
                        alignRight = false,
                        centerLabel = true,
                        canvasW = size.width,
                        canvasH = size.height,
                        textPaint = calLabelPaint,
                        pillPaint = if (selectedCalibrationPin == CalibrationPinType.MID) calPillSelectedPaint else calPillPurplePaint
                    )
                }

                drawRamanCrosshairPin2D(
                    center = endPx,
                    label = "Right $endLabel",
                    baseColor = CrosshairOrange,
                    selectedColor = CrosshairOrangeDark,
                    isSelected = selectedCalibrationPin == CalibrationPinType.END,
                    invZoom = invZoom,
                    labelAbove = placeEndAbove,
                    alignRight = true,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = calLabelPaint,
                    pillPaint = if (selectedCalibrationPin == CalibrationPinType.END) calPillSelectedPaint else calPillOrangePaint
                )
            }

            // 5. Precision circular Magnifier Loupe (~96.dp, 2.5× extra zoom) while dragging any pin/peak
            val draggingPinNow = activelyDraggingPin
            val draggingMarkerNow = activelyDraggingMarkerId?.let { id -> markers.firstOrNull { it.id == id } }
            if (draggingPinNow != null || draggingMarkerNow != null) {
                val targetNorm: NormalizedPoint
                val loupeAccent: Color
                val readout: String
                val isPinDrag: Boolean

                if (draggingPinNow != null) {
                    isPinDrag = true
                    when (draggingPinNow) {
                        CalibrationPinType.START -> {
                            targetNorm = NormalizedPoint(calibration.startAnchor.normalizedX, startYNorm)
                            loupeAccent = CrosshairOrangeDark
                            readout = "${calibration.startAnchor.wavenumber.roundToInt()} cm⁻¹ · Left"
                        }
                        CalibrationPinType.END -> {
                            targetNorm = NormalizedPoint(calibration.endAnchor.normalizedX, endYNorm)
                            loupeAccent = CrosshairOrangeDark
                            readout = "${calibration.endAnchor.wavenumber.roundToInt()} cm⁻¹ · Right"
                        }
                        CalibrationPinType.MID -> {
                            val mid = calibration.midAnchor
                            targetNorm = NormalizedPoint(
                                mid?.normalizedX ?: 0.5f,
                                calibration.resolvedMidY()
                            )
                            loupeAccent = SplitPurpleDark
                            readout = "${(mid?.wavenumber ?: 1800f).roundToInt()} cm⁻¹ · Split"
                        }
                    }
                } else {
                    isPinDrag = false
                    val mk = draggingMarkerNow!!
                    val baseY = calibration.baselineYAt(mk.normalizedX)
                    val fingerNormY = activeFingerPosPx?.let { screenToNorm(it).y } ?: baseY
                    val focusY = if (fingerNormY in 0.08f..0.95f) {
                        (fingerNormY * 0.65f + baseY * 0.35f).coerceIn(0.10f, 0.94f)
                    } else {
                        baseY
                    }
                    targetNorm = NormalizedPoint(mk.normalizedX, focusY)
                    loupeAccent = PeakPurple
                    readout = "${mk.wavenumber.roundToInt()} cm⁻¹"
                }

                val fingerX = activeFingerPosPx?.x ?: normToScreen(targetNorm.x, targetNorm.y).x
                val placeOnRight = fingerX < size.width / 2f

                drawRamanMagnifierLoupe(
                    targetNorm = targetNorm,
                    placeOnRight = placeOnRight,
                    imageBitmap = imageBitmap,
                    baseWidth = baseWidth,
                    baseHeight = baseHeight,
                    currentZoom = zoomScale,
                    calibration = calibration,
                    isCalibrationDrag = isPinDrag,
                    accentColor = loupeAccent,
                    readoutText = readout,
                    badgePaint = loupeBadgePaint,
                    badgeBgPaint = loupeBadgeBgPaint
                )
            }
        }
    }
}

private fun DrawScope.drawRamanPlaceholderGrid(
    topLeft: Offset,
    width: Float,
    height: Float,
    strokeWidth: Float
) {
    val gridColor = Color(0xFFE2E8F0)
    val numH = 5
    for (i in 1 until numH) {
        val y = topLeft.y + height * (i / numH.toFloat())
        drawLine(gridColor, Offset(topLeft.x, y), Offset(topLeft.x + width, y), strokeWidth)
    }
    val numV = 8
    for (i in 1 until numV) {
        val x = topLeft.x + width * (i / numV.toFloat())
        drawLine(gridColor, Offset(x, topLeft.y), Offset(x, topLeft.y + height), strokeWidth)
    }
}

private fun DrawScope.drawRamanCrosshairPin2D(
    center: Offset,
    label: String,
    baseColor: Color,
    selectedColor: Color,
    isSelected: Boolean,
    invZoom: Float,
    labelAbove: Boolean,
    alignRight: Boolean,
    canvasW: Float,
    canvasH: Float,
    textPaint: Paint,
    pillPaint: Paint,
    centerLabel: Boolean = false
) {
    val activeColor = if (isSelected) selectedColor else baseColor
    val outerRadius = ((if (isSelected) 15.dp else 12.dp).toPx() * invZoom).coerceAtLeast(7.dp.toPx())
    val ringRadius = (9.5.dp.toPx() * invZoom).coerceAtLeast(4.5.dp.toPx())
    val tickLen = (14.dp.toPx() * invZoom).coerceAtLeast(7.dp.toPx())
    val strokeW = ((if (isSelected) 2.5.dp else 2.0.dp).toPx() * invZoom).coerceAtLeast(0.9.dp.toPx())
    val crossW = (1.5.dp.toPx() * invZoom).coerceAtLeast(0.75.dp.toPx())

    drawCircle(
        color = activeColor.copy(alpha = if (isSelected) 0.28f else 0.16f),
        radius = outerRadius,
        center = center
    )
    drawLine(Color.White, Offset(center.x - tickLen, center.y), Offset(center.x + tickLen, center.y), crossW * 2f, StrokeCap.Round)
    drawLine(Color.White, Offset(center.x, center.y - tickLen), Offset(center.x, center.y + tickLen), crossW * 2f, StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = 0.88f), radius = ringRadius, center = center)
    drawCircle(activeColor, radius = ringRadius, center = center, style = Stroke(width = strokeW))
    drawLine(activeColor, Offset(center.x - tickLen, center.y), Offset(center.x + tickLen, center.y), crossW, StrokeCap.Round)
    drawLine(activeColor, Offset(center.x, center.y - tickLen), Offset(center.x, center.y + tickLen), crossW, StrokeCap.Round)
    drawCircle(activeColor, radius = (2.3.dp.toPx() * invZoom).coerceAtLeast(1.1.dp.toPx()), center = center)

    val padH = 5.5.dp.toPx()
    val padV = 2.8.dp.toPx()
    val textW = textPaint.measureText(label)
    val fm = textPaint.fontMetrics
    val pillW = textW + padH * 2f
    val pillH = (fm.descent - fm.ascent) + padV * 2f

    val rawLeft = when {
        centerLabel -> center.x - pillW / 2f
        alignRight -> center.x - pillW + 8.dp.toPx()
        else -> center.x - 8.dp.toPx()
    }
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
    drawContext.canvas.nativeCanvas.drawText(
        label,
        clampedLeft + pillW / 2f,
        clampedTop + padV - fm.ascent,
        textPaint
    )
}

private fun DrawScope.drawRamanMagnifierLoupe(
    targetNorm: NormalizedPoint,
    placeOnRight: Boolean,
    imageBitmap: ImageBitmap?,
    baseWidth: Float,
    baseHeight: Float,
    currentZoom: Float,
    calibration: IrCalibrationAxis,
    isCalibrationDrag: Boolean,
    accentColor: Color,
    readoutText: String,
    badgePaint: Paint,
    badgeBgPaint: Paint
) {
    val loupeRadius = 48.dp.toPx() // 96.dp diameter
    val margin = 10.dp.toPx()
    val cx = if (placeOnRight) size.width - loupeRadius - margin else loupeRadius + margin
    val cy = loupeRadius + margin
    val loupeCenter = Offset(cx, cy)

    val extraZoom = 2.5f
    val totalMag = (currentZoom * extraZoom).coerceAtLeast(2.5f)
    val magW = baseWidth * totalMag
    val magH = baseHeight * totalMag

    fun normToLoupe(u: Float, v: Float): Offset = Offset(
        x = loupeCenter.x + (u - targetNorm.x) * magW,
        y = loupeCenter.y + (v - targetNorm.y) * magH
    )

    val clipCircle = Path().apply {
        addOval(Rect(center = loupeCenter, radius = loupeRadius))
    }

    drawCircle(
        color = Color.Black.copy(alpha = 0.25f),
        radius = loupeRadius + 3.dp.toPx(),
        center = Offset(cx, cy + 2.dp.toPx())
    )

    clipPath(clipCircle) {
        drawCircle(color = Color.White, radius = loupeRadius, center = loupeCenter)

        if (imageBitmap != null) {
            val tl = normToLoupe(0f, 0f)
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                dstSize = IntSize(magW.roundToInt().coerceAtLeast(1), magH.roundToInt().coerceAtLeast(1))
            )
        }

        // Magnified calibration baseline preview
        val sPt = normToLoupe(calibration.startAnchor.normalizedX, calibration.resolvedStartY())
        val ePt = normToLoupe(calibration.endAnchor.normalizedX, calibration.resolvedEndY())
        val mid = calibration.midAnchor
        if (mid != null) {
            val mPt = normToLoupe(mid.normalizedX, calibration.resolvedMidY())
            drawLine(CrosshairOrange.copy(alpha = if (isCalibrationDrag) 0.92f else 0.55f), sPt, mPt, 1.6.dp.toPx())
            drawLine(SplitPurple.copy(alpha = if (isCalibrationDrag) 0.92f else 0.55f), mPt, ePt, 1.6.dp.toPx())
        } else {
            drawLine(CrosshairOrange.copy(alpha = if (isCalibrationDrag) 0.92f else 0.55f), sPt, ePt, 1.6.dp.toPx())
        }

        // Vertical dashed peak reference line inside loupe during peak drag
        if (!isCalibrationDrag) {
            drawLine(
                color = accentColor.copy(alpha = 0.85f),
                start = Offset(loupeCenter.x, loupeCenter.y - loupeRadius),
                end = Offset(loupeCenter.x, loupeCenter.y + loupeRadius),
                strokeWidth = 1.3.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
            )
        }

        val crossArm = 14.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.9f), Offset(loupeCenter.x - crossArm, loupeCenter.y), Offset(loupeCenter.x + crossArm, loupeCenter.y), 2.4.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.9f), Offset(loupeCenter.x, loupeCenter.y - crossArm), Offset(loupeCenter.x, loupeCenter.y + crossArm), 2.4.dp.toPx())
        drawLine(accentColor, Offset(loupeCenter.x - crossArm, loupeCenter.y), Offset(loupeCenter.x + crossArm, loupeCenter.y), 1.1.dp.toPx())
        drawLine(accentColor, Offset(loupeCenter.x, loupeCenter.y - crossArm), Offset(loupeCenter.x, loupeCenter.y + crossArm), 1.1.dp.toPx())
        drawCircle(color = accentColor, radius = 2.2.dp.toPx(), center = loupeCenter)
    }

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
