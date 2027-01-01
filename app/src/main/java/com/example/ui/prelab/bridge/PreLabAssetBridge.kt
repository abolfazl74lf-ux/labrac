package com.example.ui.prelab.bridge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ui.calculators.structure.SavedProject
import com.example.ui.calculators.structure.deserializeGraph
import com.example.ui.calculators.structure.generateMoleculeBitmap
import com.example.ui.calculators.structure.getAllSavedProjects
import com.example.ui.prelab.data.PreLabImageSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Metadata for an image asset stored inside internal app storage for a Pre-Lab sheet.
 */
data class PreLabSavedAsset(
    val filePath: String,
    val displayName: String,
    val sourceType: PreLabImageSource,
    val modifiedAt: Long
)

/**
 * Live pick/return bitmap handoff payload published by MolSketch or LabSetup.
 */
data class PreLabPendingAsset(
    val bitmap: Bitmap,
    val sourceType: PreLabImageSource,
    val caption: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * In-memory handoff bridge matching the existing MolSketchHandoffBridge / MolSketchBridge pattern.
 * Enables MolSketch or LabSetup to send a rendered Bitmap straight onto an active Pre-Lab canvas
 * without altering their existing saved archive formats.
 */
object PreLabHandoffBridge {
    private val _pendingAsset = MutableStateFlow<PreLabPendingAsset?>(null)
    val pendingAsset: StateFlow<PreLabPendingAsset?> = _pendingAsset.asStateFlow()

    fun publishFromMolSketch(bitmap: Bitmap, caption: String? = null) {
        _pendingAsset.value = PreLabPendingAsset(
            bitmap = bitmap,
            sourceType = PreLabImageSource.MOLSKETCH,
            caption = caption?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    fun publishFromLabSetup(bitmap: Bitmap, caption: String? = null) {
        _pendingAsset.value = PreLabPendingAsset(
            bitmap = bitmap,
            sourceType = PreLabImageSource.LABSETUP,
            caption = caption?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    fun consumePendingAsset(): PreLabPendingAsset? {
        val current = _pendingAsset.value
        _pendingAsset.value = null
        return current
    }

    fun clear() {
        _pendingAsset.value = null
    }
}

/**
 * File-backed result payload returned from MolSketch or LabSetup Insert-to-Pre-Lab mode.
 */
data class PreLabInsertResult(
    val imageFilePath: String,
    val label: String,
    val sourceType: PreLabImageSource,
    val targetCenterX: Float? = null,
    val targetCenterY: Float? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Return-mode navigation bridge preserving the active Pre-Lab sheet context and viewport center
 * across round-trips into MolSketch or LabSetup.
 */
object PreLabInsertBridge {
    @Volatile
    var activeSheetId: String? = null
        private set

    @Volatile
    var targetViewportCenterX: Float? = null
        private set

    @Volatile
    var targetViewportCenterY: Float? = null
        private set

    private val _pendingResult = MutableStateFlow<PreLabInsertResult?>(null)
    val pendingResult: StateFlow<PreLabInsertResult?> = _pendingResult.asStateFlow()

    fun prepareReturnContext(sheetId: String, centerX: Float, centerY: Float) {
        activeSheetId = sheetId
        targetViewportCenterX = centerX
        targetViewportCenterY = centerY
    }

    fun publishResult(
        imageFilePath: String,
        label: String,
        sourceType: PreLabImageSource
    ) {
        _pendingResult.value = PreLabInsertResult(
            imageFilePath = imageFilePath,
            label = label.trim(),
            sourceType = sourceType,
            targetCenterX = targetViewportCenterX,
            targetCenterY = targetViewportCenterY
        )
    }

    fun consumeResult(): PreLabInsertResult? {
        val current = _pendingResult.value
        _pendingResult.value = null
        return current
    }

    fun clear() {
        activeSheetId = null
        targetViewportCenterX = null
        targetViewportCenterY = null
        _pendingResult.value = null
    }
}

/**
 * Cross-tool import bridge for:
 *  - Saved MolSketch drawings (renders off-screen to internal PNG via [generateMoleculeBitmap])
 *  - Saved LabSetup PNG/JPG exports inside `filesDir/labsetup_exports/`
 *  - Zero-permission Phone Gallery images via [ActivityResultContracts.PickVisualMedia]
 */
object PreLabAssetBridge {

    const val PRELAB_ASSETS_DIR = "prelab_assets"
    const val LABSETUP_EXPORTS_DIR = "labsetup_exports"
    private const val MAX_IMPORT_BYTES = 25L * 1024L * 1024L // 25 MB safety limit
    private const val MAX_IMAGE_DIMENSION_PX = 2048

    /**
     * Convenience request builder for the zero-permission Android Photo Picker.
     */
    fun buildGalleryPickerRequest(): PickVisualMediaRequest =
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    fun assetsDir(context: Context): File =
        File(context.applicationContext.filesDir, PRELAB_ASSETS_DIR).apply { mkdirs() }

    fun labSetupExportsDir(context: Context): File =
        File(context.applicationContext.filesDir, LABSETUP_EXPORTS_DIR).apply { mkdirs() }

    /**
     * Lists all saved MolSketch projects stored in SharedPreferences.
     */
    suspend fun listMolSketchProjects(context: Context): List<SavedProject> =
        withContext(Dispatchers.IO) {
            runCatching { getAllSavedProjects(context.applicationContext) }
                .getOrDefault(emptyList())
                .sortedByDescending { it.timestamp }
        }

    /**
     * Renders a saved MolSketch [SavedProject] into a PNG inside `filesDir/prelab_assets/`
     * and returns the validated local file path.
     */
    suspend fun importMolSketchProjectToFile(
        context: Context,
        project: SavedProject,
        transparentBackground: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val graph = deserializeGraph(project.jsonGraph)
            require(graph.atoms.isNotEmpty() || graph.arrows.isNotEmpty()) {
                "Selected MolSketch drawing is empty."
            }
            val bitmap = generateMoleculeBitmap(
                graph = graph,
                transparentBackground = transparentBackground
            )
            try {
                persistBitmapInternal(
                    context = context,
                    bitmap = bitmap,
                    prefix = "molsketch_${sanitizeFileToken(project.id)}"
                )
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    /**
     * Lists saved LabSetup PNG/JPG files stored inside `filesDir/labsetup_exports/`.
     */
    suspend fun listSavedLabSetupImages(context: Context): List<PreLabSavedAsset> =
        withContext(Dispatchers.IO) {
            val dir = labSetupExportsDir(context)
            dir.listFiles()
                ?.asSequence()
                ?.filter { it.isFile && isSupportedImageFile(it.name) }
                ?.sortedByDescending { it.lastModified() }
                ?.map { file ->
                    PreLabSavedAsset(
                        filePath = file.absolutePath,
                        displayName = file.nameWithoutExtension.replace('_', ' '),
                        sourceType = PreLabImageSource.LABSETUP,
                        modifiedAt = file.lastModified()
                    )
                }
                ?.toList()
                ?: emptyList()
        }

    /**
     * Persists a LabSetup apparatus bitmap into `filesDir/labsetup_exports/` so it can
     * be browsed later from Pre-Lab Sheet Designer as well as shared via handoff.
     */
    suspend fun saveLabSetupBitmapToLibrary(
        context: Context,
        bitmap: Bitmap,
        name: String = "Lab Setup"
    ): Result<PreLabSavedAsset> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFileToken(name).ifBlank { "lab_setup" }
            val file = File(
                labSetupExportsDir(context),
                "${safeName}_${System.currentTimeMillis()}.png"
            )
            writePng(bitmap, file)
            PreLabSavedAsset(
                filePath = file.absolutePath,
                displayName = name.trim().ifBlank { "Lab Setup" },
                sourceType = PreLabImageSource.LABSETUP,
                modifiedAt = file.lastModified()
            )
        }
    }

    /**
     * Copies a LabSetup library file into `filesDir/prelab_assets/` so deleting the library
     * image later never breaks a saved Pre-Lab sheet.
     */
    suspend fun importLabSetupAssetToFile(
        context: Context,
        asset: PreLabSavedAsset
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val source = File(asset.filePath).canonicalFile
            val allowedRoot = labSetupExportsDir(context).canonicalFile
            require(source.path.startsWith(allowedRoot.path + File.separator) && source.exists()) {
                "Invalid LabSetup image path."
            }
            val ext = source.extension.lowercase().takeIf { it in setOf("png", "jpg", "jpeg", "webp") } ?: "png"
            val dest = File(assetsDir(context), "labsetup_${UUID.randomUUID()}.$ext")
            source.inputStream().use { input ->
                FileOutputStream(dest).use { output ->
                    copyWithLimit(input, output, MAX_IMPORT_BYTES)
                }
            }
            dest.absolutePath
        }
    }

    /**
     * Copies an image picked via [ActivityResultContracts.PickVisualMedia] into internal
     * app storage (`filesDir/prelab_assets/`) so the Pre-Lab sheet remains valid permanently
     * even if the gallery photo is moved or deleted.
     */
    suspend fun copyGalleryUriToInternalStorage(
        context: Context,
        uri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val appContext = context.applicationContext
            val resolver = appContext.contentResolver
            val mimeType = resolver.getType(uri)
            val ext = MimeTypeMap.getSingleton()
                .getExtensionFromMimeType(mimeType)
                ?.lowercase()
                ?.takeIf { it in setOf("png", "jpg", "jpeg", "webp") }
                ?: "png"

            val dest = File(assetsDir(appContext), "gallery_${UUID.randomUUID()}.$ext")
            val inputStream = resolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to open selected image.")
            inputStream.use { input ->
                FileOutputStream(dest).use { output ->
                    copyWithLimit(input, output, MAX_IMPORT_BYTES)
                }
            }
            if (!isDecodableImage(dest)) {
                dest.delete()
                throw IllegalArgumentException("Selected file is not a valid image.")
            }
            dest.absolutePath
        }
    }

    /**
     * Saves a handed-off [Bitmap] (from [PreLabHandoffBridge]) into `filesDir/prelab_assets/`.
     */
    suspend fun saveBitmapToAssetFile(
        context: Context,
        bitmap: Bitmap,
        sourceType: PreLabImageSource
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val prefix = sourceType.name.lowercase()
            persistBitmapInternal(context = context, bitmap = bitmap, prefix = prefix)
        }
    }

    /**
     * Saves a rendered high-resolution diagram [Bitmap] from MolSketch or LabSetup Insert mode
     * into `filesDir/prelab_assets/asset_<uuid>.png` on [Dispatchers.IO].
     */
    suspend fun saveBitmapAsPreLabAssetPng(
        context: Context,
        bitmap: Bitmap
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            persistBitmapInternal(context = context, bitmap = bitmap, prefix = "asset")
        }
    }

    /**
     * Reads image width/height using bounds-only decoding (zero full bitmap allocation).
     */
    fun readImageDimensions(filePath: String): Pair<Int, Int>? {
        if (filePath.isBlank()) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(filePath, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) opts.outWidth to opts.outHeight else null
        }.getOrNull()
    }

    /**
     * Pure helper returning crisp aspect-ratio-preserving world dimensions `(width, height)`
     * bounded within `[maxWidth] x [maxHeight]` and at least `[minEdge]` on its longest side.
     */
    fun computeDiagramDisplaySize(
        bitmapWidth: Int,
        bitmapHeight: Int,
        maxWidth: Float = 360f,
        maxHeight: Float = 260f,
        minEdge: Float = 140f
    ): Pair<Float, Float> {
        if (bitmapWidth <= 0 || bitmapHeight <= 0) return 320f to 220f
        val aspect = bitmapWidth.toFloat() / bitmapHeight.toFloat()
        var w = maxWidth
        var h = w / aspect
        if (h > maxHeight) {
            h = maxHeight
            w = h * aspect
        }
        val longest = maxOf(w, h)
        if (longest < minEdge && longest > 0f) {
            val scale = minEdge / longest
            w *= scale
            h *= scale
        }
        return w.coerceIn(96f, maxWidth) to h.coerceIn(72f, maxHeight)
    }

    /**
     * Returns true if [filePath] resolves inside `filesDir/prelab_assets/` or `filesDir/labsetup_exports/`
     * and exists on disk.
     */
    fun isSafePreLabAssetPath(context: Context, filePath: String): Boolean {
        if (filePath.isBlank()) return false
        return runCatching {
            val candidate = File(filePath).canonicalFile
            val assetsRoot = assetsDir(context).canonicalFile.path + File.separator
            val labSetupRoot = labSetupExportsDir(context).canonicalFile.path + File.separator
            candidate.isFile && (candidate.path.startsWith(assetsRoot) || candidate.path.startsWith(labSetupRoot))
        }.getOrDefault(false)
    }

    /**
     * Deletes an internal Pre-Lab asset file safely (never deletes outside `filesDir/prelab_assets/`).
     */
    fun deleteInternalAssetIfOwned(context: Context, filePath: String): Boolean {
        if (filePath.isBlank()) return false
        return runCatching {
            val candidate = File(filePath).canonicalFile
            val assetsRoot = assetsDir(context).canonicalFile.path + File.separator
            if (candidate.isFile && candidate.path.startsWith(assetsRoot)) {
                candidate.delete()
            } else {
                false
            }
        }.getOrDefault(false)
    }

    private fun persistBitmapInternal(
        context: Context,
        bitmap: Bitmap,
        prefix: String
    ): String {
        val scaled = downscaleIfNeeded(bitmap, MAX_IMAGE_DIMENSION_PX)
        val file = File(assetsDir(context), "${sanitizeFileToken(prefix)}_${UUID.randomUUID()}.png")
        try {
            writePng(scaled, file)
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
        return file.absolutePath
    }

    private fun writePng(bitmap: Bitmap, file: File) {
        FileOutputStream(file).use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                "Failed to encode image as PNG."
            }
            out.flush()
        }
    }

    private fun downscaleIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) return source
        val ratio = minOf(maxDim.toFloat() / w.toFloat(), maxDim.toFloat() / h.toFloat())
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun copyWithLimit(input: java.io.InputStream, output: java.io.OutputStream, maxBytes: Long) {
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Image exceeds maximum allowed size (25 MB).")
            }
            output.write(buffer, 0, read)
        }
        output.flush()
    }

    private fun isDecodableImage(file: File): Boolean {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return opts.outWidth > 0 && opts.outHeight > 0
    }

    private fun isSupportedImageFile(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".png") ||
            lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") ||
            lower.endsWith(".webp")
    }

    private fun sanitizeFileToken(raw: String): String {
        return raw.lowercase()
            .replace(Regex("[^a-z0-9_-]"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "asset" }
    }
}
