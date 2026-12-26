package com.example.ui.calculators.physical.realgas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale

@Composable
fun VanDerWaalsTabContent(
    state: RealGasesUiState,
    viewModel: RealGasesViewModel,
    onCopy: (String, String) -> Unit
) {
    var showStepMath by remember { mutableStateOf(false) }
    val selectedGas = COMMON_VDW_GASES.getOrElse(state.selectedGasIndex) { COMMON_VDW_GASES[0] }

    // Solver Mode Chips + Reset Chip
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VdwSolveMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.vdwSolveMode == mode,
                    onClick = { viewModel.setVdwSolveMode(mode) },
                    label = { Text(mode.label, maxLines = 1) },
                    modifier = Modifier.testTag("vdw_mode_${mode.name.lowercase()}")
                )
            }
        }
        RealGasResetChip(onClick = viewModel::resetVdwTab, testTag = "vdw_reset_chip")
    }

    // Inputs Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                Text(
                    text = "Real Gas Presets",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                if (!selectedGas.isCustom) {
                    Text(
                        text = "Tc ${RealGasesEngine.formatFixed(selectedGas.tcK, 1)} K · Pc ${RealGasesEngine.formatFixed(selectedGas.pcBar, 1)} bar",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryPurple
                    )
                }
            }

            // Preset chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                COMMON_VDW_GASES.forEachIndexed { idx, gas ->
                    FilterChip(
                        selected = state.selectedGasIndex == idx,
                        onClick = { viewModel.selectGas(idx) },
                        label = { Text(gas.formula, maxLines = 1) },
                        modifier = Modifier.testTag("vdw_gas_${gas.id}")
                    )
                }
            }

            // Concise single-line labels for a and b
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = state.aConstantText,
                    onValueChange = viewModel::onAConstantChanged,
                    label = { Text("a (bar·L²/mol²)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.15f)
                        .testTag("vdw_a_input")
                )
                OutlinedTextField(
                    value = state.bConstantText,
                    onValueChange = viewModel::onBConstantChanged,
                    label = { Text("b (L/mol)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("vdw_b_input")
                )
            }

            // Mode-specific input: Moles (n) OR Pressure (P)
            if (state.vdwSolveMode == VdwSolveMode.PRESSURE) {
                OutlinedTextField(
                    value = state.molesNText,
                    onValueChange = viewModel::onMolesNChanged,
                    label = { Text("Moles (n)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vdw_moles_input")
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = state.pressureInputText,
                        onValueChange = viewModel::onPressureInputChanged,
                        label = { Text("Measured Pressure (${state.pressureUnit.label})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vdw_pressure_input")
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vdw_pressure_unit_toggle")
                    ) {
                        GasPressureUnit.entries.forEachIndexed { idx, unit ->
                            SegmentedButton(
                                selected = state.pressureUnit == unit,
                                onClick = { viewModel.setPressureUnit(unit) },
                                shape = SegmentedButtonDefaults.itemShape(idx, GasPressureUnit.entries.size),
                                label = { Text(unit.label, maxLines = 1) }
                            )
                        }
                    }
                }
            }

            // Volume with L / mL toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.volumeText,
                    onValueChange = viewModel::onVolumeChanged,
                    label = { Text("Volume (${state.volumeUnit.label})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vdw_volume_input")
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .width(120.dp)
                        .testTag("vdw_volume_unit_toggle")
                ) {
                    GasVolumeUnit.entries.forEachIndexed { idx, unit ->
                        SegmentedButton(
                            selected = state.volumeUnit == unit,
                            onClick = { viewModel.setVolumeUnit(unit) },
                            shape = SegmentedButtonDefaults.itemShape(idx, GasVolumeUnit.entries.size),
                            label = { Text(unit.label, maxLines = 1) }
                        )
                    }
                }
            }

            // Temperature with °C / K toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.tempText,
                    onValueChange = viewModel::onTempChanged,
                    label = { Text("Temperature (${state.tempUnit.label})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vdw_temp_input")
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .width(120.dp)
                        .testTag("vdw_temp_unit_toggle")
                ) {
                    GasTempUnit.entries.forEachIndexed { idx, unit ->
                        SegmentedButton(
                            selected = state.tempUnit == unit,
                            onClick = { viewModel.setTempUnit(unit) },
                            shape = SegmentedButtonDefaults.itemShape(idx, GasTempUnit.entries.size),
                            label = { Text(unit.label, maxLines = 1) }
                        )
                    }
                }
            }

            // Display pressure unit toggle for Pressure solver mode too
            if (state.vdwSolveMode == VdwSolveMode.PRESSURE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Output unit:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vdw_output_pressure_unit_toggle")
                    ) {
                        GasPressureUnit.entries.forEachIndexed { idx, unit ->
                            SegmentedButton(
                                selected = state.pressureUnit == unit,
                                onClick = { viewModel.setPressureUnit(unit) },
                                shape = SegmentedButtonDefaults.itemShape(idx, GasPressureUnit.entries.size),
                                label = { Text(unit.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }
    }

    val res = state.vdwResult
    if (res == null) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vdw_error_card")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = Color(0xFFDC2626))
                Text(
                    text = state.vdwError ?: "Invalid physical parameters.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF991B1B)
                )
            }
        }
        return
    }

    val (badgeBg, badgeFg) = when (res.phaseBadge) {
        GasPhaseBadge.SUPERCRITICAL -> Color(0xFFEDE9FE) to PrimaryPurple
        GasPhaseBadge.COMPRESSED_GAS -> Color(0xFFCCFBF1) to ScienceTeal
        GasPhaseBadge.NEAR_IDEAL -> Color(0xFFDCFCE7) to ScienceEmerald
        GasPhaseBadge.SUBCRITICAL_HIGH_P -> Color(0xFFFFEDD5) to Color(0xFFC2410C)
    }

    val f = RealGasesEngine::formatFixed
    val pUnit = state.pressureUnit
    val pRealDisp = pUnit.fromBar(res.pRealBar)
    val pIdealDisp = pUnit.fromBar(res.pIdealBar)

    // Decluttered Output Card
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, badgeFg.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vdw_result_card")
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
                    if (res.mode == VdwSolveMode.PRESSURE) {
                        Text(
                            text = "Real Pressure (Van der Waals)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${f(pRealDisp, if (pRealDisp >= 100.0) 1 else 3)} ${pUnit.label}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg
                        )
                        Text(
                            text = "${f(res.pRealBar, 3)} bar · ${f(GasPressureUnit.ATM.fromBar(res.pRealBar), 3)} atm · ${f(GasPressureUnit.PSI.fromBar(res.pRealBar), 1)} psi",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Real Moles in Vessel (n)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${f(res.nMol, 4)} mol",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg
                        )
                        val massStr = res.gasMassGrams?.let { "${f(it, 2)} g (${selectedGas.formula}) · " } ?: ""
                        Text(
                            text = "${massStr}Ideal: ${f(res.nIdealMol, 4)} mol",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = {
                        val txt = if (res.mode == VdwSolveMode.PRESSURE) {
                            "${selectedGas.formula} Real P = ${f(res.pRealBar, 3)} bar (Ideal ${f(res.pIdealBar, 3)} bar, Z = ${f(res.compressibilityZ, 3)})"
                        } else {
                            "${selectedGas.formula} Real n = ${f(res.nMol, 4)} mol${res.gasMassGrams?.let { " (${f(it, 2)} g)" } ?: ""}, Z = ${f(res.compressibilityZ, 3)}"
                        }
                        onCopy(txt, "Van der Waals result")
                    },
                    modifier = Modifier.testTag("vdw_copy_summary_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Summary", tint = PrimaryPurple)
                }
            }

            // Phase / Supercritical Indicator Pill
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeBg,
                modifier = Modifier.testTag("vdw_phase_badge")
            ) {
                Text(
                    text = "${res.phaseBadge.label} · ${res.phaseNote}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            if (res.multipleRootsWarning) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFFF7ED),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Subcritical region has multiple VdW roots; showing the vapor/gas-phase root (lowest density).",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFC2410C),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (res.mode == VdwSolveMode.PRESSURE) {
                    RealGasStatTile("Ideal P (${pUnit.label})", f(pIdealDisp, if (pIdealDisp >= 100.0) 1 else 2), Modifier.weight(1f))
                } else {
                    RealGasStatTile("Gas Mass (g)", res.gasMassGrams?.let { f(it, 2) } ?: "Custom", Modifier.weight(1f))
                }
                RealGasStatTile("Deviation", String.format(Locale.US, "%+.2f%%", res.percentDeviation), Modifier.weight(1f))
                RealGasStatTile("Factor Z", f(res.compressibilityZ, 3), Modifier.weight(0.9f))
            }

            // Collapsible Step-by-Step Math
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showStepMath = !showStepMath }
                        .padding(vertical = 6.dp)
                        .testTag("vdw_step_math_toggle"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showStepMath) "Hide Step-by-Step Math" else "Show Step-by-Step Math",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryPurple
                    )
                    Icon(
                        imageVector = if (showStepMath) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = PrimaryPurple
                    )
                }
                AnimatedVisibility(visible = showStepMath) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BackgroundLight,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                    ) {
                        Text(
                            text = res.stepByStepMath,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = TextDark,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }

    // Live P–V Isotherm Chart Card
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
                    text = "P–V Isotherm (${f(res.tKelvin, 1)} K)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(color = PrimaryPurple, label = "Real VdW")
                    LegendDot(color = ScienceTeal, label = "Ideal")
                }
            }
            Text(
                text = "Pressure (${state.pressureUnit.label})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            VdwIsothermCanvas(
                result = res,
                volumeUnit = state.volumeUnit,
                pressureUnit = state.pressureUnit
            )
            Text(
                text = "Volume (${state.volumeUnit.label})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 12.dp, height = 3.dp)
                .background(color, RoundedCornerShape(2.dp))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun RealGasStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = BackgroundLight,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun RealGasResetChip(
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
