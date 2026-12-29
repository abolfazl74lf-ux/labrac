package com.example.ui.calculators.percentyield

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.example.ui.calculators.labtape.SendToTapeBottomSheet
import com.example.ui.calculators.labtape.SmartLabTapeModeBanner
import com.example.ui.calculators.labtape.SmartLabTapeReturnBar
import com.example.ui.calculators.labtape.SmartLabTapeTopBarBadge
import com.example.ui.calculators.labtape.TapeImportResult
import com.example.ui.calculators.labtape.TapeOutputOption
import com.example.ui.calculators.labtape.formatTapePreviewValue
import com.example.ui.calculators.labtape.formatTapeUnitSuffix
import com.example.ui.calculators.labtape.returnTapeImportResult
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import kotlinx.coroutines.launch

enum class PercentYieldTab(val title: String, val icon: ImageVector, val description: String) {
    ALL("All", Icons.Default.AllInclusive, "Full Stoichiometry & Yield Workflow"),
    LIMITING("Limiting Reactant", Icons.Default.Scale, "Reactant Quantities & Limiting Reagent"),
    THEORETICAL("Theoretical Yield", Icons.Default.Calculate, "Product Formation & Theoretical Maximum"),
    PERCENT("Percent Yield", Icons.Default.Percent, "Actual Yield & % Recovery Analysis")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PercentYieldCalculatorScreen(
    viewModel: PercentYieldViewModel,
    onBack: () -> Unit,
    initialTab: String? = null,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null
) {
    val reactants by viewModel.reactants.collectAsStateWithLifecycle()
    val product by viewModel.product.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val defaultTab = when (initialTab?.lowercase()) {
        "limiting", "limiting_reactant" -> PercentYieldTab.LIMITING
        "theoretical", "yield" -> PercentYieldTab.THEORETICAL
        "percent", "percent_yield" -> PercentYieldTab.PERCENT
        else -> PercentYieldTab.ALL
    }
    var selectedTab by remember(initialTab) { mutableStateOf(defaultTab) }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showAudioGuide by remember { mutableStateOf(false) }
    var showScienceInfo by remember { mutableStateOf(false) }
    var showPresetDialog by remember { mutableStateOf(false) }
    var showWorkingsSheet by remember { mutableStateOf(false) }
    var showGreenChemistryDetails by remember { mutableStateOf(true) }
    var showTapePickerSheet by remember { mutableStateOf(false) }
    var pendingTapeTransfer by remember { mutableStateOf<TapeImportResult?>(null) }

    val sendPickerOptions = remember(result) {
        if (!result.isValid) emptyList()
        else buildList {
            if (result.percentYield.isFinite() && result.percentYield > 0.0) {
                add(TapeOutputOption("Percent Yield", "(Actual / Theoretical) × 100", result.percentYield, "%"))
            }
            if (result.theoreticalYieldGrams.isFinite() && result.theoreticalYieldGrams > 0.0) {
                add(TapeOutputOption("Theoretical Yield", "Theoretical yield mass", result.theoreticalYieldGrams, "g"))
            }
            if (result.theoreticalYieldMmol.isFinite() && result.theoreticalYieldMmol > 0.0) {
                add(TapeOutputOption("Theoretical Moles", "Theoretical yield moles", result.theoreticalYieldMmol, "mmol"))
            }
            if (result.actualYieldMmol.isFinite() && result.actualYieldMmol > 0.0) {
                add(TapeOutputOption("Actual Moles", "Actual isolated moles", result.actualYieldMmol, "mmol"))
            }
            if (result.atomEconomyPercent.isFinite() && result.atomEconomyPercent > 0.0) {
                add(TapeOutputOption("Atom Economy", "Atom Economy %", result.atomEconomyPercent, "%"))
            }
            if (result.eFactor.isFinite() && result.eFactor >= 0.0) {
                add(TapeOutputOption("E-Factor", "kg waste / kg product", result.eFactor, "none"))
            }
        }
    }

    val tapeOptions = remember(result, selectedTab) {
        if (!result.isValid) emptyList()
        else buildList {
            when (selectedTab) {
                PercentYieldTab.LIMITING -> {
                    if (result.limitingStoichMmol > 0.0) {
                        add(TapeOutputOption("Limiting (${result.limitingReactantName.ifBlank { "Reagent" }.take(12)})", "Limiting reactant stoich mmol", result.limitingStoichMmol, "mmol"))
                    }
                    if (result.theoreticalYieldMmol > 0.0) {
                        add(TapeOutputOption("Theo Yield", "Theoretical yield mmol", result.theoreticalYieldMmol, "mmol"))
                    }
                    if (result.theoreticalYieldGrams > 0.0) {
                        add(TapeOutputOption("Theo Mass", "Theoretical yield mass", result.theoreticalYieldGrams, "g"))
                    }
                }
                PercentYieldTab.THEORETICAL -> {
                    if (result.theoreticalYieldGrams > 0.0) {
                        add(TapeOutputOption("Theo Yield", "Theoretical yield mass", result.theoreticalYieldGrams, "g"))
                    }
                    if (result.theoreticalYieldMmol > 0.0) {
                        add(TapeOutputOption("Theo Moles", "Theoretical yield mmol", result.theoreticalYieldMmol, "mmol"))
                    }
                }
                else -> {
                    if (result.percentYield > 0.0) {
                        add(TapeOutputOption("% Yield", "(Actual / Theoretical) * 100", result.percentYield, "%"))
                    }
                    if (result.theoreticalYieldGrams > 0.0) {
                        add(TapeOutputOption("Theo Yield", "Theoretical yield mass", result.theoreticalYieldGrams, "g"))
                    }
                    if (result.theoreticalYieldMmol > 0.0) {
                        add(TapeOutputOption("Theo Moles", "Theoretical yield mmol", result.theoreticalYieldMmol, "mmol"))
                    }
                    if (result.atomEconomyPercent > 0.0) {
                        add(TapeOutputOption("Atom Econ", "Atom Economy %", result.atomEconomyPercent, "%"))
                    }
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Percent Yield",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (importMode) {
                                SmartLabTapeTopBarBadge()
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("btn_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { showAudioGuide = true },
                                modifier = Modifier.testTag("btn_audio_guide")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.HelpOutline,
                                    contentDescription = "Audio Guide"
                                )
                            }
                            IconButton(
                                onClick = { showScienceInfo = true },
                                modifier = Modifier.testTag("btn_science_info")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = "Science Behind Percent Yield"
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    modifier = Modifier.testTag("btn_more_options")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "More options"
                                    )
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Load Sample") },
                                        leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            showPresetDialog = true
                                        },
                                        modifier = Modifier.testTag("menu_load_sample")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Reset Values") },
                                        leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            viewModel.reset()
                                        },
                                        modifier = Modifier.testTag("menu_reset_values")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share Report") },
                                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            val sendIntent = Intent().apply {
                                                action = Intent.ACTION_SEND
                                                putExtra(Intent.EXTRA_TEXT, viewModel.generateShareSummary())
                                                type = "text/plain"
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Export Report"))
                                        },
                                        modifier = Modifier.testTag("menu_share_report")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Formula Reference") },
                                        leadingIcon = { Icon(Icons.Outlined.MenuBook, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            if (result.isValid) {
                                                showWorkingsSheet = true
                                            } else {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Enter valid reactant and product values to view formulas.")
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("menu_formula_reference")
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )

                // Sub-tabs row for Limiting Reactant, Theoretical Yield, and Percent Yield
                ScrollableTabRow(
                    selectedTabIndex = selectedTab.ordinal,
                    edgePadding = 12.dp,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("yield_sub_tabs")
                ) {
                    PercentYieldTab.entries.forEach { tab ->
                        Tab(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            text = {
                                Text(
                                    text = tab.title,
                                    fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                if (importMode) {
                    SmartLabTapeModeBanner(
                        hint = "Pick % Yield, Theoretical Yield, or Limiting Reagent amount below to return to Smart Lab Tape.",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        },
        bottomBar = {
            if (importMode || onSendToTape != null) {
                SmartLabTapeReturnBar(
                    options = tapeOptions,
                    selectionKey = selectedTab,
                    onReturn = { opt ->
                        returnTapeImportResult(navController, onSendToTape, opt.toImportResult())
                    },
                    emptyHint = "Enter valid reactant and product data"
                )
            }
        }
    ) { padding ->
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (selectedTab) {
                PercentYieldTab.ALL -> {
                    // Full Workflow View
                    ReactionHeaderBar(
                        reactantsCount = reactants.size,
                        onAddReactant = { viewModel.addReactant() },
                        onShowWorkings = { showWorkingsSheet = true },
                        isResultValid = result.isValid
                    )

                    // SECTION 1: REACTANTS
                    Text(
                        text = "1. REACTION REACTANTS",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.sp
                    )

                    reactants.forEachIndexed { index, reactant ->
                        val analysis = result.excessAnalysis.find { it.reactantId == reactant.id }
                        ReactantCard(
                            index = index,
                            reactant = reactant,
                            totalReactants = reactants.size,
                            analysis = analysis,
                            onUpdate = { transform -> viewModel.updateReactant(reactant.id, transform) },
                            onRemove = { viewModel.removeReactant(reactant.id) },
                            viewModel = viewModel
                        )
                    }

                    // Add Reactant Button
                    OutlinedButton(
                        onClick = { viewModel.addReactant() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_add_reactant"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Another Reactant")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // SECTION 2: TARGET PRODUCT
                    Text(
                        text = "2. TARGET PRODUCT & ACTUAL YIELD",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.sp
                    )

                    ProductCard(
                        product = product,
                        onUpdate = { transform -> viewModel.updateProduct(transform) },
                        theoreticalGrams = if (result.isValid) result.theoreticalYieldGrams else null,
                        theoreticalMmol = if (result.isValid) result.theoreticalYieldMmol else null
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // SECTION 3: RESULTS & ANALYTICS
                    Text(
                        text = "3. LIVE COMPUTATION & ANALYTICS",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 1.sp
                    )

                    if (result.isValid) {
                        PercentYieldHeroCard(
                            result = result,
                            onSendToTapeClick = if (sendPickerOptions.isNotEmpty()) { { showTapePickerSheet = true } } else null
                        )
                        TheoreticalBreakdownCard(result = result)
                        if (result.excessAnalysis.isNotEmpty()) {
                            ExcessReagentsCard(excessList = result.excessAnalysis)
                        }
                        GreenChemistryCard(
                            result = result,
                            expanded = showGreenChemistryDetails,
                            onToggleExpand = { showGreenChemistryDetails = !showGreenChemistryDetails }
                        )
                        FilledTonalButton(
                            onClick = { showWorkingsSheet = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_view_workings"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("View Step-by-Step Calculation")
                        }
                    } else {
                        ReactionIncompleteCard(message = result.errorMessage)
                    }
                }
                PercentYieldTab.LIMITING -> {
                    // Sub-tab 1: Reactant quantities & Stoichiometric ratios (to find Limiting Reactant)
                    ReactionStepGuideCard(
                        step = "STEP 1: STOICHIOMETRY",
                        title = "Reactant Quantities & Limiting Reactant",
                        subtitle = "Enter reactant quantities and stoichiometric coefficients (ν). The calculator computes molar ratios (n / ν) to identify the limiting reagent and determine unreacted excess.",
                        icon = Icons.Default.Scale,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        iconTint = MaterialTheme.colorScheme.primary
                    )

                    ReactionHeaderBar(
                        reactantsCount = reactants.size,
                        onAddReactant = { viewModel.addReactant() },
                        onShowWorkings = { showWorkingsSheet = true },
                        isResultValid = result.isValid
                    )

                    reactants.forEachIndexed { index, reactant ->
                        val analysis = result.excessAnalysis.find { it.reactantId == reactant.id }
                        ReactantCard(
                            index = index,
                            reactant = reactant,
                            totalReactants = reactants.size,
                            analysis = analysis,
                            onUpdate = { transform -> viewModel.updateReactant(reactant.id, transform) },
                            onRemove = { viewModel.removeReactant(reactant.id) },
                            viewModel = viewModel
                        )
                    }

                    OutlinedButton(
                        onClick = { viewModel.addReactant() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_add_reactant"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Another Reactant")
                    }

                    if (result.limitingReactantName.isNotBlank()) {
                        // Limiting reactant callout card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Limiting Reactant Identified", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = result.limitingReactantName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Limiting molar basis: ${String.format("%.3f", result.limitingStoichMmol)} mmol. This reactant will be completely consumed first and sets the theoretical ceiling.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (result.excessAnalysis.isNotEmpty()) {
                            ExcessReagentsCard(excessList = result.excessAnalysis)
                        }

                        Button(
                            onClick = { selectedTab = PercentYieldTab.THEORETICAL },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_proceed_to_theoretical"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Proceed to Theoretical Yield")
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    } else {
                        ReactionIncompleteCard(message = result.errorMessage ?: "Specify molecular weight and quantities for all reactants to compute stoichiometric ratios.")
                    }
                }
                PercentYieldTab.THEORETICAL -> {
                    // Sub-tab 2: Theoretical Yield calculation
                    ReactionStepGuideCard(
                        step = "STEP 2: THEORETICAL CEILING",
                        title = "Theoretical Yield Calculation",
                        subtitle = "Multiplies limiting reactant mmol by the stoichiometric product factor (νₚ / νₗ) and molar mass to determine the 100% maximum expected yield.",
                        icon = Icons.Default.Calculate,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        iconTint = MaterialTheme.colorScheme.secondary
                    )

                    ProductCard(
                        product = product,
                        onUpdate = { transform -> viewModel.updateProduct(transform) },
                        theoreticalGrams = if (result.isValid) result.theoreticalYieldGrams else null,
                        theoreticalMmol = if (result.isValid) result.theoreticalYieldMmol else null
                    )

                    if (result.theoreticalYieldGrams > 0.0) {
                        TheoreticalBreakdownCard(
                            result = result,
                            onSendToTapeClick = if (sendPickerOptions.isNotEmpty()) { { showTapePickerSheet = true } } else null
                        )

                        FilledTonalButton(
                            onClick = { showWorkingsSheet = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_view_workings"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("View Step-by-Step Stoichiometric Proof")
                        }

                        Button(
                            onClick = { selectedTab = PercentYieldTab.PERCENT },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_proceed_to_percent"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Proceed to Percent Yield")
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    } else {
                        ReactionIncompleteCard(message = result.errorMessage ?: "Ensure reactants and product stoichiometric coefficient + molecular weight are filled to compute theoretical yield.")
                    }
                }
                PercentYieldTab.PERCENT -> {
                    // Sub-tab 3: Actual Yield input -> Final Percent Yield (% Yield = [Actual / Theoretical] * 100)
                    ReactionStepGuideCard(
                        step = "STEP 3: RECOVERY & EFFICIENCY",
                        title = "Actual Yield & % Recovery",
                        subtitle = "Enter your isolated actual yield to calculate synthetic efficiency: % Yield = (Actual Yield / Theoretical Yield) × 100.",
                        icon = Icons.Default.Percent,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                        iconTint = MaterialTheme.colorScheme.tertiary
                    )

                    ProductCard(
                        product = product,
                        onUpdate = { transform -> viewModel.updateProduct(transform) },
                        theoreticalGrams = if (result.isValid) result.theoreticalYieldGrams else null,
                        theoreticalMmol = if (result.isValid) result.theoreticalYieldMmol else null
                    )

                    if (result.isValid) {
                        PercentYieldHeroCard(
                            result = result,
                            onSendToTapeClick = if (sendPickerOptions.isNotEmpty()) { { showTapePickerSheet = true } } else null
                        )
                        GreenChemistryCard(
                            result = result,
                            expanded = showGreenChemistryDetails,
                            onToggleExpand = { showGreenChemistryDetails = !showGreenChemistryDetails }
                        )
                        FilledTonalButton(
                            onClick = { showWorkingsSheet = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_view_workings"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("View Complete Step-by-Step Breakdown")
                        }
                    } else {
                        ReactionIncompleteCard(message = result.errorMessage ?: "Enter reactant quantities, product molecular weight, and isolated actual yield to compute % yield.")
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Reaction Presets Dialog
    if (showPresetDialog) {
        AlertDialog(
            onDismissRequest = { showPresetDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Laboratory Reaction Presets", style = MaterialTheme.typography.titleMedium)
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Select a verified synthesis protocol to prefill stoichiometry, molar masses, and quantities:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ReactionPresetsData.presets.forEach { preset ->
                        ElevatedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.loadPreset(preset)
                                    showPresetDialog = false
                                },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(preset.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    preset.equation,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(preset.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresetDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Step-by-Step Workings Bottom Sheet
    if (showWorkingsSheet && result.isValid) {
        ModalBottomSheet(
            onDismissRequest = { showWorkingsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            CalculationWorkingsContent(
                result = result,
                reactants = reactants,
                product = product,
                onDismiss = { showWorkingsSheet = false }
            )
        }
    }

    // Send to Smart Lab Tape Metric Picker Sheet
    if (showTapePickerSheet && sendPickerOptions.isNotEmpty()) {
        ModalBottomSheet(
            onDismissRequest = { showTapePickerSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Send to Smart Lab Tape",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Choose a calculated value to transfer:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                sendPickerOptions.forEach { option ->
                    val valText = formatTapePreviewValue(option.value)
                    val unitSuffix = formatTapeUnitSuffix(option.unit)
                    Surface(
                        onClick = {
                            showTapePickerSheet = false
                            val payload = option.toImportResult()
                            if (importMode) {
                                returnTapeImportResult(navController, onSendToTape, payload)
                            } else {
                                pendingTapeTransfer = payload
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = option.expression,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "$valText$unitSuffix",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    pendingTapeTransfer?.let { transfer ->
        SendToTapeBottomSheet(
            result = transfer,
            navController = navController,
            onDismiss = { pendingTapeTransfer = null },
            onSent = {
                scope.launch {
                    snackbarHostState.showSnackbar("Sent to Smart Lab Tape")
                }
            }
        )
    }

    if (showAudioGuide) {
        AudioGuidePlaceholderSheet(
            toolName = "Percent Yield",
            title = "Audio Guide — Percent Yield",
            subtitle = "Limiting reagent, theoretical yield & green metrics walkthrough",
            onDismiss = { showAudioGuide = false }
        )
    }

    if (showScienceInfo) {
        ToolScienceSheet(
            title = "Science Behind Stoichiometry & Percent Yield",
            sections = listOf(
                "Limiting Reagent" to
                    "Each reactant's molar amount is divided by its stoichiometric coefficient (n / ν). The smallest equivalence sets the maximum reaction extent and is fully consumed first.",
                "Theoretical Ceiling" to
                    "Theoretical yield represents 100% conversion of the limiting reagent: n_theo = Sₘᵢₙ × νₚ and m_theo = n_theo × Mwₚ.",
                "Percent Yield" to
                    "% Yield = (m_actual / m_theo) × 100%. Values below 100% reflect incomplete conversion, side reactions, or purification losses; values above 100% indicate retained solvent, moisture, or impurities.",
                "Atom Economy (AE)" to
                    "AE = [(νₚ × Mwₚ) / Σ(νᵢ × Mwᵢ)] × 100%. Measures the fraction of reactant atoms incorporated into the desired product by balanced stoichiometry.",
                "Reaction Mass Efficiency (RME)" to
                    "RME = [m_actual / Σ m_reactants] × 100%. Combines chemical yield, atom economy, and excess reagent use into one mass-efficiency metric.",
                "Environmental E-Factor" to
                    "E-Factor = (m_reactants − m_actual) / m_actual (kg waste per kg isolated product). Lower E-Factors correspond to cleaner, less wasteful processes."
            ),
            onDismiss = { showScienceInfo = false }
        )
    }
}

@Composable
private fun ReactionStepGuideCard(
    step: String,
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    iconTint: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = iconTint.copy(alpha = 0.15f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = step,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = iconTint,
                    letterSpacing = 1.sp
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun ReactionIncompleteCard(message: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message ?: "Enter molecular weights, quantities, and actual isolated yield to view real-time stoichiometry and percent yield.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReactionHeaderBar(
    reactantsCount: Int,
    onAddReactant: () -> Unit,
    onShowWorkings: () -> Unit,
    isResultValid: Boolean
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Stoichiometric Reactor",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "$reactantsCount Reactant${if (reactantsCount > 1) "s" else ""} • 1 Product",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            if (isResultValid) {
                TextButton(onClick = onShowWorkings) {
                    Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Formula")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReactantCard(
    index: Int,
    reactant: ReactantItemState,
    totalReactants: Int,
    analysis: ExcessReagentAnalysis?,
    onUpdate: ((ReactantItemState) -> ReactantItemState) -> Unit,
    onRemove: () -> Unit,
    viewModel: PercentYieldViewModel
) {
    val isLimiting = analysis?.isLimiting == true
    val calculatedMmol = viewModel.calculateMmol(reactant)
    val calculatedGrams = viewModel.calculateMassGrams(reactant)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reactant_card_$index"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isLimiting) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            }
        ),
        border = if (isLimiting) {
            androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header with Name & Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                ('A' + index).toString(),
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedTextField(
                        value = reactant.name,
                        onValueChange = { newName -> onUpdate { it.copy(name = newName) } },
                        placeholder = { Text("Reactant ${'A' + index}") },
                        textStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reactant_name_$index"),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = Color.Transparent,
                            focusedBorderColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }

                // Dynamic Reagent Badge
                if (analysis != null) {
                    if (isLimiting) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("badge_limiting_$index")
                        ) {
                            Text(
                                "LIMITING REAGENT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.testTag("badge_excess_$index")
                        ) {
                            Text(
                                "EXCESS (+${String.format("%.0f", analysis.percentExcess)}%)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Delete Button
                if (totalReactants > 1) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("btn_remove_reactant_$index")
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Remove Reactant",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Input 1: Stoich Coeff & Input 2: Molar Mass
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = reactant.stoichCoeff,
                    onValueChange = { onUpdate { r -> r.copy(stoichCoeff = it) } },
                    label = { Text("Coeff (ν)") },
                    placeholder = { Text("1") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reactant_coeff_$index"),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = reactant.molarMass,
                    onValueChange = { onUpdate { r -> r.copy(molarMass = it) } },
                    label = { Text("Molar Mass (Mw)") },
                    placeholder = { Text("g/mol") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("reactant_mw_$index"),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    trailingIcon = { Text("g/mol", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 8.dp)) }
                )
            }

            // Input 3: Quantity Input Type Selector Tabs
            PrimaryTabRow(
                selectedTabIndex = reactant.quantityType.ordinal,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                ReactantQuantityType.values().forEach { qType ->
                    Tab(
                        selected = reactant.quantityType == qType,
                        onClick = { onUpdate { it.copy(quantityType = qType) } },
                        text = {
                            Text(
                                qType.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (reactant.quantityType == qType) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier.testTag("tab_${qType.name}_$index")
                    )
                }
            }

            // Sub-Inputs depending on tab
            when (reactant.quantityType) {
                ReactantQuantityType.MASS -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = reactant.massValue,
                            onValueChange = { onUpdate { r -> r.copy(massValue = it) } },
                            label = { Text("Weighed Mass") },
                            placeholder = { Text("e.g. 2.50") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1.5f)
                                .testTag("reactant_mass_input_$index"),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )

                        // Mass Unit Selector
                        var unitExpanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(
                            expanded = unitExpanded,
                            onExpandedChange = { unitExpanded = !unitExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = reactant.massUnit.label,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Unit") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitExpanded) },
                                modifier = Modifier.menuAnchor(),
                                shape = RoundedCornerShape(10.dp)
                            )
                            ExposedDropdownMenu(
                                expanded = unitExpanded,
                                onDismissRequest = { unitExpanded = false }
                            ) {
                                MassUnit.values().forEach { unit ->
                                    DropdownMenuItem(
                                        text = { Text(unit.label) },
                                        onClick = {
                                            onUpdate { r -> r.copy(massUnit = unit) }
                                            unitExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                ReactantQuantityType.VOLUME -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = reactant.volumeValue,
                                onValueChange = { onUpdate { r -> r.copy(volumeValue = it) } },
                                label = { Text("Volume (mL)") },
                                placeholder = { Text("e.g. 5.0") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reactant_vol_input_$index"),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp)
                            )

                            OutlinedTextField(
                                value = reactant.densityValue,
                                onValueChange = { onUpdate { r -> r.copy(densityValue = it) } },
                                label = { Text("Density (ρ)") },
                                placeholder = { Text("1.00") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reactant_density_input_$index"),
                                trailingIcon = { Text("g/mL", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 6.dp)) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp)
                            )
                        }

                        OutlinedTextField(
                            value = reactant.purityValue,
                            onValueChange = { onUpdate { r -> r.copy(purityValue = it) } },
                            label = { Text("Purity / Assay % (Optional)") },
                            placeholder = { Text("100.0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reactant_purity_input_$index"),
                            trailingIcon = { Text("%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 8.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
                ReactantQuantityType.MOLES -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = reactant.molesValue,
                            onValueChange = { onUpdate { r -> r.copy(molesValue = it) } },
                            label = { Text("Moles Quantity") },
                            placeholder = { Text("e.g. 15.0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1.5f)
                                .testTag("reactant_moles_input_$index"),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )

                        var molesExpanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(
                            expanded = molesExpanded,
                            onExpandedChange = { molesExpanded = !molesExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = reactant.molesUnit.label,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Unit") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = molesExpanded) },
                                modifier = Modifier.menuAnchor(),
                                shape = RoundedCornerShape(10.dp)
                            )
                            ExposedDropdownMenu(
                                expanded = molesExpanded,
                                onDismissRequest = { molesExpanded = false }
                            ) {
                                MolesUnit.values().forEach { unit ->
                                    DropdownMenuItem(
                                        text = { Text(unit.label) },
                                        onClick = {
                                            onUpdate { r -> r.copy(molesUnit = unit) }
                                            molesExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Card Footer with Live Calculated Molar Amount
            if (calculatedMmol != null && calculatedGrams != null) {
                val coeff = reactant.stoichCoeff.toDoubleOrNull() ?: 1.0
                val eqMmol = if (coeff > 0) calculatedMmol / coeff else calculatedMmol

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Amount: ${String.format("%.2f", calculatedMmol)} mmol (${String.format("%.3f", calculatedGrams)} g)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Eq: ${String.format("%.2f", eqMmol)} mmol/coeff",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductCard(
    product: ProductItemState,
    onUpdate: ((ProductItemState) -> ProductItemState) -> Unit,
    theoreticalGrams: Double?,
    theoreticalMmol: Double?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("product_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    Icons.Default.Science,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedTextField(
                    value = product.name,
                    onValueChange = { newName -> onUpdate { it.copy(name = newName) } },
                    placeholder = { Text("Target Product Name") },
                    textStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_name_input"),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = MaterialTheme.colorScheme.secondary
                    )
                )
            }

            // Input 1: Stoich Coeff & Input 2: Molecular Weight
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = product.stoichCoeff,
                    onValueChange = { onUpdate { p -> p.copy(stoichCoeff = it) } },
                    label = { Text("Coeff (νₚ)") },
                    placeholder = { Text("1") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("product_coeff_input"),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = product.molarMass,
                    onValueChange = { onUpdate { p -> p.copy(molarMass = it) } },
                    label = { Text("Product Mw") },
                    placeholder = { Text("g/mol") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("product_mw_input"),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    trailingIcon = { Text("g/mol", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 8.dp)) }
                )
            }

            // Input 3: Actual Isolated Yield
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = product.actualYieldValue,
                    onValueChange = { onUpdate { p -> p.copy(actualYieldValue = it) } },
                    label = { Text("Actual Isolated Yield") },
                    placeholder = { Text("e.g. 2.25") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1.5f)
                        .testTag("product_actual_yield_input"),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )

                var unitExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = unitExpanded,
                    onExpandedChange = { unitExpanded = !unitExpanded },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = product.actualYieldUnit.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Unit") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitExpanded) },
                        modifier = Modifier.menuAnchor(),
                        shape = RoundedCornerShape(10.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = unitExpanded,
                        onDismissRequest = { unitExpanded = false }
                    ) {
                        ActualYieldUnit.values().forEach { unit ->
                            DropdownMenuItem(
                                text = { Text(unit.label) },
                                onClick = {
                                    onUpdate { p -> p.copy(actualYieldUnit = unit) }
                                    unitExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Quick theoretical reference
            if (theoreticalGrams != null && theoreticalMmol != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Theoretical Ceiling (100%):",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${String.format("%.3f", theoreticalGrams)} g (${String.format("%.2f", theoreticalMmol)} mmol)",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PercentYieldHeroCard(
    result: ReactionYieldResult,
    onSendToTapeClick: (() -> Unit)? = null
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val (statusColor, statusBg, statusIcon, statusLabel) = when (result.yieldStatus) {
        YieldStatus.OPTIMAL -> Quad(
            if (isDark) Color(0xFF81C784) else Color(0xFF2E7D32),
            if (isDark) Color(0xFF1B3A22) else Color(0xFFE8F5E9),
            Icons.Default.CheckCircle,
            "OPTIMAL YIELD (75% – 100%)"
        )
        YieldStatus.ACCEPTABLE -> Quad(
            if (isDark) Color(0xFFFFB74D) else Color(0xFFE65100),
            if (isDark) Color(0xFF3A2A14) else Color(0xFFFFF3E0),
            Icons.Default.Info,
            "MODERATE YIELD (40% – 75%)"
        )
        YieldStatus.LOW -> Quad(
            if (isDark) Color(0xFF64B5F6) else Color(0xFF1565C0),
            if (isDark) Color(0xFF162C42) else Color(0xFFE3F2FD),
            Icons.Default.Warning,
            "LOW YIELD (< 40%)"
        )
        YieldStatus.EXCEEDS_100 -> Quad(
            if (isDark) Color(0xFFEF9A9A) else Color(0xFFC62828),
            if (isDark) Color(0xFF3F1D1D) else Color(0xFFFFEBEE),
            Icons.Default.Error,
            "WARNING: EXCEEDS 100%"
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hero_result_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = statusBg),
        border = BorderStroke(1.5.dp, statusColor)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = statusColor.copy(alpha = 0.16f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor
                    )
                }
            }

            // Big Prominent KPI (Proportional M3 with tabular numerals)
            Text(
                text = "${String.format("%.2f", result.percentYield)} %",
                style = MaterialTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = statusColor,
                modifier = Modifier.testTag("percent_yield_kpi")
            )

            Text(
                text = "PERCENT YIELD",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
                color = statusColor
            )

            HorizontalDivider(color = statusColor.copy(alpha = 0.25f), thickness = 1.dp)

            Text(
                text = result.diagnosticTip,
                style = MaterialTheme.typography.bodySmall,
                color = statusColor,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Medium
            )

            if (onSendToTapeClick != null) {
                Spacer(modifier = Modifier.height(2.dp))
                FilledTonalButton(
                    onClick = onSendToTapeClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = statusColor.copy(alpha = if (isDark) 0.24f else 0.14f),
                        contentColor = statusColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_hero_send_to_tape")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send to Smart Lab Tape", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun TheoreticalBreakdownCard(
    result: ReactionYieldResult,
    onSendToTapeClick: (() -> Unit)? = null
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("theoretical_breakdown_card"),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Balance,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Theoretical & Stoichiometric Baseline",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Limiting reagent highlight banner
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Limiting Reagent",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            result.limitingReactantName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            "${String.format("%.3f", result.limitingStoichMmol)} mmol eq",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Grid of 2x2 stats
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Theoretical Mass",
                    value = "${String.format("%.3f", result.theoreticalYieldGrams)} g",
                    subValue = "${String.format("%.1f", result.theoreticalYieldGrams * 1000.0)} mg",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Theoretical Moles",
                    value = "${String.format("%.2f", result.theoreticalYieldMmol)} mmol",
                    subValue = "${String.format("%.5f", result.theoreticalYieldMmol / 1000.0)} mol",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Actual Isolated",
                    value = "${String.format("%.3f", result.actualYieldGrams)} g",
                    subValue = "${String.format("%.1f", result.actualYieldGrams * 1000.0)} mg",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Actual Moles (n Actual)",
                    value = "${String.format("%.2f", result.actualYieldMmol)} mmol",
                    subValue = "${String.format("%.5f", result.actualYieldMmol / 1000.0)} mol",
                    modifier = Modifier.weight(1f)
                )
            }

            if (onSendToTapeClick != null) {
                FilledTonalButton(
                    onClick = onSendToTapeClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_theo_send_to_tape")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send to Smart Lab Tape", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ExcessReagentsCard(excessList: List<ExcessReagentAnalysis>) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("excess_reagents_card"),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.HourglassBottom,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Reagent Consumption & Excess",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
            val emeraldText = if (isDark) Color(0xFF81C784) else Color(0xFF2E7D32)
            excessList.forEach { analysis ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                analysis.reactantName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (analysis.isLimiting) {
                                Text(
                                    "100% Consumed",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = emeraldText
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                ) {
                                    Text(
                                        "+${String.format("%.1f", analysis.percentExcess)}% Excess",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Consumed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${String.format("%.2f", analysis.consumedMmol)} mmol (${String.format("%.3f", analysis.consumedGrams)} g)",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Unreacted Remaining", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    if (analysis.isLimiting) "0.000 g" else "${String.format("%.2f", analysis.remainingMmol)} mmol (${String.format("%.3f", analysis.remainingGrams)} g)",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = if (analysis.isLimiting) emeraldText else MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GreenChemistryCard(
    result: ReactionYieldResult,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val ecoGreen = if (isDark) Color(0xFF81C784) else Color(0xFF2E7D32)

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("green_chemistry_card"),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onToggleExpand() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Eco,
                        contentDescription = null,
                        tint = ecoGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Green Chemistry & Mass Efficiency",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            label = "Atom Economy (AE)",
                            value = "${String.format("%.1f", result.atomEconomyPercent)} %",
                            subValue = "Stoichiometric efficiency",
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Reaction Mass Eff. (RME)",
                            value = "${String.format("%.1f", result.reactionMassEfficiencyPercent)} %",
                            subValue = "Product / Reactants mass",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("E-Factor (Waste Ratio)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${String.format("%.2f", result.eFactor)} kg waste / kg product",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Total Reactants Mass", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${String.format("%.3f", result.totalReactantMassGrams)} g",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    subValue: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CalculationWorkingsContent(
    result: ReactionYieldResult,
    reactants: List<ReactantItemState>,
    product: ProductItemState,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Step-by-Step Stoichiometric Workings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close")
            }
        }

        HorizontalDivider()

        // Step 1: Calculate moles of each reactant
        Text("1. Reactant Molar Balance (mmol):", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        reactants.forEachIndexed { i, r ->
            val ex = result.excessAnalysis.find { it.reactantId == r.id }
            val coeff = r.stoichCoeff.toDoubleOrNull() ?: 1.0
            val initMmol = ex?.initialMmol ?: 0.0
            val eqMmol = if (coeff > 0) initMmol / coeff else initMmol
            Text(
                text = "• ${r.name}: n = ${String.format("%.3f", initMmol)} mmol (Stoichiometric Eq = ${String.format("%.3f", initMmol)} / $coeff = ${String.format("%.3f", eqMmol)} mmol/ν)",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Step 2: Identify Limiting Reagent
        Text("2. Limiting Reagent Determination:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            text = "Smallest stoichiometric equivalence Sₘᵢₙ = ${String.format("%.3f", result.limitingStoichMmol)} mmol.\nTherefore, '${result.limitingReactantName}' is the Limiting Reagent.",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium
        )

        // Step 3: Theoretical Yield
        Text("3. Theoretical Product Yield:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            text = "n (Theo) = Sₘᵢₙ × νₚ = ${String.format("%.3f", result.limitingStoichMmol)} × ${product.stoichCoeff} = ${String.format("%.3f", result.theoreticalYieldMmol)} mmol\n" +
                    "m (Theo) = (n (Theo) × Mwₚ) / 1000 = (${String.format("%.3f", result.theoreticalYieldMmol)} × ${product.molarMass}) / 1000 = ${String.format("%.4f", result.theoreticalYieldGrams)} g",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface
        )

        // Step 4: Percent Yield Formula
        Text("4. Percent Yield (%):", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            text = "% Yield = (m (Actual) / m (Theo)) × 100%\n" +
                    "= (${String.format("%.4f", result.actualYieldGrams)} g / ${String.format("%.4f", result.theoreticalYieldGrams)} g) × 100%\n" +
                    "= ${String.format("%.2f", result.percentYield)} %",
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.primary
        )

        // Step 5: Green Chemistry Formulas
        Text("5. Green Chemistry Metric Formulas:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            text = "• Atom Economy (AE) = [ (νₚ × Mwₚ) / Σ (νᵢ × Mwᵢ) ] × 100% = ${String.format("%.1f", result.atomEconomyPercent)}%\n" +
                    "• Reaction Mass Efficiency (RME) = [ m (Actual) / Σ m (Reactants) ] × 100% = ${String.format("%.1f", result.reactionMassEfficiencyPercent)}%\n" +
                    "• E-Factor = (m (Reactants) − m (Actual)) / m (Actual) = ${String.format("%.2f", result.eFactor)}",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(16.dp))
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
