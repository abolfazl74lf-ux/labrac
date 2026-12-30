package com.example.ui.calculators.reagentselector

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalIsDarkTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private data class ChemPalette(
    val carbon: Color,
    val oxygen: Color,
    val nitrogen: Color,
    val halogen: Color,
    val sulfur: Color,
    val metal: Color,
    val accent: Color,
    val subtleText: Color,
    val pillBg: Color
)

@Composable
private fun rememberChemPalette(): ChemPalette {
    val isDark = LocalIsDarkTheme.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val surfaceContainerHighest = MaterialTheme.colorScheme.surfaceContainerHighest
    val primary = MaterialTheme.colorScheme.primary
    return remember(isDark, onSurface, onSurfaceVariant, surfaceContainerHighest, primary) {
        if (isDark) {
            ChemPalette(
                carbon = onSurface.copy(alpha = 0.90f),
                oxygen = Color(0xFFFF7B72),
                nitrogen = Color(0xFF6CB6FF),
                halogen = Color(0xFF4DD0A7),
                sulfur = Color(0xFFF6C15A),
                metal = Color(0xFFC4B5FD),
                accent = primary,
                subtleText = onSurfaceVariant,
                pillBg = surfaceContainerHighest
            )
        } else {
            ChemPalette(
                carbon = onSurface.copy(alpha = 0.88f),
                oxygen = Color(0xFFC62828),
                nitrogen = Color(0xFF1565C0),
                halogen = Color(0xFF00695C),
                sulfur = Color(0xFFB45309),
                metal = Color(0xFF6D28D9),
                accent = primary,
                subtleText = onSurfaceVariant,
                pillBg = surfaceContainerHighest
            )
        }
    }
}

internal enum class BondOrder { SINGLE, DOUBLE_CENTER, DOUBLE_LEFT, DOUBLE_RIGHT, TRIPLE, WEDGE, DASH }

internal data class AtomNode(
    val id: String,
    val x: Float,
    val y: Float,
    val label: String? = null,
    val role: AtomRole = AtomRole.CARBON
)

internal enum class AtomRole { CARBON, OXYGEN, NITROGEN, HALOGEN, SULFUR, METAL, ACCENT, NEUTRAL_LABEL }

internal data class BondEdge(
    val from: String,
    val to: String,
    val order: BondOrder = BondOrder.SINGLE,
    val role: AtomRole = AtomRole.CARBON
)

internal data class HexagonSpec(
    val centerX: Float,
    val centerY: Float,
    val radius: Float = 0.95f,
    val startAngleDeg: Float = -90f,
    val doubleEdgeIndices: Set<Int> = setOf(0, 2, 4)
)

internal data class MotifGraph(
    val atoms: List<AtomNode>,
    val bonds: List<BondEdge>,
    val hexagons: List<HexagonSpec> = emptyList()
)

/**
 * Compact bordered reaction scheme box suitable for expanded Transformation cards.
 * Tapping opens a crisp fullscreen inspection dialog.
 */
@Composable
fun OrganicSchemeBox(
    spec: ReactionSchemeSpec,
    title: String,
    modifier: Modifier = Modifier,
    onExportScheme: (() -> Unit)? = null
) {
    var showFullscreen by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable { showFullscreen = true }
            .testTag("organic_scheme_box")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MotifCanvas(
                    motif = spec.reactantMotif,
                    large = false,
                    modifier = Modifier
                        .weight(1f)
                        .height(92.dp)
                )

                ReactionArrowColumn(
                    reagentAbove = spec.reagentAboveArrow,
                    conditionsBelow = spec.conditionsBelowArrow,
                    isEquilibrium = spec.isEquilibrium,
                    compact = true,
                    modifier = Modifier
                        .weight(1.1f)
                        .padding(horizontal = 4.dp)
                )

                MotifCanvas(
                    motif = spec.productMotif,
                    large = false,
                    modifier = Modifier
                        .weight(1f)
                        .height(92.dp)
                )
            }

            if (onExportScheme != null) {
                IconButton(
                    onClick = onExportScheme,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .testTag("btn_scheme_export_png")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = "Export reaction scheme PNG",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (!spec.stereoBadge.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 8.dp)
                ) {
                    Text(
                        text = formatChemicalText(spec.stereoBadge),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Icon(
                imageVector = Icons.Outlined.OpenInFull,
                contentDescription = "Inspect reaction scheme",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(13.dp)
            )
        }
    }

    if (showFullscreen) {
        OrganicSchemeFullscreenDialog(
            title = title,
            spec = spec,
            onExportScheme = onExportScheme,
            onDismiss = { showFullscreen = false }
        )
    }
}

