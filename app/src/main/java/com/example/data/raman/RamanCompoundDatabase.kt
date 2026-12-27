package com.example.data.raman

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
 * Reference Raman scattering band (Raman shift in cm⁻¹, normalized relative intensity 0–100).
 */
data class RamanRefPeak(
    val shift: Float,
    val intensity: Float
)

/**
 * Reference Raman spectrum entry used by the offline sharp-peak compound matcher.
 */
data class RamanReferenceCompound(
    val id: String,
    val name: String,
    val formula: String = "",
    val category: String,
    val laserNm: String = "",
    val source: String,
    val peaks: List<RamanRefPeak>,
    val d1: ByteArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RamanReferenceCompound) return false
        return id == other.id &&
            name == other.name &&
            formula == other.formula &&
            category == other.category &&
            laserNm == other.laserNm &&
            source == other.source &&
            peaks == other.peaks &&
            (d1?.contentEquals(other.d1) ?: (other.d1 == null))
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + formula.hashCode()
        result = 31 * result + category.hashCode()
        result = 31 * result + laserNm.hashCode()
        result = 31 * result + source.hashCode()
        result = 31 * result + peaks.hashCode()
        result = 31 * result + (d1?.contentHashCode() ?: 0)
        return result
    }
}

/**
 * Loaded Raman library bundle plus human-readable status metadata.
 */
data class RamanLoadedLibrary(
    val compounds: List<RamanReferenceCompound>,
    val statusLabel: String,
    val isFullAssetLoaded: Boolean,
    val license: String,
    val grid: List<Int>,
    val diagnosticMessage: String? = null
)

/**
 * Streaming offline Raman reference database loader backed by `assets/raman_library.json.gz`,
 * with a curated built-in lab standards fallback covering polymers, organics, minerals,
 * oxides, 2D materials, and pharmaceuticals.
 */
object RamanCompoundDatabase {

    private const val LOG_TAG = "LabracDB"
    const val ASSET_FILE_NAME = "raman_library.json.gz"
    private const val DEFAULT_LICENSE = "ROD (CC0) + Open Specy (CC BY 4.0)"
    private const val STARTER_SOURCE_ROD = "ROD / Starter DB"
    private const val STARTER_SOURCE_OS = "Open Specy / Starter DB"

    private val loadMutex = Mutex()

    @Volatile
    private var cachedLibrary: RamanLoadedLibrary? = null

    private val _loadState = MutableStateFlow(
        DbLoadState(
            isLoading = false,
            loadedCount = 0,
            sourceLabel = "Loading offline library...",
            diagnosticMessage = null
        )
    )
    val loadState: StateFlow<DbLoadState> = _loadState.asStateFlow()

    fun starterLibrary(diagnosticMessage: String? = null): RamanLoadedLibrary = RamanLoadedLibrary(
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
    suspend fun loadDatabase(context: Context): RamanLoadedLibrary =
        loadFromAssets(context.applicationContext)

    /**
     * Lazily loads `assets/raman_library.json.gz` on [Dispatchers.IO] using streaming [JsonReader].
     * Caches only full asset loads so transient failures can recover on retry.
     * Never swallows errors silently — logs to [LOG_TAG] and exposes [DbLoadState.diagnosticMessage].
     */
    suspend fun loadFromAssets(context: Context): RamanLoadedLibrary {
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
                        Log.e(LOG_TAG, "[Raman] $msg")
                        starterLibrary(diagnosticMessage = msg)
                    } else {
                        val parsed = parseAssetLibrary(appContext, resolvedName)
                        if (parsed.compounds.isEmpty()) {
                            val msg = "Asset load failed: $resolvedName parsed 0 valid Raman entries."
                            Log.e(LOG_TAG, "[Raman] $msg")
                            starterLibrary(diagnosticMessage = msg)
                        } else {
                            Log.i(
                                LOG_TAG,
                                "[Raman] Loaded ${parsed.compounds.size} spectra from assets/$resolvedName"
                            )
                            cachedLibrary = parsed
                            parsed
                        }
                    }
                } catch (e: FileNotFoundException) {
                    val available = listRootAssetsSafe(appContext)
                    val msg = "$ASSET_FILE_NAME not found. Assets found: $available"
                    Log.e(LOG_TAG, "[Raman] $msg", e)
                    starterLibrary(diagnosticMessage = msg)
                } catch (e: Throwable) {
                    val detail = e.message?.takeIf { it.isNotBlank() } ?: "unknown error"
                    val msg = "Asset load failed: ${e.javaClass.simpleName}: $detail"
                    Log.e(LOG_TAG, "[Raman] $msg", e)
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
            Log.e(LOG_TAG, "[Raman] Failed to list assets directory", e)
            return targetName
        }

