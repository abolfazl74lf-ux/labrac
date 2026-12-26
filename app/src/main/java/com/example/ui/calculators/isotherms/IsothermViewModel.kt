package com.example.ui.calculators.isotherms

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class IsothermUiState(
    val experiments: List<IsothermExperiment> = emptyList(),
    val activeExperimentId: String? = null,
    val activeTab: IsothermTab = IsothermTab.DATA,
    val fitSuite: IsothermFitSuite? = null,
    val isFitting: Boolean = false,
    val fitSortBy: IsothermFitSortBy = IsothermFitSortBy.AICC,
    val plottedModels: Set<IsothermModelType> = emptySet(),
    val selectedModelType: IsothermModelType? = null,
    val showResidualsChart: Boolean = false,
    val statusMessage: String? = null
) {
    val activeExperiment: IsothermExperiment?
        get() = activeExperimentId?.let { id -> experiments.firstOrNull { it.id == id } }
}

class IsothermViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = IsothermStorage(application)
    private val _uiState = MutableStateFlow(IsothermUiState())
    val uiState: StateFlow<IsothermUiState> = _uiState.asStateFlow()
    private var fitJob: Job? = null

    init {
        _uiState.value = IsothermUiState(experiments = storage.loadExperiments())
    }

    fun openExperiment(id: String) {
        if (_uiState.value.experiments.none { it.id == id }) return
        fitJob?.cancel()
        _uiState.update {
            it.copy(
                activeExperimentId = id,
                activeTab = IsothermTab.DATA,
                fitSuite = null,
                isFitting = false,
                plottedModels = emptySet(),
                selectedModelType = null,
                showResidualsChart = false
            )
        }
    }

    fun closeEditor() {
        fitJob?.cancel()
        flushSave()
        _uiState.update { it.copy(activeExperimentId = null, isFitting = false) }
    }

    fun selectTab(tab: IsothermTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == IsothermTab.FIT_AIC) {
            runAllFits(force = false)
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun setFitSortBy(sortBy: IsothermFitSortBy) {
        _uiState.update { it.copy(fitSortBy = sortBy) }
    }

    fun setShowResidualsChart(showResiduals: Boolean) {
        _uiState.update { it.copy(showResidualsChart = showResiduals) }
    }

    fun togglePlottedModel(model: IsothermModelType) {
        _uiState.update { state ->
            val current = state.plottedModels
            when {
                model in current -> {
                    if (current.size <= 1) {
                        state.copy(statusMessage = "Keep at least 1 model plotted on the chart")
                    } else {
                        state.copy(plottedModels = current - model)
                    }
                }
                current.size >= 4 -> {
                    state.copy(statusMessage = "You can overlay up to 4 models simultaneously")
                }
                else -> {
                    state.copy(plottedModels = current + model)
                }
            }
        }
    }

    fun inspectModelInParamsTab(model: IsothermModelType) {
        _uiState.update {
            it.copy(
                selectedModelType = model,
                activeTab = IsothermTab.PARAMS_THERMO
            )
        }
    }

    fun runAllFits(force: Boolean = false) {
        val active = _uiState.value.activeExperiment ?: return
        val sig = AdsorptionIsothermEngine.buildDataSignature(active)
        val existing = _uiState.value.fitSuite
        if (!force && existing != null && existing.dataSignature == sig) {
            return
        }

        fitJob?.cancel()
        _uiState.update { it.copy(isFitting = true) }

        fitJob = viewModelScope.launch {
            val suite = withContext(Dispatchers.Default) {
                AdsorptionIsothermEngine.fitAllModels(active)
            }
            val currentActive = _uiState.value.activeExperiment
            if (currentActive == null || currentActive.id != active.id) return@launch

            val succeeded = suite.results.filter { it.succeeded }
            val currentPlotted = _uiState.value.plottedModels.filter { m -> succeeded.any { it.model == m } }.toSet()
            val newPlotted = if (currentPlotted.isNotEmpty() && !force) {
                currentPlotted.take(4).toSet()
            } else {
                succeeded.take(3).map { it.model }.toSet()
            }
            val selected = _uiState.value.selectedModelType?.takeIf { m -> succeeded.any { it.model == m } }
                ?: suite.bestModel?.model

            val summaryBadge = suite.bestModel?.let { best ->
                AdsorptionIsothermEngine.buildSummaryBadge(best, suite.capacityUnit)
            }

            _uiState.update { state ->
                val updatedExperiments = if (summaryBadge != null) {
                    state.experiments.map { exp ->
                        if (exp.id == active.id && exp.bestModelSummary != summaryBadge) {
                            exp.copy(bestModelSummary = summaryBadge)
                        } else exp
                    }
                } else if (suite.errorMessage != null) {
                    state.experiments.map { exp ->
                        if (exp.id == active.id && exp.bestModelSummary != null) {
                            exp.copy(bestModelSummary = null)
                        } else exp
                    }
                } else {
                    state.experiments
                }
                if (updatedExperiments !== state.experiments) {
                    storage.saveExperiments(updatedExperiments)
                }
                state.copy(
                    experiments = updatedExperiments,
                    fitSuite = suite,
                    isFitting = false,
                    plottedModels = newPlotted,
                    selectedModelType = selected
                )
            }
        }
    }

    fun createExperiment(
        title: String,
        inputMode: IsothermInputMode,
        tempText: String,
        tempUnit: IsothermTempUnit,
        notes: String
    ) {
        val cleanTitle = title.trim().ifEmpty { "Untitled Isotherm" }
        val newExp = IsothermExperiment(
            title = cleanTitle,
            notes = notes.trim(),
            inputMode = inputMode.name,
            tempText = tempText.ifBlank { if (tempUnit == IsothermTempUnit.CELSIUS) "25" else "298.15" },
            tempUnit = tempUnit.name,
            rows = listOf(IsothermDataRow(), IsothermDataRow(), IsothermDataRow()),
            updatedAtMillis = System.currentTimeMillis()
        )
        _uiState.update { state ->
            val updated = listOf(newExp) + state.experiments
            storage.saveExperiments(updated)
            state.copy(
                experiments = updated,
                activeExperimentId = newExp.id,
                activeTab = IsothermTab.DATA,
                fitSuite = null,
                plottedModels = emptySet(),
                selectedModelType = null
            )
        }
    }

    fun updateExperimentMetadata(
        id: String,
        title: String,
        inputMode: IsothermInputMode,
        tempText: String,
        tempUnit: IsothermTempUnit,
        notes: String
    ) {
        val cleanTitle = title.trim().ifEmpty { "Untitled Isotherm" }
        mutateById(id) { exp ->
            exp.copy(
                title = cleanTitle,
                inputMode = inputMode.name,
                tempText = tempText.ifBlank { exp.tempText },
                tempUnit = tempUnit.name,
                notes = notes.trim(),
                updatedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun deleteExperiment(id: String) {
        _uiState.update { state ->
            val updated = state.experiments.filterNot { it.id == id }
            storage.saveExperiments(updated)
            state.copy(
                experiments = updated,
                activeExperimentId = if (state.activeExperimentId == id) null else state.activeExperimentId
            )
        }
    }

    fun setInputMode(mode: IsothermInputMode) {
        mutateActive { it.copy(inputMode = mode.name, updatedAtMillis = System.currentTimeMillis()) }
    }

    fun updateVolume(text: String) {
        mutateActive { it.copy(volumeText = text, updatedAtMillis = System.currentTimeMillis()) }
    }

    fun setVolumeUnit(unit: IsothermVolumeUnit) {
        mutateActive { it.copy(volumeUnit = unit.name, updatedAtMillis = System.currentTimeMillis()) }
    }

    fun updateMass(text: String) {
        mutateActive { it.copy(massText = text, updatedAtMillis = System.currentTimeMillis()) }
    }

    fun setMassUnit(unit: IsothermMassUnit) {
        mutateActive { it.copy(massUnit = unit.name, updatedAtMillis = System.currentTimeMillis()) }
    }

    fun setConcUnit(unit: IsothermConcUnit) {
        mutateActive { it.copy(concUnit = unit.name, updatedAtMillis = System.currentTimeMillis()) }
    }

    fun setCapacityUnit(unit: IsothermCapacityUnit) {
        mutateActive { it.copy(capacityUnit = unit.name, updatedAtMillis = System.currentTimeMillis()) }
    }

    fun updateTemperature(text: String) {
        mutateActive { it.copy(tempText = text, updatedAtMillis = System.currentTimeMillis()) }
    }

    fun setTempUnit(targetUnit: IsothermTempUnit) {
        mutateActive { exp ->
            val cur = exp.tempUnitEnum()
            if (cur == targetUnit) exp
            else {
                val converted = IsothermMath.parseDouble(exp.tempText)?.let { v ->
                    IsothermMath.formatCompact(targetUnit.fromKelvin(cur.toKelvin(v)), 2)
                } ?: exp.tempText
                exp.copy(tempUnit = targetUnit.name, tempText = converted, updatedAtMillis = System.currentTimeMillis())
            }
        }
    }

    fun applyAdsorbatePreset(preset: AdsorbatePreset) {
        mutateActive { exp ->
            if (preset.isCustom) {
                exp.copy(adsorbatePresetId = preset.id, updatedAtMillis = System.currentTimeMillis())
            } else {
                exp.copy(
                    adsorbatePresetId = preset.id,
                    molarMassText = IsothermMath.formatCompact(preset.molarMassGmol ?: 0.0, 2),
                    updatedAtMillis = System.currentTimeMillis()
                )
            }
        }
    }

    fun updateMolarMass(text: String) {
        mutateActive {
            it.copy(
                molarMassText = text,
                adsorbatePresetId = "custom",
                updatedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun addRow() {
        mutateActive { it.copy(rows = it.rows + IsothermDataRow(), updatedAtMillis = System.currentTimeMillis()) }
    }

    fun updateRow(rowId: String, c0Text: String? = null, ceText: String? = null, qeText: String? = null) {
        mutateActive { exp ->
            exp.copy(
                rows = exp.rows.map { r ->
                    if (r.id == rowId) {
                        r.copy(
                            c0Text = c0Text ?: r.c0Text,
                            ceText = ceText ?: r.ceText,
                            qeText = qeText ?: r.qeText
                        )
                    } else r
                },
                updatedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun deleteRow(rowId: String) {
        mutateActive { exp ->
            exp.copy(rows = exp.rows.filterNot { it.id == rowId }, updatedAtMillis = System.currentTimeMillis())
        }
    }

    fun clearRows() {
        mutateActive { it.copy(rows = emptyList(), bestModelSummary = null, updatedAtMillis = System.currentTimeMillis()) }
        _uiState.update { it.copy(fitSuite = null, plottedModels = emptySet(), statusMessage = "Data table cleared") }
    }

    fun sortRowsByCe() {
        mutateActive { exp ->
            val sorted = exp.rows.sortedBy {
                IsothermMath.parseDouble(it.ceText) ?: Double.MAX_VALUE
            }
            exp.copy(rows = sorted, updatedAtMillis = System.currentTimeMillis())
        }
    }

    fun loadSample(kind: IsothermSampleKind) {
        val active = _uiState.value.activeExperiment ?: return
        val sample = IsothermSampleDatasets.createSample(kind, existingId = active.id)
        mutateById(active.id) { sample }
        _uiState.update { it.copy(fitSuite = null, plottedModels = emptySet(), statusMessage = "Loaded sample: ${kind.title}") }
    }

    fun importCsvText(raw: String): Boolean {
        val active = _uiState.value.activeExperiment ?: return false
        val parsed = IsothermMath.parseCsvRows(raw, active.inputModeEnum())
        if (parsed.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "No valid numeric pairs found in CSV") }
            return false
        }
        val sorted = parsed.sortedBy { IsothermMath.parseDouble(it.ceText) ?: Double.MAX_VALUE }
        mutateActive { it.copy(rows = sorted, updatedAtMillis = System.currentTimeMillis()) }
        _uiState.update { it.copy(fitSuite = null, plottedModels = emptySet(), statusMessage = "Imported ${sorted.size} rows (sorted by Ce)") }
        return true
    }

    fun proceedToFitTab() {
        sortRowsByCe()
        _uiState.update { it.copy(activeTab = IsothermTab.FIT_AIC) }
        runAllFits(force = false)
    }

    fun flushSave() {
        storage.saveExperiments(_uiState.value.experiments)
    }

    private fun mutateActive(transform: (IsothermExperiment) -> IsothermExperiment) {
        val id = _uiState.value.activeExperimentId ?: return
        mutateById(id, transform)
    }

    private fun mutateById(id: String, transform: (IsothermExperiment) -> IsothermExperiment) {
        _uiState.update { state ->
            val updated = state.experiments
                .map { if (it.id == id) transform(it) else it }
                .sortedByDescending { it.updatedAtMillis }
            storage.saveExperiments(updated)
            state.copy(experiments = updated)
        }
    }
}
