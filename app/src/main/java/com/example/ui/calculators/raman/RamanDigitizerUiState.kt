package com.example.ui.calculators.raman

import com.example.data.ir.CalibrationPinType
import com.example.data.ir.FtIrPeak
import com.example.data.ir.IrMarker
import com.example.data.raman.RamanCalHandle2D
import com.example.data.raman.RamanCalibration2D
import com.example.data.raman.RamanPeakSortMode

/**
 * Interaction mode separating free 2D calibration crosshair placement from peak pin dropping/dragging.
 */
enum class RamanCanvasMode(val label: String) {
    CALIBRATE("Calibrate Axis"),
    PEAKS("Add / Move Peaks")
}

/**
 * Matched Raman Peak linking a digitizer pin to matched Raman assignments from the database.
 */
data class RamanPeakMatch(
    val marker: IrMarker,
    val matchedPeaks: List<RamanPeak>,
    val intensity: Float = 0f,
    val relIntensity: Float = 0f
)

/**
 * UI State for the Raman Spectrum Digitizer & Peak Analyzer.
 */
data class RamanDigitizerUiState(
    val markers: List<IrMarker> = emptyList(),
    val peakMatches: List<RamanPeakMatch> = emptyList(),
    val selectedMarkerId: String? = null,
    val selectedPeakId: String? = null,
    val selectedCalibrationPin: CalibrationPinType? = null,
    val selectedCalHandle2D: RamanCalHandle2D? = null,
    val calibration2D: RamanCalibration2D = RamanCalibration2D(),
    val markerNormY: Map<String, Float> = emptyMap(),
    val pinIntensities: Map<String, Float> = emptyMap(),
    val pinRelIntensities: Map<String, Float> = emptyMap(),
    val peakSortMode: RamanPeakSortMode = RamanPeakSortMode.SHIFT_ASC,
    val hasUnanalyzedChanges: Boolean = false,
    val isAnalyzing: Boolean = false,
    val toleranceCm: Float = 25f
) {
    val peaks: List<FtIrPeak>
        get() = markers.map { FtIrPeak(id = it.id, wavenumber = it.wavenumber, transmission = it.transmission) }
}