        // 1. Exact match
        if (assetsList.contains(targetName)) return targetName

        // 2. Case-insensitive match inside root assets/
        val caseMatch = assetsList.firstOrNull { it.equals(targetName, ignoreCase = true) }
        if (caseMatch != null) {
            Log.w(LOG_TAG, "[Raman] Matched asset case-insensitively: '$caseMatch' for '$targetName'")
            return caseMatch
        }

        // 3. Fallback if an uncompressed copy exists without .gz
        val baseName = targetName.removeSuffix(".gz")
        val plainMatch = assetsList.firstOrNull { it.equals(baseName, ignoreCase = true) }
        if (plainMatch != null) {
            Log.w(LOG_TAG, "[Raman] Matched fallback asset: '$plainMatch'")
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

    private fun parseAssetLibrary(context: Context, assetName: String): RamanLoadedLibrary {
        var license = DEFAULT_LICENSE
        val grid = ArrayList<Int>(3)
        val compounds = ArrayList<RamanReferenceCompound>(11600)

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
        val statusLabel = String.format(
            Locale.US,
            "Offline DB: %,d spectra · %s",
            count,
            DEFAULT_LICENSE
        )
        return RamanLoadedLibrary(
            compounds = compounds,
            statusLabel = statusLabel,
            isFullAssetLoaded = true,
            license = license,
            grid = grid,
            diagnosticMessage = null
        )
    }

    private fun readCompoundEntry(reader: JsonReader): RamanReferenceCompound? {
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
        var formula = ""
        var category = ""
        var laserNm = ""
        var source = "Open Specy (CC BY 4.0)"
        var peaks: ArrayList<RamanRefPeak>? = null
        var d1List: ArrayList<Byte>? = null

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = readStringOrNull(reader).orEmpty()
                "name" -> name = readStringOrNull(reader).orEmpty()
                "formula" -> formula = readStringOrNull(reader).orEmpty()
                "category" -> category = readStringOrNull(reader).orEmpty()
                "laserNm" -> laserNm = readStringOrNull(reader).orEmpty()
                "source" -> source = readStringOrNull(reader)?.takeIf { it.isNotBlank() } ?: source
                "peaks" -> {
                    when (reader.peek()) {
                        JsonToken.NULL -> reader.nextNull()
                        JsonToken.BEGIN_ARRAY -> {
                            val parsedPeaks = ArrayList<RamanRefPeak>(14)
                            reader.beginArray()
                            while (reader.hasNext()) {
                                when (reader.peek()) {
                                    JsonToken.NULL -> reader.nextNull()
                                    JsonToken.BEGIN_ARRAY -> {
                                        reader.beginArray()
                                        val shift = if (reader.hasNext()) readFloatOrNull(reader) else null
                                        val intensity = if (reader.hasNext()) readFloatOrNull(reader) else null
                                        while (reader.hasNext()) {
                                            if (reader.peek() == JsonToken.NULL) {
                                                reader.nextNull()
                                            } else {
                                                reader.skipValue()
                                            }
                                        }
                                        reader.endArray()
                                        if (shift != null && intensity != null &&
                                            shift.isFinite() && intensity.isFinite() &&
                                            shift >= 0f && intensity >= 0f
                                        ) {
                                            parsedPeaks.add(RamanRefPeak(shift, intensity.coerceIn(0f, 100f)))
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
        val cleanId = id.trim().ifBlank { "RM-${cleanName.hashCode()}" }

        return RamanReferenceCompound(
            id = cleanId,
            name = cleanName,
            formula = formula.trim(),
            category = cleanCategory,
            laserNm = laserNm.trim(),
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

    private fun pk(shift: Float, intensity: Float) = RamanRefPeak(shift, intensity)

    /**
     * Built-in fallback library of classic lab Raman standards covering polymers, organics,
     * solvents, pharmaceuticals, minerals, metal oxides, carbon phases, and 2D materials.
     */
    val STARTER_COMPOUNDS: List<RamanReferenceCompound> = listOf(
        // Polymers & Elastomers
        RamanReferenceCompound(
            id = "LAB-RM-001", name = "Polystyrene (PS)", category = "Polymer", source = STARTER_SOURCE_OS,
            peaks = listOf(
                pk(621f, 22f), pk(795f, 18f), pk(1001f, 100f), pk(1032f, 32f),
                pk(1155f, 18f), pk(1450f, 20f), pk(1583f, 24f), pk(1602f, 52f),
                pk(2904f, 44f), pk(3054f, 70f)
            )
        ),
        RamanReferenceCompound(
            id = "LAB-RM-002", name = "Polypropylene (PP)", category = "Polymer", source = STARTER_SOURCE_OS,
            peaks = listOf(
                pk(398f, 36f), pk(809f, 92f), pk(841f, 80f), pk(973f, 40f),
                pk(1152f, 48f), pk(1330f, 42f), pk(1458f, 64f), pk(2840f, 72f),
                pk(2883f, 100f), pk(2952f, 76f)
            )
        ),
        RamanReferenceCompound(
            id = "LAB-RM-003", name = "Polyethylene (PE)", category = "Polymer", source = STARTER_SOURCE_OS,
            peaks = listOf(
                pk(1062f, 48f), pk(1129f, 58f), pk(1295f, 72f), pk(1418f, 36f),
                pk(1440f, 52f), pk(2848f, 88f), pk(2882f, 100f)
            )
        ),
        RamanReferenceCompound(
            id = "LAB-RM-004", name = "PMMA", category = "Polymer", source = STARTER_SOURCE_OS,
            peaks = listOf(
                pk(600f, 42f), pk(812f, 100f), pk(968f, 38f), pk(1450f, 48f),
                pk(1729f, 54f), pk(2844f, 36f), pk(2950f, 94f), pk(3000f, 46f)
            )
        ),
        RamanReferenceCompound(
            id = "LAB-RM-005", name = "PET", category = "Polymer", source = STARTER_SOURCE_OS,
            peaks = listOf(
                pk(632f, 22f), pk(858f, 38f), pk(1096f, 36f), pk(1290f, 52f),
                pk(1614f, 100f), pk(1726f, 82f), pk(2968f, 30f), pk(3082f, 42f)
            )
        ),
        RamanReferenceCompound(
            id = "LAB-RM-006", name = "PVC", category = "Polymer", source = STARTER_SOURCE_OS,
            peaks = listOf(
                pk(360f, 28f), pk(637f, 100f), pk(694f, 86f), pk(1428f, 42f),
                pk(2913f, 88f), pk(2970f, 38f)
            )
        ),
        RamanReferenceCompound(
            id = "LAB-RM-007", name = "Nylon-6", category = "Polyamide", source = STARTER_SOURCE_OS,
            peaks = listOf(
                pk(930f, 32f), pk(1062f, 40f), pk(1128f, 44f), pk(1280f, 46f),
                pk(1440f, 66f), pk(1635f, 52f), pk(2868f, 82f), pk(2900f, 100f),
                pk(2924f, 88f), pk(3300f, 34f)
            )
        ),
        RamanReferenceCompound(
            id = "LAB-RM-008", name = "PTFE (Teflon)", category = "Fluoropolymer", source = STARTER_SOURCE_OS,
            peaks = listOf(
                pk(291f, 58f), pk(385f, 50f), pk(733f, 100f), pk(1216f, 26f),
                pk(1300f, 30f), pk(1381f, 52f)
            )
        ),
        RamanReferenceCompound(
            id = "LAB-RM-009", name = "PDMS / Silicone", category = "Polymer", source = STARTER_SOURCE_OS,
            peaks = listOf(
                pk(490f, 100f), pk(616f, 20f), pk(708f, 88f), pk(788f, 24f),
                pk(1262f, 28f), pk(1412f, 34f), pk(2906f, 96f), pk(2966f, 72f)
            )
        ),

        // Semiconductors, Carbon & 2D Materials
        RamanReferenceCompound(
            id = "LAB-RM-010", name = "Silicon", formula = "Si", category = "Semiconductor / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(302f, 14f), pk(520.7f, 100f), pk(960f, 18f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-011", name = "Diamond", formula = "C", category = "Carbon / Mineral",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(1332f, 100f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-012", name = "Graphite", formula = "C", category = "Carbon / Mineral",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(1580f, 100f), pk(2445f, 16f), pk(2700f, 58f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-013", name = "Graphene Oxide (GO)", formula = "C/O", category = "Carbon / 2D Material",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(1350f, 94f), pk(1595f, 100f), pk(2690f, 22f), pk(2930f, 26f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-014", name = "Reduced GO / Carbon Nanotubes", formula = "C", category = "Carbon / 2D Material",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(1345f, 78f), pk(1582f, 100f), pk(2690f, 54f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-015", name = "Molybdenum Disulfide", formula = "MoS₂", category = "2D Material / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(383f, 82f), pk(408f, 100f), pk(452f, 18f))
        ),

        // Metal Oxides & Minerals
        RamanReferenceCompound(
            id = "LAB-RM-016", name = "Anatase", formula = "TiO₂", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(144f, 100f), pk(197f, 12f), pk(399f, 22f), pk(516f, 24f), pk(639f, 32f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-017", name = "Rutile", formula = "TiO₂", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(143f, 22f), pk(235f, 30f), pk(447f, 88f), pk(612f, 100f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-018", name = "Zincite / Wurtzite", formula = "ZnO", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(99f, 72f), pk(332f, 34f), pk(438f, 100f), pk(583f, 28f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-019", name = "Hematite", formula = "α-Fe₂O₃", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(225f, 86f), pk(293f, 100f), pk(412f, 68f), pk(498f, 28f), pk(613f, 44f), pk(1320f, 58f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-020", name = "Magnetite", formula = "Fe₃O₄", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(306f, 36f), pk(538f, 48f), pk(668f, 100f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-021", name = "α-Quartz", formula = "SiO₂", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(128f, 32f), pk(206f, 38f), pk(355f, 16f), pk(464f, 100f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-022", name = "Calcite", formula = "CaCO₃", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(155f, 30f), pk(281f, 44f), pk(712f, 26f), pk(1086f, 100f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-023", name = "Aragonite", formula = "CaCO₃", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(153f, 38f), pk(206f, 34f), pk(703f, 28f), pk(1085f, 100f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-024", name = "Gypsum", formula = "CaSO₄·2H₂O", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(415f, 28f), pk(493f, 24f), pk(619f, 22f), pk(671f, 20f), pk(1008f, 100f), pk(1136f, 28f), pk(3405f, 26f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-025", name = "Hydroxyapatite", formula = "Ca₁₀(PO₄)₆(OH)₂", category = "Mineral / Inorganic",
            laserNm = "785", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(431f, 24f), pk(590f, 28f), pk(962f, 100f), pk(1046f, 24f), pk(1076f, 20f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-026", name = "Sulfur", formula = "S₈", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(153f, 88f), pk(219f, 100f), pk(472f, 94f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-027", name = "Tenorite", formula = "CuO", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(297f, 100f), pk(346f, 38f), pk(631f, 52f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-028", name = "Ceria", formula = "CeO₂", category = "Mineral / Inorganic",
            laserNm = "532", source = STARTER_SOURCE_ROD,
            peaks = listOf(pk(464f, 100f))
        ),

        // Organic Solvents & Pharmaceuticals
        RamanReferenceCompound(
            id = "LAB-RM-029", name = "Ethanol", category = "Alcohol / Solvent", source = STARTER_SOURCE_OS,
            peaks = listOf(pk(883f, 100f), pk(1051f, 44f), pk(1096f, 34f), pk(1276f, 26f), pk(1454f, 42f), pk(2880f, 76f), pk(2928f, 92f), pk(2972f, 58f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-030", name = "Acetone", category = "Ketone / Solvent", source = STARTER_SOURCE_OS,
            peaks = listOf(pk(530f, 28f), pk(787f, 100f), pk(1066f, 24f), pk(1222f, 28f), pk(1430f, 36f), pk(1710f, 64f), pk(2922f, 96f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-031", name = "Cyclohexane", category = "Solvent / Alkane", source = STARTER_SOURCE_OS,
            peaks = listOf(pk(801f, 100f), pk(1028f, 52f), pk(1266f, 48f), pk(1444f, 54f), pk(2852f, 92f), pk(2923f, 68f), pk(2938f, 88f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-032", name = "Toluene", category = "Aromatic / Solvent", source = STARTER_SOURCE_OS,
            peaks = listOf(pk(521f, 46f), pk(786f, 78f), pk(1003f, 100f), pk(1030f, 48f), pk(1211f, 42f), pk(1605f, 36f), pk(2920f, 34f), pk(3056f, 66f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-033", name = "Benzene", category = "Aromatic / Solvent", source = STARTER_SOURCE_OS,
            peaks = listOf(pk(606f, 24f), pk(992f, 100f), pk(1178f, 28f), pk(1585f, 22f), pk(3062f, 72f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-034", name = "Acetonitrile", category = "Nitrile / Solvent", source = STARTER_SOURCE_OS,
            peaks = listOf(pk(380f, 34f), pk(918f, 68f), pk(1376f, 24f), pk(2253f, 100f), pk(2942f, 94f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-035", name = "Caffeine", category = "Alkaloid / Pharmaceutical", source = STARTER_SOURCE_OS,
            peaks = listOf(pk(556f, 100f), pk(644f, 46f), pk(742f, 48f), pk(1242f, 38f), pk(1328f, 82f), pk(1360f, 44f), pk(1600f, 52f), pk(1698f, 62f), pk(2954f, 40f))
        ),
        RamanReferenceCompound(
            id = "LAB-RM-036", name = "Paracetamol", category = "Pharmaceutical", source = STARTER_SOURCE_OS,
            peaks = listOf(pk(797f, 48f), pk(858f, 88f), pk(1168f, 52f), pk(1236f, 68f), pk(1324f, 92f), pk(1372f, 56f), pk(1614f, 100f), pk(1648f, 62f))
        )
    )
}
