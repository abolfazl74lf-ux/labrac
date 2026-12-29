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
 * Each course leaves `downloadPageUrl = ""` until its encrypted `.zip` / `.labrac`
 * course pack (with English `.srt` / `.vtt` subtitles) is ready to publish.
 */
object EducationCatalog {

    val courses: List<EducationCourse> = listOf(
        EducationCourse(
            id = "excel_fundamentals",
            title = "Excel Fundamentals for Scientists",
            subtitle = "Spreadsheets, formulas, data organization & scientific charts",
            icon = Icons.Outlined.TableChart,
            // TODO: Add final encrypted course pack URL later
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "google_search",
            title = "Advanced Google Search",
            subtitle = "Search operators, academic sources & precision filtering",
            icon = Icons.Outlined.TravelExplore,
            // TODO: Add final encrypted course pack URL later
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "scopus_wos",
            title = "Scopus & Web of Science Search",
            subtitle = "Literature mining, Boolean queries & citation analysis",
            icon = Icons.Outlined.ManageSearch,
            // TODO: Add final encrypted course pack URL later
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "originpro_basics",
            title = "OriginPro Fundamentals",
            subtitle = "Publication-grade plotting, data processing & curve fitting",
            icon = Icons.Outlined.Insights,
            // TODO: Add final encrypted course pack URL later
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "mestrenova_nmr",
            title = "MestReNova for NMR Analysis",
            subtitle = "¹H/¹³C NMR processing, phasing, integration & multiplet analysis",
            icon = Icons.Outlined.GraphicEq,
            // TODO: Add final encrypted course pack URL later
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "mendeley_ref",
            title = "Mendeley Reference Manager",
            subtitle = "Citation libraries, PDF organization & manuscript bibliographies",
            icon = Icons.Outlined.MenuBook,
            // TODO: Add final encrypted course pack URL later
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "highscore_xrd",
            title = "X'Pert HighScore Plus (XRD)",
            subtitle = "Phase identification, peak search & diffraction pattern matching",
            icon = Icons.Outlined.Hexagon,
            // TODO: Add final encrypted course pack URL later
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "thesis_writing",
            title = "Thesis & Dissertation Writing",
            subtitle = "Structure, academic formatting, figures & defense preparation",
            icon = Icons.Outlined.EditNote,
            // TODO: Add final encrypted course pack URL later
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "solution_prep",
            title = "Laboratory Solution Preparation",
            subtitle = "Molarity, serial dilutions, stock solutions & volumetric accuracy",
            icon = Icons.Outlined.Science,
            // TODO: Add final encrypted course pack URL later
            downloadPageUrl = ""
        ),
        EducationCourse(
            id = "reading_papers",
            title = "How to Read Scientific Papers",
            subtitle = "Critical reading, methodology breakdown & literature note-taking",
            icon = Icons.Outlined.AutoStories,
            // TODO: Add final encrypted course pack URL later
            downloadPageUrl = ""
        )
    )

    fun findCourseById(courseId: String): EducationCourse? =
        courses.firstOrNull { it.id == courseId }
}
