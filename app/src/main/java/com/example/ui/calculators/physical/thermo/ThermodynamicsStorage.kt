package com.example.ui.calculators.physical.thermo

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson

data class PersistedVanTHoffRow(
    val id: Long = 0L,
    val tempText: String = "",
    val keqText: String = ""
)

data class PersistedThermoState(
    val selectedTab: Int = 0,
    val energyUnit: ThermoEnergyUnit = ThermoEnergyUnit.KJ_PER_MOL,
    val tempUnit: ThermoTempUnit = ThermoTempUnit.KELVIN,
    val deltaHText: String = "-92.2",
    val deltaSText: String = "-198.7",
    val tempText: String = "298.15",
    val keqMode: KeqDirectionMode = KeqDirectionMode.DELTA_G_TO_KEQ,
    val inputDeltaGForKeq: String = "-32.96",
    val inputKeqText: String = "5.94e5",
    val keqTempText: String = "298.15",
    val reactionQuotientText: String = "1",
    // Tab 3: Van 't Hoff (nullable for safe migration from Step 1 JSON)
    val vanTHoffMode: VanTHoffMode? = null,
    val twoPointSubMode: VanTHoffTwoPointSubMode? = null,
    val vanTHoffRefTempText: String? = null,
    val vanTHoffRows: List<PersistedVanTHoffRow>? = null,
    val twoPointDeltaHText: String? = null,
    val twoPointT1Text: String? = null,
    val twoPointK1Text: String? = null,
    val twoPointT2Text: String? = null,
    val twoPointK2Text: String? = null
)

/**
 * Local SharedPreferences + Gson persistence for Thermodynamics & Equilibrium inputs,
 * unit preferences, modes, and active tab.
 */
class ThermodynamicsStorage(private val prefs: SharedPreferences) {
    private val gson = Gson()

    fun load(): PersistedThermoState? {
        val raw = prefs.getString(KEY_STATE, null) ?: return null
        return runCatching {
            gson.fromJson(raw, PersistedThermoState::class.java)
        }.getOrNull()
    }

    fun save(state: PersistedThermoState) {
        prefs.edit().putString(KEY_STATE, gson.toJson(state)).apply()
    }

    companion object {
        private const val PREFS_NAME = "thermodynamics_equilibrium_prefs"
        private const val KEY_STATE = "persisted_thermo_state_json"

        fun fromContext(context: Context): ThermodynamicsStorage {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return ThermodynamicsStorage(prefs)
        }
    }
}
