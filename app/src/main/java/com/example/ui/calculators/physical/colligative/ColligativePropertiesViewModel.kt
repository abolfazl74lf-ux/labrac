package com.example.ui.calculators.physical.colligative

import android.content.Context
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class ColligativeUiState(
    val selectedTab: Int = 0, // 0 = Osmotic Pressure, 1 = Freezing & Boiling, 2 = Raoult's Law

    // 1. Osmotic Pressure
    val osmoticMode: OsmoticMode = OsmoticMode.CALCULATE_PI,
    val osmoticTempUnit: ColligativeTempUnit = ColligativeTempUnit.CELSIUS,
    val soluteType: SoluteType = SoluteType.NACL,
    val customIFactorText: String = "2.0",
    val molarityText: String = "0.154", // Physiological saline
    val osmoticTempText: String = "37.0",
    val osmoticPiAtm: Double? = null,
    val osmoticPiBar: Double? = null,
    val osmoticPiKpa: Double? = null,
    val osmoticPiMmhg: Double? = null,
    val osmolarity: Double? = null,
    val tonicityStatus: TonicityStatus? = null,
    val tonicityNotes: String = "",
    val osmoticMath: String = "",

    // Polymer / Protein Osmometry sub-mode (Determine Mw)
    val osmoticMassConcText: String = "10.0", // g/L
    val osmoticMeasuredPiText: String = "0.0245",
    val osmoticPiUnit: ColligativePressureUnit = ColligativePressureUnit.ATM,
    val osmoticSolvedMw: Double? = null,

    // 2. Freezing & Boiling
    val selectedSolventIndex: Int = 0, // CUSTOM_SOLVENT_INDEX (-1) = Custom
    val customSolventKfText: String = "1.853",
    val customSolventTfText: String = "0.0",
    val customSolventKbText: String = "0.512",
    val customSolventTbText: String = "100.0",
    val fbMolalityText: String = "1.0",
    val fbCustomIFactorText: String = "1.0",
    val deltaTf: Double? = null,
    val newTf: Double? = null,
    val deltaTb: Double? = null,
    val newTb: Double? = null,
    val fbExplanation: String = "",

    // Molar Mass Determination sub-mode
    val isMwSolveMode: Boolean = false,
    val soluteMassGramsText: String = "5.0",
    val solventMassGramsText: String = "100.0",
    val measuredDeltaTText: String = "0.515",
    val isFreezingForMw: Boolean = true,
    val mwIFactorText: String = "1.0",
    val solvedMw: Double? = null,

    // 3. Raoult's Law
    val raoultMode: Int = 0, // 0 = Non-volatile solute, 1 = Binary volatile mixture
    val raoultPressureUnit: ColligativePressureUnit = ColligativePressureUnit.MMHG,
    val pureVaporPressureText: String = "23.76", // Water at 25 °C
    val soluteMoleFractionText: String = "0.05",
    val loweredVaporPressure: Double? = null,
    val solutionVaporPressure: Double? = null,

    // Binary Volatile
    val pA0Text: String = "151.0", // Hexane at 25 °C
    val pB0Text: String = "28.4",  // Toluene at 25 °C
    val xAText: String = "0.40",
    val binaryPresetTargetIsA: Boolean = true,
    val totalVaporPressure: Double? = null,
    val yA: Double? = null,
    val yB: Double? = null,
    val binaryResult: BinaryRaoultResult? = null,
    val raoultExplanation: String = ""
) {
    fun activeSolvent(): SolventProperty {
        if (selectedSolventIndex == CUSTOM_SOLVENT_INDEX) {
            return SolventProperty(
                id = "custom",
                name = "Custom Solvent",
                shortLabel = "Custom",
                kf = ColligativeEngine.parseDouble(customSolventKfText)?.takeIf { it >= 0.0 } ?: 1.853,
                tf = ColligativeEngine.parseDouble(customSolventTfText) ?: 0.0,
                kb = ColligativeEngine.parseDouble(customSolventKbText)?.takeIf { it >= 0.0 } ?: 0.512,
                tb = ColligativeEngine.parseDouble(customSolventTbText) ?: 100.0
            )
        }
        return COMMON_SOLVENTS.getOrElse(selectedSolventIndex) { COMMON_SOLVENTS[0] }
    }
}

