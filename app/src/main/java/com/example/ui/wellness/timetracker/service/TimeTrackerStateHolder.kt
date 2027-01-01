package com.example.ui.wellness.timetracker.service

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import com.example.ui.wellness.timetracker.quickaccess.QuickLogTileService
import com.example.ui.wellness.timetracker.quickaccess.TimeTrackerWidgetProvider
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.max

/**
 * Legacy UI phase preserved for existing Compose components.
 * Derived directly from [TimerStatus] so there is only ONE state machine.
 */
enum class TimerPhase {
    IDLE,
    RUNNING,
    PAUSED,
    DISTRACTION
}

/**
 * Canonical persisted active timer status (single source of truth).
 */
enum class TimerStatus {
    IDLE,
    FOCUSING,
    PAUSED,
    DISTRACTION,
    POMODORO_BREAK;

    fun toLegacyPhase(): TimerPhase = when (this) {
        IDLE -> TimerPhase.IDLE
        FOCUSING, POMODORO_BREAK -> TimerPhase.RUNNING
        PAUSED -> TimerPhase.PAUSED
        DISTRACTION -> TimerPhase.DISTRACTION
    }

    val isRunningState: Boolean
        get() = this == FOCUSING || this == POMODORO_BREAK || this == DISTRACTION
}

enum class TimerMode(val label: String) {
    STOPWATCH("Stopwatch"),
    POMODORO("Pomodoro"),
    COUNTDOWN("Countdown")
}

data class PomodoroPreset(
    val label: String,
    val focusMinutes: Int,
    val breakMinutes: Int,
    val subtitle: String
)

val DEFAULT_POMODORO_PRESETS: List<PomodoroPreset> = listOf(
    PomodoroPreset("25 / 5", 25, 5, "Classic"),
    PomodoroPreset("50 / 10", 50, 10, "Deep Work"),
    PomodoroPreset("90 / 20", 90, 20, "Lab Block")
)

/**
 * Single source of truth representing the live Research & Study Timer state.
 * Shared across [TimeTrackerController], [TimeTrackerService], [TimeTrackerActionReceiver],
 * `TimeTrackerViewModel`, `QuickLogActivity`, `QuickLogTileService`, and `TimeTrackerWidgetProvider`.
 *
 * Canonical timestamp formula (used EVERYWHERE — UI, Quick-Log, Widget, Notification):
 * - Running: `elapsedMs = accumulatedElapsedMillis + max(0L, nowWall - segmentStartEpochMillis)`
 * - Paused:  `elapsedMs = accumulatedElapsedMillis`
 */
