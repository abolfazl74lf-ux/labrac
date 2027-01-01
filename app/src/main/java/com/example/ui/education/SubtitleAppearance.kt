package com.example.ui.education

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import kotlin.math.roundToInt

/**
 * Edge rendering style options for lesson subtitles.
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
 * User-configurable appearance and draggable vertical position for LabRAC lesson subtitles.
 */
data class SubtitleAppearance(
    val textColorArgb: Int = DEFAULT_TEXT_COLOR,
    val bgColorArgb: Int = DEFAULT_BG_COLOR,
    val bgOpacityPercent: Int = DEFAULT_BG_OPACITY_PERCENT,
    val edgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.OUTLINE,
    val fontSizeScale: Float = DEFAULT_FONT_SIZE_SCALE,
    val subtitleYFraction: Float = DEFAULT_Y_FRACTION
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

        const val DEFAULT_FONT_SIZE_SCALE: Float = 1.0f
        const val MIN_FONT_SIZE_SCALE: Float = 0.8f
        const val MAX_FONT_SIZE_SCALE: Float = 1.4f

        const val DEFAULT_Y_FRACTION: Float = 0.86f
        const val MIN_Y_FRACTION: Float = 0.06f
        const val MAX_Y_FRACTION: Float = 0.92f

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
 * Always keeps Media3's built-in [SubtitleView] hidden and unpadded so [DraggableSubtitleOverlay]
 * is the single source of truth and never shrinks or duplicates video content.
 */
@OptIn(UnstableApi::class)
fun hideBuiltInSubtitleView(subtitleView: SubtitleView?) {
    subtitleView ?: return
    subtitleView.visibility = View.GONE
    subtitleView.setPadding(0, 0, 0, 0)
}

/**
 * Lightweight local persistence for subtitle appearance and draggable vertical position.
 */
object SubtitleAppearanceStore {
    private const val PREFS_NAME = "education_subtitle_prefs"
    private const val KEY_TEXT_COLOR = "text_color_argb"
    private const val KEY_BG_COLOR = "bg_color_argb"
    private const val KEY_BG_OPACITY = "bg_opacity_percent"
    private const val KEY_EDGE_STYLE = "edge_style"
    private const val KEY_FONT_SIZE_SCALE = "font_size_scale"
    private const val KEY_SUBTITLE_Y_FRACTION = "subtitle_y_fraction"

    fun load(context: Context): SubtitleAppearance {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return SubtitleAppearance(
            textColorArgb = prefs.getInt(KEY_TEXT_COLOR, SubtitleAppearance.DEFAULT_TEXT_COLOR),
            bgColorArgb = prefs.getInt(KEY_BG_COLOR, SubtitleAppearance.DEFAULT_BG_COLOR),
            bgOpacityPercent = prefs.getInt(KEY_BG_OPACITY, SubtitleAppearance.DEFAULT_BG_OPACITY_PERCENT)
                .coerceIn(0, 100),
            edgeStyle = SubtitleEdgeStyle.fromKey(prefs.getString(KEY_EDGE_STYLE, null)),
            fontSizeScale = prefs.getFloat(KEY_FONT_SIZE_SCALE, SubtitleAppearance.DEFAULT_FONT_SIZE_SCALE)
                .coerceIn(SubtitleAppearance.MIN_FONT_SIZE_SCALE, SubtitleAppearance.MAX_FONT_SIZE_SCALE),
            subtitleYFraction = prefs.getFloat(KEY_SUBTITLE_Y_FRACTION, SubtitleAppearance.DEFAULT_Y_FRACTION)
                .coerceIn(SubtitleAppearance.MIN_Y_FRACTION, SubtitleAppearance.MAX_Y_FRACTION)
        )
    }

    fun save(context: Context, appearance: SubtitleAppearance) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_TEXT_COLOR, appearance.textColorArgb)
            .putInt(KEY_BG_COLOR, appearance.bgColorArgb)
            .putInt(KEY_BG_OPACITY, appearance.bgOpacityPercent.coerceIn(0, 100))
            .putString(KEY_EDGE_STYLE, appearance.edgeStyle.key)
            .putFloat(
                KEY_FONT_SIZE_SCALE,
                appearance.fontSizeScale.coerceIn(
                    SubtitleAppearance.MIN_FONT_SIZE_SCALE,
                    SubtitleAppearance.MAX_FONT_SIZE_SCALE
                )
            )
            .putFloat(
                KEY_SUBTITLE_Y_FRACTION,
                appearance.subtitleYFraction.coerceIn(
                    SubtitleAppearance.MIN_Y_FRACTION,
                    SubtitleAppearance.MAX_Y_FRACTION
                )
            )
            .apply()
    }
}

