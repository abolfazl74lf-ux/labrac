package com.example.ui.calculators.voltammetry

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

enum class TafelInputMode(val label: String) {
    DIGITIZE_IMAGE("Digitize Image"),
    TABLE_CSV("Table / CSV")
}

enum class TafelPlotType(val label: String) {
    TAFEL_E_VS_LOGJ("Tafel (E vs log|j|)"),
    LSV_J_VS_E("LSV (j vs E)")
}

enum class TafelToolMode(val label: String) {
    CALIBRATE("Calibrate"),
    TRACE("Trace"),
    ADJUST("Adjust")
}

enum class TafelCurrentUnit(val label: String) {
    MA_CM2("mA/cm²"),
    UA_CM2("µA/cm²"),
    A_CM2("A/cm²");

    fun toMaCm2(value: Double): Double = when (this) {
        MA_CM2 -> value
        UA_CM2 -> value * 1e-3
        A_CM2 -> value * 1e3
    }
}

data class CorrosionAlloyPreset(
    val id: String,
    val label: String,
    val equivalentWeight: Double?, // g/eq
    val densityGCm3: Double?,      // g/cm³
    val isCustom: Boolean = false
)

val CORROSION_ALLOY_PRESETS = listOf(
    CorrosionAlloyPreset("fe", "Fe / Steel", equivalentWeight = 27.92, densityGCm3 = 7.87),
    CorrosionAlloyPreset("cu", "Copper (Cu)", equivalentWeight = 31.77, densityGCm3 = 8.96),
    CorrosionAlloyPreset("al", "Aluminum (Al)", equivalentWeight = 8.99, densityGCm3 = 2.70),
    CorrosionAlloyPreset("zn", "Zinc (Zn)", equivalentWeight = 32.69, densityGCm3 = 7.14),
    CorrosionAlloyPreset("custom", "Custom", equivalentWeight = null, densityGCm3 = null, isCustom = true)
)

data class TafelDataRow(
    val id: String = UUID.randomUUID().toString(),
    val eOrEtaVText: String,
    val jText: String,
    val includeInFit: Boolean = true
)

data class TafelAnalysisResult(
    val tafelSlopeMvDec: Double,
    val rSquared: Double,
    val interceptEtaV: Double,           // η at log10|j_mA_cm2| = 0 (i.e., 1 mA/cm²)
    val transferCoeffAlpha: Double,      // α = 2.302585 * R * T / (b_V * F)
    val exchangeCurrentMaCm2: Double,    // j₀ (or i_corr) in mA/cm²
    val exchangeCurrentUaCm2: Double,    // j₀ (or i_corr) in µA/cm²
    val eta10Mv: Double?,                // |η| at 10 mA/cm² in mV
    val eta100Mv: Double?,               // |η| at 100 mA/cm² in mV
    val corrosionRateMmYr: Double?,      // ASTM G102 mm/yr
    val corrosionRateMpy: Double?,       // ASTM G102 mils/yr
    val plotPoints: List<Pair<Double, Double>>, // (log10|j in mA/cm²|, |η| in V)
    val usedRowCount: Int
)

object TafelEngine {
    const val LN10 = 2.302585092994046
    const val ASTM_G102_CONST = 3.27e-3
    const val MM_YR_TO_MPY = 39.3700787

