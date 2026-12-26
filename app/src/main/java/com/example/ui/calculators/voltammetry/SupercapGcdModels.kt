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
import kotlin.math.max

enum class CellConfig(val label: String, val shortLabel: String) {
    THREE_ELECTRODE("3-Electrode Half-Cell", "3-Electrode"),
    TWO_ELECTRODE("2-Electrode Symmetric Cell", "2-Electrode")
}

enum class GcdInputSource(val label: String) {
    FROM_GCD("From GCD Params / Curve"),
    FROM_CV_LOOP("From CV Loop Area")
}

enum class GcdCurrentUnit(val label: String) {
    MA("mA"),
    A("A"),
    A_G("A/g")
}

enum class GcdTimeUnit(val label: String) {
    SECONDS("s"),
    MINUTES("min"),
    HOURS("h");

    fun toSeconds(value: Double): Double = when (this) {
        SECONDS -> value
        MINUTES -> value * 60.0
        HOURS -> value * 3600.0
    }
}

enum class GcdIrUnit(val label: String) {
    MV("mV"),
    V("V");

    fun toVolts(value: Double): Double = when (this) {
        MV -> value / 1000.0
        V -> value
    }
}

enum class GcdPinKind(val shortLabel: String, val fullLabel: String) {
    T_START("t₀", "Charge Start (t₀, Vmin)"),
    V_PEAK("Vmax", "Charge Peak (t_peak, Vmax)"),
    V_IR_DROP("IR", "Post-IR Drop (t_peak, V_after_IR)"),
    T_END("t_end", "Discharge End (t_end, Vmin)")
}

data class GcdAnalysisResult(
    val cellConfig: CellConfig,
    val source: GcdInputSource,
    val currentAmps: Double?,
    val currentDensityAG: Double?,
    val dischargeTimeS: Double,
    val chargeTimeS: Double?,
    val deltaVNominalV: Double,
    val irDropV: Double,
    val deltaVEffV: Double,
    val specificCapacitanceFg: Double,
    val arealCapacitanceMfCm2: Double?,
    val specificCapacityMahG: Double,
    val specificCapacityCG: Double,
    val energyDensityWhKg: Double,
    val powerDensityWKg: Double,
    val esrOhm: Double?,
    val coulombicEfficiencyPct: Double?
)

data class RagoneRecord(
    val id: String = UUID.randomUUID().toString(),
    val rateLabel: String,
    val currentDensityAG: Double,
    val csFg: Double,
    val energyWhKg: Double,
    val powerWKg: Double
)

object SupercapGcdEngine {

    fun calculateFromGcd(
        cellConfig: CellConfig,
        currentValue: Double,
        currentUnit: GcdCurrentUnit,
        dischargeTimeS: Double,
        chargeTimeS: Double?,
        deltaVV: Double,
        irDropV: Double,
        activeMassMg: Double,
        electrodeAreaCm2: Double?
    ): GcdAnalysisResult? {
        if (!currentValue.isFinite() || currentValue <= 0.0) return null
        if (!dischargeTimeS.isFinite() || dischargeTimeS <= 0.0) return null
        if (!deltaVV.isFinite() || deltaVV <= 0.0) return null
        if (!activeMassMg.isFinite() || activeMassMg <= 0.0) return null

        val massG = activeMassMg / 1000.0
        val currentAmps = when (currentUnit) {
            GcdCurrentUnit.MA -> currentValue * 1e-3
            GcdCurrentUnit.A -> currentValue
            GcdCurrentUnit.A_G -> currentValue * massG
        }
        val jAG = currentAmps / massG
        val safeIrV = irDropV.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val deltaVEff = max(0.001, deltaVV - safeIrV)

        // Specific capacitance Cs = I * Δtd / (m * ΔVeff) [F/g]
        val csFg = (currentAmps * dischargeTimeS) / (massG * deltaVEff)
        val caMfCm2 = electrodeAreaCm2?.takeIf { it > 0.0 }?.let { area ->
            (currentAmps * dischargeTimeS) / (area * deltaVEff) * 1000.0
        }

        // Specific capacity Qs: C/g and mAh/g (1 mAh = 3.6 C)
        val qsCG = (currentAmps * dischargeTimeS) / massG
        val qsMahG = qsCG / 3.6

        // Energy density (Wh/kg):
        // 2-Electrode symmetric cell: E = (1/2) * C_cell * ΔV² / 3.6
        // 3-Electrode half-cell estimated symmetric cell: E_sym = Cs * ΔV² / (8 * 3.6)
        val energyWhKg = when (cellConfig) {
            CellConfig.TWO_ELECTRODE -> (0.5 * csFg * deltaVEff * deltaVEff) / 3.6
            CellConfig.THREE_ELECTRODE -> (csFg * deltaVEff * deltaVEff) / (8.0 * 3.6)
        }
        val powerWKg = (3600.0 * energyWhKg) / dischargeTimeS

        // ESR using full charge -> discharge current reversal (ΔI = 2I)
        val esrOhm = if (safeIrV > 0.0 && currentAmps > 0.0) {
            safeIrV / (2.0 * currentAmps)
        } else null

        val cePct = chargeTimeS?.takeIf { it.isFinite() && it > 0.0 }?.let { tc ->
            (dischargeTimeS / tc) * 100.0
        }

        if (!csFg.isFinite() || !energyWhKg.isFinite() || !powerWKg.isFinite()) return null

        return GcdAnalysisResult(
            cellConfig = cellConfig,
            source = GcdInputSource.FROM_GCD,
            currentAmps = currentAmps,
            currentDensityAG = jAG,
            dischargeTimeS = dischargeTimeS,
            chargeTimeS = chargeTimeS?.takeIf { it > 0.0 },
            deltaVNominalV = deltaVV,
            irDropV = safeIrV,
            deltaVEffV = deltaVEff,
            specificCapacitanceFg = csFg,
            arealCapacitanceMfCm2 = caMfCm2,
            specificCapacityMahG = qsMahG,
            specificCapacityCG = qsCG,
            energyDensityWhKg = energyWhKg,
            powerDensityWKg = powerWKg,
            esrOhm = esrOhm,
            coulombicEfficiencyPct = cePct
        )
    }

