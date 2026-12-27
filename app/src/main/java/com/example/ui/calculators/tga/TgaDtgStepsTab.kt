package com.example.ui.calculators.tga

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

private val TgaPurple = Color(0xFF6D28D9)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TgaDtgStepsTab(
    state: TgaDtgUiState,
    viewModel: TgaDtgViewModel,
    onGoToDigitizer: () -> Unit,
    onGoToStability: () -> Unit
) {
    val result = state.analysisResult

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
                            imageVector = Icons.Default.ShowChart,
                            contentDescription = null,
                            tint = PrimaryPurple,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Text(
                        text = "No Thermogram Data Yet",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextDark
                    )
                    Text(
                        text = "Load a Sample TGA curve, import a CSV/TXT file, or trace points in Tab 1 to compute DTG derivatives and degradation steps.",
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

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .testTag("tga_dtg_steps_tab_list"),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Top Chart Controls Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Smoothing Chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Smooth",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                TgaSmoothingLevel.entries.forEach { level ->
                                    FilterChip(
                                        selected = state.smoothingLevel == level,
                                        onClick = { viewModel.setSmoothingLevel(level) },
                                        label = {
                                            Text(
                                                level.label,
                                                maxLines = 1,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                            selectedLabelColor = PrimaryPurple
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("tga_smooth_${level.name.lowercase()}")
                                    )
                                }
                            }
                            if (state.isAnalyzing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = PrimaryPurple
                                )
                            }
                        }

                        // DTG Convention / Unit Selector
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TgaDtgConvention.entries.forEach { conv ->
                                FilterChip(
                                    selected = state.dtgConvention == conv,
                                    onClick = { viewModel.setDtgConvention(conv) },
                                    label = {
                                        Text(
                                            conv.label,
                                            maxLines = 1,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                        selectedLabelColor = ScienceTeal
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("tga_conv_${conv.name.lowercase()}")
                                )
                            }
                        }

                        // Step Actions Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = viewModel::autoDetectSteps,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("tga_auto_detect_steps_button")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Auto-Detect Steps", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = viewModel::addManualStep,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tga_add_step_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Step", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // 2. Dual-Axis TGA + DTG Chart Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        // Layer visibility toggles
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = state.showTgaCurve,
                                onClick = viewModel::toggleShowTgaCurve,
                                label = { Text("TGA", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TgaPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = TgaPurple
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = state.showDtgCurve,
                                onClick = viewModel::toggleShowDtgCurve,
                                label = { Text("DTG", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                    selectedLabelColor = ScienceTeal
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = state.showStepShading,
                                onClick = viewModel::toggleShowStepShading,
                                label = { Text("Step Shading", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = state.showOnsetLines,
                                onClick = viewModel::toggleShowOnsetLines,
                                label = { Text("Onset Lines", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }

                        HorizontalDivider(color = OutlineColor.copy(alpha = 0.6f))

                        TgaDualAxisChart(
                            result = result,
                            convention = state.dtgConvention,
                            showTga = state.showTgaCurve,
                            showDtg = state.showDtgCurve,
                            showStepShading = state.showStepShading,
                            showOnsetLines = state.showOnsetLines,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1200f / 740f)
                        )

                        HorizontalDivider(color = OutlineColor.copy(alpha = 0.6f))

                        // Global Benchmark Strip (T5%, T10%, T50%, IPDT)
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BenchmarkMiniPill("T₅%", result.t5PctC?.let { "${TgaDtgEngine.formatCompact(it, 0)} °C" } ?: "—")
                            BenchmarkMiniPill("T₁₀%", result.t10PctC?.let { "${TgaDtgEngine.formatCompact(it, 0)} °C" } ?: "—")
                            BenchmarkMiniPill("T₅₀%", result.t50PctC?.let { "${TgaDtgEngine.formatCompact(it, 0)} °C" } ?: "—")
                            BenchmarkMiniPill("IPDT", result.ipdtC?.let { "${TgaDtgEngine.formatCompact(it, 0)} °C" } ?: "—")
                        }
                    }
                }
            }

            // 3. Annotated Degradation Steps Section Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Degradation Steps (${state.steps.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark
                    )
                    Text(
                        text = "β = ${TgaDtgEngine.formatCompact(state.heatingRateCPerMin, 1)} °C/min · m₀ = ${TgaDtgEngine.formatCompact(state.initialMassMg, 2)} mg",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (state.steps.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, OutlineColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No degradation steps detected above the DTG threshold. Tap Auto-Detect Steps or + Add Step to define a temperature range.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(state.steps, key = { _, step -> step.id }) { idx, step ->
                    TgaDegradationStepCard(
                        index = idx,
                        step = step,
                        tMinBound = result.gridPoints.firstOrNull()?.temperatureC ?: state.calibration.tMinC,
                        tMaxBound = result.gridPoints.lastOrNull()?.temperatureC ?: state.calibration.tMaxC,
                        onUpdateWindow = { newStart, newEnd ->
                            viewModel.updateStepWindow(step.id, newStart, newEnd)
                        },
                        onUpdateAssignment = { text ->
                            viewModel.updateStepAssignment(step.id, text)
                        },
                        onDelete = { viewModel.deleteStep(step.id) }
                    )
                }
            }

            // 4. Final Residue / Ash Summary Footer Card
            item {
                val resPct = result.residualPct ?: state.curveSummary.finalResiduePct ?: 0.0
                val resMg = result.residualMg ?: ((resPct / 100.0) * state.initialMassMg)
                val tFinal = result.tFinalC.takeIf { it > 0.0 } ?: (state.curveSummary.tMaxC ?: 0.0)

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tga_residue_footer_card")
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Final Weight Remaining (Ash / Char)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextDark
                                )
                                Text(
                                    text = "Stabilized residue at ${TgaDtgEngine.formatCompact(tFinal, 0)} °C",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFECFDF5),
                                border = BorderStroke(1.dp, Color(0xFFA7F3D0))
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.1f%% (%.2f mg)", resPct, resMg),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = Color(0xFF065F46),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.residueLabel,
                            onValueChange = viewModel::setResidueLabel,
                            label = { Text("Residue Identity / Note") },
                            placeholder = { Text("e.g., Inorganic TiO₂ Ash, Carbon Char, CaO") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tga_residue_label_input")
                        )

                        Button(
                            onClick = onGoToStability,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("tga_inspect_stability_cta")
                        ) {
                            Text(
                                text = "Inspect Stability, IPDT & Composition",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun BenchmarkMiniPill(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                ),
                color = TextDark
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TgaDegradationStepCard(
    index: Int,
    step: TgaDegradationStep,
    tMinBound: Double,
    tMaxBound: Double,
    onUpdateWindow: (Double, Double) -> Unit,
    onUpdateAssignment: (String) -> Unit,
    onDelete: () -> Unit
) {
    val accent = tgaStepAccentColor(index)
    val suggestions = remember(step.tPeakC) {
        TgaAnalysisEngine.suggestAssignments(step.tPeakC)
    }

    var startDraft by remember(step.id, step.tStartC) {
        mutableStateOf(TgaDtgEngine.formatCompact(step.tStartC, 0))
    }
    var endDraft by remember(step.id, step.tEndC) {
        mutableStateOf(TgaDtgEngine.formatCompact(step.tEndC, 0))
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tga_step_card_${index + 1}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: Step pill, ΔW badge, T_max, Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = step.label.ifBlank { "Step ${index + 1}" },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFEF2F2)
                ) {
                    Text(
                        text = String.format(Locale.US, "ΔW = −%.1f%% (−%.2f mg)", step.weightLossPct, step.massLossMg),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        ),
                        color = Color(0xFFB91C1C),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("tga_delete_step_${index + 1}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete ${step.label}",
                        tint = Color(0xFFDC2626)
                    )
                }
            }

            // Editable Temperature Window Row with -5° / +5° quick nudges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TemperatureNudgeField(
                    label = "T_start (°C)",
                    draft = startDraft,
                    onDraftChange = { txt ->
                        startDraft = txt
                        txt.replace(",", ".").toDoubleOrNull()?.let { v ->
                            if (v < step.tEndC) onUpdateWindow(v.coerceIn(tMinBound, tMaxBound), step.tEndC)
                        }
                    },
                    onNudge = { delta ->
                        val next = (step.tStartC + delta).coerceIn(tMinBound, step.tEndC - 1.0)
                        onUpdateWindow(next, step.tEndC)
                    },
                    modifier = Modifier.weight(1f)
                )
                TemperatureNudgeField(
                    label = "T_end (°C)",
                    draft = endDraft,
                    onDraftChange = { txt ->
                        endDraft = txt
                        txt.replace(",", ".").toDoubleOrNull()?.let { v ->
                            if (v > step.tStartC) onUpdateWindow(step.tStartC, v.coerceIn(tMinBound, tMaxBound))
                        }
                    },
                    onNudge = { delta ->
                        val next = (step.tEndC + delta).coerceIn(step.tStartC + 1.0, tMaxBound)
                        onUpdateWindow(step.tStartC, next)
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Key Step Metrics Strip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                modifier = Modifier.fillMaxWidth()
            ) {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StepMetricItem("T_onset", "${TgaDtgEngine.formatCompact(step.tOnsetC, 0)} °C")
                    StepMetricItem("T_max", "${TgaDtgEngine.formatCompact(step.tPeakC, 0)} °C")
                    StepMetricItem(
                        "Max Rate",
                        String.format(Locale.US, "%.2f %%/°C (%.1f %%/min)", step.maxRatePerC, step.maxRatePerMin)
                    )
                    StepMetricItem(
                        "Weight",
                        String.format(Locale.US, "%.1f%% → %.1f%%", step.startWeightPct, step.endWeightPct)
                    )
                }
            }

            // Editable Component / Degradation Assignment Field
            OutlinedTextField(
                value = step.componentAssignment,
                onValueChange = onUpdateAssignment,
                label = { Text("What degraded in this step?") },
                placeholder = { Text("e.g., Free water evaporation, polymer backbone...") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tga_step_assignment_${index + 1}")
            )

            // Smart Temperature-Aware Quick-Suggestion Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                suggestions.forEach { chipText ->
                    val selected = step.componentAssignment.equals(chipText, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdateAssignment(chipText) },
                        label = {
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.16f),
                            selectedLabelColor = accent
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TemperatureNudgeField(
    label: String,
    draft: String,
    onDraftChange: (String) -> Unit,
    onNudge: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChange,
            label = { Text(label, maxLines = 1) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = { onNudge(-5.0) }) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label by 5 degrees", modifier = Modifier.size(18.dp))
            }
            Text(
                text = "±5°",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            IconButton(onClick = { onNudge(+5.0) }) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label by 5 degrees", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun StepMetricItem(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            ),
            color = TextDark
        )
    }
}
