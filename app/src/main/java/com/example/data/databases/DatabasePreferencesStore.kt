package com.example.data.databases

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Local persistence for pinned (favorite) database IDs and user-added custom portal links.
 */
class DatabasePreferencesStore(
    private val prefs: SharedPreferences
) {
    private val gson = Gson()
    private val listType = object : TypeToken<List<ChemicalDatabaseItem>>() {}.type

    fun loadPinnedIds(): Set<String> =
        prefs.getStringSet(KEY_PINNED_IDS, emptySet())?.toSet() ?: emptySet()

    fun savePinnedIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_PINNED_IDS, ids.toSet()).apply()
    }

    fun loadCustomDatabases(): List<ChemicalDatabaseItem> {
        val raw = prefs.getString(KEY_CUSTOM_DATABASES, null) ?: return emptyList()
        return runCatching {
            val parsed: List<ChemicalDatabaseItem>? = gson.fromJson(raw, listType)
            parsed.orEmpty()
                .filter { it.name.isNotBlank() && isValidHttpUrl(it.mainUrl) }
                .map { it.copy(isCustom = true) }
        }.getOrDefault(emptyList())
    }

    fun saveCustomDatabases(items: List<ChemicalDatabaseItem>) {
        val json = gson.toJson(items)
        prefs.edit().putString(KEY_CUSTOM_DATABASES, json).apply()
    }

    companion object {
        const val PREFS_NAME = "reference_databases_prefs"
        private const val KEY_PINNED_IDS = "pinned_database_ids"
        private const val KEY_CUSTOM_DATABASES = "custom_databases_json"

        fun fromContext(context: Context): DatabasePreferencesStore {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return DatabasePreferencesStore(prefs)
        }
    }
}
