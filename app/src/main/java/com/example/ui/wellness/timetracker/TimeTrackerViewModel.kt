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
import com.example.ui.wellness.timetracker.service.TimeTrackerService
import com.example.ui.wellness.timetracker.service.TimeTrackerStateHolder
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
 * Combined UI/domain state consumed by Phase 2 Compose screens and widgets.
 */
data class TimeTrackerUiState(
    val projects: List<ResearchProjectEntity> = emptyList(),
    val savedTasks: List<SavedTaskEntity> = emptyList(),
    val pinnedTasks: List<SavedTaskEntity> = emptyList(),
    val todaySessions: List<TimeSessionEntity> = emptyList(),
    val last7DaysSessions: List<TimeSessionEntity> = emptyList(),
    val last14DaysSessions: List<TimeSessionEntity> = emptyList(),
    val allSessions: List<TimeSessionEntity> = emptyList(),
    val projectTotals: List<ProjectTimeTotal> = emptyList(),
    val todayEfficiency: FocusEfficiencySummary = FocusEfficiencySummary(0L, 0L, 0f, 0, 0),
    val weeklyEfficiency: FocusEfficiencySummary = FocusEfficiencySummary(0L, 0L, 0f, 0, 0),
    val overallEfficiency: FocusEfficiencySummary = FocusEfficiencySummary(0L, 0L, 0f, 0, 0),
    val dailyBuckets7Days: List<DailyProductivityBucket> = emptyList(),
    val dailyBuckets14Days: List<DailyProductivityBucket> = emptyList(),
    val projectDistribution: List<ProjectDistributionItem> = emptyList(),
    val wastedReasonBreakdown: List<WastedReasonBreakdown> = emptyList(),
    val taskBreakdowns: List<TaskTimeBreakdown> = emptyList(),
    val projectForecasts: List<ProjectForecast> = emptyList(),
    val overallVelocityHoursPerDay: Double = 0.0,
    val activeTimer: ActiveTimerState = ActiveTimerState()
)

sealed interface TimeTrackerExportState {
    data object Idle : TimeTrackerExportState
    data object Exporting : TimeTrackerExportState
    data class Success(val message: String) : TimeTrackerExportState
    data class Error(val message: String) : TimeTrackerExportState
}

/**
 * ViewModel for LabRAC's Research & Study Time Tracker (Phase 1: Data, Service sync, Analytics,
 * Forecasting, and Excel-ready UTF-8 CSV Export).
 */
class TimeTrackerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TimeTrackerRepository(
        DatabaseProvider.getDatabase(application).timeTrackerDao()
    )

    val activeTimerState: StateFlow<ActiveTimerState> = TimeTrackerStateHolder.state

    private val _exportState = MutableStateFlow<TimeTrackerExportState>(TimeTrackerExportState.Idle)
    val exportState: StateFlow<TimeTrackerExportState> = _exportState.asStateFlow()

    val uiState: StateFlow<TimeTrackerUiState> = combine(
        repository.allProjects,
        repository.allSavedTasks,
        repository.allSessions,
        repository.projectTotals,
        TimeTrackerStateHolder.state
    ) { projects, savedTasks, allSessions, projectTotals, activeTimer ->
        val now = System.currentTimeMillis()
        val (todayStart, todayEnd) = TimeTrackerRepository.todayBoundsMillis(now)
        val since7 = TimeTrackerRepository.startOfDaysAgoMillis(6, now)
        val since14 = TimeTrackerRepository.startOfDaysAgoMillis(13, now)

        val todaySessions = allSessions.filter { it.startTimeMillis in todayStart until todayEnd }
        val last7Sessions = allSessions.filter { it.startTimeMillis >= since7 }
        val last14Sessions = allSessions.filter { it.startTimeMillis >= since14 }
        val pinned = savedTasks.filter { it.isPinnedForQuickAccess }

        val todayEff = TimeTrackerAnalytics.computeFocusEfficiency(todaySessions)
        val weeklyEff = TimeTrackerAnalytics.computeFocusEfficiency(last7Sessions)
        val overallEff = TimeTrackerAnalytics.computeFocusEfficiency(allSessions)
        val overallVelocity = weeklyEff.productiveHours / 7.0

        val daily7 = TimeTrackerAnalytics.computeDailyBuckets(last7Sessions, days = 7, nowMillis = now)
        val daily14 = TimeTrackerAnalytics.computeDailyBuckets(last14Sessions, days = 14, nowMillis = now)
        val distribution = TimeTrackerAnalytics.computeProjectDistribution(projects, allSessions)
        val wastedReasons = TimeTrackerAnalytics.computeWastedReasonBreakdown(allSessions)
        val taskBreakdowns = TimeTrackerAnalytics.computeTaskBreakdowns(projects, savedTasks, allSessions)
        val forecasts = TimeTrackerAnalytics.computeProjectForecasts(
            projects = projects,
            allSessions = allSessions,
            last7DaysSessions = last7Sessions,
            nowMillis = now
        )

        TimeTrackerUiState(
            projects = projects,
            savedTasks = savedTasks,
            pinnedTasks = pinned,
            todaySessions = todaySessions,
            last7DaysSessions = last7Sessions,
            last14DaysSessions = last14Sessions,
            allSessions = allSessions,
            projectTotals = projectTotals,
            todayEfficiency = todayEff,
            weeklyEfficiency = weeklyEff,
            overallEfficiency = overallEff,
            dailyBuckets7Days = daily7,
            dailyBuckets14Days = daily14,
            projectDistribution = distribution,
            wastedReasonBreakdown = wastedReasons,
            taskBreakdowns = taskBreakdowns,
            projectForecasts = forecasts,
            overallVelocityHoursPerDay = overallVelocity,
            activeTimer = activeTimer
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TimeTrackerUiState()
    )

    // --- Projects CRUD ---

    fun addProject(
        title: String,
        category: String,
        targetHours: Float,
        deadlineMillis: Long? = null,
        colorHex: String = "#1565C0"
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
                    colorHex = colorHex.ifBlank { "#1565C0" },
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
        pauseReason: String? = null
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
                pauseReason = pauseReason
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
        TimeTrackerService.startTask(
            context = getApplication(),
            projectId = project.id,
            projectTitle = project.title,
            projectColorHex = project.colorHex,
            taskId = task?.id,
            taskTitle = task?.title ?: project.title
        )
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

    /**
     * Writes the Excel-ready UTF-8-with-BOM CSV to a destination URI picked via SAF (`CreateDocument`).
     */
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

    /**
     * Creates a `FileProvider`-backed `ACTION_SEND` Intent to share the CSV report externally.
     */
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
