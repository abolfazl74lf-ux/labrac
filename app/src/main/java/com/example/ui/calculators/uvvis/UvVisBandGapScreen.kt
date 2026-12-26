package com.example.ui.calculators.uvvis

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderDelete
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import java.util.Locale

private val AxisOrangeAccent = Color(0xFFE65100)
private val PeakTealAccent = Color(0xFF00695C)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UvVisBandGapScreen(
    viewModel: UvVisBandGapViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var isShowingEditor by rememberSaveable { mutableStateOf(false) }
    var editingBound by remember { mutableStateOf<AxisBoundField?>(null) }
    var showCloseProjectDialog by remember { mutableStateOf(false) }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<UvVisSpectrumProfile?>(null) }

    LaunchedEffect(context) {
        viewModel.initializeWorkspace(context)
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

    // Screen 1: Dedicated "UV-Vis Spectra" landing list screen (matches TLC / FT-IR / Raman / NMR)
    if (!isShowingEditor) {
        UvVisProfilesScreen(
            profiles = state.savedProfiles,
            onBack = {
                viewModel.flushPendingSave()
                onBack()
            },
            onSelectProfile = { profile ->
                viewModel.switchToSpectrum(profile.id)
                isShowingEditor = true
            },
            onCreateProfile = { title, qty, medium, notes ->
                viewModel.createNewSpectrum(title, qty, medium, notes)
                isShowingEditor = true
            },
            onUpdateProfileMetadata = { id, title, qty, medium, notes ->
                viewModel.updateSpectrumMetadata(id, title, qty, medium, notes)
            },
            onDeleteProfile = { id ->
                viewModel.deleteSpectrum(id)
            }
        )
        return
    }

    // Intercept system Back inside the editor to flush pending auto-save and return to "UV-Vis Spectra"
    BackHandler {
        viewModel.flushPendingSave()
        isShowingEditor = false
    }

    val taucPoints = remember(
        state.controlNodes,
        state.calibration,
        state.yAxisQuantity,
        state.transitionType
    ) {
        viewModel.getTaucCurve(targetPointCount = 180)
    }

    val taucFit = remember(
        taucPoints,
        state.fitWindowLowEv,
        state.fitWindowHighEv
    ) {
        viewModel.getCurrentTaucFit(taucPoints)
    }

    val launchShareSheet: () -> Unit = {
        val report = viewModel.buildShareReport(includeCsv = true)
        if (report == null) {
            Toast.makeText(
                context,
                "Trace a UV-Vis curve or pin a peak first to share a report.",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "UV-Vis Analyzer Report")
                putExtra(Intent.EXTRA_TEXT, report)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Share UV-Vis Analyzer Report"))
        }
    }

    // Zero-permission Android Photo Picker for importing UV-Vis spectrum screenshots/photos
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                        decoder.isMutableRequired = true
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                decoded.copy(Bitmap.Config.ARGB_8888, true)
            }.onSuccess { mutableBitmap ->
                viewModel.setImportedBitmap(mutableBitmap)
            }.onFailure {
                Toast.makeText(context, "Could not load selected image.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "UV-Vis Analyzer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Digitizer, Peaks & Tauc Band Gap",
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
                        modifier = Modifier.testTag("uvvis_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to UV-Vis Spectra")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = launchShareSheet,
                            modifier = Modifier.testTag("uvvis_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share UV-Vis Report"
                            )
                        }
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("uvvis_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide — UV-Vis Analyzer"
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("uvvis_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind UV-Vis Spectroscopy"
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
                selectedTabIndex = state.activeTab.ordinal,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = PrimaryPurple,
                modifier = Modifier.fillMaxWidth()
            ) {
                UvVisTab.entries.forEach { tab ->
                    val label = when (tab) {
                        UvVisTab.DIGITIZER -> "Digitizer"
                        UvVisTab.TAUC_PLOT -> "Tauc & Eg"
                        UvVisTab.LIBRARY -> "Library"
                    }
                    val icon = when (tab) {
                        UvVisTab.DIGITIZER -> Icons.Default.Timeline
                        UvVisTab.TAUC_PLOT -> Icons.Default.AutoGraph
                        UvVisTab.LIBRARY -> Icons.Default.MenuBook
                    }
                    val tag = when (tab) {
                        UvVisTab.DIGITIZER -> "uvvis_tab_digitizer"
                        UvVisTab.TAUC_PLOT -> "uvvis_tab_tauc"
                        UvVisTab.LIBRARY -> "uvvis_tab_library"
                    }
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (state.activeTab == tab) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        icon = { Icon(icon, contentDescription = null) },
                        selectedContentColor = PrimaryPurple,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag(tag)
                    )
                }
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                when (state.activeTab) {
                    UvVisTab.DIGITIZER -> UvVisDigitizerTab(
                        state = state,
                        onEditActiveProfile = {
                            state.activeProfile?.let { editingProfile = it }
                        },
                        onSelectMode = { viewModel.selectMode(it) },
                        onLoadSample = { viewModel.loadSampleSpectrum() },
                        onImportImage = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onResetImage = { viewModel.resetImage() },
                        onClearCurve = { viewModel.clearCurve() },
                        onClearPeaks = { viewModel.clearPeaks() },
                        onCloseProjectClick = { showCloseProjectDialog = true },
                        onAutoFindPeaks = {
                            val found = viewModel.autoFindPeaks()
                            if (found == 0 && !state.canComputeBandGap) {
                                Toast.makeText(
                                    context,
                                    "Trace a UV-Vis curve first to detect λmax peaks.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onSelectYAxisQuantity = { viewModel.selectYAxisQuantity(it) },
                        onEditBound = { editingBound = it },
                        onToggleZoomPanLock = { viewModel.toggleZoomPanLock() },
                        onSelectCorner = { viewModel.selectCorner(it) },
                        onMovePin = { corner, norm -> viewModel.moveCalibrationPin(corner, norm) },
                        onStartTrace = { viewModel.startFreehandTrace(it) },
                        onAppendTrace = { viewModel.appendFreehandTrace(it) },
                        onFinishTrace = { viewModel.finishFreehandTrace() },
                        onCancelTrace = { viewModel.cancelFreehandTrace() },
                        onSelectNode = { viewModel.selectNode(it) },
                        onMoveNode = { id, norm -> viewModel.moveControlNode(id, norm) },
                        onInsertNodeOnCurve = { viewModel.insertNodeOnCurve(it) },
                        onNudgeNode = { dx, dy -> viewModel.nudgeSelectedNode(dx, dy) },
                        onDeleteSelectedNode = { viewModel.deleteSelectedNode() },
                        onPinPeakAtNormalized = { viewModel.addPeakAtNormalized(it) },
                        onSelectPeak = { viewModel.selectPeak(it) },
                        onNudgePeak = { delta -> viewModel.nudgeSelectedPeak(delta) },
                        onDeletePeak = { viewModel.deletePeak(it) },
                        onDeleteSelectedPeak = { viewModel.deleteSelectedPeak() },
                        onSetTolerance = { viewModel.setPeakTolerance(it) },
                        onComputeBandGap = { viewModel.selectTab(UvVisTab.TAUC_PLOT) },
                        modifier = Modifier.widthIn(max = 680.dp)
                    )
                    UvVisTab.TAUC_PLOT -> UvVisTaucPlotTab(
                        state = state,
                        taucPoints = taucPoints,
                        fit = taucFit,
                        onSelectTransitionType = { viewModel.selectTransitionType(it) },
                        onAutoFit = { viewModel.runAutoFitLinearEdge() },
                        onFitWindowChange = { lo, hi -> viewModel.updateFitWindow(lo, hi) },
                        onZoomToEdgeChange = { viewModel.setZoomToEdgeEnabled(it) },
                        onShareReport = launchShareSheet,
                        onGoToDigitizer = { viewModel.selectTab(UvVisTab.DIGITIZER) },
                        modifier = Modifier.widthIn(max = 680.dp)
                    )
                    UvVisTab.LIBRARY -> UvVisLibraryTab(
                        onPinToCanvas = { wl, note ->
                            viewModel.pinLibraryPeakToCanvas(wl, note)
                            Toast.makeText(
                                context,
                                String.format(Locale.US, "Pinned %s (%.0f nm)", note, wl),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "UV-Vis Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple,
            title = "Audio Guide — UV-Vis Analyzer",
            subtitle = "Voice walkthrough covering calibration, peaks, Kubelka–Munk & Tauc plots"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind UV-Vis Spectroscopy",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = UvVisScienceInfoSections
        )
    }

    editingProfile?.let { profile ->
        val qty = runCatching { YAxisQuantity.valueOf(profile.yAxisQuantity) }
            .getOrDefault(YAxisQuantity.ABSORBANCE)
        UvVisSpectrumMetadataDialog(
            isCreatingNew = false,
            initialTitle = profile.title,
            initialQuantity = qty,
            initialMedium = profile.mediumOrSolvent,
            initialNotes = profile.notes,
            onConfirm = { title, newQty, medium, notes ->
                viewModel.updateSpectrumMetadata(profile.id, title, newQty, medium, notes)
                editingProfile = null
            },
            onDismiss = { editingProfile = null }
        )
    }

    editingBound?.let { field ->
        val currentVal = when (field) {
            AxisBoundField.LAMBDA_MIN -> UvVisBandGapViewModel.formatBound(state.calibration.lambdaMinNm)
            AxisBoundField.LAMBDA_MAX -> UvVisBandGapViewModel.formatBound(state.calibration.lambdaMaxNm)
            AxisBoundField.Y_MIN -> UvVisBandGapViewModel.formatYBound(state.calibration.yMin)
            AxisBoundField.Y_MAX -> UvVisBandGapViewModel.formatYBound(state.calibration.yMaxVal)
        }
        AxisBoundEditDialog(
            field = field,
            initialValue = currentVal,
            onDismiss = { editingBound = null },
            onConfirm = { raw ->
                val error = viewModel.updateAxisBound(field, raw)
                if (error == null) editingBound = null
                error
            }
        )
    }

    if (showCloseProjectDialog) {
        AlertDialog(
            onDismissRequest = { showCloseProjectDialog = false },
            title = {
                Text(
                    text = "Close Project?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "This clears the loaded image, axis calibration, traced curve, peaks, and Tauc fit in the legacy slot so you can start fresh.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCloseProjectDialog = false
                        viewModel.closeProject()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("uvvis_close_project_confirm_button")
                ) {
                    Text("Close Project")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCloseProjectDialog = false },
                    modifier = Modifier.testTag("uvvis_close_project_cancel_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun UvVisDigitizerTab(
    state: UvVisUiState,
    onEditActiveProfile: () -> Unit,
    onSelectMode: (UvVisMode) -> Unit,
    onLoadSample: () -> Unit,
    onImportImage: () -> Unit,
    onResetImage: () -> Unit,
    onClearCurve: () -> Unit,
    onClearPeaks: () -> Unit,
    onCloseProjectClick: () -> Unit,
    onAutoFindPeaks: () -> Unit,
    onSelectYAxisQuantity: (YAxisQuantity) -> Unit,
    onEditBound: (AxisBoundField) -> Unit,
    onToggleZoomPanLock: () -> Unit,
    onSelectCorner: (CalibrationCorner?) -> Unit,
    onMovePin: (CalibrationCorner, UvVisNormalizedPoint) -> Unit,
    onStartTrace: (UvVisNormalizedPoint) -> Unit,
    onAppendTrace: (UvVisNormalizedPoint) -> Unit,
    onFinishTrace: () -> Unit,
    onCancelTrace: () -> Unit,
    onSelectNode: (String?) -> Unit,
    onMoveNode: (String, UvVisNormalizedPoint) -> Unit,
    onInsertNodeOnCurve: (UvVisNormalizedPoint) -> Boolean,
    onNudgeNode: (Int, Int) -> Unit,
    onDeleteSelectedNode: () -> Unit,
    onPinPeakAtNormalized: (UvVisNormalizedPoint) -> Unit,
    onSelectPeak: (String?) -> Unit,
    onNudgePeak: (Double) -> Unit,
    onDeletePeak: (String) -> Unit,
    onDeleteSelectedPeak: () -> Unit,
    onSetTolerance: (Double) -> Unit,
    onComputeBandGap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cal = state.calibration
    val viewportState = rememberUvVisViewportState()
    var actionsMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(state.spectrumBitmap, state.resetViewportNonce) {
        viewportState.reset()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Clean Top Control Card (saved spectra now live on the dedicated "UV-Vis Spectra" list screen)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("uvvis_control_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Row 1: Sample, Import & neat Actions ▾ menu
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = onLoadSample,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("uvvis_sample_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Science,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Sample",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = onImportImage,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("uvvis_import_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Import",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1
                            )
                        }

                        Box {
                            OutlinedButton(
                                onClick = { actionsMenuExpanded = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("uvvis_actions_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Actions",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = actionsMenuExpanded,
                                onDismissRequest = { actionsMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Edit Sample Info") },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    enabled = state.activeProfile != null,
                                    onClick = {
                                        actionsMenuExpanded = false
                                        onEditActiveProfile()
                                    },
                                    modifier = Modifier.testTag("uvvis_menu_edit_sample_info")
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Find Peaks (Auto)") },
                                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                                    enabled = state.canComputeBandGap,
                                    onClick = {
                                        actionsMenuExpanded = false
                                        onAutoFindPeaks()
                                    },
                                    modifier = Modifier.testTag("uvvis_menu_find_peaks")
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear Peaks") },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                    enabled = state.peaks.isNotEmpty(),
                                    onClick = {
                                        actionsMenuExpanded = false
                                        onClearPeaks()
                                    },
                                    modifier = Modifier.testTag("uvvis_menu_clear_peaks")
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear Curve") },
                                    leadingIcon = { Icon(Icons.Default.Clear, contentDescription = null) },
                                    enabled = state.controlNodes.isNotEmpty(),
                                    onClick = {
                                        actionsMenuExpanded = false
                                        onClearCurve()
                                    },
                                    modifier = Modifier.testTag("uvvis_clear_curve_button")
                                )
                                DropdownMenuItem(
                                    text = { Text("Reset Image") },
                                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                    enabled = state.spectrumBitmap != null,
                                    onClick = {
                                        actionsMenuExpanded = false
                                        onResetImage()
                                    },
                                    modifier = Modifier.testTag("uvvis_reset_image_button")
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Close Project",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.FolderDelete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    enabled = state.spectrumBitmap != null || state.controlNodes.isNotEmpty() || state.peaks.isNotEmpty(),
                                    onClick = {
                                        actionsMenuExpanded = false
                                        onCloseProjectClick()
                                    },
                                    modifier = Modifier.testTag("uvvis_close_project_button")
                                )
                            }
                        }
                    }

                    // Row 2: Full-width compact segmented row for Abs | %T | %R (zero clipping)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        YAxisQuantity.entries.forEachIndexed { index, qty ->
                            val label = when (qty) {
                                YAxisQuantity.ABSORBANCE -> "Abs (A)"
                                YAxisQuantity.TRANSMITTANCE -> "%T"
                                YAxisQuantity.REFLECTANCE -> "%R (KM)"
                            }
                            SegmentedButton(
                                selected = state.yAxisQuantity == qty,
                                onClick = { onSelectYAxisQuantity(qty) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = YAxisQuantity.entries.size
                                ),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = AxisOrangeAccent.copy(alpha = 0.14f),
                                    activeContentColor = AxisOrangeAccent
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("uvvis_yqty_${qty.name.lowercase()}")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Row 3: 4 Canvas Mode Chips (Calibrate | Trace | Adjust | Peaks)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UvVisMode.entries.forEach { mode ->
                            val selected = state.activeMode == mode
                            val chipAccent = if (mode == UvVisMode.PEAKS) PeakTealAccent else PrimaryPurple
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectMode(mode) },
                                label = {
                                    Text(
                                        text = if (mode == UvVisMode.PEAKS && state.peaks.isNotEmpty()) {
                                            "Peaks (${state.peaks.size})"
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
                                    selectedContainerColor = chipAccent.copy(alpha = 0.15f),
                                    selectedLabelColor = chipAccent
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("uvvis_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Row 4: Compact 2×2 editable axis-bound chips (tabular proportional numerals)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AxisBoundChip(
                                label = "λ Min: ${UvVisBandGapViewModel.formatBound(cal.lambdaMinNm)} nm",
                                contentDesc = "Edit Lambda Min",
                                onClick = { onEditBound(AxisBoundField.LAMBDA_MIN) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("uvvis_bound_lambda_min")
                            )
                            AxisBoundChip(
                                label = "λ Max: ${UvVisBandGapViewModel.formatBound(cal.lambdaMaxNm)} nm",
                                contentDesc = "Edit Lambda Max",
                                onClick = { onEditBound(AxisBoundField.LAMBDA_MAX) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("uvvis_bound_lambda_max")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AxisBoundChip(
                                label = "Y Min: ${UvVisBandGapViewModel.formatYBound(cal.yMin)}",
                                contentDesc = "Edit Y Min",
                                onClick = { onEditBound(AxisBoundField.Y_MIN) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("uvvis_bound_y_min")
                            )
                            AxisBoundChip(
                                label = "Y Max: ${UvVisBandGapViewModel.formatYBound(cal.yMaxVal)}",
                                contentDesc = "Edit Y Max",
                                onClick = { onEditBound(AxisBoundField.Y_MAX) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("uvvis_bound_y_max")
                            )
                        }
                    }
                }
            }
        }

        // 2. Interactive Digitizer Canvas Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("uvvis_canvas_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val modeBadgeText = when {
                        state.activeMode == UvVisMode.ADJUST && state.controlNodes.isNotEmpty() ->
                            "Adjust · ${state.controlNodes.size} nodes"
                        state.activeMode == UvVisMode.PEAKS ->
                            "Peaks · ${state.peaks.size} pinned"
                        else -> "${state.activeMode.label} · ${state.yAxisQuantity.shortSymbol}"
                    }
                    val modeBadgeColor = when (state.activeMode) {
                        UvVisMode.CALIBRATE -> AxisOrangeAccent
                        UvVisMode.PEAKS -> PeakTealAccent
                        else -> Color(0xFF00838F)
                    }
                    val zoomPctLabel = if (viewportState.zoomScale <= 1.02f) {
                        "100%"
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
                                .testTag("uvvis_canvas_mode_badge")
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
                                enabled = viewportState.zoomScale > UVVIS_MIN_ZOOM + 0.02f,
                                modifier = Modifier.testTag("uvvis_zoom_out_button")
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
                                    .testTag("uvvis_reset_zoom_button")
                            ) {
                                Text(
                                    text = zoomPctLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = if (viewportState.zoomScale > 1.02f) PrimaryPurple else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            IconButton(
                                onClick = { viewportState.stepZoom(1.35f) },
                                enabled = viewportState.zoomScale < UVVIS_MAX_ZOOM - 0.02f,
                                modifier = Modifier.testTag("uvvis_zoom_in_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Zoom In",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onToggleZoomPanLock,
                                modifier = Modifier.testTag("uvvis_zoom_lock_button")
                            ) {
                                Icon(
                                    imageVector = if (state.isZoomPanLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = if (state.isZoomPanLocked) "Unlock Pan" else "Lock Pan",
                                    tint = if (state.isZoomPanLocked) AxisOrangeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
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
                        UvVisDigitizerCanvas(
                            bitmap = state.spectrumBitmap,
                            calibration = state.calibration,
                            mode = state.activeMode,
                            yAxisQuantity = state.yAxisQuantity,
                            selectedCorner = state.selectedCorner,
                            controlNodes = state.controlNodes,
                            activeTraceStroke = state.activeTraceStroke,
                            selectedNodeId = state.selectedNodeId,
                            isZoomPanLocked = state.isZoomPanLocked,
                            viewportState = viewportState,
                            onSelectCorner = onSelectCorner,
                            onMovePin = onMovePin,
                            onStartTrace = onStartTrace,
                            onAppendTrace = onAppendTrace,
                            onFinishTrace = onFinishTrace,
                            onCancelTrace = onCancelTrace,
                            onSelectNode = onSelectNode,
                            onMoveNode = onMoveNode,
                            onInsertNodeOnCurve = onInsertNodeOnCurve,
                            peaks = state.peaks,
                            selectedPeakId = state.selectedPeakId,
                            onPinPeakAtNormalized = onPinPeakAtNormalized,
                            onSelectPeak = onSelectPeak
                        )

                        if (state.spectrumBitmap == null) {
                            Card(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 24.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                                ),
                                border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.25f)),
                                shape = RoundedCornerShape(14.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Interactive UV-Vis Digitizer",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryPurple
                                    )
                                    Text(
                                        text = "Tap 'Sample' to load a TiO₂ reference spectrum or 'Import' to pick a plot image.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2b. Micro-Nudge Bar for selected curve node (Adjust mode — spacious 2-row layout, zero clipping)
        item {
            val selectedNode = state.selectedNode
            val calibratedSelected = selectedNode?.let {
                state.calibration.normalizedToData(it.point.u, it.point.v)
            }
            AnimatedVisibility(
                visible = state.activeMode == UvVisMode.ADJUST && selectedNode != null && calibratedSelected != null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                if (calibratedSelected != null) {
                    UvVisNodeNudgeBar(
                        dataPoint = calibratedSelected,
                        quantity = state.yAxisQuantity,
                        canDelete = state.controlNodes.size > 3,
                        onNudge = onNudgeNode,
                        onDelete = onDeleteSelectedNode
                    )
                }
            }
        }

        // 2c. Peak Mode quick controls & micro-nudge bar
        if (state.activeMode == UvVisMode.PEAKS) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onAutoFindPeaks,
                        enabled = state.canComputeBandGap,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("uvvis_find_peaks_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Find Peaks", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onClearPeaks,
                        enabled = state.peaks.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("uvvis_clear_peaks_button")
                    ) {
                        Text("Clear Peaks", maxLines = 1)
                    }
                }
            }

            val selectedPeak = state.selectedPeak
            if (selectedPeak != null) {
                item {
                    UvVisPeakNudgeBar(
                        peak = selectedPeak,
                        quantity = state.yAxisQuantity,
                        onNudgeNm = onNudgePeak,
                        onDelete = onDeleteSelectedPeak
                    )
                }
            }
        }

        // 2d. Live Identified UV-Vis Bands card whenever peaks are pinned
        if (state.peaks.isNotEmpty()) {
            item {
                UvVisIdentifiedBandsCard(
                    peaks = state.peaks,
                    selectedPeakId = state.selectedPeakId,
                    quantity = state.yAxisQuantity,
                    toleranceNm = state.peakToleranceNm,
                    onSelectPeak = { id ->
                        onSelectMode(UvVisMode.PEAKS)
                        onSelectPeak(id)
                    },
                    onDeletePeak = onDeletePeak,
                    onChangeTolerance = onSetTolerance
                )
            }
        }

        // 2e. Primary CTA to open Tab 2 (Tauc Plot & Eg) once >= 4 nodes exist
        if (state.canComputeBandGap) {
            item {
                Button(
                    onClick = onComputeBandGap,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("uvvis_compute_band_gap_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoGraph,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Compute Band Gap →",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 3. Compact Calibration Status Card
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, AxisOrangeAccent.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Straighten,
                            contentDescription = null,
                            tint = AxisOrangeAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "2D Axis Calibration Status",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = AxisOrangeAccent
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CalibrationBadge(
                            label = "X-Axis",
                            value = "${UvVisBandGapViewModel.formatBound(cal.lambdaMinNm)}–${UvVisBandGapViewModel.formatBound(cal.lambdaMaxNm)} nm",
                            modifier = Modifier.weight(1f)
                        )
                        CalibrationBadge(
                            label = state.yAxisQuantity.shortSymbol,
                            value = "${UvVisBandGapViewModel.formatYBound(cal.yMin)}–${UvVisBandGapViewModel.formatYBound(cal.yMaxVal)}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = state.statusHint
                            ?: "Drag the Origin, X-Max, and Y-Max orange crosshair pins directly onto the plot axes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

/**
 * Unclipped 2-row micro-nudge bar for Adjust-mode curve nodes.
 */
@Composable
private fun UvVisNodeNudgeBar(
    dataPoint: UvVisDataPoint,
    quantity: YAxisQuantity,
    canDelete: Boolean,
    onNudge: (stepXSign: Int, stepYSign: Int) -> Unit,
    onDelete: () -> Unit
) {
    val lambdaStr = String.format(Locale.US, "%.1f nm", dataPoint.wavelengthNm)
    val yStr = when (quantity) {
        YAxisQuantity.TRANSMITTANCE -> String.format(Locale.US, "%.1f %%T", dataPoint.yValue)
        YAxisQuantity.REFLECTANCE -> String.format(Locale.US, "%.1f %%R", dataPoint.yValue)
        YAxisQuantity.ABSORBANCE -> String.format(Locale.US, "A = %.2f", dataPoint.yValue)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("uvvis_node_nudge_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("uvvis_selected_node_readout")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFD81B60),
                        modifier = Modifier.size(10.dp)
                    ) {}
                    Text(
                        text = lambdaStr,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Text(
                        text = yStr,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = onDelete,
                    enabled = canDelete,
                    modifier = Modifier.testTag("uvvis_delete_node_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete Node",
                        tint = if (canDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = { onNudge(-1, 0) },
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 3.dp)
                        .testTag("uvvis_nudge_left")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Nudge Left", modifier = Modifier.size(18.dp))
                }
                FilledTonalButton(
                    onClick = { onNudge(1, 0) },
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 3.dp)
                        .testTag("uvvis_nudge_right")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Nudge Right", modifier = Modifier.size(18.dp))
                }
                FilledTonalButton(
                    onClick = { onNudge(0, 1) },
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 3.dp)
                        .testTag("uvvis_nudge_up")
                ) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = "Nudge Up", modifier = Modifier.size(18.dp))
                }
                FilledTonalButton(
                    onClick = { onNudge(0, -1) },
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 3.dp)
                        .testTag("uvvis_nudge_down")
                ) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = "Nudge Down", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Peak micro-nudge bar (-5 / -1 / +1 / +5 nm + Delete) for fine-tuning pinned λmax markers.
 */
@Composable
private fun UvVisPeakNudgeBar(
    peak: UvVisPeak,
    quantity: YAxisQuantity,
    onNudgeNm: (Double) -> Unit,
    onDelete: () -> Unit
) {
    val yStr = when (quantity) {
        YAxisQuantity.TRANSMITTANCE -> String.format(Locale.US, "%.1f %%T", peak.yValue)
        YAxisQuantity.REFLECTANCE -> String.format(Locale.US, "%.1f %%R", peak.yValue)
        YAxisQuantity.ABSORBANCE -> String.format(Locale.US, "A = %.2f", peak.yValue)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = PeakTealAccent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, PeakTealAccent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("uvvis_peak_nudge_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(PeakTealAccent)
                    )
                    Text(
                        text = String.format(Locale.US, "λmax %.1f nm • %s • %.2f eV", peak.wavelengthNm, yStr, peak.photonEnergyEv),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("uvvis_delete_peak_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete selected peak",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(-5.0 to "-5", -1.0 to "-1", 1.0 to "+1", 5.0 to "+5").forEach { (delta, label) ->
                    OutlinedButton(
                        onClick = { onNudgeNm(delta) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "$label nm",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Live card displaying all pinned UV-Vis peaks with photon energy, visible color swatch,
 * and top matching chromophores / LSPR / semiconductor bands within tolerance.
 */
@Composable
private fun UvVisIdentifiedBandsCard(
    peaks: List<UvVisPeak>,
    selectedPeakId: String?,
    quantity: YAxisQuantity,
    toleranceNm: Double,
    onSelectPeak: (String) -> Unit,
    onDeletePeak: (String) -> Unit,
    onChangeTolerance: (Double) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, PeakTealAccent.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("uvvis_identified_bands_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Identified UV-Vis Bands (${peaks.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PeakTealAccent
                    )
                    Text(
                        text = "Chromophore, LSPR & band-gap matches (±${toleranceNm.toInt()} nm)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(10.0, 15.0, 25.0).forEach { tol ->
                        val selected = kotlin.math.abs(toleranceNm - tol) < 0.5
                        FilterChip(
                            selected = selected,
                            onClick = { onChangeTolerance(tol) },
                            label = {
                                Text(
                                    text = "±${tol.toInt()}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            peaks.forEach { peak ->
                val isSelected = peak.id == selectedPeakId
                val colorPair = remember(peak.wavelengthNm) { visibleColorPair(peak.wavelengthNm) }
                val matches = remember(peak.wavelengthNm, toleranceNm) {
                    UvVisLibraryRepository.findMatches(peak.wavelengthNm, toleranceNm, limit = 3)
                }
                val yStr = when (quantity) {
                    YAxisQuantity.TRANSMITTANCE -> String.format(Locale.US, "%.1f%%T", peak.yValue)
                    YAxisQuantity.REFLECTANCE -> String.format(Locale.US, "%.1f%%R", peak.yValue)
                    YAxisQuantity.ABSORBANCE -> String.format(Locale.US, "A=%.2f", peak.yValue)
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) PeakTealAccent.copy(alpha = 0.08f) else BackgroundLight,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) PeakTealAccent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectPeak(peak.id) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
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
                                    text = peak.formatWavelength(),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = PeakTealAccent
                                )
                                Text(
                                    text = "$yStr · ${peak.formatEnergy()}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onDeletePeak(peak.id) }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Remove peak ${peak.formatWavelength()}",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (colorPair != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(colorPair.absorbedArgb))
                                    )
                                    Text(
                                        text = "Absorbs ${colorPair.absorbedName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text("→", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(colorPair.perceivedArgb))
                                    )
                                    Text(
                                        text = "Perceived ${colorPair.perceivedName}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextDark
                                    )
                                }
                            }
                        }

                        if (peak.note.isNotBlank()) {
                            Text(
                                text = "Pinned ref: ${peak.note}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = PrimaryPurple
                            )
                        }

                        if (matches.isEmpty()) {
                            Text(
                                text = "No library match within ±${toleranceNm.toInt()} nm.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            matches.forEach { m ->
                                Text(
                                    text = "• ${m.name} — ${m.formulaOrTransition} (${m.rangeLabel()})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextDark,
                                    maxLines = 2,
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

@Composable
private fun AxisBoundChip(
    label: String,
    contentDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    InputChip(
        selected = false,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        },
        trailingIcon = {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = contentDesc,
                modifier = Modifier.size(14.dp),
                tint = PrimaryPurple
            )
        },
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.heightIn(min = 48.dp)
    )
}

@Composable
private fun CalibrationBadge(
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AxisBoundEditDialog(
    field: AxisBoundField,
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> String?
) {
    var fieldValue by remember(field, initialValue) {
        mutableStateOf(
            TextFieldValue(
                text = initialValue,
                selection = TextRange(0, initialValue.length)
            )
        )
    }
    var errorText by remember(field) { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    var didSelectOnFocus by remember(field, initialValue) { mutableStateOf(false) }

    LaunchedEffect(field, initialValue) {
        focusRequester.requestFocus()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = field.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = fieldValue,
                    onValueChange = {
                        fieldValue = it
                        errorText = null
                    },
                    singleLine = true,
                    label = {
                        Text(
                            if (field.unitSuffix.isNotEmpty()) "Value (${field.unitSuffix})" else "Value"
                        )
                    },
                    isError = errorText != null,
                    supportingText = errorText?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused && !didSelectOnFocus) {
                                didSelectOnFocus = true
                                fieldValue = fieldValue.copy(
                                    selection = TextRange(0, fieldValue.text.length)
                                )
                            }
                        }
                        .testTag("uvvis_bound_dialog_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = onConfirm(fieldValue.text)
                    if (err != null) errorText = err
                },
                modifier = Modifier.testTag("uvvis_bound_dialog_save")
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
