package com.example.ui.prelab.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import java.util.UUID

/**
 * Room entity storing a freeform Pre-Lab Designer sheet.
 *
 * [linkedTaskId] optionally references [com.example.data.db.LabTask.id] (UUID string)
 * without a hard foreign-key cascade so deleting a quick task never destroys a designed sheet.
 */
@Entity(
    tableName = "prelab_sheets",
    indices = [
        Index(value = ["updatedAt"]),
        Index(value = ["linkedTaskId"])
    ]
)
data class PreLabSheetEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val linkedTaskId: String? = null,
    val canvasJson: String = "[]"
)

enum class ArrowStyle {
    STRAIGHT,
    CURVED
}

enum class PreLabImageSource {
    MOLSKETCH,
    LABSETUP,
    GALLERY
}

enum class SafetyBadgeType(
    val displayLabel: String,
    val colorHex: Long,
    val textColorHex: Long
) {
    FUME_HOOD("Fume Hood", 0xFF0284C7L, 0xFFFFFFFFL),
    FLAMMABLE("Flammable", 0xFFDC2626L, 0xFFFFFFFFL),
    TOXIC("Toxic", 0xFF7C3AEDL, 0xFFFFFFFFL),
    CORROSIVE("Corrosive", 0xFFEA580CL, 0xFFFFFFFFL),
    HIGH_TEMP("High Temp", 0xFFD97706L, 0xFFFFFFFFL)
}

data class ReagentRow(
    val name: String = "",
    val mw: String = "",
    val amount: String = "",
    val equiv: String = ""
)

/**
 * Polymorphic sealed hierarchy for every item on the freeform Pre-Lab canvas.
 * Coordinates and dimensions live in a logical A4 portrait canvas space (default 1000 x 1414 units).
 */
sealed class PreLabElement {
    abstract val id: String
    abstract val x: Float
    abstract val y: Float
    abstract val width: Float
    abstract val height: Float
    abstract val rotation: Float
    abstract val zIndex: Int

    abstract fun copyTransform(
        x: Float = this.x,
        y: Float = this.y,
        width: Float = this.width,
        height: Float = this.height,
        rotation: Float = this.rotation,
        zIndex: Int = this.zIndex
    ): PreLabElement

    data class TextBoxElement(
        override val id: String = UUID.randomUUID().toString(),
        override val x: Float,
        override val y: Float,
        override val width: Float = 260f,
        override val height: Float = 72f,
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val text: String,
        val isBold: Boolean = false,
        val backgroundColor: Long = 0xFFFFFFFFL,
        val borderColor: Long = 0xFFCBD5E1L
    ) : PreLabElement() {
        override fun copyTransform(
            x: Float,
            y: Float,
            width: Float,
            height: Float,
            rotation: Float,
            zIndex: Int
        ): PreLabElement = copy(x = x, y = y, width = width, height = height, rotation = rotation, zIndex = zIndex)
    }

    data class StepCardElement(
        override val id: String = UUID.randomUUID().toString(),
        override val x: Float,
        override val y: Float,
        override val width: Float = 320f,
        override val height: Float = 136f,
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val stepNumber: Int,
        val title: String,
        val details: String = "",
        val durationHint: String? = null,
        val isChecked: Boolean = false
    ) : PreLabElement() {
        override fun copyTransform(
            x: Float,
            y: Float,
            width: Float,
            height: Float,
            rotation: Float,
            zIndex: Int
        ): PreLabElement = copy(x = x, y = y, width = width, height = height, rotation = rotation, zIndex = zIndex)
    }

    data class ArrowConnectorElement(
        override val id: String = UUID.randomUUID().toString(),
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
        override val x: Float = minOf(startX, endX),
        override val y: Float = minOf(startY, endY),
        override val width: Float = kotlin.math.abs(endX - startX).coerceAtLeast(24f),
        override val height: Float = kotlin.math.abs(endY - startY).coerceAtLeast(24f),
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val label: String = "",
        val arrowStyle: ArrowStyle = ArrowStyle.STRAIGHT
    ) : PreLabElement() {
        override fun copyTransform(
            x: Float,
            y: Float,
            width: Float,
            height: Float,
            rotation: Float,
            zIndex: Int
        ): PreLabElement {
            val dx = x - this.x
            val dy = y - this.y
            return copy(
                x = x,
                y = y,
                width = width,
                height = height,
                rotation = rotation,
                zIndex = zIndex,
                startX = startX + dx,
                startY = startY + dy,
                endX = endX + dx,
                endY = endY + dy
            )
        }
    }

