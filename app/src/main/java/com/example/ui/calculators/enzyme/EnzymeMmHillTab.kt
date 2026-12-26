package com.example.ui.calculators.enzyme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

fun EnzymeModelType.curveColor(): Color = when (this) {
    EnzymeModelType.MICHAELIS_MENTEN -> Color(0xFF6750A4)
    EnzymeModelType.HILL -> Color(0xFF0284C7)
    EnzymeModelType.SUBSTRATE_INHIBITION -> Color(0xFF0D9488)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnzymeMmHillTab(
    assay: EnzymeAssay,
    fitSuite: EnzymeFitSuite?,
    isFitting: Boolean,
    chartView: EnzymeChartView,
    plottedModels: Set<EnzymeModelType>,
    selectedModelType: EnzymeModelType?,
    onSetSubstrateUnit: (SubstrateUnit) -> Unit,
    onSetVelocityUnit: (VelocityUnit) -> Unit,
    onUpdateEnzymeConc: (String) -> Unit,
    onSetEnzymeConcUnit: (EnzymeConcUnit) -> Unit,
    onLoadSample: (EnzymeSampleKind) -> Unit,
    onImportCsv: (String) -> Boolean,
    onClearRows: () -> Unit,
    onSortByS: () -> Unit,
    onAddRow: () -> Unit,
    onUpdateRow: (id: String, sText: String?, vText: String?) -> Unit,
    onDeleteRow: (String) -> Unit,
    onReFitAll: () -> Unit,
    onSelectChartView: (EnzymeChartView) -> Unit,
    onTogglePlottedModel: (EnzymeModelType) -> Unit,
    onSelectModel: (EnzymeModelType) -> Unit,
    onUseKmInIc50Tab: () -> Unit
) {
    var showSampleMenu by remember { mutableStateOf(false) }
    var showCsvDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val obsPoints = remember(assay) { EnzymeMath.computeValidPoints(assay) }
    val plottedResults = remember(fitSuite, plottedModels) {
        fitSuite?.results?.filter { it.succeeded && it.model in plottedModels }.orEmpty()
    }
    val selectedResult = remember(fitSuite, selectedModelType) {
        fitSuite?.results?.firstOrNull { it.model == selectedModelType && it.succeeded }
            ?: fitSuite?.bestModel
    }
    val subUnit = assay.substrateUnitEnum()
    val velUnit = assay.velocityUnitEnum()
    val enzUnit = assay.enzymeConcUnitEnum()
    val enzConc = remember(assay.enzymeConcText) { EnzymeMath.parseDouble(assay.enzymeConcText) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight)
    ) {
        if (isFitting) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = PrimaryPurple,
                trackColor = PrimaryPurple.copy(alpha = 0.14f)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Units & Optional Enzyme Concentration [E]t Card
            item(key = "units_card") {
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
                        Text(
                            text = "Units & Enzyme Concentration",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )

                        Text("Substrate [S] unit", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(SubstrateUnit.entries) { u ->
                                FilterChip(
                                    selected = subUnit == u,
                                    onClick = { onSetSubstrateUnit(u) },
                                    label = { Text(u.label, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                        selectedLabelColor = PrimaryPurple
                                    )
                                )
                            }
                        }

                        Text("Initial velocity v₀ unit", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(VelocityUnit.entries) { u ->
                                FilterChip(
                                    selected = velUnit == u,
                                    onClick = { onSetVelocityUnit(u) },
                                    label = { Text(u.label, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                        selectedLabelColor = PrimaryPurple
                                    )
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = assay.enzymeConcText,
                                onValueChange = onUpdateEnzymeConc,
                                label = { Text("Optional [E]t (${enzUnit.label})", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("enzyme_et_input")
                            )
                            EnzymeConcUnit.entries.forEach { u ->
                                FilterChip(
                                    selected = enzUnit == u,
                                    onClick = { onSetEnzymeConcUnit(u) },
                                    label = { Text(u.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        if (!velUnit.isMolar) {
                            Text(
                                text = "AU/min is optical density rate; select a molar v₀ unit (nM/s, µM/s, µM/min, mM/min) to compute kcat and kcat/Km.",
                                fontSize = 11.sp,
                                color = Color(0xFFB45309)
                            )
                        }
                    }
                }
            }

            // 2. Interactive 3-View Chart Card
            if (fitSuite != null && fitSuite.errorMessage == null && obsPoints.size >= 4) {
                item(key = "chart_card") {
                    EnzymeThreeViewChartCard(
                        obsPoints = obsPoints,
                        fitSuite = fitSuite,
                        plottedResults = plottedResults,
                        chartView = chartView,
                        onSelectChartView = onSelectChartView,
                        onReFitAll = onReFitAll
                    )
                }

                // 3. Hero Results Card for Selected Model
                if (selectedResult != null) {
                    item(key = "hero_card") {
                        EnzymeHeroResultsCard(
                            result = selectedResult,
                            isBest = selectedResult.model == fitSuite.bestModel?.model,
                            subUnit = subUnit,
                            velUnit = velUnit,
                            enzymeConc = enzConc,
                            enzymeConcUnit = enzUnit,
                            onUseKmInIc50Tab = onUseKmInIc50Tab
                        )
                    }
                }

                // 4. Ranked 3-Model AICc Comparison Cards
                item(key = "comparison_header") {
                    Text(
                        text = "3-Model AICc Comparison (tap card to inspect)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                }
                itemsIndexed(fitSuite.results, key = { _, res -> res.model.name }) { idx, res ->
                    EnzymeModelComparisonCard(
                        rank = idx + 1,
                        result = res,
                        isPlotted = res.model in plottedModels,
                        isSelected = res.model == selectedResult?.model,
                        onTogglePlot = { onTogglePlottedModel(res.model) },
                        onClick = { if (res.succeeded) onSelectModel(res.model) }
                    )
                }
            } else if (fitSuite?.errorMessage != null) {
                item(key = "fit_error_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = fitSuite.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // 5. Quick Data Actions Row
            item(key = "data_actions") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Velocity Data Table (${obsPoints.size} valid pts)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box {
                            OutlinedButton(
                                onClick = { showSampleMenu = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("enzyme_load_sample_btn")
                            ) {
                                Text("Load Sample", fontSize = 12.sp)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(expanded = showSampleMenu, onDismissRequest = { showSampleMenu = false }) {
                                EnzymeSampleKind.entries.forEach { kind ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(kind.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                                Text(kind.subtitle, fontSize = 11.sp, color = Color(0xFF6B7280))
                                            }
                                        },
                                        onClick = {
                                            showSampleMenu = false
                                            onLoadSample(kind)
                                        }
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { showCsvDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("enzyme_paste_csv_btn")
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste CSV", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onSortByS,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sort [S]", fontSize = 12.sp)
                        }
                        TextButton(
                            onClick = { showClearConfirm = true },
                            modifier = Modifier.testTag("enzyme_clear_rows_btn")
                        ) {
                            Text("Clear", color = Color(0xFFDC2626), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // 6. Editable ([S], v0) Data Rows
            itemsIndexed(assay.rows, key = { _, r -> r.id }) { idx, row ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "#${idx + 1}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF6B7280),
                            modifier = Modifier.width(24.dp)
                        )
                        OutlinedTextField(
                            value = row.sText,
                            onValueChange = { onUpdateRow(row.id, it, null) },
                            label = { Text("[S] (${subUnit.label})", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = row.vText,
                            onValueChange = { onUpdateRow(row.id, null, it) },
                            label = { Text("v₀ (${velUnit.label})", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onDeleteRow(row.id) }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete row",
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            item(key = "add_row_btn") {
                OutlinedButton(
                    onClick = onAddRow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("enzyme_add_row_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Data Row", fontWeight = FontWeight.SemiBold)
                }
            }

            item(key = "bottom_pad") { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showCsvDialog) {
        var csvInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCsvDialog = false },
            title = { Text("Paste CSV Data", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste 2 columns: [S] (${subUnit.label}), v₀ (${velUnit.label}). Comma, tab, or space separated; headers skipped.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = csvInput,
                        onValueChange = { csvInput = it },
                        placeholder = { Text("10, 0.35\n20, 0.59\n40, 0.90") },
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onImportCsv(csvInput)) showCsvDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showCsvDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Data Table?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove all ([S], v₀) rows from this assay?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearRows()
                    }
                ) { Text("Clear", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnzymeThreeViewChartCard(
    obsPoints: List<ValidEnzymePoint>,
    fitSuite: EnzymeFitSuite,
    plottedResults: List<EnzymeFitResult>,
    chartView: EnzymeChartView,
    onSelectChartView: (EnzymeChartView) -> Unit,
    onReFitAll: () -> Unit
) {
    val mmFit = remember(fitSuite) {
        fitSuite.results.firstOrNull { it.model == EnzymeModelType.MICHAELIS_MENTEN && it.succeeded }
    }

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
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(EnzymeChartView.entries) { view ->
                        val selected = chartView == view
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectChartView(view) },
                            label = {
                                Text(
                                    text = view.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            ),
                            modifier = Modifier.testTag("enzyme_chart_${view.name.lowercase()}")
                        )
                    }
                }
                IconButton(onClick = onReFitAll) {
                    Icon(Icons.Default.Refresh, contentDescription = "Re-fit all 3 models", tint = PrimaryPurple)
                }
            }

            when (chartView) {
                EnzymeChartView.V_VS_S -> VelocityCurveCanvas(
                    obsPoints = obsPoints,
                    plottedResults = plottedResults,
                    mmFit = mmFit,
                    subUnitLabel = fitSuite.substrateUnit.label,
                    velUnitLabel = fitSuite.velocityUnit.label,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(242.dp)
                )
                EnzymeChartView.LINEWEAVER_BURK -> LineweaverBurkCanvas(
                    obsPoints = obsPoints,
                    mmFit = mmFit,
                    subUnitLabel = fitSuite.substrateUnit.label,
                    velUnitLabel = fitSuite.velocityUnit.label,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(242.dp)
                )
                EnzymeChartView.RESIDUALS -> EnzymeResidualsCanvas(
                    plottedResults = plottedResults,
                    subUnitLabel = fitSuite.substrateUnit.label,
                    velUnitLabel = fitSuite.velocityUnit.label,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(242.dp)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (chartView != EnzymeChartView.RESIDUALS) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF111827)))
                        Text("Observed", fontSize = 11.sp, color = TextDark)
                    }
                }
                val legendList = if (chartView == EnzymeChartView.LINEWEAVER_BURK) listOfNotNull(mmFit) else plottedResults
                legendList.forEach { res ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(res.model.curveColor())
                        )
                        Text(
                            text = "${res.model.shortName} (${fmtFixed(res.r2, 4)})",
                            fontSize = 11.sp,
                            color = TextDark
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VelocityCurveCanvas(
    obsPoints: List<ValidEnzymePoint>,
    plottedResults: List<EnzymeFitResult>,
    mmFit: EnzymeFitResult?,
    subUnitLabel: String,
    velUnitLabel: String,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tickPx = with(density) { 10.sp.toPx() }
    val titlePx = with(density) { 11.sp.toPx() }

    val xMax = niceUpper(max(obsPoints.maxOfOrNull { it.s } ?: 1.0, plottedResults.flatMap { it.curvePoints }.maxOfOrNull { it.s } ?: 1.0))
    val yMaxRaw = max(
        obsPoints.maxOfOrNull { it.v } ?: 1.0,
        max(
            plottedResults.flatMap { it.curvePoints }.maxOfOrNull { it.v } ?: 1.0,
            mmFit?.rawParams?.get("Vmax") ?: 0.0
        )
    )
    val yMax = niceUpper(yMaxRaw * 1.08)

    Canvas(modifier = modifier) {
        val leftPad = 120f
        val rightPad = 24f
        val topPad = 20f
        val bottomPad = 72f
        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(20f)
        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(20f)
        fun mapX(x: Double): Float = leftPad + (x / xMax).toFloat().coerceIn(0f, 1.04f) * plotW
        fun mapY(y: Double): Float = topPad + plotH - (y / yMax).toFloat().coerceIn(0f, 1.04f) * plotH

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
        val tickPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#6B7280")
            textSize = tickPx
            isAntiAlias = true
        }
        val titlePaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#374151")
            textSize = titlePx
            isAntiAlias = true
            isFakeBoldText = true
        }

        for (i in 0..4) {
            val vy = yMax * (i / 4.0)
            val py = mapY(vy)
            drawLine(Color(0xFFE5E7EB), Offset(leftPad, py), Offset(leftPad + plotW, py), strokeWidth = 1.4f, pathEffect = if (i == 0) null else dash)
            tickPaint.textAlign = android.graphics.Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(formatAxisTick(vy), leftPad - 10f, py + tickPx * 0.35f, tickPaint)

            val vx = xMax * (i / 4.0)
            val px = mapX(vx)
            drawLine(Color(0xFFE5E7EB), Offset(px, topPad), Offset(px, topPad + plotH), strokeWidth = 1.4f, pathEffect = if (i == 0) null else dash)
            tickPaint.textAlign = android.graphics.Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText(formatAxisTick(vx), px, topPad + plotH + tickPx + 10f, tickPaint)
        }

        drawLine(Color(0xFF9CA3AF), Offset(leftPad, topPad), Offset(leftPad, topPad + plotH), strokeWidth = 2.2f)
        drawLine(Color(0xFF9CA3AF), Offset(leftPad, topPad + plotH), Offset(leftPad + plotW, topPad + plotH), strokeWidth = 2.2f)

        // Dashed Vmax/2 and Km guides when Michaelis-Menten is plotted
        if (mmFit != null && plottedResults.any { it.model == EnzymeModelType.MICHAELIS_MENTEN }) {
            val vMax = mmFit.rawParams["Vmax"]
            val km = mmFit.rawParams["Km"]
            if (vMax != null && km != null && km > 0 && km <= xMax && vMax * 0.5 <= yMax) {
                val guideDash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                val gx = mapX(km)
                val gy = mapY(vMax * 0.5)
                val guideColor = EnzymeModelType.MICHAELIS_MENTEN.curveColor().copy(alpha = 0.5f)
                drawLine(guideColor, Offset(leftPad, gy), Offset(gx, gy), strokeWidth = 2f, pathEffect = guideDash)
                drawLine(guideColor, Offset(gx, gy), Offset(gx, topPad + plotH), strokeWidth = 2f, pathEffect = guideDash)
                val gp = android.graphics.Paint().apply {
                    color = android.graphics.Color.parseColor("#6750A4")
                    textSize = tickPx * 0.92f
                    isAntiAlias = true
                    isFakeBoldText = true
                }
                drawContext.canvas.nativeCanvas.drawText("Vmax/2", leftPad + 8f, gy - 6f, gp)
                drawContext.canvas.nativeCanvas.drawText("Km", gx + 6f, topPad + plotH - 8f, gp)
            }
        }

        // Smooth model curves
        plottedResults.forEach { res ->
            val pts = res.curvePoints
            if (pts.size >= 2) {
                val path = Path()
                pts.forEachIndexed { idx, pt ->
                    val px = mapX(pt.s)
                    val py = mapY(pt.v)
                    if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(path, res.model.curveColor(), style = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }

        // Observed circles
        obsPoints.forEach { pt ->
            val px = mapX(pt.s)
            val py = mapY(pt.v)
            drawCircle(Color.White, radius = 9.5f, center = Offset(px, py))
            drawCircle(Color(0xFF111827), radius = 6.8f, center = Offset(px, py))
        }

        titlePaint.textAlign = android.graphics.Paint.Align.CENTER
        drawContext.canvas.nativeCanvas.drawText("[S] ($subUnitLabel)", leftPad + plotW / 2f, size.height - 8f, titlePaint)
        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(-90f, 24f, topPad + plotH / 2f)
        drawContext.canvas.nativeCanvas.drawText("v₀ ($velUnitLabel)", 24f, topPad + plotH / 2f + titlePx * 0.35f, titlePaint)
        drawContext.canvas.nativeCanvas.restore()
    }
}

@Composable
private fun LineweaverBurkCanvas(
    obsPoints: List<ValidEnzymePoint>,
    mmFit: EnzymeFitResult?,
    subUnitLabel: String,
    velUnitLabel: String,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tickPx = with(density) { 10.sp.toPx() }
    val titlePx = with(density) { 11.sp.toPx() }

    val invPts = remember(obsPoints) {
        obsPoints.filter { it.s > 0.0 && it.v > 0.0 }.map { (1.0 / it.s) to (1.0 / it.v) }
    }
    val vMax = mmFit?.rawParams?.get("Vmax")?.takeIf { it > 0.0 }
    val km = mmFit?.rawParams?.get("Km")?.takeIf { it > 0.0 }
    val xMin = if (km != null) -1.0 / km else 0.0
    val xMax = niceUpper((invPts.maxOfOrNull { it.first } ?: 1.0) * 1.1)
    val yMax = niceUpper((invPts.maxOfOrNull { it.second } ?: 1.0) * 1.1)
    val xSpan = (xMax - xMin).coerceAtLeast(1e-9)

    Canvas(modifier = modifier) {
        val leftPad = 120f
        val rightPad = 24f
        val topPad = 20f
        val bottomPad = 72f
        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(20f)
        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(20f)
        fun mapX(x: Double): Float = leftPad + ((x - xMin) / xSpan).toFloat().coerceIn(-0.02f, 1.04f) * plotW
        fun mapY(y: Double): Float = topPad + plotH - (y / yMax).toFloat().coerceIn(-0.02f, 1.04f) * plotH

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
        val tickPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#6B7280")
            textSize = tickPx
            isAntiAlias = true
        }
        val titlePaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#374151")
            textSize = titlePx
            isAntiAlias = true
            isFakeBoldText = true
        }

        for (i in 0..4) {
            val vy = yMax * (i / 4.0)
            val py = mapY(vy)
            drawLine(Color(0xFFE5E7EB), Offset(leftPad, py), Offset(leftPad + plotW, py), strokeWidth = 1.4f, pathEffect = if (i == 0) null else dash)
            tickPaint.textAlign = android.graphics.Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(formatAxisTick(vy), leftPad - 10f, py + tickPx * 0.35f, tickPaint)

            val vx = xMin + xSpan * (i / 4.0)
            val px = mapX(vx)
            drawLine(Color(0xFFE5E7EB), Offset(px, topPad), Offset(px, topPad + plotH), strokeWidth = 1.4f, pathEffect = dash)
            tickPaint.textAlign = android.graphics.Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText(formatAxisTick(vx), px, topPad + plotH + tickPx + 10f, tickPaint)
        }

        // y-axis at x = 0 and x-axis at y = 0
        val xZero = mapX(0.0).coerceIn(leftPad, leftPad + plotW)
        drawLine(Color(0xFF4B5563), Offset(xZero, topPad), Offset(xZero, topPad + plotH), strokeWidth = 2.2f)
        drawLine(Color(0xFF4B5563), Offset(leftPad, topPad + plotH), Offset(leftPad + plotW, topPad + plotH), strokeWidth = 2.2f)

        // Fitted MM double-reciprocal line: 1/v = 1/Vmax + (Km/Vmax)*(1/[S])
        if (vMax != null && km != null) {
            val slope = km / vMax
            val intercept = 1.0 / vMax
            val x1 = xMin
            val y1 = intercept + slope * x1
            val x2 = xMax
            val y2 = intercept + slope * x2
            drawLine(
                color = EnzymeModelType.MICHAELIS_MENTEN.curveColor(),
                start = Offset(mapX(x1), mapY(y1.coerceAtLeast(0.0))),
                end = Offset(mapX(x2), mapY(y2.coerceAtMost(yMax * 1.05))),
                strokeWidth = 4.0f,
                cap = StrokeCap.Round
            )
        }

        invPts.forEach { (invS, invV) ->
            val px = mapX(invS)
            val py = mapY(invV)
            drawCircle(Color.White, radius = 9.5f, center = Offset(px, py))
            drawCircle(Color(0xFF111827), radius = 6.8f, center = Offset(px, py))
        }

        titlePaint.textAlign = android.graphics.Paint.Align.CENTER
        drawContext.canvas.nativeCanvas.drawText("1 / [S] (1/$subUnitLabel)", leftPad + plotW / 2f, size.height - 8f, titlePaint)
        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(-90f, 24f, topPad + plotH / 2f)
        drawContext.canvas.nativeCanvas.drawText("1 / v₀ (1/($velUnitLabel))", 24f, topPad + plotH / 2f + titlePx * 0.35f, titlePaint)
        drawContext.canvas.nativeCanvas.restore()
    }
}

@Composable
private fun EnzymeResidualsCanvas(
    plottedResults: List<EnzymeFitResult>,
    subUnitLabel: String,
    velUnitLabel: String,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val tickPx = with(density) { 10.sp.toPx() }
    val titlePx = with(density) { 11.sp.toPx() }

    val allRes = plottedResults.flatMap { it.residuals }
    val xMax = niceUpper((allRes.maxOfOrNull { it.s } ?: 1.0).coerceAtLeast(1e-6))
    val yBound = niceUpper((allRes.maxOfOrNull { abs(it.residual) } ?: 0.1).coerceAtLeast(1e-5) * 1.2)

    Canvas(modifier = modifier) {
        val leftPad = 120f
        val rightPad = 24f
        val topPad = 20f
        val bottomPad = 72f
        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(20f)
        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(20f)
        fun mapX(x: Double): Float = leftPad + (x / xMax).toFloat().coerceIn(0f, 1.04f) * plotW
        fun mapY(r: Double): Float = topPad + plotH / 2f - (r / yBound).toFloat().coerceIn(-1.04f, 1.04f) * (plotH / 2f)

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
        val tickPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#6B7280")
            textSize = tickPx
            isAntiAlias = true
        }
        val titlePaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#374151")
            textSize = titlePx
            isAntiAlias = true
            isFakeBoldText = true
        }

        listOf(-yBound, -yBound / 2.0, 0.0, yBound / 2.0, yBound).forEach { ty ->
            val py = mapY(ty)
            val isZero = abs(ty) < 1e-12
            drawLine(if (isZero) Color(0xFF374151) else Color(0xFFE5E7EB), Offset(leftPad, py), Offset(leftPad + plotW, py), strokeWidth = if (isZero) 2.4f else 1.4f, pathEffect = if (isZero) null else dash)
            tickPaint.textAlign = android.graphics.Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(formatAxisTick(ty), leftPad - 10f, py + tickPx * 0.35f, tickPaint)
        }
        for (i in 0..4) {
            val vx = xMax * (i / 4.0)
            val px = mapX(vx)
            drawLine(Color(0xFFE5E7EB), Offset(px, topPad), Offset(px, topPad + plotH), strokeWidth = 1.4f, pathEffect = if (i == 0) null else dash)
            tickPaint.textAlign = android.graphics.Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText(formatAxisTick(vx), px, topPad + plotH + tickPx + 10f, tickPaint)
        }

        val zeroY = mapY(0.0)
        val nM = plottedResults.size.coerceAtLeast(1)
        plottedResults.forEachIndexed { idx, res ->
            val color = res.model.curveColor()
            val jitter = if (nM > 1) (idx - (nM - 1) / 2f) * 6f else 0f
            res.residuals.forEach { pt ->
                val px = (mapX(pt.s) + jitter).coerceIn(leftPad, leftPad + plotW)
                val py = mapY(pt.residual)
                drawLine(color.copy(alpha = 0.55f), Offset(px, zeroY), Offset(px, py), strokeWidth = 2.4f)
                drawCircle(Color.White, radius = 8f, center = Offset(px, py))
                drawCircle(color, radius = 5.6f, center = Offset(px, py))
            }
        }

        titlePaint.textAlign = android.graphics.Paint.Align.CENTER
        drawContext.canvas.nativeCanvas.drawText("[S] ($subUnitLabel)", leftPad + plotW / 2f, size.height - 8f, titlePaint)
        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(-90f, 24f, topPad + plotH / 2f)
        drawContext.canvas.nativeCanvas.drawText("Residual ($velUnitLabel)", 24f, topPad + plotH / 2f + titlePx * 0.35f, titlePaint)
        drawContext.canvas.nativeCanvas.restore()
    }
}

@Composable
private fun EnzymeHeroResultsCard(
    result: EnzymeFitResult,
    isBest: Boolean,
    subUnit: SubstrateUnit,
    velUnit: VelocityUnit,
    enzymeConc: Double?,
    enzymeConcUnit: EnzymeConcUnit,
    onUseKmInIc50Tab: () -> Unit
) {
    val vMax = result.rawParams["Vmax"] ?: Double.NaN
    val kVal = result.rawParams["Km"] ?: result.rawParams["K05"] ?: Double.NaN
    val kLabel = if (result.model == EnzymeModelType.HILL) "K0.5" else "Km"
    val turnover = remember(vMax, kVal, subUnit, velUnit, enzymeConc, enzymeConcUnit) {
        EnzymeMath.computeTurnover(vMax, kVal, subUnit, velUnit, enzymeConc, enzymeConcUnit)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("enzyme_hero_results_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(colors = listOf(Color(0xFF4F378B), ScienceTeal)))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isBest) {
                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Color(0xFFFDE68A), modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = (if (isBest) "#1 Best: " else "Selected: ") + result.model.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    HeroStat("Vmax", "${EnzymeKineticsEngine.formatParam(vMax)} ${velUnit.label}", Modifier.weight(1f))
                    HeroStat(kLabel, "${EnzymeKineticsEngine.formatParam(kVal)} ${subUnit.label}", Modifier.weight(1f))
                }

                if (result.model == EnzymeModelType.HILL) {
                    val nh = result.rawParams["nH"] ?: 1.0
                    val (badge, bg) = when {
                        nh > 1.05 -> "Positive Cooperativity" to Color(0xFFA7F3D0)
                        nh < 0.95 -> "Negative Cooperativity" to Color(0xFFFDE68A)
                        else -> "Non-Cooperative" to Color.White.copy(alpha = 0.85f)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Hill nH = ${EnzymeKineticsEngine.formatParam(nh)}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Surface(shape = RoundedCornerShape(6.dp), color = bg) {
                            Text(badge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F2937), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                }

                if (result.model == EnzymeModelType.SUBSTRATE_INHIBITION) {
                    val ksi = result.rawParams["Ksi"] ?: Double.NaN
                    val sOpt = result.sOpt ?: Double.NaN
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        HeroStat("Ksi (Inhib.)", "${EnzymeKineticsEngine.formatParam(ksi)} ${subUnit.label}", Modifier.weight(1f))
                        HeroStat("[S]opt = √(Km·Ksi)", "${EnzymeKineticsEngine.formatParam(sOpt)} ${subUnit.label}", Modifier.weight(1f))
                    }
                }

                if (turnover != null) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.22f))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        HeroStat("kcat", "${EnzymeKineticsEngine.formatParam(turnover.kCatPerSec)} s⁻¹", Modifier.weight(1f))
                        HeroStat("kcat / Km", "${EnzymeKineticsEngine.formatScientific(turnover.kCatOverKmPerMs)} M⁻¹·s⁻¹", Modifier.weight(1.2f))
                    }
                    if (turnover.isDiffusionLimited) {
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFDE68A)) {
                            Text(
                                text = "Catalytically Perfect (Near Diffusion Limit ≥ 10⁸ M⁻¹·s⁻¹)",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF78350F),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Button(
                    onClick = onUseKmInIc50Tab,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF4F378B)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("enzyme_use_km_ic50_btn")
                ) {
                    Text("Use $kLabel in IC50 ⇌ Ki Tab", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.78f))
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EnzymeModelComparisonCard(
    rank: Int,
    result: EnzymeFitResult,
    isPlotted: Boolean,
    isSelected: Boolean,
    onTogglePlot: () -> Unit,
    onClick: () -> Unit
) {
    val color = result.model.curveColor()
    val isWinner = rank == 1 && result.succeeded
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = when {
            isSelected -> BorderStroke(1.8.dp, PrimaryPurple)
            isWinner -> BorderStroke(1.4.dp, ScienceEmerald.copy(alpha = 0.6f))
            else -> BorderStroke(1.dp, Color(0xFFE5E7EB))
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = result.succeeded, onClick = onClick)
            .testTag("enzyme_model_card_${result.model.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isWinner) ScienceEmerald.copy(alpha = 0.16f) else Color(0xFFF3F4F6)
                ) {
                    Text(
                        text = "#$rank",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isWinner) Color(0xFF047857) else TextDark,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(result.model.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(result.model.equationLabel, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (result.succeeded) {
                    IconButton(onClick = onTogglePlot) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (isPlotted) color.copy(alpha = 0.14f) else Color(0xFFF3F4F6))
                                .border(1.dp, if (isPlotted) color else Color(0xFFD1D5DB), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlotted) Icons.Default.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = if (isPlotted) "Hide curve" else "Plot curve",
                                tint = if (isPlotted) color else Color(0xFF9CA3AF),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
            if (result.succeeded) {
                Row(modifier = Modifier.fillMaxWidth().padding(end = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniStat("R²", fmtFixed(result.r2, 4), Modifier.weight(1f))
                    MiniStat("AICc", fmtFixed(result.aicc, 1), Modifier.weight(1f))
                    MiniStat("ΔAICc", "+${fmtFixed(result.deltaAicc, 1)}", Modifier.weight(1f))
                    MiniStat("Weight", "${fmtFixed(result.akaikeWeightPct, 1)}%", Modifier.weight(1f))
                }
                Text(
                    text = result.primaryPreview,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = TextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextDark)
    }
}

private fun fmtFixed(v: Double, decimals: Int): String =
    if (!v.isFinite()) "—" else String.format(Locale.US, "%.${decimals}f", v)

private fun niceUpper(value: Double): Double {
    val v = value.coerceAtLeast(1e-9)
    val base = 10.0.pow(floor(log10(v)))
    val frac = v / base
    val nice = when {
        frac <= 1.0 -> 1.0
        frac <= 1.2 -> 1.2
        frac <= 1.5 -> 1.5
        frac <= 2.0 -> 2.0
        frac <= 2.5 -> 2.5
        frac <= 3.0 -> 3.0
        frac <= 4.0 -> 4.0
        frac <= 5.0 -> 5.0
        frac <= 6.0 -> 6.0
        frac <= 8.0 -> 8.0
        else -> 10.0
    }
    return ceil(v / (nice * base) - 1e-9) * nice * base
}

private fun formatAxisTick(v: Double): String {
    if (!v.isFinite()) return ""
    val a = abs(v)
    return when {
        a == 0.0 -> "0"
        a >= 1000.0 || a < 0.01 -> String.format(Locale.US, "%.1e", v)
        a >= 10.0 -> String.format(Locale.US, "%.0f", v)
        a >= 1.0 -> String.format(Locale.US, "%.1f", v)
        else -> String.format(Locale.US, "%.2f", v)
    }
}
