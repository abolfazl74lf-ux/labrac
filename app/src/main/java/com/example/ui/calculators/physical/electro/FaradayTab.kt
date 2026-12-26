package com.example.ui.calculators.physical.electro

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FaradayTabContent(
    state: ElectrochemistryUiState,
    viewModel: ElectrochemistryViewModel,
    onCopy: (String, String) -> Unit
) {
    var showStepMath by remember { mutableStateOf(false) }
    val selectedSpecies = FARADAY_SPECIES_PRESETS.getOrElse(state.selectedSpeciesIndex) {
        FARADAY_SPECIES_PRESETS[0]
    }

    // Solve-For Mode Chips + Reset chip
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
            FaradaySolveMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.faradaySolveMode == mode,
                    onClick = { viewModel.setFaradaySolveMode(mode) },
                    label = { Text(mode.label, maxLines = 1) },
                    modifier = Modifier.testTag("faraday_mode_${mode.name.lowercase()}")
                )
            }
        }
        ElectroResetChip(onClick = viewModel::resetFaradayTab, testTag = "faraday_reset_chip")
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
                    text = "Species & Electrodeposition",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                if (!selectedSpecies.isCustom) {
                    Text(
                        text = if (selectedSpecies.isGas) {
                            "Gas · n=${selectedSpecies.electrons}"
                        } else {
                            "n=${selectedSpecies.electrons} · ${ElectrochemistryEngine.formatFixed(selectedSpecies.densityGCm3, 2)} g/cm³"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryPurple
                    )
                }
            }

            // Species Quick Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FARADAY_SPECIES_PRESETS.forEachIndexed { idx, species ->
                    FilterChip(
                        selected = state.selectedSpeciesIndex == idx,
                        onClick = { viewModel.selectFaradaySpecies(idx) },
                        label = { Text(species.chipLabel, maxLines = 1) },
                        modifier = Modifier.testTag("faraday_species_${species.id}")
                    )
                }
            }

            // Molar Mass, n, and Density
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = state.metalMolarMassText,
                    onValueChange = viewModel::onMetalMolarMassChanged,
                    label = { Text("M (g/mol)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.1f)
                        .testTag("faraday_molar_mass_input")
                )
                OutlinedTextField(
                    value = state.metalElectronsText,
                    onValueChange = viewModel::onMetalElectronsChanged,
                    label = { Text("n (e⁻)", maxLines = 1) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.75f)
                        .testTag("faraday_electrons_input")
                )
                if (!selectedSpecies.isGas) {
                    OutlinedTextField(
                        value = state.metalDensityText,
                        onValueChange = viewModel::onMetalDensityChanged,
                        label = { Text("ρ (g/cm³)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.05f)
                            .testTag("faraday_density_input")
                    )
                }
            }

            // Primary dynamic inputs with flexible unit toggles
            if (state.faradaySolveMode != FaradaySolveMode.CURRENT_REQUIRED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.currentText,
                        onValueChange = viewModel::onCurrentChanged,
                        label = { Text("Current I (${state.currentUnit.label})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("faraday_current_input")
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .width(120.dp)
                            .testTag("faraday_current_unit_toggle")
                    ) {
                        CurrentUnit.entries.forEachIndexed { idx, unit ->
                            SegmentedButton(
                                selected = state.currentUnit == unit,
                                onClick = { viewModel.setCurrentUnit(unit) },
                                shape = SegmentedButtonDefaults.itemShape(idx, CurrentUnit.entries.size),
                                label = { Text(unit.label, maxLines = 1) }
                            )
                        }
                    }
                }
            }

            if (state.faradaySolveMode != FaradaySolveMode.TIME_REQUIRED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.timeText,
                        onValueChange = viewModel::onTimeChanged,
                        label = { Text("Time t (${state.timeUnit.label})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("faraday_time_input")
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .width(156.dp)
                            .testTag("faraday_time_unit_toggle")
                    ) {
                        TimeUnit.entries.forEachIndexed { idx, unit ->
                            SegmentedButton(
                                selected = state.timeUnit == unit,
                                onClick = { viewModel.setTimeUnit(unit) },
                                shape = SegmentedButtonDefaults.itemShape(idx, TimeUnit.entries.size),
                                label = { Text(unit.label, maxLines = 1) }
                            )
                        }
                    }
                }
            }

            if (state.faradaySolveMode != FaradaySolveMode.MASS_THICKNESS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.targetMassText,
                        onValueChange = viewModel::onTargetMassChanged,
                        label = { Text("Target Mass (${state.massUnit.label})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("faraday_mass_input")
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .width(120.dp)
                            .testTag("faraday_mass_unit_toggle")
                    ) {
                        MassUnit.entries.forEachIndexed { idx, unit ->
                            SegmentedButton(
                                selected = state.massUnit == unit,
                                onClick = { viewModel.setMassUnit(unit) },
                                shape = SegmentedButtonDefaults.itemShape(idx, MassUnit.entries.size),
                                label = { Text(unit.label, maxLines = 1) }
                            )
                        }
                    }
                }
            }

            // Wet-Lab Parameters: Faradaic Efficiency & Electrode Area
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = state.faradayEfficiencyText,
                    onValueChange = viewModel::onFaradayEfficiencyChanged,
                    label = { Text("Efficiency η (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("faraday_efficiency_input")
                )
                OutlinedTextField(
                    value = state.electrodeAreaText,
                    onValueChange = viewModel::onElectrodeAreaChanged,
                    label = { Text("Area A (cm²)") },
                    placeholder = { Text("Optional") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("faraday_area_input")
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "η presets:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                listOf("100", "95", "80", "20").forEach { pct ->
                    SuggestionChip(
                        onClick = { viewModel.onFaradayEfficiencyChanged(pct) },
                        label = { Text("$pct%", maxLines = 1) },
                        modifier = Modifier.testTag("faraday_eff_preset_$pct")
                    )
                }
            }
        }
    }

    val res = state.faradayResult
    if (res == null) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = state.faradayError ?: "Enter valid parameters to compute electrolysis results.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF991B1B),
                modifier = Modifier.padding(16.dp)
            )
        }
        return
    }

    val f = ElectrochemistryEngine::formatFixed
    val (heroLabel, heroValue, heroSub) = when (res.mode) {
        FaradaySolveMode.MASS_THICKNESS -> Triple(
            if (selectedSpecies.isGas) "Gas Evolved (${selectedSpecies.symbol})" else "Deposited Mass (${selectedSpecies.symbol})",
            "${f(res.massGrams * 1000.0, if (res.massGrams < 0.01) 3 else 2)} mg",
            "${f(res.massGrams, 4)} g"
        )
        FaradaySolveMode.TIME_REQUIRED -> Triple(
            "Time Required",
            when {
                res.timeSeconds < 60.0 -> "${f(res.timeSeconds, 1)} s"
                res.timeSeconds < 3600.0 -> "${f(res.timeSeconds / 60.0, 2)} min"
                else -> "${f(res.timeSeconds / 3600.0, 2)} h"
            },
            "${f(res.timeSeconds, 1)} s · ${f(res.timeSeconds / 60.0, 2)} min · ${f(res.timeSeconds / 3600.0, 3)} h"
        )
        FaradaySolveMode.CURRENT_REQUIRED -> Triple(
            "Current Required",
            if (res.currentAmps < 1.0) "${f(res.currentAmps * 1000.0, 2)} mA" else "${f(res.currentAmps, 3)} A",
            "${f(res.currentAmps, 4)} A · ${f(res.currentAmps * 1000.0, 1)} mA"
        )
    }

    val accent = if (selectedSpecies.isGas) ScienceTeal else ScienceEmerald

    // Decluttered Results Card (single header copy button + collapsible math)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("faraday_result_card")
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
                        text = heroLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = heroValue,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = heroSub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { onCopy(viewModel.buildShareSummary(), "Faraday results") },
                    modifier = Modifier.testTag("faraday_copy_summary_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy Faraday Results",
                        tint = PrimaryPurple
                    )
                }
            }

            // Highlight Film Thickness or STP Gas Volume + Current Density
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedSpecies.isGas) {
                    ElectroStatTile(
                        label = "STP Gas (0 °C)",
                        value = res.stpGasVolumeMl?.let { "${f(it, if (it < 10.0) 2 else 1)} mL" } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    ElectroStatTile(
                        label = "Film Thickness",
                        value = res.formattedThickness(),
                        modifier = Modifier.weight(1f)
                    )
                }
                ElectroStatTile(
                    label = "Current Density",
                    value = res.currentDensityMaCm2?.let { "${f(it, if (it < 10.0) 2 else 1)} mA/cm²" } ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ElectroStatTile(
                    label = "Charge Q (C)",
                    value = if (res.chargeCoulombs >= 1000.0) f(res.chargeCoulombs, 0) else f(res.chargeCoulombs, 2),
                    modifier = Modifier.weight(1f)
                )
                ElectroStatTile(
                    label = "Charge (mAh)",
                    value = if (res.chargeMah >= 100.0) f(res.chargeMah, 1) else f(res.chargeMah, 2),
                    modifier = Modifier.weight(1f)
                )
                ElectroStatTile(
                    label = "Moles (mmol)",
                    value = f(res.molesDeposited * 1000.0, if (res.molesDeposited * 1000.0 < 10.0) 3 else 2),
                    modifier = Modifier.weight(1f)
                )
            }

            if (res.efficiencyPercent < 99.99) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = PrimaryPurple.copy(alpha = 0.08f)
                ) {
                    Text(
                        text = "Adjusted for η = ${f(res.efficiencyPercent, 1)}% Faradaic efficiency (${f(res.molesElectrons * 1000.0, 2)} mmol e⁻ total passed)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryPurple,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            ElectroCollapsibleMath(
                expanded = showStepMath,
                onToggle = { showStepMath = !showStepMath },
                mathText = res.stepByStepMath,
                testTag = "faraday_step_math_toggle"
            )
        }
    }
}
