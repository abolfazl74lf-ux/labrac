package com.example.ui.calculators.physical.thermo

import android.content.Context
import androidx.lifecycle.ViewModel
import com.example.ui.calculators.physical.thermal.ThermalKineticsBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class ThermodynamicsUiState(
    val selectedTab: Int = 0, // 0 = Gibbs ΔG(T), 1 = Keq & Q, 2 = Van 't Hoff
    val energyUnit: ThermoEnergyUnit = ThermoEnergyUnit.KJ_PER_MOL,
    val tempUnit: ThermoTempUnit = ThermoTempUnit.KELVIN,

    // Tab 1: Gibbs ΔG(T)
    val deltaHText: String = "-92.2",
    val deltaSText: String = "-198.7",
    val tempText: String = "298.15",
    val gibbsResult: GibbsCalculationResult? = null,
    val gibbsError: String? = null,
    val gibbsImportBanner: String? = null,

    // Tab 2: Keq & Q
    val keqMode: KeqDirectionMode = KeqDirectionMode.DELTA_G_TO_KEQ,
    val inputDeltaGForKeq: String = "-32.96",
    val inputKeqText: String = "5.94e5",
    val keqTempText: String = "298.15",
    val reactionQuotientText: String = "1",
    val keqResult: KeqCalculationResult? = null,
    val keqError: String? = null,

    // Tab 3: Van 't Hoff
    val vanTHoffMode: VanTHoffMode = VanTHoffMode.MULTI_POINT,
    val twoPointSubMode: VanTHoffTwoPointSubMode = VanTHoffTwoPointSubMode.PREDICT_K2,
    val vanTHoffRefTempText: String = "298.15",
    val vanTHoffRows: List<VanTHoffRow> = defaultVanTHoffRows(ThermoTempUnit.KELVIN),
    val vanTHoffResult: VanTHoffRegressionResult? = null,
    val vanTHoffError: String? = null,
    val twoPointDeltaHText: String = "28.5",
    val twoPointT1Text: String = "298.15",
    val twoPointK1Text: String = "10.4",
    val twoPointT2Text: String = "328.15",
    val twoPointK2Text: String = "29.1",
    val predictK2Result: VanTHoffPredictK2Result? = null,
    val twoPointSolveResult: VanTHoffTwoPointSolveResult? = null,
    val twoPointError: String? = null,
    val vanTHoffImportBanner: String? = null
)

fun defaultVanTHoffRows(tempUnit: ThermoTempUnit): List<VanTHoffRow> {
    return VanTHoffSamples.adsorptionEndothermic.pointsCelsius.mapIndexed { idx, (cStr, kStr) ->
        val cVal = cStr.toDouble()
        val kVal = cVal + 273.15
        val tDisp = when (tempUnit) {
            ThermoTempUnit.KELVIN -> String.format(Locale.US, "%.2f", kVal).trimEnd('0').trimEnd('.')
            ThermoTempUnit.CELSIUS -> cStr
        }
        VanTHoffRow(id = idx + 1L, tempText = tDisp, keqText = kStr)
    }
}

class ThermodynamicsViewModel : ViewModel() {

    private var storage: ThermodynamicsStorage? = null
    private var isInitialized = false
    private var nextRowId = 100L

    private val _uiState = MutableStateFlow(ThermodynamicsUiState())
    val uiState: StateFlow<ThermodynamicsUiState> = _uiState.asStateFlow()

    init {
        recalculateAll()
    }

