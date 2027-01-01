package com.example.ui.prelab.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ArrowRightAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Grid4x4
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.prelab.PreLabExportState
import com.example.ui.prelab.PreLabViewModel
import com.example.ui.prelab.bridge.PreLabAssetBridge
import com.example.ui.prelab.data.ArrowStyle
import com.example.ui.prelab.data.PreLabCanvasDefaults
import com.example.ui.prelab.data.PreLabElement
import com.example.ui.prelab.data.ReagentRow
import com.example.ui.prelab.export.PreLabExporter
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreLabDesignerScreen(
    viewModel: PreLabViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val density = LocalDensity.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Canvas transform state (Illustrator-like pinch-to-zoom & pan)
    var canvasScale by remember { mutableFloatStateOf(1f) }
    var canvasPanX by remember { mutableFloatStateOf(0f) }
    var canvasPanY by remember { mutableFloatStateOf(0f) }
    var snapToGrid by remember { mutableStateOf(true) }

    // UI overlay state
    var isArrowMode by remember { mutableStateOf(false) }
    var arrowDragStart by remember { mutableStateOf<Offset?>(null) }
    var arrowDragCurrent by remember { mutableStateOf<Offset?>(null) }
    var showSafetyStrip by remember { mutableStateOf(false) }
    var showImportSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showTitleDialog by remember { mutableStateOf(false) }
    var editingElement by remember { mutableStateOf<PreLabElement?>(null) }

    // Zero-permission Android Photo Picker
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importGalleryImage(uri)
        }
    }

    // SAF Save As launchers
    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.exportPdfToUri(uri)
    }
    val savePngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) viewModel.exportPngToUri(uri)
    }

    // Consume any pending handoff bitmap from MolSketch / LabSetup
    LaunchedEffect(Unit) {
        viewModel.refreshImportableAssets()
        viewModel.consumePendingHandoff()
    }

    // Surface status messages cleanly via Snackbar
    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    // Handle export completion & share intents
    LaunchedEffect(uiState.exportState) {
        when (val state = uiState.exportState) {
            is PreLabExportState.ReadyToShare -> {
                runCatching {
                    context.startActivity(Intent.createChooser(state.intent, "Share ${state.formatLabel}"))
                }
                viewModel.clearExportState()
            }
            is PreLabExportState.Saved -> {
                snackbarHostState.showSnackbar("Saved ${state.formatLabel} successfully")
                viewModel.clearExportState()
            }
            is PreLabExportState.Error -> {
                snackbarHostState.showSnackbar(state.message)
                viewModel.clearExportState()
            }
            else -> Unit
        }
    }

    Scaffold(
        containerColor = PreLabColors.CanvasBackdrop,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.background(PreLabColors.PaperWhite)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = PreLabColors.PaperWhite
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("prelab_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = PreLabColors.SlateDark
                            )
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable { showTitleDialog = true }
                                .padding(vertical = 4.dp)
                                .testTag("prelab_title_button")
                        ) {
                            Text(
                                text = uiState.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = PreLabColors.SlateDark
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit title",
                                tint = PreLabColors.SlateMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    },
                    actions = {
                        // Bench / Lock Mode toggle
                        IconButton(
                            onClick = {
                                isArrowMode = false
                                showSafetyStrip = false
                                viewModel.toggleBenchMode()
                            },
                            modifier = Modifier.testTag("prelab_bench_mode_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isBenchMode) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                contentDescription = if (uiState.isBenchMode) "Unlock editing" else "Lock Bench Mode",
                                tint = if (uiState.isBenchMode) PreLabColors.Emerald else PreLabColors.SlateDark
                            )
                        }
                        IconButton(
                            onClick = { viewModel.undo() },
                            enabled = uiState.canUndo && !uiState.isBenchMode,
                            modifier = Modifier.testTag("prelab_undo_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Undo,
                                contentDescription = "Undo",
                                tint = if (uiState.canUndo && !uiState.isBenchMode) PreLabColors.SlateDark
                                else PreLabColors.SlateMuted.copy(alpha = 0.4f)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.redo() },
                            enabled = uiState.canRedo && !uiState.isBenchMode,
                            modifier = Modifier.testTag("prelab_redo_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Redo,
                                contentDescription = "Redo",
                                tint = if (uiState.canRedo && !uiState.isBenchMode) PreLabColors.SlateDark
                                else PreLabColors.SlateMuted.copy(alpha = 0.4f)
                            )
                        }
                        IconButton(
                            onClick = { showExportSheet = true },
                            modifier = Modifier.testTag("prelab_export_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.IosShare,
                                contentDescription = "Export PDF or PNG",
                                tint = PreLabColors.SlateDark
                            )
                        }
                        IconButton(
                            onClick = { viewModel.saveCurrentSheet() },
                            modifier = Modifier.testTag("prelab_save_button")
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.Outlined.Save,
                                    contentDescription = "Save Pre-Lab sheet",
                                    tint = PreLabColors.Purple
                                )
                                if (uiState.hasUnsavedChanges) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .background(PreLabColors.AmberBorder, CircleShape)
                                            .align(Alignment.TopEnd)
                                    )
                                }
                            }
                        }
                    }
                )

                // Slim secondary editor bar matching LabSetup aesthetic
                Surface(
                    color = PreLabColors.SurfaceSubtle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniTogglePill(
                            label = if (uiState.showGrid) "Grid On" else "Grid Off",
                            icon = Icons.Outlined.GridOn,
                            active = uiState.showGrid,
                            onClick = { viewModel.toggleShowGrid() }
                        )
                        MiniTogglePill(
                            label = if (snapToGrid) "Snap On" else "Snap Off",
                            icon = Icons.Outlined.Grid4x4,
                            active = snapToGrid,
                            onClick = { snapToGrid = !snapToGrid }
                        )
                        MiniTogglePill(
                            label = "${(canvasScale * 100).roundToInt()}%",
                            icon = null,
                            active = canvasScale != 1f || canvasPanX != 0f || canvasPanY != 0f,
                            onClick = {
                                canvasScale = 1f
                                canvasPanX = 0f
                                canvasPanY = 0f
                            }
                        )
                        if (uiState.isBenchMode) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = PreLabColors.EmeraldSoft,
                                border = BorderStroke(1.dp, PreLabColors.Emerald.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "Bench Mode • Tap steps to check off",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PreLabColors.Emerald,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (uiState.exportState is PreLabExportState.Exporting) {
                    LinearProgressIndicator(
                        color = PreLabColors.Purple,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                AnimatedVisibility(visible = showSafetyStrip && !uiState.isBenchMode) {
                    SafetyBadgeQuickStrip(
                        onPickBadge = { badgeType ->
                            val offset = ((uiState.elements.size % 5) * 24f)
                            viewModel.addElement(
                                PreLabElement.SafetyBadgeElement(
                                    x = 64f + offset,
                                    y = 140f + offset,
                                    badgeType = badgeType
                                )
                            )
                            showSafetyStrip = false
                        }
                    )
                }

                // Minimalist 6-button Bottom Tool Dock
                Surface(
                    color = PreLabColors.PaperWhite,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, PreLabColors.BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DockActionButton(
                            icon = Icons.Outlined.AddBox,
                            label = "+ Step",
                            enabled = !uiState.isBenchMode,
                            active = false,
                            testTag = "dock_add_step",
                            onClick = {
                                showSafetyStrip = false
                                isArrowMode = false
                                val stepIndex = uiState.elements.count { it is PreLabElement.StepCardElement }
                                val col = stepIndex % 2
                                val row = stepIndex / 2
                                viewModel.addElement(
                                    PreLabElement.StepCardElement(
                                        x = if (col == 0) 48f else 520f,
                                        y = (120f + row * 190f).coerceAtMost(1180f),
                                        width = 410f,
                                        height = 152f,
                                        stepNumber = 1,
                                        title = "New Step",
                                        details = "Describe reagents, temperature, or observation.",
                                        durationHint = "15 min"
                                    )
                                )
                            }
                        )
                        DockActionButton(
                            icon = Icons.Outlined.TextFields,
                            label = "Text",
                            enabled = !uiState.isBenchMode,
                            active = false,
                            testTag = "dock_add_text",
                            onClick = {
                                showSafetyStrip = false
                                isArrowMode = false
                                val offset = ((uiState.elements.size % 6) * 20f)
                                viewModel.addElement(
                                    PreLabElement.TextBoxElement(
                                        x = 80f + offset,
                                        y = 120f + offset,
                                        width = 340f,
                                        height = 84f,
                                        text = "Add reaction note..."
                                    )
                                )
                            }
                        )
                        DockActionButton(
                            icon = Icons.Outlined.ArrowRightAlt,
                            label = "Arrow",
                            enabled = !uiState.isBenchMode,
                            active = isArrowMode,
                            testTag = "dock_arrow_mode",
                            onClick = {
                                showSafetyStrip = false
                                isArrowMode = !isArrowMode
                                arrowDragStart = null
                                arrowDragCurrent = null
                            }
                        )
                        DockActionButton(
                            icon = Icons.Outlined.FileUpload,
                            label = "Import",
                            enabled = !uiState.isBenchMode,
                            active = false,
                            testTag = "dock_import",
                            onClick = {
                                showSafetyStrip = false
                                isArrowMode = false
                                viewModel.refreshImportableAssets()
                                showImportSheet = true
                            }
                        )
                        DockActionButton(
                            icon = Icons.Outlined.TableChart,
                            label = "Table",
                            enabled = !uiState.isBenchMode,
                            active = false,
                            testTag = "dock_add_table",
                            onClick = {
                                showSafetyStrip = false
                                isArrowMode = false
                                viewModel.addElement(
                                    PreLabElement.ReagentTableElement(
                                        x = 48f,
                                        y = 220f,
                                        width = 904f,
                                        height = 200f,
                                        rows = listOf(
                                            ReagentRow("Substrate", "—", "1.0 mmol", "1.0"),
                                            ReagentRow("Reagent", "—", "1.2 mmol", "1.2"),
                                            ReagentRow("Solvent", "—", "10 mL", "—")
                                        )
                                    )
                                )
                            }
                        )
                        DockActionButton(
                            icon = Icons.Outlined.WarningAmber,
                            label = "Safety",
                            enabled = !uiState.isBenchMode,
                            active = showSafetyStrip,
                            testTag = "dock_safety",
                            onClick = {
                                isArrowMode = false
                                showSafetyStrip = !showSafetyStrip
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .clipToBounds()
                .pointerInput(isArrowMode) {
                    if (!isArrowMode) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            canvasScale = (canvasScale * zoom).coerceIn(0.45f, 3.0f)
                            canvasPanX += pan.x
                            canvasPanY += pan.y
                        }
                    }
                }
                .pointerInput(isArrowMode) {
                    if (!isArrowMode) {
                        detectTapGestures { viewModel.selectElement(null) }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val horizontalMarginPx = with(density) { 24.dp.toPx() }
            val verticalMarginPx = with(density) { 24.dp.toPx() }
            val availW = (constraints.maxWidth - horizontalMarginPx).coerceAtLeast(100f)
            val availH = (constraints.maxHeight - verticalMarginPx).coerceAtLeast(100f)
            val logicalToPx = minOf(
                availW / PreLabCanvasDefaults.CANVAS_WIDTH,
                availH / PreLabCanvasDefaults.CANVAS_HEIGHT
            )
            val paperWPx = PreLabCanvasDefaults.CANVAS_WIDTH * logicalToPx
            val paperHPx = PreLabCanvasDefaults.CANVAS_HEIGHT * logicalToPx
            val paperWDp = (paperWPx / density.density).dp
            val paperHDp = (paperHPx / density.density).dp
            val logicalToDpScale = logicalToPx / density.density

            // White A4 Portrait Sheet
            Box(
                modifier = Modifier
                    .size(width = paperWDp, height = paperHDp)
                    .graphicsLayer {
                        scaleX = canvasScale
                        scaleY = canvasScale
                        translationX = canvasPanX
                        translationY = canvasPanY
                    }
                    .shadow(8.dp, RoundedCornerShape(6.dp))
                    .background(PreLabColors.PaperWhite, RoundedCornerShape(6.dp))
                    .pointerInput(isArrowMode, logicalToPx) {
                        if (isArrowMode) {
                            detectDragGestures(
                                onDragStart = { startPx ->
                                    val logical = Offset(
                                        (startPx.x / logicalToPx).coerceIn(0f, PreLabCanvasDefaults.CANVAS_WIDTH),
                                        (startPx.y / logicalToPx).coerceIn(0f, PreLabCanvasDefaults.CANVAS_HEIGHT)
                                    )
                                    arrowDragStart = logical
                                    arrowDragCurrent = logical
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    arrowDragCurrent = Offset(
                                        (change.position.x / logicalToPx).coerceIn(0f, PreLabCanvasDefaults.CANVAS_WIDTH),
                                        (change.position.y / logicalToPx).coerceIn(0f, PreLabCanvasDefaults.CANVAS_HEIGHT)
                                    )
                                },
                                onDragEnd = {
                                    val s = arrowDragStart
                                    val e = arrowDragCurrent
                                    if (s != null && e != null && (e - s).getDistance() > 24f) {
                                        val arrow = PreLabElement.ArrowConnectorElement(
                                            startX = s.x,
                                            startY = s.y,
                                            endX = e.x,
                                            endY = e.y,
                                            label = "",
                                            arrowStyle = ArrowStyle.STRAIGHT
                                        )
                                        viewModel.addElement(arrow)
                                        editingElement = arrow
                                        isArrowMode = false
                                    }
                                    arrowDragStart = null
                                    arrowDragCurrent = null
                                },
                                onDragCancel = {
                                    arrowDragStart = null
                                    arrowDragCurrent = null
                                }
                            )
                        }
                    }
            ) {
                // Optional LabSetup-style grid
                if (uiState.showGrid) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val step = PreLabCanvasDefaults.GRID_SIZE * logicalToPx
                        var x = step
                        while (x < size.width) {
                            drawLine(
                                color = PreLabColors.GridLine,
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 1f
                            )
                            x += step
                        }
                        var y = step
                        while (y < size.height) {
                            drawLine(
                                color = PreLabColors.GridLine,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1f
                            )
                            y += step
                        }
                    }
                }

                val sortedElements = remember(uiState.elements) {
                    uiState.elements.sortedBy { it.zIndex }
                }
                val arrows = remember(sortedElements) {
                    sortedElements.filterIsInstance<PreLabElement.ArrowConnectorElement>()
                }

                // Vector arrow lines underneath cards/pills
                PreLabArrowCanvasLayer(
                    arrows = arrows,
                    selectedElementId = uiState.selectedElementId,
                    previewStart = arrowDragStart,
                    previewEnd = arrowDragCurrent,
                    logicalToPx = logicalToPx,
                    modifier = Modifier.fillMaxSize()
                )

                // Draggable, resizable elements
                sortedElements.forEach { element ->
                    if (element !is PreLabElement.ArrowConnectorElement) {
                        PreLabPositionedElement(
                            element = element,
                            isSelected = element.id == uiState.selectedElementId,
                            isBenchMode = uiState.isBenchMode,
                            snapToGrid = snapToGrid,
                            logicalToPx = logicalToPx,
                            onSelect = { viewModel.selectElement(element.id) },
                            onMoveCommit = { nx, ny -> viewModel.moveElement(element.id, nx, ny) },
                            onResizeCommit = { nw, nh -> viewModel.resizeElement(element.id, nw, nh) },
                            onEdit = { editingElement = element },
                            onDelete = { viewModel.deleteElement(element.id) },
                            onToggleStepCheck = { viewModel.toggleStepChecked(element.id) }
                        )
                    }
                }

                // Arrow midpoint labels + selection pills
                arrows.forEach { arrow ->
                    PreLabArrowOverlayPill(
                        arrow = arrow,
                        isSelected = arrow.id == uiState.selectedElementId,
                        isBenchMode = uiState.isBenchMode,
                        logicalToDpScale = logicalToDpScale,
                        onSelect = { viewModel.selectElement(arrow.id) },
                        onEdit = { editingElement = arrow },
                        onDelete = { viewModel.deleteElement(arrow.id) }
                    )
                }
            }

            // Floating Arrow-Connect instruction banner
            AnimatedVisibility(
                visible = isArrowMode,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = PreLabColors.Purple,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Drag between two points to draw an arrow",
                            color = PreLabColors.PaperWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = { isArrowMode = false }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Cancel arrow mode",
                                tint = PreLabColors.PaperWhite,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showImportSheet) {
        PreLabImportBottomSheet(
            molSketchProjects = uiState.molSketchProjects,
            labSetupAssets = uiState.labSetupAssets,
            onImportMolSketch = { viewModel.importMolSketchProject(it) },
            onImportLabSetup = { viewModel.importLabSetupAsset(it) },
            onPickFromGallery = {
                galleryPickerLauncher.launch(PreLabAssetBridge.buildGalleryPickerRequest())
            },
            onDismiss = { showImportSheet = false }
        )
    }

    if (showExportSheet) {
        PreLabExportBottomSheet(
            onSavePdf = {
                savePdfLauncher.launch(PreLabExporter.suggestedFileName(uiState.title, "pdf"))
            },
            onSharePdf = { viewModel.prepareSharePdf() },
            onSavePng = {
                savePngLauncher.launch(PreLabExporter.suggestedFileName(uiState.title, "png"))
            },
            onSharePng = { viewModel.prepareSharePng() },
            onDismiss = { showExportSheet = false }
        )
    }

    if (showTitleDialog) {
        PreLabTitleDialog(
            initialTitle = uiState.title,
            linkedTaskId = uiState.linkedTaskId,
            availableTasks = uiState.availableTasks,
            onConfirm = { newTitle, newTaskId ->
                viewModel.updateTitle(newTitle)
                viewModel.linkTask(newTaskId)
                showTitleDialog = false
            },
            onDismiss = { showTitleDialog = false }
        )
    }

    editingElement?.let { target ->
        PreLabElementEditorDialog(
            element = target,
            onSave = { updated ->
                viewModel.updateElement(updated)
                editingElement = null
            },
            onDismiss = { editingElement = null }
        )
    }
}

@Composable
private fun MiniTogglePill(
    label: String,
    icon: ImageVector?,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (active) PreLabColors.PurpleSoft else PreLabColors.PaperWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) PreLabColors.PurpleBorder else PreLabColors.BorderSubtle
        ),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) PreLabColors.Purple else PreLabColors.SlateMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (active) PreLabColors.Purple else PreLabColors.SlateBody
            )
        }
    }
}

@Composable
private fun DockActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val contentColor = when {
        !enabled -> PreLabColors.SlateMuted.copy(alpha = 0.4f)
        active -> PreLabColors.Purple
        else -> PreLabColors.SlateDark
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .background(
                color = if (active) PreLabColors.PurpleSoft else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1
        )
    }
}
