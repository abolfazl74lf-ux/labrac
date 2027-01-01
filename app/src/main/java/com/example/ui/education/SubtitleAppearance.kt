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
import android.view.View
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import kotlin.math.roundToInt

/**
 * Placement mode for lesson subtitles in portrait playback.
 * In landscape fullscreen, subtitles always render inside the video frame with safe bottom padding.
 */
enum class SubtitlePosition(val key: String, val label: String) {
    OVERLAY("overlay", "Overlay"),
    BELOW_VIDEO("below_video", "Below Video");

    companion object {
        fun fromKey(key: String?): SubtitlePosition =
            entries.firstOrNull { it.key == key } ?: OVERLAY
    }
}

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
    val edgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.OUTLINE,
    val position: SubtitlePosition = SubtitlePosition.OVERLAY,
    val bottomOffsetDp: Int = DEFAULT_BOTTOM_OFFSET_DP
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
        const val DEFAULT_BOTTOM_OFFSET_DP: Int = 0
        const val MAX_BOTTOM_OFFSET_DP: Int = 48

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
fun applySubtitleAppearance(
    subtitleView: SubtitleView?,
    appearance: SubtitleAppearance,
    hidden: Boolean = false,
    applySafeBottomInset: Boolean = false
) {
    subtitleView ?: return
    subtitleView.visibility = if (hidden) View.GONE else View.VISIBLE
    subtitleView.setApplyEmbeddedStyles(false)
    subtitleView.setApplyEmbeddedFontSizes(false)
    subtitleView.setStyle(appearance.toCaptionStyleCompat())
    subtitleView.setFractionalTextSize(SubtitleAppearance.DEFAULT_FRACTIONAL_TEXT_SIZE)
    subtitleView.setBottomPaddingFraction(SubtitleAppearance.DEFAULT_BOTTOM_PADDING_FRACTION)

    val density = subtitleView.resources.displayMetrics.density
    val userOffsetPx = (appearance.bottomOffsetDp.coerceIn(0, SubtitleAppearance.MAX_BOTTOM_OFFSET_DP) * density).roundToInt()
    val safeBottomInsetPx = if (applySafeBottomInset) {
        val rootInsets = ViewCompat.getRootWindowInsets(subtitleView)
        val navBottom = rootInsets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        val cutoutBottom = rootInsets?.getInsets(WindowInsetsCompat.Type.displayCutout())?.bottom ?: 0
        maxOf(navBottom, cutoutBottom)
    } else {
        0
    }
    subtitleView.setPadding(
        subtitleView.paddingLeft,
        subtitleView.paddingTop,
        subtitleView.paddingRight,
        userOffsetPx + safeBottomInsetPx
    )
}

/**
 * Lightweight local persistence for subtitle appearance and position across lessons, rotations, and restarts.
 */
object SubtitleAppearanceStore {
    private const val PREFS_NAME = "education_subtitle_prefs"
    private const val KEY_TEXT_COLOR = "text_color_argb"
    private const val KEY_BG_COLOR = "bg_color_argb"
    private const val KEY_BG_OPACITY = "bg_opacity_percent"
    private const val KEY_EDGE_STYLE = "edge_style"
    private const val KEY_POSITION = "subtitle_position"
    private const val KEY_BOTTOM_OFFSET_DP = "subtitle_bottom_offset_dp"

    fun load(context: Context): SubtitleAppearance {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return SubtitleAppearance(
            textColorArgb = prefs.getInt(KEY_TEXT_COLOR, SubtitleAppearance.DEFAULT_TEXT_COLOR),
            bgColorArgb = prefs.getInt(KEY_BG_COLOR, SubtitleAppearance.DEFAULT_BG_COLOR),
            bgOpacityPercent = prefs.getInt(KEY_BG_OPACITY, SubtitleAppearance.DEFAULT_BG_OPACITY_PERCENT)
                .coerceIn(0, 100),
            edgeStyle = SubtitleEdgeStyle.fromKey(prefs.getString(KEY_EDGE_STYLE, null)),
            position = SubtitlePosition.fromKey(prefs.getString(KEY_POSITION, null)),
            bottomOffsetDp = prefs.getInt(KEY_BOTTOM_OFFSET_DP, SubtitleAppearance.DEFAULT_BOTTOM_OFFSET_DP)
                .coerceIn(0, SubtitleAppearance.MAX_BOTTOM_OFFSET_DP)
        )
    }

    fun save(context: Context, appearance: SubtitleAppearance) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_TEXT_COLOR, appearance.textColorArgb)
            .putInt(KEY_BG_COLOR, appearance.bgColorArgb)
            .putInt(KEY_BG_OPACITY, appearance.bgOpacityPercent.coerceIn(0, 100))
            .putString(KEY_EDGE_STYLE, appearance.edgeStyle.key)
            .putString(KEY_POSITION, appearance.position.key)
            .putInt(KEY_BOTTOM_OFFSET_DP, appearance.bottomOffsetDp.coerceIn(0, SubtitleAppearance.MAX_BOTTOM_OFFSET_DP))
            .apply()
    }
}

/**
 * Dedicated docked subtitle bar rendered immediately below the 16:9 video frame in portrait
 * when [SubtitlePosition.BELOW_VIDEO] is active and subtitles are enabled.
 */
@Composable
fun DockedSubtitleBar(
    cueText: String,
    isRtl: Boolean,
    appearance: SubtitleAppearance,
    modifier: Modifier = Modifier
) {
    val bgPillColor = Color(appearance.computedBgArgb)
    val cueTextColor = Color(appearance.textColorArgb)
    val cueShadow = when (appearance.edgeStyle) {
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

    Surface(
        color = Color(0xFF06080C),
        modifier = modifier
            .fillMaxWidth()
            .testTag("docked_subtitle_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (cueText.isNotBlank()) {
                    CompositionLocalProvider(
                        LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(bgPillColor)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = cueText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.Medium,
                                    textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr,
                                    shadow = cueShadow
                                ),
                                color = cueTextColor,
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("docked_subtitle_text")
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        }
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

        // Subtitle Position (Overlay inside video vs Below Video docked bar)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Subtitle Position",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SubtitlePosition.entries.forEach { pos ->
                    val selected = appearance.position == pos
                    FilterChip(
                        selected = selected,
                        onClick = { onAppearanceChange(appearance.copy(position = pos)) },
                        label = {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = pos.label,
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
                            .testTag("subtitle_position_${pos.key}")
                    )
                }
            }
            Text(
                text = "In landscape fullscreen, subtitles stay inside the video frame with bottom margin.",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.56f)
            )
        }

        // Bottom vertical offset / margin slider (0dp..48dp)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Vertical Offset (Overlay / Fullscreen)",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Text(
                    text = "${appearance.bottomOffsetDp} dp",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color(0xFF93C5FD)
                )
            }
            Slider(
                value = appearance.bottomOffsetDp.toFloat(),
                onValueChange = { value ->
                    onAppearanceChange(
                        appearance.copy(
                            bottomOffsetDp = value.roundToInt().coerceIn(0, SubtitleAppearance.MAX_BOTTOM_OFFSET_DP)
                        )
                    )
                },
                valueRange = 0f..SubtitleAppearance.MAX_BOTTOM_OFFSET_DP.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF93C5FD),
                    activeTrackColor = Color(0xFF93C5FD),
                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_bottom_offset_slider")
            )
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
