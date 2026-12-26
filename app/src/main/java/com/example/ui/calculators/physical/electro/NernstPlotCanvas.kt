package com.example.ui.calculators.physical.electro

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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Interactive Nernst Plot: E_cell (V) vs. log₁₀(Q)
 * - Light emerald zone for E_cell > 0 (Galvanic / spontaneous)
 * - Light rose zone for E_cell < 0 (Electrolytic / non-spontaneous)
 * - Crisp horizontal E = 0 reference line
 * - Straight Nernst line with slope = -2.302585·RT / (nF)
 * - Standard state marker (0, E°) and bold current operating point (log₁₀ Q, E_cell)
 */
@Composable
fun NernstPlotCanvas(
    result: NernstResult,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(225.dp)
            .testTag("nernst_plot_canvas")
    ) {
        val padLeft = 50.dp.toPx()
        val padRight = 18.dp.toPx()
        val padTop = 18.dp.toPx()
        val padBottom = 30.dp.toPx()
        val plotW = max(1f, size.width - padLeft - padRight)
        val plotH = max(1f, size.height - padTop - padBottom)

        // Sensible X range centered around both 0 (standard state) and current log10(Q)
        val xLowAnchor = min(0.0, result.log10Q)
        val xHighAnchor = max(0.0, result.log10Q)
        val rawXSpan = max(xHighAnchor - xLowAnchor, 4.0)
        val xMin = (xLowAnchor - rawXSpan * 0.4).coerceAtLeast(-20.0)
        val xMax = (xHighAnchor + rawXSpan * 0.4).coerceAtMost(20.0)
        val xSpan = max(xMax - xMin, 2.0)

        fun eAt(logQ: Double): Double = result.e0Cell + result.slopePerDecadeV * logQ

        val yAtMin = eAt(xMin)
        val yAtMax = eAt(xMax)
        var yLo = minOf(0.0, result.e0Cell, result.eCell, yAtMin, yAtMax)
        var yHi = maxOf(0.0, result.e0Cell, result.eCell, yAtMin, yAtMax)
        val rawYSpan = max(yHi - yLo, 0.4)
        val yPad = rawYSpan * 0.14
        yLo -= yPad
        yHi += yPad
        val ySpan = max(yHi - yLo, 1e-6)

        fun mapX(xVal: Double): Float = padLeft + (((xVal - xMin) / xSpan) * plotW).toFloat()
        fun mapY(yVal: Double): Float = padTop + plotH - (((yVal - yLo) / ySpan) * plotH).toFloat()

        val zeroY = mapY(0.0).coerceIn(padTop, padTop + plotH)

        // Galvanic zone (E > 0): light emerald shading above E = 0
        if (zeroY > padTop) {
            drawRect(
                color = Color(0xFF10B981).copy(alpha = 0.09f),
                topLeft = Offset(padLeft, padTop),
                size = Size(plotW, zeroY - padTop)
            )
        }
        // Electrolytic zone (E < 0): light rose shading below E = 0
        if (zeroY < padTop + plotH) {
            drawRect(
                color = Color(0xFFE11D48).copy(alpha = 0.08f),
                topLeft = Offset(padLeft, zeroY),
                size = Size(plotW, (padTop + plotH) - zeroY)
            )
        }

        val gridColor = Color(0xFFCBD5E1).copy(alpha = 0.58f)
        val textPaint = Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#475569")
            textSize = 10.sp.toPx()
            typeface = Typeface.DEFAULT
        }

        // Y-axis ticks & gridlines
        val yTicks = 4
        for (i in 0..yTicks) {
            val yVal = yLo + (i / yTicks.toDouble()) * ySpan
            val py = mapY(yVal)
            drawLine(gridColor, Offset(padLeft, py), Offset(padLeft + plotW, py), strokeWidth = 0.9.dp.toPx())
            textPaint.textAlign = Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(
                formatVoltTick(yVal),
                padLeft - 6.dp.toPx(),
                py + 3.5.dp.toPx(),
                textPaint
            )
        }

        // X-axis ticks (log10 Q)
        val xTicks = 4
        for (i in 0..xTicks) {
            val xVal = xMin + (i / xTicks.toDouble()) * xSpan
            val px = mapX(xVal)
            drawLine(gridColor, Offset(px, padTop), Offset(px, padTop + plotH), strokeWidth = 0.9.dp.toPx())
            textPaint.textAlign = Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.1f", xVal),
                px,
                padTop + plotH + 16.dp.toPx(),
                textPaint
            )
        }

        // Zone watermark labels
        val zonePaint = Paint().apply {
            isAntiAlias = true
            textSize = 9.sp.toPx()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        if (zeroY - padTop > 22.dp.toPx()) {
            zonePaint.color = android.graphics.Color.parseColor("#065F46")
            zonePaint.alpha = 165
            drawContext.canvas.nativeCanvas.drawText(
                "E > 0 Galvanic",
                padLeft + plotW - 6.dp.toPx(),
                padTop + 13.dp.toPx(),
                zonePaint
            )
        }
        if ((padTop + plotH) - zeroY > 22.dp.toPx()) {
            zonePaint.color = android.graphics.Color.parseColor("#9F1239")
            zonePaint.alpha = 160
            drawContext.canvas.nativeCanvas.drawText(
                "E < 0 Electrolytic",
                padLeft + plotW - 6.dp.toPx(),
                padTop + plotH - 6.dp.toPx(),
                zonePaint
            )
        }

        // Crisp E = 0 horizontal zero line
        drawLine(
            color = Color(0xFF334155),
            start = Offset(padLeft, zeroY),
            end = Offset(padLeft + plotW, zeroY),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
        )

        // Axes borders
        val axisColor = Color(0xFF64748B)
        drawLine(axisColor, Offset(padLeft, padTop), Offset(padLeft, padTop + plotH), strokeWidth = 1.1.dp.toPx())
        drawLine(axisColor, Offset(padLeft, padTop + plotH), Offset(padLeft + plotW, padTop + plotH), strokeWidth = 1.1.dp.toPx())

        // Nernst straight line
        drawLine(
            color = PrimaryPurple,
            start = Offset(mapX(xMin), mapY(yAtMin).coerceIn(padTop, padTop + plotH)),
            end = Offset(mapX(xMax), mapY(yAtMax).coerceIn(padTop, padTop + plotH)),
            strokeWidth = 2.6.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Standard state point (log10 Q = 0, E = E°)
        if (0.0 in xMin..xMax) {
            val stdX = mapX(0.0)
            val stdY = mapY(result.e0Cell).coerceIn(padTop, padTop + plotH)
            drawCircle(color = Color.White, radius = 5.6.dp.toPx(), center = Offset(stdX, stdY))
            drawCircle(color = Color(0xFFD97706), radius = 4.0.dp.toPx(), center = Offset(stdX, stdY))
            val stdPaint = Paint().apply {
                isAntiAlias = true
                color = android.graphics.Color.parseColor("#B45309")
                textSize = 9.sp.toPx()
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = if (stdX > padLeft + plotW * 0.72f) Paint.Align.RIGHT else Paint.Align.LEFT
            }
            val sdx = if (stdX > padLeft + plotW * 0.72f) -8.dp.toPx() else 8.dp.toPx()
            val sdy = if (stdY > padTop + plotH - 18.dp.toPx()) stdY - 9.dp.toPx() else stdY + 14.dp.toPx()
            drawContext.canvas.nativeCanvas.drawText(
                "E° ${formatVoltTick(result.e0Cell)} V",
                stdX + sdx,
                sdy,
                stdPaint
            )
        }

        // Operating point (log10 Q, E_cell)
        val opX = mapX(result.log10Q).coerceIn(padLeft, padLeft + plotW)
        val opY = mapY(result.eCell).coerceIn(padTop, padTop + plotH)
        val opColor = when (result.status) {
            CellOperationStatus.GALVANIC -> ScienceEmerald
            CellOperationStatus.ELECTROLYTIC -> Color(0xFFE11D48)
            CellOperationStatus.EQUILIBRIUM -> PrimaryPurple
        }
        drawLine(
            color = opColor.copy(alpha = 0.45f),
            start = Offset(opX, opY),
            end = Offset(opX, padTop + plotH),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        )
        drawCircle(color = Color.White, radius = 7.4.dp.toPx(), center = Offset(opX, opY))
        drawCircle(color = opColor, radius = 5.2.dp.toPx(), center = Offset(opX, opY))

        val opPaint = Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = 9.5.sp.toPx()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = if (opX > padLeft + plotW * 0.65f) Paint.Align.RIGHT else Paint.Align.LEFT
        }
        val odx = if (opX > padLeft + plotW * 0.65f) -10.dp.toPx() else 10.dp.toPx()
        val ody = if (opY < padTop + 20.dp.toPx()) opY + 15.dp.toPx() else opY - 9.dp.toPx()
        drawContext.canvas.nativeCanvas.drawText(
            "${String.format(Locale.US, "%.2f", result.eCell)} V",
            opX + odx,
            ody,
            opPaint
        )
    }
}

private fun formatVoltTick(v: Double): String {
    if (!v.isFinite()) return ""
    val a = abs(v)
    return when {
        a < 0.005 -> "0"
        a >= 10.0 -> String.format(Locale.US, "%.1f", v)
        else -> String.format(Locale.US, "%.2f", v)
    }
}
