package com.example.ui.calculators.physical.realgas

import android.content.Context
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class RealGasesUiState(
    val selectedTab: Int = 0, // 0 = Van der Waals, 1 = Clausius-Clapeyron

    // Tab 1: Van der Waals Inputs & Outputs
    val vdwSolveMode: VdwSolveMode = VdwSolveMode.PRESSURE,
    val selectedGasIndex: Int = 0, // CO2
    val tempUnit: GasTempUnit = GasTempUnit.KELVIN,
    val volumeUnit: GasVolumeUnit = GasVolumeUnit.LITERS,
    val pressureUnit: GasPressureUnit = GasPressureUnit.BAR,
    val aConstantText: String = "3.658",
    val bConstantText: String = "0.0429",
    val molesNText: String = "1.0",
    val volumeText: String = "1.0",
    val tempText: String = "300.0",
    val pressureInputText: String = "22.4",
    val vdwResult: VdwResult? = null,
    val vdwError: String? = null,

    // Tab 2: Clausius-Clapeyron / Rotavap Inputs & Outputs
    val ccMode: CcMode = CcMode.VACUUM_BP,
    val selectedLiquidIndex: Int = 0, // Water
    val ccPressureUnit: CcPressureUnit = CcPressureUnit.MBAR,
    val ccTempUnit: GasTempUnit = GasTempUnit.CELSIUS,
    val deltaHvapText: String = "40.66", // kJ/mol
    val refP1Text: String = "1013.25",   // mbar (1 atm)
    val refT1Text: String = "100.0",     // °C
    val targetT2Text: String = "40.0",   // °C
    val targetP2Text: String = "53.3",   // mbar (~40 mmHg)
    val ccResult: CcCalcResult? = null,
    val ccError: String? = null,

    // Tab 2 Mode 3: Find ΔHvap experimental table
    val ccFitPoints: List<CcDataPoint> = ClausiusClapeyronEngine.sampleFitPoints(
        GasTempUnit.CELSIUS,
        CcPressureUnit.MBAR
    ),
    val ccFitResult: CcFitResult? = null,
    val ccFitError: String? = null
)

class RealGasesViewModel : ViewModel() {

    private var storage: RealGasesStorage? = null
    private var isInitialized = false
    private var nextPointId = 100L

    private val _uiState = MutableStateFlow(RealGasesUiState())
    val uiState: StateFlow<RealGasesUiState> = _uiState.asStateFlow()

    init {
        recalculateVdw()
        recalculateCc()
    }

    fun initialize(context: Context) {
        if (isInitialized) return
        val localStorage = RealGasesStorage.fromContext(context)
        storage = localStorage
        val saved = localStorage.load()
        if (saved != null) {
            val safeGas = saved.selectedGasIndex.coerceIn(0, COMMON_VDW_GASES.lastIndex)
            val safeLiquid = saved.selectedLiquidIndex.coerceIn(0, COMMON_LIQUIDS_CC.lastIndex)
            val pts = saved.ccFitPoints.ifEmpty {
                ClausiusClapeyronEngine.sampleFitPoints(saved.ccTempUnit, saved.ccPressureUnit)
            }
            nextPointId = (pts.maxOfOrNull { it.id } ?: 10L) + 1L
            _uiState.value = RealGasesUiState(
                selectedTab = saved.selectedTab.coerceIn(0, 1),
                vdwSolveMode = saved.vdwSolveMode,
                selectedGasIndex = safeGas,
                tempUnit = saved.tempUnit,
                volumeUnit = saved.volumeUnit,
                pressureUnit = saved.pressureUnit,
                aConstantText = saved.aConstantText,
                bConstantText = saved.bConstantText,
                molesNText = saved.molesNText,
                volumeText = saved.volumeText,
                tempText = saved.tempText,
                pressureInputText = saved.pressureInputText,
                ccMode = saved.ccMode,
                selectedLiquidIndex = safeLiquid,
                ccPressureUnit = saved.ccPressureUnit,
                ccTempUnit = saved.ccTempUnit,
                deltaHvapText = saved.deltaHvapText,
                refP1Text = saved.refP1Text,
                refT1Text = saved.refT1Text,
                targetT2Text = saved.targetT2Text,
                targetP2Text = saved.targetP2Text,
                ccFitPoints = pts
            )
            recalculateVdw()
            recalculateCc()
        }
        isInitialized = true
    }

