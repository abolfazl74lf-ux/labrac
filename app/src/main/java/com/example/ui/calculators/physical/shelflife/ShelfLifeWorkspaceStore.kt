package com.example.ui.calculators.physical.shelflife

import android.content.Context
import com.google.gson.Gson
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Persisted record for a single **Kinetic Shelf-Life & Stability** study.
 * Uses primitive fields and nullable defaults so older saved JSON remains backward compatible.
 */
data class ShelfLifeStudyProfile(
    val id: String = "sl_${UUID.randomUUID().toString().take(8)}",
    val title: String = "Untitled Study",
    val domainName: String = StabilityDomain.PHARMA.name,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val selectedTab: Int = 0,
    val appliedSubTab: Int = 0,
    // Tab 1: Isothermal
    val timeUnitName: String = TimeUnitOption.DAYS.name,
    val isothermalTempC: Double = 40.0,
    val specLowerFraction: Double = 0.90,
    val isTwoSidedDrift: Boolean = false,
    val driftToleranceFraction: Double = 0.10,
    val isothermalPoints: List<DataPoint> = emptyList(),
    // Tab 2: Arrhenius
    val arrheniusUseTempGroups: Boolean = false,
    val arrheniusOrderName: String = KineticOrder.FIRST.name,
    val arrheniusStorageTempC: Double = 25.0,
    val arrheniusRateUnitName: String = TimeUnitOption.DAYS.name,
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
    val asapOrderName: String = KineticOrder.FIRST.name,
    val asapPoints: List<AsapPoint> = emptyList(),
    // Tab 4a: Weighted MKT (USP <1079>)
    val mktEaKjPerMol: Double = ShelfLifeEngine.DEFAULT_USP_MKT_EA_KJ,
    val mktNominalTempC: Double = 5.0,
    val mktBaselineShelfLifeDays: Double? = 365.0,
    val mktSegments: List<ExcursionSegment> = emptyList(),
    // Tab 4b: Labuza Packaging WVTR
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
    // Tab 4c: Weibull Sensory / Failure
    val weibullTargetFailurePercent: Double = 50.0,
    val weibullPoints: List<WeibullPoint> = emptyList(),
    // Tab 4d: Microbial Spoilage
    val microN0LogCfu: Double = 2.2,
    val microNMaxLogCfu: Double = 7.0,
    val microLagPhase: Double = 1.8,
    val microMuMax: Double = 0.52,
    val microUseDoublingTime: Boolean = false,
    val microDoublingTime: Double = 0.58,
    val microUseQ10Shift: Boolean = false,
    val microQ10: Double = 2.5,
    val microRefTempC: Double = 4.0,
    val microStorageTempC: Double = 4.0
) {
    fun resolveDomain(): StabilityDomain =
        StabilityDomain.entries.firstOrNull { it.name == domainName } ?: StabilityDomain.PHARMA

    fun resolveTimeUnit(): TimeUnitOption =
        TimeUnitOption.entries.firstOrNull { it.name == timeUnitName } ?: TimeUnitOption.DAYS

    fun resolveArrheniusOrder(): KineticOrder =
        KineticOrder.entries.firstOrNull { it.name == arrheniusOrderName } ?: KineticOrder.FIRST

    fun resolveArrheniusRateUnit(): TimeUnitOption =
        TimeUnitOption.entries.firstOrNull { it.name == arrheniusRateUnitName } ?: TimeUnitOption.DAYS

    fun resolveAsapOrder(): KineticOrder =
        KineticOrder.entries.firstOrNull { it.name == asapOrderName } ?: KineticOrder.FIRST
}

data class ShelfLifeWorkspaceIndex(
    val activeStudyId: String? = null,
    val studies: List<ShelfLifeStudyProfile> = emptyList()
)

/**
 * Isolated multi-study local persistence for **Kinetic Shelf-Life & Stability**
 * under `filesDir/shelf_life_studies/studies_index.json` using atomic `.tmp` write + rename.
 */
