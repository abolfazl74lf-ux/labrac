package com.example.ui.calculators.reagentselector

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.reagents.ChemicalReagent
import com.example.data.reagents.SyntheticTransformation
import com.example.data.reagents.TransformationReagentChoice

private val OXIDATION_CATEGORY_REGEX = Regex(
    """\b(?:oxidat\w*|oxidiz\w*|oxidis\w*|oxidant\w*|epoxid\w*|ozonol\w*|dehydrogenat\w*|dihydroxylat\w*)\b"""
)

internal fun inferTransformationCategory(transformation: SyntheticTransformation): String {
    val haystack = "${transformation.title} ${transformation.description}".lowercase()
    return when {
        "sulfonation" in haystack -> "Synthesis"
        "reduc" in haystack || "hydrogenat" in haystack -> "Reduction"
        OXIDATION_CATEGORY_REGEX.containsMatchIn(haystack) -> "Oxidation"
        "coupl" in haystack || "suzuki" in haystack || "heck" in haystack ||
            "grignard" in haystack || "organolithium" in haystack || "cuprate" in haystack ||
            "wittig" in haystack || "aldol" in haystack || "diels" in haystack ||
            "alkylat" in haystack -> "C–C Coupling"
        "protect" in haystack || "deprotect" in haystack || "silyl" in haystack -> "Protection"
        "halogen" in haystack || "bromin" in haystack || "chlorin" in haystack || "iodin" in haystack -> "Halogenation"
        "acyl" in haystack || "ester" in haystack || "amid" in haystack -> "Acylation"
        "acid" in haystack || "base" in haystack || "deproton" in haystack || "e2 elimination" in haystack -> "Acid / Base"
        "substitut" in haystack || "sn1" in haystack || "sn2" in haystack -> "Substitution"
        else -> "Synthesis"
    }
}

@Composable
fun TransformationCard(
    transformation: SyntheticTransformation,
    reagentsMap: Map<String, ChemicalReagent>,
    allReagents: List<ChemicalReagent> = emptyList(),
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenReagent: (ChemicalReagent) -> Unit = {},
    onAddToNotebook: () -> Unit = {},
    onExportScheme: (ReactionSchemeSpec) -> Unit = {}
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "TransformationExpandRotation"
    )
    val categoryLabel = remember(transformation.id, transformation.title) {
        inferTransformationCategory(transformation)
    }
    val formattedTitle = remember(transformation.title) {
        formatChemicalText(transformation.title)
    }
    val formattedSource = remember(transformation.sourceFunctionalGroup) {
        formatChemicalText(transformation.sourceFunctionalGroup)
    }
    val formattedTarget = remember(transformation.targetFunctionalGroup) {
        formatChemicalText(transformation.targetFunctionalGroup)
    }
    val formattedDescription = remember(transformation.description) {
        formatChemicalText(transformation.description)
    }

    val firstChoices = remember(transformation.recommendedReagents) {
        transformation.recommendedReagents.filter { it.isFirstChoice }
    }
    val alternatives = remember(transformation.recommendedReagents) {
        transformation.recommendedReagents.filterNot { it.isFirstChoice }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable { onToggleExpand() }
            .testTag("transformation_card_${transformation.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (expanded) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header row: Category badge + Title + Expand chevron
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = categoryLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = formattedTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = formattedSource,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "transforms to",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = formattedTarget,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
                IconButton(onClick = onToggleExpand) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(rotation)
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Live offline ChemDraw-style reaction scheme canvas
                    val schemeSpec = remember(transformation.id, reagentsMap) {
                        TransformationSchemeMapper.resolveScheme(transformation, reagentsMap)
                    }
                    OrganicSchemeBox(
                        spec = schemeSpec,
                        title = transformation.title,
                        onExportScheme = { onExportScheme(schemeSpec) }
                    )

                    Text(
                        text = formattedDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )

                    if (firstChoices.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "1ST CHOICE REAGENTS",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 0.6.sp
                            )
                            firstChoices.forEach { choice ->
                                val reagent = reagentsMap[choice.reagentId]
                                    ?: ReagentLinker.findMatchingReagent(choice.reagentId, allReagents)
                                if (reagent != null) {
                                    RecommendedReagentSubCard(
                                        choice = choice,
                                        reagent = reagent,
                                        onClick = { onOpenReagent(reagent) }
                                    )
                                }
                            }
                        }
                    }

                    if (alternatives.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "ALTERNATIVES",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 0.6.sp
                            )
                            alternatives.forEach { choice ->
                                val reagent = reagentsMap[choice.reagentId]
                                    ?: ReagentLinker.findMatchingReagent(choice.reagentId, allReagents)
                                if (reagent != null) {
                                    RecommendedReagentSubCard(
                                        choice = choice,
                                        reagent = reagent,
                                        onClick = { onOpenReagent(reagent) }
                                    )
                                }
                            }
                        }
                    }

                    // Direct Add to Lab Notebook action
                    OutlinedButton(
                        onClick = onAddToNotebook,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_tx_add_notebook_${transformation.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add to Lab Notebook",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RecommendedReagentSubCard(
    choice: TransformationReagentChoice,
    reagent: ChemicalReagent,
    onClick: (() -> Unit)? = null
) {
    val isFirst = choice.isFirstChoice
    val formattedFormula = remember(reagent.formula) { formatChemicalText(reagent.formula) }
    val formattedName = remember(reagent.name) { formatChemicalText(reagent.name) }
    val formattedConditions = remember(choice.recommendedConditions) { formatChemicalText(choice.recommendedConditions) }
    val formattedNotes = remember(choice.selectivityNotes) { formatChemicalText(choice.selectivityNotes) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isFirst) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isFirst) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable { onClick() } else it }
            .testTag("tx_reagent_link_${reagent.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = formattedName,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formattedFormula,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Surface(
                    color = if (isFirst) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = if (isFirst) Icons.Outlined.Star else Icons.Outlined.Science,
                            contentDescription = null,
                            tint = if (isFirst) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (isFirst) "1st Choice" else "Alternative",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isFirst) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (formattedConditions.isNotBlank()) {
                Text(
                    text = "Conditions: $formattedConditions",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 17.sp
                )
            }
            if (formattedNotes.isNotBlank()) {
                Text(
                    text = "Selectivity: $formattedNotes",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
            }
            if (onClick != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "View Reagent ↗",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
