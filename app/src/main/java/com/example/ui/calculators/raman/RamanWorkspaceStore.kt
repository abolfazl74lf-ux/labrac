package com.example.ui.calculators.raman

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.ir.CalibrationAnchor
import com.example.data.ir.IrCalibrationAxis
import com.example.data.ir.IrMarker
import com.example.data.raman.RamanCalibration2D
import com.google.gson.Gson
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Serializable record for a digitized Raman peak pin.
 */
data class RamanPeakRecord(
    val id: String = UUID.randomUUID().toString(),
    val normalizedX: Float = 0f,
    val normalizedY: Float = 0.5f,
    val wavenumber: Float = 0f,
    val transmission: Float = 100f,
    val intensity: Float? = null,
    val relIntensity: Float? = null,
    val assignmentNote: String = ""
)

/**
 * Serializable record for the Raman calibration axis (2-Point Linear or 3-Point Split),
 * including optional independent 2D anchor Y coordinates and Y-Max crosshair bounds
 * (`I Min`, `I Max`, `autoNormalize`) for tilted screenshots/photos.
 */
data class RamanCalibrationRecord(
    val startX: Float = 0.08f,
    val startWavenumber: Float = 0f,
    val endX: Float = 0.95f,
    val endWavenumber: Float = 3500f,
    val midX: Float? = null,
    val midWavenumber: Float? = null,
    val axisY: Float = 0.86f,
    val startY: Float? = null,
    val endY: Float? = null,
    val midY: Float? = null,
    val iMin: Float? = null,
    val iMax: Float? = null,
    val yMaxAnchorX: Float? = null,
    val yMaxAnchorY: Float? = null,
    val autoNormalize: Boolean? = null
)

/**
 * Complete persisted workspace profile for a single Raman spectrum.
 */
