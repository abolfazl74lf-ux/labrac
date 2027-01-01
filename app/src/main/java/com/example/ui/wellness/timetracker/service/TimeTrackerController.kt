package com.example.ui.wellness.timetracker.service

import android.content.Context
import com.example.data.db.DatabaseProvider
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import com.example.ui.wellness.timetracker.data.TimeTrackerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Single synchronized controller mediating ALL timer mutations across:
 * - [TimeTrackerService]
 * - [TimeTrackerActionReceiver] (notification buttons)
 * - `TimeTrackerWidgetProvider` (home screen widget)
 * - `QuickLogActivity` (translucent overlay)
 * - `QuickLogTileService` (Quick Settings tile)
 * - `TimeTrackerViewModel` (in-app UI)
 *
 * Every action hydrates from `TimeTrackerPrefs` (atomic `SharedPreferences.commit()`) first,
 * applies a pure [TimeTrackerTransitions] transition, commits atomically back to disk, publishes
 * to [TimeTrackerStateHolder], and immediately syncs Notification, Widget, and Tile.
 */
object TimeTrackerController {
    private val LOCK = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Hydrates in-memory [TimeTrackerStateHolder] from disk without overwriting start timestamps. */
    fun hydrate(context: Context, nowWall: Long = System.currentTimeMillis()): ActiveTimerState {
        val app = context.applicationContext
        synchronized(LOCK) {
            val loaded = TimeTrackerPrefs.loadSnapshot(app, nowWall)
            return if (loaded != null && loaded.isActive) {
                val synced = loaded.withSyncedClock(nowWall)
                TimeTrackerStateHolder.update(synced)
                synced
            } else {
                val idle = ActiveTimerState(isMuted = TimeTrackerPrefs.isMuted(app))
                if (TimeTrackerStateHolder.state.value.isActive) {
                    TimeTrackerStateHolder.update(idle)
                }
                idle
            }
        }
    }

    fun startOrFocusTask(
        context: Context,
        projectId: Long,
        projectTitle: String,
        projectColorHex: String = "#7C3AED",
        taskId: Long? = null,
        taskTitle: String = projectTitle,
        mode: TimerMode = TimeTrackerPrefs.getSelectedMode(context),
        targetSeconds: Long = 0L,
        pomoFocusMinutes: Int = TimeTrackerPrefs.getPomodoroFocusMinutes(context),
        pomoBreakMinutes: Int = TimeTrackerPrefs.getPomodoroBreakMinutes(context),
        cycle: Int = 1,
        isBreak: Boolean = false,
        forceRestart: Boolean = false
    ): ActiveTimerState {
        val app = context.applicationContext
        val nowWall = System.currentTimeMillis()
        val result: TimerTransitionResult
        synchronized(LOCK) {
            val current = readCurrentLocked(app, nowWall)
            val sameTaskActive = current.isActive &&
                !current.isAwaitingTransition &&
                current.projectId == projectId &&
                current.taskId == taskId &&
                current.isPomodoroBreak == isBreak &&
                !forceRestart

            if (sameTaskActive) {
                // NEVER wipe an already-active timer when reopening or tapping the same task!
                result = when (current.status) {
                    TimerStatus.PAUSED -> TimeTrackerTransitions.resume(current, nowWall)
                    TimerStatus.DISTRACTION -> TimeTrackerTransitions.backToFocus(current, nowWall)
                    else -> TimerTransitionResult(current.withSyncedClock(nowWall), changed = false)
                }
            } else {
                val resolvedTargetSec = when (mode) {
                    TimerMode.STOPWATCH -> 0L
                    TimerMode.POMODORO -> {
                        if (targetSeconds > 0L) targetSeconds
                        else (if (isBreak) pomoBreakMinutes else pomoFocusMinutes) * 60L
                    }
                    TimerMode.COUNTDOWN -> {
                        if (targetSeconds > 0L) targetSeconds
                        else TimeTrackerPrefs.getCountdownTargetMinutes(app) * 60L
                    }
                }
                result = TimeTrackerTransitions.startFresh(
                    previous = current,
                    projectId = projectId,
                    projectTitle = projectTitle,
                    projectColorHex = projectColorHex,
                    taskId = taskId,
                    taskTitle = taskTitle,
                    mode = mode,
                    targetDurationMillis = resolvedTargetSec * 1000L,
                    pomodoroFocusMinutes = pomoFocusMinutes,
                    pomodoroBreakMinutes = pomoBreakMinutes,
                    cycle = cycle,
                    isBreak = isBreak,
                    isMuted = TimeTrackerPrefs.isMuted(app),
                    nowWall = nowWall
                )
            }
            if (result.changed) {
                commitStateLocked(app, result.nextState)
            } else {
                TimeTrackerStateHolder.update(result.nextState)
            }
        }
        dispatchSideEffects(app, result, nowWall)
        return result.nextState
    }

    fun startPomodoroBreak(context: Context): ActiveTimerState {
        val app = context.applicationContext
        val nowWall = System.currentTimeMillis()
        val current = hydrate(app, nowWall)
        val projectId = current.projectId ?: return current
        return startOrFocusTask(
            context = app,
            projectId = projectId,
            projectTitle = current.projectTitle,
            projectColorHex = current.projectColorHex,
            taskId = current.taskId,
            taskTitle = current.taskTitle,
            mode = TimerMode.POMODORO,
            targetSeconds = current.pomodoroBreakMinutes * 60L,
            pomoFocusMinutes = current.pomodoroFocusMinutes,
            pomoBreakMinutes = current.pomodoroBreakMinutes,
            cycle = current.pomodoroCycle,
            isBreak = true,
            forceRestart = true
        )
    }

