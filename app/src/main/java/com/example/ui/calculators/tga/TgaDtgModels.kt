package com.example.ui.calculators.tga

import java.util.UUID
import kotlin.math.abs

enum class TgaDtgTab(val title: String) {
    DIGITIZER_DATA("Digitizer & Data"),
    DTG_STEPS("TGA / DTG & Steps"),
    STABILITY_ASH("Stability & Ash")
}

enum class TgaAtmosphere(val label: String) {
    N2("N₂"),
    AIR("Air"),
    AR("Ar"),
    O2("O₂")
}

enum class TgaDtgYUnit(val label: String, val unitSuffix: String) {
    WEIGHT_PCT("Weight %", "%"),
    MASS_MG("Mass mg", "mg")
}

enum class TgaDtgSourceMode(val label: String) {
    PHOTO("Photo"),
    RAW_CSV("Raw CSV")
}

enum class TgaDtgDigitizerMode(val label: String) {
    CALIBRATE("Calibrate"),
    TRACE_CURVE("Trace Curve"),
    ADJUST("Adjust")
}

enum class TgaDtgCalCorner(val label: String) {
    ORIGIN("Origin (T Min, Y Min)"),
    X_MAX("X-Max (T Max, Y Min)"),
    Y_MAX("Y-Max (T Min, Y Max)")
}

enum class TgaDtgSamplePreset(
    val menuTitle: String,
    val menuSubtitle: String,
    val defaultSampleName: String,
    val defaultNotes: String,
    val atmosphere: TgaAtmosphere,
    val heatingRateCPerMin: Double,
    val initialMassMg: Double,
    val tMinC: Double,
    val tMaxC: Double,
    val stepCountHint: Int,
    val t5HintC: Double,
    val ashHintPct: Double
) {
    HYDROGEL_NANOCOMPOSITE(
        menuTitle = "Hydrogel Nanocomposite",
        menuSubtitle = "N₂ · 3 Steps: 11% H₂O, 24% Crosslinker, 51% Backbone + 14% TiO₂",
        defaultSampleName = "Chitosan / TiO₂ Hydrogel",
        defaultNotes = "N₂ · 3 Steps (Moisture 11%, Side-chains 24%, Backbone 51% + 14% TiO₂ Ash)",
        atmosphere = TgaAtmosphere.N2,
        heatingRateCPerMin = 10.0,
        initialMassMg = 10.0,
        tMinC = 25.0,
        tMaxC = 800.0,
        stepCountHint = 3,
        t5HintC = 112.0,
        ashHintPct = 14.0
    ),
    CALCIUM_OXALATE(
        menuTitle = "Calcium Oxalate Monohydrate",
        menuSubtitle = "CaC₂O₄·H₂O · -H₂O 12.3%, -CO 19.2%, -CO₂ 30.1% + 38.4% CaO",
        defaultSampleName = "CaC₂O₄·H₂O Reference",
        defaultNotes = "Stoichiometric 3-step standard (25–900 °C, 38.4% CaO residue)",
        atmosphere = TgaAtmosphere.N2,
        heatingRateCPerMin = 10.0,
        initialMassMg = 10.0,
        tMinC = 25.0,
        tMaxC = 900.0,
        stepCountHint = 3,
        t5HintC = 162.0,
        ashHintPct = 38.4
    ),
    FLAME_RETARDANT_POLYMER(
        menuTitle = "Polymer Blend / FR Resin",
        menuSubtitle = "N₂ · 2 Steps + 28% Char · 30–800 °C",
        defaultSampleName = "FR-Epoxy Polymer Blend",
        defaultNotes = "N₂ · 2 degradation steps leaving 28.0% carbonaceous char",
        atmosphere = TgaAtmosphere.N2,
        heatingRateCPerMin = 10.0,
        initialMassMg = 10.0,
        tMinC = 30.0,
        tMaxC = 800.0,
        stepCountHint = 2,
        t5HintC = 308.0,
        ashHintPct = 28.0
    )
}

data class TgaDtgNormPoint(
    val u: Float,
    val v: Float
)

