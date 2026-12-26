package com.example.ui.calculators.physical.colligative

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson

data class PersistedColligativeState(
    val selectedTab: Int = 0,
    // Tab 1: Osmotic Pressure
    val osmoticMode: OsmoticMode = OsmoticMode.CALCULATE_PI,
    val osmoticTempUnit: ColligativeTempUnit = ColligativeTempUnit.CELSIUS,
    val soluteType: SoluteType = SoluteType.NACL,
    val customIFactorText: String = "2.0",
    val molarityText: String = "0.154",
    val osmoticTempText: String = "37.0",
    val osmoticMassConcText: String = "10.0",
    val osmoticMeasuredPiText: String = "0.0245",
    val osmoticPiUnit: ColligativePressureUnit = ColligativePressureUnit.ATM,
    // Tab 2: Freezing & Boiling
    val selectedSolventIndex: Int = 0,
    val customSolventKfText: String = "1.853",
    val customSolventTfText: String = "0.0",
    val customSolventKbText: String = "0.512",
    val customSolventTbText: String = "100.0",
    val fbMolalityText: String = "1.0",
    val fbCustomIFactorText: String = "1.0",
    val isMwSolveMode: Boolean = false,
    val soluteMassGramsText: String = "5.0",
    val solventMassGramsText: String = "100.0",
    val measuredDeltaTText: String = "0.515",
    val isFreezingForMw: Boolean = true,
    val mwIFactorText: String = "1.0",
    // Tab 3: Raoult's Law
    val raoultMode: Int = 0,
    val raoultPressureUnit: ColligativePressureUnit = ColligativePressureUnit.MMHG,
    val pureVaporPressureText: String = "23.76",
    val soluteMoleFractionText: String = "0.05",
    val pA0Text: String = "151.0",
    val pB0Text: String = "28.4",
    val xAText: String = "0.40"
)

class ColligativeStorage(private val prefs: SharedPreferences) {
    private val gson = Gson()

    fun load(): PersistedColligativeState? {
        val raw = prefs.getString(KEY_STATE, null) ?: return null
        return runCatching {
            gson.fromJson(raw, PersistedColligativeState::class.java)
        }.getOrNull()
    }

    fun save(state: PersistedColligativeState) {
        prefs.edit().putString(KEY_STATE, gson.toJson(state)).apply()
    }

    companion object {
        private const val PREFS_NAME = "colligative_properties_prefs"
        private const val KEY_STATE = "persisted_colligative_state_json"

        fun fromContext(context: Context): ColligativeStorage {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return ColligativeStorage(prefs)
        }
    }
}
