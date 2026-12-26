package com.example.ui.calculators.adsorption

import java.util.UUID

/** Top-level tabs for the Adsorption & Release Lab screen. */
enum class AdsorptionLabTab(val label: String) {
    ADSORPTION_DEGRADATION("Adsorption / Degradation"),
    DRUG_LOADING_RELEASE("Drug Loading & Release")
}

/** Shared concentration input mode toggled in the collapsible calibration card. */
enum class InputConcentrationMode(val label: String) {
    DIRECT_CONCENTRATION("Direct Conc. (C)"),
    ABSORBANCE_TO_CONC("Absorbance (A) → Conc.")
}

/** Sub-modes inside Tab 1 (Adsorption & Photocatalytic Degradation). */
enum class AdsorptionSubMode(val shortLabel: String, val fullLabel: String) {
    KINETICS_DEGRADATION("Kinetics / Degradation", "Kinetics / Degradation (vs. Time)"),
    ISOTHERM("Isotherm", "Isotherm (vs. Conc.)")
}

enum class MassUnit(val symbol: String) {
    MG("mg"),
    G("g");

    fun toGrams(value: Double): Double = when (this) {
        MG -> value / 1000.0
        G -> value
    }
}

enum class ConcUnit(val symbol: String, val displayLabel: String) {
    MG_PER_L("mg/L", "mg/L (ppm)"),
    UG_PER_ML("µg/mL", "µg/mL")
}

enum class TimeUnit(val symbol: String) {
    MIN("min"),
    H("h")
}

/** Chart display options for Kinetics / Degradation mode. */
enum class KineticsChartView(val label: String) {
    REMOVAL_VS_TIME("R% vs t"),
    QT_VS_TIME("qₜ vs t"),
    LINEAR_PFO_DECAY("ln(C₀/Cₜ) vs t"),
    LINEAR_PSO("t/qₜ vs t")
}

/** Chart display options for Isotherm mode. */
enum class IsothermChartView(val label: String) {
    QE_VS_CE("qₑ vs Cₑ"),
    LINEAR_LANGMUIR("Langmuir Linear"),
    LINEAR_FREUNDLICH("Freundlich Linear")
}

enum class KineticsModelType(val title: String, val shortName: String) {
    PFO_DECAY("Photocatalysis / PFO Decay", "PFO Decay"),
    PSO_ADSORPTION("Pseudo-Second-Order (Ho & McKay)", "PSO (Ho & McKay)"),
    LAGERGREN_PFO("Lagergren Pseudo-First-Order", "Lagergren PFO")
}

enum class IsothermModelType(val title: String, val shortName: String) {
    LANGMUIR("Langmuir Isotherm", "Langmuir"),
    FREUNDLICH("Freundlich Isotherm", "Freundlich")
}

/** Lightweight option extracted from the app's existing Saved Calibration Curves storage. */
data class SavedLinearCurveOption(
    val id: String,
    val name: String,
    val slope: Double,
    val intercept: Double,
    val rSquared: Double,
    val pointCount: Int,
    val originalFitLabel: String,
    val isApproximatedLinear: Boolean = false
)

/** Shared optional calibration config used across Tab 1 (and reusable in Tab 2). */
data class CalibrationConfig(
    val mode: InputConcentrationMode = InputConcentrationMode.DIRECT_CONCENTRATION,
    val selectedCurveId: String? = null,
    val selectedCurveName: String? = null,
    val selectedCurveR2: Double? = null,
    val slopeInput: String = "",
    val interceptInput: String = "0",
    val defaultDfInput: String = "1.0"
) {
    val slope: Double? get() = slopeInput.toDoubleOrNull()?.takeIf { it.isFinite() && it != 0.0 }
    val intercept: Double get() = interceptInput.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
    val defaultDf: Double get() = defaultDfInput.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
    val isAbsorbanceMode: Boolean get() = mode == InputConcentrationMode.ABSORBANCE_TO_CONC
    val isCalibrationReady: Boolean get() = !isAbsorbanceMode || slope != null
}

/** Editable row for Kinetics / Degradation mode. */
data class KineticRowInput(
    val id: String = UUID.randomUUID().toString(),
    val timeInput: String,
    val measuredInput: String,
    val dfOverrideInput: String = ""
)

/** Computed row displayed in Kinetics / Degradation mode. */
data class ComputedKineticRow(
    val id: String,
    val time: Double,
    val measuredValue: Double,
    val dfUsed: Double,
    val ct: Double,
    val removalPercent: Double?,
    val qtMgPerG: Double?,
    val isValid: Boolean
)

/** Editable row for Isotherm mode. */
data class IsothermRowInput(
    val id: String = UUID.randomUUID().toString(),
    val c0Input: String,
    val measuredCeOrAeInput: String,
    val dfOverrideInput: String = ""
)

