package com.example.ui.calculators.ionic

import android.content.Context
import com.google.gson.Gson

class IonicStorage(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadSession(): IonicSession {
        val raw = prefs.getString(KEY_SESSION, null) ?: return defaultSession()
        return runCatching {
            val loaded = gson.fromJson(raw, IonicSession::class.java) ?: return defaultSession()
            loaded.copy(entries = loaded.safeEntries())
        }.getOrElse { defaultSession() }
    }

    fun saveSession(session: IonicSession) {
        prefs.edit().putString(KEY_SESSION, gson.toJson(session)).apply()
    }

    fun defaultSession(): IonicSession = IonicSession(
        activeTab = IonicTab.IONIC_STRENGTH.name,
        temperatureText = "25.0",
        tempUnit = TempUnit.CELSIUS.name,
        globalUnit = ConcUnit.M.name,
        modelMode = ActivityModelMode.AUTO.name,
        chartChargeAbs = 1,
        equationsExpanded = false,
        entries = IonicCatalog.defaultEntries()
    )

    companion object {
        private const val PREFS_NAME = "ionic_strength_conductivity_prefs"
        private const val KEY_SESSION = "ionic_session_v1"
    }
}
