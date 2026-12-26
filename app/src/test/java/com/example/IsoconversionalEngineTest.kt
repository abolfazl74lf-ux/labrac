package com.example

import com.example.ui.calculators.physical.kissinger.IctacMechanismDiagnosis
import com.example.ui.calculators.physical.kissinger.IsoMethod
import com.example.ui.calculators.physical.kissinger.IsoconversionalThermalEngine
import com.example.ui.calculators.physical.kissinger.KissingerUiState
import com.example.ui.calculators.physical.kissinger.TgaTempUnit
import com.example.ui.calculators.physical.kissinger.ThermalKineticsTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IsoconversionalEngineTest {

    @Test
    fun singleStepPolymer_starinkRecovers168AndSingleStepBadge() {
        val matrix = IsoconversionalThermalEngine.sampleSingleStepPolymer()
        val analysis = IsoconversionalThermalEngine.computeAnalysis(matrix)

        assertEquals(9, analysis.slices.size)
        val starink = analysis.summaries[IsoMethod.STARINK]
        val kas = analysis.summaries[IsoMethod.KAS]
        val ofw = analysis.summaries[IsoMethod.OFW]

        assertNotNull(starink)
        assertNotNull(kas)
        assertNotNull(ofw)
        assertEquals(168.0, starink!!.meanEaKj, 2.0)
        assertTrue("Expected CV < 10%, got ${starink.cvPercent}", starink.cvPercent < 10.0)
        assertTrue("Expected R² > 0.999, got ${starink.meanRSquared}", starink.meanRSquared > 0.999)
        assertEquals(IctacMechanismDiagnosis.SINGLE_STEP, starink.diagnosis)
    }

    @Test
    fun multiStepComposite_detectsRisingEaAndComplexDiagnosis() {
        val matrix = IsoconversionalThermalEngine.sampleMultiStepComposite()
        val analysis = IsoconversionalThermalEngine.computeAnalysis(matrix)

        assertEquals(9, analysis.slices.size)
        val starink = analysis.summaries[IsoMethod.STARINK]
        assertNotNull(starink)
        assertTrue("Expected CV >= 20%, got ${starink!!.cvPercent}", starink.cvPercent >= 20.0)
        assertEquals(IctacMechanismDiagnosis.MULTI_STEP, starink.diagnosis)

        val firstEa = analysis.slices.first().fits[IsoMethod.STARINK]!!.eaKjPerMol
        val lastEa = analysis.slices.last().fits[IsoMethod.STARINK]!!.eaKjPerMol
        assertEquals(95.0, firstEa, 3.0)
        assertEquals(185.0, lastEa, 3.0)
        assertTrue(lastEa > firstEa)
    }

    @Test
    fun lifetimeEstimator_isLogSpaceStableAndMonotonicWithTemp() {
        val matrix = IsoconversionalThermalEngine.sampleSingleStepPolymer()
        val analysis = IsoconversionalThermalEngine.computeAnalysis(matrix)

        val lowTemp = IsoconversionalThermalEngine.computeLifetime(
            matrix = matrix,
            analysis = analysis,
            method = IsoMethod.STARINK,
            alphaFail = 0.10,
            serviceTempC = 100.0
        )
        val midTemp = IsoconversionalThermalEngine.computeLifetime(
            matrix = matrix,
            analysis = analysis,
            method = IsoMethod.STARINK,
            alphaFail = 0.10,
            serviceTempC = 200.0
        )
        val highTemp = IsoconversionalThermalEngine.computeLifetime(
            matrix = matrix,
            analysis = analysis,
            method = IsoMethod.STARINK,
            alphaFail = 0.10,
            serviceTempC = 300.0
        )

        assertNotNull(lowTemp)
        assertNotNull(midTemp)
        assertNotNull(highTemp)
        assertTrue(lowTemp!!.formattedDuration.isNotBlank())
        assertTrue(midTemp!!.minutesToFail!! > highTemp!!.minutesToFail!!)
        assertTrue(lowTemp.formattedDuration.contains("years"))
    }

    @Test
    fun csvMatrixParser_parsesHeaderAndSlices() {
        val csv = """
            alpha,5,10,15,20
            0.1,330.2,342.0,349.1,354.5
            0.5,367.0,379.0,386.8,392.4
            0.9,405.5,419.0,426.3,432.0
        """.trimIndent()

        val parsed = IsoconversionalThermalEngine.parseIsoMatrixCsv(csv, TgaTempUnit.CELSIUS)
        assertNotNull(parsed)
        assertEquals(4, parsed!!.rows.size)
        assertEquals(listOf(0.1, 0.5, 0.9), parsed.alphas)
        assertEquals(5.0, parsed.rows[0].betaCPerMin, 1e-6)
        assertEquals(330.2 + 273.15, parsed.rows[0].tempsAtAlphaK[0.1]!!, 1e-4)
        assertEquals(392.4 + 273.15, parsed.rows[3].tempsAtAlphaK[0.5]!!, 1e-4)
    }

    @Test
    fun shareReport_generatesContentForAllThreeTabs() {
        val matrix = IsoconversionalThermalEngine.sampleSingleStepPolymer()
        val analysis = IsoconversionalThermalEngine.computeAnalysis(matrix)
        val lifetime = IsoconversionalThermalEngine.computeLifetime(
            matrix, analysis, IsoMethod.STARINK, 0.10, 120.0
        )

        val kissingerReport = IsoconversionalThermalEngine.buildThermalShareReport(
            KissingerUiState(activeTab = ThermalKineticsTab.KISSINGER)
        )
        val tgaReport = IsoconversionalThermalEngine.buildThermalShareReport(
            KissingerUiState(activeTab = ThermalKineticsTab.TGA_DIGITIZER)
        )
        val ofwReport = IsoconversionalThermalEngine.buildThermalShareReport(
            KissingerUiState(
                activeTab = ThermalKineticsTab.OFW_KAS,
                extractedIsoMatrix = matrix,
                isoAnalysis = analysis,
                isoLifetimeResult = lifetime
            )
        )

        assertTrue(kissingerReport.contains("Kissinger"))
        assertTrue(tgaReport.contains("TGA Digitizer"))
        assertTrue(ofwReport.contains("Starink"))
        assertTrue(ofwReport.contains("CSV Table"))
        assertTrue(ofwReport.contains("alpha,Starink_Ea_kJ_mol"))
    }
}
