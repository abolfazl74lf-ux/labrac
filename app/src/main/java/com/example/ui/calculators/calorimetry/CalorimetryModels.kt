package com.example.ui.calculators.calorimetry

import java.util.UUID

enum class CalorimetryTab(val title: String) {
    LAB_CALORIMETRY("Lab Calorimetry"),
    HESS_BONDS("Hess & Bonds"),
    SAFETY_DTAD("Safety & ΔTad")
}

enum class EnergyUnit(val label: String) {
    KJ_MOL("kJ/mol"),
    KCAL_MOL("kcal/mol")
}

enum class LabCalorimetryMode(val label: String, val shortLabel: String) {
    COFFEE_CUP("Coffee-Cup (Solution)", "Coffee-Cup"),
    BOMB("Bomb Calorimeter", "Bomb"),
    CALIBRATE("Calibrate C_cal", "Calibrate")
}

enum class SolventCpPreset(val label: String, val cpJPerGC: Double?) {
    WATER("Water / Dilute Aq", 4.184),
    ETHANOL("Ethanol", 2.44),
    METHANOL("Methanol", 2.51),
    ACETONE("Acetone", 2.17),
    DMSO("DMSO", 1.97),
    ACETIC_ACID("Acetic Acid", 2.05),
    CUSTOM("Custom", null)
}

enum class TempUnit(val label: String) {
    CELSIUS("°C"),
    KELVIN("K")
}

enum class MolesUnit(val label: String, val toMolFactor: Double) {
    MOL("mol", 1.0),
    MMOL("mmol", 1e-3)
}

enum class HeatCapUnit(val label: String, val toJPerCFactor: Double) {
    KJ_PER_C("kJ/°C", 1000.0),
    J_PER_C("J/°C", 1.0)
}

enum class BombInputMode(val label: String) {
    MASS_AND_MM("Mass + M.M."),
    DIRECT_MOLES("Direct Moles")
}

enum class CalibrateSubMode(val label: String) {
    BENZOIC_ACID("Benzoic Acid Bomb Standard"),
    HOT_COLD_WATER("Hot + Cold Water Mixing")
}

data class ThermogramPointRow(
    val id: String = UUID.randomUUID().toString(),
    val timeText: String = "",
    val tempText: String = "",
    val skipped: Boolean = false
)

