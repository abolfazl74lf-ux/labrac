package com.example.ui.calculators.adsorption

import java.util.UUID

/** Mass unit used for drug amounts (m_initial, m_free, m_loaded, M0, Q_t). */
enum class DrugMassUnit(val symbol: String) {
    MG("mg"),
    UG("µg");

    fun toMg(value: Double): Double = when (this) {
        MG -> value
        UG -> value / 1000.0
    }

    fun fromMg(mgValue: Double): Double = when (this) {
        MG -> mgValue
        UG -> mgValue * 1000.0
    }
}

/** Input mode for unencapsulated / free drug in Card A. */
enum class FreeDrugMode(val label: String) {
    DIRECT_MASS("Direct Mass"),
    SUPERNATANT_CONC("Supernatant C / A")
}

/** Denominator convention for Drug Loading Capacity (DL%). */
enum class DlDenominatorMode(val shortLabel: String, val formulaLabel: String) {
    TOTAL_LOADED_CARRIER("Carrier + Drug", "m_carrier + m_loaded"),
    DRY_CARRIER_ONLY("Dry Carrier Only", "m_carrier")
}

/** Carrier geometry thresholds for Ritger–Peppas release mechanism classification. */
enum class ReleaseGeometry(
    val label: String,
    val fickianThreshold: Double,
    val caseTwoThreshold: Double
) {
    SPHERE("Sphere", 0.43, 0.85),
    CYLINDER("Cylinder", 0.45, 0.89),
    THIN_FILM("Thin Film / Slab", 0.50, 1.00)
}

enum class ReleaseModelType(val title: String, val shortName: String) {
    ZERO_ORDER("Zero-Order", "Zero-Order"),
    FIRST_ORDER("First-Order", "First-Order"),
    HIGUCHI("Higuchi (Diffusion)", "Higuchi"),
    KORSMEYER_PEPPAS("Korsmeyer–Peppas", "Korsmeyer–Peppas")
}

enum class ReleaseChartView(val label: String) {
    CUMULATIVE_RELEASE("Release % vs t"),
    ZERO_ORDER_LINEAR("Zero-Order"),
    FIRST_ORDER_LINEAR("First-Order"),
    HIGUCHI_LINEAR("Higuchi (√t)"),
    KP_LOG_LOG("Peppas (ln–ln)")
}

/** Editable release time-series row. */
data class ReleaseRowInput(
    val id: String = UUID.randomUUID().toString(),
    val timeInput: String,
    val measuredInput: String,
    val dfOverrideInput: String = ""
)

/** Computed release row after concentration conversion & sampling-volume replacement correction. */
data class ComputedReleaseRow(
    val id: String,
    val time: Double,
    val measuredValue: Double,
    val dfUsed: Double,
    val concMgPerL: Double,
    val cumulativeMassMg: Double,
    val cumulativeMassDisplay: Double,
    val releasePercent: Double?,
    val exceeds100: Boolean,
    val isValid: Boolean
)

/** Computed outputs for Card A (EE% & DL%). */
data class DrugLoadingResult(
    val mInitialMg: Double? = null,
    val mCarrierMg: Double? = null,
    val mFreeMg: Double? = null,
    val mLoadedMg: Double? = null,
    val eePercent: Double? = null,
    val dlPercent: Double? = null,
    val resolvedSupConcMgPerL: Double? = null
)

data class ZeroOrderFit(
    val k0: Double,
    val intercept: Double,
    val rSquared: Double,
    val validCount: Int
)

data class FirstOrderFit(
    val k1: Double,
    val intercept: Double,
    val rSquared: Double,
    val validCount: Int
)

data class HiguchiFit(
    val kH: Double,
    val intercept: Double,
    val rSquared: Double,
    val validCount: Int
)

data class KorsmeyerPeppasFit(
    val kKp: Double,
    val n: Double,
    val interceptLnK: Double,
    val rSquared: Double,
    val validCount: Int,
    val usedFallbackBeyond60: Boolean,
    val mechanismLabel: String,
    val geometry: ReleaseGeometry
)

data class ReleaseFitSummary(
    val zeroOrder: ZeroOrderFit? = null,
    val firstOrder: FirstOrderFit? = null,
    val higuchi: HiguchiFit? = null,
    val korsmeyerPeppas: KorsmeyerPeppasFit? = null,
    val bestModel: ReleaseModelType? = null
) {
    val bestR2: Double?
        get() = when (bestModel) {
            ReleaseModelType.ZERO_ORDER -> zeroOrder?.rSquared
            ReleaseModelType.FIRST_ORDER -> firstOrder?.rSquared
            ReleaseModelType.HIGUCHI -> higuchi?.rSquared
            ReleaseModelType.KORSMEYER_PEPPAS -> korsmeyerPeppas?.rSquared
            null -> null
        }

    val hasAnyFit: Boolean
        get() = zeroOrder != null || firstOrder != null || higuchi != null || korsmeyerPeppas != null
}

data class DrugReleaseUiState(
    // Card A: EE% & DL%
    val isLoadingCardExpanded: Boolean = true,
    val drugMassUnit: DrugMassUnit = DrugMassUnit.MG,
    val initialDrugInput: String = "",
    val carrierMassMgInput: String = "",
    val freeDrugMode: FreeDrugMode = FreeDrugMode.SUPERNATANT_CONC,
    val freeDrugDirectInput: String = "",
    val supVolumeMlInput: String = "",
    val supMeasuredInput: String = "",
    val supDfOverrideInput: String = "",
    val dlDenominatorMode: DlDenominatorMode = DlDenominatorMode.TOTAL_LOADED_CARRIER,
    val loadingResult: DrugLoadingResult = DrugLoadingResult(),

    // Card B: Cumulative Drug Release Profile
    val releaseM0Input: String = "",
    val releaseVTotalMlInput: String = "50",
    val releaseVSampleMlInput: String = "2",
    val releaseTimeUnit: TimeUnit = TimeUnit.H,
    val releaseGeometry: ReleaseGeometry = ReleaseGeometry.SPHERE,
    val releaseChartView: ReleaseChartView = ReleaseChartView.CUMULATIVE_RELEASE,

    val releaseRows: List<ReleaseRowInput> = emptyList(),
    val newReleaseTime: String = "",
    val newReleaseMeasured: String = "",
    val newReleaseDf: String = "",

    val computedReleaseRows: List<ComputedReleaseRow> = emptyList(),
    val releaseFit: ReleaseFitSummary = ReleaseFitSummary(),
    val anyRowExceeds100: Boolean = false
)