class ColligativePropertiesViewModel : ViewModel() {

    private var storage: ColligativeStorage? = null
    private var isInitialized = false

    private val _uiState = MutableStateFlow(ColligativeUiState())
    val uiState: StateFlow<ColligativeUiState> = _uiState.asStateFlow()

    init {
        recalculateAll()
    }

    fun initialize(context: Context) {
        if (isInitialized) return
        val localStorage = ColligativeStorage.fromContext(context)
        storage = localStorage
        val saved = localStorage.load()
        if (saved != null) {
            _uiState.value = ColligativeUiState(
                selectedTab = saved.selectedTab.coerceIn(0, 2),
                osmoticMode = saved.osmoticMode,
                osmoticTempUnit = saved.osmoticTempUnit,
                soluteType = saved.soluteType,
                customIFactorText = saved.customIFactorText,
                molarityText = saved.molarityText,
                osmoticTempText = saved.osmoticTempText,
                osmoticMassConcText = saved.osmoticMassConcText,
                osmoticMeasuredPiText = saved.osmoticMeasuredPiText,
                osmoticPiUnit = saved.osmoticPiUnit,
                selectedSolventIndex = saved.selectedSolventIndex,
                customSolventKfText = saved.customSolventKfText,
                customSolventTfText = saved.customSolventTfText,
                customSolventKbText = saved.customSolventKbText,
                customSolventTbText = saved.customSolventTbText,
                fbMolalityText = saved.fbMolalityText,
                fbCustomIFactorText = saved.fbCustomIFactorText,
                isMwSolveMode = saved.isMwSolveMode,
                soluteMassGramsText = saved.soluteMassGramsText,
                solventMassGramsText = saved.solventMassGramsText,
                measuredDeltaTText = saved.measuredDeltaTText,
                isFreezingForMw = saved.isFreezingForMw,
                mwIFactorText = saved.mwIFactorText,
                raoultMode = saved.raoultMode.coerceIn(0, 1),
                raoultPressureUnit = saved.raoultPressureUnit,
                pureVaporPressureText = saved.pureVaporPressureText,
                soluteMoleFractionText = saved.soluteMoleFractionText,
                pA0Text = saved.pA0Text,
                pB0Text = saved.pB0Text,
                xAText = saved.xAText
            )
            recalculateAll()
        }
        isInitialized = true
    }

    fun setSelectedTab(tab: Int) {
        _uiState.update { it.copy(selectedTab = tab.coerceIn(0, 2)) }
        persist()
    }

    // --- TAB 1: OSMOTIC PRESSURE ---

    fun setOsmoticMode(mode: OsmoticMode) {
        _uiState.update { it.copy(osmoticMode = mode) }
        recalculateOsmotic()
        persist()
    }

    fun setOsmoticTempUnit(targetUnit: ColligativeTempUnit) {
        val current = _uiState.value
        if (current.osmoticTempUnit == targetUnit) return
        val converted = ColligativeEngine.parseDouble(current.osmoticTempText)?.let { v ->
            val k = current.osmoticTempUnit.toKelvin(v)
            ColligativeEngine.formatClean(targetUnit.fromKelvin(k), 2)
        } ?: current.osmoticTempText

        _uiState.update {
            it.copy(
                osmoticTempUnit = targetUnit,
                osmoticTempText = converted
            )
        }
        recalculateOsmotic()
        persist()
    }

    fun setOsmoticPiUnit(targetUnit: ColligativePressureUnit) {
        val current = _uiState.value
        if (current.osmoticPiUnit == targetUnit) return
        val converted = ColligativeEngine.parseDouble(current.osmoticMeasuredPiText)?.let { v ->
            val atm = current.osmoticPiUnit.toAtm(v)
            val newVal = targetUnit.fromAtm(atm)
            ColligativeEngine.formatClean(newVal, if (newVal < 1.0) 4 else 2)
        } ?: current.osmoticMeasuredPiText

        _uiState.update {
            it.copy(
                osmoticPiUnit = targetUnit,
                osmoticMeasuredPiText = converted
            )
        }
        recalculateOsmotic()
        persist()
    }

