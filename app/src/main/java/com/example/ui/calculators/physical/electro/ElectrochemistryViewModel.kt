package com.example.ui.calculators.physical.electro

import android.content.Context
import androidx.lifecycle.ViewModel
import com.example.ui.calculators.voltammetry.CvRefElectrode
import com.example.ui.calculators.voltammetry.ElectrochemDigitizerBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import kotlin.math.pow

data class ElectrochemistryUiState(
    val selectedTab: Int = 0, // 0 = Nernst Eq, 1 = Cell Builder, 2 = Faraday & Plating, 3 = Ref Electrodes

    // 1. Nernst Inputs & Outputs
    val tempUnit: ElectroTempUnit = ElectroTempUnit.KELVIN,
    val qInputMode: QInputMode = QInputMode.DIRECT_Q,
    val standardE0Text: String = "1.104", // Daniell Cell (Cu/Zn)
    val electronsTransferredText: String = "2",
    val reactionQuotientQText: String = "0.01",
    val prodConcText: String = "0.01",
    val prodCoeffText: String = "1",
    val reactConcText: String = "1.0",
    val reactCoeffText: String = "1",
    val nernstTempText: String = "298.15",
    val nernstResult: NernstResult? = null,
    val nernstError: String? = null,

    // 2. Cell Builder
    val cathodeIndex: Int = DEFAULT_CATHODE_INDEX,
    val anodeIndex: Int = DEFAULT_ANODE_INDEX,
    val builtCellResult: BuiltCellResult? = null,

    // 3. Faraday & Plating
    val faradaySolveMode: FaradaySolveMode = FaradaySolveMode.MASS_THICKNESS,
    val selectedSpeciesIndex: Int = 0,
    val metalMolarMassText: String = "63.546",
    val metalElectronsText: String = "2",
    val metalDensityText: String = "8.96",
    val faradayEfficiencyText: String = "100",
    val electrodeAreaText: String = "1.0",
    val currentUnit: CurrentUnit = CurrentUnit.AMPS,
    val timeUnit: TimeUnit = TimeUnit.MINUTES,
    val massUnit: MassUnit = MassUnit.GRAMS,
    val currentText: String = "1.0",
    val timeText: String = "30.0",
    val targetMassText: String = "0.59",
    val faradayResult: FaradayResult? = null,
    val faradayError: String? = null,

    // 4. Reference Electrode Potential Converter
    val refPotentialText: String = "0.200",
    val refPotentialUnit: PotentialUnit = PotentialUnit.VOLTS,
    val fromRefIndex: Int = DEFAULT_FROM_REF_INDEX,
    val toRefIndex: Int = DEFAULT_TO_REF_INDEX,
    val refPhText: String = "7.0",
    val refTempUnit: ElectroTempUnit = ElectroTempUnit.CELSIUS,
    val refTempText: String = "25",
    val customRefOffsetText: String = "0.000",
    val refConversionResult: RefConversionResult? = null,
    val refError: String? = null
)

class ElectrochemistryViewModel : ViewModel() {

    private var storage: ElectrochemistryStorage? = null
    private var isInitialized = false

    private val _uiState = MutableStateFlow(ElectrochemistryUiState())
    val uiState: StateFlow<ElectrochemistryUiState> = _uiState.asStateFlow()

    init {
        recalculateAll()
    }

