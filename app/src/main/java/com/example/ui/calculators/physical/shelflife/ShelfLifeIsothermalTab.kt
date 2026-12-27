package com.example.ui.calculators.physical.shelflife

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
import androidx.compose.material.icons.outlined.Info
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
fun IsothermalTabContent(
    state: ShelfLifeUiState,
    viewModel: ShelfLifeViewModel
) {
    var manualSelectedOrder by remember(state.activeStudyId) { mutableStateOf<KineticOrder?>(null) }
    var showLinearized by remember(state.activeStudyId) { mutableStateOf(false) }
    var showCustomSpec by remember(state.activeStudyId, state.isTwoSidedDrift) { mutableStateOf(false) }
    var customSpecDraft by remember(state.activeStudyId, state.isTwoSidedDrift) {
        val initialPct = if (state.isTwoSidedDrift) state.driftToleranceFraction * 100.0 else state.specLowerFraction * 100.0
        mutableStateOf(String.format(Locale.US, "%.1f", initialPct))
    }

    val isoResult = state.isothermalResult
    val activeOrder = manualSelectedOrder
        ?.takeIf { ord -> isoResult.fits.any { it.order == ord && it.isValid } }
        ?: isoResult.bestOrder
        ?: KineticOrder.FIRST
    val activeFit = isoResult.fits.firstOrNull { it.order == activeOrder }

    val baselineValue = remember(state.isothermalPoints) {
        state.isothermalPoints.minByOrNull { it.time }?.value ?: 100.0
    }
    val specLower = isoResult.specLowerValue.takeIf { it.isFinite() && it != 0.0 }
        ?: if (state.isTwoSidedDrift) baselineValue * (1.0 - state.driftToleranceFraction) else baselineValue * state.specLowerFraction
    val specUpper = isoResult.specUpperValue

    val specTagLabel = remember(state.isTwoSidedDrift, state.specLowerFraction, state.driftToleranceFraction) {
        if (state.isTwoSidedDrift) {
            "±${fmtShelfNum(state.driftToleranceFraction * 100.0, 0)}%"
        } else {
            val pct = (state.specLowerFraction * 100.0).toInt()
            when (pct) {
                90 -> "t₉₀"
                95 -> "t₉₅"
                50 -> "t₁/₂"
                else -> "t$pct"
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .testTag("shelf_life_tab_content_isothermal"),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Specification & Units Card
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
                            text = "Specification & Units",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextDark
                        )

                        // Time Unit Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Time",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ShelfLifeTextMuted,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                            TimeUnitOption.entries.forEach { unit ->
                                FilterChip(
                                    selected = state.timeUnit == unit,
                                    onClick = { viewModel.setTimeUnit(unit) },
                                    label = {
                                        Text(
                                            text = unit.displayLabel,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                        selectedLabelColor = PrimaryPurple
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("iso_time_unit_${unit.name.lowercase()}")
                                )
                            }
                        }

                        // One-Sided vs Two-Sided Segmented Toggle
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !state.isTwoSidedDrift,
                                onClick = {
                                    viewModel.setTwoSidedDrift(false)
                                    showCustomSpec = false
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    activeContentColor = PrimaryPurple
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("iso_mode_one_sided")
                            ) {
                                Text(
                                    text = "One-Sided (≥ Spec)",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            SegmentedButton(
                                selected = state.isTwoSidedDrift,
                                onClick = {
                                    viewModel.setTwoSidedDrift(true)
                                    showCustomSpec = false
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                    activeContentColor = ScienceTeal
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("iso_mode_two_sided")
                            ) {
                                Text(
                                    text = "Two-Sided (± Drift)",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Quick Spec Chips
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!state.isTwoSidedDrift) {
                                val presets = listOf(
                                    0.90 to "90% (t₉₀)",
                                    0.95 to "95% (t₉₅)",
                                    0.80 to "80%",
                                    0.50 to "50% (t₁/₂)"
                                )
                                presets.forEach { (frac, label) ->
                                    val selected = !showCustomSpec && abs(state.specLowerFraction - frac) < 0.002
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            showCustomSpec = false
                                            viewModel.setSpecLowerFraction(frac)
                                        },
                                        label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                            selectedLabelColor = PrimaryPurple
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                                val isOther = presets.none { abs(state.specLowerFraction - it.first) < 0.002 }
                                FilterChip(
                                    selected = showCustomSpec || isOther,
                                    onClick = {
                                        showCustomSpec = !showCustomSpec
                                        customSpecDraft = String.format(Locale.US, "%.1f", state.specLowerFraction * 100.0)
                                    },
                                    label = { Text("Custom %", maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            } else {
                                val presets = listOf(
                                    0.10 to "±10% (90–110%)",
                                    0.15 to "±15% (85–115%)"
                                )
                                presets.forEach { (tol, label) ->
                                    val selected = !showCustomSpec && abs(state.driftToleranceFraction - tol) < 0.002
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            showCustomSpec = false
                                            viewModel.setDriftToleranceFraction(tol)
                                        },
                                        label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                            selectedLabelColor = ScienceTeal
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                                val isOther = presets.none { abs(state.driftToleranceFraction - it.first) < 0.002 }
                                FilterChip(
                                    selected = showCustomSpec || isOther,
                                    onClick = {
                                        showCustomSpec = !showCustomSpec
                                        customSpecDraft = String.format(Locale.US, "%.1f", state.driftToleranceFraction * 100.0)
                                    },
                                    label = { Text("Custom ±%", maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showCustomSpec) {
                            OutlinedTextField(
                                value = customSpecDraft,
                                onValueChange = { txt ->
                                    customSpecDraft = txt
                                    txt.replace(",", ".").toDoubleOrNull()?.let { pct ->
                                        if (state.isTwoSidedDrift) {
                                            viewModel.setDriftToleranceFraction(pct / 100.0)
                                        } else {
                                            viewModel.setSpecLowerFraction(pct / 100.0)
                                        }
                                    }
                                },
                                label = {
                                    Text(if (state.isTwoSidedDrift) "Allowed Drift Tolerance (±%)" else "Lower Spec Limit (%)")
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(10.dp),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("iso_custom_spec_input")
                            )
                        }
                    }
                }
            }

            // 2. Compact Editable (Time, Assay / Signal %) Data Table Card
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Isothermal Data Table",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextDark
                                )
                                Text(
                                    text = "${state.isothermalPoints.size} points · Test T = ${fmtShelfNum(state.isothermalTempC, 1)} °C",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = ShelfLifeTextMuted
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.addIsothermalPoint() },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("iso_add_point_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Point", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        if (state.isothermalPoints.size < 3) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ShelfLifeLcbAmber.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.Info, contentDescription = null, tint = ShelfLifeLcbAmber, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Add at least 3 (Time, Assay) points to fit kinetic models and 95% confidence bounds.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF92400E)
                                    )
                                }
                            }
                        }

                        // Column headers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Time (${state.timeUnit.shortLabel})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ShelfLifeTextMuted,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.isTwoSidedDrift) "Signal / Response" else "Assay / Potency",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ShelfLifeTextMuted,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(48.dp))
                        }

                        state.isothermalPoints.forEach { pt ->
                            IsothermalPointRow(
                                point = pt,
                                onUpdate = { newT, newVal ->
                                    viewModel.updateIsothermalPoint(pt.id, newT, newVal)
                                },
                                onDelete = { viewModel.removeIsothermalPoint(pt.id) }
                            )
                        }
                    }
                }
            }

            // 3. Highlighted Primary Results Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.2.dp, PrimaryPurple.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("iso_primary_results_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Primary Results · ${activeOrder.label}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextDark
                            )
                            if (activeFit?.isRecommended == true) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = ShelfLifeBestGreen.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "Best Fit (AICc)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = ShelfLifeBestGreen,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        if (activeFit != null && activeFit.isValid) {
                            // Hero Predicted Shelf-Life
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = PrimaryPurple.copy(alpha = 0.08f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Predicted Shelf-Life ($specTagLabel)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PrimaryPurple
                                    )
                                    Text(
                                        text = activeFit.shelfLifePoint?.let {
                                            fmtCompactDuration(it, state.timeUnit)
                                        } ?: "No spec crossing detected",
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = PrimaryPurple
                                    )
                                }
                            }

                            // Conservative 95% Bound
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ShelfLifeLcbAmber.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, ShelfLifeLcbAmber.copy(alpha = 0.28f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (state.isTwoSidedDrift) "CLSI EP25 Two-Sided 95% CI" else "ICH Q1E 95% LCB",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = Color(0xFF92400E)
                                        )
                                        Text(
                                            text = if (state.isTwoSidedDrift) "Earliest upper or lower drift crossing" else "Conservative expiry bound",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ShelfLifeTextMuted
                                        )
                                    }
                                    Text(
                                        text = activeFit.shelfLifeLcb95?.let {
                                            fmtCompactDuration(it, state.timeUnit)
                                        } ?: "—",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = Color(0xFF92400E),
                                        textAlign = TextAlign.End
                                    )
                                }
                            }

                            // Compact Pill Row: k, R², RMSE, t1/2
                            val kSub = when (activeOrder) {
                                KineticOrder.ZERO -> "k₀"
                                KineticOrder.FIRST -> "k₁"
                                KineticOrder.SECOND -> "k₂"
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                StatPill(
                                    label = "$kSub (${rateUnitLabel(activeOrder, state.timeUnit)})",
                                    value = fmtShelfRate(activeFit.k)
                                )
                                StatPill(label = "R²", value = fmtShelfNum(activeFit.rSquared, 4))
                                StatPill(label = "RMSE", value = fmtShelfNum(activeFit.rmse, 3))
                                StatPill(
                                    label = "t₁/₂",
                                    value = activeFit.halfLife?.let {
                                        "${fmtShelfNum(it, 1)} ${state.timeUnit.shortLabel}"
                                    } ?: "—"
                                )
                            }
                        } else {
                            Text(
                                text = activeFit?.errorMessage ?: "Enter at least 3 valid points to compute fit.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // 4. Interactive Isothermal Degradation / Linearized Chart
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
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !showLinearized,
                                onClick = { showLinearized = false },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    activeContentColor = PrimaryPurple
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("iso_chart_mode_curve")
                            ) {
                                Text("Degradation Curve C(t)", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                            }
                            SegmentedButton(
                                selected = showLinearized,
                                onClick = { showLinearized = true },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                    activeContentColor = ScienceTeal
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("iso_chart_mode_linear")
                            ) {
                                Text("Linearized Plot", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                            }
                        }

                        IsothermalDegradationChart(
                            points = state.isothermalPoints,
                            fit = activeFit,
                            specLower = specLower,
                            specUpper = specUpper,
                            isTwoSided = state.isTwoSidedDrift,
                            timeUnit = state.timeUnit,
                            showLinearized = showLinearized
                        )
                    }
                }
            }

            // 5. 0th vs 1st vs 2nd Order Comparison Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("iso_order_comparison_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column {
                            Text(
                                text = "0th vs 1st vs 2nd Order Comparison",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextDark
                            )
                            Text(
                                text = "Tap any row to inspect its curve and linearized plot",
                                style = MaterialTheme.typography.labelSmall,
                                color = ShelfLifeTextMuted
                            )
                        }

                        // Table header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(BackgroundLight, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Order", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1.25f))
                            Text("k", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1.1f), textAlign = TextAlign.End)
                            Text("R²", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                            Text("AICc", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                            Text("t_spec", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.95f), textAlign = TextAlign.End)
                        }

                        isoResult.fits.forEach { fit ->
                            val isSelected = fit.order == activeOrder
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) PrimaryPurple.copy(alpha = 0.08f) else Color.Transparent,
                                border = if (isSelected) BorderStroke(1.2.dp, PrimaryPurple) else BorderStroke(1.dp, OutlineColor.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(enabled = fit.isValid) { manualSelectedOrder = fit.order }
                                    .testTag("iso_order_row_${fit.order.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1.25f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = fit.order.label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (fit.isValid) TextDark else ShelfLifeTextMuted,
                                            maxLines = 1
                                        )
                                        if (fit.isRecommended) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = ShelfLifeBestGreen.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = "Best Fit",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 9.5.sp
                                                    ),
                                                    color = ShelfLifeBestGreen,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (fit.isValid) {
                                        Text(
                                            text = fmtShelfRate(fit.k),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.weight(1.1f),
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = fmtShelfNum(fit.rSquared, 4),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.weight(0.9f),
                                            textAlign = TextAlign.End,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = if (fit.aicc.isFinite()) fmtShelfNum(fit.aicc, 1) else "—",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.weight(0.9f),
                                            textAlign = TextAlign.End,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = fit.shelfLifePoint?.let { fmtShelfNum(it, 1) } ?: "—",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = PrimaryPurple,
                                            modifier = Modifier.weight(0.95f),
                                            textAlign = TextAlign.End,
                                            maxLines = 1
                                        )
                                    } else {
                                        Text(
                                            text = fit.errorMessage ?: "Invalid",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.weight(3.85f),
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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
private fun IsothermalPointRow(
    point: DataPoint,
    onUpdate: (Double, Double) -> Unit,
    onDelete: () -> Unit
) {
    var timeDraft by remember(point.id) { mutableStateOf(fmtInputClean(point.time)) }
    var valDraft by remember(point.id) { mutableStateOf(fmtInputClean(point.value)) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = timeDraft,
            onValueChange = { txt ->
                timeDraft = txt
                val t = txt.replace(",", ".").toDoubleOrNull()
                val v = valDraft.replace(",", ".").toDoubleOrNull()
                if (t != null && v != null) onUpdate(t, v)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(10.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = valDraft,
            onValueChange = { txt ->
                valDraft = txt
                val t = timeDraft.replace(",", ".").toDoubleOrNull()
                val v = txt.replace(",", ".").toDoubleOrNull()
                if (t != null && v != null) onUpdate(t, v)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(10.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("iso_delete_point_${point.id}")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Delete point",
                tint = ShelfLifeTextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun StatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TextDark
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = BackgroundLight,
        border = BorderStroke(1.dp, OutlineColor.copy(alpha = 0.65f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ShelfLifeTextMuted,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = valueColor,
                maxLines = 1
            )
        }
    }
}

internal fun fmtInputClean(value: Double): String {
    if (!value.isFinite()) return ""
    return if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        value.toBigDecimal().stripTrailingZeros().toPlainString()
    }
}
