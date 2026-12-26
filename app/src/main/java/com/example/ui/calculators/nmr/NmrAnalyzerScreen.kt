package com.example.ui.calculators.nmr

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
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
import com.example.ui.calculators.nmr.digitizer.NMR_MAX_ZOOM
import com.example.ui.calculators.nmr.digitizer.NMR_MIN_ZOOM
import com.example.ui.calculators.nmr.digitizer.NmrCalibrationFineTuningBar
import com.example.ui.calculators.nmr.digitizer.NmrPeakFineTuningBar
import com.example.ui.calculators.nmr.digitizer.NmrSpectrumCanvas
import com.example.ui.calculators.nmr.digitizer.rememberNmrViewportState
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ShareAction
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NmrAnalyzerScreen(
    viewModel: NmrAnalyzerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Restore persisted workspace on launch and flush pending auto-save on pause/stop/dispose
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

    // State flows
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val spectrumBitmap by viewModel.spectrumBitmap.collectAsStateWithLifecycle()
    val calibration by viewModel.calibration.collectAsStateWithLifecycle()
    val digitizerState by viewModel.digitizerUiState.collectAsStateWithLifecycle()

    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val saveStatus by viewModel.saveStatus.collectAsStateWithLifecycle()

    val inputShift by viewModel.inputShift.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

    var isShowingEditor by rememberSaveable { mutableStateOf(false) }
    var canvasMode by rememberSaveable { mutableStateOf(NmrCanvasMode.PEAKS) }
    var isZoomPanLocked by rememberSaveable { mutableStateOf(false) }

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var profileToEdit by remember { mutableStateOf<ProtonNmrSpectrumProfile?>(null) }

    // Dialog state for editing calibration anchor PPM
    var editingAnchorType by remember { mutableStateOf<NmrCalibrationPinType?>(null) }
    var anchorInputText by remember { mutableStateOf("") }

    // Screen 1: Dedicated "¹H-NMR Spectra" landing list screen (exact match to TLC / 13C-NMR)
    if (!isShowingEditor) {
        ProtonNmrProfilesScreen(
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

    // Intercept system Back inside the editor to flush auto-save and return to "¹H-NMR Spectra"
    BackHandler {
        viewModel.flushSaveNow()
        isShowingEditor = false
    }

    // Photo picker launcher for importing custom NMR charts
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            try {
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, it))
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, it)
                }
                viewModel.importBitmap(bitmap.copy(Bitmap.Config.ARGB_8888, true))
                canvasMode = NmrCanvasMode.CALIBRATE
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "¹H-NMR Peak Analyzer",
            title = "Audio Guide — ¹H-NMR Peak Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind ¹H-NMR & Splitting",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = ProtonNmrScienceInfoSections
        )
    }

    // Active spectrum metadata edit dialog (create/manage lives on the landing list screen)

    if (profileToEdit != null) {
        val target = profileToEdit!!
        ProtonSpectrumMetadataDialog(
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

    // Anchor PPM Edit Dialog
    if (editingAnchorType != null) {
        val anchorType = editingAnchorType!!
        AlertDialog(
            onDismissRequest = { editingAnchorType = null },
            title = {
                val title = when (anchorType) {
                    NmrCalibrationPinType.START -> "Edit Left Anchor PPM (Downfield)"
                    NmrCalibrationPinType.END -> "Edit Right Anchor PPM (Upfield)"
                    NmrCalibrationPinType.MID -> "Edit Split Anchor PPM"
                }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            },
            text = {
                OutlinedTextField(
                    value = anchorInputText,
                    onValueChange = { anchorInputText = it },
                    label = { Text("Chemical Shift (ppm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = anchorInputText.toDoubleOrNull()
                        if (parsed != null && editingAnchorType != null) {
                            viewModel.setAnchorPpm(editingAnchorType!!, parsed)
                        }
                        editingAnchorType = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingAnchorType = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "¹H-NMR Analyzer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Digitizer & Chemical Shift Suite",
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
                        modifier = Modifier.testTag("proton_nmr_editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        ShareAction(text = viewModel.generateReport())
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("proton_nmr_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("proton_nmr_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind ¹H-NMR & Splitting"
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
                    .testTag("nmr_primary_tab_row")
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { viewModel.setSelectedTab(0) },
                    text = { Text("NMR Digitizer", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Default.Timeline, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("tab_nmr_digitizer")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { viewModel.setSelectedTab(1) },
                    text = { Text("Chemical Shift Library", fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("tab_nmr_library")
                )
            }

            when (selectedTab) {
                0 -> NmrDigitizerContent(
                    viewModel = viewModel,
                    calibration = calibration,
                    digitizerState = digitizerState,
                    spectrumBitmap = spectrumBitmap,
                    activeProfile = activeProfile,
                    saveStatus = saveStatus,
                    canvasMode = canvasMode,
                    onCanvasModeChange = { canvasMode = it },
                    isZoomPanLocked = isZoomPanLocked,
                    onToggleZoomPanLock = { isZoomPanLocked = !isZoomPanLocked },
                    onEditActiveProfile = {
                        activeProfile?.let { profileToEdit = it }
                    },
                    onOpenPhotoPicker = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onEditAnchor = { pinType ->
                        editingAnchorType = pinType
                        val currentPpm = when (pinType) {
                            NmrCalibrationPinType.START -> calibration.startAnchor.ppm
                            NmrCalibrationPinType.END -> calibration.endAnchor.ppm
                            NmrCalibrationPinType.MID -> calibration.midAnchor?.ppm ?: 6.0
                        }
                        anchorInputText = String.format(Locale.US, "%.2f", currentPpm)
                    }
                )

                1 -> NmrLibraryContent(
                    inputShift = inputShift,
                    selectedCategory = selectedCategory,
                    searchResults = searchResults,
                    onQueryChanged = { viewModel.updateInput(it) },
                    onCategorySelected = { viewModel.setCategory(it) },
                    onPinToDigitizer = { ppm ->
                        canvasMode = NmrCanvasMode.PEAKS
                        viewModel.pinToDigitizer(ppm)
                    }
                )
            }
        }
    }
}

// ==========================================
// 1. NMR DIGITIZER TAB CONTENT
// ==========================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NmrDigitizerContent(
    viewModel: NmrAnalyzerViewModel,
    calibration: NmrCalibrationAxis,
    digitizerState: NmrDigitizerUiState,
    spectrumBitmap: Bitmap?,
    activeProfile: ProtonNmrSpectrumProfile?,
    saveStatus: String,
    canvasMode: NmrCanvasMode,
    onCanvasModeChange: (NmrCanvasMode) -> Unit,
    isZoomPanLocked: Boolean,
    onToggleZoomPanLock: () -> Unit,
    onEditActiveProfile: () -> Unit,
    onOpenPhotoPicker: () -> Unit,
    onEditAnchor: (NmrCalibrationPinType) -> Unit
) {
    val selectedPeak = digitizerState.peaks.firstOrNull { it.id == digitizerState.selectedPeakId }
    val isSaving = saveStatus.startsWith("Saving")
    val viewportState = rememberNmrViewportState()

    LaunchedEffect(spectrumBitmap, activeProfile?.id) {
        viewportState.reset()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("nmr_digitizer_scroll_column"),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // --- 0. Compact Active Compound / Solvent Metadata Strip (auto-saved back to list) ---
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clickable(onClick = onEditActiveProfile)
                    .testTag("proton_nmr_active_compound_strip")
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
                            text = activeProfile?.title ?: "Sample Ethylbenzene",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeProfile?.let { "${it.solvent} · ${it.frequencyMHz} MHz" } ?: "CDCl₃ · 400 MHz",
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
                            modifier = Modifier.testTag("proton_nmr_edit_active_metadata_button")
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

        // --- 1. Spectrum Controls Card ---
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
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
                        text = if (canvasMode == NmrCanvasMode.CALIBRATE) {
                            "Drag the 2D orange crosshairs freely in X and Y onto your spectrum's ppm axis line. Pinch with 2 fingers to zoom up to 6×."
                        } else {
                            "Tap canvas to add a peak pin, or drag any peak pill/stem. Pinch with 2 fingers to zoom up to 6×."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Mode Toggle Chips (matching UV-Vis Band Gap & 13C-NMR precision separation)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NmrCanvasMode.entries.forEach { mode ->
                            val isSelected = canvasMode == mode
                            val chipAccent = if (mode == NmrCanvasMode.CALIBRATE) {
                                Color(0xFFE65100)
                            } else {
                                PrimaryPurple
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    onCanvasModeChange(mode)
                                    if (mode == NmrCanvasMode.CALIBRATE) {
                                        viewModel.clearPeakSelection()
                                    } else {
                                        viewModel.clearCalibrationPinSelection()
                                    }
                                },
                                label = {
                                    Text(
                                        text = if (mode == NmrCanvasMode.PEAKS && digitizerState.peaks.isNotEmpty()) {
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
                                    .testTag("nmr_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    // Non-clipping FlowRow for Import Chart, Sample Chart, and Linear/Split Anchor toggle
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenPhotoPicker,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("nmr_import_chart_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Import Chart",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        FilledTonalButton(
                            onClick = { viewModel.loadSampleSpectrum() },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("nmr_sample_chart_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Sample Chart",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        val isSplitActive = calibration.midAnchor != null
                        FilterChip(
                            selected = isSplitActive,
                            onClick = {
                                val addingSplit = !isSplitActive
                                viewModel.toggleSplitAnchor()
                                if (addingSplit) {
                                    onCanvasModeChange(NmrCanvasMode.CALIBRATE)
                                    viewModel.selectCalibrationPin(NmrCalibrationPinType.MID)
                                }
                            },
                            label = {
                                Text(
                                    text = if (isSplitActive) "Split Active" else "Linear",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF7B1FA2).copy(alpha = 0.14f),
                                selectedLabelColor = Color(0xFF6A1B9A),
                                selectedLeadingIconColor = Color(0xFF6A1B9A)
                            ),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("nmr_toggle_split_anchor")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Anchor Readouts & Customization
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFF9800).copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color(0xFFFF9800).copy(alpha = 0.5f)),
                            modifier = Modifier
                                .clickable { onEditAnchor(NmrCalibrationPinType.START) }
                                .testTag("nmr_anchor_left")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "Left: ${String.format(Locale.US, "%.1f", calibration.startAnchor.ppm)} ppm",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = Color(0xFFE65100)
                                )
                                Spacer(Modifier.width(3.dp))
                                Icon(Icons.Default.Edit, contentDescription = "Edit left anchor", modifier = Modifier.size(11.dp), tint = Color(0xFFE65100))
                            }
                        }

                        if (calibration.midAnchor != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF9C27B0).copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color(0xFF9C27B0).copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .clickable { onEditAnchor(NmrCalibrationPinType.MID) }
                                    .testTag("nmr_anchor_mid")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "Split: ${String.format(Locale.US, "%.1f", calibration.midAnchor.ppm)} ppm",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = Color(0xFF6A1B9A)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Icon(Icons.Default.Edit, contentDescription = "Edit split anchor", modifier = Modifier.size(11.dp), tint = Color(0xFF6A1B9A))
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFF9800).copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color(0xFFFF9800).copy(alpha = 0.5f)),
                            modifier = Modifier
                                .clickable { onEditAnchor(NmrCalibrationPinType.END) }
                                .testTag("nmr_anchor_right")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "Right: ${String.format(Locale.US, "%.1f", calibration.endAnchor.ppm)} ppm",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = Color(0xFFE65100)
                                )
                                Spacer(Modifier.width(3.dp))
                                Icon(Icons.Default.Edit, contentDescription = "Edit right anchor", modifier = Modifier.size(11.dp), tint = Color(0xFFE65100))
                            }
                        }
                    }

                    // Tolerance Window Slider
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Library Search Window",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "±${String.format(Locale.US, "%.2f", digitizerState.tolerancePpm)} ppm",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = PrimaryPurple
                            )
                        }
                        Slider(
                            value = digitizerState.tolerancePpm.toFloat(),
                            onValueChange = { viewModel.setTolerancePpm(it.toDouble()) },
                            valueRange = 0.05f..0.50f,
                            steps = 9,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(24.dp)
                                .testTag("nmr_tolerance_slider")
                        )
                    }
                }
            }
        }

        // --- 2. Interactive Spectrum Canvas with compact Zoom Toolbar Strip ABOVE the frame ---
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("nmr_canvas_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val anchorCount = if (calibration.midAnchor != null) 3 else 2
                    val modeBadgeText = if (canvasMode == NmrCanvasMode.CALIBRATE) {
                        "Calibrate · $anchorCount anchors"
                    } else {
                        "Peaks · ${digitizerState.peaks.size} pinned"
                    }
                    val modeBadgeColor = if (canvasMode == NmrCanvasMode.CALIBRATE) {
                        Color(0xFFE65100)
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
                                .testTag("nmr_canvas_mode_badge")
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
                                enabled = viewportState.zoomScale > NMR_MIN_ZOOM + 0.02f,
                                modifier = Modifier.testTag("nmr_zoom_out_button")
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
                                    .testTag("nmr_reset_zoom_button")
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
                                enabled = viewportState.zoomScale < NMR_MAX_ZOOM - 0.02f,
                                modifier = Modifier.testTag("nmr_zoom_in_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Zoom In",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onToggleZoomPanLock,
                                modifier = Modifier.testTag("nmr_zoom_lock_button")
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
                        NmrSpectrumCanvas(
                            calibration = calibration,
                            peaks = digitizerState.peaks,
                            mode = canvasMode,
                            isZoomPanLocked = isZoomPanLocked,
                            viewportState = viewportState,
                            onCalibrationChanged = { viewModel.updateCalibration(it) },
                            onPeakAdded = { pt -> viewModel.addPeak(pt.x, pt.y) },
                            onPeakMoved = { id, normX -> viewModel.movePeak(id, normX) },
                            onPeakSelected = { id ->
                                if (id != null) {
                                    viewModel.selectPeak(id)
                                } else {
                                    viewModel.clearPeakSelection()
                                }
                            },
                            onPeakDeleted = { id -> viewModel.deletePeak(id) },
                            bitmap = spectrumBitmap,
                            selectedPeakId = digitizerState.selectedPeakId,
                            selectedCalibrationPin = digitizerState.selectedCalibrationPin,
                            onCalibrationPinSelected = { pinType ->
                                if (pinType != null) {
                                    viewModel.selectCalibrationPin(pinType)
                                } else {
                                    viewModel.clearCalibrationPinSelection()
                                }
                            },
                            onEditCalibrationPin = { pinType -> onEditAnchor(pinType) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // --- 2B. Docked Peak & Calibration Fine-Tuning Bars ---
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NmrPeakFineTuningBar(
                    selectedPeak = selectedPeak,
                    onNudge = { delta -> viewModel.nudgePeakPpm(delta) },
                    onMultiplicitySelected = { mult ->
                        if (selectedPeak != null) {
                            viewModel.setPeakMultiplicity(selectedPeak.id, mult)
                        }
                    },
                    onSearchInLibrary = {
                        if (selectedPeak != null) {
                            viewModel.searchInLibraryForPeak(selectedPeak.ppm)
                        }
                    },
                    onDelete = {
                        if (selectedPeak != null) {
                            viewModel.deletePeak(selectedPeak.id)
                        }
                    },
                    onClose = { viewModel.clearPeakSelection() },
                    modifier = Modifier.fillMaxWidth()
                )

                NmrCalibrationFineTuningBar(
                    selectedPin = digitizerState.selectedCalibrationPin,
                    calibration = calibration,
                    onNudge = { delta ->
                        digitizerState.selectedCalibrationPin?.let {
                            viewModel.nudgeCalibrationPin(it, delta)
                        }
                    },
                    onDeleteSplitPin = { viewModel.toggleSplitAnchor() },
                    onEditPpm = {
                        digitizerState.selectedCalibrationPin?.let { onEditAnchor(it) }
                    },
                    onClose = { viewModel.clearCalibrationPinSelection() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // --- 3. Quick Action Buttons: Analyze Spectrum & Clear All ---
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Button(
                    onClick = { viewModel.analyzeSpectrum() },
                    enabled = digitizerState.peaks.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nmr_analyze_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Analyze Spectrum (${digitizerState.peaks.size} Peaks)",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (digitizerState.peaks.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = { viewModel.clearAllPeaks() },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("nmr_clear_all_peaks_button")
                    ) {
                        Text("Clear All")
                    }
                }
            }
        }

        // --- 4. Spectrum Analysis Results Section ---
        if (digitizerState.peakMatches.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Identified ¹H-NMR Shifts (${digitizerState.peakMatches.size} Peaks)",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = PrimaryPurple
                    )
                }
            }

            items(digitizerState.peakMatches) { match ->
                val peak = match.peak
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clickable {
                            onCanvasModeChange(NmrCanvasMode.PEAKS)
                            viewModel.selectPeak(peak.id)
                        }
                        .testTag("nmr_match_card_${match.peak.id}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "δ ${String.format(Locale.US, "%.2f", peak.ppm)} ppm",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = PrimaryPurple
                                )
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = PrimaryPurple.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = "${peak.multiplicity.code} (${peak.multiplicity.label})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryPurple,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.searchInLibraryForPeak(peak.ppm) }
                                ) {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = "Search in Library",
                                        tint = PrimaryPurple,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deletePeak(peak.id) }
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete Peak",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        if (match.matchedShifts.isEmpty()) {
                            Text(
                                text = "No reference matches found within ±${String.format(Locale.US, "%.2f", digitizerState.tolerancePpm)} ppm. Try widening the search window.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                match.matchedShifts.forEach { ref ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Text(
                                                    text = ref.protonEnvironment,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = PrimaryPurple,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 8.dp)
                                                )
                                                Text(
                                                    text = "${String.format(Locale.US, "%.2f", ref.minPpm)}–${String.format(Locale.US, "%.2f", ref.maxPpm)} ppm",
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    color = TextDark,
                                                    maxLines = 1
                                                )
                                            }
                                            Text(
                                                text = "Group: ${ref.functionalGroup}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = TextDark
                                            )
                                            Text(
                                                text = "Notes: ${ref.notes}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextDark.copy(alpha = 0.85f),
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 2. CHEMICAL SHIFT LIBRARY TAB CONTENT
// ==========================================

@Composable
private fun NmrLibraryContent(
    inputShift: String,
    selectedCategory: String,
    searchResults: List<NmrReferenceShift>,
    onQueryChanged: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onPinToDigitizer: (Double) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        OutlinedTextField(
            value = inputShift,
            onValueChange = onQueryChanged,
            label = { Text("Search Shift (ppm) or Functional Group") },
            placeholder = { Text("e.g., 7.26, CH3, D2O, Amide") },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Search", tint = PrimaryPurple)
            },
            trailingIcon = {
                if (inputShift.isNotEmpty()) {
                    IconButton(onClick = { onQueryChanged("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("nmr_library_search_input"),
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        val categories = listOf(
            "All",
            "Alkyl",
            "Allylic & Carbonyl",
            "Aromatic & Vinylic",
            "Heteroatoms & Halides",
            "Exchangeable (OH/NH)",
            "Polymers"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { onCategorySelected(cat) },
                    label = { Text(cat, fontSize = 12.sp) },
                    modifier = Modifier.testTag("nmr_category_chip_${cat.replace(" ", "_")}")
                )
            }
        }

        if (searchResults.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 32.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Text(
                    text = "No matching ¹H-NMR shifts found within ±0.20 ppm.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextDark.copy(alpha = 0.7f)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("nmr_library_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item {
                    Text(
                        text = if (inputShift.isBlank() && selectedCategory == "All") {
                            "Common ¹H-NMR Shifts (${searchResults.size})"
                        } else {
                            "Matching Results (${searchResults.size})"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = PrimaryPurple,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                items(searchResults) { peak ->
                    NmrReferenceCard(
                        peak = peak,
                        onPin = {
                            val midPpm = (peak.minPpm + peak.maxPpm) / 2.0
                            onPinToDigitizer(midPpm)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun NmrReferenceCard(
    peak: NmrReferenceShift,
    onPin: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nmr_ref_card_${peak.protonEnvironment}"),
        shape = RoundedCornerShape(12.dp),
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
                Text(
                    text = peak.protonEnvironment,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPurple,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Text(
                    text = "${String.format(Locale.US, "%.2f", peak.minPpm)}–${String.format(Locale.US, "%.2f", peak.maxPpm)} ppm",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = TextDark,
                    maxLines = 1
                )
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

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Notes: ",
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onPin,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("pin_to_canvas_${peak.protonEnvironment}")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrimaryPurple)
                    Spacer(Modifier.width(4.dp))
                    Text("Pin to Digitizer", style = MaterialTheme.typography.labelSmall, color = PrimaryPurple)
                }
            }
        }
    }
}
