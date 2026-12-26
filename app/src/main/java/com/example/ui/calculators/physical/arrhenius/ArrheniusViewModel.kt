package com.example.ui.calculators.physical.arrhenius

import android.content.Context
import androidx.lifecycle.ViewModel
import com.example.ui.calculators.physical.thermal.ArrheniusToEyringPayload
import com.example.ui.calculators.physical.thermal.ArrheniusToEyringPoint
import com.example.ui.calculators.physical.thermal.ThermalKineticsBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import kotlin.math.exp

data class ArrheniusUiState(
    val selectedTab: Int = 0, // 0 = Multi-Point Plot, 1 = 2-Point & Predict, 2 = Lab Methods

    // Tab 1: Multi-Point Plot
    val inputMode: ArrheniusInputMode = ArrheniusInputMode.RATE_CONSTANT,
    val tempUnit: ArrheniusTempUnit = ArrheniusTempUnit.CELSIUS,
    val rateUnit: RateConstantUnit = RateConstantUnit.PER_SECOND,
    val dataPoints: List<ArrheniusDataPoint> = ArrheniusMathEngine.defaultSampleDataset(),
    val regressionResult: ArrheniusRegressionResult? = null,
    val regressionError: String? = null,

    // Tab 2: 2-Point & Predict
    val twoPointMode: ArrheniusTwoPointMode = ArrheniusTwoPointMode.CALCULATE_EA,
    val t1Text: String = "25.0",
    val k1Text: String = "1.2e-4",
    val t2Text: String = "45.0",
    val k2Text: String = "4.8e-4",
    val eaInputText: String = "75.0",
    val twoPointEaResult: TwoPointEaResult? = null,
    val predictK2Result: PredictK2Result? = null,
    val twoPointError: String? = null
)

class ArrheniusViewModel : ViewModel() {

    private var storage: ArrheniusStorage? = null

    private val _uiState = MutableStateFlow(ArrheniusUiState())
    val uiState: StateFlow<ArrheniusUiState> = _uiState.asStateFlow()

    init {
        recalculateAll()
    }

    fun initialize(context: Context) {
        if (storage != null) return
        val loadedStorage = ArrheniusStorage.fromContext(context)
        storage = loadedStorage
        val saved = loadedStorage.load()
        if (saved != null) {
            _uiState.update { state ->
                state.copy(
                    inputMode = saved.inputMode,
                    tempUnit = saved.tempUnit,
                    rateUnit = saved.rateUnit,
                    dataPoints = saved.points
                )
            }
            recalculateRegression()
        }
    }

    fun setSelectedTab(tabIndex: Int) {
        _uiState.update { it.copy(selectedTab = tabIndex) }
    }

    // --- Tab 1: Multi-Point Controls ---
    fun setInputMode(mode: ArrheniusInputMode) {
        _uiState.update { it.copy(inputMode = mode) }
        persistDataset()
        recalculateRegression()
    }

    fun setTempUnit(unit: ArrheniusTempUnit) {
        val current = _uiState.value
        if (current.tempUnit == unit) return
        val convertedPoints = current.dataPoints.map { pt ->
            val rawT = ArrheniusMathEngine.parseDouble(pt.tempText)
            if (rawT != null) {
                val kelvin = current.tempUnit.toKelvin(rawT)
                val target = unit.fromKelvin(kelvin)
                pt.copy(tempText = formatTemp(target))
            } else pt
        }
        val t1Converted = ArrheniusMathEngine.parseDouble(current.t1Text)?.let {
            formatTemp(unit.fromKelvin(current.tempUnit.toKelvin(it)))
        } ?: current.t1Text
        val t2Converted = ArrheniusMathEngine.parseDouble(current.t2Text)?.let {
            formatTemp(unit.fromKelvin(current.tempUnit.toKelvin(it)))
        } ?: current.t2Text

        _uiState.update {
            it.copy(
                tempUnit = unit,
                dataPoints = convertedPoints,
                t1Text = t1Converted,
                t2Text = t2Converted
            )
        }
        persistDataset()
        recalculateAll()
    }

    fun setRateUnit(unit: RateConstantUnit) {
        _uiState.update { it.copy(rateUnit = unit) }
        persistDataset()
        recalculateAll()
    }

    fun updatePointTemp(id: String, newTemp: String) {
        _uiState.update { state ->
            state.copy(
                dataPoints = state.dataPoints.map { if (it.id == id) it.copy(tempText = newTemp) else it }
            )
        }
        persistDataset()
        recalculateRegression()
    }