    data class ImageElement(
        override val id: String = UUID.randomUUID().toString(),
        override val x: Float,
        override val y: Float,
        override val width: Float = 280f,
        override val height: Float = 200f,
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val localFilePath: String,
        val sourceType: PreLabImageSource,
        val caption: String? = null
    ) : PreLabElement() {
        override fun copyTransform(
            x: Float,
            y: Float,
            width: Float,
            height: Float,
            rotation: Float,
            zIndex: Int
        ): PreLabElement = copy(x = x, y = y, width = width, height = height, rotation = rotation, zIndex = zIndex)
    }

    data class ReagentTableElement(
        override val id: String = UUID.randomUUID().toString(),
        override val x: Float,
        override val y: Float,
        override val width: Float = 560f,
        override val height: Float = 220f,
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val rows: List<ReagentRow> = emptyList()
    ) : PreLabElement() {
        override fun copyTransform(
            x: Float,
            y: Float,
            width: Float,
            height: Float,
            rotation: Float,
            zIndex: Int
        ): PreLabElement = copy(x = x, y = y, width = width, height = height, rotation = rotation, zIndex = zIndex)
    }

    data class SafetyBadgeElement(
        override val id: String = UUID.randomUUID().toString(),
        override val x: Float,
        override val y: Float,
        override val width: Float = 152f,
        override val height: Float = 48f,
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val badgeType: SafetyBadgeType
    ) : PreLabElement() {
        override fun copyTransform(
            x: Float,
            y: Float,
            width: Float,
            height: Float,
            rotation: Float,
            zIndex: Int
        ): PreLabElement = copy(x = x, y = y, width = width, height = height, rotation = rotation, zIndex = zIndex)
    }
}

/**
 * Deterministic polymorphic JSON codec backed by Gson (no Kotlin serialization plugin required).
 * Writes an explicit `"type"` discriminator on every element object so schema evolution stays safe.
 */
object PreLabElementJsonCodec {
    private const val KEY_TYPE = "type"
    private const val TYPE_TEXT_BOX = "TEXT_BOX"
    private const val TYPE_STEP_CARD = "STEP_CARD"
    private const val TYPE_ARROW_CONNECTOR = "ARROW_CONNECTOR"
    private const val TYPE_IMAGE = "IMAGE"
    private const val TYPE_REAGENT_TABLE = "REAGENT_TABLE"
    private const val TYPE_SAFETY_BADGE = "SAFETY_BADGE"

    private val gson = Gson()
    private val reagentListType = object : TypeToken<List<ReagentRow>>() {}.type

    fun encode(elements: List<PreLabElement>): String {
        val array = JsonArray()
        for (element in elements) {
            val obj = when (element) {
                is PreLabElement.TextBoxElement -> gson.toJsonTree(element).asJsonObject.apply {
                    addProperty(KEY_TYPE, TYPE_TEXT_BOX)
                }
                is PreLabElement.StepCardElement -> gson.toJsonTree(element).asJsonObject.apply {
                    addProperty(KEY_TYPE, TYPE_STEP_CARD)
                }
                is PreLabElement.ArrowConnectorElement -> gson.toJsonTree(element).asJsonObject.apply {
                    addProperty(KEY_TYPE, TYPE_ARROW_CONNECTOR)
                }
                is PreLabElement.ImageElement -> gson.toJsonTree(element).asJsonObject.apply {
                    addProperty(KEY_TYPE, TYPE_IMAGE)
                }
                is PreLabElement.ReagentTableElement -> gson.toJsonTree(element).asJsonObject.apply {
                    addProperty(KEY_TYPE, TYPE_REAGENT_TABLE)
                }
                is PreLabElement.SafetyBadgeElement -> gson.toJsonTree(element).asJsonObject.apply {
                    addProperty(KEY_TYPE, TYPE_SAFETY_BADGE)
                }
            }
            array.add(obj)
        }
        return gson.toJson(array)
    }

