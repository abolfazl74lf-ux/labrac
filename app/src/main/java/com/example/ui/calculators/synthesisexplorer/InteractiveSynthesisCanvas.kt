package com.example.ui.calculators.synthesisexplorer

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalIsDarkTheme
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private data class WorldBounds(
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float
) {
    val centerX: Float get() = (minX + maxX) / 2f
    val centerY: Float get() = (minY + maxY) / 2f
    val width: Float get() = (maxX - minX).coerceAtLeast(1f)
    val height: Float get() = (maxY - minY).coerceAtLeast(1f)
}

private data class ViewportTransform(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float
) {
    fun toScreen(wx: Float, wy: Float): Offset =
        Offset(wx * scale + offsetX, wy * scale + offsetY)

    fun toWorld(sx: Float, sy: Float): Offset =
        Offset((sx - offsetX) / scale, (sy - offsetY) / scale)
}

private fun computeBounds(molecule: SynthesisMolecule): WorldBounds {
    if (molecule.atoms.isEmpty()) return WorldBounds(-60f, 60f, -60f, 60f)
    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    for (a in molecule.atoms) {
        if (!a.x.isFinite() || !a.y.isFinite()) continue
        minX = min(minX, a.x)
        maxX = max(maxX, a.x)
        minY = min(minY, a.y)
        maxY = max(maxY, a.y)
    }
    if (!minX.isFinite()) return WorldBounds(-60f, 60f, -60f, 60f)
    val pad = MolSketchGraphAdapter.averageBondLength(molecule, 60f) * 0.55f
    return WorldBounds(minX - pad, maxX + pad, minY - pad, maxY + pad)
}

private fun computeFitTransform(
    bounds: WorldBounds,
    canvasSize: IntSize,
    userZoom: Float,
    userPan: Offset,
    paddingPx: Float
): ViewportTransform {
    val w = (canvasSize.width - paddingPx * 2f).coerceAtLeast(48f)
    val h = (canvasSize.height - paddingPx * 2f).coerceAtLeast(48f)
    val baseScale = min(w / bounds.width, h / bounds.height).coerceIn(0.35f, 3.2f)
    val scale = (baseScale * userZoom).coerceIn(0.25f, 6.0f)
    val offsetX = canvasSize.width / 2f - bounds.centerX * scale + userPan.x
    val offsetY = canvasSize.height / 2f - bounds.centerY * scale + userPan.y
    return ViewportTransform(scale, offsetX, offsetY)
}

internal enum class HotspotTone {
    FUNCTIONAL_GROUP, // Purple
    FAVORED_CH,       // Emerald
    ACIDIC_OR_BETA,   // Amber
    DEACTIVATED_CH    // Slate
}

internal fun classifyBundleTone(bundle: AdvisorySiteBundle): HotspotTone = when {
    bundle.isFunctionalGroup -> HotspotTone.FUNCTIONAL_GROUP
    bundle.michaelInfo != null -> HotspotTone.ACIDIC_OR_BETA
    bundle.easPosition != null -> {
        val eas = bundle.easPosition
        when {
            eas.isStericallyCrowded || eas.favoredLevel == EasFavoredLevel.DISFAVORED -> HotspotTone.DEACTIVATED_CH
            eas.favoredLevel == EasFavoredLevel.MAJOR_FAVORED || eas.favoredLevel == EasFavoredLevel.SNAR_FAVORED -> HotspotTone.FAVORED_CH
            eas.ringElectronicState == RingElectronicState.STRONGLY_DEACTIVATED -> HotspotTone.DEACTIVATED_CH
            else -> HotspotTone.DEACTIVATED_CH
        }
    }
    bundle.chSite != null -> when (bundle.chSite.type) {
        ChReactivityType.BENZYLIC_CH, ChReactivityType.ALLYLIC_CH -> HotspotTone.FAVORED_CH
        ChReactivityType.ALPHA_ACIDIC_CH, ChReactivityType.ACTIVE_METHYLENE_CH -> HotspotTone.ACIDIC_OR_BETA
        ChReactivityType.ALIPHATIC_CH -> HotspotTone.DEACTIVATED_CH
    }
    else -> HotspotTone.DEACTIVATED_CH
}

