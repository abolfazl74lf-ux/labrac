package com.example.ui.calculators.physical.arrhenius

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.example.ui.calculators.physical.thermal.ThermalKineticsBridge
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArrheniusScreen(
    viewModel: ArrheniusViewModel,
    onBack: () -> Unit,
    onOpenEyring: () -> Unit = {},
    onOpenKissinger: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        viewModel.initialize(context)
        if (viewModel.applyKissingerPayloadIfPresent()) {
            snackbarHostState.showSnackbar("Imported Ea from Kissinger Thermal Kinetics")
        } else if (viewModel.applyIncomingEyringPayloadIfPresent()) {
            snackbarHostState.showSnackbar("Imported points from Eyring–Polanyi Analyzer")
        } else {
            val message = viewModel.applyIncomingKineticRatePointIfPresent()
            if (message != null) {
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Arrhenius & Activation Energy",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for multi-point plots & proxy modes coming soon"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Arrhenius & Activation Energy",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Linearized Arrhenius Form" to
                    "ln(k) = ln(A) − (Ea / R) · (1 / T). Plotting ln(rate) against 1000 / T yields a straight line with slope −Ea / (1000·R).",
                "Proxy Input Modes" to
                    "Any quantity proportional to k (initial rate r₀, ΔA/Δt, or reciprocal fixed-conversion time 1/t) shifts the vertical intercept ln(A) by a constant without changing the slope—so Ea remains exact.",
                "Fit Quality & Standard Error" to
                    "With N ≥ 3 points, ±ΔEa reports the standard error from ordinary least squares residuals. Inspect outliers if R² < 0.98."
            )
        )
    }

    val tabs = listOf("Multi-Point Plot", "2-Point & Predict", "Lab Methods")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Arrhenius & Activation Energy",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Multi-Point Plot, Proxy Inputs & Lab Guide",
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
                        modifier = Modifier.testTag("arrhenius_back_button")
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
                        IconButton(
                            onClick = {
                                val summary = ArrheniusMathEngine.buildShareSummary(state)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Arrhenius & Activation Energy Analysis")
                                    putExtra(Intent.EXTRA_TEXT, summary)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Share Arrhenius Summary & CSV"))
                                }.onFailure {
                                    scope.launch { snackbarHostState.showSnackbar("No sharing app available.") }
                                }
                            },
                            modifier = Modifier.testTag("arrhenius_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share Summary & CSV"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Arrhenius & Activation Energy
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("arrhenius_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Arrhenius & Activation Energy
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("arrhenius_science_info_button")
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
            ) {
                PrimaryTabRow(
                    selectedTabIndex = state.selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = state.selectedTab == index,
                            onClick = { viewModel.setSelectedTab(index) },
                            text = {
                                Text(
                                    text = title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            modifier = Modifier.testTag("arrhenius_tab_$index")
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (state.selectedTab) {
                        0 -> MultiPointPlotTab(
                            state = state,
                            viewModel = viewModel,
                            onSendToEyring = {
                                val payload = viewModel.buildEyringPayloadFromMultiPoint()
                                if (payload != null) {
                                    ThermalKineticsBridge.sendArrheniusToEyring(payload)
                                    onOpenEyring()
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Enter at least 2 valid points to send to Eyring–Polanyi.")
                                    }
                                }
                            },
                            onOpenKissinger = onOpenKissinger
                        )
                        1 -> ArrheniusTwoPointTab(
                            state = state,
                            viewModel = viewModel,
                            onCopy = { text, label ->
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
                                scope.launch { snackbarHostState.showSnackbar("$label copied") }
                            },
                            onSendToEyring = {
                                val payload = viewModel.buildEyringPayloadFromTwoPoint()
                                if (payload != null) {
                                    ThermalKineticsBridge.sendArrheniusToEyring(payload)
                                    onOpenEyring()
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Enter valid 2-point values before sending to Eyring–Polanyi.")
                                    }
                                }
                            },
                            onOpenKissinger = onOpenKissinger
                        )
                        2 -> ArrheniusLabMethodsTab(
                            onTryUvVisSample = {
                                viewModel.loadModeAndSample(ArrheniusInputMode.INITIAL_RATE)
                                scope.launch { snackbarHostState.showSnackbar("Loaded UV-Vis ΔA/Δt slope sample") }
                            },
                            onTryClockSample = {
                                viewModel.loadModeAndSample(ArrheniusInputMode.INVERSE_TIME)
                                scope.launch { snackbarHostState.showSnackbar("Loaded 1/t clock reaction sample") }
                            },
                            onOpenKissinger = onOpenKissinger
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiPointPlotTab(
    state: ArrheniusUiState,
    viewModel: ArrheniusViewModel,
    onSendToEyring: () -> Unit,
    onOpenKissinger: () -> Unit
) {
    // 1. Proxy Input Mode & Units Card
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
            Text(
                text = "Measured Quantity (Proxy Mode)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ArrheniusInputMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.inputMode == mode,
                        onClick = { viewModel.setInputMode(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("proxy_mode_${mode.name.lowercase()}")
                    )
                }
            }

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
                            label = { Text(unit.label) },
                            modifier = Modifier.testTag("temp_unit_${unit.name.lowercase()}")
                        )
                    }
                }
            }

            if (state.inputMode == ArrheniusInputMode.RATE_CONSTANT) {
                Text(
                    text = "Rate Constant (k) Unit",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    RateConstantUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = state.rateUnit == unit,
                            onClick = { viewModel.setRateUnit(unit) },
                            label = { Text(unit.label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("rate_unit_${unit.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }

    // 2. Result Summary Card (top-of-mind readout!)
    val regression = state.regressionResult
    if (regression != null) {
        RegressionSummaryCard(
            regression = regression,
            inputMode = state.inputMode,
            rateUnit = state.rateUnit
        )

        // 3. Live Arrhenius Canvas Plot
        ArrheniusPlotCard(
            regression = regression,
            yAxisLabel = state.inputMode.yAxisLabel
        )

        // 4. Cross-Tool 1-Click Analysis Bridge
        CrossToolActionSection(
            pointCount = regression.points.size,
            onSendToEyring = onSendToEyring,
            onOpenKissinger = onOpenKissinger
        )
    } else if (state.regressionError != null) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
        ) {
            Text(
                text = state.regressionError,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(14.dp)
            )
        }
    }

    // 4. Editable Data Table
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
                    text = "Experimental Data (${state.dataPoints.size} rows)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = viewModel::loadSampleDataset,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.testTag("arrhenius_load_sample_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Science,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(" Sample", style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(
                        onClick = viewModel::resetMultiPoint,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.testTag("arrhenius_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(" Reset", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Column Headers
            val valueHeader = if (state.inputMode == ArrheniusInputMode.RATE_CONSTANT) {
                "${state.inputMode.valueColumnLabel} (${state.rateUnit.label})"
            } else {
                state.inputMode.valueColumnLabel
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(min = 24.dp)
                )
                Text(
                    text = "T (${state.tempUnit.label})",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                Text(
                    text = valueHeader,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1.25f)
                        .padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.size(48.dp))
            }

            state.dataPoints.forEachIndexed { index, pt ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 22.dp)
                    )
                    OutlinedTextField(
                        value = pt.tempText,
                        onValueChange = { viewModel.updatePointTemp(pt.id, it) },
                        placeholder = { Text(if (state.tempUnit == ArrheniusTempUnit.CELSIUS) "25" else "298") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("arrhenius_row_temp_$index")
                    )
                    OutlinedTextField(
                        value = pt.valueText,
                        onValueChange = { viewModel.updatePointValue(pt.id, it) },
                        placeholder = {
                            Text(
                                when (state.inputMode) {
                                    ArrheniusInputMode.RATE_CONSTANT -> "1.2e-4"
                                    ArrheniusInputMode.INVERSE_TIME -> "45.0"
                                    ArrheniusInputMode.INITIAL_RATE -> "0.025"
                                }
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("arrhenius_row_val_$index")
                    )
                    IconButton(
                        onClick = { viewModel.removeDataPoint(pt.id) },
                        enabled = state.dataPoints.size > 2,
                        modifier = Modifier.testTag("arrhenius_row_delete_$index")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete row ${index + 1}",
                            tint = if (state.dataPoints.size > 2) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            }
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = viewModel::addDataPoint,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .testTag("arrhenius_add_point_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Add Point")
            }
        }
    }
}

@Composable
private fun RegressionSummaryCard(
    regression: ArrheniusRegressionResult,
    inputMode: ArrheniusInputMode,
    rateUnit: RateConstantUnit
) {
    val (fitBg, fitFg) = when (regression.fitQuality) {
        ArrheniusFitQuality.EXCELLENT -> Color(0xFFE6F4EA) to Color(0xFF137333)
        ArrheniusFitQuality.GOOD -> Color(0xFFFEF7E0) to Color(0xFFB06000)
        ArrheniusFitQuality.CHECK_OUTLIERS -> Color(0xFFFCE8E6) to Color(0xFFC5221F)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("arrhenius_summary_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        )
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
                Text(
                    text = "Activation Energy (Ea)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
                Surface(
                    color = fitBg,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "R² = %.4f · %s", regression.rSquared, regression.fitQuality.label),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = fitFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Prominent Ea readout with ± standard error when N >= 3
            val eaMain = if (regression.eaStandardErrorKj != null) {
                String.format(Locale.US, "%.2f ± %.2f kJ/mol", regression.eaKjPerMol, regression.eaStandardErrorKj)
            } else {
                String.format(Locale.US, "%.2f kJ/mol", regression.eaKjPerMol)
            }
            Text(
                text = eaMain,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = String.format(
                    Locale.US,
                    "%.2f kcal/mol  ·  %.3f eV  ·  N = %d points",
                    regression.eaKcalPerMol,
                    regression.eaEv,
                    regression.points.size
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f))

            if (!inputMode.isProxy && regression.preExpFactorA != null) {
                SummaryStatRow(
                    label = "Pre-exponential Factor (A)",
                    value = String.format(Locale.US, "%.3e %s", regression.preExpFactorA, rateUnit.label)
                )
                SummaryStatRow(
                    label = "Intercept (ln A)",
                    value = String.format(Locale.US, "%.3f", regression.lnA)
                )
            } else if (!inputMode.isProxy) {
                SummaryStatRow(
                    label = "Intercept (ln A)",
                    value = String.format(Locale.US, "%.3f (A out of range)", regression.lnA)
                )
            } else {
                SummaryStatRow(
                    label = "Proxy Intercept (ln A′)",
                    value = String.format(Locale.US, "%.3f", regression.lnA)
                )
                Text(
                    text = "Ea is exact in proxy mode (${inputMode.label}); determining absolute A requires true k.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }

            SummaryStatRow(
                label = "Slope (−Ea / R)",
                value = String.format(Locale.US, "%.1f K", regression.slopeK)
            )
            if (regression.q10At25C.isFinite()) {
                SummaryStatRow(
                    label = "Q₁₀ Coefficient (25→35 °C)",
                    value = String.format(Locale.US, "%.2f×", regression.q10At25C)
                )
            }
        }
    }
}

@Composable
private fun SummaryStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
internal fun CrossToolActionSection(
    pointCount: Int,
    onSendToEyring: () -> Unit,
    onOpenKissinger: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cross_tool_action_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Continue Analysis With This Data",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )

        // Primary 1-Click Card: Eyring-Polanyi
        Card(
            onClick = onSendToEyring,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bridge_to_eyring_card"),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Timeline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Eyring–Polanyi (ΔH‡, ΔS‡, ΔG‡)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Send current $pointCount points directly to Transition State analysis →",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Secondary 1-Click Card: Kissinger
        Card(
            onClick = onOpenKissinger,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bridge_to_kissinger_card"),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalFireDepartment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kissinger Method (DSC / TGA)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Measuring solid-state / polymer Ea from heating rates? Open Kissinger →",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
