package com.example.ui.calculators.raman.digitizer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ir.CalibrationPinType
import com.example.data.ir.FtIrPeak
import com.example.data.ir.IrCalibrationAxis
import com.example.data.raman.RamanCalHandle2D
import com.example.data.raman.RamanCalibration2D
import com.example.data.raman.RamanCalibration2DEngine
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Compact proportional-typography fine-tuning bar for selected Raman peaks.
 * Formats shifts cleanly without thousands commas (e.g., `1002 cm⁻¹ · 98%`) using tabular numerals.
 */
@Composable
fun RamanPeakFineTuningBar(
    selectedPeak: FtIrPeak?,
    relIntensityPct: Float? = null,
    onNudge: (delta: Int) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = selectedPeak != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        if (selectedPeak != null) {
            val pctDisplay = (relIntensityPct ?: selectedPeak.transmission).roundToInt().coerceIn(0, 100)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("raman_peak_fine_tuning_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(Color(0xFFFFB300), CircleShape)
                        )
                        Text(
                            text = "${selectedPeak.wavenumber.roundToInt()} cm⁻¹ · $pctDisplay%",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.testTag("raman_peak_value_display")
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        RamanNudgeStepButton(delta = -10, onNudge = onNudge)
                        RamanNudgeStepButton(delta = -1, onNudge = onNudge)
                        RamanNudgeStepButton(delta = 1, onNudge = onNudge)
                        RamanNudgeStepButton(delta = 10, onNudge = onNudge)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("raman_delete_peak_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Selected Peak",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("raman_close_fine_tuning_bar_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Deselect Peak",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact proportional-typography micro-adjuster bar for active 2D Raman calibration crosshairs
 * (`Origin`, `X-Max`, `Y-Max`, and optional `Split`).
 */
@Composable
fun RamanCalibrationFineTuningBar(
    selectedPin: CalibrationPinType?,
    calibration: IrCalibrationAxis,
    onNudge: (delta: Int) -> Unit,
    onDeleteSplitPin: () -> Unit = {},
    onEditWavenumber: (() -> Unit)? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    selectedHandle2D: RamanCalHandle2D? = null,
    calibration2D: RamanCalibration2D = RamanCalibration2D(),
    onNudge2D: ((deltaX: Int, deltaY: Int) -> Unit)? = null,
    onEditYMax: (() -> Unit)? = null
) {
    val activeHandle = selectedHandle2D ?: when (selectedPin) {
        CalibrationPinType.START -> RamanCalHandle2D.ORIGIN
        CalibrationPinType.END -> RamanCalHandle2D.X_MAX
        CalibrationPinType.MID -> RamanCalHandle2D.SPLIT
        null -> null
    }
    AnimatedVisibility(
        visible = activeHandle != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        if (activeHandle != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("raman_calibration_fine_tuning_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val dotColor = when (activeHandle) {
                        RamanCalHandle2D.SPLIT -> Color(0xFF9C27B0)
                        RamanCalHandle2D.Y_MAX -> Color(0xFF00897B)
                        else -> Color(0xFFFF9800)
                    }
                    val (pinName, posText) = when (activeHandle) {
                        RamanCalHandle2D.ORIGIN ->
                            "Origin ${calibration.startAnchor.wavenumber.roundToInt()} cm⁻¹" to
                                String.format(Locale.US, "x:%.3f y:%.3f", calibration.startAnchor.normalizedX, calibration.resolvedStartY())
                        RamanCalHandle2D.X_MAX ->
                            "X-Max ${calibration.endAnchor.wavenumber.roundToInt()} cm⁻¹" to
                                String.format(Locale.US, "x:%.3f y:%.3f", calibration.endAnchor.normalizedX, calibration.resolvedEndY())
                        RamanCalHandle2D.Y_MAX ->
                            "Y-Max I=${RamanCalibration2DEngine.formatIntensityValue(calibration2D.iMax, calibration2D.isCustomCountsScale)}" to
                                String.format(Locale.US, "x:%.3f y:%.3f", calibration2D.yMaxAnchorX, calibration2D.yMaxAnchorY)
                        RamanCalHandle2D.SPLIT ->
                            "Split ${calibration.midAnchor?.wavenumber?.roundToInt() ?: 1800} cm⁻¹" to
                                String.format(Locale.US, "x:%.3f y:%.3f", calibration.midAnchor?.normalizedX ?: 0.5f, calibration.resolvedMidY())
                    }
                    val editAction = if (activeHandle == RamanCalHandle2D.Y_MAX) onEditYMax else onEditWavenumber

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = (if (editAction != null) {
                            Modifier.clickable(onClick = editAction)
                        } else {
                            Modifier
                        }).padding(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(dotColor, CircleShape)
                        )
                        Column(verticalArrangement = Arrangement.Center) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = pinName,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.testTag("raman_calibration_value_display")
                                )
                                if (editAction != null) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit Anchor Value",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                            Text(
                                text = posText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 6.dp)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        if (activeHandle == RamanCalHandle2D.Y_MAX && onNudge2D != null) {
                            RamanNudgeStepButton(delta = -10, labelOverride = "↓10", onNudge = { onNudge2D(0, 10) })
                            RamanNudgeStepButton(delta = -1, labelOverride = "↓1", onNudge = { onNudge2D(0, 1) })
                            RamanNudgeStepButton(delta = 1, labelOverride = "↑1", onNudge = { onNudge2D(0, -1) })
                            RamanNudgeStepButton(delta = 10, labelOverride = "↑10", onNudge = { onNudge2D(0, -10) })
                        } else {
                            RamanNudgeStepButton(delta = -10, onNudge = onNudge)
                            RamanNudgeStepButton(delta = -1, onNudge = onNudge)
                            RamanNudgeStepButton(delta = 1, onNudge = onNudge)
                            RamanNudgeStepButton(delta = 10, onNudge = onNudge)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (activeHandle == RamanCalHandle2D.SPLIT) {
                            IconButton(
                                onClick = onDeleteSplitPin,
                                modifier = Modifier.testTag("raman_delete_split_pin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Remove Split Pin",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("raman_close_calibration_bar_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Deselect Calibration Pin",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RamanNudgeStepButton(
    delta: Int,
    labelOverride: String? = null,
    onNudge: (delta: Int) -> Unit
) {
    val label = labelOverride ?: if (delta > 0) "+$delta" else "$delta"
    Surface(
        onClick = { onNudge(delta) },
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .heightIn(min = 34.dp)
            .testTag("raman_nudge_button_$label")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