data class ActiveTimerState(
    val phase: TimerPhase = TimerPhase.IDLE,
    val mode: TimerMode = TimerMode.STOPWATCH,
    val projectId: Long? = null,
    val projectTitle: String = "",
    val projectColorHex: String = "#7C3AED",
    val taskId: Long? = null,
    val taskTitle: String = "",
    val pauseReason: String? = null,
    /** Wall-clock millis when the overall session started. */
    val sessionStartedAtMillis: Long = 0L,
    /** Wall-clock millis when the current running segment started (0 while paused/idle). */
    val segmentStartedAtMillis: Long = 0L,
    /** Elapsed seconds in the currently active segment (recomputed from wall-clock timestamps). */
    val segmentElapsedSeconds: Long = 0L,
    /** Accumulated productive/break whole seconds (kept synced with [accumulatedElapsedMillis]). */
    val totalProductiveSeconds: Long = 0L,
    /** Accumulated wasted/distraction whole seconds (kept synced with [accumulatedWastedMillis]). */
    val totalWastedSeconds: Long = 0L,
    /** Accumulated paused wall-clock milliseconds within the current session. */
    val accumulatedPausedMillis: Long = 0L,
    /** Wall-clock millis when the current pause began (0 if not paused). */
    val pauseStartedAtMillis: Long = 0L,
    /** Target block duration in seconds for Pomodoro (focus or break) or Countdown mode. */
    val targetDurationSeconds: Long = 0L,
    val pomodoroFocusMinutes: Int = 25,
    val pomodoroBreakMinutes: Int = 5,
    val pomodoroCycle: Int = 1,
    val isPomodoroBreak: Boolean = false,
    /** True when a Pomodoro focus or break block completed and awaits 1-tap transition. */
    val isAwaitingTransition: Boolean = false,
    val isMuted: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    // --- Canonical millisecond-precision single-source-of-truth fields ---
    val status: TimerStatus = deriveStatus(phase, isPomodoroBreak),
    /** Frozen productive/break ms prior to the current running segment (never truncated on pause!). */
    val accumulatedElapsedMillis: Long = totalProductiveSeconds * 1000L,
    /** Frozen distraction ms prior to the current running distraction segment. */
    val accumulatedWastedMillis: Long = totalWastedSeconds * 1000L,
    /** Target duration in ms for Pomodoro / Countdown modes. */
    val targetDurationMillis: Long = targetDurationSeconds * 1000L,
    /** Wall-clock millis when the current distraction segment began. */
    val distractionStartedAtMillis: Long = 0L,
    /** True when paused specifically while inside a distraction block. */
    val wasPausedFromDistraction: Boolean = false
) {
    // Clean canonical aliases matching architecture spec
    val timerMode: TimerMode get() = mode
    val projectName: String get() = projectTitle
    val taskName: String get() = taskTitle
    val distractionReason: String? get() = pauseReason
    val segmentStartEpochMillis: Long get() = segmentStartedAtMillis

    val isActive: Boolean get() = status != TimerStatus.IDLE
    val isRunning: Boolean get() = status == TimerStatus.FOCUSING || status == TimerStatus.POMODORO_BREAK
    val isPaused: Boolean get() = status == TimerStatus.PAUSED
    val isWastedTime: Boolean get() = status == TimerStatus.DISTRACTION

    /**
     * Exact live productive/break elapsed milliseconds using the canonical wall-clock formula.
     */
    fun productiveElapsedMillis(nowWall: Long = lastUpdatedMillis.takeIf { it > 0L } ?: System.currentTimeMillis()): Long {
        return when (status) {
            TimerStatus.FOCUSING, TimerStatus.POMODORO_BREAK -> {
                if (segmentStartEpochMillis > 0L) {
                    accumulatedElapsedMillis + max(0L, nowWall - segmentStartEpochMillis)
                } else {
                    accumulatedElapsedMillis + (segmentElapsedSeconds * 1000L)
                }
            }
            TimerStatus.PAUSED, TimerStatus.DISTRACTION -> accumulatedElapsedMillis
            TimerStatus.IDLE -> 0L
        }
    }

    /**
     * Exact live distraction/wasted elapsed milliseconds using the canonical wall-clock formula.
     */
    fun wastedElapsedMillis(nowWall: Long = lastUpdatedMillis.takeIf { it > 0L } ?: System.currentTimeMillis()): Long {
        return when (status) {
            TimerStatus.DISTRACTION -> {
                if (segmentStartEpochMillis > 0L) {
                    accumulatedWastedMillis + max(0L, nowWall - segmentStartEpochMillis)
                } else {
                    accumulatedWastedMillis + (segmentElapsedSeconds * 1000L)
                }
            }
            TimerStatus.PAUSED -> accumulatedWastedMillis
            TimerStatus.FOCUSING, TimerStatus.POMODORO_BREAK, TimerStatus.IDLE -> accumulatedWastedMillis
        }
    }

    /**
     * Canonical active elapsed milliseconds for whichever timer is currently active
     * (focus/break clock or distraction clock).
     */
    fun elapsedMillis(nowWall: Long = lastUpdatedMillis.takeIf { it > 0L } ?: System.currentTimeMillis()): Long {
        return when (status) {
            TimerStatus.FOCUSING, TimerStatus.POMODORO_BREAK -> productiveElapsedMillis(nowWall)
            TimerStatus.DISTRACTION -> wastedElapsedMillis(nowWall)
            TimerStatus.PAUSED -> if (wasPausedFromDistraction) accumulatedWastedMillis else accumulatedElapsedMillis
            TimerStatus.IDLE -> 0L
        }
    }

    /** Exact remaining milliseconds for Pomodoro / Countdown modes. */
    fun remainingMillis(nowWall: Long = lastUpdatedMillis.takeIf { it > 0L } ?: System.currentTimeMillis()): Long {
        val targetMs = if (targetDurationMillis > 0L) targetDurationMillis else targetDurationSeconds * 1000L
        if (targetMs <= 0L) return 0L
        return (targetMs - productiveElapsedMillis(nowWall)).coerceAtLeast(0L)
    }

    /** Total elapsed productive seconds including the running productive segment. */
    val liveProductiveSeconds: Long
        get() = if (phase == TimerPhase.RUNNING && !isPomodoroBreak) {
            (productiveElapsedMillis() / 1000L)
        } else {
            totalProductiveSeconds
        }

    /** Total elapsed break seconds during a Pomodoro break block. */
    val liveBreakSeconds: Long
        get() = if (isPomodoroBreak) (productiveElapsedMillis() / 1000L) else 0L

    /** Total elapsed distraction/wasted seconds including the running distraction segment. */
    val liveWastedSeconds: Long
        get() = if (phase == TimerPhase.DISTRACTION) (wastedElapsedMillis() / 1000L) else totalWastedSeconds

    /** Countdown remaining seconds for Pomodoro / Countdown modes. */
    val remainingSeconds: Long
        get() {
            val targetMs = if (targetDurationMillis > 0L) targetDurationMillis else targetDurationSeconds * 1000L
            if (targetMs <= 0L) return 0L
            val elapsedMs = when (status) {
                TimerStatus.FOCUSING, TimerStatus.POMODORO_BREAK -> productiveElapsedMillis()
                else -> accumulatedElapsedMillis
            }
            return ((targetMs - elapsedMs).coerceAtLeast(0L)) / 1000L
        }

    /** Primary clock seconds computed freshly at [nowWall] (safe for Widget/QuickLog/Notification). */
    fun displayElapsedSeconds(nowWall: Long): Long = when {
        status == TimerStatus.IDLE -> 0L
        status == TimerStatus.DISTRACTION -> wastedElapsedMillis(nowWall) / 1000L
        status == TimerStatus.PAUSED && wasPausedFromDistraction -> accumulatedWastedMillis / 1000L
        mode == TimerMode.POMODORO || mode == TimerMode.COUNTDOWN -> remainingMillis(nowWall) / 1000L
        else -> productiveElapsedMillis(nowWall) / 1000L
    }

    /** Primary clock seconds shown in the Hero Timer Card and legacy callers. */
    val displayElapsedSeconds: Long
        get() = when {
            phase == TimerPhase.IDLE -> 0L
            phase == TimerPhase.DISTRACTION -> wastedElapsedMillis() / 1000L
            status == TimerStatus.PAUSED && wasPausedFromDistraction -> accumulatedWastedMillis / 1000L
            mode == TimerMode.POMODORO || mode == TimerMode.COUNTDOWN -> remainingSeconds
            else -> liveProductiveSeconds
        }

    val isCountDownDisplay: Boolean
        get() = isActive && !isWastedTime && !(status == TimerStatus.PAUSED && wasPausedFromDistraction) &&
            (mode == TimerMode.POMODORO || mode == TimerMode.COUNTDOWN)

    /** Returns a copy with [segmentElapsedSeconds] synced to [nowWall] without ever resetting start timestamps. */
    fun withSyncedClock(nowWall: Long): ActiveTimerState {
        if (!status.isRunningState || segmentStartEpochMillis <= 0L) return this
        val liveSegSec = max(0L, nowWall - segmentStartEpochMillis) / 1000L
        return copy(
            segmentElapsedSeconds = liveSegSec,
            lastUpdatedMillis = nowWall
        )
    }

    companion object {
        fun deriveStatus(phase: TimerPhase, isPomodoroBreak: Boolean): TimerStatus = when (phase) {
            TimerPhase.IDLE -> TimerStatus.IDLE
            TimerPhase.RUNNING -> if (isPomodoroBreak) TimerStatus.POMODORO_BREAK else TimerStatus.FOCUSING
            TimerPhase.PAUSED -> TimerStatus.PAUSED
            TimerPhase.DISTRACTION -> TimerStatus.DISTRACTION
        }
    }
}

