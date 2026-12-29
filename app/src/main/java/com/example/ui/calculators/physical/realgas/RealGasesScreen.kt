package com.example.ui.calculators.physical.realgas

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RealGasesScreen(
    viewModel: RealGasesViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((String, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(context) {
        viewModel.initialize(context)
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    val onCopyText: (String, String) -> Unit = { text, label ->
        copyToClipboard(context, text, label)
        scope.launch { snackbarHostState.showSnackbar("$label copied") }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Real Gases & Phase Equilibria",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Van der Waals Gas, Rotavap & Vacuum BP",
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
                        modifier = Modifier.testTag("real_gases_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                                val summary = viewModel.buildShareSummary()
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Real Gases & Phase Equilibria Summary")
                                    putExtra(Intent.EXTRA_TEXT, summary)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Summary"))
                            },
                            modifier = Modifier.testTag("real_gases_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share Summary")
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Real Gases & Phase Equilibria
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("real_gases_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Real Gases & Phase Equilibria
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("real_gases_science_info_button")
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
                val options = remember(state) {
                    buildList {
                        if (state.selectedTab == 0) {
                            state.vdwResult?.let { r ->
                                if (r.mode == VdwSolveMode.PRESSURE) {
                                    val pu = state.pressureUnit
                                    add(TapeOutputOption("Real P", "Van der Waals P", pu.fromBar(r.pRealBar), pu.label))
                                    add(TapeOutputOption("Ideal P", "nRT / V", pu.fromBar(r.pIdealBar), pu.label))
                                    add(TapeOutputOption("Z", "PV / (nRT)", r.compressibilityZ, "none"))
                                } else {
                                    add(TapeOutputOption("Real n", "Van der Waals n", r.nMol, "mol"))
                                    r.gasMassGrams?.let { add(TapeOutputOption("Gas Mass", "n × MW", it, "g")) }
                                    add(TapeOutputOption("Z", "PV / (nRT)", r.compressibilityZ, "none"))
                                }
                            }
                        } else {
                            when (state.ccMode) {
                                CcMode.VACUUM_BP -> state.ccResult?.let { r ->
                                    val tu = state.ccTempUnit
                                    add(TapeOutputOption("T₂ (BP)", "Clausius-Clapeyron T₂", tu.fromKelvin(r.t2K), tu.label))
                                    add(TapeOutputOption("ΔT Shift", "T₁ − T₂", r.deltaTempC, "°C"))
                                }
                                CcMode.TARGET_VACUUM -> state.ccResult?.let { r ->
                                    val pu = state.ccPressureUnit
                                    add(TapeOutputOption("P₂ (Vac)", "Clausius-Clapeyron P₂", pu.fromMbar(r.p2Mbar), pu.shortLabel))
                                    add(TapeOutputOption("T₂", "Target Temp", state.ccTempUnit.fromKelvin(r.t2K), state.ccTempUnit.label))
                                }
                                CcMode.FIT_DHVAP -> state.ccFitResult?.let { fit ->
                                    add(TapeOutputOption("ΔH_vap", "−slope × R", fit.deltaHvapKj, "kJ/mol"))
                                    add(TapeOutputOption("R²", "Linear fit R²", fit.rSquared, "none"))
                                    fit.predictedNormalBpC?.let { add(TapeOutputOption("Est. BP", "T at 1 atm", it, "°C")) }
                                }
                            }
                        }
                    }
                }
                SmartLabTapeReturnBar(
                    options = options,
                    selectionKey = "${state.selectedTab}_${state.vdwSolveMode}_${state.ccMode}",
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
                            hint = "Calculate real gas P, n, Z, vacuum BP, or ΔH_vap, then return your chosen output to Tape."
                        )
                    }
                }
            }
            PrimaryTabRow(
                selectedTabIndex = state.selectedTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = state.selectedTab == 0,
                    onClick = { viewModel.setSelectedTab(0) },
                    text = {
                        Text(
                            text = "Van der Waals Eq",
                            maxLines = 1,
                            fontWeight = if (state.selectedTab == 0) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier.testTag("real_gases_tab_0")
                )
                Tab(
                    selected = state.selectedTab == 1,
                    onClick = { viewModel.setSelectedTab(1) },
                    text = {
                        Text(
                            text = "Clausius-Clapeyron",
                            maxLines = 1,
                            fontWeight = if (state.selectedTab == 1) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier.testTag("real_gases_tab_1")
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (state.selectedTab == 0) {
                        VanDerWaalsTabContent(
                            state = state,
                            viewModel = viewModel,
                            onCopy = onCopyText
                        )
                    } else {
                        ClausiusClapeyronTabContent(
                            state = state,
                            viewModel = viewModel,
                            onCopy = onCopyText
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Real Gases & Phase Equilibria",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice guide for Van der Waals isotherms & rotary evaporator setup coming soon"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Real Gases & Phase Equilibria",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = listOf(
                "Van der Waals Equation" to
                    "[P + a(n/V)²](V − nb) = nRT accounts for intermolecular attraction (a) and finite molecular excluded volume (b). Deviations from ideal gas behavior are summarized by the compressibility factor Z = PV/(nRT).",
                "Critical Constants & Supercritical Fluid" to
                    "When both T > Tc and P > Pc, a substance enters the supercritical fluid state with no distinct liquid/gas phase boundary.",
                "Clausius-Clapeyron & Rotavap Delta-20 Rule" to
                    "ln(P₂/P₁) = −(ΔH_vap / R)·(1/T₂ − 1/T₁) predicts vapor pressure and boiling point shifts under vacuum. Standard rotavap setup uses bath = T_vap + 20 °C and condenser ≤ T_vap − 20 °C."
            )
        )
    }
}

private fun copyToClipboard(context: Context, text: String, label: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    clipboard.setPrimaryClip(clip)
}
