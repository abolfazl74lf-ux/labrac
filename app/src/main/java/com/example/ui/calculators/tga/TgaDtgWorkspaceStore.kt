package com.example.ui.calculators.tga

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream

/**
 * Isolated local persistence for standalone TGA / DTG Analyzer sessions
 * using SharedPreferences (JSON) plus private PNG storage under `filesDir/tga_analyses/`.
 */
class TgaDtgWorkspaceStore(private val context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val profileListType = object : TypeToken<List<TgaAnalysisProfile>>() {}.type
    private val workspaceDir: File
        get() = File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    fun loadProfiles(): List<TgaAnalysisProfile> {
        val raw = prefs.getString(KEY_PROFILES, null)
        if (raw == null && !prefs.getBoolean(KEY_SEEDED, false)) {
            return listOf(seedDefaultHydrogelRun())
        }
        return runCatching {
            gson.fromJson<List<TgaAnalysisProfile>>(raw, profileListType) ?: emptyList()
        }.getOrDefault(emptyList()).sortedByDescending { it.updatedAtMs }
    }

    fun saveProfiles(profiles: List<TgaAnalysisProfile>) {
        prefs.edit()
            .putString(KEY_PROFILES, gson.toJson(profiles))
            .putBoolean(KEY_SEEDED, true)
            .apply()
    }

    fun loadWorkspace(profileId: String): TgaAnalysisWorkspace? {
        val raw = prefs.getString(workspaceKey(profileId), null) ?: return null
        return runCatching {
            gson.fromJson(raw, TgaAnalysisWorkspace::class.java)
        }.getOrNull()
    }

    fun saveWorkspace(workspace: TgaAnalysisWorkspace) {
        prefs.edit()
            .putString(workspaceKey(workspace.profileId), gson.toJson(workspace))
            .putBoolean(KEY_SEEDED, true)
            .apply()
    }

    fun deleteWorkspace(profileId: String) {
        val ws = loadWorkspace(profileId)
        ws?.photoFileName?.let { name ->
            runCatching { File(workspaceDir, name).delete() }
        }
        prefs.edit().remove(workspaceKey(profileId)).apply()
    }

    fun saveBitmap(profileId: String, bitmap: Bitmap): String? = runCatching {
        val fileName = "${profileId}.png"
        val target = File(workspaceDir, fileName)
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        fileName
    }.getOrNull()

    fun loadBitmap(fileName: String?): Bitmap? {
        if (fileName.isNullOrBlank()) return null
        val file = File(workspaceDir, fileName)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun deleteBitmap(fileName: String?) {
        if (fileName.isNullOrBlank()) return
        runCatching { File(workspaceDir, fileName).delete() }
    }

    private fun seedDefaultHydrogelRun(): TgaAnalysisProfile {
        val preset = TgaDtgSamplePreset.HYDROGEL_NANOCOMPOSITE
        val id = "sample_hydrogel_tio2"
        val points = TgaDtgEngine.generateSamplePoints(preset)
        val bitmap = TgaDtgEngine.generateSampleBitmap(preset)
        val photoName = saveBitmap(id, bitmap)
        val summary = TgaDtgEngine.summarize(points)

        val profile = TgaAnalysisProfile(
            id = id,
            title = preset.defaultSampleName,
            notes = preset.defaultNotes,
            atmosphereName = preset.atmosphere.name,
            heatingRateCPerMin = preset.heatingRateCPerMin,
            initialMassMg = preset.initialMassMg,
            yUnitName = TgaDtgYUnit.WEIGHT_PCT.name,
            sourceModeName = TgaDtgSourceMode.RAW_CSV.name,
            pointCount = points.size,
            stepCount = preset.stepCountHint,
            t5PctC = summary.t5PctC ?: preset.t5HintC,
            ashPct = summary.finalResiduePct ?: preset.ashHintPct,
            updatedAtMs = System.currentTimeMillis()
        )
        val workspace = TgaAnalysisWorkspace(
            profileId = id,
            sampleName = preset.defaultSampleName,
            notes = preset.defaultNotes,
            atmosphereName = preset.atmosphere.name,
            heatingRateCPerMin = preset.heatingRateCPerMin,
            initialMassMg = preset.initialMassMg,
            yUnitName = TgaDtgYUnit.WEIGHT_PCT.name,
            sourceModeName = TgaDtgSourceMode.RAW_CSV.name,
            calibration = TgaDtgEngine.defaultCalibration(preset.tMinC, preset.tMaxC),
            points = points,
            steps = emptyList(),
            annotations = preset.defaultNotes,
            photoFileName = photoName
        )
        saveWorkspace(workspace)
        saveProfiles(listOf(profile))
        return profile
    }

    companion object {
        private const val PREFS_NAME = "tga_dtg_analyzer_prefs"
        private const val KEY_PROFILES = "tga_profiles_json"
        private const val KEY_SEEDED = "tga_seeded_v1"
        private const val DIR_NAME = "tga_analyses"
        private fun workspaceKey(id: String) = "tga_ws_$id"
    }
}
