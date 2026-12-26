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
 * High-contrast scientific Canvas plot showing linear ΔG(T) vs. Temperature:
 * - Light emerald shading for the spontaneous zone (ΔG < 0)
 * - Light rose shading for the non-spontaneous zone (ΔG > 0)
 * - Crisp horizontal zero line (ΔG = 0)
 * - Active temperature dot + label
 * - Crossover temperature (Teq) marker on zero line when in range
 */
@Composable
fun GibbsPlotCanvas(
    result: GibbsCalculationResult,
    energyUnit: ThermoEnergyUnit,
    tempUnit: ThermoTempUnit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(225.dp)
            .testTag("gibbs_plot_canvas")
    ) {
        val padLeft = 52.dp.toPx()
        val padRight = 16.dp.toPx()
        val padTop = 16.dp.toPx()
        val padBottom = 30.dp.toPx()
        val plotW = max(1f, size.width - padLeft - padRight)
        val plotH = max(1f, size.height - padTop - padBottom)

        val tMinK = result.plotMinTempK
        val tMaxK = max(result.plotMaxTempK, tMinK + 50.0)
        val tSpanK = tMaxK - tMinK

        fun dGDisplayAt(tK: Double): Double {
            val dgKj = result.deltaHKj - tK * (result.deltaSJ / 1000.0)
            return energyUnit.fromKj(dgKj)
        }

        val yAtMin = dGDisplayAt(tMinK)
        val yAtMax = dGDisplayAt(tMaxK)
        val yActive = energyUnit.fromKj(result.deltaGKj)

        // Ensure ΔG = 0 is always visible on the chart
        var yLo = min(0.0, min(yAtMin, min(yAtMax, yActive)))
        var yHi = max(0.0, max(yAtMin, max(yAtMax, yActive)))
        val rawSpan = max(yHi - yLo, 20.0)
        val yPad = rawSpan * 0.14
        yLo -= yPad
        yHi += yPad
        val ySpan = max(yHi - yLo, 1e-6)

        fun mapX(tK: Double): Float = padLeft + (((tK - tMinK) / tSpanK) * plotW).toFloat()
        fun mapY(yVal: Double): Float = padTop + plotH - (((yVal - yLo) / ySpan) * plotH).toFloat()

        val zeroY = mapY(0.0).coerceIn(padTop, padTop + plotH)

        // Spontaneous zone (ΔG < 0): light emerald shading below zero line
        if (zeroY < padTop + plotH) {
            drawRect(
                color = Color(0xFF10B981).copy(alpha = 0.09f),
                topLeft = Offset(padLeft, zeroY),
                size = Size(plotW, (padTop + plotH) - zeroY)
            )
        }
        // Non-spontaneous zone (ΔG > 0): light rose shading above zero line
        if (zeroY > padTop) {
            drawRect(
                color = Color(0xFFE11D48).copy(alpha = 0.08f),
                topLeft = Offset(padLeft, padTop),
                size = Size(plotW, zeroY - padTop)
            )
        }

        val gridColor = Color(0xFFCBD5E1).copy(alpha = 0.55f)
        val textPaint = Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#475569")
            textSize = 10.sp.toPx()
            typeface = Typeface.DEFAULT
        }

        // Y-axis ticks & faint horizontal gridlines
        val yTicks = 4
        for (i in 0..yTicks) {
            val yVal = yLo + (i / yTicks.toDouble()) * ySpan
            val py = mapY(yVal)
            drawLine(
                color = gridColor,
                start = Offset(padLeft, py),
                end = Offset(padLeft + plotW, py),
                strokeWidth = 0.9.dp.toPx()
            )
            textPaint.textAlign = Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(
                formatTick(yVal),
                padLeft - 6.dp.toPx(),
                py + 3.5.dp.toPx(),
                textPaint
            )
        }

        // X-axis ticks & faint vertical gridlines
        val xTicks = 4
        for (i in 0..xTicks) {
            val tK = tMinK + (i / xTicks.toDouble()) * tSpanK
            val px = mapX(tK)
            drawLine(
                color = gridColor,
                start = Offset(px, padTop),
                end = Offset(px, padTop + plotH),
                strokeWidth = 0.9.dp.toPx()
            )
            val tDisplay = tempUnit.fromKelvin(tK)
            textPaint.textAlign = Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.0f", tDisplay),
                px,
                padTop + plotH + 16.dp.toPx(),
                textPaint
            )
        }

        // Zone watermark labels
        val zonePaint = Paint().apply {
            isAntiAlias = true
            textSize = 9.5.sp.toPx()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        if (zeroY - padTop > 22.dp.toPx()) {
            zonePaint.color = android.graphics.Color.parseColor("#9F1239")
            zonePaint.alpha = 160
            drawContext.canvas.nativeCanvas.drawText(
                "ΔG > 0 Non-Spontaneous",
                padLeft + plotW - 6.dp.toPx(),
                padTop + 13.dp.toPx(),
                zonePaint
            )
        }
        if ((padTop + plotH) - zeroY > 22.dp.toPx()) {
            zonePaint.color = android.graphics.Color.parseColor("#065F46")
            zonePaint.alpha = 165
            drawContext.canvas.nativeCanvas.drawText(
                "ΔG < 0 Spontaneous",
                padLeft + plotW - 6.dp.toPx(),
                padTop + plotH - 6.dp.toPx(),
                zonePaint
            )
        }

        // Crisp ΔG = 0 horizontal zero reference line
        drawLine(
            color = Color(0xFF334155),
            start = Offset(padLeft, zeroY),
            end = Offset(padLeft + plotW, zeroY),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
        )

        // Axes border lines
        val axisColor = Color(0xFF64748B)
        drawLine(
            color = axisColor,
            start = Offset(padLeft, padTop),
            end = Offset(padLeft, padTop + plotH),
            strokeWidth = 1.1.dp.toPx()
        )
        drawLine(
            color = axisColor,
            start = Offset(padLeft, padTop + plotH),
            end = Offset(padLeft + plotW, padTop + plotH),
            strokeWidth = 1.1.dp.toPx()
        )

        // Linear ΔG(T) line
        val startPt = Offset(mapX(tMinK), mapY(yAtMin).coerceIn(padTop, padTop + plotH))
        val endPt = Offset(mapX(tMaxK), mapY(yAtMax).coerceIn(padTop, padTop + plotH))
        drawLine(
            color = PrimaryPurple,
            start = startPt,
            end = endPt,
            strokeWidth = 2.6.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Crossover temperature Teq marker on zero line (if within visible range)
        val tEqK = result.crossoverTempK
        if (tEqK != null && tEqK in tMinK..tMaxK) {
            val eqX = mapX(tEqK)
            drawCircle(
                color = Color.White,
                radius = 6.dp.toPx(),
                center = Offset(eqX, zeroY)
            )
            drawCircle(
                color = Color(0xFFD97706),
                radius = 4.3.dp.toPx(),
                center = Offset(eqX, zeroY)
            )
            val eqLabelPaint = Paint().apply {
                isAntiAlias = true
                color = android.graphics.Color.parseColor("#B45309")
                textSize = 9.5.sp.toPx()
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = if (eqX > padLeft + plotW * 0.72f) Paint.Align.RIGHT else Paint.Align.LEFT
            }
            val eqOffsetX = if (eqX > padLeft + plotW * 0.72f) -8.dp.toPx() else 8.dp.toPx()
            val eqLabelY = if (zeroY < padTop + 20.dp.toPx()) zeroY + 14.dp.toPx() else zeroY - 8.dp.toPx()
            drawContext.canvas.nativeCanvas.drawText(
                "Tₑq ${String.format(Locale.US, "%.0f", tempUnit.fromKelvin(tEqK))} ${tempUnit.label}",
                eqX + eqOffsetX,
                eqLabelY,
                eqLabelPaint
            )
        }

        // Active temperature T bold dot + label
        val activeX = mapX(result.tempK).coerceIn(padLeft, padLeft + plotW)
        val activeY = mapY(yActive).coerceIn(padTop, padTop + plotH)
        val activeColor = when (result.spontaneity) {
            SpontaneityStatus.SPONTANEOUS -> ScienceEmerald
            SpontaneityStatus.NON_SPONTANEOUS -> Color(0xFFE11D48)
            SpontaneityStatus.EQUILIBRIUM -> Color(0xFFD97706)
        }

        // Vertical dashed guide to active T
        drawLine(
            color = activeColor.copy(alpha = 0.45f),
            start = Offset(activeX, activeY),
            end = Offset(activeX, padTop + plotH),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        )
        drawCircle(
            color = Color.White,
            radius = 7.5.dp.toPx(),
            center = Offset(activeX, activeY)
        )
        drawCircle(
            color = activeColor,
            radius = 5.2.dp.toPx(),
            center = Offset(activeX, activeY)
        )

        val dotLabelPaint = Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = 9.5.sp.toPx()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = if (activeX > padLeft + plotW * 0.65f) Paint.Align.RIGHT else Paint.Align.LEFT
        }
        val dotOffsetX = if (activeX > padLeft + plotW * 0.65f) -10.dp.toPx() else 10.dp.toPx()
        val dotLabelY = if (activeY < padTop + 18.dp.toPx()) activeY + 15.dp.toPx() else activeY - 9.dp.toPx()
        val tDispLabel = "${String.format(Locale.US, "%.0f", tempUnit.fromKelvin(result.tempK))} ${tempUnit.label}"
        drawContext.canvas.nativeCanvas.drawText(
            tDispLabel,
            activeX + dotOffsetX,
            dotLabelY,
            dotLabelPaint
        )
    }
}

private fun formatTick(value: Double): String {
    if (!value.isFinite()) return ""
    val a = abs(value)
    return when {
        a < 0.05 -> "0"
        a >= 100.0 -> String.format(Locale.US, "%.0f", value)
        a >= 10.0 -> String.format(Locale.US, "%.1f", value)
        else -> String.format(Locale.US, "%.2f", value)
    }
}
