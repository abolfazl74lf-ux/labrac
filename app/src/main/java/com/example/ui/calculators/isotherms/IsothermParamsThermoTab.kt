package com.example.ui.calculators.isotherms

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale

@Composable
fun IsothermParamsThermoTab(
    experiment: IsothermExperiment,
    fitSuite: IsothermFitSuite?,
    selectedModelType: IsothermModelType?,
    onSelectModel: (IsothermModelType) -> Unit,
    onSendToVanTHoff: (tempK: Double, kEq: Double, modelName: String) -> Unit,
    onGoToFitTab: () -> Unit,
    onGoToDataTab: () -> Unit
) {
    val context = LocalContext.current
    val converged = remember(fitSuite) {
        fitSuite?.results?.filter { it.succeeded }.orEmpty()
    }

    if (fitSuite == null || converged.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundLight)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = null,
                        tint = PrimaryPurple.copy(alpha = 0.72f),
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Run Isotherm Fitting First",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Text(
                        text = "Open the Fit & AIC tab to fit all 8 models and unlock mechanistic insights, RL, dose prediction, and Van 't Hoff handoff.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onGoToFitTab,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Go to Fit & AIC")
                    }
                }
            }
        }
        return
    }

    val activeResult = remember(converged, selectedModelType) {
        converged.firstOrNull { it.model == selectedModelType } ?: converged.first()
    }
    val activeRank = remember(fitSuite, activeResult) {
        fitSuite.results.indexOfFirst { it.model == activeResult.model }.takeIf { it >= 0 }?.plus(1) ?: 1
    }
    val langmuirResult = remember(converged) {
        converged.firstOrNull { it.model == IsothermModelType.LANGMUIR }
    }
    val experimentC0s = remember(experiment) {
        IsothermMath.computeSortedPoints(experiment).mapNotNull { it.c0 }.filter { it > 0.0 }
    }

    var rlOverrideC0Text by remember(experiment.id) { mutableStateOf("") }
    val rlResult = remember(langmuirResult, experimentC0s, rlOverrideC0Text) {
        val kL = langmuirResult?.rawParams?.get("KL")
        val overrideVal = IsothermMath.parseDouble(rlOverrideC0Text)?.takeIf { it > 0.0 }
        if (kL != null) IsothermThermoEngine.computeSeparationFactor(kL, experimentC0s, overrideVal) else null
    }

    val insight = remember(activeResult, fitSuite.capacityUnit, fitSuite.concUnit) {
        IsothermThermoEngine.buildInterpretation(activeResult, fitSuite.capacityUnit, fitSuite.concUnit)
    }

    val thermoResult = remember(activeResult, langmuirResult, fitSuite.concUnit, fitSuite.temperatureK, fitSuite.molarMassGmol) {
        IsothermThermoEngine.computeStandardThermo(
            selectedResult = activeResult,
            langmuirResult = langmuirResult,
            concUnit = fitSuite.concUnit,
            tempK = fitSuite.temperatureK,
            molarMassGmol = fitSuite.molarMassGmol
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Model Switcher Chip Strip
        item(key = "model_switcher") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Inspect Fitted Model",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(converged, key = { it.model.name }) { res ->
                        val isSelected = res.model == activeResult.model
                        val color = res.model.curveColor()
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectModel(res.model) },
                            label = {
                                Text(
                                    text = res.model.shortName,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = color.copy(alpha = 0.16f),
                                selectedLabelColor = color
                            ),
                            modifier = Modifier.testTag("isotherm_params_chip_${res.model.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // 2. Equation, Metrics & Parameter Table Card
        item(key = "param_table") {
            ModelParamsSummaryCard(
                rank = activeRank,
                result = activeResult,
                onCopyParam = { text ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Isotherm parameter", text))
                    Toast.makeText(context, "Copied: $text", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // 3. Mechanistic Interpretation Card
        item(key = "insight_card") {
            MechanismInsightCard(
                insight = insight,
                missingMwAction = if (activeResult.model == IsothermModelType.DUBININ_RADUSHKEVICH && !activeResult.drExactMolarUnits) {
                    onGoToDataTab
                } else null
            )
        }

        // 4. Langmuir Hall Separation Factor RL Card (whenever Langmuir succeeded)
        if (langmuirResult != null) {
            item(key = "rl_card") {
                SeparationFactorCard(
                    rlResult = rlResult,
                    concUnitLabel = fitSuite.concUnit.label,
                    overrideC0Text = rlOverrideC0Text,
                    onOverrideC0Change = { rlOverrideC0Text = it }
                )
            }
        }

        // 5. Wet-Lab Adsorbent Dose & Equilibrium Predictor Card
        item(key = "dose_predictor") {
            DoseAndEquilibriumPredictorCard(
                experiment = experiment,
                activeResult = activeResult,
                fitSuite = fitSuite,
                defaultC0 = experimentC0s.maxOrNull() ?: IsothermMath.computeSortedPoints(experiment).maxOfOrNull { it.ce } ?: 100.0
            )
        }

        // 6. IUPAC/Lima Standard Dimensionless K°eq & Van 't Hoff Bridge Card
        item(key = "thermo_bridge") {
            VanTHoffBridgeCard(
                thermo = thermoResult,
                tempK = fitSuite.temperatureK,
                concUnit = fitSuite.concUnit,
                hasMolarMass = fitSuite.molarMassGmol != null && fitSuite.molarMassGmol > 0.0,
                onGoToDataTab = onGoToDataTab,
                onSendToVanTHoff = { t ->
                    onSendToVanTHoff(t.tempK, t.kEqDimensionless, t.sourceModel.shortName)
                }
            )
        }

        item(key = "bottom_pad") { Spacer(Modifier.height(24.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelParamsSummaryCard(
    rank: Int,
    result: IsothermFitResult,
    onCopyParam: (String) -> Unit
) {
    val accent = result.model.curveColor()
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (rank == 1) ScienceEmerald.copy(alpha = 0.16f) else Color(0xFFF3F4F6)
                ) {
                    Text(
                        text = "#$rank",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (rank == 1) Color(0xFF047857) else TextDark,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = result.model.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = result.model.categoryTag,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }

            // Equation pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = result.model.equationLabel,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextDark,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            // Compact goodness-of-fit metric pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricChip("R²", fmtFixed(result.r2, 4))
                MetricChip("Adj R²", fmtFixed(result.adjR2, 4))
                MetricChip("AIC", fmtFixed(result.aic, 1))
                MetricChip("AICc", fmtFixed(result.aicc, 1))
                MetricChip("RMSE", AdsorptionIsothermEngine.formatParam(result.rmse))
                MetricChip("χ²", AdsorptionIsothermEngine.formatParam(result.chiSq))
                MetricChip("Weight", "${fmtFixed(result.akaikeWeightPct, 1)}%")
            }

            HorizontalDivider(color = Color(0xFFE5E7EB))

            Text(
                text = "Fitted Parameters (tap icon to copy)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            result.params.forEach { param ->
                val copyText = "${param.symbol} = ${param.formattedValue} ${param.unit}".trim()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${param.symbol}  ·  ${param.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = param.formattedValue,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                            Text(
                                text = param.unit,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF6B7280)
                            )
                        }
                    }
                    IconButton(
                        onClick = { onCopyParam(copyText) },
                        modifier = Modifier.testTag("isotherm_copy_param_${param.symbol.lowercase()}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy ${param.symbol}",
                            tint = PrimaryPurple,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricChip(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFFF3F4F6)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 10.sp, color = Color(0xFF6B7280), fontWeight = FontWeight.Medium)
            Text(value, fontSize = 11.sp, color = TextDark, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MechanismInsightCard(
    insight: IsothermMechanismInsight,
    missingMwAction: (() -> Unit)?
) {
    val (bg, fg) = badgeToneColors(insight.tone)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = insight.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(shape = RoundedCornerShape(8.dp), color = bg) {
                    Text(
                        text = insight.badge,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            insight.highlightValue?.let { highlight ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bg.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = highlight,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            insight.points.forEach { pt ->
                Text(
                    text = "• $pt",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (missingMwAction != null) {
                Button(
                    onClick = missingMwAction,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Set Adsorbate Mw on Data Tab", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SeparationFactorCard(
    rlResult: SeparationFactorResult?,
    concUnitLabel: String,
    overrideC0Text: String,
    onOverrideC0Change: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("isotherm_rl_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Langmuir Separation Factor (RL)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Text(
                        text = "RL = 1 / (1 + KL·C₀)",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (rlResult != null) {
                    val (bg, fg) = badgeToneColors(rlResult.tone)
                    Surface(shape = RoundedCornerShape(8.dp), color = bg) {
                        Text(
                            text = rlResult.badge,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = fg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (rlResult != null) {
                val rlText = if (rlResult.isSingleValue) {
                    AdsorptionIsothermEngine.formatParam(rlResult.rlAtC0Min)
                } else {
                    "${AdsorptionIsothermEngine.formatParam(rlResult.rlAtC0Max)} – ${AdsorptionIsothermEngine.formatParam(rlResult.rlAtC0Min)}"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RL = $rlText",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Text(
                        text = if (rlResult.isSingleValue) {
                            "at C₀ = ${AdsorptionIsothermEngine.formatParam(rlResult.c0Min)} $concUnitLabel"
                        } else {
                            "C₀: ${AdsorptionIsothermEngine.formatParam(rlResult.c0Min)}–${AdsorptionIsothermEngine.formatParam(rlResult.c0Max)} $concUnitLabel"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = rlResult.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Direct Ce/qe mode has no C₀ column. Enter a test C₀ below to compute RL.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = overrideC0Text,
                onValueChange = onOverrideC0Change,
                label = { Text("Optional test C₀ ($concUnitLabel)", fontSize = 12.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("isotherm_rl_c0_input")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DoseAndEquilibriumPredictorCard(
    experiment: IsothermExperiment,
    activeResult: IsothermFitResult,
    fitSuite: IsothermFitSuite,
    defaultC0: Double
) {
    var mode by remember { mutableStateOf(DosePredictorMode.REQUIRED_DOSE) }
    var c0Text by remember(experiment.id) { mutableStateOf(IsothermMath.formatCompact(defaultC0, 2)) }
    var volumeText by remember(experiment.id) { mutableStateOf(experiment.volumeText.ifBlank { "50" }) }
    var volumeUnit by remember(experiment.id) { mutableStateOf(experiment.volumeUnitEnum()) }
    var targetRemovalText by remember(experiment.id) { mutableStateOf("90") }
    var massText by remember(experiment.id) { mutableStateOf(experiment.massText.ifBlank { "25" }) }
    var massUnit by remember(experiment.id) { mutableStateOf(experiment.massUnitEnum()) }

    val c0 = IsothermMath.parseDouble(c0Text) ?: 0.0
    val volL = (IsothermMath.parseDouble(volumeText) ?: 0.0).let { volumeUnit.toLiters(it) }
    val targetR = IsothermMath.parseDouble(targetRemovalText) ?: 0.0
    val massG = (IsothermMath.parseDouble(massText) ?: 0.0).let { massUnit.toGrams(it) }

    val doseRes = remember(activeResult, c0, volL, targetR, fitSuite) {
        IsothermThermoEngine.computeRequiredDose(
            result = activeResult,
            c0 = c0,
            volumeL = volL,
            targetRemovalPct = targetR,
            temperatureK = fitSuite.temperatureK,
            concUnit = fitSuite.concUnit,
            capUnit = fitSuite.capacityUnit,
            molarMassGmol = fitSuite.molarMassGmol
        )
    }

    val eqRes = remember(activeResult, c0, volL, massG, fitSuite) {
        IsothermThermoEngine.predictEquilibrium(
            result = activeResult,
            c0 = c0,
            volumeL = volL,
            massGrams = massG,
            temperatureK = fitSuite.temperatureK,
            concUnit = fitSuite.concUnit,
            capUnit = fitSuite.capacityUnit,
            molarMassGmol = fitSuite.molarMassGmol
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("isotherm_dose_predictor_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Adsorbent Dose & Equilibrium Predictor",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )
            Text(
                text = "Using ${activeResult.model.displayName} fit",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                DosePredictorMode.entries.forEachIndexed { idx, option ->
                    SegmentedButton(
                        selected = mode == option,
                        onClick = { mode = option },
                        shape = SegmentedButtonDefaults.itemShape(idx, DosePredictorMode.entries.size),
                        label = {
                            Text(
                                text = option.label,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (mode == option) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("isotherm_dose_mode_${option.name.lowercase()}")
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = c0Text,
                    onValueChange = { c0Text = it },
                    label = { Text("C₀ (${fitSuite.concUnit.label})", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = volumeText,
                    onValueChange = { volumeText = it },
                    label = { Text("Volume V (${volumeUnit.label})", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("V unit:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IsothermVolumeUnit.entries.forEach { u ->
                    FilterChip(
                        selected = volumeUnit == u,
                        onClick = { volumeUnit = u },
                        label = { Text(u.label, fontSize = 11.sp) }
                    )
                }
            }

            if (mode == DosePredictorMode.REQUIRED_DOSE) {
                OutlinedTextField(
                    value = targetRemovalText,
                    onValueChange = { targetRemovalText = it },
                    label = { Text("Target Removal (%)", fontSize = 12.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (doseRes != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ScienceEmerald.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, ScienceEmerald.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Required Mass: ${AdsorptionIsothermEngine.formatParam(doseRes.requiredMassMg)} mg (${AdsorptionIsothermEngine.formatParam(doseRes.requiredMassGrams)} g)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF065F46)
                            )
                            Text(
                                text = "Dosage: ${AdsorptionIsothermEngine.formatParam(doseRes.dosageGPerL)} g/L",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF047857)
                            )
                            Text(
                                text = "Target Ce = ${AdsorptionIsothermEngine.formatParam(doseRes.targetCe)} ${fitSuite.concUnit.label} · Predicted qe = ${AdsorptionIsothermEngine.formatParam(doseRes.predictedQe)} ${fitSuite.capacityUnit.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextDark
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Enter valid C₀ > 0, V > 0, and target removal between 0 and 100% (with Mw if concentration and capacity units differ).",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB45309)
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = massText,
                        onValueChange = { massText = it },
                        label = { Text("Adsorbent Mass m (${massUnit.label})", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    IsothermMassUnit.entries.forEach { u ->
                        FilterChip(
                            selected = massUnit == u,
                            onClick = { massUnit = u },
                            label = { Text(u.label, fontSize = 11.sp) }
                        )
                    }
                }
                if (eqRes != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ScienceTeal.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, ScienceTeal.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Predicted Removal: ${fmtFixed(eqRes.removalPct, 2)}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF115E59)
                            )
                            Text(
                                text = "Equilibrium Ce = ${AdsorptionIsothermEngine.formatParam(eqRes.eqCe)} ${fitSuite.concUnit.label}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TextDark
                            )
                            Text(
                                text = "Loading qe = ${AdsorptionIsothermEngine.formatParam(eqRes.eqQe)} ${fitSuite.capacityUnit.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextDark
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Enter valid C₀ > 0, V > 0, and m > 0 to solve the mass-balance intersection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB45309)
                    )
                }
            }
        }
    }
}

@Composable
private fun VanTHoffBridgeCard(
    thermo: StandardAdsorptionThermo?,
    tempK: Double,
    concUnit: IsothermConcUnit,
    hasMolarMass: Boolean,
    onGoToDataTab: () -> Unit,
    onSendToVanTHoff: (StandardAdsorptionThermo) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("isotherm_vanthoff_bridge_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF4F378B), Color(0xFF0F766E))
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Adsorption Thermodynamics (Van 't Hoff Bridge)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                if (thermo != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dimensionless K°eq", fontSize = 11.sp, color = Color.White.copy(alpha = 0.78f))
                            Text(
                                text = AdsorptionIsothermEngine.formatScientific(thermo.kEqDimensionless),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ΔG° at ${fmtFixed(thermo.tempK, 2)} K", fontSize = 11.sp, color = Color.White.copy(alpha = 0.78f))
                            Text(
                                text = "${fmtFixed(thermo.deltaGKjMol, 2)} kJ/mol",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (thermo.spontaneous) Color(0xFFA7F3D0) else Color(0xFFFDE68A)
                            )
                        }
                    }

                    Text(
                        text = "IUPAC/Lima standard state: K°eq = ${thermo.sourceModel.shortName} ${thermo.sourceParamSymbol}(L/mol) × C° (C° = 1 mol/L). ΔG° = −R·T·ln(K°eq).",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.85f)
                    )

                    Button(
                        onClick = { onSendToVanTHoff(thermo) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF4F378B)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("isotherm_send_vanthoff_button")
                    ) {
                        Text(
                            text = "+ Send (T, K°eq) to Van 't Hoff",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = Color(0xFFFDE68A),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (concUnit == IsothermConcUnit.MG_L && !hasMolarMass) {
                                "Enter the adsorbate Molar Mass (Mw in g/mol) on the Data tab to convert KL (L/mg) to dimensionless K°eq (C° = 1 mol/L) at ${fmtFixed(tempK, 2)} K."
                            } else {
                                "A converged Langmuir, Sips, Toth, or Jovanovic fit is required to compute standard dimensionless K°eq."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                    if (concUnit == IsothermConcUnit.MG_L && !hasMolarMass) {
                        Button(
                            onClick = onGoToDataTab,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF4F378B)
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Set Mw on Data Tab", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

private fun badgeToneColors(tone: IsothermBadgeTone): Pair<Color, Color> = when (tone) {
    IsothermBadgeTone.EMERALD -> Color(0xFFDCFCE7) to Color(0xFF166534)
    IsothermBadgeTone.TEAL -> Color(0xFFCCFBF1) to Color(0xFF115E59)
    IsothermBadgeTone.AMBER -> Color(0xFFFEF3C7) to Color(0xFF92400E)
    IsothermBadgeTone.PURPLE -> Color(0xFFEDE9FE) to Color(0xFF5B21B6)
    IsothermBadgeTone.RED -> Color(0xFFFEE2E2) to Color(0xFF991B1B)
}

private fun fmtFixed(v: Double, decimals: Int): String =
    if (!v.isFinite()) "—" else String.format(Locale.US, "%.${decimals}f", v)