    fun initialize(context: Context) {
        if (isInitialized) return
        val localStorage = ThermodynamicsStorage.fromContext(context)
        storage = localStorage
        val saved = localStorage.load()
        if (saved != null) {
            val loadedRows = saved.vanTHoffRows?.map {
                VanTHoffRow(id = it.id, tempText = it.tempText, keqText = it.keqText)
            }?.takeIf { it.isNotEmpty() } ?: defaultVanTHoffRows(saved.tempUnit)
            val maxId = loadedRows.maxOfOrNull { it.id } ?: 0L
            if (maxId >= nextRowId) nextRowId = maxId + 1L

            val defaultRefTemp = if (saved.tempUnit == ThermoTempUnit.KELVIN) "298.15" else "25"
            val defaultT1 = if (saved.tempUnit == ThermoTempUnit.KELVIN) "298.15" else "25"
            val defaultT2 = if (saved.tempUnit == ThermoTempUnit.KELVIN) "328.15" else "55"
            val defaultDH = formatClean(saved.energyUnit.fromKj(28.5), 2)

            _uiState.value = ThermodynamicsUiState(
                selectedTab = saved.selectedTab.coerceIn(0, 2),
                energyUnit = saved.energyUnit,
                tempUnit = saved.tempUnit,
                deltaHText = saved.deltaHText,
                deltaSText = saved.deltaSText,
                tempText = saved.tempText,
                keqMode = saved.keqMode,
                inputDeltaGForKeq = saved.inputDeltaGForKeq,
                inputKeqText = saved.inputKeqText,
                keqTempText = saved.keqTempText,
                reactionQuotientText = saved.reactionQuotientText,
                vanTHoffMode = saved.vanTHoffMode ?: VanTHoffMode.MULTI_POINT,
                twoPointSubMode = saved.twoPointSubMode ?: VanTHoffTwoPointSubMode.PREDICT_K2,
                vanTHoffRefTempText = saved.vanTHoffRefTempText ?: defaultRefTemp,
                vanTHoffRows = loadedRows,
                twoPointDeltaHText = saved.twoPointDeltaHText ?: defaultDH,
                twoPointT1Text = saved.twoPointT1Text ?: defaultT1,
                twoPointK1Text = saved.twoPointK1Text ?: "10.4",
                twoPointT2Text = saved.twoPointT2Text ?: defaultT2,
                twoPointK2Text = saved.twoPointK2Text ?: "29.1"
            )
            recalculateAll()
        }
        isInitialized = true
    }

