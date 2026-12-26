package com.example.ui.calculators.uvvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

class UvVisTaucEngineTest {

    @Test
    fun computeTaucCurve_filtersInvalidWavelengthsAndSortsAscendingEnergy() {
        val raw = listOf(
            UvVisDataPoint(wavelengthNm = -10.0, yValue = 1.0),
            UvVisDataPoint(wavelengthNm = 0.0, yValue = 1.0),
            UvVisDataPoint(wavelengthNm = 300.0, yValue = 1.2),
            UvVisDataPoint(wavelengthNm = 600.0, yValue = 0.1),
            UvVisDataPoint(wavelengthNm = 400.0, yValue = 0.5)
        )
        val tauc = UvVisTaucEngine.computeTaucCurve(
            sampledPoints = raw,
            yAxisQuantity = YAxisQuantity.ABSORBANCE,
            transitionType = TaucTransitionType.DIRECT_ALLOWED
        )
        assertEquals(3, tauc.size)
        // Ascending hν means descending wavelength: 600 -> 400 -> 300
        assertEquals(600.0, tauc[0].wavelengthNm, 1e-6)
        assertEquals(400.0, tauc[1].wavelengthNm, 1e-6)
        assertEquals(300.0, tauc[2].wavelengthNm, 1e-6)
        assertEquals(1239.84193 / 400.0, tauc[1].photonEnergyEv, 1e-5)
        val expectedDirect = (0.5 * (1239.84193 / 400.0)).pow(2.0)
        assertEquals(expectedDirect, tauc[1].taucY, 1e-5)
    }

    @Test
    fun computeAlphaRel_handlesAbsorbanceTransmittanceAndKubelkaMunk() {
        // Absorbance clamps negative to 0
        assertEquals(0.0, UvVisTaucEngine.computeAlphaRel(-0.3, YAxisQuantity.ABSORBANCE), 1e-9)
        assertEquals(1.4, UvVisTaucEngine.computeAlphaRel(1.4, YAxisQuantity.ABSORBANCE), 1e-9)

        // Transmittance: T = 10% -> A = 1.0; T = 0% clamped to 0.01% -> A = 4.0
        assertEquals(1.0, UvVisTaucEngine.computeAlphaRel(10.0, YAxisQuantity.TRANSMITTANCE), 1e-6)
        assertEquals(4.0, UvVisTaucEngine.computeAlphaRel(0.0, YAxisQuantity.TRANSMITTANCE), 1e-6)
        assertEquals(0.0, UvVisTaucEngine.computeAlphaRel(120.0, YAxisQuantity.TRANSMITTANCE), 1e-6)

        // Kubelka-Munk Reflectance: %R = 50% -> R = 0.5 -> F(R) = (0.5)^2 / (1.0) = 0.25
        assertEquals(0.25, UvVisTaucEngine.computeAlphaRel(50.0, YAxisQuantity.REFLECTANCE), 1e-6)
        // Clamped extremes should stay finite and non-negative
        val lowR = UvVisTaucEngine.computeAlphaRel(0.0, YAxisQuantity.REFLECTANCE)
        val highR = UvVisTaucEngine.computeAlphaRel(100.0, YAxisQuantity.REFLECTANCE)
        assertTrue(lowR.isFinite() && lowR > 100.0)
        assertTrue(highR.isFinite() && highR >= 0.0)
    }

    @Test
    fun computeTaucCurve_supportsAllFourTransitionExponents() {
        val sample = listOf(UvVisDataPoint(wavelengthNm = 413.28064, yValue = 2.0)) // hν ≈ 3.0 eV, α·hν ≈ 6.0
        val base = 2.0 * (1239.84193 / 413.28064)

        val dAllowed = UvVisTaucEngine.computeTaucCurve(sample, YAxisQuantity.ABSORBANCE, TaucTransitionType.DIRECT_ALLOWED).first()
        val iAllowed = UvVisTaucEngine.computeTaucCurve(sample, YAxisQuantity.ABSORBANCE, TaucTransitionType.INDIRECT_ALLOWED).first()
        val dForbidden = UvVisTaucEngine.computeTaucCurve(sample, YAxisQuantity.ABSORBANCE, TaucTransitionType.DIRECT_FORBIDDEN).first()
        val iForbidden = UvVisTaucEngine.computeTaucCurve(sample, YAxisQuantity.ABSORBANCE, TaucTransitionType.INDIRECT_FORBIDDEN).first()

        assertEquals(base.pow(2.0), dAllowed.taucY, 1e-5)
        assertEquals(sqrt(base), iAllowed.taucY, 1e-5)
        assertEquals(base.pow(2.0 / 3.0), dForbidden.taucY, 1e-5)
        assertEquals(base.pow(1.0 / 3.0), iForbidden.taucY, 1e-5)
    }

