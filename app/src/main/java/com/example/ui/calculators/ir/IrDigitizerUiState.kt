package com.example.ui.calculators.ir

import com.example.data.ir.CalibrationPinType
import com.example.data.ir.FtIrPeak
import com.example.data.ir.IrCalibration2D
import com.example.data.ir.IrControlNode
import com.example.data.ir.IrMarker
import com.example.data.ir.IrPeakMatch
import com.example.data.ir.NormalizedPoint

/**
 * 4-mode interaction separating 2D axis calibration, freehand curve tracing,
 * spline node adjustment, and 2D peak pin placement (matching UV-Vis Analyzer).
 */
enum class IrCanvasMode(val label: String) {
    CALIBRATE("Calibrate"),
    TRACE("Trace"),
    ADJUST("Adjust"),
    PEAKS("Peaks")
}

/**
 * 2D calibration anchor handle types (3-point affine frame plus optional legacy split pin).
 */
enum class IrCalHandle2D {
    ORIGIN, // (Left cm⁻¹, Y Min)
    X_MAX,  // (Right cm⁻¹, Y Min)
    Y_MAX,  // (Left cm⁻¹, Y Max)
    MID     // Optional legacy piecewise split pin
}

/**
 * UI State for the IR Spectrum Digitizer & Peak Analyzer.
 *
 * Decouples real-time touch marker & curve manipulation from functional group database matching.
 */
data class IrDigitizerUiState(
    val markers: List<IrMarker> = emptyList(),
    val peakMatches: List<IrPeakMatch> = emptyList(),
    val selectedMarkerId: String? = null,
    val selectedPeakId: String? = null,
    val selectedCalibrationPin: CalibrationPinType? = null,
    val hasUnanalyzedChanges: Boolean = false,
    val isAnalyzing: Boolean = false,
    val toleranceCm: Float = 25f,
    val controlNodes: List<IrControlNode> = emptyList(),
    val activeTraceStroke: List<NormalizedPoint> = emptyList(),
    val selectedNodeId: String? = null,
    val calibration2D: IrCalibration2D = IrCalibration2D()
) {
    /**
     * Convenience list of typed [FtIrPeak] extracted from the digitizer markers.
     */
    val peaks: List<FtIrPeak>
        get() = markers.map { FtIrPeak(id = it.id, wavenumber = it.wavenumber, transmission = it.transmission) }
}
