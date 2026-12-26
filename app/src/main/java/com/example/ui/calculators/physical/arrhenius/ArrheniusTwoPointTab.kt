package com.example.ui.calculators.physical.arrhenius

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArrheniusTwoPointTab(
    state: ArrheniusUiState,
    viewModel: ArrheniusViewModel,
    onCopy: (String, String) -> Unit,
    onSendToEyring: () -> Unit = {},
    onOpenKissinger: () -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Sub-mode selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ArrheniusTwoPointMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.twoPointMode == mode,
                    onClick = { viewModel.setTwoPointMode(mode) },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("two_point_mode_${mode.name.lowercase()}")
                )
            }
        }

        // Unit selectors
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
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
                        text = "Temperature Unit",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArrheniusTempUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = state.tempUnit == unit,
                                onClick = { viewModel.setTempUnit(unit) },
                                label = { Text(unit.label) }
                            )
                        }
                    }
                }

                Text(
                    text = "Rate Constant (k) Unit",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    RateConstantUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = state.rateUnit == unit,
                            onClick = { viewModel.setRateUnit(unit) },
                            label = { Text(unit.label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }
        }

        // Classic reaction presets
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            item {
                AssistChip(
                    onClick = {
                        viewModel.loadPreset(103.0, 25.0, 3.46e-5, 45.0, RateConstantUnit.PER_SECOND)
                    },
                    label = { Text("N₂O₅ Decomposition") }
                )
            }
            item {
                AssistChip(
                    onClick = {
                        viewModel.loadPreset(272.0, 470.0, 1.1e-4, 500.0, RateConstantUnit.PER_SECOND)
                    },
                    label = { Text("Cyclopropane Isom.") }
                )
            }
            item {
                AssistChip(
                    onClick = {
                        viewModel.loadPreset(108.0, 25.0, 1.2e-4, 35.0, RateConstantUnit.PER_SECOND)
                    },
                    label = { Text("Sucrose Hydrolysis") }
                )
            }
            item {
                AssistChip(
                    onClick = {
                        viewModel.loadPreset(29.0, 20.0, 3.5e7, 37.0, RateConstantUnit.PER_MOLAR_SECOND)
                    },
                    label = { Text("Catalase H₂O₂") }
                )
            }
        }

        // Inputs Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = state.t1Text,
                        onValueChange = viewModel::onT1Changed,
                        label = { Text("T₁ (${state.tempUnit.label})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("arrhenius_t1_input")
                    )
                    OutlinedTextField(
                        value = state.k1Text,
                        onValueChange = viewModel::onK1Changed,
                        label = { Text("k₁ (${state.rateUnit.label})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("arrhenius_k1_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = state.t2Text,
                        onValueChange = viewModel::onT2Changed,
                        label = { Text("T₂ (${state.tempUnit.label})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("arrhenius_t2_input")
                    )

                    if (state.twoPointMode == ArrheniusTwoPointMode.CALCULATE_EA) {
                        OutlinedTextField(
                            value = state.k2Text,
                            onValueChange = viewModel::onK2Changed,
                            label = { Text("k₂ (${state.rateUnit.label})") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("arrhenius_k2_input")
                        )
                    } else {
                        OutlinedTextField(
                            value = state.eaInputText,
                            onValueChange = viewModel::onEaInputChanged,
                            label = { Text("Ea (kJ/mol)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("arrhenius_ea_input")
                        )
                    }
                }
            }
        }

        // Output Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("two_point_result_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (state.twoPointMode == ArrheniusTwoPointMode.CALCULATE_EA) {
                        "2-Point Arrhenius Output"
                    } else {
                        "Predicted Rate Constant k₂"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )

                val err = state.twoPointError
                val eaRes = state.twoPointEaResult
                val k2Res = state.predictK2Result

                if (err != null) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (state.twoPointMode == ArrheniusTwoPointMode.CALCULATE_EA && eaRes != null) {
                    ResultCopyRow(
                        label = "Activation Energy (Ea)",
                        value = String.format(Locale.US, "%.2f kJ/mol", eaRes.eaKjPerMol),
                        secondary = String.format(Locale.US, "%.2f kcal/mol · %.3f eV", eaRes.eaKcalPerMol, eaRes.eaEv),
                        onCopy = { onCopy(String.format(Locale.US, "%.2f", eaRes.eaKjPerMol), "Ea (kJ/mol)") }
                    )
                    if (eaRes.preExpFactorA != null) {
                        ResultCopyRow(
                            label = "Pre-exponential Factor (A)",
                            value = String.format(Locale.US, "%.3e %s", eaRes.preExpFactorA, state.rateUnit.label),
                            secondary = String.format(Locale.US, "ln(A) = %.3f", eaRes.lnA),
                            onCopy = { onCopy(String.format(Locale.US, "%.3e", eaRes.preExpFactorA), "Factor A") }
                        )
                    } else {
                        ResultCopyRow(
                            label = "ln(A)",
                            value = String.format(Locale.US, "%.3f", eaRes.lnA),
                            secondary = "A exceeds floating-point range",
                            onCopy = { onCopy(String.format(Locale.US, "%.3f", eaRes.lnA), "ln(A)") }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f))
                    Text(
                        text = eaRes.explanation,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                    )
                } else if (state.twoPointMode == ArrheniusTwoPointMode.PREDICT_K2 && k2Res != null) {
                    ResultCopyRow(
                        label = "Predicted k₂ at T₂",
                        value = String.format(Locale.US, "%.4e %s", k2Res.predictedK2, state.rateUnit.label),
                        secondary = String.format(Locale.US, "%.2f× vs k₁", k2Res.ratio),
                        onCopy = { onCopy(String.format(Locale.US, "%.4e", k2Res.predictedK2), "k₂") }
                    )
                    if (k2Res.preExpFactorA != null) {
                        ResultCopyRow(
                            label = "Implied Factor (A)",
                            value = String.format(Locale.US, "%.3e %s", k2Res.preExpFactorA, state.rateUnit.label),
                            secondary = String.format(Locale.US, "ln(A) = %.3f", k2Res.lnA),
                            onCopy = { onCopy(String.format(Locale.US, "%.3e", k2Res.preExpFactorA), "Factor A") }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f))
                    Text(
                        text = k2Res.explanation,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                    )
                }
            }
        }

        if (state.twoPointError == null &&
            ((state.twoPointMode == ArrheniusTwoPointMode.CALCULATE_EA && state.twoPointEaResult != null) ||
                (state.twoPointMode == ArrheniusTwoPointMode.PREDICT_K2 && state.predictK2Result != null))
        ) {
            CrossToolActionSection(
                pointCount = 2,
                onSendToEyring = onSendToEyring,
                onOpenKissinger = onOpenKissinger
            )
        }
    }
}

@Composable
private fun ResultCopyRow(
    label: String,
    value: String,
    secondary: String,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = secondary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )
        }
        IconButton(onClick = onCopy) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy $label",
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}