    @Test
    fun fitLinearRegion_exactLineAndNegativeSlopeHandling() {
        // y = 4*E - 12 -> Eg = 3.0 eV, R^2 = 1.0
        val pts = (0..10).map { i ->
            val e = 3.2 + i * 0.1
            val y = 4.0 * e - 12.0
            TaucPoint(UvVisTaucEngine.HC_EV_NM / e, y, y, e, y)
        }
        val fit = UvVisTaucEngine.fitLinearRegion(pts, 3.2, 4.2)
        assertNotNull(fit)
        assertTrue(fit!!.isValid)
        assertEquals(4.0, fit.slope, 1e-6)
        assertEquals(-12.0, fit.intercept, 1e-6)
        assertEquals(1.0, fit.rSquared, 1e-6)
        assertEquals(3.0, fit.bandGapEv!!, 1e-6)
        assertEquals(UvVisTaucEngine.HC_EV_NM / 3.0, fit.absorptionEdgeNm!!, 1e-4)
        assertEquals(TaucFitQuality.EXCELLENT, fit.quality)

        // Fewer than 2 points returns null
        assertNull(UvVisTaucEngine.fitLinearRegion(pts, 5.0, 6.0))

        // Negative slope is invalid
        val fallingPts = (0..5).map { i ->
            val e = 2.0 + i * 0.1
            val y = 10.0 - 2.0 * e
            TaucPoint(UvVisTaucEngine.HC_EV_NM / e, y, y, e, y)
        }
        val negFit = UvVisTaucEngine.fitLinearRegion(fallingPts, 2.0, 2.5)
        assertNotNull(negFit)
        assertFalse(negFit!!.isValid)
        assertNull(negFit.bandGapEv)
    }

    @Test
    fun autoFitLinearEdge_findsTiO2DirectBandGapNear3_2eV() {
        // Synthetic direct semiconductor with Eg = 3.20 eV:
        // flat tail below 3.20 eV, clean linear rise in (α·hν)^2 above 3.20 eV, soft saturation above 3.9 eV
        val trueEg = 3.20
        val sampled = (0 until 180).map { i ->
            val wl = 220.0 + (i.toDouble() / 179.0) * (760.0 - 220.0)
            val hv = UvVisTaucEngine.HC_EV_NM / wl
            val taucSq = when {
                hv <= trueEg -> 0.05
                hv <= 3.95 -> 0.05 + 22.0 * (hv - trueEg)
                else -> 0.05 + 22.0 * (3.95 - trueEg) + 3.0 * tanh((hv - 3.95) * 2.0)
            }
            val absVal = sqrt(taucSq) / hv
            UvVisDataPoint(wavelengthNm = wl, yValue = absVal)
        }
        val tauc = UvVisTaucEngine.computeTaucCurve(
            sampledPoints = sampled,
            yAxisQuantity = YAxisQuantity.ABSORBANCE,
            transitionType = TaucTransitionType.DIRECT_ALLOWED
        )

        val window = UvVisTaucEngine.autoFitLinearEdge(tauc)
        assertNotNull(window)
        val fit = UvVisTaucEngine.fitLinearRegion(tauc, window!!.first, window.second)
        assertNotNull(fit)
        assertTrue(fit!!.isValid)
        assertTrue("Expected R² >= 0.99, got ${fit.rSquared}", fit.rSquared >= 0.99)
        assertEquals("Expected Eg near 3.20 eV, got ${fit.bandGapEv}", trueEg, fit.bandGapEv!!, 0.08)
    }

    @Test
    fun autoFitLinearEdge_targetsFundamentalOnsetWhenSecondaryUvRiseExists() {
        // Primary fundamental edge at 3.05 eV (moderate slope), plateau 3.6–4.3 eV,
        // then huge secondary UV absorption wall rising sharply above 4.35 eV.
        val primaryEg = 3.05
        val sampled = (0 until 200).map { i ->
            val wl = 200.0 + (i.toDouble() / 199.0) * (780.0 - 200.0)
            val hv = UvVisTaucEngine.HC_EV_NM / wl
            val taucSq = when {
                hv <= primaryEg -> 0.08
                hv <= 3.70 -> 0.08 + 16.0 * (hv - primaryEg)
                hv <= 4.35 -> 0.08 + 16.0 * (3.70 - primaryEg) + 1.5 * tanh((hv - 3.70) * 3.0)
                else -> 0.08 + 16.0 * (3.70 - primaryEg) + 1.5 + 38.0 * (hv - 4.35)
            }
            val absVal = sqrt(taucSq) / hv
            UvVisDataPoint(wavelengthNm = wl, yValue = absVal)
        }
        val tauc = UvVisTaucEngine.computeTaucCurve(
            sampledPoints = sampled,
            yAxisQuantity = YAxisQuantity.ABSORBANCE,
            transitionType = TaucTransitionType.DIRECT_ALLOWED
        )

        val window = UvVisTaucEngine.autoFitLinearEdge(tauc)
        assertNotNull(window)
        val fit = UvVisTaucEngine.fitLinearRegion(tauc, window!!.first, window.second)
        assertNotNull(fit)
        assertTrue(fit!!.isValid)
        assertTrue("Expected fit window on primary edge (< 4.2 eV), got ${fit.eLow}–${fit.eHigh}", fit.eHigh < 4.2)
        assertTrue("Expected R² >= 0.985, got ${fit.rSquared}", fit.rSquared >= 0.985)
        assertEquals("Expected Eg near 3.05 eV, got ${fit.bandGapEv}", primaryEg, fit.bandGapEv!!, 0.12)
    }

