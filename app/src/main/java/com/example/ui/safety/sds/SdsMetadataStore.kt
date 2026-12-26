package com.example.ui.safety.sds

import android.content.Context
import org.json.JSONObject

data class SdsStoredMetadata(
    val fileName: String,
    val displayTitle: String,
    val casNumber: String? = null,
    val signalWord: String? = null,
    val originalFileName: String = fileName,
    val isParsed: Boolean = false,
    val isManuallyRenamed: Boolean = false
)

class SdsMetadataStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val lock = Any()

    fun getAll(): Map<String, SdsStoredMetadata> = synchronized(lock) {
        val raw = prefs.getString(KEY_ENTRIES_JSON, null) ?: return emptyMap()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        val result = LinkedHashMap<String, SdsStoredMetadata>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val obj = root.optJSONObject(key) ?: continue
            result[key] = SdsStoredMetadata(
                fileName = key,
                displayTitle = obj.optString("displayTitle").ifBlank {
                    FileNameUtils.sanitizeFallbackTitle(key)
                },
                casNumber = obj.optString("casNumber").takeIf { it.isNotBlank() },
                signalWord = obj.optString("signalWord").takeIf { it.isNotBlank() },
                originalFileName = obj.optString("originalFileName").ifBlank { key },
                isParsed = obj.optBoolean("isParsed", false),
                isManuallyRenamed = obj.optBoolean("isManuallyRenamed", false)
            )
        }
        result
    }

    fun get(fileName: String): SdsStoredMetadata? = getAll()[fileName]

    fun put(entry: SdsStoredMetadata) = synchronized(lock) {
        val root = loadRootLocked()
        root.put(entry.fileName, entry.toJson())
        saveRootLocked(root)
    }

    fun remove(fileName: String) = synchronized(lock) {
        val root = loadRootLocked()
        if (root.has(fileName)) {
            root.remove(fileName)
            saveRootLocked(root)
        }
    }

    fun rename(
        oldFileName: String,
        newFileName: String,
        newDisplayTitle: String,
        fallbackCas: String?,
        fallbackSignalWord: String?,
        fallbackOriginalFileName: String
    ) = synchronized(lock) {
        val root = loadRootLocked()
        val existing = root.optJSONObject(oldFileName)
        val updated = SdsStoredMetadata(
            fileName = newFileName,
            displayTitle = newDisplayTitle,
            casNumber = existing?.optString("casNumber")?.takeIf { it.isNotBlank() } ?: fallbackCas,
            signalWord = existing?.optString("signalWord")?.takeIf { it.isNotBlank() } ?: fallbackSignalWord,
            originalFileName = existing?.optString("originalFileName")?.takeIf { it.isNotBlank() }
                ?: fallbackOriginalFileName,
            isParsed = true,
            isManuallyRenamed = true
        )
        root.remove(oldFileName)
        root.put(newFileName, updated.toJson())
        saveRootLocked(root)
    }

    private fun loadRootLocked(): JSONObject {
        val raw = prefs.getString(KEY_ENTRIES_JSON, null) ?: return JSONObject()
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
    }

    private fun saveRootLocked(root: JSONObject) {
        prefs.edit().putString(KEY_ENTRIES_JSON, root.toString()).apply()
    }

    private fun SdsStoredMetadata.toJson(): JSONObject = JSONObject().apply {
        put("displayTitle", displayTitle)
        put("casNumber", casNumber ?: "")
        put("signalWord", signalWord ?: "")
        put("originalFileName", originalFileName)
        put("isParsed", isParsed)
        put("isManuallyRenamed", isManuallyRenamed)
    }

    companion object {
        private const val PREFS_NAME = "offline_sds_metadata_prefs"
        private const val KEY_ENTRIES_JSON = "entries_json"
    }
}