    fun setSelectedTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index.coerceIn(0, 2)) }
        persist()
    }

    fun setEnergyUnit(targetUnit: ThermoEnergyUnit) {
        val current = _uiState.value
        if (current.energyUnit == targetUnit) return

        val convertEnthalpy: (String) -> String = { raw ->
            ThermodynamicsEngine.parseNumber(raw)?.let { v ->
                val kj = current.energyUnit.toKj(v)
                formatClean(targetUnit.fromKj(kj), 2)
            } ?: raw
        }
        val convertEntropy: (String) -> String = { raw ->
            ThermodynamicsEngine.parseNumber(raw)?.let { v ->
                val j = current.energyUnit.entropyToJ(v)
                formatClean(targetUnit.entropyFromJ(j), 2)
            } ?: raw
        }

        _uiState.update {
            it.copy(
                energyUnit = targetUnit,
                deltaHText = convertEnthalpy(it.deltaHText),
                deltaSText = convertEntropy(it.deltaSText),
                inputDeltaGForKeq = convertEnthalpy(it.inputDeltaGForKeq),
                twoPointDeltaHText = convertEnthalpy(it.twoPointDeltaHText)
            )
        }
        recalculateAll()
        persist()
    }

    fun setTempUnit(targetUnit: ThermoTempUnit) {
        val current = _uiState.value
        if (current.tempUnit == targetUnit) return

        val convertTemp: (String) -> String = { raw ->
            ThermodynamicsEngine.parseNumber(raw)?.let { v ->
                val k = current.tempUnit.toKelvin(v)
                formatClean(targetUnit.fromKelvin(k), 2)
            } ?: raw
        }

        _uiState.update {
            it.copy(
                tempUnit = targetUnit,
                tempText = convertTemp(it.tempText),
                keqTempText = convertTemp(it.keqTempText),
                vanTHoffRefTempText = convertTemp(it.vanTHoffRefTempText),
                vanTHoffRows = it.vanTHoffRows.map { row ->
                    row.copy(tempText = convertTemp(row.tempText))
                },
                twoPointT1Text = convertTemp(it.twoPointT1Text),
                twoPointT2Text = convertTemp(it.twoPointT2Text)
            )
        }
        recalculateAll()
        persist()
    }

    // --- Tab 1: Gibbs ΔG(T) ---

    fun onDeltaHChanged(text: String) {
        _uiState.update { it.copy(deltaHText = text) }
        recalculateGibbs()
        persist()
    }

    fun onDeltaSChanged(text: String) {
        _uiState.update { it.copy(deltaSText = text) }
        recalculateGibbs()
        persist()
    }

    fun onTempChanged(text: String) {
        _uiState.update { it.copy(tempText = text) }
        recalculateGibbs()
        persist()
    }

    fun onTempSliderChanged(tempKelvin: Float) {
        val unit = _uiState.value.tempUnit
        val displayVal = unit.fromKelvin(tempKelvin.toDouble())
        _uiState.update { it.copy(tempText = formatClean(displayVal, 1)) }
        recalculateGibbs()
        persist()
    }

    fun loadPreset(preset: ThermoPreset) {
        val s = _uiState.value
        val dHDisp = s.energyUnit.fromKj(preset.deltaHKj)
        val dSDisp = s.energyUnit.entropyFromJ(preset.deltaSJ)
        val tDisp = s.tempUnit.fromKelvin(preset.tempK)
        _uiState.update {
            it.copy(
                deltaHText = formatClean(dHDisp, 2),
                deltaSText = formatClean(dSDisp, 2),
                tempText = formatClean(tDisp, 2)
            )
        }
        recalculateGibbs()
        persist()
    }

    fun resetGibbsTab() {
        loadPreset(ThermoPresets.haberAmmonia)
    }

    /**
     * 1-click bridge from Tab 1 (Gibbs ΔG(T)) to Tab 2 (Keq & Q).
     */
    fun sendGibbsToKeqTab(): Boolean {
        val s = _uiState.value
        val gibbs = s.gibbsResult ?: return false
        val dGDisp = s.energyUnit.fromKj(gibbs.deltaGKj)
        val tDisp = s.tempUnit.fromKelvin(gibbs.tempK)
        _uiState.update {
            it.copy(
                keqMode = KeqDirectionMode.DELTA_G_TO_KEQ,
                inputDeltaGForKeq = formatClean(dGDisp, 2),
                keqTempText = formatClean(tDisp, 2),
                selectedTab = 1
            )
        }
        recalculateEquilibrium()
        persist()
        return true
    }

    // --- Tab 2: Keq & Q ---

    fun setKeqMode(mode: KeqDirectionMode) {
        val current = _uiState.value
        if (current.keqMode == mode) return
        val existingRes = current.keqResult
        _uiState.update {
            when (mode) {
                KeqDirectionMode.DELTA_G_TO_KEQ -> it.copy(
                    keqMode = mode,
                    inputDeltaGForKeq = existingRes?.let { r ->
                        formatClean(it.energyUnit.fromKj(r.deltaG0Kj), 2)
                    } ?: it.inputDeltaGForKeq
                )
                KeqDirectionMode.KEQ_TO_DELTA_G -> it.copy(
                    keqMode = mode,
                    inputKeqText = existingRes?.let { r ->
                        ThermodynamicsEngine.formatScientificCompact(r.keq)
                    } ?: it.inputKeqText
                )
            }
        }
        recalculateEquilibrium()
        persist()
    }

    fun onInputDeltaGForKeqChanged(text: String) {
        _uiState.update { it.copy(inputDeltaGForKeq = text) }
        recalculateEquilibrium()
        persist()
    }

    fun onInputKeqChanged(text: String) {
        _uiState.update { it.copy(inputKeqText = text) }
        recalculateEquilibrium()
        persist()
    }

    fun onKeqTempChanged(text: String) {
        _uiState.update { it.copy(keqTempText = text) }
        recalculateEquilibrium()
        persist()
    }

    fun onReactionQuotientChanged(text: String) {
        _uiState.update { it.copy(reactionQuotientText = text) }
        recalculateEquilibrium()
        persist()
    }

    fun resetKeqTab() {
        val s = _uiState.value
        val defaultDg = s.energyUnit.fromKj(-32.96)
        val defaultT = s.tempUnit.fromKelvin(298.15)
        _uiState.update {
            it.copy(
                keqMode = KeqDirectionMode.DELTA_G_TO_KEQ,
                inputDeltaGForKeq = formatClean(defaultDg, 2),
                inputKeqText = "5.94e5",
                keqTempText = formatClean(defaultT, 2),
                reactionQuotientText = "1"
            )
        }
        recalculateEquilibrium()
        persist()
    }

    // --- Tab 3: Van 't Hoff ---

    fun setVanTHoffMode(mode: VanTHoffMode) {
        _uiState.update { it.copy(vanTHoffMode = mode) }
        recalculateVanTHoff()
        persist()
    }

    fun setTwoPointSubMode(subMode: VanTHoffTwoPointSubMode) {
        _uiState.update { it.copy(twoPointSubMode = subMode) }
        recalculateTwoPoint()
        persist()
    }

    fun onVanTHoffRefTempChanged(text: String) {
        _uiState.update { it.copy(vanTHoffRefTempText = text) }
        recalculateVanTHoff()
        persist()
    }

    fun onVanTHoffRowTempChanged(id: Long, text: String) {
        _uiState.update { state ->
            state.copy(
                vanTHoffRows = state.vanTHoffRows.map { row ->
                    if (row.id == id) row.copy(tempText = text) else row
                }
            )
        }
        recalculateVanTHoff()
        persist()
    }

    fun onVanTHoffRowKeqChanged(id: Long, text: String) {
        _uiState.update { state ->
            state.copy(
                vanTHoffRows = state.vanTHoffRows.map { row ->
                    if (row.id == id) row.copy(keqText = text) else row
                }
            )
        }
        recalculateVanTHoff()
        persist()
    }

    fun addVanTHoffRow() {
        val id = nextRowId++
        _uiState.update { state ->
            state.copy(vanTHoffRows = state.vanTHoffRows + VanTHoffRow(id = id, tempText = "", keqText = ""))
        }
        recalculateVanTHoff()
        persist()
    }

    fun removeVanTHoffRow(id: Long) {
        _uiState.update { state ->
            val updated = state.vanTHoffRows.filterNot { it.id == id }
            state.copy(vanTHoffRows = if (updated.isNotEmpty()) updated else listOf(VanTHoffRow(id = nextRowId++, tempText = "", keqText = "")))
        }
        recalculateVanTHoff()
        persist()
    }

    fun loadVanTHoffSample(sample: VanTHoffSampleDataset) {
        val unit = _uiState.value.tempUnit
        val rows = sample.pointsCelsius.map { (cStr, kStr) ->
            val cVal = cStr.toDouble()
            val tDisp = when (unit) {
                ThermoTempUnit.CELSIUS -> cStr
                ThermoTempUnit.KELVIN -> formatClean(cVal + 273.15, 2)
            }
            VanTHoffRow(id = nextRowId++, tempText = tDisp, keqText = kStr)
        }
        val refTempDisp = if (unit == ThermoTempUnit.KELVIN) "298.15" else "25"
        _uiState.update {
            it.copy(
                vanTHoffRows = rows,
                vanTHoffRefTempText = refTempDisp
            )
        }
        recalculateVanTHoff()
        persist()
    }

    fun resetVanTHoffMultiPoint() {
        loadVanTHoffSample(VanTHoffSamples.adsorptionEndothermic)
    }

    fun dismissVanTHoffImportBanner() {
        _uiState.update { it.copy(vanTHoffImportBanner = null) }
    }

    /**
     * Appends an incoming dimensionless (T, K°eq) point sent from Adsorption Isotherm Fitter
     * via ThermalKineticsBridge and opens Tab 3 Multi-Point Van 't Hoff mode.
     */
    fun consumeIncomingIsothermPoint(): Boolean {
        val incoming = ThermalKineticsBridge.consumeIsothermToVanTHoff() ?: return false
        val s = _uiState.value
        val tDisp = formatClean(s.tempUnit.fromKelvin(incoming.tempKelvin), 2)
        val kDisp = if (incoming.kEqDimensionless >= 1e5 || incoming.kEqDimensionless < 1e-3) {
            String.format(Locale.US, "%.4e", incoming.kEqDimensionless)
        } else {
            formatClean(incoming.kEqDimensionless, 4)
        }
        val newRow = VanTHoffRow(id = nextRowId++, tempText = tDisp, keqText = kDisp)
        val nonBlankRows = s.vanTHoffRows.filter { it.tempText.isNotBlank() || it.keqText.isNotBlank() }
        val banner = "Added (${tDisp} ${s.tempUnit.label}, K°eq = $kDisp) from ${incoming.sourceExperimentName} (${incoming.modelName})"
        _uiState.update {
            it.copy(
                selectedTab = 2,
                vanTHoffMode = VanTHoffMode.MULTI_POINT,
                vanTHoffRows = nonBlankRows + newRow,
                vanTHoffImportBanner = banner
            )
        }
        recalculateVanTHoff()
        persist()
        return true
    }

    fun dismissGibbsImportBanner() {
        _uiState.update { it.copy(gibbsImportBanner = null) }
    }

    /**
     * Imports ΔH°rxn (kJ/mol) and ΔS°rxn (J/(mol·K)) from Calorimetry & Reaction Heat
     * via ThermalKineticsBridge and opens Tab 1 (Gibbs ΔG(T)) with live curve & Teq.
     */
    fun consumeIncomingCalorimetryPayload(): Boolean {
        val incoming = ThermalKineticsBridge.consumeCalorimetryToGibbs() ?: return false
        val s = _uiState.value
        val dHDisp = formatClean(s.energyUnit.fromKj(incoming.deltaHKjPerMol), 2)
        val dSDisp = formatClean(s.energyUnit.entropyFromJ(incoming.deltaSJPerMolK), 2)
        val tempDisp = formatClean(s.tempUnit.fromKelvin(298.15), 2)
        val banner = "Imported ΔH° & ΔS° from Calorimetry (${incoming.equationLabel})"
        _uiState.update {
            it.copy(
                selectedTab = 0,
                deltaHText = dHDisp,
                deltaSText = dSDisp,
                tempText = tempDisp,
                gibbsImportBanner = banner
            )
        }
        recalculateGibbs()
        persist()
        return true
    }

    fun onTwoPointDeltaHChanged(text: String) {
        _uiState.update { it.copy(twoPointDeltaHText = text) }
        recalculateTwoPoint()
        persist()
    }

    fun onTwoPointT1Changed(text: String) {
        _uiState.update { it.copy(twoPointT1Text = text) }
        recalculateTwoPoint()
        persist()
    }

    fun onTwoPointK1Changed(text: String) {
        _uiState.update { it.copy(twoPointK1Text = text) }
        recalculateTwoPoint()
        persist()
    }

    fun onTwoPointT2Changed(text: String) {
        _uiState.update { it.copy(twoPointT2Text = text) }
        recalculateTwoPoint()
        persist()
    }

    fun onTwoPointK2Changed(text: String) {
        _uiState.update { it.copy(twoPointK2Text = text) }
        recalculateTwoPoint()
        persist()
    }

    fun resetTwoPointVanTHoff() {
        val s = _uiState.value
        val dHDisp = formatClean(s.energyUnit.fromKj(28.5), 2)
        val t1Disp = formatClean(s.tempUnit.fromKelvin(298.15), 2)
        val t2Disp = formatClean(s.tempUnit.fromKelvin(328.15), 2)
        _uiState.update {
            it.copy(
                twoPointDeltaHText = dHDisp,
                twoPointT1Text = t1Disp,
                twoPointK1Text = "10.4",
                twoPointT2Text = t2Disp,
                twoPointK2Text = "29.1"
            )
        }
        recalculateTwoPoint()
        persist()
    }

    /**
     * 1-click bridge from Tab 3 Multi-Point Van 't Hoff to Tab 1 (Gibbs ΔG(T)).
     */
    fun sendVanTHoffToGibbsTab(): Boolean {
        val s = _uiState.value
        val res = s.vanTHoffResult ?: return false
        pushThermodynamicsToGibbs(res.deltaHKj, res.deltaSJ, res.refTempK)
        return true
    }

    /**
     * 1-click bridge from Tab 3 2-Point Van 't Hoff Solve mode to Tab 1 (Gibbs ΔG(T)).
     */
    fun sendTwoPointToGibbsTab(): Boolean {
        val s = _uiState.value
        val res = s.twoPointSolveResult ?: return false
        pushThermodynamicsToGibbs(res.deltaHKj, res.deltaSJ, res.t1K)
        return true
    }

    private fun pushThermodynamicsToGibbs(deltaHKj: Double, deltaSJ: Double, tempK: Double) {
        val s = _uiState.value
        _uiState.update {
            it.copy(
                deltaHText = formatClean(s.energyUnit.fromKj(deltaHKj), 2),
                deltaSText = formatClean(s.energyUnit.entropyFromJ(deltaSJ), 2),
                tempText = formatClean(s.tempUnit.fromKelvin(tempK), 2),
                selectedTab = 0
            )
        }
        recalculateGibbs()
        persist()
    }

    // --- Calculations ---

    private fun recalculateAll() {
        recalculateGibbs()
        recalculateEquilibrium()
        recalculateVanTHoff()
        recalculateTwoPoint()
    }

    private fun recalculateGibbs() {
        val s = _uiState.value
        val dHRaw = ThermodynamicsEngine.parseNumber(s.deltaHText)
        val dSRaw = ThermodynamicsEngine.parseNumber(s.deltaSText)
        val tRaw = ThermodynamicsEngine.parseNumber(s.tempText)

        if (dHRaw == null || dSRaw == null || tRaw == null) {
            _uiState.update {
                it.copy(
                    gibbsResult = null,
                    gibbsError = "Enter valid numeric values for ΔH, ΔS, and Temperature."
                )
            }
            return
        }

        val tempK = s.tempUnit.toKelvin(tRaw)
        if (tempK <= 0.0) {
            _uiState.update {
                it.copy(
                    gibbsResult = null,
                    gibbsError = "Temperature must be above absolute zero (0 K)."
                )
            }
            return
        }

        val dHKj = s.energyUnit.toKj(dHRaw)
        val dSJ = s.energyUnit.entropyToJ(dSRaw)
        val result = ThermodynamicsEngine.calculateGibbs(dHKj, dSJ, tempK, s.energyUnit, s.tempUnit)
        _uiState.update {
            it.copy(
                gibbsResult = result,
                gibbsError = if (result == null) "Could not compute ΔG with these values." else null
            )
        }
    }

    private fun recalculateEquilibrium() {
        val s = _uiState.value
        val tRaw = ThermodynamicsEngine.parseNumber(s.keqTempText)
        val tempK = tRaw?.let { s.tempUnit.toKelvin(it) }

        if (tempK == null || tempK <= 0.0) {
            _uiState.update {
                it.copy(
                    keqResult = null,
                    keqError = "Enter a valid temperature above absolute zero (0 K)."
                )
            }
            return
        }

        val dG0Kj = if (s.keqMode == KeqDirectionMode.DELTA_G_TO_KEQ) {
            ThermodynamicsEngine.parseNumber(s.inputDeltaGForKeq)?.let { s.energyUnit.toKj(it) }
        } else null

        val keqIn = if (s.keqMode == KeqDirectionMode.KEQ_TO_DELTA_G) {
            ThermodynamicsEngine.parseNumber(s.inputKeqText)
        } else null

        val qVal = ThermodynamicsEngine.parseNumber(s.reactionQuotientText)

        if (s.keqMode == KeqDirectionMode.DELTA_G_TO_KEQ && dG0Kj == null) {
            _uiState.update { it.copy(keqResult = null, keqError = "Enter a valid numeric ΔG°.") }
            return
        }
        if (s.keqMode == KeqDirectionMode.KEQ_TO_DELTA_G && (keqIn == null || keqIn <= 0.0)) {
            _uiState.update { it.copy(keqResult = null, keqError = "Enter a positive numeric Keq (e.g., 1.8e-5).") }
            return
        }

        val result = ThermodynamicsEngine.calculateEquilibrium(
            mode = s.keqMode,
            deltaG0InputKj = dG0Kj,
            keqInput = keqIn,
            tempK = tempK,
            qInput = qVal,
            energyUnit = s.energyUnit
        )

        _uiState.update {
            it.copy(
                keqResult = result,
                keqError = if (result == null) "Could not calculate equilibrium." else null
            )
        }
    }

    private fun recalculateVanTHoff() {
        val s = _uiState.value
        val refTRaw = ThermodynamicsEngine.parseNumber(s.vanTHoffRefTempText)
        val refTempK = refTRaw?.let { s.tempUnit.toKelvin(it) }
        if (refTempK == null || refTempK <= 0.0) {
            _uiState.update {
                it.copy(
                    vanTHoffResult = null,
                    vanTHoffError = "Enter a valid reference temperature above 0 K."
                )
            }
            return
        }

        val parsedPoints = s.vanTHoffRows.mapNotNull { row ->
            val tRaw = ThermodynamicsEngine.parseNumber(row.tempText) ?: return@mapNotNull null
            val kRaw = ThermodynamicsEngine.parseNumber(row.keqText) ?: return@mapNotNull null
            val tK = s.tempUnit.toKelvin(tRaw)
            if (tK <= 0.0 || kRaw <= 0.0) return@mapNotNull null
            VanTHoffPointK(tempK = tK, keq = kRaw)
        }

        if (parsedPoints.size < 2) {
            _uiState.update {
                it.copy(
                    vanTHoffResult = null,
                    vanTHoffError = "Enter at least 2 valid (T > 0 K, Keq > 0) data points."
                )
            }
            return
        }

        val result = ThermodynamicsEngine.fitVanTHoff(
            points = parsedPoints,
            refTempK = refTempK,
            energyUnit = s.energyUnit,
            tempUnit = s.tempUnit
        )
        _uiState.update {
            it.copy(
                vanTHoffResult = result,
                vanTHoffError = if (result == null) "Provide at least 2 distinct temperatures to fit a line." else null
            )
        }
    }

    private fun recalculateTwoPoint() {
        val s = _uiState.value
        val t1K = ThermodynamicsEngine.parseNumber(s.twoPointT1Text)?.let { s.tempUnit.toKelvin(it) }
        val t2K = ThermodynamicsEngine.parseNumber(s.twoPointT2Text)?.let { s.tempUnit.toKelvin(it) }
        val k1 = ThermodynamicsEngine.parseNumber(s.twoPointK1Text)

        if (t1K == null || t1K <= 0.0 || t2K == null || t2K <= 0.0 || k1 == null || k1 <= 0.0) {
            _uiState.update {
                it.copy(
                    predictK2Result = null,
                    twoPointSolveResult = null,
                    twoPointError = "Enter valid temperatures (> 0 K) and positive K₁."
                )
            }
            return
        }

        when (s.twoPointSubMode) {
            VanTHoffTwoPointSubMode.PREDICT_K2 -> {
                val dHKj = ThermodynamicsEngine.parseNumber(s.twoPointDeltaHText)?.let { s.energyUnit.toKj(it) }
                if (dHKj == null) {
                    _uiState.update {
                        it.copy(
                            predictK2Result = null,
                            twoPointError = "Enter a valid numeric ΔH°."
                        )
                    }
                    return
                }
                val res = ThermodynamicsEngine.predictK2FromVanTHoff(
                    deltaHKj = dHKj,
                    t1K = t1K,
                    k1 = k1,
                    t2K = t2K,
                    energyUnit = s.energyUnit,
                    tempUnit = s.tempUnit
                )
                _uiState.update {
                    it.copy(
                        predictK2Result = res,
                        twoPointError = if (res == null) "Could not predict K₂ with these values." else null
                    )
                }
            }
            VanTHoffTwoPointSubMode.SOLVE_DELTA_H -> {
                val k2 = ThermodynamicsEngine.parseNumber(s.twoPointK2Text)
                if (k2 == null || k2 <= 0.0) {
                    _uiState.update {
                        it.copy(
                            twoPointSolveResult = null,
                            twoPointError = "Enter a positive numeric K₂ (e.g., 2.4e-3)."
                        )
                    }
                    return
                }
                val res = ThermodynamicsEngine.solveTwoPointVanTHoff(
                    t1K = t1K,
                    k1 = k1,
                    t2K = t2K,
                    k2 = k2,
                    energyUnit = s.energyUnit,
                    tempUnit = s.tempUnit
                )
                _uiState.update {
                    it.copy(
                        twoPointSolveResult = res,
                        twoPointError = if (res == null) "T₁ and T₂ must be distinct temperatures." else null
                    )
                }
            }
        }
    }

    private fun persist() {
        val s = _uiState.value
        storage?.save(
            PersistedThermoState(
                selectedTab = s.selectedTab,
                energyUnit = s.energyUnit,
                tempUnit = s.tempUnit,
                deltaHText = s.deltaHText,
                deltaSText = s.deltaSText,
                tempText = s.tempText,
                keqMode = s.keqMode,
                inputDeltaGForKeq = s.inputDeltaGForKeq,
                inputKeqText = s.inputKeqText,
                keqTempText = s.keqTempText,
                reactionQuotientText = s.reactionQuotientText,
                vanTHoffMode = s.vanTHoffMode,
                twoPointSubMode = s.twoPointSubMode,
                vanTHoffRefTempText = s.vanTHoffRefTempText,
                vanTHoffRows = s.vanTHoffRows.map {
                    PersistedVanTHoffRow(id = it.id, tempText = it.tempText, keqText = it.keqText)
                },
                twoPointDeltaHText = s.twoPointDeltaHText,
                twoPointT1Text = s.twoPointT1Text,
                twoPointK1Text = s.twoPointK1Text,
                twoPointT2Text = s.twoPointT2Text,
                twoPointK2Text = s.twoPointK2Text
            )
        )
    }

    private fun formatClean(value: Double, decimals: Int): String {
        val str = String.format(Locale.US, "%.${decimals}f", value)
        return if (str.contains('.')) str.trimEnd('0').trimEnd('.') else str
    }
}
