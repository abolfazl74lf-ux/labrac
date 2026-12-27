package com.example.ui.calculators.physical.shelflife

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceTeal
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

internal val ShelfLifeSpecRed = Color(0xFFDC2626)
internal val ShelfLifeBestGreen = Color(0xFF059669)
internal val ShelfLifeLcbAmber = Color(0xFFD97706)
internal val ShelfLifeGridGray = Color(0xFFE2E8F0)
internal val ShelfLifeAxisGray = Color(0xFF64748B)
internal val ShelfLifeTextMuted = Color(0xFF475569)

internal fun fmtShelfNum(value: Double, decimals: Int = 2): String {
    if (!value.isFinite()) return "—"
    return String.format(Locale.US, "%.${decimals}f", value)
}

internal fun fmtShelfRate(value: Double): String {
    if (!value.isFinite()) return "—"
    val a = abs(value)
    return if (a > 0.0 && (a < 0.001 || a >= 10000.0)) {
        String.format(Locale.US, "%.3e", value)
    } else {
        String.format(Locale.US, "%.5f", value)
    }
}

internal fun fmtCompactDuration(value: Double, unit: TimeUnitOption): String {
    if (!value.isFinite()) return "—"
    val days = unit.toDays(value)
    val months = days / 30.4375
    return when {
        unit == TimeUnitOption.DAYS -> String.format(Locale.US, "%.1f days (%.1f mo)", value, months)
        unit == TimeUnitOption.HOURS -> String.format(Locale.US, "%.1f hr (%.1f days)", value, days)
        unit == TimeUnitOption.WEEKS -> String.format(Locale.US, "%.1f wk (%.1f mo)", value, months)
        else -> String.format(Locale.US, "%.1f mo (%.0f days)", value, days)
    }
}

internal fun fmtHumanDurationDays(days: Double): String {
    if (!days.isFinite()) return "—"
    if (days >= 36500.0) return ">100 years"
    val months = days / 30.4375
    val years = days / 365.25
    return when {
        days < 1.0 -> String.format(Locale.US, "%.1f hours", days * 24.0)
        days < 60.0 -> String.format(Locale.US, "%.1f days • %.2f months", days, months)
        years < 1.0 -> String.format(Locale.US, "%.0f days • %.1f months", days, months)
        else -> String.format(Locale.US, "%.0f days • %.1f months • %.2f years", days, months, years)
    }
}

internal fun rateUnitLabel(order: KineticOrder, timeUnit: TimeUnitOption): String {
    val u = timeUnit.shortLabel
    return when (order) {
        KineticOrder.ZERO -> "unit/$u"
        KineticOrder.FIRST -> "$u⁻¹"
        KineticOrder.SECOND -> "unit⁻¹·$u⁻¹"
    }
}

internal fun shortTickValue(v: Double): String {
    if (!v.isFinite()) return ""
    val a = abs(v)
    return when {
        a == 0.0 -> "0"
        a < 0.01 -> String.format(Locale.US, "%.2e", v)
        a < 1.0 -> String.format(Locale.US, "%.3f", v)
        a < 10.0 -> String.format(Locale.US, "%.2f", v)
        a < 100.0 -> String.format(Locale.US, "%.1f", v)
        else -> String.format(Locale.US, "%.0f", v)
    }
}

private fun makeChartTextPaint(
    color: Color,
    textSizePx: Float,
    align: Paint.Align = Paint.Align.CENTER,
    bold: Boolean = false
): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color.toArgb()
    this.textSize = textSizePx
    this.textAlign = align
    this.typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    this.fontFeatureSettings = "tnum"
}