internal fun hotspotColor(tone: HotspotTone, isDark: Boolean): Color = when (tone) {
    HotspotTone.FUNCTIONAL_GROUP -> if (isDark) Color(0xFFA78BFA) else Color(0xFF7C3AED)
    HotspotTone.FAVORED_CH -> if (isDark) Color(0xFF34D399) else Color(0xFF059669)
    HotspotTone.ACIDIC_OR_BETA -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    HotspotTone.DEACTIVATED_CH -> if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
}

private fun elementColor(element: String, isDark: Boolean, bondColor: Color): Color = when (element) {
    "O" -> if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    "N" -> if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    "Cl", "Br", "F" -> if (isDark) Color(0xFF34D399) else Color(0xFF059669)
    "I" -> if (isDark) Color(0xFFC084FC) else Color(0xFF7E22CE)
    "S" -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    "P" -> if (isDark) Color(0xFFFB923C) else Color(0xFFEA580C)
    "B" -> if (isDark) Color(0xFFF472B6) else Color(0xFFDB2777)
    else -> bondColor
}

private fun atomDisplayLabel(
    atom: SynthesisAtom,
    molecule: SynthesisMolecule
): Pair<String, Boolean> {
    val props = molecule.propertiesOf(atom.id)
    val hCount = props?.implicitHydrogens ?: 0
    val chargeSuffix = when (atom.formalCharge) {
        1 -> "⁺"
        -1 -> "⁻"
        in 2..9 -> "${atom.formalCharge}⁺"
        in -9..-2 -> "${-atom.formalCharge}⁻"
        else -> ""
    }
    val sub = when (hCount) {
        0 -> ""
        1 -> "H"
        else -> "H" + hCount.toString().map {
            when (it) {
                '2' -> '₂'; '3' -> '₃'; '4' -> '₄'; '5' -> '₅'; '6' -> '₆'; else -> it
            }
        }.joinToString("")
    }

    if (atom.element != "C") {
        val text = if (hCount > 0 && atom.element in setOf("O", "N", "S", "P", "B")) {
            "${atom.element}$sub$chargeSuffix"
        } else {
            "${atom.element}$chargeSuffix"
        }
        return text to true
    }

    val isIsolated = (props?.degree ?: 0) == 0
    return if (atom.showExplicitCarbon || atom.formalCharge != 0 || isIsolated) {
        val text = "C$sub$chargeSuffix"
        text to true
    } else {
        "" to false
    }
}

private fun bundleHaloCenter(
    bundle: AdvisorySiteBundle,
    molecule: SynthesisMolecule,
    atomMap: Map<Int, SynthesisAtom>
): Offset? {
    val fgType = bundle.functionalGroup?.type
    val isMultiBondCenter = fgType in setOf(
        FunctionalGroupType.ALKENE,
        FunctionalGroupType.TERMINAL_ALKYNE,
        FunctionalGroupType.INTERNAL_ALKYNE,
        FunctionalGroupType.NITRILE
    )
    if (isMultiBondCenter && bundle.highlightBondIds.isNotEmpty()) {
        val bond = molecule.bonds.firstOrNull { it.id in bundle.highlightBondIds }
        val a1 = bond?.let { atomMap[it.atom1Id] }
        val a2 = bond?.let { atomMap[it.atom2Id] }
        if (a1 != null && a2 != null) {
            return Offset((a1.x + a2.x) / 2f, (a1.y + a2.y) / 2f)
        }
    }
    return atomMap[bundle.anchorAtomId]?.let { Offset(it.x, it.y) }
}

