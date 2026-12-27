package com.example.ui.calculators.physical.shelflife

import java.util.UUID

/**
 * Target domain for shelf-life & stability analysis.
 * Drives default terminology, caution thresholds, and preset libraries.
 */
enum class StabilityDomain(val label: String) {
    PHARMA("Pharma"),
    SENSOR_KIT("Sensor / Kit"),
    FOOD("Food")
}

/**
 * Reaction kinetic order for isothermal degradation fitting and extrapolation.
 */
enum class KineticOrder(val label: String, val shortLabel: String) {
    ZERO("0th Order", "0th"),
    FIRST("1st Order", "1st"),
    SECOND("2nd Order", "2nd")
}

/**
 * Time unit selector with exact conversions to hours and days.
 */
enum class TimeUnitOption(
    val shortLabel: String,
    val displayLabel: String,
    val toHoursFactor: Double,
    val toDaysFactor: Double
) {
    HOURS("hr", "Hours", 1.0, 1.0 / 24.0),
    DAYS("d", "Days", 24.0, 1.0),
    WEEKS("wk", "Weeks", 24.0 * 7.0, 7.0),
    MONTHS("mo", "Months", 24.0 * 30.4375, 30.4375);

    fun toHours(value: Double): Double = value * toHoursFactor
    fun toDays(value: Double): Double = value * toDaysFactor
    fun fromDays(days: Double): Double = days / toDaysFactor
}

data class DataPoint(
    val id: String = "dp_${UUID.randomUUID().toString().take(8)}",
    val time: Double = 0.0,
    val value: Double = 0.0
)

data class TempGroupDataset(
    val id: String = "tg_${UUID.randomUUID().toString().take(8)}",
    val tempC: Double = 25.0,
    val points: List<DataPoint> = emptyList()
)

data class ArrheniusPoint(
    val id: String = "ar_${UUID.randomUUID().toString().take(8)}",
    val tempC: Double = 25.0,
    val rateK: Double = 0.0
)

data class AsapPoint(
    val id: String = "as_${UUID.randomUUID().toString().take(8)}",
    val tempC: Double = 25.0,
    val rhPercent: Double = 50.0,
    val rateK: Double = 0.0
)

data class ExcursionSegment(
    val id: String = "ex_${UUID.randomUUID().toString().take(8)}",
    val tempC: Double = 25.0,
    val duration: Double = 0.0,
    val unit: TimeUnitOption = TimeUnitOption.HOURS
)

data class WeibullPoint(
    val id: String = "wb_${UUID.randomUUID().toString().take(8)}",
    val time: Double = 0.0,
    val percentFailed: Double = 0.0
)

/**
 * Fit summary for a single kinetic order.
 *
 * Sign convention:
 * - Positive [k] represents degradation / downward drift:
 *   0th: `C(t) = C0 - k*t`, 1st: `C(t) = C0 * exp(-k*t)`, 2nd: `C(t) = 1 / (1/C0 + k*t)`.
 * - Negative [k] represents upward drift (supported in two-sided Sensor / Kit drift mode).
 */
data class OrderFitResult(
    val order: KineticOrder,
    val k: Double = 0.0,
    val fittedC0: Double = 0.0,
    val rSquared: Double = 0.0,
    val rmse: Double = 0.0,
    val aicc: Double = Double.POSITIVE_INFINITY,
    val halfLife: Double? = null,
    val shelfLifePoint: Double? = null,
    val shelfLifeLcb95: Double? = null,
    val isRecommended: Boolean = false,
    val isValid: Boolean = false,
    val errorMessage: String? = null
)

data class IsothermalAnalysisResult(
    val fits: List<OrderFitResult> = emptyList(),
    val bestOrder: KineticOrder? = null,
    val specLowerValue: Double = 0.0,
    val specUpperValue: Double? = null,
    val isTwoSided: Boolean = false
)

data class TempSensitivityRow(
    val tempC: Double,
    val rateK: Double,
    val shelfLifeDays: Double? = null,
    val accelerationVs25C: Double? = null
)

