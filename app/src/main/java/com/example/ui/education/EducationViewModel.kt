package com.example.ui.education

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel powering the 2-level LabRAC Education section (`EducationScreen` -> `CourseDetailScreen`).
 */
class EducationViewModel(application: Application) : AndroidViewModel(application) {

    private val progressStore = EducationProgressStore.getInstance(application)

    val allCourses: List<EducationCourse> = EducationCatalog.courses

    val progressState: StateFlow<EducationProgressState> = progressStore.state

    private val _importState = MutableStateFlow<CoursePackImportState>(CoursePackImportState.Idle)
    val importState: StateFlow<CoursePackImportState> = _importState.asStateFlow()

    fun getCourse(courseId: String): EducationCourse? = EducationCatalog.findCourseById(courseId)

    fun toggleLessonWatched(lessonId: String) {
        viewModelScope.launch {
            progressStore.toggleWatched(lessonId)
        }
    }

    fun markLessonWatched(lessonId: String) {
        viewModelScope.launch {
            progressStore.markWatched(lessonId)
        }
    }

    fun setPreferredSubtitleLang(lang: String) {
        viewModelScope.launch {
            progressStore.setPreferredSubtitleLang(lang)
        }
    }

    fun importCoursePack(courseId: String, uri: Uri) {
        if (_importState.value is CoursePackImportState.Importing) return
        _importState.value = CoursePackImportState.Importing(
            courseId = courseId,
            message = "Inspecting course pack..."
        )

        viewModelScope.launch {
            val result = CoursePackImporter.importCoursePack(
                context = getApplication(),
                courseId = courseId,
                sourceUri = uri,
                onProgress = { current, total, msg ->
                    _importState.value = CoursePackImportState.Importing(
                        courseId = courseId,
                        message = msg,
                        currentLesson = current,
                        totalLessons = total
                    )
                }
            )
            result.onSuccess { pack ->
                progressStore.saveInstalledPack(pack)
                val enCount = pack.lessons.count { !it.effectiveEnSubtitle.isNullOrBlank() }
                val faCount = pack.lessons.count { !it.effectiveFaSubtitle.isNullOrBlank() }
                _importState.value = CoursePackImportState.Success(
                    courseId = courseId,
                    lessonCount = pack.lessons.size,
                    subtitleEnCount = enCount,
                    subtitleFaCount = faCount,
                    sourceZipUri = uri.toString()
                )
            }.onFailure { err ->
                _importState.value = CoursePackImportState.Error(
                    courseId = courseId,
                    message = err.message ?: "Failed to import this course pack."
                )
            }
        }
    }

    suspend fun deleteSourceZip(uri: Uri): Boolean =
        CoursePackImporter.deleteSourceZip(getApplication(), uri)

    fun removeCoursePack(courseId: String) {
        viewModelScope.launch {
            CoursePackImporter.deleteCoursePack(getApplication(), courseId)
            progressStore.removeInstalledPack(courseId)
        }
    }

    fun clearImportState() {
        _importState.value = CoursePackImportState.Idle
    }
}
