package com.example.ui.calculators.xrd

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream

/**
 * Isolated local persistence for XRD Phase Analyzer sessions using SharedPreferences (JSON)
 * plus private PNG image storage under `filesDir/xrd_patterns/`.
 */
class XrdWorkspaceStore(private val context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val profileListType = object : TypeToken<List<XrdPatternProfile>>() {}.type
    private val phaseListType = object : TypeToken<List<XrdReferencePhase>>() {}.type
    private val workspaceDir: File
        get() = File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    fun loadProfiles(): List<XrdPatternProfile> {
        val raw = prefs.getString(KEY_PROFILES, null)
        if (raw == null && !prefs.getBoolean(KEY_SEEDED, false)) {
            val seeded = seedDefaultAnatasePattern()
            return listOf(seeded)
        }
        return runCatching {
            gson.fromJson<List<XrdPatternProfile>>(raw, profileListType) ?: emptyList()
        }.getOrDefault(emptyList()).sortedByDescending { it.updatedAtMs }
    }

    fun saveProfiles(profiles: List<XrdPatternProfile>) {
        prefs.edit()
            .putString(KEY_PROFILES, gson.toJson(profiles))
            .putBoolean(KEY_SEEDED, true)
            .apply()
    }

    fun loadWorkspace(profileId: String): XrdPatternWorkspace? {
        val raw = prefs.getString(workspaceKey(profileId), null) ?: return null
        return runCatching {
            gson.fromJson(raw, XrdPatternWorkspace::class.java)
        }.getOrNull()
    }

    fun saveWorkspace(workspace: XrdPatternWorkspace) {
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

    fun loadCustomPhases(): List<XrdReferencePhase> {
        val raw = prefs.getString(KEY_CUSTOM_PHASES, null) ?: return emptyList()
        return runCatching {
            gson.fromJson<List<XrdReferencePhase>>(raw, phaseListType) ?: emptyList()
        }.getOrDefault(emptyList()).filter { it.peaks.isNotEmpty() }
    }

    fun saveCustomPhases(phases: List<XrdReferencePhase>) {
        prefs.edit()
            .putString(KEY_CUSTOM_PHASES, gson.toJson(phases))
            .apply()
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

    private fun seedDefaultAnatasePattern(): XrdPatternProfile {
        val id = "sample_anatase_tio2"
        val samplePeaks = XrdMathEngine.sampleAnatasePeaks()
        val sampleBmp = XrdMathEngine.generateSampleAnataseBitmap()
        val photoName = saveBitmap(id, sampleBmp)
        val profile = XrdPatternProfile(
            id = id,
            title = "TiO₂ Nanopowder (Anatase)",
            notes = "Built-in powder XRD reference (2θ: 10°–80°, Cu Kα)",
            anodeName = XrdAnode.CU_KA.name,
            customLambdaA = 1.5406,
            sourceModeName = XrdSourceMode.PHOTO.name,
            peakCount = samplePeaks.size,
            updatedAtMs = System.currentTimeMillis()
        )
        val workspace = XrdPatternWorkspace(
            profileId = id,
            anodeName = XrdAnode.CU_KA.name,
            customLambdaA = 1.5406,
            sourceModeName = XrdSourceMode.PHOTO.name,
            calibration = XrdMathEngine.defaultSampleCalibration(),
            peaks = samplePeaks,
            rawXyPoints = emptyList(),
            photoFileName = photoName
        )
        saveWorkspace(workspace)
        saveProfiles(listOf(profile))
        return profile
    }

    companion object {
        private const val PREFS_NAME = "xrd_phase_analyzer_prefs"
        private const val KEY_PROFILES = "xrd_profiles_json"
        private const val KEY_CUSTOM_PHASES = "xrd_custom_phases_json"
        private const val KEY_SEEDED = "xrd_seeded_v1"
        private const val DIR_NAME = "xrd_patterns"
        private fun workspaceKey(id: String) = "xrd_ws_$id"
    }
}
