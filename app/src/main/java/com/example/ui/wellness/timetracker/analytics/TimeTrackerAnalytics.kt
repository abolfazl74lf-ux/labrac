package com.example.ui.wellness.timetracker.analytics

import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.SavedTaskEntity
import com.example.ui.wellness.timetracker.data.TimeSessionEntity
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Pure Kotlin analytics & forecasting models/engine for the Research & Study Time Tracker.
 * Kept free of Android framework dependencies so every calculation is directly JVM unit-testable.
 */
data class FocusEfficiencySummary(
    val productiveSeconds: Long,
    val wastedSeconds: Long,
    val efficiencyPercent: Float,
    val sessionCount: Int,
    val wastedSessionCount: Int
) {
    val totalSeconds: Long get() = productiveSeconds + wastedSeconds
    val productiveHours: Double get() = productiveSeconds / 3600.0
    val wastedHours: Double get() = wastedSeconds / 3600.0
    val hasData: Boolean get() = totalSeconds > 0L
}

data class DailyProductivityBucket(
    val dayStartMillis: Long,
    val dayLabel: String,
    val productiveSeconds: Long,
    val wastedSeconds: Long
) {
    val productiveHours: Float get() = (productiveSeconds / 3600f)
    val wastedHours: Float get() = (wastedSeconds / 3600f)
}

data class ProjectDistributionItem(
    val projectId: Long,
    val projectTitle: String,
    val category: String,
    val colorHex: String,
    val productiveSeconds: Long,
    val wastedSeconds: Long,
    val sharePercent: Float
) {
    val productiveHours: Double get() = productiveSeconds / 3600.0
    val wastedHours: Double get() = wastedSeconds / 3600.0
}

data class WastedReasonBreakdown(
    val reason: String,
    val wastedSeconds: Long,
    val occurrenceCount: Int,
    val sharePercent: Float
)

data class TaskTimeBreakdown(
    val projectId: Long,
    val projectTitle: String,
    val taskId: Long?,
    val taskTitle: String,
    val productiveSeconds: Long,
    val wastedSeconds: Long,
    val sessionCount: Int
)

enum class ForecastStatus {
    COMPLETED,
    ON_TRACK,
    BEHIND,
    NO_DEADLINE,
    INSUFFICIENT_DATA
}

data class ProjectForecast(
    val projectId: Long,
    val projectTitle: String,
    val category: String,
    val colorHex: String,
    val targetHours: Float,
    val completedHours: Double,
    val remainingHours: Double,
    val deadlineMillis: Long?,
    /** Average productive hours/day across the last 7 days (project-specific if logged, else overall). */
    val velocityHoursPerDay: Double,
    val usesProjectVelocity: Boolean,
    val estimatedCompletionDateMillis: Long?,
    val daysBehind: Int,
    val extraMinutesPerDayNeeded: Int,
    val status: ForecastStatus,
    val statusMessage: String
)

object TimeTrackerAnalytics {

    private const val MS_PER_DAY = 86_400_000L

    /**
     * Computes Focus Efficiency % = productive / (productive + wasted) * 100.
     */
    fun computeFocusEfficiency(sessions: List<TimeSessionEntity>): FocusEfficiencySummary {
        var productive = 0L
        var wasted = 0L
        var wastedCount = 0
        for (session in sessions) {
            val dur = session.durationSeconds.coerceAtLeast(0L)
            if (session.isWastedTime) {
                wasted += dur
                wastedCount++
            } else {
                productive += dur
            }
        }
        val total = productive + wasted
        val pct = if (total > 0L) ((productive.toDouble() / total.toDouble()) * 100.0).toFloat() else 0f
        return FocusEfficiencySummary(
            productiveSeconds = productive,
            wastedSeconds = wasted,
            efficiencyPercent = pct.coerceIn(0f, 100f),
            sessionCount = sessions.size,
            wastedSessionCount = wastedCount
        )
    }

    /**
     * Buckets sessions into [days] consecutive daily entries ending on [nowMillis].
     */
    fun computeDailyBuckets(
        sessions: List<TimeSessionEntity>,
        days: Int = 7,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DailyProductivityBucket> {
        val safeDays = days.coerceAtLeast(1)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -(safeDays - 1))
        }
        val buckets = ArrayList<DailyProductivityBucket>(safeDays)
        val dayLabels = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

