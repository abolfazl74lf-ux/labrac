package com.example.ui.calculators.pka

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val SpeciationBg = Color(0xFF0F172A)
private val SpeciationBorder = Color(0xFF334155)
private val Alpha0Color = Color(0xFF22D3EE) // Cyan / Teal for protonated HA (or BH⁺)
private val Alpha1Color = Color(0xFFF59E0B) // Amber / Coral for deprotonated A⁻ (or B)
private val AxisTickColor = Color(0xFF94A3B8)
private val GridLineColor = Color(0xFF334155)
private val MarkerColor = Color(0xFF10B981)

/**
 * Compact live speciation distribution chart (α₀ and α₁ vs pH 0..14).
 * Shared inside the Results card across all 4 pKa determination tabs.
 */
@Composable
fun PKaSpeciationChart(
    pKa: Double,
    protonatedLabel: String = "HA",
    deprotonatedLabel: String = "A⁻",
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tickPaint = remember(density) {
        Paint().apply {
            isAntiAlias = true
            color = AxisTickColor.toArgb()
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
    }
    val markerLabelPaint = remember(density) {
        Paint().apply {
            isAntiAlias = true
            color = SpeciationBg.toArgb()
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    val pKaInRange = pKa.isFinite() && pKa in 0.0..14.0

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SpeciationBg,
        border = BorderStroke(1.dp, SpeciationBorder.copy(alpha = 0.85f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pka_speciation_chart")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Header & compact legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Speciation Curve (α₀ / α₁)",
                    color = Color(0xFFE2E8F0),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(color = Alpha0Color, label = "$protonatedLabel (α₀)")
                    LegendDot(color = Alpha1Color, label = "$deprotonatedLabel (α₁)")
                }
            }

            Spacer(Modifier.height(2.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
            ) {
                val padLeft = 34.dp.toPx()
                val padRight = 10.dp.toPx()
                val padTop = 18.dp.toPx()
                val padBottom = 20.dp.toPx()

                val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
                val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

                fun xForPh(ph: Double): Float = padLeft + ((ph / 14.0).toFloat() * plotW)
                fun yForAlpha(alpha: Double): Float = padTop + plotH - (alpha.toFloat() * plotH)

                // Horizontal grid lines (0%, 50%, 100%)
                listOf(0.0, 0.5, 1.0).forEach { frac ->
                    val y = yForAlpha(frac)
                    drawLine(
                        color = if (frac == 0.0) AxisTickColor.copy(alpha = 0.55f) else GridLineColor.copy(alpha = 0.65f),
                        start = Offset(padLeft, y),
                        end = Offset(padLeft + plotW, y),
                        strokeWidth = if (frac == 0.5) 1.dp.toPx() else 0.8.dp.toPx(),
                        pathEffect = if (frac == 0.5) PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) else null
                    )
                    tickPaint.textAlign = Paint.Align.RIGHT
                    drawContext.canvas.nativeCanvas.drawText(
                        "${(frac * 100).toInt()}%",
                        padLeft - 5.dp.toPx(),
                        y + tickPaint.textSize * 0.35f,
                        tickPaint
                    )
                }

                // Vertical grid lines and X ticks (pH 0, 3, 7, 11, 14)
                listOf(0, 2, 4, 6, 8, 10, 12, 14).forEach { phTick ->
                    val x = xForPh(phTick.toDouble())
                    drawLine(
                        color = GridLineColor.copy(alpha = if (phTick == 0 || phTick == 14) 0.7f else 0.35f),
                        start = Offset(x, padTop),
                        end = Offset(x, padTop + plotH),
                        strokeWidth = 0.7.dp.toPx()
                    )
                    if (phTick % 2 == 0) {
                        tickPaint.textAlign = Paint.Align.CENTER
                        drawContext.canvas.nativeCanvas.drawText(
                            phTick.toString(),
                            x,
                            padTop + plotH + tickPaint.textSize + 4.dp.toPx(),
                            tickPaint
                        )
                    }
                }

                // Sample α₀ & α₁ across pH 0..14
                val samples = 112
                val alpha0Path = Path()
                val alpha1Path = Path()
                val alpha0Fill = Path()
                val alpha1Fill = Path()

                for (i in 0..samples) {
                    val ph = (i.toDouble() / samples) * 14.0
                    val (a0, a1) = PKaDeterminationEngine.speciesFractions(ph, pKa)
                    val px = xForPh(ph)
                    val py0 = yForAlpha(a0)
                    val py1 = yForAlpha(a1)
                    if (i == 0) {
                        alpha0Path.moveTo(px, py0)
                        alpha1Path.moveTo(px, py1)
                        alpha0Fill.moveTo(px, yForAlpha(0.0))
                        alpha0Fill.lineTo(px, py0)
                        alpha1Fill.moveTo(px, yForAlpha(0.0))
                        alpha1Fill.lineTo(px, py1)
                    } else {
                        alpha0Path.lineTo(px, py0)
                        alpha1Path.lineTo(px, py1)
                        alpha0Fill.lineTo(px, py0)
                        alpha1Fill.lineTo(px, py1)
                    }
                }
                val endX = xForPh(14.0)
                val baseY = yForAlpha(0.0)
                alpha0Fill.lineTo(endX, baseY)
                alpha0Fill.close()
                alpha1Fill.lineTo(endX, baseY)
                alpha1Fill.close()

                // Subtle translucent fills under curves
                drawPath(
                    path = alpha0Fill,
                    brush = Brush.verticalGradient(
                        colors = listOf(Alpha0Color.copy(alpha = 0.22f), Alpha0Color.copy(alpha = 0.02f)),
                        startY = padTop,
                        endY = baseY
                    )
                )
                drawPath(
                    path = alpha1Fill,
                    brush = Brush.verticalGradient(
                        colors = listOf(Alpha1Color.copy(alpha = 0.22f), Alpha1Color.copy(alpha = 0.02f)),
                        startY = padTop,
                        endY = baseY
                    )
                )

                // Crisp curve strokes
                drawPath(
                    path = alpha0Path,
                    color = Alpha0Color,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = alpha1Path,
                    color = Alpha1Color,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Vertical dashed pKa marker at 50% intersection
                if (pKaInRange) {
                    val mx = xForPh(pKa)
                    val midY = yForAlpha(0.5)
                    drawLine(
                        color = MarkerColor,
                        start = Offset(mx, padTop),
                        end = Offset(mx, baseY),
                        strokeWidth = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                    drawCircle(
                        color = SpeciationBg,
                        radius = 5.5.dp.toPx(),
                        center = Offset(mx, midY)
                    )
                    drawCircle(
                        color = MarkerColor,
                        radius = 3.8.dp.toPx(),
                        center = Offset(mx, midY)
                    )

                    val tagText = String.format(Locale.US, "pKₐ %.2f", pKa)
                    val textW = markerLabelPaint.measureText(tagText)
                    val pillW = textW + 10.dp.toPx()
                    val pillH = 15.dp.toPx()
                    val pillCenterX = mx.coerceIn(
                        padLeft + pillW / 2f + 1.dp.toPx(),
                        padLeft + plotW - pillW / 2f - 1.dp.toPx()
                    )
                    val pillTopY = 0.dp.toPx()
                    drawRoundRect(
                        color = MarkerColor,
                        topLeft = Offset(pillCenterX - pillW / 2f, pillTopY),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        tagText,
                        pillCenterX,
                        pillTopY + pillH / 2f + markerLabelPaint.textSize * 0.34f,
                        markerLabelPaint
                    )
                }
            }

            if (!pKaInRange && pKa.isFinite()) {
                Text(
                    text = String.format(
                        Locale.US,
                        "pKₐ = %.2f lies outside pH 0–14 (%s dominant across aqueous range).",
                        pKa,
                        if (pKa < 0.0) deprotonatedLabel else protonatedLabel
                    ),
                    color = AxisTickColor,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(color, CircleShape)
        )
        Text(
            text = label,
            color = Color(0xFFCBD5E1),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
