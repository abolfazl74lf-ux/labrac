package com.example.ui.calculators.physical.kinetics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.calculators.physical.thermal.KineticRateToArrheniusPayload
import com.example.ui.calculators.physical.thermal.ThermalKineticsBridge
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale

private enum class PredictorMode(val label: String) {
    FIND_Y("Find Y at time t"),
    FIND_T("Find t for % conv.")
}

/**
 * Tab 3 ("Half-Life & Constants") of the Kinetics Model Fitter:
 * 1. Selected model chip switcher + Equation & goodness-of-fit card + Mechanistic interpretation
 * 2. Hero 3-metric readout (t½, t₉₀%, r₀) + Full fitted parameters table with 1-tap copy
 * 3. Interactive forward/inverse model predictor
 * 4. 1-click "(T, k)" handoff to Arrhenius & Activation Energy via ThermalKineticsBridge
 * 5. Collapsible Classic Theoretical Rate Law quick calculator (0th / 1st / 2nd Order)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KineticHalfLifeTab(
    experiment: KineticExperiment,
    fitResult: KineticFitSuiteResult?,
    selectedModelType: KineticModelType?,
    onSelectModel: (KineticModelType) -> Unit,
    onUpdateTempText: (String) -> Unit,
    onOpenFitTab: () -> Unit,
    onSendToArrhenius: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (fitResult !is KineticFitSuiteResult.Success) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = null,
                            tint = PrimaryPurple,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Fit Models to Inspect Constants",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Text(
                            text = "Run the 12-model fit on Tab 2 to unlock fitted equations, half-life metrics, predictions, and Arrhenius handoff.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onOpenFitTab,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                        ) {
                            Text("Go to Fit & AIC")
                        }
                    }
                }
            } else {
                val ranked = fitResult.modelsRankedByAicc
                val activeRankIdx = ranked.indexOfFirst { it.modelType == selectedModelType }
                    .let { if (it >= 0) it else 0 }
                val activeFit = ranked[activeRankIdx]
                val activeRank = activeRankIdx + 1

                // 1. Model Switcher Horizontal Chip Strip
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Inspect Fitted Model",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ranked.forEachIndexed { idx, model ->
                            val isSelected = model.modelType == activeFit.modelType
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectModel(model.modelType) },
                                label = {
                                    Text(
                                        text = "#${idx + 1} ${model.modelType.shortName}",
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                modifier = Modifier.testTag("halflife_model_chip_${model.modelType.name.lowercase()}")
                            )
                        }
                    }
                }

                // 1b. Equation, Goodness-of-Fit Pills & Mechanistic Interpretation Card
                EquationAndMechanismCard(
                    fit = activeFit,
                    rank = activeRank,
                    mode = fitResult.mode
                )

                // 2. Hero Constants & Half-Life Readout + Parameters Table
                HeroConstantsAndParametersCard(
                    fit = activeFit,
                    timeUnit = fitResult.timeUnit,
                    yUnit = fitResult.yUnit,
                    onCopyText = { text, label ->
                        copyKineticText(context, label, text)
                        onShowMessage("$label copied")
                    }
                )

                // 3. Interactive Model Predictor
                ModelPredictorCard(
                    fit = activeFit,
                    fitResult = fitResult
                )

                // 4. 1-Click Arrhenius Handoff Card
                ArrheniusHandoffCard(
                    experiment = experiment,
                    fit = activeFit,
                    onUpdateTempText = onUpdateTempText,
                    onSendToArrhenius = { tempK, kVal, kLabel ->
                        val mappedUnit = mapKineticTimeUnitToArrheniusRateUnit(fitResult.timeUnit)
                        ThermalKineticsBridge.sendKineticRateToArrhenius(
                            KineticRateToArrheniusPayload(
                                tempKelvin = tempK,
                                rateConstant = kVal,
                                rateUnit = mappedUnit,
                                sourceExperimentName = experiment.name,
                                modelName = activeFit.modelType.shortName
                            )
                        )
                        onSendToArrhenius(kLabel)
                    },
                    onShowMessage = onShowMessage
                )
            }

            // 5. Collapsible Classic Theoretical Rate Law Quick Calculator
            ClassicTheoreticalRateLawCard(
                timeUnitLabel = experiment.timeUnit.label,
                yUnitLabel = experiment.yUnit.label
            )

            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EquationAndMechanismCard(
    fit: KineticModelFitResult,
    rank: Int,
    mode: KineticDataMode
) {
    val evidence = classifyAkaikeEvidence(fit.deltaAicc)
    val badgeColor = if (rank == 1) ScienceEmerald else PrimaryPurple

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("halflife_equation_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = badgeColor) {
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fit.modelType.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Text(
                        text = "${fit.modelType.category} · p = ${fit.parameterCount} params",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Formula box
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = PrimaryPurple.copy(alpha = 0.07f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = fit.equationText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = PrimaryPurple,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            // Goodness-of-fit pills
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InfoPill("R²", String.format(Locale.US, "%.4f", fit.rSquared))
                InfoPill("Adj R²", String.format(Locale.US, "%.4f", fit.rSquaredAdjusted))
                InfoPill("AIC", String.format(Locale.US, "%.1f", fit.aic))
                InfoPill("AICc", String.format(Locale.US, "%.1f", fit.aicc))
                InfoPill("RMSE", formatKineticValue(fit.rmse))
                InfoPill(
                    label = "Weight",
                    value = "${String.format(Locale.US, "%.0f", fit.akaikeWeightPercent)}% (${evidence.label})",
                    bgColor = if (rank == 1) Color(0xFFDCFCE7) else BackgroundLight,
                    fgColor = if (rank == 1) ScienceEmerald else TextDark
                )
            }

            // Mechanistic Interpretation Callout
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF0FDFA),
                border = BorderStroke(1.dp, ScienceTeal.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Science,
                        contentDescription = null,
                        tint = ScienceTeal,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Mechanistic Interpretation",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ScienceTeal
                        )
                        Text(
                            text = buildMechanisticInterpretation(fit, mode),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF134E4A)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroConstantsAndParametersCard(
    fit: KineticModelFitResult,
    timeUnit: KineticTimeUnit,
    yUnit: KineticYUnit,
    onCopyText: (text: String, label: String) -> Unit
) {
    val tHalfSecondary = formatSecondaryTimeConversion(fit.halfLife, timeUnit)
    val t90Secondary = formatSecondaryTimeConversion(fit.t90, timeUnit)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("halflife_hero_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Key Kinetic Metrics",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )

            // Prominent 3-metric hero row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroMetricTile(
                    title = "Half-Life (t½)",
                    value = fit.halfLife?.let { "${formatKineticValue(it)} ${timeUnit.label}" } ?: "—",
                    secondary = tHalfSecondary?.let { "($it)" } ?: "—",
                    accentColor = PrimaryPurple,
                    modifier = Modifier.weight(1f)
                )
                HeroMetricTile(
                    title = "90% Time (t₉₀%)",
                    value = fit.t90?.let { "${formatKineticValue(it)} ${timeUnit.label}" } ?: "—",
                    secondary = t90Secondary?.let { "($it)" } ?: "—",
                    accentColor = ScienceTeal,
                    modifier = Modifier.weight(1f)
                )
                HeroMetricTile(
                    title = "Initial Rate (r₀)",
                    value = fit.initialRate?.let { formatKineticValue(it) } ?: "∞ / n/a",
                    secondary = if (fit.initialRate != null) "${yUnit.label}/${timeUnit.label}" else "Singular at t=0",
                    accentColor = ScienceEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Full Fitted Parameters Table
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Fitted Parameters",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                OutlinedButton(
                    onClick = {
                        val allText = fit.parameters.joinToString("\n") { p ->
                            val unit = if (p.unit == "—") "" else " ${p.unit}"
                            "${p.symbol} (${p.name}) = ${formatKineticValue(p.value)}$unit"
                        }
                        onCopyText(allText, "All ${fit.modelType.shortName} parameters")
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("copy_all_parameters_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy All", style = MaterialTheme.typography.labelSmall)
                }
            }

            fit.parameters.forEach { param ->
                val unitPart = if (param.unit == "—") "" else " ${param.unit}"
                val formatted = formatKineticValue(param.value)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BackgroundLight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${param.symbol}  ·  ${param.name}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                            Text(
                                text = "$formatted$unitPart",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryPurple
                            )
                        }
                        IconButton(
                            onClick = {
                                onCopyText("$formatted$unitPart", "${param.symbol}")
                            },
                            modifier = Modifier.testTag("copy_param_${param.symbol}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy ${param.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetricTile(
    title: String,
    value: String,
    secondary: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accentColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = secondary,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelPredictorCard(
    fit: KineticModelFitResult,
    fitResult: KineticFitSuiteResult.Success
) {
    var mode by remember { mutableStateOf(PredictorMode.FIND_Y) }
    var timeInput by remember(fit.modelType) {
        mutableStateOf(
            fit.halfLife?.let { formatKineticValue(it) }
                ?: fitResult.rawTimes.maxOrNull()?.let { formatKineticValue(it * 0.5) }
                ?: "10"
        )
    }
    var conversionInput by remember { mutableStateOf("90") }

    val rawFirstY = fitResult.rawValues.firstOrNull() ?: 1.0
    val rawMaxY = fitResult.rawValues.maxOrNull() ?: 1.0
    val rawMaxT = fitResult.rawTimes.maxOrNull() ?: 10.0

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kinetic_predictor_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoGraph,
                    contentDescription = null,
                    tint = PrimaryPurple,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Predict From Fitted Model",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PredictorMode.entries.forEach { pm ->
                    FilterChip(
                        selected = mode == pm,
                        onClick = { mode = pm },
                        label = { Text(pm.label, maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("predictor_mode_${pm.name.lowercase()}")
                    )
                }
            }

            if (mode == PredictorMode.FIND_Y) {
                OutlinedTextField(
                    value = timeInput,
                    onValueChange = { timeInput = it },
                    label = { Text("Target Time t (${fitResult.timeUnit.label})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("predictor_time_input")
                )
                val targetT = timeInput.trim().replace(',', '.').toDoubleOrNull()
                val pred = targetT?.let {
                    predictFromFittedModel(fit, fitResult.mode, fitResult.yUnit, rawFirstY, rawMaxY, it)
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BackgroundLight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (pred != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Predicted ŷ(t)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${formatKineticValue(pred.predictedY)} ${fitResult.yUnit.label}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryPurple
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Conversion",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", pred.conversionPercent)}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ScienceEmerald
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Enter a valid non-negative time t.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = conversionInput,
                    onValueChange = { conversionInput = it },
                    label = { Text("Target Conversion (%)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("predictor_conversion_input")
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("50", "75", "90", "99").forEach { pct ->
                        SuggestionChip(
                            onClick = { conversionInput = pct },
                            label = { Text("$pct%") }
                        )
                    }
                }
                val targetPct = conversionInput.trim().replace(',', '.').toDoubleOrNull()
                val reqTime = targetPct?.let {
                    solveTimeForConversion(fit, fitResult.mode, fitResult.yUnit, rawFirstY, rawMaxY, rawMaxT, it)
                }
                val reqSecondary = formatSecondaryTimeConversion(reqTime, fitResult.timeUnit)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BackgroundLight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (reqTime != null) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Required Time for ${String.format(Locale.US, "%.1f", targetPct ?: 0.0)}% Conversion",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${formatKineticValue(reqTime)} ${fitResult.timeUnit.label}" +
                                    (reqSecondary?.let { "  ($it)" } ?: ""),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ScienceTeal
                            )
                        }
                    } else {
                        Text(
                            text = "Enter a conversion between 0% and 100% reachable by this model.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArrheniusHandoffCard(
    experiment: KineticExperiment,
    fit: KineticModelFitResult,
    onUpdateTempText: (String) -> Unit,
    onSendToArrhenius: (tempKelvin: Double, kValue: Double, kLabel: String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val primaryK = extractPrimaryRateConstant(fit)
    val tempParsed = experiment.tempText.trim().replace(',', '.').toDoubleOrNull()
    val tempKelvin = tempParsed?.let {
        if (experiment.tempUnit == KineticTempUnit.CELSIUS) it + 273.15 else it
    }
    val canSend = primaryK != null && primaryK.value > 0.0 && tempKelvin != null && tempKelvin > 0.0

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF7ED)),
        border = BorderStroke(1.2.dp, Color(0xFFEA580C).copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("arrhenius_handoff_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Thermostat,
                    contentDescription = null,
                    tint = Color(0xFFC2410C),
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Arrhenius & Activation Energy Bridge",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF9A3412)
                    )
                    Text(
                        text = "Fit runs at 4–5 temperatures and build your ln(k) vs 1/T plot without retyping.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFC2410C)
                    )
                }
            }

            if (primaryK != null) {
                val unitPart = if (primaryK.unit == "—") "" else " ${primaryK.unit}"
                Text(
                    text = "Active constant: ${primaryK.symbol} = ${formatKineticValue(primaryK.value)}$unitPart",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextDark
                )
            }

            OutlinedTextField(
                value = experiment.tempText,
                onValueChange = onUpdateTempText,
                label = { Text("Run Temperature T (${experiment.tempUnit.label})") },
                placeholder = { Text("e.g., 25") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("arrhenius_handoff_temp_input")
            )

            Button(
                onClick = {
                    if (primaryK == null || primaryK.value <= 0.0) {
                        onShowMessage("Selected model has no positive rate constant to send.")
                    } else if (tempKelvin == null || tempKelvin <= 0.0) {
                        onShowMessage("Enter a valid run temperature T above absolute zero.")
                    } else {
                        onSendToArrhenius(tempKelvin, primaryK.value, primaryK.symbol)
                    }
                },
                enabled = canSend,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("send_k_to_arrhenius_button")
            ) {
                Text("Send Rate Constant (k) to Arrhenius", fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ClassicTheoreticalRateLawCard(
    timeUnitLabel: String,
    yUnitLabel: String
) {
    var expanded by remember { mutableStateOf(false) }
    var order by remember { mutableStateOf(TheoreticalRateOrder.FIRST) }
    var a0Text by remember { mutableStateOf("1.0") }
    var kText by remember { mutableStateOf("0.05") }
    var tText by remember { mutableStateOf("10") }

    val result = remember(order, a0Text, kText, tText) {
        val a0 = a0Text.trim().replace(',', '.').toDoubleOrNull()
        val k = kText.trim().replace(',', '.').toDoubleOrNull()
        val t = tText.trim().replace(',', '.').toDoubleOrNull()
        if (a0 != null && k != null && t != null) computeTheoreticalRateLaw(order, a0, k, t) else null
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("classic_rate_law_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Calculate,
                        contentDescription = null,
                        tint = PrimaryPurple,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Quick Theoretical Calculator (0th / 1st / 2nd Order)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TheoreticalRateOrder.entries.forEach { ord ->
                            FilterChip(
                                selected = order == ord,
                                onClick = { order = ord },
                                label = { Text("${ord.label} Order") },
                                modifier = Modifier.testTag("classic_order_${ord.name.lowercase()}")
                            )
                        }
                    }

                    Text(
                        text = order.formula,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = PrimaryPurple
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = a0Text,
                            onValueChange = { a0Text = it },
                            label = { Text("[A]₀ ($yUnitLabel)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = kText,
                            onValueChange = { kText = it },
                            label = { Text("k") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = tText,
                            onValueChange = { tText = it },
                            label = { Text("t ($timeUnitLabel)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (result != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BackgroundLight,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("[A]t", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "${formatKineticValue(result.remainingA)} $yUnitLabel",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = TextDark
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Conv.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "${String.format(Locale.US, "%.1f", result.conversionPercent)}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = ScienceEmerald
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("t½", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        result.halfLife?.let { "${formatKineticValue(it)} $timeUnitLabel" } ?: "—",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryPurple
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
private fun InfoPill(
    label: String,
    value: String,
    bgColor: Color = BackgroundLight,
    fgColor: Color = TextDark
) {
    Surface(shape = RoundedCornerShape(8.dp), color = bgColor) {
        Text(
            text = "$label $value",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun copyKineticText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}
