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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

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
    val defaultPrecaution: String,
    val colorHex: Long,
    val textColorHex: Long
) {
    FUME_HOOD(
        displayLabel = "Fume Hood",
        defaultPrecaution = "Perform reaction inside certified fume hood",
        colorHex = 0xFF0284C7L,
        textColorHex = 0xFFFFFFFFL
    ),
    FLAMMABLE(
        displayLabel = "Flammable",
        defaultPrecaution = "Keep away from heat, sparks & open flame",
        colorHex = 0xFFDC2626L,
        textColorHex = 0xFFFFFFFFL
    ),
    TOXIC(
        displayLabel = "Toxic",
        defaultPrecaution = "Avoid inhalation & skin contact; dispose in hazardous waste",
        colorHex = 0xFF7C3AEDL,
        textColorHex = 0xFFFFFFFFL
    ),
    CORROSIVE(
        displayLabel = "Corrosive",
        defaultPrecaution = "Wear acid-resistant gloves & splash goggles",
        colorHex = 0xFFEA580CL,
        textColorHex = 0xFFFFFFFFL
    ),
    HIGH_TEMP(
        displayLabel = "High Temp",
        defaultPrecaution = "Use heat-resistant gloves & tongs; allow to cool",
        colorHex = 0xFFD97706L,
        textColorHex = 0xFFFFFFFFL
    ),
    OXIDIZER(
        displayLabel = "Oxidizer",
        defaultPrecaution = "Store separately from flammables & reducing agents",
        colorHex = 0xFFB45309L,
        textColorHex = 0xFFFFFFFFL
    ),
    BIOHAZARD(
        displayLabel = "Biohazard",
        defaultPrecaution = "Use biosafety cabinet & decontaminate waste before disposal",
        colorHex = 0xFF9F1239L,
        textColorHex = 0xFFFFFFFFL
    ),
    EYE_PROTECTION(
        displayLabel = "Eye Protection",
        defaultPrecaution = "Safety goggles required at all times in this zone",
        colorHex = 0xFF0F766EL,
        textColorHex = 0xFFFFFFFFL
    )
}

data class ReagentRow(
    val name: String = "",
    val mw: String = "",
    val amount: String = "",
    val equiv: String = ""
)

/**
 * Color preset for Pre-Lab cards (Transparent, White, plus 6 soft lab-friendly tints).
 */
data class PreLabCardColorPreset(
    val id: String,
    val label: String,
    val bgColorHex: Long,
    val borderColorHex: Long,
    val isTransparent: Boolean = false
)

object PreLabCardStylePresets {
    val TRANSPARENT = PreLabCardColorPreset(
        id = "transparent",
        label = "None",
        bgColorHex = 0x00000000L,
        borderColorHex = 0xFFCBD5E1L,
        isTransparent = true
    )
    val WHITE = PreLabCardColorPreset(
        id = "white",
        label = "White",
        bgColorHex = 0xFFFFFFFFL,
        borderColorHex = 0xFFCBD5E1L
    )
    val SOFT_BLUE = PreLabCardColorPreset(
        id = "blue",
        label = "Blue",
        bgColorHex = 0xFFEBF4FFL,
        borderColorHex = 0xFF93C5FDL
    )
    val SOFT_MINT = PreLabCardColorPreset(
        id = "mint",
        label = "Mint",
        bgColorHex = 0xFFECFDF5L,
        borderColorHex = 0xFF6EE7B7L
    )
    val SOFT_AMBER = PreLabCardColorPreset(
        id = "amber",
        label = "Amber",
        bgColorHex = 0xFFFFFBEBL,
        borderColorHex = 0xFFFCD34DL
    )
    val SOFT_ROSE = PreLabCardColorPreset(
        id = "rose",
        label = "Rose",
        bgColorHex = 0xFFFFF1F2L,
        borderColorHex = 0xFFFDA4AFL
    )
    val SOFT_LAVENDER = PreLabCardColorPreset(
        id = "lavender",
        label = "Lavender",
        bgColorHex = 0xFFF5F3FFL,
        borderColorHex = 0xFFC4B5FDL
    )
    val SOFT_SLATE = PreLabCardColorPreset(
        id = "slate",
        label = "Slate",
        bgColorHex = 0xFFF1F5F9L,
        borderColorHex = 0xFFCBD5E1L
    )

