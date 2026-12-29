package com.example.ui.calculators.titration

import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TitrationCalculatorScreen(
    viewModel: TitrationViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null
) {
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val modeARes by viewModel.modeAResult.collectAsStateWithLifecycle()
    val modeBRes by viewModel.modeBResult.collectAsStateWithLifecycle()
    val presetRes by viewModel.presetResult.collectAsStateWithLifecycle()
    val modeDRes by viewModel.modeDResult.collectAsStateWithLifecycle()
    val activePreset by viewModel.activePreset.collectAsStateWithLifecycle()
    val sampleTypeB by viewModel.modeBSampleType.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showAudioGuide by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var showWorkingsSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTapePickerSheet by remember { mutableStateOf(false) }
    var pendingTapeTransfer by remember { mutableStateOf<TapeImportResult?>(null) }

    val tapeOptions = remember(selectedMode, modeARes, modeBRes, presetRes, activePreset, modeDRes, sampleTypeB) {
        when (selectedMode) {
            TitrationMode.UNIVERSAL -> if (!modeARes.isValid) emptyList() else buildList {
                if (modeARes.analyteMolarity.isFinite()) {
                    add(TapeOutputOption("Analyte Concentration (M)", "Titration analyte molarity", modeARes.analyteMolarity, "M"))
                    add(TapeOutputOption("Analyte Concentration (mM)", "Titration analyte millimolarity", modeARes.analyteMolarity * 1000.0, "mM"))
                }
                if (modeARes.analyteMmol.isFinite()) {
                    add(TapeOutputOption("Analyte Moles", "Titration analyte amount", modeARes.analyteMmol, "mmol"))
                }
                if (modeARes.titrantMmol.isFinite()) {
                    add(TapeOutputOption("Titrant Moles", "Titration titrant consumed", modeARes.titrantMmol, "mmol"))
                }
            }
            TitrationMode.ASSAY_PURITY -> if (!modeBRes.isValid) emptyList() else buildList {
                val assayLabel = if (sampleTypeB == SampleInputType.SOLID_WEIGHT) "Assay (% w/w)" else "Assay (% w/v)"
                if (modeBRes.assayPercent.isFinite()) add(TapeOutputOption(assayLabel, "Titration purity assay", modeBRes.assayPercent, "%"))
                if (modeBRes.pureAnalyteGrams.isFinite()) add(TapeOutputOption("Pure Analyte Mass (g)", "Titration pure analyte", modeBRes.pureAnalyteGrams, "g"))
                if (modeBRes.pureAnalyteMg.isFinite()) add(TapeOutputOption("Pure Analyte Mass (mg)", "Titration pure analyte", modeBRes.pureAnalyteMg, "mg"))
                if (modeBRes.analyteMmolAliquot.isFinite()) add(TapeOutputOption("Analyte in Aliquot", "Aliquot analyte amount", modeBRes.analyteMmolAliquot, "mmol"))
                if (modeBRes.analyteMmolTotal.isFinite()) add(TapeOutputOption("Total in Sample", "Total analyte in sample", modeBRes.analyteMmolTotal, "mmol"))
                if (modeBRes.concentrationPpm.isFinite() && modeBRes.concentrationPpm > 0.0) {
                    add(TapeOutputOption("Concentration (ppm)", "Concentration mg/L", modeBRes.concentrationPpm, "ppm"))
                }
            }
            TitrationMode.STANDARD_PRESETS -> if (!presetRes.isValid) emptyList() else buildList {
                val match = Regex("""(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)\s*(.*)$""").find(presetRes.primaryMetricValue.trim())
                val v = match?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.takeIf { it.isFinite() }
                val rawUnit = match?.groupValues?.getOrNull(2)?.trim().orEmpty()
                val u = when {
                    rawUnit.contains("%") -> "%"
                    rawUnit.contains("ppm") -> "ppm"
                    rawUnit.contains("mg/L") -> "mg/L"
                    rawUnit.contains("mg") -> "mg"
                    else -> rawUnit.ifBlank { "none" }
                }
                if (v != null) {
                    val primaryShort = when (activePreset.id) {
                        "h2o2_kmno4" -> "H₂O₂ Assay (%)"
                        "water_hardness_edta" -> "Water Hardness (ppm CaCO₃)"
                        "vinegar_naoh" -> "Acetic Acid (%)"
                        "vit_c_iodine" -> "Ascorbic Acid (mg)"
                        "chloride_argentometry" -> "Chloride (mg/L)"
                        "iron_redox" -> "Iron Assay (% w/w)"
                        else -> presetRes.primaryMetricLabel.take(24).ifBlank { "Assay" }
                    }
                    add(TapeOutputOption(primaryShort, presetRes.primaryMetricLabel, v, u))
                }
                if (activePreset.id == "vit_c_iodine") {
                    val sAmt = viewModel.presetSampleAmount.value.toDoubleOrNull()
                    if (sAmt != null && sAmt > 0.0 && presetRes.pureAnalyteMg.isFinite()) {
                        add(TapeOutputOption("Vitamin C (% w/w)", "Ascorbic acid % w/w", (presetRes.pureAnalyteMg / sAmt) * 100.0, "%"))
                    }
                }
                if (presetRes.pureAnalyteMg.isFinite() && presetRes.pureAnalyteMg > 0.0 && activePreset.id != "vit_c_iodine") {
                    add(TapeOutputOption("Pure Analyte (mg)", "Titration pure analyte", presetRes.pureAnalyteMg, "mg"))
                }
            }
            TitrationMode.BACK_TITRATION -> if (!modeDRes.isValid) emptyList() else buildList {
                if (modeDRes.pureAnalyteGrams.isFinite()) add(TapeOutputOption("Net Pure Analyte (g)", "Back-titration pure analyte", modeDRes.pureAnalyteGrams, "g"))
                if (modeDRes.pureAnalyteMg.isFinite()) add(TapeOutputOption("Net Pure Analyte (mg)", "Back-titration pure analyte", modeDRes.pureAnalyteMg, "mg"))
                if (modeDRes.assayPercent.isFinite() && modeDRes.assayPercent > 0.0) {
                    add(TapeOutputOption("Assay / Purity (%)", "Back-titration purity", modeDRes.assayPercent, "%"))
                }
                if (modeDRes.consumedAnalyteMmol.isFinite()) add(TapeOutputOption("Analyte Consumed", "Consumed analyte mmol", modeDRes.consumedAnalyteMmol, "mmol"))
                if (modeDRes.excessT1Mmol.isFinite()) add(TapeOutputOption("Excess T1 Consumed", "Excess reagent 1 mmol", modeDRes.excessT1Mmol, "mmol"))
            }
        }
    }

    fun triggerSendToSmartLabTab() {
        when {
            tapeOptions.isEmpty() -> scope.launch {
                snackbarHostState.showSnackbar("Enter valid values before sending to Smart Lab Tab")
            }
            tapeOptions.size == 1 -> {
                val payload = tapeOptions.first().toImportResult()
                if (importMode) {
                    returnTapeImportResult(navController, onSendToTape, payload)
                } else {
                    pendingTapeTransfer = payload
                }
            }
            else -> showTapePickerSheet = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = "Titration & Assay",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = selectedMode.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (importMode) {
                            SmartLabTapeTopBarBadge()
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("titration_back_button")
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
                            modifier = Modifier.testTag("titration_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("titration_science_info_button")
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
                                modifier = Modifier.testTag("titration_overflow_menu_button")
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
                                    text = { Text("Reset Values") },
                                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        when (selectedMode) {
                                            TitrationMode.UNIVERSAL -> viewModel.resetModeA()
                                            TitrationMode.ASSAY_PURITY -> viewModel.resetModeB()
                                            TitrationMode.STANDARD_PRESETS -> viewModel.loadPreset(viewModel.activePreset.value)
                                            TitrationMode.BACK_TITRATION -> viewModel.resetModeD()
                                        }
                                    },
                                    modifier = Modifier.testTag("titration_menu_reset")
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
                                        context.startActivity(Intent.createChooser(sendIntent, "Share Titration Report"))
                                    },
                                    modifier = Modifier.testTag("titration_menu_share")
                                )
                            }
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (importMode || onSendToTape != null) {
                SmartLabTapeReturnBar(
                    options = tapeOptions,
                    selectionKey = selectedMode,
                    onReturn = { opt ->
                        returnTapeImportResult(navController, onSendToTape, opt.toImportResult())
                    },
                    emptyHint = "Enter valid titrant and sample values"
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (importMode) {
                SmartLabTapeModeBanner(
                    hint = "Pick the calculated molarity, normality, assay %, or analyte mass below to return to Smart Lab Tab.",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            // Mode Navigation Tabs
            ScrollableTabRow(
                selectedTabIndex = selectedMode.ordinal,
                edgePadding = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("titration_mode_tabs"),
                divider = { HorizontalDivider() }
            ) {
                TitrationMode.values().forEach { mode ->
                    Tab(
                        selected = selectedMode == mode,
                        onClick = { viewModel.setSelectedMode(mode) },
                        text = {
                            Text(
                                text = mode.shortTitle,
                                fontWeight = if (selectedMode == mode) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        icon = {
                            val icon = when (mode) {
                                TitrationMode.UNIVERSAL -> Icons.Default.Science
                                TitrationMode.ASSAY_PURITY -> Icons.Default.Verified
                                TitrationMode.STANDARD_PRESETS -> Icons.Default.AutoAwesome
                                TitrationMode.BACK_TITRATION -> Icons.Default.CompareArrows
                            }
                            Icon(icon, contentDescription = mode.title, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier.testTag("tab_${mode.name.lowercase()}")
                    )
                }
            }

            // Scrollable Content for active mode
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                when (selectedMode) {
                    TitrationMode.UNIVERSAL -> UniversalTitrationContent(
                        viewModel = viewModel,
                        onShowWorkings = { showWorkingsSheet = true },
                        onSendToSmartLabTab = if (modeARes.isValid) ({ triggerSendToSmartLabTab() }) else null
                    )
                    TitrationMode.ASSAY_PURITY -> AssayPurityContent(
                        viewModel = viewModel,
                        onShowWorkings = { showWorkingsSheet = true },
                        onSendToSmartLabTab = if (modeBRes.isValid) ({ triggerSendToSmartLabTab() }) else null
                    )
                    TitrationMode.STANDARD_PRESETS -> StandardPresetsContent(
                        viewModel = viewModel,
                        onShowWorkings = { showWorkingsSheet = true },
                        onSendToSmartLabTab = if (presetRes.isValid) ({ triggerSendToSmartLabTab() }) else null
                    )
                    TitrationMode.BACK_TITRATION -> BackTitrationContent(
                        viewModel = viewModel,
                        onShowWorkings = { showWorkingsSheet = true },
                        onSendToSmartLabTab = if (modeDRes.isValid) ({ triggerSendToSmartLabTab() }) else null
                    )
                }
            }
        }
    }

    // Audio Guide Placeholder Sheet (?)
    if (showAudioGuide) {
        AudioGuidePlaceholderSheet(
            toolName = "Titration & Assay",
            title = "Audio Guide — Titration & Assay",
            subtitle = "Stoichiometry, assay purity & back-titration walkthrough",
            onDismiss = { showAudioGuide = false }
        )
    }

    // Science Info Sheet (!) — migrated all content from TitrationTheoryContent
    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Titration & Assay",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "1. Stoichiometric Equivalence Principle" to
                    "Titrimetric analysis is grounded in the exact stoichiometric equivalence between a titrant of known concentration and an analyte in solution:\n\n" +
                    "a Titrant + b Analyte → Products\n" +
                    "n(Analyte) = n(Titrant) × (b / a)\n" +
                    "C(Analyte) × V(Analyte) = C(Titrant) × V(Titrant) × (b / a)",
                "Equivalence Formulas" to
                    "• Analyte Molarity: C_analyte = (C_titrant × V_titrant × b) / (V_analyte × a)\n" +
                    "• Millimoles Reacted: mmol_titrant = C_titrant(M) × V_titrant(mL); mmol_analyte = mmol_titrant × (b / a)\n" +
                    "• Normality Relationship: N_analyte × V_analyte = N_titrant × V_titrant",
                "2. Assay & Sample Purity (% w/w and % w/v)" to
                    "When assaying active pharmaceutical ingredients (API) or raw materials, pure mass is derived from molecular weight (Mw) and total consumed moles scaled by the dilution factor (Total Flask Volume / Aliquot Pipetted):\n\n" +
                    "• Pure Analyte Mass (mg) = mmol(Analyte, aliquot) × Dilution Factor × Mw (g/mol)\n" +
                    "• % Assay (w/w, solid) = [Pure Mass (g) / Sample Weighed (g)] × 100%\n" +
                    "• % Assay (w/v, liquid) = [Pure Mass (g) / Sample Volume (mL)] × 100%",
                "3. Back-Titration Principle" to
                    "Back-titration is deployed when the primary reaction is sluggish, the analyte is an insoluble solid (e.g., CaCO₃, antacids, aspirin), or direct endpoint detection lacks a sharp indicator transition:\n\n" +
                    "• Step 1: Known stoichiometric excess of Reagent 1 is added to the sample.\n" +
                    "• Step 2: Unreacted excess Reagent 1 is quantified by back-titration with standard Reagent 2.\n" +
                    "• Balance: Reacted Reagent 1 = Total Initial Reagent 1 − Unreacted Excess Reagent 1",
                "4. Key Analytical Presets & Indicators" to
                    "• H₂O₂ Assay: Permanganate self-indicating redox (faint pink at endpoint).\n" +
                    "• Water Hardness: Complexometric EDTA titration with Eriochrome Black T at buffered pH 10 (wine-red to sky-blue).\n" +
                    "• Vinegar Acidity: Standard NaOH neutralization with Phenolphthalein (colorless to faint pink, pH ~8.2).\n" +
                    "• Vitamin C: Direct redox with I₂ or DCPIP using starch indicator (colorless to blue-black).\n" +
                    "• Chloride (Mohr): Argentometric precipitation with AgNO₃ using K₂CrO₄ indicator (white AgCl to brick-red Ag₂CrO₄).",
                "Practical Lab Best Practices" to
                    "1. Eliminate all air bubbles in the buret tip prior to taking the initial reading.\n" +
                    "2. Read the bottom of the meniscus at eye level (or top for dark solutions like KMnO₄).\n" +
                    "3. Standardize secondary titrants (e.g., NaOH against KHP, KMnO₄ against sodium oxalate) before sample titration.\n" +
                    "4. Perform titrations in triplicate (concordant within ±0.05 – 0.10 mL) for high analytical precision."
            )
        )
    }

    // Mathematical Workings & Formula Bottom Sheet
    if (showWorkingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showWorkingsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            TitrationWorkingsSheet(viewModel = viewModel, mode = selectedMode)
        }
    }

    // Send to Smart Lab Tab 1-tap picker sheet
    if (showTapePickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTapePickerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                    text = "Send to Smart Lab Tab",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Choose a calculated ${selectedMode.shortTitle} value to transfer:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                tapeOptions.forEach { option ->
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
                            .testTag("titration_tape_option_${option.label.lowercase().replace(Regex("[^a-z0-9]+"), "_")}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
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
                    snackbarHostState.showSnackbar("Sent to Smart Lab Tab")
                }
            }
        )
    }
}