/**
 * Outcome of a [TimeTrackerTransitions] call describing both the next persisted state
 * and any completed segments (`>= 5_000L` ms) that should be committed to Room.
 */
data class PendingSessionCommit(
    val projectId: Long,
    val taskId: Long?,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val durationSeconds: Long,
    val isWastedTime: Boolean,
    val pauseReason: String?,
    val timerMode: String,
    val note: String? = null
)

data class TimerTransitionResult(
    val nextState: ActiveTimerState,
    val commits: List<PendingSessionCommit> = emptyList(),
    val eventMessage: String? = null,
    val changed: Boolean = true
)

/**
 * Pure, deterministic state-machine transitions for [ActiveTimerState].
 * Zero Android dependencies so every edge case (Pause/Resume/Distraction/Back to Focus/Stop/Reopen)
 * is unit-testable on the JVM.
 */
object TimeTrackerTransitions {
    const val MIN_COMMIT_MILLIS = 5_000L
    const val MIN_COMMIT_SECONDS = 5L

    fun modeLabelForDb(mode: TimerMode): String = when (mode) {
        TimerMode.STOPWATCH -> TimeTrackerConstants.MODE_STOPWATCH
        TimerMode.POMODORO -> TimeTrackerConstants.MODE_POMODORO
        TimerMode.COUNTDOWN -> TimeTrackerConstants.MODE_COUNTDOWN
    }

