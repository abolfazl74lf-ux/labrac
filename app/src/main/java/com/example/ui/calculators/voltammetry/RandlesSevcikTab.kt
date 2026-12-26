package com.example.ui.calculators.voltammetry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private val RandlesAmber = Color(0xFFD97706)
private val RandlesOrange = Color(0xFFEA580C)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RandlesSevcikTab(
    queuedBridgePoints: List<RandlesSevcikPoint>,
    onClearBridgeQueue: () -> Unit,
    onShareExportChanged: (String) -> Unit = {}
) {
    var solveMode by remember { mutableStateOf(RandlesSolveMode.FIND_ECSA) }
    var plotMode by remember { mutableStateOf(RandlesPlotMode.RANDLES_SQRT_V) }
    var selectedPresetId by remember { mutableStateOf(REDOX_PROBE_PRESETS.first().id) }
    var currentUnit by remember { mutableStateOf(CvCurrentUnit.MICROAMPS) }
    var concUnit by remember { mutableStateOf(RandlesConcUnit.MM) }
    var tempUnit by remember { mutableStateOf(RandlesTempUnit.CELSIUS) }

    var nText by remember { mutableStateOf("1") }
    var concText by remember { mutableStateOf("5") }
    var tempText by remember { mutableStateOf("25") }
    var diffusionText by remember { mutableStateOf("7.6e-6") }
    var areaText by remember { mutableStateOf("0.071") }

    var rows by remember { mutableStateOf(RandlesSevcikEngine.sampleFerriFerroRows()) }
    var ingestedBridgeIds by remember { mutableStateOf(emptySet<String>()) }
    var showCsvDialog by remember { mutableStateOf(false) }

    // Automatically ingest newly pushed points from Tab 1 (CV Digitizer)
    LaunchedEffect(queuedBridgePoints) {
        val fresh = queuedBridgePoints.filter { it.id !in ingestedBridgeIds }
        if (fresh.isNotEmpty()) {
            val mapped = fresh.map { pt ->
                RandlesDataRow(
                    id = pt.id,
                    scanRateMvS = VoltammetryMathEngine.formatCompact(pt.scanRateMvS, 2),
                    ipaText = pt.ipa?.let { VoltammetryMathEngine.formatCompact(it, 3) }.orEmpty(),
                    ipcText = pt.ipc?.let { VoltammetryMathEngine.formatCompact(it, 3) }.orEmpty(),
                    sourceHint = "CV"
                )
            }
            // Replace initial sample rows on first real CV handoff so the table isn't mixed
            val existingClean = if (ingestedBridgeIds.isEmpty() && rows.all { it.sourceHint == "Sample" }) {
                emptyList()
            } else rows
            rows = (existingClean + mapped).sortedBy {
                VoltammetryMathEngine.parseDouble(it.scanRateMvS) ?: Double.MAX_VALUE
            }
            currentUnit = fresh.last().currentUnit
            ingestedBridgeIds = ingestedBridgeIds + fresh.map { it.id }
        }
    }

    val analysis = remember(solveMode, rows, currentUnit, nText, concText, concUnit, tempText, tempUnit, diffusionText, areaText) {
        val n = nText.toIntOrNull()?.takeIf { it > 0 } ?: 1
        val conc = VoltammetryMathEngine.parseDouble(concText) ?: 0.0
        val tempK = VoltammetryMathEngine.parseDouble(tempText)?.let { tempUnit.toKelvin(it) } ?: 298.15
        val d = VoltammetryMathEngine.parseDouble(diffusionText)
        val a = VoltammetryMathEngine.parseDouble(areaText)
        RandlesSevcikEngine.analyze(
            solveMode = solveMode,
            rows = rows,
            currentUnit = currentUnit,
            electronCountN = n,
            concValue = conc,
            concUnit = concUnit,
            tempKelvin = tempK,
            knownDiffusionCm2S = d,
            knownAreaCm2 = a
        )
    }

    LaunchedEffect(analysis, rows, currentUnit, nText, concText, concUnit, tempText, tempUnit) {
        val text = buildString {
            appendLine("Voltammetry Digitizer — Randles–Ševčík & ECSA")
            appendLine("Mode: ${solveMode.label} | n = $nText | C = $concText ${concUnit.label} | T = $tempText ${tempUnit.label}")
            analysis?.let { a ->
                val lbl = if (solveMode == RandlesSolveMode.FIND_ECSA) "ECSA (A)" else "Diffusion Coeff (D)"
                val valStr = a.solvedValueAnodic?.let { v ->
                    if (solveMode == RandlesSolveMode.FIND_ECSA) "${VoltammetryMathEngine.formatCompact(v, 4)} cm²"
                    else String.format(Locale.US, "%.2e cm²/s", v)
                } ?: "—"
                appendLine("$lbl: $valStr | R² = ${String.format(Locale.US, "%.4f", a.anodicFit?.rSquared ?: 0.0)}")
                a.bValue?.let { b ->
                    appendLine("Power-Law b-value: ${String.format(Locale.US, "%.3f", b)} (${a.mechanismTier?.label.orEmpty()})")
                }
            }
            appendLine()
            appendLine("ScanRate_mV_s,Ipa_${currentUnit.label},Ipc_${currentUnit.label}")
            rows.forEach { r -> appendLine("${r.scanRateMvS},${r.ipaText},${r.ipcText}") }
        }
        onShareExportChanged(text)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Solve-For & Probe Presets Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Solve For",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RandlesSolveMode.entries.forEach { mode ->
                            FilterChip(
                                selected = solveMode == mode,
                                onClick = { solveMode = mode },
                                label = { Text(mode.label, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                ),
                                modifier = Modifier.testTag("randles_solve_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Text(
                        text = "Redox Probe Preset",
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
                        REDOX_PROBE_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = selectedPresetId == preset.id,
                                onClick = {
                                    selectedPresetId = preset.id
                                    if (!preset.isCustom) {
                                        nText = preset.n.toString()
                                        preset.diffusionCm2S?.let {
                                            diffusionText = String.format(Locale.US, "%.1e", it)
                                        }
                                        preset.concValue?.let {
                                            concText = VoltammetryMathEngine.formatCompact(it, 2)
                                        }
                                        concUnit = preset.concUnit
                                    }
                                },
                                label = { Text(preset.shortLabel, maxLines = 1) }
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = nText,
                            onValueChange = {
                                nText = it.filter { ch -> ch.isDigit() }.take(1)
                                selectedPresetId = "custom"
                            },
                            label = { Text("Electrons n") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                        OutlinedTextField(
                            value = concText,
                            onValueChange = {
                                concText = it
                                selectedPresetId = "custom"
                            },
                            label = { Text("Conc (${concUnit.label})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1.2f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RandlesConcUnit.entries.forEach { u ->
                                FilterChip(
                                    selected = concUnit == u,
                                    onClick = { concUnit = u },
                                    label = { Text(u.label) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RandlesTempUnit.entries.forEach { u ->
                                FilterChip(
                                    selected = tempUnit == u,
                                    onClick = {
                                        if (tempUnit != u) {
                                            VoltammetryMathEngine.parseDouble(tempText)?.let { v ->
                                                val k = tempUnit.toKelvin(v)
                                                tempText = VoltammetryMathEngine.formatCompact(u.fromKelvin(k), 1)
                                            }
                                            tempUnit = u
                                        }
                                    },
                                    label = { Text(u.label) }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tempText,
                            onValueChange = { tempText = it },
                            label = { Text("Temp (${tempUnit.label})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                        if (solveMode == RandlesSolveMode.FIND_ECSA) {
                            OutlinedTextField(
                                value = diffusionText,
                                onValueChange = {
                                    diffusionText = it
                                    selectedPresetId = "custom"
                                },
                                label = { Text("D (cm²/s)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                singleLine = true,
                                modifier = Modifier.weight(1.3f)
                            )
                        } else {
                            OutlinedTextField(
                                value = areaText,
                                onValueChange = { areaText = it },
                                label = { Text("Area A (cm²)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1.3f)
                            )
                        }
                    }
                }
            }
        }

        // 2. Results & Power-Law Mechanism Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("randles_results_card")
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
                            text = if (solveMode == RandlesSolveMode.FIND_ECSA) {
                                "ECSA Regression Results"
                            } else {
                                "Diffusion Coeff (D) Results"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        analysis?.mechanismTier?.let { tier ->
                            val (bg, fg) = when (tier) {
                                RandlesMechanismTier.DIFFUSION -> ScienceEmerald.copy(alpha = 0.14f) to ScienceEmerald
                                RandlesMechanismTier.MIXED -> RandlesAmber.copy(alpha = 0.16f) to RandlesAmber
                                RandlesMechanismTier.CAPACITIVE -> ScienceBlue.copy(alpha = 0.14f) to ScienceBlue
                            }
                            Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = tier.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = fg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (analysis == null) {
                        Text(
                            text = "Enter at least 2 valid (ν, Ip) scan-rate rows to fit Randles–Ševčík and power-law kinetics.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val primaryLabel = if (solveMode == RandlesSolveMode.FIND_ECSA) "ECSA (Anodic A)" else "D (Anodic)"
                        val primaryVal = analysis.solvedValueAnodic?.let { v ->
                            if (solveMode == RandlesSolveMode.FIND_ECSA) {
                                "${VoltammetryMathEngine.formatCompact(v, 4)} cm²"
                            } else {
                                String.format(Locale.US, "%.2e cm²/s", v)
                            }
                        } ?: "—"

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            RandlesResultTile(
                                label = primaryLabel,
                                value = primaryVal,
                                sub = analysis.anodicFit?.let { "R² = ${String.format(Locale.US, "%.4f", it.rSquared)}" } ?: "",
                                accent = PrimaryPurple,
                                modifier = Modifier.weight(1f)
                            )
                            RandlesResultTile(
                                label = "Power-Law b-value",
                                value = analysis.bValue?.let { String.format(Locale.US, "%.3f", it) } ?: "—",
                                sub = analysis.powerLawFit?.let { "R² = ${String.format(Locale.US, "%.4f", it.rSquared)}" } ?: "log|Ip| vs log ν",
                                accent = ScienceTeal,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        analysis.solvedValueCathodic?.let { vc ->
                            val cLabel = if (solveMode == RandlesSolveMode.FIND_ECSA) "ECSA (Cathodic)" else "D (Cathodic)"
                            val cVal = if (solveMode == RandlesSolveMode.FIND_ECSA) {
                                "${VoltammetryMathEngine.formatCompact(vc, 4)} cm²"
                            } else {
                                String.format(Locale.US, "%.2e cm²/s", vc)
                            }
                            Text(
                                text = "$cLabel: $cVal · R² = ${String.format(Locale.US, "%.4f", analysis.cathodicFit?.rSquared ?: 0.0)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        analysis.anodicFit?.let { fit ->
                            Text(
                                text = "Ip = ${VoltammetryMathEngine.formatCompact(fit.slope, 2)}·√ν + (${VoltammetryMathEngine.formatCompact(fit.intercept, 2)}) ${currentUnit.label} · T = ${VoltammetryMathEngine.formatCompact(analysis.tempKelvin, 1)} K",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                }
            }
        }

        // 3. Toggleable Live Canvas Plot
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RandlesPlotMode.entries.forEach { pm ->
                            FilterChip(
                                selected = plotMode == pm,
                                onClick = { plotMode = pm },
                                label = { Text(pm.label, fontWeight = FontWeight.Medium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                )
                            )
                        }
                    }
                    RandlesRegressionCanvas(
                        analysis = analysis,
                        plotMode = plotMode,
                        currentUnit = currentUnit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    )
                }
            }
        }

        // 4. Editable (ν, Ipa, Ipc) Multi-Scan-Rate Table
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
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
                            text = "Scan-Rate Table (${rows.size} pts)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(CvCurrentUnit.MICROAMPS, CvCurrentUnit.MILLIAMPS, CvCurrentUnit.AMPS).forEach { u ->
                                FilterChip(
                                    selected = currentUnit == u,
                                    onClick = { currentUnit = u },
                                    label = { Text(u.label) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                rows = RandlesSevcikEngine.sampleFerriFerroRows()
                                currentUnit = CvCurrentUnit.MICROAMPS
                                selectedPresetId = "ferri"
                                nText = "1"
                                concText = "5"
                                concUnit = RandlesConcUnit.MM
                                diffusionText = "7.6e-6"
                                tempText = "25"
                                tempUnit = RandlesTempUnit.CELSIUS
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Load Sample")
                        }
                        OutlinedButton(
                            onClick = { showCsvDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste CSV")
                        }
                        OutlinedButton(
                            onClick = {
                                rows = rows + RandlesDataRow(scanRateMvS = "", ipaText = "", ipcText = "")
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Row")
                        }
                        if (queuedBridgePoints.isNotEmpty()) {
                            TextButton(onClick = {
                                onClearBridgeQueue()
                                ingestedBridgeIds = emptySet()
                            }) {
                                Text("Clear Queue")
                            }
                        }
                    }

                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("ν (mV/s)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B), modifier = Modifier.weight(0.95f))
                        Text("Ipa (${currentUnit.label})", style = MaterialTheme.typography.labelSmall, color = RandlesOrange, modifier = Modifier.weight(1f))
                        Text("Ipc (opt)", style = MaterialTheme.typography.labelSmall, color = ScienceBlue, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(40.dp))
                    }

                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = row.scanRateMvS,
                                onValueChange = { txt ->
                                    rows = rows.map { if (it.id == row.id) it.copy(scanRateMvS = txt) else it }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(0.95f)
                            )
                            OutlinedTextField(
                                value = row.ipaText,
                                onValueChange = { txt ->
                                    rows = rows.map { if (it.id == row.id) it.copy(ipaText = txt) else it }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = row.ipcText,
                                onValueChange = { txt ->
                                    rows = rows.map { if (it.id == row.id) it.copy(ipcText = txt) else it }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { rows = rows.filterNot { it.id == row.id } }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete row",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCsvDialog) {
        var csv by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCsvDialog = false },
            title = { Text("Paste (ν, Ipa, Ipc) CSV", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = csv,
                    onValueChange = { csv = it },
                    placeholder = { Text("10, 26.4, -26.0\n25, 41.8, -41.2\n50, 59.1, -58.4") },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = RandlesSevcikEngine.parseCsvRows(csv)
                        if (parsed.isNotEmpty()) {
                            rows = parsed
                            showCsvDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) { Text("Load Rows") }
            },
            dismissButton = {
                TextButton(onClick = { showCsvDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun RandlesRegressionCanvas(
    analysis: RandlesAnalysisResult?,
    plotMode: RandlesPlotMode,
    currentUnit: CvCurrentUnit,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val padL = 54.dp.toPx()
        val padR = 16.dp.toPx()
        val padT = 16.dp.toPx()
        val padB = 34.dp.toPx()
        val plotW = (size.width - padL - padR).coerceAtLeast(10f)
        val plotH = (size.height - padT - padB).coerceAtLeast(10f)

        val primaryPts = if (plotMode == RandlesPlotMode.RANDLES_SQRT_V) {
            analysis?.anodicPlotPoints.orEmpty()
        } else {
            analysis?.logPlotPoints.orEmpty()
        }
        val secondaryPts = if (plotMode == RandlesPlotMode.RANDLES_SQRT_V) {
            analysis?.cathodicPlotPoints.orEmpty()
        } else emptyList()

        val allPts = primaryPts + secondaryPts
        val gridPaint = Color(0xFFE2E8F0)
        val axisPaint = Color(0xFF334155)
        val tickPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(71, 85, 105)
            textSize = 9.5.sp.toPx()
            isAntiAlias = true
        }

        // Draw frame & grid
        for (k in 0..4) {
            val fx = k / 4f
            val fy = k / 4f
            drawLine(gridPaint, Offset(padL + fx * plotW, padT), Offset(padL + fx * plotW, padT + plotH), strokeWidth = 1f)
            drawLine(gridPaint, Offset(padL, padT + fy * plotH), Offset(padL + plotW, padT + fy * plotH), strokeWidth = 1f)
        }
        drawLine(axisPaint, Offset(padL, padT + plotH), Offset(padL + plotW, padT + plotH), strokeWidth = 2f)
        drawLine(axisPaint, Offset(padL, padT), Offset(padL, padT + plotH), strokeWidth = 2f)

        if (allPts.isEmpty()) {
            val emptyPaint = android.graphics.Paint().apply {
                color = android.graphics.Color.rgb(100, 116, 139)
                textSize = 12.sp.toPx()
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
            }
            drawContext.canvas.nativeCanvas.drawText("Add ≥ 2 scan-rate points to plot", padL + plotW / 2f, padT + plotH / 2f, emptyPaint)
            return@Canvas
        }

        val rawXMin = allPts.minOf { it.first }
        val rawXMax = allPts.maxOf { it.first }
        val rawYMin = allPts.minOf { it.second }
        val rawYMax = allPts.maxOf { it.second }
        val xPad = max(1e-4, (rawXMax - rawXMin) * 0.12)
        val yPad = max(1e-4, (rawYMax - rawYMin) * 0.14)
        val xMin = if (plotMode == RandlesPlotMode.RANDLES_SQRT_V) min(0.0, rawXMin - xPad) else rawXMin - xPad
        val xMax = rawXMax + xPad
        val yMin = if (plotMode == RandlesPlotMode.RANDLES_SQRT_V) min(0.0, rawYMin - yPad) else rawYMin - yPad
        val yMax = rawYMax + yPad

        fun px(x: Double) = padL + (((x - xMin) / (xMax - xMin)).toFloat()) * plotW
        fun py(y: Double) = padT + plotH - (((y - yMin) / (yMax - yMin)).toFloat()) * plotH

        // Regression line
        val fit = if (plotMode == RandlesPlotMode.RANDLES_SQRT_V) analysis?.anodicFit else analysis?.powerLawFit
        fit?.let {
            val y1 = it.slope * xMin + it.intercept
            val y2 = it.slope * xMax + it.intercept
            drawLine(
                color = PrimaryPurple.copy(alpha = 0.85f),
                start = Offset(px(xMin), py(y1).coerceIn(padT, padT + plotH)),
                end = Offset(px(xMax), py(y2).coerceIn(padT, padT + plotH)),
                strokeWidth = 2.4.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
            )
        }

        secondaryPts.forEach { (x, y) ->
            drawCircle(color = ScienceBlue, radius = 4.5.dp.toPx(), center = Offset(px(x), py(y)))
        }
        primaryPts.forEach { (x, y) ->
            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(px(x), py(y)))
            drawCircle(color = RandlesOrange, radius = 4.5.dp.toPx(), center = Offset(px(x), py(y)))
        }

        // Axis ticks & labels
        tickPaint.textAlign = android.graphics.Paint.Align.CENTER
        drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.2f", xMin), padL, padT + plotH + 14.dp.toPx(), tickPaint)
        drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.2f", xMax), padL + plotW, padT + plotH + 14.dp.toPx(), tickPaint)
        val xLabel = if (plotMode == RandlesPlotMode.RANDLES_SQRT_V) "√ν  (V/s)¹/²" else "log₁₀(ν / V·s⁻¹)"
        drawContext.canvas.nativeCanvas.drawText(xLabel, padL + plotW / 2f, size.height - 4.dp.toPx(), tickPaint)

        tickPaint.textAlign = android.graphics.Paint.Align.RIGHT
        drawContext.canvas.nativeCanvas.drawText(VoltammetryMathEngine.formatCompact(yMin, 1), padL - 6.dp.toPx(), padT + plotH, tickPaint)
        drawContext.canvas.nativeCanvas.drawText(VoltammetryMathEngine.formatCompact(yMax, 1), padL - 6.dp.toPx(), padT + 8.dp.toPx(), tickPaint)
        val yLabel = if (plotMode == RandlesPlotMode.RANDLES_SQRT_V) "|Ip| (${currentUnit.label})" else "log₁₀|Ip (A)|"
        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(-90f, 12.dp.toPx(), padT + plotH / 2f)
        tickPaint.textAlign = android.graphics.Paint.Align.CENTER
        drawContext.canvas.nativeCanvas.drawText(yLabel, 12.dp.toPx(), padT + plotH / 2f, tickPaint)
        drawContext.canvas.nativeCanvas.restore()
    }
}

@Composable
private fun RandlesResultTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.06f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.18f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) {
                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