    @Test
    fun spectralRegion_classifiesWavelengthsCorrectly() {
        assertEquals(SpectralRegion.UV, SpectralRegion.fromWavelengthNm(350.0))
        assertEquals(SpectralRegion.VIOLET, SpectralRegion.fromWavelengthNm(410.0))
        assertEquals(SpectralRegion.BLUE, SpectralRegion.fromWavelengthNm(470.0))
        assertEquals(SpectralRegion.GREEN, SpectralRegion.fromWavelengthNm(530.0))
        assertEquals(SpectralRegion.YELLOW, SpectralRegion.fromWavelengthNm(580.0))
        assertEquals(SpectralRegion.ORANGE, SpectralRegion.fromWavelengthNm(605.0))
        assertEquals(SpectralRegion.RED, SpectralRegion.fromWavelengthNm(680.0))
        assertEquals(SpectralRegion.NEAR_IR, SpectralRegion.fromWavelengthNm(820.0))
    }

    @Test
    fun buildShareReport_containsMetadataSummaryAndCsv() {
        val pts = listOf(
            TaucPoint(400.0, 0.3, 0.3, 3.0996, 0.864),
            TaucPoint(350.0, 1.2, 1.2, 3.5424, 18.07)
        )
        val fit = UvVisTaucEngine.fitLinearRegion(pts, 3.09, 3.55)
        val report = UvVisTaucEngine.buildShareReport(
            yAxisQuantity = YAxisQuantity.REFLECTANCE,
            transitionType = TaucTransitionType.DIRECT_ALLOWED,
            taucPoints = pts,
            fit = fit,
            includeCsv = true
        )
        assertTrue(report.contains("UV-Vis Band Gap (Tauc Plot) Report"))
        assertTrue(report.contains("Reflectance (%R)"))
        assertTrue(report.contains("Direct Allowed (n = 2)"))
        assertTrue(report.contains("Band Gap (Eg):"))
        assertTrue(report.contains("lambda_nm,y_value,hv_eV,tauc_y"))
        assertTrue(report.contains("400.00"))
    }

    @Test
    fun viewModel_enteringTaucTab_autoFits_changesTransition_andExportsReport() {
        val vm = UvVisBandGapViewModel()
        val cal = vm.uiState.value.calibration
        // Feed a clean TiO2-like trace
        val trace = (0 until 140).map { i ->
            val wl = 240.0 + (i.toDouble() / 139.0) * (720.0 - 240.0)
            val absVal = 0.05 + 0.78 * (1.0 - tanh((wl - 385.0) / 14.0))
            cal.dataToNormalized(wl, absVal)!!
        }
        vm.startFreehandTrace(trace.first())
        trace.drop(1).forEach { vm.appendFreehandTrace(it) }
        vm.finishFreehandTrace()

        // Before entering Tab 2, auto-fit has not run yet
        assertFalse(vm.uiState.value.hasAutoFitRunForCurrentCurve)

        // Switching to Tab 2 triggers automatic linear-edge fit
        vm.selectTab(UvVisTab.TAUC_PLOT)
        val afterEnter = vm.uiState.value
        assertEquals(UvVisTab.TAUC_PLOT, afterEnter.activeTab)
        assertTrue(afterEnter.hasAutoFitRunForCurrentCurve)
        assertNotNull(afterEnter.fitWindowLowEv)
        assertNotNull(afterEnter.fitWindowHighEv)

        val directFit = vm.getCurrentTaucFit()
        assertNotNull(directFit)
        assertTrue(directFit!!.isValid)

        // Switching transition type re-runs auto-fit cleanly
        vm.selectTransitionType(TaucTransitionType.INDIRECT_ALLOWED)
        assertEquals(TaucTransitionType.INDIRECT_ALLOWED, vm.uiState.value.transitionType)
        assertTrue(vm.uiState.value.hasAutoFitRunForCurrentCurve)

        // Share report is generated cleanly
        val report = vm.buildShareReport()
        assertNotNull(report)
        assertTrue(report!!.contains("Indirect Allowed (n = ½)"))
        assertTrue(abs(directFit.bandGapEv!! - 3.2) < 0.7)
    }
}
