package com.example.ui.calculators.ir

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
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.ShowChart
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
import androidx.compose.ui.unit.dp
import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.example.data.DbLoadState
import com.example.data.ir.FtirCompoundDatabase
import com.example.data.ir.FtirCompoundMatcher
import com.example.data.ir.FtirMatchResult
import com.example.data.ir.FtirMatchSourceMode
import com.example.data.ir.FtirParsedXySpectrum
import com.example.data.ir.FtirRegionMode
import com.example.data.ir.PeakComparisonRow
import com.example.ui.calculators.ir.digitizer.IrOverlayColorEmerald
import com.example.ui.calculators.ir.digitizer.IrOverlayColorMagenta
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import java.util.Locale
import kotlin.math.roundToInt

private val ScoreAmber = Color(0xFFD97706)
private val ScoreAmberContainer = Color(0xFFFEF3C7)
private val ScoreGreenContainer = Color(0xFFD1FAE5)
private val ScoreGray = Color(0xFF64748B)
private val ScoreGrayContainer = Color(0xFFF1F5F9)
private val FgChipBg = Color(0xFFE0F2FE)
private val FgChipFg = Color(0xFF0369A1)
private val FpChipBg = Color(0xFFF3E8FF)
private val FpChipFg = PrimaryPurple

private const val FTIR_ATTRIBUTION_TEXT =
    "Reference FT-IR spectra derived from Open Specy (CC BY 4.0) — Labrac Offline Library."

