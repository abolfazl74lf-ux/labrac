package com.example.ui.wellness.timetracker

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.DatabaseProvider
import com.example.ui.wellness.timetracker.analytics.DailyProductivityBucket
import com.example.ui.wellness.timetracker.analytics.FocusEfficiencySummary
import com.example.ui.wellness.timetracker.analytics.ProjectDistributionItem
import com.example.ui.wellness.timetracker.analytics.ProjectForecast
import com.example.ui.wellness.timetracker.analytics.StudyStreakSummary
import com.example.ui.wellness.timetracker.analytics.TaskTimeBreakdown
import com.example.ui.wellness.timetracker.analytics.TimeTrackerAnalytics
import com.example.ui.wellness.timetracker.analytics.WastedReasonBreakdown
import com.example.ui.wellness.timetracker.data.ProjectTimeTotal
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.SavedTaskEntity
import com.example.ui.wellness.timetracker.data.TimeSessionEntity
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import com.example.ui.wellness.timetracker.data.TimeTrackerRepository
import com.example.ui.wellness.timetracker.export.TimeTrackerCsvExporter
import com.example.ui.wellness.timetracker.service.ActiveTimerState
import com.example.ui.wellness.timetracker.service.TimeTrackerController
import com.example.ui.wellness.timetracker.service.TimeTrackerPrefs
import com.example.ui.wellness.timetracker.service.TimeTrackerService
import com.example.ui.wellness.timetracker.service.TimeTrackerStateHolder
import com.example.ui.wellness.timetracker.service.TimerMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Combined preferences + live timer config persisted via [TimeTrackerPrefs].
 */
data class TimerConfigState(
    val selectedMode: TimerMode = TimerMode.STOPWATCH,
    val pomodoroFocusMinutes: Int = 25,
    val pomodoroBreakMinutes: Int = 5,
    val countdownTargetMinutes: Int = 45,
    val dailyGoalMinutes: Int = TimeTrackerPrefs.DEFAULT_DAILY_GOAL_MINUTES,
    val isMuted: Boolean = false
)

/**
 * Combined UI/domain state consumed by Compose screens and widgets.
 */
data class TimeTrackerUiState(
    val projects: List<ResearchProjectEntity> = emptyList(),
    val savedTasks: List<SavedTaskEntity> = emptyList(),
    val pinnedTasks: List<SavedTaskEntity> = emptyList(),
    val todaySessions: List<TimeSessionEntity> = emptyList(),
    val last7DaysSessions: List<TimeSessionEntity> = emptyList(),
    val last14DaysSessions: List<TimeSessionEntity> = emptyList(),
    val last30DaysSessions: List<TimeSessionEntity> = emptyList(),
    val allSessions: List<TimeSessionEntity> = emptyList(),
    val projectTotals: List<ProjectTimeTotal> = emptyList(),
    val todayEfficiency: FocusEfficiencySummary = FocusEfficiencySummary(0L, 0L, 0f, 0, 0),
    val weeklyEfficiency: FocusEfficiencySummary = FocusEfficiencySummary(0L, 0L, 0f, 0, 0),
    val efficiency14Days: FocusEfficiencySummary = FocusEfficiencySummary(0L, 0L, 0f, 0, 0),
    val efficiency30Days: FocusEfficiencySummary = FocusEfficiencySummary(0L, 0L, 0f, 0, 0),
    val overallEfficiency: FocusEfficiencySummary = FocusEfficiencySummary(0L, 0L, 0f, 0, 0),
    val dailyBuckets7Days: List<DailyProductivityBucket> = emptyList(),
    val dailyBuckets14Days: List<DailyProductivityBucket> = emptyList(),
    val dailyBuckets30Days: List<DailyProductivityBucket> = emptyList(),
    val projectDistribution7Days: List<ProjectDistributionItem> = emptyList(),
    val projectDistribution14Days: List<ProjectDistributionItem> = emptyList(),
    val projectDistribution30Days: List<ProjectDistributionItem> = emptyList(),
    val projectDistribution: List<ProjectDistributionItem> = emptyList(),
    val wastedReasonBreakdown7Days: List<WastedReasonBreakdown> = emptyList(),
    val wastedReasonBreakdown14Days: List<WastedReasonBreakdown> = emptyList(),
    val wastedReasonBreakdown30Days: List<WastedReasonBreakdown> = emptyList(),
    val wastedReasonBreakdown: List<WastedReasonBreakdown> = emptyList(),
    val taskBreakdowns: List<TaskTimeBreakdown> = emptyList(),
    val projectForecasts: List<ProjectForecast> = emptyList(),
    val streakSummary: StudyStreakSummary = StudyStreakSummary(0, 0L, TimeTrackerPrefs.DEFAULT_DAILY_GOAL_MINUTES, false),
    val overallVelocityHoursPerDay: Double = 0.0,
    val activeTimer: ActiveTimerState = ActiveTimerState(),
    val timerConfig: TimerConfigState = TimerConfigState()
)