    fun initialize(context: Context) {
        if (isInitialized) return
        val localStorage = ElectrochemistryStorage.fromContext(context)
        storage = localStorage
        val saved = localStorage.load()
        if (saved != null) {
            val safeCathode = saved.cathodeIndex.coerceIn(0, STANDARD_HALF_CELLS.lastIndex)
            val safeAnode = saved.anodeIndex.coerceIn(0, STANDARD_HALF_CELLS.lastIndex)
            val safeSpecies = saved.selectedSpeciesIndex.coerceIn(0, FARADAY_SPECIES_PRESETS.lastIndex)
            val safeSolve = FaradaySolveMode.entries.getOrElse(saved.faradaySolveMode) { FaradaySolveMode.MASS_THICKNESS }
            val safeFromRef = saved.fromRefIndex.coerceIn(0, REFERENCE_ELECTRODES.lastIndex)
            val safeToRef = saved.toRefIndex.coerceIn(0, REFERENCE_ELECTRODES.lastIndex)
            _uiState.value = ElectrochemistryUiState(
                selectedTab = saved.selectedTab.coerceIn(0, 3),
                tempUnit = saved.tempUnit,
                qInputMode = saved.qInputMode,
                standardE0Text = saved.standardE0Text,
                electronsTransferredText = saved.electronsTransferredText,
                reactionQuotientQText = saved.reactionQuotientQText,
                prodConcText = saved.prodConcText,
                prodCoeffText = saved.prodCoeffText,
                reactConcText = saved.reactConcText,
                reactCoeffText = saved.reactCoeffText,
                nernstTempText = saved.nernstTempText,
                cathodeIndex = safeCathode,
                anodeIndex = safeAnode,
                faradaySolveMode = safeSolve,
                selectedSpeciesIndex = safeSpecies,
                metalMolarMassText = saved.metalMolarMassText.ifBlank { "63.546" },
                metalElectronsText = saved.metalElectronsText.ifBlank { "2" },
                metalDensityText = saved.metalDensityText.ifBlank { "8.96" },
                faradayEfficiencyText = saved.faradayEfficiencyText.ifBlank { "100" },
                electrodeAreaText = saved.electrodeAreaText,
                currentUnit = saved.currentUnit ?: CurrentUnit.AMPS,
                timeUnit = saved.timeUnit ?: TimeUnit.MINUTES,
                massUnit = saved.massUnit ?: MassUnit.GRAMS,
                currentText = saved.currentText.ifBlank { "1.0" },
                timeText = saved.timeText.ifBlank { "30.0" },
                targetMassText = saved.targetMassText.ifBlank { "0.59" },
                refPotentialText = saved.refPotentialText.ifBlank { "0.200" },
                refPotentialUnit = saved.refPotentialUnit ?: PotentialUnit.VOLTS,
                fromRefIndex = safeFromRef,
                toRefIndex = safeToRef,
                refPhText = saved.refPhText.ifBlank { "7.0" },
                refTempUnit = saved.refTempUnit ?: ElectroTempUnit.CELSIUS,
                refTempText = saved.refTempText.ifBlank { "25" },
                customRefOffsetText = saved.customRefOffsetText.ifBlank { "0.000" }
            )
            recalculateAll()
        }
        isInitialized = true
    }

    fun setSelectedTab(tab: Int) {
        _uiState.update { it.copy(selectedTab = tab.coerceIn(0, 3)) }
        persist()
    }

    // --- TAB 1: NERNST EQ ---

    fun setTempUnit(targetUnit: ElectroTempUnit) {
        val current = _uiState.value
        if (current.tempUnit == targetUnit) return
        val converted = ElectrochemistryEngine.parseDouble(current.nernstTempText)?.let { v ->
            val k = current.tempUnit.toKelvin(v)
            formatClean(targetUnit.fromKelvin(k), 2)
        } ?: current.nernstTempText

        _uiState.update {
            it.copy(
                tempUnit = targetUnit,
                nernstTempText = converted
            )
        }
        recalculateNernst()
        persist()
    }

    fun setQInputMode(mode: QInputMode) {
        _uiState.update { it.copy(qInputMode = mode) }
        recalculateNernst()
        persist()
    }

    fun onStandardE0Changed(text: String) {
        _uiState.update { it.copy(standardE0Text = text) }
        recalculateNernst()
        persist()
    }

    fun onElectronsTransferredChanged(text: String) {
        _uiState.update { it.copy(electronsTransferredText = text) }
        recalculateNernst()
        persist()
    }

    fun onReactionQuotientQChanged(text: String) {
        _uiState.update { it.copy(reactionQuotientQText = text) }
        recalculateNernst()
        persist()
    }

    fun onProdConcChanged(text: String) {
        _uiState.update { it.copy(prodConcText = text) }
        recalculateNernst()
        persist()
    }

    fun onProdCoeffChanged(text: String) {
        _uiState.update { it.copy(prodCoeffText = text) }
        recalculateNernst()
        persist()
    }

    fun onReactConcChanged(text: String) {
        _uiState.update { it.copy(reactConcText = text) }
        recalculateNernst()
        persist()
    }

    fun onReactCoeffChanged(text: String) {
        _uiState.update { it.copy(reactCoeffText = text) }
        recalculateNernst()
        persist()
    }

    fun onNernstTempChanged(text: String) {
        _uiState.update { it.copy(nernstTempText = text) }
        recalculateNernst()
        persist()
    }

