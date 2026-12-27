package com.example.ui.calculators.ir

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ir.CalibrationAnchor
import com.example.data.ir.CalibrationPinType
import com.example.data.ir.FtIrPeak
import com.example.data.ir.IrCalibration2D
import com.example.data.ir.IrCalibrationAxis
import com.example.data.ir.IrFunctionalGroup
import com.example.data.ir.IrPeakMatch
import com.example.data.ir.IrSplineEngine
import com.example.data.ir.NormalizedPoint
import com.example.ui.calculators.ir.digitizer.CalibrationFineTuningBar
import com.example.ui.calculators.ir.digitizer.IR_MAX_ZOOM
import com.example.ui.calculators.ir.digitizer.IR_MIN_ZOOM
import com.example.ui.calculators.ir.digitizer.IrCanvasOverlay
import com.example.ui.calculators.ir.digitizer.IrOverlayColorEmerald
import com.example.ui.calculators.ir.digitizer.IrOverlayColorMagenta
import com.example.ui.calculators.ir.digitizer.IrSpectrumCanvas
import com.example.ui.calculators.ir.digitizer.PeakFineTuningBar
import com.example.ui.calculators.ir.digitizer.rememberIrViewportState
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ShareAction
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IrLookupScreen(
    viewModel: IrLookupViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Auto-resume saved workspace and trigger offline FT-IR asset database load on launch
    LaunchedEffect(Unit) {
        viewModel.loadDatabase(context.applicationContext)
        viewModel.initializeWorkspace(context)
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushSaveNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.flushSaveNow()
        }
    }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val spectrumBitmap by viewModel.spectrumBitmap.collectAsStateWithLifecycle()
    val calibration by viewModel.calibration.collectAsStateWithLifecycle()
    val digitizerUiState by viewModel.digitizerUiState.collectAsStateWithLifecycle()
    val markerYPositions by viewModel.markerYPositions.collectAsStateWithLifecycle()
    val markerNotes by viewModel.markerNotes.collectAsStateWithLifecycle()

    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val saveStatus by viewModel.saveStatus.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val libraryGroups by viewModel.libraryGroups.collectAsStateWithLifecycle()

    val matchSourceMode by viewModel.matchSourceMode.collectAsStateWithLifecycle()
    val rawXyInputText by viewModel.rawXyInputText.collectAsStateWithLifecycle()
    val parsedXySpectrum by viewModel.parsedXySpectrum.collectAsStateWithLifecycle()
    val xyParseError by viewModel.xyParseError.collectAsStateWithLifecycle()
    val compoundRegionMode by viewModel.compoundRegionMode.collectAsStateWithLifecycle()
    val compoundSearchQuery by viewModel.compoundSearchQuery.collectAsStateWithLifecycle()
    val compoundMatchResults by viewModel.compoundMatchResults.collectAsStateWithLifecycle()
    val isMatchingCompounds by viewModel.isMatchingCompounds.collectAsStateWithLifecycle()
    val overlayCompounds by viewModel.overlayCompounds.collectAsStateWithLifecycle()

    var isShowingEditor by rememberSaveable { mutableStateOf(false) }
    var canvasMode by rememberSaveable { mutableStateOf(IrCanvasMode.PEAKS) }
    var isZoomPanLocked by rememberSaveable { mutableStateOf(false) }

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var profileToEdit by remember { mutableStateOf<IrSpectrumProfile?>(null) }

    // Screen 1: Dedicated "FT-IR Spectra" landing list screen (exact match to TLC / Raman / NMR)
    if (!isShowingEditor) {
        IrProfilesScreen(
            profiles = profiles,
            onBack = {
                viewModel.flushSaveNow()
                onBack()
            },
            onSelectProfile = { profile ->
                viewModel.switchToSpectrum(profile.id)
                isShowingEditor = true
            },
            onCreateProfile = { title, samplingMode, yAxisMode, notes ->
                viewModel.createNewSpectrum(title, samplingMode, yAxisMode, notes)
                isShowingEditor = true
            },
            onUpdateProfileMetadata = { id, title, samplingMode, yAxisMode, notes ->
                viewModel.updateSpectrumMetadata(id, title, samplingMode, yAxisMode, notes)
            },
            onDeleteProfile = { id ->
                viewModel.deleteSpectrum(id)
            }
        )
        return
    }

    // Intercept system Back inside the editor to flush auto-save and return to "FT-IR Spectra"
    BackHandler {
        viewModel.flushSaveNow()
        isShowingEditor = false
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri: Uri? ->
            if (uri != null) {
                try {
                    val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val source = ImageDecoder.createSource(context.contentResolver, uri)
                        ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                            decoder.isMutableRequired = true
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                    }
                    val mutableBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true)
                    viewModel.importBitmap(mutableBitmap)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    )

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "FT-IR Spectrum Analyzer",
            title = "Audio Guide — FT-IR Spectrum Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind FT-IR Spectroscopy",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = IrScienceInfoSections
        )
    }

    // Active spectrum metadata edit dialog (create/manage lives on the landing list screen)

    profileToEdit?.let { editing ->
        IrSpectrumMetadataDialog(
            isEditMode = true,
            initialTitle = editing.title,
            initialSamplingMode = editing.samplingMode,
            initialYAxisMode = editing.yAxisMode,
            initialNotes = editing.notes,
            onConfirm = { title, samplingMode, yAxisMode, notes ->
                viewModel.updateSpectrumMetadata(editing.id, title, samplingMode, yAxisMode, notes)
                profileToEdit = null
            },
            onDismiss = { profileToEdit = null }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "FT-IR Analyzer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Digitizer & Functional Group Lookup",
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
                            viewModel.flushSaveNow()
                            isShowingEditor = false
                        },
                        modifier = Modifier.testTag("ir_editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to FT-IR Spectra")
                    }
                },
                actions = {
                    val shareContent = when (selectedTab) {
                        0 -> viewModel.generateReportText()
                        1 -> "FT-IR Spectrum Analyzer — Frequency Library\nQuery: $searchQuery\nCategory: $selectedCategory\n\n" +
                            libraryGroups.joinToString("\n\n") {
                                "${it.name} (${it.assignment})\nRange: ${it.minWavenumber.toInt()}–${it.maxWavenumber.toInt()} cm⁻¹\nIntensity: ${it.intensity}"
                            }
                        else -> viewModel.generateCompoundMatchReportText()
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        ShareAction(text = shareContent)
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("ir_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("ir_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind FT-IR Spectroscopy"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { viewModel.setTab(0) },
                    text = {
                        Text(
                            text = "Digitizer",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    icon = { Icon(Icons.Default.Timeline, contentDescription = null) },
                    modifier = Modifier.testTag("ir_tab_digitizer")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { viewModel.setTab(1) },
                    text = {
                        Text(
                            text = "Freq. Library",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
                    modifier = Modifier.testTag("ir_tab_library")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { viewModel.setTab(2) },
                    text = {
                        Text(
                            text = "Compound Match",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    icon = { Icon(Icons.Outlined.Fingerprint, contentDescription = null) },
                    modifier = Modifier.testTag("ir_tab_compound_match")
                )
            }

            when (selectedTab) {
                0 -> IrDigitizerTabContent(
                    spectrumBitmap = spectrumBitmap,
                    calibration = calibration,
                    digitizerUiState = digitizerUiState,
                    onLoadSample = { viewModel.loadSampleSpectrum() },
                    onUploadImage = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onTogglePiecewise = {
                        val current = calibration
                        if (current.midAnchor == null) {
                            val midX = (current.startAnchor.normalizedX + current.endAnchor.normalizedX) / 2f
                            viewModel.updateCalibration(
                                current.copy(
                                    midAnchor = CalibrationAnchor(
                                        normalizedX = midX,
                                        wavenumber = 2000f,
                                        normalizedY = current.baselineYAt(midX)
                                    )
                                )
                            )
                        } else {
                            viewModel.updateCalibration(current.copy(midAnchor = null))
                        }
                    },
                    onClearImage = { viewModel.clearImage() },
                    onClearPins = { viewModel.clearAllMarkers() },
                    onToleranceChange = { viewModel.setTolerance(it) },
                    onCalibrationChanged = { viewModel.updateCalibration(it) },
                    onMarkerAdded = { viewModel.addMarker(it) },
                    onMarkerMoved = { id, x -> viewModel.onMarkerDrag(id, x) },
                    onMarkerMoved2D = { id, x, y -> viewModel.onMarkerDrag2D(id, x, y) },
                    onMarkerSelected = { viewModel.selectMarker(it) },
                    onClearSelection = { viewModel.selectMarker(null) },
                    onMarkerDeleted = { viewModel.deleteMarker(it) },
                    onNudgeMarker = { id, delta -> viewModel.nudgeMarkerWavenumber(id, delta) },
                    onAnalyzeSpectrum = { viewModel.analyzeIdentifiedPeaks() },
                    onSelectCalibrationPin = { viewModel.selectCalibrationPin(it) },
                    onNudgeCalibrationPin = { pin, step -> viewModel.nudgeCalibrationPin(pin, step) },
                    canvasMode = canvasMode,
                    onCanvasModeChange = { canvasMode = it },
                    isZoomPanLocked = isZoomPanLocked,
                    onToggleZoomPanLock = { isZoomPanLocked = !isZoomPanLocked },
                    activeProfile = activeProfile,
                    saveStatus = saveStatus,
                    markerYPositions = markerYPositions,
                    markerNotes = markerNotes,
                    onYAxisModeChange = { viewModel.setYAxisMode(it) },
                    onCalibration2DChanged = { viewModel.updateCalibration2D(it) },
                    onTraceStrokeStart = { viewModel.startTraceStroke(it) },
                    onTraceStrokeAppend = { viewModel.appendTraceStroke(it) },
                    onTraceStrokeFinish = {
                        val count = viewModel.finishTraceStroke()
                        if (count >= 4) {
                            canvasMode = IrCanvasMode.ADJUST
                        }
                    },
                    onTraceStrokeCancel = { viewModel.cancelTraceStroke() },
                    onNodeSelected = { viewModel.selectControlNode(it) },
                    onNodeMoved = { id, pt -> viewModel.moveControlNode(id, pt) },
                    onNodeInsertOnCurve = { pt -> viewModel.insertNodeOnCurve(pt) },
                    onDeleteSelectedNode = { viewModel.deleteSelectedNode() },
                    onClearTracedCurve = { viewModel.clearTracedCurve() },
                    onAutoExtractPeaks = {
                        val extracted = viewModel.autoExtractPeaksFromTrace()
                        if (extracted > 0) {
                            canvasMode = IrCanvasMode.PEAKS
                        }
                    },
                    onEditActiveProfile = {
                        activeProfile?.let { profileToEdit = it }
                    },
                    onUpdateMarkerNote = { markerId, note -> viewModel.updateMarkerNote(markerId, note) },
                    overlayCompounds = overlayCompounds,
                    onToggleOverlayVisibility = { id -> viewModel.toggleOverlayVisibility(id) },
                    onRemoveOverlay = { id -> viewModel.removeOverlayCompound(id) }
                )
                1 -> IrLibraryTabContent(
                    searchQuery = searchQuery,
                    selectedCategory = selectedCategory,
                    categories = viewModel.categories,
                    groups = libraryGroups,
                    onSearchChange = { viewModel.searchQuery.value = it },
                    onCategorySelect = { viewModel.selectedCategory.value = it },
                    onPinToDigitizer = { wavenumber ->
                        viewModel.addMarkerAtWavenumber(wavenumber)
                    }
                )
                else -> {
                    val cal2d = digitizerUiState.calibration2D
                    val pinIntensities = remember(digitizerUiState.markers, markerYPositions, calibration, cal2d) {
                        digitizerUiState.markers.map { m ->
                            val tipY = markerYPositions[m.id] ?: calibration.baselineYAt(m.normalizedX)
                            IrSplineEngine.calculateRelativeIntensity(
                                point = NormalizedPoint(m.normalizedX, tipY),
                                axis = calibration,
                                cal2d = cal2d
                            )
                        }
                    }
                    FtirCompoundMatchTab(
                        sourceMode = matchSourceMode,
                        pinnedPeakWavenumbers = digitizerUiState.markers.map { it.wavenumber },
                        pinnedPeakIntensities = pinIntensities,
                        tracedNodeCount = digitizerUiState.controlNodes.size,
                        yAxisMode = cal2d.yAxisMode,
                        rawXyInputText = rawXyInputText,
                        parsedXySpectrum = parsedXySpectrum,
                        xyParseError = xyParseError,
                        axisMinWn = minOf(calibration.startAnchor.wavenumber, calibration.endAnchor.wavenumber),
                        axisMaxWn = maxOf(calibration.startAnchor.wavenumber, calibration.endAnchor.wavenumber),
                        toleranceCm = digitizerUiState.toleranceCm,
                        regionMode = compoundRegionMode,
                        searchQuery = compoundSearchQuery,
                        matchResults = compoundMatchResults,
                        isMatching = isMatchingCompounds,
                        overlayCompounds = overlayCompounds,
                        onEnsureDbLoaded = { appCtx -> viewModel.loadDatabase(appCtx) },
                        onSourceModeChange = { viewModel.setMatchSourceMode(it) },
                        onImportRawXyText = { viewModel.importRawXyText(it) },
                        onLoadSampleXy = { viewModel.loadSampleXySpectrum() },
                        onClearRawXy = { viewModel.clearRawXySpectrum() },
                        onRegionModeChange = { viewModel.setCompoundRegionMode(it) },
                        onSearchQueryChange = { viewModel.setCompoundSearchQuery(it) },
                        onToleranceChange = { viewModel.setTolerance(it) },
                        onToggleOverlay = { viewModel.toggleOverlayCompound(it) },
                        onExpandedMatchChange = { viewModel.setExpandedMatchId(it) },
                        onGoToDigitizer = { viewModel.setTab(0) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IrDigitizerTabContent(
    spectrumBitmap: Bitmap?,
    calibration: IrCalibrationAxis,
    digitizerUiState: IrDigitizerUiState,
    onLoadSample: () -> Unit,
    onUploadImage: () -> Unit,
    onTogglePiecewise: () -> Unit,
    onClearImage: () -> Unit,
    onClearPins: () -> Unit,
    onToleranceChange: (Float) -> Unit,
    onCalibrationChanged: (IrCalibrationAxis) -> Unit,
    onMarkerAdded: (NormalizedPoint) -> Unit,
    onMarkerMoved: (String, Float) -> Unit,
    onMarkerMoved2D: ((String, Float, Float) -> Unit)? = null,
    onMarkerSelected: (String) -> Unit,
    onClearSelection: () -> Unit = { onMarkerSelected("") },
    onMarkerDeleted: (String) -> Unit,
    onNudgeMarker: (String, Float) -> Unit = { _, _ -> },
    onAnalyzeSpectrum: () -> Unit = {},
    onSelectCalibrationPin: (CalibrationPinType?) -> Unit = {},
    onNudgeCalibrationPin: (CalibrationPinType, Int) -> Unit = { _, _ -> },
    canvasMode: IrCanvasMode = IrCanvasMode.PEAKS,
    onCanvasModeChange: (IrCanvasMode) -> Unit = {},
    isZoomPanLocked: Boolean = false,
    onToggleZoomPanLock: () -> Unit = {},
    activeProfile: IrSpectrumProfile? = null,
    saveStatus: String = "Saved",
    markerYPositions: Map<String, Float> = emptyMap(),
    markerNotes: Map<String, String> = emptyMap(),
    onYAxisModeChange: (String) -> Unit = {},
    onCalibration2DChanged: (IrCalibration2D) -> Unit = {},
    onTraceStrokeStart: (NormalizedPoint) -> Unit = {},
    onTraceStrokeAppend: (NormalizedPoint) -> Unit = {},
    onTraceStrokeFinish: () -> Unit = {},
    onTraceStrokeCancel: () -> Unit = {},
    onNodeSelected: (String?) -> Unit = {},
    onNodeMoved: (String, NormalizedPoint) -> Unit = { _, _ -> },
    onNodeInsertOnCurve: (NormalizedPoint) -> Unit = {},
    onDeleteSelectedNode: () -> Unit = {},
    onClearTracedCurve: () -> Unit = {},
    onAutoExtractPeaks: () -> Unit = {},
    onEditActiveProfile: (() -> Unit)? = null,
    onUpdateMarkerNote: ((String, String) -> Unit)? = null,
    overlayCompounds: List<FtirOverlayEntry> = emptyList(),
    onToggleOverlayVisibility: (String) -> Unit = {},
    onRemoveOverlay: (String) -> Unit = {}
) {
    val markers = digitizerUiState.markers
    val matches = digitizerUiState.peakMatches
    val toleranceCm = digitizerUiState.toleranceCm
    val hasUnanalyzedChanges = digitizerUiState.hasUnanalyzedChanges
    val cal2d = digitizerUiState.calibration2D

    var leftWavenumber by remember(calibration.startAnchor.wavenumber) {
        mutableFloatStateOf(calibration.startAnchor.wavenumber)
    }
    var splitWavenumber by remember(calibration.midAnchor?.wavenumber) {
        mutableFloatStateOf(calibration.midAnchor?.wavenumber ?: 2000f)
    }
    var rightWavenumber by remember(calibration.endAnchor.wavenumber) {
        mutableFloatStateOf(calibration.endAnchor.wavenumber)
    }
    var editingPinType by remember { mutableStateOf<CalibrationPinType?>(null) }
    var editingYBound by remember { mutableStateOf<Boolean?>(null) } // true = Y Max, false = Y Min
    var noteEditingMatch by remember { mutableStateOf<IrPeakMatch?>(null) }
    val viewportState = rememberIrViewportState()

    LaunchedEffect(spectrumBitmap, activeProfile?.id) {
        viewportState.reset()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Compact Active Sample / Technique Metadata Strip (auto-saved back to list)
        if (onEditActiveProfile != null) {
            item {
                val isSaving = saveStatus.startsWith("Saving")
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onEditActiveProfile)
                        .testTag("ir_active_sample_strip")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = activeProfile?.title ?: "Acetophenone Std",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val metaLine = if (activeProfile != null) {
                                "${activeProfile.samplingMode} · ${activeProfile.yAxisMode}"
                            } else {
                                "Liquid Film · %T"
                            }
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isSaving) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    Color(0xFFE8F5E9)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSaving) Icons.Outlined.Sync else Icons.Outlined.CloudDone,
                                        contentDescription = saveStatus,
                                        tint = if (isSaving) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            Color(0xFF2E7D32)
                                        },
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = saveStatus,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = if (isSaving) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            Color(0xFF1B5E20)
                                        },
                                        maxLines = 1
                                    )
                                }
                            }
                            IconButton(
                                onClick = onEditActiveProfile,
                                modifier = Modifier.testTag("ir_edit_active_metadata_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit sample title and sampling mode",
                                    tint = PrimaryPurple,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1. Controls Card: Image actions, Calibration Mode, Non-Clipping Anchors & Tolerance
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val hintText = when (canvasMode) {
                        IrCanvasMode.CALIBRATE -> "Drag Origin (Left, Y Min), X-Max (Right, Y Min), and Y-Max (Left, Y Max) crosshairs onto your plot borders. Pinch with 2 fingers to zoom up to 6×."
                        IrCanvasMode.TRACE -> "Drag 1 finger smoothly along the FT-IR curve to trace it continuously. Release to generate editable spline nodes."
                        IrCanvasMode.ADJUST -> "Drag hollow nodes onto peak tips & flats, or tap the curve to insert a node. Pinch with 2 fingers to zoom up to 6×."
                        IrCanvasMode.PEAKS -> "Tap the curve tip to add a 2D peak pin (cm⁻¹ & intensity), or drag any pin/dot in X and Y."
                    }
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Y-Axis Mode Segmented Toggle: %T (Transmittance) [default] | Abs (A)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("%T" to "%T (Transmittance)", "Abs" to "Abs (A)").forEach { (modeKey, modeLabel) ->
                            val isSelected = cal2d.yAxisMode == modeKey
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) PrimaryPurple else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onYAxisModeChange(modeKey) }
                                    .testTag("ir_yaxis_mode_${modeKey.lowercase(Locale.US).replace("%", "pct")}")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Text(
                                        text = modeLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 4-Mode Toggle Chips (Exact UV-Vis Standard: Calibrate | Trace | Adjust | Peaks)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IrCanvasMode.entries.forEach { mode ->
                            val isSelected = canvasMode == mode
                            val chipAccent = when (mode) {
                                IrCanvasMode.CALIBRATE -> Color(0xFFE65100)
                                IrCanvasMode.TRACE -> Color(0xFF00838F)
                                IrCanvasMode.ADJUST -> Color(0xFF0284C7)
                                IrCanvasMode.PEAKS -> PrimaryPurple
                            }
                            val chipLabel = when {
                                mode == IrCanvasMode.ADJUST && digitizerUiState.controlNodes.isNotEmpty() ->
                                    "Adjust (${digitizerUiState.controlNodes.size})"
                                mode == IrCanvasMode.PEAKS && markers.isNotEmpty() ->
                                    "Peaks (${markers.size})"
                                else -> mode.label
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    onCanvasModeChange(mode)
                                    if (mode == IrCanvasMode.CALIBRATE) {
                                        onClearSelection()
                                        onNodeSelected(null)
                                    } else if (mode == IrCanvasMode.ADJUST) {
                                        onSelectCalibrationPin(null)
                                        onClearSelection()
                                    } else {
                                        onSelectCalibrationPin(null)
                                        onNodeSelected(null)
                                    }
                                },
                                label = {
                                    Text(
                                        text = chipLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = chipAccent.copy(alpha = 0.14f),
                                    selectedLabelColor = chipAccent
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("ir_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    // Actions Row: Import / Sample / Auto-Extract Peaks / Split / Clear Curve
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = onUploadImage,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("ir_upload_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Import",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        FilledTonalButton(
                            onClick = onLoadSample,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("ir_sample_button")
                        ) {
                            Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Sample",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        FilledTonalButton(
                            onClick = onAutoExtractPeaks,
                            enabled = digitizerUiState.controlNodes.size >= 4,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("ir_auto_extract_peaks_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Auto-Extract Peaks",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        FilterChip(
                            selected = calibration.midAnchor != null,
                            onClick = onTogglePiecewise,
                            label = {
                                Text(
                                    if (calibration.midAnchor != null) "3-Pt Split" else "2-Pt Linear",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("ir_calibration_mode_chip")
                        )
                    }

                    if (markers.isNotEmpty() || spectrumBitmap != null || digitizerUiState.controlNodes.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (digitizerUiState.controlNodes.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = onClearTracedCurve,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("ir_clear_curve_button")
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Clear Curve (${digitizerUiState.controlNodes.size})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            if (markers.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = onClearPins,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Clear Pins (${markers.size})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            if (spectrumBitmap != null) {
                                OutlinedButton(
                                    onClick = onClearImage,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Reset Image",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    // 4 Editable Axis Bounds Pills (2x2 Grid: Left/Right cm⁻¹ & Y Min/Y Max)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Axis Bounds (tap to edit)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InputChip(
                                selected = digitizerUiState.selectedCalibrationPin == CalibrationPinType.START,
                                onClick = {
                                    onClearSelection()
                                    onSelectCalibrationPin(CalibrationPinType.START)
                                    editingPinType = CalibrationPinType.START
                                },
                                label = {
                                    Text(
                                        text = "Left: ${leftWavenumber.roundToInt()} cm⁻¹",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Left Bound", modifier = Modifier.size(13.dp))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("left_anchor_chip")
                            )

                            if (calibration.midAnchor != null) {
                                InputChip(
                                    selected = digitizerUiState.selectedCalibrationPin == CalibrationPinType.MID,
                                    onClick = {
                                        onClearSelection()
                                        onSelectCalibrationPin(CalibrationPinType.MID)
                                        editingPinType = CalibrationPinType.MID
                                    },
                                    label = {
                                        Text(
                                            text = "Split: ${splitWavenumber.roundToInt()}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(0.75f)
                                        .testTag("split_anchor_chip")
                                )
                            }

                            InputChip(
                                selected = digitizerUiState.selectedCalibrationPin == CalibrationPinType.END,
                                onClick = {
                                    onClearSelection()
                                    onSelectCalibrationPin(CalibrationPinType.END)
                                    editingPinType = CalibrationPinType.END
                                },
                                label = {
                                    Text(
                                        text = "Right: ${rightWavenumber.roundToInt()} cm⁻¹",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Right Bound", modifier = Modifier.size(13.dp))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("right_anchor_chip")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val yMinStr = if (cal2d.isTransmittance) "${cal2d.yMin.roundToInt()}%" else String.format(Locale.US, "%.2f", cal2d.yMin)
                            val yMaxStr = if (cal2d.isTransmittance) "${cal2d.yMaxVal.roundToInt()}%" else String.format(Locale.US, "%.2f", cal2d.yMaxVal)
                            InputChip(
                                selected = false,
                                onClick = { editingYBound = false },
                                label = {
                                    Text(
                                        text = "Y Min: $yMinStr",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Y Min", modifier = Modifier.size(13.dp))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("y_min_anchor_chip")
                            )
                            InputChip(
                                selected = false,
                                onClick = { editingYBound = true },
                                label = {
                                    Text(
                                        text = "Y Max: $yMaxStr",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Y Max", modifier = Modifier.size(13.dp))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("y_max_anchor_chip")
                            )
                        }
                    }

                    // Tolerance adjustment row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Search Window: ±${toleranceCm.roundToInt()} cm⁻¹",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = toleranceCm,
                            onValueChange = onToleranceChange,
                            valueRange = 5f..80f,
                            steps = 14,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp)
                        )
                    }
                }
            }
        }

        // 2. Interactive Spectrum Canvas Viewport with Compact Zoom Toolbar Strip ABOVE the frame
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.testTag("ir_canvas_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val anchorCount = if (calibration.midAnchor != null) 4 else 3
                    val modeBadgeText = when (canvasMode) {
                        IrCanvasMode.CALIBRATE -> "Calibrate · $anchorCount anchors"
                        IrCanvasMode.TRACE -> if (digitizerUiState.controlNodes.isNotEmpty()) {
                            "Trace · ${digitizerUiState.controlNodes.size} nodes"
                        } else {
                            "Trace · drag curve"
                        }
                        IrCanvasMode.ADJUST -> "Adjust · ${digitizerUiState.controlNodes.size} nodes"
                        IrCanvasMode.PEAKS -> "Peaks · ${markers.size} pinned"
                    }
                    val modeBadgeColor = when (canvasMode) {
                        IrCanvasMode.CALIBRATE -> Color(0xFFE65100)
                        IrCanvasMode.TRACE -> Color(0xFF00838F)
                        IrCanvasMode.ADJUST -> Color(0xFF0284C7)
                        IrCanvasMode.PEAKS -> PrimaryPurple
                    }
                    val zoomLabel = if (viewportState.zoomScale <= 1.02f) {
                        "1×"
                    } else {
                        String.format(Locale.US, "%.1f×", viewportState.zoomScale)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = modeBadgeColor.copy(alpha = 0.12f),
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("ir_canvas_mode_badge")
                        ) {
                            Text(
                                text = modeBadgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = modeBadgeColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { viewportState.stepZoom(1f / 1.35f) },
                                enabled = viewportState.zoomScale > IR_MIN_ZOOM + 0.02f,
                                modifier = Modifier.testTag("ir_zoom_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Remove,
                                    contentDescription = "Zoom Out",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            TextButton(
                                onClick = { viewportState.reset() },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("ir_reset_zoom_button")
                            ) {
                                Text(
                                    text = zoomLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = if (viewportState.zoomScale > 1.02f) PrimaryPurple else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            IconButton(
                                onClick = { viewportState.stepZoom(1.35f) },
                                enabled = viewportState.zoomScale < IR_MAX_ZOOM - 0.02f,
                                modifier = Modifier.testTag("ir_zoom_in_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Zoom In",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onToggleZoomPanLock,
                                modifier = Modifier.testTag("ir_zoom_lock_button")
                            ) {
                                Icon(
                                    imageVector = if (isZoomPanLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = if (isZoomPanLocked) "Unlock Pan" else "Lock Pan",
                                    tint = if (isZoomPanLocked) Color(0xFFE65100) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    // Sleek Active Overlay Legend Bar (shows up to 2 overlaid reference compounds)
                    if (overlayCompounds.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("ir_active_overlay_legend_bar"),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            overlayCompounds.forEach { entry ->
                                val chipColor = if (entry.colorSlot == 0) {
                                    IrOverlayColorEmerald
                                } else {
                                    IrOverlayColorMagenta
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (entry.isVisible) chipColor else chipColor.copy(alpha = 0.25f)
                                            )
                                    )
                                    Text(
                                        text = entry.compound.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (entry.isVisible) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = chipColor.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = entry.scoreLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = chipColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onToggleOverlayVisibility(entry.compound.id) },
                                        modifier = Modifier.testTag("ir_overlay_eye_${entry.compound.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (entry.isVisible) {
                                                Icons.Outlined.Visibility
                                            } else {
                                                Icons.Outlined.VisibilityOff
                                            },
                                            contentDescription = if (entry.isVisible) "Hide overlay" else "Show overlay",
                                            tint = if (entry.isVisible) chipColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveOverlay(entry.compound.id) },
                                        modifier = Modifier.testTag("ir_overlay_remove_${entry.compound.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove overlay",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }

                    val visibleCanvasOverlays = remember(overlayCompounds) {
                        overlayCompounds
                            .filter { it.isVisible }
                            .map { entry ->
                                IrCanvasOverlay(
                                    id = entry.compound.id,
                                    name = entry.compound.name,
                                    color = if (entry.colorSlot == 0) IrOverlayColorEmerald else IrOverlayColorMagenta,
                                    peaks = entry.compound.peaks
                                )
                            }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(330.dp)
                    ) {
                        IrSpectrumCanvas(
                            calibration = calibration,
                            markers = markers,
                            mode = canvasMode,
                            isZoomPanLocked = isZoomPanLocked,
                            viewportState = viewportState,
                            onCalibrationChanged = onCalibrationChanged,
                            onMarkerAdded = onMarkerAdded,
                            onMarkerMoved = onMarkerMoved,
                            onMarkerMoved2D = onMarkerMoved2D,
                            onMarkerSelected = { markerId ->
                                onSelectCalibrationPin(null)
                                if (markerId != null) {
                                    onMarkerSelected(markerId)
                                } else {
                                    onClearSelection()
                                }
                            },
                            onMarkerDeleted = onMarkerDeleted,
                            modifier = Modifier.fillMaxSize(),
                            bitmap = spectrumBitmap,
                            selectedPeakId = digitizerUiState.selectedPeakId ?: digitizerUiState.selectedMarkerId,
                            selectedCalibrationPin = digitizerUiState.selectedCalibrationPin,
                            onCalibrationPinSelected = { pin ->
                                onClearSelection()
                                onSelectCalibrationPin(pin)
                            },
                            onEditCalibrationPin = { pin ->
                                onClearSelection()
                                onSelectCalibrationPin(pin)
                                editingPinType = pin
                            },
                            overlayEntries = visibleCanvasOverlays,
                            calibration2D = cal2d,
                            onCalibration2DChanged = onCalibration2DChanged,
                            markerYPositions = markerYPositions,
                            controlNodes = digitizerUiState.controlNodes,
                            activeTraceStroke = digitizerUiState.activeTraceStroke,
                            selectedNodeId = digitizerUiState.selectedNodeId,
                            onTraceStrokeStart = onTraceStrokeStart,
                            onTraceStrokeAppend = onTraceStrokeAppend,
                            onTraceStrokeFinish = onTraceStrokeFinish,
                            onTraceStrokeCancel = onTraceStrokeCancel,
                            onNodeSelected = onNodeSelected,
                            onNodeMoved = onNodeMoved,
                            onNodeInsertOnCurve = onNodeInsertOnCurve
                        )

                        if (spectrumBitmap == null) {
                            Card(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        "Interactive Spectrum Canvas",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryPurple
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Tap 'Sample' above or import an FT-IR image to calibrate the axis and digitize peak wavenumbers.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Button(
                                        onClick = onLoadSample,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Load Acetophenone Model")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2.5 Fine-Tuning Controller (Calibration Pin / Selected Spline Node / Peak Pin)
        item {
            val selectedNode = digitizerUiState.selectedNodeId?.let { nid ->
                digitizerUiState.controlNodes.firstOrNull { it.id == nid }
            }
            if (canvasMode == IrCanvasMode.ADJUST && selectedNode != null) {
                val nodeWn = IrSplineEngine.calculateWavenumber2D(selectedNode.toNormalizedPoint(), calibration, cal2d)
                val nodeY = IrSplineEngine.calculateYValue(selectedNode.toNormalizedPoint(), calibration, cal2d)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFE0F2FE),
                    border = BorderStroke(1.dp, Color(0xFF0284C7).copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val yStr = if (cal2d.isTransmittance) "${nodeY.roundToInt()}%T" else String.format(Locale.US, "%.2f A", nodeY)
                        Text(
                            text = "Node: ${nodeWn.roundToInt()} cm⁻¹ · $yStr",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color(0xFF0369A1),
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = onDeleteSelectedNode,
                                enabled = digitizerUiState.controlNodes.size > 2,
                                modifier = Modifier.testTag("ir_delete_node_button")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Remove Node")
                            }
                            IconButton(onClick = { onNodeSelected(null) }) {
                                Icon(Icons.Default.Close, contentDescription = "Deselect node", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            } else if (digitizerUiState.selectedCalibrationPin != null) {
                CalibrationFineTuningBar(
                    selectedPin = digitizerUiState.selectedCalibrationPin,
                    calibration = calibration,
                    onNudge = { delta ->
                        digitizerUiState.selectedCalibrationPin?.let { pin ->
                            onNudgeCalibrationPin(pin, delta)
                        }
                    },
                    onDeleteSplitPin = {
                        onTogglePiecewise()
                        onSelectCalibrationPin(null)
                    },
                    onEditWavenumber = {
                        editingPinType = digitizerUiState.selectedCalibrationPin
                    },
                    onClose = { onSelectCalibrationPin(null) }
                )
            } else {
                val activeSelectedId = digitizerUiState.selectedPeakId ?: digitizerUiState.selectedMarkerId
                val selectedMarker = markers.firstOrNull { it.id == activeSelectedId }
                val selectedPeak = selectedMarker?.let {
                    FtIrPeak(id = it.id, wavenumber = it.wavenumber, transmission = it.transmission)
                }
                PeakFineTuningBar(
                    selectedPeak = selectedPeak,
                    onNudge = { delta ->
                        selectedPeak?.let { onNudgeMarker(it.id, delta.toFloat()) }
                    },
                    onDelete = {
                        selectedPeak?.let { onMarkerDeleted(it.id) }
                    },
                    onClose = onClearSelection
                )
            }
        }

        // 3. Prominent Action Button: Analyze Spectrum
        item {
            val count = markers.size
            val buttonText = if (count > 0) {
                "Analyze Spectrum ($count ${if (count == 1) "Peak" else "Peaks"})"
            } else {
                "Analyze Spectrum (Drop Pins Above)"
            }

            Button(
                onClick = onAnalyzeSpectrum,
                enabled = markers.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("analyze_spectrum_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasUnanalyzedChanges) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (hasUnanalyzedChanges) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = if (hasUnanalyzedChanges) 4.dp else 1.dp
                )
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = buttonText,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    )
                )
                if (hasUnanalyzedChanges) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(8.dp)
                    ) {}
                }
            }
        }

        // Instruction Pill
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Switch between Calibrate Axis (free 2D X/Y crosshairs) and Add / Move Peaks • Drag any pin to open the 2.5× magnifier loupe • Pinch with 2 fingers to zoom up to 6×",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Peaks & Assignments Header (single-line alignment for sort badge)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Identified Functional Groups (${matches.size})",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = PrimaryPurple,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (matches.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = "Sorted by cm⁻¹",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        if (matches.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (markers.isEmpty()) {
                            "No peak pins placed yet. Tap any absorption band on the canvas above."
                        } else {
                            "Markers placed. Tap 'Analyze Spectrum (${markers.size} Peaks)' to identify functional groups."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(matches, key = { it.marker.id }) { match ->
                IrPeakMatchCard(
                    match = match,
                    note = markerNotes[match.marker.id].orEmpty(),
                    onDelete = { onMarkerDeleted(match.marker.id) },
                    onSelect = { onMarkerSelected(match.marker.id) },
                    onEditNote = if (onUpdateMarkerNote != null) {
                        { noteEditingMatch = match }
                    } else null
                )
            }
        }
    }

    editingPinType?.let { pin ->
        val currentWn = when (pin) {
            CalibrationPinType.START -> leftWavenumber
            CalibrationPinType.MID -> splitWavenumber
            CalibrationPinType.END -> rightWavenumber
        }
        EditCalibrationDialog(
            pinType = pin,
            currentWavenumber = currentWn,
            onConfirm = { newWn ->
                when (editingPinType) {
                    CalibrationPinType.START -> {
                        leftWavenumber = newWn
                        onCalibrationChanged(calibration.copy(startAnchor = calibration.startAnchor.copy(wavenumber = newWn)))
                    }
                    CalibrationPinType.MID -> {
                        splitWavenumber = newWn
                        val currentMid = calibration.midAnchor ?: CalibrationAnchor(
                            normalizedX = (calibration.startAnchor.normalizedX + calibration.endAnchor.normalizedX) / 2f,
                            wavenumber = newWn
                        )
                        onCalibrationChanged(calibration.copy(midAnchor = currentMid.copy(wavenumber = newWn)))
                    }
                    CalibrationPinType.END -> {
                        rightWavenumber = newWn
                        onCalibrationChanged(calibration.copy(endAnchor = calibration.endAnchor.copy(wavenumber = newWn)))
                    }
                    null -> {}
                }
                editingPinType = null
            },
            onDismiss = { editingPinType = null }
        )
    }

    editingYBound?.let { isMax ->
        EditIrYBoundDialog(
            isMax = isMax,
            isTransmittance = cal2d.isTransmittance,
            currentValue = if (isMax) cal2d.yMaxVal else cal2d.yMin,
            onConfirm = { newVal ->
                val updated = if (isMax) {
                    cal2d.copy(yMaxVal = newVal.coerceAtLeast(cal2d.yMin + if (cal2d.isTransmittance) 5f else 0.1f))
                } else {
                    cal2d.copy(yMin = newVal.coerceAtMost(cal2d.yMaxVal - if (cal2d.isTransmittance) 5f else 0.1f))
                }
                onCalibration2DChanged(updated)
                editingYBound = null
            },
            onDismiss = { editingYBound = null }
        )
    }

    noteEditingMatch?.let { target ->
        EditIrPeakNoteDialog(
            wavenumber = target.marker.wavenumber,
            initialNote = markerNotes[target.marker.id].orEmpty(),
            onConfirm = { newNote ->
                onUpdateMarkerNote?.invoke(target.marker.id, newNote)
                noteEditingMatch = null
            },
            onDismiss = { noteEditingMatch = null }
        )
    }
}

@Composable
private fun EditIrYBoundDialog(
    isMax: Boolean,
    isTransmittance: Boolean,
    currentValue: Float,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var textValue by remember(currentValue) {
        mutableStateOf(
            if (isTransmittance) currentValue.roundToInt().toString()
            else String.format(Locale.US, "%.2f", currentValue)
        )
    }
    val parsed = textValue.toFloatOrNull()
    val isValid = parsed != null && parsed.isFinite() && parsed >= 0f
    val presets = if (isTransmittance) {
        if (isMax) listOf(100f, 105f, 95f, 90f) else listOf(0f, 20f, 40f, 65f)
    } else {
        if (isMax) listOf(1.0f, 1.5f, 2.0f, 3.0f) else listOf(0.0f, 0.1f, 0.2f, 0.5f)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isMax) "Edit Y Max Bound" else "Edit Y Min Bound",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isTransmittance) {
                        "Set the chart's ${if (isMax) "top" else "bottom"} Transmittance (%T) bound. Supports cropped plots like 65–100%."
                    } else {
                        "Set the chart's ${if (isMax) "top" else "bottom"} Absorbance (A) bound."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text(if (isTransmittance) "Transmittance (%T)" else "Absorbance (A)") },
                    singleLine = true,
                    isError = !isValid && textValue.isNotEmpty(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ir_y_bound_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        AssistChip(
                            onClick = {
                                textValue = if (isTransmittance) preset.roundToInt().toString()
                                else String.format(Locale.US, "%.1f", preset)
                            },
                            label = {
                                Text(
                                    text = if (isTransmittance) "${preset.roundToInt()}%" else String.format(Locale.US, "%.1f", preset),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { parsed?.let(onConfirm) },
                enabled = isValid,
                modifier = Modifier.testTag("ir_save_y_bound_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// Backwards-compatible overload for IrDigitizerTabContent
@Composable
fun IrDigitizerTabContent(
    spectrumBitmap: Bitmap?,
    calibration: IrCalibrationAxis,
    markers: List<com.example.data.ir.IrMarker>,
    toleranceCm: Float,
    matches: List<IrPeakMatch>,
    onLoadSample: () -> Unit,
    onUploadImage: () -> Unit,
    onTogglePiecewise: () -> Unit,
    onClearImage: () -> Unit,
    onClearPins: () -> Unit,
    onToleranceChange: (Float) -> Unit,
    onCalibrationChanged: (IrCalibrationAxis) -> Unit,
    onMarkerAdded: (NormalizedPoint) -> Unit,
    onMarkerMoved: (String, Float) -> Unit,
    onMarkerSelected: (String) -> Unit,
    onMarkerDeleted: (String) -> Unit
) {
    IrDigitizerTabContent(
        spectrumBitmap = spectrumBitmap,
        calibration = calibration,
        digitizerUiState = IrDigitizerUiState(
            markers = markers,
            peakMatches = matches,
            toleranceCm = toleranceCm
        ),
        onLoadSample = onLoadSample,
        onUploadImage = onUploadImage,
        onTogglePiecewise = onTogglePiecewise,
        onClearImage = onClearImage,
        onClearPins = onClearPins,
        onToleranceChange = onToleranceChange,
        onCalibrationChanged = onCalibrationChanged,
        onMarkerAdded = onMarkerAdded,
        onMarkerMoved = onMarkerMoved,
        onMarkerSelected = onMarkerSelected,
        onMarkerDeleted = onMarkerDeleted,
        onNudgeMarker = { _, _ -> },
        onAnalyzeSpectrum = {}
    )
}

@Composable
private fun IrPeakMatchCard(
    match: IrPeakMatch,
    note: String,
    onDelete: () -> Unit,
    onSelect: () -> Unit,
    onEditNote: (() -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .border(
                width = if (match.marker.isSelected) 2.dp else 0.dp,
                color = if (match.marker.isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            ),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (match.marker.isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (match.marker.isSelected) Color(0xFFFF4081) else Color(0xFF00E5FF),
                        modifier = Modifier.size(10.dp)
                    ) {}
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${match.marker.wavenumber.roundToInt()} cm⁻¹",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = if (match.matchedGroups.isEmpty()) {
                                "Unassigned"
                            } else if (match.matchedGroups.size == 1) {
                                "1 candidate"
                            } else {
                                "${match.matchedGroups.size} candidates"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            color = if (match.matchedGroups.isEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onEditNote != null) {
                        IconButton(onClick = onEditNote) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit assignment note",
                                modifier = Modifier.size(18.dp),
                                tint = if (note.isNotBlank()) PrimaryPurple else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete marker",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (note.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = PrimaryPurple.copy(alpha = 0.10f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp)
                ) {
                    Text(
                        text = "Note: $note",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Medium
                        ),
                        color = PrimaryPurple,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            } else {
                Spacer(Modifier.height(6.dp))
            }

            if (match.matchedGroups.isEmpty()) {
                Text(
                    text = "No characteristic functional groups registered in current tolerance. Likely in skeletal fingerprint or complex combination band range.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                match.matchedGroups.forEachIndexed { index, group ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 6.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = when (group.intensity.lowercase()) {
                                    "strong", "very strong" -> MaterialTheme.colorScheme.errorContainer
                                    "medium" -> MaterialTheme.colorScheme.tertiaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ) {
                                Text(
                                    text = group.intensity,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Text(
                            text = group.assignment,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "Reference Interval: ${group.minWavenumber.toInt()}–${group.maxWavenumber.toInt()} cm⁻¹",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditIrPeakNoteDialog(
    wavenumber: Float,
    initialNote: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var noteText by remember(initialNote) { mutableStateOf(initialNote) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Assignment Note (${wavenumber.roundToInt()} cm⁻¹)",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                )
            )
        },
        text = {
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Peak Note") },
                placeholder = { Text("e.g., Conjugated ketone C=O, broad O–H…") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ir_peak_note_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(noteText) },
                modifier = Modifier.testTag("ir_save_peak_note_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (initialNote.isNotBlank()) {
                    TextButton(onClick = { onConfirm("") }) {
                        Text("Clear")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun EditCalibrationDialog(
    pinType: CalibrationPinType,
    currentWavenumber: Float,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var textValue by remember(currentWavenumber) {
        mutableStateOf(currentWavenumber.roundToInt().toString())
    }
    val parsedValue = textValue.toFloatOrNull()
    val isValid = parsedValue != null && parsedValue > 0f

    val title = when (pinType) {
        CalibrationPinType.START -> "Edit Left Calibration Anchor"
        CalibrationPinType.MID -> "Edit Split Point Anchor"
        CalibrationPinType.END -> "Edit Right Calibration Anchor"
    }

    val presets = when (pinType) {
        CalibrationPinType.START -> listOf(4000, 3800, 3600, 3400)
        CalibrationPinType.MID -> listOf(2200, 2000, 1800, 1600)
        CalibrationPinType.END -> listOf(650, 600, 500, 400)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Assign an exact wavenumber (cm⁻¹) to calibrate this reference tick mark against the chart axis:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it.filter { char -> char.isDigit() || char == '.' } },
                    label = { Text("Reference Wavenumber (cm⁻¹)") },
                    singleLine = true,
                    isError = !isValid && textValue.isNotEmpty(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calibration_wavenumber_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        AssistChip(
                            onClick = { textValue = preset.toString() },
                            label = {
                                Text(
                                    text = "$preset",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    parsedValue?.let { onConfirm(it) }
                },
                enabled = isValid,
                modifier = Modifier.testTag("save_calibration_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun IrLibraryTabContent(
    searchQuery: String,
    selectedCategory: String,
    categories: List<String>,
    groups: List<IrFunctionalGroup>,
    onSearchChange: (String) -> Unit,
    onCategorySelect: (String) -> Unit,
    onPinToDigitizer: (Float) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ir_search_input"),
                placeholder = { Text("Search CH3, NH2, NO2, C=O, or cm⁻¹") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { onCategorySelect(category) },
                        label = { Text(category, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        item {
            Text(
                text = "Library Entries (${groups.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (groups.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No functional groups matched '$searchQuery'",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(groups) { group ->
                IrFunctionalGroupLibraryCard(
                    group = group,
                    onPin = {
                        val centerWn = (group.minWavenumber + group.maxWavenumber) / 2f
                        onPinToDigitizer(centerWn)
                    }
                )
            }
        }
    }
}

@Composable
private fun IrFunctionalGroupLibraryCard(
    group: IrFunctionalGroup,
    onPin: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = when (group.intensity.lowercase()) {
                        "strong", "very strong" -> MaterialTheme.colorScheme.errorContainer
                        "medium" -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = group.intensity,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = group.assignment,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${group.minWavenumber.toInt()}–${group.maxWavenumber.toInt()} cm⁻¹",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary
                )

                TextButton(
                    onClick = onPin,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Pin to Canvas", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
