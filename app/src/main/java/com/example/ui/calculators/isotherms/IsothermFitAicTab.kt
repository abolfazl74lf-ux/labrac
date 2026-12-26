package com.example.ui.calculators.isotherms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScatterPlot
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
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
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

fun IsothermModelType.curveColor(): Color = when (this) {
    IsothermModelType.LANGMUIR -> Color(0xFF6750A4)
    IsothermModelType.FREUNDLICH -> Color(0xFF0284C7)
    IsothermModelType.TEMKIN -> Color(0xFF0D9488)
    IsothermModelType.DUBININ_RADUSHKEVICH -> Color(0xFFD97706)
    IsothermModelType.SIPS -> Color(0xFFDC2626)
    IsothermModelType.REDLICH_PETERSON -> Color(0xFF7C3AED)
    IsothermModelType.TOTH -> Color(0xFF059669)
    IsothermModelType.JOVANOVIC -> Color(0xFFDB2777)
}

@Composable
fun IsothermFitAicTab(
    experiment: IsothermExperiment,
    fitSuite: IsothermFitSuite?,
    isFitting: Boolean,
    sortBy: IsothermFitSortBy,
    plottedModels: Set<IsothermModelType>,
    selectedModelType: IsothermModelType?,
    showResidualsChart: Boolean,
    onReFitAll: () -> Unit,
    onSelectSortBy: (IsothermFitSortBy) -> Unit,
    onTogglePlottedModel: (IsothermModelType) -> Unit,
    onToggleResidualsChart: (Boolean) -> Unit,
    onInspectModel: (IsothermModelType) -> Unit,
    onBackToData: () -> Unit
) {
    val obsPoints = remember(experiment) {
        IsothermMath.computeSortedPoints(experiment).filter { it.ce > 0.0 && it.qe >= 0.0 }
    }
    val sortedResults = remember(fitSuite, sortBy) {
        fitSuite?.let { AdsorptionIsothermEngine.sortResults(it.results, sortBy) }.orEmpty()
    }
    val plottedResults = remember(fitSuite, plottedModels) {
        fitSuite?.results?.filter { it.succeeded && it.model in plottedModels }.orEmpty()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        if (isFitting) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .testTag("isotherm_fit_loading_bar"),
                color = PrimaryPurple,
                trackColor = PrimaryPurple.copy(alpha = 0.14f)
            )
        }

        if (fitSuite == null && isFitting) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ScatterPlot,
                            contentDescription = null,
                            tint = PrimaryPurple,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Fitting 8 Isotherm Models…",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Text(
                            text = "Running multi-start Nelder–Mead NLLS optimization in raw (Ce, qe) space.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            return@Column
        }

        if (fitSuite == null || fitSuite.errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = Color(0xFFD97706),
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "More Equilibrium Points Needed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Text(
                            text = fitSuite?.errorMessage ?: "Enter at least 4 valid equilibrium points with Ce > 0 on the Data tab.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onBackToData,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                            modifier = Modifier.testTag("isotherm_back_to_data_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Back to Data Tab")
                        }
                    }
                }
            }
            return@Column
        }

        val best = fitSuite.bestModel

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Compact summary & Re-Fit All 8 header row
            item(key = "header_strip") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${fitSuite.results.count { it.succeeded }}/8 models converged",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Text(
                            text = "N = ${fitSuite.nPoints} pts · ${experiment.temperatureDisplay()} · ${fitSuite.concUnit.label} → ${fitSuite.capacityUnit.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onReFitAll,
                        enabled = !isFitting,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("isotherm_refit_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = PrimaryPurple,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Re-Fit All 8", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PrimaryPurple)
                    }
                }
            }

            // Best-fit winner banner
            if (best != null) {
                item(key = "winner_banner") {
                    WinnerBannerCard(
                        best = best,
                        capacityUnit = fitSuite.capacityUnit,
                        onInspectParams = { onInspectModel(best.model) }
                    )
                }
            }

            // Missing Mw notice for exact Dubinin-Radushkevich E_DR
            if (!fitSuite.drExactMolarUnits) {
                item(key = "mw_notice") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Adsorbate Mw is blank in mg/L mode. Set Mw on the Data tab for exact Dubinin–Radushkevich E_DR in kJ/mol.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF92400E)
                            )
                        }
                    }
                }
            }

            // Interactive multi-model overlay & residuals chart card
            item(key = "overlay_chart") {
                IsothermOverlayChartCard(
                    observedPoints = obsPoints,
                    plottedResults = plottedResults,
                    concUnit = fitSuite.concUnit,
                    capacityUnit = fitSuite.capacityUnit,
                    showResiduals = showResidualsChart,
                    onToggleResiduals = onToggleResidualsChart
                )
            }

            // Sort-by chips
            item(key = "sort_chips") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Ranked Model Comparison (tap a card to inspect)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(IsothermFitSortBy.entries) { option ->
                            val selected = sortBy == option
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectSortBy(option) },
                                label = {
                                    Text(
                                        text = option.label,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                ),
                                modifier = Modifier.testTag("isotherm_sort_${option.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // 8 ranked model cards
            itemsIndexed(sortedResults, key = { _, res -> res.model.name }) { index, result ->
                RankedModelCard(
                    rank = index + 1,
                    result = result,
                    isPlotted = result.model in plottedModels,
                    isSelected = result.model == selectedModelType,
                    onTogglePlot = { onTogglePlottedModel(result.model) },
                    onClickCard = {
                        if (result.succeeded) onInspectModel(result.model)
                    }
                )
            }

            item(key = "bottom_spacer") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun WinnerBannerCard(
    best: IsothermFitResult,
    capacityUnit: IsothermCapacityUnit,
    onInspectParams: () -> Unit
) {
    val r2Str = if (best.r2.isFinite()) String.format(Locale.US, "%.4f", best.r2) else "—"
    val capStr = best.headlineCapacity?.takeIf { it.isFinite() }?.let {
        "${best.headlineCapacitySymbol ?: "qmax"} = ${AdsorptionIsothermEngine.formatParam(it)} ${capacityUnit.label} · "
    } ?: ""
    val weightStr = String.format(Locale.US, "%.0f%%", best.akaikeWeightPct)

    Card(
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("isotherm_winner_banner")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF4F378B), ScienceTeal)
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = Color(0xFFFDE68A),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "#1 Best Isotherm: ${best.model.displayName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "${capStr}R² = $r2Str · Weight $weightStr",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.94f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = best.model.equationLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onInspectParams,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF4F378B)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("isotherm_inspect_params_cta")
                    ) {
                        Text("Inspect Params & Thermo", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IsothermOverlayChartCard(
    observedPoints: List<ComputedIsothermPoint>,
    plottedResults: List<IsothermFitResult>,
    concUnit: IsothermConcUnit,
    capacityUnit: IsothermCapacityUnit,
    showResiduals: Boolean,
    onToggleResiduals: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showResiduals,
                        onClick = { onToggleResiduals(false) },
                        label = { Text("Isotherm Curves", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            selectedLabelColor = PrimaryPurple
                        ),
                        modifier = Modifier.testTag("isotherm_chart_mode_curves")
                    )
                    FilterChip(
                        selected = showResiduals,
                        onClick = { onToggleResiduals(true) },
                        label = { Text("Residuals", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            selectedLabelColor = PrimaryPurple
                        ),
                        modifier = Modifier.testTag("isotherm_chart_mode_residuals")
                    )
                }
            }

            if (showResiduals) {
                ResidualsCanvas(
                    plottedResults = plottedResults,
                    concUnitLabel = concUnit.label,
                    capUnitLabel = capacityUnit.label,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(248.dp)
                )
            } else {
                IsothermCurvesCanvas(
                    observedPoints = observedPoints,
                    plottedResults = plottedResults,
                    concUnitLabel = concUnit.label,
                    capUnitLabel = capacityUnit.label,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(248.dp)
                )
            }

            // Legend strip
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!showResiduals) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1F2937))
                        )
                        Text("Observed", fontSize = 11.sp, color = TextDark, fontWeight = FontWeight.Medium)
                    }
                }
                plottedResults.forEach { res ->
                    val r2Txt = if (res.r2.isFinite()) String.format(Locale.US, "%.4f", res.r2) else "—"
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(res.model.curveColor())
                        )
                        Text(
                            text = "${res.model.shortName} ($r2Txt)",
                            fontSize = 11.sp,
                            color = TextDark,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IsothermCurvesCanvas(
    observedPoints: List<ComputedIsothermPoint>,
    plottedResults: List<IsothermFitResult>,
    concUnitLabel: String,
    capUnitLabel: String,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tickTextSizePx = with(density) { 10.sp.toPx() }
    val axisTitleSizePx = with(density) { 11.sp.toPx() }

    val xMaxRaw = max(
        observedPoints.maxOfOrNull { it.ce } ?: 1.0,
        plottedResults.flatMap { it.curvePoints }.maxOfOrNull { it.ce } ?: 1.0
    ).coerceAtLeast(1e-6)
    val yMaxRaw = max(
        observedPoints.maxOfOrNull { it.qe } ?: 1.0,
        plottedResults.flatMap { it.curvePoints }.maxOfOrNull { it.qe } ?: 1.0
    ).coerceAtLeast(1e-6)
    val yMinRaw = min(
        0.0,
        plottedResults.flatMap { it.curvePoints }.minOfOrNull { it.qe } ?: 0.0
    )
    val xMax = niceUpper(xMaxRaw)
    val yMax = niceUpper(yMaxRaw * 1.08)
    val yMin = if (yMinRaw < -0.02 * yMax) -niceUpper(abs(yMinRaw) * 1.1) else 0.0

    Canvas(modifier = modifier) {
        val leftPad = 128f
        val rightPad = 24f
        val topPad = 20f
        val bottomPad = 76f
        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(20f)
        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(20f)

        fun mapX(x: Double): Float = (leftPad + (x / xMax).toFloat().coerceIn(0f, 1.05f) * plotW)
        fun mapY(y: Double): Float = (topPad + plotH - ((y - yMin) / (yMax - yMin)).toFloat().coerceIn(-0.02f, 1.05f) * plotH)

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
        val gridColor = Color(0xFFE5E7EB)
        val axisColor = Color(0xFF9CA3AF)

        val tickPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#6B7280")
            textSize = tickTextSizePx
            isAntiAlias = true
        }
        val titlePaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#374151")
            textSize = axisTitleSizePx
            isAntiAlias = true
            isFakeBoldText = true
        }

        // Horizontal gridlines & Y ticks
        val ySteps = 4
        for (i in 0..ySteps) {
            val valY = yMin + (yMax - yMin) * (i.toDouble() / ySteps)
            val py = mapY(valY)
            drawLine(
                color = if (abs(valY) < 1e-9 && yMin < 0) axisColor else gridColor,
                start = Offset(leftPad, py),
                end = Offset(leftPad + plotW, py),
                strokeWidth = if (abs(valY) < 1e-9) 2f else 1.5f,
                pathEffect = if (i == 0) null else dash
            )
            val label = formatAxisTick(valY)
            tickPaint.textAlign = android.graphics.Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(label, leftPad - 12f, py + tickTextSizePx * 0.35f, tickPaint)
        }

        // Vertical gridlines & X ticks
        val xSteps = 4
        for (i in 0..xSteps) {
            val valX = xMax * (i.toDouble() / xSteps)
            val px = mapX(valX)
            drawLine(
                color = gridColor,
                start = Offset(px, topPad),
                end = Offset(px, topPad + plotH),
                strokeWidth = 1.5f,
                pathEffect = if (i == 0) null else dash
            )
            val label = formatAxisTick(valX)
            tickPaint.textAlign = android.graphics.Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText(label, px, topPad + plotH + tickTextSizePx + 10f, tickPaint)
        }

        // Axes border
        drawLine(axisColor, Offset(leftPad, topPad), Offset(leftPad, topPad + plotH), strokeWidth = 2.2f)
        drawLine(axisColor, Offset(leftPad, topPad + plotH), Offset(leftPad + plotW, topPad + plotH), strokeWidth = 2.2f)

        // Fitted model curves
        plottedResults.forEach { res ->
            val pts = res.curvePoints
            if (pts.size >= 2) {
                val path = Path()
                var started = false
                pts.forEach { pt ->
                    val px = mapX(pt.ce)
                    val py = mapY(pt.qe)
                    if (px.isFinite() && py.isFinite()) {
                        if (!started) {
                            path.moveTo(px, py)
                            started = true
                        } else {
                            path.lineTo(px, py)
                        }
                    }
                }
                if (started) {
                    drawPath(
                        path = path,
                        color = res.model.curveColor(),
                        style = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }

        // Observed data points on top
        observedPoints.forEach { pt ->
            val px = mapX(pt.ce)
            val py = mapY(pt.qe)
            drawCircle(color = Color.White, radius = 9.5f, center = Offset(px, py))
            drawCircle(color = Color(0xFF111827), radius = 6.8f, center = Offset(px, py))
        }

        // Axis titles
        titlePaint.textAlign = android.graphics.Paint.Align.CENTER
        drawContext.canvas.nativeCanvas.drawText(
            "Ce ($concUnitLabel)",
            leftPad + plotW / 2f,
            size.height - 8f,
            titlePaint
        )
        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(-90f, 26f, topPad + plotH / 2f)
        drawContext.canvas.nativeCanvas.drawText(
            "qe ($capUnitLabel)",
            26f,
            topPad + plotH / 2f + axisTitleSizePx * 0.35f,
            titlePaint
        )
        drawContext.canvas.nativeCanvas.restore()
    }
}

@Composable
private fun ResidualsCanvas(
    plottedResults: List<IsothermFitResult>,
    concUnitLabel: String,
    capUnitLabel: String,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tickTextSizePx = with(density) { 10.sp.toPx() }
    val axisTitleSizePx = with(density) { 11.sp.toPx() }

    val allRes = plottedResults.flatMap { it.residuals }
    val xMax = niceUpper((allRes.maxOfOrNull { it.ce } ?: 1.0).coerceAtLeast(1e-6))
    val maxAbsRes = (allRes.maxOfOrNull { abs(it.residual) } ?: 1.0).coerceAtLeast(1e-4)
    val yBound = niceUpper(maxAbsRes * 1.2)

    Canvas(modifier = modifier) {
        val leftPad = 128f
        val rightPad = 24f
        val topPad = 20f
        val bottomPad = 76f
        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(20f)
        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(20f)

        fun mapX(x: Double): Float = leftPad + (x / xMax).toFloat().coerceIn(0f, 1.05f) * plotW
        fun mapY(r: Double): Float = topPad + plotH / 2f - (r / yBound).toFloat().coerceIn(-1.05f, 1.05f) * (plotH / 2f)

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
        val gridColor = Color(0xFFE5E7EB)
        val zeroColor = Color(0xFF374151)

        val tickPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#6B7280")
            textSize = tickTextSizePx
            isAntiAlias = true
        }
        val titlePaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#374151")
            textSize = axisTitleSizePx
            isAntiAlias = true
            isFakeBoldText = true
        }

        val yTicks = listOf(-yBound, -yBound / 2.0, 0.0, yBound / 2.0, yBound)
        yTicks.forEach { tick ->
            val py = mapY(tick)
            val isZero = abs(tick) < 1e-12
            drawLine(
                color = if (isZero) zeroColor else gridColor,
                start = Offset(leftPad, py),
                end = Offset(leftPad + plotW, py),
                strokeWidth = if (isZero) 2.5f else 1.5f,
                pathEffect = if (isZero) null else dash
            )
            tickPaint.textAlign = android.graphics.Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(
                formatAxisTick(tick),
                leftPad - 12f,
                py + tickTextSizePx * 0.35f,
                tickPaint
            )
        }

        for (i in 0..4) {
            val vx = xMax * (i / 4.0)
            val px = mapX(vx)
            drawLine(
                color = gridColor,
                start = Offset(px, topPad),
                end = Offset(px, topPad + plotH),
                strokeWidth = 1.5f,
                pathEffect = if (i == 0) null else dash
            )
            tickPaint.textAlign = android.graphics.Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText(
                formatAxisTick(vx),
                px,
                topPad + plotH + tickTextSizePx + 10f,
                tickPaint
            )
        }

        drawLine(Color(0xFF9CA3AF), Offset(leftPad, topPad), Offset(leftPad, topPad + plotH), strokeWidth = 2.2f)
        drawLine(Color(0xFF9CA3AF), Offset(leftPad, topPad + plotH), Offset(leftPad + plotW, topPad + plotH), strokeWidth = 2.2f)

        val zeroY = mapY(0.0)
        val nModels = plottedResults.size.coerceAtLeast(1)
        plottedResults.forEachIndexed { idx, res ->
            val color = res.model.curveColor()
            val xJitter = if (nModels > 1) (idx - (nModels - 1) / 2f) * 5.5f else 0f
            res.residuals.forEach { pt ->
                val px = (mapX(pt.ce) + xJitter).coerceIn(leftPad, leftPad + plotW)
                val py = mapY(pt.residual)
                drawLine(color = color.copy(alpha = 0.55f), start = Offset(px, zeroY), end = Offset(px, py), strokeWidth = 2.4f)
                drawCircle(color = Color.White, radius = 8f, center = Offset(px, py))
                drawCircle(color = color, radius = 5.6f, center = Offset(px, py))
            }
        }

        titlePaint.textAlign = android.graphics.Paint.Align.CENTER
        drawContext.canvas.nativeCanvas.drawText(
            "Ce ($concUnitLabel)",
            leftPad + plotW / 2f,
            size.height - 8f,
            titlePaint
        )
        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(-90f, 26f, topPad + plotH / 2f)
        drawContext.canvas.nativeCanvas.drawText(
            "Residual ($capUnitLabel)",
            26f,
            topPad + plotH / 2f + axisTitleSizePx * 0.35f,
            titlePaint
        )
        drawContext.canvas.nativeCanvas.restore()
    }
}

