package com.example.ui.wellness.ergonomics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

enum class StretchAnimationType {
    THUMB_EXTENSION_PULL,
    PRAYER_WRIST_FLEXOR,
    WRIST_EXTENSOR_PRESS,
    MEDIAN_NERVE_GLIDE,
    CERVICAL_CHIN_TUCK,
    LATERAL_NECK_TILT,
    LEVATOR_SCAPULAE_GLANCE,
    SCAPULAR_CHEST_OPENER,
    DOORFRAME_PEC_OPENER,
    CROSS_BODY_SHOULDER,
    LUMBAR_EXTENSION_ARCH,
    SPINAL_CAT_COW_WAVE,
    CALF_STEP_STRETCH,
    STANDING_QUAD_PULL,
    PLANTAR_TOE_LIFT,
    ANKLE_MOBILITY_CIRCLES
}

private val AnimSagePrimary = Color(0xFF2E7D6E)
private val AnimSageDark = Color(0xFF1B4332)
private val AnimSageSoft = Color(0xFFEDF8F3)
private val AnimMintGlow = Color(0xFFF6FCFA)
private val AnimLavenderAmbient = Color(0xFFF2EDFF)
private val AnimPurpleAccent = Color(0xFF6D28D9)
private val AnimCompleteGreen = Color(0xFF16A34A)

private data class PhaseState(
    val factor: Float,
    val holdIntensity: Float,
    val activePhaseIndex: Int, // 0, 1, or 2
    val phaseLabels: Triple<String, String, String>,
    val completedText: String? = null
)

@Composable
fun StretchAnimationGuide(
    animationType: StretchAnimationType,
    isPlaying: Boolean,
    isCompleted: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "stretch_guide_transition")
    // Calm, gentle cadence: 4.8s active cycle (~1.4s Extend, ~2.2s Hold, ~1.2s Release)
    val cycle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isPlaying) 4800 else 6400,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "stretch_cycle"
    )
    val breathPulse by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tension_breath_pulse"
    )

    val state = computeChoreography(
        animationType = animationType,
        cycle = cycle,
        isCompleted = isCompleted
    )

    val phaseAccentColor by animateColorAsState(
        targetValue = when {
            isCompleted -> AnimCompleteGreen
            state.activePhaseIndex == 1 -> AnimPurpleAccent
            state.activePhaseIndex == 0 -> AnimSagePrimary
            else -> Color(0xFF477A70)
        },
        animationSpec = tween(220),
        label = "phase_accent"
    )

    val boxShape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(188.dp)
            .clip(boxShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(AnimSageSoft, AnimLavenderAmbient.copy(alpha = 0.55f))
                )
            )
            .border(
                width = 1.dp,
                color = AnimSagePrimary.copy(alpha = 0.16f),
                shape = boxShape
            )
            .testTag("stretch_animation_guide")
    ) {
        // Subtle radial spotlight backdrop behind the illustration + exercise renderer
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)
        ) {
            // Soft centered radial spotlight for editorial illustration depth
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AnimMintGlow.copy(alpha = 0.92f),
                        Color.White.copy(alpha = 0.42f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.48f, size.height * 0.52f),
                    radius = maxOf(size.width, size.height) * 0.58f
                ),
                center = Offset(size.width * 0.48f, size.height * 0.52f),
                radius = maxOf(size.width, size.height) * 0.58f
            )

            when (animationType) {
                StretchAnimationType.THUMB_EXTENSION_PULL ->
                    drawThumbExtensionPull(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.PRAYER_WRIST_FLEXOR ->
                    drawPrayerWristFlexor(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.WRIST_EXTENSOR_PRESS ->
                    drawWristExtensorPress(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.MEDIAN_NERVE_GLIDE ->
                    drawMedianNerveGlide(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.CERVICAL_CHIN_TUCK ->
                    drawCervicalChinTuck(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.LATERAL_NECK_TILT ->
                    drawLateralNeckTilt(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.LEVATOR_SCAPULAE_GLANCE ->
                    drawLevatorScapulaeGlance(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.SCAPULAR_CHEST_OPENER ->
                    drawScapularChestOpener(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.DOORFRAME_PEC_OPENER ->
                    drawDoorframePecOpener(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.CROSS_BODY_SHOULDER ->
                    drawCrossBodyShoulder(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.LUMBAR_EXTENSION_ARCH ->
                    drawLumbarExtensionArch(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.SPINAL_CAT_COW_WAVE ->
                    drawSpinalCatCowWave(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.CALF_STEP_STRETCH ->
                    drawCalfStepStretch(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.STANDING_QUAD_PULL ->
                    drawStandingQuadPull(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.PLANTAR_TOE_LIFT ->
                    drawPlantarToeLift(state.factor, breathPulse, state.holdIntensity)
                StretchAnimationType.ANKLE_MOBILITY_CIRCLES ->
                    drawAnkleMobilityCircles(cycle, breathPulse, state.holdIntensity)
            }
        }

        // Live 3-phase pill overlay in top-right corner with dynamic active phase highlight
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.White.copy(alpha = 0.90f),
            shadowElevation = 0.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .border(
                    width = 1.dp,
                    color = phaseAccentColor.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(999.dp)
                )
        ) {
            if (state.completedText != null) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(AnimCompleteGreen)
                    )
                    Text(
                        text = state.completedText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = AnimCompleteGreen,
                        maxLines = 1
                    )
                }
            } else {
                val labels = listOf(
                    state.phaseLabels.first,
                    state.phaseLabels.second,
                    state.phaseLabels.third
                )
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    labels.forEachIndexed { idx, word ->
                        val isActive = idx == state.activePhaseIndex
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (isActive) phaseAccentColor.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                                .padding(
                                    horizontal = if (isActive) 6.dp else 2.dp,
                                    vertical = 1.dp
                                )
                        ) {
                            if (isActive) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(phaseAccentColor)
                                )
                            }
                            Text(
                                text = word,
                                fontSize = 9.5.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (isActive) phaseAccentColor else AnimSageDark.copy(alpha = 0.45f),
                                maxLines = 1
                            )
                        }
                        if (idx < labels.lastIndex) {
                            Text(
                                text = "→",
                                fontSize = 9.sp,
                                color = AnimSageDark.copy(alpha = 0.30f)
                            )
                        }
                    }
                }
            }
        }

        // Subtle breathing cadence progress bar along bottom edge of animation card
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(3.dp)
                .background(AnimSagePrimary.copy(alpha = 0.08f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (isCompleted) 1f else cycle.coerceIn(0f, 1f))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                phaseAccentColor.copy(alpha = 0.45f),
                                phaseAccentColor
                            )
                        )
                    )
            )
        }
    }
}

