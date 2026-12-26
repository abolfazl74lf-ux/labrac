package com.example.ui.calculators.voltammetry

import java.util.UUID
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

enum class RandlesSolveMode(val label: String) {
    FIND_ECSA("Find ECSA (Area A)"),
    FIND_DIFFUSION("Find Diffusion Coeff (D)")
}

enum class RandlesPlotMode(val label: String) {
    RANDLES_SQRT_V("Ip vs √ν"),
    POWER_LAW_LOG("log Ip vs log ν")
}

enum class RandlesConcUnit(val label: String) {
    MM("mM"),
    M("M");

    /** Converts concentration into mol/cm³ (1 mM = 1e-6 mol/cm³, 1 M = 1e-3 mol/cm³). */
    fun toMolPerCm3(value: Double): Double = when (this) {
        MM -> value * 1e-6
        M -> value * 1e-3
    }
}

enum class RandlesTempUnit(val label: String) {
    CELSIUS("°C"),
    KELVIN("K");

    fun toKelvin(value: Double): Double = when (this) {
        CELSIUS -> value + 273.15
        KELVIN -> value
    }

    fun fromKelvin(kelvin: Double): Double = when (this) {
        CELSIUS -> kelvin - 273.15
        KELVIN -> kelvin
    }
}

enum class RandlesMechanismTier(val label: String) {
    DIFFUSION("Diffusion-Controlled"),
    MIXED("Mixed Diffusion / Capacitive"),
    CAPACITIVE("Surface / Capacitive-Controlled")
}

data class RedoxProbePreset(
    val id: String,
    val shortLabel: String,
    val n: Int,
    val diffusionCm2S: Double?,
    val concValue: Double?,
    val concUnit: RandlesConcUnit = RandlesConcUnit.MM,
    val isCustom: Boolean = false
)

val REDOX_PROBE_PRESETS = listOf(
    RedoxProbePreset("ferri", "Fe(CN)₆³⁻/⁴⁻", n = 1, diffusionCm2S = 7.6e-6, concValue = 5.0, concUnit = RandlesConcUnit.MM),
    RedoxProbePreset("ruthenium", "Ru(NH₃)₆³⁺/²⁺", n = 1, diffusionCm2S = 8.4e-6, concValue = 1.0, concUnit = RandlesConcUnit.MM),
    RedoxProbePreset("ferrocene", "Ferrocene/MeCN", n = 1, diffusionCm2S = 2.4e-5, concValue = 1.0, concUnit = RandlesConcUnit.MM),
    RedoxProbePreset("custom", "Custom", n = 1, diffusionCm2S = null, concValue = null, isCustom = true)
)

data class RandlesDataRow(
    val id: String = UUID.randomUUID().toString(),
    val scanRateMvS: String,
    val ipaText: String,
    val ipcText: String = "",
    val sourceHint: String = ""
)

data class OlsFit(
    val slope: Double,
    val intercept: Double,
    val rSquared: Double
)

data class RandlesAnalysisResult(
    val solveMode: RandlesSolveMode,
    val anodicFit: OlsFit?,
    val cathodicFit: OlsFit?,
    val solvedValueAnodic: Double?,     // ECSA (cm²) or D (cm²/s)
    val solvedValueCathodic: Double?,   // ECSA (cm²) or D (cm²/s)
    val powerLawFit: OlsFit?,
    val bValue: Double?,
    val mechanismTier: RandlesMechanismTier?,
    val anodicPlotPoints: List<Pair<Double, Double>>,   // (sqrt(nu V/s), |Ipa| in display unit)
    val cathodicPlotPoints: List<Pair<Double, Double>>, // (sqrt(nu V/s), |Ipc| in display unit)
    val logPlotPoints: List<Pair<Double, Double>>,      // (log10(nu V/s), log10(|Ipa| in A))
    val prefactorKT: Double,                            // 0.4463 * n^(3/2) * F^(3/2) * (RT)^(-1/2) * C
    val tempKelvin: Double
)

object RandlesSevcikEngine {
    const val FARADAY_C_MOL = 96485.33212
    const val R_GAS_J_MOL_K = 8.314462618
    const val RANDLES_COEFF = 0.4463

    fun currentToAmps(value: Double, unit: CvCurrentUnit): Double = when (unit) {
        CvCurrentUnit.MICROAMPS -> value * 1e-6
        CvCurrentUnit.MILLIAMPS -> value * 1e-3
        CvCurrentUnit.AMPS -> value
        CvCurrentUnit.MA_CM2 -> value * 1e-3
    }

