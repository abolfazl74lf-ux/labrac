package com.example.ui.wellness.timetracker.service

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight SharedPreferences persistence for exact timestamp-based background timing,
 * daily focus goal, mute state, and selected timer mode / Pomodoro / Countdown presets.
 */
object TimeTrackerPrefs {
    private const val PREFS_NAME = "labrac_time_tracker_prefs"

    // User preferences
    private const val KEY_DAILY_GOAL_MINUTES = "daily_goal_minutes"
    private const val KEY_SOUND_MUTED = "sound_muted"
    private const val KEY_SELECTED_MODE = "selected_mode"
    private const val KEY_POMODORO_FOCUS_MIN = "pomodoro_focus_min"
    private const val KEY_POMODORO_BREAK_MIN = "pomodoro_break_min"
    private const val KEY_COUNTDOWN_TARGET_MIN = "countdown_target_min"

    // Active timer snapshot (rehydrated cleanly across screen-off / process restart)
    private const val KEY_SNAP_ACTIVE = "snap_active"
    private const val KEY_SNAP_PHASE = "snap_phase"
    private const val KEY_SNAP_MODE = "snap_mode"
    private const val KEY_SNAP_PROJECT_ID = "snap_project_id"
    private const val KEY_SNAP_PROJECT_TITLE = "snap_project_title"
    private const val KEY_SNAP_PROJECT_COLOR = "snap_project_color"
    private const val KEY_SNAP_TASK_ID = "snap_task_id"
    private const val KEY_SNAP_TASK_TITLE = "snap_task_title"
    private const val KEY_SNAP_PAUSE_REASON = "snap_pause_reason"
    private const val KEY_SNAP_SESSION_START_MS = "snap_session_start_ms"
    private const val KEY_SNAP_SEGMENT_START_MS = "snap_segment_start_ms"
    private const val KEY_SNAP_ACCUM_PAUSED_MS = "snap_accum_paused_ms"
    private const val KEY_SNAP_PAUSE_STARTED_MS = "snap_pause_started_ms"
    private const val KEY_SNAP_ACCUM_PROD_SEC = "snap_accum_prod_sec"
    private const val KEY_SNAP_ACCUM_WASTED_SEC = "snap_accum_wasted_sec"
    private const val KEY_SNAP_TARGET_SEC = "snap_target_sec"
    private const val KEY_SNAP_POMO_FOCUS_MIN = "snap_pomo_focus_min"
    private const val KEY_SNAP_POMO_BREAK_MIN = "snap_pomo_break_min"
    private const val KEY_SNAP_POMO_CYCLE = "snap_pomo_cycle"
    private const val KEY_SNAP_IS_POMO_BREAK = "snap_is_pomo_break"
    private const val KEY_SNAP_AWAITING_TRANSITION = "snap_awaiting_transition"

    const val DEFAULT_DAILY_GOAL_MINUTES = 240 // 4h 00m
    const val MIN_DAILY_GOAL_MINUTES = 60      // 1h
    const val MAX_DAILY_GOAL_MINUTES = 720     // 12h

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDailyGoalMinutes(context: Context): Int =
        prefs(context).getInt(KEY_DAILY_GOAL_MINUTES, DEFAULT_DAILY_GOAL_MINUTES)
            .coerceIn(MIN_DAILY_GOAL_MINUTES, MAX_DAILY_GOAL_MINUTES)

    fun setDailyGoalMinutes(context: Context, minutes: Int) {
        prefs(context).edit()
            .putInt(KEY_DAILY_GOAL_MINUTES, minutes.coerceIn(MIN_DAILY_GOAL_MINUTES, MAX_DAILY_GOAL_MINUTES))
            .apply()
    }

    fun isMuted(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SOUND_MUTED, false)

    fun setMuted(context: Context, muted: Boolean) {
        prefs(context).edit().putBoolean(KEY_SOUND_MUTED, muted).apply()
    }

    fun getSelectedMode(context: Context): TimerMode {
        val raw = prefs(context).getString(KEY_SELECTED_MODE, TimerMode.STOPWATCH.name)
        return TimerMode.entries.firstOrNull { it.name == raw } ?: TimerMode.STOPWATCH
    }

    fun setSelectedMode(context: Context, mode: TimerMode) {
        prefs(context).edit().putString(KEY_SELECTED_MODE, mode.name).apply()
    }

    fun getPomodoroFocusMinutes(context: Context): Int =
        prefs(context).getInt(KEY_POMODORO_FOCUS_MIN, 25).coerceIn(1, 180)

    fun getPomodoroBreakMinutes(context: Context): Int =
        prefs(context).getInt(KEY_POMODORO_BREAK_MIN, 5).coerceIn(1, 60)

    fun setPomodoroPreset(context: Context, focusMinutes: Int, breakMinutes: Int) {
        prefs(context).edit()
            .putInt(KEY_POMODORO_FOCUS_MIN, focusMinutes.coerceIn(1, 180))
            .putInt(KEY_POMODORO_BREAK_MIN, breakMinutes.coerceIn(1, 60))
            .apply()
    }

    fun getCountdownTargetMinutes(context: Context): Int =
        prefs(context).getInt(KEY_COUNTDOWN_TARGET_MIN, 45).coerceIn(1, 480)

    fun setCountdownTargetMinutes(context: Context, minutes: Int) {
        prefs(context).edit()
            .putInt(KEY_COUNTDOWN_TARGET_MIN, minutes.coerceIn(1, 480))
            .apply()
    }

