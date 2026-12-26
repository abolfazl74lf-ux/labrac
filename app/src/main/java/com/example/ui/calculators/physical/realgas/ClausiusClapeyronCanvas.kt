package com.example.ui.calculators.physical.realgas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Exponential Clausius-Clapeyron P vs. T boiling curve showing both the Normal BP (T1, P1)
 * and the active Vacuum / Operating Point (T2, P2) with dashed drop-lines to both axes.
 */
@Composable
fun VaporPressureCurveCanvas(
    result: CcCalcResult,
    tempUnit: GasTempUnit,
    pressureUnit: CcPressureUnit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    val (tMinK, tMaxK, curvePts) = remember(
        result.t1K, result.t2K, result.p1Mbar, result.deltaHvapKj
    ) {
        val loRef = min(result.t1K, result.t2K)
        val hiRef = max(result.t1K, result.t2K)
        val span = max(40.0, hiRef - loRef)
        val lo = (loRef - span * 0.25).coerceAtLeast(150.0)
        val hi = hiRef + span * 0.16
        val steps = 64
        val pts = ArrayList<Pair<Double, Double>>(steps + 1)
        for (i in 0..steps) {
            val t = lo + (hi - lo) * i / steps
            val p = ClausiusClapeyronEngine.vaporPressureMbarAtT(t, result.t1K, result.p1Mbar, result.deltaHvapKj)
            if (p != null) pts.add(t to p)
        }
        Triple(lo, hi, pts)
    }

    val maxPDisp = remember(curvePts, result.p1Mbar, result.p2Mbar, pressureUnit) {
        val hiMbar = max(
            curvePts.maxOfOrNull { it.second } ?: result.p1Mbar,
            max(result.p1Mbar, result.p2Mbar)
        )
        pressureUnit.fromMbar(hiMbar * 1.08).coerceAtLeast(0.1)
    }

    val tickStyle = remember {
        TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Normal, color = Color(0xFF64748B))
    }
    val ptStyle = remember {
        TextStyle(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = PrimaryPurple)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(215.dp)
    ) {
        val padLeft = 50.dp.toPx()
        val padRight = 14.dp.toPx()
        val padTop = 18.dp.toPx()
        val padBottom = 26.dp.toPx()
        val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
        val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

        val tMinDisp = tempUnit.fromKelvin(tMinK)
        val tMaxDisp = tempUnit.fromKelvin(tMaxK)

        fun xFor(tK: Double): Float {
            val f = ((tK - tMinK) / (tMaxK - tMinK)).coerceIn(0.0, 1.0).toFloat()
            return padLeft + f * plotW
        }

        fun yFor(pMbar: Double): Float {
            val pD = pressureUnit.fromMbar(pMbar)
            val f = (pD / maxPDisp).coerceIn(0.0, 1.0).toFloat()
            return padTop + (1f - f) * plotH
        }

        // Y grid & labels
        for (i in 0..4) {
            val frac = i / 4f
            val y = padTop + frac * plotH
            drawLine(
                color = Color(0xFFE2E8F0),
                start = Offset(padLeft, y),
                end = Offset(padLeft + plotW, y),
                strokeWidth = 1.dp.toPx()
            )
            val v = maxPDisp * (1.0 - frac)
            val layout = textMeasurer.measure(formatCcTick(v), style = tickStyle)
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    (padLeft - layout.size.width - 5.dp.toPx()).coerceAtLeast(0f),
                    y - layout.size.height / 2f
                )
            )
        }

        // X grid & labels
        for (i in 0..4) {
            val frac = i / 4f
            val x = padLeft + frac * plotW
            drawLine(
                color = Color(0xFFF1F5F9),
                start = Offset(x, padTop),
                end = Offset(x, padTop + plotH),
                strokeWidth = 1.dp.toPx()
            )
            val tv = tMinDisp + frac * (tMaxDisp - tMinDisp)
            val layout = textMeasurer.measure(String.format(Locale.US, "%.0f", tv), style = tickStyle)
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    (x - layout.size.width / 2f).coerceIn(padLeft - 4f, size.width - layout.size.width - 2f),
                    padTop + plotH + 6.dp.toPx()
                )
            )
        }

        // Axes border
        drawLine(Color(0xFFCBD5E1), Offset(padLeft, padTop), Offset(padLeft, padTop + plotH), 1.2.dp.toPx())
        drawLine(Color(0xFFCBD5E1), Offset(padLeft, padTop + plotH), Offset(padLeft + plotW, padTop + plotH), 1.2.dp.toPx())

        // Exponential boiling curve
        if (curvePts.size >= 2) {
            val path = Path().apply {
                curvePts.forEachIndexed { idx, (t, p) ->
                    val x = xFor(t)
                    val y = yFor(p)
                    if (idx == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(
                path = path,
                color = ScienceTeal,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        val dash = PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f)

        // Normal BP point (T1, P1)
        val x1 = xFor(result.t1K)
        val y1 = yFor(result.p1Mbar)
        drawLine(ScienceEmerald.copy(alpha = 0.55f), Offset(x1, y1), Offset(x1, padTop + plotH), 1.dp.toPx(), pathEffect = dash)
        drawLine(ScienceEmerald.copy(alpha = 0.55f), Offset(padLeft, y1), Offset(x1, y1), 1.dp.toPx(), pathEffect = dash)
        drawCircle(Color.White, 5.5.dp.toPx(), Offset(x1, y1))
        drawCircle(ScienceEmerald, 4.dp.toPx(), Offset(x1, y1))

        val bpLbl = "BP (${formatCcTick(tempUnit.fromKelvin(result.t1K))}${tempUnit.label})"
        val bpLayout = textMeasurer.measure(bpLbl, style = ptStyle.copy(color = ScienceEmerald))
        val bpX = (x1 - bpLayout.size.width / 2f).coerceIn(padLeft + 2f, size.width - bpLayout.size.width - 2f)
        drawText(bpLayout, topLeft = Offset(bpX, (y1 - bpLayout.size.height - 6.dp.toPx()).coerceAtLeast(2f)))

        // Vacuum / Operating point (T2, P2)
        val x2 = xFor(result.t2K)
        val y2 = yFor(result.p2Mbar)
        drawLine(PrimaryPurple.copy(alpha = 0.6f), Offset(x2, y2), Offset(x2, padTop + plotH), 1.2.dp.toPx(), pathEffect = dash)
        drawLine(PrimaryPurple.copy(alpha = 0.6f), Offset(padLeft, y2), Offset(x2, y2), 1.2.dp.toPx(), pathEffect = dash)
        drawCircle(Color.White, 6.5.dp.toPx(), Offset(x2, y2))
        drawCircle(PrimaryPurple, 4.5.dp.toPx(), Offset(x2, y2))

        val opLbl = "T₂: ${formatCcTick(tempUnit.fromKelvin(result.t2K))}${tempUnit.label}"
        val opLayout = textMeasurer.measure(opLbl, style = ptStyle.copy(color = PrimaryPurple))
        val opX = if (x2 + opLayout.size.width + 10.dp.toPx() < size.width) {
            x2 + 8.dp.toPx()
        } else {
            (x2 - opLayout.size.width - 8.dp.toPx()).coerceAtLeast(padLeft + 2f)
        }
        val opY = (y2 - opLayout.size.height - 6.dp.toPx()).coerceIn(padTop, padTop + plotH - opLayout.size.height)
        drawText(opLayout, topLeft = Offset(opX, opY))
    }
}

/**
 * Linear Clausius-Clapeyron plot (ln P vs 1000/T) with experimental points and OLS fit line.
 */
@Composable
fun ClausiusOlsPlotCanvas(
    fit: CcFitResult,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    val (xMin, xMax, yMin, yMax) = remember(fit) {
        val rawXMin = fit.points.minOf { it.invT1000 }
        val rawXMax = fit.points.maxOf { it.invT1000 }
        val rawYMin = fit.points.minOf { it.lnP }
        val rawYMax = fit.points.maxOf { it.lnP }
        val dx = (rawXMax - rawXMin).coerceAtLeast(0.05)
        val dy = (rawYMax - rawYMin).coerceAtLeast(0.2)
        listOf(rawXMin - dx * 0.12, rawXMax + dx * 0.12, rawYMin - dy * 0.14, rawYMax + dy * 0.14)
    }

    val tickStyle = remember {
        TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Normal, color = Color(0xFF64748B))
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
    ) {
        val padLeft = 44.dp.toPx()
        val padRight = 14.dp.toPx()
        val padTop = 14.dp.toPx()
        val padBottom = 26.dp.toPx()
        val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
        val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

        fun xFor(invT1000: Double): Float =
            padLeft + (((invT1000 - xMin) / (xMax - xMin)).coerceIn(0.0, 1.0)).toFloat() * plotW

        fun yFor(lnP: Double): Float =
            padTop + (1f - (((lnP - yMin) / (yMax - yMin)).coerceIn(0.0, 1.0)).toFloat()) * plotH

        for (i in 0..4) {
            val frac = i / 4f
            val y = padTop + frac * plotH
            drawLine(Color(0xFFE2E8F0), Offset(padLeft, y), Offset(padLeft + plotW, y), 1.dp.toPx())
            val yVal = yMax - frac * (yMax - yMin)
            val layout = textMeasurer.measure(String.format(Locale.US, "%.2f", yVal), style = tickStyle)
            drawText(layout, topLeft = Offset((padLeft - layout.size.width - 5.dp.toPx()).coerceAtLeast(0f), y - layout.size.height / 2f))

            val x = padLeft + frac * plotW
            drawLine(Color(0xFFF1F5F9), Offset(x, padTop), Offset(x, padTop + plotH), 1.dp.toPx())
            val xVal = xMin + frac * (xMax - xMin)
            val xLayout = textMeasurer.measure(String.format(Locale.US, "%.2f", xVal), style = tickStyle)
            drawText(
                xLayout,
                topLeft = Offset(
                    (x - xLayout.size.width / 2f).coerceIn(padLeft - 4f, size.width - xLayout.size.width - 2f),
                    padTop + plotH + 6.dp.toPx()
                )
            )
        }

        drawLine(Color(0xFFCBD5E1), Offset(padLeft, padTop), Offset(padLeft, padTop + plotH), 1.2.dp.toPx())
        drawLine(Color(0xFFCBD5E1), Offset(padLeft, padTop + plotH), Offset(padLeft + plotW, padTop + plotH), 1.2.dp.toPx())

        // OLS fit line: ln P = slope * (1/T) + intercept = (slope/1000) * (1000/T) + intercept
        val yAtMin = (fit.slopePerK / 1000.0) * xMin + fit.intercept
        val yAtMax = (fit.slopePerK / 1000.0) * xMax + fit.intercept
        drawLine(
            color = PrimaryPurple,
            start = Offset(xFor(xMin), yFor(yAtMin)),
            end = Offset(xFor(xMax), yFor(yAtMax)),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Experimental points
        fit.points.forEach { pt ->
            val cx = xFor(pt.invT1000)
            val cy = yFor(pt.lnP)
            drawCircle(Color.White, 5.5.dp.toPx(), Offset(cx, cy))
            drawCircle(ScienceTeal, 4.dp.toPx(), Offset(cx, cy))
            drawCircle(TextDark.copy(alpha = 0.25f), 5.5.dp.toPx(), Offset(cx, cy), style = Stroke(1.dp.toPx()))
        }
    }
}

private fun formatCcTick(value: Double): String {
    val a = abs(value)
    return when {
        a >= 100.0 -> String.format(Locale.US, "%.0f", value)
        a >= 10.0 -> String.format(Locale.US, "%.1f", value)
        a >= 1.0 -> String.format(Locale.US, "%.2f", value)
        else -> String.format(Locale.US, "%.2f", value)
    }
}
