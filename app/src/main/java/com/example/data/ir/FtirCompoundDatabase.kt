package com.example.data.ir

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import android.util.Log
import com.example.data.DbLoadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * Reference FT-IR absorption band (wavenumber in cm⁻¹, normalized relative intensity 0–100).
 */
data class FtirRefPeak(
    val wavenumber: Float,
    val intensity: Float
)

/**
 * Reference FT-IR compound entry used by the offline compound matcher.
 */
data class FtirReferenceCompound(
    val id: String,
    val name: String,
    val category: String,
    val source: String,
    val peaks: List<FtirRefPeak>,
    val d1: ByteArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FtirReferenceCompound) return false
        return id == other.id &&
            name == other.name &&
            category == other.category &&
            source == other.source &&
            peaks == other.peaks &&
            (d1?.contentEquals(other.d1) ?: (other.d1 == null))
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + category.hashCode()
        result = 31 * result + source.hashCode()
        result = 31 * result + peaks.hashCode()
        result = 31 * result + (d1?.contentHashCode() ?: 0)
        return result
    }
}

/**
 * Loaded FT-IR library bundle plus human-readable status metadata for UI display.
 */
data class FtirLoadedLibrary(
    val compounds: List<FtirReferenceCompound>,
    val statusLabel: String,
    val isFullAssetLoaded: Boolean,
    val license: String,
    val grid: List<Int>,
    val diagnosticMessage: String? = null
)

/**
 * Streaming offline FT-IR reference database loader backed by `assets/ftir_library.json.gz`,
 * with a built-in 30-compound lab starter library fallback.
 */
object FtirCompoundDatabase {

    private const val LOG_TAG = "LabracDB"
    const val ASSET_FILE_NAME = "ftir_library.json.gz"
    private const val DEFAULT_SOURCE = "Open Specy (CC BY 4.0)"
    private const val STARTER_SOURCE = "Starter Lab DB"

    private val loadMutex = Mutex()

    @Volatile
    private var cachedLibrary: FtirLoadedLibrary? = null

    private val _loadState = MutableStateFlow(
        DbLoadState(
            isLoading = false,
            loadedCount = 0,
            sourceLabel = "Loading offline library...",
            diagnosticMessage = null
        )
    )
    val loadState: StateFlow<DbLoadState> = _loadState.asStateFlow()

    /**
     * Returns the built-in 30-compound starter library (pure Kotlin, zero Android I/O).
     */
    fun starterLibrary(diagnosticMessage: String? = null): FtirLoadedLibrary = FtirLoadedLibrary(
        compounds = STARTER_COMPOUNDS,
        statusLabel = "Starter DB: ${STARTER_COMPOUNDS.size} spectra",
        isFullAssetLoaded = false,
        license = "Built-in Lab Reference",
        grid = emptyList(),
        diagnosticMessage = diagnosticMessage
    )

    /**
     * Alias for [loadFromAssets] that always uses [Context.getApplicationContext].
     */
    suspend fun loadDatabase(context: Context): FtirLoadedLibrary =
        loadFromAssets(context.applicationContext)

