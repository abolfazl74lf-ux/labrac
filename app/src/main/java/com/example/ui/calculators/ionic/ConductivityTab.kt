package com.example.ui.calculators.ionic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark

private val DeleteRed = Color(0xFFDC2626)

@Composable
fun ConductivityTab(
    uiState: IonicUiState,
    viewModel: IonicViewModel
) {
    val session = uiState.session
    val mode = session.condSubModeEnum()
    var showCsvDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("conductivity_tab_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            CondModeHeaderCard(
                mode = mode,
                onSelectMode = viewModel::selectCondSubMode,
                onReset = viewModel::resetTab3
            )
        }

        if (mode == CondSubMode.MOLAR_CELL_CAL) {
            item {
                CellCalibrationAccordionCard(
                    session = session,
                    cal = uiState.cellCalResult,
                    onToggleExpand = viewModel::toggleCondCalExpanded,
                    onSelectStd = viewModel::selectCondCalStandard,
                    onUpdateTemp = viewModel::updateCondCalTemp,
                    onSelectInputType = viewModel::selectCondCalInputType,
                    onUpdateReading = viewModel::updateCondCalReading
                )
            }
            item {
                MolarCondInputsCard(
                    session = session,
                    onUpdateKappa = viewModel::updateCondKappa,
                    onSelectKappaUnit = viewModel::selectCondKappaUnit,
                    onUpdateBlank = viewModel::updateCondBlank,
                    onUpdateConc = viewModel::updateCondConc,
                    onSelectConcUnit = viewModel::selectCondConcUnit,
                    onSelectElectrolyte = viewModel::selectCondElectrolyte,
                    onUpdateCustomLambda0 = viewModel::updateCondCustomLambda0
                )
            }
            item {
                MolarCondResultHeroCard(result = uiState.molarCondResult)
            }
        } else {
            item {
                KohlrauschDataCard(
                    session = session,
                    onSelectType = viewModel::selectCondKohlrauschType,
                    onSelectInputMode = viewModel::selectCondKohlrauschInputMode,
                    onAddRow = viewModel::addKohlrauschRow,
                    onUpdateRow = viewModel::updateKohlrauschRow,
                    onRemoveRow = viewModel::removeKohlrauschRow,
                    onOpenCsvDialog = { showCsvDialog = true },
                    onLoadStrong = viewModel::loadStrongKclSample,
                    onLoadWeak = viewModel::loadWeakAceticSample
                )
            }
            item {
                KohlrauschFitResultCard(fit = uiState.kohlrauschFitResult)
            }
            item {
                KohlrauschPlotCard(
                    fit = uiState.kohlrauschFitResult,
                    weakPlotMode = session.condWeakPlotModeEnum(),
                    onSelectWeakPlotMode = viewModel::selectCondWeakPlotMode
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showCsvDialog) {
        PasteCsvDialog(
            inputMode = session.condKohlrauschInputModeEnum(),
            onDismiss = { showCsvDialog = false },
            onImport = { csv ->
                viewModel.pasteKohlrauschCsv(csv)
                showCsvDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CondModeHeaderCard(
    mode: CondSubMode,
    onSelectMode: (CondSubMode) -> Unit,
    onReset: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Conductivity & Kohlrausch",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextDark
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, OutlineColor),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onReset)
                        .testTag("cond_reset_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "Reset conductivity", tint = TextDark, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = TextDark)
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CondSubMode.entries.forEach { item ->
                    FilterChip(
                        selected = mode == item,
                        onClick = { onSelectMode(item) },
                        label = { Text(item.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            selectedLabelColor = PrimaryPurple
                        ),
                        modifier = Modifier.testTag("cond_mode_${item.name.lowercase()}")
                    )
                }
            }
        }
    }
}

@Composable
private fun CellCalibrationAccordionCard(
    session: IonicSession,
    cal: CellCalResult,
    onToggleExpand: () -> Unit,
    onSelectStd: (String) -> Unit,
    onUpdateTemp: (String) -> Unit,
    onSelectInputType: (CellCalInputType) -> Unit,
    onUpdateReading: (String) -> Unit
) {
    val expanded = session.condCalExpanded == true
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("cond_cell_cal_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cell Constant Calibration (KCl Standard)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = ScienceBlue
                    )
                    Text(
                        text = cal.cellConstantCmInv?.let { "K_cell = ${IonicEngine.formatNumber(it, 4)} cm⁻¹" }
                            ?: "Optional · Tap to calibrate conductometer probe",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = ScienceBlue
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = OutlineColor)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IonicConductivityCatalog.kclStandards.forEach { std ->
                            FilterChip(
                                selected = cal.standard.id == std.id,
                                onClick = { onSelectStd(std.id) },
                                label = { Text(std.label, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ScienceBlue.copy(alpha = 0.14f),
                                    selectedLabelColor = ScienceBlue
                                )
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = session.safeCondCalTemp(),
                            onValueChange = onUpdateTemp,
                            label = { Text("Temp (°C)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(0.8f)
                        )
                        OutlinedTextField(
                            value = session.safeCondCalReading(),
                            onValueChange = onUpdateReading,
                            label = { Text("Measured ${session.condCalInputTypeEnum().label}") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .testTag("cond_cal_reading_input")
                        )
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CellCalInputType.entries.forEach { t ->
                            FilterChip(
                                selected = session.condCalInputTypeEnum() == t,
                                onClick = { onSelectInputType(t) },
                                label = { Text(t.label) }
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ScienceBlue.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "κ_std(${IonicEngine.formatNumber(cal.tempC, 1)} °C) = ${IonicEngine.formatNumber(cal.tempCompensatedKappaMicroS, 1)} µS/cm" +
                                (cal.cellConstantCmInv?.let { "  →  K_cell = ${IonicEngine.formatNumber(it, 4)} cm⁻¹" } ?: ""),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ScienceBlue,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MolarCondInputsCard(
    session: IonicSession,
    onUpdateKappa: (String) -> Unit,
    onSelectKappaUnit: (CondUnit) -> Unit,
    onUpdateBlank: (String) -> Unit,
    onUpdateConc: (String) -> Unit,
    onSelectConcUnit: (ConcUnit) -> Unit,
    onSelectElectrolyte: (String) -> Unit,
    onUpdateCustomLambda0: (String) -> Unit
) {
    var presetMenuExpanded by remember { mutableStateOf(false) }
    val selectedPreset = IonicConductivityCatalog.findPreset(session.condElectrolyteId)
    val isCustom = session.condElectrolyteId == IonicConductivityCatalog.CUSTOM_LAMBDA_ID

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Solution Conductivity Inputs",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextDark
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = session.safeCondKappaText(),
                    onValueChange = onUpdateKappa,
                    label = { Text("Measured κ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cond_kappa_input")
                )
                CondUnit.entries.forEach { u ->
                    FilterChip(
                        selected = session.condKappaUnitEnum() == u,
                        onClick = { onSelectKappaUnit(u) },
                        label = { Text(u.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                            selectedLabelColor = ScienceTeal
                        )
                    )
                }
            }

            OutlinedTextField(
                value = session.safeCondBlankText(),
                onValueChange = onUpdateBlank,
                label = { Text("Water / Solvent Blank κ₀ (µS/cm)") },
                supportingText = { Text("Subtracted from κ before computing Λm (default 1.5 µS/cm)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = session.safeCondConcText(),
                    onValueChange = onUpdateConc,
                    label = { Text("Concentration c") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cond_conc_input")
                )
                ConcUnit.entries.forEach { u ->
                    FilterChip(
                        selected = session.condConcUnitEnum() == u,
                        onClick = { onSelectConcUnit(u) },
                        label = { Text(u.label) }
                    )
                }
            }

            HorizontalDivider(color = OutlineColor)

            Box {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, OutlineColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { presetMenuExpanded = true }
                        .testTag("cond_electrolyte_selector")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isCustom) "Custom Λm°"
                                else selectedPreset?.let { "${it.formula} — ${it.name}" } ?: "Select Electrolyte for Λm°",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextDark
                            )
                            Text(
                                text = if (isCustom) "Enter custom limiting molar conductivity"
                                else selectedPreset?.let { "Λm° = ${IonicEngine.formatNumber(it.lambdaM0, 1)} S·cm²/mol (${it.breakdown})" } ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = ScienceTeal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = PrimaryPurple)
                    }
                }

                DropdownMenu(
                    expanded = presetMenuExpanded,
                    onDismissRequest = { presetMenuExpanded = false }
                ) {
                    IonicConductivityCatalog.electrolytePresets.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                Text("${item.formula} (${IonicEngine.formatNumber(item.lambdaM0, 1)} S·cm²/mol)")
                            },
                            onClick = {
                                onSelectElectrolyte(item.id)
                                presetMenuExpanded = false
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Custom Λm°") },
                        onClick = {
                            onSelectElectrolyte(IonicConductivityCatalog.CUSTOM_LAMBDA_ID)
                            presetMenuExpanded = false
                        }
                    )
                }
            }

            if (isCustom) {
                OutlinedTextField(
                    value = session.safeCondCustomLambda0(),
                    onValueChange = onUpdateCustomLambda0,
                    label = { Text("Custom Λm° (S·cm²/mol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun MolarCondResultHeroCard(result: MolarCondResult) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, ScienceTeal.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cond_molar_result_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            ScienceTeal.copy(alpha = 0.10f),
                            ScienceBlue.copy(alpha = 0.08f)
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MOLAR CONDUCTIVITY (Λm)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                            color = ScienceTeal
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = result.molarConductivity?.let { IonicEngine.formatNumber(it, 2) } ?: "—",
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = TextDark
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "S·cm²/mol",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = ScienceTeal,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        Text(
                            text = "κ_net = ${IonicEngine.formatNumber(result.netKappaMicroS, 2)} µS/cm  ·  Est. TDS ≈ ${IonicEngine.formatNumber(result.estimatedTdsPpm, 1)} ppm",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (result.alphaPercent != null && result.kaM != null && result.pKa != null) {
                    HorizontalDivider(color = OutlineColor.copy(alpha = 0.7f))
                    Text(
                        text = "Weak Electrolyte Ostwald Analysis (vs. Λm° = ${IonicEngine.formatNumber(result.lambdaM0 ?: 0.0, 1)})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = PrimaryPurple
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniMetric("Dissoc. α", "${IonicEngine.formatNumber(result.alphaPercent, 2)}%", PrimaryPurple, Modifier.weight(1f))
                        MiniMetric("Ostwald Ka", IonicKspEngine.formatScientific(result.kaM, 2), ScienceBlue, Modifier.weight(1f))
                        MiniMetric("pKa", IonicEngine.formatNumber(result.pKa, 2), ScienceTeal, Modifier.weight(1f))
                    }
                } else if (result.lambdaM0 != null && result.molarConductivity != null && result.molarConductivity >= result.lambdaM0) {
                    Text(
                        text = "Λm ≥ Λm° (${IonicEngine.formatNumber(result.lambdaM0, 1)}): Check concentration, cell constant, or water blank κ₀.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniMetric(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, OutlineColor),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KohlrauschDataCard(
    session: IonicSession,
    onSelectType: (KohlrauschType) -> Unit,
    onSelectInputMode: (KohlrauschInputMode) -> Unit,
    onAddRow: () -> Unit,
    onUpdateRow: (String, String?, String?) -> Unit,
    onRemoveRow: (String) -> Unit,
    onOpenCsvDialog: () -> Unit,
    onLoadStrong: () -> Unit,
    onLoadWeak: () -> Unit
) {
    var sampleMenuExpanded by remember { mutableStateOf(false) }
    val rows = session.safeCondKohlrauschRows()
    val inputMode = session.condKohlrauschInputModeEnum()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                KohlrauschType.entries.forEach { t ->
                    FilterChip(
                        selected = session.condKohlrauschTypeEnum() == t,
                        onClick = { onSelectType(t) },
                        label = { Text(t.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            selectedLabelColor = PrimaryPurple
                        ),
                        modifier = Modifier.testTag("kohlrausch_type_${t.name.lowercase()}")
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KohlrauschInputMode.entries.forEach { m ->
                    FilterChip(
                        selected = inputMode == m,
                        onClick = { onSelectInputMode(m) },
                        label = { Text(m.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                            selectedLabelColor = ScienceTeal
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { sampleMenuExpanded = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kohlrausch_load_sample_button")
                    ) {
                        Text("Load Sample", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = sampleMenuExpanded,
                        onDismissRequest = { sampleMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Strong: Aqueous KCl (6 pts)") },
                            onClick = {
                                onLoadStrong()
                                sampleMenuExpanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Weak: Acetic Acid (6 pts)") },
                            onClick = {
                                onLoadWeak()
                                sampleMenuExpanded = false
                            }
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenCsvDialog,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("kohlrausch_paste_csv_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Paste CSV", maxLines = 1)
                }
            }

            HorizontalDivider(color = OutlineColor)

            // Header row
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("c (mol/L)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (inputMode == KohlrauschInputMode.KAPPA_US) "κ (µS/cm)" else "Λm (S·cm²/mol)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(48.dp))
            }

            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = row.concMText,
                        onValueChange = { onUpdateRow(row.id, it, null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = row.valueText,
                        onValueChange = { onUpdateRow(row.id, null, it) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onRemoveRow(row.id) }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete row", tint = DeleteRed, modifier = Modifier.size(20.dp))
                    }
                }
            }

            Button(
                onClick = onAddRow,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Row")
            }
        }
    }
}

@Composable
private fun KohlrauschFitResultCard(fit: KohlrauschFitResult) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.25f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kohlrausch_fit_result_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Regression Results (${fit.points.size} valid pts)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = PrimaryPurple
            )
            if (fit.errorMessage != null) {
                Text(fit.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (fit.type == KohlrauschType.STRONG) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniMetric("Λm° (S·cm²/mol)", fit.lambdaM0?.let { IonicEngine.formatNumber(it, 2) } ?: "—", PrimaryPurple, Modifier.weight(1f))
                    MiniMetric("Slope K", fit.kohlrauschSlopeK?.let { IonicEngine.formatNumber(it, 2) } ?: "—", ScienceTeal, Modifier.weight(1f))
                    MiniMetric("R²", fit.rSquared?.let { IonicEngine.formatNumber(it, 4) } ?: "—", ScienceBlue, Modifier.weight(0.8f))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniMetric("Λm°", fit.lambdaM0?.let { IonicEngine.formatNumber(it, 1) } ?: "—", PrimaryPurple, Modifier.weight(1f))
                    MiniMetric("Ka (M)", fit.kaM?.let { IonicKspEngine.formatScientific(it, 2) } ?: "—", ScienceBlue, Modifier.weight(1.1f))
                    MiniMetric("pKa", fit.pKa?.let { IonicEngine.formatNumber(it, 2) } ?: "—", ScienceTeal, Modifier.weight(0.8f))
                }
                Text(
                    text = "Ostwald linear fit R² = ${fit.rSquared?.let { IonicEngine.formatNumber(it, 5) } ?: "—"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PasteCsvDialog(
    inputMode: KohlrauschInputMode,
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Paste CSV Data", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextDark)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "One pair per line: c (mol/L), ${if (inputMode == KohlrauschInputMode.KAPPA_US) "κ (µS/cm)" else "Λm (S·cm²/mol)"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("0.001, 146.95\n0.005, 143.55\n0.010, 141.27") },
                    minLines = 5,
                    maxLines = 10,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(text) },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
