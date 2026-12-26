package com.example.ui.calculators.uvvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UvVisProjectStorageTest {

    @Test
    fun `encode and decode round-trips complete workspace snapshot`() {
        val calibration = UvVisCalibration2D(
            origin = UvVisNormalizedPoint(0.12f, 0.86f),
            xMax = UvVisNormalizedPoint(0.91f, 0.86f),
            yMax = UvVisNormalizedPoint(0.12f, 0.14f),
            lambdaMinNm = 250.0,
            lambdaMaxNm = 750.0,
            yMin = 5.0,
            yMaxVal = 95.0
        )
        val nodes = listOf(
            UvVisControlNode(id = "n1", point = UvVisNormalizedPoint(0.20f, 0.70f)),
            UvVisControlNode(id = "n2", point = UvVisNormalizedPoint(0.40f, 0.65f)),
            UvVisControlNode(id = "n3", point = UvVisNormalizedPoint(0.60f, 0.35f)),
            UvVisControlNode(id = "n4", point = UvVisNormalizedPoint(0.80f, 0.25f))
        )
        val state = UvVisUiState(
            activeTab = UvVisTab.TAUC_PLOT,
            activeMode = UvVisMode.ADJUST,
            yAxisQuantity = YAxisQuantity.REFLECTANCE,
            spectrumBitmap = null,
            isSampleLoaded = false,
            savedImagePath = "/data/user/0/com.example/files/uvvis_active_project_image.png",
            isZoomPanLocked = true,
            selectedCorner = CalibrationCorner.X_MAX,
            calibration = calibration,
            controlNodes = nodes,
            selectedNodeId = "n3",
            transitionType = TaucTransitionType.INDIRECT_ALLOWED,
            fitWindowLowEv = 2.95f,
            fitWindowHighEv = 3.45f,
            hasAutoFitRunForCurrentCurve = true,
            isZoomToEdgeEnabled = true,
            statusHint = "Custom status"
        )

        val encoded = UvVisProjectStorage.encode(UvVisProjectStorage.snapshotFromState(state))
        val decoded = UvVisProjectStorage.decode(encoded)
        assertNotNull(decoded)

        val restored = UvVisProjectStorage.applyToState(
            snapshot = decoded!!,
            restoredBitmap = null,
            resolvedImagePath = decoded.savedImagePath
        )

        assertEquals(UvVisTab.TAUC_PLOT, restored.activeTab)
        assertEquals(UvVisMode.ADJUST, restored.activeMode)
        assertEquals(YAxisQuantity.REFLECTANCE, restored.yAxisQuantity)
        assertEquals("/data/user/0/com.example/files/uvvis_active_project_image.png", restored.savedImagePath)
        assertTrue(restored.isZoomPanLocked)
        assertEquals(CalibrationCorner.X_MAX, restored.selectedCorner)
        assertEquals(250.0, restored.calibration.lambdaMinNm, 1e-6)
        assertEquals(750.0, restored.calibration.lambdaMaxNm, 1e-6)
        assertEquals(5.0, restored.calibration.yMin, 1e-6)
        assertEquals(95.0, restored.calibration.yMaxVal, 1e-6)
        assertEquals(4, restored.controlNodes.size)
        assertEquals("n3", restored.selectedNodeId)
        assertEquals(TaucTransitionType.INDIRECT_ALLOWED, restored.transitionType)
        assertEquals(2.95f, restored.fitWindowLowEv!!, 1e-4f)
        assertEquals(3.45f, restored.fitWindowHighEv!!, 1e-4f)
        assertTrue(restored.hasAutoFitRunForCurrentCurve)
        assertTrue(restored.isZoomToEdgeEnabled)
        assertEquals("Custom status", restored.statusHint)
    }

    @Test
    fun `sample image snapshot clears savedImagePath`() {
        val state = UvVisUiState(
            isSampleLoaded = true,
            savedImagePath = "/should/be/dropped.png"
        )
        val snapshot = UvVisProjectStorage.snapshotFromState(state)
        assertTrue(snapshot.isSampleLoaded)
        assertNull(snapshot.savedImagePath)
    }

    @Test
    fun `decode returns null for blank or corrupt JSON`() {
        assertNull(UvVisProjectStorage.decode(null))
        assertNull(UvVisProjectStorage.decode(""))
        assertNull(UvVisProjectStorage.decode("{not-valid-json"))
    }

    @Test
    fun `applyToState falls back safely on unknown enums and invalid selectedNodeId`() {
        val snapshot = UvVisProjectSnapshot(
            activeTab = "UNKNOWN_TAB",
            activeMode = "UNKNOWN_MODE",
            yAxisQuantity = "UNKNOWN_QTY",
            selectedCorner = "UNKNOWN_CORNER",
            transitionType = "UNKNOWN_TRANSITION",
            isSampleLoaded = true,
            controlNodes = listOf(
                UvVisControlNode(id = "b", point = UvVisNormalizedPoint(1.5f, -0.2f)),
                UvVisControlNode(id = "a", point = UvVisNormalizedPoint(0.2f, 0.5f)),
                UvVisControlNode(id = "bad", point = UvVisNormalizedPoint(Float.NaN, 0.4f))
            ),
            selectedNodeId = "missing_node",
            fitWindowLowEv = 3.6f,
            fitWindowHighEv = 2.8f,
            hasAutoFitRunForCurrentCurve = true
        )

        val state = UvVisProjectStorage.applyToState(snapshot, restoredBitmap = null)
        assertEquals(UvVisTab.DIGITIZER, state.activeTab)
        assertEquals(UvVisMode.CALIBRATE, state.activeMode)
        assertEquals(YAxisQuantity.ABSORBANCE, state.yAxisQuantity)
        assertNull(state.selectedCorner)
        assertEquals(TaucTransitionType.DIRECT_ALLOWED, state.transitionType)
        assertFalse(state.isSampleLoaded) // no bitmap restored
        assertEquals(2, state.controlNodes.size)
        assertEquals("a", state.controlNodes.first().id)
        assertEquals(1.0f, state.controlNodes.last().point.u, 1e-6f)
        assertEquals(0.0f, state.controlNodes.last().point.v, 1e-6f)
        assertNull(state.selectedNodeId)
        assertEquals(2.8f, state.fitWindowLowEv!!, 1e-4f)
        assertEquals(3.6f, state.fitWindowHighEv!!, 1e-4f)
        assertTrue(state.hasAutoFitRunForCurrentCurve)
    }

    @Test
    fun `viewModel closeProject resets state and bumps resetViewportNonce`() {
        val vm = UvVisBandGapViewModel()
        vm.selectYAxisQuantity(YAxisQuantity.TRANSMITTANCE)
        vm.selectTransitionType(TaucTransitionType.INDIRECT_ALLOWED)
        vm.setZoomToEdgeEnabled(true)
        vm.selectTab(UvVisTab.TAUC_PLOT)
        vm.updateFitWindow(2.5f, 3.2f)
        val initialNonce = vm.uiState.value.resetViewportNonce

        vm.closeProject()

        val after = vm.uiState.value
        assertEquals(UvVisTab.DIGITIZER, after.activeTab)
        assertEquals(UvVisMode.CALIBRATE, after.activeMode)
        assertEquals(YAxisQuantity.ABSORBANCE, after.yAxisQuantity)
        assertEquals(TaucTransitionType.DIRECT_ALLOWED, after.transitionType)
        assertNull(after.spectrumBitmap)
        assertFalse(after.isSampleLoaded)
        assertNull(after.savedImagePath)
        assertTrue(after.controlNodes.isEmpty())
        assertNull(after.fitWindowLowEv)
        assertNull(after.fitWindowHighEv)
        assertFalse(after.hasAutoFitRunForCurrentCurve)
        assertFalse(after.isZoomToEdgeEnabled)
        assertEquals(initialNonce + 1, after.resetViewportNonce)
    }
}
