package com.example.ui.calculators.physical.arrhenius

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class PersistedArrheniusDataset(
    val inputMode: ArrheniusInputMode = ArrheniusInputMode.RATE_CONSTANT,
    val tempUnit: ArrheniusTempUnit = ArrheniusTempUnit.CELSIUS,
    val rateUnit: RateConstantUnit = RateConstantUnit.PER_SECOND,
    val points: List<ArrheniusDataPoint> = ArrheniusMathEngine.defaultSampleDataset()
)

/**
 * Local persistence for the user's Arrhenius multi-point measurements and unit selections.
 */
class ArrheniusStorage(private val prefs: SharedPreferences) {
    private val gson = Gson()
    private val type = object : TypeToken<PersistedArrheniusDataset>() {}.type

    fun load(): PersistedArrheniusDataset? {
        val raw = prefs.getString(KEY_DATASET, null) ?: return null
        return runCatching {
            val parsed: PersistedArrheniusDataset? = gson.fromJson(raw, type)
            parsed?.takeIf { it.points.size >= 2 }
        }.getOrNull()
    }

    fun save(dataset: PersistedArrheniusDataset) {
        prefs.edit().putString(KEY_DATASET, gson.toJson(dataset)).apply()
    }

    companion object {
        private const val PREFS_NAME = "arrhenius_analyzer_prefs"
        private const val KEY_DATASET = "multi_point_dataset_json"

        fun fromContext(context: Context): ArrheniusStorage {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return ArrheniusStorage(prefs)
        }
    }
}
