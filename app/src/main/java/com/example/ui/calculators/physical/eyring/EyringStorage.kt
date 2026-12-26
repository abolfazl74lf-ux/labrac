package com.example.ui.calculators.physical.eyring

import android.content.Context
import android.content.SharedPreferences
import com.example.ui.calculators.physical.arrhenius.ArrheniusInputMode
import com.example.ui.calculators.physical.arrhenius.ArrheniusTempUnit
import com.example.ui.calculators.physical.arrhenius.RateConstantUnit
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class PersistedEyringDataset(
    val tempUnit: ArrheniusTempUnit = ArrheniusTempUnit.CELSIUS,
    val inputMode: ArrheniusInputMode = ArrheniusInputMode.RATE_CONSTANT,
    val rateUnit: RateConstantUnit = RateConstantUnit.PER_SECOND,
    val kappaText: String = "1.0",
    val tRefText: String = "25.0",
    val rows: List<EyringDataRow> = EyringMathEngine.defaultSampleRows()
)

class EyringStorage(private val prefs: SharedPreferences) {
    private val gson = Gson()
    private val type = object : TypeToken<PersistedEyringDataset>() {}.type

    fun load(): PersistedEyringDataset? {
        val raw = prefs.getString(KEY_DATA, null) ?: return null
        return runCatching {
            val parsed: PersistedEyringDataset? = gson.fromJson(raw, type)
            parsed?.takeIf { it.rows.size >= 2 }
        }.getOrNull()
    }

    fun save(dataset: PersistedEyringDataset) {
        prefs.edit().putString(KEY_DATA, gson.toJson(dataset)).apply()
    }

    companion object {
        private const val PREFS_NAME = "eyring_polanyi_prefs"
        private const val KEY_DATA = "eyring_dataset_json"

        fun fromContext(context: Context): EyringStorage {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return EyringStorage(prefs)
        }
    }
}
