package com.example.ui.calculators.adsorption

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PrimaryPurple
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

private val Ref100Green = Color(0xFF2E7D32)
private val GridColor = Color(0xFFEEEEEE)
private val AxisColor = Color(0xFF757575)
private val TickColor = Color(0xFF616161)

private data class ReleasePlotPoint(val x: Double, val y: Double)

/**
 * Interactive Compose Canvas plot for Cumulative Drug Release (%) vs Time
 * (with a horizontal dashed 100% reference line and best-fit curve overlay)
 * plus linearized diagnostic views for Zero-Order, First-Order, Higuchi, and Korsmeyer–Peppas.
 */
@Composable
fun DrugReleaseChartCanvas(
    rows: List<ComputedReleaseRow>,
    fit: ReleaseFitSummary,
    chartView: ReleaseChartView,
    timeUnit: TimeUnit,
    modifier: Modifier = Modifier
) {
    val validRows = remember(rows) {
        rows.filter { it.isValid && it.releasePercent != null && it.releasePercent > 0.0 && it.releasePercent.isFinite() }
    }

    val points = remember(validRows, chartView) {
        when (chartView) {
            ReleaseChartView.CUMULATIVE_RELEASE -> validRows.map { ReleasePlotPoint(it.time, it.releasePercent!!) }
            ReleaseChartView.ZERO_ORDER_LINEAR -> validRows.map { ReleasePlotPoint(it.time, it.releasePercent!!) }
            ReleaseChartView.FIRST_ORDER_LINEAR -> validRows
                .filter { it.releasePercent!! < 99.5 }
                .map { ReleasePlotPoint(it.time, ln(100.0 - it.releasePercent!!)) }
            ReleaseChartView.HIGUCHI_LINEAR -> validRows.map { ReleasePlotPoint(sqrt(it.time), it.releasePercent!!) }
            ReleaseChartView.KP_LOG_LOG -> validRows
                .filter { it.time > 0.0 && it.releasePercent!! < 100.0 }
                .map { ReleasePlotPoint(ln(it.time), ln(it.releasePercent!! / 100.0)) }
        }
    }

    val title = when (chartView) {
        ReleaseChartView.CUMULATIVE_RELEASE -> "Cumulative Release (%) vs. Time (${timeUnit.symbol})"
        ReleaseChartView.ZERO_ORDER_LINEAR -> "Zero-Order: F(t) vs. Time (${timeUnit.symbol})"
        ReleaseChartView.FIRST_ORDER_LINEAR -> "First-Order: ln(100 − F) vs. Time (${timeUnit.symbol})"
        ReleaseChartView.HIGUCHI_LINEAR -> "Higuchi: F(t) vs. √t (${timeUnit.symbol}^½)"
        ReleaseChartView.KP_LOG_LOG -> "Korsmeyer–Peppas: ln(F/100) vs. ln(t)"
    }

    val fittedCurve: ((Double) -> Double?)? = remember(fit, chartView) {
        when (chartView) {
            ReleaseChartView.CUMULATIVE_RELEASE -> when (fit.bestModel) {
                ReleaseModelType.ZERO_ORDER -> fit.zeroOrder?.let { zo -> { t: Double -> DrugReleaseMathEngine.predictZeroOrder(t, zo) } }
                ReleaseModelType.FIRST_ORDER -> fit.firstOrder?.let { fo -> { t: Double -> DrugReleaseMathEngine.predictFirstOrder(t, fo) } }
                ReleaseModelType.HIGUCHI -> fit.higuchi?.let { hg -> { t: Double -> DrugReleaseMathEngine.predictHiguchi(t, hg) } }
                ReleaseModelType.KORSMEYER_PEPPAS -> fit.korsmeyerPeppas?.let { kp -> { t: Double -> DrugReleaseMathEngine.predictKorsmeyerPeppas(t, kp) } }
                null -> null
            }
            ReleaseChartView.ZERO_ORDER_LINEAR -> fit.zeroOrder?.let { zo -> { t: Double -> zo.k0 * t + zo.intercept } }
            ReleaseChartView.FIRST_ORDER_LINEAR -> fit.firstOrder?.let { fo -> { t: Double -> fo.intercept - fo.k1 * t } }
            ReleaseChartView.HIGUCHI_LINEAR -> fit.higuchi?.let { hg -> { st: Double -> hg.kH * st + hg.intercept } }
            ReleaseChartView.KP_LOG_LOG -> fit.korsmeyerPeppas?.let { kp -> { lnT: Double -> kp.interceptLnK + kp.n * lnT } }
        }
    }

    val curveLegend = when (chartView) {
        ReleaseChartView.CUMULATIVE_RELEASE -> fit.bestModel?.let { "${it.shortName} (Best)" }
        ReleaseChartView.ZERO_ORDER_LINEAR -> fit.zeroOrder?.let { "R² ${AdsorptionMathEngine.formatR2(it.rSquared)}" }
        ReleaseChartView.FIRST_ORDER_LINEAR -> fit.firstOrder?.let { "R² ${AdsorptionMathEngine.formatR2(it.rSquared)}" }
        ReleaseChartView.HIGUCHI_LINEAR -> fit.higuchi?.let { "R² ${AdsorptionMathEngine.formatR2(it.rSquared)}" }
        ReleaseChartView.KP_LOG_LOG -> fit.korsmeyerPeppas?.let { "R² ${AdsorptionMathEngine.formatR2(it.rSquared)}" }
    }

    val show100PercentLine = chartView == ReleaseChartView.CUMULATIVE_RELEASE || chartView == ReleaseChartView.ZERO_ORDER_LINEAR
    val textMeasurer = rememberTextMeasurer()
    val tickFormat = remember { DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US)) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
            .testTag("drug_release_chart_canvas")
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = PrimaryPurple,
            modifier = Modifier.padding(bottom = 6.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(modifier = Modifier.size(8.dp).background(PrimaryPurple, CircleShape))
                Text("Observed", style = MaterialTheme.typography.labelSmall, color = TickColor)
            }
            if (curveLegend != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.width(14.dp).height(2.5.dp).background(PrimaryPurple, RoundedCornerShape(2.dp)))
                    Text(curveLegend, style = MaterialTheme.typography.labelSmall, color = PrimaryPurple, fontWeight = FontWeight.SemiBold)
                }
            }
            if (show100PercentLine) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.width(12.dp).height(2.dp).background(Ref100Green, RoundedCornerShape(1.dp)))
                    Text("100% Ref", style = MaterialTheme.typography.labelSmall, color = Ref100Green, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (points.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Add valid time points and positive M₀ to visualize release profile.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TickColor
                )
            }
            return@Column
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(225.dp)
        ) {
            val rawMinX = if (chartView == ReleaseChartView.CUMULATIVE_RELEASE) 0.0 else points.minOf { it.x }
            val rawMaxX = points.maxOf { it.x }
            val spanX = max(rawMaxX - rawMinX, 0.001)
            val minX = when {
                chartView == ReleaseChartView.CUMULATIVE_RELEASE -> 0.0
                rawMinX >= 0.0 -> if (rawMinX <= spanX * 0.25) 0.0 else max(0.0, rawMinX - spanX * 0.06)
                else -> rawMinX - spanX * 0.06
            }
            val maxX = rawMaxX + spanX * 0.08

            val rawMinY = if (show100PercentLine) 0.0 else points.minOf { it.y }
            val rawMaxY = if (show100PercentLine) max(105.0, points.maxOf { it.y } * 1.06) else points.maxOf { it.y }
            val spanY = max(rawMaxY - rawMinY, 0.001)
            val minY = when {
                show100PercentLine -> 0.0
                rawMinY >= 0.0 -> if (rawMinY <= spanY * 0.25) 0.0 else max(0.0, rawMinY - spanY * 0.08)
                else -> rawMinY - spanY * 0.08
            }
            val maxY = if (show100PercentLine) rawMaxY else rawMaxY + spanY * 0.12

            val paddingLeft = 48.dp.toPx()
            val paddingBottom = 20.dp.toPx()
            val paddingTop = 10.dp.toPx()
            val paddingRight = 14.dp.toPx()

            val plotWidth = size.width - paddingLeft - paddingRight
            val plotHeight = size.height - paddingTop - paddingBottom
            if (plotWidth <= 0f || plotHeight <= 0f) return@Canvas

            fun toCanvasX(x: Double): Float =
                (paddingLeft + ((x - minX) / (maxX - minX)) * plotWidth).toFloat()

            fun toCanvasY(y: Double): Float =
                (paddingTop + plotHeight - ((y - minY) / (maxY - minY)) * plotHeight).toFloat()

            val labelStyle = TextStyle(
                color = TickColor,
                fontSize = 9.sp,
                fontFamily = FontFamily.SansSerif
            )

            // X gridlines & labels
            val numTicks = 5
            val xStep = (maxX - minX) / numTicks
            for (i in 0..numTicks) {
                val tv = minX + i * xStep
                val cx = toCanvasX(tv)
                drawLine(
                    color = GridColor,
                    start = Offset(cx, paddingTop),
                    end = Offset(cx, paddingTop + plotHeight),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
                val labelText = tickFormat.format(tv)
                val measured = textMeasurer.measure(labelText, labelStyle)
                drawText(
                    textMeasurer = textMeasurer,
                    text = labelText,
                    topLeft = Offset(cx - measured.size.width / 2f, paddingTop + plotHeight + 4.dp.toPx()),
                    style = labelStyle
                )
            }

            // Y gridlines & labels
            val yStep = (maxY - minY) / numTicks
            for (i in 0..numTicks) {
                val tv = minY + i * yStep
                val cy = toCanvasY(tv)
                drawLine(
                    color = GridColor,
                    start = Offset(paddingLeft, cy),
                    end = Offset(paddingLeft + plotWidth, cy),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
                val labelText = tickFormat.format(tv)
                val measured = textMeasurer.measure(labelText, labelStyle)
                drawText(
                    textMeasurer = textMeasurer,
                    text = labelText,
                    topLeft = Offset(paddingLeft - measured.size.width - 6.dp.toPx(), cy - measured.size.height / 2f),
                    style = labelStyle
                )
            }

            // Horizontal dashed 100% reference line
            if (show100PercentLine && 100.0 in minY..maxY) {
                val y100 = toCanvasY(100.0)
                drawLine(
                    color = Ref100Green.copy(alpha = 0.85f),
                    start = Offset(paddingLeft, y100),
                    end = Offset(paddingLeft + plotWidth, y100),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )
            }

            // Primary axes
            drawLine(
                color = AxisColor,
                start = Offset(paddingLeft, paddingTop),
                end = Offset(paddingLeft, paddingTop + plotHeight),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = AxisColor,
                start = Offset(paddingLeft, paddingTop + plotHeight),
                end = Offset(paddingLeft + plotWidth, paddingTop + plotHeight),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Best-fit curve clipped cleanly to plot bounds
            if (fittedCurve != null) {
                clipRect(
                    left = paddingLeft,
                    top = paddingTop,
                    right = paddingLeft + plotWidth,
                    bottom = paddingTop + plotHeight
                ) {
                    val path = Path()
                    val steps = 120
                    val dx = (maxX - minX) / steps
                    var started = false
                    for (s in 0..steps) {
                        val xv = minX + s * dx
                        val yv = fittedCurve(xv)
                        if (yv != null && yv.isFinite()) {
                            val cx = toCanvasX(xv)
                            val cy = toCanvasY(yv)
                            if (!started) {
                                path.moveTo(cx, cy)
                                started = true
                            } else {
                                path.lineTo(cx, cy)
                            }
                        }
                    }
                    if (started) {
                        drawPath(
                            path = path,
                            color = PrimaryPurple,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // Observed data markers
            val pointRadius = 5.dp.toPx()
            for (p in points) {
                val cx = toCanvasX(p.x)
                val cy = toCanvasY(p.y)
                if (cx in paddingLeft..(paddingLeft + plotWidth) && cy in paddingTop..(paddingTop + plotHeight)) {
                    drawCircle(color = Color.White, radius = pointRadius + 2.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(
                        color = if (show100PercentLine && p.y > 100.0001) Color(0xFFE65100) else PrimaryPurple,
                        radius = pointRadius,
                        center = Offset(cx, cy)
                    )
                }
            }
        }
    }
}
