package com.example.ui.calculators.physical.colligative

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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * Interactive P–x–y binary ideal solution phase diagram:
 * - Straight Bubble-Point (Liquid x_A) line
 * - Curved Dew-Point (Vapor y_A) curve
 * - Subtle shaded two-phase VLE lens between them
 * - Horizontal dashed tie-line at P_total connecting (x_A, P_total) to (y_A, P_total)
 */
@Composable
fun RaoultPhaseDiagramCanvas(
    result: BinaryRaoultResult,
    pressureUnit: ColligativePressureUnit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(235.dp)
            .testTag("raoult_pxy_canvas")
    ) {
        val padLeft = 52.dp.toPx()
        val padRight = 18.dp.toPx()
        val padTop = 18.dp.toPx()
        val padBottom = 30.dp.toPx()
        val plotW = max(1f, size.width - padLeft - padRight)
        val plotH = max(1f, size.height - padTop - padBottom)

        val pMin = 0.0
        val pPeak = max(result.pA0, result.pB0)
        val pMax = max(pPeak * 1.15, if (pressureUnit == ColligativePressureUnit.ATM || pressureUnit == ColligativePressureUnit.BAR) 0.1 else 10.0)
        val pSpan = max(pMax - pMin, 1e-6)

        fun mapX(z: Double): Float = padLeft + (z.coerceIn(0.0, 1.0) * plotW).toFloat()
        fun mapY(p: Double): Float = padTop + plotH - (((p - pMin) / pSpan) * plotH).toFloat()

        // Clean plot background
        drawRect(
            color = Color(0xFFF8FAFC),
            topLeft = Offset(padLeft, padTop),
            size = Size(plotW, plotH)
        )

        val gridColor = Color(0xFFCBD5E1).copy(alpha = 0.58f)
        val textPaint = Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#475569")
            textSize = 10.sp.toPx()
            typeface = Typeface.DEFAULT
        }

        // Y-axis ticks & horizontal gridlines
        val yTicks = 4
        for (i in 0..yTicks) {
            val pVal = pMin + (i / yTicks.toDouble()) * pSpan
            val py = mapY(pVal)
            drawLine(
                color = gridColor,
                start = Offset(padLeft, py),
                end = Offset(padLeft + plotW, py),
                strokeWidth = 0.9.dp.toPx()
            )
            textPaint.textAlign = Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(
                formatPressureTick(pVal),
                padLeft - 6.dp.toPx(),
                py + 3.5.dp.toPx(),
                textPaint
            )
        }

        // X-axis ticks (0.0 to 1.0) & vertical gridlines
        val xTicks = 5
        for (i in 0..xTicks) {
            val z = i / xTicks.toDouble()
            val px = mapX(z)
            drawLine(
                color = gridColor,
                start = Offset(px, padTop),
                end = Offset(px, padTop + plotH),
                strokeWidth = 0.9.dp.toPx()
            )
            textPaint.textAlign = Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.1f", z),
                px,
                padTop + plotH + 16.dp.toPx(),
                textPaint
            )
        }

        // Soft shaded VLE lens between bubble-point and dew-point curves
        val steps = 60
        val lensPath = Path()
        for (i in 0..steps) {
            val x = i / steps.toDouble()
            val pBubble = x * result.pA0 + (1.0 - x) * result.pB0
            val px = mapX(x)
            val py = mapY(pBubble)
            if (i == 0) lensPath.moveTo(px, py) else lensPath.lineTo(px, py)
        }
        for (i in steps downTo 0) {
            val y = i / steps.toDouble()
            val pDew = ColligativeEngine.dewPointPressure(result.pA0, result.pB0, y)
            lensPath.lineTo(mapX(y), mapY(pDew))
        }
        lensPath.close()
        drawPath(
            path = lensPath,
            color = PrimaryPurple.copy(alpha = 0.11f)
        )

        // Axes borders
        val axisColor = Color(0xFF64748B)
        drawLine(axisColor, Offset(padLeft, padTop), Offset(padLeft, padTop + plotH), strokeWidth = 1.1.dp.toPx())
        drawLine(axisColor, Offset(padLeft, padTop + plotH), Offset(padLeft + plotW, padTop + plotH), strokeWidth = 1.1.dp.toPx())

        // Dew-point curve (Vapor y_A)
        val dewPath = Path()
        for (i in 0..steps) {
            val y = i / steps.toDouble()
            val pDew = ColligativeEngine.dewPointPressure(result.pA0, result.pB0, y)
            val px = mapX(y)
            val py = mapY(pDew)
            if (i == 0) dewPath.moveTo(px, py) else dewPath.lineTo(px, py)
        }
        drawPath(
            path = dewPath,
            color = ScienceTeal,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
        )

        // Bubble-point straight line (Liquid x_A)
        drawLine(
            color = PrimaryPurple,
            start = Offset(mapX(0.0), mapY(result.pB0)),
            end = Offset(mapX(1.0), mapY(result.pA0)),
            strokeWidth = 2.6.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Horizontal dashed tie-line at P_total connecting liquid (xA, P) to vapor (yA, P)
        val pyTotal = mapY(result.pTotal)
        val pxLiquid = mapX(result.xA)
        val pxVapor = mapX(result.yA)

        drawLine(
            color = Color(0xFF334155),
            start = Offset(pxLiquid, pyTotal),
            end = Offset(pxVapor, pyTotal),
            strokeWidth = 1.8.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), 0f)
        )
        // Vertical drop guides to X-axis
        drawLine(
            color = PrimaryPurple.copy(alpha = 0.45f),
            start = Offset(pxLiquid, pyTotal),
            end = Offset(pxLiquid, padTop + plotH),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
        )
        drawLine(
            color = ScienceTeal.copy(alpha = 0.45f),
            start = Offset(pxVapor, pyTotal),
            end = Offset(pxVapor, padTop + plotH),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
        )

        // Liquid dot (x_A, P_total)
        drawCircle(color = Color.White, radius = 6.5.dp.toPx(), center = Offset(pxLiquid, pyTotal))
        drawCircle(color = PrimaryPurple, radius = 4.8.dp.toPx(), center = Offset(pxLiquid, pyTotal))

        // Vapor dot (y_A, P_total)
        drawCircle(color = Color.White, radius = 6.5.dp.toPx(), center = Offset(pxVapor, pyTotal))
        drawCircle(color = ScienceEmerald, radius = 4.8.dp.toPx(), center = Offset(pxVapor, pyTotal))

        // Crisp compact callout labels
        val labelPaint = Paint().apply {
            isAntiAlias = true
            textSize = 9.5.sp.toPx()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val liquidLabelY = if (pyTotal < padTop + 20.dp.toPx()) pyTotal + 15.dp.toPx() else pyTotal - 9.dp.toPx()
        val vaporLabelY = if (abs(pxVapor - pxLiquid) < 42.dp.toPx()) {
            if (pyTotal > padTop + plotH - 22.dp.toPx()) pyTotal - 20.dp.toPx() else pyTotal + 16.dp.toPx()
        } else {
            liquidLabelY
        }

        labelPaint.color = android.graphics.Color.parseColor("#5B21B6")
        labelPaint.textAlign = if (pxLiquid > padLeft + plotW * 0.72f) Paint.Align.RIGHT else Paint.Align.LEFT
        val ldx = if (pxLiquid > padLeft + plotW * 0.72f) -8.dp.toPx() else 8.dp.toPx()
        drawContext.canvas.nativeCanvas.drawText(
            "x_A=${String.format(Locale.US, "%.2f", result.xA)}",
            pxLiquid + ldx,
            liquidLabelY,
            labelPaint
        )

        labelPaint.color = android.graphics.Color.parseColor("#047857")
        labelPaint.textAlign = if (pxVapor > padLeft + plotW * 0.72f) Paint.Align.RIGHT else Paint.Align.LEFT
        val vdx = if (pxVapor > padLeft + plotW * 0.72f) -8.dp.toPx() else 8.dp.toPx()
        drawContext.canvas.nativeCanvas.drawText(
            "y_A=${String.format(Locale.US, "%.2f", result.yA)}",
            pxVapor + vdx,
            vaporLabelY,
            labelPaint
        )

        // Pure component endpoint markers labels (P_B° on left, P_A° on right)
        val regionPaint = Paint().apply {
            isAntiAlias = true
            textSize = 9.sp.toPx()
            color = android.graphics.Color.parseColor("#64748B")
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        drawContext.canvas.nativeCanvas.drawText("Liquid", padLeft + 8.dp.toPx(), padTop + 13.dp.toPx(), regionPaint)
        regionPaint.textAlign = Paint.Align.RIGHT
        drawContext.canvas.nativeCanvas.drawText("Vapor", padLeft + plotW - 8.dp.toPx(), padTop + plotH - 8.dp.toPx(), regionPaint)
    }
}

private fun formatPressureTick(value: Double): String {
    if (!value.isFinite()) return ""
    val a = abs(value)
    return when {
        a < 0.0005 -> "0"
        a >= 100.0 -> String.format(Locale.US, "%.0f", value)
        a >= 10.0 -> String.format(Locale.US, "%.1f", value)
        a >= 1.0 -> String.format(Locale.US, "%.2f", value)
        else -> String.format(Locale.US, "%.3f", value)
    }
}