    fun updatePointValue(id: String, newValue: String) {
        _uiState.update { state ->
            state.copy(
                dataPoints = state.dataPoints.map { if (it.id == id) it.copy(valueText = newValue) else it }
            )
        }
        persistDataset()
        recalculateRegression()
    }

    fun addDataPoint() {
        _uiState.update { state ->
            val newPoint = ArrheniusDataPoint(
                id = "pt_${UUID.randomUUID()}",
                tempText = "",
                valueText = ""
            )
            state.copy(dataPoints = state.dataPoints + newPoint)
        }
        persistDataset()
        recalculateRegression()
    }

    fun removeDataPoint(id: String) {
        _uiState.update { state ->
            if (state.dataPoints.size <= 2) return@update state
            state.copy(dataPoints = state.dataPoints.filterNot { it.id == id })
        }
        persistDataset()
        recalculateRegression()
    }

    fun loadSampleDataset() {
        val sample = when (_uiState.value.inputMode) {
            ArrheniusInputMode.RATE_CONSTANT -> ArrheniusMathEngine.defaultSampleDataset()
            ArrheniusInputMode.INVERSE_TIME -> listOf(
                // Fixed-conversion / clock reaction times (s) from 20–60 °C (Ea ≈ 52 kJ/mol)
                ArrheniusDataPoint("p1", "20", "124.0"),
                ArrheniusDataPoint("p2", "30", "61.5"),
                ArrheniusDataPoint("p3", "40", "32.0"),
                ArrheniusDataPoint("p4", "50", "17.4"),
                ArrheniusDataPoint("p5", "60", "9.8")
            )
            ArrheniusInputMode.INITIAL_RATE -> listOf(
                // Initial UV-Vis absorbance slopes ΔA/Δt (min⁻¹) from 25–55 °C (Ea ≈ 45 kJ/mol)
                ArrheniusDataPoint("p1", "25", "0.0182"),
                ArrheniusDataPoint("p2", "32", "0.0279"),
                ArrheniusDataPoint("p3", "40", "0.0445"),
                ArrheniusDataPoint("p4", "48", "0.0680"),
                ArrheniusDataPoint("p5", "55", "0.0985")
            )
        }
        val convertedSample = if (_uiState.value.tempUnit == ArrheniusTempUnit.KELVIN) {
            sample.map { pt ->
                val c = pt.tempText.toDoubleOrNull() ?: return@map pt
                pt.copy(tempText = formatTemp(c + 273.15))
            }
        } else sample

        _uiState.update { it.copy(dataPoints = convertedSample) }
        persistDataset()
        recalculateRegression()
    }

    fun loadModeAndSample(mode: ArrheniusInputMode) {
        _uiState.update { it.copy(inputMode = mode, selectedTab = 0) }
        loadSampleDataset()
    }

    fun buildEyringPayloadFromMultiPoint(): ArrheniusToEyringPayload? {
        val state = _uiState.value
        val validPoints = state.dataPoints.mapNotNull { row ->
            val tVal = ArrheniusMathEngine.parseDouble(row.tempText) ?: return@mapNotNull null
            val raw = ArrheniusMathEngine.parseDouble(row.valueText) ?: return@mapNotNull null
            val tK = state.tempUnit.toKelvin(tVal)
            if (!tK.isFinite() || tK <= 0.0 || !raw.isFinite() || raw <= 0.0) return@mapNotNull null
            ArrheniusToEyringPoint(tempKelvin = tK, value = raw)
        }
        if (validPoints.size < 2) return null
        return ArrheniusToEyringPayload(
            points = validPoints,
            originalTempUnit = state.tempUnit,
            inputMode = state.inputMode,
            rateUnit = state.rateUnit,
            sourceLabel = "Arrhenius Multi-Point"
        )
    }

