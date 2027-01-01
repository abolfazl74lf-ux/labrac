package com.example.ui.prelab

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.DatabaseProvider
import com.example.data.db.LabTask
import com.example.ui.calculators.structure.SavedProject
import com.example.ui.prelab.bridge.PreLabAssetBridge
import com.example.ui.prelab.bridge.PreLabHandoffBridge
import com.example.ui.prelab.bridge.PreLabSavedAsset
import com.example.ui.prelab.data.PreLabCanvasDefaults
import com.example.ui.prelab.data.PreLabElement
import com.example.ui.prelab.data.PreLabImageSource
import com.example.ui.prelab.data.PreLabRepository
import com.example.ui.prelab.data.PreLabSheetEntity
import com.example.ui.prelab.export.PreLabExporter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed class PreLabExportState {
    data object Idle : PreLabExportState()
    data object Exporting : PreLabExportState()
    data class ReadyToShare(val intent: Intent, val formatLabel: String) : PreLabExportState()
    data class Saved(val formatLabel: String) : PreLabExportState()
    data class Error(val message: String) : PreLabExportState()
}

data class PreLabUiState(
    val sheets: List<PreLabSheetEntity> = emptyList(),
    val availableTasks: List<LabTask> = emptyList(),
    val molSketchProjects: List<SavedProject> = emptyList(),
    val labSetupAssets: List<PreLabSavedAsset> = emptyList(),
    val currentSheetId: String = UUID.randomUUID().toString(),
    val currentSheetCreatedAt: Long? = null,
    val title: String = "Untitled Pre-Lab Sheet",
    val linkedTaskId: String? = null,
    val elements: List<PreLabElement> = emptyList(),
    val selectedElementId: String? = null,
    val isBenchMode: Boolean = false,
    val showGrid: Boolean = true,
    val hasUnsavedChanges: Boolean = false,
    val undoStack: List<List<PreLabElement>> = emptyList(),
    val redoStack: List<List<PreLabElement>> = emptyList(),
    val exportState: PreLabExportState = PreLabExportState.Idle,
    val statusMessage: String? = null
) {
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
}

/**
 * Pure Kotlin state reducer for Pre-Lab canvas operations (add, update, delete, move, resize,
 * undo/redo, step auto-numbering, bench mode, grid toggle, and Standard Synthesis template).
 * Kept pure so JVM unit tests can verify every canvas invariant directly.
 */
object PreLabCanvasReducer {
    const val MAX_UNDO_HISTORY = 30
    const val MIN_ELEMENT_SIZE = 32f

    fun pushUndo(state: PreLabUiState, nextElements: List<PreLabElement>): PreLabUiState {
        val nextUndo = (state.undoStack + listOf(state.elements)).takeLast(MAX_UNDO_HISTORY)
        return state.copy(
            elements = nextElements,
            undoStack = nextUndo,
            redoStack = emptyList(),
            hasUnsavedChanges = true
        )
    }

    fun addElement(state: PreLabUiState, element: PreLabElement): PreLabUiState {
        val nextZ = PreLabCanvasDefaults.nextZIndex(state.elements)
        val normalized = when (element) {
            is PreLabElement.StepCardElement -> element.copy(
                stepNumber = PreLabCanvasDefaults.nextStepNumber(state.elements),
                zIndex = nextZ
            )
            else -> element.copyTransform(zIndex = nextZ)
        }
        return pushUndo(state, state.elements + normalized).copy(
            selectedElementId = normalized.id
        )
    }

    fun updateElement(state: PreLabUiState, updated: PreLabElement): PreLabUiState {
        val idx = state.elements.indexOfFirst { it.id == updated.id }
        if (idx == -1) return state
        val nextList = state.elements.toMutableList().apply { set(idx, updated) }
        return pushUndo(state, nextList)
    }

    fun deleteElement(state: PreLabUiState, elementId: String): PreLabUiState {
        if (state.elements.none { it.id == elementId }) return state
        val nextList = state.elements.filterNot { it.id == elementId }
        val nextSelected = if (state.selectedElementId == elementId) null else state.selectedElementId
        return pushUndo(state, nextList).copy(selectedElementId = nextSelected)
    }

    fun moveElement(state: PreLabUiState, elementId: String, newX: Float, newY: Float): PreLabUiState {
        val existing = state.elements.firstOrNull { it.id == elementId } ?: return state
        val clampedX = newX.coerceIn(0f, (PreLabCanvasDefaults.CANVAS_WIDTH - 24f))
        val clampedY = newY.coerceIn(0f, (PreLabCanvasDefaults.CANVAS_HEIGHT - 24f))
        if (existing.x == clampedX && existing.y == clampedY) return state
        return updateElement(state, existing.copyTransform(x = clampedX, y = clampedY))
    }

