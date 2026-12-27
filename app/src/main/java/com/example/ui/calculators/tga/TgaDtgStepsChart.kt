package com.example.ui.calculators.tga

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val TgaCurvePurple = Color(0xFF6D28D9)
private val DtgPosTeal = Color(0xFF0F766E)
private val DtgDownCoral = Color(0xFFDC2626)
private val AshSlate = Color(0xFF475569)

private val StepBandPalette = listOf(
    Color(0xFF0F766E), // Teal
    Color(0xFFD97706), // Amber
    Color(0xFF2563EB), // Blue
    Color(0xFFC026D3), // Magenta
    Color(0xFF059669), // Emerald
    Color(0xFFDC2626)  // Coral
)

fun tgaStepAccentColor(index: Int): Color =
    StepBandPalette[index % StepBandPalette.size]

/**
 * Interactive dual-axis TGA + DTG thermogram rendered with Jetpack Compose Canvas:
 * - Left Y-axis (Purple): Weight (%)
 * - Right Y-axis (Teal/Coral): DTG (%/°C or %/min per active convention)
 * - Alternating pastel step bands [T_start, T_end] with S1, S2, S3 badges
 * - Dashed T_max vertical markers & ISO 11358 T_onset tangent intersections
 * - Horizontal dashed residual/ash baseline indicator
 */
