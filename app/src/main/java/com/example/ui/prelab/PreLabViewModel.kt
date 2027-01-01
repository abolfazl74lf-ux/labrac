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
import com.example.ui.prelab.bridge.PreLabInsertBridge
import com.example.ui.prelab.bridge.PreLabInsertResult
import com.example.ui.prelab.bridge.PreLabSavedAsset
import com.example.ui.prelab.data.ArrowStyle
import com.example.ui.prelab.data.PreLabCanvasDefaults
import com.example.ui.prelab.data.PreLabElement
import com.example.ui.prelab.data.PreLabImageSource
import com.example.ui.prelab.data.PreLabRect
import com.example.ui.prelab.data.PreLabRepository
import com.example.ui.prelab.data.PreLabSheetEntity
import com.example.ui.prelab.export.PreLabExporter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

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
    val canvasBounds: PreLabRect = PreLabRect(
        0f,
        0f,
        PreLabCanvasDefaults.WORKSPACE_INITIAL_WIDTH,
        PreLabCanvasDefaults.WORKSPACE_INITIAL_HEIGHT
    ),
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
 * Pure Kotlin state reducer supporting incremental world-space dragging/resizing,
 * arrow endpoint & curve-handle manipulation, single-undo-per-gesture snapshots,
 * snap-on-commit, and 4-direction auto-expanding canvas bounds.
 */
object PreLabCanvasReducer {
    const val MAX_UNDO_HISTORY = 30
    const val MIN_ELEMENT_WIDTH = 64f
    const val MIN_ELEMENT_HEIGHT = 44f
    const val MIN_SAFETY_WIDTH = 180f
    const val MIN_SAFETY_HEIGHT = 88f
    const val MIN_TABLE_WIDTH = 200f

    fun pushUndo(state: PreLabUiState, nextElements: List<PreLabElement>): PreLabUiState {
        val nextUndo = (state.undoStack + listOf(state.elements)).takeLast(MAX_UNDO_HISTORY)
        return state.copy(
            elements = nextElements,
            canvasBounds = PreLabCanvasDefaults.expandBoundsIfNeeded(state.canvasBounds, nextElements),
            undoStack = nextUndo,
            redoStack = emptyList(),
            hasUnsavedChanges = true
        )
    }

