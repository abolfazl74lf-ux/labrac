package com.example.ui.calculators.pka

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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

private val AccentCyanRef = Color(0xFF06B6D4)

/** Structured explanation item rendered with clean proportional typography and formula pills. */
private data class FormulaBreakdownContent(
    val summary: String,
    val equations: List<String>,
    val note: String
)

/** Clean scientific sections displayed inside ToolScienceSheet ("Science Behind pKa Determination"). */
val PKA_SCIENCE_SECTIONS: List<Pair<String, String>> = listOf(
    "Potentiometry & Exact Charge Balance" to
        "Weak acids satisfy HA ⇌ H⁺ + A⁻ with electroneutrality [H⁺] = [A⁻] + [OH⁻], giving [A⁻] = [H⁺] − Kw/[H⁺]. " +
        "Weak bases satisfy B + H₂O ⇌ BH⁺ + OH⁻ with [BH⁺] = [OH⁻] − [H⁺] and conjugate pKₐ = pKw − pKb. " +
        "At the titration half-equivalence point (Veq/2), [HA] = [A⁻] so pKₐ = pH.",
    "UV-Vis Spectrophotometry" to
        "When protonated (HA) and deprotonated (A⁻) species have distinct molar absorptivities, " +
        "pKₐ = pH − log₁₀[(A − A(HA)) / (A(A⁻) − A)]. The equation holds whether A(HA) < A(A⁻) or A(HA) > A(A⁻).",
    "Conductometry (Ostwald's Dilution Law)" to
        "From a conductivity meter reading κ, molar conductivity is Λₘ = (1000 · κS/cm) / Cmol/L. " +
        "The degree of dissociation α = Λₘ / Λ₀ yields Kₐ = Cα² / (1 − α) and pKₐ = −log₁₀(Kₐ).",
    "Thermodynamics & Literature Basis" to
        "Standard Gibbs free energy relates directly to acid dissociation via ΔG° = ΔH° − T·ΔS° = −RT ln(Kₐ) = 2.302585 · R · T · pKₐ. " +
        "Water autoionization pKw(T) is anchored at 14.00 (25.0 °C). Key references: Albert & Serjeant (1984); Robinson & Stokes (2002); IUPAC Compendium of Chemical Terminology."
)

