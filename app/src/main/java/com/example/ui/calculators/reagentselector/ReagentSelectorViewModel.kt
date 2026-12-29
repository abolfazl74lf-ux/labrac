package com.example.ui.calculators.reagentselector

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.BlockType
import com.example.data.db.DatabaseProvider
import com.example.data.db.LabNote
import com.example.data.db.LabNoteRepository
import com.example.data.db.NoteBlock
import com.example.data.reagents.ChemicalReagent
import com.example.data.reagents.ReagentCategory
import com.example.data.reagents.ReagentRepository
import com.example.data.reagents.SyntheticTransformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CompareReagentSelection(
    val itemKey: String,
    val reagent: ChemicalReagent
)

class ReagentSelectorViewModel(application: Application) : AndroidViewModel(application) {
    val repository = ReagentRepository()
    private val noteRepository = LabNoteRepository(DatabaseProvider.getDatabase(application).labNoteDao())
    private val reagentsMap: Map<String, ChemicalReagent> = repository.reagents.associateBy { it.id }

    val availableSourceGroups: List<String> =
        ReagentDiscoveryEngine.availableSourceGroups(repository.transformations)
    val availableCompatibleGroups: List<String> =
        ReagentDiscoveryEngine.availableCompatibleGroups(repository.reagents)
    val availableUnreactiveGroups: List<String> =
        ReagentDiscoveryEngine.availableUnreactiveGroups(repository.reagents)

    private val _uiState = MutableStateFlow(ReagentSelectorUiState())
    val uiState: StateFlow<ReagentSelectorUiState> = _uiState.asStateFlow()

    init {
        refreshReagents()
        refreshTransformations()
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        refreshReagents()
        refreshTransformations()
    }

    fun onCategorySelected(category: ReagentCategory?) {
        _uiState.update { it.copy(selectedCategory = category) }
        refreshReagents()
    }

    fun onTransformationCategorySelected(category: String?) {
        _uiState.update { it.copy(selectedTransformationCategory = category) }
        refreshTransformations()
    }

    fun onFromGroupSelected(group: String?) {
        _uiState.update { it.copy(fromGroup = group) }
        refreshTransformations()
    }

    fun onToGroupSelected(group: String?) {
        _uiState.update { it.copy(toGroup = group) }
        refreshTransformations()
    }

    fun clearFromToFilter() {
        _uiState.update { it.copy(fromGroup = null, toGroup = null) }
        refreshTransformations()
    }

    fun showAllFromSelectedSource() {
        _uiState.update { it.copy(toGroup = null, selectedTransformationCategory = null, searchQuery = "") }
        refreshTransformations()
    }

    fun onMustReactWithSelected(group: String?) {
        _uiState.update { it.copy(mustReactWith = group) }
        refreshReagents()
    }

    fun onMustLeaveUntouchedSelected(group: String?) {
        _uiState.update { it.copy(mustLeaveUntouched = group) }
        refreshReagents()
    }

    fun clearChemoselectivityFilter() {
        _uiState.update { it.copy(mustReactWith = null, mustLeaveUntouched = null) }
        refreshReagents()
    }

    fun onTabSelected(index: Int) {
        _uiState.update { it.copy(selectedTabIndex = index.coerceIn(0, 1)) }
    }

    /**
     * Toggles a reagent inside the side-by-side compare tray (max 3).
     * Returns false if the user attempted to add a 4th reagent.
     */
    fun toggleCompareReagent(itemKey: String, reagent: ChemicalReagent): Boolean {
        val current = _uiState.value.compareSelections
        val exists = current.any { it.itemKey == itemKey }
        return if (exists) {
            _uiState.update { it.copy(compareSelections = current.filterNot { item -> item.itemKey == itemKey }) }
            true
        } else if (current.size >= 3) {
            false
        } else {
            _uiState.update { it.copy(compareSelections = current + CompareReagentSelection(itemKey, reagent)) }
            true
        }
    }

    fun clearCompareSelections() {
        _uiState.update { it.copy(compareSelections = emptyList()) }
    }

