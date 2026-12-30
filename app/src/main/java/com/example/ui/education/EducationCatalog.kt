package com.example.ui.education

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.TravelExplore

/**
 * Central catalog of the 10 LabRAC Education courses.
 *
 * Course packs are downloaded externally (e.g., from pCloud) as `.zip` archives and
 * imported into app-private storage — no videos are bundled in the APK.
 */
object EducationCatalog {

    /**
     * Configurable pCloud download URL for the "Excel Fundamentals for Scientists" pack.
     * Replace with the public pCloud link when publishing.
     */
    const val EXCEL_PCLOUD_URL: String = ""

    val courses: List<EducationCourse> = listOf(
        EducationCourse(
            id = "excel_fundamentals",
            title = "Excel Fundamentals for Scientists",
            shortTitle = "Excel Course",
            subtitle = "Spreadsheets, formulas, data organization & scientific charts",
            icon = Icons.Outlined.TableChart,
            languageBadge = "Silent Video • CC EN & فارسی",
            downloadPageUrl = EXCEL_PCLOUD_URL,
            isSilentVideo = true,
            isComingSoon = false,
            expectedLessonCount = 9
        ),
        EducationCourse(
            id = "google_search",
            title = "Advanced Google Search",
            subtitle = "Search operators, academic sources & precision filtering",
            icon = Icons.Outlined.TravelExplore,
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "scopus_wos",
            title = "Scopus & Web of Science Search",
            subtitle = "Literature mining, Boolean queries & citation analysis",
            icon = Icons.Outlined.ManageSearch,
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "originpro_basics",
            title = "OriginPro Fundamentals",
            subtitle = "Publication-grade plotting, data processing & curve fitting",
            icon = Icons.Outlined.Insights,
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "mestrenova_nmr",
            title = "MestReNova for NMR Analysis",
            subtitle = "¹H/¹³C NMR processing, phasing, integration & multiplet analysis",
            icon = Icons.Outlined.GraphicEq,
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "mendeley_ref",
            title = "Mendeley Reference Manager",
            subtitle = "Citation libraries, PDF organization & manuscript bibliographies",
            icon = Icons.Outlined.MenuBook,
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "highscore_xrd",
            title = "X'Pert HighScore Plus (XRD)",
            subtitle = "Phase identification, peak search & diffraction pattern matching",
            icon = Icons.Outlined.Hexagon,
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "thesis_writing",
            title = "Thesis & Dissertation Writing",
            subtitle = "Structure, academic formatting, figures & defense preparation",
            icon = Icons.Outlined.EditNote,
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "solution_prep",
            title = "Laboratory Solution Preparation",
            subtitle = "Molarity, serial dilutions, stock solutions & volumetric accuracy",
            icon = Icons.Outlined.Science,
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "reading_papers",
            title = "How to Read Scientific Papers",
            subtitle = "Critical reading, methodology breakdown & literature note-taking",
            icon = Icons.Outlined.AutoStories,
            downloadPageUrl = ""
        )
    )

    fun findCourseById(courseId: String): EducationCourse? =
        courses.firstOrNull { it.id == courseId }
}
