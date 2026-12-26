package com.example.ui.calculators.adsorption

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.AndroidViewModel
import com.example.ui.calculators.calibration.CalibrationSession
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

class AdsorptionReleaseViewModel @JvmOverloads constructor(
    application: Application = Application()
) : AndroidViewModel(application) {

    private val appContext: Context? = application.applicationContext
    private val calibrationPrefs: SharedPreferences? by lazy {
        appContext?.getSharedPreferences(CALIBRATION_PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val profilePrefs: SharedPreferences? by lazy {
        appContext?.getSharedPreferences(AdsorptionProfileStorage.PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val gson = Gson()
    private var suppressAutoSave = false

    private val _uiState = MutableStateFlow(AdsorptionReleaseUiState())
    val uiState: StateFlow<AdsorptionReleaseUiState> = _uiState.asStateFlow()

    init {
        refreshSavedCurves()
        refreshProfiles()
    }

    // -------------------------------------------------------------------------
    // Profile Archive -> Focused Workspace Management
    // -------------------------------------------------------------------------

    fun refreshProfiles() {
        val loaded = AdsorptionProfileStorage.loadProfiles(profilePrefs)
        _uiState.update { it.copy(profiles = loaded) }
    }

    fun createAndOpenProfile(
        rawTitle: String,
        type: ExperimentProfileType,
        initialM0Display: String? = null,
        initialDrugMassUnit: DrugMassUnit? = null,
        initialCalibration: CalibrationConfig? = null,
        customNotice: String? = null
    ): String {
        val existing = _uiState.value.profiles
        val finalTitle = rawTitle.trim().ifBlank {
            AdsorptionProfileStorage.generateDefaultTitle(type, existing)
        }
        val now = System.currentTimeMillis()
        val newRecord = AdsorptionProfileRecord(
            title = finalTitle,
            type = type,
            createdAtMillis = now,
            updatedAtMillis = now,
            calibration = initialCalibration ?: CalibrationConfig(),
            drugMassUnit = initialDrugMassUnit ?: DrugMassUnit.MG,
            releaseM0Input = initialM0Display.orEmpty()
        )
        val updatedProfiles = (listOf(newRecord) + existing).sortedByDescending { it.updatedAtMillis }
        AdsorptionProfileStorage.saveProfiles(profilePrefs, updatedProfiles)
        _uiState.update { it.copy(profiles = updatedProfiles) }
        applyProfileToState(newRecord, notice = customNotice)
        return newRecord.id
    }

    fun openProfile(profileId: String) {
        val record = _uiState.value.profiles.find { it.id == profileId } ?: return
        applyProfileToState(record, notice = null)
    }

    private fun applyProfileToState(record: AdsorptionProfileRecord, notice: String?) {
        suppressAutoSave = true
        try {
            _uiState.update { current ->
                current.copy(
                    activeProfileId = record.id,
                    activeProfileTitle = record.title,
                    activeProfileType = record.type,
                    lastSavedTimestamp = record.updatedAtMillis,
                    activeTab = record.type.mappedTab,
                    subMode = record.type.mappedSubMode,
                    isCalibrationCardExpanded = record.calibration.isAbsorbanceMode,
                    calibration = record.calibration,
                    volumeMlInput = record.volumeMlInput,
                    massInput = record.massInput,
                    massUnit = record.massUnit,
                    concUnit = record.concUnit,
                    timeUnit = record.timeUnit,
                    c0Input = record.c0Input,
                    c0DfOverrideInput = record.c0DfOverrideInput,
                    kineticRows = record.kineticRows,
                    newKineticTime = "",
                    newKineticMeasured = "",
                    newKineticDf = "",
                    isothermRows = record.isothermRows,
                    newIsothermC0 = "",
                    newIsothermMeasured = "",
                    newIsothermDf = "",
                    kineticsChartView = record.kineticsChartView,
                    isothermChartView = record.isothermChartView,
                    drugRelease = DrugReleaseUiState(
                        isLoadingCardExpanded = true,
                        drugMassUnit = record.drugMassUnit,
                        initialDrugInput = record.initialDrugInput,
                        carrierMassMgInput = record.carrierMassMgInput,
                        freeDrugMode = record.freeDrugMode,
                        freeDrugDirectInput = record.freeDrugDirectInput,
                        supVolumeMlInput = record.supVolumeMlInput,
                        supMeasuredInput = record.supMeasuredInput,
                        supDfOverrideInput = record.supDfOverrideInput,
                        dlDenominatorMode = record.dlDenominatorMode,
                        releaseM0Input = record.releaseM0Input,
                        releaseVTotalMlInput = record.releaseVTotalMlInput,
                        releaseVSampleMlInput = record.releaseVSampleMlInput,
                        releaseTimeUnit = record.releaseTimeUnit,
                        releaseGeometry = record.releaseGeometry,
                        releaseChartView = record.releaseChartView,
                        releaseRows = record.releaseRows
                    ),
                    errorMessage = null,
                    noticeMessage = notice
                )
            }
            recompute()
        } finally {
            suppressAutoSave = false
        }
    }

    fun closeActiveProfile() {
        persistActiveProfileIfOpen()
        _uiState.update {
            it.copy(
                activeProfileId = null,
                errorMessage = null,
                noticeMessage = null
            )
        }
    }

    fun renameActiveProfile(rawNewTitle: String) {
        val trimmed = rawNewTitle.trim()
        if (trimmed.isEmpty()) return
        val activeId = _uiState.value.activeProfileId ?: return
        _uiState.update { it.copy(activeProfileTitle = trimmed, noticeMessage = "Renamed profile to \"$trimmed\".") }
        persistActiveProfileIfOpen(forceId = activeId)
    }

    fun deleteProfile(profileId: String) {
        val current = _uiState.value
        val updated = current.profiles.filterNot { it.id == profileId }
        AdsorptionProfileStorage.saveProfiles(profilePrefs, updated)
        _uiState.update {
            it.copy(
                profiles = updated,
                activeProfileId = if (it.activeProfileId == profileId) null else it.activeProfileId
            )
        }
    }

    fun saveCurrentProfileNow() {
        val activeId = _uiState.value.activeProfileId ?: return
        persistActiveProfileIfOpen(forceId = activeId)
        _uiState.update { it.copy(noticeMessage = "Profile saved.") }
    }

    fun createDrugReleaseProfileFromActiveLoading() {
        val s = _uiState.value
        val loadedMg = s.drugRelease.loadingResult.mLoadedMg
        if (loadedMg == null || loadedMg <= 0.0) {
            _uiState.update { it.copy(errorMessage = "Compute a positive Loaded Drug mass first.") }
            return
        }
        // Save the current Drug Loading profile before switching to the new Drug Release profile
        persistActiveProfileIfOpen()
        val unit = s.drugRelease.drugMassUnit
        val m0Display = formatInputDecimal(unit.fromMg(loadedMg))
        val suggestedTitle = s.activeProfileTitle
            .replace("Drug Loading", "Drug Release", ignoreCase = true)
            .let { if (it == s.activeProfileTitle) "${s.activeProfileTitle} Release" else it }
        createAndOpenProfile(
            rawTitle = suggestedTitle,
            type = ExperimentProfileType.DRUG_RELEASE,
            initialM0Display = m0Display,
            initialDrugMassUnit = unit,
            initialCalibration = s.calibration,
            customNotice = "Pre-filled M₀ = ${AdsorptionMathEngine.formatValue(unit.fromMg(loadedMg), 3)} ${unit.symbol} from \"${s.activeProfileTitle}\"."
        )
    }

    fun importM0FromSavedDrugLoading(loadingProfileId: String) {
        val s = _uiState.value
        val source = s.profiles.find {
            it.id == loadingProfileId && it.type == ExperimentProfileType.DRUG_LOADING
        } ?: return
        val loadedMg = source.cachedLoadedDrugMg
        if (loadedMg == null || loadedMg <= 0.0) {
            _uiState.update { it.copy(errorMessage = "\"${source.title}\" does not have a valid Loaded Drug mass yet.") }
            return
        }
        val unit = s.drugRelease.drugMassUnit
        val displayVal = unit.fromMg(loadedMg)
        _uiState.update {
            it.copy(
                drugRelease = it.drugRelease.copy(releaseM0Input = formatInputDecimal(displayVal)),
                noticeMessage = "Imported M₀ = ${AdsorptionMathEngine.formatValue(displayVal, 3)} ${unit.symbol} from \"${source.title}\".",
                errorMessage = null
            )
        }
        recompute()
    }

    private fun persistActiveProfileIfOpen(forceId: String? = null) {
        if (suppressAutoSave) return
        val state = _uiState.value
        val activeId = forceId ?: state.activeProfileId ?: return
        val existingRecord = state.profiles.find { it.id == activeId }
        val now = System.currentTimeMillis()
        val snapshot = AdsorptionProfileStorage.snapshotFromState(
            id = activeId,
            title = state.activeProfileTitle.ifBlank { existingRecord?.title ?: state.activeProfileType.defaultNamePrefix },
            type = state.activeProfileType,
            createdAtMillis = existingRecord?.createdAtMillis ?: now,
            state = state,
            nowMillis = now
        )
        val updatedList = (listOf(snapshot) + state.profiles.filterNot { it.id == activeId })
            .sortedByDescending { it.updatedAtMillis }
        AdsorptionProfileStorage.saveProfiles(profilePrefs, updatedList)
        _uiState.update {
            it.copy(
                profiles = updatedList,
                lastSavedTimestamp = now
            )
        }
    }

    // -------------------------------------------------------------------------
    // Tab & Mode Navigation
    // -------------------------------------------------------------------------

    fun selectTab(tab: AdsorptionLabTab) {
        _uiState.update { it.copy(activeTab = tab, errorMessage = null) }
    }

    fun selectSubMode(subMode: AdsorptionSubMode) {
        _uiState.update { it.copy(subMode = subMode, errorMessage = null) }
        recompute()
    }

    fun toggleCalibrationCardExpanded() {
        _uiState.update { it.copy(isCalibrationCardExpanded = !it.isCalibrationCardExpanded) }
    }

    fun setKineticsChartView(view: KineticsChartView) {
        _uiState.update { it.copy(kineticsChartView = view) }
        persistActiveProfileIfOpen()
    }

    fun setIsothermChartView(view: IsothermChartView) {
        _uiState.update { it.copy(isothermChartView = view) }
        persistActiveProfileIfOpen()
    }

    fun clearNotices() {
        _uiState.update { it.copy(errorMessage = null, noticeMessage = null) }
    }

    // -------------------------------------------------------------------------
    // Shared Calibration Input Module (reads directly from Saved Curves storage)
    // -------------------------------------------------------------------------

    fun refreshSavedCurves() {
        val json = calibrationPrefs?.getString(SAVED_CURVES_KEY, null)
        if (json.isNullOrBlank()) {
            _uiState.update { it.copy(savedCurves = emptyList()) }
            return
        }
        val parsed = runCatching {
            val listType = object : TypeToken<List<CalibrationSession>>() {}.type
            val sessions: List<CalibrationSession>? = gson.fromJson(json, listType)
            sessions.orEmpty().mapNotNull { AdsorptionMathEngine.extractLinearCalibration(it) }
        }.getOrDefault(emptyList())
        _uiState.update { it.copy(savedCurves = parsed) }
    }

    fun setInputMode(mode: InputConcentrationMode) {
        _uiState.update {
            it.copy(
                calibration = it.calibration.copy(mode = mode),
                isCalibrationCardExpanded = mode == InputConcentrationMode.ABSORBANCE_TO_CONC,
                errorMessage = null
            )
        }
        recompute()
    }

    fun applySavedCurve(curve: SavedLinearCurveOption) {
        val slopeStr = formatInputDecimal(curve.slope)
        val interceptStr = formatInputDecimal(curve.intercept)
        _uiState.update {
            it.copy(
                calibration = it.calibration.copy(
                    mode = InputConcentrationMode.ABSORBANCE_TO_CONC,
                    selectedCurveId = curve.id,
                    selectedCurveName = curve.name,
                    selectedCurveR2 = curve.rSquared,
                    slopeInput = slopeStr,
                    interceptInput = interceptStr
                ),
                errorMessage = null,
                noticeMessage = if (curve.isApproximatedLinear) {
                    "Loaded \"${curve.name}\" using linear OLS fit (original: ${curve.originalFitLabel})."
                } else {
                    "Loaded saved curve \"${curve.name}\" (R² = ${AdsorptionMathEngine.formatR2(curve.rSquared)})."
                }
            )
        }
        recompute()
    }

    fun clearLoadedCurveBadge() {
        _uiState.update {
            it.copy(
                calibration = it.calibration.copy(
                    selectedCurveId = null,
                    selectedCurveName = null,
                    selectedCurveR2 = null
                )
            )
        }
    }

    fun setCalibrationSlope(value: String) {
        if (!isNumericInputValid(value, allowNegative = true)) return
        _uiState.update {
            it.copy(
                calibration = it.calibration.copy(
                    slopeInput = value,
                    selectedCurveId = null,
                    selectedCurveName = null,
                    selectedCurveR2 = null
                ),
                errorMessage = null
            )
        }
        recompute()
    }

    fun setCalibrationIntercept(value: String) {
        if (!isNumericInputValid(value, allowNegative = true)) return
        _uiState.update {
            it.copy(
                calibration = it.calibration.copy(
                    interceptInput = value,
                    selectedCurveId = null,
                    selectedCurveName = null,
                    selectedCurveR2 = null
                ),
                errorMessage = null
            )
        }
        recompute()
    }

    fun setDefaultDilutionFactor(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update {
            it.copy(
                calibration = it.calibration.copy(defaultDfInput = value),
                errorMessage = null
            )
        }
        recompute()
    }

    // -------------------------------------------------------------------------
    // Experiment Setup Inputs
    // -------------------------------------------------------------------------

    fun setVolumeMl(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(volumeMlInput = value, errorMessage = null) }
        recompute()
    }

    fun setMass(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(massInput = value, errorMessage = null) }
        recompute()
    }

    fun setMassUnit(unit: MassUnit) {
        _uiState.update { it.copy(massUnit = unit) }
        recompute()
    }

    fun setConcUnit(unit: ConcUnit) {
        _uiState.update { it.copy(concUnit = unit) }
        persistActiveProfileIfOpen()
    }

    fun setTimeUnit(unit: TimeUnit) {
        _uiState.update { it.copy(timeUnit = unit) }
        persistActiveProfileIfOpen()
    }

    fun setC0Input(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(c0Input = value, errorMessage = null) }
        recompute()
    }

    fun setC0DfOverride(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(c0DfOverrideInput = value, errorMessage = null) }
        recompute()
    }

    // -------------------------------------------------------------------------
    // Kinetics Row Entry
    // -------------------------------------------------------------------------

    fun setNewKineticTime(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(newKineticTime = value, errorMessage = null) }
    }

    fun setNewKineticMeasured(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(newKineticMeasured = value, errorMessage = null) }
    }

    fun setNewKineticDf(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(newKineticDf = value, errorMessage = null) }
    }

    fun addKineticRowFromInputs() {
        val state = _uiState.value
        val t = state.newKineticTime.toDoubleOrNull()
        val m = state.newKineticMeasured.toDoubleOrNull()
        if (t == null || m == null) {
            _uiState.update {
                it.copy(
                    errorMessage = if (it.calibration.isAbsorbanceMode) {
                        "Enter valid numeric values for Time and Absorbance (Aₜ)."
                    } else {
                        "Enter valid numeric values for Time and Concentration (Cₜ)."
                    }
                )
            }
            return
        }
        val row = KineticRowInput(
            timeInput = state.newKineticTime.trim(),
            measuredInput = state.newKineticMeasured.trim(),
            dfOverrideInput = state.newKineticDf.trim()
        )
        _uiState.update {
            it.copy(
                kineticRows = it.kineticRows + row,
                newKineticTime = "",
                newKineticMeasured = "",
                newKineticDf = "",
                errorMessage = null
            )
        }
        recompute()
    }

    fun updateKineticRowDf(id: String, dfValue: String) {
        if (!isNumericInputValid(dfValue, allowNegative = false)) return
        _uiState.update { state ->
            state.copy(
                kineticRows = state.kineticRows.map {
                    if (it.id == id) it.copy(dfOverrideInput = dfValue) else it
                }
            )
        }
        recompute()
    }

    fun updateKineticRow(id: String, timeInput: String, measuredInput: String, dfValue: String) {
        val t = timeInput.trim().toDoubleOrNull()
        val m = measuredInput.trim().toDoubleOrNull()
        if (t == null || m == null) return
        val cleanDf = dfValue.trim().takeIf { it.isEmpty() || it.toDoubleOrNull()?.let { d -> d > 0.0 } == true } ?: return
        _uiState.update { state ->
            state.copy(
                kineticRows = state.kineticRows.map {
                    if (it.id == id) it.copy(
                        timeInput = timeInput.trim(),
                        measuredInput = measuredInput.trim(),
                        dfOverrideInput = cleanDf
                    ) else it
                },
                errorMessage = null
            )
        }
        recompute()
    }

    fun deleteKineticRow(id: String) {
        _uiState.update { state ->
            state.copy(kineticRows = state.kineticRows.filterNot { it.id == id })
        }
        recompute()
    }

    // -------------------------------------------------------------------------
    // Isotherm Row Entry
    // -------------------------------------------------------------------------

    fun setNewIsothermC0(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(newIsothermC0 = value, errorMessage = null) }
    }

    fun setNewIsothermMeasured(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(newIsothermMeasured = value, errorMessage = null) }
    }

    fun setNewIsothermDf(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(newIsothermDf = value, errorMessage = null) }
    }

    fun addIsothermRowFromInputs() {
        val state = _uiState.value
        val c0 = state.newIsothermC0.toDoubleOrNull()
        val m = state.newIsothermMeasured.toDoubleOrNull()
        if (c0 == null || c0 <= 0.0 || m == null) {
            _uiState.update {
                it.copy(
                    errorMessage = if (it.calibration.isAbsorbanceMode) {
                        "Enter a positive initial C₀ and valid Absorbance (Aₑ)."
                    } else {
                        "Enter a positive initial C₀ and valid equilibrium Cₑ."
                    }
                )
            }
            return
        }
        val row = IsothermRowInput(
            c0Input = state.newIsothermC0.trim(),
            measuredCeOrAeInput = state.newIsothermMeasured.trim(),
            dfOverrideInput = state.newIsothermDf.trim()
        )
        _uiState.update {
            it.copy(
                isothermRows = it.isothermRows + row,
                newIsothermC0 = "",
                newIsothermMeasured = "",
                newIsothermDf = "",
                errorMessage = null
            )
        }
        recompute()
    }

    fun updateIsothermRowDf(id: String, dfValue: String) {
        if (!isNumericInputValid(dfValue, allowNegative = false)) return
        _uiState.update { state ->
            state.copy(
                isothermRows = state.isothermRows.map {
                    if (it.id == id) it.copy(dfOverrideInput = dfValue) else it
                }
            )
        }
        recompute()
    }

    fun updateIsothermRow(id: String, c0Input: String, measuredInput: String, dfValue: String) {
        val c0 = c0Input.trim().toDoubleOrNull()
        val m = measuredInput.trim().toDoubleOrNull()
        if (c0 == null || c0 <= 0.0 || m == null) return
        val cleanDf = dfValue.trim().takeIf { it.isEmpty() || it.toDoubleOrNull()?.let { d -> d > 0.0 } == true } ?: return
        _uiState.update { state ->
            state.copy(
                isothermRows = state.isothermRows.map {
                    if (it.id == id) it.copy(
                        c0Input = c0Input.trim(),
                        measuredCeOrAeInput = measuredInput.trim(),
                        dfOverrideInput = cleanDf
                    ) else it
                },
                errorMessage = null
            )
        }
        recompute()
    }

    fun deleteIsothermRow(id: String) {
        _uiState.update { state ->
            state.copy(isothermRows = state.isothermRows.filterNot { it.id == id })
        }
        recompute()
    }

    // -------------------------------------------------------------------------
    // Example Datasets & Clear
    // -------------------------------------------------------------------------

    fun loadExampleData() {
        val current = _uiState.value
        if (current.subMode == AdsorptionSubMode.KINETICS_DEGRADATION) {
            // Realistic photocatalytic dye degradation dataset (MB, 20 mg/L, V = 100 mL, m = 25 mg)
            _uiState.update {
                it.copy(
                    calibration = it.calibration.copy(mode = InputConcentrationMode.DIRECT_CONCENTRATION),
                    volumeMlInput = "100",
                    massInput = "25",
                    massUnit = MassUnit.MG,
                    concUnit = ConcUnit.MG_PER_L,
                    timeUnit = TimeUnit.MIN,
                    c0Input = "20.0",
                    c0DfOverrideInput = "",
                    kineticRows = listOf(
                        KineticRowInput(timeInput = "0", measuredInput = "20.0"),
                        KineticRowInput(timeInput = "15", measuredInput = "14.8"),
                        KineticRowInput(timeInput = "30", measuredInput = "10.9"),
                        KineticRowInput(timeInput = "45", measuredInput = "8.1"),
                        KineticRowInput(timeInput = "60", measuredInput = "6.0"),
                        KineticRowInput(timeInput = "90", measuredInput = "3.3"),
                        KineticRowInput(timeInput = "120", measuredInput = "1.9")
                    ),
                    newKineticTime = "",
                    newKineticMeasured = "",
                    newKineticDf = "",
                    errorMessage = null,
                    noticeMessage = null
                )
            }
        } else {
            // Realistic Langmuir-type dye adsorption isotherm dataset (V = 50 mL, m = 20 mg)
            _uiState.update {
                it.copy(
                    calibration = it.calibration.copy(mode = InputConcentrationMode.DIRECT_CONCENTRATION),
                    volumeMlInput = "50",
                    massInput = "20",
                    massUnit = MassUnit.MG,
                    concUnit = ConcUnit.MG_PER_L,
                    isothermRows = defaultExampleIsothermRows(),
                    newIsothermC0 = "",
                    newIsothermMeasured = "",
                    newIsothermDf = "",
                    errorMessage = null,
                    noticeMessage = null
                )
            }
        }
        recompute()
    }

    private fun defaultExampleIsothermRows(): List<IsothermRowInput> = listOf(
        IsothermRowInput(c0Input = "10", measuredCeOrAeInput = "1.6"),
        IsothermRowInput(c0Input = "20", measuredCeOrAeInput = "4.8"),
        IsothermRowInput(c0Input = "40", measuredCeOrAeInput = "15.1"),
        IsothermRowInput(c0Input = "60", measuredCeOrAeInput = "29.2"),
        IsothermRowInput(c0Input = "80", measuredCeOrAeInput = "45.4"),
        IsothermRowInput(c0Input = "100", measuredCeOrAeInput = "62.8")
    )

    fun clearActiveData() {
        val subMode = _uiState.value.subMode
        _uiState.update {
            if (subMode == AdsorptionSubMode.KINETICS_DEGRADATION) {
                it.copy(
                    c0Input = "",
                    c0DfOverrideInput = "",
                    kineticRows = emptyList(),
                    newKineticTime = "",
                    newKineticMeasured = "",
                    newKineticDf = "",
                    errorMessage = null,
                    noticeMessage = "Cleared kinetics data."
                )
            } else {
                it.copy(
                    isothermRows = emptyList(),
                    newIsothermC0 = "",
                    newIsothermMeasured = "",
                    newIsothermDf = "",
                    errorMessage = null,
                    noticeMessage = "Cleared isotherm data."
                )
            }
        }
        recompute()
    }

    // -------------------------------------------------------------------------
    // Tab 2: Card A — Drug Loading (EE% & DL%)
    // -------------------------------------------------------------------------

    fun toggleLoadingCardExpanded() {
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(isLoadingCardExpanded = !it.drugRelease.isLoadingCardExpanded)) }
    }

    fun setDrugMassUnit(unit: DrugMassUnit) {
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(drugMassUnit = unit)) }
        recompute()
    }

    fun setInitialDrugInput(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(initialDrugInput = value), errorMessage = null) }
        recompute()
    }

    fun setCarrierMassMgInput(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(carrierMassMgInput = value), errorMessage = null) }
        recompute()
    }

    fun setFreeDrugMode(mode: FreeDrugMode) {
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(freeDrugMode = mode), errorMessage = null) }
        recompute()
    }

    fun setFreeDrugDirectInput(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(freeDrugDirectInput = value), errorMessage = null) }
        recompute()
    }

    fun setSupVolumeMlInput(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(supVolumeMlInput = value), errorMessage = null) }
        recompute()
    }

    fun setSupMeasuredInput(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(supMeasuredInput = value), errorMessage = null) }
        recompute()
    }

    fun setSupDfOverrideInput(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(supDfOverrideInput = value), errorMessage = null) }
        recompute()
    }

    fun setDlDenominatorMode(mode: DlDenominatorMode) {
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(dlDenominatorMode = mode)) }
        recompute()
    }

    fun useLoadedDrugInReleaseProfile() {
        val state = _uiState.value
        val loadedMg = state.drugRelease.loadingResult.mLoadedMg
        if (loadedMg == null || loadedMg <= 0.0) {
            _uiState.update { it.copy(errorMessage = "Compute a positive Loaded Drug Mass in Card A first.") }
            return
        }
        val displayVal = state.drugRelease.drugMassUnit.fromMg(loadedMg)
        _uiState.update {
            it.copy(
                drugRelease = it.drugRelease.copy(releaseM0Input = formatInputDecimal(displayVal)),
                noticeMessage = "Copied loaded drug M₀ = ${AdsorptionMathEngine.formatValue(displayVal, 3)} ${state.drugRelease.drugMassUnit.symbol} to Release Profile.",
                errorMessage = null
            )
        }
        recompute()
    }

    fun loadExampleDrugLoading(silent: Boolean = false) {
        // Doxorubicin-loaded PLGA nanoparticles example: m_init = 5.0 mg, m_carrier = 40.0 mg, V_sup = 10 mL, C_sup = 120 mg/L -> m_free = 1.2 mg, m_loaded = 3.8 mg
        _uiState.update {
            it.copy(
                drugRelease = it.drugRelease.copy(
                    drugMassUnit = DrugMassUnit.MG,
                    initialDrugInput = "5.0",
                    carrierMassMgInput = "40.0",
                    freeDrugMode = FreeDrugMode.SUPERNATANT_CONC,
                    freeDrugDirectInput = "1.2",
                    supVolumeMlInput = "10",
                    supMeasuredInput = "120",
                    supDfOverrideInput = "",
                    dlDenominatorMode = DlDenominatorMode.TOTAL_LOADED_CARRIER
                ),
                errorMessage = null,
                noticeMessage = if (silent) it.noticeMessage else null
            )
        }
        recompute()
    }

    fun clearDrugLoading() {
        _uiState.update {
            it.copy(
                drugRelease = it.drugRelease.copy(
                    initialDrugInput = "",
                    carrierMassMgInput = "",
                    freeDrugDirectInput = "",
                    supVolumeMlInput = "",
                    supMeasuredInput = "",
                    supDfOverrideInput = ""
                ),
                errorMessage = null,
                noticeMessage = "Cleared drug loading inputs."
            )
        }
        recompute()
    }

    // -------------------------------------------------------------------------
    // Tab 2: Card B — Cumulative Drug Release Profile
    // -------------------------------------------------------------------------

    fun setReleaseM0Input(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(releaseM0Input = value), errorMessage = null) }
        recompute()
    }

    fun setReleaseVTotalInput(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(releaseVTotalMlInput = value), errorMessage = null) }
        recompute()
    }

    fun setReleaseVSampleInput(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(releaseVSampleMlInput = value), errorMessage = null) }
        recompute()
    }

    fun setReleaseTimeUnit(unit: TimeUnit) {
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(releaseTimeUnit = unit)) }
        persistActiveProfileIfOpen()
    }

    fun setReleaseGeometry(geometry: ReleaseGeometry) {
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(releaseGeometry = geometry)) }
        recompute()
    }

    fun setReleaseChartView(view: ReleaseChartView) {
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(releaseChartView = view)) }
        persistActiveProfileIfOpen()
    }

    fun setNewReleaseTime(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(newReleaseTime = value), errorMessage = null) }
    }

    fun setNewReleaseMeasured(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(newReleaseMeasured = value), errorMessage = null) }
    }

    fun setNewReleaseDf(value: String) {
        if (!isNumericInputValid(value, allowNegative = false)) return
        _uiState.update { it.copy(drugRelease = it.drugRelease.copy(newReleaseDf = value), errorMessage = null) }
    }

    fun addReleaseRowFromInputs() {
        val dr = _uiState.value.drugRelease
        val t = dr.newReleaseTime.toDoubleOrNull()
        val m = dr.newReleaseMeasured.toDoubleOrNull()
        if (t == null || m == null) {
            _uiState.update {
                it.copy(
                    errorMessage = if (it.calibration.isAbsorbanceMode) {
                        "Enter valid numeric values for Time and Absorbance (Aₜ)."
                    } else {
                        "Enter valid numeric values for Time and Concentration (Cₜ)."
                    }
                )
            }
            return
        }
        val newRow = ReleaseRowInput(
            timeInput = dr.newReleaseTime.trim(),
            measuredInput = dr.newReleaseMeasured.trim(),
            dfOverrideInput = dr.newReleaseDf.trim()
        )
        _uiState.update {
            it.copy(
                drugRelease = it.drugRelease.copy(
                    releaseRows = it.drugRelease.releaseRows + newRow,
                    newReleaseTime = "",
                    newReleaseMeasured = "",
                    newReleaseDf = ""
                ),
                errorMessage = null
            )
        }
        recompute()
    }

    fun updateReleaseRowDf(id: String, dfValue: String) {
        if (!isNumericInputValid(dfValue, allowNegative = false)) return
        _uiState.update { state ->
            state.copy(
                drugRelease = state.drugRelease.copy(
                    releaseRows = state.drugRelease.releaseRows.map {
                        if (it.id == id) it.copy(dfOverrideInput = dfValue) else it
                    }
                )
            )
        }
        recompute()
    }

    fun updateReleaseRow(id: String, timeInput: String, measuredInput: String, dfValue: String) {
        val t = timeInput.trim().toDoubleOrNull()
        val m = measuredInput.trim().toDoubleOrNull()
        if (t == null || m == null) return
        val cleanDf = dfValue.trim().takeIf { it.isEmpty() || it.toDoubleOrNull()?.let { d -> d > 0.0 } == true } ?: return
        _uiState.update { state ->
            state.copy(
                drugRelease = state.drugRelease.copy(
                    releaseRows = state.drugRelease.releaseRows.map {
                        if (it.id == id) it.copy(
                            timeInput = timeInput.trim(),
                            measuredInput = measuredInput.trim(),
                            dfOverrideInput = cleanDf
                        ) else it
                    }
                ),
                errorMessage = null
            )
        }
        recompute()
    }

    fun deleteReleaseRow(id: String) {
        _uiState.update { state ->
            state.copy(
                drugRelease = state.drugRelease.copy(
                    releaseRows = state.drugRelease.releaseRows.filterNot { it.id == id }
                )
            )
        }
        recompute()
    }

    fun loadExampleReleaseProfile(silent: Boolean = false) {
        // Realistic 8-point sustained-release profile (M0 = 3.8 mg, V_total = 50 mL, V_sample = 2 mL)
        // Follows smooth Anomalous / Higuchi-like diffusion release over 24 h
        _uiState.update {
            it.copy(
                drugRelease = it.drugRelease.copy(
                    releaseM0Input = "3.8",
                    releaseVTotalMlInput = "50",
                    releaseVSampleMlInput = "2",
                    releaseTimeUnit = TimeUnit.H,
                    releaseGeometry = ReleaseGeometry.SPHERE,
                    releaseRows = listOf(
                        ReleaseRowInput(timeInput = "0.5", measuredInput = "8.8"),
                        ReleaseRowInput(timeInput = "1", measuredInput = "13.1"),
                        ReleaseRowInput(timeInput = "2", measuredInput = "19.2"),
                        ReleaseRowInput(timeInput = "4", measuredInput = "27.8"),
                        ReleaseRowInput(timeInput = "6", measuredInput = "34.4"),
                        ReleaseRowInput(timeInput = "8", measuredInput = "39.8"),
                        ReleaseRowInput(timeInput = "12", measuredInput = "47.6"),
                        ReleaseRowInput(timeInput = "24", measuredInput = "57.2")
                    ),
                    newReleaseTime = "",
                    newReleaseMeasured = "",
                    newReleaseDf = ""
                ),
                errorMessage = null,
                noticeMessage = if (silent) it.noticeMessage else null
            )
        }
        recompute()
    }

    fun clearReleaseProfile() {
        _uiState.update {
            it.copy(
                drugRelease = it.drugRelease.copy(
                    releaseRows = emptyList(),
                    newReleaseTime = "",
                    newReleaseMeasured = "",
                    newReleaseDf = ""
                ),
                errorMessage = null,
                noticeMessage = "Cleared release profile data."
            )
        }
        recompute()
    }

    // -------------------------------------------------------------------------
    // Internal Recomputation
    // -------------------------------------------------------------------------

    private fun recompute() {
        val s = _uiState.value
        val volumeL = (s.volumeMlInput.toDoubleOrNull() ?: 0.0) / 1000.0
        val massRaw = s.massInput.toDoubleOrNull() ?: 0.0
        val massG = if (massRaw > 0.0) s.massUnit.toGrams(massRaw) else 0.0

        val (resolvedC0, _) = AdsorptionMathEngine.resolveConcentration(
            rawValue = s.c0Input.toDoubleOrNull(),
            dfOverride = s.c0DfOverrideInput.toDoubleOrNull(),
            calibration = s.calibration
        )

        val computedKinetics = AdsorptionMathEngine.computeKineticRows(
            inputs = s.kineticRows,
            c0 = resolvedC0,
            volumeL = volumeL,
            massG = massG,
            calibration = s.calibration
        )
        val kineticsFit = AdsorptionMathEngine.fitKineticsModels(
            rows = computedKinetics,
            c0 = resolvedC0,
            massG = massG
        )

        val computedIsotherm = AdsorptionMathEngine.computeIsothermRows(
            inputs = s.isothermRows,
            volumeL = volumeL,
            massG = massG,
            calibration = s.calibration
        )
        val isothermFit = AdsorptionMathEngine.fitIsothermModels(
            rows = computedIsotherm,
            massG = massG
        )

        // Tab 2 recomputation (uses the exact same shared CalibrationConfig)
        val dr = s.drugRelease
        val loadingResult = DrugReleaseMathEngine.computeDrugLoading(
            initialDrugInput = dr.initialDrugInput.toDoubleOrNull(),
            carrierMassMg = dr.carrierMassMgInput.toDoubleOrNull(),
            drugMassUnit = dr.drugMassUnit,
            freeDrugMode = dr.freeDrugMode,
            freeDrugDirectInput = dr.freeDrugDirectInput.toDoubleOrNull(),
            supVolumeMl = dr.supVolumeMlInput.toDoubleOrNull(),
            supMeasuredRaw = dr.supMeasuredInput.toDoubleOrNull(),
            supDfOverride = dr.supDfOverrideInput.toDoubleOrNull(),
            dlDenominatorMode = dr.dlDenominatorMode,
            calibration = s.calibration
        )

        val computedReleaseRows = DrugReleaseMathEngine.computeReleaseRows(
            inputs = dr.releaseRows,
            m0Display = dr.releaseM0Input.toDoubleOrNull(),
            drugMassUnit = dr.drugMassUnit,
            vTotalMl = dr.releaseVTotalMlInput.toDoubleOrNull() ?: 0.0,
            vSampleMl = dr.releaseVSampleMlInput.toDoubleOrNull() ?: 0.0,
            calibration = s.calibration
        )
        val releaseFit = DrugReleaseMathEngine.fitReleaseModels(
            rows = computedReleaseRows,
            geometry = dr.releaseGeometry
        )
        val anyExceeds100 = computedReleaseRows.any { it.exceeds100 }

        _uiState.update {
            it.copy(
                resolvedC0 = resolvedC0,
                computedKineticRows = computedKinetics,
                computedIsothermRows = computedIsotherm,
                kineticsFit = kineticsFit,
                isothermFit = isothermFit,
                drugRelease = it.drugRelease.copy(
                    loadingResult = loadingResult,
                    computedReleaseRows = computedReleaseRows,
                    releaseFit = releaseFit,
                    anyRowExceeds100 = anyExceeds100
                )
            )
        }
        persistActiveProfileIfOpen()
    }

    private fun isNumericInputValid(value: String, allowNegative: Boolean): Boolean {
        if (value.isEmpty()) return true
        val regex = if (allowNegative) {
            Regex("^-?\\d*\\.?\\d*$")
        } else {
            Regex("^\\d*\\.?\\d*$")
        }
        return value.matches(regex)
    }

    private fun formatInputDecimal(value: Double): String {
        return String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
    }

    companion object {
        const val CALIBRATION_PREFS_NAME = "calibration_sessions_prefs"
        const val SAVED_CURVES_KEY = "saved_curve_sessions"
    }
}
