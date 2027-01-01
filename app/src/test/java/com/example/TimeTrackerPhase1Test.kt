package com.example

import com.example.ui.wellness.timetracker.analytics.ForecastStatus
import com.example.ui.wellness.timetracker.analytics.TimeTrackerAnalytics
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.SavedTaskEntity
import com.example.ui.wellness.timetracker.data.TimeSessionEntity
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import com.example.ui.wellness.timetracker.export.TimeTrackerCsvExporter
import com.example.ui.wellness.timetracker.service.TimeTrackerStateHolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeTrackerPhase1Test {

    private val msPerDay = 86_400_000L

    @Test
    fun focusEfficiency_computesRatioAndHandlesEmpty() {
        val empty = TimeTrackerAnalytics.computeFocusEfficiency(emptyList())
        assertEquals(0f, empty.efficiencyPercent, 1e-4f)
        assertEquals(0L, empty.totalSeconds)

        val sessions = listOf(
            TimeSessionEntity(id = 1, projectId = 1, taskId = 10, startTimeMillis = 0, endTimeMillis = 5400_000, durationSeconds = 5400, isWastedTime = false),
            TimeSessionEntity(id = 2, projectId = 1, taskId = 10, startTimeMillis = 5400_000, endTimeMillis = 7200_000, durationSeconds = 1800, isWastedTime = true, pauseReason = TimeTrackerConstants.REASON_DISTRACTION)
        )
        val summary = TimeTrackerAnalytics.computeFocusEfficiency(sessions)
        assertEquals(5400L, summary.productiveSeconds)
        assertEquals(1800L, summary.wastedSeconds)
        assertEquals(75.0f, summary.efficiencyPercent, 0.01f)
        assertEquals(2, summary.sessionCount)
        assertEquals(1, summary.wastedSessionCount)
    }

    @Test
    fun forecasting_identifiesOnTrackAndBehindProjects() {
        val now = 1_760_000_000_000L
        val onTrackProject = ResearchProjectEntity(
            id = 1,
            title = "Thesis Chapter 2",
            category = "Thesis",
            targetHours = 20f,
            deadlineMillis = now + (10 * msPerDay)
        )
        val behindProject = ResearchProjectEntity(
            id = 2,
            title = "XRD Analysis",
            category = "Lab",
            targetHours = 30f,
            deadlineMillis = now + (5 * msPerDay)
        )

        // 7-day productive hours: Project 1 = 14h (2.0 h/day), Project 2 = 7h (1.0 h/day)
        val weekSessions = listOf(
            TimeSessionEntity(id = 1, projectId = 1, startTimeMillis = now - msPerDay, endTimeMillis = now, durationSeconds = 14 * 3600L, isWastedTime = false),
            TimeSessionEntity(id = 2, projectId = 2, startTimeMillis = now - msPerDay, endTimeMillis = now, durationSeconds = 7 * 3600L, isWastedTime = false)
        )
        val forecasts = TimeTrackerAnalytics.computeProjectForecasts(
            projects = listOf(onTrackProject, behindProject),
            allSessions = weekSessions,
            last7DaysSessions = weekSessions,
            nowMillis = now
        )

        val onTrack = forecasts.first { it.projectId == 1L }
        assertEquals(ForecastStatus.ON_TRACK, onTrack.status)
        assertEquals("On Track", onTrack.statusMessage)
        assertNotNull(onTrack.estimatedCompletionDateMillis)
        assertEquals(2.0, onTrack.velocityHoursPerDay, 1e-4)

        val behind = forecasts.first { it.projectId == 2L }
        assertEquals(ForecastStatus.BEHIND, behind.status)
        assertTrue(behind.daysBehind > 0)
        assertTrue(behind.extraMinutesPerDayNeeded > 0)
        assertTrue(behind.statusMessage.contains("Behind by"))
        assertTrue(behind.statusMessage.contains("/day"))
    }

    @Test
    fun csvExport_includesUtf8BomPersianTextAndForecastsAndEscapesFormulas() {
        val now = 1_760_000_000_000L
        val project = ResearchProjectEntity(
            id = 1,
            title = "نگارش پایان‌نامه — Catalyst Study",
            category = "Thesis",
            targetHours = 40f,
            deadlineMillis = now + (10 * msPerDay)
        )
        val task = SavedTaskEntity(
            id = 10,
            projectId = 1,
            title = "=SUM(A1:A2) Synthesis, Step \"A\"",
            estimatedMinutes = 60,
            isPinnedForQuickAccess = true
        )
        val sessions = listOf(
            TimeSessionEntity(id = 1, projectId = 1, taskId = 10, startTimeMillis = now - 3_600_000L, endTimeMillis = now, durationSeconds = 3600L, isWastedTime = false),
            TimeSessionEntity(id = 2, projectId = 1, taskId = 10, startTimeMillis = now - 900_000L, endTimeMillis = now, durationSeconds = 900L, isWastedTime = true, pauseReason = TimeTrackerConstants.REASON_LAB_INTERRUPTION)
        )
        val forecasts = TimeTrackerAnalytics.computeProjectForecasts(listOf(project), sessions, sessions, now)
        val csv = TimeTrackerCsvExporter.buildCsv(
            projects = listOf(project),
            tasks = listOf(task),
            sessions = sessions,
            forecasts = forecasts,
            nowMillis = now
        )

        assertTrue("CSV must start with UTF-8 BOM for Excel Persian/English compatibility", csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("نگارش پایان‌نامه — Catalyst Study"))
        assertTrue(csv.contains("PROJECT FORECASTS"))
        assertTrue(csv.contains("TASK BREAKDOWN"))
        assertTrue(csv.contains("WASTED TIME SUMMARY"))
        assertTrue(csv.contains("ALL SESSIONS"))
        assertTrue(csv.contains(TimeTrackerConstants.REASON_LAB_INTERRUPTION))
        assertTrue("Formula-injection prefix must be neutralized", csv.contains("'=SUM(A1:A2)"))
        assertTrue("Embedded quotes must be RFC4180 escaped", csv.contains("\"\"A\"\""))
    }

    @Test
    fun formatElapsed_handlesSubHourAndMultiHour() {
        assertEquals("00:00", TimeTrackerStateHolder.formatElapsed(0))
        assertEquals("05:09", TimeTrackerStateHolder.formatElapsed(309))
        assertEquals("1:02:03", TimeTrackerStateHolder.formatElapsed(3723))
    }
}