    fun calculateFromCvLoop(
        cellConfig: CellConfig,
        loopAreaAV: Double,
        scanRateMvS: Double,
        deltaVV: Double,
        activeMassMg: Double,
        electrodeAreaCm2: Double?
    ): GcdAnalysisResult? {
        if (!loopAreaAV.isFinite() || loopAreaAV <= 0.0) return null
        if (!scanRateMvS.isFinite() || scanRateMvS <= 0.0) return null
        if (!deltaVV.isFinite() || deltaVV <= 0.0) return null
        if (!activeMassMg.isFinite() || activeMassMg <= 0.0) return null

        val massG = activeMassMg / 1000.0
        val nuVs = scanRateMvS / 1000.0
        val tEffS = deltaVV / nuVs // half-cycle discharge time equivalent

        val csFg = loopAreaAV / (2.0 * massG * nuVs * deltaVV)
        val caMfCm2 = electrodeAreaCm2?.takeIf { it > 0.0 }?.let { area ->
            (loopAreaAV / (2.0 * area * nuVs * deltaVV)) * 1000.0
        }
        val qHalfC = loopAreaAV / (2.0 * nuVs)
        val qsCG = qHalfC / massG
        val qsMahG = qsCG / 3.6

        val energyWhKg = when (cellConfig) {
            CellConfig.TWO_ELECTRODE -> (0.5 * csFg * deltaVV * deltaVV) / 3.6
            CellConfig.THREE_ELECTRODE -> (csFg * deltaVV * deltaVV) / (8.0 * 3.6)
        }
        val powerWKg = (3600.0 * energyWhKg) / tEffS
        val approxJAG = (qHalfC / tEffS) / massG

        if (!csFg.isFinite() || !energyWhKg.isFinite() || !powerWKg.isFinite()) return null

        return GcdAnalysisResult(
            cellConfig = cellConfig,
            source = GcdInputSource.FROM_CV_LOOP,
            currentAmps = qHalfC / tEffS,
            currentDensityAG = approxJAG,
            dischargeTimeS = tEffS,
            chargeTimeS = null,
            deltaVNominalV = deltaVV,
            irDropV = 0.0,
            deltaVEffV = deltaVV,
            specificCapacitanceFg = csFg,
            arealCapacitanceMfCm2 = caMfCm2,
            specificCapacityMahG = qsMahG,
            specificCapacityCG = qsCG,
            energyDensityWhKg = energyWhKg,
            powerDensityWKg = powerWKg,
            esrOhm = null,
            coulombicEfficiencyPct = null
        )
    }

    /** Sample multi-rate retention curve for a typical activated carbon supercapacitor. */
    fun sampleRagonePoints(): List<RagoneRecord> = listOf(
        RagoneRecord(rateLabel = "1 A/g", currentDensityAG = 1.0, csFg = 248.0, energyWhKg = 8.6, powerWKg = 250.0),
        RagoneRecord(rateLabel = "2 A/g", currentDensityAG = 2.0, csFg = 226.0, energyWhKg = 7.8, powerWKg = 500.0),
        RagoneRecord(rateLabel = "5 A/g", currentDensityAG = 5.0, csFg = 194.0, energyWhKg = 6.7, powerWKg = 1250.0),
        RagoneRecord(rateLabel = "10 A/g", currentDensityAG = 10.0, csFg = 165.0, energyWhKg = 5.7, powerWKg = 2500.0)
    )
}