    fun setSelectedTab(tab: Int) {
        _uiState.update { it.copy(selectedTab = tab.coerceIn(0, 1)) }
        persist()
    }

    // --- TAB 1: VAN DER WAALS ---

    fun setVdwSolveMode(mode: VdwSolveMode) {
        _uiState.update { it.copy(vdwSolveMode = mode) }
        recalculateVdw()
        persist()
    }

    fun selectGas(idx: Int) {
        val safeIdx = idx.coerceIn(0, COMMON_VDW_GASES.lastIndex)
        val gas = COMMON_VDW_GASES[safeIdx]
        _uiState.update {
            if (gas.isCustom) {
                it.copy(selectedGasIndex = safeIdx)
            } else {
                it.copy(
                    selectedGasIndex = safeIdx,
                    aConstantText = formatClean(gas.a, 4),
                    bConstantText = formatClean(gas.b, 4)
                )
            }
        }
        recalculateVdw()
        persist()
    }

    fun setTempUnit(targetUnit: GasTempUnit) {
        val s = _uiState.value
        if (s.tempUnit == targetUnit) return
        val converted = RealGasesEngine.parseDouble(s.tempText)?.let {
            formatClean(targetUnit.fromKelvin(s.tempUnit.toKelvin(it)), 2)
        } ?: s.tempText
        _uiState.update { it.copy(tempUnit = targetUnit, tempText = converted) }
        recalculateVdw()
        persist()
    }

    fun setVolumeUnit(targetUnit: GasVolumeUnit) {
        val s = _uiState.value
        if (s.volumeUnit == targetUnit) return
        val converted = RealGasesEngine.parseDouble(s.volumeText)?.let {
            formatClean(targetUnit.fromLiters(s.volumeUnit.toLiters(it)), 3)
        } ?: s.volumeText
        _uiState.update { it.copy(volumeUnit = targetUnit, volumeText = converted) }
        recalculateVdw()
        persist()
    }

    fun setPressureUnit(targetUnit: GasPressureUnit) {
        val s = _uiState.value
        if (s.pressureUnit == targetUnit) return
        val converted = RealGasesEngine.parseDouble(s.pressureInputText)?.let {
            formatClean(targetUnit.fromBar(s.pressureUnit.toBar(it)), 3)
        } ?: s.pressureInputText
        _uiState.update { it.copy(pressureUnit = targetUnit, pressureInputText = converted) }
        recalculateVdw()
        persist()
    }

    fun onAConstantChanged(text: String) {
        val customIdx = COMMON_VDW_GASES.indexOfFirst { it.isCustom }.coerceAtLeast(0)
        _uiState.update { it.copy(aConstantText = text, selectedGasIndex = customIdx) }
        recalculateVdw()
        persist()
    }

    fun onBConstantChanged(text: String) {
        val customIdx = COMMON_VDW_GASES.indexOfFirst { it.isCustom }.coerceAtLeast(0)
        _uiState.update { it.copy(bConstantText = text, selectedGasIndex = customIdx) }
        recalculateVdw()
        persist()
    }

    fun onMolesNChanged(text: String) {
        _uiState.update { it.copy(molesNText = text) }
        recalculateVdw()
        persist()
    }

    fun onVolumeChanged(text: String) {
        _uiState.update { it.copy(volumeText = text) }
        recalculateVdw()
        persist()
    }

    fun onTempChanged(text: String) {
        _uiState.update { it.copy(tempText = text) }
        recalculateVdw()
        persist()
    }

    fun onPressureInputChanged(text: String) {
        _uiState.update { it.copy(pressureInputText = text) }
        recalculateVdw()
        persist()
    }

    fun resetVdwTab() {
        _uiState.update {
            it.copy(
                vdwSolveMode = VdwSolveMode.PRESSURE,
                selectedGasIndex = 0, // CO2
                tempUnit = GasTempUnit.KELVIN,
                volumeUnit = GasVolumeUnit.LITERS,
                pressureUnit = GasPressureUnit.BAR,
                aConstantText = "3.658",
                bConstantText = "0.0429",
                molesNText = "1.0",
                volumeText = "1.0",
                tempText = "300.0",
                pressureInputText = "22.4"
            )
        }
        recalculateVdw()
        persist()
    }

