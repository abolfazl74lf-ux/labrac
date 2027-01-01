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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
 * Draws all [PreLabElement.ArrowConnectorElement] shafts in world coordinates (relative to [originX], [originY])
 * plus an optional live preview arrow during Arrow-Connect mode.
 */
@Composable
fun PreLabArrowCanvasLayer(
    arrows: List<PreLabElement.ArrowConnectorElement>,
    selectedElementId: String?,
    previewStart: Offset?,
    previewEnd: Offset?,
    originX: Float,
    originY: Float,
    basePxPerUnit: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val s = basePxPerUnit
        val dashed = PathEffect.dashPathEffect(floatArrayOf(8f * s, 6f * s), 0f)
        for (arrow in arrows) {
            val isSelected = arrow.id == selectedElementId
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

        if (previewStart != null && previewEnd != null) {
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
 * Gesture handling lives on the unmoving viewport layer to prevent offset-feedback drag bugs.
 */
@Composable
fun PreLabElementVisual(
    element: PreLabElement,
    originX: Float,
    originY: Float,
    basePxPerUnit: Float,
    onMeasuredWorldHeight: (Float) -> Unit
) {
    val leftPx = ((element.x - originX) * basePxPerUnit).roundToInt()
    val topPx = ((element.y - originY) * basePxPerUnit).roundToInt()
    val widthDp = element.width.dp
    val minHeightDp = element.height.dp
    val autoGrowHeight = element is PreLabElement.TextBoxElement ||
        element is PreLabElement.SafetyBadgeElement ||
        element is PreLabElement.StepCardElement

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, topPx) }
            .width(widthDp)
            .then(
                if (autoGrowHeight) {
                    Modifier
                        .heightIn(min = minHeightDp)
                        .wrapContentHeight(unbounded = true, align = Alignment.Top)
                } else {
                    Modifier.height(minHeightDp)
                }
            )
            .graphicsLayer { rotationZ = element.rotation }
            .onGloballyPositioned { coords ->
                val measuredWorldH = coords.size.height / basePxPerUnit
                if (measuredWorldH > 0f) {
                    onMeasuredWorldHeight(measuredWorldH)
                }
            }
    ) {
        when (element) {
            is PreLabElement.TextBoxElement -> PreLabTextBoxContent(element)
            is PreLabElement.StepCardElement -> PreLabStepCardContent(element)
            is PreLabElement.ImageElement -> PreLabImageContent(element)
            is PreLabElement.ReagentTableElement -> PreLabReagentTableContent(element)
            is PreLabElement.SafetyBadgeElement -> PreLabSafetyCardContent(element)
            is PreLabElement.ArrowConnectorElement -> Unit
        }
    }
}

@Composable
private fun PreLabTextBoxContent(element: PreLabElement.TextBoxElement) {
    val bgColor = Color(element.backgroundColor)
    val borderColor = Color(element.borderColor)
    val textColor = if (bgColor.alpha > 0.5f && bgColor.luminance() < 0.35f) {
        PreLabColors.PaperWhite
    } else {
        PreLabColors.SlateDark
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = element.height.dp)
            .wrapContentHeight(),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(1.25.dp, borderColor),
        shadowElevation = 1.dp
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
    val borderCol = if (element.isChecked) PreLabColors.Emerald else PreLabColors.BorderLight
    val bgCol = if (element.isChecked) PreLabColors.EmeraldSoft else PreLabColors.PaperWhite

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = element.height.dp)
            .wrapContentHeight(),
        shape = RoundedCornerShape(12.dp),
        color = bgCol,
        border = BorderStroke(1.5.dp, borderCol),
        shadowElevation = 2.dp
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
                        color = PreLabColors.SurfaceSubtle,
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
private fun PreLabImageContent(element: PreLabElement.ImageElement) {
    val context = LocalContext.current
    val bitmap = remember(element.localFilePath) {
        if (PreLabAssetBridge.isSafePreLabAssetPath(context, element.localFilePath)) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeFile(element.localFilePath, opts)?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(10.dp),
        color = PreLabColors.SurfaceSubtle,
        border = BorderStroke(1.dp, PreLabColors.BorderSubtle)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(6.dp),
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
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(8.dp),
        color = PreLabColors.PaperWhite,
        border = BorderStroke(1.dp, PreLabColors.SlateMuted)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PreLabColors.SlateDark)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                TableCell("Reagent", 0.42f, PreLabColors.PaperWhite, true)
                TableCell("MW", 0.20f, PreLabColors.PaperWhite, true)
                TableCell("Amount", 0.22f, PreLabColors.PaperWhite, true)
                TableCell("Eq.", 0.16f, PreLabColors.PaperWhite, true)
            }
            element.rows.forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (idx % 2 == 0) PreLabColors.PaperWhite else PreLabColors.SurfaceSubtle)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    TableCell(row.name, 0.42f, PreLabColors.SlateDark, false)
                    TableCell(row.mw, 0.20f, PreLabColors.SlateBody, false)
                    TableCell(row.amount, 0.22f, PreLabColors.SlateBody, false)
                    TableCell(row.equiv, 0.16f, PreLabColors.SlateBody, false)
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
        text = text,
        style = LocalTextStyle.current.copy(
            fontSize = if (bold) 11.5.sp else 11.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = color,
            textDirection = TextDirection.Content
        ),
        modifier = Modifier.weight(weight)
    )
}

/**
 * Unclipped Safety Precaution Card:
 * colored top header strip with warning icon + full hazard title,
 * white body underneath showing full unclipped editable precaution note.
 */
