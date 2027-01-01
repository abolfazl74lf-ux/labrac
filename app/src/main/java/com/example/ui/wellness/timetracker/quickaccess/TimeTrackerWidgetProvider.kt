package com.example.ui.wellness.timetracker.quickaccess

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.data.db.DatabaseProvider
import com.example.ui.wellness.timetracker.analytics.TimeTrackerAnalytics
import com.example.ui.wellness.timetracker.service.ActiveTimerState
import com.example.ui.wellness.timetracker.service.TimeTrackerController
import com.example.ui.wellness.timetracker.service.TimeTrackerPrefs
import com.example.ui.wellness.timetracker.service.TimeTrackerService
import com.example.ui.wellness.timetracker.service.TimeTrackerStateHolder
import com.example.ui.wellness.timetracker.service.TimerMode
import com.example.ui.wellness.timetracker.service.TimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Resizable, live-ticking Home Screen Widget (`4×1` compact ↔ `4×2` / `4×3` dashboard).
 *
 * - Uses native Android `<Chronometer>` against `SystemClock.elapsedRealtime()` when running
 *   (with `setChronometerCountDown(true)` for Pomodoro/Countdown).
 * - Shows an exact frozen amber clock + `"Paused"` badge when paused.
 * - Always hydrates from [TimeTrackerController] so widget actions NEVER reset an active timer.
 * - Supports RTL Persian and LTR English task/project names cleanly via `textDirection="anyRtl"`.
 */
class TimeTrackerWidgetProvider : AppWidgetProvider() {

    private data class WidgetSlotItem(
        val projectId: Long,
        val projectTitle: String,
        val projectColorHex: String,
        val taskId: Long?,
        val taskTitle: String
    )

