package com.example.ui.education

import android.content.Context
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Atomic local JSON persistence for watched and bookmarked Education tutorials.
 */
class EducationProgressStore(context: Context) {

    private data class ProgressPayload(
        val watchedVideoIds: List<String> = emptyList(),
        val bookmarkedVideoIds: List<String> = emptyList()
    )

    private val appContext = context.applicationContext
    private val gson = Gson()
    private val storageFile = File(appContext.filesDir, FILE_NAME)
    private val tempFile = File(appContext.filesDir, "$FILE_NAME.tmp")

    private val _state = MutableStateFlow(loadSync())
    val state: StateFlow<EducationProgressState> = _state.asStateFlow()

    private fun loadSync(): EducationProgressState {
        return runCatching {
            if (!storageFile.exists()) return EducationProgressState()
            val text = storageFile.readText(Charsets.UTF_8)
            val payload = gson.fromJson(text, ProgressPayload::class.java) ?: return EducationProgressState()
            EducationProgressState(
                watchedVideoIds = payload.watchedVideoIds.toSet(),
                bookmarkedVideoIds = payload.bookmarkedVideoIds.toSet()
            )
        }.getOrDefault(EducationProgressState())
    }

    private suspend fun persist(newState: EducationProgressState) = withContext(Dispatchers.IO) {
        runCatching {
            val payload = ProgressPayload(
                watchedVideoIds = newState.watchedVideoIds.sorted(),
                bookmarkedVideoIds = newState.bookmarkedVideoIds.sorted()
            )
            storageFile.parentFile?.mkdirs()
            tempFile.writeText(gson.toJson(payload), Charsets.UTF_8)
            if (storageFile.exists()) {
                storageFile.delete()
            }
            if (!tempFile.renameTo(storageFile)) {
                tempFile.copyTo(storageFile, overwrite = true)
                tempFile.delete()
            }
        }
    }

    suspend fun toggleWatched(videoId: String) {
        val current = _state.value
        val updated = if (videoId in current.watchedVideoIds) {
            current.copy(watchedVideoIds = current.watchedVideoIds - videoId)
        } else {
            current.copy(watchedVideoIds = current.watchedVideoIds + videoId)
        }
        _state.value = updated
        persist(updated)
    }

    suspend fun markWatched(videoId: String) {
        val current = _state.value
        if (videoId in current.watchedVideoIds) return
        val updated = current.copy(watchedVideoIds = current.watchedVideoIds + videoId)
        _state.value = updated
        persist(updated)
    }

    suspend fun toggleBookmarked(videoId: String) {
        val current = _state.value
        val updated = if (videoId in current.bookmarkedVideoIds) {
            current.copy(bookmarkedVideoIds = current.bookmarkedVideoIds - videoId)
        } else {
            current.copy(bookmarkedVideoIds = current.bookmarkedVideoIds + videoId)
        }
        _state.value = updated
        persist(updated)
    }

    companion object {
        private const val FILE_NAME = "education_progress.json"

        @Volatile
        private var instance: EducationProgressStore? = null

        fun getInstance(context: Context): EducationProgressStore {
            return instance ?: synchronized(this) {
                instance ?: EducationProgressStore(context).also { instance = it }
            }
        }
    }
}
