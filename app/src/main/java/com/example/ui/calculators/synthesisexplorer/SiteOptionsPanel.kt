package com.example.ui.calculators.synthesisexplorer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.calculators.reagentselector.formatChemicalText
import com.example.ui.theme.LocalIsDarkTheme

/**
 * Mode B — Selected Site panel featuring a sticky pinned site header
 * (stays visible while scrolling recommendations), auto-resetting scroll
 * position on every site tap, chemoselectivity status banners, protecting-group
 * strategy tips, and direct links to ReagentQuickViewSheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SiteOptionsPanel(
    selectedBundle: AdvisorySiteBundle?,
    onBackToOverview: () -> Unit,
    hasLinkedReagent: (String?) -> Boolean,
    onOpenReagentInfo: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current

    if (selectedBundle == null) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
                Text(
                    text = "Tap any highlighted site on the molecule",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Inspect functional groups, aromatic EAS positions, Michael β-carbons, and real-time chemoselectivity guidance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(selectedBundle.id) {
        listState.scrollToItem(0)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Pinned Sticky Site Header (NEVER scrolls away)
        PinnedSelectedSiteHeader(
            bundle = selectedBundle,
            isDark = isDark,
            onBackToOverview = onBackToOverview
        )

        // Scrolling Reaction Options List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("site_options_lazy_list"),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedBundle.options.isEmpty()) {
                item(key = "empty_options") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No standard textbook transformations are registered for ${formatChemicalText(selectedBundle.title)}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(
                    items = selectedBundle.options,
                    key = { "${selectedBundle.id}_${it.option.id}" }
                ) { evaluation ->
                    AdvisoryReactionCard(
                        evaluation = evaluation,
                        isDark = isDark,
                        showReagentInfo = hasLinkedReagent(evaluation.linkedReagentId),
                        onOpenReagentInfo = {
                            evaluation.linkedReagentId?.let(onOpenReagentInfo)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PinnedSelectedSiteHeader(
    bundle: AdvisorySiteBundle,
    isDark: Boolean,
    onBackToOverview: () -> Unit
) {
    val tone = classifyBundleTone(bundle)
    val accentFg = hotspotColor(tone, isDark)
    val accentBg = when (tone) {
        HotspotTone.FUNCTIONAL_GROUP -> if (isDark) Color(0xFF281F44) else Color(0xFFF3EEFF)
        HotspotTone.FAVORED_CH -> if (isDark) Color(0xFF123526) else Color(0xFFE7F6EE)
        HotspotTone.ACIDIC_OR_BETA -> if (isDark) Color(0xFF3A2D14) else Color(0xFFFFF6E5)
        HotspotTone.DEACTIVATED_CH -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val subTags = buildList {
        bundle.functionalGroup?.subClass?.takeIf { it.isNotBlank() }?.let { add(it) }
        bundle.chSite?.let { ch ->
            add(ch.degreeLabel)
            add("est. pKa ${ch.estimatedPkaRange}")
        }
        bundle.easPosition?.let { eas ->
            add(eas.favoredLevel.label)
            if (eas.ringElectronicState != RingElectronicState.NEUTRAL) {
                add(eas.ringElectronicState.label)
            }
            if (eas.isStericallyCrowded) add("Crowded")
        }
        bundle.michaelInfo?.let {
            add("1,2 vs 1,4")
            add("Conjugated")
        }
    }.distinct().take(4)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accentBg,
        border = BorderStroke(1.dp, accentFg.copy(alpha = 0.30f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pinned_selected_site_header")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = formatChemicalText(bundle.title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentFg,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = onBackToOverview,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, accentFg.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_back_to_overview")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = accentFg,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Overview",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accentFg,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (subTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    subTags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accentFg.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = formatChemicalText(tag),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                    fontSize = 10.5.sp
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = accentFg,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            val detailLine = bundle.easPosition?.directingSummary
                ?: bundle.chSite?.kineticVsThermodynamicNote
                ?: bundle.chSite?.note
                ?: bundle.subtitle
            if (!detailLine.isNullOrBlank()) {
                Text(
                    text = formatChemicalText(detailLine),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvisoryReactionCard(
    evaluation: ChemoselectivityEvaluation,
    isDark: Boolean,
    showReagentInfo: Boolean,
    onOpenReagentInfo: () -> Unit
) {
    val option = evaluation.option
    val isBlocked = evaluation.finalFeasibility == FeasibilityLevel.UNFAVORABLE_BLOCKED ||
        evaluation.selectivityStatus == SelectivityStatus.BLOCKED_UNFAVORABLE
    val isCaution = !isBlocked && (
        evaluation.selectivityStatus == SelectivityStatus.CAUTION_COMPETING_GROUP ||
            evaluation.finalFeasibility == FeasibilityLevel.CONDITIONAL
        )

    val badgeStyle = when {
        isBlocked -> BadgeStyle(
            bg = if (isDark) Color(0xFF421C20) else Color(0xFFFEECEC),
            fg = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
            border = if (isDark) Color(0xFF7F1D1D) else Color(0xFFFECACA),
            text = "Unfavorable / Blocked ✕",
            icon = Icons.Outlined.Block
        )
        isCaution -> BadgeStyle(
            bg = if (isDark) Color(0xFF3A2D14) else Color(0xFFFFF6E5),
            fg = if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E),
            border = if (isDark) Color(0xFF6B5220) else Color(0xFFFDE68A),
            text = "Competing Group Warning ⚠",
            icon = Icons.Outlined.WarningAmber
        )
        else -> BadgeStyle(
            bg = if (isDark) Color(0xFF143524) else Color(0xFFE7F6EC),
            fg = if (isDark) Color(0xFF8BE2AE) else Color(0xFF166534),
            border = if (isDark) Color(0xFF286344) else Color(0xFFBBF7D0),
            text = "Chemoselective ✓",
            icon = Icons.Outlined.CheckCircle
        )
    }

    val tipBg = if (isDark) Color(0xFF19263F) else Color(0xFFEEF2FF)
    val tipFg = if (isDark) Color(0xFFA5B4FC) else Color(0xFF3730A3)
    val tipBorder = if (isDark) Color(0xFF3730A3) else Color(0xFFC7D2FE)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            width = 1.dp,
            color = if (isBlocked) {
                badgeStyle.border.copy(alpha = 0.78f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reaction_option_card_${option.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Title + Product Pill + Mechanism Tag
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = formatChemicalText(option.title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (option.productSummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = "→ ${formatChemicalText(option.productSummary)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (option.mechanismTag.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = formatChemicalText(option.mechanismTag),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // Formatted Primary Reagent & Conditions + compact alternatives
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${formatChemicalText(option.primaryReagent)}  •  ${formatChemicalText(option.conditions)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    lineHeight = 17.sp
                )
                if (option.alternativeReagents.isNotEmpty()) {
                    Text(
                        text = "Alternatives: ${option.alternativeReagents.joinToString(" • ") { formatChemicalText(it) }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 15.sp
                    )
                }
            }

            // Color-Coded Chemoselectivity Status Banner
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeStyle.bg,
                border = BorderStroke(1.dp, badgeStyle.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = badgeStyle.icon,
                        contentDescription = null,
                        tint = badgeStyle.fg,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = badgeStyle.text,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeStyle.fg
                        )
                        if (evaluation.conflicts.isNotEmpty()) {
                            evaluation.conflicts.forEach { conflict ->
                                Text(
                                    text = "• ${formatChemicalText(conflict.otherGroupName)}: ${formatChemicalText(conflict.reason)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                    lineHeight = 16.sp
                                )
                            }
                        } else if (evaluation.summaryNote.isNotBlank()) {
                            Text(
                                text = formatChemicalText(evaluation.summaryNote),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            // Protecting Group Strategy Tip Box (indigo/teal info strip)
            if (evaluation.protectingSuggestions.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tipBg,
                    border = BorderStroke(1.dp, tipBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("protecting_tip_box_${option.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lightbulb,
                            contentDescription = null,
                            tint = tipFg,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(16.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Strategy Tip",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = tipFg
                            )
                            evaluation.protectingSuggestions.forEach { tip ->
                                Text(
                                    text = formatChemicalText(
                                        "${tip.strategyTitle} (${tip.reagentLabel}) — ${tip.deprotectionNote}"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            }

            // Regio / Stereo note if provided
            if (!option.regioOrStereoNote.isNullOrBlank()) {
                Text(
                    text = "Selectivity: ${formatChemicalText(option.regioOrStereoNote)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }

            // Link to ReagentQuickViewSheet when curated Reagent DB entry exists
            if (showReagentInfo) {
                OutlinedButton(
                    onClick = onOpenReagentInfo,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_reagent_info_${option.id}")
                ) {
                    Text(
                        text = "Reagent Info",
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

private data class BadgeStyle(
    val bg: Color,
    val fg: Color,
    val border: Color,
    val text: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)
