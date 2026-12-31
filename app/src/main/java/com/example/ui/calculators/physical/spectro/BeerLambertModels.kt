package com.example.ui.calculators.physical.spectro

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Locale
import java.util.UUID
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/**
 * Built-in or user-saved chromophore / analyte preset for Beer-Lambert calculations.
 */
data class ChromophorePreset(
    val name: String,
    val wavelength: String,
    val epsilon: Double, // M^-1 * cm^-1
    val notes: String = "",
    val defaultPathLengthCm: Double = 1.0,
    val molecularWeightGPerMol: Double? = null,
    val isCustom: Boolean = false,
    val id: String = name.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
)

val BUILT_IN_CHROMOPHORES: List<ChromophorePreset> = listOf(
    ChromophorePreset(
        id = "nadh",
        name = "NADH",
        wavelength = "340 nm",
        epsilon = 6220.0,
        notes = "Standard cofactor in enzymatic assays",
        defaultPathLengthCm = 1.0,
        molecularWeightGPerMol = 663.43
    ),
    ChromophorePreset(
        id = "bsa",
        name = "BSA",
        wavelength = "280 nm",
        epsilon = 43824.0,
        notes = "Bovine Serum Albumin A280 quantification",
        defaultPathLengthCm = 1.0,
        molecularWeightGPerMol = 66463.0
    ),
    ChromophorePreset(
        id = "methylene_blue",
        name = "Methylene Blue",
        wavelength = "664 nm",
        epsilon = 74000.0,
        notes = "Thiazine dye in water",
        defaultPathLengthCm = 1.0,
        molecularWeightGPerMol = 319.85
    ),
    ChromophorePreset(
        id = "rhodamine_b",
        name = "Rhodamine B",
        wavelength = "554 nm",
        epsilon = 106000.0,
        notes = "Xanthene dye in aqueous / ethanolic media",
        defaultPathLengthCm = 1.0,
        molecularWeightGPerMol = 479.02
    ),
    ChromophorePreset(
        id = "methyl_orange",
        name = "Methyl Orange",
        wavelength = "464 nm",
        epsilon = 27000.0,
        notes = "Azo pH indicator (neutral/basic form)",
        defaultPathLengthCm = 1.0,
        molecularWeightGPerMol = 327.33
    ),
    ChromophorePreset(
        id = "dsdna_a260",
        name = "dsDNA A260",
        wavelength = "260 nm",
        epsilon = 13200.0,
        notes = "Per base pair (A260 = 1.0 ≈ 50 µg/mL)",
        defaultPathLengthCm = 1.0,
        molecularWeightGPerMol = 650.0
    ),
    ChromophorePreset(
        id = "p_nitrophenol",
        name = "p-Nitrophenol",
        wavelength = "405 nm",
        epsilon = 18000.0,
        notes = "Alkaline phosphatase assay product (basic)",
        defaultPathLengthCm = 1.0,
        molecularWeightGPerMol = 139.11
    ),
    ChromophorePreset(
        id = "kmno4",
        name = "KMnO₄",
        wavelength = "525 nm",
        epsilon = 2400.0,
        notes = "Oxidation / redox standard",
        defaultPathLengthCm = 1.0,
        molecularWeightGPerMol = 158.03
    ),
    ChromophorePreset(
        id = "chlorophyll_a",
        name = "Chlorophyll a",
        wavelength = "665 nm",
        epsilon = 86300.0,
        notes = "Photosynthetic pigment in acetone/ether",
        defaultPathLengthCm = 1.0,
        molecularWeightGPerMol = 893.51
    )
)

/** Backward-compatible alias for any external callers. */
val COMMON_CHROMOPHORES: List<ChromophorePreset> = BUILT_IN_CHROMOPHORES

/**
 * Editable (Concentration, Absorbance) pair for the collapsible Calibration Curve sub-section.
 */
data class CalibrationPoint(
    val id: String = UUID.randomUUID().toString(),
    val concentrationText: String = "",
    val absorbanceText: String = ""
)

data class LinearFitResult(
    val points: List<Pair<Double, Double>>,
    val slope: Double,
    val intercept: Double,
    val rSquared: Double,
    val unknownConcentration: Double? = null
)

enum class BeerLambertSolveTarget(val label: String) {
    ABSORBANCE("Absorbance (A)"),
    CONCENTRATION("Concentration (c)"),
    EPSILON("Molar Absorptivity (ε)"),
    PATH_LENGTH("Path Length (b)")
}

enum class OpticalInputSource {
    ABSORBANCE,
    TRANSMITTANCE
}

/**
 * Pure math helpers for Beer-Lambert optical conversions, blank correction,
 * threshold evaluation, and ordinary least squares calibration curves.
 */
object BeerLambertMath {

    /** Converts Absorbance `A` to `%T = 10^(2 - A)`. */
    fun absorbanceToTransmittancePct(absorbance: Double): Double =
        10.0.pow(2.0 - absorbance)

    /** Converts `%T` (`0 < %T <= 100`) to `A = 2 - log10(%T)`. */
    fun transmittancePctToAbsorbance(transmittancePct: Double): Double? {
        if (!transmittancePct.isFinite() || transmittancePct <= 0.0 || transmittancePct > 100.0) {
            return null
        }
        return max(0.0, 2.0 - log10(transmittancePct))
    }