    private fun recalculateVdw() {
        val s = _uiState.value
        val gas = COMMON_VDW_GASES.getOrNull(s.selectedGasIndex)
        val a = RealGasesEngine.parseDouble(s.aConstantText)
        val b = RealGasesEngine.parseDouble(s.bConstantText)
        val vL = RealGasesEngine.parseDouble(s.volumeText)?.let { s.volumeUnit.toLiters(it) }
        val tK = RealGasesEngine.parseDouble(s.tempText)?.let { s.tempUnit.toKelvin(it) }

        if (a == null || b == null || vL == null || tK == null) {
            _uiState.update {
                it.copy(
                    vdwResult = null,
                    vdwError = "Enter valid numeric values for constants, volume, and temperature."
                )
            }
            return
        }

        val (res, err) = when (s.vdwSolveMode) {
            VdwSolveMode.PRESSURE -> {
                val n = RealGasesEngine.parseDouble(s.molesNText)
                if (n == null) null to "Enter a valid positive number of moles (n)."
                else RealGasesEngine.solvePressure(gas, a, b, n, vL, tK)
            }
            VdwSolveMode.MOLES -> {
                val pBar = RealGasesEngine.parseDouble(s.pressureInputText)?.let { s.pressureUnit.toBar(it) }
                if (pBar == null) null to "Enter a valid positive measured pressure (P)."
                else RealGasesEngine.solveMoles(gas, a, b, pBar, vL, tK)
            }
        }

        _uiState.update { it.copy(vdwResult = res, vdwError = err) }
    }

    // --- TAB 2: CLAUSIUS-CLAPEYRON & ROTAVAP ---

    fun setCcMode(mode: CcMode) {
        _uiState.update { it.copy(ccMode = mode) }
        recalculateCc()
        persist()
    }

    fun setCcPressureUnit(targetUnit: CcPressureUnit) {
        val s = _uiState.value
        if (s.ccPressureUnit == targetUnit) return
        val convP1 = RealGasesEngine.parseDouble(s.refP1Text)?.let {
            formatClean(targetUnit.fromMbar(s.ccPressureUnit.toMbar(it)), if (targetUnit == CcPressureUnit.ATM) 4 else 2)
        } ?: s.refP1Text
        val convP2 = RealGasesEngine.parseDouble(s.targetP2Text)?.let {
            formatClean(targetUnit.fromMbar(s.ccPressureUnit.toMbar(it)), if (targetUnit == CcPressureUnit.ATM) 4 else 2)
        } ?: s.targetP2Text
        val convPts = s.ccFitPoints.map { pt ->
            val pNew = RealGasesEngine.parseDouble(pt.pressureText)?.let {
                formatClean(targetUnit.fromMbar(s.ccPressureUnit.toMbar(it)), if (targetUnit == CcPressureUnit.ATM) 4 else 2)
            } ?: pt.pressureText
            pt.copy(pressureText = pNew)
        }
        _uiState.update {
            it.copy(
                ccPressureUnit = targetUnit,
                refP1Text = convP1,
                targetP2Text = convP2,
                ccFitPoints = convPts
            )
        }
        recalculateCc()
        persist()
    }

    fun setCcTempUnit(targetUnit: GasTempUnit) {
        val s = _uiState.value
        if (s.ccTempUnit == targetUnit) return
        val convT1 = RealGasesEngine.parseDouble(s.refT1Text)?.let {
            formatClean(targetUnit.fromKelvin(s.ccTempUnit.toKelvin(it)), 2)
        } ?: s.refT1Text
        val convT2 = RealGasesEngine.parseDouble(s.targetT2Text)?.let {
            formatClean(targetUnit.fromKelvin(s.ccTempUnit.toKelvin(it)), 2)
        } ?: s.targetT2Text
        val convPts = s.ccFitPoints.map { pt ->
            val tNew = RealGasesEngine.parseDouble(pt.tempText)?.let {
                formatClean(targetUnit.fromKelvin(s.ccTempUnit.toKelvin(it)), 2)
            } ?: pt.tempText
            pt.copy(tempText = tNew)
        }
        _uiState.update {
            it.copy(
                ccTempUnit = targetUnit,
                refT1Text = convT1,
                targetT2Text = convT2,
                ccFitPoints = convPts
            )
        }
        recalculateCc()
        persist()
    }

