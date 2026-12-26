package com.example

import com.example.ui.calculators.ionic.ActiveActivityModel
import com.example.ui.calculators.ionic.ActivityModelMode
import com.example.ui.calculators.ionic.ConcUnit
import com.example.ui.calculators.ionic.IonicCatalog
import com.example.ui.calculators.ionic.IonicEngine
import com.example.ui.calculators.ionic.SolutionEntry
import com.example.ui.calculators.ionic.TempUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class IonicEngineTest {

    @Test
    fun waterConstants_at25C_matchTextbookValues() {
        val c = IonicEngine.computeConstants(25.0, TempUnit.CELSIUS)
        assertEquals(298.15, c.tempK, 1e-6)
        assertEquals(78.30, c.dielectricConstant, 0.1)
        assertEquals(0.511, c.debyeA, 0.005)
        assertEquals(3.29, c.debyeBNm, 0.02)
        assertEquals(0.00329, c.debyeBPm, 0.00005)
        assertFalse(c.tempOutOfRange)
    }

    @Test
    fun salinePreset_computesExactIonicStrengthAndDaviesModel() {
        val preset = IonicCatalog.presets.first { it.id == "saline" }
        val r = IonicEngine.calculate(preset.entries, "25.0", TempUnit.CELSIUS, ActivityModelMode.AUTO)

        assertEquals(0.154, r.ionicStrengthM, 1e-6)
        assertEquals(154.0, r.ionicStrengthMm, 1e-3)
        assertEquals(ActiveActivityModel.DAVIES, r.activeModel)
        assertFalse(r.exceedsDaviesRange)
        assertNotNull(r.debyeLengthNm)
        assertEquals(0.304 / sqrt(0.154), r.debyeLengthNm!!, 0.005)
        assertNotNull(r.meanGammaPm)
        // Davies at I=0.154, |z|=1 gives ~0.758
        assertEquals(0.758, r.meanGammaPm!!, 0.015)
        assertNull(r.chargeBalanceWarning)
    }

    @Test
    fun multivalentSalts_weightChargeSquaredCorrectly() {
        val cacl2 = IonicEngine.calculate(
            entries = listOf(SolutionEntry("1", electrolyteId = "cacl2", displayLabel = "CaCl₂", concentrationText = "0.05", unit = ConcUnit.M.name)),
            temperatureText = "25.0",
            tempUnit = TempUnit.CELSIUS,
            modelMode = ActivityModelMode.AUTO
        )
        // I = 0.5 * (0.05*4 + 0.10*1) = 0.15 M
        assertEquals(0.15, cacl2.ionicStrengthM, 1e-6)
        assertEquals(ActiveActivityModel.DAVIES, cacl2.activeModel)

        val mgso4 = IonicEngine.calculate(
            entries = listOf(SolutionEntry("2", electrolyteId = "mgso4", displayLabel = "MgSO₄", concentrationText = "0.02", unit = ConcUnit.M.name)),
            temperatureText = "25.0",
            tempUnit = TempUnit.CELSIUS,
            modelMode = ActivityModelMode.AUTO
        )
        // I = 0.5 * (0.02*4 + 0.02*4) = 0.08 M -> Extended D-H
        assertEquals(0.08, mgso4.ionicStrengthM, 1e-6)
        assertEquals(ActiveActivityModel.EXTENDED_DH, mgso4.activeModel)

        val alcl3 = IonicEngine.calculate(
            entries = listOf(SolutionEntry("3", electrolyteId = "alcl3", displayLabel = "AlCl₃", concentrationText = "0.01", unit = ConcUnit.M.name)),
            temperatureText = "25.0",
            tempUnit = TempUnit.CELSIUS,
            modelMode = ActivityModelMode.AUTO
        )
        // I = 0.5 * (0.01*9 + 0.03*1) = 0.06 M -> Extended D-H
        assertEquals(0.06, alcl3.ionicStrengthM, 1e-6)
        assertEquals(ActiveActivityModel.EXTENDED_DH, alcl3.activeModel)
        assertNull(alcl3.chargeBalanceWarning)
    }

    @Test
    fun pbsBuffer_aggregatesCommonIonsAndMarksMixedMeanGamma() {
        val pbs = IonicCatalog.presets.first { it.id == "pbs" }
        val r = IonicEngine.calculate(pbs.entries, "25.0", TempUnit.CELSIUS, ActivityModelMode.AUTO)
        // NaCl 137 + KCl 2.7 + Na2HPO4 10*3 + KH2PO4 1.8 = 171.5 mM = 0.1715 M
        assertEquals(0.1715, r.ionicStrengthM, 1e-6)
        assertEquals(ActiveActivityModel.DAVIES, r.activeModel)
        assertNull(r.meanGammaPm)
        assertEquals("Mixed", r.meanGammaLabel)
        val naRow = r.ions.first { it.symbol == "Na⁺" }
        // Na+ = 137 mM + 2*10 mM = 157 mM
        assertEquals(0.157, naRow.molarityM, 1e-6)
        assertNull(r.chargeBalanceWarning)
    }

    @Test
    fun autoModelSelection_switchesAtThresholdsAndFlagsHighI() {
        val dilute = IonicEngine.calculate(
            entries = listOf(SolutionEntry("d", electrolyteId = "kcl", displayLabel = "KCl", concentrationText = "1", unit = ConcUnit.MM.name)),
            temperatureText = "25.0",
            tempUnit = TempUnit.CELSIUS,
            modelMode = ActivityModelMode.AUTO
        )
        assertEquals(ActiveActivityModel.LIMITING_LAW, dilute.activeModel)
        assertFalse(dilute.exceedsDaviesRange)

        val concentrated = IonicEngine.calculate(
            entries = listOf(SolutionEntry("h", electrolyteId = "nacl", displayLabel = "NaCl", concentrationText = "1.0", unit = ConcUnit.M.name)),
            temperatureText = "25.0",
            tempUnit = TempUnit.CELSIUS,
            modelMode = ActivityModelMode.AUTO
        )
        assertEquals(ActiveActivityModel.DAVIES, concentrated.activeModel)
        assertTrue(concentrated.exceedsDaviesRange)
    }

    @Test
    fun customIon_detectsChargeImbalanceAndUsesKiellandDiameter() {
        val r = IonicEngine.calculate(
            entries = listOf(
                SolutionEntry(
                    id = "c1",
                    isCustomIon = true,
                    displayLabel = "La³⁺",
                    concentrationText = "10",
                    unit = ConcUnit.MM.name,
                    customSymbol = "La³⁺",
                    customCharge = 3,
                    customKiellandPm = "900"
                )
            ),
            temperatureText = "25.0",
            tempUnit = TempUnit.CELSIUS,
            modelMode = ActivityModelMode.EXTENDED_DH
        )
        // I = 0.5 * 0.01 * 9 = 0.045 M
        assertEquals(0.045, r.ionicStrengthM, 1e-6)
        assertNotNull(r.chargeBalanceWarning)
        assertEquals(1, r.ions.size)
        assertEquals(900.0, r.ions.first().kiellandPm, 1e-6)
    }

    @Test
    fun kspSolubility_handlesSaltingInCommonIonAndExtremeKsp() {
        val c = IonicEngine.computeConstants(25.0, TempUnit.CELSIUS)

        // BaSO4 in 0.154 M diverse-ion background -> salting-in enhancement
        val baSession = com.example.ui.calculators.ionic.IonicSession(
            kspSaltId = "baso4",
            kspBgIonicStrength = "0.154",
            kspCommonType = com.example.ui.calculators.ionic.CommonIonType.NONE.name
        )
        val ba = com.example.ui.calculators.ionic.IonicKspEngine.computeSolubilityResult(baSession, c)
        assertEquals(sqrt(1.08e-10), ba.idealSolubilityM, 1e-8)
        assertTrue(ba.realSolubilityM > ba.idealSolubilityM * 2.0)
        assertTrue(ba.percentChangeFromIdeal > 100.0)
        assertTrue(ba.converged)
        assertEquals(41, ba.curvePoints.size)

        // AgCl with common anion 10 mM Cl- -> suppresses solubility drastically
        val agSession = com.example.ui.calculators.ionic.IonicSession(
            kspSaltId = "agcl",
            kspBgIonicStrength = "0",
            kspCommonType = com.example.ui.calculators.ionic.CommonIonType.ANION.name,
            kspCommonConc = "10",
            kspCommonUnit = ConcUnit.MM.name
        )
        val ag = com.example.ui.calculators.ionic.IonicKspEngine.computeSolubilityResult(agSession, c)
        assertEquals(1.77e-8, ag.idealSolubilityM, 1e-10)
        assertTrue(ag.realSolubilityM > ag.idealSolubilityM) // tiny activity boost vs ideal at 0.01 M

        // Extreme Ksp Fe(OH)3 does not underflow or produce NaN
        val feSession = com.example.ui.calculators.ionic.IonicSession(
            kspSaltId = "feoh3",
            kspBgIonicStrength = "0.1",
            kspCommonType = com.example.ui.calculators.ionic.CommonIonType.NONE.name
        )
        val fe = com.example.ui.calculators.ionic.IonicKspEngine.computeSolubilityResult(feSession, c)
        assertTrue(fe.idealSolubilityM.isFinite() && fe.idealSolubilityM > 0.0)
        assertTrue(fe.realSolubilityM.isFinite() && fe.realSolubilityM > fe.idealSolubilityM)
    }

    @Test
    fun kspPrecipitation_classifiesSupersaturatedAndUndersaturated() {
        val c = IonicEngine.computeConstants(25.0, TempUnit.CELSIUS)
        val superSession = com.example.ui.calculators.ionic.IonicSession(
            kspSaltId = "baso4",
            kspPrecipCation = "1.0",
            kspPrecipCationUnit = ConcUnit.MM.name,
            kspPrecipAnion = "1.0",
            kspPrecipAnionUnit = ConcUnit.MM.name,
            kspBgIonicStrength = "0"
        )
        val superRes = com.example.ui.calculators.ionic.IonicKspEngine.computePrecipitationResult(superSession, c)
        assertEquals(com.example.ui.calculators.ionic.SaturationStatus.SUPERSATURATED, superRes.status)
        assertTrue(superRes.saturationIndex > 0.0)

        val underSession = com.example.ui.calculators.ionic.IonicSession(
            kspSaltId = "baso4",
            kspPrecipCation = "0.001",
            kspPrecipCationUnit = ConcUnit.MM.name,
            kspPrecipAnion = "0.001",
            kspPrecipAnionUnit = ConcUnit.MM.name,
            kspBgIonicStrength = "0"
        )
        val underRes = com.example.ui.calculators.ionic.IonicKspEngine.computePrecipitationResult(underSession, c)
        assertEquals(com.example.ui.calculators.ionic.SaturationStatus.UNDERSATURATED, underRes.status)
        assertTrue(underRes.saturationIndex < 0.0)
    }

    @Test
    fun conductivity_cellCalAndOstwaldMatchTextbookValues() {
        val calSession = com.example.ui.calculators.ionic.IonicSession(
            condCalStdId = "kcl_001",
            condCalTemp = "25.0",
            condCalInputType = com.example.ui.calculators.ionic.CellCalInputType.CONDUCTANCE_US.name,
            condCalReading = "1413"
        )
        val cal = com.example.ui.calculators.ionic.IonicConductivityEngine.computeCellCalibration(calSession)
        assertEquals(1.0, cal.cellConstantCmInv!!, 1e-4)

        val condSession = com.example.ui.calculators.ionic.IonicSession(
            condKappaText = "161.1",
            condKappaUnit = com.example.ui.calculators.ionic.CondUnit.US_CM.name,
            condBlankText = "1.5",
            condConcText = "10",
            condConcUnit = ConcUnit.MM.name,
            condElectrolyteId = "ch3cooh"
        )
        val m = com.example.ui.calculators.ionic.IonicConductivityEngine.computeMolarConductivity(condSession)
        assertEquals(15.96, m.molarConductivity!!, 0.05)
        assertEquals(390.5, m.lambdaM0!!, 0.1)
        assertEquals(4.76, m.pKa!!, 0.05)
    }

    @Test
    fun kohlrauschAndOstwaldFits_recoverLambda0AndPKa() {
        val strongSession = com.example.ui.calculators.ionic.IonicSession(
            condKohlrauschType = com.example.ui.calculators.ionic.KohlrauschType.STRONG.name,
            condKohlrauschInputMode = com.example.ui.calculators.ionic.KohlrauschInputMode.LAMBDA_M.name,
            condKohlrauschRows = com.example.ui.calculators.ionic.IonicConductivityCatalog.sampleStrongKcl
        )
        val strongFit = com.example.ui.calculators.ionic.IonicConductivityEngine.fitKohlrausch(strongSession)
        assertNull(strongFit.errorMessage)
        assertTrue(strongFit.lambdaM0!! in 147.0..152.0)
        assertTrue(strongFit.rSquared!! > 0.99)

        val weakSession = com.example.ui.calculators.ionic.IonicSession(
            condKohlrauschType = com.example.ui.calculators.ionic.KohlrauschType.WEAK.name,
            condKohlrauschInputMode = com.example.ui.calculators.ionic.KohlrauschInputMode.LAMBDA_M.name,
            condKohlrauschRows = com.example.ui.calculators.ionic.IonicConductivityCatalog.sampleWeakAceticAcid
        )
        val weakFit = com.example.ui.calculators.ionic.IonicConductivityEngine.fitKohlrausch(weakSession)
        assertNull(weakFit.errorMessage)
        assertEquals(390.5, weakFit.lambdaM0!!, 25.0)
        assertEquals(4.76, weakFit.pKa!!, 0.1)
        assertTrue(weakFit.rSquared!! > 0.999)
    }

    @Test
    fun csvParserAndShareReport_workAcrossTabs() {
        val rows = com.example.ui.calculators.ionic.IonicConductivityEngine.parseCsvRows(
            "c,Lambda\n0.001, 146.95\n0.005; 143.55\n0.010\t141.27\n"
        )
        assertEquals(3, rows.size)

        val state = com.example.ui.calculators.ionic.IonicUiState(
            session = com.example.ui.calculators.ionic.IonicSession(
                activeTab = com.example.ui.calculators.ionic.IonicTab.CONDUCTIVITY.name,
                condSubMode = com.example.ui.calculators.ionic.CondSubMode.KOHLRAUSCH_FIT.name,
                condKohlrauschRows = com.example.ui.calculators.ionic.IonicConductivityCatalog.sampleStrongKcl
            ),
            kohlrauschFitResult = com.example.ui.calculators.ionic.IonicConductivityEngine.fitKohlrausch(
                com.example.ui.calculators.ionic.IonicSession(
                    condKohlrauschRows = com.example.ui.calculators.ionic.IonicConductivityCatalog.sampleStrongKcl
                )
            )
        )
        val report = com.example.ui.calculators.ionic.IonicConductivityEngine.buildShareReport(state)
        assertTrue(report.contains("CSV Data"))
        assertTrue(report.contains("Λm°"))
    }
}
