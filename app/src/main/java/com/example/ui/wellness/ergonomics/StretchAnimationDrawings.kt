package com.example.ui.wellness.ergonomics

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// 1. PIPETTING THUMB & FOREARM RELIEF (Hand / Wrist / Nerve Illustrations)
// ============================================================================

internal fun DrawScope.drawThumbExtensionPull(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height

    // Subtle upper-arm / shoulder cue on left so forearm-to-hand orientation is unmistakable
    val shoulder = Offset(w * 0.06f, h * 0.44f)
    val elbow = Offset(w * 0.16f, h * 0.47f)
    val wrist = Offset(w * 0.42f, h * 0.42f)

    drawOrganicLimb(
        start = shoulder,
        end = elbow,
        startRadius = h * 0.135f,
        endRadius = h * 0.115f,
        style = LimbStyle.BODY
    )

    // Glowing halo over Thenar Eminence / Flexor Pollicis Longus
    drawMuscleGlow(
        center = Offset(w * 0.48f, h * 0.50f),
        radius = h * 0.15f,
        pulse = pulse,
        holdIntensity = holdIntensity
    )

    // Continuous forearm -> palm -> 4 natural fingers + articulated opposable thumb pulling down/back
    val neutralThumbAngle = 0.36f
    val activeThumbAngle = 0.36f + 0.96f * t
    val handAnchors = drawContinuousOpenHand(
        forearmStart = elbow,
        wrist = wrist,
        handLength = w * 0.30f,
        palmHalfWidth = h * 0.135f,
        thumbAngleRad = activeThumbAngle,
        thumbLength = h * 0.25f,
        style = LimbStyle.BODY,
        thumbStyle = LimbStyle.PRIMARY,
        drawGhostThumbAtRad = neutralThumbAngle
    )

    // Recognizable opposite assisting hand wrapping fingers & thumb around the thumb to pull down/back
    val pullApproachDeg = -118f + 16f * t
    drawRecognizableAssistHand(
        contactPoint = handAnchors.thumbTip,
        approachAngleDeg = pullApproachDeg,
        handSize = h * 0.185f,
        mode = AssistHandMode.GRIPPING_THUMB
    )

    // Curved directional motion arrow showing gentle downward & backward thumb pull
    drawCurvedMotionArc(
        topLeft = Offset(handAnchors.thumbBase.x - w * 0.02f, handAnchors.thumbBase.y - h * 0.01f),
        arcSize = Size(w * 0.19f, h * 0.36f),
        startAngle = 14f,
        sweepAngle = 70f
    )
}

