package com.example.ui.calculators.ir.digitizer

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
import com.example.data.ir.CalibrationPinType
import com.example.data.ir.FtirRefPeak
import com.example.data.ir.IrCalibration2D
import com.example.data.ir.IrCalibrationAxis
import com.example.data.ir.IrCalibrationEngine
import com.example.data.ir.IrControlNode
import com.example.data.ir.IrMarker
import com.example.data.ir.IrSplineEngine
import com.example.data.ir.NormalizedPoint
import com.example.ui.calculators.ir.IrCanvasMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

const val IR_MIN_ZOOM = 1f
const val IR_MAX_ZOOM = 6f

val IrOverlayColorEmerald = Color(0xFF0F766E)
val IrOverlayColorMagenta = Color(0xFFC026D3)

/**
 * Reference compound stick-bar overlay rendered onto the calibrated FT-IR digitizer canvas.
 */
data class IrCanvasOverlay(
    val id: String,
    val name: String,
    val color: Color,
    val peaks: List<FtirRefPeak>
)

private val IrCrosshairOrange = Color(0xFFFF9800)
private val IrCrosshairOrangeDark = Color(0xFFE65100)
private val IrYMaxTeal = Color(0xFF00897B)
private val IrYMaxTealDark = Color(0xFF004D40)
private val IrSplitPurple = Color(0xFF7B1FA2)
private val IrSplitPurpleDark = Color(0xFF4A148C)
private val IrTraceCyan = Color(0xFF00BCD4)
private val IrSplineBlue = Color(0xFF0284C7)
private val IrNodeAccent = Color(0xFF7C3AED)
private val IrPeakTeal = Color(0xFF00838F)
private val IrPeakPurple = Color(0xFF6750A4)
private val IrSelectedAmber = Color(0xFFFFB300)

private enum class IrDragTarget {
    NONE,
    PAN_CANVAS,
    CAL_START,
    CAL_MID,
    CAL_END,
    CAL_Y_MAX,
    TRACE_DRAW,
    ADJUST_NODE,
    ADJUST_BG_OR_TAP,
    PEAK_PIN,
    PEAK_BG_OR_TAP
}

private data class StaggeredIrPeakLayout(
    val marker: IrMarker,
    val stemX: Float,
    val baselineY: Float,
    val tipYNorm: Float,
    val tipScreenY: Float,
    val label: String,
    val pillRect: Rect,
    val isSelected: Boolean,
    val row: Int
)

/**
 * Shared zoom/pan state matching UV-Vis Band Gap, Raman, 13C-NMR, and ¹H-NMR analyzers so the
 * compact toolbar strip outside the canvas frame stays synchronized with pinch gestures.
 */
@Stable
class IrViewportState {
    var zoomScale by mutableFloatStateOf(IR_MIN_ZOOM)
        private set
    var panOffset by mutableStateOf(Offset.Zero)
        private set

    fun updateTransform(newScale: Float, newPan: Offset) {
        zoomScale = newScale.coerceIn(IR_MIN_ZOOM, IR_MAX_ZOOM)
        panOffset = if (zoomScale <= 1.001f) Offset.Zero else newPan
    }

    fun stepZoom(factor: Float) {
        val target = (zoomScale * factor).coerceIn(IR_MIN_ZOOM, IR_MAX_ZOOM)
        val ratio = if (zoomScale > 0f) target / zoomScale else 1f
        zoomScale = target
        panOffset = if (target <= 1.001f) Offset.Zero else panOffset * ratio
    }

    fun reset() {
        zoomScale = IR_MIN_ZOOM
        panOffset = Offset.Zero
    }
}

@Composable
fun rememberIrViewportState(): IrViewportState = remember { IrViewportState() }

/**
 * Precision 4-mode interactive 2D FT-IR Spectrum Canvas (matching UV-Vis Analyzer):
 * - **Calibrate**: 3 linked 2D crosshair pins (`Origin`, `X-Max`, `Y-Max`) + optional split pin.
 * - **Trace**: 1-finger freehand continuous drawing along the FT-IR curve (no cluttered dots).
 * - **Adjust**: Hollow inverse-scaled editable spline nodes with drag, tap-to-insert, & magnifier loupe.
 * - **Peaks**: 2D peak pins storing both `cm⁻¹` (X) and `%T / Abs` relative intensity (Y),
 *   with a subtle peak-tip dot along each dashed stem.
 * - Simultaneous 2-finger pinch-to-zoom (`1×–6×`) & pan across all modes.
 */
