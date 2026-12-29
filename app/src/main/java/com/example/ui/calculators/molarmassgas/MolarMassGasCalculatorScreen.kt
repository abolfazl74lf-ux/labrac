package com.example.ui.calculators.molarmassgas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.example.ui.calculators.labtape.SmartLabTapeModeBanner
import com.example.ui.calculators.labtape.SmartLabTapeReturnBar
import com.example.ui.calculators.labtape.SmartLabTapeTopBarBadge
import com.example.ui.calculators.labtape.TapeImportResult
import com.example.ui.calculators.labtape.formatTapePreviewValue
import com.example.ui.calculators.labtape.returnTapeImportResult
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ShareAction
import com.example.ui.components.ToolScienceSheet
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MolarMassGasCalculatorScreen(
    viewModel: MolarMassGasViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null,
    onOpenNotebook: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val outcome by viewModel.outcome.collectAsStateWithLifecycle()

    var showAudioGuide by remember { mutableStateOf(false) }
    var showScienceInfo by remember { mutableStateOf(false) }
    var isSavingNote by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val successResult = (outcome as? GasCalculationOutcome.Success)?.result
    val numericMw = successResult?.molarMassGPerMol?.takeIf { it.isFinite() && it > 0.0 }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Molar Mass of Gas",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
                        modifier = Modifier.testTag("gas_molar_mass_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (successResult != null) {
                            val shareText = remember(successResult) {
                                GasMolarMassEngine.buildFormattedReport(successResult)
                            }
                            ShareAction(text = shareText)
                        } else {
                            IconButton(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier.testTag("gas_share_disabled_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share")
                            }
                        }
                        IconButton(
                            onClick = { showAudioGuide = true },
                            modifier = Modifier.testTag("gas_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceInfo = true },
                            modifier = Modifier.testTag("gas_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind Gas Molar Mass"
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
            if (importMode || onSendToTape != null || navController != null) {
                val preview = numericMw?.let { "Gas MW = ${formatTapePreviewValue(it)} g/mol" }
                    ?: "Enter valid gas parameters"
                val returnBtn = numericMw?.let { "Return MW (${formatTapePreviewValue(it)} g/mol) to Tape" }
                    ?: "Return MW to Tape"
                val standaloneBtn = numericMw?.let { "Send MW (${formatTapePreviewValue(it)} g/mol) to Tape" }
                    ?: "Send MW to Tape"
                val resultPayload = numericMw?.let { mw ->
                    val expr = when (state.mode) {
                        GasCalcMode.IDEAL_DUMAS -> if (state.inputStyle == DumasInputStyle.DENSITY) "ρRT/P" else "mRT/(PV)"
                        GasCalcMode.GRAHAMS_LAW -> "Graham M₂"
                        GasCalcMode.GAS_MIXTURE -> "Σ yᵢMᵢ"
                    }
                    TapeImportResult("Gas Molar Mass", expr, mw, "g/mol")
                }
                SmartLabTapeReturnBar(
                    enabled = numericMw != null,
                    previewText = preview,
                    buttonText = returnBtn,
                    standaloneButtonText = standaloneBtn,
                    isTapeMode = importMode,
                    importResult = resultPayload,
                    navController = navController,
                    onReturn = {
                        resultPayload?.let { payload ->
                            returnTapeImportResult(
                                navController = navController,
                                onSendToTape = onSendToTape,
                                result = payload
                            )
                        }
                    }
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (importMode) {
                item(key = "tape_banner") {
                    SmartLabTapeModeBanner(
                        hint = "Compute gas molar mass via Dumas/Ideal Gas Law, Graham's Law, or Gas Mixture to return M (g/mol) to Smart Lab Tape."
                    )
                }
            }

            item(key = "mode_selector") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    GasCalcMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = state.mode == mode,
                            onClick = { viewModel.updateState { it.copy(mode = mode) } },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = GasCalcMode.entries.size
                            ),
                            modifier = Modifier.testTag("gas_mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = mode.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            item(key = "inputs_section") {
                when (state.mode) {
                    GasCalcMode.IDEAL_DUMAS -> IdealDumasSection(state = state, viewModel = viewModel)
                    GasCalcMode.GRAHAMS_LAW -> GrahamsLawSection(state = state, viewModel = viewModel)
                    GasCalcMode.GAS_MIXTURE -> GasMixtureSection(state = state, viewModel = viewModel)
                }
            }

            item(key = "results_suite") {
                GasResultsSuite(
                    outcome = outcome,
                    isSavingNote = isSavingNote,
                    onAddToNotebook = { result ->
                        isSavingNote = true
                        viewModel.saveResultToLabNotebook(result) { saved ->
                            isSavingNote = false
                            scope.launch {
                                if (saved) {
                                    val snackRes = snackbarHostState.showSnackbar(
                                        message = "Saved to Lab Notebook",
                                        actionLabel = if (onOpenNotebook != null || navController != null) "View" else null,
                                        duration = SnackbarDuration.Short
                                    )
                                    if (snackRes == SnackbarResult.ActionPerformed) {
                                        onOpenNotebook?.invoke() ?: navController?.navigate("notebook")
                                    }
                                } else {
                                    snackbarHostState.showSnackbar("Could not save to Lab Notebook.")
                                }
                            }
                        }
                    }
                )
            }
        }
    }

    if (showAudioGuide) {
        AudioGuidePlaceholderSheet(
            toolName = "Molar Mass of Gas",
            title = "Audio Guide — Molar Mass of Gas",
            subtitle = "Dumas, wet-gas, Graham's Law & mixtures walkthrough",
            onDismiss = { showAudioGuide = false }
        )
    }

    if (showScienceInfo) {
        ToolScienceSheet(
            title = "Science Behind Gas Molar Mass",
            sections = listOf(
                "Dumas Bulb / Ideal Gas Law" to
                    "For an ideal gas, PV = nRT and n = m / M, yielding M = mRT / (PV) with R = 0.082057 L·atm/(mol·K). Volatile liquids vaporized in a Dumas bulb fill a known flask volume at ambient P and bath T.",
                "Density Form" to
                    "Substituting gas density ρ = m / V simplifies the relation to M = ρRT / P. Note that 1 g/L is numerically identical to 1 kg/m³.",
                "Real-Gas Compressibility Factor (Z)" to
                    "Non-ideal gases deviate at high pressure or near condensation. Applying Z = PV / (nRT) gives M = Z·mRT / (PV) (or Z·ρRT / P).",
                "Dalton Wet-Gas Correction (Antoine Equation)" to
                    "When a gas is collected over water, total pressure equals P_dry + P_H₂O(T). Saturated water vapor pressure (1–100 °C) is estimated via log₁₀(P_mmHg) = 8.07131 − 1730.63 / (233.426 + T_°C) and subtracted before solving for M.",
                "Graham's Law of Effusion" to
                    "At constant temperature and pressure, effusion rate scales inversely with √M: r₁ / r₂ = t₂ / t₁ = √(M₂ / M₁). Solving for an unknown gives M₂ = M₁·(t₂ / t₁)² = M₁·(r₁ / r₂)².",
                "Gas Mixture Averaging" to
                    "For a gas mixture of mole (or ideal volume) fractions yᵢ and component molar masses Mᵢ, M_mix = Σ yᵢMᵢ, and mass fraction wᵢ = yᵢMᵢ / M_mix."
            ),
            onDismiss = { showScienceInfo = false }
        )
    }
}
