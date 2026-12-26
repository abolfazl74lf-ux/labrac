package com.example

import com.example.ui.calculators.xrd.BroadeningModel
import com.example.ui.calculators.xrd.CrystallinityMethod
import com.example.ui.calculators.xrd.ScherrerInputPeak
import com.example.ui.calculators.xrd.XrdAnode
import com.example.ui.calculators.xrd.XrdMathEngine
import com.example.ui.calculators.xrd.XrdReportExporter
import com.example.ui.calculators.xrd.XrdScherrerEngine
import com.example.ui.calculators.xrd.XrdTab
import com.example.ui.calculators.xrd.XrdUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XrdScherrerEngineTest {

    @Test
    fun scherrer_singlePeakMatchesTextbookCalculation() {
        // Cu Kα = 1.5406 Å, K = 0.90, 2θ = 25.28°, β = 0.50°, no instrumental broadening
        val res = XrdScherrerEngine.analyze(
            peaks = listOf(ScherrerInputPeak("p1", 25.28, 0.50)),
            wavelengthA = XrdAnode.CU_KA.wavelengthA,
            shapeFactorK = 0.90,
            betaInstDeg = 0.0,
            broadeningModel = BroadeningModel.GAUSSIAN
        )
        assertEquals(1, res.validCount)
        assertEquals(0, res.overCorrectedCount)
        val pk = res.peakResults.first()
        // Expected: D ≈ 16.3 nm, δ ≈ 3.76e15 m^-2
        assertEquals(16.28, pk.crystalliteSizeNm!!, 0.15)
        assertEquals(3.77e15, pk.dislocationDensityM2!!, 0.15e15)
        assertNotNull(pk.microstrainSingle)
    }

    @Test
    fun scherrer_flagsOverCorrectedPeakGaussianAndLorentzian() {
        val peaks = listOf(
            ScherrerInputPeak("narrow", 28.0, 0.08),
            ScherrerInputPeak("good", 40.0, 0.40)
        )
        val gauss = XrdScherrerEngine.analyze(peaks, 1.5406, 0.90, 0.10, BroadeningModel.GAUSSIAN)
        assertEquals(1, gauss.validCount)
        assertEquals(1, gauss.overCorrectedCount)
        assertTrue(gauss.peakResults.first().isOverCorrected)
        assertNull(gauss.peakResults.first().crystalliteSizeNm)

        val lorentz = XrdScherrerEngine.analyze(peaks, 1.5406, 0.90, 0.10, BroadeningModel.LORENTZIAN)
        assertEquals(1, lorentz.validCount)
        // Lorentzian subtracts linearly so corrected FWHM is smaller → larger D than Gaussian
        assertTrue(lorentz.peakResults[1].crystalliteSizeNm!! > gauss.peakResults[1].crystalliteSizeNm!!)
    }

    @Test
    fun williamsonHall_sampleZnoRecoversSizeStrainAndHighR2() {
        val res = XrdScherrerEngine.analyze(
            peaks = XrdScherrerEngine.SAMPLE_ZNO_WH_PEAKS,
            wavelengthA = XrdAnode.CU_KA.wavelengthA,
            shapeFactorK = 0.90,
            betaInstDeg = 0.08,
            broadeningModel = BroadeningModel.GAUSSIAN
        )
        assertEquals(5, res.validCount)
        val wh = res.whResult
        assertNotNull(wh)
        wh!!
        // Should closely recover D_WH ≈ 25 nm, ε_WH ≈ +0.0020 (0.20%), R² > 0.95
        assertEquals(25.0, wh.crystalliteSizeNm!!, 4.0)
        assertEquals(0.0020, wh.microstrain!!, 0.0005)
        assertTrue("Expected strong linear fit R² > 0.95, got ${wh.rSquared}", wh.rSquared > 0.95)
    }

    @Test
    fun williamsonHall_guardsNegativeInterceptGracefully() {
        // Sharply decreasing FWHM with angle causes negative intercept or negative slope
        val artificial = listOf(
            ScherrerInputPeak("a", 20.0, 0.15),
            ScherrerInputPeak("b", 40.0, 0.45),
            ScherrerInputPeak("c", 65.0, 0.95)
        )
        val res = XrdScherrerEngine.analyze(artificial, 1.5406, 0.90, 0.0, BroadeningModel.GAUSSIAN)
        val wh = res.whResult!!
        assertTrue("Expected negative intercept", wh.intercept <= 0.0)
        assertNull("Size must be undefined when intercept <= 0", wh.crystalliteSizeNm)
        assertNotNull("Must show physical explanation warning", wh.warningMessage)
    }

    @Test
    fun crystallinityIndex_areaRatioSegalAndRawXyEstimate() {
        val areaCi = XrdScherrerEngine.calculateAreaRatioCi(70.0, 30.0)!!
        assertEquals(CrystallinityMethod.AREA_RATIO, areaCi.method)
        assertEquals(70.0, areaCi.ciPct, 0.01)

        val segalCi = XrdScherrerEngine.calculateSegalCi(1000.0, 220.0)!!
        assertEquals(CrystallinityMethod.SEGAL, segalCi.method)
        assertEquals(78.0, segalCi.ciPct, 0.01)

        val rawEstimate = XrdScherrerEngine.estimateAreaRatioFromRawXy(XrdMathEngine.generateAnataseSampleData())
        assertNotNull(rawEstimate)
        assertTrue(rawEstimate!!.first > rawEstimate.second)
    }

    @Test
    fun reportExporter_generatesTabTailoredReports() {
        val sampleState = XrdUiState(
            activeTab = XrdTab.SCHERRER_WH,
            useCustomScherrerPeaks = true,
            scherrerCustomPeaks = XrdScherrerEngine.SAMPLE_ZNO_WH_PEAKS,
            betaInstDeg = 0.08,
            ciMethod = CrystallinityMethod.SEGAL,
            ciI200Input = "1000",
            ciIamInput = "250"
        )
        val report = XrdReportExporter.buildReport(
            sampleState,
            sampleState.scherrerAnalysis,
            sampleState.crystallinityResult
        )
        assertTrue(report.contains("WILLIAMSON–HALL"))
        assertTrue(report.contains("2theta_deg,fwhm_obs_deg,beta_corr_deg,D_nm"))
        assertTrue(report.contains("CI = 75.0%"))

        val tab1State = sampleState.copy(activeTab = XrdTab.DIGITIZER_PEAKS, peaks = XrdMathEngine.sampleAnatasePeaks())
        val tab1Report = XrdReportExporter.buildReport(tab1State, tab1State.scherrerAnalysis, null)
        assertTrue(tab1Report.contains("2theta_deg,d_angstrom,rel_intensity_pct,fwhm_deg"))
    }
}
