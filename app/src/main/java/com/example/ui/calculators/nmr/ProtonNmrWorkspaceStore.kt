package com.example.ui.calculators.nmr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.gson.Gson
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Serializable record for a digitized ¹H-NMR peak.
 */
data class ProtonNmrPeakRecord(
    val id: String = UUID.randomUUID().toString(),
    val ppm: Double = 0.0,
    val multiplicityCode: String = Multiplicity.SINGLET.code,
    val normalizedX: Float = 0f,
    val normalizedY: Float = 0.5f,
    val assignmentNote: String = ""
)

/**
 * Serializable record for the ¹H-NMR calibration axis (Linear 2-pt or Split 3-pt,
 * with independent 2D Y coordinates for tilted or arbitrary axis height).
 */
data class ProtonNmrCalibrationRecord(
    val startX: Float = 0.08f,
    val startPpm: Double = 12.0,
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
 * Complete persisted workspace profile for a single ¹H-NMR spectrum.
 */
data class ProtonNmrSpectrumProfile(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled ¹H Spectrum",
    val solvent: String = "CDCl₃",
    val frequencyMHz: Int = 400,
    val notes: String = "",
    val imageFileName: String? = null,
    val isSampleChart: Boolean = false,
    val calibration: ProtonNmrCalibrationRecord = ProtonNmrCalibrationRecord(),
    val peaks: List<ProtonNmrPeakRecord> = emptyList(),
    val tolerancePpm: Double = 0.20,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Root JSON index stored at `filesDir/proton_nmr_spectra/profiles_index.json`.
 */
data class ProtonNmrWorkspaceIndex(
    val activeProfileId: String? = null,
    val profiles: List<ProtonNmrSpectrumProfile> = emptyList()
)

fun NmrCalibrationAxis.toRecord(): ProtonNmrCalibrationRecord {
    val sy = resolvedStartY()
    val ey = resolvedEndY()
    val my = midAnchor?.let { resolvedMidY() }
    return ProtonNmrCalibrationRecord(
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

fun ProtonNmrCalibrationRecord.toAxis(): NmrCalibrationAxis {
    val safeStartX = startX.coerceIn(0.001f, 0.98f)
    val safeEndX = endX.coerceIn((safeStartX + 0.01f).coerceAtMost(0.999f), 0.999f)
    val safeAxisY = axisY.takeIf { it.isFinite() }?.coerceIn(0.03f, 0.97f) ?: 0.86f
    val safeStartY = startY?.takeIf { it.isFinite() }?.coerceIn(0.03f, 0.97f) ?: safeAxisY
    val safeEndY = endY?.takeIf { it.isFinite() }?.coerceIn(0.03f, 0.97f) ?: safeAxisY
    val safeMidY = midY?.takeIf { it.isFinite() }?.coerceIn(0.03f, 0.97f) ?: ((safeStartY + safeEndY) / 2f)
    val safeMid = if (midX != null && midPpm != null && midX > safeStartX + 0.005f && midX < safeEndX - 0.005f) {
        NmrCalibrationAnchor(normalizedX = midX, ppm = midPpm, normalizedY = safeMidY)
    } else null

    return NmrCalibrationAxis(
        startAnchor = NmrCalibrationAnchor(normalizedX = safeStartX, ppm = startPpm, normalizedY = safeStartY),
        endAnchor = NmrCalibrationAnchor(normalizedX = safeEndX, ppm = endPpm, normalizedY = safeEndY),
        midAnchor = safeMid,
        axisY = ((safeStartY + safeEndY) / 2f).coerceIn(0.03f, 0.97f)
    )
}

fun NmrPeak.toRecord(): ProtonNmrPeakRecord =
    ProtonNmrPeakRecord(
        id = id,
        ppm = ppm,
        multiplicityCode = multiplicity.code,
        normalizedX = normalizedX,
        normalizedY = normalizedY,
        assignmentNote = assignmentNote
    )

fun ProtonNmrPeakRecord.toPeak(): NmrPeak =
    NmrPeak(
        id = id.ifBlank { UUID.randomUUID().toString() },
        ppm = ppm,
        multiplicity = Multiplicity.fromCode(multiplicityCode),
        normalizedX = normalizedX.coerceIn(0f, 1f),
        normalizedY = normalizedY.coerceIn(0f, 1f),
        isSelected = false,
        assignmentNote = assignmentNote
    )

/**
 * Isolated local persistence layer for ¹H-NMR spectra under `filesDir/proton_nmr_spectra`.
 * Writes `profiles_index.json` atomically via `.tmp` rename and stores each spectrum's image
 * locally so gallery URI permissions never expire and every saved spectrum stays independent.
 */
class ProtonNmrWorkspaceStore(
    val baseDir: File
) {
    private val gson = Gson()
    private val indexFile = File(baseDir, INDEX_FILE_NAME)
    private val tempIndexFile = File(baseDir, "$INDEX_FILE_NAME.tmp")
    private val ioLock = Any()

    companion object {
        const val DIR_NAME = "proton_nmr_spectra"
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

        val FREQUENCY_PRESETS: List<Int> = listOf(300, 400, 500, 600)

        fun fromContext(context: Context): ProtonNmrWorkspaceStore =
            ProtonNmrWorkspaceStore(File(context.applicationContext.filesDir, DIR_NAME))
    }

    fun imageFileNameFor(profileId: String): String = "img_${profileId}.png"

    fun imageFile(imageFileName: String): File = File(baseDir, imageFileName)

    fun loadIndex(): ProtonNmrWorkspaceIndex = synchronized(ioLock) {
        if (!indexFile.exists()) return ProtonNmrWorkspaceIndex()
        return try {
            val raw = indexFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return ProtonNmrWorkspaceIndex()
            val parsed = gson.fromJson(raw, ProtonNmrWorkspaceIndex::class.java)
                ?: return ProtonNmrWorkspaceIndex()
            val sanitized = parsed.profiles.orEmpty().map { sanitizeProfile(it) }
            val activeId = parsed.activeProfileId?.takeIf { id -> sanitized.any { it.id == id } }
                ?: sanitized.firstOrNull()?.id
            ProtonNmrWorkspaceIndex(
                activeProfileId = activeId,
                profiles = sanitized
            )
        } catch (_: Exception) {
            ProtonNmrWorkspaceIndex()
        }
    }

    fun saveIndex(index: ProtonNmrWorkspaceIndex) = synchronized(ioLock) {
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
    private fun sanitizeProfile(raw: ProtonNmrSpectrumProfile): ProtonNmrSpectrumProfile {
        val now = System.currentTimeMillis()
        val safeId = if (raw.id.isNullOrBlank()) UUID.randomUUID().toString() else raw.id
        val safeTitle = if (raw.title.isNullOrBlank()) "Untitled ¹H Spectrum" else raw.title
        val safeSolvent = if (raw.solvent.isNullOrBlank()) "CDCl₃" else raw.solvent
        val safeFreq = if (raw.frequencyMHz <= 0) 400 else raw.frequencyMHz
        val safeNotes = raw.notes ?: ""
        val safeCal = raw.calibration ?: ProtonNmrCalibrationRecord()
        val safePeaks = (raw.peaks ?: emptyList()).map { peak ->
            peak.copy(
                id = if (peak.id.isNullOrBlank()) UUID.randomUUID().toString() else peak.id,
                multiplicityCode = if (peak.multiplicityCode.isNullOrBlank()) Multiplicity.SINGLET.code else peak.multiplicityCode,
                assignmentNote = peak.assignmentNote ?: ""
            )
        }
        val safeTol = if (raw.tolerancePpm <= 0.0 || raw.tolerancePpm.isNaN()) 0.20 else raw.tolerancePpm.coerceIn(0.05, 0.50)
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
