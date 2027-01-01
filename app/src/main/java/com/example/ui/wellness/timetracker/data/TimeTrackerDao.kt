package com.example.ui.wellness.timetracker.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TimeTrackerDao {

    // --- Projects ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ResearchProjectEntity): Long

    @Update
    suspend fun updateProject(project: ResearchProjectEntity)

    @Delete
    suspend fun deleteProject(project: ResearchProjectEntity)

    @Query("DELETE FROM research_projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: Long)

    @Query("SELECT * FROM research_projects ORDER BY createdAt DESC")
    fun observeAllProjects(): Flow<List<ResearchProjectEntity>>

    @Query("SELECT * FROM research_projects ORDER BY createdAt DESC")
    suspend fun getAllProjectsOnce(): List<ResearchProjectEntity>

    @Query("SELECT * FROM research_projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: Long): ResearchProjectEntity?

    // --- Saved Tasks ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedTask(task: SavedTaskEntity): Long

    @Update
    suspend fun updateSavedTask(task: SavedTaskEntity)

    @Delete
    suspend fun deleteSavedTask(task: SavedTaskEntity)

    @Query("DELETE FROM saved_tasks WHERE id = :taskId")
    suspend fun deleteSavedTaskById(taskId: Long)

    @Query("SELECT * FROM saved_tasks ORDER BY isPinnedForQuickAccess DESC, title ASC")
    fun observeAllSavedTasks(): Flow<List<SavedTaskEntity>>

    @Query("SELECT * FROM saved_tasks WHERE projectId = :projectId ORDER BY isPinnedForQuickAccess DESC, title ASC")
    fun observeTasksForProject(projectId: Long): Flow<List<SavedTaskEntity>>

    @Query("SELECT * FROM saved_tasks WHERE isPinnedForQuickAccess = 1 ORDER BY title ASC")
    fun observePinnedTasks(): Flow<List<SavedTaskEntity>>

    @Query("SELECT * FROM saved_tasks WHERE isPinnedForQuickAccess = 1 ORDER BY title ASC")
    suspend fun getPinnedTasksOnce(): List<SavedTaskEntity>

    @Query("SELECT * FROM saved_tasks WHERE id = :taskId LIMIT 1")
    suspend fun getSavedTaskById(taskId: Long): SavedTaskEntity?

    @Query("SELECT * FROM saved_tasks ORDER BY title ASC")
    suspend fun getAllSavedTasksOnce(): List<SavedTaskEntity>

    @Query("UPDATE saved_tasks SET isPinnedForQuickAccess = :pinned WHERE id = :taskId")
    suspend fun setTaskPinned(taskId: Long, pinned: Boolean)

    // --- Time Sessions ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: TimeSessionEntity): Long

    @Update
    suspend fun updateSession(session: TimeSessionEntity)

    @Delete
    suspend fun deleteSession(session: TimeSessionEntity)

    @Query("DELETE FROM time_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Long)

    @Query("SELECT * FROM time_sessions ORDER BY startTimeMillis DESC")
    fun observeAllSessions(): Flow<List<TimeSessionEntity>>

    @Query("SELECT * FROM time_sessions ORDER BY startTimeMillis DESC")
    suspend fun getAllSessionsOnce(): List<TimeSessionEntity>

    @Query(
        """
        SELECT * FROM time_sessions
        WHERE startTimeMillis >= :dayStartMillis AND startTimeMillis < :dayEndMillis
        ORDER BY startTimeMillis DESC
        """
    )
    fun observeTodaySessions(dayStartMillis: Long, dayEndMillis: Long): Flow<List<TimeSessionEntity>>

    @Query(
        """
        SELECT * FROM time_sessions
        WHERE startTimeMillis >= :sinceMillis
        ORDER BY startTimeMillis DESC
        """
    )
    fun observeSessionsSince(sinceMillis: Long): Flow<List<TimeSessionEntity>>

    @Query(
        """
        SELECT * FROM time_sessions
        WHERE projectId = :projectId
        ORDER BY startTimeMillis DESC
        """
    )
    fun observeSessionsForProject(projectId: Long): Flow<List<TimeSessionEntity>>

    @Query(
        """
        SELECT
            projectId,
            COALESCE(SUM(CASE WHEN isWastedTime = 0 THEN durationSeconds ELSE 0 END), 0) AS productiveSeconds,
            COALESCE(SUM(CASE WHEN isWastedTime = 1 THEN durationSeconds ELSE 0 END), 0) AS wastedSeconds,
            COUNT(*) AS sessionCount
        FROM time_sessions
        GROUP BY projectId
        """
    )
    fun observeProjectTotals(): Flow<List<ProjectTimeTotal>>

    @Query(
        """
        SELECT
            projectId,
            COALESCE(SUM(CASE WHEN isWastedTime = 0 THEN durationSeconds ELSE 0 END), 0) AS productiveSeconds,
            COALESCE(SUM(CASE WHEN isWastedTime = 1 THEN durationSeconds ELSE 0 END), 0) AS wastedSeconds,
            COUNT(*) AS sessionCount
        FROM time_sessions
        WHERE startTimeMillis >= :sinceMillis
        GROUP BY projectId
        """
    )
    fun observeProjectTotalsSince(sinceMillis: Long): Flow<List<ProjectTimeTotal>>
}
