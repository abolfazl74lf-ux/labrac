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

private enum class HotspotTone {
    FUNCTIONAL_GROUP,
    ACTIVATED_CH,
    ACIDIC_OR_DEACTIVATED_CH,
    DISFAVORED_CH
}

private fun classifyHotspotTone(site: ReactiveSite): HotspotTone = when {
    !site.isChSite -> HotspotTone.FUNCTIONAL_GROUP
    site.siteType == SiteType.BENZYLIC_CH || site.siteType == SiteType.ALLYLIC_CH -> HotspotTone.ACTIVATED_CH
    site.siteType == SiteType.ALPHA_ACIDIC_CH || site.siteType == SiteType.ACTIVE_METHYLENE -> HotspotTone.ACIDIC_OR_DEACTIVATED_CH
    site.siteType == SiteType.AROMATIC_CH -> {
        val eas = site.easProfile
        when {
            eas == null -> HotspotTone.ACTIVATED_CH
            !eas.isFavoredPosition -> HotspotTone.DISFAVORED_CH
            eas.isActivated -> HotspotTone.ACTIVATED_CH
            else -> HotspotTone.ACIDIC_OR_DEACTIVATED_CH
        }
    }
    else -> HotspotTone.DISFAVORED_CH
}

private fun hotspotColor(tone: HotspotTone, isDark: Boolean): Color = when (tone) {
    HotspotTone.FUNCTIONAL_GROUP -> if (isDark) Color(0xFFA78BFA) else Color(0xFF7C3AED)
    HotspotTone.ACTIVATED_CH -> if (isDark) Color(0xFF2DD4BF) else Color(0xFF0D9488)
    HotspotTone.ACIDIC_OR_DEACTIVATED_CH -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    HotspotTone.DISFAVORED_CH -> if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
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

    // Show explicit carbon labels only when explicitly flagged, charged, or completely isolated
    val isIsolated = (props?.degree ?: 0) == 0
    return if (atom.showExplicitCarbon || atom.formalCharge != 0 || isIsolated) {
        val text = "C$sub$chargeSuffix"
        text to true
    } else {
        "" to false
    }
}

private fun hitTestSite(
    worldTap: Offset,
    molecule: SynthesisMolecule,
    sites: List<ReactiveSite>,
    worldHitRadius: Float
): ReactiveSite? {
    val atomMap = molecule.atoms.associateBy { it.id }

    // 1. Prefer functional group primary atoms or exact group atom hits
    var bestFg: Pair<ReactiveSite, Float>? = null
    for (site in sites.filter { !it.isChSite }) {
        val primary = atomMap[site.primaryAtomId]
        val dPrimary = primary?.let { hypot(worldTap.x - it.x, worldTap.y - it.y) } ?: Float.POSITIVE_INFINITY
        var bestDist = dPrimary

        // Check multiple bond midpoints (alkene C=C, alkyne C≡C, carbonyl C=O, nitrile C≡N)
        for (bondId in site.bondIds) {
            val bond = molecule.bonds.firstOrNull { it.id == bondId } ?: continue
            val a1 = atomMap[bond.atom1Id] ?: continue
            val a2 = atomMap[bond.atom2Id] ?: continue
            val midX = (a1.x + a2.x) / 2f
            val midY = (a1.y + a2.y) / 2f
            val dMid = hypot(worldTap.x - midX, worldTap.y - midY)
            if (dMid < bestDist) bestDist = dMid
        }

        // For non-C heteroatoms belonging to the FG (like O in -OH, =O in C=O, Br in Ar-Br)
        for (aId in site.atomIds) {
            val a = atomMap[aId] ?: continue
            if (a.element != "C" || site.atomIds.size == 1) {
                val d = hypot(worldTap.x - a.x, worldTap.y - a.y)
                if (d < bestDist) bestDist = d
            }
        }

        if (bestDist <= worldHitRadius && (bestFg == null || bestDist < bestFg!!.second)) {
            bestFg = site to bestDist
        }
    }

    // 2. Check C–H positions (aromatic, benzylic, allylic, α-acidic, aliphatic)
    var bestCh: Pair<ReactiveSite, Float>? = null
    for (site in sites.filter { it.isChSite }) {
        val atom = atomMap[site.primaryAtomId] ?: continue
        val d = hypot(worldTap.x - atom.x, worldTap.y - atom.y)
        if (d <= worldHitRadius && (bestCh == null || d < bestCh!!.second)) {
            bestCh = site to d
        }
    }

    // If user tapped directly on a carbon belonging to a carbonyl/alkene vs an explicit heteroatom,
    // pick the closest hit, slightly favoring heteroatom functional groups when distances tie.
    return when {
        bestFg != null && bestCh != null -> {
            if (bestFg!!.second <= bestCh!!.second + worldHitRadius * 0.22f) bestFg!!.first else bestCh!!.first
        }
        bestFg != null -> bestFg!!.first
        else -> bestCh?.first
    }
}