    /**
     * Fits the linear Tafel equation |η| = a + b_V * log10(|j| in mA/cm²) via OLS.
     * Supports both Tafel (E vs log10|j|) and LSV (j vs E) inputs.
     */
    fun analyzePoints(
        rawPoints: List<Pair<Double, Double>>, // (|η| in V, |j| in mA/cm²)
        tempKelvin: Double = 298.15,
        equivalentWeight: Double? = null,
        densityGCm3: Double? = null
    ): TafelAnalysisResult? {
        val valid = rawPoints.mapNotNull { (etaV, jMaCm2) ->
            val absEta = abs(etaV)
            val absJ = abs(jMaCm2)
            if (!absEta.isFinite() || !absJ.isFinite() || absJ <= 1e-12) null
            else log10(absJ) to absEta
        }
        if (valid.size < 2) return null

        val fit = RandlesSevcikEngine.fitOls(valid) ?: return null
        val slopeVPerDec = abs(fit.slope)
        if (slopeVPerDec < 1e-6 || !slopeVPerDec.isFinite()) return null

        val slopeMvDec = slopeVPerDec * 1000.0
        val alpha = (LN10 * RandlesSevcikEngine.R_GAS_J_MOL_K * tempKelvin) /
            (slopeVPerDec * RandlesSevcikEngine.FARADAY_C_MOL)

        // Fit with positive slope magnitude for standard Tafel extrapolation: η = a + b * log10|j|
        val j0Log = -fit.intercept / fit.slope
        val j0MaCm2 = if (j0Log.isFinite() && j0Log in -15.0..6.0) 10.0.pow(j0Log) else Double.NaN
        val j0Safe = j0MaCm2.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val j0UaCm2 = j0Safe * 1000.0

        val eta10V = (fit.intercept + fit.slope * 1.0).takeIf { it.isFinite() }?.let { abs(it) }
        val eta100V = (fit.intercept + fit.slope * 2.0).takeIf { it.isFinite() }?.let { abs(it) }

        val crMmYr = if (
            j0UaCm2 > 0.0 &&
            equivalentWeight != null && equivalentWeight > 0.0 &&
            densityGCm3 != null && densityGCm3 > 0.0
        ) {
            (ASTM_G102_CONST * j0UaCm2 * equivalentWeight) / densityGCm3
        } else null

        return TafelAnalysisResult(
            tafelSlopeMvDec = slopeMvDec,
            rSquared = fit.rSquared,
            interceptEtaV = fit.intercept,
            transferCoeffAlpha = alpha,
            exchangeCurrentMaCm2 = j0Safe,
            exchangeCurrentUaCm2 = j0UaCm2,
            eta10Mv = eta10V?.times(1000.0),
            eta100Mv = eta100V?.times(1000.0),
            corrosionRateMmYr = crMmYr,
            corrosionRateMpy = crMmYr?.times(MM_YR_TO_MPY),
            plotPoints = valid.sortedBy { it.first },
            usedRowCount = valid.size
        )
    }

    /** Sample HER electrocatalyst dataset (η in V vs. RHE, j in mA/cm², b ≈ 58 mV/dec). */
    fun sampleHerRows(): List<TafelDataRow> = listOf(
        TafelDataRow(eOrEtaVText = "0.080", jText = "0.95"),
        TafelDataRow(eOrEtaVText = "0.105", jText = "2.55"),
        TafelDataRow(eOrEtaVText = "0.125", jText = "5.62"),
        TafelDataRow(eOrEtaVText = "0.140", jText = "10.2"),
        TafelDataRow(eOrEtaVText = "0.165", jText = "27.4"),
        TafelDataRow(eOrEtaVText = "0.185", jText = "60.5")
    )

    /** Sample mild steel corrosion dataset (η in V, i in µA/cm², anodic branch b ≈ 65 mV/dec). */
    fun sampleSteelCorrosionRows(): List<TafelDataRow> = listOf(
        TafelDataRow(eOrEtaVText = "0.050", jText = "48"),
        TafelDataRow(eOrEtaVText = "0.080", jText = "140"),
        TafelDataRow(eOrEtaVText = "0.110", jText = "410"),
        TafelDataRow(eOrEtaVText = "0.140", jText = "1210"),
        TafelDataRow(eOrEtaVText = "0.170", jText = "3520")
    )

    fun parseCsvRows(raw: String): List<TafelDataRow> {
        val out = mutableListOf<TafelDataRow>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val tokens = trimmed.split(Regex("[,;\\t\\s]+")).filter { it.isNotBlank() }
            if (tokens.size < 2) return@forEach
            val x = tokens[0].replace(',', '.').toDoubleOrNull() ?: return@forEach
            val y = tokens[1].replace(',', '.').toDoubleOrNull() ?: return@forEach
            out.add(
                TafelDataRow(
                    eOrEtaVText = VoltammetryMathEngine.formatCompact(x, 4),
                    jText = VoltammetryMathEngine.formatCompact(y, 4),
                    includeInFit = true
                )
            )
        }
        return out
    }
}

/**
 * Generates a crisp synthetic Tafel plot (η vs. log10|j|, HER catalyst b ≈ 42 mV/dec)
 * for instant testing of Tab 3's image digitizer.
 */
