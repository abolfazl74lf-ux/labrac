package com.example

import com.example.ui.calculators.enzyme.EnzymeConcUnit
import com.example.ui.calculators.enzyme.EnzymeInhibitionEngine
import com.example.ui.calculators.enzyme.EnzymeKineticsEngine
import com.example.ui.calculators.enzyme.EnzymeMath
import com.example.ui.calculators.enzyme.EnzymeModelType
import com.example.ui.calculators.enzyme.EnzymeSampleDatasets
import com.example.ui.calculators.enzyme.EnzymeSampleKind
import com.example.ui.calculators.enzyme.EnzymeTab
import com.example.ui.calculators.enzyme.Ic50Direction
import com.example.ui.calculators.enzyme.InhibitionMechanism
import com.example.ui.calculators.enzyme.InhibitionSampleDatasets
import com.example.ui.calculators.enzyme.InhibitionSampleKind
import com.example.ui.calculators.enzyme.SubstrateUnit
import com.example.ui.calculators.enzyme.ValidEnzymePoint
import com.example.ui.calculators.enzyme.VelocityUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow
import kotlin.math.sqrt

class EnzymeKineticsEngineTest {

    @Test
    fun recoversExactMichaelisMentenParameters() {
        val trueVmax = 2.4
        val trueKm = 45.0
        val s = doubleArrayOf(5.0, 12.0, 25.0, 45.0, 90.0, 180.0, 320.0, 500.0)
        val v = DoubleArray(s.size) { i -> (trueVmax * s[i]) / (trueKm + s[i]) }

        val suite = EnzymeKineticsEngine.fitAllModelsFromArrays("syn_mm", s, v, SubstrateUnit.UM, VelocityUnit.UM_S)
        assertNull(suite.errorMessage)
        assertEquals(3, suite.results.count { it.succeeded })
        val mm = suite.results.first { it.model == EnzymeModelType.MICHAELIS_MENTEN }
        assertEquals(trueVmax, mm.rawParams["Vmax"]!!, 1e-3)
        assertEquals(trueKm, mm.rawParams["Km"]!!, 1e-2)
        assertEquals(1.0, mm.r2, 1e-6)
        assertEquals(120, mm.curvePoints.size)
        assertEquals(100.0, suite.results.sumOf { it.akaikeWeightPct }, 1e-2)
    }

    @Test
    fun recoversExactHillCooperativityParameters() {
        val trueVmax = 30.0
        val trueK05 = 50.0
        val trueNh = 2.6
        val s = doubleArrayOf(10.0, 20.0, 30.0, 40.0, 50.0, 65.0, 90.0, 140.0, 220.0)
        val v = DoubleArray(s.size) { i ->
            val sn = s[i].pow(trueNh)
            val kn = trueK05.pow(trueNh)
            trueVmax * sn / (kn + sn)
        }
        val suite = EnzymeKineticsEngine.fitAllModelsFromArrays("syn_hill", s, v, SubstrateUnit.UM, VelocityUnit.UM_MIN)
        val hill = suite.results.first { it.model == EnzymeModelType.HILL }
        assertTrue(hill.succeeded)
        assertEquals(trueVmax, hill.rawParams["Vmax"]!!, 0.05)
        assertEquals(trueK05, hill.rawParams["K05"]!!, 0.05)
        assertEquals(trueNh, hill.rawParams["nH"]!!, 0.01)
        assertEquals(1.0, hill.r2, 1e-6)
        assertEquals(EnzymeModelType.HILL, suite.bestModel!!.model)
    }

    @Test
    fun recoversExactHaldaneSubstrateInhibitionAndSopt() {
        val trueVmax = 8.0
        val trueKm = 0.4
        val trueKsi = 2.0
        val s = doubleArrayOf(0.05, 0.15, 0.3, 0.6, 1.2, 2.5, 5.0, 10.0)
        val v = DoubleArray(s.size) { i -> (trueVmax * s[i]) / (trueKm + s[i] * (1.0 + s[i] / trueKsi)) }

        val suite = EnzymeKineticsEngine.fitAllModelsFromArrays("syn_haldane", s, v, SubstrateUnit.MM, VelocityUnit.UM_S)
        val hal = suite.results.first { it.model == EnzymeModelType.SUBSTRATE_INHIBITION }
        assertTrue(hal.succeeded)
        assertEquals(trueVmax, hal.rawParams["Vmax"]!!, 0.02)
        assertEquals(trueKm, hal.rawParams["Km"]!!, 0.01)
        assertEquals(trueKsi, hal.rawParams["Ksi"]!!, 0.02)
        assertEquals(sqrt(trueKm * trueKsi), hal.sOpt!!, 0.01)
        assertEquals(1.0, hal.r2, 1e-6)
        assertEquals(EnzymeModelType.SUBSTRATE_INHIBITION, suite.bestModel!!.model)
    }