    val all: List<PreLabCardColorPreset> = listOf(
        TRANSPARENT,
        WHITE,
        SOFT_BLUE,
        SOFT_MINT,
        SOFT_AMBER,
        SOFT_ROSE,
        SOFT_LAVENDER,
        SOFT_SLATE
    )
}

data class PreLabTableHeaderPreset(
    val id: String,
    val label: String,
    val colorHex: Long,
    val isTransparent: Boolean = false
)

object PreLabTableHeaderPresets {
    val DARK_SLATE = PreLabTableHeaderPreset("dark_slate", "Slate", 0xFF0F172AL)
    val LAB_PURPLE = PreLabTableHeaderPreset("lab_purple", "Purple", 0xFF6D28D9L)
    val NAVY_BLUE = PreLabTableHeaderPreset("navy_blue", "Navy", 0xFF1E3A8AL)
    val FOREST_TEAL = PreLabTableHeaderPreset("forest_teal", "Teal", 0xFF0F766EL)
    val MINIMAL = PreLabTableHeaderPreset("minimal", "Minimal", 0x00000000L, isTransparent = true)

    val all: List<PreLabTableHeaderPreset> = listOf(
        DARK_SLATE,
        LAB_PURPLE,
        NAVY_BLUE,
        FOREST_TEAL,
        MINIMAL
    )
}

data class PreLabTableTemplate(
    val id: String,
    val label: String,
    val columns: List<String>,
    val rows: List<List<String>>
)

object PreLabTableTemplates {
    val REAGENTS = PreLabTableTemplate(
        id = "reagents",
        label = "Reagents",
        columns = listOf("Reagent", "MW", "Amount", "Eq."),
        rows = listOf(
            listOf("Substrate", "—", "1.0 mmol", "1.0"),
            listOf("Reagent", "—", "1.2 mmol", "1.2"),
            listOf("Solvent", "—", "10 mL", "—")
        )
    )
    val CONDITIONS = PreLabTableTemplate(
        id = "conditions",
        label = "Conditions",
        columns = listOf("Parameter", "Target", "Actual", "Notes"),
        rows = listOf(
            listOf("Temperature", "80 °C", "—", "Oil bath"),
            listOf("Atmosphere", "N₂", "—", "Dry flask"),
            listOf("Time", "2 h", "—", "Monitor TLC")
        )
    )
    val YIELD_ANALYSIS = PreLabTableTemplate(
        id = "yield_analysis",
        label = "Yield & Analysis",
        columns = listOf("Metric", "Expected", "Observed", "Status"),
        rows = listOf(
            listOf("Mass / Yield", "— g", "—", "Pending"),
            listOf("TLC Rf", "—", "—", "—"),
            listOf("MP / NMR", "—", "—", "—")
        )
    )

    val all: List<PreLabTableTemplate> = listOf(REAGENTS, CONDITIONS, YIELD_ANALYSIS)
}

/**
 * World-space bounding rectangle used for auto-expanding canvas bounds, Fit All, and Smart Export.
 */
