package com.example.ui.calculators.molarmassgas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GasUnitDropdownField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    selectedUnit: String,
    units: List<String>,
    onUnitSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    testTagPrefix: String = label.lowercase().replace(" ", "_")
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            placeholder = placeholder?.let { p -> { Text(p) } },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .testTag("${testTagPrefix}_input")
        )

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.width(114.dp)
        ) {
            OutlinedTextField(
                value = selectedUnit,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                label = { Text("Unit", maxLines = 1) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .testTag("${testTagPrefix}_unit")
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                units.forEach { unit ->
                    DropdownMenuItem(
                        text = { Text(unit, maxLines = 1) },
                        onClick = {
                            onUnitSelected(unit)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConditionPresetsRow(
    onSelectPreset: (GasConditionPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Quick Conditions",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GasConditionPreset.entries.forEach { preset ->
                FilterChip(
                    selected = false,
                    onClick = { onSelectPreset(preset) },
                    label = {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdealDumasSection(
    state: GasMolarMassUiState,
    viewModel: MolarMassGasViewModel
) {
    var correctionsExpanded by remember { mutableStateOf(state.collectedOverWater || state.realGasEnabled) }
    val tempK = state.tempInput.replace(",", "").replace("−", "-").toDoubleOrNull()?.let {
        state.tempUnit.toKelvin(it)
    }
    val tempC = tempK?.minus(273.15)
    val previewPH2O = if (state.collectedOverWater && tempC != null && tempK > 0.0) {
        GasMolarMassEngine.waterVaporPressureMmHg(tempC)
    } else null

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            DumasInputStyle.entries.forEachIndexed { index, style ->
                SegmentedButton(
                    selected = state.inputStyle == style,
                    onClick = { viewModel.updateState { it.copy(inputStyle = style) } },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = DumasInputStyle.entries.size),
                    modifier = Modifier.testTag("dumas_style_${style.name.lowercase()}")
                ) {
                    Text(
                        text = style.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        if (state.inputStyle == DumasInputStyle.MASS_VOLUME) {
            GasUnitDropdownField(
                label = "Mass (m)",
                value = state.massInput,
                onValueChange = { v -> viewModel.updateState { it.copy(massInput = v) } },
                selectedUnit = state.massUnit.label,
                units = MassUnit.entries.map { it.label },
                onUnitSelected = { lbl ->
                    viewModel.updateState { it.copy(massUnit = MassUnit.entries.first { u -> u.label == lbl }) }
                },
                placeholder = "e.g. 1.80",
                testTagPrefix = "gas_mass"
            )

            GasUnitDropdownField(
                label = "Volume (V)",
                value = state.volInput,
                onValueChange = { v -> viewModel.updateState { it.copy(volInput = v) } },
                selectedUnit = state.volUnit.label,
                units = GasVolUnit.entries.map { it.label },
                onUnitSelected = { lbl ->
                    viewModel.updateState { it.copy(volUnit = GasVolUnit.entries.first { u -> u.label == lbl }) }
                },
                placeholder = "e.g. 1.00",
                testTagPrefix = "gas_volume"
            )
        } else {
            GasUnitDropdownField(
                label = "Density (ρ)",
                value = state.densityInput,
                onValueChange = { v -> viewModel.updateState { it.copy(densityInput = v) } },
                selectedUnit = state.densityUnit.label,
                units = GasDensityUnit.entries.map { it.label },
                onUnitSelected = { lbl ->
                    viewModel.updateState { it.copy(densityUnit = GasDensityUnit.entries.first { u -> u.label == lbl }) }
                },
                placeholder = "e.g. 1.80",
                testTagPrefix = "gas_density"
            )
        }

        GasUnitDropdownField(
            label = "Pressure (P)",
            value = state.pressureInput,
            onValueChange = { v -> viewModel.updateState { it.copy(pressureInput = v) } },
            selectedUnit = state.pressureUnit.label,
            units = PressureUnit.entries.map { it.label },
            onUnitSelected = { lbl ->
                viewModel.updateState { it.copy(pressureUnit = PressureUnit.entries.first { u -> u.label == lbl }) }
            },
            placeholder = "e.g. 1.0",
            testTagPrefix = "gas_pressure"
        )

        GasUnitDropdownField(
            label = "Temperature (T)",
            value = state.tempInput,
            onValueChange = { v -> viewModel.updateState { it.copy(tempInput = v) } },
            selectedUnit = state.tempUnit.label,
            units = GasTempUnit.entries.map { it.label },
            onUnitSelected = { lbl ->
                viewModel.updateState { it.copy(tempUnit = GasTempUnit.entries.first { u -> u.label == lbl }) }
            },
            placeholder = "e.g. 25",
            testTagPrefix = "gas_temp"
        )

        ConditionPresetsRow(onSelectPreset = { viewModel.applyConditionPreset(it) })

        // Real-Lab Corrections Card (Expandable)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { correctionsExpanded = !correctionsExpanded },
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("toggle_real_lab_corrections")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Real-Lab Corrections",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val activeCount = listOf(state.collectedOverWater, state.realGasEnabled).count { it }
                                Text(
                                    text = if (activeCount == 0) {
                                        "Wet-gas P_H₂O & compressibility Z (optional)"
                                    } else {
                                        "$activeCount correction${if (activeCount > 1) "s" else ""} active"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (activeCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = if (correctionsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (correctionsExpanded) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                AnimatedVisibility(visible = correctionsExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WaterDrop,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Collected Over Water (Subtract P_H₂O)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    text = if (previewPH2O != null) {
                                        "Subtracting P_H₂O = ${fmtFixed(previewPH2O, 2)} mmHg (${fmtFixed(previewPH2O / MMHG_PER_ATM, 5)} atm) at ${fmtFixed(tempC ?: 0.0, 1)} °C"
                                    } else {
                                        "Uses Antoine equation (valid 1–100 °C)"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.collectedOverWater,
                                onCheckedChange = { checked -> viewModel.updateState { it.copy(collectedOverWater = checked) } },
                                modifier = Modifier.testTag("switch_collected_over_water")
                            )
                        }

                        if (state.collectedOverWater && tempC != null && (tempC < 1.0 || tempC > 100.0)) {
                            Text(
                                text = "Note: Antoine water vapor constants are most accurate between 1 °C and 100 °C.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Real Gas Correction (Z)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Applies compressibility factor Z (ideal = 1.000)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.realGasEnabled,
                                onCheckedChange = { checked -> viewModel.updateState { it.copy(realGasEnabled = checked) } },
                                modifier = Modifier.testTag("switch_real_gas_z")
                            )
                        }

                        AnimatedVisibility(visible = state.realGasEnabled) {
                            OutlinedTextField(
                                value = state.zFactorInput,
                                onValueChange = { z -> viewModel.updateState { it.copy(zFactorInput = z) } },
                                label = { Text("Compressibility Factor (Z)") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gas_z_factor_input")
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrahamsLawSection(
    state: GasMolarMassUiState,
    viewModel: MolarMassGasViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            GrahamMeasureMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.grahamMeasureMode == mode,
                    onClick = { viewModel.updateState { it.copy(grahamMeasureMode = mode) } },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = GrahamMeasureMode.entries.size),
                    modifier = Modifier.testTag("graham_mode_${mode.name.lowercase()}")
                ) {
                    Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Reference Gas (M₁)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GrahamRefGas.entries.forEach { gas ->
                    FilterChip(
                        selected = state.grahamRefGas == gas,
                        onClick = { viewModel.updateState { it.copy(grahamRefGas = gas) } },
                        label = {
                            Text(
                                text = gas.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        AnimatedVisibility(visible = state.grahamRefGas == GrahamRefGas.CUSTOM) {
            OutlinedTextField(
                value = state.grahamCustomRefMass,
                onValueChange = { v -> viewModel.updateState { it.copy(grahamCustomRefMass = v) } },
                label = { Text("Custom Reference M₁ (g/mol)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("graham_custom_m1_input")
            )
        }

        if (state.grahamMeasureMode == GrahamMeasureMode.TIME) {
            GasUnitDropdownField(
                label = "Reference Gas Time (t₁)",
                value = state.grahamRefValue,
                onValueChange = { v -> viewModel.updateState { it.copy(grahamRefValue = v) } },
                selectedUnit = state.grahamTimeUnit.label,
                units = TimeUnit.entries.map { it.label },
                onUnitSelected = { lbl ->
                    viewModel.updateState { it.copy(grahamTimeUnit = TimeUnit.entries.first { u -> u.label == lbl }) }
                },
                placeholder = "e.g. 42.0",
                testTagPrefix = "graham_ref_time"
            )
            OutlinedTextField(
                value = state.grahamUnknownValue,
                onValueChange = { v -> viewModel.updateState { it.copy(grahamUnknownValue = v) } },
                label = { Text("Unknown Gas Time (t₂, ${state.grahamTimeUnit.label})") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("graham_unknown_time_input")
            )
        } else {
            OutlinedTextField(
                value = state.grahamRefValue,
                onValueChange = { v -> viewModel.updateState { it.copy(grahamRefValue = v) } },
                label = { Text("Reference Gas Rate (r₁, any same unit)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("graham_ref_rate_input")
            )
            OutlinedTextField(
                value = state.grahamUnknownValue,
                onValueChange = { v -> viewModel.updateState { it.copy(grahamUnknownValue = v) } },
                label = { Text("Unknown Gas Rate (r₂, same unit as r₁)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("graham_unknown_rate_input")
            )
        }
    }
}

@Composable
fun GasMixtureSection(
    state: GasMolarMassUiState,
    viewModel: MolarMassGasViewModel
) {
    val totalPct = state.mixtureComponents.sumOf {
        it.fractionInput.replace(",", "").toDoubleOrNull() ?: 0.0
    }
    val sumOk = abs(totalPct - 100.0) <= 0.05

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Lab Mixture Presets",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GasMixturePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.applyMixturePreset(preset) },
                        label = { Text(preset.label, maxLines = 1, softWrap = false) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Components (Mole % / Volume %)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (sumOk) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.tertiaryContainer
                }
            ) {
                Text(
                    text = "Σ = ${fmtFixed(totalPct, 2)}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = if (sumOk) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        state.mixtureComponents.forEach { comp ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = comp.name,
                            onValueChange = { viewModel.updateMixtureComponent(comp.id, name = it) },
                            label = { Text("Gas") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.removeMixtureComponent(comp.id) },
                            enabled = state.mixtureComponents.size > 1
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Remove component",
                                tint = if (state.mixtureComponents.size > 1) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = comp.molarMassInput,
                            onValueChange = { viewModel.updateMixtureComponent(comp.id, molarMass = it) },
                            label = { Text("M (g/mol)") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = comp.fractionInput,
                            onValueChange = { viewModel.updateMixtureComponent(comp.id, fraction = it) },
                            label = { Text("Mole % (yᵢ)") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = { viewModel.addMixtureComponent() },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("add_mixture_gas_button")
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add Gas Component")
        }

        GasUnitDropdownField(
            label = "Mixture Pressure (P)",
            value = state.mixturePressureInput,
            onValueChange = { v -> viewModel.updateState { it.copy(mixturePressureInput = v) } },
            selectedUnit = state.mixturePressureUnit.label,
            units = PressureUnit.entries.map { it.label },
            onUnitSelected = { lbl ->
                viewModel.updateState { it.copy(mixturePressureUnit = PressureUnit.entries.first { u -> u.label == lbl }) }
            },
            testTagPrefix = "mix_pressure"
        )

        GasUnitDropdownField(
            label = "Mixture Temperature (T)",
            value = state.mixtureTempInput,
            onValueChange = { v -> viewModel.updateState { it.copy(mixtureTempInput = v) } },
            selectedUnit = state.mixtureTempUnit.label,
            units = GasTempUnit.entries.map { it.label },
            onUnitSelected = { lbl ->
                viewModel.updateState { it.copy(mixtureTempUnit = GasTempUnit.entries.first { u -> u.label == lbl }) }
            },
            testTagPrefix = "mix_temp"
        )

        ConditionPresetsRow(onSelectPreset = { viewModel.applyConditionPreset(it) })
    }
}

@Composable
fun GasResultsSuite(
    outcome: GasCalculationOutcome,
    onAddToNotebook: (GasCalculationResult) -> Unit,
    isSavingNote: Boolean
) {
    var stepsExpanded by remember { mutableStateOf(false) }

    when (outcome) {
        is GasCalculationOutcome.Empty -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Science,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Enter gas parameters above to calculate molar mass, derived properties, and likely gas matches.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is GasCalculationOutcome.Warning -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = outcome.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        is GasCalculationOutcome.Success -> {
            val res = outcome.result
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 1. Primary Molar Mass Result Card
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (res.mode) {
                                GasCalcMode.GAS_MIXTURE -> "Average Mixture Molar Mass (M_mix)"
                                else -> "Molar Mass (M)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                        Text(
                            text = "M = ${fmtFixed(res.molarMassGPerMol, 2)} g/mol",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("gas_molar_mass_result")
                        )
                        Text(
                            text = "${fmtFixed(res.molarMassGPerMol, 3)} kg/kmol  •  ${fmtFixed(res.molarMassGPerMol, 3)} Da",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )

                        res.relativeRateRatio?.let { ratio ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "Relative rate r₂/r₁ = ${fmtFixed(ratio, 4)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }

                        if (res.mixtureNormalizedWarning && res.mixtureFractionSumPct != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "Fractions summed to ${fmtFixed(res.mixtureFractionSumPct, 2)}% — normalized to 100%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Smart Candidate Gas Matcher Pills
                        if (res.candidateMatches.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                res.candidateMatches.forEachIndexed { idx, match ->
                                    val sign = if (match.percentError >= 0) "+" else ""
                                    val prefix = if (idx == 0) "Closest match" else "Also close"
                                    val kindTag = if (match.gas.isVolatileLiquid) " (vapor)" else ""
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "$prefix: ${match.gas.formula}$kindTag (${fmtFixed(match.gas.molarMass, 2)} g/mol • Δ $sign${fmtFixed(match.percentError, 2)}%)",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        FilledTonalButton(
                            onClick = { onAddToNotebook(res) },
                            enabled = !isSavingNote,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("add_to_lab_notebook_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isSavingNote) "Saving to Notebook..." else "Add to Lab Notebook",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 2. Derived Gas Properties Grid (Mode 1 & 3)
                res.derivedProperties?.let { props ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Derived Gas Properties",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val molesLabel = props.moles?.let { n ->
                                if (n < 0.1) "${fmtFixed(n * 1000.0, 2)} mmol" else "${fmtFixed(n, 4)} mol"
                            } ?: "—"
                            PropertyMetricTile(
                                title = "Moles (n)",
                                value = molesLabel,
                                subtitle = if (props.moles == null) "Need m & V" else "n = PV / (ZRT)",
                                modifier = Modifier.weight(1f)
                            )
                            PropertyMetricTile(
                                title = "Density (ρ)",
                                value = "${fmtFixed(props.densityGPerL, 3)} g/L",
                                subtitle = "${fmtFixed(props.densityKgPerM3, 3)} kg/m³",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PropertyMetricTile(
                                title = "Molar Volume (Vₘ)",
                                value = "${fmtFixed(props.molarVolumeLPerMol, 2)} L/mol",
                                subtitle = "At entered T, P",
                                modifier = Modifier.weight(1f)
                            )
                            PropertyMetricTile(
                                title = "RMS Speed (v_rms)",
                                value = "${fmtFixed(props.vRmsMetersPerSec, 0)} m/s",
                                subtitle = "√(3RT / M)",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Specific Gravity vs Air + Safety Buoyancy Badge
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Specific Gravity vs Air",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${fmtFixed(props.specificGravityVsAir, 3)}  (M / 28.965)",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (props.isLighterThanAir) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (props.isLighterThanAir) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                            contentDescription = null,
                                            tint = if (props.isLighterThanAir) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            },
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (props.isLighterThanAir) "Lighter than air ↑" else "Heavier than air ↓",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (props.isLighterThanAir) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Mixture Mass Fraction Breakdown (Mode 3)
                if (res.mixtureBreakdown.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Component Fractions",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            res.mixtureBreakdown.forEach { b ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${b.name} (${fmtFixed(b.molarMass, 2)} g/mol)",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "y ${fmtFixed(b.normalizedMoleFractionPct, 2)}%  •  w ${fmtFixed(b.massFractionPct, 2)}%",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Expandable Step-by-Step Formula & Conversions Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { stepsExpanded = !stepsExpanded },
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("toggle_step_by_step")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Step-by-Step Formula & Conversions",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = if (stepsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (stepsExpanded) "Collapse" else "Expand",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        AnimatedVisibility(visible = stepsExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(modifier = Modifier.height(2.dp))
                                res.stepByStepLines.forEach { line ->
                                    Text(
                                        text = "• $line",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (res.equationLine.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = res.equationLine,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PropertyMetricTile(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
