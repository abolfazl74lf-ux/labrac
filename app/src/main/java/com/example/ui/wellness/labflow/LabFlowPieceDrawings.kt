package com.example.ui.wellness.labflow

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object LabFlowPalette {
    val BoardFrameBg = Color(0xFF0A121E)
    val BoardFrameBorder = Color(0xFF1F324D)
    val SlotEmptyBg = Color(0xFF111B2B)
    val SlotFixedBg = Color(0xFF152236)
    val SlotBorder = Color(0xFF22334D)
    val SlotPlusMarker = Color(0xFF2D4363)

    val GlassOutline = Color(0xFFB8ECFF)
    val GlassHighlight = Color(0x66FFFFFF)
    val GlassTubeInner = Color(0x2238BDF8)

    val PortOpenRim = Color(0xFF64748B)
    val PortConnectedTeal = Color(0xFF10B981)
    val PortConnectedGlow = Color(0x5514B8A6)

    val FluidEmpty = Color.Transparent
    val FluidRawAmber = Color(0xFFF59E0B)
    val FluidRawHighlight = Color(0xFFFCD34D)
    val FluidHeatedOrange = Color(0xFFEF4444)
    val FluidHeatedCore = Color(0xFFF97316)
    val FluidProductEmerald = Color(0xFF10B981)
    val FluidProductGlow = Color(0xFF6EE7B7)

    val OrganicGreen = Color(0xFF22C55E)
    val OrganicGlow = Color(0xFF86EFAC)
    val AqueousCyan = Color(0xFF06B6D4)
    val AqueousGlow = Color(0xFF67E8F9)
    val VolatileSky = Color(0xFF38BDF8)
    val VolatileGlow = Color(0xFFBAE6FD)
    val HeavyGold = Color(0xFFEAB308)
    val HeavyGlow = Color(0xFFFEF08A)
    val SynthesisViolet = Color(0xFFA855F7)
    val SynthesisGlow = Color(0xFFE9D5FF)

    val ReagentABlue = Color(0xFF60A5FA)
    val ReagentAGlow = Color(0xFFBFDBFE)
    val ReagentBRose = Color(0xFFF43F5E)
    val ReagentBGlow = Color(0xFFFDA4AF)

    val HeaterMantle = Color(0xFFF97316)
    val CondenserJacket = Color(0xFF38BDF8)
    val VaporMembraneCyan = Color(0xFF22D3EE)
    val LiquidTrapBlue = Color(0xFF2563EB)
    val LeakRed = Color(0xFFEF4444)
    val HintGold = Color(0xFFFBBF24)
    val ObstacleSlate = Color(0xFF1E293B)
    val ObstacleStripe = Color(0xFF334155)
    val ObstacleHazard = Color(0xFFF59E0B)
}

fun fluidPrimaryColor(state: FluidState): Color = when (state) {
    FluidState.EMPTY -> LabFlowPalette.FluidEmpty
    FluidState.RAW_REACTANT -> LabFlowPalette.FluidRawAmber
    FluidState.RAW_SOLVENT -> LabFlowPalette.FluidRawAmber
    FluidState.HEATED_INTERMEDIATE -> LabFlowPalette.FluidHeatedOrange
    FluidState.PRODUCT -> LabFlowPalette.FluidProductEmerald
    FluidState.REAGENT_A -> LabFlowPalette.ReagentABlue
    FluidState.REAGENT_B -> LabFlowPalette.ReagentBRose
    FluidState.IMMISCIBLE_MIX -> LabFlowPalette.OrganicGreen
    FluidState.ORGANIC_LAYER -> LabFlowPalette.OrganicGreen
    FluidState.AQUEOUS_LAYER -> LabFlowPalette.AqueousCyan
    FluidState.BINARY_DISTILL_MIX -> LabFlowPalette.VolatileSky
    FluidState.VOLATILE_FRACTION -> LabFlowPalette.VolatileSky
    FluidState.HEAVY_FRACTION -> LabFlowPalette.HeavyGold
    FluidState.SYNTHESIS_PRODUCT -> LabFlowPalette.SynthesisViolet
}

fun fluidSecondaryMixColor(state: FluidState): Color = when (state) {
    FluidState.IMMISCIBLE_MIX -> LabFlowPalette.AqueousCyan
    FluidState.BINARY_DISTILL_MIX -> LabFlowPalette.HeavyGold
    else -> fluidPrimaryColor(state)
}

fun fluidHighlightColor(state: FluidState): Color = when (state) {
    FluidState.EMPTY -> LabFlowPalette.FluidEmpty
    FluidState.RAW_REACTANT -> LabFlowPalette.FluidRawHighlight
    FluidState.RAW_SOLVENT -> LabFlowPalette.FluidRawHighlight
    FluidState.HEATED_INTERMEDIATE -> LabFlowPalette.FluidHeatedCore
    FluidState.PRODUCT -> LabFlowPalette.FluidProductGlow
    FluidState.REAGENT_A -> LabFlowPalette.ReagentAGlow
    FluidState.REAGENT_B -> LabFlowPalette.ReagentBGlow
    FluidState.IMMISCIBLE_MIX -> LabFlowPalette.AqueousGlow
    FluidState.ORGANIC_LAYER -> LabFlowPalette.OrganicGlow
    FluidState.AQUEOUS_LAYER -> LabFlowPalette.AqueousGlow
    FluidState.BINARY_DISTILL_MIX -> LabFlowPalette.HeavyGlow
    FluidState.VOLATILE_FRACTION -> LabFlowPalette.VolatileGlow
    FluidState.HEAVY_FRACTION -> LabFlowPalette.HeavyGlow
    FluidState.SYNTHESIS_PRODUCT -> LabFlowPalette.SynthesisGlow
}