    fun selectLiquid(idx: Int) {
        val safeIdx = idx.coerceIn(0, COMMON_LIQUIDS_CC.lastIndex)
        val liquid = COMMON_LIQUIDS_CC[safeIdx]
        val s = _uiState.value
        if (liquid.isCustom) {
            _uiState.update { it.copy(selectedLiquidIndex = safeIdx) }
        } else {
            val stdP1 = formatClean(s.ccPressureUnit.fromMbar(CC_STANDARD_ATM_MBAR), if (s.ccPressureUnit == CcPressureUnit.ATM) 4 else 2)
            val stdT1 = formatClean(s.ccTempUnit.fromKelvin(liquid.normalTbC + 273.15), 2)
            _uiState.update {
                it.copy(
                    selectedLiquidIndex = safeIdx,
                    deltaHvapText = formatClean(liquid.deltaHvapKj, 2),
                    refP1Text = stdP1,
                    refT1Text = stdT1
                )
            }
        }
        recalculateCc()
        persist()
    }

    fun onDeltaHvapChanged(text: String) {
        val customIdx = COMMON_LIQUIDS_CC.indexOfFirst { it.isCustom }.coerceAtLeast(0)
        _uiState.update { it.copy(deltaHvapText = text, selectedLiquidIndex = customIdx) }
        recalculateCc()
        persist()
    }

    fun onRefP1Changed(text: String) {
        _uiState.update { it.copy(refP1Text = text) }
        recalculateCc()
        persist()
    }

    fun onRefT1Changed(text: String) {
        _uiState.update { it.copy(refT1Text = text) }
        recalculateCc()
        persist()
    }

    fun onTargetT2Changed(text: String) {
        _uiState.update { it.copy(targetT2Text = text) }
        recalculateCc()
        persist()
    }

    fun onTargetP2Changed(text: String) {
        _uiState.update { it.copy(targetP2Text = text) }
        recalculateCc()
        persist()
    }

    fun addCcFitPoint() {
        val id = nextPointId++
        _uiState.update { it.copy(ccFitPoints = it.ccFitPoints + CcDataPoint(id, "", "")) }
        recalculateCc()
        persist()
    }

    fun updateCcFitPoint(id: Long, tempText: String, pressureText: String) {
        _uiState.update { s ->
            s.copy(ccFitPoints = s.ccFitPoints.map { if (it.id == id) it.copy(tempText = tempText, pressureText = pressureText) else it })
        }
        recalculateCc()
        persist()
    }

    fun deleteCcFitPoint(id: Long) {
        _uiState.update { s ->
            if (s.ccFitPoints.size <= 2) s else s.copy(ccFitPoints = s.ccFitPoints.filterNot { it.id == id })
        }
        recalculateCc()
        persist()
    }

    fun loadSampleCcFitPoints() {
        val s = _uiState.value
        val sample = ClausiusClapeyronEngine.sampleFitPoints(s.ccTempUnit, s.ccPressureUnit)
        nextPointId = (sample.maxOfOrNull { it.id } ?: 10L) + 1L
        _uiState.update { it.copy(ccFitPoints = sample) }
        recalculateCc()
        persist()
    }

    fun resetCcTab() {
        val sample = ClausiusClapeyronEngine.sampleFitPoints(GasTempUnit.CELSIUS, CcPressureUnit.MBAR)
        nextPointId = (sample.maxOfOrNull { it.id } ?: 10L) + 1L
        _uiState.update {
            it.copy(
                ccMode = CcMode.VACUUM_BP,
                selectedLiquidIndex = 0,
                ccPressureUnit = CcPressureUnit.MBAR,
                ccTempUnit = GasTempUnit.CELSIUS,
                deltaHvapText = "40.66",
                refP1Text = "1013.25",
                refT1Text = "100.0",
                targetT2Text = "40.0",
                targetP2Text = "53.3",
                ccFitPoints = sample
            )
        }
        recalculateCc()
        persist()
    }

