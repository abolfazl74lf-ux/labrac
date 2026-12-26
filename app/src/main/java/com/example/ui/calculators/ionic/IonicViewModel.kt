package com.example.ui.calculators.ionic

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

data class IonicUiState(
    val session: IonicSession = IonicSession(),
    val result: IonicCalculationResult = IonicEngine.calculate(
        entries = IonicCatalog.defaultEntries(),
        temperatureText = "25.0",
        tempUnit = TempUnit.CELSIUS,
        modelMode = ActivityModelMode.AUTO
    ),
    val kspSolubilityResult: KspSolubilityResult = IonicKspEngine.computeSolubilityResult(
        IonicSession(kspSaltId = "baso4"),
        IonicEngine.computeConstants(25.0, TempUnit.CELSIUS)
    ),
    val kspPrecipitationResult: KspPrecipitationResult = IonicKspEngine.computePrecipitationResult(
        IonicSession(kspSaltId = "baso4"),
        IonicEngine.computeConstants(25.0, TempUnit.CELSIUS)
    ),
    val cellCalResult: CellCalResult = IonicConductivityEngine.computeCellCalibration(IonicSession()),
    val molarCondResult: MolarCondResult = IonicConductivityEngine.computeMolarConductivity(IonicSession()),
    val kohlrauschFitResult: KohlrauschFitResult = IonicConductivityEngine.fitKohlrausch(
        IonicSession(condKohlrauschRows = IonicConductivityCatalog.sampleStrongKcl)
    ),
    val statusMessage: String? = null
)

class IonicViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = IonicStorage(application)

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<IonicUiState> = _uiState.asStateFlow()

    private fun migrateStep2Defaults(session: IonicSession): IonicSession {
        return session.copy(
            entries = session.safeEntries(),
            kspSubMode = session.kspSubMode ?: KspSubMode.SOLUBILITY.name,
            kspSaltId = session.kspSaltId ?: "baso4",
            kspCustomName = session.kspCustomName ?: "Custom Salt",
            kspCustomKsp = session.kspCustomKsp ?: "1.77e-10",
            kspCustomA = session.kspCustomA ?: "1",
            kspCustomB = session.kspCustomB ?: "1",
            kspCustomZPlus = session.kspCustomZPlus ?: "1",
            kspCustomZMinus = session.kspCustomZMinus ?: "-1",
            kspCustomMw = session.kspCustomMw ?: "100.0",
            kspCommonType = session.kspCommonType ?: CommonIonType.NONE.name,
            kspCommonConc = session.kspCommonConc ?: "0",
            kspCommonUnit = session.kspCommonUnit ?: ConcUnit.MM.name,
            kspBgIonicStrength = session.kspBgIonicStrength ?: "0.154",
            kspSyncedFromTab1 = session.kspSyncedFromTab1 ?: false,
            kspPrecipCation = session.kspPrecipCation ?: "0.05",
            kspPrecipCationUnit = session.kspPrecipCationUnit ?: ConcUnit.MM.name,
            kspPrecipAnion = session.kspPrecipAnion ?: "0.05",
            kspPrecipAnionUnit = session.kspPrecipAnionUnit ?: ConcUnit.MM.name,
            condSubMode = session.condSubMode ?: CondSubMode.MOLAR_CELL_CAL.name,
            condCalExpanded = session.condCalExpanded ?: false,
            condCalStdId = session.condCalStdId ?: "kcl_001",
            condCalTemp = session.condCalTemp ?: "25.0",
            condCalInputType = session.condCalInputType ?: CellCalInputType.CONDUCTANCE_US.name,
            condCalReading = session.condCalReading ?: "",
            condKappaText = session.condKappaText ?: "160",
            condKappaUnit = session.condKappaUnit ?: CondUnit.US_CM.name,
            condBlankText = session.condBlankText ?: "1.5",
            condConcText = session.condConcText ?: "10",
            condConcUnit = session.condConcUnit ?: ConcUnit.MM.name,
            condElectrolyteId = session.condElectrolyteId ?: "ch3cooh",
            condCustomLambda0 = session.condCustomLambda0 ?: "390.5",
            condKohlrauschType = session.condKohlrauschType ?: KohlrauschType.STRONG.name,
            condKohlrauschInputMode = session.condKohlrauschInputMode ?: KohlrauschInputMode.LAMBDA_M.name,
            condWeakPlotMode = session.condWeakPlotMode ?: WeakPlotMode.CURVED_LAMBDA_SQRT_C.name,
            condKohlrauschRows = if (session.condKohlrauschRows.isNullOrEmpty()) {
                IonicConductivityCatalog.sampleStrongKcl
            } else {
                session.condKohlrauschRows
            }
        )
    }

    private fun computeState(session: IonicSession, message: String? = null): IonicUiState {
        val calc = IonicEngine.calculate(
            entries = session.safeEntries(),
            temperatureText = session.temperatureText,
            tempUnit = session.tempUnitEnum(),
            modelMode = session.modelModeEnum()
        )
        return IonicUiState(
            session = session,
            result = calc,
            kspSolubilityResult = IonicKspEngine.computeSolubilityResult(session, calc.constants),
            kspPrecipitationResult = IonicKspEngine.computePrecipitationResult(session, calc.constants),
            cellCalResult = IonicConductivityEngine.computeCellCalibration(session),
            molarCondResult = IonicConductivityEngine.computeMolarConductivity(session),
            kohlrauschFitResult = IonicConductivityEngine.fitKohlrausch(session),
            statusMessage = message
        )
    }

    private fun buildInitialState(): IonicUiState {
        val loaded = migrateStep2Defaults(storage.loadSession())
        return computeState(loaded)
    }

    private fun commitSession(
        message: String? = null,
        transform: (IonicSession) -> IonicSession
    ) {
        val next = migrateStep2Defaults(transform(_uiState.value.session))
        storage.saveSession(next)
        _uiState.update { computeState(next, message) }
    }

    // ---- Tab Navigation & Global ----
    fun selectTab(tab: IonicTab) {
        commitSession { it.copy(activeTab = tab.name) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun buildShareReport(): String = IonicConductivityEngine.buildShareReport(_uiState.value)

    // ---- Tab 1 Actions (preserved intact) ----
    fun updateTemperature(value: String) {
        commitSession { it.copy(temperatureText = value) }
    }

    fun selectTempUnit(targetUnit: TempUnit) {
        val current = _uiState.value.session
        if (current.tempUnitEnum() == targetUnit) return
        val parsed = current.temperatureText.trim().replace(',', '.').toDoubleOrNull()
        val convertedText = if (parsed != null && parsed.isFinite()) {
            val nextVal = when (targetUnit) {
                TempUnit.KELVIN -> parsed + 273.15
                TempUnit.CELSIUS -> parsed - 273.15
            }
            IonicEngine.formatNumber(nextVal, 2)
        } else {
            if (targetUnit == TempUnit.CELSIUS) "25.0" else "298.15"
        }
        commitSession { it.copy(temperatureText = convertedText, tempUnit = targetUnit.name) }
    }

    fun selectGlobalUnit(unit: ConcUnit) {
        commitSession(message = "Switched concentration units to ${unit.label}") { session ->
            val updatedEntries = session.safeEntries().map { entry ->
                if (entry.unitEnum() == unit) entry
                else {
                    val raw = entry.concentrationText.trim().replace(',', '.').toDoubleOrNull()
                    val newText = if (raw != null && raw.isFinite()) {
                        val molar = raw * entry.unitEnum().toMolarFactor
                        val converted = molar / unit.toMolarFactor
                        if (unit == ConcUnit.MM) {
                            IonicEngine.formatNumber(converted, if (converted >= 10.0) 2 else 3)
                        } else {
                            IonicEngine.formatNumber(converted, 4)
                        }
                    } else entry.concentrationText
                    entry.copy(unit = unit.name, concentrationText = newText)
                }
            }
            session.copy(globalUnit = unit.name, entries = updatedEntries)
        }
    }

    fun selectModelMode(mode: ActivityModelMode) {
        commitSession { it.copy(modelMode = mode.name) }
    }

    fun selectChartCharge(absCharge: Int) {
        commitSession { it.copy(chartChargeAbs = absCharge.coerceIn(1, 3)) }
    }

    fun toggleEquationsExpanded() {
        commitSession { it.copy(equationsExpanded = !it.equationsExpanded) }
    }

    fun loadPreset(preset: ElectrolytePreset) {
        val uniqueEntries = preset.entries.map {
            it.copy(id = "entry_${UUID.randomUUID().toString().take(8)}")
        }
        commitSession(message = "Loaded ${preset.chipLabel}") { session ->
            session.copy(
                entries = uniqueEntries,
                globalUnit = uniqueEntries.firstOrNull()?.unit ?: session.globalUnit
            )
        }
    }

    fun addElectrolyte(electrolyte: ElectrolyteDefinition) {
        val unit = _uiState.value.session.globalUnitEnum()
        val defaultConc = if (unit == ConcUnit.MM) "10" else "0.01"
        val newEntry = SolutionEntry(
            id = "entry_${UUID.randomUUID().toString().take(8)}",
            isCustomIon = false,
            electrolyteId = electrolyte.id,
            displayLabel = electrolyte.formula,
            concentrationText = defaultConc,
            unit = unit.name
        )
        commitSession(message = "Added ${electrolyte.formula}") { session ->
            session.copy(entries = session.safeEntries() + newEntry)
        }
    }

    fun addCustomIon(
        symbol: String,
        charge: Int,
        concentrationText: String,
        unit: ConcUnit,
        kiellandPmText: String
    ) {
        val cleanSymbol = symbol.trim().ifEmpty { "X" }
        val cleanCharge = charge.coerceIn(-4, 4)
        val cleanA0 = kiellandPmText.trim().ifEmpty { "450" }
        val cleanConc = concentrationText.trim().ifEmpty { if (unit == ConcUnit.MM) "10" else "0.01" }
        val newEntry = SolutionEntry(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            isCustomIon = true,
            displayLabel = cleanSymbol,
            concentrationText = cleanConc,
            unit = unit.name,
            customSymbol = cleanSymbol,
            customCharge = cleanCharge,
            customKiellandPm = cleanA0
        )
        commitSession(message = "Added custom ion $cleanSymbol") { session ->
            session.copy(entries = session.safeEntries() + newEntry)
        }
    }

    fun updateEntryConcentration(entryId: String, text: String) {
        commitSession { session ->
            session.copy(
                entries = session.safeEntries().map {
                    if (it.id == entryId) it.copy(concentrationText = text) else it
                }
            )
        }
    }

    fun toggleEntryUnit(entryId: String) {
        commitSession { session ->
            session.copy(
                entries = session.safeEntries().map { entry ->
                    if (entry.id != entryId) entry
                    else {
                        val target = if (entry.unitEnum() == ConcUnit.MM) ConcUnit.M else ConcUnit.MM
                        val raw = entry.concentrationText.trim().replace(',', '.').toDoubleOrNull()
                        val convertedText = if (raw != null && raw.isFinite()) {
                            val molar = raw * entry.unitEnum().toMolarFactor
                            val v = molar / target.toMolarFactor
                            if (target == ConcUnit.MM) IonicEngine.formatNumber(v, if (v >= 10.0) 1 else 2)
                            else IonicEngine.formatNumber(v, 4)
                        } else entry.concentrationText
                        entry.copy(unit = target.name, concentrationText = convertedText)
                    }
                }
            )
        }
    }

    fun removeEntry(entryId: String) {
        commitSession { session ->
            session.copy(entries = session.safeEntries().filterNot { it.id == entryId })
        }
    }

    fun resetTab1() {
        commitSession(message = "Reset to 0.154 M NaCl at 25 °C") { session ->
            session.copy(
                temperatureText = "25.0",
                tempUnit = TempUnit.CELSIUS.name,
                globalUnit = ConcUnit.M.name,
                modelMode = ActivityModelMode.AUTO.name,
                chartChargeAbs = 1,
                entries = IonicCatalog.defaultEntries()
            )
        }
    }

    fun clearAllEntries() {
        commitSession(message = "Cleared solution entries") { session ->
            session.copy(entries = emptyList())
        }
    }

    fun sendIonicStrengthToKspTab() {
        val iValue = _uiState.value.result.ionicStrengthM
        val formatted = IonicEngine.formatIonicStrengthM(iValue)
        commitSession(message = "Synced I_bg = $formatted M to Solubility & Ksp") { session ->
            session.copy(
                activeTab = IonicTab.SOLUBILITY_KSP.name,
                kspBgIonicStrength = formatted,
                kspSyncedFromTab1 = true
            )
        }
    }

    // ---- Tab 2 Actions: Solubility & Ksp ----
    fun selectKspSubMode(mode: KspSubMode) {
        commitSession { it.copy(kspSubMode = mode.name) }
    }

    fun selectKspSalt(saltId: String) {
        commitSession { it.copy(kspSaltId = saltId) }
    }

    fun updateKspCustomFields(
        name: String? = null,
        ksp: String? = null,
        a: String? = null,
        b: String? = null,
        zPlus: String? = null,
        zMinus: String? = null,
        mw: String? = null
    ) {
        commitSession { s ->
            s.copy(
                kspCustomName = name ?: s.kspCustomName,
                kspCustomKsp = ksp ?: s.kspCustomKsp,
                kspCustomA = a ?: s.kspCustomA,
                kspCustomB = b ?: s.kspCustomB,
                kspCustomZPlus = zPlus ?: s.kspCustomZPlus,
                kspCustomZMinus = zMinus ?: s.kspCustomZMinus,
                kspCustomMw = mw ?: s.kspCustomMw
            )
        }
    }

    fun selectKspCommonType(type: CommonIonType) {
        commitSession { it.copy(kspCommonType = type.name) }
    }

    fun updateKspCommonConc(text: String) {
        commitSession { it.copy(kspCommonConc = text) }
    }

    fun selectKspCommonUnit(unit: ConcUnit) {
        commitSession { it.copy(kspCommonUnit = unit.name) }
    }

    fun updateKspBgIonicStrength(text: String) {
        commitSession { it.copy(kspBgIonicStrength = text, kspSyncedFromTab1 = false) }
    }

    fun dismissKspSyncBanner() {
        commitSession { it.copy(kspSyncedFromTab1 = false) }
    }

    fun updateKspPrecipCation(text: String) {
        commitSession { it.copy(kspPrecipCation = text) }
    }

    fun selectKspPrecipCationUnit(unit: ConcUnit) {
        commitSession { it.copy(kspPrecipCationUnit = unit.name) }
    }

    fun updateKspPrecipAnion(text: String) {
        commitSession { it.copy(kspPrecipAnion = text) }
    }

    fun selectKspPrecipAnionUnit(unit: ConcUnit) {
        commitSession { it.copy(kspPrecipAnionUnit = unit.name) }
    }

    fun resetTab2() {
        commitSession(message = "Reset Solubility & Ksp") { s ->
            s.copy(
                kspSubMode = KspSubMode.SOLUBILITY.name,
                kspSaltId = "baso4",
                kspCommonType = CommonIonType.NONE.name,
                kspCommonConc = "0",
                kspCommonUnit = ConcUnit.MM.name,
                kspBgIonicStrength = "0.154",
                kspSyncedFromTab1 = false,
                kspPrecipCation = "0.05",
                kspPrecipCationUnit = ConcUnit.MM.name,
                kspPrecipAnion = "0.05",
                kspPrecipAnionUnit = ConcUnit.MM.name
            )
        }
    }

    // ---- Tab 3 Actions: Conductivity & Kohlrausch ----
    fun selectCondSubMode(mode: CondSubMode) {
        commitSession { it.copy(condSubMode = mode.name) }
    }

    fun toggleCondCalExpanded() {
        commitSession { it.copy(condCalExpanded = !(it.condCalExpanded ?: false)) }
    }

    fun selectCondCalStandard(stdId: String) {
        commitSession { it.copy(condCalStdId = stdId) }
    }

    fun updateCondCalTemp(text: String) {
        commitSession { it.copy(condCalTemp = text) }
    }

    fun selectCondCalInputType(type: CellCalInputType) {
        commitSession { it.copy(condCalInputType = type.name) }
    }

    fun updateCondCalReading(text: String) {
        commitSession { it.copy(condCalReading = text) }
    }

    fun updateCondKappa(text: String) {
        commitSession { it.copy(condKappaText = text) }
    }

    fun selectCondKappaUnit(unit: CondUnit) {
        commitSession { it.copy(condKappaUnit = unit.name) }
    }

    fun updateCondBlank(text: String) {
        commitSession { it.copy(condBlankText = text) }
    }

    fun updateCondConc(text: String) {
        commitSession { it.copy(condConcText = text) }
    }

    fun selectCondConcUnit(unit: ConcUnit) {
        commitSession { it.copy(condConcUnit = unit.name) }
    }

    fun selectCondElectrolyte(id: String) {
        commitSession { it.copy(condElectrolyteId = id) }
    }

    fun updateCondCustomLambda0(text: String) {
        commitSession { it.copy(condCustomLambda0 = text) }
    }

    fun selectCondKohlrauschType(type: KohlrauschType) {
        commitSession { it.copy(condKohlrauschType = type.name) }
    }

    fun selectCondKohlrauschInputMode(mode: KohlrauschInputMode) {
        commitSession { it.copy(condKohlrauschInputMode = mode.name) }
    }

    fun selectCondWeakPlotMode(mode: WeakPlotMode) {
        commitSession { it.copy(condWeakPlotMode = mode.name) }
    }

    fun addKohlrauschRow() {
        val newRow = KohlrauschDataPoint("kr_${UUID.randomUUID().toString().take(8)}", "", "")
        commitSession { s -> s.copy(condKohlrauschRows = s.safeCondKohlrauschRows() + newRow) }
    }

    fun updateKohlrauschRow(id: String, concText: String? = null, valText: String? = null) {
        commitSession { s ->
            s.copy(
                condKohlrauschRows = s.safeCondKohlrauschRows().map { r ->
                    if (r.id == id) r.copy(
                        concMText = concText ?: r.concMText,
                        valueText = valText ?: r.valueText
                    ) else r
                }
            )
        }
    }

    fun removeKohlrauschRow(id: String) {
        commitSession { s ->
            s.copy(condKohlrauschRows = s.safeCondKohlrauschRows().filterNot { it.id == id })
        }
    }

    fun pasteKohlrauschCsv(csv: String) {
        val rows = IonicConductivityEngine.parseCsvRows(csv)
        if (rows.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "No valid numeric pairs found in CSV") }
            return
        }
        commitSession(message = "Imported ${rows.size} rows from CSV") { s ->
            s.copy(condKohlrauschRows = rows)
        }
    }

    fun loadStrongKclSample() {
        commitSession(message = "Loaded Strong: Aqueous KCl (6 pts)") { s ->
            s.copy(
                condKohlrauschType = KohlrauschType.STRONG.name,
                condKohlrauschInputMode = KohlrauschInputMode.LAMBDA_M.name,
                condKohlrauschRows = IonicConductivityCatalog.sampleStrongKcl.map {
                    it.copy(id = "kcl_${UUID.randomUUID().toString().take(6)}")
                }
            )
        }
    }

    fun loadWeakAceticSample() {
        commitSession(message = "Loaded Weak: Acetic Acid (6 pts)") { s ->
            s.copy(
                condKohlrauschType = KohlrauschType.WEAK.name,
                condKohlrauschInputMode = KohlrauschInputMode.LAMBDA_M.name,
                condKohlrauschRows = IonicConductivityCatalog.sampleWeakAceticAcid.map {
                    it.copy(id = "ha_${UUID.randomUUID().toString().take(6)}")
                }
            )
        }
    }

    fun resetTab3() {
        commitSession(message = "Reset Conductivity & Kohlrausch") { s ->
            s.copy(
                condSubMode = CondSubMode.MOLAR_CELL_CAL.name,
                condCalExpanded = false,
                condCalStdId = "kcl_001",
                condCalTemp = "25.0",
                condCalInputType = CellCalInputType.CONDUCTANCE_US.name,
                condCalReading = "",
                condKappaText = "160",
                condKappaUnit = CondUnit.US_CM.name,
                condBlankText = "1.5",
                condConcText = "10",
                condConcUnit = ConcUnit.MM.name,
                condElectrolyteId = "ch3cooh",
                condCustomLambda0 = "390.5",
                condKohlrauschType = KohlrauschType.STRONG.name,
                condKohlrauschInputMode = KohlrauschInputMode.LAMBDA_M.name,
                condWeakPlotMode = WeakPlotMode.CURVED_LAMBDA_SQRT_C.name,
                condKohlrauschRows = IonicConductivityCatalog.sampleStrongKcl
            )
        }
    }
}
