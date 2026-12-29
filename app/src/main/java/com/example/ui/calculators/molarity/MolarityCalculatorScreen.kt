package com.example.ui.calculators.molarity

import androidx.compose.material.icons.outlined.Info
import com.example.ui.components.*
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember

import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.dashboard.LocalDashboardViewModel
import com.example.ui.theme.OutlineColor
import androidx.compose.ui.graphics.Color

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import com.example.ui.components.ShareAction

import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.ui.calculators.labtape.SmartLabTapeModeBanner
import com.example.ui.calculators.labtape.SmartLabTapeReturnBar
import com.example.ui.calculators.labtape.SmartLabTapeTopBarBadge
import com.example.ui.calculators.labtape.TapeImportResult
import com.example.ui.calculators.labtape.formatTapePreviewValue
import com.example.ui.calculators.labtape.returnTapeImportResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MolarityCalculatorScreen(
    viewModel: MolarityViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var showTheorySheet by remember { mutableStateOf(false) }

    val resolvedUnit = when {
        uiState.mass.isCalculated -> "g"
        uiState.volume.isCalculated -> "L"
        uiState.mw.isCalculated -> "g/mol"
        uiState.conc.isCalculated && !uiState.molarity.isCalculated -> "g/L"
        else -> "M"
    }
    val (exportFormula, exportLabel) = viewModel.getExportFormula(uiState)
    val resolvedValue: Double? = when {
        uiState.mass.isCalculated -> uiState.mass.text.toDoubleOrNull()?.times(uiState.massUnit.multiplier)
        uiState.volume.isCalculated -> uiState.volume.text.toDoubleOrNull()?.times(uiState.volUnit.multiplier)
        uiState.mw.isCalculated -> uiState.mw.text.toDoubleOrNull()?.times(uiState.mwUnit.multiplier)
        uiState.conc.isCalculated && !uiState.molarity.isCalculated -> uiState.conc.text.toDoubleOrNull()?.times(uiState.concUnit.multiplier)
        else -> uiState.molarity.text.toDoubleOrNull()?.times(uiState.molarityUnit.multiplier)
    }?.takeIf { it.isFinite() }

    val sendToTapeAction = {
        returnTapeImportResult(
            navController = navController,
            onSendToTape = onSendToTape,
            result = TapeImportResult(
                label = exportLabel,
                expression = exportFormula,
                value = resolvedValue,
                unit = resolvedUnit
            )
        )
    }

    if (showTheorySheet) {
        @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { showTheorySheet = false }) {
            MolarityTheoryContent()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Molarity Calculator",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (importMode) {
                            SmartLabTapeTopBarBadge()
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val shareText = "Molarity Calculator\n\nMass: ${uiState.mass.text} ${uiState.massUnit.label}\nMolar Mass: ${uiState.mw.text} ${uiState.mwUnit.label}\nVolume: ${uiState.volume.text} ${uiState.volUnit.label}\nConcentration: ${uiState.conc.text} ${uiState.concUnit.label}\nMolarity: ${uiState.molarity.text} ${uiState.molarityUnit.label}"
                    ShareAction(text = shareText)

                    IconButton(onClick = { showTheorySheet = true }) {
                        Icon(androidx.compose.material.icons.Icons.Outlined.Info, contentDescription = "Theory")
                    }

                    IconButton(onClick = { viewModel.clearAll() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Clear All")
                    }
                }
            )
        },
        bottomBar = {
            if (importMode || onSendToTape != null) {
                val targetName = exportLabel.substringBefore(" (")
                val preview = if (resolvedValue != null) {
                    "$exportLabel = ${formatTapePreviewValue(resolvedValue)} $resolvedUnit"
                } else {
                    "Enter known values to calculate"
                }
                val btnText = if (resolvedValue != null) {
                    "Return $targetName (${formatTapePreviewValue(resolvedValue)} $resolvedUnit) to Tape"
                } else {
                    "Calculate & Return to Tape"
                }
                SmartLabTapeReturnBar(
                    enabled = resolvedValue != null,
                    previewText = preview,
                    onReturn = sendToTapeAction,
                    buttonText = btnText
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (importMode) {
                item {
                    SmartLabTapeModeBanner(
                        hint = "Leave any field empty to solve for it, then return the exact formula and unit to Smart Lab Tape."
                    )
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Text(
                        text = "Omni-directional: Enter any known values. Missing fields will auto-calculate instantly (highlighted in bold).",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                OmniInputRow(
                    label = "Mass",
                    fieldState = uiState.mass,
                    onValueChange = { v -> viewModel.updateField(MolarityField.MASS, v) },
                    selectedUnit = uiState.massUnit,
                    units = MassUnit.entries.toTypedArray(),
                    onUnitSelected = { u -> viewModel.updateInput { it.copy(massUnit = u) } },
                    unitLabel = { it.label }
                )
            }
            
            item {
                OmniInputRow(
                    label = "Molecular Weight",
                    fieldState = uiState.mw,
                    onValueChange = { v -> viewModel.updateField(MolarityField.MW, v) },
                    selectedUnit = uiState.mwUnit,
                    units = MwUnit.entries.toTypedArray(),
                    onUnitSelected = { u -> viewModel.updateInput { it.copy(mwUnit = u) } },
                    unitLabel = { it.label }
                )
            }

            item {
                OmniInputRow(
                    label = "Volume",
                    fieldState = uiState.volume,
                    onValueChange = { v -> viewModel.updateField(MolarityField.VOLUME, v) },
                    selectedUnit = uiState.volUnit,
                    units = VolUnit.entries.toTypedArray(),
                    onUnitSelected = { u -> viewModel.updateInput { it.copy(volUnit = u) } },
                    unitLabel = { it.label }
                )
            }

            item {
                OmniInputRow(
                    label = "Concentration (m/v)",
                    fieldState = uiState.conc,
                    onValueChange = { v -> viewModel.updateField(MolarityField.CONC, v) },
                    selectedUnit = uiState.concUnit,
                    units = ConcUnit.entries.toTypedArray(),
                    onUnitSelected = { u -> viewModel.updateInput { it.copy(concUnit = u) } },
                    unitLabel = { it.label }
                )
            }

            item {
                OmniInputRow(
                    label = "Molarity",
                    fieldState = uiState.molarity,
                    onValueChange = { v -> viewModel.updateField(MolarityField.MOLARITY, v) },
                    selectedUnit = uiState.molarityUnit,
                    units = MolUnit.entries.toTypedArray(),
                    onUnitSelected = { u -> viewModel.updateInput { it.copy(molarityUnit = u) } },
                    unitLabel = { it.label }
                )
            }


        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T : Enum<T>> OmniInputRow(
    label: String,
    fieldState: FieldState,
    onValueChange: (String) -> Unit,
    selectedUnit: T,
    units: Array<T>,
    onUnitSelected: (T) -> Unit,
    unitLabel: (T) -> String
) {
    var isFocused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val showAsCalculated = fieldState.isCalculated && !isFocused
        val textColor = if (showAsCalculated) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        val textWeight = if (showAsCalculated) FontWeight.Bold else FontWeight.Normal
        val displayedValue = if (fieldState.isCalculated && isFocused) "" else fieldState.text

        OutlinedTextField(
            value = displayedValue,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = if (fieldState.isCalculated && fieldState.text.isNotEmpty()) {
                {
                    Text(
                        text = fieldState.text,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                        fontWeight = FontWeight.Bold
                    )
                }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { isFocused = it.isFocused },
            textStyle = LocalTextStyle.current.copy(
                color = textColor,
                fontWeight = textWeight
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = textColor,
                unfocusedTextColor = textColor,
            )
        )

        var expanded by remember { mutableStateOf(false) }

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.weight(0.5f)
        ) {
            OutlinedTextField(
                value = unitLabel(selectedUnit),
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                units.forEach { unit ->
                    DropdownMenuItem(
                        text = { Text(unitLabel(unit)) },
                        onClick = {
                            onUnitSelected(unit)
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                    )
                }
            }
        }
    }
}
