package com.example.ui.calculators.stopwatch

import org.junit.Assert.assertEquals
import org.junit.Test

class StopwatchLapEngineTest {

    @Test
    fun testSequentialLapSplitsAndCumulativeTotals() {
        val lap1 = StopwatchLapEngine.createLap(
            existingLaps = emptyList(),
            nextId = 1,
            currentElapsedMs = 15_000L
        )
        assertEquals(1, lap1.lapNumber)
        assertEquals(15_000L, lap1.lapSplitTimeMs)
        assertEquals(15_000L, lap1.totalElapsedTimeMs)

        val lap2 = StopwatchLapEngine.createLap(
            existingLaps = listOf(lap1),
            nextId = 2,
            currentElapsedMs = 42_000L
        )
        assertEquals(2, lap2.lapNumber)
        assertEquals(27_000L, lap2.lapSplitTimeMs)
        assertEquals(42_000L, lap2.totalElapsedTimeMs)

        val lap3 = StopwatchLapEngine.createLap(
            existingLaps = listOf(lap2, lap1),
            nextId = 3,
            currentElapsedMs = 90_000L
        )
        assertEquals(3, lap3.lapNumber)
        assertEquals(48_000L, lap3.lapSplitTimeMs)
        assertEquals(90_000L, lap3.totalElapsedTimeMs)
    }

    @Test
    fun testDeletingMiddleLapDoesNotBreakNextSplit() {
        val lap1 = StopwatchLapEngine.createLap(emptyList(), 1, 10_000L)
        val lap2 = StopwatchLapEngine.createLap(listOf(lap1), 2, 30_000L)
        // Remove lap1; next lap still splits from highest recorded total (30s)
        val lap3 = StopwatchLapEngine.createLap(listOf(lap2), 3, 55_000L)
        assertEquals(3, lap3.lapNumber)
        assertEquals(25_000L, lap3.lapSplitTimeMs)
        assertEquals(55_000L, lap3.totalElapsedTimeMs)
    }
}