@Composable
fun CollapsibleExplanationCard(
    isExpanded: Boolean,
    onToggle: () -> Unit,
    method: PKaMethod,
    subMode: PotentiometricSubMode,
    electrolyteType: ElectrolyteType = ElectrolyteType.WEAK_ACID,
    conductInputMode: ConductivityInputMode = ConductivityInputMode.MOLAR,
    thermoInputMode: ThermoInputMode = ThermoInputMode.DIRECT_DG
) {
    val content = buildExplanationContent(
        method = method,
        subMode = subMode,
        electrolyteType = electrolyteType,
        conductInputMode = conductInputMode,
        thermoInputMode = thermoInputMode
    )

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pka_explanation_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onToggle() }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MenuBook,
                        contentDescription = null,
                        tint = AccentCyanRef,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Explanation & Formula Breakdown",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse explanation" else "Expand explanation",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                    Text(
                        text = content.summary,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        content.equations.forEach { eq ->
                            FormulaPill(equation = eq)
                        }
                    }

                    Text(
                        text = content.note,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FormulaPill(equation: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, AccentCyanRef.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = equation,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                lineHeight = 20.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

private fun buildExplanationContent(
    method: PKaMethod,
    subMode: PotentiometricSubMode,
    electrolyteType: ElectrolyteType,
    conductInputMode: ConductivityInputMode,
    thermoInputMode: ThermoInputMode
): FormulaBreakdownContent = when (method) {
    PKaMethod.POTENTIOMETRIC -> {
        if (subMode == PotentiometricSubMode.DIRECT_EQUILIBRIUM) {
            if (electrolyteType == ElectrolyteType.WEAK_ACID) {
                FormulaBreakdownContent(
                    summary = "Weak acid dissociation HA(aq) ⇌ H⁺(aq) + A⁻(aq) with exact water autoionization charge balance so dilute solutions (C₀ < 10⁻⁴ M) remain accurate.",
                    equations = listOf(
                        "[H⁺] = 10⁻ᵖᴴ   ·   [A⁻] = [H⁺] − Kw / [H⁺]",
                        "Kₐ = [H⁺][A⁻] / (C₀ − [A⁻])",
                        "pKₐ = −log₁₀(Kₐ)   ·   α = ([A⁻] / C₀) × 100%"
                    ),
                    note = "Valid for monoprotic weak acids where [A⁻] < C₀ and pH is below neutral (pKw / 2 at cell temperature T)."
                )
            } else {
                FormulaBreakdownContent(
                    summary = "Weak base equilibrium B(aq) + H₂O ⇌ BH⁺(aq) + OH⁻(aq) using charge balance and the temperature-dependent pKw to report conjugate acid pKₐ.",
                    equations = listOf(
                        "[OH⁻] = Kw / [H⁺]   ·   [BH⁺] = [OH⁻] − [H⁺]",
                        "Kb = [OH⁻][BH⁺] / (C₀ − [BH⁺])   ·   pKb = −log₁₀(Kb)",
                        "pKₐ (BH⁺) = pKw − pKb"
                    ),
                    note = "Valid for monoprotic weak bases where [BH⁺] < C₀ and pH is above neutral (pKw / 2 at cell temperature T)."
                )
            }
        } else {
            FormulaBreakdownContent(
                summary = "At the half-neutralization point (V = Veq / 2) of a weak acid titration with strong base, exactly half of HA has been converted into its conjugate base A⁻.",
                equations = listOf(
                    "pH = pKₐ + log₁₀([A⁻] / [HA])",
                    "At [A⁻] = [HA]:  log₁₀(1) = 0  ⟹  pKₐ = pH",
                    "Kₐ = 10⁻ᵖᴷᵃ   ·   pKb = pKw − pKₐ"
                ),
                note = "Most accurate when the buffer region lies between pH 2 and 12 and ionic strength is controlled."
            )
        }
    }

    PKaMethod.SPECTROPHOTOMETRIC -> FormulaBreakdownContent(
        summary = "At an analytical wavelength where protonated HA and deprotonated A⁻ have distinct molar absorptivities, measured absorbance A is a linear combination of both species.",
        equations = listOf(
            "A = A(HA) · (1 − α) + A(A⁻) · α",
            "[A⁻] / [HA] = (A − A(HA)) / (A(A⁻) − A)",
            "pKₐ = pH − log₁₀[(A − A(HA)) / (A(A⁻) − A)]"
        ),
        note = "Works bidirectionally whether A(HA) < A(A⁻) or A(A⁻) < A(HA), provided A lies strictly between the two limiting absorbances."
    )

    PKaMethod.CONDUCTOMETRIC -> FormulaBreakdownContent(
        summary = if (conductInputMode == ConductivityInputMode.METER) {
            "Ostwald's Dilution Law converts raw conductivity meter reading κ (in µS/cm or mS/cm) to molar conductivity Λₘ before determining α and Kₐ."
        } else {
            "Ostwald's Dilution Law determines the dissociation constant from the ratio of measured molar conductivity Λₘ to limiting molar conductivity Λ₀ at infinite dilution."
        },
        equations = if (conductInputMode == ConductivityInputMode.METER) {
            listOf(
                "Λₘ = (1000 · κS/cm) / Cmol/L",
                "α = Λₘ / Λ₀   ·   Kₐ = (C · α²) / (1 − α)",
                "pKₐ = −log₁₀(Kₐ)"
            )
        } else {
            listOf(
                "α = Λₘ / Λ₀   (with Λₘ = κ / C)",
                "Kₐ = (C · α²) / (1 − α)",
                "pKₐ = −log₁₀(Kₐ)"
            )
        },
        note = "Best suited for weak electrolytes in dilute aqueous solutions where ion-pairing effects are minimal and Λₘ < Λ₀."
    )

    PKaMethod.THERMODYNAMIC -> FormulaBreakdownContent(
        summary = if (thermoInputMode == ThermoInputMode.FROM_DH_DS) {
            "Standard Gibbs free energy is computed directly from enthalpy (ΔH° in kJ/mol) and entropy (ΔS° in J/(mol·K)) at the active cell temperature T."
        } else {
            "Standard Gibbs free energy of dissociation (ΔG°) directly governs the equilibrium constant Kₐ and pKₐ at cell temperature T."
        },
        equations = if (thermoInputMode == ThermoInputMode.FROM_DH_DS) {
            listOf(
                "ΔG° = ΔH° − T · ΔS°   (T in K)",
                "ΔG° = −R · T · ln(Kₐ) = 2.302585 · R · T · pKₐ",
                "pKₐ = ΔG° / (2.302585 · R · T)"
            )
        } else {
            listOf(
                "ΔG° = −R · T · ln(Kₐ) = 2.302585 · R · T · pKₐ",
                "pKₐ = ΔG° / (2.302585 · R · T)",
                "1 kcal/mol = 4.184 kJ/mol   ·   R = 8.314 × 10⁻³ kJ/(mol·K)"
            )
        },
        note = "Changing Cell Temperature above dynamically updates T (K), pKw, and ΔG° when working in ΔH° & ΔS° mode."
    )
}

@Composable
fun ReferencePresetsCard(
    onSelectPreset: (PKaPreset) -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pka_reference_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp)
        ) {
            Text(
                text = "Literature Reference pKₐ Values (25°C)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 14.dp)
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(PKA_REFERENCE_PRESETS) { item ->
                    Surface(
                        onClick = { onSelectPreset(item) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .widthIn(min = 132.dp)
                            .heightIn(min = 52.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = item.formula,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "pKₐ ${item.expectedPka}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = AccentCyanRef,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