    fun resizeElement(
        state: PreLabUiState,
        elementId: String,
        newWidth: Float,
        newHeight: Float
    ): PreLabUiState {
        val existing = state.elements.firstOrNull { it.id == elementId } ?: return state
        val clampedW = newWidth.coerceIn(MIN_ELEMENT_SIZE, PreLabCanvasDefaults.CANVAS_WIDTH)
        val clampedH = newHeight.coerceIn(MIN_ELEMENT_SIZE, PreLabCanvasDefaults.CANVAS_HEIGHT)
        if (existing.width == clampedW && existing.height == clampedH) return state
        return updateElement(state, existing.copyTransform(width = clampedW, height = clampedH))
    }

    fun toggleStepChecked(state: PreLabUiState, elementId: String): PreLabUiState {
        val step = state.elements
            .filterIsInstance<PreLabElement.StepCardElement>()
            .firstOrNull { it.id == elementId }
            ?: return state
        return updateElement(state, step.copy(isChecked = !step.isChecked))
    }

    fun toggleBenchMode(state: PreLabUiState): PreLabUiState =
        state.copy(
            isBenchMode = !state.isBenchMode,
            selectedElementId = if (!state.isBenchMode) null else state.selectedElementId
        )

    fun toggleShowGrid(state: PreLabUiState): PreLabUiState =
        state.copy(showGrid = !state.showGrid)

    fun undo(state: PreLabUiState): PreLabUiState {
        val previous = state.undoStack.lastOrNull() ?: return state
        val nextUndo = state.undoStack.dropLast(1)
        val nextRedo = (state.redoStack + listOf(state.elements)).takeLast(MAX_UNDO_HISTORY)
        val validSelection = state.selectedElementId?.takeIf { selId -> previous.any { it.id == selId } }
        return state.copy(
            elements = previous,
            undoStack = nextUndo,
            redoStack = nextRedo,
            selectedElementId = validSelection,
            hasUnsavedChanges = true
        )
    }

    fun redo(state: PreLabUiState): PreLabUiState {
        val restored = state.redoStack.lastOrNull() ?: return state
        val nextRedo = state.redoStack.dropLast(1)
        val nextUndo = (state.undoStack + listOf(state.elements)).takeLast(MAX_UNDO_HISTORY)
        val validSelection = state.selectedElementId?.takeIf { selId -> restored.any { it.id == selId } }
        return state.copy(
            elements = restored,
            undoStack = nextUndo,
            redoStack = nextRedo,
            selectedElementId = validSelection,
            hasUnsavedChanges = true
        )
    }

    fun applyStandardSynthesisTemplate(
        state: PreLabUiState,
        templateTitle: String = state.title.ifBlank { "Standard Synthesis" }
    ): PreLabUiState {
        val templateElements = PreLabCanvasDefaults.buildStandardSynthesisTemplate(templateTitle)
        return pushUndo(state, templateElements).copy(
            title = templateTitle.ifBlank { "Standard Synthesis" },
            selectedElementId = null,
            statusMessage = "Applied Standard Synthesis template"
        )
    }
}

/**
 * ViewModel powering the Pre-Lab Sheet Designer (Phase 1 data/state/import/export layer).
 */
class PreLabViewModel(application: Application) : AndroidViewModel(application) {

    private val database = DatabaseProvider.getDatabase(application)
    private val repository = PreLabRepository(database.preLabDao())
    private val labTaskDao = database.labTaskDao()

