package com.example.ui.chemschem

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import com.example.model.ChemicalTool
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class ArrowheadStyle(val label: String) {
    FILLED("Filled"),
    STEALTH("Stealth"),
    OPEN("Open"),
    HOLLOW("Hollow")
}

enum class ArrowType(
    val displayTitle: String,
    val bannerLabel: String
) {
    REACTION_STRAIGHT("Standard Arrow", "Standard Arrow (→)"),
    DOUBLE_ARROW("Double Arrow", "Double Arrow (↔)"),
    REACTION_EQUILIBRIUM("Equilibrium Arrow", "Equilibrium (⇌)"),
    DASHED_FLOW("Dashed Flow Arrow", "Dashed Flow (⇢)"),
    BOLD_ARROW("Bold Arrow", "Bold Arrow (➔)"),
    OPEN_HEAD("Open-Head Arrow", "Open-Head Arrow (⟶)"),
    CALLOUT("Callout Arrow", "Callout Arrow (●→)"),
    MECHANISM_CURVED("Curved Arrow", "Curved Arrow (↷)"),
    ELBOW("Elbow Arrow", "Elbow Arrow (↳)"),
    MANUAL_4PT("4-Pt Arrow", "4-Pt Arrow");

    fun defaultArrowheadStyle(): ArrowheadStyle = when (this) {
        OPEN_HEAD -> ArrowheadStyle.OPEN
        CALLOUT -> ArrowheadStyle.STEALTH
        else -> ArrowheadStyle.FILLED
    }

    fun defaultStrokeWidth(): Float = when (this) {
        BOLD_ARROW -> 7.5f
        CALLOUT -> 3.5f
        else -> 4f
    }

    val supportsCustomArrowheadStyle: Boolean
        get() = this != REACTION_EQUILIBRIUM
}

data class VectorArrow(
    val start: Offset,
    val end: Offset,
    val type: ArrowType,
    val id: String = UUID.randomUUID().toString(),
    val color: Color = Color(0xFF0F172A),
    val strokeWidth: Float = type.defaultStrokeWidth(),
    val alpha: Float = 1f,
    val arrowheadStyle: ArrowheadStyle = type.defaultArrowheadStyle(),
    val controlPoints: List<Offset> = emptyList(),
    val elbowHorizontalFirst: Boolean? = null
) {
    /**
     * Returns the 4 control points for [ArrowType.MANUAL_4PT].
     * Falls back to 4 collinear points along [start]..[end] if [controlPoints] is missing.
     */
    fun resolvedFourPoints(): List<Offset> {
        if (controlPoints.size == 4) return controlPoints
        return listOf(
            start,
            Offset(start.x + (end.x - start.x) / 3f, start.y + (end.y - start.y) / 3f),
            Offset(start.x + (end.x - start.x) * 2f / 3f, start.y + (end.y - start.y) * 2f / 3f),
            end
        )
    }
}

fun ChemicalTool.toVectorArrowType(): ArrowType? = when (this) {
    ChemicalTool.ArrowRight -> ArrowType.REACTION_STRAIGHT
    ChemicalTool.DoubleArrow -> ArrowType.DOUBLE_ARROW
    ChemicalTool.Equilibrium -> ArrowType.REACTION_EQUILIBRIUM
    ChemicalTool.DashedFlowArrow -> ArrowType.DASHED_FLOW
    ChemicalTool.BoldArrow -> ArrowType.BOLD_ARROW
    ChemicalTool.OpenHeadArrow -> ArrowType.OPEN_HEAD
    ChemicalTool.CalloutArrow -> ArrowType.CALLOUT
    ChemicalTool.CurvedArrow -> ArrowType.MECHANISM_CURVED
    ChemicalTool.ElbowArrow -> ArrowType.ELBOW
    ChemicalTool.FourPtArrow -> ArrowType.MANUAL_4PT
    else -> null
}

/**
 * Shared control point for [ArrowType.MECHANISM_CURVED] so drawing, hit-testing,
 * and high-res export agree exactly. Curves upward/clockwise relative to a
 * left-to-right drag vector in screen coordinates (+Y down).
 */
fun curvedArrowControlPoint(start: Offset, end: Offset): Offset {
    val delta = end - start
    val dist = delta.getDistance()
    val mid = (start + end) * 0.5f
    if (dist < 1e-4f) return mid
    val upNormal = Offset(delta.y / dist, -delta.x / dist)
    return mid + upNormal * (dist * 0.35f)
}

/**
 * Shared 90° L-shaped corner point for [ArrowType.ELBOW].
 * Routes horizontal-then-vertical when horizontal span >= vertical span,
 * or vertical-then-horizontal otherwise, unless explicitly overridden.
 */
fun elbowCornerPoint(
    start: Offset,
    end: Offset,
    horizontalFirstOverride: Boolean? = null
): Offset {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val horizontalFirst = horizontalFirstOverride ?: (abs(dx) >= abs(dy))
    return if (horizontalFirst) {
        Offset(end.x, start.y)
    } else {
        Offset(start.x, end.y)
    }
}

/**
 * Catmull-Rom cubic Bezier segments (matching MolSketch's tension = 0.25f)
 * passing smoothly through all 4 tapped points P0 -> P1 -> P2 -> P3.
 */
data class CubicSegment(
    val p0: Offset,
    val c1: Offset,
    val c2: Offset,
    val p1: Offset
)