    fun setSoluteType(type: SoluteType) {
        val factorText = ColligativeEngine.formatClean(type.vanTHoffFactor, 2)
        _uiState.update {
            it.copy(
                soluteType = type,
                customIFactorText = factorText
            )
        }
        recalculateOsmotic()
        persist()
    }

    fun onCustomIFactorChanged(text: String) {
        _uiState.update { it.copy(customIFactorText = text, soluteType = SoluteType.CUSTOM) }
        recalculateOsmotic()
        persist()
    }

    fun onMolarityChanged(text: String) {
        _uiState.update { it.copy(molarityText = text) }
        recalculateOsmotic()
        persist()
    }

    fun onOsmoticTempChanged(text: String) {
        _uiState.update { it.copy(osmoticTempText = text) }
        recalculateOsmotic()
        persist()
    }

    fun onOsmoticMassConcChanged(text: String) {
        _uiState.update { it.copy(osmoticMassConcText = text) }
        recalculateOsmotic()
        persist()
    }

    fun onOsmoticMeasuredPiChanged(text: String) {
        _uiState.update { it.copy(osmoticMeasuredPiText = text) }
        recalculateOsmotic()
        persist()
    }

    fun resetOsmoticTab() {
        val current = _uiState.value
        val defaultTemp = ColligativeEngine.formatClean(current.osmoticTempUnit.fromKelvin(310.15), 1)
        val defaultPi = ColligativeEngine.formatClean(current.osmoticPiUnit.fromAtm(0.0245), if (current.osmoticPiUnit == ColligativePressureUnit.ATM || current.osmoticPiUnit == ColligativePressureUnit.BAR) 4 else 2)
        _uiState.update {
            it.copy(
                soluteType = if (it.osmoticMode == OsmoticMode.CALCULATE_PI) SoluteType.NACL else SoluteType.NON_ELECTROLYTE,
                customIFactorText = if (it.osmoticMode == OsmoticMode.CALCULATE_PI) "2.0" else "1.0",
                molarityText = "0.154",
                osmoticTempText = defaultTemp,
                osmoticMassConcText = "10.0",
                osmoticMeasuredPiText = defaultPi
            )
        }
        recalculateOsmotic()
        persist()
    }

