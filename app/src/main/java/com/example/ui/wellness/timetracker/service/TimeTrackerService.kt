package com.example.ui.wellness.timetracker.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Reliable background foreground service for LabRAC's Study & Time Tracker.
 *
 * Delegates ALL state mutations to [TimeTrackerController] (single persisted source of truth in
 * [TimeTrackerPrefs] with atomic `commit()`), uses [TimeTrackerNotificationHelper] for the crisp
 * monochrome live-chronometer notification, and never overwrites active start timestamps on
 * restart or reopen.
 */
class TimeTrackerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tickJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        TimeTrackerNotificationHelper.ensureChannel(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nowWall = System.currentTimeMillis()
        when (intent?.action) {
            ACTION_START -> {
                val projectId = intent.getLongExtra(EXTRA_PROJECT_ID, -1L)
                val projectTitle = intent.getStringExtra(EXTRA_PROJECT_TITLE).orEmpty()
                val projectColor = intent.getStringExtra(EXTRA_PROJECT_COLOR).orEmpty().ifBlank { "#7C3AED" }
                val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L).takeIf { it > 0L }
                val taskTitle = intent.getStringExtra(EXTRA_TASK_TITLE).orEmpty()
                    .ifBlank { projectTitle.ifBlank { "Focus Session" } }
                val modeName = intent.getStringExtra(EXTRA_TIMER_MODE)
                val mode = TimerMode.entries.firstOrNull { it.name == modeName }
                    ?: TimeTrackerPrefs.getSelectedMode(this)
                val targetSeconds = intent.getLongExtra(EXTRA_TARGET_SECONDS, 0L)
                val pomoFocusMin = intent.getIntExtra(
                    EXTRA_POMO_FOCUS_MIN,
                    TimeTrackerPrefs.getPomodoroFocusMinutes(this)
                )
                val pomoBreakMin = intent.getIntExtra(
                    EXTRA_POMO_BREAK_MIN,
                    TimeTrackerPrefs.getPomodoroBreakMinutes(this)
                )
                if (projectId > 0L) {
                    val state = TimeTrackerController.startOrFocusTask(
                        context = this,
                        projectId = projectId,
                        projectTitle = projectTitle,
                        projectColorHex = projectColor,
                        taskId = taskId,
                        taskTitle = taskTitle,
                        mode = mode,
                        targetSeconds = targetSeconds,
                        pomoFocusMinutes = pomoFocusMin,
                        pomoBreakMinutes = pomoBreakMin
                    )
                    syncForegroundForState(state, nowWall)
                } else {
                    syncFromPersisted(nowWall)
                }
            }

            ACTION_START_BREAK -> {
                val state = TimeTrackerController.startPomodoroBreak(this)
                syncForegroundForState(state, nowWall)
            }

            ACTION_NEXT_FOCUS -> {
                val state = TimeTrackerController.startNextPomodoroFocus(this)
                syncForegroundForState(state, nowWall)
            }

            ACTION_PAUSE -> {
                val reason = intent.getStringExtra(EXTRA_PAUSE_REASON) ?: TimeTrackerConstants.REASON_BREAK
                val state = TimeTrackerController.pause(this, reason)
                tickJob?.cancel()
                syncForegroundForState(state, nowWall)
            }

            ACTION_RESUME -> {
                val state = TimeTrackerController.resume(this)
                syncForegroundForState(state, nowWall)
            }

            ACTION_LOG_DISTRACTION -> {
                val reason = intent.getStringExtra(EXTRA_PAUSE_REASON) ?: TimeTrackerConstants.REASON_DISTRACTION
                val state = TimeTrackerController.logDistraction(this, reason)
                syncForegroundForState(state, nowWall)
            }

            ACTION_STOP -> {
                TimeTrackerController.stop(this)
                tickJob?.cancel()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_STOP_SERVICE_ONLY -> {
                tickJob?.cancel()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_SYNC_FOREGROUND, null -> {
                if (!syncFromPersisted(nowWall)) {
                    return START_NOT_STICKY
                }
            }

            else -> {
                if (!syncFromPersisted(nowWall)) {
                    return START_NOT_STICKY
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        tickJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun syncFromPersisted(nowWall: Long): Boolean {
        val restored = TimeTrackerController.hydrate(this, nowWall)
        return if (restored.isActive) {
            syncForegroundForState(restored, nowWall)
            true
        } else {
            tickJob?.cancel()
            TimeTrackerNotificationHelper.showOrCancel(this, restored, nowWall)
            stopForegroundCompat()
            stopSelf()
            false
        }
    }

    private fun syncForegroundForState(state: ActiveTimerState, nowWall: Long) {
        if (!state.isActive) {
            tickJob?.cancel()
            stopForegroundCompat()
            stopSelf()
            return
        }
        promoteToForeground(state, nowWall)
        if (state.status.isRunningState && !state.isAwaitingTransition) {
            startTicker()
        } else {
            tickJob?.cancel()
        }
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            var tickCount = 0L
            while (isActive) {
                delay(1_000L)
                val nowWall = System.currentTimeMillis()
                val current = TimeTrackerStateHolder.state.value
                if (!current.status.isRunningState || current.isAwaitingTransition) break

                val updated = current.withSyncedClock(nowWall)

                // Check Pomodoro / Countdown completion using exact wall-clock elapsed millis.
                val targetMs = if (updated.targetDurationMillis > 0L) {
                    updated.targetDurationMillis
                } else {
                    updated.targetDurationSeconds * 1000L
                }
                if ((updated.status == TimerStatus.FOCUSING || updated.status == TimerStatus.POMODORO_BREAK) &&
                    (updated.mode == TimerMode.POMODORO || updated.mode == TimerMode.COUNTDOWN) &&
                    targetMs > 0L &&
                    updated.remainingMillis(nowWall) == 0L
                ) {
                    handleTargetBlockCompleted(updated, nowWall)
                    break
                }

                TimeTrackerStateHolder.update(updated)
                tickCount += 1L
                // Native notification chronometer ticks at 60fps automatically; only nudge widgets every 5s.
                if (tickCount % 5L == 0L) {
                    TimeTrackerStateHolder.notifySurfaces(this@TimeTrackerService)
                }
            }
        }
    }

    private fun handleTargetBlockCompleted(current: ActiveTimerState, nowWall: Long) {
        tickJob?.cancel()
        playGentleAlertIfUnmuted()

        val targetSeconds = (current.targetDurationMillis / 1000L)
            .takeIf { it > 0L }
            ?: current.targetDurationSeconds.coerceAtLeast(TimeTrackerTransitions.MIN_COMMIT_SECONDS)

        if (current.mode == TimerMode.POMODORO) {
            if (!current.isPomodoroBreak) {
                val projectId = current.projectId
                if (projectId != null && projectId > 0L) {
                    val startWall = current.sessionStartedAtMillis.takeIf { it > 0L }
                        ?: (nowWall - targetSeconds * 1000L)
                    TimeTrackerController.persistCommitsAsync(
                        this,
                        listOf(
                            PendingSessionCommit(
                                projectId = projectId,
                                taskId = current.taskId,
                                startTimeMillis = startWall,
                                endTimeMillis = nowWall,
                                durationSeconds = targetSeconds,
                                isWastedTime = false,
                                pauseReason = null,
                                timerMode = TimeTrackerConstants.MODE_POMODORO,
                                note = "Pomodoro Cycle ${current.pomodoroCycle}"
                            )
                        )
                    )
                }
                TimeTrackerStateHolder.emitMessage("Focus block complete! Logged ${current.pomodoroFocusMinutes}m")
                val awaiting = current.copy(
                    phase = TimerPhase.PAUSED,
                    status = TimerStatus.PAUSED,
                    segmentStartedAtMillis = 0L,
                    segmentElapsedSeconds = 0L,
                    accumulatedElapsedMillis = targetSeconds * 1000L,
                    totalProductiveSeconds = targetSeconds,
                    isAwaitingTransition = true,
                    lastUpdatedMillis = nowWall
                )
                TimeTrackerController.commitStateDirectly(this, awaiting, nowWall)
                promoteToForeground(awaiting, nowWall)
            } else {
                TimeTrackerStateHolder.emitMessage("Break complete! Ready for Cycle ${current.pomodoroCycle + 1}")
                val awaiting = current.copy(
                    phase = TimerPhase.PAUSED,
                    status = TimerStatus.PAUSED,
                    segmentStartedAtMillis = 0L,
                    segmentElapsedSeconds = 0L,
                    accumulatedElapsedMillis = targetSeconds * 1000L,
                    totalProductiveSeconds = targetSeconds,
                    isAwaitingTransition = true,
                    lastUpdatedMillis = nowWall
                )
                TimeTrackerController.commitStateDirectly(this, awaiting, nowWall)
                promoteToForeground(awaiting, nowWall)
            }
        } else if (current.mode == TimerMode.COUNTDOWN) {
            val projectId = current.projectId
            if (projectId != null && projectId > 0L) {
                val startWall = current.sessionStartedAtMillis.takeIf { it > 0L }
                    ?: (nowWall - targetSeconds * 1000L)
                TimeTrackerController.persistCommitsAsync(
                    this,
                    listOf(
                        PendingSessionCommit(
                            projectId = projectId,
                            taskId = current.taskId,
                            startTimeMillis = startWall,
                            endTimeMillis = nowWall,
                            durationSeconds = targetSeconds,
                            isWastedTime = false,
                            pauseReason = null,
                            timerMode = TimeTrackerConstants.MODE_COUNTDOWN
                        )
                    )
                )
            }
            TimeTrackerStateHolder.emitMessage("Countdown complete! Session logged")
            TimeTrackerController.commitStateDirectly(
                this,
                ActiveTimerState(isMuted = TimeTrackerPrefs.isMuted(this)),
                nowWall
            )
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun playGentleAlertIfUnmuted() {
        if (TimeTrackerPrefs.isMuted(this)) return
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(applicationContext, uri)?.play()
        } catch (_: Throwable) {
            // Safe fallback if audio service unavailable
        }
        try {
            val pattern = longArrayOf(0L, 180L, 100L, 180L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(250L)
                }
            }
        } catch (_: Throwable) {
            // Safe fallback if vibrator unavailable
        }
    }

    private fun promoteToForeground(state: ActiveTimerState, nowWall: Long) {
        val notification = TimeTrackerNotificationHelper.buildNotification(this, state, nowWall)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Throwable) {
            TimeTrackerNotificationHelper.showOrCancel(this, state, nowWall)
        }
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Throwable) {
            // Safe cleanup fallback
        }
    }

    companion object {
        const val CHANNEL_ID = TimeTrackerNotificationHelper.CHANNEL_ID
        const val NOTIFICATION_ID = TimeTrackerNotificationHelper.NOTIFICATION_ID
        const val MIN_COMMIT_SECONDS = TimeTrackerTransitions.MIN_COMMIT_SECONDS

        const val ACTION_START = "com.example.action.TIME_TRACKER_START"
        const val ACTION_START_BREAK = "com.example.action.TIME_TRACKER_START_BREAK"
        const val ACTION_NEXT_FOCUS = "com.example.action.TIME_TRACKER_NEXT_FOCUS"
        const val ACTION_PAUSE = "com.example.action.TIME_TRACKER_PAUSE"
        const val ACTION_RESUME = "com.example.action.TIME_TRACKER_RESUME"
        const val ACTION_STOP = "com.example.action.TIME_TRACKER_STOP"
        const val ACTION_LOG_DISTRACTION = "com.example.action.TIME_TRACKER_LOG_DISTRACTION"
        const val ACTION_SYNC_FOREGROUND = "com.example.action.TIME_TRACKER_SYNC_FOREGROUND"
        const val ACTION_STOP_SERVICE_ONLY = "com.example.action.TIME_TRACKER_STOP_SERVICE_ONLY"

        const val EXTRA_PROJECT_ID = "extra_project_id"
        const val EXTRA_PROJECT_TITLE = "extra_project_title"
        const val EXTRA_PROJECT_COLOR = "extra_project_color"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TASK_TITLE = "extra_task_title"
        const val EXTRA_PAUSE_REASON = "extra_pause_reason"
        const val EXTRA_TIMER_MODE = "extra_timer_mode"
        const val EXTRA_TARGET_SECONDS = "extra_target_seconds"
        const val EXTRA_POMO_FOCUS_MIN = "extra_pomo_focus_min"
        const val EXTRA_POMO_BREAK_MIN = "extra_pomo_break_min"

        fun ensureRunningForActiveState(context: Context) {
            val app = context.applicationContext
            val intent = Intent(app, TimeTrackerService::class.java).apply {
                action = ACTION_SYNC_FOREGROUND
            }
            try {
                ContextCompat.startForegroundService(app, intent)
            } catch (_: Throwable) {
                // On strict Android 12+ background restrictions, state is already atomically
                // persisted and the notification is already updated via TimeTrackerNotificationHelper.
            }
        }

        fun stopServiceOnly(context: Context) {
            val app = context.applicationContext
            try {
                app.stopService(Intent(app, TimeTrackerService::class.java))
            } catch (_: Throwable) {
                // Safe no-op
            }
        }

        fun startTask(
            context: Context,
            projectId: Long,
            projectTitle: String,
            projectColorHex: String = "#7C3AED",
            taskId: Long? = null,
            taskTitle: String = projectTitle,
            mode: TimerMode = TimeTrackerPrefs.getSelectedMode(context),
            targetSeconds: Long = 0L,
            pomoFocusMinutes: Int = TimeTrackerPrefs.getPomodoroFocusMinutes(context),
            pomoBreakMinutes: Int = TimeTrackerPrefs.getPomodoroBreakMinutes(context)
        ) {
            val app = context.applicationContext
            // Commit synchronously to the single persisted source of truth before starting service.
            val next = TimeTrackerController.startOrFocusTask(
                context = app,
                projectId = projectId,
                projectTitle = projectTitle,
                projectColorHex = projectColorHex,
                taskId = taskId,
                taskTitle = taskTitle,
                mode = mode,
                targetSeconds = targetSeconds,
                pomoFocusMinutes = pomoFocusMinutes,
                pomoBreakMinutes = pomoBreakMinutes
            )
            if (next.isActive) {
                ensureRunningForActiveState(app)
            }
        }

        fun startBreak(context: Context) {
            val app = context.applicationContext
            val next = TimeTrackerController.startPomodoroBreak(app)
            if (next.isActive) {
                ensureRunningForActiveState(app)
            }
        }

        fun startNextFocus(context: Context) {
            val app = context.applicationContext
            val next = TimeTrackerController.startNextPomodoroFocus(app)
            if (next.isActive) {
                ensureRunningForActiveState(app)
            }
        }

        fun pause(context: Context, reason: String = TimeTrackerConstants.REASON_BREAK) {
            val app = context.applicationContext
            val next = TimeTrackerController.pause(app, reason)
            if (next.isActive) {
                ensureRunningForActiveState(app)
            }
        }

        fun resume(context: Context) {
            val app = context.applicationContext
            val next = TimeTrackerController.resume(app)
            if (next.isActive) {
                ensureRunningForActiveState(app)
            }
        }

        fun logDistraction(context: Context, reason: String = TimeTrackerConstants.REASON_DISTRACTION) {
            val app = context.applicationContext
            val next = TimeTrackerController.logDistraction(app, reason)
            if (next.isActive) {
                ensureRunningForActiveState(app)
            }
        }

        fun backToFocus(context: Context) {
            val app = context.applicationContext
            val next = TimeTrackerController.backToFocus(app)
            if (next.isActive) {
                ensureRunningForActiveState(app)
            }
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            TimeTrackerController.stop(app)
            stopServiceOnly(app)
        }
    }
}