fun computeCatmullRomSegments(points: List<Offset>, tension: Float = 0.25f): List<CubicSegment> {
    if (points.size < 2) return emptyList()
    val n = points.size
    val tangents = List(n) { idx ->
        when (idx) {
            0 -> Offset((points[1].x - points[0].x) * tension, (points[1].y - points[0].y) * tension)
            n - 1 -> Offset((points[n - 1].x - points[n - 2].x) * tension, (points[n - 1].y - points[n - 2].y) * tension)
            else -> Offset((points[idx + 1].x - points[idx - 1].x) * tension, (points[idx + 1].y - points[idx - 1].y) * tension)
        }
    }
    return List(n - 1) { i ->
        val pi = points[i]
        val piNext = points[i + 1]
        val ti = tangents[i]
        val tiNext = tangents[i + 1]
        CubicSegment(
            p0 = pi,
            c1 = Offset(pi.x + ti.x, pi.y + ti.y),
            c2 = Offset(piNext.x - tiNext.x, piNext.y - tiNext.y),
            p1 = piNext
        )
    }
}

fun evalCubicBezier(seg: CubicSegment, t: Float): Offset {
    val u = 1f - t
    val u2 = u * u
    val t2 = t * t
    return Offset(
        x = u2 * u * seg.p0.x + 3f * u2 * t * seg.c1.x + 3f * u * t2 * seg.c2.x + t2 * t * seg.p1.x,
        y = u2 * u * seg.p0.y + 3f * u2 * t * seg.c1.y + 3f * u * t2 * seg.c2.y + t2 * t * seg.p1.y
    )
}

/**
 * Splits a cubic Bezier segment at [t] in (0, 1] and returns the left sub-segment [0..t]
 * via de Casteljau's algorithm so shaft shortening preserves the exact curve geometry.
 */
private fun splitCubicLeft(seg: CubicSegment, t: Float): CubicSegment {
    val q0 = Offset.lerp(seg.p0, seg.c1, t)
    val q1 = Offset.lerp(seg.c1, seg.c2, t)
    val q2 = Offset.lerp(seg.c2, seg.p1, t)
    val r0 = Offset.lerp(q0, q1, t)
    val r1 = Offset.lerp(q1, q2, t)
    val s0 = Offset.lerp(r0, r1, t)
    return CubicSegment(seg.p0, q0, r0, s0)
}

private fun Offset.Companion.lerp(a: Offset, b: Offset, t: Float): Offset =
    Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

private fun splitQuadraticLeft(p0: Offset, ctrl: Offset, p1: Offset, t: Float): Pair<Offset, Offset> {
    val q0 = Offset.lerp(p0, ctrl, t)
    val q1 = Offset.lerp(ctrl, p1, t)
    val r = Offset.lerp(q0, q1, t)
    return q0 to r
}

/**
 * Gently snaps straight arrows within ~6° of cardinal axes (0°, 90°, 180°, 270°)
 * while leaving curved, elbow, and 4-pt arrows unconstrained.
 */
fun snapArrowEndpoint(start: Offset, end: Offset, type: ArrowType): Offset {
    if (type == ArrowType.MECHANISM_CURVED || type == ArrowType.ELBOW || type == ArrowType.MANUAL_4PT) {
        return end
    }
    val delta = end - start
    val dist = delta.getDistance()
    if (dist < 4f) return end
    val angleDeg = Math.toDegrees(atan2(delta.y.toDouble(), delta.x.toDouble()))
    val cardinals = doubleArrayOf(0.0, 90.0, 180.0, -180.0, -90.0)
    for (target in cardinals) {
        if (abs(angleDeg - target) <= 6.0) {
            val rad = Math.toRadians(target)
            return Offset(
                x = start.x + (cos(rad) * dist).toFloat(),
                y = start.y + (sin(rad) * dist).toFloat()
            )
        }
    }
    return end
}

/**
 * Rotates and/or scales a [VectorArrow] around its geometric center so all endpoints
 * and control points stay synchronized for hit-testing, dragging, and export.
 */
fun transformVectorArrowAroundCenter(
    arrow: VectorArrow,
    rotationDeltaDeg: Float = 0f,
    scaleFactor: Float = 1f
): VectorArrow {
    val fourPts = if (arrow.type == ArrowType.MANUAL_4PT) arrow.resolvedFourPoints() else null
    val center = if (fourPts != null) {
        val minX = fourPts.minOf { it.x }
        val maxX = fourPts.maxOf { it.x }
        val minY = fourPts.minOf { it.y }
        val maxY = fourPts.maxOf { it.y }
        Offset((minX + maxX) * 0.5f, (minY + maxY) * 0.5f)
    } else {
        (arrow.start + arrow.end) * 0.5f
    }

    val rad = Math.toRadians(rotationDeltaDeg.toDouble())
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()

    fun transformPt(pt: Offset): Offset {
        val rel = pt - center
        val rx = (rel.x * cosA - rel.y * sinA) * scaleFactor
        val ry = (rel.x * sinA + rel.y * cosA) * scaleFactor
        return Offset(center.x + rx, center.y + ry)
    }

    if (fourPts != null) {
        val transformed = fourPts.map { transformPt(it) }
        val spanX = transformed.maxOf { it.x } - transformed.minOf { it.x }
        val spanY = transformed.maxOf { it.y } - transformed.minOf { it.y }
        val span = sqrt(spanX * spanX + spanY * spanY)
        if (span < 28f || span > 1800f) return arrow
        return arrow.copy(
            start = transformed.first(),
            end = transformed.last(),
            controlPoints = transformed
        )
    }

    val newStart = transformPt(arrow.start)
    val newEnd = transformPt(arrow.end)
    val newDist = (newEnd - newStart).getDistance()
    if (newDist < 28f || newDist > 1800f) return arrow
    return arrow.copy(start = newStart, end = newEnd)
}

