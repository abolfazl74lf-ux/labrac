package com.example.ui.calculators.voltammetry

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import java.util.Locale

val VoltammetryScienceInfoSections: List<Pair<String, String>> = listOf(
    "2D Affine Axis Calibration" to
        "Placing Origin (E Min, I Min), E Max, and I Max computes a full 2×2 affine transform matrix, correcting both aspect distortion and slight camera tilt when digitizing photographed voltammograms, Tafel plots, or GCD curves.",
    "Reversible Redox Peak Metrics" to
        "For a Nernstian reversible couple at 25 °C, ΔEp = |Epa − Epc| ≈ 59.16 / n mV, E½ = (Epa + Epc)/2, and |Ipa/Ipc| ≈ 1.0. Baseline anchors (BL-a, BL-c) yield baseline-corrected peak currents.",
    "Randles–Ševčík, Tafel & GCD Energy" to
        "Ip = 0.4463 n^(3/2) F^(3/2) (RT)^(-1/2) A D^(1/2) C ν^(1/2) yields ECSA or D. Tafel slope b = 2.303 RT / (αF) reports η₁₀/η₁₀₀ and ASTM G102 corrosion rate. GCD computes Cs, Qs, E, P, ESR = ΔV_IR / (2I), and Coulombic efficiency ηc."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoltammetryDigitizerScreen(
    viewModel: VoltammetryViewModel,
    onBack: () -> Unit,
    onOpenRefElectrodes: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val randlesPoints by ElectrochemDigitizerBridge.randlesPoints.collectAsState()
    val pendingSupercapLoop by ElectrochemDigitizerBridge.supercapPayload.collectAsState()
    var lastSupercapLoop by remember { mutableStateOf<SupercapLoopHandoff?>(null) }

    var randlesShareText by remember { mutableStateOf("") }
    var tafelShareText by remember { mutableStateOf("") }
    var supercapShareText by remember { mutableStateOf("") }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceInfoSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.activeTab, pendingSupercapLoop) {
        if (uiState.activeTab == VoltammetryTab.SUPERCAP_GCD && pendingSupercapLoop != null) {
            lastSupercapLoop = ElectrochemDigitizerBridge.consumeSupercapPayload()
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importImageUri(uri)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearStatusMessage()
        }
    }

    val activeProfile = uiState.activeProfile
    if (activeProfile == null) {
        VoltammetryProfilesScreen(
            profiles = uiState.profiles,
            onBack = onBack,
            onSelectProfile = { profile -> viewModel.openProfile(profile.id) },
            onCreateProfile = { title, type, rate, ref, notes ->
                viewModel.createProfile(title, type, rate, ref, notes)
            },
            onUpdateProfileMetadata = { id, title, type, rate, ref, notes ->
                viewModel.updateProfileMetadata(id, title, type, rate, ref, notes)
            },
            onDeleteProfile = { id -> viewModel.deleteProfile(id) }
        )
        return
    }

    BackHandler {
        viewModel.closeEditor()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Voltammetry Digitizer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "CV, Randles–Ševčík, Tafel & Supercap",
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
                        modifier = Modifier.testTag("voltammetry_editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to saved scans",
                            tint = TextDark
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val exportPayload = when (uiState.activeTab) {
                                VoltammetryTab.CV_DIGITIZER -> buildCvShareReport(activeProfile)
                                VoltammetryTab.RANDLES_SEVCIK -> randlesShareText.ifBlank { "Voltammetry Digitizer — Randles–Ševčík" }
                                VoltammetryTab.TAFEL -> tafelShareText.ifBlank { "Voltammetry Digitizer — Tafel & Overpotential" }
                                VoltammetryTab.SUPERCAP_GCD -> supercapShareText.ifBlank { "Voltammetry Digitizer — Supercap & Battery GCD" }
                            }
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Voltammetry Digitizer — ${uiState.activeTab.title}")
                                putExtra(Intent.EXTRA_TEXT, exportPayload)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share ${uiState.activeTab.title} Report & CSV"))
                        },
                        modifier = Modifier.testTag("voltammetry_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share summary and CSV",
                            tint = TextDark
                        )
                    }
                    // TODO: Connect audio guide for Voltammetry Digitizer
                    IconButton(
                        onClick = { showAudioGuideSheet = true },
                        modifier = Modifier.testTag("voltammetry_help_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = "Audio guide",
                            tint = TextDark
                        )
                    }
                    // TODO: Connect science info dialog/sheet for Voltammetry Digitizer
                    IconButton(
                        onClick = { showScienceInfoSheet = true },
                        modifier = Modifier.testTag("voltammetry_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = "Science info",
                            tint = TextDark
                        )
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
            PrimaryScrollableTabRow(
                selectedTabIndex = uiState.activeTab.ordinal,
                containerColor = Color.White,
                contentColor = PrimaryPurple,
                edgePadding = 12.dp
            ) {
                VoltammetryTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            val badge = if (tab == VoltammetryTab.RANDLES_SEVCIK && randlesPoints.isNotEmpty()) {
                                "${tab.title} (${randlesPoints.size})"
                            } else tab.title
                            Text(
                                text = badge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (uiState.activeTab == tab) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("voltammetry_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (uiState.activeTab) {
                VoltammetryTab.CV_DIGITIZER -> CvDigitizerTab(
                    uiState = uiState,
                    profile = activeProfile,
                    onLoadSampleCv = { viewModel.loadSampleCv() },
                    onPickImage = {
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onImportCsv = { raw -> viewModel.importCsvText(raw) },
                    onClearTrace = { viewModel.clearTrace() },
                    onClearPeaks = { viewModel.clearPeaks() },
                    onResetCalibration = { viewModel.resetCalibration() },
                    onToolModeChange = { viewModel.setToolMode(it) },
                    onPeakKindChange = { viewModel.setActivePeakKind(it) },
                    onUpdateScanMetadata = { rate, n, cur, pot, ref, mass, clearMass, area, clearArea ->
                        viewModel.updateScanMetadata(rate, n, cur, pot, ref, mass, clearMass, area, clearArea)
                    },
                    onUpdateAxisBound = { field, value -> viewModel.updateAxisBound(field, value) },
                    onSelectCorner = { viewModel.selectCorner(it) },
                    onUpdateCorner = { c, pt, persist -> viewModel.updateCalibrationCorner(c, pt, persist) },
                    onBeginTraceUndo = { viewModel.beginTraceUndoSnapshot() },
                    onCommitTraceStroke = { pts -> viewModel.commitFreehandTraceLoop(pts) },
                    onInsertTraceNode = { idx, pt -> viewModel.insertTraceNodeOnLoop(idx, pt) },
                    onSelectNode = { viewModel.selectNode(it) },
                    onMoveTraceNode = { id, pt, persist -> viewModel.moveTraceNode(id, pt, persist) },
                    onUndoLastTraceNode = { viewModel.undoLastTraceNode() },
                    onPlacePeakPin = { kind, pt -> viewModel.placeOrReplacePeakPin(kind, pt) },
                    onSelectPeak = { viewModel.selectPeak(it) },
                    onMovePeakPin = { id, pt, persist -> viewModel.movePeakPin(id, pt, persist) },
                    onToggleZoomPanLock = { viewModel.toggleZoomPanLock() },
                    onAddToRandles = {
                        if (viewModel.sendCurrentPeaksToRandles()) {
                            scope.launch {
                                val res = snackbarHostState.showSnackbar(
                                    message = "Added (${VoltammetryMathEngine.formatCompact(activeProfile.scanRateMvS, 1)} mV/s, Ip) to Randles–Ševčík",
                                    actionLabel = "View Tab 2",
                                    duration = SnackbarDuration.Short
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    viewModel.selectTab(VoltammetryTab.RANDLES_SEVCIK)
                                }
                            }
                        }
                    },
                    onSendLoopToSupercap = {
                        if (viewModel.sendCurrentLoopToSupercap()) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Loop area sent to Supercap / GCD tab")
                            }
                        }
                    },
                    onConvertEHalfToRef = {
                        if (viewModel.sendEHalfToRefConverter()) {
                            onOpenRefElectrodes()
                        }
                    }
                )

                VoltammetryTab.RANDLES_SEVCIK -> RandlesSevcikTab(
                    queuedBridgePoints = randlesPoints,
                    onClearBridgeQueue = { ElectrochemDigitizerBridge.clearRandlesPoints() },
                    onShareExportChanged = { randlesShareText = it }
                )

                VoltammetryTab.TAFEL -> TafelTab(
                    onShareExportChanged = { tafelShareText = it }
                )

                VoltammetryTab.SUPERCAP_GCD -> SupercapGcdTab(
                    incomingCvLoop = lastSupercapLoop,
                    onShareExportChanged = { supercapShareText = it }
                )
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Voltammetry Digitizer",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple,
            title = "Audio Guide — Voltammetry Digitizer",
            subtitle = "Voice walkthrough covering CV calibration, Randles–Ševčík, Tafel & Supercap GCD"
        )
    }

    if (showScienceInfoSheet) {
        ToolScienceSheet(
            title = "Science Behind Voltammetry & Cell Analysis",
            onDismiss = { showScienceInfoSheet = false },
            accentColor = PrimaryPurple,
            sections = VoltammetryScienceInfoSections
        )
    }
}

private fun buildCvShareReport(profile: VoltammetryScanProfile): String = buildString {
    val m = VoltammetryMathEngine.computeCvMetrics(profile)
    val pUnit = profile.potentialUnitEnum().label
    val iUnit = profile.currentUnitEnum().label
    appendLine("Voltammetry Digitizer — CV Analysis Report")
    appendLine("Sample: ${profile.title}")
    appendLine("Scan Rate ν: ${VoltammetryMathEngine.formatCompact(profile.scanRateMvS, 1)} mV/s | n = ${profile.safeElectronCount()} | Ref: ${profile.refElectrodeEnum().label}")
    if (m.epa != null && m.ipaEffective != null) {
        val tag = if (m.ipaIsBaselineCorrected) "baseline-corrected" else "from I = 0"
        appendLine("Anodic Peak: Epa = ${VoltammetryMathEngine.formatCompact(m.epa, 3)} $pUnit, Ipa = ${VoltammetryMathEngine.formatCompact(m.ipaEffective, 2)} $iUnit ($tag)")
    }
    if (m.epc != null && m.ipcEffective != null) {
        val tag = if (m.ipcIsBaselineCorrected) "baseline-corrected" else "from I = 0"
        appendLine("Cathodic Peak: Epc = ${VoltammetryMathEngine.formatCompact(m.epc, 3)} $pUnit, Ipc = ${VoltammetryMathEngine.formatCompact(m.ipcEffective, 2)} $iUnit ($tag)")
    }
    m.deltaEpMv?.let { appendLine("ΔEp: ${VoltammetryMathEngine.formatCompact(it, 1)} mV (${m.reversibilityLabel.orEmpty()})") }
    m.eHalfVolts?.let { appendLine("E½: ${VoltammetryMathEngine.formatCompact(it, 3)} V vs. ${profile.refElectrodeEnum().label}") }
    m.peakCurrentRatio?.let { appendLine("|Ipa/Ipc|: ${VoltammetryMathEngine.formatCompact(it, 2)}") }
    m.loopAreaMaV?.let { appendLine("Loop Area ∮ I dE: ${VoltammetryMathEngine.formatCompact(it, 3)} ${if (m.isLoopAreaPerCm2) "mA·V/cm²" else "mA·V"}") }
    m.specificCapacitanceFg?.let { appendLine("Instant Cs: ${VoltammetryMathEngine.formatCompact(it, 1)} F/g") }
    if (profile.traceNodes.isNotEmpty()) {
        appendLine()
        appendLine("Potential_$pUnit,Current_$iUnit")
        val exportPts = VoltammetrySplineEngine.sampleClosedLoopDataPoints(
            nodes = profile.traceNodes,
            calibration = profile.calibration,
            targetSampleCount = 240
        )
        exportPts.forEach { pt ->
            appendLine("${String.format(Locale.US, "%.4f", pt.e)},${String.format(Locale.US, "%.4f", pt.i)}")
        }
    }
}