    fun resetNernstTab() {
        val u = _uiState.value.tempUnit
        val tDisp = formatClean(u.fromKelvin(298.15), 2)
        _uiState.update {
            it.copy(
                qInputMode = QInputMode.DIRECT_Q,
                standardE0Text = "1.104",
                electronsTransferredText = "2",
                reactionQuotientQText = "0.01",
                prodConcText = "0.01",
                prodCoeffText = "1",
                reactConcText = "1.0",
                reactCoeffText = "1",
                nernstTempText = tDisp
            )
        }
        recalculateNernst()
        persist()
    }

    private fun recalculateNernst() {
        val s = _uiState.value
        val e0 = ElectrochemistryEngine.parseDouble(s.standardE0Text)
        val n = ElectrochemistryEngine.parseDouble(s.electronsTransferredText)
        val tRaw = ElectrochemistryEngine.parseDouble(s.nernstTempText)
        val tempK = tRaw?.let { s.tempUnit.toKelvin(it) }

        if (e0 == null || n == null || n <= 0.0 || tempK == null || tempK <= 0.0) {
            _uiState.update {
                it.copy(
                    nernstResult = null,
                    nernstError = "Enter valid E°cell, positive electrons n, and T > 0 K."
                )
            }
            return
        }

        val qVal = when (s.qInputMode) {
            QInputMode.DIRECT_Q -> ElectrochemistryEngine.parseDouble(s.reactionQuotientQText)
            QInputMode.FROM_CONC -> {
                val p = ElectrochemistryEngine.parseDouble(s.prodConcText)
                val r = ElectrochemistryEngine.parseDouble(s.reactConcText)
                val a = ElectrochemistryEngine.parseDouble(s.prodCoeffText) ?: 1.0
                val b = ElectrochemistryEngine.parseDouble(s.reactCoeffText) ?: 1.0
                if (p == null || r == null || p <= 0.0 || r <= 0.0 || a < 0.0 || b < 0.0) {
                    null
                } else {
                    val computed = (p.pow(a)) / (r.pow(b))
                    computed.takeIf { it.isFinite() && it > 0.0 }
                }
            }
        }

        if (qVal == null || qVal <= 0.0) {
            _uiState.update {
                it.copy(
                    nernstResult = null,
                    nernstError = if (s.qInputMode == QInputMode.DIRECT_Q) {
                        "Enter a positive reaction quotient Q (e.g., 0.01 or 1e-4)."
                    } else {
                        "Enter positive [Products] and [Reactants] concentrations."
                    }
                )
            }
            return
        }

        val res = ElectrochemistryEngine.calculateNernst(e0Cell = e0, n = n, q = qVal, tempK = tempK)
        _uiState.update {
            it.copy(
                nernstResult = res,
                nernstError = if (res == null) "Could not compute Nernst potential with these values." else null
            )
        }
    }

    // --- TAB 2: CELL BUILDER ---

    fun setCathodeIndex(idx: Int) {
        _uiState.update { it.copy(cathodeIndex = idx.coerceIn(0, STANDARD_HALF_CELLS.lastIndex)) }
        recalculateBuiltCell()
        persist()
    }

    fun setAnodeIndex(idx: Int) {
        _uiState.update { it.copy(anodeIndex = idx.coerceIn(0, STANDARD_HALF_CELLS.lastIndex)) }
        recalculateBuiltCell()
        persist()
    }

    fun swapElectrodes() {
        _uiState.update {
            it.copy(cathodeIndex = it.anodeIndex, anodeIndex = it.cathodeIndex)
        }
        recalculateBuiltCell()
        persist()
    }

    fun resetCellBuilderTab() {
        _uiState.update {
            it.copy(cathodeIndex = DEFAULT_CATHODE_INDEX, anodeIndex = DEFAULT_ANODE_INDEX)
        }
        recalculateBuiltCell()
        persist()
    }

    private fun recalculateBuiltCell() {
        val s = _uiState.value
        val cathode = STANDARD_HALF_CELLS.getOrElse(s.cathodeIndex) { STANDARD_HALF_CELLS[0] }
        val anode = STANDARD_HALF_CELLS.getOrElse(s.anodeIndex) { STANDARD_HALF_CELLS[0] }
        val tempK = ElectrochemistryEngine.parseDouble(s.nernstTempText)
            ?.let { s.tempUnit.toKelvin(it) }
            ?.takeIf { it > 0.0 }
            ?: 298.15
        val built = ElectrochemistryEngine.synthesizeCell(cathode, anode, tempK)
        _uiState.update { it.copy(builtCellResult = built) }
    }