    private fun recalculateCc() {
        val s = _uiState.value
        when (s.ccMode) {
            CcMode.VACUUM_BP -> {
                val dH = RealGasesEngine.parseDouble(s.deltaHvapText)
                val p1 = RealGasesEngine.parseDouble(s.refP1Text)?.let { s.ccPressureUnit.toMbar(it) }
                val t1 = RealGasesEngine.parseDouble(s.refT1Text)?.let { s.ccTempUnit.toKelvin(it) }
                val p2 = RealGasesEngine.parseDouble(s.targetP2Text)?.let { s.ccPressureUnit.toMbar(it) }
                if (dH == null || p1 == null || t1 == null || p2 == null) {
                    _uiState.update { it.copy(ccResult = null, ccError = "Enter valid ΔHvap, P₁, T₁, and vacuum pressure P₂.") }
                } else {
                    val (res, err) = ClausiusClapeyronEngine.solveVacuumBoilingPoint(dH, p1, t1, p2)
                    _uiState.update { it.copy(ccResult = res, ccError = err) }
                }
            }
            CcMode.TARGET_VACUUM -> {
                val dH = RealGasesEngine.parseDouble(s.deltaHvapText)
                val p1 = RealGasesEngine.parseDouble(s.refP1Text)?.let { s.ccPressureUnit.toMbar(it) }
                val t1 = RealGasesEngine.parseDouble(s.refT1Text)?.let { s.ccTempUnit.toKelvin(it) }
                val t2 = RealGasesEngine.parseDouble(s.targetT2Text)?.let { s.ccTempUnit.toKelvin(it) }
                if (dH == null || p1 == null || t1 == null || t2 == null) {
                    _uiState.update { it.copy(ccResult = null, ccError = "Enter valid ΔHvap, P₁, T₁, and desired temperature T₂.") }
                } else {
                    val (res, err) = ClausiusClapeyronEngine.solveTargetVacuum(dH, p1, t1, t2)
                    _uiState.update { it.copy(ccResult = res, ccError = err) }
                }
            }
            CcMode.FIT_DHVAP -> {
                val parsed = s.ccFitPoints.mapNotNull { pt ->
                    val t = RealGasesEngine.parseDouble(pt.tempText)?.let { s.ccTempUnit.toKelvin(it) }
                    val p = RealGasesEngine.parseDouble(pt.pressureText)?.let { s.ccPressureUnit.toMbar(it) }
                    if (t != null && p != null) t to p else null
                }
                val (fit, err) = ClausiusClapeyronEngine.fitEnthalpyOfVaporization(parsed)
                _uiState.update { it.copy(ccFitResult = fit, ccFitError = err) }
            }
        }
    }

    // --- SHARE EXPORT ---

