package com.example.ui.calculators.physical.kissinger

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.ui.components.imageprep.ImagePrepMode
import com.example.ui.components.imageprep.rememberLabImageImporter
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TgaDigitizerTab(
    state: KissingerUiState,
    viewModel: KissingerViewModel,
    bitmap: Bitmap?,
    onBitmapChanged: (Bitmap?) -> Unit,
    onAnalyzeInOfwKas: () -> Unit,
    onSendPeaksToKissinger: () -> Unit
) {
    val context = LocalContext.current
    val viewport = rememberTgaViewportState()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var isZoomPanLocked by remember { mutableStateOf(false) }

    var actionsExpanded by remember { mutableStateOf(false) }
    var showCsvDialog by remember { mutableStateOf(false) }
    var showAddBetaDialog by remember { mutableStateOf(false) }
    var editingCurve by remember { mutableStateOf<TgaCurve?>(null) }

    var lastImportedImageUri by remember { mutableStateOf<Uri?>(null) }
    val activeCurve = state.tgaCurves.firstOrNull { it.id == state.activeTgaCurveId } ?: state.tgaCurves.firstOrNull()
    val imageImporter = rememberLabImageImporter(
        mode = ImagePrepMode.CHART_OR_SPECTRUM,
        onImageReady = { uri ->
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()?.let { bmp ->
                lastImportedImageUri = uri
                onBitmapChanged(bmp)
                viewport.reset()
                viewModel.notifyMessage("Loaded TGA chart photo — align Origin, T Max, Y Max")
            } ?: viewModel.notifyMessage("Could not open selected image")
        }
    )

    val readyCurves = state.extractedTgaCurves.filter { it.isReady }
    val avgResidual = if (readyCurves.isNotEmpty()) readyCurves.map { it.residualCharPct }.average() else null

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("tga_digitizer_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Action Buttons Row
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    onBitmapChanged(TgaSampleGenerator.generateSampleTgaBitmap())
                                    viewport.reset()
                                    viewModel.loadSampleTgaSetup(autoTrace = false)
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("tga_sample_button")
                            ) {
                                Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sample TGA", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    imageImporter.launchGallery()
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("tga_import_image_button")
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Import Image", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showCsvDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("tga_paste_csv_button")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Paste CSV", maxLines = 1)
                            }
                            Box {
                                OutlinedButton(
                                    onClick = { actionsExpanded = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("tga_actions_button")
                                ) {
                                    Text("Actions")
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                DropdownMenu(
                                    expanded = actionsExpanded,
                                    onDismissRequest = { actionsExpanded = false }
                                ) {
                                    lastImportedImageUri?.let { currentUri ->
                                        DropdownMenuItem(
                                            text = { Text("Crop / Straighten Image") },
                                            onClick = {
                                                actionsExpanded = false
                                                imageImporter.openEditorDirectly(currentUri)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Auto-Trace Sample Curves") },
                                        onClick = {
                                            actionsExpanded = false
                                            onBitmapChanged(TgaSampleGenerator.generateSampleTgaBitmap())
                                            viewport.reset()
                                            viewModel.loadSampleTgaSetup(autoTrace = true)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Clear Active Curve") },
                                        onClick = {
                                            actionsExpanded = false
                                            viewModel.clearActiveTgaCurve()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Clear All Curves") },
                                        onClick = {
                                            actionsExpanded = false
                                            viewModel.clearAllTgaCurves()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Reset Calibration") },
                                        onClick = {
                                            actionsExpanded = false
                                            viewport.reset()
                                            viewModel.resetTgaCalibration()
                                        }
                                    )
                                }
                            }
                        }

                        // Heating-Rate Curve Selector Strip
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Heating-Rate Curves (β, °C/min)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextDark
                                )
                                activeCurve?.let { cur ->
                                    Row {
                                        IconButton(
                                            onClick = { editingCurve = cur },
                                            modifier = Modifier.testTag("tga_edit_beta_button")
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit β", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteTgaCurve(cur.id) },
                                            enabled = state.tgaCurves.size > 1,
                                            modifier = Modifier.testTag("tga_delete_beta_button")
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete β", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                state.tgaCurves.forEach { curve ->
                                    val cColor = Color(curve.colorHex)
                                    val selected = curve.id == state.activeTgaCurveId
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.selectTgaCurve(curve.id) },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .background(cColor, CircleShape)
                                            )
                                        },
                                        label = { Text("${curve.betaText} °C/min (${curve.points.size})", maxLines = 1) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = cColor.copy(alpha = 0.16f),
                                            selectedLabelColor = cColor
                                        ),
                                        modifier = Modifier.testTag("tga_beta_chip_${curve.betaText}")
                                    )
                                }
                                FilterChip(
                                    selected = false,
                                    onClick = { showAddBetaDialog = true },
                                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Add β") },
                                    modifier = Modifier.testTag("tga_add_beta_chip")
                                )
                            }
                        }

                        // Units & Mode Toggles
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TgaTempUnit.entries.forEach { unit ->
                                FilterChip(
                                    selected = state.tgaTempUnit == unit,
                                    onClick = { viewModel.setTgaTempUnit(unit) },
                                    label = { Text(unit.label) }
                                )
                            }
                            TgaYMode.entries.forEach { ym ->
                                FilterChip(
                                    selected = state.tgaYMode == ym,
                                    onClick = { viewModel.setTgaYMode(ym) },
                                    label = { Text(ym.label) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TgaToolMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = state.tgaToolMode == mode,
                                    onClick = { viewModel.setTgaToolMode(mode) },
                                    label = { Text(mode.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.16f),
                                        selectedLabelColor = PrimaryPurple
                                    ),
                                    modifier = Modifier.testTag("tga_mode_${mode.name.lowercase()}")
                                )
                            }
                        }

                        // Editable Axis Bounds (2×2 grid matching UV-Vis / TGA-DTG Analyzer)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AxisBoundField(
                                    label = "T Min (${state.tgaTempUnit.label})",
                                    value = state.tgaTMinText,
                                    onValueChange = { viewModel.updateTgaAxisBounds(tMin = it) },
                                    modifier = Modifier.weight(1f)
                                )
                                AxisBoundField(
                                    label = "T Max (${state.tgaTempUnit.label})",
                                    value = state.tgaTMaxText,
                                    onValueChange = { viewModel.updateTgaAxisBounds(tMax = it) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AxisBoundField(
                                    label = "Y Min (${state.tgaYMode.unitSuffix})",
                                    value = state.tgaYMinText,
                                    onValueChange = { viewModel.updateTgaAxisBounds(yMin = it) },
                                    modifier = Modifier.weight(1f)
                                )
                                AxisBoundField(
                                    label = "Y Max (${state.tgaYMode.unitSuffix})",
                                    value = state.tgaYMaxText,
                                    onValueChange = { viewModel.updateTgaAxisBounds(yMax = it) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // External Compact Zoom Toolbar + Precision 2D Canvas
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, OutlineColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val toolbarBadge = when (state.tgaToolMode) {
                                TgaToolMode.CALIBRATE -> "Calibrate"
                                TgaToolMode.TRACE -> "Trace · ${activeCurve?.betaText ?: "—"} °C/min"
                                TgaToolMode.ADJUST -> "Adjust · ${activeCurve?.points?.size ?: 0} nodes"
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = (activeCurve?.let { Color(it.colorHex) } ?: PrimaryPurple).copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = toolbarBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = activeCurve?.let { Color(it.colorHex) } ?: PrimaryPurple,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.undoLastTgaPoint() },
                                    enabled = viewModel.canUndoActiveTgaCurve(),
                                    modifier = Modifier.testTag("tga_undo_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo curve edit", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { viewport.zoomBy(0.8f, canvasSize) }) {
                                    Icon(Icons.Default.Remove, contentDescription = "Zoom out", modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    text = "${(viewport.scale * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextDark,
                                    modifier = Modifier.clickable { viewport.reset() }
                                )
                                IconButton(onClick = { viewport.zoomBy(1.25f, canvasSize) }) {
                                    Icon(Icons.Default.Add, contentDescription = "Zoom in", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { isZoomPanLocked = !isZoomPanLocked }) {
                                    Icon(
                                        imageVector = if (isZoomPanLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = if (isZoomPanLocked) "Unlock zoom/pan" else "Lock zoom/pan",
                                        tint = if (isZoomPanLocked) PrimaryPurple else TextDark,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        TgaDigitizerCanvas(
                            bitmap = bitmap,
                            calibration = state.tgaCalibration,
                            curves = state.tgaCurves,
                            activeCurveId = state.activeTgaCurveId,
                            toolMode = state.tgaToolMode,
                            viewport = viewport,
                            isZoomPanLocked = isZoomPanLocked,
                            onCanvasSizeChanged = { canvasSize = it },
                            onUpdateCorner = viewModel::updateTgaCorner,
                            onCommitTraceStroke = viewModel::replaceActiveTgaCurveWithStroke,
                            onBeginNodeEditUndo = viewModel::beginTgaNodeEditUndoSnapshot,
                            onMoveTracePoint = viewModel::moveTgaTracePoint,
                            onInsertTracePoint = viewModel::insertTgaTracePointOnCurve,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(310.dp)
                        )
                        Text(
                            text = when (state.tgaToolMode) {
                                TgaToolMode.CALIBRATE -> "Drag Origin, T Max, and Y Max crosshairs onto plot corners. Pinch to zoom up to 6×."
                                TgaToolMode.TRACE -> "Drag smoothly along the β = ${activeCurve?.betaText ?: "—"} °C/min curve — auto-simplifies to 12–24 smooth nodes on lift."
                                TgaToolMode.ADJUST -> "Drag hollow nodes to bend the monotone spline, or tap a curve segment to insert a node."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Automatic Conversion Normalization α(T) & One-Click Extraction Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ScienceTeal.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tga_extraction_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Conversion α(T) & Extraction",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextDark
                                )
                                Text(
                                    text = "${readyCurves.size}/${state.tgaCurves.size} curves ready" +
                                        (avgResidual?.let { String.format(Locale.US, " · Residual char ~%.1f%%", it) } ?: ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ScienceTeal
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Global w₀/w∞", style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.width(4.dp))
                                Switch(
                                    checked = state.tgaUseGlobalBaseline,
                                    onCheckedChange = viewModel::setTgaUseGlobalBaseline
                                )
                            }
                        }

                        if (state.tgaUseGlobalBaseline) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AxisBoundField(
                                    label = "Global w₀ (${state.tgaYMode.unitSuffix})",
                                    value = state.tgaGlobalW0Text,
                                    onValueChange = { viewModel.updateTgaGlobalBaseline(w0 = it) },
                                    modifier = Modifier.weight(1f)
                                )
                                AxisBoundField(
                                    label = "Global w∞ (${state.tgaYMode.unitSuffix})",
                                    value = state.tgaGlobalWInfText,
                                    onValueChange = { viewModel.updateTgaGlobalBaseline(wInf = it) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (state.extractedTgaCurves.isNotEmpty()) {
                            HorizontalDivider(color = OutlineColor)
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text("β", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.7f))
                                Text("DTG Tp", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.9f))
                                Text("T(0.1)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.8f))
                                Text("T(0.5)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.8f))
                                Text("T(0.9)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.8f))
                                Text("Char", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.7f))
                            }
                            state.extractedTgaCurves.forEach { ex ->
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${TgaMathEngine.formatCompact(ex.betaValue, 0)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color(ex.colorHex),
                                        modifier = Modifier.weight(0.7f)
                                    )
                                    Text(
                                        text = ex.dtgPeakTemp?.let { "${TgaMathEngine.formatCompact(it, 1)}" } ?: "—",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    Text(
                                        text = ex.tAtAlpha[0.10]?.let { "${TgaMathEngine.formatCompact(it, 0)}" } ?: "—",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        modifier = Modifier.weight(0.8f)
                                    )
                                    Text(
                                        text = ex.tAtAlpha[0.50]?.let { "${TgaMathEngine.formatCompact(it, 0)}" } ?: "—",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        modifier = Modifier.weight(0.8f)
                                    )
                                    Text(
                                        text = ex.tAtAlpha[0.90]?.let { "${TgaMathEngine.formatCompact(it, 0)}" } ?: "—",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        modifier = Modifier.weight(0.8f)
                                    )
                                    Text(
                                        text = if (ex.dataPoints.isNotEmpty()) "${TgaMathEngine.formatCompact(ex.residualCharPct, 1)}%" else "—",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(0.7f)
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onAnalyzeInOfwKas,
                            enabled = readyCurves.size >= 2,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ScienceTeal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tga_send_to_ofw_button")
                        ) {
                            Text("Analyze Ea(α) in OFW & KAS Tab", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }

                        FilledTonalButton(
                            onClick = onSendPeaksToKissinger,
                            enabled = state.extractedTgaCurves.count { it.dtgPeakTemp != null } >= 2,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tga_send_peaks_to_kissinger_button")
                        ) {
                            Text("Send DTG Peaks (β, Tp) to Kissinger →", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showCsvDialog) {
        TgaPasteCsvDialog(
            betaLabel = activeCurve?.betaText ?: "—",
            tempUnit = state.tgaTempUnit,
            yMode = state.tgaYMode,
            onDismiss = { showCsvDialog = false },
            onImport = { csv ->
                viewModel.importTgaCsvToActiveCurve(csv)
                showCsvDialog = false
            }
        )
    }

    if (showAddBetaDialog) {
        BetaValueDialog(
            title = "Add Heating Rate (β)",
            initialValue = "30",
            onDismiss = { showAddBetaDialog = false },
            onConfirm = { valText ->
                viewModel.addTgaCurve(valText)
                showAddBetaDialog = false
            }
        )
    }

    editingCurve?.let { cur ->
        BetaValueDialog(
            title = "Edit Heating Rate (β)",
            initialValue = cur.betaText,
            onDismiss = { editingCurve = null },
            onConfirm = { valText ->
                viewModel.renameTgaCurve(cur.id, valText)
                editingCurve = null
            }
        )
    }
}

@Composable
private fun AxisBoundField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    )
}

@Composable
private fun TgaPasteCsvDialog(
    betaLabel: String,
    tempUnit: TgaTempUnit,
    yMode: TgaYMode,
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste CSV for β = $betaLabel °C/min", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "One pair per line: Temp (${tempUnit.label}), ${yMode.label}. Headers are auto-skipped.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("150, 99.5\n300, 91.2\n360, 52.0\n450, 14.1") },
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

@Composable
private fun BetaValueDialog(
    title: String,
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("β (°C/min)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (text.trim().toDoubleOrNull()?.let { it > 0.0 } == true) onConfirm(text.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