    fun saveSnapshot(context: Context, state: ActiveTimerState) {
        val ed = prefs(context).edit()
        if (!state.isActive) {
            ed.putBoolean(KEY_SNAP_ACTIVE, false).apply()
            return
        }
        ed.putBoolean(KEY_SNAP_ACTIVE, true)
            .putString(KEY_SNAP_PHASE, state.phase.name)
            .putString(KEY_SNAP_MODE, state.mode.name)
            .putLong(KEY_SNAP_PROJECT_ID, state.projectId ?: -1L)
            .putString(KEY_SNAP_PROJECT_TITLE, state.projectTitle)
            .putString(KEY_SNAP_PROJECT_COLOR, state.projectColorHex)
            .putLong(KEY_SNAP_TASK_ID, state.taskId ?: -1L)
            .putString(KEY_SNAP_TASK_TITLE, state.taskTitle)
            .putString(KEY_SNAP_PAUSE_REASON, state.pauseReason)
            .putLong(KEY_SNAP_SESSION_START_MS, state.sessionStartedAtMillis)
            .putLong(KEY_SNAP_SEGMENT_START_MS, state.segmentStartedAtMillis)
            .putLong(KEY_SNAP_ACCUM_PAUSED_MS, state.accumulatedPausedMillis)
            .putLong(KEY_SNAP_PAUSE_STARTED_MS, state.pauseStartedAtMillis)
            .putLong(KEY_SNAP_ACCUM_PROD_SEC, state.totalProductiveSeconds)
            .putLong(KEY_SNAP_ACCUM_WASTED_SEC, state.totalWastedSeconds)
            .putLong(KEY_SNAP_TARGET_SEC, state.targetDurationSeconds)
            .putInt(KEY_SNAP_POMO_FOCUS_MIN, state.pomodoroFocusMinutes)
            .putInt(KEY_SNAP_POMO_BREAK_MIN, state.pomodoroBreakMinutes)
            .putInt(KEY_SNAP_POMO_CYCLE, state.pomodoroCycle)
            .putBoolean(KEY_SNAP_IS_POMO_BREAK, state.isPomodoroBreak)
            .putBoolean(KEY_SNAP_AWAITING_TRANSITION, state.isAwaitingTransition)
            .apply()
    }

    fun clearSnapshot(context: Context) {
        prefs(context).edit().putBoolean(KEY_SNAP_ACTIVE, false).apply()
    }

    fun loadSnapshot(context: Context, nowWall: Long = System.currentTimeMillis()): ActiveTimerState? {
        val p = prefs(context)
        if (!p.getBoolean(KEY_SNAP_ACTIVE, false)) return null

        val phase = TimerPhase.entries.firstOrNull { it.name == p.getString(KEY_SNAP_PHASE, TimerPhase.IDLE.name) }
            ?: return null
        if (phase == TimerPhase.IDLE) return null

        val mode = TimerMode.entries.firstOrNull { it.name == p.getString(KEY_SNAP_MODE, TimerMode.STOPWATCH.name) }
            ?: TimerMode.STOPWATCH
        val projectId = p.getLong(KEY_SNAP_PROJECT_ID, -1L).takeIf { it > 0L }
        val taskId = p.getLong(KEY_SNAP_TASK_ID, -1L).takeIf { it > 0L }
        val segStart = p.getLong(KEY_SNAP_SEGMENT_START_MS, nowWall)
        val liveSegSec = if (phase == TimerPhase.RUNNING || phase == TimerPhase.DISTRACTION) {
            ((nowWall - segStart) / 1000L).coerceAtLeast(0L)
        } else 0L

        return ActiveTimerState(
            phase = phase,
            mode = mode,
            projectId = projectId,
            projectTitle = p.getString(KEY_SNAP_PROJECT_TITLE, "").orEmpty(),
            projectColorHex = p.getString(KEY_SNAP_PROJECT_COLOR, "#7C3AED").orEmpty(),
            taskId = taskId,
            taskTitle = p.getString(KEY_SNAP_TASK_TITLE, "").orEmpty(),
            pauseReason = p.getString(KEY_SNAP_PAUSE_REASON, null),
            sessionStartedAtMillis = p.getLong(KEY_SNAP_SESSION_START_MS, segStart),
            segmentStartedAtMillis = segStart,
            segmentElapsedSeconds = liveSegSec,
            totalProductiveSeconds = p.getLong(KEY_SNAP_ACCUM_PROD_SEC, 0L),
            totalWastedSeconds = p.getLong(KEY_SNAP_ACCUM_WASTED_SEC, 0L),
            accumulatedPausedMillis = p.getLong(KEY_SNAP_ACCUM_PAUSED_MS, 0L),
            pauseStartedAtMillis = p.getLong(KEY_SNAP_PAUSE_STARTED_MS, 0L),
            targetDurationSeconds = p.getLong(KEY_SNAP_TARGET_SEC, 0L),
            pomodoroFocusMinutes = p.getInt(KEY_SNAP_POMO_FOCUS_MIN, 25),
            pomodoroBreakMinutes = p.getInt(KEY_SNAP_POMO_BREAK_MIN, 5),
            pomodoroCycle = p.getInt(KEY_SNAP_POMO_CYCLE, 1).coerceAtLeast(1),
            isPomodoroBreak = p.getBoolean(KEY_SNAP_IS_POMO_BREAK, false),
            isAwaitingTransition = p.getBoolean(KEY_SNAP_AWAITING_TRANSITION, false),
            isMuted = isMuted(context),
            lastUpdatedMillis = nowWall
        )
    }
}