fun shiftVectorArrow(arrow: VectorArrow, delta: Offset): VectorArrow {
    return arrow.copy(
        start = arrow.start + delta,
        end = arrow.end + delta,
        controlPoints = arrow.controlPoints.map { it + delta }
    )
}

private fun distancePointToSegment(pt: Offset, a: Offset, b: Offset): Float {
    val ab = b - a
    val lenSq = ab.x * ab.x + ab.y * ab.y
    if (lenSq < 1e-4f) return (pt - a).getDistance()
    val t = (((pt.x - a.x) * ab.x + (pt.y - a.y) * ab.y) / lenSq).coerceIn(0f, 1f)
    val proj = Offset(a.x + t * ab.x, a.y + t * ab.y)
    return (pt - proj).getDistance()
}

fun hitTestVectorArrow(touch: Offset, arrow: VectorArrow, threshold: Float = 28f): Boolean {
    return when (arrow.type) {
        ArrowType.REACTION_STRAIGHT,
        ArrowType.DOUBLE_ARROW,
        ArrowType.REACTION_EQUILIBRIUM,
        ArrowType.DASHED_FLOW,
        ArrowType.BOLD_ARROW,
        ArrowType.OPEN_HEAD,
        ArrowType.CALLOUT ->
            distancePointToSegment(touch, arrow.start, arrow.end) <= threshold

        ArrowType.MECHANISM_CURVED -> {
            val dist = (arrow.end - arrow.start).getDistance()
            if (dist < 4f) return (touch - arrow.start).getDistance() <= threshold
            val control = curvedArrowControlPoint(arrow.start, arrow.end)
            var prev = arrow.start
            for (i in 1..16) {
                val t = i / 16f
                val oneMinusT = 1f - t
                val cur = Offset(
                    x = oneMinusT * oneMinusT * arrow.start.x + 2f * oneMinusT * t * control.x + t * t * arrow.end.x,
                    y = oneMinusT * oneMinusT * arrow.start.y + 2f * oneMinusT * t * control.y + t * t * arrow.end.y
                )
                if (distancePointToSegment(touch, prev, cur) <= threshold) return true
                prev = cur
            }
            false
        }

        ArrowType.ELBOW -> {
            val corner = elbowCornerPoint(arrow.start, arrow.end, arrow.elbowHorizontalFirst)
            distancePointToSegment(touch, arrow.start, corner) <= threshold ||
                distancePointToSegment(touch, corner, arrow.end) <= threshold
        }

        ArrowType.MANUAL_4PT -> {
            val pts = arrow.resolvedFourPoints()
            val segments = computeCatmullRomSegments(pts)
            for (seg in segments) {
                var prev = seg.p0
                for (step in 1..12) {
                    val cur = evalCubicBezier(seg, step / 12f)
                    if (distancePointToSegment(touch, prev, cur) <= threshold) return true
                    prev = cur
                }
            }
            false
        }
    }
}

private fun arrowheadMetrics(
    type: ArrowType,
    strokeWidthPx: Float,
    maxHeadLen: Float
): Pair<Float, Float> {
    val baseHeadLen = when (type) {
        ArrowType.BOLD_ARROW -> 24f + strokeWidthPx * 1.75f
        ArrowType.CALLOUT -> 20f + strokeWidthPx * 1.5f
        else -> 20f + strokeWidthPx * 1.5f
    }
    val headLength = baseHeadLen.coerceAtMost(maxHeadLen.coerceAtLeast(10f))
    val headAngleRad = Math.toRadians(27.0).toFloat()
    return headLength to headAngleRad
}

private fun shaftInsetForHead(
    style: ArrowheadStyle,
    headLength: Float,
    headAngleRad: Float,
    strokeWidthPx: Float
): Float {
    val baseProjection = headLength * cos(headAngleRad)
    return when (style) {
        ArrowheadStyle.FILLED -> baseProjection * 0.72f
        ArrowheadStyle.STEALTH -> baseProjection * 0.58f
        ArrowheadStyle.HOLLOW -> baseProjection * 0.92f
        ArrowheadStyle.OPEN -> (strokeWidthPx * 0.45f).coerceAtMost(headLength * 0.35f)
    }
}

