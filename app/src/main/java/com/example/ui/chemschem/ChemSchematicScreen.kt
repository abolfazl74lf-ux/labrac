package com.example.ui.chemschem

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.model.CanvasObject
import com.example.model.ChemicalTool
import com.example.model.DrawnPath
import com.example.model.LabItem
import com.example.model.Sticker
import com.example.model.ToolCategory
import com.example.ui.calculators.structure.ChemicalEditorScreen
import com.example.ui.prelab.bridge.PreLabAssetBridge
import com.example.util.BitmapUtils
import com.example.util.EraserUtils
import com.example.util.SchematicExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID


data class ImportedMolecule(
    val bitmap: ImageBitmap,
    var offset: Offset,
    override var scale: Float = 1f,
    override var rotation: Float = 0f,
    override val id: String = UUID.randomUUID().toString(),
    override var alpha: Float = 1f,
    override var isFlippedHorizontally: Boolean = false
) : CanvasObject {
    override val x: Float get() = offset.x
    override val y: Float get() = offset.y

    fun toSticker(): LabItem = Sticker.fromImportedMolecule(
        bitmap = bitmap,
        x = offset.x,
        y = offset.y,
        id = id,
        scale = scale,
        rotation = rotation,
        alpha = alpha,
        isFlippedHorizontally = isFlippedHorizontally
    )
}

fun hitTestMolecule(touch: Offset, mol: ImportedMolecule): Boolean {
    val boundingBox = Rect(
        mol.offset,
        Size(mol.bitmap.width * mol.scale, mol.bitmap.height * mol.scale)
    )
    return boundingBox.contains(touch)
}