    fun transferBuiltCellToNernst(): Boolean {
        val built = _uiState.value.builtCellResult ?: return false
        _uiState.update {
            it.copy(
                selectedTab = 0,
                standardE0Text = ElectrochemistryEngine.formatFixed(built.e0Cell, 3),
                electronsTransferredText = built.nElectrons.toString()
            )
        }
        recalculateNernst()
        persist()
        return true
    }

    // --- TAB 3: FARADAY & PLATING ---

    fun setFaradaySolveMode(mode: FaradaySolveMode) {
        _uiState.update { it.copy(faradaySolveMode = mode) }
        recalculateFaraday()
        persist()
    }

    fun selectFaradaySpecies(idx: Int) {
        val safeIdx = idx.coerceIn(0, FARADAY_SPECIES_PRESETS.lastIndex)
        val species = FARADAY_SPECIES_PRESETS[safeIdx]
        _uiState.update {
            if (species.isCustom) {
                it.copy(selectedSpeciesIndex = safeIdx)
            } else {
                it.copy(
                    selectedSpeciesIndex = safeIdx,
                    metalMolarMassText = formatClean(species.molarMass, 3),
                    metalElectronsText = species.electrons.toString(),
                    metalDensityText = if (species.isGas) "" else formatClean(species.densityGCm3, 2)
                )
            }
        }
        recalculateFaraday()
        persist()
    }

    fun setCurrentUnit(targetUnit: CurrentUnit) {
        val s = _uiState.value
        if (s.currentUnit == targetUnit) return
        val converted = ElectrochemistryEngine.parseDouble(s.currentText)?.let {
            formatClean(targetUnit.fromAmps(s.currentUnit.toAmps(it)), 4)
        } ?: s.currentText
        _uiState.update { it.copy(currentUnit = targetUnit, currentText = converted) }
        recalculateFaraday()
        persist()
    }

    fun setTimeUnit(targetUnit: TimeUnit) {
        val s = _uiState.value
        if (s.timeUnit == targetUnit) return
        val converted = ElectrochemistryEngine.parseDouble(s.timeText)?.let {
            formatClean(targetUnit.fromSeconds(s.timeUnit.toSeconds(it)), 3)
        } ?: s.timeText
        _uiState.update { it.copy(timeUnit = targetUnit, timeText = converted) }
        recalculateFaraday()
        persist()
    }

    fun setMassUnit(targetUnit: MassUnit) {
        val s = _uiState.value
        if (s.massUnit == targetUnit) return
        val converted = ElectrochemistryEngine.parseDouble(s.targetMassText)?.let {
            formatClean(targetUnit.fromGrams(s.massUnit.toGrams(it)), 4)
        } ?: s.targetMassText
        _uiState.update { it.copy(massUnit = targetUnit, targetMassText = converted) }
        recalculateFaraday()
        persist()
    }

    fun onMetalMolarMassChanged(text: String) {
        val customIdx = FARADAY_SPECIES_PRESETS.indexOfFirst { it.isCustom }.coerceAtLeast(0)
        _uiState.update { it.copy(metalMolarMassText = text, selectedSpeciesIndex = customIdx) }
        recalculateFaraday()
        persist()
    }

    fun onMetalElectronsChanged(text: String) {
        val customIdx = FARADAY_SPECIES_PRESETS.indexOfFirst { it.isCustom }.coerceAtLeast(0)
        _uiState.update { it.copy(metalElectronsText = text, selectedSpeciesIndex = customIdx) }
        recalculateFaraday()
        persist()
    }

    fun onMetalDensityChanged(text: String) {
        _uiState.update { it.copy(metalDensityText = text) }
        recalculateFaraday()
        persist()
    }

    fun onFaradayEfficiencyChanged(text: String) {
        _uiState.update { it.copy(faradayEfficiencyText = text) }
        recalculateFaraday()
        persist()
    }

    fun onElectrodeAreaChanged(text: String) {
        _uiState.update { it.copy(electrodeAreaText = text) }
        recalculateFaraday()
        persist()
    }

    fun onCurrentChanged(text: String) {
        _uiState.update { it.copy(currentText = text) }
        recalculateFaraday()
        persist()
    }

    fun onTimeChanged(text: String) {
        _uiState.update { it.copy(timeText = text) }
        recalculateFaraday()
        persist()
    }

    fun onTargetMassChanged(text: String) {
        _uiState.update { it.copy(targetMassText = text) }
        recalculateFaraday()
        persist()
    }

