package com.example.ui.calculators.physical.electro

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
fun RefElectrodesTabContent(
    state: ElectrochemistryUiState,
    viewModel: ElectrochemistryViewModel,
    onCopy: (String, String) -> Unit
) {
    val fromRef = REFERENCE_ELECTRODES.getOrElse(state.fromRefIndex) { REFERENCE_ELECTRODES[0] }
    val toRef = REFERENCE_ELECTRODES.getOrElse(state.toRefIndex) { REFERENCE_ELECTRODES[0] }
    val phFloat = ElectrochemistryEngine.parseDouble(state.refPhText)?.toFloat()?.coerceIn(0f, 14f) ?: 7f

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Potentiostat Reference Converter",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = TextDark
        )
        ElectroResetChip(onClick = viewModel::resetRefElectrodesTab, testTag = "ref_reset_chip")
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
            // Measured Potential with V / mV toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.refPotentialText,
                    onValueChange = viewModel::onRefPotentialChanged,
                    label = { Text("Measured Potential (${state.refPotentialUnit.label})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ref_potential_input")
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .width(120.dp)
                        .testTag("ref_potential_unit_toggle")
                ) {
                    PotentialUnit.entries.forEachIndexed { idx, unit ->
                        SegmentedButton(
                            selected = state.refPotentialUnit == unit,
                            onClick = { viewModel.setRefPotentialUnit(unit) },
                            shape = SegmentedButtonDefaults.itemShape(idx, PotentialUnit.entries.size),
                            label = { Text(unit.label, maxLines = 1) }
                        )
                    }
                }
            }

            // From Reference Dropdown
            RefElectrodeDropdown(
                title = "From Reference Electrode",
                selected = fromRef,
                accentColor = Color(0xFF4F46E5),
                onSelectIndex = viewModel::setFromRefIndex,
                testTag = "ref_from_dropdown"
            )

            // Compact Swap Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                OutlinedButton(
                    onClick = viewModel::swapRefElectrodes,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("ref_swap_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapVert,
                        contentDescription = "Swap Reference Electrodes",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Swap", maxLines = 1)
                }
            }

            // To Reference Dropdown
            RefElectrodeDropdown(
                title = "To Reference Electrode",
                selected = toRef,
                accentColor = ScienceTeal,
                onSelectIndex = viewModel::setToRefIndex,
                testTag = "ref_to_dropdown"
            )

            if (fromRef.isCustom || toRef.isCustom) {
                OutlinedTextField(
                    value = state.customRefOffsetText,
                    onValueChange = viewModel::onCustomRefOffsetChanged,
                    label = { Text("Custom Offset (V vs. SHE)") },
                    placeholder = { Text("e.g., +0.197 or -0.350") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ref_custom_offset_input")
                )
            }

            HorizontalDivider(color = BackgroundLight)

            // Solution pH field + smooth slider
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.refPhText,
                        onValueChange = viewModel::onRefPhChanged,
                        label = { Text("Solution pH (0–14)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ref_ph_input")
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (fromRef.isRhe || toRef.isRhe) ScienceTeal.copy(alpha = 0.12f) else BackgroundLight
                    ) {
                        Text(
                            text = if (fromRef.isRhe || toRef.isRhe) "RHE active" else "For RHE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (fromRef.isRhe || toRef.isRhe) ScienceTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                Slider(
                    value = phFloat,
                    onValueChange = viewModel::onRefPhSliderChanged,
                    valueRange = 0f..14f,
                    colors = SliderDefaults.colors(
                        thumbColor = ScienceTeal,
                        activeTrackColor = ScienceTeal
                    ),
                    modifier = Modifier.testTag("ref_ph_slider")
                )
            }

            // Temperature (°C / K)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.refTempText,
                    onValueChange = viewModel::onRefTempChanged,
                    label = { Text("Temperature (${state.refTempUnit.label})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ref_temp_input")
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .width(120.dp)
                        .testTag("ref_temp_unit_toggle")
                ) {
                    ElectroTempUnit.entries.forEachIndexed { idx, unit ->
                        SegmentedButton(
                            selected = state.refTempUnit == unit,
                            onClick = { viewModel.setRefTempUnit(unit) },
                            shape = SegmentedButtonDefaults.itemShape(idx, ElectroTempUnit.entries.size),
                            label = { Text(unit.label, maxLines = 1) }
                        )
                    }
                }
            }
        }
    }

    val res = state.refConversionResult
    if (res == null) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = state.refError ?: "Enter valid inputs to convert potential.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF991B1B),
                modifier = Modifier.padding(16.dp)
            )
        }
        return
    }

    // Hero Conversion Result Card + Visual Potential Scale
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, ScienceTeal.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ref_result_card")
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
                        text = "Converted Potential vs. ${res.toRef.shortLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${FaradayAndRefEngine.formatSignedV(res.convertedPotentialV, 3)} vs. ${res.toRef.shortLabel}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = ScienceTeal
                    )
                    Text(
                        text = "${FaradayAndRefEngine.formatSignedMv(res.convertedPotentialMv, 1)}  ·  ${FaradayAndRefEngine.formatSignedV(res.potentialVsSheV, 3)} vs. SHE",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        val txt = "${FaradayAndRefEngine.formatSignedV(res.convertedPotentialV, 3)} vs. ${res.toRef.label} (${FaradayAndRefEngine.formatSignedMv(res.convertedPotentialMv, 1)})"
                        onCopy(txt, "Converted potential")
                    },
                    modifier = Modifier.testTag("ref_copy_result_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy Converted Potential",
                        tint = PrimaryPurple
                    )
                }
            }

            // Formula applied badge
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = BackgroundLight,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = res.formulaApplied,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.SemiBold,
                        color = TextDark
                    )
                    Text(
                        text = "Nernst slope at ${ElectrochemistryEngine.formatFixed(res.tempK - 273.15, 1)} °C: ${ElectrochemistryEngine.formatFixed(res.nernstSlopeV * 1000.0, 2)} mV/pH",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Potential Scale (V vs. SHE, pH ${ElectrochemistryEngine.formatFixed(res.pH, 1)})",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextDark
            )
            PotentialScaleCanvas(result = res)
            Text(
                text = "← More Reducing (Negative)        More Oxidizing (Positive) →",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // Convert-All Quick Table Card
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ref_quick_table_card")
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Convert-All Quick Table",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Text(
                    text = "Tap row to copy",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            res.quickTable.forEachIndexed { idx, row ->
                val isTarget = row.electrode.id == res.toRef.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val text = "${FaradayAndRefEngine.formatSignedV(row.potentialV, 3)} vs. ${row.electrode.shortLabel}"
                            onCopy(text, "vs. ${row.electrode.shortLabel}")
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("ref_quick_row_${row.electrode.id}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (row.electrode.isRhe) {
                                "vs. RHE (pH ${ElectrochemistryEngine.formatFixed(res.pH, 1)})"
                            } else {
                                "vs. ${row.electrode.shortLabel}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isTarget) FontWeight.Bold else FontWeight.Medium,
                            color = if (isTarget) ScienceTeal else TextDark
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = FaradayAndRefEngine.formatSignedV(row.potentialV, 3),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = FontWeight.Bold,
                            color = if (isTarget) ScienceEmerald else TextDark
                        )
                        Text(
                            text = FaradayAndRefEngine.formatSignedMv(row.potentialMv, 1),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.widthIn(min = 72.dp),
                            textAlign = TextAlign.End
                        )
                    }
                }
                if (idx < res.quickTable.lastIndex) {
                    HorizontalDivider(
                        color = BackgroundLight,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RefElectrodeDropdown(
    title: String,
    selected: ReferenceElectrode,
    accentColor: Color,
    onSelectIndex: (Int) -> Unit,
    testTag: String
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = accentColor
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { expanded = true },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selected.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val offsetLabel = when {
                        selected.isRhe -> "pH-dep."
                        selected.isCustom -> "custom"
                        else -> String.format(Locale.US, "%+.3f V", selected.offsetVsSheV)
                    }
                    Text(
                        text = offsetLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextDark)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.widthIn(max = 340.dp)
            ) {
                REFERENCE_ELECTRODES.forEachIndexed { idx, ref ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ref.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                val offText = when {
                                    ref.isRhe -> "−0.059×pH"
                                    ref.isCustom -> "editable"
                                    else -> String.format(Locale.US, "%+.3f V", ref.offsetVsSheV)
                                }
                                Text(
                                    text = offText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        },
                        onClick = {
                            onSelectIndex(idx)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