@Composable
fun LabSetupScreen(
    onBack: (() -> Unit)? = null,
    onInsertToPreLab: ((imageFilePath: String, label: String) -> Unit)? = null
) {
    ChemSchematicScreen(onBack = onBack, onInsertToPreLab = onInsertToPreLab)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChemSchematicScreen(
    onBack: (() -> Unit)? = null,
    onInsertToPreLab: ((imageFilePath: String, label: String) -> Unit)? = null
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val snackbarHostState = remember { SnackbarHostState() }

    val canvasDimensionDp: Dp = 2000.dp
    val canvasDimensionPx: Float = with(density) { canvasDimensionDp.toPx() }

    var canvasScale by remember { mutableFloatStateOf(1f) }
    var canvasOffsetX by remember { mutableFloatStateOf(0f) }
    var canvasOffsetY by remember { mutableFloatStateOf(0f) }

    var viewportWidth by remember { mutableFloatStateOf(0f) }
    var viewportHeight by remember { mutableFloatStateOf(0f) }

    var hasCenteredInitialCanvas by remember { mutableStateOf(false) }
    LaunchedEffect(viewportWidth, viewportHeight) {
        if (!hasCenteredInitialCanvas && viewportWidth > 0f && viewportHeight > 0f) {
            canvasOffsetX = (viewportWidth - canvasDimensionPx) / 2f
            canvasOffsetY = (viewportHeight - canvasDimensionPx) / 2f
            hasCenteredInitialCanvas = true
        }
    }

    val stickers = remember { mutableStateListOf<LabItem>() }
    val vectorArrows = remember { mutableStateListOf<VectorArrow>() }
    var activeArrowTool by remember { mutableStateOf<ArrowType?>(null) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragCurrent by remember { mutableStateOf<Offset?>(null) }
    val manualArrowPoints = remember { mutableStateListOf<Offset>() }
    var selectedVectorArrowId by remember { mutableStateOf<String?>(null) }
    var showChemicalEditor by remember { mutableStateOf(false) }

    var selectedStickerId by remember { mutableStateOf<String?>(null) }
    var showGrid by remember { mutableStateOf(true) }
    var selectedCategory by remember { mutableStateOf(ToolCategory.FLASKS) }
    var searchQuery by remember { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }

    var isDrawingMode by remember { mutableStateOf(false) }
    var drawingColor by remember { mutableStateOf(Color(0xFF0F172A)) }
    var drawingStrokeWidth by remember { mutableFloatStateOf(6f) }
    val drawnPaths = remember { mutableStateListOf<DrawnPath>() }
    var activeDrawingStroke by remember { mutableStateOf<DrawnPath?>(null) }

    var isEraserMode by remember { mutableStateOf(false) }
    var eraserTouchPosition by remember { mutableStateOf<Offset?>(null) }

    data class SchematicSnapshot(
        val stickers: List<LabItem>,
        val drawnPaths: List<DrawnPath>,
        val arrows: List<VectorArrow> = emptyList()
    )

    val history = remember {
        mutableStateListOf(SchematicSnapshot(emptyList(), emptyList(), emptyList()))
    }
    var historyIndex by remember { mutableIntStateOf(0) }
    val canUndo = historyIndex > 0
    val canRedo = historyIndex < history.lastIndex

    fun deepCopyStickers(list: List<LabItem>): List<LabItem> = list.map { it.copy() }
    fun deepCopyPaths(list: List<DrawnPath>): List<DrawnPath> = list.map { it.copy(points = it.points.toList()) }
    fun deepCopyArrows(list: List<VectorArrow>): List<VectorArrow> = list.map { it.copy(controlPoints = it.controlPoints.toList()) }

    val saveState: () -> Unit = {
        while (history.size > historyIndex + 1) {
            history.removeAt(history.lastIndex)
        }
        history.add(
            SchematicSnapshot(
                stickers = deepCopyStickers(stickers),
                drawnPaths = deepCopyPaths(drawnPaths),
                arrows = deepCopyArrows(vectorArrows)
            )
        )
        historyIndex = history.lastIndex
    }

    val undo: () -> Unit = {
        if (historyIndex > 0) {
            historyIndex--
            val pastState = history[historyIndex]
            stickers.clear()
            stickers.addAll(deepCopyStickers(pastState.stickers))
            drawnPaths.clear()
            drawnPaths.addAll(deepCopyPaths(pastState.drawnPaths))
            vectorArrows.clear()
            vectorArrows.addAll(deepCopyArrows(pastState.arrows))
            if (selectedStickerId != null && stickers.none { it.id == selectedStickerId }) {
                selectedStickerId = null
            }
            if (selectedVectorArrowId != null && vectorArrows.none { it.id == selectedVectorArrowId }) {
                selectedVectorArrowId = null
            }
            manualArrowPoints.clear()
        }
    }

    val redo: () -> Unit = {
        if (historyIndex < history.lastIndex) {
            historyIndex++
            val futureState = history[historyIndex]
            stickers.clear()
            stickers.addAll(deepCopyStickers(futureState.stickers))
            drawnPaths.clear()
            drawnPaths.addAll(deepCopyPaths(futureState.drawnPaths))
            vectorArrows.clear()
            vectorArrows.addAll(deepCopyArrows(futureState.arrows))
            if (selectedStickerId != null && stickers.none { it.id == selectedStickerId }) {
                selectedStickerId = null
            }
            if (selectedVectorArrowId != null && vectorArrows.none { it.id == selectedVectorArrowId }) {
                selectedVectorArrowId = null
            }
            manualArrowPoints.clear()
        }
    }

    var editingTextSticker by remember { mutableStateOf<LabItem?>(null) }
    var isAddingNewFormula by remember { mutableStateOf(false) }

    val sendStickerBackward: (String) -> Unit = { id ->
        val index = stickers.indexOfFirst { it.id == id }
        if (index > 0) {
            val item = stickers.removeAt(index)
            stickers.add(index - 1, item)
            saveState()
        }
    }

    val bringStickerForward: (String) -> Unit = { id ->
        val index = stickers.indexOfFirst { it.id == id }
        if (index in 0 until stickers.lastIndex) {
            val item = stickers.removeAt(index)
            stickers.add(index + 1, item)
            saveState()
        }
    }

    val sendStickerToBack: (String) -> Unit = { id ->
        val index = stickers.indexOfFirst { it.id == id }
        if (index > 0) {
            val item = stickers.removeAt(index)
            stickers.add(0, item)
            saveState()
        }
    }

    val bringStickerToFront: (String) -> Unit = { id ->
        val index = stickers.indexOfFirst { it.id == id }
        if (index in 0 until stickers.lastIndex) {
            val item = stickers.removeAt(index)
            stickers.add(item)
            saveState()
        }
    }

    val duplicateSticker: (LabItem) -> Unit = { sticker ->
        val clone = sticker.copy(
            id = UUID.randomUUID().toString(),
            x = sticker.x + 40f,
            y = sticker.y + 40f
        )
        stickers.add(clone)
        selectedStickerId = clone.id
        saveState()
    }

    val deleteSticker: (String) -> Unit = { id ->
        val index = stickers.indexOfFirst { it.id == id }
        if (index >= 0) {
            stickers.removeAt(index)
            if (selectedStickerId == id) {
                selectedStickerId = null
            }
            saveState()
        }
    }

    val updateStickerAlpha: (String, Float) -> Unit = { id, newAlpha ->
        val index = stickers.indexOfFirst { it.id == id }
        if (index >= 0) {
            stickers[index] = stickers[index].copy(alpha = newAlpha.coerceIn(0.05f, 1f))
        }
    }

    val flipStickerHorizontal: (String) -> Unit = { id ->
        val index = stickers.indexOfFirst { it.id == id }
        if (index >= 0) {
            stickers[index] = stickers[index].copy(isFlippedHorizontally = !stickers[index].isFlippedHorizontally)
            saveState()
        }
    }

    val performSaveToGallery: () -> Unit = {
        selectedStickerId = null
        selectedVectorArrowId = null
        if (stickers.isEmpty() && drawnPaths.isEmpty() && vectorArrows.isEmpty()) {
            Toast.makeText(context, "Canvas is empty. Add some tools or drawings first!", Toast.LENGTH_SHORT).show()
        } else {
            scope.launch {
                val currentStickers = stickers.toList()
                val currentDrawnPaths = drawnPaths.toList()
                val currentVectorArrows = vectorArrows.toList()
                val result = withContext(Dispatchers.IO) {
                    val bitmap = SchematicExporter.exportHighResSchematic(
                        stickers = currentStickers,
                        context = context,
                        drawnPaths = currentDrawnPaths,
                        vectorArrows = currentVectorArrows
                    ) ?: return@withContext Result.failure(IllegalStateException("No items to export"))
                    SchematicExporter.saveBitmapToGallery(context, bitmap)
                }
                result.onSuccess { uri ->
                    val snackbarResult = snackbarHostState.showSnackbar(
                        message = "High-resolution schematic saved to Gallery (Pictures/ChemSchem)!",
                        actionLabel = "View",
                        duration = SnackbarDuration.Long
                    )
                    if (snackbarResult == SnackbarResult.ActionPerformed) {
                        SchematicExporter.openSavedImage(context, uri)
                    }
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(
                        message = "Failed to save: ${err.localizedMessage ?: "Unknown error"}",
                        duration = SnackbarDuration.Short
                    )
                }
            }
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            performSaveToGallery()
        } else {
            Toast.makeText(context, "Storage permission is required to save images", Toast.LENGTH_SHORT).show()
        }
    }

    val triggerSave = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            performSaveToGallery()
        } else {
            val permissionCheck = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
            if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
                performSaveToGallery()
            } else {
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }

    val addStickerAtCenter: (ChemicalTool, String) -> Unit = { tool, customText ->
        val screenCenterX = if (viewportWidth > 0f) viewportWidth / 2f else canvasDimensionPx / 2f
        val screenCenterY = if (viewportHeight > 0f) viewportHeight / 2f else canvasDimensionPx / 2f

        val spawnCanvasCenterX = (screenCenterX - canvasOffsetX) / canvasScale
        val spawnCanvasCenterY = (screenCenterY - canvasOffsetY) / canvasScale

        val baseSizeDp = 120.dp
        val (toolWidthDpFloat, toolHeightDpFloat) = BitmapUtils.getToolDimensionsDp(context, tool, baseSizeDp.value, customText)
        val initialWidthPx = with(density) { toolWidthDpFloat.dp.toPx() }
        val initialHeightPx = with(density) { toolHeightDpFloat.dp.toPx() }

        val spawnX = spawnCanvasCenterX - (initialWidthPx / 2f)
        val spawnY = spawnCanvasCenterY - (initialHeightPx / 2f)

        val newSticker = Sticker(
            id = UUID.randomUUID().toString(),
            tool = tool,
            x = spawnX,
            y = spawnY,
            customText = customText
        )
        isDrawingMode = false
        isEraserMode = false
        activeArrowTool = null
        manualArrowPoints.clear()
        selectedVectorArrowId = null
        stickers.add(newSticker)
        selectedStickerId = newSticker.id
        saveState()
    }

    // Bridge to 2D Chemical Structure Editor — inserts molecule as a unified LabItem (Sticker)
    if (showChemicalEditor) {
        BackHandler {
            showChemicalEditor = false
        }
        ChemicalEditorScreen(
            onMoleculeExported = { exportedBitmap ->
                val screenCenterX = if (viewportWidth > 0f) viewportWidth / 2f else canvasDimensionPx / 2f
                val screenCenterY = if (viewportHeight > 0f) viewportHeight / 2f else canvasDimensionPx / 2f
                val spawnCanvasCenterX = (screenCenterX - canvasOffsetX) / canvasScale
                val spawnCanvasCenterY = (screenCenterY - canvasOffsetY) / canvasScale

                val (molWidthDp, molHeightDp) = BitmapUtils.getToolDimensionsDp(
                    context = context,
                    tool = ChemicalTool.ImportedMoleculeTool,
                    baseSizeDp = 120f,
                    customBitmap = exportedBitmap
                )
                val initialWidthPx = with(density) { molWidthDp.dp.toPx() }
                val initialHeightPx = with(density) { molHeightDp.dp.toPx() }

                val spawnX = spawnCanvasCenterX - (initialWidthPx / 2f)
                val spawnY = spawnCanvasCenterY - (initialHeightPx / 2f)

                val moleculeItem = ImportedMolecule(
                    bitmap = exportedBitmap,
                    offset = Offset(spawnX, spawnY)
                ).toSticker()

                isDrawingMode = false
                isEraserMode = false
                activeArrowTool = null
                manualArrowPoints.clear()
                selectedVectorArrowId = null
                stickers.add(moleculeItem)
                selectedStickerId = moleculeItem.id
                saveState()
                showChemicalEditor = false
            },
            onBack = {
                showChemicalEditor = false
            }
        )
        return
    }

    var isInsertingToPreLab by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "LabSetup",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (onInsertToPreLab != null) {
                            Text(
                                text = "Build for Pre-Lab",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("chemschem_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                },
                actions = {
                    if (onInsertToPreLab != null) {
                        val hasContent = stickers.isNotEmpty() || drawnPaths.isNotEmpty() || vectorArrows.isNotEmpty()
                        Button(
                            onClick = {
                                if (!hasContent || isInsertingToPreLab) return@Button
                                isInsertingToPreLab = true
                                selectedStickerId = null
                                selectedVectorArrowId = null
                                val currentStickers = stickers.toList()
                                val currentDrawnPaths = drawnPaths.toList()
                                val currentVectorArrows = vectorArrows.toList()
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        val bitmap = SchematicExporter.exportHighResSchematic(
                                            stickers = currentStickers,
                                            context = context,
                                            drawnPaths = currentDrawnPaths,
                                            vectorArrows = currentVectorArrows
                                        ) ?: return@withContext Result.failure<String>(
                                            IllegalStateException("Canvas is empty. Add apparatus first.")
                                        )
                                        try {
                                            val pngResult = PreLabAssetBridge.saveBitmapAsPreLabAssetPng(context, bitmap)
                                            // Also store a reusable copy inside LabSetup's saved library
                                            runCatching {
                                                PreLabAssetBridge.saveLabSetupBitmapToLibrary(
                                                    context = context,
                                                    bitmap = bitmap,
                                                    name = "Apparatus Setup"
                                                )
                                            }
                                            pngResult
                                        } finally {
                                            if (!bitmap.isRecycled) bitmap.recycle()
                                        }
                                    }
                                    isInsertingToPreLab = false
                                    result.onSuccess { path ->
                                        onInsertToPreLab(path, "Apparatus Setup")
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar(
                                            message = err.message ?: "Failed to export apparatus.",
                                            duration = SnackbarDuration.Short
                                        )
                                    }
                                }
                            },
                            enabled = hasContent && !isInsertingToPreLab,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF6D28D9),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("labsetup_insert_prelab_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isInsertingToPreLab) "Saving…" else "Insert into Pre-Lab",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    // TODO: Connect audio guide for LabSetup
                                },
                                modifier = Modifier.testTag("labsetup_audio_guide_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.HelpOutline,
                                    contentDescription = "Audio Guide"
                                )
                            }
                            IconButton(
                                onClick = {
                                    // TODO: Connect science info dialog/sheet for LabSetup
                                },
                                modifier = Modifier.testTag("labsetup_science_info_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = "Science Behind LabSetup"
                                )
                            }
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
            // Secondary horizontal editor toolbar moved below TopAppBar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val hasContentToClear = stickers.isNotEmpty() || drawnPaths.isNotEmpty() || vectorArrows.isNotEmpty()
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .widthIn(min = maxWidth)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                // 1. [Grid] Toggle
                                IconButton(
                                    onClick = { showGrid = !showGrid },
                                    modifier = Modifier.testTag("toggle_grid_button")
                                ) {
                                    Icon(
                                        imageVector = if (showGrid) Icons.Default.GridOn else Icons.Default.GridOff,
                                        contentDescription = "Toggle Grid",
                                        tint = if (showGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }

                                // 2. [Text Tool] Button
                                IconButton(
                                    onClick = {
                                        isDrawingMode = false
                                        isEraserMode = false
                                        activeArrowTool = null
                                        dragStart = null
                                        dragCurrent = null
                                        manualArrowPoints.clear()
                                        isAddingNewFormula = true
                                    },
                                    modifier = Modifier.testTag("text_tool_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.TextFields,
                                        contentDescription = "Text Tool",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }

                                // 3. [Pencil Tool] Freehand Draw Toggle
                                IconButton(
                                    onClick = {
                                        isDrawingMode = !isDrawingMode
                                        if (isDrawingMode) {
                                            isEraserMode = false
                                            activeArrowTool = null
                                            dragStart = null
                                            dragCurrent = null
                                            manualArrowPoints.clear()
                                            selectedStickerId = null
                                            selectedVectorArrowId = null
                                        }
                                    },
                                    modifier = Modifier.testTag("pencil_tool_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .background(
                                                color = if (isDrawingMode) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Pencil / Draw Tool",
                                            tint = if (isDrawingMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                // 4. [Eraser Tool] Freehand Eraser Toggle
                                IconButton(
                                    onClick = {
                                        isEraserMode = !isEraserMode
                                        if (isEraserMode) {
                                            isDrawingMode = false
                                            activeArrowTool = null
                                            dragStart = null
                                            dragCurrent = null
                                            manualArrowPoints.clear()
                                            selectedStickerId = null
                                            selectedVectorArrowId = null
                                        }
                                    },
                                    modifier = Modifier.testTag("eraser_tool_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .background(
                                                color = if (isEraserMode) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CleaningServices,
                                            contentDescription = "Eraser Tool",
                                            tint = if (isEraserMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                // 5. [Undo] Button
                                IconButton(
                                    onClick = undo,
                                    enabled = canUndo,
                                    modifier = Modifier.testTag("undo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Undo,
                                        contentDescription = "Undo",
                                        tint = if (canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline.copy(alpha = 0.38f),
                                        modifier = Modifier.size(21.dp)
                                    )
                                }

                                // 6. [Redo] Button
                                IconButton(
                                    onClick = redo,
                                    enabled = canRedo,
                                    modifier = Modifier.testTag("redo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Redo,
                                        contentDescription = "Redo",
                                        tint = if (canRedo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline.copy(alpha = 0.38f),
                                        modifier = Modifier.size(21.dp)
                                    )
                                }

                                // 7. [Delete All] Clear Canvas Button
                                IconButton(
                                    onClick = {
                                        if (hasContentToClear) showClearDialog = true
                                    },
                                    enabled = hasContentToClear,
                                    modifier = Modifier.testTag("clear_canvas_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = "Clear Canvas",
                                        tint = if (hasContentToClear) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }

                            // 8. [Save Icon Button]
                            IconButton(
                                onClick = triggerSave,
                                modifier = Modifier.testTag("save_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Save,
                                        contentDescription = "Save schematic",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                }
            }
            val currentViewportScale by rememberUpdatedState(canvasScale)
            val currentViewportOffsetX by rememberUpdatedState(canvasOffsetX)
            val currentViewportOffsetY by rememberUpdatedState(canvasOffsetY)
            val currentIsDrawingMode by rememberUpdatedState(isDrawingMode)
            val currentIsEraserMode by rememberUpdatedState(isEraserMode)
            val currentActiveArrowTool by rememberUpdatedState(activeArrowTool)
            val currentSaveState by rememberUpdatedState(saveState)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .onSizeChanged { size ->
                        viewportWidth = size.width.toFloat()
                        viewportHeight = size.height.toFloat()
                    }
                    .drawBehind {
                        drawRect(Color.White)
                        if (showGrid) {
                            val step = 40.dp.toPx() * canvasScale
                            val startX = (canvasOffsetX % step + step) % step
                            val startY = (canvasOffsetY % step + step) % step
                            val strokeWidth = 1.5.dp.toPx()
                            val gridColor = Color.Black.copy(alpha = 0.2f)

                            var x = startX
                            while (x <= size.width) {
                                drawLine(
                                    color = gridColor,
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = strokeWidth
                                )
                                x += step
                            }
                            var y = startY
                            while (y <= size.height) {
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = strokeWidth
                                )
                                y += step
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var wasMultiTouch = false
                            do {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                val pointerCount = event.changes.count { it.pressed }
                                if (pointerCount >= 2) {
                                    wasMultiTouch = true
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)

                                    if (zoom != 1f || pan != Offset.Zero) {
                                        val oldScale = canvasScale
                                        val newScale = (oldScale * zoom).coerceIn(0.15f, 6.0f)
                                        val scaleRatio = newScale / oldScale
                                        canvasOffsetX = centroid.x + (canvasOffsetX - centroid.x) * scaleRatio + pan.x
                                        canvasOffsetY = centroid.y + (canvasOffsetY - centroid.y) * scaleRatio + pan.y
                                        canvasScale = newScale
                                    }
                                    event.changes.forEach { change ->
                                        if (change.pressed) {
                                            change.consume()
                                        }
                                    }
                                } else if (wasMultiTouch && pointerCount > 0) {
                                    event.changes.forEach { change ->
                                        if (change.pressed) {
                                            change.consume()
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { screenTap ->
                                val canvasTap = Offset(
                                    x = (screenTap.x - currentViewportOffsetX) / currentViewportScale,
                                    y = (screenTap.y - currentViewportOffsetY) / currentViewportScale
                                )
                                if (!currentIsDrawingMode && !currentIsEraserMode && currentActiveArrowTool == null) {
                                    val hitArrow = vectorArrows.asReversed().firstOrNull { arrow ->
                                        hitTestVectorArrow(
                                            touch = canvasTap,
                                            arrow = arrow,
                                            threshold = (22.dp.toPx() / currentViewportScale).coerceAtLeast(18f)
                                        )
                                    }
                                    if (hitArrow != null) {
                                        selectedVectorArrowId = hitArrow.id
                                        selectedStickerId = null
                                    } else {
                                        selectedVectorArrowId = null
                                        selectedStickerId = null
                                    }
                                }
                            }
                        )
                    }
                    .testTag("scrollable_canvas_viewport")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = canvasScale
                            scaleY = canvasScale
                            translationX = canvasOffsetX
                            translationY = canvasOffsetY
                            transformOrigin = TransformOrigin(0f, 0f)
                        }
                        .testTag("canvas_area")
                ) {
                    if (stickers.isEmpty() && drawnPaths.isEmpty() && vectorArrows.isEmpty() && activeDrawingStroke == null && dragStart == null && manualArrowPoints.isEmpty()) {
                        CenterCanvasWatermark(canvasDimensionPx)
                    }

                    // Unified rendering for all LabItems (both glassware and imported molecules)
                    stickers.forEach { sticker ->
                        key(sticker.id) {
                            SmoothDraggableSticker(
                                sticker = sticker,
                                onSelect = {
                                    if (!isDrawingMode && !isEraserMode && activeArrowTool == null) {
                                        selectedStickerId = sticker.id
                                        selectedVectorArrowId = null
                                    }
                                },
                                onDragMove = { panX, panY ->
                                    if (!isDrawingMode && !isEraserMode && activeArrowTool == null) {
                                        val index = stickers.indexOfFirst { it.id == sticker.id }
                                        if (index >= 0) {
                                            stickers[index] = stickers[index].copy(
                                                x = stickers[index].x + panX,
                                                y = stickers[index].y + panY
                                            )
                                        }
                                    }
                                },
                                onDragEnd = {
                                    if (!isDrawingMode && !isEraserMode && activeArrowTool == null) saveState()
                                }
                            )
                        }
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("drawn_paths_canvas")
                    ) {
                        for (stroke in drawnPaths) {
                            drawSmoothPathOnScope(stroke)
                        }
                        activeDrawingStroke?.let { stroke ->
                            drawSmoothPathOnScope(stroke)
                        }

                        // Draw all committed dynamic vector arrows
                        vectorArrows.forEach { arrow ->
                            drawVectorArrow(
                                arrow = arrow,
                                isSelected = selectedVectorArrowId == arrow.id,
                                isPreview = false
                            )
                        }

                        // Draw live vector arrow preview while user is dragging or placing 4-pt anchors
                        val previewTool = activeArrowTool
                        val previewStart = dragStart
                        val previewEnd = dragCurrent
                        if (previewTool == ArrowType.MANUAL_4PT && manualArrowPoints.isNotEmpty()) {
                            val guideColor = Color(0xFF2563EB)
                            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            if (manualArrowPoints.size >= 2) {
                                val segs = computeCatmullRomSegments(manualArrowPoints.toList())
                                val previewPath = Path().apply {
                                    moveTo(manualArrowPoints.first().x, manualArrowPoints.first().y)
                                    for (seg in segs) {
                                        cubicTo(seg.c1.x, seg.c1.y, seg.c2.x, seg.c2.y, seg.p1.x, seg.p1.y)
                                    }
                                }
                                drawPath(
                                    path = previewPath,
                                    color = guideColor,
                                    style = Stroke(
                                        width = 3.5f,
                                        cap = StrokeCap.Round,
                                        pathEffect = dashEffect
                                    )
                                )
                            }
                            for (pt in manualArrowPoints) {
                                drawCircle(color = Color.White, radius = 10.5f, center = pt)
                                drawCircle(color = guideColor, radius = 8f, center = pt)
                            }
                        } else if (previewTool != null && previewStart != null && previewEnd != null) {
                            drawVectorArrow(
                                arrow = VectorArrow(
                                    start = previewStart,
                                    end = previewEnd,
                                    type = previewTool,
                                    color = drawingColor,
                                    strokeWidth = previewTool.defaultStrokeWidth(),
                                    alpha = 1f,
                                    arrowheadStyle = previewTool.defaultArrowheadStyle()
                                ),
                                isSelected = true,
                                isPreview = true
                            )
                        }
                    }

                    if (!isDrawingMode && !isEraserMode && activeArrowTool == null) {
                        val selectedStickerForOverlay = stickers.find { it.id == selectedStickerId }
                        if (selectedStickerForOverlay != null) {
                            key("overlay_${selectedStickerForOverlay.id}") {
                                StickerTransformOverlay(
                                    sticker = selectedStickerForOverlay,
                                    onDragMove = { panX, panY ->
                                        val index = stickers.indexOfFirst { it.id == selectedStickerForOverlay.id }
                                        if (index >= 0) {
                                            stickers[index] = stickers[index].copy(
                                                x = stickers[index].x + panX,
                                                y = stickers[index].y + panY
                                            )
                                        }
                                    },
                                    onDragEnd = { saveState() },
                                    onRotateDelta = { delta ->
                                        val index = stickers.indexOfFirst { it.id == selectedStickerForOverlay.id }
                                        if (index >= 0) {
                                            stickers[index] = stickers[index].copy(rotation = stickers[index].rotation + delta)
                                        }
                                    },
                                    onRotateEnd = { saveState() },
                                    onScaleFactor = { factor ->
                                        val index = stickers.indexOfFirst { it.id == selectedStickerForOverlay.id }
                                        if (index >= 0) {
                                            stickers[index] = stickers[index].copy(scale = (stickers[index].scale * factor).coerceIn(0.4f, 4.0f))
                                        }
                                    },
                                    onSetScale = { newScale ->
                                        val index = stickers.indexOfFirst { it.id == selectedStickerForOverlay.id }
                                        if (index >= 0) {
                                            stickers[index] = stickers[index].copy(scale = newScale.coerceIn(0.4f, 4.0f))
                                        }
                                    },
                                    onScaleEnd = { saveState() },
                                    onSetArrowLength = { newLength ->
                                        val index = stickers.indexOfFirst { it.id == selectedStickerForOverlay.id }
                                        if (index >= 0) {
                                            stickers[index] = stickers[index].copy(arrowLength = newLength.coerceIn(50f, 800f))
                                        }
                                    },
                                    onArrowLengthEnd = { saveState() },
                                    onSetCurvature = { newCurvature ->
                                        val index = stickers.indexOfFirst { it.id == selectedStickerForOverlay.id }
                                        if (index >= 0) {
                                            stickers[index] = stickers[index].copy(curvature = newCurvature.coerceIn(-120f, 120f))
                                        }
                                    },
                                    onCurvatureEnd = { saveState() },
                                    onDelete = { deleteSticker(selectedStickerForOverlay.id) },
                                    onDuplicate = { duplicateSticker(selectedStickerForOverlay) },
                                    canvasScale = canvasScale
                                )
                            }
                        }
                    }
                }

                // Dedicated Full-Viewport Arrow Drawing Touch Layer (outside graphicsLayer,
                // mirroring Freehand Pen/Eraser and MolSketch's 1-finger drag-to-draw flow)
                if (activeArrowTool != null) {
                    val currentDrawingColor by rememberUpdatedState(drawingColor)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val activeTool = currentActiveArrowTool ?: return@awaitEachGesture
                                    down.consume()

                                    if (activeTool == ArrowType.MANUAL_4PT) {
                                        selectedStickerId = null
                                        selectedVectorArrowId = null
                                        val touchSlopPx = 24.dp.toPx()
                                        var maxMovePx = 0f
                                        var lastScreenPos = down.position
                                        var cancelledByMultiTouch = false
                                        do {
                                            val event = awaitPointerEvent()
                                            if (event.changes.count { it.pressed } >= 2) {
                                                cancelledByMultiTouch = true
                                                break
                                            }
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                            if (change != null) {
                                                lastScreenPos = change.position
                                                val d = (lastScreenPos - down.position).getDistance()
                                                if (d > maxMovePx) maxMovePx = d
                                                if (change.pressed && !change.isConsumed) {
                                                    change.consume()
                                                }
                                            }
                                        } while (change?.pressed == true)

                                        if (!cancelledByMultiTouch && maxMovePx <= touchSlopPx) {
                                            val tapCanvas = Offset(
                                                x = (lastScreenPos.x - currentViewportOffsetX) / currentViewportScale,
                                                y = (lastScreenPos.y - currentViewportOffsetY) / currentViewportScale
                                            )
                                            manualArrowPoints.add(tapCanvas)
                                            if (manualArrowPoints.size == 4) {
                                                val pts = manualArrowPoints.toList()
                                                val finalArrow = VectorArrow(
                                                    start = pts[0],
                                                    end = pts[3],
                                                    type = ArrowType.MANUAL_4PT,
                                                    color = currentDrawingColor,
                                                    strokeWidth = activeTool.defaultStrokeWidth(),
                                                    alpha = 1f,
                                                    arrowheadStyle = activeTool.defaultArrowheadStyle(),
                                                    controlPoints = pts
                                                )
                                                vectorArrows.add(finalArrow)
                                                selectedVectorArrowId = finalArrow.id
                                                manualArrowPoints.clear()
                                                currentSaveState()
                                            }
                                        }
                                        return@awaitEachGesture
                                    }

                                    val startCanvas = Offset(
                                        x = (down.position.x - currentViewportOffsetX) / currentViewportScale,
                                        y = (down.position.y - currentViewportOffsetY) / currentViewportScale
                                    )
                                    dragStart = startCanvas
                                    dragCurrent = startCanvas
                                    selectedStickerId = null
                                    selectedVectorArrowId = null

                                    var cancelledByMultiTouch = false
                                    do {
                                        val event = awaitPointerEvent()
                                        if (event.changes.count { it.pressed } >= 2) {
                                            cancelledByMultiTouch = true
                                            dragStart = null
                                            dragCurrent = null
                                            break
                                        }
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change != null && change.pressed && !change.isConsumed) {
                                            val rawEnd = Offset(
                                                x = (change.position.x - currentViewportOffsetX) / currentViewportScale,
                                                y = (change.position.y - currentViewportOffsetY) / currentViewportScale
                                            )
                                            dragCurrent = snapArrowEndpoint(startCanvas, rawEnd, activeTool)
                                            change.consume()
                                        }
                                    } while (change?.pressed == true)

                                    if (!cancelledByMultiTouch) {
                                        val startPt = dragStart ?: startCanvas
                                        val endPt = dragCurrent ?: startCanvas
                                        val minDragCanvasDist = 16.dp.toPx() / currentViewportScale
                                        val finalArrow = if ((endPt - startPt).getDistance() >= minDragCanvasDist) {
                                            VectorArrow(
                                                start = startPt,
                                                end = endPt,
                                                type = activeTool,
                                                color = currentDrawingColor,
                                                strokeWidth = activeTool.defaultStrokeWidth(),
                                                alpha = 1f,
                                                arrowheadStyle = activeTool.defaultArrowheadStyle()
                                            )
                                        } else {
                                            // Quick tap: place a default-length horizontal/L arrow centered at tap
                                            val halfLen = 60.dp.toPx() / currentViewportScale
                                            val defaultEnd = if (activeTool == ArrowType.ELBOW) {
                                                Offset(startPt.x + halfLen, startPt.y + halfLen * 0.85f)
                                            } else {
                                                Offset(startPt.x + halfLen, startPt.y)
                                            }
                                            val defaultStart = if (activeTool == ArrowType.ELBOW) {
                                                Offset(startPt.x - halfLen, startPt.y - halfLen * 0.85f)
                                            } else {
                                                Offset(startPt.x - halfLen, startPt.y)
                                            }
                                            VectorArrow(
                                                start = defaultStart,
                                                end = defaultEnd,
                                                type = activeTool,
                                                color = currentDrawingColor,
                                                strokeWidth = activeTool.defaultStrokeWidth(),
                                                alpha = 1f,
                                                arrowheadStyle = activeTool.defaultArrowheadStyle()
                                            )
                                        }
                                        vectorArrows.add(finalArrow)
                                        selectedVectorArrowId = finalArrow.id
                                        currentSaveState()
                                    }
                                    dragStart = null
                                    dragCurrent = null
                                }
                            }
                            .testTag("arrow_draw_touch_layer")
                    )
                }

                // Dedicated Arrow Select / Handle / Shaft Drag Layer when not in drawing/eraser/arrow-create mode.
                // Non-arrow touches are left unconsumed so stickers and transform handles work normally underneath.
                if (!isDrawingMode && !isEraserMode && activeArrowTool == null && vectorArrows.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val touchCanvas = Offset(
                                        x = (down.position.x - currentViewportOffsetX) / currentViewportScale,
                                        y = (down.position.y - currentViewportOffsetY) / currentViewportScale
                                    )
                                    val endpointThreshold = (26.dp.toPx() / currentViewportScale).coerceAtLeast(24f)
                                    val shaftThreshold = (20.dp.toPx() / currentViewportScale).coerceAtLeast(18f)

                                    val handleHit: Pair<String, Int>? = vectorArrows.asReversed().firstNotNullOfOrNull { arrow ->
                                        val handles = if (arrow.type == ArrowType.MANUAL_4PT) {
                                            arrow.resolvedFourPoints()
                                        } else {
                                            listOf(arrow.start, arrow.end)
                                        }
                                        val idx = handles.indexOfFirst { (touchCanvas - it).getDistance() <= endpointThreshold }
                                        if (idx >= 0) arrow.id to idx else null
                                    }
                                    val shaftHit = if (handleHit == null) {
                                        vectorArrows.asReversed().firstOrNull { arrow ->
                                            hitTestVectorArrow(touchCanvas, arrow, shaftThreshold)
                                        }
                                    } else null

                                    if (handleHit == null && shaftHit == null) {
                                        // Leave event unconsumed so stickers, overlays, and canvas taps handle it
                                        return@awaitEachGesture
                                    }

                                    down.consume()
                                    if (handleHit != null) {
                                        selectedVectorArrowId = handleHit.first
                                        selectedStickerId = null
                                    } else if (shaftHit != null) {
                                        selectedVectorArrowId = shaftHit.id
                                        selectedStickerId = null
                                    }

                                    var modified = false
                                    do {
                                        val event = awaitPointerEvent()
                                        if (event.changes.count { it.pressed } >= 2) {
                                            break
                                        }
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change != null && change.pressed && !change.isConsumed) {
                                            val screenDelta = change.positionChange()
                                            if (screenDelta != Offset.Zero) {
                                                val canvasDelta = screenDelta / currentViewportScale
                                                if (handleHit != null) {
                                                    val (arrowId, handleIndex) = handleHit
                                                    val idx = vectorArrows.indexOfFirst { it.id == arrowId }
                                                    if (idx >= 0) {
                                                        val cur = vectorArrows[idx]
                                                        vectorArrows[idx] = if (cur.type == ArrowType.MANUAL_4PT) {
                                                            val pts = cur.resolvedFourPoints().toMutableList()
                                                            pts[handleIndex] = pts[handleIndex] + canvasDelta
                                                            cur.copy(
                                                                start = pts.first(),
                                                                end = pts.last(),
                                                                controlPoints = pts
                                                            )
                                                        } else if (handleIndex == 0) {
                                                            cur.copy(start = cur.start + canvasDelta)
                                                        } else {
                                                            cur.copy(end = cur.end + canvasDelta)
                                                        }
                                                        modified = true
                                                    }
                                                } else if (shaftHit != null) {
                                                    val idx = vectorArrows.indexOfFirst { it.id == shaftHit.id }
                                                    if (idx >= 0) {
                                                        vectorArrows[idx] = shiftVectorArrow(vectorArrows[idx], canvasDelta)
                                                        modified = true
                                                    }
                                                }
                                                change.consume()
                                            }
                                        }
                                    } while (change?.pressed == true)

                                    if (modified) {
                                        currentSaveState()
                                    }
                                }
                            }
                            .testTag("arrow_edit_touch_layer")
                    )
                }

                // Freehand Drawing Touch Layer
                if (isDrawingMode) {
                    val currentCanvasScale by rememberUpdatedState(canvasScale)
                    val currentCanvasOffsetX by rememberUpdatedState(canvasOffsetX)
                    val currentCanvasOffsetY by rememberUpdatedState(canvasOffsetY)
                    val currentDrawingColor by rememberUpdatedState(drawingColor)
                    val currentStrokeWidth by rememberUpdatedState(drawingStrokeWidth)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()

                                    val startX = (down.position.x - currentCanvasOffsetX) / currentCanvasScale
                                    val startY = (down.position.y - currentCanvasOffsetY) / currentCanvasScale
                                    val currentStrokePoints = mutableListOf(Offset(startX, startY))

                                    activeDrawingStroke = DrawnPath(
                                        id = UUID.randomUUID().toString(),
                                        points = currentStrokePoints.toList(),
                                        color = currentDrawingColor,
                                        strokeWidth = currentStrokeWidth
                                    )

                                    do {
                                        val event = awaitPointerEvent()
                                        if (event.changes.count { it.pressed } >= 2) {
                                            currentStrokePoints.clear()
                                            activeDrawingStroke = null
                                            break
                                        }
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change != null && change.pressed && !change.isConsumed) {
                                            val curX = (change.position.x - currentCanvasOffsetX) / currentCanvasScale
                                            val curY = (change.position.y - currentCanvasOffsetY) / currentCanvasScale
                                            val last = currentStrokePoints.last()
                                            val dx = curX - last.x
                                            val dy = curY - last.y
                                            if (dx * dx + dy * dy >= 4f) {
                                                currentStrokePoints.add(Offset(curX, curY))
                                                activeDrawingStroke = DrawnPath(
                                                    id = activeDrawingStroke?.id ?: UUID.randomUUID().toString(),
                                                    points = currentStrokePoints.toList(),
                                                    color = currentDrawingColor,
                                                    strokeWidth = currentStrokeWidth
                                                )
                                            }
                                            change.consume()
                                        }
                                    } while (change?.pressed == true)

                                    if (currentStrokePoints.isNotEmpty()) {
                                        drawnPaths.add(
                                            DrawnPath(
                                                id = UUID.randomUUID().toString(),
                                                points = currentStrokePoints.toList(),
                                                color = currentDrawingColor,
                                                strokeWidth = currentStrokeWidth
                                            )
                                        )
                                        saveState()
                                    }
                                    activeDrawingStroke = null
                                }
                            }
                            .testTag("drawing_touch_layer")
                    )
                }

                // Eraser Touch Layer
                if (isEraserMode) {
                    val currentCanvasScale by rememberUpdatedState(canvasScale)
                    val currentCanvasOffsetX by rememberUpdatedState(canvasOffsetX)
                    val currentCanvasOffsetY by rememberUpdatedState(canvasOffsetY)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()

                                    val eraserScreenRadius = 30.dp.toPx()
                                    val eraserRadius = (eraserScreenRadius / currentCanvasScale).coerceAtLeast(24f)

                                    fun eraseAt(screenPos: Offset): Boolean {
                                        val canvasX = (screenPos.x - currentCanvasOffsetX) / currentCanvasScale
                                        val canvasY = (screenPos.y - currentCanvasOffsetY) / currentCanvasScale
                                        val touchCanvasPos = Offset(canvasX, canvasY)
                                        val erasedPath = EraserUtils.eraseIntersectedFromList(
                                            drawnPaths,
                                            touchCanvasPos,
                                            eraserRadius
                                        )
                                        val erasedArrow = vectorArrows.removeAll { arrow ->
                                            hitTestVectorArrow(touchCanvasPos, arrow, eraserRadius)
                                        }
                                        return erasedPath || erasedArrow
                                    }

                                    eraserTouchPosition = down.position
                                    var erasedInGesture = eraseAt(down.position)

                                    do {
                                        val event = awaitPointerEvent()
                                        if (event.changes.count { it.pressed } >= 2) {
                                            eraserTouchPosition = null
                                            break
                                        }
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change != null && change.pressed && !change.isConsumed) {
                                            eraserTouchPosition = change.position
                                            if (eraseAt(change.position)) {
                                                erasedInGesture = true
                                            }
                                            change.consume()
                                        }
                                    } while (change?.pressed == true)

                                    eraserTouchPosition = null
                                    if (erasedInGesture) {
                                        saveState()
                                    }
                                }
                            }
                            .testTag("eraser_touch_layer")
                    )
                }

                if (isEraserMode && eraserTouchPosition != null) {
                    val cursorCenter = eraserTouchPosition!!
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("eraser_cursor_indicator")
                    ) {
                        val radiusPx = 30.dp.toPx()
                        drawCircle(
                            color = Color(0x33EF4444),
                            radius = radiusPx,
                            center = cursorCenter
                        )
                        drawCircle(
                            color = Color(0xFFEF4444),
                            radius = radiusPx,
                            center = cursorCenter,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                if (isDrawingMode) {
                    DrawingOptionsToolbar(
                        selectedColor = drawingColor,
                        onColorSelected = { drawingColor = it },
                        selectedStrokeWidth = drawingStrokeWidth,
                        onStrokeWidthSelected = { drawingStrokeWidth = it },
                        onClearDrawings = {
                            if (drawnPaths.isNotEmpty()) {
                                drawnPaths.clear()
                                saveState()
                            }
                        },
                        onCloseDrawingMode = {
                            isDrawingMode = false
                        },
                        canClear = drawnPaths.isNotEmpty(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    )
                }

                if (isEraserMode) {
                    EraserOptionsToolbar(
                        onClearDrawings = {
                            if (drawnPaths.isNotEmpty() || vectorArrows.isNotEmpty()) {
                                drawnPaths.clear()
                                vectorArrows.clear()
                                saveState()
                            }
                        },
                        onCloseEraserMode = {
                            isEraserMode = false
                        },
                        canClear = drawnPaths.isNotEmpty() || vectorArrows.isNotEmpty(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    )
                }

                if (activeArrowTool != null) {
                    val tool = activeArrowTool!!
                    val bannerText = if (tool == ArrowType.MANUAL_4PT) {
                        val nextStep = (manualArrowPoints.size + 1).coerceAtMost(4)
                        if (manualArrowPoints.isEmpty()) {
                            "4-Pt Arrow: Tap 4 points on canvas (1/4)"
                        } else {
                            "4-Pt Arrow: Tap point $nextStep of 4 (${manualArrowPoints.size}/4)"
                        }
                    } else {
                        "${tool.bannerLabel}: Drag on canvas to draw"
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        tonalElevation = 4.dp,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                            .testTag("active_arrow_tool_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = {
                                    activeArrowTool = null
                                    dragStart = null
                                    dragCurrent = null
                                    manualArrowPoints.clear()
                                },
                                modifier = Modifier.testTag("exit_arrow_mode_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Exit arrow drawing mode",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            val selectedSticker = if (!isDrawingMode && !isEraserMode && activeArrowTool == null) stickers.find { it.id == selectedStickerId } else null
            if (selectedSticker != null) {
                val selectedIndex = stickers.indexOfFirst { it.id == selectedSticker.id }
                StickerSettingsPanel(
                    sticker = selectedSticker,
                    currentIndex = selectedIndex,
                    totalCount = stickers.size,
                    onAlphaChange = { newAlpha ->
                        updateStickerAlpha(selectedSticker.id, newAlpha)
                    },
                    onAlphaChangeFinished = { saveState() },
                    onCurvatureChange = { newCurvature ->
                        val index = stickers.indexOfFirst { it.id == selectedSticker.id }
                        if (index >= 0) {
                            stickers[index] = stickers[index].copy(curvature = newCurvature.coerceIn(-120f, 120f))
                        }
                    },
                    onCurvatureChangeFinished = { saveState() },
                    onFlipHorizontal = { flipStickerHorizontal(selectedSticker.id) },
                    onBringForward = { bringStickerForward(selectedSticker.id) },
                    onSendBackward = { sendStickerBackward(selectedSticker.id) },
                    onBringToFront = { bringStickerToFront(selectedSticker.id) },
                    onSendToBack = { sendStickerToBack(selectedSticker.id) },
                    onClose = { selectedStickerId = null }
                )
            }

            val selectedVectorArrow = if (!isDrawingMode && !isEraserMode && activeArrowTool == null) vectorArrows.find { it.id == selectedVectorArrowId } else null
            if (selectedVectorArrow != null) {
                VectorArrowSettingsPanel(
                    arrow = selectedVectorArrow,
                    onAlphaChange = { newAlpha ->
                        val idx = vectorArrows.indexOfFirst { it.id == selectedVectorArrow.id }
                        if (idx >= 0) {
                            vectorArrows[idx] = vectorArrows[idx].copy(alpha = newAlpha.coerceIn(0.05f, 1f))
                        }
                    },
                    onAlphaChangeFinished = { saveState() },
                    onColorChange = { newColor ->
                        val idx = vectorArrows.indexOfFirst { it.id == selectedVectorArrow.id }
                        if (idx >= 0) {
                            vectorArrows[idx] = vectorArrows[idx].copy(color = newColor)
                            saveState()
                        }
                    },
                    onStrokeWidthChange = { newWidth ->
                        val idx = vectorArrows.indexOfFirst { it.id == selectedVectorArrow.id }
                        if (idx >= 0) {
                            vectorArrows[idx] = vectorArrows[idx].copy(strokeWidth = newWidth)
                            saveState()
                        }
                    },
                    onArrowheadStyleChange = { newStyle ->
                        val idx = vectorArrows.indexOfFirst { it.id == selectedVectorArrow.id }
                        if (idx >= 0) {
                            vectorArrows[idx] = vectorArrows[idx].copy(arrowheadStyle = newStyle)
                            saveState()
                        }
                    },
                    onRotateDelta = { deltaDeg ->
                        val idx = vectorArrows.indexOfFirst { it.id == selectedVectorArrow.id }
                        if (idx >= 0) {
                            vectorArrows[idx] = transformVectorArrowAroundCenter(
                                arrow = vectorArrows[idx],
                                rotationDeltaDeg = deltaDeg
                            )
                            saveState()
                        }
                    },
                    onScaleFactor = { factor ->
                        val idx = vectorArrows.indexOfFirst { it.id == selectedVectorArrow.id }
                        if (idx >= 0) {
                            vectorArrows[idx] = transformVectorArrowAroundCenter(
                                arrow = vectorArrows[idx],
                                scaleFactor = factor
                            )
                            saveState()
                        }
                    },
                    onDuplicate = {
                        val offset = 40f
                        val clone = shiftVectorArrow(selectedVectorArrow, Offset(offset, offset)).copy(
                            id = UUID.randomUUID().toString()
                        )
                        vectorArrows.add(clone)
                        selectedVectorArrowId = clone.id
                        saveState()
                    },
                    onDelete = {
                        val idx = vectorArrows.indexOfFirst { it.id == selectedVectorArrow.id }
                        if (idx >= 0) {
                            vectorArrows.removeAt(idx)
                            selectedVectorArrowId = null
                            saveState()
                        }
                    },
                    onClose = { selectedVectorArrowId = null }
                )
            }

            // Bottom Tools Shelf
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "Search 92+ lab tools, glassware, equipment...",
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search tools",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .height(48.dp)
                            .testTag("tool_search_bar")
                    )

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item(key = "draw_molecule_chip") {
                            Button(
                                onClick = {
                                    isDrawingMode = false
                                    isEraserMode = false
                                    showChemicalEditor = true
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF4F46E5),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(32.dp)
                                    .testTag("draw_molecule_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Science,
                                    contentDescription = "Draw Molecule",
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Draw Molecule",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        items(ToolCategory.entries) { category ->
                            val isSelected = selectedCategory == category && searchQuery.isBlank()
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedCategory = category
                                    searchQuery = ""
                                },
                                label = {
                                    Text(
                                        text = category.title,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier
                                    .height(32.dp)
                                    .testTag("category_chip_${category.name.lowercase()}")
                            )
                        }
                    }

                    val filteredTools = remember(selectedCategory, searchQuery) {
                        if (searchQuery.isBlank()) {
                            ChemicalTool.ALL_TOOLS.filter { it.category == selectedCategory }
                        } else {
                            val q = searchQuery.trim().lowercase()
                            ChemicalTool.ALL_TOOLS.filter { tool ->
                                tool.name.lowercase().contains(q) ||
                                    tool.id.lowercase().contains(q) ||
                                    tool.category.title.lowercase().contains(q)
                            }
                        }
                    }

                    if (filteredTools.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No lab tools found matching \"$searchQuery\"",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tool_shelf_row")
                        ) {
                            item(key = "draw_molecule_card") {
                                Card(
                                    onClick = {
                                        isDrawingMode = false
                                        isEraserMode = false
                                        showChemicalEditor = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = Color(0xFF4F46E5).copy(alpha = 0.14f)
                                    ),
                                    border = BorderStroke(1.5.dp, Color(0xFF4F46E5)),
                                    modifier = Modifier
                                        .width(92.dp)
                                        .height(108.dp)
                                        .testTag("tool_card_draw_molecule")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 6.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = "Draw Molecule",
                                                tint = Color(0xFF4F46E5),
                                                modifier = Modifier.size(34.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Draw Molecule",
                                            fontSize = 11.sp,
                                            lineHeight = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            minLines = 2,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = Color(0xFF4F46E5),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                            items(filteredTools, key = { it.id }) { tool ->
                                val vectorArrowType = tool.toVectorArrowType()
                                ChemicalToolCard(
                                    tool = tool,
                                    isSelected = vectorArrowType != null && activeArrowTool == vectorArrowType,
                                    onClick = {
                                        when {
                                            vectorArrowType != null -> {
                                                isDrawingMode = false
                                                isEraserMode = false
                                                selectedStickerId = null
                                                selectedVectorArrowId = null
                                                dragStart = null
                                                dragCurrent = null
                                                manualArrowPoints.clear()
                                                activeArrowTool = if (activeArrowTool == vectorArrowType) null else vectorArrowType
                                            }
                                            tool is ChemicalTool.TextFormula -> {
                                                activeArrowTool = null
                                                dragStart = null
                                                dragCurrent = null
                                                manualArrowPoints.clear()
                                                isAddingNewFormula = true
                                            }
                                            else -> {
                                                activeArrowTool = null
                                                dragStart = null
                                                dragCurrent = null
                                                manualArrowPoints.clear()
                                                addStickerAtCenter(tool, "")
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear Entire Canvas?") },
            text = { Text("This will delete all stickers, molecules, vector arrows, formulas, and freehand drawings from the canvas.") },
            confirmButton = {
                Button(
                    onClick = {
                        stickers.clear()
                        drawnPaths.clear()
                        vectorArrows.clear()
                        manualArrowPoints.clear()
                        selectedStickerId = null
                        selectedVectorArrowId = null
                        showClearDialog = false
                        saveState()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (isAddingNewFormula || editingTextSticker != null) {
        val initialText = editingTextSticker?.customText ?: "H₂O"
        FormulaInputDialog(
            initialText = initialText,
            isEditing = editingTextSticker != null,
            onDismiss = {
                isAddingNewFormula = false
                editingTextSticker = null
            },
            onConfirm = { text ->
                if (editingTextSticker != null) {
                    val updated = editingTextSticker!!.copy(customText = text)
                    val index = stickers.indexOfFirst { it.id == updated.id }
                    if (index >= 0) {
                        stickers[index] = updated
                        saveState()
                    }
                    editingTextSticker = null
                } else {
                    addStickerAtCenter(ChemicalTool.TextFormula, text)
                    isAddingNewFormula = false
                }
            }
        )
    }
}
