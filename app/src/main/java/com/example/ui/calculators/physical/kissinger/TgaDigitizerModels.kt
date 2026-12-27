package com.example.ui.calculators.physical.kissinger

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ThermalKineticsTab(val title: String) {
    KISSINGER("Kissinger (Tp)"),
    TGA_DIGITIZER("TGA Digitizer"),
    OFW_KAS("OFW & KAS")
}

enum class TgaTempUnit(val label: String) {
    CELSIUS("°C"),
    KELVIN("K");

    fun toKelvin(v: Double): Double = if (this == CELSIUS) v + 273.15 else v
    fun fromKelvin(k: Double): Double = if (this == CELSIUS) k - 273.15 else k
}

enum class TgaYMode(val label: String, val unitSuffix: String) {
    WEIGHT_PCT("Weight %", "%"),
    MASS_MG("Mass mg", "mg")
}

enum class TgaToolMode(val label: String) {
    CALIBRATE("Calibrate"),
    TRACE("Trace"),
    ADJUST("Adjust")
}

enum class TgaCalCorner(val label: String) {
    ORIGIN("Origin"),
    X_MAX("T Max"),
    Y_MAX("Y Max")
}

data class TgaNormPoint(
    val x: Double,
    val y: Double
)

data class TgaTracePoint(
    val id: String,
    val nx: Double,
    val ny: Double
)

/**
 * 2D affine calibration defined by 3 freely draggable image corners:
 * - origin -> (tMin, yMin)
 * - xMax   -> (tMax, yMin)
 * - yMax   -> (tMin, yMax)
 * Handles rotated, skewed, or slightly tilted photographs cleanly.
 */
data class TgaCalibration2D(
    val origin: TgaNormPoint = TgaNormPoint(0.14, 0.84),
    val xMax: TgaNormPoint = TgaNormPoint(0.93, 0.84),
    val yMax: TgaNormPoint = TgaNormPoint(0.14, 0.12),
    val tMin: Double = 100.0,
    val tMax: Double = 600.0,
    val yMin: Double = 0.0,
    val yMaxVal: Double = 100.0
) {
    fun normToData(nx: Double, ny: Double): Pair<Double, Double>? {
        val ux = xMax.x - origin.x
        val uy = xMax.y - origin.y
        val vx = yMax.x - origin.x
        val vy = yMax.y - origin.y
        val det = ux * vy - uy * vx
        if (abs(det) < 1e-9) return null
        val dx = nx - origin.x
        val dy = ny - origin.y
        val fx = (dx * vy - dy * vx) / det
        val fy = (ux * dy - uy * dx) / det
        val t = tMin + fx * (tMax - tMin)
        val w = yMin + fy * (yMaxVal - yMin)
        if (!t.isFinite() || !w.isFinite()) return null
        return t to w
    }

    fun dataToNorm(t: Double, w: Double): TgaNormPoint? {
        val dT = tMax - tMin
        val dY = yMaxVal - yMin
        if (abs(dT) < 1e-9 || abs(dY) < 1e-9) return null
        val fx = (t - tMin) / dT
        val fy = (w - yMin) / dY
        val nx = origin.x + fx * (xMax.x - origin.x) + fy * (yMax.x - origin.x)
        val ny = origin.y + fx * (xMax.y - origin.y) + fy * (yMax.y - origin.y)
        if (!nx.isFinite() || !ny.isFinite()) return null
        return TgaNormPoint(nx, ny)
    }
}

data class TgaCurve(
    val id: String,
    val betaText: String,
    val colorHex: Long,
    val points: List<TgaTracePoint> = emptyList()
) {
    val betaValue: Double?
        get() = betaText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 && it.isFinite() }
}

data class ExtractedTgaCurveData(
    val curveId: String,
    val betaValue: Double,
    val colorHex: Long,
    val dataPoints: List<Pair<Double, Double>>,
    val w0: Double,
    val wInf: Double,
    val residualCharPct: Double,
    val alphaPoints: List<Pair<Double, Double>>,
    val tAtAlpha: Map<Double, Double>,
    val dtgPeakTemp: Double?,
    val isReady: Boolean
)

data class TgaIsoRow(
    val betaCPerMin: Double,
    val tempsAtAlphaK: Map<Double, Double>,
    val dtgPeakTempK: Double?
)

data class TgaIsoMatrix(
    val tempUnitName: String = TgaTempUnit.CELSIUS.name,
    val alphas: List<Double> = TgaMathEngine.ICTAC_ALPHAS,
    val rows: List<TgaIsoRow> = emptyList()
)

object TgaMathEngine {
    val ICTAC_ALPHAS: List<Double> = listOf(0.10, 0.20, 0.30, 0.40, 0.50, 0.60, 0.70, 0.80, 0.90)