    fun startNextPomodoroFocus(context: Context): ActiveTimerState {
        val app = context.applicationContext
        val nowWall = System.currentTimeMillis()
        val current = hydrate(app, nowWall)
        val projectId = current.projectId ?: return current
        val nextCycle = if (current.isPomodoroBreak) current.pomodoroCycle + 1 else current.pomodoroCycle
        return startOrFocusTask(
            context = app,
            projectId = projectId,
            projectTitle = current.projectTitle,
            projectColorHex = current.projectColorHex,
            taskId = current.taskId,
            taskTitle = current.taskTitle,
            mode = TimerMode.POMODORO,
            targetSeconds = current.pomodoroFocusMinutes * 60L,
            pomoFocusMinutes = current.pomodoroFocusMinutes,
            pomoBreakMinutes = current.pomodoroBreakMinutes,
            cycle = nextCycle,
            isBreak = false,
            forceRestart = true
        )
    }

    fun pause(
        context: Context,
        reason: String = TimeTrackerConstants.REASON_BREAK
    ): ActiveTimerState {
        val app = context.applicationContext
        val nowWall = System.currentTimeMillis()
        val result: TimerTransitionResult
        synchronized(LOCK) {
            val current = readCurrentLocked(app, nowWall)
            result = TimeTrackerTransitions.pause(current, reason, nowWall)
            if (result.changed) commitStateLocked(app, result.nextState)
        }
        dispatchSideEffects(app, result, nowWall)
        return result.nextState
    }

    fun resume(context: Context): ActiveTimerState {
        val app = context.applicationContext
        val nowWall = System.currentTimeMillis()
        val result: TimerTransitionResult
        synchronized(LOCK) {
            val current = readCurrentLocked(app, nowWall)
            result = TimeTrackerTransitions.resume(current, nowWall)
            if (result.changed) commitStateLocked(app, result.nextState)
        }
        dispatchSideEffects(app, result, nowWall)
        return result.nextState
    }

    fun logDistraction(
        context: Context,
        reason: String = TimeTrackerConstants.REASON_DISTRACTION
    ): ActiveTimerState {
        val app = context.applicationContext
        val nowWall = System.currentTimeMillis()
        val result: TimerTransitionResult
        synchronized(LOCK) {
            val current = readCurrentLocked(app, nowWall)
            result = TimeTrackerTransitions.enterDistraction(current, reason, nowWall)
            if (result.changed) commitStateLocked(app, result.nextState)
        }
        dispatchSideEffects(app, result, nowWall)
        return result.nextState
    }

    fun backToFocus(context: Context): ActiveTimerState {
        val app = context.applicationContext
        val nowWall = System.currentTimeMillis()
        val result: TimerTransitionResult
        synchronized(LOCK) {
            val current = readCurrentLocked(app, nowWall)
            result = TimeTrackerTransitions.backToFocus(current, nowWall)
            if (result.changed) commitStateLocked(app, result.nextState)
        }
        dispatchSideEffects(app, result, nowWall)
        return result.nextState
    }

    fun stop(context: Context): TimerTransitionResult {
        val app = context.applicationContext
        val nowWall = System.currentTimeMillis()
        val result: TimerTransitionResult
        synchronized(LOCK) {
            val current = readCurrentLocked(app, nowWall)
            result = TimeTrackerTransitions.stop(current, nowWall)
            commitStateLocked(app, result.nextState)
        }
        dispatchSideEffects(app, result, nowWall)
        return result
    }

    fun commitStateDirectly(context: Context, state: ActiveTimerState, nowWall: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        synchronized(LOCK) {
            commitStateLocked(app, state)
        }
        TimeTrackerNotificationHelper.showOrCancel(app, state, nowWall)
        TimeTrackerStateHolder.notifySurfaces(app)
    }

    fun persistCommitsAsync(context: Context, commits: List<PendingSessionCommit>) {
        if (commits.isEmpty()) return
        val app = context.applicationContext
        ioScope.launch {
            val repo = TimeTrackerRepository(DatabaseProvider.getDatabase(app).timeTrackerDao())
            for (c in commits) {
                repo.recordSegment(
                    projectId = c.projectId,
                    taskId = c.taskId,
                    startTimeMillis = c.startTimeMillis,
                    endTimeMillis = c.endTimeMillis,
                    durationSeconds = c.durationSeconds,
                    isWastedTime = c.isWastedTime,
                    pauseReason = c.pauseReason,
                    note = c.note,
                    timerMode = c.timerMode,
                    minSeconds = TimeTrackerTransitions.MIN_COMMIT_SECONDS
                )
            }
            TimeTrackerStateHolder.notifySurfaces(app)
        }
    }

    private fun readCurrentLocked(app: Context, nowWall: Long): ActiveTimerState {
        return TimeTrackerPrefs.loadSnapshot(app, nowWall)
            ?: ActiveTimerState(isMuted = TimeTrackerPrefs.isMuted(app))
    }

    private fun commitStateLocked(app: Context, state: ActiveTimerState) {
        TimeTrackerPrefs.saveSnapshot(app, state)
        TimeTrackerStateHolder.update(state)
    }

    private fun dispatchSideEffects(app: Context, result: TimerTransitionResult, nowWall: Long) {
        result.eventMessage?.let { TimeTrackerStateHolder.emitMessage(it) }
        persistCommitsAsync(app, result.commits)
        TimeTrackerNotificationHelper.showOrCancel(app, result.nextState, nowWall)
        TimeTrackerStateHolder.notifySurfaces(app)
    }
}
