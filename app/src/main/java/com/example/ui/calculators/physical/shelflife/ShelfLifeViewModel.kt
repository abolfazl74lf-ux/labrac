package com.example.ui.calculators.physical.shelflife

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

data class ShelfLifeUiState(
    val isInitialized: Boolean = false,
    val studies: List<ShelfLifeStudyProfile> = emptyList(),
    val activeStudyId: String = "",
    val isSavedIndicatorVisible: Boolean = true,
    val statusMessage: String? = null,
    // Active Study header
    val studyTitle: String = "Aspirin Hydrolysis (1st Order, 40–70 °C)",
    val studyNotes: String = "",
    val domain: StabilityDomain = StabilityDomain.PHARMA,
    val selectedTab: Int = 0, // 0 = Isothermal, 1 = Arrhenius, 2 = Q10 & ASAP, 3 = Applied
    val appliedSubTab: Int = 0, // 0 = MKT, 1 = WVTR, 2 = Weibull, 3 = Microbial
    // Tab 1: Isothermal
    val timeUnit: TimeUnitOption = TimeUnitOption.DAYS,
    val isothermalTempC: Double = 40.0,
    val specLowerFraction: Double = 0.90,
    val isTwoSidedDrift: Boolean = false,
    val driftToleranceFraction: Double = 0.10,
    val isothermalPoints: List<DataPoint> = emptyList(),
    // Tab 2: Arrhenius
    val arrheniusUseTempGroups: Boolean = false,
    val arrheniusOrder: KineticOrder = KineticOrder.FIRST,
    val arrheniusStorageTempC: Double = 25.0,
    val arrheniusRateUnit: TimeUnitOption = TimeUnitOption.DAYS,
    val arrheniusC0: Double = 100.0,
    val arrheniusPoints: List<ArrheniusPoint> = emptyList(),
    val arrheniusTempGroups: List<TempGroupDataset> = emptyList(),
    // Tab 3: Q10 & ASAP
    val q10Value: Double = 2.0,
    val q10AccelTempC: Double = 37.0,
    val q10StorageTempC: Double = 25.0,
    val q10InputDurationDays: Double = 30.0,
    val q10PredictRealTime: Boolean = true,
    val asapUseDirectParams: Boolean = false,
    val asapLnA: Double = 20.5,
    val asapEaKjPerMol: Double = 78.0,
    val asapHumidityB: Double = 0.032,
    val asapStorageTempC: Double = 25.0,
    val asapStorageRhPercent: Double = 60.0,
    val asapOrder: KineticOrder = KineticOrder.FIRST,
    val asapPoints: List<AsapPoint> = emptyList(),
    // Tab 4a: MKT
    val mktEaKjPerMol: Double = ShelfLifeEngine.DEFAULT_USP_MKT_EA_KJ,
    val mktNominalTempC: Double = 5.0,
    val mktBaselineShelfLifeDays: Double? = 365.0,
    val mktSegments: List<ExcursionSegment> = emptyList(),
    // Tab 4b: WVTR
    val wvtrDrySolidWeightG: Double = 100.0,
    val wvtrInitialMoisturePct: Double = 2.0,
    val wvtrCriticalMoisturePct: Double = 5.0,
    val wvtrEquilibriumMoisturePct: Double = 15.0,
    val wvtrRhOutPercent: Double = 75.0,
    val wvtrRhTestDeltaPercent: Double = 90.0,
    val wvtrInitialAw: Double = 0.20,
    val wvtrPackageAreaM2: Double = 0.05,
    val wvtrRateGPerM2Day: Double = 1.2,
    val wvtrTargetShelfLifeDays: Double? = 365.0,
    // Tab 4c: Weibull
    val weibullTargetFailurePercent: Double = 50.0,
    val weibullPoints: List<WeibullPoint> = emptyList(),
    // Tab 4d: Microbial
    val microN0LogCfu: Double = 2.2,
    val microNMaxLogCfu: Double = 7.0,
    val microLagPhase: Double = 1.8,
    val microMuMax: Double = 0.52,
    val microUseDoublingTime: Boolean = false,
    val microDoublingTime: Double = 0.58,
    val microUseQ10Shift: Boolean = false,
    val microQ10: Double = 2.5,
    val microRefTempC: Double = 4.0,
    val microStorageTempC: Double = 4.0,
    // Live recomputed engine outputs
    val isothermalResult: IsothermalAnalysisResult = IsothermalAnalysisResult(),
    val arrheniusResult: ArrheniusResult = ArrheniusResult(isValid = false),
    val q10Result: Q10Result = Q10Result(isValid = false),
    val asapResult: AsapResult = AsapResult(isValid = false),
    val mktResult: MktResult = MktResult(isValid = false),
    val wvtrResult: WvtrResult = WvtrResult(isValid = false),
    val weibullResult: WeibullResult = WeibullResult(isValid = false),
    val microbialResult: MicrobialResult = MicrobialResult(isValid = false)
)

class ShelfLifeViewModel : ViewModel() {

    private var store: ShelfLifeWorkspaceStore? = null
    private var saveJob: Job? = null
    private val ioPersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(ShelfLifeUiState())
    val uiState: StateFlow<ShelfLifeUiState> = _uiState.asStateFlow()

