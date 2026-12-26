package com.example.ui.calculators.physical.kinetics

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Local SharedPreferences + Gson store persisting saved kinetic experiment datasets.
 */
class KineticExperimentsStore(private val prefs: SharedPreferences) {
    private val gson = Gson()
    private val listType = object : TypeToken<List<KineticExperiment>>() {}.type

    fun loadAll(): List<KineticExperiment> {
        if (!prefs.contains(KEY_EXPERIMENTS)) {
            val seeded = KineticSamples.defaultStarterExperiments()
            saveAll(seeded)
            return seeded
        }
        val raw = prefs.getString(KEY_EXPERIMENTS, null) ?: return emptyList()
        return runCatching {
            val parsed: List<KineticExperiment>? = gson.fromJson(raw, listType)
            parsed ?: emptyList()
        }.getOrElse { emptyList() }
    }

    fun saveAll(experiments: List<KineticExperiment>) {
        prefs.edit()
            .putString(KEY_EXPERIMENTS, gson.toJson(experiments))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "kinetic_experiments_prefs"
        private const val KEY_EXPERIMENTS = "saved_kinetic_experiments_json"

        fun fromContext(context: Context): KineticExperimentsStore {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return KineticExperimentsStore(prefs)
        }
    }
}
