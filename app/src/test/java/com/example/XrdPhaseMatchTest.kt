package com.example

import com.example.ui.calculators.xrd.ElementFilterState
import com.example.ui.calculators.xrd.XrdAnode
import com.example.ui.calculators.xrd.XrdMathEngine
import com.example.ui.calculators.xrd.XrdPeak
import com.example.ui.calculators.xrd.XrdPhaseDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XrdPhaseMatchTest {

    @Test
    fun builtinDatabase_has100PhasesAndValidD1Buckets() {
        val db = XrdPhaseDatabase.builtInDatabase()
        assertEquals(100, db.size)
        assertTrue(db.d1Buckets.isNotEmpty())
        assertTrue(db.phases.all { it.peaks.isNotEmpty() && it.elements.isNotEmpty() })
    }

    @Test
    fun hanawaltSearch_anataseCuKaRanksAnataseFirstAbove90() {
        val db = XrdPhaseDatabase.builtInDatabase()
        val expPeaks = XrdMathEngine.sampleAnatasePeaks()
        val matches = XrdPhaseDatabase.searchAndMatch(
            database = db,
            experimentalPeaks = expPeaks,
            wavelengthA = XrdAnode.CU_KA.wavelengthA,
            twoThetaMin = 10.0,
            twoThetaMax = 80.0,
            toleranceDeg = 0.25
        )
        assertTrue(matches.isNotEmpty())
        val top = matches.first()
        assertEquals("Anatase", top.phase.name)
        assertEquals(7, top.matchedCount)
        assertTrue("Expected score >= 90%, got ${top.scorePct}%", top.scorePct >= 90)
    }

    @Test
    fun hanawaltSearch_wavelengthIndependentCoKaStillMatchesAnatase() {
        val db = XrdPhaseDatabase.builtInDatabase()
        val anatase = db.phases.first { it.name == "Anatase" }
        val coLambda = XrdAnode.CO_KA.wavelengthA
        val coPeaks = anatase.peaks.mapIndexed { idx, rp ->
            val tt = XrdMathEngine.twoThetaFromDSpacing(rp.dSpacing.toDouble(), coLambda)!!
            XrdPeak(id = "co_$idx", twoThetaDeg = tt, rawIntensity = rp.intensity.toDouble(), relIntensity = rp.intensity.toDouble())
        }
        val matches = XrdPhaseDatabase.searchAndMatch(
            database = db,
            experimentalPeaks = coPeaks,
            wavelengthA = coLambda,
            twoThetaMin = 10.0,
            twoThetaMax = 95.0,
            toleranceDeg = 0.20
        )
        assertEquals("Anatase", matches.first().phase.name)
        assertTrue(matches.first().scorePct >= 90)
    }

    @Test
    fun elementFilter_strictTiOreturnsOnlyTiOPhasesAndExcludeHidesThem() {
        val db = XrdPhaseDatabase.builtInDatabase()
        val expPeaks = XrdMathEngine.sampleAnatasePeaks()
        val strictResults = XrdPhaseDatabase.searchAndMatch(
            database = db,
            experimentalPeaks = expPeaks,
            wavelengthA = XrdAnode.CU_KA.wavelengthA,
            twoThetaMin = 10.0,
            twoThetaMax = 80.0,
            toleranceDeg = 0.40,
            elementFilters = mapOf("Ti" to ElementFilterState.INCLUDE, "O" to ElementFilterState.INCLUDE),
            strictElementsOnly = true
        )
        assertTrue(strictResults.isNotEmpty())
        assertTrue(strictResults.all { it.phase.elements.toSet() == setOf("Ti", "O") })

        val excluded = XrdPhaseDatabase.searchAndMatch(
            database = db,
            experimentalPeaks = expPeaks,
            wavelengthA = XrdAnode.CU_KA.wavelengthA,
            twoThetaMin = 10.0,
            twoThetaMax = 80.0,
            toleranceDeg = 0.35,
            elementFilters = mapOf("Ti" to ElementFilterState.EXCLUDE)
        )
        assertTrue(excluded.none { "Ti" in it.phase.elements })
    }

    @Test
    fun multiPhaseMixture_remainingPeaksIdentifyZnOImpurity() {
        val db = XrdPhaseDatabase.builtInDatabase()
        val anatase = db.phases.first { it.name == "Anatase" }
        val zno = db.phases.first { it.name.contains("Zincite") }
        val lambda = XrdAnode.CU_KA.wavelengthA

        val mixturePeaks = (anatase.peaks.map { it to 1.0 } + zno.peaks.map { it to 0.65 })
            .mapIndexed { idx, (rp, scale) ->
                val tt = XrdMathEngine.twoThetaFromDSpacing(rp.dSpacing.toDouble(), lambda)!!
                XrdPeak(id = "mix_$idx", twoThetaDeg = tt, rawIntensity = rp.intensity * scale)
            }

        val firstPass = XrdPhaseDatabase.searchAndMatch(db, mixturePeaks, lambda, 10.0, 80.0, 0.25)
        val top1 = firstPass.first()
        assertEquals("Anatase", top1.phase.name)

        // Remove peaks explained by Anatase and search remaining
        val remaining = mixturePeaks.filter { it.id !in top1.explainedPeakIds }
        val secondPass = XrdPhaseDatabase.searchAndMatch(db, remaining, lambda, 10.0, 80.0, 0.25)
        assertTrue(secondPass.isNotEmpty())
        assertTrue("Expected Zincite (ZnO) #1 on remaining peaks, got ${secondPass.first().phase.name}", secondPass.first().phase.name.contains("Zincite"))
    }

    @Test
    fun overlayConversion_createsValidSticksAndHklLabels() {
        val db = XrdPhaseDatabase.builtInDatabase()
        val anatase = db.phases.first { it.name == "Anatase" }
        val overlay = XrdPhaseDatabase.toOverlayPhase(anatase, XrdAnode.CU_KA.wavelengthA, 0xFF059669L)
        assertEquals(7, overlay.sticks.size)
        assertEquals("101", overlay.sticks.first().hklLabel)
        assertEquals(25.28, overlay.sticks.first().twoThetaDeg, 0.08)
    }
}