    fun resetFaradayTab() {
        _uiState.update {
            it.copy(
                faradaySolveMode = FaradaySolveMode.MASS_THICKNESS,
                selectedSpeciesIndex = 0,
                metalMolarMassText = "63.546",
                metalElectronsText = "2",
                metalDensityText = "8.96",
                faradayEfficiencyText = "100",
                electrodeAreaText = "1.0",
                currentUnit = CurrentUnit.AMPS,
                timeUnit = TimeUnit.MINUTES,
                massUnit = MassUnit.GRAMS,
                currentText = "1.0",
                timeText = "30.0",
                targetMassText = "0.59"
            )
        }
        recalculateFaraday()
        persist()
    }

    private fun recalculateFaraday() {
        val s = _uiState.value
        val species = FARADAY_SPECIES_PRESETS.getOrElse(s.selectedSpeciesIndex) { FARADAY_SPECIES_PRESETS[0] }
        val mw = ElectrochemistryEngine.parseDouble(s.metalMolarMassText)
        val n = ElectrochemistryEngine.parseDouble(s.metalElectronsText)
        val eff = ElectrochemistryEngine.parseDouble(s.faradayEfficiencyText)
        val density = ElectrochemistryEngine.parseDouble(s.metalDensityText)
        val area = ElectrochemistryEngine.parseDouble(s.electrodeAreaText)
        val currentA = ElectrochemistryEngine.parseDouble(s.currentText)?.let { s.currentUnit.toAmps(it) }
        val timeS = ElectrochemistryEngine.parseDouble(s.timeText)?.let { s.timeUnit.toSeconds(it) }
        val massG = ElectrochemistryEngine.parseDouble(s.targetMassText)?.let { s.massUnit.toGrams(it) }

        val err = when {
            mw == null || mw <= 0.0 -> "Enter a valid positive molar mass (g/mol)."
            n == null || n <= 0.0 -> "Enter a valid positive electron count (n)."
            eff == null || eff <= 0.0 || eff > 100.0 -> "Faradaic efficiency must be between 0 and 100%."
            s.faradaySolveMode == FaradaySolveMode.MASS_THICKNESS && (currentA == null || currentA < 0.0 || timeS == null || timeS < 0.0) ->
                "Enter non-negative current and time values."
            s.faradaySolveMode == FaradaySolveMode.TIME_REQUIRED && (massG == null || massG <= 0.0 || currentA == null || currentA <= 0.0) ->
                "Enter positive target mass and current values."
            s.faradaySolveMode == FaradaySolveMode.CURRENT_REQUIRED && (massG == null || massG <= 0.0 || timeS == null || timeS <= 0.0) ->
                "Enter positive target mass and electrolysis time values."
            else -> null
        }

        if (err != null) {
            _uiState.update { it.copy(faradayResult = null, faradayError = err) }
            return
        }

        val res = FaradayAndRefEngine.calculateFaraday(
            mode = s.faradaySolveMode,
            molarMass = mw!!,
            electrons = n!!,
            efficiencyPercent = eff!!,
            currentAmps = currentA,
            timeSeconds = timeS,
            massGrams = massG,
            densityGCm3 = density,
            areaCm2 = area,
            isGas = species.isGas
        )
        _uiState.update {
            it.copy(
                faradayResult = res,
                faradayError = if (res == null) "Could not calculate Faraday parameters." else null
            )
        }
    }

    // --- TAB 4: REFERENCE ELECTRODES ---

    fun onRefPotentialChanged(text: String) {
        _uiState.update { it.copy(refPotentialText = text) }
        recalculateRefElectrodes()
        persist()
    }

    fun setRefPotentialUnit(targetUnit: PotentialUnit) {
        val s = _uiState.value
        if (s.refPotentialUnit == targetUnit) return
        val converted = ElectrochemistryEngine.parseDouble(s.refPotentialText)?.let {
            formatClean(targetUnit.fromVolts(s.refPotentialUnit.toVolts(it)), if (targetUnit == PotentialUnit.VOLTS) 4 else 1)
        } ?: s.refPotentialText
        _uiState.update { it.copy(refPotentialUnit = targetUnit, refPotentialText = converted) }
        recalculateRefElectrodes()
        persist()
    }

    fun setFromRefIndex(idx: Int) {
        _uiState.update { it.copy(fromRefIndex = idx.coerceIn(0, REFERENCE_ELECTRODES.lastIndex)) }
        recalculateRefElectrodes()
        persist()
    }

