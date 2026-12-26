package com.example

import com.example.ui.calculators.voltammetry.CvCalibration2D
import com.example.ui.calculators.voltammetry.CvCurrentUnit
import com.example.ui.calculators.voltammetry.CvDataPoint
import com.example.ui.calculators.voltammetry.CvNormPoint
import com.example.ui.calculators.voltammetry.CvPeakKind
import com.example.ui.calculators.voltammetry.CvPeakPin
import com.example.ui.calculators.voltammetry.CvPotentialUnit
import com.example.ui.calculators.voltammetry.CvRefElectrode
import com.example.ui.calculators.voltammetry.CvReversibilityStatus
import com.example.ui.calculators.voltammetry.CvTraceNode
import com.example.ui.calculators.voltammetry.ElectrochemDigitizerBridge
import com.example.ui.calculators.voltammetry.RandlesSevcikPoint
import com.example.ui.calculators.voltammetry.RefElectrodeHandoff
import com.example.ui.calculators.voltammetry.SupercapLoopHandoff
import com.example.ui.calculators.voltammetry.VoltammetryMathEngine
import com.example.ui.calculators.voltammetry.VoltammetrySampleGenerator
import com.example.ui.calculators.voltammetry.VoltammetryScanProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoltammetryEngineTest {

    @Test
    fun affineCalibration_roundTripsWithSlightlyTiltedPlotCorners() {
        val tilted = CvCalibration2D(
            origin = CvNormPoint(0.15f, 0.85f),
            xMax = CvNormPoint(0.92f, 0.81f),
            yMax = CvNormPoint(0.12f, 0.14f),
            eMin = -0.4,
            eMax = 0.8,
            iMin = -100.0,
            iMax = 120.0
        )
        val norm = tilted.dataToNorm(0.25, 45.0)
        assertNotNull(norm)
        val recovered = tilted.normToData(norm!!)
        assertNotNull(recovered)
        assertEquals(0.25, recovered!!.e, 1e-3)
        assertEquals(45.0, recovered.i, 0.25)
    }

    @Test
    fun sampleGenerator_peaksMatchReversibleFerriFerroCoupleAndRatio() {
        val profile = VoltammetryScanProfile(
            title = "Sample",
            calibration = VoltammetrySampleGenerator.sampleCalibration(),
            peakPins = VoltammetrySampleGenerator.samplePeakPins(),
            currentUnit = CvCurrentUnit.MICROAMPS.name,
            potentialUnit = CvPotentialUnit.VOLTS.name,
            electronCountN = 1
        )
        val metrics = VoltammetryMathEngine.computeCvMetrics(profile)
        assertNotNull(metrics.deltaEpMv)
        assertEquals(64.0, metrics.deltaEpMv!!, 1.0)
        assertEquals(0.220, metrics.eHalfVolts!!, 0.005)
        assertEquals(CvReversibilityStatus.REVERSIBLE, metrics.reversibilityStatus)
        assertFalse(metrics.ipaIsBaselineCorrected)
        assertEquals(1.007, metrics.peakCurrentRatio!!, 0.02)

        // With n = 2, 64 mV exceeds 75/2 = 37.5 mV -> Quasi-Reversible
        val n2Metrics = VoltammetryMathEngine.computeCvMetrics(profile.copy(electronCountN = 2))
        assertEquals(CvReversibilityStatus.QUASI_REVERSIBLE, n2Metrics.reversibilityStatus)
        assertEquals(29.58, n2Metrics.theoreticalDeltaEpMv, 0.05)
    }

    @Test
    fun cvMetrics_singlePeakIsIrreversible() {
        val cal = CvCalibration2D(eMin = -0.2, eMax = 0.8, iMin = -10.0, iMax = 50.0)
        val profile = VoltammetryScanProfile(
            title = "Single Peak",
            calibration = cal,
            peakPins = listOf(CvPeakPin(kind = CvPeakKind.ANODIC_PEAK, point = cal.dataToNorm(0.4, 30.0)!!))
        )
        val metrics = VoltammetryMathEngine.computeCvMetrics(profile)
        assertEquals(CvReversibilityStatus.IRREVERSIBLE, metrics.reversibilityStatus)
        assertNull(metrics.deltaEpMv)
    }

    @Test
    fun cvMetrics_computesBaselineCorrectedChargeAndCapacitance() {
        val cal = CvCalibration2D(
            origin = CvNormPoint(0f, 1f),
            xMax = CvNormPoint(1f, 1f),
            yMax = CvNormPoint(0f, 0f),
            eMin = 0.0,
            eMax = 1.0,
            iMin = -10.0,
            iMax = 10.0
        )
        val loopNodes = listOf(
            CvDataPoint(0.0, -5.0),
            CvDataPoint(1.0, -5.0),
            CvDataPoint(1.0, 5.0),
            CvDataPoint(0.0, 5.0)
        ).map { CvTraceNode(point = cal.dataToNorm(it.e, it.i)!!) }

        val pins = listOf(
            CvPeakPin(kind = CvPeakKind.ANODIC_PEAK, point = cal.dataToNorm(0.5, 8.0)!!),
            CvPeakPin(kind = CvPeakKind.ANODIC_BASELINE, point = cal.dataToNorm(0.5, 2.0)!!),
            CvPeakPin(kind = CvPeakKind.CATHODIC_PEAK, point = cal.dataToNorm(0.4, -7.0)!!),
            CvPeakPin(kind = CvPeakKind.CATHODIC_BASELINE, point = cal.dataToNorm(0.4, -1.0)!!)
        )
        val profile = VoltammetryScanProfile(
            title = "Rect CV",
            scanRateMvS = 50.0, // 0.05 V/s
            currentUnit = CvCurrentUnit.MILLIAMPS.name,
            potentialUnit = CvPotentialUnit.VOLTS.name,
            activeMassMg = 1.0, // 0.001 g
            electrodeAreaCm2 = 2.0,
            calibration = cal,
            traceNodes = loopNodes,
            peakPins = pins
        )
        val metrics = VoltammetryMathEngine.computeCvMetrics(profile)
        assertTrue(metrics.ipaIsBaselineCorrected)
        assertTrue(metrics.ipcIsBaselineCorrected)
        assertEquals(6.0, metrics.ipaEffective!!, 1e-3)
        assertEquals(-6.0, metrics.ipcEffective!!, 1e-3)
        assertEquals(1.0, metrics.peakCurrentRatio!!, 1e-3)

        // Area = 10 mA·V = 0.01 A·V; Q = 0.01 / (2 * 0.05) = 0.1 C; Cs = 0.01 / (2 * 0.001 * 0.05 * 1.0) = 100 F/g
        assertEquals(10.0, metrics.loopAreaMaV!!, 1e-3)
        assertEquals(0.01, metrics.loopAreaAV!!, 1e-5)
        assertEquals(0.1, metrics.integratedChargeC!!, 1e-4)
        assertEquals(100.0, metrics.specificCapacitanceFg!!, 0.2)
        // Areal = (0.01 / (2 * 2.0 * 0.05 * 1.0)) * 1000 = 50 mF/cm²
        assertEquals(50.0, metrics.arealCapacitanceMfCm2!!, 0.2)

        // Summary badge uses ΔEp if present, else Cs
        val loopOnlyBadge = VoltammetryMathEngine.summaryBadgeText(profile.copy(peakPins = emptyList()))
        assertEquals("Cs 100 F/g", loopOnlyBadge)
    }

    @Test
    fun parsePotentiostatCsv_handlesCommentsDelimitersNegativesAndDownsamples() {
        val raw = buildString {
            appendLine("# Potentiostat Export")
            appendLine("Potential(V),Current(uA)")
            for (k in 0..150) {
                val e = -0.2 + k * 0.006
                val i = -40.0 + k * 0.5
                val sep = if (k % 2 == 0) "," else "\t"
                appendLine("$e$sep$i")
            }
        }
        val parsed = VoltammetryMathEngine.parsePotentiostatCsv(raw)
        assertEquals(151, parsed.size)
        assertTrue(parsed.first().e < 0.0)
        assertTrue(parsed.first().i < 0.0)

        val downsampled = VoltammetryMathEngine.downsamplePoints(parsed, maxPoints = 60)
        assertEquals(60, downsampled.size)
        assertEquals(parsed.first().e, downsampled.first().e, 1e-6)
        assertEquals(parsed.last().e, downsampled.last().e, 1e-6)
    }

    @Test
    fun bridge_sortsRandlesPointsAndConsumesSupercapAndRefPayloads() {
        ElectrochemDigitizerBridge.clearRandlesPoints()
        ElectrochemDigitizerBridge.addRandlesPoint(
            RandlesSevcikPoint(scanRateMvS = 100.0, ipa = 80.0, ipc = -79.0, currentUnit = CvCurrentUnit.MICROAMPS, epaV = 0.26, epcV = 0.18, sourceTitle = "CV 100")
        )
        ElectrochemDigitizerBridge.addRandlesPoint(
            RandlesSevcikPoint(scanRateMvS = 25.0, ipa = 40.0, ipc = -39.0, currentUnit = CvCurrentUnit.MICROAMPS, epaV = 0.25, epcV = 0.19, sourceTitle = "CV 25")
        )
        val pts = ElectrochemDigitizerBridge.randlesPoints.value
        assertEquals(2, pts.size)
        assertEquals(25.0, pts.first().scanRateMvS, 1e-6)
        ElectrochemDigitizerBridge.clearRandlesPoints()

        ElectrochemDigitizerBridge.sendLoopToSupercap(
            SupercapLoopHandoff(0.01, 1.0, 50.0, 1.0, null, 100.0, null, "Test CV")
        )
        assertNotNull(ElectrochemDigitizerBridge.consumeSupercapPayload())
        assertNull(ElectrochemDigitizerBridge.consumeSupercapPayload())

        ElectrochemDigitizerBridge.sendPotentialToRefConverter(
            RefElectrodeHandoff(0.220, CvRefElectrode.AG_AGCL, "Test E½")
        )
        val ref = ElectrochemDigitizerBridge.consumeRefElectrodePayload()
        assertNotNull(ref)
        assertEquals(0.220, ref!!.potentialVolts, 1e-6)
        assertNull(ElectrochemDigitizerBridge.consumeRefElectrodePayload())
    }

    @Test
    fun randlesSevcik_computesExactEcsaDiffusionAndPowerLawBValue() {
        val sampleRows = com.example.ui.calculators.voltammetry.RandlesSevcikEngine.sampleFerriFerroRows()
        val ecsaRes = com.example.ui.calculators.voltammetry.RandlesSevcikEngine.analyze(
            solveMode = com.example.ui.calculators.voltammetry.RandlesSolveMode.FIND_ECSA,
            rows = sampleRows,
            currentUnit = CvCurrentUnit.MICROAMPS,
            electronCountN = 1,
            concValue = 5.0,
            concUnit = com.example.ui.calculators.voltammetry.RandlesConcUnit.MM,
            tempKelvin = 298.15,
            knownDiffusionCm2S = 7.6e-6,
            knownAreaCm2 = null
        )
        assertNotNull(ecsaRes)
        // 3 mm GCE geometric area ≈ 0.0707 cm²
        assertEquals(0.071, ecsaRes!!.solvedValueAnodic!!, 0.005)
        assertTrue(ecsaRes.anodicFit!!.rSquared > 0.999)
        assertEquals(0.50, ecsaRes.bValue!!, 0.02)
        assertEquals(
            com.example.ui.calculators.voltammetry.RandlesMechanismTier.DIFFUSION,
            ecsaRes.mechanismTier
        )

        // Round-trip: plug solved ECSA back to recover D = 7.6e-6 cm²/s
        val diffRes = com.example.ui.calculators.voltammetry.RandlesSevcikEngine.analyze(
            solveMode = com.example.ui.calculators.voltammetry.RandlesSolveMode.FIND_DIFFUSION,
            rows = sampleRows,
            currentUnit = CvCurrentUnit.MICROAMPS,
            electronCountN = 1,
            concValue = 5.0,
            concUnit = com.example.ui.calculators.voltammetry.RandlesConcUnit.MM,
            tempKelvin = 298.15,
            knownDiffusionCm2S = null,
            knownAreaCm2 = ecsaRes.solvedValueAnodic
        )
        assertNotNull(diffRes)
        assertEquals(7.6e-6, diffRes!!.solvedValueAnodic!!, 2e-7)
    }

    @Test
    fun randlesSevcik_molarAndMillimolarConversionsMatchExactly() {
        assertEquals(
            com.example.ui.calculators.voltammetry.RandlesConcUnit.MM.toMolPerCm3(1000.0),
            com.example.ui.calculators.voltammetry.RandlesConcUnit.M.toMolPerCm3(1.0),
            1e-12
        )
        assertEquals(1e-6, com.example.ui.calculators.voltammetry.RandlesConcUnit.MM.toMolPerCm3(1.0), 1e-12)
        assertEquals(1e-3, com.example.ui.calculators.voltammetry.RandlesConcUnit.M.toMolPerCm3(1.0), 1e-12)
    }

    @Test
    fun tafelEngine_fitsSlopeAlphaEta10AndAstmG102CorrosionRate() {
        // Perfect Tafel line: η(V) = 0.14 + 0.060 * log10(j_mA_cm2) -> b = 60 mV/dec
        val pts = listOf(-1.0, 0.0, 1.0, 2.0).map { logJ ->
            (0.14 + 0.060 * logJ) to Math.pow(10.0, logJ)
        }
        val res = com.example.ui.calculators.voltammetry.TafelEngine.analyzePoints(
            rawPoints = pts,
            tempKelvin = 298.15,
            equivalentWeight = 27.92,
            densityGCm3 = 7.87
        )
        assertNotNull(res)
        assertEquals(60.0, res!!.tafelSlopeMvDec, 0.1)
        assertEquals(1.0, res.rSquared, 1e-6)
        assertEquals(0.986, res.transferCoeffAlpha, 0.02)
        assertEquals(200.0, res.eta10Mv!!, 0.5)
        assertEquals(260.0, res.eta100Mv!!, 0.5)
        assertTrue(res.exchangeCurrentMaCm2 > 0.0)
        assertTrue(res.corrosionRateMmYr!! > 0.0)
        assertEquals(res.corrosionRateMmYr!! * 39.3700787, res.corrosionRateMpy!!, 1e-3)
    }

    @Test
    fun supercapGcd_handlesThreeVsTwoElectrodeEnergyEsrAndCoulombicEfficiency() {
        val threeEl = com.example.ui.calculators.voltammetry.SupercapGcdEngine.calculateFromGcd(
            cellConfig = com.example.ui.calculators.voltammetry.CellConfig.THREE_ELECTRODE,
            currentValue = 1.0, // 1 A/g
            currentUnit = com.example.ui.calculators.voltammetry.GcdCurrentUnit.A_G,
            dischargeTimeS = 115.0,
            chargeTimeS = 120.0,
            deltaVV = 1.0,
            irDropV = 0.04, // 40 mV -> ΔV_eff = 0.96 V
            activeMassMg = 2.0, // 0.002 g -> I = 0.002 A
            electrodeAreaCm2 = 1.0
        )
        assertNotNull(threeEl)
        assertEquals(0.96, threeEl!!.deltaVEffV, 1e-4)
        // Cs = (0.002 * 115) / (0.002 * 0.96) = 119.79 F/g
        assertEquals(119.79, threeEl.specificCapacitanceFg, 0.2)
        // Qs = 115 / 3.6 = 31.94 mAh/g
        assertEquals(31.94, threeEl.specificCapacityMahG, 0.2)
        // ESR = 0.04 / (2 * 0.002) = 10.0 Ω
        assertEquals(10.0, threeEl.esrOhm!!, 0.05)
        // CE = (115 / 120) * 100 = 95.83%
        assertEquals(95.83, threeEl.coulombicEfficiencyPct!!, 0.1)

        val twoEl = com.example.ui.calculators.voltammetry.SupercapGcdEngine.calculateFromGcd(
            cellConfig = com.example.ui.calculators.voltammetry.CellConfig.TWO_ELECTRODE,
            currentValue = 1.0,
            currentUnit = com.example.ui.calculators.voltammetry.GcdCurrentUnit.A_G,
            dischargeTimeS = 115.0,
            chargeTimeS = 120.0,
            deltaVV = 1.0,
            irDropV = 0.04,
            activeMassMg = 2.0,
            electrodeAreaCm2 = 1.0
        )
        assertNotNull(twoEl)
        // 2-electrode symmetric device energy is exactly 4x the 3-electrode half-cell estimate
        assertEquals(threeEl.energyDensityWhKg * 4.0, twoEl!!.energyDensityWhKg, 1e-3)
        assertEquals(twoEl.energyDensityWhKg * 3600.0 / 115.0, twoEl.powerDensityWKg, 0.5)
    }
}