private fun hitTestBundle(
    worldTap: Offset,
    molecule: SynthesisMolecule,
    bundles: List<AdvisorySiteBundle>,
    worldHitRadius: Float
): AdvisorySiteBundle? {
    val atomMap = molecule.atoms.associateBy { it.id }

    // 1. Check Functional Group bundles (prioritize heteroatoms like O, Br, N, Cl, S)
    var bestFgHetero: Pair<AdvisorySiteBundle, Float>? = null
    var bestFg: Pair<AdvisorySiteBundle, Float>? = null
    for (bundle in bundles.filter { it.isFunctionalGroup }) {
        val anchor = atomMap[bundle.anchorAtomId]
        var bestDist = anchor?.let { hypot(worldTap.x - it.x, worldTap.y - it.y) } ?: Float.POSITIVE_INFINITY

        for (bondId in bundle.highlightBondIds) {
            val bond = molecule.bonds.firstOrNull { it.id == bondId } ?: continue
            val a1 = atomMap[bond.atom1Id] ?: continue
            val a2 = atomMap[bond.atom2Id] ?: continue
            val dMid = hypot(worldTap.x - (a1.x + a2.x) / 2f, worldTap.y - (a1.y + a2.y) / 2f)
            if (dMid < bestDist) bestDist = dMid
        }

        var hitHeteroDist = Float.POSITIVE_INFINITY
        for (aId in bundle.highlightAtomIds) {
            val a = atomMap[aId] ?: continue
            val d = hypot(worldTap.x - a.x, worldTap.y - a.y)
            if (a.element != "C" && d < hitHeteroDist) {
                hitHeteroDist = d
            }
            if ((a.element != "C" || bundle.highlightAtomIds.size == 1) && d < bestDist) {
                bestDist = d
            }
        }

        if (hitHeteroDist <= worldHitRadius && (bestFgHetero == null || hitHeteroDist < bestFgHetero.second)) {
            bestFgHetero = bundle to hitHeteroDist
        }
        if (bestDist <= worldHitRadius && (bestFg == null || bestDist < bestFg.second)) {
            bestFg = bundle to bestDist
        }
    }

    // Direct tap on a heteroatom (O, OH, Br, N, Cl, etc.) always cleanly selects its parent FG
    if (bestFgHetero != null && bestFgHetero.second <= worldHitRadius * 0.85f) {
        return bestFgHetero.first
    }

    // 2. Check Michael β-carbon bundles (slightly prioritized over plain alkene midpoint when tapping β-C)
    var bestMichael: Pair<AdvisorySiteBundle, Float>? = null
    for (bundle in bundles.filter { it.michaelInfo != null }) {
        val atom = atomMap[bundle.anchorAtomId] ?: continue
        val d = hypot(worldTap.x - atom.x, worldTap.y - atom.y)
        if (d <= worldHitRadius && (bestMichael == null || d < bestMichael.second)) {
            bestMichael = bundle to d
        }
    }

    // 3. Check EAS & C–H bundles
    var bestCh: Pair<AdvisorySiteBundle, Float>? = null
    for (bundle in bundles.filter { !it.isFunctionalGroup && it.michaelInfo == null }) {
        val atom = atomMap[bundle.anchorAtomId] ?: continue
        val d = hypot(worldTap.x - atom.x, worldTap.y - atom.y)
        if (d <= worldHitRadius && (bestCh == null || d < bestCh.second)) {
            bestCh = bundle to d
        }
    }

    // Pick closest hit across categories, slightly favoring Michael β-C on direct β tap and FG on ties
    val candidates = listOfNotNull(
        bestFg?.let { Triple(it.first, it.second, 0f) },
        bestMichael?.let { Triple(it.first, it.second, -worldHitRadius * 0.12f) },
        bestCh?.let { Triple(it.first, it.second, worldHitRadius * 0.16f) }
    )
    return candidates.minByOrNull { it.second + it.third }?.first
}