    fun setToRefIndex(idx: Int) {
        _uiState.update { it.copy(toRefIndex = idx.coerceIn(0, REFERENCE_ELECTRODES.lastIndex)) }
        recalculateRefElectrodes()
        persist()
    }

    fun swapRefElectrodes() {
        _uiState.update { it.copy(fromRefIndex = it.toRefIndex, toRefIndex = it.fromRefIndex) }
        recalculateRefElectrodes()
        persist()
    }

    fun onRefPhChanged(text: String) {
        _uiState.update { it.copy(refPhText = text) }
        recalculateRefElectrodes()
        persist()
    }

    fun onRefPhSliderChanged(ph: Float) {
        val formatted = String.format(Locale.US, "%.1f", ph.coerceIn(0f, 14f))
        _uiState.update { it.copy(refPhText = formatted) }
        recalculateRefElectrodes()
        persist()
    }

    fun onRefTempChanged(text: String) {
        _uiState.update { it.copy(refTempText = text) }
        recalculateRefElectrodes()
        persist()
    }

    fun setRefTempUnit(targetUnit: ElectroTempUnit) {
        val s = _uiState.value
        if (s.refTempUnit == targetUnit) return
        val converted = ElectrochemistryEngine.parseDouble(s.refTempText)?.let {
            formatClean(targetUnit.fromKelvin(s.refTempUnit.toKelvin(it)), 2)
        } ?: s.refTempText
        _uiState.update { it.copy(refTempUnit = targetUnit, refTempText = converted) }
        recalculateRefElectrodes()
        persist()
    }

    fun onCustomRefOffsetChanged(text: String) {
        _uiState.update { it.copy(customRefOffsetText = text) }
        recalculateRefElectrodes()
        persist()
    }

    fun resetRefElectrodesTab() {
        _uiState.update {
            it.copy(
                refPotentialText = "0.200",
                refPotentialUnit = PotentialUnit.VOLTS,
                fromRefIndex = DEFAULT_FROM_REF_INDEX,
                toRefIndex = DEFAULT_TO_REF_INDEX,
                refPhText = "7.0",
                refTempUnit = ElectroTempUnit.CELSIUS,
                refTempText = "25",
                customRefOffsetText = "0.000"
            )
        }
        recalculateRefElectrodes()
        persist()
    }

    fun consumeIncomingRefElectrodeHandoff(): String? {
        val incoming = ElectrochemDigitizerBridge.consumeRefElectrodePayload() ?: return null
        val targetId = when (incoming.refElectrode) {
            CvRefElectrode.AG_AGCL -> "agcl_sat"
            CvRefElectrode.SCE -> "sce"
            CvRefElectrode.RHE -> "rhe"
            CvRefElectrode.SHE -> "she"
        }
        val fromIdx = REFERENCE_ELECTRODES.indexOfFirst { it.id == targetId }.takeIf { it >= 0 }
            ?: DEFAULT_FROM_REF_INDEX
        val toIdx = if (incoming.refElectrode == CvRefElectrode.RHE) {
            REFERENCE_ELECTRODES.indexOfFirst { it.id == "she" }.coerceAtLeast(0)
        } else {
            REFERENCE_ELECTRODES.indexOfFirst { it.id == "rhe" }.coerceAtLeast(0)
        }
        val formattedE = formatClean(incoming.potentialVolts, 4)
        _uiState.update {
            it.copy(
                selectedTab = 3,
                refPotentialText = formattedE,
                refPotentialUnit = PotentialUnit.VOLTS,
                fromRefIndex = fromIdx,
                toRefIndex = toIdx
            )
        }
        recalculateRefElectrodes()
        persist()
        return "Loaded $formattedE V vs. ${incoming.refElectrode.label} from ${incoming.sourceLabel}"
    }

