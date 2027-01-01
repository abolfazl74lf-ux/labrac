package com.example.ui.prelab.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowRightAlt
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.Grid4x4
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.prelab.PreLabCanvasReducer
import com.example.ui.prelab.PreLabExportState
import com.example.ui.prelab.PreLabViewModel
import com.example.ui.prelab.bridge.PreLabAssetBridge
import com.example.ui.prelab.bridge.PreLabInsertBridge
import com.example.ui.prelab.data.ArrowStyle
import com.example.ui.prelab.data.PreLabCanvasDefaults
import com.example.ui.prelab.data.PreLabElement
import com.example.ui.prelab.data.PreLabTableTemplates
import com.example.ui.prelab.export.PreLabExporter
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MIN_CANVAS_ZOOM = 0.20f
private const val MAX_CANVAS_ZOOM = 3.00f

private const val EXPORT_MARGIN_WORLD = 48f
private const val EXPORT_FOOTER_HEIGHT_WORLD = 36f
private const val EXPORT_TARGET_SCALE = 2.8f
private const val EXPORT_MAX_DIMENSION_PX = 4096f

private data class PendingExportCapture(
    val format: String,
    val share: Boolean,
    val targetUri: Uri?,
    val includeGrid: Boolean,
    val includeFooter: Boolean,
    val elements: List<PreLabElement>,
    val title: String,
    val originX: Float,
    val originY: Float,
    val worldW: Float,
    val worldH: Float,
    val footerWorldH: Float,
    val captureScale: Float
)

