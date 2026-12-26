package com.example.ui.calculators.tlc

import com.example.data.settings.TlcReactionProfileBackupDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TlcElapsedTimeAndBackupTest {

    private fun ts(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun formatElapsedReactionTime_handlesAllRanges() {
        val start = ts(2026, 11, 23, 9, 30)

        // Same time, earlier time, and within 1 minute -> t = 0m
        assertEquals("t = 0m", TlcTimeUtils.formatElapsedReactionTime(start, start))
        assertEquals("t = 0m", TlcTimeUtils.formatElapsedReactionTime(start, start - 60_000L))
        assertEquals("t = 0m", TlcTimeUtils.formatElapsedReactionTime(start, start + 45_000L))

        // Under 1 hour
        assertEquals("t = 45m", TlcTimeUtils.formatElapsedReactionTime(start, ts(2026, 11, 23, 10, 15)))

        // Exact hours
        assertEquals("t = 2h", TlcTimeUtils.formatElapsedReactionTime(start, ts(2026, 11, 23, 11, 30)))

        // Hours and minutes
        assertEquals("t = 5h 56m", TlcTimeUtils.formatElapsedReactionTime(start, ts(2026, 11, 23, 15, 26)))

        // >= 24 hours
        assertEquals("t = 1d", TlcTimeUtils.formatElapsedReactionTime(start, ts(2026, 11, 24, 9, 30)))
        assertEquals("t = 2d 3h", TlcTimeUtils.formatElapsedReactionTime(start, ts(2026, 11, 25, 12, 30)))
        assertEquals("t = 1d 4h 15m", TlcTimeUtils.formatElapsedReactionTime(start, ts(2026, 11, 24, 13, 45)))
        assertEquals("t = 1d 20m", TlcTimeUtils.formatElapsedReactionTime(start, ts(2026, 11, 24, 9, 50)))
    }

    @Test
    fun overnightSuggestionAndDayOffsetCalculation_workAccurately() {
        val lateNightStart = ts(2026, 11, 23, 22, 0)

        assertTrue(TlcTimeUtils.shouldSuggestNextDay(lateNightStart, 8, 30))
        assertFalse(TlcTimeUtils.shouldSuggestNextDay(lateNightStart, 23, 15))

        val nextMorning = TlcTimeUtils.resolvePlateTimestampWithDayOffset(
            startMillis = lateNightStart,
            hourOfDay = 8,
            minute = 30,
            dayOffset = 1
        )
        assertEquals(1, TlcTimeUtils.computeDayOffset(lateNightStart, nextMorning))
        assertEquals("t = 10h 30m", TlcTimeUtils.formatElapsedReactionTime(lateNightStart, nextMorning))
        assertEquals("08:30 • t = 10h 30m", TlcTimeUtils.formatPlateDisplayLabel(lateNightStart, nextMorning))
    }

    @Test
    fun parseClockTime_validates24HourFormat() {
        assertEquals(9 to 30, TlcTimeUtils.parseClockTime("09:30"))
        assertEquals(9 to 5, TlcTimeUtils.parseClockTime("9:05"))
        assertEquals(15 to 26, TlcTimeUtils.parseClockTime(" 15:26 "))
        assertNull(TlcTimeUtils.parseClockTime("24:00"))
        assertNull(TlcTimeUtils.parseClockTime("12:60"))
        assertNull(TlcTimeUtils.parseClockTime("invalid"))
    }

    @Test
    fun legacyProfileBackupDto_restoresWithFallbackStartMillis() {
        val created = ts(2026, 11, 20, 14, 0)
        val legacyDto = TlcReactionProfileBackupDto(
            id = "legacy-profile-1",
            reactionName = "Old Suzuki Run",
            solventSystem = "Hexane:EtOAc 8:2",
            stationaryPhase = "NORMAL_PHASE_SILICA",
            notes = "Restored from old backup",
            createdAt = created,
            updatedAt = created + 3_600_000L,
            reactionStartMillis = null
        )

        val restored = legacyDto.toEntityOrNull()
        assertNotNull(restored)
        assertEquals(created, restored!!.reactionStartMillis)

        // When explicit reactionStartMillis is present, preserve it
        val explicitStart = ts(2026, 11, 20, 9, 30)
        val roundTripped = TlcReactionProfileBackupDto.fromEntity(
            restored.copy(reactionStartMillis = explicitStart)
        ).toEntityOrNull()
        assertEquals(explicitStart, roundTripped!!.reactionStartMillis)
    }

    @Test
    fun resolveEffectiveStartMillis_fallsBackToEarliestPlateWhenStartZero() {
        val created = ts(2026, 11, 23, 12, 0)
        val plate1Ts = ts(2026, 11, 23, 9, 30)
        val plate2Ts = ts(2026, 11, 23, 10, 15)
        val legacyProfile = TlcReactionProfile(
            id = "p1",
            reactionName = "Test",
            solventSystem = "Hexane:EtOAc 8:2",
            createdAt = created,
            updatedAt = created,
            reactionStartMillis = 0L
        )
        val plates = listOf(
            TlcPlateEntry(id = "a", profileId = "p1", timestamp = plate2Ts),
            TlcPlateEntry(id = "b", profileId = "p1", timestamp = plate1Ts)
        )

        assertEquals(plate1Ts, TlcTimeUtils.resolveEffectiveStartMillis(legacyProfile, plates))
        assertEquals(created, TlcTimeUtils.resolveEffectiveStartMillis(legacyProfile, emptyList()))
    }

    @Test
    fun analyzeReactionTimeline_usesAutoCalculatedElapsedLabelsWhenStartProvided() {
        val start = ts(2026, 11, 23, 9, 30)
        val second = ts(2026, 11, 23, 10, 15)
        val plates = listOf(
            TlcPlateEntry(
                id = "p1",
                profileId = "rxn",
                timestamp = start,
                timeLabel = "stale label",
                estimatedProgressPercent = 0,
                progressStatus = "0% (Not Started)"
            ),
            TlcPlateEntry(
                id = "p2",
                profileId = "rxn",
                timestamp = second,
                timeLabel = "stale label 2",
                estimatedProgressPercent = 64,
                progressStatus = "64% (In Progress)"
            )
        )

        val result = TlcAnalyzerEngine.analyzeReactionTimeline(plates, reactionStartMillis = start)
        assertTrue(result.trendSummary.contains("09:30 • t = 0m"))
        assertTrue(result.trendSummary.contains("10:15 • t = 45m"))
        assertTrue(result.plateSummaries[1].startsWith("10:15 • t = 45m:"))
    }
}
