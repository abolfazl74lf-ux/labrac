package com.example.ui.calculators.molarmassgas

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.BlockType
import com.example.data.db.DatabaseProvider
import com.example.data.db.LabNote
import com.example.data.db.LabNoteRepository
import com.example.data.db.NoteBlock
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class GasMolarMassUiState(
    val mode: GasCalcMode = GasCalcMode.IDEAL_DUMAS,
    // Mode 1: Ideal / Dumas
    val inputStyle: DumasInputStyle = DumasInputStyle.MASS_VOLUME,
    val massInput: String = "",
    val massUnit: MassUnit = MassUnit.G,
    val volInput: String = "",
    val volUnit: GasVolUnit = GasVolUnit.L,
    val densityInput: String = "",
    val densityUnit: GasDensityUnit = GasDensityUnit.G_PER_L,
    val pressureInput: String = "1",
    val pressureUnit: PressureUnit = PressureUnit.ATM,
    val tempInput: String = "25",
    val tempUnit: GasTempUnit = GasTempUnit.CELSIUS,
    val collectedOverWater: Boolean = false,
    val realGasEnabled: Boolean = false,
    val zFactorInput: String = "1.000",
    // Mode 2: Graham's Law
    val grahamMeasureMode: GrahamMeasureMode = GrahamMeasureMode.TIME,
    val grahamRefGas: GrahamRefGas = GrahamRefGas.N2,
    val grahamCustomRefMass: String = "",
    val grahamRefValue: String = "",
    val grahamUnknownValue: String = "",
    val grahamTimeUnit: TimeUnit = TimeUnit.S,
    // Mode 3: Gas Mixture
    val mixtureComponents: List<GasMixtureComponent> = GasMixturePreset.DRY_AIR.components,
    val mixturePressureInput: String = "1",
    val mixturePressureUnit: PressureUnit = PressureUnit.ATM,
    val mixtureTempInput: String = "25",
    val mixtureTempUnit: GasTempUnit = GasTempUnit.CELSIUS
)

class MolarMassGasViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val noteRepository = LabNoteRepository(DatabaseProvider.getDatabase(application).labNoteDao())

    private val _uiState = MutableStateFlow(loadPersistedState())
    val uiState: StateFlow<GasMolarMassUiState> = _uiState.asStateFlow()

    val outcome: StateFlow<GasCalculationOutcome> = _uiState
        .map { state -> computeOutcome(state) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = computeOutcome(_uiState.value)
        )

    private fun computeOutcome(state: GasMolarMassUiState): GasCalculationOutcome = when (state.mode) {
        GasCalcMode.IDEAL_DUMAS -> GasMolarMassEngine.calculateIdealDumas(
            inputStyle = state.inputStyle,
            massStr = state.massInput,
            massUnit = state.massUnit,
            volStr = state.volInput,
            volUnit = state.volUnit,
            densityStr = state.densityInput,
            densityUnit = state.densityUnit,
            pressureStr = state.pressureInput,
            pressureUnit = state.pressureUnit,
            tempStr = state.tempInput,
            tempUnit = state.tempUnit,
            collectedOverWater = state.collectedOverWater,
            realGasEnabled = state.realGasEnabled,
            zFactorStr = state.zFactorInput
        )

        GasCalcMode.GRAHAMS_LAW -> GasMolarMassEngine.calculateGrahamsLaw(
            measureMode = state.grahamMeasureMode,
            refGas = state.grahamRefGas,
            customRefMassStr = state.grahamCustomRefMass,
            refValueStr = state.grahamRefValue,
            unknownValueStr = state.grahamUnknownValue,
            timeUnit = state.grahamTimeUnit
        )

        GasCalcMode.GAS_MIXTURE -> GasMolarMassEngine.calculateGasMixture(
            components = state.mixtureComponents,
            pressureStr = state.mixturePressureInput,
            pressureUnit = state.mixturePressureUnit,
            tempStr = state.mixtureTempInput,
            tempUnit = state.mixtureTempUnit
        )
    }

    fun updateState(transform: (GasMolarMassUiState) -> GasMolarMassUiState) {
        _uiState.update(transform)
        persistState(_uiState.value)
    }

    fun applyConditionPreset(preset: GasConditionPreset) {
        updateState { state ->
            val convertedTemp = when (state.tempUnit) {
                GasTempUnit.CELSIUS -> fmtTrim(preset.tempC)
                GasTempUnit.KELVIN -> fmtTrim(preset.tempC + 273.15)
                GasTempUnit.FAHRENHEIT -> fmtTrim(preset.tempC * 9.0 / 5.0 + 32.0)
            }
            if (state.mode == GasCalcMode.GAS_MIXTURE) {
                state.copy(
                    mixtureTempInput = convertedTemp,
                    mixturePressureInput = fmtTrim(preset.pressureValue),
                    mixturePressureUnit = preset.pressureUnit
                )
            } else {
                state.copy(
                    tempInput = convertedTemp,
                    pressureInput = fmtTrim(preset.pressureValue),
                    pressureUnit = preset.pressureUnit
                )
            }
        }
    }

    fun applyMixturePreset(preset: GasMixturePreset) {
        updateState { it.copy(mixtureComponents = preset.components) }
    }

    fun addMixtureComponent() {
        updateState { state ->
            val newItem = GasMixtureComponent(
                id = UUID.randomUUID().toString(),
                name = "Gas ${state.mixtureComponents.size + 1}",
                molarMassInput = "",
                fractionInput = ""
            )
            state.copy(mixtureComponents = state.mixtureComponents + newItem)
        }
    }

    fun updateMixtureComponent(id: String, name: String? = null, molarMass: String? = null, fraction: String? = null) {
        updateState { state ->
            state.copy(
                mixtureComponents = state.mixtureComponents.map { item ->
                    if (item.id == id) {
                        item.copy(
                            name = name ?: item.name,
                            molarMassInput = molarMass ?: item.molarMassInput,
                            fractionInput = fraction ?: item.fractionInput
                        )
                    } else {
                        item
                    }
                }
            )
        }
    }

    fun removeMixtureComponent(id: String) {
        updateState { state ->
            if (state.mixtureComponents.size <= 1) state
            else state.copy(mixtureComponents = state.mixtureComponents.filterNot { it.id == id })
        }
    }

    fun saveResultToLabNotebook(result: GasCalculationResult, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val saved = try {
                withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis()
                    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(now))
                    val report = GasMolarMassEngine.buildFormattedReport(
                        result = result,
                        includeTimestampHeader = true,
                        timestampText = dateStr
                    )
                    val note = LabNote(
                        title = "Molar Mass of Gas — ${result.mode.label}",
                        blocks = listOf(
                            NoteBlock(
                                type = BlockType.TEXT,
                                textContent = report
                            )
                        ),
                        timestamp = now
                    )
                    noteRepository.insertNote(note)
                }
                true
            } catch (_: Exception) {
                false
            }
            onDone(saved)
        }
    }

    private fun persistState(state: GasMolarMassUiState) {
        try {
            prefs.edit().putString(KEY_STATE_JSON, gson.toJson(state)).apply()
        } catch (_: Exception) {
            // Non-fatal preference write failure
        }
    }

    private fun loadPersistedState(): GasMolarMassUiState {
        return try {
            val json = prefs.getString(KEY_STATE_JSON, null) ?: return GasMolarMassUiState()
            val parsed = gson.fromJson(json, GasMolarMassUiState::class.java) ?: return GasMolarMassUiState()
            // Guard against null fields after future enum/model additions
            parsed.copy(
                mixtureComponents = parsed.mixtureComponents.ifEmpty { GasMixturePreset.DRY_AIR.components }
            )
        } catch (_: Exception) {
            GasMolarMassUiState()
        }
    }

    companion object {
        private const val PREFS_NAME = "gas_molar_mass_prefs"
        private const val KEY_STATE_JSON = "saved_state_v1"
    }
}
