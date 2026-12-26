package com.example.ui.calculators.ir.digitizer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.ir.IrMarker

/**
 * Fine-Tuning Nudge Controller (Micro-Adjuster Bar).
 *
 * Placed directly below the spectrum canvas (above the "Analyze Spectrum" button).
 * Delegates to [PeakFineTuningBar] for consistent proportional typography and 48dp touch targets.
 */
@Composable
fun IrPeakMicroAdjusterBar(
    selectedMarker: IrMarker?,
    onNudgeWavenumber: (markerId: String, deltaCm: Float) -> Unit,
    onDeleteMarker: (markerId: String) -> Unit,
    modifier: Modifier = Modifier,
    onClose: () -> Unit = {}
) {
    PeakFineTuningBar(
        selectedMarker = selectedMarker,
        onNudge = { delta ->
            selectedMarker?.let { onNudgeWavenumber(it.id, delta.toFloat()) }
        },
        onDelete = {
            selectedMarker?.let { onDeleteMarker(it.id) }
        },
        onClose = onClose,
        modifier = modifier
    )
}
