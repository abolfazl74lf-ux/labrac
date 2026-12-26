package com.example.ui.calculators.eds

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ShareAction
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.PrimaryPurple
import java.util.Locale
import kotlin.math.abs

/**
 * Migrated and expanded SEM-EDS theory & peak-overlap guide for ToolScienceSheet.
 */
val EdsScienceInfoSections: List<Pair<String, String>> = listOf(
    "Principle & Moseley's Law" to
        "Energy-Dispersive X-Ray Spectroscopy (SEM-EDS / EDX) excites inner-shell electrons with a focused electron beam. When outer-shell electrons relax into the vacancy, characteristic X-rays are emitted whose energy follows Moseley's Law:\n\n" +
        "√ν = A × (Z − b)\n\n" +
        "• ν = Emitted X-ray frequency (proportional to energy E in keV)\n" +
        "• Z = Atomic number\n" +
        "• A, b = Shell-specific screening constants (K, L, or M series)",
    "Characteristic K, L & M Transitions" to
        "• K-series (Kα, Kβ): Transitions into the innermost K shell (n = 1). Primary diagnostic lines for light-to-mid elements (Be–Ge) below 10 keV.\n" +
        "• L-series (Lα, Lβ): Transitions into the L shell (n = 2). Dominant lines for Period 5–6 transition and post-transition metals (Cu–Bi).\n" +
        "• M-series (Mα, Mβ): Transitions into the M shell (n = 3). Strongly excited at lower voltages for heavy elements (Hf–U).",
    "SDD Detector Resolution (~130 eV)" to
        "Modern Silicon Drift Detectors (SDDs) deliver ~125–135 eV FWHM resolution at Mn Kα (5.895 keV). Any two X-ray lines separated by less than ~0.10–0.13 keV merge into a single broadened peak that requires secondary-line confirmation or deconvolution.",
    "Classic SEM-EDS Peak Overlaps" to
        "• ~2.0–2.1 keV: P Kα (2.013) / Zr Lα (2.042) / Pt Mα (2.049) / Au Mα (2.122)\n" +
        "• ~2.3–2.4 keV: S Kα (2.307) / Mo Lα (2.293) / Pb Mα (2.342)\n" +
        "• ~4.5 keV: Ti Kα (4.508) / Ba Lα (4.465)\n" +
        "• ~1.7–1.8 keV: Si Kα (1.740) / W Mα (1.775) / Ta Mα (1.710)\n\n" +
        "Tap any candidate card to verify its higher-energy partner lines (e.g., Pt Lα at 9.442 keV or Mo Kα at 17.444 keV) and check the 2× overvoltage requirement.",
    "Practical Lab Tip & Artifacts" to
        "Choose conductive coatings carefully: use Carbon coating when analyzing Au or Pt, and avoid Au/Pt coating when quantifying P, S, or Zr. Watch for Si escape peaks (parent energy − 1.740 keV) and 2× sum peaks from high count rates on major matrix elements."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EdsAnalyzerScreen(
    viewModel: EdsViewModel,
    onBack: () -> Unit
) {
    val searchMode by viewModel.searchMode.collectAsStateWithLifecycle()
    val inputEnergy by viewModel.inputEnergy.collectAsStateWithLifecycle()
    val tolerance by viewModel.tolerance.collectAsStateWithLifecycle()
    val elementQuery by viewModel.elementQuery.collectAsStateWithLifecycle()
    val selectedFamily by viewModel.selectedFamily.collectAsStateWithLifecycle()
    val matchResults by viewModel.matchResults.collectAsStateWithLifecycle()
    val artifactHints by viewModel.artifactHints.collectAsStateWithLifecycle()

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var expandedCardKey by remember { mutableStateOf<String?>(null) }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "EDS Peak Analyzer",
            title = "Audio Guide — EDS Peak Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind SEM-EDS & Peak Overlaps",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = EdsScienceInfoSections
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "EDS Peak Analyzer",
                        fontSize = 19.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (matchResults.isNotEmpty()) {
                            ShareAction(text = viewModel.generateShareText())
                        }
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("eds_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("eds_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind SEM-EDS & Peak Overlaps"
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Compact Dual-Mode Switcher
            item {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    EdsSearchMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = EdsSearchMode.entries.size
                            ),
                            selected = searchMode == mode,
                            onClick = {
                                expandedCardKey = null
                                viewModel.updateSearchMode(mode)
                            },
                            label = {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag(
                                if (mode == EdsSearchMode.ENERGY) "eds_mode_energy" else "eds_mode_element"
                            )
                        )
                    }
                }
            }

            // 2. Mode-Specific Search Controls
            item {
                if (searchMode == EdsSearchMode.ENERGY) {
                    EdsEnergyInputSection(
                        inputEnergy = inputEnergy,
                        tolerance = tolerance,
                        onEnergyChange = {
                            expandedCardKey = null
                            viewModel.updateInputEnergy(it)
                        },
                        onToleranceChange = { viewModel.updateTolerance(it) },
                        onClearEnergy = {
                            expandedCardKey = null
                            viewModel.clearActiveQuery()
                        }
                    )
                } else {
                    EdsElementInputSection(
                        query = elementQuery,
                        onQueryChange = {
                            expandedCardKey = null
                            viewModel.updateElementQuery(it)
                        },
                        onClear = {
                            expandedCardKey = null
                            viewModel.clearActiveQuery()
                        }
                    )
                }
            }

            // 3. Single-Row Line Family Filter Bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EdsLineFamilyFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFamily == filter,
                            onClick = { viewModel.updateFamilyFilter(filter) },
                            label = {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("eds_family_${filter.name.lowercase(Locale.US)}")
                        )
                    }
                }
            }

            // 4. Match Count Summary Line
            val hasActiveQuery = when (searchMode) {
                EdsSearchMode.ENERGY -> inputEnergy.toDoubleOrNull() != null
                EdsSearchMode.ELEMENT -> elementQuery.isNotBlank()
            }
            if (hasActiveQuery) {
                item {
                    val count = matchResults.size
                    val lineWord = if (count == 1) "line" else "lines"
                    val summaryText = when (searchMode) {
                        EdsSearchMode.ENERGY -> {
                            val tolLabel = tolerance.ifBlank { "0" }
                            "$count candidate $lineWord within ±$tolLabel keV"
                        }
                        EdsSearchMode.ELEMENT -> {
                            "$count matching $lineWord for \"${elementQuery.trim()}\""
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (count > 0) {
                            Text(
                                text = if (searchMode == EdsSearchMode.ENERGY) "Sorted by |Δ|" else "Tap to verify",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // 5. Empty State or Results List
            if (!hasActiveQuery) {
                item {
                    EdsQuickStartCard(
                        searchMode = searchMode,
                        onSelectOverlapPreset = { energy ->
                            expandedCardKey = null
                            viewModel.updateSearchMode(EdsSearchMode.ENERGY)
                            viewModel.updateInputEnergy(energy)
                        },
                        onSelectElementPreset = { symbol ->
                            expandedCardKey = null
                            viewModel.updateSearchMode(EdsSearchMode.ELEMENT)
                            viewModel.updateElementQuery(symbol)
                        }
                    )
                }
            } else if (matchResults.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Science,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "No matching X-ray lines",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (searchMode == EdsSearchMode.ENERGY) {
                                    "Try widening the tolerance (e.g., ±0.25 keV) or selecting All Lines."
                                } else {
                                    "Search by symbol (Pt), name (Gold), or atomic number (78)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(
                    items = matchResults,
                    key = { "${it.line.atomicNumber}_${it.line.lineType}_${it.line.energyKeV}" }
                ) { item ->
                    val cardKey = "${item.line.atomicNumber}_${item.line.lineType}_${item.line.energyKeV}"
                    EdsLineCard(
                        item = item,
                        isExpanded = expandedCardKey == cardKey,
                        onToggleExpand = {
                            expandedCardKey = if (expandedCardKey == cardKey) null else cardKey
                        }
                    )
                }
            }

            // 6. Unobtrusive Si-Detector Artifact Hint Banner (Energy mode > 0.5 keV)
            if (searchMode == EdsSearchMode.ENERGY && artifactHints.isNotEmpty()) {
                item {
                    EdsArtifactHintBanner(hints = artifactHints)
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun EdsEnergyInputSection(
    inputEnergy: String,
    tolerance: String,
    onEnergyChange: (String) -> Unit,
    onToleranceChange: (String) -> Unit,
    onClearEnergy: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            OutlinedTextField(
                value = inputEnergy,
                onValueChange = onEnergyChange,
                label = { Text("Peak Energy (keV)") },
                placeholder = { Text("e.g., 2.04") },
                trailingIcon = {
                    if (inputEnergy.isNotEmpty()) {
                        IconButton(
                            onClick = onClearEnergy,
                            modifier = Modifier.testTag("eds_clear_query_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear energy"
                            )
                        }
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.9f)
                    .testTag("eds_energy_input")
            )

            OutlinedTextField(
                value = tolerance,
                onValueChange = onToleranceChange,
                label = { Text("Tol (±)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("eds_tolerance_input")
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tol:",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 2.dp)
            )
            EdsViewModel.TOLERANCE_PRESETS.forEach { preset ->
                val isSelected = tolerance == preset
                FilterChip(
                    selected = isSelected,
                    onClick = { onToleranceChange(preset) },
                    label = {
                        Text(
                            text = "±$preset",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun EdsElementInputSection(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Element (Symbol, Name, or Z)") },
            placeholder = { Text("e.g., Pt, Gold, or 26") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search element"
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.testTag("eds_clear_query_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear element search"
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("eds_element_input")
        )

        if (query.isBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EdsViewModel.QUICK_ELEMENTS.forEach { symbol ->
                    AssistChip(
                        onClick = { onQueryChange(symbol) },
                        label = {
                            Text(
                                text = symbol,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EdsLineCard(
    item: EdsMatchResult,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val line = item.line
    val delta = item.deltaKeV

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable(onClick = onToggleExpand)
            .testTag("eds_result_card_${line.symbol}_${line.lineType}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isExpanded) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isExpanded) 1.25.dp else 0.75.dp,
            color = if (isExpanded) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isExpanded) 2.dp else 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Element Symbol Badge (44.dp × 44.dp rounded primary container tint)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Text(
                            text = line.symbol,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = 18.sp
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1
                        )
                        Text(
                            text = "${line.atomicNumber}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                }

                // Element Name & Line Badge
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = line.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = line.lineType,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                        Text(
                            text = "Z = ${line.atomicNumber}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                // Energy & Deviation Chip + Expand Indicator
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.3f keV", line.energyKeV),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse verification details" else "Expand verification details",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (delta != null) {
                        val absDelta = abs(delta)
                        val (chipBg, chipFg) = when {
                            absDelta <= 0.05 -> Color(0xFF2E7D32).copy(alpha = 0.14f) to Color(0xFF1B5E20)
                            absDelta <= 0.10 -> Color(0xFFEF6C00).copy(alpha = 0.14f) to Color(0xFFE65100)
                            else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = chipBg
                        ) {
                            Text(
                                text = String.format(Locale.US, "Δ %+.3f keV", delta),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = chipFg,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Tap-to-Expand "Verify Element" Section
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Confirm with other lines of ${line.name}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )

                        if (item.confirmationLines.isEmpty()) {
                            Text(
                                text = "No secondary characteristic lines tabulated in the standard SEM-EDS energy range for ${line.symbol}. Verify via morphology or complementary spectroscopy.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val formattedOthers = item.confirmationLines.joinToString(" • ") { other ->
                                String.format(Locale.US, "%s %s: %.3f keV", other.symbol, other.lineType, other.energyKeV)
                            }
                            Text(
                                text = formattedOthers,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Recommended SEM kV ≥ %.1f kV (2× overvoltage rule)",
                                    line.recommendedMinKv
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EdsArtifactHintBanner(hints: List<EdsArtifactHint>) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("eds_artifact_hint_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = "Detector artifact hint",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Si-Detector Artifact Check",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                hints.forEach { hint ->
                    Text(
                        text = hint.message,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                    )
                }
            }
        }
    }
}

@Composable
private fun EdsQuickStartCard(
    searchMode: EdsSearchMode,
    onSelectOverlapPreset: (String) -> Unit,
    onSelectElementPreset: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.BarChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = if (searchMode == EdsSearchMode.ENERGY) {
                    "Enter a peak energy to resolve overlaps"
                } else {
                    "Look up any element's K, L & M lines"
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (searchMode == EdsSearchMode.ENERGY) {
                    "Matches are sorted by closest energy (|Δ|). Tap any card to verify secondary lines and accelerating voltage."
                } else {
                    "Type a symbol (Pt), name (Gold), or atomic number (78) to inspect all characteristic transitions."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (searchMode == EdsSearchMode.ENERGY) "Classic overlap quick checks:" else "Popular SEM-EDS elements:",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (searchMode == EdsSearchMode.ENERGY) {
                    listOf(
                        "2.04" to "2.04 keV • P/Zr/Pt",
                        "2.31" to "2.31 keV • S/Mo/Pb",
                        "4.50" to "4.50 keV • Ti/Ba",
                        "1.74" to "1.74 keV • Si/W/Ta"
                    ).forEach { (energy, label) ->
                        AssistChip(
                            onClick = { onSelectOverlapPreset(energy) },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        )
                    }
                } else {
                    listOf("Pt", "Au", "Zr", "Mo", "Pb", "Ba").forEach { sym ->
                        AssistChip(
                            onClick = { onSelectElementPreset(sym) },
                            label = {
                                Text(
                                    text = sym,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}
