package com.example.ui.calculators.ir

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.ir.CalibrationAnchor
import com.example.data.ir.IrCalibrationAxis
import com.example.data.ir.IrMarker
import com.google.gson.Gson
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Serializable record for a digitized FT-IR peak pin.
 */
data class IrPeakRecord(
    val id: String = UUID.randomUUID().toString(),
    val normalizedX: Float = 0f,
    val normalizedY: Float = 0.5f,
    val wavenumber: Float = 0f,
    val transmission: Float = 100f,
    val assignmentNote: String = ""
)

/**
 * Serializable record for the FT-IR calibration axis (Linear 2-Pt or Piecewise 3-Pt),
 * including optional independent 2D anchor Y coordinates for tilted screenshots/photos.
 */
data class IrCalibrationRecord(
    val startX: Float = 0.08f,
    val startWavenumber: Float = 4000f,
    val endX: Float = 0.95f,
    val endWavenumber: Float = 400f,
    val midX: Float? = null,
    val midWavenumber: Float? = null,
    val axisY: Float = 0.86f,
    val startY: Float? = null,
    val endY: Float? = null,
    val midY: Float? = null
)

/**
 * Complete persisted workspace profile for a single FT-IR spectrum.
 */
data class IrSpectrumProfile(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled FT-IR Spectrum",
    val samplingMode: String = "ATR",
    val yAxisMode: String = "%T",
    val notes: String = "",
    val imageFileName: String? = null,
    val isSampleChart: Boolean = false,
    val calibration: IrCalibrationRecord = IrCalibrationRecord(),
    val peaks: List<IrPeakRecord> = emptyList(),
    val toleranceCm: Float = 25f,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Root JSON index stored at `filesDir/ftir_spectra/profiles_index.json`.
 */
data class IrWorkspaceIndex(
    val activeProfileId: String? = null,
    val profiles: List<IrSpectrumProfile> = emptyList()
)

fun IrCalibrationAxis.toIrRecord(): IrCalibrationRecord {
    val sy = resolvedStartY()
    val ey = resolvedEndY()
    val my = if (midAnchor != null) resolvedMidY() else null
    return IrCalibrationRecord(
        startX = startAnchor.normalizedX,
        startWavenumber = startAnchor.wavenumber,
        endX = endAnchor.normalizedX,
        endWavenumber = endAnchor.wavenumber,
        midX = midAnchor?.normalizedX,
        midWavenumber = midAnchor?.wavenumber,
        axisY = ((sy + ey) / 2f).coerceIn(0.03f, 0.97f),
        startY = sy,
        endY = ey,
        midY = my
    )
}

fun IrCalibrationRecord.toAxis(): IrCalibrationAxis {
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

fun IrMarker.toIrRecord(
    normalizedY: Float = 0.5f,
    assignmentNote: String = ""
): IrPeakRecord =
    IrPeakRecord(
        id = id,
        normalizedX = normalizedX,
        normalizedY = normalizedY.coerceIn(0f, 1f),
        wavenumber = wavenumber,
        transmission = transmission,
        assignmentNote = assignmentNote
    )

fun IrPeakRecord.toMarker(): IrMarker =
    IrMarker(
        id = id.ifBlank { UUID.randomUUID().toString() },
        normalizedX = normalizedX.coerceIn(0f, 1f),
        wavenumber = wavenumber,
        isSelected = false,
        transmission = transmission
    )

/**
 * Isolated local persistence layer for FT-IR spectra under `filesDir/ftir_spectra`.
 * Writes `profiles_index.json` atomically via `.tmp` rename and stores each spectrum's image
 * locally so gallery URI permissions never expire and every saved spectrum stays independent.
 */
class IrWorkspaceStore(
    val baseDir: File
) {
    private val gson = Gson()
    private val indexFile = File(baseDir, INDEX_FILE_NAME)
    private val tempIndexFile = File(baseDir, "$INDEX_FILE_NAME.tmp")
    private val ioLock = Any()

    companion object {
        const val DIR_NAME = "ftir_spectra"
        const val INDEX_FILE_NAME = "profiles_index.json"

        val SAMPLING_MODE_PRESETS: List<String> = listOf(
            "ATR",
            "KBr Pellet",
            "Liquid Film",
            "Nujol Mull",
            "Gas",
            "Other"
        )

        val Y_AXIS_MODE_PRESETS: List<String> = listOf("%T", "Abs")

        fun fromContext(context: Context): IrWorkspaceStore =
            IrWorkspaceStore(File(context.applicationContext.filesDir, DIR_NAME))
    }

    fun imageFileNameFor(profileId: String): String = "img_${profileId}.png"

    fun imageFile(imageFileName: String): File = File(baseDir, imageFileName)

    fun loadIndex(): IrWorkspaceIndex = synchronized(ioLock) {
        if (!indexFile.exists()) return IrWorkspaceIndex()
        return try {
            val raw = indexFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return IrWorkspaceIndex()
            val parsed = gson.fromJson(raw, IrWorkspaceIndex::class.java)
                ?: return IrWorkspaceIndex()
            val sanitized = parsed.profiles.orEmpty().map { sanitizeProfile(it) }
            val activeId = parsed.activeProfileId?.takeIf { id -> sanitized.any { it.id == id } }
                ?: sanitized.firstOrNull()?.id
            IrWorkspaceIndex(
                activeProfileId = activeId,
                profiles = sanitized
            )
        } catch (_: Exception) {
            IrWorkspaceIndex()
        }
    }

    fun saveIndex(index: IrWorkspaceIndex) = synchronized(ioLock) {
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
    private fun sanitizeProfile(raw: IrSpectrumProfile): IrSpectrumProfile {
        val now = System.currentTimeMillis()
        val safeId = if (raw.id.isNullOrBlank()) UUID.randomUUID().toString() else raw.id
        val safeTitle = if (raw.title.isNullOrBlank()) "Untitled FT-IR Spectrum" else raw.title
        val safeMode = if (raw.samplingMode.isNullOrBlank()) "ATR" else raw.samplingMode
        val safeAxis = if (raw.yAxisMode == "Abs") "Abs" else "%T"
        val safeNotes = raw.notes ?: ""
        val safeCal = raw.calibration ?: IrCalibrationRecord()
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
            samplingMode = safeMode,
            yAxisMode = safeAxis,
            notes = safeNotes,
            calibration = safeCal,
            peaks = safePeaks,
            toleranceCm = safeTol,
            createdAtMillis = safeCreated,
            updatedAtMillis = safeUpdated
        )
    }
}
