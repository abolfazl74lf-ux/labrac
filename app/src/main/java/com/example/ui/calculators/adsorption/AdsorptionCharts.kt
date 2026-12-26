package com.example.ui.calculators.adsorption

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PrimaryPurple
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

private val AccentOrange = Color(0xFFE65100)
private val GridLineColor = Color(0xFFEEEEEE)
private val AxisLineColor = Color(0xFF757575)
private val TickLabelColor = Color(0xFF616161)

private data class PlotPoint(val x: Double, val y: Double)

/**
 * Interactive Compose Canvas plot for Kinetics / Photocatalytic Degradation mode,
 * styled to match CalibrationCurveGraph (white rounded card, dashed grid, purple curve, orange overlay).
 */
@Composable
fun KineticsChartCanvas(
    rows: List<ComputedKineticRow>,
    c0: Double?,
    fit: KineticsFitSummary,
    chartView: KineticsChartView,
    timeUnit: TimeUnit,
    modifier: Modifier = Modifier
) {
    val validRows = remember(rows) { rows.filter { it.isValid } }
    val points = remember(validRows, c0, chartView) {
        when (chartView) {
            KineticsChartView.REMOVAL_VS_TIME -> validRows.mapNotNull { r ->
                r.removalPercent?.let { PlotPoint(r.time, it) }
            }
            KineticsChartView.QT_VS_TIME -> validRows.mapNotNull { r ->
                r.qtMgPerG?.let { PlotPoint(r.time, it) }
            }
            KineticsChartView.LINEAR_PFO_DECAY -> {
                if (c0 == null || c0 <= 0.0) emptyList()
                else validRows.filter { it.ct > 0.0 }.map { PlotPoint(it.time, ln(c0 / it.ct)) }
            }
            KineticsChartView.LINEAR_PSO -> validRows.mapNotNull { r ->
                val qt = r.qtMgPerG
                if (r.time > 0.0 && qt != null && qt > 1e-12) PlotPoint(r.time, r.time / qt) else null
            }
        }
    }

    val title = when (chartView) {
        KineticsChartView.REMOVAL_VS_TIME -> "Removal / Degradation (%) vs. Time (${timeUnit.symbol})"
        KineticsChartView.QT_VS_TIME -> "Adsorption Capacity qₜ (mg/g) vs. Time (${timeUnit.symbol})"
        KineticsChartView.LINEAR_PFO_DECAY -> "ln(C₀ / Cₜ) vs. Time (${timeUnit.symbol})"
        KineticsChartView.LINEAR_PSO -> "t / qₜ vs. Time (${timeUnit.symbol})"
    }

    val primaryCurve: ((Double) -> Double?)? = remember(fit, chartView) {
        when (chartView) {
            KineticsChartView.REMOVAL_VS_TIME -> fit.pfoDecay?.let { pfo ->
                { t: Double ->
                    val ratio = exp(-(pfo.kApp * t + pfo.intercept))
                    ((1.0 - ratio) * 100.0).takeIf { it.isFinite() }
                }
            }
            KineticsChartView.QT_VS_TIME -> fit.psoAdsorption?.let { pso ->
                val qe = pso.qeCalc
                val k2 = pso.k2
                if (qe != null && k2 != null && qe > 0.0 && k2 > 0.0) {
                    { t: Double ->
                        val term = k2 * qe * t
                        ((qe * term) / (1.0 + term)).takeIf { it.isFinite() }
                    }
                } else null
            }
            KineticsChartView.LINEAR_PFO_DECAY -> fit.pfoDecay?.let { pfo ->
                { t: Double -> pfo.kApp * t + pfo.intercept }
            }
            KineticsChartView.LINEAR_PSO -> fit.psoAdsorption?.let { pso ->
                { t: Double -> pso.slope * t + pso.intercept }
            }
        }
    }

    val primaryLegend = when (chartView) {
        KineticsChartView.REMOVAL_VS_TIME -> if (fit.pfoDecay != null) "PFO Decay Fit" else null
        KineticsChartView.QT_VS_TIME -> if (fit.psoAdsorption != null) "PSO (Ho & McKay)" else null
        KineticsChartView.LINEAR_PFO_DECAY -> if (fit.pfoDecay != null) "Linear Fit (R² ${AdsorptionMathEngine.formatR2(fit.pfoDecay.rSquared)})" else null
        KineticsChartView.LINEAR_PSO -> if (fit.psoAdsorption != null) "Linear Fit (R² ${AdsorptionMathEngine.formatR2(fit.psoAdsorption.rSquared)})" else null
    }

    val secondaryCurve: ((Double) -> Double?)? = remember(fit, chartView) {
        if (chartView == KineticsChartView.QT_VS_TIME) {
            fit.lagergrenPfo?.let { lag ->
                val qe = lag.qeCalc ?: lag.qeExp
                if (qe > 0.0 && lag.k1 > 0.0) {
                    { t: Double -> (qe * (1.0 - exp(-lag.k1 * t))).takeIf { it.isFinite() } }
                } else null
            }
        } else null
    }
    val secondaryLegend = if (chartView == KineticsChartView.QT_VS_TIME && secondaryCurve != null) "Lagergren PFO" else null

    AnalyticalScatterCurvePlot(
        title = title,
        points = points,
        primaryCurve = primaryCurve,
        primaryLegend = primaryLegend,
        secondaryCurve = secondaryCurve,
        secondaryLegend = secondaryLegend,
        emptyHint = "Add valid data points (mass > 0 for qₜ plots) to visualize kinetics.",
        modifier = modifier.testTag("kinetics_chart_canvas")
    )
}

