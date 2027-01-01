package com.example

import com.example.ui.wellness.timetracker.analytics.ForecastStatus
import com.example.ui.wellness.timetracker.analytics.TimeTrackerAnalytics
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.SavedTaskEntity
import com.example.ui.wellness.timetracker.data.TimeSessionEntity
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import com.example.ui.wellness.timetracker.export.TimeTrackerCsvExporter
import com.example.ui.wellness.timetracker.service.ActiveTimerState
import com.example.ui.wellness.timetracker.service.TimeTrackerStateHolder
import com.example.ui.wellness.timetracker.service.TimeTrackerTransitions
import com.example.ui.wellness.timetracker.service.TimerMode
import com.example.ui.wellness.timetracker.service.TimerPhase
import com.example.ui.wellness.timetracker.service.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals(0.6, onTrack.requiredHoursPerDay, 1e-4)

        val behind = forecasts.first { it.projectId == 2L }
        assertEquals(ForecastStatus.BEHIND, behind.status)
        assertTrue(behind.daysBehind > 0)
        assertTrue(behind.extraMinutesPerDayNeeded > 0)
        assertTrue(behind.statusMessage.contains("Behind by"))
        assertTrue(behind.statusMessage.contains("/day"))
    }

    @Test
    fun forecasting_guardsUnder15MinutesAndShowsRequiredPace() {
        val now = 1_760_000_000_000L
        val project = ResearchProjectEntity(
            id = 10,
            title = "resaleh",
            category = "Thesis",
            targetHours = 20f,
            deadlineMillis = now + (10 * msPerDay)
        )
        // Only 6 seconds logged (previously produced year 2224 / 6166 bug!)
        val tinySession = listOf(
            TimeSessionEntity(id = 1, projectId = 10, startTimeMillis = now - 6_000L, endTimeMillis = now, durationSeconds = 6L, isWastedTime = false)
        )
        val forecast = TimeTrackerAnalytics.computeProjectForecasts(
            projects = listOf(project),
            allSessions = tinySession,
            last7DaysSessions = tinySession,
            nowMillis = now
        ).single()

        assertEquals(ForecastStatus.INSUFFICIENT_DATA, forecast.status)
        assertEquals("Log ≥ 15m to estimate finish date", forecast.statusMessage)
        assertNull("Must NOT compute projected finish date with < 15m logged", forecast.estimatedCompletionDateMillis)
        assertEquals(0, forecast.daysBehind)
        assertFalse(forecast.isBeyondFiveYears)
        assertEquals(2.0, forecast.requiredHoursPerDay, 0.01)
    }

    @Test
    fun forecasting_clampsBeyondFiveYearsAndHandlesOverdueWithoutMillionDays() {
        val now = 1_760_000_000_000L
        val hugeProject = ResearchProjectEntity(
            id = 11,
            title = "Long Monograph",
            category = "Thesis",
            targetHours = 500f,
            deadlineMillis = now - (3 * msPerDay)
        )
        // 30 min logged in last 7 days => velocity = 0.5 / 7 = 0.0714 h/day (>= 0.05)
        // Remaining ~499.5h / 0.0714 ≈ 6993 days (> 5 years = 1825 days)
        val session = listOf(
            TimeSessionEntity(id = 1, projectId = 11, startTimeMillis = now - 1800_000L, endTimeMillis = now, durationSeconds = 1800L, isWastedTime = false)
        )
        val forecast = TimeTrackerAnalytics.computeProjectForecasts(
            projects = listOf(hugeProject),
            allSessions = session,
            last7DaysSessions = session,
            nowMillis = now
        ).single()

        assertTrue(forecast.isBeyondFiveYears)
        assertNull("Must NOT return year 2224/6166 date when > 5 years out", forecast.estimatedCompletionDateMillis)
        assertTrue(forecast.statusMessage.contains("> 5 years at current pace"))
        assertEquals(3, forecast.daysBehind)
        assertTrue("Required pace must be computed even when overdue", forecast.requiredHoursPerDay > 400.0)
    }

    @Test
    fun forecasting_respectsManualIsCompletedFlag() {
        val now = 1_760_000_000_000L
        val doneProject = ResearchProjectEntity(
            id = 12,
            title = "Finished Paper",
            category = "Writing",
            targetHours = 40f,
            deadlineMillis = now + (5 * msPerDay),
            isCompleted = true
        )
        val forecast = TimeTrackerAnalytics.computeProjectForecasts(
            projects = listOf(doneProject),
            allSessions = emptyList(),
            last7DaysSessions = emptyList(),
            nowMillis = now
        ).single()

        assertEquals(ForecastStatus.COMPLETED, forecast.status)
        assertTrue(forecast.isCompleted)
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
            TimeSessionEntity(id = 1, projectId = 1, taskId = 10, startTimeMillis = now - 3_600_000L, endTimeMillis = now, durationSeconds = 3600L, isWastedTime = false, note = "XRD data fitting"),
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
        assertTrue(csv.contains("XRD data fitting"))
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

    @Test
    fun formatPace_formatsCleanly() {
        assertEquals("2h", TimeTrackerAnalytics.formatPace(2.0))
        assertEquals("1h 26m", TimeTrackerAnalytics.formatPace(1.433))
        assertEquals("45m", TimeTrackerAnalytics.formatPace(0.75))
    }

    @Test
    fun studyStreak_countsConsecutiveDaysAppliesGraceAndComputesGoalProgress() {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.OCTOBER, 15, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val todayNoon = cal.timeInMillis
        fun daysAgo(days: Int): Long = (cal.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.DAY_OF_YEAR, -days)
        }.timeInMillis

        // 3 consecutive days (today 2h, yesterday 30m, 2 days ago 15m), gap on day -3, extra on day -4
        val activeSessions = listOf(
            TimeSessionEntity(id = 1, projectId = 1, startTimeMillis = todayNoon, endTimeMillis = todayNoon + 7200_000L, durationSeconds = 7200L, isWastedTime = false),
            TimeSessionEntity(id = 2, projectId = 1, startTimeMillis = daysAgo(1), endTimeMillis = daysAgo(1) + 1800_000L, durationSeconds = 1800L, isWastedTime = false),
            TimeSessionEntity(id = 3, projectId = 1, startTimeMillis = daysAgo(2), endTimeMillis = daysAgo(2) + 900_000L, durationSeconds = 900L, isWastedTime = false),
            TimeSessionEntity(id = 4, projectId = 1, startTimeMillis = daysAgo(4), endTimeMillis = daysAgo(4) + 3600_000L, durationSeconds = 3600L, isWastedTime = false),
            // Wasted time today should NOT count toward streak or goal
            TimeSessionEntity(id = 5, projectId = 1, startTimeMillis = todayNoon, endTimeMillis = todayNoon + 1800_000L, durationSeconds = 1800L, isWastedTime = true)
        )
        val summary = TimeTrackerAnalytics.computeStudyStreak(activeSessions, dailyGoalMinutes = 120, nowMillis = todayNoon)
        assertEquals(3, summary.currentStreakDays)
        assertEquals(7200L, summary.todayProductiveSeconds)
        assertTrue(summary.isTodayGoalMet)
        assertEquals(1.0f, summary.goalProgress, 1e-4f)

        // Grace case: today < 15m (10m logged), yesterday & 2 days ago >= 15m -> streak stays 2
        val graceSessions = listOf(
            TimeSessionEntity(id = 1, projectId = 1, startTimeMillis = todayNoon, endTimeMillis = todayNoon + 600_000L, durationSeconds = 600L, isWastedTime = false),
            TimeSessionEntity(id = 2, projectId = 1, startTimeMillis = daysAgo(1), endTimeMillis = daysAgo(1) + 1200_000L, durationSeconds = 1200L, isWastedTime = false),
            TimeSessionEntity(id = 3, projectId = 1, startTimeMillis = daysAgo(2), endTimeMillis = daysAgo(2) + 900_000L, durationSeconds = 900L, isWastedTime = false)
        )
        val grace = TimeTrackerAnalytics.computeStudyStreak(graceSessions, dailyGoalMinutes = 120, nowMillis = todayNoon)
        assertEquals(2, grace.currentStreakDays)
        assertFalse(grace.isTodayGoalMet)
        assertEquals(600f / 7200f, grace.goalProgress, 1e-4f)

        // Broken streak: today 0m and yesterday 10m -> streak 0
        val brokenSessions = listOf(
            TimeSessionEntity(id = 1, projectId = 1, startTimeMillis = daysAgo(1), endTimeMillis = daysAgo(1) + 600_000L, durationSeconds = 600L, isWastedTime = false),
            TimeSessionEntity(id = 2, projectId = 1, startTimeMillis = daysAgo(2), endTimeMillis = daysAgo(2) + 3600_000L, durationSeconds = 3600L, isWastedTime = false)
        )
        val broken = TimeTrackerAnalytics.computeStudyStreak(brokenSessions, dailyGoalMinutes = 120, nowMillis = todayNoon)
        assertEquals(0, broken.currentStreakDays)
        assertEquals(0f, broken.goalProgress, 1e-4f)
    }

    @Test
    fun activeTimerState_computesCountdownAndDisplaySecondsPerMode() {
        val stopwatch = ActiveTimerState(
            phase = TimerPhase.RUNNING,
            mode = TimerMode.STOPWATCH,
            totalProductiveSeconds = 120L,
            segmentElapsedSeconds = 45L
        )
        assertFalse(stopwatch.isCountDownDisplay)
        assertEquals(165L, stopwatch.displayElapsedSeconds)
        assertEquals(0L, stopwatch.remainingSeconds)

        val pomodoroFocus = ActiveTimerState(
            phase = TimerPhase.RUNNING,
            mode = TimerMode.POMODORO,
            targetDurationSeconds = 1500L,
            totalProductiveSeconds = 300L,
            segmentElapsedSeconds = 100L,
            isPomodoroBreak = false
        )
        assertTrue(pomodoroFocus.isCountDownDisplay)
        assertEquals(1100L, pomodoroFocus.remainingSeconds)
        assertEquals(1100L, pomodoroFocus.displayElapsedSeconds)

        val pomodoroBreak = ActiveTimerState(
            phase = TimerPhase.RUNNING,
            mode = TimerMode.POMODORO,
            targetDurationSeconds = 300L,
            totalProductiveSeconds = 0L,
            segmentElapsedSeconds = 90L,
            isPomodoroBreak = true
        )
        assertTrue(pomodoroBreak.isCountDownDisplay)
        assertEquals(210L, pomodoroBreak.remainingSeconds)
        assertEquals(210L, pomodoroBreak.displayElapsedSeconds)

        val countdownDistracted = ActiveTimerState(
            phase = TimerPhase.DISTRACTION,
            mode = TimerMode.COUNTDOWN,
            targetDurationSeconds = 1800L,
            totalProductiveSeconds = 600L,
            segmentElapsedSeconds = 30L
        )
        assertFalse(countdownDistracted.isCountDownDisplay)
        assertEquals(1200L, countdownDistracted.remainingSeconds)
        assertEquals(30L, countdownDistracted.displayElapsedSeconds)

        val countdownClamped = ActiveTimerState(
            phase = TimerPhase.RUNNING,
            mode = TimerMode.COUNTDOWN,
            targetDurationSeconds = 60L,
            totalProductiveSeconds = 0L,
            segmentElapsedSeconds = 95L
        )
        assertEquals(0L, countdownClamped.remainingSeconds)
        assertEquals(0L, countdownClamped.displayElapsedSeconds)
    }

    @Test
    fun csvExport_includesTimerModeColumnAndValues() {
        val now = 1_760_000_000_000L
        val project = ResearchProjectEntity(id = 1, title = "NMR Lab", category = "Lab", targetHours = 10f)
        val sessions = listOf(
            TimeSessionEntity(id = 1, projectId = 1, startTimeMillis = now - 1500_000L, endTimeMillis = now, durationSeconds = 1500L, timerMode = TimeTrackerConstants.MODE_POMODORO),
            TimeSessionEntity(id = 2, projectId = 1, startTimeMillis = now - 3600_000L, endTimeMillis = now, durationSeconds = 3600L, timerMode = TimeTrackerConstants.MODE_MANUAL),
            TimeSessionEntity(id = 3, projectId = 1, startTimeMillis = now - 600_000L, endTimeMillis = now, durationSeconds = 600L, timerMode = TimeTrackerConstants.MODE_STOPWATCH)
        )
        val csv = TimeTrackerCsvExporter.buildCsv(
            projects = listOf(project),
            tasks = emptyList(),
            sessions = sessions,
            forecasts = emptyList(),
            nowMillis = now
        )
        assertTrue(csv.contains("Timer Mode"))
        assertTrue(csv.contains(TimeTrackerConstants.MODE_POMODORO))
        assertTrue(csv.contains(TimeTrackerConstants.MODE_MANUAL))
        assertTrue(csv.contains(TimeTrackerConstants.MODE_STOPWATCH))
    }

    @Test
    fun transitions_pauseResumePreservesExactMillisecondsAcrossCycles() {
        val t0 = 1_760_000_000_000L
        val started = TimeTrackerTransitions.startFresh(
            previous = ActiveTimerState(),
            projectId = 1L,
            projectTitle = "Synthesis",
            projectColorHex = "#7C3AED",
            taskId = 10L,
            taskTitle = "Reflux",
            mode = TimerMode.STOPWATCH,
            targetDurationMillis = 0L,
            pomodoroFocusMinutes = 25,
            pomodoroBreakMinutes = 5,
            cycle = 1,
            isBreak = false,
            isMuted = false,
            nowWall = t0
        ).nextState

        // Run for 01:26.450
        val tPause1 = t0 + 86_450L
        val paused1 = TimeTrackerTransitions.pause(started, TimeTrackerConstants.REASON_BREAK, tPause1).nextState
        assertEquals(TimerStatus.PAUSED, paused1.status)
        assertEquals(0L, paused1.segmentStartEpochMillis)
        assertEquals(86_450L, paused1.accumulatedElapsedMillis)
        assertEquals(86L, paused1.displayElapsedSeconds(tPause1 + 60_000L))

        // Wait 30s paused, then resume — elapsed MUST remain 86_450ms (never reset to 00:00)
        val tResume1 = tPause1 + 30_000L
        val resumed1 = TimeTrackerTransitions.resume(paused1, tResume1).nextState
        assertEquals(TimerStatus.FOCUSING, resumed1.status)
        assertEquals(tResume1, resumed1.segmentStartEpochMillis)
        assertEquals(86_450L, resumed1.accumulatedElapsedMillis)
        assertEquals(86_450L, resumed1.elapsedMillis(tResume1))

        // Run 10s more -> 96_450ms (01:36)
        val tPause2 = tResume1 + 10_000L
        val paused2 = TimeTrackerTransitions.pause(resumed1, TimeTrackerConstants.REASON_BREAK, tPause2).nextState
        assertEquals(96_450L, paused2.accumulatedElapsedMillis)
        assertEquals(96L, paused2.displayElapsedSeconds(tPause2 + 120_000L))
    }

    @Test
    fun transitions_distractionAndBackToFocusPreservesFocusAndCommitsDistraction() {
        val t0 = 1_760_000_000_000L
        val started = TimeTrackerTransitions.startFresh(
            previous = ActiveTimerState(),
            projectId = 2L,
            projectTitle = "Thesis",
            projectColorHex = "#10B981",
            taskId = 20L,
            taskTitle = "Methods",
            mode = TimerMode.STOPWATCH,
            targetDurationMillis = 0L,
            pomodoroFocusMinutes = 25,
            pomodoroBreakMinutes = 5,
            cycle = 1,
            isBreak = false,
            isMuted = false,
            nowWall = t0
        ).nextState

        // Focus 39s, then enter distraction for 15s
        val tDistract = t0 + 39_000L
        val distracted = TimeTrackerTransitions.enterDistraction(
            started,
            TimeTrackerConstants.REASON_LAB_INTERRUPTION,
            tDistract
        ).nextState
        assertEquals(TimerStatus.DISTRACTION, distracted.status)
        assertEquals(39_000L, distracted.accumulatedElapsedMillis)
        assertEquals(15L, distracted.displayElapsedSeconds(tDistract + 15_000L))

        // Back to Focus after 15s distraction -> commits 15s wasted & restores exact 39s focus clock
        val tBack = tDistract + 15_000L
        val backResult = TimeTrackerTransitions.backToFocus(distracted, tBack)
        assertEquals(1, backResult.commits.size)
        val wastedCommit = backResult.commits.single()
        assertTrue(wastedCommit.isWastedTime)
        assertEquals(15L, wastedCommit.durationSeconds)
        assertEquals(TimeTrackerConstants.REASON_LAB_INTERRUPTION, wastedCommit.pauseReason)

        val resumedFocus = backResult.nextState
        assertEquals(TimerStatus.FOCUSING, resumedFocus.status)
        assertEquals(39_000L, resumedFocus.accumulatedElapsedMillis)
        assertEquals(39L, resumedFocus.displayElapsedSeconds(tBack))
        assertEquals(44L, resumedFocus.displayElapsedSeconds(tBack + 5_000L))
    }

    @Test
    fun transitions_stopFromDistractionCommitsBothSegmentsAndResetsToIdle() {
        val t0 = 1_760_000_000_000L
        val started = TimeTrackerTransitions.startFresh(
            previous = ActiveTimerState(),
            projectId = 3L,
            projectTitle = "Spectroscopy",
            projectColorHex = "#3B82F6",
            taskId = 30L,
            taskTitle = "Peak Fit",
            mode = TimerMode.STOPWATCH,
            targetDurationMillis = 0L,
            pomodoroFocusMinutes = 25,
            pomodoroBreakMinutes = 5,
            cycle = 1,
            isBreak = false,
            isMuted = false,
            nowWall = t0
        ).nextState

        val distracted = TimeTrackerTransitions.enterDistraction(
            started,
            TimeTrackerConstants.REASON_DISTRACTION,
            t0 + 25_000L
        ).nextState

        val stopResult = TimeTrackerTransitions.stop(distracted, t0 + 35_000L)
        assertEquals(TimerStatus.IDLE, stopResult.nextState.status)
        assertEquals(2, stopResult.commits.size)
        val prod = stopResult.commits.first { !it.isWastedTime }
        val wasted = stopResult.commits.first { it.isWastedTime }
        assertEquals(25L, prod.durationSeconds)
        assertEquals(10L, wasted.durationSeconds)
    }

    @Test
    fun transitions_stopUnderFiveSecondsDiscardsWithMessage() {
        val t0 = 1_760_000_000_000L
        val started = TimeTrackerTransitions.startFresh(
            previous = ActiveTimerState(),
            projectId = 4L,
            projectTitle = "Short",
            projectColorHex = "#F59E0B",
            taskId = null,
            taskTitle = "Quick Check",
            mode = TimerMode.STOPWATCH,
            targetDurationMillis = 0L,
            pomodoroFocusMinutes = 25,
            pomodoroBreakMinutes = 5,
            cycle = 1,
            isBreak = false,
            isMuted = false,
            nowWall = t0
        ).nextState

        val stopResult = TimeTrackerTransitions.stop(started, t0 + 3_200L)
        assertEquals(TimerStatus.IDLE, stopResult.nextState.status)
        assertTrue(stopResult.commits.isEmpty())
        assertEquals("Session under 5s discarded", stopResult.eventMessage)
    }
}
