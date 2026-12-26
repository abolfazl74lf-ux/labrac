package com.example.ui.calculators.ionic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import java.util.Locale

@Composable
fun KohlrauschPlotCard(
    fit: KohlrauschFitResult,
    weakPlotMode: WeakPlotMode,
    onSelectWeakPlotMode: (WeakPlotMode) -> Unit
) {
    val textMeasurer = rememberTextMeasurer()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kohlrausch_chart_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            val isLinearWeak = fit.type == KohlrauschType.WEAK && weakPlotMode == WeakPlotMode.LINEAR_OSTWALD
            val title = when {
                fit.type == KohlrauschType.STRONG -> "Kohlrausch Plot: Λm vs. √c"
                isLinearWeak -> "Ostwald Linear Plot: 1/Λm vs. c·Λm"
                else -> "Ostwald Curve: Λm vs. √c"
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextDark
            )

            if (fit.type == KohlrauschType.WEAK) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeakPlotMode.entries.forEach { mode ->
                        FilterChip(
                            selected = weakPlotMode == mode,
                            onClick = { onSelectWeakPlotMode(mode) },
                            label = { Text(mode.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            ),
                            modifier = Modifier.testTag("weak_plot_mode_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (fit.points.isEmpty()) {
                Text(
                    text = "Add valid data points to visualize the conductivity curve.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val plotXs = if (isLinearWeak) fit.points.map { it.cTimesLambda } else fit.points.map { it.sqrtC }
                val plotYs = if (isLinearWeak) fit.points.map { it.invLambdaM } else fit.points.map { it.lambdaM }

                val rawMinX = 0.0
                val rawMaxX = (plotXs.maxOrNull() ?: 1.0) * 1.12
                val rawMinY = if (fit.type == KohlrauschType.STRONG) {
                    minOf(plotYs.minOrNull() ?: 0.0, fit.intercept ?: Double.MAX_VALUE) * 0.96
                } else {
                    0.0
                }
                val rawMaxY = maxOf(
                    plotYs.maxOrNull() ?: 1.0,
                    if (fit.type == KohlrauschType.STRONG) fit.intercept ?: 0.0 else 0.0
                ) * 1.08

                val xMax = rawMaxX.coerceAtLeast(1e-9)
                val yMin = rawMinY
                val yMax = if (rawMaxY <= yMin) yMin + 1.0 else rawMaxY
                val xTitleText = if (isLinearWeak) "c · Λm (S·cm²/L)" else "√c (M¹/²)"
                val axisStyle = TextStyle(color = Color(0xFF64748B), fontSize = 10.sp)
                val subStyle = TextStyle(color = Color(0xFF94A3B8), fontSize = 9.sp)
                val gridColor = OutlineColor

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    val leftPad = 48.dp.toPx()
                    val rightPad = 14.dp.toPx()
                    val topPad = 12.dp.toPx()
                    val bottomPad = 32.dp.toPx()
                    val plotW = size.width - leftPad - rightPad
                    val plotH = size.height - topPad - bottomPad

                    fun toX(x: Double): Float = leftPad + ((x - rawMinX) / (xMax - rawMinX)).coerceIn(0.0, 1.0).toFloat() * plotW
                    fun toY(y: Double): Float = topPad + (1.0 - ((y - yMin) / (yMax - yMin)).coerceIn(0.0, 1.0)).toFloat() * plotH

                    listOf(0.0, 0.25, 0.5, 0.75, 1.0).forEach { frac ->
                        val yVal = yMin + (yMax - yMin) * frac
                        val py = toY(yVal)
                        drawLine(
                            color = gridColor,
                            start = Offset(leftPad, py),
                            end = Offset(leftPad + plotW, py),
                            strokeWidth = if (frac == 0.0) 1.5.dp.toPx() else 1.dp.toPx()
                        )
                        val lbl = if (yVal >= 10) String.format(Locale.US, "%.0f", yVal)
                        else if (yVal >= 0.1) String.format(Locale.US, "%.2f", yVal)
                        else String.format(Locale.US, "%.2f", yVal)
                        val t = textMeasurer.measure(lbl, axisStyle)
                        drawText(t, topLeft = Offset(leftPad - t.size.width - 5.dp.toPx(), py - t.size.height / 2f))
                    }

                    listOf(0.0, 0.5, 1.0).forEach { frac ->
                        val xVal = rawMinX + (xMax - rawMinX) * frac
                        val px = toX(xVal)
                        drawLine(
                            color = gridColor,
                            start = Offset(px, topPad),
                            end = Offset(px, topPad + plotH),
                            strokeWidth = if (frac == 0.0) 1.5.dp.toPx() else 1.dp.toPx()
                        )
                        val lbl = if (xVal >= 0.05) String.format(Locale.US, "%.2f", xVal)
                        else if (xVal == 0.0) "0"
                        else String.format(Locale.US, "%.3f", xVal)
                        val t = textMeasurer.measure(lbl, axisStyle)
                        drawText(t, topLeft = Offset(px - t.size.width / 2f, topPad + plotH + 4.dp.toPx()))
                    }

                    val xt = textMeasurer.measure(xTitleText, subStyle)
                    drawText(xt, topLeft = Offset(leftPad + (plotW - xt.size.width) / 2f, topPad + plotH + 18.dp.toPx()))

                    // Fit line or Ostwald curve
                    if (fit.type == KohlrauschType.STRONG || isLinearWeak) {
                        val m = fit.slope
                        val b = fit.intercept
                        if (m != null && b != null && m.isFinite() && b.isFinite()) {
                            val y0 = b
                            val y1 = m * xMax + b
                            drawLine(
                                color = PrimaryPurple,
                                start = Offset(toX(0.0), toY(y0)),
                                end = Offset(toX(xMax), toY(y1)),
                                strokeWidth = 2.4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    } else {
                        // Draw theoretical Ostwald curve Λm(√c) from fitted Λm° and Ka
                        val lm0 = fit.lambdaM0
                        val ka = fit.kaM
                        if (lm0 != null && ka != null && lm0 > 0.0 && ka > 0.0) {
                            val curvePath = Path()
                            var started = false
                            for (idx in 1..80) {
                                val sqC = xMax * idx / 80.0
                                val c = sqC * sqC
                                // Solve c * α^2 + Ka * α - Ka = 0
                                val disc = kotlin.math.sqrt(ka * ka + 4.0 * c * ka)
                                val alpha = ((-ka + disc) / (2.0 * c)).coerceIn(0.0, 1.0)
                                val lm = alpha * lm0
                                val px = toX(sqC)
                                val py = toY(lm)
                                if (!started) {
                                    curvePath.moveTo(px, py)
                                    started = true
                                } else {
                                    curvePath.lineTo(px, py)
                                }
                            }
                            drawPath(
                                path = curvePath,
                                color = PrimaryPurple,
                                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    // Data points
                    fit.points.indices.forEach { idx ->
                        val px = toX(plotXs[idx])
                        val py = toY(plotYs[idx])
                        drawCircle(Color.White, radius = 6.dp.toPx(), center = Offset(px, py))
                        drawCircle(ScienceTeal, radius = 4.2.dp.toPx(), center = Offset(px, py))
                    }
                }
            }
        }
    }
}