    @Test
    fun turnoverMetrics_normalizesUnitsAndFlagsDiffusionLimit() {
        val t = EnzymeMath.computeTurnover(
            vMax = 100.0,
            kmOrK05 = 1.0,
            substrateUnit = SubstrateUnit.MM,
            velocityUnit = VelocityUnit.UM_S,
            enzymeConc = 1.0,
            enzymeConcUnit = EnzymeConcUnit.NM
        )
        assertNotNull(t)
        assertEquals(1e5, t!!.kCatPerSec, 1e-3)
        assertEquals(1e8, t.kCatOverKmPerMs, 1.0)
        assertTrue(t.isDiffusionLimited)

        val tMin = EnzymeMath.computeTurnover(
            vMax = 60.0,
            kmOrK05 = 10.0,
            substrateUnit = SubstrateUnit.UM,
            velocityUnit = VelocityUnit.UM_MIN,
            enzymeConc = 0.5,
            enzymeConcUnit = EnzymeConcUnit.UM
        )
        assertNotNull(tMin)
        assertEquals(2.0, tMin!!.kCatPerSec, 1e-6)
        assertEquals(2e5, tMin.kCatOverKmPerMs, 1.0)
        assertFalse(tMin.isDiffusionLimited)

        assertNull(
            EnzymeMath.computeTurnover(1.5, 10.0, SubstrateUnit.UM, VelocityUnit.AU_MIN, 0.5, EnzymeConcUnit.UM)
        )
    }

    @Test
    fun csvParserAndSampleDatasets_allConvergeCleanly() {
        val parsed = EnzymeMath.parseCsvRows(
            """
            # Enzyme kinetic data
            [S], v0
            10, 0.35
            20; 0.59
            40	0.90
            invalid
            75 1.18
            """.trimIndent()
        )
        assertEquals(4, parsed.size)

        for (kind in EnzymeSampleKind.entries) {
            val sample = EnzymeSampleDatasets.createSample(kind)
            val suite = EnzymeKineticsEngine.fitAllModels(sample)
            assertNull("Unexpected error for $kind", suite.errorMessage)
            assertEquals("All 3 models should converge for $kind", 3, suite.results.count { it.succeeded })
            assertTrue("Best R² should be > 0.99 for $kind (was ${suite.bestModel!!.r2})", suite.bestModel!!.r2 > 0.99)
        }
    }

    @Test
    fun inhibitionSamplePairs_diagnoseExactMechanismAndKi() {
        val expected = mapOf(
            InhibitionSampleKind.COMPETITIVE to Triple(InhibitionMechanism.COMPETITIVE, 10.0, null),
            InhibitionSampleKind.NON_COMPETITIVE to Triple(InhibitionMechanism.NON_COMPETITIVE, 25.0, 25.0),
            InhibitionSampleKind.UNCOMPETITIVE to Triple(InhibitionMechanism.UNCOMPETITIVE, null, 15.0)
        )
        for ((kind, exp) in expected) {
            val pair = InhibitionSampleDatasets.createPair(kind)
            val ctrl = EnzymeInhibitionEngine.computeValidPointsFromRows(pair.controlRows)
            val inh = EnzymeInhibitionEngine.computeValidPointsFromRows(pair.inhibitedRows)
            val (res, err) = EnzymeInhibitionEngine.analyzeInhibition(
                dataSignature = "test_$kind",
                controlPoints = ctrl,
                inhibitedPoints = inh,
                inhibitorConcRaw = pair.inhibitorConcText.toDouble(),
                inhibitorUnit = pair.inhibitorUnit,
                substrateUnit = pair.substrateUnit,
                velocityUnit = pair.velocityUnit
            )
            assertNull("Unexpected error for $kind: $err", err)
            assertNotNull(res)
            assertEquals("Wrong mechanism for $kind", exp.first, res!!.mechanism)
            assertFalse("Should not be weak for $kind", res.isWeakInhibition)
            exp.second?.let { assertEquals("Wrong Ki for $kind", it, res.kiInSubstrateUnit!!, 0.3) }
            exp.third?.let { assertEquals("Wrong Ki' for $kind", it, res.kiPrimeInSubstrateUnit!!, 0.4) }
        }
    }

