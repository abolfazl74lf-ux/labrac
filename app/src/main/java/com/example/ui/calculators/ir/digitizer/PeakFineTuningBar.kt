package com.example.ui.calculators.ir.digitizer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ir.CalibrationPinType
import com.example.data.ir.FtIrPeak
import com.example.data.ir.IrCalibrationAxis
import com.example.data.ir.IrMarker
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Compact floating Micro-Adjuster Composable Bar for active FT-IR peak fine-tuning.
 * Displays all four symmetric nudge buttons (`-10`, `-1`, `+1`, `+10`) simultaneously alongside
 * the selected wavenumber readout, delete icon, and close icon with zero clipping.
 */
@Composable
fun PeakFineTuningBar(
    selectedPeak: FtIrPeak?,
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
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("peak_fine_tuning_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(Color(0xFFFFB300), CircleShape)
                        )
                        Text(
                            text = "${selectedPeak.wavenumber.roundToInt()} cm⁻¹",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.testTag("peak_value_display")
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        NudgeStepButton(delta = -10, onNudge = onNudge, modifier = Modifier.weight(1f))
                        NudgeStepButton(delta = -1, onNudge = onNudge, modifier = Modifier.weight(1f))
                        NudgeStepButton(delta = 1, onNudge = onNudge, modifier = Modifier.weight(1f))
                        NudgeStepButton(delta = 10, onNudge = onNudge, modifier = Modifier.weight(1f))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_peak_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Selected Peak",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("close_fine_tuning_bar_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Deselect Peak",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact floating Micro-Adjuster Composable Bar for active FT-IR Calibration Pin fine-tuning.
 * Uses a clean 2-row layout so the anchor label, position coordinates, and all four symmetric
 * `-10 / -1 / +1 / +10` nudge buttons are always fully visible with zero clipping.
 */
@Composable
fun CalibrationFineTuningBar(
    selectedPin: CalibrationPinType?,
    calibration: IrCalibrationAxis,
    onNudge: (delta: Int) -> Unit,
    onDeleteSplitPin: () -> Unit = {},
    onEditWavenumber: (() -> Unit)? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = selectedPin != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        if (selectedPin != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calibration_fine_tuning_bar")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val dotColor = if (selectedPin == CalibrationPinType.MID) {
                        Color(0xFF9C27B0)
                    } else {
                        Color(0xFFFF9800)
                    }

                    val (pinName, normX, normY) = when (selectedPin) {
                        CalibrationPinType.START -> Triple(
                            "Left ${calibration.startAnchor.wavenumber.roundToInt()} cm⁻¹",
                            calibration.startAnchor.normalizedX,
                            calibration.resolvedStartY()
                        )
                        CalibrationPinType.END -> Triple(
                            "Right ${calibration.endAnchor.wavenumber.roundToInt()} cm⁻¹",
                            calibration.endAnchor.normalizedX,
                            calibration.resolvedEndY()
                        )
                        CalibrationPinType.MID -> Triple(
                            "Split ${calibration.midAnchor?.wavenumber?.roundToInt() ?: 2000} cm⁻¹",
                            calibration.midAnchor?.normalizedX ?: 0.5f,
                            calibration.resolvedMidY()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .then(
                                    if (onEditWavenumber != null) {
                                        Modifier.clickable(onClick = onEditWavenumber)
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(dotColor, CircleShape)
                            )
                            Text(
                                text = pinName,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("calibration_value_display")
                            )
                            if (onEditWavenumber != null) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Wavenumber",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "(%.2f, %.2f)", normX, normY),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (selectedPin == CalibrationPinType.MID) {
                                IconButton(
                                    onClick = onDeleteSplitPin,
                                    modifier = Modifier.testTag("delete_split_pin_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Remove Split Pin",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("close_fine_tuning_bar_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Deselect Calibration Pin",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp)
                    ) {
                        NudgeStepButton(delta = -10, onNudge = onNudge, modifier = Modifier.weight(1f))
                        NudgeStepButton(delta = -1, onNudge = onNudge, modifier = Modifier.weight(1f))
                        NudgeStepButton(delta = 1, onNudge = onNudge, modifier = Modifier.weight(1f))
                        NudgeStepButton(delta = 10, onNudge = onNudge, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * Overload of [PeakFineTuningBar] accepting an [IrMarker] for direct compatibility with marker models.
 */
@Composable
fun PeakFineTuningBar(
    selectedMarker: IrMarker?,
    onNudge: (delta: Int) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val peak = selectedMarker?.let {
        FtIrPeak(
            id = it.id,
            wavenumber = it.wavenumber,
            transmission = it.transmission
        )
    }
    PeakFineTuningBar(
        selectedPeak = peak,
        onNudge = onNudge,
        onDelete = onDelete,
        onClose = onClose,
        modifier = modifier
    )
}

@Composable
private fun NudgeStepButton(
    delta: Int,
    onNudge: (delta: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (delta > 0) "+$delta" else "$delta"
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = { onNudge(delta) })
            .testTag("nudge_button_$label")
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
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
}
