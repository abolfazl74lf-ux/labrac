package com.example.ui.calculators.reagentselector

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.reagents.ChemicalReagent
import com.example.data.reagents.ReagentCategory
import com.example.ui.theme.LocalIsDarkTheme

/**
 * Full-height Material 3 ModalBottomSheet comparing 2–3 selected ChemicalReagents side-by-side
 * with aligned rows, green/amber chemoselectivity chips, highlighted safety warning cells,
 * and a Share Comparison text export action.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CompareReagentsSheet(
    reagents: List<ChemicalReagent>,
    categoryLabel: (ReagentCategory) -> String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val horizontalScroll = rememberScrollState()
    val colWidth: Dp = if (reagents.size <= 2) 172.dp else 166.dp

    val greenBg = if (isDark) Color(0xFF143524) else Color(0xFFE7F6EC)
    val greenFg = if (isDark) Color(0xFF8BE2AE) else Color(0xFF1B5E3A)
    val greenBorder = if (isDark) Color(0xFF286344) else Color(0xFFB7E1C4)

    val amberBg = if (isDark) Color(0xFF3A2D14) else Color(0xFFFFF6E5)
    val amberFg = if (isDark) Color(0xFFF6CB7B) else Color(0xFF7A4F01)
    val amberBorder = if (isDark) Color(0xFF6B5220) else Color(0xFFEFD6A3)

    val compatList = remember(reagents) {
        reagents.map { ChemicalTextFormatter.splitGroupChips(it.compatibleTargetGroups) }
    }
    val unreactList = remember(reagents) {
        reagents.map { ChemicalTextFormatter.splitGroupChips(it.unreactiveGroups) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            // Top bar with Title, Share Comparison, Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Compare Reagents",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${reagents.size} selected • scroll sideways for full matrix",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = {
                        val shareText = ReagentNoteFormatter.formatComparisonShareText(reagents, categoryLabel)
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            putExtra(Intent.EXTRA_TEXT, shareText)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Reagent Comparison"))
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_share_comparison")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.width(2.dp))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("btn_close_comparison")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close comparison")
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(top = 8.dp)
            )

            // Scrollable Comparison Matrix
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(horizontalScroll)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Row: Name & Formula
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(IntrinsicSize.Max)
                ) {
                    reagents.forEach { reagent ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .width(colWidth)
                                .fillMaxHeight()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = formatChemicalText(reagent.formula),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = formatChemicalText(reagent.name),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    lineHeight = 16.sp
                                )
                                if (!reagent.commonName.isNullOrBlank()) {
                                    Text(
                                        text = formatChemicalText(reagent.commonName),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Category / Role
                ComparisonSectionHeader("CATEGORY / ROLE")
                ComparisonRow(reagents.size, colWidth) { idx ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = categoryLabel(reagents[idx].category),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Mechanism & Active Species
                ComparisonSectionHeader("MECHANISM & ACTIVE SPECIES")
                ComparisonRow(reagents.size, colWidth) { idx ->
                    val r = reagents[idx]
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Active: ${formatChemicalText(r.activeSpecies)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = formatChemicalText(r.reactionMechanism),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 17.sp
                        )
                    }
                }

                // Benchtop Conditions (Solvent / Temp)
                ComparisonSectionHeader("BENCHTOP CONDITIONS (SOLVENT / TEMP)")
                ComparisonRow(reagents.size, colWidth) { idx ->
                    val r = reagents[idx]
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (r.recommendedSolvents.isNotEmpty()) {
                            Text(
                                text = "Solvents: ${r.recommendedSolvents.joinToString(", ") { formatChemicalText(it) }}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (r.labConditions.isNotEmpty()) {
                            r.labConditions.forEach { cond ->
                                Text(
                                    text = "• ${formatChemicalText(cond)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 16.sp
                                )
                            }
                        } else {
                            Text(
                                text = "—",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Reacts With (Compatible Groups)
                ComparisonSectionHeader(
                    text = "REACTS WITH (COMPATIBLE GROUPS)",
                    tint = greenFg,
                    icon = {
                        Icon(
                            Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = greenFg,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
                ComparisonRow(reagents.size, colWidth) { idx ->
                    val chips = compatList[idx]
                    if (chips.isEmpty()) {
                        Text("—", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            chips.forEach { group ->
                                Surface(
                                    color = greenBg,
                                    shape = RoundedCornerShape(7.dp),
                                    border = BorderStroke(1.dp, greenBorder)
                                ) {
                                    Text(
                                        text = group,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        color = greenFg,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Selective Against (Unreactive Groups)
                ComparisonSectionHeader(
                    text = "SELECTIVE AGAINST (UNREACTIVE)",
                    tint = amberFg,
                    icon = {
                        Icon(
                            Icons.Outlined.DoNotDisturbOn,
                            contentDescription = null,
                            tint = amberFg,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
                ComparisonRow(reagents.size, colWidth) { idx ->
                    val chips = unreactList[idx]
                    if (chips.isEmpty()) {
                        Text("—", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            chips.forEach { group ->
                                Surface(
                                    color = amberBg,
                                    shape = RoundedCornerShape(7.dp),
                                    border = BorderStroke(1.dp, amberBorder)
                                ) {
                                    Text(
                                        text = group,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        color = amberFg,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Safety Warnings
                ComparisonSectionHeader(
                    text = "SAFETY WARNINGS",
                    tint = MaterialTheme.colorScheme.error,
                    icon = {
                        Icon(
                            Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(IntrinsicSize.Max)
                ) {
                    reagents.forEach { r ->
                        val hasHazards = r.safetyHazards.isNotEmpty()
                        Surface(
                            color = if (hasHazards) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = if (isDark) 0.45f else 0.7f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (hasHazards) MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .width(colWidth)
                                .fillMaxHeight()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (hasHazards) {
                                    r.safetyHazards.forEach { hazard ->
                                        Text(
                                            text = "• ${formatChemicalText(hazard)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            lineHeight = 16.sp
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Standard laboratory PPE",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonSectionHeader(
    text: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    icon: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 4.dp)
    ) {
        icon?.invoke()
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = tint,
            letterSpacing = 0.6.sp
        )
    }
}

@Composable
private fun ComparisonRow(
    count: Int,
    colWidth: Dp,
    content: @Composable (Int) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.height(IntrinsicSize.Max)
    ) {
        repeat(count) { idx ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier
                    .width(colWidth)
                    .fillMaxHeight()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    content(idx)
                }
            }
        }
    }
}
