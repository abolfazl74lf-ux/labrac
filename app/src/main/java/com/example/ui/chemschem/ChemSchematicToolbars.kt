package com.example.ui.chemschem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ChemicalTool
import com.example.model.DrawnPath
import com.example.util.BitmapUtils
import com.example.util.FormulaUtils
import com.example.util.LabApparatusRenderer

@Composable
fun ChemicalToolCard(
    tool: ChemicalTool,
    onClick: () -> Unit,
    isSelected: Boolean = false
) {
    val context = LocalContext.current
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            }
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .width(92.dp)
            .height(108.dp)
            .testTag("tool_card_${tool.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val previewArrowType = tool.toVectorArrowType()
                if (previewArrowType != null) {
                    ArrowToolPreviewIcon(
                        arrowType = previewArrowType,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                } else if (tool.iconRes != null) {
                    Image(
                        painter = painterResource(id = tool.iconRes),
                        contentDescription = tool.name,
                        modifier = Modifier.size(48.dp)
                    )
                } else if (LabApparatusRenderer.hasCustomRenderer(tool.id)) {
                    val imgBmp = remember(tool.id) { BitmapUtils.getToolImageBitmap(context, tool) }
                    Image(
                        bitmap = imgBmp,
                        contentDescription = tool.name,
                        modifier = Modifier.size(48.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.TextFields,
                        contentDescription = tool.name,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = tool.name,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ArrowToolPreviewIcon(
    arrowType: ArrowType,
    color: Color
) {
    Canvas(
        modifier = Modifier
            .width(56.dp)
            .height(34.dp)
    ) {
        val w = size.width
        val h = size.height
        val padX = 5.dp.toPx()
        val strokePx = when (arrowType) {
            ArrowType.BOLD_ARROW -> 3.5.dp.toPx()
            ArrowType.CALLOUT -> 1.8.dp.toPx()
            else -> 2.dp.toPx()
        }

        val arrow = when (arrowType) {
            ArrowType.MECHANISM_CURVED -> VectorArrow(
                start = Offset(padX, h * 0.76f),
                end = Offset(w - padX, h * 0.76f),
                type = arrowType,
                color = color,
                strokeWidth = strokePx,
                arrowheadStyle = arrowType.defaultArrowheadStyle()
            )
            ArrowType.ELBOW -> VectorArrow(
                start = Offset(padX + 4.dp.toPx(), h * 0.22f),
                end = Offset(w - padX - 2.dp.toPx(), h * 0.78f),
                type = arrowType,
                color = color,
                strokeWidth = strokePx,
                arrowheadStyle = arrowType.defaultArrowheadStyle(),
                elbowHorizontalFirst = false
            )
            ArrowType.MANUAL_4PT -> {
                val p0 = Offset(padX, h * 0.76f)
                val p1 = Offset(w * 0.36f, h * 0.20f)
                val p2 = Offset(w * 0.64f, h * 0.80f)
                val p3 = Offset(w - padX, h * 0.26f)
                VectorArrow(
                    start = p0,
                    end = p3,
                    type = arrowType,
                    color = color,
                    strokeWidth = strokePx,
                    arrowheadStyle = arrowType.defaultArrowheadStyle(),
                    controlPoints = listOf(p0, p1, p2, p3)
                )
            }
            else -> VectorArrow(
                start = Offset(padX, h * 0.5f),
                end = Offset(w - padX, h * 0.5f),
                type = arrowType,
                color = color,
                strokeWidth = strokePx,
                arrowheadStyle = arrowType.defaultArrowheadStyle()
            )
        }

        drawVectorArrow(
            arrow = arrow,
            isSelected = false,
            isPreview = false
        )

        if (arrowType == ArrowType.MANUAL_4PT) {
            val dotColor = Color(0xFF2563EB)
            val dotRadius = 2.6.dp.toPx()
            for (pt in arrow.resolvedFourPoints()) {
                drawCircle(color = Color.White, radius = dotRadius + 0.8.dp.toPx(), center = pt)
                drawCircle(color = dotColor, radius = dotRadius, center = pt)
            }
        }
    }
}

@Composable
fun CenterCanvasWatermark(canvasDimensionPx: Float) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Text(
                text = "Large 2000dp Workspace",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF94A3B8)
            )
            Text(
                text = "Tap tools below to add stickers to the canvas center.\nScroll freely in all directions • Drag to move • Pinch to zoom",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF94A3B8),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun FormulaInputDialog(
    initialText: String,
    isEditing: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialText) }
    val quickSymbols = listOf("₀", "₁", "₂", "₃", "₄", "₅", "₆", "₇", "₈", "₉", "→", "⇌", "↑", "↓", "Δ", "°C", "(aq)", "(s)", "(l)", "(g)")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isEditing) "Edit Chemical Formula" else "Add Chemical Formula")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Formula / Label") },
                    placeholder = { Text("e.g. CuSO4, H2SO4, 2H2 + O2 → 2H2O") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("formula_input_field")
                )
                if (text.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = "Formatted: ",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FormulaUtils.formatChemicalFormula(text, 18.sp),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "Quick Subscripts & Symbols:",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.outline
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(quickSymbols) { sym ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { text += sym }
                        ) {
                            Text(
                                text = sym,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (text.isNotBlank()) onConfirm(text)
                },
                enabled = text.isNotBlank()
            ) {
                Text(if (isEditing) "Update" else "Add Sticker")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Renders a [DrawnPath] with smooth quadratic Bezier curves for continuous strokes.
 */
fun DrawScope.drawSmoothPathOnScope(stroke: DrawnPath) {
    val points = stroke.points
    if (points.isEmpty()) return

    if (points.size == 1) {
        drawCircle(
            color = stroke.color,
            radius = stroke.strokeWidth / 2f,
            center = points[0]
        )
        return
    }

    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        if (points.size == 2) {
            lineTo(points[1].x, points[1].y)
        } else {
            for (i in 1 until points.size - 1) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.x + p1.x) / 2f
                val midY = (p0.y + p1.y) / 2f
                quadraticBezierTo(p0.x, p0.y, midX, midY)
            }
            val last = points.last()
            lineTo(last.x, last.y)
        }
    }

    drawPath(
        path = path,
        color = stroke.color,
        style = Stroke(
            width = stroke.strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

/**
 * Floating options toolbar for freehand drawing mode (Color picker and Stroke thickness).
 */
@Composable
fun DrawingOptionsToolbar(
    selectedColor: Color,
    onColorSelected: (Color) -> Unit,
    selectedStrokeWidth: Float,
    onStrokeWidthSelected: (Float) -> Unit,
    onClearDrawings: () -> Unit,
    onCloseDrawingMode: () -> Unit,
    canClear: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = listOf(
        Pair(Color(0xFF0F172A), "Black"),
        Pair(Color(0xFFE11D48), "Red"),
        Pair(Color(0xFF2563EB), "Blue"),
        Pair(Color(0xFF16A34A), "Green"),
        Pair(Color(0xFFD97706), "Amber"),
        Pair(Color(0xFF9333EA), "Purple")
    )
    val strokeSizes = listOf(
        Pair(3f, "Thin"),
        Pair(6f, "Med"),
        Pair(12f, "Thick")
    )

    Surface(
        modifier = modifier
            .testTag("drawing_options_toolbar")
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Draw",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                colors.forEach { (color, name) ->
                    val isSelected = selectedColor == color
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.LightGray.copy(alpha = 0.5f),
                                shape = CircleShape
                            )
                            .clickable { onColorSelected(color) }
                            .testTag("color_choice_$name"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "$name Selected",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(
                    onClick = onCloseDrawingMode,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("exit_drawing_mode_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Done Drawing",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Size:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                strokeSizes.forEach { (sizePx, label) ->
                    val isSelected = selectedStrokeWidth == sizePx
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                        ),
                        modifier = Modifier
                            .height(28.dp)
                            .clickable { onStrokeWidthSelected(sizePx) }
                            .testTag("stroke_size_$label")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size((sizePx * 1.2f).coerceIn(4f, 14f).dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                TextButton(
                    onClick = onClearDrawings,
                    enabled = canClear,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .height(28.dp)
                        .testTag("clear_drawings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = "Clear Strokes",
                        modifier = Modifier.size(16.dp),
                        tint = if (canClear) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Clear Lines",
                        fontSize = 11.sp,
                        color = if (canClear) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

/**
 * Floating options toolbar for freehand eraser mode.
 */
@Composable
fun EraserOptionsToolbar(
    onClearDrawings: () -> Unit,
    onCloseEraserMode: () -> Unit,
    canClear: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .testTag("eraser_options_toolbar")
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CleaningServices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Eraser Mode",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = "Drag over lines to erase",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.width(4.dp))

            TextButton(
                onClick = onClearDrawings,
                enabled = canClear,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier
                    .height(28.dp)
                    .testTag("eraser_clear_all_button")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteSweep,
                    contentDescription = "Clear All Lines",
                    modifier = Modifier.size(16.dp),
                    tint = if (canClear) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Clear All",
                    fontSize = 11.sp,
                    color = if (canClear) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                )
            }

            IconButton(
                onClick = onCloseEraserMode,
                modifier = Modifier
                    .size(32.dp)
                    .testTag("exit_eraser_mode_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Done Erasing",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