    private fun recalculateOsmotic() {
        val state = _uiState.value
        val iFactor = ColligativeEngine.parseDouble(state.customIFactorText)
        val rawTemp = ColligativeEngine.parseDouble(state.osmoticTempText)
        val tK = rawTemp?.let { state.osmoticTempUnit.toKelvin(it) }

        if (state.osmoticMode == OsmoticMode.CALCULATE_PI) {
            val m = ColligativeEngine.parseDouble(state.molarityText)
            if (iFactor == null || m == null || tK == null || iFactor <= 0.0 || m < 0.0 || tK <= 0.0) {
                _uiState.update {
                    it.copy(
                        osmoticPiAtm = null,
                        osmoticPiBar = null,
                        osmoticPiKpa = null,
                        osmoticPiMmhg = null,
                        osmolarity = null,
                        tonicityStatus = null,
                        tonicityNotes = "Enter valid molarity, T > 0 K, and positive van 't Hoff factor.",
                        osmoticMath = ""
                    )
                }
                return
            }

            val osm = iFactor * m
            val piAtm = osm * R_GAS_L_ATM_PER_MOL_K * tK
            val piBar = piAtm * BAR_PER_ATM
            val piKpa = piAtm * KPA_PER_ATM
            val piMmhg = piAtm * MMHG_PER_ATM
            val status = ColligativeEngine.classifyTonicity(osm)

            val math = buildString {
                appendLine("Π = i · M · R · T")
                appendLine("T = ${ColligativeEngine.formatFixed(tK, 2)} K")
                appendLine("Osmolarity = i · M = ${ColligativeEngine.formatClean(iFactor, 2)} × ${ColligativeEngine.formatClean(m, 4)} = ${ColligativeEngine.formatFixed(osm, 4)} Osm/L (${ColligativeEngine.formatFixed(osm * 1000.0, 1)} mOsm/L)")
                appendLine("R = 0.082057 L·atm/(mol·K)")
                appendLine("Π = ${ColligativeEngine.formatFixed(osm, 4)} × 0.082057 × ${ColligativeEngine.formatFixed(tK, 2)} = ${ColligativeEngine.formatFixed(piAtm, 3)} atm")
                appendLine("   = ${ColligativeEngine.formatFixed(piBar, 3)} bar = ${ColligativeEngine.formatFixed(piKpa, 1)} kPa = ${ColligativeEngine.formatFixed(piMmhg, 1)} mmHg")
            }.trimEnd()

            _uiState.update {
                it.copy(
                    osmoticPiAtm = piAtm,
                    osmoticPiBar = piBar,
                    osmoticPiKpa = piKpa,
                    osmoticPiMmhg = piMmhg,
                    osmolarity = osm,
                    tonicityStatus = status,
                    tonicityNotes = status.description,
                    osmoticMath = math
                )
            }
        } else {
            // Determine Mw = (i * c * R * T) / Π
            val cGPerL = ColligativeEngine.parseDouble(state.osmoticMassConcText)
            val piVal = ColligativeEngine.parseDouble(state.osmoticMeasuredPiText)

            if (iFactor == null || cGPerL == null || piVal == null || tK == null ||
                iFactor <= 0.0 || cGPerL <= 0.0 || piVal <= 0.0 || tK <= 0.0
            ) {
                _uiState.update {
                    it.copy(
                        osmoticSolvedMw = null,
                        osmoticMath = "",
                        tonicityNotes = "Enter positive concentration (g/L), measured Π, T > 0 K, and i factor."
                    )
                }
                return
            }

            val piAtm = state.osmoticPiUnit.toAtm(piVal)
            val mw = (iFactor * cGPerL * R_GAS_L_ATM_PER_MOL_K * tK) / piAtm
            val math = buildString {
                appendLine("Mw = (i · c · R · T) / Π")
                appendLine("T = ${ColligativeEngine.formatFixed(tK, 2)} K")
                appendLine("Π = ${ColligativeEngine.formatClean(piVal, 4)} ${state.osmoticPiUnit.label} = ${String.format(Locale.US, "%.4e", piAtm)} atm")
                appendLine("c = ${ColligativeEngine.formatClean(cGPerL, 3)} g/L, i = ${ColligativeEngine.formatClean(iFactor, 2)}")
                appendLine("Mw = (${ColligativeEngine.formatClean(iFactor, 2)} × ${ColligativeEngine.formatClean(cGPerL, 3)} × 0.082057 × ${ColligativeEngine.formatFixed(tK, 2)}) / ${String.format(Locale.US, "%.4e", piAtm)}")
                appendLine("Mw = ${ColligativeEngine.formatFixed(mw, 1)} g/mol (${ColligativeEngine.formatFixed(mw / 1000.0, 2)} kDa)")
            }.trimEnd()

            _uiState.update {
                it.copy(
                    osmoticSolvedMw = mw,
                    osmoticMath = math
                )
            }
        }
    }

    // --- TAB 2: FREEZING & BOILING ---

    fun setSelectedSolventIndex(idx: Int) {
        _uiState.update { it.copy(selectedSolventIndex = idx) }
        recalculateFreezingBoiling()
        persist()
    }

    fun onCustomSolventKfChanged(text: String) {
        _uiState.update { it.copy(customSolventKfText = text) }
        recalculateFreezingBoiling()
        persist()
    }

    fun onCustomSolventTfChanged(text: String) {
        _uiState.update { it.copy(customSolventTfText = text) }
        recalculateFreezingBoiling()
        persist()
    }

