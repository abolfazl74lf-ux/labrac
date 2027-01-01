package com.example.ui.wellness.timetracker.quickaccess

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.db.DatabaseProvider
import com.example.ui.wellness.timetracker.service.TimeTrackerService
import com.example.ui.wellness.timetracker.service.TimeTrackerStateHolder
import com.example.ui.wellness.timetracker.service.TimerPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Lightweight 1-tap Home Screen Widget (`AppWidgetProvider`) for the Research & Study Time Tracker.
 * - Tapping the widget body opens [QuickLogActivity].
 * - Tapping the action button pauses/resumes an active session, or directly starts the first
 *   pinned task from Room (falling back to [QuickLogActivity] if none is pinned yet).
 */
class TimeTrackerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_START_PINNED -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val dao = DatabaseProvider.getDatabase(context.applicationContext).timeTrackerDao()
                        val pinned = dao.getPinnedTasksOnce().firstOrNull()
                        val project = pinned?.let { dao.getProjectById(it.projectId) }
                            ?: dao.getAllProjectsOnce().firstOrNull()

                        if (project != null) {
                            TimeTrackerService.startTask(
                                context = context.applicationContext,
                                projectId = project.id,
                                projectTitle = project.title,
                                projectColorHex = project.colorHex,
                                taskId = pinned?.id,
                                taskTitle = pinned?.title ?: project.title
                            )
                        } else {
                            openQuickLog(context)
                        }
                    } catch (_: Throwable) {
                        openQuickLog(context)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_TOGGLE_PAUSE -> {
                val phase = TimeTrackerStateHolder.state.value.phase
                when (phase) {
                    TimerPhase.RUNNING -> TimeTrackerService.pause(context)
                    TimerPhase.PAUSED, TimerPhase.DISTRACTION -> TimeTrackerService.resume(context)
                    TimerPhase.IDLE -> openQuickLog(context)
                }
            }
        }
    }

    private fun openQuickLog(context: Context) {
        try {
            val intent = Intent(context, QuickLogActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
            // Safe no-op
        }
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        widgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_time_tracker)
        val state = TimeTrackerStateHolder.state.value

        // Root tap always opens the translucent QuickLogActivity overlay
        val quickLogIntent = Intent(context, QuickLogActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val rootPendingIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_QUICK_LOG + widgetId,
            quickLogIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, rootPendingIntent)

        when (state.phase) {
            TimerPhase.RUNNING -> {
                views.setTextViewText(R.id.widget_title, state.taskTitle.ifBlank { state.projectTitle })
                views.setTextViewText(
                    R.id.widget_subtitle,
                    "Focusing • ${TimeTrackerStateHolder.formatElapsed(state.displayElapsedSeconds)}"
                )
                views.setTextViewText(R.id.widget_action_button, context.getString(R.string.time_tracker_action_pause))
                views.setOnClickPendingIntent(
                    R.id.widget_action_button,
                    broadcastPendingIntent(context, ACTION_TOGGLE_PAUSE, REQ_ACTION + widgetId)
                )
            }

            TimerPhase.DISTRACTION -> {
                views.setTextViewText(R.id.widget_title, state.pauseReason ?: "Distraction")
                views.setTextViewText(
                    R.id.widget_subtitle,
                    "Wasted • ${TimeTrackerStateHolder.formatElapsed(state.displayElapsedSeconds)}"
                )
                views.setTextViewText(R.id.widget_action_button, context.getString(R.string.time_tracker_action_resume))
                views.setOnClickPendingIntent(
                    R.id.widget_action_button,
                    broadcastPendingIntent(context, ACTION_TOGGLE_PAUSE, REQ_ACTION + widgetId)
                )
            }

            TimerPhase.PAUSED -> {
                views.setTextViewText(R.id.widget_title, state.taskTitle.ifBlank { state.projectTitle })
                views.setTextViewText(
                    R.id.widget_subtitle,
                    "Paused • ${TimeTrackerStateHolder.formatElapsed(state.displayElapsedSeconds)}"
                )
                views.setTextViewText(R.id.widget_action_button, context.getString(R.string.time_tracker_action_resume))
                views.setOnClickPendingIntent(
                    R.id.widget_action_button,
                    broadcastPendingIntent(context, ACTION_TOGGLE_PAUSE, REQ_ACTION + widgetId)
                )
            }

            TimerPhase.IDLE -> {
                views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_time_tracker_label))
                views.setTextViewText(R.id.widget_subtitle, context.getString(R.string.widget_time_tracker_idle))
                views.setTextViewText(R.id.widget_action_button, context.getString(R.string.widget_action_start))
                views.setOnClickPendingIntent(
                    R.id.widget_action_button,
                    broadcastPendingIntent(context, ACTION_START_PINNED, REQ_ACTION + widgetId)
                )
            }
        }

        // Guard against any older launcher host issues
        runCatching {
            val accent = ContextCompat.getColor(context, android.R.color.white)
            views.setTextColor(R.id.widget_title, accent)
        }

        appWidgetManager.updateAppWidget(widgetId, views)
    }

    private fun broadcastPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, TimeTrackerWidgetProvider::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_START_PINNED = "com.example.action.WIDGET_START_PINNED"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.WIDGET_TOGGLE_PAUSE"

        private const val REQ_OPEN_QUICK_LOG = 4400
        private const val REQ_ACTION = 4500
    }
}