        for (i in 0 until safeDays) {
            val dayStart = cal.timeInMillis
            val dayLabel = dayLabels[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
            cal.add(Calendar.DAY_OF_YEAR, 1)
            val dayEnd = cal.timeInMillis

            var prod = 0L
            var wasted = 0L
            for (s in sessions) {
                if (s.startTimeMillis >= dayStart && s.startTimeMillis < dayEnd) {
                    if (s.isWastedTime) wasted += s.durationSeconds.coerceAtLeast(0L)
                    else prod += s.durationSeconds.coerceAtLeast(0L)
                }
            }
            buckets.add(
                DailyProductivityBucket(
                    dayStartMillis = dayStart,
                    dayLabel = dayLabel,
                    productiveSeconds = prod,
                    wastedSeconds = wasted
                )
            )
        }
        return buckets
    }

    /**
     * Calculates productive time share per project for pie/bar distribution charts.
     */
    fun computeProjectDistribution(
        projects: List<ResearchProjectEntity>,
        sessions: List<TimeSessionEntity>
    ): List<ProjectDistributionItem> {
        val byProject = sessions.groupBy { it.projectId }
        val totalProductive = sessions
            .filterNot { it.isWastedTime }
            .sumOf { it.durationSeconds.coerceAtLeast(0L) }

        return projects.mapNotNull { project ->
            val pSessions = byProject[project.id].orEmpty()
            val prod = pSessions.filterNot { it.isWastedTime }.sumOf { it.durationSeconds.coerceAtLeast(0L) }
            val wasted = pSessions.filter { it.isWastedTime }.sumOf { it.durationSeconds.coerceAtLeast(0L) }
            if (prod == 0L && wasted == 0L) return@mapNotNull null
            val share = if (totalProductive > 0L) {
                ((prod.toDouble() / totalProductive.toDouble()) * 100.0).toFloat()
            } else 0f
            ProjectDistributionItem(
                projectId = project.id,
                projectTitle = project.title,
                category = project.category,
                colorHex = project.colorHex,
                productiveSeconds = prod,
                wastedSeconds = wasted,
                sharePercent = share.coerceIn(0f, 100f)
            )
        }.sortedByDescending { it.productiveSeconds }
    }

    /**
     * Aggregates wasted-time sessions grouped by interruption/pause reason.
     */
    fun computeWastedReasonBreakdown(sessions: List<TimeSessionEntity>): List<WastedReasonBreakdown> {
        val wastedSessions = sessions.filter { it.isWastedTime }
        val totalWasted = wastedSessions.sumOf { it.durationSeconds.coerceAtLeast(0L) }
        if (wastedSessions.isEmpty()) return emptyList()

        return wastedSessions
            .groupBy { it.pauseReason?.takeIf { r -> r.isNotBlank() } ?: "Unspecified" }
            .map { (reason, list) ->
                val secs = list.sumOf { it.durationSeconds.coerceAtLeast(0L) }
                val share = if (totalWasted > 0L) {
                    ((secs.toDouble() / totalWasted.toDouble()) * 100.0).toFloat()
                } else 0f
                WastedReasonBreakdown(
                    reason = reason,
                    wastedSeconds = secs,
                    occurrenceCount = list.size,
                    sharePercent = share.coerceIn(0f, 100f)
                )
            }
            .sortedByDescending { it.wastedSeconds }
    }

    /**
     * Aggregates productive and wasted time per task (used in CSV export and task stats).
     */
    fun computeTaskBreakdowns(
        projects: List<ResearchProjectEntity>,
        tasks: List<SavedTaskEntity>,
        sessions: List<TimeSessionEntity>
    ): List<TaskTimeBreakdown> {
        val projectMap = projects.associateBy { it.id }
        val taskMap = tasks.associateBy { it.id }

        return sessions
            .groupBy { it.projectId to it.taskId }
            .map { (key, list) ->
                val (projectId, taskId) = key
                val prod = list.filterNot { it.isWastedTime }.sumOf { it.durationSeconds.coerceAtLeast(0L) }
                val wasted = list.filter { it.isWastedTime }.sumOf { it.durationSeconds.coerceAtLeast(0L) }
                TaskTimeBreakdown(
                    projectId = projectId,
                    projectTitle = projectMap[projectId]?.title ?: "Project #$projectId",
                    taskId = taskId,
                    taskTitle = taskId?.let { taskMap[it]?.title } ?: "General / Unassigned",
                    productiveSeconds = prod,
                    wastedSeconds = wasted,
                    sessionCount = list.size
                )
            }
            .sortedWith(compareByDescending<TaskTimeBreakdown> { it.productiveSeconds }.thenBy { it.projectTitle })
    }

