package com.example.ui.calculators.adsorption

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark

/**
 * Sleek 1-line collapsible calibration strip shared across Adsorption, Drug Loading, and Drug Release workspaces.
 * - Collapsed (Direct Conc.): "Input: Direct Conc. (C)" + compact "Use Absorbance" chip.
 * - Collapsed (Absorbance): "Curve: <Name> (m=0.0096) • DF 1×" + expand icon.
 * - Expanded: Unclipped "Direct Conc." | "Absorbance (A)" toggle + Load Saved Curve + Slope / Intercept / Default DF.
 */
@Composable
fun CalibrationInputCard(
    calibration: CalibrationConfig,
    isExpanded: Boolean,
    savedCurves: List<SavedLinearCurveOption>,
    onToggleExpanded: () -> Unit,
    onModeChanged: (InputConcentrationMode) -> Unit,
    onRefreshSavedCurves: () -> Unit,
    onSelectSavedCurve: (SavedLinearCurveOption) -> Unit,
    onClearCurveBadge: () -> Unit,
    onSlopeChange: (String) -> Unit,
    onInterceptChange: (String) -> Unit,
    onDefaultDfChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSavedCurvesDialog by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_input_mode_calibration"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (calibration.isAbsorbanceMode && !calibration.isCalibrationReady) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!isExpanded) {
                // Ultra-clean 1-line collapsed strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleExpanded() }
                        .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                        .heightIn(min = 44.dp)
                        .testTag("header_calibration_card"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = PrimaryPurple,
                        modifier = Modifier.size(18.dp)
                    )
                    if (!calibration.isAbsorbanceMode) {
                        Text(
                            text = "Input: Direct Conc. (C)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = { onModeChanged(InputConcentrationMode.ABSORBANCE_TO_CONC) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = PrimaryPurple.copy(alpha = 0.12f),
                                contentColor = PrimaryPurple
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("btn_use_absorbance")
                        ) {
                            Text(
                                text = "Use Absorbance",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        val mText = calibration.slope?.let { AdsorptionMathEngine.formatValue(it, 4) } ?: "set m"
                        val dfText = AdsorptionMathEngine.formatValue(calibration.defaultDf, 2)
                        val summary = if (calibration.selectedCurveName != null) {
                            "Curve: ${calibration.selectedCurveName} (m=$mText) • DF ${dfText}×"
                        } else {
                            "Absorbance (A) (m=$mText) • DF ${dfText}×"
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (calibration.isCalibrationReady) PrimaryPurple else MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onToggleExpanded,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("btn_edit_calibration")
                        ) {
                            Text(
                                text = "Edit",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryPurple
                            )
                        }
                    }
                }
            } else {
                // Expanded header row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleExpanded() }
                        .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 2.dp)
                        .testTag("header_calibration_card"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = PrimaryPurple,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Input Mode & Calibration",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onToggleExpanded) {
                        Icon(
                            imageVector = Icons.Default.ExpandLess,
                            contentDescription = "Collapse calibration",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Clean, unclipped 2-option toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val directSelected = !calibration.isAbsorbanceMode
                        val absSelected = calibration.isAbsorbanceMode
                        FilterChip(
                            selected = directSelected,
                            onClick = { onModeChanged(InputConcentrationMode.DIRECT_CONCENTRATION) },
                            label = {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Direct Conc.",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (directSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = directSelected,
                                selectedBorderColor = PrimaryPurple
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toggle_input_mode_direct_concentration")
                        )
                        FilterChip(
                            selected = absSelected,
                            onClick = { onModeChanged(InputConcentrationMode.ABSORBANCE_TO_CONC) },
                            label = {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Absorbance (A)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (absSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = absSelected,
                                selectedBorderColor = PrimaryPurple
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toggle_input_mode_absorbance_to_conc")
                        )
                    }

                    if (calibration.isAbsorbanceMode) {
                        // Load Saved Curve button & loaded curve badge
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onRefreshSavedCurves()
                                    showSavedCurvesDialog = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .testTag("btn_load_saved_curve")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = PrimaryPurple
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Load Saved Curve",
                                    color = PrimaryPurple,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            if (calibration.selectedCurveName != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = PrimaryPurple.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.30f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Bookmark,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = PrimaryPurple
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = calibration.selectedCurveName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PrimaryPurple,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = onClearCurveBadge,
                                            modifier = Modifier.testTag("btn_clear_curve_badge")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Clear loaded curve badge",
                                                modifier = Modifier.size(16.dp),
                                                tint = PrimaryPurple
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Clean 3-field row with concise, unclipped labels
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = calibration.slopeInput,
                                onValueChange = onSlopeChange,
                                label = { Text("Slope (m)", maxLines = 1, softWrap = false) },
                                placeholder = { Text("0.045") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                isError = calibration.slope == null,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("input_cal_slope")
                            )
                            OutlinedTextField(
                                value = calibration.interceptInput,
                                onValueChange = onInterceptChange,
                                label = { Text("Intercept (b)", maxLines = 1, softWrap = false) },
                                placeholder = { Text("0.0") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("input_cal_intercept")
                            )
                            OutlinedTextField(
                                value = calibration.defaultDfInput,
                                onValueChange = onDefaultDfChange,
                                label = { Text("Default DF", maxLines = 1, softWrap = false) },
                                placeholder = { Text("1.0") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .testTag("input_cal_default_df")
                            )
                        }

                        if (calibration.isCalibrationReady) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = onToggleExpanded,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("btn_collapse_calibration_done")
                                ) {
                                    Text(
                                        text = "Collapse",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryPurple
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSavedCurvesDialog) {
        AlertDialog(
            onDismissRequest = { showSavedCurvesDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Saved Calibration Curves",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onRefreshSavedCurves) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh saved curves"
                        )
                    }
                }
            },
            text = {
                if (savedCurves.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No saved curves found yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Save a standard curve inside the Calibration Curve tool, or type Slope (m) and Intercept (b) manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(savedCurves, key = { it.id }) { curve ->
                            Surface(
                                onClick = {
                                    onSelectSavedCurve(curve)
                                    showSavedCurvesDialog = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = BackgroundLight,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (calibration.selectedCurveId == curve.id) PrimaryPurple else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("saved_curve_option_${curve.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = curve.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryPurple,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "R² ${AdsorptionMathEngine.formatR2(curve.rSquared)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = "m = ${AdsorptionMathEngine.formatValue(curve.slope, 4)}   b = ${AdsorptionMathEngine.formatValue(curve.intercept, 4)}   (${curve.pointCount} pts)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                    if (curve.isApproximatedLinear) {
                                        Text(
                                            text = "Linear OLS extracted from ${curve.originalFitLabel} curve",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSavedCurvesDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}