    fun ampsToUnit(amps: Double, unit: CvCurrentUnit): Double = when (unit) {
        CvCurrentUnit.MICROAMPS -> amps * 1e6
        CvCurrentUnit.MILLIAMPS -> amps * 1e3
        CvCurrentUnit.AMPS -> amps
        CvCurrentUnit.MA_CM2 -> amps * 1e3
    }

    /** Computes Ordinary Least Squares line y = slope * x + intercept and R². */
    fun fitOls(points: List<Pair<Double, Double>>): OlsFit? {
        if (points.size < 2) return null
        val valid = points.filter { it.first.isFinite() && it.second.isFinite() }
        if (valid.size < 2) return null
        val n = valid.size.toDouble()
        val meanX = valid.sumOf { it.first } / n
        val meanY = valid.sumOf { it.second } / n
        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for ((x, y) in valid) {
            val dx = x - meanX
            val dy = y - meanY
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }
        if (sxx < 1e-24) return null
        val slope = sxy / sxx
        val intercept = meanY - slope * meanX
        val r2 = if (syy < 1e-24) {
            1.0
        } else {
            val ssRes = valid.sumOf { (x, y) ->
                val e = y - (slope * x + intercept)
                e * e
            }
            (1.0 - ssRes / syy).coerceIn(0.0, 1.0)
        }
        if (!slope.isFinite() || !intercept.isFinite() || !r2.isFinite()) return null
        return OlsFit(slope = slope, intercept = intercept, rSquared = r2)
    }

    /**
     * Temperature-dependent Randles–Ševčík prefactor k_T:
     * Ip(A) = k_T * A(cm²) * D(cm²/s)^(1/2) * nu(V/s)^(1/2)
     */
    fun computePrefactorKT(n: Int, tempKelvin: Double, concMolCm3: Double): Double {
        return RANDLES_COEFF *
            n.toDouble().pow(1.5) *
            FARADAY_C_MOL.pow(1.5) *
            (R_GAS_J_MOL_K * tempKelvin).pow(-0.5) *
            concMolCm3
    }

