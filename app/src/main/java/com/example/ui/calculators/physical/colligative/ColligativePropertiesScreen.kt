package com.example.ui.calculators.physical.colligative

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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColligativePropertiesScreen(
    viewModel: ColligativePropertiesViewModel,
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

    val tabs = listOf("Osmotic Pressure", "Freezing & Boiling", "Raoult's Law")

    val onCopySummary: (String, String) -> Unit = { text, label ->
        copyTextToClipboard(context, text, label)
        scope.launch { snackbarHostState.showSnackbar("$label copied") }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Colligative Properties Suite",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Osmotic Pressure, Freezing, Boiling & Raoult",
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
                        modifier = Modifier.testTag("colligative_back_button")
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
                                val (subject, report) = ColligativeEngine.buildShareReport(state)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, subject)
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Summary"))
                            },
                            modifier = Modifier.testTag("colligative_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share Summary"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Colligative Properties Suite
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("colligative_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Colligative Properties Suite
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("colligative_science_info_button")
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
                            0 -> if (state.osmoticMode == OsmoticMode.CALCULATE_PI) {
                                state.osmoticPiAtm?.let { add(TapeOutputOption("Π (atm)", "i·M·R·T", it, "atm")) }
                                state.osmoticPiKpa?.let { add(TapeOutputOption("Π (kPa)", "i·M·R·T", it, "kPa")) }
                                state.osmoticPiMmhg?.let { add(TapeOutputOption("Π (mmHg)", "i·M·R·T", it, "mmHg")) }
                                state.osmolarity?.let { add(TapeOutputOption("Osmolarity", "i·M × 1000", it * 1000.0, "mOsm/L")) }
                            } else {
                                state.osmoticSolvedMw?.let { mw ->
                                    add(TapeOutputOption("Mw", "(i·c·R·T) / Π", mw, "g/mol"))
                                    add(TapeOutputOption("Mw (kDa)", "Mw / 1000", mw / 1000.0, "kDa"))
                                }
                            }
                            1 -> if (!state.isMwSolveMode) {
                                state.deltaTf?.let { add(TapeOutputOption("ΔTf", "i·Kf·m", it, "°C")) }
                                state.newTf?.let { add(TapeOutputOption("New Tf", "Tf° − ΔTf", it, "°C")) }
                                state.deltaTb?.let { add(TapeOutputOption("ΔTb", "i·Kb·m", it, "°C")) }
                                state.newTb?.let { add(TapeOutputOption("New Tb", "Tb° + ΔTb", it, "°C")) }
                            } else {
                                state.solvedMw?.let { add(TapeOutputOption("Mw", "(i·K·m) / (ΔT·kg)", it, "g/mol")) }
                            }
                            else -> {
                                val u = state.raoultPressureUnit.label
                                if (state.raoultMode == 0) {
                                    state.solutionVaporPressure?.let { add(TapeOutputOption("P_solution", "P° − ΔP", it, u)) }
                                    state.loweredVaporPressure?.let { add(TapeOutputOption("ΔP", "χ·P°", it, u)) }
                                } else {
                                    state.totalVaporPressure?.let { add(TapeOutputOption("P_total", "xA·PA° + xB·PB°", it, u)) }
                                    state.yA?.let { add(TapeOutputOption("y_A", "PA / P_total", it, "none")) }
                                    state.yB?.let { add(TapeOutputOption("y_B", "PB / P_total", it, "none")) }
                                }
                            }
                        }
                    }
                }
                SmartLabTapeReturnBar(
                    options = options,
                    selectionKey = "${state.selectedTab}_${state.osmoticMode}_${state.isMwSolveMode}_${state.raoultMode}",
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
                            hint = "Calculate osmotic pressure, ΔTf/ΔTb, Mw, or vapor pressure, then return your chosen output to Tape."
                        )
                    }
                }
            }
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
                                fontWeight = if (state.selectedTab == index) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("colligative_tab_$index")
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
                        0 -> OsmoticTabContent(
                            state = state,
                            viewModel = viewModel,
                            onCopySummary = onCopySummary
                        )
                        1 -> FreezingBoilingTabContent(
                            state = state,
                            viewModel = viewModel,
                            onCopySummary = onCopySummary
                        )
                        else -> RaoultTabContent(
                            state = state,
                            viewModel = viewModel,
                            onCopySummary = onCopySummary
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Colligative Properties Suite",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for Osmotic Pressure, ΔTf/ΔTb & Raoult's Law coming soon"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Colligative Properties Suite",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = listOf(
                "Osmotic Pressure & Polymer Osmometry" to
                    "Π = i·M·R·T governs osmotic balance across semipermeable membranes. Human blood plasma averages 280–300 mOsm/L. For polymers/proteins, measuring Π at concentration c (g/L) gives Mw = (i·c·R·T) / Π.",
                "Freezing Point Depression & Boiling Elevation" to
                    "ΔTf = i·Kf·m lowers the freezing point while ΔTb = i·Kb·m raises the boiling point. Include the van 't Hoff factor i for electrolytes when solving unknown solute molar mass Mw.",
                "Raoult's Law & P–x–y Phase Diagram" to
                    "Non-volatile solutes lower vapor pressure by ΔP = χ_solute·P°. Ideal binary volatile mixtures obey P = x_A·P_A° + x_B·P_B° with vapor composition y_A = (x_A·P_A°) / P enriched in the more volatile component."
            )
        )
    }
}

@Composable
internal fun ColligativeResultRow(
    label: String,
    value: String,
    valueColor: Color = TextDark
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = BackgroundLight,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
internal fun ColligativeStatTile(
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
internal fun CollapsibleStepMathAccordion(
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

private fun copyTextToClipboard(context: Context, text: String, label: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