    fun buildEyringPayloadFromTwoPoint(): ArrheniusToEyringPayload? {
        val state = _uiState.value
        val t1 = ArrheniusMathEngine.parseDouble(state.t1Text) ?: return null
        val t2 = ArrheniusMathEngine.parseDouble(state.t2Text) ?: return null
        val k1 = ArrheniusMathEngine.parseDouble(state.k1Text) ?: return null
        val t1K = state.tempUnit.toKelvin(t1)
        val t2K = state.tempUnit.toKelvin(t2)
        if (t1K <= 0.0 || t2K <= 0.0 || k1 <= 0.0) return null

        val k2 = if (state.twoPointMode == ArrheniusTwoPointMode.CALCULATE_EA) {
            ArrheniusMathEngine.parseDouble(state.k2Text)?.takeIf { it > 0.0 } ?: return null
        } else {
            state.predictK2Result?.predictedK2?.takeIf { it > 0.0 } ?: return null
        }

        return ArrheniusToEyringPayload(
            points = listOf(
                ArrheniusToEyringPoint(tempKelvin = t1K, value = k1),
                ArrheniusToEyringPoint(tempKelvin = t2K, value = k2)
            ),
            originalTempUnit = state.tempUnit,
            inputMode = ArrheniusInputMode.RATE_CONSTANT,
            rateUnit = state.rateUnit,
            sourceLabel = "Arrhenius 2-Point"
        )
    }

    fun applyKissingerPayloadIfPresent(): Boolean {
        val incoming = ThermalKineticsBridge.consumeKissingerPayload() ?: return false
        val current = _uiState.value
        val displayT1 = current.tempUnit.fromKelvin(incoming.refPeakTempK)
        val kAtT1 = incoming.preExpFactorA?.let { a ->
            val exponent = -(incoming.eaKjPerMol * 1000.0) / (ArrheniusMathEngine.GAS_CONSTANT_R * incoming.refPeakTempK)
            if (exponent in -700.0..700.0) a * exp(exponent) else null
        }
        _uiState.update { state ->
            state.copy(
                selectedTab = 1,
                twoPointMode = ArrheniusTwoPointMode.PREDICT_K2,
                eaInputText = String.format(java.util.Locale.US, "%.2f", incoming.eaKjPerMol),
                t1Text = formatTemp(displayT1),
                k1Text = kAtT1?.let { ArrheniusMathEngine.formatScientific(it) } ?: state.k1Text
            )
        }
        recalculateTwoPoint()
        return true
    }

    fun applyIncomingEyringPayloadIfPresent(): Boolean {
        val incoming = ThermalKineticsBridge.consumeEyringToArrheniusPayload() ?: return false
        val importedRows = incoming.points.mapIndexed { idx, pt ->
            val displayT = incoming.originalTempUnit.fromKelvin(pt.tempKelvin)
            ArrheniusDataPoint(
                id = "ey_ret_$idx",
                tempText = formatTemp(displayT),
                valueText = ArrheniusMathEngine.formatScientific(pt.value)
            )
        }
        _uiState.update { state ->
            state.copy(
                selectedTab = 0,
                tempUnit = incoming.originalTempUnit,
                inputMode = incoming.inputMode,
                rateUnit = incoming.rateUnit,
                dataPoints = importedRows
            )
        }
        persistDataset()
        recalculateAll()
        return true
    }

    fun applyIncomingKineticRatePointIfPresent(): String? {
        val incoming = ThermalKineticsBridge.consumeKineticRateToArrhenius() ?: return null
        val current = _uiState.value
        val displayT = current.tempUnit.fromKelvin(incoming.tempKelvin)
        val newPoint = ArrheniusDataPoint(
            id = "kin_${UUID.randomUUID().toString().take(8)}",
            tempText = formatTemp(displayT),
            valueText = ArrheniusMathEngine.formatScientific(incoming.rateConstant)
        )
        // Avoid leaving trailing completely blank starter rows mixed in awkwardly
        val existingNonEmpty = current.dataPoints.filter {
            it.tempText.isNotBlank() || it.valueText.isNotBlank()
        }
        val merged = (existingNonEmpty + newPoint).sortedBy { pt ->
            ArrheniusMathEngine.parseDouble(pt.tempText) ?: Double.POSITIVE_INFINITY
        }
        _uiState.update { state ->
            state.copy(
                selectedTab = 0,
                inputMode = ArrheniusInputMode.RATE_CONSTANT,
                rateUnit = incoming.rateUnit ?: state.rateUnit,
                dataPoints = merged
            )
        }
        persistDataset()
        recalculateAll()
        return "Appended k (${incoming.modelName}) at ${formatTemp(displayT)} ${current.tempUnit.label} from ${incoming.sourceExperimentName}"
    }

    fun resetMultiPoint() {
        val blankRows = listOf(
            ArrheniusDataPoint("r1", "", ""),
            ArrheniusDataPoint("r2", "", ""),
            ArrheniusDataPoint("r3", "", ""),
            ArrheniusDataPoint("r4", "", "")
        )
        _uiState.update { it.copy(dataPoints = blankRows) }
        persistDataset()
        recalculateRegression()
    }