    /**
     * Lazily loads `assets/ftir_library.json.gz` on [Dispatchers.IO] using streaming [JsonReader].
     * Caches only full asset loads so transient failures can recover on retry.
     * Never swallows errors silently — logs to [LOG_TAG] and exposes [DbLoadState.diagnosticMessage].
     */
    suspend fun loadFromAssets(context: Context): FtirLoadedLibrary {
        val appContext = context.applicationContext
        cachedLibrary?.takeIf { it.isFullAssetLoaded }?.let { cached ->
            _loadState.value = DbLoadState(
                isLoading = false,
                loadedCount = cached.compounds.size,
                sourceLabel = cached.statusLabel,
                diagnosticMessage = null
            )
            return cached
        }

        return withContext(Dispatchers.IO) {
            loadMutex.withLock {
                cachedLibrary?.takeIf { it.isFullAssetLoaded }?.let { cached ->
                    _loadState.value = DbLoadState(
                        isLoading = false,
                        loadedCount = cached.compounds.size,
                        sourceLabel = cached.statusLabel,
                        diagnosticMessage = null
                    )
                    return@withLock cached
                }

                _loadState.value = DbLoadState(
                    isLoading = true,
                    loadedCount = STARTER_COMPOUNDS.size,
                    sourceLabel = "Loading offline library...",
                    diagnosticMessage = null
                )

                val result = try {
                    val resolvedName = resolveAssetFileName(appContext, ASSET_FILE_NAME)
                    if (resolvedName == null) {
                        val available = listRootAssetsSafe(appContext)
                        val msg = "$ASSET_FILE_NAME not found. Assets found: $available"
                        Log.e(LOG_TAG, "[FT-IR] $msg")
                        starterLibrary(diagnosticMessage = msg)
                    } else {
                        val parsed = parseAssetLibrary(appContext, resolvedName)
                        if (parsed.compounds.isEmpty()) {
                            val msg = "Asset load failed: $resolvedName parsed 0 valid FT-IR entries."
                            Log.e(LOG_TAG, "[FT-IR] $msg")
                            starterLibrary(diagnosticMessage = msg)
                        } else {
                            Log.i(
                                LOG_TAG,
                                "[FT-IR] Loaded ${parsed.compounds.size} spectra from assets/$resolvedName"
                            )
                            cachedLibrary = parsed
                            parsed
                        }
                    }
                } catch (e: FileNotFoundException) {
                    val available = listRootAssetsSafe(appContext)
                    val msg = "$ASSET_FILE_NAME not found. Assets found: $available"
                    Log.e(LOG_TAG, "[FT-IR] $msg", e)
                    starterLibrary(diagnosticMessage = msg)
                } catch (e: Throwable) {
                    val detail = e.message?.takeIf { it.isNotBlank() } ?: "unknown error"
                    val msg = "Asset load failed: ${e.javaClass.simpleName}: $detail"
                    Log.e(LOG_TAG, "[FT-IR] $msg", e)
                    starterLibrary(diagnosticMessage = msg)
                }

                _loadState.value = DbLoadState(
                    isLoading = false,
                    loadedCount = result.compounds.size,
                    sourceLabel = result.statusLabel,
                    diagnosticMessage = result.diagnosticMessage
                )
                result
            }
        }
    }

    private fun resolveAssetFileName(context: Context, targetName: String): String? {
        val assetsList = try {
            context.assets.list("")?.toList().orEmpty()
        } catch (e: Exception) {
            Log.e(LOG_TAG, "[FT-IR] Failed to list assets directory", e)
            return targetName
        }

        // 1. Exact match
        if (assetsList.contains(targetName)) return targetName

        // 2. Case-insensitive match inside root assets/
        val caseMatch = assetsList.firstOrNull { it.equals(targetName, ignoreCase = true) }
        if (caseMatch != null) {
            Log.w(LOG_TAG, "[FT-IR] Matched asset case-insensitively: '$caseMatch' for '$targetName'")
            return caseMatch
        }

        // 3. Fallback if an uncompressed copy exists without .gz
        val baseName = targetName.removeSuffix(".gz")
        val plainMatch = assetsList.firstOrNull { it.equals(baseName, ignoreCase = true) }
        if (plainMatch != null) {
            Log.w(LOG_TAG, "[FT-IR] Matched fallback asset: '$plainMatch'")
            return plainMatch
        }

        return null
    }

    private fun listRootAssetsSafe(context: Context): String {
        return try {
            val files = context.assets.list("")?.sorted().orEmpty()
            if (files.isEmpty()) "[]" else files.toString()
        } catch (e: Exception) {
            "[error listing assets: ${e.javaClass.simpleName}]"
        }
    }

    private fun openJsonStream(rawStream: InputStream): InputStream {
        val buffered = BufferedInputStream(rawStream, 32 * 1024)
        buffered.mark(2)
        val b0 = buffered.read()
        val b1 = buffered.read()
        buffered.reset()
        return if (b0 == 0x1F && b1 == 0x8B) {
            GZIPInputStream(buffered, 32 * 1024)
        } else {
            buffered
        }
    }