/**
 * Interactive Compose Canvas plot for Isotherm mode (qₑ vs Cₑ with Langmuir & Freundlich curves,
 * plus linearized Langmuir and Freundlich views).
 */
@Composable
fun IsothermChartCanvas(
    rows: List<ComputedIsothermRow>,
    fit: IsothermFitSummary,
    chartView: IsothermChartView,
    concUnit: ConcUnit,
    modifier: Modifier = Modifier
) {
    val validPts = remember(rows) { rows.filter { it.isValid && it.ce > 0.0 && (it.qeMgPerG ?: 0.0) > 0.0 } }
    val points = remember(validPts, chartView) {
        when (chartView) {
            IsothermChartView.QE_VS_CE -> validPts.map { PlotPoint(it.ce, it.qeMgPerG!!) }
            IsothermChartView.LINEAR_LANGMUIR -> validPts.map { PlotPoint(it.ce, it.ce / it.qeMgPerG!!) }
            IsothermChartView.LINEAR_FREUNDLICH -> validPts.map { PlotPoint(ln(it.ce), ln(it.qeMgPerG!!)) }
        }
    }

    val title = when (chartView) {
        IsothermChartView.QE_VS_CE -> "qₑ (mg/g) vs. Cₑ (${concUnit.symbol})"
        IsothermChartView.LINEAR_LANGMUIR -> "Langmuir: Cₑ / qₑ vs. Cₑ"
        IsothermChartView.LINEAR_FREUNDLICH -> "Freundlich: ln(qₑ) vs. ln(Cₑ)"
    }

    val bestIsLangmuir = fit.bestModel != IsothermModelType.FREUNDLICH
    val primaryCurve: ((Double) -> Double?)? = remember(fit, chartView, bestIsLangmuir) {
        when (chartView) {
            IsothermChartView.QE_VS_CE -> {
                if (bestIsLangmuir) {
                    fit.langmuir?.let { lang -> { ce: Double -> AdsorptionMathEngine.predictLangmuirQe(ce, lang) } }
                        ?: fit.freundlich?.let { fr -> { ce: Double -> AdsorptionMathEngine.predictFreundlichQe(ce, fr) } }
                } else {
                    fit.freundlich?.let { fr -> { ce: Double -> AdsorptionMathEngine.predictFreundlichQe(ce, fr) } }
                        ?: fit.langmuir?.let { lang -> { ce: Double -> AdsorptionMathEngine.predictLangmuirQe(ce, lang) } }
                }
            }
            IsothermChartView.LINEAR_LANGMUIR -> fit.langmuir?.let { lang ->
                { ce: Double -> lang.slope * ce + lang.intercept }
            }
            IsothermChartView.LINEAR_FREUNDLICH -> fit.freundlich?.let { fr ->
                { lnCe: Double -> fr.invN * lnCe + fr.interceptLnKf }
            }
        }
    }

    val primaryLegend = when (chartView) {
        IsothermChartView.QE_VS_CE -> if (bestIsLangmuir && fit.langmuir != null) {
            "Langmuir (Best)"
        } else if (!bestIsLangmuir && fit.freundlich != null) {
            "Freundlich (Best)"
        } else null
        IsothermChartView.LINEAR_LANGMUIR -> fit.langmuir?.let { "R² ${AdsorptionMathEngine.formatR2(it.rSquared)}" }
        IsothermChartView.LINEAR_FREUNDLICH -> fit.freundlich?.let { "R² ${AdsorptionMathEngine.formatR2(it.rSquared)}" }
    }

    val secondaryCurve: ((Double) -> Double?)? = remember(fit, chartView, bestIsLangmuir) {
        if (chartView == IsothermChartView.QE_VS_CE && fit.langmuir != null && fit.freundlich != null) {
            if (bestIsLangmuir) {
                { ce: Double -> AdsorptionMathEngine.predictFreundlichQe(ce, fit.freundlich) }
            } else {
                { ce: Double -> AdsorptionMathEngine.predictLangmuirQe(ce, fit.langmuir) }
            }
        } else null
    }
    val secondaryLegend = if (chartView == IsothermChartView.QE_VS_CE && secondaryCurve != null) {
        if (bestIsLangmuir) "Freundlich" else "Langmuir"
    } else null

    AnalyticalScatterCurvePlot(
        title = title,
        points = points,
        primaryCurve = primaryCurve,
        primaryLegend = primaryLegend,
        secondaryCurve = secondaryCurve,
        secondaryLegend = secondaryLegend,
        emptyHint = "Add at least 3 valid isotherm points (mass > 0, Cₑ > 0) to view the plot.",
        modifier = modifier.testTag("isotherm_chart_canvas")
    )
}

