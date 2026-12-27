package com.example.ui.calculators.physical.shelflife

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.abs

private enum class Q10DurationUnit(val label: String, val toDays: Double) {
    DAYS("Days", 1.0),
    WEEKS("Weeks", 7.0),
    MONTHS("Months", 30.4375),
    YEARS("Years", 365.25)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Q10AsapTabContent(
    state: ShelfLifeUiState,
    viewModel: ShelfLifeViewModel
) {
    var subMode by remember { mutableIntStateOf(0) } // 0 = Q10, 1 = ASAP

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .testTag("shelf_life_tab_content_q10_asap"),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = subMode == 0,
                        onClick = { subMode = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            activeContentColor = PrimaryPurple
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("q10_asap_mode_q10")
                    ) {
                        Text("Q₁₀ (ASTM F1980)", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                    SegmentedButton(
                        selected = subMode == 1,
                        onClick = { subMode = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = ScienceTeal.copy(alpha = 0.14f),
                            activeContentColor = ScienceTeal
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("q10_asap_mode_asap")
                    ) {
                        Text("ASAP (Temp + RH)", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                }
            }

            if (subMode == 0) {
                item { Q10SubModeContent(state = state, viewModel = viewModel) }
            } else {
                item { AsapSubModeContent(state = state, viewModel = viewModel) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Q10SubModeContent(
    state: ShelfLifeUiState,
    viewModel: ShelfLifeViewModel
) {
    val q = state.q10Result
    var durUnit by remember { mutableStateOf(Q10DurationUnit.DAYS) }

    var tStorageDraft by remember(state.activeStudyId, state.q10StorageTempC) {
        mutableStateOf(fmtInputClean(state.q10StorageTempC))
    }
    var tAccelDraft by remember(state.activeStudyId, state.q10AccelTempC) {
        mutableStateOf(fmtInputClean(state.q10AccelTempC))
    }
    var q10Draft by remember(state.activeStudyId, state.q10Value) {
        mutableStateOf(fmtShelfNum(state.q10Value, 2).trimEnd('0').trimEnd('.').ifBlank { "2" })
    }
    var durationDraft by remember(state.activeStudyId, durUnit) {
        mutableStateOf(fmtInputClean(state.q10InputDurationDays / durUnit.toDays))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Inputs Card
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
                    text = "ASTM F1980 Accelerated Aging",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextDark
                )

                // Bidirectional Toggle
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !state.q10PredictRealTime,
                        onClick = { viewModel.setQ10PredictRealTime(false) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            activeContentColor = PrimaryPurple
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("q10_mode_plan_oven")
                    ) {
                        Text("Plan Oven Test", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                    SegmentedButton(
                        selected = state.q10PredictRealTime,
                        onClick = { viewModel.setQ10PredictRealTime(true) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = ScienceTeal.copy(alpha = 0.14f),
                            activeContentColor = ScienceTeal
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("q10_mode_predict_shelf")
                    ) {
                        Text("Predict Shelf-Life", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                }

                // T_storage & T_accel
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = tStorageDraft,
                        onValueChange = { txt ->
                            tStorageDraft = txt
                            txt.replace(",", ".").toDoubleOrNull()?.let(viewModel::setQ10StorageTempC)
                        },
                        label = { Text("T_storage (°C)", maxLines = 1) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tAccelDraft,
                        onValueChange = { txt ->
                            tAccelDraft = txt
                            txt.replace(",", ".").toDoubleOrNull()?.let(viewModel::setQ10AccelTempC)
                        },
                        label = { Text("T_accel (°C)", maxLines = 1) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Q10 field + preset hint chips + Sync from Arrhenius
                OutlinedTextField(
                    value = q10Draft,
                    onValueChange = { txt ->
                        q10Draft = txt
                        txt.replace(",", ".").toDoubleOrNull()?.let(viewModel::setQ10Value)
                    },
                    label = { Text("Q₁₀ Temperature Factor") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("q10_factor_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(2.0 to "2.0 ASTM Std", 1.8 to "1.8", 2.5 to "2.5").forEach { (v, lbl) ->
                        FilterChip(
                            selected = abs(state.q10Value - v) < 0.01,
                            onClick = {
                                viewModel.setQ10Value(v)
                                q10Draft = fmtInputClean(v)
                            },
                            label = { Text(lbl, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    if (state.arrheniusResult.isValid) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                viewModel.syncQ10FromArrheniusEa()
                                q10Draft = fmtShelfNum(state.arrheniusResult.effectiveQ10, 2)
                            },
                            leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = {
                                Text(
                                    text = "Sync Q₁₀ from Arrhenius Eₐ",
                                    maxLines = 1,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ScienceTeal.copy(alpha = 0.12f),
                                labelColor = ScienceTeal
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("q10_sync_from_arrhenius")
                        )
                    }
                }

                // Duration + unit selector
                OutlinedTextField(
                    value = durationDraft,
                    onValueChange = { txt ->
                        durationDraft = txt
                        txt.replace(",", ".").toDoubleOrNull()?.let { v ->
                            viewModel.setQ10InputDurationDays(v * durUnit.toDays)
                        }
                    },
                    label = {
                        Text(
                            if (state.q10PredictRealTime) "Survived Oven Duration (${durUnit.label})"
                            else "Target Real-Time Shelf-Life (${durUnit.label})"
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Q10DurationUnit.entries.forEach { u ->
                        FilterChip(
                            selected = durUnit == u,
                            onClick = {
                                durUnit = u
                                durationDraft = fmtInputClean(state.q10InputDurationDays / u.toDays)
                            },
                            label = { Text(u.label, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        // Domain-Aware Caution Banner
        AnimatedVisibility(visible = q.isValid && q.isHighTempCaution && q.cautionMessage != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ShelfLifeLcbAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, ShelfLifeLcbAmber.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("q10_high_temp_caution")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = "High temperature caution", tint = Color(0xFFB45309))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "High-Temperature Caution (${state.domain.label})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF92400E)
                        )
                        Text(
                            text = q.cautionMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF78350F)
                        )
                    }
                }
            }
        }

        // Highlighted Result Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.2.dp, PrimaryPurple.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("q10_result_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (q.isValid) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = PrimaryPurple.copy(alpha = 0.08f),
                            modifier = Modifier.weight(0.95f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Acceleration Factor (AF)", style = MaterialTheme.typography.labelSmall, color = PrimaryPurple)
                                Text(
                                    text = String.format(Locale.US, "%.2f×", q.accelerationFactor),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = PrimaryPurple
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ScienceTeal.copy(alpha = 0.10f),
                            modifier = Modifier.weight(1.25f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = if (state.q10PredictRealTime) "Real-Time Shelf-Life" else "Required Oven Days",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ScienceTeal
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f days", q.resultDurationDays),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = ScienceTeal
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatPill(
                            label = "Weeks",
                            value = String.format(Locale.US, "%.1f wk", q.resultDurationDays / 7.0),
                            modifier = Modifier.weight(1f)
                        )
                        StatPill(
                            label = "Months",
                            value = String.format(Locale.US, "%.1f mo", q.resultDurationDays / 30.4375),
                            modifier = Modifier.weight(1f)
                        )
                        StatPill(
                            label = "Years",
                            value = String.format(Locale.US, "%.2f yr", q.resultDurationDays / 365.25),
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Text(
                        text = q.errorMessage ?: "Enter valid Q₁₀ parameters.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AsapSubModeContent(
    state: ShelfLifeUiState,
    viewModel: ShelfLifeViewModel
) {
    val asap = state.asapResult
    var lnADraft by remember(state.activeStudyId, state.asapLnA) { mutableStateOf(fmtInputClean(state.asapLnA)) }
    var eaDraft by remember(state.activeStudyId, state.asapEaKjPerMol) { mutableStateOf(fmtInputClean(state.asapEaKjPerMol)) }
    var bDraft by remember(state.activeStudyId, state.asapHumidityB) { mutableStateOf(fmtInputClean(state.asapHumidityB)) }
    var tStoreDraft by remember(state.activeStudyId, state.asapStorageTempC) { mutableStateOf(fmtInputClean(state.asapStorageTempC)) }
    var rhStoreDraft by remember(state.activeStudyId, state.asapStorageRhPercent) { mutableStateOf(fmtInputClean(state.asapStorageRhPercent)) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    text = "Moisture-Modified Arrhenius (ASAP / Waterman)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextDark
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !state.asapUseDirectParams,
                        onClick = { viewModel.setAsapUseDirectParams(false) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("asap_mode_regression")
                    ) {
                        Text("Fit (T, RH, k) Data", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                    }
                    SegmentedButton(
                        selected = state.asapUseDirectParams,
                        onClick = { viewModel.setAsapUseDirectParams(true) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("asap_mode_direct")
                    ) {
                        Text("Direct (ln A, Eₐ, B)", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                    }
                }

                if (!state.asapUseDirectParams) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Experimental Grid (${state.asapPoints.size} rows, need ≥ 3)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextDark
                        )
                        OutlinedButton(
                            onClick = { viewModel.addAsapPoint() },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    state.asapPoints.forEach { pt ->
                        AsapPointRow(
                            point = pt,
                            onUpdate = { t, rh, k -> viewModel.updateAsapPoint(pt.id, t, rh, k) },
                            onDelete = { viewModel.removeAsapPoint(pt.id) }
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = lnADraft,
                            onValueChange = { txt ->
                                lnADraft = txt
                                txt.replace(",", ".").toDoubleOrNull()?.let(viewModel::setAsapLnA)
                            },
                            label = { Text("ln A") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = eaDraft,
                            onValueChange = { txt ->
                                eaDraft = txt
                                txt.replace(",", ".").toDoubleOrNull()?.let(viewModel::setAsapEaKjPerMol)
                            },
                            label = { Text("Eₐ (kJ/mol)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1.1f)
                        )
                        OutlinedTextField(
                            value = bDraft,
                            onValueChange = { txt ->
                                bDraft = txt
                                txt.replace(",", ".").toDoubleOrNull()?.let(viewModel::setAsapHumidityB)
                            },
                            label = { Text("B (%RH⁻¹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(10.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(color = OutlineColor.copy(alpha = 0.6f))

                Text(
                    text = "Target ICH Climate Zone (T_storage, RH_storage)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextDark
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        Triple(4.0, 40.0, "4 °C / 40%"),
                        Triple(25.0, 60.0, "25 °C / 60%"),
                        Triple(30.0, 65.0, "30 °C / 65%"),
                        Triple(30.0, 75.0, "30 °C / 75%")
                    ).forEach { (t, rh, lbl) ->
                        FilterChip(
                            selected = abs(state.asapStorageTempC - t) < 0.2 && abs(state.asapStorageRhPercent - rh) < 0.5,
                            onClick = {
                                viewModel.setAsapStorageTempC(t)
                                viewModel.setAsapStorageRhPercent(rh)
                                tStoreDraft = fmtInputClean(t)
                                rhStoreDraft = fmtInputClean(rh)
                            },
                            label = { Text(lbl, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                selectedLabelColor = ScienceTeal
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = tStoreDraft,
                        onValueChange = { txt ->
                            tStoreDraft = txt
                            txt.replace(",", ".").toDoubleOrNull()?.let(viewModel::setAsapStorageTempC)
                        },
                        label = { Text("T_storage (°C)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rhStoreDraft,
                        onValueChange = { txt ->
                            rhStoreDraft = txt
                            txt.replace(",", ".").toDoubleOrNull()?.let(viewModel::setAsapStorageRhPercent)
                        },
                        label = { Text("RH_storage (%)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // ASAP Results Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.2.dp, ScienceTeal.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("asap_result_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (asap.isValid) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ScienceTeal.copy(alpha = 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Predicted Shelf-Life at ${fmtShelfNum(state.asapStorageTempC, 0)} °C / ${fmtShelfNum(state.asapStorageRhPercent, 0)}% RH",
                                style = MaterialTheme.typography.labelSmall,
                                color = ScienceTeal
                            )
                            Text(
                                text = asap.shelfLifeDays?.let { fmtHumanDurationDays(it) } ?: "—",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = ScienceTeal
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatPill(
                            label = "Eₐ (kJ/mol)",
                            value = fmtShelfNum(asap.eaKjPerMol, 2),
                            valueColor = PrimaryPurple,
                            modifier = Modifier.weight(1f)
                        )
                        StatPill(
                            label = "B (%RH⁻¹)",
                            value = fmtShelfNum(asap.humidityCoeffB, 4),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatPill(label = "ln A", value = fmtShelfNum(asap.lnA, 2), modifier = Modifier.weight(1f))
                        StatPill(label = "R²", value = fmtShelfNum(asap.rSquared, 4), modifier = Modifier.weight(1f))
                        StatPill(label = "k(storage)", value = fmtShelfRate(asap.kAtStorage), modifier = Modifier.weight(1.2f))
                    }
                } else {
                    Text(
                        text = asap.errorMessage ?: "Enter at least 3 non-collinear (T, RH, k) points.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun AsapPointRow(
    point: AsapPoint,
    onUpdate: (Double, Double, Double) -> Unit,
    onDelete: () -> Unit
) {
    var tDraft by remember(point.id) { mutableStateOf(fmtInputClean(point.tempC)) }
    var rhDraft by remember(point.id) { mutableStateOf(fmtInputClean(point.rhPercent)) }
    var kDraft by remember(point.id) { mutableStateOf(fmtShelfRate(point.rateK)) }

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
                val rh = rhDraft.replace(",", ".").toDoubleOrNull()
                val k = kDraft.replace(",", ".").toDoubleOrNull()
                if (t != null && rh != null && k != null) onUpdate(t, rh, k)
            },
            label = { Text("T °C") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(8.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(0.8f)
        )
        OutlinedTextField(
            value = rhDraft,
            onValueChange = { txt ->
                rhDraft = txt
                val t = tDraft.replace(",", ".").toDoubleOrNull()
                val rh = txt.replace(",", ".").toDoubleOrNull()
                val k = kDraft.replace(",", ".").toDoubleOrNull()
                if (t != null && rh != null && k != null) onUpdate(t, rh, k)
            },
            label = { Text("RH%") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(8.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(0.8f)
        )
        OutlinedTextField(
            value = kDraft,
            onValueChange = { txt ->
                kDraft = txt
                val t = tDraft.replace(",", ".").toDoubleOrNull()
                val rh = rhDraft.replace(",", ".").toDoubleOrNull()
                val k = txt.replace(",", ".").toDoubleOrNull()
                if (t != null && rh != null && k != null) onUpdate(t, rh, k)
            },
            label = { Text("k") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(8.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(1.25f)
        )
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Close, contentDescription = "Delete ASAP row", tint = ShelfLifeTextMuted, modifier = Modifier.size(18.dp))
        }
    }
}
