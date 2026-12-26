package com.example.ui.calculators.isotherms

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.ScatterPlot
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.calculators.physical.thermal.IsothermToVanTHoffPayload
import com.example.ui.calculators.physical.thermal.ThermalKineticsBridge
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark

val IsothermScienceInfoSections: List<Pair<String, String>> = listOf(
    "Batch Equilibrium Mass Balance" to
        "Equilibrium adsorption capacity is computed directly from batch lab measurements via qe = (C₀ − Ce) · V / m, with removal efficiency R% = (C₀ − Ce) / C₀ × 100%.",
    "Non-Linear Fitting & AICc" to
        "Fitting isotherm models (Langmuir, Freundlich, Temkin, Dubinin–Radushkevich, Sips, Redlich–Peterson, Toth, Jovanovic) directly in non-linear (Ce, qe) space avoids linearization bias; AICc ranks models fairly across 2- and 3-parameter equations.",
    "Separation Factor & Thermodynamics" to
        "Langmuir separation factor RL = 1 / (1 + KL·C₀) classifies favorability, D–R mean free energy E_DR distinguishes physisorption from chemisorption, and dimensionless equilibrium constants feed directly into Van 't Hoff analysis."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IsothermFitterScreen(
    viewModel: IsothermViewModel,
    onBack: () -> Unit,
    onOpenVanTHoff: () -> Unit = {}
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

    val activeExp = uiState.activeExperiment
    if (activeExp == null) {
        IsothermListScreen(
            experiments = uiState.experiments,
            onBack = onBack,
            onSelectExperiment = { viewModel.openExperiment(it.id) },
            onCreateExperiment = { title, mode, temp, tUnit, notes ->
                viewModel.createExperiment(title, mode, temp, tUnit, notes)
            },
            onUpdateMetadata = { id, title, mode, temp, tUnit, notes ->
                viewModel.updateExperimentMetadata(id, title, mode, temp, tUnit, notes)
            },
            onDeleteExperiment = { viewModel.deleteExperiment(it) }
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
                            text = "Adsorption Isotherm Fitter",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "8-Model NLLS, AICc & Van 't Hoff",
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
                        modifier = Modifier.testTag("isotherm_editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to saved isotherms", tint = TextDark)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val suite = uiState.fitSuite
                            val converged = suite?.results?.filter { it.succeeded }.orEmpty()
                            val activeRes = converged.firstOrNull { it.model == uiState.selectedModelType } ?: suite?.bestModel
                            val langmuirRes = converged.firstOrNull { it.model == IsothermModelType.LANGMUIR }
                            val c0s = IsothermMath.computeSortedPoints(activeExp).mapNotNull { it.c0 }.filter { it > 0.0 }
                            val rlRes = langmuirRes?.rawParams?.get("KL")?.let { kL ->
                                IsothermThermoEngine.computeSeparationFactor(kL, c0s)
                            }
                            val thermoRes = suite?.let {
                                IsothermThermoEngine.computeStandardThermo(
                                    selectedResult = activeRes,
                                    langmuirResult = langmuirRes,
                                    concUnit = it.concUnit,
                                    tempK = it.temperatureK,
                                    molarMassGmol = it.molarMassGmol
                                )
                            }
                            val (subject, body) = IsothermThermoEngine.buildShareReport(
                                experiment = activeExp,
                                suite = suite,
                                selectedModel = uiState.selectedModelType,
                                rlResult = rlRes,
                                thermoResult = thermoRes
                            )
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, subject)
                                putExtra(Intent.EXTRA_TEXT, body)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Isotherm Report"))
                        },
                        modifier = Modifier.testTag("isotherm_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share isotherm report", tint = TextDark)
                    }
                    // TODO: Connect audio guide for Adsorption Isotherm Fitter
                    IconButton(
                        onClick = { showAudioGuideSheet = true },
                        modifier = Modifier.testTag("isotherm_help_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = "Audio guide", tint = TextDark)
                    }
                    // TODO: Connect science info dialog/sheet for Adsorption Isotherm Fitter
                    IconButton(
                        onClick = { showScienceSheet = true },
                        modifier = Modifier.testTag("isotherm_info_button")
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
                IsothermTab.entries.forEach { tab ->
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
                        modifier = Modifier.testTag("isotherm_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (uiState.activeTab) {
                IsothermTab.DATA -> IsothermDataTab(
                    experiment = activeExp,
                    onSetInputMode = { viewModel.setInputMode(it) },
                    onUpdateVolume = { viewModel.updateVolume(it) },
                    onSetVolumeUnit = { viewModel.setVolumeUnit(it) },
                    onUpdateMass = { viewModel.updateMass(it) },
                    onSetMassUnit = { viewModel.setMassUnit(it) },
                    onSetConcUnit = { viewModel.setConcUnit(it) },
                    onSetCapacityUnit = { viewModel.setCapacityUnit(it) },
                    onUpdateTemperature = { viewModel.updateTemperature(it) },
                    onSetTempUnit = { viewModel.setTempUnit(it) },
                    onApplyPreset = { viewModel.applyAdsorbatePreset(it) },
                    onUpdateMolarMass = { viewModel.updateMolarMass(it) },
                    onLoadSample = { viewModel.loadSample(it) },
                    onImportCsv = { viewModel.importCsvText(it) },
                    onClearRows = { viewModel.clearRows() },
                    onAddRow = { viewModel.addRow() },
                    onUpdateRow = { id, c0, ce, qe -> viewModel.updateRow(id, c0, ce, qe) },
                    onDeleteRow = { viewModel.deleteRow(it) },
                    onSortByCe = { viewModel.sortRowsByCe() },
                    onProceedToFit = { viewModel.proceedToFitTab() }
                )

                IsothermTab.FIT_AIC -> IsothermFitAicTab(
                    experiment = activeExp,
                    fitSuite = uiState.fitSuite,
                    isFitting = uiState.isFitting,
                    sortBy = uiState.fitSortBy,
                    plottedModels = uiState.plottedModels,
                    selectedModelType = uiState.selectedModelType,
                    showResidualsChart = uiState.showResidualsChart,
                    onReFitAll = { viewModel.runAllFits(force = true) },
                    onSelectSortBy = { viewModel.setFitSortBy(it) },
                    onTogglePlottedModel = { viewModel.togglePlottedModel(it) },
                    onToggleResidualsChart = { viewModel.setShowResidualsChart(it) },
                    onInspectModel = { viewModel.inspectModelInParamsTab(it) },
                    onBackToData = { viewModel.selectTab(IsothermTab.DATA) }
                )

                IsothermTab.PARAMS_THERMO -> IsothermParamsThermoTab(
                    experiment = activeExp,
                    fitSuite = uiState.fitSuite,
                    selectedModelType = uiState.selectedModelType,
                    onSelectModel = { viewModel.inspectModelInParamsTab(it) },
                    onSendToVanTHoff = { tempK, kEq, modelName ->
                        ThermalKineticsBridge.sendIsothermToVanTHoff(
                            IsothermToVanTHoffPayload(
                                tempKelvin = tempK,
                                kEqDimensionless = kEq,
                                sourceExperimentName = activeExp.title,
                                modelName = modelName
                            )
                        )
                        onOpenVanTHoff()
                    },
                    onGoToFitTab = { viewModel.selectTab(IsothermTab.FIT_AIC) },
                    onGoToDataTab = { viewModel.selectTab(IsothermTab.DATA) }
                )
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Adsorption Isotherm Fitter",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple,
            title = "Audio Guide — Adsorption Isotherm Fitter",
            subtitle = "Voice walkthrough covering batch equilibrium entry, 8-model NLLS fitting & Van 't Hoff"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Adsorption Isotherms",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = IsothermScienceInfoSections
        )
    }
}

@Composable
private fun IsothermPlaceholderCard(title: String, message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ScatterPlot,
                    contentDescription = null,
                    tint = PrimaryPurple.copy(alpha = 0.72f),
                    modifier = Modifier.size(44.dp)
                )
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextDark)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
