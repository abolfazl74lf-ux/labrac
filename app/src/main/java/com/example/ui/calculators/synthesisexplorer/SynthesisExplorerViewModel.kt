package com.example.ui.calculators.synthesisexplorer

import android.app.Application
import android.content.Context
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
import com.example.ui.calculators.reagentselector.formatChemicalText
import com.example.ui.calculators.structure.saveProjectToStorage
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
import java.util.UUID

data class SynthesisExplorerUiState(
    val startingMolecule: SynthesisMolecule? = null,
    val molecule: SynthesisMolecule? = null,
    val startingFormula: String = "",
    val startingMolarMass: Double = 0.0,
    val formula: String = "",
    val molarMass: Double = 0.0,
    val sites: List<ReactiveSite> = emptyList(),
    val selectedSite: ReactiveSite? = null,
    val reactivityResult: SiteReactivityResult? = null,
    val activeOptionTab: SiteReactionCategory = SiteReactionCategory.TRANSFORM,
    val showHotspots: Boolean = true,
    val steps: List<SynthesisPathwayStep> = emptyList(),
    val recentlyModifiedAtomIds: Set<Int> = emptySet(),
    val mutationTick: Int = 0
)

class SynthesisExplorerViewModel(application: Application) : AndroidViewModel(application) {

    private val reagentRepository = ReagentRepository()
    private val noteRepository = LabNoteRepository(DatabaseProvider.getDatabase(application).labNoteDao())
    val allReagents: List<ChemicalReagent> = reagentRepository.reagents
    private val reagentsById: Map<String, ChemicalReagent> = allReagents.associateBy { it.id.lowercase() }

    private val _uiState = MutableStateFlow(SynthesisExplorerUiState())
    val uiState: StateFlow<SynthesisExplorerUiState> = _uiState.asStateFlow()

    fun loadMolecule(rawMolecule: SynthesisMolecule) {
        val enriched = if (rawMolecule.atomProperties.isEmpty()) {
            MolSketchGraphAdapter.enrichProperties(rawMolecule)
        } else {
            rawMolecule
        }
        val detected = SiteDetectorEngine.detectSites(enriched)
        val formula = MolecularFormulaFormatter.format(enriched)
        val mass = SynthesisMolarMassCalculator.computeMolarMass(enriched)

        val initialSite = detected.firstOrNull { !it.isChSite } ?: detected.firstOrNull()
        val initialResult = initialSite?.let {
            SiteReactivityEngine.analyzeSite(enriched, it, allReagents)
        }
        val initialTab = pickDefaultTab(initialSite, initialResult)

        _uiState.update {
            it.copy(
                startingMolecule = enriched,
                molecule = enriched,
                startingFormula = formula,
                startingMolarMass = mass,
                formula = formula,
                molarMass = mass,
                sites = detected,
                selectedSite = initialSite,
                reactivityResult = initialResult,
                activeOptionTab = initialTab,
                steps = emptyList(),
                recentlyModifiedAtomIds = emptySet(),
                mutationTick = it.mutationTick + 1
            )
        }
    }

    /**
     * Applies [option] to the currently selected site, pushes an immutable [SynthesisPathwayStep],
     * recalculates ALL sites / directing effects / chemoselectivity rules on the new product,
     * and flags newly added or mutated atoms for brief visual highlighting.
     */
    fun applyOption(option: SiteReactionOption): SynthesisPathwayStep? {
        val state = _uiState.value
        val before = state.molecule ?: return null
        val site = state.selectedSite ?: return null

        val afterRaw = GraphMutatorEngine.applyOption(before, site, option)
        val after = afterRaw.copy(
            title = before.title.ifBlank { state.startingMolecule?.title ?: "Custom Structure" }
        )
        val enrichedAfter = MolSketchGraphAdapter.enrichProperties(after)
        val beforeFormula = state.formula.ifBlank { MolecularFormulaFormatter.format(before) }
        val afterFormula = MolecularFormulaFormatter.format(enrichedAfter)
        val beforeMass = if (state.molarMass > 0.0) state.molarMass else SynthesisMolarMassCalculator.computeMolarMass(before)
        val afterMass = SynthesisMolarMassCalculator.computeMolarMass(enrichedAfter)
        val changedIds = SynthesisGraphDiff.modifiedAtomIds(before, enrichedAfter)

        val step = SynthesisPathwayStep(
            stepNumber = state.steps.size + 1,
            beforeMolecule = before,
            afterMolecule = enrichedAfter,
            beforeFormula = beforeFormula,
            afterFormula = afterFormula,
            beforeMolarMass = beforeMass,
            afterMolarMass = afterMass,
            targetSiteLabel = site.displayName,
            reactionTitle = option.title,
            reagentFormatted = formatChemicalText(option.reagentLabel),
            conditionsFormatted = formatChemicalText(option.conditions),
            selectivityStatus = option.selectivityStatus,
            selectivityNote = option.selectivityNote.takeIf { it.isNotBlank() },
            linkedReagentId = option.linkedReagentId,
            modifiedAtomIds = changedIds
        )

        val nextSites = SiteDetectorEngine.detectSites(enrichedAfter)
        // Prefer selecting a remaining functional group or leaving unselected cleanly
        val nextSelectedSite = nextSites.firstOrNull { !it.isChSite && it.primaryAtomId in changedIds }
            ?: nextSites.firstOrNull { it.isChSite && it.easProfile?.isFavoredPosition == true }
            ?: nextSites.firstOrNull { !it.isChSite }
            ?: nextSites.firstOrNull()
        val nextResult = nextSelectedSite?.let {
            SiteReactivityEngine.analyzeSite(enrichedAfter, it, allReagents)
        }
        val nextTab = pickDefaultTab(nextSelectedSite, nextResult)

        _uiState.update {
            it.copy(
                molecule = enrichedAfter,
                formula = afterFormula,
                molarMass = afterMass,
                sites = nextSites,
                selectedSite = nextSelectedSite,
                reactivityResult = nextResult,
                activeOptionTab = nextTab,
                steps = it.steps + step,
                recentlyModifiedAtomIds = changedIds,
                mutationTick = it.mutationTick + 1
            )
        }
        return step
    }