data class ArrheniusResult(
    val eaKjPerMol: Double = 0.0,
    val eaKcalPerMol: Double = 0.0,
    val eaStandardErrorKj: Double? = null,
    val lnA: Double = 0.0,
    val preExponentialA: Double = 0.0,
    val rSquared: Double = 0.0,
    val kAtStorage: Double = 0.0,
    val shelfLifeDays: Double? = null,
    val effectiveQ10: Double = 0.0,
    val sensitivityTable: List<TempSensitivityRow> = emptyList(),
    /** Pairs of (1000 / T_K, ln k) for Arrhenius plotting. */
    val regressionPoints: List<Pair<Double, Double>> = emptyList(),
    val isValid: Boolean = true,
    val errorMessage: String? = null
)

data class Q10Result(
    val accelerationFactor: Double = 1.0,
    val resultDurationDays: Double = 0.0,
    val isHighTempCaution: Boolean = false,
    val cautionMessage: String? = null,
    val isValid: Boolean = true,
    val errorMessage: String? = null
)

data class AsapResult(
    val lnA: Double = 0.0,
    val eaKjPerMol: Double = 0.0,
    val humidityCoeffB: Double = 0.0,
    val rSquared: Double = 0.0,
    val kAtStorage: Double = 0.0,
    val shelfLifeDays: Double? = null,
    val isValid: Boolean = true,
    val errorMessage: String? = null
)

data class MktResult(
    val mktCelsius: Double = 0.0,
    val arithmeticMeanCelsius: Double = 0.0,
    val totalDurationHours: Double = 0.0,
    val equivalentNominalDays: Double = 0.0,
    val remainingShelfLifeDays: Double? = null,
    val isValid: Boolean = true,
    val errorMessage: String? = null
)

data class WvtrResult(
    val shelfLifeDays: Double = 0.0,
    val criticalWaterGainGrams: Double = 0.0,
    val requiredMaxWvtrForTarget: Double? = null,
    /** Pairs of (timeDays, moisturePctDryBasis). */
    val curvePoints: List<Pair<Double, Double>> = emptyList(),
    val isValid: Boolean = true,
    val errorMessage: String? = null
)

data class WeibullResult(
    val beta: Double = 0.0,
    val eta: Double = 0.0,
    val rSquared: Double = 0.0,
    val failureModeLabel: String = "",
    val tTarget: Double? = null,
    val b10: Double = 0.0,
    val b50: Double = 0.0,
    /** Pairs of (time, survivalPercent 0..100). */
    val survivalCurve: List<Pair<Double, Double>> = emptyList(),
    val isValid: Boolean = true,
    val errorMessage: String? = null
)

data class MicrobialResult(
    val spoilageTime: Double = 0.0,
    val effectiveGrowthRate: Double = 0.0,
    /** Pairs of (time, log10CfuPerG). */
    val growthCurve: List<Pair<Double, Double>> = emptyList(),
    val isValid: Boolean = true,
    val errorMessage: String? = null
)

// ---------------------------------------------------------------------------
// Realistic Scientific Sample Presets across Pharma, Sensor / Kit, and Food
// ---------------------------------------------------------------------------

enum class PresetCategory {
    ISOTHERMAL_AND_ARRHENIUS,
    ASAP_HUMIDITY,
    MKT_EXCURSION,
    Q10_ACCELERATED,
    WVTR_PACKAGING,
    WEIBULL_SENSORY,
    MICROBIAL_SPOILAGE
}