/**
 * Finger-draggable Compose subtitle overlay placed directly on top of the full-size `PlayerView`.
 *
 * - Touches **outside** the subtitle pill pass through cleanly to `PlayerView`.
 * - Vertical drag repositions the cue smoothly between [SubtitleAppearance.MIN_Y_FRACTION] and
 *   [SubtitleAppearance.MAX_Y_FRACTION] without pausing playback or shrinking the video frame.
 * - Double-tapping the subtitle pill resets it smoothly back to [SubtitleAppearance.DEFAULT_Y_FRACTION].
 */
@Composable
fun DraggableSubtitleOverlay(
    cueText: String,
    isRtl: Boolean,
    appearance: SubtitleAppearance,
    onYFractionChange: (Float) -> Unit,
    onYFractionCommit: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (cueText.isBlank()) return

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(appearance.subtitleYFraction) }
    var subtitleHeightPx by remember { mutableFloatStateOf(0f) }

    val currentOnYFractionChange by rememberUpdatedState(onYFractionChange)
    val currentOnYFractionCommit by rememberUpdatedState(onYFractionCommit)
    val latestSavedFraction by rememberUpdatedState(appearance.subtitleYFraction)

    val animatedFraction by animateFloatAsState(
        targetValue = appearance.subtitleYFraction.coerceIn(
            SubtitleAppearance.MIN_Y_FRACTION,
            SubtitleAppearance.MAX_Y_FRACTION
        ),
        animationSpec = tween(durationMillis = if (isDragging) 0 else 220),
        label = "draggable_subtitle_y"
    )

    BoxWithConstraints(
        modifier = modifier.testTag("draggable_subtitle_container")
    ) {
        val containerHeightPx = constraints.maxHeight.toFloat()
        val currentContainerHeightPx by rememberUpdatedState(containerHeightPx)

        val effectiveFraction = (if (isDragging) dragFraction else animatedFraction)
            .coerceIn(SubtitleAppearance.MIN_Y_FRACTION, SubtitleAppearance.MAX_Y_FRACTION)

        val maxTopPx = (containerHeightPx - subtitleHeightPx).coerceAtLeast(0f)
        val topPx = (containerHeightPx * effectiveFraction - subtitleHeightPx / 2f)
            .coerceIn(0f, maxTopPx)

        val baseFontSizeSp = (maxHeight.value * SubtitleAppearance.DEFAULT_FRACTIONAL_TEXT_SIZE)
            .coerceIn(13f, 22f)
        val fontSizeSp = (baseFontSizeSp * appearance.fontSizeScale).coerceIn(11f, 30f)
        val lineHeightSp = fontSizeSp * 1.36f

        val rawBg = Color(appearance.computedBgArgb)
        val bgColor = if (isDragging) {
            Color(appearance.bgColorArgb).copy(alpha = (rawBg.alpha + 0.18f).coerceIn(0.32f, 0.90f))
        } else {
            rawBg
        }
        val textColor = Color(appearance.textColorArgb)
        val dropShadow = if (appearance.edgeStyle == SubtitleEdgeStyle.DROP_SHADOW) {
            Shadow(
                color = Color(SubtitleAppearance.SHADOW_EDGE_COLOR),
                offset = Offset(2f, 2f),
                blurRadius = 4f
            )
        } else {
            null
        }

        val textStyle = MaterialTheme.typography.bodyMedium.copy(
            fontSize = fontSizeSp.sp,
            lineHeight = lineHeightSp.sp,
            fontWeight = FontWeight.Medium,
            textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr,
            shadow = dropShadow
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, topPx.roundToInt()) }
                .padding(horizontal = 16.dp)
                .onSizeChanged { subtitleHeightPx = it.height.toFloat() }
                .clip(RoundedCornerShape(8.dp))
                .background(bgColor)
                .then(
                    if (isDragging) {
                        Modifier.border(
                            width = 1.dp,
                            color = Color(0xFF93C5FD).copy(alpha = 0.80f),
                            shape = RoundedCornerShape(8.dp)
                        )
                    } else {
                        Modifier
                    }
                )
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            dragFraction = SubtitleAppearance.DEFAULT_Y_FRACTION
                            currentOnYFractionChange(SubtitleAppearance.DEFAULT_Y_FRACTION)
                            currentOnYFractionCommit(SubtitleAppearance.DEFAULT_Y_FRACTION)
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            dragFraction = latestSavedFraction
                        },
                        onDragEnd = {
                            isDragging = false
                            currentOnYFractionCommit(dragFraction)
                        },
                        onDragCancel = {
                            isDragging = false
                            currentOnYFractionCommit(dragFraction)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val h = currentContainerHeightPx
                            if (h > 0f) {
                                val next = (dragFraction + dragAmount.y / h).coerceIn(
                                    SubtitleAppearance.MIN_Y_FRACTION,
                                    SubtitleAppearance.MAX_Y_FRACTION
                                )
                                dragFraction = next
                                currentOnYFractionChange(next)
                            }
                        }
                    )
                }
                .padding(
                    horizontal = 12.dp,
                    vertical = if (isDragging) 6.dp else 4.dp
                )
                .testTag("draggable_subtitle_pill")
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedVisibility(
                    visible = isDragging,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(150))
                ) {
                    // Subtle ≡ handle visible only while dragging
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        repeat(2) {
                            Box(
                                modifier = Modifier
                                    .width(22.dp)
                                    .height(2.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(Color.White.copy(alpha = 0.72f))
                            )
                        }
                    }
                }

                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    if (appearance.edgeStyle == SubtitleEdgeStyle.OUTLINE) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = cueText,
                                style = textStyle.copy(
                                    drawStyle = Stroke(
                                        width = (fontSizeSp * 0.22f).coerceIn(2.5f, 5.5f),
                                        join = StrokeJoin.Round
                                    )
                                ),
                                color = Color(SubtitleAppearance.OUTLINE_EDGE_COLOR),
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = cueText,
                                style = textStyle,
                                color = textColor,
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("draggable_subtitle_text")
                            )
                        }
                    } else {
                        Text(
                            text = cueText,
                            style = textStyle,
                            color = textColor,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("draggable_subtitle_text")
                        )
                    }
                }
            }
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
    onResetPosition: () -> Unit,
    onReset: () -> Unit
) {
    val opacityLabel = if (appearance.bgOpacityPercent == 0) {
        "0% (Transparent)"
    } else {
        "${appearance.bgOpacityPercent}%"
    }
    val fontSizeLabel = "${(appearance.fontSizeScale * 100f).roundToInt()}%"
    val isDefaultPosition = kotlin.math.abs(appearance.subtitleYFraction - SubtitleAppearance.DEFAULT_Y_FRACTION) < 0.01f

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

        // Compact light slide-like preview strip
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
                        fontSize = (12f * appearance.fontSizeScale).coerceIn(10f, 17f).sp,
                        fontWeight = FontWeight.Medium,
                        shadow = previewShadow
                    ),
                    color = previewTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Drag-to-move tip + quick Reset Subtitle Position action
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Touch and drag the subtitle up or down during playback. Double-tap it to reset.",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f)
            )
            OutlinedButton(
                onClick = onResetPosition,
                enabled = !isDefaultPosition,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isDefaultPosition) Color.White.copy(alpha = 0.14f) else Color(0xFF93C5FD).copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("subtitle_reset_position_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.SwapVert,
                    contentDescription = null,
                    tint = if (isDefaultPosition) Color.White.copy(alpha = 0.35f) else Color(0xFF93C5FD),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isDefaultPosition) "Subtitle Position: Default" else "Reset Subtitle Position",
                    color = if (isDefaultPosition) Color.White.copy(alpha = 0.45f) else Color(0xFF93C5FD),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }

        // Font Size slider
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Font Size",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Text(
                    text = fontSizeLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color(0xFF93C5FD)
                )
            }
            Slider(
                value = appearance.fontSizeScale,
                onValueChange = { value ->
                    val snapped = ((value * 20f).roundToInt() / 20f).coerceIn(
                        SubtitleAppearance.MIN_FONT_SIZE_SCALE,
                        SubtitleAppearance.MAX_FONT_SIZE_SCALE
                    )
                    onAppearanceChange(appearance.copy(fontSizeScale = snapped))
                },
                valueRange = SubtitleAppearance.MIN_FONT_SIZE_SCALE..SubtitleAppearance.MAX_FONT_SIZE_SCALE,
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF93C5FD),
                    activeTrackColor = Color(0xFF93C5FD),
                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_font_size_slider")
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
