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
import com.example.data.ir.IrMarker
import com.example.data.ir.NormalizedPoint
import com.example.data.raman.RamanCalHandle2D
import com.example.data.raman.RamanCalibration2D
import com.example.data.raman.RamanCalibration2DEngine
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
private val CrosshairTeal = Color(0xFF00897B)
private val CrosshairTealDark = Color(0xFF004D40)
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
    CAL_Y_MAX,
    PEAK_PIN,
    PEAK_BG_OR_TAP
}

private data class ApexRamanPeakLayout(
    val marker: IrMarker,
    val apexPos: Offset,
    val baselinePos: Offset,
    val normX: Float,
    val normY: Float,
    val label: String,
    val pillRect: Rect,
    val isSelected: Boolean,
    val relIntensityPct: Float
)

/**
 * Shared zoom/pan state matching XRD Phase Analyzer and UV-Vis Analyzer.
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
 * Precision 2D interactive Raman Spectrum Canvas matching XRD Phase Analyzer:
 * - 3 freely draggable 2D crosshairs (`Origin (Left, I Min)`, `X-Max (Right, I Min)`,
 *   `Y-Max (Left, I Max)`) plus optional purple 3-pt `Split` anchor with full 2D affine grid.
 * - Peak pins placed directly on peak apex tips `(u, v)` with thin vertical dashed stems down
 *   to the calibrated baseline and non-overlapping shift pills (`1002 cm⁻¹` / `1002 cm⁻¹ · 100%`).
 * - Free 2D X+Y drag for every peak pin with circular 96.dp magnifier loupe focusing on the tip.
 * - Calibrated 2D reference stick overlays scaled 1-to-1 between `I Min` and `I Max`.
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
    overlayEntries: List<RamanCanvasOverlay> = emptyList(),
    calibration2D: RamanCalibration2D = RamanCalibration2D(),
    onCalibration2DChanged: ((RamanCalibration2D) -> Unit)? = null,
    markerNormY: Map<String, Float> = emptyMap(),
    pinRelIntensities: Map<String, Float> = emptyMap(),
    onMarkerMoved2D: ((markerId: String, newNormX: Float, newNormY: Float) -> Unit)? = null,
    selectedCalHandle2D: RamanCalHandle2D? = null,
    onCalHandle2DSelected: ((RamanCalHandle2D?) -> Unit)? = null
) {
    val density = LocalDensity.current
    val basePinHitRadiusPx = with(density) { 26.dp.toPx() }
    val basePeakHitRadiusPx = with(density) { 22.dp.toPx() }
    val minHitRadiusPx = with(density) { 16.dp.toPx() }
    val tapSlopPx = with(density) { 9.dp.toPx() }

    var activelyDraggingHandle by remember { mutableStateOf<RamanCalHandle2D?>(null) }
    var activelyDraggingMarkerId by remember { mutableStateOf<String?>(null) }
    var activeFingerPosPx by remember { mutableStateOf<Offset?>(null) }

    val safeBitmap = bitmap?.takeUnless { it.isRecycled }
    val imageBitmap = remember(safeBitmap) { safeBitmap?.asImageBitmap() }

    val currentCalibration by rememberUpdatedState(calibration)
    val currentCalibration2D by rememberUpdatedState(calibration2D)
    val currentMarkers by rememberUpdatedState(markers)
    val currentMarkerNormY by rememberUpdatedState(markerNormY)
    val currentPinRelInts by rememberUpdatedState(pinRelIntensities)
    val currentSelectedPeakId by rememberUpdatedState(selectedPeakId)
    val currentMode by rememberUpdatedState(mode)
    val currentLocked by rememberUpdatedState(isZoomPanLocked)
    val currentOnCalibrationChanged by rememberUpdatedState(onCalibrationChanged)
    val currentOnCalibration2DChanged by rememberUpdatedState(onCalibration2DChanged)
    val currentOnMarkerAdded by rememberUpdatedState(onMarkerAdded)
    val currentOnMarkerMoved by rememberUpdatedState(onMarkerMoved)
    val currentOnMarkerMoved2D by rememberUpdatedState(onMarkerMoved2D)
    val currentOnMarkerSelected by rememberUpdatedState(onMarkerSelected)
    val currentOnCalibrationPinSelected by rememberUpdatedState(onCalibrationPinSelected)
    val currentOnCalHandle2DSelected by rememberUpdatedState(onCalHandle2DSelected)

    val calLabelPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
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
    val peakSelectedTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(255, 224, 130)
            textSize = with(density) { 9.2.sp.toPx() }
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
    val calPillTealPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(235, 0, 121, 107)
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
    val calPillTealSelectedPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(245, 0, 77, 64)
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
    val yTickPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(205, 0, 105, 92)
            textSize = with(density) { 8.2.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
    }

    val activeSelectedHandle = selectedCalHandle2D ?: when (selectedCalibrationPin) {
        CalibrationPinType.START -> RamanCalHandle2D.ORIGIN
        CalibrationPinType.END -> RamanCalHandle2D.X_MAX
        CalibrationPinType.MID -> RamanCalHandle2D.SPLIT
        null -> null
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

        val pillPadH = with(density) { 5.dp.toPx() }
        val pillPadV = with(density) { 2.2.dp.toPx() }
        val pillEdgeMargin = with(density) { 4.dp.toPx() }
        val pillApexGap = with(density) { 8.dp.toPx() }

        fun computeApexLayouts(
            markerList: List<IrMarker>,
            yMap: Map<String, Float>,
            relMap: Map<String, Float>,
            cal: IrCalibrationAxis,
            cal2d: RamanCalibration2D,
            selPeakId: String?,
            toScreen: (Float, Float) -> Offset
        ): List<ApexRamanPeakLayout> {
            if (markerList.isEmpty()) return emptyList()
            val fm = peakTextPaint.fontMetrics
            val pillH = (fm.descent - fm.ascent) + pillPadV * 2f
            val placedRects = ArrayList<Rect>(markerList.size)

            // Sort tallest (selected last or highest first for non-overlapping placement)
            return markerList
                .sortedBy { it.normalizedX }
                .map { marker ->
                    val isSel = marker.id == selPeakId || marker.isSelected
                    val ny = (yMap[marker.id] ?: cal.axisY).coerceIn(0f, 1f)
                    val relPct = relMap[marker.id] ?: marker.transmission.coerceIn(0f, 100f)
                    val apexPt = toScreen(marker.normalizedX, ny)
                    val (uPlot, _) = RamanCalibration2DEngine.normToPlot(marker.normalizedX, ny, cal, cal2d)
                    val (baseNx, baseNy) = RamanCalibration2DEngine.plotToNorm(uPlot, 0f, cal, cal2d)
                    val basePt = toScreen(baseNx, baseNy)

                    val label = if (isSel) {
                        "${marker.wavenumber.roundToInt()} cm⁻¹ · ${relPct.roundToInt()}%"
                    } else {
                        "${marker.wavenumber.roundToInt()} cm⁻¹"
                    }
                    val paint = if (isSel) peakSelectedTextPaint else peakTextPaint
                    val tw = paint.measureText(label)
                    val pillW = tw + pillPadH * 2f

                    val pillLeft = (apexPt.x - pillW / 2f).coerceIn(
                        pillEdgeMargin,
                        (canvasW - pillW - pillEdgeMargin).coerceAtLeast(pillEdgeMargin)
                    )

                    // Place pill cleanly above the peak apex, stepping upward slightly if colliding
                    var chosenTop = (apexPt.y - pillApexGap - pillH)
                        .coerceIn(pillEdgeMargin, (canvasH - pillH - pillEdgeMargin).coerceAtLeast(pillEdgeMargin))
                    var rect = Rect(pillLeft, chosenTop, pillLeft + pillW, chosenTop + pillH)
                    val pillStepGap = with(density) { 3.dp.toPx() }
                    var attempts = 0
                    while (attempts < 4 && placedRects.any { it.overlaps(rect) }) {
                        val liftedTop = chosenTop - (pillH + pillStepGap)
                        if (liftedTop >= pillEdgeMargin) {
                            chosenTop = liftedTop
                        } else {
                            chosenTop = (apexPt.y + pillApexGap + (attempts * (pillH + pillStepGap)))
                                .coerceIn(pillEdgeMargin, (canvasH - pillH - pillEdgeMargin).coerceAtLeast(pillEdgeMargin))
                        }
                        rect = Rect(pillLeft, chosenTop, pillLeft + pillW, chosenTop + pillH)
                        attempts++
                    }
                    placedRects.add(rect)

                    ApexRamanPeakLayout(
                        marker = marker,
                        apexPos = apexPt,
                        baselinePos = basePt,
                        normX = marker.normalizedX,
                        normY = ny,
                        label = label,
                        pillRect = rect,
                        isSelected = isSel,
                        relIntensityPct = relPct
                    )
                }
        }

        val drawPeakLayouts = computeApexLayouts(
            markers,
            markerNormY,
            pinRelIntensities,
            calibration,
            calibration2D,
            selectedPeakId
        ) { u, v -> normToScreen(u, v) }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("raman_spectrum_canvas")
                .pointerInput(baseLeft, baseTop, baseWidth, baseHeight) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val modeNow = currentMode
                        val cal = currentCalibration
                        val cal2d = currentCalibration2D
                        val markersNow = currentMarkers
                        val yMapNow = currentMarkerNormY
                        val relMapNow = currentPinRelInts
                        val zNow = viewportState.zoomScale

                        val pinHitPx = (basePinHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)
                        val peakHitPx = (basePeakHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)

                        var dragTarget = RamanDragTarget.NONE
                        var draggingHandle: RamanCalHandle2D? = null
                        var draggingMarkerId: String? = null
                        var dragOffsetPx = Offset.Zero
                        var isMultiTouch = false
                        var movedBeyondSlop = false
                        val startPos = down.position

                        when (modeNow) {
                            RamanCanvasMode.CALIBRATE -> {
                                val startPx = normToScreenLive(cal.startAnchor.normalizedX, cal.resolvedStartY())
                                val endPx = normToScreenLive(cal.endAnchor.normalizedX, cal.resolvedEndY())
                                val yMaxPx = normToScreenLive(cal2d.yMaxAnchorX, cal2d.yMaxAnchorY)
                                val midAnchor = cal.midAnchor
                                val midPx = midAnchor?.let { normToScreenLive(it.normalizedX, cal.resolvedMidY()) }

                                val dStart = (startPx - startPos).getDistance()
                                val dEnd = (endPx - startPos).getDistance()
                                val dYMax = (yMaxPx - startPos).getDistance()
                                val dMid = midPx?.let { (it - startPos).getDistance() } ?: Float.MAX_VALUE
                                val nearestDist = min(min(dStart, dEnd), min(dYMax, dMid))

                                if (nearestDist <= pinHitPx) {
                                    activeFingerPosPx = startPos
                                    when (nearestDist) {
                                        dStart -> {
                                            draggingHandle = RamanCalHandle2D.ORIGIN
                                            dragOffsetPx = startPx - startPos
                                            dragTarget = RamanDragTarget.CAL_START
                                        }
                                        dEnd -> {
                                            draggingHandle = RamanCalHandle2D.X_MAX
                                            dragOffsetPx = endPx - startPos
                                            dragTarget = RamanDragTarget.CAL_END
                                        }
                                        dYMax -> {
                                            draggingHandle = RamanCalHandle2D.Y_MAX
                                            dragOffsetPx = yMaxPx - startPos
                                            dragTarget = RamanDragTarget.CAL_Y_MAX
                                        }
                                        else -> {
                                            draggingHandle = RamanCalHandle2D.SPLIT
                                            dragOffsetPx = (midPx ?: startPos) - startPos
                                            dragTarget = RamanDragTarget.CAL_MID
                                        }
                                    }
                                    activelyDraggingHandle = draggingHandle
                                    currentOnCalHandle2DSelected?.invoke(draggingHandle)
                                    val mappedPin = when (draggingHandle) {
                                        RamanCalHandle2D.ORIGIN -> CalibrationPinType.START
                                        RamanCalHandle2D.X_MAX -> CalibrationPinType.END
                                        RamanCalHandle2D.SPLIT -> CalibrationPinType.MID
                                        RamanCalHandle2D.Y_MAX, null -> null
                                    }
                                    currentOnCalibrationPinSelected?.invoke(mappedPin)
                                } else if (!currentLocked && zNow > 1.02f) {
                                    dragTarget = RamanDragTarget.PAN_CANVAS
                                }
                            }

                            RamanCanvasMode.PEAKS -> {
                                val liveLayouts = computeApexLayouts(
                                    markersNow,
                                    yMapNow,
                                    relMapNow,
                                    cal,
                                    cal2d,
                                    currentSelectedPeakId
                                ) { u, v -> normToScreenLive(u, v) }

                                // Hit test apex dots first (highest precision), then label pills, then vertical stems
                                val hitByApex = liveLayouts.minByOrNull { (it.apexPos - startPos).getDistance() }
                                    ?.takeIf { (it.apexPos - startPos).getDistance() <= peakHitPx }

                                val hitByPill = if (hitByApex == null) {
                                    liveLayouts.asReversed().firstOrNull { layout ->
                                        layout.pillRect.inflate(6.dp.toPx()).contains(startPos)
                                    }
                                } else null

                                val hitByStem = if (hitByApex == null && hitByPill == null) {
                                    liveLayouts.minByOrNull { layout ->
                                        val topY = min(layout.apexPos.y, layout.baselinePos.y)
                                        val botY = max(layout.apexPos.y, layout.baselinePos.y)
                                        if (startPos.y in (topY - 6.dp.toPx())..(botY + 8.dp.toPx())) {
                                            abs(startPos.x - layout.apexPos.x)
                                        } else {
                                            Float.MAX_VALUE
                                        }
                                    }?.takeIf { layout ->
                                        val topY = min(layout.apexPos.y, layout.baselinePos.y)
                                        val botY = max(layout.apexPos.y, layout.baselinePos.y)
                                        if (startPos.y in (topY - 6.dp.toPx())..(botY + 8.dp.toPx())) {
                                            abs(startPos.x - layout.apexPos.x) <= peakHitPx * 0.75f
                                        } else {
                                            false
                                        }
                                    }
                                } else null

                                val hitLayout = hitByApex ?: hitByPill ?: hitByStem
                                if (hitLayout != null) {
                                    dragTarget = RamanDragTarget.PEAK_PIN
                                    draggingMarkerId = hitLayout.marker.id
                                    dragOffsetPx = hitLayout.apexPos - startPos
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
                                activelyDraggingHandle = null
                                activelyDraggingMarkerId = null
                                activeFingerPosPx = null
                                draggingHandle = null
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

                                    RamanDragTarget.CAL_Y_MAX -> {
                                        activeFingerPosPx = change.position
                                        val norm = screenToNorm(change.position + dragOffsetPx)
                                        val updated2d = currentCalibration2D.copy(
                                            yMaxAnchorX = norm.x.coerceIn(0.001f, 0.999f),
                                            yMaxAnchorY = norm.y.coerceIn(0.02f, 0.97f)
                                        )
                                        currentOnCalibration2DChanged?.invoke(updated2d)
                                        change.consume()
                                    }

                                    RamanDragTarget.PEAK_PIN -> {
                                        activeFingerPosPx = change.position
                                        draggingMarkerId?.let { mid ->
                                            val norm = screenToNorm(change.position + dragOffsetPx)
                                            val cb2d = currentOnMarkerMoved2D
                                            if (cb2d != null) {
                                                cb2d(mid, norm.x.coerceIn(0f, 1f), norm.y.coerceIn(0f, 1f))
                                            } else {
                                                currentOnMarkerMoved(mid, norm.x.coerceIn(0f, 1f))
                                            }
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
                                RamanDragTarget.CAL_END,
                                RamanDragTarget.CAL_Y_MAX -> {
                                    currentOnCalHandle2DSelected?.invoke(draggingHandle)
                                }
                                else -> Unit
                            }
                        }

                        activelyDraggingHandle = null
                        activelyDraggingMarkerId = null
                        activeFingerPosPx = null
                    }
                }
        ) {
            val invZoom = 1f / zoomScale.coerceAtLeast(1f)
            val axisStrokePx = (2.1.dp.toPx() * invZoom).coerceAtLeast(0.95.dp.toPx())
            val gridStrokePx = (0.95.dp.toPx() * invZoom).coerceAtLeast(0.45.dp.toPx())
            val peakLineStrokePx = (1.25.dp.toPx() * invZoom).coerceAtLeast(0.6.dp.toPx())
            val peakSelectedLinePx = (1.85.dp.toPx() * invZoom).coerceAtLeast(0.85.dp.toPx())
            val baselineDotRadiusPx = (2.6.dp.toPx() * invZoom).coerceAtLeast(1.3.dp.toPx())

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

            // 2. Calibrated 2D Affine Grid (X-axis Origin -> X-Max, Y-axis Origin -> Y-Max)
            val startYNorm = calibration.resolvedStartY()
            val endYNorm = calibration.resolvedEndY()
            val startPx = normToScreen(calibration.startAnchor.normalizedX, startYNorm)
            val endPx = normToScreen(calibration.endAnchor.normalizedX, endYNorm)
            val yMaxPx = normToScreen(calibration2D.yMaxAnchorX, calibration2D.yMaxAnchorY)
            val (topRightNx, topRightNy) = RamanCalibration2DEngine.plotToNorm(1f, 1f, calibration, calibration2D)
            val topRightPx = normToScreen(topRightNx, topRightNy)
            val midAnchor = calibration.midAnchor
            val midPx = midAnchor?.let { normToScreen(it.normalizedX, calibration.resolvedMidY()) }

            val isCalibrate = mode == RamanCanvasMode.CALIBRATE
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            val gridAlpha = if (isCalibrate) 0.28f else 0.10f

            // Horizontal intensity gridlines (0%, 25%, 50%, 75%, 100%) following the tilted 2D frame
            val yDivs = 4
            for (step in 1..yDivs) {
                val v = step / yDivs.toFloat()
                val (lx, ly) = RamanCalibration2DEngine.plotToNorm(0f, v, calibration, calibration2D)
                val (rx, ry) = RamanCalibration2DEngine.plotToNorm(1f, v, calibration, calibration2D)
                val lPt = normToScreen(lx, ly)
                val rPt = normToScreen(rx, ry)
                drawLine(
                    color = CrosshairTeal.copy(alpha = if (step == yDivs && isCalibrate) 0.45f else gridAlpha),
                    start = lPt,
                    end = rPt,
                    strokeWidth = gridStrokePx,
                    pathEffect = if (isCalibrate) dashEffect else dashEffect
                )
                if (isCalibrate && step in 1 until yDivs) {
                    val yVal = calibration2D.iMin + v * calibration2D.intensitySpan
                    val lbl = RamanCalibration2DEngine.formatIntensityValue(yVal, calibration2D.isCustomCountsScale)
                    drawContext.canvas.nativeCanvas.drawText(
                        lbl,
                        (lPt.x - 6.dp.toPx()).coerceAtLeast(22.dp.toPx()),
                        lPt.y + 3.dp.toPx(),
                        yTickPaint
                    )
                }
            }

            // Vertical wavenumber gridlines projected cleanly along the 2D affine Y vector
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
            var tickWn = firstTick
            while (tickWn <= lastTick + 0.1f) {
                val u = RamanCalibration2DEngine.shiftToPlotU(tickWn, calibration, calibration2D)
                val (bx, by) = RamanCalibration2DEngine.plotToNorm(u, 0f, calibration, calibration2D)
                val (tx, ty) = RamanCalibration2DEngine.plotToNorm(u, 1f, calibration, calibration2D)
                val basePt = normToScreen(bx, by)
                val topPt = normToScreen(tx, ty)
                drawLine(
                    color = CrosshairOrange.copy(alpha = gridAlpha),
                    start = topPt,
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

            // Crisp connecting Y-axis (Origin -> Y-Max) in teal
            val yAxisAlpha = if (isCalibrate) 0.92f else 0.38f
            val axisEffect = if (isCalibrate) null else dashEffect
            val axisStroke = if (isCalibrate) axisStrokePx else gridStrokePx * 1.25f
            drawLine(Color.White.copy(alpha = yAxisAlpha * 0.65f), startPx, yMaxPx, axisStroke * 1.85f, StrokeCap.Round)
            drawLine(CrosshairTeal.copy(alpha = yAxisAlpha), startPx, yMaxPx, axisStroke, StrokeCap.Round, axisEffect)
            if (isCalibrate) {
                // Subtle frame completion along the top & right edges
                drawLine(CrosshairTeal.copy(alpha = 0.35f), yMaxPx, topRightPx, gridStrokePx, StrokeCap.Round, dashEffect)
                drawLine(CrosshairOrange.copy(alpha = 0.35f), endPx, topRightPx, gridStrokePx, StrokeCap.Round, dashEffect)
            }

            // Crisp connecting X-axis baseline (Origin -> [Split ->] X-Max) in orange
            val baselineAlpha = if (isCalibrate) 0.95f else 0.45f
            if (midPx != null) {
                drawLine(Color.White.copy(alpha = baselineAlpha * 0.7f), startPx, midPx, axisStroke * 1.9f, StrokeCap.Round)
                drawLine(CrosshairOrange.copy(alpha = baselineAlpha), startPx, midPx, axisStroke, StrokeCap.Round, axisEffect)
                drawLine(Color.White.copy(alpha = baselineAlpha * 0.7f), midPx, endPx, axisStroke * 1.9f, StrokeCap.Round)
                drawLine(SplitPurple.copy(alpha = baselineAlpha), midPx, endPx, axisStroke, StrokeCap.Round, axisEffect)
            } else {
                drawLine(Color.White.copy(alpha = baselineAlpha * 0.7f), startPx, endPx, axisStroke * 1.9f, StrokeCap.Round)
                drawLine(CrosshairOrange.copy(alpha = baselineAlpha), startPx, endPx, axisStroke, StrokeCap.Round, axisEffect)
            }

            // 2b. Calibrated 2D Reference Stick Overlays (projected 1-to-1 between I Min & I Max)
            if (overlayEntries.isNotEmpty()) {
                val stickAlpha = if (isCalibrate) 0.34f else 0.82f
                val stickStrokeW = (2.1.dp.toPx() * invZoom).coerceIn(1.3.dp.toPx(), 2.8.dp.toPx())
                val haloStrokeW = stickStrokeW + 1.4.dp.toPx()
                val tipDotRadius = (2.8.dp.toPx() * invZoom).coerceIn(1.8.dp.toPx(), 3.6.dp.toPx())
                val placedLabelRects = ArrayList<Rect>()

                overlayEntries.forEachIndexed { overlayIdx, overlay ->
                    val xShiftPx = if (overlayEntries.size > 1) {
                        if (overlayIdx == 0) -1.2.dp.toPx() else 1.2.dp.toPx()
                    } else 0f

                    val inBoundsPeaks = overlay.peaks.filter { peak ->
                        peak.shift in (minWn - 0.5f)..(maxWn + 0.5f)
                    }
                    if (inBoundsPeaks.isEmpty()) return@forEachIndexed

                    val maxRefInt = inBoundsPeaks.maxOf { it.intensity }.coerceAtLeast(1e-3f)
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
                        val u = RamanCalibration2DEngine.shiftToPlotU(refPeak.shift, calibration, calibration2D)
                        val v = (refPeak.intensity / maxRefInt).coerceIn(0.04f, 1f)
                        val (bnx, bny) = RamanCalibration2DEngine.plotToNorm(u, 0f, calibration, calibration2D)
                        val (tnx, tny) = RamanCalibration2DEngine.plotToNorm(u, v, calibration, calibration2D)
                        val basePt = normToScreen(bnx, bny)
                        val topPt = normToScreen(tnx, tny)
                        val xB = basePt.x + xShiftPx
                        val xT = topPt.x + xShiftPx
                        if (xB < -12f && xT < -12f) return@forEach
                        if (xB > size.width + 12f && xT > size.width + 12f) return@forEach

                        drawLine(
                            color = Color.White.copy(alpha = 0.72f * stickAlpha),
                            start = Offset(xB, basePt.y),
                            end = Offset(xT, topPt.y),
                            strokeWidth = haloStrokeW,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = overlay.color.copy(alpha = stickAlpha),
                            start = Offset(xB, basePt.y),
                            end = Offset(xT, topPt.y),
                            strokeWidth = stickStrokeW,
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.90f * stickAlpha),
                            radius = tipDotRadius + 0.9.dp.toPx(),
                            center = Offset(xT, topPt.y)
                        )
                        drawCircle(
                            color = overlay.color.copy(alpha = (stickAlpha + 0.14f).coerceAtMost(1f)),
                            radius = tipDotRadius,
                            center = Offset(xT, topPt.y)
                        )

                        if (!isCalibrate && refPeak.shift in topFiveShifts && xT in 18f..(size.width - 18f)) {
                            val labelText = refPeak.shift.roundToInt().toString()
                            val tw = stickLabelPaint.measureText(labelText)
                            val padH = 3.5.dp.toPx()
                            val padV = 1.5.dp.toPx()
                            val boxW = tw + padH * 2f
                            val boxH = (stickFm.descent - stickFm.ascent) + padV * 2f

                            var placed: Rect? = null
                            for (step in 0..3) {
                                val candidateTop = (topPt.y - boxH - 4.dp.toPx() - step * (boxH + 3.dp.toPx()))
                                    .coerceIn(4.dp.toPx(), (basePt.y - boxH - 6.dp.toPx()).coerceAtLeast(4.dp.toPx()))
                                val candidateLeft = (xT - boxW / 2f)
                                    .coerceIn(4.dp.toPx(), (size.width - boxW - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
                                val rect = Rect(candidateLeft, candidateTop, candidateLeft + boxW, candidateTop + boxH)
                                if (placedLabelRects.none { it.overlaps(rect) } &&
                                    drawPeakLayouts.none { it.pillRect.overlaps(rect) }
                                ) {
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

            // 3. 2D Peak-Tip Apex Pins with thin vertical dashed stems to the calibrated baseline
            val peakAlpha = if (isCalibrate) 0.42f else 1.0f
            val peakDash = PathEffect.dashPathEffect(floatArrayOf(7f, 5f), 0f)
            val fm = peakTextPaint.fontMetrics

            val orderedLayouts = drawPeakLayouts.sortedBy { it.isSelected }
            orderedLayouts.forEach { layout ->
                val activeColor = if (layout.isSelected) SelectedAmber else PeakPurple
                val stemColor = activeColor.copy(alpha = (if (layout.isSelected) 0.92f else 0.72f) * peakAlpha)

                // Thin vertical dashed stem from peak apex down to baseline intersection
                drawLine(
                    color = Color.White.copy(alpha = 0.65f * peakAlpha),
                    start = layout.apexPos,
                    end = layout.baselinePos,
                    strokeWidth = (if (layout.isSelected) peakSelectedLinePx else peakLineStrokePx) * 1.75f
                )
                drawLine(
                    color = stemColor,
                    start = layout.apexPos,
                    end = layout.baselinePos,
                    strokeWidth = if (layout.isSelected) peakSelectedLinePx else peakLineStrokePx,
                    pathEffect = peakDash
                )

                // Small baseline anchor dot
                drawCircle(
                    color = Color.White.copy(alpha = 0.9f * peakAlpha),
                    radius = baselineDotRadiusPx + 0.7.dp.toPx(),
                    center = layout.baselinePos
                )
                drawCircle(
                    color = activeColor.copy(alpha = 0.8f * peakAlpha),
                    radius = baselineDotRadiusPx,
                    center = layout.baselinePos
                )

                // Subtle connector if pill was shifted away horizontally or vertically from the apex dot
                val pillAnchor = Offset(
                    x = layout.pillRect.center.x,
                    y = if (layout.pillRect.bottom <= layout.apexPos.y) layout.pillRect.bottom else layout.pillRect.top
                )
                if ((pillAnchor - layout.apexPos).getDistance() > 9.dp.toPx()) {
                    drawLine(
                        color = activeColor.copy(alpha = 0.6f * peakAlpha),
                        start = pillAnchor,
                        end = layout.apexPos,
                        strokeWidth = 1.dp.toPx() * invZoom
                    )
                }

                // Crisp draggable dot sitting DIRECTLY on the peak apex
                val apexRadius = ((if (layout.isSelected) 5.8.dp else 4.6.dp).toPx() * invZoom).coerceAtLeast(2.6.dp.toPx())
                if (layout.isSelected && !isCalibrate) {
                    drawCircle(
                        color = SelectedAmber.copy(alpha = 0.28f),
                        radius = apexRadius + (5.dp.toPx() * invZoom).coerceAtLeast(2.8.dp.toPx()),
                        center = layout.apexPos
                    )
                }
                drawCircle(
                    color = Color.White.copy(alpha = peakAlpha),
                    radius = apexRadius + (1.4.dp.toPx() * invZoom).coerceAtLeast(0.8.dp.toPx()),
                    center = layout.apexPos
                )
                drawCircle(
                    color = activeColor.copy(alpha = peakAlpha),
                    radius = apexRadius,
                    center = layout.apexPos
                )
                // Inner pinpoint dot for dead-center tip alignment
                drawCircle(
                    color = Color.White.copy(alpha = 0.9f * peakAlpha),
                    radius = (1.3.dp.toPx() * invZoom).coerceAtLeast(0.65.dp.toPx()),
                    center = layout.apexPos
                )

                // Compact shift pill (selected pill also shows live I/I₀ %)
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

            // 4. 3-Point Free 2D Calibration Crosshairs (`Origin`, `X-Max`, `Y-Max` + optional `Split`)
            if (isCalibrate) {
                val startShiftLbl = "${calibration.startAnchor.wavenumber.roundToInt()} cm⁻¹"
                val endShiftLbl = "${calibration.endAnchor.wavenumber.roundToInt()} cm⁻¹"
                val iMinLbl = RamanCalibration2DEngine.formatIntensityValue(calibration2D.iMin, calibration2D.isCustomCountsScale)
                val iMaxLbl = RamanCalibration2DEngine.formatIntensityValue(calibration2D.iMax, calibration2D.isCustomCountsScale)

                val placeStartAbove = startPx.y > size.height * 0.78f
                val placeEndAbove = endPx.y > size.height * 0.78f
                val placeYMaxAbove = yMaxPx.y > size.height * 0.30f

                drawRamanCrosshairPin2D(
                    center = startPx,
                    label = "Origin ($startShiftLbl, $iMinLbl)",
                    baseColor = CrosshairOrange,
                    selectedColor = CrosshairOrangeDark,
                    isSelected = activeSelectedHandle == RamanCalHandle2D.ORIGIN,
                    invZoom = invZoom,
                    labelAbove = placeStartAbove,
                    alignRight = false,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = calLabelPaint,
                    pillPaint = if (activeSelectedHandle == RamanCalHandle2D.ORIGIN) calPillSelectedPaint else calPillOrangePaint
                )

                drawRamanCrosshairPin2D(
                    center = yMaxPx,
                    label = "Y-Max ($startShiftLbl, $iMaxLbl)",
                    baseColor = CrosshairTeal,
                    selectedColor = CrosshairTealDark,
                    isSelected = activeSelectedHandle == RamanCalHandle2D.Y_MAX,
                    invZoom = invZoom,
                    labelAbove = !placeYMaxAbove,
                    alignRight = false,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = calLabelPaint,
                    pillPaint = if (activeSelectedHandle == RamanCalHandle2D.Y_MAX) calPillTealSelectedPaint else calPillTealPaint
                )

                if (midAnchor != null && midPx != null) {
                    val midLabel = "Split ${midAnchor.wavenumber.roundToInt()} cm⁻¹"
                    drawRamanCrosshairPin2D(
                        center = midPx,
                        label = midLabel,
                        baseColor = SplitPurple,
                        selectedColor = SplitPurpleDark,
                        isSelected = activeSelectedHandle == RamanCalHandle2D.SPLIT,
                        invZoom = invZoom,
                        labelAbove = midPx.y > size.height * 0.55f,
                        alignRight = false,
                        centerLabel = true,
                        canvasW = size.width,
                        canvasH = size.height,
                        textPaint = calLabelPaint,
                        pillPaint = if (activeSelectedHandle == RamanCalHandle2D.SPLIT) calPillSelectedPaint else calPillPurplePaint
                    )
                }

                drawRamanCrosshairPin2D(
                    center = endPx,
                    label = "X-Max ($endShiftLbl, $iMinLbl)",
                    baseColor = CrosshairOrange,
                    selectedColor = CrosshairOrangeDark,
                    isSelected = activeSelectedHandle == RamanCalHandle2D.X_MAX,
                    invZoom = invZoom,
                    labelAbove = placeEndAbove,
                    alignRight = true,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = calLabelPaint,
                    pillPaint = if (activeSelectedHandle == RamanCalHandle2D.X_MAX) calPillSelectedPaint else calPillOrangePaint
                )
            }

            // 5. Circular 96.dp Magnifier Loupe (2.5× extra zoom) focused directly on crosshair or peak tip
            val draggingHandleNow = activelyDraggingHandle
            val draggingMarkerNow = activelyDraggingMarkerId?.let { id -> markers.firstOrNull { it.id == id } }
            if (draggingHandleNow != null || draggingMarkerNow != null) {
                val targetNorm: NormalizedPoint
                val loupeAccent: Color
                val readout: String
                val isPinDrag: Boolean

                if (draggingHandleNow != null) {
                    isPinDrag = true
                    when (draggingHandleNow) {
                        RamanCalHandle2D.ORIGIN -> {
                            targetNorm = NormalizedPoint(calibration.startAnchor.normalizedX, startYNorm)
                            loupeAccent = CrosshairOrangeDark
                            readout = "Origin · ${calibration.startAnchor.wavenumber.roundToInt()} cm⁻¹"
                        }
                        RamanCalHandle2D.X_MAX -> {
                            targetNorm = NormalizedPoint(calibration.endAnchor.normalizedX, endYNorm)
                            loupeAccent = CrosshairOrangeDark
                            readout = "X-Max · ${calibration.endAnchor.wavenumber.roundToInt()} cm⁻¹"
                        }
                        RamanCalHandle2D.Y_MAX -> {
                            targetNorm = NormalizedPoint(calibration2D.yMaxAnchorX, calibration2D.yMaxAnchorY)
                            loupeAccent = CrosshairTealDark
                            readout = "Y-Max · ${RamanCalibration2DEngine.formatIntensityValue(calibration2D.iMax, calibration2D.isCustomCountsScale)}"
                        }
                        RamanCalHandle2D.SPLIT -> {
                            val mid = calibration.midAnchor
                            targetNorm = NormalizedPoint(
                                mid?.normalizedX ?: 0.5f,
                                calibration.resolvedMidY()
                            )
                            loupeAccent = SplitPurpleDark
                            readout = "Split · ${(mid?.wavenumber ?: 1800f).roundToInt()} cm⁻¹"
                        }
                    }
                } else {
                    isPinDrag = false
                    val mk = draggingMarkerNow!!
                    val ny = (markerNormY[mk.id] ?: calibration.axisY).coerceIn(0f, 1f)
                    val relPct = (pinRelIntensities[mk.id] ?: mk.transmission).roundToInt().coerceIn(0, 100)
                    targetNorm = NormalizedPoint(mk.normalizedX, ny)
                    loupeAccent = PeakPurple
                    readout = "${mk.wavenumber.roundToInt()} cm⁻¹ · $relPct%"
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
                    calibration2D = calibration2D,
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
    calibration2D: RamanCalibration2D,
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

        // Magnified calibration axes preview
        val sPt = normToLoupe(calibration.startAnchor.normalizedX, calibration.resolvedStartY())
        val ePt = normToLoupe(calibration.endAnchor.normalizedX, calibration.resolvedEndY())
        val yPt = normToLoupe(calibration2D.yMaxAnchorX, calibration2D.yMaxAnchorY)
        drawLine(CrosshairTeal.copy(alpha = if (isCalibrationDrag) 0.9f else 0.45f), sPt, yPt, 1.5.dp.toPx())
        val mid = calibration.midAnchor
        if (mid != null) {
            val mPt = normToLoupe(mid.normalizedX, calibration.resolvedMidY())
            drawLine(CrosshairOrange.copy(alpha = if (isCalibrationDrag) 0.92f else 0.55f), sPt, mPt, 1.6.dp.toPx())
            drawLine(SplitPurple.copy(alpha = if (isCalibrationDrag) 0.92f else 0.55f), mPt, ePt, 1.6.dp.toPx())
        } else {
            drawLine(CrosshairOrange.copy(alpha = if (isCalibrationDrag) 0.92f else 0.55f), sPt, ePt, 1.6.dp.toPx())
        }

        if (!isCalibrationDrag) {
            drawLine(
                color = accentColor.copy(alpha = 0.72f),
                start = Offset(loupeCenter.x, loupeCenter.y),
                end = Offset(loupeCenter.x, loupeCenter.y + loupeRadius),
                strokeWidth = 1.2.dp.toPx(),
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