    fun resetAllFilters() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                selectedCategory = null,
                selectedTransformationCategory = null,
                fromGroup = null,
                toGroup = null,
                mustReactWith = null,
                mustLeaveUntouched = null
            )
        }
        refreshReagents()
        refreshTransformations()
    }

    fun jumpToReagent(reagentId: String) {
        _uiState.update {
            it.copy(
                selectedTabIndex = 0,
                searchQuery = "",
                selectedCategory = null,
                mustReactWith = null,
                mustLeaveUntouched = null,
                pendingJumpReagentId = reagentId
            )
        }
        refreshReagents()
    }

    fun jumpToTransformation(transformationId: String) {
        _uiState.update {
            it.copy(
                selectedTabIndex = 1,
                searchQuery = "",
                selectedTransformationCategory = null,
                fromGroup = null,
                toGroup = null,
                pendingJumpTransformationId = transformationId
            )
        }
        refreshTransformations()
    }

    fun consumePendingJumpReagent() {
        _uiState.update { it.copy(pendingJumpReagentId = null) }
    }

    fun consumePendingJumpTransformation() {
        _uiState.update { it.copy(pendingJumpTransformationId = null) }
    }

    fun saveReagentToNotebook(
        reagent: ChemicalReagent,
        categoryLabel: String,
        onDone: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val saved = try {
                withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis()
                    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(now))
                    val (title, body) = ReagentNoteFormatter.formatReagentProtocolNote(
                        reagent = reagent,
                        categoryLabel = categoryLabel,
                        timestampText = dateStr
                    )
                    noteRepository.insertNote(
                        LabNote(
                            title = title,
                            blocks = listOf(NoteBlock(type = BlockType.TEXT, textContent = body)),
                            timestamp = now
                        )
                    )
                }
                true
            } catch (_: Exception) {
                false
            }
            onDone(saved)
        }
    }

    fun saveTransformationToNotebook(
        transformation: SyntheticTransformation,
        onDone: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val saved = try {
                withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis()
                    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(now))
                    val (title, body) = ReagentNoteFormatter.formatTransformationPlanNote(
                        transformation = transformation,
                        reagentsMap = reagentsMap,
                        timestampText = dateStr
                    )
                    noteRepository.insertNote(
                        LabNote(
                            title = title,
                            blocks = listOf(NoteBlock(type = BlockType.TEXT, textContent = body)),
                            timestamp = now
                        )
                    )
                }
                true
            } catch (_: Exception) {
                false
            }
            onDone(saved)
        }
    }

    private fun refreshReagents() {
        viewModelScope.launch {
            val state = _uiState.value
            val base = ReagentNoteFormatter.searchReagentsNormalized(
                reagents = repository.reagents,
                query = state.searchQuery,
                category = state.selectedCategory
            )
            val filtered = ReagentDiscoveryEngine.filterReagentsByChemoselectivity(
                reagents = base,
                mustReactWith = state.mustReactWith,
                mustLeaveUntouched = state.mustLeaveUntouched
            )
            _uiState.update { it.copy(reagents = filtered) }
        }
    }

    private fun refreshTransformations() {
        viewModelScope.launch {
            val state = _uiState.value
            val base = ReagentNoteFormatter.searchTransformationsNormalized(
                transformations = repository.transformations,
                query = state.searchQuery,
                reagentsMap = reagentsMap
            )
            val filtered = ReagentDiscoveryEngine.filterTransformations(
                transformations = base,
                selectedCategory = state.selectedTransformationCategory,
                fromGroup = state.fromGroup,
                toGroup = state.toGroup
            )
            _uiState.update { it.copy(transformations = filtered) }
        }
    }
}

data class ReagentSelectorUiState(
    val searchQuery: String = "",
    val selectedCategory: ReagentCategory? = null,
    val selectedTransformationCategory: String? = null,
    val fromGroup: String? = null,
    val toGroup: String? = null,
    val mustReactWith: String? = null,
    val mustLeaveUntouched: String? = null,
    val selectedTabIndex: Int = 0,
    val reagents: List<ChemicalReagent> = emptyList(),
    val transformations: List<SyntheticTransformation> = emptyList(),
    val compareSelections: List<CompareReagentSelection> = emptyList(),
    val pendingJumpReagentId: String? = null,
    val pendingJumpTransformationId: String? = null
) {
    val activeChemoselectivityCount: Int
        get() = (if (mustReactWith != null) 1 else 0) + (if (mustLeaveUntouched != null) 1 else 0)
}
