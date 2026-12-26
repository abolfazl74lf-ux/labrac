package com.example.ui.calculators.calorimetry

import android.content.Context
import com.google.gson.Gson

class CalorimetryStorage(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadSession(): CalorimetrySession {
        val raw = prefs.getString(KEY_SESSION, null) ?: return defaultSession()
        return runCatching {
            gson.fromJson(raw, CalorimetrySession::class.java) ?: defaultSession()
        }.getOrElse { defaultSession() }
    }

    fun saveSession(session: CalorimetrySession) {
        prefs.edit().putString(KEY_SESSION, gson.toJson(session)).apply()
    }

    private fun defaultSession(): CalorimetrySession =
        CalorimetrySession(
            curveMixingTimeText = CalorimetrySamples.SAMPLE_MIXING_TIME,
            curveRows = emptyList()
        )

    companion object {
        private const val PREFS_NAME = "calorimetry_reaction_heat_prefs"
        private const val KEY_SESSION = "calorimetry_session_v1"
    }
}
