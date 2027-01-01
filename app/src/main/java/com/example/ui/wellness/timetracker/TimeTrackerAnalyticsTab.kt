package com.example.ui.wellness.timetracker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.wellness.timetracker.analytics.DailyProductivityBucket
import com.example.ui.wellness.timetracker.analytics.FocusEfficiencySummary
import com.example.ui.wellness.timetracker.analytics.ForecastStatus
import com.example.ui.wellness.timetracker.analytics.ProjectDistributionItem
import com.example.ui.wellness.timetracker.analytics.ProjectForecast
import com.example.ui.wellness.timetracker.analytics.TimeTrackerAnalytics
import com.example.ui.wellness.timetracker.analytics.WastedReasonBreakdown
import java.util.Locale

private enum class ChartRange(val label: String) {
    DAILY_7("7d"),
    WEEKLY_14("14d"),
    MONTHLY_30("30d")
}

@Composable
internal fun TimeTrackerAnalyticsTab(
    uiState: TimeTrackerUiState
) {
    var chartRange by remember { mutableStateOf(ChartRange.DAILY_7) }
    val buckets = when (chartRange) {
        ChartRange.DAILY_7 -> uiState.dailyBuckets7Days
        ChartRange.WEEKLY_14 -> uiState.dailyBuckets14Days
        ChartRange.MONTHLY_30 -> uiState.dailyBuckets30Days
    }
    val efficiency = when (chartRange) {
        ChartRange.DAILY_7 -> uiState.weeklyEfficiency
        ChartRange.WEEKLY_14 -> uiState.efficiency14Days
        ChartRange.MONTHLY_30 -> uiState.efficiency30Days
    }
    val projectDist = when (chartRange) {
        ChartRange.DAILY_7 -> uiState.projectDistribution7Days
        ChartRange.WEEKLY_14 -> uiState.projectDistribution14Days
        ChartRange.MONTHLY_30 -> uiState.projectDistribution30Days
    }
    val wastedReasons = when (chartRange) {
        ChartRange.DAILY_7 -> uiState.wastedReasonBreakdown7Days
        ChartRange.WEEKLY_14 -> uiState.wastedReasonBreakdown14Days
        ChartRange.MONTHLY_30 -> uiState.wastedReasonBreakdown30Days
    }
    val rangeTitle = when (chartRange) {
        ChartRange.DAILY_7 -> "7-Day Focus Efficiency"
        ChartRange.WEEKLY_14 -> "14-Day Focus Efficiency"
        ChartRange.MONTHLY_30 -> "30-Day Focus Efficiency"
    }
    val rangeLabelLong = when (chartRange) {
        ChartRange.DAILY_7 -> "7 Days"
        ChartRange.WEEKLY_14 -> "14 Days"
        ChartRange.MONTHLY_30 -> "30 Days"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("time_tracker_analytics_tab_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Focus vs Wasted Efficiency Card (Canvas Arc Gauge)
        item {
            FocusEfficiencyCard(
                efficiency = efficiency,
                rangeTitle = rangeTitle,
                velocityHoursPerDay = uiState.overallVelocityHoursPerDay,
                wastedReasons = wastedReasons
            )
        }

        // 2. Daily & Weekly Productive Hours Bar Chart (7 / 14 / 30 Days)
        item {
            ProductiveHoursBarChartCard(
                buckets = buckets,
                selectedRange = chartRange,
                onSelectRange = { chartRange = it }
            )
        }

        // 3. Time by Project / Category Card
        item {
            TimeByProjectCard(
                items = projectDist,
                rangeLabel = rangeLabelLong
            )
        }

        // 4. Where Did Time Go? (Distraction Root-Cause Analysis)
        item {
            DistractionBreakdownCard(
                reasons = wastedReasons,
                rangeLabel = rangeLabelLong
            )
        }

        // 5. Project Completion Forecast Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Project Completion Forecasts",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${String.format(Locale.US, "%.1f", uiState.overallVelocityHoursPerDay)}h/day pace",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = TimeTrackerPalette.PurplePrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (uiState.projectForecasts.isEmpty()) {
            item {
                EmptyTimeTrackerCard(
                    title = "No project forecasts yet",
                    subtitle = "Create a project with target hours and an optional deadline to see completion predictions."
                )
            }
        } else {
            items(uiState.projectForecasts, key = { "forecast_${it.projectId}" }) { forecast ->
                ProjectForecastCard(forecast = forecast)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusEfficiencyCard(
    efficiency: FocusEfficiencySummary,
    rangeTitle: String,
    velocityHoursPerDay: Double,
    wastedReasons: List<WastedReasonBreakdown>
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("focus_efficiency_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Native Compose Canvas Arc Gauge
                Box(
                    modifier = Modifier.size(92.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = TimeTrackerPalette.Rose.copy(alpha = 0.22f)
                    val idleTrackColor = MaterialTheme.colorScheme.surfaceVariant
                    val sweepPct = (efficiency.efficiencyPercent / 100f).coerceIn(0f, 1f)
                    val arcColor = when {
                        !efficiency.hasData -> TimeTrackerPalette.HeroMuted
                        efficiency.efficiencyPercent >= 80f -> TimeTrackerPalette.Emerald
                        efficiency.efficiencyPercent >= 55f -> TimeTrackerPalette.Amber
                        else -> TimeTrackerPalette.Rose
                    }

                    Canvas(modifier = Modifier.size(92.dp)) {
                        val strokeWidth = 10.dp.toPx()
                        val pad = strokeWidth / 2f
                        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                        drawArc(
                            color = if (efficiency.hasData) trackColor else idleTrackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(pad, pad),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        if (efficiency.hasData && sweepPct > 0f) {
                            drawArc(
                                color = arcColor,
                                startAngle = -90f,
                                sweepAngle = 360f * sweepPct,
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (efficiency.hasData) "${efficiency.efficiencyPercent.toInt()}%" else "—",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Black,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Focus",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = rangeTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    MetricRow(
                        label = "Productive",
                        value = formatCompactDuration(efficiency.productiveSeconds),
                        dotColor = TimeTrackerPalette.Emerald
                    )
                    MetricRow(
                        label = "Wasted / Idle",
                        value = formatCompactDuration(efficiency.wastedSeconds),
                        dotColor = TimeTrackerPalette.Rose
                    )
                    MetricRow(
                        label = "7d Velocity",
                        value = "${String.format(Locale.US, "%.2f", velocityHoursPerDay)} h/day",
                        dotColor = TimeTrackerPalette.PurplePrimary
                    )
                }
            }

            // Focus vs Wasted Stacked Progress Bar
            if (efficiency.hasData) {
                val prodFraction = (efficiency.productiveSeconds.toFloat() / efficiency.totalSeconds.toFloat()).coerceIn(0f, 1f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                ) {
                    drawRect(color = TimeTrackerPalette.Rose.copy(alpha = 0.7f), size = size)
                    drawRect(color = TimeTrackerPalette.Emerald, size = Size(size.width * prodFraction, size.height))
                }
            }

            if (wastedReasons.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    wastedReasons.take(4).forEach { reason ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = TimeTrackerPalette.Rose.copy(alpha = 0.10f)
                        ) {
                            Text(
                                text = "${reason.reason} • ${formatCompactDuration(reason.wastedSeconds)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = TimeTrackerPalette.Rose,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String, dotColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ProductiveHoursBarChartCard(
    buckets: List<DailyProductivityBucket>,
    selectedRange: ChartRange,
    onSelectRange: (ChartRange) -> Unit
) {
    val maxHours = remember(buckets) {
        val peak = buckets.maxOfOrNull { it.productiveHours + it.wastedHours } ?: 0f
        peak.coerceAtLeast(1f) * 1.15f
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("productive_hours_chart_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Productive Hours",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Peak ${String.format(Locale.US, "%.1f", maxHours / 1.15f)}h / day",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        ChartRange.entries.forEach { range ->
                            val selected = selectedRange == range
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) TimeTrackerPalette.PurplePrimary else Color.Transparent)
                                    .clickable(role = Role.Tab) { onSelectRange(range) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("chart_range_${range.name}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = range.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (buckets.isEmpty()) {
                Text(
                    text = "Log sessions to plot your daily study and lab trends.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                val emptyBarColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    for (lineIdx in 0..2) {
                        val y = size.height * (lineIdx / 2f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }

                    val count = buckets.size
                    val slotWidth = size.width / count.toFloat()
                    val barWidth = (slotWidth * 0.56f).coerceIn(4.dp.toPx(), 28.dp.toPx())

                    buckets.forEachIndexed { index, bucket ->
                        val left = index * slotWidth + (slotWidth - barWidth) / 2f
                        val prodH = (bucket.productiveHours / maxHours).coerceIn(0f, 1f) * size.height
                        val wastedH = (bucket.wastedHours / maxHours).coerceIn(0f, 1f) * size.height

                        // Subtle background slot bar
                        drawRoundRect(
                            color = emptyBarColor,
                            topLeft = Offset(left, 0f),
                            size = Size(barWidth, size.height),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )

                        if (prodH > 0f) {
                            drawRoundRect(
                                color = TimeTrackerPalette.Emerald,
                                topLeft = Offset(left, size.height - prodH),
                                size = Size(barWidth, prodH),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }

                        if (wastedH > 0f) {
                            val wastedTop = (size.height - prodH - wastedH).coerceAtLeast(0f)
                            drawRoundRect(
                                color = TimeTrackerPalette.Rose.copy(alpha = 0.85f),
                                topLeft = Offset(left, wastedTop),
                                size = Size(barWidth, wastedH.coerceAtMost(size.height - prodH)),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        }
                    }
                }

                // Day labels row
                Row(modifier = Modifier.fillMaxWidth()) {
                    buckets.forEachIndexed { index, bucket ->
                        val showLabel = when {
                            buckets.size <= 7 -> true
                            buckets.size <= 14 -> index % 2 == 1 || index == buckets.lastIndex
                            else -> index % 6 == 0 || index == buckets.lastIndex
                        }
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (showLabel) {
                                Text(
                                    text = bucket.dayLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Legend
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendChip("Productive", TimeTrackerPalette.Emerald)
                LegendChip("Wasted / Idle", TimeTrackerPalette.Rose)
            }
        }
    }
}

@Composable
private fun LegendChip(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ProjectForecastCard(forecast: ProjectForecast) {
    val accent = parseProjectColor(forecast.colorHex)
    val progress = if (forecast.targetHours > 0f) {
        (forecast.completedHours.toFloat() / forecast.targetHours).coerceIn(0f, 1f)
    } else 0f

    val (badgeText, badgeBg, badgeFg) = when (forecast.status) {
        ForecastStatus.COMPLETED -> Triple("Completed", TimeTrackerPalette.Emerald.copy(alpha = 0.14f), TimeTrackerPalette.EmeraldDeep)
        ForecastStatus.ON_TRACK -> Triple("On Track", TimeTrackerPalette.Emerald.copy(alpha = 0.14f), TimeTrackerPalette.EmeraldDeep)
        ForecastStatus.BEHIND -> Triple("Behind", TimeTrackerPalette.Rose.copy(alpha = 0.14f), TimeTrackerPalette.Rose)
        ForecastStatus.NO_DEADLINE -> Triple("No Deadline", TimeTrackerPalette.PurpleSoftBg, TimeTrackerPalette.PurplePrimary)
        ForecastStatus.INSUFFICIENT_DATA -> Triple("Collecting data", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("forecast_card_${forecast.projectId}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = forecast.projectTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                color = accent,
                trackColor = accent.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${String.format(Locale.US, "%.1f", forecast.completedHours)}h / ${String.format(Locale.US, "%.1f", forecast.targetHours)}h",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${String.format(Locale.US, "%.2f", forecast.velocityHoursPerDay)} hrs/day",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (forecast.requiredHoursPerDay > 0.0 && !forecast.isCompleted) {
                Text(
                    text = "Target pace: ${TimeTrackerAnalytics.formatPace(forecast.requiredHoursPerDay)}/day" +
                        (forecast.deadlineMillis?.let { " • Due ${formatShortDate(it)}" } ?: ""),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = TimeTrackerPalette.PurplePrimary
                )
            }

            when {
                forecast.isBeyondFiveYears -> {
                    Text(
                        text = "Predicted finish: > 5 years at current pace",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                forecast.estimatedCompletionDateMillis != null && forecast.status != ForecastStatus.INSUFFICIENT_DATA -> {
                    Text(
                        text = "Predicted finish: ${formatShortDate(forecast.estimatedCompletionDateMillis)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Text(
                text = forecast.statusMessage,
                style = MaterialTheme.typography.labelSmall,
                color = if (forecast.status == ForecastStatus.BEHIND) TimeTrackerPalette.Rose else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TimeByProjectCard(
    items: List<ProjectDistributionItem>,
    rangeLabel: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("time_by_project_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Time by Project / Category",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = rangeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TimeTrackerPalette.PurplePrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (items.isEmpty()) {
                Text(
                    text = "No focused hours logged in the last $rangeLabel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                items.forEach { item ->
                    val accent = parseProjectColor(item.colorHex)
                    val fraction = (item.sharePercent / 100f).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = item.projectTitle,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Text(
                                    text = "• ${item.category}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${String.format(Locale.US, "%.1f", item.productiveHours)}h (${item.sharePercent.toInt()}%)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        LinearProgressIndicator(
                            progress = { fraction },
                            color = accent,
                            trackColor = accent.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DistractionBreakdownCard(
    reasons: List<WastedReasonBreakdown>,
    rangeLabel: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("distraction_breakdown_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Where Did Time Go?",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = rangeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TimeTrackerPalette.Rose,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (reasons.isEmpty()) {
                Text(
                    text = "No distractions or idle blocks logged in the last $rangeLabel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                reasons.forEach { reason ->
                    val fraction = (reason.sharePercent / 100f).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${reason.reason} (${reason.occurrenceCount})",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${formatCompactDuration(reason.wastedSeconds)} (${reason.sharePercent.toInt()}%)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = TimeTrackerPalette.Rose
                            )
                        }
                        LinearProgressIndicator(
                            progress = { fraction },
                            color = TimeTrackerPalette.Rose,
                            trackColor = TimeTrackerPalette.Rose.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }
    }
}
