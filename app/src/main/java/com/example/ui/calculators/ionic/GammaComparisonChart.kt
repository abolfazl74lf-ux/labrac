package com.example.ui.calculators.ionic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark

private val DhllGray = Color(0xFF64748B)
private val MarkerAmber = Color(0xFFD97706)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GammaComparisonChartCard(
    result: IonicCalculationResult,
    selectedChargeAbs: Int,
    onSelectChargeAbs: (Int) -> Unit
) {
    val a0Pm = remember(selectedChargeAbs) {
        IonicCatalog.representativeKiellandPm(selectedChargeAbs)
    }
    var inspectedSqrtI by remember { mutableStateOf<Double?>(null) }
    val xMax = 0.75
    val yMax = 1.1
    val textMeasurer = rememberTextMeasurer()

    val readoutSqrtI = inspectedSqrtI ?: result.sqrtI.coerceIn(0.0, xMax)
    val readoutI = readoutSqrtI * readoutSqrtI
    val readoutDhll = IonicEngine.activityCoefficient(
        ActiveActivityModel.LIMITING_LAW, selectedChargeAbs, a0Pm, readoutI, result.constants
    )
    val readoutExt = IonicEngine.activityCoefficient(
        ActiveActivityModel.EXTENDED_DH, selectedChargeAbs, a0Pm, readoutI, result.constants
    )
    val readoutDavies = IonicEngine.activityCoefficient(
        ActiveActivityModel.DAVIES, selectedChargeAbs, a0Pm, readoutI, result.constants
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gamma_chart_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Model Comparison: γ vs. √I",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark
                    )
                    Text(
                        text = "T = ${IonicEngine.formatNumber(result.constants.tempC, 1)} °C · Ext. D–H uses a₀ = ${a0Pm.toInt()} pm",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(1, 2, 3).forEach { zAbs ->
                    FilterChip(
                        selected = selectedChargeAbs == zAbs,
                        onClick = { onSelectChargeAbs(zAbs) },
                        label = { Text("|z| = $zAbs") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            selectedLabelColor = PrimaryPurple
                        ),
                        modifier = Modifier.testTag("gamma_chart_z_$zAbs")
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val labelPrefix = if (inspectedSqrtI != null) "Inspect" else "Current"
                    Text(
                        text = "$labelPrefix √I = ${IonicEngine.formatNumber(readoutSqrtI, 3)} (I = ${IonicEngine.formatNumber(readoutI, 3)} M)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark
                    )
                    Text(
                        text = "DHLL ${IonicEngine.formatNumber(readoutDhll, 3)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = DhllGray
                    )
                    Text(
                        text = "Ext ${IonicEngine.formatNumber(readoutExt, 3)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ScienceTeal
                    )
                    Text(
                        text = "Davies ${IonicEngine.formatNumber(readoutDavies, 3)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PrimaryPurple
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            val axisLabelStyle = TextStyle(color = Color(0xFF64748B), fontSize = 10.sp)
            val subAxisLabelStyle = TextStyle(color = Color(0xFF94A3B8), fontSize = 9.sp)
            val gridColor = OutlineColor

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(228.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(228.dp)
                        .pointerInput(xMax) {
                            detectTapGestures { offset ->
                                val leftPad = 36.dp.toPx()
                                val rightPad = 14.dp.toPx()
                                val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                                val frac = ((offset.x - leftPad) / plotW).coerceIn(0f, 1f)
                                inspectedSqrtI = frac * xMax
                            }
                        }
                        .pointerInput(xMax) {
                            detectHorizontalDragGestures(
                                onDragEnd = { inspectedSqrtI = null },
                                onDragCancel = { inspectedSqrtI = null }
                            ) { change, _ ->
                                val leftPad = 36.dp.toPx()
                                val rightPad = 14.dp.toPx()
                                val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                                val frac = ((change.position.x - leftPad) / plotW).coerceIn(0f, 1f)
                                inspectedSqrtI = frac * xMax
                            }
                        }
                ) {
                    val leftPad = 36.dp.toPx()
                    val rightPad = 14.dp.toPx()
                    val topPad = 12.dp.toPx()
                    val bottomPad = 42.dp.toPx()
                    val plotW = size.width - leftPad - rightPad
                    val plotH = size.height - topPad - bottomPad

                    fun toX(sqI: Double): Float = leftPad + (sqI / xMax).coerceIn(0.0, 1.0).toFloat() * plotW
                    fun toY(gamma: Double): Float = topPad + (1.0 - (gamma / yMax).coerceIn(0.0, 1.0)).toFloat() * plotH

                    // Horizontal grid & Y labels
                    val yTicks = listOf(0.0, 0.2, 0.4, 0.6, 0.8, 1.0)
                    yTicks.forEach { yVal ->
                        val py = toY(yVal)
                        drawLine(
                            color = if (yVal == 1.0) gridColor.copy(alpha = 0.9f) else gridColor,
                            start = Offset(leftPad, py),
                            end = Offset(leftPad + plotW, py),
                            strokeWidth = if (yVal == 0.0) 1.5.dp.toPx() else 1.dp.toPx(),
                            pathEffect = if (yVal == 1.0) PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) else null
                        )
                        val txt = textMeasurer.measure(IonicEngine.formatNumber(yVal, 1), axisLabelStyle)
                        drawText(
                            textLayoutResult = txt,
                            topLeft = Offset(leftPad - txt.size.width - 6.dp.toPx(), py - txt.size.height / 2f)
                        )
                    }

                    // Vertical grid, primary √I labels & secondary I labels
                    val xTicks = listOf(0.0, 0.25, 0.50, 0.75)
                    xTicks.forEach { xVal ->
                        val px = toX(xVal)
                        drawLine(
                            color = gridColor,
                            start = Offset(px, topPad),
                            end = Offset(px, topPad + plotH),
                            strokeWidth = if (xVal == 0.0) 1.5.dp.toPx() else 1.dp.toPx()
                        )
                        val primary = textMeasurer.measure(IonicEngine.formatNumber(xVal, 2), axisLabelStyle)
                        drawText(
                            textLayoutResult = primary,
                            topLeft = Offset(px - primary.size.width / 2f, topPad + plotH + 5.dp.toPx())
                        )
                        val iVal = xVal * xVal
                        val secText = if (iVal == 0.0) "I=0" else "${IonicEngine.formatNumber(iVal, 2)} M"
                        val secondary = textMeasurer.measure(secText, subAxisLabelStyle)
                        drawText(
                            textLayoutResult = secondary,
                            topLeft = Offset(px - secondary.size.width / 2f, topPad + plotH + 19.dp.toPx())
                        )
                    }

                    val axisTitle = textMeasurer.measure("√I (M¹/²)", subAxisLabelStyle)
                    drawText(
                        textLayoutResult = axisTitle,
                        topLeft = Offset(leftPad + (plotW - axisTitle.size.width) / 2f, topPad + plotH + 30.dp.toPx())
                    )

                    // Build curve paths
                    val steps = 90
                    val dhllPath = Path()
                    val extPath = Path()
                    val daviesPath = Path()
                    for (idx in 0..steps) {
                        val sqI = xMax * idx / steps.toDouble()
                        val iVal = sqI * sqI
                        val px = toX(sqI)
                        val gDhll = IonicEngine.activityCoefficient(
                            ActiveActivityModel.LIMITING_LAW, selectedChargeAbs, a0Pm, iVal, result.constants
                        )
                        val gExt = IonicEngine.activityCoefficient(
                            ActiveActivityModel.EXTENDED_DH, selectedChargeAbs, a0Pm, iVal, result.constants
                        )
                        val gDav = IonicEngine.activityCoefficient(
                            ActiveActivityModel.DAVIES, selectedChargeAbs, a0Pm, iVal, result.constants
                        )
                        if (idx == 0) {
                            dhllPath.moveTo(px, toY(gDhll))
                            extPath.moveTo(px, toY(gExt))
                            daviesPath.moveTo(px, toY(gDav))
                        } else {
                            dhllPath.lineTo(px, toY(gDhll))
                            extPath.lineTo(px, toY(gExt))
                            daviesPath.lineTo(px, toY(gDav))
                        }
                    }

                    // Limiting Law (dashed gray)
                    drawPath(
                        path = dhllPath,
                        color = DhllGray,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                        )
                    )
                    // Extended D-H (teal)
                    drawPath(
                        path = extPath,
                        color = ScienceTeal,
                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    // Davies (solid purple — highlights high-I upturn)
                    drawPath(
                        path = daviesPath,
                        color = PrimaryPurple,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Solution's current √I vertical marker & dot
                    if (result.ionicStrengthM > 0.0) {
                        val clampedSqI = result.sqrtI.coerceIn(0.0, xMax)
                        val markerX = toX(clampedSqI)
                        drawLine(
                            color = MarkerAmber,
                            start = Offset(markerX, topPad),
                            end = Offset(markerX, topPad + plotH),
                            strokeWidth = 1.6.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                        )
                        val markerGamma = IonicEngine.activityCoefficient(
                            result.activeModel,
                            selectedChargeAbs,
                            a0Pm,
                            clampedSqI * clampedSqI,
                            result.constants
                        )
                        val markerY = toY(markerGamma)
                        val dotColor = when (result.activeModel) {
                            ActiveActivityModel.LIMITING_LAW -> DhllGray
                            ActiveActivityModel.EXTENDED_DH -> ScienceTeal
                            ActiveActivityModel.DAVIES -> PrimaryPurple
                        }
                        drawCircle(color = Color.White, radius = 6.5.dp.toPx(), center = Offset(markerX, markerY))
                        drawCircle(color = dotColor, radius = 4.5.dp.toPx(), center = Offset(markerX, markerY))
                    }

                    // Inspected touch guide line
                    inspectedSqrtI?.let { touchSqI ->
                        val tx = toX(touchSqI)
                        drawLine(
                            color = TextDark.copy(alpha = 0.4f),
                            start = Offset(tx, topPad),
                            end = Offset(tx, topPad + plotH),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LegendChip(color = DhllGray, label = "Limiting Law (dashed)", dashed = true)
                LegendChip(color = ScienceTeal, label = "Extended D–H")
                LegendChip(color = PrimaryPurple, label = "Davies (upturn > 0.5 M)")
                if (result.ionicStrengthM > 0.0) {
                    val clipNote = if (result.sqrtI > xMax) " (pinned at 0.75)" else ""
                    LegendChip(color = MarkerAmber, label = "Current √I$clipNote", dashed = true)
                }
            }

            if (inspectedSqrtI != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tap/drag chart to inspect any ionic strength · Release or tap reset to return",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LegendChip(color: Color, label: String, dashed: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dashed) {
            Box(
                modifier = Modifier
                    .width(12.dp)
                    .height(3.dp)
                    .background(color, RoundedCornerShape(2.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .background(color, CircleShape)
            )
        }
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
