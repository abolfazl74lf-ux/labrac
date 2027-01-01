package com.example.ui.wellness.timetracker

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.TimeSessionEntity
import com.example.ui.wellness.timetracker.export.TimeTrackerCsvExporter
import com.example.ui.wellness.timetracker.quickaccess.QuickLogActivity
import com.example.ui.wellness.timetracker.service.TimeTrackerStateHolder
import kotlinx.coroutines.launch

/**
 * Phase 2 main screen for **Research & Study Time Tracker** under Lab Wellness & Focus.
 *
 * Strictly matches Lab Timeline's Top App Bar, dark navy Hero Timer Card (`#0F172A`),
 * emerald green active controls (`#10B981`), purple accents/FAB (`#6D28D9` / `#7C3AED`),
 * and minimalist segmented toggle across 3 uncluttered tabs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeTrackerScreen(
    viewModel: TimeTrackerViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(TimeTrackerTab.TIMER) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var addSheetInitialMode by remember { mutableStateOf(AddSheetMode.TASK) }
    var showDistractionSheet by remember { mutableStateOf(false) }
    var showProjectSwitcherSheet by remember { mutableStateOf(false) }
    var showManualLogSheet by remember { mutableStateOf(false) }
    var showDailyGoalDialog by remember { mutableStateOf(false) }
    var showCustomPomodoroDialog by remember { mutableStateOf(false) }
    var showCustomCountdownDialog by remember { mutableStateOf(false) }
    var editingSession by remember { mutableStateOf<TimeSessionEntity?>(null) }
    var editingProject by remember { mutableStateOf<ResearchProjectEntity?>(null) }
    var pendingDeleteProject by remember { mutableStateOf<ResearchProjectEntity?>(null) }

    // Recompute exact wall-clock elapsed time whenever returning from background or screen unlock
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.syncTimerFromWallClock()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Runtime notification permission on Android 13+ for foreground timer notification
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val notificationPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { /* handled gracefully; service still runs */ }

        LaunchedEffect(Unit) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // SAF CreateDocument launcher for Excel-ready UTF-8-with-BOM CSV export
    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(TimeTrackerCsvExporter.MIME_TYPE_CSV)
    ) { uri ->
        if (uri != null) {
            viewModel.exportCsvToUri(uri)
        }
    }

    LaunchedEffect(exportState) {
        when (val s = exportState) {
            is TimeTrackerExportState.Success -> {
                snackbarHostState.showSnackbar(s.message)
                viewModel.clearExportState()
            }
            is TimeTrackerExportState.Error -> {
                snackbarHostState.showSnackbar(s.message)
                viewModel.clearExportState()
            }
            else -> Unit
        }
    }

    LaunchedEffect(Unit) {
        TimeTrackerStateHolder.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val launchShareCsv: () -> Unit = {
        scope.launch {
            val intent = viewModel.createShareCsvIntent()
            if (intent != null) {
                try {
                    context.startActivity(Intent.createChooser(intent, "Share Excel-Ready Report"))
                } catch (_: Throwable) {
                    snackbarHostState.showSnackbar("No app available to share CSV.")
                }
            } else {
                snackbarHostState.showSnackbar("Could not prepare CSV report for sharing.")
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 4.dp)
                    ) {
                        Text(
                            text = "Study & Time Tracker",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Focus timer, projects & analytics",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("time_tracker_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("time_tracker_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("time_tracker_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "About Research & Study Tracker"
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showMoreMenu = true },
                                modifier = Modifier.testTag("time_tracker_more_menu_button")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More options")
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Open Quick-Log Overlay") },
                                    leadingIcon = { Icon(Icons.Outlined.Bolt, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        try {
                                            context.startActivity(Intent(context, QuickLogActivity::class.java))
                                        } catch (_: Throwable) {
                                            scope.launch { snackbarHostState.showSnackbar("Unable to open Quick-Log.") }
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("New Project") },
                                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        addSheetInitialMode = AddSheetMode.PROJECT
                                        showAddSheet = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Log Manual Time") },
                                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                    enabled = uiState.projects.isNotEmpty(),
                                    onClick = {
                                        showMoreMenu = false
                                        editingSession = null
                                        showManualLogSheet = true
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Save Excel CSV") },
                                    leadingIcon = { Icon(Icons.Outlined.FileDownload, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        createCsvLauncher.launch(viewModel.suggestedExportFileName())
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Share Report") },
                                    leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        launchShareCsv()
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        floatingActionButton = {
            if (selectedTab != TimeTrackerTab.ANALYTICS) {
                ExtendedFloatingActionButton(
                    onClick = {
                        addSheetInitialMode = if (selectedTab == TimeTrackerTab.PROJECTS) {
                            AddSheetMode.PROJECT
                        } else {
                            AddSheetMode.TASK
                        }
                        showAddSheet = true
                    },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = {
                        Text(
                            if (selectedTab == TimeTrackerTab.PROJECTS) "Add Project" else "Add Task",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    containerColor = TimeTrackerPalette.PurpleAccent,
                    contentColor = Color.White,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .testTag("time_tracker_add_fab")
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
            ) {
                // Clean 3-Tab Segmented Toggle matching Lab Timeline style
                TimeTrackerSegmentedTabs(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )

                when (selectedTab) {
                    TimeTrackerTab.TIMER -> TimeTrackerTimerTab(
                        uiState = uiState,
                        onStartProjectOrTask = { project, task ->
                            viewModel.startTimer(project, task)
                        },
                        onPause = { viewModel.pauseTimer() },
                        onResume = { viewModel.resumeTimer() },
                        onStop = { viewModel.stopTimer() },
                        onStartPomodoroBreak = { viewModel.startPomodoroBreak() },
                        onStartNextPomodoroFocus = { viewModel.startNextPomodoroFocus() },
                        onSelectMode = { viewModel.selectTimerMode(it) },
                        onSelectPomodoroPreset = { f, b -> viewModel.setPomodoroPreset(f, b) },
                        onOpenCustomPomodoro = { showCustomPomodoroDialog = true },
                        onSelectCountdownMinutes = { viewModel.setCountdownTargetMinutes(it) },
                        onOpenCustomCountdown = { showCustomCountdownDialog = true },
                        onToggleMute = { viewModel.toggleMuted() },
                        onOpenDailyGoalDialog = { showDailyGoalDialog = true },
                        onOpenDistractionPicker = { showDistractionSheet = true },
                        onOpenProjectSwitcher = { showProjectSwitcherSheet = true },
                        onOpenManualLog = {
                            editingSession = null
                            showManualLogSheet = true
                        },
                        onEditSession = { session ->
                            editingSession = session
                            showManualLogSheet = true
                        },
                        onTogglePinTask = { task ->
                            viewModel.setTaskPinned(task.id, !task.isPinnedForQuickAccess)
                        },
                        onDeleteSession = { sessionId -> viewModel.deleteSession(sessionId) },
                        onOpenAddTask = {
                            addSheetInitialMode = if (uiState.projects.isEmpty()) AddSheetMode.PROJECT else AddSheetMode.TASK
                            showAddSheet = true
                        }
                    )

                    TimeTrackerTab.ANALYTICS -> TimeTrackerAnalyticsTab(uiState = uiState)

                    TimeTrackerTab.PROJECTS -> TimeTrackerProjectsTab(
                        uiState = uiState,
                        isExporting = exportState is TimeTrackerExportState.Exporting,
                        onExportExcelSave = { createCsvLauncher.launch(viewModel.suggestedExportFileName()) },
                        onExportExcelShare = launchShareCsv,
                        onAddProject = {
                            addSheetInitialMode = AddSheetMode.PROJECT
                            showAddSheet = true
                        },
                        onStartProject = { project ->
                            viewModel.startTimer(project, null)
                            selectedTab = TimeTrackerTab.TIMER
                        },
                        onEditProject = { editingProject = it },
                        onToggleCompleteProject = { proj ->
                            viewModel.toggleProjectCompleted(proj)
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (proj.isCompleted) "Project reopened" else "Project marked completed"
                                )
                            }
                        },
                        onDeleteProject = { pendingDeleteProject = it }
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        AddTaskOrProjectBottomSheet(
            initialMode = addSheetInitialMode,
            projects = uiState.projects,
            onDismiss = { showAddSheet = false },
            onCreateTask = { projectId, title, estimatedMinutes, pinned ->
                viewModel.addSavedTask(projectId, title, estimatedMinutes, pinned)
                showAddSheet = false
                scope.launch { snackbarHostState.showSnackbar("Task \"$title\" added") }
            },
            onCreateProject = { title, category, targetHours, deadlineMillis, colorHex ->
                viewModel.addProject(title, category, targetHours, deadlineMillis, colorHex)
                showAddSheet = false
                scope.launch { snackbarHostState.showSnackbar("Project \"$title\" created") }
            }
        )
    }

    if (showDistractionSheet) {
        DistractionReasonBottomSheet(
            currentReason = if (uiState.activeTimer.isWastedTime) uiState.activeTimer.pauseReason else null,
            onDismiss = { showDistractionSheet = false },
            onSelectReason = { reason ->
                viewModel.logDistraction(reason)
                showDistractionSheet = false
                scope.launch { snackbarHostState.showSnackbar("Tracking wasted time: $reason") }
            }
        )
    }

    if (showProjectSwitcherSheet) {
        ProjectSwitcherBottomSheet(
            projects = uiState.projects,
            tasks = uiState.savedTasks,
            activeProjectId = uiState.activeTimer.projectId,
            activeTaskId = uiState.activeTimer.taskId,
            onDismiss = { showProjectSwitcherSheet = false },
            onSelect = { proj, task ->
                viewModel.startTimer(proj, task)
                showProjectSwitcherSheet = false
            }
        )
    }

    editingProject?.let { proj ->
        EditProjectBottomSheet(
            project = proj,
            onDismiss = { editingProject = null },
            onSave = { updated ->
                viewModel.updateProject(updated)
                editingProject = null
                scope.launch { snackbarHostState.showSnackbar("Updated \"${updated.title}\"") }
            }
        )
    }

    if (showManualLogSheet && uiState.projects.isNotEmpty()) {
        ManualOrEditSessionBottomSheet(
            projects = uiState.projects,
            tasks = uiState.savedTasks,
            editingSession = editingSession,
            onDismiss = {
                showManualLogSheet = false
                editingSession = null
            },
            onSaveNew = { projectId, taskId, startMillis, endMillis, isWasted, reason, note ->
                viewModel.addManualSession(projectId, taskId, startMillis, endMillis, isWasted, reason, note)
                showManualLogSheet = false
                scope.launch { snackbarHostState.showSnackbar("Manual session saved") }
            },
            onUpdateExisting = { original, projectId, taskId, startMillis, durSec, isWasted, reason, note ->
                viewModel.updateSession(original, projectId, taskId, startMillis, durSec, isWasted, reason, note)
                showManualLogSheet = false
                editingSession = null
                scope.launch { snackbarHostState.showSnackbar("Session updated") }
            }
        )
    }

    if (showDailyGoalDialog) {
        DailyGoalDialog(
            currentGoalMinutes = uiState.timerConfig.dailyGoalMinutes,
            onDismiss = { showDailyGoalDialog = false },
            onSaveGoalMinutes = { mins ->
                viewModel.setDailyGoalMinutes(mins)
                showDailyGoalDialog = false
                scope.launch { snackbarHostState.showSnackbar("Daily goal set to ${mins / 60}h") }
            }
        )
    }

    if (showCustomPomodoroDialog) {
        CustomPomodoroDialog(
            initialFocusMinutes = uiState.timerConfig.pomodoroFocusMinutes,
            initialBreakMinutes = uiState.timerConfig.pomodoroBreakMinutes,
            onDismiss = { showCustomPomodoroDialog = false },
            onSave = { focusMin, breakMin ->
                viewModel.setPomodoroPreset(focusMin, breakMin)
                showCustomPomodoroDialog = false
            }
        )
    }

    if (showCustomCountdownDialog) {
        CustomCountdownDialog(
            initialMinutes = uiState.timerConfig.countdownTargetMinutes,
            onDismiss = { showCustomCountdownDialog = false },
            onSave = { mins ->
                viewModel.setCountdownTargetMinutes(mins)
                showCustomCountdownDialog = false
            }
        )
    }

    pendingDeleteProject?.let { proj ->
        AlertDialog(
            onDismissRequest = { pendingDeleteProject = null },
            title = { Text("Delete Project?") },
            text = { Text("Delete \"${proj.title}\" and all of its tasks and logged sessions?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteProject(proj.id)
                        pendingDeleteProject = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteProject = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Research & Study Time Tracker",
            title = "Audio Guide — Time Tracker",
            accentColor = TimeTrackerPalette.PurplePrimary,
            onDismiss = { showAudioGuideSheet = false }
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "About Research & Study Tracker",
            accentColor = TimeTrackerPalette.PurplePrimary,
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Velocity Forecasting" to
                    "Computes your rolling 7-day average productive hours per day to estimate each project's completion date and flag when you are On Track or Behind.",
                "Focus Efficiency %" to
                    "Calculated as productive time divided by (productive + wasted/idle time). Logging interruptions separates distractions from deep research.",
                "Excel-Ready Reports" to
                    "Exports UTF-8 CSV with a byte-order mark (BOM) so both English and Persian task/project names open cleanly in Microsoft Excel."
            )
        )
    }
}

@Composable
private fun TimeTrackerSegmentedTabs(
    selectedTab: TimeTrackerTab,
    onSelectTab: (TimeTrackerTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("time_tracker_segmented_tabs")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TimeTrackerTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) TimeTrackerPalette.PurplePrimary else Color.Transparent)
                        .clickable(role = Role.Tab) { onSelectTab(tab) }
                        .padding(horizontal = 6.dp)
                        .testTag("time_tracker_tab_${tab.name}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
