package com.example.ui.calculators.tga

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShowChart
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.io.File
import java.util.Locale

private val TgaCalOrange = Color(0xFFE65100)
private val TgaTraceTeal = Color(0xFF00838F)
private val TgaAdjustPurple = Color(0xFF5E35B1)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TgaDtgAnalyzerScreen(
    viewModel: TgaDtgViewModel,
    onBack: () -> Unit,
    onOpenThermalKinetics: () -> Unit = {}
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

    // Screen 1: Dedicated "TGA Analyses" landing list screen
    if (!isShowingEditor) {
        TgaProfilesScreen(
            profiles = state.savedProfiles,
            onBack = {
                viewModel.flushPendingSave()
                onBack()
            },
            onSelectProfile = { profile ->
                viewModel.openAnalysis(profile.id)
                isShowingEditor = true
            },
            onCreateProfile = { title, atmosphere, rate, mass, notes ->
                viewModel.createAnalysis(title, atmosphere, rate, mass, notes)
                isShowingEditor = true
            },
            onUpdateProfileMetadata = { id, title, atmosphere, rate, mass, notes ->
                viewModel.updateProfileMetadata(id, title, atmosphere, rate, mass, notes)
            },
            onDeleteProfile = { id ->
                viewModel.deleteAnalysis(id)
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
                            text = "TGA / DTG Analyzer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Thermogram, DTG & Degradation Steps",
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
                        modifier = Modifier.testTag("tga_editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to TGA Analyses")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                val report = TgaStabilityEngine.buildFullReport(state)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "${state.sampleName} — TGA / DTG Report")
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Share TGA Report"))
                                }.onFailure {
                                    Toast.makeText(context, "No share app available.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.testTag("tga_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share TGA Report")
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for TGA / DTG Analyzer
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("tga_audio_guide_button")
                        ) {
                            Icon(Icons.Outlined.HelpOutline, contentDescription = "Audio Guide")
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for TGA / DTG Analyzer
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("tga_science_info_button")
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
                TgaDtgTab.entries.forEach { tab ->
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (state.activeTab == tab) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        },
                        modifier = Modifier.testTag("tga_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (state.activeTab) {
                TgaDtgTab.DIGITIZER_DATA -> TgaDigitizerDataTab(
                    state = state,
                    viewModel = viewModel,
                    onGoToDtgSteps = { viewModel.selectTab(TgaDtgTab.DTG_STEPS) }
                )

                TgaDtgTab.DTG_STEPS -> TgaDtgStepsTab(
                    state = state,
                    viewModel = viewModel,
                    onGoToDigitizer = { viewModel.selectTab(TgaDtgTab.DIGITIZER_DATA) },
                    onGoToStability = { viewModel.selectTab(TgaDtgTab.STABILITY_ASH) }
                )

                TgaDtgTab.STABILITY_ASH -> TgaStabilityAshTab(
                    state = state,
                    onGoToDigitizer = { viewModel.selectTab(TgaDtgTab.DIGITIZER_DATA) },
                    onOpenThermalKinetics = onOpenThermalKinetics
                )
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "TGA / DTG Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for TGA curve digitization, DTG steps & ash calculations coming soon"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind TGA / DTG Analyzer",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "2D Affine Axis Calibration" to
                    "Dragging the 3 corner crosshairs (Origin, T Max, Y Max) onto photographed thermogram ticks builds an exact 2×2 affine transform that corrects skewed screenshots.",
                "Canonical Weight % & Mass (mg)" to
                    "Entering initial sample mass m₀ lets you toggle seamlessly between Weight % and absolute Mass (mg) while preserving full accuracy for step loss and ash calculations.",
                "Curve Tracing vs. Raw CSV" to
                    "Import two-column CSV/TXT instrument exports directly for high-resolution DTG curves, or drag continuously along published TGA figures in Trace mode to generate editable smooth spline nodes."
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TgaDigitizerDataTab(
    state: TgaDtgUiState,
    viewModel: TgaDtgViewModel,
    onGoToDtgSteps: () -> Unit
) {
    val context = LocalContext.current
    val viewportState = rememberTgaDtgViewportState()

    var sampleMenuExpanded by remember { mutableStateOf(false) }
    var photoMenuExpanded by remember { mutableStateOf(false) }
    var actionsMenuExpanded by remember { mutableStateOf(false) }
    var showCsvImportDialog by remember { mutableStateOf(false) }
    var editingBound by remember { mutableStateOf<TgaAxisBoundField?>(null) }
    var editingPoint by remember { mutableStateOf<TgaDtgPoint?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var lastImportedImageUri by remember { mutableStateOf<Uri?>(null) }
    var lastImportSourceLabel by remember { mutableStateOf("gallery image") }

    var heatingRateDraft by remember(state.activeProfileId, state.heatingRateCPerMin) {
        mutableStateOf(TgaDtgEngine.formatCompact(state.heatingRateCPerMin, 1))
    }
    var massDraft by remember(state.activeProfileId, state.initialMassMg) {
        mutableStateOf(TgaDtgEngine.formatCompact(state.initialMassMg, 2))
    }

    fun decodeUriToBitmap(uri: Uri): Bitmap? = runCatching {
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
    }.getOrNull()

    val imageImporter = rememberLabImageImporter(
        mode = ImagePrepMode.CHART_OR_SPECTRUM,
        onImageReady = { uri ->
            val bmp = decodeUriToBitmap(uri)
            if (bmp != null) {
                lastImportedImageUri = uri
                viewportState.reset()
                viewModel.setImportedBitmap(bmp, lastImportSourceLabel)
            } else {
                Toast.makeText(context, "Could not load selected image.", Toast.LENGTH_SHORT).show()
            }
        }
    )

    // Camera capture via FileProvider
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            lastImportSourceLabel = "camera photo"
            imageImporter.reviewImage(uri)
        }
        pendingCameraUri = null
    }

    fun launchCamera() {
        runCatching {
            val file = File(context.cacheDir, "tga_capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure {
            Toast.makeText(context, "Camera unavailable on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera()
        else Toast.makeText(context, "Camera permission is required to photograph a TGA plot.", Toast.LENGTH_SHORT).show()
    }

    // Zero-permission SAF document picker for .csv / .txt / .xy
    val csvFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.onSuccess { text ->
                showCsvImportDialog = false
                viewportState.reset()
                viewModel.importCsvText(text, sourceLabel = "file")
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
                .testTag("tga_digitizer_tab_list"),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Sample & Instrument Metadata Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = state.sampleName,
                            onValueChange = viewModel::setSampleName,
                            label = { Text("Sample Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tga_sample_name_input")
                        )

                        // Atmosphere Chips Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Gas",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                TgaAtmosphere.entries.forEach { atmo ->
                                    FilterChip(
                                        selected = state.atmosphere == atmo,
                                        onClick = { viewModel.setAtmosphere(atmo) },
                                        label = {
                                            Text(
                                                text = atmo.label,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                            selectedLabelColor = PrimaryPurple
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("tga_atmo_${atmo.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        // Heating Rate β & Initial Mass m0 Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = heatingRateDraft,
                                onValueChange = { txt ->
                                    heatingRateDraft = txt
                                    txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.setHeatingRate(it) }
                                },
                                label = { Text("Heating β (°C/min)", maxLines = 1) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tga_heating_rate_input")
                            )
                            OutlinedTextField(
                                value = massDraft,
                                onValueChange = { txt ->
                                    massDraft = txt
                                    txt.replace(",", ".").toDoubleOrNull()?.let { viewModel.setInitialMassMg(it) }
                                },
                                label = { Text("Mass m₀ (mg)", maxLines = 1) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tga_initial_mass_input")
                            )
                        }

                        // Y-Axis Unit Toggle (Weight % vs Mass mg)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Y-Axis Unit",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TgaDtgYUnit.entries.forEach { unit ->
                                    FilterChip(
                                        selected = state.yUnit == unit,
                                        onClick = { viewModel.setYUnit(unit) },
                                        label = {
                                            Text(
                                                text = unit.label,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                            selectedLabelColor = ScienceTeal
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("tga_yunit_${unit.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Data Input Actions + Digitizer Modes + 2×2 Axis Bounds Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Data Input Actions Row
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Sample TGA Dropdown
                            Box {
                                FilledTonalButton(
                                    onClick = { sampleMenuExpanded = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tga_sample_button")
                                ) {
                                    Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Sample TGA",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                DropdownMenu(
                                    expanded = sampleMenuExpanded,
                                    onDismissRequest = { sampleMenuExpanded = false }
                                ) {
                                    TgaDtgSamplePreset.entries.forEach { preset ->
                                        DropdownMenuItem(
                                            text = {
                                                Column(modifier = Modifier.widthIn(max = 280.dp)) {
                                                    Text(preset.menuTitle, fontWeight = FontWeight.SemiBold)
                                                    Text(
                                                        preset.menuSubtitle,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2
                                                    )
                                                }
                                            },
                                            onClick = {
                                                sampleMenuExpanded = false
                                                viewportState.reset()
                                                viewModel.loadSamplePreset(preset)
                                            }
                                        )
                                    }
                                }
                            }

                            // Import Photo (Gallery / Camera)
                            Box {
                                OutlinedButton(
                                    onClick = { photoMenuExpanded = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tga_import_photo_button")
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Import Photo", style = MaterialTheme.typography.labelMedium)
                                }
                                DropdownMenu(
                                    expanded = photoMenuExpanded,
                                    onDismissRequest = { photoMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Choose from Gallery") },
                                        leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null) },
                                        onClick = {
                                            photoMenuExpanded = false
                                            lastImportSourceLabel = "gallery image"
                                            imageImporter.launchGallery()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Take Photo") },
                                        leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null) },
                                        onClick = {
                                            photoMenuExpanded = false
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.CAMERA
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) launchCamera()
                                            else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    )
                                }
                            }

                            // Import / Paste CSV
                            OutlinedButton(
                                onClick = { showCsvImportDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tga_import_csv_button")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Import / Paste CSV", style = MaterialTheme.typography.labelMedium)
                            }

                            // Actions Dropdown
                            Box {
                                OutlinedButton(
                                    onClick = { actionsMenuExpanded = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tga_actions_menu_button")
                                ) {
                                    Text("Actions", style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                DropdownMenu(
                                    expanded = actionsMenuExpanded,
                                    onDismissRequest = { actionsMenuExpanded = false }
                                ) {
                                    lastImportedImageUri?.let { currentUri ->
                                        DropdownMenuItem(
                                            text = { Text("Crop / Straighten Image") },
                                            onClick = {
                                                actionsMenuExpanded = false
                                                imageImporter.openEditorDirectly(currentUri)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Sort & Normalize to 100%") },
                                        enabled = state.points.isNotEmpty(),
                                        onClick = {
                                            actionsMenuExpanded = false
                                            viewModel.sortAndNormalizeTrace()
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
                                        text = { Text("Clear Trace", color = MaterialTheme.colorScheme.error) },
                                        enabled = state.points.isNotEmpty(),
                                        onClick = {
                                            actionsMenuExpanded = false
                                            viewModel.clearTrace()
                                        }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = OutlineColor.copy(alpha = 0.7f))

                        // Digitizer Mode Toggle Chips (Calibrate | Trace | Adjust)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TgaDtgDigitizerMode.entries.forEach { mode ->
                                val selected = state.activeMode == mode
                                val accent = when (mode) {
                                    TgaDtgDigitizerMode.CALIBRATE -> TgaCalOrange
                                    TgaDtgDigitizerMode.TRACE_CURVE -> TgaTraceTeal
                                    TgaDtgDigitizerMode.ADJUST -> TgaAdjustPurple
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.selectMode(mode) },
                                    label = {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.14f),
                                        selectedLabelColor = accent
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tga_mode_${mode.name.lowercase()}")
                                )
                            }
                        }

                        // Axis Bounds Grid (CLEAN 2×2 LAYOUT — zero ellipsis clipping)
                        val cal = state.calibration
                        val ySuffix = state.yUnit.unitSuffix
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TgaBoundFieldTile(
                                    label = "T Min (°C)",
                                    valueText = "${TgaDtgEngine.formatCompact(cal.tMinC, 1)} °C",
                                    onClick = { editingBound = TgaAxisBoundField.T_MIN },
                                    testTag = "tga_bound_tmin",
                                    modifier = Modifier.weight(1f)
                                )
                                TgaBoundFieldTile(
                                    label = "T Max (°C)",
                                    valueText = "${TgaDtgEngine.formatCompact(cal.tMaxC, 1)} °C",
                                    onClick = { editingBound = TgaAxisBoundField.T_MAX },
                                    testTag = "tga_bound_tmax",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TgaBoundFieldTile(
                                    label = "Y Min ($ySuffix)",
                                    valueText = "${TgaDtgEngine.formatCompact(cal.yMin, 1)} $ySuffix",
                                    onClick = { editingBound = TgaAxisBoundField.Y_MIN },
                                    testTag = "tga_bound_ymin",
                                    modifier = Modifier.weight(1f)
                                )
                                TgaBoundFieldTile(
                                    label = "Y Max ($ySuffix)",
                                    valueText = "${TgaDtgEngine.formatCompact(cal.yMaxVal, 1)} $ySuffix",
                                    onClick = { editingBound = TgaAxisBoundField.Y_MAX },
                                    testTag = "tga_bound_ymax",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Precision 2D Canvas Card with External Compact Zoom Toolbar ABOVE the Frame
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        // External Compact Zoom Toolbar (matches UV-Vis Analyzer concise badges)
                        val modeBadgeText = when (state.activeMode) {
                            TgaDtgDigitizerMode.CALIBRATE -> "Calibrate"
                            TgaDtgDigitizerMode.TRACE_CURVE -> "Trace · TGA"
                            TgaDtgDigitizerMode.ADJUST ->
                                if (state.points.isNotEmpty()) "Adjust · ${state.points.size} nodes" else "Adjust"
                        }
                        val modeBadgeColor = when (state.activeMode) {
                            TgaDtgDigitizerMode.CALIBRATE -> TgaCalOrange
                            TgaDtgDigitizerMode.TRACE_CURVE -> TgaTraceTeal
                            TgaDtgDigitizerMode.ADJUST -> TgaAdjustPurple
                        }
                        val zoomPctLabel = if (viewportState.zoomScale <= 1.02f) {
                            "100%"
                        } else {
                            String.format(Locale.US, "%.1f×", viewportState.zoomScale)
                        }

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
                                color = modeBadgeColor.copy(alpha = 0.12f),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = modeBadgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = modeBadgeColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = viewModel::undo,
                                    enabled = state.canUndo,
                                    modifier = Modifier.testTag("tga_undo_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = "Undo"
                                    )
                                }
                                IconButton(
                                    onClick = { viewportState.stepZoom(1f / 1.35f) },
                                    modifier = Modifier.testTag("tga_zoom_out_button")
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Zoom out")
                                }
                                Text(
                                    text = zoomPctLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    modifier = Modifier
                                        .clickable { viewportState.reset() }
                                        .padding(horizontal = 2.dp)
                                )
                                IconButton(
                                    onClick = { viewportState.stepZoom(1.35f) },
                                    modifier = Modifier.testTag("tga_zoom_in_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Zoom in")
                                }
                                IconButton(
                                    onClick = viewModel::toggleZoomPanLock,
                                    modifier = Modifier.testTag("tga_zoom_lock_button")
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

                        TgaDtgDigitizerCanvas(
                            bitmap = state.activeBitmap,
                            points = state.points,
                            activeTraceStroke = state.activeTraceStroke,
                            sourceMode = state.sourceMode,
                            calibration = state.calibration,
                            yUnit = state.yUnit,
                            initialMassMg = state.initialMassMg,
                            mode = state.activeMode,
                            selectedCorner = state.selectedCorner,
                            selectedPointId = state.selectedPointId,
                            isZoomPanLocked = state.isZoomPanLocked,
                            viewportState = viewportState,
                            onDragStartCheckpoint = viewModel::recordUndoCheckpoint,
                            onSelectCorner = viewModel::selectCorner,
                            onMoveCorner = viewModel::moveCalibrationCorner,
                            onStartTrace = viewModel::startFreehandTrace,
                            onAppendTrace = viewModel::appendFreehandTrace,
                            onFinishTrace = viewModel::finishFreehandTrace,
                            onCancelTrace = viewModel::cancelFreehandTrace,
                            onMovePointToNorm = viewModel::movePointToNorm,
                            onSelectPoint = viewModel::selectPoint,
                            onInsertNodeOnCurve = viewModel::insertNodeOnCurve,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1200f / 720f)
                        )
                    }
                }
            }

            // Optional Selected Point Quick Bar
            state.selectedPoint?.let { selPt ->
                item {
                    TgaSelectedPointBar(
                        point = selPt,
                        yUnit = state.yUnit,
                        initialMassMg = state.initialMassMg,
                        onEdit = { editingPoint = selPt },
                        onDelete = { viewModel.deletePoint(selPt.id) },
                        onClose = { viewModel.selectPoint(null) }
                    )
                }
            }

            // 4. Compact Data Status Strip + Collapsible Raw (T, W) Table Preview
            item {
                val summary = state.curveSummary
                val statusText = if (summary.pointCount == 0) {
                    "No curve yet · Load Sample TGA, import CSV, or freehand trace in Trace mode"
                } else {
                    val calLow = minOf(state.calibration.tMinC, state.calibration.tMaxC)
                    val calHigh = maxOf(state.calibration.tMinC, state.calibration.tMaxC)
                    val rawMin = summary.tMinC ?: calLow
                    val rawMax = summary.tMaxC ?: calHigh
                    val dispMin = if (state.sourceMode == TgaDtgSourceMode.PHOTO) rawMin.coerceIn(calLow, calHigh) else rawMin
                    val dispMax = if (state.sourceMode == TgaDtgSourceMode.PHOTO) rawMax.coerceIn(calLow, calHigh) else rawMax
                    val tMin = TgaDtgEngine.formatCompact(dispMin, 0)
                    val tMax = TgaDtgEngine.formatCompact(dispMax, 0)
                    val res = TgaDtgEngine.formatCompact(summary.finalResiduePct ?: 0.0, 1)
                    val unitWord = if (summary.pointCount <= 48) "nodes" else "pts"
                    "${summary.pointCount} $unitWord · $tMin–$tMax °C · Final Residue $res%"
                }

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(enabled = state.points.isNotEmpty()) { viewModel.toggleRawTable() }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TextDark,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tga_data_status_strip")
                            )
                            if (state.points.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (state.showRawTable) "Hide Table" else "Inspect",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = PrimaryPurple
                                    )
                                    Icon(
                                        imageVector = if (state.showRawTable) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = "Toggle raw table",
                                        tint = PrimaryPurple
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = state.showRawTable && state.points.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                HorizontalDivider(color = OutlineColor.copy(alpha = 0.7f))
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text("#", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(34.dp))
                                    Text("T (°C)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                                    Text(state.yUnit.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                                    Spacer(Modifier.width(36.dp))
                                }
                                val previewRows = state.points.sortedBy { it.temperatureC }.take(25)
                                previewRows.forEachIndexed { idx, pt ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { editingPoint = pt }
                                            .padding(horizontal = 6.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.width(34.dp)
                                        )
                                        Text(
                                            text = String.format(Locale.US, "%.1f", pt.temperatureC),
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = String.format(Locale.US, "%.2f %s", pt.displayY(state.yUnit, state.initialMassMg), state.yUnit.unitSuffix),
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit point",
                                            tint = PrimaryPurple.copy(alpha = 0.7f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                if (state.points.size > 25) {
                                    Text(
                                        text = "Showing first 25 of ${state.points.size} points. Tap any row to edit.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Prominent Primary CTA to Tab 2
            item {
                Button(
                    onClick = onGoToDtgSteps,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("tga_compute_dtg_cta")
                ) {
                    Text(
                        text = "Compute DTG & Degradation Steps",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // Dialogs
    editingBound?.let { field ->
        val cur = when (field) {
            TgaAxisBoundField.T_MIN -> state.calibration.tMinC
            TgaAxisBoundField.T_MAX -> state.calibration.tMaxC
            TgaAxisBoundField.Y_MIN -> state.calibration.yMin
            TgaAxisBoundField.Y_MAX -> state.calibration.yMaxVal
        }
        TgaAxisBoundDialog(
            field = field,
            yUnit = state.yUnit,
            currentValue = cur,
            onDismiss = { editingBound = null },
            onConfirm = { nextVal ->
                viewModel.updateAxisBound(field, nextVal)
                editingBound = null
            }
        )
    }

    if (showCsvImportDialog) {
        TgaCsvImportDialog(
            yUnit = state.yUnit,
            onDismiss = { showCsvImportDialog = false },
            onPickFile = {
                csvFileLauncher.launch(arrayOf("text/*", "application/octet-stream"))
            },
            onImportText = { raw ->
                showCsvImportDialog = false
                viewportState.reset()
                viewModel.importCsvText(raw, sourceLabel = "pasted text")
            }
        )
    }

    editingPoint?.let { pt ->
        TgaPointEditDialog(
            point = pt,
            yUnit = state.yUnit,
            initialMassMg = state.initialMassMg,
            onDismiss = { editingPoint = null },
            onSave = { tVal, yVal ->
                viewModel.updatePointValues(pt.id, tVal, yVal)
                editingPoint = null
            },
            onDelete = {
                viewModel.deletePoint(pt.id)
                editingPoint = null
            }
        )
    }
}