    private fun recalculateRefElectrodes() {
        val s = _uiState.value
        val fromRef = REFERENCE_ELECTRODES.getOrElse(s.fromRefIndex) { REFERENCE_ELECTRODES[0] }
        val toRef = REFERENCE_ELECTRODES.getOrElse(s.toRefIndex) { REFERENCE_ELECTRODES[0] }
        val rawE = ElectrochemistryEngine.parseDouble(s.refPotentialText)
        val eVolts = rawE?.let { s.refPotentialUnit.toVolts(it) }
        val pH = ElectrochemistryEngine.parseDouble(s.refPhText)
        val tempK = ElectrochemistryEngine.parseDouble(s.refTempText)?.let { s.refTempUnit.toKelvin(it) }
        val customOff = if (fromRef.isCustom || toRef.isCustom) {
            ElectrochemistryEngine.parseDouble(s.customRefOffsetText)
        } else {
            0.0
        }

        val err = when {
            eVolts == null -> "Enter a valid measured potential."
            pH == null || pH < 0.0 || pH > 14.0 -> "Enter a valid solution pH between 0.0 and 14.0."
            tempK == null || tempK <= 0.0 -> "Enter a valid temperature (> 0 K)."
            customOff == null -> "Enter a valid custom offset (V vs. SHE)."
            else -> null
        }

        if (err != null) {
            _uiState.update { it.copy(refConversionResult = null, refError = err) }
            return
        }

        val res = FaradayAndRefEngine.convertReferencePotential(
            inputPotentialV = eVolts!!,
            fromRef = fromRef,
            toRef = toRef,
            pH = pH!!,
            tempK = tempK!!,
            customOffsetV = customOff!!
        )
        _uiState.update {
            it.copy(
                refConversionResult = res,
                refError = if (res == null) "Could not convert potential." else null
            )
        }
    }

    // --- SHARE SUMMARY ---

    fun buildShareSummary(): String {
        val s = _uiState.value
        val f = ElectrochemistryEngine::formatFixed
        return when (s.selectedTab) {
            0 -> {
                val r = s.nernstResult ?: return "Electrochemistry & Nernst — Nernst Eq (no valid result)"
                buildString {
                    appendLine("Electrochemistry & Nernst — Nernst Eq")
                    appendLine("E°cell = ${f(r.e0Cell, 3)} V | n = ${f(r.n, 0)} | T = ${f(r.tempK, 2)} K")
                    appendLine("Q = ${ElectrochemistryEngine.formatScientific(r.q)} (log₁₀ Q = ${f(r.log10Q, 3)})")
                    appendLine("E_cell = ${f(r.eCell, 4)} V (${r.status.badgeLabel})")
                    appendLine("ΔG = ${f(r.deltaGKj, 2)} kJ/mol (${f(r.deltaGKcal, 2)} kcal/mol)")
                    appendLine("ΔG° = ${f(r.deltaG0Kj, 2)} kJ/mol | Keq ≈ ${r.keqFormatted}")
                    append("Slope = ${f(r.slopePerDecadeV * 1000.0, 2)} mV/decade")
                }
            }
            1 -> {
                val b = s.builtCellResult ?: return "Electrochemistry & Nernst — Cell Builder"
                buildString {
                    appendLine("Electrochemistry & Nernst — Cell Builder")
                    appendLine("Cathode: ${b.cathode.name} (${String.format(Locale.US, "%+.3f", b.cathode.standardPotential)} V)")
                    appendLine("Anode: ${b.anode.name} (${String.format(Locale.US, "%+.3f", b.anode.standardPotential)} V)")
                    appendLine("E°cell = ${f(b.e0Cell, 3)} V (${b.status.badgeLabel})")
                    appendLine("LCM n = ${b.nElectrons} e⁻ | ΔG° = ${f(b.deltaG0Kj, 1)} kJ/mol | Keq ≈ ${b.keqFormatted}")
                    appendLine("IUPAC: ${b.iupacDiagram}")
                    append("Balanced: ${b.balancedEquation}")
                }
            }
            2 -> {
                val species = FARADAY_SPECIES_PRESETS.getOrElse(s.selectedSpeciesIndex) { FARADAY_SPECIES_PRESETS[0] }
                val r = s.faradayResult ?: return "Electrochemistry & Nernst — Faraday & Plating (no valid result)"
                buildString {
                    appendLine("Electrochemistry & Nernst — Faraday & Plating")
                    appendLine("Species: ${species.fullName} | M = ${s.metalMolarMassText} g/mol | n = ${s.metalElectronsText} | η = ${f(r.efficiencyPercent, 1)}%")
                    when (r.mode) {
                        FaradaySolveMode.MASS_THICKNESS -> {
                            appendLine("Deposited Mass: ${f(r.massGrams, 4)} g (${f(r.massGrams * 1000.0, 2)} mg)")
                            appendLine("Current: ${f(r.currentAmps, 3)} A | Time: ${f(r.timeSeconds / 60.0, 2)} min")
                        }
                        FaradaySolveMode.TIME_REQUIRED -> {
                            appendLine("Time Required: ${f(r.timeSeconds / 60.0, 2)} min (${f(r.timeSeconds / 3600.0, 3)} h / ${f(r.timeSeconds, 1)} s)")
                            appendLine("Target Mass: ${f(r.massGrams, 4)} g | Current: ${f(r.currentAmps, 3)} A")
                        }
                        FaradaySolveMode.CURRENT_REQUIRED -> {
                            appendLine("Current Required: ${f(r.currentAmps, 4)} A (${f(r.currentAmps * 1000.0, 2)} mA)")
                            appendLine("Target Mass: ${f(r.massGrams, 4)} g | Time: ${f(r.timeSeconds / 60.0, 2)} min")
                        }
                    }
                    r.currentDensityMaCm2?.let { appendLine("Current Density: ${f(it, 2)} mA/cm² (A = ${f(r.areaCm2 ?: 0.0, 2)} cm²)") }
                    if (r.thicknessUm != null) appendLine("Film Thickness: ${r.formattedThickness()}")
                    r.stpGasVolumeMl?.let { appendLine("STP Gas Volume: ${f(it, 2)} mL (0 °C, 1 atm)") }
                    append("Total Charge: ${f(r.chargeCoulombs, 2)} C (${f(r.chargeMah, 2)} mAh) | Moles: ${ElectrochemistryEngine.formatScientific(r.molesDeposited)} mol")
                }
            }
            else -> {
                val r = s.refConversionResult ?: return "Electrochemistry & Nernst — Ref Electrodes (no valid result)"
                buildString {
                    appendLine("Electrochemistry & Nernst — Reference Electrode Converter")
                    appendLine("Input: ${FaradayAndRefEngine.formatSignedV(r.inputPotentialV, 3)} vs. ${r.fromRef.label}")
                    appendLine("pH = ${f(r.pH, 1)} | T = ${f(r.tempK - 273.15, 2)} °C (${f(r.tempK, 2)} K)")
                    appendLine("Converted: ${FaradayAndRefEngine.formatSignedV(r.convertedPotentialV, 3)} (${FaradayAndRefEngine.formatSignedMv(r.convertedPotentialMv, 1)}) vs. ${r.toRef.label}")
                    appendLine("Formula: ${r.formulaApplied}")
                    appendLine("Equivalent Potentials:")
                    r.quickTable.forEach { row ->
                        appendLine("• vs. ${row.electrode.shortLabel}: ${FaradayAndRefEngine.formatSignedV(row.potentialV, 3)}")
                    }
                }.trimEnd()
            }
        }
    }

