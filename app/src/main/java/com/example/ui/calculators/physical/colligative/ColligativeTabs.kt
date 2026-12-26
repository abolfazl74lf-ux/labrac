package com.example.ui.calculators.physical.colligative

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark

// --- TAB 1: OSMOTIC PRESSURE ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OsmoticTabContent(
    state: ColligativeUiState,
    viewModel: ColligativePropertiesViewModel,
    onCopySummary: (String, String) -> Unit
) {
    var showStepMath by remember { mutableStateOf(false) }

    // Sub-mode toggle + Reset chip
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .weight(1f)
                .testTag("osmotic_mode_toggle")
        ) {
            OsmoticMode.entries.forEachIndexed { idx, mode ->
                SegmentedButton(
                    selected = state.osmoticMode == mode,
                    onClick = { viewModel.setOsmoticMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(idx, OsmoticMode.entries.size),
                    label = {
                        Text(
                            text = mode.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("osmotic_mode_${mode.name.lowercase()}")
                )
            }
        }
        ResetChip(onClick = viewModel::resetOsmoticTab, testTag = "osmotic_reset_chip")
    }

    // Inputs Card
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Solute & van 't Hoff Factor (i)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )

            // Wrapping FlowRow prevents awkward chip clipping on compact screens
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SoluteType.entries.forEach { type ->
                    FilterChip(
                        selected = state.soluteType == type,
                        onClick = { viewModel.setSoluteType(type) },
                        label = { Text(type.label, maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("solute_chip_${type.name.lowercase()}")
                    )
                }
            }

            OutlinedTextField(
                value = state.customIFactorText,
                onValueChange = viewModel::onCustomIFactorChanged,
                label = { Text("van 't Hoff Factor (i)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("osmotic_i_factor_input")
            )

            if (state.osmoticMode == OsmoticMode.CALCULATE_PI) {
                OutlinedTextField(
                    value = state.molarityText,
                    onValueChange = viewModel::onMolarityChanged,
                    label = { Text("Solute Molarity M (mol/L)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("osmotic_molarity_input")
                )
            } else {
                OutlinedTextField(
                    value = state.osmoticMassConcText,
                    onValueChange = viewModel::onOsmoticMassConcChanged,
                    label = { Text("Mass Concentration c (g/L)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("osmotic_mass_conc_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = state.osmoticMeasuredPiText,
                        onValueChange = viewModel::onOsmoticMeasuredPiChanged,
                        label = { Text("Measured Osmotic Pressure Π (${state.osmoticPiUnit.label})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("osmotic_measured_pi_input")
                    )
                    PressureUnitRow(
                        selected = state.osmoticPiUnit,
                        onSelect = viewModel::setOsmoticPiUnit,
                        testTagPrefix = "osmotic_pi_unit"
                    )
                }
            }

            // Temperature input with °C / K segmented toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.osmoticTempText,
                    onValueChange = viewModel::onOsmoticTempChanged,
                    label = { Text("Temperature (${state.osmoticTempUnit.label})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("osmotic_temp_input")
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .width(120.dp)
                        .testTag("osmotic_temp_unit_toggle")
                ) {
                    ColligativeTempUnit.entries.forEachIndexed { idx, unit ->
                        SegmentedButton(
                            selected = state.osmoticTempUnit == unit,
                            onClick = { viewModel.setOsmoticTempUnit(unit) },
                            shape = SegmentedButtonDefaults.itemShape(idx, ColligativeTempUnit.entries.size),
                            label = { Text(unit.label, maxLines = 1) }
                        )
                    }
                }
            }
        }
    }

    // Results Card (Decluttered: single copy icon on header)
    if (state.osmoticMode == OsmoticMode.CALCULATE_PI) {
        val piAtm = state.osmoticPiAtm
        if (piAtm == null) {
            ColligativeErrorCard(state.tonicityNotes)
        } else {
            val status = state.tonicityStatus ?: TonicityStatus.ISOTONIC
            val (badgeBg, badgeFg) = when (status) {
                TonicityStatus.HYPOTONIC -> Color(0xFFDBEAFE) to Color(0xFF1D4ED8)
                TonicityStatus.ISOTONIC -> Color(0xFFDCFCE7) to ScienceEmerald
                TonicityStatus.HYPERTONIC -> Color(0xFFFFE4E6) to Color(0xFFBE123C)
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.2.dp, badgeFg.copy(alpha = 0.35f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("osmotic_result_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Osmotic Pressure (Π = iMRT)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${ColligativeEngine.formatFixed(piAtm, 3)} atm",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryPurple
                            )
                        }
                        IconButton(
                            onClick = {
                                val (_, summary) = ColligativeEngine.buildShareReport(state)
                                onCopySummary(summary, "Osmotic pressure summary")
                            },
                            modifier = Modifier.testTag("osmotic_copy_summary_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy Osmotic Results",
                                tint = PrimaryPurple
                            )
                        }
                    }

                    // Tonicity Badge (relative to human blood plasma 280–300 mOsm/L)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = badgeBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tonicity_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = status.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg
                                )
                                Text(
                                    text = status.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = badgeFg.copy(alpha = 0.9f)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${ColligativeEngine.formatFixed((state.osmolarity ?: 0.0) * 1000.0, 0)} mOsm/L",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = badgeFg
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ColligativeStatTile("bar", ColligativeEngine.formatFixed(state.osmoticPiBar ?: 0.0, 3), Modifier.weight(1f))
                        ColligativeStatTile("kPa", ColligativeEngine.formatFixed(state.osmoticPiKpa ?: 0.0, 1), Modifier.weight(1f))
                        ColligativeStatTile("mmHg", ColligativeEngine.formatFixed(state.osmoticPiMmhg ?: 0.0, 1), Modifier.weight(1f))
                    }

                    CollapsibleStepMathAccordion(
                        expanded = showStepMath,
                        onToggle = { showStepMath = !showStepMath },
                        mathText = state.osmoticMath,
                        testTag = "osmotic_step_math_toggle"
                    )
                }
            }
        }
    } else {
        val mw = state.osmoticSolvedMw
        if (mw == null) {
            ColligativeErrorCard(state.tonicityNotes)
        } else {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.2.dp, ScienceTeal.copy(alpha = 0.35f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("osmotic_mw_result_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Molar Mass (Mw = icRT / Π)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${ColligativeEngine.formatFixed(mw, 1)} g/mol",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = ScienceTeal
                            )
                        }
                        IconButton(
                            onClick = {
                                val (_, summary) = ColligativeEngine.buildShareReport(state)
                                onCopySummary(summary, "Osmometry Mw summary")
                            },
                            modifier = Modifier.testTag("osmotic_mw_copy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy Molar Mass Results",
                                tint = PrimaryPurple
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ColligativeStatTile("Kilodaltons", "${ColligativeEngine.formatFixed(mw / 1000.0, 2)} kDa", Modifier.weight(1f))
                        ColligativeStatTile("Concentration", "${state.osmoticMassConcText} g/L", Modifier.weight(1f))
                    }

                    CollapsibleStepMathAccordion(
                        expanded = showStepMath,
                        onToggle = { showStepMath = !showStepMath },
                        mathText = state.osmoticMath,
                        testTag = "osmotic_mw_step_math_toggle"
                    )
                }
            }
        }
    }
}

// --- TAB 2: FREEZING & BOILING ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FreezingBoilingTabContent(
    state: ColligativeUiState,
    viewModel: ColligativePropertiesViewModel,
    onCopySummary: (String, String) -> Unit
) {
    var showStepMath by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .weight(1f)
                .testTag("fb_mode_toggle")
        ) {
            SegmentedButton(
                selected = !state.isMwSolveMode,
                onClick = { viewModel.setMwSolveMode(false) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                label = { Text("ΔTf & ΔTb", maxLines = 1) },
                modifier = Modifier.testTag("fb_mode_shift")
            )
            SegmentedButton(
                selected = state.isMwSolveMode,
                onClick = { viewModel.setMwSolveMode(true) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                label = { Text("Determine Mw", maxLines = 1) },
                modifier = Modifier.testTag("fb_mode_mw")
            )
        }
        ResetChip(onClick = viewModel::resetFreezingBoilingTab, testTag = "fb_reset_chip")
    }

    // Solvent + Inputs Card
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Solvent Selection",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                COMMON_SOLVENTS.forEachIndexed { index, solvent ->
                    FilterChip(
                        selected = state.selectedSolventIndex == index,
                        onClick = { viewModel.setSelectedSolventIndex(index) },
                        label = { Text(solvent.shortLabel, maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("fb_solvent_${solvent.id}")
                    )
                }
                FilterChip(
                    selected = state.selectedSolventIndex == CUSTOM_SOLVENT_INDEX,
                    onClick = { viewModel.setSelectedSolventIndex(CUSTOM_SOLVENT_INDEX) },
                    label = { Text("Custom", maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("fb_solvent_custom")
                )
            }

            if (state.selectedSolventIndex == CUSTOM_SOLVENT_INDEX) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.customSolventKfText,
                        onValueChange = viewModel::onCustomSolventKfChanged,
                        label = { Text("Kf (°C·kg/mol)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_kf_input")
                    )
                    OutlinedTextField(
                        value = state.customSolventTfText,
                        onValueChange = viewModel::onCustomSolventTfChanged,
                        label = { Text("Tf° (°C)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_tf_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.customSolventKbText,
                        onValueChange = viewModel::onCustomSolventKbChanged,
                        label = { Text("Kb (°C·kg/mol)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_kb_input")
                    )
                    OutlinedTextField(
                        value = state.customSolventTbText,
                        onValueChange = viewModel::onCustomSolventTbChanged,
                        label = { Text("Tb° (°C)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_tb_input")
                    )
                }
            }

            if (!state.isMwSolveMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.fbMolalityText,
                        onValueChange = viewModel::onFbMolalityChanged,
                        label = { Text("Molality m (mol/kg)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fb_molality_input")
                    )
                    OutlinedTextField(
                        value = state.fbCustomIFactorText,
                        onValueChange = viewModel::onFbCustomIFactorChanged,
                        label = { Text("i factor (1.0)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("fb_i_factor_input")
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.isFreezingForMw,
                        onClick = { viewModel.setIsFreezingForMw(true) },
                        label = { Text("Freezing (ΔTf)", maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fb_mw_method_freezing")
                    )
                    FilterChip(
                        selected = !state.isFreezingForMw,
                        onClick = { viewModel.setIsFreezingForMw(false) },
                        label = { Text("Boiling (ΔTb)", maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fb_mw_method_boiling")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.soluteMassGramsText,
                        onValueChange = viewModel::onSoluteMassGramsChanged,
                        label = { Text("Solute Mass (g)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fb_solute_mass_input")
                    )
                    OutlinedTextField(
                        value = state.solventMassGramsText,
                        onValueChange = viewModel::onSolventMassGramsChanged,
                        label = { Text("Solvent Mass (g)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fb_solvent_mass_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.measuredDeltaTText,
                        onValueChange = viewModel::onMeasuredDeltaTChanged,
                        label = { Text("Measured |ΔT| (°C)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fb_measured_dt_input")
                    )
                    OutlinedTextField(
                        value = state.mwIFactorText,
                        onValueChange = viewModel::onMwIFactorChanged,
                        label = { Text("van 't Hoff i (1.0)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("fb_mw_i_factor_input")
                    )
                }
            }
        }
    }

    // Results Card
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, PrimaryPurple.copy(alpha = 0.25f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fb_result_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (!state.isMwSolveMode) {
                        "Phase Change — ${state.activeSolvent().shortLabel}"
                    } else {
                        "Unknown Solute Molar Mass"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                IconButton(
                    onClick = {
                        val (_, summary) = ColligativeEngine.buildShareReport(state)
                        onCopySummary(summary, "Freezing & Boiling summary")
                    },
                    modifier = Modifier.testTag("fb_copy_summary_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy Phase Change Results",
                        tint = PrimaryPurple
                    )
                }
            }

            if (!state.isMwSolveMode && state.deltaTf != null && state.newTf != null && state.deltaTb != null && state.newTb != null) {
                ColligativeResultRow(
                    label = "Freezing Depression (ΔTf)",
                    value = "−${ColligativeEngine.formatFixed(state.deltaTf, 3)} °C",
                    valueColor = Color(0xFF1D4ED8)
                )
                ColligativeResultRow(
                    label = "New Freezing Point (Tf)",
                    value = "${ColligativeEngine.formatFixed(state.newTf, 3)} °C",
                    valueColor = TextDark
                )
                ColligativeResultRow(
                    label = "Boiling Elevation (ΔTb)",
                    value = "+${ColligativeEngine.formatFixed(state.deltaTb, 3)} °C",
                    valueColor = Color(0xFFC2410C)
                )
                ColligativeResultRow(
                    label = "New Boiling Point (Tb)",
                    value = "${ColligativeEngine.formatFixed(state.newTb, 3)} °C",
                    valueColor = TextDark
                )
            } else if (state.isMwSolveMode && state.solvedMw != null) {
                Column {
                    Text(
                        text = "Calculated Molar Mass (Mw)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${ColligativeEngine.formatFixed(state.solvedMw, 2)} g/mol",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple
                    )
                }
            } else {
                Text(
                    text = state.fbExplanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF991B1B)
                )
            }

            if ((!state.isMwSolveMode && state.deltaTf != null) || (state.isMwSolveMode && state.solvedMw != null)) {
                CollapsibleStepMathAccordion(
                    expanded = showStepMath,
                    onToggle = { showStepMath = !showStepMath },
                    mathText = state.fbExplanation,
                    testTag = "fb_step_math_toggle"
                )
            }
        }
    }
}

// --- TAB 3: RAOULT'S LAW ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RaoultTabContent(
    state: ColligativeUiState,
    viewModel: ColligativePropertiesViewModel,
    onCopySummary: (String, String) -> Unit
) {
    var showStepMath by remember { mutableStateOf(false) }
    val pUnit = state.raoultPressureUnit

    // Sub-mode toggle + Reset
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .weight(1f)
                .testTag("raoult_mode_toggle")
        ) {
            SegmentedButton(
                selected = state.raoultMode == 0,
                onClick = { viewModel.setRaoultMode(0) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                label = { Text("Non-volatile", maxLines = 1) },
                modifier = Modifier.testTag("raoult_mode_nonvolatile")
            )
            SegmentedButton(
                selected = state.raoultMode == 1,
                onClick = { viewModel.setRaoultMode(1) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                label = { Text("Binary Mixture", maxLines = 1) },
                modifier = Modifier.testTag("raoult_mode_binary")
            )
        }
        ResetChip(onClick = viewModel::resetRaoultTab, testTag = "raoult_reset_chip")
    }

    // Global Pressure Unit Pill
    PressureUnitRow(
        selected = pUnit,
        onSelect = viewModel::setRaoultPressureUnit,
        testTagPrefix = "raoult_pressure_unit"
    )

    // Common Solvent P° Presets (25 °C)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Solvent P° Presets (25 °C)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                if (state.raoultMode == 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = state.binaryPresetTargetIsA,
                            onClick = { viewModel.setBinaryPresetTargetIsA(true) },
                            label = { Text("Set P_A°", maxLines = 1) },
                            modifier = Modifier.testTag("raoult_target_a")
                        )
                        FilterChip(
                            selected = !state.binaryPresetTargetIsA,
                            onClick = { viewModel.setBinaryPresetTargetIsA(false) },
                            label = { Text("Set P_B°", maxLines = 1) },
                            modifier = Modifier.testTag("raoult_target_b")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VAPOR_PRESSURE_PRESETS_25C.forEach { preset ->
                    val dec = if (pUnit == ColligativePressureUnit.ATM || pUnit == ColligativePressureUnit.BAR) 3 else 1
                    val pDisp = ColligativeEngine.formatClean(pUnit.fromMmHg(preset.p0MmHg25C), dec)
                    SuggestionChip(
                        onClick = { viewModel.applyVaporPressurePreset(preset) },
                        label = {
                            Text(
                                text = "${preset.name} $pDisp",
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("raoult_preset_${preset.id}")
                    )
                }
            }
        }
    }

    if (state.raoultMode == 0) {
        // Non-volatile Solute inputs
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Vapor Pressure Lowering (Non-volatile Solute)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                OutlinedTextField(
                    value = state.pureVaporPressureText,
                    onValueChange = viewModel::onPureVaporPressureChanged,
                    label = { Text("Pure Solvent P° (${pUnit.label})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("raoult_p0_input")
                )
                OutlinedTextField(
                    value = state.soluteMoleFractionText,
                    onValueChange = viewModel::onSoluteMoleFractionChanged,
                    label = { Text("Solute Mole Fraction (χ_solute, 0–1)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("raoult_x_solute_input")
                )
            }
        }

        // Non-volatile Results Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.2.dp, ScienceTeal.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("raoult_nonvolatile_result_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Lowered Vapor Pressure",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    IconButton(
                        onClick = {
                            val (_, summary) = ColligativeEngine.buildShareReport(state)
                            onCopySummary(summary, "Raoult's Law summary")
                        },
                        modifier = Modifier.testTag("raoult_copy_summary_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy Raoult Results",
                            tint = PrimaryPurple
                        )
                    }
                }

                if (state.loweredVaporPressure != null && state.solutionVaporPressure != null) {
                    ColligativeResultRow(
                        label = "Vapor Pressure Drop (ΔP)",
                        value = "${ColligativeEngine.formatFixed(state.loweredVaporPressure, 3)} ${pUnit.label}",
                        valueColor = Color(0xFFB45309)
                    )
                    ColligativeResultRow(
                        label = "Solution Vapor Pressure (P)",
                        value = "${ColligativeEngine.formatFixed(state.solutionVaporPressure, 3)} ${pUnit.label}",
                        valueColor = ScienceTeal
                    )
                    CollapsibleStepMathAccordion(
                        expanded = showStepMath,
                        onToggle = { showStepMath = !showStepMath },
                        mathText = state.raoultExplanation,
                        testTag = "raoult_nonvolatile_step_math_toggle"
                    )
                } else {
                    Text(
                        text = state.raoultExplanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF991B1B)
                    )
                }
            }
        }
    } else {
        // Binary Volatile Mixture Inputs
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Binary Ideal Volatile Mixture",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.pA0Text,
                        onValueChange = viewModel::onPA0Changed,
                        label = { Text("P_A° (${pUnit.label})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("raoult_pa0_input")
                    )
                    OutlinedTextField(
                        value = state.pB0Text,
                        onValueChange = viewModel::onPB0Changed,
                        label = { Text("P_B° (${pUnit.label})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("raoult_pb0_input")
                    )
                }
                OutlinedTextField(
                    value = state.xAText,
                    onValueChange = viewModel::onXAChanged,
                    label = { Text("Liquid Mole Fraction of A (x_A, 0–1)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("raoult_xa_input")
                )
            }
        }

        val bin = state.binaryResult
        if (bin == null) {
            ColligativeErrorCard(state.raoultExplanation)
        } else {
            // Equilibrium Composition Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.2.dp, PrimaryPurple.copy(alpha = 0.28f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("raoult_binary_result_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Total Vapor Pressure (P_total)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${ColligativeEngine.formatFixed(bin.pTotal, 2)} ${pUnit.label}",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryPurple
                            )
                        }
                        IconButton(
                            onClick = {
                                val (_, summary) = ColligativeEngine.buildShareReport(state)
                                onCopySummary(summary, "Binary Raoult summary")
                            },
                            modifier = Modifier.testTag("raoult_binary_copy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy Binary Results",
                                tint = PrimaryPurple
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ColligativeStatTile("Vapor y_A", "${ColligativeEngine.formatFixed(bin.yA * 100.0, 1)}%", Modifier.weight(1f))
                        ColligativeStatTile("Vapor y_B", "${ColligativeEngine.formatFixed(bin.yB * 100.0, 1)}%", Modifier.weight(1f))
                        ColligativeStatTile("P_A / P_B", "${ColligativeEngine.formatFixed(bin.pA, 1)} / ${ColligativeEngine.formatFixed(bin.pB, 1)}", Modifier.weight(1.25f))
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFDCFCE7)
                    ) {
                        Text(
                            text = bin.enrichmentNote,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ScienceEmerald,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    CollapsibleStepMathAccordion(
                        expanded = showStepMath,
                        onToggle = { showStepMath = !showStepMath },
                        mathText = bin.stepByStepMath,
                        testTag = "raoult_binary_step_math_toggle"
                    )
                }
            }

            // Live P–x–y Binary Phase Diagram Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "P–x–y Phase Diagram",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LegendDot(color = PrimaryPurple, label = "Liquid x_A")
                            LegendDot(color = ScienceTeal, label = "Vapor y_A")
                        }
                    }

                    Text(
                        text = "Pressure P (${pUnit.label})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    RaoultPhaseDiagramCanvas(
                        result = bin,
                        pressureUnit = pUnit
                    )

                    Text(
                        text = "Mole Fraction of A (x_A, y_A)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sweep Liquid Composition x_A",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextDark
                        )
                        Text(
                            text = "x_A = ${ColligativeEngine.formatFixed(bin.xA, 2)} → y_A = ${ColligativeEngine.formatFixed(bin.yA, 2)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryPurple
                        )
                    }
                    Slider(
                        value = bin.xA.toFloat().coerceIn(0f, 1f),
                        onValueChange = viewModel::onXASliderChanged,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = PrimaryPurple,
                            activeTrackColor = PrimaryPurple
                        ),
                        modifier = Modifier.testTag("raoult_xa_slider")
                    )
                }
            }
        }
    }
}

@Composable
private fun PressureUnitRow(
    selected: ColligativePressureUnit,
    onSelect: (ColligativePressureUnit) -> Unit,
    testTagPrefix: String
) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_row")
    ) {
        ColligativePressureUnit.entries.forEachIndexed { idx, unit ->
            SegmentedButton(
                selected = selected == unit,
                onClick = { onSelect(unit) },
                shape = SegmentedButtonDefaults.itemShape(idx, ColligativePressureUnit.entries.size),
                label = {
                    Text(
                        text = unit.label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                modifier = Modifier.testTag("${testTagPrefix}_${unit.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun ResetChip(
    onClick: () -> Unit,
    testTag: String
) {
    SuggestionChip(
        onClick = onClick,
        icon = {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        },
        label = { Text("Reset", maxLines = 1) },
        modifier = Modifier.testTag(testTag)
    )
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ColligativeErrorCard(message: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF991B1B),
            modifier = Modifier.padding(16.dp)
        )
    }
}