    fun onCustomSolventKbChanged(text: String) {
        _uiState.update { it.copy(customSolventKbText = text) }
        recalculateFreezingBoiling()
        persist()
    }

    fun onCustomSolventTbChanged(text: String) {
        _uiState.update { it.copy(customSolventTbText = text) }
        recalculateFreezingBoiling()
        persist()
    }

    fun onFbMolalityChanged(text: String) {
        _uiState.update { it.copy(fbMolalityText = text) }
        recalculateFreezingBoiling()
        persist()
    }

    fun onFbCustomIFactorChanged(text: String) {
        _uiState.update { it.copy(fbCustomIFactorText = text) }
        recalculateFreezingBoiling()
        persist()
    }

    fun setMwSolveMode(isSolve: Boolean) {
        _uiState.update { it.copy(isMwSolveMode = isSolve) }
        recalculateFreezingBoiling()
        persist()
    }

    fun onSoluteMassGramsChanged(text: String) {
        _uiState.update { it.copy(soluteMassGramsText = text) }
        recalculateFreezingBoiling()
        persist()
    }

    fun onSolventMassGramsChanged(text: String) {
        _uiState.update { it.copy(solventMassGramsText = text) }
        recalculateFreezingBoiling()
        persist()
    }

    fun onMeasuredDeltaTChanged(text: String) {
        _uiState.update { it.copy(measuredDeltaTText = text) }
        recalculateFreezingBoiling()
        persist()
    }

    fun onMwIFactorChanged(text: String) {
        _uiState.update { it.copy(mwIFactorText = text) }
        recalculateFreezingBoiling()
        persist()
    }

    fun setIsFreezingForMw(isFreezing: Boolean) {
        _uiState.update { it.copy(isFreezingForMw = isFreezing) }
        recalculateFreezingBoiling()
        persist()
    }

    fun resetFreezingBoilingTab() {
        _uiState.update {
            it.copy(
                selectedSolventIndex = 0,
                customSolventKfText = "1.853",
                customSolventTfText = "0.0",
                customSolventKbText = "0.512",
                customSolventTbText = "100.0",
                fbMolalityText = "1.0",
                fbCustomIFactorText = "1.0",
                soluteMassGramsText = "5.0",
                solventMassGramsText = "100.0",
                measuredDeltaTText = "0.515",
                isFreezingForMw = true,
                mwIFactorText = "1.0"
            )
        }
        recalculateFreezingBoiling()
        persist()
    }

