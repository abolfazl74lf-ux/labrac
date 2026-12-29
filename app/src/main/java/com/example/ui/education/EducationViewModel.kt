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

    fun importCoursePack(courseId: String, uri: Uri) {
        if (_importState.value is CoursePackImportState.Importing) return
        _importState.value = CoursePackImportState.Importing(courseId)

        viewModelScope.launch {
            val result = CoursePackManager.importCoursePack(
                context = getApplication(),
                courseId = courseId,
                sourceUri = uri
            )
            result.onSuccess { pack ->
                progressStore.saveInstalledPack(pack)
                val subCount = pack.lessons.count { !it.subtitleFileName.isNullOrBlank() }
                _importState.value = CoursePackImportState.Success(
                    courseId = courseId,
                    lessonCount = pack.lessons.size,
                    subtitleCount = subCount
                )
            }.onFailure { err ->
                _importState.value = CoursePackImportState.Error(
                    courseId = courseId,
                    message = err.message ?: "Failed to import this course pack."
                )
            }
        }
    }

    fun removeCoursePack(courseId: String) {
        viewModelScope.launch {
            CoursePackManager.deleteCoursePack(getApplication(), courseId)
            progressStore.removeInstalledPack(courseId)
        }
    }

    fun clearImportState() {
        _importState.value = CoursePackImportState.Idle
    }
}