    /** Returns `max(0.0, A_raw - A_blank)`. */
    fun blankCorrectAbsorbance(rawAbsorbance: Double, blankAbsorbance: Double): Double =
        max(0.0, rawAbsorbance - max(0.0, blankAbsorbance))

    /** Evaluates spectrophotometric linearity & noise thresholds against corrected absorbance. */
    fun evaluateLinearity(absCorrected: Double): Pair<String, Long> = when {
        absCorrected < 0.05 -> Pair(
            "Low Signal / Noise (A < 0.05): Baseline drift and noise dominate. Increase concentration or path length.",
            0xFF1565C0
        )
        absCorrected < 0.10 -> Pair(
            "Marginal Low (0.05 ≤ A < 0.10): Usable for screening; precision improves inside 0.10–1.00.",
            0xFF0277BD
        )
        absCorrected <= 1.00 -> Pair(
            "Optimal Linear Range (0.10 ≤ A ≤ 1.00): Best photometric accuracy conforming to Beer-Lambert Law.",
            0xFF2E7D32
        )
        absCorrected <= 1.50 -> Pair(
            "Deviation / Inner-Filter Warning (1.00 < A ≤ 1.50): Monitor linearity, stray light, and inner-filter effects.",
            0xFFE65100
        )
        else -> Pair(
            "Strong Deviation / Inner-Filter Warning (A > 1.50, %T < 3.2%): Negative deviation likely — dilute sample!",
            0xFFC62828
        )
    }

    /** Converts molarity `M` to `mg/L (ppm)` using molecular weight `MW (g/mol)`. */
    fun molarToPpm(concentrationMolar: Double, molecularWeightGPerMol: Double?): Double? {
        if (molecularWeightGPerMol == null || !molecularWeightGPerMol.isFinite() || molecularWeightGPerMol <= 0.0) {
            return null
        }
        return concentrationMolar * molecularWeightGPerMol * 1000.0
    }

    /**
     * Ordinary Least Squares (OLS) linear regression `y = slope * x + intercept`
     * with coefficient of determination `R²` and optional unknown concentration back-calculation.
     */
    fun computeLinearFit(
        rawPoints: List<CalibrationPoint>,
        unknownAbsorbance: Double? = null
    ): LinearFitResult? {
        val valid = rawPoints.mapNotNull { pt ->
            val x = parseNumber(pt.concentrationText)
            val y = parseNumber(pt.absorbanceText)
            if (x != null && y != null && x.isFinite() && y.isFinite()) x to y else null
        }
        if (valid.size < 2) return null

        val n = valid.size.toDouble()
        val meanX = valid.sumOf { it.first } / n
        val meanY = valid.sumOf { it.second } / n

        var sxx = 0.0
        var sxy = 0.0
        var sst = 0.0
        for ((x, y) in valid) {
            val dx = x - meanX
            val dy = y - meanY
            sxx += dx * dx
            sxy += dx * dy
            sst += dy * dy
        }
        if (sxx <= 1e-30) return null

        val slope = sxy / sxx
        val intercept = meanY - slope * meanX

        var sse = 0.0
        for ((x, y) in valid) {
            val err = y - (slope * x + intercept)
            sse += err * err
        }
        val rSquared = if (sst <= 1e-30) 1.0 else (1.0 - (sse / sst)).coerceIn(0.0, 1.0)

        val unknownX = if (unknownAbsorbance != null && unknownAbsorbance.isFinite() && kotlin.math.abs(slope) > 1e-30) {
            (unknownAbsorbance - intercept) / slope
        } else {
            null
        }

        return LinearFitResult(
            points = valid,
            slope = slope,
            intercept = intercept,
            rSquared = rSquared,
            unknownConcentration = unknownX
        )
    }

    fun parseNumber(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()

    fun formatCompact(value: Double, decimals: Int = 4): String {
        if (!value.isFinite()) return "—"
        val absVal = kotlin.math.abs(value)
        return when {
            absVal == 0.0 -> "0"
            absVal < 1e-3 || absVal >= 1e5 -> String.format(Locale.US, "%.3e", value)
            else -> String.format(Locale.US, "%.${decimals}f", value).trimEnd('0').trimEnd('.')
        }
    }
}

/**
 * Local SharedPreferences storage for user-defined Beer-Lambert presets.
 */
object BeerLambertPresetStore {
    private const val PREFS_NAME = "beer_lambert_custom_presets"
    private const val KEY_PRESETS_JSON = "custom_presets_json"
    private val gson = Gson()

    fun load(context: Context): List<ChromophorePreset> = runCatching {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PRESETS_JSON, null) ?: return emptyList()
        val type = object : TypeToken<List<ChromophorePreset>>() {}.type
        val parsed: List<ChromophorePreset>? = gson.fromJson(raw, type)
        parsed.orEmpty().filter { it.name.isNotBlank() && it.epsilon > 0.0 }.map { it.copy(isCustom = true) }
    }.getOrDefault(emptyList())

    fun save(context: Context, presets: List<ChromophorePreset>) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_PRESETS_JSON, gson.toJson(presets)).apply()
        }
    }
}
