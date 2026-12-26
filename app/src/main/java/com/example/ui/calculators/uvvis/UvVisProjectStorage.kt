package com.example.ui.calculators.uvvis

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.gson.Gson
import java.io.File
import java.io.FileOutputStream

/**
 * Serializable snapshot of the active UV-Vis Band Gap workspace.
 * Stored as JSON in SharedPreferences so leaving the tool or restarting the app
 * preserves the calibrated axes, traced spline nodes, Tauc plot settings, and view state.
 */
data class UvVisProjectSnapshot(
    val activeTab: String? = UvVisTab.DIGITIZER.name,
    val activeMode: String? = UvVisMode.CALIBRATE.name,
    val yAxisQuantity: String? = YAxisQuantity.ABSORBANCE.name,
    val isSampleLoaded: Boolean = false,
    val savedImagePath: String? = null,
    val isZoomPanLocked: Boolean = false,
    val selectedCorner: String? = CalibrationCorner.ORIGIN.name,
    val calibration: UvVisCalibration2D? = null,
    val controlNodes: List<UvVisControlNode>? = null,
    val selectedNodeId: String? = null,
    val transitionType: String? = TaucTransitionType.DIRECT_ALLOWED.name,
    val fitWindowLowEv: Float? = null,
    val fitWindowHighEv: Float? = null,
    val hasAutoFitRunForCurrentCurve: Boolean = false,
    val isZoomToEdgeEnabled: Boolean = false,
    val statusHint: String? = null
)

/**
 * Persistence helper for the active UV-Vis Band Gap session.
 * Uses SharedPreferences + Gson JSON (matching the project's storage convention)
 * and stores imported spectrum images inside private internal app storage.
 */
object UvVisProjectStorage {

    const val PREFS_NAME = "uvvis_band_gap_project_prefs"
    const val PROJECT_KEY = "active_project_snapshot"
    const val IMAGE_FILE_NAME = "uvvis_active_project_image.png"

    private val gson = Gson()

    fun encode(snapshot: UvVisProjectSnapshot): String {
        return gson.toJson(snapshot)
    }