internal fun DrawScope.drawLabFlowPiece(
    tile: Tile,
    animatedDegrees: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    fillFraction: Float,
    bridgeHStream: FlowStream,
    bridgeVStream: FlowStream,
    targetSatisfied: Boolean,
    hasUncondensedVaporError: Boolean,
    hasBarrierError: Boolean,
    ambientPhase: Float,
    vaporParticlePhase: Float,
    pulsePhase: Float
) {
    val w = size.width
    val h = size.height
    val center = Offset(w / 2f, h / 2f)
    val tubeWidth = w * 0.30f
    val fluidWidth = w * 0.17f

    when (tile.type) {
        PieceType.EMPTY -> Unit
        PieceType.BLOCKED -> drawBlockedTile(w, h)
        PieceType.CROSS_BRIDGE -> drawCrossBridgePiece(
            w = w,
            h = h,
            tubeWidth = tubeWidth,
            fluidWidth = fluidWidth,
            hStream = bridgeHStream,
            vStream = bridgeVStream,
            fillFraction = fillFraction,
            vaporParticlePhase = vaporParticlePhase
        )
        PieceType.VAPOR_GATE -> {
            withTransform({ rotate(degrees = animatedDegrees, pivot = center) }) {
                drawVaporGatePipe(w, h, tubeWidth, fluidWidth, fluidState, flowPhase, fillFraction, vaporParticlePhase)
            }
            drawVaporGateOverlay(w, h, ambientPhase, hasBarrierError, pulsePhase)
        }
        PieceType.LIQUID_SEAL -> {
            withTransform({ rotate(degrees = animatedDegrees, pivot = center) }) {
                drawLiquidSealPipe(w, h, tubeWidth, fluidWidth, fluidState, flowPhase, fillFraction, vaporParticlePhase)
            }
            drawLiquidSealOverlay(w, h, hasBarrierError, pulsePhase)
        }
        else -> {
            withTransform({
                rotate(degrees = animatedDegrees, pivot = center)
            }) {
                when (tile.type) {
                    PieceType.STRAIGHT -> drawStraightTube(
                        w, h, tubeWidth, fluidWidth, fluidState, flowPhase, fillFraction, vaporParticlePhase
                    )
                    PieceType.CORNER -> drawCornerTube(
                        w, h, tubeWidth, fluidWidth, fluidState, flowPhase, fillFraction, vaporParticlePhase
                    )
                    PieceType.T_SPLIT -> drawTSplitTube(
                        w, h, tubeWidth, fluidWidth, fluidState, flowPhase, fillFraction, vaporParticlePhase
                    )
                    PieceType.SOURCE -> drawSourceFlask(
                        w, h, tubeWidth, fluidWidth, tile.emittedFluid, tile.emittedPhase, ambientPhase
                    )
                    PieceType.TARGET -> drawTargetFlask(
                        w = w,
                        h = h,
                        tubeWidth = tubeWidth,
                        requiredFluid = tile.requiredFluid,
                        requiredPhase = tile.requiredPhase,
                        reachedFluid = fluidState,
                        reachedPhase = flowPhase,
                        fillFraction = fillFraction,
                        isSatisfied = targetSatisfied,
                        hasUncondensedVaporError = hasUncondensedVaporError,
                        ambientPhase = ambientPhase,
                        pulsePhase = pulsePhase
                    )
                    PieceType.HEATER -> drawHeaterPiece(
                        w, h, tubeWidth, fluidWidth, fluidState, flowPhase, fillFraction, ambientPhase, vaporParticlePhase
                    )
                    PieceType.CONDENSER -> drawCondenserPiece(
                        w, h, tubeWidth, fluidWidth, fluidState, flowPhase, fillFraction, ambientPhase, vaporParticlePhase
                    )
                    PieceType.DECANTER -> drawDecanterPiece(
                        w, h, tubeWidth, fluidWidth, fluidState, flowPhase, fillFraction, vaporParticlePhase
                    )
                    PieceType.FRACTIONATING_COLUMN -> drawFractionatingColumnPiece(
                        w, h, tubeWidth, fluidWidth, fluidState, flowPhase, fillFraction, vaporParticlePhase
                    )
                    PieceType.REACTOR -> drawReactorPiece(
                        w, h, tubeWidth, fluidWidth, fluidState, flowPhase, fillFraction, ambientPhase, vaporParticlePhase
                    )
                    else -> Unit
                }
            }
        }
    }
}

private fun DrawScope.drawBlockedTile(w: Float, h: Float) {
    val pad = w * 0.10f
    val rectSize = Size(w - pad * 2f, h - pad * 2f)
    drawRoundRect(
        color = LabFlowPalette.ObstacleSlate,
        topLeft = Offset(pad, pad),
        size = rectSize,
        cornerRadius = CornerRadius(w * 0.12f)
    )
    val clip = Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                left = pad,
                top = pad,
                right = w - pad,
                bottom = h - pad,
                cornerRadius = CornerRadius(w * 0.12f)
            )
        )
    }
    clipPath(clip) {
        val step = w * 0.18f
        var x = -h
        while (x < w + h) {
            drawLine(
                color = LabFlowPalette.ObstacleStripe,
                start = Offset(x, h),
                end = Offset(x + h, 0f),
                strokeWidth = w * 0.055f
            )
            x += step
        }
    }
    drawRoundRect(
        color = LabFlowPalette.ObstacleHazard.copy(alpha = 0.45f),
        topLeft = Offset(pad, pad),
        size = rectSize,
        cornerRadius = CornerRadius(w * 0.12f),
        style = Stroke(width = w * 0.03f)
    )
    drawCircle(
        color = LabFlowPalette.ObstacleHazard.copy(alpha = 0.75f),
        radius = w * 0.06f,
        center = Offset(w / 2f, h / 2f)
    )
}

private fun DrawScope.drawStraightTube(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    fillFraction: Float,
    vaporParticlePhase: Float
) {
    val cy = h / 2f
    val path = Path().apply {
        moveTo(0f, cy)
        lineTo(w, cy)
    }
    drawGlassTubePath(path, tubeWidth)
    if (fluidState != FluidState.EMPTY && fillFraction > 0.02f) {
        val fluidPath = Path().apply {
            moveTo(0f, cy)
            lineTo(w * fillFraction.coerceIn(0f, 1f), cy)
        }
        drawStreamPath(fluidPath, fluidWidth, fluidState, flowPhase, vaporParticlePhase, w)
    }
    drawGlassSpecHighlight(Offset(w * 0.2f, cy - tubeWidth * 0.24f), Offset(w * 0.8f, cy - tubeWidth * 0.24f), w * 0.025f)
}

private fun DrawScope.drawCornerTube(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    fillFraction: Float,
    vaporParticlePhase: Float
) {
    val cx = w / 2f
    val cy = h / 2f
    val path = Path().apply {
        moveTo(cx, 0f)
        quadraticTo(cx, cy, w, cy)
    }
    drawGlassTubePath(path, tubeWidth)
    if (fluidState != FluidState.EMPTY && fillFraction > 0.02f) {
        val f = fillFraction.coerceIn(0f, 1f)
        val fluidPath = Path().apply {
            moveTo(cx, 0f)
            if (f < 0.5f) {
                lineTo(cx, cy * (f * 2f))
            } else {
                val t = (f - 0.5f) * 2f
                quadraticTo(cx, cy, cx + (w - cx) * t, cy)
            }
        }
        drawStreamPath(fluidPath, fluidWidth, fluidState, flowPhase, vaporParticlePhase, w)
    }
}