    /**
     * Predicts completion date and schedule health for every project using the user's
     * rolling 7-day average productive hours/day velocity.
     *
     * Prefers project-specific 7-day velocity when logged; otherwise falls back to the user's
     * overall 7-day productive velocity so newly started projects still show meaningful guidance.
     */
    fun computeProjectForecasts(
        projects: List<ResearchProjectEntity>,
        allSessions: List<TimeSessionEntity>,
        last7DaysSessions: List<TimeSessionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ProjectForecast> {
        val overall7DayProductiveHours = last7DaysSessions
            .filterNot { it.isWastedTime }
            .sumOf { it.durationSeconds.coerceAtLeast(0L) } / 3600.0
        val overallVelocityPerDay = overall7DayProductiveHours / 7.0

        val allByProject = allSessions.groupBy { it.projectId }
        val weekByProject = last7DaysSessions.groupBy { it.projectId }

        return projects.map { project ->
            val completedHours = allByProject[project.id].orEmpty()
                .filterNot { it.isWastedTime }
                .sumOf { it.durationSeconds.coerceAtLeast(0L) } / 3600.0
            val target = project.targetHours.coerceAtLeast(0f)
            val remainingHours = (target.toDouble() - completedHours).coerceAtLeast(0.0)

            val project7DayHours = weekByProject[project.id].orEmpty()
                .filterNot { it.isWastedTime }
                .sumOf { it.durationSeconds.coerceAtLeast(0L) } / 3600.0
            val projectVelocity = project7DayHours / 7.0

            val usesProjectVelocity = projectVelocity > 0.0
            val effectiveVelocity = if (usesProjectVelocity) projectVelocity else overallVelocityPerDay

            val estimatedCompletionMillis = if (remainingHours <= 0.0) {
                nowMillis
            } else if (effectiveVelocity > 0.0) {
                val daysNeeded = remainingHours / effectiveVelocity
                nowMillis + (daysNeeded * MS_PER_DAY).toLong()
            } else {
                null
            }

            if (remainingHours <= 0.0 && target > 0f) {
                return@map ProjectForecast(
                    projectId = project.id,
                    projectTitle = project.title,
                    category = project.category,
                    colorHex = project.colorHex,
                    targetHours = target,
                    completedHours = completedHours,
                    remainingHours = 0.0,
                    deadlineMillis = project.deadlineMillis,
                    velocityHoursPerDay = effectiveVelocity,
                    usesProjectVelocity = usesProjectVelocity,
                    estimatedCompletionDateMillis = nowMillis,
                    daysBehind = 0,
                    extraMinutesPerDayNeeded = 0,
                    status = ForecastStatus.COMPLETED,
                    statusMessage = "Completed (${formatHours(completedHours)}h / ${formatHours(target.toDouble())}h)"
                )
            }

            val deadline = project.deadlineMillis
            if (deadline == null) {
                val msg = if (effectiveVelocity > 0.0) {
                    "No deadline set • Pace ${formatHours(effectiveVelocity)}h/day"
                } else {
                    "No deadline set • Log sessions to calculate velocity"
                }
                return@map ProjectForecast(
                    projectId = project.id,
                    projectTitle = project.title,
                    category = project.category,
                    colorHex = project.colorHex,
                    targetHours = target,
                    completedHours = completedHours,
                    remainingHours = remainingHours,
                    deadlineMillis = null,
                    velocityHoursPerDay = effectiveVelocity,
                    usesProjectVelocity = usesProjectVelocity,
                    estimatedCompletionDateMillis = estimatedCompletionMillis,
                    daysBehind = 0,
                    extraMinutesPerDayNeeded = 0,
                    status = if (effectiveVelocity > 0.0) ForecastStatus.NO_DEADLINE else ForecastStatus.INSUFFICIENT_DATA,
                    statusMessage = msg
                )
            }

            val daysUntilDeadline = ((deadline - nowMillis).toDouble() / MS_PER_DAY)
            if (effectiveVelocity <= 0.0) {
                val requiredPerDayMinutes = if (daysUntilDeadline > 0.0) {
                    ceil((remainingHours / daysUntilDeadline) * 60.0).toInt()
                } else {
                    ceil(remainingHours * 60.0).toInt()
                }
                val overdueDays = if (daysUntilDeadline < 0.0) ceil(-daysUntilDeadline).toInt() else 0
                return@map ProjectForecast(
                    projectId = project.id,
                    projectTitle = project.title,
                    category = project.category,
                    colorHex = project.colorHex,
                    targetHours = target,
                    completedHours = completedHours,
                    remainingHours = remainingHours,
                    deadlineMillis = deadline,
                    velocityHoursPerDay = 0.0,
                    usesProjectVelocity = false,
                    estimatedCompletionDateMillis = null,
                    daysBehind = overdueDays,
                    extraMinutesPerDayNeeded = requiredPerDayMinutes,
                    status = ForecastStatus.INSUFFICIENT_DATA,
                    statusMessage = if (overdueDays > 0) {
                        "Overdue by $overdueDays day${if (overdueDays == 1) "" else "s"} — need ${formatMinutes(requiredPerDayMinutes)} total"
                    } else {
                        "Need ~${formatMinutes(requiredPerDayMinutes)}/day to hit deadline"
                    }
                )
            }

            if (daysUntilDeadline <= 0.0) {
                val overdueDays = ceil(-daysUntilDeadline).toInt().coerceAtLeast(1)
                val extraDaysToFinish = ceil(remainingHours / effectiveVelocity).toInt()
                val totalBehind = overdueDays + extraDaysToFinish
                val catchUpMinutes = ceil(remainingHours * 60.0).toInt()
                return@map ProjectForecast(
                    projectId = project.id,
                    projectTitle = project.title,
                    category = project.category,
                    colorHex = project.colorHex,
                    targetHours = target,
                    completedHours = completedHours,
                    remainingHours = remainingHours,
                    deadlineMillis = deadline,
                    velocityHoursPerDay = effectiveVelocity,
                    usesProjectVelocity = usesProjectVelocity,
                    estimatedCompletionDateMillis = estimatedCompletionMillis,
                    daysBehind = totalBehind,
                    extraMinutesPerDayNeeded = catchUpMinutes,
                    status = ForecastStatus.BEHIND,
                    statusMessage = "Behind by $totalBehind day${if (totalBehind == 1) "" else "s"} — ${formatHours(remainingHours)}h remaining"
                )
            }

            val projectedDaysNeeded = remainingHours / effectiveVelocity
            val requiredHoursPerDay = remainingHours / daysUntilDeadline
            val deltaDays = projectedDaysNeeded - daysUntilDeadline

            if (deltaDays <= 0.01) {
                ProjectForecast(
                    projectId = project.id,
                    projectTitle = project.title,
                    category = project.category,
                    colorHex = project.colorHex,
                    targetHours = target,
                    completedHours = completedHours,
                    remainingHours = remainingHours,
                    deadlineMillis = deadline,
                    velocityHoursPerDay = effectiveVelocity,
                    usesProjectVelocity = usesProjectVelocity,
                    estimatedCompletionDateMillis = estimatedCompletionMillis,
                    daysBehind = 0,
                    extraMinutesPerDayNeeded = 0,
                    status = ForecastStatus.ON_TRACK,
                    statusMessage = "On Track"
                )
            } else {
                val daysBehind = ceil(deltaDays).toInt().coerceAtLeast(1)
                val extraMinutesPerDay = ((requiredHoursPerDay - effectiveVelocity) * 60.0)
                    .roundToInt()
                    .coerceAtLeast(1)
                ProjectForecast(
                    projectId = project.id,
                    projectTitle = project.title,
                    category = project.category,
                    colorHex = project.colorHex,
                    targetHours = target,
                    completedHours = completedHours,
                    remainingHours = remainingHours,
                    deadlineMillis = deadline,
                    velocityHoursPerDay = effectiveVelocity,
                    usesProjectVelocity = usesProjectVelocity,
                    estimatedCompletionDateMillis = estimatedCompletionMillis,
                    daysBehind = daysBehind,
                    extraMinutesPerDayNeeded = extraMinutesPerDay,
                    status = ForecastStatus.BEHIND,
                    statusMessage = "Behind by $daysBehind day${if (daysBehind == 1) "" else "s"} — need +${extraMinutesPerDay}m/day"
                )
            }
        }
    }

    private fun formatHours(hours: Double): String =
        String.format(Locale.US, "%.1f", hours)

    private fun formatMinutes(minutes: Int): String =
        if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
}