    fun analyze(
        solveMode: RandlesSolveMode,
        rows: List<RandlesDataRow>,
        currentUnit: CvCurrentUnit,
        electronCountN: Int,
        concValue: Double,
        concUnit: RandlesConcUnit,
        tempKelvin: Double,
        knownDiffusionCm2S: Double?,
        knownAreaCm2: Double?
    ): RandlesAnalysisResult? {
        if (electronCountN <= 0 || concValue <= 0.0 || tempKelvin <= 0.0) return null
        val concMolCm3 = concUnit.toMolPerCm3(concValue)
        val kT = computePrefactorKT(electronCountN, tempKelvin, concMolCm3)
        if (!kT.isFinite() || kT <= 0.0) return null

        val anodicSi = mutableListOf<Pair<Double, Double>>()
        val cathodicSi = mutableListOf<Pair<Double, Double>>()
        val anodicDisplay = mutableListOf<Pair<Double, Double>>()
        val cathodicDisplay = mutableListOf<Pair<Double, Double>>()
        val logPts = mutableListOf<Pair<Double, Double>>()

        for (row in rows) {
            val nuMvS = VoltammetryMathEngine.parseDouble(row.scanRateMvS)?.takeIf { it > 0.0 } ?: continue
            val nuVs = nuMvS / 1000.0
            val sqrtNu = sqrt(nuVs)

            val ipaRaw = VoltammetryMathEngine.parseDouble(row.ipaText)?.let { abs(it) }?.takeIf { it > 0.0 }
            if (ipaRaw != null) {
                val ipaAmps = currentToAmps(ipaRaw, currentUnit)
                anodicSi.add(sqrtNu to ipaAmps)
                anodicDisplay.add(sqrtNu to ipaRaw)
                logPts.add(log10(nuVs) to log10(ipaAmps))
            }

            val ipcRaw = VoltammetryMathEngine.parseDouble(row.ipcText)?.let { abs(it) }?.takeIf { it > 0.0 }
            if (ipcRaw != null) {
                val ipcAmps = currentToAmps(ipcRaw, currentUnit)
                cathodicSi.add(sqrtNu to ipcAmps)
                cathodicDisplay.add(sqrtNu to ipcRaw)
            }
        }

        if (anodicSi.size < 2 && cathodicSi.size < 2) return null

        val anodicFitSi = fitOls(anodicSi)
        val cathodicFitSi = fitOls(cathodicSi)
        val anodicFitDisplay = fitOls(anodicDisplay)
        val cathodicFitDisplay = fitOls(cathodicDisplay)

        fun solveFromSlope(slopeAmpsPerSqrtVs: Double): Double? {
            if (slopeAmpsPerSqrtVs <= 0.0) return null
            return when (solveMode) {
                RandlesSolveMode.FIND_ECSA -> {
                    val d = knownDiffusionCm2S?.takeIf { it > 0.0 } ?: return null
                    (slopeAmpsPerSqrtVs / (kT * sqrt(d))).takeIf { it.isFinite() && it > 0.0 }
                }
                RandlesSolveMode.FIND_DIFFUSION -> {
                    val a = knownAreaCm2?.takeIf { it > 0.0 } ?: return null
                    val sqrtD = slopeAmpsPerSqrtVs / (kT * a)
                    (sqrtD * sqrtD).takeIf { it.isFinite() && it > 0.0 }
                }
            }
        }

        val solvedAnodic = anodicFitSi?.let { solveFromSlope(it.slope) }
        val solvedCathodic = cathodicFitSi?.let { solveFromSlope(it.slope) }

        val powerFit = fitOls(logPts)
        val bVal = powerFit?.slope
        val tier = bVal?.let {
            when {
                it in 0.42..0.62 -> RandlesMechanismTier.DIFFUSION
                it > 0.62 && it < 0.85 -> RandlesMechanismTier.MIXED
                it >= 0.85 -> RandlesMechanismTier.CAPACITIVE
                else -> RandlesMechanismTier.DIFFUSION
            }
        }

        return RandlesAnalysisResult(
            solveMode = solveMode,
            anodicFit = anodicFitDisplay,
            cathodicFit = cathodicFitDisplay,
            solvedValueAnodic = solvedAnodic,
            solvedValueCathodic = solvedCathodic,
            powerLawFit = powerFit,
            bValue = bVal,
            mechanismTier = tier,
            anodicPlotPoints = anodicDisplay.sortedBy { it.first },
            cathodicPlotPoints = cathodicDisplay.sortedBy { it.first },
            logPlotPoints = logPts.sortedBy { it.first },
            prefactorKT = kT,
            tempKelvin = tempKelvin
        )
    }

    /** Realistic 5-point dataset for 5 mM K₃[Fe(CN)₆] on a 3 mm GCE (~0.071 cm²) at 25 °C. */
    fun sampleFerriFerroRows(): List<RandlesDataRow> = listOf(
        RandlesDataRow(scanRateMvS = "10", ipaText = "26.4", ipcText = "-26.0", sourceHint = "Sample"),
        RandlesDataRow(scanRateMvS = "25", ipaText = "41.8", ipcText = "-41.2", sourceHint = "Sample"),
        RandlesDataRow(scanRateMvS = "50", ipaText = "59.1", ipcText = "-58.4", sourceHint = "Sample"),
        RandlesDataRow(scanRateMvS = "100", ipaText = "83.6", ipcText = "-82.5", sourceHint = "Sample"),
        RandlesDataRow(scanRateMvS = "200", ipaText = "118.2", ipcText = "-116.8", sourceHint = "Sample")
    )

    fun parseCsvRows(raw: String): List<RandlesDataRow> {
        val out = mutableListOf<RandlesDataRow>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val tokens = trimmed.split(Regex("[,;\\t\\s]+")).filter { it.isNotBlank() }
            if (tokens.size < 2) return@forEach
            val nu = tokens[0].replace(',', '.').toDoubleOrNull() ?: return@forEach
            val ipa = tokens[1].replace(',', '.').toDoubleOrNull() ?: return@forEach
            val ipc = tokens.getOrNull(2)?.replace(',', '.')?.toDoubleOrNull()
            out.add(
                RandlesDataRow(
                    scanRateMvS = VoltammetryMathEngine.formatCompact(nu, 2),
                    ipaText = VoltammetryMathEngine.formatCompact(ipa, 3),
                    ipcText = ipc?.let { VoltammetryMathEngine.formatCompact(it, 3) }.orEmpty(),
                    sourceHint = "CSV"
                )
            )
        }
        return out
    }
}
