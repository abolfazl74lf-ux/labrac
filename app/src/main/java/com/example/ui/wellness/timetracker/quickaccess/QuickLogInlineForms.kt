package com.example.ui.wellness.timetracker.quickaccess

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.wellness.timetracker.TimeTrackerPalette
import com.example.ui.wellness.timetracker.analytics.StudyStreakSummary
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import com.example.ui.wellness.timetracker.parseProjectColor
import com.example.ui.wellness.timetracker.service.TimerMode

internal enum class QuickLogModePreset(
    val label: String,
    val mode: TimerMode,
    val focusMin: Int,
    val breakMin: Int
) {
    STOPWATCH("Stopwatch", TimerMode.STOPWATCH, 25, 5),
    POMO_25_5("Pomodoro 25/5", TimerMode.POMODORO, 25, 5),
    POMO_50_10("Pomodoro 50/10", TimerMode.POMODORO, 50, 10)
}

internal val QUICK_LOG_DISTRACTION_REASONS: List<String> = listOf(
    TimeTrackerConstants.REASON_DISTRACTION,
    TimeTrackerConstants.REASON_LAB_INTERRUPTION,
    TimeTrackerConstants.REASON_EQUIPMENT_WAIT,
    TimeTrackerConstants.REASON_BREAK
)