    /** Captures a single undo snapshot before a continuous drag/resize gesture begins. */
    fun beginGestureSnapshot(state: PreLabUiState): PreLabUiState {
        val nextUndo = (state.undoStack + listOf(state.elements)).takeLast(MAX_UNDO_HISTORY)
        return state.copy(
            undoStack = nextUndo,
            redoStack = emptyList()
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

    /**
     * Stably orders [elements] by ascending [PreLabElement.zIndex] and normalizes indices to `0..N-1`
     * so repeated Arrange actions never cause unbounded growth or ambiguous ties.
     */
    fun normalizeZIndices(elements: List<PreLabElement>): List<PreLabElement> {
        if (elements.isEmpty()) return emptyList()
        return elements
            .withIndex()
            .sortedWith(compareBy<IndexedValue<PreLabElement>> { it.value.zIndex }.thenBy { it.index })
            .mapIndexed { newZ, indexed -> indexed.value.copyTransform(zIndex = newZ) }
    }

    fun canBringForward(elements: List<PreLabElement>, elementId: String): Boolean {
        val ordered = normalizeZIndices(elements)
        val idx = ordered.indexOfFirst { it.id == elementId }
        return idx != -1 && idx < ordered.lastIndex
    }

    fun canSendBackward(elements: List<PreLabElement>, elementId: String): Boolean {
        val ordered = normalizeZIndices(elements)
        val idx = ordered.indexOfFirst { it.id == elementId }
        return idx > 0
    }

    fun bringToFront(state: PreLabUiState, elementId: String): PreLabUiState {
        val ordered = normalizeZIndices(state.elements)
        val idx = ordered.indexOfFirst { it.id == elementId }
        if (idx == -1 || idx == ordered.lastIndex) return state
        val target = ordered[idx]
        val reordered = (ordered.filterIndexed { i, _ -> i != idx } + target)
            .mapIndexed { newZ, el -> el.copyTransform(zIndex = newZ) }
        return pushUndo(state, reordered)
    }

    fun sendToBack(state: PreLabUiState, elementId: String): PreLabUiState {
        val ordered = normalizeZIndices(state.elements)
        val idx = ordered.indexOfFirst { it.id == elementId }
        if (idx <= 0) return state
        val target = ordered[idx]
        val reordered = (listOf(target) + ordered.filterIndexed { i, _ -> i != idx })
            .mapIndexed { newZ, el -> el.copyTransform(zIndex = newZ) }
        return pushUndo(state, reordered)
    }

    fun bringForward(state: PreLabUiState, elementId: String): PreLabUiState {
        val ordered = normalizeZIndices(state.elements).toMutableList()
        val idx = ordered.indexOfFirst { it.id == elementId }
        if (idx == -1 || idx == ordered.lastIndex) return state
        val current = ordered[idx]
        val above = ordered[idx + 1]
        ordered[idx] = above
        ordered[idx + 1] = current
        val reordered = ordered.mapIndexed { newZ, el -> el.copyTransform(zIndex = newZ) }
        return pushUndo(state, reordered)
    }

    fun sendBackward(state: PreLabUiState, elementId: String): PreLabUiState {
        val ordered = normalizeZIndices(state.elements).toMutableList()
        val idx = ordered.indexOfFirst { it.id == elementId }
        if (idx <= 0) return state
        val current = ordered[idx]
        val below = ordered[idx - 1]
        ordered[idx - 1] = current
        ordered[idx] = below
        val reordered = ordered.mapIndexed { newZ, el -> el.copyTransform(zIndex = newZ) }
        return pushUndo(state, reordered)
    }

    /**
     * Moves any canvas element (including ArrowConnectorElement + its endpoints & curve handle)
     * by an incremental world-space delta WITHOUT clamping to a small fixed page or spamming undo.
     */
    fun moveItemBy(state: PreLabUiState, elementId: String, dx: Float, dy: Float): PreLabUiState {
        if (dx == 0f && dy == 0f) return state
        val idx = state.elements.indexOfFirst { it.id == elementId }
        if (idx == -1) return state
        val existing = state.elements[idx]
        val moved = when (existing) {
            is PreLabElement.ArrowConnectorElement -> existing.withEndpoints(
                newStartX = existing.startX + dx,
                newStartY = existing.startY + dy,
                newEndX = existing.endX + dx,
                newEndY = existing.endY + dy,
                newControlX = existing.controlX + dx,
                newControlY = existing.controlY + dy,
                newHasCustomControl = existing.hasCustomControl
            )
            else -> existing.copyTransform(x = existing.x + dx, y = existing.y + dy)
        }
        val nextList = state.elements.toMutableList().apply { set(idx, moved) }
        return state.copy(
            elements = nextList,
            canvasBounds = PreLabCanvasDefaults.expandBoundsIfNeeded(state.canvasBounds, nextList),
            hasUnsavedChanges = true
        )
    }

    /** Absolute move helper (records undo cleanly) for programmatic moves & unit tests. */
    fun moveElement(state: PreLabUiState, elementId: String, newX: Float, newY: Float): PreLabUiState {
        val existing = state.elements.firstOrNull { it.id == elementId } ?: return state
        if (existing.x == newX && existing.y == newY) return state
        return updateElement(state, existing.copyTransform(x = newX, y = newY))
    }

    /**
     * Resizes any box-like element incrementally during a live resize-handle drag (no undo spam).
     * Only [PreLabElement.ImageElement] resizes in 2D (preserving aspect ratio); text/step/safety/table
     * cards resize horizontally while their height hugs actual content automatically.
     */
    fun resizeItemBy(state: PreLabUiState, elementId: String, dw: Float, dh: Float): PreLabUiState {
        if (dw == 0f && dh == 0f) return state
        val idx = state.elements.indexOfFirst { it.id == elementId }
        if (idx == -1) return state
        val existing = state.elements[idx]
        if (existing is PreLabElement.ArrowConnectorElement) return state

        val minW = when (existing) {
            is PreLabElement.SafetyBadgeElement -> MIN_SAFETY_WIDTH
            is PreLabElement.ReagentTableElement -> MIN_TABLE_WIDTH
            else -> MIN_ELEMENT_WIDTH
        }
        val minH = if (existing is PreLabElement.SafetyBadgeElement) MIN_SAFETY_HEIGHT else MIN_ELEMENT_HEIGHT
        val (nextW, nextH) = if (existing is PreLabElement.ImageElement && existing.height > 1f) {
            val aspect = existing.width / existing.height
            val candidateW = (existing.width + dw).coerceAtLeast(minW)
            val candidateH = (existing.height + dh).coerceAtLeast(minH)
            val scaledW = if (kotlin.math.abs(dw) >= kotlin.math.abs(dh)) candidateW else candidateH * aspect
            val clampedW = maxOf(scaledW, minW, minH * aspect)
            clampedW to (clampedW / aspect)
        } else {
            (existing.width + dw).coerceAtLeast(minW) to existing.height
        }
        if (nextW == existing.width && nextH == existing.height) return state

        val nextList = state.elements.toMutableList().apply {
            set(idx, existing.copyTransform(width = nextW, height = nextH))
        }
        return state.copy(
            elements = nextList,
            canvasBounds = PreLabCanvasDefaults.expandBoundsIfNeeded(state.canvasBounds, nextList),
            hasUnsavedChanges = true
        )
    }

    fun resizeElement(
        state: PreLabUiState,
        elementId: String,
        newWidth: Float,
        newHeight: Float
    ): PreLabUiState {
        val existing = state.elements.firstOrNull { it.id == elementId } ?: return state
        val minW = if (existing is PreLabElement.SafetyBadgeElement) MIN_SAFETY_WIDTH else MIN_ELEMENT_WIDTH
        val minH = if (existing is PreLabElement.SafetyBadgeElement) MIN_SAFETY_HEIGHT else MIN_ELEMENT_HEIGHT
        val clampedW = newWidth.coerceAtLeast(minW)
        val clampedH = newHeight.coerceAtLeast(minH)
        if (existing.width == clampedW && existing.height == clampedH) return state
        return updateElement(state, existing.copyTransform(width = clampedW, height = clampedH))
    }

    fun moveArrowStartBy(state: PreLabUiState, arrowId: String, dx: Float, dy: Float): PreLabUiState {
        val idx = state.elements.indexOfFirst { it.id == arrowId }
        val arrow = state.elements.getOrNull(idx) as? PreLabElement.ArrowConnectorElement ?: return state
        val moved = arrow.withEndpoints(
            newStartX = arrow.startX + dx,
            newStartY = arrow.startY + dy
        )
        val nextList = state.elements.toMutableList().apply { set(idx, moved) }
        return state.copy(
            elements = nextList,
            canvasBounds = PreLabCanvasDefaults.expandBoundsIfNeeded(state.canvasBounds, nextList),
            hasUnsavedChanges = true
        )
    }

    fun moveArrowEndBy(state: PreLabUiState, arrowId: String, dx: Float, dy: Float): PreLabUiState {
        val idx = state.elements.indexOfFirst { it.id == arrowId }
        val arrow = state.elements.getOrNull(idx) as? PreLabElement.ArrowConnectorElement ?: return state
        val moved = arrow.withEndpoints(
            newEndX = arrow.endX + dx,
            newEndY = arrow.endY + dy
        )
        val nextList = state.elements.toMutableList().apply { set(idx, moved) }
        return state.copy(
            elements = nextList,
            canvasBounds = PreLabCanvasDefaults.expandBoundsIfNeeded(state.canvasBounds, nextList),
            hasUnsavedChanges = true
        )
    }

    fun moveArrowControlBy(state: PreLabUiState, arrowId: String, dx: Float, dy: Float): PreLabUiState {
        val idx = state.elements.indexOfFirst { it.id == arrowId }
        val arrow = state.elements.getOrNull(idx) as? PreLabElement.ArrowConnectorElement ?: return state
        val (currCx, currCy) = arrow.resolvedControlPoint()
        val moved = arrow.withEndpoints(
            newControlX = currCx + dx,
            newControlY = currCy + dy,
            newHasCustomControl = true
        ).copy(arrowStyle = ArrowStyle.CURVED)
        val nextList = state.elements.toMutableList().apply { set(idx, moved) }
        return state.copy(
            elements = nextList,
            canvasBounds = PreLabCanvasDefaults.expandBoundsIfNeeded(state.canvasBounds, nextList),
            hasUnsavedChanges = true
        )
    }

    /** Snaps an item's coordinates/endpoints cleanly to the grid ONLY at drag end. */
    fun snapItemToGrid(
        state: PreLabUiState,
        elementId: String,
        gridStep: Float = PreLabCanvasDefaults.SNAP_STEP
    ): PreLabUiState {
        if (gridStep <= 0f) return state
        val idx = state.elements.indexOfFirst { it.id == elementId }
        if (idx == -1) return state
        fun snap(v: Float): Float = (v / gridStep).roundToInt() * gridStep
        val existing = state.elements[idx]
        val snapped = when (existing) {
            is PreLabElement.ArrowConnectorElement -> existing.withEndpoints(
                newStartX = snap(existing.startX),
                newStartY = snap(existing.startY),
                newEndX = snap(existing.endX),
                newEndY = snap(existing.endY),
                newControlX = if (existing.hasCustomControl) snap(existing.controlX) else existing.controlX,
                newControlY = if (existing.hasCustomControl) snap(existing.controlY) else existing.controlY
            )
            is PreLabElement.ImageElement -> existing.copyTransform(
                x = snap(existing.x),
                y = snap(existing.y),
                width = snap(existing.width).coerceAtLeast(MIN_ELEMENT_WIDTH),
                height = snap(existing.height).coerceAtLeast(MIN_ELEMENT_HEIGHT)
            )
            else -> existing.copyTransform(
                x = snap(existing.x),
                y = snap(existing.y),
                width = snap(existing.width).coerceAtLeast(
                    when (existing) {
                        is PreLabElement.SafetyBadgeElement -> MIN_SAFETY_WIDTH
                        is PreLabElement.ReagentTableElement -> MIN_TABLE_WIDTH
                        else -> MIN_ELEMENT_WIDTH
                    }
                )
            )
        }
        val nextList = state.elements.toMutableList().apply { set(idx, snapped) }
        return state.copy(
            elements = nextList,
            canvasBounds = PreLabCanvasDefaults.expandBoundsIfNeeded(state.canvasBounds, nextList),
            hasUnsavedChanges = true
        )
    }

    /** Removes a no-op gesture snapshot if a tap didn't actually change element geometry. */
    fun pruneUnchangedSnapshot(state: PreLabUiState): PreLabUiState {
        val last = state.undoStack.lastOrNull() ?: return state
        return if (last == state.elements) {
            state.copy(undoStack = state.undoStack.dropLast(1))
        } else {
            state
        }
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
            canvasBounds = PreLabCanvasDefaults.expandBoundsIfNeeded(state.canvasBounds, previous),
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
            canvasBounds = PreLabCanvasDefaults.expandBoundsIfNeeded(state.canvasBounds, restored),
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
 * ViewModel powering the Pre-Lab Sheet Designer.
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
                canvasBounds = PreLabRect(
                    0f,
                    0f,
                    PreLabCanvasDefaults.WORKSPACE_INITIAL_WIDTH,
                    PreLabCanvasDefaults.WORKSPACE_INITIAL_HEIGHT
                ),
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
            val baseBounds = PreLabRect(
                0f,
                0f,
                PreLabCanvasDefaults.WORKSPACE_INITIAL_WIDTH,
                PreLabCanvasDefaults.WORKSPACE_INITIAL_HEIGHT
            )
            _uiState.update {
                it.copy(
                    currentSheetId = sheet.id,
                    currentSheetCreatedAt = sheet.createdAt,
                    title = sheet.title,
                    linkedTaskId = sheet.linkedTaskId,
                    elements = decoded,
                    canvasBounds = PreLabCanvasDefaults.expandBoundsIfNeeded(baseBounds, decoded),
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
        saveCurrentSheetNow(showToast = true, onComplete = null)
    }

    /**
     * Immediately persists the active Pre-Lab sheet (used before navigating into MolSketch/LabSetup
     * and right after inserting a returned diagram) without wiping in-memory state.
     */
    fun saveCurrentSheetNow(
        showToast: Boolean = false,
        onComplete: ((String) -> Unit)? = null
    ) {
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
                    statusMessage = if (showToast) "Saved Pre-Lab sheet" else it.statusMessage
                )
            }
            onComplete?.invoke(saved.id)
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

    fun bringToFront(elementId: String) {
        val before = _uiState.value.elements
        _uiState.update { PreLabCanvasReducer.bringToFront(it, elementId) }
        if (_uiState.value.elements !== before) {
            saveCurrentSheetNow(showToast = false)
        }
    }

    fun bringForward(elementId: String) {
        val before = _uiState.value.elements
        _uiState.update { PreLabCanvasReducer.bringForward(it, elementId) }
        if (_uiState.value.elements !== before) {
            saveCurrentSheetNow(showToast = false)
        }
    }

    fun sendBackward(elementId: String) {
        val before = _uiState.value.elements
        _uiState.update { PreLabCanvasReducer.sendBackward(it, elementId) }
        if (_uiState.value.elements !== before) {
            saveCurrentSheetNow(showToast = false)
        }
    }

    fun sendToBack(elementId: String) {
        val before = _uiState.value.elements
        _uiState.update { PreLabCanvasReducer.sendToBack(it, elementId) }
        if (_uiState.value.elements !== before) {
            saveCurrentSheetNow(showToast = false)
        }
    }

    fun beginGesture(elementId: String? = null) {
        _uiState.update { state ->
            val withSelection = if (elementId != null) state.copy(selectedElementId = elementId) else state
            PreLabCanvasReducer.beginGestureSnapshot(withSelection)
        }
    }

    fun moveItemBy(elementId: String, dx: Float, dy: Float) {
        _uiState.update { PreLabCanvasReducer.moveItemBy(it, elementId, dx, dy) }
    }

    fun resizeItemBy(elementId: String, dw: Float, dh: Float) {
        _uiState.update { PreLabCanvasReducer.resizeItemBy(it, elementId, dw, dh) }
    }

    fun moveArrowStartBy(arrowId: String, dx: Float, dy: Float) {
        _uiState.update { PreLabCanvasReducer.moveArrowStartBy(it, arrowId, dx, dy) }
    }

    fun moveArrowEndBy(arrowId: String, dx: Float, dy: Float) {
        _uiState.update { PreLabCanvasReducer.moveArrowEndBy(it, arrowId, dx, dy) }
    }

    fun moveArrowControlBy(arrowId: String, dx: Float, dy: Float) {
        _uiState.update { PreLabCanvasReducer.moveArrowControlBy(it, arrowId, dx, dy) }
    }

    fun finishGesture(elementId: String, snapToGrid: Boolean) {
        _uiState.update { state ->
            val maybeSnapped = if (snapToGrid) {
                PreLabCanvasReducer.snapItemToGrid(state, elementId)
            } else {
                state
            }
            PreLabCanvasReducer.pruneUnchangedSnapshot(maybeSnapped)
        }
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

    fun consumePendingHandoff() {
        val pending = PreLabHandoffBridge.consumePendingAsset() ?: return
        importBitmapDirect(pending.bitmap, pending.sourceType, pending.caption)
    }

    /**
     * Handles a diagram returned from MolSketch or LabSetup Insert mode:
     * validates the PNG path, sizes it to its natural aspect ratio, centers it in the
     * active viewport, selects it, shows a confirmation snackbar, and auto-saves the sheet.
     */
    fun applyInsertedDiagram(
        result: PreLabInsertResult,
        fallbackCenterX: Float? = null,
        fallbackCenterY: Float? = null
    ) {
        val app = getApplication<Application>()
        if (!PreLabAssetBridge.isSafePreLabAssetPath(app, result.imageFilePath)) {
            _uiState.update { it.copy(statusMessage = "Could not load inserted diagram.") }
            return
        }
        val dims = PreLabAssetBridge.readImageDimensions(result.imageFilePath)
        val (dispW, dispH) = PreLabAssetBridge.computeDiagramDisplaySize(
            bitmapWidth = dims?.first ?: 320,
            bitmapHeight = dims?.second ?: 220
        )
        val centerX = result.targetCenterX ?: fallbackCenterX
        val centerY = result.targetCenterY ?: fallbackCenterY
        val targetX = if (centerX != null) centerX - dispW / 2f else 120f
        val targetY = if (centerY != null) centerY - dispH / 2f else 220f

        val label = result.label.trim().takeIf { it.isNotEmpty() }
        val isDiagramTransparent = result.sourceType == PreLabImageSource.MOLSKETCH ||
            result.sourceType == PreLabImageSource.LABSETUP
        val element = PreLabElement.ImageElement(
            x = targetX,
            y = targetY,
            width = dispW,
            height = dispH,
            localFilePath = result.imageFilePath,
            sourceType = result.sourceType,
            caption = label,
            isTransparent = isDiagramTransparent,
            showBorder = !isDiagramTransparent
        )
        addElement(element)
        val sourceLabel = when (result.sourceType) {
            PreLabImageSource.MOLSKETCH -> "MolSketch"
            PreLabImageSource.LABSETUP -> "LabSetup"
            PreLabImageSource.GALLERY -> "Gallery"
        }
        _uiState.update { it.copy(statusMessage = "Inserted from $sourceLabel") }
        PreLabInsertBridge.clear()
        saveCurrentSheetNow(showToast = false)
    }

    private fun addImageElement(
        localFilePath: String,
        sourceType: PreLabImageSource,
        caption: String?
    ) {
        val dims = PreLabAssetBridge.readImageDimensions(localFilePath)
        val (dispW, dispH) = PreLabAssetBridge.computeDiagramDisplaySize(
            bitmapWidth = dims?.first ?: 320,
            bitmapHeight = dims?.second ?: 220
        )
        val offset = ((_uiState.value.elements.size % 6) * 24f)
        val isDiagramTransparent = sourceType == PreLabImageSource.MOLSKETCH ||
            sourceType == PreLabImageSource.LABSETUP
        val element = PreLabElement.ImageElement(
            x = 120f + offset,
            y = 260f + offset,
            width = dispW,
            height = dispH,
            localFilePath = localFilePath,
            sourceType = sourceType,
            caption = caption?.trim()?.takeIf { it.isNotEmpty() },
            isTransparent = isDiagramTransparent,
            showBorder = !isDiagramTransparent
        )
        addElement(element)
        val sourceLabel = when (sourceType) {
            PreLabImageSource.MOLSKETCH -> "MolSketch"
            PreLabImageSource.LABSETUP -> "LabSetup"
            PreLabImageSource.GALLERY -> "Gallery"
        }
        _uiState.update {
            it.copy(statusMessage = "Inserted from $sourceLabel")
        }
    }

    // --- Export Actions (1:1 High-Res Compose Capture -> SAF / Share Intent) ---

    fun exportCapturedPngToUri(uri: Uri, bitmap: Bitmap) {
        _uiState.update { it.copy(exportState = PreLabExportState.Exporting) }
        viewModelScope.launch {
            val result = PreLabExporter.saveBitmapAsPngToUri(
                context = getApplication(),
                uri = uri,
                bitmap = bitmap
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

    fun exportCapturedPdfToUri(uri: Uri, bitmap: Bitmap) {
        _uiState.update { it.copy(exportState = PreLabExportState.Exporting) }
        viewModelScope.launch {
            val result = PreLabExporter.saveBitmapAsPdfToUri(
                context = getApplication(),
                uri = uri,
                bitmap = bitmap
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

    fun shareCapturedPng(bitmap: Bitmap) {
        val snapshot = _uiState.value
        _uiState.update { it.copy(exportState = PreLabExportState.Exporting) }
        viewModelScope.launch {
            val result = PreLabExporter.createShareBitmapPngIntent(
                context = getApplication(),
                sheetTitle = snapshot.title,
                bitmap = bitmap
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

    fun shareCapturedPdf(bitmap: Bitmap) {
        val snapshot = _uiState.value
        _uiState.update { it.copy(exportState = PreLabExportState.Exporting) }
        viewModelScope.launch {
            val result = PreLabExporter.createShareBitmapPdfIntent(
                context = getApplication(),
                sheetTitle = snapshot.title,
                bitmap = bitmap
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

    fun reportExportError(message: String) {
        _uiState.update { it.copy(exportState = PreLabExportState.Error(message)) }
    }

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
