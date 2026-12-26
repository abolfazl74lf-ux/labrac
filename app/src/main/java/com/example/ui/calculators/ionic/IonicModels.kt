package com.example.ui.calculators.ionic

enum class IonicTab(val title: String) {
    IONIC_STRENGTH("Ionic Strength & γ±"),
    SOLUBILITY_KSP("Solubility & Ksp"),
    CONDUCTIVITY("Conductivity")
}

enum class ConcUnit(val label: String, val toMolarFactor: Double) {
    MM("mM", 1e-3),
    M("M", 1.0)
}

enum class TempUnit(val label: String) {
    CELSIUS("°C"),
    KELVIN("K")
}

enum class ActivityModelMode(val shortLabel: String, val displayName: String) {
    AUTO("Auto", "Auto (Recommended)"),
    DAVIES("Davies", "Davies"),
    EXTENDED_DH("Extended D–H", "Extended Debye–Hückel"),
    LIMITING_LAW("Limiting Law", "Debye–Hückel Limiting Law")
}

enum class ActiveActivityModel(val badgeLabel: String, val fullName: String) {
    LIMITING_LAW("Limiting Law", "Debye–Hückel Limiting Law"),
    EXTENDED_DH("Extended D–H", "Extended Debye–Hückel"),
    DAVIES("Davies", "Davies Equation")
}

data class IonDefinition(
    val symbol: String,
    val name: String,
    val charge: Int,
    val kiellandPm: Double
)

data class IonStoich(
    val ion: IonDefinition,
    val coefficient: Int
)

data class ElectrolyteDefinition(
    val id: String,
    val formula: String,
    val name: String,
    val category: String,
    val ions: List<IonStoich>
) {
    val ionicStrengthFactor: Double
        get() = 0.5 * ions.sumOf { it.coefficient * it.ion.charge * it.ion.charge.toDouble() }
}

data class SolutionEntry(
    val id: String,
    val isCustomIon: Boolean = false,
    val electrolyteId: String? = null,
    val displayLabel: String = "",
    val concentrationText: String = "",
    val unit: String = ConcUnit.MM.name,
    val customSymbol: String = "",
    val customCharge: Int = 1,
    val customKiellandPm: String = "450"
) {
    fun unitEnum(): ConcUnit = ConcUnit.entries.firstOrNull { it.name == unit } ?: ConcUnit.MM
}

data class ElectrolytePreset(
    val id: String,
    val chipLabel: String,
    val description: String,
    val entries: List<SolutionEntry>
)

