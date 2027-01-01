package com.example.ui.prelab.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.prelab.bridge.PreLabAssetBridge
import com.example.ui.prelab.data.ArrowStyle
import com.example.ui.prelab.data.PreLabElement
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Euclidean distance from [point] to an arrow shaft (straight segment or sampled quadratic Bezier).
 */
fun distanceToArrowWorld(point: Offset, arrow: PreLabElement.ArrowConnectorElement): Float {
    val start = Offset(arrow.startX, arrow.startY)
    val end = Offset(arrow.endX, arrow.endY)
    return if (arrow.arrowStyle == ArrowStyle.CURVED) {
        val (cx, cy) = arrow.resolvedControlPoint()
        val ctrl = Offset(cx, cy)
        val segments = 16
        var best = Float.POSITIVE_INFINITY
        var prev = start
        for (i in 1..segments) {
            val t = i.toFloat() / segments
            val inv = 1f - t
            val curr = Offset(
                inv * inv * start.x + 2f * inv * t * ctrl.x + t * t * end.x,
                inv * inv * start.y + 2f * inv * t * ctrl.y + t * t * end.y
            )
            val d = distancePointToSegment(point, prev, curr)
            if (d < best) best = d
            prev = curr
        }
        best
    } else {
        distancePointToSegment(point, start, end)
    }
}

private fun distancePointToSegment(p: Offset, a: Offset, b: Offset): Float {
    val abx = b.x - a.x
    val aby = b.y - a.y
    val lenSq = abx * abx + aby * aby
    if (lenSq <= 0.0001f) return hypot(p.x - a.x, p.y - a.y)
    val t = (((p.x - a.x) * abx + (p.y - a.y) * aby) / lenSq).coerceIn(0f, 1f)
    val projX = a.x + t * abx
    val projY = a.y + t * aby
    return hypot(p.x - projX, p.y - projY)
}

/**
 * Renders a single [PreLabElement.ArrowConnectorElement] (shaft + optional curve guide + micro-label)
 * as its own composable layer so it respects strict interleaved `zIndex` ordering with cards and diagrams.
 */
@Composable
fun PreLabSingleArrowVisual(
    arrow: PreLabElement.ArrowConnectorElement,
    isSelected: Boolean,
    originX: Float,
    originY: Float,
    basePxPerUnit: Float,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val s = basePxPerUnit
            val dashed = PathEffect.dashPathEffect(floatArrayOf(8f * s, 6f * s), 0f)
            val color = if (isSelected) PreLabColors.Purple else PreLabColors.SlateBody
            val startPx = Offset((arrow.startX - originX) * s, (arrow.startY - originY) * s)
            val endPx = Offset((arrow.endX - originX) * s, (arrow.endY - originY) * s)
            val ctrlPx = if (arrow.arrowStyle == ArrowStyle.CURVED) {
                val (cx, cy) = arrow.resolvedControlPoint()
                Offset((cx - originX) * s, (cy - originY) * s)
            } else {
                null
            }

            if (isSelected && ctrlPx != null) {
                drawLine(
                    color = PreLabColors.Purple.copy(alpha = 0.35f),
                    start = startPx,
                    end = ctrlPx,
                    strokeWidth = 1.5f * s,
                    pathEffect = dashed
                )
                drawLine(
                    color = PreLabColors.Purple.copy(alpha = 0.35f),
                    start = ctrlPx,
                    end = endPx,
                    strokeWidth = 1.5f * s,
                    pathEffect = dashed
                )
            }

            drawVectorArrow(
                start = startPx,
                end = endPx,
                control = ctrlPx,
                color = color,
                strokeWidth = if (isSelected) 3.4f * s else 2.4f * s,
                headLength = 13f * s
            )
        }

        PreLabArrowMicroLabel(
            arrow = arrow,
            isSelected = isSelected,
            originX = originX,
            originY = originY,
            basePxPerUnit = basePxPerUnit
        )
    }
}

/**
 * Draws the live in-progress arrow drag preview strictly above all placed elements.
 */
