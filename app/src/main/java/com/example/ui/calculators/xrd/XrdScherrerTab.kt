package com.example.ui.calculators.xrd

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val WarnAmberBg = Color(0xFFFEF3C7)
private val WarnAmberFg = Color(0xFF92400E)
private val GoodGreenBg = Color(0xFFDCFCE7)
private val GoodGreenFg = Color(0xFF166534)
private val ErrorRedBg = Color(0xFFFEE2E2)
private val ErrorRedFg = Color(0xFF991B1B)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XrdScherrerTab(
    state: XrdUiState,
    viewModel: XrdViewModel
) {
    val analysis = remember(
        state.peaks,
        state.useCustomScherrerPeaks,
        state.scherrerCustomPeaks,
        state.anode,
        state.customLambdaA,
        state.scherrerK,
        state.betaInstDeg,
        state.broadeningModel
    ) { state.scherrerAnalysis }

    val ciResult = remember(
        state.ciMethod,
        state.ciAcInput,
        state.ciAaInput,
        state.ciI200Input,
        state.ciIamInput
    ) { state.crystallinityResult }

    var kText by remember { mutableStateOf(String.format(Locale.US, "%.2f", state.scherrerK)) }
    var betaInstText by remember { mutableStateOf(String.format(Locale.US, "%.2f", state.betaInstDeg)) }
    LaunchedEffect(state.scherrerK) {
        val parsed = XrdMathEngine.parseDouble(kText)
        if (parsed == null || abs(parsed - state.scherrerK) > 1e-4) {
            kText = String.format(Locale.US, "%.2f", state.scherrerK)
        }
    }
    LaunchedEffect(state.betaInstDeg) {
        val parsed = XrdMathEngine.parseDouble(betaInstText)
        if (parsed == null || abs(parsed - state.betaInstDeg) > 1e-4) {
            betaInstText = String.format(Locale.US, "%.2f", state.betaInstDeg)
        }
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingPeak by remember { mutableStateOf<ScherrerPeakResult?>(null) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .testTag("xrd_scherrer_tab_list"),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Source Sync & Quick Action Bar
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val syncedCount = state.peaks.count { it.fwhmDeg != null && it.fwhmDeg > 0.0 }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (state.useCustomScherrerPeaks) ScienceBlue.copy(alpha = 0.10f) else ScienceTeal.copy(alpha = 0.10f),
                            border = BorderStroke(
                                1.dp,
                                if (state.useCustomScherrerPeaks) ScienceBlue.copy(alpha = 0.30f) else ScienceTeal.copy(alpha = 0.30f)
                            )
                        ) {
                            Text(
                                text = if (state.useCustomScherrerPeaks) {
                                    "Custom / Sample Table (${analysis.peakResults.size} peaks)  ·  Tap 'Sync Tab 1' to re-import ($syncedCount available)"
                                } else {
                                    "Auto-synced from Tab 1: $syncedCount peak(s) with FWHM  ·  λ = ${String.format(Locale.US, "%.4f Å", state.effectiveLambdaA)}"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (state.useCustomScherrerPeaks) ScienceBlue else ScienceTeal,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilledTonalButton(
                                onClick = viewModel::loadSampleScherrerWhPeaks,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("xrd_wh_load_sample_button")
                            ) {
                                Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Load Sample", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                            }
                            OutlinedButton(
                                onClick = viewModel::syncScherrerPeaksFromTab1,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("xrd_wh_sync_tab1_button")
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sync Tab 1", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { showAddDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("xrd_wh_add_peak_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Peak", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // 2. Global Microstructure Settings Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Microstructure Settings",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextDark
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = PrimaryPurple.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "${state.anode.shortLabel} · ${String.format(Locale.US, "%.4f Å", state.effectiveLambdaA)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = PrimaryPurple,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = kText,
                                onValueChange = { raw ->
                                    kText = raw
                                    XrdMathEngine.parseDouble(raw)?.let { if (it in 0.5..1.5) viewModel.setScherrerK(it) }
                                },
                                label = { Text("Shape Factor K") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("xrd_scherrer_k_input")
                            )
                            OutlinedTextField(
                                value = betaInstText,
                                onValueChange = { raw ->
                                    betaInstText = raw
                                    XrdMathEngine.parseDouble(raw)?.let { if (it in 0.0..2.0) viewModel.setBetaInstDeg(it) }
                                },
                                label = { Text("β_inst (°)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("xrd_beta_inst_input")
                            )
                        }

                        // Quick K presets
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                0.89 to "0.89 Spherical",
                                0.90 to "0.90 Standard",
                                0.94 to "0.94 Cubic"
                            ).forEach { (preset, label) ->
                                val selected = abs(state.scherrerK - preset) < 0.005
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setScherrerK(preset) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                        selectedLabelColor = PrimaryPurple
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        // Broadening subtraction model toggle
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Instrumental Broadening Subtraction",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BroadeningModel.entries.forEach { model ->
                                    FilterChip(
                                        selected = state.broadeningModel == model,
                                        onClick = { viewModel.setBroadeningModel(model) },
                                        label = {
                                            Text(
                                                "${model.shortLabel} ${model.formulaLabel}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                            selectedLabelColor = ScienceTeal
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("xrd_broadening_${model.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Section A — Scherrer Crystallite Size Hero Summary + Table
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ScienceBlue.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("xrd_scherrer_summary_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "A. Scherrer Crystallite Size",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextDark
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                label = "Mean Size D ± SD",
                                value = analysis.meanSizeNm?.let { mean ->
                                    val sd = analysis.sdSizeNm?.let { String.format(Locale.US, " ± %.1f", it) } ?: ""
                                    String.format(Locale.US, "%.1f%s nm", mean, sd)
                                } ?: "—",
                                accent = ScienceBlue,
                                modifier = Modifier.weight(1.35f)
                            )
                            MetricTile(
                                label = "Dislocation δ",
                                value = analysis.meanDislocationM2?.let {
                                    "${XrdScherrerEngine.formatScientific(it)} m⁻²"
                                } ?: "—",
                                accent = ScienceTeal,
                                modifier = Modifier.weight(1.25f)
                            )
                            MetricTile(
                                label = "Peaks",
                                value = "${analysis.validCount}/${analysis.peakResults.size}",
                                accent = PrimaryPurple,
                                modifier = Modifier.weight(0.75f)
                            )
                        }

                        if (analysis.overCorrectedCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ErrorRedBg,
                                border = BorderStroke(1.dp, ErrorRedFg.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = ErrorRedFg, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "${analysis.overCorrectedCount} peak(s) excluded: β_obs ≤ β_inst (${String.format(Locale.US, "%.2f°", state.betaInstDeg)}).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ErrorRedFg
                                    )
                                }
                            }
                        }

                        if (analysis.peakResults.isEmpty()) {
                            Text(
                                text = "No peaks with FWHM yet. Measure FWHM calipers on Tab 1, tap '+ Add Peak', or tap 'Load Sample' for 5 nanocrystalline ZnO peaks.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                            )
                        } else {
                            // Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("2θ (°)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.9f))
                                Text("β_obs", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
                                Text("β_corr", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
                                Text("D (nm)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                                Text("ε (%)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.85f))
                                Spacer(Modifier.width(96.dp))
                            }

                            analysis.peakResults.forEach { pk ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (pk.isOverCorrected) ErrorRedBg.copy(alpha = 0.6f) else Color.Transparent,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(start = 8.dp, end = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        String.format(Locale.US, "%.2f", pk.twoThetaDeg),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    Text(
                                        String.format(Locale.US, "%.3f", pk.fwhmObsDeg),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(0.8f)
                                    )
                                    Text(
                                        if (pk.isOverCorrected) "≤βᵢ" else String.format(Locale.US, "%.3f", pk.betaCorrDeg),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = if (pk.isOverCorrected) ErrorRedFg else TextDark,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(0.8f)
                                    )
                                    Text(
                                        pk.crystalliteSizeNm?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                        color = ScienceBlue,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    Text(
                                        pk.microstrainSingle?.let { String.format(Locale.US, "%.2f%%", it * 100.0) } ?: "—",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(0.85f)
                                    )
                                    Row {
                                        IconButton(onClick = { editingPeak = pk }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit peak", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { viewModel.deleteScherrerPeak(pk.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete peak", modifier = Modifier.size(18.dp), tint = ErrorRedFg)
                                        }
                                    }
                                }
                                HorizontalDivider(color = OutlineColor.copy(alpha = 0.4f))
                            }
                        }
                    }
                }
            }

            // 4. Section B — Williamson–Hall Plot (Size vs. Microstrain Separation)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("xrd_wh_plot_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "B. Williamson–Hall Plot (UDM)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextDark
                        )
                        Text(
                            text = "β_rad cosθ = (Kλ / D_WH) + 4ε_WH sinθ",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val wh = analysis.whResult
                        if (wh == null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Williamson–Hall linear regression requires at least 3 valid peaks (β_obs > β_inst). Currently ${analysis.validCount} valid peak(s). Tap 'Load Sample' above to preview with 5 ZnO peaks.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            val eps = wh.microstrain ?: 0.0
                            val strainBadge = when {
                                eps > 1e-5 -> "Tensile" to WarnAmberBg to WarnAmberFg
                                eps < -1e-5 -> "Compressive" to ScienceBlue.copy(alpha = 0.14f) to ScienceBlue
                                else -> "Zero Strain" to GoodGreenBg to GoodGreenFg
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetricTile(
                                    label = "W–H Size D_WH",
                                    value = wh.crystalliteSizeNm?.let { String.format(Locale.US, "%.1f nm", it) } ?: "Undefined",
                                    accent = if (wh.crystalliteSizeNm != null) ScienceBlue else ErrorRedFg,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricTile(
                                    label = "Microstrain ε_WH",
                                    value = String.format(Locale.US, "%+.3f%%", eps * 100.0),
                                    accent = strainBadge.second,
                                    badgeText = strainBadge.first.first,
                                    badgeBg = strainBadge.first.second,
                                    modifier = Modifier.weight(1.2f)
                                )
                                MetricTile(
                                    label = "Fit R²",
                                    value = String.format(Locale.US, "%.3f", wh.rSquared),
                                    accent = if (wh.rSquared >= 0.85) GoodGreenFg else WarnAmberFg,
                                    modifier = Modifier.weight(0.75f)
                                )
                            }

                            wh.warningMessage?.let { warn ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = WarnAmberBg,
                                    border = BorderStroke(1.dp, WarnAmberFg.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = WarnAmberFg, modifier = Modifier.size(16.dp))
                                        Text(warn, style = MaterialTheme.typography.labelSmall, color = WarnAmberFg)
                                    }
                                }
                            }

                            val validPts = analysis.peakResults.filter { !it.isOverCorrected }
                            WilliamsonHallCanvas(
                                points = validPts,
                                whResult = wh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .testTag("xrd_wh_canvas")
                            )

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = PrimaryPurple.copy(alpha = 0.08f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = wh.equationText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = PrimaryPurple,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 5. Section C — Crystallinity Index (CI %)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("xrd_ci_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "C. Crystallinity Index (CI %)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextDark
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CrystallinityMethod.entries.forEach { method ->
                                FilterChip(
                                    selected = state.ciMethod == method,
                                    onClick = { viewModel.setCrystallinityMethod(method) },
                                    label = { Text(method.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                                        selectedLabelColor = ScienceTeal
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("xrd_ci_method_${method.name.lowercase()}")
                                )
                            }
                        }

                        if (state.ciMethod == CrystallinityMethod.AREA_RATIO) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.ciAcInput,
                                    onValueChange = viewModel::updateCiAc,
                                    label = { Text("Crystalline Area (Ac)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("xrd_ci_ac_input")
                                )
                                OutlinedTextField(
                                    value = state.ciAaInput,
                                    onValueChange = viewModel::updateCiAa,
                                    label = { Text("Amorphous Area (Aa)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("xrd_ci_aa_input")
                                )
                            }
                            if (state.rawXyPoints.isNotEmpty()) {
                                FilledTonalButton(
                                    onClick = viewModel::autoEstimateCiFromRawXy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("xrd_ci_auto_estimate_button")
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Auto-Estimate Ac & Aa from Raw XY", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Text(
                                text = "CI = Ac / (Ac + Aa) × 100% — ideal for polymers, hydrogels & semi-crystalline powders.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.ciI200Input,
                                    onValueChange = viewModel::updateCiI200,
                                    label = { Text("I₂₀₀ Peak (~22.7°)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("xrd_ci_i200_input")
                                )
                                OutlinedTextField(
                                    value = state.ciIamInput,
                                    onValueChange = viewModel::updateCiIam,
                                    label = { Text("I_am Valley (~18°)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("xrd_ci_iam_input")
                                )
                            }
                            Text(
                                text = "CI = (I₂₀₀ − I_am) / I₂₀₀ × 100% — standard Segal method for cellulose & biopolymers.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        ciResult?.let { res ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = GoodGreenBg,
                                border = BorderStroke(1.dp, GoodGreenFg.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("xrd_ci_result_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = res.method.label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = GoodGreenFg
                                    )
                                    Text(
                                        text = String.format(Locale.US, "CI = %.1f%%", res.ciPct),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = GoodGreenFg
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showAddDialog) {
        ScherrerPeakEditDialog(
            title = "Add Peak for Scherrer / W–H",
            initialTwoTheta = "",
            initialFwhm = "",
            onDismiss = { showAddDialog = false },
            onConfirm = { tt, fwhm ->
                viewModel.addScherrerPeak(tt, fwhm)
                showAddDialog = false
            }
        )
    }

    editingPeak?.let { pk ->
        ScherrerPeakEditDialog(
            title = "Edit Peak",
            initialTwoTheta = String.format(Locale.US, "%.2f", pk.twoThetaDeg),
            initialFwhm = String.format(Locale.US, "%.3f", pk.fwhmObsDeg),
            onDismiss = { editingPeak = null },
            onConfirm = { tt, fwhm ->
                viewModel.updateScherrerPeak(pk.id, tt, fwhm)
                editingPeak = null
            }
        )
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    badgeBg: Color? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = accent,
                maxLines = 1
            )
            if (badgeText != null && badgeBg != null) {
                Surface(shape = RoundedCornerShape(4.dp), color = badgeBg) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        fontSize = 9.sp,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WilliamsonHallCanvas(
    points: List<ScherrerPeakResult>,
    whResult: WilliamsonHallResult,
    modifier: Modifier = Modifier
) {
    val axisColor = Color(0xFF475569)
    val gridColor = Color(0xFFCBD5E1)
    val lineColor = Color(0xFF7C3AED)
    val pointColor = Color(0xFF0284C7)

    Canvas(
        modifier = modifier
            .background(Color(0xFFF8FAFC), RoundedCornerShape(12.dp))
    ) {
        val padLeft = 66.dp.toPx()
        val padRight = 18.dp.toPx()
        val padTop = 18.dp.toPx()
        val padBottom = 42.dp.toPx()
        val plotW = (size.width - padLeft - padRight).coerceAtLeast(10f)
        val plotH = (size.height - padTop - padBottom).coerceAtLeast(10f)

        val rawMinX = points.minOf { it.whX }
        val rawMaxX = points.maxOf { it.whX }
        val xSpan = (rawMaxX - rawMinX).coerceAtLeast(0.1)
        val minX = max(0.0, rawMinX - xSpan * 0.15)
        val maxX = rawMaxX + xSpan * 0.12

        val regY0 = whResult.slope * minX + whResult.intercept
        val regY1 = whResult.slope * maxX + whResult.intercept
        val rawMinY = min(points.minOf { it.whY }, min(regY0, regY1))
        val rawMaxY = max(points.maxOf { it.whY }, max(regY0, regY1))
        val ySpan = (rawMaxY - rawMinY).coerceAtLeast(1e-4)
        val minY = rawMinY - ySpan * 0.15
        val maxY = rawMaxY + ySpan * 0.15

        fun mapX(x: Double): Float = padLeft + ((x - minX) / (maxX - minX)).toFloat() * plotW
        fun mapY(y: Double): Float = padTop + plotH - ((y - minY) / (maxY - minY)).toFloat() * plotH

        val labelPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.rgb(71, 85, 105)
            textSize = 10.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
        }
        val yLabelPaint = android.graphics.Paint(labelPaint).apply {
            textAlign = android.graphics.Paint.Align.RIGHT
        }

        // Grid & ticks
        for (i in 0..4) {
            val f = i / 4.0
            val xv = minX + f * (maxX - minX)
            val xp = mapX(xv)
            drawLine(gridColor.copy(alpha = 0.6f), Offset(xp, padTop), Offset(xp, padTop + plotH), strokeWidth = 1.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.2f", xv),
                xp,
                padTop + plotH + 16.dp.toPx(),
                labelPaint
            )

            val yv = minY + f * (maxY - minY)
            val yp = mapY(yv)
            drawLine(gridColor.copy(alpha = 0.6f), Offset(padLeft, yp), Offset(padLeft + plotW, yp), strokeWidth = 1.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText(
                String.format(Locale.US, "%.4f", yv),
                padLeft - 6.dp.toPx(),
                yp + 3.5.dp.toPx(),
                yLabelPaint
            )
        }

        // Axes border
        drawRect(
            color = axisColor,
            topLeft = Offset(padLeft, padTop),
            size = androidx.compose.ui.geometry.Size(plotW, plotH),
            style = Stroke(width = 1.4.dp.toPx())
        )

        // Axis titles
        val titlePaint = android.graphics.Paint(labelPaint).apply {
            isFakeBoldText = true
            textSize = 11.sp.toPx()
        }
        drawContext.canvas.nativeCanvas.drawText(
            "4 sin θ",
            padLeft + plotW / 2f,
            size.height - 8.dp.toPx(),
            titlePaint
        )
        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(-90f, 14.dp.toPx(), padTop + plotH / 2f)
        drawContext.canvas.nativeCanvas.drawText(
            "β cos θ (rad)",
            14.dp.toPx(),
            padTop + plotH / 2f + 4.dp.toPx(),
            titlePaint
        )
        drawContext.canvas.nativeCanvas.restore()

        // Regression line
        drawLine(
            color = lineColor,
            start = Offset(mapX(minX), mapY(regY0)),
            end = Offset(mapX(maxX), mapY(regY1)),
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f))
        )

        // Data points
        points.forEach { pt ->
            val cx = mapX(pt.whX)
            val cy = mapY(pt.whY)
            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = pointColor, radius = 4.6.dp.toPx(), center = Offset(cx, cy))
        }
    }
}

@Composable
private fun ScherrerPeakEditDialog(
    title: String,
    initialTwoTheta: String,
    initialFwhm: String,
    onDismiss: () -> Unit,
    onConfirm: (Double, Double) -> Unit
) {
    var tt by remember { mutableStateOf(initialTwoTheta) }
    var fwhm by remember { mutableStateOf(initialFwhm) }
    val ttVal = XrdMathEngine.parseDouble(tt)
    val fwhmVal = XrdMathEngine.parseDouble(fwhm)
    val valid = ttVal != null && ttVal in 0.5..179.5 && fwhmVal != null && fwhmVal > 0.01

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = tt,
                    onValueChange = { tt = it },
                    label = { Text("Peak Angle 2θ (°)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fwhm,
                    onValueChange = { fwhm = it },
                    label = { Text("Observed FWHM β_obs (°)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (ttVal != null && fwhmVal != null) onConfirm(ttVal, fwhmVal) },
                enabled = valid
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
