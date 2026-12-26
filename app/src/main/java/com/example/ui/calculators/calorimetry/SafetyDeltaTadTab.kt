package com.example.ui.calculators.calorimetry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import kotlin.math.max
import kotlin.math.min

private fun StoesselSeverity.color(): Color = when (this) {
    StoesselSeverity.ENDOTHERMIC -> Color(0xFF0284C7)
    StoesselSeverity.LOW -> Color(0xFF059669)
    StoesselSeverity.MODERATE -> Color(0xFFD97706)
    StoesselSeverity.HIGH -> Color(0xFFEA580C)
    StoesselSeverity.CRITICAL -> Color(0xFFDC2626)
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SafetyDeltaTadTab(
    uiState: CalorimetryUiState,
    viewModel: CalorimetryViewModel
) {
    val session = uiState.session
    val solvent = session.safetySolventPresetEnum()
    val medMode = session.safetyMediumModeEnum()
    val mUnit = session.safetyMolesUnitEnum()
    val res = uiState.safetyResult

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Inputs Card
        item(key = "safety_inputs") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Adiabatic Scale-Up Inputs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                        FilterChip(
                            selected = false,
                            onClick = viewModel::resetSafetyTab,
                            leadingIcon = { Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Reset", fontSize = 11.sp) }
                        )
                    }

                    Text("Quick Safety Enthalpy Presets", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SafetyEnthalpyPreset.entries) { p ->
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.applySafetyEnthalpyPreset(p) },
                                label = { Text("${p.label} (${p.dHKjMol.toInt()})", fontSize = 11.sp) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = session.safetyDeltaHKjText.orEmpty(),
                        onValueChange = viewModel::updateSafetyDeltaH,
                        label = { Text("Reaction Enthalpy ΔH_rxn (kJ/mol)", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("safety_dh_input")
                    )

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = session.safetyMolesText.orEmpty(),
                            onValueChange = viewModel::updateSafetyMoles,
                            label = { Text("Limiting Moles n (${mUnit.label})", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("safety_moles_input")
                        )
                        MolesUnit.entries.forEach { u ->
                            FilterChip(
                                selected = mUnit == u,
                                onClick = { viewModel.setSafetyMolesUnit(u) },
                                label = { Text(u.label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Text("Reaction Solvent (cp, ρ, T_bp)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SafetySolventPreset.entries) { s ->
                            FilterChip(
                                selected = solvent == s,
                                onClick = { viewModel.selectSafetySolvent(s) },
                                label = {
                                    Text(
                                        s.boilingPointC?.let { "${s.label} (${it.toInt()}°C)" } ?: s.label,
                                        fontSize = 11.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                )
                            )
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SafetyMediumInputMode.entries.forEachIndexed { idx, m ->
                            SegmentedButton(
                                selected = medMode == m,
                                onClick = { viewModel.setSafetyMediumMode(m) },
                                shape = SegmentedButtonDefaults.itemShape(idx, SafetyMediumInputMode.entries.size)
                            ) {
                                Text(m.label, fontSize = 12.sp)
                            }
                        }
                    }

                    if (medMode == SafetyMediumInputMode.VOLUME_ML) {
                        OutlinedTextField(
                            value = session.safetyVolumeMlText.orEmpty(),
                            onValueChange = viewModel::updateSafetyVolume,
                            label = { Text("Solvent Volume (mL)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth().testTag("safety_vol_input")
                        )
                    } else {
                        OutlinedTextField(
                            value = session.safetyMassGText.orEmpty(),
                            onValueChange = viewModel::updateSafetyMass,
                            label = { Text("Total Batch Mass (g)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth().testTag("safety_mass_input")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = session.safetyCpText.orEmpty(),
                            onValueChange = viewModel::updateSafetyCp,
                            label = { Text("cp (J/g·°C)", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = session.safetyDensityText.orEmpty(),
                            onValueChange = viewModel::updateSafetyDensity,
                            label = { Text("ρ (g/mL)", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = session.safetyBoilingPointCText.orEmpty(),
                            onValueChange = viewModel::updateSafetyBoilingPoint,
                            label = { Text("T_bp (°C)", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = session.safetyInitialTempCText.orEmpty(),
                            onValueChange = viewModel::updateSafetyInitialTemp,
                            label = { Text("Initial T₀ (°C)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = session.safetyAdditionTimeMinText.orEmpty(),
                            onValueChange = viewModel::updateSafetyAdditionTime,
                            label = { Text("Dosing Time (min)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Hero Safety & Adiabatic Output Card
        if (res != null) {
            val sevColor = res.severity.color()
            item(key = "safety_hero") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(sevColor, sevColor.copy(alpha = 0.82f))))
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (res.isExothermic) "Adiabatic Temperature Rise (ΔTad)" else "Adiabatic Cooling Drop (ΔTad)",
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.24f)) {
                                    Text(
                                        text = res.severity.label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${CalorimetryEngine.formatSigned(res.deltaTadC, 1)} °C",
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "T_max = ${CalorimetryEngine.formatNum(res.tMaxC, 1)} °C (from T₀ = ${CalorimetryEngine.formatNum(res.tInitC, 1)} °C · T_bp = ${CalorimetryEngine.formatNum(res.tBpC, 1)} °C)",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.2f)) {
                                    Text(
                                        text = "Q = ${CalorimetryEngine.formatNum(res.qTotalKj, 2)} kJ",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                                res.coolingPowerW?.let { pw ->
                                    val pLabel = if (pw >= 1000.0) {
                                        "P_cool = ${CalorimetryEngine.formatNum(pw / 1000.0, 2)} kW"
                                    } else {
                                        "P_cool = ${CalorimetryEngine.formatNum(pw, 1)} W"
                                    }
                                    Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.2f)) {
                                        Text(
                                            text = pLabel,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Boil-Over Alert Banner
            if (res.isBoilOverRisk) {
                item(key = "boil_over_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFEE2E2),
                        border = BorderStroke(1.5.dp, Color(0xFFDC2626)),
                        modifier = Modifier.fillMaxWidth().testTag("boil_over_alert_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Color(0xFFB91C1C), modifier = Modifier.size(22.dp))
                            Column {
                                Text(
                                    text = "Solvent Boil-Over Risk (+${CalorimetryEngine.formatNum(res.boilOverExcessC, 1)} °C above T_bp)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF991B1B)
                                )
                                Text(
                                    text = "T_max reaches or exceeds ${solvent.label} boiling point (${CalorimetryEngine.formatNum(res.tBpC, 1)} °C). Watch for condenser flooding, foaming, or closed-vessel pressurization.",
                                    fontSize = 11.sp,
                                    color = Color(0xFF991B1B)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Visual Thermal Margin Bar Canvas
            item(key = "thermal_margin_bar") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Thermal Margin Bar", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                        ThermalMarginBarCanvas(
                            tInit = res.tInitC,
                            tMax = res.tMaxC,
                            tBp = res.tBpC,
                            barColor = sevColor,
                            modifier = Modifier.fillMaxWidth().height(92.dp)
                        )
                        Text(
                            text = "Compares adiabatic jump (T₀ → T_max) against the solvent boiling threshold (dashed T_bp line).",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 4. Safe Dilution Helper Card
            item(key = "safe_dilution_helper") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Safe Dilution Helper", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                            val autoDt = (res.tBpC - res.tInitC - 10.0).takeIf { it > 0.0 }
                            if (autoDt != null) {
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.updateSafetyTargetSafeDt(CalorimetryEngine.formatNum(autoDt, 1)) },
                                    label = { Text("T_bp − T₀ − 10 (${CalorimetryEngine.formatNum(autoDt, 0)}°C)", fontSize = 10.sp) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = session.safetyTargetSafeDtText.orEmpty(),
                            onValueChange = viewModel::updateSafetyTargetSafeDt,
                            label = { Text("Target Safe Max ΔT_ad (°C)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth().testTag("safety_target_dt_input")
                        )

                        if (res.isExothermic && res.minSafeVolumeMl != null && res.maxSafeMolarityM != null) {
                            val volLabel = if (res.minSafeVolumeMl >= 1000.0) {
                                "${CalorimetryEngine.formatNum(res.minSafeVolumeMl / 1000.0, 2)} L (${CalorimetryEngine.formatNum(res.minSafeVolumeMl, 0)} mL)"
                            } else {
                                "${CalorimetryEngine.formatNum(res.minSafeVolumeMl, 1)} mL"
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(shape = RoundedCornerShape(12.dp), color = ScienceEmerald.copy(alpha = 0.1f), modifier = Modifier.weight(1f)) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Min Safe Solvent", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(volLabel, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ScienceEmerald)
                                    }
                                }
                                Surface(shape = RoundedCornerShape(12.dp), color = ScienceTeal.copy(alpha = 0.1f), modifier = Modifier.weight(1f)) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Max Safe Molarity", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("${CalorimetryEngine.formatNum(res.maxSafeMolarityM, 3)} M", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ScienceTeal)
                                    }
                                }
                            }
                        } else if (!res.isExothermic) {
                            Text("Endothermic reaction — adiabatic cooling does not pose an overheating dilution hazard.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else {
            item(key = "safety_error") {
                Surface(shape = RoundedCornerShape(12.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Text(uiState.safetyError ?: "Enter valid parameters.", fontSize = 12.sp, color = Color(0xFFB45309), modifier = Modifier.padding(14.dp))
                }
            }
        }

        item(key = "safety_bottom_space") { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ThermalMarginBarCanvas(
    tInit: Double,
    tMax: Double,
    tBp: Double,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val textPx = with(density) { 10.sp.toPx() }

    Canvas(modifier = modifier) {
        val padL = 16.dp.toPx()
        val padR = 16.dp.toPx()
        val trackW = (size.width - padL - padR).coerceAtLeast(1f)
        val trackY = 34.dp.toPx()
        val trackH = 22.dp.toPx()

        val lo = min(min(tInit, tMax), tBp) - 12.0
        val hi = max(max(tInit, tMax), tBp) + 18.0
        val span = (hi - lo).coerceAtLeast(1.0)
        fun mapX(t: Double) = padL + (((t - lo) / span).toFloat() * trackW)

        // Track background
        drawRoundRect(
            color = Color(0xFFE2E8F0),
            topLeft = Offset(padL, trackY),
            size = Size(trackW, trackH),
            cornerRadius = CornerRadius(11.dp.toPx(), 11.dp.toPx())
        )

        // Active jump bar from T0 to Tmax
        val xStart = min(mapX(tInit), mapX(tMax))
        val xEnd = max(mapX(tInit), mapX(tMax))
        drawRoundRect(
            color = barColor,
            topLeft = Offset(xStart, trackY),
            size = Size((xEnd - xStart).coerceAtLeast(4.dp.toPx()), trackH),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
        )

        // Dashed T_bp threshold line
        val xBp = mapX(tBp)
        drawLine(
            color = Color(0xFF0F172A),
            start = Offset(xBp, trackY - 10.dp.toPx()),
            end = Offset(xBp, trackY + trackH + 10.dp.toPx()),
            strokeWidth = 2.2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f))
        )

        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = textPx
            textAlign = android.graphics.Paint.Align.CENTER
            color = android.graphics.Color.rgb(30, 41, 59)
            isFakeBoldText = true
        }
        drawContext.canvas.nativeCanvas.drawText("Tbp ${tBp.toInt()}°C", xBp.coerceIn(padL + 26.dp.toPx(), size.width - padR - 26.dp.toPx()), trackY - 14.dp.toPx(), paint)

        paint.isFakeBoldText = false
        paint.color = android.graphics.Color.rgb(71, 85, 105)
        drawContext.canvas.nativeCanvas.drawText("T₀ ${tInit.toInt()}°C", mapX(tInit).coerceIn(padL + 22.dp.toPx(), size.width - padR - 22.dp.toPx()), trackY + trackH + 22.dp.toPx(), paint)

        paint.color = android.graphics.Color.rgb(185, 28, 28)
        paint.isFakeBoldText = true
        val tMaxLabelX = mapX(tMax).coerceIn(padL + 26.dp.toPx(), size.width - padR - 26.dp.toPx())
        val tMaxY = if (kotlin.math.abs(mapX(tMax) - mapX(tInit)) < 50.dp.toPx()) trackY + trackH + 34.dp.toPx() else trackY + trackH + 22.dp.toPx()
        drawContext.canvas.nativeCanvas.drawText("Tmax ${CalorimetryEngine.formatNum(tMax, 1)}°C", tMaxLabelX, tMaxY, paint)
    }
}
