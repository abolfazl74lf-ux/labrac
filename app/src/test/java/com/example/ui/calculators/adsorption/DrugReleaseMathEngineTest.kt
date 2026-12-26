package com.example.ui.calculators.adsorption

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt

class DrugReleaseMathEngineTest {

    @Test
    fun drugLoading_supernatantAndDirectMassAndDenominatorModes() {
        // Supernatant mode: m_init = 5.0 mg, m_carrier = 40.0 mg, V_sup = 10 mL, C_sup = 120 mg/L -> m_free = 1.2 mg
        val supResult = DrugReleaseMathEngine.computeDrugLoading(
            initialDrugInput = 5.0,
            carrierMassMg = 40.0,
            drugMassUnit = DrugMassUnit.MG,
            freeDrugMode = FreeDrugMode.SUPERNATANT_CONC,
            freeDrugDirectInput = null,
            supVolumeMl = 10.0,
            supMeasuredRaw = 120.0,
            supDfOverride = null,
            dlDenominatorMode = DlDenominatorMode.TOTAL_LOADED_CARRIER,
            calibration = CalibrationConfig()
        )
        assertEquals(1.2, supResult.mFreeMg!!, 1e-6)
        assertEquals(3.8, supResult.mLoadedMg!!, 1e-6)
        assertEquals(76.0, supResult.eePercent!!, 1e-6)
        assertEquals((3.8 / 43.8) * 100.0, supResult.dlPercent!!, 1e-6)

        // Dry carrier only denominator
        val dryResult = DrugReleaseMathEngine.computeDrugLoading(
            initialDrugInput = 5.0,
            carrierMassMg = 40.0,
            drugMassUnit = DrugMassUnit.MG,
            freeDrugMode = FreeDrugMode.DIRECT_MASS,
            freeDrugDirectInput = 1.2,
            supVolumeMl = null,
            supMeasuredRaw = null,
            supDfOverride = null,
            dlDenominatorMode = DlDenominatorMode.DRY_CARRIER_ONLY,
            calibration = CalibrationConfig()
        )
        assertEquals((3.8 / 40.0) * 100.0, dryResult.dlPercent!!, 1e-6)
    }

    @Test
    fun drugLoading_absorbanceModeWithDilutionFactor() {
        // A = 0.05 * C + 0.01 -> A_sup = 0.31 -> C = 6.0 mg/L * DF 20 = 120 mg/L
        val cal = CalibrationConfig(
            mode = InputConcentrationMode.ABSORBANCE_TO_CONC,
            slopeInput = "0.05",
            interceptInput = "0.01",
            defaultDfInput = "20"
        )
        val res = DrugReleaseMathEngine.computeDrugLoading(
            initialDrugInput = 5000.0, // 5000 ug = 5 mg
            carrierMassMg = 40.0,
            drugMassUnit = DrugMassUnit.UG,
            freeDrugMode = FreeDrugMode.SUPERNATANT_CONC,
            freeDrugDirectInput = null,
            supVolumeMl = 10.0,
            supMeasuredRaw = 0.31,
            supDfOverride = null,
            dlDenominatorMode = DlDenominatorMode.TOTAL_LOADED_CARRIER,
            calibration = cal
        )
        assertEquals(120.0, res.resolvedSupConcMgPerL!!, 1e-6)
        assertEquals(1.2, res.mFreeMg!!, 1e-6)
        assertEquals(3.8, res.mLoadedMg!!, 1e-6)
    }