    fun undoLastStep() {
        val state = _uiState.value
        val last = state.steps.lastOrNull() ?: return
        val remaining = state.steps.dropLast(1)
        restoreMoleculeWithSteps(last.beforeMolecule, remaining)
    }

    fun resetToStart() {
        val start = _uiState.value.startingMolecule ?: return
        restoreMoleculeWithSteps(start, emptyList())
    }

    /** Rolls the pathway back to keep steps 1..[stepNumber]. Passing 0 resets to Starting Material. */
    fun trimToStep(stepNumber: Int) {
        val state = _uiState.value
        if (stepNumber <= 0) {
            resetToStart()
            return
        }
        val kept = state.steps.take(stepNumber)
        val targetMol = kept.lastOrNull()?.afterMolecule ?: return
        restoreMoleculeWithSteps(targetMol, kept)
    }

    private fun restoreMoleculeWithSteps(
        target: SynthesisMolecule,
        steps: List<SynthesisPathwayStep>
    ) {
        val enriched = if (target.atomProperties.isEmpty()) {
            MolSketchGraphAdapter.enrichProperties(target)
        } else {
            target
        }
        val detected = SiteDetectorEngine.detectSites(enriched)
        val formula = MolecularFormulaFormatter.format(enriched)
        val mass = SynthesisMolarMassCalculator.computeMolarMass(enriched)
        val initialSite = detected.firstOrNull { !it.isChSite } ?: detected.firstOrNull()
        val initialResult = initialSite?.let {
            SiteReactivityEngine.analyzeSite(enriched, it, allReagents)
        }
        val initialTab = pickDefaultTab(initialSite, initialResult)

        _uiState.update {
            it.copy(
                molecule = enriched,
                formula = formula,
                molarMass = mass,
                sites = detected,
                selectedSite = initialSite,
                reactivityResult = initialResult,
                activeOptionTab = initialTab,
                steps = steps,
                recentlyModifiedAtomIds = emptySet(),
                mutationTick = it.mutationTick + 1
            )
        }
    }

    fun clearRecentHighlights() {
        _uiState.update { it.copy(recentlyModifiedAtomIds = emptySet()) }
    }

    fun selectSite(site: ReactiveSite) {
        val molecule = _uiState.value.molecule ?: return
        val result = SiteReactivityEngine.analyzeSite(molecule, site, allReagents)
        val tab = pickDefaultTab(site, result)
        _uiState.update {
            it.copy(
                selectedSite = site,
                reactivityResult = result,
                activeOptionTab = tab
            )
        }
    }

    fun selectOptionTab(category: SiteReactionCategory) {
        _uiState.update { it.copy(activeOptionTab = category) }
    }

    fun toggleHotspots() {
        _uiState.update { it.copy(showHotspots = !it.showHotspots) }
    }

    fun clearCanvas() {
        _uiState.update {
            SynthesisExplorerUiState(showHotspots = it.showHotspots)
        }
    }

    fun suggestedArchiveTitle(): String {
        val state = _uiState.value
        val base = state.startingMolecule?.title?.ifBlank { "Custom Structure" } ?: "Synthesized Product"
        return if (state.steps.isNotEmpty()) {
            "$base → Product (Step ${state.steps.size})"
        } else {
            "$base (${state.formula.ifBlank { "Structure" }})"
        }
    }

    fun saveProductToMolSketchArchive(context: Context, customTitle: String): Boolean {
        val current = _uiState.value.molecule ?: return false
        val cleanTitle = customTitle.trim().ifBlank { suggestedArchiveTitle() }
        return try {
            val savedProject = MolSketchGraphAdapter.toSavedProject(
                molecule = current.copy(title = cleanTitle),
                id = UUID.randomUUID().toString(),
                name = cleanTitle
            )
            saveProjectToStorage(context, savedProject)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun saveRouteToNotebook(onDone: (Boolean) -> Unit) {
        val state = _uiState.value
        val start = state.startingMolecule ?: return onDone(false)
        val end = state.molecule ?: return onDone(false)
        if (state.steps.isEmpty()) return onDone(false)

        viewModelScope.launch {
            val saved = try {
                withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis()
                    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(now))
                    val (title, body) = SynthesisRouteFormatter.formatRouteForNotebook(
                        startingMolecule = start,
                        finalMolecule = end,
                        steps = state.steps,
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

    fun buildRouteShareText(): String? {
        val state = _uiState.value
        val start = state.startingMolecule ?: return null
        val end = state.molecule ?: return null
        if (state.steps.isEmpty()) return null
        return SynthesisRouteFormatter.formatRouteForShare(start, end, state.steps)
    }

    fun findReagentById(id: String?): ChemicalReagent? {
        if (id.isNullOrBlank()) return null
        return reagentsById[id.lowercase()]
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

    private fun pickDefaultTab(
        site: ReactiveSite?,
        result: SiteReactivityResult?
    ): SiteReactionCategory {
        if (site == null || result == null) return SiteReactionCategory.TRANSFORM
        return when {
            site.isChSite && result.installOptions.isNotEmpty() -> SiteReactionCategory.INSTALL
            result.transformOptions.isNotEmpty() -> SiteReactionCategory.TRANSFORM
            else -> SiteReactionCategory.INSTALL
        }
    }
}
