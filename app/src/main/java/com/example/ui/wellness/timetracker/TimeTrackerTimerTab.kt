package com.example.ui.wellness.timetracker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.wellness.timetracker.analytics.StudyStreakSummary
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.SavedTaskEntity
import com.example.ui.wellness.timetracker.data.TimeSessionEntity
import com.example.ui.wellness.timetracker.service.ActiveTimerState
import com.example.ui.wellness.timetracker.service.DEFAULT_POMODORO_PRESETS
import com.example.ui.wellness.timetracker.service.TimerMode
import com.example.ui.wellness.timetracker.service.TimerPhase

@Composable
internal fun TimeTrackerTimerTab(
    uiState: TimeTrackerUiState,
    onStartProjectOrTask: (ResearchProjectEntity, SavedTaskEntity?) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onStartPomodoroBreak: () -> Unit,
    onStartNextPomodoroFocus: () -> Unit,
    onSelectMode: (TimerMode) -> Unit,
    onSelectPomodoroPreset: (Int, Int) -> Unit,
    onOpenCustomPomodoro: () -> Unit,
    onSelectCountdownMinutes: (Int) -> Unit,
    onOpenCustomCountdown: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenDailyGoalDialog: () -> Unit,
    onOpenDistractionPicker: () -> Unit,
    onOpenProjectSwitcher: () -> Unit,
    onOpenManualLog: () -> Unit,
    onEditSession: (TimeSessionEntity) -> Unit,
    onTogglePinTask: (SavedTaskEntity) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onOpenAddTask: () -> Unit
) {
    val activeProjects = uiState.projects.filterNot { it.isCompleted }
    val selectableProjects = if (activeProjects.isNotEmpty()) activeProjects else uiState.projects
    val projectMap = uiState.projects.associateBy { it.id }
    val taskMap = uiState.savedTasks.associateBy { it.id }
    val quickPickTasks = if (uiState.pinnedTasks.isNotEmpty()) {
        uiState.pinnedTasks
    } else {
        uiState.savedTasks.take(6)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("time_tracker_timer_tab_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Daily Focus Goal & Study Streak Bar
        item {
            DailyGoalStreakCard(
                summary = uiState.streakSummary,
                onTapGoal = onOpenDailyGoalDialog
            )
        }

        // 1. Dark Navy Multi-Mode Hero Timer Card (Stopwatch | Pomodoro | Countdown)
        item {
            HeroTimerCard(
                timer = uiState.activeTimer,
                config = uiState.timerConfig,
                defaultProject = selectableProjects.firstOrNull(),
                defaultTask = quickPickTasks.firstOrNull(),
                hasProjects = uiState.projects.isNotEmpty(),
                todayProductiveSeconds = uiState.todayEfficiency.productiveSeconds,
                todayWastedSeconds = uiState.todayEfficiency.wastedSeconds,
                onSelectMode = onSelectMode,
                onSelectPomodoroPreset = onSelectPomodoroPreset,
                onOpenCustomPomodoro = onOpenCustomPomodoro,
                onSelectCountdownMinutes = onSelectCountdownMinutes,
                onOpenCustomCountdown = onOpenCustomCountdown,
                onToggleMute = onToggleMute,
                onOpenProjectSwitcher = {
                    if (uiState.projects.isNotEmpty()) onOpenProjectSwitcher() else onOpenAddTask()
                },
                onStart = {
                    val task = quickPickTasks.firstOrNull()
                    val project = task?.let { projectMap[it.projectId] } ?: selectableProjects.firstOrNull()
                    if (project != null) {
                        onStartProjectOrTask(project, task)
                    } else {
                        onOpenAddTask()
                    }
                },
                onPause = onPause,
                onResume = onResume,
                onStop = onStop,
                onStartPomodoroBreak = onStartPomodoroBreak,
                onStartNextPomodoroFocus = onStartNextPomodoroFocus,
                onLogDistraction = onOpenDistractionPicker
            )
        }

        // 1b. Horizontal 1-Tap Project Switcher Chips
        if (selectableProjects.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Switch Project",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "1-tap switch",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectableProjects.forEach { project ->
                            val isActiveThis = uiState.activeTimer.isActive &&
                                uiState.activeTimer.projectId == project.id
                            val dotColor = parseProjectColor(project.colorHex)
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (isActiveThis) {
                                    dotColor.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    if (isActiveThis) 1.5.dp else 1.dp,
                                    if (isActiveThis) dotColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { onStartProjectOrTask(project, null) }
                                    .testTag("switch_project_chip_${project.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Text(
                                        text = project.title,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isActiveThis) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isActiveThis) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Horizontal Quick-Pick Chips of Pinned / Saved Tasks
        if (quickPickTasks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (uiState.pinnedTasks.isNotEmpty()) "Quick-Start Pinned Tasks" else "Quick-Start Tasks",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "1-tap switch",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickPickTasks.forEach { task ->
                            val project = projectMap[task.projectId] ?: return@forEach
                            val isActiveThis = uiState.activeTimer.isActive &&
                                uiState.activeTimer.taskId == task.id
                            val dotColor = parseProjectColor(project.colorHex)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isActiveThis) {
                                    TimeTrackerPalette.PurplePrimary
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isActiveThis) {
                                        TimeTrackerPalette.PurplePrimary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                    }
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onStartProjectOrTask(project, task) }
                                    .testTag("quick_pick_task_${task.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (isActiveThis) Color.White else dotColor)
                                    )
                                    Column {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isActiveThis) Color.White else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = project.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActiveThis) {
                                                Color.White.copy(alpha = 0.85f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Saved Tasks List
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tasks (${uiState.savedTasks.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (uiState.todaySessions.isNotEmpty()) {
                    Text(
                        text = "${uiState.todaySessions.size} sessions today",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (uiState.savedTasks.isEmpty()) {
            item {
                EmptyTimeTrackerCard(
                    title = if (uiState.projects.isEmpty()) "No projects or tasks yet" else "No saved tasks yet",
                    subtitle = if (uiState.projects.isEmpty()) {
                        "Tap + Add Task to create your first research project and start tracking focused hours."
                    } else {
                        "Tap + Add Task to add reusable tasks and pin favorites for 1-tap logging."
                    }
                )
            }
        } else {
            items(uiState.savedTasks, key = { "task_${it.id}" }) { task ->
                val project = projectMap[task.projectId]
                val isActive = uiState.activeTimer.isActive && uiState.activeTimer.taskId == task.id
                SavedTaskRowCard(
                    task = task,
                    project = project,
                    isActive = isActive,
                    onStart = {
                        if (project != null) onStartProjectOrTask(project, task)
                    },
                    onTogglePin = { onTogglePinTask(task) }
                )
            }
        }

        // 4. Today's Session Log Header + Manual Time Entry
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Today's Activity",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (uiState.projects.isNotEmpty()) {
                    TextButton(
                        onClick = onOpenManualLog,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("log_manual_time_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = TimeTrackerPalette.PurplePrimary
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Log Manual Time",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = TimeTrackerPalette.PurplePrimary
                        )
                    }
                }
            }
        }
        if (uiState.todaySessions.isNotEmpty()) {
            items(uiState.todaySessions.take(15), key = { "session_${it.id}" }) { session ->
                TodaySessionRow(
                    session = session,
                    project = projectMap[session.projectId],
                    task = session.taskId?.let { taskMap[it] },
                    onEdit = { onEditSession(session) },
                    onDelete = { onDeleteSession(session.id) }
                )
            }
        } else if (uiState.projects.isNotEmpty()) {
            item {
                Text(
                    text = "No sessions logged today. Start the timer or tap + Log Manual Time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DailyGoalStreakCard(
    summary: StudyStreakSummary,
    onTapGoal: () -> Unit
) {
    val goalHours = summary.dailyGoalMinutes / 60
    val goalMinutes = summary.dailyGoalMinutes % 60
    val goalText = if (goalMinutes > 0) "${goalHours}h ${goalMinutes}m" else "${goalHours}h 00m"
    val todayText = formatCompactDuration(summary.todayProductiveSeconds)
    val barColor = if (summary.isTodayGoalMet) TimeTrackerPalette.Emerald else TimeTrackerPalette.PurplePrimary

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onTapGoal)
            .testTag("daily_goal_streak_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Today: $todayText / $goalText",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (summary.currentStreakDays > 0) {
                        TimeTrackerPalette.Amber.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocalFireDepartment,
                            contentDescription = "Study streak",
                            tint = if (summary.currentStreakDays > 0) TimeTrackerPalette.Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (summary.currentStreakDays > 0) {
                                "${summary.currentStreakDays}-day streak"
                            } else {
                                "0-day streak"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (summary.currentStreakDays > 0) Color(0xFFB45309) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { summary.goalProgress },
                color = barColor,
                trackColor = barColor.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }
    }
}

@Composable
private fun HeroTimerCard(
    timer: ActiveTimerState,
    config: TimerConfigState,
    defaultProject: ResearchProjectEntity?,
    defaultTask: SavedTaskEntity?,
    hasProjects: Boolean,
    todayProductiveSeconds: Long,
    todayWastedSeconds: Long,
    onSelectMode: (TimerMode) -> Unit,
    onSelectPomodoroPreset: (Int, Int) -> Unit,
    onOpenCustomPomodoro: () -> Unit,
    onSelectCountdownMinutes: (Int) -> Unit,
    onOpenCustomCountdown: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenProjectSwitcher: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onStartPomodoroBreak: () -> Unit,
    onStartNextPomodoroFocus: () -> Unit,
    onLogDistraction: () -> Unit
) {
    val effectiveMode = if (timer.isActive) timer.mode else config.selectedMode

    val (statusLabel, badgeBg, badgeFg) = when {
        timer.isAwaitingTransition && timer.isPomodoroBreak ->
            Triple("CYCLE ${timer.pomodoroCycle} • BREAK DONE", TimeTrackerPalette.EmeraldDeep, TimeTrackerPalette.Emerald)
        timer.isAwaitingTransition ->
            Triple("CYCLE ${timer.pomodoroCycle} • FOCUS DONE", TimeTrackerPalette.EmeraldDeep, TimeTrackerPalette.Emerald)
        timer.phase == TimerPhase.RUNNING && timer.isPomodoroBreak ->
            Triple("CYCLE ${timer.pomodoroCycle} • BREAK", TimeTrackerPalette.PurplePrimary.copy(alpha = 0.35f), Color(0xFFD8B4FE))
        timer.phase == TimerPhase.RUNNING && timer.mode == TimerMode.POMODORO ->
            Triple("CYCLE ${timer.pomodoroCycle} • FOCUS", TimeTrackerPalette.EmeraldDeep, TimeTrackerPalette.Emerald)
        timer.phase == TimerPhase.RUNNING && timer.mode == TimerMode.COUNTDOWN ->
            Triple("COUNTDOWN RUNNING", TimeTrackerPalette.EmeraldDeep, TimeTrackerPalette.Emerald)
        timer.phase == TimerPhase.RUNNING ->
            Triple("FOCUS IN PROGRESS", TimeTrackerPalette.EmeraldDeep, TimeTrackerPalette.Emerald)
        timer.phase == TimerPhase.PAUSED ->
            Triple("PAUSED • ${(timer.pauseReason ?: "BREAK").uppercase()}", TimeTrackerPalette.AmberDeep, TimeTrackerPalette.Amber)
        timer.phase == TimerPhase.DISTRACTION ->
            Triple("WASTED • ${(timer.pauseReason ?: "DISTRACTION").uppercase()}", TimeTrackerPalette.RoseDeep, TimeTrackerPalette.Rose)
        else ->
            Triple(
                when (config.selectedMode) {
                    TimerMode.STOPWATCH -> "READY TO FOCUS"
                    TimerMode.POMODORO -> "POMODORO • ${config.pomodoroFocusMinutes}/${config.pomodoroBreakMinutes}M"
                    TimerMode.COUNTDOWN -> "TARGET • ${config.countdownTargetMinutes}M"
                },
                TimeTrackerPalette.HeroBorder,
                TimeTrackerPalette.HeroMuted
            )
    }

    val clockColor = when {
        timer.isAwaitingTransition -> TimeTrackerPalette.Emerald
        timer.phase == TimerPhase.RUNNING && timer.isPomodoroBreak -> Color(0xFFC4B5FD)
        timer.phase == TimerPhase.RUNNING -> TimeTrackerPalette.Emerald
        timer.phase == TimerPhase.PAUSED -> TimeTrackerPalette.Amber
        timer.phase == TimerPhase.DISTRACTION -> TimeTrackerPalette.Rose
        else -> Color.White
    }

    val displayedSeconds = when {
        timer.isActive -> timer.displayElapsedSeconds
        config.selectedMode == TimerMode.POMODORO -> config.pomodoroFocusMinutes * 60L
        config.selectedMode == TimerMode.COUNTDOWN -> config.countdownTargetMinutes * 60L
        else -> 0L
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(20.dp))
            .testTag("hero_timer_card"),
        colors = CardDefaults.cardColors(containerColor = TimeTrackerPalette.HeroNavy),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Sleek 3-segment mode switcher: Stopwatch | Pomodoro | Countdown
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TimeTrackerPalette.HeroSurface,
                border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("timer_mode_switcher")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    TimerMode.entries.forEach { mode ->
                        val selected = effectiveMode == mode
                        val enabled = !timer.isActive
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) TimeTrackerPalette.PurpleAccent else Color.Transparent)
                                .clickable(enabled = enabled, role = Role.Tab) { onSelectMode(mode) }
                                .padding(horizontal = 4.dp)
                                .testTag("timer_mode_${mode.name}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = when {
                                    selected -> Color.White
                                    enabled -> TimeTrackerPalette.HeroMuted
                                    else -> TimeTrackerPalette.HeroMuted.copy(alpha = 0.45f)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Top Status Row + Mute toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(20.dp), color = badgeBg) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(badgeFg)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = badgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Today ${formatCompactDuration(todayProductiveSeconds)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = TimeTrackerPalette.HeroMuted
                    )
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier.testTag("hero_mute_toggle_btn")
                    ) {
                        Icon(
                            imageVector = if (config.isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = if (config.isMuted) "Unmute timer alert" else "Mute timer alert",
                            tint = if (config.isMuted) TimeTrackerPalette.HeroMuted else TimeTrackerPalette.Emerald,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Preset chips when idle in Pomodoro or Countdown
            if (!timer.isActive && config.selectedMode == TimerMode.POMODORO) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DEFAULT_POMODORO_PRESETS.forEach { preset ->
                        val isSelected = config.pomodoroFocusMinutes == preset.focusMinutes &&
                            config.pomodoroBreakMinutes == preset.breakMinutes
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) TimeTrackerPalette.PurplePrimary.copy(alpha = 0.35f) else TimeTrackerPalette.HeroSurface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) TimeTrackerPalette.PurpleAccent else TimeTrackerPalette.HeroBorder
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectPomodoroPreset(preset.focusMinutes, preset.breakMinutes) }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = Color.White
                                )
                                Text(
                                    text = preset.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TimeTrackerPalette.HeroMuted
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TimeTrackerPalette.HeroSurface,
                        border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenCustomPomodoro)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = TimeTrackerPalette.HeroMuted, modifier = Modifier.size(15.dp))
                            Text("Custom", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }
                }
            } else if (!timer.isActive && config.selectedMode == TimerMode.COUNTDOWN) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h", 120 to "2h").forEach { (mins, label) ->
                        val isSelected = config.countdownTargetMinutes == mins
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) TimeTrackerPalette.PurplePrimary.copy(alpha = 0.35f) else TimeTrackerPalette.HeroSurface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) TimeTrackerPalette.PurpleAccent else TimeTrackerPalette.HeroBorder
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectCountdownMinutes(mins) }
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TimeTrackerPalette.HeroSurface,
                        border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenCustomCountdown)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = TimeTrackerPalette.HeroMuted, modifier = Modifier.size(15.dp))
                            Text("Custom", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Tappable Active Task / Project Pill with dropdown chevron
            val activeHeadline = when {
                timer.isActive -> timer.taskTitle.ifBlank { timer.projectTitle }
                defaultTask != null -> defaultTask.title
                defaultProject != null -> defaultProject.title
                else -> "Create a project to begin"
            }
            val dotColor = parseProjectColor(
                when {
                    timer.isActive -> timer.projectColorHex
                    defaultProject != null -> defaultProject.colorHex
                    else -> "#7C3AED"
                }
            )
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = TimeTrackerPalette.HeroSurface,
                border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onOpenProjectSwitcher)
                    .testTag("hero_project_switcher_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = activeHeadline,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = if (timer.isActive || hasProjects) 1f else 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasProjects) {
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Switch project or task",
                            tint = TimeTrackerPalette.HeroMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            if (timer.isActive && timer.projectTitle.isNotBlank() && timer.projectTitle != timer.taskTitle) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = timer.projectTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TimeTrackerPalette.HeroMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(8.dp))

            // Crisp Large Digital Clock with tabular figures
            Text(
                text = formatDigitalClock(displayedSeconds),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = clockColor,
                modifier = Modifier.testTag("hero_timer_clock")
            )

            if (todayWastedSeconds > 0L) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Logged idle/wasted today: ${formatCompactDuration(todayWastedSeconds)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = TimeTrackerPalette.Rose.copy(alpha = 0.85f)
                )
            }

            Spacer(Modifier.height(14.dp))

            // Primary Controls Row (handles Start / Pause / Resume / Start Break / Next Focus + Stop)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val primaryText = when {
                    timer.isAwaitingTransition && timer.isPomodoroBreak -> "Next Focus (${timer.pomodoroFocusMinutes}m)"
                    timer.isAwaitingTransition -> "Start Break (${timer.pomodoroBreakMinutes}m)"
                    timer.phase == TimerPhase.IDLE -> if (defaultProject != null) "Start Focus" else "Create Project"
                    timer.phase == TimerPhase.RUNNING -> "Pause"
                    else -> "Resume"
                }
                val primaryColor = when {
                    timer.isAwaitingTransition -> TimeTrackerPalette.Emerald
                    timer.phase == TimerPhase.RUNNING -> TimeTrackerPalette.Amber
                    else -> TimeTrackerPalette.Emerald
                }
                val primaryIcon = when {
                    timer.isAwaitingTransition -> Icons.Default.PlayArrow
                    timer.phase == TimerPhase.RUNNING -> Icons.Default.Pause
                    else -> Icons.Default.PlayArrow
                }

                Button(
                    onClick = {
                        when {
                            timer.isAwaitingTransition && timer.isPomodoroBreak -> onStartNextPomodoroFocus()
                            timer.isAwaitingTransition -> onStartPomodoroBreak()
                            timer.phase == TimerPhase.IDLE -> onStart()
                            timer.phase == TimerPhase.RUNNING -> onPause()
                            else -> onResume()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primaryColor,
                        contentColor = Color(0xFF052E16)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("hero_timer_primary_btn")
                ) {
                    Icon(primaryIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = primaryText,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }

                if (timer.isActive) {
                    FilledTonalButton(
                        onClick = onStop,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = TimeTrackerPalette.HeroSurface,
                            contentColor = TimeTrackerPalette.Rose
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hero_timer_stop_btn")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop session", modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            // Quick "Log Distraction / Idle" Chip
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (timer.isWastedTime) {
                    TimeTrackerPalette.Rose.copy(alpha = 0.22f)
                } else {
                    TimeTrackerPalette.HeroSurface
                },
                border = BorderStroke(
                    1.dp,
                    if (timer.isWastedTime) TimeTrackerPalette.Rose else TimeTrackerPalette.HeroBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = timer.isActive, onClick = onLogDistraction)
                    .testTag("hero_log_distraction_chip")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = if (timer.isActive) TimeTrackerPalette.Rose else TimeTrackerPalette.HeroMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (timer.isWastedTime) {
                            "Tracking Wasted Time: ${timer.pauseReason ?: "Distraction"} (tap to change)"
                        } else {
                            "Log Distraction / Idle"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (timer.isActive) Color.White else TimeTrackerPalette.HeroMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedTaskRowCard(
    task: SavedTaskEntity,
    project: ResearchProjectEntity?,
    isActive: Boolean,
    onStart: () -> Unit,
    onTogglePin: () -> Unit
) {
    val accent = project?.let { parseProjectColor(it.colorHex) } ?: TimeTrackerPalette.PurpleAccent
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isActive) TimeTrackerPalette.Emerald else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_task_card_${task.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accent)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = project?.title ?: "Unlinked project",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    task.estimatedMinutes?.let { mins ->
                        Text(
                            text = "• ${mins}m est.",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.testTag("task_pin_btn_${task.id}")
            ) {
                Icon(
                    imageVector = if (task.isPinnedForQuickAccess) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (task.isPinnedForQuickAccess) "Unpin task" else "Pin for Quick-Log",
                    tint = if (task.isPinnedForQuickAccess) TimeTrackerPalette.PurplePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onStart,
                modifier = Modifier.testTag("task_start_btn_${task.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isActive) TimeTrackerPalette.Emerald else TimeTrackerPalette.Emerald.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Start ${task.title}",
                        tint = if (isActive) Color.White else TimeTrackerPalette.Emerald,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TodaySessionRow(
    session: TimeSessionEntity,
    project: ResearchProjectEntity?,
    task: SavedTaskEntity?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val hasDistinctTask = task != null && task.title != project?.title
    val headline = when {
        session.isWastedTime -> "Wasted: ${session.pauseReason ?: "Distraction"}"
        hasDistinctTask -> task!!.title
        else -> project?.title ?: "Focus Session"
    }
    val secondaryLabel = when {
        session.isWastedTime -> project?.title ?: "General"
        hasDistinctTask -> project?.title ?: ""
        else -> project?.category ?: "Focus"
    }
    val timeRange = "${formatTimeOfDay(session.startTimeMillis)}–${formatTimeOfDay(session.endTimeMillis)}"
    val subtitleText = buildString {
        append(timeRange)
        if (secondaryLabel.isNotBlank()) {
            append(" • ")
            append(secondaryLabel)
        }
        session.note?.takeIf { it.isNotBlank() }?.let { note ->
            append(" • ")
            append(note)
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onEdit)
            .testTag("session_row_${session.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(
                        if (session.isWastedTime) TimeTrackerPalette.Rose.copy(alpha = 0.14f)
                        else TimeTrackerPalette.Emerald.copy(alpha = 0.14f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (session.isWastedTime) Icons.Outlined.WarningAmber else Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = if (session.isWastedTime) TimeTrackerPalette.Rose else TimeTrackerPalette.Emerald,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = formatCompactDuration(session.durationSeconds),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = if (session.isWastedTime) TimeTrackerPalette.Rose else TimeTrackerPalette.Emerald
            )
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete session",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun EmptyTimeTrackerCard(
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
