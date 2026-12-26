package com.example

import com.example.ui.calculators.isotherms.AdsorptionIsothermEngine
import com.example.ui.calculators.isotherms.IsothermCapacityUnit
import com.example.ui.calculators.isotherms.IsothermConcUnit
import com.example.ui.calculators.isotherms.IsothermDataRow
import com.example.ui.calculators.isotherms.IsothermExperiment
import com.example.ui.calculators.isotherms.IsothermFitSortBy
import com.example.ui.calculators.isotherms.IsothermInputMode
import com.example.ui.calculators.isotherms.IsothermMassUnit
import com.example.ui.calculators.isotherms.IsothermMath
import com.example.ui.calculators.isotherms.IsothermModelType
import com.example.ui.calculators.isotherms.IsothermSampleDatasets
import com.example.ui.calculators.isotherms.IsothermSampleKind
import com.example.ui.calculators.isotherms.IsothermTempUnit
import com.example.ui.calculators.isotherms.IsothermThermoEngine
import com.example.ui.calculators.isotherms.IsothermVolumeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

class IsothermEngineTest {

    @Test
    fun batchQeAndRemoval_mgL_mL_mg_matchesFormula() {
        val exp = IsothermExperiment(
            title = "Batch Test",
            inputMode = IsothermInputMode.BATCH.name,
            volumeText = "50",
            volumeUnit = IsothermVolumeUnit.ML.name,
            massText = "25",
            massUnit = IsothermMassUnit.MG.name,
            concUnit = IsothermConcUnit.MG_L.name,
            capacityUnit = IsothermCapacityUnit.MG_G.name
        )
        // V/m = 0.05 L / 0.025 g = 2.0 L/g
        // qe = (100 - 20) * 2.0 = 160 mg/g, R% = 80%
        val pt = IsothermMath.computePoint(exp, IsothermDataRow(c0Text = "100", ceText = "20"))
        assertNotNull(pt)
        assertEquals(160.0, pt!!.qe, 1e-6)
        assertEquals(80.0, pt.removalPct!!, 1e-6)
        assertEquals(20.0, pt.ce, 1e-6)
    }

    @Test
    fun batchQe_unitConversions_litersAndGramsAndMolarMass() {
        val exp = IsothermExperiment(
            title = "Unit Conversion Test",
            inputMode = IsothermInputMode.BATCH.name,
            volumeText = "0.25",
            volumeUnit = IsothermVolumeUnit.L.name,
            massText = "0.5",
            massUnit = IsothermMassUnit.G.name,
            concUnit = IsothermConcUnit.MG_L.name,
            capacityUnit = IsothermCapacityUnit.MMOL_G.name,
            molarMassText = "319.85"
        )
        val pt = IsothermMath.computePoint(exp, IsothermDataRow(c0Text = "100", ceText = "36.03"))
        assertNotNull(pt)
        assertEquals(0.1, pt!!.qe, 1e-5)

        val expRev = exp.copy(
            concUnit = IsothermConcUnit.MMOL_L.name,
            capacityUnit = IsothermCapacityUnit.MG_G.name
        )
        val ptRev = IsothermMath.computePoint(expRev, IsothermDataRow(c0Text = "1.0", ceText = "0.2"))
        assertNotNull(ptRev)
        assertEquals(127.94, ptRev!!.qe, 1e-4)

        val expMol = exp.copy(
            concUnit = IsothermConcUnit.MOL_L.name,
            capacityUnit = IsothermCapacityUnit.MMOL_G.name,
            molarMassText = ""
        )
        val ptMol = IsothermMath.computePoint(expMol, IsothermDataRow(c0Text = "0.002", ceText = "0.0005"))
        assertNotNull(ptMol)
        assertEquals(0.75, ptMol!!.qe, 1e-5)
    }

