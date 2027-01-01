package com.example.ui.wellness.timetracker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles 1-tap notification action buttons (`Pause`, `Resume`, `Distraction`, `Back to Focus`,
 * `Stop`, `Start Break`, `Next Focus`) directly against the single persisted [TimeTrackerController]
 * source of truth so notification, widget, Quick-Log, and in-app UI stay 100% in sync.
 */
class TimeTrackerActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val action = intent.action ?: return
        val reason = intent.getStringExtra(EXTRA_REASON)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_PAUSE -> {
                        TimeTrackerController.pause(
                            context = app,
                            reason = reason ?: TimeTrackerConstants.REASON_BREAK
                        )
                    }
                    ACTION_RESUME -> {
                        TimeTrackerController.resume(context = app)
                        TimeTrackerService.ensureRunningForActiveState(app)
                    }
                    ACTION_DISTRACTION -> {
                        TimeTrackerController.logDistraction(
                            context = app,
                            reason = reason ?: TimeTrackerConstants.REASON_DISTRACTION
                        )
                        TimeTrackerService.ensureRunningForActiveState(app)
                    }
                    ACTION_BACK_TO_FOCUS -> {
                        TimeTrackerController.backToFocus(context = app)
                        TimeTrackerService.ensureRunningForActiveState(app)
                    }
                    ACTION_STOP -> {
                        TimeTrackerController.stop(context = app)
                        TimeTrackerService.stopServiceOnly(app)
                    }
                    ACTION_START_BREAK -> {
                        TimeTrackerController.startPomodoroBreak(context = app)
                        TimeTrackerService.ensureRunningForActiveState(app)
                    }
                    ACTION_NEXT_FOCUS -> {
                        TimeTrackerController.startNextPomodoroFocus(context = app)
                        TimeTrackerService.ensureRunningForActiveState(app)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.example.action.TIME_TRACKER_NOTIF_PAUSE"
        const val ACTION_RESUME = "com.example.action.TIME_TRACKER_NOTIF_RESUME"
        const val ACTION_DISTRACTION = "com.example.action.TIME_TRACKER_NOTIF_DISTRACTION"
        const val ACTION_BACK_TO_FOCUS = "com.example.action.TIME_TRACKER_NOTIF_BACK_TO_FOCUS"
        const val ACTION_STOP = "com.example.action.TIME_TRACKER_NOTIF_STOP"
        const val ACTION_START_BREAK = "com.example.action.TIME_TRACKER_NOTIF_START_BREAK"
        const val ACTION_NEXT_FOCUS = "com.example.action.TIME_TRACKER_NOTIF_NEXT_FOCUS"
        const val EXTRA_REASON = "extra_reason"
    }
}
