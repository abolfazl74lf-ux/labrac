package com.example.ui.databases

import android.content.Context
import androidx.lifecycle.ViewModel
import com.example.data.databases.ChemicalDatabaseItem
import com.example.data.databases.DatabaseAccessType
import com.example.data.databases.DatabaseCategory
import com.example.data.databases.DatabasePreferencesStore
import com.example.data.databases.DatabaseRepository
import com.example.data.databases.isValidHttpUrl
import com.example.data.databases.normalizeDatabaseUrl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

class ChemicalDatabasesViewModel(
    private val repository: DatabaseRepository = DatabaseRepository()
) : ViewModel() {

    private var preferencesStore: DatabasePreferencesStore? = null

    private val _uiState = MutableStateFlow(
        ChemicalDatabasesUiState(
            databases = repository.filterDatabases(
                query = "",
                category = null,
                pinnedOnly = false,
                pinnedIds = emptySet(),
                customDatabases = emptyList()
            )
        )
    )
    val uiState: StateFlow<ChemicalDatabasesUiState> = _uiState.asStateFlow()

    fun initialize(context: Context) {
        if (preferencesStore != null) return
        val store = DatabasePreferencesStore.fromContext(context)
        preferencesStore = store
        val pinned = store.loadPinnedIds()
        val custom = store.loadCustomDatabases()
        _uiState.update { state ->
            state.copy(
                pinnedIds = pinned,
                customDatabases = custom
            ).withRefreshedList(repository)
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { state ->
            state.copy(searchQuery = query).withRefreshedList(repository)
        }
    }

    fun onCategorySelected(category: DatabaseCategory?) {
        _uiState.update { state ->
            state.copy(selectedCategory = category).withRefreshedList(repository)
        }
    }

    fun togglePinnedOnly() {
        _uiState.update { state ->
            state.copy(pinnedOnly = !state.pinnedOnly).withRefreshedList(repository)
        }
    }

    fun onTagClicked(tag: String) {
        _uiState.update { state ->
            state.copy(searchQuery = tag).withRefreshedList(repository)
        }
    }

    fun togglePin(databaseId: String) {
        _uiState.update { state ->
            val updatedPins = if (databaseId in state.pinnedIds) {
                state.pinnedIds - databaseId
            } else {
                state.pinnedIds + databaseId
            }
            preferencesStore?.savePinnedIds(updatedPins)
            state.copy(pinnedIds = updatedPins).withRefreshedList(repository)
        }
    }

    fun saveCustomDatabase(
        existingId: String?,
        name: String,
        url: String,
        category: DatabaseCategory,
        tagsRaw: String,
        description: String,
        accessType: DatabaseAccessType,
        searchUrlTemplateRaw: String
    ): Boolean {
        val cleanName = name.trim()
        val normalizedUrl = normalizeDatabaseUrl(url)
        if (cleanName.isEmpty() || !isValidHttpUrl(normalizedUrl)) return false

        val normalizedSearch = searchUrlTemplateRaw.trim().let { raw ->
            if (raw.isEmpty()) "" else normalizeDatabaseUrl(raw)
        }
        if (normalizedSearch.isNotEmpty() &&
            (!normalizedSearch.contains("%s") || !isValidHttpUrl(normalizedSearch.replace("%s", "aspirin")))
        ) {
            return false
        }

        val parsedTags = tagsRaw
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .ifEmpty { listOf(category.displayName) }

        val cleanDescription = description.trim()
            .ifEmpty { "Custom ${category.displayName.lowercase()} portal added to your reference list." }

        val itemId = existingId ?: "custom_${UUID.randomUUID()}"
        val item = ChemicalDatabaseItem(
            id = itemId,
            name = cleanName,
            description = cleanDescription,
            category = category,
            supportTags = parsedTags,
            searchUrlTemplate = normalizedSearch,
            mainUrl = normalizedUrl,
            accessType = accessType,
            isCustom = true
        )

        _uiState.update { state ->
            val updatedCustom = if (existingId != null && state.customDatabases.any { it.id == existingId }) {
                state.customDatabases.map { if (it.id == existingId) item else it }
            } else {
                state.customDatabases + item
            }
            preferencesStore?.saveCustomDatabases(updatedCustom)
            state.copy(customDatabases = updatedCustom).withRefreshedList(repository)
        }
        return true
    }

    fun deleteCustomDatabase(id: String) {
        _uiState.update { state ->
            val updatedCustom = state.customDatabases.filterNot { it.id == id }
            val updatedPins = state.pinnedIds - id
            preferencesStore?.saveCustomDatabases(updatedCustom)
            if (updatedPins != state.pinnedIds) {
                preferencesStore?.savePinnedIds(updatedPins)
            }
            state.copy(
                customDatabases = updatedCustom,
                pinnedIds = updatedPins
            ).withRefreshedList(repository)
        }
    }

    fun clearFilters() {
        _uiState.update { state ->
            state.copy(
                searchQuery = "",
                selectedCategory = null,
                pinnedOnly = false
            ).withRefreshedList(repository)
        }
    }
}

private fun ChemicalDatabasesUiState.withRefreshedList(
    repository: DatabaseRepository
): ChemicalDatabasesUiState = copy(
    databases = repository.filterDatabases(
        query = searchQuery,
        category = selectedCategory,
        pinnedOnly = pinnedOnly,
        pinnedIds = pinnedIds,
        customDatabases = customDatabases
    )
)

data class ChemicalDatabasesUiState(
    val searchQuery: String = "",
    val selectedCategory: DatabaseCategory? = null,
    val pinnedOnly: Boolean = false,
    val pinnedIds: Set<String> = emptySet(),
    val customDatabases: List<ChemicalDatabaseItem> = emptyList(),
    val databases: List<ChemicalDatabaseItem> = emptyList()
)