    private fun parseAssetLibrary(context: Context, assetName: String): FtirLoadedLibrary {
        var license = "CC BY 4.0 (Derived from Open Specy)"
        val grid = ArrayList<Int>(3)
        val compounds = ArrayList<FtirReferenceCompound>(4600)

        context.assets.open(assetName).use { raw ->
            openJsonStream(raw).use { jsonStream ->
                JsonReader(InputStreamReader(jsonStream, StandardCharsets.UTF_8)).use { reader ->
                    if (reader.peek() == JsonToken.NULL) {
                        reader.nextNull()
                    } else if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "license" -> license = readStringOrNull(reader) ?: license
                                "grid" -> {
                                    when (reader.peek()) {
                                        JsonToken.NULL -> reader.nextNull()
                                        JsonToken.BEGIN_ARRAY -> {
                                            reader.beginArray()
                                            while (reader.hasNext()) {
                                                readIntOrNull(reader)?.let { grid.add(it) }
                                            }
                                            reader.endArray()
                                        }
                                        else -> reader.skipValue()
                                    }
                                }
                                "entries" -> {
                                    when (reader.peek()) {
                                        JsonToken.NULL -> reader.nextNull()
                                        JsonToken.BEGIN_ARRAY -> {
                                            reader.beginArray()
                                            while (reader.hasNext()) {
                                                readCompoundEntry(reader)?.let { compounds.add(it) }
                                            }
                                            reader.endArray()
                                        }
                                        else -> reader.skipValue()
                                    }
                                }
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    } else {
                        reader.skipValue()
                    }
                }
            }
        }

