package com.example.ui.calculators.adsorption

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdsorptionReleaseLabScreen(
    viewModel: AdsorptionReleaseViewModel,
    onBack: () -> Unit,
    onOpenLabSheet: (String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var showScienceDialog by remember { mutableStateOf(false) }
    var showNewProfileSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.refreshSavedCurves()
        viewModel.refreshProfiles()
    }

    val latestState by rememberUpdatedState(state)

    val xlsxExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            val snapshot = latestState
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            AdsorptionExportAndSheetBuilder.writeXlsxWorkbook(out, snapshot)
                        } ?: error("Unable to open output stream")
                    }.isSuccess
                }
                Toast.makeText(
                    context,
                    if (ok) "Excel workbook exported." else "Failed to export Excel file.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val textExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val snapshot = latestState
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val report = AdsorptionExportAndSheetBuilder.generatePlainTextReport(snapshot)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(report.toByteArray(StandardCharsets.UTF_8))
                        } ?: error("Unable to open output stream")
                    }.isSuccess
                }
                Toast.makeText(
                    context,
                    if (ok) "Text report exported." else "Failed to export text report.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val handleOpenInLabSheet = {
        val snapshot = latestState
        val session = AdsorptionExportAndSheetBuilder.buildLabSheetSession(snapshot)
        val sheetId = AdsorptionExportAndSheetBuilder.saveNewSheetToPrefs(context, session)
        Toast.makeText(context, "Opened in new sheet: ${session.name}", Toast.LENGTH_SHORT).show()
        onOpenLabSheet(sheetId)
    }

    val handleExportXlsx = {
        val filename = AdsorptionExportAndSheetBuilder.defaultXlsxFilename(latestState)
        xlsxExportLauncher.launch(filename)
    }

    val handleExportText = {
        val filename = AdsorptionExportAndSheetBuilder.defaultTextFilename(latestState)
        textExportLauncher.launch(filename)
    }

    val handleCopyText = {
        val report = AdsorptionExportAndSheetBuilder.generatePlainTextReport(latestState)
        clipboardManager.setText(AnnotatedString(report))
        Toast.makeText(context, "Report copied to clipboard.", Toast.LENGTH_SHORT).show()
    }

    if (state.activeProfileId == null) {
        // Calm, archive-first landing screen
        AdsorptionProfilesArchiveScreen(
            profiles = state.profiles,
            onBack = onBack,
            onOpenProfile = { viewModel.openProfile(it) },
            onDeleteProfile = { viewModel.deleteProfile(it) },
            onCreateNewProfile = { showNewProfileSheet = true },
            onShowScienceInfo = { showScienceDialog = true }
        )

        if (showNewProfileSheet) {
            NewExperimentProfileSheet(
                existingProfiles = state.profiles,
                onDismiss = { showNewProfileSheet = false },
                onCreateAndOpen = { title, type ->
                    showNewProfileSheet = false
                    viewModel.createAndOpenProfile(rawTitle = title, type = type)
                }
            )
        }
    } else {
        // Intercept Android system Back inside the focused workspace to return to Archive
        BackHandler {
            viewModel.closeActiveProfile()
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column(
                            modifier = Modifier
                                .clickable {
                                    renameInput = state.activeProfileTitle
                                    showRenameDialog = true
                                }
                                .padding(vertical = 2.dp)
                                .testTag("workspace_title_rename_trigger")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = state.activeProfileTitle.ifBlank { state.activeProfileType.defaultNamePrefix },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Rename profile",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = state.activeProfileType.displayTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { viewModel.closeActiveProfile() },
                            modifier = Modifier.testTag("adsorption_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to profiles")
                        }
                    },
                    actions = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { viewModel.saveCurrentProfileNow() },
                                modifier = Modifier.testTag("adsorption_save_profile_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Save,
                                    contentDescription = "Save profile"
                                )
                            }
                            IconButton(
                                onClick = {
                                    // TODO: Connect audio guide for Adsorption & Release Lab
                                },
                                modifier = Modifier.testTag("adsorption_audio_guide_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.HelpOutline,
                                    contentDescription = "Audio Guide"
                                )
                            }
                            IconButton(
                                onClick = {
                                    // TODO: Connect science info dialog/sheet for Adsorption & Release Lab
                                    showScienceDialog = true
                                },
                                modifier = Modifier.testTag("adsorption_science_info_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = "Science Behind Adsorption & Release Lab"
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            containerColor = BackgroundLight
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.TopCenter
            ) {
                when (state.activeProfileType) {
                    ExperimentProfileType.ADSORPTION_KINETICS,
                    ExperimentProfileType.ADSORPTION_ISOTHERM -> AdsorptionDegradationTab(
                        state = state,
                        viewModel = viewModel,
                        onOpenInLabSheet = handleOpenInLabSheet,
                        onExportXlsx = handleExportXlsx,
                        onExportText = handleExportText,
                        onCopyText = handleCopyText,
                        modifier = Modifier.widthIn(max = 680.dp)
                    )
                    ExperimentProfileType.DRUG_LOADING -> DrugLoadingWorkspace(
                        state = state,
                        viewModel = viewModel,
                        onCreateReleaseProfileFromM0 = { viewModel.createDrugReleaseProfileFromActiveLoading() },
                        onOpenInLabSheet = handleOpenInLabSheet,
                        onExportXlsx = handleExportXlsx,
                        onExportText = handleExportText,
                        onCopyText = handleCopyText,
                        modifier = Modifier.widthIn(max = 680.dp)
                    )
                    ExperimentProfileType.DRUG_RELEASE -> DrugReleaseWorkspace(
                        state = state,
                        viewModel = viewModel,
                        onOpenInLabSheet = handleOpenInLabSheet,
                        onExportXlsx = handleExportXlsx,
                        onExportText = handleExportText,
                        onCopyText = handleCopyText,
                        modifier = Modifier.widthIn(max = 680.dp)
                    )
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = {
                Text(
                    text = "Rename Profile",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Profile Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_profile_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameActiveProfile(renameInput)
                        showRenameDialog = false
                    },
                    enabled = renameInput.isNotBlank()
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showScienceDialog) {
        AlertDialog(
            onDismissRequest = { showScienceDialog = false },
            title = {
                Text(
                    text = "Adsorption & Release Kinetics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "• Removal % = ((C₀ − Cₜ) / C₀) × 100\n• Capacity qₜ = ((C₀ − Cₜ) · V(L)) / m(g) [mg/g]",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                    Text(
                        text = "• Photocatalysis PFO Decay: ln(C₀/Cₜ) = kₐₚₚ · t, t₁/₂ = ln(2)/kₐₚₚ\n• Ho & McKay PSO: t/qₜ = 1/(k₂qₑ²) + t/qₑ\n• Lagergren PFO: ln(qₑ − qₜ) = ln(qₑ) − k₁t",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• Langmuir: Cₑ/qₑ = 1/(qₘₐₓKₗ) + Cₑ/qₘₐₓ with separation factor Rₗ = 1/(1 + KₗC₀,max)\n• Freundlich: ln(qₑ) = ln(Kꜰ) + (1/n)ln(Cₑ)",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• Drug Loading: EE% = (m_loaded / m_initial) × 100, DL% = (m_loaded / (m_carrier + m_loaded)) × 100\n• Cumulative Release (replacement-corrected): Qᵢ = Cᵢ·V_total + V_sample·∑Cⱼ, Fᵢ = (Qᵢ/M₀)×100\n• Release Models: Zero-Order, First-Order, Higuchi (√t), Korsmeyer–Peppas (Ritger–Peppas n)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showScienceDialog = false }) {
                    Text("Got it")
                }
            }
        )
    }
}

@Composable
private fun AdsorptionDegradationTab(
    state: AdsorptionReleaseUiState,
    viewModel: AdsorptionReleaseViewModel,
    onOpenInLabSheet: () -> Unit,
    onExportXlsx: () -> Unit,
    onExportText: () -> Unit,
    onCopyText: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Inline notice / error banner
        if (state.noticeMessage != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.noticeMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.clearNotices() }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss notice",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        if (state.errorMessage != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Reusable Collapsible Input Mode & Calibration Card
        item {
            CalibrationInputCard(
                calibration = state.calibration,
                isExpanded = state.isCalibrationCardExpanded,
                savedCurves = state.savedCurves,
                onToggleExpanded = { viewModel.toggleCalibrationCardExpanded() },
                onModeChanged = { viewModel.setInputMode(it) },
                onRefreshSavedCurves = { viewModel.refreshSavedCurves() },
                onSelectSavedCurve = { viewModel.applySavedCurve(it) },
                onClearCurveBadge = { viewModel.clearLoadedCurveBadge() },
                onSlopeChange = { viewModel.setCalibrationSlope(it) },
                onInterceptChange = { viewModel.setCalibrationIntercept(it) },
                onDefaultDfChange = { viewModel.setDefaultDilutionFactor(it) }
            )
        }

        // Experiment Setup Card (dedicated workspace — no nested sub-mode toggle)
        item {
            ExperimentSetupCard(
                state = state,
                viewModel = viewModel
            )
        }

        // Data Points Entry Card
        item {
            DataPointsEntryCard(
                state = state,
                viewModel = viewModel
            )
        }

        // Visual Results, Chart & Model Comparison Cards
        item {
            AdsorptionResultsSection(
                state = state,
                onSelectKineticsChartView = { viewModel.setKineticsChartView(it) },
                onSelectIsothermChartView = { viewModel.setIsothermChartView(it) },
                onLoadExample = { viewModel.loadExampleData() },
                onOpenInLabSheet = onOpenInLabSheet,
                onExportXlsx = onExportXlsx,
                onExportText = onExportText,
                onCopyText = onCopyText
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
internal fun <T> InlineUnitDropdownBadge(
    label: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    testTag: String = ""
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = PrimaryPurple.copy(alpha = 0.10f),
            modifier = Modifier
                .padding(end = 6.dp)
                .clickable { expanded = true }
                .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
        ) {
            Row(
                modifier = Modifier.padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPurple,
                    maxLines = 1,
                    softWrap = false
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Select unit",
                    tint = PrimaryPurple,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(optionLabel(opt)) },
                    onClick = {
                        expanded = false
                        onSelect(opt)
                    }
                )
            }
        }
    }
}

@Composable
private fun ExperimentSetupCard(
    state: AdsorptionReleaseUiState,
    viewModel: AdsorptionReleaseViewModel
) {
    val isKinetics = state.subMode == AdsorptionSubMode.KINETICS_DEGRADATION

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_experiment_setup"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row with Example & Clear aligned cleanly like Calibration Curve
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Science,
                    contentDescription = null,
                    tint = PrimaryPurple,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Experiment Setup",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPurple,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { viewModel.loadExampleData() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("btn_adsorption_example")
                ) {
                    Text("Example", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                TextButton(
                    onClick = { viewModel.clearActiveData() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("btn_adsorption_clear")
                ) {
                    Text(
                        text = "Clear",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Balanced 2-column Row 1: Volume (mL) | Mass with inline unit badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.volumeMlInput,
                    onValueChange = { viewModel.setVolumeMl(it) },
                    label = { Text("Volume (mL)", maxLines = 1, softWrap = false) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_volume_ml")
                )
                OutlinedTextField(
                    value = state.massInput,
                    onValueChange = { viewModel.setMass(it) },
                    label = { Text("Mass (${state.massUnit.symbol})", maxLines = 1, softWrap = false) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    trailingIcon = {
                        InlineUnitDropdownBadge(
                            label = state.massUnit.symbol,
                            options = MassUnit.entries,
                            optionLabel = { it.symbol },
                            onSelect = { viewModel.setMassUnit(it) },
                            testTag = "unit_mass_dropdown"
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_mass")
                )
            }

            if (isKinetics) {
                // Balanced 2-column Row 2: Initial C0/A0 with inline Conc. unit badge | Time Unit (or A0 DF)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.c0Input,
                        onValueChange = { viewModel.setC0Input(it) },
                        label = {
                            Text(
                                text = if (state.calibration.isAbsorbanceMode) "Initial A₀" else "Initial C₀",
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        trailingIcon = if (!state.calibration.isAbsorbanceMode) {
                            {
                                InlineUnitDropdownBadge(
                                    label = if (state.concUnit == ConcUnit.MG_PER_L) "ppm" else "µg/mL",
                                    options = ConcUnit.entries,
                                    optionLabel = { it.displayLabel },
                                    onSelect = { viewModel.setConcUnit(it) },
                                    testTag = "unit_conc_dropdown"
                                )
                            }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_c0")
                    )

                    if (state.calibration.isAbsorbanceMode) {
                        OutlinedTextField(
                            value = state.c0DfOverrideInput,
                            onValueChange = { viewModel.setC0DfOverride(it) },
                            label = { Text("A₀ DF", maxLines = 1, softWrap = false) },
                            placeholder = { Text(state.calibration.defaultDfInput) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        CompactUnitChipSelector(
                            title = "Time Unit",
                            label = state.timeUnit.symbol,
                            options = TimeUnit.entries,
                            optionLabel = { it.symbol },
                            onSelect = { viewModel.setTimeUnit(it) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // In Absorbance mode, place compact Conc. & Time unit selectors in a clean 2-col row
                if (state.calibration.isAbsorbanceMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactUnitChipSelector(
                            title = "Conc. Unit",
                            label = state.concUnit.symbol,
                            options = ConcUnit.entries,
                            optionLabel = { it.displayLabel },
                            onSelect = { viewModel.setConcUnit(it) },
                            modifier = Modifier.weight(1f)
                        )
                        CompactUnitChipSelector(
                            title = "Time Unit",
                            label = state.timeUnit.symbol,
                            options = TimeUnit.entries,
                            optionLabel = { it.symbol },
                            onSelect = { viewModel.setTimeUnit(it) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (state.resolvedC0 != null) {
                        Text(
                            text = "Resolved C₀ = ${AdsorptionMathEngine.formatValue(state.resolvedC0, 3)} ${state.concUnit.symbol}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = PrimaryPurple
                        )
                    }
                }
            } else {
                // Isotherm: clean single row for Concentration Unit chip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Concentration Unit",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    InlineUnitDropdownBadge(
                        label = state.concUnit.displayLabel,
                        options = ConcUnit.entries,
                        optionLabel = { it.displayLabel },
                        onSelect = { viewModel.setConcUnit(it) },
                        testTag = "unit_conc_dropdown"
                    )
                }
            }
        }
    }
}

@Composable
internal fun <T> CompactUnitChipSelector(
    title: String,
    label: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = BackgroundLight,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryPurple,
                        maxLines = 1
                    )
                }
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Choose $title",
                    tint = PrimaryPurple
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(optionLabel(opt)) },
                    onClick = {
                        expanded = false
                        onSelect(opt)
                    }
                )
            }
        }
    }
}

@Composable
private fun DataPointsEntryCard(
    state: AdsorptionReleaseUiState,
    viewModel: AdsorptionReleaseViewModel
) {
    val isKinetics = state.subMode == AdsorptionSubMode.KINETICS_DEGRADATION
    val absMode = state.calibration.isAbsorbanceMode
    var editingKineticRow by remember { mutableStateOf<KineticRowInput?>(null) }
    var editingIsothermRow by remember { mutableStateOf<IsothermRowInput?>(null) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_data_points"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.TableChart,
                    contentDescription = null,
                    tint = PrimaryPurple,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isKinetics) {
                        "Data Points (${state.kineticRows.size})"
                    } else {
                        "Isotherm Points (${state.isothermRows.size})"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPurple,
                    modifier = Modifier.weight(1f)
                )
            }

            // Quick-add input row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isKinetics) {
                    OutlinedTextField(
                        value = state.newKineticTime,
                        onValueChange = { viewModel.setNewKineticTime(it) },
                        label = { Text("t (${state.timeUnit.symbol})", maxLines = 1, softWrap = false) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("input_new_kinetic_time")
                    )
                    OutlinedTextField(
                        value = state.newKineticMeasured,
                        onValueChange = { viewModel.setNewKineticMeasured(it) },
                        label = { Text(if (absMode) "Aₜ" else "Cₜ", maxLines = 1, softWrap = false) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_new_kinetic_measured")
                    )
                    if (absMode) {
                        OutlinedTextField(
                            value = state.newKineticDf,
                            onValueChange = { viewModel.setNewKineticDf(it) },
                            label = { Text("DF", maxLines = 1, softWrap = false) },
                            placeholder = { Text(state.calibration.defaultDfInput) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    FilledIconButton(
                        onClick = { viewModel.addKineticRowFromInputs() },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = PrimaryPurple,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("btn_add_kinetic_row")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add kinetic point")
                    }
                } else {
                    OutlinedTextField(
                        value = state.newIsothermC0,
                        onValueChange = { viewModel.setNewIsothermC0(it) },
                        label = { Text("C₀", maxLines = 1, softWrap = false) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("input_new_isotherm_c0")
                    )
                    OutlinedTextField(
                        value = state.newIsothermMeasured,
                        onValueChange = { viewModel.setNewIsothermMeasured(it) },
                        label = { Text(if (absMode) "Aₑ" else "Cₑ", maxLines = 1, softWrap = false) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_new_isotherm_measured")
                    )
                    if (absMode) {
                        OutlinedTextField(
                            value = state.newIsothermDf,
                            onValueChange = { viewModel.setNewIsothermDf(it) },
                            label = { Text("DF", maxLines = 1, softWrap = false) },
                            placeholder = { Text(state.calibration.defaultDfInput) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    FilledIconButton(
                        onClick = { viewModel.addIsothermRowFromInputs() },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = PrimaryPurple,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("btn_add_isotherm_row")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add isotherm point")
                    }
                }
            }

            // Slim Calibration-Curve-style rows (no repeated empty DF boxes!)
            if (isKinetics) {
                if (state.computedKineticRows.isEmpty()) {
                    Text(
                        text = "No time points yet. Add rows above or tap Example.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.computedKineticRows.forEachIndexed { idx, row ->
                            val inputRow = state.kineticRows.find { it.id == row.id }
                            val rawSummary = if (absMode) {
                                "Aₜ = ${AdsorptionMathEngine.formatValue(row.measuredValue, 3)}"
                            } else {
                                "Cₜ = ${AdsorptionMathEngine.formatValue(row.ct, 2)}"
                            }
                            SlimDataPointRow(
                                index = idx + 1,
                                primaryLine = "t = ${AdsorptionMathEngine.formatValue(row.time, 2)} ${state.timeUnit.symbol}  •  $rawSummary",
                                metricOne = "R = ${row.removalPercent?.let { "${AdsorptionMathEngine.formatValue(it, 1)}%" } ?: "—"}",
                                metricTwo = "qₜ = ${row.qtMgPerG?.let { AdsorptionMathEngine.formatValue(it, 2) } ?: "—"} mg/g",
                                dfUsed = row.dfUsed,
                                onEdit = { editingKineticRow = inputRow },
                                onDelete = { viewModel.deleteKineticRow(row.id) }
                            )
                        }
                    }
                }
            } else {
                if (state.computedIsothermRows.isEmpty()) {
                    Text(
                        text = "No isotherm points yet. Add rows above or tap Example.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.computedIsothermRows.forEachIndexed { idx, row ->
                            val inputRow = state.isothermRows.find { it.id == row.id }
                            val rawSummary = if (absMode) {
                                "Aₑ = ${AdsorptionMathEngine.formatValue(row.measuredValue, 3)}"
                            } else {
                                "Cₑ = ${AdsorptionMathEngine.formatValue(row.ce, 2)}"
                            }
                            SlimDataPointRow(
                                index = idx + 1,
                                primaryLine = "C₀ = ${AdsorptionMathEngine.formatValue(row.c0, 2)}  •  $rawSummary",
                                metricOne = "R = ${row.removalPercent?.let { "${AdsorptionMathEngine.formatValue(it, 1)}%" } ?: "—"}",
                                metricTwo = "qₑ = ${row.qeMgPerG?.let { AdsorptionMathEngine.formatValue(it, 2) } ?: "—"} mg/g",
                                dfUsed = row.dfUsed,
                                onEdit = { editingIsothermRow = inputRow },
                                onDelete = { viewModel.deleteIsothermRow(row.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    editingKineticRow?.let { row ->
        QuickEditRowDialog(
            title = "Edit Kinetic Point",
            firstLabel = "Time (${state.timeUnit.symbol})",
            firstInitial = row.timeInput,
            secondLabel = if (absMode) "Absorbance (Aₜ)" else "Conc. (Cₜ)",
            secondInitial = row.measuredInput,
            dfInitial = row.dfOverrideInput,
            defaultDfPlaceholder = state.calibration.defaultDfInput,
            onDismiss = { editingKineticRow = null },
            onSave = { t, m, df ->
                viewModel.updateKineticRow(row.id, t, m, df)
                editingKineticRow = null
            }
        )
    }

    editingIsothermRow?.let { row ->
        QuickEditRowDialog(
            title = "Edit Isotherm Point",
            firstLabel = "Initial C₀",
            firstInitial = row.c0Input,
            secondLabel = if (absMode) "Absorbance (Aₑ)" else "Equilibrium Cₑ",
            secondInitial = row.measuredCeOrAeInput,
            dfInitial = row.dfOverrideInput,
            defaultDfPlaceholder = state.calibration.defaultDfInput,
            onDismiss = { editingIsothermRow = null },
            onSave = { c0, m, df ->
                viewModel.updateIsothermRow(row.id, c0, m, df)
                editingIsothermRow = null
            }
        )
    }
}

@Composable
internal fun SlimDataPointRow(
    index: Int,
    primaryLine: String,
    metricOne: String,
    metricTwo: String,
    dfUsed: Double,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    warningNote: String? = null,
    isWarning: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isWarning) Color(0xFFE65100).copy(alpha = 0.08f) else BackgroundLight,
        border = BorderStroke(
            width = 1.dp,
            color = if (isWarning) Color(0xFFE65100).copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact point badge (#1, #2, ...)
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = PrimaryPurple.copy(alpha = 0.12f),
                modifier = Modifier.defaultMinSize(minWidth = 28.dp)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "#$index",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple,
                        fontSize = 11.sp
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = primaryLine,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (kotlin.math.abs(dfUsed - 1.0) > 1e-6) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = PrimaryPurple.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "DF ${AdsorptionMathEngine.formatValue(dfUsed, 2)}×",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryPurple,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = metricOne,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = Color(0xFF2E7D32),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = metricTwo,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = Color(0xFFE65100),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                if (warningNote != null) {
                    Text(
                        text = warningNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE65100),
                        fontSize = 10.sp
                    )
                }
            }

            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit point #$index",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete point #$index",
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun QuickEditRowDialog(
    title: String,
    firstLabel: String,
    firstInitial: String,
    secondLabel: String,
    secondInitial: String,
    dfInitial: String,
    defaultDfPlaceholder: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var first by remember(firstInitial) { mutableStateOf(firstInitial) }
    var second by remember(secondInitial) { mutableStateOf(secondInitial) }
    var df by remember(dfInitial) { mutableStateOf(dfInitial) }

    val canSave = first.toDoubleOrNull() != null &&
        second.toDoubleOrNull() != null &&
        (df.isBlank() || (df.toDoubleOrNull()?.let { it > 0.0 } == true))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = first,
                    onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d*$"))) first = it },
                    label = { Text(firstLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = second,
                    onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d*$"))) second = it },
                    label = { Text(secondLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = df,
                    onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d*$"))) df = it },
                    label = { Text("Dilution Factor (DF)") },
                    placeholder = { Text(defaultDfPlaceholder.ifBlank { "1.0" }) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(first, second, df) },
                enabled = canSave
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Clean placeholder composable for Tab 2 ("Drug Loading & Release") — ready to be expanded next.
 */
@Composable
fun DrugLoadingReleasePlaceholderTab(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PrimaryPurple.copy(alpha = 0.12f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Medication,
                        contentDescription = null,
                        tint = PrimaryPurple,
                        modifier = Modifier
                            .padding(14.dp)
                            .size(32.dp)
                    )
                }
                Text(
                    text = "Drug Loading & Release",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPurple
                )
                Text(
                    text = "Encapsulation Efficiency (EE%), Loading Capacity (LC%), and release kinetics fitting (Zero-Order, First-Order, Higuchi, Korsmeyer–Peppas) will live here next.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = BackgroundLight
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Biotech,
                            contentDescription = null,
                            tint = PrimaryPurple,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Shared Calibration Module Ready",
                            style = MaterialTheme.typography.labelMedium,
                            color = PrimaryPurple,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