    @Test
    fun cumulativeRelease_sortsByTimeAndAppliesSamplingReplacementCorrection() {
        // Deliberately unsorted inputs: t = 2h (C=20 mg/L), t = 1h (C=10 mg/L), t = 3h (C=30 mg/L)
        // V_total = 50 mL (0.05 L), V_sample = 2 mL (0.002 L), M0 = 2.0 mg
        val inputs = listOf(
            ReleaseRowInput(timeInput = "2", measuredInput = "20"),
            ReleaseRowInput(timeInput = "1", measuredInput = "10"),
            ReleaseRowInput(timeInput = "3", measuredInput = "30")
        )
        val rows = DrugReleaseMathEngine.computeReleaseRows(
            inputs = inputs,
            m0Display = 2.0,
            drugMassUnit = DrugMassUnit.MG,
            vTotalMl = 50.0,
            vSampleMl = 2.0,
            calibration = CalibrationConfig()
        )

        assertEquals(1.0, rows[0].time, 1e-6)
        assertEquals(0.5, rows[0].cumulativeMassMg, 1e-6) // 10*0.05 = 0.50 mg
        assertEquals(25.0, rows[0].releasePercent!!, 1e-6)

        assertEquals(2.0, rows[1].time, 1e-6)
        assertEquals(1.02, rows[1].cumulativeMassMg, 1e-6) // 20*0.05 + 10*0.002 = 1.02 mg
        assertEquals(51.0, rows[1].releasePercent!!, 1e-6)

        assertEquals(3.0, rows[2].time, 1e-6)
        assertEquals(1.56, rows[2].cumulativeMassMg, 1e-6) // 30*0.05 + (10+20)*0.002 = 1.56 mg
        assertEquals(78.0, rows[2].releasePercent!!, 1e-6)
        assertFalse(rows[2].exceeds100)
    }

    @Test
    fun cumulativeRelease_flagsExceeds100WithoutClamping() {
        val inputs = listOf(
            ReleaseRowInput(timeInput = "1", measuredInput = "50")
        )
        val rows = DrugReleaseMathEngine.computeReleaseRows(
            inputs = inputs,
            m0Display = 2.0,
            drugMassUnit = DrugMassUnit.MG,
            vTotalMl = 50.0, // Q = 2.5 mg -> F = 125%
            vSampleMl = 0.0,
            calibration = CalibrationConfig()
        )
        assertEquals(125.0, rows[0].releasePercent!!, 1e-6)
        assertTrue(rows[0].exceeds100)
    }

    @Test
    fun releaseModels_fitZeroOrderFirstOrderHiguchiAndPeppasCorrectly() {
        // Exact Higuchi diffusion F = 20 * sqrt(t)
        val higuchiRows = listOf(1.0, 2.0, 4.0, 9.0, 16.0).map { t ->
            val f = 20.0 * sqrt(t)
            ComputedReleaseRow(
                id = t.toString(),
                time = t,
                measuredValue = 0.0,
                dfUsed = 1.0,
                concMgPerL = 0.0,
                cumulativeMassMg = f / 100.0,
                cumulativeMassDisplay = f / 100.0,
                releasePercent = f,
                exceeds100 = false,
                isValid = true
            )
        }
        val hFit = DrugReleaseMathEngine.fitReleaseModels(higuchiRows, ReleaseGeometry.SPHERE)
        assertNotNull(hFit.higuchi)
        assertEquals(20.0, hFit.higuchi!!.kH, 1e-5)
        assertEquals(1.0, hFit.higuchi!!.rSquared, 1e-6)

        // Exact Korsmeyer-Peppas: F = 100 * 0.20 * t^0.65 (3 points <= 60%, no fallback)
        val kpRows = listOf(0.5, 1.0, 2.0, 4.0, 8.0).map { t ->
            val f = 100.0 * 0.20 * t.pow(0.65)
            ComputedReleaseRow(
                id = "kp_$t",
                time = t,
                measuredValue = 0.0,
                dfUsed = 1.0,
                concMgPerL = 0.0,
                cumulativeMassMg = f / 100.0,
                cumulativeMassDisplay = f / 100.0,
                releasePercent = f,
                exceeds100 = false,
                isValid = true
            )
        }
        val kpFit = DrugReleaseMathEngine.fitReleaseModels(kpRows, ReleaseGeometry.SPHERE)
        assertNotNull(kpFit.korsmeyerPeppas)
        assertEquals(0.65, kpFit.korsmeyerPeppas!!.n, 1e-4)
        assertEquals(0.20, kpFit.korsmeyerPeppas!!.kKp, 1e-4)
        assertFalse(kpFit.korsmeyerPeppas!!.usedFallbackBeyond60)
        assertTrue(kpFit.korsmeyerPeppas!!.mechanismLabel.startsWith("Anomalous"))

        // Exact First-Order: F = 100 * (1 - exp(-0.15 * t))
        val foRows = listOf(1.0, 2.0, 4.0, 6.0, 8.0).map { t ->
            val f = 100.0 * (1.0 - exp(-0.15 * t))
            ComputedReleaseRow(
                id = "fo_$t",
                time = t,
                measuredValue = 0.0,
                dfUsed = 1.0,
                concMgPerL = 0.0,
                cumulativeMassMg = f / 100.0,
                cumulativeMassDisplay = f / 100.0,
                releasePercent = f,
                exceeds100 = false,
                isValid = true
            )
        }
        val foFit = DrugReleaseMathEngine.fitReleaseModels(foRows, ReleaseGeometry.SPHERE)
        assertNotNull(foFit.firstOrder)
        assertEquals(0.15, foFit.firstOrder!!.k1, 1e-5)
        assertEquals(1.0, foFit.firstOrder!!.rSquared, 1e-6)
    }