        val count = compounds.size
        val statusLabel = String.format(Locale.US, "Offline DB: %,d spectra · %s", count, DEFAULT_SOURCE)
        return FtirLoadedLibrary(
            compounds = compounds,
            statusLabel = statusLabel,
            isFullAssetLoaded = true,
            license = license,
            grid = grid,
            diagnosticMessage = null
        )
    }

    private fun readCompoundEntry(reader: JsonReader): FtirReferenceCompound? {
        when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                return null
            }
            JsonToken.BEGIN_OBJECT -> Unit
            else -> {
                reader.skipValue()
                return null
            }
        }

        var id = ""
        var name = ""
        var category = ""
        var source = DEFAULT_SOURCE
        var peaks: ArrayList<FtirRefPeak>? = null
        var d1List: ArrayList<Byte>? = null

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = readStringOrNull(reader).orEmpty()
                "name" -> name = readStringOrNull(reader).orEmpty()
                "category" -> category = readStringOrNull(reader).orEmpty()
                "source" -> source = readStringOrNull(reader)?.takeIf { it.isNotBlank() } ?: DEFAULT_SOURCE
                "peaks" -> {
                    when (reader.peek()) {
                        JsonToken.NULL -> reader.nextNull()
                        JsonToken.BEGIN_ARRAY -> {
                            val parsedPeaks = ArrayList<FtirRefPeak>(16)
                            reader.beginArray()
                            while (reader.hasNext()) {
                                when (reader.peek()) {
                                    JsonToken.NULL -> reader.nextNull()
                                    JsonToken.BEGIN_ARRAY -> {
                                        reader.beginArray()
                                        val wn = if (reader.hasNext()) readFloatOrNull(reader) else null
                                        val intensity = if (reader.hasNext()) readFloatOrNull(reader) else null
                                        while (reader.hasNext()) {
                                            if (reader.peek() == JsonToken.NULL) {
                                                reader.nextNull()
                                            } else {
                                                reader.skipValue()
                                            }
                                        }
                                        reader.endArray()
                                        if (wn != null && intensity != null &&
                                            wn.isFinite() && intensity.isFinite() &&
                                            wn > 0f && intensity >= 0f
                                        ) {
                                            parsedPeaks.add(FtirRefPeak(wn, intensity.coerceIn(0f, 100f)))
                                        }
                                    }
                                    else -> reader.skipValue()
                                }
                            }
                            reader.endArray()
                            peaks = parsedPeaks
                        }
                        else -> reader.skipValue()
                    }
                }
                "d1" -> {
                    when (reader.peek()) {
                        JsonToken.NULL -> reader.nextNull()
                        JsonToken.BEGIN_ARRAY -> {
                            val bytes = ArrayList<Byte>(200)
                            reader.beginArray()
                            while (reader.hasNext()) {
                                readByteOrNull(reader)?.let { bytes.add(it) }
                            }
                            reader.endArray()
                            d1List = bytes
                        }
                        else -> reader.skipValue()
                    }
                }
                else -> {
                    if (reader.peek() == JsonToken.NULL) {
                        reader.nextNull()
                    } else {
                        reader.skipValue()
                    }
                }
            }
        }
        reader.endObject()

        val finalPeaks = peaks ?: return null
        if (finalPeaks.isEmpty()) return null
        val cleanName = name.trim().ifBlank { id.ifBlank { "Unnamed Spectrum" } }
        val cleanCategory = category.trim().ifBlank { "Uncategorized" }
        val cleanId = id.trim().ifBlank { "OS-${cleanName.hashCode()}" }

        return FtirReferenceCompound(
            id = cleanId,
            name = cleanName,
            category = cleanCategory,
            source = source.trim(),
            peaks = finalPeaks,
            d1 = d1List?.toByteArray()
        )
    }

    private fun readStringOrNull(reader: JsonReader): String? {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            JsonToken.STRING -> reader.nextString()
            JsonToken.NUMBER -> reader.nextString()
            JsonToken.BOOLEAN -> reader.nextBoolean().toString()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readIntOrNull(reader: JsonReader): Int? {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            JsonToken.NUMBER -> reader.nextDouble().toInt()
            JsonToken.STRING -> reader.nextString().toDoubleOrNull()?.toInt()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readFloatOrNull(reader: JsonReader): Float? {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            JsonToken.NUMBER -> reader.nextDouble().toFloat()
            JsonToken.STRING -> reader.nextString().toFloatOrNull()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readByteOrNull(reader: JsonReader): Byte? {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            JsonToken.NUMBER -> reader.nextDouble().toInt().coerceIn(-99, 99).toByte()
            JsonToken.STRING -> reader.nextString().toDoubleOrNull()?.toInt()?.coerceIn(-99, 99)?.toByte()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun pk(wn: Float, intensity: Float) = FtirRefPeak(wn, intensity)

    /**
     * Curated 30-compound fallback covering common solvents, polymers, organics,
     * pharmaceuticals, carbohydrates, and inorganics.
     */
    val STARTER_COMPOUNDS: List<FtirReferenceCompound> = listOf(
        FtirReferenceCompound(
            id = "LAB-001", name = "Acetophenone", category = "Aromatic Ketone", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3060f, 38f), pk(2965f, 32f), pk(1685f, 100f), pk(1599f, 54f),
                pk(1449f, 52f), pk(1360f, 56f), pk(1265f, 88f), pk(955f, 35f),
                pk(760f, 82f), pk(690f, 80f), pk(589f, 55f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-002", name = "Polystyrene (PS)", category = "Polymer", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3060f, 50f), pk(3026f, 68f), pk(2924f, 75f), pk(2850f, 45f),
                pk(1601f, 52f), pk(1493f, 70f), pk(1452f, 85f), pk(1028f, 40f),
                pk(756f, 92f), pk(698f, 100f), pk(540f, 50f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-003", name = "Polypropylene (PP)", category = "Polymer", source = STARTER_SOURCE,
            peaks = listOf(
                pk(2950f, 95f), pk(2918f, 100f), pk(2868f, 72f), pk(2838f, 70f),
                pk(1456f, 82f), pk(1376f, 88f), pk(1167f, 45f), pk(998f, 42f),
                pk(973f, 48f), pk(841f, 40f), pk(809f, 30f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-004", name = "Polyethylene (PE)", category = "Polymer", source = STARTER_SOURCE,
            peaks = listOf(
                pk(2916f, 100f), pk(2848f, 88f), pk(1472f, 68f), pk(1462f, 62f),
                pk(730f, 42f), pk(720f, 58f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-005", name = "PMMA", category = "Polymer", source = STARTER_SOURCE,
            peaks = listOf(
                pk(2995f, 42f), pk(2950f, 60f), pk(1724f, 100f), pk(1449f, 55f),
                pk(1388f, 32f), pk(1242f, 72f), pk(1192f, 70f), pk(1145f, 95f),
                pk(988f, 42f), pk(841f, 30f), pk(750f, 40f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-006", name = "PET", category = "Polymer", source = STARTER_SOURCE,
            peaks = listOf(
                pk(2969f, 25f), pk(1714f, 100f), pk(1504f, 28f), pk(1408f, 45f),
                pk(1340f, 42f), pk(1240f, 95f), pk(1096f, 86f), pk(1018f, 52f),
                pk(872f, 48f), pk(723f, 82f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-007", name = "PVC", category = "Polymer", source = STARTER_SOURCE,
            peaks = listOf(
                pk(2970f, 40f), pk(2911f, 55f), pk(1427f, 68f), pk(1331f, 42f),
                pk(1254f, 82f), pk(1097f, 36f), pk(962f, 48f), pk(692f, 72f),
                pk(615f, 100f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-008", name = "Nylon-6", category = "Polyamide", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3298f, 70f), pk(3080f, 30f), pk(2932f, 62f), pk(2860f, 48f),
                pk(1636f, 100f), pk(1539f, 90f), pk(1463f, 40f), pk(1372f, 34f),
                pk(1263f, 45f), pk(1200f, 36f), pk(688f, 52f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-009", name = "Cellulose", category = "Polysaccharide", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3335f, 78f), pk(2898f, 46f), pk(1640f, 22f), pk(1429f, 40f),
                pk(1370f, 38f), pk(1315f, 36f), pk(1161f, 60f), pk(1108f, 72f),
                pk(1056f, 94f), pk(1030f, 100f), pk(897f, 32f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-010", name = "Chitosan", category = "Polysaccharide", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3360f, 74f), pk(2877f, 42f), pk(1650f, 42f), pk(1589f, 58f),
                pk(1420f, 38f), pk(1376f, 44f), pk(1152f, 55f), pk(1066f, 88f),
                pk(1028f, 100f), pk(896f, 32f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-011", name = "PVA", category = "Polymer", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3300f, 85f), pk(2940f, 58f), pk(2910f, 54f), pk(1730f, 22f),
                pk(1422f, 60f), pk(1327f, 46f), pk(1238f, 28f), pk(1089f, 100f),
                pk(916f, 36f), pk(849f, 48f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-012", name = "PEG", category = "Polymer", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3440f, 28f), pk(2882f, 86f), pk(1466f, 52f), pk(1342f, 68f),
                pk(1280f, 52f), pk(1242f, 42f), pk(1147f, 56f), pk(1098f, 100f),
                pk(962f, 62f), pk(842f, 58f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-013", name = "Silicone / PDMS", category = "Polymer", source = STARTER_SOURCE,
            peaks = listOf(
                pk(2962f, 48f), pk(2905f, 20f), pk(1412f, 26f), pk(1258f, 88f),
                pk(1080f, 92f), pk(1012f, 100f), pk(864f, 42f), pk(790f, 96f),
                pk(698f, 32f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-014", name = "Ethanol", category = "Alcohol / Solvent", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3330f, 82f), pk(2972f, 76f), pk(2926f, 52f), pk(2882f, 46f),
                pk(1454f, 32f), pk(1380f, 36f), pk(1088f, 62f), pk(1045f, 100f),
                pk(880f, 54f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-015", name = "Isopropanol", category = "Alcohol / Solvent", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3340f, 80f), pk(2970f, 88f), pk(2932f, 48f), pk(2880f, 42f),
                pk(1466f, 34f), pk(1378f, 56f), pk(1308f, 44f), pk(1161f, 58f),
                pk(1129f, 72f), pk(952f, 100f), pk(816f, 52f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-016", name = "Acetone", category = "Ketone / Solvent", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3005f, 28f), pk(2924f, 22f), pk(1712f, 100f), pk(1420f, 50f),
                pk(1360f, 76f), pk(1220f, 88f), pk(1092f, 22f), pk(902f, 20f),
                pk(530f, 60f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-017", name = "Acetic Acid", category = "Carboxylic Acid", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3040f, 62f), pk(2630f, 35f), pk(1708f, 100f), pk(1412f, 62f),
                pk(1290f, 86f), pk(1015f, 42f), pk(936f, 54f), pk(626f, 45f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-018", name = "Ethyl Acetate", category = "Ester / Solvent", source = STARTER_SOURCE,
            peaks = listOf(
                pk(2984f, 45f), pk(2938f, 28f), pk(1738f, 100f), pk(1446f, 32f),
                pk(1373f, 66f), pk(1236f, 98f), pk(1098f, 32f), pk(1045f, 76f),
                pk(938f, 30f), pk(848f, 36f), pk(634f, 35f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-019", name = "Toluene", category = "Aromatic / Solvent", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3062f, 44f), pk(3027f, 60f), pk(2920f, 46f), pk(1605f, 52f),
                pk(1496f, 78f), pk(1460f, 42f), pk(1080f, 38f), pk(1030f, 38f),
                pk(728f, 100f), pk(694f, 86f), pk(464f, 54f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-020", name = "Benzoic Acid", category = "Carboxylic Acid", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3072f, 48f), pk(2880f, 52f), pk(2675f, 40f), pk(2550f, 36f),
                pk(1682f, 100f), pk(1601f, 48f), pk(1454f, 54f), pk(1422f, 72f),
                pk(1325f, 66f), pk(1288f, 88f), pk(933f, 60f), pk(705f, 90f),
                pk(666f, 52f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-021", name = "Salicylic Acid", category = "Carboxylic Acid", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3235f, 62f), pk(3005f, 42f), pk(2860f, 40f), pk(1656f, 95f),
                pk(1612f, 74f), pk(1483f, 62f), pk(1442f, 72f), pk(1292f, 76f),
                pk(1248f, 88f), pk(1210f, 82f), pk(1154f, 66f), pk(758f, 100f),
                pk(696f, 66f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-022", name = "Aspirin", category = "Pharmaceutical", source = STARTER_SOURCE,
            peaks = listOf(
                pk(2870f, 40f), pk(1750f, 96f), pk(1682f, 100f), pk(1605f, 62f),
                pk(1456f, 56f), pk(1418f, 50f), pk(1304f, 78f), pk(1185f, 98f),
                pk(1093f, 48f), pk(916f, 54f), pk(754f, 74f), pk(704f, 48f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-023", name = "Caffeine", category = "Alkaloid / Pharmaceutical", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3112f, 34f), pk(2954f, 32f), pk(1696f, 92f), pk(1654f, 100f),
                pk(1548f, 62f), pk(1482f, 52f), pk(1456f, 56f), pk(1358f, 58f),
                pk(1238f, 48f), pk(1024f, 42f), pk(744f, 66f), pk(610f, 42f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-024", name = "Glucose", category = "Carbohydrate", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3390f, 78f), pk(3290f, 72f), pk(2942f, 42f), pk(1460f, 36f),
                pk(1340f, 46f), pk(1204f, 44f), pk(1148f, 66f), pk(1108f, 76f),
                pk(1078f, 78f), pk(1020f, 100f), pk(994f, 88f), pk(914f, 48f),
                pk(838f, 44f), pk(774f, 48f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-025", name = "Urea", category = "Amide", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3432f, 90f), pk(3336f, 88f), pk(3258f, 54f), pk(1676f, 88f),
                pk(1622f, 100f), pk(1590f, 96f), pk(1462f, 92f), pk(1152f, 56f),
                pk(788f, 42f), pk(572f, 48f), pk(556f, 46f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-026", name = "Calcium Carbonate", category = "Inorganic / Mineral", source = STARTER_SOURCE,
            peaks = listOf(
                pk(1796f, 18f), pk(1408f, 100f), pk(872f, 76f), pk(712f, 48f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-027", name = "Silica (SiO₂)", category = "Inorganic / Mineral", source = STARTER_SOURCE,
            peaks = listOf(
                pk(1080f, 100f), pk(800f, 46f), pk(458f, 72f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-028", name = "DMSO", category = "Sulfoxide / Solvent", source = STARTER_SOURCE,
            peaks = listOf(
                pk(2996f, 34f), pk(2912f, 26f), pk(1436f, 52f), pk(1406f, 46f),
                pk(1310f, 38f), pk(1042f, 100f), pk(952f, 64f), pk(698f, 58f),
                pk(668f, 44f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-029", name = "DMF", category = "Amide / Solvent", source = STARTER_SOURCE,
            peaks = listOf(
                pk(2928f, 34f), pk(2856f, 24f), pk(1672f, 100f), pk(1504f, 42f),
                pk(1438f, 48f), pk(1406f, 54f), pk(1386f, 74f), pk(1256f, 54f),
                pk(1092f, 68f), pk(864f, 30f), pk(658f, 58f)
            )
        ),
        FtirReferenceCompound(
            id = "LAB-030", name = "Chloroform", category = "Halocarbon / Solvent", source = STARTER_SOURCE,
            peaks = listOf(
                pk(3019f, 42f), pk(1216f, 84f), pk(758f, 100f), pk(668f, 66f)
            )
        )
    )
}
