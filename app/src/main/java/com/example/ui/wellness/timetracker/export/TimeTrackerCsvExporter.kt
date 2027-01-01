package com.example.ui.wellness.timetracker.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.ui.wellness.timetracker.analytics.FocusEfficiencySummary
import com.example.ui.wellness.timetracker.analytics.ProjectForecast
import com.example.ui.wellness.timetracker.analytics.TaskTimeBreakdown
import com.example.ui.wellness.timetracker.analytics.TimeTrackerAnalytics
import com.example.ui.wellness.timetracker.analytics.WastedReasonBreakdown
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.SavedTaskEntity
import com.example.ui.wellness.timetracker.data.TimeSessionEntity
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates an Excel-ready UTF-8 CSV (with BOM `\uFEFF` so Persian/English characters open cleanly
 * in Microsoft Excel with zero extra APK bloat) and supports both SAF (`CreateDocument`) saving and
 * `FileProvider` sharing.
 */
object TimeTrackerCsvExporter {

    private const val UTF8_BOM = "\uFEFF"
    const val MIME_TYPE_CSV = "text/csv"

    fun suggestedFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date(nowMillis))
        return "LabRAC_TimeTracker_$stamp.csv"
    }

    /**
     * Pure JVM builder returning the full UTF-8-with-BOM CSV string.
     */
    fun buildCsv(
        projects: List<ResearchProjectEntity>,
        tasks: List<SavedTaskEntity>,
        sessions: List<TimeSessionEntity>,
        forecasts: List<ProjectForecast>,
        efficiency: FocusEfficiencySummary = TimeTrackerAnalytics.computeFocusEfficiency(sessions),
        taskBreakdowns: List<TaskTimeBreakdown> = TimeTrackerAnalytics.computeTaskBreakdowns(projects, tasks, sessions),
        wastedReasons: List<WastedReasonBreakdown> = TimeTrackerAnalytics.computeWastedReasonBreakdown(sessions),
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val projectMap = projects.associateBy { it.id }
        val taskMap = tasks.associateBy { it.id }

        val sb = StringBuilder(4096)
        sb.append(UTF8_BOM)

        // Section 1: Overview Summary
        sb.appendLine(row("LabRAC Research & Study Time Tracker Report"))
        sb.appendLine(row("Generated At", dateTimeFormat.format(Date(nowMillis))))
        sb.appendLine(row("Total Sessions", efficiency.sessionCount.toString()))
        sb.appendLine(row("Productive Hours", formatDecimal(efficiency.productiveHours, 2)))
        sb.appendLine(row("Wasted Hours", formatDecimal(efficiency.wastedHours, 2)))
        sb.appendLine(row("Focus Efficiency (%)", formatDecimal(efficiency.efficiencyPercent.toDouble(), 1)))
        sb.appendLine()

        // Section 2: Project Forecasts & Velocity
        sb.appendLine(row("=== PROJECT FORECASTS ==="))
        sb.appendLine(
            row(
                "Project",
                "Category",
                "Target Hours",
                "Completed Hours",
                "Remaining Hours",
                "7-Day Velocity (h/day)",
                "Deadline",
                "Estimated Completion",
                "Status",
                "Details"
            )
        )
        for (f in forecasts) {
            sb.appendLine(
                row(
                    f.projectTitle,
                    f.category,
                    formatDecimal(f.targetHours.toDouble(), 2),
                    formatDecimal(f.completedHours, 2),
                    formatDecimal(f.remainingHours, 2),
                    formatDecimal(f.velocityHoursPerDay, 2),
                    f.deadlineMillis?.let { dateFormat.format(Date(it)) } ?: "None",
                    when {
                        f.isBeyondFiveYears -> "> 5 years at current pace"
                        f.estimatedCompletionDateMillis != null -> dateFormat.format(Date(f.estimatedCompletionDateMillis))
                        else -> "N/A"
                    },
                    f.status.name,
                    f.statusMessage
                )
            )
        }
        sb.appendLine()

        // Section 3: Task Breakdown
        sb.appendLine(row("=== TASK BREAKDOWN ==="))
        sb.appendLine(
            row(
                "Project",
                "Task",
                "Sessions",
                "Productive Minutes",
                "Productive Hours",
                "Wasted Minutes",
                "Wasted Hours"
            )
        )
        for (tb in taskBreakdowns) {
            sb.appendLine(
                row(
                    tb.projectTitle,
                    tb.taskTitle,
                    tb.sessionCount.toString(),
                    formatDecimal(tb.productiveSeconds / 60.0, 1),
                    formatDecimal(tb.productiveSeconds / 3600.0, 2),
                    formatDecimal(tb.wastedSeconds / 60.0, 1),
                    formatDecimal(tb.wastedSeconds / 3600.0, 2)
                )
            )
        }
        sb.appendLine()

        // Section 4: Wasted-Time & Interruption Summary
        sb.appendLine(row("=== WASTED TIME SUMMARY ==="))
        sb.appendLine(row("Reason", "Occurrences", "Wasted Minutes", "Wasted Hours", "Share (%)"))
        if (wastedReasons.isEmpty()) {
            sb.appendLine(row("None recorded", "0", "0.0", "0.00", "0.0"))
        } else {
            for (wr in wastedReasons) {
                sb.appendLine(
                    row(
                        wr.reason,
                        wr.occurrenceCount.toString(),
                        formatDecimal(wr.wastedSeconds / 60.0, 1),
                        formatDecimal(wr.wastedSeconds / 3600.0, 2),
                        formatDecimal(wr.sharePercent.toDouble(), 1)
                    )
                )
            }
        }
        sb.appendLine()

        // Section 5: All Sessions Log
        sb.appendLine(row("=== ALL SESSIONS ==="))
        sb.appendLine(
            row(
                "Session ID",
                "Start Time",
                "End Time",
                "Project",
                "Category",
                "Task",
                "Type",
                "Timer Mode",
                "Pause / Distraction Reason",
                "Duration (sec)",
                "Duration (min)",
                "Duration (hrs)",
                "Note"
            )
        )
        for (s in sessions.sortedByDescending { it.startTimeMillis }) {
            val proj = projectMap[s.projectId]
            val task = s.taskId?.let { taskMap[it] }
            sb.appendLine(
                row(
                    s.id.toString(),
                    dateTimeFormat.format(Date(s.startTimeMillis)),
                    dateTimeFormat.format(Date(s.endTimeMillis)),
                    proj?.title ?: "Project #${s.projectId}",
                    proj?.category ?: "",
                    task?.title ?: "General / Unassigned",
                    if (s.isWastedTime) "Wasted" else "Productive",
                    s.timerMode.ifBlank { "Stopwatch" },
                    s.pauseReason.orEmpty(),
                    s.durationSeconds.toString(),
                    formatDecimal(s.durationSeconds / 60.0, 1),
                    formatDecimal(s.durationSeconds / 3600.0, 2),
                    s.note.orEmpty()
                )
            )
        }

        return sb.toString()
    }

    /**
     * Writes the UTF-8-with-BOM CSV to a user-selected Storage Access Framework (`CreateDocument`) URI.
     */
    fun writeCsvToUri(context: Context, destinationUri: Uri, csvContent: String): Boolean {
        return try {
            context.contentResolver.openOutputStream(destinationUri)?.use { stream ->
                stream.write(csvContent.toByteArray(StandardCharsets.UTF_8))
                stream.flush()
            } != null
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Saves the CSV into `cacheDir/exports/` and returns a ready-to-launch `ACTION_SEND` Intent
     * backed by `${context.packageName}.fileprovider`.
     */
    fun createShareIntent(
        context: Context,
        csvContent: String,
        fileName: String = suggestedFileName()
    ): Intent? {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val file = File(exportDir, safeName)
            file.writeText(csvContent, StandardCharsets.UTF_8)

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            Intent(Intent.ACTION_SEND).apply {
                type = MIME_TYPE_CSV
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "LabRAC Research & Study Time Report")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun row(vararg cells: String): String =
        cells.joinToString(",") { escapeCsvCell(it) }

    /**
     * RFC 4180 CSV escaping plus formula-injection mitigation for spreadsheet safety.
     */
    internal fun escapeCsvCell(raw: String): String {
        val neutralized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        val needsQuotes = neutralized.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) {
            "\"${neutralized.replace("\"", "\"\"")}\""
        } else {
            neutralized
        }
    }

    private fun formatDecimal(value: Double, decimals: Int): String =
        String.format(Locale.US, "%.${decimals}f", value)
}