private fun DrawScope.drawTSplitTube(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    fillFraction: Float,
    vaporParticlePhase: Float
) {
    val cx = w / 2f
    val cy = h / 2f
    val horizontalPath = Path().apply {
        moveTo(0f, cy)
        lineTo(w, cy)
    }
    val stemPath = Path().apply {
        moveTo(cx, cy)
        lineTo(cx, h)
    }
    drawPath(horizontalPath, color = LabFlowPalette.GlassOutline, style = Stroke(width = tubeWidth, cap = StrokeCap.Butt, join = StrokeJoin.Round))
    drawPath(stemPath, color = LabFlowPalette.GlassOutline, style = Stroke(width = tubeWidth, cap = StrokeCap.Butt, join = StrokeJoin.Round))
    val innerWidth = tubeWidth * 0.72f
    drawPath(horizontalPath, color = LabFlowPalette.SlotEmptyBg, style = Stroke(width = innerWidth, cap = StrokeCap.Butt))
    drawPath(stemPath, color = LabFlowPalette.SlotEmptyBg, style = Stroke(width = innerWidth, cap = StrokeCap.Butt))
    drawPath(horizontalPath, color = LabFlowPalette.GlassTubeInner, style = Stroke(width = innerWidth, cap = StrokeCap.Butt))
    drawPath(stemPath, color = LabFlowPalette.GlassTubeInner, style = Stroke(width = innerWidth, cap = StrokeCap.Butt))

    if (fluidState != FluidState.EMPTY && fillFraction > 0.02f) {
        val f = fillFraction.coerceIn(0f, 1f)
        val reach = (w * 0.5f) * f
        val fHoriz = Path().apply {
            moveTo(cx - reach, cy)
            lineTo(cx + reach, cy)
        }
        val fStem = Path().apply {
            moveTo(cx, cy)
            lineTo(cx, cy + (h - cy) * f)
        }
        drawStreamPath(fHoriz, fluidWidth, fluidState, flowPhase, vaporParticlePhase, w)
        drawStreamPath(fStem, fluidWidth, fluidState, flowPhase, vaporParticlePhase, w)
    }
    drawGlassSpecHighlight(Offset(w * 0.16f, cy - tubeWidth * 0.24f), Offset(w * 0.84f, cy - tubeWidth * 0.24f), w * 0.022f)
}

private fun DrawScope.drawCrossBridgePiece(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    hStream: FlowStream,
    vStream: FlowStream,
    fillFraction: Float,
    vaporParticlePhase: Float
) {
    val cx = w / 2f
    val cy = h / 2f

    // 1. Under-pipe (LEFT <-> RIGHT)
    val hPath = Path().apply {
        moveTo(0f, cy)
        lineTo(w, cy)
    }
    drawGlassTubePath(hPath, tubeWidth * 0.90f)
    if (!hStream.isEmpty && fillFraction > 0.02f) {
        val f = fillFraction.coerceIn(0f, 1f)
        val activeH = Path().apply {
            moveTo(0f, cy)
            lineTo(w * f, cy)
        }
        drawStreamPath(activeH, fluidWidth * 0.90f, hStream.fluid, hStream.phase, vaporParticlePhase, w)
    }

    // 2. Dark drop-shadow gap separating the overpass from the under-pipe
    val gapPath = Path().apply {
        moveTo(cx, 0f)
        lineTo(cx, h)
    }
    drawPath(
        path = gapPath,
        color = Color(0xD8050911),
        style = Stroke(width = tubeWidth * 1.28f, cap = StrokeCap.Butt)
    )

    // 3. Arched over-pipe (TOP <-> BOTTOM)
    val archOffset = w * 0.075f
    val vPath = Path().apply {
        moveTo(cx, 0f)
        cubicTo(
            cx - archOffset, h * 0.30f,
            cx - archOffset, h * 0.70f,
            cx, h
        )
    }
    drawGlassTubePath(vPath, tubeWidth)
    if (!vStream.isEmpty && fillFraction > 0.02f) {
        val f = fillFraction.coerceIn(0f, 1f)
        val activeV = Path().apply {
            moveTo(cx, 0f)
            if (f >= 0.98f) {
                cubicTo(
                    cx - archOffset, h * 0.30f,
                    cx - archOffset, h * 0.70f,
                    cx, h
                )
            } else {
                lineTo(cx - archOffset * 0.65f * sin(f * PI).toFloat(), h * f)
            }
        }
        drawStreamPath(activeV, fluidWidth, vStream.fluid, vStream.phase, vaporParticlePhase, w)
    }
    drawCircle(
        color = LabFlowPalette.GlassHighlight,
        radius = w * 0.032f,
        center = Offset(cx - archOffset * 0.55f, cy)
    )
}