    @Test
    fun batchQe_rejectsInvalidOrNegativeDeltaC() {
        val exp = IsothermExperiment(
            title = "Invalid Test",
            inputMode = IsothermInputMode.BATCH.name,
            volumeText = "50",
            massText = "25"
        )
        assertNull(IsothermMath.computePoint(exp, IsothermDataRow(c0Text = "20", ceText = "25")))
        assertNull(IsothermMath.computePoint(exp, IsothermDataRow(c0Text = "0", ceText = "0")))
        assertNull(IsothermMath.computePoint(exp, IsothermDataRow(c0Text = "50", ceText = "-1")))

        val crossNoMw = exp.copy(
            concUnit = IsothermConcUnit.MG_L.name,
            capacityUnit = IsothermCapacityUnit.MMOL_G.name,
            molarMassText = ""
        )
        assertNull(IsothermMath.computePoint(crossNoMw, IsothermDataRow(c0Text = "50", ceText = "10")))
    }

    @Test
    fun directMode_returnsCeAndQeWithoutRemoval() {
        val exp = IsothermExperiment(
            title = "Direct Test",
            inputMode = IsothermInputMode.DIRECT.name
        )
        val pt = IsothermMath.computePoint(exp, IsothermDataRow(ceText = "12.5", qeText = "54.1"))
        assertNotNull(pt)
        assertEquals(12.5, pt!!.ce, 1e-6)
        assertEquals(54.1, pt.qe, 1e-6)
        assertNull(pt.removalPct)
        assertNull(pt.c0)
    }

    @Test
    fun csvParser_handlesHeadersCommentsAndDelimiters() {
        val csvBatch = """
            # Batch isotherm run
            C0 (mg/L), Ce (mg/L)
            20, 1.6
            40; 4.5
            60	9.2
            bad_line
            80 16.4
        """.trimIndent()
        val parsedBatch = IsothermMath.parseCsvRows(csvBatch, IsothermInputMode.BATCH)
        assertEquals(4, parsedBatch.size)
        assertEquals("20", parsedBatch[0].c0Text)
        assertEquals("1.6", parsedBatch[0].ceText)
        assertEquals("60", parsedBatch[2].c0Text)
        assertEquals("9.2", parsedBatch[2].ceText)

        val csvDirect = """
            Ce,qe
            2.5,24.8
            12.5,54.1
        """.trimIndent()
        val parsedDirect = IsothermMath.parseCsvRows(csvDirect, IsothermInputMode.DIRECT)
        assertEquals(2, parsedDirect.size)
        assertEquals("2.5", parsedDirect[0].ceText)
        assertEquals("24.8", parsedDirect[0].qeText)
    }

    @Test
    fun computeSortedPoints_ordersByAscendingCe() {
        val exp = IsothermExperiment(
            title = "Sort Test",
            inputMode = IsothermInputMode.DIRECT.name,
            rows = listOf(
                IsothermDataRow(ceText = "45", qeText = "90"),
                IsothermDataRow(ceText = "5", qeText = "20"),
                IsothermDataRow(ceText = "18", qeText = "50")
            )
        )
        val sorted = IsothermMath.computeSortedPoints(exp)
        assertEquals(listOf(5.0, 18.0, 45.0), sorted.map { it.ce })
    }

    @Test
    fun temperatureUnitConversions_areConsistent() {
        assertEquals(298.15, IsothermTempUnit.CELSIUS.toKelvin(25.0), 1e-6)
        assertEquals(25.0, IsothermTempUnit.KELVIN.toCelsius(298.15), 1e-6)
        assertEquals(298.15, IsothermTempUnit.KELVIN.fromKelvin(298.15), 1e-6)
        assertEquals(25.0, IsothermTempUnit.CELSIUS.fromKelvin(298.15), 1e-6)
    }