@Composable
fun IrSpectrumCanvas(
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
    mode: IrCanvasMode = IrCanvasMode.PEAKS,
    isZoomPanLocked: Boolean = false,
    viewportState: IrViewportState = rememberIrViewportState(),
    onEditCalibrationPin: ((CalibrationPinType) -> Unit)? = null,
    overlayEntries: List<IrCanvasOverlay> = emptyList(),
    // --- Full 2D upgrade parameters (defaulted for backward compatibility) ---
    calibration2D: IrCalibration2D = IrCalibration2D(),
    onCalibration2DChanged: (IrCalibration2D) -> Unit = {},
    markerYPositions: Map<String, Float> = emptyMap(),
    onMarkerMoved2D: ((markerId: String, newNormX: Float, newNormY: Float) -> Unit)? = null,
    controlNodes: List<IrControlNode> = emptyList(),
    activeTraceStroke: List<NormalizedPoint> = emptyList(),
    selectedNodeId: String? = null,
    onTraceStrokeStart: (NormalizedPoint) -> Unit = {},
    onTraceStrokeAppend: (NormalizedPoint) -> Unit = {},
    onTraceStrokeFinish: () -> Unit = {},
    onTraceStrokeCancel: () -> Unit = {},
    onNodeSelected: (String?) -> Unit = {},
    onNodeMoved: (nodeId: String, point: NormalizedPoint) -> Unit = { _, _ -> },
    onNodeInsertOnCurve: (NormalizedPoint) -> Unit = {}
) {
    val density = LocalDensity.current
    val basePinHitRadiusPx = with(density) { 26.dp.toPx() }
    val basePeakHitRadiusPx = with(density) { 24.dp.toPx() }
    val baseNodeHitRadiusPx = with(density) { 24.dp.toPx() }
    val minHitRadiusPx = with(density) { 16.dp.toPx() }
    val tapSlopPx = with(density) { 9.dp.toPx() }

    var activelyDraggingPin by remember { mutableStateOf<CalibrationPinType?>(null) }
    var activelyDraggingYMax by remember { mutableStateOf(false) }
    var activelyDraggingMarkerId by remember { mutableStateOf<String?>(null) }
    var activelyDraggingNodeId by remember { mutableStateOf<String?>(null) }
    var activeFingerPosPx by remember { mutableStateOf<Offset?>(null) }

    val safeBitmap = bitmap?.takeUnless { it.isRecycled }
    val imageBitmap = remember(safeBitmap) { safeBitmap?.asImageBitmap() }

    val currentCalibration by rememberUpdatedState(calibration)
    val currentCal2D by rememberUpdatedState(calibration2D)
    val currentMarkers by rememberUpdatedState(markers)
    val currentMarkerY by rememberUpdatedState(markerYPositions)
    val currentNodes by rememberUpdatedState(controlNodes)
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
    val currentOnEditCalibrationPin by rememberUpdatedState(onEditCalibrationPin)
    val currentOnTraceStart by rememberUpdatedState(onTraceStrokeStart)
    val currentOnTraceAppend by rememberUpdatedState(onTraceStrokeAppend)
    val currentOnTraceFinish by rememberUpdatedState(onTraceStrokeFinish)
    val currentOnTraceCancel by rememberUpdatedState(onTraceStrokeCancel)
    val currentOnNodeSelected by rememberUpdatedState(onNodeSelected)
    val currentOnNodeMoved by rememberUpdatedState(onNodeMoved)
    val currentOnNodeInsert by rememberUpdatedState(onNodeInsertOnCurve)

    // Precompute smooth monotone cubic spline points whenever controlNodes change
    val splinePoints = remember(controlNodes) {
        if (controlNodes.size >= 2) {
            IrSplineEngine.evaluateMonotoneCubicSpline(controlNodes, samplesPerSegment = 14)
        } else {
            emptyList()
        }
    }

    val calLabelPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 9.8.sp.toPx() }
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
    val loupeBadgeBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(228, 15, 23, 42)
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
            color = android.graphics.Color.argb(235, 0, 137, 123)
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
            color = android.graphics.Color.argb(200, 191, 54, 12)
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
    val overlayLabelPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(235, 15, 118, 110)
            textSize = with(density) { 8.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val overlayLabelBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(215, 255, 255, 255)
            style = Paint.Style.FILL
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clipToBounds()
            .testTag("ir_spectrum_canvas_container")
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
            yMap: Map<String, Float>,
            cal: IrCalibrationAxis,
            selPeakId: String?,
            toScreen: (Float, Float) -> Offset
        ): List<StaggeredIrPeakLayout> {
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
                    val tipYNorm = (yMap[marker.id] ?: (baseYNorm * 0.6f)).coerceIn(0.03f, 0.96f)
                    val baseScreen = toScreen(marker.normalizedX, baseYNorm)
                    val tipScreen = toScreen(marker.normalizedX, tipYNorm)
                    val stemX = baseScreen.x

                    val pillLeft = (stemX - pillW / 2f).coerceIn(
                        pillEdgeMargin,
                        (canvasW - pillW - pillEdgeMargin).coerceAtLeast(pillEdgeMargin)
                    )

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
                    StaggeredIrPeakLayout(
                        marker = marker,
                        stemX = stemX,
                        baselineY = baseScreen.y,
                        tipYNorm = tipYNorm,
                        tipScreenY = tipScreen.y,
                        label = label,
                        pillRect = Rect(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH),
                        isSelected = isSel,
                        row = chosenRow
                    )
                }
        }

        val drawPeakLayouts = computePeakLayouts(markers, markerYPositions, calibration, selectedPeakId) { u, v ->
            normToScreen(u, v)
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("ir_spectrum_canvas")
                .pointerInput(baseLeft, baseTop, baseWidth, baseHeight) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val modeNow = currentMode
                        val cal = currentCalibration
                        val cal2d = currentCal2D
                        val markersNow = currentMarkers
                        val yMapNow = currentMarkerY
                        val nodesNow = currentNodes
                        val zNow = viewportState.zoomScale

                        val pinHitPx = (basePinHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)
                        val peakHitPx = (basePeakHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)
                        val nodeHitPx = (baseNodeHitRadiusPx / zNow.coerceAtLeast(1f)).coerceAtLeast(minHitRadiusPx)

                        var dragTarget = IrDragTarget.NONE
                        var draggingPinType: CalibrationPinType? = null
                        var draggingMarkerId: String? = null
                        var draggingNodeId: String? = null
                        var dragOffsetPx = Offset.Zero
                        var isMultiTouch = false
                        var movedBeyondSlop = false
                        var traceStarted = false
                        val startPos = down.position

                        when (modeNow) {
                            IrCanvasMode.CALIBRATE -> {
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
                                            draggingPinType = CalibrationPinType.START
                                            dragOffsetPx = startPx - startPos
                                            dragTarget = IrDragTarget.CAL_START
                                            activelyDraggingPin = CalibrationPinType.START
                                            currentOnCalibrationPinSelected?.invoke(CalibrationPinType.START)
                                        }
                                        dEnd -> {
                                            draggingPinType = CalibrationPinType.END
                                            dragOffsetPx = endPx - startPos
                                            dragTarget = IrDragTarget.CAL_END
                                            activelyDraggingPin = CalibrationPinType.END
                                            currentOnCalibrationPinSelected?.invoke(CalibrationPinType.END)
                                        }
                                        dYMax -> {
                                            dragOffsetPx = yMaxPx - startPos
                                            dragTarget = IrDragTarget.CAL_Y_MAX
                                            activelyDraggingYMax = true
                                            currentOnCalibrationPinSelected?.invoke(null)
                                        }
                                        else -> {
                                            draggingPinType = CalibrationPinType.MID
                                            dragOffsetPx = (midPx ?: startPos) - startPos
                                            dragTarget = IrDragTarget.CAL_MID
                                            activelyDraggingPin = CalibrationPinType.MID
                                            currentOnCalibrationPinSelected?.invoke(CalibrationPinType.MID)
                                        }
                                    }
                                } else if (!currentLocked && zNow > 1.02f) {
                                    dragTarget = IrDragTarget.PAN_CANVAS
                                }
                            }

                            IrCanvasMode.TRACE -> {
                                dragTarget = IrDragTarget.TRACE_DRAW
                                activeFingerPosPx = startPos
                            }

                            IrCanvasMode.ADJUST -> {
                                val hitNode = nodesNow.minByOrNull { node ->
                                    (normToScreenLive(node.x, node.y) - startPos).getDistance()
                                }?.takeIf { node ->
                                    (normToScreenLive(node.x, node.y) - startPos).getDistance() <= nodeHitPx
                                }
                                if (hitNode != null) {
                                    val nodePx = normToScreenLive(hitNode.x, hitNode.y)
                                    draggingNodeId = hitNode.id
                                    dragOffsetPx = nodePx - startPos
                                    dragTarget = IrDragTarget.ADJUST_NODE
                                    activelyDraggingNodeId = hitNode.id
                                    activeFingerPosPx = startPos
                                    currentOnNodeSelected(hitNode.id)
                                } else {
                                    dragTarget = IrDragTarget.ADJUST_BG_OR_TAP
                                }
                            }

                            IrCanvasMode.PEAKS -> {
                                val liveLayouts = computePeakLayouts(
                                    markersNow,
                                    yMapNow,
                                    cal,
                                    currentSelectedPeakId
                                ) { u, v -> normToScreenLive(u, v) }

                                val hitByTip = liveLayouts.minByOrNull { layout ->
                                    (Offset(layout.stemX, layout.tipScreenY) - startPos).getDistance()
                                }?.takeIf { layout ->
                                    (Offset(layout.stemX, layout.tipScreenY) - startPos).getDistance() <= peakHitPx
                                }
                                val hitByPill = if (hitByTip == null) {
                                    liveLayouts.asReversed().firstOrNull { layout ->
                                        layout.pillRect.inflate(6.dp.toPx()).contains(startPos)
                                    }
                                } else null
                                val hitByStem = if (hitByTip == null && hitByPill == null) {
                                    liveLayouts.minByOrNull { layout ->
                                        val dStem = if (startPos.y in layout.pillRect.bottom..(layout.baselineY + peakHitPx * 0.5f)) {
                                            abs(startPos.x - layout.stemX)
                                        } else Float.MAX_VALUE
                                        dStem
                                    }?.takeIf { layout ->
                                        val dStem = if (startPos.y in layout.pillRect.bottom..(layout.baselineY + peakHitPx * 0.5f)) {
                                            abs(startPos.x - layout.stemX)
                                        } else Float.MAX_VALUE
                                        dStem <= peakHitPx * 0.85f
                                    }
                                } else null

                                val hitLayout = hitByTip ?: hitByPill ?: hitByStem
                                if (hitLayout != null) {
                                    dragTarget = IrDragTarget.PEAK_PIN
                                    draggingMarkerId = hitLayout.marker.id
                                    // Preserve 2D drag offset if grabbed on tip dot, or X offset if grabbed on pill/stem
                                    val anchorY = if (hitByTip != null) hitLayout.tipScreenY else startPos.y
                                    dragOffsetPx = Offset(hitLayout.stemX - startPos.x, anchorY - startPos.y)
                                    activelyDraggingMarkerId = hitLayout.marker.id
                                    activeFingerPosPx = startPos
                                    currentOnMarkerSelected(hitLayout.marker.id)
                                } else {
                                    dragTarget = IrDragTarget.PEAK_BG_OR_TAP
                                }
                            }
                        }

                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }

                            if (pressed.size >= 2) {
                                // Cancel any in-progress single-finger draw/drag & run seamless 2-finger pinch-zoom/pan
                                if (traceStarted) {
                                    currentOnTraceCancel()
                                    traceStarted = false
                                }
                                activelyDraggingPin = null
                                activelyDraggingYMax = false
                                activelyDraggingMarkerId = null
                                activelyDraggingNodeId = null
                                activeFingerPosPx = null
                                draggingPinType = null
                                draggingMarkerId = null
                                draggingNodeId = null
                                isMultiTouch = true
                                dragTarget = IrDragTarget.NONE

                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)

                                val oldScale = viewportState.zoomScale
                                val oldPan = clampPan(viewportState.panOffset, oldScale)
                                val newScale = (oldScale * zoomChange).coerceIn(IR_MIN_ZOOM, IR_MAX_ZOOM)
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
                                    IrDragTarget.CAL_START,
                                    IrDragTarget.CAL_MID,
                                    IrDragTarget.CAL_END -> {
                                        activeFingerPosPx = change.position
                                        val norm = screenToNorm(change.position + dragOffsetPx)
                                        val newY = norm.y.coerceIn(0.03f, 0.97f)
                                        val curCal = currentCalibration
                                        val updatedCal = when (dragTarget) {
                                            IrDragTarget.CAL_START -> {
                                                val maxLim = (curCal.midAnchor?.normalizedX ?: curCal.endAnchor.normalizedX) - 0.01f
                                                val newX = norm.x.coerceIn(0.001f, maxLim.coerceAtLeast(0.002f))
                                                val ey = curCal.resolvedEndY()
                                                // Link Y-Max X softly when moving Origin horizontally for clean vertical axis
                                                val dx = newX - curCal.startAnchor.normalizedX
                                                currentOnCalibration2DChanged(
                                                    currentCal2D.copy(
                                                        yMaxAnchorX = (currentCal2D.yMaxAnchorX + dx).coerceIn(0.001f, 0.999f)
                                                    )
                                                )
                                                curCal.copy(
                                                    startAnchor = curCal.startAnchor.copy(normalizedX = newX, normalizedY = newY),
                                                    axisY = ((newY + ey) / 2f).coerceIn(0.03f, 0.97f)
                                                )
                                            }
                                            IrDragTarget.CAL_END -> {
                                                val minLim = (curCal.midAnchor?.normalizedX ?: curCal.startAnchor.normalizedX) + 0.01f
                                                val newX = norm.x.coerceIn(minLim.coerceAtMost(0.998f), 0.999f)
                                                val sy = curCal.resolvedStartY()
                                                curCal.copy(
                                                    endAnchor = curCal.endAnchor.copy(normalizedX = newX, normalizedY = newY),
                                                    axisY = ((sy + newY) / 2f).coerceIn(0.03f, 0.97f)
                                                )
                                            }
                                            IrDragTarget.CAL_MID -> {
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

                                    IrDragTarget.CAL_Y_MAX -> {
                                        activeFingerPosPx = change.position
                                        val norm = screenToNorm(change.position + dragOffsetPx)
                                        val maxAllowedY = (currentCalibration.resolvedStartY() - 0.04f).coerceAtLeast(0.05f)
                                        currentOnCalibration2DChanged(
                                            currentCal2D.copy(
                                                yMaxAnchorX = norm.x.coerceIn(0.001f, 0.999f),
                                                yMaxAnchorY = norm.y.coerceIn(0.01f, maxAllowedY)
                                            )
                                        )
                                        change.consume()
                                    }

                                    IrDragTarget.TRACE_DRAW -> {
                                        activeFingerPosPx = change.position
                                        if (!traceStarted && movedBeyondSlop) {
                                            traceStarted = true
                                            currentOnTraceStart(screenToNorm(startPos))
                                        }
                                        if (traceStarted) {
                                            currentOnTraceAppend(screenToNorm(change.position))
                                            change.consume()
                                        }
                                    }

                                    IrDragTarget.ADJUST_NODE -> {
                                        activeFingerPosPx = change.position
                                        draggingNodeId?.let { nid ->
                                            val norm = screenToNorm(change.position + dragOffsetPx)
                                            currentOnNodeMoved(nid, norm)
                                        }
                                        change.consume()
                                    }

                                    IrDragTarget.PEAK_PIN -> {
                                        activeFingerPosPx = change.position
                                        draggingMarkerId?.let { mid ->
                                            val norm = screenToNorm(change.position + dragOffsetPx)
                                            val move2d = currentOnMarkerMoved2D
                                            if (move2d != null) {
                                                move2d(mid, norm.x.coerceIn(0f, 1f), norm.y.coerceIn(0.02f, 0.97f))
                                            } else {
                                                currentOnMarkerMoved(mid, norm.x.coerceIn(0f, 1f))
                                            }
                                        }
                                        change.consume()
                                    }

                                    IrDragTarget.ADJUST_BG_OR_TAP,
                                    IrDragTarget.PEAK_BG_OR_TAP,
                                    IrDragTarget.PAN_CANVAS -> {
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

                                    IrDragTarget.NONE -> Unit
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (!isMultiTouch) {
                            if (traceStarted) {
                                currentOnTraceFinish()
                            } else if (!movedBeyondSlop) {
                                when (dragTarget) {
                                    IrDragTarget.PEAK_BG_OR_TAP -> {
                                        currentOnMarkerAdded(screenToNorm(startPos))
                                    }
                                    IrDragTarget.ADJUST_BG_OR_TAP -> {
                                        val tapNorm = screenToNorm(startPos)
                                        val insertPt = IrSplineEngine.findCurveInsertionPoint(
                                            tapNorm = tapNorm,
                                            nodes = currentNodes,
                                            maxDistNorm = 0.05f
                                        )
                                        if (insertPt != null) {
                                            currentOnNodeInsert(insertPt)
                                        } else {
                                            currentOnNodeSelected(null)
                                        }
                                    }
                                    IrDragTarget.CAL_START,
                                    IrDragTarget.CAL_MID,
                                    IrDragTarget.CAL_END -> {
                                        draggingPinType?.let { pin ->
                                            currentOnCalibrationPinSelected?.invoke(pin)
                                            currentOnEditCalibrationPin?.invoke(pin)
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        }

                        activelyDraggingPin = null
                        activelyDraggingYMax = false
                        activelyDraggingMarkerId = null
                        activelyDraggingNodeId = null
                        activeFingerPosPx = null
                    }
                }
        ) {
            val invZoom = 1f / zoomScale.coerceAtLeast(1f)
            val axisStrokePx = (2.2.dp.toPx() * invZoom).coerceAtLeast(0.95.dp.toPx())
            val gridStrokePx = (0.95.dp.toPx() * invZoom).coerceAtLeast(0.45.dp.toPx())
            val peakLineStrokePx = (1.35.dp.toPx() * invZoom).coerceAtLeast(0.65.dp.toPx())
            val peakSelectedLinePx = (1.9.dp.toPx() * invZoom).coerceAtLeast(0.9.dp.toPx())
            val baselineDotRadiusPx = (3.4.dp.toPx() * invZoom).coerceAtLeast(1.5.dp.toPx())
            val curveStrokePx = (2.4.dp.toPx() * invZoom).coerceAtLeast(1.0.dp.toPx())

            // 1. Aspect-fitted spectrum bitmap (or clean white canvas with placeholder grid)
            val topLeft = normToScreen(0f, 0f)
            val bottomRight = normToScreen(1f, 1f)
            val dstSize = IntSize(
                width = (bottomRight.x - topLeft.x).roundToInt().coerceAtLeast(1),
                height = (bottomRight.y - topLeft.y).roundToInt().coerceAtLeast(1)
            )
            val dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt())

            if (imageBitmap != null) {
                drawImage(image = imageBitmap, dstOffset = dstOffset, dstSize = dstSize)
            } else {
                drawRect(
                    color = Color.White,
                    topLeft = topLeft,
                    size = Size(
                        width = (bottomRight.x - topLeft.x).coerceAtLeast(1f),
                        height = (bottomRight.y - topLeft.y).coerceAtLeast(1f)
                    )
                )
                drawIrPlaceholderGrid(
                    topLeft = topLeft,
                    width = bottomRight.x - topLeft.x,
                    height = bottomRight.y - topLeft.y,
                    strokeWidth = gridStrokePx
                )
            }

            // 2. Calibrated 2D Bounding Frame (Origin -> X-Max & Origin -> Y-Max) + Gridlines
            val startYNorm = calibration.resolvedStartY()
            val endYNorm = calibration.resolvedEndY()
            val startPx = normToScreen(calibration.startAnchor.normalizedX, startYNorm)
            val endPx = normToScreen(calibration.endAnchor.normalizedX, endYNorm)
            val yMaxPx = normToScreen(calibration2D.yMaxAnchorX, calibration2D.yMaxAnchorY)
            val topRightNormX = calibration.endAnchor.normalizedX + (calibration2D.yMaxAnchorX - calibration.startAnchor.normalizedX)
            val topRightNormY = endYNorm + (calibration2D.yMaxAnchorY - startYNorm)
            val topRightPx = normToScreen(topRightNormX.coerceIn(0f, 1f), topRightNormY.coerceIn(0f, 1f))
            val midAnchor = calibration.midAnchor
            val midPx = midAnchor?.let { normToScreen(it.normalizedX, calibration.resolvedMidY()) }

            val isCalibrate = mode == IrCanvasMode.CALIBRATE
            val isTrace = mode == IrCanvasMode.TRACE
            val isAdjust = mode == IrCanvasMode.ADJUST
            val isPeaks = mode == IrCanvasMode.PEAKS
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            val gridAlpha = if (isCalibrate) 0.28f else 0.10f

            // Subtle vertical wavenumber gridlines extending up to the calibrated Y-Max top edge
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
                val u = IrCalibrationEngine.calculateNormalizedX(tickWn, calibration)
                val basePt = normToScreen(u, calibration.baselineYAt(u))
                val topU = u + (calibration2D.yMaxAnchorX - calibration.startAnchor.normalizedX)
                val topPt = normToScreen(topU, calibration2D.yMaxAnchorY)
                drawLine(
                    color = IrCrosshairOrange.copy(alpha = gridAlpha),
                    start = topPt,
                    end = basePt,
                    strokeWidth = gridStrokePx,
                    pathEffect = if (isCalibrate) null else dashEffect
                )
                if (isCalibrate) {
                    val tickLen = (6.dp.toPx() * invZoom).coerceAtLeast(3.dp.toPx())
                    drawLine(
                        color = IrCrosshairOrangeDark.copy(alpha = 0.72f),
                        start = basePt,
                        end = Offset(basePt.x, basePt.y + tickLen),
                        strokeWidth = gridStrokePx * 1.3f
                    )
                    val nearAnchor = abs(basePt.x - startPx.x) < 44.dp.toPx() ||
                        abs(basePt.x - endPx.x) < 44.dp.toPx() ||
                        (midPx != null && abs(basePt.x - midPx.x) < 44.dp.toPx())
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

            // Subtle horizontal Y-axis gridlines & labels in Calibrate mode
            val yTicks = 4
            for (tIdx in 1..yTicks) {
                val f = tIdx / yTicks.toFloat()
                val lPt = Offset(startPx.x + (yMaxPx.x - startPx.x) * f, startPx.y + (yMaxPx.y - startPx.y) * f)
                val rPt = Offset(endPx.x + (topRightPx.x - endPx.x) * f, endPx.y + (topRightPx.y - endPx.y) * f)
                drawLine(
                    color = IrYMaxTeal.copy(alpha = if (isCalibrate) 0.24f else 0.08f),
                    start = lPt,
                    end = rPt,
                    strokeWidth = gridStrokePx,
                    pathEffect = if (tIdx == yTicks && isCalibrate) dashEffect else dashEffect
                )
                if (isCalibrate && tIdx < yTicks) {
                    val yVal = calibration2D.yMin + f * (calibration2D.yMaxVal - calibration2D.yMin)
                    val lbl = formatIrYValue(yVal, calibration2D.isTransmittance)
                    drawContext.canvas.nativeCanvas.drawText(
                        lbl,
                        (lPt.x - 6.dp.toPx()).coerceAtLeast(24.dp.toPx()),
                        lPt.y + 3.dp.toPx(),
                        yTickPaint
                    )
                }
            }

            // Crisp L-shaped axes: X baseline (orange) + Y axis (teal) + dashed plot-frame top/right edges
            val baselineAlpha = if (isCalibrate) 0.95f else 0.40f
            val baselineStroke = if (isCalibrate) axisStrokePx else gridStrokePx * 1.25f
            val baselineEffect = if (isCalibrate) null else dashEffect
            if (midPx != null) {
                drawLine(Color.White.copy(alpha = baselineAlpha * 0.7f), startPx, midPx, baselineStroke * 1.9f, StrokeCap.Round)
                drawLine(IrCrosshairOrange.copy(alpha = baselineAlpha), startPx, midPx, baselineStroke, StrokeCap.Round, baselineEffect)
                drawLine(Color.White.copy(alpha = baselineAlpha * 0.7f), midPx, endPx, baselineStroke * 1.9f, StrokeCap.Round)
                drawLine(IrSplitPurple.copy(alpha = baselineAlpha), midPx, endPx, baselineStroke, StrokeCap.Round, baselineEffect)
            } else {
                drawLine(Color.White.copy(alpha = baselineAlpha * 0.7f), startPx, endPx, baselineStroke * 1.9f, StrokeCap.Round)
                drawLine(IrCrosshairOrange.copy(alpha = baselineAlpha), startPx, endPx, baselineStroke, StrokeCap.Round, baselineEffect)
            }
            // Y-Max vertical axis line
            drawLine(Color.White.copy(alpha = baselineAlpha * 0.7f), startPx, yMaxPx, baselineStroke * 1.8f, StrokeCap.Round)
            drawLine(IrYMaxTeal.copy(alpha = baselineAlpha), startPx, yMaxPx, baselineStroke, StrokeCap.Round, baselineEffect)
            if (isCalibrate) {
                // Soft dashed rectangle closing top/right boundary
                drawLine(IrYMaxTeal.copy(alpha = 0.45f), yMaxPx, topRightPx, gridStrokePx * 1.2f, pathEffect = dashEffect)
                drawLine(IrYMaxTeal.copy(alpha = 0.45f), endPx, topRightPx, gridStrokePx * 1.2f, pathEffect = dashEffect)
            }

            // 2b. Traced Spline Curve & Live Freehand Stroke
            if (splinePoints.size >= 2) {
                val path = Path()
                val p0 = normToScreen(splinePoints[0].x, splinePoints[0].y)
                path.moveTo(p0.x, p0.y)
                for (i in 1 until splinePoints.size) {
                    val pi = normToScreen(splinePoints[i].x, splinePoints[i].y)
                    path.lineTo(pi.x, pi.y)
                }
                val curveAlpha = when {
                    isCalibrate -> 0.35f
                    isTrace && activeTraceStroke.size >= 2 -> 0.28f
                    else -> 0.94f
                }
                val curveColor = if (isTrace) IrTraceCyan else IrSplineBlue
                drawPath(
                    path = path,
                    color = Color.White.copy(alpha = 0.72f * curveAlpha),
                    style = Stroke(width = curveStrokePx + 1.8.dp.toPx() * invZoom, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = path,
                    color = curveColor.copy(alpha = curveAlpha),
                    style = Stroke(width = curveStrokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Active live freehand stroke (bright cyan, crisp smooth continuous line, zero dots)
            if (activeTraceStroke.size >= 2) {
                val livePath = Path()
                val s0 = normToScreen(activeTraceStroke[0].x, activeTraceStroke[0].y)
                livePath.moveTo(s0.x, s0.y)
                for (i in 1 until activeTraceStroke.size) {
                    val si = normToScreen(activeTraceStroke[i].x, activeTraceStroke[i].y)
                    livePath.lineTo(si.x, si.y)
                }
                drawPath(
                    path = livePath,
                    color = Color.White.copy(alpha = 0.85f),
                    style = Stroke(width = (curveStrokePx + 2.4.dp.toPx() * invZoom), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = livePath,
                    color = IrTraceCyan,
                    style = Stroke(width = curveStrokePx * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // 2c. Live Reference Stick Overlay (classic downward transmittance style, up to 2 compounds)
            if (overlayEntries.isNotEmpty()) {
                val stickStrokePx = (2.3.dp.toPx() * invZoom).coerceAtLeast(1.15.dp.toPx())
                val stickHaloPx = stickStrokePx + 1.4.dp.toPx()
                val tipDotRadiusPx = (2.6.dp.toPx() * invZoom).coerceAtLeast(1.4.dp.toPx())
                val overlayAlphaMul = when {
                    isCalibrate -> 0.42f
                    isTrace -> 0.55f
                    else -> 1.0f
                }
                val fmOv = overlayLabelPaint.fontMetrics
                val ovPadH = 3.dp.toPx()
                val ovPadV = 1.5.dp.toPx()
                val ovPillH = (fmOv.descent - fmOv.ascent) + ovPadV * 2f

                overlayEntries.forEachIndexed { entryIdx, entry ->
                    val inBoundsPeaks = entry.peaks.filter { it.wavenumber in minWn..maxWn }
                    if (inBoundsPeaks.isEmpty()) return@forEachIndexed
                    val top5Set = inBoundsPeaks.sortedByDescending { it.intensity }.take(5).map { it.wavenumber }.toSet()
                    val barColor = entry.color.copy(alpha = 0.72f * overlayAlphaMul)
                    val dotColor = entry.color.copy(alpha = 0.88f * overlayAlphaMul)
                    val haloColor = Color.White.copy(alpha = 0.50f * overlayAlphaMul)

                    val argb = android.graphics.Color.argb(
                        (235 * overlayAlphaMul).roundToInt().coerceIn(0, 255),
                        (entry.color.red * 255).roundToInt(),
                        (entry.color.green * 255).roundToInt(),
                        (entry.color.blue * 255).roundToInt()
                    )
                    overlayLabelPaint.color = argb

                    inBoundsPeaks.forEach { refPeak ->
                        val u = IrCalibrationEngine.calculateNormalizedX(refPeak.wavenumber, calibration)
                        if (u !in 0f..1f) return@forEach
                        val topScreen = normToScreen(u, calibration2D.yMaxAnchorY)
                        val baseScreen = normToScreen(u, calibration.baselineYAt(u))
                        val stickX = topScreen.x
                        if (stickX < -10f || stickX > size.width + 10f) return@forEach

                        val stickTopY = max(topScreen.y, topLeft.y)
                        val availDrop = (baseScreen.y - stickTopY).coerceAtLeast(24.dp.toPx())
                        val scaledFraction = (refPeak.intensity / 100f).coerceIn(0.06f, 1.0f)
                        val stickEndY = (stickTopY + availDrop * 0.88f * scaledFraction)
                            .coerceAtMost(size.height - 4.dp.toPx())

                        drawLine(haloColor, Offset(stickX, stickTopY), Offset(stickX, stickEndY), stickHaloPx, StrokeCap.Round)
                        drawLine(barColor, Offset(stickX, stickTopY), Offset(stickX, stickEndY), stickStrokePx, StrokeCap.Round)
                        drawCircle(haloColor, tipDotRadiusPx + 0.8.dp.toPx(), Offset(stickX, stickEndY))
                        drawCircle(dotColor, tipDotRadiusPx, Offset(stickX, stickEndY))

                        if (refPeak.wavenumber in top5Set && !isCalibrate) {
                            val lbl = "${refPeak.wavenumber.roundToInt()}"
                            val tw = overlayLabelPaint.measureText(lbl)
                            val pw = tw + ovPadH * 2f
                            val labelOffset = if (entryIdx == 0) 4.dp.toPx() else (ovPillH + 6.dp.toPx())
                            val pLeft = (stickX - pw / 2f).coerceIn(3.dp.toPx(), (size.width - pw - 3.dp.toPx()).coerceAtLeast(3.dp.toPx()))
                            val pTop = (stickEndY + labelOffset).coerceIn(4.dp.toPx(), (size.height - ovPillH - 3.dp.toPx()).coerceAtLeast(4.dp.toPx()))
                            drawContext.canvas.nativeCanvas.drawRoundRect(pLeft, pTop, pLeft + pw, pTop + ovPillH, 4.dp.toPx(), 4.dp.toPx(), overlayLabelBgPaint)
                            drawContext.canvas.nativeCanvas.drawText(lbl, pLeft + pw / 2f, pTop + ovPadV - fmOv.ascent, overlayLabelPaint)
                        }
                    }
                }
            }

            // 2d. Editable Hollow Nodes (shown ONLY in Adjust mode — UV-Vis exact standard)
            if (isAdjust && controlNodes.isNotEmpty()) {
                val baseNodeR = (5.4.dp.toPx() * invZoom).coerceAtLeast(2.6.dp.toPx())
                val selectedNodeR = (7.2.dp.toPx() * invZoom).coerceAtLeast(3.4.dp.toPx())
                val nodeStroke = (2.0.dp.toPx() * invZoom).coerceAtLeast(0.95.dp.toPx())
                controlNodes.forEach { node ->
                    val isSel = node.id == selectedNodeId || node.id == activelyDraggingNodeId
                    val pt = normToScreen(node.x, node.y)
                    val r = if (isSel) selectedNodeR else baseNodeR
                    if (isSel) {
                        drawCircle(IrNodeAccent.copy(alpha = 0.24f), r + (5.dp.toPx() * invZoom).coerceAtLeast(2.5.dp.toPx()), pt)
                    }
                    drawCircle(Color.White.copy(alpha = 0.94f), r, pt)
                    drawCircle(if (isSel) IrNodeAccent else IrSplineBlue, r, pt, style = Stroke(width = nodeStroke))
                }
            }

            // 3. Peak Markers with Staggered Dark Pills & Subtle 2D Peak-Tip Dots
            val peakAlpha = when {
                isPeaks -> 1.0f
                isCalibrate -> 0.30f
                isTrace -> 0.26f
                else -> 0.45f // Adjust
            }
            val peakDash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            val fm = peakTextPaint.fontMetrics

            val orderedLayouts = drawPeakLayouts.sortedBy { it.isSelected }
            orderedLayouts.forEach { layout ->
                val activeColor = if (layout.isSelected) IrSelectedAmber else IrPeakTeal
                val stemColor = activeColor.copy(alpha = (if (layout.isSelected) 0.95f else 0.80f) * peakAlpha)
                val pillCenterX = layout.pillRect.center.x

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

                if (abs(pillCenterX - layout.stemX) > 2.dp.toPx()) {
                    drawLine(
                        color = activeColor.copy(alpha = 0.85f * peakAlpha),
                        start = Offset(pillCenterX, layout.pillRect.bottom),
                        end = Offset(layout.stemX, layout.pillRect.bottom + 5.dp.toPx()),
                        strokeWidth = 1.1.dp.toPx()
                    )
                }

                // Baseline intersection dot
                drawCircle(Color.White.copy(alpha = 0.92f * peakAlpha), baselineDotRadiusPx + 0.8.dp.toPx(), Offset(layout.stemX, layout.baselineY))
                drawCircle(activeColor.copy(alpha = 0.85f * peakAlpha), baselineDotRadiusPx * 0.85f, Offset(layout.stemX, layout.baselineY))

                // Subtle 2D Peak-Tip Dot showing the exact tapped/dragged (x, y) intensity position
                val tipY = layout.tipScreenY.coerceIn(layout.pillRect.bottom, layout.baselineY)
                val tipR = ((if (layout.isSelected) 5.8.dp else 4.4.dp).toPx() * invZoom).coerceAtLeast(2.4.dp.toPx())
                if (layout.isSelected && isPeaks) {
                    drawCircle(
                        color = IrSelectedAmber.copy(alpha = 0.28f),
                        radius = tipR + (5.dp.toPx() * invZoom).coerceAtLeast(2.5.dp.toPx()),
                        center = Offset(layout.stemX, tipY)
                    )
                }
                drawCircle(Color.White.copy(alpha = 0.96f * peakAlpha), tipR + 1.0.dp.toPx(), Offset(layout.stemX, tipY))
                drawCircle(activeColor.copy(alpha = peakAlpha), tipR, Offset(layout.stemX, tipY))

                // Dark wavenumber pill
                drawRoundRect(
                    color = Color(0xEB0F172A).copy(alpha = peakAlpha),
                    topLeft = layout.pillRect.topLeft,
                    size = layout.pillRect.size,
                    cornerRadius = CornerRadius(5.dp.toPx())
                )
                drawRoundRect(
                    color = (if (layout.isSelected) IrSelectedAmber else IrPeakPurple).copy(alpha = 0.9f * peakAlpha),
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

            // 4. 3-Point 2D Calibration Crosshairs: Origin (Left, Y Min), X-Max (Right, Y Min), Y-Max (Left, Y Max)
            if (isCalibrate) {
                val leftWnLabel = "${calibration.startAnchor.wavenumber.roundToInt()}"
                val rightWnLabel = "${calibration.endAnchor.wavenumber.roundToInt()}"
                val yMinStr = formatIrYValue(calibration2D.yMin, calibration2D.isTransmittance)
                val yMaxStr = formatIrYValue(calibration2D.yMaxVal, calibration2D.isTransmittance)

                drawIrCrosshairPin2D(
                    center = startPx,
                    label = "Origin ($leftWnLabel, $yMinStr)",
                    baseColor = IrCrosshairOrange,
                    selectedColor = IrCrosshairOrangeDark,
                    isSelected = selectedCalibrationPin == CalibrationPinType.START,
                    invZoom = invZoom,
                    labelAbove = startPx.y > size.height * 0.78f,
                    alignRight = false,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = calLabelPaint,
                    pillPaint = if (selectedCalibrationPin == CalibrationPinType.START) calPillSelectedPaint else calPillOrangePaint
                )

                drawIrCrosshairPin2D(
                    center = yMaxPx,
                    label = "Y-Max ($yMaxStr)",
                    baseColor = IrYMaxTeal,
                    selectedColor = IrYMaxTealDark,
                    isSelected = activelyDraggingYMax,
                    invZoom = invZoom,
                    labelAbove = yMaxPx.y > size.height * 0.25f,
                    alignRight = false,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = calLabelPaint,
                    pillPaint = calPillTealPaint
                )

                if (midAnchor != null && midPx != null) {
                    drawIrCrosshairPin2D(
                        center = midPx,
                        label = "Split ${midAnchor.wavenumber.roundToInt()} cm⁻¹",
                        baseColor = IrSplitPurple,
                        selectedColor = IrSplitPurpleDark,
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

                drawIrCrosshairPin2D(
                    center = endPx,
                    label = "X-Max ($rightWnLabel, $yMinStr)",
                    baseColor = IrCrosshairOrange,
                    selectedColor = IrCrosshairOrangeDark,
                    isSelected = selectedCalibrationPin == CalibrationPinType.END,
                    invZoom = invZoom,
                    labelAbove = endPx.y > size.height * 0.78f,
                    alignRight = true,
                    canvasW = size.width,
                    canvasH = size.height,
                    textPaint = calLabelPaint,
                    pillPaint = if (selectedCalibrationPin == CalibrationPinType.END) calPillSelectedPaint else calPillOrangePaint
                )
            }

            // 5. Precision circular Magnifier Loupe (~96.dp, 2.5× extra zoom) while dragging any pin, node, or peak
            val draggingPinNow = activelyDraggingPin
            val draggingYMaxNow = activelyDraggingYMax
            val draggingNodeNow = activelyDraggingNodeId?.let { id -> controlNodes.firstOrNull { it.id == id } }
            val draggingMarkerNow = activelyDraggingMarkerId?.let { id -> markers.firstOrNull { it.id == id } }
            if (draggingPinNow != null || draggingYMaxNow || draggingNodeNow != null || draggingMarkerNow != null) {
                val targetNorm: NormalizedPoint
                val loupeAccent: Color
                val readout: String
                val isPinDrag: Boolean

                when {
                    draggingYMaxNow -> {
                        isPinDrag = true
                        targetNorm = NormalizedPoint(calibration2D.yMaxAnchorX, calibration2D.yMaxAnchorY)
                        loupeAccent = IrYMaxTealDark
                        readout = "Y-Max ${formatIrYValue(calibration2D.yMaxVal, calibration2D.isTransmittance)}"
                    }
                    draggingPinNow != null -> {
                        isPinDrag = true
                        when (draggingPinNow) {
                            CalibrationPinType.START -> {
                                targetNorm = NormalizedPoint(calibration.startAnchor.normalizedX, startYNorm)
                                loupeAccent = IrCrosshairOrangeDark
                                readout = "${calibration.startAnchor.wavenumber.roundToInt()} cm⁻¹ · Origin"
                            }
                            CalibrationPinType.END -> {
                                targetNorm = NormalizedPoint(calibration.endAnchor.normalizedX, endYNorm)
                                loupeAccent = IrCrosshairOrangeDark
                                readout = "${calibration.endAnchor.wavenumber.roundToInt()} cm⁻¹ · X-Max"
                            }
                            CalibrationPinType.MID -> {
                                val mid = calibration.midAnchor
                                targetNorm = NormalizedPoint(mid?.normalizedX ?: 0.5f, calibration.resolvedMidY())
                                loupeAccent = IrSplitPurpleDark
                                readout = "${(mid?.wavenumber ?: 2000f).roundToInt()} cm⁻¹ · Split"
                            }
                        }
                    }
                    draggingNodeNow != null -> {
                        isPinDrag = true
                        targetNorm = draggingNodeNow.toNormalizedPoint()
                        loupeAccent = IrNodeAccent
                        val wn = IrSplineEngine.calculateWavenumber2D(targetNorm, calibration, calibration2D)
                        val yv = IrSplineEngine.calculateYValue(targetNorm, calibration, calibration2D)
                        readout = "${wn.roundToInt()} cm⁻¹ · ${formatIrYValue(yv, calibration2D.isTransmittance)}"
                    }
                    else -> {
                        isPinDrag = false
                        val mk = draggingMarkerNow!!
                        val tipY = (markerYPositions[mk.id] ?: calibration.baselineYAt(mk.normalizedX)).coerceIn(0.02f, 0.97f)
                        targetNorm = NormalizedPoint(mk.normalizedX, tipY)
                        loupeAccent = IrPeakTeal
                        val relInt = IrSplineEngine.calculateRelativeIntensity(targetNorm, calibration, calibration2D)
                        readout = "${mk.wavenumber.roundToInt()} cm⁻¹ · ${relInt.roundToInt()}% int"
                    }
                }

                val fingerX = activeFingerPosPx?.x ?: normToScreen(targetNorm.x, targetNorm.y).x
                val placeOnRight = fingerX < size.width / 2f

                drawIrMagnifierLoupe(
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

private fun formatIrYValue(value: Float, isTransmittance: Boolean): String {
    return if (isTransmittance) {
        "${value.roundToInt()}%"
    } else {
        String.format(Locale.US, "%.2f", value)
    }
}

private fun DrawScope.drawIrPlaceholderGrid(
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

private fun DrawScope.drawIrCrosshairPin2D(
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

    drawCircle(activeColor.copy(alpha = if (isSelected) 0.28f else 0.16f), outerRadius, center)
    drawLine(Color.White, Offset(center.x - tickLen, center.y), Offset(center.x + tickLen, center.y), crossW * 2f, StrokeCap.Round)
    drawLine(Color.White, Offset(center.x, center.y - tickLen), Offset(center.x, center.y + tickLen), crossW * 2f, StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = 0.88f), ringRadius, center)
    drawCircle(activeColor, ringRadius, center, style = Stroke(width = strokeW))
    drawLine(activeColor, Offset(center.x - tickLen, center.y), Offset(center.x + tickLen, center.y), crossW, StrokeCap.Round)
    drawLine(activeColor, Offset(center.x, center.y - tickLen), Offset(center.x, center.y + tickLen), crossW, StrokeCap.Round)
    drawCircle(activeColor, (2.3.dp.toPx() * invZoom).coerceAtLeast(1.1.dp.toPx()), center)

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
    drawContext.canvas.nativeCanvas.drawRoundRect(clampedLeft, clampedTop, clampedLeft + pillW, clampedTop + pillH, cornerR, cornerR, pillPaint)
    drawContext.canvas.nativeCanvas.drawText(label, clampedLeft + pillW / 2f, clampedTop + padV - fm.ascent, textPaint)
}

private fun DrawScope.drawIrMagnifierLoupe(
    targetNorm: NormalizedPoint,
    placeOnRight: Boolean,
    imageBitmap: ImageBitmap?,
    baseWidth: Float,
    baseHeight: Float,
    currentZoom: Float,
    calibration: IrCalibrationAxis,
    calibration2D: IrCalibration2D,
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

    drawCircle(Color.Black.copy(alpha = 0.25f), loupeRadius + 3.dp.toPx(), Offset(cx, cy + 2.dp.toPx()))

    clipPath(clipCircle) {
        drawCircle(Color.White, loupeRadius, loupeCenter)

        if (imageBitmap != null) {
            val tl = normToLoupe(0f, 0f)
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                dstSize = IntSize(magW.roundToInt().coerceAtLeast(1), magH.roundToInt().coerceAtLeast(1))
            )
        }

        val sPt = normToLoupe(calibration.startAnchor.normalizedX, calibration.resolvedStartY())
        val ePt = normToLoupe(calibration.endAnchor.normalizedX, calibration.resolvedEndY())
        val yMaxPt = normToLoupe(calibration2D.yMaxAnchorX, calibration2D.yMaxAnchorY)
        val mid = calibration.midAnchor
        if (mid != null) {
            val mPt = normToLoupe(mid.normalizedX, calibration.resolvedMidY())
            drawLine(IrCrosshairOrange.copy(alpha = if (isCalibrationDrag) 0.9f else 0.5f), sPt, mPt, 1.5.dp.toPx())
            drawLine(IrSplitPurple.copy(alpha = if (isCalibrationDrag) 0.9f else 0.5f), mPt, ePt, 1.5.dp.toPx())
        } else {
            drawLine(IrCrosshairOrange.copy(alpha = if (isCalibrationDrag) 0.9f else 0.5f), sPt, ePt, 1.5.dp.toPx())
        }
        drawLine(IrYMaxTeal.copy(alpha = if (isCalibrationDrag) 0.9f else 0.45f), sPt, yMaxPt, 1.5.dp.toPx())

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
        drawCircle(accentColor, 2.2.dp.toPx(), loupeCenter)
    }

    drawCircle(Color.White, loupeRadius, loupeCenter, style = Stroke(width = 3.5.dp.toPx()))
    drawCircle(accentColor, loupeRadius + 1.5.dp.toPx(), loupeCenter, style = Stroke(width = 1.8.dp.toPx()))

    if (readoutText.isNotEmpty()) {
        val tw = badgePaint.measureText(readoutText)
        val pillW = tw + 14.dp.toPx()
        val pillH = 18.dp.toPx()
        val left = (cx - pillW / 2f).coerceIn(4.dp.toPx(), (size.width - pillW - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))
        val top = (cy + loupeRadius + 5.dp.toPx()).coerceAtMost(size.height - pillH - 2.dp.toPx())
        drawContext.canvas.nativeCanvas.drawRoundRect(left, top, left + pillW, top + pillH, pillH / 2f, pillH / 2f, badgeBgPaint)
        val fm = badgePaint.fontMetrics
        drawContext.canvas.nativeCanvas.drawText(readoutText, left + pillW / 2f, top + (pillH - (fm.descent + fm.ascent)) / 2f, badgePaint)
    }
}
