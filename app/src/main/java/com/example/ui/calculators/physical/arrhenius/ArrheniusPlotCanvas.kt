package com.example.ui.calculators.physical.arrhenius

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.max

@Composable
fun ArrheniusPlotCard(
    regression: ArrheniusRegressionResult,
    yAxisLabel: String,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val pointColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    val labelTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    val pointBorderColor = MaterialTheme.colorScheme.surface
    val density = LocalDensity.current

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("arrhenius_plot_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Arrhenius Plot",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$yAxisLabel vs 1000 / T (K⁻¹)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(232.dp)
                    .padding(top = 10.dp)
                    .testTag("arrhenius_plot_canvas")
            ) {
                val leftPad = with(density) { 46.dp.toPx() }
                val rightPad = with(density) { 16.dp.toPx() }
                val topPad = with(density) { 14.dp.toPx() }
                val bottomPad = with(density) { 38.dp.toPx() }

                val plotLeft = leftPad
                val plotRight = size.width - rightPad
                val plotTop = topPad
                val plotBottom = size.height - bottomPad
                val plotWidth = max(1f, plotRight - plotLeft)
                val plotHeight = max(1f, plotBottom - plotTop)

                val xs = regression.points.map { it.invT1000 }
                val ys = regression.points.flatMap { listOf(it.lnRate, it.fittedLnRate) }

                val rawMinX = xs.minOrNull() ?: 0.0
                val rawMaxX = xs.maxOrNull() ?: 1.0
                val spanX = max(rawMaxX - rawMinX, 0.05)
                val minX = rawMinX - spanX * 0.12
                val maxX = rawMaxX + spanX * 0.12

                val rawMinY = ys.minOrNull() ?: -1.0
                val rawMaxY = ys.maxOrNull() ?: 1.0
                val spanY = max(rawMaxY - rawMinY, 0.2)
                val minY = rawMinY - spanY * 0.14
                val maxY = rawMaxY + spanY * 0.14

                fun mapX(x: Double): Float =
                    plotLeft + (((x - minX) / (maxX - minX)).toFloat() * plotWidth)

                fun mapY(y: Double): Float =
                    plotBottom - (((y - minY) / (maxY - minY)).toFloat() * plotHeight)

                val textPaint = Paint().apply {
                    isAntiAlias = true
                    color = labelTextColor.toArgb()
                    textSize = with(density) { 10.sp.toPx() }
                    textAlign = Paint.Align.RIGHT
                }
                val xTextPaint = Paint().apply {
                    isAntiAlias = true
                    color = labelTextColor.toArgb()
                    textSize = with(density) { 10.sp.toPx() }
                    textAlign = Paint.Align.CENTER
                }
                val axisTitlePaint = Paint().apply {
                    isAntiAlias = true
                    color = axisColor.toArgb()
                    textSize = with(density) { 10.5.sp.toPx() }
                    isFakeBoldText = true
                    textAlign = Paint.Align.CENTER
                }

                // Gridlines + Y ticks (4 intervals = 5 labels)
                val gridDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                val yTicks = 4
                for (i in 0..yTicks) {
                    val frac = i.toDouble() / yTicks
                    val yVal = minY + (maxY - minY) * frac
                    val py = mapY(yVal)
                    drawLine(
                        color = gridColor,
                        start = Offset(plotLeft, py),
                        end = Offset(plotRight, py),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (i == 0) null else gridDash
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        String.format(Locale.US, "%.2f", yVal),
                        plotLeft - with(density) { 6.dp.toPx() },
                        py + with(density) { 3.5.dp.toPx() },
                        textPaint
                    )
                }

                // Vertical gridlines + X ticks
                val xTicks = 4
                for (i in 0..xTicks) {
                    val frac = i.toDouble() / xTicks
                    val xVal = minX + (maxX - minX) * frac
                    val px = mapX(xVal)
                    drawLine(
                        color = gridColor,
                        start = Offset(px, plotTop),
                        end = Offset(px, plotBottom),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (i == 0) null else gridDash
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        String.format(Locale.US, "%.2f", xVal),
                        px,
                        plotBottom + with(density) { 14.dp.toPx() },
                        xTextPaint
                    )
                }

                // Primary Axes
                drawLine(
                    color = axisColor,
                    start = Offset(plotLeft, plotTop),
                    end = Offset(plotLeft, plotBottom),
                    strokeWidth = 1.5.dp.toPx()
                )
                drawLine(
                    color = axisColor,
                    start = Offset(plotLeft, plotBottom),
                    end = Offset(plotRight, plotBottom),
                    strokeWidth = 1.5.dp.toPx()
                )

                // X-axis Title
                drawContext.canvas.nativeCanvas.drawText(
                    "1000 / T  (K⁻¹)",
                    (plotLeft + plotRight) / 2f,
                    size.height - with(density) { 6.dp.toPx() },
                    axisTitlePaint
                )

                // Y-axis Title (rotated)
                drawContext.canvas.nativeCanvas.save()
                drawContext.canvas.nativeCanvas.rotate(
                    -90f,
                    with(density) { 11.dp.toPx() },
                    (plotTop + plotBottom) / 2f
                )
                drawContext.canvas.nativeCanvas.drawText(
                    yAxisLabel,
                    with(density) { 11.dp.toPx() },
                    (plotTop + plotBottom) / 2f + with(density) { 3.dp.toPx() },
                    axisTitlePaint
                )
                drawContext.canvas.nativeCanvas.restore()

                // Fitted OLS Straight Line spanning visible domain
                val fitStartY = regression.slopeK * (minX / 1000.0) + regression.intercept
                val fitEndY = regression.slopeK * (maxX / 1000.0) + regression.intercept
                val pStart = Offset(mapX(minX), mapY(fitStartY).coerceIn(plotTop, plotBottom))
                val pEnd = Offset(mapX(maxX), mapY(fitEndY).coerceIn(plotTop, plotBottom))

                // Clip line accurately to plot rectangle using exact intersections
                val clippedPoints = clipLineToPlot(
                    minX = minX, maxX = maxX, minY = minY, maxY = maxY,
                    slopePer1000 = regression.slopeK / 1000.0,
                    intercept = regression.intercept
                )
                if (clippedPoints != null) {
                    drawLine(
                        color = lineColor,
                        start = Offset(mapX(clippedPoints.first.first), mapY(clippedPoints.first.second)),
                        end = Offset(mapX(clippedPoints.second.first), mapY(clippedPoints.second.second)),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                } else {
                    drawLine(
                        color = lineColor,
                        start = pStart,
                        end = pEnd,
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Data points
                val outerRadius = 5.5.dp.toPx()
                val ringWidth = 2.dp.toPx()
                regression.points.forEach { pt ->
                    val center = Offset(mapX(pt.invT1000), mapY(pt.lnRate))
                    drawCircle(color = pointColor, radius = outerRadius, center = center)
                    drawCircle(
                        color = pointBorderColor,
                        radius = outerRadius,
                        center = center,
                        style = Stroke(width = ringWidth)
                    )
                }
            }
        }
    }
}

private fun clipLineToPlot(
    minX: Double,
    maxX: Double,
    minY: Double,
    maxY: Double,
    slopePer1000: Double,
    intercept: Double
): Pair<Pair<Double, Double>, Pair<Double, Double>>? {
    val candidates = mutableListOf<Pair<Double, Double>>()
    val eps = 1e-9

    val yAtMinX = slopePer1000 * minX + intercept
    if (yAtMinX in (minY - eps)..(maxY + eps)) candidates.add(minX to yAtMinX.coerceIn(minY, maxY))

    val yAtMaxX = slopePer1000 * maxX + intercept
    if (yAtMaxX in (minY - eps)..(maxY + eps)) candidates.add(maxX to yAtMaxX.coerceIn(minY, maxY))

    if (kotlin.math.abs(slopePer1000) > 1e-12) {
        val xAtMinY = (minY - intercept) / slopePer1000
        if (xAtMinY in (minX - eps)..(maxX + eps)) candidates.add(xAtMinY.coerceIn(minX, maxX) to minY)

        val xAtMaxY = (maxY - intercept) / slopePer1000
        if (xAtMaxY in (minX - eps)..(maxX + eps)) candidates.add(xAtMaxY.coerceIn(minX, maxX) to maxY)
    }

    val unique = candidates.distinctBy {
        "${String.format(Locale.US, "%.6f", it.first)}_${String.format(Locale.US, "%.6f", it.second)}"
    }
    return if (unique.size >= 2) unique[0] to unique[1] else null
}