data class ShelfLifePreset(
    val id: String,
    val domain: StabilityDomain,
    val title: String,
    val subtitle: String,
    val category: PresetCategory,
    val timeUnit: TimeUnitOption = TimeUnitOption.DAYS,
    val nominalTempC: Double = 25.0,
    val specLowerFraction: Double = 0.90,
    val isTwoSidedDrift: Boolean = false,
    val driftToleranceFraction: Double = 0.10,
    val dataPoints: List<DataPoint> = emptyList(),
    val tempGroups: List<TempGroupDataset> = emptyList(),
    val arrheniusPoints: List<ArrheniusPoint> = emptyList(),
    val asapPoints: List<AsapPoint> = emptyList(),
    val excursionSegments: List<ExcursionSegment> = emptyList(),
    val eaKjPerMol: Double = 83.144,
    val baselineShelfLifeDays: Double? = null,
    val q10Value: Double = 2.0,
    val acceleratedTempC: Double = 37.0,
    val testDurationDays: Double = 30.0,
    // WVTR parameters
    val drySolidWeightG: Double = 100.0,
    val initialMoisturePct: Double = 2.0,
    val criticalMoisturePct: Double = 5.0,
    val equilibriumMoisturePct: Double = 15.0,
    val rhOutPercent: Double = 75.0,
    val rhTestDeltaPercent: Double = 90.0,
    val initialAw: Double = 0.20,
    val packageAreaM2: Double = 0.05,
    val wvtrGPerM2Day: Double = 1.2,
    val targetShelfLifeDays: Double? = 365.0,
    // Weibull parameters
    val weibullPoints: List<WeibullPoint> = emptyList(),
    val targetFailurePercent: Double = 50.0,
    // Microbial parameters
    val n0LogCfu: Double = 2.0,
    val nMaxLogCfu: Double = 7.0,
    val lagPhase: Double = 1.5,
    val growthRateLogPerUnit: Double = 0.55,
    val refTempC: Double = 4.0
)

object ShelfLifePresets {

    val pharmaAspirinHydrolysis = ShelfLifePreset(
        id = "pharma_aspirin_hydrolysis",
        domain = StabilityDomain.PHARMA,
        title = "Aspirin Hydrolysis (1st Order, 40–70 °C)",
        subtitle = "Aqueous degradation across 4 temperatures · Ea ≈ 69.9 kJ/mol",
        category = PresetCategory.ISOTHERMAL_AND_ARRHENIUS,
        timeUnit = TimeUnitOption.DAYS,
        nominalTempC = 25.0,
        specLowerFraction = 0.90,
        dataPoints = listOf(
            DataPoint("asp40_0", 0.0, 100.0),
            DataPoint("asp40_1", 10.0, 96.4),
            DataPoint("asp40_2", 20.0, 93.1),
            DataPoint("asp40_3", 30.0, 89.7),
            DataPoint("asp40_4", 45.0, 84.9),
            DataPoint("asp40_5", 60.0, 80.5),
            DataPoint("asp40_6", 90.0, 72.1)
        ),
        tempGroups = listOf(
            TempGroupDataset(
                id = "asp_40c",
                tempC = 40.0,
                points = listOf(
                    DataPoint("g40_0", 0.0, 100.0),
                    DataPoint("g40_1", 10.0, 96.5),
                    DataPoint("g40_2", 25.0, 91.5),
                    DataPoint("g40_3", 45.0, 85.1),
                    DataPoint("g40_4", 60.0, 80.6)
                )
            ),
            TempGroupDataset(
                id = "asp_50c",
                tempC = 50.0,
                points = listOf(
                    DataPoint("g50_0", 0.0, 100.0),
                    DataPoint("g50_1", 5.0, 96.1),
                    DataPoint("g50_2", 12.0, 90.8),
                    DataPoint("g50_3", 20.0, 85.2),
                    DataPoint("g50_4", 30.0, 78.6)
                )
            ),
            TempGroupDataset(
                id = "asp_60c",
                tempC = 60.0,
                points = listOf(
                    DataPoint("g60_0", 0.0, 100.0),
                    DataPoint("g60_1", 2.0, 96.6),
                    DataPoint("g60_2", 5.0, 91.7),
                    DataPoint("g60_3", 10.0, 84.0),
                    DataPoint("g60_4", 15.0, 77.1)
                )
            ),
            TempGroupDataset(
                id = "asp_70c",
                tempC = 70.0,
                points = listOf(
                    DataPoint("g70_0", 0.0, 100.0),
                    DataPoint("g70_1", 1.0, 96.4),
                    DataPoint("g70_2", 2.5, 91.3),
                    DataPoint("g70_3", 5.0, 83.2),
                    DataPoint("g70_4", 8.0, 74.6)
                )
            )
        ),
        arrheniusPoints = listOf(
            ArrheniusPoint("aa_40", 40.0, 0.00360),
            ArrheniusPoint("aa_50", 50.0, 0.00802),
            ArrheniusPoint("aa_60", 60.0, 0.01730),
            ArrheniusPoint("aa_70", 70.0, 0.03660)
        )
    )

