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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.data.db.DatabaseProvider
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.wellness.timetracker.TimeTrackerPalette
import com.example.ui.wellness.timetracker.analytics.StudyStreakSummary
import com.example.ui.wellness.timetracker.analytics.TimeTrackerAnalytics
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.SavedTaskEntity
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import com.example.ui.wellness.timetracker.data.TimeTrackerRepository
import com.example.ui.wellness.timetracker.formatDigitalClock
import com.example.ui.wellness.timetracker.parseProjectColor
import com.example.ui.wellness.timetracker.service.TimeTrackerController
import com.example.ui.wellness.timetracker.service.TimeTrackerPrefs
import com.example.ui.wellness.timetracker.service.TimeTrackerService
import com.example.ui.wellness.timetracker.service.TimeTrackerStateHolder
import com.example.ui.wellness.timetracker.service.TimerMode
import com.example.ui.wellness.timetracker.service.TimerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * True translucent floating Quick-Log Timer overlay (`taskAffinity=""`, `singleInstance`,
 * `Theme.Translucent.NoTitleBar`). Floats cleanly over the user's home screen wallpaper without
 * pulling LabRAC's main window forward.
 *
 * Uses [TimeTrackerController] as the single source of truth so every action immediately syncs
 * the live Home Screen Widget, ongoing notification, and Quick Settings tile.
 */
class QuickLogActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenBehavior()
        TimeTrackerController.hydrate(this)

        setContent {
            MyApplicationTheme {
                QuickLogOverlayContent(
                    onStartTask = { project, task, preset ->
                        TimeTrackerPrefs.setSelectedMode(this, preset.mode)
                        if (preset.mode == TimerMode.POMODORO) {
                            TimeTrackerPrefs.setPomodoroPreset(this, preset.focusMin, preset.breakMin)
                        }
                        val targetSeconds = when (preset.mode) {
                            TimerMode.STOPWATCH -> 0L
                            TimerMode.POMODORO -> preset.focusMin * 60L
                            TimerMode.COUNTDOWN -> TimeTrackerPrefs.getCountdownTargetMinutes(this) * 60L
                        }
                        TimeTrackerService.startTask(
                            context = this,
                            projectId = project.id,
                            projectTitle = project.title,
                            projectColorHex = project.colorHex,
                            taskId = task?.id,
                            taskTitle = task?.title ?: project.title,
                            mode = preset.mode,
                            targetSeconds = targetSeconds,
                            pomoFocusMinutes = preset.focusMin,
                            pomoBreakMinutes = preset.breakMin
                        )
                    },
                    onPause = { TimeTrackerService.pause(this) },
                    onResume = { TimeTrackerService.resume(this) },
                    onBackToFocus = { TimeTrackerService.backToFocus(this) },
                    onStartBreak = { TimeTrackerService.startBreak(this) },
                    onNextFocus = { TimeTrackerService.startNextFocus(this) },
                    onLogDistraction = { reason -> TimeTrackerService.logDistraction(this, reason) },
                    onStop = { TimeTrackerService.stop(this) },
                    onOpenTracker = {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            putExtra("open_route", "time_tracker")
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

    override fun onResume() {
        super.onResume()
        TimeTrackerController.hydrate(this)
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

    private data class OverlayDbSnapshot(
        val projects: List<ResearchProjectEntity>,
        val quickTasks: List<Pair<ResearchProjectEntity, SavedTaskEntity>>,
        val hasPinned: Boolean,
        val streak: StudyStreakSummary
    )

    private suspend fun loadSnapshot(nowWall: Long): OverlayDbSnapshot = withContext(Dispatchers.IO) {
        val dao = DatabaseProvider.getDatabase(applicationContext).timeTrackerDao()
        val allProjects = dao.getAllProjectsOnce()
        val projectById = allProjects.associateBy { it.id }
        val pinned = dao.getPinnedTasksOnce().mapNotNull { task ->
            projectById[task.projectId]?.let { project -> project to task }
        }
        val (tasks, hasPinned) = if (pinned.isNotEmpty()) {
            pinned to true
        } else {
            dao.getAllSavedTasksOnce().take(8).mapNotNull { task ->
                projectById[task.projectId]?.let { project -> project to task }
            } to false
        }
        val allSessions = dao.getAllSessionsOnce()
        val goalMinutes = TimeTrackerPrefs.getDailyGoalMinutes(applicationContext)
        val streak = TimeTrackerAnalytics.computeStudyStreak(
            sessions = allSessions,
            dailyGoalMinutes = goalMinutes,
            nowMillis = nowWall
        )
        OverlayDbSnapshot(
            projects = allProjects,
            quickTasks = tasks,
            hasPinned = hasPinned,
            streak = streak
        )
    }

    @Composable
    private fun QuickLogOverlayContent(
        onStartTask: (ResearchProjectEntity, SavedTaskEntity?, QuickLogModePreset) -> Unit,
        onPause: () -> Unit,
        onResume: () -> Unit,
        onBackToFocus: () -> Unit,
        onStartBreak: () -> Unit,
        onNextFocus: () -> Unit,
        onLogDistraction: (String) -> Unit,
        onStop: () -> Unit,
        onOpenTracker: () -> Unit,
        onDismiss: () -> Unit
    ) {
        val timerState by TimeTrackerStateHolder.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()

        var nowWall by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var reloadKey by remember { mutableIntStateOf(0) }
        var dbSnapshot by remember {
            mutableStateOf(
                OverlayDbSnapshot(
                    projects = emptyList(),
                    quickTasks = emptyList(),
                    hasPinned = false,
                    streak = StudyStreakSummary(0, 0L, TimeTrackerPrefs.getDailyGoalMinutes(applicationContext), false)
                )
            )
        }
        var selectedPreset by remember {
            val savedMode = TimeTrackerPrefs.getSelectedMode(applicationContext)
            val savedFocus = TimeTrackerPrefs.getPomodoroFocusMinutes(applicationContext)
            mutableStateOf(
                when {
                    savedMode == TimerMode.POMODORO && savedFocus >= 45 -> QuickLogModePreset.POMO_50_10
                    savedMode == TimerMode.POMODORO -> QuickLogModePreset.POMO_25_5
                    else -> QuickLogModePreset.STOPWATCH
                }
            )
        }
        var selectedTab by remember { mutableIntStateOf(0) } // 0 = Pinned Tasks, 1 = Projects
        var showDistractionDrawer by remember { mutableStateOf(false) }
        var activeInlineForm by remember { mutableIntStateOf(0) } // 0 = none, 1 = new task, 2 = manual log
        var feedbackBanner by remember { mutableStateOf<String?>(null) }

        // Read-only 500ms ticker for smooth live tabular readout without mutating timestamps.
        LaunchedEffect(timerState.status, timerState.segmentStartEpochMillis, timerState.accumulatedElapsedMillis) {
            nowWall = System.currentTimeMillis()
            if (timerState.status.isRunningState && !timerState.isAwaitingTransition) {
                while (isActive) {
                    delay(500L)
                    nowWall = System.currentTimeMillis()
                }
            }
        }

        // Reload Room data whenever overlay opens, timer stops, or an inline task/log is saved.
        LaunchedEffect(reloadKey, timerState.isActive) {
            dbSnapshot = loadSnapshot(System.currentTimeMillis())
        }

        LaunchedEffect(feedbackBanner) {
            if (feedbackBanner != null) {
                delay(2_200L)
                feedbackBanner = null
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.36f))
                .imePadding()
                .clickable(onClick = onDismiss)
                .padding(horizontal = 16.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = TimeTrackerPalette.HeroNavy.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                shadowElevation = 20.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .clickable(enabled = false) {}
                    .testTag("quick_log_overlay_card")
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Mini Daily Goal Header
                    QuickLogGoalHeader(
                        streak = dbSnapshot.streak,
                        onOpenTracker = onOpenTracker,
                        onDismiss = onDismiss
                    )

                    // 2. Quick Mode Chips
                    QuickLogModeChips(
                        selectedPreset = selectedPreset,
                        onSelectPreset = { preset ->
                            selectedPreset = preset
                            TimeTrackerPrefs.setSelectedMode(applicationContext, preset.mode)
                            if (preset.mode == TimerMode.POMODORO) {
                                TimeTrackerPrefs.setPomodoroPreset(applicationContext, preset.focusMin, preset.breakMin)
                            }
                        }
                    )

                    // Transient feedback toast inside card
                    feedbackBanner?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TimeTrackerPalette.Emerald.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, TimeTrackerPalette.Emerald.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFFA7F3D0),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    // 3. Active Timer Card
                    if (timerState.isActive) {
                        val accentColor = when (timerState.status) {
                            TimerStatus.FOCUSING, TimerStatus.POMODORO_BREAK -> TimeTrackerPalette.Emerald
                            TimerStatus.PAUSED -> TimeTrackerPalette.Amber
                            TimerStatus.DISTRACTION -> TimeTrackerPalette.Rose
                            TimerStatus.IDLE -> Color.White
                        }
                        val statusBadge = when (timerState.status) {
                            TimerStatus.FOCUSING -> if (timerState.mode == TimerMode.POMODORO) "Cycle ${timerState.pomodoroCycle} • Focus" else "Focusing"
                            TimerStatus.POMODORO_BREAK -> "Cycle ${timerState.pomodoroCycle} • Break"
                            TimerStatus.PAUSED -> if (timerState.isAwaitingTransition) {
                                if (timerState.isPomodoroBreak) "Break Done" else "Focus Done"
                            } else {
                                "Paused • ${timerState.pauseReason ?: "Break"}"
                            }
                            TimerStatus.DISTRACTION -> "Distraction: ${timerState.distractionReason ?: "Idle"}"
                            TimerStatus.IDLE -> ""
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = TimeTrackerPalette.HeroSurface,
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = accentColor.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = statusBadge,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = accentColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Text(
                                        text = formatDigitalClock(timerState.displayElapsedSeconds(nowWall)),
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 1.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = accentColor
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = timerState.taskTitle.ifBlank { timerState.projectTitle },
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            textDirection = TextDirection.Content
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = timerState.projectTitle,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            textDirection = TextDirection.Content
                                        ),
                                        color = TimeTrackerPalette.HeroMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    when {
                                        timerState.isAwaitingTransition && timerState.mode == TimerMode.POMODORO -> {
                                            Button(
                                                onClick = if (!timerState.isPomodoroBreak) onStartBreak else onNextFocus,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = TimeTrackerPalette.Emerald,
                                                    contentColor = Color(0xFF052E16)
                                                ),
                                                modifier = Modifier
                                                    .weight(1.2f)
                                                    .heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    if (!timerState.isPomodoroBreak) "Start Break" else "Next Focus",
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                            }
                                        }

                                        timerState.status == TimerStatus.FOCUSING || timerState.status == TimerStatus.POMODORO_BREAK -> {
                                            Button(
                                                onClick = onPause,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = TimeTrackerPalette.Amber,
                                                    contentColor = Color(0xFF451A03)
                                                ),
                                                modifier = Modifier
                                                    .weight(1.1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("quick_log_pause_button")
                                            ) {
                                                Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Pause", fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        timerState.status == TimerStatus.DISTRACTION -> {
                                            Button(
                                                onClick = {
                                                    showDistractionDrawer = false
                                                    onBackToFocus()
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = TimeTrackerPalette.Emerald,
                                                    contentColor = Color(0xFF052E16)
                                                ),
                                                modifier = Modifier
                                                    .weight(1.2f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("quick_log_back_to_focus_button")
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Resume Focus", fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }

                                        else -> {
                                            Button(
                                                onClick = onResume,
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = TimeTrackerPalette.Emerald,
                                                    contentColor = Color(0xFF052E16)
                                                ),
                                                modifier = Modifier
                                                    .weight(1.1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("quick_log_resume_button")
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Resume", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }

                                    FilledTonalButton(
                                        onClick = {
                                            showDistractionDrawer = false
                                            onStop()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = TimeTrackerPalette.Rose.copy(alpha = 0.18f),
                                            contentColor = Color(0xFFFDA4AF)
                                        ),
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .heightIn(min = 48.dp)
                                            .testTag("quick_log_stop_button")
                                    ) {
                                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Stop", fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (!timerState.isAwaitingTransition) {
                                    OutlinedButton(
                                        onClick = { showDistractionDrawer = !showDistractionDrawer },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp)
                                            .testTag("quick_log_distraction_toggle")
                                    ) {
                                        Icon(
                                            Icons.Outlined.WarningAmber,
                                            contentDescription = null,
                                            tint = TimeTrackerPalette.Rose,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (timerState.isWastedTime) "Change Distraction Reason" else "Log Distraction / Idle",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1
                                        )
                                        Spacer(Modifier.weight(1f))
                                        Icon(
                                            imageVector = if (showDistractionDrawer) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = null,
                                            tint = TimeTrackerPalette.HeroMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    QuickLogDistractionDrawer(
                                        visible = showDistractionDrawer,
                                        onSelectReason = { reason ->
                                            showDistractionDrawer = false
                                            onLogDistraction(reason)
                                            feedbackBanner = "Logged: $reason"
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 4. Inline Forms (+ Quick Task / + Manual Log)
                    when (activeInlineForm) {
                        1 -> QuickLogNewTaskForm(
                            projects = dbSnapshot.projects,
                            onCancel = { activeInlineForm = 0 },
                            onCreateTask = { project, taskTitle, pin, startNow ->
                                scope.launch {
                                    val savedId = withContext(Dispatchers.IO) {
                                        val dao = DatabaseProvider.getDatabase(applicationContext).timeTrackerDao()
                                        dao.insertSavedTask(
                                            SavedTaskEntity(
                                                projectId = project.id,
                                                title = taskTitle,
                                                isPinnedForQuickAccess = pin
                                            )
                                        )
                                    }
                                    val created = SavedTaskEntity(
                                        id = savedId,
                                        projectId = project.id,
                                        title = taskTitle,
                                        isPinnedForQuickAccess = pin
                                    )
                                    TimeTrackerStateHolder.notifySurfaces(applicationContext)
                                    reloadKey += 1
                                    activeInlineForm = 0
                                    if (startNow) {
                                        onStartTask(project, created, selectedPreset)
                                        feedbackBanner = "Started \"$taskTitle\""
                                    } else {
                                        feedbackBanner = "Added \"$taskTitle\""
                                    }
                                }
                            }
                        )

                        2 -> QuickLogManualLogForm(
                            projects = dbSnapshot.projects,
                            onCancel = { activeInlineForm = 0 },
                            onSaveLog = { project, minutes, isWasted, reason ->
                                scope.launch {
                                    val now = System.currentTimeMillis()
                                    val durSec = minutes * 60L
                                    withContext(Dispatchers.IO) {
                                        val repo = TimeTrackerRepository(
                                            DatabaseProvider.getDatabase(applicationContext).timeTrackerDao()
                                        )
                                        repo.recordSegment(
                                            projectId = project.id,
                                            taskId = null,
                                            startTimeMillis = now - durSec * 1000L,
                                            endTimeMillis = now,
                                            durationSeconds = durSec,
                                            isWastedTime = isWasted,
                                            pauseReason = reason,
                                            timerMode = TimeTrackerConstants.MODE_MANUAL,
                                            minSeconds = 1L
                                        )
                                    }
                                    TimeTrackerStateHolder.notifySurfaces(applicationContext)
                                    reloadKey += 1
                                    activeInlineForm = 0
                                    feedbackBanner = if (isWasted) {
                                        "Logged ${minutes}m distraction"
                                    } else {
                                        "Logged ${minutes}m focus"
                                    }
                                }
                            }
                        )
                    }

                    HorizontalDivider(color = TimeTrackerPalette.HeroBorder)

                    // 5. Two Clean Tabs: Pinned Tasks | Projects
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(TimeTrackerPalette.HeroSurface)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0 to "Pinned Tasks", 1 to "Projects").forEach { (tabIdx, label) ->
                            val selected = selectedTab == tabIdx
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { selectedTab = tabIdx }
                                    .testTag("quick_log_tab_${if (tabIdx == 0) "pinned" else "projects"}")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) Color.White else TimeTrackerPalette.HeroMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (selectedTab == 0) {
                        if (dbSnapshot.quickTasks.isEmpty()) {
                            Text(
                                text = "No saved tasks yet. Tap \"+ Quick Task\" or switch to Projects to start right away.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TimeTrackerPalette.HeroMuted,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        } else {
                            if (!dbSnapshot.hasPinned) {
                                Text(
                                    text = "No pinned tasks yet — showing recent saved tasks",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TimeTrackerPalette.HeroMuted
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                dbSnapshot.quickTasks.take(6).forEach { (project, task) ->
                                    val isCurrent = timerState.isActive &&
                                        timerState.projectId == project.id &&
                                        timerState.taskId == task.id
                                    val dotColor = parseProjectColor(project.colorHex)
                                    QuickLogPickRow(
                                        title = task.title,
                                        subtitle = if (isCurrent) "${project.title} • Active" else project.title,
                                        dotColor = dotColor,
                                        isActive = isCurrent,
                                        onClick = { onStartTask(project, task, selectedPreset) },
                                        testTag = "quick_log_start_task_${task.id}"
                                    )
                                }
                            }
                        }
                    } else {
                        if (dbSnapshot.projects.isEmpty()) {
                            Text(
                                text = "No research projects yet. Tap \"Open Tracker\" to create your first project.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TimeTrackerPalette.HeroMuted,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                dbSnapshot.projects.take(6).forEach { project ->
                                    val isCurrent = timerState.isActive &&
                                        timerState.projectId == project.id &&
                                        timerState.taskId == null
                                    val dotColor = parseProjectColor(project.colorHex)
                                    QuickLogPickRow(
                                        title = project.title,
                                        subtitle = if (isCurrent) "${project.category} • Active" else project.category,
                                        dotColor = dotColor,
                                        isActive = isCurrent,
                                        onClick = { onStartTask(project, null, selectedPreset) },
                                        testTag = "quick_log_start_project_${project.id}"
                                    )
                                }
                            }
                        }
                    }

                    // 6. Footer Quick Actions (+ Quick Task & + Manual Log)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { activeInlineForm = if (activeInlineForm == 1) 0 else 1 },
                            shape = RoundedCornerShape(11.dp),
                            border = BorderStroke(
                                1.dp,
                                if (activeInlineForm == 1) TimeTrackerPalette.Emerald else TimeTrackerPalette.HeroBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quick_log_add_task_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = TimeTrackerPalette.Emerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Quick Task", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { activeInlineForm = if (activeInlineForm == 2) 0 else 2 },
                            shape = RoundedCornerShape(11.dp),
                            border = BorderStroke(
                                1.dp,
                                if (activeInlineForm == 2) TimeTrackerPalette.Amber else TimeTrackerPalette.HeroBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quick_log_manual_log_button")
                        ) {
                            Icon(Icons.Outlined.History, contentDescription = null, tint = TimeTrackerPalette.Amber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Manual Log", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun QuickLogPickRow(
        title: String,
        subtitle: String,
        dotColor: Color,
        isActive: Boolean,
        onClick: () -> Unit,
        testTag: String
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isActive) TimeTrackerPalette.Emerald.copy(alpha = 0.14f) else TimeTrackerPalette.HeroSurface,
            border = BorderStroke(
                1.dp,
                if (isActive) TimeTrackerPalette.Emerald.copy(alpha = 0.6f) else TimeTrackerPalette.HeroBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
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
                        text = title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            textDirection = TextDirection.Content
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            textDirection = TextDirection.Content
                        ),
                        color = if (isActive) TimeTrackerPalette.Emerald else TimeTrackerPalette.HeroMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = if (isActive) "Active $title" else "Start $title",
                    tint = TimeTrackerPalette.Emerald,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