    @Test
    fun allSampleDatasets_produceValidMonotonicPoints() {
        for (kind in IsothermSampleKind.entries) {
            val sample = IsothermSampleDatasets.createSample(kind)
            val points = IsothermMath.computeSortedPoints(sample)
            assertEquals("Expected all rows valid for $kind", sample.rows.size, points.size)
            assertTrue("Expected at least 6 points for $kind", points.size >= 6)
            for (i in 1 until points.size) {
                assertTrue("Ce should increase for $kind", points[i].ce > points[i - 1].ce)
                assertTrue("qe should be positive for $kind", points[i].qe > 0.0)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Step 2: 8-Model NLLS Engine Tests
    // -------------------------------------------------------------------------
    @Test
    fun nllsEngine_recoversExactLangmuirParameters() {
        val trueQmax = 200.0
        val trueKl = 0.12
        val ce = doubleArrayOf(2.0, 5.0, 10.0, 20.0, 40.0, 70.0, 110.0, 160.0)
        val qe = DoubleArray(ce.size) { i -> (trueQmax * trueKl * ce[i]) / (1.0 + trueKl * ce[i]) }

        val suite = AdsorptionIsothermEngine.fitAllModelsFromArrays(
            dataSignature = "syn_langmuir",
            ce = ce,
            qe = qe,
            temperatureK = 298.15,
            concUnit = IsothermConcUnit.MG_L,
            capacityUnit = IsothermCapacityUnit.MG_G,
            molarMassGmol = 319.85
        )
        assertNull(suite.errorMessage)
        assertEquals(8, suite.results.count { it.succeeded })
        val lang = suite.results.first { it.model == IsothermModelType.LANGMUIR }
        assertEquals(trueQmax, lang.rawParams["qmax"]!!, 1e-2)
        assertEquals(trueKl, lang.rawParams["KL"]!!, 1e-4)
        assertEquals(1.0, lang.r2, 1e-6)
        assertEquals(0.0, lang.rmse, 1e-4)
        assertEquals(120, lang.curvePoints.size)

        val weightSum = suite.results.sumOf { it.akaikeWeightPct }
        assertEquals(100.0, weightSum, 1e-3)
    }

    @Test
    fun nllsEngine_recoversExactFreundlichParameters() {
        val trueKf = 18.5
        val trueNf = 2.4
        val ce = doubleArrayOf(1.5, 4.0, 9.0, 18.0, 35.0, 65.0, 100.0, 150.0)
        val qe = DoubleArray(ce.size) { i -> trueKf * ce[i].pow(1.0 / trueNf) }

        val suite = AdsorptionIsothermEngine.fitAllModelsFromArrays(
            dataSignature = "syn_freundlich",
            ce = ce,
            qe = qe,
            temperatureK = 298.15,
            concUnit = IsothermConcUnit.MG_L,
            capacityUnit = IsothermCapacityUnit.MG_G,
            molarMassGmol = 207.2
        )
        val fr = suite.results.first { it.model == IsothermModelType.FREUNDLICH }
        assertTrue(fr.succeeded)
        assertEquals(trueKf, fr.rawParams["KF"]!!, 1e-2)
        assertEquals(trueNf, fr.rawParams["nF"]!!, 1e-3)
        assertEquals(1.0 / trueNf, fr.rawParams["invNF"]!!, 1e-3)
        assertEquals(1.0, fr.r2, 1e-6)
    }

    @Test
    fun nllsEngine_recoversExactTemkinAndDubininRadushkevichParameters() {
        val tempK = 298.15
        val mw = 319.85
        val trueAt = 2.5
        val trueBt = 75.0
        val ceT = doubleArrayOf(2.0, 5.0, 12.0, 25.0, 50.0, 90.0, 140.0, 200.0)
        val qeT = DoubleArray(ceT.size) { i ->
            (AdsorptionIsothermEngine.GAS_CONSTANT_J_MOL_K * tempK / trueBt) * ln(trueAt * ceT[i])
        }
        val suiteT = AdsorptionIsothermEngine.fitAllModelsFromArrays(
            dataSignature = "syn_temkin",
            ce = ceT,
            qe = qeT,
            temperatureK = tempK,
            concUnit = IsothermConcUnit.MG_L,
            capacityUnit = IsothermCapacityUnit.MG_G,
            molarMassGmol = mw
        )
        val temkin = suiteT.results.first { it.model == IsothermModelType.TEMKIN }
        assertTrue(temkin.succeeded)
        assertEquals(trueAt, temkin.rawParams["AT"]!!, 1e-2)
        assertEquals(trueBt, temkin.rawParams["bT"]!!, 1e-2)
        assertEquals(1.0, temkin.r2, 1e-6)

        val trueQs = 260.0
        val trueEDr = 11.5
        val trueBeta = 1.0 / (2.0 * trueEDr * trueEDr)
        val qeDr = DoubleArray(ceT.size) { i ->
            val ceMolL = ceT[i] / (1000.0 * mw)
            val eps = AdsorptionIsothermEngine.GAS_CONSTANT_KJ_MOL_K * tempK * ln(1.0 + 1.0 / ceMolL)
            trueQs * exp(-trueBeta * eps * eps)
        }
        val suiteDr = AdsorptionIsothermEngine.fitAllModelsFromArrays(
            dataSignature = "syn_dr",
            ce = ceT,
            qe = qeDr,
            temperatureK = tempK,
            concUnit = IsothermConcUnit.MG_L,
            capacityUnit = IsothermCapacityUnit.MG_G,
            molarMassGmol = mw
        )
        val dr = suiteDr.results.first { it.model == IsothermModelType.DUBININ_RADUSHKEVICH }
        assertTrue(dr.succeeded)
        assertTrue(dr.drExactMolarUnits)
        assertEquals(trueQs, dr.rawParams["qs"]!!, 0.5)
        assertEquals(trueEDr, dr.drEnergyKjMol!!, 0.05)
        assertEquals(1.0 / sqrt(2.0 * dr.rawParams["betaDR"]!!), dr.drEnergyKjMol!!, 1e-6)
        assertEquals(1.0, dr.r2, 1e-6)
    }

    @Test
    fun nllsEngine_recoversExactJovanovicAndThreeParamModels() {
        val ce = doubleArrayOf(1.5, 4.0, 8.0, 15.0, 28.0, 50.0, 85.0, 130.0)
        val trueQ = 150.0
        val trueKj = 0.045
        val qeJ = DoubleArray(ce.size) { i -> trueQ * (1.0 - exp(-trueKj * ce[i])) }
        val suiteJ = AdsorptionIsothermEngine.fitAllModelsFromArrays(
            "syn_jov", ce, qeJ, 298.15, IsothermConcUnit.MG_L, IsothermCapacityUnit.MG_G, 319.85
        )
        val jov = suiteJ.results.first { it.model == IsothermModelType.JOVANOVIC }
        assertTrue(jov.succeeded)
        assertEquals(trueQ, jov.rawParams["qmax"]!!, 0.1)
        assertEquals(trueKj, jov.rawParams["KJ"]!!, 1e-4)
        assertEquals(1.0, jov.r2, 1e-6)

        val trueKs = 0.08
        val trueNs = 1.4
        val qeS = DoubleArray(ce.size) { i ->
            val term = (trueKs * ce[i]).pow(trueNs)
            trueQ * term / (1.0 + term)
        }
        val suiteS = AdsorptionIsothermEngine.fitAllModelsFromArrays(
            "syn_sips", ce, qeS, 298.15, IsothermConcUnit.MG_L, IsothermCapacityUnit.MG_G, 319.85
        )
        val sips = suiteS.results.first { it.model == IsothermModelType.SIPS }
        assertTrue(sips.succeeded)
        assertEquals(trueQ, sips.rawParams["qmax"]!!, 0.5)
        assertEquals(trueNs, sips.rawParams["nS"]!!, 0.05)
        assertTrue(sips.r2 > 0.9999)
    }

    @Test
    fun nllsEngine_missingMwFlagsDrNoteAndSortsProperly() {
        val sample = IsothermSampleDatasets.createSample(IsothermSampleKind.MB_HYDROGEL_LANGMUIR)
            .copy(molarMassText = "")
        val suite = AdsorptionIsothermEngine.fitAllModels(sample)
        assertFalse(suite.drExactMolarUnits)
        val dr = suite.results.first { it.model == IsothermModelType.DUBININ_RADUSHKEVICH }
        assertNotNull(dr.derivedNote)
        assertNull(dr.drEnergyKjMol)

        val byR2 = AdsorptionIsothermEngine.sortResults(suite.results, IsothermFitSortBy.R2)
        assertTrue(byR2.first().r2 >= byR2.last().r2)

        val byRmse = AdsorptionIsothermEngine.sortResults(suite.results, IsothermFitSortBy.RMSE)
        assertTrue(byRmse.first().rmse <= byRmse.last().rmse)

        val byAic = AdsorptionIsothermEngine.sortResults(suite.results, IsothermFitSortBy.AIC)
        assertTrue(byAic.first().aic <= byAic.last().aic)

        val byChi = AdsorptionIsothermEngine.sortResults(suite.results, IsothermFitSortBy.CHI_SQ)
        assertTrue(byChi.first().chiSq <= byChi.last().chiSq)
    }

    @Test
    fun nllsEngine_requiresAtLeastFourValidPoints() {
        val exp = IsothermExperiment(
            title = "Too Few",
            inputMode = IsothermInputMode.DIRECT.name,
            rows = listOf(
                IsothermDataRow(ceText = "2", qeText = "10"),
                IsothermDataRow(ceText = "5", qeText = "22"),
                IsothermDataRow(ceText = "10", qeText = "35")
            )
        )
        val suite = AdsorptionIsothermEngine.fitAllModels(exp)
        assertNotNull(suite.errorMessage)
        assertNull(suite.bestModel)
        assertTrue(suite.results.isEmpty())
    }

    @Test
    fun allSampleDatasets_convergeOnAllEightModels() {
        for (kind in IsothermSampleKind.entries) {
            val sample = IsothermSampleDatasets.createSample(kind)
            val suite = AdsorptionIsothermEngine.fitAllModels(sample)
            assertNull("Unexpected error for $kind: ${suite.errorMessage}", suite.errorMessage)
            assertEquals("All 8 models should succeed for $kind", 8, suite.results.count { it.succeeded })
            assertNotNull("Best model should exist for $kind", suite.bestModel)
            assertTrue("Best R² should be > 0.95 for $kind (was ${suite.bestModel!!.r2})", suite.bestModel!!.r2 > 0.95)
            assertEquals(100.0, suite.results.sumOf { it.akaikeWeightPct }, 1e-2)
        }
    }

    // -------------------------------------------------------------------------
    // Step 3: RL, Mechanism Badges, Dose/Equilibrium Predictors, K°eq & Share
    // -------------------------------------------------------------------------
    @Test
    fun thermoEngine_separationFactorRL_matchesFormula() {
        val rl = IsothermThermoEngine.computeSeparationFactor(kL = 0.1, c0List = listOf(20.0, 100.0))
        assertNotNull(rl)
        // RL(20) = 1/3 = 0.3333, RL(100) = 1/11 = 0.0909
        assertEquals(1.0 / 11.0, rl!!.rlAtC0Max, 1e-6)
        assertEquals(1.0 / 3.0, rl.rlAtC0Min, 1e-6)
        assertEquals("Favorable", rl.badge)
    }

    @Test
    fun thermoEngine_doseAndEquilibriumRoundTrip_isConsistent() {
        val sample = IsothermSampleDatasets.createSample(IsothermSampleKind.MB_HYDROGEL_LANGMUIR)
        val suite = AdsorptionIsothermEngine.fitAllModels(sample)
        val lang = suite.results.first { it.model == IsothermModelType.LANGMUIR }

        // Mode A: target 90% removal of 100 mg/L in 0.05 L
        val dose = IsothermThermoEngine.computeRequiredDose(
            result = lang,
            c0 = 100.0,
            volumeL = 0.05,
            targetRemovalPct = 90.0,
            temperatureK = 298.15,
            concUnit = IsothermConcUnit.MG_L,
            capUnit = IsothermCapacityUnit.MG_G,
            molarMassGmol = 319.85
        )
        assertNotNull(dose)
        assertEquals(10.0, dose!!.targetCe, 1e-6)

        // Mode B: feed required mass back into bisection equilibrium solver -> should recover 90% removal!
        val eq = IsothermThermoEngine.predictEquilibrium(
            result = lang,
            c0 = 100.0,
            volumeL = 0.05,
            massGrams = dose.requiredMassGrams,
            temperatureK = 298.15,
            concUnit = IsothermConcUnit.MG_L,
            capUnit = IsothermCapacityUnit.MG_G,
            molarMassGmol = 319.85
        )
        assertNotNull(eq)
        assertTrue(eq!!.converged)
        assertEquals(90.0, eq.removalPct, 0.01)
        assertEquals(10.0, eq.eqCe, 0.01)
    }

    @Test
    fun thermoEngine_standardKeqAndDeltaG_matchesIupacFormula() {
        val sample = IsothermSampleDatasets.createSample(IsothermSampleKind.MB_HYDROGEL_LANGMUIR)
        val suite = AdsorptionIsothermEngine.fitAllModels(sample)
        val lang = suite.results.first { it.model == IsothermModelType.LANGMUIR }
        val kL = lang.rawParams["KL"]!!
        val mw = 319.85
        val tempK = 298.15

        val thermo = IsothermThermoEngine.computeStandardThermo(
            selectedResult = lang,
            langmuirResult = lang,
            concUnit = IsothermConcUnit.MG_L,
            tempK = tempK,
            molarMassGmol = mw
        )
        assertNotNull(thermo)
        val expectedKeq = kL * mw * 1000.0
        val expectedDg = -AdsorptionIsothermEngine.GAS_CONSTANT_KJ_MOL_K * tempK * ln(expectedKeq)
        assertEquals(expectedKeq, thermo!!.kEqDimensionless, 1e-4)
        assertEquals(expectedDg, thermo.deltaGKjMol, 1e-5)
        assertTrue(thermo.spontaneous)

        // Missing Mw in mg/L mode returns null cleanly
        assertNull(
            IsothermThermoEngine.computeStandardThermo(lang, lang, IsothermConcUnit.MG_L, tempK, null)
        )
    }

    @Test
    fun thermoEngine_buildShareReport_containsRankedModelsAndCsv() {
        val sample = IsothermSampleDatasets.createSample(IsothermSampleKind.MB_HYDROGEL_LANGMUIR)
        val suite = AdsorptionIsothermEngine.fitAllModels(sample)
        val lang = suite.results.first { it.model == IsothermModelType.LANGMUIR }
        val rl = IsothermThermoEngine.computeSeparationFactor(lang.rawParams["KL"]!!, listOf(20.0, 220.0))
        val thermo = IsothermThermoEngine.computeStandardThermo(lang, lang, IsothermConcUnit.MG_L, 298.15, 319.85)
        val (subject, body) = IsothermThermoEngine.buildShareReport(sample, suite, IsothermModelType.LANGMUIR, rl, thermo)
        assertTrue(subject.contains("Methylene Blue"))
        assertTrue(body.contains("RANKED 8-MODEL COMPARISON"))
        assertTrue(body.contains("Ce,qe_exp,qe_fit,residual"))
        assertTrue(body.contains("Langmuir"))
        assertTrue(body.contains("ΔG°"))
    }
}