    @Test
    fun mixedInhibitionAndCrossUnitInhibitorConc_computeExactKiAndKiPrime() {
        val sVals = listOf(10.0, 20.0, 40.0, 80.0, 160.0, 320.0)
        val vMax = 4.0
        val km = 40.0
        val alpha = 3.0 // [I] = 10000 nM = 10 uM -> Ki = 5 uM
        val alphaPrime = 1.5 // Ki' = 20 uM
        val ctrl = sVals.mapIndexed { i, s -> ValidEnzymePoint("c$i", s, (vMax * s) / (km + s)) }
        val inh = sVals.mapIndexed { i, s -> ValidEnzymePoint("i$i", s, (vMax * s) / (alpha * km + alphaPrime * s)) }

        val (res, err) = EnzymeInhibitionEngine.analyzeInhibition(
            dataSignature = "mixed_test",
            controlPoints = ctrl,
            inhibitedPoints = inh,
            inhibitorConcRaw = 10000.0,
            inhibitorUnit = SubstrateUnit.NM,
            substrateUnit = SubstrateUnit.UM,
            velocityUnit = VelocityUnit.UM_S
        )
        assertNull(err)
        assertNotNull(res)
        assertEquals(InhibitionMechanism.MIXED, res!!.mechanism)
        assertEquals(5.0, res.kiInSubstrateUnit!!, 0.1)
        assertEquals(20.0, res.kiPrimeInSubstrateUnit!!, 0.2)
    }

    @Test
    fun chengPrusoffAndTightBinding_roundTripAcrossAllMechanisms() {
        for (mode in InhibitionMechanism.entries) {
            val fwd = EnzymeInhibitionEngine.convertIc50Ki(
                direction = Ic50Direction.IC50_TO_KI,
                mechanism = mode,
                inputValue = 100.0,
                inputUnit = SubstrateUnit.NM,
                substrateConc = 40.0,
                substrateUnit = SubstrateUnit.UM,
                km = 20.0,
                kmUnit = SubstrateUnit.UM,
                mixedAlpha = 4.0,
                tightBindingEnabled = false
            )
            assertNull("Forward error for $mode", fwd.errorMessage)
            val kiNm = EnzymeInhibitionEngine.fromMolar(fwd.outputMolar, SubstrateUnit.NM)

            val rev = EnzymeInhibitionEngine.convertIc50Ki(
                direction = Ic50Direction.KI_TO_IC50,
                mechanism = mode,
                inputValue = kiNm,
                inputUnit = SubstrateUnit.NM,
                substrateConc = 40.0,
                substrateUnit = SubstrateUnit.UM,
                km = 20.0,
                kmUnit = SubstrateUnit.UM,
                mixedAlpha = 4.0,
                tightBindingEnabled = false
            )
            assertNull("Reverse error for $mode", rev.errorMessage)
            assertEquals("Round-trip mismatch for $mode", 100.0, EnzymeInhibitionEngine.fromMolar(rev.outputMolar, SubstrateUnit.NM), 1e-6)
            assertEquals(100, fwd.ratioCurve.size)
        }

        // Exact textbook Competitive tight-binding check:
        // IC50 = 100 nM, [E]t = 40 nM (40 >= 0.2*100 -> warning), [S]/Km = 1 -> Ki = (100 - 20) / 2 = 40 nM
        val tb = EnzymeInhibitionEngine.convertIc50Ki(
            direction = Ic50Direction.IC50_TO_KI,
            mechanism = InhibitionMechanism.COMPETITIVE,
            inputValue = 100.0,
            inputUnit = SubstrateUnit.NM,
            substrateConc = 50.0,
            substrateUnit = SubstrateUnit.UM,
            km = 50.0,
            kmUnit = SubstrateUnit.UM,
            tightBindingEnabled = true,
            enzymeConc = 40.0,
            enzymeUnit = EnzymeConcUnit.NM
        )
        assertNull(tb.errorMessage)
        assertTrue(tb.isTightBindingRegime)
        assertTrue(tb.tightBindingApplied)
        assertEquals(40.0, EnzymeInhibitionEngine.fromMolar(tb.outputMolar, SubstrateUnit.NM), 1e-6)

        // Morrison limit error when IC50 <= [E]t / 2
        val invalidTb = EnzymeInhibitionEngine.convertIc50Ki(
            direction = Ic50Direction.IC50_TO_KI,
            mechanism = InhibitionMechanism.COMPETITIVE,
            inputValue = 20.0,
            inputUnit = SubstrateUnit.NM,
            substrateConc = 50.0,
            substrateUnit = SubstrateUnit.UM,
            km = 50.0,
            kmUnit = SubstrateUnit.UM,
            tightBindingEnabled = true,
            enzymeConc = 50.0,
            enzymeUnit = EnzymeConcUnit.NM
        )
        assertNotNull(invalidTb.errorMessage)
    }

