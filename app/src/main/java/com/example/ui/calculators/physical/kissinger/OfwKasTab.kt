package com.example.ui.calculators.physical.kissinger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale

private val WarnAmberBg = Color(0xFFFFFBEB)
private val WarnAmberText = Color(0xFF92400E)
private val OkGreenBg = Color(0xFFECFDF5)
private val OkGreenText = Color(0xFF065F46)
private val MultiPurpleBg = Color(0xFFF3E8FF)
private val MultiPurpleText = Color(0xFF6B21A8)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfwKasTab(
    state: KissingerUiState,
    viewModel: KissingerViewModel,
    onUseMeanEaInArrhenius: () -> Unit
) {
    var sampleMenuExpanded by remember { mutableStateOf(false) }
    var showCsvDialog by remember { mutableStateOf(false) }
    var matrixExpanded by remember { mutableStateOf(false) }

    val analysis = state.isoAnalysis
    val focus = state.isoFocusMethod
    val summary = analysis.summaries[focus]

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("ofw_kas_tab_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Data Source Banner & Quick Actions
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.isoSourceLabel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ScienceTeal.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, ScienceTeal.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, tint = ScienceTeal, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = state.isoSourceLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = ScienceTeal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box {
                                FilledTonalButton(
                                    onClick = { sampleMenuExpanded = true },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("iso_load_sample_button")
                                ) {
                                    Text("Load Sample")
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                }
                                DropdownMenu(
                                    expanded = sampleMenuExpanded,
                                    onDismissRequest = { sampleMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Single-Step Polymer (Ea ≈ 168 kJ/mol)") },
                                        onClick = {
                                            sampleMenuExpanded = false
                                            viewModel.loadIsoSampleSingleStep()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Multi-Step Composite (Ea: 95 → 185 kJ/mol)") },
                                        onClick = {
                                            sampleMenuExpanded = false
                                            viewModel.loadIsoSampleMultiStep()
                                        }
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { showCsvDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("iso_paste_csv_button")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Paste CSV")
                            }

                            OutlinedButton(
                                onClick = { matrixExpanded = !matrixExpanded },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("iso_edit_matrix_toggle")
                            ) {
                                Text("Edit Matrix")
                                Icon(
                                    if (matrixExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = matrixExpanded) {
                            state.extractedIsoMatrix?.let { matrix ->
                                EditableIsoMatrixPanel(
                                    matrix = matrix,
                                    onUpdateCellTempC = viewModel::updateIsoMatrixCellTempC
                                )
                            }
                        }
                    }
                }
            }

            // Hero Summary Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.25f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("iso_hero_summary_card")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        PrimaryPurple.copy(alpha = 0.10f),
                                        ScienceTeal.copy(alpha = 0.08f)
                                    )
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IsoMethod.entries.forEach { method ->
                                    FilterChip(
                                        selected = focus == method,
                                        onClick = { viewModel.selectIsoFocusMethod(method) },
                                        label = { Text(method.displayLabel, maxLines = 1) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.16f),
                                            selectedLabelColor = PrimaryPurple
                                        ),
                                        modifier = Modifier.testTag("iso_method_chip_${method.name.lowercase()}")
                                    )
                                }
                            }

                            if (summary != null) {
                                val (diagBg, diagFg) = when (summary.diagnosis) {
                                    IctacMechanismDiagnosis.SINGLE_STEP -> OkGreenBg to OkGreenText
                                    IctacMechanismDiagnosis.MODERATE -> WarnAmberBg to WarnAmberText
                                    IctacMechanismDiagnosis.MULTI_STEP -> MultiPurpleBg to MultiPurpleText
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "MEAN ACTIVATION ENERGY (${focus.shortLabel.uppercase()})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                                            color = PrimaryPurple
                                        )
                                        Text(
                                            text = String.format(Locale.US, "%.1f ± %.1f kJ/mol", summary.meanEaKj, summary.sdEaKj),
                                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = TextDark
                                        )
                                        Text(
                                            text = String.format(
                                                Locale.US,
                                                "%.1f kcal/mol  ·  Mean R² = %.4f  ·  CV = %.1f%%",
                                                summary.meanEaKj * IsoconversionalThermalEngine.KJ_TO_KCAL,
                                                summary.meanRSquared,
                                                summary.cvPercent
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = diagBg,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("iso_diagnosis_badge")
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = summary.diagnosis.badgeLabel,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = diagFg
                                        )
                                        Text(
                                            text = summary.diagnosis.explanation,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = diagFg.copy(alpha = 0.9f)
                                        )
                                    }
                                }

                                // 3-Method compact comparison strip
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IsoMethod.entries.forEach { m ->
                                        val s = analysis.summaries[m]
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                            border = BorderStroke(
                                                if (m == focus) 1.5.dp else 1.dp,
                                                if (m == focus) PrimaryPurple else OutlineColor
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(m.shortLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    s?.let { String.format(Locale.US, "%.1f", it.meanEaKj) } ?: "—",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                                                    color = TextDark
                                                )
                                                Text("kJ/mol", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = analysis.errorMessage ?: "Load a sample or send data from TGA Digitizer.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Dual-View Interactive Scientific Chart
            item {
                OfwKasChartCard(
                    analysis = analysis,
                    focusMethod = focus,
                    chartMode = state.isoChartMode,
                    onSelectChartMode = viewModel::selectIsoChartMode
                )
            }

            // Per-Conversion Results Table (α = 0.1 -> 0.9)
            if (analysis.slices.isNotEmpty()) {
                item {
                    PerConversionTableCard(analysis = analysis)
                }
            }

            // Isothermal Thermal Lifetime Estimator Card
            item {
                ThermalLifetimeCard(
                    state = state,
                    onSelectAlphaFail = viewModel::selectIsoLifetimeAlpha,
                    onUpdateServiceTemp = viewModel::updateIsoServiceTemp
                )
            }

            // 1-Click Send to Arrhenius
            if (summary != null) {
                item {
                    Button(
                        onClick = onUseMeanEaInArrhenius,
                        colors = ButtonDefaults.buttonColors(containerColor = ScienceTeal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("iso_send_to_arrhenius_button")
                    ) {
                        Text("Use Mean Ea in Arrhenius Predictor", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showCsvDialog) {
        IsoPasteCsvDialog(
            onDismiss = { showCsvDialog = false },
            onImport = { csv ->
                viewModel.importIsoMatrixCsv(csv)
                showCsvDialog = false
            }
        )
    }
}

@Composable
private fun PerConversionTableCard(analysis: IsoAnalysisResult) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iso_per_alpha_table")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Per-Conversion Results (kJ/mol)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextDark
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                Text("α", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.6f))
                Text("Starink", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                Text("KAS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                Text("OFW", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                Text("R²", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
            }

            analysis.slices.forEach { slice ->
                val st = slice.fits[IsoMethod.STARINK]
                val ka = slice.fits[IsoMethod.KAS]
                val of = slice.fits[IsoMethod.OFW]
                val lowR2 = (st?.rSquared ?: 1.0) < 0.97
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (lowR2) WarnAmberBg else Color.Transparent, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        String.format(Locale.US, "%.2f", slice.alpha),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                        color = PrimaryPurple,
                        modifier = Modifier.weight(0.6f)
                    )
                    Text(
                        st?.let { String.format(Locale.US, "%.1f", it.eaKjPerMol) } ?: "—",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace),
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        ka?.let { String.format(Locale.US, "%.1f", it.eaKjPerMol) } ?: "—",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.9f)
                    )
                    Text(
                        of?.let { String.format(Locale.US, "%.1f", it.eaKjPerMol) } ?: "—",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.9f)
                    )
                    Text(
                        st?.let { String.format(Locale.US, "%.4f", it.rSquared) } ?: "—",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = if (lowR2) FontWeight.Bold else FontWeight.Normal),
                        color = if (lowR2) WarnAmberText else ScienceTeal,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.8f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ThermalLifetimeCard(
    state: KissingerUiState,
    onSelectAlphaFail: (Double) -> Unit,
    onUpdateServiceTemp: (String) -> Unit
) {
    val lt = state.isoLifetimeResult
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ScienceBlue.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iso_lifetime_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Isothermal Thermal Lifetime Estimator",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = ScienceBlue
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Failure α:", style = MaterialTheme.typography.labelMedium)
                listOf(0.05, 0.10, 0.50).forEach { a ->
                    FilterChip(
                        selected = kotlin.math.abs(state.isoLifetimeAlpha - a) < 0.01,
                        onClick = { onSelectAlphaFail(a) },
                        label = { Text("${(a * 100).toInt()}%") },
                        modifier = Modifier.testTag("iso_lifetime_alpha_${(a * 100).toInt()}")
                    )
                }
            }

            OutlinedTextField(
                value = state.isoServiceTempText,
                onValueChange = onUpdateServiceTemp,
                label = { Text("Target Service Temperature (°C)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("iso_service_temp_input")
            )

            if (lt != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ScienceBlue.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Estimated Time to ${(lt.alphaFail * 100).toInt()}% Conversion at ${String.format(Locale.US, "%.0f", lt.serviceTempC)} °C",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = lt.formattedDuration,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = ScienceBlue
                        )
                        Text(
                            text = "ASTM E1641 / Senum–Yang integral using Ea = ${String.format(Locale.US, "%.1f", lt.eaKjPerMol)} kJ/mol " +
                                "(ref: β = ${String.format(Locale.US, "%.0f", lt.refBetaCPerMin)} °C/min, T_ref = ${String.format(Locale.US, "%.1f", lt.refTempC)} °C).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Text(
                text = "Engineering caveat: Extrapolating non-isothermal TGA far below experimental temperatures assumes no change in reaction mechanism or phase transition.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EditableIsoMatrixPanel(
    matrix: TgaIsoMatrix,
    onUpdateCellTempC: (betaCPerMin: Double, alpha: Double, tempCText: String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = OutlineColor)
        Text(
            text = "Temperatures in °C (scroll horizontally for all β columns)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("α", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(vertical = 12.dp))
                matrix.alphas.forEach { a ->
                    Box(modifier = Modifier.height(52.dp), contentAlignment = Alignment.CenterStart) {
                        Text(String.format(Locale.US, "%.2f", a), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = PrimaryPurple)
                    }
                }
            }
            matrix.rows.sortedBy { it.betaCPerMin }.forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.width(86.dp)) {
                    Text(
                        "${String.format(Locale.US, "%.0f", row.betaCPerMin)} °C/m",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    )
                    matrix.alphas.forEach { a ->
                        val tC = row.tempsAtAlphaK[a]?.minus(273.15)
                        var local by remember(row.betaCPerMin, a, tC) {
                            mutableStateOf(tC?.let { String.format(Locale.US, "%.1f", it) } ?: "")
                        }
                        OutlinedTextField(
                            value = local,
                            onValueChange = {
                                local = it
                                onUpdateCellTempC(row.betaCPerMin, a, it)
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.height(52.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IsoPasteCsvDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste T(α, β) CSV Matrix", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Format: α, T(β1), T(β2), T(β3)... Optional header row with β values.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("alpha,5,10,15,20\n0.1,330.2,342.0,349.1,354.5\n0.5,367.0,379.0,386.8,392.4") },
                    minLines = 5,
                    maxLines = 10,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(text) },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) {
                Text("Import")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
