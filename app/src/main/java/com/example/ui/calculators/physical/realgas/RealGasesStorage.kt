package com.example.ui.calculators.physical.realgas

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken

data class PersistedRealGasesState(
    val selectedTab: Int = 0,
    // Tab 1: Van der Waals
    val vdwSolveMode: VdwSolveMode = VdwSolveMode.PRESSURE,
    val selectedGasIndex: Int = 0, // CO2
    val tempUnit: GasTempUnit = GasTempUnit.KELVIN,
    val volumeUnit: GasVolumeUnit = GasVolumeUnit.LITERS,
    val pressureUnit: GasPressureUnit = GasPressureUnit.BAR,
    val aConstantText: String = "3.658",
    val bConstantText: String = "0.0429",
    val molesNText: String = "1.0",
    val volumeText: String = "1.0",
    val tempText: String = "300.0",
    val pressureInputText: String = "22.4",
    // Tab 2: Clausius-Clapeyron / Rotavap
    val ccMode: CcMode = CcMode.VACUUM_BP,
    val selectedLiquidIndex: Int = 0,
    val ccPressureUnit: CcPressureUnit = CcPressureUnit.MBAR,
    val ccTempUnit: GasTempUnit = GasTempUnit.CELSIUS,
    val deltaHvapText: String = "40.66",
    val refP1Text: String = "1013.25",
    val refT1Text: String = "100.0",
    val targetT2Text: String = "40.0",
    val targetP2Text: String = "53.3",
    val ccFitPoints: List<CcDataPoint> = ClausiusClapeyronEngine.sampleFitPoints(
        GasTempUnit.CELSIUS,
        CcPressureUnit.MBAR
    )
)

class RealGasesStorage(private val prefs: SharedPreferences) {
    private val gson = Gson()
    private val pointListType = object : TypeToken<List<CcDataPoint>>() {}.type

    fun load(): PersistedRealGasesState? {
        val raw = prefs.getString(KEY_STATE, null) ?: return null
        return runCatching {
            val obj = JsonParser.parseString(raw).asJsonObject
            val d = PersistedRealGasesState()
            fun str(key: String, fb: String): String =
                obj.get(key)?.takeIf { !it.isJsonNull }?.asString ?: fb
            fun int(key: String, fb: Int): Int =
                obj.get(key)?.takeIf { !it.isJsonNull }?.asInt ?: fb
            fun <E : Enum<E>> enumVal(key: String, values: List<E>, fb: E): E {
                val s = obj.get(key)?.takeIf { !it.isJsonNull }?.asString ?: return fb
                return values.firstOrNull { it.name == s } ?: fb
            }
            val parsedCcMode = obj.get("ccMode")?.takeIf { !it.isJsonNull }?.let { el ->
                if (el.isJsonPrimitive && el.asJsonPrimitive.isNumber) {
                    if (el.asInt == 0) CcMode.TARGET_VACUUM else CcMode.VACUUM_BP
                } else {
                    CcMode.entries.firstOrNull { it.name == el.asString } ?: d.ccMode
                }
            } ?: d.ccMode
            val fitPts: List<CcDataPoint> = obj.get("ccFitPoints")?.takeIf { it.isJsonArray }?.let { arr ->
                runCatching { gson.fromJson<List<CcDataPoint>>(arr, pointListType) }.getOrNull()
            }?.takeIf { it.isNotEmpty() } ?: d.ccFitPoints

            PersistedRealGasesState(
                selectedTab = int("selectedTab", d.selectedTab),
                vdwSolveMode = enumVal("vdwSolveMode", VdwSolveMode.entries, d.vdwSolveMode),
                selectedGasIndex = int("selectedGasIndex", d.selectedGasIndex),
                tempUnit = enumVal("tempUnit", GasTempUnit.entries, d.tempUnit),
                volumeUnit = enumVal("volumeUnit", GasVolumeUnit.entries, d.volumeUnit),
                pressureUnit = enumVal("pressureUnit", GasPressureUnit.entries, d.pressureUnit),
                aConstantText = str("aConstantText", d.aConstantText),
                bConstantText = str("bConstantText", d.bConstantText),
                molesNText = str("molesNText", d.molesNText),
                volumeText = str("volumeText", d.volumeText),
                tempText = str("tempText", d.tempText),
                pressureInputText = str("pressureInputText", d.pressureInputText),
                ccMode = parsedCcMode,
                selectedLiquidIndex = int("selectedLiquidIndex", d.selectedLiquidIndex),
                ccPressureUnit = enumVal("ccPressureUnit", CcPressureUnit.entries, d.ccPressureUnit),
                ccTempUnit = enumVal("ccTempUnit", GasTempUnit.entries, d.ccTempUnit),
                deltaHvapText = str("deltaHvapText", d.deltaHvapText),
                refP1Text = str("refP1Text", d.refP1Text),
                refT1Text = str("refT1Text", d.refT1Text),
                targetT2Text = str("targetT2Text", d.targetT2Text),
                targetP2Text = str("targetP2Text", d.targetP2Text),
                ccFitPoints = fitPts
            )
        }.getOrNull()
    }

    fun save(state: PersistedRealGasesState) {
        prefs.edit().putString(KEY_STATE, gson.toJson(state)).apply()
    }

    companion object {
        private const val PREFS_NAME = "real_gases_suite_prefs"
        private const val KEY_STATE = "persisted_real_gases_state_json"

        fun fromContext(context: Context): RealGasesStorage {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return RealGasesStorage(prefs)
        }
    }
}