    val DEFAULT_COLORS: List<Long> = listOf(
        0xFF6750A4, // Purple (5 °C/min)
        0xFF0D9488, // Teal (10 °C/min)
        0xFFEA580C, // Orange (15 °C/min)
        0xFFDB2777, // Magenta (20 °C/min)
        0xFF2563EB, // Blue (extra)
        0xFF059669, // Emerald (extra)
        0xFFD97706  // Amber (extra)
    )

    fun defaultCurves(): List<TgaCurve> = listOf(
        TgaCurve("beta_5", "5", DEFAULT_COLORS[0]),
        TgaCurve("beta_10", "10", DEFAULT_COLORS[1]),
        TgaCurve("beta_15", "15", DEFAULT_COLORS[2]),
        TgaCurve("beta_20", "20", DEFAULT_COLORS[3])
    )

    fun extractCurve(
        curve: TgaCurve,
        cal: TgaCalibration2D,
        yMode: TgaYMode,
        globalW0: Double? = null,
        globalWInf: Double? = null
    ): ExtractedTgaCurveData? {
        val beta = curve.betaValue ?: return null
        val mapped = curve.points
            .mapNotNull { cal.normToData(it.nx, it.ny) }
            .sortedBy { it.first }
        if (mapped.isEmpty()) {
            return ExtractedTgaCurveData(
                curveId = curve.id,
                betaValue = beta,
                colorHex = curve.colorHex,
                dataPoints = emptyList(),
                w0 = 0.0,
                wInf = 0.0,
                residualCharPct = 0.0,
                alphaPoints = emptyList(),
                tAtAlpha = emptyMap(),
                dtgPeakTemp = null,
                isReady = false
            )
        }

        // Collapse duplicate temperatures by averaging weights
        val grouped = linkedMapOf<Double, MutableList<Double>>()
        for ((t, w) in mapped) {
            val existing = grouped[t]
            if (existing == null) grouped[t] = mutableListOf(w) else existing.add(w)
        }
        val rawSortedPts = grouped.entries.map { it.key to it.value.average() }.sortedBy { it.first }
        // Sample ~200 smooth points from the Fritsch–Carlson monotone cubic spline for α(T), OFW/KAS & DTG Tp
        val sortedPts = if (rawSortedPts.size >= 3) {
            TgaKineticsSplineEngine.sampleCalibratedCurve(curve.points, cal, targetPointCount = 200)
                .takeIf { it.size >= 4 } ?: rawSortedPts
        } else {
            rawSortedPts
        }

        val w0Auto = sortedPts.maxOf { it.second }
        val wInfAuto = sortedPts.minOf { it.second }
        val w0 = globalW0 ?: w0Auto
        val wInf = globalWInf ?: wInfAuto
        val span = w0 - wInf

        val residualCharPct = if (yMode == TgaYMode.WEIGHT_PCT) {
            wInfAuto.coerceIn(0.0, 100.0)
        } else {
            if (w0Auto > 1e-9) (wInfAuto / w0Auto * 100.0).coerceIn(0.0, 100.0) else 0.0
        }

        if (sortedPts.size < 4 || span <= 1e-9) {
            return ExtractedTgaCurveData(
                curveId = curve.id,
                betaValue = beta,
                colorHex = curve.colorHex,
                dataPoints = sortedPts,
                w0 = w0,
                wInf = wInf,
                residualCharPct = residualCharPct,
                alphaPoints = emptyList(),
                tAtAlpha = emptyMap(),
                dtgPeakTemp = null,
                isReady = false
            )
        }

        // Normalize conversion α(T) and build non-decreasing monotonic envelope
        val rawAlphas = sortedPts.map { (t, w) -> t to ((w0 - w) / span).coerceIn(0.0, 1.0) }
        val monoAlphas = ArrayList<Pair<Double, Double>>(rawAlphas.size)
        var maxAlphaSoFar = 0.0
        for ((t, a) in rawAlphas) {
            maxAlphaSoFar = max(maxAlphaSoFar, a)
            monoAlphas.add(t to maxAlphaSoFar)
        }

        // Interpolate T(α) at the 9 standard ICTAC levels
        val tAtAlpha = linkedMapOf<Double, Double>()
        for (targetA in ICTAC_ALPHAS) {
            val interpT = interpolateTForAlpha(monoAlphas, targetA)
            if (interpT != null && interpT.isFinite()) {
                tAtAlpha[targetA] = interpT
            }
        }

        // Estimate DTG peak Tp (max |dα/dT| using smoothed local slope)
        val dtgPeakTemp = estimateDtgPeakTemp(monoAlphas)

        return ExtractedTgaCurveData(
            curveId = curve.id,
            betaValue = beta,
            colorHex = curve.colorHex,
            dataPoints = sortedPts,
            w0 = w0,
            wInf = wInf,
            residualCharPct = residualCharPct,
            alphaPoints = rawAlphas,
            tAtAlpha = tAtAlpha,
            dtgPeakTemp = dtgPeakTemp,
            isReady = tAtAlpha.size >= 5
        )
    }