data class CalorimetrySession(
    val activeTab: String = CalorimetryTab.LAB_CALORIMETRY.name,
    val energyUnit: String = EnergyUnit.KJ_MOL.name,
    val labMode: String = LabCalorimetryMode.COFFEE_CUP.name,

    // Mode A: Coffee-Cup (Constant Pressure)
    val ccSolventPreset: String = SolventCpPreset.WATER.name,
    val ccUseVolumeDensity: Boolean = false,
    val ccMassText: String = "100.0",
    val ccVolumeMlText: String = "100.0",
    val ccDensityText: String = "1.00",
    val ccCpText: String = "4.184",
    val ccCalConstText: String = "0",
    val ccTempUnit: String = TempUnit.CELSIUS.name,
    val ccTempInitText: String = "22.0",
    val ccTempFinalText: String = "28.85",
    val ccMolesText: String = "50.0",
    val ccMolesUnit: String = MolesUnit.MMOL.name,

    // Mode B: Bomb Calorimeter (Constant Volume)
    val bombHeatCapText: String = "10.0",
    val bombHeatCapUnit: String = HeatCapUnit.KJ_PER_C.name,
    val bombDeltaTText: String = "3.26",
    val bombInputMode: String = BombInputMode.MASS_AND_MM.name,
    val bombMassText: String = "0.6846",
    val bombMolarMassText: String = "342.30",
    val bombDirectMolesText: String = "0.002",
    val bombDirectMolesUnit: String = MolesUnit.MOL.name,
    val bombWireHeatText: String = "0",
    val bombDeltaNGasText: String = "0",
    val bombRefTempKText: String = "298.15",

    // Mode C: Calibration
    val calSubMode: String = CalibrateSubMode.BENZOIC_ACID.name,
    val calBenzoicMassText: String = "1.000",
    val calBenzoicWireJText: String = "50",
    val calBenzoicDeltaTText: String = "2.65",
    val calColdMassText: String = "50.0",
    val calColdTempText: String = "21.0",
    val calHotMassText: String = "50.0",
    val calHotTempText: String = "60.0",
    val calFinalTempText: String = "39.0",

    // Collapsible Cooling-Curve ΔT Extrapolation
    val curveMixingTimeText: String = "135",
    val curveRows: List<ThermogramPointRow>? = null,

    // Step 2 nullable fields for safe Gson migration of Step 1 saved sessions
    val hessBondsMode: String? = null,
    val hessReactants: List<ReactionParticipantRow>? = null,
    val hessProducts: List<ReactionParticipantRow>? = null,
    val bdeBroken: List<BondCountRow>? = null,
    val bdeFormed: List<BondCountRow>? = null,

    val safetyDeltaHKjText: String? = null,
    val safetyMolesText: String? = null,
    val safetyMolesUnit: String? = null,
    val safetySolventPreset: String? = null,
    val safetyMediumMode: String? = null,
    val safetyVolumeMlText: String? = null,
    val safetyMassGText: String? = null,
    val safetyCpText: String? = null,
    val safetyDensityText: String? = null,
    val safetyBoilingPointCText: String? = null,
    val safetyInitialTempCText: String? = null,
    val safetyAdditionTimeMinText: String? = null,
    val safetyTargetSafeDtText: String? = null
) {
    fun activeTabEnum(): CalorimetryTab =
        CalorimetryTab.entries.firstOrNull { it.name == activeTab } ?: CalorimetryTab.LAB_CALORIMETRY

    fun energyUnitEnum(): EnergyUnit =
        EnergyUnit.entries.firstOrNull { it.name == energyUnit } ?: EnergyUnit.KJ_MOL

    fun labModeEnum(): LabCalorimetryMode =
        LabCalorimetryMode.entries.firstOrNull { it.name == labMode } ?: LabCalorimetryMode.COFFEE_CUP

    fun solventPresetEnum(): SolventCpPreset =
        SolventCpPreset.entries.firstOrNull { it.name == ccSolventPreset } ?: SolventCpPreset.WATER

    fun ccTempUnitEnum(): TempUnit =
        TempUnit.entries.firstOrNull { it.name == ccTempUnit } ?: TempUnit.CELSIUS

    fun ccMolesUnitEnum(): MolesUnit =
        MolesUnit.entries.firstOrNull { it.name == ccMolesUnit } ?: MolesUnit.MMOL

    fun bombHeatCapUnitEnum(): HeatCapUnit =
        HeatCapUnit.entries.firstOrNull { it.name == bombHeatCapUnit } ?: HeatCapUnit.KJ_PER_C

    fun bombInputModeEnum(): BombInputMode =
        BombInputMode.entries.firstOrNull { it.name == bombInputMode } ?: BombInputMode.MASS_AND_MM

    fun bombDirectMolesUnitEnum(): MolesUnit =
        MolesUnit.entries.firstOrNull { it.name == bombDirectMolesUnit } ?: MolesUnit.MOL

    fun calSubModeEnum(): CalibrateSubMode =
        CalibrateSubMode.entries.firstOrNull { it.name == calSubMode } ?: CalibrateSubMode.BENZOIC_ACID

    fun safeCurveRows(): List<ThermogramPointRow> = curveRows.orEmpty()

    fun hessBondsModeEnum(): HessBondsMode =
        HessBondsMode.entries.firstOrNull { it.name == hessBondsMode } ?: HessBondsMode.HESS_FORMATION

    fun safeHessReactants(): List<ReactionParticipantRow> =
        hessReactants ?: HessPresets.reactantsAndProducts(HessPreset.METHANE_COMBUSTION).first

    fun safeHessProducts(): List<ReactionParticipantRow> =
        hessProducts ?: HessPresets.reactantsAndProducts(HessPreset.METHANE_COMBUSTION).second

    fun safeBdeBroken(): List<BondCountRow> = bdeBroken ?: listOf(
        BondCountRow(label = "C–H", bdeKjMol = 413.0, countText = "4"),
        BondCountRow(label = "O=O", bdeKjMol = 498.0, countText = "2")
    )

    fun safeBdeFormed(): List<BondCountRow> = bdeFormed ?: listOf(
        BondCountRow(label = "C=O (CO₂)", bdeKjMol = 799.0, countText = "2"),
        BondCountRow(label = "O–H", bdeKjMol = 463.0, countText = "4")
    )

    fun safetyMolesUnitEnum(): MolesUnit =
        MolesUnit.entries.firstOrNull { it.name == safetyMolesUnit } ?: MolesUnit.MOL

    fun safetySolventPresetEnum(): SafetySolventPreset =
        SafetySolventPreset.entries.firstOrNull { it.name == safetySolventPreset } ?: SafetySolventPreset.THF

    fun safetyMediumModeEnum(): SafetyMediumInputMode =
        SafetyMediumInputMode.entries.firstOrNull { it.name == safetyMediumMode } ?: SafetyMediumInputMode.VOLUME_ML
}

