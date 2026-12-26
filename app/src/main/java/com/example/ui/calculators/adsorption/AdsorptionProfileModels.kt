package com.example.ui.calculators.adsorption

import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

/** The 4 dedicated, single-purpose experiment profile types. */
enum class ExperimentProfileType(
    val displayTitle: String,
    val badgeLabel: String,
    val defaultNamePrefix: String,
    val isAdsorptionFamily: Boolean
) {
    ADSORPTION_KINETICS(
        displayTitle = "Adsorption Kinetics / Photocatalysis",
        badgeLabel = "Adsorption Kinetics",
        defaultNamePrefix = "Adsorption Kinetics",
        isAdsorptionFamily = true
    ),
    ADSORPTION_ISOTHERM(
        displayTitle = "Adsorption Isotherm",
        badgeLabel = "Adsorption Isotherm",
        defaultNamePrefix = "Adsorption Isotherm",
        isAdsorptionFamily = true
    ),
    DRUG_LOADING(
        displayTitle = "Drug Loading (EE% & DL%)",
        badgeLabel = "Drug Loading",
        defaultNamePrefix = "Drug Loading",
        isAdsorptionFamily = false
    ),
    DRUG_RELEASE(
        displayTitle = "Drug Release Kinetics",
        badgeLabel = "Drug Release",
        defaultNamePrefix = "Drug Release",
        isAdsorptionFamily = false
    );

    val mappedTab: AdsorptionLabTab
        get() = when (this) {
            ADSORPTION_KINETICS, ADSORPTION_ISOTHERM -> AdsorptionLabTab.ADSORPTION_DEGRADATION
            DRUG_LOADING, DRUG_RELEASE -> AdsorptionLabTab.DRUG_LOADING_RELEASE
        }

    val mappedSubMode: AdsorptionSubMode
        get() = when (this) {
            ADSORPTION_ISOTHERM -> AdsorptionSubMode.ISOTHERM
            else -> AdsorptionSubMode.KINETICS_DEGRADATION
        }
}

/** Optional category filter chips on the Profiles Archive landing screen. */
enum class ProfileArchiveFilter(val label: String) {
    ALL("All"),
    ADSORPTION("Adsorption"),
    DRUG_LOADING("Drug Loading"),
    DRUG_RELEASE("Drug Release");

    fun matches(type: ExperimentProfileType): Boolean = when (this) {
        ALL -> true
        ADSORPTION -> type.isAdsorptionFamily
        DRUG_LOADING -> type == ExperimentProfileType.DRUG_LOADING
        DRUG_RELEASE -> type == ExperimentProfileType.DRUG_RELEASE
    }
}

/**
 * Persisted experiment profile containing all setup parameters, calibration settings,
 * raw rows, and lightweight summary metadata for archive cards.
 */
data class AdsorptionProfileRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: ExperimentProfileType,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),

    // Shared calibration config
    val calibration: CalibrationConfig = CalibrationConfig(),

    // Adsorption / Degradation state
    val volumeMlInput: String = "100",
    val massInput: String = "25",
    val massUnit: MassUnit = MassUnit.MG,
    val concUnit: ConcUnit = ConcUnit.MG_PER_L,
    val timeUnit: TimeUnit = TimeUnit.MIN,
    val c0Input: String = "",
    val c0DfOverrideInput: String = "",
    val kineticRows: List<KineticRowInput> = emptyList(),
    val isothermRows: List<IsothermRowInput> = emptyList(),
    val kineticsChartView: KineticsChartView = KineticsChartView.REMOVAL_VS_TIME,
    val isothermChartView: IsothermChartView = IsothermChartView.QE_VS_CE,

    // Drug Loading state
    val drugMassUnit: DrugMassUnit = DrugMassUnit.MG,
    val initialDrugInput: String = "",
    val carrierMassMgInput: String = "",
    val freeDrugMode: FreeDrugMode = FreeDrugMode.SUPERNATANT_CONC,
    val freeDrugDirectInput: String = "",
    val supVolumeMlInput: String = "",
    val supMeasuredInput: String = "",
    val supDfOverrideInput: String = "",
    val dlDenominatorMode: DlDenominatorMode = DlDenominatorMode.TOTAL_LOADED_CARRIER,

    // Drug Release state
    val releaseM0Input: String = "",
    val releaseVTotalMlInput: String = "50",
    val releaseVSampleMlInput: String = "2",
    val releaseTimeUnit: TimeUnit = TimeUnit.H,
    val releaseGeometry: ReleaseGeometry = ReleaseGeometry.SPHERE,
    val releaseChartView: ReleaseChartView = ReleaseChartView.CUMULATIVE_RELEASE,
    val releaseRows: List<ReleaseRowInput> = emptyList(),

    // Pre-computed summary metadata for instant archive rendering
    val pointCount: Int = 0,
    val summaryPill: String = "Empty profile",
    val cachedLoadedDrugMg: Double? = null
)

/**
 * SharedPreferences JSON storage helper matching the project's existing persistence pattern
 * (`calibration_sessions_prefs`, `lab_calc_sheets_prefs`, etc.).
 */
object AdsorptionProfileStorage {

    const val PREFS_NAME = "adsorption_release_profiles_prefs"
    const val PROFILES_KEY = "saved_experiment_profiles"

    private val gson = Gson()
    private val listType = object : TypeToken<List<AdsorptionProfileRecord>>() {}.type

