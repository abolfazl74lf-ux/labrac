package com.example.ui.calculators.physical.shelflife

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArrheniusTabContent(
    state: ShelfLifeUiState,
    viewModel: ShelfLifeViewModel
) {
    val arr = state.arrheniusResult
    var customTempDraft by remember(state.activeStudyId, state.arrheniusStorageTempC) {
        mutableStateOf(fmtInputClean(state.arrheniusStorageTempC))
    }
    var showCustomSpec by remember(state.activeStudyId) { mutableStateOf(false) }
    var customSpecDraft by remember(state.activeStudyId, state.specLowerFraction) {
        mutableStateOf(String.format(Locale.US, "%.1f", state.specLowerFraction * 100.0))
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .testTag("shelf_life_tab_content_arrhenius"),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Input Mode Switcher + Order & Spec
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Arrhenius Input Mode",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextDark
                        )

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !state.arrheniusUseTempGroups,
                                onClick = { viewModel.setArrheniusUseTempGroups(false) },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    activeContentColor = PrimaryPurple
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("arr_mode_direct")
                            ) {
                                Text("Direct (T °C, k)", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                            SegmentedButton(
                                selected = state.arrheniusUseTempGroups,
                                onClick = { viewModel.setArrheniusUseTempGroups(true) },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                    activeContentColor = ScienceTeal
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("arr_mode_groups")
                            ) {
                                Text("Multi-Temp Raw (t, C)", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                            }
                        }

                        // Kinetic Order Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Order",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ShelfLifeTextMuted,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                            KineticOrder.entries.forEach { order ->
                                FilterChip(
                                    selected = state.arrheniusOrder == order,
                                    onClick = { viewModel.setArrheniusOrder(order) },
                                    label = { Text(order.shortLabel, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                        selectedLabelColor = PrimaryPurple
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("arr_order_${order.name.lowercase()}")
                                )
                            }
                        }

                        // Failure Spec Chips
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val specs = listOf(0.90 to "90% (t₉₀)", 0.95 to "95% (t₉₅)")
                            specs.forEach { (frac, label) ->
                                FilterChip(
                                    selected = !showCustomSpec && abs(state.specLowerFraction - frac) < 0.002,
                                    onClick = {
                                        showCustomSpec = false
                                        viewModel.setSpecLowerFraction(frac)
                                    },
                                    label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                            val isOther = specs.none { abs(state.specLowerFraction - it.first) < 0.002 }
                            FilterChip(
                                selected = showCustomSpec || isOther,
                                onClick = {
                                    showCustomSpec = !showCustomSpec
                                    customSpecDraft = String.format(Locale.US, "%.1f", state.specLowerFraction * 100.0)
                                },
                                label = { Text("Custom %", maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }

                        AnimatedVisibility(visible = showCustomSpec) {
                            OutlinedTextField(
                                value = customSpecDraft,
                                onValueChange = { txt ->
                                    customSpecDraft = txt
                                    txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.setSpecLowerFraction(it / 100.0) }
                                },
                                label = { Text("Failure Spec Limit (%)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(10.dp),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (!state.arrheniusUseTempGroups) {
                            // Rate unit chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "k Unit",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ShelfLifeTextMuted,
                                    modifier = Modifier.padding(end = 2.dp)
                                )
                                TimeUnitOption.entries.forEach { u ->
                                    FilterChip(
                                        selected = state.arrheniusRateUnit == u,
                                        onClick = { viewModel.setArrheniusRateUnit(u) },
                                        label = { Text("${u.shortLabel}⁻¹", maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = OutlineColor.copy(alpha = 0.6f))

                        // Dynamic input editor depending on mode
                        if (!state.arrheniusUseTempGroups) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Direct (T °C, k) Pairs",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextDark
                                )
                                OutlinedButton(
                                    onClick = { viewModel.addArrheniusPoint() },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("arr_add_point_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add T", style = MaterialTheme.typography.labelMedium)
                                }
                            }

                            state.arrheniusPoints.forEach { pt ->
                                ArrheniusDirectPointRow(
                                    point = pt,
                                    onUpdate = { t, k -> viewModel.updateArrheniusPoint(pt.id, t, k) },
                                    onDelete = { viewModel.removeArrheniusPoint(pt.id) }
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Temperature Groups (${state.arrheniusTempGroups.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextDark
                                )
                                OutlinedButton(
                                    onClick = {
                                        val nextT = (state.arrheniusTempGroups.maxOfOrNull { it.tempC } ?: 30.0) + 10.0
                                        viewModel.addArrheniusTempGroup(nextT)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("arr_add_group_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Temp Group", style = MaterialTheme.typography.labelMedium)
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.arrheniusTempGroups.forEach { grp ->
                                    ArrheniusTempGroupCard(
                                        group = grp,
                                        order = state.arrheniusOrder,
                                        timeUnit = state.arrheniusRateUnit,
                                        onTempChange = { newT -> viewModel.updateArrheniusTempGroupTemp(grp.id, newT) },
                                        onDeleteGroup = { viewModel.removeArrheniusTempGroup(grp.id) },
                                        onAddPoint = { viewModel.addPointToTempGroup(grp.id) },
                                        onUpdatePoint = { pid, t, v -> viewModel.updatePointInTempGroup(grp.id, pid, t, v) },
                                        onDeletePoint = { pid -> viewModel.removePointFromTempGroup(grp.id, pid) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Target Storage Temperature Selector
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Target Storage Temperature (T_storage)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextDark
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                4.0 to "4 °C Fridge",
                                20.0 to "20 °C",
                                25.0 to "25 °C Room",
                                30.0 to "30 °C Zone IV"
                            ).forEach { (temp, label) ->
                                FilterChip(
                                    selected = abs(state.arrheniusStorageTempC - temp) < 0.05,
                                    onClick = {
                                        viewModel.setArrheniusStorageTempC(temp)
                                        customTempDraft = fmtInputClean(temp)
                                    },
                                    label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                        selectedLabelColor = ScienceTeal
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customTempDraft,
                            onValueChange = { txt ->
                                customTempDraft = txt
                                txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.setArrheniusStorageTempC(it) }
                            },
                            label = { Text("Custom Storage T (°C)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("arr_storage_temp_input")
                        )
                    }
                }
            }

            // 3. Highlighted Arrhenius Extrapolation Results Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.2.dp, ScienceTeal.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("arr_results_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Arrhenius Extrapolation Results",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextDark
                        )

                        if (arr.isValid) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ScienceTeal.copy(alpha = 0.10f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Predicted Storage Shelf-Life at ${fmtShelfNum(state.arrheniusStorageTempC, 1)} °C",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ScienceTeal
                                    )
                                    Text(
                                        text = arr.shelfLifeDays?.let { fmtHumanDurationDays(it) } ?: "—",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = ScienceTeal
                                    )
                                }
                            }

                            val eaValue = buildString {
                                append("${fmtShelfNum(arr.eaKjPerMol, 2)} kJ/mol")
                                arr.eaStandardErrorKj?.let { append(" ± ${fmtShelfNum(it, 2)}") }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatPill(
                                        label = "Eₐ (${fmtShelfNum(arr.eaKcalPerMol, 2)} kcal/mol)",
                                        value = eaValue,
                                        valueColor = PrimaryPurple,
                                        modifier = Modifier.weight(1.4f)
                                    )
                                    StatPill(
                                        label = "R²",
                                        value = fmtShelfNum(arr.rSquared, 4),
                                        modifier = Modifier.weight(0.75f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatPill(
                                        label = "ln A",
                                        value = fmtShelfNum(arr.lnA, 2),
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatPill(
                                        label = "k(${fmtShelfNum(state.arrheniusStorageTempC, 0)} °C)",
                                        value = fmtShelfRate(arr.kAtStorage),
                                        modifier = Modifier.weight(1.2f)
                                    )
                                    StatPill(
                                        label = "Q₁₀ (25→35)",
                                        value = fmtShelfNum(arr.effectiveQ10, 2),
                                        valueColor = ScienceTeal,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            // Handy sync actions connecting Arrhenius -> Tab 3 & MKT
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::syncQ10FromArrheniusEa,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Sync Q₁₀ to Tab 3", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = viewModel::syncEaFromArrhenius,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Sync Eₐ to MKT", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        } else {
                            Text(
                                text = arr.errorMessage ?: "Enter at least 2 valid temperatures to fit Arrhenius.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // 4. Interactive Arrhenius Plot
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Arrhenius Plot: ln(k) vs 1000/T (K⁻¹)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextDark
                        )
                        ArrheniusPlotChart(
                            result = arr,
                            storageTempC = state.arrheniusStorageTempC
                        )
                    }
                }
            }

            // 5. Temperature Sensitivity Table Card
            if (arr.isValid && arr.sensitivityTable.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, OutlineColor),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("arr_sensitivity_table")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Temperature Sensitivity Table",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextDark
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(BackgroundLight, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("Temp", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.8f))
                                Text("k(T)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1.2f), textAlign = TextAlign.End)
                                Text("Shelf-Life", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1.2f), textAlign = TextAlign.End)
                                Text("vs 25 °C", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.85f), textAlign = TextAlign.End)
                            }

                            arr.sensitivityTable.forEachIndexed { idx, row ->
                                val isTarget = abs(row.tempC - state.arrheniusStorageTempC) < 0.5
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isTarget) ScienceTeal.copy(alpha = 0.10f) else Color.Transparent,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${fmtShelfNum(row.tempC, 0)} °C",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isTarget) FontWeight.Bold else FontWeight.Medium,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (isTarget) ScienceTeal else TextDark,
                                            modifier = Modifier.weight(0.8f)
                                        )
                                        Text(
                                            text = fmtShelfRate(row.rateK),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.weight(1.2f),
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = row.shelfLifeDays?.let { days ->
                                                if (days >= 730.0) String.format(Locale.US, "%.2f yr", days / 365.25)
                                                else String.format(Locale.US, "%.0f d", days)
                                            } ?: "—",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = PrimaryPurple,
                                            modifier = Modifier.weight(1.2f),
                                            textAlign = TextAlign.End
                                        )
                                        Text(
                                            text = row.accelerationVs25C?.let { String.format(Locale.US, "%.2f×", it) } ?: "—",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = ShelfLifeTextMuted,
                                            modifier = Modifier.weight(0.85f),
                                            textAlign = TextAlign.End
                                        )
                                    }
                                }
                                if (idx < arr.sensitivityTable.lastIndex) {
                                    HorizontalDivider(color = OutlineColor.copy(alpha = 0.4f))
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
private fun ArrheniusDirectPointRow(
    point: ArrheniusPoint,
    onUpdate: (Double, Double) -> Unit,
    onDelete: () -> Unit
) {
    var tempDraft by remember(point.id) { mutableStateOf(fmtInputClean(point.tempC)) }
    var kDraft by remember(point.id) { mutableStateOf(fmtShelfRate(point.rateK)) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = tempDraft,
            onValueChange = { txt ->
                tempDraft = txt
                val t = txt.replace(",", ".").toDoubleOrNull()
                val k = kDraft.replace(",", ".").toDoubleOrNull()
                if (t != null && k != null) onUpdate(t, k)
            },
            label = { Text("T (°C)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(10.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(0.85f)
        )
        OutlinedTextField(
            value = kDraft,
            onValueChange = { txt ->
                kDraft = txt
                val t = tempDraft.replace(",", ".").toDoubleOrNull()
                val k = txt.replace(",", ".").toDoubleOrNull()
                if (t != null && k != null) onUpdate(t, k)
            },
            label = { Text("Rate constant k") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(10.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(1.25f)
        )
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Close, contentDescription = "Delete temperature row", tint = ShelfLifeTextMuted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ArrheniusTempGroupCard(
    group: TempGroupDataset,
    order: KineticOrder,
    timeUnit: TimeUnitOption,
    onTempChange: (Double) -> Unit,
    onDeleteGroup: () -> Unit,
    onAddPoint: () -> Unit,
    onUpdatePoint: (String, Double, Double) -> Unit,
    onDeletePoint: (String) -> Unit
) {
    var tempDraft by remember(group.id) { mutableStateOf(fmtInputClean(group.tempC)) }
    val groupFit = remember(group.points, order) {
        val dummySpec = (group.points.firstOrNull()?.value ?: 100.0) * 0.90
        ShelfLifeEngine.fitSingleOrder(group.points, order, specLowerValue = dummySpec)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = BackgroundLight,
        border = BorderStroke(1.dp, OutlineColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = tempDraft,
                    onValueChange = { txt ->
                        tempDraft = txt
                        txt.replace(",", ".").toDoubleOrNull()?.let(onTempChange)
                    },
                    label = { Text("T (°C)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(8.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    modifier = Modifier.weight(0.8f)
                )
                Column(modifier = Modifier.weight(1.4f)) {
                    if (groupFit.isValid && groupFit.k > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ShelfLifeBestGreen.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "k = ${fmtShelfRate(groupFit.k)} ${rateUnitLabel(order, timeUnit)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = ShelfLifeBestGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "R² = ${fmtShelfNum(groupFit.rSquared, 4)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = ShelfLifeTextMuted
                        )
                    } else {
                        Text(
                            text = groupFit.errorMessage ?: "Need positive decay slope",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2
                        )
                    }
                }
                IconButton(onClick = onDeleteGroup) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove temperature group", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
            }

            group.points.forEach { pt ->
                var tDraft by remember(pt.id) { mutableStateOf(fmtInputClean(pt.time)) }
                var vDraft by remember(pt.id) { mutableStateOf(fmtInputClean(pt.value)) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = tDraft,
                        onValueChange = { txt ->
                            tDraft = txt
                            val t = txt.replace(",", ".").toDoubleOrNull()
                            val v = vDraft.replace(",", ".").toDoubleOrNull()
                            if (t != null && v != null) onUpdatePoint(pt.id, t, v)
                        },
                        placeholder = { Text("t") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(8.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = vDraft,
                        onValueChange = { txt ->
                            vDraft = txt
                            val t = tDraft.replace(",", ".").toDoubleOrNull()
                            val v = txt.replace(",", ".").toDoubleOrNull()
                            if (t != null && v != null) onUpdatePoint(pt.id, t, v)
                        },
                        placeholder = { Text("C") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(8.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onDeletePoint(pt.id) }) {
                        Icon(Icons.Default.Close, contentDescription = "Remove point", tint = ShelfLifeTextMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            OutlinedButton(
                onClick = onAddPoint,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add (t, C) Point", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
