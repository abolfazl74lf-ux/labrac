package com.example

import com.example.ui.calculators.physical.colligative.CUSTOM_SOLVENT_INDEX
import com.example.ui.calculators.physical.colligative.ColligativeEngine
import com.example.ui.calculators.physical.colligative.ColligativePressureUnit
import com.example.ui.calculators.physical.colligative.ColligativePropertiesViewModel
import com.example.ui.calculators.physical.colligative.ColligativeTempUnit
import com.example.ui.calculators.physical.colligative.OsmoticMode
import com.example.ui.calculators.physical.colligative.R_GAS_L_ATM_PER_MOL_K
import com.example.ui.calculators.physical.colligative.SoluteType
import com.example.ui.calculators.physical.colligative.TonicityStatus
import com.example.ui.calculators.physical.colligative.VAPOR_PRESSURE_PRESETS_25C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColligativePropertiesEngineTest {

    @Test
    fun osmoticPressure_tonicityAndUnitConversion() {
        val vm = ColligativePropertiesViewModel()
        // Default: 0.154 M NaCl (i = 2.0) -> 308 mOsm/L (Isotonic)
        val s0 = vm.uiState.value
        assertEquals(TonicityStatus.ISOTONIC, s0.tonicityStatus)
        assertNotNull(s0.osmoticPiAtm)

        // Switch °C -> K: 37.0 °C -> 310.15 K keeps Π identical
        val piBefore = s0.osmoticPiAtm!!
        vm.setOsmoticTempUnit(ColligativeTempUnit.KELVIN)
        assertEquals(310.15, vm.uiState.value.osmoticTempText.toDouble(), 0.05)
        assertEquals(piBefore, vm.uiState.value.osmoticPiAtm!!, 1e-3)

        // Hypotonic check
        vm.onMolarityChanged("0.05")
        assertEquals(TonicityStatus.HYPOTONIC, vm.uiState.value.tonicityStatus)

        // Hypertonic check
        vm.onMolarityChanged("0.50")
        assertEquals(TonicityStatus.HYPERTONIC, vm.uiState.value.tonicityStatus)
    }

    @Test
    fun polymerOsmometry_determinesMolarMassAccurately() {
        val vm = ColligativePropertiesViewModel()
        vm.setOsmoticMode(OsmoticMode.DETERMINE_MW)
        vm.setSoluteType(SoluteType.NON_ELECTROLYTE)
        vm.onOsmoticMassConcChanged("10.0") // g/L
        vm.onOsmoticTempChanged("25.0") // 298.15 K
        vm.setOsmoticPiUnit(ColligativePressureUnit.ATM)
        vm.onOsmoticMeasuredPiChanged("0.024465")

        val expectedMw = (1.0 * 10.0 * R_GAS_L_ATM_PER_MOL_K * 298.15) / 0.024465
        assertEquals(expectedMw, vm.uiState.value.osmoticSolvedMw!!, 0.5)
    }

    @Test
    fun freezingBoiling_customSolventAndElectrolyteMw() {
        val vm = ColligativePropertiesViewModel()
        vm.setSelectedSolventIndex(CUSTOM_SOLVENT_INDEX)
        vm.onCustomSolventKfChanged("4.0")
        vm.onCustomSolventTfChanged("10.0")
        vm.onCustomSolventKbChanged("2.0")
        vm.onCustomSolventTbChanged("80.0")
        vm.onFbMolalityChanged("0.5")
        vm.onFbCustomIFactorChanged("2.0")

        val s = vm.uiState.value
        assertEquals(4.0, s.deltaTf!!, 1e-6)
        assertEquals(6.0, s.newTf!!, 1e-6)
        assertEquals(2.0, s.deltaTb!!, 1e-6)
        assertEquals(82.0, s.newTb!!, 1e-6)

        // Determine Mw with electrolyte i = 2.0
        vm.setMwSolveMode(true)
        vm.setIsFreezingForMw(true)
        vm.onSoluteMassGramsChanged("5.0")
        vm.onSolventMassGramsChanged("100.0")
        vm.onMeasuredDeltaTChanged("1.0")
        vm.onMwIFactorChanged("2.0")
        // Mw = (i * Kf * mSolute) / (dT * mSolventKg) = (2 * 4 * 5) / (1 * 0.1) = 400
        assertEquals(400.0, vm.uiState.value.solvedMw!!, 1e-5)
    }

    @Test
    fun raoultNonVolatile_fixesZeroPointZeroFiveFormattingBug() {
        val res = ColligativeEngine.computeNonVolatileRaoult(
            p0 = 23.76,
            xSolute = 0.05,
            unit = ColligativePressureUnit.MMHG
        )!!
        assertEquals(1.188, res.deltaP, 1e-6)
        assertEquals(22.572, res.pSolution, 1e-6)
        assertTrue(
            "Expected exact 0.0500 × 23.76 = 1.188, got:\n${res.stepByStepMath}",
            res.stepByStepMath.contains("0.0500 × 23.76 = 1.188")
        )
    }

    @Test
    fun raoultBinaryPhaseDiagram_dewAndBubbleCurvesAgreeAtTieLine() {
        val pA0 = 151.0 // hexane
        val pB0 = 28.4  // toluene
        val bin = ColligativeEngine.computeBinaryRaoult(
            pA0 = pA0,
            pB0 = pB0,
            xA = 0.4,
            unit = ColligativePressureUnit.MMHG
        )!!
        assertTrue(bin.yA > bin.xA) // vapor enriched in more volatile hexane
        val pFromDew = ColligativeEngine.dewPointPressure(pA0, pB0, bin.yA)
        assertEquals(bin.pTotal, pFromDew, 1e-6)
    }

    @Test
    fun pressureUnitConversionAndPresets_roundTripCleanly() {
        val kpa = ColligativePressureUnit.KPA.fromMmHg(760.0)
        assertEquals(101.325, kpa, 1e-4)
        assertEquals(760.0, ColligativePressureUnit.KPA.toMmHg(kpa), 1e-4)
        assertTrue(VAPOR_PRESSURE_PRESETS_25C.any { it.name == "Acetone" && it.p0MmHg25C == 231.0 })
    }

    @Test
    fun shareReport_matchesActiveTab() {
        val vm = ColligativePropertiesViewModel()
        val (subj0, body0) = ColligativeEngine.buildShareReport(vm.uiState.value)
        assertTrue(subj0.contains("Osmotic"))
        assertTrue(body0.contains("Tonicity:"))

        vm.setSelectedTab(1)
        val (subj1, body1) = ColligativeEngine.buildShareReport(vm.uiState.value)
        assertTrue(subj1.contains("Freezing"))
        assertTrue(body1.contains("ΔTf"))

        vm.setSelectedTab(2)
        val (subj2, body2) = ColligativeEngine.buildShareReport(vm.uiState.value)
        assertTrue(subj2.contains("Raoult"))
        assertTrue(body2.contains("mmHg"))
    }
}
