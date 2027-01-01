package com.example.ui.wellness.timetracker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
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
 * Reliable background foreground service for the Research & Study Time Tracker.
 *
 * Uses [SystemClock.elapsedRealtime] deltas so elapsed timing stays drift-free across Doze/sleep,
 * publishes live ticks to [TimeTrackerStateHolder], and persists completed productive & wasted
 * segments directly into Room via [TimeTrackerRepository].
 */
class TimeTrackerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: TimeTrackerRepository
    private var tickJob: Job? = null

    /** Monotonic reference matching the start of the active running/distraction segment. */
    private var segmentStartElapsedMs: Long = 0L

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
                val projectColor = intent.getStringExtra(EXTRA_PROJECT_COLOR).orEmpty().ifBlank { "#1565C0" }
                val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L).takeIf { it > 0L }
                val taskTitle = intent.getStringExtra(EXTRA_TASK_TITLE).orEmpty().ifBlank { projectTitle.ifBlank { "Focus Session" } }
                if (projectId > 0L) {
                    handleStart(projectId, projectTitle, projectColor, taskId, taskTitle)
                }
            }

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
                // If restarted by the system with no active state, stop cleanly.
                if (!TimeTrackerStateHolder.state.value.isActive) {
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
        taskTitle: String
    ) {
        val current = TimeTrackerStateHolder.state.value
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()

        // Flush any previously active segment before switching tasks.
        if (current.phase == TimerPhase.RUNNING || current.phase == TimerPhase.DISTRACTION) {
            flushActiveSegmentAsync(current, nowWall, nowElapsed)
        }

        segmentStartElapsedMs = nowElapsed
        val next = ActiveTimerState(
            phase = TimerPhase.RUNNING,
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
            lastUpdatedMillis = nowWall
        )
        TimeTrackerStateHolder.update(next)
        promoteToForeground(next)
        startTicker()
        TimeTrackerStateHolder.notifySurfaces(this)
    }

    private fun handlePause(reason: String) {
        val current = TimeTrackerStateHolder.state.value
        if (current.phase != TimerPhase.RUNNING && current.phase != TimerPhase.DISTRACTION) return

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val segSeconds = computeSegmentSeconds(nowElapsed)

        val newProductiveTotal = if (current.phase == TimerPhase.RUNNING) {
            current.totalProductiveSeconds + segSeconds
        } else current.totalProductiveSeconds

        val newWastedTotal = if (current.phase == TimerPhase.DISTRACTION) {
            current.totalWastedSeconds + segSeconds
        } else current.totalWastedSeconds

        flushActiveSegmentAsync(current, nowWall, nowElapsed)
        tickJob?.cancel()

        val next = current.copy(
            phase = TimerPhase.PAUSED,
            pauseReason = reason,
            segmentElapsedSeconds = 0L,
            totalProductiveSeconds = newProductiveTotal,
            totalWastedSeconds = newWastedTotal,
            lastUpdatedMillis = nowWall
        )
        TimeTrackerStateHolder.update(next)
        promoteToForeground(next)
        TimeTrackerStateHolder.notifySurfaces(this)
    }

    private fun handleResume() {
        val current = TimeTrackerStateHolder.state.value
        if (current.phase != TimerPhase.PAUSED && current.phase != TimerPhase.DISTRACTION) return

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()

        val newWastedTotal = if (current.phase == TimerPhase.DISTRACTION) {
            val segSeconds = computeSegmentSeconds(nowElapsed)
            flushActiveSegmentAsync(current, nowWall, nowElapsed)
            current.totalWastedSeconds + segSeconds
        } else {
            current.totalWastedSeconds
        }

        segmentStartElapsedMs = nowElapsed
        val next = current.copy(
            phase = TimerPhase.RUNNING,
            pauseReason = null,
            segmentStartedAtMillis = nowWall,
            segmentElapsedSeconds = 0L,
            totalWastedSeconds = newWastedTotal,
            lastUpdatedMillis = nowWall
        )
        TimeTrackerStateHolder.update(next)
        promoteToForeground(next)
        startTicker()
        TimeTrackerStateHolder.notifySurfaces(this)
    }

    private fun handleLogDistraction(reason: String) {
        val current = TimeTrackerStateHolder.state.value
        if (!current.isActive) return

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()

        val newProductiveTotal = if (current.phase == TimerPhase.RUNNING) {
            val segSeconds = computeSegmentSeconds(nowElapsed)
            flushActiveSegmentAsync(current, nowWall, nowElapsed)
            current.totalProductiveSeconds + segSeconds
        } else current.totalProductiveSeconds

        if (current.phase == TimerPhase.DISTRACTION) {
            // Switch distraction reason while keeping the wasted segment accurate
            val segSeconds = computeSegmentSeconds(nowElapsed)
            flushActiveSegmentAsync(current, nowWall, nowElapsed)
            segmentStartElapsedMs = nowElapsed
            val next = current.copy(
                pauseReason = reason,
                segmentStartedAtMillis = nowWall,
                segmentElapsedSeconds = 0L,
                totalWastedSeconds = current.totalWastedSeconds + segSeconds,
                lastUpdatedMillis = nowWall
            )
            TimeTrackerStateHolder.update(next)
            promoteToForeground(next)
            startTicker()
            TimeTrackerStateHolder.notifySurfaces(this)
            return
        }

        segmentStartElapsedMs = nowElapsed
        val next = current.copy(
            phase = TimerPhase.DISTRACTION,
            pauseReason = reason,
            segmentStartedAtMillis = nowWall,
            segmentElapsedSeconds = 0L,
            totalProductiveSeconds = newProductiveTotal,
            lastUpdatedMillis = nowWall
        )
        TimeTrackerStateHolder.update(next)
        promoteToForeground(next)
        startTicker()
        TimeTrackerStateHolder.notifySurfaces(this)
    }

    private fun handleStop() {
        val current = TimeTrackerStateHolder.state.value
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()

        tickJob?.cancel()
        val projectId = current.projectId
        val shouldFlush = (current.phase == TimerPhase.RUNNING || current.phase == TimerPhase.DISTRACTION) &&
            projectId != null && projectId > 0L
        val segSeconds = if (shouldFlush) computeSegmentSeconds(nowElapsed) else 0L

        TimeTrackerStateHolder.reset()
        TimeTrackerStateHolder.notifySurfaces(this)

        serviceScope.launch {
            if (shouldFlush && segSeconds >= 1L) {
                repository.recordSegment(
                    projectId = projectId!!,
                    taskId = current.taskId,
                    startTimeMillis = current.segmentStartedAtMillis,
                    endTimeMillis = nowWall,
                    durationSeconds = segSeconds,
                    isWastedTime = current.phase == TimerPhase.DISTRACTION,
                    pauseReason = if (current.phase == TimerPhase.DISTRACTION) {
                        current.pauseReason ?: TimeTrackerConstants.REASON_DISTRACTION
                    } else null
                )
            }
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun flushActiveSegmentAsync(snapshot: ActiveTimerState, endWall: Long, endElapsed: Long) {
        val projectId = snapshot.projectId ?: return
        if (projectId <= 0L) return
        val isWasted = snapshot.phase == TimerPhase.DISTRACTION
        val segSeconds = computeSegmentSeconds(endElapsed)
        if (segSeconds < 1L) return

        val startWall = snapshot.segmentStartedAtMillis
        val taskId = snapshot.taskId
        val reason = if (isWasted) snapshot.pauseReason ?: TimeTrackerConstants.REASON_DISTRACTION else null

        serviceScope.launch {
            repository.recordSegment(
                projectId = projectId,
                taskId = taskId,
                startTimeMillis = startWall,
                endTimeMillis = endWall,
                durationSeconds = segSeconds,
                isWastedTime = isWasted,
                pauseReason = reason
            )
        }
    }

    private fun computeSegmentSeconds(nowElapsedMs: Long): Long {
        if (segmentStartElapsedMs <= 0L) return 0L
        return ((nowElapsedMs - segmentStartElapsedMs) / 1000L).coerceAtLeast(0L)
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (isActive) {
                delay(1_000L)
                val current = TimeTrackerStateHolder.state.value
                if (current.phase != TimerPhase.RUNNING && current.phase != TimerPhase.DISTRACTION) break
                val segSeconds = computeSegmentSeconds(SystemClock.elapsedRealtime())
                val updated = current.copy(
                    segmentElapsedSeconds = segSeconds,
                    lastUpdatedMillis = System.currentTimeMillis()
                )
                TimeTrackerStateHolder.update(updated)
                updateNotification(updated)
                if (segSeconds % 5L == 0L) {
                    TimeTrackerStateHolder.notifySurfaces(this@TimeTrackerService)
                }
            }
        }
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
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(state))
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

        val formattedTime = TimeTrackerStateHolder.formatElapsed(state.displayElapsedSeconds)
        val statusLabel = when (state.phase) {
            TimerPhase.RUNNING -> "Focusing"
            TimerPhase.PAUSED -> "Paused (${state.pauseReason ?: "Break"})"
            TimerPhase.DISTRACTION -> "Wasted: ${state.pauseReason ?: "Distraction"}"
            TimerPhase.IDLE -> "Idle"
        }
        val title = state.taskTitle.ifBlank { state.projectTitle.ifBlank { "Research Timer" } }
        val subtitle = if (state.projectTitle.isNotBlank() && state.projectTitle != title) {
            "$statusLabel • ${state.projectTitle} • $formattedTime"
        } else {
            "$statusLabel • $formattedTime"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_quick_timer)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(contentPendingIntent)
            .setOngoing(state.isActive)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (state.phase == TimerPhase.RUNNING) {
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

        const val ACTION_START = "com.example.action.TIME_TRACKER_START"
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

        private const val REQ_CONTENT = 4210
        private const val REQ_PAUSE = 4211
        private const val REQ_RESUME = 4212
        private const val REQ_STOP = 4213
        private const val REQ_DISTRACTION = 4214

        fun startTask(
            context: Context,
            projectId: Long,
            projectTitle: String,
            projectColorHex: String = "#1565C0",
            taskId: Long? = null,
            taskTitle: String = projectTitle
        ) {
            val intent = Intent(context, TimeTrackerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PROJECT_ID, projectId)
                putExtra(EXTRA_PROJECT_TITLE, projectTitle)
                putExtra(EXTRA_PROJECT_COLOR, projectColorHex)
                if (taskId != null && taskId > 0L) putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_TASK_TITLE, taskTitle)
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