private fun DrawScope.drawSourceFlask(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    emittedFluid: FluidState,
    emittedPhase: FlowPhase,
    ambientPhase: Float
) {
    val cx = w / 2f
    val bulbCenter = Offset(cx, h * 0.58f)
    val bulbRadius = w * 0.27f

    val neckPath = Path().apply {
        moveTo(cx, bulbCenter.y - bulbRadius * 0.65f)
        lineTo(cx, 0f)
    }
    drawGlassTubePath(neckPath, tubeWidth * 0.88f)
    drawStreamPath(neckPath, fluidWidth * 0.85f, emittedFluid, emittedPhase, ambientPhase, w)

    drawCircle(
        color = LabFlowPalette.SlotFixedBg,
        radius = bulbRadius,
        center = bulbCenter
    )
    val bulbClip = Path().apply {
        addOval(
            Rect(
                left = bulbCenter.x - bulbRadius * 0.84f,
                top = bulbCenter.y - bulbRadius * 0.84f,
                right = bulbCenter.x + bulbRadius * 0.84f,
                bottom = bulbCenter.y + bulbRadius * 0.84f
            )
        )
    }
    clipPath(bulbClip) {
        if (emittedFluid.isMixture) {
            // Dual-tone visible layered mixture inside feed flask
            val topColor = fluidPrimaryColor(emittedFluid)
            val bottomColor = fluidSecondaryMixColor(emittedFluid)
            drawRect(
                color = topColor,
                topLeft = Offset(bulbCenter.x - bulbRadius, bulbCenter.y - bulbRadius * 0.28f),
                size = Size(bulbRadius * 2f, bulbRadius * 0.64f)
            )
            drawRect(
                color = bottomColor,
                topLeft = Offset(bulbCenter.x - bulbRadius, bulbCenter.y + bulbRadius * 0.34f),
                size = Size(bulbRadius * 2f, bulbRadius * 0.80f)
            )
            drawLine(
                color = Color.White.copy(alpha = 0.72f),
                start = Offset(bulbCenter.x - bulbRadius, bulbCenter.y + bulbRadius * 0.34f),
                end = Offset(bulbCenter.x + bulbRadius, bulbCenter.y + bulbRadius * 0.34f),
                strokeWidth = w * 0.022f
            )
        } else {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(fluidHighlightColor(emittedFluid), fluidPrimaryColor(emittedFluid)),
                    startY = bulbCenter.y - bulbRadius * 0.35f,
                    endY = bulbCenter.y + bulbRadius
                ),
                topLeft = Offset(bulbCenter.x - bulbRadius, bulbCenter.y - bulbRadius * 0.25f),
                size = Size(bulbRadius * 2f, bulbRadius * 1.4f)
            )
        }
        val b1Y = bulbCenter.y + bulbRadius * (0.45f - 0.6f * ((ambientPhase + 0.1f) % 1f))
        val b2Y = bulbCenter.y + bulbRadius * (0.45f - 0.6f * ((ambientPhase + 0.55f) % 1f))
        drawCircle(Color.White.copy(alpha = 0.65f), radius = w * 0.03f, center = Offset(cx - bulbRadius * 0.28f, b1Y))
        drawCircle(Color.White.copy(alpha = 0.55f), radius = w * 0.022f, center = Offset(cx + bulbRadius * 0.26f, b2Y))
    }

    drawCircle(
        color = LabFlowPalette.GlassOutline,
        radius = bulbRadius,
        center = bulbCenter,
        style = Stroke(width = w * 0.042f)
    )

    // Glowing output directional chevron pointing toward TOP port
    val pulse = 0.72f + 0.28f * sin(ambientPhase * 2f * PI).toFloat()
    val arrowTipY = h * 0.10f
    val arrowPath = Path().apply {
        moveTo(cx - w * 0.075f, arrowTipY + h * 0.09f)
        lineTo(cx, arrowTipY)
        lineTo(cx + w * 0.075f, arrowTipY + h * 0.09f)
    }
    drawPath(
        path = arrowPath,
        color = Color.White.copy(alpha = pulse),
        style = Stroke(width = w * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawTargetFlask(
    w: Float,
    h: Float,
    tubeWidth: Float,
    requiredFluid: FluidState,
    requiredPhase: FlowPhase,
    reachedFluid: FluidState,
    reachedPhase: FlowPhase,
    fillFraction: Float,
    isSatisfied: Boolean,
    hasUncondensedVaporError: Boolean,
    ambientPhase: Float,
    pulsePhase: Float
) {
    val cx = w / 2f
    val targetColor = fluidPrimaryColor(requiredFluid)

    val neckPath = Path().apply {
        moveTo(cx, 0f)
        lineTo(cx, h * 0.34f)
    }
    drawGlassTubePath(neckPath, tubeWidth * 0.85f)
    if (reachedFluid != FluidState.EMPTY && fillFraction > 0.02f) {
        val neckFill = Path().apply {
            moveTo(cx, 0f)
            lineTo(cx, h * 0.34f * (fillFraction * 2f).coerceIn(0f, 1f))
        }
        drawStreamPath(neckFill, w * 0.14f, reachedFluid, reachedPhase, ambientPhase, w)
    }

    val bodyPath = Path().apply {
        moveTo(cx - tubeWidth * 0.36f, h * 0.31f)
        lineTo(cx + tubeWidth * 0.36f, h * 0.31f)
        lineTo(cx + w * 0.34f, h * 0.81f)
        quadraticTo(cx + w * 0.34f, h * 0.89f, cx + w * 0.24f, h * 0.89f)
        lineTo(cx - w * 0.24f, h * 0.89f)
        quadraticTo(cx - w * 0.34f, h * 0.89f, cx - w * 0.34f, h * 0.81f)
        close()
    }
    drawPath(bodyPath, color = LabFlowPalette.SlotFixedBg)

    if (reachedFluid != FluidState.EMPTY && fillFraction > 0.05f) {
        val level = ((fillFraction - 0.2f) / 0.8f).coerceIn(0.15f, 0.92f)
        val fillTopY = h * (0.89f - 0.54f * level)
        clipPath(bodyPath) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(fluidHighlightColor(reachedFluid), fluidPrimaryColor(reachedFluid)),
                    startY = fillTopY,
                    endY = h * 0.90f
                ),
                topLeft = Offset(0f, fillTopY),
                size = Size(w, h - fillTopY)
            )
            if (isSatisfied) {
                val b1Y = h * (0.84f - 0.38f * ((ambientPhase + 0.2f) % 1f))
                val b2Y = h * (0.84f - 0.38f * ((ambientPhase + 0.7f) % 1f))
                drawCircle(Color.White.copy(alpha = 0.8f), radius = w * 0.03f, center = Offset(cx - w * 0.11f, b1Y))
                drawCircle(Color.White.copy(alpha = 0.7f), radius = w * 0.025f, center = Offset(cx + w * 0.10f, b2Y))
            }
        }
    }

    // Subtle glowing ring outline matching expected chemical color when empty, or emerald/red on result
    val outlineColor = when {
        hasUncondensedVaporError -> LabFlowPalette.LeakRed.copy(alpha = 0.75f + 0.25f * pulsePhase)
        isSatisfied && fillFraction > 0.5f -> LabFlowPalette.FluidProductEmerald
        else -> LabFlowPalette.GlassOutline
    }
    drawPath(
        path = bodyPath,
        color = outlineColor,
        style = Stroke(width = w * 0.042f, join = StrokeJoin.Round)
    )

    // Expected fraction/product colored ring + LIQUID droplet micro-tag inside Target flask
    val badgeCenter = Offset(cx, h * 0.65f)
    drawCircle(
        color = LabFlowPalette.BoardFrameBg.copy(alpha = 0.92f),
        radius = w * 0.145f,
        center = badgeCenter
    )
    drawCircle(
        color = targetColor,
        radius = w * 0.115f,
        center = badgeCenter,
        style = Stroke(width = w * 0.042f)
    )

    if (requiredPhase == FlowPhase.LIQUID) {
        // Droplet micro-tag inside the colored ring
        val dr = w * 0.052f
        val dropPath = Path().apply {
            moveTo(badgeCenter.x, badgeCenter.y - dr * 1.15f)
            cubicTo(
                badgeCenter.x + dr * 0.85f, badgeCenter.y - dr * 0.1f,
                badgeCenter.x + dr * 0.85f, badgeCenter.y + dr * 0.85f,
                badgeCenter.x, badgeCenter.y + dr * 0.85f
            )
            cubicTo(
                badgeCenter.x - dr * 0.85f, badgeCenter.y + dr * 0.85f,
                badgeCenter.x - dr * 0.85f, badgeCenter.y - dr * 0.1f,
                badgeCenter.x, badgeCenter.y - dr * 1.15f
            )
            close()
        }
        drawPath(dropPath, color = if (isSatisfied) Color.White else targetColor)
    } else {
        drawCircle(
            color = targetColor.copy(alpha = 0.7f),
            radius = w * 0.045f,
            center = badgeCenter
        )
    }

    // Animated steam puffs if uncondensed vapor hit a LIQUID receiver
    if (hasUncondensedVaporError) {
        for (i in 0..2) {
            val t = (ambientPhase + i * 0.33f) % 1f
            val puffY = h * (0.28f - 0.22f * t)
            val puffX = cx + sin(t * 2f * PI + i).toFloat() * w * 0.08f
            val puffRadius = w * (0.045f + 0.045f * t)
            drawCircle(
                color = Color.White.copy(alpha = (1f - t) * 0.75f),
                radius = puffRadius,
                center = Offset(puffX, puffY)
            )
        }
    }
}

