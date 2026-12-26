package com.example.ui.calculators.uvvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UvVisCalibrationTest {

    @Test
    fun normalizedToData_mapsCornersAndMidpointAccurately() {
        val cal = UvVisCalibration2D(
            origin = UvVisNormalizedPoint(0.1f, 0.8f),
            xMax = UvVisNormalizedPoint(0.9f, 0.8f),
            yMax = UvVisNormalizedPoint(0.1f, 0.1f),
            lambdaMinNm = 200.0,
            lambdaMaxNm = 800.0,
            yMin = 0.0,
            yMaxVal = 2.0
        )

        val originData = cal.normalizedToData(0.1f, 0.8f)!!
        assertEquals(200.0, originData.wavelengthNm, 1e-4)
        assertEquals(0.0, originData.yValue, 1e-4)

        val xMaxData = cal.normalizedToData(0.9f, 0.8f)!!
        assertEquals(800.0, xMaxData.wavelengthNm, 1e-4)
        assertEquals(0.0, xMaxData.yValue, 1e-4)

        val yMaxData = cal.normalizedToData(0.1f, 0.1f)!!
        assertEquals(200.0, yMaxData.wavelengthNm, 1e-4)
        assertEquals(2.0, yMaxData.yValue, 1e-4)

        val midData = cal.normalizedToData(0.5f, 0.45f)!!
        assertEquals(500.0, midData.wavelengthNm, 1e-3)
        assertEquals(1.0, midData.yValue, 1e-3)
    }

    @Test
    fun dataToNormalized_roundTripsWithTiltedAxes() {
        val cal = UvVisCalibration2D(
            origin = UvVisNormalizedPoint(0.12f, 0.84f),
            xMax = UvVisNormalizedPoint(0.92f, 0.80f),
            yMax = UvVisNormalizedPoint(0.10f, 0.10f),
            lambdaMinNm = 250.0,
            lambdaMaxNm = 750.0,
            yMin = 0.0,
            yMaxVal = 100.0
        )

        val norm = cal.dataToNormalized(wavelengthNm = 385.0, yValue = 62.5)!!
        val back = cal.normalizedToData(norm.u, norm.v)!!
        assertEquals(385.0, back.wavelengthNm, 1e-3)
        assertEquals(62.5, back.yValue, 1e-3)
    }

    @Test
    fun withMovedPin_keepsRectangleOrthogonalAndPreventsCollapse() {
        val initial = UvVisCalibration2D(
            origin = UvVisNormalizedPoint(0.2f, 0.8f),
            xMax = UvVisNormalizedPoint(0.9f, 0.8f),
            yMax = UvVisNormalizedPoint(0.2f, 0.1f)
        )

        // Move origin -> X-Max follows v, Y-Max follows u
        val movedOrigin = initial.withMovedPin(CalibrationCorner.ORIGIN, UvVisNormalizedPoint(0.3f, 0.7f))
        assertEquals(0.3f, movedOrigin.origin.u, 1e-5f)
        assertEquals(0.7f, movedOrigin.origin.v, 1e-5f)
        assertEquals(0.7f, movedOrigin.xMax.v, 1e-5f)
        assertEquals(0.3f, movedOrigin.yMax.u, 1e-5f)

        // Attempting to collapse X-Max past Origin gets clamped safely
        val collapsedX = initial.withMovedPin(CalibrationCorner.X_MAX, UvVisNormalizedPoint(0.05f, 0.2f))
        assertTrue(collapsedX.xMax.u >= initial.origin.u + 0.079f)
        assertEquals(initial.origin.v, collapsedX.xMax.v, 1e-5f)
    }

    @Test
    fun viewModel_validatesBoundsAndUpdatesQuantityDefaultsSmartly() {
        val vm = UvVisBandGapViewModel()

        // Invalid bounds rejected
        assertNotNull(vm.updateAxisBound(AxisBoundField.LAMBDA_MIN, "0"))
        assertNotNull(vm.updateAxisBound(AxisBoundField.LAMBDA_MIN, "900"))
        assertNotNull(vm.updateAxisBound(AxisBoundField.Y_MAX, "-1"))
        assertNotNull(vm.updateAxisBound(AxisBoundField.LAMBDA_MAX, "abc"))

        // Valid switching from Absorbance (0..2) -> Transmittance (0..100)
        vm.selectYAxisQuantity(YAxisQuantity.TRANSMITTANCE)
        assertEquals(0.0, vm.uiState.value.calibration.yMin, 1e-5)
        assertEquals(100.0, vm.uiState.value.calibration.yMaxVal, 1e-5)

        // Custom Y-Max should be preserved when switching to Reflectance
        assertNull(vm.updateAxisBound(AxisBoundField.Y_MAX, "85"))
        vm.selectYAxisQuantity(YAxisQuantity.REFLECTANCE)
        assertEquals(85.0, vm.uiState.value.calibration.yMaxVal, 1e-5)
    }
}