    fun startFresh(
        previous: ActiveTimerState,
        projectId: Long,
        projectTitle: String,
        projectColorHex: String,
        taskId: Long?,
        taskTitle: String,
        mode: TimerMode,
        targetDurationMillis: Long,
        pomodoroFocusMinutes: Int,
        pomodoroBreakMinutes: Int,
        cycle: Int,
        isBreak: Boolean,
        isMuted: Boolean,
        nowWall: Long
    ): TimerTransitionResult {
        val commits = if (previous.isActive && !previous.isPomodoroBreak && !previous.isAwaitingTransition) {
            buildCommits(previous, nowWall)
        } else emptyList()

        val discardMsg = if (previous.isActive && !previous.isPomodoroBreak && !previous.isAwaitingTransition &&
            commits.isEmpty() && (previous.productiveElapsedMillis(nowWall) > 0L || previous.wastedElapsedMillis(nowWall) > 0L)
        ) {
            "Session under 5s discarded"
        } else null

        val nextStatus = if (isBreak) TimerStatus.POMODORO_BREAK else TimerStatus.FOCUSING
        val next = ActiveTimerState(
            phase = nextStatus.toLegacyPhase(),
            status = nextStatus,
            mode = mode,
            projectId = projectId,
            projectTitle = projectTitle,
            projectColorHex = projectColorHex.ifBlank { "#7C3AED" },
            taskId = taskId,
            taskTitle = taskTitle.ifBlank { projectTitle.ifBlank { "Focus Session" } },
            pauseReason = null,
            sessionStartedAtMillis = nowWall,
            segmentStartedAtMillis = nowWall,
            segmentElapsedSeconds = 0L,
            totalProductiveSeconds = 0L,
            totalWastedSeconds = 0L,
            accumulatedElapsedMillis = 0L,
            accumulatedWastedMillis = 0L,
            accumulatedPausedMillis = 0L,
            pauseStartedAtMillis = 0L,
            targetDurationSeconds = targetDurationMillis / 1000L,
            targetDurationMillis = targetDurationMillis,
            pomodoroFocusMinutes = pomodoroFocusMinutes,
            pomodoroBreakMinutes = pomodoroBreakMinutes,
            pomodoroCycle = cycle.coerceAtLeast(1),
            isPomodoroBreak = isBreak,
            isAwaitingTransition = false,
            isMuted = isMuted,
            lastUpdatedMillis = nowWall,
            distractionStartedAtMillis = 0L,
            wasPausedFromDistraction = false
        )
        return TimerTransitionResult(nextState = next, commits = commits, eventMessage = discardMsg)
    }

    /**
     * Freezes exact elapsed milliseconds into [ActiveTimerState.accumulatedElapsedMillis] (or
     * [ActiveTimerState.accumulatedWastedMillis] when pausing inside a distraction) and clears
     * `segmentStartedAtMillis` to `0L`. NEVER resets accumulated time to `0`!
     */
    fun pause(
        current: ActiveTimerState,
        reason: String,
        nowWall: Long
    ): TimerTransitionResult {
        if (current.status != TimerStatus.FOCUSING &&
            current.status != TimerStatus.POMODORO_BREAK &&
            current.status != TimerStatus.DISTRACTION
        ) {
            return TimerTransitionResult(current, changed = false)
        }

        val fromDistraction = current.status == TimerStatus.DISTRACTION
        val newProdMs = if (!fromDistraction) current.productiveElapsedMillis(nowWall) else current.accumulatedElapsedMillis
        val newWastedMs = if (fromDistraction) current.wastedElapsedMillis(nowWall) else current.accumulatedWastedMillis

        val next = current.copy(
            phase = TimerPhase.PAUSED,
            status = TimerStatus.PAUSED,
            pauseReason = reason.ifBlank { TimeTrackerConstants.REASON_BREAK },
            segmentStartedAtMillis = 0L,
            segmentElapsedSeconds = 0L,
            accumulatedElapsedMillis = newProdMs,
            accumulatedWastedMillis = newWastedMs,
            totalProductiveSeconds = newProdMs / 1000L,
            totalWastedSeconds = newWastedMs / 1000L,
            pauseStartedAtMillis = nowWall,
            lastUpdatedMillis = nowWall,
            wasPausedFromDistraction = fromDistraction
        )
        return TimerTransitionResult(nextState = next)
    }