private fun DrawScope.drawHeaterPiece(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    fillFraction: Float,
    ambientPhase: Float,
    vaporParticlePhase: Float
) {
    val cx = w / 2f
    val cy = h / 2f
    val glowPulse = 0.45f + 0.25f * sin(ambientPhase * 2f * PI).toFloat()

    // Glass vessel jacket with warm amber/orange heating glow
    drawRoundRect(
        color = LabFlowPalette.HeaterMantle.copy(alpha = glowPulse * 0.38f),
        topLeft = Offset(w * 0.18f, h * 0.20f),
        size = Size(w * 0.64f, h * 0.60f),
        cornerRadius = CornerRadius(w * 0.14f)
    )
    drawRoundRect(
        color = LabFlowPalette.HeaterMantle.copy(alpha = 0.75f),
        topLeft = Offset(w * 0.18f, h * 0.20f),
        size = Size(w * 0.64f, h * 0.60f),
        cornerRadius = CornerRadius(w * 0.14f),
        style = Stroke(width = w * 0.032f)
    )

    // Coiled glass pathway
    val coilPath = Path().apply {
        moveTo(0f, cy)
        lineTo(w * 0.22f, cy)
        cubicTo(w * 0.29f, cy - h * 0.20f, w * 0.37f, cy + h * 0.20f, cx, cy)
        cubicTo(w * 0.63f, cy - h * 0.20f, w * 0.71f, cy + h * 0.20f, w * 0.78f, cy)
        lineTo(w, cy)
    }
    drawGlassTubePath(coilPath, tubeWidth * 0.80f)
    if (fluidState != FluidState.EMPTY && fillFraction > 0.02f) {
        drawStreamPath(coilPath, fluidWidth * 0.82f, fluidState, flowPhase, vaporParticlePhase, w)
    }

    // Heating coil mantle bar + flame icon beneath
    drawRoundRect(
        color = LabFlowPalette.HeaterMantle,
        topLeft = Offset(w * 0.25f, h * 0.68f),
        size = Size(w * 0.50f, h * 0.10f),
        cornerRadius = CornerRadius(w * 0.05f)
    )
    // Flame / heat wave crest inside top of jacket
    val flamePath = Path().apply {
        moveTo(cx, h * 0.23f)
        cubicTo(cx + w * 0.07f, h * 0.29f, cx + w * 0.06f, h * 0.35f, cx, h * 0.36f)
        cubicTo(cx - w * 0.06f, h * 0.35f, cx - w * 0.07f, h * 0.29f, cx, h * 0.23f)
        close()
    }
    drawPath(flamePath, color = LabFlowPalette.FluidRawHighlight.copy(alpha = 0.90f))
}

