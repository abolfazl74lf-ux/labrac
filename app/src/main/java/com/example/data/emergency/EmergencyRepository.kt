package com.example.data.emergency

import android.content.Context
import com.example.R
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class EmergencyRepository(private val context: Context) {

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val adapter = moshi.adapter(EmergencyDatabase::class.java)

    private var databaseCache: EmergencyDatabase? = null

    suspend fun loadEmergencyData(): EmergencyDatabase = withContext(Dispatchers.IO) {
        databaseCache?.let { return@withContext it }

        try {
            val jsonString = context.resources.openRawResource(R.raw.emergency_data)
                .bufferedReader()
                .use { it.readText() }

            val db = adapter.fromJson(jsonString)
                ?: EmergencyDatabase(emptyList(), emptyList())

            databaseCache = db
            db
        } catch (e: Exception) {
            e.printStackTrace()
            EmergencyDatabase(emptyList(), emptyList())
        }
    }

    suspend fun getCategories(): List<EmergencyCategory> {
        return loadEmergencyData().categories
    }

    suspend fun getItemsByCategory(categoryId: String): List<EmergencyItem> {
        return loadEmergencyData().items.filter { it.categoryId == categoryId }
    }

    suspend fun searchItems(query: String): List<EmergencyItem> {
        return filterItemsByQuery(loadEmergencyData().items, query)
    }

    companion object {
        fun filterItemsByQuery(items: List<EmergencyItem>, query: String): List<EmergencyItem> {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return emptyList()
            val q = trimmed.lowercase(Locale.ROOT)
            return items.filter { item ->
                item.title.lowercase(Locale.ROOT).contains(q) ||
                    item.subtitle.lowercase(Locale.ROOT).contains(q) ||
                    item.targetArea.lowercase(Locale.ROOT).contains(q) ||
                    item.keywords.any { it.lowercase(Locale.ROOT).contains(q) } ||
                    (item.antidoteInfo?.lowercase(Locale.ROOT)?.contains(q) == true) ||
                    (item.specialWarning?.lowercase(Locale.ROOT)?.contains(q) == true) ||
                    item.doNotList.any { it.lowercase(Locale.ROOT).contains(q) } ||
                    item.forbiddenActions.any { it.lowercase(Locale.ROOT).contains(q) }
            }
        }
    }
}