internal fun formatQuickDuration(seconds: Long): String {
    val totalMin = (seconds.coerceAtLeast(0L) / 60L).toInt()
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

internal fun formatQuickGoal(goalMinutes: Int): String {
    val h = goalMinutes / 60
    val m = goalMinutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

@Composable
internal fun QuickLogGoalHeader(
    streak: StudyStreakSummary,
    onOpenTracker: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Quick-Log Timer",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (streak.currentStreakDays > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = TimeTrackerPalette.Amber.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, TimeTrackerPalette.Amber.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "\uD83D\uDD25 ${streak.currentStreakDays}d",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFFFCD34D),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "Today: ${formatQuickDuration(streak.todayProductiveSeconds)} / ${formatQuickGoal(streak.dailyGoalMinutes)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = TimeTrackerPalette.HeroMuted
                )
            }

            TextButton(
                onClick = onOpenTracker,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("quick_log_open_tracker_button")
            ) {
                Text(
                    text = "Tracker",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TimeTrackerPalette.Emerald,
                    maxLines = 1
                )
                Spacer(Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open full tracker",
                    tint = TimeTrackerPalette.Emerald,
                    modifier = Modifier.size(14.dp)
                )
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("quick_log_close_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close Quick-Log",
                    tint = TimeTrackerPalette.HeroMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        LinearProgressIndicator(
            progress = { streak.goalProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = TimeTrackerPalette.Emerald,
            trackColor = Color.White.copy(alpha = 0.14f),
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
internal fun QuickLogModeChips(
    selectedPreset: QuickLogModePreset,
    onSelectPreset: (QuickLogModePreset) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        QuickLogModePreset.entries.forEach { preset ->
            val selected = preset == selectedPreset
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) {
                    if (preset.mode == TimerMode.POMODORO) Color(0xFF7C3AED).copy(alpha = 0.35f)
                    else TimeTrackerPalette.Emerald.copy(alpha = 0.22f)
                } else {
                    TimeTrackerPalette.HeroSurface
                },
                border = BorderStroke(
                    1.dp,
                    if (selected) {
                        if (preset.mode == TimerMode.POMODORO) Color(0xFFA78BFA)
                        else TimeTrackerPalette.Emerald
                    } else {
                        TimeTrackerPalette.HeroBorder
                    }
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectPreset(preset) }
                    .testTag("quick_log_mode_${preset.name.lowercase()}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) Color.White else TimeTrackerPalette.HeroMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun QuickLogDistractionDrawer(
    visible: Boolean,
    onSelectReason: (String) -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QUICK_LOG_DISTRACTION_REASONS.forEach { reason ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TimeTrackerPalette.Rose.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, TimeTrackerPalette.Rose.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectReason(reason) }
                        .testTag("quick_log_reason_${reason.lowercase().replace(' ', '_')}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFFFECDD3),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun QuickLogNewTaskForm(
    projects: List<ResearchProjectEntity>,
    onCancel: () -> Unit,
    onCreateTask: (project: ResearchProjectEntity, title: String, pin: Boolean, startNow: Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedProjectId by remember(projects) { mutableStateOf(projects.firstOrNull()?.id) }
    var isPinned by remember { mutableStateOf(true) }
    val selectedProject = projects.firstOrNull { it.id == selectedProjectId } ?: projects.firstOrNull()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = TimeTrackerPalette.HeroSurface,
        border = BorderStroke(1.dp, TimeTrackerPalette.Emerald.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "New Quick Task",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                IconButton(onClick = { isPinned = !isPinned }) {
                    Icon(
                        imageVector = if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (isPinned) "Pinned to widget" else "Pin to widget",
                        tint = if (isPinned) TimeTrackerPalette.Emerald else TimeTrackerPalette.HeroMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (projects.isEmpty()) {
                Text(
                    text = "Create a project in the full tracker first to attach tasks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TimeTrackerPalette.HeroMuted
                )
                TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) {
                    Text("Close", color = TimeTrackerPalette.HeroMuted)
                }
            } else {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("Task name (English or فارسی)", color = TimeTrackerPalette.HeroMuted) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = Color.White,
                        textDirection = TextDirection.Content
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TimeTrackerPalette.Emerald,
                        unfocusedBorderColor = TimeTrackerPalette.HeroBorder,
                        cursorColor = TimeTrackerPalette.Emerald,
                        focusedContainerColor = TimeTrackerPalette.HeroNavy,
                        unfocusedContainerColor = TimeTrackerPalette.HeroNavy
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_log_new_task_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    projects.forEach { proj ->
                        val active = proj.id == selectedProject?.id
                        val dotColor = parseProjectColor(proj.colorHex)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) dotColor.copy(alpha = 0.25f) else TimeTrackerPalette.HeroNavy,
                            border = BorderStroke(
                                1.dp,
                                if (active) dotColor else TimeTrackerPalette.HeroBorder
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedProjectId = proj.id }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Text(
                                    text = proj.title,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        textDirection = TextDirection.Content
                                    ),
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                        modifier = Modifier
                            .weight(0.8f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cancel", color = TimeTrackerPalette.HeroMuted, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            if (selectedProject != null && title.isNotBlank()) {
                                onCreateTask(selectedProject, title.trim(), isPinned, false)
                            }
                        },
                        enabled = title.isNotBlank() && selectedProject != null,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TimeTrackerPalette.HeroNavy,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Save", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            if (selectedProject != null && title.isNotBlank()) {
                                onCreateTask(selectedProject, title.trim(), isPinned, true)
                            }
                        },
                        enabled = title.isNotBlank() && selectedProject != null,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TimeTrackerPalette.Emerald,
                            contentColor = Color(0xFF052E16)
                        ),
                        modifier = Modifier
                            .weight(1.1f)
                            .heightIn(min = 48.dp)
                            .testTag("quick_log_new_task_start")
                    ) {
                        Text("Start", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun QuickLogManualLogForm(
    projects: List<ResearchProjectEntity>,
    onCancel: () -> Unit,
    onSaveLog: (project: ResearchProjectEntity, minutes: Int, isWasted: Boolean, reason: String?) -> Unit
) {
    var selectedProjectId by remember(projects) { mutableStateOf(projects.firstOrNull()?.id) }
    var minutesText by remember { mutableStateOf("30") }
    var isWasted by remember { mutableStateOf(false) }
    var selectedReason by remember { mutableStateOf(TimeTrackerConstants.REASON_DISTRACTION) }
    var quickPreset by remember { mutableIntStateOf(30) }
    val selectedProject = projects.firstOrNull { it.id == selectedProjectId } ?: projects.firstOrNull()
    val parsedMinutes = minutesText.toIntOrNull()?.coerceIn(1, 720) ?: 0

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = TimeTrackerPalette.HeroSurface,
        border = BorderStroke(1.dp, TimeTrackerPalette.Amber.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Manual Session Log",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )

            if (projects.isEmpty()) {
                Text(
                    text = "Create a project in the full tracker first to log time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TimeTrackerPalette.HeroMuted
                )
                TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) {
                    Text("Close", color = TimeTrackerPalette.HeroMuted)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    projects.forEach { proj ->
                        val active = proj.id == selectedProject?.id
                        val dotColor = parseProjectColor(proj.colorHex)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) dotColor.copy(alpha = 0.25f) else TimeTrackerPalette.HeroNavy,
                            border = BorderStroke(1.dp, if (active) dotColor else TimeTrackerPalette.HeroBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedProjectId = proj.id }
                        ) {
                            Text(
                                text = proj.title,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    textDirection = TextDirection.Content
                                ),
                                color = Color.White,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(15, 30, 60).forEach { m ->
                        val active = quickPreset == m && minutesText == m.toString()
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) TimeTrackerPalette.Emerald.copy(alpha = 0.22f) else TimeTrackerPalette.HeroNavy,
                            border = BorderStroke(
                                1.dp,
                                if (active) TimeTrackerPalette.Emerald else TimeTrackerPalette.HeroBorder
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    quickPreset = m
                                    minutesText = m.toString()
                                }
                        ) {
                            Text(
                                text = "${m}m",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { if (it.length <= 3) minutesText = it.filter(Char::isDigit) },
                        label = { Text("Min", color = TimeTrackerPalette.HeroMuted, fontSize = 10.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TimeTrackerPalette.Emerald,
                            unfocusedBorderColor = TimeTrackerPalette.HeroBorder,
                            focusedContainerColor = TimeTrackerPalette.HeroNavy,
                            unfocusedContainerColor = TimeTrackerPalette.HeroNavy
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(false to "Focus", true to "Distraction").forEach { (wastedFlag, label) ->
                        val active = isWasted == wastedFlag
                        val tint = if (wastedFlag) TimeTrackerPalette.Rose else TimeTrackerPalette.Emerald
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) tint.copy(alpha = 0.24f) else TimeTrackerPalette.HeroNavy,
                            border = BorderStroke(1.dp, if (active) tint else TimeTrackerPalette.HeroBorder),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { isWasted = wastedFlag }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) Color.White else TimeTrackerPalette.HeroMuted
                                )
                            }
                        }
                    }
                }

                if (isWasted) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QUICK_LOG_DISTRACTION_REASONS.forEach { r ->
                            val active = selectedReason == r
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) TimeTrackerPalette.Rose.copy(alpha = 0.28f) else TimeTrackerPalette.HeroNavy,
                                border = BorderStroke(1.dp, if (active) TimeTrackerPalette.Rose else TimeTrackerPalette.HeroBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedReason = r }
                            ) {
                                Text(
                                    text = r,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cancel", color = TimeTrackerPalette.HeroMuted, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            if (selectedProject != null && parsedMinutes > 0) {
                                onSaveLog(
                                    selectedProject,
                                    parsedMinutes,
                                    isWasted,
                                    if (isWasted) selectedReason else null
                                )
                            }
                        },
                        enabled = selectedProject != null && parsedMinutes > 0,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TimeTrackerPalette.Emerald,
                            contentColor = Color(0xFF052E16)
                        ),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("quick_log_manual_save")
                    ) {
                        Text("Log ${parsedMinutes}m", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
