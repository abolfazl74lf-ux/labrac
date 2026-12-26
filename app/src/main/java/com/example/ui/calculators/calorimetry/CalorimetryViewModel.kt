package com.example.ui.calculators.calorimetry

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.ui.calculators.physical.thermal.CalorimetryToGibbsPayload
import com.example.ui.calculators.physical.thermal.ThermalKineticsBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class CalorimetryUiState(
    val session: CalorimetrySession = CalorimetrySession(),
    val coffeeCupResult: CoffeeCupResult? = null,
    val coffeeCupError: String? = null,
    val bombResult: BombResult? = null,
    val bombError: String? = null,
    val benzoicResult: BenzoicCalibrationResult? = null,
    val benzoicError: String? = null,
    val waterMixResult: WaterMixCalibrationResult? = null,
    val waterMixError: String? = null,
    val coolingResult: CoolingCurveResult? = null,
    val coolingError: String? = null,
    // Step 2: Tab 2 (Hess & Bonds)
    val hessResult: HessResult? = null,
    val hessError: String? = null,
    val bdeResult: BdeResult? = null,
    val bdeError: String? = null,
    // Step 2: Tab 3 (Safety & ΔTad)
    val safetyResult: SafetyResult? = null,
    val safetyError: String? = null,
    val statusMessage: String? = null
)

class CalorimetryViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = CalorimetryStorage(application)
    private val _uiState = MutableStateFlow(CalorimetryUiState())
    val uiState: StateFlow<CalorimetryUiState> = _uiState.asStateFlow()

    init {
        val loaded = migrateStep2Defaults(storage.loadSession())
        applySession(loaded, persist = false)
    }

    private fun migrateStep2Defaults(s: CalorimetrySession): CalorimetrySession {
        val defaultPair = HessPresets.reactantsAndProducts(HessPreset.METHANE_COMBUSTION)
        return s.copy(
            hessBondsMode = s.hessBondsMode ?: HessBondsMode.HESS_FORMATION.name,
            hessReactants = s.hessReactants ?: defaultPair.first,
            hessProducts = s.hessProducts ?: defaultPair.second,
            bdeBroken = s.bdeBroken ?: s.safeBdeBroken(),
            bdeFormed = s.bdeFormed ?: s.safeBdeFormed(),
            safetyDeltaHKjText = s.safetyDeltaHKjText ?: "-135",
            safetyMolesText = s.safetyMolesText ?: "0.5",
            safetyMolesUnit = s.safetyMolesUnit ?: MolesUnit.MOL.name,
            safetySolventPreset = s.safetySolventPreset ?: SafetySolventPreset.THF.name,
            safetyMediumMode = s.safetyMediumMode ?: SafetyMediumInputMode.VOLUME_ML.name,
            safetyVolumeMlText = s.safetyVolumeMlText ?: "500",
            safetyMassGText = s.safetyMassGText ?: "444.5",
            safetyCpText = s.safetyCpText ?: "1.72",
            safetyDensityText = s.safetyDensityText ?: "0.889",
            safetyBoilingPointCText = s.safetyBoilingPointCText ?: "66",
            safetyInitialTempCText = s.safetyInitialTempCText ?: "20",
            safetyAdditionTimeMinText = s.safetyAdditionTimeMinText ?: "30",
            safetyTargetSafeDtText = s.safetyTargetSafeDtText ?: "30"
        )
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun selectTab(tab: CalorimetryTab) = mutate { it.copy(activeTab = tab.name) }

    fun setEnergyUnit(unit: EnergyUnit) = mutate { it.copy(energyUnit = unit.name) }

    fun setLabMode(mode: LabCalorimetryMode) = mutate { it.copy(labMode = mode.name) }

    fun openSafetyTabFromLab() {
        val state = _uiState.value
        val activeDh = when (state.session.labModeEnum()) {
            LabCalorimetryMode.COFFEE_CUP -> state.coffeeCupResult?.deltaHKjPerMol
            LabCalorimetryMode.BOMB -> state.bombResult?.deltaHKjPerMol
            LabCalorimetryMode.CALIBRATE -> null
        }
        if (activeDh != null && activeDh.isFinite()) {
            val formatted = CalorimetryEngine.formatNum(activeDh, 2)
            mutate {
                it.copy(
                    safetyDeltaHKjText = formatted,
                    activeTab = CalorimetryTab.SAFETY_DTAD.name
                )
            }
            toast("Sent ΔH = $formatted kJ/mol to Safety & ΔTad")
        } else {
            mutate { it.copy(activeTab = CalorimetryTab.SAFETY_DTAD.name) }
        }
    }

    fun resetActiveLabMode() {
        val mode = _uiState.value.session.labModeEnum()
        val defaults = CalorimetrySession()
        mutate { cur ->
            when (mode) {
                LabCalorimetryMode.COFFEE_CUP -> cur.copy(
                    ccSolventPreset = defaults.ccSolventPreset,
                    ccUseVolumeDensity = false,
                    ccMassText = "",
                    ccVolumeMlText = "",
                    ccDensityText = "1.00",
                    ccCpText = "4.184",
                    ccCalConstText = "0",
                    ccTempInitText = "",
                    ccTempFinalText = "",
                    ccMolesText = ""
                )
                LabCalorimetryMode.BOMB -> cur.copy(
                    bombHeatCapText = "",
                    bombDeltaTText = "",
                    bombMassText = "",
                    bombMolarMassText = "",
                    bombDirectMolesText = "",
                    bombWireHeatText = "0",
                    bombDeltaNGasText = "0",
                    bombRefTempKText = "298.15"
                )
                LabCalorimetryMode.CALIBRATE -> cur.copy(
                    calBenzoicMassText = "",
                    calBenzoicWireJText = "0",
                    calBenzoicDeltaTText = "",
                    calColdMassText = "",
                    calColdTempText = "",
                    calHotMassText = "",
                    calHotTempText = "",
                    calFinalTempText = ""
                )
            }
        }
        toast("Cleared ${mode.shortLabel} inputs")
    }

    // ---- Mode A: Coffee-Cup ----

    fun selectSolventPreset(preset: SolventCpPreset) {
        mutate { cur ->
            cur.copy(
                ccSolventPreset = preset.name,
                ccCpText = preset.cpJPerGC?.let { CalorimetryEngine.formatNum(it, 3) } ?: cur.ccCpText
            )
        }
    }

    fun setCoffeeCupUseVolumeDensity(enabled: Boolean) = mutate { it.copy(ccUseVolumeDensity = enabled) }
    fun updateCcMass(text: String) = mutate { it.copy(ccMassText = text) }
    fun updateCcVolume(text: String) = mutate { it.copy(ccVolumeMlText = text) }
    fun updateCcDensity(text: String) = mutate { it.copy(ccDensityText = text) }
    fun updateCcCp(text: String) = mutate { it.copy(ccCpText = text, ccSolventPreset = SolventCpPreset.CUSTOM.name) }
    fun updateCcCalConst(text: String) = mutate { it.copy(ccCalConstText = text) }
    fun setCcTempUnit(unit: TempUnit) = mutate { it.copy(ccTempUnit = unit.name) }
    fun updateCcTempInit(text: String) = mutate { it.copy(ccTempInitText = text) }
    fun updateCcTempFinal(text: String) = mutate { it.copy(ccTempFinalText = text) }
    fun updateCcMoles(text: String) = mutate { it.copy(ccMolesText = text) }
    fun setCcMolesUnit(unit: MolesUnit) = mutate { it.copy(ccMolesUnit = unit.name) }

    fun loadCoffeeCupSample() {
        mutate { CalorimetrySamples.applyCoffeeCupNeutralization(it) }
        toast("Loaded HCl + NaOH Neutralization (ΔH ≈ −57.3 kJ/mol)")
    }

    // ---- Mode B: Bomb Calorimeter ----

    fun updateBombHeatCap(text: String) = mutate { it.copy(bombHeatCapText = text) }
    fun setBombHeatCapUnit(unit: HeatCapUnit) = mutate { it.copy(bombHeatCapUnit = unit.name) }
    fun updateBombDeltaT(text: String) = mutate { it.copy(bombDeltaTText = text) }
    fun setBombInputMode(mode: BombInputMode) = mutate { it.copy(bombInputMode = mode.name) }
    fun updateBombMass(text: String) = mutate { it.copy(bombMassText = text) }
    fun updateBombMolarMass(text: String) = mutate { it.copy(bombMolarMassText = text) }
    fun updateBombDirectMoles(text: String) = mutate { it.copy(bombDirectMolesText = text) }
    fun setBombDirectMolesUnit(unit: MolesUnit) = mutate { it.copy(bombDirectMolesUnit = unit.name) }
    fun updateBombWireHeat(text: String) = mutate { it.copy(bombWireHeatText = text) }
    fun updateBombDeltaNGas(text: String) = mutate { it.copy(bombDeltaNGasText = text) }
    fun updateBombRefTempK(text: String) = mutate { it.copy(bombRefTempKText = text) }

    fun loadBombSample() {
        mutate { CalorimetrySamples.applyBombSucrose(it) }
        toast("Loaded Sucrose Combustion sample")
    }

    // ---- Mode C: Calibrate C_cal ----

    fun setCalibrateSubMode(mode: CalibrateSubMode) = mutate { it.copy(calSubMode = mode.name) }
    fun updateCalBenzoicMass(text: String) = mutate { it.copy(calBenzoicMassText = text) }
    fun updateCalBenzoicWire(text: String) = mutate { it.copy(calBenzoicWireJText = text) }
    fun updateCalBenzoicDeltaT(text: String) = mutate { it.copy(calBenzoicDeltaTText = text) }
    fun updateCalColdMass(text: String) = mutate { it.copy(calColdMassText = text) }
    fun updateCalColdTemp(text: String) = mutate { it.copy(calColdTempText = text) }
    fun updateCalHotMass(text: String) = mutate { it.copy(calHotMassText = text) }
    fun updateCalHotTemp(text: String) = mutate { it.copy(calHotTempText = text) }
    fun updateCalFinalTemp(text: String) = mutate { it.copy(calFinalTempText = text) }

    fun applyBenzoicCalibrationToBomb() {
        val res = _uiState.value.benzoicResult ?: return
        val formatted = CalorimetryEngine.formatNum(res.cBombKjPerC, 3)
        mutate {
            it.copy(
                bombHeatCapText = formatted,
                bombHeatCapUnit = HeatCapUnit.KJ_PER_C.name,
                labMode = LabCalorimetryMode.BOMB.name
            )
        }
        toast("Applied C_bomb = $formatted kJ/°C to Bomb Mode")
    }

    fun applyWaterCalibrationToCoffeeCup() {
        val res = _uiState.value.waterMixResult ?: return
        if (res.isNegativeWarning) {
            toast("Warning: negative C_cal applied — verify thermometer readings")
        }
        val formatted = CalorimetryEngine.formatNum(res.cCalJPerC.coerceAtLeast(0.0), 2)
        mutate {
            it.copy(
                ccCalConstText = formatted,
                labMode = LabCalorimetryMode.COFFEE_CUP.name
            )
        }
        if (!res.isNegativeWarning) {
            toast("Applied C_cal = $formatted J/°C to Coffee-Cup Mode")
        }
    }

    // ---- Cooling-Curve ΔT Extrapolation ----

    fun updateCurveMixingTime(text: String) = mutate { it.copy(curveMixingTimeText = text) }

    fun loadSampleThermogram() {
        mutate {
            it.copy(
                curveMixingTimeText = CalorimetrySamples.SAMPLE_MIXING_TIME,
                curveRows = CalorimetrySamples.sampleThermogramRows()
            )
        }
        toast("Loaded sample cooling-curve thermogram")
    }

    fun addCurveRow() = mutate {
        it.copy(curveRows = it.safeCurveRows() + ThermogramPointRow())
    }

    fun updateCurveRow(id: String, timeText: String? = null, tempText: String? = null, skipped: Boolean? = null) = mutate { cur ->
        cur.copy(
            curveRows = cur.safeCurveRows().map { r ->
                if (r.id == id) r.copy(
                    timeText = timeText ?: r.timeText,
                    tempText = tempText ?: r.tempText,
                    skipped = skipped ?: r.skipped
                ) else r
            }
        )
    }

    fun deleteCurveRow(id: String) = mutate { cur ->
        cur.copy(curveRows = cur.safeCurveRows().filterNot { it.id == id })
    }

    fun clearCurveRows() = mutate { it.copy(curveRows = emptyList()) }

    fun importCurveCsv(raw: String): Boolean {
        val parsed = CalorimetryEngine.parseThermogramCsv(raw)
        if (parsed.isEmpty()) {
            toast("No valid (time, T) numeric pairs found")
            return false
        }
        val sorted = parsed.sortedBy { CalorimetryEngine.parseDouble(it.timeText) ?: Double.MAX_VALUE }
        mutate { it.copy(curveRows = sorted) }
        toast("Imported ${sorted.size} thermogram points")
        return true
    }

    fun applyCorrectedDeltaT() {
        val res = _uiState.value.coolingResult ?: return
        val dtStr = CalorimetryEngine.formatNum(res.deltaTCorr, 3)
        val mode = _uiState.value.session.labModeEnum()
        if (mode == LabCalorimetryMode.BOMB) {
            mutate { it.copy(bombDeltaTText = dtStr) }
            toast("Applied ΔT_corr = $dtStr °C to Bomb Calorimeter")
        } else {
            val tiStr = CalorimetryEngine.formatNum(res.tPreAtT0, 3)
            val tfStr = CalorimetryEngine.formatNum(res.tPostAtT0, 3)
            mutate { it.copy(ccTempInitText = tiStr, ccTempFinalText = tfStr) }
            toast("Applied ΔT_corr = $dtStr °C (Ti=$tiStr, Tf=$tfStr) to Coffee-Cup")
        }
    }

    // ---- Tab 2: Hess Law & Bond Enthalpies ----

    fun setHessBondsMode(mode: HessBondsMode) = mutate { it.copy(hessBondsMode = mode.name) }

    fun loadHessPreset(preset: HessPreset) {
        val (r, p) = HessPresets.reactantsAndProducts(preset)
        mutate { it.copy(hessReactants = r, hessProducts = p) }
        toast("Loaded ${preset.title}")
    }

    fun resetHessBonds() {
        if (_uiState.value.session.hessBondsModeEnum() == HessBondsMode.HESS_FORMATION) {
            mutate { it.copy(hessReactants = emptyList(), hessProducts = emptyList()) }
            toast("Cleared reaction species")
        } else {
            mutate { it.copy(bdeBroken = emptyList(), bdeFormed = emptyList()) }
            toast("Cleared bond lists")
        }
    }

    fun addHessSpecies(isProduct: Boolean, sp: ThermoSpecies, coeffText: String = "1") {
        val row = ReactionParticipantRow(
            speciesId = sp.id,
            label = sp.formula,
            phase = sp.phase,
            coeffText = coeffText,
            dHfKjMol = sp.dHfKjMol,
            sJMolK = sp.sJMolK,
            dGfKjMol = sp.dGfKjMol
        )
        mutate { cur ->
            if (isProduct) cur.copy(hessProducts = cur.safeHessProducts() + row)
            else cur.copy(hessReactants = cur.safeHessReactants() + row)
        }
    }

    fun addCustomHessSpecies(
        isProduct: Boolean,
        label: String,
        phase: String,
        dHf: Double,
        sVal: Double,
        dGf: Double
    ) {
        val row = ReactionParticipantRow(
            speciesId = "custom_${System.currentTimeMillis()}",
            label = label.trim().ifEmpty { "X" },
            phase = phase.trim().ifEmpty { "g" },
            coeffText = "1",
            dHfKjMol = dHf,
            sJMolK = sVal,
            dGfKjMol = dGf,
            isCustom = true
        )
        mutate { cur ->
            if (isProduct) cur.copy(hessProducts = cur.safeHessProducts() + row)
            else cur.copy(hessReactants = cur.safeHessReactants() + row)
        }
    }

    fun updateHessCoeff(isProduct: Boolean, rowId: String, coeffText: String) = mutate { cur ->
        if (isProduct) {
            cur.copy(hessProducts = cur.safeHessProducts().map { if (it.id == rowId) it.copy(coeffText = coeffText) else it })
        } else {
            cur.copy(hessReactants = cur.safeHessReactants().map { if (it.id == rowId) it.copy(coeffText = coeffText) else it })
        }
    }

    fun deleteHessRow(isProduct: Boolean, rowId: String) = mutate { cur ->
        if (isProduct) cur.copy(hessProducts = cur.safeHessProducts().filterNot { it.id == rowId })
        else cur.copy(hessReactants = cur.safeHessReactants().filterNot { it.id == rowId })
    }

    fun addBond(isFormed: Boolean, label: String, bdeKjMol: Double, countText: String = "1", isCustom: Boolean = false) {
        val row = BondCountRow(label = label, bdeKjMol = bdeKjMol, countText = countText, isCustom = isCustom)
        mutate { cur ->
            if (isFormed) cur.copy(bdeFormed = cur.safeBdeFormed() + row)
            else cur.copy(bdeBroken = cur.safeBdeBroken() + row)
        }
    }

    fun updateBondCount(isFormed: Boolean, rowId: String, countText: String) = mutate { cur ->
        if (isFormed) cur.copy(bdeFormed = cur.safeBdeFormed().map { if (it.id == rowId) it.copy(countText = countText) else it })
        else cur.copy(bdeBroken = cur.safeBdeBroken().map { if (it.id == rowId) it.copy(countText = countText) else it })
    }

    fun deleteBondRow(isFormed: Boolean, rowId: String) = mutate { cur ->
        if (isFormed) cur.copy(bdeFormed = cur.safeBdeFormed().filterNot { it.id == rowId })
        else cur.copy(bdeBroken = cur.safeBdeBroken().filterNot { it.id == rowId })
    }

    fun sendHessToGibbsBridge(): Boolean {
        val res = _uiState.value.hessResult ?: return false
        ThermalKineticsBridge.sendCalorimetryToGibbs(
            CalorimetryToGibbsPayload(
                deltaHKjPerMol = res.dHrKjMol,
                deltaSJPerMolK = res.dSrJMolK,
                equationLabel = res.equationSummary
            )
        )
        return true
    }

    fun sendHessOrBdeToSafety() {
        val s = _uiState.value
        val dH = if (s.session.hessBondsModeEnum() == HessBondsMode.HESS_FORMATION) {
            s.hessResult?.dHrKjMol
        } else {
            s.bdeResult?.deltaHEstKjMol
        } ?: return
        val formatted = CalorimetryEngine.formatNum(dH, 2)
        mutate {
            it.copy(
                safetyDeltaHKjText = formatted,
                activeTab = CalorimetryTab.SAFETY_DTAD.name
            )
        }
        toast("Sent ΔH = $formatted kJ/mol to Safety & ΔTad")
    }

    // ---- Tab 3: Safety & ΔTad ----

    fun applySafetyEnthalpyPreset(preset: SafetyEnthalpyPreset) {
        mutate { it.copy(safetyDeltaHKjText = CalorimetryEngine.formatNum(preset.dHKjMol, 1)) }
        toast("Loaded ${preset.label} (${CalorimetryEngine.formatSigned(preset.dHKjMol, 0)} kJ/mol)")
    }

    fun selectSafetySolvent(preset: SafetySolventPreset) {
        mutate { cur ->
            cur.copy(
                safetySolventPreset = preset.name,
                safetyCpText = preset.cpJPerGC?.let { CalorimetryEngine.formatNum(it, 3) } ?: cur.safetyCpText,
                safetyDensityText = preset.densityGPerMl?.let { CalorimetryEngine.formatNum(it, 3) } ?: cur.safetyDensityText,
                safetyBoilingPointCText = preset.boilingPointC?.let { CalorimetryEngine.formatNum(it, 1) } ?: cur.safetyBoilingPointCText
            )
        }
    }

    fun setSafetyMediumMode(mode: SafetyMediumInputMode) = mutate { it.copy(safetyMediumMode = mode.name) }
    fun updateSafetyDeltaH(text: String) = mutate { it.copy(safetyDeltaHKjText = text) }
    fun updateSafetyMoles(text: String) = mutate { it.copy(safetyMolesText = text) }
    fun setSafetyMolesUnit(unit: MolesUnit) = mutate { it.copy(safetyMolesUnit = unit.name) }
    fun updateSafetyVolume(text: String) = mutate { it.copy(safetyVolumeMlText = text) }
    fun updateSafetyMass(text: String) = mutate { it.copy(safetyMassGText = text) }
    fun updateSafetyCp(text: String) = mutate { it.copy(safetyCpText = text, safetySolventPreset = SafetySolventPreset.CUSTOM.name) }
    fun updateSafetyDensity(text: String) = mutate { it.copy(safetyDensityText = text, safetySolventPreset = SafetySolventPreset.CUSTOM.name) }
    fun updateSafetyBoilingPoint(text: String) = mutate { it.copy(safetyBoilingPointCText = text, safetySolventPreset = SafetySolventPreset.CUSTOM.name) }
    fun updateSafetyInitialTemp(text: String) = mutate { it.copy(safetyInitialTempCText = text) }
    fun updateSafetyAdditionTime(text: String) = mutate { it.copy(safetyAdditionTimeMinText = text) }
    fun updateSafetyTargetSafeDt(text: String) = mutate { it.copy(safetyTargetSafeDtText = text) }

    fun resetSafetyTab() {
        mutate {
            it.copy(
                safetyDeltaHKjText = "-135",
                safetyMolesText = "0.5",
                safetyMolesUnit = MolesUnit.MOL.name,
                safetySolventPreset = SafetySolventPreset.THF.name,
                safetyMediumMode = SafetyMediumInputMode.VOLUME_ML.name,
                safetyVolumeMlText = "500",
                safetyMassGText = "444.5",
                safetyCpText = "1.72",
                safetyDensityText = "0.889",
                safetyBoilingPointCText = "66",
                safetyInitialTempCText = "20",
                safetyAdditionTimeMinText = "30",
                safetyTargetSafeDtText = "30"
            )
        }
        toast("Reset Safety & ΔTad defaults")
    }

    fun buildShareReport(): String = CalorimetryThermochemEngine.buildShareReport(_uiState.value)

    private fun toast(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    private fun mutate(transform: (CalorimetrySession) -> CalorimetrySession) {
        val updated = transform(_uiState.value.session)
        applySession(updated, persist = true)
    }

    private fun applySession(session: CalorimetrySession, persist: Boolean) {
        if (persist) storage.saveSession(session)
        val (cc, ccErr) = CalorimetryEngine.computeCoffeeCup(session)
        val (bomb, bombErr) = CalorimetryEngine.computeBomb(session)
        val (benz, benzErr) = CalorimetryEngine.computeBenzoicAcidCalibration(session)
        val (water, waterErr) = CalorimetryEngine.computeHotColdWaterCalibration(session)
        val (curve, curveErr) = CalorimetryEngine.computeCoolingCurveCorrection(
            session.safeCurveRows(),
            session.curveMixingTimeText
        )
        val (hess, hessErr) = CalorimetryThermochemEngine.computeHess(
            session.safeHessReactants(),
            session.safeHessProducts()
        )
        val (bde, bdeErr) = CalorimetryThermochemEngine.computeBde(
            session.safeBdeBroken(),
            session.safeBdeFormed()
        )
        val (safety, safetyErr) = CalorimetryThermochemEngine.computeSafety(session)

        _uiState.update {
            it.copy(
                session = session,
                coffeeCupResult = cc,
                coffeeCupError = ccErr,
                bombResult = bomb,
                bombError = bombErr,
                benzoicResult = benz,
                benzoicError = benzErr,
                waterMixResult = water,
                waterMixError = waterErr,
                coolingResult = curve,
                coolingError = curveErr,
                hessResult = hess,
                hessError = hessErr,
                bdeResult = bde,
                bdeError = bdeErr,
                safetyResult = safety,
                safetyError = safetyErr
            )
        }
    }
}