@Composable
fun FtirCompoundMatchTab(
    sourceMode: FtirMatchSourceMode,
    pinnedPeakWavenumbers: List<Float>,
    rawXyInputText: String,
    parsedXySpectrum: FtirParsedXySpectrum?,
    xyParseError: String?,
    axisMinWn: Float,
    axisMaxWn: Float,
    toleranceCm: Float,
    regionMode: FtirRegionMode,
    searchQuery: String,
    matchResults: List<FtirMatchResult>,
    isMatching: Boolean,
    overlayCompounds: List<FtirOverlayEntry>,
    onEnsureDbLoaded: (Context) -> Unit,
    onSourceModeChange: (FtirMatchSourceMode) -> Unit,
    onImportRawXyText: (String) -> Boolean,
    onLoadSampleXy: () -> Unit,
    onClearRawXy: () -> Unit,
    onRegionModeChange: (FtirRegionMode) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToleranceChange: (Float) -> Unit,
    onToggleOverlay: (String) -> Unit,
    onExpandedMatchChange: (String?) -> Unit,
    onGoToDigitizer: () -> Unit,
    modifier: Modifier = Modifier,
    pinnedPeakIntensities: List<Float> = emptyList(),
    tracedNodeCount: Int = 0,
    yAxisMode: String = "%T"
) {
    val context = LocalContext.current
    val dbLoadState by FtirCompoundDatabase.loadState.collectAsState()

    LaunchedEffect(Unit) {
        onEnsureDbLoaded(context.applicationContext)
    }

    val expandedIds = remember { mutableStateMapOf<String, Boolean>() }
    var showToleranceEditor by remember { mutableStateOf(false) }
    var showPasteXyDialog by remember { mutableStateOf(false) }

    val overlaySlotById = remember(overlayCompounds) {
        overlayCompounds.associate { it.compound.id to it.colorSlot }
    }

    val rankedResults = remember(matchResults, searchQuery) {
        val indexed = matchResults.mapIndexed { idx, result -> (idx + 1) to result }
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) {
            indexed
        } else {
            indexed.filter { (_, r) ->
                r.compound.name.lowercase(Locale.US).contains(q) ||
                    r.compound.category.lowercase(Locale.US).contains(q) ||
                    r.compound.source.lowercase(Locale.US).contains(q) ||
                    r.compound.id.lowercase(Locale.US).contains(q)
            }
        }
    }

    val fpPinCount = remember(pinnedPeakWavenumbers) {
        pinnedPeakWavenumbers.count { it <= FtirCompoundMatcher.FINGERPRINT_CUTOFF_CM }
    }

    if (showPasteXyDialog) {
        PasteXySpectrumDialog(
            initialText = rawXyInputText,
            errorText = xyParseError,
            onDismiss = { showPasteXyDialog = false },
            onLoadSample = {
                onLoadSampleXy()
                showPasteXyDialog = false
            },
            onAnalyze = { text ->
                if (onImportRawXyText(text)) {
                    showPasteXyDialog = false
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("ftir_compound_match_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "status_filter_card") {
            CompoundMatchHeaderCard(
                dbLoadState = dbLoadState,
                sourceMode = sourceMode,
                onSourceModeChange = onSourceModeChange,
                totalPins = pinnedPeakWavenumbers.size,
                has2dIntensities = pinnedPeakIntensities.isNotEmpty(),
                tracedNodeCount = tracedNodeCount,
                yAxisMode = yAxisMode,
                fpPinCount = fpPinCount,
                parsedXySpectrum = parsedXySpectrum,
                onOpenPasteXy = { showPasteXyDialog = true },
                onLoadSampleXy = onLoadSampleXy,
                onClearRawXy = onClearRawXy,
                axisMinWn = axisMinWn,
                axisMaxWn = axisMaxWn,
                toleranceCm = toleranceCm,
                showToleranceEditor = showToleranceEditor,
                onToggleToleranceEditor = { showToleranceEditor = !showToleranceEditor },
                onToleranceChange = onToleranceChange,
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

        val needsInputPrompt = when (sourceMode) {
            FtirMatchSourceMode.TRACED_CURVE_HQI -> tracedNodeCount < 6
            FtirMatchSourceMode.PHOTO_PINS -> pinnedPeakWavenumbers.size < 2
            FtirMatchSourceMode.RAW_XY_HQI -> parsedXySpectrum == null
        }

        if (needsInputPrompt) {
            item(key = "empty_input_card") {
                when (sourceMode) {
                    FtirMatchSourceMode.TRACED_CURVE_HQI -> {
                        EmptyTracedCurvePromptCard(
                            currentNodeCount = tracedNodeCount,
                            onGoToDigitizer = onGoToDigitizer
                        )
                    }
                    FtirMatchSourceMode.PHOTO_PINS -> {
                        EmptyPinsPromptCard(
                            currentPinCount = pinnedPeakWavenumbers.size,
                            onGoToDigitizer = onGoToDigitizer
                        )
                    }
                    FtirMatchSourceMode.RAW_XY_HQI -> {
                        EmptyRawXyPromptCard(
                            onOpenPasteXy = { showPasteXyDialog = true },
                            onLoadSampleXy = onLoadSampleXy
                        )
                    }
                }
            }
        } else if (!isMatching && rankedResults.isEmpty()) {
            item(key = "no_results_card") {
                NoMatchesCard(
                    hasQuery = searchQuery.isNotBlank(),
                    sourceMode = sourceMode,
                    regionMode = regionMode,
                    onClearSearch = { onSearchQueryChange("") },
                    onSwitchToFullMode = { onRegionModeChange(FtirRegionMode.FULL_FP_WEIGHTED) }
                )
            }
        } else {
            items(
                items = rankedResults,
                key = { (_, hit) -> hit.compound.id }
            ) { (rank, hit) ->
                val isExpanded = expandedIds[hit.compound.id] == true
                val overlaySlot = overlaySlotById[hit.compound.id]
                CompoundMatchResultCard(
                    rank = rank,
                    result = hit,
                    isExpanded = isExpanded,
                    overlaySlot = overlaySlot,
                    onToggleExpand = {
                        val next = !isExpanded
                        expandedIds[hit.compound.id] = next
                        onExpandedMatchChange(if (next) hit.compound.id else null)
                    },
                    onToggleOverlay = {
                        onToggleOverlay(hit.compound.id)
                    }
                )
            }
        }

        item(key = "attribution_footer") {
            Text(
                text = FTIR_ATTRIBUTION_TEXT,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("ftir_attribution_footer")
            )
        }
    }
}

@Composable
private fun CompoundMatchHeaderCard(
    dbLoadState: DbLoadState,
    sourceMode: FtirMatchSourceMode,
    onSourceModeChange: (FtirMatchSourceMode) -> Unit,
    totalPins: Int,
    has2dIntensities: Boolean,
    tracedNodeCount: Int,
    yAxisMode: String,
    fpPinCount: Int,
    parsedXySpectrum: FtirParsedXySpectrum?,
    onOpenPasteXy: () -> Unit,
    onLoadSampleXy: () -> Unit,
    onClearRawXy: () -> Unit,
    axisMinWn: Float,
    axisMaxWn: Float,
    toleranceCm: Float,
    showToleranceEditor: Boolean,
    onToggleToleranceEditor: () -> Unit,
    onToleranceChange: (Float) -> Unit,
    regionMode: FtirRegionMode,
    onRegionModeChange: (FtirRegionMode) -> Unit,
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
                    modifier = Modifier.testTag("ftir_db_status_pill")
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
                            .testTag("ftir_db_diagnostic_message")
                    )
                }
            }

            // 3-Option Matching Source Mode Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FtirMatchSourceMode.entries.forEach { mode ->
                    val selected = mode == sourceMode
                    FilterChip(
                        selected = selected,
                        onClick = { onSourceModeChange(mode) },
                        leadingIcon = {
                            Icon(
                                imageVector = when (mode) {
                                    FtirMatchSourceMode.TRACED_CURVE_HQI -> Icons.Outlined.Gesture
                                    FtirMatchSourceMode.PHOTO_PINS -> Icons.Outlined.Fingerprint
                                    FtirMatchSourceMode.RAW_XY_HQI -> Icons.Outlined.ShowChart
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = mode.label,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                            selectedLabelColor = ScienceTeal,
                            selectedLeadingIconColor = ScienceTeal
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ftir_source_mode_${mode.name.lowercase(Locale.US)}")
                    )
                }
            }

            // Mode-specific summary / Raw XY import controls
            when (sourceMode) {
                FtirMatchSourceMode.TRACED_CURVE_HQI -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (tracedNodeCount >= 6) {
                            ScienceTeal.copy(alpha = 0.08f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (tracedNodeCount >= 6) ScienceTeal.copy(alpha = 0.28f) else OutlineColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$tracedNodeCount spline nodes · $yAxisMode · Lag ±16 cm⁻¹",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (tracedNodeCount >= 6) ScienceTeal else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "70% 1st-deriv HQI + 30% peak intensity" +
                                        if (tracedNodeCount >= 6) {
                                            if (isMatching) " · Matching…" else " · $matchCount shown"
                                        } else {
                                            " · Need ≥6 nodes"
                                        },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = onGoToDigitizer,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("ftir_edit_traced_curve_button")
                            ) {
                                Text("Edit", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                FtirMatchSourceMode.PHOTO_PINS -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val pinText = if (totalPins == 1) "1 pinned peak" else "$totalPins pinned peaks"
                            val intLabel = if (has2dIntensities) " · 2D int." else ""
                            Text(
                                text = "$pinText · $fpPinCount in FP$intLabel",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Range ${axisMaxWn.roundToInt()}–${axisMinWn.roundToInt()} cm⁻¹" +
                                    if (totalPins >= 2) {
                                        if (isMatching) " · Matching…" else " · $matchCount shown"
                                    } else {
                                        " · Synced from Tab 1"
                                    },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        TolerancePillButton(
                            toleranceCm = toleranceCm,
                            isExpanded = showToleranceEditor,
                            onClick = onToggleToleranceEditor
                        )
                    }
                }
                FtirMatchSourceMode.RAW_XY_HQI -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onOpenPasteXy,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ftir_paste_xy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Paste / Import XY", maxLines = 1)
                        }

                        FilledTonalButton(
                            onClick = onLoadSampleXy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ftir_load_sample_xy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Science,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Load Sample XY", maxLines = 1)
                        }
                    }

                    if (parsedXySpectrum != null) {
                        val unitText = if (parsedXySpectrum.detectedTransmittance) {
                            "Detected %T → Absorbance"
                        } else {
                            "Detected Absorbance"
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ScienceEmerald.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, ScienceEmerald.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${parsedXySpectrum.sourceLabel} · ${parsedXySpectrum.points.size} pts",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = ScienceEmerald,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${parsedXySpectrum.minWn.roundToInt()}–${parsedXySpectrum.maxWn.roundToInt()} cm⁻¹ · $unitText" +
                                            if (isMatching) " · Correlating…" else " · $matchCount shown",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = onClearRawXy,
                                    modifier = Modifier.testTag("ftir_clear_xy_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Clear raw XY spectrum",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }

            // Expandable Tolerance Editor
            AnimatedVisibility(visible = showToleranceEditor && sourceMode == FtirMatchSourceMode.PHOTO_PINS) {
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
                            text = "Peak Match Tolerance",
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
                        valueRange = 5f..100f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ftir_match_tolerance_slider")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(10f, 15f, 25f, 40f).forEach { preset ->
                            val selected = kotlin.math.abs(toleranceCm - preset) < 0.5f
                            FilterChip(
                                selected = selected,
                                onClick = { onToleranceChange(preset) },
                                label = { Text("±${preset.toInt()} cm⁻¹") },
                                modifier = Modifier.testTag("ftir_tol_preset_${preset.toInt()}")
                            )
                        }
                    }
                }
            }

            // Region Mode Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FtirRegionMode.entries.forEach { mode ->
                    val selected = mode == regionMode
                    val label = if (sourceMode != FtirMatchSourceMode.PHOTO_PINS) {
                        when (mode) {
                            FtirRegionMode.FULL_FP_WEIGHTED -> "Full (500–3684)"
                            FtirRegionMode.FINGERPRINT_ONLY -> "FP (500–1508)"
                            FtirRegionMode.FUNCTIONAL_GROUP_ONLY -> "FG (1508–3684)"
                        }
                    } else {
                        mode.chipLabel
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onRegionModeChange(mode) },
                        label = {
                            Text(
                                text = label,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            selectedLabelColor = PrimaryPurple
                        ),
                        modifier = Modifier.testTag("ftir_region_chip_${mode.name.lowercase(Locale.US)}")
                    )
                }
            }

            // Search / Filter Box
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "Filter matches by name, category, or source...",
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
                            modifier = Modifier.testTag("ftir_match_clear_search")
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
                    .testTag("ftir_match_search_field")
            )

            // Active overlay status jump bar
            if (overlayCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = IrOverlayColorEmerald.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, IrOverlayColorEmerald.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onGoToDigitizer)
                        .testTag("ftir_view_overlay_on_canvas")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$overlayCount/2 reference stick overlay${if (overlayCount == 1) "" else "s"} active on Digitizer",
                            style = MaterialTheme.typography.labelMedium,
                            color = IrOverlayColorEmerald,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "View",
                                style = MaterialTheme.typography.labelMedium,
                                color = IrOverlayColorEmerald,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "View overlay on Digitizer canvas",
                                tint = IrOverlayColorEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TolerancePillButton(
    toleranceCm: Float,
    isExpanded: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = PrimaryPurple.copy(alpha = if (isExpanded) 0.16f else 0.09f),
        border = BorderStroke(
            1.dp,
            PrimaryPurple.copy(alpha = if (isExpanded) 0.55f else 0.25f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("ftir_match_tolerance_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Tune,
                contentDescription = "Adjust match tolerance",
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

@Composable
private fun PasteXySpectrumDialog(
    initialText: String,
    errorText: String?,
    onDismiss: () -> Unit,
    onLoadSample: () -> Unit,
    onAnalyze: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Paste / Import Raw XY Spectrum",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste 2-column CSV, TSV, or TXT data (wavenumber cm⁻¹, %T or Absorbance). Headers are skipped automatically and %T is converted to Absorbance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = {
                        Text(
                            "4000, 96.4\n3984, 96.2\n...\n1456, 42.1",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    minLines = 6,
                    maxLines = 10,
                    isError = errorText != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ftir_xy_paste_textfield")
                )
                if (errorText != null) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                OutlinedButton(
                    onClick = onLoadSample,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("ftir_dialog_load_sample_xy")
                ) {
                    Icon(Icons.Filled.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Use Sample Polypropylene (PP) CSV")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAnalyze(text) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("ftir_xy_analyze_button")
            ) {
                Text("Correlate (HQI)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun EmptyRawXyPromptCard(
    onOpenPasteXy: () -> Unit,
    onLoadSampleXy: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ftir_match_empty_xy_card"),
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
                    .background(ScienceTeal.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.ShowChart,
                    contentDescription = null,
                    tint = ScienceTeal,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = "Full-Spectrum 1st-Derivative HQI",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Paste a raw 2-column CSV/TXT spectrum from Excel or your spectrometer. Baseline drift is removed automatically via 1st-derivative Pearson correlation against 4,487 Open Specy spectra.",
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
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Paste XY")
                }
                FilledTonalButton(
                    onClick = onLoadSampleXy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Load Sample XY")
                }
            }
        }
    }
}

@Composable
private fun EmptyTracedCurvePromptCard(
    currentNodeCount: Int,
    onGoToDigitizer: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ftir_match_empty_traced_card"),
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
                    .background(ScienceTeal.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Gesture,
                    contentDescription = null,
                    tint = ScienceTeal,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = "Trace Your Spectrum Curve",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (currentNodeCount in 1..5) {
                    "Your curve currently has $currentNodeCount spline nodes. Trace further across key absorption bands (at least 6 nodes) for lag-tolerant 1st-derivative HQI matching."
                } else {
                    "Switch to Tab 1 (Digitizer), choose Trace, and glide one finger along the FT-IR curve. Your smoothed spline feeds directly into lag-tolerant HQI + peak-intensity matching."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onGoToDigitizer,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ScienceTeal),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ftir_go_trace_curve_button")
            ) {
                Text(
                    text = "Go Trace in Tab 1",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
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
private fun EmptyPinsPromptCard(
    currentPinCount: Int,
    onGoToDigitizer: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ftir_match_empty_pins_card"),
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
                text = "Pin at least 2 peaks to match",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (currentPinCount == 1) {
                    "You have 1 peak pinned. Add at least 1 more band in the Digitizer (including fingerprint bands below 1500 cm⁻¹ for stronger separation)."
                } else {
                    "Pin characteristic peaks from your FT-IR spectrum in Tab 1 (especially fingerprint bands below 1500 cm⁻¹) to rank matching reference compounds."
                },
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
                    .testTag("ftir_go_pin_peaks_button")
            ) {
                Text(
                    text = "Go Pin Peaks in Tab 1",
                    fontWeight = FontWeight.SemiBold
                )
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
private fun NoMatchesCard(
    hasQuery: Boolean,
    sourceMode: FtirMatchSourceMode,
    regionMode: FtirRegionMode,
    onClearSearch: () -> Unit,
    onSwitchToFullMode: () -> Unit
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
                text = if (hasQuery) "No matches fit your filter" else "No matches in active region",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = when {
                    hasQuery -> "Try a different compound name, polymer category, or clear the search box."
                    sourceMode == FtirMatchSourceMode.TRACED_CURVE_HQI ->
                        "No reference spectrum achieved significant correlation against your traced curve. Check 2D calibration bounds or switch to Full (500–3684)."
                    sourceMode == FtirMatchSourceMode.RAW_XY_HQI ->
                        "No reference spectrum achieved significant 1st-derivative correlation in this region. Try switching to Full (500–3684)."
                    else ->
                        "None of your pinned peaks fall inside ${regionMode.label}. Try widening tolerance or switching back to Full (FP-Weighted)."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (hasQuery) {
                Button(
                    onClick = onClearSearch,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ftir_no_match_clear_search")
                ) {
                    Text("Clear Filter")
                }
            } else if (regionMode != FtirRegionMode.FULL_FP_WEIGHTED) {
                Button(
                    onClick = onSwitchToFullMode,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ftir_no_match_switch_full")
                ) {
                    Text("Switch to Full Range")
                }
            }
        }
    }
}

@Composable
private fun CompoundMatchResultCard(
    rank: Int,
    result: FtirMatchResult,
    isExpanded: Boolean,
    overlaySlot: Int?,
    onToggleExpand: () -> Unit,
    onToggleOverlay: () -> Unit
) {
    val isOverlaySelected = overlaySlot != null
    val overlayColor = when (overlaySlot) {
        0 -> IrOverlayColorEmerald
        1 -> IrOverlayColorMagenta
        else -> PrimaryPurple
    }

    val scoreFg = when {
        result.scorePct >= 75 -> ScienceEmerald
        result.scorePct >= 50 -> ScoreAmber
        else -> ScoreGray
    }
    val scoreBg = when {
        result.scorePct >= 75 -> ScoreGreenContainer
        result.scorePct >= 50 -> ScoreAmberContainer
        else -> ScoreGrayContainer
    }
    val hqi = result.hqiPct

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ftir_match_card_${result.compound.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isOverlaySelected) 1.5.dp else 1.dp,
            color = if (isOverlaySelected) overlayColor.copy(alpha = 0.72f) else OutlineColor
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
                        text = result.compound.name,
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
                        MetaPill(
                            text = result.compound.category,
                            bg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                            fg = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        MetaPill(
                            text = result.compound.source,
                            bg = ScienceTeal.copy(alpha = 0.10f),
                            fg = ScienceTeal
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = scoreBg
                ) {
                    Text(
                        text = if (hqi != null && result.bestLagCm == null) {
                            String.format(Locale.US, "HQI %.1f%%", hqi)
                        } else {
                            "${result.scorePct}%"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = scoreFg,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Breakdown line
            Text(
                text = when {
                    hqi != null && result.bestLagCm != null -> {
                        val lagText = if (result.bestLagCm == 0) {
                            "0 cm⁻¹ lag"
                        } else {
                            String.format(Locale.US, "%+d cm⁻¹ lag", result.bestLagCm)
                        }
                        String.format(
                            Locale.US,
                            "HQI %.1f%% · %s · %d/%d ref peaks aligned",
                            hqi,
                            lagText,
                            result.matchedUserPeaks,
                            result.totalUserPeaks
                        )
                    }
                    hqi != null -> String.format(
                        Locale.US,
                        "HQI %.1f%% · 1st-Derivative Correlation · %d/%d ref peaks near maxima",
                        hqi,
                        result.matchedUserPeaks,
                        result.totalUserPeaks
                    )
                    else ->
                        "${result.matchedUserPeaks}/${result.totalUserPeaks} 2D pins matched · ${result.matchedFingerprintCount} in Fingerprint (400–1500 cm⁻¹)"
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )

            // Action row: Color-coded Live Overlay toggle + Expand peak table
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isOverlaySelected,
                    onClick = onToggleOverlay,
                    leadingIcon = {
                        if (isOverlaySelected) {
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
                    label = {
                        Text(if (isOverlaySelected) "Overlay On" else "Overlay")
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = overlayColor.copy(alpha = 0.14f),
                        selectedLabelColor = overlayColor
                    ),
                    modifier = Modifier.testTag("ftir_overlay_chip_${result.compound.id}")
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleExpand)
                        .testTag("ftir_expand_peaks_${result.compound.id}")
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
                        Spacer(modifier = Modifier.width(22.dp))
                        Text(
                            text = "Ref cm⁻¹",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (hqi != null) "Obs." else "Pinned",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Δν",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.75f)
                        )
                        Text(
                            text = "Reg",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(38.dp)
                        )
                        Text(
                            text = "Int%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(42.dp)
                        )
                    }

                    HorizontalDivider(color = OutlineColor)

                    result.peakMatches.forEach { row ->
                        PeakComparisonTableRow(row = row)
                    }
                }
            }
        }
    }
}

@Composable
private fun PeakComparisonTableRow(row: PeakComparisonRow) {
    val deltaText = row.deltaWn?.let { d ->
        val rounded = d.roundToInt()
        if (rounded > 0) "+$rounded" else "$rounded"
    } ?: "—"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width(22.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            when {
                row.isMatched -> Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Matched peak",
                    tint = ScienceEmerald,
                    modifier = Modifier.size(15.dp)
                )
                row.isMajor -> Box(
                    modifier = Modifier
                        .size(9.dp)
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
            text = "${row.refWn.roundToInt()}",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = if (row.isMatched || row.isMajor) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.userWn?.let { "${it.roundToInt()}" } ?: "—",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (row.isMatched) FontWeight.SemiBold else FontWeight.Normal,
                color = if (row.isMatched) ScienceEmerald else MaterialTheme.colorScheme.onSurfaceVariant
            )
            row.userIntensityPct?.let { userInt ->
                Text(
                    text = "${userInt.roundToInt()}% int",
                    fontSize = 10.sp,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(
            text = deltaText,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = if (row.isMatched) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.75f)
        )

        Box(
            modifier = Modifier.width(38.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (row.isFingerprint) FpChipBg else FgChipBg
            ) {
                Text(
                    text = if (row.isFingerprint) "FP" else "FG",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (row.isFingerprint) FpChipFg else FgChipFg,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        Text(
            text = "${row.refIntensity.roundToInt()}%",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = if (row.isMajor && !row.isMatched) ScoreAmber else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (row.isMajor && !row.isMatched) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.End,
            modifier = Modifier.width(42.dp)
        )
    }
}

@Composable
private fun MetaPill(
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