/**
 * Free 2D affine calibration defined by 3 draggable corner crosshairs:
 * Origin = (T Min, Y Min), X-Max = (T Max, Y Min), Y-Max = (T Min, Y Max).
 * Accurately maps tilted or cropped thermogram screenshots via 2×2 determinant inversion.
 */
data class TgaDtgCalibration2D(
    val origin: TgaDtgNormPoint = TgaDtgNormPoint(0.12f, 0.84f),
    val xMax: TgaDtgNormPoint = TgaDtgNormPoint(0.94f, 0.84f),
    val yMax: TgaDtgNormPoint = TgaDtgNormPoint(0.12f, 0.10f),
    val tMinC: Double = 25.0,
    val tMaxC: Double = 800.0,
    val yMin: Double = 0.0,
    val yMaxVal: Double = 105.0
) {
    fun normToData(u: Float, v: Float): Pair<Double, Double>? {
        val ux = (xMax.u - origin.u).toDouble()
        val uy = (xMax.v - origin.v).toDouble()
        val vx = (yMax.u - origin.u).toDouble()
        val vy = (yMax.v - origin.v).toDouble()
        val det = ux * vy - uy * vx
        if (abs(det) < 1e-6) return null

        val dx = u.toDouble() - origin.u.toDouble()
        val dy = v.toDouble() - origin.v.toDouble()
        val fx = (dx * vy - dy * vx) / det
        val fy = (ux * dy - uy * dx) / det

        val temp = tMinC + fx * (tMaxC - tMinC)
        val yVal = yMin + fy * (yMaxVal - yMin)
        if (!temp.isFinite() || !yVal.isFinite()) return null
        return temp to yVal
    }

    fun dataToNorm(temperatureC: Double, yValue: Double): TgaDtgNormPoint? {
        val spanX = tMaxC - tMinC
        val spanY = yMaxVal - yMin
        if (abs(spanX) < 1e-9 || abs(spanY) < 1e-9) return null
        val fx = ((temperatureC - tMinC) / spanX).toFloat()
        val fy = ((yValue - yMin) / spanY).toFloat()
        val u = origin.u + fx * (xMax.u - origin.u) + fy * (yMax.u - origin.u)
        val v = origin.v + fx * (xMax.v - origin.v) + fy * (yMax.v - origin.v)
        if (!u.isFinite() || !v.isFinite()) return null
        return TgaDtgNormPoint(u, v)
    }
}

/**
 * Single point along the thermogram curve.
 * [weightPct] is stored canonically (0–120%) so toggling between Weight % and Mass mg
 * stays exact and consistent across digitization, DTG derivation, and stoichiometry.
 */
data class TgaDtgPoint(
    val id: String = "pt_${UUID.randomUUID().toString().take(8)}",
    val temperatureC: Double,
    val weightPct: Double,
    val normU: Float? = null,
    val normV: Float? = null
) {
    fun displayY(yUnit: TgaDtgYUnit, initialMassMg: Double): Double {
        return when (yUnit) {
            TgaDtgYUnit.WEIGHT_PCT -> weightPct
            TgaDtgYUnit.MASS_MG -> (weightPct / 100.0) * initialMassMg.coerceAtLeast(0.0001)
        }
    }
}

enum class TgaSmoothingLevel(val label: String) {
    OFF("Off"),
    LIGHT("Light"),
    MEDIUM("Med"),
    STRONG("Strong")
}

enum class TgaDtgConvention(val label: String, val unitLabel: String, val axisTitle: String) {
    NEG_DW_DT("−dW/dT (%/°C)", "%/°C", "−dW/dT (%/°C)"),
    POS_DW_DT("dW/dT (%/°C)", "%/°C", "dW/dT (%/°C)"),
    NEG_DW_DT_MIN("−dW/dt (%/min)", "%/min", "−dW/dt (%/min)")
}

/**
 * Full analytical degradation step persisted with each workspace for Tab 2 & Tab 3.
 */
data class TgaDegradationStep(
    val id: String = "step_${UUID.randomUUID().toString().take(8)}",
    val label: String = "",
    val tStartC: Double = 0.0,
    val tEndC: Double = 0.0,
    val tOnsetC: Double = 0.0,
    val tPeakC: Double = 0.0,
    val maxRatePerC: Double = 0.0,
    val maxRatePerMin: Double = 0.0,
    val startWeightPct: Double = 0.0,
    val endWeightPct: Double = 0.0,
    val weightLossPct: Double = 0.0,
    val massLossMg: Double = 0.0,
    val componentAssignment: String = ""
)

