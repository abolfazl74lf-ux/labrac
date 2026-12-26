package com.example.ui.calculators.isotherms

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IsothermDataTab(
    experiment: IsothermExperiment,
    onSetInputMode: (IsothermInputMode) -> Unit,
    onUpdateVolume: (String) -> Unit,
    onSetVolumeUnit: (IsothermVolumeUnit) -> Unit,
    onUpdateMass: (String) -> Unit,
    onSetMassUnit: (IsothermMassUnit) -> Unit,
    onSetConcUnit: (IsothermConcUnit) -> Unit,
    onSetCapacityUnit: (IsothermCapacityUnit) -> Unit,
    onUpdateTemperature: (String) -> Unit,
    onSetTempUnit: (IsothermTempUnit) -> Unit,
    onApplyPreset: (AdsorbatePreset) -> Unit,
    onUpdateMolarMass: (String) -> Unit,
    onLoadSample: (IsothermSampleKind) -> Unit,
    onImportCsv: (String) -> Boolean,
    onClearRows: () -> Unit,
    onAddRow: () -> Unit,
    onUpdateRow: (rowId: String, c0Text: String?, ceText: String?, qeText: String?) -> Unit,
    onDeleteRow: (String) -> Unit,
    onSortByCe: () -> Unit,
    onProceedToFit: () -> Unit
) {
    val inputMode = experiment.inputModeEnum()
    val concUnit = experiment.concUnitEnum()
    val capUnit = experiment.capacityUnitEnum()
    val volUnit = experiment.volumeUnitEnum()
    val massUnit = experiment.massUnitEnum()
    val tempUnit = experiment.tempUnitEnum()
    val validCount = remember(experiment) { IsothermMath.validPointCount(experiment) }

    var showSampleMenu by remember { mutableStateOf(false) }
    var showCsvDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Input Mode Selector Card (+ Batch V & m)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Input Mode", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TextDark)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IsothermInputMode.entries.forEach { mode ->
                            FilterChip(
                                selected = inputMode == mode,
                                onClick = { onSetInputMode(mode) },
                                label = { Text(mode.chipLabel, maxLines = 1, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                ),
                                modifier = Modifier.testTag("isotherm_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    if (inputMode == IsothermInputMode.BATCH) {
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        Text(
                            text = "Batch Parameters · qe = (C₀ − Ce) · V / m",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ScienceTeal
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = experiment.volumeText,
                                onValueChange = onUpdateVolume,
                                label = { Text("Volume V (${volUnit.label})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = experiment.massText,
                                onValueChange = onUpdateMass,
                                label = { Text("Mass m (${massUnit.label})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IsothermVolumeUnit.entries.forEach { u ->
                                    FilterChip(selected = volUnit == u, onClick = { onSetVolumeUnit(u) }, label = { Text(u.label) })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IsothermMassUnit.entries.forEach { u ->
                                    FilterChip(selected = massUnit == u, onClick = { onSetMassUnit(u) }, label = { Text(u.label) })
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Units & Thermodynamic Metadata Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Units & Thermodynamic Metadata", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)

                    Text("Concentration Unit", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IsothermConcUnit.entries.forEach { u ->
                            FilterChip(selected = concUnit == u, onClick = { onSetConcUnit(u) }, label = { Text(u.label) })
                        }
                    }

                    Text("Capacity Unit", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IsothermCapacityUnit.entries.forEach { u ->
                            FilterChip(selected = capUnit == u, onClick = { onSetCapacityUnit(u) }, label = { Text(u.label) })
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = experiment.tempText,
                            onValueChange = onUpdateTemperature,
                            label = { Text("Temp T (${tempUnit.label})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IsothermTempUnit.entries.forEach { u ->
                                FilterChip(selected = tempUnit == u, onClick = { onSetTempUnit(u) }, label = { Text(u.label) })
                            }
                        }
                    }

                    OutlinedTextField(
                        value = experiment.molarMassText,
                        onValueChange = onUpdateMolarMass,
                        label = { Text("Adsorbate Molar Mass Mw (g/mol)") },
                        supportingText = { Text("Used for unit conversion, E_DR & dimensionless K°eq") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ADSORBATE_PRESETS.forEach { preset ->
                            val label = if (preset.isCustom) preset.label else "${preset.label} ${IsothermMath.formatCompact(preset.molarMassGmol ?: 0.0, 2)}"
                            FilterChip(
                                selected = experiment.adsorbatePresetId == preset.id,
                                onClick = { onApplyPreset(preset) },
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }

        // 3. Quick Data Actions & Editable Table Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box {
                            FilledTonalButton(
                                onClick = { showSampleMenu = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("isotherm_load_sample_button")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Load Sample")
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(expanded = showSampleMenu, onDismissRequest = { showSampleMenu = false }) {
                                IsothermSampleKind.entries.forEach { kind ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(kind.title, fontWeight = FontWeight.SemiBold)
                                                Text(kind.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        },
                                        onClick = {
                                            showSampleMenu = false
                                            onLoadSample(kind)
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { showCsvDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("isotherm_paste_csv_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste CSV")
                        }

                        OutlinedButton(
                            onClick = onSortByCe,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sort Ce")
                        }

                        OutlinedButton(
                            onClick = {
                                if (experiment.rows.isNotEmpty()) showClearConfirm = true
                            },
                            enabled = experiment.rows.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }

                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Equilibrium Data ($validCount valid pts)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        TextButton(onClick = onAddRow, modifier = Modifier.testTag("isotherm_add_row_button")) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Row")
                        }
                    }

                    // Table header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("#", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B), modifier = Modifier.width(20.dp))
                        if (inputMode == IsothermInputMode.BATCH) {
                            Text("C₀ (${concUnit.label})", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B), modifier = Modifier.weight(1f))
                            Text("Ce (${concUnit.label})", style = MaterialTheme.typography.labelSmall, color = PrimaryPurple, modifier = Modifier.weight(1f))
                        } else {
                            Text("Ce (${concUnit.label})", style = MaterialTheme.typography.labelSmall, color = PrimaryPurple, modifier = Modifier.weight(1f))
                            Text("qe (${capUnit.label})", style = MaterialTheme.typography.labelSmall, color = ScienceTeal, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.width(44.dp))
                    }

                    experiment.rows.forEachIndexed { idx, row ->
                        val preview = IsothermMath.computePoint(experiment, row)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF64748B),
                                    modifier = Modifier.width(20.dp)
                                )
                                if (inputMode == IsothermInputMode.BATCH) {
                                    OutlinedTextField(
                                        value = row.c0Text,
                                        onValueChange = { onUpdateRow(row.id, it, null, null) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = row.ceText,
                                        onValueChange = { onUpdateRow(row.id, null, it, null) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = row.ceText,
                                        onValueChange = { onUpdateRow(row.id, null, it, null) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = row.qeText,
                                        onValueChange = { onUpdateRow(row.id, null, null, it) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                IconButton(onClick = { onDeleteRow(row.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete row", tint = MaterialTheme.colorScheme.error)
                                }
                            }

                            // Live qe & Removal % preview pills in Batch mode
                            if (inputMode == IsothermInputMode.BATCH && preview != null) {
                                Row(
                                    modifier = Modifier.padding(start = 26.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(color = ScienceTeal.copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = "qe = ${IsothermMath.formatCompact(preview.qe, 2)} ${capUnit.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ScienceTeal,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    preview.removalPct?.let { r ->
                                        Surface(color = ScienceEmerald.copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = "R = ${IsothermMath.formatCompact(r, 1)}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ScienceEmerald,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (experiment.rows.isEmpty()) {
                        Text(
                            text = "Tap \"Load Sample\", \"Paste CSV\", or \"Add Row\" to begin entering equilibrium data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // 4. Prominent Bottom CTA to Tab 2
        item {
            Button(
                onClick = onProceedToFit,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fit_isotherm_models_cta")
            ) {
                Text(
                    text = "Fit 8 Isotherm Models →",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
        }
    }

    if (showCsvDialog) {
        var csv by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCsvDialog = false },
            title = {
                Text(
                    if (inputMode == IsothermInputMode.BATCH) "Paste (C₀, Ce) CSV" else "Paste (Ce, qe) CSV",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste 2 columns separated by comma, tab, or space. Headers and # comments are skipped automatically.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = csv,
                        onValueChange = { csv = it },
                        placeholder = {
                            Text(if (inputMode == IsothermInputMode.BATCH) "20, 1.6\n40, 4.5\n60, 9.2" else "2.5, 24.8\n6.0, 38.2\n12.5, 54.1")
                        },
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onImportCsv(csv)) showCsvDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) { Text("Import Rows") }
            },
            dismissButton = { TextButton(onClick = { showCsvDialog = false }) { Text("Cancel") } }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear All Rows?", fontWeight = FontWeight.Bold) },
            text = { Text("This removes all ${experiment.rows.size} rows from the current experiment.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearRows()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") } }
        )
    }
}
