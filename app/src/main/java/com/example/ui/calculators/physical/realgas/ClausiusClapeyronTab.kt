package com.example.ui.calculators.physical.realgas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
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
fun ClausiusClapeyronTabContent(
    state: RealGasesUiState,
    viewModel: RealGasesViewModel,
    onCopy: (String, String) -> Unit
) {
    // 3-chip mode selector + Reset chip
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CcMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.ccMode == mode,
                    onClick = { viewModel.setCcMode(mode) },
                    label = { Text(mode.label, maxLines = 1) },
                    modifier = Modifier.testTag("cc_mode_${mode.name.lowercase()}")
                )
            }
        }
        RealGasResetChip(onClick = viewModel::resetCcTab, testTag = "cc_reset_chip")
    }

    // Shared Pressure & Temperature Unit Bar
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cc_pressure_unit_toggle")
            ) {
                CcPressureUnit.entries.forEachIndexed { idx, unit ->
                    SegmentedButton(
                        selected = state.ccPressureUnit == unit,
                        onClick = { viewModel.setCcPressureUnit(unit) },
                        shape = SegmentedButtonDefaults.itemShape(idx, CcPressureUnit.entries.size),
                        label = {
                            Text(
                                text = unit.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Temperature unit",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .width(120.dp)
                        .testTag("cc_temp_unit_toggle")
                ) {
                    GasTempUnit.entries.forEachIndexed { idx, unit ->
                        SegmentedButton(
                            selected = state.ccTempUnit == unit,
                            onClick = { viewModel.setCcTempUnit(unit) },
                            shape = SegmentedButtonDefaults.itemShape(idx, GasTempUnit.entries.size),
                            label = { Text(unit.label, maxLines = 1) }
                        )
                    }
                }
            }
        }
    }

    if (state.ccMode == CcMode.FIT_DHVAP) {
        FindEnthalpyModeContent(state = state, viewModel = viewModel, onCopy = onCopy)
    } else {
        RotavapSolverModeContent(state = state, viewModel = viewModel, onCopy = onCopy)
    }
}