@Composable
private fun RankedModelCard(
    rank: Int,
    result: IsothermFitResult,
    isPlotted: Boolean,
    isSelected: Boolean,
    onTogglePlot: () -> Unit,
    onClickCard: () -> Unit
) {
    val curveColor = result.model.curveColor()
    val isWinner = rank == 1 && result.succeeded

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = when {
            isSelected -> BorderStroke(1.8.dp, PrimaryPurple)
            isWinner -> BorderStroke(1.4.dp, ScienceEmerald.copy(alpha = 0.65f))
            else -> BorderStroke(1.dp, Color(0xFFE5E7EB))
        },
        elevation = CardDefaults.cardElevation(defaultElevation = if (isWinner || isSelected) 3.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = result.succeeded, onClick = onClickCard)
            .testTag("isotherm_model_card_${result.model.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Rank pill
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isWinner) ScienceEmerald.copy(alpha = 0.16f) else Color(0xFFF3F4F6)
                ) {
                    Text(
                        text = "#$rank",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isWinner) Color(0xFF047857) else TextDark,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = result.model.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = curveColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = result.model.categoryTag,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = curveColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "p = ${result.model.paramCount} · ${result.model.equationLabel}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (result.succeeded) {
                    IconButton(
                        onClick = onTogglePlot,
                        modifier = Modifier.testTag("isotherm_plot_toggle_${result.model.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (isPlotted) curveColor.copy(alpha = 0.14f) else Color(0xFFF3F4F6))
                                .border(1.dp, if (isPlotted) curveColor else Color(0xFFD1D5DB), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlotted) Icons.Default.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = if (isPlotted) "Hide curve" else "Plot curve",
                                tint = if (isPlotted) curveColor else Color(0xFF9CA3AF),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (!result.succeeded) {
                Text(
                    text = result.failureReason ?: "Fit did not converge for this dataset",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFDC2626),
                    modifier = Modifier.padding(end = 8.dp)
                )
            } else {
                // 4 compact stat columns
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatCell(
                        label = "R² / Adj R²",
                        value = formatStat(result.r2, 4),
                        sub = formatStat(result.adjR2, 4),
                        modifier = Modifier.weight(1f)
                    )
                    StatCell(
                        label = "AICc / AIC",
                        value = formatStat(result.aicc, 1),
                        sub = formatStat(result.aic, 1),
                        modifier = Modifier.weight(1f)
                    )
                    DeltaAiccCell(
                        deltaAicc = result.deltaAicc,
                        weightPct = result.akaikeWeightPct,
                        modifier = Modifier.weight(1.1f)
                    )
                    StatCell(
                        label = "RMSE",
                        value = AdsorptionIsothermEngine.formatParam(result.rmse),
                        sub = "χ² ${AdsorptionIsothermEngine.formatParam(result.chiSq)}",
                        modifier = Modifier.weight(0.95f)
                    )
                }

                HorizontalDivider(
                    color = Color(0xFFF3F4F6),
                    modifier = Modifier.padding(end = 8.dp)
                )

                Text(
                    text = result.primaryPreview,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = TextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp)
                )

                result.derivedNote?.let { note ->
                    Text(
                        text = note,
                        fontSize = 11.sp,
                        color = Color(0xFFB45309),
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1)
        Text(sub, fontSize = 10.sp, color = Color(0xFF6B7280), maxLines = 1)
    }
}