// =========================================================================
// MODE A: UNIVERSAL TITRATION
// =========================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UniversalTitrationContent(
    viewModel: TitrationViewModel,
    onShowWorkings: () -> Unit,
    onSendToSmartLabTab: (() -> Unit)?
) {
    val rA by viewModel.modeARatioA.collectAsStateWithLifecycle()
    val rB by viewModel.modeARatioB.collectAsStateWithLifecycle()
    val tConc by viewModel.modeATitrantConc.collectAsStateWithLifecycle()
    val tConcUnit by viewModel.modeATitrantConcUnit.collectAsStateWithLifecycle()
    val tVol by viewModel.modeATitrantVol.collectAsStateWithLifecycle()
    val tVolUnit by viewModel.modeATitrantVolUnit.collectAsStateWithLifecycle()
    val aVol by viewModel.modeAAnalyteVol.collectAsStateWithLifecycle()
    val aVolUnit by viewModel.modeAAnalyteVolUnit.collectAsStateWithLifecycle()
    val result by viewModel.modeAResult.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Stoichiometry Section
        ElevatedCard(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Scale, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reaction Stoichiometry", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = rA,
                        onValueChange = { viewModel.modeARatioA.value = it },
                        label = { Text("Titrant [a]") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("modeA_ratio_a")
                    )
                    Text(":", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    OutlinedTextField(
                        value = rB,
                        onValueChange = { viewModel.modeARatioB.value = it },
                        label = { Text("Analyte [b]") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("modeA_ratio_b")
                    )
                }

                // Quick Ratio Chips
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1.0 to 1.0, 1.0 to 2.0, 2.0 to 1.0, 2.0 to 5.0, 1.0 to 6.0).forEach { (a, b) ->
                        val isSelected = (rA == a.toInt().toString() && rB == b.toInt().toString())
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.setModeAQuickRatio(a, b) },
                            label = { Text("${a.toInt()}:${b.toInt()}") },
                            modifier = Modifier.testTag("modeA_chip_${a.toInt()}_${b.toInt()}")
                        )
                    }
                }
            }
        }

        // Titrant Parameters Card
        ElevatedCard(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.WaterDrop, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Titrant (Buret)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }

                UnitInputRow(
                    label = "Concentration",
                    value = tConc,
                    onValueChange = { viewModel.modeATitrantConc.value = it },
                    selectedUnit = tConcUnit.label,
                    units = ConcUnit.values().map { it.label },
                    onUnitSelected = { label ->
                        viewModel.modeATitrantConcUnit.value = ConcUnit.values().first { it.label == label }
                    },
                    testTagPrefix = "modeA_titrant_conc"
                )

                UnitInputRow(
                    label = "Delivered Volume",
                    value = tVol,
                    onValueChange = { viewModel.modeATitrantVol.value = it },
                    selectedUnit = tVolUnit.label,
                    units = VolUnit.values().map { it.label },
                    onUnitSelected = { label ->
                        viewModel.modeATitrantVolUnit.value = VolUnit.values().first { it.label == label }
                    },
                    testTagPrefix = "modeA_titrant_vol"
                )
            }
        }

        // Analyte Parameters Card
        ElevatedCard(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Biotech, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Analyte Sample (Flask)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }

                UnitInputRow(
                    label = "Sample Aliquot Volume",
                    value = aVol,
                    onValueChange = { viewModel.modeAAnalyteVol.value = it },
                    selectedUnit = aVolUnit.label,
                    units = VolUnit.values().map { it.label },
                    onUnitSelected = { label ->
                        viewModel.modeAAnalyteVolUnit.value = VolUnit.values().first { it.label == label }
                    },
                    testTagPrefix = "modeA_analyte_vol"
                )
            }
        }

        // Result Hero Card
        ResultHeroCard(
            primaryTitle = "Analyte Molarity",
            primaryValue = if (result.isValid) String.format("%.4f M", result.analyteMolarity) else "--",
            secondaryItems = listOf(
                "Normality (N)" to if (result.isValid) String.format("%.4f N", result.analyteNormality) else "--",
                "Titrant Reacted" to if (result.isValid) String.format("%.3f mmol", result.titrantMmol) else "--",
                "Analyte Reacted" to if (result.isValid) String.format("%.3f mmol", result.analyteMmol) else "--",
                "Equivalence Ratio" to "$rA : $rB"
            ),
            onShowWorkings = onShowWorkings,
            onSendToSmartLabTab = onSendToSmartLabTab,
            testTag = "modeA_result_card"
        )
    }
}