@Composable
fun PreLabPreviewArrowLayer(
    previewStart: Offset?,
    previewEnd: Offset?,
    originX: Float,
    originY: Float,
    basePxPerUnit: Float,
    modifier: Modifier = Modifier
) {
    if (previewStart == null || previewEnd == null) return
    Canvas(modifier = modifier) {
        val s = basePxPerUnit
        drawVectorArrow(
            start = Offset((previewStart.x - originX) * s, (previewStart.y - originY) * s),
            end = Offset((previewEnd.x - originX) * s, (previewEnd.y - originY) * s),
            control = null,
            color = PreLabColors.Purple.copy(alpha = 0.85f),
            strokeWidth = 3f * s,
            headLength = 13f * s
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawVectorArrow(
    start: Offset,
    end: Offset,
    control: Offset?,
    color: Color,
    strokeWidth: Float,
    headLength: Float
) {
    val endAngle: Double
    if (control != null) {
        val path = Path().apply {
            moveTo(start.x, start.y)
            quadraticTo(control.x, control.y, end.x, end.y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        endAngle = atan2((end.y - control.y).toDouble(), (end.x - control.x).toDouble())
    } else {
        drawLine(
            color = color,
            start = start,
            end = end,
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
        endAngle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
    }

    val headAngle = Math.PI / 6.0
    val p1 = Offset(
        (end.x - headLength * cos(endAngle - headAngle)).toFloat(),
        (end.y - headLength * sin(endAngle - headAngle)).toFloat()
    )
    val p2 = Offset(
        (end.x - headLength * cos(endAngle + headAngle)).toFloat(),
        (end.y - headLength * sin(endAngle + headAngle)).toFloat()
    )
    val headPath = Path().apply {
        moveTo(end.x, end.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        close()
    }
    drawPath(headPath, color = color)
}

/**
 * Compact optional micro-label positioned perpendicular to the arrow shaft midpoint.
 * Renders NOTHING when [arrow.label] is blank.
 */
@Composable
fun PreLabArrowMicroLabel(
    arrow: PreLabElement.ArrowConnectorElement,
    isSelected: Boolean,
    originX: Float,
    originY: Float,
    basePxPerUnit: Float
) {
    if (arrow.label.isBlank()) return
    val (mx, my) = arrow.shaftMidpoint()
    val (nx, ny) = arrow.labelNormal()
    val labelOffsetWorld = 20f
    val anchorX = ((mx + nx * labelOffsetWorld) - originX) * basePxPerUnit
    val anchorY = ((my + ny * labelOffsetWorld) - originY) * basePxPerUnit

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (anchorX - 64f * basePxPerUnit).roundToInt(),
                    y = (anchorY - 12f * basePxPerUnit).roundToInt()
                )
            }
            .width(128.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (isSelected) PreLabColors.PurpleSoft.copy(alpha = 0.94f)
            else PreLabColors.PaperWhite.copy(alpha = 0.88f),
            border = BorderStroke(
                width = if (isSelected) 1.dp else 0.75.dp,
                color = if (isSelected) PreLabColors.PurpleBorder else PreLabColors.BorderLight
            )
        ) {
            Text(
                text = arrow.label,
                style = LocalTextStyle.current.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isSelected) PreLabColors.Purple else PreLabColors.SlateDark,
                    textAlign = TextAlign.Center,
                    textDirection = TextDirection.Content
                ),
                maxLines = 2,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Pure visual wrapper for any non-arrow element inside the world-space layer.
 * Cards tightly hug their real content (`wrapContentHeight()`) so selection borders never leave dead gaps.
 * Gesture handling lives on the unmoving viewport layer to prevent offset-feedback drag bugs.
 */
@Composable
fun PreLabElementVisual(
    element: PreLabElement,
    isSelected: Boolean,
    canvasScale: Float,
    originX: Float,
    originY: Float,
    basePxPerUnit: Float,
    isExport: Boolean = false,
    onMeasuredWorldSize: (Float, Float) -> Unit = { _, _ -> }
) {
    val leftPx = ((element.x - originX) * basePxPerUnit).roundToInt()
    val topPx = ((element.y - originY) * basePxPerUnit).roundToInt()
    val targetWidthWorld = when (element) {
        is PreLabElement.ReagentTableElement -> element.effectiveWidth()
        else -> element.width
    }
    val widthDp = targetWidthWorld.dp
    val isFixed2D = element is PreLabElement.ImageElement
    val cornerRadiusDp = when (element) {
        is PreLabElement.StepCardElement -> 12.dp
        is PreLabElement.ReagentTableElement -> 8.dp
        else -> 10.dp
    }
    // Keep stroke sleek and ~1.5.dp equivalent on screen even when zoomed out
    val selectionStrokeDp = (1.5f / canvasScale.coerceAtLeast(0.35f)).coerceIn(1.5f, 3.6f).dp

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, topPx) }
            .width(widthDp)
            .then(
                if (isFixed2D) {
                    Modifier.height(element.height.dp)
                } else {
                    Modifier.wrapContentHeight(unbounded = true, align = Alignment.Top)
                }
            )
            .graphicsLayer { rotationZ = element.rotation }
            .onGloballyPositioned { coords ->
                val measuredWorldW = coords.size.width / basePxPerUnit
                val measuredWorldH = coords.size.height / basePxPerUnit
                if (measuredWorldW > 0f && measuredWorldH > 0f) {
                    onMeasuredWorldSize(measuredWorldW, measuredWorldH)
                }
            }
    ) {
        when (element) {
            is PreLabElement.TextBoxElement -> PreLabTextBoxContent(element)
            is PreLabElement.StepCardElement -> PreLabStepCardContent(element)
            is PreLabElement.ImageElement -> PreLabImageContent(element, isExport = isExport)
            is PreLabElement.ReagentTableElement -> PreLabReagentTableContent(element)
            is PreLabElement.SafetyBadgeElement -> PreLabSafetyCardContent(element)
            is PreLabElement.ArrowConnectorElement -> Unit
        }

        // Tight form-fitting selection stroke drawn directly onto the card's actual rendered bounds
        if (isSelected && !isExport && element !is PreLabElement.ArrowConnectorElement) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(
                        width = selectionStrokeDp,
                        color = PreLabColors.Purple,
                        shape = RoundedCornerShape(cornerRadiusDp)
                    )
            )
        }
    }
}

@Composable
private fun PreLabTextBoxContent(element: PreLabElement.TextBoxElement) {
    val isTransparent = element.isTransparent || Color(element.backgroundColor).alpha == 0f
    val bgColor = if (isTransparent) Color.Transparent else Color(element.backgroundColor)
    val borderStroke = if (element.showBorder) {
        BorderStroke(1.25.dp, Color(element.borderColor))
    } else {
        null
    }
    val textColor = if (!isTransparent && bgColor.alpha > 0.5f && bgColor.luminance() < 0.35f) {
        PreLabColors.PaperWhite
    } else {
        PreLabColors.SlateDark
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight(),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = borderStroke,
        shadowElevation = if (isTransparent) 0.dp else 1.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = if (element.isBold && element.width >= 600f) Alignment.CenterStart else Alignment.TopStart
        ) {
            Text(
                text = element.text.ifBlank { " " },
                style = LocalTextStyle.current.copy(
                    color = textColor,
                    fontWeight = if (element.isBold) FontWeight.Bold else FontWeight.Normal,
                    fontSize = element.fontSizeSp.sp,
                    lineHeight = (element.fontSizeSp * 1.42f).sp,
                    textDirection = TextDirection.Content
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PreLabStepCardContent(element: PreLabElement.StepCardElement) {
    val isTransparent = element.isTransparent || Color(element.backgroundColor).alpha == 0f
    val bgCol = when {
        isTransparent -> Color.Transparent
        element.isChecked && element.backgroundColor == 0xFFFFFFFFL -> PreLabColors.EmeraldSoft
        else -> Color(element.backgroundColor)
    }
    val borderCol = if (element.isChecked) PreLabColors.Emerald else Color(element.borderColor)
    val borderStroke = if (element.showBorder) BorderStroke(1.5.dp, borderCol) else null

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight(),
        shape = RoundedCornerShape(12.dp),
        color = bgCol,
        border = borderStroke,
        shadowElevation = if (isTransparent) 0.dp else 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(
                            if (element.isChecked) PreLabColors.Emerald else PreLabColors.Purple,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (element.isChecked) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Completed",
                            tint = PreLabColors.PaperWhite,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = element.stepNumber.toString(),
                            color = PreLabColors.PaperWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = element.title,
                    style = LocalTextStyle.current.copy(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = PreLabColors.SlateDark,
                        textDirection = TextDirection.Content
                    ),
                    modifier = Modifier.weight(1f)
                )
                element.durationHint?.takeIf { it.isNotBlank() }?.let { hint ->
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = if (isTransparent) Color.White.copy(alpha = 0.72f) else PreLabColors.SurfaceSubtle,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(0.75.dp, PreLabColors.BorderSubtle)
                    ) {
                        Text(
                            text = hint,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PreLabColors.SlateMuted,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            maxLines = 1
                        )
                    }
                }
            }
            if (element.details.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = element.details,
                    style = LocalTextStyle.current.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 17.5.sp,
                        color = PreLabColors.SlateBody,
                        textDirection = TextDirection.Content
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PreLabImageContent(
    element: PreLabElement.ImageElement,
    isExport: Boolean = false
) {
    val context = LocalContext.current
    val bitmap = remember(element.localFilePath, isExport) {
        if (PreLabAssetBridge.isSafePreLabAssetPath(context, element.localFilePath)) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(element.localFilePath, bounds)
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                val sample = when {
                    isExport && maxSide > 2048 -> 2
                    isExport -> 1
                    maxSide > 1600 -> 2
                    else -> 1
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(element.localFilePath, opts)?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }
    val isTransparent = element.isTransparent || Color(element.backgroundColor).alpha == 0f
    val bgColor = if (isTransparent) Color.Transparent else Color(element.backgroundColor)
    val borderStroke = if (element.showBorder) BorderStroke(1.dp, Color(element.borderColor)) else null

    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = borderStroke,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(if (isTransparent && !element.showBorder) 2.dp else 6.dp),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = element.caption ?: element.sourceType.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(6.dp))
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Outlined.BrokenImage,
                            contentDescription = "Missing image",
                            tint = PreLabColors.SlateMuted,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = element.sourceType.name,
                            fontSize = 11.sp,
                            color = PreLabColors.SlateMuted
                        )
                    }
                }
            }
            element.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                Text(
                    text = caption,
                    style = LocalTextStyle.current.copy(
                        fontSize = 11.sp,
                        color = PreLabColors.SlateMuted,
                        textAlign = TextAlign.Center,
                        textDirection = TextDirection.Content
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun PreLabReagentTableContent(element: PreLabElement.ReagentTableElement) {
    val cols = element.safeColumns
    val rows = element.normalizedRows()
    val isTransparent = element.isTransparent || Color(element.backgroundColor).alpha == 0f
    val bodyBg = if (isTransparent) Color.Transparent else Color(element.backgroundColor)
    val isHeaderTransparent = element.isHeaderTransparent || Color(element.headerColorHex).alpha == 0f
    val headerBg = if (isHeaderTransparent) Color.Transparent else Color(element.headerColorHex)
    val headerTextColor = if (!isHeaderTransparent && headerBg.luminance() < 0.48f) {
        PreLabColors.PaperWhite
    } else {
        PreLabColors.SlateDark
    }
    val borderStroke = if (element.showBorder) BorderStroke(1.dp, Color(element.borderColor)) else null
    val dividerColor = if (isTransparent) {
        PreLabColors.BorderLight.copy(alpha = 0.72f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }
    val zebraTint = Color.Black.copy(alpha = 0.032f)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight(),
        shape = RoundedCornerShape(8.dp),
        color = bodyBg,
        border = borderStroke,
        shadowElevation = if (isTransparent) 0.dp else 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                cols.forEachIndexed { colIdx, colTitle ->
                    TableCell(
                        text = colTitle,
                        weight = if (colIdx == 0) 1.35f else 1f,
                        color = headerTextColor,
                        bold = true
                    )
                }
            }
            if (isHeaderTransparent) {
                HorizontalDivider(
                    thickness = 1.25.dp,
                    color = PreLabColors.SlateDark.copy(alpha = 0.45f)
                )
            }
            rows.forEachIndexed { idx, row ->
                if (idx > 0) {
                    HorizontalDivider(thickness = 0.75.dp, color = dividerColor)
                }
                val rowBg = when {
                    isTransparent -> Color.Transparent
                    idx % 2 == 1 -> zebraTint
                    else -> Color.Transparent
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(rowBg)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    row.forEachIndexed { colIdx, cellValue ->
                        TableCell(
                            text = cellValue,
                            weight = if (colIdx == 0) 1.35f else 1f,
                            color = if (colIdx == 0) PreLabColors.SlateDark else PreLabColors.SlateBody,
                            bold = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TableCell(
    text: String,
    weight: Float,
    color: Color,
    bold: Boolean
) {
    Text(
        text = text.ifEmpty { " " },
        style = LocalTextStyle.current.copy(
            fontSize = if (bold) 11.5.sp else 11.sp,
            lineHeight = 14.5.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = color,
            textDirection = TextDirection.Content
        ),
        modifier = Modifier
            .weight(weight)
            .padding(end = 6.dp)
    )
}

/**
 * Unclipped Safety Precaution Card:
 * colored top header strip with warning icon + full hazard title,
 * styled body underneath showing full unclipped editable precaution note.
 */
@Composable
private fun PreLabSafetyCardContent(element: PreLabElement.SafetyBadgeElement) {
    val headerColor = Color(element.badgeType.colorHex)
    val headerTextColor = Color(element.badgeType.textColorHex)
    val noteText = element.resolvedNote
    val isTransparent = element.isTransparent || Color(element.backgroundColor).alpha == 0f
    val bodyBg = if (isTransparent) Color.Transparent else Color(element.backgroundColor)
    val borderStroke = if (element.showBorder) {
        BorderStroke(1.5.dp, Color(element.borderColor).copy(alpha = 0.88f))
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight(),
        shape = RoundedCornerShape(10.dp),
        color = bodyBg,
        border = borderStroke,
        shadowElevation = if (isTransparent) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = headerTextColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = element.badgeType.displayLabel,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = headerTextColor,
                    modifier = Modifier.weight(1f)
                )
            }
            if (noteText.isNotBlank()) {
                Text(
                    text = noteText,
                    style = LocalTextStyle.current.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.5.sp,
                        color = PreLabColors.SlateBody,
                        textDirection = TextDirection.Content
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                )
            }
        }
    }
}

/**
 * Zoom-aware screen-space selection controls (Edit / Delete / Resize & Arrow handles)
 * anchored cleanly on the exact tight corners of the rendered card.
 * Visual circle sizes scale gently down at 35%–50% zoom so they never overpower small cards.
 */
@Composable
fun PreLabSelectionOverlay(
    selectedElement: PreLabElement?,
    measuredWorldWidth: Float?,
    measuredWorldHeight: Float?,
    effectiveScale: Float,
    basePxPerUnit: Float,
    canvasPanX: Float,
    canvasPanY: Float,
    onEdit: (PreLabElement) -> Unit,
    onDelete: (String) -> Unit
) {
    if (selectedElement == null) return
    val density = LocalDensity.current
    val chromeScale = (effectiveScale / basePxPerUnit.coerceAtLeast(0.01f)).coerceIn(0.60f, 1.0f)

    val actionVisualDp = (26f * chromeScale).dp
    val actionIconDp = (13.5f * chromeScale).dp
    val actionBorderDp = (1.35f * chromeScale).dp
    val resizeVisualDp = (24f * chromeScale).dp
    val resizeIconDp = (12.5f * chromeScale).dp
    val handleVisualDp = (22f * chromeScale).dp

    fun toScreenX(wx: Float): Float = canvasPanX + wx * effectiveScale
    fun toScreenY(wy: Float): Float = canvasPanY + wy * effectiveScale

    if (selectedElement is PreLabElement.ArrowConnectorElement) {
        val sx = toScreenX(selectedElement.startX)
        val sy = toScreenY(selectedElement.startY)
        val ex = toScreenX(selectedElement.endX)
        val ey = toScreenY(selectedElement.endY)
        val handleHalfPx = with(density) { handleVisualDp.toPx() / 2f }
        val actionBtnHalfPx = with(density) { 24.dp.toPx() }
        val offsetPx = with(density) { (28f * chromeScale).dp.toPx() }
        val gapPx = with(density) { (36f * chromeScale).dp.toPx() }

        // Start handle (hollow ring)
        Box(
            modifier = Modifier
                .offset { IntOffset((sx - handleHalfPx).roundToInt(), (sy - handleHalfPx).roundToInt()) }
                .size(handleVisualDp)
                .background(PreLabColors.PaperWhite, CircleShape)
                .border((2.2f * chromeScale).dp, PreLabColors.Purple, CircleShape)
        )

        // End handle (filled dot)
        Box(
            modifier = Modifier
                .offset { IntOffset((ex - handleHalfPx).roundToInt(), (ey - handleHalfPx).roundToInt()) }
                .size(handleVisualDp)
                .background(PreLabColors.Purple, CircleShape)
                .border((2.2f * chromeScale).dp, PreLabColors.PaperWhite, CircleShape)
        )

        // Optional Curve handle (only for CURVED arrows)
        if (selectedElement.arrowStyle == ArrowStyle.CURVED) {
            val (cx, cy) = selectedElement.resolvedControlPoint()
            val ctrlScreenX = toScreenX(cx)
            val ctrlScreenY = toScreenY(cy)
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (ctrlScreenX - handleHalfPx).roundToInt(),
                            (ctrlScreenY - handleHalfPx).roundToInt()
                        )
                    }
                    .size(handleVisualDp)
                    .background(PreLabColors.PurpleSoft, CircleShape)
                    .border((1.8f * chromeScale).dp, PreLabColors.PurpleAccent, CircleShape)
            )
        }

        // Offset Edit / Delete buttons on the opposite side of the micro-label
        val (mx, my) = selectedElement.shaftMidpoint()
        val (nx, ny) = selectedElement.labelNormal()
        val btnCenterX = toScreenX(mx) - nx * offsetPx
        val btnCenterY = toScreenY(my) - ny * offsetPx

        ScreenSpaceMiniAction(
            icon = Icons.Outlined.Edit,
            contentDesc = "Edit arrow",
            tint = PreLabColors.Purple,
            visualSizeDp = actionVisualDp,
            iconSizeDp = actionIconDp,
            borderWidthDp = actionBorderDp,
            modifier = Modifier.offset {
                IntOffset(
                    (btnCenterX - gapPx / 2f - actionBtnHalfPx).roundToInt(),
                    (btnCenterY - actionBtnHalfPx).roundToInt()
                )
            },
            onClick = { onEdit(selectedElement) }
        )
        ScreenSpaceMiniAction(
            icon = Icons.Outlined.Close,
            contentDesc = "Delete arrow",
            tint = PreLabColors.Danger,
            visualSizeDp = actionVisualDp,
            iconSizeDp = actionIconDp,
            borderWidthDp = actionBorderDp,
            modifier = Modifier.offset {
                IntOffset(
                    (btnCenterX + gapPx / 2f - actionBtnHalfPx).roundToInt(),
                    (btnCenterY - actionBtnHalfPx).roundToInt()
                )
            },
            onClick = { onDelete(selectedElement.id) }
        )
    } else {
        val left = toScreenX(selectedElement.x)
        val top = toScreenY(selectedElement.y)
        val effW = measuredWorldWidth ?: when (selectedElement) {
            is PreLabElement.ReagentTableElement -> selectedElement.effectiveWidth()
            else -> selectedElement.width
        }
        val effH = measuredWorldHeight ?: selectedElement.height
        val widthPx = effW * effectiveScale
        val heightPx = effH * effectiveScale
        val actionBtnHalfPx = with(density) { 24.dp.toPx() }
        val resizeHalfPx = with(density) { resizeVisualDp.toPx() / 2f }
        val cornerOutPx = with(density) { (2f * chromeScale).dp.toPx() }

        // Top-left Edit button anchored tightly on the top-left corner
        ScreenSpaceMiniAction(
            icon = Icons.Outlined.Edit,
            contentDesc = "Edit element",
            tint = PreLabColors.Purple,
            visualSizeDp = actionVisualDp,
            iconSizeDp = actionIconDp,
            borderWidthDp = actionBorderDp,
            modifier = Modifier.offset {
                IntOffset(
                    (left - cornerOutPx - actionBtnHalfPx).roundToInt(),
                    (top - cornerOutPx - actionBtnHalfPx).roundToInt()
                )
            },
            onClick = { onEdit(selectedElement) }
        )

        // Top-right Delete button anchored tightly on the top-right corner
        ScreenSpaceMiniAction(
            icon = Icons.Outlined.Close,
            contentDesc = "Delete element",
            tint = PreLabColors.Danger,
            visualSizeDp = actionVisualDp,
            iconSizeDp = actionIconDp,
            borderWidthDp = actionBorderDp,
            modifier = Modifier.offset {
                IntOffset(
                    (left + widthPx + cornerOutPx - actionBtnHalfPx).roundToInt(),
                    (top - cornerOutPx - actionBtnHalfPx).roundToInt()
                )
            },
            onClick = { onDelete(selectedElement.id) }
        )

        // Bottom-right Resize handle anchored tightly on the actual rendered bottom-right corner
        val isTwoDimensional = selectedElement is PreLabElement.ImageElement
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (left + widthPx + cornerOutPx - resizeHalfPx).roundToInt(),
                        (top + heightPx + cornerOutPx - resizeHalfPx).roundToInt()
                    )
                }
                .size(resizeVisualDp)
                .background(PreLabColors.Purple, CircleShape)
                .border((1.75f * chromeScale).dp, PreLabColors.PaperWhite, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isTwoDimensional) Icons.Outlined.OpenInFull else Icons.Outlined.SwapHoriz,
                contentDescription = if (isTwoDimensional) "Resize diagram" else "Resize width",
                tint = PreLabColors.PaperWhite,
                modifier = Modifier.size(resizeIconDp)
            )
        }
    }
}

