package com.example.ui.calculators.physical.kissinger

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.calculators.physical.arrhenius.ArrheniusFitQuality
import com.example.ui.calculators.physical.arrhenius.ArrheniusTempUnit
import com.example.ui.calculators.physical.thermal.LinearRegressionPlotCard
import com.example.ui.calculators.physical.thermal.PlotPoint2D
import com.example.ui.calculators.physical.thermal.ThermalKineticsBridge
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KissingerScreen(
    viewModel: KissingerViewModel,
    onBack: () -> Unit,
    onUseEaInArrhenius: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var tgaBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(context) {
        viewModel.initialize(context)
        if (tgaBitmap == null) {
            tgaBitmap = TgaSampleGenerator.generateSampleTgaBitmap()
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Thermal Kinetics (TGA / DSC)",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for Kissinger, TGA Digitizer, OFW & KAS coming soon"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Thermal Kinetics (TGA / DSC)",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Kissinger Equation" to
                    "ln(β / Tp²) = −(Ea / R) · (1 / Tp) + ln(A·R / Ea). Heating rate β is converted to K/s so pre-exponential factor A = (Ea/R)·exp(intercept) is exact in s⁻¹ (and min⁻¹ = 60·A).",
                "Multi-Curve TGA Normalization" to
                    "Each thermogravimetric curve is normalized to conversion α(T) = (w₀ − w(T)) / (w₀ − w∞) so isoconversional temperatures T(α) at ICTAC levels (α = 0.10–0.90) and DTG peaks Tp can be extracted directly.",
                "Isoconversional Scope (OFW & KAS)" to
                    "Unlike single-step Kissinger, isoconversional methods reveal whether activation energy Ea(α) remains constant or shifts across decomposition stages."
            )
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Thermal Kinetics (TGA / DSC)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Kissinger, TGA Digitizer, OFW & KAS",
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
                        modifier = Modifier.testTag("kissinger_back_button")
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
                            onClick = {
                                val text = IsoconversionalThermalEngine.buildThermalShareReport(state)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Thermal Kinetics (TGA / DSC) Analysis")
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(intent, "Share Thermal Kinetics Summary & CSV"))
                                }.onFailure {
                                    scope.launch { snackbarHostState.showSnackbar("No sharing app available.") }
                                }
                            },
                            modifier = Modifier.testTag("kissinger_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share Summary & CSV")
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Thermal Kinetics
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("kissinger_audio_guide_button")
                        ) {
                            Icon(Icons.Outlined.HelpOutline, contentDescription = "Audio Guide")
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Thermal Kinetics
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("kissinger_science_info_button")
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, contentDescription = "Science Info")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = state.activeTab.ordinal,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = PrimaryPurple
            ) {
                ThermalKineticsTab.entries.forEach { tab ->
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (state.activeTab == tab) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("thermal_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (state.activeTab) {
                ThermalKineticsTab.KISSINGER -> KissingerTabContent(
                    state = state,
                    viewModel = viewModel,
                    onUseEaInArrhenius = onUseEaInArrhenius
                )

                ThermalKineticsTab.TGA_DIGITIZER -> TgaDigitizerTab(
                    state = state,
                    viewModel = viewModel,
                    bitmap = tgaBitmap,
                    onBitmapChanged = { tgaBitmap = it },
                    onAnalyzeInOfwKas = viewModel::analyzeInOfwKasTab,
                    onSendPeaksToKissinger = viewModel::sendDtgPeaksToKissinger
                )

                ThermalKineticsTab.OFW_KAS -> OfwKasTab(
                    state = state,
                    viewModel = viewModel,
                    onUseMeanEaInArrhenius = {
                        viewModel.buildIsoArrheniusPayload()?.let { payload ->
                            ThermalKineticsBridge.sendKissingerToArrhenius(payload)
                            onUseEaInArrhenius()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun KissingerTabContent(
    state: KissingerUiState,
    viewModel: KissingerViewModel,
    onUseEaInArrhenius: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Units Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Heating Rate (β) Unit",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HeatingRateUnit.entries.forEach { unit ->
                                FilterChip(
                                    selected = state.betaUnit == unit,
                                    onClick = { viewModel.setBetaUnit(unit) },
                                    label = { Text(unit.label) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Peak Temperature (Tp) Unit",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ArrheniusTempUnit.entries.forEach { unit ->
                                FilterChip(
                                    selected = state.tempUnit == unit,
                                    onClick = { viewModel.setTempUnit(unit) },
                                    label = { Text(unit.label) }
                                )
                            }
                        }
                    }
                }
            }

            // Results & Plot
            val reg = state.regression
            if (reg != null) {
                KissingerResultsCard(reg)

                LinearRegressionPlotCard(
                    title = "Kissinger Plot",
                    subtitle = "ln(β / Tp²) vs 1000 / Tp (K⁻¹)",
                    xAxisLabel = "1000 / Tp  (K⁻¹)",
                    yAxisLabel = "ln(β / Tp²)",
                    points = reg.points.map { PlotPoint2D(it.invTp1000, it.yValue, it.fittedY) },
                    slopePerX = reg.slopePer1000,
                    intercept = reg.intercept,
                    testTag = "kissinger_plot_card"
                )

                FilledTonalButton(
                    onClick = {
                        val payload = viewModel.buildArrheniusPayload()
                        if (payload != null) {
                            ThermalKineticsBridge.sendKissingerToArrhenius(payload)
                            onUseEaInArrhenius()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kissinger_send_to_arrhenius_button")
                ) {
                    Text("Use Ea in Arrhenius Predictor →")
                }
            } else if (state.errorMessage != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            // Editable Runs Table
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DSC / TGA Runs (${state.runs.size} runs)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Row {
                            TextButton(
                                onClick = viewModel::loadSample,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.testTag("kissinger_load_sample_button")
                            ) {
                                Icon(Icons.Outlined.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Sample", style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(
                                onClick = viewModel::resetRuns,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.testTag("kissinger_reset_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Reset", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    state.runs.forEachIndexed { idx, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(min = 22.dp)
                            )
                            OutlinedTextField(
                                value = row.betaText,
                                onValueChange = { viewModel.updateRunBeta(row.id, it) },
                                label = if (idx == 0) ({ Text("β (${state.betaUnit.label})") }) else null,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = row.peakTempText,
                                onValueChange = { viewModel.updateRunPeakTemp(row.id, it) },
                                label = if (idx == 0) ({ Text("Tp (${state.tempUnit.label})") }) else null,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1.1f)
                            )
                            IconButton(
                                onClick = { viewModel.removeRun(row.id) },
                                enabled = state.runs.size > 2
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Delete run ${idx + 1}",
                                    tint = if (state.runs.size > 2) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = viewModel::addRun,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kissinger_add_run_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Add Run")
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun KissingerResultsCard(reg: KissingerRegressionResult) {
    val (fitBg, fitFg) = when (reg.fitQuality) {
        ArrheniusFitQuality.EXCELLENT -> Color(0xFFE6F4EA) to Color(0xFF137333)
        ArrheniusFitQuality.GOOD -> Color(0xFFFEF7E0) to Color(0xFFB06000)
        ArrheniusFitQuality.CHECK_OUTLIERS -> Color(0xFFFCE8E6) to Color(0xFFC5221F)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kissinger_results_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Non-Isothermal Activation Energy",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
                Surface(color = fitBg, shape = RoundedCornerShape(999.dp)) {
                    Text(
                        text = String.format(Locale.US, "R² = %.4f · %s", reg.rSquared, reg.fitQuality.label),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = fitFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            val eaMain = if (reg.eaStdErrKj != null) {
                String.format(Locale.US, "%.2f ± %.2f kJ/mol", reg.eaKjPerMol, reg.eaStdErrKj)
            } else {
                String.format(Locale.US, "%.2f kJ/mol", reg.eaKjPerMol)
            }
            Text(
                text = eaMain,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = String.format(Locale.US, "%.2f kcal/mol  ·  Mean Tp = %.1f K", reg.eaKcalPerMol, reg.meanPeakTempK),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f))

            if (reg.preExpFactorAPerSec != null && reg.preExpFactorAPerMin != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "Pre-exponential Factor (A)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                    )
                    Text(
                        text = String.format(Locale.US, "%.3e s⁻¹", reg.preExpFactorAPerSec),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "A (per minute)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                    )
                    Text(
                        text = String.format(Locale.US, "%.3e min⁻¹", reg.preExpFactorAPerMin),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Kissinger assumes a single-step reaction peak shift across ≥3–4 heating rates β with constant conversion at Tp.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