    fun buildShareSummary(): String {
        val s = _uiState.value
        val f = RealGasesEngine::formatFixed
        return if (s.selectedTab == 0) {
            val gas = COMMON_VDW_GASES.getOrElse(s.selectedGasIndex) { COMMON_VDW_GASES[0] }
            val r = s.vdwResult ?: return "Real Gases & Phase Equilibria — Van der Waals Eq (no valid result)"
            buildString {
                appendLine("Real Gases — Van der Waals (${gas.formula})")
                appendLine("a = ${f(r.a, 4)} bar·L²/mol² | b = ${f(r.b, 4)} L/mol")
                appendLine("V = ${f(r.vLiters, 4)} L | T = ${f(r.tKelvin, 2)} K")
                if (r.mode == VdwSolveMode.PRESSURE) {
                    appendLine("Real P = ${f(r.pRealBar, 3)} bar (${f(GasPressureUnit.ATM.fromBar(r.pRealBar), 3)} atm, ${f(GasPressureUnit.PSI.fromBar(r.pRealBar), 1)} psi)")
                    appendLine("Ideal P = ${f(r.pIdealBar, 3)} bar | Dev = ${String.format(Locale.US, "%+.2f%%", r.percentDeviation)}")
                } else {
                    appendLine("Real n = ${f(r.nMol, 4)} mol" + (r.gasMassGrams?.let { " (${f(it, 2)} g)" } ?: ""))
                    appendLine("Ideal n = ${f(r.nIdealMol, 4)} mol | P = ${f(r.pRealBar, 3)} bar")
                }
                append("Z = ${f(r.compressibilityZ, 3)} | Phase: ${r.phaseBadge.label}")
            }
        } else {
            val solvent = COMMON_LIQUIDS_CC.getOrElse(s.selectedLiquidIndex) { COMMON_LIQUIDS_CC[0] }
            if (s.ccMode == CcMode.FIT_DHVAP) {
                val fit = s.ccFitResult ?: return "Clausius-Clapeyron ΔHvap Fit (no valid result)"
                buildString {
                    appendLine("Clausius-Clapeyron — Experimental ΔHvap Fit")
                    appendLine("Points fitted: N = ${fit.points.size}")
                    appendLine("ΔHvap = ${f(fit.deltaHvapKj, 2)} kJ/mol (${f(fit.deltaHvapKcal, 2)} kcal/mol)")
                    appendLine("R² = ${f(fit.rSquared, 5)}")
                    fit.predictedNormalBpC?.let { append("Est. Normal BP (1 atm): ${f(it, 1)} °C") }
                }.trimEnd()
            } else {
                val r = s.ccResult ?: return "Clausius-Clapeyron / Rotavap Setup (no valid result)"
                val t2C = r.t2K - 273.15
                buildString {
                    appendLine("Rotavap & Vacuum Distillation — ${solvent.name}")
                    appendLine("ΔHvap = ${f(r.deltaHvapKj, 2)} kJ/mol | Ref: ${f(r.t1K - 273.15, 1)} °C @ ${f(r.p1Mbar, 1)} mbar")
                    appendLine("Vacuum P₂ = ${f(r.p2Mbar, 1)} mbar (${f(CcPressureUnit.MMHG.fromMbar(r.p2Mbar), 1)} mmHg, ${f(CcPressureUnit.KPA.fromMbar(r.p2Mbar), 2)} kPa)")
                    appendLine("Reduced BP T₂ = ${f(t2C, 1)} °C (${f(r.t2K, 1)} K) | ΔT = ${f(r.deltaTempC, 1)} °C")
                    appendLine("Rotavap Delta-20 Rule:")
                    appendLine("• Water Bath: ${f(r.rotavapGuide.bathTempC, 0)} °C")
                    appendLine("• Vapor Temp: ${f(r.rotavapGuide.vaporTempC, 0)} °C")
                    append("• Condenser: ≤ ${f(r.rotavapGuide.condenserTempC, 0)} °C" + if (r.rotavapGuide.needsSubzeroChiller) " (chiller/glycol needed)" else "")
                }
            }
        }
    }

    private fun persist() {
        val s = _uiState.value
        storage?.save(
            PersistedRealGasesState(
                selectedTab = s.selectedTab,
                vdwSolveMode = s.vdwSolveMode,
                selectedGasIndex = s.selectedGasIndex,
                tempUnit = s.tempUnit,
                volumeUnit = s.volumeUnit,
                pressureUnit = s.pressureUnit,
                aConstantText = s.aConstantText,
                bConstantText = s.bConstantText,
                molesNText = s.molesNText,
                volumeText = s.volumeText,
                tempText = s.tempText,
                pressureInputText = s.pressureInputText,
                ccMode = s.ccMode,
                selectedLiquidIndex = s.selectedLiquidIndex,
                ccPressureUnit = s.ccPressureUnit,
                ccTempUnit = s.ccTempUnit,
                deltaHvapText = s.deltaHvapText,
                refP1Text = s.refP1Text,
                refT1Text = s.refT1Text,
                targetT2Text = s.targetT2Text,
                targetP2Text = s.targetP2Text,
                ccFitPoints = s.ccFitPoints
            )
        )
    }

    private fun formatClean(value: Double, decimals: Int): String {
        val str = String.format(Locale.US, "%.${decimals}f", value)
        return if (str.contains('.')) str.trimEnd('0').trimEnd('.') else str
    }
}
