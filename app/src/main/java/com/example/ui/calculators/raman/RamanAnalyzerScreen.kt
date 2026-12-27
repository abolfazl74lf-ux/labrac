package com.example.ui.calculators.raman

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
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Sync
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
import com.example.data.ir.IrCalibrationAxis
import com.example.data.ir.NormalizedPoint
import com.example.data.raman.RamanCalHandle2D
import com.example.data.raman.RamanCalibration2D
import com.example.data.raman.RamanCalibration2DEngine
import com.example.data.raman.RamanPeakSortMode
import com.example.ui.calculators.raman.digitizer.RAMAN_MAX_ZOOM
import com.example.ui.calculators.raman.digitizer.RAMAN_MIN_ZOOM
import com.example.ui.calculators.raman.digitizer.RamanCalibrationFineTuningBar
import com.example.ui.calculators.raman.digitizer.RamanCanvasOverlay
import com.example.ui.calculators.raman.digitizer.RamanOverlayColorEmerald
import com.example.ui.calculators.raman.digitizer.RamanOverlayColorMagenta
import com.example.ui.calculators.raman.digitizer.RamanPeakFineTuningBar
import com.example.ui.calculators.raman.digitizer.RamanSpectrumCanvas
import com.example.ui.calculators.raman.digitizer.rememberRamanViewportState
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ShareAction
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RamanAnalyzerScreen(
    viewModel: RamanAnalyzerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Auto-resume saved workspace and trigger offline Raman asset database load on launch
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
    val calibration2D by viewModel.calibration2D.collectAsStateWithLifecycle()
    val digitizerUiState by viewModel.digitizerUiState.collectAsStateWithLifecycle()
    val markerNotes by viewModel.markerNotes.collectAsStateWithLifecycle()

    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val saveStatus by viewModel.saveStatus.collectAsStateWithLifecycle()

    val inputWavenumber by viewModel.inputWavenumber.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()

    val compoundDomainFilter by viewModel.compoundDomainFilter.collectAsStateWithLifecycle()
    val compoundRegionMode by viewModel.compoundRegionMode.collectAsStateWithLifecycle()
    val compoundSearchQuery by viewModel.compoundSearchQuery.collectAsStateWithLifecycle()
    val compoundMatchResults by viewModel.compoundMatchResults.collectAsStateWithLifecycle()
    val isMatchingCompounds by viewModel.isMatchingCompounds.collectAsStateWithLifecycle()
    val matchSourceMode by viewModel.matchSourceMode.collectAsStateWithLifecycle()
    val rawXyInputText by viewModel.rawXyInputText.collectAsStateWithLifecycle()
    val parsedXySpectrum by viewModel.parsedXySpectrum.collectAsStateWithLifecycle()
    val xyParseError by viewModel.xyParseError.collectAsStateWithLifecycle()
    val overlayCompounds by viewModel.overlayCompounds.collectAsStateWithLifecycle()

    var isShowingEditor by rememberSaveable { mutableStateOf(false) }
    var canvasMode by rememberSaveable { mutableStateOf(RamanCanvasMode.PEAKS) }
    var isZoomPanLocked by rememberSaveable { mutableStateOf(false) }

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var profileToEdit by remember { mutableStateOf<RamanSpectrumProfile?>(null) }

    // Screen 1: Dedicated "Raman Spectra" landing list screen (exact match to TLC / 13C / ¹H-NMR)
    if (!isShowingEditor) {
        RamanProfilesScreen(
            profiles = profiles,
            onBack = {
                viewModel.flushSaveNow()
                onBack()
            },
            onSelectProfile = { profile ->
                viewModel.switchToSpectrum(profile.id)
                isShowingEditor = true
            },
            onCreateProfile = { title, laserNm, sampleState, notes ->
                viewModel.createNewSpectrum(title, laserNm, sampleState, notes)
                isShowingEditor = true
            },
            onUpdateProfileMetadata = { id, title, laserNm, sampleState, notes ->
                viewModel.updateSpectrumMetadata(id, title, laserNm, sampleState, notes)
            },
            onDeleteProfile = { id ->
                viewModel.deleteSpectrum(id)
            }
        )
        return
    }

    // Intercept system Back inside the editor to flush auto-save and return to "Raman Spectra"
    BackHandler {
        viewModel.flushSaveNow()
        isShowingEditor = false
    }

    // Photo picker launcher for importing custom Raman spectra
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
                    canvasMode = RamanCanvasMode.CALIBRATE
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    )

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Raman Peak Analyzer",
            title = "Audio Guide — Raman Peak Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Raman Spectroscopy",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = RamanScienceInfoSections
        )
    }

    // Active spectrum metadata edit dialog (create/manage lives on the landing list screen)

    profileToEdit?.let { editing ->
        RamanSpectrumMetadataDialog(
            isEditMode = true,
            initialTitle = editing.title,
            initialLaserWavelengthNm = editing.laserWavelengthNm,
            initialSampleState = editing.sampleState,
            initialNotes = editing.notes,
            onConfirm = { title, laserNm, sampleState, notes ->
                viewModel.updateSpectrumMetadata(editing.id, title, laserNm, sampleState, notes)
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
                            text = "Raman Peak Analyzer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when (selectedTab) {
                                0 -> "Interactive Digitizer & Peak Analyzer"
                                1 -> "Searchable Raman Shifts Library"
                                else -> "Offline ROD & Open Specy Match"
                            },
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
                        modifier = Modifier.testTag("raman_editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Raman Spectra")
                    }
                },
                actions = {
                    val shareContent = when (selectedTab) {
                        0 -> viewModel.generateReportText()
                        1 -> "Raman Shifts Lookup\nQuery: $inputWavenumber\nCategory: $selectedCategory\n\n" +
                            searchResults.joinToString("\n\n") {
                                "${it.bond} (${it.functionalGroup})\nRange: ${it.minWavenumber}–${it.maxWavenumber} cm⁻¹\nIntensity: ${it.intensity}"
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
                            modifier = Modifier.testTag("raman_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("raman_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind Raman Spectroscopy"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = BackgroundLight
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
                    modifier = Modifier.testTag("raman_tab_digitizer")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { viewModel.setTab(1) },
                    text = {
                        Text(
                            text = "Raman Library",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
                    modifier = Modifier.testTag("raman_tab_library")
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
                    modifier = Modifier.testTag("raman_tab_compound_match")
                )
            }

            when (selectedTab) {
                0 -> RamanDigitizerTabContent(
                    activeProfile = activeProfile,
                    saveStatus = saveStatus,
                    canvasMode = canvasMode,
                    onCanvasModeChange = { canvasMode = it },
                    isZoomPanLocked = isZoomPanLocked,
                    onToggleZoomPanLock = { isZoomPanLocked = !isZoomPanLocked },
                    onEditActiveProfile = {
                        activeProfile?.let { profileToEdit = it }
                    },
                    spectrumBitmap = spectrumBitmap,
                    calibration = calibration,
                    calibration2D = calibration2D,
                    digitizerUiState = digitizerUiState,
                    markerNotes = markerNotes,
                    onUpdateMarkerNote = { id, note -> viewModel.updateMarkerNote(id, note) },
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
                            val midY = current.baselineYAt(midX)
                            viewModel.updateCalibration(
                                current.copy(
                                    midAnchor = CalibrationAnchor(
                                        normalizedX = midX,
                                        wavenumber = 1800f,
                                        normalizedY = midY
                                    )
                                )
                            )
                            canvasMode = RamanCanvasMode.CALIBRATE
                            viewModel.selectCalibrationPin(CalibrationPinType.MID)
                        } else {
                            viewModel.updateCalibration(current.copy(midAnchor = null))
                        }
                    },
                    onClearImage = { viewModel.clearImage() },
                    onClearPins = { viewModel.clearAllMarkers() },
                    onToleranceChange = { viewModel.setTolerance(it) },
                    onCalibrationChanged = { viewModel.updateCalibration(it) },
                    onCalibration2DChanged = { viewModel.updateCalibration2D(it) },
                    onYBoundsChanged = { iMin, iMax -> viewModel.updateYBounds(iMin, iMax) },
                    onToggleAutoNormalize = { viewModel.toggleAutoNormalize() },
                    onPeakSortModeChange = { viewModel.setPeakSortMode(it) },
                    onMarkerAdded = { viewModel.addMarker(it) },
                    onMarkerMoved = { id, x -> viewModel.onMarkerDrag(id, x) },
                    onMarkerMoved2D = { id, x, y -> viewModel.onMarkerDrag2D(id, x, y) },
                    onMarkerSelected = { viewModel.selectMarker(it) },
                    onClearSelection = { viewModel.selectMarker(null) },
                    onMarkerDeleted = { viewModel.deleteMarker(it) },
                    onNudgeMarker = { id, delta -> viewModel.nudgeMarkerWavenumber(id, delta) },
                    onAnalyzeSpectrum = { viewModel.analyzeIdentifiedPeaks() },
                    onSelectCalibrationPin = { viewModel.selectCalibrationPin(it) },
                    onSelectCalHandle2D = { viewModel.selectCalHandle2D(it) },
                    onNudgeCalibrationPin = { pin, step -> viewModel.nudgeCalibrationPin(pin, step) },
                    onNudgeCalHandle2D = { handle, dx, dy -> viewModel.nudgeCalibrationHandle2D(handle, dx, dy) },
                    onSearchInLibrary = { wn -> viewModel.searchInLibrary(wn) },
                    overlayCompounds = overlayCompounds,
                    onToggleOverlayVisibility = { viewModel.toggleOverlayVisibility(it) },
                    onRemoveOverlay = { viewModel.removeOverlayCompound(it) }
                )
                1 -> RamanLibraryTabContent(
                    searchQuery = inputWavenumber,
                    selectedCategory = selectedCategory,
                    categories = viewModel.categories,
                    searchResults = searchResults,
                    onSearchChange = { viewModel.updateInput(it) },
                    onCategorySelect = { viewModel.selectCategory(it) },
                    onPinToDigitizer = { wn ->
                        canvasMode = RamanCanvasMode.PEAKS
                        viewModel.pinToDigitizer(wn)
                    }
                )
                else -> RamanCompoundMatchTab(
                    pinnedShifts = digitizerUiState.markers.map { it.wavenumber },
                    pinnedIntensities = digitizerUiState.markers.map { m ->
                        digitizerUiState.pinRelIntensities[m.id] ?: m.transmission
                    },
                    toleranceCm = digitizerUiState.toleranceCm,
                    sourceMode = matchSourceMode,
                    rawXyInputText = rawXyInputText,
                    parsedXySpectrum = parsedXySpectrum,
                    xyParseError = xyParseError,
                    domainFilter = compoundDomainFilter,
                    regionMode = compoundRegionMode,
                    searchQuery = compoundSearchQuery,
                    matchResults = compoundMatchResults,
                    isMatching = isMatchingCompounds,
                    overlayCompounds = overlayCompounds,
                    onEnsureDbLoaded = { appCtx -> viewModel.loadDatabase(appCtx) },
                    onSourceModeChange = { viewModel.setMatchSourceMode(it) },
                    onImportRawXyText = { viewModel.importRawXyText(it) },
                    onLoadSampleXy = { useAnatase -> viewModel.loadSampleXySpectrum(useAnatase) },
                    onClearRawXy = { viewModel.clearRawXySpectrum() },
                    onDomainFilterChange = { viewModel.setCompoundDomainFilter(it) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RamanDigitizerTabContent(
    activeProfile: RamanSpectrumProfile?,
    saveStatus: String,
    canvasMode: RamanCanvasMode,
    onCanvasModeChange: (RamanCanvasMode) -> Unit,
    isZoomPanLocked: Boolean,
    onToggleZoomPanLock: () -> Unit,
    onEditActiveProfile: () -> Unit,
    spectrumBitmap: Bitmap?,
    calibration: IrCalibrationAxis,
    digitizerUiState: RamanDigitizerUiState,
    markerNotes: Map<String, String>,
    onUpdateMarkerNote: (String, String) -> Unit,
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
    onClearSelection: () -> Unit,
    onMarkerDeleted: (String) -> Unit,
    onNudgeMarker: (String, Float) -> Unit,
    onAnalyzeSpectrum: () -> Unit,
    onSelectCalibrationPin: (CalibrationPinType?) -> Unit,
    onNudgeCalibrationPin: (CalibrationPinType, Int) -> Unit,
    onSearchInLibrary: (Float) -> Unit,
    overlayCompounds: List<RamanOverlayEntry> = emptyList(),
    onToggleOverlayVisibility: (String) -> Unit = {},
    onRemoveOverlay: (String) -> Unit = {},
    calibration2D: RamanCalibration2D = RamanCalibration2D(),
    onCalibration2DChanged: (RamanCalibration2D) -> Unit = {},
    onYBoundsChanged: (Float, Float) -> Unit = { _, _ -> },
    onToggleAutoNormalize: () -> Unit = {},
    onPeakSortModeChange: (RamanPeakSortMode) -> Unit = {},
    onMarkerMoved2D: (String, Float, Float) -> Unit = { _, _, _ -> },
    onSelectCalHandle2D: (RamanCalHandle2D?) -> Unit = {},
    onNudgeCalHandle2D: (RamanCalHandle2D, Int, Int) -> Unit = { _, _, _ -> }
) {
    val markers = digitizerUiState.markers
    val matches = digitizerUiState.peakMatches
    val toleranceCm = digitizerUiState.toleranceCm
    val hasUnanalyzedChanges = digitizerUiState.hasUnanalyzedChanges

    var leftWavenumber by remember(calibration.startAnchor.wavenumber) {
        mutableFloatStateOf(calibration.startAnchor.wavenumber)
    }
    var rightWavenumber by remember(calibration.endAnchor.wavenumber) {
        mutableFloatStateOf(calibration.endAnchor.wavenumber)
    }
    var splitWavenumber by remember(calibration.midAnchor?.wavenumber) {
        mutableFloatStateOf(calibration.midAnchor?.wavenumber ?: 1800f)
    }

    var editingPinType by remember { mutableStateOf<CalibrationPinType?>(null) }
    var editingYBoundIsMax by remember { mutableStateOf<Boolean?>(null) }
    var noteEditingMarker by remember { mutableStateOf<Pair<String, Float>?>(null) }
    val viewportState = rememberRamanViewportState()

    LaunchedEffect(spectrumBitmap, activeProfile?.id) {
        viewportState.reset()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Compact Active Sample / Laser Metadata Strip (auto-saved back to list)
        item {
            val isSaving = saveStatus.startsWith("Saving")
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onEditActiveProfile)
                    .testTag("raman_active_sample_strip")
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
                            text = activeProfile?.title ?: "Polystyrene Std",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaLine = if (activeProfile != null) {
                            "${activeProfile.laserWavelengthNm} nm · ${activeProfile.sampleState}"
                        } else {
                            "532 nm · Film"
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
                            modifier = Modifier.testTag("raman_edit_active_metadata_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit sample title and laser line",
                                tint = PrimaryPurple,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // 1. Digitizer Controls Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (canvasMode == RamanCanvasMode.CALIBRATE) {
                            "Drag Origin, X-Max (orange), and Y-Max (teal) crosshairs onto your spectrum's axes. Pinch with 2 fingers to zoom up to 6×."
                        } else {
                            "Tap a peak apex to pin its (cm⁻¹, I/I₀%), or drag any pin dot freely in 2D. Pinch with 2 fingers to zoom up to 6×."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Mode Toggle Chips (matching UV-Vis Band Gap, 13C-NMR, and ¹H-NMR precision separation)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RamanCanvasMode.entries.forEach { mode ->
                            val isSelected = canvasMode == mode
                            val chipAccent = if (mode == RamanCanvasMode.CALIBRATE) {
                                Color(0xFFE65100)
                            } else {
                                PrimaryPurple
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    onCanvasModeChange(mode)
                                    if (mode == RamanCanvasMode.CALIBRATE) {
                                        onClearSelection()
                                    } else {
                                        onSelectCalibrationPin(null)
                                    }
                                },
                                label = {
                                    Text(
                                        text = if (mode == RamanCanvasMode.PEAKS && markers.isNotEmpty()) {
                                            "Add / Move Peaks (${markers.size})"
                                        } else {
                                            mode.label
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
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
                                    .testTag("raman_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = calibration.midAnchor != null,
                            onClick = onTogglePiecewise,
                            label = {
                                Text(
                                    if (calibration.midAnchor != null) "Split (3-Pt)" else "2-Point Linear",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Timeline,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 38.dp)
                        )

                        FilledTonalButton(
                            onClick = onLoadSample,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("raman_sample_button")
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

                        Button(
                            onClick = onUploadImage,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("raman_upload_button")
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
                    }

                    if (markers.isNotEmpty() || spectrumBitmap != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Edit Left Anchor",
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            modifier = Modifier.testTag("raman_left_anchor_chip")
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
                                        text = "Split: ${splitWavenumber.roundToInt()} cm⁻¹",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                                    )
                                },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = "Edit Split Anchor",
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                modifier = Modifier.testTag("raman_split_anchor_chip")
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
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Edit Right Anchor",
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            modifier = Modifier.testTag("raman_right_anchor_chip")
                        )
                    }

                    // 2D Y-Axis Intensity Bounds Pills (`I Min` & `I Max`, matching XRD Phase Analyzer)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val iMinLabel = RamanCalibration2DEngine.formatIntensityValue(calibration2D.iMin, true)
                        val iMaxLabel = RamanCalibration2DEngine.formatIntensityValue(calibration2D.iMax, true)
                        InputChip(
                            selected = editingYBoundIsMax == false,
                            onClick = {
                                onClearSelection()
                                onSelectCalHandle2D(RamanCalHandle2D.ORIGIN)
                                editingYBoundIsMax = false
                            },
                            label = {
                                Text(
                                    text = "I Min: $iMinLabel",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Edit I Min",
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            modifier = Modifier.testTag("raman_i_min_chip")
                        )
                        InputChip(
                            selected = digitizerUiState.selectedCalHandle2D == RamanCalHandle2D.Y_MAX || editingYBoundIsMax == true,
                            onClick = {
                                onClearSelection()
                                onSelectCalHandle2D(RamanCalHandle2D.Y_MAX)
                                editingYBoundIsMax = true
                            },
                            label = {
                                Text(
                                    text = "I Max: $iMaxLabel",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Edit I Max",
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            modifier = Modifier.testTag("raman_i_max_chip")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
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

        // 2. Interactive Raman Spectrum Canvas with compact Zoom Toolbar Strip ABOVE the frame
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.testTag("raman_canvas_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val anchorCount = if (calibration.midAnchor != null) 3 else 2
                    val modeBadgeText = if (canvasMode == RamanCanvasMode.CALIBRATE) {
                        "Calibrate · $anchorCount anchors"
                    } else {
                        "Peaks · ${markers.size} pinned"
                    }
                    val modeBadgeColor = if (canvasMode == RamanCanvasMode.CALIBRATE) {
                        Color(0xFFE65100)
                    } else {
                        PrimaryPurple
                    }
                    val zoomLabel = if (viewportState.zoomScale <= 1.02f) {
                        "1×"
                    } else {
                        String.format(java.util.Locale.US, "%.1f×", viewportState.zoomScale)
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
                                .testTag("raman_canvas_mode_badge")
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
                                enabled = viewportState.zoomScale > RAMAN_MIN_ZOOM + 0.02f,
                                modifier = Modifier.testTag("raman_zoom_out_button")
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
                                    .testTag("raman_reset_zoom_button")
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
                                enabled = viewportState.zoomScale < RAMAN_MAX_ZOOM - 0.02f,
                                modifier = Modifier.testTag("raman_zoom_in_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Zoom In",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onToggleZoomPanLock,
                                modifier = Modifier.testTag("raman_zoom_lock_button")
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

                    // Sleek Active Overlay Legend Bar (shows up to 2 overlaid reference stick patterns)
                    if (overlayCompounds.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("raman_active_overlay_legend_bar"),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            overlayCompounds.forEach { entry ->
                                val chipColor = if (entry.colorSlot == 0) {
                                    RamanOverlayColorEmerald
                                } else {
                                    RamanOverlayColorMagenta
                                }
                                val displayLabel = if (entry.compound.formula.isNotBlank()) {
                                    "${entry.labelName} (${entry.compound.formula})"
                                } else {
                                    entry.labelName
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(
                                                color = if (entry.isVisible) chipColor else chipColor.copy(alpha = 0.30f),
                                                shape = CircleShape
                                            )
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = displayLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (entry.isVisible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = chipColor.copy(alpha = if (entry.isVisible) 0.14f else 0.06f)
                                    ) {
                                        Text(
                                            text = entry.scoreLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (entry.isVisible) chipColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onToggleOverlayVisibility(entry.compound.id) },
                                        modifier = Modifier.testTag("raman_overlay_eye_${entry.compound.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (entry.isVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                            contentDescription = if (entry.isVisible) "Hide ${entry.labelName} overlay" else "Show ${entry.labelName} overlay",
                                            tint = if (entry.isVisible) chipColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveOverlay(entry.compound.id) },
                                        modifier = Modifier.testTag("raman_overlay_remove_${entry.compound.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove ${entry.labelName} overlay",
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
                                RamanCanvasOverlay(
                                    id = entry.compound.id,
                                    name = entry.labelName,
                                    color = if (entry.colorSlot == 0) RamanOverlayColorEmerald else RamanOverlayColorMagenta,
                                    peaks = entry.compound.peaks
                                )
                            }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(330.dp)
                    ) {
                        RamanSpectrumCanvas(
                            calibration = calibration,
                            markers = markers,
                            mode = canvasMode,
                            isZoomPanLocked = isZoomPanLocked,
                            viewportState = viewportState,
                            onCalibrationChanged = onCalibrationChanged,
                            onMarkerAdded = onMarkerAdded,
                            onMarkerMoved = onMarkerMoved,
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
                            calibration2D = calibration2D,
                            onCalibration2DChanged = onCalibration2DChanged,
                            markerNormY = digitizerUiState.markerNormY,
                            pinRelIntensities = digitizerUiState.pinRelIntensities,
                            onMarkerMoved2D = onMarkerMoved2D,
                            selectedCalHandle2D = digitizerUiState.selectedCalHandle2D,
                            onCalHandle2DSelected = { handle ->
                                onClearSelection()
                                onSelectCalHandle2D(handle)
                            }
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
                                        "Interactive Raman Digitizer Canvas",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryPurple
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Tap 'Sample' above or import a Raman spectrum image to calibrate the axis and digitize peaks.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Button(onClick = onLoadSample) {
                                        Text("Load Standard Raman Model")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2.5 Fine-Tuning Nudge Controller (Proportional typography, no commas)
        item {
            val activeCalHandle = digitizerUiState.selectedCalHandle2D
            if (activeCalHandle != null || digitizerUiState.selectedCalibrationPin != null) {
                RamanCalibrationFineTuningBar(
                    selectedPin = digitizerUiState.selectedCalibrationPin,
                    selectedHandle2D = activeCalHandle,
                    calibration = calibration,
                    calibration2D = calibration2D,
                    onNudge = { delta ->
                        if (activeCalHandle != null) {
                            onNudgeCalHandle2D(activeCalHandle, delta, 0)
                        } else {
                            digitizerUiState.selectedCalibrationPin?.let { pin ->
                                onNudgeCalibrationPin(pin, delta)
                            }
                        }
                    },
                    onNudge2D = { dx, dy ->
                        activeCalHandle?.let { onNudgeCalHandle2D(it, dx, dy) }
                    },
                    onDeleteSplitPin = {
                        onTogglePiecewise()
                        onSelectCalHandle2D(null)
                    },
                    onEditWavenumber = {
                        editingPinType = digitizerUiState.selectedCalibrationPin
                    },
                    onEditYMax = {
                        editingYBoundIsMax = true
                    },
                    onClose = { onSelectCalHandle2D(null) }
                )
            } else {
                val activeSelectedId = digitizerUiState.selectedPeakId ?: digitizerUiState.selectedMarkerId
                val selectedMarker = markers.firstOrNull { it.id == activeSelectedId }
                val selectedPeak = selectedMarker?.let {
                    FtIrPeak(id = it.id, wavenumber = it.wavenumber, transmission = it.transmission)
                }
                val selectedRelPct = selectedMarker?.let {
                    digitizerUiState.pinRelIntensities[it.id] ?: it.transmission
                }
                RamanPeakFineTuningBar(
                    selectedPeak = selectedPeak,
                    relIntensityPct = selectedRelPct,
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

        // 2.75 Live Extracted Peaks Summary Card (Shift cm⁻¹ + I/I₀ %, sort toggle, Auto-Normalize I/I₀)
        if (markers.isNotEmpty()) {
            item {
                RamanExtractedPeaksSummaryCard(
                    markers = markers,
                    pinRelIntensities = digitizerUiState.pinRelIntensities,
                    pinRawIntensities = digitizerUiState.pinIntensities,
                    calibration2D = calibration2D,
                    sortMode = digitizerUiState.peakSortMode,
                    selectedMarkerId = digitizerUiState.selectedPeakId ?: digitizerUiState.selectedMarkerId,
                    onSortModeChange = onPeakSortModeChange,
                    onToggleAutoNormalize = onToggleAutoNormalize,
                    onSelectMarker = onMarkerSelected,
                    onDeleteMarker = onMarkerDeleted
                )
            }
        }

        // 3. Prominent Action Button: Analyze Spectrum
        item {
            val count = markers.size
            val buttonText = if (count > 0) {
                "Analyze Raman Spectrum ($count ${if (count == 1) "Peak" else "Peaks"})"
            } else {
                "Analyze Spectrum (Drop Pins Above)"
            }

            Button(
                onClick = onAnalyzeSpectrum,
                enabled = markers.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("analyze_raman_button"),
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

        // 4. Instructions Tip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tip: Use Calibrate Axis to drag orange 2D crosshairs freely onto the cm⁻¹ baseline • Switch to Add / Move Peaks to drop or drag peak pins with the magnifier loupe • Pinch with 2 fingers to zoom up to 6×",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 5. Peaks & Assignments Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Identified Raman Bands (${matches.size})",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = PrimaryPurple
                )
                if (matches.isNotEmpty()) {
                    Text(
                        text = "Sorted by Wavenumber",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                            "No peak pins placed yet. Tap any Raman emission band on the canvas above!"
                        } else {
                            "Markers placed. Tap 'Analyze Raman Spectrum (${markers.size} Peaks)' to query matching bonds."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(matches, key = { it.marker.id }) { match ->
                RamanPeakMatchCard(
                    match = match,
                    userNote = markerNotes[match.marker.id].orEmpty(),
                    onEditNote = { noteEditingMarker = match.marker.id to match.marker.wavenumber },
                    onDelete = { onMarkerDeleted(match.marker.id) },
                    onSelect = { onMarkerSelected(match.marker.id) },
                    onSearchInLibrary = { onSearchInLibrary(match.marker.wavenumber) }
                )
            }
        }
    }

    // Edit Calibration Dialog
    val activeEditPin = editingPinType
    if (activeEditPin != null) {
        val currentWn = when (activeEditPin) {
            CalibrationPinType.START -> leftWavenumber
            CalibrationPinType.MID -> splitWavenumber
            CalibrationPinType.END -> rightWavenumber
        }
        EditRamanCalibrationDialog(
            pinType = activeEditPin,
            currentWavenumber = currentWn,
            onConfirm = { newWn ->
                when (activeEditPin) {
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
                }
                editingPinType = null
            },
            onDismiss = { editingPinType = null }
        )
    }

    // Edit Y-Axis Intensity Bound (`I Min` or `I Max`) Dialog
    val editingYMax = editingYBoundIsMax
    if (editingYMax != null) {
        EditRamanYBoundDialog(
            isMax = editingYMax,
            currentValue = if (editingYMax) calibration2D.iMax else calibration2D.iMin,
            otherBound = if (editingYMax) calibration2D.iMin else calibration2D.iMax,
            onConfirm = { newVal ->
                if (editingYMax) {
                    onYBoundsChanged(calibration2D.iMin, newVal)
                } else {
                    onYBoundsChanged(newVal, calibration2D.iMax)
                }
                editingYBoundIsMax = null
            },
            onDismiss = { editingYBoundIsMax = null }
        )
    }

    // Optional Peak Band Assignment Note Dialog
    val noteTarget = noteEditingMarker
    if (noteTarget != null) {
        var noteText by remember(noteTarget.first) { mutableStateOf(markerNotes[noteTarget.first].orEmpty()) }
        AlertDialog(
            onDismissRequest = { noteEditingMarker = null },
            title = {
                Text(
                    text = "Band Note (${noteTarget.second.roundToInt()} cm⁻¹)",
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
                    label = { Text("Custom Assignment Note") },
                    placeholder = { Text("e.g., D-band, PO₄³⁻ control peak") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateMarkerNote(noteTarget.first, noteText)
                        noteEditingMarker = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { noteEditingMarker = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun RamanPeakMatchCard(
    match: RamanPeakMatch,
    userNote: String = "",
    onEditNote: () -> Unit = {},
    onDelete: () -> Unit,
    onSelect: () -> Unit,
    onSearchInLibrary: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (match.marker.isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (match.marker.isSelected) Color(0xFFFFB300) else PrimaryPurple,
                        modifier = Modifier.size(10.dp)
                    ) {}
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${match.marker.wavenumber.roundToInt()} cm⁻¹",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = PrimaryPurple,
                        maxLines = 1
                    )
                    Spacer(Modifier.width(6.dp))
                    val relPct = match.relIntensity.roundToInt().coerceIn(0, 100)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = PrimaryPurple.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "I/I₀ $relPct%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            color = PrimaryPurple,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = if (match.matchedPeaks.isEmpty()) "Unassigned" else "${match.matchedPeaks.size} match",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            color = if (match.matchedPeaks.isEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEditNote) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Add or edit assignment note",
                            modifier = Modifier.size(18.dp),
                            tint = PrimaryPurple
                        )
                    }
                    IconButton(onClick = onSearchInLibrary) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search in Library",
                            modifier = Modifier.size(18.dp),
                            tint = PrimaryPurple
                        )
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

            if (userNote.isNotBlank()) {
                Text(
                    text = "Note: $userNote",
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = PrimaryPurple,
                    modifier = Modifier.padding(end = 8.dp, bottom = 6.dp)
                )
            }

            Column(modifier = Modifier.padding(end = 8.dp)) {
                if (match.matchedPeaks.isEmpty()) {
                    Text(
                        text = "No standard Raman peak registered within tolerance window. May correspond to complex lattice modes, low-intensity combination bands, or baseline background.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    match.matchedPeaks.forEachIndexed { index, peak ->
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
                                    text = peak.bond,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = when (peak.intensity.lowercase()) {
                                        "very strong", "strong" -> MaterialTheme.colorScheme.errorContainer
                                        "medium", "medium-strong" -> MaterialTheme.colorScheme.tertiaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ) {
                                    Text(
                                        text = peak.intensity,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }

                            Text(
                                text = peak.functionalGroup,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Text(
                                text = "Reference Interval: ${peak.minWavenumber}–${peak.maxWavenumber} cm⁻¹",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = PrimaryPurple
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RamanLibraryTabContent(
    searchQuery: String,
    selectedCategory: String,
    categories: List<String>,
    searchResults: List<RamanPeak>,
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
                    .testTag("raman_search_input"),
                placeholder = { Text("Search PO4, TiO2, sp2, C=C, or cm⁻¹ (e.g. 1580)") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = PrimaryPurple) },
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (searchQuery.isBlank()) {
                        "Common Raman Shifts (${searchResults.size})"
                    } else {
                        "Matching Results (${searchResults.size})"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = PrimaryPurple
                )
            }
        }

        if (searchResults.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching Raman shifts found. Try a different wavenumber or keyword.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(searchResults) { peak ->
                RamanLibraryCard(
                    peak = peak,
                    onPin = {
                        val centerWn = (peak.minWavenumber + peak.maxWavenumber) / 2f
                        onPinToDigitizer(centerWn)
                    }
                )
            }
        }
    }
}

@Composable
fun RamanLibraryCard(
    peak: RamanPeak,
    onPin: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = peak.bond,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPurple,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = when (peak.intensity.lowercase()) {
                        "very strong", "strong" -> MaterialTheme.colorScheme.errorContainer
                        "medium", "medium-strong" -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = peak.intensity,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Group: ",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextDark
                )
                Text(
                    text = peak.functionalGroup,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextDark
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${peak.minWavenumber}–${peak.maxWavenumber} cm⁻¹",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = PrimaryPurple
                )

                TextButton(
                    onClick = onPin,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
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

@Composable
private fun EditRamanCalibrationDialog(
    pinType: CalibrationPinType,
    currentWavenumber: Float,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var textValue by remember(currentWavenumber) {
        mutableStateOf(currentWavenumber.roundToInt().toString())
    }
    val parsedValue = textValue.toFloatOrNull()
    val isValid = parsedValue != null && parsedValue >= 0f

    val title = when (pinType) {
        CalibrationPinType.START -> "Edit Left Calibration Anchor"
        CalibrationPinType.MID -> "Edit Split Point Anchor"
        CalibrationPinType.END -> "Edit Right Calibration Anchor"
    }

    val presets = when (pinType) {
        CalibrationPinType.START -> listOf(0, 100, 200, 400)
        CalibrationPinType.MID -> listOf(1800, 2000, 2200, 2400)
        CalibrationPinType.END -> listOf(3000, 3200, 3500, 4000)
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
                    text = "Assign an exact wavenumber (cm⁻¹) to calibrate this reference tick mark against the Raman chart axis:",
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
                        .testTag("raman_calibration_wavenumber_input")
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
                modifier = Modifier.testTag("save_raman_calibration_button")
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
private fun RamanExtractedPeaksSummaryCard(
    markers: List<com.example.data.ir.IrMarker>,
    pinRelIntensities: Map<String, Float>,
    pinRawIntensities: Map<String, Float>,
    calibration2D: RamanCalibration2D,
    sortMode: RamanPeakSortMode,
    selectedMarkerId: String?,
    onSortModeChange: (RamanPeakSortMode) -> Unit,
    onToggleAutoNormalize: () -> Unit,
    onSelectMarker: (String) -> Unit,
    onDeleteMarker: (String) -> Unit
) {
    val sortedMarkers = remember(markers, pinRelIntensities, sortMode) {
        when (sortMode) {
            RamanPeakSortMode.SHIFT_ASC -> markers.sortedBy { it.wavenumber }
            RamanPeakSortMode.INTENSITY_DESC -> markers.sortedByDescending { m ->
                pinRelIntensities[m.id] ?: m.transmission
            }
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("raman_extracted_peaks_summary_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Extracted Peaks (${markers.size})",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = PrimaryPurple
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RamanPeakSortMode.entries.forEach { mode ->
                        FilterChip(
                            selected = sortMode == mode,
                            onClick = { onSortModeChange(mode) },
                            label = {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.testTag("raman_sort_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = calibration2D.autoNormalize,
                    onClick = onToggleAutoNormalize,
                    label = {
                        Text(
                            text = if (calibration2D.autoNormalize) "Auto-Normalize I/I₀: ON" else "Auto-Normalize I/I₀: OFF",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("raman_auto_normalize_chip")
                )
                if (calibration2D.isCustomCountsScale) {
                    Text(
                        text = "${RamanCalibration2DEngine.formatIntensityValue(calibration2D.iMin, true)}–${RamanCalibration2DEngine.formatIntensityValue(calibration2D.iMax, true)} cts",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(26.dp)
                )
                Text(
                    text = "Shift (cm⁻¹)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "I/I₀ (%)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(64.dp)
                )
                if (calibration2D.isCustomCountsScale) {
                    Text(
                        text = "Raw",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(54.dp)
                    )
                }
                Spacer(modifier = Modifier.width(36.dp))
            }

            sortedMarkers.forEachIndexed { idx, marker ->
                val isSelected = marker.id == selectedMarkerId
                val relPct = (pinRelIntensities[marker.id] ?: marker.transmission).roundToInt().coerceIn(0, 100)
                val rawVal = pinRawIntensities[marker.id] ?: relPct.toFloat()
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) PrimaryPurple.copy(alpha = 0.10f) else Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMarker(marker.id) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 0.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = if (isSelected) PrimaryPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.width(26.dp)
                        )
                        Text(
                            text = "${marker.wavenumber.roundToInt()}",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (isSelected) PrimaryPurple else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$relPct%",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (relPct >= 90) Color(0xFF0F766E) else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.width(64.dp)
                        )
                        if (calibration2D.isCustomCountsScale) {
                            Text(
                                text = RamanCalibration2DEngine.formatIntensityValue(rawVal, true),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.width(54.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteMarker(marker.id) },
                            modifier = Modifier.testTag("raman_summary_delete_${marker.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete peak pin",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditRamanYBoundDialog(
    isMax: Boolean,
    currentValue: Float,
    otherBound: Float,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var textValue by remember(currentValue) {
        mutableStateOf(
            if (currentValue == currentValue.roundToInt().toFloat()) {
                currentValue.roundToInt().toString()
            } else {
                currentValue.toString()
            }
        )
    }
    val parsedValue = textValue.toFloatOrNull()
    val isValid = parsedValue != null &&
        parsedValue.isFinite() &&
        kotlin.math.abs(parsedValue - otherBound) > 1e-3f

    val title = if (isMax) "Edit Y-Axis Top (I Max)" else "Edit Y-Axis Baseline (I Min)"
    val presets = if (isMax) listOf(100, 1000, 5000, 10000) else listOf(0, 10, 100, 500)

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
                    text = "Set the calibrated intensity value (relative % or raw detector counts) corresponding to this horizontal grid boundary:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = textValue,
                    onValueChange = { raw ->
                        textValue = raw.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' }
                    },
                    label = { Text(if (isMax) "I Max Value" else "I Min Value") },
                    singleLine = true,
                    isError = !isValid && textValue.isNotEmpty(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("raman_y_bound_input")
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
                onClick = { parsedValue?.let { onConfirm(it) } },
                enabled = isValid,
                modifier = Modifier.testTag("save_raman_y_bound_button")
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
