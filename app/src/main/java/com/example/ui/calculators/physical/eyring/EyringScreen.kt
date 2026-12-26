package com.example.ui.calculators.physical.eyring

import android.content.Intent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import com.example.ui.calculators.physical.arrhenius.ArrheniusInputMode
import com.example.ui.calculators.physical.arrhenius.ArrheniusTempUnit
import com.example.ui.calculators.physical.arrhenius.RateConstantUnit
import com.example.ui.calculators.physical.thermal.LinearRegressionPlotCard
import com.example.ui.calculators.physical.thermal.PlotPoint2D
import com.example.ui.calculators.physical.thermal.ThermalKineticsBridge
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EyringScreen(
    viewModel: EyringViewModel,
    onBack: () -> Unit,
    onSendToArrhenius: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        viewModel.initialize(context)
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Eyring–Polanyi Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for Transition State Theory coming soon"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Eyring–Polanyi Analyzer",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Transition State Equation" to
                    "ln(k / T) = −(ΔH‡ / R) · (1 / T) + ln(κ·kB / h) + ΔS‡ / R, with k normalized to s⁻¹ before computing ΔS‡ and ΔG‡.",
                "Physical Interpretation" to
                    "Strongly negative ΔS‡ points toward ordered/associative transition states (bimolecular coupling, cyclic TS), whereas positive ΔS‡ suggests dissociative bond cleavage or desolvation.",
                "Proxy Rate Data" to
                    "When using 1/t or initial rate slopes r₀, ΔH‡ remains exact because the vertical shift cancels in the slope, while absolute ΔS‡ and ΔG‡ require a true rate constant k."
            )
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Eyring–Polanyi Analyzer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Transition State Theory: ΔH‡, ΔS‡ & ΔG‡",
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
                        modifier = Modifier.testTag("eyring_back_button")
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
                                val kappa = EyringMathEngine.parseDouble(state.kappaText) ?: 1.0
                                val text = EyringMathEngine.buildShareSummary(
                                    result = state.regression,
                                    tempUnit = state.tempUnit,
                                    inputMode = state.inputMode,
                                    rateUnit = state.rateUnit,
                                    kappa = kappa
                                )
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Eyring-Polanyi Analysis")
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(intent, "Share Eyring Summary & CSV"))
                                }.onFailure {
                                    scope.launch { snackbarHostState.showSnackbar("No sharing app available.") }
                                }
                            },
                            modifier = Modifier.testTag("eyring_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share Summary & CSV")
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Eyring–Polanyi Analyzer
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("eyring_audio_guide_button")
                        ) {
                            Icon(Icons.Outlined.HelpOutline, contentDescription = "Audio Guide")
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Eyring–Polanyi Analyzer
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("eyring_science_info_button")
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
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
                // Dismissible Incoming Import Banner
                state.importedBannerText?.let { banner ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("eyring_import_banner")
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = banner,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = viewModel::dismissImportBanner) {
                                    Icon(Icons.Default.Close, contentDescription = "Dismiss banner")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = viewModel::clearRows) { Text("Clear") }
                                TextButton(onClick = viewModel::loadSample) { Text("Load Sample") }
                            }
                        }
                    }
                }

                // Amber Proxy Scientific Warning
                if (state.inputMode.isProxy) {
                    Surface(
                        color = Color(0xFFFEF7E0),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFF5C26B)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("eyring_proxy_warning")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFB06000),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Proxy rate data detected: ΔH‡ is exact, while absolute ΔS‡ and ΔG‡ require a true rate constant k in s⁻¹.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF7A4100)
                            )
                        }
                    }
                }

                // Units + T_ref + kappa Card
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
                                text = "Temperature Unit",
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

                        if (!state.inputMode.isProxy) {
                            Text(
                                text = "Rate Constant (k) Unit (auto-normalized to s⁻¹)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                listOf(
                                    RateConstantUnit.PER_SECOND,
                                    RateConstantUnit.PER_MINUTE,
                                    RateConstantUnit.PER_HOUR,
                                    RateConstantUnit.PER_MOLAR_SECOND
                                ).forEach { unit ->
                                    FilterChip(
                                        selected = state.rateUnit == unit,
                                        onClick = { viewModel.setRateUnit(unit) },
                                        label = { Text(unit.label, style = MaterialTheme.typography.labelMedium) }
                                    )
                                }
                            }
                        } else {
                            TextButton(
                                onClick = { viewModel.setInputMode(ArrheniusInputMode.RATE_CONSTANT) },
                                contentPadding = PaddingValues(horizontal = 4.dp)
                            ) {
                                Text("Switch to true Rate Constant (k) mode")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = state.tRefText,
                                onValueChange = viewModel::onTRefChanged,
                                label = { Text("T_ref for ΔG‡ (${state.tempUnit.label})") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("eyring_tref_input")
                            )
                            OutlinedTextField(
                                value = state.kappaText,
                                onValueChange = viewModel::onKappaChanged,
                                label = { Text("κ (transmission)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(0.8f)
                                    .testTag("eyring_kappa_input")
                            )
                        }
                    }
                }

                // Results & Plot
                val reg = state.regression
                if (reg != null) {
                    EyringResultsCard(reg)

                    LinearRegressionPlotCard(
                        title = "Eyring–Polanyi Plot",
                        subtitle = "ln(k/T) vs 1000 / T (K⁻¹)",
                        xAxisLabel = "1000 / T  (K⁻¹)",
                        yAxisLabel = "ln(k / T)",
                        points = reg.points.map { PlotPoint2D(it.invT1000, it.lnKOverT, it.fittedLnKOverT) },
                        slopePerX = reg.slopePer1000,
                        intercept = reg.intercept,
                        testTag = "eyring_plot_card"
                    )

                    FilledTonalButton(
                        onClick = {
                            val payload = viewModel.buildArrheniusPayload()
                            if (payload != null) {
                                ThermalKineticsBridge.sendEyringToArrhenius(payload)
                                onSendToArrhenius()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("eyring_send_to_arrhenius_button")
                    ) {
                        Text("Analyze in Arrhenius (Ea & A) →")
                    }
                } else if (state.errorMessage != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = state.errorMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                // Editable Table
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
                                text = "Experimental Data (${state.rows.size} rows)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Row {
                                TextButton(
                                    onClick = viewModel::loadSample,
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Outlined.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(" Sample", style = MaterialTheme.typography.labelMedium)
                                }
                                TextButton(
                                    onClick = viewModel::clearRows,
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(" Clear", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        val valLabel = if (state.inputMode.isProxy) state.inputMode.valueColumnLabel else "k (${state.rateUnit.label})"
                        state.rows.forEachIndexed { idx, row ->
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
                                    value = row.tempText,
                                    onValueChange = { viewModel.updateRowTemp(row.id, it) },
                                    label = if (idx == 0) ({ Text("T (${state.tempUnit.label})") }) else null,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = row.valueText,
                                    onValueChange = { viewModel.updateRowValue(row.id, it) },
                                    label = if (idx == 0) ({ Text(valLabel) }) else null,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1.25f)
                                )
                                IconButton(
                                    onClick = { viewModel.removeRow(row.id) },
                                    enabled = state.rows.size > 2
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete row ${idx + 1}",
                                        tint = if (state.rows.size > 2) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = viewModel::addRow,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  Add Point")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun EyringResultsCard(reg: EyringRegressionResult) {
    val (fitBg, fitFg) = when (reg.fitQuality) {
        ArrheniusFitQuality.EXCELLENT -> Color(0xFFE6F4EA) to Color(0xFF137333)
        ArrheniusFitQuality.GOOD -> Color(0xFFFEF7E0) to Color(0xFFB06000)
        ArrheniusFitQuality.CHECK_OUTLIERS -> Color(0xFFFCE8E6) to Color(0xFFC5221F)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("eyring_results_card"),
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
                    text = "Activation Parameters",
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

            val hText = if (reg.deltaHStdErrKj != null) {
                String.format(Locale.US, "%.2f ± %.2f kJ/mol", reg.deltaHKjPerMol, reg.deltaHStdErrKj)
            } else {
                String.format(Locale.US, "%.2f kJ/mol", reg.deltaHKjPerMol)
            }
            EyringStatRow("Enthalpy of Activation (ΔH‡)", hText)

            if (!reg.isProxy) {
                val sText = if (reg.deltaSStdErrJ != null) {
                    String.format(Locale.US, "%.2f ± %.2f J/(mol·K)", reg.deltaSJPerMolK, reg.deltaSStdErrJ)
                } else {
                    String.format(Locale.US, "%.2f J/(mol·K)", reg.deltaSJPerMolK)
                }
                EyringStatRow("Entropy of Activation (ΔS‡)", sText)
                EyringStatRow(
                    String.format(Locale.US, "Gibbs Free Energy (ΔG‡ at %.1f K)", reg.tRefKelvin),
                    String.format(Locale.US, "%.2f kJ/mol", reg.deltaGKjPerMol)
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f))

                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = reg.mechanismInsight.badge,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = reg.mechanismInsight.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Text(
                    text = "ΔS‡ and ΔG‡ are hidden in proxy mode; enter a true rate constant k for absolute activation entropy and free energy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun EyringStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            textAlign = TextAlign.End
        )
    }
}
