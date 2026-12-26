package com.example.ui.calculators.enzyme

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val InhibitorOrange = Color(0xFFEA580C)
private val AmberWarnBg = Color(0xFFFEF3C7)
private val AmberWarnText = Color(0xFF92400E)

fun InhibitionMechanism.badgeColor(): Color = when (this) {
    InhibitionMechanism.COMPETITIVE -> Color(0xFF6750A4)
    InhibitionMechanism.NON_COMPETITIVE -> Color(0xFF0D9488)
    InhibitionMechanism.UNCOMPETITIVE -> Color(0xFF0284C7)
    InhibitionMechanism.MIXED -> Color(0xFFD97706)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnzymeInhibitionTab(
    assay: EnzymeAssay,
    fitSuite: EnzymeFitSuite?,
    chartMode: InhibitionChartMode,
    inhibitionResult: InhibitionAnalysisResult?,
    inhibitionError: String?,
    isFitting: Boolean,
    onSelectChartMode: (InhibitionChartMode) -> Unit,
    onUpdateInhibitorConc: (String) -> Unit,
    onSetInhibitorConcUnit: (SubstrateUnit) -> Unit,
    onLoadSample: (InhibitionSampleKind) -> Unit,
    onImportCsv: (String) -> Boolean,
    onClearRows: () -> Unit,
    onSortByS: () -> Unit,
    onAddRow: () -> Unit,
    onUpdateRow: (id: String, sText: String?, vText: String?) -> Unit,
    onDeleteRow: (String) -> Unit,
    onReFit: () -> Unit,
    onSendKiAndKmToIc50: () -> Unit
) {
    var showSampleMenu by remember { mutableStateOf(false) }
    var showCsvDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val subUnit = assay.substrateUnitEnum()
    val velUnit = assay.velocityUnitEnum()
    val inhUnit = assay.inhibitorConcUnitEnum()
    val inhRows = assay.safeInhibitedRows()
    val ctrlPts = remember(assay.rows) { EnzymeMath.computeValidPoints(assay) }
    val inhPts = remember(inhRows) { EnzymeInhibitionEngine.computeValidPointsFromRows(inhRows) }

    val ctrlMmSummary = remember(fitSuite, ctrlPts.size) {
        val mm = fitSuite?.results?.firstOrNull { it.model == EnzymeModelType.MICHAELIS_MENTEN && it.succeeded }
        if (mm != null) {
            val vm = mm.rawParams["Vmax"]?.let { EnzymeKineticsEngine.formatParam(it) } ?: "—"
            val km = mm.rawParams["Km"]?.let { EnzymeKineticsEngine.formatParam(it) } ?: "—"
            "Control from Tab 1: ${ctrlPts.size} pts · Vmax $vm · Km $km"
        } else {
            "Control from Tab 1: ${ctrlPts.size} valid pts (need ≥ 4)"
        }
    }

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
            // 1. Control vs Inhibitor Setup Card
            item(key = "inhibition_setup") {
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
                        Text(
                            text = "Control vs. Inhibitor Setup",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )

                        // Synced Control Summary Pill
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PrimaryPurple.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(PrimaryPurple)
                                )
                                Text(
                                    text = ctrlMmSummary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = PrimaryPurple,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Inhibitor Concentration [I] + unit chips
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = assay.inhibitorConcText.orEmpty(),
                                onValueChange = onUpdateInhibitorConc,
                                label = { Text("Inhibitor [I] (${inhUnit.label})", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("inhibitor_conc_input")
                            )
                            SubstrateUnit.entries.forEach { u ->
                                FilterChip(
                                    selected = inhUnit == u,
                                    onClick = { onSetInhibitorConcUnit(u) },
                                    label = { Text(u.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = InhibitorOrange.copy(alpha = 0.14f),
                                        selectedLabelColor = InhibitorOrange
                                    )
                                )
                            }
                        }

                        // Load Sample Dropdown + Re-fit
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box {
                                OutlinedButton(
                                    onClick = { showSampleMenu = true },
                                    modifier = Modifier.testTag("load_inhibition_sample_button")
                                ) {
                                    Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Load Inhibition Sample", fontSize = 12.sp)
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                DropdownMenu(
                                    expanded = showSampleMenu,
                                    onDismissRequest = { showSampleMenu = false }
                                ) {
                                    InhibitionSampleKind.entries.forEach { kind ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(kind.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                                    Text(kind.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                onClick = onReFit,
                                modifier = Modifier.testTag("inhibition_refit_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Analyze", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // 2. Dual-Curve Canvas Visualization Card
            item(key = "inhibition_chart") {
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
                                text = "Dual-Curve Overlay",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                            // Legend
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                LegendDot(color = PrimaryPurple, label = "Control")
                                LegendDot(color = InhibitorOrange, label = "+[I]")
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InhibitionChartMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = chartMode == mode,
                                    onClick = { onSelectChartMode(mode) },
                                    label = { Text(mode.label, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                        selectedLabelColor = PrimaryPurple
                                    ),
                                    modifier = Modifier.testTag("inhibition_chart_${mode.name.lowercase()}")
                                )
                            }
                        }

                        if (inhibitionResult != null) {
                            InhibitionOverlayChart(
                                result = inhibitionResult,
                                controlPoints = ctrlPts,
                                inhibitedPoints = inhPts,
                                mode = chartMode,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(250.dp)
                            )
                            if (chartMode == InhibitionChartMode.LINEWEAVER_BURK) {
                                Text(
                                    text = "Curves fitted via raw-scale NLLS; plotted as 1/v₀ vs 1/[S] with x = 0 & y = 0 axes so −1/Km and 1/Vmax intercepts are clearly visible.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .background(BackgroundLight, RoundedCornerShape(12.dp))
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = inhibitionError ?: "Load a paired inhibition sample or enter ≥ 4 inhibited points below.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 3. Automatic Mechanism Diagnosis & Ki Card
            if (inhibitionResult != null) {
                item(key = "inhibition_diagnosis") {
                    InhibitionDiagnosisCard(
                        result = inhibitionResult,
                        onSendKiAndKmToIc50 = onSendKiAndKmToIc50
                    )
                }
            }

            // 4. Inhibited Data Table Header
            item(key = "inhibited_table_header") {
                Card(
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Inhibited Data (+[I] · ${inhPts.size} valid)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                            Text(
                                text = "${subUnit.label} / ${velUnit.label}",
                                fontSize = 11.sp,
                                color = InhibitorOrange,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showCsvDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("inhibited_paste_csv_button")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Paste CSV", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onSortByS,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sort", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { showClearConfirm = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626))
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear", fontSize = 12.sp)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("#", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(22.dp))
                            Text("[S] (${subUnit.label})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text("v₀ (${velUnit.label})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(48.dp))
                        }
                    }
                }
            }

            itemsIndexed(inhRows, key = { _, row -> row.id }) { index, row ->
                Surface(
                    color = Color.White,
                    shadowElevation = 0.5.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${index + 1}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(22.dp)
                        )
                        OutlinedTextField(
                            value = row.sText,
                            onValueChange = { onUpdateRow(row.id, it, null) },
                            singleLine = true,
                            placeholder = { Text("[S]", fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = row.vText,
                            onValueChange = { onUpdateRow(row.id, null, it) },
                            singleLine = true,
                            placeholder = { Text("v₀", fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onDeleteRow(row.id) }) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Delete inhibited row",
                                tint = Color(0xFFDC2626)
                            )
                        }
                    }
                }
            }

            item(key = "inhibited_add_row") {
                OutlinedButton(
                    onClick = onAddRow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inhibited_add_row_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Inhibited Row")
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showCsvDialog) {
        var csvText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCsvDialog = false },
            title = { Text("Paste Inhibited CSV ([S], v₀)") },
            text = {
                OutlinedTextField(
                    value = csvText,
                    onValueChange = { csvText = it },
                    placeholder = { Text("10, 0.222\n20, 0.400\n40, 0.667") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onImportCsv(csvText)) showCsvDialog = false
                    }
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
            title = { Text("Clear inhibited rows?") },
            text = { Text("This removes the +[I] data table. Your Control curve from Tab 1 remains intact.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearRows()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = TextDark)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InhibitionDiagnosisCard(
    result: InhibitionAnalysisResult,
    onSendKiAndKmToIc50: () -> Unit
) {
    val badgeColor = result.mechanism.badgeColor()
    val su = result.substrateUnit.label
    val vu = result.velocityUnit.label

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.28f)),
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
                    text = "Mechanism Diagnosis & Ki",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = result.mechanism.displayName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (result.isWeakInhibition) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AmberWarnBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = AmberWarnText, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Borderline shift (α or α′ ≤ 1.15). Confirm with higher [I].",
                            fontSize = 11.sp,
                            color = AmberWarnText,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Hero Ki / Ki' tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (result.kiInSubstrateUnit != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = badgeColor.copy(alpha = 0.08f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Inhibition Constant Ki", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${EnzymeKineticsEngine.formatParam(result.kiInSubstrateUnit)} $su",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
                    }
                }
                if (result.kiPrimeInSubstrateUnit != null && result.mechanism != InhibitionMechanism.NON_COMPETITIVE) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = InhibitorOrange.copy(alpha = 0.08f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("ES Constant Ki′", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${EnzymeKineticsEngine.formatParam(result.kiPrimeInSubstrateUnit)} $su",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = InhibitorOrange
                            )
                        }
                    }
                }
            }

            // Alpha pills
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricPill(label = "α (slope)", value = String.format(Locale.US, "%.2f", result.alpha), color = PrimaryPurple)
                MetricPill(label = "α′ (intercept)", value = String.format(Locale.US, "%.2f", result.alphaPrime), color = InhibitorOrange)
                MetricPill(label = "[I]", value = "${EnzymeKineticsEngine.formatParam(result.inhibitorConcRaw)} ${result.inhibitorUnit.label}", color = ScienceEmerald)
            }

            Text(
                text = result.explanation,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 17.sp
            )

            HorizontalDivider(color = Color(0xFFE5E7EB))

            // Compact side-by-side comparison table
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CompareHeaderRow()
                CompareDataRow(
                    metric = "Vmax ($vu)",
                    ctrl = EnzymeKineticsEngine.formatParam(result.controlVmax),
                    inh = EnzymeKineticsEngine.formatParam(result.inhibVmax)
                )
                CompareDataRow(
                    metric = "Km ($su)",
                    ctrl = EnzymeKineticsEngine.formatParam(result.controlKm),
                    inh = EnzymeKineticsEngine.formatParam(result.inhibKm)
                )
                CompareDataRow(
                    metric = "Vmax / Km",
                    ctrl = EnzymeKineticsEngine.formatParam(result.controlEff),
                    inh = EnzymeKineticsEngine.formatParam(result.inhibEff)
                )
                CompareDataRow(
                    metric = "R²",
                    ctrl = String.format(Locale.US, "%.4f", result.controlFit.r2),
                    inh = String.format(Locale.US, "%.4f", result.inhibitedFit.r2)
                )
            }

            val canSend = result.kiInSubstrateUnit != null || result.kiPrimeInSubstrateUnit != null
            if (canSend) {
                Button(
                    onClick = onSendKiAndKmToIc50,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("send_ki_km_to_ic50_button")
                ) {
                    Text("Send Ki & Km to IC50 Tab")
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.08f)
    ) {
        Text(
            text = "$label = $value",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CompareHeaderRow() {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text("Parameter", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.2f))
        Text("Control", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryPurple, modifier = Modifier.weight(1f))
        Text("+ Inhibitor", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = InhibitorOrange, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun CompareDataRow(metric: String, ctrl: String, inh: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(metric, fontSize = 12.sp, color = TextDark, modifier = Modifier.weight(1.2f))
        Text(ctrl, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextDark, modifier = Modifier.weight(1f))
        Text(inh, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextDark, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun InhibitionOverlayChart(
    result: InhibitionAnalysisResult,
    controlPoints: List<ValidEnzymePoint>,
    inhibitedPoints: List<ValidEnzymePoint>,
    mode: InhibitionChartMode,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val textPx = with(density) { 10.sp.toPx() }
    val su = result.substrateUnit.label
    val vu = result.velocityUnit.label

    Canvas(modifier = modifier) {
        val padL = 54.dp.toPx()
        val padR = 14.dp.toPx()
        val padT = 14.dp.toPx()
        val padB = 34.dp.toPx()
        val w = (size.width - padL - padR).coerceAtLeast(1f)
        val h = (size.height - padT - padB).coerceAtLeast(1f)

        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.rgb(100, 116, 139)
            textSize = textPx
        }
        val axisLabelPaint = android.graphics.Paint(paint).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            color = android.graphics.Color.rgb(51, 65, 85)
        }

        if (mode == InhibitionChartMode.MICHAELIS_MENTEN) {
            val allS = (controlPoints + inhibitedPoints).map { it.s }
            val allV = (controlPoints + inhibitedPoints).map { it.v }
            val xMax = ((allS.maxOrNull() ?: 10.0) * 1.08).coerceAtLeast(1e-6)
            val yMax = (max(allV.maxOrNull() ?: 1.0, max(result.controlVmax, result.inhibVmax)) * 1.12).coerceAtLeast(1e-6)

            fun mapX(x: Double) = padL + ((x / xMax).toFloat() * w)
            fun mapY(y: Double) = padT + h - ((y / yMax).toFloat() * h)

            // Grid
            for (i in 0..4) {
                val frac = i / 4f
                val gx = padL + frac * w
                val gy = padT + frac * h
                drawLine(Color(0xFFE2E8F0), Offset(gx, padT), Offset(gx, padT + h), 1f)
                drawLine(Color(0xFFE2E8F0), Offset(padL, gy), Offset(padL + w, gy), 1f)
                val xVal = xMax * frac
                val yVal = yMax * (1.0 - frac)
                paint.textAlign = android.graphics.Paint.Align.CENTER
                drawContext.canvas.nativeCanvas.drawText(shortNum(xVal), gx, padT + h + 15.dp.toPx(), paint)
                paint.textAlign = android.graphics.Paint.Align.RIGHT
                drawContext.canvas.nativeCanvas.drawText(shortNum(yVal), padL - 6.dp.toPx(), gy + textPx * 0.35f, paint)
            }
            // Axes
            drawLine(Color(0xFF64748B), Offset(padL, padT + h), Offset(padL + w, padT + h), 2f)
            drawLine(Color(0xFF64748B), Offset(padL, padT), Offset(padL, padT + h), 2f)

            // Curves
            drawCurvePath(result.controlVmax, result.controlKm, xMax, PrimaryPurple, ::mapX, ::mapY)
            drawCurvePath(result.inhibVmax, result.inhibKm, xMax, InhibitorOrange, ::mapX, ::mapY)

            // Points
            controlPoints.forEach { drawCircle(PrimaryPurple, 4.5.dp.toPx(), Offset(mapX(it.s), mapY(it.v))) }
            inhibitedPoints.forEach { drawCircle(InhibitorOrange, 4.5.dp.toPx(), Offset(mapX(it.s), mapY(it.v))) }

            drawContext.canvas.nativeCanvas.drawText("[S] ($su)", padL + w * 0.5f, size.height - 4.dp.toPx(), axisLabelPaint)
            drawContext.canvas.nativeCanvas.save()
            drawContext.canvas.nativeCanvas.rotate(-90f, 12.dp.toPx(), padT + h * 0.5f)
            drawContext.canvas.nativeCanvas.drawText("v₀ ($vu)", 12.dp.toPx(), padT + h * 0.5f, axisLabelPaint)
            drawContext.canvas.nativeCanvas.restore()
        } else {
            // Lineweaver-Burk: 1/v vs 1/[S] with explicit x=0 and y=0 axes
            val ctrlInvPts = controlPoints.filter { it.s > 0 && it.v > 0 }.map { (1.0 / it.s) to (1.0 / it.v) }
            val inhInvPts = inhibitedPoints.filter { it.s > 0 && it.v > 0 }.map { (1.0 / it.s) to (1.0 / it.v) }

            val xNegCtrl = -1.0 / result.controlKm
            val xNegInh = -1.0 / result.inhibKm
            val xMinData = min(xNegCtrl, xNegInh) * 1.25
            val xMaxData = ((ctrlInvPts + inhInvPts).maxOfOrNull { it.first } ?: 0.1) * 1.12
            val xSpan = (xMaxData - xMinData).coerceAtLeast(1e-6)

            val yMaxLine = max(
                (1.0 / result.controlVmax) + (result.controlKm / result.controlVmax) * xMaxData,
                (1.0 / result.inhibVmax) + (result.inhibKm / result.inhibVmax) * xMaxData
            )
            val yMaxPts = (ctrlInvPts + inhInvPts).maxOfOrNull { it.second } ?: 1.0
            val yMaxData = max(yMaxLine, yMaxPts) * 1.12
            val yMinData = -yMaxData * 0.08
            val ySpan = (yMaxData - yMinData).coerceAtLeast(1e-6)

            fun mapX(x: Double) = padL + (((x - xMinData) / xSpan).toFloat() * w)
            fun mapY(y: Double) = padT + h - (((y - yMinData) / ySpan).toFloat() * h)

            // Light grid
            for (i in 0..4) {
                val frac = i / 4f
                val gx = padL + frac * w
                val gy = padT + frac * h
                drawLine(Color(0xFFF1F5F9), Offset(gx, padT), Offset(gx, padT + h), 1f)
                drawLine(Color(0xFFF1F5F9), Offset(padL, gy), Offset(padL + w, gy), 1f)
                val xVal = xMinData + frac * xSpan
                val yVal = yMaxData - frac * ySpan
                paint.textAlign = android.graphics.Paint.Align.CENTER
                drawContext.canvas.nativeCanvas.drawText(shortNum(xVal), gx, padT + h + 15.dp.toPx(), paint)
                paint.textAlign = android.graphics.Paint.Align.RIGHT
                drawContext.canvas.nativeCanvas.drawText(shortNum(yVal), padL - 6.dp.toPx(), gy + textPx * 0.35f, paint)
            }

            // Explicit x = 0 (Y-axis) and y = 0 (X-axis) so intercepts are unmistakable
            val xZero = mapX(0.0).coerceIn(padL, padL + w)
            val yZero = mapY(0.0).coerceIn(padT, padT + h)
            drawLine(Color(0xFF334155), Offset(padL, yZero), Offset(padL + w, yZero), 2.4f)
            drawLine(Color(0xFF334155), Offset(xZero, padT), Offset(xZero, padT + h), 2.4f)

            // Fitted LB lines extended to -1/Km x-intercept
            fun drawLbLine(vMax: Double, km: Double, color: Color) {
                val x1 = -1.0 / km
                val y1 = 0.0
                val x2 = xMaxData
                val y2 = (1.0 / vMax) + (km / vMax) * x2
                drawLine(color, Offset(mapX(x1), mapY(y1)), Offset(mapX(x2), mapY(y2)), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
                // Dashed stub left of x-intercept? No need; mark exact X and Y intercepts!
                drawCircle(Color.White, 4.5.dp.toPx(), Offset(mapX(x1), mapY(0.0)))
                drawCircle(color, 3.dp.toPx(), Offset(mapX(x1), mapY(0.0)))
                drawCircle(Color.White, 4.5.dp.toPx(), Offset(mapX(0.0), mapY(1.0 / vMax)))
                drawCircle(color, 3.dp.toPx(), Offset(mapX(0.0), mapY(1.0 / vMax)))
            }

            drawLbLine(result.controlVmax, result.controlKm, PrimaryPurple)
            drawLbLine(result.inhibVmax, result.inhibKm, InhibitorOrange)

            ctrlInvPts.forEach { (xv, yv) ->
                if (xv in xMinData..xMaxData && yv in yMinData..yMaxData) {
                    drawCircle(PrimaryPurple, 4.dp.toPx(), Offset(mapX(xv), mapY(yv)))
                }
            }
            inhInvPts.forEach { (xv, yv) ->
                if (xv in xMinData..xMaxData && yv in yMinData..yMaxData) {
                    drawCircle(InhibitorOrange, 4.dp.toPx(), Offset(mapX(xv), mapY(yv)))
                }
            }

            drawContext.canvas.nativeCanvas.drawText("1/[S] ($su⁻¹)", padL + w * 0.5f, size.height - 4.dp.toPx(), axisLabelPaint)
            drawContext.canvas.nativeCanvas.save()
            drawContext.canvas.nativeCanvas.rotate(-90f, 12.dp.toPx(), padT + h * 0.5f)
            drawContext.canvas.nativeCanvas.drawText("1/v₀ ($vu⁻¹)", 12.dp.toPx(), padT + h * 0.5f, axisLabelPaint)
            drawContext.canvas.nativeCanvas.restore()
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCurvePath(
    vMax: Double,
    km: Double,
    xMax: Double,
    color: Color,
    mapX: (Double) -> Float,
    mapY: (Double) -> Float
) {
    val path = Path()
    val steps = 80
    for (i in 0..steps) {
        val x = (i.toDouble() / steps) * xMax
        val y = (vMax * x) / (km + x)
        val px = mapX(x)
        val py = mapY(y)
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun shortNum(v: Double): String {
    val a = abs(v)
    return when {
        a < 1e-12 -> "0"
        a < 0.005 || a >= 1000.0 -> String.format(Locale.US, "%.1e", v)
        a < 0.1 -> String.format(Locale.US, "%.3f", v)
        a < 10.0 -> String.format(Locale.US, "%.2f", v)
        else -> String.format(Locale.US, "%.0f", v)
    }
}