    val pharmaSolidTabletAsap = ShelfLifePreset(
        id = "pharma_solid_tablet_asap",
        domain = StabilityDomain.PHARMA,
        title = "Solid Tablet Moisture Stability (ASAP)",
        subtitle = "Humidity-modified Arrhenius · 50–70 °C, 30–80% RH",
        category = PresetCategory.ASAP_HUMIDITY,
        timeUnit = TimeUnitOption.DAYS,
        nominalTempC = 25.0,
        asapPoints = listOf(
            AsapPoint("as_1", 50.0, 30.0, 0.00051),
            AsapPoint("as_2", 50.0, 60.0, 0.00138),
            AsapPoint("as_3", 60.0, 40.0, 0.00195),
            AsapPoint("as_4", 60.0, 75.0, 0.00630),
            AsapPoint("as_5", 70.0, 30.0, 0.00342),
            AsapPoint("as_6", 70.0, 80.0, 0.01780)
        )
    )

    val pharmaColdChainMkt = ShelfLifePreset(
        id = "pharma_cold_chain_mkt",
        domain = StabilityDomain.PHARMA,
        title = "Cold-Chain Excursion (MKT)",
        subtitle = "USP <1079> temperature excursion on 2–8 °C biologic",
        category = PresetCategory.MKT_EXCURSION,
        timeUnit = TimeUnitOption.HOURS,
        nominalTempC = 5.0,
        eaKjPerMol = 83.144,
        baselineShelfLifeDays = 365.0,
        excursionSegments = listOf(
            ExcursionSegment("ex_1", 5.0, 120.0, TimeUnitOption.HOURS),
            ExcursionSegment("ex_2", 18.0, 14.0, TimeUnitOption.HOURS),
            ExcursionSegment("ex_3", 28.0, 6.0, TimeUnitOption.HOURS),
            ExcursionSegment("ex_4", 12.0, 10.0, TimeUnitOption.HOURS),
            ExcursionSegment("ex_5", 5.0, 90.0, TimeUnitOption.HOURS)
        )
    )

    val sensorHydrogelDrift = ShelfLifePreset(
        id = "sensor_hydrogel_drift",
        domain = StabilityDomain.SENSOR_KIT,
        title = "Colorimetric Hydrogel Sensor Drift (±10%)",
        subtitle = "CLSI EP25 two-sided response drift around baseline 100%",
        category = PresetCategory.ISOTHERMAL_AND_ARRHENIUS,
        timeUnit = TimeUnitOption.DAYS,
        nominalTempC = 25.0,
        specLowerFraction = 0.90,
        isTwoSidedDrift = true,
        driftToleranceFraction = 0.10,
        dataPoints = listOf(
            DataPoint("sh_0", 0.0, 100.0),
            DataPoint("sh_1", 14.0, 101.4),
            DataPoint("sh_2", 28.0, 102.6),
            DataPoint("sh_3", 42.0, 104.1),
            DataPoint("sh_4", 56.0, 105.0),
            DataPoint("sh_5", 70.0, 106.8),
            DataPoint("sh_6", 84.0, 108.1)
        )
    )

    val sensorEnzymaticKitQ10 = ShelfLifePreset(
        id = "sensor_enzymatic_kit_q10",
        domain = StabilityDomain.SENSOR_KIT,
        title = "Enzymatic Kit Accelerated Stability (37 °C)",
        subtitle = "ASTM F1980 Q₁₀ = 2.0 planning · 37 °C vs 4 °C storage",
        category = PresetCategory.Q10_ACCELERATED,
        timeUnit = TimeUnitOption.DAYS,
        nominalTempC = 4.0,
        acceleratedTempC = 37.0,
        q10Value = 2.0,
        testDurationDays = 37.0
    )

    val sensorTestStripWvtr = ShelfLifePreset(
        id = "sensor_test_strip_wvtr",
        domain = StabilityDomain.SENSOR_KIT,
        title = "Test Strip Pouch WVTR",
        subtitle = "Desiccant-free foil laminate barrier for glucose/pH strips",
        category = PresetCategory.WVTR_PACKAGING,
        timeUnit = TimeUnitOption.DAYS,
        drySolidWeightG = 25.0,
        initialMoisturePct = 1.5,
        criticalMoisturePct = 3.5,
        equilibriumMoisturePct = 12.0,
        rhOutPercent = 75.0,
        rhTestDeltaPercent = 90.0,
        initialAw = 0.15,
        packageAreaM2 = 0.018,
        wvtrGPerM2Day = 0.08,
        targetShelfLifeDays = 730.0
    )

