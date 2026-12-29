package com.example.ui.calculators.xrd

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ui.components.imageprep.ImagePrepMode
import com.example.ui.components.imageprep.rememberLabImageImporter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.roundToInt

private val PeakTealAccent = Color(0xFF00695C)
private val FwhmMagentaAccent = Color(0xFFD81B60)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XrdPhaseAnalyzerScreen(
    viewModel: XrdViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var isShowingEditor by rememberSaveable { mutableStateOf(false) }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        viewModel.initialize(context)
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushPendingSave()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.flushPendingSave()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Screen 1: Dedicated "XRD Patterns" landing list screen
    if (!isShowingEditor) {
        XrdProfilesScreen(
            profiles = state.savedProfiles,
            onBack = {
                viewModel.flushPendingSave()
                onBack()
            },
            onSelectProfile = { profile ->
                viewModel.openPattern(profile.id)
                isShowingEditor = true
            },
            onCreateProfile = { title, anode, notes ->
                viewModel.createPattern(title, anode, notes)
                isShowingEditor = true
            },
            onUpdateProfileMetadata = { id, title, anode, notes ->
                viewModel.updatePatternMetadata(id, title, anode, notes)
            },
            onDeleteProfile = { id ->
                viewModel.deletePattern(id)
            }
        )
        return
    }

    BackHandler {
        viewModel.flushPendingSave()
        isShowingEditor = false
    }

    Scaffold(
        containerColor = BackgroundLight,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "XRD Phase Analyzer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Digitizer, Phase ID & Crystallite Size",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.flushPendingSave()
                            isShowingEditor = false
                        },
                        modifier = Modifier.testTag("xrd_editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to XRD Patterns")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                val report = XrdReportExporter.buildReport(
                                    state = state,
                                    scherrerResult = state.scherrerAnalysis,
                                    ciResult = state.crystallinityResult
                                )
                                val subject = "${state.activeProfile?.title ?: "XRD Pattern"} — ${state.activeTab.title}"
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, subject)
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Export XRD Report"))
                                }.onFailure {
                                    Toast.makeText(context, "No share app available.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.testTag("xrd_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share XRD Report")
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for XRD Phase Analyzer
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("xrd_audio_guide_button")
                        ) {
                            Icon(Icons.Outlined.HelpOutline, contentDescription = "Audio Guide")
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for XRD Phase Analyzer
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("xrd_science_info_button")
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, contentDescription = "Science Info")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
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
                XrdTab.entries.forEach { tab ->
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
                        modifier = Modifier.testTag("xrd_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (state.activeTab) {
                XrdTab.DIGITIZER_PEAKS -> XrdDigitizerTab(
                    state = state,
                    viewModel = viewModel,
                    onGoToPhaseId = { viewModel.selectTab(XrdTab.PHASE_ID) }
                )

                XrdTab.PHASE_ID -> XrdPhaseIdTab(
                    state = state,
                    viewModel = viewModel,
                    onJumpToCanvas = { viewModel.selectTab(XrdTab.DIGITIZER_PEAKS) }
                )

                XrdTab.SCHERRER_WH -> XrdScherrerTab(
                    state = state,
                    viewModel = viewModel
                )
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "XRD Phase Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for digitizing XRD patterns, peak picking, and phase ID coming soon"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind XRD Phase Analyzer",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Bragg's Law" to
                    "d = λ / (2 sin θ). Every picked peak angle 2θ converts accurately into interplanar spacing d (Å) using the selected X-ray anode wavelength.",
                "Free 2D Calibration" to
                    "Dragging the 3 corner crosshairs (Origin, 2θ Max, I Max) onto photographed axis ticks builds an affine 2×2 transform that corrects tilted screenshots.",
                "FWHM Measurement" to
                    "Peak breadth β (Full Width at Half Maximum) is extracted automatically in Raw XY mode or manually via horizontal half-maximum calipers on photographed patterns."
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun XrdDigitizerTab(
    state: XrdUiState,
    viewModel: XrdViewModel,
    onGoToPhaseId: () -> Unit
) {
    val context = LocalContext.current
    val viewportState = rememberXrdViewportState()

    var sampleMenuExpanded by remember { mutableStateOf(false) }
    var actionsMenuExpanded by remember { mutableStateOf(false) }
    var showXyImportDialog by remember { mutableStateOf(false) }
    var showCustomLambdaDialog by remember { mutableStateOf(false) }
    var editingBound by remember { mutableStateOf<XrdAxisBoundField?>(null) }
    var editingPeak by remember { mutableStateOf<XrdPeak?>(null) }

    var lastImportedImageUri by remember { mutableStateOf<Uri?>(null) }

    // Universal image importer (Perspective + Optional Scan Enhance)
    val imageImporter = rememberLabImageImporter(
        mode = ImagePrepMode.CHART_OR_SPECTRUM
    ) { uri: Uri ->
        lastImportedImageUri = uri
        runCatching {
            val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { d, _, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    d.isMutableRequired = true
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            decoded.copy(Bitmap.Config.ARGB_8888, true)
        }.onSuccess { bmp ->
            viewportState.reset()
            viewModel.setImportedBitmap(bmp)
        }.onFailure {
            Toast.makeText(context, "Could not load selected image.", Toast.LENGTH_SHORT).show()
        }
    }

    // Zero-permission SAF document picker for .xy / .txt / .csv diffractometer files
    val xyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.onSuccess { text ->
                viewportState.reset()
                viewModel.importRawXyText(text, sourceLabel = "file")
            }.onFailure {
                Toast.makeText(context, "Could not read selected file.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .testTag("xrd_digitizer_tab_list"),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Controls Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Row 1: Action Buttons
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box {
                                FilledTonalButton(
                                    onClick = { sampleMenuExpanded = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("xrd_sample_button")
                                ) {
                                    Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Sample XRD", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                DropdownMenu(
                                    expanded = sampleMenuExpanded,
                                    onDismissRequest = { sampleMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Anatase TiO₂ (Photo Plot)") },
                                        leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                                        onClick = {
                                            sampleMenuExpanded = false
                                            viewportState.reset()
                                            viewModel.loadSampleXrd(asRawXy = false)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Anatase TiO₂ (Raw XY Curve)") },
                                        leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                                        onClick = {
                                            sampleMenuExpanded = false
                                            viewportState.reset()
                                            viewModel.loadSampleXrd(asRawXy = true)
                                        }
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { imageImporter.launchGallery() },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("xrd_import_photo_button")
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Import Photo", style = MaterialTheme.typography.labelMedium)
                            }

                            OutlinedButton(
                                onClick = { showXyImportDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("xrd_import_xy_button")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Import / Paste XY", style = MaterialTheme.typography.labelMedium)
                            }

                            Box {
                                OutlinedButton(
                                    onClick = { actionsMenuExpanded = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("xrd_actions_menu_button")
                                ) {
                                    Text("Actions", style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                DropdownMenu(
                                    expanded = actionsMenuExpanded,
                                    onDismissRequest = { actionsMenuExpanded = false }
                                ) {
                                    if (lastImportedImageUri != null) {
                                        DropdownMenuItem(
                                            text = { Text("Crop / Straighten") },
                                            onClick = {
                                                actionsMenuExpanded = false
                                                lastImportedImageUri?.let { imageImporter.openEditorDirectly(it) }
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Auto-Normalize I/I₀") },
                                        enabled = state.peaks.isNotEmpty(),
                                        onClick = {
                                            actionsMenuExpanded = false
                                            viewModel.autoNormalizePeaks()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Reset Calibration") },
                                        onClick = {
                                            actionsMenuExpanded = false
                                            viewModel.resetCalibration()
                                        }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Clear Peaks", color = MaterialTheme.colorScheme.error) },
                                        enabled = state.peaks.isNotEmpty(),
                                        onClick = {
                                            actionsMenuExpanded = false
                                            viewModel.clearPeaks()
                                        }
                                    )
                                }
                            }
                        }

                        // Row 2: Radiation Anode Source (λ) Pill Selector
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = String.format(Locale.US, "X-Ray Anode Source (λ = %.4f Å)", state.effectiveLambdaA),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                XrdAnode.entries.forEach { anode ->
                                    val selected = state.anode == anode
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            if (anode == XrdAnode.CUSTOM) showCustomLambdaDialog = true
                                            else viewModel.setAnode(anode)
                                        },
                                        label = {
                                            Text(
                                                text = if (anode == XrdAnode.CUSTOM && selected) {
                                                    String.format(Locale.US, "λ = %.4f Å", state.customLambdaA)
                                                } else anode.displayLabel,
                                                maxLines = 1,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                            selectedLabelColor = PrimaryPurple
                                        ),
                                        modifier = Modifier.testTag("xrd_anode_${anode.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        // Row 3: Digitizer Mode Chips (Calibrate | Pick Peaks | Measure FWHM)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            XrdDigitizerMode.entries.forEach { mode ->
                                val selected = state.activeMode == mode
                                val accent = when (mode) {
                                    XrdDigitizerMode.CALIBRATE -> Color(0xFFE65100)
                                    XrdDigitizerMode.PICK_PEAKS -> PeakTealAccent
                                    XrdDigitizerMode.MEASURE_FWHM -> FwhmMagentaAccent
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        viewModel.selectMode(mode)
                                        if (mode == XrdDigitizerMode.MEASURE_FWHM) {
                                            val targetId = state.selectedPeakId ?: state.peaks.maxByOrNull { it.relIntensity }?.id
                                            targetId?.let(viewModel::ensureFwhmCalipersForPeak)
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = if (mode == XrdDigitizerMode.PICK_PEAKS && state.peaks.isNotEmpty()) {
                                                "Pick Peaks (${state.peaks.size})"
                                            } else mode.label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.14f),
                                        selectedLabelColor = accent
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("xrd_mode_${mode.name.lowercase()}")
                                )
                            }
                        }

                        // Optional Raw XY Auto-Peak Finder Prominence Control
                        AnimatedVisibility(visible = state.sourceMode == XrdSourceMode.RAW_XY && state.rawXyPoints.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ScienceBlue.copy(alpha = 0.08f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Auto-Peak Prominence ≥ ${String.format(Locale.US, "%.0f", state.prominencePct)}%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = ScienceBlue
                                        )
                                        FilledTonalButton(
                                            onClick = viewModel::runAutoPeakFinder,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("xrd_auto_find_peaks_button")
                                        ) {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Find Peaks", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Slider(
                                        value = state.prominencePct.toFloat(),
                                        onValueChange = { viewModel.updateProminenceThreshold(it.toDouble()) },
                                        valueRange = 2f..35f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = ScienceBlue,
                                            activeTrackColor = ScienceBlue
                                        )
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = OutlineColor.copy(alpha = 0.7f))

                        // Row 4: Editable 2×2 Axis Bounds Pills
                        val cal = state.calibration
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                XrdBoundPill(
                                    label = "2θ Min",
                                    value = "${XrdMathEngine.formatCompact(cal.twoThetaMin, 1)}°",
                                    onClick = { editingBound = XrdAxisBoundField.TWO_THETA_MIN },
                                    modifier = Modifier.weight(1f)
                                )
                                XrdBoundPill(
                                    label = "2θ Max",
                                    value = "${XrdMathEngine.formatCompact(cal.twoThetaMax, 1)}°",
                                    onClick = { editingBound = XrdAxisBoundField.TWO_THETA_MAX },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                XrdBoundPill(
                                    label = "I Min",
                                    value = XrdMathEngine.formatCompact(cal.intensityMin, 0),
                                    onClick = { editingBound = XrdAxisBoundField.INTENSITY_MIN },
                                    modifier = Modifier.weight(1f)
                                )
                                XrdBoundPill(
                                    label = "I Max",
                                    value = XrdMathEngine.formatCompact(cal.intensityMax, 0),
                                    onClick = { editingBound = XrdAxisBoundField.INTENSITY_MAX },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Canvas Card with External Compact Zoom Toolbar ABOVE the frame
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        // External Zoom Toolbar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = PrimaryPurple.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "${state.activeMode.label} · ${state.sourceMode.label}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = PrimaryPurple,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewportState.stepZoom(1f / 1.35f) },
                                    modifier = Modifier.testTag("xrd_zoom_out_button")
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Zoom out")
                                }
                                Text(
                                    text = "${(viewportState.zoomScale * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    modifier = Modifier
                                        .clickable { viewportState.reset() }
                                        .padding(horizontal = 4.dp)
                                )
                                IconButton(
                                    onClick = { viewportState.stepZoom(1.35f) },
                                    modifier = Modifier.testTag("xrd_zoom_in_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Zoom in")
                                }
                                IconButton(
                                    onClick = viewModel::toggleZoomPanLock,
                                    modifier = Modifier.testTag("xrd_zoom_lock_button")
                                ) {
                                    Icon(
                                        imageVector = if (state.isZoomPanLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = if (state.isZoomPanLocked) "Unlock pan" else "Lock pan",
                                        tint = if (state.isZoomPanLocked) PrimaryPurple else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = OutlineColor.copy(alpha = 0.6f))

                        XrdDigitizerCanvas(
                            bitmap = state.activeBitmap,
                            rawXyPoints = state.rawXyPoints,
                            sourceMode = state.sourceMode,
                            calibration = state.calibration,
                            mode = state.activeMode,
                            selectedCorner = state.selectedCorner,
                            peaks = state.peaks,
                            selectedPeakId = state.selectedPeakId,
                            isZoomPanLocked = state.isZoomPanLocked,
                            viewportState = viewportState,
                            overlayPhases = state.overlayPhases,
                            onSelectCorner = viewModel::selectCorner,
                            onMoveCorner = viewModel::moveCalibrationCorner,
                            onAddPeakAtNorm = viewModel::addPeakAtNorm,
                            onMovePeakToNorm = viewModel::movePeakToNorm,
                            onSelectPeak = { id ->
                                viewModel.selectPeak(id)
                                if (state.activeMode == XrdDigitizerMode.MEASURE_FWHM && id != null) {
                                    viewModel.ensureFwhmCalipersForPeak(id)
                                }
                            },
                            onUpdateFwhmCalipers = viewModel::updatePeakFwhmCalipers,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1200f / 720f)
                        )

                        // Compact live Stick Pattern Overlay legend bar (shown when 1–3 phases selected in Tab 2)
                        if (state.overlayPhaseIds.isNotEmpty()) {
                            HorizontalDivider(color = OutlineColor.copy(alpha = 0.6f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    state.overlayPhases.forEach { ov ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .background(Color(ov.colorArgb.toInt()), CircleShape)
                                            )
                                            Text(
                                                text = ov.phaseName,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = TextDark,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    if (!state.showStickOverlay) {
                                        Text(
                                            text = "Sticks hidden (${state.overlayPhaseIds.size})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                FilterChip(
                                    selected = state.showStickOverlay,
                                    onClick = viewModel::toggleShowStickOverlay,
                                    label = {
                                        Text(
                                            if (state.showStickOverlay) "Hide Sticks" else "Show Sticks",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    modifier = Modifier.testTag("xrd_toggle_sticks_chip")
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Precision Nudge Pill (shown when a peak is selected)
            state.selectedPeak?.let { selPeak ->
                item {
                    XrdPeakNudgePill(
                        peak = selPeak,
                        wavelengthA = state.effectiveLambdaA,
                        onNudge = viewModel::nudgeSelectedPeak,
                        onDelete = { viewModel.deletePeak(selPeak.id) },
                        onClose = { viewModel.selectPeak(null) }
                    )
                }
            }

            // Live Extracted Peak Table
            item {
                XrdPeakTableCard(
                    peaks = state.sortedPeaks,
                    selectedPeakId = state.selectedPeakId,
                    assignedPeakIds = state.assignedPeakIds,
                    sortMode = state.sortMode,
                    wavelengthA = state.effectiveLambdaA,
                    onSelectSortMode = viewModel::setSortMode,
                    onSelectPeak = { id ->
                        viewModel.selectPeak(id)
                        if (state.activeMode == XrdDigitizerMode.MEASURE_FWHM) {
                            viewModel.ensureFwhmCalipersForPeak(id)
                        }
                    },
                    onEditPeak = { editingPeak = it },
                    onDeletePeak = viewModel::deletePeak
                )
            }

            // Bottom CTA -> Tab 2 Phase ID
            item {
                Button(
                    onClick = onGoToPhaseId,
                    colors = ButtonDefaults.buttonColors(containerColor = ScienceTeal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("xrd_go_to_phase_id_button")
                ) {
                    Text("Identify Phase (Search–Match)", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    editingBound?.let { field ->
        val curVal = when (field) {
            XrdAxisBoundField.TWO_THETA_MIN -> state.calibration.twoThetaMin
            XrdAxisBoundField.TWO_THETA_MAX -> state.calibration.twoThetaMax
            XrdAxisBoundField.INTENSITY_MIN -> state.calibration.intensityMin
            XrdAxisBoundField.INTENSITY_MAX -> state.calibration.intensityMax
        }
        XrdAxisBoundDialog(
            field = field,
            currentValue = curVal,
            onDismiss = { editingBound = null },
            onConfirm = { raw -> viewModel.updateAxisBound(field, raw) }
        )
    }

    if (showCustomLambdaDialog) {
        XrdCustomLambdaDialog(
            currentLambdaA = state.customLambdaA,
            onDismiss = { showCustomLambdaDialog = false },
            onConfirm = { raw -> viewModel.setCustomLambda(raw) }
        )
    }

    editingPeak?.let { pk ->
        XrdEditPeakDialog(
            peak = pk,
            onDismiss = { editingPeak = null },
            onConfirm = { tt, relI, fwhm -> viewModel.updatePeakManual(pk.id, tt, relI, fwhm) }
        )
    }

    if (showXyImportDialog) {
        XrdImportXyDialog(
            onDismiss = { showXyImportDialog = false },
            onPickFile = { xyFileLauncher.launch(arrayOf("text/*", "*/*")) },
            onPasteImport = { raw ->
                viewportState.reset()
                viewModel.importRawXyText(raw, sourceLabel = "pasted text")
            }
        )
    }
}

@Composable
private fun XrdBoundPill(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, OutlineColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                ),
                color = TextDark
            )
        }
    }
}

@Composable
private fun XrdPlaceholderTab(
    icon: ImageVector,
    title: String,
    message: String,
    accentColor: Color,
    peakCount: Int
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, OutlineColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(accentColor.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(28.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextDark
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (peakCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = "$peakCount extracted peak(s) ready from Tab 1",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}
