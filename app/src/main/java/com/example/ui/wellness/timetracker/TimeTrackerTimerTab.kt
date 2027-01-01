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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.SavedTaskEntity
import com.example.ui.wellness.timetracker.data.TimeSessionEntity
import com.example.ui.wellness.timetracker.service.ActiveTimerState
import com.example.ui.wellness.timetracker.service.TimerPhase

@Composable
internal fun TimeTrackerTimerTab(
    uiState: TimeTrackerUiState,
    onStartProjectOrTask: (ResearchProjectEntity, SavedTaskEntity?) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onOpenDistractionPicker: () -> Unit,
    onTogglePinTask: (SavedTaskEntity) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onOpenAddTask: () -> Unit
) {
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
        // 1. Dark Navy Hero Timer Card
        item {
            HeroTimerCard(
                timer = uiState.activeTimer,
                defaultProject = uiState.projects.firstOrNull(),
                defaultTask = quickPickTasks.firstOrNull(),
                todayProductiveSeconds = uiState.todayEfficiency.productiveSeconds,
                todayWastedSeconds = uiState.todayEfficiency.wastedSeconds,
                onStart = {
                    val task = quickPickTasks.firstOrNull()
                    val project = task?.let { projectMap[it.projectId] } ?: uiState.projects.firstOrNull()
                    if (project != null) {
                        onStartProjectOrTask(project, task)
                    } else {
                        onOpenAddTask()
                    }
                },
                onPause = onPause,
                onResume = onResume,
                onStop = onStop,
                onLogDistraction = onOpenDistractionPicker
            )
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

        // 4. Today's Session Log
        if (uiState.todaySessions.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Today's Activity",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(uiState.todaySessions.take(15), key = { "session_${it.id}" }) { session ->
                TodaySessionRow(
                    session = session,
                    project = projectMap[session.projectId],
                    task = session.taskId?.let { taskMap[it] },
                    onDelete = { onDeleteSession(session.id) }
                )
            }
        }
    }
}

@Composable
private fun HeroTimerCard(
    timer: ActiveTimerState,
    defaultProject: ResearchProjectEntity?,
    defaultTask: SavedTaskEntity?,
    todayProductiveSeconds: Long,
    todayWastedSeconds: Long,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onLogDistraction: () -> Unit
) {
    val (statusLabel, badgeBg, badgeFg) = when (timer.phase) {
        TimerPhase.IDLE -> Triple("READY TO FOCUS", TimeTrackerPalette.HeroBorder, TimeTrackerPalette.HeroMuted)
        TimerPhase.RUNNING -> Triple("FOCUS IN PROGRESS", TimeTrackerPalette.EmeraldDeep, TimeTrackerPalette.Emerald)
        TimerPhase.PAUSED -> Triple("PAUSED • ${(timer.pauseReason ?: "BREAK").uppercase()}", TimeTrackerPalette.AmberDeep, TimeTrackerPalette.Amber)
        TimerPhase.DISTRACTION -> Triple("WASTED • ${(timer.pauseReason ?: "DISTRACTION").uppercase()}", TimeTrackerPalette.RoseDeep, TimeTrackerPalette.Rose)
    }

    val clockColor = when (timer.phase) {
        TimerPhase.RUNNING -> TimeTrackerPalette.Emerald
        TimerPhase.PAUSED -> TimeTrackerPalette.Amber
        TimerPhase.DISTRACTION -> TimeTrackerPalette.Rose
        TimerPhase.IDLE -> Color.White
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
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Status Row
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
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = badgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = "Today ${formatCompactDuration(todayProductiveSeconds)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = TimeTrackerPalette.HeroMuted
                )
            }

            Spacer(Modifier.height(14.dp))

            // Active Task / Project Name
            val activeHeadline = when {
                timer.isActive -> timer.taskTitle.ifBlank { timer.projectTitle }
                defaultTask != null -> "Next: ${defaultTask.title}"
                defaultProject != null -> "Ready: ${defaultProject.title}"
                else -> "Create a project to begin"
            }
            Text(
                text = activeHeadline,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = if (timer.isActive) 1f else 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (timer.isActive && timer.projectTitle.isNotBlank() && timer.projectTitle != timer.taskTitle) {
                Text(
                    text = timer.projectTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TimeTrackerPalette.HeroMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(8.dp))

            // Crisp Large Digital Clock
            Text(
                text = formatDigitalClock(timer.displayElapsedSeconds),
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

            Spacer(Modifier.height(16.dp))

            // Primary Controls Row (Start / Pause / Resume + Stop)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val primaryText = when (timer.phase) {
                    TimerPhase.IDLE -> if (defaultProject != null) "Start Focus" else "Create Project"
                    TimerPhase.RUNNING -> "Pause"
                    TimerPhase.PAUSED, TimerPhase.DISTRACTION -> "Resume"
                }
                val primaryColor = when (timer.phase) {
                    TimerPhase.RUNNING -> TimeTrackerPalette.Amber
                    else -> TimeTrackerPalette.Emerald
                }
                val primaryIcon = when (timer.phase) {
                    TimerPhase.RUNNING -> Icons.Default.Pause
                    else -> Icons.Default.PlayArrow
                }

                Button(
                    onClick = {
                        when (timer.phase) {
                            TimerPhase.IDLE -> onStart()
                            TimerPhase.RUNNING -> onPause()
                            TimerPhase.PAUSED, TimerPhase.DISTRACTION -> onResume()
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
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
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
                    text = if (session.isWastedTime) {
                        "Wasted: ${session.pauseReason ?: "Distraction"}"
                    } else {
                        task?.title ?: project?.title ?: "Focus Session"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatTimeOfDay(session.startTimeMillis)}–${formatTimeOfDay(session.endTimeMillis)} • ${project?.title ?: ""}",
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