    private fun interpolateTForAlpha(monoPoints: List<Pair<Double, Double>>, targetAlpha: Double): Double? {
        if (monoPoints.size < 2) return null
        if (targetAlpha < monoPoints.first().second || targetAlpha > monoPoints.last().second) {
            return null
        }
        for (i in 0 until monoPoints.size - 1) {
            val (t1, a1) = monoPoints[i]
            val (t2, a2) = monoPoints[i + 1]
            if (targetAlpha >= a1 && targetAlpha <= a2) {
                val da = a2 - a1
                return if (da <= 1e-12) 0.5 * (t1 + t2) else t1 + (targetAlpha - a1) / da * (t2 - t1)
            }
        }
        return null
    }

    private fun estimateDtgPeakTemp(monoPoints: List<Pair<Double, Double>>): Double? {
        if (monoPoints.size < 4) return null
        // Resample onto uniform T grid for smooth finite-difference DTG peak
        val tStart = monoPoints.first().first
        val tEnd = monoPoints.last().first
        val tRange = tEnd - tStart
        if (tRange <= 1e-6) return null
        val n = 60
        val gridT = DoubleArray(n + 1) { tStart + tRange * it / n }
        val gridA = DoubleArray(n + 1) { idx ->
            val t = gridT[idx]
            var valA = monoPoints.last().second
            for (i in 0 until monoPoints.size - 1) {
                val (t1, a1) = monoPoints[i]
                val (t2, a2) = monoPoints[i + 1]
                if (t in t1..t2) {
                    val dt = t2 - t1
                    valA = if (dt <= 1e-12) a1 else a1 + (t - t1) / dt * (a2 - a1)
                    break
                }
            }
            valA
        }

        // Smooth with a 3-tap moving average twice to tame hand-tracing jitter
        var smooth = gridA
        repeat(2) {
            val next = DoubleArray(smooth.size)
            next[0] = smooth[0]
            next[smooth.lastIndex] = smooth.last()
            for (i in 1 until smooth.lastIndex) {
                next[i] = 0.25 * smooth[i - 1] + 0.5 * smooth[i] + 0.25 * smooth[i + 1]
            }
            smooth = next
        }

        var bestSlope = -1.0
        var bestT = gridT[n / 2]
        for (i in 1 until n) {
            val slope = (smooth[i + 1] - smooth[i - 1]) / (gridT[i + 1] - gridT[i - 1])
            if (slope > bestSlope) {
                bestSlope = slope
                bestT = gridT[i]
            }
        }
        return if (bestSlope > 0.0 && bestT.isFinite()) bestT else null
    }

    fun buildIsoMatrix(
        extracted: List<ExtractedTgaCurveData>,
        tempUnit: TgaTempUnit
    ): TgaIsoMatrix {
        val ready = extracted.filter { it.isReady }.sortedBy { it.betaValue }
        val rows = ready.map { curve ->
            val mapK = curve.tAtAlpha.mapValues { (_, t) -> tempUnit.toKelvin(t) }
            val tpK = curve.dtgPeakTemp?.let { tempUnit.toKelvin(it) }
            TgaIsoRow(betaCPerMin = curve.betaValue, tempsAtAlphaK = mapK, dtgPeakTempK = tpK)
        }
        return TgaIsoMatrix(tempUnitName = tempUnit.name, alphas = ICTAC_ALPHAS, rows = rows)
    }

    fun parseTgaCsv(csvText: String): List<Pair<Double, Double>> {
        val out = mutableListOf<Pair<Double, Double>>()
        csvText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            val parts = line.split(',', ';', '\t').map { it.trim() }
            if (parts.size < 2) return@forEach
            val t = parts[0].toDoubleOrNull()
            val w = parts[1].toDoubleOrNull()
            if (t != null && w != null && t.isFinite() && w.isFinite()) {
                out += t to w
            }
        }
        return out.sortedBy { it.first }
    }

    fun formatCompact(value: Double, decimals: Int = 1): String {
        if (!value.isFinite()) return "—"
        return String.format(Locale.US, "%.${decimals}f", value)
    }

    fun convertCalibrationTempUnit(cal: TgaCalibration2D, from: TgaTempUnit, to: TgaTempUnit): TgaCalibration2D {
        if (from == to) return cal
        return cal.copy(
            tMin = to.fromKelvin(from.toKelvin(cal.tMin)),
            tMax = to.fromKelvin(from.toKelvin(cal.tMax))
        )
    }

    fun clamp01(v: Double): Double = min(1.0, max(0.0, v))
}