    private data class WidgetDashboardData(
        val todayProductiveSeconds: Long,
        val dailyGoalMinutes: Int,
        val streakDays: Int,
        val slots: List<WidgetSlotItem>,
        val usingPinnedTasks: Boolean
    )

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val app = context.applicationContext
        val nowWall = System.currentTimeMillis()
        val state = TimeTrackerController.hydrate(app, nowWall)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dashboard = loadDashboardData(app, nowWall)
                for (widgetId in appWidgetIds) {
                    val options = appWidgetManager.getAppWidgetOptions(widgetId)
                    updateWidget(app, appWidgetManager, widgetId, state, dashboard, options, nowWall)
                }
            } catch (_: Throwable) {
                for (widgetId in appWidgetIds) {
                    val options = appWidgetManager.getAppWidgetOptions(widgetId)
                    updateWidget(app, appWidgetManager, widgetId, state, null, options, nowWall)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val app = context.applicationContext
        val nowWall = System.currentTimeMillis()
        val state = TimeTrackerController.hydrate(app, nowWall)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dashboard = loadDashboardData(app, nowWall)
                updateWidget(app, appWidgetManager, appWidgetId, state, dashboard, newOptions, nowWall)
            } catch (_: Throwable) {
                updateWidget(app, appWidgetManager, appWidgetId, state, null, newOptions, nowWall)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val app = context.applicationContext
        val nowWall = System.currentTimeMillis()
        when (intent.action) {
            ACTION_START_PINNED -> startFirstAvailable(app, mode = TimerMode.STOPWATCH, nowWall = nowWall)
            ACTION_START_POMO -> startFirstAvailable(
                app,
                mode = TimerMode.POMODORO,
                targetSeconds = 25L * 60L,
                pomoFocusMinutes = 25,
                pomoBreakMinutes = 5,
                nowWall = nowWall
            )

            ACTION_TOGGLE_PAUSE -> {
                val state = TimeTrackerController.hydrate(app, nowWall)
                when {
                    state.isAwaitingTransition -> openQuickLog(app)
                    state.status == TimerStatus.FOCUSING || state.status == TimerStatus.POMODORO_BREAK -> {
                        TimeTrackerController.pause(app)
                    }
                    state.status == TimerStatus.PAUSED -> {
                        TimeTrackerController.resume(app)
                        TimeTrackerService.ensureRunningForActiveState(app)
                    }
                    state.status == TimerStatus.DISTRACTION -> {
                        TimeTrackerController.backToFocus(app)
                        TimeTrackerService.ensureRunningForActiveState(app)
                    }
                    else -> openQuickLog(app)
                }
            }

            ACTION_DISTRACT -> {
                val state = TimeTrackerController.hydrate(app, nowWall)
                when {
                    !state.isActive -> openQuickLog(app)
                    state.status == TimerStatus.DISTRACTION -> {
                        TimeTrackerController.backToFocus(app)
                        TimeTrackerService.ensureRunningForActiveState(app)
                    }
                    else -> {
                        TimeTrackerController.logDistraction(app)
                        TimeTrackerService.ensureRunningForActiveState(app)
                    }
                }
            }

            ACTION_STOP -> {
                TimeTrackerController.stop(app)
                TimeTrackerService.stopServiceOnly(app)
            }

            ACTION_START_SLOT -> {
                val projectId = intent.getLongExtra(EXTRA_PROJECT_ID, -1L)
                if (projectId <= 0L) {
                    openQuickLog(app)
                    return
                }
                val projectTitle = intent.getStringExtra(EXTRA_PROJECT_TITLE).orEmpty()
                val projectColor = intent.getStringExtra(EXTRA_PROJECT_COLOR).orEmpty().ifBlank { "#7C3AED" }
                val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L).takeIf { it > 0L }
                val taskTitle = intent.getStringExtra(EXTRA_TASK_TITLE).orEmpty().ifBlank { projectTitle }
                TimeTrackerController.startOrFocusTask(
                    context = app,
                    projectId = projectId,
                    projectTitle = projectTitle,
                    projectColorHex = projectColor,
                    taskId = taskId,
                    taskTitle = taskTitle
                )
                TimeTrackerService.ensureRunningForActiveState(app)
            }
        }
    }

    private fun startFirstAvailable(
        app: Context,
        mode: TimerMode,
        targetSeconds: Long = 0L,
        pomoFocusMinutes: Int = TimeTrackerPrefs.getPomodoroFocusMinutes(app),
        pomoBreakMinutes: Int = TimeTrackerPrefs.getPomodoroBreakMinutes(app),
        nowWall: Long
    ) {
        val hydrated = TimeTrackerController.hydrate(app, nowWall)
        if (hydrated.isActive) {
            when (hydrated.status) {
                TimerStatus.PAUSED -> {
                    TimeTrackerController.resume(app)
                    TimeTrackerService.ensureRunningForActiveState(app)
                }
                TimerStatus.DISTRACTION -> {
                    TimeTrackerController.backToFocus(app)
                    TimeTrackerService.ensureRunningForActiveState(app)
                }
                else -> openQuickLog(app)
            }
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = DatabaseProvider.getDatabase(app).timeTrackerDao()
                val pinned = dao.getPinnedTasksOnce().firstOrNull()
                val project = pinned?.let { dao.getProjectById(it.projectId) }
                    ?: dao.getAllProjectsOnce().firstOrNull()
                if (project != null) {
                    TimeTrackerController.startOrFocusTask(
                        context = app,
                        projectId = project.id,
                        projectTitle = project.title,
                        projectColorHex = project.colorHex,
                        taskId = pinned?.id,
                        taskTitle = pinned?.title ?: project.title,
                        mode = mode,
                        targetSeconds = targetSeconds,
                        pomoFocusMinutes = pomoFocusMinutes,
                        pomoBreakMinutes = pomoBreakMinutes
                    )
                    TimeTrackerService.ensureRunningForActiveState(app)
                } else {
                    openQuickLog(app)
                }
            } catch (_: Throwable) {
                openQuickLog(app)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun loadDashboardData(app: Context, nowWall: Long): WidgetDashboardData {
        val dao = DatabaseProvider.getDatabase(app).timeTrackerDao()
        val projects = dao.getAllProjectsOnce()
        val projectById = projects.associateBy { it.id }
        val pinned = dao.getPinnedTasksOnce()
        val allSessions = dao.getAllSessionsOnce()
        val goalMinutes = TimeTrackerPrefs.getDailyGoalMinutes(app)
        val streak = TimeTrackerAnalytics.computeStudyStreak(
            sessions = allSessions,
            dailyGoalMinutes = goalMinutes,
            nowMillis = nowWall
        )

        val pinnedSlots = pinned.mapNotNull { task ->
            val p = projectById[task.projectId] ?: return@mapNotNull null
            WidgetSlotItem(
                projectId = p.id,
                projectTitle = p.title,
                projectColorHex = p.colorHex,
                taskId = task.id,
                taskTitle = task.title
            )
        }

        val resolvedSlots = when {
            pinnedSlots.isNotEmpty() -> pinnedSlots.take(4) to true
            else -> {
                val savedSlots = dao.getAllSavedTasksOnce().take(4).mapNotNull { task ->
                    val p = projectById[task.projectId] ?: return@mapNotNull null
                    WidgetSlotItem(
                        projectId = p.id,
                        projectTitle = p.title,
                        projectColorHex = p.colorHex,
                        taskId = task.id,
                        taskTitle = task.title
                    )
                }
                if (savedSlots.isNotEmpty()) {
                    savedSlots to false
                } else {
                    projects.take(4).map { p ->
                        WidgetSlotItem(
                            projectId = p.id,
                            projectTitle = p.category,
                            projectColorHex = p.colorHex,
                            taskId = null,
                            taskTitle = p.title
                        )
                    } to false
                }
            }
        }

        return WidgetDashboardData(
            todayProductiveSeconds = streak.todayProductiveSeconds,
            dailyGoalMinutes = streak.dailyGoalMinutes,
            streakDays = streak.currentStreakDays,
            slots = resolvedSlots.first,
            usingPinnedTasks = resolvedSlots.second
        )
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        widgetId: Int,
        state: ActiveTimerState,
        dashboard: WidgetDashboardData?,
        options: Bundle?,
        nowWall: Long
    ) {
        val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120) ?: 120
        val isExpanded = minHeightDp >= EXPANDED_HEIGHT_THRESHOLD_DP
        val layoutRes = if (isExpanded) R.layout.widget_time_tracker_expanded else R.layout.widget_time_tracker
        val views = RemoteViews(context.packageName, layoutRes)

        val quickLogPendingIntent = quickLogPendingIntent(context, widgetId)
        views.setOnClickPendingIntent(R.id.widget_root, quickLogPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_idle_header, quickLogPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_header, quickLogPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_btn_menu, quickLogPendingIntent)
        if (isExpanded) {
            views.setOnClickPendingIntent(R.id.widget_btn_idle_menu, quickLogPendingIntent)
        }

        val todayText = formatCompactDuration(dashboard?.todayProductiveSeconds ?: 0L)
        val goalText = formatGoalHours(dashboard?.dailyGoalMinutes ?: TimeTrackerPrefs.getDailyGoalMinutes(context))
        val progressPercent = if (dashboard != null && dashboard.dailyGoalMinutes > 0) {
            ((dashboard.todayProductiveSeconds.toDouble() / (dashboard.dailyGoalMinutes * 60.0)) * 100.0)
                .toInt()
                .coerceIn(0, 100)
        } else 0

        if (!state.isActive) {
            views.setViewVisibility(R.id.widget_idle_container, View.VISIBLE)
            views.setViewVisibility(R.id.widget_active_container, View.GONE)

            val idleSummary = if (isExpanded) {
                "Today: $todayText / $goalText • Tap task to start"
            } else {
                "Today: $todayText / $goalText"
            }
            views.setTextViewText(R.id.widget_idle_summary, idleSummary)
            views.setOnClickPendingIntent(
                R.id.widget_btn_start_pinned,
                broadcastPendingIntent(context, ACTION_START_PINNED, REQ_START + widgetId * 10)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_start_pomo,
                broadcastPendingIntent(context, ACTION_START_POMO, REQ_POMO + widgetId * 10)
            )
        } else {
            views.setViewVisibility(R.id.widget_idle_container, View.GONE)
            views.setViewVisibility(R.id.widget_active_container, View.VISIBLE)

            val taskTitle = state.taskTitle.ifBlank { state.projectTitle.ifBlank { "Focus Session" } }
            val projectPart = state.projectTitle.ifBlank { "Research" }
            val subText = when (state.status) {
                TimerStatus.FOCUSING -> if (state.mode == TimerMode.POMODORO) {
                    "$projectPart • C${state.pomodoroCycle}"
                } else {
                    projectPart
                }
                TimerStatus.POMODORO_BREAK -> "Break • Cycle ${state.pomodoroCycle}"
                TimerStatus.DISTRACTION -> "Distraction: ${state.distractionReason?.takeIf { it.isNotBlank() } ?: "Idle"}"
                TimerStatus.PAUSED -> if (state.isAwaitingTransition) {
                    if (state.isPomodoroBreak) "Break finished" else "Focus finished"
                } else {
                    "$projectPart • ${state.pauseReason ?: "Paused"}"
                }
                TimerStatus.IDLE -> ""
            }

            views.setTextViewText(R.id.widget_title, taskTitle)
            views.setTextViewText(R.id.widget_subtitle, subText)

            val dotRes = when (state.status) {
                TimerStatus.FOCUSING, TimerStatus.POMODORO_BREAK -> R.drawable.widget_dot_emerald
                TimerStatus.PAUSED -> R.drawable.widget_dot_amber
                TimerStatus.DISTRACTION -> R.drawable.widget_dot_rose
                TimerStatus.IDLE -> R.drawable.widget_dot_slate
            }
            views.setImageViewResource(R.id.widget_status_dot, dotRes)

            bindChronometer(views, state, nowWall)

            // Action pills
            when {
                state.isAwaitingTransition -> {
                    views.setTextViewText(R.id.widget_btn_toggle, "Open")
                    views.setInt(R.id.widget_btn_toggle, "setBackgroundResource", R.drawable.widget_pill_emerald)
                    views.setTextColor(R.id.widget_btn_toggle, Color.parseColor("#052E16"))
                    views.setOnClickPendingIntent(R.id.widget_btn_toggle, quickLogPendingIntent)
                }
                state.status == TimerStatus.FOCUSING || state.status == TimerStatus.POMODORO_BREAK -> {
                    views.setTextViewText(R.id.widget_btn_toggle, context.getString(R.string.time_tracker_action_pause))
                    views.setInt(R.id.widget_btn_toggle, "setBackgroundResource", R.drawable.widget_pill_amber)
                    views.setTextColor(R.id.widget_btn_toggle, Color.parseColor("#451A03"))
                    views.setOnClickPendingIntent(
                        R.id.widget_btn_toggle,
                        broadcastPendingIntent(context, ACTION_TOGGLE_PAUSE, REQ_TOGGLE + widgetId * 10)
                    )
                }
                state.status == TimerStatus.DISTRACTION -> {
                    views.setTextViewText(R.id.widget_btn_toggle, "Focus")
                    views.setInt(R.id.widget_btn_toggle, "setBackgroundResource", R.drawable.widget_pill_emerald)
                    views.setTextColor(R.id.widget_btn_toggle, Color.parseColor("#052E16"))
                    views.setOnClickPendingIntent(
                        R.id.widget_btn_toggle,
                        broadcastPendingIntent(context, ACTION_TOGGLE_PAUSE, REQ_TOGGLE + widgetId * 10)
                    )
                }
                else -> {
                    views.setTextViewText(R.id.widget_btn_toggle, context.getString(R.string.time_tracker_action_resume))
                    views.setInt(R.id.widget_btn_toggle, "setBackgroundResource", R.drawable.widget_pill_emerald)
                    views.setTextColor(R.id.widget_btn_toggle, Color.parseColor("#052E16"))
                    views.setOnClickPendingIntent(
                        R.id.widget_btn_toggle,
                        broadcastPendingIntent(context, ACTION_TOGGLE_PAUSE, REQ_TOGGLE + widgetId * 10)
                    )
                }
            }

            // Distraction button switches to distraction (or back to focus if already distracted)
            val distractVisible = !state.isAwaitingTransition && state.status != TimerStatus.DISTRACTION
            views.setViewVisibility(R.id.widget_btn_distract, if (distractVisible) View.VISIBLE else View.GONE)
            views.setOnClickPendingIntent(
                R.id.widget_btn_distract,
                broadcastPendingIntent(context, ACTION_DISTRACT, REQ_DISTRACT + widgetId * 10)
            )

            // Stop button commits >=5s and returns widget cleanly to idle
            views.setOnClickPendingIntent(
                R.id.widget_btn_stop,
                broadcastPendingIntent(context, ACTION_STOP, REQ_STOP + widgetId * 10)
            )
        }

        if (isExpanded) {
            views.setTextViewText(R.id.widget_today_label, "Today: $todayText / $goalText")
            views.setProgressBar(R.id.widget_goal_progress, 100, progressPercent, false)
            val streakDays = dashboard?.streakDays ?: 0
            if (streakDays > 0) {
                views.setViewVisibility(R.id.widget_streak_label, View.VISIBLE)
                views.setTextViewText(R.id.widget_streak_label, "\uD83D\uDD25 ${streakDays}d")
            } else {
                views.setViewVisibility(R.id.widget_streak_label, View.GONE)
            }

            val maxSlots = if (minHeightDp >= TALL_HEIGHT_THRESHOLD_DP) 4 else 2
            bindTaskSlots(context, views, widgetId, dashboard, state, maxSlots)
        }

        appWidgetManager.updateAppWidget(widgetId, views)
    }

    private fun bindChronometer(views: RemoteViews, state: ActiveTimerState, nowWall: Long) {
        val isRunningLive = state.status.isRunningState && !state.isAwaitingTransition
        if (isRunningLive) {
            views.setViewVisibility(R.id.widget_chronometer, View.VISIBLE)
            views.setViewVisibility(R.id.widget_frozen_time, View.GONE)
            views.setViewVisibility(R.id.widget_state_badge, View.GONE)

            val realtimeNow = SystemClock.elapsedRealtime()
            val chronoColor = if (state.status == TimerStatus.DISTRACTION) {
                Color.parseColor("#FB7185")
            } else {
                Color.parseColor("#34D399")
            }
            views.setTextColor(R.id.widget_chronometer, chronoColor)

            if (state.isCountDownDisplay && state.targetDurationMillis > 0L) {
                val remainingMs = state.remainingMillis(nowWall)
                views.setChronometer(R.id.widget_chronometer, realtimeNow + remainingMs, null, true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    views.setChronometerCountDown(R.id.widget_chronometer, true)
                }
            } else {
                val elapsedMs = state.elapsedMillis(nowWall)
                views.setChronometer(R.id.widget_chronometer, realtimeNow - elapsedMs, null, true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    views.setChronometerCountDown(R.id.widget_chronometer, false)
                }
            }
        } else {
            // Stop chronometer and render exact frozen clock + warm amber Paused badge
            views.setChronometer(R.id.widget_chronometer, SystemClock.elapsedRealtime(), null, false)
            views.setViewVisibility(R.id.widget_chronometer, View.GONE)
            views.setViewVisibility(R.id.widget_frozen_time, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_frozen_time,
                TimeTrackerStateHolder.formatElapsed(state.displayElapsedSeconds(nowWall))
            )
            views.setTextColor(R.id.widget_frozen_time, Color.parseColor("#FBBF24"))
            views.setViewVisibility(R.id.widget_state_badge, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_state_badge,
                if (state.isAwaitingTransition) "Done" else contextLabelPaused
            )
        }
    }

    private fun bindTaskSlots(
        context: Context,
        views: RemoteViews,
        widgetId: Int,
        dashboard: WidgetDashboardData?,
        state: ActiveTimerState,
        maxSlots: Int
    ) {
        val slots = dashboard?.slots.orEmpty().take(maxSlots)
        val slotRowIds = intArrayOf(R.id.widget_slot_0, R.id.widget_slot_1, R.id.widget_slot_2, R.id.widget_slot_3)
        val slotDotIds = intArrayOf(R.id.widget_slot_dot_0, R.id.widget_slot_dot_1, R.id.widget_slot_dot_2, R.id.widget_slot_dot_3)
        val slotTitleIds = intArrayOf(R.id.widget_slot_title_0, R.id.widget_slot_title_1, R.id.widget_slot_title_2, R.id.widget_slot_title_3)
        val slotSubIds = intArrayOf(R.id.widget_slot_sub_0, R.id.widget_slot_sub_1, R.id.widget_slot_sub_2, R.id.widget_slot_sub_3)

        if (slots.isEmpty()) {
            views.setViewVisibility(R.id.widget_slots_header, View.GONE)
            views.setViewVisibility(R.id.widget_slots_empty, View.VISIBLE)
            for (id in slotRowIds) views.setViewVisibility(id, View.GONE)
            return
        }

        views.setViewVisibility(R.id.widget_slots_empty, View.GONE)
        views.setViewVisibility(R.id.widget_slots_header, View.VISIBLE)
        views.setTextViewText(
            R.id.widget_slots_header,
            if (dashboard?.usingPinnedTasks == true) "PINNED TASKS" else "QUICK START"
        )

        for (i in slotRowIds.indices) {
            val item = slots.getOrNull(i)
            if (item == null) {
                views.setViewVisibility(slotRowIds[i], View.GONE)
                continue
            }
            views.setViewVisibility(slotRowIds[i], View.VISIBLE)
            views.setTextViewText(slotTitleIds[i], item.taskTitle)
            views.setTextViewText(slotSubIds[i], item.projectTitle)

            val isCurrentActive = state.isActive &&
                state.projectId == item.projectId &&
                state.taskId == item.taskId
            views.setImageViewResource(
                slotDotIds[i],
                when {
                    isCurrentActive && state.status == TimerStatus.PAUSED -> R.drawable.widget_dot_amber
                    isCurrentActive && state.status == TimerStatus.DISTRACTION -> R.drawable.widget_dot_rose
                    isCurrentActive -> R.drawable.widget_dot_emerald
                    else -> R.drawable.widget_dot_slate
                }
            )

            val slotIntent = Intent(context, TimeTrackerWidgetProvider::class.java).apply {
                action = ACTION_START_SLOT
                putExtra(EXTRA_PROJECT_ID, item.projectId)
                putExtra(EXTRA_PROJECT_TITLE, item.projectTitle)
                putExtra(EXTRA_PROJECT_COLOR, item.projectColorHex)
                if (item.taskId != null && item.taskId > 0L) {
                    putExtra(EXTRA_TASK_ID, item.taskId)
                }
                putExtra(EXTRA_TASK_TITLE, item.taskTitle)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                REQ_SLOT_BASE + widgetId * 20 + i,
                slotIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(slotRowIds[i], pi)
        }
    }

    private fun quickLogPendingIntent(context: Context, widgetId: Int): PendingIntent {
        val quickLogIntent = Intent(context, QuickLogActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQ_OPEN_QUICK_LOG + widgetId,
            quickLogIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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

    private fun formatCompactDuration(seconds: Long): String {
        val totalMinutes = (seconds.coerceAtLeast(0L) / 60L).toInt()
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    private fun formatGoalHours(goalMinutes: Int): String {
        val h = goalMinutes / 60
        val m = goalMinutes % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    companion object {
        const val ACTION_START_PINNED = "com.example.action.WIDGET_START_PINNED"
        const val ACTION_START_POMO = "com.example.action.WIDGET_START_POMO"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.WIDGET_TOGGLE_PAUSE"
        const val ACTION_DISTRACT = "com.example.action.WIDGET_DISTRACT"
        const val ACTION_STOP = "com.example.action.WIDGET_STOP"
        const val ACTION_START_SLOT = "com.example.action.WIDGET_START_SLOT"

        const val EXTRA_PROJECT_ID = "extra_project_id"
        const val EXTRA_PROJECT_TITLE = "extra_project_title"
        const val EXTRA_PROJECT_COLOR = "extra_project_color"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TASK_TITLE = "extra_task_title"

        private const val EXPANDED_HEIGHT_THRESHOLD_DP = 110
        private const val TALL_HEIGHT_THRESHOLD_DP = 175
        private const val contextLabelPaused = "Paused"

        private const val REQ_OPEN_QUICK_LOG = 4400
        private const val REQ_START = 4500
        private const val REQ_POMO = 4600
        private const val REQ_TOGGLE = 4700
        private const val REQ_DISTRACT = 4800
        private const val REQ_STOP = 4900
        private const val REQ_SLOT_BASE = 5000
    }
}
