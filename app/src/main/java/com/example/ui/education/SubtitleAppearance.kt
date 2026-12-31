package com.example.ui.education

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import kotlin.math.roundToInt

/**
 * Edge rendering style options for Media3 [SubtitleView].
 */
enum class SubtitleEdgeStyle(val key: String, val label: String) {
    OUTLINE("outline", "Outline"),
    DROP_SHADOW("drop_shadow", "Drop Shadow"),
    BOX("box", "Box");

    companion object {
        fun fromKey(key: String?): SubtitleEdgeStyle =
            entries.firstOrNull { it.key == key } ?: OUTLINE
    }
}

data class SubtitleColorSwatch(
    val label: String,
    val argb: Int
)

/**
 * User-configurable appearance for silent Excel course subtitles.
 *
 * Defaults to crisp white text with a dark outline and a light 35% dark background
 * so Excel cells and sheet tabs remain clearly readable underneath.
 */
data class SubtitleAppearance(
    val textColorArgb: Int = DEFAULT_TEXT_COLOR,
    val bgColorArgb: Int = DEFAULT_BG_COLOR,
    val bgOpacityPercent: Int = DEFAULT_BG_OPACITY_PERCENT,
    val edgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.OUTLINE
) {
    val computedBgArgb: Int
        get() {
            val clamped = bgOpacityPercent.coerceIn(0, 100)
            if (clamped == 0) return AndroidColor.TRANSPARENT
            val alpha = ((clamped * 255) / 100.0).roundToInt().coerceIn(0, 255)
            return (alpha shl 24) or (bgColorArgb and 0x00FFFFFF)
        }

    @OptIn(UnstableApi::class)
    fun toCaptionStyleCompat(): CaptionStyleCompat {
        val edgeType = when (edgeStyle) {
            SubtitleEdgeStyle.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
            SubtitleEdgeStyle.DROP_SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
            SubtitleEdgeStyle.BOX -> CaptionStyleCompat.EDGE_TYPE_NONE
        }
        val edgeColor = when (edgeStyle) {
            SubtitleEdgeStyle.OUTLINE -> OUTLINE_EDGE_COLOR
            SubtitleEdgeStyle.DROP_SHADOW -> SHADOW_EDGE_COLOR
            SubtitleEdgeStyle.BOX -> AndroidColor.TRANSPARENT
        }
        return CaptionStyleCompat(
            textColorArgb,
            computedBgArgb,
            AndroidColor.TRANSPARENT,
            edgeType,
            edgeColor,
            Typeface.SANS_SERIF
        )
    }

    companion object {
        const val DEFAULT_TEXT_COLOR: Int = 0xFFFFFFFF.toInt()
        const val DEFAULT_BG_COLOR: Int = 0xFF000000.toInt()
        const val DEFAULT_BG_OPACITY_PERCENT: Int = 35
        const val DEFAULT_FRACTIONAL_TEXT_SIZE: Float = 0.047f
        const val DEFAULT_BOTTOM_PADDING_FRACTION: Float = 0.085f

        const val OUTLINE_EDGE_COLOR: Int = 0xCC000000.toInt()
        const val SHADOW_EDGE_COLOR: Int = 0xE6000000.toInt()

        val DEFAULT: SubtitleAppearance = SubtitleAppearance()

        val TEXT_COLOR_OPTIONS: List<SubtitleColorSwatch> = listOf(
            SubtitleColorSwatch("White", 0xFFFFFFFF.toInt()),
            SubtitleColorSwatch("Warm Yellow", 0xFFFFE082.toInt()),
            SubtitleColorSwatch("Cyan", 0xFF80DEEA.toInt()),
            SubtitleColorSwatch("Soft Green", 0xFFA5D6A7.toInt())
        )

        val BG_COLOR_OPTIONS: List<SubtitleColorSwatch> = listOf(
            SubtitleColorSwatch("Charcoal", 0xFF000000.toInt()),
            SubtitleColorSwatch("Navy", 0xFF0D1B2A.toInt()),
            SubtitleColorSwatch("Deep Slate", 0xFF263238.toInt())
        )
    }
}

/**
 * Applies [appearance] live to Media3 [SubtitleView] while keeping embedded VTT styles overridden.
 */
@OptIn(UnstableApi::class)
fun applySubtitleAppearance(subtitleView: SubtitleView?, appearance: SubtitleAppearance) {
    subtitleView ?: return
    subtitleView.setApplyEmbeddedStyles(false)
    subtitleView.setApplyEmbeddedFontSizes(false)
    subtitleView.setStyle(appearance.toCaptionStyleCompat())
    subtitleView.setFractionalTextSize(SubtitleAppearance.DEFAULT_FRACTIONAL_TEXT_SIZE)
    subtitleView.setBottomPaddingFraction(SubtitleAppearance.DEFAULT_BOTTOM_PADDING_FRACTION)
}

/**
 * Lightweight local persistence for subtitle appearance across lessons, rotations, and app restarts.
 */
object SubtitleAppearanceStore {
    private const val PREFS_NAME = "education_subtitle_prefs"
    private const val KEY_TEXT_COLOR = "text_color_argb"
    private const val KEY_BG_COLOR = "bg_color_argb"
    private const val KEY_BG_OPACITY = "bg_opacity_percent"
    private const val KEY_EDGE_STYLE = "edge_style"

