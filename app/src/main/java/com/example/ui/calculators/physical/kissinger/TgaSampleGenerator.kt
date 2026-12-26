package com.example.ui.calculators.physical.kissinger

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import java.util.Locale
import java.util.UUID
import kotlin.math.exp

/**
 * Generates a crisp synthetic 4-heating-rate TGA plot image for polymer/hydrogel
 * thermal degradation (β = 5, 10, 15, 20 °C/min; 100–600 °C; 0–100% Weight; ~12.4% residual char).
 */
object TgaSampleGenerator {

    const val WIDTH_PX = 1200
    const val HEIGHT_PX = 760

    private const val PLOT_LEFT = 152f
    private const val PLOT_RIGHT = 1124f
    private const val PLOT_TOP = 88f
    private const val PLOT_BOTTOM = 640f

    const val T_MIN = 100.0
    const val T_MAX = 600.0
    const val Y_MIN = 0.0
    const val Y_MAX = 100.0
    const val RESIDUAL_CHAR_PCT = 12.4

    // Sigmoidal center temperatures shifted monotonically with heating rate β (Ea ≈ 140 kJ/mol)
    private val sampleCurveSpecs = listOf(
        Triple(5.0, 342.0, 0xFF6750A4),
        Triple(10.0, 360.0, 0xFF0D9488),
        Triple(15.0, 372.0, 0xFFEA580C),
        Triple(20.0, 381.0, 0xFFDB2777)
    )

    fun sampleCalibration(tempUnit: TgaTempUnit = TgaTempUnit.CELSIUS): TgaCalibration2D = TgaCalibration2D(
        origin = TgaNormPoint(PLOT_LEFT.toDouble() / WIDTH_PX, PLOT_BOTTOM.toDouble() / HEIGHT_PX),
        xMax = TgaNormPoint(PLOT_RIGHT.toDouble() / WIDTH_PX, PLOT_BOTTOM.toDouble() / HEIGHT_PX),
        yMax = TgaNormPoint(PLOT_LEFT.toDouble() / WIDTH_PX, PLOT_TOP.toDouble() / HEIGHT_PX),
        tMin = if (tempUnit == TgaTempUnit.CELSIUS) T_MIN else T_MIN + 273.15,
        tMax = if (tempUnit == TgaTempUnit.CELSIUS) T_MAX else T_MAX + 273.15,
        yMin = Y_MIN,
        yMaxVal = Y_MAX
    )

    private fun weightAtTemp(tC: Double, tCenterC: Double, widthC: Double = 24.0): Double {
        // Gentle moisture plateau (~100% -> 98.8%), sharp single-step degradation to 12.4% char
        val step = 1.0 / (1.0 + exp(-(tC - tCenterC) / widthC))
        val slightDrift = -0.002 * (tC - T_MIN)
        return (100.0 + slightDrift - (100.0 - RESIDUAL_CHAR_PCT - 0.8) * step)
            .coerceIn(RESIDUAL_CHAR_PCT, 100.0)
    }

    /** Generates pre-traced curves aligned to the synthetic sample TGA image. */
    fun generateSampleCurves(tempUnit: TgaTempUnit = TgaTempUnit.CELSIUS): List<TgaCurve> {
        val cal = sampleCalibration(tempUnit)
        val sampleTempsC = listOf(110.0, 180.0, 250.0, 295.0, 320.0, 340.0, 355.0, 370.0, 385.0, 405.0, 430.0, 470.0, 530.0, 590.0)
        return sampleCurveSpecs.map { (beta, tMid, colorHex) ->
            val betaLabel = beta.toInt().toString()
            val pts = sampleTempsC.mapNotNull { tC ->
                val w = weightAtTemp(tC, tMid)
                val tDisplay = if (tempUnit == TgaTempUnit.CELSIUS) tC else tC + 273.15
                cal.dataToNorm(tDisplay, w)?.let { norm ->
                    TgaTracePoint("sp_${betaLabel}_${UUID.randomUUID().toString().take(6)}", norm.x, norm.y)
                }
            }
            TgaCurve(
                id = "beta_$betaLabel",
                betaText = betaLabel,
                colorHex = colorHex,
                points = pts
            )
        }
    }

    fun generateSampleTgaBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH_PX, HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 1.5f
        }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(51, 65, 85)
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 27f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        fun xFor(t: Double): Float = PLOT_LEFT + (((t - T_MIN) / (T_MAX - T_MIN)).toFloat()) * (PLOT_RIGHT - PLOT_LEFT)
        fun yFor(w: Double): Float = PLOT_BOTTOM - (((w - Y_MIN) / (Y_MAX - Y_MIN)).toFloat()) * (PLOT_BOTTOM - PLOT_TOP)

        // Grid & ticks
        for (tTick in 100..600 step 100) {
            val px = xFor(tTick.toDouble())
            canvas.drawLine(px, PLOT_TOP, px, PLOT_BOTTOM, gridPaint)
            tickPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(tTick.toString(), px, PLOT_BOTTOM + 34f, tickPaint)
        }
        for (yTick in 0..100 step 20) {
            val py = yFor(yTick.toDouble())
            canvas.drawLine(PLOT_LEFT, py, PLOT_RIGHT, py, gridPaint)
            tickPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("$yTick", PLOT_LEFT - 14f, py + 8f, tickPaint)
        }

        // Border frame
        canvas.drawRect(PLOT_LEFT, PLOT_TOP, PLOT_RIGHT, PLOT_BOTTOM, axisPaint)

        // Title & axis labels
        canvas.drawText("Synthetic Polymer TGA Thermogram (4 Heating Rates)", (PLOT_LEFT + PLOT_RIGHT) / 2f, 48f, titlePaint)
        canvas.drawText("Temperature (°C)", (PLOT_LEFT + PLOT_RIGHT) / 2f, HEIGHT_PX - 28f, labelPaint)

        canvas.save()
        canvas.rotate(-90f, 46f, (PLOT_TOP + PLOT_BOTTOM) / 2f)
        canvas.drawText("Weight (%)", 46f, (PLOT_TOP + PLOT_BOTTOM) / 2f + 8f, labelPaint)
        canvas.restore()

        // Curves
        sampleCurveSpecs.forEachIndexed { idx, (beta, tMid, colorHex) ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorHex.toInt()
                strokeWidth = 5.2f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val path = Path()
            val steps = 160
            for (k in 0..steps) {
                val tC = T_MIN + (T_MAX - T_MIN) * k / steps.toDouble()
                val w = weightAtTemp(tC, tMid)
                val px = xFor(tC)
                val py = yFor(w)
                if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            canvas.drawPath(path, paint)

            // Crisp legend chip inside upper-right corner
            val lx = PLOT_RIGHT - 210f
            val ly = PLOT_TOP + 38f + idx * 32f
            canvas.drawLine(lx, ly - 7f, lx + 34f, ly - 7f, paint)
            legendPaint.color = colorHex.toInt()
            canvas.drawText(String.format(Locale.US, "β = %.0f °C/min", beta), lx + 46f, ly, legendPaint)
        }

        // Subtle residual char note
        tickPaint.textAlign = Paint.Align.RIGHT
        tickPaint.color = Color.rgb(100, 116, 139)
        tickPaint.textSize = 19f
        canvas.drawText("Residual char ≈ 12.4%", PLOT_RIGHT - 18f, yFor(RESIDUAL_CHAR_PCT) + 28f, tickPaint)

        return bmp
    }
}
