package com.example.ui.calculators.carbonnmr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.gson.Gson
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Serializable record for a digitized ¹³C-NMR peak.
 */
data class CarbonNmrPeakRecord(
    val id: String = UUID.randomUUID().toString(),
    val ppm: Double = 0.0,
    val carbonTypeCode: String = CarbonType.UNASSIGNED.code,
    val normalizedX: Float = 0f,
    val assignmentNote: String = ""
)

/**
 * Serializable record for the ¹³C-NMR calibration axis (including optional piecewise split anchor
 * and independent 2D Y positions for tilted/arbitrary axis lines).
 */
data class CarbonNmrCalibrationRecord(
    val startX: Float = 0.08f,
    val startPpm: Double = 220.0,
    val endX: Float = 0.95f,
    val endPpm: Double = 0.0,
    val midX: Float? = null,
    val midPpm: Double? = null,
    val axisY: Float = 0.86f,
    val startY: Float? = null,
    val endY: Float? = null,
    val midY: Float? = null
)

/**
 * Complete persisted workspace profile for a single ¹³C-NMR spectrum.
 */
data class CarbonNmrSpectrumProfile(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled ¹³C Spectrum",
    val solvent: String = "CDCl₃",
    val frequencyMHz: Int = 100,
    val notes: String = "",
    val imageFileName: String? = null,
    val isSampleChart: Boolean = false,
    val calibration: CarbonNmrCalibrationRecord = CarbonNmrCalibrationRecord(),
    val peaks: List<CarbonNmrPeakRecord> = emptyList(),
    val tolerancePpm: Double = 5.0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Root JSON index stored at `filesDir/carbon_nmr_spectra/profiles_index.json`.
 */
data class CarbonNmrWorkspaceIndex(
    val activeProfileId: String? = null,
    val profiles: List<CarbonNmrSpectrumProfile> = emptyList()
)

fun CarbonNmrCalibrationAxis.toRecord(): CarbonNmrCalibrationRecord {
    val sy = resolvedStartY()
    val ey = resolvedEndY()
    val my = midAnchor?.let { resolvedMidY() }
    return CarbonNmrCalibrationRecord(
        startX = startAnchor.normalizedX,
        startPpm = startAnchor.ppm,
        endX = endAnchor.normalizedX,
        endPpm = endAnchor.ppm,
        midX = midAnchor?.normalizedX,
        midPpm = midAnchor?.ppm,
        axisY = ((sy + ey) / 2f).coerceIn(0.03f, 0.97f),
        startY = sy,
        endY = ey,
        midY = my
    )
}

fun CarbonNmrCalibrationRecord.toAxis(): CarbonNmrCalibrationAxis {
    val safeStartX = startX.coerceIn(0.001f, 0.98f)
    val safeEndX = endX.coerceIn((safeStartX + 0.01f).coerceAtMost(0.999f), 0.999f)
    val safeAxisY = axisY.takeIf { it.isFinite() }?.coerceIn(0.03f, 0.97f) ?: 0.86f
    val safeStartY = startY?.takeIf { it.isFinite() }?.coerceIn(0.03f, 0.97f) ?: safeAxisY
    val safeEndY = endY?.takeIf { it.isFinite() }?.coerceIn(0.03f, 0.97f) ?: safeAxisY
    val safeMidY = midY?.takeIf { it.isFinite() }?.coerceIn(0.03f, 0.97f) ?: ((safeStartY + safeEndY) / 2f)
    val safeMid = if (midX != null && midPpm != null && midX > safeStartX + 0.005f && midX < safeEndX - 0.005f) {
        CarbonNmrCalibrationAnchor(normalizedX = midX, ppm = midPpm, normalizedY = safeMidY)
    } else null

    return CarbonNmrCalibrationAxis(
        startAnchor = CarbonNmrCalibrationAnchor(normalizedX = safeStartX, ppm = startPpm, normalizedY = safeStartY),
        endAnchor = CarbonNmrCalibrationAnchor(normalizedX = safeEndX, ppm = endPpm, normalizedY = safeEndY),
        midAnchor = safeMid,
        axisY = ((safeStartY + safeEndY) / 2f).coerceIn(0.03f, 0.97f)
    )
}

fun Carbon13Peak.toRecord(): CarbonNmrPeakRecord =
    CarbonNmrPeakRecord(
        id = id,
        ppm = ppm,
        carbonTypeCode = carbonType.code,
        normalizedX = normalizedX,
        assignmentNote = assignmentNote
    )

fun CarbonNmrPeakRecord.toPeak(): Carbon13Peak =
    Carbon13Peak(
        id = id.ifBlank { UUID.randomUUID().toString() },
        ppm = ppm,
        carbonType = CarbonType.fromCode(carbonTypeCode),
        normalizedX = normalizedX.coerceIn(0f, 1f),
        isSelected = false,
        assignmentNote = assignmentNote
    )

/**
 * Isolated local persistence layer for ¹³C-NMR spectra under `filesDir/carbon_nmr_spectra`.
 * Writes `profiles_index.json` atomically via `.tmp` rename and stores each spectrum's image
 * locally so gallery URI permissions never expire and every saved spectrum stays independent.
 */
class CarbonNmrWorkspaceStore(
    val baseDir: File
) {
    private val gson = Gson()
    private val indexFile = File(baseDir, INDEX_FILE_NAME)
    private val tempIndexFile = File(baseDir, "$INDEX_FILE_NAME.tmp")
    private val ioLock = Any()

    companion object {
        const val DIR_NAME = "carbon_nmr_spectra"
        const val INDEX_FILE_NAME = "profiles_index.json"

        val SOLVENT_PRESETS: List<String> = listOf(
            "CDCl₃",
            "DMSO-d₆",
            "D₂O",
            "CD₃OD",
            "Acetone-d₆",
            "C₆D₆",
            "Other"
        )

        val FREQUENCY_PRESETS: List<Int> = listOf(75, 100, 125, 150)

        fun fromContext(context: Context): CarbonNmrWorkspaceStore =
            CarbonNmrWorkspaceStore(File(context.applicationContext.filesDir, DIR_NAME))
    }

    fun imageFileNameFor(profileId: String): String = "img_${profileId}.png"

    fun imageFile(imageFileName: String): File = File(baseDir, imageFileName)

    fun loadIndex(): CarbonNmrWorkspaceIndex = synchronized(ioLock) {
        if (!indexFile.exists()) return CarbonNmrWorkspaceIndex()
        return try {
            val raw = indexFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return CarbonNmrWorkspaceIndex()
            val parsed = gson.fromJson(raw, CarbonNmrWorkspaceIndex::class.java)
                ?: return CarbonNmrWorkspaceIndex()
            val sanitized = parsed.profiles.orEmpty().map { sanitizeProfile(it) }
            val activeId = parsed.activeProfileId?.takeIf { id -> sanitized.any { it.id == id } }
                ?: sanitized.firstOrNull()?.id
            CarbonNmrWorkspaceIndex(
                activeProfileId = activeId,
                profiles = sanitized
            )
        } catch (_: Exception) {
            CarbonNmrWorkspaceIndex()
        }
    }

    fun saveIndex(index: CarbonNmrWorkspaceIndex) = synchronized(ioLock) {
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

    @Suppress("SENSELESS_COMPARISON")
    private fun sanitizeProfile(raw: CarbonNmrSpectrumProfile): CarbonNmrSpectrumProfile {
        val now = System.currentTimeMillis()
        val safeId = if (raw.id.isNullOrBlank()) UUID.randomUUID().toString() else raw.id
        val safeTitle = if (raw.title.isNullOrBlank()) "Untitled ¹³C Spectrum" else raw.title
        val safeSolvent = if (raw.solvent.isNullOrBlank()) "CDCl₃" else raw.solvent
        val safeFreq = if (raw.frequencyMHz <= 0) 100 else raw.frequencyMHz
        val safeNotes = raw.notes ?: ""
        val safeCal = raw.calibration ?: CarbonNmrCalibrationRecord()
        val safePeaks = (raw.peaks ?: emptyList()).map { peak ->
            peak.copy(
                id = if (peak.id.isNullOrBlank()) UUID.randomUUID().toString() else peak.id,
                carbonTypeCode = if (peak.carbonTypeCode.isNullOrBlank()) CarbonType.UNASSIGNED.code else peak.carbonTypeCode,
                assignmentNote = peak.assignmentNote ?: ""
            )
        }
        val safeTol = if (raw.tolerancePpm <= 0.0 || raw.tolerancePpm.isNaN()) 5.0 else raw.tolerancePpm
        val safeCreated = if (raw.createdAtMillis <= 0L) now else raw.createdAtMillis
        val safeUpdated = if (raw.updatedAtMillis <= 0L) safeCreated else raw.updatedAtMillis

        return raw.copy(
            id = safeId,
            title = safeTitle,
            solvent = safeSolvent,
            frequencyMHz = safeFreq,
            notes = safeNotes,
            calibration = safeCal,
            peaks = safePeaks,
            tolerancePpm = safeTol,
            createdAtMillis = safeCreated,
            updatedAtMillis = safeUpdated
        )
    }
}