    private fun recalculateAll() {
        recalculateNernst()
        recalculateBuiltCell()
        recalculateFaraday()
        recalculateRefElectrodes()
    }

    private fun persist() {
        val s = _uiState.value
        storage?.save(
            PersistedElectroState(
                selectedTab = s.selectedTab,
                tempUnit = s.tempUnit,
                qInputMode = s.qInputMode,
                standardE0Text = s.standardE0Text,
                electronsTransferredText = s.electronsTransferredText,
                reactionQuotientQText = s.reactionQuotientQText,
                prodConcText = s.prodConcText,
                prodCoeffText = s.prodCoeffText,
                reactConcText = s.reactConcText,
                reactCoeffText = s.reactCoeffText,
                nernstTempText = s.nernstTempText,
                cathodeIndex = s.cathodeIndex,
                anodeIndex = s.anodeIndex,
                faradaySolveMode = s.faradaySolveMode.ordinal,
                selectedSpeciesIndex = s.selectedSpeciesIndex,
                metalMolarMassText = s.metalMolarMassText,
                metalElectronsText = s.metalElectronsText,
                metalDensityText = s.metalDensityText,
                faradayEfficiencyText = s.faradayEfficiencyText,
                electrodeAreaText = s.electrodeAreaText,
                currentUnit = s.currentUnit,
                timeUnit = s.timeUnit,
                massUnit = s.massUnit,
                currentText = s.currentText,
                timeText = s.timeText,
                targetMassText = s.targetMassText,
                refPotentialText = s.refPotentialText,
                refPotentialUnit = s.refPotentialUnit,
                fromRefIndex = s.fromRefIndex,
                toRefIndex = s.toRefIndex,
                refPhText = s.refPhText,
                refTempUnit = s.refTempUnit,
                refTempText = s.refTempText,
                customRefOffsetText = s.customRefOffsetText
            )
        )
    }

    private fun formatClean(value: Double, decimals: Int): String {
        val str = String.format(Locale.US, "%.${decimals}f", value)
        return if (str.contains('.')) str.trimEnd('0').trimEnd('.') else str
    }
}
