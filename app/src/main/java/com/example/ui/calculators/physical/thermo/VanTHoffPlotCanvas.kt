package com.example.ui.calculators.physical.thermo

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Scientific Canvas plot of ln(Keq) vs. 1000 / T (K⁻¹) showing:
 * - Subtle horizontal and vertical gridlines with numeric ticks
 * - Ordinary least-squares (OLS) regression line
 * - Distinct white-halo circular experimental data points
 */
@Composable
fun VanTHoffPlotCanvas(
    result: VanTHoffRegressionResult,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(225.dp)
            .testTag("vanthoff_plot_canvas")
    ) {
        val pts = result.points
        if (pts.isEmpty()) return@Canvas

        val padLeft = 52.dp.toPx()
        val padRight = 16.dp.toPx()
        val padTop = 16.dp.toPx()
        val padBottom = 30.dp.toPx()
        val plotW = max(1f, size.width - padLeft - padRight)
        val plotH = max(1f, size.height - padTop - padBottom)

        var xMin = pts.minOf { it.invT1000 }
        var xMax = pts.maxOf { it.invT1000 }
        val rawXSpan = max(xMax - xMin, 0.05)
        val xPad = rawXSpan * 0.14
        xMin -= xPad
        xMax += xPad
        val xSpan = max(xMax - xMin, 1e-6)

        val lineYMin = result.slopePer1000 * xMin + result.intercept
        val lineYMax = result.slopePer1000 * xMax + result.intercept
        var yMin = minOf(pts.minOf { it.lnKeq }, lineYMin, lineYMax)
        var yMax = maxOf(pts.maxOf { it.lnKeq }, lineYMin, lineYMax)
        val rawYSpan = max(yMax - yMin, 0.4)
        val yPad = rawYSpan * 0.14
        yMin -= yPad
        yMax += yPad
        val ySpan = max(yMax - yMin, 1e-6)

        fun mapX(xVal: Double): Float = padLeft + (((xVal - xMin) / xSpan) * plotW).toFloat()
        fun mapY(yVal: Double): Float = padTop + plotH - (((yVal - yMin) / ySpan) * plotH).toFloat()

        drawRect(
            color = Color(0xFFF8FAFC),
            topLeft = Offset(padLeft, padTop),
            size = Size(plotW, plotH)
        )

        val gridColor = Color(0xFFCBD5E1).copy(alpha = 0.6f)
        val textPaint = Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#475569")
            textSize = 10.sp.toPx()
            typeface = Typeface.DEFAULT
        }

        val yTicks = 4
        for (i in 0..yTicks) {
            val yVal = yMin + (i / yTicks.toDouble()) * ySpan
            val py = mapY(yVal)
            drawLine(gridColor, Offset(padLeft, py), Offset(padLeft + plotW, py), strokeWidth = 0.9.dp.toPx())
            textPaint.textAlign = Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(
                formatVanTHoffYTick(yVal),
                padLeft - 6.dp.toPx(),
                py + 3.5.dp.toPx(),
                textPaint
            )
        }

        val xTicks = 4
        for (i in 0..xTicks) {
            val xVal = xMin + (i / xTicks.toDouble()) * xSpan
            val px = mapX(xVal)
            drawLine(gridColor, Offset(px, padTop), Offset(px, padTop + plotH), strokeWidth = 0.9.dp.toPx())
            textPaint.textAlign = Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.2f", xVal),
                px,
                padTop + plotH + 16.dp.toPx(),
                textPaint
            )
        }

        val axisColor = Color(0xFF64748B)
        drawLine(axisColor, Offset(padLeft, padTop), Offset(padLeft, padTop + plotH), strokeWidth = 1.1.dp.toPx())
        drawLine(axisColor, Offset(padLeft, padTop + plotH), Offset(padLeft + plotW, padTop + plotH), strokeWidth = 1.1.dp.toPx())

        val pStart = Offset(mapX(xMin), mapY(lineYMin).coerceIn(padTop, padTop + plotH))
        val pEnd = Offset(mapX(xMax), mapY(lineYMax).coerceIn(padTop, padTop + plotH))
        drawLine(
            color = PrimaryPurple,
            start = pStart,
            end = pEnd,
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round
        )

        val pointColor = when {
            result.rSquared >= 0.995 -> ScienceEmerald
            result.rSquared >= 0.98 -> ScienceTeal
            else -> Color(0xFFD97706)
        }
        pts.forEach { p ->
            val cx = mapX(p.invT1000).coerceIn(padLeft, padLeft + plotW)
            val cy = mapY(p.lnKeq).coerceIn(padTop, padTop + plotH)
            drawCircle(color = Color.White, radius = 6.2.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = pointColor, radius = 4.5.dp.toPx(), center = Offset(cx, cy))
        }
    }
}

private fun formatVanTHoffYTick(value: Double): String {
    if (!value.isFinite()) return ""
    val a = abs(value)
    return when {
        a < 0.005 -> "0"
        a >= 100.0 -> String.format(Locale.US, "%.0f", value)
        a >= 10.0 -> String.format(Locale.US, "%.1f", value)
        else -> String.format(Locale.US, "%.2f", value)
    }
}
