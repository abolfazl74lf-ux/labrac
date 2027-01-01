package com.example.ui.prelab.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.prelab.bridge.PreLabAssetBridge
import com.example.ui.prelab.data.ArrowStyle
import com.example.ui.prelab.data.PreLabElement
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Draws all ArrowConnectorElement items plus an optional live preview arrow while dragging.
 */
@Composable
fun PreLabArrowCanvasLayer(
    arrows: List<PreLabElement.ArrowConnectorElement>,
    selectedElementId: String?,
    previewStart: Offset?,
    previewEnd: Offset?,
    logicalToPx: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val s = logicalToPx
        for (arrow in arrows) {
            val isSelected = arrow.id == selectedElementId
            val color = if (isSelected) PreLabColors.Purple else PreLabColors.SlateBody
            drawVectorArrow(
                start = Offset(arrow.startX * s, arrow.startY * s),
                end = Offset(arrow.endX * s, arrow.endY * s),
                style = arrow.arrowStyle,
                color = color,
                strokeWidth = if (isSelected) 4.5f * s else 3f * s,
                headLength = 15f * s
            )
        }
        if (previewStart != null && previewEnd != null) {
            drawVectorArrow(
                start = Offset(previewStart.x * s, previewStart.y * s),
                end = Offset(previewEnd.x * s, previewEnd.y * s),
                style = ArrowStyle.STRAIGHT,
                color = PreLabColors.Purple.copy(alpha = 0.85f),
                strokeWidth = 3.5f * s,
                headLength = 15f * s
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawVectorArrow(
    start: Offset,
    end: Offset,
    style: ArrowStyle,
    color: Color,
    strokeWidth: Float,
    headLength: Float
) {
    val endAngle: Double
    if (style == ArrowStyle.CURVED) {
        val mx = (start.x + end.x) / 2f
        val my = (start.y + end.y) / 2f
        val dx = end.x - start.x
        val dy = end.y - start.y
        val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len
        val curveOffset = (len * 0.16f).coerceIn(24f, 90f)
        val ctrl = Offset(mx + nx * curveOffset, my + ny * curveOffset)
        val path = Path().apply {
            moveTo(start.x, start.y)
            quadraticBezierTo(ctrl.x, ctrl.y, end.x, end.y)
        }
        drawPath(path = path, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
        endAngle = atan2((end.y - ctrl.y).toDouble(), (end.x - ctrl.x).toDouble())
    } else {
        drawLine(color = color, start = start, end = end, strokeWidth = strokeWidth, cap = StrokeCap.Round)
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
 * Renders the midpoint label pill for an [PreLabElement.ArrowConnectorElement],
 * plus quick Edit/Delete actions when selected.
 */
@Composable
fun PreLabArrowOverlayPill(
    arrow: PreLabElement.ArrowConnectorElement,
    isSelected: Boolean,
    isBenchMode: Boolean,
    logicalToDpScale: Float,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val labelPoint = remember(arrow) {
        if (arrow.arrowStyle == ArrowStyle.CURVED) {
            val mx = (arrow.startX + arrow.endX) / 2f
            val my = (arrow.startY + arrow.endY) / 2f
            val dx = arrow.endX - arrow.startX
            val dy = arrow.endY - arrow.startY
            val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
            val nx = -dy / len
            val ny = dx / len
            val curveOffset = (len * 0.16f).coerceIn(24f, 90f)
            val cx = mx + nx * curveOffset
            val cy = my + ny * curveOffset
            Offset(0.25f * arrow.startX + 0.5f * cx + 0.25f * arrow.endX, 0.25f * arrow.startY + 0.5f * cy + 0.25f * arrow.endY)
        } else {
            Offset((arrow.startX + arrow.endX) / 2f, (arrow.startY + arrow.endY) / 2f)
        }
    }

    val centerX = (labelPoint.x * logicalToDpScale).dp
    val centerY = (labelPoint.y * logicalToDpScale).dp
    val hasLabel = arrow.label.isNotBlank()

    if (hasLabel || isSelected) {
        Row(
            modifier = Modifier
                .offset(x = centerX - 60.dp, y = centerY - 22.dp)
                .clickable(enabled = !isBenchMode) { onSelect() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) PreLabColors.PurpleSoft else PreLabColors.PaperWhite,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) PreLabColors.Purple else PreLabColors.BorderLight
                ),
                shadowElevation = if (isSelected) 4.dp else 1.dp
            ) {
                Text(
                    text = if (hasLabel) arrow.label else "Arrow",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) PreLabColors.Purple else PreLabColors.SlateDark,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    maxLines = 1
                )
            }
            if (isSelected && !isBenchMode) {
                MiniCircleAction(icon = Icons.Outlined.Edit, contentDesc = "Edit arrow", onClick = onEdit)
                MiniCircleAction(
                    icon = Icons.Outlined.Close,
                    contentDesc = "Delete arrow",
                    tint = PreLabColors.Danger,
                    onClick = onDelete
                )
            }
        }
    }
}

/**
 * Interactive positioned card wrapper with drag, resize handle, purple selection box,
 * quick-edit, and delete icons (all locked cleanly when [isBenchMode] is active).
 */
@Composable
fun PreLabPositionedElement(
    element: PreLabElement,
    isSelected: Boolean,
    isBenchMode: Boolean,
    snapToGrid: Boolean,
    logicalToPx: Float,
    onSelect: () -> Unit,
    onMoveCommit: (Float, Float) -> Unit,
    onResizeCommit: (Float, Float) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleStepCheck: () -> Unit
) {
    var dragX by remember(element.id, element.x) { mutableFloatStateOf(element.x) }
    var dragY by remember(element.id, element.y) { mutableFloatStateOf(element.y) }
    var sizeW by remember(element.id, element.width) { mutableFloatStateOf(element.width) }
    var sizeH by remember(element.id, element.height) { mutableFloatStateOf(element.height) }

    val latestSnap by rememberUpdatedState(snapToGrid)
    val latestOnMove by rememberUpdatedState(onMoveCommit)
    val latestOnResize by rememberUpdatedState(onResizeCommit)
    val latestOnSelect by rememberUpdatedState(onSelect)

    fun maybeSnap(v: Float): Float = if (latestSnap) ((v / 20f).roundToInt() * 20f) else v

    val leftPx = (dragX * logicalToPx).roundToInt()
    val topPx = (dragY * logicalToPx).roundToInt()
    val widthDp = (sizeW * logicalToPx / androidx.compose.ui.platform.LocalDensity.current.density).dp
    val heightDp = (sizeH * logicalToPx / androidx.compose.ui.platform.LocalDensity.current.density).dp

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, topPx) }
            .size(width = widthDp, height = heightDp)
            .graphicsLayer { rotationZ = element.rotation }
            .pointerInput(element.id, isBenchMode, logicalToPx) {
                if (!isBenchMode) {
                    detectDragGestures(
                        onDragStart = { latestOnSelect() },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragX = (dragX + dragAmount.x / logicalToPx).coerceIn(0f, 976f)
                            dragY = (dragY + dragAmount.y / logicalToPx).coerceIn(0f, 1390f)
                        },
                        onDragEnd = {
                            val finalX = maybeSnap(dragX).coerceIn(0f, 976f)
                            val finalY = maybeSnap(dragY).coerceIn(0f, 1390f)
                            dragX = finalX
                            dragY = finalY
                            latestOnMove(finalX, finalY)
                        },
                        onDragCancel = {
                            dragX = element.x
                            dragY = element.y
                        }
                    )
                }
            }
            .clickable {
                if (isBenchMode && element is PreLabElement.StepCardElement) {
                    onToggleStepCheck()
                } else if (!isBenchMode) {
                    onSelect()
                }
            }
    ) {
        when (element) {
            is PreLabElement.TextBoxElement -> PreLabTextBoxContent(element)
            is PreLabElement.StepCardElement -> PreLabStepCardContent(
                element = element,
                isBenchMode = isBenchMode,
                onToggleCheck = onToggleStepCheck
            )
            is PreLabElement.ImageElement -> PreLabImageContent(element)
            is PreLabElement.ReagentTableElement -> PreLabReagentTableContent(element)
            is PreLabElement.SafetyBadgeElement -> PreLabSafetyBadgeContent(element)
            is PreLabElement.ArrowConnectorElement -> Unit
        }

        // Purple bounding box + edit/delete/resize controls when selected
        if (isSelected && !isBenchMode) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(2.dp, PreLabColors.Purple, RoundedCornerShape(8.dp))
            )

            // Top-left Edit handle
            MiniCircleAction(
                icon = Icons.Outlined.Edit,
                contentDesc = "Edit element",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-14).dp, y = (-14).dp),
                onClick = onEdit
            )

            // Top-right Delete handle
            MiniCircleAction(
                icon = Icons.Outlined.Close,
                contentDesc = "Delete element",
                tint = PreLabColors.Danger,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 14.dp, y = (-14).dp),
                onClick = onDelete
            )

            // Bottom-right Resize handle
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 14.dp, y = 14.dp)
                    .size(28.dp)
                    .background(PreLabColors.Purple, CircleShape)
                    .border(2.dp, PreLabColors.PaperWhite, CircleShape)
                    .pointerInput(element.id, logicalToPx) {
                        detectDragGestures(
                            onDrag = { change, dragAmount ->
                                change.consume()
                                sizeW = (sizeW + dragAmount.x / logicalToPx).coerceIn(48f, 960f)
                                sizeH = (sizeH + dragAmount.y / logicalToPx).coerceIn(36f, 960f)
                            },
                            onDragEnd = {
                                val finalW = maybeSnap(sizeW).coerceIn(48f, 960f)
                                val finalH = maybeSnap(sizeH).coerceIn(36f, 960f)
                                sizeW = finalW
                                sizeH = finalH
                                latestOnResize(finalW, finalH)
                            },
                            onDragCancel = {
                                sizeW = element.width
                                sizeH = element.height
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.OpenInFull,
                    contentDescription = "Resize element",
                    tint = PreLabColors.PaperWhite,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun MiniCircleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    tint: Color = PreLabColors.Purple,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .size(28.dp)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = PreLabColors.PaperWhite,
        border = BorderStroke(1.5.dp, tint.copy(alpha = 0.7f)),
        shadowElevation = 3.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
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
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(1.2.dp, borderColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = if (element.isBold && element.width >= 600f) Alignment.CenterStart else Alignment.TopStart
        ) {
            Text(
                text = element.text,
                color = textColor,
                fontWeight = if (element.isBold) FontWeight.Bold else FontWeight.Normal,
                fontSize = if (element.isBold && element.width >= 600f) 13.sp else 10.sp,
                lineHeight = 13.sp,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PreLabStepCardContent(
    element: PreLabElement.StepCardElement,
    isBenchMode: Boolean,
    onToggleCheck: () -> Unit
) {
    val borderCol = if (element.isChecked) PreLabColors.Emerald else PreLabColors.BorderLight
    val bgCol = if (element.isChecked) PreLabColors.EmeraldSoft else PreLabColors.PaperWhite

    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(10.dp),
        color = bgCol,
        border = BorderStroke(1.5.dp, borderCol),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .background(
                            if (element.isChecked) PreLabColors.Emerald else PreLabColors.Purple,
                            CircleShape
                        )
                        .clickable(enabled = isBenchMode) { onToggleCheck() },
                    contentAlignment = Alignment.Center
                ) {
                    if (element.isChecked) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Completed",
                            tint = PreLabColors.PaperWhite,
                            modifier = Modifier.size(12.dp)
                        )
                    } else {
                        Text(
                            text = element.stepNumber.toString(),
                            color = PreLabColors.PaperWhite,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = element.title,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = PreLabColors.SlateDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                element.durationHint?.takeIf { it.isNotBlank() }?.let { hint ->
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(
                        color = PreLabColors.SurfaceSubtle,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = hint,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PreLabColors.SlateMuted,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                }
            }
            if (element.details.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = element.details,
                    fontSize = 8.5.sp,
                    lineHeight = 11.sp,
                    color = PreLabColors.SlateBody,
                    overflow = TextOverflow.Ellipsis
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
        shape = RoundedCornerShape(8.dp),
        color = PreLabColors.SurfaceSubtle,
        border = BorderStroke(1.dp, PreLabColors.BorderSubtle)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(3.dp),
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
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = element.sourceType.name,
                            fontSize = 8.sp,
                            color = PreLabColors.SlateMuted
                        )
                    }
                }
            }
            element.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                Text(
                    text = caption,
                    fontSize = 8.sp,
                    color = PreLabColors.SlateMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun PreLabReagentTableContent(element: PreLabElement.ReagentTableElement) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(6.dp),
        color = PreLabColors.PaperWhite,
        border = BorderStroke(1.dp, PreLabColors.SlateMuted)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PreLabColors.SlateDark)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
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
                        .padding(horizontal = 6.dp, vertical = 3.dp)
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
        fontSize = if (bold) 8.sp else 7.8.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(weight)
    )
}

@Composable
private fun PreLabSafetyBadgeContent(element: PreLabElement.SafetyBadgeElement) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(999.dp),
        color = Color(element.badgeType.colorHex),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = Color(element.badgeType.textColorHex),
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = element.badgeType.displayLabel,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(element.badgeType.textColorHex),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
