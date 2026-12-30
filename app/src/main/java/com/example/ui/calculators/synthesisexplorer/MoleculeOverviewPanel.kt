package com.example.ui.calculators.synthesisexplorer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.calculators.reagentselector.formatChemicalText
import com.example.ui.theme.LocalIsDarkTheme

/**
 * Mode A — Molecule Overview panel shown by default when a molecule loads
 * or when the user taps "Overview". Surfaces detected functional groups,
 * aromatic/electronic profiles, acidic protons, and special C–H hotspots.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoleculeOverviewPanel(
    report: FullMolecularAdvisoryReport,
    selectedBundleId: String?,
    onSelectBundle: (AdvisorySiteBundle) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current

    val groupBundles = remember(report.siteBundles) {
        report.siteBundles.filter { it.isFunctionalGroup }
    }
    val michaelBundles = remember(report.siteBundles) {
        report.siteBundles.filter { it.michaelInfo != null }
    }
    val specialChBundles = remember(report.siteBundles) {
        report.siteBundles.filter { bundle ->
            val ch = bundle.chSite ?: return@filter false
            ch.type != ChReactivityType.ALIPHATIC_CH || ch.degreeLabel == "3°"
        }
    }
    val favoredEasBundles = remember(report.siteBundles) {
        report.siteBundles.filter { bundle ->
            val eas = bundle.easPosition ?: return@filter false
            eas.favoredLevel == EasFavoredLevel.MAJOR_FAVORED || eas.favoredLevel == EasFavoredLevel.SNAR_FAVORED
        }
    }
    val otherEasBundles = remember(report.siteBundles) {
        report.siteBundles.filter { bundle ->
            val eas = bundle.easPosition ?: return@filter false
            eas.favoredLevel != EasFavoredLevel.MAJOR_FAVORED && eas.favoredLevel != EasFavoredLevel.SNAR_FAVORED
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Detected Functional Groups
        item(key = "overview_functional_groups") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("overview_functional_groups_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Science,
                                contentDescription = null,
                                tint = hotspotColor(HotspotTone.FUNCTIONAL_GROUP, isDark),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "DETECTED FUNCTIONAL GROUPS (${groupBundles.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }

                    if (groupBundles.isEmpty()) {
                        Text(
                            text = "No heteroatom or π-functional groups detected — inspect C–H positions below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            groupBundles.forEach { bundle ->
                                OverviewSiteChip(
                                    label = formatChemicalText(bundle.title),
                                    dotColor = hotspotColor(HotspotTone.FUNCTIONAL_GROUP, isDark),
                                    selected = bundle.id == selectedBundleId,
                                    onClick = { onSelectBundle(bundle) },
                                    testTag = "overview_group_chip_${bundle.id}"
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Aromatic & Electronic Profile Card (when aromatic rings, enones, or dienes exist)
        val hasElectronicCard = report.aromaticRings.isNotEmpty() ||
            report.michaelAcceptors.isNotEmpty() ||
            report.conjugatedDienes.isNotEmpty()
        if (hasElectronicCard) {
            item(key = "overview_electronic_profile") {
                AromaticAndElectronicCard(
                    report = report,
                    isDark = isDark
                )
            }
        }

        // 3. Key Acidic Protons & Special C–H Sites
        val hasProtonOrCh = report.mostAcidicProton != null ||
            michaelBundles.isNotEmpty() ||
            specialChBundles.isNotEmpty() ||
            favoredEasBundles.isNotEmpty()
        if (hasProtonOrCh) {
            item(key = "overview_acidic_and_ch") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("overview_ch_sites_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bolt,
                                contentDescription = null,
                                tint = hotspotColor(HotspotTone.ACIDIC_OR_BETA, isDark),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "ACIDIC PROTONS & SPECIAL C–H SITES",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 0.6.sp
                            )
                        }

                        report.mostAcidicProton?.let { proton ->
                            val targetBundle = report.bundleForAtom(proton.atomId)
                            Surface(
                                onClick = { if (targetBundle != null) onSelectBundle(targetBundle) },
                                enabled = targetBundle != null,
                                shape = RoundedCornerShape(12.dp),
                                color = if (isDark) Color(0xFF3A2D14) else Color(0xFFFFF6E5),
                                border = BorderStroke(
                                    1.dp,
                                    if (isDark) Color(0xFF6B5220) else Color(0xFFFDE68A)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("overview_most_acidic_proton_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Most Acidic: ${formatChemicalText(proton.groupLabel)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E),
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = (if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E)).copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "est. pKa ${proton.pkaRangeLabel}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFeatureSettings = "tnum",
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = formatChemicalText(proton.explanation),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }

                        val highlightedSites = michaelBundles + specialChBundles + favoredEasBundles
                        if (highlightedSites.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                highlightedSites.forEach { bundle ->
                                    val tone = classifyBundleTone(bundle)
                                    val shortLabel = when {
                                        bundle.michaelInfo != null -> "Michael β-C (1,4)"
                                        bundle.easPosition != null -> {
                                            val pos = bundle.easPosition.positionLabel.ifBlank { "EAS" }
                                            "Ar C–H ($pos)"
                                        }
                                        bundle.chSite != null -> "${bundle.chSite.type.label} (${bundle.chSite.degreeLabel})"
                                        else -> bundle.title
                                    }
                                    OverviewSiteChip(
                                        label = formatChemicalText(shortLabel),
                                        dotColor = hotspotColor(tone, isDark),
                                        selected = bundle.id == selectedBundleId,
                                        onClick = { onSelectBundle(bundle) },
                                        testTag = "overview_ch_chip_${bundle.id}"
                                    )
                                }
                            }
                        }

                        if (otherEasBundles.isNotEmpty()) {
                            Text(
                                text = "Deactivated / Minor Ring Positions",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                otherEasBundles.take(4).forEach { bundle ->
                                    val pos = bundle.easPosition?.positionLabel?.ifBlank { "Ring" } ?: "Ring"
                                    OverviewSiteChip(
                                        label = formatChemicalText("Ar C–H ($pos)"),
                                        dotColor = hotspotColor(HotspotTone.DEACTIVATED_CH, isDark),
                                        selected = bundle.id == selectedBundleId,
                                        onClick = { onSelectBundle(bundle) },
                                        testTag = "overview_eas_other_${bundle.id}"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Polite Interactive Hint Line
        item(key = "overview_hint") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Tap any highlighted atom, ring carbon, or group chip above to inspect site-specific reactions & chemoselectivity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun AromaticAndElectronicCard(
    report: FullMolecularAdvisoryReport,
    isDark: Boolean
) {
    val easPositions = report.electronicReport.easPositions
    val firstEas = easPositions.firstOrNull()
    val favoredLabels = remember(easPositions) {
        easPositions
            .filter {
                it.favoredLevel == EasFavoredLevel.MAJOR_FAVORED ||
                    it.favoredLevel == EasFavoredLevel.SNAR_FAVORED
            }
            .map { it.positionLabel.ifBlank { it.favoredLevel.label } }
            .distinct()
    }
    val hasFcBlock = easPositions.any { it.friedelCraftsBlocked }
    val fcBlockReason = easPositions.firstOrNull { it.friedelCraftsBlocked }?.friedelCraftsBlockReason

    val emeraldBg = if (isDark) Color(0xFF143524) else Color(0xFFE7F6EC)
    val emeraldFg = if (isDark) Color(0xFF8BE2AE) else Color(0xFF166534)
    val redBg = if (isDark) Color(0xFF421C20) else Color(0xFFFEECEC)
    val redFg = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_electronic_profile_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "AROMATIC & ELECTRONIC PROFILE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.6.sp
                )
            }

            if (firstEas != null) {
                val ringLabel = report.aromaticRings.firstOrNull()?.displayName ?: "Aromatic Ring"
                Text(
                    text = "$ringLabel • ${firstEas.ringElectronicState.label}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (favoredLabels.isNotEmpty()) {
                    Text(
                        text = formatChemicalText("Favored positions: ${favoredLabels.joinToString(", ")}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (firstEas.directingSummary.isNotBlank()) {
                    Text(
                        text = formatChemicalText(firstEas.directingSummary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 17.sp
                    )
                }

                // Friedel-Crafts Eligibility Pill
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (hasFcBlock) redBg else emeraldBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = if (hasFcBlock) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = if (hasFcBlock) redFg else emeraldFg,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(15.dp)
                        )
                        Text(
                            text = if (hasFcBlock) {
                                formatChemicalText("Friedel–Crafts Blocked: ${fcBlockReason ?: "Deactivated or basic nitrogen ring"}")
                            } else {
                                "Friedel–Crafts Acylation / Alkylation: Eligible"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasFcBlock) redFg else emeraldFg,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            report.michaelAcceptors.forEach { michael ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDark) Color(0xFF282046) else Color(0xFFF3EEFF),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatChemicalText(
                            "α,β-Unsaturated ${michael.ewgLabel}: 1,2-addition vs 1,4-Michael conjugate addition reactive"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDark) Color(0xFFC4B5FD) else Color(0xFF5B21B6),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        lineHeight = 16.sp
                    )
                }
            }

            report.conjugatedDienes.forEach { diene ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatChemicalText(diene.note),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewSiteChip(
    label: String,
    dotColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            dotColor.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) dotColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
