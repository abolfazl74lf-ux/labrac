package com.example.ui.calculators.tga

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Pure Kotlin thermogravimetric data engine:
 * - Parses two-column CSV/TXT/XY exports (auto-skips headers, handles , / \t / ; / space)
 * - Generates 3 realistic multi-step synthetic thermograms (both vector points AND plot bitmaps)
 * - Provides sorting, 100% normalization, and quick T5%/residue summary calculation
 */
object TgaDtgEngine {

    private const val PLOT_W = 1200
    private const val PLOT_H = 720

    // Plot interior matching default calibration corners on synthetic TGA bitmaps
    const val DEFAULT_ORIGIN_U = 0.12f
    const val DEFAULT_XMAX_U = 0.94f
    const val DEFAULT_YMAX_V = 0.10f
    const val DEFAULT_ORIGIN_V = 0.84f

    fun defaultCalibration(
        tMinC: Double = 25.0,
        tMaxC: Double = 800.0,
        yUnit: TgaDtgYUnit = TgaDtgYUnit.WEIGHT_PCT,
        initialMassMg: Double = 10.0
    ): TgaDtgCalibration2D {
        val yMax = when (yUnit) {
            TgaDtgYUnit.WEIGHT_PCT -> 105.0
            TgaDtgYUnit.MASS_MG -> (initialMassMg.coerceAtLeast(0.1) * 1.05)
        }
        return TgaDtgCalibration2D(
            origin = TgaDtgNormPoint(DEFAULT_ORIGIN_U, DEFAULT_ORIGIN_V),
            xMax = TgaDtgNormPoint(DEFAULT_XMAX_U, DEFAULT_ORIGIN_V),
            yMax = TgaDtgNormPoint(DEFAULT_ORIGIN_U, DEFAULT_YMAX_V),
            tMinC = tMinC,
            tMaxC = tMaxC,
            yMin = 0.0,
            yMaxVal = yMax
        )
    }

    /**
     * Sigmoid step helper: returns fraction transitioning smoothly from 0 -> 1 around [tMid].
     */
    private fun logistic(t: Double, tMid: Double, width: Double): Double {
        val z = ((t - tMid) / width).coerceIn(-40.0, 40.0)
        return 1.0 / (1.0 + exp(-z))
    }

    /**
     * Generates realistic synthetic (T, Weight%) curve points for the requested preset.
     */
    fun generateSamplePoints(preset: TgaDtgSamplePreset, pointCount: Int = 96): List<TgaDtgPoint> {
        val cal = defaultCalibration(preset.tMinC, preset.tMaxC, TgaDtgYUnit.WEIGHT_PCT, preset.initialMassMg)
        val n = pointCount.coerceAtLeast(24)
        val result = ArrayList<TgaDtgPoint>(n)
        for (i in 0 until n) {
            val frac = i.toDouble() / (n - 1).toDouble()
            val t = preset.tMinC + frac * (preset.tMaxC - preset.tMinC)
            val wPct = evaluateSampleWeightPct(preset, t)
            val norm = cal.dataToNorm(t, wPct)
            result.add(
                TgaDtgPoint(
                    id = "samp_${preset.name.lowercase(Locale.US).take(4)}_$i",
                    temperatureC = t,
                    weightPct = wPct,
                    normU = norm?.u,
                    normV = norm?.v
                )
            )
        }
        return result
    }

    fun evaluateSampleWeightPct(preset: TgaDtgSamplePreset, t: Double): Double {
        return when (preset) {
            TgaDtgSamplePreset.HYDROGEL_NANOCOMPOSITE -> {
                // 3 Steps: Moisture 11%, Crosslinker/Side-chains 24%, Polymer Backbone 51% + 14% TiO2 Ash
                val loss1 = 11.0 * logistic(t, 92.0, 14.0)
                val loss2 = 24.0 * logistic(t, 268.0, 18.0)
                val loss3 = 51.0 * logistic(t, 412.0, 22.0)
                (100.0 - loss1 - loss2 - loss3).coerceIn(13.8, 100.0)
            }

            TgaDtgSamplePreset.CALCIUM_OXALATE -> {
                // CaC2O4·H2O textbook stoichiometric decomposition:
                // Step 1: -H2O (12.3%) around 185 °C
                // Step 2: -CO  (19.2%) around 475 °C
                // Step 3: -CO2 (30.1%) around 715 °C -> 38.4% CaO ash
                val loss1 = 12.3 * logistic(t, 185.0, 13.0)
                val loss2 = 19.2 * logistic(t, 475.0, 15.0)
                val loss3 = 30.1 * logistic(t, 715.0, 17.0)
                (100.0 - loss1 - loss2 - loss3).coerceIn(38.2, 100.0)
            }

            TgaDtgSamplePreset.FLAME_RETARDANT_POLYMER -> {
                // N2 · 2 Steps (initial additive/ester 26%, main chain 46%) + 28% Char
                val loss1 = 26.0 * logistic(t, 332.0, 16.0)
                val loss2 = 46.0 * logistic(t, 468.0, 24.0)
                (100.0 - loss1 - loss2).coerceIn(27.8, 100.0)
            }
        }
    }