object TafelSampleGenerator {
    const val WIDTH_PX = 1200
    const val HEIGHT_PX = 760
    private const val PLOT_LEFT = 160f
    private const val PLOT_RIGHT = 1120f
    private const val PLOT_TOP = 92f
    private const val PLOT_BOTTOM = 638f

    const val X_MIN = -2.0 // log10(|j| mA/cm²)
    const val X_MAX = 2.0
    const val Y_MIN = 0.0  // η (V)
    const val Y_MAX = 0.40

    fun sampleCalibration(): CvCalibration2D = CvCalibration2D(
        origin = CvNormPoint(PLOT_LEFT / WIDTH_PX, PLOT_BOTTOM / HEIGHT_PX),
        xMax = CvNormPoint(PLOT_RIGHT / WIDTH_PX, PLOT_BOTTOM / HEIGHT_PX),
        yMax = CvNormPoint(PLOT_LEFT / WIDTH_PX, PLOT_TOP / HEIGHT_PX),
        eMin = X_MIN,
        eMax = X_MAX,
        iMin = Y_MIN,
        iMax = Y_MAX
    )

    fun sampleNormPoints(): List<CvNormPoint> {
        val cal = sampleCalibration()
        return listOf(-1.2, -0.6, 0.0, 0.6, 1.1).mapNotNull { logJ ->
            val eta = 0.145 + 0.042 * logJ
            cal.dataToNorm(logJ, eta)
        }
    }

    fun generateSampleTafelBitmap(): Bitmap {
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
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 27f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(13, 148, 136)
            strokeWidth = 5.5f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        fun xFor(lx: Double) = PLOT_LEFT + ((lx - X_MIN) / (X_MAX - X_MIN)).toFloat() * (PLOT_RIGHT - PLOT_LEFT)
        fun yFor(ey: Double) = PLOT_BOTTOM - ((ey - Y_MIN) / (Y_MAX - Y_MIN)).toFloat() * (PLOT_BOTTOM - PLOT_TOP)

        tickPaint.textAlign = Paint.Align.CENTER
        var x = X_MIN
        while (x <= X_MAX + 1e-6) {
            val px = xFor(x)
            canvas.drawLine(px, PLOT_TOP, px, PLOT_BOTTOM, gridPaint)
            canvas.drawText(String.format(Locale.US, "%.1f", x), px, PLOT_BOTTOM + 36f, tickPaint)
            x += 0.5
        }

        tickPaint.textAlign = Paint.Align.RIGHT
        var y = Y_MIN
        while (y <= Y_MAX + 1e-6) {
            val py = yFor(y)
            canvas.drawLine(PLOT_LEFT, py, PLOT_RIGHT, py, gridPaint)
            canvas.drawText(String.format(Locale.US, "%.2f", y), PLOT_LEFT - 14f, py + 8f, tickPaint)
            y += 0.05
        }

        canvas.drawRect(PLOT_LEFT, PLOT_TOP, PLOT_RIGHT, PLOT_BOTTOM, axisPaint)
        canvas.drawText("Sample HER Tafel Plot · b ≈ 42 mV/dec", (PLOT_LEFT + PLOT_RIGHT) / 2f, 52f, labelPaint)
        canvas.drawText("log₁₀(|j| / mA·cm⁻²)", (PLOT_LEFT + PLOT_RIGHT) / 2f, HEIGHT_PX - 26f, labelPaint)

        canvas.save()
        canvas.rotate(-90f, 48f, (PLOT_TOP + PLOT_BOTTOM) / 2f)
        canvas.drawText("Overpotential η (V)", 48f, (PLOT_TOP + PLOT_BOTTOM) / 2f + 10f, labelPaint)
        canvas.restore()

        val path = Path()
        for (k in 0..80) {
            val logJ = -1.8 + k * (3.6 / 80.0)
            // Linear Tafel region with slight high-current mass-transport bend above logJ > 1.2
            val bend = if (logJ > 1.2) 0.055 * (logJ - 1.2) * (logJ - 1.2) else 0.0
            val eta = (0.145 + 0.042 * logJ + bend).coerceIn(Y_MIN, Y_MAX)
            val px = xFor(logJ)
            val py = yFor(eta)
            if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        canvas.drawPath(path, curvePaint)
        return bmp
    }
}