@Composable
private fun RotavapSolverModeContent(
    state: RealGasesUiState,
    viewModel: RealGasesViewModel,
    onCopy: (String, String) -> Unit
) {
    var showStepMath by remember { mutableStateOf(false) }
    val selectedLiquid = COMMON_LIQUIDS_CC.getOrElse(state.selectedLiquidIndex) { COMMON_LIQUIDS_CC[0] }
    val f = RealGasesEngine::formatFixed

    // Inputs Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Solvent Presets (1 atm BP)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                if (!selectedLiquid.isCustom) {
                    Text(
                        text = "${f(selectedLiquid.normalTbC, 1)} °C · ${f(selectedLiquid.deltaHvapKj, 2)} kJ/mol",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryPurple
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                COMMON_LIQUIDS_CC.forEachIndexed { idx, liquid ->
                    FilterChip(
                        selected = state.selectedLiquidIndex == idx,
                        onClick = { viewModel.selectLiquid(idx) },
                        label = { Text(liquid.name, maxLines = 1) },
                        modifier = Modifier.testTag("cc_solvent_${liquid.id}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = state.deltaHvapText,
                    onValueChange = viewModel::onDeltaHvapChanged,
                    label = { Text("ΔHvap (kJ/mol)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cc_dhvap_input")
                )
                OutlinedTextField(
                    value = state.refP1Text,
                    onValueChange = viewModel::onRefP1Changed,
                    label = { Text("Ref P₁ (${state.ccPressureUnit.shortLabel})", maxLines = 1) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cc_ref_p1_input")
                )
            }

            OutlinedTextField(
                value = state.refT1Text,
                onValueChange = viewModel::onRefT1Changed,
                label = { Text("Ref Boiling Point T₁ (${state.ccTempUnit.label})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cc_ref_t1_input")
            )

            if (state.ccMode == CcMode.VACUUM_BP) {
                OutlinedTextField(
                    value = state.targetP2Text,
                    onValueChange = viewModel::onTargetP2Changed,
                    label = { Text("Pump Vacuum P₂ (${state.ccPressureUnit.shortLabel})") },
                    supportingText = { Text("Common rotavap pump range: 10–200 mbar (7.5–150 mmHg)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cc_target_p2_input")
                )
            } else {
                OutlinedTextField(
                    value = state.targetT2Text,
                    onValueChange = viewModel::onTargetT2Changed,
                    label = { Text("Desired Boiling Temp T₂ (${state.ccTempUnit.label})") },
                    supportingText = { Text("Target vapor temperature for gentle evaporation") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cc_target_t2_input")
                )
            }
        }
    }

    val res = state.ccResult
    if (res == null) {
        CcErrorCard(state.ccError ?: "Enter valid parameters to solve Clausius-Clapeyron.")
        return
    }

    val t2C = res.t2K - 273.15
    val accent = ScienceTeal

    // Decluttered Output Card
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cc_result_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (res.mode == CcMode.VACUUM_BP) {
                        Text(
                            text = "Reduced Boiling Point (T₂)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${f(t2C, 1)} °C",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        Text(
                            text = "${f(res.t2K, 1)} K  ·  ΔT drop: ${f(res.deltaTempC, 1)} °C",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Required Vacuum Pressure (P₂)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val pDisp = state.ccPressureUnit.fromMbar(res.p2Mbar)
                        Text(
                            text = "${f(pDisp, if (state.ccPressureUnit == CcPressureUnit.ATM) 4 else 1)} ${state.ccPressureUnit.shortLabel}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        Text(
                            text = "At T₂ = ${f(t2C, 1)} °C (ΔT = ${f(res.deltaTempC, 1)} °C below BP)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = { onCopy(viewModel.buildShareSummary(), "Clausius-Clapeyron summary") },
                    modifier = Modifier.testTag("cc_copy_summary_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Summary", tint = PrimaryPurple)
                }
            }

            // Simultaneous pressure conversion tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RealGasStatTile("mbar", f(res.p2Mbar, 1), Modifier.weight(1f))
                RealGasStatTile("Torr / mmHg", f(CcPressureUnit.MMHG.fromMbar(res.p2Mbar), 1), Modifier.weight(1f))
                RealGasStatTile("kPa", f(CcPressureUnit.KPA.fromMbar(res.p2Mbar), 2), Modifier.weight(1f))
            }

            CcCollapsibleMath(
                expanded = showStepMath,
                onToggle = { showStepMath = !showStepMath },
                mathText = res.stepByStepMath,
                testTag = "cc_step_math_toggle"
            )
        }
    }

    // Practical Rotavap Delta-20 Rule Card
    val g = res.rotavapGuide
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            1.dp,
            if (g.needsSubzeroChiller) Color(0xFFF59E0B) else ScienceEmerald.copy(alpha = 0.4f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rotavap_delta20_card")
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
                    text = "Rotavap Delta-20 Setup Guide",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ScienceEmerald.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "±20 °C rule",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ScienceEmerald,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Delta20Tile(
                    icon = Icons.Outlined.WaterDrop,
                    label = "Water Bath",
                    value = "${f(g.bathTempC, 0)} °C",
                    sub = "T_vap + 20",
                    tint = Color(0xFFDC2626),
                    modifier = Modifier.weight(1f)
                )
                Delta20Tile(
                    icon = Icons.Outlined.DeviceThermostat,
                    label = "Vapor Temp",
                    value = "${f(g.vaporTempC, 0)} °C",
                    sub = "T_vap = T₂",
                    tint = PrimaryPurple,
                    modifier = Modifier.weight(1f)
                )
                Delta20Tile(
                    icon = Icons.Outlined.AcUnit,
                    label = "Condenser",
                    value = "≤ ${f(g.condenserTempC, 0)} °C",
                    sub = "T_vap − 20",
                    tint = Color(0xFF0284C7),
                    modifier = Modifier.weight(1f)
                )
            }

            if (g.needsSubzeroChiller) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFFFBEB),
                    border = BorderStroke(1.dp, Color(0xFFFCD34D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFD97706),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Condenser target (${f(g.condenserTempC, 0)} °C) is below 0 °C. Standard tap/water cooling may cause solvent loss to the pump — use a glycol chiller or raise bath/vacuum pressure.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF92400E)
                        )
                    }
                }
            }
        }
    }

    // Live Vapor Pressure Curve Card
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Vapor Pressure Curve (P vs. T)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )
            Text(
                text = "Pressure (${state.ccPressureUnit.shortLabel})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            VaporPressureCurveCanvas(
                result = res,
                tempUnit = state.ccTempUnit,
                pressureUnit = state.ccPressureUnit
            )
            Text(
                text = "Temperature (${state.ccTempUnit.label})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun FindEnthalpyModeContent(
    state: RealGasesUiState,
    viewModel: RealGasesViewModel,
    onCopy: (String, String) -> Unit
) {
    var showStepMath by remember { mutableStateOf(false) }
    val f = RealGasesEngine::formatFixed

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Experimental (T, P) Points",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Text(
                        text = "Fits ln(P) vs. 1/T by OLS regression",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = viewModel::loadSampleCcFitPoints,
                    modifier = Modifier.testTag("cc_load_sample_button")
                ) {
                    Text("Load Sample")
                }
            }

            state.ccFitPoints.forEachIndexed { idx, pt ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = pt.tempText,
                        onValueChange = { viewModel.updateCcFitPoint(pt.id, it, pt.pressureText) },
                        label = { Text("T${idx + 1} (${state.ccTempUnit.label})", maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cc_fit_t_$idx")
                    )
                    OutlinedTextField(
                        value = pt.pressureText,
                        onValueChange = { viewModel.updateCcFitPoint(pt.id, pt.tempText, it) },
                        label = { Text("P${idx + 1} (${state.ccPressureUnit.shortLabel})", maxLines = 1) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cc_fit_p_$idx")
                    )
                    IconButton(
                        onClick = { viewModel.deleteCcFitPoint(pt.id) },
                        enabled = state.ccFitPoints.size > 2,
                        modifier = Modifier.testTag("cc_fit_delete_$idx")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete point",
                            tint = if (state.ccFitPoints.size > 2) Color(0xFFDC2626) else Color.LightGray
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = viewModel::addCcFitPoint,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cc_add_point_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Point")
            }
        }
    }

    val fit = state.ccFitResult
    if (fit == null) {
        CcErrorCard(state.ccFitError ?: "Enter at least 2 valid (T, P) data points.")
        return
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, PrimaryPurple.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cc_fit_result_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Enthalpy of Vaporization (ΔHvap)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${f(fit.deltaHvapKj, 2)} kJ/mol",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple
                    )
                    Text(
                        text = "${f(fit.deltaHvapKcal, 2)} kcal/mol  ·  N = ${fit.points.size} points",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { onCopy(viewModel.buildShareSummary(), "ΔHvap fit summary") },
                    modifier = Modifier.testTag("cc_fit_copy_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Fit Results", tint = PrimaryPurple)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RealGasStatTile("R²", f(fit.rSquared, 4), Modifier.weight(1f))
                RealGasStatTile("kcal/mol", f(fit.deltaHvapKcal, 2), Modifier.weight(1f))
                RealGasStatTile(
                    "Est. BP (1 atm)",
                    fit.predictedNormalBpC?.let { "${f(it, 1)} °C" } ?: "—",
                    Modifier.weight(1.1f)
                )
            }

            CcCollapsibleMath(
                expanded = showStepMath,
                onToggle = { showStepMath = !showStepMath },
                mathText = fit.stepByStepMath,
                testTag = "cc_fit_step_math_toggle"
            )
        }
    }

    // Linear OLS Plot Card (ln P vs 1000/T)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Clausius-Clapeyron Linear Fit (ln P vs. 1000/T)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )
            Text(
                text = "ln(P / mbar)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ClausiusOlsPlotCanvas(fit = fit)
            Text(
                text = "1000 / T (K⁻¹)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun Delta20Tile(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.08f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tint, maxLines = 1)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun CcErrorCard(message: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF991B1B),
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun CcCollapsibleMath(
    expanded: Boolean,
    onToggle: () -> Unit,
    mathText: String,
    testTag: String
) {
    if (mathText.isBlank()) return
    HorizontalDivider(color = BackgroundLight)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() }
                .padding(vertical = 6.dp)
                .testTag(testTag),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (expanded) "Hide Step-by-Step Math" else "Show Step-by-Step Math",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryPurple
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = PrimaryPurple
            )
        }
        AnimatedVisibility(visible = expanded) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BackgroundLight,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
            ) {
                Text(
                    text = mathText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = TextDark,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}