    fun decode(raw: String?): UvVisProjectSnapshot? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val parsed = gson.fromJson(raw, UvVisProjectSnapshot::class.java) ?: return null
            sanitizeSnapshot(parsed)
        }.getOrNull()
    }

    fun loadSnapshot(prefs: SharedPreferences?): UvVisProjectSnapshot? {
        if (prefs == null) return null
        val raw = runCatching { prefs.getString(PROJECT_KEY, null) }.getOrNull()
        return decode(raw)
    }

    fun saveSnapshot(prefs: SharedPreferences?, snapshot: UvVisProjectSnapshot) {
        if (prefs == null) return
        val json = encode(snapshot)
        runCatching {
            prefs.edit().putString(PROJECT_KEY, json).apply()
        }
    }

    fun clearSnapshot(prefs: SharedPreferences?) {
        if (prefs == null) return
        runCatching {
            prefs.edit().remove(PROJECT_KEY).apply()
        }
    }

    fun snapshotFromState(
        state: UvVisUiState,
        savedImagePath: String? = state.savedImagePath
    ): UvVisProjectSnapshot {
        val persistedPath = if (state.isSampleLoaded) null else savedImagePath
        return UvVisProjectSnapshot(
            activeTab = state.activeTab.name,
            activeMode = state.activeMode.name,
            yAxisQuantity = state.yAxisQuantity.name,
            isSampleLoaded = state.isSampleLoaded,
            savedImagePath = persistedPath,
            isZoomPanLocked = state.isZoomPanLocked,
            selectedCorner = state.selectedCorner?.name,
            calibration = state.calibration,
            controlNodes = state.controlNodes,
            selectedNodeId = state.selectedNodeId,
            transitionType = state.transitionType.name,
            fitWindowLowEv = state.fitWindowLowEv?.takeIf { it.isFinite() },
            fitWindowHighEv = state.fitWindowHighEv?.takeIf { it.isFinite() },
            hasAutoFitRunForCurrentCurve = state.hasAutoFitRunForCurrentCurve,
            isZoomToEdgeEnabled = state.isZoomToEdgeEnabled,
            statusHint = state.statusHint
        )
    }

    fun applyToState(
        snapshot: UvVisProjectSnapshot,
        restoredBitmap: Bitmap? = null,
        resolvedImagePath: String? = snapshot.savedImagePath
    ): UvVisUiState {
        val clean = sanitizeSnapshot(snapshot)
        val tab = parseEnum(clean.activeTab, UvVisTab.DIGITIZER)
        val mode = parseEnum(clean.activeMode, UvVisMode.CALIBRATE)
        val yQty = parseEnum(clean.yAxisQuantity, YAxisQuantity.ABSORBANCE)
        val corner = clean.selectedCorner?.let { parseEnumOrNull<CalibrationCorner>(it) }
        val transition = parseEnum(clean.transitionType, TaucTransitionType.DIRECT_ALLOWED)
        val calibration = clean.calibration ?: UvVisCalibration2D()
        val nodes = clean.controlNodes.orEmpty()
        val validSelectedNodeId = clean.selectedNodeId?.takeIf { id -> nodes.any { it.id == id } }

        val lowEv = clean.fitWindowLowEv?.takeIf { it.isFinite() }
        val highEv = clean.fitWindowHighEv?.takeIf { it.isFinite() }
        val (orderedLow, orderedHigh) = if (lowEv != null && highEv != null) {
            minOf(lowEv, highEv) to maxOf(lowEv, highEv)
        } else {
            null to null
        }

        val hasImage = restoredBitmap != null
        val isSample = clean.isSampleLoaded && hasImage
        val effectiveImagePath = if (isSample) null else resolvedImagePath

        return UvVisUiState(
            activeTab = tab,
            activeMode = mode,
            yAxisQuantity = yQty,
            spectrumBitmap = restoredBitmap,
            isSampleLoaded = isSample,
            savedImagePath = effectiveImagePath,
            isZoomPanLocked = clean.isZoomPanLocked,
            selectedCorner = corner,
            calibration = calibration,
            controlNodes = nodes,
            activeTraceStroke = emptyList(),
            selectedNodeId = validSelectedNodeId,
            transitionType = transition,
            fitWindowLowEv = orderedLow,
            fitWindowHighEv = orderedHigh,
            hasAutoFitRunForCurrentCurve = clean.hasAutoFitRunForCurrentCurve && orderedLow != null && orderedHigh != null,
            isZoomToEdgeEnabled = clean.isZoomToEdgeEnabled,
            statusHint = clean.statusHint
        )
    }

    fun getImageFile(filesDir: File?): File? {
        return filesDir?.let { File(it, IMAGE_FILE_NAME) }
    }

    /** Writes [bitmap] atomically as PNG inside app private storage and returns its absolute path. */
    fun saveBitmapToFile(filesDir: File?, bitmap: Bitmap): String? {
        val target = getImageFile(filesDir) ?: return null
        val parent = target.parentFile ?: return null
        val tempFile = File(parent, "${IMAGE_FILE_NAME}.tmp")
        return runCatching {
            if (!parent.exists()) parent.mkdirs()
            FileOutputStream(tempFile).use { out ->
                val ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                if (!ok) {
                    tempFile.delete()
                    return null
                }
                out.fd.sync()
            }
            if (target.exists()) target.delete()
            if (tempFile.renameTo(target)) {
                target.absolutePath
            } else {
                tempFile.copyTo(target, overwrite = true)
                tempFile.delete()
                target.absolutePath
            }
        }.getOrElse {
            runCatching { tempFile.delete() }
            null
        }
    }

    /** Loads a previously saved spectrum image as a mutable ARGB_8888 bitmap. */
    fun loadBitmapFromFile(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            if (decoded.isMutable && decoded.config == Bitmap.Config.ARGB_8888) {
                decoded
            } else {
                decoded.copy(Bitmap.Config.ARGB_8888, true)
            }
        }.getOrNull()
    }

    fun deleteImageFile(filesDir: File?) {
        val file = getImageFile(filesDir) ?: return
        runCatching {
            if (file.exists()) file.delete()
            val temp = File(filesDir, "${IMAGE_FILE_NAME}.tmp")
            if (temp.exists()) temp.delete()
        }
    }

    private fun sanitizeSnapshot(raw: UvVisProjectSnapshot): UvVisProjectSnapshot {
        val safeCal = raw.calibration?.takeIf {
            it.origin.u.isFinite() && it.origin.v.isFinite() &&
                it.xMax.u.isFinite() && it.xMax.v.isFinite() &&
                it.yMax.u.isFinite() && it.yMax.v.isFinite() &&
                it.lambdaMinNm.isFinite() && it.lambdaMaxNm.isFinite() &&
                it.yMin.isFinite() && it.yMaxVal.isFinite() &&
                it.lambdaMinNm > 0.0 && it.lambdaMaxNm > it.lambdaMinNm &&
                it.yMaxVal > it.yMin
        } ?: UvVisCalibration2D()

        val safeNodes = raw.controlNodes
            .orEmpty()
            .filter { node ->
                node.id.isNotBlank() &&
                    node.point.u.isFinite() && node.point.v.isFinite()
            }
            .map { node ->
                node.copy(
                    point = UvVisNormalizedPoint(
                        u = node.point.u.coerceIn(0f, 1f),
                        v = node.point.v.coerceIn(0f, 1f)
                    )
                )
            }
            .sortedBy { it.point.u }

        return raw.copy(
            calibration = safeCal,
            controlNodes = safeNodes,
            fitWindowLowEv = raw.fitWindowLowEv?.takeIf { it.isFinite() },
            fitWindowHighEv = raw.fitWindowHighEv?.takeIf { it.isFinite() }
        )
    }

    private inline fun <reified T : Enum<T>> parseEnum(value: String?, fallback: T): T {
        if (value.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(value) }.getOrDefault(fallback)
    }

    private inline fun <reified T : Enum<T>> parseEnumOrNull(value: String): T? {
        return runCatching { enumValueOf<T>(value) }.getOrNull()
    }
}
