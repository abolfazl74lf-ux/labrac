package com.example.ui.calculators.uvvis

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import kotlin.math.exp
import kotlin.math.tanh

/**
 * Generates a crisp synthetic UV-Vis absorbance spectrum modeled after anatase TiO₂ nanoparticles
 * (~3.20 eV band gap, sharp fundamental absorption edge around 365–390 nm) with clean labeled axes
 * spanning 200–800 nm and 0.0–2.0 Absorbance.
 *
 * Normalized plot rectangle constants are exposed so default calibration pins align directly onto
 * the drawn axes on initial load.
 */
object UvVisSampleSpectrumGenerator {

    const val PLOT_LEFT_NORM = 0.11f
    const val PLOT_RIGHT_NORM = 0.94f
    const val PLOT_TOP_NORM = 0.09f
    const val PLOT_BOTTOM_NORM = 0.83f

    const val LAMBDA_MIN = 200.0
    const val LAMBDA_MAX = 800.0
    const val Y_MIN = 0.0
    const val Y_MAX = 2.0

    fun generateSampleAbsorbanceBitmap(width: Int = 1200, height: Int = 720): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Crisp lab white background
        canvas.drawColor(Color.WHITE)

        val left = width * PLOT_LEFT_NORM
        val right = width * PLOT_RIGHT_NORM
        val top = height * PLOT_TOP_NORM
        val bottom = height * PLOT_BOTTOM_NORM
        val plotW = right - left
        val plotH = bottom - top

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(229, 232, 240)
            strokeWidth = 1.6f
        }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(42, 49, 64)
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(42, 49, 64)
            strokeWidth = 2.5f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(55, 65, 81)
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(31, 41, 55)
            textSize = 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(103, 80, 164)
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        // Horizontal grid lines & Y ticks: 0.0 .. 2.0 (step 0.5)
        val ySteps = 4
        for (i in 0..ySteps) {
            val frac = i / ySteps.toFloat()
            val yVal = Y_MIN + frac * (Y_MAX - Y_MIN)
            val yPx = bottom - frac * plotH
            canvas.drawLine(left, yPx, right, yPx, gridPaint)
            canvas.drawLine(left - 10f, yPx, left, yPx, tickPaint)

            val label = String.format(java.util.Locale.US, "%.1f", yVal)
            val tw = labelPaint.measureText(label)
            canvas.drawText(label, left - tw - 18f, yPx + 8f, labelPaint)
        }

        // Vertical grid lines & X ticks: 200 .. 800 nm (step 100 nm)
        val xTicks = listOf(200, 300, 400, 500, 600, 700, 800)
        for (tick in xTicks) {
            val frac = ((tick - LAMBDA_MIN) / (LAMBDA_MAX - LAMBDA_MIN)).toFloat()
            val xPx = left + frac * plotW
            canvas.drawLine(xPx, top, xPx, bottom, gridPaint)
            canvas.drawLine(xPx, bottom, xPx, bottom + 10f, tickPaint)

            val label = tick.toString()
            val tw = labelPaint.measureText(label)
            canvas.drawText(label, xPx - tw / 2f, bottom + 36f, labelPaint)
        }

        // Subtle chart frame
        canvas.drawRect(left, top, right, bottom, axisPaint)

        // Axis titles
        val xTitle = "Wavelength λ (nm)"
        canvas.drawText(
            xTitle,
            left + plotW / 2f - titlePaint.measureText(xTitle) / 2f,
            height - 28f,
            titlePaint
        )

        val yTitle = "Absorbance (A)"
        canvas.save()
        canvas.rotate(-90f, 38f, top + plotH / 2f)
        canvas.drawText(
            yTitle,
            38f - titlePaint.measureText(yTitle) / 2f,
            top + plotH / 2f,
            titlePaint
        )
        canvas.restore()

        // Sample header label inside plot upper-right
        val badge = "Synthetic TiO₂ UV-Vis Reference"
        val bw = subtitlePaint.measureText(badge)
        canvas.drawText(badge, right - bw - 22f, top + 36f, subtitlePaint)

        // Realistic TiO₂-like UV-Vis absorption curve:
        // High UV absorbance (~1.75–1.90) below 320 nm, steep band-edge drop around 355–395 nm,
        // gentle Urbach tail reaching baseline (~0.06) in visible region (430–800 nm).
        val path = Path()
        val samples = 600
        for (i in 0..samples) {
            val frac = i / samples.toFloat()
            val lambda = LAMBDA_MIN + frac * (LAMBDA_MAX - LAMBDA_MIN)

            // Smooth semiconductor absorption edge centered at ~358 nm
            val edge = 0.5 * (1.0 - tanh((lambda - 358.0) / 27.0))
            // Mild exciton shoulder around 305 nm
            val shoulder = 0.16 * exp(-((lambda - 285.0) * (lambda - 285.0)) / (2.0 * 48.0 * 48.0))
            // Small scattering tail in visible range
            val baseline = 0.045 + 0.055 * exp(-(lambda - 200.0) / 240.0)
            val absorbance = (baseline + 1.62 * edge + shoulder).coerceIn(0.02, 1.96)

            val xPx = left + frac * plotW
            val yPx = bottom - ((absorbance - Y_MIN) / (Y_MAX - Y_MIN)).toFloat() * plotH

            if (i == 0) path.moveTo(xPx, yPx) else path.lineTo(xPx, yPx)
        }

        val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(103, 80, 164) // Matches PrimaryPurple aesthetic
            strokeWidth = 4.2f
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawPath(path, curvePaint)

        return bitmap
    }
}