data class PreLabRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * Polymorphic sealed hierarchy for every item on the virtually infinite Pre-Lab canvas.
 * Coordinates and dimensions live in unbounded world units (1 unit ≈ 1 dp at 100% base scale).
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
        override val width: Float = 280f,
        override val height: Float = 72f,
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val text: String,
        val isBold: Boolean = false,
        val fontSizeSp: Float = 14f,
        val backgroundColor: Long = 0xFFFFFFFFL,
        val borderColor: Long = 0xFFCBD5E1L,
        val isTransparent: Boolean = false,
        val showBorder: Boolean = true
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
        override val width: Float = 360f,
        override val height: Float = 152f,
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val stepNumber: Int,
        val title: String,
        val details: String = "",
        val durationHint: String? = null,
        val isChecked: Boolean = false,
        val backgroundColor: Long = 0xFFFFFFFFL,
        val borderColor: Long = 0xFFCBD5E1L,
        val isTransparent: Boolean = false,
        val showBorder: Boolean = true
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
        override val x: Float = min(startX, endX),
        override val y: Float = min(startY, endY),
        override val width: Float = abs(endX - startX).coerceAtLeast(24f),
        override val height: Float = abs(endY - startY).coerceAtLeast(24f),
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val label: String = "",
        val arrowStyle: ArrowStyle = ArrowStyle.STRAIGHT,
        val controlX: Float = (startX + endX) / 2f,
        val controlY: Float = (startY + endY) / 2f,
        val hasCustomControl: Boolean = false
    ) : PreLabElement() {

        /** Computes the active quadratic Bezier control point (custom handle or automatic arc). */
        fun resolvedControlPoint(): Pair<Float, Float> {
            if (hasCustomControl) return controlX to controlY
            val mx = (startX + endX) / 2f
            val my = (startY + endY) / 2f
            val dx = endX - startX
            val dy = endY - startY
            val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
            val nx = -dy / len
            val ny = dx / len
            val curveOffset = (len * 0.18f).coerceIn(32f, 110f)
            return (mx + nx * curveOffset) to (my + ny * curveOffset)
        }

        /** Computes the midpoint of the rendered shaft (straight or quadratic Bezier t=0.5). */
        fun shaftMidpoint(): Pair<Float, Float> {
            return if (arrowStyle == ArrowStyle.CURVED) {
                val (cx, cy) = resolvedControlPoint()
                val mx = 0.25f * startX + 0.5f * cx + 0.25f * endX
                val my = 0.25f * startY + 0.5f * cy + 0.25f * endY
                mx to my
            } else {
                ((startX + endX) / 2f) to ((startY + endY) / 2f)
            }
        }

        /** Unit normal vector pointing roughly "above" the shaft for compact offset micro-labels. */
        fun labelNormal(): Pair<Float, Float> {
            val dx = endX - startX
            val dy = endY - startY
            val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
            var nx = -dy / len
            var ny = dx / len
            // Prefer upward normal so labels naturally float above horizontal/angled arrows
            if (ny > 0.25f || (abs(ny) <= 0.25f && nx < 0f)) {
                nx = -nx
                ny = -ny
            }
            return nx to ny
        }

        fun withEndpoints(
            newStartX: Float = startX,
            newStartY: Float = startY,
            newEndX: Float = endX,
            newEndY: Float = endY,
            newControlX: Float = controlX,
            newControlY: Float = controlY,
            newHasCustomControl: Boolean = hasCustomControl
        ): ArrowConnectorElement {
            val minX = min(newStartX, newEndX)
            val minY = min(newStartY, newEndY)
            return copy(
                startX = newStartX,
                startY = newStartY,
                endX = newEndX,
                endY = newEndY,
                x = minX,
                y = minY,
                width = abs(newEndX - newStartX).coerceAtLeast(24f),
                height = abs(newEndY - newStartY).coerceAtLeast(24f),
                controlX = newControlX,
                controlY = newControlY,
                hasCustomControl = newHasCustomControl
            )
        }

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
                endY = endY + dy,
                controlX = controlX + dx,
                controlY = controlY + dy
            )
        }
    }

    data class ImageElement(
        override val id: String = UUID.randomUUID().toString(),
        override val x: Float,
        override val y: Float,
        override val width: Float = 320f,
        override val height: Float = 220f,
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val localFilePath: String,
        val sourceType: PreLabImageSource,
        val caption: String? = null,
        val backgroundColor: Long = 0xFFF8FAFCL,
        val borderColor: Long = 0xFFE2E8F0L,
        val isTransparent: Boolean = false,
        val showBorder: Boolean = true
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
        override val width: Float = 600f,
        override val height: Float = 220f,
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val columns: List<String> = DEFAULT_COLUMNS,
        val rows: List<List<String>> = emptyList(),
        val backgroundColor: Long = 0xFFFFFFFFL,
        val borderColor: Long = 0xFF64748BL,
        val isTransparent: Boolean = false,
        val showBorder: Boolean = true,
        val headerColorHex: Long = 0xFF0F172AL,
        val isHeaderTransparent: Boolean = false
    ) : PreLabElement() {

        val safeColumns: List<String>
            get() = columns.ifEmpty { DEFAULT_COLUMNS }

        /** Returns rows guaranteed to match [safeColumns].size (padded with "" or trimmed). */
        fun normalizedRows(): List<List<String>> {
            val targetSize = safeColumns.size
            return rows.map { row ->
                when {
                    row.size == targetSize -> row
                    row.size < targetSize -> row + List(targetSize - row.size) { "" }
                    else -> row.take(targetSize)
                }
            }
        }

        /** Preferred table width, auto-widening slightly when more than 4 columns are present. */
        fun effectiveWidth(): Float {
            val cols = safeColumns.size
            return if (cols > 4) max(width, cols * 104f) else width
        }

        fun withAddedColumn(name: String = "Col ${safeColumns.size + 1}"): ReagentTableElement {
            val nextCols = safeColumns + name
            val nextRows = normalizedRows().map { it + "" }
            return copy(columns = nextCols, rows = nextRows)
        }

        fun withRemovedColumn(index: Int): ReagentTableElement {
            if (safeColumns.size <= 1 || index !in safeColumns.indices) return this
            val nextCols = safeColumns.filterIndexed { i, _ -> i != index }
            val nextRows = normalizedRows().map { row -> row.filterIndexed { i, _ -> i != index } }
            return copy(columns = nextCols, rows = nextRows)
        }

        fun withRenamedColumn(index: Int, newName: String): ReagentTableElement {
            if (index !in safeColumns.indices) return this
            val nextCols = safeColumns.toMutableList().apply { set(index, newName) }
            return copy(columns = nextCols, rows = normalizedRows())
        }

        fun withAddedRow(values: List<String>? = null): ReagentTableElement {
            val targetSize = safeColumns.size
            val newRow = if (values == null) {
                List(targetSize) { "" }
            } else {
                when {
                    values.size == targetSize -> values
                    values.size < targetSize -> values + List(targetSize - values.size) { "" }
                    else -> values.take(targetSize)
                }
            }
            return copy(columns = safeColumns, rows = normalizedRows() + listOf(newRow))
        }

        fun withRemovedRow(index: Int): ReagentTableElement {
            val current = normalizedRows()
            if (current.size <= 1 || index !in current.indices) return this
            return copy(columns = safeColumns, rows = current.filterIndexed { i, _ -> i != index })
        }

        override fun copyTransform(
            x: Float,
            y: Float,
            width: Float,
            height: Float,
            rotation: Float,
            zIndex: Int
        ): PreLabElement = copy(x = x, y = y, width = width, height = height, rotation = rotation, zIndex = zIndex)

        companion object {
            val DEFAULT_COLUMNS: List<String> = listOf("Reagent", "MW", "Amount", "Eq.")

            fun fromLegacyRows(
                id: String = UUID.randomUUID().toString(),
                x: Float,
                y: Float,
                width: Float = 600f,
                height: Float = 220f,
                rotation: Float = 0f,
                zIndex: Int = 0,
                legacyRows: List<ReagentRow>
            ): ReagentTableElement = ReagentTableElement(
                id = id,
                x = x,
                y = y,
                width = width,
                height = height,
                rotation = rotation,
                zIndex = zIndex,
                columns = DEFAULT_COLUMNS,
                rows = legacyRows.map { listOf(it.name, it.mw, it.amount, it.equiv) }
            )
        }
    }

    data class SafetyBadgeElement(
        override val id: String = UUID.randomUUID().toString(),
        override val x: Float,
        override val y: Float,
        override val width: Float = 240f,
        override val height: Float = 104f,
        override val rotation: Float = 0f,
        override val zIndex: Int = 0,
        val badgeType: SafetyBadgeType,
        /**
         * Editable precaution text shown underneath the colored hazard header.
         * Null means "use [badgeType.defaultPrecaution]"; empty string `""` hides the body.
         */
        val note: String? = badgeType.defaultPrecaution,
        val backgroundColor: Long = 0xFFFFFFFFL,
        val borderColor: Long = badgeType.colorHex,
        val isTransparent: Boolean = false,
        val showBorder: Boolean = true
    ) : PreLabElement() {
        val resolvedNote: String
            get() = note ?: badgeType.defaultPrecaution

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
 * Fully backward compatible with older Phase 1 sheets lacking `fontSizeSp`, `note`, or `controlX/Y`.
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
    private val stringListType = object : TypeToken<List<String>>() {}.type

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
                    width = obj.floatOr("width", 280f),
                    height = obj.floatOr("height", 72f),
                    rotation = obj.floatOr("rotation", 0f),
                    zIndex = obj.intOr("zIndex", 0),
                    text = obj.stringOr("text", ""),
                    isBold = obj.booleanOr("isBold", false),
                    fontSizeSp = obj.floatOr("fontSizeSp", 14f).coerceIn(10f, 32f),
                    backgroundColor = obj.longOr("backgroundColor", 0xFFFFFFFFL),
                    borderColor = obj.longOr("borderColor", 0xFFCBD5E1L),
                    isTransparent = obj.booleanOr("isTransparent", false),
                    showBorder = obj.booleanOr("showBorder", true)
                )
                TYPE_STEP_CARD -> PreLabElement.StepCardElement(
                    id = obj.stringOr("id", UUID.randomUUID().toString()),
                    x = obj.floatOr("x", 0f),
                    y = obj.floatOr("y", 0f),
                    width = obj.floatOr("width", 360f),
                    height = obj.floatOr("height", 152f),
                    rotation = obj.floatOr("rotation", 0f),
                    zIndex = obj.intOr("zIndex", 0),
                    stepNumber = obj.intOr("stepNumber", 1),
                    title = obj.stringOr("title", ""),
                    details = obj.stringOr("details", ""),
                    durationHint = obj.nullableString("durationHint"),
                    isChecked = obj.booleanOr("isChecked", false),
                    backgroundColor = obj.longOr("backgroundColor", 0xFFFFFFFFL),
                    borderColor = obj.longOr("borderColor", 0xFFCBD5E1L),
                    isTransparent = obj.booleanOr("isTransparent", false),
                    showBorder = obj.booleanOr("showBorder", true)
                )
                TYPE_ARROW_CONNECTOR -> {
                    val sx = obj.floatOr("startX", 0f)
                    val sy = obj.floatOr("startY", 0f)
                    val ex = obj.floatOr("endX", 120f)
                    val ey = obj.floatOr("endY", 0f)
                    val styleName = obj.stringOr("arrowStyle", ArrowStyle.STRAIGHT.name)
                    PreLabElement.ArrowConnectorElement(
                        id = obj.stringOr("id", UUID.randomUUID().toString()),
                        startX = sx,
                        startY = sy,
                        endX = ex,
                        endY = ey,
                        x = obj.floatOr("x", min(sx, ex)),
                        y = obj.floatOr("y", min(sy, ey)),
                        width = obj.floatOr("width", abs(ex - sx).coerceAtLeast(24f)),
                        height = obj.floatOr("height", abs(ey - sy).coerceAtLeast(24f)),
                        rotation = obj.floatOr("rotation", 0f),
                        zIndex = obj.intOr("zIndex", 0),
                        label = obj.stringOr("label", ""),
                        arrowStyle = runCatching { ArrowStyle.valueOf(styleName) }
                            .getOrDefault(ArrowStyle.STRAIGHT),
                        controlX = obj.floatOr("controlX", (sx + ex) / 2f),
                        controlY = obj.floatOr("controlY", (sy + ey) / 2f),
                        hasCustomControl = obj.booleanOr("hasCustomControl", false)
                    )
                }
                TYPE_IMAGE -> {
                    val sourceName = obj.stringOr("sourceType", PreLabImageSource.GALLERY.name)
                    PreLabElement.ImageElement(
                        id = obj.stringOr("id", UUID.randomUUID().toString()),
                        x = obj.floatOr("x", 0f),
                        y = obj.floatOr("y", 0f),
                        width = obj.floatOr("width", 320f),
                        height = obj.floatOr("height", 220f),
                        rotation = obj.floatOr("rotation", 0f),
                        zIndex = obj.intOr("zIndex", 0),
                        localFilePath = obj.stringOr("localFilePath", ""),
                        sourceType = runCatching { PreLabImageSource.valueOf(sourceName) }
                            .getOrDefault(PreLabImageSource.GALLERY),
                        caption = obj.nullableString("caption"),
                        backgroundColor = obj.longOr("backgroundColor", 0xFFF8FAFCL),
                        borderColor = obj.longOr("borderColor", 0xFFE2E8F0L),
                        isTransparent = obj.booleanOr("isTransparent", false),
                        showBorder = obj.booleanOr("showBorder", true)
                    )
                }
                TYPE_REAGENT_TABLE -> {
                    val colsEl = obj.get("columns")
                    val decodedColumns: List<String> = if (colsEl != null && colsEl.isJsonArray) {
                        val list = gson.fromJson<List<String>>(colsEl, stringListType).orEmpty()
                        list.ifEmpty { PreLabElement.ReagentTableElement.DEFAULT_COLUMNS }
                    } else {
                        PreLabElement.ReagentTableElement.DEFAULT_COLUMNS
                    }

                    val rowsEl = obj.get("rows")
                    val decodedRows: List<List<String>> = if (rowsEl != null && rowsEl.isJsonArray) {
                        val arr = rowsEl.asJsonArray
                        val hasLegacyObjects = arr.any { it.isJsonObject }
                        if (hasLegacyObjects) {
                            val legacy = gson.fromJson<List<ReagentRow>>(arr, reagentListType) ?: emptyList()
                            legacy.map { listOf(it.name, it.mw, it.amount, it.equiv) }
                        } else {
                            arr.mapNotNull { rowEl ->
                                if (rowEl.isJsonArray) {
                                    rowEl.asJsonArray.map { cell ->
                                        if (cell.isJsonNull) "" else cell.asString
                                    }
                                } else {
                                    null
                                }
                            }
                        }
                    } else {
                        emptyList()
                    }

                    val baseTable = PreLabElement.ReagentTableElement(
                        id = obj.stringOr("id", UUID.randomUUID().toString()),
                        x = obj.floatOr("x", 0f),
                        y = obj.floatOr("y", 0f),
                        width = obj.floatOr("width", 600f),
                        height = obj.floatOr("height", 220f),
                        rotation = obj.floatOr("rotation", 0f),
                        zIndex = obj.intOr("zIndex", 0),
                        columns = decodedColumns,
                        rows = decodedRows,
                        backgroundColor = obj.longOr("backgroundColor", 0xFFFFFFFFL),
                        borderColor = obj.longOr("borderColor", 0xFF64748BL),
                        isTransparent = obj.booleanOr("isTransparent", false),
                        showBorder = obj.booleanOr("showBorder", true),
                        headerColorHex = obj.longOr("headerColorHex", 0xFF0F172AL),
                        isHeaderTransparent = obj.booleanOr("isHeaderTransparent", false)
                    )
                    baseTable.copy(rows = baseTable.normalizedRows())
                }
                TYPE_SAFETY_BADGE -> {
                    val badgeName = obj.stringOr("badgeType", SafetyBadgeType.FUME_HOOD.name)
                    val resolvedBadge = runCatching { SafetyBadgeType.valueOf(badgeName) }
                        .getOrDefault(SafetyBadgeType.FUME_HOOD)
                    val hasNoteKey = obj.has("note")
                    val decodedNote = if (hasNoteKey) {
                        if (obj.get("note").isJsonNull) null else obj.get("note").asString
                    } else {
                        resolvedBadge.defaultPrecaution
                    }
                    PreLabElement.SafetyBadgeElement(
                        id = obj.stringOr("id", UUID.randomUUID().toString()),
                        x = obj.floatOr("x", 0f),
                        y = obj.floatOr("y", 0f),
                        width = obj.floatOr("width", 240f).coerceAtLeast(180f),
                        height = obj.floatOr("height", 104f).coerceAtLeast(88f),
                        rotation = obj.floatOr("rotation", 0f),
                        zIndex = obj.intOr("zIndex", 0),
                        badgeType = resolvedBadge,
                        note = decodedNote,
                        backgroundColor = obj.longOr("backgroundColor", 0xFFFFFFFFL),
                        borderColor = obj.longOr("borderColor", resolvedBadge.colorHex),
                        isTransparent = obj.booleanOr("isTransparent", false),
                        showBorder = obj.booleanOr("showBorder", true)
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
 * Pure Kotlin canvas geometry helpers shared by ViewModel, Canvas UI, exporter, and unit tests.
 */
object PreLabCanvasDefaults {
    const val CANVAS_WIDTH = 1000f
    const val CANVAS_HEIGHT = 1414f
    const val WORKSPACE_INITIAL_WIDTH = 2400f
    const val WORKSPACE_INITIAL_HEIGHT = 3200f
    const val EDGE_TRIGGER_MARGIN = 160f
    const val EXPAND_PADDING = 360f
    const val GRID_SIZE = 40f
    const val SNAP_STEP = 20f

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
     * Computes the tight bounding rectangle around all placed elements (with [margin] padding).
     * Used by **Fit All** and **Smart Export** so expanded flowcharts never clip.
     */
    fun computeContentBounds(
        elements: List<PreLabElement>,
        margin: Float = 48f
    ): PreLabRect {
        if (elements.isEmpty()) {
            return PreLabRect(0f, 0f, CANVAS_WIDTH, CANVAS_HEIGHT)
        }
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY

        for (el in elements) {
            when (el) {
                is PreLabElement.ArrowConnectorElement -> {
                    val (cx, cy) = if (el.arrowStyle == ArrowStyle.CURVED) {
                        el.resolvedControlPoint()
                    } else {
                        ((el.startX + el.endX) / 2f) to ((el.startY + el.endY) / 2f)
                    }
                    minX = min(minX, min(min(el.startX, el.endX), cx) - 20f)
                    minY = min(minY, min(min(el.startY, el.endY), cy) - 28f)
                    maxX = max(maxX, max(max(el.startX, el.endX), cx) + 20f)
                    maxY = max(maxY, max(max(el.startY, el.endY), cy) + 28f)
                }
                else -> {
                    minX = min(minX, el.x)
                    minY = min(minY, el.y)
                    maxX = max(maxX, el.x + el.width)
                    maxY = max(maxY, el.y + el.height)
                }
            }
        }
        return PreLabRect(
            left = minX - margin,
            top = minY - margin,
            right = maxX + margin,
            bottom = maxY + margin
        )
    }

    /**
     * Auto-expands workspace bounds in all 4 directions without shifting any existing elements.
     * Whenever any element enters within [EDGE_TRIGGER_MARGIN] of an edge, that edge grows by [EXPAND_PADDING].
     */
    fun expandBoundsIfNeeded(
        current: PreLabRect,
        elements: List<PreLabElement>,
        edgeTrigger: Float = EDGE_TRIGGER_MARGIN,
        expandBy: Float = EXPAND_PADDING
    ): PreLabRect {
        if (elements.isEmpty()) return current
        val content = computeContentBounds(elements, margin = 0f)
        var left = current.left
        var top = current.top
        var right = current.right
        var bottom = current.bottom

        if (content.left - left < edgeTrigger) {
            left = min(left - expandBy, content.left - expandBy)
        }
        if (content.top - top < edgeTrigger) {
            top = min(top - expandBy, content.top - expandBy)
        }
        if (right - content.right < edgeTrigger) {
            right = max(right + expandBy, content.right + expandBy)
        }
        if (bottom - content.bottom < edgeTrigger) {
            bottom = max(bottom + expandBy, content.bottom + expandBy)
        }
        return PreLabRect(left, top, right, bottom)
    }

    /**
     * Estimates a comfortable minimum height for a Text Box so wrapped English/Persian text
     * is immediately readable right after clicking Apply.
     */
    fun estimateTextBoxHeight(text: String, width: Float, fontSizeSp: Float, isBold: Boolean): Float {
        val innerWidth = (width - 24f).coerceAtLeast(80f)
        val avgCharWidth = fontSizeSp * if (isBold) 0.62f else 0.56f
        val charsPerLine = (innerWidth / avgCharWidth).toInt().coerceAtLeast(8)
        var totalLines = 0
        for (paragraph in text.ifBlank { " " }.split('\n')) {
            val len = paragraph.length.coerceAtLeast(1)
            totalLines += (len + charsPerLine - 1) / charsPerLine
        }
        val lineHeight = fontSizeSp * 1.45f
        return (totalLines * lineHeight + 28f).coerceAtLeast(64f)
    }

    /**
     * Generates a clean, unclipped "Standard Synthesis" blueprint using the redesigned
     * Safety Precaution Cards and subtle offset arrow labels.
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
                fontSizeSp = 20f,
                backgroundColor = 0xFF0F172AL,
                borderColor = 0xFF0F172AL
            ),
            PreLabElement.SafetyBadgeElement(
                id = "tpl_badge_hood",
                x = 48f,
                y = 148f,
                width = 288f,
                height = 104f,
                zIndex = 1,
                badgeType = SafetyBadgeType.FUME_HOOD
            ),
            PreLabElement.SafetyBadgeElement(
                id = "tpl_badge_flam",
                x = 356f,
                y = 148f,
                width = 288f,
                height = 104f,
                zIndex = 2,
                badgeType = SafetyBadgeType.FLAMMABLE
            ),
            PreLabElement.SafetyBadgeElement(
                id = "tpl_badge_temp",
                x = 664f,
                y = 148f,
                width = 288f,
                height = 104f,
                zIndex = 3,
                badgeType = SafetyBadgeType.HIGH_TEMP
            ),
            PreLabElement.ReagentTableElement(
                id = "tpl_reagents",
                x = 48f,
                y = 280f,
                width = 904f,
                height = 240f,
                zIndex = 4,
                columns = PreLabElement.ReagentTableElement.DEFAULT_COLUMNS,
                rows = listOf(
                    listOf("Substrate A (limiting)", "—", "1.0 mmol", "1.0"),
                    listOf("Reagent B", "—", "1.2 mmol", "1.2"),
                    listOf("Catalyst / Base", "—", "0.1 mmol", "0.1"),
                    listOf("Anhydrous Solvent", "—", "10 mL", "—")
                )
            ),
            PreLabElement.TextBoxElement(
                id = "tpl_note_scheme",
                x = 48f,
                y = 548f,
                width = 904f,
                height = 76f,
                zIndex = 5,
                text = "Reaction Scheme / Apparatus Area — Import from MolSketch or LabSetup",
                isBold = false,
                fontSizeSp = 14f,
                backgroundColor = 0xFFF8FAFCL,
                borderColor = 0xFF94A3B8L
            ),
            PreLabElement.StepCardElement(
                id = "tpl_step_1",
                x = 48f,
                y = 664f,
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
                startY = 748f,
                endX = 556f,
                endY = 748f,
                zIndex = 7,
                label = "Reflux",
                arrowStyle = ArrowStyle.STRAIGHT
            ),
            PreLabElement.StepCardElement(
                id = "tpl_step_2",
                x = 556f,
                y = 664f,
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
                startY = 832f,
                endX = 246f,
                endY = 928f,
                zIndex = 9,
                label = "Cool & Quench",
                arrowStyle = ArrowStyle.CURVED
            ),
            PreLabElement.StepCardElement(
                id = "tpl_step_3",
                x = 48f,
                y = 928f,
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
                startY = 1012f,
                endX = 556f,
                endY = 1012f,
                zIndex = 11,
                label = "Concentrate",
                arrowStyle = ArrowStyle.STRAIGHT
            ),
            PreLabElement.StepCardElement(
                id = "tpl_step_4",
                x = 556f,
                y = 928f,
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
                y = 1136f,
                width = 904f,
                height = 148f,
                zIndex = 13,
                text = "Bench Observations / Yield Notes:",
                isBold = true,
                fontSizeSp = 15f,
                backgroundColor = 0xFFFFFBEBL,
                borderColor = 0xFFF59E0BL
            )
        )
    }
}