    private fun recalculateFreezingBoiling() {
        val state = _uiState.value
        val solvent = state.activeSolvent()

        if (state.selectedSolventIndex == CUSTOM_SOLVENT_INDEX) {
            val validKf = ColligativeEngine.parseDouble(state.customSolventKfText)?.let { it >= 0.0 } == true
            val validKb = ColligativeEngine.parseDouble(state.customSolventKbText)?.let { it >= 0.0 } == true
            val validTf = ColligativeEngine.parseDouble(state.customSolventTfText) != null
            val validTb = ColligativeEngine.parseDouble(state.customSolventTbText) != null
            if (!validKf || !validKb || !validTf || !validTb) {
                _uiState.update {
                    it.copy(
                        deltaTf = null, newTf = null, deltaTb = null, newTb = null, solvedMw = null,
                        fbExplanation = "Enter valid custom solvent constants (Kf, Kb ≥ 0; Tf°, Tb°)."
                    )
                }
                return
            }
        }

        if (!state.isMwSolveMode) {
            val molality = ColligativeEngine.parseDouble(state.fbMolalityText)
            val iFactor = ColligativeEngine.parseDouble(state.fbCustomIFactorText)
            if (molality == null || iFactor == null || molality < 0.0 || iFactor <= 0.0) {
                _uiState.update {
                    it.copy(
                        deltaTf = null, newTf = null, deltaTb = null, newTb = null,
                        fbExplanation = "Enter valid non-negative molality and positive van 't Hoff factor."
                    )
                }
                return
            }

            val dTf = iFactor * solvent.kf * molality
            val newTfVal = solvent.tf - dTf
            val dTb = iFactor * solvent.kb * molality
            val newTbVal = solvent.tb + dTb

            val expl = buildString {
                appendLine("Solvent: ${solvent.name}")
                appendLine("Kf = ${ColligativeEngine.formatFixed(solvent.kf, 3)} °C·kg/mol, Tf° = ${ColligativeEngine.formatFixed(solvent.tf, 2)} °C")
                appendLine("Kb = ${ColligativeEngine.formatFixed(solvent.kb, 3)} °C·kg/mol, Tb° = ${ColligativeEngine.formatFixed(solvent.tb, 2)} °C")
                appendLine("ΔTf = i · Kf · m = ${ColligativeEngine.formatClean(iFactor, 2)} × ${ColligativeEngine.formatFixed(solvent.kf, 3)} × ${ColligativeEngine.formatClean(molality, 3)} = ${ColligativeEngine.formatFixed(dTf, 3)} °C")
                appendLine("New Tf = ${ColligativeEngine.formatFixed(solvent.tf, 2)} − ${ColligativeEngine.formatFixed(dTf, 3)} = ${ColligativeEngine.formatFixed(newTfVal, 3)} °C")
                appendLine("ΔTb = i · Kb · m = ${ColligativeEngine.formatClean(iFactor, 2)} × ${ColligativeEngine.formatFixed(solvent.kb, 3)} × ${ColligativeEngine.formatClean(molality, 3)} = ${ColligativeEngine.formatFixed(dTb, 3)} °C")
                append("New Tb = ${ColligativeEngine.formatFixed(solvent.tb, 2)} + ${ColligativeEngine.formatFixed(dTb, 3)} = ${ColligativeEngine.formatFixed(newTbVal, 3)} °C")
            }

            _uiState.update {
                it.copy(
                    deltaTf = dTf,
                    newTf = newTfVal,
                    deltaTb = dTb,
                    newTb = newTbVal,
                    fbExplanation = expl
                )
            }
        } else {
            val mSoluteG = ColligativeEngine.parseDouble(state.soluteMassGramsText)
            val mSolventG = ColligativeEngine.parseDouble(state.solventMassGramsText)
            val deltaT = ColligativeEngine.parseDouble(state.measuredDeltaTText)
            val iFactor = if (state.mwIFactorText.isBlank()) 1.0 else ColligativeEngine.parseDouble(state.mwIFactorText)

            if (mSoluteG == null || mSolventG == null || deltaT == null || iFactor == null ||
                mSoluteG <= 0.0 || mSolventG <= 0.0 || deltaT <= 0.0 || iFactor <= 0.0
            ) {
                _uiState.update {
                    it.copy(
                        solvedMw = null,
                        fbExplanation = "Enter positive solute mass, solvent mass, |ΔT|, and i factor."
                    )
                }
                return
            }

            val kConst = if (state.isFreezingForMw) solvent.kf else solvent.kb
            val mSolventKg = mSolventG / 1000.0
            val mw = (iFactor * kConst * mSoluteG) / (deltaT * mSolventKg)

            val propName = if (state.isFreezingForMw) {
                "Freezing Depression (Kf = ${ColligativeEngine.formatFixed(solvent.kf, 3)})"
            } else {
                "Boiling Elevation (Kb = ${ColligativeEngine.formatFixed(solvent.kb, 3)})"
            }
            val expl = buildString {
                appendLine("Solvent: ${solvent.name}")
                appendLine("Method: $propName")
                appendLine("Mw = (i · K · m_solute) / (|ΔT| · m_solvent_kg)")
                appendLine("i = ${ColligativeEngine.formatClean(iFactor, 2)}, m_solute = ${ColligativeEngine.formatClean(mSoluteG, 3)} g, m_solvent = ${ColligativeEngine.formatFixed(mSolventKg, 4)} kg")
                append("Mw = (${ColligativeEngine.formatClean(iFactor, 2)} × ${ColligativeEngine.formatFixed(kConst, 3)} × ${ColligativeEngine.formatClean(mSoluteG, 3)}) / (${ColligativeEngine.formatClean(deltaT, 4)} × ${ColligativeEngine.formatFixed(mSolventKg, 4)}) = ${ColligativeEngine.formatFixed(mw, 2)} g/mol")
            }

            _uiState.update {
                it.copy(
                    solvedMw = mw,
                    fbExplanation = expl
                )
            }
        }
    }

