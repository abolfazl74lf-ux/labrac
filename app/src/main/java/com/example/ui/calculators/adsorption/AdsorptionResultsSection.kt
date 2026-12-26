package com.example.ui.calculators.adsorption

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark

private val GoodGreen = Color(0xFF2E7D32)
private val ModerateAmber = Color(0xFFE65100)
private val PoorRed = Color(0xFFC62828)

@Composable
fun AdsorptionResultsSection(
    state: AdsorptionReleaseUiState,
    onSelectKineticsChartView: (KineticsChartView) -> Unit,
    onSelectIsothermChartView: (IsothermChartView) -> Unit,
    onLoadExample: () -> Unit,
    onOpenInLabSheet: () -> Unit,
    onExportXlsx: () -> Unit,
    onExportText: () -> Unit,
    onCopyText: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isKinetics = state.subMode == AdsorptionSubMode.KINETICS_DEGRADATION
    val hasAnyRow = AdsorptionExportAndSheetBuilder.hasExportableData(state)
    val validCount = if (isKinetics) {
        state.computedKineticRows.count { it.isValid }
    } else {
        state.computedIsothermRows.count { it.isValid }
    }
    val hasAnyFit = if (isKinetics) state.kineticsFit.hasAnyFit else state.isothermFit.hasAnyFit

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (validCount == 0) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoGraph,
                        contentDescription = null,
                        tint = PrimaryPurple,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "Add at least 3 valid data points to fit models & plot curves.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onLoadExample) {
                        Text("Load Example Dataset")
                    }
                }
            }
            return@Column
        }

        // Top KPI Summary + R² Card matching Calibration Curve visual language
        val maxRemoval = if (isKinetics) {
            state.computedKineticRows.mapNotNull { it.removalPercent }.maxOrNull()
        } else {
            state.computedIsothermRows.mapNotNull { it.removalPercent }.maxOrNull()
        }
        val maxQ = if (isKinetics) {
            state.computedKineticRows.mapNotNull { it.qtMgPerG }.maxOrNull()
        } else {
            state.computedIsothermRows.mapNotNull { it.qeMgPerG }.maxOrNull()
        }
        val bestModelName = if (isKinetics) {
            state.kineticsFit.bestModel?.shortName
        } else {
            state.isothermFit.bestModel?.shortName
        }
        val bestR2 = if (isKinetics) state.kineticsFit.bestR2 else state.isothermFit.bestR2

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("card_results_and_chart"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoGraph,
                        contentDescription = null,
                        tint = PrimaryPurple,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isKinetics) "Kinetics & Degradation Results" else "Isotherm Fitting Results",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple,
                        modifier = Modifier.weight(1f)
                    )
                    if (bestModelName != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = GoodGreen.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    tint = GoodGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = bestModelName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = GoodGreen,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // KPI row: Max Removal %, Max q (mg/g), Best-Fit R²
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiMiniTile(
                        label = "Max Removal",
                        value = if (maxRemoval != null) "${AdsorptionMathEngine.formatValue(maxRemoval, 1)}%" else "—",
                        accent = PrimaryPurple,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMiniTile(
                        label = if (isKinetics) "Max qₜ" else "Max qₑ",
                        value = if (maxQ != null) "${AdsorptionMathEngine.formatValue(maxQ, 2)}" else "—",
                        sublabel = "mg/g",
                        accent = Color(0xFFE65100),
                        modifier = Modifier.weight(1f)
                    )
                    BestR2Tile(
                        rSquared = bestR2,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Chart Mode Selector Chips (smooth horizontal scroll with comfortable end padding)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isKinetics) {
                        KineticsChartView.entries.forEach { view ->
                            FilterChip(
                                selected = state.kineticsChartView == view,
                                onClick = { onSelectKineticsChartView(view) },
                                label = {
                                    Text(
                                        text = view.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                ),
                                modifier = Modifier.testTag("chip_kinetics_view_${view.name.lowercase()}")
                            )
                        }
                    } else {
                        IsothermChartView.entries.forEach { view ->
                            FilterChip(
                                selected = state.isothermChartView == view,
                                onClick = { onSelectIsothermChartView(view) },
                                label = {
                                    Text(
                                        text = view.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                ),
                                modifier = Modifier.testTag("chip_isotherm_view_${view.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                // Canvas Graph
                if (isKinetics) {
                    KineticsChartCanvas(
                        rows = state.computedKineticRows,
                        c0 = state.resolvedC0,
                        fit = state.kineticsFit,
                        chartView = state.kineticsChartView,
                        timeUnit = state.timeUnit
                    )
                } else {
                    IsothermChartCanvas(
                        rows = state.computedIsothermRows,
                        fit = state.isothermFit,
                        chartView = state.isothermChartView,
                        concUnit = state.concUnit
                    )
                }

                if (!hasAnyFit) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isKinetics) {
                                "Need at least 3 valid points (and Mass > 0 for Ho & McKay / Lagergren models) to compute regression fits."
                            } else {
                                "Need at least 3 valid points with Mass > 0, Cₑ > 0, and qₑ > 0 to fit Langmuir & Freundlich isotherms."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // Export & Lab Calc Sheet Handoff Action Bar
        ExportAndHandoffBar(
            enabled = hasAnyRow,
            onOpenInLabSheet = onOpenInLabSheet,
            onExportXlsx = onExportXlsx,
            onExportText = onExportText,
            onCopyText = onCopyText,
            tagPrefix = "tab1"
        )

        // Model Comparison Cards
        if (hasAnyFit) {
            Text(
                text = "Model Comparison",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextDark,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            if (isKinetics) {
                state.kineticsFit.pfoDecay?.let { fit ->
                    val isWinner = state.kineticsFit.bestModel == KineticsModelType.PFO_DECAY
                    ModelComparisonCard(
                        title = KineticsModelType.PFO_DECAY.title,
                        equation = "ln(C₀ / Cₜ) = kₐₚₚ · t",
                        rSquared = fit.rSquared,
                        isWinner = isWinner,
                        params = listOf(
                            "kₐₚₚ" to "${AdsorptionMathEngine.formatValue(fit.kApp, 4)} ${state.timeUnit.symbol}⁻¹",
                            "Half-life t₁/₂" to (fit.halfLife?.let { "${AdsorptionMathEngine.formatValue(it, 2)} ${state.timeUnit.symbol}" } ?: "—"),
                            "Points (n)" to "${fit.validCount}"
                        ),
                        modifier = Modifier.testTag("model_card_pfo_decay")
                    )
                }
                state.kineticsFit.psoAdsorption?.let { fit ->
                    val isWinner = state.kineticsFit.bestModel == KineticsModelType.PSO_ADSORPTION
                    ModelComparisonCard(
                        title = KineticsModelType.PSO_ADSORPTION.title,
                        equation = "t / qₜ = 1/(k₂qₑ²) + t/qₑ",
                        rSquared = fit.rSquared,
                        isWinner = isWinner,
                        params = listOf(
                            "qₑ (calc)" to "${AdsorptionMathEngine.formatValue(fit.qeCalc, 3)} mg/g",
                            "k₂" to "${AdsorptionMathEngine.formatValue(fit.k2, 4)} g/(mg·${state.timeUnit.symbol})",
                            "Points (n)" to "${fit.validCount}"
                        ),
                        modifier = Modifier.testTag("model_card_pso")
                    )
                }
                state.kineticsFit.lagergrenPfo?.let { fit ->
                    val isWinner = state.kineticsFit.bestModel == KineticsModelType.LAGERGREN_PFO
                    ModelComparisonCard(
                        title = KineticsModelType.LAGERGREN_PFO.title,
                        equation = "ln(qₑ − qₜ) = ln(qₑ) − k₁ · t",
                        rSquared = fit.rSquared,
                        isWinner = isWinner,
                        params = listOf(
                            "k₁" to "${AdsorptionMathEngine.formatValue(fit.k1, 4)} ${state.timeUnit.symbol}⁻¹",
                            "qₑ (exp max)" to "${AdsorptionMathEngine.formatValue(fit.qeExp, 3)} mg/g",
                            "qₑ (calc)" to "${AdsorptionMathEngine.formatValue(fit.qeCalc, 3)} mg/g",
                            "Points (n)" to "${fit.validCount}"
                        ),
                        modifier = Modifier.testTag("model_card_lagergren")
                    )
                }
            } else {
                state.isothermFit.langmuir?.let { fit ->
                    val isWinner = state.isothermFit.bestModel == IsothermModelType.LANGMUIR
                    ModelComparisonCard(
                        title = IsothermModelType.LANGMUIR.title,
                        equation = "Cₑ / qₑ = 1/(qₘₐₓ·Kₗ) + Cₑ/qₘₐₓ",
                        rSquared = fit.rSquared,
                        isWinner = isWinner,
                        params = listOf(
                            "qₘₐₓ" to "${AdsorptionMathEngine.formatValue(fit.qMax, 3)} mg/g",
                            "Kₗ" to "${AdsorptionMathEngine.formatValue(fit.kL, 4)} L/mg",
                            "Rₗ (at C₀,max)" to AdsorptionMathEngine.formatValue(fit.rL, 4),
                            "Favorability" to fit.favorabilityLabel
                        ),
                        highlightNote = fit.favorabilityLabel,
                        modifier = Modifier.testTag("model_card_langmuir")
                    )
                }
                state.isothermFit.freundlich?.let { fit ->
                    val isWinner = state.isothermFit.bestModel == IsothermModelType.FREUNDLICH
                    ModelComparisonCard(
                        title = IsothermModelType.FREUNDLICH.title,
                        equation = "ln(qₑ) = ln(Kꜰ) + (1/n)·ln(Cₑ)",
                        rSquared = fit.rSquared,
                        isWinner = isWinner,
                        params = listOf(
                            "Kꜰ" to AdsorptionMathEngine.formatValue(fit.kF, 4),
                            "1/n (heterogeneity)" to AdsorptionMathEngine.formatValue(fit.invN, 4),
                            "n" to AdsorptionMathEngine.formatValue(fit.n, 3),
                            "Points (n)" to "${fit.validCount}"
                        ),
                        modifier = Modifier.testTag("model_card_freundlich")
                    )
                }
            }
        }
    }
}

@Composable
private fun KpiMiniTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    sublabel: String? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = BackgroundLight
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (sublabel != null) {
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun BestR2Tile(
    rSquared: Double?,
    modifier: Modifier = Modifier
) {
    val r2Color = when {
        rSquared == null -> MaterialTheme.colorScheme.onSurfaceVariant
        rSquared >= 0.99 -> GoodGreen
        rSquared >= 0.95 -> ModerateAmber
        else -> PoorRed
    }
    val status = when {
        rSquared == null -> "Need 3+ pts"
        rSquared >= 0.995 -> "Excellent"
        rSquared >= 0.99 -> "Good"
        rSquared >= 0.95 -> "Moderate"
        else -> "Poor Fit"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = r2Color.copy(alpha = 0.09f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Best R²",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = AdsorptionMathEngine.formatR2(rSquared),
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.ExtraBold,
                color = r2Color,
                maxLines = 1
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = r2Color.copy(alpha = 0.16f)
            ) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = r2Color,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun ModelComparisonCard(
    title: String,
    equation: String,
    rSquared: Double,
    isWinner: Boolean,
    params: List<Pair<String, String>>,
    highlightNote: String? = null,
    modifier: Modifier = Modifier
) {
    val r2Color = when {
        rSquared >= 0.99 -> GoodGreen
        rSquared >= 0.95 -> ModerateAmber
        else -> PoorRed
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isWinner) GoodGreen.copy(alpha = 0.07f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isWinner) 1.5.dp else 1.dp,
            color = if (isWinner) GoodGreen else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Clean top status row: Best Fit badge + R² pill (never squeezes model title)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (isWinner) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = GoodGreen.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Best fit",
                                tint = GoodGreen,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Best Fit",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = GoodGreen
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = r2Color.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "R² ${AdsorptionMathEngine.formatR2(rSquared)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.ExtraBold,
                        color = r2Color,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Full model title allowed to wrap cleanly up to 2 lines (no truncation!)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isWinner) GoodGreen else TextDark,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = equation,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = PrimaryPurple,
                    fontSize = 11.sp
                )
            }

            HorizontalDivider(color = if (isWinner) GoodGreen.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            params.forEach { (k, v) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = k,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = v,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.SemiBold,
                        color = if (highlightNote != null && v == highlightNote && v.startsWith("Favorable")) GoodGreen else TextDark
                    )
                }
            }
        }
    }
}

/**
 * Shared results action bar offering 1-tap handoff to Lab Calc Sheet and
 * Excel (.xlsx) / Plain Text (.txt) / Clipboard export across both tabs.
 */
@Composable
fun ExportAndHandoffBar(
    enabled: Boolean,
    onOpenInLabSheet: () -> Unit,
    onExportXlsx: () -> Unit,
    onExportText: () -> Unit,
    onCopyText: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    var exportMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalButton(
            onClick = onOpenInLabSheet,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = PrimaryPurple.copy(alpha = 0.14f),
                contentColor = PrimaryPurple
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier
                .weight(1.35f)
                .heightIn(min = 48.dp)
                .testTag("${tagPrefix}_open_in_sheet_button")
        ) {
            Icon(
                imageVector = Icons.Default.TableChart,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Open in Lab Calc Sheet",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(modifier = Modifier.weight(0.85f)) {
            OutlinedButton(
                onClick = { exportMenuExpanded = true },
                enabled = enabled,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (enabled) PrimaryPurple.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("${tagPrefix}_export_button")
            ) {
                Icon(
                    imageVector = Icons.Default.FileDownload,
                    contentDescription = null,
                    tint = if (enabled) PrimaryPurple else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Export",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) PrimaryPurple else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    maxLines = 1,
                    softWrap = false
                )
            }

            DropdownMenu(
                expanded = exportMenuExpanded,
                onDismissRequest = { exportMenuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Export Excel (.xlsx)") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.GridOn,
                            contentDescription = null,
                            tint = Color(0xFF2E7D32)
                        )
                    },
                    onClick = {
                        exportMenuExpanded = false
                        onExportXlsx()
                    },
                    modifier = Modifier.testTag("${tagPrefix}_export_xlsx")
                )
                DropdownMenuItem(
                    text = { Text("Export Text (.txt)") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = PrimaryPurple
                        )
                    },
                    onClick = {
                        exportMenuExpanded = false
                        onExportText()
                    },
                    modifier = Modifier.testTag("${tagPrefix}_export_txt")
                )
                DropdownMenuItem(
                    text = { Text("Copy as Text") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {
                        exportMenuExpanded = false
                        onCopyText()
                    },
                    modifier = Modifier.testTag("${tagPrefix}_copy_text")
                )
            }
        }
    }
}