@Composable
private fun DeltaAiccCell(
    deltaAicc: Double,
    weightPct: Double,
    modifier: Modifier = Modifier
) {
    val (bg, fg, tag) = when {
        !deltaAicc.isFinite() -> Triple(Color(0xFFF3F4F6), Color(0xFF6B7280), "—")
        deltaAicc <= 2.0 -> Triple(Color(0xFFDCFCE7), Color(0xFF166534), "Best")
        deltaAicc <= 4.0 -> Triple(Color(0xFFCCFBF1), Color(0xFF115E59), "Strong")
        deltaAicc <= 7.0 -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), "Mod.")
        else -> Triple(Color(0xFFFEE2E2), Color(0xFF991B1B), "Weak")
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("ΔAICc", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Surface(shape = RoundedCornerShape(6.dp), color = bg) {
            Text(
                text = if (deltaAicc.isFinite()) "+${formatStat(deltaAicc, 1)} · $tag" else "—",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
        Text(
            text = "w ${String.format(Locale.US, "%.1f%%", weightPct)}",
            fontSize = 10.sp,
            color = Color(0xFF6B7280),
            maxLines = 1
        )
    }
}

private fun formatStat(v: Double, decimals: Int): String =
    if (!v.isFinite()) "—" else String.format(Locale.US, "%.${decimals}f", v)

private fun niceUpper(value: Double): Double {
    val v = value.coerceAtLeast(1e-9)
    val exp = floor(log10(v))
    val base = 10.0.pow(exp)
    val frac = v / base
    val niceFrac = when {
        frac <= 1.0 -> 1.0
        frac <= 1.2 -> 1.2
        frac <= 1.5 -> 1.5
        frac <= 2.0 -> 2.0
        frac <= 2.5 -> 2.5
        frac <= 3.0 -> 3.0
        frac <= 4.0 -> 4.0
        frac <= 5.0 -> 5.0
        frac <= 6.0 -> 6.0
        frac <= 8.0 -> 8.0
        else -> 10.0
    }
    return ceil(v / (niceFrac * base) - 1e-9) * niceFrac * base
}

private fun formatAxisTick(v: Double): String {
    if (!v.isFinite()) return ""
    val a = abs(v)
    return when {
        a == 0.0 -> "0"
        a >= 1000.0 || a < 0.01 -> String.format(Locale.US, "%.1e", v)
        a >= 10.0 -> String.format(Locale.US, "%.0f", v)
        a >= 1.0 -> String.format(Locale.US, "%.1f", v)
        else -> String.format(Locale.US, "%.2f", v)
    }
}