    /**
     * Resumes from [TimerStatus.PAUSED] (or transitions back to focus from [TimerStatus.DISTRACTION]),
     * keeping [ActiveTimerState.accumulatedElapsedMillis] untouched and setting `segmentStartedAtMillis = nowWall`.
     */
    fun resume(
        current: ActiveTimerState,
        nowWall: Long
    ): TimerTransitionResult {
        if (current.status == TimerStatus.DISTRACTION) {
            return backToFocus(current, nowWall)
        }
        if (current.status != TimerStatus.PAUSED || current.isAwaitingTransition) {
            return TimerTransitionResult(current, changed = false)
        }

        val addedPausedMs = if (current.pauseStartedAtMillis > 0L) {
            max(0L, nowWall - current.pauseStartedAtMillis)
        } else 0L

        val nextStatus = when {
            current.wasPausedFromDistraction -> TimerStatus.DISTRACTION
            current.isPomodoroBreak -> TimerStatus.POMODORO_BREAK
            else -> TimerStatus.FOCUSING
        }

        val sessionStart = if (current.sessionStartedAtMillis > 0L) current.sessionStartedAtMillis else nowWall

        val next = current.copy(
            phase = nextStatus.toLegacyPhase(),
            status = nextStatus,
            pauseReason = if (nextStatus == TimerStatus.DISTRACTION) current.pauseReason else null,
            sessionStartedAtMillis = sessionStart,
            segmentStartedAtMillis = nowWall,
            segmentElapsedSeconds = 0L,
            accumulatedPausedMillis = current.accumulatedPausedMillis + addedPausedMs,
            pauseStartedAtMillis = 0L,
            isAwaitingTransition = false,
            lastUpdatedMillis = nowWall
        )
        return TimerTransitionResult(nextState = next)
    }

    /**
     * Switches into [TimerStatus.DISTRACTION] while preserving frozen focus elapsed ms so tapping
     * `Back to Focus` continues right where the user left off without resetting to `00:00`!
     */
    fun enterDistraction(
        current: ActiveTimerState,
        reason: String,
        nowWall: Long
    ): TimerTransitionResult {
        if (!current.isActive) return TimerTransitionResult(current, changed = false)

        val resolvedReason = reason.ifBlank { TimeTrackerConstants.REASON_DISTRACTION }
        val commits = mutableListOf<PendingSessionCommit>()

        // If already in a distraction with a different reason, flush the previous distraction segment first.
        val frozenProdMs: Long
        if (current.status == TimerStatus.DISTRACTION) {
            val prevWastedMs = current.wastedElapsedMillis(nowWall)
            val projectId = current.projectId
            if (projectId != null && projectId > 0L && prevWastedMs >= MIN_COMMIT_MILLIS) {
                val startWall = current.distractionStartedAtMillis.takeIf { it > 0L }
                    ?: current.segmentStartedAtMillis.takeIf { it > 0L }
                    ?: (nowWall - prevWastedMs)
                commits.add(
                    PendingSessionCommit(
                        projectId = projectId,
                        taskId = current.taskId,
                        startTimeMillis = startWall,
                        endTimeMillis = nowWall,
                        durationSeconds = prevWastedMs / 1000L,
                        isWastedTime = true,
                        pauseReason = current.pauseReason ?: TimeTrackerConstants.REASON_DISTRACTION,
                        timerMode = modeLabelForDb(current.mode)
                    )
                )
            }
            frozenProdMs = current.accumulatedElapsedMillis
        } else {
            frozenProdMs = if (current.status == TimerStatus.FOCUSING) {
                current.productiveElapsedMillis(nowWall)
            } else {
                current.accumulatedElapsedMillis
            }
        }

        val addedPausedMs = if (current.status == TimerStatus.PAUSED && current.pauseStartedAtMillis > 0L) {
            max(0L, nowWall - current.pauseStartedAtMillis)
        } else 0L

        val next = current.copy(
            phase = TimerPhase.DISTRACTION,
            status = TimerStatus.DISTRACTION,
            pauseReason = resolvedReason,
            segmentStartedAtMillis = nowWall,
            segmentElapsedSeconds = 0L,
            accumulatedElapsedMillis = frozenProdMs,
            totalProductiveSeconds = frozenProdMs / 1000L,
            accumulatedWastedMillis = 0L,
            totalWastedSeconds = 0L,
            accumulatedPausedMillis = current.accumulatedPausedMillis + addedPausedMs,
            pauseStartedAtMillis = 0L,
            distractionStartedAtMillis = nowWall,
            wasPausedFromDistraction = false,
            isAwaitingTransition = false,
            lastUpdatedMillis = nowWall
        )
        return TimerTransitionResult(nextState = next, commits = commits)
    }

