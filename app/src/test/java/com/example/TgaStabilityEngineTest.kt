package com.example

import com.example.ui.calculators.tga.TgaAnalysisResult
import com.example.ui.calculators.tga.TgaAtmosphere
import com.example.ui.calculators.tga.TgaDegradationStep
import com.example.ui.calculators.tga.TgaDtgUiState
import com.example.ui.calculators.tga.TgaLoiCategory
import com.example.ui.calculators.tga.TgaResampledPoint
import com.example.ui.calculators.tga.TgaStabilityEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TgaStabilityEngineTest {

    @Test
    fun vanKrevelenLoi_computesInertThresholdsAndSkipsOxidative() {
        // Oxidative atmospheres must return null
        assertNull(TgaStabilityEngine.computeVanKrevelenLoi(25.0, TgaAtmosphere.AIR))
        assertNull(TgaStabilityEngine.computeVanKrevelenLoi(25.0, TgaAtmosphere.O2))

        // Flammable: LOI = 17.5 + 0.4 * 5 = 19.5 < 21
        val flam = TgaStabilityEngine.computeVanKrevelenLoi(5.0, TgaAtmosphere.N2)
        assertNotNull(flam)
        assertEquals(19.5, flam!!.loiPct, 1e-6)
        assertEquals(TgaLoiCategory.FLAMMABLE, flam.category)

        // Slow-burning: LOI = 17.5 + 0.4 * 15 = 23.5 (21..28)
        val slow = TgaStabilityEngine.computeVanKrevelenLoi(15.0, TgaAtmosphere.AR)
        assertNotNull(slow)
        assertEquals(23.5, slow!!.loiPct, 1e-6)
        assertEquals(TgaLoiCategory.SLOW_BURNING, slow.category)

        // Self-extinguishing: LOI = 17.5 + 0.4 * 28 = 28.7 >= 28
        val selfExt = TgaStabilityEngine.computeVanKrevelenLoi(28.0, TgaAtmosphere.N2)
        assertNotNull(selfExt)
        assertEquals(28.7, selfExt!!.loiPct, 1e-6)
        assertEquals(TgaLoiCategory.SELF_EXTINGUISHING, selfExt.category)
    }

    @Test
    fun buildCompositionSlices_includesDriftWhenSumBelow100() {
        val steps = listOf(
            TgaDegradationStep(
                id = "s1",
                label = "Step 1",
                tStartC = 40.0,
                tEndC = 140.0,
                weightLossPct = 10.0,
                componentAssignment = "Adsorbed H₂O"
            ),
            TgaDegradationStep(
                id = "s2",
                label = "Step 2",
                tStartC = 250.0,
                tEndC = 480.0,
                weightLossPct = 70.0,
                componentAssignment = "Polymer Backbone"
            )
        )

        val slices = TgaStabilityEngine.buildCompositionSlices(
            steps = steps,
            residualPct = 15.0,
            initialMassMg = 10.0,
            tFinalC = 800.0,
            residueLabel = "TiO₂ Ash"
        )

        assertEquals(4, slices.size)
        assertEquals("Adsorbed H₂O", slices[0].label)
        assertEquals(1.0, slices[0].massMg, 1e-6)
        assertEquals("Polymer Backbone", slices[1].label)
        assertEquals(7.0, slices[1].massMg, 1e-6)
        assertTrue(slices[2].isDrift)
        assertEquals("Unassigned / Drift", slices[2].label)
        assertEquals(5.0, slices[2].weightPct, 1e-6)
        assertEquals(0.5, slices[2].massMg, 1e-6)
        assertTrue(slices[3].isResidue)
        assertEquals("TiO₂ Ash", slices[3].label)
        assertEquals(1.5, slices[3].massMg, 1e-6)

        // Exact 100% balance should omit Unassigned / Drift
        val exactSlices = TgaStabilityEngine.buildCompositionSlices(
            steps = steps,
            residualPct = 20.0,
            initialMassMg = 10.0,
            tFinalC = 800.0,
            residueLabel = ""
        )
        assertEquals(3, exactSlices.size)
        assertFalse(exactSlices.any { it.isDrift })
        assertEquals("Ash / Char Residue", exactSlices.last().label)
    }

    @Test
    fun checkStoichiometry_matchesCalciumOxalateMonohydrateLosses() {
        val mw = 146.11

        val waterLoss = TgaStabilityEngine.checkStoichiometry(mw, 12.3)
        assertNotNull(waterLoss)
        assertEquals("1 × H₂O", waterLoss!!.topMatches.first().label)
        assertEquals(1.0, waterLoss.nWaterMolecules, 0.05)

        val coLoss = TgaStabilityEngine.checkStoichiometry(mw, 19.2)
        assertNotNull(coLoss)
        assertEquals("CO", coLoss!!.topMatches.first().label)

        val co2Loss = TgaStabilityEngine.checkStoichiometry(mw, 30.1)
        assertNotNull(co2Loss)
        assertEquals("CO₂", co2Loss!!.topMatches.first().label)

        assertNull(TgaStabilityEngine.checkStoichiometry(0.0, 10.0))
        assertNull(TgaStabilityEngine.checkStoichiometry(mw, 0.0))
    }

    @Test
    fun computeFillerLoading_handlesStandardDryBasisAndClamping() {
        // Standard Air: R_matrix = 0%, R_filler = 100%, R_comp = 14% -> 14 wt%
        val standard = TgaStabilityEngine.computeFillerLoading(
            rCompPct = 14.0,
            rMatrixPct = 0.0,
            rFillerPct = 100.0
        )
        assertTrue(standard.isValid)
        assertFalse(standard.dryBasisApplied)
        assertEquals(14.0, standard.fillerWtPct, 1e-6)
        assertEquals(86.0, standard.matrixWtPct, 1e-6)
        assertNull(standard.note)

        // Dry basis excluding 10% moisture: effective residue = 18 / 0.9 = 20%
        // With matrix char 10% and filler 100%: (20 - 10) / (100 - 10) = 11.111%
        val dryBasis = TgaStabilityEngine.computeFillerLoading(
            rCompPct = 18.0,
            rMatrixPct = 10.0,
            rFillerPct = 100.0,
            excludeMoisture = true,
            moistureLossPct = 10.0
        )
        assertTrue(dryBasis.isValid)
        assertTrue(dryBasis.dryBasisApplied)
        assertEquals(20.0, dryBasis.effectiveResiduePct, 1e-6)
        assertEquals(11.111111, dryBasis.fillerWtPct, 1e-4)

        // Clamping when below matrix char
        val clampedLow = TgaStabilityEngine.computeFillerLoading(
            rCompPct = 5.0,
            rMatrixPct = 10.0,
            rFillerPct = 100.0
        )
        assertTrue(clampedLow.isValid)
        assertEquals(0.0, clampedLow.fillerWtPct, 1e-6)
        assertNotNull(clampedLow.note)

        // Invalid when filler == matrix
        val invalid = TgaStabilityEngine.computeFillerLoading(
            rCompPct = 20.0,
            rMatrixPct = 50.0,
            rFillerPct = 50.0
        )
        assertFalse(invalid.isValid)
        assertNotNull(invalid.note)
    }

    @Test
    fun buildFullReport_containsMetadataBenchmarksLoiStepsAndCsv() {
        val steps = listOf(
            TgaDegradationStep(
                id = "s1",
                label = "Step 1",
                tStartC = 280.0,
                tEndC = 450.0,
                tOnsetC = 320.5,
                tPeakC = 378.2,
                maxRatePerC = 0.625,
                weightLossPct = 72.0,
                massLossMg = 7.2,
                componentAssignment = "Epoxy, resin backbone"
            )
        )
        val grid = listOf(
            TgaResampledPoint(30.0, 100.0, 100.0, 0.0, 0.0),
            TgaResampledPoint(800.0, 28.0, 28.0, 0.01, 0.1)
        )
        val state = TgaDtgUiState(
            sampleName = "FR-Epoxy Blend",
            notes = "Duplicate run",
            atmosphere = TgaAtmosphere.N2,
            heatingRateCPerMin = 10.0,
            initialMassMg = 10.0,
            residueLabel = "Carbonaceous Char",
            steps = steps,
            analysisResult = TgaAnalysisResult(
                gridPoints = grid,
                steps = steps,
                t5PctC = 308.0,
                t10PctC = 325.0,
                t50PctC = 382.0,
                tInitialC = 30.0,
                tFinalC = 800.0,
                residualPct = 28.0,
                residualMg = 2.8,
                ipdtC = 542.5
            )
        )

        val report = TgaStabilityEngine.buildFullReport(state)

        assertTrue(report.contains("Sample: FR-Epoxy Blend"))
        assertTrue(report.contains("Atmosphere: N₂"))
        assertTrue(report.contains("T5%: 308 °C"))
        assertTrue(report.contains("T10%: 325 °C"))
        assertTrue(report.contains("T50%: 382 °C"))
        assertTrue(report.contains("Main T_onset (ISO 11358): 320.5 °C"))
        assertTrue(report.contains("Main T_max (Strongest DTG): 378.2 °C"))
        assertTrue(report.contains("IPDT (Doyle): 542.5 °C"))
        assertTrue(report.contains("Estimated LOI (Van Krevelen): 28.7% (Self-Extinguishing ≥ 28%)"))
        assertTrue(report.contains("Carbonaceous Char: 28.00% (2.800 mg) | Total Loss: 72.00%"))
        assertTrue(report.contains("Step 1,Epoxy; resin backbone,"))
        assertTrue(report.contains("Temp_C,Weight_pct,DTG_pct_per_C"))
        assertTrue(report.contains("30.00,100.000,0.00000"))
        assertTrue(report.contains("800.00,28.000,0.01000"))
    }
}
