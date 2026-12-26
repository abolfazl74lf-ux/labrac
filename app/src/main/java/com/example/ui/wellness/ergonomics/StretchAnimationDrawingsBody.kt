package com.example.ui.wellness.ergonomics

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// 3. BIOSAFETY HOOD LUMBAR & SHOULDER (Spine & Posture Illustrations)
// ============================================================================

internal fun DrawScope.drawLumbarExtensionArch(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height
    val floorY = h * 0.90f

    drawFloorOrMat(floorY, w * 0.18f, w * 0.82f, showMat = true)

    val foot = Offset(w * 0.49f, floorY - 3.dp.toPx())
    val knee = Offset(w * 0.50f, h * 0.72f)
    val neutralHip = Offset(w * 0.49f, h * 0.54f)
    val neutralShoulder = Offset(w * 0.49f, h * 0.33f)

    // Ghost upright standing silhouette behind moving torso
    drawOrganicLimb(neutralHip, neutralShoulder, h * 0.088f, h * 0.080f, style = LimbStyle.GHOST)
    drawHeadProfile(Offset(w * 0.49f, h * 0.175f), h * 0.095f, facingRight = true, isGhost = true)

    // Animated arched lumbar & upper body
    val hip = Offset(w * (0.49f + 0.055f * t), h * 0.545f)
    val shoulder = Offset(w * (0.49f - 0.10f * t), h * 0.34f)
    val head = Offset(w * (0.49f - 0.145f * t), h * 0.19f)

    // Continuous standing leg + planted foot
    drawContinuousJointedLimb(foot, knee, hip, h * 0.042f, h * 0.054f, h * 0.070f, style = LimbStyle.BODY)
    drawOrganicLimb(foot, Offset(foot.x + w * 0.072f, foot.y), h * 0.030f, h * 0.020f, style = LimbStyle.BODY)

    // Glowing halo over lumbar curve / erector spinae
    drawMuscleGlow(Offset(hip.x - w * 0.03f, hip.y - h * 0.07f), h * 0.145f, pulse, holdIntensity)

    // Smooth curved torso contour (graceful backward arch)
    val torsoPath = Path().apply {
        val midHipBack = Offset(hip.x - w * 0.048f, hip.y)
        val midHipFront = Offset(hip.x + w * 0.052f, hip.y)
        val midShBack = Offset(shoulder.x - w * 0.042f, shoulder.y)
        val midShFront = Offset(shoulder.x + w * 0.046f, shoulder.y)
        moveTo(midHipBack.x, midHipBack.y)
        quadraticTo(hip.x - w * (0.04f - 0.035f * t), (hip.y + shoulder.y) * 0.5f, midShBack.x, midShBack.y)
        lineTo(midShFront.x, midShFront.y)
        quadraticTo(hip.x + w * (0.05f + 0.035f * t), (hip.y + shoulder.y) * 0.5f, midHipFront.x, midHipFront.y)
        close()
    }
    drawPath(
        torsoPath,
        brush = Brush.verticalGradient(
            listOf(StretchDrawPalette.primaryFillTop, StretchDrawPalette.primaryFillBottom),
            startY = shoulder.y,
            endY = hip.y
        )
    )
    drawPath(torsoPath, StretchDrawPalette.outline, style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

    // Continuous supporting arm + recognizable hand resting firmly on lower back / hips
    val elbow = Offset(shoulder.x - w * 0.07f, (shoulder.y + hip.y) * 0.52f)
    val wristOnBack = Offset(hip.x - w * 0.05f, hip.y - h * 0.04f)
    drawContinuousJointedLimb(shoulder, elbow, wristOnBack, h * 0.044f, h * 0.036f, h * 0.026f, style = LimbStyle.ASSIST, outlineWidthPx = 1.6.dp.toPx())
    drawCompactHandSilhouette(
        wrist = wristOnBack,
        angleDeg = 72f,
        handLength = h * 0.085f,
        style = LimbStyle.ASSIST,
        thumbSideSign = -1f
    )

    // Head gazing gently upward
    drawHeadProfile(head, h * 0.095f, facingRight = true, tiltDeg = -18f * t)

    // Backward arch directional arc
    drawCurvedMotionArc(
        topLeft = Offset(w * 0.24f, h * 0.14f),
        arcSize = Size(w * 0.20f, h * 0.36f),
        startAngle = -52f,
        sweepAngle = -72f
    )
}

internal fun DrawScope.drawSpinalCatCowWave(t: Float, pulse: Float, holdIntensity: Float) {
    // t ranges smoothly from -1f (Cat round upward) to +1f (Cow arch downward)
    val w = size.width
    val h = size.height
    val floorY = h * 0.90f
    val benchY = h * 0.54f

    drawFloorOrMat(floorY, w * 0.14f, w * 0.88f, showMat = true)

    // Sleek minimalist lab bench prop on the right
    val benchTopLeft = Offset(w * 0.62f, benchY - 4.dp.toPx())
    drawRoundRect(
        color = StretchDrawPalette.propFill,
        topLeft = benchTopLeft,
        size = Size(w * 0.24f, 10.dp.toPx()),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
    drawRoundRect(
        color = StretchDrawPalette.propStroke,
        topLeft = benchTopLeft,
        size = Size(w * 0.24f, 10.dp.toPx()),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        style = Stroke(1.3.dp.toPx())
    )
    drawLine(
        color = StretchDrawPalette.propStroke,
        start = Offset(w * 0.66f, benchY + 6.dp.toPx()),
        end = Offset(w * 0.66f, floorY),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = StretchDrawPalette.propStroke,
        start = Offset(w * 0.82f, benchY + 6.dp.toPx()),
        end = Offset(w * 0.82f, floorY),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round
    )

    val hip = Offset(w * 0.30f, h * 0.53f)
    val shoulder = Offset(w * 0.55f, h * 0.49f)
    val ankle = Offset(w * 0.28f, floorY - 3.dp.toPx())
    val knee = Offset(w * 0.295f, h * 0.71f)

    // Standing leg + planted foot
    drawContinuousJointedLimb(ankle, knee, hip, h * 0.044f, h * 0.056f, h * 0.070f, style = LimbStyle.BODY)
    drawOrganicLimb(ankle, Offset(ankle.x + w * 0.07f, ankle.y), h * 0.028f, h * 0.018f, style = LimbStyle.BODY)

    // Arms + recognizable flat hands supporting on lab bench edge
    val benchWrist = Offset(w * 0.64f, benchY - 7.dp.toPx())
    drawOrganicLimb(shoulder, benchWrist, h * 0.048f, h * 0.032f, style = LimbStyle.BODY)
    drawCompactHandSilhouette(
        wrist = benchWrist,
        angleDeg = 4f,
        handLength = h * 0.095f,
        style = LimbStyle.BODY,
        thumbSideSign = -1f
    )

    // Ghost neutral tabletop spine reference
    drawLine(
        color = StretchDrawPalette.ghostStroke,
        start = hip,
        end = shoulder,
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Thoracolumbar spine halo curving with wave
    val midX = (hip.x + shoulder.x) * 0.5f
    val curveAmp = h * 0.16f * t // +t = Cow belly dip, -t = Cat dome upward
    val midSpine = Offset(midX, (hip.y + shoulder.y) * 0.5f + curveAmp)
    drawMuscleGlow(midSpine, h * 0.155f, pulse, holdIntensity)

    // Contoured curving torso / spine ribbon
    val thick = h * 0.068f
    val spineRibbon = Path().apply {
        moveTo(hip.x - w * 0.01f, hip.y - thick * 0.7f)
        quadraticTo(midX, midSpine.y - thick * 0.72f, shoulder.x, shoulder.y - thick * 0.68f)
        lineTo(shoulder.x, shoulder.y + thick * 0.68f)
        quadraticTo(midX, midSpine.y + thick * 0.76f, hip.x + w * 0.01f, hip.y + thick * 0.72f)
        close()
    }
    drawPath(
        spineRibbon,
        brush = Brush.verticalGradient(
            listOf(StretchDrawPalette.primaryFillTop, StretchDrawPalette.primaryFillBottom),
            startY = midSpine.y - thick,
            endY = midSpine.y + thick
        )
    )
    drawPath(spineRibbon, StretchDrawPalette.outline, style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

    // Head lifting gently on Cow, tucking softly on Cat
    val headCenter = Offset(shoulder.x + w * 0.075f, shoulder.y - h * (0.115f + 0.05f * t))
    drawHeadProfile(headCenter, h * 0.092f, facingRight = true, tiltDeg = -18f * t)

    // Vertical wave cue arrow above spine
    if (t >= 0f) {
        drawSmoothMotionArrow(Offset(midX, h * 0.18f), Offset(midX, h * 0.36f))
    } else {
        drawSmoothMotionArrow(Offset(midX, h * 0.34f), Offset(midX, h * 0.16f))
    }
}

// ============================================================================
// 4. FUME HOOD LEG & FOOT FATIGUE (Lower-Body & Circulation Illustrations)
// ============================================================================

internal fun DrawScope.drawCalfStepStretch(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height
    val floorY = h * 0.90f

    drawFloorOrMat(floorY, w * 0.12f, w * 0.88f, showMat = true)

    // Minimalist rounded lab wall / column on the right
    drawRoundRect(
        color = StretchDrawPalette.propFill,
        topLeft = Offset(w * 0.73f, h * 0.12f),
        size = Size(w * 0.06f, floorY - h * 0.12f),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
    drawRoundRect(
        color = StretchDrawPalette.propStroke,
        topLeft = Offset(w * 0.73f, h * 0.12f),
        size = Size(w * 0.06f, floorY - h * 0.12f),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        style = Stroke(1.3.dp.toPx())
    )

    val backFoot = Offset(w * 0.25f, floorY - 3.dp.toPx())
    val frontFoot = Offset(w * 0.56f, floorY - 3.dp.toPx())

    // Ghost upright starting back posture
    drawOrganicLimb(backFoot, Offset(w * 0.43f, h * 0.50f), h * 0.044f, h * 0.064f, style = LimbStyle.GHOST)

    val hip = Offset(w * (0.44f + 0.075f * t), h * 0.51f)
    val frontKnee = Offset(w * (0.55f + 0.08f * t), h * 0.69f)
    val shoulder = Offset(w * (0.51f + 0.08f * t), h * 0.29f)

    // Highlight halo on stretched gastrocnemius / Achilles
    val calfCenter = Offset(
        backFoot.x + (hip.x - backFoot.x) * 0.36f,
        backFoot.y + (hip.y - backFoot.y) * 0.36f
    )
    drawMuscleGlow(calfCenter, h * 0.15f, pulse, holdIntensity)

    // Back straight stretching leg with realistic calf belly & flat planted heel
    drawOrganicLimb(backFoot, hip, h * 0.042f, h * 0.068f, bulge = h * 0.018f, bulgeAt = 0.34f, style = LimbStyle.PRIMARY)
    drawOrganicLimb(backFoot, Offset(backFoot.x + w * 0.075f, backFoot.y), h * 0.030f, h * 0.020f, style = LimbStyle.PRIMARY)

    // Front bent support leg & foot (continuous hip -> knee -> ankle)
    drawContinuousJointedLimb(hip, frontKnee, frontFoot, h * 0.066f, h * 0.052f, h * 0.038f, style = LimbStyle.BODY)
    drawOrganicLimb(frontFoot, Offset(frontFoot.x + w * 0.075f, frontFoot.y), h * 0.030f, h * 0.020f, style = LimbStyle.BODY)

    // Upright leaning torso, arm + recognizable hand bracing against wall, and head
    drawOrganicLimb(hip, shoulder, h * 0.072f, h * 0.064f, style = LimbStyle.BODY)
    val wallWrist = Offset(w * 0.705f, h * 0.335f)
    drawOrganicLimb(shoulder, wallWrist, h * 0.044f, h * 0.030f, style = LimbStyle.ASSIST, outlineWidthPx = 1.6.dp.toPx())
    drawCompactHandSilhouette(
        wrist = wallWrist,
        angleDeg = -62f,
        handLength = h * 0.095f,
        style = LimbStyle.ASSIST,
        thumbSideSign = -1f
    )
    drawHeadProfile(Offset(shoulder.x + w * 0.018f, h * 0.15f), h * 0.088f, facingRight = true, tiltDeg = 8f * t)

    // Forward lean arrow
    drawSmoothMotionArrow(Offset(w * 0.50f, h * 0.55f), Offset(w * 0.66f, h * 0.55f))
}

internal fun DrawScope.drawStandingQuadPull(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height
    val floorY = h * 0.90f

    drawFloorOrMat(floorY, w * 0.16f, w * 0.84f, showMat = true)

    // Minimalist lab bench edge on the left for balance
    drawRoundRect(
        color = StretchDrawPalette.propFill,
        topLeft = Offset(w * 0.18f, h * 0.50f),
        size = Size(w * 0.16f, 8.dp.toPx()),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
    drawLine(
        color = StretchDrawPalette.propStroke,
        start = Offset(w * 0.21f, h * 0.54f),
        end = Offset(w * 0.21f, floorY),
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round
    )

    val hip = Offset(w * 0.47f, h * 0.52f)
    val shoulder = Offset(w * 0.47f, h * 0.28f)
    val standingFoot = Offset(w * 0.46f, floorY - 3.dp.toPx())
    val knee = Offset(w * 0.495f, h * 0.72f)

    // Balance arm + recognizable hand resting on bench edge
    val benchWrist = Offset(w * 0.30f, h * 0.49f)
    drawOrganicLimb(shoulder, benchWrist, h * 0.042f, h * 0.028f, style = LimbStyle.ASSIST, outlineWidthPx = 1.6.dp.toPx())
    drawCompactHandSilhouette(
        wrist = benchWrist,
        angleDeg = 175f,
        handLength = h * 0.085f,
        style = LimbStyle.ASSIST,
        thumbSideSign = 1f
    )

    // Standing leg + planted foot + upright torso + head
    drawOrganicLimb(standingFoot, hip, h * 0.046f, h * 0.068f, style = LimbStyle.BODY)
    drawOrganicLimb(standingFoot, Offset(standingFoot.x + w * 0.068f, standingFoot.y), h * 0.028f, h * 0.020f, style = LimbStyle.BODY)
    drawOrganicLimb(hip, shoulder, h * 0.072f, h * 0.066f, style = LimbStyle.BODY)
    drawHeadProfile(Offset(w * 0.475f, h * 0.14f), h * 0.088f, facingRight = false)

    // Ghost lowered lower-leg position
    drawOrganicLimb(
        knee,
        Offset(knee.x + h * 0.22f * cos(0.32f), knee.y + h * 0.12f * sin(0.32f)),
        h * 0.048f,
        h * 0.034f,
        style = LimbStyle.GHOST
    )

    // Quadriceps / anterior hip flexor glow
    drawMuscleGlow(Offset(w * 0.485f, h * 0.62f), h * 0.14f, pulse, holdIntensity)

    // Continuous thigh -> bent knee -> pulled rear ankle + foot
    val shinAngle = 0.25f + 1.38f * t
    val shinLen = h * 0.23f
    val ankle = Offset(
        knee.x + shinLen * cos(shinAngle) * 1.15f,
        knee.y - shinLen * sin(shinAngle) * 0.65f
    )
    drawContinuousJointedLimb(hip, knee, ankle, h * 0.066f, h * 0.052f, h * 0.032f, style = LimbStyle.PRIMARY)
    drawOrganicLimb(ankle, Offset(ankle.x + w * 0.05f, ankle.y + h * 0.02f), h * 0.026f, h * 0.018f, style = LimbStyle.PRIMARY)

    // Reaching arm behind + recognizable hand grasping ankle
    val gripWrist = Offset(ankle.x - w * 0.01f, ankle.y - h * 0.055f)
    drawOrganicLimb(shoulder, gripWrist, h * 0.040f, h * 0.026f, style = LimbStyle.ASSIST, outlineWidthPx = 1.6.dp.toPx())
    drawCompactHandSilhouette(
        wrist = gripWrist,
        angleDeg = 78f,
        handLength = h * 0.088f,
        style = LimbStyle.ASSIST,
        thumbSideSign = -1f
    )

    // Upward pull arc arrow
    drawCurvedMotionArc(
        topLeft = Offset(w * 0.56f, h * 0.50f),
        arcSize = Size(w * 0.18f, h * 0.30f),
        startAngle = 58f,
        sweepAngle = -80f
    )
}

internal fun DrawScope.drawPlantarToeLift(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height
    val floorY = h * 0.84f

    drawFloorOrMat(floorY, w * 0.14f, w * 0.86f, showMat = true)

    val ankle = Offset(w * 0.34f, h * 0.44f)
    val heel = Offset(w * 0.28f, floorY - 3.dp.toPx())
    val ball = Offset(w * 0.55f, floorY - 3.dp.toPx())

    // Ghost flat toes resting on mat
    drawOrganicLimb(
        start = ball,
        end = Offset(w * 0.72f, floorY - h * 0.045f),
        startRadius = h * 0.044f,
        endRadius = h * 0.030f,
        style = LimbStyle.GHOST
    )

    // Lower shin & calf sleeve accent
    drawOrganicLimb(
        start = Offset(w * 0.34f, h * 0.08f),
        end = ankle,
        startRadius = h * 0.095f,
        endRadius = h * 0.072f,
        bulge = h * 0.018f,
        bulgeAt = 0.25f,
        style = LimbStyle.BODY
    )
    drawLine(
        color = StretchDrawPalette.sleeveFill.copy(alpha = 0.72f),
        start = Offset(w * 0.245f, h * 0.16f),
        end = Offset(w * 0.435f, h * 0.16f),
        strokeWidth = 3.2.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Glowing halo under the plantar fascia arch
    drawMuscleGlow(Offset(w * 0.45f, floorY - h * 0.08f), h * 0.165f, pulse, holdIntensity)

    // Unified continuous anatomical foot with sculpted toes lifting off the mat
    drawContinuousAnatomicalFoot(
        ankle = ankle,
        heel = heel,
        ball = ball,
        toeLiftFraction = t,
        footScale = 1f,
        style = LimbStyle.BODY,
        toeStyle = LimbStyle.PRIMARY
    )

    // Delicate glowing tension line showing plantar fascia lengthening
    val fasciaPath = Path().apply {
        moveTo(heel.x + w * 0.02f, floorY - h * 0.035f)
        quadraticTo(w * 0.42f, floorY - h * 0.075f, ball.x, floorY - h * 0.035f)
    }
    drawPath(
        fasciaPath,
        color = StretchDrawPalette.tensionCore.copy(alpha = 0.6f * pulse),
        style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round)
    )

    // Crisp upward directional arrow
    drawSmoothMotionArrow(
        start = Offset(w * 0.74f, floorY - h * 0.05f),
        end = Offset(w * 0.74f, floorY - h * 0.34f)
    )
}

internal fun DrawScope.drawAnkleMobilityCircles(cycle: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height
    val floorY = h * 0.90f

    drawFloorOrMat(floorY, w * 0.14f, w * 0.86f, showMat = false)

    val knee = Offset(w * 0.41f, h * 0.12f)
    val ankle = Offset(w * 0.41f, h * 0.49f)

    // Lifted rounded shin + cuff accent
    drawOrganicLimb(
        start = knee,
        end = ankle,
        startRadius = h * 0.090f,
        endRadius = h * 0.068f,
        bulge = h * 0.018f,
        bulgeAt = 0.25f,
        style = LimbStyle.BODY
    )
    drawLine(
        color = StretchDrawPalette.sleeveFill.copy(alpha = 0.72f),
        start = Offset(w * 0.32f, h * 0.20f),
        end = Offset(w * 0.50f, h * 0.20f),
        strokeWidth = 3.2.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Halo around ankle joint & tibialis anterior
    drawMuscleGlow(ankle, h * 0.155f, pulse, holdIntensity)

    // Smooth circular orbit motion in first 65%, point & flex wave in final 35%
    val orbitCenter = Offset(w * 0.61f, h * 0.60f)
    val rx = w * 0.075f
    val ry = h * 0.13f
    val theta = if (cycle < 0.65f) {
        (cycle / 0.65f) * 2f * PI.toFloat()
    } else {
        val local = (cycle - 0.65f) / 0.35f
        sin(local * 2f * PI.toFloat()) * 1.1f
    }

    val footPitchDeg = 18f * sin(theta)
    val footShiftX = rx * 0.35f * cos(theta)
    val footShiftY = ry * 0.28f * sin(theta)
    val heel = Offset(w * 0.36f + footShiftX * 0.3f, h * 0.67f + footShiftY * 0.4f)
    val ball = Offset(w * 0.56f + footShiftX, h * 0.67f + footShiftY)

    rotate(degrees = footPitchDeg, pivot = ankle) {
        drawContinuousAnatomicalFoot(
            ankle = ankle,
            heel = heel,
            ball = ball,
            toeLiftFraction = (-sin(theta)).coerceIn(0f, 0.7f),
            footScale = 0.78f,
            style = LimbStyle.PRIMARY,
            toeStyle = LimbStyle.PRIMARY
        )
    }

    // Clean circular directional orbit arrow
    drawCurvedMotionArc(
        topLeft = Offset(orbitCenter.x - rx * 1.25f, orbitCenter.y - ry * 1.20f),
        arcSize = Size(rx * 2.5f, ry * 2.4f),
        startAngle = -55f,
        sweepAngle = 275f
    )
}