@Composable
fun TgaDualAxisChart(
    result: TgaAnalysisResult,
    convention: TgaDtgConvention,
    showTga: Boolean,
    showDtg: Boolean,
    showStepShading: Boolean,
    showOnsetLines: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val grid = result.gridPoints
    val dtgAccent = if (convention == TgaDtgConvention.POS_DW_DT) DtgDownCoral else DtgPosTeal

    val leftAxisPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TgaCurvePurple.toArgb()
            textSize = with(density) { 8.5.sp.toPx() }
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val rightAxisPaint = remember(density, dtgAccent) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dtgAccent.toArgb()
            textSize = with(density) { 8.5.sp.toPx() }
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val xAxisPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(51, 65, 85)
            textSize = with(density) { 8.5.sp.toPx() }
            textAlign = Paint.Align.CENTER
        }
    }
    val badgeTextPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = with(density) { 8.sp.toPx() }
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val ashLabelPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AshSlate.toArgb()
            textSize = with(density) { 8.sp.toPx() }
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .testTag("tga_dual_axis_chart")
    ) {
        if (grid.size < 2) return@Canvas

        val padL = 42.dp.toPx()
        val padR = 46.dp.toPx()
        val padT = 26.dp.toPx()
        val padB = 34.dp.toPx()
        val plotW = (size.width - padL - padR).coerceAtLeast(1f)
        val plotH = (size.height - padT - padB).coerceAtLeast(1f)
        val left = padL
        val top = padT
        val right = padL + plotW
        val bottom = padT + plotH

        val tMin = grid.first().temperatureC
        val tMax = grid.last().temperatureC.coerceAtLeast(tMin + 1.0)
        val tSpan = tMax - tMin

        val wMin = 0.0
        val wMax = max(100.0, (grid.maxOfOrNull { it.smoothedWeightPct } ?: 100.0) * 1.03)
        val wSpan = (wMax - wMin).coerceAtLeast(1.0)

        val dtgValues = grid.map { it.dtgValue(convention) }
        val dtgRawMin = dtgValues.minOrNull() ?: 0.0
        val dtgRawMax = dtgValues.maxOrNull() ?: 1.0
        val dtgMin: Double
        val dtgMax: Double
        if (convention == TgaDtgConvention.POS_DW_DT) {
            dtgMax = max(0.05, dtgRawMax * 1.15)
            dtgMin = min(-0.05, dtgRawMin * 1.18)
        } else {
            dtgMin = min(0.0, dtgRawMin * 1.1)
            dtgMax = max(0.05, dtgRawMax * 1.18)
        }
        val dtgSpan = (dtgMax - dtgMin).coerceAtLeast(1e-4)

        fun tx(t: Double): Float = (left + ((t - tMin) / tSpan).toFloat() * plotW).coerceIn(left, right)
        fun wy(w: Double): Float = (bottom - ((w - wMin) / wSpan).toFloat() * plotH).coerceIn(top, bottom)
        fun dy(d: Double): Float = (bottom - ((d - dtgMin) / dtgSpan).toFloat() * plotH).coerceIn(top, bottom)

        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))
        val lightDash = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))

        // 1. Step Shading Bands (alternating translucent pastel spans + S1/S2/S3 badges)
        if (showStepShading) {
            result.steps.forEachIndexed { idx, step ->
                val accent = tgaStepAccentColor(idx)
                val x1 = tx(step.tStartC)
                val x2 = tx(step.tEndC)
                val bandW = (x2 - x1).coerceAtLeast(2f)
                drawRect(
                    color = accent.copy(alpha = if (idx % 2 == 0) 0.09f else 0.14f),
                    topLeft = Offset(x1, top),
                    size = Size(bandW, plotH)
                )
                // Step badge at top
                val bx = (x1 + x2) / 2f
                val by = top - 11.dp.toPx()
                val badgeLbl = "S${idx + 1}"
                val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent.toArgb() }
                val bw = 20.dp.toPx()
                val bh = 14.dp.toPx()
                drawContext.canvas.nativeCanvas.drawRoundRect(
                    bx - bw / 2f, by - bh / 2f, bx + bw / 2f, by + bh / 2f,
                    4.dp.toPx(), 4.dp.toPx(), pillPaint
                )
                drawContext.canvas.nativeCanvas.drawText(badgeLbl, bx, by + 3.dp.toPx(), badgeTextPaint)
            }
        }

        // 2. Grid lines & axis ticks
        for (i in 0..4) {
            val f = i / 4.0
            val yPos = bottom - f.toFloat() * plotH
            if (i in 1..3) {
                drawLine(Color(0xFFE2E8F0), Offset(left, yPos), Offset(right, yPos), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            }
            // Left Y (Weight %)
            val wVal = wMin + f * wSpan
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.0f", wVal),
                left - 6.dp.toPx(),
                yPos + 3.dp.toPx(),
                leftAxisPaint
            )
            // Right Y (DTG)
            val dVal = dtgMin + f * dtgSpan
            val dFmt = if (convention == TgaDtgConvention.NEG_DW_DT_MIN || abs(dtgSpan) >= 10.0) {
                String.format(Locale.US, "%.1f", dVal)
            } else {
                String.format(Locale.US, "%.2f", dVal)
            }
            drawContext.canvas.nativeCanvas.drawText(
                dFmt,
                right + 6.dp.toPx(),
                yPos + 3.dp.toPx(),
                rightAxisPaint
            )
        }

        for (i in 0..5) {
            val f = i / 5.0
            val tVal = tMin + f * tSpan
            val xPos = tx(tVal)
            drawLine(Color(0xFF334155), Offset(xPos, bottom), Offset(xPos, bottom + 4.dp.toPx()), strokeWidth = 1.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.0f", tVal),
                xPos,
                bottom + 15.dp.toPx(),
                xAxisPaint
            )
        }

        // 3. Plot Border Box
        drawRect(
            color = Color(0xFF334155),
            topLeft = Offset(left, top),
            size = Size(plotW, plotH),
            style = Stroke(width = 1.2f.dp.toPx())
        )

        // 4. Residual / Ash Horizontal Dashed Indicator
        result.residualPct?.let { resPct ->
            val ry = wy(resPct)
            drawLine(AshSlate.copy(alpha = 0.72f), Offset(left, ry), Offset(right, ry), strokeWidth = 1.2f.dp.toPx(), pathEffect = dash)
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "Ash %.1f%%", resPct),
                right - 4.dp.toPx(),
                (ry - 4.dp.toPx()).coerceAtLeast(top + 10.dp.toPx()),
                ashLabelPaint
            )
        }

        // 5. DTG Curve (Filled + Stroked)
        if (showDtg) {
            val zeroY = dy(0.0)
            val dtgStroke = Path()
            val dtgFill = Path()
            grid.forEachIndexed { idx, pt ->
                val x = tx(pt.temperatureC)
                val y = dy(pt.dtgValue(convention))
                if (idx == 0) {
                    dtgStroke.moveTo(x, y)
                    dtgFill.moveTo(x, zeroY)
                    dtgFill.lineTo(x, y)
                } else {
                    dtgStroke.lineTo(x, y)
                    dtgFill.lineTo(x, y)
                }
            }
            dtgFill.lineTo(tx(grid.last().temperatureC), zeroY)
            dtgFill.close()
            drawPath(dtgFill, dtgAccent.copy(alpha = 0.14f))
            drawPath(
                dtgStroke,
                dtgAccent,
                style = Stroke(width = 1.9f.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
            )
        }

        // 6. TGA Curve (Crisp solid purple)
        if (showTga) {
            val tgaStroke = Path()
            grid.forEachIndexed { idx, pt ->
                val x = tx(pt.temperatureC)
                val y = wy(pt.smoothedWeightPct)
                if (idx == 0) tgaStroke.moveTo(x, y) else tgaStroke.lineTo(x, y)
            }
            drawPath(
                tgaStroke,
                TgaCurvePurple,
                style = Stroke(width = 2.4f.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
            )
        }

        // 7. Dashed vertical T_max markers & ISO 11358 T_onset tangent intersections
        result.steps.forEachIndexed { idx, step ->
            val accent = tgaStepAccentColor(idx)
            val peakX = tx(step.tPeakC)
            drawLine(
                color = accent.copy(alpha = 0.72f),
                start = Offset(peakX, top),
                end = Offset(peakX, bottom),
                strokeWidth = 1.2f.dp.toPx(),
                pathEffect = lightDash
            )

            if (showOnsetLines && showTga) {
                val onsetX = tx(step.tOnsetC)
                val onsetY = wy(step.startWeightPct)
                // Horizontal/pre-step baseline extension toward onset
                val startX = tx(step.tStartC)
                drawLine(
                    color = accent.copy(alpha = 0.90f),
                    start = Offset(startX, onsetY),
                    end = Offset(min(right, onsetX + 16.dp.toPx()), onsetY),
                    strokeWidth = 1.2f.dp.toPx(),
                    pathEffect = lightDash
                )
                // Inflection tangent through peak down toward end weight
                val midW = (step.startWeightPct + step.endWeightPct) * 0.5
                val dxW = if (step.maxRatePerC > 1e-4) (step.startWeightPct - midW) / step.maxRatePerC else 10.0
                val tangentEndX = tx(step.tOnsetC + dxW)
                val tangentEndY = wy(midW)
                drawLine(
                    color = accent.copy(alpha = 0.90f),
                    start = Offset(onsetX, onsetY),
                    end = Offset(tangentEndX, tangentEndY),
                    strokeWidth = 1.2f.dp.toPx(),
                    pathEffect = lightDash
                )
                // Crisp onset dot marker
                drawCircle(Color.White, radius = 4.5.dp.toPx(), center = Offset(onsetX, onsetY))
                drawCircle(accent, radius = 3.0.dp.toPx(), center = Offset(onsetX, onsetY))
            }
        }

        // 8. Axis Titles
        drawContext.canvas.nativeCanvas.drawText(
            "Temperature (°C)",
            (left + right) / 2f,
            size.height - 6.dp.toPx(),
            xAxisPaint
        )

        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(-90f, 12.dp.toPx(), (top + bottom) / 2f)
        val leftTitle = Paint(leftAxisPaint).apply { textAlign = Paint.Align.CENTER }
        drawContext.canvas.nativeCanvas.drawText("Weight (%)", 12.dp.toPx(), (top + bottom) / 2f + 3.dp.toPx(), leftTitle)
        drawContext.canvas.nativeCanvas.restore()

        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(90f, size.width - 10.dp.toPx(), (top + bottom) / 2f)
        val rightTitle = Paint(rightAxisPaint).apply { textAlign = Paint.Align.CENTER }
        drawContext.canvas.nativeCanvas.drawText(convention.axisTitle, size.width - 10.dp.toPx(), (top + bottom) / 2f + 3.dp.toPx(), rightTitle)
        drawContext.canvas.nativeCanvas.restore()
    }
}
