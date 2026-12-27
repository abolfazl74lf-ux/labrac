package com.example.ui.calculators.voltammetry

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TafelTab(
    onShareExportChanged: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var inputMode by remember { mutableStateOf(TafelInputMode.TABLE_CSV) }
    var plotType by remember { mutableStateOf(TafelPlotType.TAFEL_E_VS_LOGJ) }
    var toolMode by remember { mutableStateOf(TafelToolMode.TRACE) }
    var currentUnit by remember { mutableStateOf(TafelCurrentUnit.MA_CM2) }
    var eEqText by remember { mutableStateOf("0.00") }

    // Image Digitizer state
    var tafelBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var calibration by remember { mutableStateOf(TafelSampleGenerator.sampleCalibration()) }
    var pickedNormPts by remember { mutableStateOf<List<CvNormPoint>>(emptyList()) }
    var undoStack by remember { mutableStateOf<List<List<CvNormPoint>>>(emptyList()) }
    val viewport = rememberCvViewportState()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var isZoomLocked by remember { mutableStateOf(false) }
    var editingBound by remember { mutableStateOf<CvAxisBoundField?>(null) }

    // Table / CSV state
    var tableRows by remember { mutableStateOf(TafelEngine.sampleHerRows()) }
    var showSampleMenu by remember { mutableStateOf(false) }
    var showCsvDialog by remember { mutableStateOf(false) }

    // Corrosion expander (ASTM G102)
    var corrosionExpanded by remember { mutableStateOf(false) }
    var alloyPresetId by remember { mutableStateOf("fe") }
    var ewText by remember { mutableStateOf("27.92") }
    var densityText by remember { mutableStateOf("7.87") }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val bytes = stream.readBytes()
                            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                            var sample = 1
                            while (opts.outWidth / sample > 1600 || opts.outHeight / sample > 1600) sample *= 2
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                        }
                    }.getOrNull()
                }
                if (bmp != null) {
                    tafelBitmap = bmp
                    pickedNormPts = emptyList()
                    toolMode = TafelToolMode.CALIBRATE
                }
            }
        }
    }

    val eEqV = VoltammetryMathEngine.parseDouble(eEqText) ?: 0.0
    val ewVal = VoltammetryMathEngine.parseDouble(ewText)
    val rhoVal = VoltammetryMathEngine.parseDouble(densityText)

    val analysis = remember(inputMode, plotType, pickedNormPts, calibration, tableRows, currentUnit, eEqV, ewVal, rhoVal) {
        val rawPairs: List<Pair<Double, Double>> = if (inputMode == TafelInputMode.DIGITIZE_IMAGE) {
            val sampled = if (pickedNormPts.size >= 3) {
                VoltammetrySplineEngine.sampleMonotoneCurveData(
                    nodes = pickedNormPts,
                    calibration = calibration,
                    targetSampleCount = 60
                )
            } else {
                pickedNormPts.mapNotNull { calibration.normToData(it) }
            }
            sampled.map { d ->
                if (plotType == TafelPlotType.TAFEL_E_VS_LOGJ) {
                    // x = log10(|j| mA/cm²), y = E or η (V)
                    val jMa = 10.0.pow(d.e)
                    val eta = abs(d.i - eEqV)
                    eta to jMa
                } else {
                    // LSV: x = E (V), y = j (currentUnit)
                    val eta = abs(d.e - eEqV)
                    val jMa = currentUnit.toMaCm2(abs(d.i))
                    eta to jMa
                }
            }
        } else {
            tableRows.filter { it.includeInFit }.mapNotNull { row ->
                val eOrEta = VoltammetryMathEngine.parseDouble(row.eOrEtaVText) ?: return@mapNotNull null
                val jRaw = VoltammetryMathEngine.parseDouble(row.jText) ?: return@mapNotNull null
                val eta = abs(eOrEta - eEqV)
                val jMa = currentUnit.toMaCm2(abs(jRaw))
                eta to jMa
            }
        }
        TafelEngine.analyzePoints(
            rawPoints = rawPairs,
            tempKelvin = 298.15,
            equivalentWeight = ewVal,
            densityGCm3 = rhoVal
        )
    }

    LaunchedEffect(analysis, eEqText, currentUnit, inputMode) {
        val text = buildString {
            appendLine("Voltammetry Digitizer — Tafel & Overpotential")
            appendLine("Source: ${inputMode.label} | E_eq = $eEqText V | Unit: ${currentUnit.label}")
            analysis?.let { a ->
                appendLine("Tafel Slope (b): ${VoltammetryMathEngine.formatCompact(a.tafelSlopeMvDec, 1)} mV/dec | R² = ${String.format(Locale.US, "%.4f", a.rSquared)}")
                appendLine("Transfer Coeff (α): ${String.format(Locale.US, "%.2f", a.transferCoeffAlpha)}")
                appendLine("j₀ / i_corr: ${String.format(Locale.US, "%.3e", a.exchangeCurrentMaCm2)} mA/cm² (${String.format(Locale.US, "%.2e", a.exchangeCurrentUaCm2)} µA/cm²)")
                a.eta10Mv?.let { appendLine("η₁₀: ${VoltammetryMathEngine.formatCompact(it, 1)} mV") }
                a.eta100Mv?.let { appendLine("η₁₀₀: ${VoltammetryMathEngine.formatCompact(it, 1)} mV") }
                a.corrosionRateMmYr?.let { appendLine("Corrosion Rate (ASTM G102): ${String.format(Locale.US, "%.3f", it)} mm/yr (${String.format(Locale.US, "%.2f", a.corrosionRateMpy ?: 0.0)} mpy)") }
                appendLine()
                appendLine("log10_j_mA_cm2,eta_V")
                a.plotPoints.forEach { (lx, eta) -> appendLine("${String.format(Locale.US, "%.4f", lx)},${String.format(Locale.US, "%.4f", eta)}") }
            }
        }
        onShareExportChanged(text)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Input Mode Selector Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TafelInputMode.entries.forEach { m ->
                            FilterChip(
                                selected = inputMode == m,
                                onClick = { inputMode = m },
                                label = { Text(m.label, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                ),
                                modifier = Modifier.testTag("tafel_mode_${m.name.lowercase()}")
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = eEqText,
                            onValueChange = { eEqText = it },
                            label = { Text("E_eq (V)") },
                            supportingText = { Text("0.00 HER · 1.23 OER") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TafelCurrentUnit.entries.forEach { u ->
                                FilterChip(
                                    selected = currentUnit == u,
                                    onClick = { currentUnit = u },
                                    label = { Text(u.label, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Mode-Specific Input (Image Digitizer OR Table / CSV)
        if (inputMode == TafelInputMode.DIGITIZE_IMAGE) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    tafelBitmap = TafelSampleGenerator.generateSampleTafelBitmap()
                                    calibration = TafelSampleGenerator.sampleCalibration()
                                    undoStack = (undoStack + listOf(pickedNormPts)).takeLast(20)
                                    pickedNormPts = TafelSampleGenerator.sampleNormPoints()
                                    plotType = TafelPlotType.TAFEL_E_VS_LOGJ
                                    eEqText = "0.00"
                                    toolMode = TafelToolMode.ADJUST
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sample Tafel")
                            }
                            OutlinedButton(
                                onClick = {
                                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Import Image")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (pickedNormPts.isNotEmpty()) undoStack = (undoStack + listOf(pickedNormPts)).takeLast(20)
                                    pickedNormPts = emptyList()
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Clear")
                            }
                            OutlinedButton(
                                onClick = { calibration = TafelSampleGenerator.sampleCalibration() },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset Cal")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            TafelPlotType.entries.forEach { pt ->
                                FilterChip(
                                    selected = plotType == pt,
                                    onClick = { plotType = pt },
                                    label = { Text(pt.label, maxLines = 1) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TafelToolMode.entries.forEach { tm ->
                                FilterChip(
                                    selected = toolMode == tm,
                                    onClick = { toolMode = tm },
                                    label = { Text(tm.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ScienceTeal.copy(alpha = 0.16f),
                                        selectedLabelColor = ScienceTeal
                                    )
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val xName = if (plotType == TafelPlotType.TAFEL_E_VS_LOGJ) "log|j| Min" else "E Min (V)"
                            val xMaxName = if (plotType == TafelPlotType.TAFEL_E_VS_LOGJ) "log|j| Max" else "E Max (V)"
                            val yName = if (plotType == TafelPlotType.TAFEL_E_VS_LOGJ) "η/E Min" else "j Min"
                            val yMaxName = if (plotType == TafelPlotType.TAFEL_E_VS_LOGJ) "η/E Max" else "j Max"
                            TafelBoundPill(xName, VoltammetryMathEngine.formatCompact(calibration.eMin, 3)) { editingBound = CvAxisBoundField.E_MIN }
                            TafelBoundPill(xMaxName, VoltammetryMathEngine.formatCompact(calibration.eMax, 3)) { editingBound = CvAxisBoundField.E_MAX }
                            TafelBoundPill(yName, VoltammetryMathEngine.formatCompact(calibration.iMin, 3)) { editingBound = CvAxisBoundField.I_MIN }
                            TafelBoundPill(yMaxName, VoltammetryMathEngine.formatCompact(calibration.iMax, 3)) { editingBound = CvAxisBoundField.I_MAX }
                        }

                        // External Zoom Toolbar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val badge = when (toolMode) {
                                TafelToolMode.CALIBRATE -> "Calibrate"
                                TafelToolMode.TRACE -> "Trace"
                                TafelToolMode.ADJUST -> "Adjust · ${pickedNormPts.size} nodes"
                            }
                            Surface(color = ScienceTeal.copy(alpha = 0.12f), shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ScienceTeal,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (undoStack.isNotEmpty()) {
                                            pickedNormPts = undoStack.last()
                                            undoStack = undoStack.dropLast(1)
                                        } else if (pickedNormPts.isNotEmpty()) {
                                            pickedNormPts = pickedNormPts.dropLast(1)
                                        }
                                    },
                                    enabled = undoStack.isNotEmpty() || pickedNormPts.isNotEmpty()
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo curve edit")
                                }
                                IconButton(onClick = { viewport.zoomBy(1f / 1.35f, canvasSize) }) {
                                    Icon(Icons.Default.Remove, contentDescription = "Zoom out")
                                }
                                Text(
                                    text = "${(viewport.scale * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.clickable { viewport.reset() }.padding(horizontal = 4.dp, vertical = 10.dp)
                                )
                                IconButton(onClick = { viewport.zoomBy(1.35f, canvasSize) }) {
                                    Icon(Icons.Default.Add, contentDescription = "Zoom in")
                                }
                                IconButton(onClick = { isZoomLocked = !isZoomLocked }) {
                                    Icon(
                                        imageVector = if (isZoomLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = "Lock zoom"
                                    )
                                }
                            }
                        }

                        TafelImageDigitizerCanvas(
                            bitmap = tafelBitmap,
                            calibration = calibration,
                            pickedPoints = pickedNormPts,
                            toolMode = toolMode,
                            plotType = plotType,
                            viewport = viewport,
                            isZoomPanLocked = isZoomLocked,
                            onCanvasSizeChanged = { canvasSize = it },
                            onUpdateCorner = { corner, norm ->
                                calibration = when (corner) {
                                    CvCalibrationCorner.ORIGIN -> calibration.copy(origin = norm)
                                    CvCalibrationCorner.X_MAX -> calibration.copy(xMax = norm)
                                    CvCalibrationCorner.Y_MAX -> calibration.copy(yMax = norm)
                                }
                            },
                            onBeginUndoSnapshot = {
                                undoStack = (undoStack + listOf(pickedNormPts)).takeLast(20)
                            },
                            onCommitTraceStroke = { rawStroke ->
                                val simplified = VoltammetrySplineEngine.simplifyMonotoneCurve(
                                    rawPoints = rawStroke,
                                    calibration = calibration,
                                    targetMinNodes = 10,
                                    targetMaxNodes = 22
                                )
                                if (simplified.size >= 2) {
                                    undoStack = (undoStack + listOf(pickedNormPts)).takeLast(20)
                                    pickedNormPts = simplified
                                }
                            },
                            onMovePoint = { idx, norm ->
                                pickedNormPts = pickedNormPts.mapIndexed { i, p -> if (i == idx) norm else p }
                            },
                            onInsertPointOnCurve = { tapNorm ->
                                val pt = VoltammetrySplineEngine.findOpenCurveInsertion(tapNorm, pickedNormPts)
                                if (pt != null) {
                                    undoStack = (undoStack + listOf(pickedNormPts)).takeLast(20)
                                    pickedNormPts = (pickedNormPts + pt).sortedBy { it.u }
                                    true
                                } else false
                            }
                        )
                        Text(
                            text = when (toolMode) {
                                TafelToolMode.CALIBRATE -> "Drag Origin, X Max, and Y Max crosshairs onto the plot corners."
                                TafelToolMode.TRACE -> "Drag smoothly along the linear Tafel region — auto-simplifies into clean spline nodes."
                                TafelToolMode.ADJUST -> "Drag hollow nodes to bend the monotone spline, or tap a curve segment to insert a node."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box {
                                FilledTonalButton(
                                    onClick = { showSampleMenu = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Load Sample")
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                DropdownMenu(expanded = showSampleMenu, onDismissRequest = { showSampleMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("HER Electrocatalyst (mA/cm²)") },
                                        onClick = {
                                            showSampleMenu = false
                                            tableRows = TafelEngine.sampleHerRows()
                                            currentUnit = TafelCurrentUnit.MA_CM2
                                            eEqText = "0.00"
                                            corrosionExpanded = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Steel Corrosion (µA/cm²)") },
                                        onClick = {
                                            showSampleMenu = false
                                            tableRows = TafelEngine.sampleSteelCorrosionRows()
                                            currentUnit = TafelCurrentUnit.UA_CM2
                                            eEqText = "0.00"
                                            alloyPresetId = "fe"
                                            ewText = "27.92"
                                            densityText = "7.87"
                                            corrosionExpanded = true
                                        }
                                    )
                                }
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
                                onClick = { tableRows = tableRows + TafelDataRow(eOrEtaVText = "", jText = "") },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Row")
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("E or η (V)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B), modifier = Modifier.weight(1f))
                            Text("j (${currentUnit.label})", style = MaterialTheme.typography.labelSmall, color = ScienceTeal, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(40.dp))
                        }

                        tableRows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = row.eOrEtaVText,
                                    onValueChange = { txt ->
                                        tableRows = tableRows.map { if (it.id == row.id) it.copy(eOrEtaVText = txt) else it }
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = row.jText,
                                    onValueChange = { txt ->
                                        tableRows = tableRows.map { if (it.id == row.id) it.copy(jText = txt) else it }
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { tableRows = tableRows.filterNot { it.id == row.id } }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete row", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Tafel Results & Live Plot Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("tafel_results_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tafel & Overpotential Metrics",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        analysis?.let {
                            Surface(color = ScienceEmerald.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = "R² = ${String.format(Locale.US, "%.4f", it.rSquared)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ScienceEmerald,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (analysis == null) {
                        Text(
                            text = "Place or enter ≥ 2 points in the linear Tafel region to extract b, α, j₀, and η₁₀/η₁₀₀.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            TafelMetricTile("Tafel Slope (b)", "${VoltammetryMathEngine.formatCompact(analysis.tafelSlopeMvDec, 1)} mV/dec", ScienceTeal, "α = ${String.format(Locale.US, "%.2f", analysis.transferCoeffAlpha)}", Modifier.weight(1f))
                            val j0Text = if (analysis.exchangeCurrentMaCm2 >= 0.01) {
                                "${VoltammetryMathEngine.formatCompact(analysis.exchangeCurrentMaCm2, 3)} mA/cm²"
                            } else {
                                "${String.format(Locale.US, "%.2e", analysis.exchangeCurrentUaCm2)} µA/cm²"
                            }
                            TafelMetricTile("j₀ / i_corr", j0Text, PrimaryPurple, "at η = 0 V", Modifier.weight(1f))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            TafelMetricTile("η₁₀ (10 mA/cm²)", analysis.eta10Mv?.let { "${VoltammetryMathEngine.formatCompact(it, 1)} mV" } ?: "—", ScienceBlue, "HER/OER benchmark", Modifier.weight(1f))
                            TafelMetricTile("η₁₀₀ (100 mA/cm²)", analysis.eta100Mv?.let { "${VoltammetryMathEngine.formatCompact(it, 1)} mV" } ?: "—", Color(0xFFEA580C), "High-rate load", Modifier.weight(1f))
                        }

                        TafelFitCanvas(
                            analysis = analysis,
                            modifier = Modifier.fillMaxWidth().height(210.dp)
                        )
                    }
                }
            }
        }

        // 4. Optional Corrosion Rate Expander (ASTM G102)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { corrosionExpanded = !corrosionExpanded }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Corrosion Rate (ASTM G102)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                            Text("Optional mm/yr & mpy calculator from i_corr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(if (corrosionExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = "Toggle corrosion rate")
                    }

                    AnimatedVisibility(visible = corrosionExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CORROSION_ALLOY_PRESETS.forEach { preset ->
                                    FilterChip(
                                        selected = alloyPresetId == preset.id,
                                        onClick = {
                                            alloyPresetId = preset.id
                                            preset.equivalentWeight?.let { ewText = VoltammetryMathEngine.formatCompact(it, 2) }
                                            preset.densityGCm3?.let { densityText = VoltammetryMathEngine.formatCompact(it, 2) }
                                        },
                                        label = { Text(preset.label, maxLines = 1) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = ewText,
                                    onValueChange = { ewText = it; alloyPresetId = "custom" },
                                    label = { Text("EW (g/eq)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = densityText,
                                    onValueChange = { densityText = it; alloyPresetId = "custom" },
                                    label = { Text("Density ρ (g/cm³)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (analysis?.corrosionRateMmYr != null && analysis.corrosionRateMpy != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    TafelMetricTile("Rate (mm/yr)", String.format(Locale.US, "%.3f mm/yr", analysis.corrosionRateMmYr), Color(0xFFB45309), "ASTM G102", Modifier.weight(1f))
                                    TafelMetricTile("Rate (mpy)", String.format(Locale.US, "%.2f mpy", analysis.corrosionRateMpy), Color(0xFF9333EA), "mils per year", Modifier.weight(1f))
                                }
                            } else {
                                Text("Fit a valid Tafel curve with positive EW and density to calculate corrosion rate.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            title = { Text("Paste (E or η, j) CSV", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = csv,
                    onValueChange = { csv = it },
                    placeholder = { Text("0.08, 0.95\n0.12, 5.62\n0.16, 27.4") },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = TafelEngine.parseCsvRows(csv)
                        if (parsed.isNotEmpty()) {
                            tableRows = parsed
                            showCsvDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) { Text("Load Rows") }
            },
            dismissButton = { TextButton(onClick = { showCsvDialog = false }) { Text("Cancel") } }
        )
    }

    editingBound?.let { field ->
        val cur = when (field) {
            CvAxisBoundField.E_MIN -> calibration.eMin
            CvAxisBoundField.E_MAX -> calibration.eMax
            CvAxisBoundField.I_MIN -> calibration.iMin
            CvAxisBoundField.I_MAX -> calibration.iMax
        }
        var txt by remember(field) { mutableStateOf(VoltammetryMathEngine.formatCompact(cur, 4)) }
        AlertDialog(
            onDismissRequest = { editingBound = null },
            title = { Text("Set Axis Bound", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = txt,
                    onValueChange = { txt = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        VoltammetryMathEngine.parseDouble(txt)?.let { v ->
                            calibration = when (field) {
                                CvAxisBoundField.E_MIN -> calibration.copy(eMin = v)
                                CvAxisBoundField.E_MAX -> calibration.copy(eMax = v)
                                CvAxisBoundField.I_MIN -> calibration.copy(iMin = v)
                                CvAxisBoundField.I_MAX -> calibration.copy(iMax = v)
                            }
                        }
                        editingBound = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) { Text("Update") }
            },
            dismissButton = { TextButton(onClick = { editingBound = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun TafelFitCanvas(analysis: TafelAnalysisResult, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val padL = 52.dp.toPx()
        val padR = 16.dp.toPx()
        val padT = 14.dp.toPx()
        val padB = 34.dp.toPx()
        val w = (size.width - padL - padR).coerceAtLeast(10f)
        val h = (size.height - padT - padB).coerceAtLeast(10f)

        val pts = analysis.plotPoints
        val xMin = min(pts.minOf { it.first }, -0.5) - 0.3
        val xMax = max(pts.maxOf { it.first }, 2.0) + 0.3
        val yMin = 0.0
        val yMax = max(pts.maxOf { it.second }, 0.2) * 1.15

        fun px(x: Double) = padL + (((x - xMin) / (xMax - xMin)).toFloat()) * w
        fun py(y: Double) = padT + h - (((y - yMin) / (yMax - yMin)).toFloat()) * h

        val grid = Color(0xFFE2E8F0)
        for (k in 0..4) {
            val f = k / 4f
            drawLine(grid, Offset(padL + f * w, padT), Offset(padL + f * w, padT + h), 1f)
            drawLine(grid, Offset(padL, padT + f * h), Offset(padL + w, padT + f * h), 1f)
        }
        drawLine(Color(0xFF334155), Offset(padL, padT + h), Offset(padL + w, padT + h), 2f)
        drawLine(Color(0xFF334155), Offset(padL, padT), Offset(padL, padT + h), 2f)

        val bV = analysis.tafelSlopeMvDec / 1000.0
        val y1 = (analysis.interceptEtaV + bV * xMin).coerceIn(yMin, yMax)
        val y2 = (analysis.interceptEtaV + bV * xMax).coerceIn(yMin, yMax)
        drawLine(
            color = PrimaryPurple.copy(alpha = 0.85f),
            start = Offset(px(xMin), py(y1)),
            end = Offset(px(xMax), py(y2)),
            strokeWidth = 2.4.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
        )

        pts.forEach { (x, y) ->
            drawCircle(Color.White, 6.dp.toPx(), Offset(px(x), py(y)))
            drawCircle(ScienceTeal, 4.4.dp.toPx(), Offset(px(x), py(y)))
        }

        val tp = android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(71, 85, 105)
            textSize = 9.5.sp.toPx()
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
        drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.1f", xMin), padL, padT + h + 14.dp.toPx(), tp)
        drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.1f", xMax), padL + w, padT + h + 14.dp.toPx(), tp)
        drawContext.canvas.nativeCanvas.drawText("log₁₀(|j| / mA·cm⁻²)", padL + w / 2f, size.height - 4.dp.toPx(), tp)
        tp.textAlign = android.graphics.Paint.Align.RIGHT
        drawContext.canvas.nativeCanvas.drawText("0.00", padL - 6.dp.toPx(), padT + h, tp)
        drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.2f", yMax), padL - 6.dp.toPx(), padT + 8.dp.toPx(), tp)
    }
}

@Composable
private fun TafelBoundPill(label: String, value: String, onClick: () -> Unit) {
    Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(10.dp), modifier = Modifier.clickable(onClick = onClick)) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TextDark)
        }
    }
}

@Composable
private fun TafelMetricTile(label: String, value: String, accent: Color, sub: String, modifier: Modifier = Modifier) {
    Surface(
        color = accent.copy(alpha = 0.06f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.18f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