@Composable
private fun AnalyticalScatterCurvePlot(
    title: String,
    points: List<PlotPoint>,
    primaryCurve: ((Double) -> Double?)?,
    primaryLegend: String?,
    secondaryCurve: ((Double) -> Double?)?,
    secondaryLegend: String?,
    emptyHint: String,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val tickFormat = remember { DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US)) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryPurple,
                modifier = Modifier.weight(1f)
            )
        }

        if (primaryLegend != null || secondaryLegend != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(modifier = Modifier.size(8.dp).background(PrimaryPurple, CircleShape))
                    Text("Observed", style = MaterialTheme.typography.labelSmall, color = TickLabelColor)
                }
                if (primaryLegend != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(modifier = Modifier.width(14.dp).height(2.5.dp).background(PrimaryPurple, RoundedCornerShape(2.dp)))
                        Text(primaryLegend, style = MaterialTheme.typography.labelSmall, color = PrimaryPurple, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (secondaryLegend != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(modifier = Modifier.width(14.dp).height(2.5.dp).background(AccentOrange, RoundedCornerShape(2.dp)))
                        Text(secondaryLegend, style = MaterialTheme.typography.labelSmall, color = AccentOrange, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (points.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = emptyHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = TickLabelColor
                )
            }
            return@Column
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
        ) {
            val rawMinX = points.minOf { it.x }
            val rawMaxX = points.maxOf { it.x }
            val spanX = max(rawMaxX - rawMinX, 0.001)
            val minX = if (rawMinX >= 0.0) {
                if (rawMinX <= spanX * 0.25) 0.0 else max(0.0, rawMinX - spanX * 0.06)
            } else {
                rawMinX - spanX * 0.06
            }
            val maxX = rawMaxX + spanX * 0.08

            val rawMinY = points.minOf { it.y }
            val rawMaxY = points.maxOf { it.y }
            val spanY = max(rawMaxY - rawMinY, 0.001)
            val minY = if (rawMinY >= 0.0) {
                if (rawMinY <= spanY * 0.25) 0.0 else max(0.0, rawMinY - spanY * 0.08)
            } else {
                rawMinY - spanY * 0.08
            }
            val maxY = rawMaxY + spanY * 0.12

            val paddingLeft = 48.dp.toPx()
            val paddingBottom = 20.dp.toPx()
            val paddingTop = 10.dp.toPx()
            val paddingRight = 14.dp.toPx()

            val plotWidth = size.width - paddingLeft - paddingRight
            val plotHeight = size.height - paddingTop - paddingBottom
            if (plotWidth <= 0f || plotHeight <= 0f) return@Canvas

            fun toCanvasX(x: Double): Float =
                (paddingLeft + ((x - minX) / (maxX - minX)) * plotWidth).toFloat()

            fun toCanvasY(y: Double): Float =
                (paddingTop + plotHeight - ((y - minY) / (maxY - minY)) * plotHeight).toFloat()

            val labelStyle = TextStyle(
                color = TickLabelColor,
                fontSize = 9.sp,
                fontFamily = FontFamily.SansSerif
            )

            // X grid & ticks
            val numTicks = 5
            val xStep = (maxX - minX) / numTicks
            for (i in 0..numTicks) {
                val tv = minX + i * xStep
                val cx = toCanvasX(tv)
                drawLine(
                    color = GridLineColor,
                    start = Offset(cx, paddingTop),
                    end = Offset(cx, paddingTop + plotHeight),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
                val labelText = tickFormat.format(tv)
                val measured = textMeasurer.measure(labelText, labelStyle)
                drawText(
                    textMeasurer = textMeasurer,
                    text = labelText,
                    topLeft = Offset(cx - measured.size.width / 2f, paddingTop + plotHeight + 4.dp.toPx()),
                    style = labelStyle
                )
            }

            // Y grid & ticks
            val yStep = (maxY - minY) / numTicks
            for (i in 0..numTicks) {
                val tv = minY + i * yStep
                val cy = toCanvasY(tv)
                drawLine(
                    color = GridLineColor,
                    start = Offset(paddingLeft, cy),
                    end = Offset(paddingLeft + plotWidth, cy),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
                val labelText = tickFormat.format(tv)
                val measured = textMeasurer.measure(labelText, labelStyle)
                drawText(
                    textMeasurer = textMeasurer,
                    text = labelText,
                    topLeft = Offset(paddingLeft - measured.size.width - 6.dp.toPx(), cy - measured.size.height / 2f),
                    style = labelStyle
                )
            }

            // Axes
            drawLine(
                color = AxisLineColor,
                start = Offset(paddingLeft, paddingTop),
                end = Offset(paddingLeft, paddingTop + plotHeight),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = AxisLineColor,
                start = Offset(paddingLeft, paddingTop + plotHeight),
                end = Offset(paddingLeft + plotWidth, paddingTop + plotHeight),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Clip curves to plot area
            clipRect(
                left = paddingLeft,
                top = paddingTop,
                right = paddingLeft + plotWidth,
                bottom = paddingTop + plotHeight
            ) {
                val steps = 120
                val dx = (maxX - minX) / steps

                // Secondary curve (dashed orange)
                if (secondaryCurve != null) {
                    val path = Path()
                    var started = false
                    for (s in 0..steps) {
                        val xv = minX + s * dx
                        val yv = secondaryCurve(xv)
                        if (yv != null && yv.isFinite()) {
                            val cx = toCanvasX(xv)
                            val cy = toCanvasY(yv)
                            if (!started) {
                                path.moveTo(cx, cy)
                                started = true
                            } else {
                                path.lineTo(cx, cy)
                            }
                        }
                    }
                    if (started) {
                        drawPath(
                            path = path,
                            color = AccentOrange,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            )
                        )
                    }
                }

                // Primary best-fit curve (solid purple)
                if (primaryCurve != null) {
                    val path = Path()
                    var started = false
                    for (s in 0..steps) {
                        val xv = minX + s * dx
                        val yv = primaryCurve(xv)
                        if (yv != null && yv.isFinite()) {
                            val cx = toCanvasX(xv)
                            val cy = toCanvasY(yv)
                            if (!started) {
                                path.moveTo(cx, cy)
                                started = true
                            } else {
                                path.lineTo(cx, cy)
                            }
                        }
                    }
                    if (started) {
                        drawPath(
                            path = path,
                            color = PrimaryPurple,
                            style = Stroke(
                                width = 2.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        )
                    }
                }
            }

            // Data points (purple with crisp white halo)
            val pointRadius = 5.dp.toPx()
            for (p in points) {
                val cx = toCanvasX(p.x)
                val cy = toCanvasY(p.y)
                if (cx in paddingLeft..(paddingLeft + plotWidth) && cy in paddingTop..(paddingTop + plotHeight)) {
                    drawCircle(color = Color.White, radius = pointRadius + 2.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(color = PrimaryPurple, radius = pointRadius, center = Offset(cx, cy))
                }
            }
        }
    }
}
