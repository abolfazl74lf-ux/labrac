package com.example.ui.calculators.physical.eyring

import android.content.Context
import androidx.lifecycle.ViewModel
import com.example.ui.calculators.physical.arrhenius.ArrheniusInputMode
import com.example.ui.calculators.physical.arrhenius.ArrheniusTempUnit
import com.example.ui.calculators.physical.arrhenius.RateConstantUnit
import com.example.ui.calculators.physical.thermal.ArrheniusToEyringPayload
import com.example.ui.calculators.physical.thermal.ArrheniusToEyringPoint
import com.example.ui.calculators.physical.thermal.ThermalKineticsBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.round

data class EyringUiState(
    val tempUnit: ArrheniusTempUnit = ArrheniusTempUnit.CELSIUS,
    val inputMode: ArrheniusInputMode = ArrheniusInputMode.RATE_CONSTANT,
    val rateUnit: RateConstantUnit = RateConstantUnit.PER_SECOND,
    val kappaText: String = "1.0",
    val tRefText: String = "25.0",
    val rows: List<EyringDataRow> = EyringMathEngine.defaultSampleRows(),
    val importedBannerText: String? = null,
    val regression: EyringRegressionResult? = null,
    val errorMessage: String? = null
)

class EyringViewModel : ViewModel() {

    private var storage: EyringStorage? = null

    private val _uiState = MutableStateFlow(EyringUiState())
    val uiState: StateFlow<EyringUiState> = _uiState.asStateFlow()

    init {
        recalculate()
    }

    fun initialize(context: Context) {
        if (storage == null) {
            val loadedStorage = EyringStorage.fromContext(context)
            storage = loadedStorage
            val saved = loadedStorage.load()
            if (saved != null) {
                _uiState.update {
                    it.copy(
                        tempUnit = saved.tempUnit,
                        inputMode = saved.inputMode,
                        rateUnit = saved.rateUnit,
                        kappaText = saved.kappaText,
                        tRefText = saved.tRefText,
                        rows = saved.rows
                    )
                }
            }
        }
        applyIncomingArrheniusPayloadIfPresent()
        recalculate()
    }

    fun applyIncomingArrheniusPayloadIfPresent(): Boolean {
        val incoming = ThermalKineticsBridge.consumeEyringPayload() ?: return false
        val importedRows = incoming.points.mapIndexed { idx, pt ->
            val displayT = incoming.originalTempUnit.fromKelvin(pt.tempKelvin)
            EyringDataRow(
                id = "imp_$idx",
                tempText = formatTemp(displayT),
                valueText = formatValue(pt.value)
            )
        }
        val tRefDisplay = if (incoming.originalTempUnit == ArrheniusTempUnit.KELVIN) "298.15" else "25.0"
        _uiState.update {
            it.copy(
                tempUnit = incoming.originalTempUnit,
                inputMode = incoming.inputMode,
                rateUnit = incoming.rateUnit,
                tRefText = tRefDisplay,
                rows = importedRows,
                importedBannerText = "Imported ${importedRows.size} points from Arrhenius"
            )
        }
        persist()
        recalculate()
        return true
    }

    fun dismissImportBanner() {
        _uiState.update { it.copy(importedBannerText = null) }
    }

    fun setTempUnit(unit: ArrheniusTempUnit) {
        val current = _uiState.value
        if (current.tempUnit == unit) return
        val convertedRows = current.rows.map { row ->
            val tVal = EyringMathEngine.parseDouble(row.tempText)
            if (tVal != null) {
                row.copy(tempText = formatTemp(unit.fromKelvin(current.tempUnit.toKelvin(tVal))))
            } else row
        }
        val convertedTRef = EyringMathEngine.parseDouble(current.tRefText)?.let {
            formatTemp(unit.fromKelvin(current.tempUnit.toKelvin(it)))
        } ?: current.tRefText
        _uiState.update {
            it.copy(tempUnit = unit, rows = convertedRows, tRefText = convertedTRef)
        }
        persist()
        recalculate()
    }

    fun setInputMode(mode: ArrheniusInputMode) {
        _uiState.update { it.copy(inputMode = mode) }
        persist()
        recalculate()
    }

    fun setRateUnit(unit: RateConstantUnit) {
        _uiState.update { it.copy(rateUnit = unit) }
        persist()
        recalculate()
    }

    fun onKappaChanged(text: String) {
        _uiState.update { it.copy(kappaText = text) }
        persist()
        recalculate()
    }