data class IonicSession(
    val activeTab: String = IonicTab.IONIC_STRENGTH.name,
    val temperatureText: String = "25.0",
    val tempUnit: String = TempUnit.CELSIUS.name,
    val globalUnit: String = ConcUnit.MM.name,
    val modelMode: String = ActivityModelMode.AUTO.name,
    val chartChargeAbs: Int = 1,
    val equationsExpanded: Boolean = false,
    val entries: List<SolutionEntry>? = emptyList(),
    // Step 2 — Tab 2: Solubility & Ksp (nullable for safe Gson migration)
    val kspSubMode: String? = null,
    val kspSaltId: String? = null,
    val kspCustomName: String? = null,
    val kspCustomKsp: String? = null,
    val kspCustomA: String? = null,
    val kspCustomB: String? = null,
    val kspCustomZPlus: String? = null,
    val kspCustomZMinus: String? = null,
    val kspCustomMw: String? = null,
    val kspCommonType: String? = null,
    val kspCommonConc: String? = null,
    val kspCommonUnit: String? = null,
    val kspBgIonicStrength: String? = null,
    val kspSyncedFromTab1: Boolean? = null,
    val kspPrecipCation: String? = null,
    val kspPrecipCationUnit: String? = null,
    val kspPrecipAnion: String? = null,
    val kspPrecipAnionUnit: String? = null,
    // Step 2 — Tab 3: Conductivity & Kohlrausch (nullable for safe Gson migration)
    val condSubMode: String? = null,
    val condCalExpanded: Boolean? = null,
    val condCalStdId: String? = null,
    val condCalTemp: String? = null,
    val condCalInputType: String? = null,
    val condCalReading: String? = null,
    val condKappaText: String? = null,
    val condKappaUnit: String? = null,
    val condBlankText: String? = null,
    val condConcText: String? = null,
    val condConcUnit: String? = null,
    val condElectrolyteId: String? = null,
    val condCustomLambda0: String? = null,
    val condKohlrauschType: String? = null,
    val condKohlrauschInputMode: String? = null,
    val condWeakPlotMode: String? = null,
    val condKohlrauschRows: List<KohlrauschDataPoint>? = null
) {
    fun safeEntries(): List<SolutionEntry> = entries.orEmpty()
    fun activeTabEnum(): IonicTab = IonicTab.entries.firstOrNull { it.name == activeTab } ?: IonicTab.IONIC_STRENGTH
    fun tempUnitEnum(): TempUnit = TempUnit.entries.firstOrNull { it.name == tempUnit } ?: TempUnit.CELSIUS
    fun globalUnitEnum(): ConcUnit = ConcUnit.entries.firstOrNull { it.name == globalUnit } ?: ConcUnit.MM
    fun modelModeEnum(): ActivityModelMode =
        ActivityModelMode.entries.firstOrNull { it.name == modelMode } ?: ActivityModelMode.AUTO

    fun kspSubModeEnum(): KspSubMode =
        KspSubMode.entries.firstOrNull { it.name == kspSubMode } ?: KspSubMode.SOLUBILITY
    fun kspCommonTypeEnum(): CommonIonType =
        CommonIonType.entries.firstOrNull { it.name == kspCommonType } ?: CommonIonType.NONE
    fun kspCommonUnitEnum(): ConcUnit =
        ConcUnit.entries.firstOrNull { it.name == kspCommonUnit } ?: ConcUnit.MM
    fun kspPrecipCationUnitEnum(): ConcUnit =
        ConcUnit.entries.firstOrNull { it.name == kspPrecipCationUnit } ?: ConcUnit.MM
    fun kspPrecipAnionUnitEnum(): ConcUnit =
        ConcUnit.entries.firstOrNull { it.name == kspPrecipAnionUnit } ?: ConcUnit.MM
    fun safeKspCustomName(): String = kspCustomName ?: "Custom Salt"
    fun safeKspCustomKsp(): String = kspCustomKsp ?: "1.77e-10"
    fun safeKspCustomA(): String = kspCustomA ?: "1"
    fun safeKspCustomB(): String = kspCustomB ?: "1"
    fun safeKspCustomZPlus(): String = kspCustomZPlus ?: "1"
    fun safeKspCustomZMinus(): String = kspCustomZMinus ?: "-1"
    fun safeKspCustomMw(): String = kspCustomMw ?: "100.0"
    fun safeKspCommonConc(): String = kspCommonConc ?: "0"
    fun safeKspBgIonicStrength(): String = kspBgIonicStrength ?: "0"
    fun safeKspPrecipCation(): String = kspPrecipCation ?: "1.0"
    fun safeKspPrecipAnion(): String = kspPrecipAnion ?: "1.0"

    fun condSubModeEnum(): CondSubMode =
        CondSubMode.entries.firstOrNull { it.name == condSubMode } ?: CondSubMode.MOLAR_CELL_CAL
    fun condCalInputTypeEnum(): CellCalInputType =
        CellCalInputType.entries.firstOrNull { it.name == condCalInputType } ?: CellCalInputType.CONDUCTANCE_US
    fun condKappaUnitEnum(): CondUnit =
        CondUnit.entries.firstOrNull { it.name == condKappaUnit } ?: CondUnit.US_CM
    fun condConcUnitEnum(): ConcUnit =
        ConcUnit.entries.firstOrNull { it.name == condConcUnit } ?: ConcUnit.MM
    fun condKohlrauschTypeEnum(): KohlrauschType =
        KohlrauschType.entries.firstOrNull { it.name == condKohlrauschType } ?: KohlrauschType.STRONG
    fun condKohlrauschInputModeEnum(): KohlrauschInputMode =
        KohlrauschInputMode.entries.firstOrNull { it.name == condKohlrauschInputMode } ?: KohlrauschInputMode.LAMBDA_M
    fun condWeakPlotModeEnum(): WeakPlotMode =
        WeakPlotMode.entries.firstOrNull { it.name == condWeakPlotMode } ?: WeakPlotMode.CURVED_LAMBDA_SQRT_C
    fun safeCondCalTemp(): String = condCalTemp ?: "25.0"
    fun safeCondCalReading(): String = condCalReading ?: ""
    fun safeCondKappaText(): String = condKappaText ?: "160"
    fun safeCondBlankText(): String = condBlankText ?: "1.5"
    fun safeCondConcText(): String = condConcText ?: "10"
    fun safeCondCustomLambda0(): String = condCustomLambda0 ?: "390.5"
    fun safeCondKohlrauschRows(): List<KohlrauschDataPoint> = condKohlrauschRows.orEmpty()
}

data class IonActivityRow(
    val symbol: String,
    val charge: Int,
    val kiellandPm: Double,
    val molarityM: Double,
    val gamma: Double,
    val activityM: Double,
    val isCustom: Boolean = false
)

data class IonicConstants(
    val tempC: Double,
    val tempK: Double,
    val dielectricConstant: Double,
    val debyeA: Double,
    val debyeBNm: Double,
    val debyeBPm: Double,
    val tempOutOfRange: Boolean
)

data class IonicCalculationResult(
    val constants: IonicConstants,
    val ionicStrengthM: Double,
    val ionicStrengthMm: Double,
    val sqrtI: Double,
    val debyeLengthNm: Double?,
    val selectedMode: ActivityModelMode,
    val activeModel: ActiveActivityModel,
    val exceedsDaviesRange: Boolean,
    val meanGammaPm: Double?,
    val meanGammaLabel: String,
    val meanGammaSubtitle: String,
    val chargeBalanceRatio: Double?,
    val chargeBalanceWarning: String?,
    val ions: List<IonActivityRow>
)
