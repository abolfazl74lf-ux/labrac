package com.example.ui.wellness.timetracker.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * High-level research, thesis, teaching, or lab project tracked for time and completion forecasting.
 */
@Entity(tableName = "research_projects")
data class ResearchProjectEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val category: String,
    val targetHours: Float,
    val deadlineMillis: Long? = null,
    val colorHex: String = "#1565C0",
    val createdAt: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false
)

/**
 * Reusable task template linked to a [ResearchProjectEntity].
 * Tasks marked [isPinnedForQuickAccess] appear in the Quick Settings overlay and home widget.
 */
@Entity(
    tableName = "saved_tasks",
    foreignKeys = [
        ForeignKey(
            entity = ResearchProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["projectId"]), Index(value = ["isPinnedForQuickAccess"])]
)
data class SavedTaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val projectId: Long,
    val title: String,
    val estimatedMinutes: Int? = null,
    val isPinnedForQuickAccess: Boolean = false
)

/**
 * Completed productive or wasted-time segment persisted in Room.
 * Uses [ForeignKey.SET_NULL] on [taskId] so historical sessions survive deleting a saved task template.
 */
@Entity(
    tableName = "time_sessions",
    foreignKeys = [
        ForeignKey(
            entity = ResearchProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SavedTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["taskId"]),
        Index(value = ["startTimeMillis"]),
        Index(value = ["isWastedTime"])
    ]
)
data class TimeSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val projectId: Long,
    val taskId: Long? = null,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val durationSeconds: Long,
    val isWastedTime: Boolean = false,
    val pauseReason: String? = null,
    val note: String? = null,
    val timerMode: String = TimeTrackerConstants.MODE_STOPWATCH
)

/**
 * Aggregated productive and wasted seconds per project returned by SQL aggregate queries.
 */
data class ProjectTimeTotal(
    val projectId: Long,
    val productiveSeconds: Long,
    val wastedSeconds: Long,
    val sessionCount: Int
)

/**
 * Standard categories and pause/distraction reasons used across the tracker.
 */
object TimeTrackerConstants {
    val PROJECT_CATEGORIES: List<String> = listOf(
        "Research",
        "Thesis",
        "Teaching",
        "Lab",
        "Writing",
        "Reading"
    )

    const val REASON_DISTRACTION = "Distraction"
    const val REASON_LAB_INTERRUPTION = "Lab Interruption"
    const val REASON_BREAK = "Break"
    const val REASON_MEETING = "Meeting"
    const val REASON_EQUIPMENT_WAIT = "Equipment Wait"

    val PAUSE_REASONS: List<String> = listOf(
        REASON_DISTRACTION,
        REASON_LAB_INTERRUPTION,
        REASON_BREAK,
        REASON_MEETING,
        REASON_EQUIPMENT_WAIT
    )

    const val MODE_STOPWATCH = "Stopwatch"
    const val MODE_POMODORO = "Pomodoro"
    const val MODE_COUNTDOWN = "Countdown"
    const val MODE_MANUAL = "Manual"
}
