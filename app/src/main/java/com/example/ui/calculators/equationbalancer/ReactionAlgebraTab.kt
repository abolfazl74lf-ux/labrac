package com.example.ui.calculators.equationbalancer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

private val ALGEBRA_QUICK_SYMBOLS = listOf("→", "⇌", "+", "(s)", "(l)", "(g)", "(aq)")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReactionAlgebraTab(
    algebraState: ReactionAlgebraUiState,
    viewModel: ChemicalEquationBalancerViewModel,
    onCopyText: (String, String) -> Unit,
    onExportDerivation: (ReactionExportPayload) -> Unit
) {
    val result = algebraState.result

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 36.dp)
    ) {
        // Quick Sample Presets
        item {
            Text(
                text = "SAMPLE DERIVATIONS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReactionAlgebraEngine.presets) { preset ->
                    val shortLabel = when {
                        preset.name.startsWith("Hess's Law") -> "Hess's Law: CO Formation"
                        preset.name.startsWith("Equilibrium") -> "Equilibrium K₁ × K₂"
                        else -> "2-Step Coupling"
                    }
                    FilterChip(
                        selected = algebraState.activePresetName == preset.name,
                        onClick = { viewModel.selectAlgebraPreset(preset) },
                        label = { Text(shortLabel, maxLines = 1, softWrap = false, fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        modifier = Modifier.testTag("algebra_preset_${shortLabel.lowercase().replace(" ", "_")}")
                    )
                }
            }
        }

        // Editable Reaction Steps List
        itemsIndexed(algebraState.steps, key = { _, step -> step.id }) { index, step ->
            val scaledPreview = result?.scaledSteps?.find { it.id == step.id }
            AlgebraStepCard(
                index = index,
                step = step,
                scaledPreview = scaledPreview,
                canDelete = algebraState.steps.size > 2,
                onEquationChange = { viewModel.updateAlgebraStepEquation(step.id, it) },
                onMultiplierChange = { viewModel.updateAlgebraStepMultiplier(step.id, it) },
                onToggleReverse = { viewModel.toggleAlgebraStepReverse(step.id) },
                onDeltaHChange = { viewModel.updateAlgebraStepDeltaH(step.id, it) },
                onEquilibriumKChange = { viewModel.updateAlgebraStepEquilibriumK(step.id, it) },
                onDelete = { viewModel.removeAlgebraStep(step.id) }
            )
        }

        // Add Reaction button (2..6)
        item {
            OutlinedButton(
                onClick = { viewModel.addAlgebraStep() },
                enabled = algebraState.steps.size < 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("algebra_add_step_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (algebraState.steps.size < 6) "Add Reaction (${algebraState.steps.size}/6)" else "Maximum 6 Reactions",
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Normalize Toggle
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Normalize Net Equation to Whole Numbers",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Scales fractions like ½ O₂ → O₂ and updates ΔH / K automatically",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = algebraState.normalizeToIntegers,
                        onCheckedChange = { viewModel.toggleNormalizeToIntegers(it) },
                        modifier = Modifier.testTag("algebra_normalize_switch")
                    )
                }
            }
        }

        // Result Card
        if (result != null && !result.isSuccess) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = "Error",
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = result.errorMessage ?: "Unable to combine reactions.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else if (result != null && result.isSuccess) {
            item {
                NetCombinedResultCard(
                    result = result,
                    onCopyUnicode = { onCopyText(result.netEquationUnicode, "Net Equation (Unicode)") },
                    onCopyLatex = { onCopyText(result.netEquationLatex, "Net Equation (LaTeX)") },
                    onExportPng = {
                        val payload = ReactionExportPayload(
                            title = "Net Combined Reaction",
                            reactants = result.netReactants,
                            products = result.netProducts,
                            arrow = result.arrow,
                            algebraResult = result,
                            unicodeText = result.netEquationUnicode,
                            latexText = result.netEquationLatex
                        )
                        onExportDerivation(payload)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlgebraStepCard(
    index: Int,
    step: AlgebraReactionStep,
    scaledPreview: ScaledAlgebraStep?,
    canDelete: Boolean,
    onEquationChange: (String) -> Unit,
    onMultiplierChange: (Double) -> Unit,
    onToggleReverse: () -> Unit,
    onDeltaHChange: (String) -> Unit,
    onEquilibriumKChange: (String) -> Unit,
    onDelete: () -> Unit
) {
    var showThermo by remember(step.id) {
        mutableStateOf(step.deltaHKj != null || step.equilibriumK != null)
    }
    var customMultText by remember(step.id, step.multiplier) {
        mutableStateOf(ChemicalFormatter.formatCoefficientPlain(step.multiplier, omitOne = false))
    }
    var deltaHText by remember(step.id) {
        mutableStateOf(step.deltaHKj?.toString() ?: "")
    }
    var kText by remember(step.id) {
        mutableStateOf(step.equilibriumK?.toString() ?: "")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("algebra_step_card_$index"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Badge + Reverse status + Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Eq. ${index + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (step.isReversed) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ReactionTypographyColors.endothermicContainer()
                        ) {
                            Text(
                                text = "Reversed (−)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ReactionTypographyColors.endothermicContent(),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("algebra_delete_step_$index")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Remove Equation ${index + 1}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Equation input
            OutlinedTextField(
                value = step.equationText,
                onValueChange = onEquationChange,
                placeholder = { Text("e.g. C(s) + O2(g) -> CO2(g)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("algebra_equation_input_$index"),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                shape = RoundedCornerShape(12.dp),
                singleLine = true
            )

            // Compact non-wrapping insert helper strip
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ALGEBRA_QUICK_SYMBOLS) { symbol ->
                    SuggestionChip(
                        onClick = {
                            val insertStr = when (symbol) {
                                "→" -> " -> "
                                "⇌" -> " <=> "
                                "+" -> " + "
                                else -> symbol
                            }
                            onEquationChange(step.equationText + insertStr)
                        },
                        label = { Text(symbol, maxLines = 1, softWrap = false, fontSize = 12.sp) }
                    )
                }
            }

            // Multiplier chips + Reverse toggle
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(0.5 to "×½", 1.0 to "×1", 2.0 to "×2", 3.0 to "×3").forEach { (valNum, label) ->
                    FilterChip(
                        selected = abs(step.multiplier - valNum) < 1e-4,
                        onClick = {
                            customMultText = ChemicalFormatter.formatCoefficientPlain(valNum, omitOne = false)
                            onMultiplierChange(valNum)
                        },
                        label = { Text(label, maxLines = 1, softWrap = false, fontSize = 12.sp) }
                    )
                }

                FilterChip(
                    selected = step.isReversed,
                    onClick = onToggleReverse,
                    leadingIcon = {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Reverse ⇄", maxLines = 1, softWrap = false, fontSize = 12.sp) },
                    modifier = Modifier.testTag("algebra_reverse_chip_$index")
                )
            }

            // Custom multiplier + optional ΔH / K collapsible toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customMultText,
                    onValueChange = { raw ->
                        customMultText = raw
                        val parsed = raw.trim().toDoubleOrNull()
                        if (parsed != null && parsed > 0.0) {
                            onMultiplierChange(parsed)
                        }
                    },
                    label = { Text("Custom ×") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(0.9f),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                )

                OutlinedButton(
                    onClick = { showThermo = !showThermo },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (showThermo) "Hide ΔH / K" else "ΔH / K (Optional)",
                        maxLines = 1,
                        softWrap = false,
                        fontSize = 12.sp,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (showThermo) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = showThermo) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = deltaHText,
                        onValueChange = {
                            deltaHText = it
                            onDeltaHChange(it)
                        },
                        label = { Text("ΔH (kJ/mol)") },
                        placeholder = { Text("-393.5") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                    )
                    OutlinedTextField(
                        value = kText,
                        onValueChange = {
                            kText = it
                            onEquilibriumKChange(it)
                        },
                        label = { Text("K (eq.)") },
                        placeholder = { Text("4.0") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                    )
                }
            }

            // Live miniature publication-style preview of the scaled/reversed equation
            if (scaledPreview != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "LIVE SCALED PREVIEW",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            letterSpacing = 0.6.sp
                        )
                        ChemicalEquationDisplay(
                            reactants = scaledPreview.reactants,
                            products = scaledPreview.products,
                            arrow = scaledPreview.arrow,
                            fontSize = 15.sp,
                            showPhaseIndicators = false
                        )
                        if (scaledPreview.scaledDeltaHKj != null || scaledPreview.scaledEquilibriumK != null) {
                            Text(
                                text = buildList {
                                    scaledPreview.scaledDeltaHKj?.let {
                                        add(String.format(Locale.US, "Scaled ΔH = %+.1f kJ/mol", it))
                                    }
                                    scaledPreview.scaledEquilibriumK?.let {
                                        add("Scaled K = ${formatScientificK(it)}")
                                    }
                                }.joinToString("  •  "),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NetCombinedResultCard(
    result: AlgebraReactionResult,
    onCopyUnicode: () -> Unit,
    onCopyLatex: () -> Unit,
    onExportPng: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("algebra_net_result_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NET COMBINED REACTION",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.8.sp
                )
                if (result.integerScaleFactor > 1) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "Scaled ×${result.integerScaleFactor}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Canceled Intermediates pill row with strikethrough
            if (result.canceledIntermediates.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Canceled:",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    result.canceledIntermediates.forEach { ci ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = buildSpeciesAnnotatedString(
                                    term = ci.term.copy(coefficient = ci.canceledAmount),
                                    omitUnitCoefficient = true,
                                    formulaColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    stateColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                    baseFontSize = 13.sp,
                                    strikethrough = true
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                textDecoration = TextDecoration.LineThrough
                            )
                        }
                    }
                }
            }

            // Publication-styled Net Equation box
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                ChemicalEquationDisplay(
                    reactants = result.netReactants,
                    products = result.netProducts,
                    arrow = result.arrow,
                    fontSize = 20.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }

            // ΔH_net prominence & Hess summation breakdown
            result.netDeltaHKj?.let { netDh ->
                val isExo = netDh < 0.0
                val isEndo = netDh > 0.0
                val badgeBg = when {
                    isExo -> ReactionTypographyColors.exothermicContainer()
                    isEndo -> ReactionTypographyColors.endothermicContainer()
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val badgeFg = when {
                    isExo -> ReactionTypographyColors.exothermicContent()
                    isEndo -> ReactionTypographyColors.endothermicContent()
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val badgeLabel = when {
                    isExo -> "Exothermic"
                    isEndo -> "Endothermic"
                    else -> "Athermal"
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = badgeBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(Locale.US, "ΔH_net = %+.1f kJ/mol", netDh),
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.ExtraBold,
                                color = badgeFg
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeFg.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = badgeFg.copy(alpha = 0.2f))

                        val breakdown = result.scaledSteps.mapIndexedNotNull { idx, step ->
                            step.scaledDeltaHKj?.let { dh ->
                                String.format(Locale.US, "Eq. %d: %+.1f", idx + 1, dh)
                            }
                        }.joinToString("  +  ")
                        Text(
                            text = if (result.integerScaleFactor > 1) {
                                "($breakdown) × ${result.integerScaleFactor} = ${String.format(Locale.US, "%+.1f", netDh)} kJ/mol"
                            } else {
                                "$breakdown = ${String.format(Locale.US, "%+.1f", netDh)} kJ/mol"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = badgeFg.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            // K_net display
            result.netEquilibriumK?.let { netK ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Combined Equilibrium Constant",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "K_net = ${formatScientificK(netK)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // Action row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onExportPng,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("algebra_export_png_button")
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export HD PNG", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onCopyUnicode,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onCopyLatex,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("LaTeX", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private fun formatScientificK(value: Double): String {
    if (!value.isFinite() || value == 0.0) return value.toString()
    val a = abs(value)
    return if (a >= 0.01 && a < 10000.0) {
        String.format(Locale.US, "%.4g", value)
    } else {
        String.format(Locale.US, "%.3e", value)
    }
}