// =========================================================================
// MODE B: ASSAY & SAMPLE PURITY
// =========================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssayPurityContent(
    viewModel: TitrationViewModel,
    onShowWorkings: () -> Unit,
    onSendToSmartLabTab: (() -> Unit)?
) {
    val tConc by viewModel.modeBTitrantConc.collectAsStateWithLifecycle()
    val tConcUnit by viewModel.modeBTitrantConcUnit.collectAsStateWithLifecycle()
    val tVol by viewModel.modeBTitrantVol.collectAsStateWithLifecycle()
    val tVolUnit by viewModel.modeBTitrantVolUnit.collectAsStateWithLifecycle()
    val rA by viewModel.modeBRatioA.collectAsStateWithLifecycle()
    val rB by viewModel.modeBRatioB.collectAsStateWithLifecycle()
    val mw by viewModel.modeBAnalyteMw.collectAsStateWithLifecycle()
    val compoundSearch by viewModel.modeBCompoundSearch.collectAsStateWithLifecycle()
    val sampleType by viewModel.modeBSampleType.collectAsStateWithLifecycle()
    val sAmount by viewModel.modeBSampleAmount.collectAsStateWithLifecycle()
    val massUnit by viewModel.modeBSampleMassUnit.collectAsStateWithLifecycle()
    val volUnit by viewModel.modeBSampleVolUnit.collectAsStateWithLifecycle()
    val dilution by viewModel.modeBDilutionFactor.collectAsStateWithLifecycle()
    val result by viewModel.modeBResult.collectAsStateWithLifecycle()

    var showCompoundPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Titrant & Reaction Details
        ElevatedCard(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Titrant & Stoichiometry", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                UnitInputRow(
                    label = "Titrant Concentration",
                    value = tConc,
                    onValueChange = { viewModel.modeBTitrantConc.value = it },
                    selectedUnit = tConcUnit.label,
                    units = ConcUnit.values().map { it.label },
                    onUnitSelected = { label ->
                        viewModel.modeBTitrantConcUnit.value = ConcUnit.values().first { it.label == label }
                    },
                    testTagPrefix = "modeB_titrant_conc"
                )

                UnitInputRow(
                    label = "Titrant Volume Consumed",
                    value = tVol,
                    onValueChange = { viewModel.modeBTitrantVol.value = it },
                    selectedUnit = tVolUnit.label,
                    units = VolUnit.values().map { it.label },
                    onUnitSelected = { label ->
                        viewModel.modeBTitrantVolUnit.value = VolUnit.values().first { it.label == label }
                    },
                    testTagPrefix = "modeB_titrant_vol"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = rA,
                        onValueChange = { viewModel.modeBRatioA.value = it },
                        label = { Text("Titrant [a]") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("modeB_ratio_a")
                    )
                    Text(":", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    OutlinedTextField(
                        value = rB,
                        onValueChange = { viewModel.modeBRatioB.value = it },
                        label = { Text("Analyte [b]") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("modeB_ratio_b")
                    )
                }
            }
        }

        // Analyte Identity & Molar Mass
        ElevatedCard(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Analyte Molar Mass (Mw)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    TextButton(
                        onClick = { showCompoundPicker = true },
                        modifier = Modifier.testTag("modeB_compound_library_button")
                    ) {
                        Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Compound Library")
                    }
                }

                if (compoundSearch.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Selected: $compoundSearch",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                OutlinedTextField(
                    value = mw,
                    onValueChange = { viewModel.modeBAnalyteMw.value = it },
                    label = { Text("Molecular Weight (g/mol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("modeB_mw_input")
                )
            }
        }

        // Sample Matrix & Dilution Factor
        ElevatedCard(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Sample Formulation & Matrix", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                // Sample Type Switch
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = sampleType == SampleInputType.SOLID_WEIGHT,
                        onClick = { viewModel.modeBSampleType.value = SampleInputType.SOLID_WEIGHT },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("modeB_toggle_solid")
                    ) {
                        Text("Solid (g/mg)")
                    }
                    SegmentedButton(
                        selected = sampleType == SampleInputType.LIQUID_VOLUME,
                        onClick = { viewModel.modeBSampleType.value = SampleInputType.LIQUID_VOLUME },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("modeB_toggle_liquid")
                    ) {
                        Text("Liquid (mL)")
                    }
                }

                if (sampleType == SampleInputType.SOLID_WEIGHT) {
                    UnitInputRow(
                        label = "Sample Weight",
                        value = sAmount,
                        onValueChange = { viewModel.modeBSampleAmount.value = it },
                        selectedUnit = massUnit.label,
                        units = MassUnit.values().map { it.label },
                        onUnitSelected = { label ->
                            viewModel.modeBSampleMassUnit.value = MassUnit.values().first { it.label == label }
                        },
                        testTagPrefix = "modeB_sample_mass"
                    )
                } else {
                    UnitInputRow(
                        label = "Sample Liquid Volume",
                        value = sAmount,
                        onValueChange = { viewModel.modeBSampleAmount.value = it },
                        selectedUnit = volUnit.label,
                        units = VolUnit.values().map { it.label },
                        onUnitSelected = { label ->
                            viewModel.modeBSampleVolUnit.value = VolUnit.values().first { it.label == label }
                        },
                        testTagPrefix = "modeB_sample_vol"
                    )
                }

                OutlinedTextField(
                    value = dilution,
                    onValueChange = { viewModel.modeBDilutionFactor.value = it },
                    label = { Text("Dilution Factor (e.g. 10 for 25 mL from 250 mL)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("modeB_dilution_factor")
                )
            }
        }

        // Result Hero Card
        val metricLabel = if (sampleType == SampleInputType.SOLID_WEIGHT) "Assay (% w/w)" else "Assay (% w/v)"
        ResultHeroCard(
            primaryTitle = metricLabel,
            primaryValue = if (result.isValid) String.format("%.2f %%", result.assayPercent) else "--",
            secondaryItems = listOf(
                "Pure Analyte Mass" to if (result.isValid) String.format("%.4f g (%.2f mg)", result.pureAnalyteGrams, result.pureAnalyteMg) else "--",
                "Analyte in Aliquot" to if (result.isValid) String.format("%.3f mmol", result.analyteMmolAliquot) else "--",
                "Total in Sample" to if (result.isValid) String.format("%.3f mmol", result.analyteMmolTotal) else "--",
                "Concentration (ppm)" to if (result.isValid && result.concentrationPpm > 0) String.format("%.1f mg/L", result.concentrationPpm) else "N/A"
            ),
            warningMessage = if (result.isPurityOver100) "Calculated purity exceeds 100%. Verify moisture content or possible over-titration endpoint." else null,
            onShowWorkings = onShowWorkings,
            onSendToSmartLabTab = onSendToSmartLabTab,
            testTag = "modeB_result_card"
        )
    }

    // Compound Library Dialog
    if (showCompoundPicker) {
        AlertDialog(
            onDismissRequest = { showCompoundPicker = false },
            title = { Text("Select Reference Compound") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TitrationReferenceData.commonCompounds.forEach { comp ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.selectCompoundPreset(comp)
                                    showCompoundPicker = false
                                }
                                .padding(vertical = 4.dp)
                                .testTag("compound_${comp.formula}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(comp.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text(comp.formula, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = "${comp.molarMass} g/mol",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCompoundPicker = false }) {
                    Text("Close")
                }
            }
        )
    }
}

