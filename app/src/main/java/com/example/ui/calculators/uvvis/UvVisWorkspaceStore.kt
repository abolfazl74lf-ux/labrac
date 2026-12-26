package com.example.ui.calculators.uvvis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.gson.Gson
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Complete persisted workspace profile for a single UV-Vis spectrum.
 */
data class UvVisSpectrumProfile(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "TiO₂ Reference (Sample)",
    val yAxisQuantity: String = YAxisQuantity.ABSORBANCE.name,
    val mediumOrSolvent: String = "Powder / DRS",
    val notes: String = "",
    val imageFileName: String? = null,
    val isSampleChart: Boolean = true,
    val calibration: UvVisCalibration2D = UvVisCalibration2D(),
    val controlNodes: List<UvVisControlNode> = emptyList(),
    val peaks: List<UvVisPeak> = emptyList(),
    val peakToleranceNm: Double = 15.0,
    val transitionType: String = TaucTransitionType.DIRECT_ALLOWED.name,
    val fitWindowLowEv: Float? = null,
    val fitWindowHighEv: Float? = null,
    val hasAutoFitRunForCurrentCurve: Boolean = false,
    val isZoomToEdgeEnabled: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Root JSON index stored at `filesDir/uv_vis_spectra/profiles_index.json`.
 */
data class UvVisWorkspaceIndex(
    val activeProfileId: String? = null,
    val profiles: List<UvVisSpectrumProfile> = emptyList()
)

/**
 * Isolated local persistence layer for multi-spectrum UV-Vis workspaces under `filesDir/uv_vis_spectra`.
 * Writes `profiles_index.json` atomically via `.tmp` rename and stores each spectrum's image locally
 * so gallery URI permissions never expire and every saved spectrum remains independent.
 */
class UvVisWorkspaceStore(
    val baseDir: File
) {
    private val gson = Gson()
    private val indexFile = File(baseDir, INDEX_FILE_NAME)
    private val tempIndexFile = File(baseDir, "$INDEX_FILE_NAME.tmp")
    private val ioLock = Any()

    companion object {
        const val DIR_NAME = "uv_vis_spectra"
        const val INDEX_FILE_NAME = "profiles_index.json"

        val MEDIUM_PRESETS: List<String> = listOf(
            "Water",
            "Ethanol",
            "Methanol",
            "Acetonitrile",
            "THF",
            "DCM",
            "DMSO",
            "Powder / DRS",
            "Thin Film",
            "Other"
        )

        fun fromContext(context: Context): UvVisWorkspaceStore =
            UvVisWorkspaceStore(File(context.applicationContext.filesDir, DIR_NAME))
    }

    fun imageFileNameFor(profileId: String): String = "img_${profileId}.png"

    fun imageFile(imageFileName: String): File = File(baseDir, imageFileName)

    fun hasIndexFile(): Boolean = synchronized(ioLock) { indexFile.exists() }

    fun loadIndex(): UvVisWorkspaceIndex = synchronized(ioLock) {
        if (!indexFile.exists()) return UvVisWorkspaceIndex()
        return try {
            val raw = indexFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return UvVisWorkspaceIndex()
            val parsed = gson.fromJson(raw, UvVisWorkspaceIndex::class.java)
                ?: return UvVisWorkspaceIndex()
            val sanitized = parsed.profiles.orEmpty().map { sanitizeProfile(it) }
            val activeId = parsed.activeProfileId?.takeIf { id -> sanitized.any { it.id == id } }
                ?: sanitized.firstOrNull()?.id
            UvVisWorkspaceIndex(
                activeProfileId = activeId,
                profiles = sanitized
            )
        } catch (_: Exception) {
            UvVisWorkspaceIndex()
        }
    }

    fun saveIndex(index: UvVisWorkspaceIndex) = synchronized(ioLock) {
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

    fun saveImage(profileId: String, bitmap: Bitmap): String? = synchronized(ioLock) {
        if (bitmap.isRecycled) return null
        val fileName = imageFileNameFor(profileId)
        val targetFile = File(baseDir, fileName)
        val tempFile = File(baseDir, "$fileName.tmp")
        return try {
            if (!baseDir.exists()) {
                baseDir.mkdirs()
            }
            FileOutputStream(tempFile).use { fos ->
                val ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.flush()
                if (!ok) {
                    tempFile.delete()
                    return null
                }
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            fileName
        } catch (_: Exception) {
            if (tempFile.exists()) tempFile.delete()
            null
        }
    }

    fun importExistingImageFile(profileId: String, sourceFile: File): String? = synchronized(ioLock) {
        if (!sourceFile.exists() || !sourceFile.isFile) return null
        val fileName = imageFileNameFor(profileId)
        val targetFile = File(baseDir, fileName)
        return try {
            if (!baseDir.exists()) {
                baseDir.mkdirs()
            }
            sourceFile.copyTo(targetFile, overwrite = true)
            fileName
        } catch (_: Exception) {
            null
        }
    }

    fun loadImage(imageFileName: String?): Bitmap? = synchronized(ioLock) {
        if (imageFileName.isNullOrBlank()) return null
        val file = File(baseDir, imageFileName)
        if (!file.exists() || !file.isFile) return null
        return try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    fun loadThumbnail(imageFileName: String?, maxDim: Int = 240): Bitmap? = synchronized(ioLock) {
        if (imageFileName.isNullOrBlank()) return null
        val file = File(baseDir, imageFileName)
        if (!file.exists() || !file.isFile) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > maxDim * 2 || (bounds.outHeight / sampleSize) > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        } catch (_: Exception) {
            null
        }
    }

    fun deleteImage(imageFileName: String?) = synchronized(ioLock) {
        if (imageFileName.isNullOrBlank()) return
        try {
            val file = File(baseDir, imageFileName)
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Exception) {
            // Ignore cleanup failure
        }
    }

    /**
     * One-time safe migration from legacy single-project [UvVisProjectStorage] into a workspace profile.
     * Does not delete legacy data so rollbacks or legacy tests stay unaffected.
     */
    fun migrateFromLegacyIfNeeded(context: Context): UvVisSpectrumProfile? {
        if (hasIndexFile()) return null
        val prefs = runCatching {
            context.applicationContext.getSharedPreferences(UvVisProjectStorage.PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull() ?: return null
        val legacySnapshot = UvVisProjectStorage.loadSnapshot(prefs) ?: return null
        val legacyNodes = legacySnapshot.controlNodes.orEmpty()
        val hasMeaningfulData = legacySnapshot.isSampleLoaded ||
            !legacySnapshot.savedImagePath.isNullOrBlank() ||
            legacyNodes.isNotEmpty()
        if (!hasMeaningfulData) return null

        val profileId = UUID.randomUUID().toString()
        val copiedImageName = if (!legacySnapshot.isSampleLoaded && !legacySnapshot.savedImagePath.isNullOrBlank()) {
            importExistingImageFile(profileId, File(legacySnapshot.savedImagePath))
        } else {
            null
        }

        val now = System.currentTimeMillis()
        val qtyName = legacySnapshot.yAxisQuantity ?: YAxisQuantity.ABSORBANCE.name
        val migrated = sanitizeProfile(
            UvVisSpectrumProfile(
                id = profileId,
                title = if (legacySnapshot.isSampleLoaded) "TiO₂ Reference (Sample)" else "Imported UV-Vis Spectrum",
                yAxisQuantity = qtyName,
                mediumOrSolvent = if (qtyName == YAxisQuantity.REFLECTANCE.name) "Powder / DRS" else "Water",
                notes = "Migrated from previous session",
                imageFileName = copiedImageName,
                isSampleChart = legacySnapshot.isSampleLoaded || copiedImageName == null,
                calibration = legacySnapshot.calibration ?: UvVisCalibration2D(),
                controlNodes = legacyNodes,
                peaks = emptyList(),
                peakToleranceNm = 15.0,
                transitionType = legacySnapshot.transitionType ?: TaucTransitionType.DIRECT_ALLOWED.name,
                fitWindowLowEv = legacySnapshot.fitWindowLowEv,
                fitWindowHighEv = legacySnapshot.fitWindowHighEv,
                hasAutoFitRunForCurrentCurve = legacySnapshot.hasAutoFitRunForCurrentCurve,
                isZoomToEdgeEnabled = legacySnapshot.isZoomToEdgeEnabled,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        saveIndex(UvVisWorkspaceIndex(activeProfileId = migrated.id, profiles = listOf(migrated)))
        return migrated
    }

    @Suppress("SENSELESS_COMPARISON")
    fun sanitizeProfile(raw: UvVisSpectrumProfile): UvVisSpectrumProfile {
        val now = System.currentTimeMillis()
        val safeId = if (raw.id.isNullOrBlank()) UUID.randomUUID().toString() else raw.id
        val safeTitle = if (raw.title.isNullOrBlank()) "Untitled UV-Vis Spectrum" else raw.title
        val safeQty = runCatching { YAxisQuantity.valueOf(raw.yAxisQuantity) }
            .getOrDefault(YAxisQuantity.ABSORBANCE).name
        val safeMedium = if (raw.mediumOrSolvent.isNullOrBlank()) {
            if (safeQty == YAxisQuantity.REFLECTANCE.name) "Powder / DRS" else "Water"
        } else {
            raw.mediumOrSolvent
        }
        val safeNotes = raw.notes ?: ""
        val safeCal = raw.calibration ?: UvVisCalibration2D()
        val safeNodes = (raw.controlNodes ?: emptyList())
            .filter { it.point.u.isFinite() && it.point.v.isFinite() }
            .map { node ->
                node.copy(
                    id = if (node.id.isNullOrBlank()) UUID.randomUUID().toString() else node.id,
                    point = UvVisNormalizedPoint(
                        u = node.point.u.coerceIn(0f, 1f),
                        v = node.point.v.coerceIn(0f, 1f)
                    )
                )
            }
            .sortedBy { it.point.u }
        val safePeaks = (raw.peaks ?: emptyList())
            .filter { it.wavelengthNm.isFinite() && it.wavelengthNm > 0.0 && it.yValue.isFinite() }
            .map { peak ->
                peak.copy(
                    id = if (peak.id.isNullOrBlank()) UUID.randomUUID().toString() else peak.id,
                    note = peak.note ?: ""
                )
            }
            .sortedBy { it.wavelengthNm }
        val safeTol = if (!raw.peakToleranceNm.isFinite() || raw.peakToleranceNm <= 0.0) {
            15.0
        } else {
            raw.peakToleranceNm.coerceIn(5.0, 50.0)
        }
        val safeTransition = runCatching { TaucTransitionType.valueOf(raw.transitionType) }
            .getOrDefault(TaucTransitionType.DIRECT_ALLOWED).name
        val rawLow = raw.fitWindowLowEv?.takeIf { it.isFinite() }
        val rawHigh = raw.fitWindowHighEv?.takeIf { it.isFinite() }
        val (safeLow, safeHigh) = if (rawLow != null && rawHigh != null && rawLow > rawHigh) {
            rawHigh to rawLow
        } else {
            rawLow to rawHigh
        }
        val safeCreated = if (raw.createdAtMillis <= 0L) now else raw.createdAtMillis
        val safeUpdated = if (raw.updatedAtMillis <= 0L) safeCreated else raw.updatedAtMillis

        return raw.copy(
            id = safeId,
            title = safeTitle,
            yAxisQuantity = safeQty,
            mediumOrSolvent = safeMedium,
            notes = safeNotes,
            calibration = safeCal,
            controlNodes = safeNodes,
            peaks = safePeaks,
            peakToleranceNm = safeTol,
            transitionType = safeTransition,
            fitWindowLowEv = safeLow,
            fitWindowHighEv = safeHigh,
            createdAtMillis = safeCreated,
            updatedAtMillis = safeUpdated
        )
    }
}