    /**
     * Leaves [TimerStatus.DISTRACTION], logs the distraction segment (if `>= 5s`),
     * and resumes the preserved focus timer at its exact frozen `accumulatedElapsedMillis`.
     */
    fun backToFocus(
        current: ActiveTimerState,
        nowWall: Long
    ): TimerTransitionResult {
        if (current.status != TimerStatus.DISTRACTION &&
            !(current.status == TimerStatus.PAUSED && current.wasPausedFromDistraction)
        ) {
            return TimerTransitionResult(current, changed = false)
        }

        val commits = mutableListOf<PendingSessionCommit>()
        val wastedMs = current.wastedElapsedMillis(nowWall)
        val projectId = current.projectId
        if (projectId != null && projectId > 0L && wastedMs >= MIN_COMMIT_MILLIS) {
            val startWall = current.distractionStartedAtMillis.takeIf { it > 0L }
                ?: current.segmentStartedAtMillis.takeIf { it > 0L }
                ?: (nowWall - wastedMs)
            commits.add(
                PendingSessionCommit(
                    projectId = projectId,
                    taskId = current.taskId,
                    startTimeMillis = startWall,
                    endTimeMillis = nowWall,
                    durationSeconds = wastedMs / 1000L,
                    isWastedTime = true,
                    pauseReason = current.pauseReason ?: TimeTrackerConstants.REASON_DISTRACTION,
                    timerMode = modeLabelForDb(current.mode)
                )
            )
        }

        val addedPausedMs = if (current.status == TimerStatus.PAUSED && current.pauseStartedAtMillis > 0L) {
            max(0L, nowWall - current.pauseStartedAtMillis)
        } else 0L

        val nextStatus = if (current.isPomodoroBreak) TimerStatus.POMODORO_BREAK else TimerStatus.FOCUSING
        val sessionStart = if (current.sessionStartedAtMillis > 0L) current.sessionStartedAtMillis else nowWall

        val next = current.copy(
            phase = nextStatus.toLegacyPhase(),
            status = nextStatus,
            pauseReason = null,
            sessionStartedAtMillis = sessionStart,
            segmentStartedAtMillis = nowWall,
            segmentElapsedSeconds = 0L,
            accumulatedWastedMillis = 0L,
            totalWastedSeconds = 0L,
            accumulatedPausedMillis = current.accumulatedPausedMillis + addedPausedMs,
            pauseStartedAtMillis = 0L,
            distractionStartedAtMillis = 0L,
            wasPausedFromDistraction = false,
            isAwaitingTransition = false,
            lastUpdatedMillis = nowWall
        )
        return TimerTransitionResult(nextState = next, commits = commits)
    }

    /**
     * Stops the active session atomically, returning any focus/distraction commits `>= 5s`
     * and resetting state to `IDLE`.
     */
    fun stop(
        current: ActiveTimerState,
        nowWall: Long
    ): TimerTransitionResult {
        if (!current.isActive) {
            return TimerTransitionResult(
                nextState = ActiveTimerState(isMuted = current.isMuted),
                changed = false
            )
        }

        val commits = if (!current.isPomodoroBreak && !current.isAwaitingTransition) {
            buildCommits(current, nowWall)
        } else emptyList()

        val discardMsg = if (!current.isPomodoroBreak && !current.isAwaitingTransition && commits.isEmpty()) {
            val hadTime = current.productiveElapsedMillis(nowWall) > 0L || current.wastedElapsedMillis(nowWall) > 0L
            if (hadTime) "Session under 5s discarded" else null
        } else null

        return TimerTransitionResult(
            nextState = ActiveTimerState(isMuted = current.isMuted),
            commits = commits,
            eventMessage = discardMsg
        )
    }

