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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark

private val AmberBg = Color(0xFFFFFBEB)
private val AmberBorder = Color(0xFFF59E0B)
private val AmberText = Color(0xFF92400E)
private val DeleteRed = Color(0xFFDC2626)

@Composable
fun IonicStrengthTab(
    uiState: IonicUiState,
    viewModel: IonicViewModel
) {
    var showElectrolytePicker by remember { mutableStateOf(false) }
    var showCustomIonDialog by remember { mutableStateOf(false) }

    val session = uiState.session
    val result = uiState.result

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ionic_strength_tab_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SolutionBuilderCard(
                session = session,
                constants = result.constants,
                onUpdateTemp = viewModel::updateTemperature,
                onSelectTempUnit = viewModel::selectTempUnit,
                onSelectGlobalUnit = viewModel::selectGlobalUnit,
                onLoadPreset = viewModel::loadPreset,
                onAddSaltClick = { showElectrolytePicker = true },
                onAddCustomIonClick = { showCustomIonDialog = true },
                onUpdateEntryConc = viewModel::updateEntryConcentration,
                onToggleEntryUnit = viewModel::toggleEntryUnit,
                onRemoveEntry = viewModel::removeEntry,
                onClearEntries = viewModel::clearAllEntries,
                onResetClick = viewModel::resetTab1
            )
        }

        item {
            ActivityModelSelectorCard(
                selectedMode = session.modelModeEnum(),
                activeModel = result.activeModel,
                onSelectMode = viewModel::selectModelMode
            )
        }

        item {
            HeroSummaryCard(
                result = result,
                onSendToKsp = viewModel::sendIonicStrengthToKspTab
            )
        }

        item {
            PerIonActivityTableCard(result = result)
        }

        item {
            GammaComparisonChartCard(
                result = result,
                selectedChargeAbs = session.chartChargeAbs,
                onSelectChargeAbs = viewModel::selectChartCharge
            )
        }

        item {
            EquationsAccordionCard(
                expanded = session.equationsExpanded,
                constants = result.constants,
                onToggle = viewModel::toggleEquationsExpanded
            )
        }

        item {
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showElectrolytePicker) {
        ElectrolytePickerDialog(
            onDismiss = { showElectrolytePicker = false },
            onSelectElectrolyte = { viewModel.addElectrolyte(it) },
            onSwitchToCustomIon = {
                showElectrolytePicker = false
                showCustomIonDialog = true
            }
        )
    }

    if (showCustomIonDialog) {
        CustomIonDialog(
            defaultUnit = session.globalUnitEnum(),
            onDismiss = { showCustomIonDialog = false },
            onAddCustomIon = { sym, z, conc, unit, a0 ->
                viewModel.addCustomIon(sym, z, conc, unit, a0)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SolutionBuilderCard(
    session: IonicSession,
    constants: IonicConstants,
    onUpdateTemp: (String) -> Unit,
    onSelectTempUnit: (TempUnit) -> Unit,
    onSelectGlobalUnit: (ConcUnit) -> Unit,
    onLoadPreset: (ElectrolytePreset) -> Unit,
    onAddSaltClick: () -> Unit,
    onAddCustomIonClick: () -> Unit,
    onUpdateEntryConc: (String, String) -> Unit,
    onToggleEntryUnit: (String) -> Unit,
    onRemoveEntry: (String) -> Unit,
    onClearEntries: () -> Unit,
    onResetClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = null,
                        tint = PrimaryPurple,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Solution Builder",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark
                    )
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, OutlineColor),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onResetClick)
                        .testTag("ionic_tab1_reset_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "Reset solution",
                            tint = TextDark,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Reset",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextDark
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Quick Presets Strip
            Text(
                text = "Quick Presets",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IonicCatalog.presets.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = { onLoadPreset(preset) },
                        label = { Text(preset.chipLabel, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = PrimaryPurple.copy(alpha = 0.06f),
                            labelColor = PrimaryPurple
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = PrimaryPurple.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.testTag("preset_chip_${preset.id}")
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Temperature & Global Unit Controls
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.align(Alignment.CenterVertically)
                ) {
                    OutlinedTextField(
                        value = session.temperatureText,
                        onValueChange = onUpdateTemp,
                        label = { Text("Temp T") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .width(106.dp)
                            .testTag("ionic_temp_input")
                    )
                    TempUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = session.tempUnitEnum() == unit,
                            onClick = { onSelectTempUnit(unit) },
                            label = { Text(unit.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ScienceBlue.copy(alpha = 0.14f),
                                selectedLabelColor = ScienceBlue
                            ),
                            modifier = Modifier.testTag("ionic_temp_unit_${unit.name.lowercase()}")
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.align(Alignment.CenterVertically)
                ) {
                    Text(
                        text = "Units:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ConcUnit.entries.forEach { u ->
                        FilterChip(
                            selected = session.globalUnitEnum() == u,
                            onClick = { onSelectGlobalUnit(u) },
                            label = { Text(u.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                selectedLabelColor = ScienceTeal
                            ),
                            modifier = Modifier.testTag("ionic_global_unit_${u.name.lowercase()}")
                        )
                    }
                }
            }

            if (constants.tempOutOfRange) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Aqueous dielectric correlation is clamped to 0–100 °C.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberText
                )
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = OutlineColor)
            Spacer(Modifier.height(10.dp))

            // Dissolved entries list
            if (session.safeEntries().isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No salts or ions added yet. Tap a preset above or click + Add Salt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    session.safeEntries().forEach { entry ->
                        SolutionEntryRow(
                            entry = entry,
                            onConcChange = { onUpdateEntryConc(entry.id, it) },
                            onToggleUnit = { onToggleEntryUnit(entry.id) },
                            onRemove = { onRemoveEntry(entry.id) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onAddSaltClick,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ionic_add_salt_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Salt", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onAddCustomIonClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ScienceTeal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ionic_add_custom_ion_button")
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        tint = ScienceTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Custom Ion", color = ScienceTeal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (session.safeEntries().size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onClearEntries,
                        modifier = Modifier.testTag("ionic_clear_all_button")
                    ) {
                        Text("Clear All", color = DeleteRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun SolutionEntryRow(
    entry: SolutionEntry,
    onConcChange: (String) -> Unit,
    onToggleUnit: () -> Unit,
    onRemove: () -> Unit
) {
    val subtitle = if (entry.isCustomIon) {
        "z = ${IonicEngine.formatChargeTag(entry.customCharge)} · a₀ = ${entry.customKiellandPm} pm"
    } else {
        val salt = IonicCatalog.findElectrolyte(entry.electrolyteId)
        salt?.ions?.joinToString(" + ") { s ->
            if (s.coefficient == 1) s.ion.symbol else "${s.coefficient} ${s.ion.symbol}"
        } ?: ""
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, OutlineColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (entry.isCustomIon) entry.customSymbol.ifEmpty { entry.displayLabel } else entry.displayLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.isCustomIon) PrimaryPurple else ScienceTeal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedTextField(
                value = entry.concentrationText,
                onValueChange = onConcChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .width(92.dp)
                    .testTag("ionic_entry_conc_${entry.id}")
            )

            Spacer(Modifier.width(6.dp))

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ScienceTeal.copy(alpha = 0.14f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onToggleUnit)
                    .testTag("ionic_entry_unit_${entry.id}")
            ) {
                Text(
                    text = entry.unitEnum().label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = ScienceTeal,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("ionic_entry_remove_${entry.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Remove ${entry.displayLabel}",
                    tint = DeleteRed,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ActivityModelSelectorCard(
    selectedMode: ActivityModelMode,
    activeModel: ActiveActivityModel,
    onSelectMode: (ActivityModelMode) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Activity Coefficient Model",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextDark
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = PrimaryPurple.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = if (selectedMode == ActivityModelMode.AUTO) "Auto → ${activeModel.badgeLabel}" else activeModel.badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = PrimaryPurple,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActivityModelMode.entries.forEach { mode ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.displayName, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.15f),
                            selectedLabelColor = PrimaryPurple
                        ),
                        modifier = Modifier.testTag("model_chip_${mode.name.lowercase()}")
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroSummaryCard(
    result: IonicCalculationResult,
    onSendToKsp: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.25f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ionic_hero_summary_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            PrimaryPurple.copy(alpha = 0.10f),
                            ScienceTeal.copy(alpha = 0.08f)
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
                            text = "TOTAL IONIC STRENGTH (I)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            ),
                            color = PrimaryPurple
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = IonicEngine.formatIonicStrengthM(result.ionicStrengthM),
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = TextDark
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "M",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = PrimaryPurple,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                        Text(
                            text = "${IonicEngine.formatNumber(result.ionicStrengthMm, 2)} mM  ·  √I = ${IonicEngine.formatNumber(result.sqrtI, 4)} M¹/²",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = result.activeModel.badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = PrimaryPurple,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Secondary metrics row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, OutlineColor),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Debye Length (κ⁻¹)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = result.debyeLengthNm?.let { "${IonicEngine.formatNumber(it, 3)} nm" } ?: "—",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = ScienceBlue
                            )
                            Text(
                                text = "EDL thickness & zeta/colloid stability",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, OutlineColor),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Mean γ±",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = result.meanGammaLabel,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = ScienceTeal
                            )
                            Text(
                                text = result.meanGammaSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Temperature-aware water & Debye constants micro-strip
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Water @ ${IonicEngine.formatNumber(result.constants.tempC, 1)} °C: " +
                            "εᵣ = ${IonicEngine.formatNumber(result.constants.dielectricConstant, 2)} · " +
                            "A = ${IonicEngine.formatNumber(result.constants.debyeA, 4)} · " +
                            "B = ${IonicEngine.formatNumber(result.constants.debyeBNm, 3)} nm⁻¹·M⁻¹/²",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextDark,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                if (result.exceedsDaviesRange) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberBg,
                        border = BorderStroke(1.dp, AmberBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ionic_high_i_warning")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = AmberText,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "I > 0.5 M: Davies & Debye–Hückel lose accuracy at high ionic strength. " +
                                    "Specific ion interaction models (Pitzer / SIT) are recommended.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberText
                            )
                        }
                    }
                }

                result.chargeBalanceWarning?.let { warn ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberBg,
                        border = BorderStroke(1.dp, AmberBorder.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = warn,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberText,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = onSendToKsp,
                    enabled = result.ionicStrengthM > 0.0,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ScienceTeal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ionic_send_to_ksp_button")
                ) {
                    Text(
                        text = "Use I in Solubility (Ksp) Tab",
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PerIonActivityTableCard(result: IonicCalculationResult) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ionic_per_ion_table")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Per-Ion Activity Breakdown",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextDark
                )
                Text(
                    text = "${result.ions.size} ions",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(10.dp))

            if (result.ions.isEmpty()) {
                Text(
                    text = "Enter at least one electrolyte with concentration > 0 to view individual ion activities.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ion (z)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark,
                        modifier = Modifier.weight(1.2f)
                    )
                    Text(
                        text = "Molarity cᵢ",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.1f)
                    )
                    Text(
                        text = "γᵢ",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.8f)
                    )
                    Text(
                        text = "Activity aᵢ",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.1f)
                    )
                }

                Spacer(Modifier.height(4.dp))

                result.ions.forEachIndexed { idx, ion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1.2f)) {
                            Text(
                                text = "${ion.symbol} (${IonicEngine.formatChargeTag(ion.charge)})",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (ion.charge > 0) ScienceBlue else PrimaryPurple,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "a₀ = ${ion.kiellandPm.toInt()} pm",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                        Text(
                            text = IonicEngine.formatConcCompact(ion.molarityM),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = TextDark,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.1f)
                        )
                        Text(
                            text = IonicEngine.formatNumber(ion.gamma, 3),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            ),
                            color = ScienceTeal,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.8f)
                        )
                        Text(
                            text = IonicEngine.formatConcCompact(ion.activityM),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = TextDark,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                    if (idx < result.ions.lastIndex) {
                        HorizontalDivider(color = OutlineColor.copy(alpha = 0.7f))
                    }
                }
            }
        }
    }
}

@Composable
private fun EquationsAccordionCard(
    expanded: Boolean,
    constants: IonicConstants,
    onToggle: () -> Unit
) {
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
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("ionic_equations_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Show Equations",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = PrimaryPurple
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse equations" else "Expand equations",
                    tint = PrimaryPurple
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = OutlineColor)
                    EquationLine("Ionic Strength", "I = ½ Σ cᵢ · zᵢ²   (M)")
                    EquationLine(
                        "Water Dielectric (Malmberg–Maryott)",
                        "εᵣ(t) = 87.740 − 0.40008t + 9.398×10⁻⁴t² − 1.410×10⁻⁶t³\nAt ${IonicEngine.formatNumber(constants.tempC, 1)} °C → εᵣ = ${IonicEngine.formatNumber(constants.dielectricConstant, 2)}"
                    )
                    EquationLine(
                        "Debye–Hückel Constants",
                        "A(T) = 1.82483×10⁶ / (εᵣT)^(3/2) = ${IonicEngine.formatNumber(constants.debyeA, 4)}\n" +
                            "B(T) = 502.916 / √(εᵣT) = ${IonicEngine.formatNumber(constants.debyeBNm, 3)} nm⁻¹·M⁻¹/²"
                    )
                    EquationLine("Debye Screening Length", "κ⁻¹ = 1 / (B(T)·√I)   (≈ 0.304 / √I nm at 25 °C)")
                    EquationLine("Limiting Law (I ≤ 0.005 M)", "log₁₀ γᵢ = −A · zᵢ² · √I")
                    EquationLine("Extended D–H (0.005 < I ≤ 0.1 M)", "log₁₀ γᵢ = −A · zᵢ² · √I / (1 + B·a₀·√I)")
                    EquationLine("Davies (0.1 < I ≤ 0.5 M)", "log₁₀ γᵢ = −A · zᵢ² · [√I / (1 + √I) − 0.3·I]")
                    EquationLine("Effective Activity & Mean γ±", "aᵢ = γᵢ · cᵢ    |    γ± = (γ₊^(ν₊) · γ₋^(ν₋))^(1/(ν₊+ν₋))")
                }
            }
        }
    }
}

@Composable
private fun EquationLine(title: String, formula: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = TextDark
        )
        Text(
            text = formula,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
