package com.example.ui.calculators.raman

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.DbLoadState
import com.example.data.raman.RamanCompoundDatabase
import com.example.data.raman.RamanDomainFilter
import com.example.data.raman.RamanMatchResult
import com.example.data.raman.RamanMatchSourceMode
import com.example.data.raman.RamanParsedXySpectrum
import com.example.data.raman.RamanPeakComparisonRow
import com.example.data.raman.RamanRegionMode
import com.example.ui.calculators.raman.digitizer.RamanOverlayColorEmerald
import com.example.ui.calculators.raman.digitizer.RamanOverlayColorMagenta
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val ScoreAmber = Color(0xFFD97706)
private val ScoreAmberContainer = Color(0xFFFEF3C7)
private val ScoreGreenContainer = Color(0xFFD1FAE5)
private val ScoreGray = Color(0xFF64748B)
private val ScoreGrayContainer = Color(0xFFF1F5F9)
private val RodBadgeBg = Color(0xFFE0F2FE)
private val RodBadgeFg = Color(0xFF0369A1)
private val LaserBadgeBg = Color(0xFFF3E8FF)

@Composable
fun RamanCompoundMatchTab(
    pinnedShifts: List<Float>,
    toleranceCm: Float,
    sourceMode: RamanMatchSourceMode,
    rawXyInputText: String,
    parsedXySpectrum: RamanParsedXySpectrum?,
    xyParseError: String?,
    domainFilter: RamanDomainFilter,
    pinnedIntensities: List<Float> = emptyList(),
    regionMode: RamanRegionMode,
    searchQuery: String,
    matchResults: List<RamanMatchResult>,
    isMatching: Boolean,
    overlayCompounds: List<RamanOverlayEntry>,
    onEnsureDbLoaded: (Context) -> Unit,
    onSourceModeChange: (RamanMatchSourceMode) -> Unit,
    onImportRawXyText: (String) -> Boolean,
    onLoadSampleXy: (useAnatase: Boolean) -> Unit,
    onClearRawXy: () -> Unit,
    onDomainFilterChange: (RamanDomainFilter) -> Unit,
    onRegionModeChange: (RamanRegionMode) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToleranceChange: (Float) -> Unit,
    onToggleOverlay: (String) -> Unit,
    onExpandedMatchChange: (String?) -> Unit,
    onGoToDigitizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dbLoadState by RamanCompoundDatabase.loadState.collectAsState()

    LaunchedEffect(Unit) {
        onEnsureDbLoaded(context.applicationContext)
    }

    val expandedIds = remember { mutableStateMapOf<String, Boolean>() }
    var showToleranceEditor by remember { mutableStateOf(false) }
    var showPasteXyDialog by remember { mutableStateOf(false) }

    val overlayColorById = remember(overlayCompounds) {
        overlayCompounds.associate { entry ->
            entry.compound.id to if (entry.colorSlot == 0) RamanOverlayColorEmerald else RamanOverlayColorMagenta
        }
    }

    val rankedResults = remember(matchResults, searchQuery) {
        val indexed = matchResults.mapIndexed { idx, result -> (idx + 1) to result }
        val q = RamanAnalyzerViewModel.normalizeChemicalText(searchQuery.trim())
        if (q.isEmpty()) {
            indexed
        } else {
            indexed.filter { (_, r) ->
                RamanAnalyzerViewModel.normalizeChemicalText(r.compound.name).contains(q) ||
                    RamanAnalyzerViewModel.normalizeChemicalText(r.compound.formula).contains(q) ||
                    RamanAnalyzerViewModel.normalizeChemicalText(r.compound.category).contains(q) ||
                    RamanAnalyzerViewModel.normalizeChemicalText(r.compound.source).contains(q) ||
                    r.compound.id.lowercase(Locale.US).contains(q)
            }
        }
    }

    if (showPasteXyDialog) {
        RamanPasteXyDialog(
            initialText = rawXyInputText,
            parseError = xyParseError,
            onLoadSample = { useAnatase ->
                onLoadSampleXy(useAnatase)
                showPasteXyDialog = false
            },
            onConfirm = { text ->
                if (onImportRawXyText(text)) {
                    showPasteXyDialog = false
                }
            },
            onDismiss = { showPasteXyDialog = false }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("raman_compound_match_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "status_filter_card") {
            RamanMatchHeaderCard(
                dbLoadState = dbLoadState,
                sourceMode = sourceMode,
                onSourceModeChange = onSourceModeChange,
                parsedXySpectrum = parsedXySpectrum,
                xyParseError = xyParseError,
                onOpenPasteXy = { showPasteXyDialog = true },
                onLoadSampleXy = onLoadSampleXy,
                onClearRawXy = onClearRawXy,
                pinCount = pinnedShifts.size,
                toleranceCm = toleranceCm,
                showToleranceEditor = showToleranceEditor,
                onToggleToleranceEditor = { showToleranceEditor = !showToleranceEditor },
                onToleranceChange = onToleranceChange,
                domainFilter = domainFilter,
                onDomainFilterChange = onDomainFilterChange,
                regionMode = regionMode,
                onRegionModeChange = onRegionModeChange,
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                isMatching = isMatching,
                matchCount = rankedResults.size,
                overlayCount = overlayCompounds.size,
                onGoToDigitizer = onGoToDigitizer
            )
        }

        val isEmptyInput = when (sourceMode) {
            RamanMatchSourceMode.PHOTO_PINS -> pinnedShifts.isEmpty()
            RamanMatchSourceMode.RAW_XY_HQI -> parsedXySpectrum == null
        }

        if (isEmptyInput) {
            item(key = "empty_input_card") {
                if (sourceMode == RamanMatchSourceMode.PHOTO_PINS) {
                    RamanEmptyPinsPromptCard(onGoToDigitizer = onGoToDigitizer)
                } else {
                    RamanEmptyXyPromptCard(
                        onOpenPasteXy = { showPasteXyDialog = true },
                        onLoadSampleXy = onLoadSampleXy
                    )
                }
            }
        } else {
            if (sourceMode == RamanMatchSourceMode.PHOTO_PINS && pinnedShifts.size < 3) {
                item(key = "few_pins_tip") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ScienceBlue.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, ScienceBlue.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = ScienceBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Sharp bands like Si (520.7), Diamond (1332), or CeO₂ (464) match with 1–2 pins. Add 3+ peaks for stronger discrimination.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (!isMatching && rankedResults.isEmpty()) {
                item(key = "no_matches_card") {
                    RamanNoMatchesCard(
                        hasQuery = searchQuery.isNotBlank(),
                        hasRegionFilter = regionMode != RamanRegionMode.FULL_SPECTRUM,
                        hasDomainFilter = domainFilter != RamanDomainFilter.ALL,
                        isHqiMode = sourceMode == RamanMatchSourceMode.RAW_XY_HQI,
                        onResetFilters = {
                            onSearchQueryChange("")
                            onRegionModeChange(RamanRegionMode.FULL_SPECTRUM)
                            onDomainFilterChange(RamanDomainFilter.ALL)
                        }
                    )
                }
            } else {
                items(
                    items = rankedResults,
                    key = { (_, hit) -> hit.compound.id }
                ) { (rank, hit) ->
                    val isExpanded = expandedIds[hit.compound.id] == true
                    val overlayColor = overlayColorById[hit.compound.id]
                    RamanMatchResultCard(
                        rank = rank,
                        result = hit,
                        isExpanded = isExpanded,
                        overlayColor = overlayColor,
                        onToggleExpand = {
                            val next = !isExpanded
                            expandedIds[hit.compound.id] = next
                            onExpandedMatchChange(if (next) hit.compound.id else null)
                        },
                        onToggleOverlay = { onToggleOverlay(hit.compound.id) }
                    )
                }
            }
        }

        item(key = "attribution_footer") {
            Text(
                text = "Reference Raman spectra derived from ROD (CC0) and Open Specy (CC BY 4.0) — Labrac Offline Library.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("raman_library_attribution_footer")
            )
        }
    }
}

@Composable
private fun RamanMatchHeaderCard(
    dbLoadState: DbLoadState,
    sourceMode: RamanMatchSourceMode,
    onSourceModeChange: (RamanMatchSourceMode) -> Unit,
    parsedXySpectrum: RamanParsedXySpectrum?,
    xyParseError: String?,
    onOpenPasteXy: () -> Unit,
    onLoadSampleXy: (useAnatase: Boolean) -> Unit,
    onClearRawXy: () -> Unit,
    pinCount: Int,
    toleranceCm: Float,
    showToleranceEditor: Boolean,
    onToggleToleranceEditor: () -> Unit,
    onToleranceChange: (Float) -> Unit,
    domainFilter: RamanDomainFilter,
    onDomainFilterChange: (RamanDomainFilter) -> Unit,
    regionMode: RamanRegionMode,
    onRegionModeChange: (RamanRegionMode) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    isMatching: Boolean,
    matchCount: Int,
    overlayCount: Int,
    onGoToDigitizer: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // DB Status Pill + Optional Diagnostic Status Line
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val hasWarning = !dbLoadState.isLoading && dbLoadState.diagnosticMessage != null
                val pillColor = if (hasWarning) ScoreAmberContainer else ScienceTeal.copy(alpha = 0.10f)
                val pillBorder = if (hasWarning) ScoreAmber.copy(alpha = 0.45f) else ScienceTeal.copy(alpha = 0.28f)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = pillColor,
                    border = BorderStroke(1.dp, pillBorder),
                    modifier = Modifier.testTag("raman_db_status_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (dbLoadState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.8.dp,
                                color = ScienceTeal
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (hasWarning) ScoreAmber else ScienceEmerald)
                            )
                        }
                        Text(
                            text = dbLoadState.sourceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                dbLoadState.diagnosticMessage?.let { diag ->
                    Text(
                        text = diag,
                        style = MaterialTheme.typography.labelSmall,
                        color = ScoreAmber,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .testTag("raman_db_diagnostic_message")
                    )
                }
            }

            // 2-Option Matching Mode Toggle: Photo Pins vs. Full Spectrum (Raw XY · HQI)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RamanMatchSourceMode.entries.forEach { mode ->
                    val selected = mode == sourceMode
                    FilterChip(
                        selected = selected,
                        onClick = { onSourceModeChange(mode) },
                        label = {
                            Text(
                                text = mode.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            selectedLabelColor = PrimaryPurple
                        ),
                        modifier = Modifier.testTag("raman_match_mode_${mode.name.lowercase(Locale.US)}")
                    )
                }
            }

            // Raw XY Controls when Full Spectrum HQI mode is active
            AnimatedVisibility(visible = sourceMode == RamanMatchSourceMode.RAW_XY_HQI) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenPasteXy,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("raman_paste_xy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Paste / Import XY",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { onLoadSampleXy(false) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("raman_load_sample_xy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Science,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sample XY", maxLines = 1)
                        }
                    }

                    if (parsedXySpectrum != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RamanOverlayColorEmerald.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, RamanOverlayColorEmerald.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = parsedXySpectrum.sourceLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = RamanOverlayColorEmerald,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${parsedXySpectrum.points.size} pts · " +
                                            "${parsedXySpectrum.minShift.roundToInt()}–${parsedXySpectrum.maxShift.roundToInt()} cm⁻¹ · " +
                                            "1st-Deriv HQI",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = onClearRawXy,
                                    modifier = Modifier.testTag("raman_clear_xy_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Clear raw XY spectrum",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    } else if (xyParseError != null) {
                        Text(
                            text = xyParseError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Synced summary + adjustable window pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val heading = when (sourceMode) {
                        RamanMatchSourceMode.PHOTO_PINS -> {
                            val pinText = if (pinCount == 1) "1 pinned peak" else "$pinCount pinned peaks"
                            "Matching $pinText"
                        }
                        RamanMatchSourceMode.RAW_XY_HQI -> {
                            if (parsedXySpectrum != null) "Full-Spectrum HQI Search" else "Load raw XY to score HQI"
                        }
                    }
                    val subtitle = when (sourceMode) {
                        RamanMatchSourceMode.PHOTO_PINS -> "Window ±${toleranceCm.roundToInt()} cm⁻¹" +
                            if (pinCount > 0) {
                                if (isMatching) " · Matching…" else " · $matchCount shown"
                            } else {
                                " · Synced from Tab 1"
                            }
                        RamanMatchSourceMode.RAW_XY_HQI -> "Grid 150–3334 cm⁻¹" +
                            if (parsedXySpectrum != null) {
                                if (isMatching) " · Correlating…" else " · $matchCount ranked"
                            } else {
                                " · Fluorescence-immune d1"
                            }
                    }
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PrimaryPurple.copy(alpha = if (showToleranceEditor) 0.16f else 0.09f),
                    border = BorderStroke(
                        1.dp,
                        PrimaryPurple.copy(alpha = if (showToleranceEditor) 0.55f else 0.25f)
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onToggleToleranceEditor)
                        .testTag("raman_match_tolerance_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = "Adjust search window",
                            tint = PrimaryPurple,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "±${toleranceCm.roundToInt()} cm⁻¹",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryPurple
                        )
                    }
                }
            }

            // Expandable Tolerance Editor
            AnimatedVisibility(visible = showToleranceEditor) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Search Window Tolerance",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "±${toleranceCm.roundToInt()} cm⁻¹",
                            style = MaterialTheme.typography.labelMedium,
                            color = PrimaryPurple,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = toleranceCm,
                        onValueChange = { onToleranceChange(it.roundToInt().toFloat()) },
                        valueRange = 5f..80f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("raman_match_tolerance_slider")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(10f, 15f, 25f, 40f).forEach { preset ->
                            val selected = abs(toleranceCm - preset) < 0.5f
                            FilterChip(
                                selected = selected,
                                onClick = { onToleranceChange(preset) },
                                label = { Text("±${preset.toInt()} cm⁻¹") },
                                modifier = Modifier.testTag("raman_tol_preset_${preset.toInt()}")
                            )
                        }
                    }
                }
            }

            // Domain Filter Chips
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Domain",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RamanDomainFilter.entries.forEach { domain ->
                        val selected = domain == domainFilter
                        FilterChip(
                            selected = selected,
                            onClick = { onDomainFilterChange(domain) },
                            label = {
                                Text(
                                    text = domain.chipLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                selectedLabelColor = ScienceTeal
                            ),
                            modifier = Modifier.testTag("raman_domain_chip_${domain.name.lowercase(Locale.US)}")
                        )
                    }
                }
            }

            // Spectral Region Focus Chips
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Spectral Region",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RamanRegionMode.entries.forEach { mode ->
                        val selected = mode == regionMode
                        val labelText = if (sourceMode == RamanMatchSourceMode.RAW_XY_HQI) {
                            when (mode) {
                                RamanRegionMode.FULL_SPECTRUM -> "Full (150–3334)"
                                RamanRegionMode.LATTICE_LOW -> "150–502"
                                RamanRegionMode.FINGERPRINT -> "502–1814"
                                RamanRegionMode.HIGH_SHIFT -> "> 1814"
                            }
                        } else {
                            mode.chipLabel
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onRegionModeChange(mode) },
                            label = {
                                Text(
                                    text = labelText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            ),
                            modifier = Modifier.testTag("raman_region_chip_${mode.name.lowercase(Locale.US)}")
                        )
                    }
                }
            }

            // Search / Filter Box
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "Filter by name, mineral, or formula (e.g., TiO2, PS)...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.testTag("raman_match_clear_search")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = "Clear filter"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("raman_match_search_field")
            )

            if (overlayCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RamanOverlayColorEmerald.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, RamanOverlayColorEmerald.copy(alpha = 0.30f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onGoToDigitizer)
                        .testTag("raman_active_overlay_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$overlayCount/2 active on Digitizer · View",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = RamanOverlayColorEmerald
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open Digitizer tab",
                            tint = RamanOverlayColorEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RamanEmptyPinsPromptCard(
    onGoToDigitizer: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("raman_match_empty_pins_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(PrimaryPurple.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Fingerprint,
                    contentDescription = null,
                    tint = PrimaryPurple,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = "Pin Raman peaks to match",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Tap sharp peaks on your Raman spectrum in Tab 1 (even 1–2 diagnostic lines like Si 520.7 or Diamond 1332 cm⁻¹) to search the ROD & Open Specy library.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onGoToDigitizer,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("raman_go_pin_peaks_button")
            ) {
                Text("Go Pin Peaks in Tab 1", fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun RamanEmptyXyPromptCard(
    onOpenPasteXy: () -> Unit,
    onLoadSampleXy: (useAnatase: Boolean) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("raman_match_empty_xy_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(RamanOverlayColorEmerald.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentPaste,
                    contentDescription = null,
                    tint = RamanOverlayColorEmerald,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = "Paste a raw Raman XY spectrum",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Paste 2-column CSV/TXT (raman_shift, intensity) to compute fluorescence-immune 1st-derivative HQI % correlation against the offline library.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenPasteXy,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("raman_empty_paste_xy_button")
                ) {
                    Text("Paste XY Data", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { onLoadSampleXy(false) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("raman_empty_sample_ps_button")
                ) {
                    Text("Try PS Sample")
                }
            }
        }
    }
}

@Composable
private fun RamanPasteXyDialog(
    initialText: String,
    parseError: String?,
    onLoadSample: (useAnatase: Boolean) -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste / Import Raman XY") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste 2-column (raman_shift, intensity) CSV or tab-separated data. Header rows and comments are skipped automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = { onLoadSample(false) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("raman_dialog_sample_ps")
                    ) {
                        Text("Load Polystyrene")
                    }
                    TextButton(
                        onClick = { onLoadSample(true) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("raman_dialog_sample_tio2")
                    ) {
                        Text("Load TiO₂")
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("150, 12.4\n166, 15.1\n182, 19.8\n...") },
                    minLines = 6,
                    maxLines = 10,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("raman_paste_xy_textfield")
                )
                if (parseError != null) {
                    Text(
                        text = parseError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(draft) },
                enabled = draft.isNotBlank(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("raman_paste_xy_confirm")
            ) {
                Text("Run HQI Match")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun RamanNoMatchesCard(
    hasQuery: Boolean,
    hasRegionFilter: Boolean,
    hasDomainFilter: Boolean,
    isHqiMode: Boolean,
    onResetFilters: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (hasQuery) "No matches fit your filter" else "No Raman standards matched",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = when {
                    hasQuery -> "Try a different mineral name, polymer, or chemical formula."
                    isHqiMode -> "Try a wider spectral region or verify your XY shift values span 150–3334 cm⁻¹."
                    else -> "Try widening the search window or resetting the domain and region filters."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (hasQuery || hasRegionFilter || hasDomainFilter) {
                Button(
                    onClick = onResetFilters,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("raman_reset_match_filters")
                ) {
                    Text("Reset Filters")
                }
            }
        }
    }
}

@Composable
private fun RamanMatchResultCard(
    rank: Int,
    result: RamanMatchResult,
    isExpanded: Boolean,
    overlayColor: Color?,
    onToggleExpand: () -> Unit,
    onToggleOverlay: () -> Unit
) {
    val compound = result.compound
    val isOverlaySelected = overlayColor != null
    val hqi = result.hqiPct
    val scoreValue = hqi ?: result.scorePct.toFloat()
    val scoreFg = when {
        scoreValue >= 75f -> ScienceEmerald
        scoreValue >= 50f -> ScoreAmber
        else -> ScoreGray
    }
    val scoreBg = when {
        scoreValue >= 75f -> ScoreGreenContainer
        scoreValue >= 50f -> ScoreAmberContainer
        else -> ScoreGrayContainer
    }
    val isRod = compound.source.contains("ROD", ignoreCase = true)

    val topRefShifts = remember(compound.peaks) {
        compound.peaks
            .sortedByDescending { it.intensity }
            .take(3)
            .sortedBy { it.shift }
            .joinToString(", ") { formatShift(it.shift) }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
            .testTag("raman_match_card_${compound.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isOverlaySelected) 1.5.dp else 1.dp,
            color = overlayColor?.copy(alpha = 0.7f) ?: OutlineColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (rank == 1) PrimaryPurple else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (rank == 1) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = compound.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (compound.formula.isNotBlank()) {
                            RamanMetaPill(
                                text = compound.formula,
                                bg = MaterialTheme.colorScheme.surfaceVariant,
                                fg = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (compound.laserNm.isNotBlank()) {
                            RamanMetaPill(
                                text = "${compound.laserNm} nm",
                                bg = LaserBadgeBg,
                                fg = PrimaryPurple
                            )
                        }
                        RamanMetaPill(
                            text = compound.source,
                            bg = if (isRod) RodBadgeBg else ScienceTeal.copy(alpha = 0.10f),
                            fg = if (isRod) RodBadgeFg else ScienceTeal
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = scoreBg
                ) {
                    Text(
                        text = if (hqi != null) {
                            String.format(Locale.US, "HQI %.1f%%", hqi)
                        } else {
                            "${result.scorePct}%"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = scoreFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Compact match summary
            Text(
                text = if (hqi != null) {
                    String.format(Locale.US, "HQI %.1f%% · Fluorescence-Immune 1st-Deriv", hqi)
                } else {
                    "${result.matchedUserPeaks}/${result.totalUserPeaks} pins matched · Top ref: $topRefShifts cm⁻¹"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (hqi != null) ScienceEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )

            // Action row: color-coded live Overlay chip + Expand table toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeChipColor = overlayColor ?: PrimaryPurple
                FilterChip(
                    selected = isOverlaySelected,
                    onClick = onToggleOverlay,
                    leadingIcon = {
                        if (overlayColor != null) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(overlayColor)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Layers,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    label = { Text(if (isOverlaySelected) "Overlay On" else "Overlay") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = activeChipColor.copy(alpha = 0.14f),
                        selectedLabelColor = activeChipColor,
                        selectedLeadingIconColor = activeChipColor
                    ),
                    modifier = Modifier.testTag("raman_overlay_chip_${compound.id}")
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleExpand)
                        .testTag("raman_expand_peaks_${compound.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isExpanded) "Hide Peaks" else "Compare ${result.peakMatches.size} Peaks",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryPurple
                        )
                        Icon(
                            imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse peak comparison" else "Expand peak comparison",
                            tint = PrimaryPurple,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Expandable Peak-by-Peak Comparison Table
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(modifier = Modifier.width(20.dp))
                        Text(
                            text = "Ref cm⁻¹",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Pin cm⁻¹",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Δν",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.width(36.dp)
                        )
                        Text(
                            text = "Ref I%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.width(44.dp)
                        )
                        Text(
                            text = "Pin I%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.width(44.dp)
                        )
                    }

                    HorizontalDivider(color = OutlineColor)

                    result.peakMatches.forEach { row ->
                        RamanPeakComparisonTableRow(row = row)
                    }
                }
            }
        }
    }
}

@Composable
private fun RamanPeakComparisonTableRow(row: RamanPeakComparisonRow) {
    val deltaText = row.deltaShift?.let { d ->
        val rounded = d.roundToInt()
        if (rounded > 0) "+$rounded" else "$rounded"
    } ?: "—"
    val pinIntText = row.userIntensityPct?.let { "${it.roundToInt()}%" } ?: "—"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width(20.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            when {
                row.isMatched -> Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Matched peak",
                    tint = ScienceEmerald,
                    modifier = Modifier.size(14.dp)
                )
                row.isMajor -> Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ScoreAmber)
                )
                else -> Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(OutlineColor)
                )
            }
        }

        Text(
            text = formatShift(row.refShift),
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = if (row.isMatched || row.isMajor) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )

        Text(
            text = row.userShift?.let { formatShift(it) } ?: "—",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = if (row.isMatched) FontWeight.SemiBold else FontWeight.Normal,
            color = if (row.isMatched) ScienceEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )

        Text(
            text = deltaText,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = if (row.isMatched) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(36.dp)
        )

        Text(
            text = "${row.refIntensity.roundToInt()}%",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = if (row.isMajor && !row.isMatched) ScoreAmber else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (row.isMajor && !row.isMatched) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(44.dp)
        )

        Text(
            text = pinIntText,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = if (row.isMatched && row.userIntensityPct != null) PrimaryPurple else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (row.isMatched && row.userIntensityPct != null) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(44.dp)
        )
    }
}

@Composable
private fun RamanMetaPill(
    text: String,
    bg: Color,
    fg: Color
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

private fun formatShift(shift: Float): String {
    val rounded = shift.roundToInt()
    return if (abs(shift - rounded) >= 0.2f && shift < 1000f) {
        String.format(Locale.US, "%.1f", shift)
    } else {
        "$rounded"
    }
}