data class RamanSpectrumProfile(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled Raman Spectrum",
    val laserWavelengthNm: Int = 532,
    val sampleState: String = "Powder",
    val notes: String = "",
    val imageFileName: String? = null,
    val isSampleChart: Boolean = false,
    val calibration: RamanCalibrationRecord = RamanCalibrationRecord(),
    val peaks: List<RamanPeakRecord> = emptyList(),
    val toleranceCm: Float = 25f,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Root JSON index stored at `filesDir/raman_spectra/profiles_index.json`.
 */
data class RamanWorkspaceIndex(
    val activeProfileId: String? = null,
    val profiles: List<RamanSpectrumProfile> = emptyList()
)

fun IrCalibrationAxis.toRamanRecord(
    cal2d: RamanCalibration2D = RamanCalibration2D()
): RamanCalibrationRecord {
    val sy = resolvedStartY()
    val ey = resolvedEndY()
    val my = if (midAnchor != null) resolvedMidY() else null
    return RamanCalibrationRecord(
        startX = startAnchor.normalizedX,
        startWavenumber = startAnchor.wavenumber,
        endX = endAnchor.normalizedX,
        endWavenumber = endAnchor.wavenumber,
        midX = midAnchor?.normalizedX,
        midWavenumber = midAnchor?.wavenumber,
        axisY = ((sy + ey) / 2f).coerceIn(0.03f, 0.97f),
        startY = sy,
        endY = ey,
        midY = my,
        iMin = cal2d.iMin,
        iMax = cal2d.iMax,
        yMaxAnchorX = cal2d.yMaxAnchorX,
        yMaxAnchorY = cal2d.yMaxAnchorY,
        autoNormalize = cal2d.autoNormalize
    )
}

fun RamanCalibrationRecord.toCalibration2D(): RamanCalibration2D {
    val safeStartX = startX.coerceIn(0.001f, 0.98f)
    val safeAxisY = axisY.coerceIn(0.03f, 0.97f)
    val safeStartY = (startY?.takeIf { it.isFinite() } ?: safeAxisY).coerceIn(0.03f, 0.97f)
    val safeIMin = iMin?.takeIf { it.isFinite() } ?: 0f
    val rawIMax = iMax?.takeIf { it.isFinite() } ?: 100f
    val safeIMax = if (kotlin.math.abs(rawIMax - safeIMin) > 1e-4f) rawIMax else safeIMin + 100f
    val defaultTopY = (safeStartY - 0.78f).coerceAtLeast(0.08f).coerceAtMost((safeStartY - 0.14f).coerceAtLeast(0.03f))
    val safeYMaxX = (yMaxAnchorX?.takeIf { it.isFinite() } ?: safeStartX).coerceIn(0.001f, 0.999f)
    val safeYMaxY = (yMaxAnchorY?.takeIf { it.isFinite() } ?: defaultTopY).coerceIn(0.02f, 0.97f)
    return RamanCalibration2D(
        iMin = safeIMin,
        iMax = safeIMax,
        yMaxAnchorX = safeYMaxX,
        yMaxAnchorY = safeYMaxY,
        autoNormalize = autoNormalize ?: true
    )
}

fun RamanCalibrationRecord.toAxis(): IrCalibrationAxis {
    val safeStartX = startX.coerceIn(0.001f, 0.98f)
    val safeEndX = endX.coerceIn((safeStartX + 0.01f).coerceAtMost(0.999f), 0.999f)
    val safeAxisY = axisY.coerceIn(0.03f, 0.97f)
    val safeStartY = (startY?.takeIf { it.isFinite() } ?: safeAxisY).coerceIn(0.03f, 0.97f)
    val safeEndY = (endY?.takeIf { it.isFinite() } ?: safeAxisY).coerceIn(0.03f, 0.97f)
    val safeMid = if (
        midX != null &&
        midWavenumber != null &&
        midX > safeStartX + 0.005f &&
        midX < safeEndX - 0.005f
    ) {
        val interpolatedMidY = com.example.data.ir.IrCalibrationEngine.interpolateSegmentY(
            normalizedX = midX,
            x1 = safeStartX,
            y1 = safeStartY,
            x2 = safeEndX,
            y2 = safeEndY
        )
        val safeMidY = (midY?.takeIf { it.isFinite() } ?: interpolatedMidY).coerceIn(0.03f, 0.97f)
        CalibrationAnchor(
            normalizedX = midX,
            wavenumber = midWavenumber,
            normalizedY = safeMidY
        )
    } else null

    return IrCalibrationAxis(
        startAnchor = CalibrationAnchor(
            normalizedX = safeStartX,
            wavenumber = startWavenumber,
            normalizedY = safeStartY
        ),
        endAnchor = CalibrationAnchor(
            normalizedX = safeEndX,
            wavenumber = endWavenumber,
            normalizedY = safeEndY
        ),
        midAnchor = safeMid,
        axisY = ((safeStartY + safeEndY) / 2f).coerceIn(0.03f, 0.97f)
    )
}

fun IrMarker.toRamanRecord(
    normalizedY: Float = 0.5f,
    intensity: Float? = null,
    relIntensity: Float? = null,
    assignmentNote: String = ""
): RamanPeakRecord =
    RamanPeakRecord(
        id = id,
        normalizedX = normalizedX,
        normalizedY = normalizedY.coerceIn(0f, 1f),
        wavenumber = wavenumber,
        transmission = relIntensity ?: transmission,
        intensity = intensity,
        relIntensity = relIntensity,
        assignmentNote = assignmentNote
    )

fun RamanPeakRecord.toMarker(): IrMarker =
    IrMarker(
        id = id.ifBlank { UUID.randomUUID().toString() },
        normalizedX = normalizedX.coerceIn(0f, 1f),
        wavenumber = wavenumber,
        isSelected = false,
        transmission = relIntensity ?: transmission
    )

/**
 * Isolated local persistence layer for Raman spectra under `filesDir/raman_spectra`.
 * Writes `profiles_index.json` atomically via `.tmp` rename and stores each spectrum's image
 * locally so gallery URI permissions never expire and every saved spectrum stays independent.
 */
class RamanWorkspaceStore(
    val baseDir: File
) {
    private val gson = Gson()
    private val indexFile = File(baseDir, INDEX_FILE_NAME)
    private val tempIndexFile = File(baseDir, "$INDEX_FILE_NAME.tmp")
    private val ioLock = Any()

    companion object {
        const val DIR_NAME = "raman_spectra"
        const val INDEX_FILE_NAME = "profiles_index.json"

        val LASER_PRESETS: List<Int> = listOf(532, 633, 785, 1064)

        val SAMPLE_STATE_PRESETS: List<String> = listOf(
            "Powder",
            "Film",
            "Hydrogel",
            "Liquid",
            "Crystal",
            "Other"
        )

        fun fromContext(context: Context): RamanWorkspaceStore =
            RamanWorkspaceStore(File(context.applicationContext.filesDir, DIR_NAME))
    }

    fun imageFileNameFor(profileId: String): String = "img_${profileId}.png"

    fun imageFile(imageFileName: String): File = File(baseDir, imageFileName)

    fun loadIndex(): RamanWorkspaceIndex = synchronized(ioLock) {
        if (!indexFile.exists()) return RamanWorkspaceIndex()
        return try {
            val raw = indexFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return RamanWorkspaceIndex()
            val parsed = gson.fromJson(raw, RamanWorkspaceIndex::class.java)
                ?: return RamanWorkspaceIndex()
            val sanitized = parsed.profiles.orEmpty().map { sanitizeProfile(it) }
            val activeId = parsed.activeProfileId?.takeIf { id -> sanitized.any { it.id == id } }
                ?: sanitized.firstOrNull()?.id
            RamanWorkspaceIndex(
                activeProfileId = activeId,
                profiles = sanitized
            )
        } catch (_: Exception) {
            RamanWorkspaceIndex()
        }
    }

    fun saveIndex(index: RamanWorkspaceIndex) = synchronized(ioLock) {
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
    private fun sanitizeProfile(raw: RamanSpectrumProfile): RamanSpectrumProfile {
        val now = System.currentTimeMillis()
        val safeId = if (raw.id.isNullOrBlank()) UUID.randomUUID().toString() else raw.id
        val safeTitle = if (raw.title.isNullOrBlank()) "Untitled Raman Spectrum" else raw.title
        val safeLaser = if (raw.laserWavelengthNm <= 0) 532 else raw.laserWavelengthNm
        val safeState = if (raw.sampleState.isNullOrBlank()) "Powder" else raw.sampleState
        val safeNotes = raw.notes ?: ""
        val safeCal = raw.calibration ?: RamanCalibrationRecord()
        val safePeaks = (raw.peaks ?: emptyList()).map { peak ->
            peak.copy(
                id = if (peak.id.isNullOrBlank()) UUID.randomUUID().toString() else peak.id,
                normalizedX = peak.normalizedX.coerceIn(0f, 1f),
                normalizedY = peak.normalizedY.coerceIn(0f, 1f),
                assignmentNote = peak.assignmentNote ?: ""
            )
        }
        val safeTol = if (raw.toleranceCm <= 0f || raw.toleranceCm.isNaN()) 25f else raw.toleranceCm.coerceIn(5f, 100f)
        val safeCreated = if (raw.createdAtMillis <= 0L) now else raw.createdAtMillis
        val safeUpdated = if (raw.updatedAtMillis <= 0L) safeCreated else raw.updatedAtMillis

        return raw.copy(
            id = safeId,
            title = safeTitle,
            laserWavelengthNm = safeLaser,
            sampleState = safeState,
            notes = safeNotes,
            calibration = safeCal,
            peaks = safePeaks,
            toleranceCm = safeTol,
            createdAtMillis = safeCreated,
            updatedAtMillis = safeUpdated
        )
    }
}