class ShelfLifeWorkspaceStore(
    val baseDir: File
) {
    private val gson = Gson()
    private val indexFile = File(baseDir, INDEX_FILE_NAME)
    private val tempIndexFile = File(baseDir, "$INDEX_FILE_NAME.tmp")
    private val ioLock = Any()

    companion object {
        const val DIR_NAME = "shelf_life_studies"
        const val INDEX_FILE_NAME = "studies_index.json"

        fun fromContext(context: Context): ShelfLifeWorkspaceStore =
            ShelfLifeWorkspaceStore(File(context.applicationContext.filesDir, DIR_NAME))

        /**
         * Builds a complete, richly seeded study profile defaulting to Aspirin Hydrolysis
         * while pre-populating all sub-model inputs so every tab shows realistic numbers immediately.
         */
        fun buildDefaultStudy(
            preset: ShelfLifePreset = ShelfLifePresets.pharmaAspirinHydrolysis,
            title: String = preset.title,
            domain: StabilityDomain = preset.domain,
            notes: String = preset.subtitle
        ): ShelfLifeStudyProfile {
            val now = System.currentTimeMillis()
            val asapPreset = ShelfLifePresets.pharmaSolidTabletAsap
            val mktPreset = ShelfLifePresets.pharmaColdChainMkt
            val wvtrPreset = ShelfLifePresets.foodDryPowderWvtr
            val weibullPreset = ShelfLifePresets.foodSensoryWeibull
            val microPreset = ShelfLifePresets.foodChilledMicrobial

            return ShelfLifeStudyProfile(
                id = "sl_${UUID.randomUUID().toString().take(8)}",
                title = title.trim().ifBlank { "Untitled Study" },
                domainName = domain.name,
                notes = notes.trim(),
                createdAtMillis = now,
                updatedAtMillis = now,
                selectedTab = 0,
                appliedSubTab = 0,
                timeUnitName = preset.timeUnit.name,
                isothermalTempC = if (preset.dataPoints.isNotEmpty() && preset.domain == StabilityDomain.PHARMA) 40.0 else preset.nominalTempC,
                specLowerFraction = preset.specLowerFraction,
                isTwoSidedDrift = preset.isTwoSidedDrift || domain == StabilityDomain.SENSOR_KIT,
                driftToleranceFraction = preset.driftToleranceFraction,
                isothermalPoints = preset.dataPoints.ifEmpty { ShelfLifePresets.pharmaAspirinHydrolysis.dataPoints },
                arrheniusUseTempGroups = preset.tempGroups.isNotEmpty(),
                arrheniusOrderName = KineticOrder.FIRST.name,
                arrheniusStorageTempC = preset.nominalTempC,
                arrheniusRateUnitName = TimeUnitOption.DAYS.name,
                arrheniusC0 = preset.dataPoints.firstOrNull()?.value ?: 100.0,
                arrheniusPoints = preset.arrheniusPoints.ifEmpty { ShelfLifePresets.pharmaAspirinHydrolysis.arrheniusPoints },
                arrheniusTempGroups = preset.tempGroups.ifEmpty { ShelfLifePresets.pharmaAspirinHydrolysis.tempGroups },
                q10Value = preset.q10Value,
                q10AccelTempC = preset.acceleratedTempC,
                q10StorageTempC = preset.nominalTempC,
                q10InputDurationDays = preset.testDurationDays,
                q10PredictRealTime = true,
                asapPoints = preset.asapPoints.ifEmpty { asapPreset.asapPoints },
                asapStorageTempC = preset.nominalTempC,
                asapStorageRhPercent = 60.0,
                mktEaKjPerMol = mktPreset.eaKjPerMol,
                mktNominalTempC = mktPreset.nominalTempC,
                mktBaselineShelfLifeDays = mktPreset.baselineShelfLifeDays,
                mktSegments = preset.excursionSegments.ifEmpty { mktPreset.excursionSegments },
                wvtrDrySolidWeightG = wvtrPreset.drySolidWeightG,
                wvtrInitialMoisturePct = wvtrPreset.initialMoisturePct,
                wvtrCriticalMoisturePct = wvtrPreset.criticalMoisturePct,
                wvtrEquilibriumMoisturePct = wvtrPreset.equilibriumMoisturePct,
                wvtrRhOutPercent = wvtrPreset.rhOutPercent,
                wvtrRhTestDeltaPercent = wvtrPreset.rhTestDeltaPercent,
                wvtrInitialAw = wvtrPreset.initialAw,
                wvtrPackageAreaM2 = wvtrPreset.packageAreaM2,
                wvtrRateGPerM2Day = wvtrPreset.wvtrGPerM2Day,
                wvtrTargetShelfLifeDays = wvtrPreset.targetShelfLifeDays,
                weibullTargetFailurePercent = weibullPreset.targetFailurePercent,
                weibullPoints = weibullPreset.weibullPoints,
                microN0LogCfu = microPreset.n0LogCfu,
                microNMaxLogCfu = microPreset.nMaxLogCfu,
                microLagPhase = microPreset.lagPhase,
                microMuMax = microPreset.growthRateLogPerUnit,
                microQ10 = microPreset.q10Value,
                microRefTempC = microPreset.refTempC,
                microStorageTempC = microPreset.nominalTempC
            )
        }
    }

    fun loadIndex(): ShelfLifeWorkspaceIndex = synchronized(ioLock) {
        if (!indexFile.exists()) return ShelfLifeWorkspaceIndex()
        return try {
            val raw = indexFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return ShelfLifeWorkspaceIndex()
            val parsed = gson.fromJson(raw, ShelfLifeWorkspaceIndex::class.java)
                ?: return ShelfLifeWorkspaceIndex()
            val sanitized = parsed.studies.orEmpty()
                .map { sanitizeStudy(it) }
                .sortedByDescending { it.updatedAtMillis }
            val activeId = parsed.activeStudyId?.takeIf { id -> sanitized.any { it.id == id } }
                ?: sanitized.firstOrNull()?.id
            ShelfLifeWorkspaceIndex(
                activeStudyId = activeId,
                studies = sanitized
            )
        } catch (_: Exception) {
            ShelfLifeWorkspaceIndex()
        }
    }

    fun saveIndex(index: ShelfLifeWorkspaceIndex) = synchronized(ioLock) {
        try {
            if (!baseDir.exists()) {
                baseDir.mkdirs()
            }
            val json = gson.toJson(index)
            FileOutputStream(tempIndexFile).use { fos ->
                fos.write(json.toByteArray(Charsets.UTF_8))
                fos.flush()
                try {
                    fos.fd.sync()
                } catch (_: Exception) {
                    // Best-effort fsync
                }
            }
            if (!tempIndexFile.renameTo(indexFile)) {
                tempIndexFile.copyTo(indexFile, overwrite = true)
                tempIndexFile.delete()
            }
        } catch (_: Exception) {
            if (tempIndexFile.exists()) {
                tempIndexFile.delete()
            }
        }
    }

    fun createStudy(
        title: String,
        domain: StabilityDomain,
        notes: String = ""
    ): ShelfLifeStudyProfile = synchronized(ioLock) {
        val current = loadIndex()
        val preset = when (domain) {
            StabilityDomain.PHARMA -> ShelfLifePresets.pharmaAspirinHydrolysis
            StabilityDomain.SENSOR_KIT -> ShelfLifePresets.sensorHydrogelDrift
            StabilityDomain.FOOD -> ShelfLifePresets.foodVitaminCDegradation
        }
        val study = buildDefaultStudy(
            preset = preset,
            title = title,
            domain = domain,
            notes = notes
        )
        val updated = listOf(study) + current.studies
        saveIndex(ShelfLifeWorkspaceIndex(activeStudyId = study.id, studies = updated))
        study
    }

    fun deleteStudy(studyId: String): ShelfLifeWorkspaceIndex = synchronized(ioLock) {
        val current = loadIndex()
        val remaining = current.studies.filterNot { it.id == studyId }
        val nextActive = if (current.activeStudyId == studyId) {
            remaining.firstOrNull()?.id
        } else {
            current.activeStudyId
        }
        val updatedIndex = ShelfLifeWorkspaceIndex(activeStudyId = nextActive, studies = remaining)
        saveIndex(updatedIndex)
        updatedIndex
    }

    fun renameStudy(
        studyId: String,
        newTitle: String,
        newNotes: String? = null,
        newDomain: StabilityDomain? = null
    ): ShelfLifeWorkspaceIndex = synchronized(ioLock) {
        val current = loadIndex()
        val now = System.currentTimeMillis()
        val updated = current.studies.map { study ->
            if (study.id == studyId) {
                study.copy(
                    title = newTitle.trim().ifBlank { study.title },
                    notes = newNotes?.trim() ?: study.notes,
                    domainName = newDomain?.name ?: study.domainName,
                    updatedAtMillis = now
                )
            } else {
                study
            }
        }.sortedByDescending { it.updatedAtMillis }
        val updatedIndex = current.copy(studies = updated)
        saveIndex(updatedIndex)
        updatedIndex
    }

    @Suppress("UNNECESSARY_ELVIS")
    private fun sanitizeStudy(raw: ShelfLifeStudyProfile): ShelfLifeStudyProfile {
        val safeDomain = StabilityDomain.entries.firstOrNull { it.name == raw.domainName }
            ?: StabilityDomain.PHARMA
        val safeUnit = TimeUnitOption.entries.firstOrNull { it.name == raw.timeUnitName }
            ?: TimeUnitOption.DAYS
        val safeArrOrder = KineticOrder.entries.firstOrNull { it.name == raw.arrheniusOrderName }
            ?: KineticOrder.FIRST
        val safeArrUnit = TimeUnitOption.entries.firstOrNull { it.name == raw.arrheniusRateUnitName }
            ?: TimeUnitOption.DAYS
        val safeAsapOrder = KineticOrder.entries.firstOrNull { it.name == raw.asapOrderName }
            ?: KineticOrder.FIRST

        return raw.copy(
            id = (raw.id as String?)?.takeIf { it.isNotBlank() } ?: "sl_${UUID.randomUUID().toString().take(8)}",
            title = (raw.title as String?)?.trim()?.ifBlank { "Untitled Study" } ?: "Untitled Study",
            domainName = safeDomain.name,
            notes = (raw.notes as String?) ?: "",
            selectedTab = raw.selectedTab.coerceIn(0, 3),
            appliedSubTab = raw.appliedSubTab.coerceIn(0, 3),
            timeUnitName = safeUnit.name,
            arrheniusOrderName = safeArrOrder.name,
            arrheniusRateUnitName = safeArrUnit.name,
            asapOrderName = safeAsapOrder.name,
            isothermalPoints = (raw.isothermalPoints as List<DataPoint>?) ?: emptyList(),
            arrheniusPoints = (raw.arrheniusPoints as List<ArrheniusPoint>?) ?: emptyList(),
            arrheniusTempGroups = (raw.arrheniusTempGroups as List<TempGroupDataset>?) ?: emptyList(),
            asapPoints = (raw.asapPoints as List<AsapPoint>?) ?: emptyList(),
            mktSegments = (raw.mktSegments as List<ExcursionSegment>?) ?: emptyList(),
            weibullPoints = (raw.weibullPoints as List<WeibullPoint>?) ?: emptyList()
        )
    }
}
