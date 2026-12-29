package com.example.ui.calculators.labtape

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.example.ui.calculators.molarity.MassUnit
import com.example.ui.calculators.molarity.MolUnit
import com.example.ui.calculators.molarity.MolarityField
import com.example.ui.calculators.molarity.MolarityViewModel
import com.example.ui.calculators.molarity.VolUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SmartLabTapeBugFixesTest {

    @Test
    fun testTapeUnitConverter_molarityRoundTripDoesNotStack() {
        val base = "2 / (552 * 5)"
        val toMm = TapeUnitConverter.convertExpression(base, "M", "mM")
        assertEquals("(2 / (552 * 5)) * 1000", toMm)

        val toUm = TapeUnitConverter.convertExpression(toMm, "mM", "µM")
        assertEquals("(2 / (552 * 5)) * 1e6", toUm)

        val toNm = TapeUnitConverter.convertExpression(toUm, "µM", "nM")
        assertEquals("(2 / (552 * 5)) * 1e9", toNm)

        val backToM = TapeUnitConverter.convertExpression(toNm, "nM", "M")
        assertEquals(base, backToM)
    }

    @Test
    fun testTapeUnitConverter_simpleAtomRoundTripDoesNotStack() {
        val toMm = TapeUnitConverter.convertExpression("5", "M", "mM")
        assertEquals("5 * 1000", toMm)

        val toUm = TapeUnitConverter.convertExpression(toMm, "mM", "µM")
        assertEquals("5 * 1e6", toUm)

        val backToM = TapeUnitConverter.convertExpression(toUm, "µM", "M")
        assertEquals("5", backToM)
    }

    @Test
    fun testTapeUnitConverter_timeMassVolumeConversions() {
        assertEquals(60.0, TapeUnitConverter.convertValue(1.0, "h", "min") ?: 0.0, 1e-9)
        assertEquals(3600.0, TapeUnitConverter.convertValue(1.0, "h", "s") ?: 0.0, 1e-9)
        assertEquals(1000.0, TapeUnitConverter.convertValue(1.0, "g", "mg") ?: 0.0, 1e-9)
        assertEquals(1_000_000.0, TapeUnitConverter.convertValue(1.0, "g", "µg") ?: 0.0, 1e-6)
        assertEquals(1000.0, TapeUnitConverter.convertValue(1.0, "L", "mL") ?: 0.0, 1e-9)
        assertEquals(1.0, TapeUnitConverter.convertValue(1.0, "mL", "cm³") ?: 0.0, 1e-9)
        assertFalse(TapeUnitConverter.areUnitsCompatible("M", "mL"))
    }

    @Test
    fun testCleanImportedStepTitle_stripsPrefixesAndHardcodedUnitSuffixes() {
        assertEquals("Molarity", TapeUnitConverter.cleanImportedStepTitle("R1 | Molarity (M)"))
        assertEquals("Molarity", TapeUnitConverter.cleanImportedStepTitle("Molarity (mM)"))
        assertEquals("Dilution C₁", TapeUnitConverter.cleanImportedStepTitle("R2 | Dilution C₁ (mL)"))
        assertEquals("Gas Molar Mass", TapeUnitConverter.cleanImportedStepTitle("Gas Molar Mass (g/mol)"))
        assertEquals("Species Conc (Solid)", TapeUnitConverter.cleanImportedStepTitle("Species Conc (Solid)"))
    }

    @Test
    fun testUnitCategories_containsNanomolarPicomolarAndTimeCategory() {
        val concUnits = SmartTapeViewModel.UNIT_CATEGORIES
            .firstOrNull { it.first == "Concentration & Solution" }
            ?.second.orEmpty()
        assertTrue(concUnits.contains("nM"))
        assertTrue(concUnits.contains("pM"))
        val uMIdx = concUnits.indexOf("µM")
        assertEquals("nM", concUnits[uMIdx + 1])
        assertEquals("pM", concUnits[uMIdx + 2])

        val timeCat = SmartTapeViewModel.UNIT_CATEGORIES.firstOrNull { it.first == "Time" }
        assertEquals(listOf("s", "min", "h"), timeCat?.second)

        val tempPressure = SmartTapeViewModel.UNIT_CATEGORIES
            .firstOrNull { it.first == "Temperature & Pressure" }
            ?.second.orEmpty()
        assertFalse(tempPressure.contains("s"))
        assertFalse(tempPressure.contains("min"))
        assertFalse(tempPressure.contains("h"))
    }

    @Test
    fun testMolarityViewModel_getTapeImportResultPreservesPrecisionAndUnits() = runBlocking {
        val vm = MolarityViewModel()
        vm.updateField(MolarityField.MASS, "2")
        vm.updateField(MolarityField.MW, "552")
        vm.updateField(MolarityField.VOLUME, "5")

        // Exact base value: 2 / (552 * 5) = 0.0007246376811594203 M
        val expectedM = 2.0 / (552.0 * 5.0)
        val stateM = vm.uiState.first { it.molarity.isCalculated }
        val resultM = vm.getTapeImportResult(stateM)!!
        assertEquals("M", resultM.unit)
        assertEquals(expectedM, resultM.value ?: 0.0, 1e-12)
        assertEquals("2 / (552 * 5)", resultM.expression)

        // Switch target unit to mM
        vm.updateInput { it.copy(molarityUnit = MolUnit.mM) }
        val stateMm = vm.uiState.first { it.molarityUnit == MolUnit.mM }
        val resultMm = vm.getTapeImportResult(stateMm)!!
        assertEquals("mM", resultMm.unit)
        assertEquals(expectedM * 1e3, resultMm.value ?: 0.0, 1e-9)
        assertEquals("(2 / (552 * 5)) * 1000", resultMm.expression)

        // Switch to 1 g / (552 * 1 L) in nM
        vm.updateField(MolarityField.MASS, "1")
        vm.updateField(MolarityField.VOLUME, "1")
        vm.updateInput { it.copy(molarityUnit = MolUnit.nM) }
        val stateNm = vm.uiState.first {
            it.molarityUnit == MolUnit.nM && it.mass.text == "1" && it.volume.text == "1"
        }
        val resultNm = vm.getTapeImportResult(stateNm)!!
        assertEquals("nM", resultNm.unit)
        assertEquals((1.0 / 552.0) * 1e9, resultNm.value ?: 0.0, 1e-3)
        assertTrue(resultNm.expression.endsWith("* 1e9"))

        // Solve for Mass in mg
        vm.clearAll()
        vm.updateInput { it.copy(molarityUnit = MolUnit.M, volUnit = VolUnit.L, massUnit = MassUnit.mg) }
        vm.updateField(MolarityField.MOLARITY, "0.01")
        vm.updateField(MolarityField.MW, "552")
        vm.updateField(MolarityField.VOLUME, "2")
        val stateMg = vm.uiState.first { it.mass.isCalculated && it.massUnit == MassUnit.mg }
        val resultMg = vm.getTapeImportResult(stateMg)!!
        assertEquals("mg", resultMg.unit)
        assertEquals(0.01 * 2.0 * 552.0 * 1000.0, resultMg.value ?: 0.0, 1e-6)
    }

    @Test
    fun testSmartTapeViewModel_applyUnitChangeScalesStepAndDependents() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SmartTapeViewModel(app, SavedStateHandle())
        vm.clearAll()

        val expectedM = 2.0 / (552.0 * 5.0)
        vm.addImportedStep("Molarity (M)", "2 / (552 * 5)", "M", expectedM)
        vm.appendToken("R1")
        vm.appendToken("*")
        vm.appendToken("2")
        vm.calculate()

        assertEquals(2, vm.uiState.value.steps.size)
        assertEquals("Molarity", vm.uiState.value.steps[0].title)
        assertEquals(expectedM, vm.uiState.value.steps[0].result ?: 0.0, 1e-12)
        assertEquals(expectedM * 2.0, vm.uiState.value.steps[1].result ?: 0.0, 1e-12)

        // Convert R1 from M to mM (convertValue = true)
        vm.openUnitPickerForStep(0)
        vm.applyUnitChange("mM", convertValue = true)

        assertEquals("mM", vm.uiState.value.steps[0].unit)
        assertEquals("(2 / (552 * 5)) * 1000", vm.uiState.value.steps[0].expression)
        assertEquals(expectedM * 1000.0, vm.uiState.value.steps[0].result ?: 0.0, 1e-9)
        assertEquals(expectedM * 2000.0, vm.uiState.value.steps[1].result ?: 0.0, 1e-9)

        // Convert back to M -> unwraps cleanly, no stacking
        vm.openUnitPickerForStep(0)
        vm.applyUnitChange("M", convertValue = true)
        assertEquals("2 / (552 * 5)", vm.uiState.value.steps[0].expression)
        assertEquals(expectedM, vm.uiState.value.steps[0].result ?: 0.0, 1e-12)
        assertEquals(expectedM * 2.0, vm.uiState.value.steps[1].result ?: 0.0, 1e-12)

        // Label-only switch (convertValue = false) leaves expression and value untouched
        vm.openUnitPickerForStep(0)
        vm.applyUnitChange("µM", convertValue = false)
        assertEquals("µM", vm.uiState.value.steps[0].unit)
        assertEquals("2 / (552 * 5)", vm.uiState.value.steps[0].expression)
        assertEquals(expectedM, vm.uiState.value.steps[0].result ?: 0.0, 1e-12)
    }

    @Test
    fun testSmartLabTapeCoordinator_tracksActiveUnsavedSession() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SmartTapeViewModel(app, SavedStateHandle())
        vm.clearAll()
        assertEquals(null, SmartLabTapeCoordinator.activeUnsavedSession.value)

        vm.addImportedStep("Buffer pH", "4.76 + 0.3", "pH", 5.06)
        val snapshot = SmartLabTapeCoordinator.activeUnsavedSession.value
        assertEquals(1, snapshot?.stepCount)
        assertEquals("Buffer pH", snapshot?.steps?.firstOrNull()?.title)

        vm.clearAll()
        assertEquals(null, SmartLabTapeCoordinator.activeUnsavedSession.value)
    }
}