@Composable
fun InteractiveSynthesisCanvas(
    molecule: SynthesisMolecule,
    bundles: List<AdvisorySiteBundle>,
    selectedBundle: AdvisorySiteBundle?,
    showHotspots: Boolean,
    onToggleHotspots: () -> Unit,
    onBundleSelected: (AdvisorySiteBundle) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val density = LocalDensity.current
    val canvasBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val bondColor = MaterialTheme.colorScheme.onSurface
    val labelBg = canvasBg

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var userZoom by remember { mutableFloatStateOf(1f) }
    var userPan by remember { mutableStateOf(Offset.Zero) }

    val moleculeKey = remember(molecule.title, molecule.atoms.size, molecule.bonds.size) {
        "${molecule.title}_${molecule.atoms.size}_${molecule.bonds.size}"
    }
    LaunchedEffect(moleculeKey) {
        userZoom = 1f
        userPan = Offset.Zero
    }

    val bounds = remember(molecule) { computeBounds(molecule) }
    val paddingPx = with(density) { 42.dp.toPx() }
    val touchRadiusPx = with(density) { 26.dp.toPx() }

    val pulseTransition = rememberInfiniteTransition(label = "SelectedSitePulse")
    val pulseFraction by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "SelectedSitePulseValue"
    )

    val currentMolecule by rememberUpdatedState(molecule)
    val currentBundles by rememberUpdatedState(bundles)
    val currentOnBundleSelected by rememberUpdatedState(onBundleSelected)
    val currentBounds by rememberUpdatedState(bounds)

    val aromaticRingCenters = remember(molecule) {
        val atomMap = molecule.atoms.associateBy { it.id }
        molecule.aromaticRings.map { ring ->
            val pts = ring.mapNotNull { atomMap[it] }
            if (pts.isEmpty()) Offset.Zero else Offset(
                pts.map { it.x }.average().toFloat(),
                pts.map { it.y }.average().toFloat()
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = canvasBg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            userZoom = (userZoom * zoom).coerceIn(0.45f, 4.5f)
                            userPan += pan
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { tapOffset ->
                            if (canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                            val tf = computeFitTransform(
                                bounds = currentBounds,
                                canvasSize = canvasSize,
                                userZoom = userZoom,
                                userPan = userPan,
                                paddingPx = paddingPx
                            )
                            val worldTap = tf.toWorld(tapOffset.x, tapOffset.y)
                            val worldRadius = touchRadiusPx / tf.scale
                            val hit = hitTestBundle(worldTap, currentMolecule, currentBundles, worldRadius)
                            if (hit != null) {
                                currentOnBundleSelected(hit)
                            }
                        }
                    }
                    .testTag("synthesis_interactive_canvas")
            ) {
                if (canvasSize.width == 0 || canvasSize.height == 0) return@Canvas
                val tf = computeFitTransform(bounds, canvasSize, userZoom, userPan, paddingPx)
                val atomMap = molecule.atoms.associateBy { it.id }

                // Subtle lab drafting dot grid
                drawSubtleGrid(
                    gridColor = borderColor.copy(alpha = if (isDark) 0.20f else 0.32f),
                    spacingPx = 28.dp.toPx()
                )

                // 1. Subtle UNSELECTED reactive halos underneath all bonds and labels
                if (showHotspots) {
                    val unselectedRadius = 12.dp.toPx()
                    val fgRadius = 13.dp.toPx()
                    val deactivatedRadius = 11.dp.toPx()

                    for (bundle in bundles) {
                        if (selectedBundle?.id == bundle.id) continue
                        val tone = classifyBundleTone(bundle)
                        val color = hotspotColor(tone, isDark)
                        val centerWorld = bundleHaloCenter(bundle, molecule, atomMap) ?: continue
                        val pt = tf.toScreen(centerWorld.x, centerWorld.y)
                        val radiusPx = when {
                            bundle.isFunctionalGroup -> fgRadius
                            tone == HotspotTone.DEACTIVATED_CH -> deactivatedRadius
                            else -> unselectedRadius
                        }
                        drawCircle(
                            color = color.copy(alpha = 0.09f),
                            radius = radiusPx,
                            center = pt
                        )
                        drawCircle(
                            color = color.copy(alpha = 0.50f),
                            radius = radiusPx,
                            center = pt,
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }
                }

                // 2. Bold highlight for ONLY the selected site across all its coreAtomIds & bonds
                if (selectedBundle != null) {
                    val tone = classifyBundleTone(selectedBundle)
                    val accent = hotspotColor(tone, isDark)
                    val coreRadius = 16.dp.toPx() + pulseFraction * 2.5.dp.toPx()

                    // Soft highlight across all core atoms in the selected group
                    for (atomId in selectedBundle.highlightAtomIds) {
                        val a = atomMap[atomId] ?: continue
                        val pt = tf.toScreen(a.x, a.y)
                        drawCircle(
                            color = accent.copy(alpha = 0.18f),
                            radius = if (atomId == selectedBundle.anchorAtomId) coreRadius else 13.dp.toPx(),
                            center = pt
                        )
                    }

                    // Highlighted bonds of the selected functional group
                    for (bId in selectedBundle.highlightBondIds) {
                        val bond = molecule.bonds.firstOrNull { it.id == bId } ?: continue
                        val a1 = atomMap[bond.atom1Id] ?: continue
                        val a2 = atomMap[bond.atom2Id] ?: continue
                        drawLine(
                            color = accent.copy(alpha = 0.24f),
                            start = tf.toScreen(a1.x, a1.y),
                            end = tf.toScreen(a2.x, a2.y),
                            strokeWidth = 10.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Bold ring stroke around selected anchor
                    val centerWorld = bundleHaloCenter(selectedBundle, molecule, atomMap)
                    if (centerWorld != null) {
                        val pt = tf.toScreen(centerWorld.x, centerWorld.y)
                        val anchorRadius = 17.dp.toPx() + pulseFraction * 2.5.dp.toPx()
                        drawCircle(
                            color = accent.copy(alpha = 0.18f),
                            radius = anchorRadius,
                            center = pt
                        )
                        drawCircle(
                            color = accent,
                            radius = anchorRadius,
                            center = pt,
                            style = Stroke(width = 2.4.dp.toPx())
                        )
                    }
                }

                // 3. Draw Covalent Bonds on top of halos
                val bondStroke = (2.1.dp.toPx() * tf.scale.coerceIn(0.85f, 1.3f)).coerceIn(1.6.dp.toPx(), 3.dp.toPx())
                val doubleGap = (5.4.dp.toPx() * tf.scale.coerceIn(0.8f, 1.25f)).coerceIn(4.dp.toPx(), 8.dp.toPx())
                val aromaticBondIds = rememberAromaticBondIds(molecule)

                for (bond in molecule.bonds) {
                    val a1 = atomMap[bond.atom1Id] ?: continue
                    val a2 = atomMap[bond.atom2Id] ?: continue
                    drawBond(
                        bond = bond,
                        p1 = tf.toScreen(a1.x, a1.y),
                        p2 = tf.toScreen(a2.x, a2.y),
                        color = bondColor,
                        strokeWidth = bondStroke,
                        doubleGap = doubleGap,
                        isAromaticBond = bond.id in aromaticBondIds
                    )
                }

                // 4. Crisp inner circle inside aromatic rings
                molecule.aromaticRings.forEachIndexed { idx, ring ->
                    val centerWorld = aromaticRingCenters.getOrNull(idx) ?: return@forEachIndexed
                    val centerScreen = tf.toScreen(centerWorld.x, centerWorld.y)
                    val firstAtom = atomMap[ring.first()] ?: return@forEachIndexed
                    val firstScreen = tf.toScreen(firstAtom.x, firstAtom.y)
                    val ringRadius = hypot(firstScreen.x - centerScreen.x, firstScreen.y - centerScreen.y)
                    if (ringRadius > 8f) {
                        drawCircle(
                            color = bondColor.copy(alpha = 0.85f),
                            radius = ringRadius * 0.62f,
                            center = centerScreen,
                            style = Stroke(width = bondStroke * 0.85f)
                        )
                    }
                }

                // 5. Razor-sharp heteroatom & explicit labels with clean circular clearing
                val textSizePx = (14.5.sp.toPx() * tf.scale.coerceIn(0.85f, 1.25f)).coerceIn(12.sp.toPx(), 19.sp.toPx())
                val paint = Paint().apply {
                    isAntiAlias = true
                    textSize = textSizePx
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }

                for (atom in molecule.atoms) {
                    val (label, show) = atomDisplayLabel(atom, molecule)
                    if (!show || label.isEmpty()) continue
                    val pt = tf.toScreen(atom.x, atom.y)
                    val fg = elementColor(atom.element, isDark, bondColor)
                    val textWidth = paint.measureText(label)
                    val bgRadius = max(textWidth * 0.56f, textSizePx * 0.60f)

                    drawCircle(
                        color = labelBg,
                        radius = bgRadius,
                        center = pt
                    )
                    paint.color = fg.toArgb()
                    val fm = paint.fontMetrics
                    val baselineY = pt.y - (fm.ascent + fm.descent) / 2f
                    drawContext.canvas.nativeCanvas.drawText(label, pt.x, baselineY, paint)
                }
            }

            // Corner Control: Hotspots On/Off Toggle Pill (Top-Left)
            Surface(
                onClick = onToggleHotspots,
                shape = RoundedCornerShape(20.dp),
                color = if (showHotspots) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (showHotspots) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("toggle_hotspots_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (showHotspots) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        contentDescription = null,
                        tint = if (showHotspots) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (showHotspots) "Hotspots: On" else "Hotspots: Off",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (showHotspots) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Fit / Reset Zoom (Top-Right)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                IconButton(
                    onClick = {
                        userZoom = 1f
                        userPan = Offset.Zero
                    },
                    modifier = Modifier.testTag("btn_reset_canvas_zoom")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CenterFocusStrong,
                        contentDescription = "Reset zoom and fit molecule",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // 4-Tone Color-Coded Legend Strip (Bottom-Start)
            if (showHotspots) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LegendDot(color = hotspotColor(HotspotTone.FUNCTIONAL_GROUP, isDark), label = "FG")
                        LegendDot(color = hotspotColor(HotspotTone.FAVORED_CH, isDark), label = "EAS/Bz")
                        LegendDot(color = hotspotColor(HotspotTone.ACIDIC_OR_BETA, isDark), label = "α/β")
                        LegendDot(color = hotspotColor(HotspotTone.DEACTIVATED_CH, isDark), label = "Deact.")
                    }
                }
            }

            if (selectedBundle == null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Tap atom or group",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.5.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(3.5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun rememberAromaticBondIds(molecule: SynthesisMolecule): Set<Int> {
    val result = mutableSetOf<Int>()
    for (ring in molecule.aromaticRings) {
        for (i in ring.indices) {
            val a = ring[i]
            val b = ring[(i + 1) % ring.size]
            molecule.bondBetween(a, b)?.let { result.add(it.id) }
        }
    }
    return result
}

private fun DrawScope.drawSubtleGrid(gridColor: Color, spacingPx: Float) {
    var x = spacingPx
    while (x < size.width) {
        var y = spacingPx
        while (y < size.height) {
            drawCircle(color = gridColor, radius = 1.2f, center = Offset(x, y))
            y += spacingPx
        }
        x += spacingPx
    }
}

private fun DrawScope.drawBond(
    bond: SynthesisBond,
    p1: Offset,
    p2: Offset,
    color: Color,
    strokeWidth: Float,
    doubleGap: Float,
    isAromaticBond: Boolean
) {
    val dx = p2.x - p1.x
    val dy = p2.y - p1.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len

    if (isAromaticBond) {
        drawLine(color, p1, p2, strokeWidth = strokeWidth, cap = StrokeCap.Round)
        return
    }

    when (bond.order) {
        SynthesisBondOrder.SINGLE, SynthesisBondOrder.AROMATIC -> {
            drawLine(color, p1, p2, strokeWidth = strokeWidth, cap = StrokeCap.Round)
        }
        SynthesisBondOrder.DOUBLE -> {
            val half = doubleGap * 0.5f
            val off = Offset(nx * half, ny * half)
            drawLine(color, p1 + off, p2 + off, strokeWidth = strokeWidth * 0.92f, cap = StrokeCap.Round)
            drawLine(color, p1 - off, p2 - off, strokeWidth = strokeWidth * 0.92f, cap = StrokeCap.Round)
        }
        SynthesisBondOrder.TRIPLE -> {
            val off = Offset(nx * doubleGap * 0.85f, ny * doubleGap * 0.85f)
            drawLine(color, p1, p2, strokeWidth = strokeWidth * 0.88f, cap = StrokeCap.Round)
            drawLine(color, p1 + off, p2 + off, strokeWidth = strokeWidth * 0.82f, cap = StrokeCap.Round)
            drawLine(color, p1 - off, p2 - off, strokeWidth = strokeWidth * 0.82f, cap = StrokeCap.Round)
        }
        SynthesisBondOrder.WEDGE_UP -> {
            val tip = doubleGap * 0.72f
            val path = Path().apply {
                moveTo(p1.x, p1.y)
                lineTo(p2.x + nx * tip, p2.y + ny * tip)
                lineTo(p2.x - nx * tip, p2.y - ny * tip)
                close()
            }
            drawPath(path = path, color = color)
        }
        SynthesisBondOrder.WEDGE_DOWN -> {
            val steps = 6
            val maxW = doubleGap * 0.68f
            for (i in 1..steps) {
                val t = i.toFloat() / steps.toFloat()
                val cx = p1.x + dx * t
                val cy = p1.y + dy * t
                val w = maxW * t
                drawLine(
                    color = color,
                    start = Offset(cx + nx * w, cy + ny * w),
                    end = Offset(cx - nx * w, cy - ny * w),
                    strokeWidth = strokeWidth * 0.7f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/**
 * Compact static miniature molecule renderer for MolSketch Archive import cards.
 */
@Composable
fun MoleculeThumbnailCanvas(
    molecule: SynthesisMolecule,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val bondColor = MaterialTheme.colorScheme.onSurface
    val density = LocalDensity.current
    val paddingPx = with(density) { 8.dp.toPx() }
    val bounds = remember(molecule) { computeBounds(molecule) }
    val aromaticBondIds = remember(molecule) { rememberAromaticBondIds(molecule) }
    val ringCenters = remember(molecule) {
        val map = molecule.atoms.associateBy { it.id }
        molecule.aromaticRings.map { ring ->
            val pts = ring.mapNotNull { map[it] }
            if (pts.isEmpty()) Offset.Zero else Offset(
                pts.map { it.x }.average().toFloat(),
                pts.map { it.y }.average().toFloat()
            )
        }
    }

    Canvas(modifier = modifier) {
        if (molecule.atoms.isEmpty()) return@Canvas
        val tf = computeFitTransform(
            bounds = bounds,
            canvasSize = IntSize(size.width.toInt(), size.height.toInt()),
            userZoom = 1f,
            userPan = Offset.Zero,
            paddingPx = paddingPx
        )
        val atomMap = molecule.atoms.associateBy { it.id }
        val stroke = 1.4.dp.toPx()
        val gap = 3.2.dp.toPx()

        for (bond in molecule.bonds) {
            val a1 = atomMap[bond.atom1Id] ?: continue
            val a2 = atomMap[bond.atom2Id] ?: continue
            drawBond(
                bond = bond,
                p1 = tf.toScreen(a1.x, a1.y),
                p2 = tf.toScreen(a2.x, a2.y),
                color = bondColor,
                strokeWidth = stroke,
                doubleGap = gap,
                isAromaticBond = bond.id in aromaticBondIds
            )
        }
        molecule.aromaticRings.forEachIndexed { idx, ring ->
            val c = ringCenters.getOrNull(idx) ?: return@forEachIndexed
            val cs = tf.toScreen(c.x, c.y)
            val fa = atomMap[ring.first()] ?: return@forEachIndexed
            val fs = tf.toScreen(fa.x, fa.y)
            val r = hypot(fs.x - cs.x, fs.y - cs.y)
            if (r > 3f) {
                drawCircle(
                    color = bondColor.copy(alpha = 0.75f),
                    radius = r * 0.60f,
                    center = cs,
                    style = Stroke(width = stroke * 0.8f)
                )
            }
        }
        for (atom in molecule.atoms) {
            if (atom.element != "C") {
                val pt = tf.toScreen(atom.x, atom.y)
                drawCircle(
                    color = elementColor(atom.element, isDark, bondColor),
                    radius = 2.6.dp.toPx(),
                    center = pt
                )
            }
        }
    }
}