    @Test
    fun shareReport_generatesTailoredOutputForAllThreeTabs() {
        val sample = EnzymeSampleDatasets.createSample(EnzymeSampleKind.HRP_TMB_MM)
        val suite = EnzymeKineticsEngine.fitAllModels(sample)
        val pair = InhibitionSampleDatasets.createPair(InhibitionSampleKind.COMPETITIVE)
        val ctrl = EnzymeInhibitionEngine.computeValidPointsFromRows(pair.controlRows)
        val inh = EnzymeInhibitionEngine.computeValidPointsFromRows(pair.inhibitedRows)
        val (inhRes, _) = EnzymeInhibitionEngine.analyzeInhibition(
            "share_sig", ctrl, inh, 10.0, SubstrateUnit.UM, SubstrateUnit.UM, VelocityUnit.UM_S
        )
        val ic50Res = EnzymeInhibitionEngine.convertIc50Ki(
            Ic50Direction.IC50_TO_KI, InhibitionMechanism.COMPETITIVE, 50.0, SubstrateUnit.UM, 40.0, SubstrateUnit.UM, 40.0, SubstrateUnit.UM
        )

        val tab1Text = EnzymeInhibitionEngine.buildShareReport(
            EnzymeTab.MM_HILL_FIT, sample, suite, inhRes, pair.inhibitedRows,
            Ic50Direction.IC50_TO_KI, ic50Res, SubstrateUnit.UM, "50", "40", SubstrateUnit.UM, "40", SubstrateUnit.UM, "2.5", false, "0.05", EnzymeConcUnit.UM
        )
        val tab2Text = EnzymeInhibitionEngine.buildShareReport(
            EnzymeTab.INHIBITION_LAB, sample, suite, inhRes, pair.inhibitedRows,
            Ic50Direction.IC50_TO_KI, ic50Res, SubstrateUnit.UM, "50", "40", SubstrateUnit.UM, "40", SubstrateUnit.UM, "2.5", false, "0.05", EnzymeConcUnit.UM
        )
        val tab3Text = EnzymeInhibitionEngine.buildShareReport(
            EnzymeTab.IC50_KI, sample, suite, inhRes, pair.inhibitedRows,
            Ic50Direction.IC50_TO_KI, ic50Res, SubstrateUnit.UM, "50", "40", SubstrateUnit.UM, "40", SubstrateUnit.UM, "2.5", false, "0.05", EnzymeConcUnit.UM
        )

        assertTrue(tab1Text.contains("Ranked NLLS Model Comparison (AICc)"))
        assertTrue(tab1Text.contains("S,v0"))
        assertTrue(tab2Text.contains("Diagnosed Mechanism: Competitive"))
        assertTrue(tab2Text.contains("Curve,S,v0"))
        assertTrue(tab3Text.contains("Cheng–Prusoff Factor"))
        assertTrue(tab3Text.contains("Ki = 25 µM"))
    }
}