    fun buildCommits(snapshot: ActiveTimerState, endWall: Long): List<PendingSessionCommit> {
        val projectId = snapshot.projectId ?: return emptyList()
        if (projectId <= 0L) return emptyList()

        var prodMs = snapshot.productiveElapsedMillis(endWall)
        val targetMs = if (snapshot.targetDurationMillis > 0L) snapshot.targetDurationMillis else snapshot.targetDurationSeconds * 1000L
        if (targetMs > 0L && prodMs > targetMs) {
            prodMs = targetMs
        }
        val wastedMs = snapshot.wastedElapsedMillis(endWall)
        val modeStr = modeLabelForDb(snapshot.mode)

        val commits = mutableListOf<PendingSessionCommit>()
        if (prodMs >= MIN_COMMIT_MILLIS) {
            val prodStart = snapshot.sessionStartedAtMillis.takeIf { it > 0L } ?: (endWall - prodMs)
            commits.add(
                PendingSessionCommit(
                    projectId = projectId,
                    taskId = snapshot.taskId,
                    startTimeMillis = prodStart,
                    endTimeMillis = endWall,
                    durationSeconds = prodMs / 1000L,
                    isWastedTime = false,
                    pauseReason = null,
                    timerMode = modeStr
                )
            )
        }
        if (wastedMs >= MIN_COMMIT_MILLIS) {
            val wastedStart = snapshot.distractionStartedAtMillis.takeIf { it > 0L }
                ?: snapshot.segmentStartedAtMillis.takeIf { it > 0L }
                ?: (endWall - wastedMs)
            commits.add(
                PendingSessionCommit(
                    projectId = projectId,
                    taskId = snapshot.taskId,
                    startTimeMillis = wastedStart,
                    endTimeMillis = endWall,
                    durationSeconds = wastedMs / 1000L,
                    isWastedTime = true,
                    pauseReason = snapshot.pauseReason ?: TimeTrackerConstants.REASON_DISTRACTION,
                    timerMode = modeStr
                )
            )
        }
        return commits
    }
}

object TimeTrackerStateHolder {
    private val _state = MutableStateFlow(ActiveTimerState())
    val state: StateFlow<ActiveTimerState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    fun update(newState: ActiveTimerState) {
        _state.value = newState
    }

    fun reset() {
        val muted = _state.value.isMuted
        _state.value = ActiveTimerState(isMuted = muted)
    }

    fun emitMessage(message: String) {
        _events.tryEmit(message)
    }

    /**
     * Recomputes exact elapsed time from stored wall-clock timestamps whenever the user
     * unlocks the phone, resumes the app, opens Quick-Log, or recovers from process death.
     * NEVER overwrites `segmentStartEpochMillis` or `accumulatedElapsedMillis`.
     */
    fun syncFromWallClock(context: Context? = null, nowWall: Long = System.currentTimeMillis()) {
        val persisted = context?.let { TimeTrackerPrefs.loadSnapshot(it, nowWall) }
        val current = when {
            persisted != null && persisted.isActive -> persisted
            persisted == null && context != null && _state.value.isActive -> {
                // Persisted store explicitly says IDLE (e.g., stopped via widget/notification).
                reset()
                return
            }
            else -> _state.value
        }
        if (!current.isActive) return
        _state.value = current.withSyncedClock(nowWall)
    }

    fun formatElapsed(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    /**
     * Broadcasts a lightweight refresh request to active home screen widgets and
     * asks Android to re-sync the Quick Settings tile if added.
     */
    fun notifySurfaces(context: Context) {
        val appContext = context.applicationContext
        try {
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, TimeTrackerWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                val updateIntent = Intent(appContext, TimeTrackerWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appContext.sendBroadcast(updateIntent)
            }
        } catch (_: Throwable) {
            // Safe no-op if widget host is unavailable
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                TileService.requestListeningState(
                    appContext,
                    ComponentName(appContext, QuickLogTileService::class.java)
                )
            } catch (_: Throwable) {
                // Safe no-op if tile hasn't been added by user
            }
        }
    }
}
