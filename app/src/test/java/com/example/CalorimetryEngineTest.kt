package com.example

import com.example.ui.calculators.calorimetry.BondCountRow
import com.example.ui.calculators.calorimetry.CalorimetryEngine
import com.example.ui.calculators.calorimetry.CalorimetrySamples
import com.example.ui.calculators.calorimetry.CalorimetrySession
import com.example.ui.calculators.calorimetry.CalorimetryTab
import com.example.ui.calculators.calorimetry.CalorimetryThermochemEngine
import com.example.ui.calculators.calorimetry.CalorimetryUiState
import com.example.ui.calculators.calorimetry.HessPreset
import com.example.ui.calculators.calorimetry.HessPresets
import com.example.ui.calculators.calorimetry.MolesUnit
import com.example.ui.calculators.calorimetry.SafetyMediumInputMode
import com.example.ui.calculators.calorimetry.SafetySolventPreset
import com.example.ui.calculators.calorimetry.StoesselSeverity
import com.example.ui.calculators.calorimetry.TempUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalorimetryEngineTest {

    @Test
    fun coffeeCup_neutralizationSampleAndEndothermicCase() {
        val sample = CalorimetrySamples.applyCoffeeCupNeutralization(CalorimetrySession())
        val (res, err) = CalorimetryEngine.computeCoffeeCup(sample)
        assertNull(err)
        assertNotNull(res)
        assertTrue(res!!.isExothermic)
        assertEquals(-57.32, res.deltaHKjPerMol, 0.05)
        assertEquals(-13.70, res.deltaHKcalPerMol, 0.05)

        val endo = CalorimetrySession(
            ccUseVolumeDensity = true,
            ccVolumeMlText = "200",
            ccDensityText = "1.05",
            ccCpText = "4.184",
            ccCalConstText = "20",
            ccTempUnit = TempUnit.KELVIN.name,
            ccTempInitText = "298.15",
            ccTempFinalText = "294.15",
            ccMolesText = "0.1",
            ccMolesUnit = MolesUnit.MOL.name
        )
        val (eRes, eErr) = CalorimetryEngine.computeCoffeeCup(endo)
        assertNull(eErr)
        assertNotNull(eRes)
        assertFalse(eRes!!.isExothermic)
        assertEquals(210.0, eRes.massG, 1e-6)
        val expectedQ = (210.0 * 4.184 + 20.0) * 4.0
        assertEquals(expectedQ / 100.0, eRes.deltaHKjPerMol, 1e-4)
    }

    @Test
    fun bombCalorimeter_sucroseSampleAndDeltaNGasCorrection() {
        val sample = CalorimetrySamples.applyBombSucrose(CalorimetrySession())
        val (res, err) = CalorimetryEngine.computeBomb(sample)
        assertNull(err)
        assertNotNull(res)
        assertTrue(res!!.isExothermic)
        assertEquals(-5640.0, res.deltaUKjPerMol, 10.0)
        assertEquals(res.deltaUKjPerMol, res.deltaHKjPerMol, 1e-6)
        assertEquals(-16.48, res.specificEnergyKjPerG!!, 0.05)

        val gasCorr = sample.copy(bombDeltaNGasText = "-2", bombRefTempKText = "300")
        val (gRes, gErr) = CalorimetryEngine.computeBomb(gasCorr)
        assertNull(gErr)
        assertEquals(-4.9887, gRes!!.deltaHCorrectionKjPerMol, 1e-3)
        assertEquals(gRes.deltaUKjPerMol + gRes.deltaHCorrectionKjPerMol, gRes.deltaHKjPerMol, 1e-6)
    }

    @Test
    fun calibrations_benzoicAcidNistAndHotColdWater() {
        val session = CalorimetrySession(
            calBenzoicMassText = "1.000",
            calBenzoicWireJText = "50",
            calBenzoicDeltaTText = "2.65",
            calColdMassText = "50",
            calColdTempText = "21",
            calHotMassText = "50",
            calHotTempText = "60",
            calFinalTempText = "39"
        )
        val (benz, bErr) = CalorimetryEngine.computeBenzoicAcidCalibration(session)
        assertNull(bErr)
        assertEquals((26434.0 + 50.0) / 2.65, benz!!.cBombJPerC, 0.05)
        assertEquals(9.994, benz.cBombKjPerC, 1e-3)

        val (water, wErr) = CalorimetryEngine.computeHotColdWaterCalibration(session)
        assertNull(wErr)
        assertFalse(water!!.isNegativeWarning)
        assertEquals(34.867, water.cCalJPerC, 0.01)

        val badWater = session.copy(calFinalTempText = "42")
        val (bwRes, bwErr) = CalorimetryEngine.computeHotColdWaterCalibration(badWater)
        assertNull(bwErr)
        assertTrue(bwRes!!.isNegativeWarning)
    }

    @Test
    fun coolingCurve_extrapolatesPreAndPostLinesToMixingTime() {
        val rows = CalorimetrySamples.sampleThermogramRows()
        val (res, err) = CalorimetryEngine.computeCoolingCurveCorrection(rows, CalorimetrySamples.SAMPLE_MIXING_TIME)
        assertNull(err)
        assertNotNull(res)
        assertEquals(22.135, res!!.tPreAtT0, 1e-3)
        assertEquals(29.125, res.tPostAtT0, 1e-3)
        assertEquals(6.990, res.deltaTCorr, 1e-3)
        assertEquals(1.0, res.preLine.r2, 1e-6)
        assertEquals(1.0, res.postLine.r2, 1e-6)
        assertEquals(5, res.preCount)
        assertEquals(5, res.postCount)

        val parsed = CalorimetryEngine.parseThermogramCsv("# hdr\n0, 22.0\n30; 22.1\nbad line\n60\t22.2")
        assertEquals(3, parsed.size)
    }

    @Test
    fun hessLawPresets_computeExactNistEnthalpyEntropyAndGibbs() {
        val (ch4R, ch4P) = HessPresets.reactantsAndProducts(HessPreset.METHANE_COMBUSTION)
        val (ch4Res, ch4Err) = CalorimetryThermochemEngine.computeHess(ch4R, ch4P)
        assertNull(ch4Err)
        assertEquals(-890.30, ch4Res!!.dHrKjMol, 0.2)
        assertEquals(-242.86, ch4Res.dSrJMolK, 0.3)
        assertTrue(ch4Res.isExothermic)
        assertTrue(ch4Res.isSpontaneous)

        val (habR, habP) = HessPresets.reactantsAndProducts(HessPreset.HABER_AMMONIA)
        val (habRes, _) = CalorimetryThermochemEngine.computeHess(habR, habP)
        assertEquals(-91.80, habRes!!.dHrKjMol, 0.2)
        assertEquals(-198.09, habRes.dSrJMolK, 0.3)
        assertTrue(habRes.isSpontaneous)

        val (caR, caP) = HessPresets.reactantsAndProducts(HessPreset.CACO3_DECOMP)
        val (caRes, _) = CalorimetryThermochemEngine.computeHess(caR, caP)
        assertEquals(178.49, caRes!!.dHrKjMol, 0.3)
        assertEquals(158.99, caRes.dSrJMolK, 0.3)
        assertFalse(caRes.isExothermic)
        assertFalse(caRes.isSpontaneous)

        val (abR, abP) = HessPresets.reactantsAndProducts(HessPreset.ACID_BASE_NEUTRALIZATION)
        val (abRes, _) = CalorimetryThermochemEngine.computeHess(abR, abP)
        assertEquals(-55.84, abRes!!.dHrKjMol, 0.2)
        assertTrue(abRes.isSpontaneous)
    }

    @Test
    fun bondEnthalpies_estimatesMethaneCombustionCleanly() {
        val broken = listOf(
            BondCountRow(label = "C–H", bdeKjMol = 413.0, countText = "4"),
            BondCountRow(label = "O=O", bdeKjMol = 498.0, countText = "2")
        )
        val formed = listOf(
            BondCountRow(label = "C=O (CO₂)", bdeKjMol = 799.0, countText = "2"),
            BondCountRow(label = "O–H", bdeKjMol = 463.0, countText = "4")
        )
        val (res, err) = CalorimetryThermochemEngine.computeBde(broken, formed)
        assertNull(err)
        assertEquals(2648.0, res!!.sumBrokenKj, 1e-6)
        assertEquals(3450.0, res.sumFormedKj, 1e-6)
        assertEquals(-802.0, res.deltaHEstKjMol, 1e-6)
        assertTrue(res.isExothermic)
    }

    @Test
    fun safetyDeltaTad_computesStoesselBoilOverCoolingAndDilution() {
        // THF: cp=1.72, rho=0.889, Tbp=66°C, V=500 mL -> m=444.5 g
        // dH = -135 kJ/mol, n = 0.5 mol -> Q = 67.5 kJ -> dTad = 67500 / (444.5 * 1.72) = 88.29°C
        val s = CalorimetrySession(
            safetyDeltaHKjText = "-135",
            safetyMolesText = "0.5",
            safetyMolesUnit = MolesUnit.MOL.name,
            safetySolventPreset = SafetySolventPreset.THF.name,
            safetyMediumMode = SafetyMediumInputMode.VOLUME_ML.name,
            safetyVolumeMlText = "500",
            safetyCpText = "1.72",
            safetyDensityText = "0.889",
            safetyBoilingPointCText = "66",
            safetyInitialTempCText = "20",
            safetyAdditionTimeMinText = "30",
            safetyTargetSafeDtText = "30"
        )
        val (res, err) = CalorimetryThermochemEngine.computeSafety(s)
        assertNull(err)
        assertEquals(67.5, res!!.qTotalKj, 1e-4)
        assertEquals(88.29, res.deltaTadC, 0.05)
        assertEquals(108.29, res.tMaxC, 0.05)
        assertEquals(StoesselSeverity.MODERATE, res.severity)
        assertTrue(res.isBoilOverRisk)
        assertEquals(42.29, res.boilOverExcessC, 0.05)
        assertEquals(37.5, res.coolingPowerW!!, 0.1) // 67500 J / 1800 s
        assertEquals(1471.5, res.minSafeVolumeMl!!, 2.0)

        // Endothermic check
        val endo = s.copy(safetyDeltaHKjText = "40")
        val (eRes, _) = CalorimetryThermochemEngine.computeSafety(endo)
        assertEquals(StoesselSeverity.ENDOTHERMIC, eRes!!.severity)
        assertFalse(eRes.isBoilOverRisk)

        // Critical runaway check (>= 200 C)
        val crit = s.copy(safetyDeltaHKjText = "-400")
        val (cRes, _) = CalorimetryThermochemEngine.computeSafety(crit)
        assertEquals(StoesselSeverity.CRITICAL, cRes!!.severity)
    }

    @Test
    fun shareReport_generatesContentForAllThreeTabs() {
        val base = CalorimetrySession(
            safetyDeltaHKjText = "-135",
            safetyMolesText = "0.5",
            safetyMolesUnit = MolesUnit.MOL.name,
            safetyVolumeMlText = "500",
            safetyCpText = "1.72",
            safetyDensityText = "0.889",
            safetyBoilingPointCText = "66",
            safetyInitialTempCText = "20",
            safetyAdditionTimeMinText = "30",
            safetyTargetSafeDtText = "30"
        )
        val (cc, _) = CalorimetryEngine.computeCoffeeCup(base)
        val (hess, _) = CalorimetryThermochemEngine.computeHess(base.safeHessReactants(), base.safeHessProducts())
        val (safe, _) = CalorimetryThermochemEngine.computeSafety(base)

        val r1 = CalorimetryThermochemEngine.buildShareReport(
            CalorimetryUiState(session = base.copy(activeTab = CalorimetryTab.LAB_CALORIMETRY.name), coffeeCupResult = cc)
        )
        val r2 = CalorimetryThermochemEngine.buildShareReport(
            CalorimetryUiState(session = base.copy(activeTab = CalorimetryTab.HESS_BONDS.name), hessResult = hess)
        )
        val r3 = CalorimetryThermochemEngine.buildShareReport(
            CalorimetryUiState(session = base.copy(activeTab = CalorimetryTab.SAFETY_DTAD.name), safetyResult = safe)
        )

        assertTrue(r1.contains("Coffee-Cup"))
        assertTrue(r2.contains("ΔH°rxn"))
        assertTrue(r3.contains("Boil-over risk"))
    }
}