    fun decodeProfiles(json: String?): List<AdsorptionProfileRecord> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val decoded: List<AdsorptionProfileRecord>? = gson.fromJson(json, listType)
            decoded.orEmpty().sortedByDescending { it.updatedAtMillis }
        }.getOrDefault(emptyList())
    }

    fun encodeProfiles(profiles: List<AdsorptionProfileRecord>): String {
        return gson.toJson(profiles)
    }

    fun loadProfiles(prefs: SharedPreferences?): List<AdsorptionProfileRecord> {
        if (prefs == null) return emptyList()
        return decodeProfiles(prefs.getString(PROFILES_KEY, null))
    }

    fun saveProfiles(prefs: SharedPreferences?, profiles: List<AdsorptionProfileRecord>) {
        prefs?.edit()?.putString(PROFILES_KEY, encodeProfiles(profiles))?.apply()
    }

    /** Generates a clean default title when the user leaves the profile title field blank. */
    fun generateDefaultTitle(
        type: ExperimentProfileType,
        existingProfiles: List<AdsorptionProfileRecord>
    ): String {
        val count = existingProfiles.count { it.type == type } + 1
        return "${type.defaultNamePrefix} #$count"
    }

    /** Computes a compact human-readable summary pill for an archive card. */
    fun buildSummaryPill(state: AdsorptionReleaseUiState, type: ExperimentProfileType): Pair<Int, String> {
        return when (type) {
            ExperimentProfileType.ADSORPTION_KINETICS -> {
                val count = state.computedKineticRows.size
                val r2 = state.kineticsFit.bestR2
                val text = when {
                    count == 0 -> "No data yet"
                    r2 != null -> "$count pts • R² ${AdsorptionMathEngine.formatR2(r2)}"
                    else -> "$count pt${if (count == 1) "" else "s"}"
                }
                count to text
            }
            ExperimentProfileType.ADSORPTION_ISOTHERM -> {
                val count = state.computedIsothermRows.size
                val r2 = state.isothermFit.bestR2
                val text = when {
                    count == 0 -> "No data yet"
                    r2 != null -> "$count pts • R² ${AdsorptionMathEngine.formatR2(r2)}"
                    else -> "$count pt${if (count == 1) "" else "s"}"
                }
                count to text
            }
            ExperimentProfileType.DRUG_LOADING -> {
                val ee = state.drugRelease.loadingResult.eePercent
                val dl = state.drugRelease.loadingResult.dlPercent
                val text = when {
                    ee != null && dl != null ->
                        "EE ${AdsorptionMathEngine.formatValue(ee, 1)}% • DL ${AdsorptionMathEngine.formatValue(dl, 1)}%"
                    ee != null -> "EE ${AdsorptionMathEngine.formatValue(ee, 1)}%"
                    else -> "Setup needed"
                }
                val count = if (ee != null) 1 else 0
                count to text
            }
            ExperimentProfileType.DRUG_RELEASE -> {
                val count = state.drugRelease.computedReleaseRows.size
                val r2 = state.drugRelease.releaseFit.bestR2
                val text = when {
                    count == 0 -> "No data yet"
                    r2 != null -> "$count pts • R² ${AdsorptionMathEngine.formatR2(r2)}"
                    else -> "$count pt${if (count == 1) "" else "s"}"
                }
                count to text
            }
        }
    }

    /** Captures the live ViewModel UI state into a persistable [AdsorptionProfileRecord]. */
    fun snapshotFromState(
        id: String,
        title: String,
        type: ExperimentProfileType,
        createdAtMillis: Long,
        state: AdsorptionReleaseUiState,
        nowMillis: Long = System.currentTimeMillis()
    ): AdsorptionProfileRecord {
        val dr = state.drugRelease
        val (count, pill) = buildSummaryPill(state, type)
        return AdsorptionProfileRecord(
            id = id,
            title = title,
            type = type,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = nowMillis,
            calibration = state.calibration,
            volumeMlInput = state.volumeMlInput,
            massInput = state.massInput,
            massUnit = state.massUnit,
            concUnit = state.concUnit,
            timeUnit = state.timeUnit,
            c0Input = state.c0Input,
            c0DfOverrideInput = state.c0DfOverrideInput,
            kineticRows = state.kineticRows,
            isothermRows = state.isothermRows,
            kineticsChartView = state.kineticsChartView,
            isothermChartView = state.isothermChartView,
            drugMassUnit = dr.drugMassUnit,
            initialDrugInput = dr.initialDrugInput,
            carrierMassMgInput = dr.carrierMassMgInput,
            freeDrugMode = dr.freeDrugMode,
            freeDrugDirectInput = dr.freeDrugDirectInput,
            supVolumeMlInput = dr.supVolumeMlInput,
            supMeasuredInput = dr.supMeasuredInput,
            supDfOverrideInput = dr.supDfOverrideInput,
            dlDenominatorMode = dr.dlDenominatorMode,
            releaseM0Input = dr.releaseM0Input,
            releaseVTotalMlInput = dr.releaseVTotalMlInput,
            releaseVSampleMlInput = dr.releaseVSampleMlInput,
            releaseTimeUnit = dr.releaseTimeUnit,
            releaseGeometry = dr.releaseGeometry,
            releaseChartView = dr.releaseChartView,
            releaseRows = dr.releaseRows,
            pointCount = count,
            summaryPill = pill,
            cachedLoadedDrugMg = dr.loadingResult.mLoadedMg
        )
    }
}
