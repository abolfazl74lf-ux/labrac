package com.example.ui.calculators.physical.kissinger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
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

private val OfwOrange = Color(0xFFEA580C)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfwKasChartCard(
    analysis: IsoAnalysisResult,
    focusMethod: IsoMethod,
    chartMode: IsoChartMode,
    onSelectChartMode: (IsoChartMode) -> Unit
) {
    val textMeasurer = rememberTextMeasurer()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ofw_kas_chart_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (chartMode == IsoChartMode.EA_PROFILE) "Ea(α) Profile" else "Isoconversional Lines (${focusMethod.shortLabel})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextDark,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IsoChartMode.entries.forEach { m ->
                        FilterChip(
                            selected = chartMode == m,
                            onClick = { onSelectChartMode(m) },
                            label = { Text(m.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            ),
                            modifier = Modifier.testTag("iso_chart_mode_${m.name.lowercase()}")
                        )
                    }
                }
            }

            if (analysis.slices.isEmpty()) {
                Text(
                    text = "Need at least 2 distinct heating rates with T(α) data to plot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (chartMode == IsoChartMode.EA_PROFILE) {
                EaProfileCanvas(analysis = analysis, focusMethod = focusMethod, textMeasurer = textMeasurer)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IsoLegendItem(PrimaryPurple, "Starink (ICTAC ± SE)")
                    IsoLegendItem(ScienceTeal, "KAS")
                    IsoLegendItem(OfwOrange, "OFW (dashed)", dashed = true)
                    IsoLegendItem(Color(0xFF64748B), "Mean Ea", dashed = true)
                }
            } else {
                IsoconversionalLinesCanvas(analysis = analysis, method = focusMethod, textMeasurer = textMeasurer)
                Text(
                    text = "Color gradient: α = 0.10 (teal) → 0.90 (magenta). Parallel lines indicate a single-step mechanism; fanning slopes indicate varying Ea(α).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EaProfileCanvas(
    analysis: IsoAnalysisResult,
    focusMethod: IsoMethod,
    textMeasurer: androidx.compose.ui.text.TextMeasurer
) {
    val allVals = analysis.slices.flatMap { s ->
        s.fits.values.flatMap { f ->
            val se = f.eaStdErrKj ?: 0.0
            listOf(f.eaKjPerMol - se, f.eaKjPerMol + se)
        }
    }
    val rawMin = (allVals.minOrNull() ?: 0.0)
    val rawMax = (allVals.maxOrNull() ?: 200.0)
    val pad = ((rawMax - rawMin).coerceAtLeast(15.0)) * 0.22
    val yMin = (rawMin - pad).coerceAtLeast(0.0)
    val yMax = rawMax + pad
    val xMin = 0.05
    val xMax = 0.95
    val meanEa = analysis.summaries[focusMethod]?.meanEaKj

    val axisStyle = TextStyle(color = Color(0xFF64748B), fontSize = 10.sp)
    val subStyle = TextStyle(color = Color(0xFF94A3B8), fontSize = 9.sp)
    val gridColor = OutlineColor

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
    ) {
        val leftPad = 44.dp.toPx()
        val rightPad = 14.dp.toPx()
        val topPad = 12.dp.toPx()
        val bottomPad = 32.dp.toPx()
        val plotW = size.width - leftPad - rightPad
        val plotH = size.height - topPad - bottomPad

        fun toX(a: Double): Float = leftPad + ((a - xMin) / (xMax - xMin)).coerceIn(0.0, 1.0).toFloat() * plotW
        fun toY(ea: Double): Float = topPad + (1.0 - ((ea - yMin) / (yMax - yMin)).coerceIn(0.0, 1.0)).toFloat() * plotH

        // Grid Y
        listOf(0.0, 0.25, 0.5, 0.75, 1.0).forEach { f ->
            val v = yMin + (yMax - yMin) * f
            val py = toY(v)
            drawLine(gridColor, Offset(leftPad, py), Offset(leftPad + plotW, py), if (f == 0.0) 1.5.dp.toPx() else 1.dp.toPx())
            val t = textMeasurer.measure(String.format(Locale.US, "%.0f", v), axisStyle)
            drawText(t, topLeft = Offset(leftPad - t.size.width - 5.dp.toPx(), py - t.size.height / 2f))
        }
        // Grid X
        listOf(0.1, 0.3, 0.5, 0.7, 0.9).forEach { a ->
            val px = toX(a)
            drawLine(gridColor, Offset(px, topPad), Offset(px, topPad + plotH), 1.dp.toPx())
            val t = textMeasurer.measure(String.format(Locale.US, "%.1f", a), axisStyle)
            drawText(t, topLeft = Offset(px - t.size.width / 2f, topPad + plotH + 4.dp.toPx()))
        }
        val xt = textMeasurer.measure("Conversion α", subStyle)
        drawText(xt, topLeft = Offset(leftPad + (plotW - xt.size.width) / 2f, topPad + plotH + 18.dp.toPx()))

        // Mean Ea horizontal dashed line
        if (meanEa != null && meanEa.isFinite()) {
            val my = toY(meanEa)
            drawLine(
                color = Color(0xFF64748B),
                start = Offset(leftPad, my),
                end = Offset(leftPad + plotW, my),
                strokeWidth = 1.6.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
            )
        }

        fun drawMethodCurve(m: IsoMethod, color: Color, strokeW: Float, dashed: Boolean, showMarkersAndErr: Boolean) {
            val pts = analysis.slices.mapNotNull { s -> s.fits[m]?.let { s.alpha to it } }
            if (pts.isEmpty()) return
            val path = Path()
            pts.forEachIndexed { idx, (a, f) ->
                val px = toX(a)
                val py = toY(f.eaKjPerMol)
                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(
                    width = strokeW.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 7f)) else null
                )
            )
            if (showMarkersAndErr) {
                pts.forEach { (a, f) ->
                    val px = toX(a)
                    val py = toY(f.eaKjPerMol)
                    f.eaStdErrKj?.takeIf { it > 0.05 }?.let { se ->
                        val topY = toY(f.eaKjPerMol + se)
                        val botY = toY(f.eaKjPerMol - se)
                        drawLine(color.copy(alpha = 0.65f), Offset(px, topY), Offset(px, botY), 1.4.dp.toPx())
                        drawLine(color.copy(alpha = 0.65f), Offset(px - 4.dp.toPx(), topY), Offset(px + 4.dp.toPx(), topY), 1.4.dp.toPx())
                        drawLine(color.copy(alpha = 0.65f), Offset(px - 4.dp.toPx(), botY), Offset(px + 4.dp.toPx(), botY), 1.4.dp.toPx())
                    }
                    drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(px, py))
                    drawCircle(color, radius = 3.5.dp.toPx(), center = Offset(px, py))
                }
            }
        }

        drawMethodCurve(IsoMethod.OFW, OfwOrange, 2.0f, dashed = true, showMarkersAndErr = false)
        drawMethodCurve(IsoMethod.KAS, ScienceTeal, 2.2f, dashed = false, showMarkersAndErr = false)
        drawMethodCurve(IsoMethod.STARINK, PrimaryPurple, 2.6f, dashed = false, showMarkersAndErr = true)
    }
}

