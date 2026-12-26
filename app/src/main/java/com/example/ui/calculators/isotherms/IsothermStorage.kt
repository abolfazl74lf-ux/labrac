package com.example.ui.calculators.isotherms

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class IsothermStorage(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val listType = object : TypeToken<List<IsothermExperiment>>() {}.type

    fun loadExperiments(): List<IsothermExperiment> {
        val raw = prefs.getString(KEY_EXPERIMENTS, null)
        if (raw.isNullOrBlank()) {
            val seeded = listOf(
                IsothermSampleDatasets.createSample(IsothermSampleKind.MB_HYDROGEL_LANGMUIR)
            )
            saveExperiments(seeded)
            return seeded
        }
        return runCatching {
            val parsed: List<IsothermExperiment> = gson.fromJson(raw, listType)
            parsed.sortedByDescending { it.updatedAtMillis }
        }.getOrElse {
            val seeded = listOf(
                IsothermSampleDatasets.createSample(IsothermSampleKind.MB_HYDROGEL_LANGMUIR)
            )
            saveExperiments(seeded)
            seeded
        }
    }

    fun saveExperiments(experiments: List<IsothermExperiment>) {
        prefs.edit().putString(KEY_EXPERIMENTS, gson.toJson(experiments)).apply()
    }

    companion object {
        private const val PREFS_NAME = "adsorption_isotherms_prefs"
        private const val KEY_EXPERIMENTS = "saved_isotherm_experiments_json"
    }
}
