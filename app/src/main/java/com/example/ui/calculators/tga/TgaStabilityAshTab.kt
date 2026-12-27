package com.example.ui.calculators.tga

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale

private val AshSlateColor = Color(0xFF475569)
private val DriftGrayColor = Color(0xFFCBD5E1)
private val EmeraldText = Color(0xFF065F46)
private val EmeraldBg = Color(0xFFECFDF5)
private val AmberText = Color(0xFF92400E)
private val AmberBg = Color(0xFFFFFBEB)
private val RedText = Color(0xFFB91C1C)
private val RedBg = Color(0xFFFEF2F2)

private fun sliceColor(slice: TgaCompositionSlice): Color = when {
    slice.isResidue -> AshSlateColor
    slice.isDrift -> DriftGrayColor
    else -> tgaStepAccentColor(slice.colorIndex.coerceAtLeast(0))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TgaStabilityAshTab(
    state: TgaDtgUiState,
    onGoToDigitizer: () -> Unit,
    onOpenThermalKinetics: () -> Unit
) {
    val res = state.analysisResult
    if (state.points.size < 2) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, OutlineColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(PrimaryPurple.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.TableChart,
                            contentDescription = null,
                            tint = PrimaryPurple,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Text(
                        text = "No Thermal Analysis Yet",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextDark
                    )
                    Text(
                        text = "Import or trace a TGA curve in Tab 1 to view stability benchmarks, mass balance, LOI, stoichiometry, and filler loading.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onGoToDigitizer,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Go to Digitizer & Data")
                    }
                }
            }
        }
        return
    }

    val residualPct = res.residualPct ?: state.curveSummary.finalResiduePct ?: 0.0
    val residualMg = res.residualMg ?: ((residualPct / 100.0) * state.initialMassMg)
    val totalLossPct = (100.0 - residualPct).coerceIn(0.0, 100.0)
    val tFinal = res.tFinalC.takeIf { it > 0.0 } ?: (state.curveSummary.tMaxC ?: 0.0)
    val primaryStep = res.steps.maxByOrNull { it.maxRatePerC }
    val loiResult = remember(residualPct, state.atmosphere) {
        TgaStabilityEngine.computeVanKrevelenLoi(residualPct, state.atmosphere)
    }
    val slices = remember(state.steps, residualPct, state.initialMassMg, tFinal, state.residueLabel) {
        TgaStabilityEngine.buildCompositionSlices(
            steps = state.steps,
            residualPct = residualPct,
            initialMassMg = state.initialMassMg,
            tFinalC = tFinal,
            residueLabel = state.residueLabel
        )
    }

    var activeHelperIndex by remember { mutableIntStateOf(0) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .testTag("tga_stability_tab_list"),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Hero Thermal Stability & Residue Dashboard Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tga_stability_hero_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Hero Residual Weight / Ash / Char Banner
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = EmeraldBg,
                            border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = state.residueLabel.trim().ifBlank { "Residual Weight / Ash / Char" },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = EmeraldText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "At ${TgaDtgEngine.formatCompact(tFinal, 0)} °C · Total Loss ${TgaDtgEngine.formatCompact(totalLossPct, 1)}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldText.copy(alpha = 0.85f)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f%%", residualPct),
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = EmeraldText
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.2f mg", residualMg),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = EmeraldText
                                    )
                                }
                            }
                        }

                        // T5% / T10% / T50% Benchmark Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StabilityMetricTile(
                                title = "T₅%",
                                subtitle = "5% loss",
                                value = res.t5PctC?.let { "${TgaDtgEngine.formatCompact(it, 0)} °C" } ?: "N/A (> residue)",
                                modifier = Modifier.weight(1f)
                            )
                            StabilityMetricTile(
                                title = "T₁₀%",
                                subtitle = "10% loss",
                                value = res.t10PctC?.let { "${TgaDtgEngine.formatCompact(it, 0)} °C" } ?: "N/A (> residue)",
                                modifier = Modifier.weight(1f)
                            )
                            StabilityMetricTile(
                                title = "T₅₀%",
                                subtitle = "Half-decomp.",
                                value = res.t50PctC?.let { "${TgaDtgEngine.formatCompact(it, 0)} °C" } ?: "N/A (> residue)",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Primary Decomposition Metrics: Main T_onset & Main T_max
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StabilityMetricTile(
                                title = "Main T_onset",
                                subtitle = "ISO 11358 tangent",
                                value = primaryStep?.let { "${TgaDtgEngine.formatCompact(it.tOnsetC, 0)} °C" } ?: "—",
                                accent = PrimaryPurple,
                                modifier = Modifier.weight(1f)
                            )
                            StabilityMetricTile(
                                title = "Main T_max",
                                subtitle = "Strongest DTG peak",
                                value = primaryStep?.let { "${TgaDtgEngine.formatCompact(it.tPeakC, 0)} °C" } ?: "—",
                                accent = ScienceTeal,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Doyle's IPDT Card
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = PrimaryPurple.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.22f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Doyle's IPDT",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = PrimaryPurple
                                    )
                                    Text(
                                        text = "Integral procedural decomposition temperature across full scan",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = res.ipdtC?.let { "${TgaDtgEngine.formatCompact(it, 0)} °C" } ?: "—",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = PrimaryPurple
                                )
                            }
                        }

                        // Estimated LOI (Van Krevelen Flame Retardancy Index) — N2 or Ar only
                        loiResult?.let { loi ->
                            val (bg, fg) = when (loi.category) {
                                TgaLoiCategory.SELF_EXTINGUISHING -> EmeraldBg to EmeraldText
                                TgaLoiCategory.SLOW_BURNING -> AmberBg to AmberText
                                TgaLoiCategory.FLAMMABLE -> RedBg to RedText
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = bg,
                                border = BorderStroke(1.dp, fg.copy(alpha = 0.28f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tga_loi_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.LocalFireDepartment,
                                                contentDescription = null,
                                                tint = fg,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Estimated LOI (Van Krevelen)",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = fg
                                            )
                                        }
                                        Text(
                                            text = String.format(Locale.US, "%.1f%%", loi.loiPct),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFamily = FontFamily.Monospace
                                            ),
                                            color = fg
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "LOI = 17.5 + 0.4 × CR%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = fg.copy(alpha = 0.85f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = fg.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = loi.category.label,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = fg,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Empirical estimate for halogen-free polymers charred in N₂ around 700–850 °C.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = fg.copy(alpha = 0.82f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Visual Mass-Balance & Component Composition Breakdown
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tga_mass_balance_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Mass-Balance Composition",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextDark
                            )
                            Text(
                                text = "0% → 100%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Stacked Horizontal Composition Bar (Canvas)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .testTag("tga_composition_bar")
                        ) {
                            val totalWeight = slices.sumOf { it.weightPct }.coerceAtLeast(1e-6)
                            var xCursor = 0f
                            slices.forEachIndexed { idx, slice ->
                                val w = ((slice.weightPct / totalWeight) * size.width).toFloat().coerceAtLeast(0f)
                                val drawW = if (idx == slices.lastIndex) (size.width - xCursor).coerceAtLeast(0f) else w
                                drawRoundRect(
                                    color = sliceColor(slice),
                                    topLeft = Offset(xCursor, 0f),
                                    size = Size(drawW, size.height),
                                    cornerRadius = CornerRadius(0f, 0f)
                                )
                                xCursor += drawW
                            }
                        }

                        // Legend Table
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Component", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.5f))
                                Text("Window", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                Text("wt%", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
                                Text("mg", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(54.dp))
                            }
                            HorizontalDivider(color = OutlineColor.copy(alpha = 0.6f))
                            slices.forEach { slice ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1.5f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(sliceColor(slice))
                                        )
                                        Text(
                                            text = slice.label,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = TextDark,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = slice.tempWindow,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.1f%%", slice.weightPct),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = TextDark,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.width(52.dp)
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.2f", slice.massMg),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.width(54.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Wet-Lab TGA Calculation Helpers (Segmented Switch Card)
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Science, contentDescription = null, tint = PrimaryPurple, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Wet-Lab Calculation Helpers",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextDark
                            )
                        }

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = activeHelperIndex == 0,
                                onClick = { activeHelperIndex = 0 },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                modifier = Modifier.testTag("tga_helper_stoich_tab")
                            ) {
                                Text("Stoichiometry", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            SegmentedButton(
                                selected = activeHelperIndex == 1,
                                onClick = { activeHelperIndex = 1 },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                modifier = Modifier.testTag("tga_helper_filler_tab")
                            ) {
                                Text("Filler Loading", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        AnimatedContent(targetState = activeHelperIndex, label = "tga_helper_switch") { tabIdx ->
                            if (tabIdx == 0) {
                                StoichiometryHelperSection(steps = state.steps)
                            } else {
                                FillerLoadingHelperSection(
                                    observedResiduePct = residualPct,
                                    atmosphere = state.atmosphere,
                                    steps = state.steps
                                )
                            }
                        }
                    }
                }
            }

            // 4. Optional Cross-Link to Multi-Rate Thermal Kinetics (TGA/DSC)
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PrimaryPurple.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable(onClick = onOpenThermalKinetics)
                        .testTag("tga_open_thermal_kinetics_link")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Need Activation Energy Ea(α) across heating rates?",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Open Thermal Kinetics (TGA/DSC)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = PrimaryPurple
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open Thermal Kinetics",
                            tint = PrimaryPurple
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun StabilityMetricTile(
    title: String,
    subtitle: String,
    value: String,
    accent: Color = TextDark,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, OutlineColor.copy(alpha = 0.8f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StoichiometryHelperSection(steps: List<TgaDegradationStep>) {
    var selectedStepId by remember(steps) { mutableStateOf(steps.firstOrNull()?.id) }
    var lossText by remember(selectedStepId) {
        val chosen = steps.firstOrNull { it.id == selectedStepId }
        mutableStateOf(
            if (chosen != null) TgaDtgEngine.formatCompact(chosen.weightLossPct, 2) else "12.3"
        )
    }
    var mwText by remember { mutableStateOf("146.11") }

    val mw = mwText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val loss = lossText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val stoich = remember(mw, loss) { TgaStabilityEngine.checkStoichiometry(mw, loss) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (steps.isNotEmpty()) {
            Text(
                text = "Pick Step from Tab 2 (auto-fills ΔW %)",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                steps.forEach { st ->
                    FilterChip(
                        selected = selectedStepId == st.id,
                        onClick = {
                            selectedStepId = st.id
                            lossText = TgaDtgEngine.formatCompact(st.weightLossPct, 2)
                        },
                        label = {
                            Text(
                                "${st.label} (${TgaDtgEngine.formatCompact(st.weightLossPct, 1)}%)",
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = mwText,
                onValueChange = { mwText = it },
                label = { Text("Parent Mw (g/mol)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1.1f)
            )
            OutlinedTextField(
                value = lossText,
                onValueChange = { lossText = it },
                label = { Text("ΔW (%)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(0.9f)
            )
        }

        // Quick Preset Parent Compounds
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TgaStabilityEngine.PARENT_PRESETS.forEach { preset ->
                FilterChip(
                    selected = absVal(mw - preset.molarMassGPerMol) < 0.05,
                    onClick = { mwText = String.format(Locale.US, "%.2f", preset.molarMassGPerMol) },
                    label = { Text(preset.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        if (stoich != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StabilityMetricTile(
                    title = "Molar Mass Lost",
                    subtitle = "ΔM = Mw × ΔW/100",
                    value = String.format(Locale.US, "%.2f g/mol", stoich.deltaMGPerMol),
                    accent = PrimaryPurple,
                    modifier = Modifier.weight(1f)
                )
                StabilityMetricTile(
                    title = "Water Equiv.",
                    subtitle = "ΔM / 18.015",
                    value = String.format(Locale.US, "%.2f × H₂O", stoich.nWaterMolecules),
                    accent = ScienceTeal,
                    modifier = Modifier.weight(1f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Closest Stoichiometric Leaving Groups",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextDark
                )
                stoich.topMatches.forEachIndexed { idx, match ->
                    val isBest = idx == 0 && match.absErrorPct <= 2.0
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isBest) EmeraldBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${match.label} (${String.format(Locale.US, "%.2f", match.molarMassGPerMol)} g/mol)",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (isBest) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isBest) EmeraldText else TextDark
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Theo %.1f%% (%+.1f%%)",
                                    match.theoreticalLossPct,
                                    match.errorPct
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = if (isBest) EmeraldText else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FillerLoadingHelperSection(
    observedResiduePct: Double,
    atmosphere: TgaAtmosphere,
    steps: List<TgaDegradationStep>
) {
    var rCompText by remember(observedResiduePct) {
        mutableStateOf(TgaDtgEngine.formatCompact(observedResiduePct, 2))
    }
    var rMatrixText by remember(atmosphere) {
        mutableStateOf(if (atmosphere == TgaAtmosphere.AIR || atmosphere == TgaAtmosphere.O2) "0" else "5")
    }
    var rFillerText by remember { mutableStateOf("100") }
    var excludeMoisture by remember { mutableStateOf(false) }

    val moistureStep = remember(steps) {
        steps.firstOrNull { it.tPeakC < 160.0 } ?: steps.firstOrNull()
    }
    val moisturePct = moistureStep?.weightLossPct ?: 0.0

    val result = remember(rCompText, rMatrixText, rFillerText, excludeMoisture, moisturePct) {
        TgaStabilityEngine.computeFillerLoading(
            rCompPct = rCompText.replace(",", ".").toDoubleOrNull() ?: observedResiduePct,
            rMatrixPct = rMatrixText.replace(",", ".").toDoubleOrNull() ?: 0.0,
            rFillerPct = rFillerText.replace(",", ".").toDoubleOrNull() ?: 100.0,
            excludeMoisture = excludeMoisture,
            moistureLossPct = moisturePct
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = rCompText,
                onValueChange = { rCompText = it },
                label = { Text("R_comp (%)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = rMatrixText,
                onValueChange = { rMatrixText = it },
                label = { Text("R_matrix (%)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = rFillerText,
                onValueChange = { rFillerText = it },
                label = { Text("R_filler (%)", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            )
        }

        if (moistureStep != null && moisturePct > 0.2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Exclude Moisture Step (Dry Basis)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = TextDark
                    )
                    Text(
                        text = "Normalizes by removing ${moistureStep.label} (${TgaDtgEngine.formatCompact(moisturePct, 1)}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = excludeMoisture,
                    onCheckedChange = { excludeMoisture = it },
                    modifier = Modifier.testTag("tga_exclude_moisture_switch")
                )
            }
        }

        if (result.isValid) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StabilityMetricTile(
                    title = if (result.dryBasisApplied) "Filler (Dry Basis)" else "Inorganic Filler",
                    subtitle = "Eff. R = ${TgaDtgEngine.formatCompact(result.effectiveResiduePct, 1)}%",
                    value = String.format(Locale.US, "%.1f wt%%", result.fillerWtPct),
                    accent = EmeraldText,
                    modifier = Modifier.weight(1f)
                )
                StabilityMetricTile(
                    title = "Organic / Matrix",
                    subtitle = "100 − Filler",
                    value = String.format(Locale.US, "%.1f wt%%", result.matrixWtPct),
                    accent = PrimaryPurple,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        result.note?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = AmberText
            )
        }
    }
}

private fun absVal(x: Double): Double = if (x < 0.0) -x else x