object CalorimetrySamples {
    // Classic HCl + NaOH Neutralization: 100 mL total aq, ΔT = +6.85 °C, n = 0.050 mol -> ΔH ≈ -57.3 kJ/mol
    fun applyCoffeeCupNeutralization(session: CalorimetrySession): CalorimetrySession =
        session.copy(
            ccSolventPreset = SolventCpPreset.WATER.name,
            ccUseVolumeDensity = false,
            ccMassText = "100.0",
            ccVolumeMlText = "100.0",
            ccDensityText = "1.00",
            ccCpText = "4.184",
            ccCalConstText = "0",
            ccTempUnit = TempUnit.CELSIUS.name,
            ccTempInitText = "22.00",
            ccTempFinalText = "28.85",
            ccMolesText = "50.0",
            ccMolesUnit = MolesUnit.MMOL.name
        )

    // Classic Sucrose Combustion: C12H22O11 + 12 O2 -> 12 CO2 + 11 H2O (Δn_gas = 0)
    // 0.6846 g (2.00 mmol), C_bomb = 10.0 kJ/°C, ΔT = 1.132 °C, q_wire = 40 J -> ΔU ≈ ΔH ≈ -5640 kJ/mol (-16.48 kJ/g)
    fun applyBombSucrose(session: CalorimetrySession): CalorimetrySession =
        session.copy(
            bombHeatCapText = "10.0",
            bombHeatCapUnit = HeatCapUnit.KJ_PER_C.name,
            bombDeltaTText = "1.132",
            bombInputMode = BombInputMode.MASS_AND_MM.name,
            bombMassText = "0.6846",
            bombMolarMassText = "342.30",
            bombWireHeatText = "40",
            bombDeltaNGasText = "0",
            bombRefTempKText = "298.15"
        )

    // Textbook cooling-curve trace with pre-mixing slight upward drift, transition skip at t=140, and linear cooling tail
    fun sampleThermogramRows(): List<ThermogramPointRow> = listOf(
        ThermogramPointRow(timeText = "0", tempText = "22.00"),
        ThermogramPointRow(timeText = "30", tempText = "22.03"),
        ThermogramPointRow(timeText = "60", tempText = "22.06"),
        ThermogramPointRow(timeText = "90", tempText = "22.09"),
        ThermogramPointRow(timeText = "120", tempText = "22.12"),
        ThermogramPointRow(timeText = "150", tempText = "27.80", skipped = true),
        ThermogramPointRow(timeText = "180", tempText = "28.90"),
        ThermogramPointRow(timeText = "210", tempText = "28.75"),
        ThermogramPointRow(timeText = "240", tempText = "28.60"),
        ThermogramPointRow(timeText = "270", tempText = "28.45"),
        ThermogramPointRow(timeText = "300", tempText = "28.30")
    )

    const val SAMPLE_MIXING_TIME = "135"
}
