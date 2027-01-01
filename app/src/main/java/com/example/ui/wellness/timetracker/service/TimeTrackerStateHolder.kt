package com.example.ui.wellness.timetracker.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.appwidget.AppWidgetManager
import android.os.Build
import android.service.quicksettings.TileService
import com.example.ui.wellness.timetracker.quickaccess.QuickLogTileService
import com.example.ui.wellness.timetracker.quickaccess.TimeTrackerWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class TimerPhase {
    IDLE,
    RUNNING,
    PAUSED,
    DISTRACTION
}

/**
 * Single source of truth representing the live Research & Study Timer state.
 * Shared across [TimeTrackerService], `TimeTrackerViewModel`, `QuickLogActivity`,
 * `QuickLogTileService`, and `TimeTrackerWidgetProvider`.
 */
data class ActiveTimerState(
    val phase: TimerPhase = TimerPhase.IDLE,
    val projectId: Long? = null,
    val projectTitle: String = "",
    val projectColorHex: String = "#1565C0",
    val taskId: Long? = null,
    val taskTitle: String = "",
    val pauseReason: String? = null,
    /** Wall-clock millis when the overall session started. */
    val sessionStartedAtMillis: Long = 0L,
    /** Wall-clock millis when the current productive/wasted segment started. */
    val segmentStartedAtMillis: Long = 0L,
    /** Elapsed seconds in the currently active (productive or distraction) segment. */
    val segmentElapsedSeconds: Long = 0L,
    /** Accumulated productive seconds across segments of the current session. */
    val totalProductiveSeconds: Long = 0L,
    /** Accumulated wasted/distraction seconds across segments of the current session. */
    val totalWastedSeconds: Long = 0L,
    val lastUpdatedMillis: Long = 0L
) {
    val isActive: Boolean get() = phase != TimerPhase.IDLE
    val isRunning: Boolean get() = phase == TimerPhase.RUNNING
    val isPaused: Boolean get() = phase == TimerPhase.PAUSED
    val isWastedTime: Boolean get() = phase == TimerPhase.DISTRACTION

    /** Total elapsed productive seconds including the running productive segment. */
    val liveProductiveSeconds: Long
        get() = if (phase == TimerPhase.RUNNING) totalProductiveSeconds + segmentElapsedSeconds else totalProductiveSeconds

    /** Total elapsed distraction/wasted seconds including the running distraction segment. */
    val liveWastedSeconds: Long
        get() = if (phase == TimerPhase.DISTRACTION) totalWastedSeconds + segmentElapsedSeconds else totalWastedSeconds

    val displayElapsedSeconds: Long
        get() = when (phase) {
            TimerPhase.RUNNING -> liveProductiveSeconds
            TimerPhase.DISTRACTION -> segmentElapsedSeconds
            TimerPhase.PAUSED -> totalProductiveSeconds
            TimerPhase.IDLE -> 0L
        }
}

object TimeTrackerStateHolder {
    private val _state = MutableStateFlow(ActiveTimerState())
    val state: StateFlow<ActiveTimerState> = _state.asStateFlow()

    fun update(newState: ActiveTimerState) {
        _state.value = newState
    }

    fun reset() {
        _state.value = ActiveTimerState()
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
