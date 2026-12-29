package com.example.ui.calculators.physical.electro

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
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
import androidx.compose.ui.text.font.FontFamily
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
import com.example.ui.theme.TextDark
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElectrochemistryScreen(
    viewModel: ElectrochemistryViewModel,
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
        viewModel.consumeIncomingRefElectrodeHandoff()?.let { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    val tabs = listOf("Nernst Eq", "Cell Builder", "Faraday & Plating", "Ref Electrodes")

    val onCopyText: (String, String) -> Unit = { text, label ->
        copyElectroToClipboard(context, text, label)
        scope.launch { snackbarHostState.showSnackbar("$label copied") }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Electrochemistry & Nernst",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Nernst, Cell Builder, Plating & Ref Electrodes",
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
                        modifier = Modifier.testTag("electro_back_button")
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
                                val summary = viewModel.buildShareSummary()
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Electrochemistry & Nernst Summary")
                                    putExtra(Intent.EXTRA_TEXT, summary)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Electrochemistry Summary"))
                            },
                            modifier = Modifier.testTag("electro_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share Summary"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Electrochemistry
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("electro_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Electrochemistry
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("electro_science_info_button")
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
                        when (state.selectedTab) {
                            0 -> state.nernstResult?.let { r ->
                                add(TapeOutputOption("E_cell", "Nernst E_cell", r.eCell, "V"))
                                add(TapeOutputOption("ΔG", "−n·F·E_cell", r.deltaGKj, "kJ/mol"))
                                add(TapeOutputOption("ΔG°", "−n·F·E°_cell", r.deltaG0Kj, "kJ/mol"))
                                add(TapeOutputOption("log₁₀(Kₑq)", "n·E°/(0.05916)", r.log10Keq, "none"))
                            }
                            1 -> state.builtCellResult?.let { b ->
                                add(TapeOutputOption("E°cell", "E°cathode − E°anode", b.e0Cell, "V"))
                                add(TapeOutputOption("ΔG°", "−n·F·E°cell", b.deltaG0Kj, "kJ/mol"))
                                add(TapeOutputOption("n (e⁻)", "Redox LCM electrons", b.nElectrons.toDouble(), "eq"))
                            }
                            2 -> state.faradayResult?.let { r ->
                                when (r.mode) {
                                    FaradaySolveMode.MASS_THICKNESS -> {
                                        add(TapeOutputOption("Mass", "η·I·t·M / (n·F)", r.massGrams, "g"))
                                        add(TapeOutputOption("Charge", "I × t", r.chargeCoulombs, "C"))
                                        r.thicknessUm?.let {
                                            if (it < 1.0 && r.thicknessNm != null) {
                                                add(TapeOutputOption("Thickness", "m / (ρ·A)", r.thicknessNm, "nm"))
                                            } else {
                                                add(TapeOutputOption("Thickness", "m / (ρ·A)", it, "µm"))
                                            }
                                        }
                                        r.stpGasVolumeMl?.let { add(TapeOutputOption("Gas Vol (STP)", "n × 22414 mL", it, "mL")) }
                                    }
                                    FaradaySolveMode.TIME_REQUIRED -> {
                                        add(TapeOutputOption("Time (min)", "Q / I", r.timeSeconds / 60.0, "min"))
                                        add(TapeOutputOption("Time (s)", "Q / I", r.timeSeconds, "s"))
                                        add(TapeOutputOption("Charge", "m·n·F / (M·η)", r.chargeCoulombs, "C"))
                                    }
                                    FaradaySolveMode.CURRENT_REQUIRED -> {
                                        add(TapeOutputOption("Current", "Q / t", r.currentAmps, "A"))
                                        add(TapeOutputOption("Charge", "m·n·F / (M·η)", r.chargeCoulombs, "C"))
                                        r.currentDensityMaCm2?.let { add(TapeOutputOption("j", "I / A", it, "mA/cm²")) }
                                    }
                                }
                            }
                            else -> state.refConversionResult?.let { r ->
                                add(TapeOutputOption("E vs ${r.toRef.shortLabel}", "Ref conversion (V)", r.convertedPotentialV, "V"))
                                add(TapeOutputOption("E (mV)", "Ref conversion (mV)", r.convertedPotentialMv, "mV"))
                                add(TapeOutputOption("E vs SHE", "vs SHE", r.potentialVsSheV, "V"))
                            }
                        }
                    }
                }
                SmartLabTapeReturnBar(
                    options = options,
                    selectionKey = "${state.selectedTab}_${state.faradaySolveMode}",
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
                            hint = "Select E_cell, ΔG, mass, charge, or converted potential below to return directly to Tape."
                        )
                    }
                }
            }
            PrimaryScrollableTabRow(
                selectedTabIndex = state.selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                edgePadding = 12.dp
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = state.selectedTab == index,
                        onClick = { viewModel.setSelectedTab(index) },
                        text = {
                            Text(
                                text = title,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (state.selectedTab == index) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("electro_tab_$index")
                    )
                }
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
                    when (state.selectedTab) {
                        0 -> NernstTabContent(
                            state = state,
                            viewModel = viewModel,
                            onCopy = onCopyText
                        )
                        1 -> CellBuilderTabContent(
                            state = state,
                            viewModel = viewModel,
                            onSendToNernst = {
                                if (viewModel.transferBuiltCellToNernst()) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Sent E°cell & n to Nernst Eq tab")
                                    }
                                }
                            }
                        )
                        2 -> FaradayTabContent(
                            state = state,
                            viewModel = viewModel,
                            onCopy = onCopyText
                        )
                        else -> RefElectrodesTabContent(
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
            toolName = "Electrochemistry & Nernst",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for Nernst, Cell Builder & Faraday's Law coming soon"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Electrochemistry & Nernst",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = listOf(
                "Nernst Equation" to
                    "E_cell = E°_cell − (2.302585·R·T / nF)·log₁₀(Q). At 25 °C (298.15 K), the slope is −59.16/n mV per decade of Q. Positive E_cell denotes a spontaneous Galvanic cell.",
                "Free Energy & Equilibrium" to
                    "ΔG = −nFE_cell links electrical potential to thermodynamic spontaneity, while log₁₀(Kₑq) = nE°_cell / (2.302585·RT/F).",
                "Standard Cell Synthesis & IUPAC Notation" to
                    "E°_cell = E°_cathode − E°_anode. Overall balanced redox equations use the least common multiple (LCM) of electrons transferred. Anode sits on the left and cathode on the right of the salt bridge (||).",
                "Faraday's Law & Film Thickness" to
                    "m = (η/100)·(I·t·M)/(n·F) includes Faradaic efficiency η. Film thickness is d = m/(ρ·A), current density is j = I/A, and gas volume uses 22.414 L/mol at STP.",
                "Reference Electrode Conversion" to
                    "E(vs. SHE) = E(vs. Ref) + E°_Ref. For RHE, E(vs. RHE) = E(vs. SHE) + (2.302585·RT/F)·pH (59.16 mV/pH at 25 °C)."
            )
        )
    }
}

@Composable
internal fun ElectroStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = BackgroundLight,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun ElectroCollapsibleMath(
    expanded: Boolean,
    onToggle: () -> Unit,
    mathText: String,
    testTag: String
) {
    if (mathText.isBlank()) return
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() }
                .padding(vertical = 8.dp)
                .testTag(testTag),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (expanded) "Hide Step-by-Step Math" else "Show Step-by-Step Math",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryPurple
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = PrimaryPurple
            )
        }
        AnimatedVisibility(visible = expanded) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BackgroundLight,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Text(
                    text = mathText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = TextDark,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

private fun copyElectroToClipboard(context: Context, text: String, label: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
