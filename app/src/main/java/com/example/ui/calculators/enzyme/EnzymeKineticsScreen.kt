package com.example.ui.calculators.enzyme

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark

val EnzymeScienceInfoSections: List<Pair<String, String>> = listOf(
    "Michaelis–Menten, Hill & Haldane" to
        "Fitting directly in raw (v₀, [S]) space avoids Lineweaver–Burk low-[S] error distortion. Hill nH > 1 indicates positive cooperativity; Haldane captures high-substrate inhibition with [S]opt = √(Km·Ksi).",
    "Turnover Number & Efficiency" to
        "When total enzyme concentration [E]t and molar velocity units are provided, kcat = Vmax / [E]t (s⁻¹) measures turnover rate per active site and kcat/Km (M⁻¹·s⁻¹) measures catalytic efficiency toward the ~10⁸ M⁻¹·s⁻¹ diffusion limit.",
    "AICc Model Comparison" to
        "AICc penalizes the extra parameter in Hill and Haldane models when the sample size N is small, highlighting the most parsimonious mechanistic description.",
    "Inhibition & Cheng–Prusoff" to
        "Inhibition Lab diagnoses Competitive, Non-Competitive, Uncompetitive, and Mixed mechanisms from NLLS slope (α) and intercept (α′) ratios. IC50 ⇌ Ki applies exact Cheng–Prusoff and optional Copeland/Morrison tight-binding (−[E]t/2) corrections."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnzymeKineticsScreen(
    viewModel: EnzymeKineticsViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearStatusMessage()
        }
    }

    val activeAssay = uiState.activeAssay
    if (activeAssay == null) {
        EnzymeAssaysListScreen(
            assays = uiState.assays,
            onBack = onBack,
            onSelectAssay = { viewModel.openAssay(it.id) },
            onCreateAssay = { title, sub, inh, notes -> viewModel.createAssay(title, sub, inh, notes) },
            onUpdateMetadata = { id, title, sub, inh, notes -> viewModel.updateAssayMetadata(id, title, sub, inh, notes) },
            onDeleteAssay = { viewModel.deleteAssay(it) }
        )
        return
    }

    BackHandler { viewModel.closeEditor() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Enzyme Kinetics",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Michaelis–Menten, Hill, Inhibition & IC50",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { viewModel.closeEditor() },
                        modifier = Modifier.testTag("enzyme_editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to saved assays", tint = TextDark)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val report = viewModel.buildShareText()
                            if (report.isNullOrBlank()) {
                                Toast.makeText(context, "No assay data to export yet", Toast.LENGTH_SHORT).show()
                            } else {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "${activeAssay.title} — ${uiState.activeTab.title}")
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Export Enzyme Kinetics Report"))
                            }
                        },
                        modifier = Modifier.testTag("enzyme_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share report", tint = TextDark)
                    }
                    // TODO: Connect audio guide for Enzyme Kinetics
                    IconButton(
                        onClick = { showAudioGuideSheet = true },
                        modifier = Modifier.testTag("enzyme_help_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = "Audio guide", tint = TextDark)
                    }
                    // TODO: Connect science info dialog/sheet for Enzyme Kinetics
                    IconButton(
                        onClick = { showScienceSheet = true },
                        modifier = Modifier.testTag("enzyme_info_button")
                    ) {
                        Icon(Icons.Outlined.ErrorOutline, contentDescription = "Science info", tint = TextDark)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White,
                    scrolledContainerColor = Color.White
                )
            )
        },
        containerColor = BackgroundLight
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = uiState.activeTab.ordinal,
                containerColor = Color.White,
                contentColor = PrimaryPurple
            ) {
                EnzymeTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (uiState.activeTab == tab) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("enzyme_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (uiState.activeTab) {
                EnzymeTab.MM_HILL_FIT -> EnzymeMmHillTab(
                    assay = activeAssay,
                    fitSuite = uiState.fitSuite,
                    isFitting = uiState.isFitting,
                    chartView = uiState.chartView,
                    plottedModels = uiState.plottedModels,
                    selectedModelType = uiState.selectedModelType,
                    onSetSubstrateUnit = { viewModel.setSubstrateUnit(it) },
                    onSetVelocityUnit = { viewModel.setVelocityUnit(it) },
                    onUpdateEnzymeConc = { viewModel.updateEnzymeConc(it) },
                    onSetEnzymeConcUnit = { viewModel.setEnzymeConcUnit(it) },
                    onLoadSample = { viewModel.loadSample(it) },
                    onImportCsv = { viewModel.importCsvText(it) },
                    onClearRows = { viewModel.clearRows() },
                    onSortByS = { viewModel.sortRowsByS() },
                    onAddRow = { viewModel.addRow() },
                    onUpdateRow = { id, s, v -> viewModel.updateRow(id, s, v) },
                    onDeleteRow = { viewModel.deleteRow(it) },
                    onReFitAll = { viewModel.runFit(force = true) },
                    onSelectChartView = { viewModel.setChartView(it) },
                    onTogglePlottedModel = { viewModel.togglePlottedModel(it) },
                    onSelectModel = { viewModel.selectModel(it) },
                    onUseKmInIc50Tab = { viewModel.handoffKmToIc50Tab() }
                )

                EnzymeTab.INHIBITION_LAB -> EnzymeInhibitionTab(
                    assay = activeAssay,
                    fitSuite = uiState.fitSuite,
                    chartMode = uiState.inhibitionChartMode,
                    inhibitionResult = uiState.inhibitionResult,
                    inhibitionError = uiState.inhibitionError,
                    isFitting = uiState.isFittingInhibition,
                    onSelectChartMode = { viewModel.setInhibitionChartMode(it) },
                    onUpdateInhibitorConc = { viewModel.updateInhibitorConc(it) },
                    onSetInhibitorConcUnit = { viewModel.setInhibitorConcUnit(it) },
                    onLoadSample = { viewModel.loadInhibitionSample(it) },
                    onImportCsv = { viewModel.importInhibitedCsvText(it) },
                    onClearRows = { viewModel.clearInhibitedRows() },
                    onSortByS = { viewModel.sortInhibitedRowsByS() },
                    onAddRow = { viewModel.addInhibitedRow() },
                    onUpdateRow = { id, s, v -> viewModel.updateInhibitedRow(id, s, v) },
                    onDeleteRow = { viewModel.deleteInhibitedRow(it) },
                    onReFit = { viewModel.runInhibitionFit(force = true) },
                    onSendKiAndKmToIc50 = { viewModel.sendKiAndKmToIc50Tab() }
                )

                EnzymeTab.IC50_KI -> EnzymeIc50KiTab(
                    direction = uiState.ic50Direction,
                    mechanism = uiState.ic50Mechanism,
                    inputText = uiState.ic50InputText,
                    primaryUnit = uiState.ic50PrimaryUnit,
                    substrateText = uiState.ic50SubstrateText,
                    substrateUnit = uiState.ic50SubstrateUnit,
                    kmText = uiState.ic50KmText,
                    kmUnit = uiState.ic50KmUnit,
                    mixedAlphaText = uiState.ic50MixedAlphaText,
                    tightBindingEnabled = uiState.ic50TightBindingEnabled,
                    enzymeText = uiState.ic50EnzymeText,
                    enzymeUnit = uiState.ic50EnzymeUnit,
                    result = uiState.ic50Result,
                    onSetDirection = { viewModel.setIc50Direction(it) },
                    onSetMechanism = { viewModel.setIc50Mechanism(it) },
                    onUpdateInput = { viewModel.updateIc50Input(it) },
                    onSetPrimaryUnit = { viewModel.setIc50PrimaryUnit(it) },
                    onUpdateSubstrate = { viewModel.updateIc50Substrate(it) },
                    onSetSubstrateUnit = { viewModel.setIc50SubstrateUnit(it) },
                    onUpdateKm = { viewModel.updateIc50Km(it) },
                    onSetKmUnit = { viewModel.setIc50KmUnit(it) },
                    onUpdateMixedAlpha = { viewModel.updateIc50MixedAlpha(it) },
                    onSetTightBinding = { viewModel.setIc50TightBinding(it) },
                    onUpdateEnzymeConc = { viewModel.updateIc50EnzymeConc(it) },
                    onSetEnzymeUnit = { viewModel.setIc50EnzymeUnit(it) }
                )
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Enzyme Kinetics",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple,
            title = "Audio Guide — Enzyme Kinetics",
            subtitle = "Voice walkthrough covering Michaelis–Menten, Hill cooperativity, inhibition & IC50 ⇌ Ki"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Enzyme Kinetics",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = EnzymeScienceInfoSections
        )
    }
}