internal fun DrawScope.drawPrayerWristFlexor(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height
    val cx = w * 0.50f

    val neckBase = Offset(cx, h * 0.38f)
    val shoulderHalfW = w * 0.155f
    val leftShoulder = Offset(cx - shoulderHalfW, h * 0.44f)
    val rightShoulder = Offset(cx + shoulderHalfW, h * 0.44f)

    // Recognizable human figure: head + torso behind prayer hands
    drawFrontTorso(
        neckCenter = neckBase,
        shoulderHalfW = shoulderHalfW,
        waistHalfW = w * 0.115f,
        height = h * 0.54f
    )
    drawHeadFront(center = Offset(cx, h * 0.215f), radius = h * 0.12f)

    // Hands move smoothly from high chest prayer position downward toward waist
    val wristY = h * (0.58f + 0.18f * t)
    val elbowSpread = w * (0.175f + 0.085f * t)
    val elbowY = h * (0.76f + 0.04f * t)
    val handLength = h * 0.22f

    // Ghosted starting high prayer hands
    drawCompactHandSilhouette(
        wrist = Offset(cx - 5.dp.toPx(), h * 0.58f),
        angleDeg = -90f,
        handLength = handLength,
        style = LimbStyle.GHOST,
        thumbSideSign = -1f
    )
    drawCompactHandSilhouette(
        wrist = Offset(cx + 5.dp.toPx(), h * 0.58f),
        angleDeg = -90f,
        handLength = handLength,
        style = LimbStyle.GHOST,
        thumbSideSign = 1f
    )

    // Wrist flexor glow centered on both wrists
    drawMuscleGlow(Offset(cx, wristY + h * 0.01f), h * 0.16f, pulse, holdIntensity)

    // Continuous left and right arms (shoulder -> elbow -> wrist)
    val leftWrist = Offset(cx - 5.dp.toPx(), wristY)
    val rightWrist = Offset(cx + 5.dp.toPx(), wristY)
    drawContinuousJointedLimb(
        start = leftShoulder,
        joint = Offset(cx - elbowSpread, elbowY),
        end = leftWrist,
        startRadius = h * 0.056f,
        jointRadius = h * 0.046f,
        endRadius = h * 0.036f,
        style = LimbStyle.BODY
    )
    drawContinuousJointedLimb(
        start = rightShoulder,
        joint = Offset(cx + elbowSpread, elbowY),
        end = rightWrist,
        startRadius = h * 0.056f,
        jointRadius = h * 0.046f,
        endRadius = h * 0.036f,
        style = LimbStyle.BODY
    )

    // Pressed prayer hands with distinct palm & thumb profiles
    drawCompactHandSilhouette(
        wrist = leftWrist,
        angleDeg = -90f,
        handLength = handLength,
        style = LimbStyle.PRIMARY,
        thumbSideSign = -1f
    )
    drawCompactHandSilhouette(
        wrist = rightWrist,
        angleDeg = -90f,
        handLength = handLength,
        style = LimbStyle.PRIMARY,
        thumbSideSign = 1f
    )
    // Center seam where palms press evenly together
    drawLine(
        color = StretchDrawPalette.outline,
        start = Offset(cx, wristY - handLength * 0.94f),
        end = Offset(cx, wristY + h * 0.01f),
        strokeWidth = 1.9.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Downward motion arrows beside hands
    drawSmoothMotionArrow(
        start = Offset(cx + w * 0.13f, h * 0.42f),
        end = Offset(cx + w * 0.13f, h * 0.70f)
    )
}

internal fun DrawScope.drawWristExtensorPress(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height

    // Minimalist lab bench base below
    val benchY = h * 0.87f
    drawFloorOrMat(benchY, w * 0.12f, w * 0.88f, showMat = false)

    // Clear side-view upper-body cue on the left for unmistakable orientation
    val shoulder = Offset(w * 0.17f, h * 0.43f)
    val torsoPath = Path().apply {
        moveTo(w * 0.08f, h * 0.92f)
        cubicTo(w * 0.08f, h * 0.68f, w * 0.09f, h * 0.48f, w * 0.13f, h * 0.36f)
        lineTo(w * 0.21f, h * 0.36f)
        cubicTo(w * 0.24f, h * 0.50f, w * 0.24f, h * 0.72f, w * 0.22f, h * 0.92f)
        close()
    }
    drawPath(
        torsoPath,
        brush = Brush.verticalGradient(
            listOf(StretchDrawPalette.torsoFillTop, StretchDrawPalette.torsoFillBottom),
            startY = h * 0.36f,
            endY = h * 0.92f
        )
    )
    drawPath(torsoPath, StretchDrawPalette.outline, style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawHeadProfile(center = Offset(w * 0.175f, h * 0.22f), radius = h * 0.115f, facingRight = true)

    val wrist = Offset(w * 0.50f, h * 0.43f)

    // Ghost neutral horizontal hand extending forward
    drawOrganicLimb(
        start = wrist,
        end = Offset(wrist.x + w * 0.18f, wrist.y),
        startRadius = h * 0.050f,
        endRadius = h * 0.026f,
        style = LimbStyle.GHOST
    )

    // Dorsal wrist & extensor carpi glow
    drawMuscleGlow(Offset(wrist.x - w * 0.03f, wrist.y - h * 0.01f), h * 0.145f, pulse, holdIntensity)

    // Sleeve cuff accent near shoulder
    drawLine(
        color = StretchDrawPalette.sleeveFill.copy(alpha = 0.72f),
        start = Offset(shoulder.x + w * 0.045f, shoulder.y - h * 0.075f),
        end = Offset(shoulder.x + w * 0.045f, shoulder.y + h * 0.075f),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Smooth continuous arm -> flexing wrist -> downward-pointing fingers
    val flexAngle = 0.16f + 1.24f * t
    val handAnchors = drawContinuousSideFlexHand(
        elbow = shoulder,
        wrist = wrist,
        flexAngleRad = flexAngle,
        palmLength = h * 0.19f,
        fingerLength = h * 0.16f,
        forearmRadius = h * 0.078f,
        style = LimbStyle.PRIMARY
    )

    // Recognizable opposite assisting hand pressing gently against the back (dorsal surface) of the bent hand
    val pressApproachDeg = ((flexAngle * 180f / PI.toFloat()) + 162f)
    drawRecognizableAssistHand(
        contactPoint = handAnchors.dorsalCenter,
        approachAngleDeg = pressApproachDeg,
        handSize = h * 0.195f,
        mode = AssistHandMode.PRESSING_PALM
    )

    // Curved arc arrow showing wrist downward flexion toward the bench
    drawCurvedMotionArc(
        topLeft = Offset(wrist.x - w * 0.02f, wrist.y - h * 0.02f),
        arcSize = Size(w * 0.18f, h * 0.35f),
        startAngle = -6f,
        sweepAngle = 72f
    )
}

internal fun DrawScope.drawMedianNerveGlide(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height

    val neckCenter = Offset(w * 0.28f, h * 0.42f)
    val shoulder = Offset(w * 0.33f, h * 0.50f)

    // Torso silhouette
    drawFrontTorso(
        neckCenter = neckCenter,
        shoulderHalfW = w * 0.115f,
        waistHalfW = w * 0.088f,
        height = h * 0.48f
    )

    // Ghost upright head
    drawHeadFront(center = Offset(w * 0.28f, h * 0.25f), radius = h * 0.125f, isGhost = true)

    // Active head tilting gently opposite the extended arm
    val headTilt = -16f * t
    val headCenter = Offset(w * (0.28f - 0.035f * t), h * (0.255f + 0.015f * t))
    drawHeadFront(center = headCenter, radius = h * 0.125f, tiltDeg = headTilt)

    // Arm geometry interpolating from relaxed bent elbow -> extended nerve glide
    val elbow = Offset(
        w * (0.45f + 0.07f * t),
        h * (0.62f - 0.06f * t)
    )
    val wrist = Offset(
        w * (0.50f + 0.21f * t),
        h * (0.48f + 0.05f * t)
    )
    val handAngleDeg = -74f + 56f * t

    // Ghost starting arm
    drawContinuousJointedLimb(
        start = shoulder,
        joint = Offset(w * 0.45f, h * 0.62f),
        end = Offset(w * 0.50f, h * 0.48f),
        startRadius = h * 0.065f,
        jointRadius = h * 0.052f,
        endRadius = h * 0.038f,
        style = LimbStyle.GHOST
    )

    // Target carpal tunnel / median nerve halo
    drawMuscleGlow(wrist, h * 0.135f, pulse, holdIntensity)

    // Continuous arm + recognizable open hand
    drawContinuousJointedLimb(
        start = shoulder,
        joint = elbow,
        end = wrist,
        startRadius = h * 0.065f,
        jointRadius = h * 0.052f,
        endRadius = h * 0.038f,
        style = LimbStyle.PRIMARY
    )
    drawCompactHandSilhouette(
        wrist = wrist,
        angleDeg = handAngleDeg,
        handLength = h * 0.145f,
        style = LimbStyle.PRIMARY,
        thumbSideSign = -1f
    )

    // Glowing Median Nerve ribbon flowing smoothly along shoulder -> elbow -> carpal tunnel -> palm
    val handRad = (handAngleDeg * PI / 180.0).toFloat()
    val nervePath = Path().apply {
        moveTo(shoulder.x, shoulder.y + h * 0.01f)
        quadraticTo(elbow.x, elbow.y - h * 0.01f, wrist.x, wrist.y)
        lineTo(wrist.x + cos(handRad) * h * 0.09f, wrist.y + sin(handRad) * h * 0.09f)
    }
    drawPath(
        path = nervePath,
        color = StretchDrawPalette.nerveAccent.copy(alpha = 0.62f * pulse),
        style = Stroke(
            width = 2.6.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), phase = -t * 36f)
        )
    )

    // Opposing directional arrows: head away (left), wrist gliding outward (right)
    drawSmoothMotionArrow(Offset(w * 0.25f, h * 0.11f), Offset(w * 0.15f, h * 0.14f))
    drawSmoothMotionArrow(Offset(w * 0.62f, h * 0.68f), Offset(w * 0.78f, h * 0.60f))
}

// ============================================================================
// 2. MICROSCOPE NECK & SPINE RESET (Cervical / Upper-Body Illustrations)
// ============================================================================

internal fun DrawScope.drawCervicalChinTuck(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height

    val shoulderCenter = Offset(w * 0.45f, h * 0.62f)
    val neckBase = Offset(w * 0.44f, h * 0.56f)

    // Vertical ideal posture alignment guideline
    drawLine(
        color = StretchDrawPalette.sleeveFill.copy(alpha = 0.28f),
        start = Offset(w * 0.44f, h * 0.12f),
        end = Offset(w * 0.44f, h * 0.92f),
        strokeWidth = 1.4.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
    )

    // Ghosted forward-head microscope posture
    drawHeadProfile(
        center = Offset(w * 0.54f, h * 0.31f),
        radius = h * 0.155f,
        facingRight = true,
        tiltDeg = 10f,
        isGhost = true
    )

    // Glowing suboccipital & deep cervical flexor highlight
    drawMuscleGlow(Offset(w * 0.44f, h * 0.48f), h * 0.145f, pulse, holdIntensity)

    // Animated anatomical neck + torso seamlessly joined
    val headX = w * (0.54f - 0.10f * t)
    val headY = h * (0.31f - 0.02f * t)
    val headTilt = 10f * (1f - t)

    val neckTorso = Path().apply {
        moveTo(w * 0.34f, h * 0.94f)
        cubicTo(
            w * 0.33f, h * 0.72f,
            w * 0.35f, h * 0.58f,
            headX - w * 0.042f, headY + h * 0.10f
        )
        lineTo(headX + w * 0.038f, headY + h * 0.10f)
        cubicTo(
            w * 0.56f, h * 0.59f,
            w * 0.58f, h * 0.76f,
            w * 0.55f, h * 0.94f
        )
        close()
    }
    drawPath(
        neckTorso,
        brush = Brush.verticalGradient(
            listOf(StretchDrawPalette.torsoFillTop, StretchDrawPalette.torsoFillBottom),
            startY = headY + h * 0.10f,
            endY = h * 0.94f
        )
    )
    drawPath(neckTorso, StretchDrawPalette.outline, style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

    // Subtle shoulder capsule accent
    drawOval(
        color = StretchDrawPalette.sleeveFill.copy(alpha = 0.22f),
        topLeft = Offset(shoulderCenter.x - w * 0.05f, shoulderCenter.y - h * 0.04f),
        size = Size(w * 0.09f, h * 0.16f)
    )

    drawHeadProfile(
        center = Offset(headX, headY),
        radius = h * 0.155f,
        facingRight = true,
        tiltDeg = headTilt
    )

    // Crisp horizontal retraction arrow
    drawSmoothMotionArrow(
        start = Offset(w * 0.72f, headY + h * 0.03f),
        end = Offset(w * 0.57f, headY + h * 0.03f)
    )
}

internal fun DrawScope.drawLateralNeckTilt(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height
    val cx = w * 0.50f

    val neckBase = Offset(cx, h * 0.54f)
    val shoulderHalfW = w * 0.195f

    // Ghost upright head
    drawHeadFront(center = Offset(cx, h * 0.30f), radius = h * 0.145f, isGhost = true)

    // Relaxed arms hanging down from shoulders (left shoulder pinned down!)
    val leftShoulder = Offset(cx - shoulderHalfW, h * 0.60f + h * 0.015f * t)
    val rightShoulder = Offset(cx + shoulderHalfW, h * 0.60f - h * 0.015f * t)
    drawOrganicLimb(leftShoulder, Offset(leftShoulder.x - w * 0.03f, h * 0.92f + h * 0.02f * t), h * 0.052f, h * 0.042f, style = LimbStyle.BODY)
    drawOrganicLimb(rightShoulder, Offset(rightShoulder.x + w * 0.03f, h * 0.90f), h * 0.052f, h * 0.042f, style = LimbStyle.BODY)

    // Tapered front upper torso & pinned shoulders
    drawFrontTorso(
        neckCenter = neckBase,
        shoulderHalfW = shoulderHalfW,
        waistHalfW = w * 0.14f,
        height = h * 0.42f,
        shoulderTiltY = h * 0.015f * t
    )

    // Animated neck + head tilting gracefully ear-to-shoulder
    val tiltDeg = 22f * t
    val tiltRad = tiltDeg * (PI / 180.0).toFloat()
    val neckLen = h * 0.24f
    val headCenter = Offset(
        neckBase.x + neckLen * sin(tiltRad),
        neckBase.y - neckLen * cos(tiltRad)
    )

    // Highlight ribbon along stretched upper trapezius / scalenes (left side)
    val trapGlow = Offset(cx - w * 0.095f, h * 0.55f)
    drawMuscleGlow(trapGlow, h * 0.15f, pulse, holdIntensity)

    drawOrganicLimb(
        start = Offset(neckBase.x, neckBase.y + h * 0.03f),
        end = Offset(headCenter.x, headCenter.y + h * 0.08f),
        startRadius = h * 0.064f,
        endRadius = h * 0.056f,
        style = LimbStyle.PRIMARY
    )
    drawHeadFront(center = headCenter, radius = h * 0.145f, tiltDeg = tiltDeg)

    val stretchFiber = Path().apply {
        moveTo(cx - w * 0.03f + w * 0.02f * t, h * 0.42f)
        quadraticTo(cx - w * 0.09f, h * 0.54f, cx - w * 0.17f, h * 0.61f)
    }
    drawPath(
        stretchFiber,
        color = StretchDrawPalette.tensionCore.copy(alpha = 0.55f * pulse),
        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
    )

    // Curved overhead arc showing ear-to-shoulder motion + downward anchor cue on opposite shoulder
    drawCurvedMotionArc(
        topLeft = Offset(cx - w * 0.03f, h * 0.10f),
        arcSize = Size(w * 0.22f, h * 0.36f),
        startAngle = -88f,
        sweepAngle = 56f
    )
    drawSmoothMotionArrow(
        start = Offset(cx - shoulderHalfW - w * 0.05f, h * 0.56f),
        end = Offset(cx - shoulderHalfW - w * 0.05f, h * 0.74f)
    )
}

internal fun DrawScope.drawLevatorScapulaeGlance(t: Float, pulse: Float, holdIntensity: Float) {
    // Matches: "Turn head 45 degrees to the right and look down toward your right armpit.
    // Place right hand lightly behind head to apply slight gentle downward overpressure."
    val w = size.width
    val h = size.height
    val cx = w * 0.48f

    val neckBase = Offset(cx, h * 0.54f)
    val shoulderHalfW = w * 0.18f
    val leftShoulder = Offset(cx - shoulderHalfW, h * 0.60f)
    val rightShoulder = Offset(cx + shoulderHalfW, h * 0.60f)

    // Ghost upright head
    drawHeadFront(center = Offset(cx, h * 0.29f), radius = h * 0.14f, isGhost = true)

    // Left arm resting down naturally
    drawOrganicLimb(leftShoulder, Offset(leftShoulder.x - w * 0.03f, h * 0.92f), h * 0.048f, h * 0.040f, style = LimbStyle.BODY)

    // Torso
    drawFrontTorso(
        neckCenter = neckBase,
        shoulderHalfW = shoulderHalfW,
        waistHalfW = w * 0.13f,
        height = h * 0.42f
    )

    // Glow over posterior neck corner (levator scapulae on left/back side)
    drawMuscleGlow(Offset(cx - w * 0.075f, h * 0.52f), h * 0.15f, pulse, holdIntensity)

    // Head turned ~45 deg right and tilted down toward right armpit
    val tiltDeg = 20f * t
    val headCenter = Offset(cx + w * 0.06f * t, h * (0.29f + 0.045f * t))
    drawOrganicLimb(
        start = Offset(neckBase.x, neckBase.y + h * 0.03f),
        end = Offset(headCenter.x, headCenter.y + h * 0.07f),
        startRadius = h * 0.060f,
        endRadius = h * 0.052f,
        style = LimbStyle.PRIMARY
    )
    drawHeadProfile(
        center = headCenter,
        radius = h * 0.14f,
        facingRight = true,
        tiltDeg = tiltDeg
    )

    // Highlighted levator scapulae fiber line
    val levatorFiber = Path().apply {
        moveTo(headCenter.x - w * 0.04f, headCenter.y + h * 0.02f)
        quadraticTo(cx - w * 0.06f, h * 0.50f, leftShoulder.x + w * 0.05f, leftShoulder.y)
    }
    drawPath(
        levatorFiber,
        color = StretchDrawPalette.tensionCore.copy(alpha = 0.58f * pulse),
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
    )

    // Assisting right arm reaching up & placing hand lightly behind crown of head for gentle downward overpressure
    val elbow = Offset(cx + shoulderHalfW + w * 0.12f, h * 0.43f)
    val wrist = Offset(headCenter.x + w * 0.02f, headCenter.y - h * 0.11f)
    drawContinuousJointedLimb(
        start = rightShoulder,
        joint = elbow,
        end = wrist,
        startRadius = h * 0.050f,
        jointRadius = h * 0.040f,
        endRadius = h * 0.030f,
        style = LimbStyle.ASSIST,
        outlineWidthPx = 1.7.dp.toPx()
    )
    drawCompactHandSilhouette(
        wrist = wrist,
        angleDeg = 162f + 12f * t,
        handLength = h * 0.12f,
        style = LimbStyle.ASSIST,
        thumbSideSign = -1f
    )

    // Diagonal downward "armpit glance" arrow
    drawSmoothMotionArrow(
        start = Offset(headCenter.x + w * 0.10f, headCenter.y + h * 0.03f),
        end = Offset(headCenter.x + w * 0.16f, headCenter.y + h * 0.21f)
    )
}

internal fun DrawScope.drawScapularChestOpener(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height
    val cx = w * 0.50f

    val neckBase = Offset(cx, h * 0.45f)
    val shoulderHalfW = w * 0.135f
    val leftShoulder = Offset(cx - shoulderHalfW, h * 0.51f)
    val rightShoulder = Offset(cx + shoulderHalfW, h * 0.51f)

    // Ghost narrow goalpost arms
    drawContinuousJointedLimb(
        start = leftShoulder,
        joint = Offset(cx - w * 0.21f, h * 0.54f),
        end = Offset(cx - w * 0.20f, h * 0.29f),
        startRadius = h * 0.058f,
        jointRadius = h * 0.048f,
        endRadius = h * 0.034f,
        style = LimbStyle.GHOST
    )
    drawContinuousJointedLimb(
        start = rightShoulder,
        joint = Offset(cx + w * 0.21f, h * 0.54f),
        end = Offset(cx + w * 0.20f, h * 0.29f),
        startRadius = h * 0.058f,
        jointRadius = h * 0.048f,
        endRadius = h * 0.034f,
        style = LimbStyle.GHOST
    )

    // Tapered torso & serene head
    drawFrontTorso(neckBase, shoulderHalfW, w * 0.105f, h * 0.48f)
    drawHeadFront(Offset(cx, h * 0.27f), h * 0.125f)

    // Open chest / pectoralis & scapular glow
    drawMuscleGlow(Offset(cx, h * 0.56f), h * 0.20f, pulse, holdIntensity)

    // Animated continuous goalpost arms opening wide
    val elbowSpread = w * (0.21f + 0.085f * t)
    val elbowY = h * (0.54f - 0.03f * t)
    val handSpread = elbowSpread + w * 0.025f * t
    val handY = h * (0.31f - 0.02f * t)

    val leftElbow = Offset(cx - elbowSpread, elbowY)
    val rightElbow = Offset(cx + elbowSpread, elbowY)
    val leftHand = Offset(cx - handSpread, handY)
    val rightHand = Offset(cx + handSpread, handY)

    drawContinuousJointedLimb(leftShoulder, leftElbow, leftHand, h * 0.060f, h * 0.048f, h * 0.032f, style = LimbStyle.PRIMARY)
    drawContinuousJointedLimb(rightShoulder, rightElbow, rightHand, h * 0.060f, h * 0.048f, h * 0.032f, style = LimbStyle.PRIMARY)

    // Recognizable open hand silhouettes facing forward
    drawCompactHandSilhouette(leftHand, angleDeg = -92f - 10f * t, handLength = h * 0.115f, style = LimbStyle.PRIMARY, thumbSideSign = 1f)
    drawCompactHandSilhouette(rightHand, angleDeg = -88f + 10f * t, handLength = h * 0.115f, style = LimbStyle.PRIMARY, thumbSideSign = -1f)

    // Symmetrical outward expansion arrows
    drawSmoothMotionArrow(Offset(cx - w * 0.19f, h * 0.17f), Offset(cx - w * 0.34f, h * 0.14f))
    drawSmoothMotionArrow(Offset(cx + w * 0.19f, h * 0.17f), Offset(cx + w * 0.34f, h * 0.14f))
}

internal fun DrawScope.drawDoorframePecOpener(t: Float, pulse: Float, holdIntensity: Float) {
    // Matches: "Place forearm against a lab doorway or vertical pillar at 90 degrees.
    // Step forward with the same leg until a stretch is felt across the chest."
    val w = size.width
    val h = size.height
    val floorY = h * 0.90f

    drawFloorOrMat(floorY, w * 0.12f, w * 0.88f, showMat = true)

    // Lab doorway / vertical pillar on the right
    val pillarX = w * 0.69f
    drawRoundRect(
        color = StretchDrawPalette.propFill,
        topLeft = Offset(pillarX, h * 0.08f),
        size = Size(w * 0.075f, floorY - h * 0.08f),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
    drawRoundRect(
        color = StretchDrawPalette.propStroke,
        topLeft = Offset(pillarX, h * 0.08f),
        size = Size(w * 0.075f, floorY - h * 0.08f),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        style = Stroke(1.3.dp.toPx())
    )

    val hip = Offset(w * (0.40f + 0.08f * t), h * 0.54f)
    val shoulder = Offset(w * (0.42f + 0.095f * t), h * 0.32f)
    val backFoot = Offset(w * 0.30f, floorY - 3.dp.toPx())
    val frontFoot = Offset(w * 0.54f, floorY - 3.dp.toPx())
    val frontKnee = Offset(w * (0.50f + 0.075f * t), h * 0.71f)

    // Ghost starting upright torso
    drawOrganicLimb(Offset(w * 0.40f, h * 0.54f), Offset(w * 0.42f, h * 0.32f), h * 0.068f, h * 0.060f, style = LimbStyle.GHOST)

    // Back trail leg & front stepping leg
    drawOrganicLimb(hip, backFoot, h * 0.062f, h * 0.036f, style = LimbStyle.BODY)
    drawOrganicLimb(backFoot, Offset(backFoot.x + w * 0.065f, backFoot.y), h * 0.026f, h * 0.018f, style = LimbStyle.BODY)
    drawContinuousJointedLimb(hip, frontKnee, frontFoot, h * 0.064f, h * 0.050f, h * 0.036f, style = LimbStyle.BODY)
    drawOrganicLimb(frontFoot, Offset(frontFoot.x + w * 0.065f, frontFoot.y), h * 0.026f, h * 0.018f, style = LimbStyle.BODY)

    // Upright torso leaning gently forward through doorway
    drawOrganicLimb(hip, shoulder, h * 0.070f, h * 0.064f, style = LimbStyle.BODY)
    drawHeadProfile(Offset(shoulder.x + w * 0.015f, h * 0.17f), h * 0.088f, facingRight = true)

    // Pectoral / anterior shoulder stretch glow
    drawMuscleGlow(Offset(shoulder.x + w * 0.04f, shoulder.y + h * 0.03f), h * 0.15f, pulse, holdIntensity)

    // Arm at 90° anchored cleanly with forearm & open hand pressed against the vertical pillar
    val elbow = Offset(pillarX - w * 0.025f, h * 0.39f)
    val wrist = Offset(pillarX - w * 0.025f, h * 0.22f)
    drawContinuousJointedLimb(
        start = shoulder,
        joint = elbow,
        end = wrist,
        startRadius = h * 0.048f,
        jointRadius = h * 0.038f,
        endRadius = h * 0.028f,
        style = LimbStyle.PRIMARY
    )
    drawCompactHandSilhouette(
        wrist = wrist,
        angleDeg = -85f,
        handLength = h * 0.105f,
        style = LimbStyle.PRIMARY,
        thumbSideSign = -1f
    )

    // Forward chest-opening motion arrow
    drawSmoothMotionArrow(
        start = Offset(w * 0.44f, h * 0.47f),
        end = Offset(w * 0.61f, h * 0.47f)
    )
}

internal fun DrawScope.drawCrossBodyShoulder(t: Float, pulse: Float, holdIntensity: Float) {
    val w = size.width
    val h = size.height
    val cx = w * 0.50f

    val neckBase = Offset(cx, h * 0.44f)
    val shoulderHalfW = w * 0.145f
    val leftShoulder = Offset(cx - shoulderHalfW, h * 0.50f)
    val rightShoulder = Offset(cx + shoulderHalfW, h * 0.50f)

    // Torso & head
    drawFrontTorso(neckBase, shoulderHalfW, w * 0.11f, h * 0.49f)
    drawHeadFront(Offset(cx, h * 0.26f), h * 0.125f)

    // Ghost starting arm position
    drawOrganicLimb(
        start = rightShoulder,
        end = Offset(cx - w * 0.03f, h * 0.56f),
        startRadius = h * 0.058f,
        endRadius = h * 0.036f,
        style = LimbStyle.GHOST
    )

    // Glow over posterior deltoid & shoulder capsule
    drawMuscleGlow(rightShoulder, h * 0.165f, pulse, holdIntensity)

    // Right target arm sweeping horizontally across chest with recognizable hand
    val targetWrist = Offset(cx - w * (0.05f + 0.15f * t), h * 0.53f)
    drawOrganicLimb(
        start = rightShoulder,
        end = targetWrist,
        startRadius = h * 0.058f,
        endRadius = h * 0.034f,
        bulge = h * 0.008f,
        style = LimbStyle.PRIMARY
    )
    drawCompactHandSilhouette(
        wrist = targetWrist,
        angleDeg = 175f,
        handLength = h * 0.105f,
        style = LimbStyle.PRIMARY,
        thumbSideSign = 1f
    )

    // Opposing left arm hooking smoothly under target forearm with recognizable hooking hand
    val hookElbow = Offset(cx - w * (0.06f + 0.03f * t), h * 0.68f)
    val hookWrist = Offset(hookElbow.x + w * 0.01f, h * 0.54f)
    drawContinuousJointedLimb(
        start = leftShoulder,
        joint = hookElbow,
        end = hookWrist,
        startRadius = h * 0.054f,
        jointRadius = h * 0.044f,
        endRadius = h * 0.030f,
        style = LimbStyle.ASSIST,
        outlineWidthPx = 1.6.dp.toPx()
    )
    drawCompactHandSilhouette(
        wrist = hookWrist,
        angleDeg = -85f,
        handLength = h * 0.10f,
        style = LimbStyle.ASSIST,
        thumbSideSign = -1f
    )

    // Horizontal pull arrow above arm
    drawSmoothMotionArrow(
        start = Offset(cx + w * 0.11f, h * 0.40f),
        end = Offset(cx - w * 0.16f, h * 0.40f)
    )
}