private sealed class PreLabDragTarget {
    data object PanBackground : PreLabDragTarget()
    data object NewArrow : PreLabDragTarget()
    data class MoveItem(val id: String) : PreLabDragTarget()
    data class ResizeBox(val id: String) : PreLabDragTarget()
    data class ArrowStart(val id: String) : PreLabDragTarget()
    data class ArrowEnd(val id: String) : PreLabDragTarget()
    data class ArrowControl(val id: String) : PreLabDragTarget()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreLabDesignerScreen(
    viewModel: PreLabViewModel,
    onBack: () -> Unit,
    onDrawInMolSketch: (() -> Unit)? = null,
    onBuildInLabSetup: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Virtually infinite viewport transform (worldPx = worldUnit * basePxPerUnit)
    val basePxPerUnit = density.density
    var canvasScale by remember { mutableFloatStateOf(0.85f) }
    var canvasPanX by remember { mutableFloatStateOf(0f) }
    var canvasPanY by remember { mutableFloatStateOf(0f) }
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    var hasAutoFramedSheetId by remember { mutableStateOf<String?>(null) }
    var snapToGrid by remember { mutableStateOf(true) }

    // Cached rendered sizes (width, height in world units) for tight form-fitting cards
    val measuredWorldSizes = remember { mutableStateMapOf<String, Pair<Float, Float>>() }

    // UI overlay state
    var isArrowMode by remember { mutableStateOf(false) }
    var arrowDragStart by remember { mutableStateOf<Offset?>(null) }
    var arrowDragCurrent by remember { mutableStateOf<Offset?>(null) }
    var showSafetyStrip by remember { mutableStateOf(false) }
    var showImportSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showTitleDialog by remember { mutableStateOf(false) }
    var editingElement by remember { mutableStateOf<PreLabElement?>(null) }

    // High-res 1:1 WYSIWYG export options & pending capture request
    var exportIncludeGrid by remember { mutableStateOf(false) }
    var exportIncludeFooter by remember { mutableStateOf(true) }
    var pendingSaveOptions by remember { mutableStateOf(false to true) }
    var pendingExportCapture by remember { mutableStateOf<PendingExportCapture?>(null) }

    fun fitAllContent() {
        val vw = viewportWidthPx
        val vh = viewportHeightPx
        if (vw <= 1f || vh <= 1f) return
        val contentBounds = if (uiState.elements.isEmpty()) {
            PreLabCanvasDefaults.computeContentBounds(emptyList(), margin = 48f)
        } else {
            val paddedElements = uiState.elements.map { el ->
                val size = measuredWorldSizes[el.id]
                if (el !is PreLabElement.ArrowConnectorElement && size != null) {
                    el.copyTransform(width = size.first, height = size.second)
                } else {
                    el
                }
            }
            PreLabCanvasDefaults.computeContentBounds(paddedElements, margin = 64f)
        }
        val fitScale = minOf(
            vw / (contentBounds.width * basePxPerUnit),
            vh / (contentBounds.height * basePxPerUnit)
        ).coerceIn(MIN_CANVAS_ZOOM, 1.35f)
        val eff = basePxPerUnit * fitScale
        canvasScale = fitScale
        canvasPanX = (vw / 2f) - (contentBounds.centerX * eff)
        canvasPanY = (vh / 2f) - (contentBounds.centerY * eff)
    }

    fun viewportCenterWorld(): Offset {
        val eff = (basePxPerUnit * canvasScale).coerceAtLeast(0.01f)
        val cx = if (viewportWidthPx > 1f) (viewportWidthPx / 2f - canvasPanX) / eff else 260f
        val cy = if (viewportHeightPx > 1f) (viewportHeightPx / 2f - canvasPanY) / eff else 260f
        return Offset(cx, cy)
    }

    // Auto-frame each newly loaded/templated sheet once the viewport is measured
    LaunchedEffect(uiState.currentSheetId, viewportWidthPx, viewportHeightPx, uiState.elements.isNotEmpty()) {
        if (viewportWidthPx > 1f && viewportHeightPx > 1f && hasAutoFramedSheetId != uiState.currentSheetId) {
            if (uiState.elements.isNotEmpty()) {
                fitAllContent()
                hasAutoFramedSheetId = uiState.currentSheetId
            } else {
                canvasScale = 0.90f
                canvasPanX = 24f * density.density
                canvasPanY = 24f * density.density
                hasAutoFramedSheetId = uiState.currentSheetId
            }
        }
    }

    // Zero-permission Android Photo Picker
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importGalleryImage(uri)
        }
    }

    fun queueExportCapture(
        format: String,
        share: Boolean,
        targetUri: Uri?,
        includeGrid: Boolean,
        includeFooter: Boolean
    ) {
        pendingExportCapture = buildPendingExportCapture(
            format = format,
            share = share,
            targetUri = targetUri,
            includeGrid = includeGrid,
            includeFooter = includeFooter,
            elements = uiState.elements,
            title = uiState.title,
            measuredSizes = measuredWorldSizes
        )
    }

    // SAF Save As launchers
    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            queueExportCapture(
                format = "PDF",
                share = false,
                targetUri = uri,
                includeGrid = pendingSaveOptions.first,
                includeFooter = pendingSaveOptions.second
            )
        }
    }
    val savePngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            queueExportCapture(
                format = "PNG",
                share = false,
                targetUri = uri,
                includeGrid = pendingSaveOptions.first,
                includeFooter = pendingSaveOptions.second
            )
        }
    }

    val pendingInsertResult by PreLabInsertBridge.pendingResult.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshImportableAssets()
        viewModel.consumePendingHandoff()
    }

    // Automatically place returned diagrams from MolSketch / LabSetup Insert mode
    LaunchedEffect(pendingInsertResult) {
        if (pendingInsertResult != null) {
            val consumed = PreLabInsertBridge.consumeResult() ?: return@LaunchedEffect
            val fallback = viewportCenterWorld()
            viewModel.applyInsertedDiagram(
                result = consumed,
                fallbackCenterX = fallback.x,
                fallbackCenterY = fallback.y
            )
            viewModel.refreshImportableAssets()
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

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

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
        containerColor = PreLabColors.PaperWhite,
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

                // Slim secondary editor bar with Grid, Snap, Zoom%, and Fit All
                Surface(
                    color = PreLabColors.SurfaceSubtle,
                    border = BorderStroke(0.5.dp, PreLabColors.BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniTogglePill(
                            label = if (uiState.showGrid) "Grid On" else "Grid Off",
                            icon = Icons.Outlined.GridOn,
                            active = uiState.showGrid,
                            testTag = "toggle_grid_pill",
                            onClick = { viewModel.toggleShowGrid() }
                        )
                        MiniTogglePill(
                            label = if (snapToGrid) "Snap On" else "Snap Off",
                            icon = Icons.Outlined.Grid4x4,
                            active = snapToGrid,
                            testTag = "toggle_snap_pill",
                            onClick = { snapToGrid = !snapToGrid }
                        )
                        MiniTogglePill(
                            label = "${(canvasScale * 100).roundToInt()}%",
                            icon = null,
                            active = kotlin.math.abs(canvasScale - 1f) > 0.02f,
                            testTag = "zoom_percent_pill",
                            onClick = {
                                val center = viewportCenterWorld()
                                canvasScale = 1f
                                canvasPanX = viewportWidthPx / 2f - center.x * basePxPerUnit
                                canvasPanY = viewportHeightPx / 2f - center.y * basePxPerUnit
                            }
                        )
                        MiniTogglePill(
                            label = "Fit All",
                            icon = Icons.Outlined.FitScreen,
                            active = false,
                            testTag = "fit_all_pill",
                            onClick = { fitAllContent() }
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
                            val center = viewportCenterWorld()
                            val offset = ((uiState.elements.size % 5) * 18f)
                            viewModel.addElement(
                                PreLabElement.SafetyBadgeElement(
                                    x = center.x - 120f + offset,
                                    y = center.y - 52f + offset,
                                    width = 240f,
                                    height = 104f,
                                    badgeType = badgeType
                                )
                            )
                            showSafetyStrip = false
                        }
                    )
                }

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
                                val center = viewportCenterWorld()
                                val offset = ((uiState.elements.size % 5) * 20f)
                                viewModel.addElement(
                                    PreLabElement.StepCardElement(
                                        x = center.x - 180f + offset,
                                        y = center.y - 76f + offset,
                                        width = 360f,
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
                                val center = viewportCenterWorld()
                                val offset = ((uiState.elements.size % 6) * 18f)
                                viewModel.addElement(
                                    PreLabElement.TextBoxElement(
                                        x = center.x - 140f + offset,
                                        y = center.y - 40f + offset,
                                        width = 280f,
                                        height = 80f,
                                        fontSizeSp = 14f,
                                        text = "Add reaction note..."
                                    )
                                )
                            }
                        )
                        DockActionButton(
                            icon = Icons.AutoMirrored.Outlined.ArrowRightAlt,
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
                                val center = viewportCenterWorld()
                                viewModel.addElement(
                                    PreLabElement.ReagentTableElement(
                                        x = center.x - 300f,
                                        y = center.y - 100f,
                                        width = 600f,
                                        height = 180f,
                                        columns = PreLabTableTemplates.REAGENTS.columns,
                                        rows = PreLabTableTemplates.REAGENTS.rows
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
                .background(PreLabColors.PaperWhite)
                .clipToBounds()
        ) {
            viewportWidthPx = constraints.maxWidth.toFloat()
            viewportHeightPx = constraints.maxHeight.toFloat()

            val effectiveScale = basePxPerUnit * canvasScale
            val originX = uiState.canvasBounds.left
            val originY = uiState.canvasBounds.top

            val sortedElements = remember(uiState.elements) {
                uiState.elements
                    .withIndex()
                    .sortedWith(compareBy<IndexedValue<PreLabElement>> { it.value.zIndex }.thenBy { it.index })
                    .map { it.value }
            }
            val selectedElement = remember(uiState.elements, uiState.selectedElementId) {
                uiState.elements.firstOrNull { it.id == uiState.selectedElementId }
            }
            val canBringForward = remember(uiState.elements, uiState.selectedElementId) {
                uiState.selectedElementId?.let { PreLabCanvasReducer.canBringForward(uiState.elements, it) } ?: false
            }
            val canSendBackward = remember(uiState.elements, uiState.selectedElementId) {
                uiState.selectedElementId?.let { PreLabCanvasReducer.canSendBackward(uiState.elements, it) } ?: false
            }

            // Latest states read inside the unmoving unified gesture controller
            val latestElements by rememberUpdatedState(sortedElements)
            val latestSelectedId by rememberUpdatedState(uiState.selectedElementId)
            val latestIsBenchMode by rememberUpdatedState(uiState.isBenchMode)
            val latestIsArrowMode by rememberUpdatedState(isArrowMode)
            val latestSnap by rememberUpdatedState(snapToGrid)
            val latestScale by rememberUpdatedState(canvasScale)
            val latestPanX by rememberUpdatedState(canvasPanX)
            val latestPanY by rememberUpdatedState(canvasPanY)
            val latestBasePx by rememberUpdatedState(basePxPerUnit)
            val latestViewConfig by rememberUpdatedState(viewConfig)
            val latestMeasuredSizes by rememberUpdatedState(measuredWorldSizes)
            val latestVm by rememberUpdatedState(viewModel)

            // 1. Seamless infinite viewport grid (scales and pans smoothly with zero paper border)
            if (uiState.showGrid) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stepPx = (PreLabCanvasDefaults.GRID_SIZE * effectiveScale).coerceAtLeast(10f)
                    val offsetX = ((canvasPanX % stepPx) + stepPx) % stepPx
                    val offsetY = ((canvasPanY % stepPx) + stepPx) % stepPx
                    val lineColor = PreLabColors.GridLine.copy(
                        alpha = (canvasScale * 1.15f).coerceIn(0.32f, 0.85f)
                    )
                    var x = offsetX
                    while (x < size.width) {
                        drawLine(
                            color = lineColor,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1f
                        )
                        x += stepPx
                    }
                    var y = offsetY
                    while (y < size.height) {
                        drawLine(
                            color = lineColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f
                        )
                        y += stepPx
                    }
                }
            }

            // 2. World-space scaled canvas layer (unbounded so arrows/cards never clip at viewport edge)
            val worldW = uiState.canvasBounds.width.dp
            val worldH = uiState.canvasBounds.height.dp
            Box(
                modifier = Modifier
                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                    .size(width = worldW, height = worldH)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = canvasScale
                        scaleY = canvasScale
                        translationX = canvasPanX + originX * effectiveScale
                        translationY = canvasPanY + originY * effectiveScale
                    }
            ) {
                // Strict ascending zIndex ordering across ALL cards, diagrams, tables, safety badges, AND arrows
                sortedElements.forEach { element ->
                    if (element is PreLabElement.ArrowConnectorElement) {
                        PreLabSingleArrowVisual(
                            arrow = element,
                            isSelected = !uiState.isBenchMode && !isArrowMode && element.id == uiState.selectedElementId,
                            originX = originX,
                            originY = originY,
                            basePxPerUnit = basePxPerUnit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        PreLabElementVisual(
                            element = element,
                            isSelected = !uiState.isBenchMode && !isArrowMode && element.id == uiState.selectedElementId,
                            canvasScale = canvasScale,
                            originX = originX,
                            originY = originY,
                            basePxPerUnit = basePxPerUnit,
                            onMeasuredWorldSize = { worldWidth, worldHeight ->
                                val prev = measuredWorldSizes[element.id]
                                if (prev == null ||
                                    kotlin.math.abs(prev.first - worldWidth) > 0.5f ||
                                    kotlin.math.abs(prev.second - worldHeight) > 0.5f
                                ) {
                                    measuredWorldSizes[element.id] = worldWidth to worldHeight
                                }
                            }
                        )
                    }
                }

                // Live arrow-draw preview strictly above all placed elements
                PreLabPreviewArrowLayer(
                    previewStart = arrowDragStart,
                    previewEnd = arrowDragCurrent,
                    originX = originX,
                    originY = originY,
                    basePxPerUnit = basePxPerUnit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // 3. Unmoving viewport gesture layer — eliminates Compose offset-feedback drag bugs forever
            val handleRadiusPx = with(density) { 26.dp.toPx() }
            val arrowSlopPx = with(density) { 24.dp.toPx() }
            val boxPadPx = with(density) { 6.dp.toPx() }
            val selectionPadPx = 0f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position

                            fun currEff(): Float = (latestBasePx * latestScale).coerceAtLeast(0.01f)
                            fun toWorld(screen: Offset): Offset {
                                val eff = currEff()
                                return Offset(
                                    x = (screen.x - latestPanX) / eff,
                                    y = (screen.y - latestPanY) / eff
                                )
                            }
                            fun toScreen(worldX: Float, worldY: Float): Offset {
                                val eff = currEff()
                                return Offset(
                                    x = latestPanX + worldX * eff,
                                    y = latestPanY + worldY * eff
                                )
                            }

                            val downWorld = toWorld(downPos)
                            val elementsSnap = latestElements
                            val selectedSnap = elementsSnap.firstOrNull { it.id == latestSelectedId }
                            val benchMode = latestIsBenchMode
                            val arrowMode = latestIsArrowMode

                            val target: PreLabDragTarget = when {
                                arrowMode && !benchMode -> PreLabDragTarget.NewArrow
                                !benchMode && selectedSnap != null -> {
                                    val handleHit = hitTestSelectedHandles(
                                        selected = selectedSnap,
                                        screenPos = downPos,
                                        measuredWorldSize = latestMeasuredSizes[selectedSnap.id],
                                        handleRadiusPx = handleRadiusPx,
                                        selectionPadPx = selectionPadPx,
                                        toScreen = ::toScreen
                                    )
                                    handleHit ?: hitTestTopmostElement(
                                        elements = elementsSnap,
                                        worldPos = downWorld,
                                        measuredSizes = latestMeasuredSizes,
                                        arrowSlopWorld = arrowSlopPx / currEff(),
                                        boxPadWorld = boxPadPx / currEff()
                                    )?.let { PreLabDragTarget.MoveItem(it.id) }
                                        ?: PreLabDragTarget.PanBackground
                                }
                                else -> {
                                    if (benchMode) {
                                        PreLabDragTarget.PanBackground
                                    } else {
                                        hitTestTopmostElement(
                                            elements = elementsSnap,
                                            worldPos = downWorld,
                                            measuredSizes = latestMeasuredSizes,
                                            arrowSlopWorld = arrowSlopPx / currEff(),
                                            boxPadWorld = boxPadPx / currEff()
                                        )?.let { PreLabDragTarget.MoveItem(it.id) }
                                            ?: PreLabDragTarget.PanBackground
                                    }
                                }
                            }

                            var totalDragPx = 0f
                            var movedBeyondSlop = false
                            var startedGesture = false
                            var inMultiTouch = false
                            var arrowStartWorld: Offset? = null
                            var arrowEndWorld: Offset? = null
                            val slop = latestViewConfig.touchSlop

                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break

                                if (pressedCount >= 2) {
                                    if (startedGesture) {
                                        val finishedId = target.elementIdOrNull()
                                        if (finishedId != null) {
                                            latestVm.finishGesture(finishedId, latestSnap)
                                        }
                                        startedGesture = false
                                    }
                                    arrowDragStart = null
                                    arrowDragCurrent = null
                                    arrowStartWorld = null
                                    arrowEndWorld = null
                                    inMultiTouch = true

                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    val oldScale = latestScale
                                    val newScale = (oldScale * zoom).coerceIn(MIN_CANVAS_ZOOM, MAX_CANVAS_ZOOM)
                                    val ratio = newScale / oldScale
                                    if (centroid != Offset.Unspecified) {
                                        canvasPanX = centroid.x - (centroid.x - canvasPanX) * ratio + pan.x
                                        canvasPanY = centroid.y - (centroid.y - canvasPanY) * ratio + pan.y
                                    } else {
                                        canvasPanX += pan.x
                                        canvasPanY += pan.y
                                    }
                                    canvasScale = newScale
                                    event.changes.forEach { it.consume() }
                                } else if (!inMultiTouch) {
                                    val change = event.changes.first()
                                    val delta = change.position - change.previousPosition
                                    if (delta == Offset.Zero) continue

                                    totalDragPx += delta.getDistance()
                                    if (!movedBeyondSlop && totalDragPx > slop) {
                                        movedBeyondSlop = true
                                    }

                                    if (movedBeyondSlop) {
                                        change.consume()
                                        val eff = currEff()
                                        val dxW = delta.x / eff
                                        val dyW = delta.y / eff

                                        when (target) {
                                            PreLabDragTarget.PanBackground -> {
                                                canvasPanX += delta.x
                                                canvasPanY += delta.y
                                            }
                                            PreLabDragTarget.NewArrow -> {
                                                if (arrowStartWorld == null) {
                                                    arrowStartWorld = downWorld
                                                    arrowDragStart = downWorld
                                                }
                                                val currWorld = toWorld(change.position)
                                                arrowEndWorld = currWorld
                                                arrowDragCurrent = currWorld
                                            }
                                            is PreLabDragTarget.MoveItem -> {
                                                if (!startedGesture) {
                                                    latestVm.beginGesture(target.id)
                                                    startedGesture = true
                                                }
                                                latestVm.moveItemBy(target.id, dxW, dyW)
                                            }
                                            is PreLabDragTarget.ResizeBox -> {
                                                if (!startedGesture) {
                                                    latestVm.beginGesture(target.id)
                                                    startedGesture = true
                                                }
                                                latestVm.resizeItemBy(target.id, dxW, dyW)
                                            }
                                            is PreLabDragTarget.ArrowStart -> {
                                                if (!startedGesture) {
                                                    latestVm.beginGesture(target.id)
                                                    startedGesture = true
                                                }
                                                latestVm.moveArrowStartBy(target.id, dxW, dyW)
                                            }
                                            is PreLabDragTarget.ArrowEnd -> {
                                                if (!startedGesture) {
                                                    latestVm.beginGesture(target.id)
                                                    startedGesture = true
                                                }
                                                latestVm.moveArrowEndBy(target.id, dxW, dyW)
                                            }
                                            is PreLabDragTarget.ArrowControl -> {
                                                if (!startedGesture) {
                                                    latestVm.beginGesture(target.id)
                                                    startedGesture = true
                                                }
                                                latestVm.moveArrowControlBy(target.id, dxW, dyW)
                                            }
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })

                            // Pointer up / gesture completion
                            when {
                                target == PreLabDragTarget.NewArrow && !inMultiTouch -> {
                                    val s = arrowStartWorld
                                    val e = arrowEndWorld
                                    if (s != null && e != null && hypot(e.x - s.x, e.y - s.y) > 24f) {
                                        latestVm.addElement(
                                            PreLabElement.ArrowConnectorElement(
                                                startX = s.x,
                                                startY = s.y,
                                                endX = e.x,
                                                endY = e.y,
                                                label = "",
                                                arrowStyle = ArrowStyle.STRAIGHT
                                            )
                                        )
                                        isArrowMode = false
                                    }
                                    arrowDragStart = null
                                    arrowDragCurrent = null
                                }
                                startedGesture -> {
                                    val finishedId = target.elementIdOrNull()
                                    if (finishedId != null) {
                                        latestVm.finishGesture(finishedId, latestSnap)
                                    }
                                }
                                !movedBeyondSlop && !inMultiTouch -> {
                                    // Clean single tap
                                    val tapped = hitTestTopmostElement(
                                        elements = elementsSnap,
                                        worldPos = downWorld,
                                        measuredSizes = latestMeasuredSizes,
                                        arrowSlopWorld = arrowSlopPx / currEff(),
                                        boxPadWorld = boxPadPx / currEff()
                                    )
                                    if (benchMode) {
                                        if (tapped is PreLabElement.StepCardElement) {
                                            latestVm.toggleStepChecked(tapped.id)
                                        }
                                    } else {
                                        latestVm.selectElement(tapped?.id)
                                    }
                                }
                            }
                        }
                    }
            )

            // 4. Tight zoom-aware screen-space Edit / Delete / Resize & Arrow handles
            if (!uiState.isBenchMode && !isArrowMode) {
                val measuredSelSize = selectedElement?.let { measuredWorldSizes[it.id] }
                PreLabSelectionOverlay(
                    selectedElement = selectedElement,
                    measuredWorldWidth = measuredSelSize?.first,
                    measuredWorldHeight = measuredSelSize?.second,
                    effectiveScale = effectiveScale,
                    basePxPerUnit = basePxPerUnit,
                    canvasPanX = canvasPanX,
                    canvasPanY = canvasPanY,
                    onEdit = { editingElement = it },
                    onDelete = { viewModel.deleteElement(it) }
                )
            }

            // 5. Floating Arrange context pill (Layers / Bring Front / Forward / Backward / Send Back)
            AnimatedVisibility(
                visible = selectedElement != null && !uiState.isBenchMode && !isArrowMode,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp, start = 16.dp, end = 16.dp)
            ) {
                selectedElement?.let { sel ->
                    PreLabArrangeContextBar(
                        selectedElement = sel,
                        canBringForward = canBringForward,
                        canSendBackward = canSendBackward,
                        onBringToFront = { viewModel.bringToFront(sel.id) },
                        onBringForward = { viewModel.bringForward(sel.id) },
                        onSendBackward = { viewModel.sendBackward(sel.id) },
                        onSendToBack = { viewModel.sendToBack(sel.id) },
                        onEdit = { editingElement = sel },
                        onDelete = { viewModel.deleteElement(sel.id) }
                    )
                }
            }

            // 6. Floating Arrow-Connect instruction banner (unclipped on narrow phones)
            AnimatedVisibility(
                visible = isArrowMode,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = PreLabColors.Purple,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Drag between two points to draw an arrow",
                            color = PreLabColors.PaperWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(onClick = { isArrowMode = false }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Cancel arrow mode",
                                tint = PreLabColors.PaperWhite,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

        // Attached high-res 1:1 WYSIWYG export capture layer hidden behind an opaque progress scrim
        // (never alpha = 0f so Compose draws every vector border, shadow, arrow, and glyph at full sharpness).
        pendingExportCapture?.let { req ->
            val exportLayer = rememberGraphicsLayer()
            val captureDensity = remember(req.captureScale, density.fontScale) {
                Density(density = req.captureScale, fontScale = density.fontScale)
            }

            Box(modifier = Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalDensity provides captureDensity) {
                    PreLabExportScene(
                        sheetTitle = req.title,
                        elements = req.elements,
                        originX = req.originX,
                        originY = req.originY,
                        sceneWorldWidth = req.worldW,
                        sceneWorldHeight = req.worldH,
                        footerHeightWorld = req.footerWorldH,
                        basePxPerUnit = req.captureScale,
                        includeGrid = req.includeGrid,
                        includeFooter = req.includeFooter,
                        modifier = Modifier
                            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                            .drawWithContent {
                                exportLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(exportLayer)
                            }
                    )
                }

                // Opaque scrim shown briefly while recording the high-res snapshot
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PreLabColors.PaperWhite.copy(alpha = 0.98f))
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = PreLabColors.Purple)
                        Text(
                            text = "Rendering high-res ${req.format}...",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = PreLabColors.SlateDark
                            )
                        )
                    }
                }
            }

            LaunchedEffect(req) {
                // Allow layout + two full draw frames so images and wrapped text settle before capture
                withFrameNanos { }
                withFrameNanos { }
                val captureResult = runCatching {
                    val rawBitmap = exportLayer.toImageBitmap().asAndroidBitmap()
                    if (rawBitmap.config == Bitmap.Config.HARDWARE || rawBitmap.config != Bitmap.Config.ARGB_8888) {
                        rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            ?: error("Failed to copy captured image to software bitmap.")
                    } else {
                        rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            ?: rawBitmap
                    }
                }
                pendingExportCapture = null
                captureResult.fold(
                    onSuccess = { bitmap ->
                        when {
                            req.format == "PNG" && req.share -> viewModel.shareCapturedPng(bitmap)
                            req.format == "PDF" && req.share -> viewModel.shareCapturedPdf(bitmap)
                            req.format == "PNG" && req.targetUri != null ->
                                viewModel.exportCapturedPngToUri(req.targetUri, bitmap)
                            req.format == "PDF" && req.targetUri != null ->
                                viewModel.exportCapturedPdfToUri(req.targetUri, bitmap)
                            else -> {
                                if (!bitmap.isRecycled) bitmap.recycle()
                                viewModel.reportExportError("Export destination unavailable.")
                            }
                        }
                    },
                    onFailure = { error ->
                        viewModel.reportExportError(error.message ?: "Failed to render high-res export.")
                    }
                )
            }
        }
    }

    if (showImportSheet) {
        PreLabImportBottomSheet(
            molSketchProjects = uiState.molSketchProjects,
            labSetupAssets = uiState.labSetupAssets,
            onDrawNewInMolSketch = {
                val center = viewportCenterWorld()
                PreLabInsertBridge.prepareReturnContext(uiState.currentSheetId, center.x, center.y)
                viewModel.saveCurrentSheetNow(showToast = false) {
                    onDrawInMolSketch?.invoke()
                }
            },
            onBuildNewInLabSetup = {
                val center = viewportCenterWorld()
                PreLabInsertBridge.prepareReturnContext(uiState.currentSheetId, center.x, center.y)
                viewModel.saveCurrentSheetNow(showToast = false) {
                    onBuildInLabSetup?.invoke()
                }
            },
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
            includeGrid = exportIncludeGrid,
            includeFooter = exportIncludeFooter,
            onToggleIncludeGrid = { exportIncludeGrid = it },
            onToggleIncludeFooter = { exportIncludeFooter = it },
            onSavePng = { incGrid, incFooter ->
                pendingSaveOptions = incGrid to incFooter
                savePngLauncher.launch(PreLabExporter.suggestedFileName(uiState.title, "png"))
            },
            onSharePng = { incGrid, incFooter ->
                queueExportCapture(
                    format = "PNG",
                    share = true,
                    targetUri = null,
                    includeGrid = incGrid,
                    includeFooter = incFooter
                )
            },
            onSavePdf = { incGrid, incFooter ->
                pendingSaveOptions = incGrid to incFooter
                savePdfLauncher.launch(PreLabExporter.suggestedFileName(uiState.title, "pdf"))
            },
            onSharePdf = { incGrid, incFooter ->
                queueExportCapture(
                    format = "PDF",
                    share = true,
                    targetUri = null,
                    includeGrid = incGrid,
                    includeFooter = incFooter
                )
            },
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

private fun buildPendingExportCapture(
    format: String,
    share: Boolean,
    targetUri: Uri?,
    includeGrid: Boolean,
    includeFooter: Boolean,
    elements: List<PreLabElement>,
    title: String,
    measuredSizes: Map<String, Pair<Float, Float>>
): PendingExportCapture {
    val margin = EXPORT_MARGIN_WORLD
    val footerWorldH = EXPORT_FOOTER_HEIGHT_WORLD
    if (elements.isEmpty()) {
        val worldW = 420f
        val worldH = 300f
        val totalH = worldH + if (includeFooter) footerWorldH else 0f
        val scale = minOf(EXPORT_TARGET_SCALE, EXPORT_MAX_DIMENSION_PX / worldW, EXPORT_MAX_DIMENSION_PX / totalH)
            .coerceAtLeast(1.0f)
        return PendingExportCapture(
            format = format,
            share = share,
            targetUri = targetUri,
            includeGrid = includeGrid,
            includeFooter = includeFooter,
            elements = elements,
            title = title,
            originX = 0f,
            originY = 0f,
            worldW = worldW,
            worldH = worldH,
            footerWorldH = footerWorldH,
            captureScale = scale
        )
    }

    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY

    elements.forEach { el ->
        when (el) {
            is PreLabElement.ArrowConnectorElement -> {
                minX = min(minX, min(el.startX, el.endX))
                minY = min(minY, min(el.startY, el.endY))
                maxX = max(maxX, max(el.startX, el.endX))
                maxY = max(maxY, max(el.startY, el.endY))
                if (el.arrowStyle == ArrowStyle.CURVED) {
                    val (cx, cy) = el.resolvedControlPoint()
                    minX = min(minX, cx)
                    minY = min(minY, cy)
                    maxX = max(maxX, cx)
                    maxY = max(maxY, cy)
                }
                if (el.label.isNotBlank()) {
                    val (mx, my) = el.shaftMidpoint()
                    val (nx, ny) = el.labelNormal()
                    val lx = mx + nx * 20f
                    val ly = my + ny * 20f
                    minX = min(minX, lx - 64f)
                    maxX = max(maxX, lx + 64f)
                    minY = min(minY, ly - 24f)
                    maxY = max(maxY, ly + 24f)
                }
            }
            is PreLabElement.ImageElement -> {
                minX = min(minX, el.x)
                minY = min(minY, el.y)
                maxX = max(maxX, el.x + el.width)
                maxY = max(maxY, el.y + el.height)
            }
            else -> {
                val measured = measuredSizes[el.id]
                val effW = measured?.first ?: when (el) {
                    is PreLabElement.ReagentTableElement -> el.effectiveWidth()
                    else -> el.width
                }
                val effH = measured?.second ?: el.height
                minX = min(minX, el.x)
                minY = min(minY, el.y)
                maxX = max(maxX, el.x + effW)
                maxY = max(maxY, el.y + effH)
            }
        }
    }

    val originX = minX - margin
    val originY = minY - margin
    val worldW = ((maxX - minX) + margin * 2f).coerceAtLeast(360f)
    val worldH = ((maxY - minY) + margin * 2f).coerceAtLeast(240f)
    val totalWorldH = worldH + if (includeFooter) footerWorldH else 0f
    val captureScale = minOf(
        EXPORT_TARGET_SCALE,
        EXPORT_MAX_DIMENSION_PX / worldW,
        EXPORT_MAX_DIMENSION_PX / totalWorldH
    ).coerceAtLeast(1.0f)

    return PendingExportCapture(
        format = format,
        share = share,
        targetUri = targetUri,
        includeGrid = includeGrid,
        includeFooter = includeFooter,
        elements = elements,
        title = title,
        originX = originX,
        originY = originY,
        worldW = worldW,
        worldH = worldH,
        footerWorldH = footerWorldH,
        captureScale = captureScale
    )
}

private fun PreLabDragTarget.elementIdOrNull(): String? = when (this) {
    is PreLabDragTarget.MoveItem -> id
    is PreLabDragTarget.ResizeBox -> id
    is PreLabDragTarget.ArrowStart -> id
    is PreLabDragTarget.ArrowEnd -> id
    is PreLabDragTarget.ArrowControl -> id
    PreLabDragTarget.PanBackground, PreLabDragTarget.NewArrow -> null
}

private fun hitTestSelectedHandles(
    selected: PreLabElement,
    screenPos: Offset,
    measuredWorldSize: Pair<Float, Float>?,
    handleRadiusPx: Float,
    selectionPadPx: Float,
    toScreen: (Float, Float) -> Offset
): PreLabDragTarget? {
    fun near(a: Offset, b: Offset): Boolean = hypot(a.x - b.x, a.y - b.y) <= handleRadiusPx

    return if (selected is PreLabElement.ArrowConnectorElement) {
        val startScreen = toScreen(selected.startX, selected.startY)
        val endScreen = toScreen(selected.endX, selected.endY)
        when {
            near(screenPos, endScreen) -> PreLabDragTarget.ArrowEnd(selected.id)
            near(screenPos, startScreen) -> PreLabDragTarget.ArrowStart(selected.id)
            selected.arrowStyle == ArrowStyle.CURVED -> {
                val (cx, cy) = selected.resolvedControlPoint()
                if (near(screenPos, toScreen(cx, cy))) PreLabDragTarget.ArrowControl(selected.id) else null
            }
            else -> null
        }
    } else {
        val effW = measuredWorldSize?.first ?: when (selected) {
            is PreLabElement.ReagentTableElement -> selected.effectiveWidth()
            else -> selected.width
        }
        val effH = measuredWorldSize?.second ?: selected.height
        val corner = toScreen(selected.x + effW, selected.y + effH) + Offset(selectionPadPx, selectionPadPx)
        if (near(screenPos, corner)) PreLabDragTarget.ResizeBox(selected.id) else null
    }
}

private fun hitTestTopmostElement(
    elements: List<PreLabElement>,
    worldPos: Offset,
    measuredSizes: Map<String, Pair<Float, Float>>,
    arrowSlopWorld: Float,
    boxPadWorld: Float
): PreLabElement? {
    for (i in elements.lastIndex downTo 0) {
        val el = elements[i]
        if (el is PreLabElement.ArrowConnectorElement) {
            if (distanceToArrowWorld(worldPos, el) <= arrowSlopWorld) return el
        } else {
            val measured = measuredSizes[el.id]
            val effW = measured?.first ?: when (el) {
                is PreLabElement.ReagentTableElement -> el.effectiveWidth()
                else -> el.width
            }
            val effH = measured?.second ?: el.height
            val insideX = worldPos.x >= el.x - boxPadWorld && worldPos.x <= el.x + effW + boxPadWorld
            val insideY = worldPos.y >= el.y - boxPadWorld && worldPos.y <= el.y + effH + boxPadWorld
            if (insideX && insideY) return el
        }
    }
    return null
}

@Composable
private fun MiniTogglePill(
    label: String,
    icon: ImageVector?,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (active) PreLabColors.PurpleSoft else PreLabColors.PaperWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) PreLabColors.PurpleBorder else PreLabColors.BorderSubtle
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                fontSize = 11.5.sp,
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
            .minimumInteractiveComponentSize()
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