    fun initialize(context: Context) {
        if (_uiState.value.isInitialized) return
        val wsStore = ShelfLifeWorkspaceStore.fromContext(context)
        store = wsStore

        viewModelScope.launch(Dispatchers.IO) {
            val loaded = wsStore.loadIndex()
            val (studies, activeStudy) = if (loaded.studies.isEmpty()) {
                val seeded = ShelfLifeWorkspaceStore.buildDefaultStudy()
                val idx = ShelfLifeWorkspaceIndex(activeStudyId = seeded.id, studies = listOf(seeded))
                wsStore.saveIndex(idx)
                idx.studies to seeded
            } else {
                val active = loaded.studies.firstOrNull { it.id == loaded.activeStudyId }
                    ?: loaded.studies.first()
                loaded.studies to active
            }

            val hydrated = stateFromProfile(activeStudy, studies, isInitialized = true)
            _uiState.value = recomputeAll(hydrated)
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    // -----------------------------------------------------------------------
    // Study Lifecycle Management
    // -----------------------------------------------------------------------

    fun selectStudy(studyId: String) {
        val current = _uiState.value
        if (studyId == current.activeStudyId) return
        saveNow()
        val updatedStudies = mergeActiveIntoList(current)
        val target = updatedStudies.firstOrNull { it.id == studyId } ?: return
        val next = recomputeAll(stateFromProfile(target, updatedStudies, isInitialized = true))
        _uiState.value = next
        scheduleSave()
    }

    fun createStudy(title: String, domain: StabilityDomain, notes: String = "") {
        val current = _uiState.value
        val existing = mergeActiveIntoList(current)
        val preset = when (domain) {
            StabilityDomain.PHARMA -> ShelfLifePresets.pharmaAspirinHydrolysis
            StabilityDomain.SENSOR_KIT -> ShelfLifePresets.sensorHydrogelDrift
            StabilityDomain.FOOD -> ShelfLifePresets.foodVitaminCDegradation
        }
        val created = ShelfLifeWorkspaceStore.buildDefaultStudy(
            preset = preset,
            title = title,
            domain = domain,
            notes = notes
        )
        val updatedStudies = listOf(created) + existing
        val next = recomputeAll(stateFromProfile(created, updatedStudies, isInitialized = true))
            .copy(statusMessage = "Created study \"${created.title}\"")
        _uiState.value = next
        saveNow()
    }

    fun renameOrUpdateStudy(studyId: String, title: String, domain: StabilityDomain, notes: String) {
        val trimmedTitle = title.trim().ifBlank { "Untitled Study" }
        val now = System.currentTimeMillis()
        updateAndRecompute { s ->
            val updatedList = s.studies.map { study ->
                if (study.id == studyId) {
                    study.copy(
                        title = trimmedTitle,
                        domainName = domain.name,
                        notes = notes.trim(),
                        updatedAtMillis = now
                    )
                } else study
            }
            if (studyId == s.activeStudyId) {
                s.copy(
                    studies = updatedList,
                    studyTitle = trimmedTitle,
                    studyNotes = notes.trim(),
                    domain = domain,
                    statusMessage = "Updated study details"
                )
            } else {
                s.copy(
                    studies = updatedList,
                    statusMessage = "Updated \"$trimmedTitle\""
                )
            }
        }
    }

    fun deleteStudy(studyId: String) {
        val current = _uiState.value
        val merged = mergeActiveIntoList(current)
        val remaining = merged.filterNot { it.id == studyId }

        if (remaining.isEmpty()) {
            val fresh = ShelfLifeWorkspaceStore.buildDefaultStudy()
            val next = recomputeAll(stateFromProfile(fresh, listOf(fresh), isInitialized = true))
                .copy(statusMessage = "Study deleted; created a fresh default study")
            _uiState.value = next
            saveNow()
            return
        }

        val nextActive = if (current.activeStudyId == studyId) {
            remaining.first()
        } else {
            remaining.firstOrNull { it.id == current.activeStudyId } ?: remaining.first()
        }
        val next = recomputeAll(stateFromProfile(nextActive, remaining, isInitialized = true))
            .copy(statusMessage = "Study deleted")
        _uiState.value = next
        saveNow()
    }

    // -----------------------------------------------------------------------
    // Navigation, Domain Mode & Presets
    // -----------------------------------------------------------------------

    fun selectTab(index: Int) {
        updateState(recompute = false) { it.copy(selectedTab = index.coerceIn(0, 3)) }
    }

    fun selectAppliedSubTab(index: Int) {
        updateState(recompute = false) { it.copy(appliedSubTab = index.coerceIn(0, 3)) }
    }

    fun setDomain(domain: StabilityDomain) {
        updateAndRecompute { s ->
            when (domain) {
                StabilityDomain.PHARMA -> s.copy(
                    domain = domain,
                    isTwoSidedDrift = false,
                    specLowerFraction = 0.90,
                    statusMessage = "Pharma mode: one-sided ICH Q1E (90% limit)"
                )
                StabilityDomain.SENSOR_KIT -> s.copy(
                    domain = domain,
                    isTwoSidedDrift = true,
                    driftToleranceFraction = 0.10,
                    specLowerFraction = 0.90,
                    statusMessage = "Sensor / Kit mode: two-sided CLSI EP25 (±10% drift)"
                )
                StabilityDomain.FOOD -> s.copy(
                    domain = domain,
                    isTwoSidedDrift = false,
                    specLowerFraction = 0.85,
                    statusMessage = "Food mode: one-sided quality limit (85% default)"
                )
            }
        }
    }

    fun loadPreset(preset: ShelfLifePreset) {
        updateAndRecompute { s ->
            val targetTab = when (preset.category) {
                PresetCategory.ISOTHERMAL_AND_ARRHENIUS -> if (s.selectedTab == 1 && preset.arrheniusPoints.isNotEmpty()) 1 else 0
                PresetCategory.ASAP_HUMIDITY, PresetCategory.Q10_ACCELERATED -> 2
                PresetCategory.MKT_EXCURSION,
                PresetCategory.WVTR_PACKAGING,
                PresetCategory.WEIBULL_SENSORY,
                PresetCategory.MICROBIAL_SPOILAGE -> 3
            }
            val targetSubTab = when (preset.category) {
                PresetCategory.MKT_EXCURSION -> 0
                PresetCategory.WVTR_PACKAGING -> 1
                PresetCategory.WEIBULL_SENSORY -> 2
                PresetCategory.MICROBIAL_SPOILAGE -> 3
                else -> s.appliedSubTab
            }

            s.copy(
                domain = preset.domain,
                selectedTab = targetTab,
                appliedSubTab = targetSubTab,
                timeUnit = preset.timeUnit,
                isothermalTempC = if (preset.domain == StabilityDomain.PHARMA && preset.category == PresetCategory.ISOTHERMAL_AND_ARRHENIUS) 40.0 else preset.nominalTempC,
                specLowerFraction = preset.specLowerFraction,
                isTwoSidedDrift = preset.isTwoSidedDrift,
                driftToleranceFraction = preset.driftToleranceFraction,
                isothermalPoints = preset.dataPoints.ifEmpty { s.isothermalPoints },
                arrheniusPoints = preset.arrheniusPoints.ifEmpty { s.arrheniusPoints },
                arrheniusTempGroups = preset.tempGroups.ifEmpty { s.arrheniusTempGroups },
                arrheniusUseTempGroups = if (preset.tempGroups.isNotEmpty()) true else s.arrheniusUseTempGroups,
                arrheniusStorageTempC = preset.nominalTempC,
                arrheniusC0 = preset.dataPoints.firstOrNull()?.value ?: s.arrheniusC0,
                q10Value = preset.q10Value,
                q10AccelTempC = preset.acceleratedTempC,
                q10StorageTempC = preset.nominalTempC,
                q10InputDurationDays = preset.testDurationDays,
                asapPoints = preset.asapPoints.ifEmpty { s.asapPoints },
                asapStorageTempC = preset.nominalTempC,
                mktEaKjPerMol = if (preset.category == PresetCategory.MKT_EXCURSION) preset.eaKjPerMol else s.mktEaKjPerMol,
                mktNominalTempC = if (preset.category == PresetCategory.MKT_EXCURSION) preset.nominalTempC else s.mktNominalTempC,
                mktBaselineShelfLifeDays = if (preset.category == PresetCategory.MKT_EXCURSION) preset.baselineShelfLifeDays else s.mktBaselineShelfLifeDays,
                mktSegments = preset.excursionSegments.ifEmpty { s.mktSegments },
                wvtrDrySolidWeightG = if (preset.category == PresetCategory.WVTR_PACKAGING) preset.drySolidWeightG else s.wvtrDrySolidWeightG,
                wvtrInitialMoisturePct = if (preset.category == PresetCategory.WVTR_PACKAGING) preset.initialMoisturePct else s.wvtrInitialMoisturePct,
                wvtrCriticalMoisturePct = if (preset.category == PresetCategory.WVTR_PACKAGING) preset.criticalMoisturePct else s.wvtrCriticalMoisturePct,
                wvtrEquilibriumMoisturePct = if (preset.category == PresetCategory.WVTR_PACKAGING) preset.equilibriumMoisturePct else s.wvtrEquilibriumMoisturePct,
                wvtrRhOutPercent = if (preset.category == PresetCategory.WVTR_PACKAGING) preset.rhOutPercent else s.wvtrRhOutPercent,
                wvtrRhTestDeltaPercent = if (preset.category == PresetCategory.WVTR_PACKAGING) preset.rhTestDeltaPercent else s.wvtrRhTestDeltaPercent,
                wvtrInitialAw = if (preset.category == PresetCategory.WVTR_PACKAGING) preset.initialAw else s.wvtrInitialAw,
                wvtrPackageAreaM2 = if (preset.category == PresetCategory.WVTR_PACKAGING) preset.packageAreaM2 else s.wvtrPackageAreaM2,
                wvtrRateGPerM2Day = if (preset.category == PresetCategory.WVTR_PACKAGING) preset.wvtrGPerM2Day else s.wvtrRateGPerM2Day,
                wvtrTargetShelfLifeDays = if (preset.category == PresetCategory.WVTR_PACKAGING) preset.targetShelfLifeDays else s.wvtrTargetShelfLifeDays,
                weibullPoints = preset.weibullPoints.ifEmpty { s.weibullPoints },
                weibullTargetFailurePercent = if (preset.category == PresetCategory.WEIBULL_SENSORY) preset.targetFailurePercent else s.weibullTargetFailurePercent,
                microN0LogCfu = if (preset.category == PresetCategory.MICROBIAL_SPOILAGE) preset.n0LogCfu else s.microN0LogCfu,
                microNMaxLogCfu = if (preset.category == PresetCategory.MICROBIAL_SPOILAGE) preset.nMaxLogCfu else s.microNMaxLogCfu,
                microLagPhase = if (preset.category == PresetCategory.MICROBIAL_SPOILAGE) preset.lagPhase else s.microLagPhase,
                microMuMax = if (preset.category == PresetCategory.MICROBIAL_SPOILAGE) preset.growthRateLogPerUnit else s.microMuMax,
                microQ10 = if (preset.category == PresetCategory.MICROBIAL_SPOILAGE) preset.q10Value else s.microQ10,
                microRefTempC = if (preset.category == PresetCategory.MICROBIAL_SPOILAGE) preset.refTempC else s.microRefTempC,
                microStorageTempC = if (preset.category == PresetCategory.MICROBIAL_SPOILAGE) preset.nominalTempC else s.microStorageTempC,
                statusMessage = "Loaded preset: ${preset.title}"
            )
        }
    }

    // -----------------------------------------------------------------------
    // Tab 1: Isothermal Actions
    // -----------------------------------------------------------------------

    fun setTimeUnit(unit: TimeUnitOption) = updateAndRecompute { it.copy(timeUnit = unit) }
    fun setIsothermalTempC(tempC: Double) = updateState(recompute = false) { it.copy(isothermalTempC = tempC) }
    fun setSpecLowerFraction(frac: Double) = updateAndRecompute { it.copy(specLowerFraction = frac.coerceIn(0.01, 0.999)) }
    fun setTwoSidedDrift(enabled: Boolean) = updateAndRecompute { it.copy(isTwoSidedDrift = enabled) }
    fun setDriftToleranceFraction(frac: Double) = updateAndRecompute { it.copy(driftToleranceFraction = frac.coerceIn(0.005, 0.90)) }

    fun addIsothermalPoint(time: Double = 0.0, value: Double = 100.0) {
        updateAndRecompute { s ->
            val nextTime = if (time == 0.0 && s.isothermalPoints.isNotEmpty()) {
                (s.isothermalPoints.maxOf { it.time }) + 10.0
            } else time
            val lastVal = s.isothermalPoints.lastOrNull()?.value ?: value
            s.copy(isothermalPoints = s.isothermalPoints + DataPoint(time = nextTime, value = lastVal))
        }
    }

    fun updateIsothermalPoint(id: String, time: Double, value: Double) {
        updateAndRecompute { s ->
            s.copy(isothermalPoints = s.isothermalPoints.map { if (it.id == id) it.copy(time = time, value = value) else it })
        }
    }

    fun removeIsothermalPoint(id: String) {
        updateAndRecompute { s ->
            s.copy(isothermalPoints = s.isothermalPoints.filterNot { it.id == id })
        }
    }

    // -----------------------------------------------------------------------
    // Tab 2: Arrhenius Actions (Direct & Multi-Temperature Groups)
    // -----------------------------------------------------------------------

    fun setArrheniusUseTempGroups(useGroups: Boolean) = updateAndRecompute { it.copy(arrheniusUseTempGroups = useGroups) }
    fun setArrheniusOrder(order: KineticOrder) = updateAndRecompute { it.copy(arrheniusOrder = order) }
    fun setArrheniusStorageTempC(tempC: Double) = updateAndRecompute { it.copy(arrheniusStorageTempC = tempC) }
    fun setArrheniusRateUnit(unit: TimeUnitOption) = updateAndRecompute { it.copy(arrheniusRateUnit = unit) }
    fun setArrheniusC0(c0: Double) = updateAndRecompute { it.copy(arrheniusC0 = c0.coerceAtLeast(0.001)) }

    fun addArrheniusPoint(tempC: Double = 50.0, rateK: Double = 0.01) {
        updateAndRecompute { s ->
            s.copy(arrheniusPoints = s.arrheniusPoints + ArrheniusPoint(tempC = tempC, rateK = rateK))
        }
    }

    fun updateArrheniusPoint(id: String, tempC: Double, rateK: Double) {
        updateAndRecompute { s ->
            s.copy(arrheniusPoints = s.arrheniusPoints.map { if (it.id == id) it.copy(tempC = tempC, rateK = rateK) else it })
        }
    }

    fun removeArrheniusPoint(id: String) {
        updateAndRecompute { s ->
            s.copy(arrheniusPoints = s.arrheniusPoints.filterNot { it.id == id })
        }
    }

    fun addArrheniusTempGroup(tempC: Double = 40.0) {
        updateAndRecompute { s ->
            val group = TempGroupDataset(
                tempC = tempC,
                points = listOf(
                    DataPoint(time = 0.0, value = 100.0),
                    DataPoint(time = 10.0, value = 95.0),
                    DataPoint(time = 20.0, value = 90.0)
                )
            )
            s.copy(arrheniusTempGroups = s.arrheniusTempGroups + group)
        }
    }

    fun updateArrheniusTempGroupTemp(groupId: String, tempC: Double) {
        updateAndRecompute { s ->
            s.copy(arrheniusTempGroups = s.arrheniusTempGroups.map { if (it.id == groupId) it.copy(tempC = tempC) else it })
        }
    }

    fun removeArrheniusTempGroup(groupId: String) {
        updateAndRecompute { s ->
            s.copy(arrheniusTempGroups = s.arrheniusTempGroups.filterNot { it.id == groupId })
        }
    }

    fun addPointToTempGroup(groupId: String, time: Double? = null, value: Double = 90.0) {
        updateAndRecompute { s ->
            s.copy(arrheniusTempGroups = s.arrheniusTempGroups.map { grp ->
                if (grp.id == groupId) {
                    val t = time ?: ((grp.points.maxOfOrNull { it.time } ?: 0.0) + 10.0)
                    grp.copy(points = grp.points + DataPoint(time = t, value = value))
                } else grp
            })
        }
    }

    fun updatePointInTempGroup(groupId: String, pointId: String, time: Double, value: Double) {
        updateAndRecompute { s ->
            s.copy(arrheniusTempGroups = s.arrheniusTempGroups.map { grp ->
                if (grp.id == groupId) {
                    grp.copy(points = grp.points.map { if (it.id == pointId) it.copy(time = time, value = value) else it })
                } else grp
            })
        }
    }

    fun removePointFromTempGroup(groupId: String, pointId: String) {
        updateAndRecompute { s ->
            s.copy(arrheniusTempGroups = s.arrheniusTempGroups.map { grp ->
                if (grp.id == groupId) {
                    grp.copy(points = grp.points.filterNot { it.id == pointId })
                } else grp
            })
        }
    }

    // -----------------------------------------------------------------------
    // Tab 3: Q10 & ASAP Actions + Sync Helpers
    // -----------------------------------------------------------------------

    fun setQ10Value(q10: Double) = updateAndRecompute { it.copy(q10Value = q10) }
    fun setQ10AccelTempC(tempC: Double) = updateAndRecompute { it.copy(q10AccelTempC = tempC) }
    fun setQ10StorageTempC(tempC: Double) = updateAndRecompute { it.copy(q10StorageTempC = tempC) }
    fun setQ10InputDurationDays(days: Double) = updateAndRecompute { it.copy(q10InputDurationDays = days) }
    fun setQ10PredictRealTime(predictRealTime: Boolean) = updateAndRecompute { it.copy(q10PredictRealTime = predictRealTime) }

    fun setAsapUseDirectParams(direct: Boolean) = updateAndRecompute { it.copy(asapUseDirectParams = direct) }
    fun setAsapLnA(lnA: Double) = updateAndRecompute { it.copy(asapLnA = lnA) }
    fun setAsapEaKjPerMol(eaKj: Double) = updateAndRecompute { it.copy(asapEaKjPerMol = eaKj) }
    fun setAsapHumidityB(b: Double) = updateAndRecompute { it.copy(asapHumidityB = b) }
    fun setAsapStorageTempC(tempC: Double) = updateAndRecompute { it.copy(asapStorageTempC = tempC) }
    fun setAsapStorageRhPercent(rh: Double) = updateAndRecompute { it.copy(asapStorageRhPercent = rh.coerceIn(0.0, 100.0)) }
    fun setAsapOrder(order: KineticOrder) = updateAndRecompute { it.copy(asapOrder = order) }

    fun addAsapPoint(tempC: Double = 60.0, rhPercent: Double = 50.0, rateK: Double = 0.002) {
        updateAndRecompute { s ->
            s.copy(asapPoints = s.asapPoints + AsapPoint(tempC = tempC, rhPercent = rhPercent, rateK = rateK))
        }
    }

    fun updateAsapPoint(id: String, tempC: Double, rhPercent: Double, rateK: Double) {
        updateAndRecompute { s ->
            s.copy(asapPoints = s.asapPoints.map {
                if (it.id == id) it.copy(tempC = tempC, rhPercent = rhPercent, rateK = rateK) else it
            })
        }
    }

    fun removeAsapPoint(id: String) {
        updateAndRecompute { s ->
            s.copy(asapPoints = s.asapPoints.filterNot { it.id == id })
        }
    }

    /** Syncs Q₁₀ (25 → 35 °C) directly from the active Arrhenius fit Eₐ. */
    fun syncQ10FromArrheniusEa() {
        val arr = _uiState.value.arrheniusResult
        if (!arr.isValid || arr.eaKjPerMol <= 0.0) {
            _uiState.update { it.copy(statusMessage = "Fit a valid Arrhenius curve first.") }
            return
        }
        val syncedQ10 = ShelfLifeEngine.computeQ10FromEa(arr.eaKjPerMol, 25.0, 35.0)
        updateAndRecompute { s ->
            s.copy(
                q10Value = syncedQ10,
                statusMessage = String.format(Locale.US, "Synced Q₁₀ = %.2f from Arrhenius Eₐ (%.1f kJ/mol)", syncedQ10, arr.eaKjPerMol)
            )
        }
    }

    /** Syncs MKT activation energy Eₐ directly from the active Arrhenius fit. */
    fun syncEaFromArrhenius() {
        val arr = _uiState.value.arrheniusResult
        if (!arr.isValid || arr.eaKjPerMol <= 0.0) {
            _uiState.update { it.copy(statusMessage = "Fit a valid Arrhenius curve first.") }
            return
        }
        updateAndRecompute { s ->
            s.copy(
                mktEaKjPerMol = arr.eaKjPerMol,
                statusMessage = String.format(Locale.US, "Synced MKT Eₐ = %.1f kJ/mol from Arrhenius", arr.eaKjPerMol)
            )
        }
    }

    // -----------------------------------------------------------------------
    // Tab 4: Applied Models Actions (MKT, WVTR, Weibull, Microbial)
    // -----------------------------------------------------------------------

    fun setMktEaKjPerMol(eaKj: Double) = updateAndRecompute { it.copy(mktEaKjPerMol = eaKj) }
    fun setMktNominalTempC(tempC: Double) = updateAndRecompute { it.copy(mktNominalTempC = tempC) }
    fun setMktBaselineShelfLifeDays(days: Double?) = updateAndRecompute { it.copy(mktBaselineShelfLifeDays = days) }

    fun addMktSegment(tempC: Double = 25.0, duration: Double = 12.0, unit: TimeUnitOption = TimeUnitOption.HOURS) {
        updateAndRecompute { s ->
            s.copy(mktSegments = s.mktSegments + ExcursionSegment(tempC = tempC, duration = duration, unit = unit))
        }
    }

    fun updateMktSegment(id: String, tempC: Double, duration: Double, unit: TimeUnitOption) {
        updateAndRecompute { s ->
            s.copy(mktSegments = s.mktSegments.map {
                if (it.id == id) it.copy(tempC = tempC, duration = duration, unit = unit) else it
            })
        }
    }

    fun removeMktSegment(id: String) {
        updateAndRecompute { s ->
            s.copy(mktSegments = s.mktSegments.filterNot { it.id == id })
        }
    }

    fun updateWvtrParams(
        drySolidWeightG: Double? = null,
        initialMoisturePct: Double? = null,
        criticalMoisturePct: Double? = null,
        equilibriumMoisturePct: Double? = null,
        rhOutPercent: Double? = null,
        rhTestDeltaPercent: Double? = null,
        initialAw: Double? = null,
        packageAreaM2: Double? = null,
        wvtrRateGPerM2Day: Double? = null,
        targetShelfLifeDays: Double? = null,
        updateTargetExplicitly: Boolean = false
    ) {
        updateAndRecompute { s ->
            s.copy(
                wvtrDrySolidWeightG = drySolidWeightG ?: s.wvtrDrySolidWeightG,
                wvtrInitialMoisturePct = initialMoisturePct ?: s.wvtrInitialMoisturePct,
                wvtrCriticalMoisturePct = criticalMoisturePct ?: s.wvtrCriticalMoisturePct,
                wvtrEquilibriumMoisturePct = equilibriumMoisturePct ?: s.wvtrEquilibriumMoisturePct,
                wvtrRhOutPercent = rhOutPercent ?: s.wvtrRhOutPercent,
                wvtrRhTestDeltaPercent = rhTestDeltaPercent ?: s.wvtrRhTestDeltaPercent,
                wvtrInitialAw = initialAw ?: s.wvtrInitialAw,
                wvtrPackageAreaM2 = packageAreaM2 ?: s.wvtrPackageAreaM2,
                wvtrRateGPerM2Day = wvtrRateGPerM2Day ?: s.wvtrRateGPerM2Day,
                wvtrTargetShelfLifeDays = if (updateTargetExplicitly) targetShelfLifeDays else s.wvtrTargetShelfLifeDays
            )
        }
    }

    fun setWeibullTargetFailurePercent(pct: Double) =
        updateAndRecompute { it.copy(weibullTargetFailurePercent = pct.coerceIn(1.0, 99.0)) }

    fun addWeibullPoint(time: Double = 10.0, percentFailed: Double = 25.0) {
        updateAndRecompute { s ->
            val nextTime = if (time == 10.0 && s.weibullPoints.isNotEmpty()) {
                s.weibullPoints.maxOf { it.time } + 4.0
            } else time
            s.copy(weibullPoints = s.weibullPoints + WeibullPoint(time = nextTime, percentFailed = percentFailed))
        }
    }

    fun updateWeibullPoint(id: String, time: Double, percentFailed: Double) {
        updateAndRecompute { s ->
            s.copy(weibullPoints = s.weibullPoints.map {
                if (it.id == id) it.copy(time = time, percentFailed = percentFailed) else it
            })
        }
    }

    fun removeWeibullPoint(id: String) {
        updateAndRecompute { s ->
            s.copy(weibullPoints = s.weibullPoints.filterNot { it.id == id })
        }
    }

    fun updateMicrobialParams(
        n0LogCfu: Double? = null,
        nMaxLogCfu: Double? = null,
        lagPhase: Double? = null,
        muMax: Double? = null,
        useDoublingTime: Boolean? = null,
        doublingTime: Double? = null,
        useQ10Shift: Boolean? = null,
        q10: Double? = null,
        refTempC: Double? = null,
        storageTempC: Double? = null
    ) {
        updateAndRecompute { s ->
            s.copy(
                microN0LogCfu = n0LogCfu ?: s.microN0LogCfu,
                microNMaxLogCfu = nMaxLogCfu ?: s.microNMaxLogCfu,
                microLagPhase = lagPhase ?: s.microLagPhase,
                microMuMax = muMax ?: s.microMuMax,
                microUseDoublingTime = useDoublingTime ?: s.microUseDoublingTime,
                microDoublingTime = doublingTime ?: s.microDoublingTime,
                microUseQ10Shift = useQ10Shift ?: s.microUseQ10Shift,
                microQ10 = q10 ?: s.microQ10,
                microRefTempC = refTempC ?: s.microRefTempC,
                microStorageTempC = storageTempC ?: s.microStorageTempC
            )
        }
    }

    // -----------------------------------------------------------------------
    // Sharing & CSV Export
    // -----------------------------------------------------------------------

    fun generateShareReportText(): String = buildString {
        val s = _uiState.value
        val u = s.timeUnit.shortLabel
        appendLine("Kinetic Shelf-Life & Stability — LabRAC")
        appendLine("Study: ${s.studyTitle} [${s.domain.label}]")
        if (s.studyNotes.isNotBlank()) appendLine("Notes: ${s.studyNotes}")
        appendLine()

        val bestIso = s.isothermalResult.fits.firstOrNull { it.isRecommended }
        if (bestIso != null && bestIso.isValid) {
            appendLine("— Isothermal Fit (${bestIso.order.label}, ${fmt(s.isothermalTempC, 1)} °C) —")
            appendLine("k = ${fmtSci(bestIso.k)} $u⁻¹ | C₀ = ${fmt(bestIso.fittedC0, 2)} | R² = ${fmt(bestIso.rSquared, 4)}")
            appendLine("AICc = ${fmt(bestIso.aicc, 2)} | RMSE = ${fmt(bestIso.rmse, 3)}")
            bestIso.shelfLifePoint?.let { appendLine("Point t_spec = ${fmt(it, 2)} $u") }
            bestIso.shelfLifeLcb95?.let {
                val label = if (s.isTwoSidedDrift) "CLSI EP25 95% Drift Limit" else "ICH Q1E 95% LCB (t₉₀)"
                appendLine("$label = ${fmt(it, 2)} $u")
            }
            bestIso.halfLife?.let { appendLine("Half-life t₁/₂ = ${fmt(it, 2)} $u") }
            appendLine()
        }

        if (s.arrheniusResult.isValid) {
            val a = s.arrheniusResult
            appendLine("— Arrhenius Extrapolation (${fmt(s.arrheniusStorageTempC, 1)} °C) —")
            appendLine("Eₐ = ${fmt(a.eaKjPerMol, 2)} kJ/mol (${fmt(a.eaKcalPerMol, 2)} kcal/mol) | R² = ${fmt(a.rSquared, 4)}")
            appendLine("ln A = ${fmt(a.lnA, 3)} | Effective Q₁₀ = ${fmt(a.effectiveQ10, 2)}")
            a.shelfLifeDays?.let { appendLine("Predicted t₉₀ at ${fmt(s.arrheniusStorageTempC, 1)} °C = ${fmt(it, 1)} d") }
            appendLine()
        }

        if (s.q10Result.isValid) {
            val q = s.q10Result
            appendLine("— Q₁₀ Accelerated Aging (ASTM F1980) —")
            appendLine("Q₁₀ = ${fmt(s.q10Value, 2)} | ${fmt(s.q10AccelTempC, 1)} °C vs ${fmt(s.q10StorageTempC, 1)} °C | AF = ${fmt(q.accelerationFactor, 2)}×")
            appendLine("Equivalent duration = ${fmt(q.resultDurationDays, 1)} d")
            appendLine()
        }

        if (s.asapResult.isValid) {
            val asap = s.asapResult
            appendLine("— ASAP Moisture-Humidity Model —")
            appendLine("Eₐ = ${fmt(asap.eaKjPerMol, 2)} kJ/mol | B = ${fmt(asap.humidityCoeffB, 4)} | R² = ${fmt(asap.rSquared, 4)}")
            asap.shelfLifeDays?.let { appendLine("Predicted shelf-life (${fmt(s.asapStorageTempC, 1)} °C / ${fmt(s.asapStorageRhPercent, 0)}% RH) = ${fmt(it, 1)} d") }
            appendLine()
        }

        if (s.mktResult.isValid) {
            val m = s.mktResult
            appendLine("— Weighted MKT (USP <1079>) —")
            appendLine("MKT = ${fmt(m.mktCelsius, 2)} °C (Arithmetic Mean = ${fmt(m.arithmeticMeanCelsius, 2)} °C)")
            appendLine("Nominal days consumed = ${fmt(m.equivalentNominalDays, 2)} d")
            m.remainingShelfLifeDays?.let { appendLine("Remaining shelf-life = ${fmt(it, 1)} d") }
            appendLine()
        }

        if (s.wvtrResult.isValid) {
            val w = s.wvtrResult
            appendLine("— Packaging WVTR (Labuza) —")
            appendLine("Shelf-life = ${fmt(w.shelfLifeDays, 1)} d | Critical gain = ${fmt(w.criticalWaterGainGrams, 2)} g")
            w.requiredMaxWvtrForTarget?.let { appendLine("Max WVTR for target = ${fmt(it, 3)} g/(m²·d)") }
            appendLine()
        }

        if (s.weibullResult.isValid) {
            val wb = s.weibullResult
            appendLine("— Weibull Failure / Sensory —")
            appendLine("β = ${fmt(wb.beta, 2)} (${wb.failureModeLabel}) | η = ${fmt(wb.eta, 2)} | R² = ${fmt(wb.rSquared, 4)}")
            appendLine("B₁₀ = ${fmt(wb.b10, 2)} | B₅₀ = ${fmt(wb.b50, 2)}")
            appendLine()
        }

        if (s.microbialResult.isValid) {
            val mc = s.microbialResult
            appendLine("— Microbial Spoilage —")
            appendLine("t_spoil = ${fmt(mc.spoilageTime, 2)} ${s.timeUnit.shortLabel} | Effective μ_max = ${fmt(mc.effectiveGrowthRate, 3)} log₁₀/unit")
        }
    }

    fun generateCsvExport(): String = buildString {
        val s = _uiState.value
        appendLine("Study,${s.studyTitle.replace(",", ";")}")
        appendLine("Domain,${s.domain.label}")
        appendLine("TimeUnit,${s.timeUnit.shortLabel}")
        appendLine()
        appendLine("# Isothermal Data")
        appendLine("Time_${s.timeUnit.shortLabel},Value")
        s.isothermalPoints.sortedBy { it.time }.forEach { pt ->
            appendLine(String.format(Locale.US, "%.4f,%.4f", pt.time, pt.value))
        }
        appendLine()
        appendLine("# Arrhenius Data")
        appendLine("Temp_C,Rate_k")
        s.arrheniusPoints.sortedBy { it.tempC }.forEach { pt ->
            appendLine(String.format(Locale.US, "%.2f,%.8f", pt.tempC, pt.rateK))
        }
        appendLine()
        appendLine("# ASAP Data")
        appendLine("Temp_C,RH_pct,Rate_k")
        s.asapPoints.forEach { pt ->
            appendLine(String.format(Locale.US, "%.2f,%.2f,%.8f", pt.tempC, pt.rhPercent, pt.rateK))
        }
        appendLine()
        appendLine("# MKT Excursion Segments")
        appendLine("Temp_C,Duration,Unit")
        s.mktSegments.forEach { seg ->
            appendLine(String.format(Locale.US, "%.2f,%.3f,%s", seg.tempC, seg.duration, seg.unit.shortLabel))
        }
        appendLine()
        appendLine("# Weibull Failure Data")
        appendLine("Time,Percent_Failed")
        s.weibullPoints.sortedBy { it.time }.forEach { pt ->
            appendLine(String.format(Locale.US, "%.3f,%.2f", pt.time, pt.percentFailed))
        }
    }

    // -----------------------------------------------------------------------
    // Persistence Helpers
    // -----------------------------------------------------------------------

    fun saveNow() {
        val wsStore = store ?: return
        val current = _uiState.value
        if (!current.isInitialized || current.activeStudyId.isBlank()) return
        saveJob?.cancel()
        val index = buildIndexSnapshot(current)
        ioPersistScope.launch {
            wsStore.saveIndex(index)
        }
        _uiState.update { it.copy(studies = index.studies, isSavedIndicatorVisible = true) }
    }

    private fun scheduleSave() {
        val wsStore = store ?: return
        if (!_uiState.value.isInitialized) return
        saveJob?.cancel()
        _uiState.update { it.copy(isSavedIndicatorVisible = false) }
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(300L)
            val index = buildIndexSnapshot(_uiState.value)
            wsStore.saveIndex(index)
            _uiState.update { it.copy(studies = index.studies, isSavedIndicatorVisible = true) }
        }
    }

    private fun updateAndRecompute(transform: (ShelfLifeUiState) -> ShelfLifeUiState) {
        updateState(recompute = true, transform = transform)
    }

    private fun updateState(recompute: Boolean, transform: (ShelfLifeUiState) -> ShelfLifeUiState) {
        _uiState.update { current ->
            val transformed = transform(current)
            val next = if (recompute) recomputeAll(transformed) else transformed
            next.copy(studies = mergeActiveIntoList(next))
        }
        scheduleSave()
    }

    private fun buildIndexSnapshot(state: ShelfLifeUiState): ShelfLifeWorkspaceIndex =
        ShelfLifeWorkspaceIndex(
            activeStudyId = state.activeStudyId.takeIf { it.isNotBlank() },
            studies = mergeActiveIntoList(state).sortedByDescending { it.updatedAtMillis }
        )

    private fun mergeActiveIntoList(state: ShelfLifeUiState): List<ShelfLifeStudyProfile> {
        if (state.activeStudyId.isBlank()) return state.studies
        val activeProfile = profileFromState(state)
        val exists = state.studies.any { it.id == state.activeStudyId }
        return if (exists) {
            state.studies.map { if (it.id == state.activeStudyId) activeProfile else it }
        } else {
            listOf(activeProfile) + state.studies
        }
    }

    private fun profileFromState(s: ShelfLifeUiState): ShelfLifeStudyProfile {
        val existing = s.studies.firstOrNull { it.id == s.activeStudyId }
        return ShelfLifeStudyProfile(
            id = s.activeStudyId.ifBlank { "sl_${UUID.randomUUID().toString().take(8)}" },
            title = s.studyTitle,
            domainName = s.domain.name,
            notes = s.studyNotes,
            createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
            updatedAtMillis = System.currentTimeMillis(),
            selectedTab = s.selectedTab,
            appliedSubTab = s.appliedSubTab,
            timeUnitName = s.timeUnit.name,
            isothermalTempC = s.isothermalTempC,
            specLowerFraction = s.specLowerFraction,
            isTwoSidedDrift = s.isTwoSidedDrift,
            driftToleranceFraction = s.driftToleranceFraction,
            isothermalPoints = s.isothermalPoints,
            arrheniusUseTempGroups = s.arrheniusUseTempGroups,
            arrheniusOrderName = s.arrheniusOrder.name,
            arrheniusStorageTempC = s.arrheniusStorageTempC,
            arrheniusRateUnitName = s.arrheniusRateUnit.name,
            arrheniusC0 = s.arrheniusC0,
            arrheniusPoints = s.arrheniusPoints,
            arrheniusTempGroups = s.arrheniusTempGroups,
            q10Value = s.q10Value,
            q10AccelTempC = s.q10AccelTempC,
            q10StorageTempC = s.q10StorageTempC,
            q10InputDurationDays = s.q10InputDurationDays,
            q10PredictRealTime = s.q10PredictRealTime,
            asapUseDirectParams = s.asapUseDirectParams,
            asapLnA = s.asapLnA,
            asapEaKjPerMol = s.asapEaKjPerMol,
            asapHumidityB = s.asapHumidityB,
            asapStorageTempC = s.asapStorageTempC,
            asapStorageRhPercent = s.asapStorageRhPercent,
            asapOrderName = s.asapOrder.name,
            asapPoints = s.asapPoints,
            mktEaKjPerMol = s.mktEaKjPerMol,
            mktNominalTempC = s.mktNominalTempC,
            mktBaselineShelfLifeDays = s.mktBaselineShelfLifeDays,
            mktSegments = s.mktSegments,
            wvtrDrySolidWeightG = s.wvtrDrySolidWeightG,
            wvtrInitialMoisturePct = s.wvtrInitialMoisturePct,
            wvtrCriticalMoisturePct = s.wvtrCriticalMoisturePct,
            wvtrEquilibriumMoisturePct = s.wvtrEquilibriumMoisturePct,
            wvtrRhOutPercent = s.wvtrRhOutPercent,
            wvtrRhTestDeltaPercent = s.wvtrRhTestDeltaPercent,
            wvtrInitialAw = s.wvtrInitialAw,
            wvtrPackageAreaM2 = s.wvtrPackageAreaM2,
            wvtrRateGPerM2Day = s.wvtrRateGPerM2Day,
            wvtrTargetShelfLifeDays = s.wvtrTargetShelfLifeDays,
            weibullTargetFailurePercent = s.weibullTargetFailurePercent,
            weibullPoints = s.weibullPoints,
            microN0LogCfu = s.microN0LogCfu,
            microNMaxLogCfu = s.microNMaxLogCfu,
            microLagPhase = s.microLagPhase,
            microMuMax = s.microMuMax,
            microUseDoublingTime = s.microUseDoublingTime,
            microDoublingTime = s.microDoublingTime,
            microUseQ10Shift = s.microUseQ10Shift,
            microQ10 = s.microQ10,
            microRefTempC = s.microRefTempC,
            microStorageTempC = s.microStorageTempC
        )
    }

    private fun stateFromProfile(
        p: ShelfLifeStudyProfile,
        studies: List<ShelfLifeStudyProfile>,
        isInitialized: Boolean
    ): ShelfLifeUiState = ShelfLifeUiState(
        isInitialized = isInitialized,
        studies = studies,
        activeStudyId = p.id,
        isSavedIndicatorVisible = true,
        studyTitle = p.title,
        studyNotes = p.notes,
        domain = p.resolveDomain(),
        selectedTab = p.selectedTab.coerceIn(0, 3),
        appliedSubTab = p.appliedSubTab.coerceIn(0, 3),
        timeUnit = p.resolveTimeUnit(),
        isothermalTempC = p.isothermalTempC,
        specLowerFraction = p.specLowerFraction,
        isTwoSidedDrift = p.isTwoSidedDrift,
        driftToleranceFraction = p.driftToleranceFraction,
        isothermalPoints = p.isothermalPoints,
        arrheniusUseTempGroups = p.arrheniusUseTempGroups,
        arrheniusOrder = p.resolveArrheniusOrder(),
        arrheniusStorageTempC = p.arrheniusStorageTempC,
        arrheniusRateUnit = p.resolveArrheniusRateUnit(),
        arrheniusC0 = p.arrheniusC0,
        arrheniusPoints = p.arrheniusPoints,
        arrheniusTempGroups = p.arrheniusTempGroups,
        q10Value = p.q10Value,
        q10AccelTempC = p.q10AccelTempC,
        q10StorageTempC = p.q10StorageTempC,
        q10InputDurationDays = p.q10InputDurationDays,
        q10PredictRealTime = p.q10PredictRealTime,
        asapUseDirectParams = p.asapUseDirectParams,
        asapLnA = p.asapLnA,
        asapEaKjPerMol = p.asapEaKjPerMol,
        asapHumidityB = p.asapHumidityB,
        asapStorageTempC = p.asapStorageTempC,
        asapStorageRhPercent = p.asapStorageRhPercent,
        asapOrder = p.resolveAsapOrder(),
        asapPoints = p.asapPoints,
        mktEaKjPerMol = p.mktEaKjPerMol,
        mktNominalTempC = p.mktNominalTempC,
        mktBaselineShelfLifeDays = p.mktBaselineShelfLifeDays,
        mktSegments = p.mktSegments,
        wvtrDrySolidWeightG = p.wvtrDrySolidWeightG,
        wvtrInitialMoisturePct = p.wvtrInitialMoisturePct,
        wvtrCriticalMoisturePct = p.wvtrCriticalMoisturePct,
        wvtrEquilibriumMoisturePct = p.wvtrEquilibriumMoisturePct,
        wvtrRhOutPercent = p.wvtrRhOutPercent,
        wvtrRhTestDeltaPercent = p.wvtrRhTestDeltaPercent,
        wvtrInitialAw = p.wvtrInitialAw,
        wvtrPackageAreaM2 = p.wvtrPackageAreaM2,
        wvtrRateGPerM2Day = p.wvtrRateGPerM2Day,
        wvtrTargetShelfLifeDays = p.wvtrTargetShelfLifeDays,
        weibullTargetFailurePercent = p.weibullTargetFailurePercent,
        weibullPoints = p.weibullPoints,
        microN0LogCfu = p.microN0LogCfu,
        microNMaxLogCfu = p.microNMaxLogCfu,
        microLagPhase = p.microLagPhase,
        microMuMax = p.microMuMax,
        microUseDoublingTime = p.microUseDoublingTime,
        microDoublingTime = p.microDoublingTime,
        microUseQ10Shift = p.microUseQ10Shift,
        microQ10 = p.microQ10,
        microRefTempC = p.microRefTempC,
        microStorageTempC = p.microStorageTempC
    )

    private fun recomputeAll(s: ShelfLifeUiState): ShelfLifeUiState {
        val baselineValue = s.isothermalPoints.minByOrNull { it.time }?.value ?: 100.0
        val specLower = if (s.isTwoSidedDrift) {
            baselineValue * (1.0 - s.driftToleranceFraction)
        } else {
            baselineValue * s.specLowerFraction
        }
        val specUpper = if (s.isTwoSidedDrift) {
            baselineValue * (1.0 + s.driftToleranceFraction)
        } else null

        val isoRes = ShelfLifeEngine.analyzeIsothermal(
            points = s.isothermalPoints,
            specLowerValue = specLower,
            specUpperValue = specUpper,
            isTwoSided = s.isTwoSidedDrift
        )

        val arrRes = if (s.arrheniusUseTempGroups) {
            ShelfLifeEngine.analyzeArrheniusFromGroups(
                groups = s.arrheniusTempGroups,
                order = s.arrheniusOrder,
                storageTempC = s.arrheniusStorageTempC,
                specFraction = s.specLowerFraction,
                rateTimeUnit = s.arrheniusRateUnit
            )
        } else {
            ShelfLifeEngine.analyzeArrhenius(
                points = s.arrheniusPoints,
                storageTempC = s.arrheniusStorageTempC,
                order = s.arrheniusOrder,
                c0 = s.arrheniusC0,
                specFraction = s.specLowerFraction,
                rateTimeUnit = s.arrheniusRateUnit
            )
        }

        val q10Res = ShelfLifeEngine.calculateQ10(
            q10 = s.q10Value,
            accelTempC = s.q10AccelTempC,
            storageTempC = s.q10StorageTempC,
            inputDurationDays = s.q10InputDurationDays,
            domain = s.domain,
            predictRealTimeFromAccel = s.q10PredictRealTime
        )

        val asapRes = if (s.asapUseDirectParams) {
            ShelfLifeEngine.predictAsapDirect(
                lnA = s.asapLnA,
                eaKjPerMol = s.asapEaKjPerMol,
                humidityCoeffB = s.asapHumidityB,
                storageTempC = s.asapStorageTempC,
                storageRhPercent = s.asapStorageRhPercent,
                order = s.asapOrder,
                c0 = 100.0,
                specFraction = s.specLowerFraction
            )
        } else {
            ShelfLifeEngine.analyzeAsapRegression(
                points = s.asapPoints,
                storageTempC = s.asapStorageTempC,
                storageRhPercent = s.asapStorageRhPercent,
                order = s.asapOrder,
                c0 = 100.0,
                specFraction = s.specLowerFraction
            )
        }

        val mktRes = ShelfLifeEngine.calculateWeightedMkt(
            segments = s.mktSegments,
            eaKjPerMol = s.mktEaKjPerMol,
            nominalTempC = s.mktNominalTempC,
            baselineShelfLifeDays = s.mktBaselineShelfLifeDays
        )

        val wvtrRes = ShelfLifeEngine.calculateLabuzaWvtr(
            drySolidWeightG = s.wvtrDrySolidWeightG,
            initialMoisturePct = s.wvtrInitialMoisturePct,
            criticalMoisturePct = s.wvtrCriticalMoisturePct,
            equilibriumMoisturePct = s.wvtrEquilibriumMoisturePct,
            rhOutPercent = s.wvtrRhOutPercent,
            rhTestDeltaPercent = s.wvtrRhTestDeltaPercent,
            initialAw = s.wvtrInitialAw,
            packageAreaM2 = s.wvtrPackageAreaM2,
            wvtrGPerM2Day = s.wvtrRateGPerM2Day,
            targetShelfLifeDays = s.wvtrTargetShelfLifeDays
        )

        val weibullRes = ShelfLifeEngine.analyzeWeibull(
            points = s.weibullPoints,
            targetFailurePercent = s.weibullTargetFailurePercent
        )

        val microRes = ShelfLifeEngine.calculateMicrobialSpoilage(
            n0LogCfu = s.microN0LogCfu,
            nMaxLogCfu = s.microNMaxLogCfu,
            lagPhase = s.microLagPhase,
            muMaxLogPerUnit = if (s.microUseDoublingTime) null else s.microMuMax,
            doublingTime = if (s.microUseDoublingTime) s.microDoublingTime else null,
            q10 = if (s.microUseQ10Shift) s.microQ10 else null,
            refTempC = s.microRefTempC,
            storageTempC = s.microStorageTempC
        )

        return s.copy(
            isothermalResult = isoRes,
            arrheniusResult = arrRes,
            q10Result = q10Res,
            asapResult = asapRes,
            mktResult = mktRes,
            wvtrResult = wvtrRes,
            weibullResult = weibullRes,
            microbialResult = microRes
        )
    }

    private fun fmt(v: Double, decimals: Int): String =
        if (v.isFinite()) String.format(Locale.US, "%.${decimals}f", v) else "—"

    private fun fmtSci(v: Double): String =
        if (!v.isFinite()) "—"
        else if (kotlin.math.abs(v) < 0.001 || kotlin.math.abs(v) >= 10000.0) {
            String.format(Locale.US, "%.3e", v)
        } else {
            String.format(Locale.US, "%.5f", v)
        }
}