private fun computeChoreography(
    animationType: StretchAnimationType,
    cycle: Float,
    isCompleted: Boolean
): PhaseState {
    if (isCompleted) {
        return PhaseState(
            factor = 0f,
            holdIntensity = 0.25f,
            activePhaseIndex = 1,
            phaseLabels = Triple("Extend", "Hold", "Release"),
            completedText = "Routine Complete"
        )
    }

    if (animationType == StretchAnimationType.SPINAL_CAT_COW_WAVE) {
        val factor = sin(cycle * 2f * PI.toFloat())
        val activeIdx = when {
            cycle < 0.36f -> 0
            cycle < 0.64f -> 1
            else -> 2
        }
        return PhaseState(
            factor = factor,
            holdIntensity = 0.45f + 0.55f * kotlin.math.abs(factor),
            activePhaseIndex = activeIdx,
            phaseLabels = Triple("Arch", "Neutral", "Round")
        )
    }

    if (animationType == StretchAnimationType.ANKLE_MOBILITY_CIRCLES) {
        val activeIdx = when {
            cycle < 0.40f -> 0
            cycle < 0.72f -> 1
            else -> 2
        }
        return PhaseState(
            factor = cycle,
            holdIntensity = 0.75f,
            activePhaseIndex = activeIdx,
            phaseLabels = Triple("Circle", "Orbit", "Flex")
        )
    }

    // Standard 3-phase calm choreography:
    // 1. Extend (~30%): smooth FastOutSlowInEasing 0 -> 1
    // 2. Hold   (~45%): steady peak stretch at 1f with calming breathing halo
    // 3. Release (~25%): smooth eased 1 -> 0 + brief calm neutral pause
    return when {
        cycle < 0.30f -> {
            val t = (cycle / 0.30f).coerceIn(0f, 1f)
            val eased = FastOutSlowInEasing.transform(t)
            PhaseState(
                factor = eased,
                holdIntensity = 0.35f + 0.45f * eased,
                activePhaseIndex = 0,
                phaseLabels = Triple("Extend", "Hold", "Release")
            )
        }
        cycle < 0.75f -> {
            PhaseState(
                factor = 1f,
                holdIntensity = 1f,
                activePhaseIndex = 1,
                phaseLabels = Triple("Extend", "Hold", "Release")
            )
        }
        cycle < 0.96f -> {
            val t = ((cycle - 0.75f) / 0.21f).coerceIn(0f, 1f)
            val eased = 1f - FastOutSlowInEasing.transform(t)
            PhaseState(
                factor = eased,
                holdIntensity = 0.25f + 0.65f * eased,
                activePhaseIndex = 2,
                phaseLabels = Triple("Extend", "Hold", "Release")
            )
        }
        else -> {
            // Brief serene pause at neutral before next repetition
            PhaseState(
                factor = 0f,
                holdIntensity = 0.22f,
                activePhaseIndex = 2,
                phaseLabels = Triple("Extend", "Hold", "Release")
            )
        }
    }
}
