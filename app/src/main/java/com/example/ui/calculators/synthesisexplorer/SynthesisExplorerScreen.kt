package com.example.ui.calculators.synthesisexplorer

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SynthesisExplorerScreen(
    viewModel: SynthesisExplorerViewModel,
    onBack: () -> Unit,
    onDrawInMolSketch: () -> Unit,
    onOpenInMolSketch: () -> Unit,
    onJumpToReagentsTab: () -> Unit,
    onOpenNotebook: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingHandoff by MolSketchHandoffBridge.pendingMolecule.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showImportSheet by remember { mutableStateOf(false) }
    var showPathwaySheet by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showAudioGuide by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var quickViewReagent by remember { mutableStateOf<ChemicalReagent?>(null) }
    var pendingBlockedOption by remember { mutableStateOf<SiteReactionOption?>(null) }

    // Automatically receive live molecules pushed from MolSketch's "Synthesis" button
    LaunchedEffect(pendingHandoff) {
        val incoming = MolSketchHandoffBridge.consumePendingMolecule() ?: return@LaunchedEffect
        viewModel.loadMolecule(incoming)
        snackbarHostState.showSnackbar("Loaded \"${incoming.title}\" from MolSketch")
    }

    // Fade out newly modified atom highlight smoothly after applying a step
    LaunchedEffect(uiState.mutationTick) {
        if (uiState.recentlyModifiedAtomIds.isNotEmpty()) {
            delay(2400L)
            viewModel.clearRecentHighlights()
        }
    }

    val performApply: (SiteReactionOption) -> Unit = { option ->
        val applied = viewModel.applyOption(option)
        if (applied != null) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    message = "Step ${applied.stepNumber} applied — tap any site on the product for Step ${applied.stepNumber + 1}",
                    duration = SnackbarDuration.Short
                )
            }
        }
    }

    val handleApplyRequest: (SiteReactionOption) -> Unit = { option ->
        if (option.selectivityStatus == SelectivityStatus.BLOCKED_UNFAVORABLE) {
            pendingBlockedOption = option
        } else {
            performApply(option)
        }
    }

    val handleSaveRouteToNotebook: () -> Unit = {
        viewModel.saveRouteToNotebook { saved ->
            scope.launch {
                if (saved) {
                    val res = snackbarHostState.showSnackbar(
                        message = "Route saved to Lab Notebook",
                        actionLabel = if (onOpenNotebook != null) "View" else null,
                        duration = SnackbarDuration.Short
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        onOpenNotebook?.invoke()
                    }
                } else {
                    snackbarHostState.showSnackbar("Apply at least one step before saving route")
                }
            }
        }
    }

    val handleShareRoute: () -> Unit = {
        val shareText = viewModel.buildRouteShareText()
        if (shareText != null) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                putExtra(Intent.EXTRA_TEXT, shareText)
                type = "text/plain"
            }
            context.startActivity(Intent.createChooser(intent, "Share Synthesis Route"))
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Apply at least one step before sharing route")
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
                        FilledTonalButton(
                            onClick = { showImportSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("synthesis_import_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = "Import from MolSketch",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Import",
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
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
                                contentDescription = "Science Info",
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
                                    text = { Text("Load Sample Molecule") },
                                    leadingIcon = { Icon(Icons.Outlined.Science, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showImportSheet = true
                                    },
                                    modifier = Modifier.testTag("synthesis_menu_load_sample")
                                )
                                DropdownMenuItem(
                                    text = { Text("Save Product to MolSketch") },
                                    leadingIcon = { Icon(Icons.Outlined.Save, contentDescription = null) },
                                    enabled = uiState.molecule != null,
                                    onClick = {
                                        showOverflowMenu = false
                                        showSaveDialog = true
                                    },
                                    modifier = Modifier.testTag("synthesis_menu_save_molsketch")
                                )
                                DropdownMenuItem(
                                    text = { Text("Edit in MolSketch") },
                                    leadingIcon = { Icon(Icons.Outlined.Draw, contentDescription = null) },
                                    enabled = uiState.molecule != null,
                                    onClick = {
                                        showOverflowMenu = false
                                        val mol = uiState.molecule ?: return@DropdownMenuItem
                                        MolSketchHandoffBridge.seedMolSketchEditor(mol)
                                        onOpenInMolSketch()
                                    },
                                    modifier = Modifier.testTag("synthesis_menu_open_molsketch")
                                )
                                DropdownMenuItem(
                                    text = { Text("Save Route to Lab Notebook") },
                                    leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, contentDescription = null) },
                                    enabled = uiState.steps.isNotEmpty(),
                                    onClick = {
                                        showOverflowMenu = false
                                        handleSaveRouteToNotebook()
                                    },
                                    modifier = Modifier.testTag("synthesis_menu_save_notebook")
                                )
                                DropdownMenuItem(
                                    text = { Text("Share Route") },
                                    leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                    enabled = uiState.steps.isNotEmpty(),
                                    onClick = {
                                        showOverflowMenu = false
                                        handleShareRoute()
                                    },
                                    modifier = Modifier.testTag("synthesis_menu_share_route")
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear Canvas") },
                                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                                    enabled = uiState.molecule != null,
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.clearCanvas()
                                    },
                                    modifier = Modifier.testTag("synthesis_menu_clear")
                                )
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
        if (molecule == null) {
            EmptySynthesisState(
                onOpenImport = { showImportSheet = true },
                onDrawInMolSketch = onDrawInMolSketch,
                onSelectSample = { viewModel.loadMolecule(it) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Loaded Molecule Title, Formula & Molar Mass Header Strip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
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
                                text = molecule.title.ifBlank { "Custom Structure" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${uiState.sites.count { !it.isChSite }} groups • ${uiState.sites.count { it.isChSite }} C–H sites • ${SynthesisMolarMassCalculator.formatMass(uiState.molarMass)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (uiState.formula.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = uiState.formula,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Compact Undo Step / Reset to Start toolbar strip (visible once >= 1 step applied)
                AnimatedVisibility(visible = uiState.steps.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Product after Step ${uiState.steps.size}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = viewModel::undoLastStep,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_synthesis_undo_step")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                                    contentDescription = "Undo last step",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Undo Step",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            TextButton(
                                onClick = viewModel::resetToStart,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_synthesis_reset_start")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.RestartAlt,
                                    contentDescription = "Reset to starting material",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Reset",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Adaptive Canvas + Pathway Pill + Site Options Layout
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
                            Column(
                                modifier = Modifier
                                    .weight(1.1f)
                                    .fillMaxHeight()
                                    .padding(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                InteractiveSynthesisCanvas(
                                    molecule = molecule,
                                    sites = uiState.sites,
                                    selectedSite = uiState.selectedSite,
                                    showHotspots = uiState.showHotspots,
                                    onToggleHotspots = viewModel::toggleHotspots,
                                    onSiteSelected = viewModel::selectSite,
                                    highlightedAtomIds = uiState.recentlyModifiedAtomIds,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                                if (uiState.steps.isNotEmpty()) {
                                    SynthesisRoutePill(
                                        stepCount = uiState.steps.size,
                                        formulaTransition = "${uiState.startingFormula} → ${uiState.formula}",
                                        onClick = { showPathwaySheet = true }
                                    )
                                }
                            }
                            SiteOptionsPanel(
                                selectedSite = uiState.selectedSite,
                                reactivityResult = uiState.reactivityResult,
                                activeCategory = uiState.activeOptionTab,
                                onCategorySelected = viewModel::selectOptionTab,
                                hasLinkedReagent = { id -> viewModel.findReagentById(id) != null },
                                onOpenReagentInfo = { id -> quickViewReagent = viewModel.findReagentById(id) },
                                onApplyOption = handleApplyRequest,
                                modifier = Modifier
                                    .weight(0.9f)
                                    .fillMaxHeight()
                            )
                        }
                    } else {
                        val canvasHeight = (maxHeight * 0.42f).coerceIn(220.dp, 340.dp)
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InteractiveSynthesisCanvas(
                                molecule = molecule,
                                sites = uiState.sites,
                                selectedSite = uiState.selectedSite,
                                showHotspots = uiState.showHotspots,
                                onToggleHotspots = viewModel::toggleHotspots,
                                onSiteSelected = viewModel::selectSite,
                                highlightedAtomIds = uiState.recentlyModifiedAtomIds,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(canvasHeight)
                            )

                            if (uiState.steps.isNotEmpty()) {
                                SynthesisRoutePill(
                                    stepCount = uiState.steps.size,
                                    formulaTransition = "${uiState.startingFormula} → ${uiState.formula}",
                                    onClick = { showPathwaySheet = true }
                                )
                            }

                            SiteOptionsPanel(
                                selectedSite = uiState.selectedSite,
                                reactivityResult = uiState.reactivityResult,
                                activeCategory = uiState.activeOptionTab,
                                onCategorySelected = viewModel::selectOptionTab,
                                hasLinkedReagent = { id -> viewModel.findReagentById(id) != null },
                                onOpenReagentInfo = { id -> quickViewReagent = viewModel.findReagentById(id) },
                                onApplyOption = handleApplyRequest,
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

    // Blocked / Unfavorable Reaction Override Confirmation Dialog
    pendingBlockedOption?.let { blocked ->
        AlertDialog(
            onDismissRequest = { pendingBlockedOption = null },
            title = {
                Text(
                    text = "Unfavorable / Blocked Step",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = formatChemicalText(blocked.title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = formatChemicalText(blocked.selectivityNote),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Do you still want to override and apply this hypothetical transformation to inspect the product?",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingBlockedOption = null
                        performApply(blocked)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("dialog_override_blocked_confirm")
                ) {
                    Text("Override & Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBlockedOption = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Synthesis Pathway Timeline Sheet
    if (showPathwaySheet && uiState.startingMolecule != null && uiState.molecule != null) {
        SynthesisPathwaySheet(
            startingMolecule = uiState.startingMolecule!!,
            startingFormula = uiState.startingFormula,
            startingMolarMass = uiState.startingMolarMass,
            finalMolecule = uiState.molecule!!,
            finalFormula = uiState.formula,
            finalMolarMass = uiState.molarMass,
            steps = uiState.steps,
            onDismiss = { showPathwaySheet = false },
            onTrimToStep = { targetStep -> viewModel.trimToStep(targetStep) },
            onSaveProductToMolSketch = {
                showPathwaySheet = false
                showSaveDialog = true
            },
            onEditInMolSketch = {
                val mol = uiState.molecule ?: return@SynthesisPathwaySheet
                MolSketchHandoffBridge.seedMolSketchEditor(mol)
                onOpenInMolSketch()
            },
            onSaveRouteToNotebook = {
                showPathwaySheet = false
                handleSaveRouteToNotebook()
            },
            onShareRoute = {
                showPathwaySheet = false
                handleShareRoute()
            }
        )
    }

    // Save Product to MolSketch Archive Title Dialog
    if (showSaveDialog && uiState.molecule != null) {
        SaveProductToMolSketchDialog(
            initialTitle = viewModel.suggestedArchiveTitle(),
            formula = uiState.formula,
            molarMass = uiState.molarMass,
            onDismiss = { showSaveDialog = false },
            onConfirmSave = { title ->
                showSaveDialog = false
                val ok = viewModel.saveProductToMolSketchArchive(context, title)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (ok) "Saved to MolSketch Archive" else "Could not save structure"
                    )
                }
            }
        )
    }

    if (showImportSheet) {
        MolSketchImportSheet(
            onDismiss = { showImportSheet = false },
            onSelectMolecule = { viewModel.loadMolecule(it) },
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
            onAddToNotebook = {
                scope.launch {
                    quickViewReagent = null
                    snackbarHostState.showSnackbar("Open Reagents tab to save entries to Lab Notebook")
                }
            }
        )
    }

    if (showAudioGuide) {
        AudioGuidePlaceholderSheet(
            toolName = "Synthesis Explorer",
            title = "Audio Guide — Synthesis Explorer",
            subtitle = "Interactive functional groups, EAS directing rules & chemoselectivity checks",
            onDismiss = { showAudioGuide = false }
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Site-Specific Synthesis & Chemoselectivity",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Reactive Site Detection" to
                    "Synthesis Explorer analyzes your 2D molecular graph to classify functional groups (phenols, alcohols, carbonyls, alkenes, aryl halides, nitro groups, amines, etc.) alongside clickable C–H sites (aromatic, benzylic, allylic, and α-acidic carbonyl positions).",
                "Electrophilic Aromatic Substitution (EAS)" to
                    "For 6-membered aromatic rings, substituents are evaluated pairwise across ortho, meta, and para positions. Strong activators (-OH, -OR, -NH₂) activate o/p carbons, whereas strong deactivators (-NO₂, -CN, -COR) direct meta and block Friedel–Crafts acylation/alkylation.",
                "Whole-Molecule Chemoselectivity" to
                    "Every reaction option is cross-checked against all other functional groups on your drawn structure. Green badges indicate compatible conditions, amber badges warn about competing groups (e.g., LiAlH₄ reducing an ester beside a ketone), and red badges flag blocked or disfavored pathways.",
                "Multi-Step Synthesis & Route History" to
                    "Tap Apply on any option to mutate the 2D molecular graph and immediately re-evaluate all reactive sites, directing effects, molecular formula, and molar mass for the next step. Save products back to MolSketch Archive or log complete step-by-step plans to your Lab Notebook."
            )
        )
    }
}

@Composable
private fun SynthesisRoutePill(
    stepCount: Int,
    formulaTransition: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("synthesis_route_pill")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Route,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Synthesis Route • $stepCount ${if (stepCount == 1) "Step" else "Steps"}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = formulaTransition,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    softWrap = false
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Open pathway timeline",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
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
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Hub,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Explore Site-Specific Synthesis",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Load a molecule to tap functional groups, aromatic ring positions, and C–H sites with live multi-step reactions and chemoselectivity checks.",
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
