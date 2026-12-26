package com.example.ui.calculators.materialanalysis

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class MaterialAnalysisViewModel : ViewModel() {

    private val database: List<AnalysisTechnique> = AnalysisTechniqueDatabase.allTechniques

    val totalTechniqueCount: Int get() = database.size

    private val _selectedMaterial = MutableStateFlow(MaterialType.ALL)
    val selectedMaterial: StateFlow<MaterialType> = _selectedMaterial.asStateFlow()

    private val _selectedCategory = MutableStateFlow(AnalysisCategory.ALL)
    val selectedCategory: StateFlow<AnalysisCategory> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _nonDestructiveOnly = MutableStateFlow(false)
    val nonDestructiveOnly: StateFlow<Boolean> = _nonDestructiveOnly.asStateFlow()

    private val _expandedIds = MutableStateFlow<Set<String>>(emptySet())
    val expandedIds: StateFlow<Set<String>> = _expandedIds.asStateFlow()

    private val _filteredTechniques = MutableStateFlow<List<AnalysisTechnique>>(emptyList())
    val filteredTechniques: StateFlow<List<AnalysisTechnique>> = _filteredTechniques.asStateFlow()

    init {
        applyFilters()
    }

    fun setMaterial(material: MaterialType) {
        _selectedMaterial.value = material
        applyFilters()
    }

    fun setCategory(category: AnalysisCategory) {
        _selectedCategory.value = category
        applyFilters()
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        applyFilters()
    }

    fun clearSearch() {
        _searchQuery.value = ""
        applyFilters()
    }

    fun toggleNonDestructiveOnly() {
        _nonDestructiveOnly.value = !_nonDestructiveOnly.value
        applyFilters()
    }

    fun toggleExpanded(id: String) {
        _expandedIds.update { current ->
            if (current.contains(id)) current - id else current + id
        }
    }

    fun resetFilters() {
        _selectedMaterial.value = MaterialType.ALL
        _selectedCategory.value = AnalysisCategory.ALL
        _searchQuery.value = ""
        _nonDestructiveOnly.value = false
        applyFilters()
    }

    /**
     * Jumps directly to a complementary technique when a user taps a "Commonly Paired With" chip.
     * Clears conflicting filters so the target technique is guaranteed to be shown and auto-expanded.
     */
    fun jumpToTechniqueByLabel(pairedLabel: String): AnalysisTechnique? {
        val targetNorm = pairedLabel.trim().lowercase()
        val match = database.firstOrNull { it.acronym.lowercase() == targetNorm }
            ?: database.firstOrNull {
                it.acronym.lowercase().contains(targetNorm) ||
                    targetNorm.contains(it.acronym.lowercase()) ||
                    it.name.lowercase().contains(targetNorm)
            }
            ?: return null

        _selectedMaterial.value = MaterialType.ALL
        _selectedCategory.value = AnalysisCategory.ALL
        _nonDestructiveOnly.value = false
        _searchQuery.value = match.acronym
        _expandedIds.update { it + match.id }
        applyFilters()
        return match
    }

    private fun applyFilters() {
        val material = _selectedMaterial.value
        val category = _selectedCategory.value
        val query = _searchQuery.value.trim().lowercase()
        val safeOnly = _nonDestructiveOnly.value

        val filtered = database.filter { tech ->
            val matchesMaterial = material == MaterialType.ALL || material in tech.compatibleMaterials
            val matchesCategory = category == AnalysisCategory.ALL || tech.category == category
            val matchesSafe = !safeOnly || tech.destructiveness == Destructiveness.NON_DESTRUCTIVE
            val matchesQuery = if (query.isEmpty()) {
                true
            } else {
                tech.name.lowercase().contains(query) ||
                    tech.acronym.lowercase().contains(query) ||
                    tech.category.label.lowercase().contains(query) ||
                    tech.measures.lowercase().contains(query) ||
                    tech.limitations.lowercase().contains(query) ||
                    tech.compatibleStates.any { it.lowercase().contains(query) } ||
                    tech.samplePrepSteps.any { it.lowercase().contains(query) } ||
                    tech.pairedWith.any { it.lowercase().contains(query) } ||
                    tech.compatibleMaterials.any { it.label.lowercase().contains(query) }
            }
            matchesMaterial && matchesCategory && matchesSafe && matchesQuery
        }

        // Prioritize non-destructive tests first, then testing-order priority, then relevance to selected material
        _filteredTechniques.value = filtered.sortedWith(
            compareBy<AnalysisTechnique>(
                { it.destructiveness.ordinal },
                { it.testingOrderPriority },
                {
                    if (material == MaterialType.ALL) 0
                    else it.compatibleMaterials.indexOf(material).let { idx -> if (idx >= 0) idx else 99 }
                },
                { it.acronym }
            )
        )
    }

    /** Generates a clean plain-text checklist for the Share action reflecting active filters. */
    fun buildShareChecklist(): String {
        val items = _filteredTechniques.value
        val material = _selectedMaterial.value.label
        val category = _selectedCategory.value.label
        val safeNote = if (_nonDestructiveOnly.value) " (Non-destructive only)" else ""
        val query = _searchQuery.value.trim()

        return buildString {
            appendLine("Material Analysis & Sample Prep Checklist")
            appendLine("Sample: $material | Goal: $category$safeNote")
            if (query.isNotEmpty()) appendLine("Filter: \"$query\"")
            appendLine("Recommended order: Non-destructive first (${items.size} techniques)")
            appendLine()
            items.forEachIndexed { idx, tech ->
                appendLine("${idx + 1}. ${tech.name} (${tech.acronym})")
                appendLine("   • Amount: ${tech.typicalSampleAmount} | ${tech.destructivenessNote}")
                appendLine("   • Measures: ${tech.measures}")
                appendLine("   • Prep: ${tech.samplePrepSteps.joinToString(" ")}")
                if (tech.pairedWith.isNotEmpty()) {
                    appendLine("   • Pair with: ${tech.pairedWith.joinToString(", ")}")
                }
                appendLine()
            }
        }.trimEnd()
    }
}