// =========================================================================
// MODE C: STANDARD LAB PRESETS
// =========================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StandardPresetsContent(
    viewModel: TitrationViewModel,
    onShowWorkings: () -> Unit,
    onSendToSmartLabTab: (() -> Unit)?
) {
    val activePreset by viewModel.activePreset.collectAsStateWithLifecycle()
    val tConc by viewModel.presetTitrantConc.collectAsStateWithLifecycle()
    val tVol by viewModel.presetTitrantVol.collectAsStateWithLifecycle()
    val sAmt by viewModel.presetSampleAmount.collectAsStateWithLifecycle()
    val dil by viewModel.presetDilutionFactor.collectAsStateWithLifecycle()
    val result by viewModel.presetResult.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Preset Horizontal Selector
        Text("Standard Analytical Methods", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("preset_chips_row")
        ) {
            items(TitrationReferenceData.standardPresets) { preset ->
                val isSelected = preset.id == activePreset.id
                FilterChip(
                    selected = isSelected,
                    onClick = { viewModel.loadPreset(preset) },
                    label = { Text(preset.title) },
                    leadingIcon = if (isSelected) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    modifier = Modifier.testTag("preset_chip_${preset.id}")
                )
            }
        }

        // Active Protocol Detail Card
        ElevatedCard(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = activePreset.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = activePreset.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = activePreset.reactionEquation,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Indicator: ${activePreset.indicator}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Inputs Card for Active Protocol
        ElevatedCard(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Titration Readings", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                OutlinedTextField(
                    value = tConc,
                    onValueChange = { viewModel.presetTitrantConc.value = it },
                    label = { Text("${activePreset.titrantName} Conc (M)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("preset_titrant_conc")
                )

                OutlinedTextField(
                    value = tVol,
                    onValueChange = { viewModel.presetTitrantVol.value = it },
                    label = { Text("Delivered Titrant Volume (mL)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("preset_titrant_vol")
                )

                val sampleUnitLabel = if (activePreset.defaultSampleType == SampleInputType.LIQUID_VOLUME) "mL" else "g/mg"
                OutlinedTextField(
                    value = sAmt,
                    onValueChange = { viewModel.presetSampleAmount.value = it },
                    label = { Text("Sample Amount (${sampleUnitLabel})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("preset_sample_amount")
                )

                OutlinedTextField(
                    value = dil,
                    onValueChange = { viewModel.presetDilutionFactor.value = it },
                    label = { Text("Dilution Factor (1.0 = direct)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("preset_dilution_factor")
                )
            }
        }

        // Output Card
        ResultHeroCard(
            primaryTitle = if (result.isValid) result.primaryMetricLabel else "Assay Result",
            primaryValue = if (result.isValid) result.primaryMetricValue else "--",
            secondaryItems = if (result.isValid) result.secondaryMetrics else emptyList(),
            badgeText = if (result.isValid && result.interpretation.isNotBlank()) result.interpretation else null,
            onShowWorkings = onShowWorkings,
            onSendToSmartLabTab = onSendToSmartLabTab,
            testTag = "preset_result_card"
        )
    }
}

// =========================================================================
// MODE D: BACK-TITRATION
// =========================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackTitrationContent(
    viewModel: TitrationViewModel,
    onShowWorkings: () -> Unit,
    onSendToSmartLabTab: (() -> Unit)?
) {
    val cT1 by viewModel.modeDInitialConcT1.collectAsStateWithLifecycle()
    val cUnitT1 by viewModel.modeDInitialConcUnitT1.collectAsStateWithLifecycle()
    val vT1 by viewModel.modeDInitialVolT1.collectAsStateWithLifecycle()
    val vUnitT1 by viewModel.modeDInitialVolUnitT1.collectAsStateWithLifecycle()

    val cT2 by viewModel.modeDBackConcT2.collectAsStateWithLifecycle()
    val cUnitT2 by viewModel.modeDBackConcUnitT2.collectAsStateWithLifecycle()
    val vT2 by viewModel.modeDBackVolT2.collectAsStateWithLifecycle()
    val vUnitT2 by viewModel.modeDBackVolUnitT2.collectAsStateWithLifecycle()

    val a1 by viewModel.modeDStep1RatioA1.collectAsStateWithLifecycle()
    val b by viewModel.modeDStep1RatioB.collectAsStateWithLifecycle()
    val a2 by viewModel.modeDStep2RatioA2.collectAsStateWithLifecycle()
    val c by viewModel.modeDStep2RatioC.collectAsStateWithLifecycle()

    val mw by viewModel.modeDAnalyteMw.collectAsStateWithLifecycle()
    val sAmt by viewModel.modeDSampleAmount.collectAsStateWithLifecycle()
    val massUnit by viewModel.modeDSampleMassUnit.collectAsStateWithLifecycle()
    val result by viewModel.modeDResult.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Step 1 Card
        ElevatedCard(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("1", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Initial Added Excess (Reagent 1)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }

                UnitInputRow(
                    label = "Reagent 1 Concentration",
                    value = cT1,
                    onValueChange = { viewModel.modeDInitialConcT1.value = it },
                    selectedUnit = cUnitT1.label,
                    units = ConcUnit.values().map { it.label },
                    onUnitSelected = { label ->
                        viewModel.modeDInitialConcUnitT1.value = ConcUnit.values().first { it.label == label }
                    },
                    testTagPrefix = "modeD_t1_conc"
                )

                UnitInputRow(
                    label = "Reagent 1 Volume Added",
                    value = vT1,
                    onValueChange = { viewModel.modeDInitialVolT1.value = it },
                    selectedUnit = vUnitT1.label,
                    units = VolUnit.values().map { it.label },
                    onUnitSelected = { label ->
                        viewModel.modeDInitialVolUnitT1.value = VolUnit.values().first { it.label == label }
                    },
                    testTagPrefix = "modeD_t1_vol"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = a1,
                        onValueChange = { viewModel.modeDStep1RatioA1.value = it },
                        label = { Text("Reagent 1 [a₁]") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("modeD_step1_a1")
                    )
                    Text(":", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    OutlinedTextField(
                        value = b,
                        onValueChange = { viewModel.modeDStep1RatioB.value = it },
                        label = { Text("Analyte [b]") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("modeD_step1_b")
                    )
                }
            }
        }

        // Step 2 Card
        ElevatedCard(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondary,
                        shape = CircleShape,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("2", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Back-Titration (Reagent 2 Titrant)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }

                UnitInputRow(
                    label = "Reagent 2 Concentration",
                    value = cT2,
                    onValueChange = { viewModel.modeDBackConcT2.value = it },
                    selectedUnit = cUnitT2.label,
                    units = ConcUnit.values().map { it.label },
                    onUnitSelected = { label ->
                        viewModel.modeDBackConcUnitT2.value = ConcUnit.values().first { it.label == label }
                    },
                    testTagPrefix = "modeD_t2_conc"
                )

                UnitInputRow(
                    label = "Reagent 2 Titrated Volume",
                    value = vT2,
                    onValueChange = { viewModel.modeDBackVolT2.value = it },
                    selectedUnit = vUnitT2.label,
                    units = VolUnit.values().map { it.label },
                    onUnitSelected = { label ->
                        viewModel.modeDBackVolUnitT2.value = VolUnit.values().first { it.label == label }
                    },
                    testTagPrefix = "modeD_t2_vol"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = a2,
                        onValueChange = { viewModel.modeDStep2RatioA2.value = it },
                        label = { Text("Reagent 1 [a₂]") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("modeD_step2_a2")
                    )
                    Text(":", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    OutlinedTextField(
                        value = c,
                        onValueChange = { viewModel.modeDStep2RatioC.value = it },
                        label = { Text("Reagent 2 [c]") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("modeD_step2_c")
                    )
                }
            }
        }

        // Analyte & Sample Card
        ElevatedCard(
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Sample Information", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                OutlinedTextField(
                    value = mw,
                    onValueChange = { viewModel.modeDAnalyteMw.value = it },
                    label = { Text("Analyte Molecular Weight (g/mol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("modeD_mw_input")
                )

                UnitInputRow(
                    label = "Sample Weighed Mass",
                    value = sAmt,
                    onValueChange = { viewModel.modeDSampleAmount.value = it },
                    selectedUnit = massUnit.label,
                    units = MassUnit.values().map { it.label },
                    onUnitSelected = { label ->
                        viewModel.modeDSampleMassUnit.value = MassUnit.values().first { it.label == label }
                    },
                    testTagPrefix = "modeD_sample_mass"
                )
            }
        }

        // Back-Titration Molar Balance Visual Card
        if (result.isValid) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Stoichiometric Molar Balance",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Initial Reagent 1",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format("%.3f mmol", result.initialT1Mmol),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "− Unreacted Excess",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format("%.3f mmol", result.excessT1Mmol),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "= Consumed with Analyte",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = String.format("%.3f mmol", result.consumedT1Mmol),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Result Card
        ResultHeroCard(
            primaryTitle = "Net Pure Analyte",
            primaryValue = if (result.isValid) String.format("%.4f g", result.pureAnalyteGrams) else "--",
            secondaryItems = listOf(
                "Pure Mass (mg)" to if (result.isValid) String.format("%.2f mg", result.pureAnalyteMg) else "--",
                "Assay / Purity" to if (result.isValid && result.assayPercent > 0) String.format("%.2f %%", result.assayPercent) else "N/A",
                "Analyte Consumed" to if (result.isValid) String.format("%.3f mmol", result.consumedAnalyteMmol) else "--",
                "Excess T1 Consumed" to if (result.isValid) String.format("%.3f mmol", result.excessT1Mmol) else "--"
            ),
            warningMessage = if (result.isExcessGreaterThanInitial) result.errorMessage else null,
            onShowWorkings = onShowWorkings,
            onSendToSmartLabTab = onSendToSmartLabTab,
            testTag = "modeD_result_card"
        )
    }
}

// =========================================================================
// REUSABLE COMPONENTS
// =========================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitInputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    selectedUnit: String,
    units: List<String>,
    onUnitSelected: (String) -> Unit,
    testTagPrefix: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .testTag("${testTagPrefix}_input")
        )

        var expanded by remember { mutableStateOf(false) }

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.weight(0.45f)
        ) {
            OutlinedTextField(
                value = selectedUnit,
                onValueChange = {},
                readOnly = true,
                shape = RoundedCornerShape(12.dp),
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                modifier = Modifier
                    .menuAnchor()
                    .testTag("${testTagPrefix}_unit_dropdown")
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                units.forEach { unit ->
                    DropdownMenuItem(
                        text = { Text(unit) },
                        onClick = {
                            onUnitSelected(unit)
                            expanded = false
                        },
                        modifier = Modifier.testTag("${testTagPrefix}_unit_$unit")
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultHeroCard(
    primaryTitle: String,
    primaryValue: String,
    secondaryItems: List<Pair<String, String>>,
    badgeText: String? = null,
    warningMessage: String? = null,
    onShowWorkings: () -> Unit,
    onSendToSmartLabTab: (() -> Unit)? = null,
    testTag: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = primaryTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    modifier = Modifier.weight(1f)
                )

                TextButton(
                    onClick = onShowWorkings,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("${testTag}_workings_button")
                ) {
                    Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Show Workings", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }
            }

            Text(
                text = primaryValue,
                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            if (badgeText != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (warningMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = warningMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (secondaryItems.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    secondaryItems.chunked(2).forEach { rowPairs ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            rowPairs.forEach { (label, value) ->
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                                    )
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (onSendToSmartLabTab != null) {
                FilledTonalButton(
                    onClick = onSendToSmartLabTab,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("${testTag}_send_to_tape_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send to Smart Lab Tab", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

// =========================================================================
// STEP-BY-STEP MATHEMATICAL WORKINGS BOTTOM SHEET
// =========================================================================
@Composable
private fun TitrationWorkingsSheet(
    viewModel: TitrationViewModel,
    mode: TitrationMode
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Formula & Mathematical Workings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        when (mode) {
            TitrationMode.UNIVERSAL -> {
                val res = viewModel.modeAResult.collectAsStateWithLifecycle().value
                val rA = viewModel.modeARatioA.collectAsStateWithLifecycle().value
                val rB = viewModel.modeARatioB.collectAsStateWithLifecycle().value
                val tC = viewModel.modeATitrantConc.collectAsStateWithLifecycle().value
                val tV = viewModel.modeATitrantVol.collectAsStateWithLifecycle().value
                val aV = viewModel.modeAAnalyteVol.collectAsStateWithLifecycle().value

                Text(
                    text = "Reaction Stoichiometry Formula:\n" +
                            "a Titrant + b Analyte → Products\n" +
                            "n(Analyte) = n(Titrant) × (b / a)",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)).padding(12.dp).fillMaxWidth()
                )

                Text("Step 1: Calculate Titrant Millimoles", fontWeight = FontWeight.Bold)
                Text(
                    "mmol(Titrant) = C_titrant × V_titrant(mL) = $tC M × $tV mL = ${String.format("%.4f", res.titrantMmol)} mmol",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                )

                Text("Step 2: Apply Stoichiometric Factor ($rA : $rB)", fontWeight = FontWeight.Bold)
                Text(
                    "mmol(Analyte) = mmol(Titrant) × ($rB / $rA) = ${String.format("%.4f", res.titrantMmol)} × ($rB / $rA) = ${String.format("%.4f", res.analyteMmol)} mmol",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                )

                Text("Step 3: Solve for Analyte Concentration", fontWeight = FontWeight.Bold)
                Text(
                    "C(Analyte) = mmol(Analyte) / V_analyte(mL) = ${String.format("%.4f", res.analyteMmol)} / $aV mL = ${String.format("%.4f", res.analyteMolarity)} M",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                )
            }
            TitrationMode.ASSAY_PURITY -> {
                val res = viewModel.modeBResult.collectAsStateWithLifecycle().value
                val rA = viewModel.modeBRatioA.collectAsStateWithLifecycle().value
                val rB = viewModel.modeBRatioB.collectAsStateWithLifecycle().value
                val mw = viewModel.modeBAnalyteMw.collectAsStateWithLifecycle().value
                val dil = viewModel.modeBDilutionFactor.collectAsStateWithLifecycle().value

                Text(
                    text = "Assay Percentage Formula:\n" +
                            "Pure Mass (mg) = mmol(Analyte, aliquot) × DilutionFactor × Mw\n" +
                            "% Assay = [Pure Mass (g) / Sample Taken] × 100%",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)).padding(12.dp).fillMaxWidth()
                )

                Text("Step 1: Consumed Analyte in Titrated Aliquot", fontWeight = FontWeight.Bold)
                Text(
                    "mmol(Analyte) = mmol(Titrant) × ($rB / $rA) = ${String.format("%.4f", res.analyteMmolAliquot)} mmol",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                )

                Text("Step 2: Total Analyte in Original Flask (${dil}x Dilution)", fontWeight = FontWeight.Bold)
                Text(
                    "Total mmol = ${String.format("%.4f", res.analyteMmolAliquot)} × $dil = ${String.format("%.4f", res.analyteMmolTotal)} mmol",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                )

                Text("Step 3: Pure Analyte Mass by Molar Weight (Mw = $mw g/mol)", fontWeight = FontWeight.Bold)
                Text(
                    "Pure Mass = ${String.format("%.4f", res.analyteMmolTotal)} mmol × $mw g/mol = ${String.format("%.2f", res.pureAnalyteMg)} mg (${String.format("%.4f", res.pureAnalyteGrams)} g)",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                )

                Text("Step 4: Assay Percentage", fontWeight = FontWeight.Bold)
                Text(
                    "Assay % = ${String.format("%.2f", res.assayPercent)}%",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                )
            }
            TitrationMode.STANDARD_PRESETS -> {
                val p = viewModel.activePreset.collectAsStateWithLifecycle().value
                val res = viewModel.presetResult.collectAsStateWithLifecycle().value

                Text(
                    text = "Standard Method: ${p.title}\n" +
                            "Reaction: ${p.reactionEquation}\n" +
                            "Stoichiometric Ratio: ${p.ratioA} Titrant : ${p.ratioB} Analyte\n" +
                            "Analyte Mw: ${p.analyteMw} g/mol",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)).padding(12.dp).fillMaxWidth()
                )

                Text("Mathematical Derivation", fontWeight = FontWeight.Bold)
                Text("• Titrant Consumed: ${String.format("%.4f", res.titrantMmol)} mmol", style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                Text("• Analyte Reacted: ${String.format("%.4f", res.analyteMmol)} mmol", style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                Text("• Pure Analyte Yield: ${String.format("%.2f", res.pureAnalyteMg)} mg (${String.format("%.4f", res.pureAnalyteGrams)} g)", style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                Text("• Primary Metric (${res.primaryMetricLabel}): ${res.primaryMetricValue}", style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
            }
            TitrationMode.BACK_TITRATION -> {
                val res = viewModel.modeDResult.collectAsStateWithLifecycle().value
                val a1 = viewModel.modeDStep1RatioA1.collectAsStateWithLifecycle().value
                val b = viewModel.modeDStep1RatioB.collectAsStateWithLifecycle().value
                val a2 = viewModel.modeDStep2RatioA2.collectAsStateWithLifecycle().value
                val c = viewModel.modeDStep2RatioC.collectAsStateWithLifecycle().value
                val mw = viewModel.modeDAnalyteMw.collectAsStateWithLifecycle().value

                Text(
                    text = "Back-Titration Balance Equations:\n" +
                            "Total T1 Added = C₁ × V₁\n" +
                            "Excess Unreacted T1 = n(T2) × (a₂ / c)\n" +
                            "Consumed T1 = Total T1 Added − Excess T1\n" +
                            "Analyte Consumed = Consumed T1 × (b / a₁)",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)).padding(12.dp).fillMaxWidth()
                )

                Text("Step 1: Total Initial Reagent 1 Added", fontWeight = FontWeight.Bold)
                Text("Total T1 = ${String.format("%.4f", res.initialT1Mmol)} mmol")

                Text("Step 2: Unreacted Reagent 1 from Reagent 2 Back-Titration", fontWeight = FontWeight.Bold)
                Text("Excess T1 = ${String.format("%.4f", res.backT2Mmol)} mmol × ($a2 / $c) = ${String.format("%.4f", res.excessT1Mmol)} mmol")

                Text("Step 3: Reacted Reagent 1 with Analyte", fontWeight = FontWeight.Bold)
                Text("Reacted T1 = ${String.format("%.4f", res.initialT1Mmol)} - ${String.format("%.4f", res.excessT1Mmol)} = ${String.format("%.4f", res.consumedT1Mmol)} mmol")

                Text("Step 4: Analyte Quantified & Pure Mass", fontWeight = FontWeight.Bold)
                Text("Analyte mmol = ${String.format("%.4f", res.consumedT1Mmol)} × ($b / $a1) = ${String.format("%.4f", res.consumedAnalyteMmol)} mmol\n" +
                        "Pure Mass = ${String.format("%.4f", res.consumedAnalyteMmol)} × $mw = ${String.format("%.2f", res.pureAnalyteMg)} mg (${String.format("%.4f", res.pureAnalyteGrams)} g)")
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