    // --- Tab 2: 2-Point & Predict ---
    fun setTwoPointMode(mode: ArrheniusTwoPointMode) {
        _uiState.update { it.copy(twoPointMode = mode) }
        recalculateTwoPoint()
    }

    fun onT1Changed(text: String) {
        _uiState.update { it.copy(t1Text = text) }
        recalculateTwoPoint()
    }

    fun onK1Changed(text: String) {
        _uiState.update { it.copy(k1Text = text) }
        recalculateTwoPoint()
    }

    fun onT2Changed(text: String) {
        _uiState.update { it.copy(t2Text = text) }
        recalculateTwoPoint()
    }

    fun onK2Changed(text: String) {
        _uiState.update { it.copy(k2Text = text) }
        recalculateTwoPoint()
    }

    fun onEaInputChanged(text: String) {
        _uiState.update { it.copy(eaInputText = text) }
        recalculateTwoPoint()
    }

    fun loadPreset(eaKj: Double, t1Celsius: Double, k1: Double, t2Celsius: Double, rateUnit: RateConstantUnit) {
        val unit = _uiState.value.tempUnit
        val t1K = t1Celsius + 273.15
        val t2K = t2Celsius + 273.15
        val k2 = k1 * exp(-(eaKj * 1000.0 / ArrheniusMathEngine.GAS_CONSTANT_R) * (1.0 / t2K - 1.0 / t1K))

        _uiState.update {
            it.copy(
                t1Text = formatTemp(unit.fromKelvin(t1K)),
                t2Text = formatTemp(unit.fromKelvin(t2K)),
                k1Text = ArrheniusMathEngine.formatScientific(k1),
                k2Text = ArrheniusMathEngine.formatScientific(k2),
                eaInputText = String.format(java.util.Locale.US, "%.1f", eaKj),
                rateUnit = rateUnit
            )
        }
        recalculateTwoPoint()
    }

    private fun recalculateAll() {
        recalculateRegression()
        recalculateTwoPoint()
    }

    private fun recalculateRegression() {
        val state = _uiState.value
        val result = ArrheniusMathEngine.computeMultiPointRegression(
            rows = state.dataPoints,
            tempUnit = state.tempUnit,
            inputMode = state.inputMode
        )
        _uiState.update { current ->
            result.fold(
                onSuccess = { current.copy(regressionResult = it, regressionError = null) },
                onFailure = { current.copy(regressionResult = null, regressionError = it.message) }
            )
        }
    }

    private fun recalculateTwoPoint() {
        val state = _uiState.value
        if (state.twoPointMode == ArrheniusTwoPointMode.CALCULATE_EA) {
            val res = ArrheniusMathEngine.computeTwoPointEa(
                t1Raw = state.t1Text,
                k1Raw = state.k1Text,
                t2Raw = state.t2Text,
                k2Raw = state.k2Text,
                tempUnit = state.tempUnit,
                rateUnit = state.rateUnit
            )
            _uiState.update { current ->
                res.fold(
                    onSuccess = { current.copy(twoPointEaResult = it, predictK2Result = null, twoPointError = null) },
                    onFailure = { current.copy(twoPointEaResult = null, predictK2Result = null, twoPointError = it.message) }
                )
            }
        } else {
            val res = ArrheniusMathEngine.predictK2(
                t1Raw = state.t1Text,
                k1Raw = state.k1Text,
                t2Raw = state.t2Text,
                eaKjRaw = state.eaInputText,
                tempUnit = state.tempUnit,
                rateUnit = state.rateUnit
            )
            _uiState.update { current ->
                res.fold(
                    onSuccess = { current.copy(twoPointEaResult = null, predictK2Result = it, twoPointError = null) },
                    onFailure = { current.copy(twoPointEaResult = null, predictK2Result = null, twoPointError = it.message) }
                )
            }
        }
    }

    private fun persistDataset() {
        val s = _uiState.value
        storage?.save(
            PersistedArrheniusDataset(
                inputMode = s.inputMode,
                tempUnit = s.tempUnit,
                rateUnit = s.rateUnit,
                points = s.dataPoints
            )
        )
    }

    private fun formatTemp(v: Double): String {
        return if (kotlin.math.abs(v - kotlin.math.round(v)) < 0.01) {
            kotlin.math.round(v).toInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", v)
        }
    }
}
