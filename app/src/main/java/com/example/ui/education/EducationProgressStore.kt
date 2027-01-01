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
 * Atomic local JSON persistence for watched lesson progress, subtitle language preference,
 * and imported offline course packs.
 */
class EducationProgressStore(context: Context) {

    private data class ProgressPayload(
        val watchedLessonIds: List<String> = emptyList(),
        // Legacy field kept readable so previous installs don't lose completion records
        val watchedVideoIds: List<String> = emptyList(),
        val installedPacks: List<InstalledCoursePack> = emptyList(),
        val preferredSubtitleLang: String? = null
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
            val validPacks = payload.installedPacks
                .filter { pack ->
                    pack.courseId.isNotBlank() &&
                        pack.directoryPath.isNotBlank() &&
                        File(pack.directoryPath).exists()
                }
                .map { pack ->
                    val normalizedLessons = pack.lessons.map { lesson ->
                        val stem = lesson.videoFileName.substringAfterLast('/').substringBeforeLast('.')
                        val curated = CoursePackImporter.resolveCuratedTitle(pack.courseId, stem, lesson.order)
                        if (curated != null && (lesson.title.isBlank() || CoursePackImporter.isRawMahlulFallbackTitle(lesson.title))) {
                            lesson.copy(
                                title = curated.first,
                                persianTitle = lesson.persianTitle?.takeIf { it.isNotBlank() } ?: curated.second
                            )
                        } else {
                            lesson
                        }
                    }
                    pack.copy(lessons = normalizedLessons)
                }
                .associateBy { it.courseId }
            val normalizedLang = normalizeSubtitleLang(payload.preferredSubtitleLang)
            EducationProgressState(
                watchedLessonIds = (payload.watchedLessonIds + payload.watchedVideoIds).toSet(),
                installedPacks = validPacks,
                preferredSubtitleLang = normalizedLang
            )
        }.getOrDefault(EducationProgressState())
    }

    private suspend fun persist(newState: EducationProgressState) = withContext(Dispatchers.IO) {
        runCatching {
            val payload = ProgressPayload(
                watchedLessonIds = newState.watchedLessonIds.sorted(),
                watchedVideoIds = emptyList(),
                installedPacks = newState.installedPacks.values.sortedBy { it.courseId },
                preferredSubtitleLang = normalizeSubtitleLang(newState.preferredSubtitleLang)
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

    suspend fun toggleWatched(lessonId: String) {
        val current = _state.value
        val updatedIds = if (lessonId in current.watchedLessonIds) {
            current.watchedLessonIds - lessonId
        } else {
            current.watchedLessonIds + lessonId
        }
        val updated = current.copy(watchedLessonIds = updatedIds)
        _state.value = updated
        persist(updated)
    }

    suspend fun markWatched(lessonId: String) {
        val current = _state.value
        if (lessonId in current.watchedLessonIds) return
        val updated = current.copy(watchedLessonIds = current.watchedLessonIds + lessonId)
        _state.value = updated
        persist(updated)
    }

    suspend fun setPreferredSubtitleLang(lang: String) {
        val normalized = normalizeSubtitleLang(lang)
        val current = _state.value
        if (current.preferredSubtitleLang == normalized) return
        val updated = current.copy(preferredSubtitleLang = normalized)
        _state.value = updated
        persist(updated)
    }

    suspend fun saveInstalledPack(pack: InstalledCoursePack) {
        val current = _state.value
        val updated = current.copy(
            installedPacks = current.installedPacks + (pack.courseId to pack)
        )
        _state.value = updated
        persist(updated)
    }

    suspend fun removeInstalledPack(courseId: String) {
        val current = _state.value
        val pack = current.installedPacks[courseId] ?: return
        val packLessonIds = pack.lessons.map { it.id }.toSet()
        val updated = current.copy(
            watchedLessonIds = current.watchedLessonIds - packLessonIds,
            installedPacks = current.installedPacks - courseId
        )
        _state.value = updated
        persist(updated)
    }

    private fun normalizeSubtitleLang(lang: String?): String = when (lang?.lowercase()) {
        EducationProgressState.SUBTITLE_LANG_FA -> EducationProgressState.SUBTITLE_LANG_FA
        EducationProgressState.SUBTITLE_LANG_OFF -> EducationProgressState.SUBTITLE_LANG_OFF
        else -> EducationProgressState.SUBTITLE_LANG_EN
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