@Composable
private fun PreLabSafetyCardContent(element: PreLabElement.SafetyBadgeElement) {
    val headerColor = Color(element.badgeType.colorHex)
    val headerTextColor = Color(element.badgeType.textColorHex)
    val noteText = element.resolvedNote

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (noteText.isNotBlank()) element.height.coerceAtLeast(88f).dp else 44.dp)
            .wrapContentHeight(),
        shape = RoundedCornerShape(10.dp),
        color = PreLabColors.PaperWhite,
        border = BorderStroke(1.5.dp, headerColor.copy(alpha = 0.85f)),
        shadowElevation = 2.dp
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
 * Constant-size screen-space selection chrome, resize/endpoint/curve handles,
 * and accessible 48.dp Edit / Delete buttons rendered above the unified gesture layer.
 */
@Composable
fun PreLabSelectionOverlay(
    selectedElement: PreLabElement?,
    measuredWorldHeight: Float?,
    effectiveScale: Float,
    canvasPanX: Float,
    canvasPanY: Float,
    onEdit: (PreLabElement) -> Unit,
    onDelete: (String) -> Unit
) {
    if (selectedElement == null) return
    val density = LocalDensity.current

    fun toScreenX(wx: Float): Float = canvasPanX + wx * effectiveScale
    fun toScreenY(wy: Float): Float = canvasPanY + wy * effectiveScale

    if (selectedElement is PreLabElement.ArrowConnectorElement) {
        val sx = toScreenX(selectedElement.startX)
        val sy = toScreenY(selectedElement.startY)
        val ex = toScreenX(selectedElement.endX)
        val ey = toScreenY(selectedElement.endY)
        val handleHalfPx = with(density) { 12.dp.toPx() }
        val actionBtnHalfPx = with(density) { 24.dp.toPx() }
        val offsetPx = with(density) { 30.dp.toPx() }
        val gapPx = with(density) { 38.dp.toPx() }

        // Start handle (hollow ring)
        Box(
            modifier = Modifier
                .offset { IntOffset((sx - handleHalfPx).roundToInt(), (sy - handleHalfPx).roundToInt()) }
                .size(24.dp)
                .background(PreLabColors.PaperWhite, CircleShape)
                .border(2.5.dp, PreLabColors.Purple, CircleShape)
        )

        // End handle (filled dot)
        Box(
            modifier = Modifier
                .offset { IntOffset((ex - handleHalfPx).roundToInt(), (ey - handleHalfPx).roundToInt()) }
                .size(24.dp)
                .background(PreLabColors.Purple, CircleShape)
                .border(2.5.dp, PreLabColors.PaperWhite, CircleShape)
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
                    .size(24.dp)
                    .background(PreLabColors.PurpleSoft, CircleShape)
                    .border(2.dp, PreLabColors.PurpleAccent, CircleShape)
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
        val widthPx = selectedElement.width * effectiveScale
        val effectiveHeight = maxOf(selectedElement.height, measuredWorldHeight ?: selectedElement.height)
        val heightPx = effectiveHeight * effectiveScale
        val padPx = with(density) { 4.dp.toPx() }
        val actionBtnHalfPx = with(density) { 24.dp.toPx() }
        val resizeHalfPx = with(density) { 14.dp.toPx() }

        // Purple bounding box
        Box(
            modifier = Modifier
                .offset { IntOffset((left - padPx).roundToInt(), (top - padPx).roundToInt()) }
                .size(
                    width = with(density) { ((widthPx + padPx * 2f).coerceAtLeast(1f)).toDp() },
                    height = with(density) { ((heightPx + padPx * 2f).coerceAtLeast(1f)).toDp() }
                )
                .border(2.dp, PreLabColors.Purple, RoundedCornerShape(10.dp))
        )

        // Top-left Edit button (48.dp touch target wrapping 30.dp circle)
        ScreenSpaceMiniAction(
            icon = Icons.Outlined.Edit,
            contentDesc = "Edit element",
            tint = PreLabColors.Purple,
            modifier = Modifier.offset {
                IntOffset(
                    (left - padPx - actionBtnHalfPx).roundToInt(),
                    (top - padPx - actionBtnHalfPx).roundToInt()
                )
            },
            onClick = { onEdit(selectedElement) }
        )

        // Top-right Delete button (48.dp touch target wrapping 30.dp circle)
        ScreenSpaceMiniAction(
            icon = Icons.Outlined.Close,
            contentDesc = "Delete element",
            tint = PreLabColors.Danger,
            modifier = Modifier.offset {
                IntOffset(
                    (left + widthPx + padPx - actionBtnHalfPx).roundToInt(),
                    (top - padPx - actionBtnHalfPx).roundToInt()
                )
            },
            onClick = { onDelete(selectedElement.id) }
        )

        // Bottom-right Resize handle visual (drag handled by unmoving viewport gesture layer)
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (left + widthPx + padPx - resizeHalfPx).roundToInt(),
                        (top + heightPx + padPx - resizeHalfPx).roundToInt()
                    )
                }
                .size(28.dp)
                .background(PreLabColors.Purple, CircleShape)
                .border(2.dp, PreLabColors.PaperWhite, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.OpenInFull,
                contentDescription = "Resize handle",
                tint = PreLabColors.PaperWhite,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun ScreenSpaceMiniAction(
    icon: ImageVector,
    contentDesc: String,
    tint: Color,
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
            modifier = Modifier.size(30.dp),
            shape = CircleShape,
            color = PreLabColors.PaperWhite,
            border = BorderStroke(1.5.dp, tint.copy(alpha = 0.85f)),
            shadowElevation = 4.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
