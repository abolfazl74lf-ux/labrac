package com.example.ui.calculators.carbonnmr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.calculators.carbonnmr.digitizer.CARBON_NMR_MAX_ZOOM
import com.example.ui.calculators.carbonnmr.digitizer.CARBON_NMR_MIN_ZOOM
import com.example.ui.calculators.carbonnmr.digitizer.CarbonNmrCalibrationFineTuningBar
import com.example.ui.calculators.carbonnmr.digitizer.CarbonNmrPeakFineTuningBar
import com.example.ui.calculators.carbonnmr.digitizer.CarbonNmrSpectrumCanvas
import com.example.ui.calculators.carbonnmr.digitizer.rememberCarbonNmrViewportState
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ShareAction
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import java.util.Locale

/**
 * ¹³C-NMR Analyzer — Interactive Digitizer with Multi-Spectrum Persistence, DEPT Classification,
 * and Chemical Shift Library.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarbonNmrAnalyzerScreen(
    viewModel: CarbonNmrAnalyzerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Load saved workspace once on launch and flush pending auto-save on pause/stop/dispose
    LaunchedEffect(Unit) {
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

    // Navigation & State
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val digitizerState by viewModel.digitizerState.collectAsStateWithLifecycle()
    val calibration by viewModel.calibration.collectAsStateWithLifecycle()
    val spectrumBitmap by viewModel.spectrumBitmap.collectAsStateWithLifecycle()

    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfileId by viewModel.activeProfileId.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val saveStatus by viewModel.saveStatus.collectAsStateWithLifecycle()
    val thumbnailCacheVersion by viewModel.thumbnailCacheVersion.collectAsStateWithLifecycle()

    val inputShift by viewModel.inputShift.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

    var isShowingEditor by rememberSaveable { mutableStateOf(false) }
    var canvasMode by rememberSaveable { mutableStateOf(CarbonNmrCanvasMode.PEAKS) }
    var isZoomPanLocked by rememberSaveable { mutableStateOf(false) }

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var profileToEdit by remember { mutableStateOf<CarbonNmrSpectrumProfile?>(null) }
    var peakToDirectEdit by remember { mutableStateOf<Carbon13Peak?>(null) }
    var pinToDirectEdit by remember { mutableStateOf<CarbonNmrCalibrationPinType?>(null) }

    // Screen 1: Dedicated "13C-NMR Spectra" landing list screen (matching TLC Reaction Profiles)
    if (!isShowingEditor) {
        CarbonNmrProfilesScreen(
            profiles = profiles,
            onBack = {
                viewModel.flushSaveNow()
                onBack()
            },
            onSelectProfile = { profile ->
                viewModel.switchToSpectrum(profile.id)
                isShowingEditor = true
            },
            onCreateProfile = { title, solvent, frequencyMHz, notes ->
                viewModel.createNewSpectrum(title, solvent, frequencyMHz, notes)
                isShowingEditor = true
            },
            onUpdateProfileMetadata = { id, title, solvent, frequencyMHz, notes ->
                viewModel.updateSpectrumMetadata(id, title, solvent, frequencyMHz, notes)
            },
            onDeleteProfile = { id ->
                viewModel.deleteSpectrum(id)
            }
        )
        return
    }

    // Intercept system Back inside the editor to flush changes and return to "13C-NMR Spectra"
    BackHandler {
        viewModel.flushSaveNow()
        isShowingEditor = false
    }

    // Image Picker for Spectrum Charts
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream)
                    if (bmp != null) {
                        viewModel.importBitmap(bmp)
                        canvasMode = CarbonNmrCanvasMode.CALIBRATE
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "13C-NMR Analyzer",
            title = "Audio Guide — 13C-NMR Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind 13C-NMR & DEPT",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = CarbonNmrScienceInfoSections
        )
    }

    // Metadata edit dialog for active spectrum inside editor

    if (profileToEdit != null) {
        val target = profileToEdit!!
        SpectrumMetadataDialog(
            isEditMode = true,
            initialTitle = target.title,
            initialSolvent = target.solvent,
            initialFrequencyMHz = target.frequencyMHz,
            initialNotes = target.notes,
            onConfirm = { title, solvent, frequencyMHz, notes ->
                viewModel.updateSpectrumMetadata(target.id, title, solvent, frequencyMHz, notes)
                profileToEdit = null
            },
            onDismiss = { profileToEdit = null }
        )
    }

    // Direct Peak PPM Edit Dialog
    if (peakToDirectEdit != null) {
        val peak = peakToDirectEdit!!
        var tempPpmText by remember { mutableStateOf(String.format(Locale.US, "%.1f", peak.ppm)) }
        AlertDialog(
            onDismissRequest = { peakToDirectEdit = null },
            title = { Text("Set Chemical Shift (ppm)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter precise ¹³C shift in ppm (e.g., 172.5):",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = tempPpmText,
                        onValueChange = { tempPpmText = it },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("direct_peak_ppm_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = tempPpmText.toDoubleOrNull()
                        if (parsed != null) {
                            viewModel.setPeakPpm(peak.id, parsed)
                        }
                        peakToDirectEdit = null
                    }
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { peakToDirectEdit = null }) { Text("Cancel") }
            }
        )
    }

    // Direct Calibration Anchor PPM Edit Dialog
    if (pinToDirectEdit != null) {
        val pin = pinToDirectEdit!!
        val currentPpm = when (pin) {
            CarbonNmrCalibrationPinType.START -> calibration.startAnchor.ppm
            CarbonNmrCalibrationPinType.END -> calibration.endAnchor.ppm
            CarbonNmrCalibrationPinType.MID -> calibration.midAnchor?.ppm ?: 100.0
        }
        var tempPpmText by remember { mutableStateOf(String.format(Locale.US, "%.1f", currentPpm)) }
        val pinName = when (pin) {
            CarbonNmrCalibrationPinType.START -> "Left Downfield Anchor"
            CarbonNmrCalibrationPinType.END -> "Right Upfield Anchor"
            CarbonNmrCalibrationPinType.MID -> "Split Anchor"
        }

        AlertDialog(
            onDismissRequest = { pinToDirectEdit = null },
            title = { Text("Calibrate $pinName") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter reference shift in ppm for this calibration marker:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = tempPpmText,
                        onValueChange = { tempPpmText = it },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = tempPpmText.toDoubleOrNull()
                        if (parsed != null) {
                            viewModel.setAnchorPpm(pin, parsed)
                        }
                        pinToDirectEdit = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { pinToDirectEdit = null }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "13C-NMR Analyzer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "13C Digitizer & DEPT Shift Library",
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
                        modifier = Modifier.testTag("carbon_nmr_editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (selectedTab == 0 && digitizerState.peaks.isNotEmpty()) {
                            ShareAction(
                                text = viewModel.generateReport()
                            )
                        }
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("carbon_nmr_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("carbon_nmr_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind 13C-NMR & DEPT"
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
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = PrimaryPurple,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("carbon_nmr_tab_row")
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { viewModel.setSelectedTab(0) },
                    text = { Text("¹³C Digitizer", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, modifier = Modifier.size(20.dp)) },
                    modifier = Modifier.testTag("tab_13c_digitizer")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { viewModel.setSelectedTab(1) },
                    text = { Text("Chemical Shift Library", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(20.dp)) },
                    modifier = Modifier.testTag("tab_chemical_shift_library")
                )
            }

            when (selectedTab) {
                0 -> {
                    CarbonNmrDigitizerTabContent(
                        viewModel = viewModel,
                        digitizerState = digitizerState,
                        calibration = calibration,
                        spectrumBitmap = spectrumBitmap,
                        activeProfile = activeProfile,
                        saveStatus = saveStatus,
                        canvasMode = canvasMode,
                        isZoomPanLocked = isZoomPanLocked,
                        onCanvasModeChange = { canvasMode = it },
                        onToggleZoomPanLock = { isZoomPanLocked = !isZoomPanLocked },
                        onEditActiveProfile = {
                            activeProfile?.let { profileToEdit = it }
                        },
                        onDirectEditPeakPpm = { peakToDirectEdit = it },
                        onDirectEditPinPpm = { pinToDirectEdit = it },
                        onPickPhoto = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }
                1 -> {
                    CarbonNmrLibraryTabContent(
                        inputShift = inputShift,
                        selectedCategory = selectedCategory,
                        searchResults = searchResults,
                        onInputChange = { viewModel.updateInput(it) },
                        onCategorySelect = { viewModel.setCategory(it) },
                        onPinToDigitizer = { ppm, carbonType ->
                            canvasMode = CarbonNmrCanvasMode.PEAKS
                            viewModel.pinToDigitizer(ppm, carbonType)
                        }
                    )
                }
            }
        }
    }
}

// --- Digitizer Tab Content ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarbonNmrDigitizerTabContent(
    viewModel: CarbonNmrAnalyzerViewModel,
    digitizerState: CarbonNmrDigitizerUiState,
    calibration: CarbonNmrCalibrationAxis,
    spectrumBitmap: Bitmap?,
    activeProfile: CarbonNmrSpectrumProfile?,
    saveStatus: String,
    canvasMode: CarbonNmrCanvasMode,
    isZoomPanLocked: Boolean,
    onCanvasModeChange: (CarbonNmrCanvasMode) -> Unit,
    onToggleZoomPanLock: () -> Unit,
    onEditActiveProfile: () -> Unit,
    onDirectEditPeakPpm: (Carbon13Peak) -> Unit,
    onDirectEditPinPpm: (CarbonNmrCalibrationPinType) -> Unit,
    onPickPhoto: () -> Unit
) {
    val selectedPeak = digitizerState.peaks.firstOrNull { it.id == digitizerState.selectedPeakId }
    val isSaving = saveStatus.startsWith("Saving")
    val viewportState = rememberCarbonNmrViewportState()

    LaunchedEffect(spectrumBitmap, activeProfile?.id) {
        viewportState.reset()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("carbon_digitizer_container"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Compact Active Compound / Solvent Metadata Strip (auto-saved back to list)
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onEditActiveProfile)
                    .testTag("carbon_nmr_active_compound_strip")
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
                            text = activeProfile?.title ?: "Sample Compound",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeProfile?.let { "${it.solvent} · ${it.frequencyMHz} MHz" } ?: "CDCl₃ · 100 MHz",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = PrimaryPurple,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isSaving) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                Color(0xFFE8F5E9)
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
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
                            modifier = Modifier.testTag("carbon_nmr_edit_active_metadata_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit compound title and solvent",
                                tint = PrimaryPurple,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Toolbar: Spectrum Controls & Scale Options
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Insights, contentDescription = null, tint = PrimaryPurple, modifier = Modifier.size(20.dp))
                            Text(
                                text = "¹³C Spectrum Canvas",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = PrimaryPurple.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "${digitizerState.peaks.size} Peaks",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = PrimaryPurple,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = if (canvasMode == CarbonNmrCanvasMode.CALIBRATE) {
                            "Drag the 2D blue crosshairs freely in X and Y onto your spectrum's ppm axis line. Pinch with 2 fingers to zoom up to 6×."
                        } else {
                            "Tap canvas to add a peak pin, or drag any peak pill/stem. Pinch with 2 fingers to zoom up to 6×."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Mode Toggle Chips (matching UV-Vis Band Gap precision separation)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CarbonNmrCanvasMode.entries.forEach { mode ->
                            val isSelected = canvasMode == mode
                            val chipAccent = if (mode == CarbonNmrCanvasMode.CALIBRATE) {
                                Color(0xFF0288D1)
                            } else {
                                PrimaryPurple
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    onCanvasModeChange(mode)
                                    if (mode == CarbonNmrCanvasMode.CALIBRATE) {
                                        viewModel.selectPeak(null)
                                    } else {
                                        viewModel.selectCalibrationPin(null)
                                    }
                                },
                                label = {
                                    Text(
                                        text = if (mode == CarbonNmrCanvasMode.PEAKS && digitizerState.peaks.isNotEmpty()) {
                                            "Add / Move Peaks (${digitizerState.peaks.size})"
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
                                    .testTag("carbon_nmr_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    // Non-clipping FlowRow for Sample Chart, Import Image, + Split Anchor, Clear
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { viewModel.loadSampleSpectrum() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("load_sample_spectrum_button")
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Sample Chart",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        OutlinedButton(
                            onClick = onPickPhoto,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("import_chart_button")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Import Image",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val addingSplit = calibration.midAnchor == null
                                viewModel.toggleSplitAnchor()
                                if (addingSplit) {
                                    onCanvasModeChange(CarbonNmrCanvasMode.CALIBRATE)
                                    viewModel.selectCalibrationPin(CarbonNmrCalibrationPinType.MID)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("toggle_split_pin_button")
                        ) {
                            Icon(Icons.Default.LinearScale, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (calibration.midAnchor == null) "+ Split Anchor" else "Remove Split",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        if (digitizerState.peaks.isNotEmpty()) {
                            TextButton(
                                onClick = { viewModel.clearAllPeaks() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .testTag("clear_all_peaks_button")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Clear",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Spectrum Interactive Canvas with compact UV-Vis style Zoom Toolbar Strip ABOVE the frame
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("carbon_nmr_canvas_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val anchorCount = if (calibration.midAnchor != null) 3 else 2
                    val modeBadgeText = if (canvasMode == CarbonNmrCanvasMode.CALIBRATE) {
                        "Calibrate · $anchorCount anchors"
                    } else {
                        "Peaks · ${digitizerState.peaks.size} pinned"
                    }
                    val modeBadgeColor = if (canvasMode == CarbonNmrCanvasMode.CALIBRATE) {
                        Color(0xFF0288D1)
                    } else {
                        PrimaryPurple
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
                                .testTag("carbon_nmr_canvas_mode_badge")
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
                                enabled = viewportState.zoomScale > CARBON_NMR_MIN_ZOOM + 0.02f,
                                modifier = Modifier.testTag("carbon_nmr_zoom_out_button")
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
                                    .testTag("carbon_nmr_reset_zoom_button")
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
                                enabled = viewportState.zoomScale < CARBON_NMR_MAX_ZOOM - 0.02f,
                                modifier = Modifier.testTag("carbon_nmr_zoom_in_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Zoom In",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onToggleZoomPanLock,
                                modifier = Modifier.testTag("carbon_nmr_zoom_lock_button")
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

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(330.dp)
                    ) {
                        CarbonNmrSpectrumCanvas(
                            calibration = calibration,
                            peaks = digitizerState.peaks,
                            mode = canvasMode,
                            isZoomPanLocked = isZoomPanLocked,
                            viewportState = viewportState,
                            onCalibrationChanged = { viewModel.updateCalibration(it) },
                            onPeakAdded = { point ->
                                viewModel.addPeak(point.x)
                            },
                            onPeakMoved = { id, normX ->
                                viewModel.movePeak(id, normX)
                            },
                            onPeakSelected = { id ->
                                viewModel.selectPeak(id)
                            },
                            onPeakDeleted = { id ->
                                viewModel.deletePeak(id)
                            },
                            bitmap = spectrumBitmap,
                            selectedPeakId = digitizerState.selectedPeakId,
                            selectedCalibrationPin = digitizerState.selectedCalibrationPin,
                            onCalibrationPinSelected = { pinType ->
                                viewModel.selectCalibrationPin(pinType)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // Fine-Tuning Floating Bars
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CarbonNmrPeakFineTuningBar(
                    selectedPeak = selectedPeak,
                    onNudge = { deltaPpm -> viewModel.nudgePeakPpm(deltaPpm) },
                    onCarbonTypeSelected = { carbonType ->
                        if (selectedPeak != null) {
                            viewModel.setPeakCarbonType(selectedPeak.id, carbonType)
                        }
                    },
                    onLookupInLibrary = {
                        if (selectedPeak != null) {
                            viewModel.searchInLibraryForPeak(selectedPeak.ppm)
                        }
                    },
                    onDelete = {
                        if (selectedPeak != null) {
                            viewModel.deletePeak(selectedPeak.id)
                        }
                    },
                    onClose = { viewModel.selectPeak(null) },
                    onDirectEditPpm = if (selectedPeak != null) {
                        { onDirectEditPeakPpm(selectedPeak) }
                    } else null
                )

                CarbonNmrCalibrationFineTuningBar(
                    selectedPin = digitizerState.selectedCalibrationPin,
                    calibration = calibration,
                    onNudge = { deltaPx ->
                        digitizerState.selectedCalibrationPin?.let { pin ->
                            viewModel.nudgeCalibrationPin(pin, deltaPx)
                        }
                    },
                    onDeleteSplitPin = { viewModel.toggleSplitAnchor() },
                    onEditPpm = digitizerState.selectedCalibrationPin?.let { pin ->
                        { onDirectEditPinPpm(pin) }
                    },
                    onClose = { viewModel.selectCalibrationPin(null) }
                )
            }
        }

        // Automated Analysis & Matches Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "¹³C Peak Identification",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple
                    )
                    Text(
                        text = "Tolerance: ±${String.format(Locale.US, "%.1f", digitizerState.tolerancePpm)} ppm",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = { viewModel.analyzeSpectrum() },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("analyze_peaks_button")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Analyze", fontWeight = FontWeight.Bold)
                }
            }
        }

        // List of Identified Peaks & Matching Functional Groups
        if (digitizerState.peaks.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No peaks digitized yet. Tap the chart canvas, import an image, or tap 'Sample Chart' to add ¹³C peaks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextDark.copy(alpha = 0.7f),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(digitizerState.peakMatches) { match ->
                CarbonPeakMatchCard(
                    match = match,
                    tolerancePpm = digitizerState.tolerancePpm,
                    onSelect = {
                        onCanvasModeChange(CarbonNmrCanvasMode.PEAKS)
                        viewModel.selectPeak(match.peak.id)
                    },
                    onLookup = { viewModel.searchInLibraryForPeak(match.peak.ppm) },
                    onDelete = { viewModel.deletePeak(match.peak.id) }
                )
            }
        }
    }
}

@Composable
private fun CarbonPeakMatchCard(
    match: Carbon13PeakMatch,
    tolerancePpm: Double,
    onSelect: () -> Unit,
    onLookup: () -> Unit,
    onDelete: () -> Unit
) {
    val peak = match.peak
    val isSelected = peak.isSelected

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("peak_match_card_${String.format(Locale.US, "%.1f", peak.ppm).replace(".", "_")}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surface
        ),
        border = if (isSelected) BorderStroke(1.5.dp, PrimaryPurple) else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "δ ${String.format(Locale.US, "%.1f", peak.ppm)} ppm",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = PrimaryPurple
                    )

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (peak.carbonType != CarbonType.UNASSIGNED) PrimaryPurple.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = peak.carbonType.code,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (peak.carbonType != CarbonType.UNASSIGNED) PrimaryPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onLookup) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = "Lookup peak in library",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete peak",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (peak.carbonType != CarbonType.UNASSIGNED) {
                Text(
                    text = "DEPT Signature: ${peak.carbonType.deptHint}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            if (match.matchedShifts.isEmpty()) {
                Text(
                    text = "No reference shifts found within ±${String.format(Locale.US, "%.1f", tolerancePpm)} ppm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Compatible Functional Environments (${match.matchedShifts.size}):",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryPurple
                )

                match.matchedShifts.take(3).forEach { ref ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${ref.carbonEnvironment} (${ref.functionalGroup})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = ref.notes,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${String.format(Locale.US, "%.1f", ref.minPpm)}–${String.format(Locale.US, "%.1f", ref.maxPpm)} ppm",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = PrimaryPurple,
                            maxLines = 1
                        )
                    }
                }
                if (match.matchedShifts.size > 3) {
                    Text(
                        text = "+ ${match.matchedShifts.size - 3} more library matches",
                        style = MaterialTheme.typography.labelSmall,
                        color = PrimaryPurple,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable(onClick = onLookup)
                            .padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

// --- Library Tab Content ---

@Composable
private fun CarbonNmrLibraryTabContent(
    inputShift: String,
    selectedCategory: String,
    searchResults: List<CarbonNmrPeak>,
    onInputChange: (String) -> Unit,
    onCategorySelect: (String) -> Unit,
    onPinToDigitizer: (ppm: Double, carbonType: CarbonType) -> Unit
) {
    val categories = listOf("All", "Aliphatic", "Heteroatom / Halogen", "Alkene & Alkyne", "Aromatic", "Carbonyl (C=O)", "Polymers")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        OutlinedTextField(
            value = inputShift,
            onValueChange = onInputChange,
            label = { Text("Chemical Shift (ppm)") },
            placeholder = { Text("e.g., 172.5") },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Search", tint = PrimaryPurple)
            },
            trailingIcon = {
                if (inputShift.isNotBlank()) {
                    IconButton(onClick = { onInputChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("13c_library_search_field"),
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.forEach { cat ->
                val isSelected = selectedCategory == cat
                FilterChip(
                    selected = isSelected,
                    onClick = { onCategorySelect(cat) },
                    label = { Text(cat, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryPurple,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.testTag("category_chip_${cat.lowercase(Locale.US).replace(" ", "_")}")
                )
            }
        }

        if (searchResults.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No matching ¹³C-NMR shifts found within ±5.0 ppm.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextDark.copy(alpha = 0.7f)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item {
                    Text(
                        text = if (inputShift.isBlank()) {
                            "¹³C-NMR Chemical Shift Library (${searchResults.size})"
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

                items(searchResults) { peak ->
                    CarbonNmrLibraryCard(
                        peak = peak,
                        onPinToDigitizer = {
                            val midPpm = (peak.minPpm + peak.maxPpm) / 2.0
                            val env = peak.carbonEnvironment
                            val guessedType = when {
                                env.contains("CH₃") || env.contains("CH3", ignoreCase = true) -> CarbonType.METHYL
                                env.contains("CH₂") || env.contains("CH2", ignoreCase = true) -> CarbonType.METHYLENE
                                env.contains("CH", ignoreCase = true) -> CarbonType.METHINE
                                env.contains("R₄–C") || env.contains("R4-C", ignoreCase = true) -> CarbonType.QUATERNARY
                                peak.category.contains("Carbonyl", ignoreCase = true) -> CarbonType.CARBONYL
                                peak.category.contains("Aromatic", ignoreCase = true) -> CarbonType.AROMATIC_OLEFINIC
                                peak.category.contains("Alkene", ignoreCase = true) -> CarbonType.AROMATIC_OLEFINIC
                                else -> CarbonType.UNASSIGNED
                            }
                            onPinToDigitizer(midPpm, guessedType)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun CarbonNmrLibraryCard(
    peak: CarbonNmrPeak,
    onPinToDigitizer: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_card_${peak.carbonEnvironment.replace(" ", "_")}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = peak.carbonEnvironment,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = peak.functionalGroup,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${String.format(Locale.US, "%.1f", peak.minPpm)}–${String.format(Locale.US, "%.1f", peak.maxPpm)} ppm",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TextDark,
                        maxLines = 1
                    )

                    Spacer(Modifier.height(4.dp))

                    FilledTonalButton(
                        onClick = onPinToDigitizer,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("pin_to_digitizer_button")
                    ) {
                        Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pin to Chart", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Category: ",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextDark
                )
                Text(
                    text = peak.category,
                    style = MaterialTheme.typography.bodyMedium,
                    color = PrimaryPurple,
                    fontWeight = FontWeight.Medium
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Interpretation Notes: ",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextDark
                )
                Text(
                    text = peak.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextDark,
                    fontWeight = FontWeight.Normal
                )
            }
        }
    }
}
