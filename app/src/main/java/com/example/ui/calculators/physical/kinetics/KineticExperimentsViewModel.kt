package com.example.ui.calculators.physical.kinetics

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class KineticSortMetric(val label: String) {
    AICC("AICc (Best)"),
    AIC("AIC"),
    R_SQUARED("R²"),
    RMSE("RMSE")
}

enum class KineticChartMode(val label: String) {
    FITTED_CURVES("Fitted Curves"),
    RESIDUALS("Residuals (y - ŷ)")
}

/**
 * Shared ViewModel backing both Screen 1 ("Kinetic Experiments") and Screen 2 ("Kinetics Model Fitter").
 * All edits auto-save immediately to SharedPreferences via [KineticExperimentsStore].
 */
class KineticExperimentsViewModel : ViewModel() {

    private var store: KineticExperimentsStore? = null
    private var isInitialized = false

    private val _experiments = MutableStateFlow<List<KineticExperiment>>(emptyList())
    val experiments: StateFlow<List<KineticExperiment>> = _experiments.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val filteredExperiments: StateFlow<List<KineticExperiment>> = combine(
        _experiments,
        _searchQuery
    ) { list, query ->
        filterKineticExperiments(list, query)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    private val _activeExperimentId = MutableStateFlow<String?>(null)
    val activeExperimentId: StateFlow<String?> = _activeExperimentId.asStateFlow()

    val activeExperiment: StateFlow<KineticExperiment?> = combine(
        _experiments,
        _activeExperimentId
    ) { list, id ->
        if (id == null) null else list.find { it.id == id }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null
    )

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _fitResult = MutableStateFlow<KineticFitSuiteResult?>(null)
    val fitResult: StateFlow<KineticFitSuiteResult?> = _fitResult.asStateFlow()

    private val _isFitting = MutableStateFlow(false)
    val isFitting: StateFlow<Boolean> = _isFitting.asStateFlow()

    private val _sortMetric = MutableStateFlow(KineticSortMetric.AICC)
    val sortMetric: StateFlow<KineticSortMetric> = _sortMetric.asStateFlow()

    private val _chartMode = MutableStateFlow(KineticChartMode.FITTED_CURVES)
    val chartMode: StateFlow<KineticChartMode> = _chartMode.asStateFlow()

    private val _overlayModels = MutableStateFlow<List<KineticModelType>>(emptyList())
    val overlayModels: StateFlow<List<KineticModelType>> = _overlayModels.asStateFlow()

    private val _selectedModelForInspection = MutableStateFlow<KineticModelType?>(null)
    val selectedModelForInspection: StateFlow<KineticModelType?> = _selectedModelForInspection.asStateFlow()

    private var fitJob: Job? = null
    private var lastFittedSignature: String? = null
    private var inFlightSignature: String? = null

    fun initialize(context: Context) {
        if (isInitialized) return
        val localStore = KineticExperimentsStore.fromContext(context)
        store = localStore
        _experiments.value = localStore.loadAll().sortedByDescending { it.updatedAt }
        isInitialized = true
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectTab(index: Int) {
        _selectedTab.value = index.coerceIn(0, 2)
    }

    fun openExperiment(experimentId: String) {
        if (_activeExperimentId.value != experimentId) {
            fitJob?.cancel()
            _fitResult.value = null
            _isFitting.value = false
            _overlayModels.value = emptyList()
            _selectedModelForInspection.value = null
            lastFittedSignature = null
            inFlightSignature = null
        }
        _activeExperimentId.value = experimentId
        _selectedTab.value = 0
    }

    fun setSortMetric(metric: KineticSortMetric) {
        _sortMetric.value = metric
    }

    fun setChartMode(mode: KineticChartMode) {
        _chartMode.value = mode
    }

    /**
     * Toggles a model curve on the overlay chart. Enforces a maximum of 4 simultaneous curves.
     * Returns false if the user attempts to add a 5th curve.
     */
    fun toggleOverlayModel(modelType: KineticModelType): Boolean {
        val current = _overlayModels.value
        if (modelType in current) {
            _overlayModels.value = current.filterNot { it == modelType }
            return true
        }
        if (current.size >= MAX_OVERLAY_MODELS) {
            return false
        }
        _overlayModels.value = current + modelType
        return true
    }

    fun inspectModelHalfLife(modelType: KineticModelType) {
        _selectedModelForInspection.value = modelType
        _selectedTab.value = 2
    }

    fun createExperiment(
        name: String = "New Kinetic Experiment",
        mode: KineticDataMode = KineticDataMode.DECAY,
        timeUnit: KineticTimeUnit = KineticTimeUnit.MINUTES,
        yUnit: KineticYUnit = mode.defaultYUnit
    ): KineticExperiment {
        val nextNumber = _experiments.value.size + 1
        val finalName = if (name == "New Kinetic Experiment") {
            "Kinetic Run #$nextNumber"
        } else {
            name.trim().ifEmpty { "Kinetic Run #$nextNumber" }
        }
        val created = KineticExperiment(
            id = UUID.randomUUID().toString(),
            name = finalName,
            mode = mode,
            timeUnit = timeUnit,
            yUnit = yUnit,
            points = listOf(
                KineticDataPoint(timeText = "", valueText = ""),
                KineticDataPoint(timeText = "", valueText = "")
            ),
            updatedAt = System.currentTimeMillis()
        )
        mutateList { listOf(created) + it }
        _activeExperimentId.value = created.id
        _selectedTab.value = 0
        return created
    }

    fun renameExperiment(experimentId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        updateExperimentById(experimentId) { exp ->
            exp.copy(name = trimmed, updatedAt = System.currentTimeMillis())
        }
    }

    fun deleteExperiment(experimentId: String) {
        mutateList { list -> list.filterNot { it.id == experimentId } }
        if (_activeExperimentId.value == experimentId) {
            _activeExperimentId.value = null
        }
    }

    fun updateActiveName(name: String) {
        updateActive { it.copy(name = name, updatedAt = System.currentTimeMillis()) }
    }

    fun updateActiveMode(mode: KineticDataMode) {
        updateActive { current ->
            val updatedYUnit = if (current.yUnit == current.mode.defaultYUnit) {
                mode.defaultYUnit
            } else {
                current.yUnit
            }
            current.copy(
                mode = mode,
                yUnit = updatedYUnit,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun updateActiveTimeUnit(unit: KineticTimeUnit) {
        updateActive { it.copy(timeUnit = unit, updatedAt = System.currentTimeMillis()) }
    }

    fun updateActiveYUnit(unit: KineticYUnit) {
        updateActive { it.copy(yUnit = unit, updatedAt = System.currentTimeMillis()) }
    }

    fun updateActiveTempText(tempText: String) {
        updateActive { it.copy(tempText = tempText, updatedAt = System.currentTimeMillis()) }
    }

    fun updateActiveTempUnit(unit: KineticTempUnit) {
        updateActive { it.copy(tempUnit = unit, updatedAt = System.currentTimeMillis()) }
    }

    fun addRow() {
        updateActive { current ->
            val nextPoints = current.points + KineticDataPoint()
            current.copy(points = nextPoints, updatedAt = System.currentTimeMillis())
        }
    }

    fun updateRowTime(pointId: String, timeText: String) {
        updateActive { current ->
            val updated = current.points.map { point ->
                if (point.id == pointId) point.copy(timeText = timeText) else point
            }
            current.copy(points = updated, updatedAt = System.currentTimeMillis())
        }
    }

    fun updateRowValue(pointId: String, valueText: String) {
        updateActive { current ->
            val updated = current.points.map { point ->
                if (point.id == pointId) point.copy(valueText = valueText) else point
            }
            current.copy(points = updated, updatedAt = System.currentTimeMillis())
        }
    }

    fun removeRow(pointId: String) {
        updateActive { current ->
            val remaining = current.points.filterNot { it.id == pointId }
            current.copy(points = remaining, updatedAt = System.currentTimeMillis())
        }
    }

    fun toggleAutoSort() {
        updateActive { current ->
            val enable = !current.autoSortByTime
            val points = if (enable) sortKineticPointsByTime(current.points) else current.points
            current.copy(
                autoSortByTime = enable,
                points = points,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun sortActiveByTimeAscending() {
        updateActive { current ->
            current.copy(
                points = sortKineticPointsByTime(current.points),
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun loadSampleIntoActive(sample: KineticSampleDataset) {
        updateActive { current ->
            val loadedPoints = sample.toDataPoints()
            val ordered = if (current.autoSortByTime) sortKineticPointsByTime(loadedPoints) else loadedPoints
            current.copy(
                name = sample.experimentName,
                mode = sample.mode,
                timeUnit = sample.timeUnit,
                yUnit = sample.yUnit,
                tempText = sample.tempText,
                tempUnit = sample.tempUnit,
                points = ordered,
                bestModelName = null,
                bestModelR2 = null,
                bestHalfLife = null,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun applyCsvToActive(rawCsv: String, replaceExisting: Boolean = true): CsvParseResult {
        val result = parseCsvKineticPoints(rawCsv)
        if (result.points.isNotEmpty()) {
            updateActive { current ->
                val merged = if (replaceExisting) {
                    result.points
                } else {
                    current.points.filter { it.isValidNumeric } + result.points
                }
                val ordered = if (current.autoSortByTime) sortKineticPointsByTime(merged) else merged
                current.copy(
                    points = ordered,
                    bestModelName = null,
                    bestModelR2 = null,
                    bestHalfLife = null,
                    updatedAt = System.currentTimeMillis()
                )
            }
        }
        return result
    }

    fun clearActivePoints() {
        lastFittedSignature = null
        inFlightSignature = null
        _fitResult.value = null
        _overlayModels.value = emptyList()
        _selectedModelForInspection.value = null
        updateActive { current ->
            current.copy(
                points = emptyList(),
                bestModelName = null,
                bestModelR2 = null,
                bestHalfLife = null,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun ensureFittedForActiveExperiment() {
        val current = activeExperiment.value ?: return
        val signature = current.dataSignature()
        if (_isFitting.value && inFlightSignature == signature) return
        if (_fitResult.value == null || lastFittedSignature != signature) {
            fitActiveExperiment()
        }
    }

    fun fitActiveExperiment() {
        val current = activeExperiment.value ?: return
        val snapshot = if (current.autoSortByTime) {
            current.copy(points = sortKineticPointsByTime(current.points))
        } else {
            current
        }
        val signature = snapshot.dataSignature()
        fitJob?.cancel()
        inFlightSignature = signature
        _isFitting.value = true
        fitJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                KineticModelEngine.fitAllModels(snapshot)
            }
            if (inFlightSignature == signature) {
                inFlightSignature = null
            }
            lastFittedSignature = signature
            _fitResult.value = result
            _isFitting.value = false
            if (result is KineticFitSuiteResult.Success) {
                val winner = result.bestModel
                // Auto-select top 3 models ranked by AICc when first fitting or if current selection is empty
                val existingValid = _overlayModels.value.filter { modelType ->
                    result.modelsRankedByAicc.any { it.modelType == modelType }
                }
                _overlayModels.value = if (existingValid.isEmpty()) {
                    result.modelsRankedByAicc.take(DEFAULT_OVERLAY_COUNT).map { it.modelType }
                } else {
                    existingValid.take(MAX_OVERLAY_MODELS)
                }
                if (_selectedModelForInspection.value == null ||
                    result.modelsRankedByAicc.none { it.modelType == _selectedModelForInspection.value }
                ) {
                    _selectedModelForInspection.value = winner?.modelType
                }
                if (winner != null) {
                    updateExperimentById(snapshot.id) { exp ->
                        exp.copy(
                            bestModelName = winner.modelType.shortName,
                            bestModelR2 = winner.rSquared,
                            bestHalfLife = winner.halfLife,
                            updatedAt = System.currentTimeMillis()
                        )
                    }
                }
            }
        }
    }

    fun prepareForFitting(): Boolean {
        val current = activeExperiment.value ?: return false
        if (current.autoSortByTime) {
            sortActiveByTimeAscending()
        }
        _selectedTab.value = 1
        fitActiveExperiment()
        return true
    }

    companion object {
        const val MAX_OVERLAY_MODELS = 4
        const val DEFAULT_OVERLAY_COUNT = 3
    }

    private fun updateActive(transform: (KineticExperiment) -> KineticExperiment) {
        val id = _activeExperimentId.value ?: return
        updateExperimentById(id, transform)
    }

    private fun updateExperimentById(
        id: String,
        transform: (KineticExperiment) -> KineticExperiment
    ) {
        mutateList { list ->
            list.map { if (it.id == id) transform(it) else it }
                .sortedByDescending { it.updatedAt }
        }
    }

    private fun mutateList(transform: (List<KineticExperiment>) -> List<KineticExperiment>) {
        _experiments.update { current ->
            val updated = transform(current)
            store?.saveAll(updated)
            updated
        }
    }
}
