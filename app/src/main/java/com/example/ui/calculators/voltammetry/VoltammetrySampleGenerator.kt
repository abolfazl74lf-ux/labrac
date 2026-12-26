package com.example.ui.calculators.voltammetry

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Generates a crisp synthetic reversible duck-shaped Cyclic Voltammogram (CV)
 * for 5 mM K₃[Fe(CN)₆] / [Fe(CN)₆]⁴⁻ at 50 mV/s (-0.2 to +0.7 V vs. Ag/AgCl, -80 to +80 µA).
 */
object VoltammetrySampleGenerator {

    const val WIDTH_PX = 1200
    const val HEIGHT_PX = 760

    private const val PLOT_LEFT = 168f
    private const val PLOT_RIGHT = 1116f
    private const val PLOT_TOP = 92f
    private const val PLOT_BOTTOM = 638f

    const val E_MIN = -0.2
    const val E_MAX = 0.7
    const val I_MIN = -80.0
    const val I_MAX = 80.0

    fun sampleCalibration(): CvCalibration2D = CvCalibration2D(
        origin = CvNormPoint(PLOT_LEFT / WIDTH_PX, PLOT_BOTTOM / HEIGHT_PX),
        xMax = CvNormPoint(PLOT_RIGHT / WIDTH_PX, PLOT_BOTTOM / HEIGHT_PX),
        yMax = CvNormPoint(PLOT_LEFT / WIDTH_PX, PLOT_TOP / HEIGHT_PX),
        eMin = E_MIN,
        eMax = E_MAX,
        iMin = I_MIN,
        iMax = I_MAX
    )

    fun samplePeakPins(): List<CvPeakPin> {
        val cal = sampleCalibration()
        return listOfNotNull(
            cal.dataToNorm(0.252, 55.2)?.let { CvPeakPin(kind = CvPeakKind.ANODIC_PEAK, point = it) },
            cal.dataToNorm(0.188, -54.8)?.let { CvPeakPin(kind = CvPeakKind.CATHODIC_PEAK, point = it) }
        )
    }

    /** Produces normalized duck-shaped CV vertices matching the drawn sample bitmap. */
    fun generateSampleCvDataPoints(): List<CvDataPoint> {
        val e0 = 0.220
        val forward = ArrayList<CvDataPoint>(90)
        val reverse = ArrayList<CvDataPoint>(90)

        // Forward (anodic) scan: -0.20 V -> +0.70 V
        for (k in 0..85) {
            val e = E_MIN + (E_MAX - E_MIN) * (k / 85.0)
            val iCap = 4.2 // small double-layer charging current (µA)
            val x = (e - e0)
            // Duck-shaped anodic wave: sharp rise past E0, peak at +0.252 V (~55 µA), Cottrell t^(-1/2) tail
            val peak = 51.0 * exp(-((x - 0.032) * (x - 0.032)) / (2.0 * 0.048 * 0.048))
            val tail = if (x > 0.032) {
                23.0 * (1.0 - exp(-(x - 0.032) / 0.035)) / sqrt(1.0 + (x - 0.032) / 0.14)
            } else 0.0
            val baselineRise = 2.0 * (1.0 / (1.0 + exp(-(x - 0.02) / 0.045)))
            forward.add(CvDataPoint(e, (iCap + peak + tail + baselineRise).coerceIn(-78.0, 78.0)))
        }

        // Reverse (cathodic) scan: +0.70 V -> -0.20 V
        for (k in 0..85) {
            val e = E_MAX - (E_MAX - E_MIN) * (k / 85.0)
            val iCap = -4.2
            val x = (e - e0)
            val peak = -50.6 * exp(-((x + 0.032) * (x + 0.032)) / (2.0 * 0.048 * 0.048))
            val tail = if (x < -0.032) {
                -22.5 * (1.0 - exp(-((-x) - 0.032) / 0.035)) / sqrt(1.0 + ((-x) - 0.032) / 0.14)
            } else 0.0
            val baselineDrop = -2.0 * (1.0 / (1.0 + exp((x + 0.02) / 0.045)))
            // Smoothly join switching potential at +0.70 V
            val switchBlend = exp(-(E_MAX - e) / 0.018)
            val forwardAtEnd = forward.last().i
            val rawRev = iCap + peak + tail + baselineDrop
            val blended = rawRev * (1.0 - switchBlend) + forwardAtEnd * switchBlend
            reverse.add(CvDataPoint(e, blended.coerceIn(-78.0, 78.0)))
        }

        return forward + reverse
    }