    /**
     * Generates a crisp synthetic TGA plot Bitmap for practicing 2D photo calibration & curve tracing.
     */
    fun generateSampleBitmap(preset: TgaDtgSamplePreset): Bitmap {
        val bitmap = Bitmap.createBitmap(PLOT_W, PLOT_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val left = PLOT_W * DEFAULT_ORIGIN_U
        val right = PLOT_W * DEFAULT_XMAX_U
        val top = PLOT_H * DEFAULT_YMAX_V
        val bottom = PLOT_H * DEFAULT_ORIGIN_V
        val plotW = right - left
        val plotH = bottom - top

        val yMin = 0.0
        val yMax = 105.0

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 1.6f
            pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
        }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(51, 65, 85)
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        val yLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(51, 65, 85)
            textSize = 23f
            textAlign = Paint.Align.RIGHT
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(71, 85, 105)
            textSize = 21f
            textAlign = Paint.Align.RIGHT
        }

        // Subtle grid & ticks
        val xTicks = 5
        for (i in 0..xTicks) {
            val f = i.toFloat() / xTicks
            val x = left + f * plotW
            val tVal = preset.tMinC + f * (preset.tMaxC - preset.tMinC)
            if (i in 1 until xTicks) {
                canvas.drawLine(x, top, x, bottom, gridPaint)
            }
            canvas.drawLine(x, bottom, x, bottom + 10f, axisPaint)
            canvas.drawText(String.format(Locale.US, "%.0f", tVal), x, bottom + 36f, labelPaint)
        }

        val yTicks = listOf(0.0, 20.0, 40.0, 60.0, 80.0, 100.0)
        yTicks.forEach { yVal ->
            val fy = ((yVal - yMin) / (yMax - yMin)).toFloat()
            val y = bottom - fy * plotH
            if (yVal > 0.0) canvas.drawLine(left, y, right, y, gridPaint)
            canvas.drawLine(left - 10f, y, left, y, axisPaint)
            canvas.drawText(String.format(Locale.US, "%.0f", yVal), left - 18f, y + 8f, yLabelPaint)
        }

        // Outer plot box
        canvas.drawRect(left, top, right, bottom, axisPaint)

        // Curve fill & stroke
        val highRes = 260
        val curvePath = Path()
        val fillPath = Path()
        for (i in 0..highRes) {
            val frac = i.toDouble() / highRes
            val t = preset.tMinC + frac * (preset.tMaxC - preset.tMinC)
            val w = evaluateSampleWeightPct(preset, t)
            val x = left + frac.toFloat() * plotW
            val fy = ((w - yMin) / (yMax - yMin)).toFloat()
            val y = bottom - fy * plotH
            if (i == 0) {
                curvePath.moveTo(x, y)
                fillPath.moveTo(x, bottom)
                fillPath.lineTo(x, y)
            } else {
                curvePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(right, bottom)
        fillPath.close()

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(28, 15, 118, 110)
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 118, 110)
            strokeWidth = 5f
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawPath(fillPath, fillPaint)
        canvas.drawPath(curvePath, strokePaint)

        // Titles & axis labels
        canvas.drawText(preset.defaultSampleName, left, top - 24f, titlePaint)
        canvas.drawText("${preset.atmosphere.label} · ${formatCompact(preset.heatingRateCPerMin, 0)} °C/min", right, top - 24f, subPaint)
        canvas.drawText("Temperature (°C)", (left + right) / 2f, PLOT_H - 22f, labelPaint)

        canvas.save()
        canvas.rotate(-90f, 36f, (top + bottom) / 2f)
        canvas.drawText("Weight (%)", 36f, (top + bottom) / 2f + 8f, labelPaint)
        canvas.restore()

        return bitmap
    }

