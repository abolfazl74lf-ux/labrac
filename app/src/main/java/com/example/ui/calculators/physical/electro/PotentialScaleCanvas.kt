package com.example.ui.calculators.physical.electro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private data class ScaleMarker(
    val label: String,
    val eVsShe: Double,
    val color: Color,
    val placeAbove: Boolean
)

/**
 * Horizontal scientific Potential Scale Bar showing SHE, Ag/AgCl (sat.), SCE,
 * RHE (at current pH & T), and the user's measured potential on a unified V vs. SHE axis.
 */
@Composable
fun PotentialScaleCanvas(
    result: RefConversionResult,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    val rheVsShe = remember(result.pH, result.tempK) {
        -nernstSlopePerPh(result.tempK) * result.pH
    }
    val userVsShe = result.potentialVsSheV

    // Keep the default aqueous scale readable unless the measured potential sits far outside
    val markers = remember(rheVsShe, userVsShe) {
        listOf(
            ScaleMarker("RHE", rheVsShe, ScienceTeal, placeAbove = true),
            ScaleMarker("SHE", 0.000, TextDark, placeAbove = false),
            ScaleMarker("Ag/AgCl", 0.197, Color(0xFF4F46E5), placeAbove = true),
            ScaleMarker("SCE", 0.241, Color(0xFF0369A1), placeAbove = false)
        )
    }

    val (minV, maxV) = remember(rheVsShe, userVsShe) {
        val coreMin = min(min(-0.6, rheVsShe - 0.15), userVsShe - 0.20)
        val coreMax = max(max(0.8, rheVsShe + 0.15), userVsShe + 0.20)
        val step = if (coreMax - coreMin > 3.0) 0.5 else 0.2
        val lo = floor(coreMin / step) * step
        val hi = ceil(coreMax / step) * step
        lo to max(lo + 0.4, hi)
    }

    val labelStyle = remember {
        TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
    }
    val tickStyle = remember {
        TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Normal, color = Color(0xFF64748B))
    }
    val userStyle = remember {
        TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PrimaryPurple)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(126.dp)
    ) {
        val padH = 24.dp.toPx()
        val trackW = (size.width - 2f * padH).coerceAtLeast(10f)
        val barY = size.height * 0.52f
        val barH = 12.dp.toPx()

        fun xFor(v: Double): Float {
            val frac = ((v - minV) / (maxV - minV)).coerceIn(0.0, 1.0).toFloat()
            return padH + frac * trackW
        }

        // Gradient axis bar (reducing negative -> oxidizing positive)
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFFFED7AA),
                    Color(0xFFE2E8F0),
                    Color(0xFFBAE6FD),
                    Color(0xFFBBF7D0)
                ),
                startX = padH,
                endX = padH + trackW
            ),
            topLeft = Offset(padH, barY - barH / 2f),
            size = Size(trackW, barH),
            cornerRadius = CornerRadius(barH / 2f, barH / 2f)
        )
        drawRoundRect(
            color = Color(0xFFCBD5E1),
            topLeft = Offset(padH, barY - barH / 2f),
            size = Size(trackW, barH),
            cornerRadius = CornerRadius(barH / 2f, barH / 2f),
            style = Stroke(width = 1.dp.toPx())
        )

        // End / midpoint numeric ticks
        val tickCount = 4
        for (i in 0..tickCount) {
            val v = minV + (maxV - minV) * i / tickCount
            val x = xFor(v)
            drawLine(
                color = Color(0xFF94A3B8),
                start = Offset(x, barY + barH / 2f),
                end = Offset(x, barY + barH / 2f + 4.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
            val txt = String.format(Locale.US, "%+.1f", if (abs(v) < 0.01) 0.0 else v)
            val layout = textMeasurer.measure(txt, style = tickStyle)
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    (x - layout.size.width / 2f).coerceIn(2f, size.width - layout.size.width - 2f),
                    size.height - layout.size.height - 2.dp.toPx()
                )
            )
        }

        // Reference markers with anti-overlap staggering for Ag/AgCl vs SCE
        val aboveXs = mutableListOf<Float>()
        val belowXs = mutableListOf<Float>()

        markers.forEach { m ->
            val x = xFor(m.eVsShe)
            val tickTop = if (m.placeAbove) barY - barH / 2f - 10.dp.toPx() else barY + barH / 2f
            val tickBot = if (m.placeAbove) barY - barH / 2f else barY + barH / 2f + 10.dp.toPx()
            drawLine(
                color = m.color,
                start = Offset(x, tickTop),
                end = Offset(x, tickBot),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = m.color,
                radius = 3.dp.toPx(),
                center = Offset(x, barY)
            )

            val layout = textMeasurer.measure(m.label, style = labelStyle.copy(color = m.color))
            val usedList = if (m.placeAbove) aboveXs else belowXs
            val isCrowded = usedList.any { abs(it - x) < layout.size.width + 6.dp.toPx() }
            usedList.add(x)

            val textX = (x - layout.size.width / 2f).coerceIn(2f, size.width - layout.size.width - 2f)
            val textY = if (m.placeAbove) {
                val base = barY - barH / 2f - 12.dp.toPx() - layout.size.height
                if (isCrowded) base - 13.dp.toPx() else base
            } else {
                val base = barY + barH / 2f + 12.dp.toPx()
                if (isCrowded) base + 12.dp.toPx() else base
            }

            drawText(textLayoutResult = layout, topLeft = Offset(textX, textY))
        }

        // Highlight user's measured potential pin on top
        val ux = xFor(userVsShe)
        val pinPath = Path().apply {
            moveTo(ux, barY - barH / 2f - 1.dp.toPx())
            lineTo(ux - 6.dp.toPx(), barY - barH / 2f - 10.dp.toPx())
            lineTo(ux + 6.dp.toPx(), barY - barH / 2f - 10.dp.toPx())
            close()
        }
        drawPath(path = pinPath, color = PrimaryPurple)
        drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(ux, barY))
        drawCircle(color = PrimaryPurple, radius = 4.5.dp.toPx(), center = Offset(ux, barY))
        drawCircle(
            color = ScienceEmerald.copy(alpha = 0.25f),
            radius = 8.dp.toPx(),
            center = Offset(ux, barY),
            style = Stroke(width = 1.5.dp.toPx())
        )

        val userLabel = "E: ${String.format(Locale.US, "%+.2f", userVsShe)} V SHE"
        val userLayout = textMeasurer.measure(userLabel, style = userStyle)
        drawText(
            textLayoutResult = userLayout,
            topLeft = Offset(
                (ux - userLayout.size.width / 2f).coerceIn(4f, size.width - userLayout.size.width - 4f),
                2.dp.toPx()
            )
        )
    }
}
