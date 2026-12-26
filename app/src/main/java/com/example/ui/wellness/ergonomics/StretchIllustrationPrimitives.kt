package com.example.ui.wellness.ergonomics

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal object StretchDrawPalette {
    val outline = Color(0xFF1A4338)          // Deep refined teal-slate outline
    val outlineSoft = Color(0xFF335C52)      // Secondary anatomical crease / assist outline
    val limbFillTop = Color(0xFFDFF3EC)      // Soft mint skin/silhouette highlight
    val limbFillBottom = Color(0xFFB5DDD0)   // Richer sage-teal shadow fill
    val primaryFillTop = Color(0xFFCBEAE0)   // Active stretching limb light
    val primaryFillBottom = Color(0xFF8CCAB8)// Active stretching limb deeper teal
    val assistFillTop = Color(0xFFF0ECFE)    // Assisting opposite hand soft lavender-neutral top
    val assistFillBottom = Color(0xFFD9D0FA) // Assisting opposite hand soft lavender-neutral bottom
    val assistOutline = Color(0xFF473A72)    // Distinct slate-violet outline for assisting hand
    val torsoFillTop = Color(0xFFE4F2EE)     // Torso duotone top
    val torsoFillBottom = Color(0xFFC2DDD5)  // Torso duotone bottom
    val sleeveFill = Color(0xFF2E7D6E)       // Minimalist lab wellness cuff/sleeve accent
    val ghostFill = Color(0xFF2E7D6E).copy(alpha = 0.08f)
    val ghostStroke = Color(0xFF2E7D6E).copy(alpha = 0.24f)
    val propFill = Color(0xFFD8E6E1)         // Lab bench / wall / mat
    val propStroke = Color(0xFF5A8076).copy(alpha = 0.55f)
    val tensionCore = Color(0xFF7C3AED)      // Lavender-purple target muscle glow
    val tensionSoft = Color(0xFFA78BFA)      // Outer breathing halo
    val nerveAccent = Color(0xFF8B5CF6)
    val arrowMain = Color(0xFF6D28D9)
    val highlightRim = Color.White.copy(alpha = 0.55f)
}

internal enum class LimbStyle { PRIMARY, BODY, ASSIST, GHOST }

/**
 * Draws a softly rounded, organically tapered limb capsule with subtle mid-belly contour,
 * duotone shading, inner highlight rim, and clean deep-teal outline.
 */
internal fun DrawScope.drawOrganicLimb(
    start: Offset,
    end: Offset,
    startRadius: Float,
    endRadius: Float,
    bulge: Float = 0f,
    bulgeAt: Float = 0.42f,
    style: LimbStyle = LimbStyle.BODY,
    outlineWidthPx: Float = 1.9.dp.toPx()
) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / len
    val uy = dy / len
    val nx = -uy
    val ny = ux

    val midRadius = ((startRadius + endRadius) * 0.5f) + bulge
    val midX = start.x + dx * bulgeAt
    val midY = start.y + dy * bulgeAt

    val sLeft = Offset(start.x + nx * startRadius, start.y + ny * startRadius)
    val sRight = Offset(start.x - nx * startRadius, start.y - ny * startRadius)
    val eLeft = Offset(end.x + nx * endRadius, end.y + ny * endRadius)
    val eRight = Offset(end.x - nx * endRadius, end.y - ny * endRadius)

    val mLeft = Offset(midX + nx * midRadius, midY + ny * midRadius)
    val mRight = Offset(midX - nx * midRadius, midY - ny * midRadius)

    val path = Path().apply {
        moveTo(sLeft.x, sLeft.y)
        // Upper smooth contour
        cubicTo(
            sLeft.x + dx * 0.25f, sLeft.y + dy * 0.25f,
            mLeft.x - dx * 0.18f, mLeft.y - dy * 0.18f,
            eLeft.x, eLeft.y
        )
        // Rounded end cap
        cubicTo(
            eLeft.x + ux * endRadius * 1.32f, eLeft.y + uy * endRadius * 1.32f,
            eRight.x + ux * endRadius * 1.32f, eRight.y + uy * endRadius * 1.32f,
            eRight.x, eRight.y
        )
        // Lower smooth contour
        cubicTo(
            mRight.x - dx * 0.18f, mRight.y - dy * 0.18f,
            sRight.x + dx * 0.25f, sRight.y + dy * 0.25f,
            sRight.x, sRight.y
        )
        // Rounded start cap
        cubicTo(
            sRight.x - ux * startRadius * 1.32f, sRight.y - uy * startRadius * 1.32f,
            sLeft.x - ux * startRadius * 1.32f, sLeft.y - uy * startRadius * 1.32f,
            sLeft.x, sLeft.y
        )
        close()
    }

    if (style == LimbStyle.GHOST) {
        drawPath(path, StretchDrawPalette.ghostFill)
        drawPath(
            path,
            StretchDrawPalette.ghostStroke,
            style = Stroke(
                width = 1.3.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
        )
        return
    }

    val (topCol, botCol, strokeCol) = when (style) {
        LimbStyle.PRIMARY -> Triple(
            StretchDrawPalette.primaryFillTop,
            StretchDrawPalette.primaryFillBottom,
            StretchDrawPalette.outline
        )
        LimbStyle.BODY -> Triple(
            StretchDrawPalette.limbFillTop,
            StretchDrawPalette.limbFillBottom,
            StretchDrawPalette.outline
        )
        LimbStyle.ASSIST -> Triple(
            StretchDrawPalette.assistFillTop,
            StretchDrawPalette.assistFillBottom,
            StretchDrawPalette.assistOutline
        )
        LimbStyle.GHOST -> Triple(Color.Transparent, Color.Transparent, Color.Transparent)
    }

    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(topCol, botCol),
            start = Offset(
                (start.x + end.x) * 0.5f + nx * maxOf(startRadius, endRadius),
                (start.y + end.y) * 0.5f + ny * maxOf(startRadius, endRadius)
            ),
            end = Offset(
                (start.x + end.x) * 0.5f - nx * maxOf(startRadius, endRadius),
                (start.y + end.y) * 0.5f - ny * maxOf(startRadius, endRadius)
            )
        )
    )

    // Subtle highlight rim along one edge for modern vector depth
    drawLine(
        color = StretchDrawPalette.highlightRim,
        start = Offset(start.x + nx * startRadius * 0.45f, start.y + ny * startRadius * 0.45f),
        end = Offset(end.x + nx * endRadius * 0.45f, end.y + ny * endRadius * 0.45f),
        strokeWidth = 1.2.dp.toPx(),
        cap = StrokeCap.Round
    )

    drawPath(
        path = path,
        color = strokeCol,
        style = Stroke(width = outlineWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/**
 * Soft pulsing lavender/purple muscle highlight halo with calming breathing ripple during Hold.
 */
internal fun DrawScope.drawMuscleGlow(
    center: Offset,
    radius: Float,
    pulse: Float,
    holdIntensity: Float = 0.7f
) {
    val activeAlpha = (0.35f + 0.65f * holdIntensity).coerceIn(0.3f, 1f)
    // Broad outer radial glow
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                StretchDrawPalette.tensionCore.copy(alpha = 0.30f * activeAlpha * pulse),
                StretchDrawPalette.tensionSoft.copy(alpha = 0.16f * activeAlpha),
                Color.Transparent
            ),
            center = center,
            radius = radius * (1.45f + 0.35f * pulse)
        ),
        radius = radius * (1.45f + 0.35f * pulse),
        center = center
    )
    // Calming expanding ripple ring
    drawCircle(
        color = StretchDrawPalette.tensionCore.copy(alpha = (0.36f * (1.15f - pulse * 0.7f) * activeAlpha).coerceIn(0f, 0.4f)),
        radius = radius * (0.75f + 0.78f * pulse),
        center = center,
        style = Stroke(width = 1.6.dp.toPx())
    )
    // Core focus dot
    drawCircle(
        color = StretchDrawPalette.tensionCore.copy(alpha = 0.24f * activeAlpha),
        radius = radius * 0.56f,
        center = center
    )
}