    /**
     * Parses a two-column `Temperature, Weight` CSV / TXT / XY text payload.
     * Auto-skips header/comment lines and supports comma, tab, semicolon, or whitespace delimiters.
     */
    fun parseRawCsv(
        rawText: String,
        yUnit: TgaDtgYUnit,
        initialMassMg: Double
    ): List<TgaDtgPoint> {
        val m0 = initialMassMg.coerceAtLeast(0.0001)
        val parsed = ArrayList<TgaDtgPoint>()
        rawText.lineSequence().forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) return@forEachIndexed
            val tokens = trimmed
                .split(Regex("[,;\\t\\s]+"))
                .filter { it.isNotBlank() }
            if (tokens.size < 2) return@forEachIndexed
            val x = tokens[0].replace(",", ".").toDoubleOrNull() ?: return@forEachIndexed
            val y = tokens[1].replace(",", ".").toDoubleOrNull() ?: return@forEachIndexed
            if (!x.isFinite() || !y.isFinite()) return@forEachIndexed
            val weightPct = when (yUnit) {
                TgaDtgYUnit.WEIGHT_PCT -> y
                TgaDtgYUnit.MASS_MG -> (y / m0) * 100.0
            }
            parsed.add(
                TgaDtgPoint(
                    id = "csv_$idx",
                    temperatureC = x,
                    weightPct = weightPct.coerceIn(0.0, 130.0)
                )
            )
        }
        return parsed.sortedBy { it.temperatureC }
    }

    /**
     * Sorts points by temperature ascending and normalizes the starting mass to 100.0%.
     */
    fun sortAndNormalizeTo100(points: List<TgaDtgPoint>, calibration: TgaDtgCalibration2D): List<TgaDtgPoint> {
        if (points.isEmpty()) return emptyList()
        val sorted = points.sortedBy { it.temperatureC }
        val base = sorted.first().weightPct
        if (base <= 0.0001) return sorted
        return sorted.map { pt ->
            val normW = ((pt.weightPct / base) * 100.0).coerceIn(0.0, 130.0)
            val normPt = calibration.dataToNorm(pt.temperatureC, normW)
            pt.copy(
                weightPct = normW,
                normU = normPt?.u ?: pt.normU,
                normV = normPt?.v ?: pt.normV
            )
        }
    }

    /**
     * Computes a compact data range summary (tMin, tMax, final residue %) from current points.
     */
    data class CurveSummary(
        val pointCount: Int,
        val tMinC: Double?,
        val tMaxC: Double?,
        val finalResiduePct: Double?,
        val t5PctC: Double?
    )

    fun summarize(points: List<TgaDtgPoint>): CurveSummary {
        if (points.isEmpty()) {
            return CurveSummary(0, null, null, null, null)
        }
        val sorted = points.sortedBy { it.temperatureC }
        val t5 = interpolateTemperatureAtWeight(sorted, 95.0)
        return CurveSummary(
            pointCount = sorted.size,
            tMinC = sorted.first().temperatureC,
            tMaxC = sorted.last().temperatureC,
            finalResiduePct = sorted.last().weightPct,
            t5PctC = t5
        )
    }

    private fun interpolateTemperatureAtWeight(sorted: List<TgaDtgPoint>, targetPct: Double): Double? {
        if (sorted.size < 2) return null
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (a.weightPct >= targetPct && b.weightPct <= targetPct) {
                val denom = a.weightPct - b.weightPct
                if (abs(denom) < 1e-9) return a.temperatureC
                val frac = (a.weightPct - targetPct) / denom
                return a.temperatureC + frac * (b.temperatureC - a.temperatureC)
            }
        }
        return null
    }

    /**
     * Formats numbers cleanly without trailing zeroes.
     */
    fun formatCompact(value: Double, decimals: Int = 1): String {
        if (!value.isFinite()) return "—"
        val formatted = String.format(Locale.US, "%.${decimals}f", value)
        return if (decimals > 0) {
            formatted.trimEnd('0').trimEnd('.')
        } else {
            value.roundToInt().toString()
        }
    }

    /**
     * Builds a clean CSV text preview / export of the current trace.
     */
    fun buildCsvExport(
        workspace: TgaAnalysisWorkspace
    ): String = buildString {
        val unit = workspace.resolveYUnit()
        val atmo = workspace.resolveAtmosphere()
        appendLine("TGA / DTG Analyzer — LabRAC")
        appendLine("Sample: ${workspace.sampleName}")
        appendLine("Atmosphere: ${atmo.label} | Heating Rate: ${formatCompact(workspace.heatingRateCPerMin, 1)} °C/min | Initial Mass: ${formatCompact(workspace.initialMassMg, 2)} mg")
        val summary = summarize(workspace.points)
        if (summary.pointCount > 0) {
            appendLine(
                "Points: ${summary.pointCount} | Range: ${formatCompact(summary.tMinC ?: 0.0, 1)}–${formatCompact(summary.tMaxC ?: 0.0, 1)} °C | Final Residue: ${formatCompact(summary.finalResiduePct ?: 0.0, 1)}%"
            )
            summary.t5PctC?.let { appendLine("Estimated T5%: ${formatCompact(it, 1)} °C") }
        }
        appendLine()
        appendLine("Temperature_C,Weight_Pct,Mass_mg")
        workspace.points.sortedBy { it.temperatureC }.forEach { pt ->
            val mg = (pt.weightPct / 100.0) * workspace.initialMassMg
            appendLine(
                String.format(Locale.US, "%.2f,%.3f,%.4f", pt.temperatureC, pt.weightPct, mg)
            )
        }
        if (unit == TgaDtgYUnit.MASS_MG) {
            appendLine("# Active Display Unit: Mass mg")
        }
    }
}