    fun load(context: Context): SubtitleAppearance {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return SubtitleAppearance(
            textColorArgb = prefs.getInt(KEY_TEXT_COLOR, SubtitleAppearance.DEFAULT_TEXT_COLOR),
            bgColorArgb = prefs.getInt(KEY_BG_COLOR, SubtitleAppearance.DEFAULT_BG_COLOR),
            bgOpacityPercent = prefs.getInt(KEY_BG_OPACITY, SubtitleAppearance.DEFAULT_BG_OPACITY_PERCENT)
                .coerceIn(0, 100),
            edgeStyle = SubtitleEdgeStyle.fromKey(prefs.getString(KEY_EDGE_STYLE, null))
        )
    }

    fun save(context: Context, appearance: SubtitleAppearance) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_TEXT_COLOR, appearance.textColorArgb)
            .putInt(KEY_BG_COLOR, appearance.bgColorArgb)
            .putInt(KEY_BG_OPACITY, appearance.bgOpacityPercent.coerceIn(0, 100))
            .putString(KEY_EDGE_STYLE, appearance.edgeStyle.key)
            .apply()
    }
}

/**
 * Settings section rendered inside the `⋮` Player Settings bottom sheet.
 */
@Composable
fun SubtitleAppearanceSection(
    appearance: SubtitleAppearance,
    onAppearanceChange: (SubtitleAppearance) -> Unit,
    onReset: () -> Unit
) {
    val opacityLabel = if (appearance.bgOpacityPercent == 0) {
        "0% (Transparent)"
    } else {
        "${appearance.bgOpacityPercent}%"
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Style,
                    contentDescription = null,
                    tint = Color(0xFF93C5FD),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Subtitle Appearance",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )
            }

            TextButton(
                onClick = onReset,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("subtitle_appearance_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.RestartAlt,
                    contentDescription = null,
                    tint = Color(0xFF93C5FD),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Reset",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFF93C5FD)
                )
            }
        }

        // Compact light spreadsheet-like preview strip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFF3F6F9))
                .border(1.dp, Color(0xFFD0D7DE), RoundedCornerShape(10.dp))
                .padding(vertical = 10.dp, horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val previewBg = Color(appearance.computedBgArgb)
            val previewTextColor = Color(appearance.textColorArgb)
            val previewShadow = when (appearance.edgeStyle) {
                SubtitleEdgeStyle.OUTLINE -> Shadow(
                    color = Color(SubtitleAppearance.OUTLINE_EDGE_COLOR),
                    offset = Offset(0f, 0f),
                    blurRadius = 4f
                )
                SubtitleEdgeStyle.DROP_SHADOW -> Shadow(
                    color = Color(SubtitleAppearance.SHADOW_EDGE_COLOR),
                    offset = Offset(2f, 2f),
                    blurRadius = 4f
                )
                SubtitleEdgeStyle.BOX -> null
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(previewBg)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "A1:C10  •  نمونه زیرنویس",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                        shadow = previewShadow
                    ),
                    color = previewTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Opacity slider
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Background Opacity",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Text(
                    text = opacityLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color(0xFF93C5FD)
                )
            }
            Slider(
                value = appearance.bgOpacityPercent.toFloat(),
                onValueChange = { value ->
                    onAppearanceChange(appearance.copy(bgOpacityPercent = value.roundToInt().coerceIn(0, 100)))
                },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF93C5FD),
                    activeTrackColor = Color(0xFF93C5FD),
                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_opacity_slider")
            )
        }

        // Text color swatches
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Text Color",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubtitleAppearance.TEXT_COLOR_OPTIONS.forEach { swatch ->
                    ColorSwatchButton(
                        swatch = swatch,
                        selected = appearance.textColorArgb == swatch.argb,
                        checkmarkTint = Color.Black,
                        testTag = "subtitle_text_color_${swatch.label.lowercase().replace(' ', '_')}",
                        onClick = { onAppearanceChange(appearance.copy(textColorArgb = swatch.argb)) }
                    )
                }
            }
        }

        // Background color swatches
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Background Color",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubtitleAppearance.BG_COLOR_OPTIONS.forEach { swatch ->
                    ColorSwatchButton(
                        swatch = swatch,
                        selected = appearance.bgColorArgb == swatch.argb,
                        checkmarkTint = Color.White,
                        testTag = "subtitle_bg_color_${swatch.label.lowercase().replace(' ', '_')}",
                        onClick = { onAppearanceChange(appearance.copy(bgColorArgb = swatch.argb)) }
                    )
                }
            }
        }

        // Edge / Style toggle
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Edge Style",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SubtitleEdgeStyle.entries.forEach { style ->
                    val selected = appearance.edgeStyle == style
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val updated = when (style) {
                                SubtitleEdgeStyle.BOX -> {
                                    // Ensure Box mode is visibly backed if user previously dragged opacity to 0%
                                    val nextOpacity = if (appearance.bgOpacityPercent == 0) 35 else appearance.bgOpacityPercent
                                    appearance.copy(edgeStyle = style, bgOpacityPercent = nextOpacity)
                                }
                                else -> appearance.copy(edgeStyle = style)
                            }
                            onAppearanceChange(updated)
                        },
                        label = {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = style.label,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color(0xFF1E2736),
                            labelColor = Color.White.copy(alpha = 0.88f),
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("subtitle_edge_${style.key}")
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchButton(
    swatch: SubtitleColorSwatch,
    selected: Boolean,
    checkmarkTint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = Color(swatch.argb),
            border = BorderStroke(
                width = if (selected) 2.5.dp else 1.2.dp,
                color = if (selected) Color(0xFF93C5FD) else Color.White.copy(alpha = 0.45f)
            ),
            modifier = Modifier.size(34.dp)
        ) {
            if (selected) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "${swatch.label} selected",
                        tint = checkmarkTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
