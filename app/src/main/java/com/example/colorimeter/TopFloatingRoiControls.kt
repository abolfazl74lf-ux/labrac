package com.example.colorimeter

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val POINT_RADIUS = 0.025f
private const val CIRCLE_MIN_RADIUS = 0.03f
private const val CIRCLE_MAX_RADIUS = 0.28f
private const val CIRCLE_NUDGE_STEP = 0.01f

private const val BOX_MIN_SIZE = 0.06f
private const val BOX_MAX_SIZE = 0.50f
private const val BOX_NUDGE_STEP = 0.02f

@Composable
fun TopFloatingRoiControls(
    roi: RoiConfiguration,
    onRoiUpdated: (RoiConfiguration) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("top_floating_roi_controls"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Row 1: Shape Selector (Point, Circle, Box, Freehand)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isPoint = roi is RoiConfiguration.Circle && roi.radius <= 0.026f
                    val isCircle = roi is RoiConfiguration.Circle && !isPoint
                    val isRect = roi is RoiConfiguration.Rectangle
                    val isFreehand = roi is RoiConfiguration.Freehand

                    // 1. Single Point / Dot
                    FilterChip(
                        selected = isPoint,
                        onClick = {
                            onRoiUpdated(RoiConfiguration.Circle(center = roi.center, radius = POINT_RADIUS))
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.FilterCenterFocus,
                                contentDescription = "Point Reticle",
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        label = { Text("Point", fontSize = 11.sp) },
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("roi_chip_point"),
                        shape = RoundedCornerShape(16.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )

                    // 2. Average Circle
                    FilterChip(
                        selected = isCircle,
                        onClick = {
                            val preservedRadius = when (roi) {
                                is RoiConfiguration.Circle -> if (roi.radius <= 0.026f) 0.12f else roi.radius.coerceIn(CIRCLE_MIN_RADIUS, CIRCLE_MAX_RADIUS)
                                is RoiConfiguration.Rectangle -> (roi.dimensions.width / 2f).coerceIn(CIRCLE_MIN_RADIUS, CIRCLE_MAX_RADIUS)
                                is RoiConfiguration.Freehand -> 0.12f
                            }
                            onRoiUpdated(RoiConfiguration.Circle(center = roi.center, radius = preservedRadius))
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.RadioButtonUnchecked,
                                contentDescription = "Circle Area",
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        label = { Text("Circle", fontSize = 11.sp) },
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("roi_chip_circle"),
                        shape = RoundedCornerShape(16.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )

                    // 3. Average Box / Square
                    FilterChip(
                        selected = isRect,
                        onClick = {
                            val preservedSide = when (roi) {
                                is RoiConfiguration.Rectangle -> roi.dimensions.width.coerceIn(BOX_MIN_SIZE, BOX_MAX_SIZE)
                                is RoiConfiguration.Circle -> (roi.radius * 2f).coerceIn(BOX_MIN_SIZE, BOX_MAX_SIZE)
                                is RoiConfiguration.Freehand -> 0.24f
                            }
                            onRoiUpdated(
                                RoiConfiguration.Rectangle(
                                    center = roi.center,
                                    dimensions = Size(preservedSide, preservedSide)
                                )
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.CropFree,
                                contentDescription = "Box Area",
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        label = { Text("Box", fontSize = 11.sp) },
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("roi_chip_box"),
                        shape = RoundedCornerShape(16.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )

                    // 4. Freehand
                    IconButton(
                        onClick = { onRoiUpdated(RoiConfiguration.Freehand(center = roi.center)) },
                        modifier = Modifier.testTag("roi_chip_freehand")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Draw Freehand",
                            modifier = Modifier.size(16.dp),
                            tint = if (isFreehand) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (roi is RoiConfiguration.Freehand) {
                    TextButton(
                        onClick = { onRoiUpdated(RoiConfiguration.Freehand(center = roi.center)) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("Reset", fontSize = 11.sp)
                    }
                }
            }

            // Row 2: Smooth continuous size slider with clickable Small / Large fine-adjustment nudges
            when (roi) {
                is RoiConfiguration.Circle -> {
                    val sliderValue = roi.radius.coerceIn(CIRCLE_MIN_RADIUS, CIRCLE_MAX_RADIUS)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = roi.radius > CIRCLE_MIN_RADIUS) {
                                    val next = (roi.radius - CIRCLE_NUDGE_STEP).coerceIn(CIRCLE_MIN_RADIUS, CIRCLE_MAX_RADIUS)
                                    onRoiUpdated(roi.copy(radius = next))
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("roi_size_decrease_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FiberManualRecord,
                                contentDescription = "Decrease circle size",
                                modifier = Modifier.size(10.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Small",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }

                        Slider(
                            value = sliderValue,
                            onValueChange = { newRadius ->
                                val clamped = newRadius.coerceIn(CIRCLE_MIN_RADIUS, CIRCLE_MAX_RADIUS)
                                onRoiUpdated(roi.copy(radius = clamped))
                            },
                            valueRange = CIRCLE_MIN_RADIUS..CIRCLE_MAX_RADIUS,
                            steps = 0,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                                .testTag("roi_size_slider")
                        )

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = roi.radius < CIRCLE_MAX_RADIUS) {
                                    val next = (roi.radius + CIRCLE_NUDGE_STEP).coerceIn(CIRCLE_MIN_RADIUS, CIRCLE_MAX_RADIUS)
                                    onRoiUpdated(roi.copy(radius = next))
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("roi_size_increase_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Large",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                            Icon(
                                imageVector = Icons.Default.FiberManualRecord,
                                contentDescription = "Increase circle size",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                is RoiConfiguration.Rectangle -> {
                    val sliderValue = roi.dimensions.width.coerceIn(BOX_MIN_SIZE, BOX_MAX_SIZE)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = sliderValue > BOX_MIN_SIZE) {
                                    val next = (sliderValue - BOX_NUDGE_STEP).coerceIn(BOX_MIN_SIZE, BOX_MAX_SIZE)
                                    onRoiUpdated(roi.copy(dimensions = Size(next, next)))
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("roi_size_decrease_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CropFree,
                                contentDescription = "Decrease box size",
                                modifier = Modifier.size(11.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Small",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }

                        Slider(
                            value = sliderValue,
                            onValueChange = { newDim ->
                                val clamped = newDim.coerceIn(BOX_MIN_SIZE, BOX_MAX_SIZE)
                                onRoiUpdated(roi.copy(dimensions = Size(clamped, clamped)))
                            },
                            valueRange = BOX_MIN_SIZE..BOX_MAX_SIZE,
                            steps = 0,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                                .testTag("roi_size_slider")
                        )

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = sliderValue < BOX_MAX_SIZE) {
                                    val next = (sliderValue + BOX_NUDGE_STEP).coerceIn(BOX_MIN_SIZE, BOX_MAX_SIZE)
                                    onRoiUpdated(roi.copy(dimensions = Size(next, next)))
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("roi_size_increase_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Large",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                            Icon(
                                imageVector = Icons.Default.CropFree,
                                contentDescription = "Increase box size",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                is RoiConfiguration.Freehand -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (roi.isClosed) "Freehand region locked • Drag to reposition" else "Draw directly on preview to sample area",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
    }
}
