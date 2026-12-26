package com.example.ui.calculators.voltammetry

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream

class VoltammetryStorage(private val context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val listType = object : TypeToken<List<VoltammetryScanProfile>>() {}.type
    private val imagesDir: File = File(context.applicationContext.filesDir, "voltammetry_images").apply {
        if (!exists()) mkdirs()
    }

    fun loadProfiles(): List<VoltammetryScanProfile> {
        val raw = prefs.getString(KEY_PROFILES, null)
        if (raw.isNullOrBlank()) {
            val seeded = listOf(createDefaultSeedProfile())
            saveProfiles(seeded)
            return seeded
        }
        return runCatching {
            val parsed: List<VoltammetryScanProfile> = gson.fromJson(raw, listType)
            parsed.sortedByDescending { it.updatedAtMillis }
        }.getOrElse {
            val seeded = listOf(createDefaultSeedProfile())
            saveProfiles(seeded)
            seeded
        }
    }

    fun saveProfiles(profiles: List<VoltammetryScanProfile>) {
        prefs.edit().putString(KEY_PROFILES, gson.toJson(profiles)).apply()
    }

    fun importImageFromUri(profileId: String, uri: Uri): Pair<String, Bitmap>? {
        return runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            val bytes = input.use { it.readBytes() }
            // Decode bounds first to prevent OOM on high-MP camera photos
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            var sampleSize = 1
            while (opts.outWidth / sampleSize > 1600 || opts.outHeight / sampleSize > 1600) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
            val dest = File(imagesDir, "cv_${profileId}_${System.currentTimeMillis()}.png")
            FileOutputStream(dest).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            dest.absolutePath to bmp
        }.getOrNull()
    }

    fun loadBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun deleteImageFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).takeIf { it.exists() }?.delete() }
    }

    private fun createDefaultSeedProfile(): VoltammetryScanProfile {
        return VoltammetryScanProfile(
            title = "GCE · 5 mM K₃[Fe(CN)₆]",
            scanType = CvScanType.CV.name,
            scanRateMvS = 50.0,
            currentUnit = CvCurrentUnit.MICROAMPS.name,
            potentialUnit = CvPotentialUnit.VOLTS.name,
            refElectrode = CvRefElectrode.AG_AGCL.name,
            activeMassMg = null,
            isSampleChart = true,
            calibration = VoltammetrySampleGenerator.sampleCalibration(),
            traceNodes = emptyList(),
            peakPins = VoltammetrySampleGenerator.samplePeakPins(),
            notes = "Reference reversible redox couple in 0.1 M KCl"
        )
    }

    companion object {
        private const val PREFS_NAME = "voltammetry_digitizer_prefs"
        private const val KEY_PROFILES = "saved_voltammetry_profiles_json"
    }
}
