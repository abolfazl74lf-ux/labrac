package com.example

import com.example.ui.calculators.physical.kinetics.KineticDataMode
import com.example.ui.calculators.physical.kinetics.KineticDataPoint
import com.example.ui.calculators.physical.kinetics.KineticExperiment
import com.example.ui.calculators.physical.kinetics.KineticSamples
import com.example.ui.calculators.physical.kinetics.KineticTempUnit
import com.example.ui.calculators.physical.kinetics.KineticTimeUnit
import com.example.ui.calculators.physical.kinetics.KineticYUnit
import com.example.ui.calculators.physical.kinetics.filterKineticExperiments
import com.example.ui.calculators.physical.kinetics.parseCsvKineticPoints
import com.example.ui.calculators.physical.kinetics.sortKineticPointsByTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KineticExperimentsModelsTest {

    @Test
    fun parseCsv_handlesCommaTabSpaceAndSkipsHeaders() {
        val raw = """
            time (min), Abs
            # sample run
            0, 1.200
            5	0.985
            10   0.802
            15; 0.658
            invalid_row
            20, 0.538
        """.trimIndent()

        val result = parseCsvKineticPoints(raw)
        assertEquals(5, result.points.size)
        assertEquals(2, result.skippedLines)
        assertEquals(0.0, result.points[0].timeValue!!, 1e-9)
        assertEquals(1.200, result.points[0].yValue!!, 1e-9)
        assertEquals(5.0, result.points[1].timeValue!!, 1e-9)
        assertEquals(0.985, result.points[1].yValue!!, 1e-9)
        assertEquals(10.0, result.points[2].timeValue!!, 1e-9)
        assertEquals(0.802, result.points[2].yValue!!, 1e-9)
        assertEquals(15.0, result.points[3].timeValue!!, 1e-9)
        assertEquals(0.658, result.points[3].yValue!!, 1e-9)
        assertEquals(20.0, result.points[4].timeValue!!, 1e-9)
        assertEquals(0.538, result.points[4].yValue!!, 1e-9)
    }

    @Test
    fun allFourSamples_containValidSortedRealisticPoints() {
        assertEquals(4, KineticSamples.all.size)
        KineticSamples.all.forEach { sample ->
            val pts = sample.toDataPoints()
            assertTrue("${sample.id} should have at least 8 points", pts.size >= 8)
            assertTrue("${sample.id} points should all be numeric", pts.all { it.isValidNumeric })
            val times = pts.mapNotNull { it.timeValue }
            assertEquals("${sample.id} should be sorted ascending", times.sorted(), times)
        }
    }

    @Test
    fun sortKineticPointsByTime_ordersNumericAscendingAndKeepsBlanksLast() {
        val unsorted = listOf(
            KineticDataPoint(id = "a", timeText = "30", valueText = "0.36"),
            KineticDataPoint(id = "b", timeText = "", valueText = ""),
            KineticDataPoint(id = "c", timeText = "5", valueText = "0.98"),
            KineticDataPoint(id = "d", timeText = "0", valueText = "1.20")
        )
        val sorted = sortKineticPointsByTime(unsorted)
        assertEquals(listOf("d", "c", "a", "b"), sorted.map { it.id })
    }

    @Test
    fun filterKineticExperiments_matchesNameModeBestModelAndTemp() {
        val exp1 = KineticExperiment(
            id = "1",
            name = "Methylene Blue Decay",
            mode = KineticDataMode.DECAY,
            timeUnit = KineticTimeUnit.MINUTES,
            yUnit = KineticYUnit.AU,
            tempText = "25",
            tempUnit = KineticTempUnit.CELSIUS,
            bestModelName = "First-Order",
            bestModelR2 = 0.9987
        )
        val exp2 = KineticExperiment(
            id = "2",
            name = "Hydrogel Adsorption",
            mode = KineticDataMode.UPTAKE,
            timeUnit = KineticTimeUnit.MINUTES,
            yUnit = KineticYUnit.MG_PER_G,
            tempText = "37",
            tempUnit = KineticTempUnit.CELSIUS,
            bestModelName = "Pseudo-2nd",
            bestModelR2 = 0.9992
        )
        val all = listOf(exp1, exp2)

        assertEquals(2, filterKineticExperiments(all, "").size)
        assertEquals(listOf("1"), filterKineticExperiments(all, "methylene").map { it.id })
        assertEquals(listOf("2"), filterKineticExperiments(all, "pseudo-2nd").map { it.id })
        assertEquals(listOf("2"), filterKineticExperiments(all, "uptake").map { it.id })
        assertEquals(listOf("1"), filterKineticExperiments(all, "25 °c").map { it.id })
        assertNotNull(exp2.formattedBestModelPill)
        assertTrue(exp2.formattedBestModelPill!!.contains("Pseudo-2nd"))
        assertTrue(exp2.formattedBestModelPill!!.contains("0.999"))
    }

    @Test
    fun akaikeEvidenceAndBestHalfLifePill_workCorrectly() {
        assertEquals(
            com.example.ui.calculators.physical.kinetics.AkaikeEvidence.BEST,
            com.example.ui.calculators.physical.kinetics.classifyAkaikeEvidence(0.0)
        )
        assertEquals(
            com.example.ui.calculators.physical.kinetics.AkaikeEvidence.STRONG,
            com.example.ui.calculators.physical.kinetics.classifyAkaikeEvidence(1.8)
        )
        assertEquals(
            com.example.ui.calculators.physical.kinetics.AkaikeEvidence.MODERATE,
            com.example.ui.calculators.physical.kinetics.classifyAkaikeEvidence(5.5)
        )
        assertEquals(
            com.example.ui.calculators.physical.kinetics.AkaikeEvidence.WEAK,
            com.example.ui.calculators.physical.kinetics.classifyAkaikeEvidence(9.2)
        )

        val exp = KineticExperiment(
            id = "e1",
            name = "Decay Run",
            mode = KineticDataMode.DECAY,
            timeUnit = KineticTimeUnit.MINUTES,
            yUnit = KineticYUnit.AU,
            bestHalfLife = 14.23
        )
        assertEquals("t½ 14.23 min", exp.formattedBestHalfLifePill)
    }

    @Test
    fun dataSignature_changesWhenPointsOrModeChange() {
        val base = KineticExperiment(
            id = "sig1",
            mode = KineticDataMode.DECAY,
            points = listOf(KineticDataPoint(timeText = "0", valueText = "1.0"))
        )
        val same = base.copy(name = "Renamed Run")
        val changedMode = base.copy(mode = KineticDataMode.UPTAKE)
        val changedPoint = base.copy(points = listOf(KineticDataPoint(timeText = "0", valueText = "0.9")))

        assertEquals(base.dataSignature(), same.dataSignature())
        assertTrue(base.dataSignature() != changedMode.dataSignature())
        assertTrue(base.dataSignature() != changedPoint.dataSignature())
    }
}
