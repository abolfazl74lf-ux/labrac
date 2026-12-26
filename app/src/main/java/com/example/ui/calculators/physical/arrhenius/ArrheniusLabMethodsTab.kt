package com.example.ui.calculators.physical.arrhenius

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class LabMethodItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val bestFor: String,
    val observable: String,
    val keySteps: List<String>,
    val actionLabel: String? = null,
    val actionKind: LabMethodAction? = null
)

private enum class LabMethodAction {
    TRY_UV_VIS,
    TRY_CLOCK,
    OPEN_KISSINGER
}

@Composable
fun ArrheniusLabMethodsTab(
    onTryUvVisSample: () -> Unit,
    onTryClockSample: () -> Unit,
    onOpenKissinger: () -> Unit
) {
    val methods = remember {
        listOf(
            LabMethodItem(
                id = "uv_vis",
                title = "Thermostatted UV-Vis Spectrophotometry",
                subtitle = "Initial absorbance slope (ΔA/Δt) or pseudo-1st-order decay",
                icon = Icons.Outlined.Visibility,
                bestFor = "Chromophores, photocatalysis & enzyme assays",
                observable = "Slope ΔA/Δt (proxy r₀) or fitted k from ln(A − A∞)",
                keySteps = listOf(
                    "Equilibrate cuvette & reagent stocks at target T (±0.2 °C) before mixing.",
                    "Record initial linear region (<10% conversion) to extract ΔA/Δt.",
                    "Use Initial Rate (r₀) proxy mode directly in Tab 1—slope gives exact Ea."
                ),
                actionLabel = "Try UV-Vis Slope Sample",
                actionKind = LabMethodAction.TRY_UV_VIS
            ),
            LabMethodItem(
                id = "clock",
                title = "Clock Reactions & Fixed-Conversion Time (1/t)",
                subtitle = "Time to reach color change, turbidity, or threshold",
                icon = Icons.Outlined.Timer,
                bestFor = "Iodine clock, Landolt, cross-linking & gelation screening",
                observable = "Reciprocal elapsed time 1/t (or 1/t₁/₂)",
                keySteps = listOf(
                    "Keep identical reagent concentrations at every temperature run.",
                    "Start stopwatch immediately on mixing; stop at a sharp visual/optical endpoint.",
                    "Enter raw time t in Time / t½ (1/t) mode—ln(1/t) yields exact Ea."
                ),
                actionLabel = "Try 1/t Clock Sample",
                actionKind = LabMethodAction.TRY_CLOCK
            ),
            LabMethodItem(
                id = "conductometry",
                title = "Conductometry / pH-Stat / Gas Evolution",
                subtitle = "Track ionic release, titrant uptake, or gas volume over time",
                icon = Icons.Outlined.Speed,
                bestFor = "Ester saponification, solvolysis, CO₂ / H₂ gas evolution",
                observable = "d(κ)/dt, d(V_titrant)/dt, or d(V_gas)/dt",
                keySteps = listOf(
                    "Use a jacketed vessel with magnetic stirring and temperature compensation.",
                    "Correct gas evolution volumes for vapor pressure & ambient temperature.",
                    "Fit integrated rate law per T, or plug initial slopes into r₀ mode."
                )
            ),
            LabMethodItem(
                id = "aliquot",
                title = "Aliquot Quenching & Chromatography (HPLC / GC / NMR)",
                subtitle = "Withdraw & quench samples at fixed intervals for slow reactions",
                icon = Icons.Outlined.Science,
                bestFor = "Slow organic synthesis, multi-step pathways & non-UV species",
                observable = "Peak area ratio vs. internal standard → k per temperature",
                keySteps = listOf(
                    "Include an inert internal standard to normalize injection/evaporation drift.",
                    "Quench aliquots rapidly (ice bath, dilution, or base/acid) at timed points.",
                    "Extract k at each T from your Rate Laws fit, then enter in Rate Constant (k) mode."
                )
            ),
            LabMethodItem(
                id = "kissinger",
                title = "Thermal Analysis — DSC / TGA (Kissinger Method)",
                subtitle = "Non-isothermal peak shift Tp across heating rates β",
                icon = Icons.Outlined.LocalFireDepartment,
                bestFor = "Solid-state decomposition, polymer curing & crystallization",
                observable = "Exotherm/DTG peak temperature Tp at β = 2, 5, 10, 20 °C/min",
                keySteps = listOf(
                    "Run identical sample masses (2–10 mg) in matched crucibles under dry purge gas.",
                    "Record peak temperature Tp at 3–5 constant heating rates (β).",
                    "Plot ln(β / Tp²) vs 1/Tp to extract non-isothermal Ea directly."
                ),
                actionLabel = "Open Kissinger Tool →",
                actionKind = LabMethodAction.OPEN_KISSINGER
            )
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Practical ways to measure Ea at the bench—tap any card for protocol highlights.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 2.dp)
        )

        methods.forEachIndexed { index, method ->
            ExpandableLabMethodCard(
                method = method,
                initiallyExpanded = index == 0,
                onActionClick = {
                    when (method.actionKind) {
                        LabMethodAction.TRY_UV_VIS -> onTryUvVisSample()
                        LabMethodAction.TRY_CLOCK -> onTryClockSample()
                        LabMethodAction.OPEN_KISSINGER -> onOpenKissinger()
                        null -> Unit
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        BestPracticesChecklistCard()
    }
}

@Composable
private fun ExpandableLabMethodCard(
    method: LabMethodItem,
    initiallyExpanded: Boolean,
    onActionClick: () -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .testTag("lab_method_card_${method.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = method.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = method.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = method.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    Text(
                        text = "Best for: ${method.bestFor}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Observable: ${method.observable}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        method.keySteps.forEachIndexed { idx, step ->
                            Text(
                                text = "${idx + 1}. $step",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (method.actionLabel != null && method.actionKind != null) {
                        FilledTonalButton(
                            onClick = onActionClick,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .testTag("lab_method_action_${method.id}")
                        ) {
                            Text(method.actionLabel)
                            if (method.actionKind != LabMethodAction.OPEN_KISSINGER) {
                                Spacer(modifier = Modifier.size(6.dp))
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
        }
    }
}

@Composable
private fun BestPracticesChecklistCard() {
    val tips = listOf(
        "Use at least 4–5 temperatures spanning 30–50 °C (narrow windows inflate Ea error).",
        "Control bath or cuvette temperature within ±0.2 °C and equilibrate reagents before mixing.",
        "Watch for plot curvature—it signals a mechanism change, enzyme denaturation, or diffusion limit.",
        "Stay 10–15 °C below the solvent boiling point to prevent evaporation & concentration drift."
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("arrhenius_best_practices_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Experimental Best-Practices Checklist",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            tips.forEach { tip ->
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp)
                    )
                    Text(
                        text = tip,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                    )
                }
            }
        }
    }
}
