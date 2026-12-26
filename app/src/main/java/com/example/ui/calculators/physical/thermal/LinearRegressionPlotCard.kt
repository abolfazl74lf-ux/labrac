package com.example.ui.calculators.physical.thermal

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
import kotlin.math.abs
import kotlin.math.max

data class PlotPoint2D(
    val x: Double,
    val y: Double,
    val fittedY: Double
)

@Composable
fun LinearRegressionPlotCard(
    title: String,
    subtitle: String,
    xAxisLabel: String,
    yAxisLabel: String,
    points: List<PlotPoint2D>,
    slopePerX: Double,
    intercept: Double,
    testTag: String,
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
            .testTag(testTag),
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
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(228.dp)
                    .padding(top = 10.dp)
            ) {
                val leftPad = with(density) { 48.dp.toPx() }
                val rightPad = with(density) { 16.dp.toPx() }
                val topPad = with(density) { 14.dp.toPx() }
                val bottomPad = with(density) { 38.dp.toPx() }

                val plotLeft = leftPad
                val plotRight = size.width - rightPad
                val plotTop = topPad
                val plotBottom = size.height - bottomPad
                val plotWidth = max(1f, plotRight - plotLeft)
                val plotHeight = max(1f, plotBottom - plotTop)

                val xs = points.map { it.x }
                val ys = points.flatMap { listOf(it.y, it.fittedY) }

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

                val yTextPaint = Paint().apply {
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

                val gridDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                val ticks = 4
                for (i in 0..ticks) {
                    val frac = i.toDouble() / ticks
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
                        yTextPaint
                    )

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

                // Axes
                drawLine(color = axisColor, start = Offset(plotLeft, plotTop), end = Offset(plotLeft, plotBottom), strokeWidth = 1.5.dp.toPx())
                drawLine(color = axisColor, start = Offset(plotLeft, plotBottom), end = Offset(plotRight, plotBottom), strokeWidth = 1.5.dp.toPx())

                // Axis titles
                drawContext.canvas.nativeCanvas.drawText(
                    xAxisLabel,
                    (plotLeft + plotRight) / 2f,
                    size.height - with(density) { 6.dp.toPx() },
                    axisTitlePaint
                )

                drawContext.canvas.nativeCanvas.save()
                drawContext.canvas.nativeCanvas.rotate(-90f, with(density) { 11.dp.toPx() }, (plotTop + plotBottom) / 2f)
                drawContext.canvas.nativeCanvas.drawText(
                    yAxisLabel,
                    with(density) { 11.dp.toPx() },
                    (plotTop + plotBottom) / 2f + with(density) { 3.dp.toPx() },
                    axisTitlePaint
                )
                drawContext.canvas.nativeCanvas.restore()

                // Clipped OLS line
                val clipped = clipLine(minX, maxX, minY, maxY, slopePerX, intercept)
                if (clipped != null) {
                    drawLine(
                        color = lineColor,
                        start = Offset(mapX(clipped.first.first), mapY(clipped.first.second)),
                        end = Offset(mapX(clipped.second.first), mapY(clipped.second.second)),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Points
                val radius = 5.5.dp.toPx()
                points.forEach { pt ->
                    val center = Offset(mapX(pt.x), mapY(pt.y))
                    drawCircle(color = pointColor, radius = radius, center = center)
                    drawCircle(color = pointBorderColor, radius = radius, center = center, style = Stroke(width = 2.dp.toPx()))
                }
            }
        }
    }
}

private fun clipLine(
    minX: Double,
    maxX: Double,
    minY: Double,
    maxY: Double,
    slope: Double,
    intercept: Double
): Pair<Pair<Double, Double>, Pair<Double, Double>>? {
    val candidates = mutableListOf<Pair<Double, Double>>()
    val eps = 1e-9

    val yMin = slope * minX + intercept
    if (yMin in (minY - eps)..(maxY + eps)) candidates.add(minX to yMin.coerceIn(minY, maxY))

    val yMax = slope * maxX + intercept
    if (yMax in (minY - eps)..(maxY + eps)) candidates.add(maxX to yMax.coerceIn(minY, maxY))

    if (abs(slope) > 1e-12) {
        val xMin = (minY - intercept) / slope
        if (xMin in (minX - eps)..(maxX + eps)) candidates.add(xMin.coerceIn(minX, maxX) to minY)

        val xMax = (maxY - intercept) / slope
        if (xMax in (minX - eps)..(maxX + eps)) candidates.add(xMax.coerceIn(minX, maxX) to maxY)
    }

    val unique = candidates.distinctBy {
        "${String.format(Locale.US, "%.6f", it.first)}_${String.format(Locale.US, "%.6f", it.second)}"
    }
    return if (unique.size >= 2) unique[0] to unique[1] else null
}
