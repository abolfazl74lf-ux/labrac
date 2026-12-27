package com.example.ui.calculators.physical.shelflife

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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

@Composable
fun AppliedTabContent(
    state: ShelfLifeUiState,
    viewModel: ShelfLifeViewModel
) {
    // Map ViewModel appliedSubTab (0=MKT, 1=WVTR, 2=Weibull, 3=Microbial) into 3-way selector
    val mainSubIndex = when (state.appliedSubTab) {
        0 -> 0
        1 -> 1
        else -> 2
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .testTag("shelf_life_tab_content_applied"),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = mainSubIndex == 0,
                        onClick = { viewModel.selectAppliedSubTab(0) },
                        shape = SegmentedButtonDefaults.itemShape(0, 3),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            activeContentColor = PrimaryPurple
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("applied_sub_mkt")
                    ) {
                        Text("MKT", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                    SegmentedButton(
                        selected = mainSubIndex == 1,
                        onClick = { viewModel.selectAppliedSubTab(1) },
                        shape = SegmentedButtonDefaults.itemShape(1, 3),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = ScienceTeal.copy(alpha = 0.14f),
                            activeContentColor = ScienceTeal
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("applied_sub_wvtr")
                    ) {
                        Text("WVTR", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                    SegmentedButton(
                        selected = mainSubIndex == 2,
                        onClick = {
                            if (state.appliedSubTab < 2) viewModel.selectAppliedSubTab(2)
                        },
                        shape = SegmentedButtonDefaults.itemShape(2, 3),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            activeContentColor = PrimaryPurple
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("applied_sub_weibull_bio")
                    ) {
                        Text("Weibull / Bio", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                    }
                }
            }

            when (mainSubIndex) {
                0 -> item { MktSubModeContent(state = state, viewModel = viewModel) }
                1 -> item { WvtrSubModeContent(state = state, viewModel = viewModel) }
                else -> item { WeibullBioSubModeContent(state = state, viewModel = viewModel) }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Sub-Mode A: Mean Kinetic Temperature & Excursion (MKT — USP <1079>)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MktSubModeContent(
    state: ShelfLifeUiState,
    viewModel: ShelfLifeViewModel
) {
    val mkt = state.mktResult
    var eaDraft by remember(state.activeStudyId, state.mktEaKjPerMol) { mutableStateOf(fmtInputClean(state.mktEaKjPerMol)) }
    var nomTDraft by remember(state.activeStudyId, state.mktNominalTempC) { mutableStateOf(fmtInputClean(state.mktNominalTempC)) }
    var baselineDraft by remember(state.activeStudyId, state.mktBaselineShelfLifeDays) {
        mutableStateOf(state.mktBaselineShelfLifeDays?.let { fmtInputClean(it) }.orEmpty())
    }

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
                    text = "Mean Kinetic Temperature (USP <1079>)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextDark
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = eaDraft,
                        onValueChange = { txt ->
                            eaDraft = txt
                            txt.replace(",", ".").toDoubleOrNull()?.let(viewModel::setMktEaKjPerMol)
                        },
                        label = { Text("Eₐ (kJ/mol)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = nomTDraft,
                        onValueChange = { txt ->
                            nomTDraft = txt
                            txt.replace(",", ".").toDoubleOrNull()?.let(viewModel::setMktNominalTempC)
                        },
                        label = { Text("Nominal T (°C)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f)
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = abs(state.mktEaKjPerMol - 83.144) < 0.05,
                        onClick = {
                            viewModel.setMktEaKjPerMol(83.144)
                            eaDraft = "83.144"
                        },
                        label = { Text("83.144 USP Default", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    if (state.arrheniusResult.isValid) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                viewModel.syncEaFromArrhenius()
                                eaDraft = fmtShelfNum(state.arrheniusResult.eaKjPerMol, 2)
                            },
                            leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Sync Eₐ from Arrhenius", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ScienceTeal.copy(alpha = 0.12f),
                                labelColor = ScienceTeal
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = baselineDraft,
                    onValueChange = { txt ->
                        baselineDraft = txt
                        viewModel.setMktBaselineShelfLifeDays(txt.replace(",", ".").toDoubleOrNull())
                    },
                    label = { Text("Baseline Shelf-Life at Nominal T (days, optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(color = OutlineColor.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Excursion Segments (${state.mktSegments.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = TextDark
                    )
                    OutlinedButton(
                        onClick = { viewModel.addMktSegment() },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Segment", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                    }
                }

                state.mktSegments.forEach { seg ->
                    MktSegmentRow(
                        segment = seg,
                        onUpdate = { t, d, u -> viewModel.updateMktSegment(seg.id, t, d, u) },
                        onDelete = { viewModel.removeMktSegment(seg.id) }
                    )
                }
            }
        }

        // Result Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.2.dp, PrimaryPurple.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mkt_result_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (mkt.isValid) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = PrimaryPurple.copy(alpha = 0.08f),
                            modifier = Modifier.weight(1.1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Weighted MKT", style = MaterialTheme.typography.labelSmall, color = PrimaryPurple)
                                Text(
                                    text = String.format(Locale.US, "%.2f °C", mkt.mktCelsius),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = PrimaryPurple
                                )
                            }
                        }
                        StatPill(
                            label = "Arithmetic Mean",
                            value = String.format(Locale.US, "%.2f °C", mkt.arithmeticMeanCelsius),
                            modifier = Modifier.weight(0.9f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatPill(
                            label = "Total Elapsed",
                            value = String.format(Locale.US, "%.1f hr (%.1f d)", mkt.totalDurationHours, mkt.totalDurationHours / 24.0),
                            modifier = Modifier.weight(1f)
                        )
                        StatPill(
                            label = "Nominal Days Consumed",
                            value = String.format(Locale.US, "%.2f d", mkt.equivalentNominalDays),
                            valueColor = ShelfLifeLcbAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val baseline = state.mktBaselineShelfLifeDays
                    if (baseline != null && baseline > 0.0 && mkt.remainingShelfLifeDays != null) {
                        val consumedFrac = (mkt.equivalentNominalDays / baseline).toFloat().coerceIn(0f, 1f)
                        val barColor = when {
                            consumedFrac >= 0.75f -> ShelfLifeSpecRed
                            consumedFrac >= 0.35f -> ShelfLifeLcbAmber
                            else -> ShelfLifeBestGreen
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Remaining Shelf-Life: ${fmtHumanDurationDays(mkt.remainingShelfLifeDays)}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = barColor
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f%% used", consumedFrac * 100f),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = ShelfLifeTextMuted
                                )
                            }
                            LinearProgressIndicator(
                                progress = { consumedFrac },
                                color = barColor,
                                trackColor = barColor.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                } else {
                    Text(
                        text = mkt.errorMessage ?: "Add valid temperature excursion segments.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun MktSegmentRow(
    segment: ExcursionSegment,
    onUpdate: (Double, Double, TimeUnitOption) -> Unit,
    onDelete: () -> Unit
) {
    var tempDraft by remember(segment.id) { mutableStateOf(fmtInputClean(segment.tempC)) }
    var durDraft by remember(segment.id) { mutableStateOf(fmtInputClean(segment.duration)) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        OutlinedTextField(
            value = tempDraft,
            onValueChange = { txt ->
                tempDraft = txt
                val t = txt.replace(",", ".").toDoubleOrNull()
                val d = durDraft.replace(",", ".").toDoubleOrNull()
                if (t != null && d != null) onUpdate(t, d, segment.unit)
            },
            label = { Text("T °C") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(8.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(0.9f)
        )
        OutlinedTextField(
            value = durDraft,
            onValueChange = { txt ->
                durDraft = txt
                val t = tempDraft.replace(",", ".").toDoubleOrNull()
                val d = txt.replace(",", ".").toDoubleOrNull()
                if (t != null && d != null) onUpdate(t, d, segment.unit)
            },
            label = { Text("Duration") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(8.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(0.95f)
        )
        FilterChip(
            selected = segment.unit == TimeUnitOption.HOURS || segment.unit == TimeUnitOption.DAYS,
            onClick = {
                val nextUnit = if (segment.unit == TimeUnitOption.HOURS) TimeUnitOption.DAYS else TimeUnitOption.HOURS
                onUpdate(segment.tempC, segment.duration, nextUnit)
            },
            label = { Text(segment.unit.shortLabel, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.heightIn(min = 48.dp)
        )
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Close, contentDescription = "Remove segment", tint = ShelfLifeTextMuted, modifier = Modifier.size(18.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Sub-Mode B: Moisture-Ingress Packaging (Labuza WVTR)
// ---------------------------------------------------------------------------

@Composable
private fun WvtrSubModeContent(
    state: ShelfLifeUiState,
    viewModel: ShelfLifeViewModel
) {
    val w = state.wvtrResult
    var useCm2 by remember { mutableStateOf(false) }

    var wsDraft by remember(state.activeStudyId, state.wvtrDrySolidWeightG) { mutableStateOf(fmtInputClean(state.wvtrDrySolidWeightG)) }
    var areaDraft by remember(state.activeStudyId, useCm2) {
        val display = if (useCm2) state.wvtrPackageAreaM2 * 10000.0 else state.wvtrPackageAreaM2
        mutableStateOf(fmtInputClean(display))
    }
    var wvtrDraft by remember(state.activeStudyId, state.wvtrRateGPerM2Day) { mutableStateOf(fmtInputClean(state.wvtrRateGPerM2Day)) }
    var dRhTestDraft by remember(state.activeStudyId, state.wvtrRhTestDeltaPercent) { mutableStateOf(fmtInputClean(state.wvtrRhTestDeltaPercent)) }
    var rhOutDraft by remember(state.activeStudyId, state.wvtrRhOutPercent) { mutableStateOf(fmtInputClean(state.wvtrRhOutPercent)) }
    var awDraft by remember(state.activeStudyId, state.wvtrInitialAw) { mutableStateOf(fmtInputClean(state.wvtrInitialAw)) }
    var miDraft by remember(state.activeStudyId, state.wvtrInitialMoisturePct) { mutableStateOf(fmtInputClean(state.wvtrInitialMoisturePct)) }
    var mcDraft by remember(state.activeStudyId, state.wvtrCriticalMoisturePct) { mutableStateOf(fmtInputClean(state.wvtrCriticalMoisturePct)) }
    var meDraft by remember(state.activeStudyId, state.wvtrEquilibriumMoisturePct) { mutableStateOf(fmtInputClean(state.wvtrEquilibriumMoisturePct)) }
    var targetMonthsDraft by remember(state.activeStudyId, state.wvtrTargetShelfLifeDays) {
        mutableStateOf(state.wvtrTargetShelfLifeDays?.let { fmtShelfNum(it / 30.4375, 1) }.orEmpty())
    }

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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Packaging Moisture (Labuza WVTR)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = useCm2,
                        onClick = { useCm2 = !useCm2 },
                        label = { Text(if (useCm2) "Area: cm²" else "Area: m²", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                TwoColDecimalRow(
                    l1 = "Dry weight Wₛ (g)", v1 = wsDraft,
                    onC1 = { txt -> wsDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateWvtrParams(drySolidWeightG = it) } },
                    l2 = if (useCm2) "Area A (cm²)" else "Area A (m²)", v2 = areaDraft,
                    onC2 = { txt ->
                        areaDraft = txt
                        txt.replace(",", ".").toDoubleOrNull()?.let { v ->
                            val m2 = if (useCm2) v / 10000.0 else v
                            viewModel.updateWvtrParams(packageAreaM2 = m2)
                        }
                    }
                )
                TwoColDecimalRow(
                    l1 = "WVTR (g/m²·day)", v1 = wvtrDraft,
                    onC1 = { txt -> wvtrDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateWvtrParams(wvtrRateGPerM2Day = it) } },
                    l2 = "Test ΔRH (%)", v2 = dRhTestDraft,
                    onC2 = { txt -> dRhTestDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateWvtrParams(rhTestDeltaPercent = it) } }
                )
                TwoColDecimalRow(
                    l1 = "Ambient RH_out (%)", v1 = rhOutDraft,
                    onC1 = { txt -> rhOutDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateWvtrParams(rhOutPercent = it) } },
                    l2 = "Initial a_w,i (0–1)", v2 = awDraft,
                    onC2 = { txt -> awDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateWvtrParams(initialAw = it) } }
                )
                TwoColDecimalRow(
                    l1 = "Initial Mᵢ (% d.b.)", v1 = miDraft,
                    onC1 = { txt -> miDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateWvtrParams(initialMoisturePct = it) } },
                    l2 = "Critical M_c (% d.b.)", v2 = mcDraft,
                    onC2 = { txt -> mcDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateWvtrParams(criticalMoisturePct = it) } }
                )
                TwoColDecimalRow(
                    l1 = "Equilibrium Mₑ (%)", v1 = meDraft,
                    onC1 = { txt -> meDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateWvtrParams(equilibriumMoisturePct = it) } },
                    l2 = "Target (months)", v2 = targetMonthsDraft,
                    onC2 = { txt ->
                        targetMonthsDraft = txt
                        val days = txt.replace(",", ".").toDoubleOrNull()?.let { it * 30.4375 }
                        viewModel.updateWvtrParams(targetShelfLifeDays = days, updateTargetExplicitly = true)
                    }
                )
            }
        }

        // Result Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.2.dp, ScienceTeal.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wvtr_result_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (w.isValid) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ScienceTeal.copy(alpha = 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Packaging Shelf-Life", style = MaterialTheme.typography.labelSmall, color = ScienceTeal)
                            Text(
                                text = fmtHumanDurationDays(w.shelfLifeDays),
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
                            label = "Critical Water Gain",
                            value = String.format(Locale.US, "%.2f g H₂O", w.criticalWaterGainGrams),
                            modifier = Modifier.weight(1f)
                        )
                        StatPill(
                            label = "Required Max WVTR",
                            value = w.requiredMaxWvtrForTarget?.let {
                                String.format(Locale.US, "≤ %.3f g/m²·d", it)
                            } ?: "—",
                            valueColor = PrimaryPurple,
                            modifier = Modifier.weight(1.1f)
                        )
                    }

                    MoistureUptakeChart(
                        result = w,
                        criticalMoisturePct = state.wvtrCriticalMoisturePct
                    )
                } else {
                    Text(
                        text = w.errorMessage ?: "Check moisture limits (Mᵢ < M_c < Mₑ).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Sub-Mode C: Weibull Failure / Sensory & Microbial Spoilage
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeibullBioSubModeContent(
    state: ShelfLifeUiState,
    viewModel: ShelfLifeViewModel
) {
    val isMicrobial = state.appliedSubTab == 3

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !isMicrobial,
                onClick = { viewModel.selectAppliedSubTab(2) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("applied_toggle_weibull")
            ) {
                Text("Weibull (B₁₀/B₅₀)", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            SegmentedButton(
                selected = isMicrobial,
                onClick = { viewModel.selectAppliedSubTab(3) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("applied_toggle_microbial")
            ) {
                Text("Microbial", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }

        if (!isMicrobial) {
            WeibullSection(state = state, viewModel = viewModel)
        } else {
            MicrobialSection(state = state, viewModel = viewModel)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeibullSection(
    state: ShelfLifeUiState,
    viewModel: ShelfLifeViewModel
) {
    val wb = state.weibullResult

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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Failure / Sensory Data (${state.weibullPoints.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark
                    )
                    OutlinedButton(
                        onClick = { viewModel.addWeibullPoint() },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        10.0 to "B₁₀ = 10%",
                        25.0 to "B₂₅ = 25%",
                        50.0 to "B₅₀ = 50%"
                    ).forEach { (pct, lbl) ->
                        FilterChip(
                            selected = abs(state.weibullTargetFailurePercent - pct) < 0.5,
                            onClick = { viewModel.setWeibullTargetFailurePercent(pct) },
                            label = { Text(lbl, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                state.weibullPoints.forEach { pt ->
                    var tDraft by remember(pt.id) { mutableStateOf(fmtInputClean(pt.time)) }
                    var fDraft by remember(pt.id) { mutableStateOf(fmtInputClean(pt.percentFailed)) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = tDraft,
                            onValueChange = { txt ->
                                tDraft = txt
                                val t = txt.replace(",", ".").toDoubleOrNull()
                                val f = fDraft.replace(",", ".").toDoubleOrNull()
                                if (t != null && f != null) viewModel.updateWeibullPoint(pt.id, t, f)
                            },
                            label = { Text("Time") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(8.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = fDraft,
                            onValueChange = { txt ->
                                fDraft = txt
                                val t = tDraft.replace(",", ".").toDoubleOrNull()
                                val f = txt.replace(",", ".").toDoubleOrNull()
                                if (t != null && f != null) viewModel.updateWeibullPoint(pt.id, t, f)
                            },
                            label = { Text("% Failed") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(8.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.removeWeibullPoint(pt.id) }) {
                            Icon(Icons.Default.Close, contentDescription = "Delete row", tint = ShelfLifeTextMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.2.dp, PrimaryPurple.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("weibull_result_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (wb.isValid) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Shape β = ${fmtShelfNum(wb.beta, 2)}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = PrimaryPurple)
                            Text("Scale η = ${fmtShelfNum(wb.eta, 2)} · R² = ${fmtShelfNum(wb.rSquared, 4)}", style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = ShelfLifeTextMuted)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ScienceTeal.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = wb.failureModeLabel.substringBefore(" ("),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = ScienceTeal,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatPill(label = "B₁₀", value = fmtShelfNum(wb.b10, 2), valueColor = ShelfLifeLcbAmber, modifier = Modifier.weight(1f))
                        StatPill(label = "B₅₀", value = fmtShelfNum(wb.b50, 2), valueColor = ScienceTeal, modifier = Modifier.weight(1f))
                        StatPill(
                            label = "Target t_${state.weibullTargetFailurePercent.toInt()}",
                            value = wb.tTarget?.let { fmtShelfNum(it, 2) } ?: "—",
                            valueColor = PrimaryPurple,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    WeibullSurvivalChart(
                        result = wb,
                        observedPoints = state.weibullPoints,
                        targetFailurePercent = state.weibullTargetFailurePercent
                    )
                } else {
                    Text(
                        text = wb.errorMessage ?: "Add at least 2 valid points (0% < failed < 100%).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun MicrobialSection(
    state: ShelfLifeUiState,
    viewModel: ShelfLifeViewModel
) {
    val mc = state.microbialResult
    var n0Draft by remember(state.activeStudyId, state.microN0LogCfu) { mutableStateOf(fmtInputClean(state.microN0LogCfu)) }
    var nMaxDraft by remember(state.activeStudyId, state.microNMaxLogCfu) { mutableStateOf(fmtInputClean(state.microNMaxLogCfu)) }
    var lagDraft by remember(state.activeStudyId, state.microLagPhase) { mutableStateOf(fmtInputClean(state.microLagPhase)) }
    var rateDraft by remember(state.activeStudyId, state.microUseDoublingTime) {
        mutableStateOf(fmtInputClean(if (state.microUseDoublingTime) state.microDoublingTime else state.microMuMax))
    }
    var q10Draft by remember(state.activeStudyId, state.microQ10) { mutableStateOf(fmtInputClean(state.microQ10)) }
    var refTDraft by remember(state.activeStudyId, state.microRefTempC) { mutableStateOf(fmtInputClean(state.microRefTempC)) }
    var storeTDraft by remember(state.activeStudyId, state.microStorageTempC) { mutableStateOf(fmtInputClean(state.microStorageTempC)) }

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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Microbial Spoilage (Lag + Log Growth)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextDark
                )

                TwoColDecimalRow(
                    l1 = "N₀ (log₁₀ CFU)", v1 = n0Draft,
                    onC1 = { txt -> n0Draft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateMicrobialParams(n0LogCfu = it) } },
                    l2 = "N_max (log₁₀ CFU)", v2 = nMaxDraft,
                    onC2 = { txt -> nMaxDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateMicrobialParams(nMaxLogCfu = it) } }
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !state.microUseDoublingTime,
                        onClick = { viewModel.updateMicrobialParams(useDoublingTime = false) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Growth Rate μ_max", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                    }
                    SegmentedButton(
                        selected = state.microUseDoublingTime,
                        onClick = { viewModel.updateMicrobialParams(useDoublingTime = true) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Doubling Time t_d", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                    }
                }

                TwoColDecimalRow(
                    l1 = "Lag Phase λ", v1 = lagDraft,
                    onC1 = { txt -> lagDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateMicrobialParams(lagPhase = it) } },
                    l2 = if (state.microUseDoublingTime) "Doubling Time t_d" else "μ_max (log₁₀/unit)",
                    v2 = rateDraft,
                    onC2 = { txt ->
                        rateDraft = txt
                        txt.replace(",", ".").toDoubleOrNull()?.let { v ->
                            if (state.microUseDoublingTime) viewModel.updateMicrobialParams(doublingTime = v)
                            else viewModel.updateMicrobialParams(muMax = v)
                        }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Apply Q₁₀ Temperature Shift",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextDark
                    )
                    Switch(
                        checked = state.microUseQ10Shift,
                        onCheckedChange = { viewModel.updateMicrobialParams(useQ10Shift = it) }
                    )
                }

                AnimatedVisibility(visible = state.microUseQ10Shift) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = q10Draft,
                            onValueChange = { txt -> q10Draft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateMicrobialParams(q10 = it) } },
                            label = { Text("Q₁₀") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(8.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = refTDraft,
                            onValueChange = { txt -> refTDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateMicrobialParams(refTempC = it) } },
                            label = { Text("T_ref (°C)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(8.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = storeTDraft,
                            onValueChange = { txt -> storeTDraft = txt; txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.updateMicrobialParams(storageTempC = it) } },
                            label = { Text("T_store (°C)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(8.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.2.dp, ShelfLifeBestGreen.copy(alpha = 0.4f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("microbial_result_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (mc.isValid) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ShelfLifeBestGreen.copy(alpha = 0.10f),
                            modifier = Modifier.weight(1.1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Time to Spoilage (t_spoil)", style = MaterialTheme.typography.labelSmall, color = ShelfLifeBestGreen)
                                Text(
                                    text = String.format(Locale.US, "%.2f %s", mc.spoilageTime, state.timeUnit.shortLabel),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = ShelfLifeBestGreen
                                )
                            }
                        }
                        StatPill(
                            label = "Effective μ_max",
                            value = String.format(Locale.US, "%.3f log₁₀/u", mc.effectiveGrowthRate),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    MicrobialGrowthChart(
                        result = mc,
                        nMaxLogCfu = state.microNMaxLogCfu
                    )
                } else {
                    Text(
                        text = mc.errorMessage ?: "Enter valid microbial growth inputs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun TwoColDecimalRow(
    l1: String,
    v1: String,
    onC1: (String) -> Unit,
    l2: String,
    v2: String,
    onC2: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = v1,
            onValueChange = onC1,
            label = { Text(l1, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(10.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = v2,
            onValueChange = onC2,
            label = { Text(l2, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(10.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(1f)
        )
    }
}