    private val _uiState = MutableStateFlow(PreLabUiState())
    val uiState: StateFlow<PreLabUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeAllSheets().collect { sheets ->
                _uiState.update { it.copy(sheets = sheets) }
            }
        }
        viewModelScope.launch {
            labTaskDao.getAllTasks().collect { tasks ->
                _uiState.update { it.copy(availableTasks = tasks) }
            }
        }
        refreshImportableAssets()
    }

    fun refreshImportableAssets() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val molProjects = PreLabAssetBridge.listMolSketchProjects(app)
            val labAssets = PreLabAssetBridge.listSavedLabSetupImages(app)
            _uiState.update {
                it.copy(
                    molSketchProjects = molProjects,
                    labSetupAssets = labAssets
                )
            }
        }
    }

    fun createNewSheet(title: String = "Untitled Pre-Lab Sheet", linkedTaskId: String? = null) {
        _uiState.update {
            it.copy(
                currentSheetId = UUID.randomUUID().toString(),
                currentSheetCreatedAt = null,
                title = title,
                linkedTaskId = linkedTaskId,
                elements = emptyList(),
                selectedElementId = null,
                isBenchMode = false,
                hasUnsavedChanges = false,
                undoStack = emptyList(),
                redoStack = emptyList(),
                exportState = PreLabExportState.Idle,
                statusMessage = null
            )
        }
    }

    fun loadSheet(sheetId: String) {
        viewModelScope.launch {
            val sheet = repository.getSheetById(sheetId) ?: run {
                _uiState.update { it.copy(statusMessage = "Pre-Lab sheet not found.") }
                return@launch
            }
            val decoded = repository.decodeElements(sheet)
            _uiState.update {
                it.copy(
                    currentSheetId = sheet.id,
                    currentSheetCreatedAt = sheet.createdAt,
                    title = sheet.title,
                    linkedTaskId = sheet.linkedTaskId,
                    elements = decoded,
                    selectedElementId = null,
                    isBenchMode = false,
                    hasUnsavedChanges = false,
                    undoStack = emptyList(),
                    redoStack = emptyList(),
                    exportState = PreLabExportState.Idle,
                    statusMessage = null
                )
            }
        }
    }

    fun saveCurrentSheet() {
        val snapshot = _uiState.value
        viewModelScope.launch {
            val saved = repository.saveSheet(
                id = snapshot.currentSheetId,
                title = snapshot.title,
                elements = snapshot.elements,
                linkedTaskId = snapshot.linkedTaskId,
                createdAt = snapshot.currentSheetCreatedAt
            )
            _uiState.update {
                it.copy(
                    currentSheetCreatedAt = saved.createdAt,
                    title = saved.title,
                    hasUnsavedChanges = false,
                    statusMessage = "Saved Pre-Lab sheet"
                )
            }
        }
    }

    fun deleteSheet(sheetId: String) {
        viewModelScope.launch {
            repository.deleteSheetById(sheetId)
            if (_uiState.value.currentSheetId == sheetId) {
                createNewSheet()
            }
        }
    }

    fun updateTitle(title: String) {
        _uiState.update { it.copy(title = title, hasUnsavedChanges = true) }
    }

    fun linkTask(taskId: String?) {
        _uiState.update { it.copy(linkedTaskId = taskId, hasUnsavedChanges = true) }
    }

    fun selectElement(elementId: String?) {
        _uiState.update { it.copy(selectedElementId = elementId) }
    }

    fun addElement(element: PreLabElement) {
        _uiState.update { PreLabCanvasReducer.addElement(it, element) }
    }

    fun updateElement(updated: PreLabElement) {
        _uiState.update { PreLabCanvasReducer.updateElement(it, updated) }
    }

    fun deleteElement(elementId: String) {
        _uiState.update { PreLabCanvasReducer.deleteElement(it, elementId) }
    }

    fun moveElement(elementId: String, newX: Float, newY: Float) {
        _uiState.update { PreLabCanvasReducer.moveElement(it, elementId, newX, newY) }
    }

    fun resizeElement(elementId: String, newWidth: Float, newHeight: Float) {
        _uiState.update { PreLabCanvasReducer.resizeElement(it, elementId, newWidth, newHeight) }
    }

    fun toggleStepChecked(elementId: String) {
        _uiState.update { PreLabCanvasReducer.toggleStepChecked(it, elementId) }
    }

    fun toggleBenchMode() {
        _uiState.update { PreLabCanvasReducer.toggleBenchMode(it) }
    }

    fun toggleShowGrid() {
        _uiState.update { PreLabCanvasReducer.toggleShowGrid(it) }
    }

    fun undo() {
        _uiState.update { PreLabCanvasReducer.undo(it) }
    }

    fun redo() {
        _uiState.update { PreLabCanvasReducer.redo(it) }
    }

    fun applyStandardSynthesisTemplate(templateTitle: String = _uiState.value.title) {
        _uiState.update { PreLabCanvasReducer.applyStandardSynthesisTemplate(it, templateTitle) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun clearExportState() {
        _uiState.update { it.copy(exportState = PreLabExportState.Idle) }
    }

    // --- Cross-Tool Import Bridges ---

    fun importMolSketchProject(project: SavedProject, transparentBackground: Boolean = true) {
        viewModelScope.launch {
            val result = PreLabAssetBridge.importMolSketchProjectToFile(
                context = getApplication(),
                project = project,
                transparentBackground = transparentBackground
            )
            result.onSuccess { path ->
                addImageElement(path, PreLabImageSource.MOLSKETCH, project.name)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = err.message ?: "Failed to import MolSketch drawing.")
                }
            }
        }
    }

    fun importLabSetupAsset(asset: PreLabSavedAsset) {
        viewModelScope.launch {
            val result = PreLabAssetBridge.importLabSetupAssetToFile(
                context = getApplication(),
                asset = asset
            )
            result.onSuccess { path ->
                addImageElement(path, PreLabImageSource.LABSETUP, asset.displayName)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = err.message ?: "Failed to import LabSetup image.")
                }
            }
        }
    }

    fun importGalleryImage(uri: Uri, caption: String? = null) {
        viewModelScope.launch {
            val result = PreLabAssetBridge.copyGalleryUriToInternalStorage(
                context = getApplication(),
                uri = uri
            )
            result.onSuccess { path ->
                addImageElement(path, PreLabImageSource.GALLERY, caption)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = err.message ?: "Failed to import gallery image.")
                }
            }
        }
    }

    fun importBitmapDirect(bitmap: Bitmap, sourceType: PreLabImageSource, caption: String? = null) {
        viewModelScope.launch {
            val result = PreLabAssetBridge.saveBitmapToAssetFile(
                context = getApplication(),
                bitmap = bitmap,
                sourceType = sourceType
            )
            result.onSuccess { path ->
                addImageElement(path, sourceType, caption)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = err.message ?: "Failed to import image bitmap.")
                }
            }
        }
    }

    /**
     * Checks [PreLabHandoffBridge] for a pending bitmap sent by MolSketch or LabSetup
     * and inserts it onto the canvas.
     */
    fun consumePendingHandoff() {
        val pending = PreLabHandoffBridge.consumePendingAsset() ?: return
        importBitmapDirect(pending.bitmap, pending.sourceType, pending.caption)
    }

    private fun addImageElement(
        localFilePath: String,
        sourceType: PreLabImageSource,
        caption: String?
    ) {
        val offset = ((_uiState.value.elements.size % 6) * 20f)
        val element = PreLabElement.ImageElement(
            x = 120f + offset,
            y = 260f + offset,
            width = 320f,
            height = 220f,
            localFilePath = localFilePath,
            sourceType = sourceType,
            caption = caption?.trim()?.takeIf { it.isNotEmpty() }
        )
        addElement(element)
        _uiState.update {
            it.copy(statusMessage = "Imported image from ${sourceType.name}")
        }
    }

    // --- Export Actions (SAF + Share Intent) ---

    fun exportPngToUri(uri: Uri) {
        val snapshot = _uiState.value
        _uiState.update { it.copy(exportState = PreLabExportState.Exporting) }
        viewModelScope.launch {
            val result = PreLabExporter.exportPngToUri(
                context = getApplication(),
                uri = uri,
                sheetTitle = snapshot.title,
                elements = snapshot.elements,
                showGrid = snapshot.showGrid
            )
            _uiState.update { state ->
                state.copy(
                    exportState = result.fold(
                        onSuccess = { PreLabExportState.Saved("PNG") },
                        onFailure = { PreLabExportState.Error(it.message ?: "PNG export failed.") }
                    )
                )
            }
        }
    }

    fun exportPdfToUri(uri: Uri) {
        val snapshot = _uiState.value
        _uiState.update { it.copy(exportState = PreLabExportState.Exporting) }
        viewModelScope.launch {
            val result = PreLabExporter.exportPdfToUri(
                context = getApplication(),
                uri = uri,
                sheetTitle = snapshot.title,
                elements = snapshot.elements,
                showGrid = snapshot.showGrid
            )
            _uiState.update { state ->
                state.copy(
                    exportState = result.fold(
                        onSuccess = { PreLabExportState.Saved("PDF") },
                        onFailure = { PreLabExportState.Error(it.message ?: "PDF export failed.") }
                    )
                )
            }
        }
    }

    fun prepareSharePng() {
        val snapshot = _uiState.value
        _uiState.update { it.copy(exportState = PreLabExportState.Exporting) }
        viewModelScope.launch {
            val result = PreLabExporter.createSharePngIntent(
                context = getApplication(),
                sheetTitle = snapshot.title,
                elements = snapshot.elements,
                showGrid = snapshot.showGrid
            )
            _uiState.update { state ->
                state.copy(
                    exportState = result.fold(
                        onSuccess = { PreLabExportState.ReadyToShare(it, "PNG") },
                        onFailure = { PreLabExportState.Error(it.message ?: "PNG share failed.") }
                    )
                )
            }
        }
    }

    fun prepareSharePdf() {
        val snapshot = _uiState.value
        _uiState.update { it.copy(exportState = PreLabExportState.Exporting) }
        viewModelScope.launch {
            val result = PreLabExporter.createSharePdfIntent(
                context = getApplication(),
                sheetTitle = snapshot.title,
                elements = snapshot.elements,
                showGrid = snapshot.showGrid
            )
            _uiState.update { state ->
                state.copy(
                    exportState = result.fold(
                        onSuccess = { PreLabExportState.ReadyToShare(it, "PDF") },
                        onFailure = { PreLabExportState.Error(it.message ?: "PDF share failed.") }
                    )
                )
            }
        }
    }
}
