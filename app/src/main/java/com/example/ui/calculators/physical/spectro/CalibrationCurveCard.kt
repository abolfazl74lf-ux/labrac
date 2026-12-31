package com.example.ui.calculators.physical.spectro

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale

private val CALIBRATION_X_UNITS = listOf("µM", "mM", "M", "ppm")

/**
 * Collapsible Ordinary Least Squares standard curve card for computing slope, intercept,
 * R², and unknown concentration when molar absorptivity ε is unknown.
 */
@Composable
fun CalibrationCurveCard(
    expanded: Boolean,
    xUnit: String,
    points: List<CalibrationPoint>,
    fit: LinearFitResult?,
    currentAbsorbanceCorrected: Double?,
    onToggleExpanded: () -> Unit,
    onSelectXUnit: (String) -> Unit,
    onUpdatePoint: (id: String, concText: String?, absText: String?) -> Unit,
    onAddPoint: () -> Unit,
    onRemovePoint: (id: String) -> Unit,
    onClear: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calibration_curve_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Collapsible header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("calibration_curve_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ShowChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Calibration Curve (Linear Fit)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        val summary = if (fit != null) {
                            "R² = ${String.format(Locale.US, "%.4f", fit.rSquared)} • ${fit.points.size} standards"
                        } else {
                            "Optional — enter (C, A) pairs when ε is unknown"
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse calibration curve" else "Expand calibration curve",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // X unit selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Conc. unit:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CALIBRATION_X_UNITS.forEach { unit ->
                            FilterChip(
                                selected = xUnit == unit,
                                onClick = { onSelectXUnit(unit) },
                                label = { Text(unit, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    // Editable (Conc, Abs) rows
                    points.forEachIndexed { index, pt ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = pt.concentrationText,
                                onValueChange = { onUpdatePoint(pt.id, it, null) },
                                label = { Text("Std ${index + 1} C ($xUnit)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cal_point_c_$index")
                            )
                            OutlinedTextField(
                                value = pt.absorbanceText,
                                onValueChange = { onUpdatePoint(pt.id, null, it) },
                                label = { Text("Abs (A)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cal_point_a_$index")
                            )
                            IconButton(
                                onClick = { onRemovePoint(pt.id) },
                                enabled = points.size > 2
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove standard ${index + 1}",
                                    tint = if (points.size > 2) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onAddPoint,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("calibration_add_point_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Point")
                        }
                        TextButton(
                            onClick = onClear,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Clear")
                        }
                    }

                    if (fit != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    FitStatColumn("Slope (m)", BeerLambertMath.formatCompact(fit.slope, 4))
                                    FitStatColumn("Intercept (b₀)", BeerLambertMath.formatCompact(fit.intercept, 4))
                                    FitStatColumn("R²", String.format(Locale.US, "%.4f", fit.rSquared))
                                }

                                if (fit.unknownConcentration != null && currentAbsorbanceCorrected != null) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                    val unkStr = BeerLambertMath.formatCompact(fit.unknownConcentration, 4)
                                    Text(
                                        text = "Unknown C at A_corr (${String.format(Locale.US, "%.4f", currentAbsorbanceCorrected)}) = $unkStr $xUnit",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                CalibrationMiniPlot(
                                    fit = fit,
                                    unknownA = currentAbsorbanceCorrected,
                                    primaryColor = MaterialTheme.colorScheme.primary,
                                    axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                    unknownColor = Color(0xFFD32F2F),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Enter at least 2 valid (C, A) points with distinct concentrations to compute the linear fit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FitStatColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun CalibrationMiniPlot(
    fit: LinearFitResult,
    unknownA: Double?,
    primaryColor: Color,
    axisColor: Color,
    unknownColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.padding(top = 6.dp, bottom = 2.dp)) {
        val padL = 12f
        val padR = 12f
        val padT = 10f
        val padB = 12f
        val w = (size.width - padL - padR).coerceAtLeast(1f)
        val h = (size.height - padT - padB).coerceAtLeast(1f)

        val allXs = buildList {
            fit.points.forEach { add(it.first) }
            fit.unknownConcentration?.takeIf { it.isFinite() && it >= 0.0 }?.let { add(it) }
        }
        val allYs = buildList {
            fit.points.forEach { add(it.second) }
            unknownA?.takeIf { it.isFinite() && it >= 0.0 }?.let { add(it) }
        }

        val minX = minOf(0.0, allXs.minOrNull() ?: 0.0)
        val maxX = (allXs.maxOrNull() ?: 1.0).coerceAtLeast(minX + 1e-6) * 1.08
        val minY = minOf(0.0, allYs.minOrNull() ?: 0.0)
        val maxY = (allYs.maxOrNull() ?: 1.0).coerceAtLeast(minY + 1e-6) * 1.08

        fun sx(x: Double): Float = padL + ((x - minX) / (maxX - minX)).toFloat() * w
        fun sy(y: Double): Float = padT + h - ((y - minY) / (maxY - minY)).toFloat() * h

        // Axes
        drawLine(axisColor, Offset(padL, padT), Offset(padL, padT + h), strokeWidth = 2f)
        drawLine(axisColor, Offset(padL, padT + h), Offset(padL + w, padT + h), strokeWidth = 2f)

        // Best-fit line
        val y0 = fit.slope * minX + fit.intercept
        val y1 = fit.slope * maxX + fit.intercept
        drawLine(
            color = primaryColor,
            start = Offset(sx(minX), sy(y0)),
            end = Offset(sx(maxX), sy(y1)),
            strokeWidth = 3f
        )

        // Data points
        fit.points.forEach { (x, y) ->
            drawCircle(
                color = primaryColor,
                radius = 7f,
                center = Offset(sx(x), sy(y))
            )
        }

        // Unknown crosshair if inside visible bounds
        val ux = fit.unknownConcentration
        if (ux != null && unknownA != null && ux in minX..maxX && unknownA in minY..maxY) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            val px = sx(ux)
            val py = sy(unknownA)
            drawLine(unknownColor, Offset(padL, py), Offset(px, py), strokeWidth = 2f, pathEffect = dash)
            drawLine(unknownColor, Offset(px, py), Offset(px, padT + h), strokeWidth = 2f, pathEffect = dash)
            drawCircle(unknownColor, radius = 8f, center = Offset(px, py))
        }
    }
}