/**
 * Interactive isothermal plot supporting two modes:
 * - **Degradation Curve C(t)**: raw dots, fitted curve, shaded 95% confidence band,
 *   dashed red spec limit line(s), and vertical markers for `t_spec` & conservative 95% bound.
 * - **Linearized Plot**: `C` (0th), `ln C` (1st), or `1/C` (2nd) vs `t` with OLS straight line.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IsothermalDegradationChart(
    points: List<DataPoint>,
    fit: OrderFitResult?,
    specLower: Double,
    specUpper: Double?,
    isTwoSided: Boolean,
    timeUnit: TimeUnitOption,
    showLinearized: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tickPx = remember(density) { with(density) { 10.5.sp.toPx() } }
    val labelPx = remember(density) { with(density) { 11.sp.toPx() } }
    val badgePx = remember(density) { with(density) { 9.5.sp.toPx() } }

    val cleaned = remember(points) {
        points.filter { it.time.isFinite() && it.value.isFinite() && it.time >= 0.0 }
            .sortedBy { it.time }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFF8FAFC))
                .testTag(if (showLinearized) "shelf_life_iso_linear_chart" else "shelf_life_iso_curve_chart")
        ) {
            if (cleaned.isEmpty()) {
                drawContext.canvas.nativeCanvas.drawText(
                    "Add at least 3 data points to plot",
                    size.width / 2f,
                    size.height / 2f,
                    makeChartTextPaint(ShelfLifeTextMuted, labelPx, Paint.Align.CENTER)
                )
                return@Canvas
            }

            val padLeft = with(density) { 48.dp.toPx() }
            val padRight = with(density) { 16.dp.toPx() }
            val padTop = with(density) { 18.dp.toPx() }
            val padBottom = with(density) { 30.dp.toPx() }
            val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
            val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

            val tickPaintY = makeChartTextPaint(ShelfLifeTextMuted, tickPx, Paint.Align.RIGHT)
            val tickPaintX = makeChartTextPaint(ShelfLifeTextMuted, tickPx, Paint.Align.CENTER)
            val axisTitlePaint = makeChartTextPaint(ShelfLifeAxisGray, labelPx, Paint.Align.CENTER, bold = true)
            val yTitlePaint = makeChartTextPaint(ShelfLifeAxisGray, badgePx, Paint.Align.LEFT, bold = true)

            if (showLinearized && fit != null && fit.isValid &&
                (fit.order == KineticOrder.ZERO || cleaned.all { it.value > 0.0 })
            ) {
                val transform: (Double) -> Double = when (fit.order) {
                    KineticOrder.ZERO -> { c -> c }
                    KineticOrder.FIRST -> { c -> ln(c) }
                    KineticOrder.SECOND -> { c -> 1.0 / c }
                }
                val yLabel = when (fit.order) {
                    KineticOrder.ZERO -> "C"
                    KineticOrder.FIRST -> "ln(C)"
                    KineticOrder.SECOND -> "1/C"
                }

                val xs = cleaned.map { it.time }
                val ys = cleaned.map { transform(it.value) }
                val xMin = 0.0
                val xMax = max(xs.maxOrNull() ?: 1.0, 1e-6) * 1.08

                val intercept = transform(fit.fittedC0)
                val slope = when (fit.order) {
                    KineticOrder.ZERO, KineticOrder.FIRST -> -fit.k
                    KineticOrder.SECOND -> fit.k
                }
                val yLine0 = intercept + slope * xMin
                val yLine1 = intercept + slope * xMax
                val allY = ys + listOf(yLine0, yLine1)
                val rawMinY = allY.minOrNull() ?: 0.0
                val rawMaxY = allY.maxOrNull() ?: 1.0
                val spanY = max(rawMaxY - rawMinY, abs(rawMaxY) * 0.08 + 1e-5)
                val yMin = rawMinY - spanY * 0.14
                val yMax = rawMaxY + spanY * 0.14

                fun mapX(x: Double): Float = padLeft + (((x - xMin) / (xMax - xMin)).toFloat() * plotW)
                fun mapY(y: Double): Float = padTop + plotH - (((y - yMin) / (yMax - yMin)).toFloat() * plotH)

                // Gridlines
                for (i in 0..4) {
                    val f = i / 4.0
                    val yVal = yMin + f * (yMax - yMin)
                    val py = mapY(yVal)
                    drawLine(ShelfLifeGridGray, Offset(padLeft, py), Offset(padLeft + plotW, py), 1f)
                    drawContext.canvas.nativeCanvas.drawText(shortTickValue(yVal), padLeft - 6f, py + tickPx * 0.35f, tickPaintY)

                    val xVal = xMin + f * (xMax - xMin)
                    val px = mapX(xVal)
                    drawLine(ShelfLifeGridGray, Offset(px, padTop), Offset(px, padTop + plotH), 1f)
                    drawContext.canvas.nativeCanvas.drawText(shortTickValue(xVal), px, padTop + plotH + tickPx + 5f, tickPaintX)
                }

                // Axes
                drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop), Offset(padLeft, padTop + plotH), 2f)
                drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop + plotH), Offset(padLeft + plotW, padTop + plotH), 2f)

                // OLS Straight line
                drawLine(
                    color = PrimaryPurple,
                    start = Offset(mapX(xMin), mapY(yLine0)),
                    end = Offset(mapX(xMax), mapY(yLine1)),
                    strokeWidth = with(density) { 2.2.dp.toPx() },
                    cap = StrokeCap.Round
                )

                // Data dots
                val rOuter = with(density) { 4.8.dp.toPx() }
                val rInner = with(density) { 2.6.dp.toPx() }
                cleaned.forEachIndexed { idx, pt ->
                    val cx = mapX(pt.time)
                    val cy = mapY(ys[idx])
                    drawCircle(ScienceTeal, rOuter, Offset(cx, cy))
                    drawCircle(Color.White, rInner, Offset(cx, cy))
                }

                drawContext.canvas.nativeCanvas.drawText(
                    "$yLabel vs t (${fit.order.shortLabel})",
                    padLeft + 6f,
                    padTop - 4f,
                    yTitlePaint
                )
                drawContext.canvas.nativeCanvas.drawText(
                    "Time (${timeUnit.shortLabel})",
                    padLeft + plotW / 2f,
                    size.height - 4f,
                    axisTitlePaint
                )
                return@Canvas
            }

            // Standard Degradation Curve C(t) mode
            val tDataMax = max(cleaned.maxOf { it.time }, 1e-6)
            val tSpec = fit?.shelfLifePoint?.takeIf { it.isFinite() && it > 0.0 }
            val tLcb = fit?.shelfLifeLcb95?.takeIf { it.isFinite() && it >= 0.0 }

            val xMax = when {
                tSpec != null && tSpec <= tDataMax * 3.5 -> max(tDataMax * 1.15, tSpec * 1.12)
                tLcb != null && tLcb > 0.0 && tLcb <= tDataMax * 3.5 -> max(tDataMax * 1.15, tLcb * 1.2)
                else -> tDataMax * 1.18
            }.coerceAtLeast(1e-6)
            val xMin = 0.0

            val cVals = mutableListOf<Double>()
            cleaned.forEach { cVals.add(it.value) }
            cVals.add(specLower)
            if (isTwoSided && specUpper != null) cVals.add(specUpper)

            val sampleCount = 48
            val curvePts = mutableListOf<Pair<Double, Double>>()
            val lowerBandPts = mutableListOf<Pair<Double, Double>>()
            val upperBandPts = mutableListOf<Pair<Double, Double>>()

            if (fit != null && fit.isValid) {
                for (i in 0..sampleCount) {
                    val t = xMin + (xMax - xMin) * (i.toDouble() / sampleCount)
                    val cHat = ShelfLifeEngine.predictConcentration(fit.order, fit.fittedC0, fit.k, t)
                    if (cHat.isFinite()) {
                        curvePts.add(t to cHat)
                        cVals.add(cHat)
                    }
                    val bounds = ShelfLifeEngine.predictConfidenceBounds(
                        order = fit.order,
                        fit = fit,
                        points = cleaned,
                        t = t,
                        isTwoSided = isTwoSided
                    )
                    if (bounds != null && bounds.first.isFinite() && bounds.second.isFinite()) {
                        // Guard extreme CI expansion from crushing data visibility
                        val spanRef = max(abs(fit.fittedC0 - specLower), abs(fit.fittedC0) * 0.15)
                        val clampedLo = bounds.first.coerceAtLeast(min(specLower, fit.fittedC0) - spanRef * 0.8)
                        val clampedHi = bounds.second.coerceAtMost(max(specUpper ?: fit.fittedC0, fit.fittedC0) + spanRef * 0.8)
                        lowerBandPts.add(t to clampedLo)
                        upperBandPts.add(t to clampedHi)
                    }
                }
            }

            val rawMinY = cVals.minOrNull() ?: 0.0
            val rawMaxY = cVals.maxOrNull() ?: 100.0
            val spanY = max(rawMaxY - rawMinY, abs(rawMaxY) * 0.1 + 1e-3)
            val yMin = (rawMinY - spanY * 0.14).let { if (rawMinY >= 0.0) max(0.0, it) else it }
            val yMax = rawMaxY + spanY * 0.14

            fun mapX(x: Double): Float = padLeft + (((x - xMin) / (xMax - xMin)).toFloat() * plotW)
            fun mapY(y: Double): Float = (padTop + plotH - (((y - yMin) / (yMax - yMin)).toFloat() * plotH))
                .coerceIn(padTop - 2f, padTop + plotH + 2f)

            // Grid & ticks
            for (i in 0..4) {
                val f = i / 4.0
                val yVal = yMin + f * (yMax - yMin)
                val py = mapY(yVal)
                drawLine(ShelfLifeGridGray, Offset(padLeft, py), Offset(padLeft + plotW, py), 1f)
                drawContext.canvas.nativeCanvas.drawText(shortTickValue(yVal), padLeft - 6f, py + tickPx * 0.35f, tickPaintY)

                val xVal = xMin + f * (xMax - xMin)
                val px = mapX(xVal)
                drawLine(ShelfLifeGridGray, Offset(px, padTop), Offset(px, padTop + plotH), 1f)
                drawContext.canvas.nativeCanvas.drawText(shortTickValue(xVal), px, padTop + plotH + tickPx + 5f, tickPaintX)
            }

            // Axes
            drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop), Offset(padLeft, padTop + plotH), 2f)
            drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop + plotH), Offset(padLeft + plotW, padTop + plotH), 2f)

            // Shaded 95% confidence band
            if (lowerBandPts.size >= 2 && upperBandPts.size == lowerBandPts.size) {
                val bandPath = Path().apply {
                    moveTo(mapX(upperBandPts.first().first), mapY(upperBandPts.first().second))
                    for (i in 1 until upperBandPts.size) {
                        lineTo(mapX(upperBandPts[i].first), mapY(upperBandPts[i].second))
                    }
                    for (i in lowerBandPts.lastIndex downTo 0) {
                        lineTo(mapX(lowerBandPts[i].first), mapY(lowerBandPts[i].second))
                    }
                    close()
                }
                drawPath(bandPath, color = PrimaryPurple.copy(alpha = 0.14f))
            }

            // Dashed red spec line(s)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            val lowY = mapY(specLower)
            if (lowY in padTop..(padTop + plotH)) {
                drawLine(
                    color = ShelfLifeSpecRed,
                    start = Offset(padLeft, lowY),
                    end = Offset(padLeft + plotW, lowY),
                    strokeWidth = with(density) { 1.5.dp.toPx() },
                    pathEffect = dashEffect
                )
                drawContext.canvas.nativeCanvas.drawText(
                    "Spec ${shortTickValue(specLower)}",
                    padLeft + plotW - 4f,
                    (lowY - 5f).coerceAtLeast(padTop + badgePx),
                    makeChartTextPaint(ShelfLifeSpecRed, badgePx, Paint.Align.RIGHT, bold = true)
                )
            }
            if (isTwoSided && specUpper != null) {
                val highY = mapY(specUpper)
                if (highY in padTop..(padTop + plotH)) {
                    drawLine(
                        color = ShelfLifeSpecRed,
                        start = Offset(padLeft, highY),
                        end = Offset(padLeft + plotW, highY),
                        strokeWidth = with(density) { 1.5.dp.toPx() },
                        pathEffect = dashEffect
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        "Upper ${shortTickValue(specUpper)}",
                        padLeft + plotW - 4f,
                        (highY + badgePx + 4f).coerceAtMost(padTop + plotH - 4f),
                        makeChartTextPaint(ShelfLifeSpecRed, badgePx, Paint.Align.RIGHT, bold = true)
                    )
                }
            }

            // Vertical marker for t_spec
            if (tSpec != null && tSpec in xMin..xMax) {
                val sx = mapX(tSpec)
                drawLine(
                    color = ScienceTeal,
                    start = Offset(sx, padTop),
                    end = Offset(sx, padTop + plotH),
                    strokeWidth = with(density) { 1.5.dp.toPx() },
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
                drawContext.canvas.nativeCanvas.drawText(
                    "t_spec",
                    sx.coerceIn(padLeft + 18f, padLeft + plotW - 18f),
                    padTop + badgePx,
                    makeChartTextPaint(ScienceTeal, badgePx, Paint.Align.CENTER, bold = true)
                )
            }

            // Vertical marker for conservative 95% LCB / CI
            if (tLcb != null && tLcb in xMin..xMax && (tSpec == null || abs(tLcb - tSpec) > (xMax - xMin) * 0.01)) {
                val lx = mapX(tLcb)
                drawLine(
                    color = ShelfLifeLcbAmber,
                    start = Offset(lx, padTop + 12f),
                    end = Offset(lx, padTop + plotH),
                    strokeWidth = with(density) { 1.5.dp.toPx() },
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
                drawContext.canvas.nativeCanvas.drawText(
                    "95%",
                    lx.coerceIn(padLeft + 12f, padLeft + plotW - 12f),
                    padTop + 12f + badgePx,
                    makeChartTextPaint(ShelfLifeLcbAmber, badgePx, Paint.Align.CENTER, bold = true)
                )
            }

            // Fitted smooth curve
            if (curvePts.size >= 2) {
                val path = Path().apply {
                    moveTo(mapX(curvePts.first().first), mapY(curvePts.first().second))
                    for (i in 1 until curvePts.size) {
                        lineTo(mapX(curvePts[i].first), mapY(curvePts[i].second))
                    }
                }
                drawPath(
                    path = path,
                    color = PrimaryPurple,
                    style = Stroke(width = with(density) { 2.4.dp.toPx() }, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Raw data points
            val rOuter = with(density) { 4.8.dp.toPx() }
            val rInner = with(density) { 2.5.dp.toPx() }
            cleaned.forEach { pt ->
                val cx = mapX(pt.time)
                val cy = mapY(pt.value)
                drawCircle(PrimaryPurple, rOuter, Offset(cx, cy))
                drawCircle(Color.White, rInner, Offset(cx, cy))
            }

            drawContext.canvas.nativeCanvas.drawText(
                "Assay / Signal",
                padLeft + 6f,
                padTop - 4f,
                yTitlePaint
            )
            drawContext.canvas.nativeCanvas.drawText(
                "Time (${timeUnit.shortLabel})",
                padLeft + plotW / 2f,
                size.height - 4f,
                axisTitlePaint
            )
        }

        // Compact legend row
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ChartLegendItem(color = PrimaryPurple, label = if (showLinearized) "OLS Line" else "Fitted Curve")
            if (!showLinearized) {
                ChartLegendItem(color = PrimaryPurple.copy(alpha = 0.35f), label = "95% CI Band", isSwatch = true)
                ChartLegendItem(color = ShelfLifeSpecRed, label = if (isTwoSided) "Spec Limits (±)" else "Spec Limit")
                ChartLegendItem(color = ScienceTeal, label = "t_spec")
                ChartLegendItem(color = ShelfLifeLcbAmber, label = if (isTwoSided) "EP25 95% CI" else "ICH 95% LCB")
            } else {
                ChartLegendItem(color = ScienceTeal, label = "Transformed Data")
            }
        }
    }
}

/**
 * Interactive Arrhenius plot (`ln(k)` vs `1000/T (K⁻¹)`) showing measured points,
 * solid regression line through measured range, dashed extrapolation to `T_storage`,
 * and an accented marker at `T_storage`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArrheniusPlotChart(
    result: ArrheniusResult,
    storageTempC: Double,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tickPx = remember(density) { with(density) { 10.5.sp.toPx() } }
    val labelPx = remember(density) { with(density) { 11.sp.toPx() } }
    val badgePx = remember(density) { with(density) { 9.5.sp.toPx() } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFF8FAFC))
                .testTag("shelf_life_arrhenius_chart")
        ) {
            if (!result.isValid || result.regressionPoints.size < 2 || storageTempC <= -273.15) {
                drawContext.canvas.nativeCanvas.drawText(
                    "Need at least 2 valid temperatures to plot",
                    size.width / 2f,
                    size.height / 2f,
                    makeChartTextPaint(ShelfLifeTextMuted, labelPx, Paint.Align.CENTER)
                )
                return@Canvas
            }

            val padLeft = with(density) { 48.dp.toPx() }
            val padRight = with(density) { 18.dp.toPx() }
            val padTop = with(density) { 20.dp.toPx() }
            val padBottom = with(density) { 30.dp.toPx() }
            val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
            val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

            val measured = result.regressionPoints.sortedBy { it.first }
            val xStorage = 1000.0 / (storageTempC + 273.15)
            val yStorage = ln(result.kAtStorage.coerceAtLeast(1e-300))

            fun lineY(invT1000: Double): Double =
                result.lnA - (result.eaKjPerMol / ShelfLifeEngine.GAS_CONSTANT_J_PER_MOL_K) * invT1000

            val xMeasMin = measured.first().first
            val xMeasMax = measured.last().first

            val allX = measured.map { it.first } + listOf(xStorage)
            val allY = measured.map { it.second } + listOf(yStorage, lineY(xMeasMin), lineY(xMeasMax))

            val rawXMin = allX.minOrNull() ?: 2.8
            val rawXMax = allX.maxOrNull() ?: 3.6
            val spanX = max(rawXMax - rawXMin, 0.1)
            val xMin = rawXMin - spanX * 0.10
            val xMax = rawXMax + spanX * 0.12

            val rawYMin = allY.minOrNull() ?: -10.0
            val rawYMax = allY.maxOrNull() ?: 0.0
            val spanY = max(rawYMax - rawYMin, 0.8)
            val yMin = rawYMin - spanY * 0.16
            val yMax = rawYMax + spanY * 0.18

            fun mapX(x: Double): Float = padLeft + (((x - xMin) / (xMax - xMin)).toFloat() * plotW)
            fun mapY(y: Double): Float = padTop + plotH - (((y - yMin) / (yMax - yMin)).toFloat() * plotH)

            val tickPaintY = makeChartTextPaint(ShelfLifeTextMuted, tickPx, Paint.Align.RIGHT)
            val tickPaintX = makeChartTextPaint(ShelfLifeTextMuted, tickPx, Paint.Align.CENTER)
            val axisTitlePaint = makeChartTextPaint(ShelfLifeAxisGray, labelPx, Paint.Align.CENTER, bold = true)
            val yTitlePaint = makeChartTextPaint(ShelfLifeAxisGray, badgePx, Paint.Align.LEFT, bold = true)

            // Gridlines
            for (i in 0..4) {
                val f = i / 4.0
                val yVal = yMin + f * (yMax - yMin)
                val py = mapY(yVal)
                drawLine(ShelfLifeGridGray, Offset(padLeft, py), Offset(padLeft + plotW, py), 1f)
                drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.1f", yVal), padLeft - 6f, py + tickPx * 0.35f, tickPaintY)

                val xVal = xMin + f * (xMax - xMin)
                val px = mapX(xVal)
                drawLine(ShelfLifeGridGray, Offset(px, padTop), Offset(px, padTop + plotH), 1f)
                drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.2f", xVal), px, padTop + plotH + tickPx + 5f, tickPaintX)
            }

            // Axes
            drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop), Offset(padLeft, padTop + plotH), 2f)
            drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop + plotH), Offset(padLeft + plotW, padTop + plotH), 2f)

            // Dashed extrapolation segment to T_storage (when outside measured range)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            if (xStorage > xMeasMax) {
                drawLine(
                    color = ScienceTeal,
                    start = Offset(mapX(xMeasMax), mapY(lineY(xMeasMax))),
                    end = Offset(mapX(xStorage), mapY(yStorage)),
                    strokeWidth = with(density) { 2.0.dp.toPx() },
                    pathEffect = dashEffect
                )
            } else if (xStorage < xMeasMin) {
                drawLine(
                    color = ScienceTeal,
                    start = Offset(mapX(xStorage), mapY(yStorage)),
                    end = Offset(mapX(xMeasMin), mapY(lineY(xMeasMin))),
                    strokeWidth = with(density) { 2.0.dp.toPx() },
                    pathEffect = dashEffect
                )
            }

            // Solid regression line across measured range
            drawLine(
                color = PrimaryPurple,
                start = Offset(mapX(xMeasMin), mapY(lineY(xMeasMin))),
                end = Offset(mapX(xMeasMax), mapY(lineY(xMeasMax))),
                strokeWidth = with(density) { 2.4.dp.toPx() },
                cap = StrokeCap.Round
            )

            // Measured temperature points + labels
            val rOuter = with(density) { 4.8.dp.toPx() }
            val rInner = with(density) { 2.5.dp.toPx() }
            measured.forEachIndexed { idx, (invT1000, lnK) ->
                val cx = mapX(invT1000)
                val cy = mapY(lnK)
                drawCircle(PrimaryPurple, rOuter, Offset(cx, cy))
                drawCircle(Color.White, rInner, Offset(cx, cy))

                val tempC = (1000.0 / invT1000) - 273.15
                val tempLabel = "${String.format(Locale.US, "%.0f", tempC)}°"
                val offsetY = if (idx % 2 == 0) -rOuter - 5f else rOuter + badgePx + 4f
                drawContext.canvas.nativeCanvas.drawText(
                    tempLabel,
                    cx.coerceIn(padLeft + 14f, padLeft + plotW - 14f),
                    (cy + offsetY).coerceIn(padTop + badgePx, padTop + plotH - 4f),
                    makeChartTextPaint(PrimaryPurple, badgePx, Paint.Align.CENTER, bold = true)
                )
            }

            // Highlighted T_storage extrapolated point
            val sx = mapX(xStorage)
            val sy = mapY(yStorage)
            drawCircle(ScienceTeal.copy(alpha = 0.22f), with(density) { 9.dp.toPx() }, Offset(sx, sy))
            drawCircle(ScienceTeal, with(density) { 5.2.dp.toPx() }, Offset(sx, sy))
            drawCircle(Color.White, with(density) { 2.2.dp.toPx() }, Offset(sx, sy))

            val storageLabel = "${String.format(Locale.US, "%.0f", storageTempC)}°C"
            drawContext.canvas.nativeCanvas.drawText(
                storageLabel,
                sx.coerceIn(padLeft + 18f, padLeft + plotW - 18f),
                (sy - with(density) { 10.dp.toPx() }).coerceAtLeast(padTop + badgePx),
                makeChartTextPaint(ScienceTeal, badgePx, Paint.Align.CENTER, bold = true)
            )

            drawContext.canvas.nativeCanvas.drawText("ln(k)", padLeft + 6f, padTop - 5f, yTitlePaint)
            drawContext.canvas.nativeCanvas.drawText(
                "1000 / T (K⁻¹)",
                padLeft + plotW / 2f,
                size.height - 4f,
                axisTitlePaint
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ChartLegendItem(color = PrimaryPurple, label = "Measured Fit")
            ChartLegendItem(color = ScienceTeal, label = "Extrapolation to T_storage")
        }
    }
}

/**
 * Labuza WVTR moisture-uptake curve plotting `M(t) % d.b.` vs `Time (days)`
 * with a dashed red horizontal line at critical moisture `M_c` and marker at `t_s`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoistureUptakeChart(
    result: WvtrResult,
    criticalMoisturePct: Double,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tickPx = remember(density) { with(density) { 10.sp.toPx() } }
    val labelPx = remember(density) { with(density) { 10.5.sp.toPx() } }
    val badgePx = remember(density) { with(density) { 9.5.sp.toPx() } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFF8FAFC))
                .testTag("shelf_life_wvtr_chart")
        ) {
            if (!result.isValid || result.curvePoints.size < 2) {
                drawContext.canvas.nativeCanvas.drawText(
                    "Enter valid WVTR parameters to plot",
                    size.width / 2f,
                    size.height / 2f,
                    makeChartTextPaint(ShelfLifeTextMuted, labelPx, Paint.Align.CENTER)
                )
                return@Canvas
            }

            val padLeft = with(density) { 44.dp.toPx() }
            val padRight = with(density) { 16.dp.toPx() }
            val padTop = with(density) { 18.dp.toPx() }
            val padBottom = with(density) { 28.dp.toPx() }
            val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
            val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

            val pts = result.curvePoints
            val xMin = 0.0
            val xMax = max(pts.maxOf { it.first }, 1e-6)
            val ys = pts.map { it.second } + listOf(criticalMoisturePct)
            val rawYMin = ys.minOrNull() ?: 0.0
            val rawYMax = ys.maxOrNull() ?: 10.0
            val spanY = max(rawYMax - rawYMin, 1.0)
            val yMin = max(0.0, rawYMin - spanY * 0.14)
            val yMax = rawYMax + spanY * 0.16

            fun mapX(x: Double): Float = padLeft + (((x - xMin) / (xMax - xMin)).toFloat() * plotW)
            fun mapY(y: Double): Float = padTop + plotH - (((y - yMin) / (yMax - yMin)).toFloat() * plotH)

            val tickY = makeChartTextPaint(ShelfLifeTextMuted, tickPx, Paint.Align.RIGHT)
            val tickX = makeChartTextPaint(ShelfLifeTextMuted, tickPx, Paint.Align.CENTER)

            for (i in 0..4) {
                val f = i / 4.0
                val yVal = yMin + f * (yMax - yMin)
                val py = mapY(yVal)
                drawLine(ShelfLifeGridGray, Offset(padLeft, py), Offset(padLeft + plotW, py), 1f)
                drawContext.canvas.nativeCanvas.drawText(shortTickValue(yVal), padLeft - 5f, py + tickPx * 0.35f, tickY)

                val xVal = xMin + f * (xMax - xMin)
                val px = mapX(xVal)
                drawLine(ShelfLifeGridGray, Offset(px, padTop), Offset(px, padTop + plotH), 1f)
                drawContext.canvas.nativeCanvas.drawText(shortTickValue(xVal), px, padTop + plotH + tickPx + 4f, tickX)
            }

            drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop), Offset(padLeft, padTop + plotH), 2f)
            drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop + plotH), Offset(padLeft + plotW, padTop + plotH), 2f)

            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            val mcY = mapY(criticalMoisturePct)
            drawLine(ShelfLifeSpecRed, Offset(padLeft, mcY), Offset(padLeft + plotW, mcY), with(density) { 1.5.dp.toPx() }, pathEffect = dash)
            drawContext.canvas.nativeCanvas.drawText(
                "M_c ${shortTickValue(criticalMoisturePct)}%",
                padLeft + plotW - 4f,
                (mcY - 5f).coerceAtLeast(padTop + badgePx),
                makeChartTextPaint(ShelfLifeSpecRed, badgePx, Paint.Align.RIGHT, bold = true)
            )

            if (result.shelfLifeDays in xMin..xMax) {
                val sx = mapX(result.shelfLifeDays)
                drawLine(ScienceTeal, Offset(sx, padTop), Offset(sx, padTop + plotH), with(density) { 1.4.dp.toPx() }, pathEffect = dash)
                drawContext.canvas.nativeCanvas.drawText(
                    "t_s",
                    sx.coerceIn(padLeft + 12f, padLeft + plotW - 12f),
                    padTop + badgePx,
                    makeChartTextPaint(ScienceTeal, badgePx, Paint.Align.CENTER, bold = true)
                )
            }

            val path = Path().apply {
                moveTo(mapX(pts.first().first), mapY(pts.first().second))
                for (i in 1 until pts.size) {
                    lineTo(mapX(pts[i].first), mapY(pts[i].second))
                }
            }
            drawPath(path, PrimaryPurple, style = Stroke(with(density) { 2.3.dp.toPx() }, cap = StrokeCap.Round, join = StrokeJoin.Round))

            drawContext.canvas.nativeCanvas.drawText("M(t) % d.b.", padLeft + 6f, padTop - 4f, makeChartTextPaint(ShelfLifeAxisGray, badgePx, Paint.Align.LEFT, bold = true))
            drawContext.canvas.nativeCanvas.drawText("Time (days)", padLeft + plotW / 2f, size.height - 4f, makeChartTextPaint(ShelfLifeAxisGray, labelPx, Paint.Align.CENTER, bold = true))
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ChartLegendItem(color = PrimaryPurple, label = "Moisture M(t)")
            ChartLegendItem(color = ShelfLifeSpecRed, label = "Critical Limit M_c")
            ChartLegendItem(color = ScienceTeal, label = "Shelf-Life t_s")
        }
    }
}

/**
 * Weibull survival curve plotting `% Surviving (0–100%)` vs `Time`,
 * with subtle vertical markers for `B₁₀` and `B₅₀`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeibullSurvivalChart(
    result: WeibullResult,
    observedPoints: List<WeibullPoint>,
    targetFailurePercent: Double,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tickPx = remember(density) { with(density) { 10.sp.toPx() } }
    val labelPx = remember(density) { with(density) { 10.5.sp.toPx() } }
    val badgePx = remember(density) { with(density) { 9.5.sp.toPx() } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFF8FAFC))
                .testTag("shelf_life_weibull_chart")
        ) {
            if (!result.isValid || result.survivalCurve.size < 2) {
                drawContext.canvas.nativeCanvas.drawText(
                    "Need ≥ 2 valid failure points to plot",
                    size.width / 2f,
                    size.height / 2f,
                    makeChartTextPaint(ShelfLifeTextMuted, labelPx, Paint.Align.CENTER)
                )
                return@Canvas
            }

            val padLeft = with(density) { 44.dp.toPx() }
            val padRight = with(density) { 16.dp.toPx() }
            val padTop = with(density) { 18.dp.toPx() }
            val padBottom = with(density) { 28.dp.toPx() }
            val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
            val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

            val pts = result.survivalCurve
            val xMin = 0.0
            val xMax = max(pts.maxOf { it.first }, 1e-6)
            val yMin = 0.0
            val yMax = 105.0

            fun mapX(x: Double): Float = padLeft + (((x - xMin) / (xMax - xMin)).toFloat() * plotW)
            fun mapY(y: Double): Float = padTop + plotH - (((y - yMin) / (yMax - yMin)).toFloat() * plotH)

            val tickY = makeChartTextPaint(ShelfLifeTextMuted, tickPx, Paint.Align.RIGHT)
            val tickX = makeChartTextPaint(ShelfLifeTextMuted, tickPx, Paint.Align.CENTER)

            for (i in 0..4) {
                val f = i / 4.0
                val yVal = f * 100.0
                val py = mapY(yVal)
                drawLine(ShelfLifeGridGray, Offset(padLeft, py), Offset(padLeft + plotW, py), 1f)
                drawContext.canvas.nativeCanvas.drawText("${yVal.toInt()}%", padLeft - 5f, py + tickPx * 0.35f, tickY)

                val xVal = xMin + f * (xMax - xMin)
                val px = mapX(xVal)
                drawLine(ShelfLifeGridGray, Offset(px, padTop), Offset(px, padTop + plotH), 1f)
                drawContext.canvas.nativeCanvas.drawText(shortTickValue(xVal), px, padTop + plotH + tickPx + 4f, tickX)
            }

            drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop), Offset(padLeft, padTop + plotH), 2f)
            drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop + plotH), Offset(padLeft + plotW, padTop + plotH), 2f)

            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            val targetSurv = (100.0 - targetFailurePercent).coerceIn(0.0, 100.0)
            val ty = mapY(targetSurv)
            drawLine(ShelfLifeSpecRed, Offset(padLeft, ty), Offset(padLeft + plotW, ty), with(density) { 1.3.dp.toPx() }, pathEffect = dash)

            if (result.b10 in xMin..xMax) {
                val bx = mapX(result.b10)
                drawLine(ShelfLifeLcbAmber, Offset(bx, padTop), Offset(bx, padTop + plotH), with(density) { 1.3.dp.toPx() }, pathEffect = dash)
                drawContext.canvas.nativeCanvas.drawText("B₁₀", bx.coerceIn(padLeft + 10f, padLeft + plotW - 10f), padTop + badgePx, makeChartTextPaint(ShelfLifeLcbAmber, badgePx, Paint.Align.CENTER, bold = true))
            }
            if (result.b50 in xMin..xMax) {
                val bx = mapX(result.b50)
                drawLine(ScienceTeal, Offset(bx, padTop), Offset(bx, padTop + plotH), with(density) { 1.3.dp.toPx() }, pathEffect = dash)
                drawContext.canvas.nativeCanvas.drawText("B₅₀", bx.coerceIn(padLeft + 10f, padLeft + plotW - 10f), padTop + badgePx, makeChartTextPaint(ScienceTeal, badgePx, Paint.Align.CENTER, bold = true))
            }

            val path = Path().apply {
                moveTo(mapX(pts.first().first), mapY(pts.first().second))
                for (i in 1 until pts.size) {
                    lineTo(mapX(pts[i].first), mapY(pts[i].second))
                }
            }
            drawPath(path, PrimaryPurple, style = Stroke(with(density) { 2.3.dp.toPx() }, cap = StrokeCap.Round, join = StrokeJoin.Round))

            val rOuter = with(density) { 4.2.dp.toPx() }
            val rInner = with(density) { 2.2.dp.toPx() }
            observedPoints.filter { it.time > 0.0 && it.percentFailed in 0.0..100.0 }.forEach { pt ->
                val cx = mapX(pt.time)
                val cy = mapY((100.0 - pt.percentFailed).coerceIn(0.0, 100.0))
                drawCircle(PrimaryPurple, rOuter, Offset(cx, cy))
                drawCircle(Color.White, rInner, Offset(cx, cy))
            }

            drawContext.canvas.nativeCanvas.drawText("% Surviving", padLeft + 6f, padTop - 4f, makeChartTextPaint(ShelfLifeAxisGray, badgePx, Paint.Align.LEFT, bold = true))
            drawContext.canvas.nativeCanvas.drawText("Time", padLeft + plotW / 2f, size.height - 4f, makeChartTextPaint(ShelfLifeAxisGray, labelPx, Paint.Align.CENTER, bold = true))
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ChartLegendItem(color = PrimaryPurple, label = "Survival S(t)")
            ChartLegendItem(color = ShelfLifeLcbAmber, label = "B₁₀")
            ChartLegendItem(color = ScienceTeal, label = "B₅₀")
            ChartLegendItem(color = ShelfLifeSpecRed, label = "Target Cutoff")
        }
    }
}

/**
 * Microbial lag + log-linear growth curve plotting `log₁₀ CFU/g` vs `Time`,
 * intersecting the dashed red spoilage threshold `N_max`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MicrobialGrowthChart(
    result: MicrobialResult,
    nMaxLogCfu: Double,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tickPx = remember(density) { with(density) { 10.sp.toPx() } }
    val labelPx = remember(density) { with(density) { 10.5.sp.toPx() } }
    val badgePx = remember(density) { with(density) { 9.5.sp.toPx() } }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFF8FAFC))
                .testTag("shelf_life_microbial_chart")
        ) {
            if (!result.isValid || result.growthCurve.size < 2) {
                drawContext.canvas.nativeCanvas.drawText(
                    "Enter valid microbial parameters to plot",
                    size.width / 2f,
                    size.height / 2f,
                    makeChartTextPaint(ShelfLifeTextMuted, labelPx, Paint.Align.CENTER)
                )
                return@Canvas
            }

            val padLeft = with(density) { 42.dp.toPx() }
            val padRight = with(density) { 16.dp.toPx() }
            val padTop = with(density) { 18.dp.toPx() }
            val padBottom = with(density) { 28.dp.toPx() }
            val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
            val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

            val pts = result.growthCurve
            val xMin = 0.0
            val xMax = max(pts.maxOf { it.first }, 1e-6)
            val ys = pts.map { it.second } + listOf(nMaxLogCfu)
            val rawYMin = ys.minOrNull() ?: 0.0
            val rawYMax = ys.maxOrNull() ?: 8.0
            val spanY = max(rawYMax - rawYMin, 1.0)
            val yMin = max(0.0, rawYMin - spanY * 0.14)
            val yMax = rawYMax + spanY * 0.14

            fun mapX(x: Double): Float = padLeft + (((x - xMin) / (xMax - xMin)).toFloat() * plotW)
            fun mapY(y: Double): Float = padTop + plotH - (((y - yMin) / (yMax - yMin)).toFloat() * plotH)

            val tickY = makeChartTextPaint(ShelfLifeTextMuted, tickPx, Paint.Align.RIGHT)
            val tickX = makeChartTextPaint(ShelfLifeTextMuted, tickPx, Paint.Align.CENTER)

            for (i in 0..4) {
                val f = i / 4.0
                val yVal = yMin + f * (yMax - yMin)
                val py = mapY(yVal)
                drawLine(ShelfLifeGridGray, Offset(padLeft, py), Offset(padLeft + plotW, py), 1f)
                drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.1f", yVal), padLeft - 5f, py + tickPx * 0.35f, tickY)

                val xVal = xMin + f * (xMax - xMin)
                val px = mapX(xVal)
                drawLine(ShelfLifeGridGray, Offset(px, padTop), Offset(px, padTop + plotH), 1f)
                drawContext.canvas.nativeCanvas.drawText(shortTickValue(xVal), px, padTop + plotH + tickPx + 4f, tickX)
            }

            drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop), Offset(padLeft, padTop + plotH), 2f)
            drawLine(ShelfLifeAxisGray, Offset(padLeft, padTop + plotH), Offset(padLeft + plotW, padTop + plotH), 2f)

            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            val maxY = mapY(nMaxLogCfu)
            drawLine(ShelfLifeSpecRed, Offset(padLeft, maxY), Offset(padLeft + plotW, maxY), with(density) { 1.5.dp.toPx() }, pathEffect = dash)
            drawContext.canvas.nativeCanvas.drawText(
                "N_max ${String.format(Locale.US, "%.1f", nMaxLogCfu)}",
                padLeft + 6f,
                (maxY - 5f).coerceAtLeast(padTop + badgePx),
                makeChartTextPaint(ShelfLifeSpecRed, badgePx, Paint.Align.LEFT, bold = true)
            )

            if (result.spoilageTime in xMin..xMax) {
                val sx = mapX(result.spoilageTime)
                drawLine(ScienceTeal, Offset(sx, padTop), Offset(sx, padTop + plotH), with(density) { 1.4.dp.toPx() }, pathEffect = dash)
                drawContext.canvas.nativeCanvas.drawText(
                    "t_spoil",
                    sx.coerceIn(padLeft + 18f, padLeft + plotW - 18f),
                    padTop + badgePx,
                    makeChartTextPaint(ScienceTeal, badgePx, Paint.Align.CENTER, bold = true)
                )
            }

            val path = Path().apply {
                moveTo(mapX(pts.first().first), mapY(pts.first().second))
                for (i in 1 until pts.size) {
                    lineTo(mapX(pts[i].first), mapY(pts[i].second))
                }
            }
            drawPath(path, ShelfLifeBestGreen, style = Stroke(with(density) { 2.4.dp.toPx() }, cap = StrokeCap.Round, join = StrokeJoin.Round))

            drawContext.canvas.nativeCanvas.drawText("log₁₀ CFU/g", padLeft + 6f, padTop - 4f, makeChartTextPaint(ShelfLifeAxisGray, badgePx, Paint.Align.LEFT, bold = true))
            drawContext.canvas.nativeCanvas.drawText("Time", padLeft + plotW / 2f, size.height - 4f, makeChartTextPaint(ShelfLifeAxisGray, labelPx, Paint.Align.CENTER, bold = true))
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ChartLegendItem(color = ShelfLifeBestGreen, label = "Growth Curve")
            ChartLegendItem(color = ShelfLifeSpecRed, label = "Spoilage Limit N_max")
            ChartLegendItem(color = ScienceTeal, label = "t_spoil")
        }
    }
}

@Composable
private fun ChartLegendItem(
    color: Color,
    label: String,
    isSwatch: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = if (isSwatch) 12.dp else 8.dp, height = 8.dp)
                .clip(if (isSwatch) RoundedCornerShape(3.dp) else CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ShelfLifeTextMuted,
            maxLines = 1
        )
    }
}