    // --- TAB 3: RAOULT'S LAW ---

    fun setRaoultMode(mode: Int) {
        _uiState.update { it.copy(raoultMode = mode.coerceIn(0, 1)) }
        recalculateRaoult()
        persist()
    }

    fun setRaoultPressureUnit(targetUnit: ColligativePressureUnit) {
        val current = _uiState.value
        if (current.raoultPressureUnit == targetUnit) return

        val decimals = when (targetUnit) {
            ColligativePressureUnit.MMHG -> 2
            ColligativePressureUnit.KPA -> 2
            ColligativePressureUnit.ATM, ColligativePressureUnit.BAR -> 4
        }
        val convert: (String) -> String = { raw ->
            ColligativeEngine.parseDouble(raw)?.let { v ->
                val mmHg = current.raoultPressureUnit.toMmHg(v)
                ColligativeEngine.formatClean(targetUnit.fromMmHg(mmHg), decimals)
            } ?: raw
        }

        _uiState.update {
            it.copy(
                raoultPressureUnit = targetUnit,
                pureVaporPressureText = convert(it.pureVaporPressureText),
                pA0Text = convert(it.pA0Text),
                pB0Text = convert(it.pB0Text)
            )
        }
        recalculateRaoult()
        persist()
    }

    fun setBinaryPresetTargetIsA(isA: Boolean) {
        _uiState.update { it.copy(binaryPresetTargetIsA = isA) }
    }

    fun applyVaporPressurePreset(preset: VaporPressurePreset) {
        val current = _uiState.value
        val decimals = when (current.raoultPressureUnit) {
            ColligativePressureUnit.MMHG -> 2
            ColligativePressureUnit.KPA -> 2
            ColligativePressureUnit.ATM, ColligativePressureUnit.BAR -> 4
        }
        val converted = ColligativeEngine.formatClean(
            current.raoultPressureUnit.fromMmHg(preset.p0MmHg25C),
            decimals
        )
        _uiState.update {
            if (it.raoultMode == 0) {
                it.copy(pureVaporPressureText = converted)
            } else if (it.binaryPresetTargetIsA) {
                it.copy(pA0Text = converted)
            } else {
                it.copy(pB0Text = converted)
            }
        }
        recalculateRaoult()
        persist()
    }

    fun onPureVaporPressureChanged(text: String) {
        _uiState.update { it.copy(pureVaporPressureText = text) }
        recalculateRaoult()
        persist()
    }

    fun onSoluteMoleFractionChanged(text: String) {
        _uiState.update { it.copy(soluteMoleFractionText = text) }
        recalculateRaoult()
        persist()
    }

    fun onPA0Changed(text: String) {
        _uiState.update { it.copy(pA0Text = text) }
        recalculateRaoult()
        persist()
    }

    fun onPB0Changed(text: String) {
        _uiState.update { it.copy(pB0Text = text) }
        recalculateRaoult()
        persist()
    }

    fun onXAChanged(text: String) {
        _uiState.update { it.copy(xAText = text) }
        recalculateRaoult()
        persist()
    }

    fun onXASliderChanged(value: Float) {
        _uiState.update { it.copy(xAText = String.format(Locale.US, "%.2f", value.coerceIn(0f, 1f))) }
        recalculateRaoult()
        persist()
    }

    fun resetRaoultTab() {
        val current = _uiState.value
        val unit = current.raoultPressureUnit
        val dec = if (unit == ColligativePressureUnit.ATM || unit == ColligativePressureUnit.BAR) 4 else 2
        _uiState.update {
            it.copy(
                pureVaporPressureText = ColligativeEngine.formatClean(unit.fromMmHg(23.76), dec),
                soluteMoleFractionText = "0.05",
                pA0Text = ColligativeEngine.formatClean(unit.fromMmHg(151.0), dec),
                pB0Text = ColligativeEngine.formatClean(unit.fromMmHg(28.4), dec),
                xAText = "0.40"
            )
        }
        recalculateRaoult()
        persist()
    }