enum class TgaAxisBoundField(val title: String, val unitHint: String) {
    T_MIN("T Min (°C)", "°C"),
    T_MAX("T Max (°C)", "°C"),
    Y_MIN("Y Min", ""),
    Y_MAX("Y Max", "")
}

/**
 * Summary card record shown on the "TGA Analyses" landing list screen.
 */
data class TgaAnalysisProfile(
    val id: String = "tga_${UUID.randomUUID().toString().take(8)}",
    val title: String,
    val notes: String = "",
    val atmosphereName: String = TgaAtmosphere.N2.name,
    val heatingRateCPerMin: Double = 10.0,
    val initialMassMg: Double = 10.0,
    val yUnitName: String = TgaDtgYUnit.WEIGHT_PCT.name,
    val sourceModeName: String = TgaDtgSourceMode.RAW_CSV.name,
    val pointCount: Int = 0,
    val stepCount: Int = 0,
    val t5PctC: Double? = null,
    val ashPct: Double? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun resolveAtmosphere(): TgaAtmosphere =
        TgaAtmosphere.entries.firstOrNull { it.name == atmosphereName } ?: TgaAtmosphere.N2

    fun resolveYUnit(): TgaDtgYUnit =
        TgaDtgYUnit.entries.firstOrNull { it.name == yUnitName } ?: TgaDtgYUnit.WEIGHT_PCT

    fun resolveSourceMode(): TgaDtgSourceMode =
        TgaDtgSourceMode.entries.firstOrNull { it.name == sourceModeName } ?: TgaDtgSourceMode.RAW_CSV
}

/**
 * Complete locally persisted TGA / DTG workspace for one analysis session.
 */
data class TgaAnalysisWorkspace(
    val profileId: String,
    val sampleName: String = "Untitled TGA Run",
    val notes: String = "",
    val atmosphereName: String = TgaAtmosphere.N2.name,
    val heatingRateCPerMin: Double = 10.0,
    val initialMassMg: Double = 10.0,
    val yUnitName: String = TgaDtgYUnit.WEIGHT_PCT.name,
    val sourceModeName: String = TgaDtgSourceMode.RAW_CSV.name,
    val calibration: TgaDtgCalibration2D = TgaDtgCalibration2D(),
    val points: List<TgaDtgPoint> = emptyList(),
    val steps: List<TgaDegradationStep> = emptyList(),
    val annotations: String = "",
    val photoFileName: String? = null,
    val isZoomPanLocked: Boolean = false,
    // Step 2: nullable fields for safe Gson migration of DTG & steps state
    val smoothingLevelName: String? = null,
    val dtgConventionName: String? = null,
    val residueLabel: String? = null,
    val showTgaCurve: Boolean? = null,
    val showDtgCurve: Boolean? = null,
    val showStepShading: Boolean? = null,
    val showOnsetLines: Boolean? = null,
    val hasManualSteps: Boolean? = null
) {
    fun resolveAtmosphere(): TgaAtmosphere =
        TgaAtmosphere.entries.firstOrNull { it.name == atmosphereName } ?: TgaAtmosphere.N2

    fun resolveYUnit(): TgaDtgYUnit =
        TgaDtgYUnit.entries.firstOrNull { it.name == yUnitName } ?: TgaDtgYUnit.WEIGHT_PCT

    fun resolveSourceMode(): TgaDtgSourceMode =
        TgaDtgSourceMode.entries.firstOrNull { it.name == sourceModeName } ?: TgaDtgSourceMode.RAW_CSV

    fun resolveSmoothingLevel(): TgaSmoothingLevel =
        TgaSmoothingLevel.entries.firstOrNull { it.name == smoothingLevelName } ?: TgaSmoothingLevel.MEDIUM

    fun resolveDtgConvention(): TgaDtgConvention =
        TgaDtgConvention.entries.firstOrNull { it.name == dtgConventionName } ?: TgaDtgConvention.NEG_DW_DT
}
