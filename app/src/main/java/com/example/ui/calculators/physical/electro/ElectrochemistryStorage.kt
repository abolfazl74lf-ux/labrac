package com.example.ui.calculators.physical.electro

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson

data class PersistedElectroState(
    val selectedTab: Int = 0,
    // Tab 1: Nernst Eq
    val tempUnit: ElectroTempUnit = ElectroTempUnit.KELVIN,
    val qInputMode: QInputMode = QInputMode.DIRECT_Q,
    val standardE0Text: String = "1.104",
    val electronsTransferredText: String = "2",
    val reactionQuotientQText: String = "0.01",
    val prodConcText: String = "0.01",
    val prodCoeffText: String = "1",
    val reactConcText: String = "1.0",
    val reactCoeffText: String = "1",
    val nernstTempText: String = "298.15",
    // Tab 2: Cell Builder
    val cathodeIndex: Int = DEFAULT_CATHODE_INDEX,
    val anodeIndex: Int = DEFAULT_ANODE_INDEX,
    // Tab 3: Faraday & Plating
    val faradaySolveMode: Int = 0,
    val selectedSpeciesIndex: Int = 0,
    val metalMolarMassText: String = "63.546",
    val metalElectronsText: String = "2",
    val metalDensityText: String = "8.96",
    val faradayEfficiencyText: String = "100",
    val electrodeAreaText: String = "1.0",
    val currentUnit: CurrentUnit = CurrentUnit.AMPS,
    val timeUnit: TimeUnit = TimeUnit.MINUTES,
    val massUnit: MassUnit = MassUnit.GRAMS,
    val currentText: String = "1.0",
    val timeText: String = "30.0",
    val targetMassText: String = "0.59",
    // Tab 4: Ref Electrodes
    val refPotentialText: String = "0.200",
    val refPotentialUnit: PotentialUnit = PotentialUnit.VOLTS,
    val fromRefIndex: Int = DEFAULT_FROM_REF_INDEX,
    val toRefIndex: Int = DEFAULT_TO_REF_INDEX,
    val refPhText: String = "7.0",
    val refTempUnit: ElectroTempUnit = ElectroTempUnit.CELSIUS,
    val refTempText: String = "25",
    val customRefOffsetText: String = "0.000"
)

class ElectrochemistryStorage(private val prefs: SharedPreferences) {
    private val gson = Gson()

    fun load(): PersistedElectroState? {
        val raw = prefs.getString(KEY_STATE, null) ?: return null
        return runCatching {
            val obj = com.google.gson.JsonParser.parseString(raw).asJsonObject
            val defaults = PersistedElectroState()
            fun str(key: String, fb: String): String =
                obj.get(key)?.takeIf { !it.isJsonNull }?.asString ?: fb
            fun int(key: String, fb: Int): Int =
                obj.get(key)?.takeIf { !it.isJsonNull }?.asInt ?: fb
            fun <E : Enum<E>> enumVal(key: String, values: List<E>, fb: E): E {
                val s = obj.get(key)?.takeIf { !it.isJsonNull }?.asString ?: return fb
                return values.firstOrNull { it.name == s } ?: fb
            }
            PersistedElectroState(
                selectedTab = int("selectedTab", defaults.selectedTab),
                tempUnit = enumVal("tempUnit", ElectroTempUnit.entries, defaults.tempUnit),
                qInputMode = enumVal("qInputMode", QInputMode.entries, defaults.qInputMode),
                standardE0Text = str("standardE0Text", defaults.standardE0Text),
                electronsTransferredText = str("electronsTransferredText", defaults.electronsTransferredText),
                reactionQuotientQText = str("reactionQuotientQText", defaults.reactionQuotientQText),
                prodConcText = str("prodConcText", defaults.prodConcText),
                prodCoeffText = str("prodCoeffText", defaults.prodCoeffText),
                reactConcText = str("reactConcText", defaults.reactConcText),
                reactCoeffText = str("reactCoeffText", defaults.reactCoeffText),
                nernstTempText = str("nernstTempText", defaults.nernstTempText),
                cathodeIndex = int("cathodeIndex", defaults.cathodeIndex),
                anodeIndex = int("anodeIndex", defaults.anodeIndex),
                faradaySolveMode = int("faradaySolveMode", defaults.faradaySolveMode),
                selectedSpeciesIndex = int("selectedSpeciesIndex", int("selectedMetalIndex", defaults.selectedSpeciesIndex)),
                metalMolarMassText = str("metalMolarMassText", defaults.metalMolarMassText),
                metalElectronsText = str("metalElectronsText", defaults.metalElectronsText),
                metalDensityText = str("metalDensityText", defaults.metalDensityText),
                faradayEfficiencyText = str("faradayEfficiencyText", defaults.faradayEfficiencyText),
                electrodeAreaText = str("electrodeAreaText", defaults.electrodeAreaText),
                currentUnit = enumVal("currentUnit", CurrentUnit.entries, defaults.currentUnit),
                timeUnit = enumVal("timeUnit", TimeUnit.entries, defaults.timeUnit),
                massUnit = enumVal("massUnit", MassUnit.entries, defaults.massUnit),
                currentText = str("currentText", str("currentAmpsText", defaults.currentText)),
                timeText = str("timeText", str("timeMinutesText", defaults.timeText)),
                targetMassText = str("targetMassText", str("targetMassGramsText", defaults.targetMassText)),
                refPotentialText = str("refPotentialText", defaults.refPotentialText),
                refPotentialUnit = enumVal("refPotentialUnit", PotentialUnit.entries, defaults.refPotentialUnit),
                fromRefIndex = int("fromRefIndex", defaults.fromRefIndex),
                toRefIndex = int("toRefIndex", defaults.toRefIndex),
                refPhText = str("refPhText", defaults.refPhText),
                refTempUnit = enumVal("refTempUnit", ElectroTempUnit.entries, defaults.refTempUnit),
                refTempText = str("refTempText", defaults.refTempText),
                customRefOffsetText = str("customRefOffsetText", defaults.customRefOffsetText)
            )
        }.getOrNull()
    }

    fun save(state: PersistedElectroState) {
        prefs.edit().putString(KEY_STATE, gson.toJson(state)).apply()
    }

    companion object {
        private const val PREFS_NAME = "electrochemistry_suite_prefs"
        private const val KEY_STATE = "persisted_electro_state_json"

        fun fromContext(context: Context): ElectrochemistryStorage {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return ElectrochemistryStorage(prefs)
        }
    }
}
