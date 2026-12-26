package com.example.ui.calculators.xrd

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale

private val IncludeGreenBg = Color(0xFFDCFCE7)
private val IncludeGreenFg = Color(0xFF166534)
private val ExcludeRedBg = Color(0xFFFEE2E2)
private val ExcludeRedFg = Color(0xFF991B1B)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XrdPhaseIdTab(
    state: XrdUiState,
    viewModel: XrdViewModel,
    onJumpToCanvas: () -> Unit
) {
    var elementFilterExpanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .testTag("xrd_phase_id_tab_list"),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Source Toggle & DB Status Pill
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PhaseSourceTab.entries.forEach { src ->
                                    FilterChip(
                                        selected = state.phaseSourceTab == src,
                                        onClick = { viewModel.selectPhaseSourceTab(src) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (src == PhaseSourceTab.OFFLINE) Icons.Default.Storage else Icons.Default.Cloud,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(src.label, maxLines = 1) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                            selectedLabelColor = PrimaryPurple,
                                            selectedLeadingIconColor = PrimaryPurple
                                        ),
                                        modifier = Modifier.testTag("xrd_source_tab_${src.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ScienceTeal.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, ScienceTeal.copy(alpha = 0.30f)),
                            modifier = Modifier.testTag("xrd_db_status_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (state.isDbLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ScienceTeal)
                                    Text("Loading offline database...", style = MaterialTheme.typography.labelSmall, color = ScienceTeal)
                                } else {
                                    Icon(Icons.Default.Storage, contentDescription = null, tint = ScienceTeal, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "${state.dbSourceLabel}: ${state.dbPhaseCount} phases loaded  ·  λ = ${String.format(Locale.US, "%.4f Å", state.effectiveLambdaA)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = ScienceTeal
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Keep element filter shared across both Offline DB and Online COD modes

            // Interactive Periodic Table Element Filter (Collapsible HighScore-style card)
            item {
                val activeIncludeCount = state.elementFilters.count { it.value == ElementFilterState.INCLUDE }
                val activeExcludeCount = state.elementFilters.count { it.value == ElementFilterState.EXCLUDE }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { elementFilterExpanded = !elementFilterExpanded }
                                .testTag("xrd_element_filter_toggle"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.FilterList, contentDescription = null, tint = PrimaryPurple)
                                Column {
                                    Text(
                                        text = "Periodic Table Element Filter",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = TextDark
                                    )
                                    val summaryText = when {
                                        activeIncludeCount == 0 && activeExcludeCount == 0 -> "Tap to filter by included (green) or excluded (red) elements"
                                        else -> "Include: $activeIncludeCount · Exclude: $activeExcludeCount" +
                                            if (state.strictElementsOnly) " · Strict ON" else ""
                                    }
                                    Text(
                                        text = summaryText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (elementFilterExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (elementFilterExpanded) "Collapse" else "Expand"
                            )
                        }

                        AnimatedVisibility(visible = elementFilterExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                HorizontalDivider(color = OutlineColor.copy(alpha = 0.6f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ElementLegendDot(Color(0xFFE2E8F0), "Neutral")
                                    ElementLegendDot(IncludeGreenFg, "Must Include")
                                    ElementLegendDot(ExcludeRedFg, "Exclude")
                                }

                                // Compact 8-column grid of 40 common lab elements
                                val rows = XrdPhaseDatabase.PERIODIC_FILTER_ELEMENTS.chunked(8)
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    rows.forEach { rowElems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            rowElems.forEach { symbol ->
                                                val fState = state.elementFilters[symbol] ?: ElementFilterState.NEUTRAL
                                                val (bg, fg, border) = when (fState) {
                                                    ElementFilterState.NEUTRAL -> Triple(
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                        TextDark,
                                                        OutlineColor
                                                    )
                                                    ElementFilterState.INCLUDE -> Triple(
                                                        IncludeGreenBg,
                                                        IncludeGreenFg,
                                                        IncludeGreenFg.copy(alpha = 0.6f)
                                                    )
                                                    ElementFilterState.EXCLUDE -> Triple(
                                                        ExcludeRedBg,
                                                        ExcludeRedFg,
                                                        ExcludeRedFg.copy(alpha = 0.6f)
                                                    )
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = bg,
                                                    border = BorderStroke(1.dp, border),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 42.dp)
                                                        .clickable { viewModel.cycleElementFilter(symbol) }
                                                        .testTag("xrd_elem_$symbol")
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = symbol,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = fg
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Switch(
                                            checked = state.strictElementsOnly,
                                            onCheckedChange = viewModel::setStrictElementsOnly,
                                            colors = SwitchDefaults.colors(checkedTrackColor = IncludeGreenFg),
                                            modifier = Modifier.testTag("xrd_strict_elements_switch")
                                        )
                                        Text(
                                            text = "Only Selected Elements (Strict)",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                    TextButton(
                                        onClick = viewModel::clearElementFilters,
                                        modifier = Modifier.testTag("xrd_clear_element_filter_button")
                                    ) {
                                        Text("Clear")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Online COD Search Controls (only when Online COD mode is selected)
            if (state.phaseSourceTab == PhaseSourceTab.ONLINE_COD) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ScienceBlue.copy(alpha = 0.35f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("xrd_cod_search_card")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Cloud, contentDescription = null, tint = ScienceBlue, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Crystallography Open Database (Free API)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextDark
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.codTextQuery,
                                    onValueChange = viewModel::updateCodTextQuery,
                                    label = { Text("Mineral / Name", maxLines = 1) },
                                    placeholder = { Text("e.g., anatase") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .testTag("xrd_cod_text_input")
                                )
                                OutlinedTextField(
                                    value = state.codFormulaQuery,
                                    onValueChange = viewModel::updateCodFormulaQuery,
                                    label = { Text("Formula", maxLines = 1) },
                                    placeholder = { Text("e.g., Ti O2") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .testTag("xrd_cod_formula_input")
                                )
                            }
                            Text(
                                text = "Uses your 'Must Include' elements above (plus Strict mode). Excluded elements are filtered locally after CIF simulation.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = viewModel::searchOnlineCod,
                                enabled = !state.isCodSearching,
                                colors = ButtonDefaults.buttonColors(containerColor = ScienceBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("xrd_cod_search_button")
                            ) {
                                if (state.isCodSearching) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Searching & Simulating...")
                                } else {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Search COD & Simulate", fontWeight = FontWeight.Bold)
                                }
                            }

                            if (state.isCodSearching && state.codProgressText != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = ScienceBlue
                                    )
                                    Text(
                                        text = state.codProgressText,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = ScienceBlue,
                                        modifier = Modifier.testTag("xrd_cod_progress_text")
                                    )
                                }
                            }

                            state.codErrorMessage?.let { err ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ExcludeRedBg,
                                    border = BorderStroke(1.dp, ExcludeRedFg.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("xrd_cod_error_card")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ExcludeRedFg, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = err,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ExcludeRedFg
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Tolerance & Remaining Peaks Controls
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(Locale.US, "Peak Tolerance: Δ2θ = ±%.2f°", state.matchToleranceDeg),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextDark
                            )
                            Text(
                                text = if (state.searchRemainingOnly) {
                                    "${state.unmatchedPeakCount} unmatched peaks"
                                } else {
                                    "${state.peaks.size} exp. peaks"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ScienceTeal
                            )
                        }
                        Slider(
                            value = state.matchToleranceDeg.toFloat(),
                            onValueChange = { viewModel.updateMatchTolerance(it.toDouble()) },
                            valueRange = 0.10f..0.60f,
                            steps = 9,
                            colors = SliderDefaults.colors(thumbColor = PrimaryPurple, activeTrackColor = PrimaryPurple),
                            modifier = Modifier.testTag("xrd_tolerance_slider")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (state.acceptedPhaseIds.isNotEmpty()) {
                                FilterChip(
                                    selected = state.searchRemainingOnly,
                                    onClick = viewModel::toggleSearchRemainingOnly,
                                    label = {
                                        Text(
                                            "Search Remaining Unmatched (${state.unmatchedPeakCount})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ScienceBlue.copy(alpha = 0.15f),
                                        selectedLabelColor = ScienceBlue
                                    ),
                                    modifier = Modifier.testTag("xrd_search_remaining_chip")
                                )
                            }
                            if (state.overlayPhaseIds.isNotEmpty()) {
                                FilterChip(
                                    selected = state.showStickOverlay,
                                    onClick = onJumpToCanvas,
                                    leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = {
                                        Text(
                                            "View ${state.overlayPhaseIds.size} Overlay(s) on Pattern →",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    },
                                    modifier = Modifier.testTag("xrd_view_overlay_button")
                                )
                            }
                        }
                    }
                }
            }

            // Section header
            val isCodTab = state.phaseSourceTab == PhaseSourceTab.ONLINE_COD
            val displayedResults = if (isCodTab) state.codMatchResults else state.matchResults
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isCodTab) {
                            "COD Simulated Phases (${displayedResults.size})" +
                                if (state.codCandidates.isNotEmpty()) "  ·  ${state.codFetchedCount}/${state.codCandidates.size} fetched" else ""
                        } else {
                            "Candidate Phases (${displayedResults.size})"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark
                    )
                    if (state.isSearchingPhases && !isCodTab) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PrimaryPurple)
                    }
                }
            }

            if (displayedResults.isEmpty() && !state.isSearchingPhases && !state.isCodSearching) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, OutlineColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isCodTab) {
                                "Select element(s) or enter a mineral/formula above, then tap 'Search COD & Simulate' to download crystal CIF files and match powder patterns."
                            } else {
                                "No matching phases found with the current element filter or tolerance. Try widening Δ2θ or clearing filters."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(displayedResults, key = { (if (isCodTab) "cod_" else "off_") + it.phase.id }) { result ->
                    val overlayColor = viewModel.getOverlayColorForPhase(result.phase.id)
                    val isAccepted = result.phase.id in state.acceptedPhaseIds
                    val isSavedLocally = result.phase.id in state.savedCustomPhaseIds
                    val canBookmark = isCodTab || isSavedLocally
                    XrdCandidatePhaseCard(
                        result = result,
                        overlayColorArgb = overlayColor,
                        isAccepted = isAccepted,
                        showBookmarkAction = canBookmark,
                        isSavedLocally = isSavedLocally,
                        onToggleSaveLocal = { viewModel.toggleSaveLocalPhase(result.phase) },
                        onToggleOverlay = { viewModel.toggleOverlayPhase(result.phase.id) },
                        onToggleAccept = { viewModel.toggleAcceptPhase(result.phase.id) }
                    )
                }

                if (isCodTab && state.codFetchedCount < state.codCandidates.size) {
                    val remainingCount = state.codCandidates.size - state.codFetchedCount
                    item {
                        OutlinedButton(
                            onClick = viewModel::loadMoreCodStructures,
                            enabled = !state.isCodSearching,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("xrd_cod_load_more_button")
                        ) {
                            Text(
                                text = "Load More ($remainingCount more distinct structures)",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun ElementLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun XrdCandidatePhaseCard(
    result: XrdPhaseMatchResult,
    overlayColorArgb: Long?,
    isAccepted: Boolean,
    showBookmarkAction: Boolean,
    isSavedLocally: Boolean,
    onToggleSaveLocal: () -> Unit,
    onToggleOverlay: () -> Unit,
    onToggleAccept: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val scoreColor = when {
        result.scorePct >= 75 -> IncludeGreenFg
        result.scorePct >= 45 -> Color(0xFF92400E)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val scoreBg = when {
        result.scorePct >= 75 -> IncludeGreenBg
        result.scorePct >= 45 -> Color(0xFFFEF3C7)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }
    val cardBorderColor = when {
        isAccepted -> IncludeGreenFg.copy(alpha = 0.6f)
        overlayColorArgb != null -> Color(overlayColorArgb.toInt()).copy(alpha = 0.7f)
        else -> OutlineColor
    }
    val isCodSource = result.phase.source.startsWith("COD", ignoreCase = true)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (isAccepted || overlayColorArgb != null) 1.5.dp else 1.dp, cardBorderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("xrd_candidate_card_${result.phase.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = result.phase.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isAccepted) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Accepted", tint = IncludeGreenFg, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        text = "${result.phase.formula}  ·  ${result.phase.crystalSystem} (${result.phase.spaceGroup})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isCodSource) ScienceBlue.copy(alpha = 0.12f) else ScienceTeal.copy(alpha = 0.10f)
                        ) {
                            Text(
                                text = result.phase.source,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                fontSize = 10.sp,
                                color = if (isCodSource) ScienceBlue else ScienceTeal,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (isSavedLocally) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = PrimaryPurple.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "Saved Offline",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    fontSize = 10.sp,
                                    color = PrimaryPurple,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showBookmarkAction) {
                        IconButton(
                            onClick = onToggleSaveLocal,
                            modifier = Modifier.testTag("xrd_bookmark_phase_${result.phase.id}")
                        ) {
                            Icon(
                                imageVector = if (isSavedLocally) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = if (isSavedLocally) "Remove from local library" else "Save to local library",
                                tint = if (isSavedLocally) PrimaryPurple else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(shape = RoundedCornerShape(10.dp), color = scoreBg) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${result.scorePct}% Match",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = scoreColor
                            )
                            Text(
                                text = "${result.matchedCount}/${result.totalInRange} peaks",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = scoreColor.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val isOverlaid = overlayColorArgb != null
                FilterChip(
                    selected = isOverlaid,
                    onClick = onToggleOverlay,
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    if (overlayColorArgb != null) Color(overlayColorArgb.toInt())
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                )
                        )
                    },
                    label = {
                        Text(
                            if (isOverlaid) "Sticks ON" else "Overlay Sticks",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = (overlayColorArgb?.let { Color(it.toInt()) } ?: PrimaryPurple).copy(alpha = 0.14f),
                        selectedLabelColor = overlayColorArgb?.let { Color(it.toInt()) } ?: PrimaryPurple
                    ),
                    modifier = Modifier.testTag("xrd_overlay_toggle_${result.phase.id}")
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isAccepted) IncludeGreenBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, if (isAccepted) IncludeGreenFg.copy(alpha = 0.5f) else OutlineColor),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(onClick = onToggleAccept)
                        .testTag("xrd_accept_phase_${result.phase.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isAccepted,
                            onCheckedChange = { onToggleAccept() },
                            colors = CheckboxDefaults.colors(checkedColor = IncludeGreenFg),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (isAccepted) "Accepted" else "Accept Phase",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isAccepted) IncludeGreenFg else TextDark,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }

                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("xrd_expand_peaks_${result.phase.id}")
                ) {
                    Text(if (expanded) "Hide Peaks" else "Peak Match Table", style = MaterialTheme.typography.labelSmall)
                    Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    HorizontalDivider(color = OutlineColor.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                    ) {
                        Text("Ref 2θ", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                        Text("Exp 2θ", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                        Text("Δ2θ", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                        Text("d (Å)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.95f))
                        Text("I%", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.65f))
                        Text("hkl", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                    }
                    result.rows.forEach { row ->
                        val matched = row.expTwoThetaDeg != null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (matched) IncludeGreenBg.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(String.format(Locale.US, "%.2f", row.refTwoThetaDeg), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.weight(1f))
                            Text(
                                row.expTwoThetaDeg?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = if (matched) FontWeight.Bold else FontWeight.Normal),
                                color = if (matched) IncludeGreenFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                row.deltaTwoThetaDeg?.let { String.format(Locale.US, "%+.2f", it) } ?: "—",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (matched) IncludeGreenFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.9f)
                            )
                            Text(String.format(Locale.US, "%.3f", row.dSpacingA), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), textAlign = TextAlign.End, modifier = Modifier.weight(0.95f))
                            Text(String.format(Locale.US, "%.0f", row.refIntensity), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), textAlign = TextAlign.End, modifier = Modifier.weight(0.65f))
                            Text(row.hkl, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace), color = PrimaryPurple, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                        }
                    }
                }
            }
        }
    }
}