private fun DrawScope.drawCondenserPiece(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    fillFraction: Float,
    ambientPhase: Float,
    vaporParticlePhase: Float
) {
    val cx = w / 2f
    val cy = h / 2f
    val jacketLeft = w * 0.19f
    val jacketWidth = w * 0.62f
    val jacketTop = h * 0.21f
    val jacketHeight = h * 0.58f

    drawRoundRect(
        color = LabFlowPalette.CondenserJacket.copy(alpha = 0.18f),
        topLeft = Offset(jacketLeft, jacketTop),
        size = Size(jacketWidth, jacketHeight),
        cornerRadius = CornerRadius(w * 0.11f)
    )

    // Diagonal water-cooling coil lines across Liebig jacket
    for (i in 0..3) {
        val xStart = jacketLeft + w * 0.08f + i * w * 0.12f
        drawLine(
            color = LabFlowPalette.CondenserJacket.copy(alpha = 0.35f),
            start = Offset(xStart, jacketTop + h * 0.04f),
            end = Offset(xStart + w * 0.08f, jacketTop + jacketHeight - h * 0.04f),
            strokeWidth = w * 0.025f,
            cap = StrokeCap.Round
        )
    }

    val innerTube = Path().apply {
        moveTo(0f, cy)
        lineTo(w, cy)
    }
    drawGlassTubePath(innerTube, tubeWidth * 0.78f)
    if (fluidState != FluidState.EMPTY && fillFraction > 0.02f) {
        val f = fillFraction.coerceIn(0f, 1f)
        val active = Path().apply {
            moveTo(0f, cy)
            lineTo(w * f, cy)
        }
        drawStreamPath(active, fluidWidth * 0.82f, fluidState, flowPhase, vaporParticlePhase, w)
    }

    // Cooling spiral wave
    val spiralPath = Path().apply {
        moveTo(w * 0.23f, cy)
        cubicTo(w * 0.29f, jacketTop + h * 0.06f, w * 0.35f, jacketTop + jacketHeight - h * 0.06f, w * 0.41f, cy)
        cubicTo(w * 0.47f, jacketTop + h * 0.06f, w * 0.53f, jacketTop + jacketHeight - h * 0.06f, w * 0.59f, cy)
        cubicTo(w * 0.65f, jacketTop + h * 0.06f, w * 0.71f, jacketTop + jacketHeight - h * 0.06f, w * 0.77f, cy)
    }
    val waveAlpha = 0.58f + 0.25f * sin(ambientPhase * 2f * PI).toFloat()
    drawPath(
        path = spiralPath,
        color = LabFlowPalette.CondenserJacket.copy(alpha = waveAlpha),
        style = Stroke(width = w * 0.032f, cap = StrokeCap.Round)
    )

    // Jacket border + coolant ports
    drawRoundRect(
        color = LabFlowPalette.CondenserJacket.copy(alpha = 0.88f),
        topLeft = Offset(jacketLeft, jacketTop),
        size = Size(jacketWidth, jacketHeight),
        cornerRadius = CornerRadius(w * 0.11f),
        style = Stroke(width = w * 0.034f)
    )
    drawLine(
        color = LabFlowPalette.CondenserJacket,
        start = Offset(w * 0.32f, jacketTop),
        end = Offset(w * 0.32f, jacketTop - h * 0.09f),
        strokeWidth = w * 0.045f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = LabFlowPalette.CondenserJacket,
        start = Offset(w * 0.68f, jacketTop + jacketHeight),
        end = Offset(w * 0.68f, jacketTop + jacketHeight + h * 0.09f),
        strokeWidth = w * 0.045f,
        cap = StrokeCap.Round
    )

    // Crisp snowflake / cool indicator in upper-right of cooling jacket
    val snowCenter = Offset(cx + w * 0.17f, jacketTop + h * 0.11f)
    val sr = w * 0.055f
    for (angleDeg in listOf(0f, 60f, 120f)) {
        val rad = angleDeg * (PI / 180.0)
        val dx = (cos(rad) * sr).toFloat()
        val dy = (sin(rad) * sr).toFloat()
        drawLine(
            color = Color.White.copy(alpha = 0.92f),
            start = Offset(snowCenter.x - dx, snowCenter.y - dy),
            end = Offset(snowCenter.x + dx, snowCenter.y + dy),
            strokeWidth = w * 0.02f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Classic teardrop separatory funnel (TOP inlet, RIGHT green Organic port, BOTTOM cyan Aqueous port).
 */
private fun DrawScope.drawDecanterPiece(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    fillFraction: Float,
    vaporParticlePhase: Float
) {
    val cx = w / 2f
    val cy = h / 2f

    // Inlet tube (TOP), Organic side-arm (RIGHT), Aqueous stem (BOTTOM)
    val topArm = Path().apply { moveTo(cx, 0f); lineTo(cx, h * 0.28f) }
    val rightArm = Path().apply { moveTo(cx + w * 0.15f, cy); lineTo(w, cy) }
    val bottomArm = Path().apply { moveTo(cx, h * 0.72f); lineTo(cx, h) }
    drawGlassTubePath(topArm, tubeWidth * 0.80f)
    drawGlassTubePath(rightArm, tubeWidth * 0.76f)
    drawGlassTubePath(bottomArm, tubeWidth * 0.76f)

    if (fluidState != FluidState.EMPTY && fillFraction > 0.02f) {
        drawStreamPath(topArm, fluidWidth * 0.76f, fluidState, flowPhase, vaporParticlePhase, w)
        drawStreamPath(rightArm, fluidWidth * 0.74f, FluidState.ORGANIC_LAYER, FlowPhase.LIQUID, vaporParticlePhase, w)
        drawStreamPath(bottomArm, fluidWidth * 0.74f, FluidState.AQUEOUS_LAYER, FlowPhase.LIQUID, vaporParticlePhase, w)
    }

    // Classic teardrop separatory funnel bulb
    val funnelPath = Path().apply {
        moveTo(cx - w * 0.14f, h * 0.22f)
        lineTo(cx + w * 0.14f, h * 0.22f)
        cubicTo(
            cx + w * 0.30f, h * 0.42f,
            cx + w * 0.24f, h * 0.68f,
            cx, h * 0.78f
        )
        cubicTo(
            cx - w * 0.24f, h * 0.68f,
            cx - w * 0.30f, h * 0.42f,
            cx - w * 0.14f, h * 0.22f
        )
        close()
    }
    drawPath(funnelPath, color = LabFlowPalette.SlotFixedBg)

    // 2-layer immiscible meniscus inside teardrop funnel (upper Organic green / lower Aqueous cyan)
    val meniscusY = h * 0.52f
    clipPath(funnelPath) {
        drawRect(
            color = LabFlowPalette.OrganicGreen.copy(alpha = if (fluidState != FluidState.EMPTY) 0.86f else 0.34f),
            topLeft = Offset(0f, h * 0.28f),
            size = Size(w, meniscusY - h * 0.28f)
        )
        drawRect(
            color = LabFlowPalette.AqueousCyan.copy(alpha = if (fluidState != FluidState.EMPTY) 0.88f else 0.36f),
            topLeft = Offset(0f, meniscusY),
            size = Size(w, h * 0.82f - meniscusY)
        )
        drawLine(
            color = Color.White.copy(alpha = 0.88f),
            start = Offset(w * 0.22f, meniscusY),
            end = Offset(w * 0.78f, meniscusY),
            strokeWidth = w * 0.028f
        )
    }
    drawPath(
        path = funnelPath,
        color = LabFlowPalette.GlassOutline,
        style = Stroke(width = w * 0.038f, join = StrokeJoin.Round)
    )

    // Subtle color-coded output port dots (Green = Organic RIGHT, Cyan = Aqueous BOTTOM)
    drawCircle(
        color = LabFlowPalette.BoardFrameBg,
        radius = w * 0.075f,
        center = Offset(w * 0.86f, cy)
    )
    drawCircle(
        color = LabFlowPalette.OrganicGreen,
        radius = w * 0.055f,
        center = Offset(w * 0.86f, cy)
    )
    drawCircle(
        color = LabFlowPalette.BoardFrameBg,
        radius = w * 0.075f,
        center = Offset(cx, h * 0.86f)
    )
    drawCircle(
        color = LabFlowPalette.AqueousCyan,
        radius = w * 0.055f,
        center = Offset(cx, h * 0.86f)
    )
}

/**
 * Tall glass Vigreux / packed column (LEFT inlet, TOP sky-cyan Volatile Vapor, BOTTOM gold Heavy Liquid).
 */
private fun DrawScope.drawFractionatingColumnPiece(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    fillFraction: Float,
    vaporParticlePhase: Float
) {
    val cx = w / 2f
    val cy = h / 2f

    val leftArm = Path().apply { moveTo(0f, cy); lineTo(w * 0.30f, cy) }
    val topArm = Path().apply { moveTo(cx, h * 0.22f); lineTo(cx, 0f) }
    val bottomArm = Path().apply { moveTo(cx, h * 0.78f); lineTo(cx, h) }
    drawGlassTubePath(leftArm, tubeWidth * 0.78f)
    drawGlassTubePath(topArm, tubeWidth * 0.78f)
    drawGlassTubePath(bottomArm, tubeWidth * 0.78f)

    if (fluidState != FluidState.EMPTY && fillFraction > 0.02f) {
        drawStreamPath(leftArm, fluidWidth * 0.76f, fluidState, flowPhase, vaporParticlePhase, w)
        drawStreamPath(topArm, fluidWidth * 0.74f, FluidState.VOLATILE_FRACTION, FlowPhase.VAPOR, vaporParticlePhase, w)
        drawStreamPath(bottomArm, fluidWidth * 0.74f, FluidState.HEAVY_FRACTION, FlowPhase.LIQUID, vaporParticlePhase, w)
    }

    // Tall vertical glass column body
    val colLeft = cx - w * 0.19f
    val colWidth = w * 0.38f
    val colTop = h * 0.17f
    val colHeight = h * 0.66f

    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                LabFlowPalette.VolatileSky.copy(alpha = 0.22f),
                LabFlowPalette.SlotFixedBg,
                LabFlowPalette.HeavyGold.copy(alpha = 0.22f)
            ),
            startY = colTop,
            endY = colTop + colHeight
        ),
        topLeft = Offset(colLeft, colTop),
        size = Size(colWidth, colHeight),
        cornerRadius = CornerRadius(w * 0.08f)
    )

    // Horizontal bubble-cap trays/plates inside the column
    for (plateIdx in 1..4) {
        val py = colTop + colHeight * (plateIdx / 5f)
        drawLine(
            color = LabFlowPalette.GlassOutline.copy(alpha = 0.65f),
            start = Offset(colLeft + w * 0.04f, py),
            end = Offset(colLeft + colWidth - w * 0.04f, py),
            strokeWidth = w * 0.025f,
            cap = StrokeCap.Round
        )
        // Bubble cap bump
        drawCircle(
            color = LabFlowPalette.VolatileGlow.copy(alpha = 0.65f),
            radius = w * 0.022f,
            center = Offset(cx + (if (plateIdx % 2 == 0) -w * 0.05f else w * 0.05f), py)
        )
    }

    drawRoundRect(
        color = LabFlowPalette.GlassOutline,
        topLeft = Offset(colLeft, colTop),
        size = Size(colWidth, colHeight),
        cornerRadius = CornerRadius(w * 0.08f),
        style = Stroke(width = w * 0.036f)
    )

    // Sky-cyan mist arrow pointing UP out of Top Volatile port
    val upArrow = Path().apply {
        moveTo(cx - w * 0.075f, h * 0.14f)
        lineTo(cx, h * 0.05f)
        lineTo(cx + w * 0.075f, h * 0.14f)
    }
    drawPath(
        path = upArrow,
        color = LabFlowPalette.VolatileSky,
        style = Stroke(width = w * 0.042f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Gold drop arrow pointing DOWN out of Bottom Heavy port
    val downArrow = Path().apply {
        moveTo(cx - w * 0.075f, h * 0.86f)
        lineTo(cx, h * 0.95f)
        lineTo(cx + w * 0.075f, h * 0.86f)
    }
    drawPath(
        path = downArrow,
        color = LabFlowPalette.HeavyGold,
        style = Stroke(width = w * 0.042f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/**
 * Round-bottom synthesis Reactor (TOP + BOTTOM inputs -> RIGHT output) with stir/spark icon & port chevrons.
 */
private fun DrawScope.drawReactorPiece(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    fillFraction: Float,
    ambientPhase: Float,
    vaporParticlePhase: Float
) {
    val cx = w / 2f
    val cy = h / 2f

    val topIn = Path().apply { moveTo(cx, 0f); lineTo(cx, cy) }
    val bottomIn = Path().apply { moveTo(cx, h); lineTo(cx, cy) }
    val rightOut = Path().apply { moveTo(cx, cy); lineTo(w, cy) }
    drawGlassTubePath(topIn, tubeWidth * 0.78f)
    drawGlassTubePath(bottomIn, tubeWidth * 0.78f)
    drawGlassTubePath(rightOut, tubeWidth * 0.84f)

    if (fluidState != FluidState.EMPTY && fillFraction > 0.02f) {
        drawStreamPath(rightOut, fluidWidth * 0.82f, fluidState, flowPhase, vaporParticlePhase, w)
    }

    // Round-bottom reaction vessel bulb
    val bulbR = w * 0.27f
    drawCircle(
        color = LabFlowPalette.SlotFixedBg,
        radius = bulbR,
        center = Offset(cx, cy)
    )
    if (fluidState != FluidState.EMPTY && fillFraction > 0.02f) {
        drawCircle(
            color = fluidPrimaryColor(fluidState).copy(alpha = 0.72f),
            radius = bulbR * 0.78f,
            center = Offset(cx, cy)
        )
    } else {
        drawCircle(
            color = LabFlowPalette.SynthesisViolet.copy(alpha = 0.16f),
            radius = bulbR * 0.78f,
            center = Offset(cx, cy)
        )
    }
    drawCircle(
        color = LabFlowPalette.GlassOutline,
        radius = bulbR,
        center = Offset(cx, cy),
        style = Stroke(width = w * 0.038f)
    )

    // Animated magnetic stir bar + synthesis spark inside vessel
    val stirAngle = ambientPhase * 360f
    withTransform({ rotate(degrees = stirAngle, pivot = Offset(cx, cy)) }) {
        drawLine(
            color = Color.White.copy(alpha = 0.9f),
            start = Offset(cx - bulbR * 0.42f, cy),
            end = Offset(cx + bulbR * 0.42f, cy),
            strokeWidth = w * 0.042f,
            cap = StrokeCap.Round
        )
    }
    // 4-point spark center
    drawCircle(
        color = LabFlowPalette.SynthesisGlow,
        radius = w * 0.038f,
        center = Offset(cx, cy)
    )

    // Clear 2-in -> 1-out port chevrons
    val topInArrow = Path().apply {
        moveTo(cx - w * 0.06f, h * 0.07f)
        lineTo(cx, h * 0.15f)
        lineTo(cx + w * 0.06f, h * 0.07f)
    }
    val bottomInArrow = Path().apply {
        moveTo(cx - w * 0.06f, h * 0.93f)
        lineTo(cx, h * 0.85f)
        lineTo(cx + w * 0.06f, h * 0.93f)
    }
    val rightOutArrow = Path().apply {
        moveTo(w * 0.85f, cy - w * 0.065f)
        lineTo(w * 0.94f, cy)
        lineTo(w * 0.85f, cy + w * 0.065f)
    }
    drawPath(topInArrow, color = LabFlowPalette.GlassHighlight, style = Stroke(width = w * 0.034f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(bottomInArrow, color = LabFlowPalette.GlassHighlight, style = Stroke(width = w * 0.034f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(rightOutArrow, color = LabFlowPalette.SynthesisGlow, style = Stroke(width = w * 0.04f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawVaporGatePipe(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    fillFraction: Float,
    vaporParticlePhase: Float
) {
    val cy = h / 2f
    val path = Path().apply { moveTo(0f, cy); lineTo(w, cy) }
    drawGlassTubePath(path, tubeWidth)
    if (fluidState != FluidState.EMPTY && fillFraction > 0.02f) {
        val active = Path().apply {
            moveTo(0f, cy)
            lineTo(w * fillFraction.coerceIn(0f, 1f), cy)
        }
        drawStreamPath(active, fluidWidth, fluidState, flowPhase, vaporParticlePhase, w)
    }
}

private fun DrawScope.drawVaporGateOverlay(
    w: Float,
    h: Float,
    ambientPhase: Float,
    hasBarrierError: Boolean,
    pulsePhase: Float
) {
    val cx = w / 2f
    val gateColor = if (hasBarrierError) {
        LabFlowPalette.LeakRed.copy(alpha = 0.75f + 0.25f * pulsePhase)
    } else {
        LabFlowPalette.VaporMembraneCyan
    }

    // Translucent glowing cyan screen housing
    drawRoundRect(
        color = gateColor.copy(alpha = 0.18f),
        topLeft = Offset(w * 0.28f, h * 0.18f),
        size = Size(w * 0.44f, h * 0.64f),
        cornerRadius = CornerRadius(w * 0.09f)
    )
    // Dashed vertical membrane barrier line
    drawLine(
        color = gateColor,
        start = Offset(cx, h * 0.20f),
        end = Offset(cx, h * 0.80f),
        strokeWidth = w * 0.042f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.07f, w * 0.055f), phase = ambientPhase * w * 0.2f),
        cap = StrokeCap.Round
    )

    // Small upward steam/vapor wisps (~ ~)
    val wispOffset = sin(ambientPhase * 2f * PI).toFloat() * w * 0.025f
    for (dx in listOf(-w * 0.11f, w * 0.11f)) {
        val wispPath = Path().apply {
            moveTo(cx + dx, h * 0.40f)
            cubicTo(
                cx + dx - w * 0.04f + wispOffset, h * 0.34f,
                cx + dx + w * 0.04f - wispOffset, h * 0.29f,
                cx + dx, h * 0.24f
            )
        }
        drawPath(
            path = wispPath,
            color = Color.White.copy(alpha = 0.78f),
            style = Stroke(width = w * 0.026f, cap = StrokeCap.Round)
        )
    }

    drawMicroBadge("VAPOR", gateColor, Offset(cx, h * 0.84f), w)
}

private fun DrawScope.drawLiquidSealPipe(
    w: Float,
    h: Float,
    tubeWidth: Float,
    fluidWidth: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    fillFraction: Float,
    vaporParticlePhase: Float
) {
    val cx = w / 2f
    val cy = h / 2f
    // Deep U-trap / siphon path dipping down
    val uTrapPath = Path().apply {
        moveTo(0f, cy)
        lineTo(w * 0.26f, cy)
        cubicTo(
            w * 0.30f, h * 0.78f,
            w * 0.70f, h * 0.78f,
            w * 0.74f, cy
        )
        lineTo(w, cy)
    }
    drawGlassTubePath(uTrapPath, tubeWidth * 0.86f)
    if (fluidState != FluidState.EMPTY && fillFraction > 0.02f) {
        drawStreamPath(uTrapPath, fluidWidth * 0.86f, fluidState, flowPhase, vaporParticlePhase, w)
    } else {
        // Static liquid pool seal inside the bottom of the U-trap
        val poolPath = Path().apply {
            moveTo(w * 0.33f, h * 0.62f)
            quadraticTo(cx, h * 0.78f, w * 0.67f, h * 0.62f)
        }
        drawPath(
            path = poolPath,
            color = LabFlowPalette.LiquidTrapBlue.copy(alpha = 0.75f),
            style = Stroke(width = fluidWidth * 0.85f, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawLiquidSealOverlay(
    w: Float,
    h: Float,
    hasBarrierError: Boolean,
    pulsePhase: Float
) {
    val cx = w / 2f
    val trapColor = if (hasBarrierError) {
        LabFlowPalette.LeakRed.copy(alpha = 0.75f + 0.25f * pulsePhase)
    } else {
        LabFlowPalette.CondenserJacket
    }

    // Crisp droplet icon above the U-trap dip
    val dropCenter = Offset(cx, h * 0.32f)
    val dr = w * 0.068f
    val dropPath = Path().apply {
        moveTo(dropCenter.x, dropCenter.y - dr * 1.2f)
        cubicTo(
            dropCenter.x + dr * 0.9f, dropCenter.y - dr * 0.1f,
            dropCenter.x + dr * 0.9f, dropCenter.y + dr * 0.9f,
            dropCenter.x, dropCenter.y + dr * 0.9f
        )
        cubicTo(
            dropCenter.x - dr * 0.9f, dropCenter.y + dr * 0.9f,
            dropCenter.x - dr * 0.9f, dropCenter.y - dr * 0.1f,
            dropCenter.x, dropCenter.y - dr * 1.2f
        )
        close()
    }
    drawPath(dropPath, color = trapColor)

    drawMicroBadge("LIQ", trapColor, Offset(cx, h * 0.84f), w)
}

private fun DrawScope.drawMicroBadge(
    text: String,
    accentColor: Color,
    center: Offset,
    cellWidth: Float
) {
    val badgeW = cellWidth * (if (text.length > 3) 0.54f else 0.40f)
    val badgeH = cellWidth * 0.19f
    drawRoundRect(
        color = Color(0xE608111D),
        topLeft = Offset(center.x - badgeW / 2f, center.y - badgeH / 2f),
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(badgeH * 0.45f)
    )
    drawRoundRect(
        color = accentColor.copy(alpha = 0.85f),
        topLeft = Offset(center.x - badgeW / 2f, center.y - badgeH / 2f),
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(badgeH * 0.45f),
        style = Stroke(width = cellWidth * 0.018f)
    )
    val paint = Paint().apply {
        color = Color.White.toArgb()
        textSize = cellWidth * 0.115f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
    }
    val textY = center.y - (paint.descent() + paint.ascent()) / 2f
    drawContext.canvas.nativeCanvas.drawText(text, center.x, textY, paint)
}

private fun DrawScope.drawGlassTubePath(path: Path, tubeWidth: Float) {
    drawPath(
        path = path,
        color = LabFlowPalette.GlassOutline,
        style = Stroke(width = tubeWidth, cap = StrokeCap.Butt, join = StrokeJoin.Round)
    )
    drawPath(
        path = path,
        color = LabFlowPalette.SlotEmptyBg,
        style = Stroke(width = tubeWidth * 0.72f, cap = StrokeCap.Butt, join = StrokeJoin.Round)
    )
    drawPath(
        path = path,
        color = LabFlowPalette.GlassTubeInner,
        style = Stroke(width = tubeWidth * 0.72f, cap = StrokeCap.Butt, join = StrokeJoin.Round)
    )
}

/**
 * Renders either a continuous glowing LIQUID stream (with two-tone stripes for unseparated mixtures)
 * OR a translucent airy VAPOR gas stream with briskly drifting mist/bubble particles along the path.
 */
private fun DrawScope.drawStreamPath(
    path: Path,
    fluidWidth: Float,
    fluidState: FluidState,
    flowPhase: FlowPhase,
    vaporParticlePhase: Float,
    cellWidth: Float
) {
    if (fluidState == FluidState.EMPTY) return

    if (flowPhase == FlowPhase.VAPOR) {
        val gasColor = fluidPrimaryColor(fluidState)
        val glowColor = fluidHighlightColor(fluidState)

        // 1. Airy translucent outer gas haze
        drawPath(
            path = path,
            color = gasColor.copy(alpha = 0.28f),
            style = Stroke(width = fluidWidth * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // 2. Wispy dashed vapor core moving smoothly
        drawPath(
            path = path,
            color = glowColor.copy(alpha = 0.55f),
            style = Stroke(
                width = fluidWidth * 0.55f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(
                    intervals = floatArrayOf(cellWidth * 0.11f, cellWidth * 0.09f),
                    phase = -vaporParticlePhase * cellWidth * 0.40f
                )
            )
        )
        // 3. Drifting mist/bubble particles moving briskly along the exact path curve
        val measure = PathMeasure()
        measure.setPath(path, false)
        val length = measure.length
        if (length > 1f) {
            val particleCount = 3
            for (i in 0 until particleCount) {
                val frac = (vaporParticlePhase + i.toFloat() / particleCount) % 1f
                val pos = measure.getPosition(length * frac)
                val edgeFade = sin(frac * PI).toFloat().coerceIn(0.25f, 1f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f * edgeFade),
                    radius = fluidWidth * 0.34f,
                    center = pos
                )
                drawCircle(
                    color = glowColor.copy(alpha = 0.55f * edgeFade),
                    radius = fluidWidth * 0.56f,
                    center = pos
                )
            }
        }
    } else {
        // LIQUID: solid continuous glowing fluid stream (two-tone striped gradient for mixtures)
        if (fluidState.isMixture) {
            val c1 = fluidPrimaryColor(fluidState)
            val c2 = fluidSecondaryMixColor(fluidState)
            drawPath(
                path = path,
                color = c1.copy(alpha = 0.90f),
                style = Stroke(width = fluidWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = path,
                color = c2.copy(alpha = 0.90f),
                style = Stroke(
                    width = fluidWidth * 0.68f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(
                        intervals = floatArrayOf(cellWidth * 0.16f, cellWidth * 0.14f),
                        phase = -vaporParticlePhase * cellWidth * 0.30f
                    )
                )
            )
        } else {
            drawPath(
                path = path,
                color = fluidPrimaryColor(fluidState).copy(alpha = 0.92f),
                style = Stroke(width = fluidWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        drawPath(
            path = path,
            color = fluidHighlightColor(fluidState).copy(alpha = 0.62f),
            style = Stroke(width = fluidWidth * 0.35f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawGlassSpecHighlight(start: Offset, end: Offset, width: Float) {
    drawLine(
        color = LabFlowPalette.GlassHighlight,
        start = start,
        end = end,
        strokeWidth = width,
        cap = StrokeCap.Round
    )
}
