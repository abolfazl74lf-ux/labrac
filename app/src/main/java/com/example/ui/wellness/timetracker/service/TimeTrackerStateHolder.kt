package com.example.ui.wellness.timetracker.service

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import com.example.ui.wellness.timetracker.quickaccess.QuickLogTileService
import com.example.ui.wellness.timetracker.quickaccess.TimeTrackerWidgetProvider
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class TimerPhase {
    IDLE,
    RUNNING,
    PAUSED,
    DISTRACTION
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
 * Shared across [TimeTrackerService], `TimeTrackerViewModel`, `QuickLogActivity`,
 * `QuickLogTileService`, and `TimeTrackerWidgetProvider`.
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
    /** Wall-clock millis when the current productive/wasted/break segment started. */
    val segmentStartedAtMillis: Long = 0L,
    /** Elapsed seconds in the currently active segment (always recomputed from wall-clock timestamps). */
    val segmentElapsedSeconds: Long = 0L,
    /** Accumulated productive seconds across paused segments of the current session. */
    val totalProductiveSeconds: Long = 0L,
    /** Accumulated wasted/distraction seconds across paused segments of the current session. */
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
    val lastUpdatedMillis: Long = 0L
) {
    val isActive: Boolean get() = phase != TimerPhase.IDLE
    val isRunning: Boolean get() = phase == TimerPhase.RUNNING
    val isPaused: Boolean get() = phase == TimerPhase.PAUSED
    val isWastedTime: Boolean get() = phase == TimerPhase.DISTRACTION

    /** Total elapsed productive seconds including the running productive segment. */
    val liveProductiveSeconds: Long
        get() = if (phase == TimerPhase.RUNNING && !isPomodoroBreak) {
            totalProductiveSeconds + segmentElapsedSeconds
        } else {
            totalProductiveSeconds
        }

    /** Total elapsed break seconds during a Pomodoro break block. */
    val liveBreakSeconds: Long
        get() = if (isPomodoroBreak) totalProductiveSeconds + segmentElapsedSeconds else 0L

    /** Total elapsed distraction/wasted seconds including the running distraction segment. */
    val liveWastedSeconds: Long
        get() = if (phase == TimerPhase.DISTRACTION) totalWastedSeconds + segmentElapsedSeconds else totalWastedSeconds

    /** Countdown remaining seconds for Pomodoro / Countdown modes. */
    val remainingSeconds: Long
        get() {
            if (targetDurationSeconds <= 0L) return 0L
            val elapsed = if (isPomodoroBreak) {
                totalProductiveSeconds + if (phase == TimerPhase.RUNNING) segmentElapsedSeconds else 0L
            } else {
                liveProductiveSeconds
            }
            return (targetDurationSeconds - elapsed).coerceAtLeast(0L)
        }

    /** Primary clock seconds shown in the Hero Timer Card and notifications. */
    val displayElapsedSeconds: Long
        get() = when {
            phase == TimerPhase.IDLE -> 0L
            phase == TimerPhase.DISTRACTION -> segmentElapsedSeconds
            mode == TimerMode.POMODORO || mode == TimerMode.COUNTDOWN -> remainingSeconds
            else -> liveProductiveSeconds
        }

    val isCountDownDisplay: Boolean
        get() = isActive && !isWastedTime && (mode == TimerMode.POMODORO || mode == TimerMode.COUNTDOWN)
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
     * unlocks the phone, resumes the app, or recovers from process death.
     */
    fun syncFromWallClock(context: Context? = null, nowWall: Long = System.currentTimeMillis()) {
        val current = if (!_state.value.isActive && context != null) {
            TimeTrackerPrefs.loadSnapshot(context, nowWall) ?: return
        } else {
            _state.value
        }
        if (!current.isActive) return
        if (current.phase == TimerPhase.RUNNING || current.phase == TimerPhase.DISTRACTION) {
            val segStart = current.segmentStartedAtMillis
            if (segStart > 0L) {
                val exactSegSeconds = ((nowWall - segStart) / 1000L).coerceAtLeast(0L)
                _state.value = current.copy(
                    segmentElapsedSeconds = exactSegSeconds,
                    lastUpdatedMillis = nowWall
                )
            }
        } else if (context != null && !_state.value.isActive) {
            _state.value = current
        }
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
