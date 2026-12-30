package com.example.ui.calculators.synthesisexplorer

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

/**
 * Pure read-only UI state for the Molecular Reactivity & Chemoselectivity Advisor.
 */
data class SynthesisExplorerUiState(
    val molecule: SynthesisMolecule? = null,
    val displayTitle: String = "",
    val sourceLabel: String = "",
    val advisoryReport: FullMolecularAdvisoryReport? = null,
    val selectedBundleId: String? = null,
    val showHotspots: Boolean = true,
    val activeMode: AdvisoryPanelMode = AdvisoryPanelMode.OVERVIEW
) {
    val bundles: List<AdvisorySiteBundle>
        get() = advisoryReport?.siteBundles.orEmpty()

    val formula: String
        get() = advisoryReport?.formula.orEmpty()

    val molarMassFormatted: String
        get() = advisoryReport?.let { String.format(Locale.US, "%.2f g/mol", it.molarMass) }.orEmpty()

    val selectedBundle: AdvisorySiteBundle?
        get() = selectedBundleId?.let { id -> advisoryReport?.bundleById(id) }
}

class SynthesisExplorerViewModel(application: Application) : AndroidViewModel(application) {

    private val reagentRepository = ReagentRepository()
    private val noteRepository = LabNoteRepository(DatabaseProvider.getDatabase(application).labNoteDao())

    val allReagents: List<ChemicalReagent> = reagentRepository.reagents
    private val reagentsById: Map<String, ChemicalReagent> = allReagents.associateBy { it.id.lowercase() }

    private val _uiState = MutableStateFlow(SynthesisExplorerUiState())
    val uiState: StateFlow<SynthesisExplorerUiState> = _uiState.asStateFlow()

    fun loadMolecule(
        rawMolecule: SynthesisMolecule,
        sourceLabel: String = "Imported Structure"
    ) {
        val cleanTitle = SynthesisTitleFormatter.cleanTitle(
            raw = rawMolecule.title,
            fallback = if (sourceLabel.contains("MolSketch", ignoreCase = true)) {
                "MolSketch Structure"
            } else {
                "Custom Structure"
            }
        )
        val enriched = MolSketchGraphAdapter.enrichProperties(
            rawMolecule.copy(title = cleanTitle)
        )
        val report = MolecularReactivityAdvisor.analyze(
            rawMolecule = enriched,
            allReagents = allReagents
        )
        val initialBundle = report.siteBundles.firstOrNull { it.isFunctionalGroup }
            ?: report.siteBundles.firstOrNull()

        _uiState.update {
            it.copy(
                molecule = enriched,
                displayTitle = cleanTitle,
                sourceLabel = sourceLabel,
                advisoryReport = report,
                selectedBundleId = initialBundle?.id,
                activeMode = AdvisoryPanelMode.OVERVIEW
            )
        }
    }

    fun selectBundle(bundle: AdvisorySiteBundle) {
        _uiState.update {
            it.copy(
                selectedBundleId = bundle.id,
                activeMode = AdvisoryPanelMode.SITE_DETAILS
            )
        }
    }

    fun selectMode(mode: AdvisoryPanelMode) {
        _uiState.update { it.copy(activeMode = mode) }
    }

    fun toggleHotspots() {
        _uiState.update { it.copy(showHotspots = !it.showHotspots) }
    }

    fun clearCanvas() {
        _uiState.update {
            SynthesisExplorerUiState(showHotspots = it.showHotspots)
        }
    }

    fun findReagentById(id: String?): ChemicalReagent? {
        if (id.isNullOrBlank()) return null
        return reagentsById[id.lowercase()]
    }

    fun buildShareableReport(): String? {
        val state = _uiState.value
        val report = state.advisoryReport ?: return null
        val selected = if (state.activeMode == AdvisoryPanelMode.SITE_DETAILS) state.selectedBundle else null
        return ReactivityReportFormatter.buildReport(
            title = state.displayTitle.ifBlank { "Custom Structure" },
            sourceLabel = state.sourceLabel,
            report = report,
            selectedBundle = selected
        )
    }

    fun exportReportToLabNotebook(onDone: (Boolean) -> Unit) {
        val state = _uiState.value
        val report = state.advisoryReport ?: run {
            onDone(false)
            return
        }
        val selected = if (state.activeMode == AdvisoryPanelMode.SITE_DETAILS) state.selectedBundle else null
        val title = state.displayTitle.ifBlank { "Custom Structure" }

        viewModelScope.launch {
            val saved = try {
                withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis()
                    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(now))
                    val text = ReactivityReportFormatter.buildReport(
                        title = title,
                        sourceLabel = state.sourceLabel,
                        report = report,
                        selectedBundle = selected,
                        timestampText = dateStr
                    )
                    noteRepository.insertNote(
                        LabNote(
                            title = "Reactivity Analysis — $title",
                            blocks = listOf(
                                NoteBlock(
                                    type = BlockType.TEXT,
                                    textContent = text
                                )
                            ),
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

    fun saveReagentToNotebook(reagent: ChemicalReagent, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val saved = try {
                withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis()
                    val text = buildString {
                        appendLine("Reagent Reference — ${reagent.name}")
                        if (!reagent.commonName.isNullOrBlank()) {
                            appendLine("Common name: ${reagent.commonName}")
                        }
                        appendLine("Formula: ${reagent.formula}")
                        appendLine("Primary function: ${reagent.primaryFunction}")
                        if (reagent.recommendedSolvents.isNotEmpty()) {
                            appendLine("Solvents: ${reagent.recommendedSolvents.joinToString(", ")}")
                        }
                        if (reagent.compatibleTargetGroups.isNotEmpty()) {
                            appendLine("Compatible groups: ${reagent.compatibleTargetGroups.joinToString(", ")}")
                        }
                        if (reagent.unreactiveGroups.isNotEmpty()) {
                            appendLine("Unreactive groups: ${reagent.unreactiveGroups.joinToString(", ")}")
                        }
                        if (reagent.safetyHazards.isNotEmpty()) {
                            appendLine("Safety: ${reagent.safetyHazards.joinToString(" • ")}")
                        }
                    }.trimEnd()
                    noteRepository.insertNote(
                        LabNote(
                            title = "Reagent — ${reagent.name}",
                            blocks = listOf(NoteBlock(type = BlockType.TEXT, textContent = text)),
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

    fun categoryDisplayLabel(category: ReagentCategory): String = when (category) {
        ReagentCategory.Reduction -> "Reductant"
        ReagentCategory.Oxidation -> "Oxidant"
        ReagentCategory.CC_Coupling -> "C–C Coupling"
        ReagentCategory.Protection -> "Protection"
        ReagentCategory.Acylation -> "Acylation"
        ReagentCategory.Halogenation -> "Halogenation"
        ReagentCategory.Substitution -> "Substitution"
        ReagentCategory.Base -> "Base"
        ReagentCategory.Radical_Initiator -> "Radical Initiator"
        ReagentCategory.Lewis_Acid -> "Lewis Acid"
        ReagentCategory.Hydroboration -> "Hydroboration"
        ReagentCategory.Activation -> "Activation"
        ReagentCategory.Miscellaneous -> "Misc."
    }
}
