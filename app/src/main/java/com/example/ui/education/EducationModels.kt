package com.example.ui.education

import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Single playable lesson inside an imported course pack.
 */
data class LessonItem(
    val id: String,
    val order: Int,
    val title: String,
    val durationLabel: String = "",
    val videoFileName: String,
    val subtitleFileName: String? = null
)

/**
 * Top-level course displayed in the LabRAC Education category list.
 */
data class EducationCourse(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val languageBadge: String = "Persian Audio • EN Subtitles",
    val downloadPageUrl: String = "",
    val lessons: List<LessonItem> = emptyList()
)

/**
 * Timed subtitle cue parsed from an `.srt` or `.vtt` file.
 */
data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

/**
 * Locally extracted offline course pack metadata.
 */
data class InstalledCoursePack(
    val courseId: String,
    val directoryPath: String,
    val lessons: List<LessonItem> = emptyList(),
    val importedAtMs: Long = 0L
)

/**
 * Persisted learner progress and imported offline course packs.
 */
data class EducationProgressState(
    val watchedLessonIds: Set<String> = emptySet(),
    val installedPacks: Map<String, InstalledCoursePack> = emptyMap()
)

/**
 * Transient import status emitted when unpacking a `.zip` / `.labrac` course pack.
 */
sealed interface CoursePackImportState {
    data object Idle : CoursePackImportState
    data class Importing(val courseId: String, val message: String = "Importing course pack...") : CoursePackImportState
    data class Success(val courseId: String, val lessonCount: Int, val subtitleCount: Int) : CoursePackImportState
    data class Error(val courseId: String, val message: String) : CoursePackImportState
}
