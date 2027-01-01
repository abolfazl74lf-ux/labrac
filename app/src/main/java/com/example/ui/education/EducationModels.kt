package com.example.ui.education

import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Single playable lesson inside an imported course pack.
 */
data class LessonItem(
    val id: String,
    val order: Int,
    val title: String,
    val persianTitle: String? = null,
    val durationLabel: String = "",
    val videoFileName: String,
    /** Legacy single-track subtitle field kept for backward compatibility with existing packs/tests. */
    val subtitleFileName: String? = null,
    val subtitleEnFileName: String? = null,
    val subtitleFaFileName: String? = null,
    val isEncrypted: Boolean = false
) {
    /** Resolves the English subtitle relative path, falling back to legacy [subtitleFileName]. */
    val effectiveEnSubtitle: String?
        get() = subtitleEnFileName?.takeIf { it.isNotBlank() }
            ?: subtitleFileName?.takeIf { it.isNotBlank() && !it.lowercase().contains("_fa.") && !it.lowercase().contains(".fa.") }

    /** Resolves the Persian subtitle relative path if present. */
    val effectiveFaSubtitle: String?
        get() = subtitleFaFileName?.takeIf { it.isNotBlank() }
            ?: subtitleFileName?.takeIf { it.isNotBlank() && (it.lowercase().contains("_fa.") || it.lowercase().contains(".fa.")) }

    val hasAnySubtitle: Boolean
        get() = !effectiveEnSubtitle.isNullOrBlank() || !effectiveFaSubtitle.isNullOrBlank()
}

/**
 * Top-level course displayed in the LabRAC Education category list.
 */
data class EducationCourse(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val shortTitle: String = title,
    val languageBadge: String = "Persian Audio • EN Subtitles",
    val downloadPageUrl: String = "",
    val isSilentVideo: Boolean = false,
    val isComingSoon: Boolean = true,
    val expectedLessonCount: Int = 0,
    val packFolderName: String = id,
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
 * Persisted learner progress, preferred subtitle language, and imported offline course packs.
 */
data class EducationProgressState(
    val watchedLessonIds: Set<String> = emptySet(),
    val installedPacks: Map<String, InstalledCoursePack> = emptyMap(),
    /** One of `"en"`, `"fa"`, or `"off"`. */
    val preferredSubtitleLang: String = SUBTITLE_LANG_EN
) {
    companion object {
        const val SUBTITLE_LANG_EN = "en"
        const val SUBTITLE_LANG_FA = "fa"
        const val SUBTITLE_LANG_OFF = "off"
    }
}

/**
 * Transient import status emitted when unpacking a `.zip` / `.labrac` course pack.
 */
sealed interface CoursePackImportState {
    data object Idle : CoursePackImportState
    data class Importing(
        val courseId: String,
        val message: String = "Importing course pack...",
        val currentLesson: Int = 0,
        val totalLessons: Int = 0
    ) : CoursePackImportState
    data class Success(
        val courseId: String,
        val lessonCount: Int,
        val subtitleEnCount: Int,
        val subtitleFaCount: Int,
        val sourceZipUri: String? = null
    ) : CoursePackImportState {
        val subtitleCount: Int get() = subtitleEnCount + subtitleFaCount
    }
    data class Error(val courseId: String, val message: String) : CoursePackImportState
}
