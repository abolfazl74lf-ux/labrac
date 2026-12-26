package com.example.ui.calculators.enzyme

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class EnzymeUiState(
    val assays: List<EnzymeAssay> = emptyList(),
    val activeAssayId: String? = null,
    val activeTab: EnzymeTab = EnzymeTab.MM_HILL_FIT,
    val fitSuite: EnzymeFitSuite? = null,
    val isFitting: Boolean = false,
    val chartView: EnzymeChartView = EnzymeChartView.V_VS_S,
    val plottedModels: Set<EnzymeModelType> = EnzymeModelType.entries.toSet(),
    val selectedModelType: EnzymeModelType? = null,
    // Handed-off values from Tab 1 / Tab 2
    val handedOffKmText: String? = null,
    val handedOffSubstrateUnit: SubstrateUnit? = null,
    val handedOffEnzymeConcText: String? = null,
    val handedOffEnzymeUnit: EnzymeConcUnit? = null,
    val handedOffKiText: String? = null,
    val handedOffInhibitionMode: InhibitionMechanism? = null,
    // Tab 2: Inhibition Lab state
    val inhibitionChartMode: InhibitionChartMode = InhibitionChartMode.LINEWEAVER_BURK,
    val inhibitionResult: InhibitionAnalysisResult? = null,
    val inhibitionError: String? = null,
    val isFittingInhibition: Boolean = false,
    // Tab 3: IC50 ⇌ Ki converter state
    val ic50Direction: Ic50Direction = Ic50Direction.IC50_TO_KI,
    val ic50Mechanism: InhibitionMechanism = InhibitionMechanism.COMPETITIVE,
    val ic50InputText: String = "50",
    val ic50PrimaryUnit: SubstrateUnit = SubstrateUnit.UM,
    val ic50SubstrateText: String = "40",
    val ic50SubstrateUnit: SubstrateUnit = SubstrateUnit.UM,
    val ic50KmText: String = "40",
    val ic50KmUnit: SubstrateUnit = SubstrateUnit.UM,
    val ic50MixedAlphaText: String = "2.5",
    val ic50TightBindingEnabled: Boolean = false,
    val ic50EnzymeText: String = "0.05",
    val ic50EnzymeUnit: EnzymeConcUnit = EnzymeConcUnit.UM,
    val ic50Result: Ic50ConversionResult? = null,
    val statusMessage: String? = null
) {
    val activeAssay: EnzymeAssay?
        get() = activeAssayId?.let { id -> assays.firstOrNull { it.id == id } }
}

class EnzymeKineticsViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = EnzymeKineticsStorage(application)
    private val _uiState = MutableStateFlow(EnzymeUiState())
    val uiState: StateFlow<EnzymeUiState> = _uiState.asStateFlow()
    private var fitJob: Job? = null
    private var inhibitionFitJob: Job? = null

    init {
        val loaded = storage.loadAssays()
        _uiState.value = EnzymeUiState(assays = loaded)
        recomputeIc50()
    }

    fun openAssay(id: String) {
        val assay = _uiState.value.assays.firstOrNull { it.id == id } ?: return
        fitJob?.cancel()
        inhibitionFitJob?.cancel()
        val subUnit = assay.substrateUnitEnum()
        _uiState.update {
            it.copy(
                activeAssayId = id,
                activeTab = EnzymeTab.MM_HILL_FIT,
                fitSuite = null,
                isFitting = false,
                chartView = EnzymeChartView.V_VS_S,
                plottedModels = EnzymeModelType.entries.toSet(),
                selectedModelType = null,
                inhibitionResult = null,
                inhibitionError = null,
                isFittingInhibition = false,
                ic50SubstrateUnit = subUnit,
                ic50KmUnit = subUnit,
                ic50EnzymeText = assay.enzymeConcText.ifBlank { it.ic50EnzymeText },
                ic50EnzymeUnit = assay.enzymeConcUnitEnum()
            )
        }
        recomputeIc50()
        runFit(debounceMs = 0L)
        if (assay.safeInhibitedRows().isNotEmpty()) {
            runInhibitionFit(debounceMs = 0L)
        }
    }

    fun closeEditor() {
        fitJob?.cancel()
        inhibitionFitJob?.cancel()
        flushSave()
        _uiState.update { it.copy(activeAssayId = null, isFitting = false, isFittingInhibition = false) }
    }

    fun selectTab(tab: EnzymeTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == EnzymeTab.INHIBITION_LAB) {
            runInhibitionFit(debounceMs = 0L)
        } else if (tab == EnzymeTab.IC50_KI) {
            recomputeIc50()
        }
    }

    fun setChartView(view: EnzymeChartView) {
        _uiState.update { it.copy(chartView = view) }
    }

    fun selectModel(model: EnzymeModelType) {
        _uiState.update { it.copy(selectedModelType = model) }
    }

    fun togglePlottedModel(model: EnzymeModelType) {
        _uiState.update { state ->
            val cur = state.plottedModels
            if (model in cur) {
                if (cur.size <= 1) state.copy(statusMessage = "Keep at least 1 model plotted")
                else state.copy(plottedModels = cur - model)
            } else {
                state.copy(plottedModels = cur + model)
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun handoffKmToIc50Tab() {
        val state = _uiState.value
        val active = state.activeAssay ?: return
        val suite = state.fitSuite ?: return
        val modelRes = suite.results.firstOrNull { it.model == state.selectedModelType && it.succeeded }
            ?: suite.bestModel
            ?: return
        val kmOrK05 = modelRes.rawParams["Km"] ?: modelRes.rawParams["K05"] ?: return
        val kmText = EnzymeKineticsEngine.formatParam(kmOrK05)
        val subUnit = active.substrateUnitEnum()
        val enzText = active.enzymeConcText.ifBlank { state.ic50EnzymeText }
        val enzUnit = active.enzymeConcUnitEnum()
        _uiState.update {
            it.copy(
                handedOffKmText = kmText,
                handedOffSubstrateUnit = subUnit,
                handedOffEnzymeConcText = active.enzymeConcText.ifBlank { null },
                handedOffEnzymeUnit = enzUnit,
                ic50KmText = kmText,
                ic50KmUnit = subUnit,
                ic50SubstrateUnit = subUnit,
                ic50EnzymeText = enzText,
                ic50EnzymeUnit = enzUnit,
                activeTab = EnzymeTab.IC50_KI,
                statusMessage = "Passed ${if (modelRes.model == EnzymeModelType.HILL) "K0.5" else "Km"} = $kmText ${subUnit.label} to IC50 ⇌ Ki"
            )
        }
        recomputeIc50()
    }

    fun sendKiAndKmToIc50Tab() {
        val state = _uiState.value
        val active = state.activeAssay ?: return
        val res = state.inhibitionResult ?: return
        val kiValue = when (res.mechanism) {
            InhibitionMechanism.UNCOMPETITIVE -> res.kiPrimeInSubstrateUnit
            else -> res.kiInSubstrateUnit ?: res.kiPrimeInSubstrateUnit
        } ?: return
        val kiText = EnzymeKineticsEngine.formatParam(kiValue)
        val kmText = EnzymeKineticsEngine.formatParam(res.controlKm)
        val subUnit = res.substrateUnit
        val alphaVal = if (res.mechanism == InhibitionMechanism.MIXED &&
            res.kiInSubstrateUnit != null &&
            res.kiPrimeInSubstrateUnit != null &&
            res.kiInSubstrateUnit > 0.0
        ) {
            EnzymeKineticsEngine.formatParam(res.kiPrimeInSubstrateUnit / res.kiInSubstrateUnit)
        } else state.ic50MixedAlphaText

        _uiState.update {
            it.copy(
                handedOffKmText = kmText,
                handedOffSubstrateUnit = subUnit,
                handedOffKiText = kiText,
                handedOffInhibitionMode = res.mechanism,
                handedOffEnzymeConcText = active.enzymeConcText.ifBlank { null },
                handedOffEnzymeUnit = active.enzymeConcUnitEnum(),
                ic50Direction = Ic50Direction.KI_TO_IC50,
                ic50Mechanism = res.mechanism,
                ic50InputText = kiText,
                ic50PrimaryUnit = subUnit,
                ic50KmText = kmText,
                ic50KmUnit = subUnit,
                ic50SubstrateUnit = subUnit,
                ic50SubstrateText = kmText,
                ic50MixedAlphaText = alphaVal,
                ic50EnzymeText = active.enzymeConcText.ifBlank { it.ic50EnzymeText },
                ic50EnzymeUnit = active.enzymeConcUnitEnum(),
                activeTab = EnzymeTab.IC50_KI,
                statusMessage = "Sent ${res.mechanism.shortLabel} Ki = $kiText & Km = $kmText ${subUnit.label} to IC50 ⇌ Ki"
            )
        }
        recomputeIc50()
    }

    fun runFit(force: Boolean = false, debounceMs: Long = 0L) {
        val active = _uiState.value.activeAssay ?: return
        val sig = EnzymeKineticsEngine.buildDataSignature(active)
        val existing = _uiState.value.fitSuite
        if (!force && existing != null && existing.dataSignature == sig) return

        fitJob?.cancel()
        fitJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            _uiState.update { it.copy(isFitting = true) }
            val suite = withContext(Dispatchers.Default) {
                EnzymeKineticsEngine.fitAllModels(active)
            }
            val current = _uiState.value.activeAssay
            if (current == null || current.id != active.id) return@launch

            val succeeded = suite.results.filter { it.succeeded }
            val nextSelected = _uiState.value.selectedModelType?.takeIf { m -> succeeded.any { it.model == m } }
                ?: suite.bestModel?.model
            val summaryBadge = suite.bestModel?.let { best ->
                EnzymeKineticsEngine.buildSummaryBadge(best, suite.substrateUnit, suite.velocityUnit)
            }

            _uiState.update { state ->
                val updatedList = when {
                    summaryBadge != null -> state.assays.map { a ->
                        if (a.id == active.id && a.bestModelSummary != summaryBadge) a.copy(bestModelSummary = summaryBadge) else a
                    }
                    suite.errorMessage != null -> state.assays.map { a ->
                        if (a.id == active.id && a.bestModelSummary != null) a.copy(bestModelSummary = null) else a
                    }
                    else -> state.assays
                }
                if (updatedList !== state.assays) storage.saveAssays(updatedList)
                state.copy(
                    assays = updatedList,
                    fitSuite = suite,
                    isFitting = false,
                    selectedModelType = nextSelected
                )
            }
        }
    }

    // ---- Tab 2: Inhibition Lab ----

    fun setInhibitionChartMode(mode: InhibitionChartMode) {
        _uiState.update { it.copy(inhibitionChartMode = mode) }
    }

    fun updateInhibitorConc(text: String) {
        mutateActive { it.copy(inhibitorConcText = text, updatedAtMillis = System.currentTimeMillis()) }
        runInhibitionFit(debounceMs = 260L)
    }

    fun setInhibitorConcUnit(unit: SubstrateUnit) {
        mutateActive { it.copy(inhibitorConcUnit = unit.name, updatedAtMillis = System.currentTimeMillis()) }
        runInhibitionFit(debounceMs = 0L)
    }

    fun addInhibitedRow() {
        mutateActive { assay ->
            val rows = assay.safeInhibitedRows() + EnzymeDataRow()
            assay.copy(inhibitedRows = rows, updatedAtMillis = System.currentTimeMillis())
        }
    }

    fun updateInhibitedRow(rowId: String, sText: String? = null, vText: String? = null) {
        mutateActive { assay ->
            val updated = assay.safeInhibitedRows().map { r ->
                if (r.id == rowId) r.copy(sText = sText ?: r.sText, vText = vText ?: r.vText) else r
            }
            assay.copy(inhibitedRows = updated, updatedAtMillis = System.currentTimeMillis())
        }
        runInhibitionFit(debounceMs = 260L)
    }

    fun deleteInhibitedRow(rowId: String) {
        mutateActive { assay ->
            val updated = assay.safeInhibitedRows().filterNot { it.id == rowId }
            assay.copy(inhibitedRows = updated, updatedAtMillis = System.currentTimeMillis())
        }
        runInhibitionFit(debounceMs = 0L)
    }

    fun sortInhibitedRowsByS() {
        mutateActive { assay ->
            val sorted = assay.safeInhibitedRows().sortedBy { EnzymeMath.parseDouble(it.sText) ?: Double.MAX_VALUE }
            assay.copy(inhibitedRows = sorted, updatedAtMillis = System.currentTimeMillis())
        }
    }

    fun clearInhibitedRows() {
        mutateActive { it.copy(inhibitedRows = emptyList(), updatedAtMillis = System.currentTimeMillis()) }
        _uiState.update {
            it.copy(
                inhibitionResult = null,
                inhibitionError = "Add at least 4 inhibited ([S], v₀) points or load an inhibition sample.",
                statusMessage = "Inhibited data cleared"
            )
        }
    }

    fun importInhibitedCsvText(raw: String): Boolean {
        val parsed = EnzymeMath.parseCsvRows(raw)
        if (parsed.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "No valid numeric pairs found in CSV") }
            return false
        }
        val sorted = parsed.sortedBy { EnzymeMath.parseDouble(it.sText) ?: Double.MAX_VALUE }
        mutateActive { it.copy(inhibitedRows = sorted, updatedAtMillis = System.currentTimeMillis()) }
        _uiState.update { it.copy(inhibitionResult = null, statusMessage = "Imported ${sorted.size} inhibited rows") }
        runInhibitionFit(force = true, debounceMs = 0L)
        return true
    }

    fun loadInhibitionSample(kind: InhibitionSampleKind) {
        val active = _uiState.value.activeAssay ?: return
        val pair = InhibitionSampleDatasets.createPair(kind)
        mutateById(active.id) { assay ->
            assay.copy(
                inhibitorName = pair.inhibitorName,
                substrateUnit = pair.substrateUnit.name,
                velocityUnit = pair.velocityUnit.name,
                rows = pair.controlRows,
                inhibitorConcText = pair.inhibitorConcText,
                inhibitorConcUnit = pair.inhibitorUnit.name,
                inhibitedRows = pair.inhibitedRows,
                updatedAtMillis = System.currentTimeMillis()
            )
        }
        _uiState.update {
            it.copy(
                fitSuite = null,
                inhibitionResult = null,
                inhibitionError = null,
                statusMessage = "Loaded ${kind.title} (${kind.inhibitorConcText} ${kind.inhibitorUnit.label})"
            )
        }
        runFit(force = true, debounceMs = 0L)
        runInhibitionFit(force = true, debounceMs = 0L)
    }

    fun runInhibitionFit(force: Boolean = false, debounceMs: Long = 0L) {
        val active = _uiState.value.activeAssay ?: return
        val inhConcText = active.inhibitorConcText.orEmpty()
        val inhUnit = active.inhibitorConcUnitEnum()
        val inhRows = active.safeInhibitedRows()
        val sig = EnzymeInhibitionEngine.buildInhibitionSignature(active, inhConcText, inhUnit, inhRows)
        val existing = _uiState.value.inhibitionResult
        if (!force && existing != null && existing.dataSignature == sig) return

        inhibitionFitJob?.cancel()
        inhibitionFitJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val ctrlPts = EnzymeMath.computeValidPoints(active)
            val inhPts = EnzymeInhibitionEngine.computeValidPointsFromRows(inhRows)
            val inhConc = EnzymeMath.parseDouble(inhConcText) ?: Double.NaN
            _uiState.update { it.copy(isFittingInhibition = true) }

            val (result, error) = withContext(Dispatchers.Default) {
                EnzymeInhibitionEngine.analyzeInhibition(
                    dataSignature = sig,
                    controlPoints = ctrlPts,
                    inhibitedPoints = inhPts,
                    inhibitorConcRaw = inhConc,
                    inhibitorUnit = inhUnit,
                    substrateUnit = active.substrateUnitEnum(),
                    velocityUnit = active.velocityUnitEnum()
                )
            }
            val current = _uiState.value.activeAssay
            if (current == null || current.id != active.id) return@launch
            _uiState.update {
                it.copy(
                    inhibitionResult = result,
                    inhibitionError = error,
                    isFittingInhibition = false
                )
            }
        }
    }

    // ---- Tab 3: IC50 ⇌ Ki ----

    fun setIc50Direction(dir: Ic50Direction) {
        _uiState.update { it.copy(ic50Direction = dir) }
        recomputeIc50()
    }

    fun setIc50Mechanism(mode: InhibitionMechanism) {
        _uiState.update { it.copy(ic50Mechanism = mode) }
        recomputeIc50()
    }

    fun updateIc50Input(text: String) {
        _uiState.update { it.copy(ic50InputText = text) }
        recomputeIc50()
    }

    fun setIc50PrimaryUnit(unit: SubstrateUnit) {
        _uiState.update { it.copy(ic50PrimaryUnit = unit) }
        recomputeIc50()
    }

    fun updateIc50Substrate(text: String) {
        _uiState.update { it.copy(ic50SubstrateText = text) }
        recomputeIc50()
    }

    fun setIc50SubstrateUnit(unit: SubstrateUnit) {
        _uiState.update { it.copy(ic50SubstrateUnit = unit) }
        recomputeIc50()
    }

    fun updateIc50Km(text: String) {
        _uiState.update { it.copy(ic50KmText = text) }
        recomputeIc50()
    }

    fun setIc50KmUnit(unit: SubstrateUnit) {
        _uiState.update { it.copy(ic50KmUnit = unit) }
        recomputeIc50()
    }

    fun updateIc50MixedAlpha(text: String) {
        _uiState.update { it.copy(ic50MixedAlphaText = text) }
        recomputeIc50()
    }

    fun setIc50TightBinding(enabled: Boolean) {
        _uiState.update { it.copy(ic50TightBindingEnabled = enabled) }
        recomputeIc50()
    }

    fun updateIc50EnzymeConc(text: String) {
        _uiState.update { it.copy(ic50EnzymeText = text) }
        recomputeIc50()
    }

    fun setIc50EnzymeUnit(unit: EnzymeConcUnit) {
        _uiState.update { it.copy(ic50EnzymeUnit = unit) }
        recomputeIc50()
    }

    private fun recomputeIc50() {
        val s = _uiState.value
        val result = EnzymeInhibitionEngine.convertIc50Ki(
            direction = s.ic50Direction,
            mechanism = s.ic50Mechanism,
            inputValue = EnzymeMath.parseDouble(s.ic50InputText) ?: Double.NaN,
            inputUnit = s.ic50PrimaryUnit,
            substrateConc = EnzymeMath.parseDouble(s.ic50SubstrateText) ?: Double.NaN,
            substrateUnit = s.ic50SubstrateUnit,
            km = EnzymeMath.parseDouble(s.ic50KmText) ?: Double.NaN,
            kmUnit = s.ic50KmUnit,
            mixedAlpha = EnzymeMath.parseDouble(s.ic50MixedAlphaText) ?: Double.NaN,
            tightBindingEnabled = s.ic50TightBindingEnabled,
            enzymeConc = EnzymeMath.parseDouble(s.ic50EnzymeText),
            enzymeUnit = s.ic50EnzymeUnit
        )
        _uiState.update { it.copy(ic50Result = result) }
    }

    fun buildShareText(): String? {
        val s = _uiState.value
        val active = s.activeAssay ?: return null
        return EnzymeInhibitionEngine.buildShareReport(
            activeTab = s.activeTab,
            assay = active,
            fitSuite = s.fitSuite,
            inhibitionResult = s.inhibitionResult,
            inhibitedRows = active.safeInhibitedRows(),
            ic50Direction = s.ic50Direction,
            ic50Result = s.ic50Result,
            ic50PrimaryUnit = s.ic50PrimaryUnit,
            ic50InputText = s.ic50InputText,
            ic50SubstrateText = s.ic50SubstrateText,
            ic50SubstrateUnit = s.ic50SubstrateUnit,
            ic50KmText = s.ic50KmText,
            ic50KmUnit = s.ic50KmUnit,
            ic50MixedAlphaText = s.ic50MixedAlphaText,
            ic50TightBindingEnabled = s.ic50TightBindingEnabled,
            ic50EnzymeText = s.ic50EnzymeText,
            ic50EnzymeUnit = s.ic50EnzymeUnit
        )
    }

    // ---- CRUD & Tab 1 mutations ----

    fun createAssay(title: String, substrateName: String, inhibitorName: String, notes: String) {
        val cleanTitle = title.trim().ifEmpty { "Untitled Enzyme Assay" }
        val newAssay = EnzymeAssay(
            title = cleanTitle,
            substrateName = substrateName.trim(),
            inhibitorName = inhibitorName.trim(),
            notes = notes.trim(),
            rows = listOf(EnzymeDataRow(), EnzymeDataRow(), EnzymeDataRow(), EnzymeDataRow()),
            updatedAtMillis = System.currentTimeMillis()
        )
        _uiState.update { state ->
            val updated = listOf(newAssay) + state.assays
            storage.saveAssays(updated)
            state.copy(
                assays = updated,
                activeAssayId = newAssay.id,
                activeTab = EnzymeTab.MM_HILL_FIT,
                fitSuite = null,
                selectedModelType = null,
                inhibitionResult = null,
                inhibitionError = null
            )
        }
        runFit(force = true, debounceMs = 0L)
    }

    fun updateAssayMetadata(id: String, title: String, substrateName: String, inhibitorName: String, notes: String) {
        val cleanTitle = title.trim().ifEmpty { "Untitled Enzyme Assay" }
        mutateById(id) { a ->
            a.copy(
                title = cleanTitle,
                substrateName = substrateName.trim(),
                inhibitorName = inhibitorName.trim(),
                notes = notes.trim(),
                updatedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun deleteAssay(id: String) {
        _uiState.update { state ->
            val updated = state.assays.filterNot { it.id == id }
            storage.saveAssays(updated)
            state.copy(
                assays = updated,
                activeAssayId = if (state.activeAssayId == id) null else state.activeAssayId
            )
        }
    }

    fun setSubstrateUnit(unit: SubstrateUnit) {
        mutateActive { it.copy(substrateUnit = unit.name, updatedAtMillis = System.currentTimeMillis()) }
        runFit(debounceMs = 0L)
        if (_uiState.value.activeTab == EnzymeTab.INHIBITION_LAB) runInhibitionFit(debounceMs = 0L)
    }

    fun setVelocityUnit(unit: VelocityUnit) {
        mutateActive { it.copy(velocityUnit = unit.name, updatedAtMillis = System.currentTimeMillis()) }
        runFit(debounceMs = 0L)
        if (_uiState.value.activeTab == EnzymeTab.INHIBITION_LAB) runInhibitionFit(debounceMs = 0L)
    }

    fun updateEnzymeConc(text: String) {
        mutateActive { it.copy(enzymeConcText = text, updatedAtMillis = System.currentTimeMillis()) }
    }

    fun setEnzymeConcUnit(unit: EnzymeConcUnit) {
        mutateActive { it.copy(enzymeConcUnit = unit.name, updatedAtMillis = System.currentTimeMillis()) }
    }

    fun addRow() {
        mutateActive { it.copy(rows = it.rows + EnzymeDataRow(), updatedAtMillis = System.currentTimeMillis()) }
    }

    fun updateRow(rowId: String, sText: String? = null, vText: String? = null) {
        mutateActive { assay ->
            assay.copy(
                rows = assay.rows.map { r ->
                    if (r.id == rowId) r.copy(sText = sText ?: r.sText, vText = vText ?: r.vText) else r
                },
                updatedAtMillis = System.currentTimeMillis()
            )
        }
        runFit(debounceMs = 260L)
    }

    fun deleteRow(rowId: String) {
        mutateActive { assay ->
            assay.copy(rows = assay.rows.filterNot { it.id == rowId }, updatedAtMillis = System.currentTimeMillis())
        }
        runFit(debounceMs = 0L)
    }

    fun sortRowsByS() {
        mutateActive { assay ->
            val sorted = assay.rows.sortedBy { EnzymeMath.parseDouble(it.sText) ?: Double.MAX_VALUE }
            assay.copy(rows = sorted, updatedAtMillis = System.currentTimeMillis())
        }
    }

    fun clearRows() {
        mutateActive { it.copy(rows = emptyList(), bestModelSummary = null, updatedAtMillis = System.currentTimeMillis()) }
        _uiState.update { it.copy(fitSuite = null, selectedModelType = null, inhibitionResult = null, statusMessage = "Data table cleared") }
    }

    fun loadSample(kind: EnzymeSampleKind) {
        val active = _uiState.value.activeAssay ?: return
        val sample = EnzymeSampleDatasets.createSample(kind, existingId = active.id)
        mutateById(active.id) { current ->
            sample.copy(
                inhibitorConcText = current.inhibitorConcText,
                inhibitorConcUnit = current.inhibitorConcUnit,
                inhibitedRows = current.inhibitedRows
            )
        }
        _uiState.update {
            it.copy(
                fitSuite = null,
                selectedModelType = null,
                plottedModels = EnzymeModelType.entries.toSet(),
                statusMessage = "Loaded: ${kind.title}"
            )
        }
        runFit(force = true, debounceMs = 0L)
    }

    fun importCsvText(raw: String): Boolean {
        val parsed = EnzymeMath.parseCsvRows(raw)
        if (parsed.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "No valid numeric pairs found in CSV") }
            return false
        }
        val sorted = parsed.sortedBy { EnzymeMath.parseDouble(it.sText) ?: Double.MAX_VALUE }
        mutateActive { it.copy(rows = sorted, updatedAtMillis = System.currentTimeMillis()) }
        _uiState.update { it.copy(fitSuite = null, statusMessage = "Imported ${sorted.size} rows (sorted by [S])") }
        runFit(force = true, debounceMs = 0L)
        return true
    }

    fun flushSave() {
        storage.saveAssays(_uiState.value.assays)
    }

    private fun mutateActive(transform: (EnzymeAssay) -> EnzymeAssay) {
        val id = _uiState.value.activeAssayId ?: return
        mutateById(id, transform)
    }

    private fun mutateById(id: String, transform: (EnzymeAssay) -> EnzymeAssay) {
        _uiState.update { state ->
            val updated = state.assays
                .map { if (it.id == id) transform(it) else it }
                .sortedByDescending { it.updatedAtMillis }
            storage.saveAssays(updated)
            state.copy(assays = updated)
        }
    }
}