/**
 * Minimalist rounded anatomical head in side profile (with delicate nose, chin, ear, and neck hint).
 */
internal fun DrawScope.drawHeadProfile(
    center: Offset,
    radius: Float,
    facingRight: Boolean = true,
    tiltDeg: Float = 0f,
    isGhost: Boolean = false
) {
    val dir = if (facingRight) 1f else -1f
    rotate(degrees = tiltDeg, pivot = center) {
        val profile = Path().apply {
            // Start at back of crown
            moveTo(center.x - dir * radius * 0.78f, center.y - radius * 0.48f)
            // Crown over forehead
            cubicTo(
                center.x - dir * radius * 0.25f, center.y - radius * 1.18f,
                center.x + dir * radius * 0.78f, center.y - radius * 1.05f,
                center.x + dir * radius * 0.88f, center.y - radius * 0.28f
            )
            // Forehead to gentle nose bridge
            cubicTo(
                center.x + dir * radius * 0.92f, center.y - radius * 0.12f,
                center.x + dir * radius * 1.14f, center.y + radius * 0.06f,
                center.x + dir * radius * 1.10f, center.y + radius * 0.20f
            )
            // Nose tip to soft lips/chin
            cubicTo(
                center.x + dir * radius * 1.04f, center.y + radius * 0.28f,
                center.x + dir * radius * 0.94f, center.y + radius * 0.36f,
                center.x + dir * radius * 0.92f, center.y + radius * 0.56f
            )
            // Chin curving cleanly along jawline
            cubicTo(
                center.x + dir * radius * 0.88f, center.y + radius * 0.92f,
                center.x + dir * radius * 0.15f, center.y + radius * 0.98f,
                center.x - dir * radius * 0.28f, center.y + radius * 0.82f
            )
            // Back of skull
            cubicTo(
                center.x - dir * radius * 0.92f, center.y + radius * 0.58f,
                center.x - dir * radius * 1.06f, center.y - radius * 0.05f,
                center.x - dir * radius * 0.78f, center.y - radius * 0.48f
            )
            close()
        }

        if (isGhost) {
            drawPath(profile, StretchDrawPalette.ghostFill)
            drawPath(
                profile,
                StretchDrawPalette.ghostStroke,
                style = Stroke(
                    width = 1.25.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                )
            )
            return@rotate
        }

        drawPath(
            path = profile,
            brush = Brush.linearGradient(
                colors = listOf(StretchDrawPalette.limbFillTop, StretchDrawPalette.limbFillBottom),
                start = Offset(center.x, center.y - radius),
                end = Offset(center.x, center.y + radius)
            )
        )
        drawPath(
            path = profile,
            color = StretchDrawPalette.outline,
            style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Subtle serene closed-hairline / cap silhouette on crown
        val hair = Path().apply {
            moveTo(center.x - dir * radius * 0.85f, center.y - radius * 0.15f)
            cubicTo(
                center.x - dir * radius * 0.96f, center.y - radius * 0.92f,
                center.x + dir * radius * 0.35f, center.y - radius * 1.24f,
                center.x + dir * radius * 0.82f, center.y - radius * 0.56f
            )
            cubicTo(
                center.x + dir * radius * 0.25f, center.y - radius * 0.72f,
                center.x - dir * radius * 0.35f, center.y - radius * 0.52f,
                center.x - dir * radius * 0.48f, center.y - radius * 0.02f
            )
            close()
        }
        drawPath(hair, StretchDrawPalette.sleeveFill.copy(alpha = 0.24f))

        // Subtle ear oval
        drawOval(
            color = StretchDrawPalette.outlineSoft.copy(alpha = 0.5f),
            topLeft = Offset(
                center.x - dir * radius * 0.18f - radius * 0.14f,
                center.y - radius * 0.04f
            ),
            size = Size(radius * 0.26f, radius * 0.38f),
            style = Stroke(width = 1.3.dp.toPx())
        )
        // Calm closed eye arc
        drawLine(
            color = StretchDrawPalette.outline.copy(alpha = 0.65f),
            start = Offset(center.x + dir * radius * 0.42f, center.y - radius * 0.12f),
            end = Offset(center.x + dir * radius * 0.68f, center.y - radius * 0.10f),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

/**
 * Minimalist rounded anatomical head in front view.
 */
internal fun DrawScope.drawHeadFront(
    center: Offset,
    radius: Float,
    tiltDeg: Float = 0f,
    isGhost: Boolean = false
) {
    rotate(degrees = tiltDeg, pivot = center) {
        val ovalRect = Rect(
            center = center,
            radius = radius * 0.96f
        )
        val headPath = Path().apply {
            addOval(
                Rect(
                    left = ovalRect.left + radius * 0.10f,
                    top = ovalRect.top - radius * 0.10f,
                    right = ovalRect.right - radius * 0.10f,
                    bottom = ovalRect.bottom + radius * 0.08f
                )
            )
        }

        if (isGhost) {
            drawPath(headPath, StretchDrawPalette.ghostFill)
            drawPath(
                headPath,
                StretchDrawPalette.ghostStroke,
                style = Stroke(
                    width = 1.25.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                )
            )
            return@rotate
        }

        // Ears
        drawOval(
            color = StretchDrawPalette.limbFillBottom,
            topLeft = Offset(center.x - radius * 0.98f, center.y - radius * 0.12f),
            size = Size(radius * 0.24f, radius * 0.40f)
        )
        drawOval(
            color = StretchDrawPalette.limbFillBottom,
            topLeft = Offset(center.x + radius * 0.74f, center.y - radius * 0.12f),
            size = Size(radius * 0.24f, radius * 0.40f)
        )

        drawPath(
            path = headPath,
            brush = Brush.verticalGradient(
                colors = listOf(StretchDrawPalette.limbFillTop, StretchDrawPalette.limbFillBottom),
                startY = center.y - radius,
                endY = center.y + radius
            )
        )
        // Soft crown hair band
        drawArc(
            color = StretchDrawPalette.sleeveFill.copy(alpha = 0.26f),
            startAngle = 195f,
            sweepAngle = 150f,
            useCenter = true,
            topLeft = Offset(center.x - radius * 0.85f, center.y - radius * 1.06f),
            size = Size(radius * 1.70f, radius * 0.92f)
        )
        drawPath(
            path = headPath,
            color = StretchDrawPalette.outline,
            style = Stroke(width = 1.9.dp.toPx())
        )
        // Calm minimal eyes (soft closed curves)
        val eyeY = center.y + radius * 0.02f
        val eyeSpread = radius * 0.34f
        val eyeW = radius * 0.18f
        drawArc(
            color = StretchDrawPalette.outline.copy(alpha = 0.6f),
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(center.x - eyeSpread - eyeW / 2f, eyeY - eyeW * 0.4f),
            size = Size(eyeW, eyeW * 0.6f),
            style = Stroke(1.3.dp.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            color = StretchDrawPalette.outline.copy(alpha = 0.6f),
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(center.x + eyeSpread - eyeW / 2f, eyeY - eyeW * 0.4f),
            size = Size(eyeW, eyeW * 0.6f),
            style = Stroke(1.3.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Draws a tapered, rounded upper torso / shoulders silhouette from the front.
 */
internal fun DrawScope.drawFrontTorso(
    neckCenter: Offset,
    shoulderHalfW: Float,
    waistHalfW: Float,
    height: Float,
    shoulderTiltY: Float = 0f
) {
    val leftShoulder = Offset(neckCenter.x - shoulderHalfW, neckCenter.y + height * 0.14f + shoulderTiltY)
    val rightShoulder = Offset(neckCenter.x + shoulderHalfW, neckCenter.y + height * 0.14f - shoulderTiltY)
    val bottomY = neckCenter.y + height

    val torsoPath = Path().apply {
        moveTo(neckCenter.x - shoulderHalfW * 0.28f, neckCenter.y)
        // Left trapezius slope
        cubicTo(
            neckCenter.x - shoulderHalfW * 0.42f, neckCenter.y + height * 0.08f,
            leftShoulder.x + shoulderHalfW * 0.18f, leftShoulder.y - height * 0.04f,
            leftShoulder.x, leftShoulder.y + height * 0.06f
        )
        // Left torso side down to waist
        cubicTo(
            leftShoulder.x - shoulderHalfW * 0.06f, leftShoulder.y + height * 0.36f,
            neckCenter.x - waistHalfW * 1.08f, bottomY - height * 0.25f,
            neckCenter.x - waistHalfW, bottomY
        )
        lineTo(neckCenter.x + waistHalfW, bottomY)
        // Right torso side up to shoulder
        cubicTo(
            neckCenter.x + waistHalfW * 1.08f, bottomY - height * 0.25f,
            rightShoulder.x + shoulderHalfW * 0.06f, rightShoulder.y + height * 0.36f,
            rightShoulder.x, rightShoulder.y + height * 0.06f
        )
        // Right trapezius slope
        cubicTo(
            rightShoulder.x - shoulderHalfW * 0.18f, rightShoulder.y - height * 0.04f,
            neckCenter.x + shoulderHalfW * 0.42f, neckCenter.y + height * 0.08f,
            neckCenter.x + shoulderHalfW * 0.28f, neckCenter.y
        )
        close()
    }

    drawPath(
        path = torsoPath,
        brush = Brush.verticalGradient(
            colors = listOf(StretchDrawPalette.torsoFillTop, StretchDrawPalette.torsoFillBottom),
            startY = neckCenter.y,
            endY = bottomY
        )
    )
    drawPath(
        path = torsoPath,
        color = StretchDrawPalette.outline,
        style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    // Subtle collar curve for clean anatomical clothing cue
    val collar = Path().apply {
        moveTo(neckCenter.x - shoulderHalfW * 0.30f, neckCenter.y + height * 0.03f)
        quadraticTo(neckCenter.x, neckCenter.y + height * 0.18f, neckCenter.x + shoulderHalfW * 0.30f, neckCenter.y + height * 0.03f)
    }
    drawPath(
        collar,
        color = StretchDrawPalette.sleeveFill.copy(alpha = 0.35f),
        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
    )
}

/**
 * Draws a clean rounded lab bench / floor / anti-fatigue mat base.
 */
internal fun DrawScope.drawFloorOrMat(
    y: Float,
    startX: Float,
    endX: Float,
    showMat: Boolean = false
) {
    drawLine(
        color = StretchDrawPalette.propStroke.copy(alpha = 0.4f),
        start = Offset(startX, y),
        end = Offset(endX, y),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round
    )
    if (showMat) {
        val matH = 6.dp.toPx()
        val matStart = startX + (endX - startX) * 0.12f
        val matW = (endX - startX) * 0.76f
        drawRoundRect(
            color = StretchDrawPalette.sleeveFill.copy(alpha = 0.16f),
            topLeft = Offset(matStart, y - matH * 0.55f),
            size = Size(matW, matH),
            cornerRadius = CornerRadius(matH / 2f, matH / 2f)
        )
        drawRoundRect(
            color = StretchDrawPalette.sleeveFill.copy(alpha = 0.35f),
            topLeft = Offset(matStart, y - matH * 0.55f),
            size = Size(matW, matH),
            cornerRadius = CornerRadius(matH / 2f, matH / 2f),
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

/**
 * Smooth gradient directional arrow with translucent tail and crisp rounded arrowhead.
 */
internal fun DrawScope.drawSmoothMotionArrow(
    start: Offset,
    end: Offset,
    color: Color = StretchDrawPalette.arrowMain
) {
    val strokeW = 2.2.dp.toPx()
    drawLine(
        brush = Brush.linearGradient(
            colors = listOf(color.copy(alpha = 0.12f), color.copy(alpha = 0.88f)),
            start = start,
            end = end
        ),
        start = start,
        end = end,
        strokeWidth = strokeW,
        cap = StrokeCap.Round
    )
    val angle = atan2(end.y - start.y, end.x - start.x)
    val headLen = 7.dp.toPx()
    val spread = 0.55f
    val tip = Path().apply {
        moveTo(end.x - headLen * cos(angle - spread), end.y - headLen * sin(angle - spread))
        lineTo(end.x, end.y)
        lineTo(end.x - headLen * cos(angle + spread), end.y - headLen * sin(angle + spread))
    }
    drawPath(
        path = tip,
        color = color.copy(alpha = 0.90f),
        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/**
 * Smooth curved directional arc arrow with soft fade-in gradient from start to tip.
 */
internal fun DrawScope.drawCurvedMotionArc(
    topLeft: Offset,
    arcSize: Size,
    startAngle: Float,
    sweepAngle: Float,
    color: Color = StretchDrawPalette.arrowMain
) {
    val strokeW = 2.1.dp.toPx()
    // Soft translucent base trail
    drawArc(
        color = color.copy(alpha = 0.22f),
        startAngle = startAngle,
        sweepAngle = sweepAngle,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeW, cap = StrokeCap.Round)
    )
    // Brighter leading portion near arrowhead
    val leadStart = startAngle + sweepAngle * 0.42f
    val leadSweep = sweepAngle * 0.58f
    drawArc(
        color = color.copy(alpha = 0.85f),
        startAngle = leadStart,
        sweepAngle = leadSweep,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeW, cap = StrokeCap.Round)
    )

    val endAngleRad = ((startAngle + sweepAngle) * PI / 180.0).toFloat()
    val rx = arcSize.width / 2f
    val ry = arcSize.height / 2f
    val cx = topLeft.x + rx
    val cy = topLeft.y + ry
    val tip = Offset(cx + rx * cos(endAngleRad), cy + ry * sin(endAngleRad))
    val tangent = if (sweepAngle >= 0f) endAngleRad + (PI.toFloat() / 2f) else endAngleRad - (PI.toFloat() / 2f)
    val headLen = 6.5.dp.toPx()
    val spread = 0.56f
    val arrowTip = Path().apply {
        moveTo(tip.x - headLen * cos(tangent - spread), tip.y - headLen * sin(tangent - spread))
        lineTo(tip.x, tip.y)
        lineTo(tip.x - headLen * cos(tangent + spread), tip.y - headLen * sin(tangent + spread))
    }
    drawPath(
        path = arrowTip,
        color = color.copy(alpha = 0.90f),
        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

internal fun DrawScope.paletteForStyle(style: LimbStyle): Triple<Color, Color, Color> = when (style) {
    LimbStyle.PRIMARY -> Triple(
        StretchDrawPalette.primaryFillTop,
        StretchDrawPalette.primaryFillBottom,
        StretchDrawPalette.outline
    )
    LimbStyle.BODY -> Triple(
        StretchDrawPalette.limbFillTop,
        StretchDrawPalette.limbFillBottom,
        StretchDrawPalette.outline
    )
    LimbStyle.ASSIST -> Triple(
        StretchDrawPalette.assistFillTop,
        StretchDrawPalette.assistFillBottom,
        StretchDrawPalette.assistOutline
    )
    LimbStyle.GHOST -> Triple(
        StretchDrawPalette.ghostFill,
        StretchDrawPalette.ghostFill,
        StretchDrawPalette.ghostStroke
    )
}

/**
 * Draws a single continuous organic limb chain across 3 points (start -> joint -> end)
 * with smooth outer and inner curvature at the joint (zero disconnected capsule seams).
 */
internal fun DrawScope.drawContinuousJointedLimb(
    start: Offset,
    joint: Offset,
    end: Offset,
    startRadius: Float,
    jointRadius: Float,
    endRadius: Float,
    style: LimbStyle = LimbStyle.BODY,
    outlineWidthPx: Float = 1.9.dp.toPx()
) {
    val d1x = joint.x - start.x
    val d1y = joint.y - start.y
    val l1 = hypot(d1x, d1y).coerceAtLeast(1f)
    val u1x = d1x / l1
    val u1y = d1y / l1
    val n1x = -u1y
    val n1y = u1x

    val d2x = end.x - joint.x
    val d2y = end.y - joint.y
    val l2 = hypot(d2x, d2y).coerceAtLeast(1f)
    val u2x = d2x / l2
    val u2y = d2y / l2
    val n2x = -u2y
    val n2y = u2x

    // Bisector normal at the joint
    var jnx = n1x + n2x
    var jny = n1y + n2y
    val jnLen = hypot(jnx, jny)
    if (jnLen < 0.05f) {
        jnx = n1x
        jny = n1y
    } else {
        jnx /= jnLen
        jny /= jnLen
    }

    val sL = Offset(start.x + n1x * startRadius, start.y + n1y * startRadius)
    val sR = Offset(start.x - n1x * startRadius, start.y - n1y * startRadius)
    val jL = Offset(joint.x + jnx * jointRadius, joint.y + jny * jointRadius)
    val jR = Offset(joint.x - jnx * jointRadius, joint.y - jny * jointRadius)
    val eL = Offset(end.x + n2x * endRadius, end.y + n2y * endRadius)
    val eR = Offset(end.x - n2x * endRadius, end.y - n2y * endRadius)

    val path = Path().apply {
        moveTo(sL.x, sL.y)
        quadraticTo(
            (sL.x + jL.x) * 0.5f + n1x * jointRadius * 0.14f,
            (sL.y + jL.y) * 0.5f + n1y * jointRadius * 0.14f,
            jL.x, jL.y
        )
        quadraticTo(
            (jL.x + eL.x) * 0.5f + n2x * endRadius * 0.12f,
            (jL.y + eL.y) * 0.5f + n2y * endRadius * 0.12f,
            eL.x, eL.y
        )
        // Smooth rounded end cap
        cubicTo(
            eL.x + u2x * endRadius * 1.25f, eL.y + u2y * endRadius * 1.25f,
            eR.x + u2x * endRadius * 1.25f, eR.y + u2y * endRadius * 1.25f,
            eR.x, eR.y
        )
        quadraticTo(
            (eR.x + jR.x) * 0.5f - n2x * endRadius * 0.12f,
            (eR.y + jR.y) * 0.5f - n2y * endRadius * 0.12f,
            jR.x, jR.y
        )
        quadraticTo(
            (jR.x + sR.x) * 0.5f - n1x * jointRadius * 0.14f,
            (jR.y + sR.y) * 0.5f - n1y * jointRadius * 0.14f,
            sR.x, sR.y
        )
        cubicTo(
            sR.x - u1x * startRadius * 1.25f, sR.y - u1y * startRadius * 1.25f,
            sL.x - u1x * startRadius * 1.25f, sL.y - u1y * startRadius * 1.25f,
            sL.x, sL.y
        )
        close()
    }

    if (style == LimbStyle.GHOST) {
        drawPath(path, StretchDrawPalette.ghostFill)
        drawPath(
            path,
            StretchDrawPalette.ghostStroke,
            style = Stroke(
                width = 1.25.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
        )
        return
    }

    val (topCol, botCol, strokeCol) = paletteForStyle(style)
    val minX = minOf(start.x, joint.x, end.x)
    val maxX = maxOf(start.x, joint.x, end.x)
    val minY = minOf(start.y, joint.y, end.y)
    val maxY = maxOf(start.y, joint.y, end.y)

    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(topCol, botCol),
            start = Offset(minX, minY),
            end = Offset(maxX, maxY)
        )
    )
    drawPath(
        path = path,
        color = strokeCol,
        style = Stroke(width = outlineWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

internal data class OpenHandAnchors(
    val thumbBase: Offset,
    val thumbTip: Offset,
    val palmCenter: Offset
)

/**
 * Draws a unified, continuous forearm-to-palm-to-fingers silhouette (supinated / open hand)
 * with 4 naturally fanned fingers in a single organic contour + articulated opposable thumb.
 * Zero detached pipe tubes or circle joints.
 */
internal fun DrawScope.drawContinuousOpenHand(
    forearmStart: Offset,
    wrist: Offset,
    handLength: Float,
    palmHalfWidth: Float,
    thumbAngleRad: Float,
    thumbLength: Float,
    style: LimbStyle = LimbStyle.BODY,
    thumbStyle: LimbStyle = LimbStyle.PRIMARY,
    drawGhostThumbAtRad: Float? = null
): OpenHandAnchors {
    val dx = wrist.x - forearmStart.x
    val dy = wrist.y - forearmStart.y
    val fLen = hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / fLen
    val uy = dy / fLen
    val nx = -uy
    val ny = ux

    fun pt(along: Float, across: Float): Offset = Offset(
        wrist.x + ux * along + nx * across,
        wrist.y + uy * along + ny * across
    )

    // Note: in screen space, if ux = 1, uy = 0 (pointing right), nx = 0, ny = 1 (downward)
    // So negative `across` is top (index side) and positive `across` is bottom (pinky/thumb or vice versa).
    val wristHalf = palmHalfWidth * 0.72f
    val palmEnd = handLength * 0.54f
    val forearmStartHalf = palmHalfWidth * 1.18f

    // Continuous forearm + palm + 4 fingers silhouette
    val unifiedPath = Path().apply {
        val fTop = Offset(forearmStart.x - nx * forearmStartHalf, forearmStart.y - ny * forearmStartHalf)
        val fBot = Offset(forearmStart.x + nx * forearmStartHalf, forearmStart.y + ny * forearmStartHalf)
        moveTo(fTop.x, fTop.y)
        // Upper forearm to wrist & index-side palm
        cubicTo(
            forearmStart.x + ux * fLen * 0.45f - nx * forearmStartHalf * 0.96f,
            forearmStart.y + uy * fLen * 0.45f - ny * forearmStartHalf * 0.96f,
            pt(-handLength * 0.08f, -wristHalf).x,
            pt(-handLength * 0.08f, -wristHalf).y,
            pt(palmEnd * 0.45f, -palmHalfWidth * 0.92f).x,
            pt(palmEnd * 0.45f, -palmHalfWidth * 0.92f).y
        )
        // Index finger outer edge -> tip -> web 1
        val idxBase = pt(palmEnd * 0.90f, -palmHalfWidth * 0.88f)
        val idxTip = pt(handLength * 0.93f, -palmHalfWidth * 0.76f)
        val web1 = pt(palmEnd * 0.98f, -palmHalfWidth * 0.40f)
        lineTo(idxBase.x, idxBase.y)
        cubicTo(
            pt(handLength * 0.86f, -palmHalfWidth * 0.90f).x, pt(handLength * 0.86f, -palmHalfWidth * 0.90f).y,
            idxTip.x, idxTip.y,
            pt(handLength * 0.93f, -palmHalfWidth * 0.52f).x, pt(handLength * 0.93f, -palmHalfWidth * 0.52f).y
        )
        lineTo(web1.x, web1.y)

        // Middle finger -> tip -> web 2
        val midTip = pt(handLength * 1.03f, -palmHalfWidth * 0.16f)
        val web2 = pt(palmEnd * 1.00f, palmHalfWidth * 0.08f)
        cubicTo(
            pt(handLength * 0.96f, -palmHalfWidth * 0.34f).x, pt(handLength * 0.96f, -palmHalfWidth * 0.34f).y,
            midTip.x, midTip.y,
            pt(handLength * 1.01f, palmHalfWidth * 0.02f).x, pt(handLength * 1.01f, palmHalfWidth * 0.02f).y
        )
        lineTo(web2.x, web2.y)

        // Ring finger -> tip -> web 3
        val ringTip = pt(handLength * 0.95f, palmHalfWidth * 0.34f)
        val web3 = pt(palmEnd * 0.92f, palmHalfWidth * 0.54f)
        cubicTo(
            pt(handLength * 0.88f, palmHalfWidth * 0.16f).x, pt(handLength * 0.88f, palmHalfWidth * 0.16f).y,
            ringTip.x, ringTip.y,
            pt(handLength * 0.93f, palmHalfWidth * 0.48f).x, pt(handLength * 0.93f, palmHalfWidth * 0.48f).y
        )
        lineTo(web3.x, web3.y)

        // Pinky finger -> tip -> outer palm heel -> lower forearm
        val pinkyTip = pt(handLength * 0.80f, palmHalfWidth * 0.72f)
        val pinkyBase = pt(palmEnd * 0.78f, palmHalfWidth * 0.88f)
        cubicTo(
            pt(handLength * 0.75f, palmHalfWidth * 0.62f).x, pt(handLength * 0.75f, palmHalfWidth * 0.62f).y,
            pinkyTip.x, pinkyTip.y,
            pt(handLength * 0.76f, palmHalfWidth * 0.86f).x, pt(handLength * 0.76f, palmHalfWidth * 0.86f).y
        )
        lineTo(pinkyBase.x, pinkyBase.y)
        // Lower palm heel curving smoothly into wrist & forearm
        cubicTo(
            pt(palmEnd * 0.25f, palmHalfWidth * 1.02f).x, pt(palmEnd * 0.25f, palmHalfWidth * 1.02f).y,
            pt(-handLength * 0.05f, wristHalf).x, pt(-handLength * 0.05f, wristHalf).y,
            fBot.x, fBot.y
        )
        close()
    }

    val (topCol, botCol, strokeCol) = paletteForStyle(style)
    drawPath(
        path = unifiedPath,
        brush = Brush.verticalGradient(
            colors = listOf(topCol, botCol),
            startY = wrist.y - palmHalfWidth * 1.3f,
            endY = wrist.y + palmHalfWidth * 1.3f
        )
    )
    drawPath(
        path = unifiedPath,
        color = strokeCol,
        style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Subtle lab sleeve cuff on forearm
    val cuffStart = Offset(
        forearmStart.x + ux * fLen * 0.20f - nx * forearmStartHalf * 0.94f,
        forearmStart.y + uy * fLen * 0.20f - ny * forearmStartHalf * 0.94f
    )
    val cuffEnd = Offset(
        forearmStart.x + ux * fLen * 0.20f + nx * forearmStartHalf * 0.94f,
        forearmStart.y + uy * fLen * 0.20f + ny * forearmStartHalf * 0.94f
    )
    drawLine(
        color = StretchDrawPalette.sleeveFill.copy(alpha = 0.70f),
        start = cuffStart,
        end = cuffEnd,
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Subtle palm crease for natural anatomical hand identity
    val palmCrease = Path().apply {
        val cStart = pt(palmEnd * 0.22f, palmHalfWidth * 0.30f)
        val cCtrl = pt(palmEnd * 0.56f, -palmHalfWidth * 0.04f)
        val cEnd = pt(palmEnd * 0.76f, -palmHalfWidth * 0.52f)
        moveTo(cStart.x, cStart.y)
        quadraticTo(cCtrl.x, cCtrl.y, cEnd.x, cEnd.y)
    }
    drawPath(
        palmCrease,
        color = StretchDrawPalette.outlineSoft.copy(alpha = 0.32f),
        style = Stroke(1.3.dp.toPx(), cap = StrokeCap.Round)
    )

    // Thumb base anchored cleanly inside the thenar eminence on the wrist/palm
    val thumbBase = pt(palmEnd * 0.22f, palmHalfWidth * 0.42f)

    // Optional ghost thumb pose
    if (drawGhostThumbAtRad != null) {
        val gTip = Offset(
            thumbBase.x + thumbLength * cos(drawGhostThumbAtRad),
            thumbBase.y + thumbLength * sin(drawGhostThumbAtRad)
        )
        drawOrganicLimb(
            start = thumbBase,
            end = gTip,
            startRadius = palmHalfWidth * 0.29f,
            endRadius = palmHalfWidth * 0.20f,
            style = LimbStyle.GHOST
        )
    }

    val thumbTip = Offset(
        thumbBase.x + thumbLength * cos(thumbAngleRad),
        thumbBase.y + thumbLength * sin(thumbAngleRad)
    )
    // Smooth tapered thumb contour
    drawOrganicLimb(
        start = thumbBase,
        end = thumbTip,
        startRadius = palmHalfWidth * 0.31f,
        endRadius = palmHalfWidth * 0.21f,
        bulge = palmHalfWidth * 0.05f,
        bulgeAt = 0.45f,
        style = thumbStyle,
        outlineWidthPx = 1.85.dp.toPx()
    )
    // Soft thenar muscle blend line so thumb merges naturally into the palm
    drawArc(
        color = StretchDrawPalette.outlineSoft.copy(alpha = 0.35f),
        startAngle = -55f,
        sweepAngle = 100f,
        useCenter = false,
        topLeft = Offset(thumbBase.x - palmHalfWidth * 0.30f, thumbBase.y - palmHalfWidth * 0.30f),
        size = Size(palmHalfWidth * 0.60f, palmHalfWidth * 0.60f),
        style = Stroke(1.2.dp.toPx(), cap = StrokeCap.Round)
    )

    return OpenHandAnchors(
        thumbBase = thumbBase,
        thumbTip = thumbTip,
        palmCenter = pt(palmEnd * 0.55f, 0f)
    )
}

internal data class SideFlexHandAnchors(
    val wrist: Offset,
    val dorsalCenter: Offset,
    val knuckle: Offset,
    val fingerTip: Offset
)

/**
 * Draws a continuous side-view forearm -> curving wrist -> flexing palm & fingers
 * (used for Desk Wrist Extensor Push). No broken tube joints.
 */
internal fun DrawScope.drawContinuousSideFlexHand(
    elbow: Offset,
    wrist: Offset,
    flexAngleRad: Float,
    palmLength: Float,
    fingerLength: Float,
    forearmRadius: Float,
    style: LimbStyle = LimbStyle.PRIMARY
): SideFlexHandAnchors {
    val dx = wrist.x - elbow.x
    val dy = wrist.y - elbow.y
    val fLen = hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / fLen
    val uy = dy / fLen
    val nx = -uy
    val ny = ux

    val wristRad = forearmRadius * 0.68f
    val palmDirX = cos(flexAngleRad)
    val palmDirY = sin(flexAngleRad)
    val palmNormX = -palmDirY
    val palmNormY = palmDirX

    val knuckle = Offset(wrist.x + palmDirX * palmLength, wrist.y + palmDirY * palmLength)
    val fingerDirX = cos(flexAngleRad + 0.14f)
    val fingerDirY = sin(flexAngleRad + 0.14f)
    val fingerNormX = -fingerDirY
    val fingerNormY = fingerDirX
    val fingerTip = Offset(knuckle.x + fingerDirX * fingerLength, knuckle.y + fingerDirY * fingerLength)

    val dorsalRad = wristRad * 0.78f
    val tipRad = wristRad * 0.34f

    val path = Path().apply {
        // Upper (dorsal) forearm edge
        val fTop = Offset(elbow.x - nx * forearmRadius, elbow.y - ny * forearmRadius)
        val wTop = Offset(wrist.x - nx * wristRad, wrist.y - ny * wristRad)
        val kTop = Offset(knuckle.x - palmNormX * dorsalRad, knuckle.y - palmNormY * dorsalRad)
        val tTop = Offset(fingerTip.x - fingerNormX * tipRad, fingerTip.y - fingerNormY * tipRad)
        val tBot = Offset(fingerTip.x + fingerNormX * tipRad, fingerTip.y + fingerNormY * tipRad)
        val kBot = Offset(knuckle.x + palmNormX * dorsalRad * 0.88f, knuckle.y + palmNormY * dorsalRad * 0.88f)
        val wBot = Offset(wrist.x + nx * wristRad * 0.96f, wrist.y + ny * wristRad * 0.96f)
        val fBot = Offset(elbow.x + nx * forearmRadius, elbow.y + ny * forearmRadius)

        moveTo(fTop.x, fTop.y)
        // Forearm taper to dorsal wrist curve
        quadraticTo(
            elbow.x + ux * fLen * 0.45f - nx * forearmRadius * 0.92f,
            elbow.y + uy * fLen * 0.45f - ny * forearmRadius * 0.92f,
            wTop.x, wTop.y
        )
        // Smooth curved dorsal wrist -> back of hand
        cubicTo(
            wrist.x + ux * palmLength * 0.38f - nx * wristRad,
            wrist.y + uy * palmLength * 0.38f - ny * wristRad,
            knuckle.x - palmDirX * palmLength * 0.32f - palmNormX * dorsalRad,
            knuckle.y - palmDirY * palmLength * 0.32f - palmNormY * dorsalRad,
            kTop.x, kTop.y
        )
        // Back of fingers to fingertip
        lineTo(tTop.x, tTop.y)
        // Rounded fingertip
        cubicTo(
            tTop.x + fingerDirX * tipRad * 1.4f, tTop.y + fingerDirY * tipRad * 1.4f,
            tBot.x + fingerDirX * tipRad * 1.4f, tBot.y + fingerDirY * tipRad * 1.4f,
            tBot.x, tBot.y
        )
        // Finger underside -> palm arch -> volar wrist crease
        lineTo(kBot.x, kBot.y)
        quadraticTo(
            wrist.x + palmDirX * palmLength * 0.35f + palmNormX * wristRad * 0.72f,
            wrist.y + palmDirY * palmLength * 0.35f + palmNormY * wristRad * 0.72f,
            wBot.x, wBot.y
        )
        // Volar forearm back to elbow
        quadraticTo(
            elbow.x + ux * fLen * 0.45f + nx * forearmRadius * 0.95f,
            elbow.y + uy * fLen * 0.45f + ny * forearmRadius * 0.95f,
            fBot.x, fBot.y
        )
        close()
    }

    val (topCol, botCol, strokeCol) = paletteForStyle(style)
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(topCol, botCol),
            startY = minOf(elbow.y, wrist.y) - forearmRadius,
            endY = maxOf(wrist.y, fingerTip.y) + forearmRadius
        )
    )
    drawPath(
        path = path,
        color = strokeCol,
        style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Subtle secondary finger step offset on the underside so it reads clearly as fingers, not a flipper
    drawLine(
        color = strokeCol.copy(alpha = 0.55f),
        start = Offset(knuckle.x + palmNormX * dorsalRad * 0.3f, knuckle.y + palmNormY * dorsalRad * 0.3f),
        end = Offset(
            knuckle.x + fingerDirX * fingerLength * 0.85f + fingerNormX * tipRad * 0.35f,
            knuckle.y + fingerDirY * fingerLength * 0.85f + fingerNormY * tipRad * 0.35f
        ),
        strokeWidth = 1.3.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Thumb tucked naturally on side of palm
    val thumbBase = Offset(wrist.x + palmDirX * palmLength * 0.28f, wrist.y + palmDirY * palmLength * 0.28f)
    val thumbEnd = Offset(
        thumbBase.x + cos(flexAngleRad + 0.45f) * palmLength * 0.55f,
        thumbBase.y + sin(flexAngleRad + 0.45f) * palmLength * 0.55f
    )
    drawOrganicLimb(
        start = thumbBase,
        end = thumbEnd,
        startRadius = dorsalRad * 0.42f,
        endRadius = dorsalRad * 0.28f,
        style = style,
        outlineWidthPx = 1.4.dp.toPx()
    )

    return SideFlexHandAnchors(
        wrist = wrist,
        dorsalCenter = Offset(
            wrist.x + palmDirX * palmLength * 0.62f - palmNormX * dorsalRad * 0.95f,
            wrist.y + palmDirY * palmLength * 0.62f - palmNormY * dorsalRad * 0.95f
        ),
        knuckle = knuckle,
        fingerTip = fingerTip
    )
}

internal enum class AssistHandMode {
    GRIPPING_THUMB,
    PRESSING_PALM
}

/**
 * Draws a clearly recognizable second human hand (forearm/wrist, palm, thumb, and curved fingers)
 * in contrasting lavender-slate tones so users can tell at a glance what the assisting hand is doing.
 */
internal fun DrawScope.drawRecognizableAssistHand(
    contactPoint: Offset,
    approachAngleDeg: Float,
    handSize: Float,
    mode: AssistHandMode
) {
    val angleRad = (approachAngleDeg * PI / 180.0).toFloat()
    val ux = cos(angleRad) // Points from assist wrist -> fingertips (into contactPoint)
    val uy = sin(angleRad)
    val nx = -uy
    val ny = ux

    val wristCenter = Offset(contactPoint.x - ux * handSize * 0.95f, contactPoint.y - uy * handSize * 0.95f)
    val forearmEnd = Offset(contactPoint.x - ux * handSize * 2.1f, contactPoint.y - uy * handSize * 2.1f)

    // Assisting forearm entering smoothly from off-side
    drawOrganicLimb(
        start = forearmEnd,
        end = wristCenter,
        startRadius = handSize * 0.38f,
        endRadius = handSize * 0.30f,
        style = LimbStyle.ASSIST,
        outlineWidthPx = 1.6.dp.toPx()
    )

    // Assisting palm & fingers silhouette
    val palmW = handSize * 0.38f
    val palmPath = Path().apply {
        val wL = Offset(wristCenter.x - nx * palmW * 0.78f, wristCenter.y - ny * palmW * 0.78f)
        val wR = Offset(wristCenter.x + nx * palmW * 0.78f, wristCenter.y + ny * palmW * 0.78f)
        val cL = Offset(contactPoint.x - ux * handSize * 0.16f - nx * palmW, contactPoint.y - uy * handSize * 0.16f - ny * palmW)
        val cR = Offset(contactPoint.x - ux * handSize * 0.16f + nx * palmW, contactPoint.y - uy * handSize * 0.16f + ny * palmW)
        moveTo(wL.x, wL.y)
        quadraticTo(
            (wL.x + cL.x) * 0.5f - nx * palmW * 0.16f,
            (wL.y + cL.y) * 0.5f - ny * palmW * 0.16f,
            cL.x, cL.y
        )
        // Curved fingertip ridge pressing/wrapping over contact area
        cubicTo(
            contactPoint.x + ux * handSize * 0.18f - nx * palmW * 0.65f,
            contactPoint.y + uy * handSize * 0.18f - ny * palmW * 0.65f,
            contactPoint.x + ux * handSize * 0.18f + nx * palmW * 0.65f,
            contactPoint.y + uy * handSize * 0.18f + ny * palmW * 0.65f,
            cR.x, cR.y
        )
        quadraticTo(
            (wR.x + cR.x) * 0.5f + nx * palmW * 0.16f,
            (wR.y + cR.y) * 0.5f + ny * palmW * 0.16f,
            wR.x, wR.y
        )
        close()
    }

    drawPath(
        path = palmPath,
        brush = Brush.linearGradient(
            colors = listOf(StretchDrawPalette.assistFillTop, StretchDrawPalette.assistFillBottom),
            start = wristCenter,
            end = contactPoint
        )
    )
    drawPath(
        path = palmPath,
        color = StretchDrawPalette.assistOutline,
        style = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    if (mode == AssistHandMode.GRIPPING_THUMB) {
        // Three clearly articulated curved fingers wrapping around the thumb
        val fingerOffsets = listOf(-0.56f, 0.0f, 0.54f)
        fingerOffsets.forEach { offsetFactor ->
            val fStart = Offset(
                contactPoint.x - ux * handSize * 0.22f + nx * palmW * offsetFactor,
                contactPoint.y - uy * handSize * 0.22f + ny * palmW * offsetFactor
            )
            val fEnd = Offset(
                contactPoint.x + ux * handSize * 0.34f + nx * palmW * (offsetFactor * 0.72f),
                contactPoint.y + uy * handSize * 0.34f + ny * palmW * (offsetFactor * 0.72f)
            )
            drawOrganicLimb(
                start = fStart,
                end = fEnd,
                startRadius = handSize * 0.115f,
                endRadius = handSize * 0.085f,
                style = LimbStyle.ASSIST,
                outlineWidthPx = 1.4.dp.toPx()
            )
        }
        // Opposing assist thumb anchoring on the near side
        val aThumbStart = Offset(
            wristCenter.x + ux * handSize * 0.30f - nx * palmW * 0.72f,
            wristCenter.y + uy * handSize * 0.30f - ny * palmW * 0.72f
        )
        val aThumbEnd = Offset(
            contactPoint.x + ux * handSize * 0.08f - nx * palmW * 1.10f,
            contactPoint.y + uy * handSize * 0.08f - ny * palmW * 1.10f
        )
        drawOrganicLimb(
            start = aThumbStart,
            end = aThumbEnd,
            startRadius = handSize * 0.125f,
            endRadius = handSize * 0.09f,
            style = LimbStyle.ASSIST,
            outlineWidthPx = 1.4.dp.toPx()
        )
    } else {
        // PRESSING_PALM: flat palm & 3 extended fingers pressing firmly against back of bent hand
        val fingerOffsets = listOf(-0.55f, 0.0f, 0.55f)
        fingerOffsets.forEach { offsetFactor ->
            val fStart = Offset(
                contactPoint.x - ux * handSize * 0.15f + nx * palmW * offsetFactor,
                contactPoint.y - uy * handSize * 0.15f + ny * palmW * offsetFactor
            )
            val fEnd = Offset(
                contactPoint.x + ux * handSize * 0.42f + nx * palmW * (offsetFactor * 0.85f),
                contactPoint.y + uy * handSize * 0.42f + ny * palmW * (offsetFactor * 0.85f)
            )
            drawOrganicLimb(
                start = fStart,
                end = fEnd,
                startRadius = handSize * 0.11f,
                endRadius = handSize * 0.082f,
                style = LimbStyle.ASSIST,
                outlineWidthPx = 1.4.dp.toPx()
            )
        }
        // Assist thumb fanned gently upward for unmistakable hand shape
        val aThumbStart = Offset(
            wristCenter.x + ux * handSize * 0.32f - nx * palmW * 0.68f,
            wristCenter.y + uy * handSize * 0.32f - ny * palmW * 0.68f
        )
        val aThumbEnd = Offset(
            wristCenter.x + ux * handSize * 0.72f - nx * palmW * 1.38f,
            wristCenter.y + uy * handSize * 0.72f - ny * palmW * 1.38f
        )
        drawOrganicLimb(
            start = aThumbStart,
            end = aThumbEnd,
            startRadius = handSize * 0.12f,
            endRadius = handSize * 0.085f,
            style = LimbStyle.ASSIST,
            outlineWidthPx = 1.4.dp.toPx()
        )
    }
}

/**
 * Draws a compact, recognizable human hand silhouette (palm + thumb + curved finger silhouette)
 * for full-body illustrations instead of plain circles.
 */
internal fun DrawScope.drawCompactHandSilhouette(
    wrist: Offset,
    angleDeg: Float,
    handLength: Float,
    style: LimbStyle = LimbStyle.PRIMARY,
    thumbSideSign: Float = -1f
) {
    val rad = (angleDeg * PI / 180.0).toFloat()
    val ux = cos(rad)
    val uy = sin(rad)
    val nx = -uy * thumbSideSign
    val ny = ux * thumbSideSign

    val tip = Offset(wrist.x + ux * handLength, wrist.y + uy * handLength)
    val palmR = handLength * 0.36f
    val tipR = handLength * 0.22f

    // Main palm + finger mitten silhouette
    drawOrganicLimb(
        start = wrist,
        end = tip,
        startRadius = palmR,
        endRadius = tipR,
        bulge = handLength * 0.08f,
        bulgeAt = 0.42f,
        style = style,
        outlineWidthPx = 1.55.dp.toPx()
    )
    // Distinct articulated thumb
    val thumbStart = Offset(wrist.x + ux * handLength * 0.22f + nx * palmR * 0.45f, wrist.y + uy * handLength * 0.22f + ny * palmR * 0.45f)
    val thumbEnd = Offset(wrist.x + ux * handLength * 0.62f + nx * palmR * 1.15f, wrist.y + uy * handLength * 0.62f + ny * palmR * 1.15f)
    drawOrganicLimb(
        start = thumbStart,
        end = thumbEnd,
        startRadius = palmR * 0.42f,
        endRadius = palmR * 0.26f,
        style = style,
        outlineWidthPx = 1.35.dp.toPx()
    )
}

/**
 * Draws a continuous sculpted human foot silhouette (ankle, rounded heel, plantar arch,
 * ball of foot, and articulated toes that can lift/dorsiflex cleanly).
 */
internal fun DrawScope.drawContinuousAnatomicalFoot(
    ankle: Offset,
    heel: Offset,
    ball: Offset,
    toeLiftFraction: Float = 0f,
    footScale: Float = 1f,
    style: LimbStyle = LimbStyle.BODY,
    toeStyle: LimbStyle = LimbStyle.PRIMARY
) {
    val h = size.height
    val toeAngle = -0.58f * toeLiftFraction
    val toeLen = (ball.x - heel.x) * 0.56f
    val toeTip = Offset(
        ball.x + toeLen * cos(toeAngle),
        ball.y + toeLen * sin(toeAngle) - h * 0.015f * footScale
    )

    val heelRad = h * 0.062f * footScale
    val ballTopOffset = h * 0.072f * footScale
    val instepY = (ankle.y + ball.y) * 0.52f

    // Continuous unified foot + toes contour
    val footPath = Path().apply {
        moveTo(ankle.x - h * 0.065f * footScale, ankle.y)
        // Achilles tendon curving cleanly to rounded heel
        cubicTo(
            ankle.x - h * 0.078f * footScale, heel.y - heelRad * 1.4f,
            heel.x - heelRad * 1.15f, heel.y - heelRad * 0.3f,
            heel.x, heel.y
        )
        // Plantar arch to ball of foot
        cubicTo(
            heel.x + (ball.x - heel.x) * 0.36f, heel.y - h * 0.036f * footScale,
            heel.x + (ball.x - heel.x) * 0.72f, ball.y - h * 0.018f * footScale,
            ball.x, ball.y
        )
        // Under-toes contour lifting toward toe tip
        quadraticTo(
            (ball.x + toeTip.x) * 0.5f,
            (ball.y + toeTip.y) * 0.5f + h * 0.012f * footScale,
            toeTip.x,
            toeTip.y + h * 0.018f * footScale
        )
        // Rounded big-toe cap
        cubicTo(
            toeTip.x + h * 0.045f * footScale, toeTip.y + h * 0.006f * footScale,
            toeTip.x + h * 0.045f * footScale, toeTip.y - h * 0.036f * footScale,
            toeTip.x - h * 0.008f * footScale, toeTip.y - h * 0.038f * footScale
        )
        // Top of toes curving smoothly into forefoot & ankle
        quadraticTo(
            ball.x + h * 0.01f * footScale,
            ball.y - ballTopOffset * 0.92f,
            ball.x - h * 0.03f * footScale,
            ball.y - ballTopOffset
        )
        cubicTo(
            ankle.x + h * 0.14f * footScale,
            instepY,
            ankle.x + h * 0.085f * footScale,
            ankle.y + h * 0.06f * footScale,
            ankle.x + h * 0.068f * footScale,
            ankle.y
        )
        close()
    }

    val (topCol, botCol, strokeCol) = paletteForStyle(style)
    drawPath(
        path = footPath,
        brush = Brush.verticalGradient(
            colors = listOf(topCol, botCol),
            startY = ankle.y,
            endY = maxOf(heel.y, ball.y)
        )
    )
    if (toeLiftFraction > 0.05f && toeStyle == LimbStyle.PRIMARY) {
        // Subtle active mint highlight on lifted forefoot/toes
        drawCircle(
            color = StretchDrawPalette.primaryFillBottom.copy(alpha = 0.45f * toeLiftFraction),
            radius = h * 0.075f * footScale,
            center = Offset((ball.x + toeTip.x) * 0.5f, (ball.y + toeTip.y) * 0.5f)
        )
    }
    drawPath(
        path = footPath,
        color = strokeCol,
        style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Subtle secondary toe-line detail for instant foot readability
    drawLine(
        color = strokeCol.copy(alpha = 0.45f),
        start = Offset(ball.x + h * 0.01f * footScale, ball.y - h * 0.025f * footScale),
        end = Offset(toeTip.x - h * 0.025f * footScale, toeTip.y - h * 0.008f * footScale),
        strokeWidth = 1.3.dp.toPx(),
        cap = StrokeCap.Round
    )
}

