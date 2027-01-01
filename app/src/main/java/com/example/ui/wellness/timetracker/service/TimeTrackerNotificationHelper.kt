package com.example.ui.wellness.timetracker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Single notification builder used identically by [TimeTrackerService] and [TimeTrackerActionReceiver].
 *
 * - Uses crisp monochrome LabRAC icon (`ic_stat_labrac_timer`).
 * - Shows native live Android chronometer with ZERO duplicate elapsed-time text in body.
 * - Shows actual `Task Name • Project Name` (or distraction reason) in content text.
 * - Wires 1-tap action buttons through [TimeTrackerActionReceiver] (`BroadcastReceiver`) so they
 *   respond instantly even from lockscreen/background without `startService` restrictions.
 */
object TimeTrackerNotificationHelper {
    const val CHANNEL_ID = "labrac_time_tracker_channel"
    const val NOTIFICATION_ID = 4207

    private const val REQ_CONTENT = 4210
    private const val REQ_PAUSE = 4211
    private const val REQ_RESUME = 4212
    private const val REQ_STOP = 4213
    private const val REQ_DISTRACTION = 4214
    private const val REQ_BACK_TO_FOCUS = 4215
    private const val REQ_START_BREAK = 4216
    private const val REQ_NEXT_FOCUS = 4217

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val app = context.applicationContext
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            app.getString(R.string.channel_time_tracker_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = app.getString(R.string.channel_time_tracker_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    fun buildNotification(
        context: Context,
        state: ActiveTimerState,
        nowWall: Long = System.currentTimeMillis()
    ): Notification {
        val app = context.applicationContext
        ensureChannel(app)

        val openAppIntent = Intent(app, MainActivity::class.java).apply {
            putExtra("open_route", "time_tracker")
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            app,
            REQ_CONTENT,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            state.mode == TimerMode.POMODORO -> "Study & Time Tracker • Cycle ${state.pomodoroCycle}"
            else -> "Study & Time Tracker"
        }

        val taskPart = state.taskName.trim()
        val projectPart = state.projectName.trim()
        val taskAndProject = when {
            taskPart.isNotEmpty() && projectPart.isNotEmpty() && !taskPart.equals(projectPart, ignoreCase = true) ->
                "$taskPart • $projectPart"
            taskPart.isNotEmpty() -> taskPart
            projectPart.isNotEmpty() -> projectPart
            else -> "Focus Session"
        }

        val frozenClock = TimeTrackerStateHolder.formatElapsed(state.displayElapsedSeconds(nowWall))
        val bodyText = when {
            state.isAwaitingTransition && state.isPomodoroBreak -> "Break finished • Ready for Focus"
            state.isAwaitingTransition -> "Focus complete • Ready for Break"
            state.status == TimerStatus.FOCUSING -> taskAndProject
            state.status == TimerStatus.POMODORO_BREAK -> "Break • ${projectPart.ifBlank { "Rest" }}"
            state.status == TimerStatus.DISTRACTION ->
                "Distraction: ${state.distractionReason?.takeIf { it.isNotBlank() } ?: "Lab Interruption"}"
            state.status == TimerStatus.PAUSED -> "$taskAndProject • Paused at $frozenClock"
            else -> "Ready to focus"
        }

        val builder = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_labrac_timer)
            .setContentTitle(title)
            .setContentText(bodyText)
            .setContentIntent(contentPendingIntent)
            .setOngoing(state.isActive)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        val isRunningLive = !state.isAwaitingTransition && (
            state.status == TimerStatus.FOCUSING ||
                state.status == TimerStatus.POMODORO_BREAK ||
                state.status == TimerStatus.DISTRACTION
            )

        if (isRunningLive) {
            if (state.isCountDownDisplay && state.targetDurationMillis > 0L) {
                val endEpochMs = nowWall + state.remainingMillis(nowWall)
                builder.setUsesChronometer(true).setWhen(endEpochMs)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    builder.setChronometerCountDown(true)
                }
            } else {
                val liveElapsedMs = state.elapsedMillis(nowWall)
                builder.setUsesChronometer(true).setWhen(nowWall - liveElapsedMs)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    builder.setChronometerCountDown(false)
                }
            }
        } else {
            builder.setUsesChronometer(false)
            if (state.status == TimerStatus.PAUSED && !state.isAwaitingTransition) {
                builder.setSubText(frozenClock)
            }
        }

        // Direct 1-tap action buttons wired via BroadcastReceiver -> TimeTrackerController
        when {
            state.isAwaitingTransition && state.mode == TimerMode.POMODORO -> {
                if (!state.isPomodoroBreak) {
                    builder.addAction(
                        0,
                        "Start Break",
                        actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_START_BREAK, REQ_START_BREAK)
                    )
                } else {
                    builder.addAction(
                        0,
                        "Next Focus",
                        actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_NEXT_FOCUS, REQ_NEXT_FOCUS)
                    )
                }
                builder.addAction(
                    0,
                    app.getString(R.string.time_tracker_action_stop),
                    actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_STOP, REQ_STOP)
                )
            }

            state.status == TimerStatus.FOCUSING || state.status == TimerStatus.POMODORO_BREAK -> {
                builder.addAction(
                    0,
                    app.getString(R.string.time_tracker_action_pause),
                    actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_PAUSE, REQ_PAUSE)
                )
                builder.addAction(
                    0,
                    app.getString(R.string.time_tracker_action_distraction_short),
                    actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_DISTRACTION, REQ_DISTRACTION)
                )
                builder.addAction(
                    0,
                    app.getString(R.string.time_tracker_action_stop),
                    actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_STOP, REQ_STOP)
                )
            }

            state.status == TimerStatus.PAUSED -> {
                builder.addAction(
                    0,
                    app.getString(R.string.time_tracker_action_resume),
                    actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_RESUME, REQ_RESUME)
                )
                builder.addAction(
                    0,
                    app.getString(R.string.time_tracker_action_distraction_short),
                    actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_DISTRACTION, REQ_DISTRACTION)
                )
                builder.addAction(
                    0,
                    app.getString(R.string.time_tracker_action_stop),
                    actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_STOP, REQ_STOP)
                )
            }

            state.status == TimerStatus.DISTRACTION -> {
                builder.addAction(
                    0,
                    app.getString(R.string.time_tracker_action_back_to_focus),
                    actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_BACK_TO_FOCUS, REQ_BACK_TO_FOCUS)
                )
                builder.addAction(
                    0,
                    app.getString(R.string.time_tracker_action_pause),
                    actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_PAUSE, REQ_PAUSE)
                )
                builder.addAction(
                    0,
                    app.getString(R.string.time_tracker_action_stop),
                    actionBroadcastIntent(app, TimeTrackerActionReceiver.ACTION_STOP, REQ_STOP)
                )
            }

            else -> Unit
        }

        return builder.build()
    }

    fun showOrCancel(context: Context, state: ActiveTimerState, nowWall: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        try {
            if (state.isActive) {
                nm.notify(NOTIFICATION_ID, buildNotification(app, state, nowWall))
            } else {
                nm.cancel(NOTIFICATION_ID)
            }
        } catch (_: Throwable) {
            // Gracefully ignore if POST_NOTIFICATIONS is denied on Android 13+
        }
    }

    private fun actionBroadcastIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, TimeTrackerActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