    private fun recalculateRaoult() {
        val state = _uiState.value
        val unit = state.raoultPressureUnit
        if (state.raoultMode == 0) {
            val p0 = ColligativeEngine.parseDouble(state.pureVaporPressureText)
            val xSolute = ColligativeEngine.parseDouble(state.soluteMoleFractionText)
            val res = if (p0 != null && xSolute != null) {
                ColligativeEngine.computeNonVolatileRaoult(p0, xSolute, unit)
            } else null

            _uiState.update {
                if (res == null) {
                    it.copy(
                        loweredVaporPressure = null,
                        solutionVaporPressure = null,
                        raoultExplanation = "Enter a valid non-negative P° and mole fraction χ_solute between 0.0 and 1.0."
                    )
                } else {
                    it.copy(
                        loweredVaporPressure = res.deltaP,
                        solutionVaporPressure = res.pSolution,
                        raoultExplanation = res.stepByStepMath
                    )
                }
            }
        } else {
            val pA0 = ColligativeEngine.parseDouble(state.pA0Text)
            val pB0 = ColligativeEngine.parseDouble(state.pB0Text)
            val xA = ColligativeEngine.parseDouble(state.xAText)
            val res = if (pA0 != null && pB0 != null && xA != null) {
                ColligativeEngine.computeBinaryRaoult(pA0, pB0, xA, unit)
            } else null

            _uiState.update {
                if (res == null) {
                    it.copy(
                        totalVaporPressure = null,
                        yA = null,
                        yB = null,
                        binaryResult = null,
                        raoultExplanation = "Enter non-negative pure vapor pressures and liquid mole fraction x_A between 0 and 1."
                    )
                } else {
                    it.copy(
                        totalVaporPressure = res.pTotal,
                        yA = res.yA,
                        yB = res.yB,
                        binaryResult = res,
                        raoultExplanation = res.stepByStepMath
                    )
                }
            }
        }
    }

    private fun recalculateAll() {
        recalculateOsmotic()
        recalculateFreezingBoiling()
        recalculateRaoult()
    }

    private fun persist() {
        val s = _uiState.value
        storage?.save(
            PersistedColligativeState(
                selectedTab = s.selectedTab,
                osmoticMode = s.osmoticMode,
                osmoticTempUnit = s.osmoticTempUnit,
                soluteType = s.soluteType,
                customIFactorText = s.customIFactorText,
                molarityText = s.molarityText,
                osmoticTempText = s.osmoticTempText,
                osmoticMassConcText = s.osmoticMassConcText,
                osmoticMeasuredPiText = s.osmoticMeasuredPiText,
                osmoticPiUnit = s.osmoticPiUnit,
                selectedSolventIndex = s.selectedSolventIndex,
                customSolventKfText = s.customSolventKfText,
                customSolventTfText = s.customSolventTfText,
                customSolventKbText = s.customSolventKbText,
                customSolventTbText = s.customSolventTbText,
                fbMolalityText = s.fbMolalityText,
                fbCustomIFactorText = s.fbCustomIFactorText,
                isMwSolveMode = s.isMwSolveMode,
                soluteMassGramsText = s.soluteMassGramsText,
                solventMassGramsText = s.solventMassGramsText,
                measuredDeltaTText = s.measuredDeltaTText,
                isFreezingForMw = s.isFreezingForMw,
                mwIFactorText = s.mwIFactorText,
                raoultMode = s.raoultMode,
                raoultPressureUnit = s.raoultPressureUnit,
                pureVaporPressureText = s.pureVaporPressureText,
                soluteMoleFractionText = s.soluteMoleFractionText,
                pA0Text = s.pA0Text,
                pB0Text = s.pB0Text,
                xAText = s.xAText
            )
        )
    }
}
