package com.example.ui.calculators.physical.thermo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark

@Composable
fun VanTHoffTabContent(
    state: ThermodynamicsUiState,
    viewModel: ThermodynamicsViewModel,
    onSendMultiPointToGibbs: () -> Unit,
    onSendTwoPointToGibbs: () -> Unit
) {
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
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vanthoff_mode_selector")
            ) {
                VanTHoffMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = state.vanTHoffMode == mode,
                        onClick = { viewModel.setVanTHoffMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(idx, VanTHoffMode.entries.size),
                        label = {
                            Text(
                                text = mode.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (state.vanTHoffMode == mode) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("vanthoff_mode_${mode.name.lowercase()}")
                    )
                }
            }

            when (state.vanTHoffMode) {
                VanTHoffMode.MULTI_POINT -> MultiPointVanTHoffSection(
                    state = state,
                    viewModel = viewModel,
                    onSendToGibbs = onSendMultiPointToGibbs
                )
                VanTHoffMode.TWO_POINT -> TwoPointVanTHoffSection(
                    state = state,
                    viewModel = viewModel,
                    onSendToGibbs = onSendTwoPointToGibbs
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiPointVanTHoffSection(
    state: ThermodynamicsUiState,
    viewModel: ThermodynamicsViewModel,
    onSendToGibbs: () -> Unit
) {
    var showSampleMenu by remember { mutableStateOf(false) }
    var showStepMath by remember { mutableStateOf(false) }

    state.vanTHoffImportBanner?.let { bannerMsg ->
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = ScienceEmerald.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, ScienceEmerald.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vanthoff_import_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = bannerMsg,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF065F46),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = viewModel::dismissVanTHoffImportBanner) {
                    Text("Dismiss", color = Color(0xFF065F46))
                }
            }
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vanthoff_data_table_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Experimental (T, Kₑq) Data",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                TextButton(
                    onClick = viewModel::resetVanTHoffMultiPoint,
                    modifier = Modifier.testTag("vanthoff_reset_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box {
                    OutlinedButton(
                        onClick = { showSampleMenu = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("vanthoff_load_sample_button")
                    ) {
                        Text("Load Sample", maxLines = 1)
                        Spacer(Modifier.width(2.dp))
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = showSampleMenu, onDismissRequest = { showSampleMenu = false }) {
                        VanTHoffSamples.all.forEach { sample ->
                            DropdownMenuItem(
                                text = { Text(sample.label, style = MaterialTheme.typography.bodyMedium) },
                                onClick = {
                                    viewModel.loadVanTHoffSample(sample)
                                    showSampleMenu = false
                                },
                                modifier = Modifier.testTag("vanthoff_sample_${sample.id}")
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = viewModel::addVanTHoffRow,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("vanthoff_add_point_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Point", maxLines = 1)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("#", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(20.dp), textAlign = TextAlign.Center)
                Text("T (${state.tempUnit.label})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("Kₑq (e.g., 2.45e3)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.25f))
                Spacer(Modifier.width(48.dp))
            }

            state.vanTHoffRows.forEachIndexed { index, row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${index + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(20.dp), textAlign = TextAlign.Center)
                    OutlinedTextField(
                        value = row.tempText,
                        onValueChange = { viewModel.onVanTHoffRowTempChanged(row.id, it) },
                        singleLine = true,
                        placeholder = { Text(state.tempUnit.label) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).testTag("vanthoff_row_temp_$index")
                    )
                    OutlinedTextField(
                        value = row.keqText,
                        onValueChange = { viewModel.onVanTHoffRowKeqChanged(row.id, it) },
                        singleLine = true,
                        placeholder = { Text("1.8e-4") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        textStyle = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1.25f).testTag("vanthoff_row_keq_$index")
                    )
                    IconButton(
                        onClick = { viewModel.removeVanTHoffRow(row.id) },
                        enabled = state.vanTHoffRows.size > 1,
                        modifier = Modifier.testTag("vanthoff_row_delete_$index")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete point ${index + 1}",
                            tint = if (state.vanTHoffRows.size > 1) Color(0xFFBE123C) else Color(0xFFCBD5E1)
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFFE2E8F0))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reference Temperature (Tᵣₑf)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = TextDark)
                    Text("Used to compute ΔG°(Tᵣₑf) = ΔH° − Tᵣₑf·ΔS°", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedTextField(
                    value = state.vanTHoffRefTempText,
                    onValueChange = viewModel::onVanTHoffRefTempChanged,
                    label = { Text(state.tempUnit.label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.width(120.dp).testTag("vanthoff_ref_temp_input")
                )
            }
        }
    }

    val res = state.vanTHoffResult
    if (res == null) {
        ErrorBanner(state.vanTHoffError ?: "Enter at least 2 valid (T, Keq) points to fit the Van 't Hoff plot.")
        return
    }

    val (r2Bg, r2Fg) = when {
        res.rSquared >= 0.995 -> Color(0xFFDCFCE7) to ScienceEmerald
        res.rSquared >= 0.98 -> Color(0xFFCCFBF1) to ScienceTeal
        else -> Color(0xFFFEF3C7) to Color(0xFFB45309)
    }

    val eu = state.energyUnit
    val tu = state.tempUnit
    val dHDisp = eu.fromKj(res.deltaHKj)
    val dHSeText = res.deltaHKjSe?.let { " ± ${ThermodynamicsEngine.formatFixed(eu.fromKj(it), 2)}" } ?: ""
    val dSDisp = eu.entropyFromJ(res.deltaSJ)
    val dSSeText = res.deltaSJSe?.let { " ± ${ThermodynamicsEngine.formatFixed(eu.entropyFromJ(it), 2)}" } ?: ""
    val dGRefDisp = eu.fromKj(res.deltaGRefKj)
    val tRefDisp = tu.fromKelvin(res.refTempK)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, r2Fg.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().testTag("vanthoff_results_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("OLS Regression Results (N = ${res.n})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                Surface(shape = RoundedCornerShape(999.dp), color = r2Bg, modifier = Modifier.testTag("vanthoff_r2_badge")) {
                    Text(
                        text = "R² = ${ThermodynamicsEngine.formatFixed(res.rSquared, 4)} · ${res.qualityLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = r2Fg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThermoResultRow("Enthalpy (ΔH°)", "${ThermodynamicsEngine.formatFixed(dHDisp, 2)}$dHSeText ${eu.enthalpyLabel}", if (res.deltaHKj > 0.0) Color(0xFFB45309) else ScienceTeal)
                ThermoResultRow("Entropy (ΔS°)", "${ThermodynamicsEngine.formatFixed(dSDisp, 2)}$dSSeText ${eu.entropyLabel}", TextDark)
                ThermoResultRow("ΔG° at ${ThermodynamicsEngine.formatFixed(tRefDisp, 1)} ${tu.label}", "${ThermodynamicsEngine.formatFixed(dGRefDisp, 2)} ${eu.enthalpyLabel}", if (res.deltaGRefKj < 0.0) ScienceEmerald else Color(0xFFBE123C))
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val (thermBg, thermFg) = when {
                    res.deltaHKj > 0.05 -> Color(0xFFFEF3C7) to Color(0xFFB45309)
                    res.deltaHKj < -0.05 -> Color(0xFFCCFBF1) to Color(0xFF0F766E)
                    else -> BackgroundLight to TextDark
                }
                Surface(shape = RoundedCornerShape(8.dp), color = thermBg) {
                    Text(res.thermicityLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = thermFg, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
                Surface(shape = RoundedCornerShape(8.dp), color = PrimaryPurple.copy(alpha = 0.1f)) {
                    Text(res.entropyLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = PrimaryPurple, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }

            Button(
                onClick = onSendToGibbs,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("send_vanthoff_to_gibbs_button")
            ) {
                Text("Send ΔH° & ΔS° to Gibbs Tab", fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }

            CollapsibleStepMath(showStepMath, { showStepMath = !showStepMath }, res.stepByStepMath, "vanthoff_step_math_toggle")
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Van 't Hoff Plot", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                Text(
                    text = "y = ${ThermodynamicsEngine.formatFixed(res.slopePer1000, 3)}x + ${ThermodynamicsEngine.formatFixed(res.intercept, 2)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryPurple
                )
            }
            Text("ln(Kₑq)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VanTHoffPlotCanvas(result = res)
            Text("1000 / T (K⁻¹)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TwoPointVanTHoffSection(
    state: ThermodynamicsUiState,
    viewModel: ThermodynamicsViewModel,
    onSendToGibbs: () -> Unit
) {
    var showStepMath by remember { mutableStateOf(false) }
    val eu = state.energyUnit
    val tu = state.tempUnit

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VanTHoffTwoPointSubMode.entries.forEach { subMode ->
                FilterChip(
                    selected = state.twoPointSubMode == subMode,
                    onClick = { viewModel.setTwoPointSubMode(subMode) },
                    label = { Text(subMode.label, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                    modifier = Modifier.testTag("vanthoff_2pt_${subMode.name.lowercase()}")
                )
            }
        }
        IconButton(onClick = viewModel::resetTwoPointVanTHoff, modifier = Modifier.testTag("vanthoff_2pt_reset_button")) {
            Icon(Icons.Default.Refresh, contentDescription = "Reset 2-Point Solver", tint = PrimaryPurple)
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = if (state.twoPointSubMode == VanTHoffTwoPointSubMode.PREDICT_K2) "Predict K₂ at Temperature T₂" else "Solve ΔH° & ΔS° from Two (T, Kₑq) Points",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )
            if (state.twoPointSubMode == VanTHoffTwoPointSubMode.PREDICT_K2) {
                OutlinedTextField(
                    value = state.twoPointDeltaHText,
                    onValueChange = viewModel::onTwoPointDeltaHChanged,
                    label = { Text("Enthalpy ΔH° (${eu.enthalpyLabel})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("vanthoff_2pt_deltah_input")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.twoPointT1Text,
                    onValueChange = viewModel::onTwoPointT1Changed,
                    label = { Text("T₁ (${tu.label})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).testTag("vanthoff_2pt_t1_input")
                )
                OutlinedTextField(
                    value = state.twoPointK1Text,
                    onValueChange = viewModel::onTwoPointK1Changed,
                    label = { Text("K₁") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    modifier = Modifier.weight(1f).testTag("vanthoff_2pt_k1_input")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.twoPointT2Text,
                    onValueChange = viewModel::onTwoPointT2Changed,
                    label = { Text("T₂ (${tu.label})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).testTag("vanthoff_2pt_t2_input")
                )
                if (state.twoPointSubMode == VanTHoffTwoPointSubMode.SOLVE_DELTA_H) {
                    OutlinedTextField(
                        value = state.twoPointK2Text,
                        onValueChange = viewModel::onTwoPointK2Changed,
                        label = { Text("K₂") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier.weight(1f).testTag("vanthoff_2pt_k2_input")
                    )
                }
            }
        }
    }

    when (state.twoPointSubMode) {
        VanTHoffTwoPointSubMode.PREDICT_K2 -> {
            val res = state.predictK2Result
            if (res == null) {
                ErrorBanner(state.twoPointError ?: "Enter valid ΔH°, T₁, K₁, and T₂ values.")
            } else {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.2.dp, PrimaryPurple.copy(alpha = 0.3f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth().testTag("vanthoff_predict_k2_result_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Predicted K₂ at ${ThermodynamicsEngine.formatFixed(tu.fromKelvin(res.t2K), 1)} ${tu.label}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(ThermodynamicsEngine.formatScientificCompact(res.k2), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = PrimaryPurple)
                            }
                            Surface(shape = RoundedCornerShape(999.dp), color = if (res.foldChange >= 1.0) Color(0xFFDCFCE7) else Color(0xFFFFE4E6)) {
                                Text(
                                    text = "×${ThermodynamicsEngine.formatScientificCompact(res.foldChange)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (res.foldChange >= 1.0) ScienceEmerald else Color(0xFFBE123C),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactStatTile("ln(K₂/K₁)", ThermodynamicsEngine.formatFixed(res.lnRatio, 3), Modifier.weight(1f))
                            CompactStatTile("K₁", ThermodynamicsEngine.formatScientificCompact(res.k1), Modifier.weight(1f))
                            CompactStatTile("ΔH°", "${ThermodynamicsEngine.formatFixed(eu.fromKj(res.deltaHKj), 1)} ${if (eu == ThermoEnergyUnit.KJ_PER_MOL) "kJ" else "kcal"}", Modifier.weight(1f))
                        }
                        CollapsibleStepMath(showStepMath, { showStepMath = !showStepMath }, res.stepByStepMath, "vanthoff_2pt_predict_math_toggle")
                    }
                }
            }
        }
        VanTHoffTwoPointSubMode.SOLVE_DELTA_H -> {
            val res = state.twoPointSolveResult
            if (res == null) {
                ErrorBanner(state.twoPointError ?: "Enter two distinct temperatures with positive K₁ and K₂.")
            } else {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.2.dp, ScienceTeal.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth().testTag("vanthoff_solve_2pt_result_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("2-Point Van 't Hoff Solution", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThermoResultRow("Enthalpy (ΔH°)", "${ThermodynamicsEngine.formatFixed(eu.fromKj(res.deltaHKj), 2)} ${eu.enthalpyLabel}", if (res.deltaHKj > 0.0) Color(0xFFB45309) else ScienceTeal)
                            ThermoResultRow("Entropy (ΔS°)", "${ThermodynamicsEngine.formatFixed(eu.entropyFromJ(res.deltaSJ), 2)} ${eu.entropyLabel}", TextDark)
                            ThermoResultRow("ΔG° at T₁ (${ThermodynamicsEngine.formatFixed(tu.fromKelvin(res.t1K), 1)} ${tu.label})", "${ThermodynamicsEngine.formatFixed(eu.fromKj(res.deltaG1Kj), 2)} ${eu.enthalpyLabel}", if (res.deltaG1Kj < 0.0) ScienceEmerald else Color(0xFFBE123C))
                            ThermoResultRow("ΔG° at T₂ (${ThermodynamicsEngine.formatFixed(tu.fromKelvin(res.t2K), 1)} ${tu.label})", "${ThermodynamicsEngine.formatFixed(eu.fromKj(res.deltaG2Kj), 2)} ${eu.enthalpyLabel}", if (res.deltaG2Kj < 0.0) ScienceEmerald else Color(0xFFBE123C))
                        }
                        Button(
                            onClick = onSendToGibbs,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("send_2pt_to_gibbs_button")
                        ) {
                            Text("Send ΔH° & ΔS° to Gibbs Tab", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        CollapsibleStepMath(showStepMath, { showStepMath = !showStepMath }, res.stepByStepMath, "vanthoff_2pt_solve_math_toggle")
                    }
                }
            }
        }
    }
}

@Composable
private fun ThermoResultRow(label: String, value: String, valueColor: Color) {
    Surface(shape = RoundedCornerShape(10.dp), color = BackgroundLight, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = valueColor, textAlign = TextAlign.End)
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)), modifier = Modifier.fillMaxWidth()) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF991B1B), modifier = Modifier.padding(16.dp))
    }
}