/**
 * Generates a realistic GCD charge-discharge triangle bitmap (0–250 s, 0–1.0 V)
 * with a clear 40 mV IR drop at the charge -> discharge reversal for photo digitizing.
 */
object GcdSampleGenerator {
    const val WIDTH_PX = 1200
    const val HEIGHT_PX = 760
    private const val PLOT_LEFT = 152f
    private const val PLOT_RIGHT = 1120f
    private const val PLOT_TOP = 92f
    private const val PLOT_BOTTOM = 638f

    const val T_MIN = 0.0
    const val T_MAX = 250.0
    const val V_MIN = 0.0
    const val V_MAX = 1.10

    fun sampleCalibration(): CvCalibration2D = CvCalibration2D(
        origin = CvNormPoint(PLOT_LEFT / WIDTH_PX, PLOT_BOTTOM / HEIGHT_PX),
        xMax = CvNormPoint(PLOT_RIGHT / WIDTH_PX, PLOT_BOTTOM / HEIGHT_PX),
        yMax = CvNormPoint(PLOT_LEFT / WIDTH_PX, PLOT_TOP / HEIGHT_PX),
        eMin = T_MIN,
        eMax = T_MAX,
        iMin = V_MIN,
        iMax = V_MAX
    )

    fun samplePins(): Map<GcdPinKind, CvNormPoint> {
        val cal = sampleCalibration()
        return buildMap {
            cal.dataToNorm(10.0, 0.0)?.let { put(GcdPinKind.T_START, it) }
            cal.dataToNorm(130.0, 1.00)?.let { put(GcdPinKind.V_PEAK, it) }
            cal.dataToNorm(130.0, 0.96)?.let { put(GcdPinKind.V_IR_DROP, it) }
            cal.dataToNorm(245.0, 0.0)?.let { put(GcdPinKind.T_END, it) }
        }
    }

    fun generateSampleGcdBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH_PX, HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(226, 232, 240); strokeWidth = 1.5f }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 41, 59); strokeWidth = 3f; style = Paint.Style.STROKE }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(51, 65, 85); textSize = 23f }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42); textSize = 27f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER
        }
        val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(79, 70, 229); strokeWidth = 5.5f; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }

        fun xFor(t: Double) = PLOT_LEFT + ((t - T_MIN) / (T_MAX - T_MIN)).toFloat() * (PLOT_RIGHT - PLOT_LEFT)
        fun yFor(v: Double) = PLOT_BOTTOM - ((v - V_MIN) / (V_MAX - V_MIN)).toFloat() * (PLOT_BOTTOM - PLOT_TOP)

        tickPaint.textAlign = Paint.Align.CENTER
        var t = T_MIN
        while (t <= T_MAX + 1e-6) {
            val px = xFor(t)
            canvas.drawLine(px, PLOT_TOP, px, PLOT_BOTTOM, gridPaint)
            canvas.drawText(String.format(Locale.US, "%.0f", t), px, PLOT_BOTTOM + 36f, tickPaint)
            t += 50.0
        }

        tickPaint.textAlign = Paint.Align.RIGHT
        var v = V_MIN
        while (v <= V_MAX + 1e-6) {
            val py = yFor(v)
            canvas.drawLine(PLOT_LEFT, py, PLOT_RIGHT, py, gridPaint)
            canvas.drawText(String.format(Locale.US, "%.1f", v), PLOT_LEFT - 14f, py + 8f, tickPaint)
            v += 0.2
        }

        canvas.drawRect(PLOT_LEFT, PLOT_TOP, PLOT_RIGHT, PLOT_BOTTOM, axisPaint)
        canvas.drawText("Sample Supercapacitor GCD Curve · 1 A/g (ΔV_IR = 40 mV)", (PLOT_LEFT + PLOT_RIGHT) / 2f, 52f, labelPaint)
        canvas.drawText("Time t (s)", (PLOT_LEFT + PLOT_RIGHT) / 2f, HEIGHT_PX - 26f, labelPaint)
        canvas.save()
        canvas.rotate(-90f, 48f, (PLOT_TOP + PLOT_BOTTOM) / 2f)
        canvas.drawText("Potential V (V)", 48f, (PLOT_TOP + PLOT_BOTTOM) / 2f + 10f, labelPaint)
        canvas.restore()

        val path = Path().apply {
            moveTo(xFor(10.0), yFor(0.0))
            lineTo(xFor(130.0), yFor(1.00))
            lineTo(xFor(130.0), yFor(0.96))
            lineTo(xFor(245.0), yFor(0.0))
        }
        canvas.drawPath(path, curvePaint)
        val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 38, 38); textSize = 20f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("← IR Drop (40 mV)", xFor(136.0), yFor(0.98) + 6f, hintPaint)
        return bmp
    }
}
