package com.example.ui.calculators.calorimetry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark

private val ExoStart = Color(0xFFDC2626)
private val ExoEnd = Color(0xFFEA580C)
private val EndoStart = Color(0xFF0284C7)
private val EndoEnd = Color(0xFF0D9488)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LabCalorimetryTab(
    uiState: CalorimetryUiState,
    viewModel: CalorimetryViewModel
) {
    val session = uiState.session
    val labMode = session.labModeEnum()
    val energyUnit = session.energyUnitEnum()
    var showMath by remember { mutableStateOf(false) }

    val activeSteps: List<String> = when (labMode) {
        LabCalorimetryMode.COFFEE_CUP -> uiState.coffeeCupResult?.stepLines.orEmpty()
        LabCalorimetryMode.BOMB -> uiState.bombResult?.stepLines.orEmpty()
        LabCalorimetryMode.CALIBRATE -> when (session.calSubModeEnum()) {
            CalibrateSubMode.BENZOIC_ACID -> uiState.benzoicResult?.stepLines.orEmpty()
            CalibrateSubMode.HOT_COLD_WATER -> uiState.waterMixResult?.stepLines.orEmpty()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Mode Selector Chips + Compact Energy Unit Toggle + Reset Chip
        item(key = "mode_and_unit_bar") {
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Calorimetry Mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            EnergyUnit.entries.forEach { u ->
                                FilterChip(
                                    selected = energyUnit == u,
                                    onClick = { viewModel.setEnergyUnit(u) },
                                    label = { Text(u.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                        selectedLabelColor = PrimaryPurple
                                    ),
                                    modifier = Modifier.testTag("energy_unit_${u.name.lowercase()}")
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LabCalorimetryMode.entries.forEach { mode ->
                            FilterChip(
                                selected = labMode == mode,
                                onClick = { viewModel.setLabMode(mode) },
                                label = { Text(mode.label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                ),
                                modifier = Modifier.testTag("cal_mode_${mode.name.lowercase()}")
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.resetActiveLabMode() },
                            leadingIcon = { Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Reset", fontSize = 12.sp) },
                            modifier = Modifier.testTag("cal_reset_chip")
                        )
                    }
                }
            }
        }

        // 2. Active Mode Inputs & Results
        when (labMode) {
            LabCalorimetryMode.COFFEE_CUP -> {
                item(key = "coffee_cup_inputs") {
                    CoffeeCupInputsCard(session, viewModel)
                }
                item(key = "coffee_cup_results") {
                    val res = uiState.coffeeCupResult
                    if (res != null) {
                        ReactionHeatHeroCard(
                            title = "Molar Enthalpy (ΔH_rxn)",
                            primaryEnergyKj = res.deltaHKjPerMol,
                            primaryEnergyKcal = res.deltaHKcalPerMol,
                            energyUnit = energyUnit,
                            isExothermic = res.isExothermic,
                            subtitlePills = listOf(
                                "ΔT = ${CalorimetryEngine.formatSigned(res.deltaTC, 3)} ${session.ccTempUnitEnum().label}",
                                "q_cal = ${CalorimetryEngine.formatSigned(res.qCalJ, 1)} J",
                                "q_rxn = ${CalorimetryEngine.formatSigned(res.qRxnJ, 1)} J"
                            )
                        )
                    } else {
                        InlineErrorCard(uiState.coffeeCupError ?: "Enter valid parameters.")
                    }
                }
            }

            LabCalorimetryMode.BOMB -> {
                item(key = "bomb_inputs") {
                    BombInputsCard(session, viewModel)
                }
                item(key = "bomb_results") {
                    val res = uiState.bombResult
                    if (res != null) {
                        val pills = buildList {
                            add("ΔU = ${CalorimetryEngine.formatSigned(res.deltaUKjPerMol, 2)} kJ/mol")
                            add("q_v = ${CalorimetryEngine.formatSigned(res.qVJ / 1000.0, 3)} kJ")
                            res.specificEnergyKjPerG?.let {
                                add("${CalorimetryEngine.formatSigned(it, 2)} kJ/g (MJ/kg)")
                            }
                        }
                        ReactionHeatHeroCard(
                            title = "Combustion Enthalpy (ΔH_rxn)",
                            primaryEnergyKj = res.deltaHKjPerMol,
                            primaryEnergyKcal = res.deltaHKcalPerMol,
                            energyUnit = energyUnit,
                            isExothermic = res.isExothermic,
                            subtitlePills = pills,
                            extraNote = "Δn_gas·R·T correction: ${CalorimetryEngine.formatSigned(res.deltaHCorrectionKjPerMol, 2)} kJ/mol"
                        )
                    } else {
                        InlineErrorCard(uiState.bombError ?: "Enter valid bomb calorimeter inputs.")
                    }
                }
            }

            LabCalorimetryMode.CALIBRATE -> {
                item(key = "calibrate_card") {
                    CalibrateCard(
                        session = session,
                        benzoicResult = uiState.benzoicResult,
                        benzoicError = uiState.benzoicError,
                        waterResult = uiState.waterMixResult,
                        waterError = uiState.waterMixError,
                        viewModel = viewModel
                    )
                }
            }
        }

        // 3. Collapsible Cooling-Curve ΔT Correction (Modes A & B)
        if (labMode != LabCalorimetryMode.CALIBRATE) {
            item(key = "cooling_curve_card") {
                CoolingCurveCard(
                    mixingTimeText = session.curveMixingTimeText,
                    rows = session.safeCurveRows(),
                    coolingResult = uiState.coolingResult,
                    coolingError = uiState.coolingError,
                    onUpdateMixingTime = viewModel::updateCurveMixingTime,
                    onLoadSample = viewModel::loadSampleThermogram,
                    onImportCsv = viewModel::importCurveCsv,
                    onAddRow = viewModel::addCurveRow,
                    onUpdateRow = viewModel::updateCurveRow,
                    onDeleteRow = viewModel::deleteCurveRow,
                    onClearRows = viewModel::clearCurveRows,
                    onApplyCorrectedDeltaT = viewModel::applyCorrectedDeltaT
                )
            }
        }

        // 4. Compact 1-click handoff to Tab 3 (Safety & ΔTad)
        item(key = "safety_handoff_button") {
            OutlinedButton(
                onClick = { viewModel.openSafetyTabFromLab() },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_safety_dtad_button")
            ) {
                Text("Check Scale-Up Safety (ΔTad)", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }

        // 5. Collapsible Step-by-Step Math Accordion
        if (activeSteps.isNotEmpty()) {
            item(key = "step_math_accordion") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showMath = !showMath }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                                .testTag("step_math_toggle"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showMath) "Hide Step-by-Step Math" else "Show Step-by-Step Math",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryPurple
                            )
                            Icon(
                                imageVector = if (showMath) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Toggle equations",
                                tint = PrimaryPurple
                            )
                        }
                        AnimatedVisibility(visible = showMath) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                activeSteps.forEach { line ->
                                    Text(
                                        text = line,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = TextDark,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoffeeCupInputsCard(session: CalorimetrySession, viewModel: CalorimetryViewModel) {
    val preset = session.solventPresetEnum()
    val tUnit = session.ccTempUnitEnum()
    val mUnit = session.ccMolesUnitEnum()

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Coffee-Cup (Constant P)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                OutlinedButton(
                    onClick = viewModel::loadCoffeeCupSample,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("cc_load_sample_button")
                ) {
                    Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Load Sample", fontSize = 12.sp)
                }
            }

            Text("Solvent cp Preset (J/g·°C)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SolventCpPreset.entries) { p ->
                    FilterChip(
                        selected = preset == p,
                        onClick = { viewModel.selectSolventPreset(p) },
                        label = {
                            Text(
                                text = p.cpJPerGC?.let { "${p.label} ($it)" } ?: p.label,
                                fontSize = 11.sp
                            )
                        }
                    )
                }
            }

            // Toggle between direct mass (g) vs Volume (mL) * Density (g/mL)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Use Volume (mL) × Density (g/mL)", fontSize = 12.sp, color = TextDark)
                Switch(
                    checked = session.ccUseVolumeDensity,
                    onCheckedChange = viewModel::setCoffeeCupUseVolumeDensity,
                    modifier = Modifier.testTag("cc_volume_density_switch")
                )
            }

            if (session.ccUseVolumeDensity) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    NumField(session.ccVolumeMlText, viewModel::updateCcVolume, "Volume (mL)", Modifier.weight(1f))
                    NumField(session.ccDensityText, viewModel::updateCcDensity, "Density (g/mL)", Modifier.weight(1f))
                }
            } else {
                NumField(session.ccMassText, viewModel::updateCcMass, "Solution Mass m (g)", Modifier.fillMaxWidth().testTag("cc_mass_input"))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                NumField(session.ccCpText, viewModel::updateCcCp, "Specific Heat cp (J/g·°C)", Modifier.weight(1f))
                NumField(session.ccCalConstText, viewModel::updateCcCalConst, "C_cal (J/°C)", Modifier.weight(1f))
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                Text("Temp unit:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp, end = 4.dp))
                TempUnit.entries.forEach { u ->
                    FilterChip(
                        selected = tUnit == u,
                        onClick = { viewModel.setCcTempUnit(u) },
                        label = { Text(u.label, fontSize = 11.sp) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                NumField(session.ccTempInitText, viewModel::updateCcTempInit, "Initial Ti (${tUnit.label})", Modifier.weight(1f).testTag("cc_ti_input"))
                NumField(session.ccTempFinalText, viewModel::updateCcTempFinal, "Final Tf (${tUnit.label})", Modifier.weight(1f).testTag("cc_tf_input"))
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                NumField(session.ccMolesText, viewModel::updateCcMoles, "Limiting Moles n (${mUnit.label})", Modifier.weight(1f).testTag("cc_moles_input"))
                MolesUnit.entries.forEach { u ->
                    FilterChip(
                        selected = mUnit == u,
                        onClick = { viewModel.setCcMolesUnit(u) },
                        label = { Text(u.label, fontSize = 11.sp) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BombInputsCard(session: CalorimetrySession, viewModel: CalorimetryViewModel) {
    val capUnit = session.bombHeatCapUnitEnum()
    val inMode = session.bombInputModeEnum()
    val mUnit = session.bombDirectMolesUnitEnum()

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Bomb Calorimeter (Constant V)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                OutlinedButton(
                    onClick = viewModel::loadBombSample,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("bomb_load_sample_button")
                ) {
                    Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Load Sample", fontSize = 12.sp)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                NumField(session.bombHeatCapText, viewModel::updateBombHeatCap, "C_bomb (${capUnit.label})", Modifier.weight(1f).testTag("bomb_cbomb_input"))
                HeatCapUnit.entries.forEach { u ->
                    FilterChip(
                        selected = capUnit == u,
                        onClick = { viewModel.setBombHeatCapUnit(u) },
                        label = { Text(u.label, fontSize = 11.sp) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                NumField(session.bombDeltaTText, viewModel::updateBombDeltaT, "Temp Rise ΔT (°C)", Modifier.weight(1f).testTag("bomb_dt_input"))
                NumField(session.bombWireHeatText, viewModel::updateBombWireHeat, "Wire Heat q_wire (J)", Modifier.weight(1f))
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                BombInputMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = inMode == mode,
                        onClick = { viewModel.setBombInputMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(idx, BombInputMode.entries.size)
                    ) {
                        Text(mode.label, fontSize = 12.sp)
                    }
                }
            }

            if (inMode == BombInputMode.MASS_AND_MM) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    NumField(session.bombMassText, viewModel::updateBombMass, "Sample Mass (g)", Modifier.weight(1f))
                    NumField(session.bombMolarMassText, viewModel::updateBombMolarMass, "Molar Mass (g/mol)", Modifier.weight(1f))
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    NumField(session.bombDirectMolesText, viewModel::updateBombDirectMoles, "Moles n (${mUnit.label})", Modifier.weight(1f))
                    MolesUnit.entries.forEach { u ->
                        FilterChip(
                            selected = mUnit == u,
                            onClick = { viewModel.setBombDirectMolesUnit(u) },
                            label = { Text(u.label, fontSize = 11.sp) }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                NumField(session.bombDeltaNGasText, viewModel::updateBombDeltaNGas, "Δn_gas (prod − react)", Modifier.weight(1f))
                NumField(session.bombRefTempKText, viewModel::updateBombRefTempK, "Ref Temp T (K)", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CalibrateCard(
    session: CalorimetrySession,
    benzoicResult: BenzoicCalibrationResult?,
    benzoicError: String?,
    waterResult: WaterMixCalibrationResult?,
    waterError: String?,
    viewModel: CalorimetryViewModel
) {
    val sub = session.calSubModeEnum()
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Calibrate Calorimeter Constant", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                CalibrateSubMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = sub == mode,
                        onClick = { viewModel.setCalibrateSubMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(idx, CalibrateSubMode.entries.size),
                        modifier = Modifier.testTag("cal_sub_${mode.name.lowercase()}")
                    ) {
                        Text(if (mode == CalibrateSubMode.BENZOIC_ACID) "Benzoic Acid" else "Hot + Cold Water", fontSize = 12.sp)
                    }
                }
            }

            if (sub == CalibrateSubMode.BENZOIC_ACID) {
                Text(
                    text = "Uses exact NIST standard heat of combustion (−26.434 kJ/g).",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                NumField(session.calBenzoicMassText, viewModel::updateCalBenzoicMass, "Benzoic Acid Mass (g)", Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    NumField(session.calBenzoicWireJText, viewModel::updateCalBenzoicWire, "Wire Heat q_wire (J)", Modifier.weight(1f))
                    NumField(session.calBenzoicDeltaTText, viewModel::updateCalBenzoicDeltaT, "Measured ΔT (°C)", Modifier.weight(1f))
                }
                if (benzoicResult != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ScienceTeal.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, ScienceTeal.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Calibrated Bomb Capacity (C_bomb)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${CalorimetryEngine.formatNum(benzoicResult.cBombKjPerC, 3)} kJ/°C",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = ScienceTeal
                            )
                            Text("${CalorimetryEngine.formatNum(benzoicResult.cBombJPerC, 1)} J/°C", fontSize = 12.sp, color = TextDark)
                        }
                    }
                    Button(
                        onClick = viewModel::applyBenzoicCalibrationToBomb,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        modifier = Modifier.fillMaxWidth().testTag("apply_to_bomb_button")
                    ) {
                        Text("Apply to Bomb Mode")
                    }
                } else {
                    InlineErrorCard(benzoicError ?: "Enter calibration values.")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    NumField(session.calColdMassText, viewModel::updateCalColdMass, "m_cold (g)", Modifier.weight(1f))
                    NumField(session.calColdTempText, viewModel::updateCalColdTemp, "T_cold (°C)", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    NumField(session.calHotMassText, viewModel::updateCalHotMass, "m_hot (g)", Modifier.weight(1f))
                    NumField(session.calHotTempText, viewModel::updateCalHotTemp, "T_hot (°C)", Modifier.weight(1f))
                }
                NumField(session.calFinalTempText, viewModel::updateCalFinalTemp, "Final Equilibrium T_f (°C)", Modifier.fillMaxWidth())
                if (waterResult != null) {
                    val accent = if (waterResult.isNegativeWarning) Color(0xFFB45309) else ScienceEmerald
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Coffee-Cup Capacity (C_cal)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${CalorimetryEngine.formatNum(waterResult.cCalJPerC, 2)} J/°C",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            if (waterResult.isNegativeWarning) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                    Text("Negative C_cal indicates thermal drift or thermometer bias.", fontSize = 11.sp, color = accent)
                                }
                            }
                        }
                    }
                    Button(
                        onClick = viewModel::applyWaterCalibrationToCoffeeCup,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        modifier = Modifier.fillMaxWidth().testTag("apply_to_coffee_cup_button")
                    ) {
                        Text("Apply to Coffee-Cup Mode")
                    }
                } else {
                    InlineErrorCard(waterError ?: "Enter valid mixing temperatures.")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReactionHeatHeroCard(
    title: String,
    primaryEnergyKj: Double,
    primaryEnergyKcal: Double,
    energyUnit: EnergyUnit,
    isExothermic: Boolean,
    subtitlePills: List<String>,
    extraNote: String? = null
) {
    val start = if (isExothermic) ExoStart else EndoStart
    val end = if (isExothermic) ExoEnd else EndoEnd
    val primaryText = if (energyUnit == EnergyUnit.KJ_MOL) {
        "${CalorimetryEngine.formatSigned(primaryEnergyKj, 2)} kJ/mol"
    } else {
        "${CalorimetryEngine.formatSigned(primaryEnergyKcal, 2)} kcal/mol"
    }
    val secondaryText = if (energyUnit == EnergyUnit.KJ_MOL) {
        "(${CalorimetryEngine.formatSigned(primaryEnergyKcal, 2)} kcal/mol)"
    } else {
        "(${CalorimetryEngine.formatSigned(primaryEnergyKj, 2)} kJ/mol)"
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(colors = listOf(start, end)))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.88f),
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .padding(end = 4.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.22f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isExothermic) Icons.Default.LocalFireDepartment else Icons.Default.Thermostat,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isExothermic) "Exothermic (Heat Released)" else "Endothermic (Heat Absorbed)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
                Text(primaryText, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(secondaryText, fontSize = 13.sp, color = Color.White.copy(alpha = 0.9f))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    subtitlePills.forEach { pill ->
                        Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.2f)) {
                            Text(pill, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                        }
                    }
                }
                extraNote?.let {
                    Text(it, fontSize = 11.sp, color = Color.White.copy(alpha = 0.88f))
                }
            }
        }
    }
}

@Composable
private fun NumField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}

@Composable
private fun InlineErrorCard(message: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text = message, fontSize = 12.sp, color = Color(0xFFB45309), modifier = Modifier.padding(14.dp))
    }
}