    fun generateSampleCvBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH_PX, HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 1.5f
        }
        val zeroLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            strokeWidth = 2.2f
        }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(51, 65, 85)
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(67, 56, 202)
            strokeWidth = 5f
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }

        fun xFor(e: Double): Float =
            PLOT_LEFT + (((e - E_MIN) / (E_MAX - E_MIN)).toFloat()) * (PLOT_RIGHT - PLOT_LEFT)

        fun yFor(i: Double): Float =
            PLOT_BOTTOM - (((i - I_MIN) / (I_MAX - I_MIN)).toFloat()) * (PLOT_BOTTOM - PLOT_TOP)

        // Vertical grid & X ticks
        tickPaint.textAlign = Paint.Align.CENTER
        var eTick = E_MIN
        while (eTick <= E_MAX + 1e-6) {
            val x = xFor(eTick)
            canvas.drawLine(x, PLOT_TOP, x, PLOT_BOTTOM, if (abs(eTick) < 1e-4) zeroLinePaint else gridPaint)
            val txt = String.format(Locale.US, "%+.1f", if (abs(eTick) < 1e-4) 0.0 else eTick)
            canvas.drawText(txt, x, PLOT_BOTTOM + 36f, tickPaint)
            eTick += 0.1
        }

        // Horizontal grid & Y ticks
        tickPaint.textAlign = Paint.Align.RIGHT
        var iTick = I_MIN
        while (iTick <= I_MAX + 1e-6) {
            val y = yFor(iTick)
            canvas.drawLine(PLOT_LEFT, y, PLOT_RIGHT, y, if (abs(iTick) < 1e-4) zeroLinePaint else gridPaint)
            val txt = String.format(Locale.US, "%.0f", if (abs(iTick) < 1e-4) 0.0 else iTick)
            canvas.drawText(txt, PLOT_LEFT - 16f, y + 8f, tickPaint)
            iTick += 20.0
        }

        // Frame border
        canvas.drawRect(PLOT_LEFT, PLOT_TOP, PLOT_RIGHT, PLOT_BOTTOM, axisPaint)

        // Title & axis labels
        canvas.drawText("5 mM K₃[Fe(CN)₆] · 0.1 M KCl · ν = 50 mV/s (GCE)", (PLOT_LEFT + PLOT_RIGHT) / 2f, 52f, titlePaint)
        canvas.drawText("Potential E (V vs. Ag/AgCl)", (PLOT_LEFT + PLOT_RIGHT) / 2f, HEIGHT_PX - 26f, labelPaint)

        canvas.save()
        canvas.rotate(-90f, 50f, (PLOT_TOP + PLOT_BOTTOM) / 2f)
        canvas.drawText("Current I (µA)", 50f, (PLOT_TOP + PLOT_BOTTOM) / 2f + 10f, labelPaint)
        canvas.restore()

        // Draw reversible duck-shaped CV curve
        val pts = generateSampleCvDataPoints()
        val path = Path().apply {
            pts.forEachIndexed { idx, pt ->
                val px = xFor(pt.e)
                val py = yFor(pt.i)
                if (idx == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(26, 67, 56, 202)
            style = Paint.Style.FILL
        }
        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, curvePaint)

        // Subtle directional scan hint annotations
        val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("→ Oxidation (Anodic)", xFor(0.45), yFor(56.0), hintPaint)
        canvas.drawText("← Reduction (Cathodic)", xFor(0.02), yFor(-62.0), hintPaint)

        return bmp
    }
}