    fun decode(json: String): List<PreLabElement> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val root: JsonElement = JsonParser.parseString(json)
            if (!root.isJsonArray) return emptyList()
            val result = mutableListOf<PreLabElement>()
            for (item in root.asJsonArray) {
                if (!item.isJsonObject) continue
                val obj = item.asJsonObject
                val decoded = decodeObject(obj)
                if (decoded != null) result.add(decoded)
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun decodeObject(obj: JsonObject): PreLabElement? {
        val type = obj.get(KEY_TYPE)?.takeIf { !it.isJsonNull }?.asString ?: return null
        return runCatching {
            when (type) {
                TYPE_TEXT_BOX -> PreLabElement.TextBoxElement(
                    id = obj.stringOr("id", UUID.randomUUID().toString()),
                    x = obj.floatOr("x", 0f),
                    y = obj.floatOr("y", 0f),
                    width = obj.floatOr("width", 260f),
                    height = obj.floatOr("height", 72f),
                    rotation = obj.floatOr("rotation", 0f),
                    zIndex = obj.intOr("zIndex", 0),
                    text = obj.stringOr("text", ""),
                    isBold = obj.booleanOr("isBold", false),
                    backgroundColor = obj.longOr("backgroundColor", 0xFFFFFFFFL),
                    borderColor = obj.longOr("borderColor", 0xFFCBD5E1L)
                )
                TYPE_STEP_CARD -> PreLabElement.StepCardElement(
                    id = obj.stringOr("id", UUID.randomUUID().toString()),
                    x = obj.floatOr("x", 0f),
                    y = obj.floatOr("y", 0f),
                    width = obj.floatOr("width", 320f),
                    height = obj.floatOr("height", 136f),
                    rotation = obj.floatOr("rotation", 0f),
                    zIndex = obj.intOr("zIndex", 0),
                    stepNumber = obj.intOr("stepNumber", 1),
                    title = obj.stringOr("title", ""),
                    details = obj.stringOr("details", ""),
                    durationHint = obj.nullableString("durationHint"),
                    isChecked = obj.booleanOr("isChecked", false)
                )
                TYPE_ARROW_CONNECTOR -> {
                    val sx = obj.floatOr("startX", 0f)
                    val sy = obj.floatOr("startY", 0f)
                    val ex = obj.floatOr("endX", 120f)
                    val ey = obj.floatOr("endY", 0f)
                    val styleName = obj.stringOr("arrowStyle", ArrowStyle.STRAIGHT.name)
                    PreLabElement.ArrowConnectorElement(
                        id = obj.stringOr("id", UUID.randomUUID().toString()),
                        x = obj.floatOr("x", minOf(sx, ex)),
                        y = obj.floatOr("y", minOf(sy, ey)),
                        width = obj.floatOr("width", kotlin.math.abs(ex - sx).coerceAtLeast(24f)),
                        height = obj.floatOr("height", kotlin.math.abs(ey - sy).coerceAtLeast(24f)),
                        rotation = obj.floatOr("rotation", 0f),
                        zIndex = obj.intOr("zIndex", 0),
                        startX = sx,
                        startY = sy,
                        endX = ex,
                        endY = ey,
                        label = obj.stringOr("label", ""),
                        arrowStyle = runCatching { ArrowStyle.valueOf(styleName) }
                            .getOrDefault(ArrowStyle.STRAIGHT)
                    )
                }
                TYPE_IMAGE -> {
                    val sourceName = obj.stringOr("sourceType", PreLabImageSource.GALLERY.name)
                    PreLabElement.ImageElement(
                        id = obj.stringOr("id", UUID.randomUUID().toString()),
                        x = obj.floatOr("x", 0f),
                        y = obj.floatOr("y", 0f),
                        width = obj.floatOr("width", 280f),
                        height = obj.floatOr("height", 200f),
                        rotation = obj.floatOr("rotation", 0f),
                        zIndex = obj.intOr("zIndex", 0),
                        localFilePath = obj.stringOr("localFilePath", ""),
                        sourceType = runCatching { PreLabImageSource.valueOf(sourceName) }
                            .getOrDefault(PreLabImageSource.GALLERY),
                        caption = obj.nullableString("caption")
                    )
                }
                TYPE_REAGENT_TABLE -> {
                    val rowsEl = obj.get("rows")
                    val rows: List<ReagentRow> = if (rowsEl != null && rowsEl.isJsonArray) {
                        gson.fromJson<List<ReagentRow>>(rowsEl, reagentListType) ?: emptyList()
                    } else {
                        emptyList()
                    }
                    PreLabElement.ReagentTableElement(
                        id = obj.stringOr("id", UUID.randomUUID().toString()),
                        x = obj.floatOr("x", 0f),
                        y = obj.floatOr("y", 0f),
                        width = obj.floatOr("width", 560f),
                        height = obj.floatOr("height", 220f),
                        rotation = obj.floatOr("rotation", 0f),
                        zIndex = obj.intOr("zIndex", 0),
                        rows = rows
                    )
                }
                TYPE_SAFETY_BADGE -> {
                    val badgeName = obj.stringOr("badgeType", SafetyBadgeType.FUME_HOOD.name)
                    PreLabElement.SafetyBadgeElement(
                        id = obj.stringOr("id", UUID.randomUUID().toString()),
                        x = obj.floatOr("x", 0f),
                        y = obj.floatOr("y", 0f),
                        width = obj.floatOr("width", 152f),
                        height = obj.floatOr("height", 48f),
                        rotation = obj.floatOr("rotation", 0f),
                        zIndex = obj.intOr("zIndex", 0),
                        badgeType = runCatching { SafetyBadgeType.valueOf(badgeName) }
                            .getOrDefault(SafetyBadgeType.FUME_HOOD)
                    )
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun JsonObject.stringOr(key: String, default: String): String =
        get(key)?.takeIf { !it.isJsonNull }?.asString ?: default

    private fun JsonObject.nullableString(key: String): String? =
        get(key)?.takeIf { !it.isJsonNull }?.asString

    private fun JsonObject.floatOr(key: String, default: Float): Float =
        get(key)?.takeIf { !it.isJsonNull }?.asFloat ?: default

    private fun JsonObject.intOr(key: String, default: Int): Int =
        get(key)?.takeIf { !it.isJsonNull }?.asInt ?: default

    private fun JsonObject.longOr(key: String, default: Long): Long =
        get(key)?.takeIf { !it.isJsonNull }?.asLong ?: default

    private fun JsonObject.booleanOr(key: String, default: Boolean): Boolean =
        get(key)?.takeIf { !it.isJsonNull }?.asBoolean ?: default
}

/**
 * Pure Kotlin canvas helpers shared by ViewModel, exporter, and unit tests.
 */
object PreLabCanvasDefaults {
    const val CANVAS_WIDTH = 1000f
    const val CANVAS_HEIGHT = 1414f // A4 portrait ratio (1 : 1.414)
    const val GRID_SIZE = 40f

    fun nextStepNumber(elements: List<PreLabElement>): Int {
        val maxStep = elements
            .filterIsInstance<PreLabElement.StepCardElement>()
            .maxOfOrNull { it.stepNumber } ?: 0
        return maxStep + 1
    }

    fun nextZIndex(elements: List<PreLabElement>): Int {
        return (elements.maxOfOrNull { it.zIndex } ?: -1) + 1
    }

    /**
     * Generates a non-overlapping, lab-ready "Standard Synthesis" blueprint
     * containing a header box, safety badges, reagent stoichiometry table,
     * step cards, and directional connectors.
     */
    fun buildStandardSynthesisTemplate(title: String = "Standard Synthesis"): List<PreLabElement> {
        val safeTitle = title.ifBlank { "Standard Synthesis" }
        return listOf(
            PreLabElement.TextBoxElement(
                id = "tpl_header",
                x = 48f,
                y = 44f,
                width = 904f,
                height = 76f,
                zIndex = 0,
                text = safeTitle,
                isBold = true,
                backgroundColor = 0xFF0F172AL,
                borderColor = 0xFF0F172AL
            ),
            PreLabElement.SafetyBadgeElement(
                id = "tpl_badge_hood",
                x = 48f,
                y = 144f,
                width = 160f,
                height = 48f,
                zIndex = 1,
                badgeType = SafetyBadgeType.FUME_HOOD
            ),
            PreLabElement.SafetyBadgeElement(
                id = "tpl_badge_flam",
                x = 224f,
                y = 144f,
                width = 160f,
                height = 48f,
                zIndex = 2,
                badgeType = SafetyBadgeType.FLAMMABLE
            ),
            PreLabElement.SafetyBadgeElement(
                id = "tpl_badge_temp",
                x = 400f,
                y = 144f,
                width = 160f,
                height = 48f,
                zIndex = 3,
                badgeType = SafetyBadgeType.HIGH_TEMP
            ),
            PreLabElement.ReagentTableElement(
                id = "tpl_reagents",
                x = 48f,
                y = 220f,
                width = 904f,
                height = 240f,
                zIndex = 4,
                rows = listOf(
                    ReagentRow(name = "Substrate A (limiting)", mw = "—", amount = "1.0 mmol", equiv = "1.0"),
                    ReagentRow(name = "Reagent B", mw = "—", amount = "1.2 mmol", equiv = "1.2"),
                    ReagentRow(name = "Catalyst / Base", mw = "—", amount = "0.1 mmol", equiv = "0.1"),
                    ReagentRow(name = "Anhydrous Solvent", mw = "—", amount = "10 mL", equiv = "—")
                )
            ),
            PreLabElement.TextBoxElement(
                id = "tpl_note_scheme",
                x = 48f,
                y = 488f,
                width = 904f,
                height = 84f,
                zIndex = 5,
                text = "Reaction Scheme / Apparatus Area — Import from MolSketch or LabSetup",
                isBold = false,
                backgroundColor = 0xFFF8FAFCL,
                borderColor = 0xFF94A3B8L
            ),
            PreLabElement.StepCardElement(
                id = "tpl_step_1",
                x = 48f,
                y = 616f,
                width = 396f,
                height = 168f,
                zIndex = 6,
                stepNumber = 1,
                title = "Charge & Degas",
                details = "Add substrate, reagent, and solvent to dry flask under N₂. Stir to dissolve.",
                durationHint = "15 min",
                isChecked = false
            ),
            PreLabElement.ArrowConnectorElement(
                id = "tpl_arrow_1_2",
                startX = 444f,
                startY = 700f,
                endX = 556f,
                endY = 700f,
                zIndex = 7,
                label = "Reflux",
                arrowStyle = ArrowStyle.STRAIGHT
            ),
            PreLabElement.StepCardElement(
                id = "tpl_step_2",
                x = 556f,
                y = 616f,
                width = 396f,
                height = 168f,
                zIndex = 8,
                stepNumber = 2,
                title = "Reaction & TLC Check",
                details = "Heat to target temperature. Monitor conversion by TLC every 30 min.",
                durationHint = "2 h",
                isChecked = false
            ),
            PreLabElement.ArrowConnectorElement(
                id = "tpl_arrow_2_3",
                startX = 754f,
                startY = 784f,
                endX = 246f,
                endY = 876f,
                zIndex = 9,
                label = "Cool & Quench",
                arrowStyle = ArrowStyle.CURVED
            ),
            PreLabElement.StepCardElement(
                id = "tpl_step_3",
                x = 48f,
                y = 876f,
                width = 396f,
                height = 168f,
                zIndex = 10,
                stepNumber = 3,
                title = "Workup & Extraction",
                details = "Cool to RT, quench, extract organic layer (3×), dry over Na₂SO₄, and filter.",
                durationHint = "30 min",
                isChecked = false
            ),
            PreLabElement.ArrowConnectorElement(
                id = "tpl_arrow_3_4",
                startX = 444f,
                startY = 960f,
                endX = 556f,
                endY = 960f,
                zIndex = 11,
                label = "Concentrate",
                arrowStyle = ArrowStyle.STRAIGHT
            ),
            PreLabElement.StepCardElement(
                id = "tpl_step_4",
                x = 556f,
                y = 876f,
                width = 396f,
                height = 168f,
                zIndex = 12,
                stepNumber = 4,
                title = "Purify & Characterize",
                details = "Column chromatography or recrystallization. Record yield, MP, TLC Rf, and NMR/IR.",
                durationHint = "45 min",
                isChecked = false
            ),
            PreLabElement.TextBoxElement(
                id = "tpl_observations",
                x = 48f,
                y = 1084f,
                width = 904f,
                height = 180f,
                zIndex = 13,
                text = "Bench Observations / Yield Notes:",
                isBold = true,
                backgroundColor = 0xFFFFFBEBL,
                borderColor = 0xFFF59E0BL
            )
        )
    }
}
