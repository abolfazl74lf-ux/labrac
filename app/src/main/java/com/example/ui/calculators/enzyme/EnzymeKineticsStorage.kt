package com.example.ui.calculators.enzyme

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class EnzymeKineticsStorage(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadAssays(): List<EnzymeAssay> {
        val json = prefs.getString(KEY_ASSAYS, null)
        if (json.isNullOrBlank()) {
            val seed = listOf(EnzymeSampleDatasets.createSample(EnzymeSampleKind.HRP_TMB_MM))
            saveAssays(seed)
            return seed
        }
        return try {
            val type = object : TypeToken<List<EnzymeAssay>>() {}.type
            gson.fromJson<List<EnzymeAssay>>(json, type)?.takeIf { it.isNotEmpty() }
                ?: listOf(EnzymeSampleDatasets.createSample(EnzymeSampleKind.HRP_TMB_MM))
        } catch (_: Exception) {
            listOf(EnzymeSampleDatasets.createSample(EnzymeSampleKind.HRP_TMB_MM))
        }
    }

    fun saveAssays(assays: List<EnzymeAssay>) {
        prefs.edit().putString(KEY_ASSAYS, gson.toJson(assays)).apply()
    }

    companion object {
        private const val PREFS_NAME = "enzyme_kinetics_prefs"
        private const val KEY_ASSAYS = "saved_assays_json"
    }
}