@Composable
private fun IsoconversionalLinesCanvas(
    analysis: IsoAnalysisResult,
    method: IsoMethod,
    textMeasurer: androidx.compose.ui.text.TextMeasurer
) {
    val allPts = analysis.slices.flatMap { it.fits[method]?.points.orEmpty() }
    if (allPts.isEmpty()) return

    val minX = allPts.minOf { it.invT1000 }
    val maxX = allPts.maxOf { it.invT1000 }
    val xPad = ((maxX - minX).coerceAtLeast(0.05)) * 0.12
    val xLo = minX - xPad
    val xHi = maxX + xPad

    val minY = allPts.minOf { it.yValue }
    val maxY = allPts.maxOf { it.yValue }
    val yPad = ((maxY - minY).coerceAtLeast(0.5)) * 0.14
    val yLo = minY - yPad
    val yHi = maxY + yPad

    val axisStyle = TextStyle(color = Color(0xFF64748B), fontSize = 10.sp)
    val subStyle = TextStyle(color = Color(0xFF94A3B8), fontSize = 9.sp)
    val gridColor = OutlineColor

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
    ) {
        val leftPad = 46.dp.toPx()
        val rightPad = 14.dp.toPx()
        val topPad = 12.dp.toPx()
        val bottomPad = 32.dp.toPx()
        val plotW = size.width - leftPad - rightPad
        val plotH = size.height - topPad - bottomPad

        fun toX(x: Double): Float = leftPad + ((x - xLo) / (xHi - xLo)).coerceIn(0.0, 1.0).toFloat() * plotW
        fun toY(y: Double): Float = topPad + (1.0 - ((y - yLo) / (yHi - yLo)).coerceIn(0.0, 1.0)).toFloat() * plotH

        listOf(0.0, 0.25, 0.5, 0.75, 1.0).forEach { f ->
            val yVal = yLo + (yHi - yLo) * f
            val py = toY(yVal)
            drawLine(gridColor, Offset(leftPad, py), Offset(leftPad + plotW, py), if (f == 0.0) 1.5.dp.toPx() else 1.dp.toPx())
            val t = textMeasurer.measure(String.format(Locale.US, "%.1f", yVal), axisStyle)
            drawText(t, topLeft = Offset(leftPad - t.size.width - 5.dp.toPx(), py - t.size.height / 2f))
        }
        listOf(0.0, 0.5, 1.0).forEach { f ->
            val xVal = xLo + (xHi - xLo) * f
            val px = toX(xVal)
            drawLine(gridColor, Offset(px, topPad), Offset(px, topPad + plotH), if (f == 0.0) 1.5.dp.toPx() else 1.dp.toPx())
            val t = textMeasurer.measure(String.format(Locale.US, "%.2f", xVal), axisStyle)
            drawText(t, topLeft = Offset(px - t.size.width / 2f, topPad + plotH + 4.dp.toPx()))
        }
        val xt = textMeasurer.measure("1000 / Tα (K⁻¹)", subStyle)
        drawText(xt, topLeft = Offset(leftPad + (plotW - xt.size.width) / 2f, topPad + plotH + 18.dp.toPx()))

        analysis.slices.forEach { slice ->
            val fit = slice.fits[method] ?: return@forEach
            val frac = ((slice.alpha - 0.1) / 0.8).coerceIn(0.0, 1.0).toFloat()
            val c = if (frac < 0.5f) {
                lerp(ScienceTeal, PrimaryPurple, frac * 2f)
            } else {
                lerp(PrimaryPurple, Color(0xFFDB2777), (frac - 0.5f) * 2f)
            }

            val sx0 = fit.points.minOf { it.invT1000 }
            val sx1 = fit.points.maxOf { it.invT1000 }
            val sy0 = fit.slopePer1000 * sx0 + fit.intercept
            val sy1 = fit.slopePer1000 * sx1 + fit.intercept
            drawLine(c, Offset(toX(sx0), toY(sy0)), Offset(toX(sx1), toY(sy1)), 2.dp.toPx())

            fit.points.forEach { p ->
                val px = toX(p.invT1000)
                val py = toY(p.yValue)
                drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(px, py))
                drawCircle(c, radius = 2.8.dp.toPx(), center = Offset(px, py))
            }
        }
    }
}

@Composable
private fun IsoLegendItem(color: Color, label: String, dashed: Boolean = false) {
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
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