    @Test
    fun korsmeyerPeppas_usesFallbackWhenFewerThanThreePointsBelow60Percent() {
        val lateRows = listOf(
            ComputedReleaseRow("1", 1.0, 0.0, 1.0, 0.0, 0.0, 0.0, 45.0, false, true),
            ComputedReleaseRow("2", 2.0, 0.0, 1.0, 0.0, 0.0, 0.0, 58.0, false, true),
            ComputedReleaseRow("3", 4.0, 0.0, 1.0, 0.0, 0.0, 0.0, 74.0, false, true),
            ComputedReleaseRow("4", 8.0, 0.0, 1.0, 0.0, 0.0, 0.0, 88.0, false, true)
        )
        val fit = DrugReleaseMathEngine.fitReleaseModels(lateRows, ReleaseGeometry.SPHERE)
        assertNotNull(fit.korsmeyerPeppas)
        assertTrue(fit.korsmeyerPeppas!!.usedFallbackBeyond60)
    }

    @Test
    fun ritgerPeppas_classifiesAllThreeGeometries() {
        assertEquals("Fickian Diffusion", DrugReleaseMathEngine.classifyReleaseMechanism(0.43, ReleaseGeometry.SPHERE))
        assertTrue(DrugReleaseMathEngine.classifyReleaseMechanism(0.62, ReleaseGeometry.SPHERE).startsWith("Anomalous"))
        assertTrue(DrugReleaseMathEngine.classifyReleaseMechanism(0.85, ReleaseGeometry.SPHERE).startsWith("Case-II"))
        assertEquals("Super Case-II Transport", DrugReleaseMathEngine.classifyReleaseMechanism(0.95, ReleaseGeometry.SPHERE))

        assertEquals("Fickian Diffusion", DrugReleaseMathEngine.classifyReleaseMechanism(0.44, ReleaseGeometry.CYLINDER))
        assertTrue(DrugReleaseMathEngine.classifyReleaseMechanism(0.89, ReleaseGeometry.CYLINDER).startsWith("Case-II"))

        assertEquals("Fickian Diffusion", DrugReleaseMathEngine.classifyReleaseMechanism(0.49, ReleaseGeometry.THIN_FILM))
        assertTrue(DrugReleaseMathEngine.classifyReleaseMechanism(1.00, ReleaseGeometry.THIN_FILM).startsWith("Case-II"))
    }
}
