package com.example.ui.calculators.xrd

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object XrdMathEngine {
    // Canonical plot frame inside the 1200x720 synthetic sample XRD bitmap
    const val SAMPLE_WIDTH = 1200
    const val SAMPLE_HEIGHT = 720
    const val PLOT_LEFT_U = 0.10f
    const val PLOT_RIGHT_U = 0.95f
    const val PLOT_TOP_V = 0.10f
    const val PLOT_BOTTOM_V = 0.84f

    /** Reference Anatase TiO2 peaks (Cu Kα, 1.5406 Å): (2θ°, I/I0%, FWHM°) */
    val ANATASE_TIO2_PEAKS: List<Triple<Double, Double, Double>> = listOf(
        Triple(25.28, 100.0, 0.56), // (101)
        Triple(37.80, 20.0, 0.62),  // (004)
        Triple(48.05, 35.0, 0.64),  // (200)
        Triple(53.89, 20.0, 0.66),  // (105)
        Triple(55.06, 20.0, 0.66),  // (211)
        Triple(62.69, 14.0, 0.70),  // (204)
        Triple(75.03, 10.0, 0.74)   // (215)
    )

    fun defaultSampleCalibration(): XrdCalibration2D = XrdCalibration2D(
        origin = XrdNormPoint(PLOT_LEFT_U, PLOT_BOTTOM_V),
        xMax = XrdNormPoint(PLOT_RIGHT_U, PLOT_BOTTOM_V),
        yMax = XrdNormPoint(PLOT_LEFT_U, PLOT_TOP_V),
        twoThetaMin = 10.0,
        twoThetaMax = 80.0,
        intensityMin = 0.0,
        intensityMax = 100.0
    )

    /** Bragg's Law: d = λ / (2 * sin(θ)) where θ = 2θ / 2. */
    fun dSpacingAngstrom(twoThetaDeg: Double, wavelengthA: Double): Double? {
        if (!twoThetaDeg.isFinite() || !wavelengthA.isFinite()) return null
        if (twoThetaDeg <= 0.05 || twoThetaDeg >= 179.9 || wavelengthA <= 0.0) return null
        val thetaRad = (twoThetaDeg * 0.5) * (PI / 180.0)
        val sinTheta = sin(thetaRad)
        if (sinTheta <= 1e-9) return null
        val d = wavelengthA / (2.0 * sinTheta)
        return d.takeIf { it.isFinite() && it > 0.0 }
    }

    /** Inverse Bragg's Law: 2θ = 2 * asin(λ / (2 * d)). */
    fun twoThetaFromDSpacing(dAngstrom: Double, wavelengthA: Double): Double? {
        if (dAngstrom <= 0.0 || wavelengthA <= 0.0) return null
        val ratio = wavelengthA / (2.0 * dAngstrom)
        if (ratio <= 0.0 || ratio >= 1.0) return null
        return 2.0 * kotlin.math.asin(ratio) * (180.0 / PI)
    }

    fun parseDouble(raw: String): Double? {
        val cleaned = raw.trim().replace(",", ".")
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    /** Normalizes all peak relative intensities so the strongest peak equals 100.0%. */
    fun normalizePeaks(peaks: List<XrdPeak>): List<XrdPeak> {
        if (peaks.isEmpty()) return emptyList()
        val maxRaw = peaks.maxOfOrNull { it.rawIntensity.coerceAtLeast(0.0) } ?: return peaks
        if (maxRaw <= 1e-9) return peaks
        return peaks.map { pk ->
            pk.copy(relIntensity = (pk.rawIntensity / maxRaw * 100.0).coerceIn(0.0, 100.0))
        }
    }

    fun sortPeaks(peaks: List<XrdPeak>, mode: XrdPeakSortMode): List<XrdPeak> = when (mode) {
        XrdPeakSortMode.TWO_THETA -> peaks.sortedBy { it.twoThetaDeg }
        XrdPeakSortMode.INTENSITY -> peaks.sortedByDescending { it.relIntensity }
    }

    fun formatCompact(value: Double, decimals: Int = 2): String =
        String.format(Locale.US, "%.${decimals}f", value)

    /**
     * Parses raw two-column diffractometer files (.xy, .txt, .csv): `2theta, intensity`.
     * Supports comma, semicolon, tab, or whitespace delimiters; skips header/comment lines.
     */
    fun parseXyData(rawText: String): List<XrdXyPoint> {
        val points = mutableListOf<XrdXyPoint>()
        val splitRegex = Regex("[,;\\s\\t]+")
        rawText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//") || trimmed.startsWith("'")) {
                return@forEach
            }
            val parts = trimmed.split(splitRegex).filter { it.isNotBlank() }
            if (parts.size < 2) return@forEach
            val x = parts[0].toDoubleOrNull() ?: return@forEach
            val y = parts[1].toDoubleOrNull() ?: return@forEach
            if (x.isFinite() && y.isFinite() && x in 0.5..179.5) {
                points += XrdXyPoint(x, y)
            }
        }
        return points.sortedBy { it.twoTheta }
    }

    /**
     * Builds a calibration whose bounds tightly frame the imported raw XY diffractogram.
     */
    fun calibrationForXyData(points: List<XrdXyPoint>): XrdCalibration2D {
        if (points.isEmpty()) return defaultSampleCalibration()
        val xMin = points.minOf { it.twoTheta }
        val xMax = points.maxOf { it.twoTheta }
        val yMin = min(0.0, points.minOf { it.intensity })
        val rawYMax = points.maxOf { it.intensity }
        val yMax = if (rawYMax > yMin) rawYMax * 1.08 else yMin + 100.0
        return XrdCalibration2D(
            origin = XrdNormPoint(PLOT_LEFT_U, PLOT_BOTTOM_V),
            xMax = XrdNormPoint(PLOT_RIGHT_U, PLOT_BOTTOM_V),
            yMax = XrdNormPoint(PLOT_LEFT_U, PLOT_TOP_V),
            twoThetaMin = xMin,
            twoThetaMax = if (xMax > xMin) xMax else xMin + 10.0,
            intensityMin = yMin,
            intensityMax = yMax
        )
    }

    /**
     * Automatic local-maxima peak finder with prominence filtering, parabolic peak tip refinement,
     * and linear-interpolated FWHM extraction directly from raw XY intensity arrays.
     */
    fun autoFindPeaks(
        points: List<XrdXyPoint>,
        prominencePct: Double = 6.0,
        minDistanceDeg: Double = 0.55
    ): List<XrdPeak> {
        if (points.size < 5) return emptyList()
        val sorted = points.sortedBy { it.twoTheta }
        val yMin = sorted.minOf { it.intensity }
        val yMax = sorted.maxOf { it.intensity }
        val ySpan = (yMax - yMin).coerceAtLeast(1e-9)
        val minProm = ySpan * (prominencePct.coerceIn(1.0, 60.0) / 100.0)

        data class RawCandidate(val idx: Int, val x: Double, val y: Double, val prominence: Double)

        val candidates = mutableListOf<RawCandidate>()
        for (i in 1 until sorted.lastIndex) {
            val yPrev = sorted[i - 1].intensity
            val yCurr = sorted[i].intensity
            val yNext = sorted[i + 1].intensity
            if (yCurr >= yPrev && yCurr > yNext) {
                // Estimate local valley minima on left and right within a ±3° window
                val xCurr = sorted[i].twoTheta
                var leftMin = yCurr
                for (j in i - 1 downTo 0) {
                    if (xCurr - sorted[j].twoTheta > 3.5) break
                    if (sorted[j].intensity < leftMin) leftMin = sorted[j].intensity
                }
                var rightMin = yCurr
                for (j in i + 1 until sorted.size) {
                    if (sorted[j].twoTheta - xCurr > 3.5) break
                    if (sorted[j].intensity < rightMin) rightMin = sorted[j].intensity
                }
                val base = max(leftMin, rightMin)
                val prom = yCurr - base
                if (prom >= minProm) {
                    // Parabolic 3-point refinement for sub-step 2θ accuracy
                    val denom = (yPrev - 2.0 * yCurr + yNext)
                    val delta = if (abs(denom) > 1e-12) (0.5 * (yPrev - yNext) / denom).coerceIn(-0.5, 0.5) else 0.0
                    val step = ((sorted[i + 1].twoTheta - sorted[i - 1].twoTheta) * 0.5)
                    val refinedX = xCurr + delta * step
                    candidates += RawCandidate(i, refinedX, yCurr, prom)
                }
            }
        }

        // Greedy non-max suppression by height within minDistanceDeg
        val accepted = mutableListOf<RawCandidate>()
        for (cand in candidates.sortedByDescending { it.y }) {
            if (accepted.none { abs(it.x - cand.x) < minDistanceDeg }) {
                accepted += cand
            }
        }

        val maxPeakRaw = accepted.maxOfOrNull { (it.y - yMin).coerceAtLeast(0.0) } ?: 1.0
        val cal = calibrationForXyData(sorted)

        return accepted.sortedBy { it.x }.mapIndexed { idx, c ->
            // Estimate FWHM at half-maximum above local baseline
            val halfLevel = yMin + (c.y - yMin) * 0.5
            var leftX = sorted[c.idx].twoTheta
            for (j in c.idx downTo 1) {
                val y0 = sorted[j - 1].intensity
                val y1 = sorted[j].intensity
                if (y0 <= halfLevel && y1 >= halfLevel && abs(y1 - y0) > 1e-12) {
                    val t = (halfLevel - y0) / (y1 - y0)
                    leftX = sorted[j - 1].twoTheta + t * (sorted[j].twoTheta - sorted[j - 1].twoTheta)
                    break
                }
            }
            var rightX = sorted[c.idx].twoTheta
            for (j in c.idx until sorted.lastIndex) {
                val y0 = sorted[j].intensity
                val y1 = sorted[j + 1].intensity
                if (y0 >= halfLevel && y1 <= halfLevel && abs(y0 - y1) > 1e-12) {
                    val t = (y0 - halfLevel) / (y0 - y1)
                    rightX = sorted[j].twoTheta + t * (sorted[j + 1].twoTheta - sorted[j].twoTheta)
                    break
                }
            }
            val fwhm = (rightX - leftX).takeIf { it in 0.04..6.0 }
            val netRaw = (c.y - yMin).coerceAtLeast(0.0)
            val normPt = cal.dataToNorm(c.x, c.y)
            XrdPeak(
                id = "auto_${idx}_${(c.x * 100).toInt()}",
                twoThetaDeg = c.x,
                rawIntensity = netRaw,
                relIntensity = (netRaw / maxPeakRaw * 100.0).coerceIn(0.0, 100.0),
                fwhmDeg = fwhm,
                fwhmLeftDeg = if (fwhm != null) leftX else null,
                fwhmRightDeg = if (fwhm != null) rightX else null,
                normU = normPt?.u,
                normV = normPt?.v
            )
        }
    }

    /** Generates realistic pseudo-Voigt powder XRD intensity curve for Anatase TiO2 (2θ: 10°–80°). */
    fun generateAnataseSampleData(): List<XrdXyPoint> {
        val points = ArrayList<XrdXyPoint>(1401)
        var step = 0
        while (step <= 1400) {
            val twoTheta = 10.0 + step * 0.05
            // Subtle amorphous/air-scatter low-angle background
            var y = 2.4 * exp(-((twoTheta - 10.0) / 14.0)) + 1.2
            for ((center, height, fwhm) in ANATASE_TIO2_PEAKS) {
                val sigma = fwhm / (2.0 * sqrt(2.0 * kotlin.math.ln(2.0)))
                val gamma = fwhm * 0.5
                val dx = twoTheta - center
                val gauss = exp(-(dx * dx) / (2.0 * sigma * sigma))
                val lorentz = 1.0 / (1.0 + (dx * dx) / (gamma * gamma))
                // Pseudo-Voigt (65% Gaussian / 35% Lorentzian)
                y += height * (0.65 * gauss + 0.35 * lorentz)
            }
            // Tiny deterministic lab noise for authentic diffractogram feel
            val noise = 0.45 * sin(twoTheta * 19.3) * sin(twoTheta * 47.1)
            points += XrdXyPoint(twoTheta, (y + noise).coerceAtLeast(0.0))
            step++
        }
        // Rescale peak max cleanly to 100.0
        val maxY = points.maxOf { it.intensity }.coerceAtLeast(1.0)
        return points.map { it.copy(intensity = it.intensity / maxY * 100.0) }
    }

    fun sampleAnatasePeaks(): List<XrdPeak> {
        val cal = defaultSampleCalibration()
        return ANATASE_TIO2_PEAKS.mapIndexed { idx, (twoTheta, relI, fwhm) ->
            val norm = cal.dataToNorm(twoTheta, relI)
            XrdPeak(
                id = "anatase_$idx",
                twoThetaDeg = twoTheta,
                rawIntensity = relI,
                relIntensity = relI,
                fwhmDeg = fwhm,
                fwhmLeftDeg = twoTheta - fwhm * 0.5,
                fwhmRightDeg = twoTheta + fwhm * 0.5,
                normU = norm?.u,
                normV = norm?.v
            )
        }
    }

    /** Renders a crisp publication-grade 1200×720 powder XRD bitmap for Anatase TiO2. */
    fun generateSampleAnataseBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(SAMPLE_WIDTH, SAMPLE_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val pLeft = SAMPLE_WIDTH * PLOT_LEFT_U
        val pRight = SAMPLE_WIDTH * PLOT_RIGHT_U
        val pTop = SAMPLE_HEIGHT * PLOT_TOP_V
        val pBottom = SAMPLE_HEIGHT * PLOT_BOTTOM_V
        val pW = pRight - pLeft
        val pH = pBottom - pTop

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(40, 100, 116, 139)
            strokeWidth = 1.5f
        }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            strokeWidth = 2.6f
            style = Paint.Style.STROKE
        }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            strokeWidth = 2.2f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(51, 65, 85)
            textSize = 22f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val yLabelPaint = Paint(labelPaint).apply {
            textAlign = Paint.Align.RIGHT
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 26f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 64, 175)
            strokeWidth = 3.2f
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(26, 37, 99, 235)
            style = Paint.Style.FILL
        }

        // Grid + ticks (2θ: 10..80 step 10)
        for (deg in 10..80 step 10) {
            val fx = (deg - 10f) / 70f
            val x = pLeft + fx * pW
            canvas.drawLine(x, pTop, x, pBottom, gridPaint)
            canvas.drawLine(x, pBottom, x, pBottom + 10f, tickPaint)
            canvas.drawText("$deg", x, pBottom + 36f, labelPaint)
        }
        // Y ticks (0..100 step 20)
        for (pct in 0..100 step 20) {
            val fy = pct / 100f
            val y = pBottom - fy * pH
            canvas.drawLine(pLeft, y, pRight, y, gridPaint)
            canvas.drawLine(pLeft - 10f, y, pLeft, y, tickPaint)
            canvas.drawText("$pct", pLeft - 16f, y + 8f, yLabelPaint)
        }

        // Plot border box
        canvas.drawRect(pLeft, pTop, pRight, pBottom, axisPaint)

        // Curve
        val data = generateAnataseSampleData()
        val strokePath = Path()
        val fillPath = Path()
        data.forEachIndexed { idx, pt ->
            val fx = ((pt.twoTheta - 10.0) / 70.0).toFloat()
            val fy = (pt.intensity / 100.0).toFloat().coerceIn(0f, 1.0f)
            val x = pLeft + fx * pW
            val y = pBottom - fy * pH
            if (idx == 0) {
                strokePath.moveTo(x, y)
                fillPath.moveTo(x, pBottom)
                fillPath.lineTo(x, y)
            } else {
                strokePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(pRight, pBottom)
        fillPath.close()
        canvas.drawPath(fillPath, fillPaint)
        canvas.drawPath(strokePath, curvePaint)

        // Axis labels & header
        canvas.drawText("Anatase TiO₂ — Powder XRD (Cu Kα, λ = 1.5406 Å)", (pLeft + pRight) / 2f, pTop - 22f, titlePaint)
        val axisTitlePaint = Paint(titlePaint).apply { textSize = 24f }
        canvas.drawText("2θ (degrees)", (pLeft + pRight) / 2f, SAMPLE_HEIGHT - 22f, axisTitlePaint)

        canvas.save()
        canvas.rotate(-90f, 36f, (pTop + pBottom) / 2f)
        canvas.drawText("Relative Intensity (a.u.)", 36f, (pTop + pBottom) / 2f + 8f, axisTitlePaint)
        canvas.restore()

        // Subtle hkl hint on strongest peak
        val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(71, 85, 105)
            textSize = 18f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val x101 = pLeft + ((25.28f - 10f) / 70f) * pW
        canvas.drawText("25.28° (101)", x101 + 28f, pTop + 26f, hintPaint)

        return bmp
    }

    fun formatPeakSummary(peak: XrdPeak, wavelengthA: Double): String {
        val dStr = dSpacingAngstrom(peak.twoThetaDeg, wavelengthA)
            ?.let { String.format(Locale.US, "d=%.3f Å", it) } ?: "d=—"
        val fwhmStr = peak.fwhmDeg?.let { String.format(Locale.US, " · FWHM=%.2f°", it) } ?: ""
        return String.format(Locale.US, "2θ=%.2f° · %s · I=%.0f%%%s", peak.twoThetaDeg, dStr, peak.relIntensity, fwhmStr)
    }

    fun safeMaxOf(a: Double, b: Double): Double = max(a, b)
    fun safeMinOf(a: Double, b: Double): Double = min(a, b)
}
