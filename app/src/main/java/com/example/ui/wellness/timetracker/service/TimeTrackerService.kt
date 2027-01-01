package com.example.ui.wellness.timetracker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.DatabaseProvider
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import com.example.ui.wellness.timetracker.data.TimeTrackerRepository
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
 * Uses wall-clock timestamps (`System.currentTimeMillis() - segmentStartedAtMillis`) persisted
 * in [TimeTrackerPrefs] so elapsed and remaining time stay 100% accurate across screen-off,
 * app switching, Doze, and process restarts. Supports Stopwatch, Pomodoro, and Countdown modes.
 */
class TimeTrackerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: TimeTrackerRepository
    private var tickJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        repository = TimeTrackerRepository(DatabaseProvider.getDatabase(applicationContext).timeTrackerDao())
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val projectId = intent.getLongExtra(EXTRA_PROJECT_ID, -1L)
                val projectTitle = intent.getStringExtra(EXTRA_PROJECT_TITLE).orEmpty()
                val projectColor = intent.getStringExtra(EXTRA_PROJECT_COLOR).orEmpty().ifBlank { "#7C3AED" }
                val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L).takeIf { it > 0L }
                val taskTitle = intent.getStringExtra(EXTRA_TASK_TITLE).orEmpty().ifBlank { projectTitle.ifBlank { "Focus Session" } }
                val modeName = intent.getStringExtra(EXTRA_TIMER_MODE)
                val mode = TimerMode.entries.firstOrNull { it.name == modeName } ?: TimeTrackerPrefs.getSelectedMode(this)
                val targetSeconds = intent.getLongExtra(EXTRA_TARGET_SECONDS, 0L)
                val pomoFocusMin = intent.getIntExtra(EXTRA_POMO_FOCUS_MIN, TimeTrackerPrefs.getPomodoroFocusMinutes(this))
                val pomoBreakMin = intent.getIntExtra(EXTRA_POMO_BREAK_MIN, TimeTrackerPrefs.getPomodoroBreakMinutes(this))
                if (projectId > 0L) {
                    handleStart(
                        projectId = projectId,
                        projectTitle = projectTitle,
                        projectColor = projectColor,
                        taskId = taskId,
                        taskTitle = taskTitle,
                        mode = mode,
                        targetSeconds = targetSeconds,
                        pomoFocusMinutes = pomoFocusMin,
                        pomoBreakMinutes = pomoBreakMin,
                        cycle = 1,
                        isBreak = false
                    )
                }
            }

            ACTION_START_BREAK -> handleStartPomodoroBreak()
            ACTION_NEXT_FOCUS -> handleNextPomodoroFocus()

            ACTION_PAUSE -> handlePause(
                reason = intent.getStringExtra(EXTRA_PAUSE_REASON) ?: TimeTrackerConstants.REASON_BREAK
            )

            ACTION_RESUME -> handleResume()

            ACTION_LOG_DISTRACTION -> handleLogDistraction(
                reason = intent.getStringExtra(EXTRA_PAUSE_REASON) ?: TimeTrackerConstants.REASON_DISTRACTION
            )

            ACTION_STOP -> {
                handleStop()
                return START_NOT_STICKY
            }

            else -> {
                // Rehydrate persisted wall-clock timer if restarted by Android.
                val restored = TimeTrackerPrefs.loadSnapshot(this)
                if (restored != null && restored.isActive) {
                    TimeTrackerStateHolder.update(restored)
                    promoteToForeground(restored)
                    if (restored.isRunning || restored.isWastedTime) startTicker()
                } else {
                    stopSelf()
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

    private fun handleStart(
        projectId: Long,
        projectTitle: String,
        projectColor: String,
        taskId: Long?,
        taskTitle: String,
        mode: TimerMode,
        targetSeconds: Long,
        pomoFocusMinutes: Int,
        pomoBreakMinutes: Int,
        cycle: Int,
        isBreak: Boolean
    ) {
        val current = TimeTrackerStateHolder.state.value
        val nowWall = System.currentTimeMillis()

        // Commit any previous focus/distraction session (not break or already-completed transition).
        if (current.isActive && !current.isPomodoroBreak && !current.isAwaitingTransition) {
            commitAccumulatedAsync(current, nowWall, emitDiscardIfShort = true)
        }

        val resolvedTargetSec = when (mode) {
            TimerMode.STOPWATCH -> 0L
            TimerMode.POMODORO -> {
                if (targetSeconds > 0L) targetSeconds
                else (if (isBreak) pomoBreakMinutes else pomoFocusMinutes) * 60L
            }
            TimerMode.COUNTDOWN -> {
                if (targetSeconds > 0L) targetSeconds
                else TimeTrackerPrefs.getCountdownTargetMinutes(this) * 60L
            }
        }

        val next = ActiveTimerState(
            phase = TimerPhase.RUNNING,
            mode = mode,
            projectId = projectId,
            projectTitle = projectTitle,
            projectColorHex = projectColor,
            taskId = taskId,
            taskTitle = taskTitle,
            pauseReason = null,
            sessionStartedAtMillis = nowWall,
            segmentStartedAtMillis = nowWall,
            segmentElapsedSeconds = 0L,
            totalProductiveSeconds = 0L,
            totalWastedSeconds = 0L,
            accumulatedPausedMillis = 0L,
            pauseStartedAtMillis = 0L,
            targetDurationSeconds = resolvedTargetSec,
            pomodoroFocusMinutes = pomoFocusMinutes,
            pomodoroBreakMinutes = pomoBreakMinutes,
            pomodoroCycle = cycle,
            isPomodoroBreak = isBreak,
            isAwaitingTransition = false,
            isMuted = TimeTrackerPrefs.isMuted(this),
            lastUpdatedMillis = nowWall
        )
        persistAndPublish(next)
        promoteToForeground(next)
        startTicker()
        TimeTrackerStateHolder.notifySurfaces(this)
    }

    private fun handleStartPomodoroBreak() {
        val current = TimeTrackerStateHolder.state.value
        val projectId = current.projectId ?: return
        handleStart(
            projectId = projectId,
            projectTitle = current.projectTitle,
            projectColor = current.projectColorHex,
            taskId = current.taskId,
            taskTitle = current.taskTitle,
            mode = TimerMode.POMODORO,
            targetSeconds = current.pomodoroBreakMinutes * 60L,
            pomoFocusMinutes = current.pomodoroFocusMinutes,
            pomoBreakMinutes = current.pomodoroBreakMinutes,
            cycle = current.pomodoroCycle,
            isBreak = true
        )
    }

    private fun handleNextPomodoroFocus() {
        val current = TimeTrackerStateHolder.state.value
        val projectId = current.projectId ?: return
        val nextCycle = if (current.isPomodoroBreak) current.pomodoroCycle + 1 else current.pomodoroCycle
        handleStart(
            projectId = projectId,
            projectTitle = current.projectTitle,
            projectColor = current.projectColorHex,
            taskId = current.taskId,
            taskTitle = current.taskTitle,
            mode = TimerMode.POMODORO,
            targetSeconds = current.pomodoroFocusMinutes * 60L,
            pomoFocusMinutes = current.pomodoroFocusMinutes,
            pomoBreakMinutes = current.pomodoroBreakMinutes,
            cycle = nextCycle,
            isBreak = false
        )
    }

    private fun handlePause(reason: String) {
        val current = TimeTrackerStateHolder.state.value
        if (current.phase != TimerPhase.RUNNING && current.phase != TimerPhase.DISTRACTION) return

        val nowWall = System.currentTimeMillis()
        val segSeconds = computeWallSegmentSeconds(current, nowWall)

        // Keep session open in memory & SharedPreferences on Pause — no fragmented DB rows.
        val newProductiveTotal = if (current.phase == TimerPhase.RUNNING) {
            current.totalProductiveSeconds + segSeconds
        } else current.totalProductiveSeconds

        val newWastedTotal = if (current.phase == TimerPhase.DISTRACTION) {
            current.totalWastedSeconds + segSeconds
        } else current.totalWastedSeconds

        tickJob?.cancel()

        val next = current.copy(
            phase = TimerPhase.PAUSED,
            pauseReason = reason,
            segmentElapsedSeconds = 0L,
            totalProductiveSeconds = newProductiveTotal,
            totalWastedSeconds = newWastedTotal,
            pauseStartedAtMillis = nowWall,
            lastUpdatedMillis = nowWall
        )
        persistAndPublish(next)
        promoteToForeground(next)
        TimeTrackerStateHolder.notifySurfaces(this)
    }

    private fun handleResume() {
        val current = TimeTrackerStateHolder.state.value
        if (current.phase != TimerPhase.PAUSED && current.phase != TimerPhase.DISTRACTION) return

        val nowWall = System.currentTimeMillis()

        val wastedToFlush = current.totalWastedSeconds + if (current.phase == TimerPhase.DISTRACTION) {
            computeWallSegmentSeconds(current, nowWall)
        } else 0L

        if ((current.phase == TimerPhase.DISTRACTION || wastedToFlush > 0L) && wastedToFlush >= MIN_COMMIT_SECONDS) {
            val projectId = current.projectId
            if (projectId != null && projectId > 0L) {
                val startWall = current.segmentStartedAtMillis.takeIf { it > 0L } ?: (nowWall - wastedToFlush * 1000L)
                val taskId = current.taskId
                val reason = current.pauseReason ?: TimeTrackerConstants.REASON_DISTRACTION
                val modeStr = modeLabelForDb(current.mode)
                serviceScope.launch {
                    repository.recordSegment(
                        projectId = projectId,
                        taskId = taskId,
                        startTimeMillis = startWall,
                        endTimeMillis = nowWall,
                        durationSeconds = wastedToFlush,
                        isWastedTime = true,
                        pauseReason = reason,
                        timerMode = modeStr,
                        minSeconds = MIN_COMMIT_SECONDS
                    )
                }
            }
        }

        val addedPausedMs = if (current.phase == TimerPhase.PAUSED && current.pauseStartedAtMillis > 0L) {
            (nowWall - current.pauseStartedAtMillis).coerceAtLeast(0L)
        } else 0L

        val sessionStart = if (current.totalProductiveSeconds > 0L && current.sessionStartedAtMillis > 0L) {
            current.sessionStartedAtMillis
        } else {
            nowWall
        }

        val next = current.copy(
            phase = TimerPhase.RUNNING,
            pauseReason = null,
            sessionStartedAtMillis = sessionStart,
            segmentStartedAtMillis = nowWall,
            segmentElapsedSeconds = 0L,
            totalWastedSeconds = 0L,
            accumulatedPausedMillis = current.accumulatedPausedMillis + addedPausedMs,
            pauseStartedAtMillis = 0L,
            isAwaitingTransition = false,
            lastUpdatedMillis = nowWall
        )
        persistAndPublish(next)
        promoteToForeground(next)
        startTicker()
        TimeTrackerStateHolder.notifySurfaces(this)
    }

    private fun handleLogDistraction(reason: String) {
        val current = TimeTrackerStateHolder.state.value
        if (!current.isActive) return

        val nowWall = System.currentTimeMillis()
        val projectId = current.projectId
        val modeStr = modeLabelForDb(current.mode)

        if (current.phase == TimerPhase.DISTRACTION) {
            val wastedSeconds = current.totalWastedSeconds + computeWallSegmentSeconds(current, nowWall)
            if (projectId != null && projectId > 0L && wastedSeconds >= MIN_COMMIT_SECONDS) {
                val startWall = current.segmentStartedAtMillis.takeIf { it > 0L } ?: (nowWall - wastedSeconds * 1000L)
                val taskId = current.taskId
                val prevReason = current.pauseReason ?: TimeTrackerConstants.REASON_DISTRACTION
                serviceScope.launch {
                    repository.recordSegment(
                        projectId = projectId,
                        taskId = taskId,
                        startTimeMillis = startWall,
                        endTimeMillis = nowWall,
                        durationSeconds = wastedSeconds,
                        isWastedTime = true,
                        pauseReason = prevReason,
                        timerMode = modeStr,
                        minSeconds = MIN_COMMIT_SECONDS
                    )
                }
            }
            val next = current.copy(
                pauseReason = reason,
                segmentStartedAtMillis = nowWall,
                segmentElapsedSeconds = 0L,
                totalWastedSeconds = 0L,
                lastUpdatedMillis = nowWall
            )
            persistAndPublish(next)
            promoteToForeground(next)
            startTicker()
            TimeTrackerStateHolder.notifySurfaces(this)
            return
        }

        // Starting a Wasted Time block commits any open productive session (>= 5s).
        if (!current.isPomodoroBreak && !current.isAwaitingTransition) {
            val productiveSeconds = current.totalProductiveSeconds + if (current.phase == TimerPhase.RUNNING) {
                computeWallSegmentSeconds(current, nowWall)
            } else 0L

            if (projectId != null && projectId > 0L) {
                if (productiveSeconds >= MIN_COMMIT_SECONDS) {
                    val startWall = current.sessionStartedAtMillis.takeIf { it > 0L } ?: (nowWall - productiveSeconds * 1000L)
                    val taskId = current.taskId
                    serviceScope.launch {
                        repository.recordSegment(
                            projectId = projectId,
                            taskId = taskId,
                            startTimeMillis = startWall,
                            endTimeMillis = nowWall,
                            durationSeconds = productiveSeconds,
                            isWastedTime = false,
                            pauseReason = null,
                            timerMode = modeStr,
                            minSeconds = MIN_COMMIT_SECONDS
                        )
                    }
                } else if (productiveSeconds > 0L) {
                    TimeTrackerStateHolder.emitMessage("Session under 5s discarded")
                }
            }
        }

        val next = current.copy(
            phase = TimerPhase.DISTRACTION,
            pauseReason = reason,
            sessionStartedAtMillis = nowWall,
            segmentStartedAtMillis = nowWall,
            segmentElapsedSeconds = 0L,
            totalProductiveSeconds = 0L,
            totalWastedSeconds = 0L,
            pauseStartedAtMillis = 0L,
            isPomodoroBreak = false,
            isAwaitingTransition = false,
            lastUpdatedMillis = nowWall
        )
        persistAndPublish(next)
        promoteToForeground(next)
        startTicker()
        TimeTrackerStateHolder.notifySurfaces(this)
    }

    private fun handleStop() {
        val current = TimeTrackerStateHolder.state.value
        val nowWall = System.currentTimeMillis()

        tickJob?.cancel()
        val commitJob = if (!current.isPomodoroBreak && !current.isAwaitingTransition) {
            commitAccumulatedAsync(current, nowWall, emitDiscardIfShort = true)
        } else null

        TimeTrackerPrefs.clearSnapshot(this)
        TimeTrackerStateHolder.reset()
        TimeTrackerStateHolder.notifySurfaces(this)

        serviceScope.launch {
            commitJob?.join()
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun handleTargetBlockCompleted(current: ActiveTimerState, nowWall: Long) {
        tickJob?.cancel()
        playGentleAlertIfUnmuted()

        if (current.mode == TimerMode.POMODORO) {
            if (!current.isPomodoroBreak) {
                // Auto-log completed Pomodoro focus block capped at targetDurationSeconds.
                val projectId = current.projectId
                val focusSeconds = current.targetDurationSeconds.coerceAtLeast(MIN_COMMIT_SECONDS)
                if (projectId != null && projectId > 0L) {
                    val startWall = current.sessionStartedAtMillis.takeIf { it > 0L } ?: (nowWall - focusSeconds * 1000L)
                    serviceScope.launch {
                        repository.recordSegment(
                            projectId = projectId,
                            taskId = current.taskId,
                            startTimeMillis = startWall,
                            endTimeMillis = nowWall,
                            durationSeconds = focusSeconds,
                            isWastedTime = false,
                            pauseReason = null,
                            note = "Pomodoro Cycle ${current.pomodoroCycle}",
                            timerMode = TimeTrackerConstants.MODE_POMODORO,
                            minSeconds = MIN_COMMIT_SECONDS
                        )
                    }
                }
                TimeTrackerStateHolder.emitMessage("Focus block complete! Logged ${current.pomodoroFocusMinutes}m")
                val awaiting = current.copy(
                    phase = TimerPhase.PAUSED,
                    totalProductiveSeconds = focusSeconds,
                    segmentElapsedSeconds = 0L,
                    isAwaitingTransition = true,
                    lastUpdatedMillis = nowWall
                )
                persistAndPublish(awaiting)
                promoteToForeground(awaiting)
            } else {
                TimeTrackerStateHolder.emitMessage("Break complete! Ready for Cycle ${current.pomodoroCycle + 1}")
                val awaiting = current.copy(
                    phase = TimerPhase.PAUSED,
                    totalProductiveSeconds = current.targetDurationSeconds,
                    segmentElapsedSeconds = 0L,
                    isAwaitingTransition = true,
                    lastUpdatedMillis = nowWall
                )
                persistAndPublish(awaiting)
                promoteToForeground(awaiting)
            }
            TimeTrackerStateHolder.notifySurfaces(this)
        } else if (current.mode == TimerMode.COUNTDOWN) {
            val projectId = current.projectId
            val targetSeconds = current.targetDurationSeconds.coerceAtLeast(MIN_COMMIT_SECONDS)
            if (projectId != null && projectId > 0L) {
                val startWall = current.sessionStartedAtMillis.takeIf { it > 0L } ?: (nowWall - targetSeconds * 1000L)
                serviceScope.launch {
                    repository.recordSegment(
                        projectId = projectId,
                        taskId = current.taskId,
                        startTimeMillis = startWall,
                        endTimeMillis = nowWall,
                        durationSeconds = targetSeconds,
                        isWastedTime = false,
                        pauseReason = null,
                        timerMode = TimeTrackerConstants.MODE_COUNTDOWN,
                        minSeconds = MIN_COMMIT_SECONDS
                    )
                }
            }
            TimeTrackerStateHolder.emitMessage("Countdown complete! Session logged")
            TimeTrackerPrefs.clearSnapshot(this)
            TimeTrackerStateHolder.reset()
            TimeTrackerStateHolder.notifySurfaces(this)
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun commitAccumulatedAsync(
        snapshot: ActiveTimerState,
        endWall: Long,
        emitDiscardIfShort: Boolean
    ): Job? {
        val projectId = snapshot.projectId ?: return null
        if (projectId <= 0L) return null

        val segSeconds = if (snapshot.phase == TimerPhase.RUNNING || snapshot.phase == TimerPhase.DISTRACTION) {
            computeWallSegmentSeconds(snapshot, endWall)
        } else 0L

        var totalProductive = snapshot.totalProductiveSeconds + if (snapshot.phase == TimerPhase.RUNNING) segSeconds else 0L
        if (snapshot.targetDurationSeconds > 0L && totalProductive > snapshot.targetDurationSeconds) {
            totalProductive = snapshot.targetDurationSeconds
        }
        val totalWasted = snapshot.totalWastedSeconds + if (snapshot.phase == TimerPhase.DISTRACTION) segSeconds else 0L

        val commitProd = totalProductive >= MIN_COMMIT_SECONDS
        val commitWasted = totalWasted >= MIN_COMMIT_SECONDS

        if (!commitProd && !commitWasted) {
            if (emitDiscardIfShort && (totalProductive > 0L || totalWasted > 0L)) {
                TimeTrackerStateHolder.emitMessage("Session under 5s discarded")
            }
            return null
        }

        val prodStartWall = snapshot.sessionStartedAtMillis.takeIf { it > 0L } ?: (endWall - totalProductive * 1000L)
        val wastedStartWall = snapshot.segmentStartedAtMillis.takeIf { it > 0L } ?: (endWall - totalWasted * 1000L)
        val taskId = snapshot.taskId
        val wastedReason = snapshot.pauseReason ?: TimeTrackerConstants.REASON_DISTRACTION
        val modeStr = modeLabelForDb(snapshot.mode)

        return serviceScope.launch {
            if (commitProd) {
                repository.recordSegment(
                    projectId = projectId,
                    taskId = taskId,
                    startTimeMillis = prodStartWall,
                    endTimeMillis = endWall,
                    durationSeconds = totalProductive,
                    isWastedTime = false,
                    pauseReason = null,
                    timerMode = modeStr,
                    minSeconds = MIN_COMMIT_SECONDS
                )
            }
            if (commitWasted) {
                repository.recordSegment(
                    projectId = projectId,
                    taskId = taskId,
                    startTimeMillis = wastedStartWall,
                    endTimeMillis = endWall,
                    durationSeconds = totalWasted,
                    isWastedTime = true,
                    pauseReason = wastedReason,
                    timerMode = modeStr,
                    minSeconds = MIN_COMMIT_SECONDS
                )
            }
        }
    }

    private fun computeWallSegmentSeconds(state: ActiveTimerState, nowWall: Long): Long {
        val segStart = state.segmentStartedAtMillis
        if (segStart <= 0L) return 0L
        return ((nowWall - segStart) / 1000L).coerceAtLeast(0L)
    }

    private fun persistAndPublish(state: ActiveTimerState) {
        TimeTrackerPrefs.saveSnapshot(this, state)
        TimeTrackerStateHolder.update(state)
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (isActive) {
                delay(1_000L)
                val current = TimeTrackerStateHolder.state.value
                if (current.phase != TimerPhase.RUNNING && current.phase != TimerPhase.DISTRACTION) break

                val nowWall = System.currentTimeMillis()
                val segSeconds = computeWallSegmentSeconds(current, nowWall)
                val updated = current.copy(
                    segmentElapsedSeconds = segSeconds,
                    lastUpdatedMillis = nowWall
                )

                // Check Pomodoro / Countdown completion using exact wall-clock elapsed time
                if (updated.phase == TimerPhase.RUNNING &&
                    (updated.mode == TimerMode.POMODORO || updated.mode == TimerMode.COUNTDOWN) &&
                    updated.targetDurationSeconds > 0L &&
                    updated.remainingSeconds == 0L
                ) {
                    handleTargetBlockCompleted(updated, nowWall)
                    break
                }

                TimeTrackerStateHolder.update(updated)
                updateNotification(updated)
                if (segSeconds % 5L == 0L) {
                    TimeTrackerStateHolder.notifySurfaces(this@TimeTrackerService)
                }
            }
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

    private fun modeLabelForDb(mode: TimerMode): String = when (mode) {
        TimerMode.STOPWATCH -> TimeTrackerConstants.MODE_STOPWATCH
        TimerMode.POMODORO -> TimeTrackerConstants.MODE_POMODORO
        TimerMode.COUNTDOWN -> TimeTrackerConstants.MODE_COUNTDOWN
    }

    private fun promoteToForeground(state: ActiveTimerState) {
        val notification = buildNotification(state)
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
            updateNotification(state)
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

    private fun updateNotification(state: ActiveTimerState) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.notify(NOTIFICATION_ID, buildNotification(state))
        } catch (_: Throwable) {
            // Gracefully ignore if POST_NOTIFICATIONS is denied on Android 13+
        }
    }

    private fun buildNotification(state: ActiveTimerState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQ_CONTENT,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val projectLabel = state.projectTitle.ifBlank { "Research" }
        val statusPrefix = when {
            state.isAwaitingTransition && state.isPomodoroBreak -> "Break finished • Ready for Focus"
            state.isAwaitingTransition -> "Focus finished • Ready for Break"
            state.phase == TimerPhase.RUNNING && state.isPomodoroBreak -> "Break (Cycle ${state.pomodoroCycle})"
            state.phase == TimerPhase.RUNNING -> "Focusing on $projectLabel"
            state.phase == TimerPhase.PAUSED -> "Paused (${state.pauseReason ?: "Break"})"
            state.phase == TimerPhase.DISTRACTION -> "Wasted: ${state.pauseReason ?: "Distraction"}"
            else -> "Idle"
        }

        val modeTag = when (state.mode) {
            TimerMode.STOPWATCH -> "Study & Time Tracker"
            TimerMode.POMODORO -> "Pomodoro • Cycle ${state.pomodoroCycle}"
            TimerMode.COUNTDOWN -> "Countdown Timer"
        }
        val formattedTime = TimeTrackerStateHolder.formatElapsed(state.displayElapsedSeconds)
        val subtitle = "$statusPrefix • $formattedTime"

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_quick_timer)
            .setContentTitle(modeTag)
            .setContentText(subtitle)
            .setContentIntent(contentPendingIntent)
            .setOngoing(state.isActive)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        // Native live Android chronometer (ticks smoothly with 0 CPU overhead even when screen is off)
        val nowWall = System.currentTimeMillis()
        if (state.phase == TimerPhase.RUNNING && !state.isAwaitingTransition) {
            if (state.isCountDownDisplay && state.targetDurationSeconds > 0L) {
                val endEpochMs = nowWall + (state.remainingSeconds * 1000L)
                builder.setUsesChronometer(true).setWhen(endEpochMs)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    builder.setChronometerCountDown(true)
                }
            } else {
                val startEpochMs = nowWall - (state.liveProductiveSeconds * 1000L)
                builder.setUsesChronometer(true).setWhen(startEpochMs)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    builder.setChronometerCountDown(false)
                }
            }
        } else {
            builder.setUsesChronometer(false)
        }

        if (state.isAwaitingTransition && state.mode == TimerMode.POMODORO) {
            if (!state.isPomodoroBreak) {
                builder.addAction(
                    0,
                    "Start Break",
                    serviceActionPendingIntent(ACTION_START_BREAK, REQ_RESUME)
                )
            } else {
                builder.addAction(
                    0,
                    "Next Focus",
                    serviceActionPendingIntent(ACTION_NEXT_FOCUS, REQ_RESUME)
                )
            }
        } else if (state.phase == TimerPhase.RUNNING) {
            builder.addAction(
                0,
                getString(R.string.time_tracker_action_pause),
                serviceActionPendingIntent(ACTION_PAUSE, REQ_PAUSE)
            )
            builder.addAction(
                0,
                getString(R.string.time_tracker_action_distraction),
                serviceActionPendingIntent(
                    ACTION_LOG_DISTRACTION,
                    REQ_DISTRACTION,
                    TimeTrackerConstants.REASON_DISTRACTION
                )
            )
        } else if (state.phase == TimerPhase.PAUSED || state.phase == TimerPhase.DISTRACTION) {
            builder.addAction(
                0,
                getString(R.string.time_tracker_action_resume),
                serviceActionPendingIntent(ACTION_RESUME, REQ_RESUME)
            )
        }

        builder.addAction(
            0,
            getString(R.string.time_tracker_action_stop),
            serviceActionPendingIntent(ACTION_STOP, REQ_STOP)
        )

        return builder.build()
    }

    private fun serviceActionPendingIntent(
        action: String,
        requestCode: Int,
        reason: String? = null
    ): PendingIntent {
        val intent = Intent(this, TimeTrackerService::class.java).apply {
            this.action = action
            if (reason != null) putExtra(EXTRA_PAUSE_REASON, reason)
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_time_tracker_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.channel_time_tracker_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "labrac_time_tracker_channel"
        const val NOTIFICATION_ID = 4207
        const val MIN_COMMIT_SECONDS = 5L

        const val ACTION_START = "com.example.action.TIME_TRACKER_START"
        const val ACTION_START_BREAK = "com.example.action.TIME_TRACKER_START_BREAK"
        const val ACTION_NEXT_FOCUS = "com.example.action.TIME_TRACKER_NEXT_FOCUS"
        const val ACTION_PAUSE = "com.example.action.TIME_TRACKER_PAUSE"
        const val ACTION_RESUME = "com.example.action.TIME_TRACKER_RESUME"
        const val ACTION_STOP = "com.example.action.TIME_TRACKER_STOP"
        const val ACTION_LOG_DISTRACTION = "com.example.action.TIME_TRACKER_LOG_DISTRACTION"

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

        private const val REQ_CONTENT = 4210
        private const val REQ_PAUSE = 4211
        private const val REQ_RESUME = 4212
        private const val REQ_STOP = 4213
        private const val REQ_DISTRACTION = 4214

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
            val intent = Intent(context, TimeTrackerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PROJECT_ID, projectId)
                putExtra(EXTRA_PROJECT_TITLE, projectTitle)
                putExtra(EXTRA_PROJECT_COLOR, projectColorHex)
                if (taskId != null && taskId > 0L) putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_TASK_TITLE, taskTitle)
                putExtra(EXTRA_TIMER_MODE, mode.name)
                putExtra(EXTRA_TARGET_SECONDS, targetSeconds)
                putExtra(EXTRA_POMO_FOCUS_MIN, pomoFocusMinutes)
                putExtra(EXTRA_POMO_BREAK_MIN, pomoBreakMinutes)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startBreak(context: Context) {
            val intent = Intent(context, TimeTrackerService::class.java).apply {
                action = ACTION_START_BREAK
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun startNextFocus(context: Context) {
            val intent = Intent(context, TimeTrackerService::class.java).apply {
                action = ACTION_NEXT_FOCUS
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context, reason: String = TimeTrackerConstants.REASON_BREAK) {
            val intent = Intent(context, TimeTrackerService::class.java).apply {
                action = ACTION_PAUSE
                putExtra(EXTRA_PAUSE_REASON, reason)
            }
            context.startService(intent)
        }

        fun resume(context: Context) {
            val intent = Intent(context, TimeTrackerService::class.java).apply {
                action = ACTION_RESUME
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun logDistraction(context: Context, reason: String = TimeTrackerConstants.REASON_DISTRACTION) {
            val intent = Intent(context, TimeTrackerService::class.java).apply {
                action = ACTION_LOG_DISTRACTION
                putExtra(EXTRA_PAUSE_REASON, reason)
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, TimeTrackerService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
