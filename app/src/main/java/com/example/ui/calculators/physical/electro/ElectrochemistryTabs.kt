package com.example.ui.calculators.physical.electro

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

// --- TAB 1: NERNST EQ ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NernstTabContent(
    state: ElectrochemistryUiState,
    viewModel: ElectrochemistryViewModel,
    onCopy: (String, String) -> Unit
) {
    var showStepMath by remember { mutableStateOf(false) }

    // Top Q input mode toggle + Reset chip
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .weight(1f)
                .testTag("nernst_q_mode_toggle")
        ) {
            QInputMode.entries.forEachIndexed { idx, mode ->
                SegmentedButton(
                    selected = state.qInputMode == mode,
                    onClick = { viewModel.setQInputMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(idx, QInputMode.entries.size),
                    label = {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("nernst_q_mode_${mode.name.lowercase()}")
                )
            }
        }
        ElectroResetChip(onClick = viewModel::resetNernstTab, testTag = "nernst_reset_chip")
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
                text = "Nernst Non-Standard Parameters",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.standardE0Text,
                    onValueChange = viewModel::onStandardE0Changed,
                    label = { Text("E°cell (V)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nernst_e0_input")
                )
                OutlinedTextField(
                    value = state.electronsTransferredText,
                    onValueChange = viewModel::onElectronsTransferredChanged,
                    label = { Text("Electrons (n)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("nernst_n_input")
                )
            }

            // Temperature input with K / °C toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.nernstTempText,
                    onValueChange = viewModel::onNernstTempChanged,
                    label = { Text("Temperature (${state.tempUnit.label})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nernst_temp_input")
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .width(120.dp)
                        .testTag("nernst_temp_unit_toggle")
                ) {
                    ElectroTempUnit.entries.forEachIndexed { idx, unit ->
                        SegmentedButton(
                            selected = state.tempUnit == unit,
                            onClick = { viewModel.setTempUnit(unit) },
                            shape = SegmentedButtonDefaults.itemShape(idx, ElectroTempUnit.entries.size),
                            label = { Text(unit.label, maxLines = 1) }
                        )
                    }
                }
            }

            if (state.qInputMode == QInputMode.DIRECT_Q) {
                OutlinedTextField(
                    value = state.reactionQuotientQText,
                    onValueChange = viewModel::onReactionQuotientQChanged,
                    label = { Text("Reaction Quotient Q") },
                    placeholder = { Text("e.g., 0.01 or 1e-4") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nernst_q_input")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("1e-4", "0.01", "1", "100").forEach { presetQ ->
                        SuggestionChip(
                            onClick = { viewModel.onReactionQuotientQChanged(presetQ) },
                            label = { Text("Q = $presetQ", maxLines = 1) },
                            modifier = Modifier.testTag("nernst_q_preset_$presetQ")
                        )
                    }
                }
            } else {
                Text(
                    text = "Q = [Products]ᵃ / [Reactants]ᵇ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.prodConcText,
                        onValueChange = viewModel::onProdConcChanged,
                        label = { Text("[Prod]") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("nernst_prod_conc_input")
                    )
                    OutlinedTextField(
                        value = state.prodCoeffText,
                        onValueChange = viewModel::onProdCoeffChanged,
                        label = { Text("exp a") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(0.7f)
                            .testTag("nernst_prod_exp_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.reactConcText,
                        onValueChange = viewModel::onReactConcChanged,
                        label = { Text("[React]") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("nernst_react_conc_input")
                    )
                    OutlinedTextField(
                        value = state.reactCoeffText,
                        onValueChange = viewModel::onReactCoeffChanged,
                        label = { Text("exp b") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(0.7f)
                            .testTag("nernst_react_exp_input")
                    )
                }
                state.nernstResult?.let { r ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PrimaryPurple.copy(alpha = 0.08f)
                    ) {
                        Text(
                            text = "Computed Q = ${ElectrochemistryEngine.formatScientific(r.q)}  (log₁₀ Q = ${ElectrochemistryEngine.formatFixed(r.log10Q, 3)})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryPurple,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }

    val res = state.nernstResult
    if (res == null) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = state.nernstError ?: "Enter valid inputs to calculate E_cell.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF991B1B),
                modifier = Modifier.padding(16.dp)
            )
        }
        return
    }

    val (badgeBg, badgeFg) = when (res.status) {
        CellOperationStatus.GALVANIC -> Color(0xFFDCFCE7) to ScienceEmerald
        CellOperationStatus.ELECTROLYTIC -> Color(0xFFFFEDD5) to Color(0xFFC2410C)
        CellOperationStatus.EQUILIBRIUM -> Color(0xFFEDE9FE) to PrimaryPurple
    }

    // Decluttered Results Card (single copy icon on header)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, badgeFg.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nernst_result_card")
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
                        text = "Cell Potential (E_cell)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${ElectrochemistryEngine.formatFixed(res.eCell, 4)} V",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg
                    )
                }
                IconButton(
                    onClick = {
                        val summary = "E_cell = ${ElectrochemistryEngine.formatFixed(res.eCell, 4)} V | ΔG = ${ElectrochemistryEngine.formatFixed(res.deltaGKj, 2)} kJ/mol | Keq ≈ ${res.keqFormatted}"
                        onCopy(summary, "Nernst results")
                    },
                    modifier = Modifier.testTag("nernst_copy_summary_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Nernst Results", tint = PrimaryPurple)
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeBg,
                modifier = Modifier.testTag("nernst_status_badge")
            ) {
                Text(
                    text = res.status.badgeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ElectroStatTile(
                    label = "ΔG (kJ/mol)",
                    value = ElectrochemistryEngine.formatFixed(res.deltaGKj, 1),
                    modifier = Modifier.weight(1f)
                )
                ElectroStatTile(
                    label = "ΔG (kcal/mol)",
                    value = ElectrochemistryEngine.formatFixed(res.deltaGKcal, 1),
                    modifier = Modifier.weight(1f)
                )
                ElectroStatTile(
                    label = "ΔG° (kJ/mol)",
                    value = ElectrochemistryEngine.formatFixed(res.deltaG0Kj, 1),
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = BackgroundLight,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Equilibrium Constant (Kₑq)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = res.keqFormatted,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple
                    )
                }
            }

            ElectroCollapsibleMath(
                expanded = showStepMath,
                onToggle = { showStepMath = !showStepMath },
                mathText = res.stepByStepMath,
                testTag = "nernst_step_math_toggle"
            )
        }
    }

    // Live Interactive Nernst Plot Card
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
                    text = "E_cell vs. log₁₀(Q)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Text(
                    text = "Slope ${ElectrochemistryEngine.formatFixed(res.slopePerDecadeV * 1000.0, 2)} mV/dec",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryPurple
                )
            }
            Text(
                text = "Cell Potential E_cell (V)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NernstPlotCanvas(result = res)
            Text(
                text = "log₁₀(Q)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// --- TAB 2: CELL BUILDER ---

@Composable
fun CellBuilderTabContent(
    state: ElectrochemistryUiState,
    viewModel: ElectrochemistryViewModel,
    onSendToNernst: () -> Unit
) {
    val cathode = STANDARD_HALF_CELLS.getOrElse(state.cathodeIndex) { STANDARD_HALF_CELLS[0] }
    val anode = STANDARD_HALF_CELLS.getOrElse(state.anodeIndex) { STANDARD_HALF_CELLS[0] }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Standard Reduction Library (25 °C)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = TextDark
        )
        ElectroResetChip(onClick = viewModel::resetCellBuilderTab, testTag = "cell_builder_reset_chip")
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HalfCellDropdownSelector(
                title = "Cathode (Reduction Half-Reaction)",
                selected = cathode,
                accentColor = ScienceEmerald,
                onSelectIndex = viewModel::setCathodeIndex,
                testTag = "cathode_selector_button"
            )

            // Centered Swap (⇅) Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                OutlinedButton(
                    onClick = viewModel::swapElectrodes,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("swap_electrodes_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapVert,
                        contentDescription = "Swap Cathode and Anode",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Swap Polarity", maxLines = 1)
                }
            }

            HalfCellDropdownSelector(
                title = "Anode (Oxidation Half-Reaction)",
                selected = anode,
                accentColor = Color(0xFFC2410C),
                onSelectIndex = viewModel::setAnodeIndex,
                testTag = "anode_selector_button"
            )
        }
    }

    val built = state.builtCellResult ?: return
    val (badgeBg, badgeFg) = when (built.status) {
        CellOperationStatus.GALVANIC -> Color(0xFFDCFCE7) to ScienceEmerald
        CellOperationStatus.ELECTROLYTIC -> Color(0xFFFFEDD5) to Color(0xFFC2410C)
        CellOperationStatus.EQUILIBRIUM -> Color(0xFFEDE9FE) to PrimaryPurple
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, badgeFg.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cell_summary_card")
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
                        text = "E°cell = E°cathode − E°anode",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${ElectrochemistryEngine.formatFixed(built.e0Cell, 3)} V",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg
                    )
                }
                Surface(shape = RoundedCornerShape(999.dp), color = badgeBg) {
                    Text(
                        text = built.status.badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ElectroStatTile("LCM n (e⁻)", "${built.nElectrons}", Modifier.weight(0.8f))
                ElectroStatTile("ΔG° (kJ/mol)", ElectrochemistryEngine.formatFixed(built.deltaG0Kj, 1), Modifier.weight(1.1f))
                ElectroStatTile("Kₑq (25 °C)", built.keqFormatted, Modifier.weight(1.15f))
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = BackgroundLight,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "IUPAC Cell Diagram",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple
                    )
                    Text(
                        text = built.iupacDiagram,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.SemiBold,
                        color = TextDark
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = BackgroundLight,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Overall Balanced Redox Equation",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ScienceTeal
                    )
                    Text(
                        text = built.balancedEquation,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TextDark
                    )
                }
            }

            Button(
                onClick = onSendToNernst,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("send_cell_to_nernst_button")
            ) {
                Text("Send E°cell & n to Nernst Tab", fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun HalfCellDropdownSelector(
    title: String,
    selected: HalfCell,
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
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = "${selected.name}  (${ElectrochemistryEngine.formatFixed(selected.standardPotential, 3)} V)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = selected.reaction,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextDark)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.widthIn(max = 340.dp)
            ) {
                STANDARD_HALF_CELLS.forEachIndexed { idx, cell ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = "${cell.name} (${String.format(Locale.US, "%+.3f", cell.standardPotential)} V)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = cell.reaction,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
internal fun ElectroResetChip(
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
