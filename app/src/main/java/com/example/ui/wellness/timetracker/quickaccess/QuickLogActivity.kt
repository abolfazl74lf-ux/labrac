package com.example.ui.wellness.timetracker.quickaccess

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.data.db.DatabaseProvider
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.wellness.timetracker.TimeTrackerPalette
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.SavedTaskEntity
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import com.example.ui.wellness.timetracker.formatDigitalClock
import com.example.ui.wellness.timetracker.parseProjectColor
import com.example.ui.wellness.timetracker.service.TimeTrackerService
import com.example.ui.wellness.timetracker.service.TimeTrackerStateHolder
import com.example.ui.wellness.timetracker.service.TimerPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight, translucent quick-access trigger overlay launched from the Quick Settings tile
 * or home screen widget. Matches the dark-navy / emerald / purple Lab Timeline aesthetic and
 * starts [TimeTrackerService] + closes in under 2 seconds when any task is tapped.
 */
class QuickLogActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenBehavior()

        setContent {
            MyApplicationTheme {
                QuickLogOverlayContent(
                    onStartTask = { project, task ->
                        TimeTrackerService.startTask(
                            context = this,
                            projectId = project.id,
                            projectTitle = project.title,
                            projectColorHex = project.colorHex,
                            taskId = task?.id,
                            taskTitle = task?.title ?: project.title
                        )
                        finish()
                    },
                    onPause = { TimeTrackerService.pause(this) },
                    onResume = { TimeTrackerService.resume(this) },
                    onLogDistraction = { reason -> TimeTrackerService.logDistraction(this, reason) },
                    onStop = {
                        TimeTrackerService.stop(this)
                        finish()
                    },
                    onOpenApp = {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        startActivity(openIntent)
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }

    private fun configureLockScreenBehavior() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    @Composable
    private fun QuickLogOverlayContent(
        onStartTask: (ResearchProjectEntity, SavedTaskEntity?) -> Unit,
        onPause: () -> Unit,
        onResume: () -> Unit,
        onLogDistraction: (String) -> Unit,
        onStop: () -> Unit,
        onOpenApp: () -> Unit,
        onDismiss: () -> Unit
    ) {
        val timerState by TimeTrackerStateHolder.state.collectAsStateWithLifecycle()
        var quickTasks by remember { mutableStateOf<List<Pair<ResearchProjectEntity, SavedTaskEntity>>>(emptyList()) }
        var hasPinned by remember { mutableStateOf(false) }
        var projects by remember { mutableStateOf<List<ResearchProjectEntity>>(emptyList()) }

        LaunchedEffect(Unit) {
            val loaded = withContext(Dispatchers.IO) {
                val dao = DatabaseProvider.getDatabase(applicationContext).timeTrackerDao()
                val allProjects = dao.getAllProjectsOnce()
                val projectById = allProjects.associateBy { it.id }
                val pinned = dao.getPinnedTasksOnce().mapNotNull { task ->
                    projectById[task.projectId]?.let { project -> project to task }
                }
                val resolved = if (pinned.isNotEmpty()) {
                    pinned to true
                } else {
                    dao.getAllSavedTasksOnce().take(5).mapNotNull { task ->
                        projectById[task.projectId]?.let { project -> project to task }
                    } to false
                }
                Triple(allProjects, resolved.first, resolved.second)
            }
            projects = loaded.first
            quickTasks = loaded.second
            hasPinned = loaded.third
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 20.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = TimeTrackerPalette.HeroNavy.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                shadowElevation = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .clickable(enabled = false) {}
                    .testTag("quick_log_overlay_card")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Quick-Log Timer",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = when (timerState.phase) {
                                    TimerPhase.RUNNING -> "Focusing • ${timerState.projectTitle}"
                                    TimerPhase.DISTRACTION -> "Wasted: ${timerState.pauseReason ?: "Distraction"}"
                                    TimerPhase.PAUSED -> "Paused • ${timerState.pauseReason ?: "Break"}"
                                    TimerPhase.IDLE -> "Tap any task to start immediately"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TimeTrackerPalette.HeroMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("quick_log_close_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close Quick-Log", tint = TimeTrackerPalette.HeroMuted)
                        }
                    }

                    if (timerState.isActive) {
                        val clockColor = when (timerState.phase) {
                            TimerPhase.RUNNING -> TimeTrackerPalette.Emerald
                            TimerPhase.PAUSED -> TimeTrackerPalette.Amber
                            TimerPhase.DISTRACTION -> TimeTrackerPalette.Rose
                            TimerPhase.IDLE -> Color.White
                        }
                        Text(
                            text = formatDigitalClock(timerState.displayElapsedSeconds),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = clockColor
                        )
                        Text(
                            text = timerState.taskTitle,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (timerState.isRunning) {
                                Button(
                                    onClick = onPause,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TimeTrackerPalette.Amber,
                                        contentColor = Color(0xFF451A03)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("quick_log_pause_button")
                                ) {
                                    Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pause", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = onResume,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TimeTrackerPalette.Emerald,
                                        contentColor = Color(0xFF052E16)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("quick_log_resume_button")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Resume", fontWeight = FontWeight.Bold)
                                }
                            }
                            FilledTonalButton(
                                onClick = onStop,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = TimeTrackerPalette.HeroSurface,
                                    contentColor = TimeTrackerPalette.Rose
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("quick_log_stop_button")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (!timerState.isWastedTime) {
                            OutlinedButton(
                                onClick = { onLogDistraction(TimeTrackerConstants.REASON_DISTRACTION) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("quick_log_distraction_button")
                            ) {
                                Icon(
                                    Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = TimeTrackerPalette.Rose,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Log Distraction / Idle")
                            }
                        }
                    }

                    if (quickTasks.isNotEmpty() || (!timerState.isActive && projects.isNotEmpty())) {
                        HorizontalDivider(color = TimeTrackerPalette.HeroBorder)
                        Text(
                            text = when {
                                hasPinned -> "Pinned Tasks"
                                quickTasks.isNotEmpty() -> "Saved Tasks"
                                else -> "Projects"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = TimeTrackerPalette.HeroMuted
                        )
                        if (quickTasks.isNotEmpty()) {
                            quickTasks.take(5).forEach { (project, task) ->
                                val dotColor = parseProjectColor(project.colorHex)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = TimeTrackerPalette.HeroSurface,
                                    border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onStartTask(project, task) }
                                        .testTag("quick_log_start_task_${task.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = task.title,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = project.title,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TimeTrackerPalette.HeroMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Start ${task.title}",
                                            tint = TimeTrackerPalette.Emerald,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            projects.take(3).forEach { project ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = TimeTrackerPalette.HeroSurface,
                                    border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onStartTask(project, null) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(parseProjectColor(project.colorHex))
                                        )
                                        Text(
                                            text = project.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Start ${project.title}",
                                            tint = TimeTrackerPalette.Emerald,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else if (!timerState.isActive) {
                        Text(
                            text = "No projects or pinned tasks yet. Open LabRAC to create your first research project.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TimeTrackerPalette.HeroMuted
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onOpenApp,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("quick_log_open_app_button")
                        ) {
                            Text("Open LabRAC", color = TimeTrackerPalette.PurpleAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