private fun DrawScope.drawComposeArrowhead(
    tip: Offset,
    angle: Float,
    headLength: Float,
    headAngleRad: Float,
    style: ArrowheadStyle,
    color: Color,
    strokeWidthPx: Float,
    alpha: Float
) {
    val wingLen = if (style == ArrowheadStyle.STEALTH) headLength * 1.12f else headLength
    val wingAngle = if (style == ArrowheadStyle.STEALTH) Math.toRadians(23.0).toFloat() else headAngleRad
    val wing1 = Offset(
        x = tip.x - wingLen * cos(angle - wingAngle),
        y = tip.y - wingLen * sin(angle - wingAngle)
    )
    val wing2 = Offset(
        x = tip.x - wingLen * cos(angle + wingAngle),
        y = tip.y - wingLen * sin(angle + wingAngle)
    )
    when (style) {
        ArrowheadStyle.FILLED -> {
            val headPath = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(wing1.x, wing1.y)
                lineTo(wing2.x, wing2.y)
                close()
            }
            drawPath(path = headPath, color = color, style = Fill)
            drawPath(
                path = headPath,
                color = color,
                style = Stroke(
                    width = (strokeWidthPx * 0.45f).coerceAtLeast(1.5f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
        ArrowheadStyle.STEALTH -> {
            val notch = Offset(
                x = tip.x - wingLen * 0.62f * cos(angle),
                y = tip.y - wingLen * 0.62f * sin(angle)
            )
            val headPath = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(wing1.x, wing1.y)
                lineTo(notch.x, notch.y)
                lineTo(wing2.x, wing2.y)
                close()
            }
            drawPath(path = headPath, color = color, style = Fill)
            drawPath(
                path = headPath,
                color = color,
                style = Stroke(
                    width = (strokeWidthPx * 0.4f).coerceAtLeast(1.2f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
        ArrowheadStyle.OPEN -> {
            val headPath = Path().apply {
                moveTo(wing1.x, wing1.y)
                lineTo(tip.x, tip.y)
                lineTo(wing2.x, wing2.y)
            }
            drawPath(
                path = headPath,
                color = color,
                style = Stroke(
                    width = strokeWidthPx.coerceAtLeast(2.2f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
        ArrowheadStyle.HOLLOW -> {
            val headPath = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(wing1.x, wing1.y)
                lineTo(wing2.x, wing2.y)
                close()
            }
            drawPath(path = headPath, color = Color.White.copy(alpha = alpha), style = Fill)
            drawPath(
                path = headPath,
                color = color,
                style = Stroke(
                    width = (strokeWidthPx * 0.85f).coerceAtLeast(2f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

fun DrawScope.drawVectorArrow(
    arrow: VectorArrow,
    isSelected: Boolean = false,
    isPreview: Boolean = false
) {
    val start = arrow.start
    val end = arrow.end
    val delta = end - start
    val distance = sqrt(delta.x * delta.x + delta.y * delta.y)

    val isMultiPoint = arrow.type == ArrowType.MANUAL_4PT
    if (!isMultiPoint && distance < 6f) return

    val effectiveAlpha = if (isPreview) 0.85f else arrow.alpha.coerceIn(0f, 1f)
    val strokeColor = if (isPreview) {
        Color(0xFF2563EB).copy(alpha = effectiveAlpha)
    } else {
        arrow.color.copy(alpha = effectiveAlpha)
    }
    val strokeWidthPx = arrow.strokeWidth.coerceIn(1.5f, 16f)

    val drawHighlightHalo = isSelected && !isPreview
    val haloColor = Color(0xFF2563EB).copy(alpha = 0.22f)
    val haloWidth = strokeWidthPx + 10f

    val maxHeadBound = when (arrow.type) {
        ArrowType.DOUBLE_ARROW -> distance * 0.34f
        ArrowType.MANUAL_4PT -> 44f
        else -> distance * 0.44f
    }
    val (headLength, headAngle) = arrowheadMetrics(arrow.type, strokeWidthPx, maxHeadBound)
    val headInset = shaftInsetForHead(arrow.arrowheadStyle, headLength, headAngle, strokeWidthPx)

    when (arrow.type) {
        ArrowType.REACTION_STRAIGHT,
        ArrowType.BOLD_ARROW,
        ArrowType.OPEN_HEAD -> {
            val angle = atan2(delta.y, delta.x)
            val shaftEnd = Offset(
                x = end.x - cos(angle) * headInset,
                y = end.y - sin(angle) * headInset
            )
            if (drawHighlightHalo) {
                drawLine(haloColor, start, shaftEnd, strokeWidth = haloWidth, cap = StrokeCap.Round)
            }
            drawLine(strokeColor, start, shaftEnd, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
            drawComposeArrowhead(end, angle, headLength, headAngle, arrow.arrowheadStyle, strokeColor, strokeWidthPx, effectiveAlpha)
        }

        ArrowType.DOUBLE_ARROW -> {
            val angle = atan2(delta.y, delta.x)
            val cosA = cos(angle)
            val sinA = sin(angle)
            val safeInset = headInset.coerceAtMost(distance * 0.38f)
            val shaftStart = Offset(start.x + cosA * safeInset, start.y + sinA * safeInset)
            val shaftEnd = Offset(end.x - cosA * safeInset, end.y - sinA * safeInset)
            if (drawHighlightHalo) {
                drawLine(haloColor, shaftStart, shaftEnd, strokeWidth = haloWidth, cap = StrokeCap.Round)
            }
            drawLine(strokeColor, shaftStart, shaftEnd, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
            drawComposeArrowhead(end, angle, headLength, headAngle, arrow.arrowheadStyle, strokeColor, strokeWidthPx, effectiveAlpha)
            drawComposeArrowhead(start, angle + PI.toFloat(), headLength, headAngle, arrow.arrowheadStyle, strokeColor, strokeWidthPx, effectiveAlpha)
        }

        ArrowType.DASHED_FLOW -> {
            val angle = atan2(delta.y, delta.x)
            val shaftEnd = Offset(
                x = end.x - cos(angle) * headInset,
                y = end.y - sin(angle) * headInset
            )
            val dashOn = (strokeWidthPx * 3.0f).coerceAtLeast(10f)
            val dashOff = (strokeWidthPx * 2.1f).coerceAtLeast(7f)
            val dashPath = Path().apply {
                moveTo(start.x, start.y)
                lineTo(shaftEnd.x, shaftEnd.y)
            }
            if (drawHighlightHalo) {
                drawPath(dashPath, haloColor, style = Stroke(width = haloWidth, cap = StrokeCap.Round))
            }
            drawPath(
                path = dashPath,
                color = strokeColor,
                style = Stroke(
                    width = strokeWidthPx,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashOn, dashOff), 0f)
                )
            )
            drawComposeArrowhead(end, angle, headLength, headAngle, arrow.arrowheadStyle, strokeColor, strokeWidthPx, effectiveAlpha)
        }

        ArrowType.CALLOUT -> {
            val angle = atan2(delta.y, delta.x)
            val dotRadius = (strokeWidthPx * 1.45f).coerceIn(5.5f, 13f)
            val shaftEnd = Offset(
                x = end.x - cos(angle) * headInset,
                y = end.y - sin(angle) * headInset
            )
            if (drawHighlightHalo) {
                drawCircle(haloColor, radius = dotRadius + 5f, center = start)
                drawLine(haloColor, start, shaftEnd, strokeWidth = haloWidth, cap = StrokeCap.Round)
            }
            drawLine(strokeColor, start, shaftEnd, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
            drawCircle(color = strokeColor, radius = dotRadius, center = start)
            drawComposeArrowhead(end, angle, headLength, headAngle, arrow.arrowheadStyle, strokeColor, strokeWidthPx, effectiveAlpha)
        }

        ArrowType.REACTION_EQUILIBRIUM -> {
            val u = delta / distance
            val upNormal = Offset(u.y, -u.x)
            val downNormal = Offset(-u.y, u.x)
            val halfGap = 5.5f + strokeWidthPx * 0.5f
            val harpoonLen = (18f + strokeWidthPx * 1.2f).coerceAtMost(distance * 0.38f)
            val harpoonAngleRad = Math.toRadians(28.0)
            val cosA = cos(harpoonAngleRad).toFloat()
            val sinA = sin(harpoonAngleRad).toFloat()
            val shaftStroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)

            val topStart = start + upNormal * halfGap
            val topEnd = end + upNormal * halfGap
            val topBarbTip = topEnd + (Offset(-u.x, -u.y) * cosA + upNormal * sinA) * harpoonLen
            val topPath = Path().apply {
                moveTo(topStart.x, topStart.y)
                lineTo(topEnd.x, topEnd.y)
                lineTo(topBarbTip.x, topBarbTip.y)
            }

            val botEnd = end + downNormal * halfGap
            val botStart = start + downNormal * halfGap
            val botBarbTip = botStart + (u * cosA + downNormal * sinA) * harpoonLen
            val botPath = Path().apply {
                moveTo(botEnd.x, botEnd.y)
                lineTo(botStart.x, botStart.y)
                lineTo(botBarbTip.x, botBarbTip.y)
            }

            if (drawHighlightHalo) {
                val haloStroke = Stroke(width = haloWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawPath(path = topPath, color = haloColor, style = haloStroke)
                drawPath(path = botPath, color = haloColor, style = haloStroke)
            }
            drawPath(path = topPath, color = strokeColor, style = shaftStroke)
            drawPath(path = botPath, color = strokeColor, style = shaftStroke)
        }

        ArrowType.MECHANISM_CURVED -> {
            val control = curvedArrowControlPoint(start, end)
            val tangentVec = end - control
            val tangentAngle = atan2(tangentVec.y, tangentVec.x)
            val approxCurveLen = ((control - start).getDistance() + (end - control).getDistance()).coerceAtLeast(1f)
            val tSplit = (1f - (headInset / approxCurveLen)).coerceIn(0.6f, 1f)
            val (subCtrl, subEnd) = splitQuadraticLeft(start, control, end, tSplit)

            val curvePath = Path().apply {
                moveTo(start.x, start.y)
                quadraticBezierTo(subCtrl.x, subCtrl.y, subEnd.x, subEnd.y)
            }
            if (drawHighlightHalo) {
                drawPath(curvePath, haloColor, style = Stroke(width = haloWidth, cap = StrokeCap.Round))
            }
            drawPath(curvePath, strokeColor, style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round))
            drawComposeArrowhead(end, tangentAngle, headLength, headAngle, arrow.arrowheadStyle, strokeColor, strokeWidthPx, effectiveAlpha)
        }

        ArrowType.ELBOW -> {
            val corner = elbowCornerPoint(start, end, arrow.elbowHorizontalFirst)
            val leg2 = end - corner
            val leg2Len = leg2.getDistance()
            val (angle, elbowPath) = if (leg2Len >= 6f) {
                val dirAngle = atan2(leg2.y, leg2.x)
                val safeInset = headInset.coerceAtMost(leg2Len * 0.72f)
                val shaftEnd = Offset(end.x - cos(dirAngle) * safeInset, end.y - sin(dirAngle) * safeInset)
                val p = Path().apply {
                    moveTo(start.x, start.y)
                    lineTo(corner.x, corner.y)
                    lineTo(shaftEnd.x, shaftEnd.y)
                }
                dirAngle to p
            } else {
                val dirAngle = atan2(delta.y, delta.x)
                val shaftEnd = Offset(end.x - cos(dirAngle) * headInset, end.y - sin(dirAngle) * headInset)
                val p = Path().apply {
                    moveTo(start.x, start.y)
                    lineTo(shaftEnd.x, shaftEnd.y)
                }
                dirAngle to p
            }
            if (drawHighlightHalo) {
                drawPath(elbowPath, haloColor, style = Stroke(width = haloWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            drawPath(elbowPath, strokeColor, style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawComposeArrowhead(end, angle, headLength, headAngle, arrow.arrowheadStyle, strokeColor, strokeWidthPx, effectiveAlpha)
        }

        ArrowType.MANUAL_4PT -> {
            val pts = arrow.resolvedFourPoints()
            val segs = computeCatmullRomSegments(pts)
            if (segs.isEmpty()) return

            val lastSeg = segs.last()
            val p3 = pts[3]
            val p2 = pts[2]
            val endTangent = Offset(p3.x - lastSeg.c2.x, p3.y - lastSeg.c2.y)
            val fallbackTangent = p3 - p2
            val effectiveTan = if (endTangent.getDistance() > 1e-3f) endTangent else fallbackTangent
            val tanDist = effectiveTan.getDistance()
            if (tanDist < 1e-3f) return
            val tangentAngle = atan2(effectiveTan.y, effectiveTan.x)

            val lastSegLen = ((lastSeg.c1 - lastSeg.p0).getDistance() + (lastSeg.c2 - lastSeg.c1).getDistance() + (lastSeg.p1 - lastSeg.c2).getDistance()).coerceAtLeast(1f)
            val adjustedHeadLen = (20f + strokeWidthPx * 1.5f).coerceAtMost((lastSegLen * 0.85f).coerceAtLeast(16f))
            val adjustedInset = shaftInsetForHead(arrow.arrowheadStyle, adjustedHeadLen, headAngle, strokeWidthPx)
            val tSplit = (1f - (adjustedInset / lastSegLen)).coerceIn(0.55f, 1f)
            val trimmedLast = splitCubicLeft(lastSeg, tSplit)

            val curvePath = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (i in 0 until segs.lastIndex) {
                    val s = segs[i]
                    cubicTo(s.c1.x, s.c1.y, s.c2.x, s.c2.y, s.p1.x, s.p1.y)
                }
                cubicTo(trimmedLast.c1.x, trimmedLast.c1.y, trimmedLast.c2.x, trimmedLast.c2.y, trimmedLast.p1.x, trimmedLast.p1.y)
            }

            if (drawHighlightHalo) {
                drawPath(curvePath, haloColor, style = Stroke(width = haloWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            drawPath(curvePath, strokeColor, style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawComposeArrowhead(p3, tangentAngle, adjustedHeadLen, headAngle, arrow.arrowheadStyle, strokeColor, strokeWidthPx, effectiveAlpha)
        }
    }

    if (isSelected || isPreview) {
        val handleColor = Color(0xFF2563EB)
        val handles = if (arrow.type == ArrowType.MANUAL_4PT) arrow.resolvedFourPoints() else listOf(start, end)
        for (pt in handles) {
            drawCircle(color = Color.White, radius = 9f, center = pt)
            drawCircle(color = handleColor, radius = 9f, center = pt, style = Stroke(width = 2.5f))
        }
    }
}

/**
 * High-resolution off-screen Android [Canvas] renderer matching [drawVectorArrow]
 * across all 10 [ArrowType]s and all 4 [ArrowheadStyle]s for PNG Gallery export.
 */
fun drawVectorArrowOnAndroidCanvas(
    canvas: Canvas,
    arrow: VectorArrow,
    offsetX: Float,
    offsetY: Float
) {
    val start = Offset(arrow.start.x + offsetX, arrow.start.y + offsetY)
    val end = Offset(arrow.end.x + offsetX, arrow.end.y + offsetY)
    val delta = end - start
    val distance = delta.getDistance()
    if (arrow.type != ArrowType.MANUAL_4PT && distance < 6f) return

    val strokeWidthPx = arrow.strokeWidth.coerceIn(1.5f, 16f)
    val colorInt = arrow.color.toArgb()
    val alphaInt = (arrow.alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        alpha = alphaInt
        strokeWidth = strokeWidthPx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.STROKE
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        alpha = alphaInt
        strokeWidth = (strokeWidthPx * 0.45f).coerceAtLeast(1.5f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.FILL_AND_STROKE
    }
    val whiteFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        alpha = alphaInt
        style = Paint.Style.FILL
    }
    val hollowOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        alpha = alphaInt
        strokeWidth = (strokeWidthPx * 0.85f).coerceAtLeast(2f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.STROKE
    }

    val maxHeadBound = when (arrow.type) {
        ArrowType.DOUBLE_ARROW -> distance * 0.34f
        ArrowType.MANUAL_4PT -> 44f
        else -> distance * 0.44f
    }
    val (headLength, headAngle) = arrowheadMetrics(arrow.type, strokeWidthPx, maxHeadBound)
    val headInset = shaftInsetForHead(arrow.arrowheadStyle, headLength, headAngle, strokeWidthPx)

    fun drawAndroidHead(tip: Offset, angle: Float, headLen: Float) {
        val wingLen = if (arrow.arrowheadStyle == ArrowheadStyle.STEALTH) headLen * 1.12f else headLen
        val wingAngle = if (arrow.arrowheadStyle == ArrowheadStyle.STEALTH) Math.toRadians(23.0).toFloat() else headAngle
        val w1x = tip.x - wingLen * cos(angle - wingAngle)
        val w1y = tip.y - wingLen * sin(angle - wingAngle)
        val w2x = tip.x - wingLen * cos(angle + wingAngle)
        val w2y = tip.y - wingLen * sin(angle + wingAngle)

        when (arrow.arrowheadStyle) {
            ArrowheadStyle.FILLED -> {
                val p = android.graphics.Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(w1x, w1y)
                    lineTo(w2x, w2y)
                    close()
                }
                canvas.drawPath(p, fillPaint)
            }
            ArrowheadStyle.STEALTH -> {
                val nx = tip.x - wingLen * 0.62f * cos(angle)
                val ny = tip.y - wingLen * 0.62f * sin(angle)
                val p = android.graphics.Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(w1x, w1y)
                    lineTo(nx, ny)
                    lineTo(w2x, w2y)
                    close()
                }
                canvas.drawPath(p, fillPaint)
            }
            ArrowheadStyle.OPEN -> {
                val p = android.graphics.Path().apply {
                    moveTo(w1x, w1y)
                    lineTo(tip.x, tip.y)
                    lineTo(w2x, w2y)
                }
                val openPaint = Paint(strokePaint).apply {
                    strokeWidth = strokeWidthPx.coerceAtLeast(2.2f)
                }
                canvas.drawPath(p, openPaint)
            }
            ArrowheadStyle.HOLLOW -> {
                val p = android.graphics.Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(w1x, w1y)
                    lineTo(w2x, w2y)
                    close()
                }
                canvas.drawPath(p, whiteFillPaint)
                canvas.drawPath(p, hollowOutlinePaint)
            }
        }
    }

    when (arrow.type) {
        ArrowType.REACTION_STRAIGHT,
        ArrowType.BOLD_ARROW,
        ArrowType.OPEN_HEAD -> {
            val angle = atan2(delta.y, delta.x)
            val shaftEndX = end.x - cos(angle) * headInset
            val shaftEndY = end.y - sin(angle) * headInset
            canvas.drawLine(start.x, start.y, shaftEndX, shaftEndY, strokePaint)
            drawAndroidHead(end, angle, headLength)
        }

        ArrowType.DOUBLE_ARROW -> {
            val angle = atan2(delta.y, delta.x)
            val cosA = cos(angle)
            val sinA = sin(angle)
            val safeInset = headInset.coerceAtMost(distance * 0.38f)
            canvas.drawLine(
                start.x + cosA * safeInset,
                start.y + sinA * safeInset,
                end.x - cosA * safeInset,
                end.y - sinA * safeInset,
                strokePaint
            )
            drawAndroidHead(end, angle, headLength)
            drawAndroidHead(start, angle + PI.toFloat(), headLength)
        }

        ArrowType.DASHED_FLOW -> {
            val angle = atan2(delta.y, delta.x)
            val shaftEndX = end.x - cos(angle) * headInset
            val shaftEndY = end.y - sin(angle) * headInset
            val dashOn = (strokeWidthPx * 3.0f).coerceAtLeast(10f)
            val dashOff = (strokeWidthPx * 2.1f).coerceAtLeast(7f)
            val dashPaint = Paint(strokePaint).apply {
                pathEffect = DashPathEffect(floatArrayOf(dashOn, dashOff), 0f)
            }
            val dashPath = android.graphics.Path().apply {
                moveTo(start.x, start.y)
                lineTo(shaftEndX, shaftEndY)
            }
            canvas.drawPath(dashPath, dashPaint)
            drawAndroidHead(end, angle, headLength)
        }

        ArrowType.CALLOUT -> {
            val angle = atan2(delta.y, delta.x)
            val dotRadius = (strokeWidthPx * 1.45f).coerceIn(5.5f, 13f)
            val shaftEndX = end.x - cos(angle) * headInset
            val shaftEndY = end.y - sin(angle) * headInset
            canvas.drawLine(start.x, start.y, shaftEndX, shaftEndY, strokePaint)
            val dotPaint = Paint(fillPaint).apply { style = Paint.Style.FILL }
            canvas.drawCircle(start.x, start.y, dotRadius, dotPaint)
            drawAndroidHead(end, angle, headLength)
        }

        ArrowType.REACTION_EQUILIBRIUM -> {
            val ux = delta.x / distance
            val uy = delta.y / distance
            val upNx = uy
            val upNy = -ux
            val downNx = -uy
            val downNy = ux
            val halfGap = 5.5f + strokeWidthPx * 0.5f
            val harpoonLen = (18f + strokeWidthPx * 1.2f).coerceAtMost(distance * 0.38f)
            val harpoonAngleRad = Math.toRadians(28.0)
            val cosA = cos(harpoonAngleRad).toFloat()
            val sinA = sin(harpoonAngleRad).toFloat()

            val topStartX = start.x + upNx * halfGap
            val topStartY = start.y + upNy * halfGap
            val topEndX = end.x + upNx * halfGap
            val topEndY = end.y + upNy * halfGap
            val topBarbX = topEndX + (-ux * cosA + upNx * sinA) * harpoonLen
            val topBarbY = topEndY + (-uy * cosA + upNy * sinA) * harpoonLen
            val topPath = android.graphics.Path().apply {
                moveTo(topStartX, topStartY)
                lineTo(topEndX, topEndY)
                lineTo(topBarbX, topBarbY)
            }
            canvas.drawPath(topPath, strokePaint)

            val botEndX = end.x + downNx * halfGap
            val botEndY = end.y + downNy * halfGap
            val botStartX = start.x + downNx * halfGap
            val botStartY = start.y + downNy * halfGap
            val botBarbX = botStartX + (ux * cosA + downNx * sinA) * harpoonLen
            val botBarbY = botStartY + (uy * cosA + downNy * sinA) * harpoonLen
            val botPath = android.graphics.Path().apply {
                moveTo(botEndX, botEndY)
                lineTo(botStartX, botStartY)
                lineTo(botBarbX, botBarbY)
            }
            canvas.drawPath(botPath, strokePaint)
        }

        ArrowType.MECHANISM_CURVED -> {
            val control = curvedArrowControlPoint(start, end)
            val tangentVec = end - control
            val tangentAngle = atan2(tangentVec.y, tangentVec.x)
            val approxCurveLen = ((control - start).getDistance() + (end - control).getDistance()).coerceAtLeast(1f)
            val tSplit = (1f - (headInset / approxCurveLen)).coerceIn(0.6f, 1f)
            val (subCtrl, subEnd) = splitQuadraticLeft(start, control, end, tSplit)
            val curvePath = android.graphics.Path().apply {
                moveTo(start.x, start.y)
                quadTo(subCtrl.x, subCtrl.y, subEnd.x, subEnd.y)
            }
            canvas.drawPath(curvePath, strokePaint)
            drawAndroidHead(end, tangentAngle, headLength)
        }

        ArrowType.ELBOW -> {
            val corner = elbowCornerPoint(start, end, arrow.elbowHorizontalFirst)
            val leg2 = end - corner
            val leg2Len = leg2.getDistance()
            val (angle, elbowPath) = if (leg2Len >= 6f) {
                val dirAngle = atan2(leg2.y, leg2.x)
                val safeInset = headInset.coerceAtMost(leg2Len * 0.72f)
                val shaftEndX = end.x - cos(dirAngle) * safeInset
                val shaftEndY = end.y - sin(dirAngle) * safeInset
                val p = android.graphics.Path().apply {
                    moveTo(start.x, start.y)
                    lineTo(corner.x, corner.y)
                    lineTo(shaftEndX, shaftEndY)
                }
                dirAngle to p
            } else {
                val dirAngle = atan2(delta.y, delta.x)
                val shaftEndX = end.x - cos(dirAngle) * headInset
                val shaftEndY = end.y - sin(dirAngle) * headInset
                val p = android.graphics.Path().apply {
                    moveTo(start.x, start.y)
                    lineTo(shaftEndX, shaftEndY)
                }
                dirAngle to p
            }
            canvas.drawPath(elbowPath, strokePaint)
            drawAndroidHead(end, angle, headLength)
        }

        ArrowType.MANUAL_4PT -> {
            val pts = arrow.resolvedFourPoints().map { Offset(it.x + offsetX, it.y + offsetY) }
            val segs = computeCatmullRomSegments(pts)
            if (segs.isEmpty()) return
            val lastSeg = segs.last()
            val p3 = pts[3]
            val p2 = pts[2]
            val endTangent = Offset(p3.x - lastSeg.c2.x, p3.y - lastSeg.c2.y)
            val fallbackTangent = p3 - p2
            val effectiveTan = if (endTangent.getDistance() > 1e-3f) endTangent else fallbackTangent
            if (effectiveTan.getDistance() < 1e-3f) return
            val tangentAngle = atan2(effectiveTan.y, effectiveTan.x)

            val lastSegLen = ((lastSeg.c1 - lastSeg.p0).getDistance() + (lastSeg.c2 - lastSeg.c1).getDistance() + (lastSeg.p1 - lastSeg.c2).getDistance()).coerceAtLeast(1f)
            val adjustedHeadLen = (20f + strokeWidthPx * 1.5f).coerceAtMost((lastSegLen * 0.85f).coerceAtLeast(16f))
            val adjustedInset = shaftInsetForHead(arrow.arrowheadStyle, adjustedHeadLen, headAngle, strokeWidthPx)
            val tSplit = (1f - (adjustedInset / lastSegLen)).coerceIn(0.55f, 1f)
            val trimmedLast = splitCubicLeft(lastSeg, tSplit)

            val curvePath = android.graphics.Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (i in 0 until segs.lastIndex) {
                    val s = segs[i]
                    cubicTo(s.c1.x, s.c1.y, s.c2.x, s.c2.y, s.p1.x, s.p1.y)
                }
                cubicTo(trimmedLast.c1.x, trimmedLast.c1.y, trimmedLast.c2.x, trimmedLast.c2.y, trimmedLast.p1.x, trimmedLast.p1.y)
            }
            canvas.drawPath(curvePath, strokePaint)
            drawAndroidHead(p3, tangentAngle, adjustedHeadLen)
        }
    }
}