    fun onTRefChanged(text: String) {
        _uiState.update { it.copy(tRefText = text) }
        persist()
        recalculate()
    }

    fun updateRowTemp(id: String, text: String) {
        _uiState.update { s ->
            s.copy(rows = s.rows.map { if (it.id == id) it.copy(tempText = text) else it })
        }
        persist()
        recalculate()
    }

    fun updateRowValue(id: String, text: String) {
        _uiState.update { s ->
            s.copy(rows = s.rows.map { if (it.id == id) it.copy(valueText = text) else it })
        }
        persist()
        recalculate()
    }

    fun addRow() {
        _uiState.update { s ->
            s.copy(rows = s.rows + EyringDataRow("ey_${UUID.randomUUID()}", "", ""))
        }
        persist()
        recalculate()
    }

    fun removeRow(id: String) {
        _uiState.update { s ->
            if (s.rows.size <= 2) return@update s
            s.copy(rows = s.rows.filterNot { it.id == id })
        }
        persist()
        recalculate()
    }

    fun loadSample() {
        val sample = EyringMathEngine.defaultSampleRows().let { base ->
            if (_uiState.value.tempUnit == ArrheniusTempUnit.KELVIN) {
                base.map { row ->
                    val c = row.tempText.toDoubleOrNull() ?: return@map row
                    row.copy(tempText = formatTemp(c + 273.15))
                }
            } else base
        }
        _uiState.update {
            it.copy(
                inputMode = ArrheniusInputMode.RATE_CONSTANT,
                rows = sample,
                importedBannerText = null
            )
        }
        persist()
        recalculate()
    }

    fun clearRows() {
        _uiState.update {
            it.copy(
                rows = listOf(
                    EyringDataRow("r1", "", ""),
                    EyringDataRow("r2", "", ""),
                    EyringDataRow("r3", "", ""),
                    EyringDataRow("r4", "", "")
                ),
                importedBannerText = null
            )
        }
        persist()
        recalculate()
    }

    fun buildArrheniusPayload(): ArrheniusToEyringPayload? {
        val s = _uiState.value
        val pts = s.rows.mapNotNull { row ->
            val tVal = EyringMathEngine.parseDouble(row.tempText) ?: return@mapNotNull null
            val vVal = EyringMathEngine.parseDouble(row.valueText) ?: return@mapNotNull null
            val tK = s.tempUnit.toKelvin(tVal)
            if (tK <= 0.0 || vVal <= 0.0) return@mapNotNull null
            ArrheniusToEyringPoint(tempKelvin = tK, value = vVal)
        }
        if (pts.size < 2) return null
        return ArrheniusToEyringPayload(
            points = pts,
            originalTempUnit = s.tempUnit,
            inputMode = s.inputMode,
            rateUnit = s.rateUnit,
            sourceLabel = "Eyring–Polanyi Analyzer"
        )
    }

    private fun recalculate() {
        val s = _uiState.value
        val kappa = EyringMathEngine.parseDouble(s.kappaText) ?: 1.0
        val tRefInput = EyringMathEngine.parseDouble(s.tRefText)
        val tRefK = tRefInput?.let { s.tempUnit.toKelvin(it) } ?: 298.15
        val result = EyringMathEngine.computeEyringRegression(
            rows = s.rows,
            tempUnit = s.tempUnit,
            inputMode = s.inputMode,
            rateUnit = s.rateUnit,
            kappa = kappa,
            tRefKelvin = tRefK
        )
        _uiState.update { current ->
            result.fold(
                onSuccess = { current.copy(regression = it, errorMessage = null) },
                onFailure = { current.copy(regression = null, errorMessage = it.message) }
            )
        }
    }

    private fun persist() {
        val s = _uiState.value
        storage?.save(
            PersistedEyringDataset(
                tempUnit = s.tempUnit,
                inputMode = s.inputMode,
                rateUnit = s.rateUnit,
                kappaText = s.kappaText,
                tRefText = s.tRefText,
                rows = s.rows
            )
        )
    }

    private fun formatTemp(v: Double): String =
        if (abs(v - round(v)) < 0.01) round(v).toInt().toString() else String.format(Locale.US, "%.2f", v)

    private fun formatValue(v: Double): String =
        if (abs(v) in 0.001..9999.9) String.format(Locale.US, "%.4g", v) else String.format(Locale.US, "%.3e", v)
}
