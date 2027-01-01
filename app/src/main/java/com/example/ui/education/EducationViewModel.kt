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

        val folderName = EducationCatalog.findCourseById(courseId)?.packFolderName ?: courseId
        viewModelScope.launch {
            val result = CoursePackImporter.importCoursePack(
                context = getApplication(),
                courseId = folderName,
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
                val indexedPack = if (pack.courseId == courseId) pack else pack.copy(courseId = courseId)
                progressStore.saveInstalledPack(indexedPack)
                val enCount = indexedPack.lessons.count { !it.effectiveEnSubtitle.isNullOrBlank() }
                val faCount = indexedPack.lessons.count { !it.effectiveFaSubtitle.isNullOrBlank() }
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
        val folderName = EducationCatalog.findCourseById(courseId)?.packFolderName ?: courseId
        viewModelScope.launch {
            CoursePackImporter.deleteCoursePack(getApplication(), folderName)
            if (folderName != courseId) {
                CoursePackImporter.deleteCoursePack(getApplication(), courseId)
            }
            progressStore.removeInstalledPack(courseId)
        }
    }

    fun clearImportState() {
        _importState.value = CoursePackImportState.Idle
    }
}
