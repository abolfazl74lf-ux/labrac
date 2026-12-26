package com.example.ui.calculators.physical.kinetics

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Accessible, distinct 4-color palette for simultaneous curve and residual overlays.
 */
internal val OverlayCurvePalette: List<Color> = listOf(
    PrimaryPurple,        // Slot 0: Purple
    ScienceTeal,          // Slot 1: Teal
    Color(0xFFEA580C),    // Slot 2: Orange
    Color(0xFFDB2777)     // Slot 3: Magenta
)

/**
 * Interactive Tab 2 ("Fit & AIC") of the Kinetics Model Fitter.
 * Displays the Best-Fit Winner Banner, sort controls, interactive multi-model Canvas chart
 * (with Fitted Curves & Residuals toggle), and ranked cards for all 12 kinetic models.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KineticFitComparisonTab(
    experiment: KineticExperiment,
    fitResult: KineticFitSuiteResult?,
    isFitting: Boolean,
    sortMetric: KineticSortMetric,
    chartMode: KineticChartMode,
    overlayModels: List<KineticModelType>,
    onRefitAll: () -> Unit,
    onSelectSortMetric: (KineticSortMetric) -> Unit,
    onSelectChartMode: (KineticChartMode) -> Unit,
    onToggleOverlayModel: (KineticModelType) -> Unit,
    onInspectModel: (KineticModelType) -> Unit,
    onBackToData: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = isFitting) {
            LinearProgressIndicator(
                color = PrimaryPurple,
                trackColor = PrimaryPurple.copy(alpha = 0.15f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("kinetic_fit_loading_bar")
            )
        }

        when {
            fitResult == null && isFitting -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoGraph,
                            contentDescription = null,
                            tint = PrimaryPurple,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Fitting 12 kinetic models...",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Text(
                            text = "Running raw-scale nonlinear least squares with multi-start restarts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            fitResult is KineticFitSuiteResult.InsufficientData -> {
                InsufficientDataFitCard(
                    result = fitResult,
                    onBackToData = onBackToData,
                    onRetry = onRefitAll
                )
            }

            fitResult is KineticFitSuiteResult.Success -> {
                val sortedModels = remember(fitResult, sortMetric) {
                    when (sortMetric) {
                        KineticSortMetric.AICC -> fitResult.modelsRankedByAicc.sortedBy { it.aicc }
                        KineticSortMetric.AIC -> fitResult.modelsRankedByAicc.sortedBy { it.aic }
                        KineticSortMetric.R_SQUARED -> fitResult.modelsRankedByAicc.sortedByDescending { it.rSquared }
                        KineticSortMetric.RMSE -> fitResult.modelsRankedByAicc.sortedBy { it.rmse }
                    }
                }
                val aiccWinner = fitResult.bestModel
                val overlayColorMap = remember(overlayModels) {
                    overlayModels.mapIndexed { idx, modelType ->
                        modelType to OverlayCurvePalette[idx % OverlayCurvePalette.size]
                    }.toMap()
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("kinetic_fit_results_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Action header row
                    item(key = "header_actions") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 760.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${fitResult.modelsRankedByAicc.size} Models Fitted",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )
                                Text(
                                    text = "${fitResult.rawTimes.size} pts · ${experiment.mode.badgeLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = onRefitAll,
                                enabled = !isFitting,
                                modifier = Modifier.testTag("kinetic_refit_all_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Re-Fit All 12")
                            }
                        }
                    }

                    // Warnings if data is nearly flat
                    if (fitResult.warnings.isNotEmpty()) {
                        item(key = "warnings") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFEF3C7),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 760.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = Color(0xFFB45309),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = fitResult.warnings.first(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF92400E)
                                    )
                                }
                            }
                        }
                    }

                    // Best-Fit Winner Banner
                    if (aiccWinner != null) {
                        item(key = "winner_banner") {
                            BestFitWinnerBanner(
                                winner = aiccWinner,
                                onInspectHalfLife = { onInspectModel(aiccWinner.modelType) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 760.dp)
                            )
                        }
                    }

                    // Interactive Multi-Model Overlay / Residuals Chart
                    item(key = "overlay_chart") {
                        KineticOverlayChartCard(
                            fitResult = fitResult,
                            chartMode = chartMode,
                            overlayModels = overlayModels,
                            overlayColorMap = overlayColorMap,
                            onSelectChartMode = onSelectChartMode,
                            onToggleLegendModel = onToggleOverlayModel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 760.dp)
                        )
                    }

                    // Sort By chips
                    item(key = "sort_chips") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 760.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Sort Models By",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                KineticSortMetric.entries.forEach { metric ->
                                    FilterChip(
                                        selected = sortMetric == metric,
                                        onClick = { onSelectSortMetric(metric) },
                                        label = {
                                            Text(
                                                text = metric.label,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        },
                                        modifier = Modifier.testTag("kinetic_sort_chip_${metric.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    // Ranked 12-Model Cards
                    itemsIndexed(
                        items = sortedModels,
                        key = { _, fit -> fit.modelType.name }
                    ) { index, modelFit ->
                        val isBestOverall = modelFit.modelType == aiccWinner?.modelType
                        val overlayColor = overlayColorMap[modelFit.modelType]
                        RankedKineticModelCard(
                            rank = index + 1,
                            isBestOverall = isBestOverall,
                            modelFit = modelFit,
                            timeUnit = fitResult.timeUnit,
                            overlayColor = overlayColor,
                            onToggleOverlay = { onToggleOverlayModel(modelFit.modelType) },
                            onInspectModel = { onInspectModel(modelFit.modelType) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 760.dp)
                        )
                    }

                    item(key = "bottom_spacer") {
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }

            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        onClick = onRefitAll,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                    ) {
                        Text("Run 12-Model Fit")
                    }
                }
            }
        }
    }
}

@Composable
private fun BestFitWinnerBanner(
    winner: KineticModelFitResult,
    onInspectHalfLife: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFECFDF5)),
        border = BorderStroke(1.5.dp, ScienceEmerald.copy(alpha = 0.5f)),
        modifier = modifier.testTag("kinetic_winner_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = ScienceEmerald,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "#1 Best Model: ${winner.modelType.displayName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF065F46),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "R² = ${String.format(Locale.US, "%.4f", winner.rSquared)}" +
                    " · AICc = ${String.format(Locale.US, "%.2f", winner.aicc)}" +
                    " · Weight ${String.format(Locale.US, "%.0f", winner.akaikeWeightPercent)}%",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF047857)
            )
            Button(
                onClick = onInspectHalfLife,
                colors = ButtonDefaults.buttonColors(containerColor = ScienceEmerald),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("kinetic_winner_inspect_button")
            ) {
                Text("Inspect Half-Life", fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KineticOverlayChartCard(
    fitResult: KineticFitSuiteResult.Success,
    chartMode: KineticChartMode,
    overlayModels: List<KineticModelType>,
    overlayColorMap: Map<KineticModelType, Color>,
    onSelectChartMode: (KineticChartMode) -> Unit,
    onToggleLegendModel: (KineticModelType) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFits = remember(fitResult, overlayModels) {
        overlayModels.mapNotNull { type ->
            fitResult.modelsRankedByAicc.find { it.modelType == type }
        }
    }

    val yAxisTitle = when (chartMode) {
        KineticChartMode.FITTED_CURVES -> when (fitResult.mode) {
            KineticDataMode.DECAY -> "Concentration / Abs (${fitResult.yUnit.label})"
            KineticDataMode.UPTAKE -> "Uptake q(t) (${fitResult.yUnit.label})"
            KineticDataMode.FRACTION -> "Fraction α(t) (${fitResult.yUnit.label})"
        }
        KineticChartMode.RESIDUALS -> "Residual y − ŷ (${fitResult.yUnit.label})"
    }
    val xAxisTitle = "Time (${fitResult.timeUnit.label})"

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.testTag("kinetic_overlay_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Toggle Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (chartMode == KineticChartMode.FITTED_CURVES) {
                        "Multi-Model Overlay"
                    } else {
                        "Residuals Scatter"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KineticChartMode.entries.forEach { mode ->
                        FilterChip(
                            selected = chartMode == mode,
                            onClick = { onSelectChartMode(mode) },
                            label = {
                                Text(
                                    text = mode.label,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.testTag("kinetic_chart_mode_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // Y-axis header caption for clarity
            Text(
                text = yAxisTitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )

            // High-contrast scientific Canvas
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(235.dp)
                    .testTag("kinetic_fit_canvas")
            ) {
                val padLeft = 52.dp.toPx()
                val padRight = 14.dp.toPx()
                val padTop = 10.dp.toPx()
                val padBottom = 30.dp.toPx()
                val plotW = max(1f, size.width - padLeft - padRight)
                val plotH = max(1f, size.height - padTop - padBottom)

                val times = fitResult.rawTimes
                val rawYs = fitResult.rawValues
                val tMin = times.minOrNull() ?: 0.0
                val tMax = times.maxOrNull() ?: 1.0
                val tSpan = max(tMax - tMin, 1e-9)

                val (yMin, yMax) = if (chartMode == KineticChartMode.FITTED_CURVES) {
                    var lo = rawYs.minOrNull() ?: 0.0
                    var hi = rawYs.maxOrNull() ?: 1.0
                    activeFits.forEach { fit ->
                        fit.curvePoints.forEach { pt ->
                            if (pt.y.isFinite()) {
                                lo = min(lo, pt.y)
                                hi = max(hi, pt.y)
                            }
                        }
                    }
                    val pad = max((hi - lo) * 0.08, 1e-6)
                    val finalLo = if (lo >= 0.0 && lo - pad < 0.0) 0.0 else lo - pad
                    finalLo to (hi + pad)
                } else {
                    var maxAbs = 0.0
                    activeFits.forEach { fit ->
                        fit.residuals.forEach { r ->
                            if (r.isFinite()) maxAbs = max(maxAbs, abs(r))
                        }
                    }
                    if (maxAbs < 1e-9) maxAbs = 0.05
                    val bound = maxAbs * 1.18
                    -bound to bound
                }
                val ySpan = max(yMax - yMin, 1e-9)

                fun mapX(t: Double): Float = padLeft + (((t - tMin) / tSpan) * plotW).toFloat()
                fun mapY(y: Double): Float = padTop + plotH - (((y - yMin) / ySpan) * plotH).toFloat()

                val gridColor = Color(0xFFE2E8F0)
                val axisColor = Color(0xFF64748B)
                val textPaint = Paint().apply {
                    isAntiAlias = true
                    color = android.graphics.Color.parseColor("#475569")
                    textSize = 10.sp.toPx()
                    typeface = Typeface.DEFAULT
                }

                // Gridlines + Y-axis numeric ticks
                val yTicks = 4
                for (i in 0..yTicks) {
                    val frac = i / yTicks.toDouble()
                    val yVal = yMin + frac * ySpan
                    val py = mapY(yVal)
                    drawLine(
                        color = gridColor,
                        start = Offset(padLeft, py),
                        end = Offset(padLeft + plotW, py),
                        strokeWidth = 1.dp.toPx()
                    )
                    val label = formatAxisTick(yVal)
                    textPaint.textAlign = Paint.Align.RIGHT
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        padLeft - 6.dp.toPx(),
                        py + 3.5.dp.toPx(),
                        textPaint
                    )
                }

                // Vertical gridlines + X-axis numeric ticks
                val xTicks = 4
                for (i in 0..xTicks) {
                    val frac = i / xTicks.toDouble()
                    val tVal = tMin + frac * tSpan
                    val px = mapX(tVal)
                    drawLine(
                        color = gridColor,
                        start = Offset(px, padTop),
                        end = Offset(px, padTop + plotH),
                        strokeWidth = 1.dp.toPx()
                    )
                    val label = formatAxisTick(tVal)
                    textPaint.textAlign = Paint.Align.CENTER
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        px,
                        padTop + plotH + 16.dp.toPx(),
                        textPaint
                    )
                }

                // Axes border lines
                drawLine(
                    color = axisColor,
                    start = Offset(padLeft, padTop),
                    end = Offset(padLeft, padTop + plotH),
                    strokeWidth = 1.2.dp.toPx()
                )
                drawLine(
                    color = axisColor,
                    start = Offset(padLeft, padTop + plotH),
                    end = Offset(padLeft + plotW, padTop + plotH),
                    strokeWidth = 1.2.dp.toPx()
                )

                if (chartMode == KineticChartMode.FITTED_CURVES) {
                    // Overlay fitted curves
                    activeFits.forEach { fit ->
                        val curveColor = overlayColorMap[fit.modelType] ?: PrimaryPurple
                        val path = Path()
                        fit.curvePoints.forEachIndexed { idx, pt ->
                            val px = mapX(pt.t)
                            val py = mapY(pt.y).coerceIn(padTop - 2f, padTop + plotH + 2f)
                            if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        drawPath(
                            path = path,
                            color = curveColor,
                            style = Stroke(
                                width = 2.4.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    // Raw experimental data points on top as crisp dark circles with white halo
                    for (i in times.indices) {
                        val cx = mapX(times[i])
                        val cy = mapY(rawYs[i])
                        drawCircle(
                            color = Color.White,
                            radius = 5.2.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = Color(0xFF0F172A),
                            radius = 3.7.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }
                } else {
                    // Residuals view: zero reference line
                    val zeroY = mapY(0.0)
                    drawLine(
                        color = Color(0xFF0F172A),
                        start = Offset(padLeft, zeroY),
                        end = Offset(padLeft + plotW, zeroY),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )

                    // Residual scatter points for checked models
                    activeFits.forEachIndexed { seriesIdx, fit ->
                        val dotColor = overlayColorMap[fit.modelType] ?: PrimaryPurple
                        val jitter = (seriesIdx - (activeFits.size - 1) / 2f) * 2.dp.toPx()
                        fit.residuals.forEachIndexed { i, res ->
                            if (i < times.size && res.isFinite()) {
                                val cx = (mapX(times[i]) + jitter).coerceIn(padLeft, padLeft + plotW)
                                val cy = mapY(res).coerceIn(padTop, padTop + plotH)
                                drawLine(
                                    color = dotColor.copy(alpha = 0.3f),
                                    start = Offset(cx, zeroY),
                                    end = Offset(cx, cy),
                                    strokeWidth = 1.dp.toPx()
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 4.6.dp.toPx(),
                                    center = Offset(cx, cy)
                                )
                                drawCircle(
                                    color = dotColor,
                                    radius = 3.4.dp.toPx(),
                                    center = Offset(cx, cy)
                                )
                            }
                        }
                    }
                }
            }

            // X-axis title
            Text(
                text = xAxisTitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            // Compact color-coded legend strip
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (chartMode == KineticChartMode.FITTED_CURVES) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0F172A))
                        )
                        Text(
                            text = "Experimental",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextDark,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (activeFits.isEmpty()) {
                    Text(
                        text = "Tap the eye icon on up to 4 model cards below to overlay curves.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    activeFits.forEach { fit ->
                        val color = overlayColorMap[fit.modelType] ?: PrimaryPurple
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = color.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onToggleLegendModel(fit.modelType) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Text(
                                    text = fit.modelType.shortName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = color,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RankedKineticModelCard(
    rank: Int,
    isBestOverall: Boolean,
    modelFit: KineticModelFitResult,
    timeUnit: KineticTimeUnit,
    overlayColor: Color?,
    onToggleOverlay: () -> Unit,
    onInspectModel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val evidence = classifyAkaikeEvidence(modelFit.deltaAicc)
    val (evidenceBg, evidenceFg) = when (evidence) {
        AkaikeEvidence.BEST -> Color(0xFFDCFCE7) to ScienceEmerald
        AkaikeEvidence.STRONG -> Color(0xFFCCFBF1) to ScienceTeal
        AkaikeEvidence.MODERATE -> Color(0xFFFEF3C7) to Color(0xFFB45309)
        AkaikeEvidence.WEAK -> Color(0xFFF1F5F9) to Color(0xFF475569)
    }
    val rankBg = if (rank == 1) ScienceEmerald else if (isBestOverall) PrimaryPurple else Color(0xFFE2E8F0)
    val rankFg = if (rank == 1 || isBestOverall) Color.White else TextDark
    val isPlotted = overlayColor != null

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = when {
            isPlotted -> BorderStroke(1.5.dp, overlayColor!!.copy(alpha = 0.7f))
            isBestOverall -> BorderStroke(1.2.dp, ScienceEmerald.copy(alpha = 0.55f))
            else -> null
        },
        elevation = CardDefaults.cardElevation(defaultElevation = if (isBestOverall) 3.dp else 1.dp),
        modifier = modifier
            .clickable { onInspectModel() }
            .testTag("kinetic_model_card_${modelFit.modelType.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: Rank Badge, Name + Category, Plot Toggle, Constants ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = rankBg
                ) {
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = rankFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = modelFit.modelType.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = BackgroundLight
                        ) {
                            Text(
                                text = modelFit.modelType.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = evidenceBg
                        ) {
                            Text(
                                text = "${evidence.label} · w=${String.format(Locale.US, "%.0f", modelFit.akaikeWeightPercent)}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = evidenceFg,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onToggleOverlay,
                    modifier = Modifier.testTag("kinetic_toggle_plot_${modelFit.modelType.name.lowercase()}")
                ) {
                    Icon(
                        imageVector = if (isPlotted) Icons.Default.Visibility else Icons.Outlined.VisibilityOff,
                        contentDescription = if (isPlotted) "Hide curve from chart" else "Plot curve on chart",
                        tint = overlayColor ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // 4-Stat Compact Metrics Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricStatBox(
                    label = "R²",
                    value = String.format(Locale.US, "%.4f", modelFit.rSquared),
                    subValue = "Adj ${String.format(Locale.US, "%.3f", modelFit.rSquaredAdjusted)}",
                    modifier = Modifier.weight(1f)
                )
                MetricStatBox(
                    label = "AICc",
                    value = String.format(Locale.US, "%.1f", modelFit.aicc),
                    subValue = "AIC ${String.format(Locale.US, "%.1f", modelFit.aic)}",
                    modifier = Modifier.weight(1f)
                )
                MetricStatBox(
                    label = "ΔAICc",
                    value = if (modelFit.deltaAicc <= 1e-6) "0.0" else "+${String.format(Locale.US, "%.1f", modelFit.deltaAicc)}",
                    subValue = evidence.label,
                    valueColor = evidenceFg,
                    modifier = Modifier.weight(1f)
                )
                MetricStatBox(
                    label = "t½",
                    value = modelFit.halfLife?.let { "${formatKineticValue(it)} ${timeUnit.label}" } ?: "—",
                    subValue = "RMSE ${formatKineticValue(modelFit.rmse)}",
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Primary Rate Constant Preview + Constants ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildPrimaryConstantsPreview(modelFit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Constants",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = PrimaryPurple,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricStatBox(
    label: String,
    value: String,
    subValue: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TextDark
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = BackgroundLight,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InsufficientDataFitCard(
    result: KineticFitSuiteResult.InsufficientData,
    onBackToData: () -> Unit,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(top = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = Color(0xFFB45309),
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "More Data Points Needed",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Text(
                    text = "${result.message} (Currently ${result.validPoints} valid points.)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onBackToData,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                    ) {
                        Text("Back to Data Tab")
                    }
                    OutlinedButton(onClick = onRetry) {
                        Text("Retry")
                    }
                }
            }
        }
    }
}

private fun buildPrimaryConstantsPreview(fit: KineticModelFitResult): String {
    return fit.parameters.joinToString(" · ") { p ->
        val unitPart = if (p.unit == "—") "" else " ${p.unit}"
        "${p.symbol} = ${formatKineticValue(p.value)}$unitPart"
    }
}

private fun formatAxisTick(value: Double): String {
    if (!value.isFinite()) return ""
    val a = abs(value)
    return when {
        a == 0.0 -> "0"
        a >= 1000.0 || a < 0.01 -> String.format(Locale.US, "%.1e", value)
        a >= 100.0 -> String.format(Locale.US, "%.0f", value)
        a >= 10.0 -> String.format(Locale.US, "%.1f", value)
        else -> String.format(Locale.US, "%.2f", value)
    }
}