/** Computed row displayed in Isotherm mode. */
data class ComputedIsothermRow(
    val id: String,
    val c0: Double,
    val measuredValue: Double,
    val dfUsed: Double,
    val ce: Double,
    val removalPercent: Double?,
    val qeMgPerG: Double?,
    val isValid: Boolean
)

data class LinearRegressionStats(
    val slope: Double,
    val intercept: Double,
    val rSquared: Double,
    val count: Int
)

data class PfoDecayFit(
    val kApp: Double,
    val intercept: Double,
    val halfLife: Double?,
    val rSquared: Double,
    val validCount: Int
)

data class PsoAdsorptionFit(
    val k2: Double?,
    val qeCalc: Double?,
    val slope: Double,
    val intercept: Double,
    val rSquared: Double,
    val validCount: Int
)

data class LagergrenPfoFit(
    val k1: Double,
    val qeExp: Double,
    val qeCalc: Double?,
    val intercept: Double,
    val rSquared: Double,
    val validCount: Int
)

data class KineticsFitSummary(
    val pfoDecay: PfoDecayFit? = null,
    val psoAdsorption: PsoAdsorptionFit? = null,
    val lagergrenPfo: LagergrenPfoFit? = null,
    val bestModel: KineticsModelType? = null
) {
    val bestR2: Double?
        get() = when (bestModel) {
            KineticsModelType.PFO_DECAY -> pfoDecay?.rSquared
            KineticsModelType.PSO_ADSORPTION -> psoAdsorption?.rSquared
            KineticsModelType.LAGERGREN_PFO -> lagergrenPfo?.rSquared
            null -> null
        }

    val hasAnyFit: Boolean
        get() = pfoDecay != null || psoAdsorption != null || lagergrenPfo != null
}

data class LangmuirFit(
    val qMax: Double?,
    val kL: Double?,
    val rL: Double?,
    val favorabilityLabel: String,
    val slope: Double,
    val intercept: Double,
    val rSquared: Double,
    val validCount: Int
)

data class FreundlichFit(
    val kF: Double?,
    val invN: Double,
    val n: Double?,
    val interceptLnKf: Double,
    val rSquared: Double,
    val validCount: Int
)

data class IsothermFitSummary(
    val langmuir: LangmuirFit? = null,
    val freundlich: FreundlichFit? = null,
    val bestModel: IsothermModelType? = null
) {
    val bestR2: Double?
        get() = when (bestModel) {
            IsothermModelType.LANGMUIR -> langmuir?.rSquared
            IsothermModelType.FREUNDLICH -> freundlich?.rSquared
            null -> null
        }

    val hasAnyFit: Boolean
        get() = langmuir != null || freundlich != null
}

data class AdsorptionReleaseUiState(
    // Profile Archive -> Focused Workspace state
    val profiles: List<AdsorptionProfileRecord> = emptyList(),
    val activeProfileId: String? = null,
    val activeProfileTitle: String = "",
    val activeProfileType: ExperimentProfileType = ExperimentProfileType.ADSORPTION_KINETICS,
    val lastSavedTimestamp: Long? = null,

    val activeTab: AdsorptionLabTab = AdsorptionLabTab.ADSORPTION_DEGRADATION,
    val isCalibrationCardExpanded: Boolean = true,
    val calibration: CalibrationConfig = CalibrationConfig(),
    val savedCurves: List<SavedLinearCurveOption> = emptyList(),
    val subMode: AdsorptionSubMode = AdsorptionSubMode.KINETICS_DEGRADATION,

    // Experiment setup
    val volumeMlInput: String = "100",
    val massInput: String = "25",
    val massUnit: MassUnit = MassUnit.MG,
    val concUnit: ConcUnit = ConcUnit.MG_PER_L,
    val timeUnit: TimeUnit = TimeUnit.MIN,
    val c0Input: String = "",
    val c0DfOverrideInput: String = "",

    // Entry rows & quick-add inputs
    val kineticRows: List<KineticRowInput> = emptyList(),
    val newKineticTime: String = "",
    val newKineticMeasured: String = "",
    val newKineticDf: String = "",

    val isothermRows: List<IsothermRowInput> = emptyList(),
    val newIsothermC0: String = "",
    val newIsothermMeasured: String = "",
    val newIsothermDf: String = "",

    // Computed outputs
    val resolvedC0: Double? = null,
    val computedKineticRows: List<ComputedKineticRow> = emptyList(),
    val computedIsothermRows: List<ComputedIsothermRow> = emptyList(),
    val kineticsFit: KineticsFitSummary = KineticsFitSummary(),
    val isothermFit: IsothermFitSummary = IsothermFitSummary(),

    // Chart view selectors
    val kineticsChartView: KineticsChartView = KineticsChartView.REMOVAL_VS_TIME,
    val isothermChartView: IsothermChartView = IsothermChartView.QE_VS_CE,

    // Tab 2: Drug Loading & Release
    val drugRelease: DrugReleaseUiState = DrugReleaseUiState(),

    // Inline feedback
    val errorMessage: String? = null,
    val noticeMessage: String? = null
)
