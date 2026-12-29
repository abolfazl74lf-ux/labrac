package com.example.ui.calculators.synthesisexplorer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
 * Scrollable bottom/side panel displaying the Selected Site Banner, Transform/Install
 * segmented switch, and chemoselectivity-annotated reaction option cards.
 */
@Composable
fun SiteOptionsPanel(
    selectedSite: ReactiveSite?,
    reactivityResult: SiteReactivityResult?,
    activeCategory: SiteReactionCategory,
    onCategorySelected: (SiteReactionCategory) -> Unit,
    hasLinkedReagent: (String?) -> Boolean,
    onOpenReagentInfo: (String) -> Unit,
    onApplyOption: (SiteReactionOption) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current

    if (selectedSite == null || reactivityResult == null) {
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
                    text = "Inspect functional groups, aromatic C–H positions, benzylic/α-acidic carbons, and real-time chemoselectivity warnings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val transformOptions = reactivityResult.transformOptions
    val installOptions = reactivityResult.installOptions
    val showToggle = transformOptions.isNotEmpty() && installOptions.isNotEmpty()
    val effectiveCategory = when {
        showToggle -> activeCategory
        transformOptions.isNotEmpty() -> SiteReactionCategory.TRANSFORM
        else -> SiteReactionCategory.INSTALL
    }
    val visibleOptions = if (effectiveCategory == SiteReactionCategory.TRANSFORM) {
        transformOptions
    } else {
        installOptions
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Selected Site Banner
        item(key = "selected_site_banner") {
            SelectedSiteBanner(site = selectedSite, isDark = isDark)
        }

        // Transform Group | Install at Position toggle
        if (showToggle) {
            item(key = "category_toggle") {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("site_category_segmented_row")
                ) {
                    SegmentedButton(
                        selected = effectiveCategory == SiteReactionCategory.TRANSFORM,
                        onClick = { onCategorySelected(SiteReactionCategory.TRANSFORM) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("btn_tab_transform_group")
                    ) {
                        Text(
                            text = "Transform Group (${transformOptions.size})",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    SegmentedButton(
                        selected = effectiveCategory == SiteReactionCategory.INSTALL,
                        onClick = { onCategorySelected(SiteReactionCategory.INSTALL) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("btn_tab_install_position")
                    ) {
                        Text(
                            text = "Install at Position (${installOptions.size})",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (visibleOptions.isEmpty()) {
            item(key = "empty_options") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No standard textbook transformations are registered for ${selectedSite.siteType.label}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(items = visibleOptions, key = { it.id }) { option ->
                ReactionOptionCard(
                    option = option,
                    isDark = isDark,
                    showReagentInfo = hasLinkedReagent(option.linkedReagentId),
                    onOpenReagentInfo = {
                        option.linkedReagentId?.let(onOpenReagentInfo)
                    },
                    onApply = { onApplyOption(option) }
                )
            }
        }
    }
}

@Composable
private fun SelectedSiteBanner(
    site: ReactiveSite,
    isDark: Boolean
) {
    val accentBg = when {
        !site.isChSite -> if (isDark) Color(0xFF2B1F4A) else Color(0xFFF3EEFF)
        site.easProfile?.isStronglyDeactivated == true -> if (isDark) Color(0xFF3A2D14) else Color(0xFFFFF6E5)
        site.siteType == SiteType.ALPHA_ACIDIC_CH || site.siteType == SiteType.ACTIVE_METHYLENE ->
            if (isDark) Color(0xFF3A2D14) else Color(0xFFFFF6E5)
        site.easProfile?.isFavoredPosition == false -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> if (isDark) Color(0xFF123632) else Color(0xFFE6F7F5)
    }
    val accentFg = when {
        !site.isChSite -> if (isDark) Color(0xFFC4B5FD) else Color(0xFF5B21B6)
        site.easProfile?.isStronglyDeactivated == true -> if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E)
        site.siteType == SiteType.ALPHA_ACIDIC_CH || site.siteType == SiteType.ACTIVE_METHYLENE ->
            if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E)
        site.easProfile?.isFavoredPosition == false -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> if (isDark) Color(0xFF5EEAD4) else Color(0xFF0F766E)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accentBg,
        border = BorderStroke(1.dp, accentFg.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("selected_site_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Selected: ${site.displayName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentFg,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentFg.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (site.isChSite) "C–H Site" else "Group",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            val detail = site.easProfile?.summary ?: site.subtypeDetail
            if (!detail.isNullOrBlank()) {
                Text(
                    text = formatChemicalText(detail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    lineHeight = 17.sp
                )
            }
            if (site.easProfile?.friedelCraftsBlocked == true && !site.easProfile.friedelCraftsBlockReason.isNullOrBlank()) {
                Text(
                    text = "⚠ ${formatChemicalText(site.easProfile.friedelCraftsBlockReason)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun ReactionOptionCard(
    option: SiteReactionOption,
    isDark: Boolean,
    showReagentInfo: Boolean,
    onOpenReagentInfo: () -> Unit,
    onApply: () -> Unit
) {
    val (badgeBg, badgeFg, badgeBorder, badgeText, badgeIcon) = when (option.selectivityStatus) {
        SelectivityStatus.CHEMOSELECTIVE -> BadgeStyle(
            bg = if (isDark) Color(0xFF143524) else Color(0xFFE7F6EC),
            fg = if (isDark) Color(0xFF8BE2AE) else Color(0xFF166534),
            border = if (isDark) Color(0xFF286344) else Color(0xFFBBF7D0),
            text = "Chemoselective ✓",
            icon = Icons.Outlined.CheckCircle
        )
        SelectivityStatus.CAUTION_COMPETING_GROUP -> BadgeStyle(
            bg = if (isDark) Color(0xFF3A2D14) else Color(0xFFFFF6E5),
            fg = if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E),
            border = if (isDark) Color(0xFF6B5220) else Color(0xFFFDE68A),
            text = "Competing Group Warning ⚠",
            icon = Icons.Outlined.WarningAmber
        )
        SelectivityStatus.BLOCKED_UNFAVORABLE -> BadgeStyle(
            bg = if (isDark) Color(0xFF421C20) else Color(0xFFFEECEC),
            fg = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
            border = if (isDark) Color(0xFF7F1D1D) else Color(0xFFFECACA),
            text = "Unfavorable / Blocked ✕",
            icon = Icons.Outlined.Block
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            width = 1.dp,
            color = if (option.selectivityStatus == SelectivityStatus.BLOCKED_UNFAVORABLE) {
                badgeBorder.copy(alpha = 0.75f)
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
            // Title + Product pill
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = formatChemicalText(option.title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${formatChemicalText(option.reagentLabel)}  •  ${formatChemicalText(option.conditions)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                if (option.productName.isNotBlank()) {
                    Text(
                        text = "Product: ${formatChemicalText(option.productName)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Selectivity Badge + Explanation
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeBg,
                border = BorderStroke(1.dp, badgeBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg
                        )
                        Text(
                            text = formatChemicalText(option.selectivityNote),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            // Mechanistic rationale
            if (option.explanation.isNotBlank()) {
                Text(
                    text = formatChemicalText(option.explanation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
            }

            // Action row: Reagent Info + Apply ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showReagentInfo) {
                    OutlinedButton(
                        onClick = onOpenReagentInfo,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_reagent_info_${option.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Reagent Info",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                FilledTonalButton(
                    onClick = onApply,
                    shape = RoundedCornerShape(10.dp),
                    colors = if (option.selectivityStatus == SelectivityStatus.BLOCKED_UNFAVORABLE) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_apply_option_${option.id}")
                ) {
                    Text(
                        text = "Apply",
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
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