sealed interface TimeTrackerExportState {
    data object Idle : TimeTrackerExportState
    data object Exporting : TimeTrackerExportState
    data class Success(val message: String) : TimeTrackerExportState
    data class Error(val message: String) : TimeTrackerExportState
}

/**
 * ViewModel for LabRAC's Study & Time Tracker (multi-mode timer, drift-free wall-clock sync,
 * daily goal & streak, 7/14/30d analytics, and Excel-ready UTF-8 CSV export).
 */
class TimeTrackerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TimeTrackerRepository(
        DatabaseProvider.getDatabase(application).timeTrackerDao()
    )

    private val _timerConfig = MutableStateFlow(
        TimerConfigState(
            selectedMode = TimeTrackerPrefs.getSelectedMode(application),
            pomodoroFocusMinutes = TimeTrackerPrefs.getPomodoroFocusMinutes(application),
            pomodoroBreakMinutes = TimeTrackerPrefs.getPomodoroBreakMinutes(application),
            countdownTargetMinutes = TimeTrackerPrefs.getCountdownTargetMinutes(application),
            dailyGoalMinutes = TimeTrackerPrefs.getDailyGoalMinutes(application),
            isMuted = TimeTrackerPrefs.isMuted(application)
        )
    )
    val timerConfig: StateFlow<TimerConfigState> = _timerConfig.asStateFlow()

    val activeTimerState: StateFlow<ActiveTimerState> = TimeTrackerStateHolder.state

    private val _exportState = MutableStateFlow<TimeTrackerExportState>(TimeTrackerExportState.Idle)
    val exportState: StateFlow<TimeTrackerExportState> = _exportState.asStateFlow()

    init {
        // Hydrate active timer snapshot from single persisted source of truth on startup.
        TimeTrackerController.hydrate(application)
    }

    private data class CoreDbSnapshot(
        val projects: List<ResearchProjectEntity>,
        val savedTasks: List<SavedTaskEntity>,
        val allSessions: List<TimeSessionEntity>,
        val projectTotals: List<ProjectTimeTotal>
    )

    private val dbFlow = combine(
        repository.allProjects,
        repository.allSavedTasks,
        repository.allSessions,
        repository.projectTotals
    ) { projects, savedTasks, allSessions, projectTotals ->
        CoreDbSnapshot(projects, savedTasks, allSessions, projectTotals)
    }

    val uiState: StateFlow<TimeTrackerUiState> = combine(
        dbFlow,
        TimeTrackerStateHolder.state,
        _timerConfig
    ) { db, activeTimer, config ->
        val projects = db.projects
        val savedTasks = db.savedTasks
        val allSessions = db.allSessions
        val projectTotals = db.projectTotals

        val now = System.currentTimeMillis()
        val (todayStart, todayEnd) = TimeTrackerRepository.todayBoundsMillis(now)
        val since7 = TimeTrackerRepository.startOfDaysAgoMillis(6, now)
        val since14 = TimeTrackerRepository.startOfDaysAgoMillis(13, now)
        val since30 = TimeTrackerRepository.startOfDaysAgoMillis(29, now)

        val todaySessions = allSessions.filter { it.startTimeMillis in todayStart until todayEnd }
        val last7Sessions = allSessions.filter { it.startTimeMillis >= since7 }
        val last14Sessions = allSessions.filter { it.startTimeMillis >= since14 }
        val last30Sessions = allSessions.filter { it.startTimeMillis >= since30 }
        val pinned = savedTasks.filter { it.isPinnedForQuickAccess }

        val todayEff = TimeTrackerAnalytics.computeFocusEfficiency(todaySessions)
        val weeklyEff = TimeTrackerAnalytics.computeFocusEfficiency(last7Sessions)
        val eff14 = TimeTrackerAnalytics.computeFocusEfficiency(last14Sessions)
        val eff30 = TimeTrackerAnalytics.computeFocusEfficiency(last30Sessions)
        val overallEff = TimeTrackerAnalytics.computeFocusEfficiency(allSessions)
        val overallVelocity = weeklyEff.productiveHours / 7.0

        val daily7 = TimeTrackerAnalytics.computeDailyBuckets(last7Sessions, days = 7, nowMillis = now)
        val daily14 = TimeTrackerAnalytics.computeDailyBuckets(last14Sessions, days = 14, nowMillis = now)
        val daily30 = TimeTrackerAnalytics.computeDailyBuckets(last30Sessions, days = 30, nowMillis = now)

        val dist7 = TimeTrackerAnalytics.computeProjectDistribution(projects, last7Sessions)
        val dist14 = TimeTrackerAnalytics.computeProjectDistribution(projects, last14Sessions)
        val dist30 = TimeTrackerAnalytics.computeProjectDistribution(projects, last30Sessions)
        val distAll = TimeTrackerAnalytics.computeProjectDistribution(projects, allSessions)

        val wasted7 = TimeTrackerAnalytics.computeWastedReasonBreakdown(last7Sessions)
        val wasted14 = TimeTrackerAnalytics.computeWastedReasonBreakdown(last14Sessions)
        val wasted30 = TimeTrackerAnalytics.computeWastedReasonBreakdown(last30Sessions)
        val wastedAll = TimeTrackerAnalytics.computeWastedReasonBreakdown(allSessions)

        val taskBreakdowns = TimeTrackerAnalytics.computeTaskBreakdowns(projects, savedTasks, allSessions)
        val forecasts = TimeTrackerAnalytics.computeProjectForecasts(
            projects = projects,
            allSessions = allSessions,
            last7DaysSessions = last7Sessions,
            nowMillis = now
        )
        val streak = TimeTrackerAnalytics.computeStudyStreak(
            sessions = allSessions,
            dailyGoalMinutes = config.dailyGoalMinutes,
            nowMillis = now
        )

        TimeTrackerUiState(
            projects = projects,
            savedTasks = savedTasks,
            pinnedTasks = pinned,
            todaySessions = todaySessions,
            last7DaysSessions = last7Sessions,
            last14DaysSessions = last14Sessions,
            last30DaysSessions = last30Sessions,
            allSessions = allSessions,
            projectTotals = projectTotals,
            todayEfficiency = todayEff,
            weeklyEfficiency = weeklyEff,
            efficiency14Days = eff14,
            efficiency30Days = eff30,
            overallEfficiency = overallEff,
            dailyBuckets7Days = daily7,
            dailyBuckets14Days = daily14,
            dailyBuckets30Days = daily30,
            projectDistribution7Days = dist7,
            projectDistribution14Days = dist14,
            projectDistribution30Days = dist30,
            projectDistribution = distAll,
            wastedReasonBreakdown7Days = wasted7,
            wastedReasonBreakdown14Days = wasted14,
            wastedReasonBreakdown30Days = wasted30,
            wastedReasonBreakdown = wastedAll,
            taskBreakdowns = taskBreakdowns,
            projectForecasts = forecasts,
            streakSummary = streak,
            overallVelocityHoursPerDay = overallVelocity,
            activeTimer = activeTimer,
            timerConfig = config
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TimeTrackerUiState(timerConfig = _timerConfig.value)
    )

    // --- Timer Config & Preferences ---

    fun selectTimerMode(mode: TimerMode) {
        TimeTrackerPrefs.setSelectedMode(getApplication(), mode)
        _timerConfig.value = _timerConfig.value.copy(selectedMode = mode)
    }

    fun setPomodoroPreset(focusMinutes: Int, breakMinutes: Int) {
        val safeFocus = focusMinutes.coerceIn(1, 180)
        val safeBreak = breakMinutes.coerceIn(1, 60)
        TimeTrackerPrefs.setPomodoroPreset(getApplication(), safeFocus, safeBreak)
        _timerConfig.value = _timerConfig.value.copy(
            pomodoroFocusMinutes = safeFocus,
            pomodoroBreakMinutes = safeBreak
        )
    }

    fun setCountdownTargetMinutes(minutes: Int) {
        val safe = minutes.coerceIn(1, 480)
        TimeTrackerPrefs.setCountdownTargetMinutes(getApplication(), safe)
        _timerConfig.value = _timerConfig.value.copy(countdownTargetMinutes = safe)
    }

    fun setDailyGoalMinutes(minutes: Int) {
        val safe = minutes.coerceIn(TimeTrackerPrefs.MIN_DAILY_GOAL_MINUTES, TimeTrackerPrefs.MAX_DAILY_GOAL_MINUTES)
        TimeTrackerPrefs.setDailyGoalMinutes(getApplication(), safe)
        _timerConfig.value = _timerConfig.value.copy(dailyGoalMinutes = safe)
    }

    fun toggleMuted() {
        val next = !_timerConfig.value.isMuted
        TimeTrackerPrefs.setMuted(getApplication(), next)
        _timerConfig.value = _timerConfig.value.copy(isMuted = next)
        val cur = TimeTrackerController.hydrate(getApplication())
        if (cur.isActive) {
            TimeTrackerController.commitStateDirectly(getApplication(), cur.copy(isMuted = next))
        }
    }

    fun syncTimerFromWallClock() {
        TimeTrackerController.hydrate(getApplication())
    }

    // --- Projects CRUD ---

    fun addProject(
        title: String,
        category: String,
        targetHours: Float,
        deadlineMillis: Long? = null,
        colorHex: String = "#7C3AED"
    ) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.insertProject(
                ResearchProjectEntity(
                    title = trimmed,
                    category = category.ifBlank { TimeTrackerConstants.PROJECT_CATEGORIES.first() },
                    targetHours = targetHours.coerceAtLeast(0f),
                    deadlineMillis = deadlineMillis,
                    colorHex = colorHex.ifBlank { "#7C3AED" },
                    createdAt = System.currentTimeMillis()
                )
            )
            TimeTrackerStateHolder.notifySurfaces(getApplication())
        }
    }

    fun updateProject(project: ResearchProjectEntity) {
        if (project.title.isBlank()) return
        viewModelScope.launch {
            repository.updateProject(project.copy(title = project.title.trim()))
            TimeTrackerStateHolder.notifySurfaces(getApplication())
        }
    }

    fun toggleProjectCompleted(project: ResearchProjectEntity) {
        viewModelScope.launch {
            repository.updateProject(project.copy(isCompleted = !project.isCompleted))
            TimeTrackerStateHolder.notifySurfaces(getApplication())
        }
    }

    fun deleteProject(projectId: Long) {
        viewModelScope.launch {
            repository.deleteProjectById(projectId)
            TimeTrackerStateHolder.notifySurfaces(getApplication())
        }
    }

    // --- Saved Tasks CRUD ---

    fun addSavedTask(
        projectId: Long,
        title: String,
        estimatedMinutes: Int? = null,
        isPinnedForQuickAccess: Boolean = false
    ) {
        val trimmed = title.trim()
        if (projectId <= 0L || trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.insertSavedTask(
                SavedTaskEntity(
                    projectId = projectId,
                    title = trimmed,
                    estimatedMinutes = estimatedMinutes?.takeIf { it > 0 },
                    isPinnedForQuickAccess = isPinnedForQuickAccess
                )
            )
            TimeTrackerStateHolder.notifySurfaces(getApplication())
        }
    }

    fun updateSavedTask(task: SavedTaskEntity) {
        if (task.title.isBlank()) return
        viewModelScope.launch {
            repository.updateSavedTask(task.copy(title = task.title.trim()))
            TimeTrackerStateHolder.notifySurfaces(getApplication())
        }
    }

    fun setTaskPinned(taskId: Long, pinned: Boolean) {
        viewModelScope.launch {
            repository.setTaskPinned(taskId, pinned)
            TimeTrackerStateHolder.notifySurfaces(getApplication())
        }
    }

    fun deleteSavedTask(taskId: Long) {
        viewModelScope.launch {
            repository.deleteSavedTaskById(taskId)
            TimeTrackerStateHolder.notifySurfaces(getApplication())
        }
    }

    // --- Manual / Historical Sessions CRUD ---

    fun addManualSession(
        projectId: Long,
        taskId: Long?,
        startTimeMillis: Long,
        endTimeMillis: Long,
        isWastedTime: Boolean = false,
        pauseReason: String? = null,
        note: String? = null
    ) {
        val safeEnd = endTimeMillis.coerceAtLeast(startTimeMillis)
        val durationSeconds = ((safeEnd - startTimeMillis) / 1000L).coerceAtLeast(1L)
        viewModelScope.launch {
            repository.recordSegment(
                projectId = projectId,
                taskId = taskId,
                startTimeMillis = startTimeMillis,
                endTimeMillis = safeEnd,
                durationSeconds = durationSeconds,
                isWastedTime = isWastedTime,
                pauseReason = pauseReason,
                note = note,
                timerMode = TimeTrackerConstants.MODE_MANUAL,
                minSeconds = 1L
            )
        }
    }

    fun updateSession(
        original: TimeSessionEntity,
        projectId: Long,
        taskId: Long?,
        startTimeMillis: Long,
        durationSeconds: Long,
        isWastedTime: Boolean,
        pauseReason: String?,
        note: String?
    ) {
        val safeDuration = durationSeconds.coerceAtLeast(1L)
        val endMillis = startTimeMillis + (safeDuration * 1000L)
        viewModelScope.launch {
            repository.updateSession(
                original.copy(
                    projectId = projectId,
                    taskId = taskId,
                    startTimeMillis = startTimeMillis,
                    endTimeMillis = endMillis,
                    durationSeconds = safeDuration,
                    isWastedTime = isWastedTime,
                    pauseReason = pauseReason?.takeIf { it.isNotBlank() },
                    note = note?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteSessionById(sessionId)
        }
    }

    // --- Live Timer Controls (delegated to Foreground Service) ---

    fun startTimer(project: ResearchProjectEntity, task: SavedTaskEntity? = null) {
        val cfg = _timerConfig.value
        val targetSeconds = when (cfg.selectedMode) {
            TimerMode.STOPWATCH -> 0L
            TimerMode.POMODORO -> cfg.pomodoroFocusMinutes * 60L
            TimerMode.COUNTDOWN -> cfg.countdownTargetMinutes * 60L
        }
        TimeTrackerService.startTask(
            context = getApplication(),
            projectId = project.id,
            projectTitle = project.title,
            projectColorHex = project.colorHex,
            taskId = task?.id,
            taskTitle = task?.title ?: project.title,
            mode = cfg.selectedMode,
            targetSeconds = targetSeconds,
            pomoFocusMinutes = cfg.pomodoroFocusMinutes,
            pomoBreakMinutes = cfg.pomodoroBreakMinutes
        )
    }

    fun startPomodoroBreak() {
        TimeTrackerService.startBreak(getApplication())
    }

    fun startNextPomodoroFocus() {
        TimeTrackerService.startNextFocus(getApplication())
    }

    fun pauseTimer(reason: String = TimeTrackerConstants.REASON_BREAK) {
        TimeTrackerService.pause(getApplication(), reason)
    }

    fun resumeTimer() {
        TimeTrackerService.resume(getApplication())
    }

    fun logDistraction(reason: String = TimeTrackerConstants.REASON_DISTRACTION) {
        TimeTrackerService.logDistraction(getApplication(), reason)
    }

    fun backToFocus() {
        TimeTrackerService.backToFocus(getApplication())
    }

    fun stopTimer() {
        TimeTrackerService.stop(getApplication())
    }

    // --- Excel-Ready UTF-8 CSV Export (SAF & FileProvider Share) ---

    fun suggestedExportFileName(): String = TimeTrackerCsvExporter.suggestedFileName()

    suspend fun buildCsvReport(): String = withContext(Dispatchers.IO) {
        val projects = repository.getAllProjectsOnce()
        val tasks = repository.getAllSavedTasksOnce()
        val sessions = repository.getAllSessionsOnce()
        val now = System.currentTimeMillis()
        val since7 = TimeTrackerRepository.startOfDaysAgoMillis(6, now)
        val last7 = sessions.filter { it.startTimeMillis >= since7 }
        val forecasts = TimeTrackerAnalytics.computeProjectForecasts(projects, sessions, last7, now)
        TimeTrackerCsvExporter.buildCsv(
            projects = projects,
            tasks = tasks,
            sessions = sessions,
            forecasts = forecasts,
            nowMillis = now
        )
    }

    fun exportCsvToUri(destinationUri: Uri) {
        _exportState.value = TimeTrackerExportState.Exporting
        viewModelScope.launch(Dispatchers.IO) {
            val csv = buildCsvReport()
            val ok = TimeTrackerCsvExporter.writeCsvToUri(getApplication(), destinationUri, csv)
            _exportState.value = if (ok) {
                TimeTrackerExportState.Success("Exported Excel-ready CSV successfully.")
            } else {
                TimeTrackerExportState.Error("Failed to save CSV file.")
            }
        }
    }

    suspend fun createShareCsvIntent(): Intent? = withContext(Dispatchers.IO) {
        val csv = buildCsvReport()
        TimeTrackerCsvExporter.createShareIntent(
            context = getApplication(),
            csvContent = csv,
            fileName = TimeTrackerCsvExporter.suggestedFileName()
        )
    }

    fun clearExportState() {
        _exportState.value = TimeTrackerExportState.Idle
    }
}
