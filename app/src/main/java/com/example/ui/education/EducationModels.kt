package com.example.ui.education

/**
 * High-level tutorial categories for the LabRAC Education hub.
 */
enum class EducationCategory(val label: String) {
    ALL("All"),
    GETTING_STARTED("Getting Started"),
    SPECTROSCOPY("Spectroscopy"),
    SOLUTIONS_MATH("Solutions & Math"),
    KINETICS_STABILITY("Kinetics & Stability"),
    LAB_TECHNIQUES("Lab Techniques")
}

/**
 * Playback source strategy for an [EducationVideo].
 */
enum class VideoSourceType {
    /** Direct `.mp4` / streaming URL played natively in-app. */
    DIRECT_MP4,
    /** YouTube / Aparat / Vimeo URL opened in an embedded WebView with external fallback. */
    WEB_EMBED,
    /** Optional bundled offline video resource name inside `res/raw/`. */
    LOCAL_RAW
}

/**
 * Immutable tutorial entry displayed in the LabRAC Education Video Tutorials Hub.
 */
data class EducationVideo(
    val id: String,
    val title: String,
    val description: String,
    val category: EducationCategory,
    val durationLabel: String,
    val level: String,
    val sourceType: VideoSourceType,
    val videoUrl: String,
    val thumbnailUrl: String? = null,
    val linkedToolId: String? = null,
    val isFeatured: Boolean = false
)

/**
 * Filter pill selection on the Education hub screen.
 */
enum class EducationFilter(val label: String, val category: EducationCategory? = null) {
    ALL("All", EducationCategory.ALL),
    BOOKMARKED("Bookmarked", null),
    GETTING_STARTED("Getting Started", EducationCategory.GETTING_STARTED),
    SPECTROSCOPY("Spectroscopy", EducationCategory.SPECTROSCOPY),
    SOLUTIONS_MATH("Solutions & Math", EducationCategory.SOLUTIONS_MATH),
    KINETICS_STABILITY("Kinetics & Stability", EducationCategory.KINETICS_STABILITY),
    LAB_TECHNIQUES("Lab Techniques", EducationCategory.LAB_TECHNIQUES)
}

/**
 * Persisted learner progress snapshot.
 */
data class EducationProgressState(
    val watchedVideoIds: Set<String> = emptySet(),
    val bookmarkedVideoIds: Set<String> = emptySet()
)