@Composable
fun InteractiveSynthesisCanvas(
    molecule: SynthesisMolecule,
    sites: List<ReactiveSite>,
    selectedSite: ReactiveSite?,
    showHotspots: Boolean,
    onToggleHotspots: () -> Unit,
    onSiteSelected: (ReactiveSite) -> Unit,
    highlightedAtomIds: Set<Int> = emptySet(),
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

    // Reset zoom/pan when a brand-new molecule title/atom count loads
    val moleculeKey = remember(molecule.title, molecule.atoms.size, molecule.bonds.size) {
        "${molecule.title}_${molecule.atoms.size}_${molecule.bonds.size}"
    }
    LaunchedEffect(moleculeKey) {
        userZoom = 1f
        userPan = Offset.Zero
    }

    val bounds = remember(molecule) { computeBounds(molecule) }
    val paddingPx = with(density) { 44.dp.toPx() }
    val touchRadiusPx = with(density) { 28.dp.toPx() }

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
    val currentSites by rememberUpdatedState(sites)
    val currentOnSiteSelected by rememberUpdatedState(onSiteSelected)
    val currentBounds by rememberUpdatedState(bounds)

    // Pre-computed ring centers for crisp aromatic inner circle & inward double bonds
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
                            val hit = hitTestSite(worldTap, currentMolecule, currentSites, worldRadius)
                            if (hit != null) {
                                currentOnSiteSelected(hit)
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
                    gridColor = borderColor.copy(alpha = if (isDark) 0.22f else 0.35f),
                    spacingPx = 28.dp.toPx()
                )

                // 1. Reactive Hotspot Halos (behind bonds/labels so structure stays crystal clear)
                if (showHotspots) {
                    for (site in sites) {
                        val isSelected = selectedSite?.id == site.id
                        val tone = classifyHotspotTone(site)
                        val color = hotspotColor(tone, isDark)
                        val baseAlpha = when {
                            isSelected -> 0.30f
                            tone == HotspotTone.DISFAVORED_CH -> 0.08f
                            else -> 0.16f
                        }
                        val ringAlpha = when {
                            isSelected -> 0.92f
                            tone == HotspotTone.DISFAVORED_CH -> 0.36f
                            else -> 0.68f
                        }

                        // Draw halo on primary atom or midpoint of multiple bond sites
                        val centerWorld = if (!site.isChSite && site.siteType in setOf(SiteType.ALKENE, SiteType.ALKYNE)) {
                            val bond = molecule.bonds.firstOrNull { it.id in site.bondIds }
                            val a1 = bond?.let { atomMap[it.atom1Id] }
                            val a2 = bond?.let { atomMap[it.atom2Id] }
                            if (a1 != null && a2 != null) {
                                Offset((a1.x + a2.x) / 2f, (a1.y + a2.y) / 2f)
                            } else {
                                atomMap[site.primaryAtomId]?.let { Offset(it.x, it.y) }
                            }
                        } else {
                            atomMap[site.primaryAtomId]?.let { Offset(it.x, it.y) }
                        }

                        if (centerWorld != null) {
                            val pt = tf.toScreen(centerWorld.x, centerWorld.y)
                            val radiusPx = when {
                                isSelected -> (23.dp.toPx() + pulseFraction * 4.dp.toPx())
                                !site.isChSite -> 19.dp.toPx()
                                tone == HotspotTone.DISFAVORED_CH -> 12.dp.toPx()
                                else -> 15.dp.toPx()
                            }
                            drawCircle(
                                color = color.copy(alpha = baseAlpha),
                                radius = radiusPx,
                                center = pt
                            )
                            drawCircle(
                                color = color.copy(alpha = ringAlpha),
                                radius = radiusPx,
                                center = pt,
                                style = Stroke(
                                    width = if (isSelected) 2.6.dp.toPx() else 1.4.dp.toPx()
                                )
                            )
                        }
                    }
                } else if (selectedSite != null) {
                    // Always highlight the selected site even when hotspots overlay is toggled off
                    val atom = atomMap[selectedSite.primaryAtomId]
                    if (atom != null) {
                        val pt = tf.toScreen(atom.x, atom.y)
                        val color = hotspotColor(classifyHotspotTone(selectedSite), isDark)
                        drawCircle(
                            color = color.copy(alpha = 0.24f),
                            radius = 23.dp.toPx() + pulseFraction * 4.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = color.copy(alpha = 0.92f),
                            radius = 23.dp.toPx() + pulseFraction * 4.dp.toPx(),
                            center = pt,
                            style = Stroke(width = 2.6.dp.toPx())
                        )
                    }
                }

                // 1b. Brief highlight glow on newly added or mutated atoms after Apply
                if (highlightedAtomIds.isNotEmpty()) {
                    val modColor = if (isDark) Color(0xFF34D399) else Color(0xFF059669)
                    for (atomId in highlightedAtomIds) {
                        val modAtom = atomMap[atomId] ?: continue
                        val pt = tf.toScreen(modAtom.x, modAtom.y)
                        val r = 24.dp.toPx() + pulseFraction * 5.dp.toPx()
                        drawCircle(
                            color = modColor.copy(alpha = 0.28f),
                            radius = r,
                            center = pt
                        )
                        drawCircle(
                            color = modColor.copy(alpha = 0.90f),
                            radius = r,
                            center = pt,
                            style = Stroke(width = 2.4.dp.toPx())
                        )
                    }
                }

                // 2. Highlight bond(s) of selected functional group site
                if (selectedSite != null && selectedSite.bondIds.isNotEmpty()) {
                    val accent = hotspotColor(classifyHotspotTone(selectedSite), isDark)
                    for (bId in selectedSite.bondIds) {
                        val bond = molecule.bonds.firstOrNull { it.id == bId } ?: continue
                        val a1 = atomMap[bond.atom1Id] ?: continue
                        val a2 = atomMap[bond.atom2Id] ?: continue
                        drawLine(
                            color = accent.copy(alpha = 0.36f),
                            start = tf.toScreen(a1.x, a1.y),
                            end = tf.toScreen(a2.x, a2.y),
                            strokeWidth = 9.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // 3. Draw Covalent Bonds (single, double, triple, aromatic, wedge)
                val bondStroke = (2.1.dp.toPx() * tf.scale.coerceIn(0.85f, 1.3f)).coerceIn(1.6.dp.toPx(), 3.dp.toPx())
                val doubleGap = (5.4.dp.toPx() * tf.scale.coerceIn(0.8f, 1.25f)).coerceIn(4.dp.toPx(), 8.dp.toPx())
                val aromaticBondIds = rememberAromaticBondIds(molecule)

                for (bond in molecule.bonds) {
                    val a1 = atomMap[bond.atom1Id] ?: continue
                    val a2 = atomMap[bond.atom2Id] ?: continue
                    val p1 = tf.toScreen(a1.x, a1.y)
                    val p2 = tf.toScreen(a2.x, a2.y)
                    val isAromaticBond = bond.id in aromaticBondIds

                    drawBond(
                        bond = bond,
                        p1 = p1,
                        p2 = p2,
                        color = bondColor,
                        strokeWidth = bondStroke,
                        doubleGap = doubleGap,
                        isAromaticBond = isAromaticBond
                    )
                }

                // 4. Crisp inner circle inside 6-membered aromatic rings (ChemDraw style)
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

                // 5. Heteroatom & explicit labels with clean halo clearing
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
                    val bgRadius = max(textWidth * 0.56f, textSizePx * 0.62f)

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

            // Corner Overlay Controls: Show Hotspots Toggle (Top-Left)
            Surface(
                onClick = onToggleHotspots,
                shape = RoundedCornerShape(20.dp),
                color = if (showHotspots) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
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
                        text = if (showHotspots) "Show Hotspots" else "Hotspots Off",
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
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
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

            // Subtle Hotspot Legend Strip (Bottom-Left)
            if (showHotspots) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LegendDot(color = hotspotColor(HotspotTone.FUNCTIONAL_GROUP, isDark), label = "FG")
                        LegendDot(color = hotspotColor(HotspotTone.ACTIVATED_CH, isDark), label = "Active C–H")
                        LegendDot(color = hotspotColor(HotspotTone.ACIDIC_OR_DEACTIVATED_CH, isDark), label = "α / Deact.")
                    }
                }
            }

            // Tap prompt when nothing is selected yet
            if (selectedSite == null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Tap a ring or group",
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
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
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

    // Aromatic rings use a crisp hexagon skeleton + inner circle (avoid cluttered alternating double lines)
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