@Composable
private fun ScreenSpaceMiniAction(
    icon: ImageVector,
    contentDesc: String,
    tint: Color,
    visualSizeDp: androidx.compose.ui.unit.Dp,
    iconSizeDp: androidx.compose.ui.unit.Dp,
    borderWidthDp: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = contentDesc }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(visualSizeDp),
            shape = CircleShape,
            color = PreLabColors.PaperWhite,
            border = BorderStroke(borderWidthDp, tint.copy(alpha = 0.88f)),
            shadowElevation = 3.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(iconSizeDp)
                )
            }
        }
    }
}

/**
 * Floating contextual Arrange bar shown when any element or arrow is selected.
 * Keeps `Layers` (Bring to Front / Forward / Backward / Send to Back) plus Edit/Delete
 * accessible at any zoom level without crowding small cards.
 */
@Composable
fun PreLabArrangeContextBar(
    selectedElement: PreLabElement,
    canBringForward: Boolean,
    canSendBackward: Boolean,
    onBringToFront: () -> Unit,
    onBringForward: () -> Unit,
    onSendBackward: () -> Unit,
    onSendToBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val label = when (selectedElement) {
        is PreLabElement.StepCardElement -> "Step ${selectedElement.stepNumber}"
        is PreLabElement.TextBoxElement -> "Text"
        is PreLabElement.ImageElement -> "Diagram"
        is PreLabElement.ReagentTableElement -> "Table"
        is PreLabElement.SafetyBadgeElement -> selectedElement.badgeType.displayLabel
        is PreLabElement.ArrowConnectorElement -> "Arrow"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = PreLabColors.PaperWhite.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, PreLabColors.PurpleBorder),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = PreLabColors.Purple,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(PreLabColors.BorderSubtle)
            )
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("arrange_layers_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = "Arrange layers",
                        tint = PreLabColors.SlateDark,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = PreLabColors.PaperWhite
                ) {
                    DropdownMenuItem(
                        text = { Text("Bring to Front", fontWeight = FontWeight.Medium) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.FlipToFront,
                                contentDescription = null,
                                tint = if (canBringForward) PreLabColors.Purple else PreLabColors.SlateMuted.copy(alpha = 0.4f)
                            )
                        },
                        enabled = canBringForward,
                        onClick = {
                            menuExpanded = false
                            onBringToFront()
                        },
                        modifier = Modifier.testTag("arrange_bring_to_front")
                    )
                    DropdownMenuItem(
                        text = { Text("Bring Forward", fontWeight = FontWeight.Medium) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.ArrowUpward,
                                contentDescription = null,
                                tint = if (canBringForward) PreLabColors.SlateDark else PreLabColors.SlateMuted.copy(alpha = 0.4f)
                            )
                        },
                        enabled = canBringForward,
                        onClick = {
                            menuExpanded = false
                            onBringForward()
                        },
                        modifier = Modifier.testTag("arrange_bring_forward")
                    )
                    DropdownMenuItem(
                        text = { Text("Send Backward", fontWeight = FontWeight.Medium) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.ArrowDownward,
                                contentDescription = null,
                                tint = if (canSendBackward) PreLabColors.SlateDark else PreLabColors.SlateMuted.copy(alpha = 0.4f)
                            )
                        },
                        enabled = canSendBackward,
                        onClick = {
                            menuExpanded = false
                            onSendBackward()
                        },
                        modifier = Modifier.testTag("arrange_send_backward")
                    )
                    DropdownMenuItem(
                        text = { Text("Send to Back", fontWeight = FontWeight.Medium) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.FlipToBack,
                                contentDescription = null,
                                tint = if (canSendBackward) PreLabColors.Purple else PreLabColors.SlateMuted.copy(alpha = 0.4f)
                            )
                        },
                        enabled = canSendBackward,
                        onClick = {
                            menuExpanded = false
                            onSendToBack()
                        },
                        modifier = Modifier.testTag("arrange_send_to_back")
                    )
                }
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("arrange_edit_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Edit selected item",
                    tint = PreLabColors.SlateDark,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("arrange_delete_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Delete selected item",
                    tint = PreLabColors.Danger,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * True 1:1 WYSIWYG export scene rendered using the EXACT same composables and strict `zIndex`
 * ordering as the live canvas, with zero selection chrome, optional grid, and optional bottom
 * watermark placed strictly outside the content bounding box.
 */
@Composable
fun PreLabExportScene(
    sheetTitle: String,
    elements: List<PreLabElement>,
    originX: Float,
    originY: Float,
    sceneWorldWidth: Float,
    sceneWorldHeight: Float,
    footerHeightWorld: Float,
    basePxPerUnit: Float,
    includeGrid: Boolean,
    includeFooter: Boolean,
    modifier: Modifier = Modifier
) {
    val totalWorldH = sceneWorldHeight + if (includeFooter) footerHeightWorld else 0f
    Box(
        modifier = modifier
            .size(width = sceneWorldWidth.dp, height = totalWorldH.dp)
            .background(PreLabColors.PaperWhite)
    ) {
        if (includeGrid) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stepPx = com.example.ui.prelab.data.PreLabCanvasDefaults.GRID_SIZE * basePxPerUnit
                val lineColor = PreLabColors.GridLine.copy(alpha = 0.72f)
                val firstX = ((-originX % com.example.ui.prelab.data.PreLabCanvasDefaults.GRID_SIZE) +
                    com.example.ui.prelab.data.PreLabCanvasDefaults.GRID_SIZE) %
                    com.example.ui.prelab.data.PreLabCanvasDefaults.GRID_SIZE
                var x = firstX * basePxPerUnit
                while (x <= size.width) {
                    drawLine(
                        color = lineColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = (1f * basePxPerUnit).coerceAtLeast(1f)
                    )
                    x += stepPx
                }
                val firstY = ((-originY % com.example.ui.prelab.data.PreLabCanvasDefaults.GRID_SIZE) +
                    com.example.ui.prelab.data.PreLabCanvasDefaults.GRID_SIZE) %
                    com.example.ui.prelab.data.PreLabCanvasDefaults.GRID_SIZE
                var y = firstY * basePxPerUnit
                while (y <= size.height) {
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = (1f * basePxPerUnit).coerceAtLeast(1f)
                    )
                    y += stepPx
                }
            }
        }

        // Strict ascending zIndex ordering across ALL cards, diagrams, tables, safety badges, AND arrows
        val ordered = remember(elements) {
            elements
                .withIndex()
                .sortedWith(compareBy<IndexedValue<PreLabElement>> { it.value.zIndex }.thenBy { it.index })
                .map { it.value }
        }
        ordered.forEach { element ->
            if (element is PreLabElement.ArrowConnectorElement) {
                PreLabSingleArrowVisual(
                    arrow = element,
                    isSelected = false,
                    originX = originX,
                    originY = originY,
                    basePxPerUnit = basePxPerUnit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                PreLabElementVisual(
                    element = element,
                    isSelected = false,
                    canvasScale = 1f,
                    originX = originX,
                    originY = originY,
                    basePxPerUnit = basePxPerUnit,
                    isExport = true
                )
            }
        }

        if (includeFooter) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(footerHeightWorld.dp)
                    .background(PreLabColors.PaperWhite)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "LabRAC Pre-Lab Sheet • ${sheetTitle.ifBlank { "Untitled" }}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = PreLabColors.SlateMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
