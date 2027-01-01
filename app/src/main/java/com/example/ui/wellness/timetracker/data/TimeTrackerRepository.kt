package com.example.ui.wellness.timetracker.data

import kotlinx.coroutines.flow.Flow
import java.util.Calendar

/**
 * Offline-first repository abstracting [TimeTrackerDao] for the timer service,
 * Quick-Log overlay, home widget, and ViewModel.
 */
class TimeTrackerRepository(private val dao: TimeTrackerDao) {

    val allProjects: Flow<List<ResearchProjectEntity>> = dao.observeAllProjects()
    val allSavedTasks: Flow<List<SavedTaskEntity>> = dao.observeAllSavedTasks()
    val pinnedTasks: Flow<List<SavedTaskEntity>> = dao.observePinnedTasks()
    val allSessions: Flow<List<TimeSessionEntity>> = dao.observeAllSessions()
    val projectTotals: Flow<List<ProjectTimeTotal>> = dao.observeProjectTotals()

    fun observeTasksForProject(projectId: Long): Flow<List<SavedTaskEntity>> =
        dao.observeTasksForProject(projectId)

    fun observeSessionsForProject(projectId: Long): Flow<List<TimeSessionEntity>> =
        dao.observeSessionsForProject(projectId)

    fun observeTodaySessions(nowMillis: Long = System.currentTimeMillis()): Flow<List<TimeSessionEntity>> {
        val (start, end) = todayBoundsMillis(nowMillis)
        return dao.observeTodaySessions(start, end)
    }

    fun observeLast7DaysSessions(nowMillis: Long = System.currentTimeMillis()): Flow<List<TimeSessionEntity>> =
        dao.observeSessionsSince(startOfDaysAgoMillis(daysAgo = 6, nowMillis = nowMillis))

    fun observeLast14DaysSessions(nowMillis: Long = System.currentTimeMillis()): Flow<List<TimeSessionEntity>> =
        dao.observeSessionsSince(startOfDaysAgoMillis(daysAgo = 13, nowMillis = nowMillis))

    fun observeProjectTotalsSince(sinceMillis: Long): Flow<List<ProjectTimeTotal>> =
        dao.observeProjectTotalsSince(sinceMillis)

    // --- Projects CRUD ---

    suspend fun insertProject(project: ResearchProjectEntity): Long = dao.insertProject(project)
    suspend fun updateProject(project: ResearchProjectEntity) = dao.updateProject(project)
    suspend fun deleteProject(project: ResearchProjectEntity) = dao.deleteProject(project)
    suspend fun deleteProjectById(projectId: Long) = dao.deleteProjectById(projectId)
    suspend fun getProjectById(projectId: Long): ResearchProjectEntity? = dao.getProjectById(projectId)
    suspend fun getAllProjectsOnce(): List<ResearchProjectEntity> = dao.getAllProjectsOnce()

    // --- Tasks CRUD ---

    suspend fun insertSavedTask(task: SavedTaskEntity): Long = dao.insertSavedTask(task)
    suspend fun updateSavedTask(task: SavedTaskEntity) = dao.updateSavedTask(task)
    suspend fun deleteSavedTask(task: SavedTaskEntity) = dao.deleteSavedTask(task)
    suspend fun deleteSavedTaskById(taskId: Long) = dao.deleteSavedTaskById(taskId)
    suspend fun setTaskPinned(taskId: Long, pinned: Boolean) = dao.setTaskPinned(taskId, pinned)
    suspend fun getPinnedTasksOnce(): List<SavedTaskEntity> = dao.getPinnedTasksOnce()
    suspend fun getSavedTaskById(taskId: Long): SavedTaskEntity? = dao.getSavedTaskById(taskId)
    suspend fun getAllSavedTasksOnce(): List<SavedTaskEntity> = dao.getAllSavedTasksOnce()

    // --- Sessions CRUD ---

    suspend fun insertSession(session: TimeSessionEntity): Long = dao.insertSession(session)
    suspend fun updateSession(session: TimeSessionEntity) = dao.updateSession(session)
    suspend fun deleteSession(session: TimeSessionEntity) = dao.deleteSession(session)
    suspend fun deleteSessionById(sessionId: Long) = dao.deleteSessionById(sessionId)
    suspend fun getAllSessionsOnce(): List<TimeSessionEntity> = dao.getAllSessionsOnce()

    /**
     * Persists a completed productive or wasted segment if its duration is at least [minSeconds].
     */
    suspend fun recordSegment(
        projectId: Long,
        taskId: Long?,
        startTimeMillis: Long,
        endTimeMillis: Long,
        durationSeconds: Long,
        isWastedTime: Boolean,
        pauseReason: String? = null,
        note: String? = null,
        timerMode: String = TimeTrackerConstants.MODE_STOPWATCH,
        minSeconds: Long = 1L
    ): Long? {
        if (projectId <= 0L || durationSeconds < minSeconds) return null
        val safeEnd = endTimeMillis.coerceAtLeast(startTimeMillis)
        val session = TimeSessionEntity(
            projectId = projectId,
            taskId = taskId,
            startTimeMillis = startTimeMillis,
            endTimeMillis = safeEnd,
            durationSeconds = durationSeconds,
            isWastedTime = isWastedTime,
            pauseReason = pauseReason?.takeIf { it.isNotBlank() },
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            timerMode = timerMode.ifBlank { TimeTrackerConstants.MODE_STOPWATCH }
        )
        return dao.insertSession(session)
    }

    companion object {
        fun todayBoundsMillis(nowMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 1)
            return start to cal.timeInMillis
        }

        fun startOfDaysAgoMillis(daysAgo: Int, nowMillis: Long = System.currentTimeMillis()): Long {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, -daysAgo.coerceAtLeast(0))
            }
            return cal.timeInMillis
        }
    }
}
