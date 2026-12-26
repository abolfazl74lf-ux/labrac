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
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Live P–V Isotherm Canvas comparing the Real Van der Waals curve (solid purple)
 * against the Ideal Gas curve (dashed teal) around the current operating volume V.
 */
@Composable
fun VdwIsothermCanvas(
    result: VdwResult,
    volumeUnit: GasVolumeUnit,
    pressureUnit: GasPressureUnit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    val (vMinL, vMaxL, realPts, idealPts) = remember(
        result.nMol, result.vLiters, result.tKelvin, result.a, result.b
    ) {
        val safeFloor = max(result.vLiters * 0.4, result.nMol * result.b * 1.15)
        val lo = min(safeFloor, result.vLiters * 0.92).coerceAtLeast(result.nMol * result.b * 1.05)
        val hi = max(result.vLiters * 3.0, lo * 1.8)
        val steps = 70
        val rList = ArrayList<Pair<Double, Double>>(steps + 1)
        val iList = ArrayList<Pair<Double, Double>>(steps + 1)
        for (idx in 0..steps) {
            val v = lo + (hi - lo) * idx / steps
            val pr = RealGasesEngine.pressureAtVolumeBar(result.nMol, v, result.tKelvin, result.a, result.b)
            val pi = RealGasesEngine.idealPressureAtVolumeBar(result.nMol, v, result.tKelvin)
            if (pr != null) rList.add(v to pr)
            iList.add(v to pi)
        }
        Quad(lo, hi, rList, iList)
    }

    val (pMinDisp, pMaxDisp) = remember(realPts, idealPts, result.pRealBar, pressureUnit) {
        val allBar = buildList {
            realPts.forEach { add(it.second) }
            idealPts.forEach { add(it.second) }
            add(result.pRealBar)
            add(result.pIdealBar)
        }
        val rawLo = allBar.minOrNull() ?: 0.0
        val rawHi = allBar.maxOrNull() ?: 10.0
        val loDisp = pressureUnit.fromBar(min(0.0, rawLo))
        val hiDisp = pressureUnit.fromBar(max(rawHi, 0.1))
        val span = (hiDisp - loDisp).coerceAtLeast(0.5)
        (loDisp - span * 0.04) to (hiDisp + span * 0.12)
    }

    val tickStyle = remember {
        TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Normal, color = Color(0xFF64748B))
    }
    val pointStyle = remember {
        TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PrimaryPurple)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
    ) {
        val padLeft = 48.dp.toPx()
        val padRight = 14.dp.toPx()
        val padTop = 16.dp.toPx()
        val padBottom = 26.dp.toPx()
        val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
        val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

        val vMinDisp = volumeUnit.fromLiters(vMinL)
        val vMaxDisp = volumeUnit.fromLiters(vMaxL)

        fun xFor(vL: Double): Float {
            val f = ((vL - vMinL) / (vMaxL - vMinL)).coerceIn(0.0, 1.0).toFloat()
            return padLeft + f * plotW
        }

        fun yFor(pBar: Double): Float {
            val pD = pressureUnit.fromBar(pBar)
            val f = ((pD - pMinDisp) / (pMaxDisp - pMinDisp)).coerceIn(0.0, 1.0).toFloat()
            return padTop + (1f - f) * plotH
        }

        // Horizontal gridlines & Y ticks
        val ySteps = 4
        for (i in 0..ySteps) {
            val frac = i / ySteps.toFloat()
            val y = padTop + frac * plotH
            drawLine(
                color = Color(0xFFE2E8F0),
                start = Offset(padLeft, y),
                end = Offset(padLeft + plotW, y),
                strokeWidth = 1.dp.toPx()
            )
            val pVal = pMaxDisp - frac * (pMaxDisp - pMinDisp)
            val lbl = formatAxisTick(pVal)
            val layout = textMeasurer.measure(lbl, style = tickStyle)
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    (padLeft - layout.size.width - 5.dp.toPx()).coerceAtLeast(0f),
                    y - layout.size.height / 2f
                )
            )
        }

        // Vertical gridlines & X ticks
        val xSteps = 4
        for (i in 0..xSteps) {
            val frac = i / xSteps.toFloat()
            val x = padLeft + frac * plotW
            drawLine(
                color = Color(0xFFF1F5F9),
                start = Offset(x, padTop),
                end = Offset(x, padTop + plotH),
                strokeWidth = 1.dp.toPx()
            )
            val vVal = vMinDisp + frac * (vMaxDisp - vMinDisp)
            val lbl = formatAxisTick(vVal)
            val layout = textMeasurer.measure(lbl, style = tickStyle)
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    (x - layout.size.width / 2f).coerceIn(padLeft - 4f, size.width - layout.size.width - 2f),
                    padTop + plotH + 6.dp.toPx()
                )
            )
        }

        // Zero pressure baseline if inside range
        if (pMinDisp < 0.0 && pMaxDisp > 0.0) {
            val y0 = yFor(0.0)
            drawLine(
                color = Color(0xFF94A3B8),
                start = Offset(padLeft, y0),
                end = Offset(padLeft + plotW, y0),
                strokeWidth = 1.2.dp.toPx()
            )
        }

        // Axes border
        drawLine(
            color = Color(0xFFCBD5E1),
            start = Offset(padLeft, padTop),
            end = Offset(padLeft, padTop + plotH),
            strokeWidth = 1.2.dp.toPx()
        )
        drawLine(
            color = Color(0xFFCBD5E1),
            start = Offset(padLeft, padTop + plotH),
            end = Offset(padLeft + plotW, padTop + plotH),
            strokeWidth = 1.2.dp.toPx()
        )

        // Ideal gas dashed curve
        if (idealPts.size >= 2) {
            val idealPath = Path().apply {
                idealPts.forEachIndexed { idx, (v, p) ->
                    val x = xFor(v)
                    val y = yFor(p)
                    if (idx == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(
                path = idealPath,
                color = ScienceTeal.copy(alpha = 0.85f),
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )
            )
        }

        // Real Van der Waals solid purple curve
        if (realPts.size >= 2) {
            val realPath = Path().apply {
                realPts.forEachIndexed { idx, (v, p) ->
                    val x = xFor(v)
                    val y = yFor(p)
                    if (idx == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(
                path = realPath,
                color = PrimaryPurple,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Operating point (V, P_real) crosshair & marker
        val opX = xFor(result.vLiters)
        val opY = yFor(result.pRealBar)
        drawLine(
            color = PrimaryPurple.copy(alpha = 0.35f),
            start = Offset(opX, padTop),
            end = Offset(opX, padTop + plotH),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        )
        drawCircle(color = Color.White, radius = 6.5.dp.toPx(), center = Offset(opX, opY))
        drawCircle(color = PrimaryPurple, radius = 4.5.dp.toPx(), center = Offset(opX, opY))

        val vDisp = volumeUnit.fromLiters(result.vLiters)
        val pDisp = pressureUnit.fromBar(result.pRealBar)
        val opLabel = "(${formatAxisTick(vDisp)} ${volumeUnit.label}, ${formatAxisTick(pDisp)} ${pressureUnit.label})"
        val opLayout = textMeasurer.measure(opLabel, style = pointStyle)
        val labelX = if (opX + opLayout.size.width + 10.dp.toPx() < size.width) {
            opX + 8.dp.toPx()
        } else {
            (opX - opLayout.size.width - 8.dp.toPx()).coerceAtLeast(padLeft + 2f)
        }
        val labelY = (opY - opLayout.size.height - 6.dp.toPx()).coerceIn(padTop, padTop + plotH - opLayout.size.height)
        drawText(
            textLayoutResult = opLayout,
            topLeft = Offset(labelX, labelY)
        )
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

private fun formatAxisTick(value: Double): String {
    val a = kotlin.math.abs(value)
    return when {
        a >= 1000.0 -> String.format(Locale.US, "%.0f", value)
        a >= 100.0 -> String.format(Locale.US, "%.0f", value)
        a >= 10.0 -> String.format(Locale.US, "%.1f", value)
        a >= 1.0 -> String.format(Locale.US, "%.2f", value)
        else -> String.format(Locale.US, "%.2f", value)
    }
}
