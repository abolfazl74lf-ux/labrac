package com.example.ui.calculators.physical.kinetics

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.example.ui.calculators.labtape.SmartLabTapeModeBanner
import com.example.ui.calculators.labtape.SmartLabTapeReturnBar
import com.example.ui.calculators.labtape.SmartLabTapeTopBarBadge
import com.example.ui.calculators.labtape.TapeOutputOption
import com.example.ui.calculators.labtape.returnTapeImportResult
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import kotlinx.coroutines.launch

/**
 * Screen 2 of the Chemical Kinetics & Model Fitter suite.
 * Uses the exact "Lab Pomodoro" TopAppBar typography and 3-tab structure:
 * Tab 1: Data (complete in Step 1)
 * Tab 2: Fit & AIC (placeholder ready for Step 3)
 * Tab 3: Half-Life (placeholder ready for Step 4)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KineticsModelFitterScreen(
    viewModel: KineticExperimentsViewModel,
    experimentId: String,
    onBack: () -> Unit,
    onOpenArrhenius: () -> Unit = {},
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((String, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(context, experimentId) {
        viewModel.initialize(context)
        if (viewModel.activeExperimentId.value != experimentId) {
            viewModel.openExperiment(experimentId)
        }
    }

    BackHandler(onBack = onBack)

    val experiment by viewModel.activeExperiment.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val fitResult by viewModel.fitResult.collectAsStateWithLifecycle()
    val isFitting by viewModel.isFitting.collectAsStateWithLifecycle()
    val sortMetric by viewModel.sortMetric.collectAsStateWithLifecycle()
    val chartMode by viewModel.chartMode.collectAsStateWithLifecycle()
    val overlayModels by viewModel.overlayModels.collectAsStateWithLifecycle()
    val selectedModelForInspection by viewModel.selectedModelForInspection.collectAsStateWithLifecycle()

    LaunchedEffect(selectedTab, experiment?.id) {
        if (selectedTab == 1 && experiment != null) {
            viewModel.ensureFittedForActiveExperiment()
        }
    }

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var showPasteCsvDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val tabs = listOf("Data", "Fit & AIC", "Half-Life")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Kinetics Model Fitter",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "12-Model Fitting, AIC & Half-Life",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("kinetics_fitter_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (importMode) {
                            SmartLabTapeTopBarBadge(modifier = Modifier.padding(end = 2.dp))
                        }
                        IconButton(
                            onClick = {
                                val currentExp = experiment
                                val success = fitResult as? KineticFitSuiteResult.Success
                                if (currentExp == null || success == null) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Fit the dataset on Tab 2 first to export the report.")
                                    }
                                } else {
                                    val selectedModel = success.modelsRankedByAicc
                                        .find { it.modelType == selectedModelForInspection }
                                        ?: success.bestModel
                                    if (selectedModel != null) {
                                        val report = buildKineticShareReport(currentExp, success, selectedModel)
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "Kinetics Report — ${currentExp.name}")
                                            putExtra(Intent.EXTRA_TEXT, report)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(sendIntent, "Share Kinetics Report & CSV"))
                                        }.onFailure {
                                            scope.launch { snackbarHostState.showSnackbar("No sharing app available.") }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.testTag("kinetics_fitter_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share Summary"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Kinetics Model Fitter
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("kinetics_fitter_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Kinetics Model Fitter
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("kinetics_fitter_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Info"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            if (importMode) {
                val success = fitResult as? KineticFitSuiteResult.Success
                val model = success?.let { s ->
                    s.modelsRankedByAicc.find { it.modelType == selectedModelForInspection } ?: s.bestModel
                }
                val timeUnitLabel = experiment?.timeUnit?.label ?: "min"
                val options = remember(model, timeUnitLabel) {
                    if (model == null) emptyList()
                    else buildList {
                        model.parameters.forEach { param ->
                            if (param.value.isFinite()) {
                                add(
                                    TapeOutputOption(
                                        label = "${param.symbol} (${model.modelType.shortName})",
                                        expression = "${model.modelType.shortName} ${param.name}",
                                        value = param.value,
                                        unit = param.unit.ifBlank { "none" }
                                    )
                                )
                            }
                        }
                        model.halfLife?.takeIf { it.isFinite() }?.let { hl ->
                            add(TapeOutputOption("t₁/₂", "${model.modelType.shortName} half-life", hl, timeUnitLabel))
                        }
                        model.t90?.takeIf { it.isFinite() }?.let { t90 ->
                            add(TapeOutputOption("t₉₀%", "${model.modelType.shortName} t90%", t90, timeUnitLabel))
                        }
                        if (model.rSquared.isFinite()) {
                            add(TapeOutputOption("R²", "${model.modelType.shortName} fit R²", model.rSquared, "none"))
                        }
                    }
                }
                SmartLabTapeReturnBar(
                    options = options,
                    selectionKey = "${model?.modelType}_${experiment?.id}",
                    emptyHint = "Fit dataset on Tab 2 to select k, t₁/₂, or R²",
                    onReturn = { opt ->
                        returnTapeImportResult(navController, onSendToTape, opt.toImportResult())
                    }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = BackgroundLight
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (importMode) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        SmartLabTapeModeBanner(
                            hint = "Fit your kinetic dataset on Fit & AIC, then choose a rate constant, t₁/₂, or R² below to return to Tape."
                        )
                    }
                }
            }
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { viewModel.selectTab(index) },
                        text = {
                            Text(
                                text = title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("kinetics_fitter_tab_$index")
                    )
                }
            }

            val current = experiment
            if (current == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Experiment not found. Return to Kinetic Experiments to create or select one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                when (selectedTab) {
                    0 -> KineticDataEntryTab(
                        experiment = current,
                        onNameChange = viewModel::updateActiveName,
                        onModeChange = viewModel::updateActiveMode,
                        onTimeUnitChange = viewModel::updateActiveTimeUnit,
                        onYUnitChange = viewModel::updateActiveYUnit,
                        onTempTextChange = viewModel::updateActiveTempText,
                        onTempUnitChange = viewModel::updateActiveTempUnit,
                        onLoadSample = { sample ->
                            viewModel.loadSampleIntoActive(sample)
                            scope.launch {
                                snackbarHostState.showSnackbar("Loaded ${sample.experimentName}")
                            }
                        },
                        onRequestPasteCsv = { showPasteCsvDialog = true },
                        onRequestClear = {
                            if (current.points.any { it.timeText.isNotBlank() || it.valueText.isNotBlank() }) {
                                showClearConfirmDialog = true
                            } else {
                                viewModel.clearActivePoints()
                            }
                        },
                        onAddRow = viewModel::addRow,
                        onUpdateRowTime = viewModel::updateRowTime,
                        onUpdateRowValue = viewModel::updateRowValue,
                        onRemoveRow = viewModel::removeRow,
                        onToggleAutoSort = viewModel::toggleAutoSort,
                        onSortNow = {
                            viewModel.sortActiveByTimeAscending()
                            scope.launch {
                                snackbarHostState.showSnackbar("Sorted points by ascending time")
                            }
                        },
                        onProceedToFit = {
                            viewModel.prepareForFitting()
                        }
                    )

                    1 -> KineticFitComparisonTab(
                        experiment = current,
                        fitResult = fitResult,
                        isFitting = isFitting,
                        sortMetric = sortMetric,
                        chartMode = chartMode,
                        overlayModels = overlayModels,
                        onRefitAll = viewModel::fitActiveExperiment,
                        onSelectSortMetric = viewModel::setSortMetric,
                        onSelectChartMode = viewModel::setChartMode,
                        onToggleOverlayModel = { modelType ->
                            val allowed = viewModel.toggleOverlayModel(modelType)
                            if (!allowed) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Up to 4 curves can be overlaid at once.")
                                }
                            }
                        },
                        onInspectModel = { modelType ->
                            viewModel.inspectModelHalfLife(modelType)
                        },
                        onBackToData = { viewModel.selectTab(0) }
                    )

                    else -> KineticHalfLifeTab(
                        experiment = current,
                        fitResult = fitResult,
                        selectedModelType = selectedModelForInspection,
                        onSelectModel = { modelType ->
                            viewModel.inspectModelHalfLife(modelType)
                        },
                        onUpdateTempText = viewModel::updateActiveTempText,
                        onOpenFitTab = {
                            viewModel.selectTab(1)
                            viewModel.ensureFittedForActiveExperiment()
                        },
                        onSendToArrhenius = {
                            onOpenArrhenius()
                        },
                        onShowMessage = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    )
                }
            }
        }
    }

    if (showPasteCsvDialog) {
        PasteCsvKineticDialog(
            onDismiss = { showPasteCsvDialog = false },
            onImport = { rawCsv, replaceExisting ->
                val result = viewModel.applyCsvToActive(rawCsv, replaceExisting)
                showPasteCsvDialog = false
                scope.launch {
                    if (result.points.isEmpty()) {
                        snackbarHostState.showSnackbar("No valid numeric (t, Y) pairs found.")
                    } else {
                        val skippedNote = if (result.skippedLines > 0) {
                            " (${result.skippedLines} header/invalid line${if (result.skippedLines == 1) "" else "s"} skipped)"
                        } else {
                            ""
                        }
                        snackbarHostState.showSnackbar("Imported ${result.points.size} points$skippedNote")
                    }
                }
            }
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = {
                Text(
                    text = "Clear Dataset Points?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text("Remove all (t, Y) rows from \"${experiment?.name.orEmpty()}\"? Experiment metadata and units will be kept.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearActivePoints()
                        showClearConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_clear_kinetic_points_button")
                ) {
                    Text("Clear", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Kinetics Model Fitter",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for dataset entry, model fitting & AIC ranking coming soon"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Kinetics Model Fitter",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = KineticScienceInfoSections
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun KineticDataEntryTab(
    experiment: KineticExperiment,
    onNameChange: (String) -> Unit,
    onModeChange: (KineticDataMode) -> Unit,
    onTimeUnitChange: (KineticTimeUnit) -> Unit,
    onYUnitChange: (KineticYUnit) -> Unit,
    onTempTextChange: (String) -> Unit,
    onTempUnitChange: (KineticTempUnit) -> Unit,
    onLoadSample: (KineticSampleDataset) -> Unit,
    onRequestPasteCsv: () -> Unit,
    onRequestClear: () -> Unit,
    onAddRow: () -> Unit,
    onUpdateRowTime: (String, String) -> Unit,
    onUpdateRowValue: (String, String) -> Unit,
    onRemoveRow: (String) -> Unit,
    onToggleAutoSort: () -> Unit,
    onSortNow: () -> Unit,
    onProceedToFit: () -> Unit
) {
    var sampleMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Data Direction / Mode card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Data Direction / Mode",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        KineticDataMode.entries.forEach { mode ->
                            FilterChip(
                                selected = experiment.mode == mode,
                                onClick = { onModeChange(mode) },
                                label = {
                                    Text(
                                        text = mode.chipLabel,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                modifier = Modifier.testTag("kinetic_mode_chip_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = when (experiment.mode) {
                            KineticDataMode.DECAY -> "Decreasing species concentration C(t) or absorbance over time."
                            KineticDataMode.UPTAKE -> "Increasing adsorbed/sorbed uptake q(t) rising from 0 toward qₑ."
                            KineticDataMode.FRACTION -> "Normalized reaction conversion or release α(t) (0 → 1 or 0 → 100%)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Metadata & Units card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Experiment Metadata & Units",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )

                    OutlinedTextField(
                        value = experiment.name,
                        onValueChange = onNameChange,
                        label = { Text("Experiment Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kinetic_experiment_name_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CompactUnitDropdown(
                            label = "Time Unit",
                            selectedLabel = experiment.timeUnit.label,
                            options = KineticTimeUnit.entries.map { it to it.label },
                            onSelected = onTimeUnitChange,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("kinetic_time_unit_dropdown")
                        )
                        CompactUnitDropdown(
                            label = "Y Unit",
                            selectedLabel = experiment.yUnit.label,
                            options = KineticYUnit.entries.map { it to it.label },
                            onSelected = onYUnitChange,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("kinetic_y_unit_dropdown")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = experiment.tempText,
                            onValueChange = onTempTextChange,
                            label = { Text("Temperature T (Optional)") },
                            placeholder = { Text("e.g., 25") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("kinetic_temp_input")
                        )
                        CompactUnitDropdown(
                            label = "Unit",
                            selectedLabel = experiment.tempUnit.label,
                            options = KineticTempUnit.entries.map { it to it.label },
                            onSelected = onTempUnitChange,
                            modifier = Modifier
                                .width(104.dp)
                                .testTag("kinetic_temp_unit_dropdown")
                        )
                    }
                    Text(
                        text = "Adding temperature enables 1-click handoff to Arrhenius & Activation Energy in Step 4.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Quick Data Actions row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    OutlinedButton(
                        onClick = { sampleMenuExpanded = true },
                        modifier = Modifier.testTag("kinetic_load_sample_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Science,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Load Sample")
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = sampleMenuExpanded,
                        onDismissRequest = { sampleMenuExpanded = false }
                    ) {
                        KineticSamples.all.forEach { sample ->
                            DropdownMenuItem(
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = sample.menuLabel,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "${sample.pairs.size} pts · ${sample.tempText} ${sample.tempUnit.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    sampleMenuExpanded = false
                                    onLoadSample(sample)
                                },
                                modifier = Modifier.testTag("kinetic_sample_${sample.id}")
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onRequestPasteCsv,
                    modifier = Modifier.testTag("kinetic_paste_csv_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Paste CSV")
                }

                OutlinedButton(
                    onClick = onRequestClear,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("kinetic_clear_points_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Clear")
                }
            }

            // Editable (t, Y) Table card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Experimental Data Table (${experiment.validPointCount} valid pts)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                            Text(
                                text = "Auto-saves locally on every edit",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = onSortNow,
                            modifier = Modifier.testTag("kinetic_sort_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sort,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Sort ↑")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Auto-sort by ascending t",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextDark
                        )
                        Switch(
                            checked = experiment.autoSortByTime,
                            onCheckedChange = { onToggleAutoSort() },
                            modifier = Modifier.testTag("kinetic_auto_sort_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // Column Headers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "#",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(24.dp)
                        )
                        Text(
                            text = "t (${experiment.timeUnit.label})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${experiment.mode.yColumnHeader} (${experiment.yUnit.label})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(48.dp))
                    }

                    if (experiment.points.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BackgroundLight,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No data rows yet. Tap \"+ Add Row\", \"Load Sample\", or \"Paste CSV\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    } else {
                        experiment.points.forEachIndexed { index, point ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(24.dp)
                                )
                                OutlinedTextField(
                                    value = point.timeText,
                                    onValueChange = { onUpdateRowTime(point.id, it) },
                                    singleLine = true,
                                    placeholder = { Text("0.0") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("kinetic_row_t_$index")
                                )
                                OutlinedTextField(
                                    value = point.valueText,
                                    onValueChange = { onUpdateRowValue(point.id, it) },
                                    singleLine = true,
                                    placeholder = { Text("0.0") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("kinetic_row_y_$index")
                                )
                                IconButton(
                                    onClick = { onRemoveRow(point.id) },
                                    modifier = Modifier.testTag("kinetic_remove_row_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete row ${index + 1}",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onAddRow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kinetic_add_row_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Add Row")
                    }
                }
            }

            // Primary bottom CTA
            Button(
                onClick = onProceedToFit,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 14.dp, horizontal = 20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fit_12_kinetic_models_button")
            ) {
                Text(
                    text = "Fit 12 Kinetic Models",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> CompactUnitDropdown(
    label: String,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (value, optionLabel) ->
                DropdownMenuItem(
                    text = { Text(optionLabel) },
                    onClick = {
                        onSelected(value)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun KineticsTabPlaceholder(
    icon: ImageVector,
    title: String,
    message: String,
    detail: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(top = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PrimaryPurple.copy(alpha = 0.12f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = PrimaryPurple,
                        modifier = Modifier
                            .padding(12.dp)
                            .size(28.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryPurple,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun PasteCsvKineticDialog(
    onDismiss: () -> Unit,
    onImport: (rawCsv: String, replaceExisting: Boolean) -> Unit
) {
    var rawText by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(true) }

    val previewResult = remember(rawText) { parseCsvKineticPoints(rawText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Paste CSV / Table Data",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Paste two columns (time, value) separated by commas, tabs, semicolons, or spaces. Header lines are skipped automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    placeholder = { Text("time,abs\n0,1.20\n5,0.98\n10,0.80") },
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kinetic_paste_csv_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (rawText.isBlank()) {
                            "0 pairs detected"
                        } else {
                            "${previewResult.points.size} valid pairs · ${previewResult.skippedLines} skipped"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (previewResult.points.isNotEmpty()) PrimaryPurple else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = replaceExisting,
                        onClick = { replaceExisting = true },
                        label = { Text("Replace rows") }
                    )
                    FilterChip(
                        selected = !replaceExisting,
                        onClick = { replaceExisting = false },
                        label = { Text("Append") }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(rawText, replaceExisting) },
                enabled = previewResult.points.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.testTag("confirm_import_csv_button")
            ) {
                Text("Import", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
