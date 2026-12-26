package com.example.ui.calculators.uvvis

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

private val TaucOrangeAccent = Color(0xFFE65100)
private val FitExcellentColor = Color(0xFF2E7D32)
private val FitGoodColor = Color(0xFF00796B)
private val FitRefineColor = Color(0xFFC62828)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UvVisTaucPlotTab(
    state: UvVisUiState,
    taucPoints: List<TaucPoint>,
    fit: TaucLinearFit?,
    onSelectTransitionType: (TaucTransitionType) -> Unit,
    onAutoFit: () -> Unit,
    onFitWindowChange: (Float, Float) -> Unit,
    onZoomToEdgeChange: (Boolean) -> Unit = {},
    onShareReport: () -> Unit,
    onGoToDigitizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!state.canComputeBandGap || taucPoints.size < 2) {
        UvVisTaucEmptyTab(
            onGoToDigitizer = onGoToDigitizer,
            modifier = modifier
        )
        return
    }

    val minEnergy = remember(taucPoints) { taucPoints.first().photonEnergyEv.toFloat() }
    val maxEnergy = remember(taucPoints) { taucPoints.last().photonEnergyEv.toFloat() }
    val sliderLow = (state.fitWindowLowEv ?: (minEnergy + (maxEnergy - minEnergy) * 0.35f))
        .coerceIn(minEnergy, maxEnergy)
    val sliderHigh = (state.fitWindowHighEv ?: (minEnergy + (maxEnergy - minEnergy) * 0.65f))
        .coerceIn(sliderLow, maxEnergy)
    val yAxisTitle = state.transitionType.yAxisLabel(state.yAxisQuantity)

    val zoomToEdge = state.isZoomToEdgeEnabled
    var manualRange by remember(taucPoints) { mutableStateOf<Pair<Double, Double>?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Transition Type Selector Chips
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tauc_transition_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Transition Type",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = PrimaryPurple.copy(alpha = 0.10f)
                        ) {
                            Text(
                                text = state.yAxisQuantity.chipLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryPurple,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TaucTransitionType.entries.forEach { transition ->
                            val selected = state.transitionType == transition
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectTransitionType(transition) },
                                label = {
                                    Text(
                                        text = transition.chipLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tauc_transition_${transition.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // 2. Interactive Tauc Plot Card + RangeSlider
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tauc_plot_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "$yAxisTitle vs. hν (eV)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryPurple
                            )
                            Text(
                                text = if (state.yAxisQuantity == YAxisQuantity.REFLECTANCE) {
                                    "Kubelka–Munk DRS transform"
                                } else {
                                    "Tauc absorption edge extrapolation"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    manualRange = null
                                    onAutoFit()
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tauc_autofit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoFixHigh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Auto-Fit Linear Edge",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            FilterChip(
                                selected = zoomToEdge,
                                onClick = {
                                    manualRange = null
                                    onZoomToEdgeChange(!zoomToEdge)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.CenterFocusStrong,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = "Zoom to Edge",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TaucOrangeAccent.copy(alpha = 0.14f),
                                    selectedLabelColor = TaucOrangeAccent,
                                    selectedLeadingIconColor = TaucOrangeAccent
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tauc_zoom_to_edge_chip")
                            )
                        }
                    }

                    TaucPlotCanvas(
                        points = taucPoints,
                        fit = fit,
                        windowLowEv = sliderLow.toDouble(),
                        windowHighEv = sliderHigh.toDouble(),
                        yAxisTitle = yAxisTitle,
                        zoomToEdge = zoomToEdge,
                        manualRange = manualRange,
                        onManualRangeChange = { newRange ->
                            manualRange = newRange
                            if (newRange != null) onZoomToEdgeChange(false)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(272.dp)
                            .testTag("tauc_plot_canvas")
                    )

                    if (manualRange != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = { manualRange = null },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tauc_reset_plot_zoom_button")
                            ) {
                                Text(
                                    text = "Reset Plot View",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (fit == null || !fit.isValid) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TaucOrangeAccent.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, TaucOrangeAccent.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tauc_invalid_fit_prompt")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = TaucOrangeAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Adjust the range slider onto the steep rising absorption edge",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TaucOrangeAccent,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Fit Window: %.2f – %.2f eV",
                                    sliderLow,
                                    sliderHigh
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = TaucOrangeAccent,
                                modifier = Modifier.testTag("tauc_fit_window_label")
                            )
                            Text(
                                text = String.format(Locale.US, "%d pts", fit?.pointCount ?: 0),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (maxEnergy > minEnergy + 0.01f) {
                            RangeSlider(
                                value = sliderLow..sliderHigh,
                                onValueChange = { range ->
                                    val minSpan = 0.02f.coerceAtMost((maxEnergy - minEnergy) * 0.5f)
                                    val lo = range.start.coerceIn(minEnergy, maxEnergy - minSpan)
                                    val hi = range.endInclusive.coerceIn(lo + minSpan, maxEnergy)
                                    onFitWindowChange(lo, hi)
                                },
                                valueRange = minEnergy..maxEnergy,
                                colors = SliderDefaults.colors(
                                    thumbColor = TaucOrangeAccent,
                                    activeTrackColor = TaucOrangeAccent,
                                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tauc_range_slider")
                            )
                        }
                    }
                }
            }
        }

        // 3. Compact Band Gap Result Summary Card
        item {
            TaucResultSummaryCard(
                transitionType = state.transitionType,
                fit = fit,
                onShareReport = onShareReport
            )
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun TaucPlotCanvas(
    points: List<TaucPoint>,
    fit: TaucLinearFit?,
    windowLowEv: Double,
    windowHighEv: Double,
    yAxisTitle: String,
    zoomToEdge: Boolean,
    manualRange: Pair<Double, Double>?,
    onManualRangeChange: (Pair<Double, Double>?) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val axisColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val axisTitleColor = MaterialTheme.colorScheme.onSurface.toArgb()

    val dataMinE = if (points.isNotEmpty()) points.first().photonEnergyEv else 0.0
    val dataMaxE = if (points.isNotEmpty()) points.last().photonEnergyEv else 5.0
    val dataSpanE = (dataMaxE - dataMinE).coerceAtLeast(0.2)

    val egForBounds = fit?.takeIf { it.isValid }?.bandGapEv
    val targetMinX: Double
    val targetMaxX: Double
    when {
        manualRange != null -> {
            targetMinX = manualRange.first
            targetMaxX = manualRange.second
        }
        zoomToEdge && egForBounds != null && fit != null -> {
            val zMin = max(dataMinE, egForBounds - 0.8)
            val zMax = min(dataMaxE, fit.eHigh + 0.6)
            if (zMax - zMin >= 0.45) {
                targetMinX = zMin
                targetMaxX = zMax
            } else {
                targetMinX = max(dataMinE, egForBounds - 0.5)
                targetMaxX = min(dataMaxE, targetMinX + 1.2)
            }
        }
        else -> {
            targetMinX = if (egForBounds != null && egForBounds < dataMinE) {
                max(0.0, max(egForBounds - dataSpanE * 0.08, dataMinE - dataSpanE * 0.35))
            } else {
                dataMinE
            }
            targetMaxX = dataMaxE
        }
    }

    val visibleMaxDataY = remember(points, targetMinX, targetMaxX, fit, zoomToEdge) {
        if (points.isEmpty()) 1.0
        else if (zoomToEdge || manualRange != null) {
            val inView = points.filter { it.photonEnergyEv in targetMinX..targetMaxX }
            val maxCurve = inView.maxOfOrNull { it.taucY } ?: points.maxOf { it.taucY }
            val tangentAtHigh = fit?.takeIf { it.isValid }?.let { it.slope * it.eHigh + it.intercept } ?: 0.0
            max(max(maxCurve, tangentAtHigh) * 1.16, 1e-6)
        } else {
            max(points.maxOf { it.taucY } * 1.12, 1e-6)
        }
    }
    val targetMaxY = niceCeiling(visibleMaxDataY)

    val animMinX by animateFloatAsState(
        targetValue = targetMinX.toFloat(),
        animationSpec = if (manualRange != null) spring(stiffness = Spring.StiffnessHigh) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "tauc_min_x"
    )
    val animMaxX by animateFloatAsState(
        targetValue = targetMaxX.toFloat(),
        animationSpec = if (manualRange != null) spring(stiffness = Spring.StiffnessHigh) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "tauc_max_x"
    )
    val animMaxY by animateFloatAsState(
        targetValue = targetMaxY.toFloat(),
        animationSpec = if (manualRange != null) spring(stiffness = Spring.StiffnessHigh) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "tauc_max_y"
    )

    val currentMinX by rememberUpdatedState(targetMinX)
    val currentMaxX by rememberUpdatedState(targetMaxX)
    val currentDataMinE by rememberUpdatedState(dataMinE)
    val currentDataMaxE by rememberUpdatedState(dataMaxE)
    val currentOnManualRange by rememberUpdatedState(onManualRangeChange)
    val currentIsZoomed by rememberUpdatedState(manualRange != null || zoomToEdge)

    val tickPaint = remember(density, textColor) {
        Paint().apply {
            isAntiAlias = true
            color = textColor
            textSize = with(density) { 10.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
    }
    val axisLabelPaint = remember(density, axisTitleColor) {
        Paint().apply {
            isAntiAlias = true
            color = axisTitleColor
            textSize = with(density) { 11.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val egLabelPaint = remember(density) {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            textSize = with(density) { 10.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            val padLeftPx = 52.dp.toPx()
            val padRightPx = 16.dp.toPx()
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var isPinching = false
                do {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    val plotW = (size.width - padLeftPx - padRightPx).coerceAtLeast(10f)
                    val fullMin = currentDataMinE
                    val fullMax = currentDataMaxE
                    val fullSpan = (fullMax - fullMin).coerceAtLeast(0.2)
                    val curLo = currentMinX
                    val curHi = currentMaxX
                    val curSpan = (curHi - curLo).coerceAtLeast(0.2)

                    if (pressed.size >= 2) {
                        isPinching = true
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        val centroid = event.calculateCentroid(useCurrent = false)
                        val anchorFrac = if (centroid != Offset.Unspecified) {
                            ((centroid.x - padLeftPx) / plotW).toDouble().coerceIn(0.0, 1.0)
                        } else 0.5
                        val anchorE = curLo + anchorFrac * curSpan
                        val newSpan = (curSpan / zoom.coerceAtLeast(0.2f)).coerceIn(0.35, fullSpan)
                        if (newSpan >= fullSpan * 0.985) {
                            currentOnManualRange(null)
                        } else {
                            val panShiftE = -(pan.x / plotW) * newSpan
                            var nLo = anchorE - anchorFrac * newSpan + panShiftE
                            var nHi = nLo + newSpan
                            if (nLo < fullMin) {
                                nLo = fullMin
                                nHi = nLo + newSpan
                            }
                            if (nHi > fullMax) {
                                nHi = fullMax
                                nLo = nHi - newSpan
                            }
                            currentOnManualRange(nLo to nHi)
                        }
                        event.changes.forEach { it.consume() }
                    } else if (!isPinching && pressed.size == 1 && currentIsZoomed) {
                        val change = pressed.first()
                        val dx = change.positionChange().x
                        if (abs(dx) > 1.5f) {
                            val shiftE = -(dx / plotW) * curSpan
                            var nLo = curLo + shiftE
                            var nHi = curHi + shiftE
                            if (nLo < fullMin) {
                                nLo = fullMin
                                nHi = nLo + curSpan
                            }
                            if (nHi > fullMax) {
                                nHi = fullMax
                                nLo = nHi - curSpan
                            }
                            currentOnManualRange(nLo to nHi)
                            change.consume()
                        }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
    ) {
        if (points.size < 2) return@Canvas

        val padLeft = 52.dp.toPx()
        val padRight = 16.dp.toPx()
        val padTop = 18.dp.toPx()
        val padBottom = 42.dp.toPx()

        val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
        val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

        val rawMinX = animMinX.toDouble()
        val rawMaxX = animMaxX.toDouble()
        val spanX = (rawMaxX - rawMinX).coerceAtLeast(0.1)

        val plotMaxY = animMaxY.toDouble().coerceAtLeast(1e-6)
        val plotMinY = 0.0

        fun xToPx(ev: Double): Float = padLeft + (((ev - rawMinX) / spanX) * plotW).toFloat()
        fun yToPx(y: Double): Float = padTop + plotH - (((y - plotMinY) / (plotMaxY - plotMinY)) * plotH).toFloat()

        // Plot surface background
        drawRect(
            color = BackgroundLight.copy(alpha = 0.6f),
            topLeft = Offset(padLeft, padTop),
            size = Size(plotW, plotH)
        )

        // Horizontal gridlines + Y ticks
        val yTicks = 4
        for (i in 0..yTicks) {
            val yVal = plotMinY + (i.toDouble() / yTicks) * (plotMaxY - plotMinY)
            val py = yToPx(yVal)
            drawLine(
                color = if (i == 0) axisColor else gridColor,
                start = Offset(padLeft, py),
                end = Offset(padLeft + plotW, py),
                strokeWidth = if (i == 0) 1.5.dp.toPx() else 0.8.dp.toPx()
            )
            tickPaint.textAlign = Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(
                formatTickY(yVal),
                padLeft - 6.dp.toPx(),
                py + tickPaint.textSize * 0.35f,
                tickPaint
            )
        }

        // Vertical gridlines + X ticks
        val xStep = niceStep(spanX, targetTicks = 5)
        val firstTick = ceil(rawMinX / xStep) * xStep
        var xt = firstTick
        tickPaint.textAlign = Paint.Align.CENTER
        while (xt <= rawMaxX + xStep * 0.01) {
            val px = xToPx(xt)
            if (px in (padLeft - 1f)..(padLeft + plotW + 1f)) {
                drawLine(
                    color = gridColor,
                    start = Offset(px, padTop),
                    end = Offset(px, padTop + plotH),
                    strokeWidth = 0.8.dp.toPx()
                )
                drawContext.canvas.nativeCanvas.drawText(
                    String.format(Locale.US, "%.1f", xt),
                    px,
                    padTop + plotH + tickPaint.textSize + 5.dp.toPx(),
                    tickPaint
                )
            }
            xt += xStep
        }

        // Y-axis line
        drawLine(
            color = axisColor,
            start = Offset(padLeft, padTop),
            end = Offset(padLeft, padTop + plotH),
            strokeWidth = 1.5.dp.toPx()
        )

        // Axis titles
        drawContext.canvas.nativeCanvas.drawText(
            "Photon Energy hν (eV)",
            padLeft + plotW / 2f,
            size.height - 6.dp.toPx(),
            axisLabelPaint
        )
        drawContext.canvas.nativeCanvas.apply {
            save()
            rotate(-90f, 14.dp.toPx(), padTop + plotH / 2f)
            drawText(yAxisTitle, 14.dp.toPx(), padTop + plotH / 2f, axisLabelPaint)
            restore()
        }

        // Clip curve, fit window & tangent line cleanly inside axes frame when zoomed
        clipRect(left = padLeft, top = padTop, right = padLeft + plotW, bottom = padTop + plotH) {
            // 1. Soft shaded vertical band for active [windowLowEv, windowHighEv]
            val bandLeft = xToPx(windowLowEv).coerceIn(padLeft, padLeft + plotW)
            val bandRight = xToPx(windowHighEv).coerceIn(padLeft, padLeft + plotW)
            if (bandRight > bandLeft) {
                drawRect(
                    color = TaucOrangeAccent.copy(alpha = 0.12f),
                    topLeft = Offset(bandLeft, padTop),
                    size = Size(bandRight - bandLeft, plotH)
                )
                val edgeDash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                drawLine(
                    color = TaucOrangeAccent.copy(alpha = 0.45f),
                    start = Offset(bandLeft, padTop),
                    end = Offset(bandLeft, padTop + plotH),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = edgeDash
                )
                drawLine(
                    color = TaucOrangeAccent.copy(alpha = 0.45f),
                    start = Offset(bandRight, padTop),
                    end = Offset(bandRight, padTop + plotH),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = edgeDash
                )
            }

            // 2. Full Tauc curve in PrimaryPurple
            val fullPath = Path()
            points.forEachIndexed { idx, pt ->
                val px = xToPx(pt.photonEnergyEv)
                val py = yToPx(pt.taucY)
                if (idx == 0) fullPath.moveTo(px, py) else fullPath.lineTo(px, py)
            }
            drawPath(
                path = fullPath,
                color = PrimaryPurple,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 3. Highlighted points/segment inside active linear window
            val windowPts = points.filter { it.photonEnergyEv in min(windowLowEv, windowHighEv)..max(windowLowEv, windowHighEv) }
            if (windowPts.size >= 2) {
                val segPath = Path()
                windowPts.forEachIndexed { idx, pt ->
                    val px = xToPx(pt.photonEnergyEv)
                    val py = yToPx(pt.taucY)
                    if (idx == 0) segPath.moveTo(px, py) else segPath.lineTo(px, py)
                }
                drawPath(
                    path = segPath,
                    color = TaucOrangeAccent,
                    style = Stroke(width = 3.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                val dotStep = max(1, windowPts.size / 14)
                for (k in windowPts.indices step dotStep) {
                    val pt = windowPts[k]
                    drawCircle(
                        color = TaucOrangeAccent,
                        radius = 2.6.dp.toPx(),
                        center = Offset(xToPx(pt.photonEnergyEv), yToPx(pt.taucY))
                    )
                }
            }

            // 4. Crisp dashed extrapolated tangent line to y = 0
            if (fit != null && fit.isValid && fit.bandGapEv != null) {
                val eg = fit.bandGapEv
                val yAtFitLow = fit.slope * fit.eLow + fit.intercept
                val yAtFitHigh = fit.slope * fit.eHigh + fit.intercept
                val topX = fit.eHigh + (fit.eHigh - eg) * 0.14
                val topY = fit.slope * topX + fit.intercept

                drawLine(
                    color = TaucOrangeAccent,
                    start = Offset(xToPx(fit.eLow), yToPx(yAtFitLow)),
                    end = Offset(xToPx(fit.eHigh), yToPx(yAtFitHigh)),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round
                )

                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                drawLine(
                    color = TaucOrangeAccent,
                    start = Offset(xToPx(eg), yToPx(0.0)),
                    end = Offset(xToPx(topX), yToPx(topY)),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = dashEffect,
                    cap = StrokeCap.Round
                )
            }
        }

        // Bold Eg intercept dot & clamped pill label drawn cleanly on top of the X-axis
        if (fit != null && fit.isValid && fit.bandGapEv != null) {
            val eg = fit.bandGapEv
            val egOnScreen = eg in rawMinX..rawMaxX
            val dotX = xToPx(eg).coerceIn(padLeft, padLeft + plotW)
            val dotY = yToPx(0.0)
            if (egOnScreen) {
                drawCircle(
                    color = Color.White,
                    radius = 7.dp.toPx(),
                    center = Offset(dotX, dotY)
                )
                drawCircle(
                    color = TaucOrangeAccent,
                    radius = 5.dp.toPx(),
                    center = Offset(dotX, dotY)
                )
            }

            val labelText = String.format(Locale.US, "Eg = %.2f eV", eg)
            val textW = egLabelPaint.measureText(labelText)
            val pillW = textW + 16.dp.toPx()
            val pillH = 22.dp.toPx()
            val pillCenterX = dotX.coerceIn(padLeft + pillW / 2f + 2.dp.toPx(), padLeft + plotW - pillW / 2f - 2.dp.toPx())
            val pillTopY = (dotY - pillH - 10.dp.toPx()).coerceIn(padTop + 4.dp.toPx(), padTop + plotH - pillH - 2.dp.toPx())

            drawRoundRect(
                color = TaucOrangeAccent,
                topLeft = Offset(pillCenterX - pillW / 2f, pillTopY),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
            )
            drawContext.canvas.nativeCanvas.drawText(
                labelText,
                pillCenterX,
                pillTopY + pillH / 2f + egLabelPaint.textSize * 0.34f,
                egLabelPaint
            )
        }
    }
}

@Composable
private fun TaucResultSummaryCard(
    transitionType: TaucTransitionType,
    fit: TaucLinearFit?,
    onShareReport: () -> Unit
) {
    val isValid = fit != null && fit.isValid && fit.bandGapEv != null && fit.absorptionEdgeNm != null
    val egText = if (isValid) String.format(Locale.US, "%.2f eV", fit!!.bandGapEv) else "—"
    val lambdaText = if (isValid) String.format(Locale.US, "%.1f nm", fit!!.absorptionEdgeNm) else "—"
    val r2Text = if (isValid) String.format(Locale.US, "R² = %.4f", fit!!.rSquared) else "R² = —"
    val quality = fit?.quality ?: TaucFitQuality.REFINE
    val qualityColor = when {
        !isValid -> FitRefineColor
        quality == TaucFitQuality.EXCELLENT -> FitExcellentColor
        quality == TaucFitQuality.GOOD -> FitGoodColor
        else -> FitRefineColor
    }
    val spectralRegion = if (isValid) SpectralRegion.fromWavelengthNm(fit!!.absorptionEdgeNm!!) else null

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isValid) PrimaryPurple.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tauc_result_summary_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Hero Eg + Quality Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "Optical Band Gap (Eg)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = egText,
                        style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.ExtraBold,
                        color = PrimaryPurple,
                        modifier = Modifier.testTag("tauc_eg_readout")
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = qualityColor.copy(alpha = 0.13f),
                        border = BorderStroke(1.dp, qualityColor.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = if (isValid) "${quality.label} · $r2Text" else "Refine Range",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = qualityColor,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("tauc_r2_badge")
                        )
                    }

                    if (spectralRegion != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(spectralRegion.colorArgb).copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(Color(spectralRegion.colorArgb), CircleShape)
                                )
                                Text(
                                    text = "${spectralRegion.label} Region",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(spectralRegion.colorArgb),
                                    modifier = Modifier.testTag("tauc_spectral_region_pill")
                                )
                            }
                        }
                    }
                }
            }

            // Middle Row: Absorption Edge (λg) + Active Transition
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaucMetricPill(
                    label = "λ_edge = 1239.84 / Eg",
                    value = lambdaText,
                    modifier = Modifier.weight(1f)
                )
                TaucMetricPill(
                    label = "Transition",
                    value = transitionType.shortName + " (n=${transitionType.exponentFraction})",
                    modifier = Modifier.weight(1f)
                )
            }

            // Regression Details Strip
            if (fit != null && fit.pointCount >= 2) {
                val sign = if (fit.intercept >= 0.0) "+" else "-"
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BackgroundLight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "Slope m = %.3f   |   Intercept b = %s%.3f",
                                fit.slope,
                                if (fit.intercept < 0.0) "-" else "",
                                abs(fit.intercept)
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = TextDark
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "Linear fit: y = %.3f·hν %s %.3f  (%.2f–%.2f eV, %d pts)",
                                fit.slope,
                                sign,
                                abs(fit.intercept),
                                fit.eLow,
                                fit.eHigh,
                                fit.pointCount
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onShareReport,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("tauc_share_report_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Share Report & CSV",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TaucMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = BackgroundLight,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun UvVisTaucEmptyTab(
    onGoToDigitizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("uvvis_tauc_empty_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PrimaryPurple.copy(alpha = 0.12f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoGraph,
                        contentDescription = null,
                        tint = PrimaryPurple,
                        modifier = Modifier
                            .padding(14.dp)
                            .size(34.dp)
                    )
                }
                Text(
                    text = "Tauc Plot & Optical Band Gap",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPurple,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Trace and calibrate a UV-Vis curve in the Digitizer tab to compute the Tauc plot",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                FilledTonalButton(
                    onClick = onGoToDigitizer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("uvvis_go_to_digitizer_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Timeline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Open UV-Vis Digitizer", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun niceStep(range: Double, targetTicks: Int): Double {
    if (range <= 0.0) return 1.0
    val rough = range / max(targetTicks, 1)
    val mag = 10.0.pow(floor(log10(rough)))
    val normalized = rough / mag
    val nice = when {
        normalized <= 1.2 -> 1.0
        normalized <= 2.5 -> 2.0
        normalized <= 6.0 -> 5.0
        else -> 10.0
    }
    return nice * mag
}

private fun niceCeiling(value: Double): Double {
    if (value <= 0.0) return 1.0
    val mag = 10.0.pow(floor(log10(value)))
    val norm = value / mag
    val step = when {
        norm <= 1.0 -> 1.0
        norm <= 1.5 -> 1.5
        norm <= 2.0 -> 2.0
        norm <= 2.5 -> 2.5
        norm <= 3.0 -> 3.0
        norm <= 4.0 -> 4.0
        norm <= 5.0 -> 5.0
        norm <= 6.0 -> 6.0
        norm <= 8.0 -> 8.0
        else -> 10.0
    }
    return step * mag
}

private fun formatTickY(v: Double): String {
    return when {
        abs(v) < 1e-6 -> "0"
        v >= 100.0 -> String.format(Locale.US, "%.0f", v)
        v >= 10.0 -> String.format(Locale.US, "%.1f", v)
        v >= 1.0 -> String.format(Locale.US, "%.1f", v)
        else -> String.format(Locale.US, "%.2f", v)
    }
}
