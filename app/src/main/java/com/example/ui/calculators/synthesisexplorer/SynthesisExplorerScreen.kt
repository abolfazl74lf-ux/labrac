package com.example.ui.calculators.synthesisexplorer

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.reagents.ChemicalReagent
import com.example.ui.calculators.reagentselector.ReagentQuickViewSheet
import com.example.ui.calculators.reagentselector.formatChemicalText
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SynthesisExplorerScreen(
    viewModel: SynthesisExplorerViewModel,
    onBack: () -> Unit,
    onDrawInMolSketch: () -> Unit,
    onJumpToReagentsTab: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingHandoff by MolSketchHandoffBridge.pendingMolecule.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current

    var showImportSheet by remember { mutableStateOf(false) }
    var showAudioGuide by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var quickViewReagent by remember { mutableStateOf<ChemicalReagent?>(null) }

    // Automatically receive live molecules pushed from MolSketch's "Synthesis" button
    LaunchedEffect(pendingHandoff) {
        val incoming = MolSketchHandoffBridge.consumePendingMolecule() ?: return@LaunchedEffect
        viewModel.loadMolecule(incoming, sourceLabel = "Imported from MolSketch")
        snackbarHostState.showSnackbar("Loaded molecule from MolSketch")
    }

    fun shareCurrentReport() {
        val reportText = viewModel.buildShareableReport()
        if (reportText.isNullOrBlank()) {
            scope.launch {
                snackbarHostState.showSnackbar("Load a molecule first to share a report")
            }
            return
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Reactivity Report — ${uiState.displayTitle}")
            putExtra(Intent.EXTRA_TEXT, reportText)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Reactivity Report"))
    }

    fun exportToLabNotebook() {
        if (uiState.advisoryReport == null) {
            scope.launch {
                snackbarHostState.showSnackbar("Load a molecule first to export a report")
            }
            return
        }
        viewModel.exportReportToLabNotebook { saved ->
            scope.launch {
                snackbarHostState.showSnackbar(
                    if (saved) "Reactivity analysis saved to Lab Notebook"
                    else "Could not save report to Lab Notebook"
                )
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Synthesis Explorer",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("synthesis_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TooltipBox(
                            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                            tooltip = { PlainTooltip { Text("Import from MolSketch") } },
                            state = rememberTooltipState()
                        ) {
                            IconButton(
                                onClick = { showImportSheet = true },
                                modifier = Modifier.testTag("synthesis_import_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = "Import from MolSketch",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = { showAudioGuide = true },
                            modifier = Modifier.testTag("synthesis_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = "Audio Guide",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("synthesis_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "How LabRAC analyzes molecular reactivity",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.testTag("synthesis_overflow_menu")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Import from MolSketch") },
                                    leadingIcon = { Icon(Icons.Outlined.FolderOpen, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showImportSheet = true
                                    },
                                    modifier = Modifier.testTag("synthesis_menu_import")
                                )
                                DropdownMenuItem(
                                    text = { Text("Quick Lab Examples") },
                                    leadingIcon = { Icon(Icons.Outlined.Science, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showImportSheet = true
                                    },
                                    modifier = Modifier.testTag("synthesis_menu_load_sample")
                                )
                                DropdownMenuItem(
                                    text = { Text("Export Report to Lab Notebook") },
                                    leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, contentDescription = null) },
                                    enabled = uiState.advisoryReport != null,
                                    onClick = {
                                        showOverflowMenu = false
                                        exportToLabNotebook()
                                    },
                                    modifier = Modifier.testTag("synthesis_menu_export_notebook")
                                )
                                DropdownMenuItem(
                                    text = { Text("Share Reactivity Report") },
                                    leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                    enabled = uiState.advisoryReport != null,
                                    onClick = {
                                        showOverflowMenu = false
                                        shareCurrentReport()
                                    },
                                    modifier = Modifier.testTag("synthesis_menu_share_report")
                                )
                                if (uiState.molecule != null) {
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Clear Canvas") },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            viewModel.clearCanvas()
                                        },
                                        modifier = Modifier.testTag("synthesis_menu_clear")
                                    )
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        val molecule = uiState.molecule
        val report = uiState.advisoryReport

        if (molecule == null || report == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                EmptyIdentityBar(onOpenImport = { showImportSheet = true })
                EmptySynthesisState(
                    onOpenImport = { showImportSheet = true },
                    onDrawInMolSketch = onDrawInMolSketch,
                    onSelectSample = { viewModel.loadMolecule(it, sourceLabel = "Sample Molecule") },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Clean Molecule Identity Bar (title + Unicode formula pill + exact MW)
                MoleculeIdentityBar(
                    title = uiState.displayTitle.ifBlank { "Custom Structure" },
                    sourceLabel = uiState.sourceLabel,
                    formula = uiState.formula,
                    molarMassFormatted = uiState.molarMassFormatted,
                    groupCount = report.functionalGroups.size,
                    fragmentCount = report.fragmentCount
                )

                // Polite Amber Valence Warning Banner (if drawing has impossible valence)
                if (report.valenceWarnings.isNotEmpty()) {
                    ValenceWarningBanner(
                        warnings = report.valenceWarnings,
                        isDark = isDark
                    )
                }

                // Adaptive Canvas + Read-Only Advisory Panel Layout
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val isWide = maxWidth >= 700.dp
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            InteractiveSynthesisCanvas(
                                molecule = molecule,
                                bundles = uiState.bundles,
                                selectedBundle = uiState.selectedBundle,
                                showHotspots = uiState.showHotspots,
                                onToggleHotspots = viewModel::toggleHotspots,
                                onBundleSelected = viewModel::selectBundle,
                                modifier = Modifier
                                    .weight(1.1f)
                                    .fillMaxHeight()
                                    .padding(bottom = 12.dp)
                            )
                            AdvisoryPanelContainer(
                                uiState = uiState,
                                report = report,
                                onModeSelected = viewModel::selectMode,
                                onSelectBundle = viewModel::selectBundle,
                                hasLinkedReagent = { id -> viewModel.findReagentById(id) != null },
                                onOpenReagentInfo = { id -> quickViewReagent = viewModel.findReagentById(id) },
                                modifier = Modifier
                                    .weight(0.9f)
                                    .fillMaxHeight()
                            )
                        }
                    } else {
                        val canvasHeight = (maxHeight * 0.40f).coerceIn(210.dp, 320.dp)
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            InteractiveSynthesisCanvas(
                                molecule = molecule,
                                bundles = uiState.bundles,
                                selectedBundle = uiState.selectedBundle,
                                showHotspots = uiState.showHotspots,
                                onToggleHotspots = viewModel::toggleHotspots,
                                onBundleSelected = viewModel::selectBundle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(canvasHeight)
                            )
                            AdvisoryPanelContainer(
                                uiState = uiState,
                                report = report,
                                onModeSelected = viewModel::selectMode,
                                onSelectBundle = viewModel::selectBundle,
                                hasLinkedReagent = { id -> viewModel.findReagentById(id) != null },
                                onOpenReagentInfo = { id -> quickViewReagent = viewModel.findReagentById(id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showImportSheet) {
        MolSketchImportSheet(
            onDismiss = { showImportSheet = false },
            onSelectMolecule = { mol, source -> viewModel.loadMolecule(mol, sourceLabel = source) },
            onDrawInMolSketch = onDrawInMolSketch
        )
    }

    quickViewReagent?.let { reagent ->
        ReagentQuickViewSheet(
            reagent = reagent,
            categoryLabel = viewModel.categoryDisplayLabel(reagent.category),
            onDismiss = { quickViewReagent = null },
            onJumpToReagentsTab = {
                quickViewReagent = null
                onJumpToReagentsTab()
            },
            onAddToNotebook = { target ->
                viewModel.saveReagentToNotebook(target) { saved ->
                    scope.launch {
                        quickViewReagent = null
                        snackbarHostState.showSnackbar(
                            if (saved) "Saved ${target.name} to Lab Notebook"
                            else "Could not save reagent note"
                        )
                    }
                }
            }
        )
    }

    if (showAudioGuide) {
        AudioGuidePlaceholderSheet(
            toolName = "Synthesis Explorer",
            title = "Audio Guide — Synthesis Explorer",
            subtitle = "Read-only molecular reactivity, EAS directing rules & chemoselectivity advisor",
            onDismiss = { showAudioGuide = false }
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "How LabRAC Analyzes Molecular Reactivity",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Functional Group Perception" to
                    "Synthesis Explorer parses your 2D molecular graph (Kekulé or aromatic rings, fused bicyclics, heterocycles, formal charges) using strict hierarchical atom claiming so motifs like carboxylic acids, esters, and amides are never double-counted as ketones or alcohols.",
                "Aromatic EAS & Directing Rules" to
                    "For benzene, naphthalene, and heterocyclic rings, substituents are scored across ortho, meta, and para positions with strongest-activator dominance and steric crowding penalties. Strongly deactivated or basic nitrogen rings automatically flag Friedel–Crafts alkylation/acylation as blocked.",
                "Steric, Electronic & C–H Reactivity" to
                    "The engine detects α,β-unsaturated Michael acceptors (1,2 vs 1,4 selectivity), conjugated dienes, steric hindrance (3°/neopentyl Sₙ2 blocks), and C–H acidity tiers (active methylene, α-acidic carbonyl, benzylic, allylic, and aliphatic positions).",
                "Whole-Molecule Chemoselectivity" to
                    "Every recommended transformation is cross-checked against all other functional groups present on your molecule. Green badges indicate chemoselective conditions, amber badges list competing groups that may react, red badges flag blocked pathways, and indigo strategy tips suggest textbook protecting groups."
            )
        )
    }
}

@Composable
private fun EmptyIdentityBar(onOpenImport: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "No molecule loaded",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                onClick = onOpenImport,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("identity_bar_import_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Import",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun MoleculeIdentityBar(
    title: String,
    sourceLabel: String,
    formula: String,
    molarMassFormatted: String,
    groupCount: Int,
    fragmentCount: Int
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("molecule_identity_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (molarMassFormatted.isNotBlank()) append(molarMassFormatted)
                        append(" • $groupCount ${if (groupCount == 1) "group" else "groups"}")
                        if (fragmentCount > 1) append(" • $fragmentCount fragments")
                        else if (sourceLabel.isNotBlank()) append(" • $sourceLabel")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (formula.isNotBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = formula,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun ValenceWarningBanner(
    warnings: List<ValenceWarning>,
    isDark: Boolean
) {
    val first = warnings.first()
    val extra = warnings.size - 1
    val bg = if (isDark) Color(0xFF3A2D14) else Color(0xFFFFF6E5)
    val fg = if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E)
    val border = if (isDark) Color(0xFF6B5220) else Color(0xFFFDE68A)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("valence_warning_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = "Drawing check warning",
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = formatChemicalText(
                    buildString {
                        append("Drawing check: ")
                        append(first.message)
                        append(" — results may be affected")
                        if (extra > 0) append(" (+$extra more)")
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = fg,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun AdvisoryPanelContainer(
    uiState: SynthesisExplorerUiState,
    report: FullMolecularAdvisoryReport,
    onModeSelected: (AdvisoryPanelMode) -> Unit,
    onSelectBundle: (AdvisorySiteBundle) -> Unit,
    hasLinkedReagent: (String?) -> Boolean,
    onOpenReagentInfo: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Pinned Mode Bar right below the canvas
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("advisory_mode_segmented_row")
        ) {
            SegmentedButton(
                selected = uiState.activeMode == AdvisoryPanelMode.OVERVIEW,
                onClick = { onModeSelected(AdvisoryPanelMode.OVERVIEW) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("btn_mode_overview")
            ) {
                Text(
                    text = "Overview",
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            SegmentedButton(
                selected = uiState.activeMode == AdvisoryPanelMode.SITE_DETAILS,
                onClick = { onModeSelected(AdvisoryPanelMode.SITE_DETAILS) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("btn_mode_site_details")
            ) {
                Text(
                    text = "Selected Site",
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        when (uiState.activeMode) {
            AdvisoryPanelMode.OVERVIEW -> {
                MoleculeOverviewPanel(
                    report = report,
                    selectedBundleId = uiState.selectedBundleId,
                    onSelectBundle = onSelectBundle,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }

            AdvisoryPanelMode.SITE_DETAILS -> {
                SiteOptionsPanel(
                    selectedBundle = uiState.selectedBundle,
                    onBackToOverview = { onModeSelected(AdvisoryPanelMode.OVERVIEW) },
                    hasLinkedReagent = hasLinkedReagent,
                    onOpenReagentInfo = onOpenReagentInfo,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptySynthesisState(
    onOpenImport: () -> Unit,
    onDrawInMolSketch: () -> Unit,
    onSelectSample: (SynthesisMolecule) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            modifier = Modifier.size(68.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Hub,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Molecular Reactivity Advisor",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Load a molecule to inspect functional groups, aromatic EAS directing, C–H acidity, chemoselectivity warnings, and protecting-group strategies.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onOpenImport,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .testTag("empty_import_molsketch_btn")
            ) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Import Archive", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onDrawInMolSketch,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .testTag("empty_draw_molsketch_btn")
            ) {
                Icon(Icons.Outlined.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Draw Structure", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Science,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "QUICK LAB EXAMPLES",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.6.sp
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SampleMolecules.all.forEach { sample ->
                        Surface(
                            onClick = { onSelectSample(sample.molecule) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("empty_sample_${sample.id}")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = sample.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${MolecularFormulaFormatter.format(sample.molecule)} • ${sample.highlight}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