    val foodVitaminCDegradation = ShelfLifePreset(
        id = "food_vitamin_c_degradation",
        domain = StabilityDomain.FOOD,
        title = "Vitamin C Degradation (0 vs 1st Order)",
        subtitle = "Ascorbic acid retention in orange juice at 25 °C",
        category = PresetCategory.ISOTHERMAL_AND_ARRHENIUS,
        timeUnit = TimeUnitOption.DAYS,
        nominalTempC = 25.0,
        specLowerFraction = 0.80,
        dataPoints = listOf(
            DataPoint("vc_0", 0.0, 52.0),
            DataPoint("vc_1", 15.0, 48.2),
            DataPoint("vc_2", 30.0, 44.8),
            DataPoint("vc_3", 45.0, 41.5),
            DataPoint("vc_4", 60.0, 38.6),
            DataPoint("vc_5", 75.0, 35.8),
            DataPoint("vc_6", 90.0, 33.2)
        )
    )

    val foodDryPowderWvtr = ShelfLifePreset(
        id = "food_dry_powder_wvtr",
        domain = StabilityDomain.FOOD,
        title = "Dry Powder Packaging (Labuza WVTR)",
        subtitle = "Spray-dried milk powder caking limit (5.0% d.b.)",
        category = PresetCategory.WVTR_PACKAGING,
        timeUnit = TimeUnitOption.DAYS,
        drySolidWeightG = 250.0,
        initialMoisturePct = 2.5,
        criticalMoisturePct = 5.0,
        equilibriumMoisturePct = 14.0,
        rhOutPercent = 75.0,
        rhTestDeltaPercent = 90.0,
        initialAw = 0.22,
        packageAreaM2 = 0.085,
        wvtrGPerM2Day = 0.65,
        targetShelfLifeDays = 365.0
    )

    val foodSensoryWeibull = ShelfLifePreset(
        id = "food_sensory_weibull",
        domain = StabilityDomain.FOOD,
        title = "Sensory Rejection (Weibull B₅₀)",
        subtitle = "Consumer survival test on roasted coffee aroma",
        category = PresetCategory.WEIBULL_SENSORY,
        timeUnit = TimeUnitOption.WEEKS,
        targetFailurePercent = 50.0,
        weibullPoints = listOf(
            WeibullPoint("wb_1", 4.0, 5.0),
            WeibullPoint("wb_2", 8.0, 18.0),
            WeibullPoint("wb_3", 12.0, 42.0),
            WeibullPoint("wb_4", 16.0, 68.0),
            WeibullPoint("wb_5", 20.0, 86.0),
            WeibullPoint("wb_6", 24.0, 95.0)
        )
    )

    val foodChilledMicrobial = ShelfLifePreset(
        id = "food_chilled_microbial",
        domain = StabilityDomain.FOOD,
        title = "Chilled Food Microbial Spoilage",
        subtitle = "Lag + exponential growth to 7.0 log₁₀ CFU/g at 4 °C",
        category = PresetCategory.MICROBIAL_SPOILAGE,
        timeUnit = TimeUnitOption.DAYS,
        nominalTempC = 4.0,
        refTempC = 4.0,
        q10Value = 2.5,
        n0LogCfu = 2.2,
        nMaxLogCfu = 7.0,
        lagPhase = 1.8,
        growthRateLogPerUnit = 0.52
    )

    val allPresets: List<ShelfLifePreset> = listOf(
        pharmaAspirinHydrolysis,
        pharmaSolidTabletAsap,
        pharmaColdChainMkt,
        sensorHydrogelDrift,
        sensorEnzymaticKitQ10,
        sensorTestStripWvtr,
        foodVitaminCDegradation,
        foodDryPowderWvtr,
        foodSensoryWeibull,
        foodChilledMicrobial
    )

    fun presetsForDomain(domain: StabilityDomain): List<ShelfLifePreset> =
        allPresets.filter { it.domain == domain }
}