@Composable
private fun OrganicSchemeFullscreenDialog(
    title: String,
    spec: ReactionSchemeSpec,
    onExportScheme: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = formatChemicalText(title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!spec.stereoBadge.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = formatChemicalText(spec.stereoBadge),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onExportScheme != null) {
                            FilledTonalIconButton(
                                onClick = {
                                    onDismiss()
                                    onExportScheme()
                                },
                                modifier = Modifier.testTag("btn_dialog_export_png")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = "Export high-DPI PNG",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MotifCanvas(
                        motif = spec.reactantMotif,
                        large = true,
                        modifier = Modifier
                            .weight(1f)
                            .height(170.dp)
                    )
                    ReactionArrowColumn(
                        reagentAbove = spec.reagentAboveArrow,
                        conditionsBelow = spec.conditionsBelowArrow,
                        isEquilibrium = spec.isEquilibrium,
                        compact = false,
                        modifier = Modifier
                            .weight(1.05f)
                            .padding(horizontal = 6.dp)
                    )
                    MotifCanvas(
                        motif = spec.productMotif,
                        large = true,
                        modifier = Modifier
                            .weight(1f)
                            .height(170.dp)
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Reagent: ${formatChemicalText(spec.reagentAboveArrow)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (spec.conditionsBelowArrow.isNotBlank()) {
                            Text(
                                text = "Conditions: ${formatChemicalText(spec.conditionsBelowArrow)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReactionArrowColumn(
    reagentAbove: String,
    conditionsBelow: String,
    isEquilibrium: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val arrowColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = formatChemicalText(reagentAbove),
            style = (if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall).copy(
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 10.sp else 12.5.sp,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = if (compact) 12.sp else 16.sp
        )
        Spacer(modifier = Modifier.height(if (compact) 3.dp else 5.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 12.dp else 16.dp)
        ) {
            val strokeW = (if (compact) 1.5.dp else 2.dp).toPx()
            val headLen = (if (compact) 6.dp else 8.dp).toPx()
            val headHalf = (if (compact) 3.2.dp else 4.5.dp).toPx()
            val cy = size.height / 2f

            if (isEquilibrium) {
                val sep = (if (compact) 2.2.dp else 3.dp).toPx()
                // Top arrow pointing right
                drawLine(arrowColor, Offset(2f, cy - sep), Offset(size.width - 2f, cy - sep), strokeW, StrokeCap.Round)
                drawLine(arrowColor, Offset(size.width - 2f, cy - sep), Offset(size.width - 2f - headLen, cy - sep - headHalf), strokeW, StrokeCap.Round)
                // Bottom arrow pointing left
                drawLine(arrowColor, Offset(2f, cy + sep), Offset(size.width - 2f, cy + sep), strokeW, StrokeCap.Round)
                drawLine(arrowColor, Offset(2f, cy + sep), Offset(2f + headLen, cy + sep + headHalf), strokeW, StrokeCap.Round)
            } else {
                drawLine(arrowColor, Offset(2f, cy), Offset(size.width - 3f, cy), strokeW, StrokeCap.Round)
                val path = Path().apply {
                    moveTo(size.width - 2f, cy)
                    lineTo(size.width - 2f - headLen, cy - headHalf)
                    lineTo(size.width - 2f - headLen * 0.72f, cy)
                    lineTo(size.width - 2f - headLen, cy + headHalf)
                    close()
                }
                drawPath(path, arrowColor)
            }
        }
        Spacer(modifier = Modifier.height(if (compact) 3.dp else 5.dp))
        if (conditionsBelow.isNotBlank()) {
            Text(
                text = formatChemicalText(conditionsBelow),
                style = (if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall).copy(
                    fontSize = if (compact) 9.sp else 11.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = if (compact) 11.sp else 14.sp
            )
        }
    }
}

@Composable
fun MotifCanvas(
    motif: FunctionalGroupMotif,
    large: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = rememberChemPalette()
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = TextStyle(
        fontSize = if (large) 14.sp else 10.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    )
    val graph = remember(motif) { buildMotifGraph(motif) }

    Canvas(modifier = modifier.fillMaxSize()) {
        if (motif is FunctionalGroupMotif.GENERIC_SUBSTRATE) {
            drawGenericSubstrateBox(motif.label, textMeasurer, labelStyle, palette)
            return@Canvas
        }
        if (graph == null || (graph.atoms.isEmpty() && graph.hexagons.isEmpty())) return@Canvas

        // Compute normalized bounds with extra padding for atom labels & ring hexagons
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (a in graph.atoms) {
            val padX = if (a.label != null) 0.34f + a.label.length * 0.08f else 0.08f
            val padY = if (a.label != null) 0.36f else 0.08f
            minX = min(minX, a.x - padX)
            maxX = maxOf(maxX, a.x + padX)
            minY = min(minY, a.y - padY)
            maxY = maxOf(maxY, a.y + padY)
        }
        for (h in graph.hexagons) {
            minX = min(minX, h.centerX - h.radius - 0.10f)
            maxX = maxOf(maxX, h.centerX + h.radius + 0.10f)
            minY = min(minY, h.centerY - h.radius - 0.10f)
            maxY = maxOf(maxY, h.centerY + h.radius + 0.10f)
        }

        val spanX = (maxX - minX).coerceAtLeast(1.2f)
        val spanY = (maxY - minY).coerceAtLeast(1.2f)
        val padPx = (if (large) 12.dp else 4.dp).toPx()
        val availW = (size.width - padPx * 2f).coerceAtLeast(1f)
        val availH = (size.height - padPx * 2f).coerceAtLeast(1f)
        val scale = min(availW / spanX, availH / spanY)

        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f

        fun toScreenXY(x: Float, y: Float): Offset = Offset(
            x = size.width / 2f + (x - cx) * scale,
            y = size.height / 2f + (y - cy) * scale
        )

        fun toScreen(node: AtomNode): Offset = toScreenXY(node.x, node.y)

        val atomMap = graph.atoms.associateBy { it.id }
        val strokeW = (if (large) 2.2.dp else 1.75.dp).toPx()
        val doubleGap = (if (large) 4.8.dp else 3.8.dp).toPx()

        // Measure all labels once so bond trimming never overlaps glyphs
        val measuredLabels = graph.atoms.mapNotNull { node ->
            node.label?.let { raw ->
                val text = formatChemicalText(raw)
                val layout = textMeasurer.measure(
                    text = text,
                    style = labelStyle.copy(color = roleColor(node.role, palette))
                )
                node.id to (layout to toScreen(node))
            }
        }.toMap()

        // Draw aromatic/alicyclic hexagons with inward-interpolated double bonds
        for (hex in graph.hexagons) {
            drawAromaticHexagon(
                center = toScreenXY(hex.centerX, hex.centerY),
                radius = hex.radius * scale,
                startAngleDeg = hex.startAngleDeg,
                doubleEdgeIndices = hex.doubleEdgeIndices,
                color = palette.carbon,
                strokeW = strokeW
            )
        }

        // Draw bonds trimmed against any atom label box
        for (bond in graph.bonds) {
            val a1 = atomMap[bond.from] ?: continue
            val a2 = atomMap[bond.to] ?: continue
            val p1Raw = toScreen(a1)
            val p2Raw = toScreen(a2)
            val p1 = trimEndpoint(p1Raw, p2Raw, measuredLabels[a1.id]?.first)
            val p2 = trimEndpoint(p2Raw, p1Raw, measuredLabels[a2.id]?.first)
            val color = if (bond.role != AtomRole.CARBON) roleColor(bond.role, palette) else palette.carbon
            drawChemBond(p1, p2, bond.order, color, strokeW, doubleGap)
        }

        // Draw heteroatom & terminal labels centered on their node
        for ((_, pair) in measuredLabels) {
            val (layout, pos) = pair
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    x = pos.x - layout.size.width / 2f,
                    y = pos.y - layout.size.height / 2f
                )
            )
        }
    }
}

private fun DrawScope.drawGenericSubstrateBox(
    label: String,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
    palette: ChemPalette
) {
    val formatted = formatChemicalText(label)
    val layout = textMeasurer.measure(
        text = formatted,
        style = labelStyle.copy(color = palette.carbon)
    )
    val hPad = 10.dp.toPx()
    val vPad = 6.dp.toPx()
    val boxW = (layout.size.width + hPad * 2f).coerceAtMost(size.width - 4.dp.toPx())
    val boxH = layout.size.height + vPad * 2f
    val left = (size.width - boxW) / 2f
    val top = (size.height - boxH) / 2f

    drawRoundRect(
        color = palette.pillBg,
        topLeft = Offset(left, top),
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
    )
    drawRoundRect(
        color = palette.carbon.copy(alpha = 0.28f),
        topLeft = Offset(left, top),
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
        style = Stroke(width = 1.dp.toPx())
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(
            x = (size.width - layout.size.width) / 2f,
            y = (size.height - layout.size.height) / 2f
        )
    )
}

private fun roleColor(role: AtomRole, palette: ChemPalette): Color = when (role) {
    AtomRole.CARBON -> palette.carbon
    AtomRole.OXYGEN -> palette.oxygen
    AtomRole.NITROGEN -> palette.nitrogen
    AtomRole.HALOGEN -> palette.halogen
    AtomRole.SULFUR -> palette.sulfur
    AtomRole.METAL -> palette.metal
    AtomRole.ACCENT -> palette.accent
    AtomRole.NEUTRAL_LABEL -> palette.carbon
}

private fun trimEndpoint(
    origin: Offset,
    target: Offset,
    labelSize: androidx.compose.ui.text.TextLayoutResult?
): Offset {
    if (labelSize == null) return origin
    val dx = target.x - origin.x
    val dy = target.y - origin.y
    val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
    if (len < 1f) return origin
    val ux = dx / len
    val uy = dy / len
    val halfW = labelSize.size.width / 2f + 2.5f
    val halfH = labelSize.size.height / 2f + 2.0f
    // Ray-rectangle exit distance
    val tx = if (kotlin.math.abs(ux) > 0.001f) halfW / kotlin.math.abs(ux) else Float.POSITIVE_INFINITY
    val ty = if (kotlin.math.abs(uy) > 0.001f) halfH / kotlin.math.abs(uy) else Float.POSITIVE_INFINITY
    val dist = min(min(tx, ty), len * 0.48f)
    return Offset(origin.x + ux * dist, origin.y + uy * dist)
}

private fun DrawScope.drawChemBond(
    p1: Offset,
    p2: Offset,
    order: BondOrder,
    color: Color,
    strokeW: Float,
    gap: Float
) {
    val dx = p2.x - p1.x
    val dy = p2.y - p1.y
    val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
    if (len < 1f) return
    val ux = dx / len
    val uy = dy / len
    // Left perpendicular normal
    val nx = -uy
    val ny = ux

    when (order) {
        BondOrder.SINGLE -> {
            drawLine(color, p1, p2, strokeW, StrokeCap.Round)
        }
        BondOrder.DOUBLE_CENTER -> {
            val h = gap / 2f
            drawLine(color, Offset(p1.x + nx * h, p1.y + ny * h), Offset(p2.x + nx * h, p2.y + ny * h), strokeW, StrokeCap.Round)
            drawLine(color, Offset(p1.x - nx * h, p1.y - ny * h), Offset(p2.x - nx * h, p2.y - ny * h), strokeW, StrokeCap.Round)
        }
        BondOrder.DOUBLE_LEFT -> {
            drawLine(color, p1, p2, strokeW, StrokeCap.Round)
            val inset = len * 0.14f
            val i1 = Offset(p1.x + ux * inset + nx * gap, p1.y + uy * inset + ny * gap)
            val i2 = Offset(p2.x - ux * inset + nx * gap, p2.y - uy * inset + ny * gap)
            drawLine(color, i1, i2, strokeW * 0.92f, StrokeCap.Round)
        }
        BondOrder.DOUBLE_RIGHT -> {
            drawLine(color, p1, p2, strokeW, StrokeCap.Round)
            val inset = len * 0.14f
            val i1 = Offset(p1.x + ux * inset - nx * gap, p1.y + uy * inset - ny * gap)
            val i2 = Offset(p2.x - ux * inset - nx * gap, p2.y - uy * inset - ny * gap)
            drawLine(color, i1, i2, strokeW * 0.92f, StrokeCap.Round)
        }
        BondOrder.TRIPLE -> {
            drawLine(color, p1, p2, strokeW, StrokeCap.Round)
            drawLine(color, Offset(p1.x + nx * gap, p1.y + ny * gap), Offset(p2.x + nx * gap, p2.y + ny * gap), strokeW * 0.92f, StrokeCap.Round)
            drawLine(color, Offset(p1.x - nx * gap, p1.y - ny * gap), Offset(p2.x - nx * gap, p2.y - ny * gap), strokeW * 0.92f, StrokeCap.Round)
        }
        BondOrder.WEDGE -> {
            val baseHalf = gap * 0.72f
            val path = Path().apply {
                moveTo(p1.x, p1.y)
                lineTo(p2.x + nx * baseHalf, p2.y + ny * baseHalf)
                lineTo(p2.x - nx * baseHalf, p2.y - ny * baseHalf)
                close()
            }
            drawPath(path, color)
        }
        BondOrder.DASH -> {
            val baseHalf = gap * 0.68f
            val steps = 5
            for (i in 1..steps) {
                val t = i.toFloat() / steps.toFloat()
                val mx = p1.x + dx * t
                val my = p1.y + dy * t
                val hw = baseHalf * t
                drawLine(
                    color = color,
                    start = Offset(mx + nx * hw, my + ny * hw),
                    end = Offset(mx - nx * hw, my - ny * hw),
                    strokeWidth = strokeW * 0.72f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

// ---------- Geometric Helpers (exact 120°/60°/180° bond angles) ----------

private const val C30 = 0.8660254f // cos(30°)
private const val S30 = 0.5f       // sin(30°)

private fun DrawScope.drawAromaticHexagon(
    center: Offset,
    radius: Float,
    startAngleDeg: Float = 0f,
    doubleEdgeIndices: Set<Int> = setOf(0, 2, 4),
    color: Color,
    strokeW: Float
) {
    val outer = Array(6) { i ->
        val rad = (startAngleDeg + i * 60.0) * PI / 180.0
        Offset(
            x = center.x + radius * cos(rad).toFloat(),
            y = center.y + radius * sin(rad).toFloat()
        )
    }
    val innerR = radius * 0.78f
    val inner = Array(6) { i ->
        val rad = (startAngleDeg + i * 60.0) * PI / 180.0
        Offset(
            x = center.x + innerR * cos(rad).toFloat(),
            y = center.y + innerR * sin(rad).toFloat()
        )
    }
    for (i in 0 until 6) {
        val next = (i + 1) % 6
        drawLine(color, outer[i], outer[next], strokeW, StrokeCap.Round)
        if (i in doubleEdgeIndices) {
            val a = inner[i]
            val b = inner[next]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val inset = 0.08f
            drawLine(
                color = color,
                start = Offset(a.x + dx * inset, a.y + dy * inset),
                end = Offset(b.x - dx * inset, b.y - dy * inset),
                strokeWidth = strokeW * 0.90f,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun areneWithSubstituent(
    label: String,
    role: AtomRole,
    bondLength: Float = 0.98f
): MotifGraph = MotifGraph(
    atoms = listOf(
        AtomNode("r0", 0f, -0.95f),
        AtomNode("sub", 0f, -0.95f - bondLength, label = label, role = role)
    ),
    bonds = listOf(
        BondEdge("r0", "sub", BondOrder.SINGLE, role = role)
    ),
    hexagons = listOf(
        HexagonSpec(centerX = 0f, centerY = 0f, radius = 0.95f, startAngleDeg = -90f, doubleEdgeIndices = setOf(0, 2, 4))
    )
)

private fun flatAreneWithSubstituent(
    label: String,
    role: AtomRole,
    bondLength: Float = 0.95f
): MotifGraph = MotifGraph(
    atoms = listOf(
        AtomNode("r0", 0f, 0f),
        AtomNode("sub", bondLength, 0f, label = label, role = role)
    ),
    bonds = listOf(
        BondEdge("r0", "sub", BondOrder.SINGLE, role = role)
    ),
    hexagons = listOf(
        HexagonSpec(centerX = -0.95f, centerY = 0f, radius = 0.95f, startAngleDeg = 0f, doubleEdgeIndices = setOf(0, 2, 4))
    )
)

private fun buildGemDihalide(halogen: String): MotifGraph = MotifGraph(
    atoms = listOf(
        AtomNode("r1", -C30, 0.55f, "R", AtomRole.NEUTRAL_LABEL),
        AtomNode("c", 0f, 0.05f),
        AtomNode("r2", C30, 0.55f, "R'", AtomRole.NEUTRAL_LABEL),
        AtomNode("x1", -0.58f, -0.82f, halogen, AtomRole.HALOGEN),
        AtomNode("x2", 0.58f, -0.82f, halogen, AtomRole.HALOGEN)
    ),
    bonds = listOf(
        BondEdge("r1", "c"),
        BondEdge("r2", "c"),
        BondEdge("c", "x1", role = AtomRole.HALOGEN),
        BondEdge("c", "x2", role = AtomRole.HALOGEN)
    )
)

private fun buildOzonideMotif(): MotifGraph = MotifGraph(
    atoms = listOf(
        AtomNode("oTop", 0f, -0.82f, "O", AtomRole.OXYGEN),
        AtomNode("c1", -0.78f, -0.15f),
        AtomNode("c2", 0.78f, -0.15f),
        AtomNode("r1", -1.62f, -0.55f, "R", AtomRole.NEUTRAL_LABEL),
        AtomNode("r2", 1.62f, -0.55f, "R'", AtomRole.NEUTRAL_LABEL),
        AtomNode("o1", -0.46f, 0.76f, "O", AtomRole.OXYGEN),
        AtomNode("o2", 0.46f, 0.76f, "O", AtomRole.OXYGEN)
    ),
    bonds = listOf(
        BondEdge("oTop", "c1", role = AtomRole.OXYGEN),
        BondEdge("oTop", "c2", role = AtomRole.OXYGEN),
        BondEdge("c1", "o1", role = AtomRole.OXYGEN),
        BondEdge("c2", "o2", role = AtomRole.OXYGEN),
        BondEdge("o1", "o2", role = AtomRole.OXYGEN),
        BondEdge("c1", "r1"),
        BondEdge("c2", "r2")
    )
)

internal fun buildMotifGraph(motif: FunctionalGroupMotif): MotifGraph? = when (motif) {
    // --- Hydrocarbons & pi-Systems ---
    FunctionalGroupMotif.ALKANE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30 * 2, S30, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -C30, -S30 + S30),
            AtomNode("c2", 0f, -S30),
            AtomNode("c3", C30, 0f),
            AtomNode("r2", C30 * 2, -S30, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("c1", "c2"),
            BondEdge("c2", "c3"),
            BondEdge("c3", "r2")
        )
    )

    FunctionalGroupMotif.ALKENE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -1.35f, -0.5f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.5f, 0f),
            AtomNode("c2", 0.5f, 0f),
            AtomNode("r2", 1.35f, 0.5f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("h1", -1.35f, 0.5f),
            AtomNode("h2", 1.35f, -0.5f)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("h1", "c1"),
            BondEdge("c1", "c2", BondOrder.DOUBLE_CENTER),
            BondEdge("c2", "r2"),
            BondEdge("c2", "h2")
        )
    )

    FunctionalGroupMotif.TERMINAL_ALKENE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30 * 2, -0.25f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -C30, 0.25f),
            AtomNode("c2", 0f, -0.25f),
            AtomNode("c3", C30, 0.25f)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("c1", "c2"),
            BondEdge("c2", "c3", BondOrder.DOUBLE_CENTER)
        )
    )

    FunctionalGroupMotif.CIS_ALKENE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -1.35f, 0.55f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.5f, 0f),
            AtomNode("c2", 0.5f, 0f),
            AtomNode("r2", 1.35f, 0.55f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("c1", "c2", BondOrder.DOUBLE_CENTER),
            BondEdge("c2", "r2")
        )
    )

    FunctionalGroupMotif.TRANS_ALKENE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -1.35f, 0.55f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.5f, 0f),
            AtomNode("c2", 0.5f, 0f),
            AtomNode("r2", 1.35f, -0.55f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("c1", "c2", BondOrder.DOUBLE_CENTER),
            BondEdge("c2", "r2")
        )
    )

    FunctionalGroupMotif.ALKYNE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -1.5f, 0f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.5f, 0f),
            AtomNode("c2", 0.5f, 0f),
            AtomNode("r2", 1.5f, 0f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("c1", "c2", BondOrder.TRIPLE),
            BondEdge("c2", "r2")
        )
    )

    FunctionalGroupMotif.TERMINAL_ALKYNE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -1.5f, 0f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.5f, 0f),
            AtomNode("c2", 0.5f, 0f),
            AtomNode("h", 1.5f, 0f, "H", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("c1", "c2", BondOrder.TRIPLE),
            BondEdge("c2", "h")
        )
    )

    FunctionalGroupMotif.CONJUGATED_DIENE -> MotifGraph(
        atoms = listOf(
            AtomNode("c1", -1.3f, 0.25f),
            AtomNode("c2", -0.43f, -0.25f),
            AtomNode("c3", 0.43f, 0.25f),
            AtomNode("c4", 1.3f, -0.25f)
        ),
        bonds = listOf(
            BondEdge("c1", "c2", BondOrder.DOUBLE_CENTER),
            BondEdge("c2", "c3"),
            BondEdge("c3", "c4", BondOrder.DOUBLE_CENTER)
        )
    )

    FunctionalGroupMotif.CYCLOPROPANE -> MotifGraph(
        atoms = listOf(
            AtomNode("c1", 0f, -0.7f),
            AtomNode("c2", -0.7f, 0.5f),
            AtomNode("c3", 0.7f, 0.5f),
            AtomNode("r1", -1.5f, 0.9f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("r2", 1.5f, 0.9f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("c1", "c2"),
            BondEdge("c2", "c3"),
            BondEdge("c3", "c1"),
            BondEdge("c2", "r1"),
            BondEdge("c3", "r2")
        )
    )

    FunctionalGroupMotif.SUBSTITUTED_CYCLOPROPANE -> MotifGraph(
        atoms = listOf(
            AtomNode("c1", 0f, -0.7f),
            AtomNode("c2", -0.7f, 0.5f),
            AtomNode("c3", 0.7f, 0.5f),
            AtomNode("r1", -1.55f, 0.9f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("r2", 1.55f, 0.9f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("c1", "c2"),
            BondEdge("c2", "c3"),
            BondEdge("c3", "c1"),
            BondEdge("c2", "r1"),
            BondEdge("c3", "r2")
        )
    )

    FunctionalGroupMotif.CYCLOHEXANE -> MotifGraph(
        atoms = emptyList(),
        bonds = emptyList(),
        hexagons = listOf(
            HexagonSpec(centerX = 0f, centerY = 0f, radius = 0.95f, startAngleDeg = -90f, doubleEdgeIndices = emptySet())
        )
    )

    FunctionalGroupMotif.CYCLOHEXADIENE,
    FunctionalGroupMotif.CYCLOHEXADIENE_1_4 -> MotifGraph(
        atoms = emptyList(),
        bonds = emptyList(),
        hexagons = listOf(
            HexagonSpec(centerX = 0f, centerY = 0f, radius = 0.95f, startAngleDeg = -90f, doubleEdgeIndices = setOf(1, 4))
        )
    )

    // --- Oxygen Functional Groups ---
    FunctionalGroupMotif.PRIMARY_ALCOHOL -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30 * 2, S30, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -C30, 0f),
            AtomNode("c2", 0f, S30),
            AtomNode("oh", C30, 0f, "OH", AtomRole.OXYGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c1"),
            BondEdge("c1", "c2"),
            BondEdge("c2", "oh", role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.SECONDARY_ALCOHOL -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.65f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.15f),
            AtomNode("r2", C30, 0.65f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("oh", 0f, -0.88f, "OH", AtomRole.OXYGEN)
        ),
        bonds = listOf(
            BondEdge("r1", "c"),
            BondEdge("r2", "c"),
            BondEdge("c", "oh", role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.TERTIARY_ALCOHOL -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.55f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.05f),
            AtomNode("r2", C30, 0.55f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("r3", 0f, 1.05f, "R\"", AtomRole.NEUTRAL_LABEL),
            AtomNode("oh", 0f, -0.95f, "OH", AtomRole.OXYGEN)
        ),
        bonds = listOf(
            BondEdge("r1", "c"),
            BondEdge("r2", "c"),
            BondEdge("r3", "c"),
            BondEdge("c", "oh", role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.ALKOXIDE_SALT -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -1.55f, 0.28f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", -0.72f, -0.22f),
            AtomNode("o", 0.30f, 0.28f, "O⁻", AtomRole.OXYGEN),
            AtomNode("na", 1.18f, 0.28f, "Na⁺", AtomRole.METAL)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "o", role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.ALDEHYDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30, 0.6f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.1f),
            AtomNode("o", 0f, -0.95f, "O", AtomRole.OXYGEN),
            AtomNode("h", C30, 0.6f, "H", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "h"),
            BondEdge("c", "o", BondOrder.DOUBLE_CENTER, role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.DUAL_ALDEHYDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -2.35f, 0.38f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -1.62f, -0.06f),
            AtomNode("o1", -1.62f, -0.96f, "O", AtomRole.OXYGEN),
            AtomNode("h1", -0.90f, 0.38f, "H", AtomRole.NEUTRAL_LABEL),
            AtomNode("plus", 0f, -0.06f, "+", AtomRole.NEUTRAL_LABEL),
            AtomNode("h2", 0.90f, 0.38f, "H", AtomRole.NEUTRAL_LABEL),
            AtomNode("c2", 1.62f, -0.06f),
            AtomNode("o2", 1.62f, -0.96f, "O", AtomRole.OXYGEN),
            AtomNode("r2", 2.35f, 0.38f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("c1", "h1"),
            BondEdge("c1", "o1", BondOrder.DOUBLE_CENTER, AtomRole.OXYGEN),
            BondEdge("h2", "c2"),
            BondEdge("c2", "r2"),
            BondEdge("c2", "o2", BondOrder.DOUBLE_CENTER, AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.KETONE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.6f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.1f),
            AtomNode("o", 0f, -0.95f, "O", AtomRole.OXYGEN),
            AtomNode("r2", C30, 0.6f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "c"),
            BondEdge("c", "r2"),
            BondEdge("c", "o", BondOrder.DOUBLE_CENTER, role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.METHYL_KETONE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -0.92f, 0.58f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.08f),
            AtomNode("o", 0f, -0.96f, "O", AtomRole.OXYGEN),
            AtomNode("me", 0.96f, 0.58f, "CH₃", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "c"),
            BondEdge("c", "me"),
            BondEdge("c", "o", BondOrder.DOUBLE_CENTER, role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.BETA_SUBSTITUTED_KETONE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -2.20f, 0.32f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("cBeta", -1.35f, -0.18f),
            AtomNode("rNew", -1.35f, -1.20f, "R''", AtomRole.ACCENT),
            AtomNode("cAlpha", -0.50f, 0.32f),
            AtomNode("cCarb", 0.35f, -0.18f),
            AtomNode("o", 0.35f, -1.20f, "O", AtomRole.OXYGEN),
            AtomNode("rPrime", 1.22f, 0.32f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r", "cBeta"),
            BondEdge("cBeta", "rNew", role = AtomRole.ACCENT),
            BondEdge("cBeta", "cAlpha"),
            BondEdge("cAlpha", "cCarb"),
            BondEdge("cCarb", "o", BondOrder.DOUBLE_CENTER, role = AtomRole.OXYGEN),
            BondEdge("cCarb", "rPrime")
        )
    )

    FunctionalGroupMotif.CARBOXYLIC_ACID -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30, 0.6f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.1f),
            AtomNode("o", 0f, -0.95f, "O", AtomRole.OXYGEN),
            AtomNode("oh", C30, 0.6f, "OH", AtomRole.OXYGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "oh", role = AtomRole.OXYGEN),
            BondEdge("c", "o", BondOrder.DOUBLE_CENTER, role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.HALOFORM_PRODUCT -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -2.18f, 0.45f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", -1.38f, 0f),
            AtomNode("o", -1.38f, -0.96f, "O", AtomRole.OXYGEN),
            AtomNode("oh", -0.55f, 0.45f, "OH", AtomRole.OXYGEN),
            AtomNode("plus", 0.35f, 0f, "+", AtomRole.NEUTRAL_LABEL),
            AtomNode("chi3", 1.42f, 0f, "CHI₃↓", AtomRole.HALOGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "oh", role = AtomRole.OXYGEN),
            BondEdge("c", "o", BondOrder.DOUBLE_CENTER, role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.ESTER -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30, 0.6f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.1f),
            AtomNode("o", 0f, -0.95f, "O", AtomRole.OXYGEN),
            AtomNode("or", C30, 0.6f, "OR'", AtomRole.OXYGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "or", role = AtomRole.OXYGEN),
            BondEdge("c", "o", BondOrder.DOUBLE_CENTER, role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.ACID_CHLORIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30, 0.6f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.1f),
            AtomNode("o", 0f, -0.95f, "O", AtomRole.OXYGEN),
            AtomNode("cl", C30, 0.6f, "Cl", AtomRole.HALOGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "cl", role = AtomRole.HALOGEN),
            BondEdge("c", "o", BondOrder.DOUBLE_CENTER, role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.ANHYDRIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -1.6f, 0.6f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.85f, 0.1f),
            AtomNode("o1", -0.85f, -0.88f, "O", AtomRole.OXYGEN),
            AtomNode("ob", 0f, 0.6f, "O", AtomRole.OXYGEN),
            AtomNode("c2", 0.85f, 0.1f),
            AtomNode("o2", 0.85f, -0.88f, "O", AtomRole.OXYGEN),
            AtomNode("r2", 1.6f, 0.6f, "R", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("c1", "o1", BondOrder.DOUBLE_CENTER, AtomRole.OXYGEN),
            BondEdge("c1", "ob", role = AtomRole.OXYGEN),
            BondEdge("ob", "c2", role = AtomRole.OXYGEN),
            BondEdge("c2", "o2", BondOrder.DOUBLE_CENTER, AtomRole.OXYGEN),
            BondEdge("c2", "r2")
        )
    )

    FunctionalGroupMotif.ETHER -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.3f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("o", 0f, -0.25f, "O", AtomRole.OXYGEN),
            AtomNode("r2", C30, 0.3f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "o", role = AtomRole.OXYGEN),
            BondEdge("o", "r2", role = AtomRole.OXYGEN)
        )
    )

    is FunctionalGroupMotif.ETHER_CLEAVAGE_PRODUCT -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -1.85f, 0f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("x", -0.88f, 0f, motif.halogen, AtomRole.HALOGEN),
            AtomNode("plus", 0f, 0f, "+", AtomRole.NEUTRAL_LABEL),
            AtomNode("r2", 0.88f, 0f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("oh", 1.88f, 0f, "OH", AtomRole.OXYGEN)
        ),
        bonds = listOf(
            BondEdge("r1", "x", role = AtomRole.HALOGEN),
            BondEdge("r2", "oh", role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.EPOXIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("o", 0f, -0.78f, "O", AtomRole.OXYGEN),
            AtomNode("c1", -0.68f, 0.38f),
            AtomNode("c2", 0.68f, 0.38f),
            AtomNode("r1", -1.48f, 0.78f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("r2", 1.48f, 0.78f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("c1", "c2"),
            BondEdge("c1", "o", role = AtomRole.OXYGEN),
            BondEdge("c2", "o", role = AtomRole.OXYGEN),
            BondEdge("c1", "r1"),
            BondEdge("c2", "r2")
        )
    )

    FunctionalGroupMotif.VICINAL_DIOL -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -1.35f, 0.45f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.52f, 0f),
            AtomNode("c2", 0.52f, 0f),
            AtomNode("r2", 1.35f, 0.45f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("oh1", -0.52f, -0.98f, "OH", AtomRole.OXYGEN),
            AtomNode("oh2", 0.52f, -0.98f, "OH", AtomRole.OXYGEN)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("c1", "c2"),
            BondEdge("c2", "r2"),
            BondEdge("c1", "oh1", BondOrder.WEDGE, AtomRole.OXYGEN),
            BondEdge("c2", "oh2", BondOrder.WEDGE, AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.ENONE -> MotifGraph(
        atoms = listOf(
            AtomNode("c1", -1.5f, 0.25f),
            AtomNode("c2", -0.65f, -0.25f),
            AtomNode("c3", 0.2f, 0.25f),
            AtomNode("o", 0.2f, 1.2f, "O", AtomRole.OXYGEN),
            AtomNode("r", 1.1f, -0.25f, "R", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("c1", "c2", BondOrder.DOUBLE_CENTER),
            BondEdge("c2", "c3"),
            BondEdge("c3", "o", BondOrder.DOUBLE_CENTER, AtomRole.OXYGEN),
            BondEdge("c3", "r")
        )
    )

    FunctionalGroupMotif.ACETAL -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -0.95f, -0.78f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, -0.25f),
            AtomNode("r2", 0.95f, -0.78f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("o1", -0.58f, 0.62f, "O", AtomRole.OXYGEN),
            AtomNode("o2", 0.58f, 0.62f, "O", AtomRole.OXYGEN),
            AtomNode("c2", -0.45f, 1.48f),
            AtomNode("c3", 0.45f, 1.48f)
        ),
        bonds = listOf(
            BondEdge("r1", "c"),
            BondEdge("r2", "c"),
            BondEdge("c", "o1", role = AtomRole.OXYGEN),
            BondEdge("c", "o2", role = AtomRole.OXYGEN),
            BondEdge("o1", "c2", role = AtomRole.OXYGEN),
            BondEdge("o2", "c3", role = AtomRole.OXYGEN),
            BondEdge("c2", "c3")
        )
    )

    FunctionalGroupMotif.TOSYLATE_MESYLATE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30 * 1.4f, 0.35f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.35f, -0.15f),
            AtomNode("ots", 0.68f, 0.35f, "OTs", AtomRole.SULFUR)
        ),
        bonds = listOf(
            BondEdge("r", "c1"),
            BondEdge("c1", "ots", role = AtomRole.SULFUR)
        )
    )

    is FunctionalGroupMotif.SULFONATE_ESTER -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30 * 1.4f, 0.35f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.35f, -0.15f),
            AtomNode("lg", 0.72f, 0.35f, motif.label, AtomRole.SULFUR)
        ),
        bonds = listOf(
            BondEdge("r", "c1"),
            BondEdge("c1", "lg", role = AtomRole.SULFUR)
        )
    )

    FunctionalGroupMotif.SILYL_ETHER -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30 * 1.4f, 0.35f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.35f, -0.15f),
            AtomNode("otms", 0.72f, 0.35f, "OTMS", AtomRole.OXYGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c1"),
            BondEdge("c1", "otms", role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.OZONIDE,
    FunctionalGroupMotif.SECONDARY_OZONIDE -> buildOzonideMotif()

    FunctionalGroupMotif.ENOLATE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -1.45f, 0.45f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.6f, 0f),
            AtomNode("c2", 0.3f, 0.45f),
            AtomNode("oli", -0.6f, -0.98f, "O⁻Li⁺", AtomRole.METAL)
        ),
        bonds = listOf(
            BondEdge("r", "c1"),
            BondEdge("c1", "c2", BondOrder.DOUBLE_CENTER),
            BondEdge("c1", "oli", role = AtomRole.METAL)
        )
    )

    // --- Nitrogen & Sulfur Groups ---
    FunctionalGroupMotif.PRIMARY_AMINE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30 * 1.4f, 0.35f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", -0.3f, -0.15f),
            AtomNode("nh2", 0.7f, 0.35f, "NH₂", AtomRole.NITROGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "nh2", role = AtomRole.NITROGEN)
        )
    )

    FunctionalGroupMotif.SECONDARY_AMINE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.32f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("n", 0f, -0.25f, "NH", AtomRole.NITROGEN),
            AtomNode("r2", C30, 0.32f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "n", role = AtomRole.NITROGEN),
            BondEdge("n", "r2", role = AtomRole.NITROGEN)
        )
    )

    FunctionalGroupMotif.BRANCHED_SECONDARY_AMINE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30 * 1.05f, 0.58f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.05f),
            AtomNode("r2", C30 * 1.05f, 0.58f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("nhr", 0f, -1.00f, "NHR''", AtomRole.NITROGEN)
        ),
        bonds = listOf(
            BondEdge("r1", "c"),
            BondEdge("r2", "c"),
            BondEdge("c", "nhr", role = AtomRole.NITROGEN)
        )
    )

    FunctionalGroupMotif.AMIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30, 0.6f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.1f),
            AtomNode("o", 0f, -0.95f, "O", AtomRole.OXYGEN),
            AtomNode("n", C30, 0.6f, "NH₂", AtomRole.NITROGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "o", BondOrder.DOUBLE_CENTER, AtomRole.OXYGEN),
            BondEdge("c", "n", role = AtomRole.NITROGEN)
        )
    )

    FunctionalGroupMotif.NITRILE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -1.4f, 0f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", -0.4f, 0f),
            AtomNode("n", 0.85f, 0f, "N", AtomRole.NITROGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "n", BondOrder.TRIPLE, AtomRole.NITROGEN)
        )
    )

    FunctionalGroupMotif.IMINE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.6f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.1f),
            AtomNode("n", 0f, -0.95f, "NR'", AtomRole.NITROGEN),
            AtomNode("h", C30, 0.6f, "H", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "c"),
            BondEdge("c", "h"),
            BondEdge("c", "n", BondOrder.DOUBLE_CENTER, AtomRole.NITROGEN)
        )
    )

    FunctionalGroupMotif.OXIME -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.6f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.1f),
            AtomNode("n", 0f, -0.92f, "N", AtomRole.NITROGEN),
            AtomNode("oh", 0.82f, -1.35f, "OH", AtomRole.OXYGEN),
            AtomNode("r2", C30, 0.6f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "c"),
            BondEdge("c", "r2"),
            BondEdge("c", "n", BondOrder.DOUBLE_CENTER, AtomRole.NITROGEN),
            BondEdge("n", "oh", role = AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.NITRO_ALKANE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30 * 1.3f, 0.35f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", -0.25f, -0.15f),
            AtomNode("no2", 0.78f, 0.35f, "NO₂", AtomRole.NITROGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "no2", role = AtomRole.NITROGEN)
        )
    )

    FunctionalGroupMotif.AZIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30 * 1.3f, 0.35f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", -0.25f, -0.15f),
            AtomNode("n3", 0.72f, 0.35f, "N₃", AtomRole.NITROGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "n3", role = AtomRole.NITROGEN)
        )
    )

    FunctionalGroupMotif.THIOL -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30 * 1.3f, 0.35f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", -0.25f, -0.15f),
            AtomNode("sh", 0.72f, 0.35f, "SH", AtomRole.SULFUR)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "sh", role = AtomRole.SULFUR)
        )
    )

    FunctionalGroupMotif.SULFIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.32f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("s", 0f, -0.25f, "S", AtomRole.SULFUR),
            AtomNode("r2", C30, 0.32f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "s", role = AtomRole.SULFUR),
            BondEdge("s", "r2", role = AtomRole.SULFUR)
        )
    )

    FunctionalGroupMotif.SULFOXIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.55f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("s", 0f, 0.05f, "S", AtomRole.SULFUR),
            AtomNode("o", 0f, -0.95f, "O", AtomRole.OXYGEN),
            AtomNode("r2", C30, 0.55f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "s", role = AtomRole.SULFUR),
            BondEdge("s", "r2", role = AtomRole.SULFUR),
            BondEdge("s", "o", BondOrder.DOUBLE_CENTER, AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.SULFONE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.55f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("s", 0f, 0.05f, "S", AtomRole.SULFUR),
            AtomNode("o1", -0.62f, -0.82f, "O", AtomRole.OXYGEN),
            AtomNode("o2", 0.62f, -0.82f, "O", AtomRole.OXYGEN),
            AtomNode("r2", C30, 0.55f, "R'", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r1", "s", role = AtomRole.SULFUR),
            BondEdge("s", "r2", role = AtomRole.SULFUR),
            BondEdge("s", "o1", BondOrder.DOUBLE_CENTER, AtomRole.OXYGEN),
            BondEdge("s", "o2", BondOrder.DOUBLE_CENTER, AtomRole.OXYGEN)
        )
    )

    FunctionalGroupMotif.THIOACETAL -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -0.95f, -0.78f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, -0.25f),
            AtomNode("r2", 0.95f, -0.78f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("s1", -0.62f, 0.62f, "S", AtomRole.SULFUR),
            AtomNode("s2", 0.62f, 0.62f, "S", AtomRole.SULFUR),
            AtomNode("c2", -0.45f, 1.48f),
            AtomNode("c3", 0.45f, 1.48f)
        ),
        bonds = listOf(
            BondEdge("r1", "c"),
            BondEdge("r2", "c"),
            BondEdge("c", "s1", role = AtomRole.SULFUR),
            BondEdge("c", "s2", role = AtomRole.SULFUR),
            BondEdge("s1", "c2", role = AtomRole.SULFUR),
            BondEdge("s2", "c3", role = AtomRole.SULFUR),
            BondEdge("c2", "c3")
        )
    )

    // --- Halogens, Boron & Organometallics ---
    FunctionalGroupMotif.ALKYL_HALIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30 * 1.4f, 0.35f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", -0.3f, -0.15f),
            AtomNode("x", 0.65f, 0.35f, "X", AtomRole.HALOGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "x", role = AtomRole.HALOGEN)
        )
    )

    is FunctionalGroupMotif.PRIMARY_ALKYL_HALIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30 * 1.4f, 0.35f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", -0.3f, -0.15f),
            AtomNode("x", 0.68f, 0.35f, motif.halogen, AtomRole.HALOGEN)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "x", role = AtomRole.HALOGEN)
        )
    )

    is FunctionalGroupMotif.SECONDARY_ALKYL_HALIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.62f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.12f),
            AtomNode("r2", C30, 0.62f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("x", 0f, -0.88f, motif.halogen, AtomRole.HALOGEN)
        ),
        bonds = listOf(
            BondEdge("r1", "c"),
            BondEdge("r2", "c"),
            BondEdge("c", "x", role = AtomRole.HALOGEN)
        )
    )

    is FunctionalGroupMotif.TERTIARY_ALKYL_HALIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -C30, 0.52f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", 0f, 0.02f),
            AtomNode("r2", C30, 0.52f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("r3", 0f, 1.02f, "R\"", AtomRole.NEUTRAL_LABEL),
            AtomNode("x", 0f, -0.95f, motif.halogen, AtomRole.HALOGEN)
        ),
        bonds = listOf(
            BondEdge("r1", "c"),
            BondEdge("r2", "c"),
            BondEdge("r3", "c"),
            BondEdge("c", "x", role = AtomRole.HALOGEN)
        )
    )

    FunctionalGroupMotif.GEM_DIHALIDE -> buildGemDihalide("Cl")
    is FunctionalGroupMotif.GEM_DIHALIDE_PARAM -> buildGemDihalide(motif.halogen)

    FunctionalGroupMotif.VIC_DIHALIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -1.35f, 0.45f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.5f, 0f),
            AtomNode("c2", 0.5f, 0f),
            AtomNode("r2", 1.35f, -0.45f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("x1", -0.5f, -0.95f, "Br", AtomRole.HALOGEN),
            AtomNode("x2", 0.5f, 0.95f, "Br", AtomRole.HALOGEN)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("c1", "c2"),
            BondEdge("c2", "r2"),
            BondEdge("c1", "x1", BondOrder.WEDGE, AtomRole.HALOGEN),
            BondEdge("c2", "x2", BondOrder.DASH, AtomRole.HALOGEN)
        )
    )

    FunctionalGroupMotif.HALOHYDRIN -> MotifGraph(
        atoms = listOf(
            AtomNode("r1", -1.35f, 0.45f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c1", -0.5f, 0f),
            AtomNode("c2", 0.5f, 0f),
            AtomNode("r2", 1.35f, -0.45f, "R'", AtomRole.NEUTRAL_LABEL),
            AtomNode("oh", -0.5f, -0.95f, "OH", AtomRole.OXYGEN),
            AtomNode("x", 0.5f, 0.95f, "X", AtomRole.HALOGEN)
        ),
        bonds = listOf(
            BondEdge("r1", "c1"),
            BondEdge("c1", "c2"),
            BondEdge("c2", "r2"),
            BondEdge("c1", "oh", BondOrder.WEDGE, AtomRole.OXYGEN),
            BondEdge("c2", "x", BondOrder.DASH, AtomRole.HALOGEN)
        )
    )

    FunctionalGroupMotif.GRIGNARD_RMGX -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -1.1f, 0f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", -0.2f, 0f),
            AtomNode("mg", 0.95f, 0f, "MgX", AtomRole.METAL)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "mg", role = AtomRole.METAL)
        )
    )

    FunctionalGroupMotif.ALKYLBORANE -> MotifGraph(
        atoms = listOf(
            AtomNode("r", -C30 * 1.4f, 0.35f, "R", AtomRole.NEUTRAL_LABEL),
            AtomNode("c", -0.3f, -0.15f),
            AtomNode("b", 0.72f, 0.35f, "BH₂", AtomRole.METAL)
        ),
        bonds = listOf(
            BondEdge("r", "c"),
            BondEdge("c", "b", role = AtomRole.METAL)
        )
    )

    // --- Aromatics ---
    FunctionalGroupMotif.BENZENE -> MotifGraph(
        atoms = emptyList(),
        bonds = emptyList(),
        hexagons = listOf(
            HexagonSpec(centerX = 0f, centerY = 0f, radius = 0.95f, startAngleDeg = -90f, doubleEdgeIndices = setOf(0, 2, 4))
        )
    )

    FunctionalGroupMotif.ALKYLARENE -> areneWithSubstituent("R", AtomRole.NEUTRAL_LABEL)
    FunctionalGroupMotif.TOLUENE -> flatAreneWithSubstituent("CH₃", AtomRole.NEUTRAL_LABEL, bondLength = 0.95f)
    FunctionalGroupMotif.ETHYL_BENZENE -> MotifGraph(
        atoms = listOf(
            AtomNode("r0", 0f, 0f),
            AtomNode("ch2", 0.88f, 0f),
            AtomNode("ch3", 1.38f, -0.78f, "CH₃", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r0", "ch2"),
            BondEdge("ch2", "ch3")
        ),
        hexagons = listOf(
            HexagonSpec(centerX = -0.95f, centerY = 0f, radius = 0.95f, startAngleDeg = 0f, doubleEdgeIndices = setOf(0, 2, 4))
        )
    )
    FunctionalGroupMotif.NITROARENE -> areneWithSubstituent("NO₂", AtomRole.NITROGEN)
    FunctionalGroupMotif.ARYL_HALIDE -> areneWithSubstituent("X", AtomRole.HALOGEN)
    FunctionalGroupMotif.PHENOL -> areneWithSubstituent("OH", AtomRole.OXYGEN)
    FunctionalGroupMotif.ANILINE -> areneWithSubstituent("NH₂", AtomRole.NITROGEN)
    FunctionalGroupMotif.BENZOIC_ACID -> areneWithSubstituent("CO₂H", AtomRole.OXYGEN)
    FunctionalGroupMotif.ARYL_SULFONIC_ACID -> areneWithSubstituent("SO₃H", AtomRole.SULFUR)
    FunctionalGroupMotif.DIAZONIUM -> flatAreneWithSubstituent("N₂⁺ Cl⁻", AtomRole.NITROGEN, bondLength = 1.55f)

    FunctionalGroupMotif.ACYL_ARENE -> MotifGraph(
        atoms = listOf(
            AtomNode("r0", 0f, 0f),
            AtomNode("ac", 0.95f, 0f),
            AtomNode("o", 0.95f, -0.98f, "O", AtomRole.OXYGEN),
            AtomNode("me", 0.95f + C30 * 0.95f, S30 * 0.95f, "CH₃", AtomRole.NEUTRAL_LABEL)
        ),
        bonds = listOf(
            BondEdge("r0", "ac"),
            BondEdge("ac", "o", BondOrder.DOUBLE_CENTER, AtomRole.OXYGEN),
            BondEdge("ac", "me")
        ),
        hexagons = listOf(
            HexagonSpec(centerX = -0.95f, centerY = 0f, radius = 0.95f, startAngleDeg = 0f, doubleEdgeIndices = setOf(0, 2, 4))
        )
    )

    FunctionalGroupMotif.BENZYL_HALIDE -> MotifGraph(
        atoms = listOf(
            AtomNode("r0", 0f, -0.95f),
            AtomNode("ch2", 0f, -1.85f),
            AtomNode("br", C30, -2.36f, "Br", AtomRole.HALOGEN)
        ),
        bonds = listOf(
            BondEdge("r0", "ch2"),
            BondEdge("ch2", "br", role = AtomRole.HALOGEN)
        ),
        hexagons = listOf(
            HexagonSpec(centerX = 0f, centerY = 0f, radius = 0.95f, startAngleDeg = -90f, doubleEdgeIndices = setOf(0, 2, 4))
        )
    )

    is FunctionalGroupMotif.GENERIC_SUBSTRATE -> null
}
