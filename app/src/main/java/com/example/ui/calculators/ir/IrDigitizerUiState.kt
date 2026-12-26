package com.example.ui.calculators.ir

import com.example.data.ir.CalibrationPinType
import com.example.data.ir.FtIrPeak
import com.example.data.ir.IrMarker
import com.example.data.ir.IrPeakMatch

/**
 * Interaction mode separating free 2D calibration crosshair placement from peak pin dropping/dragging.
 */
enum class IrCanvasMode(val label: String) {
    CALIBRATE("Calibrate Axis"),
    PEAKS("Add / Move Peaks")
}

/**
 * UI State for the IR Spectrum Digitizer & Peak Analyzer.
 *
 * Decouples real-time touch marker manipulation from functional group database matching.
 * Maintains both peak/marker collections and selection states.
 */
data class IrDigitizerUiState(
    val markers: List<IrMarker> = emptyList(),
    val peakMatches: List<IrPeakMatch> = emptyList(),
    val selectedMarkerId: String? = null,
    val selectedPeakId: String? = null,
    val selectedCalibrationPin: CalibrationPinType? = null,
    val hasUnanalyzedChanges: Boolean = false,
    val isAnalyzing: Boolean = false,
    val toleranceCm: Float = 25f
) {
    /**
     * Convenience list of typed [FtIrPeak] extracted from the digitizer markers.
     */
    val peaks: List<FtIrPeak>
        get() = markers.map { FtIrPeak(id = it.id, wavenumber = it.wavenumber, transmission = it.transmission) }
}
