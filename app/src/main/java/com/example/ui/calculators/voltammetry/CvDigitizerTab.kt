package com.example.ui.calculators.voltammetry

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import kotlin.math.roundToInt

private val AmberColor = Color(0xFFD97706)
private val RoseColor = Color(0xFFE11D48)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CvDigitizerTab(
    uiState: VoltammetryUiState,
    profile: VoltammetryScanProfile,
    onLoadSampleCv: () -> Unit,
    onPickImage: () -> Unit,
    onImportCsv: (String) -> Boolean,
    onClearTrace: () -> Unit,
    onClearPeaks: () -> Unit,
    onResetCalibration: () -> Unit,
    onToolModeChange: (CvToolMode) -> Unit,
    onPeakKindChange: (CvPeakKind) -> Unit,
    onUpdateScanMetadata: (
        scanRateMvS: Double?,
        electronCountN: Int?,
        currentUnit: CvCurrentUnit?,
        potentialUnit: CvPotentialUnit?,
        refElectrode: CvRefElectrode?,
        activeMassMg: Double?,
        clearActiveMass: Boolean,
        electrodeAreaCm2: Double?,
        clearElectrodeArea: Boolean
    ) -> Unit,
    onUpdateAxisBound: (CvAxisBoundField, Double) -> Unit,
    onSelectCorner: (CvCalibrationCorner?) -> Unit,
    onUpdateCorner: (CvCalibrationCorner, CvNormPoint, Boolean) -> Unit,
    onBeginTraceUndo: () -> Unit,
    onCommitTraceStroke: (List<CvNormPoint>) -> Unit,
    onInsertTraceNode: (Int, CvNormPoint) -> Boolean,
    onSelectNode: (String?) -> Unit,
    onMoveTraceNode: (String, CvNormPoint, Boolean) -> Unit,
    onUndoLastTraceNode: () -> Unit,
    onPlacePeakPin: (CvPeakKind, CvNormPoint) -> Unit,
    onSelectPeak: (String?) -> Unit,
    onMovePeakPin: (String, CvNormPoint, Boolean) -> Unit,
    onToggleZoomPanLock: () -> Unit,
    onAddToRandles: () -> Unit,
    onSendLoopToSupercap: () -> Unit,
    onConvertEHalfToRef: () -> Unit
) {
    val viewport = rememberCvViewportState()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var showActionsMenu by remember { mutableStateOf(false) }
    var showCsvDialog by remember { mutableStateOf(false) }
    var showMetadataDialog by remember { mutableStateOf(false) }
    var editingBoundField by remember { mutableStateOf<CvAxisBoundField?>(null) }

    val metrics = remember(profile) { VoltammetryMathEngine.computeCvMetrics(profile) }
    val potUnit = profile.potentialUnitEnum().label
    val curUnit = profile.currentUnitEnum().label

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Top Controls Card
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = onLoadSampleCv,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("cv_sample_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sample CV", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onPickImage,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("cv_import_image_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import Image", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showCsvDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("cv_paste_csv_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste CSV", maxLines = 1)
                        }
                        Box {
                            OutlinedButton(
                                onClick = { showActionsMenu = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("cv_actions_menu_button")
                            ) {
                                Text("Actions", maxLines = 1)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(
                                expanded = showActionsMenu,
                                onDismissRequest = { showActionsMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Clear Trace") },
                                    leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                                    onClick = {
                                        showActionsMenu = false
                                        onClearTrace()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear Peaks") },
                                    leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                                    onClick = {
                                        showActionsMenu = false
                                        onClearPeaks()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Reset Calibration") },
                                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                    onClick = {
                                        showActionsMenu = false
                                        onResetCalibration()
                                    }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFFF1F5F9))

                    // Editable Scan Metadata Pill Strip
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MetaValueChip(
                            label = "ν",
                            value = "${VoltammetryMathEngine.formatCompact(profile.scanRateMvS, 1)} mV/s",
                            onClick = { showMetadataDialog = true }
                        )
                        MetaValueChip(
                            label = "n",
                            value = "${profile.safeElectronCount()} e⁻",
                            onClick = { showMetadataDialog = true }
                        )
                        MetaValueChip(
                            label = "I",
                            value = curUnit,
                            onClick = { showMetadataDialog = true }
                        )
                        MetaValueChip(
                            label = "E",
                            value = "$potUnit vs. ${profile.refElectrodeEnum().label}",
                            onClick = { showMetadataDialog = true }
                        )
                        MetaValueChip(
                            label = "m",
                            value = profile.activeMassMg?.let {
                                "${VoltammetryMathEngine.formatCompact(it, 2)} mg"
                            } ?: "Set mg",
                            onClick = { showMetadataDialog = true }
                        )
                        MetaValueChip(
                            label = "Area",
                            value = profile.electrodeAreaCm2?.let {
                                "${VoltammetryMathEngine.formatCompact(it, 2)} cm²"
                            } ?: "Set cm²",
                            onClick = { showMetadataDialog = true }
                        )
                    }
                }
            }
        }

        // 2. Mode Chips & Axis Bounds Card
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CvToolMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.toolMode == mode,
                                onClick = { onToolModeChange(mode) },
                                label = { Text(mode.label, maxLines = 1, fontWeight = FontWeight.Medium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                ),
                                modifier = Modifier.testTag("cv_mode_chip_${mode.name.lowercase()}")
                            )
                        }
                    }

                    if (uiState.toolMode == CvToolMode.PEAKS) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CvPeakKind.entries.forEach { kind ->
                                val c = cvPeakColor(kind)
                                FilterChip(
                                    selected = uiState.activePeakKind == kind,
                                    onClick = { onPeakKindChange(kind) },
                                    label = { Text(kind.shortLabel, fontWeight = FontWeight.SemiBold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = c.copy(alpha = 0.16f),
                                        selectedLabelColor = c
                                    )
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
                        AxisBoundPill("E Min", "${VoltammetryMathEngine.formatCompact(profile.calibration.eMin, 3)} $potUnit") {
                            editingBoundField = CvAxisBoundField.E_MIN
                        }
                        AxisBoundPill("E Max", "${VoltammetryMathEngine.formatCompact(profile.calibration.eMax, 3)} $potUnit") {
                            editingBoundField = CvAxisBoundField.E_MAX
                        }
                        AxisBoundPill("I Min", "${VoltammetryMathEngine.formatCompact(profile.calibration.iMin, 2)} $curUnit") {
                            editingBoundField = CvAxisBoundField.I_MIN
                        }
                        AxisBoundPill("I Max", "${VoltammetryMathEngine.formatCompact(profile.calibration.iMax, 2)} $curUnit") {
                            editingBoundField = CvAxisBoundField.I_MAX
                        }
                    }
                }
            }
        }

        // 3. External Compact Zoom Toolbar + Digitizer Canvas Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val toolbarBadge = when (uiState.toolMode) {
                            CvToolMode.CALIBRATE -> "Calibrate"
                            CvToolMode.TRACE_LOOP -> "Trace"
                            CvToolMode.ADJUST -> "Adjust · ${profile.traceNodes.size} nodes"
                            CvToolMode.PEAKS -> "Peaks"
                        }
                        Surface(
                            color = PrimaryPurple.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = toolbarBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryPurple,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                maxLines = 1
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (uiState.toolMode == CvToolMode.TRACE_LOOP || uiState.toolMode == CvToolMode.ADJUST) {
                                IconButton(
                                    onClick = onUndoLastTraceNode,
                                    enabled = profile.traceNodes.isNotEmpty(),
                                    modifier = Modifier.testTag("cv_undo_node_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = "Undo last vertex",
                                        tint = if (profile.traceNodes.isNotEmpty()) TextDark else Color.LightGray
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewport.zoomBy(1f / 1.35f, canvasSize) },
                                modifier = Modifier.testTag("cv_zoom_out_button")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Zoom out", tint = TextDark)
                            }
                            Text(
                                text = "${(viewport.scale * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = TextDark,
                                modifier = Modifier
                                    .clickable { viewport.reset() }
                                    .padding(horizontal = 4.dp, vertical = 10.dp)
                            )
                            IconButton(
                                onClick = { viewport.zoomBy(1.35f, canvasSize) },
                                modifier = Modifier.testTag("cv_zoom_in_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Zoom in", tint = TextDark)
                            }
                            IconButton(
                                onClick = onToggleZoomPanLock,
                                modifier = Modifier.testTag("cv_zoom_lock_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isZoomPanLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = if (uiState.isZoomPanLocked) "Unlock zoom & pan" else "Lock zoom & pan",
                                    tint = if (uiState.isZoomPanLocked) PrimaryPurple else TextDark
                                )
                            }
                        }
                    }

                    CvDigitizerCanvas(
                        bitmap = uiState.activeBitmap,
                        profile = profile,
                        toolMode = uiState.toolMode,
                        activePeakKind = uiState.activePeakKind,
                        selectedCorner = uiState.selectedCorner,
                        selectedNodeId = uiState.selectedNodeId,
                        selectedPeakId = uiState.selectedPeakId,
                        viewport = viewport,
                        isZoomPanLocked = uiState.isZoomPanLocked,
                        onCanvasSizeChanged = { canvasSize = it },
                        onSelectCorner = onSelectCorner,
                        onUpdateCorner = onUpdateCorner,
                        onBeginTraceUndo = onBeginTraceUndo,
                        onCommitTraceStroke = onCommitTraceStroke,
                        onInsertTraceNode = onInsertTraceNode,
                        onSelectNode = onSelectNode,
                        onMoveTraceNode = onMoveTraceNode,
                        onPlacePeakPin = onPlacePeakPin,
                        onSelectPeak = onSelectPeak,
                        onMovePeakPin = onMovePeakPin
                    )

                    Text(
                        text = when (uiState.toolMode) {
                            CvToolMode.CALIBRATE -> "Drag Origin, E Max, and I Max crosshairs onto the plot corners. Pinch to zoom up to 6×."
                            CvToolMode.TRACE_LOOP -> "Drag continuously around the closed CV loop — auto-closes and simplifies to 18–32 smooth nodes."
                            CvToolMode.ADJUST -> "Drag hollow nodes to reshape the closed spline, or tap a segment to insert a node."
                            CvToolMode.PEAKS -> "Tap or drag ${uiState.activePeakKind.fullLabel} on the plot. Add BL-a / BL-c for baseline-corrected Ip."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 4. Live Redox Peak & Reversibility Analysis Card
        item {
            RedoxPeakAnalysisCard(
                profile = profile,
                metrics = metrics,
                potUnit = potUnit,
                curUnit = curUnit,
                onElectronCountChanged = { newN ->
                    onUpdateScanMetadata(null, newN, null, null, null, null, false, null, false)
                },
                onAddToRandles = onAddToRandles,
                onConvertEHalfToRef = onConvertEHalfToRef
            )
        }

        // 5. Live CV Loop Area Integral & Instant Capacitance Preview Card
        item {
            LoopAreaCapacitanceCard(
                profile = profile,
                metrics = metrics,
                onEditMassOrArea = { showMetadataDialog = true },
                onSendLoopToSupercap = onSendLoopToSupercap
            )
        }
    }

    if (showCsvDialog) {
        var csvText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCsvDialog = false },
            title = { Text("Paste Potentiostat CSV", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste two columns (E, I) separated by comma, tab, or space. Headers and # comments are ignored.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = csvText,
                        onValueChange = { csvText = it },
                        placeholder = { Text("-0.20, 4.1\n0.15, 22.8\n0.25, 55.2") },
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onImportCsv(csvText)) {
                            showCsvDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) {
                    Text("Plot Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCsvDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showMetadataDialog) {
        var rateStr by remember { mutableStateOf(VoltammetryMathEngine.formatCompact(profile.scanRateMvS, 2)) }
        var nStr by remember { mutableStateOf(profile.safeElectronCount().toString()) }
        var massStr by remember { mutableStateOf(profile.activeMassMg?.let { VoltammetryMathEngine.formatCompact(it, 3) }.orEmpty()) }
        var areaStr by remember { mutableStateOf(profile.electrodeAreaCm2?.let { VoltammetryMathEngine.formatCompact(it, 3) }.orEmpty()) }
        var selectedCur by remember { mutableStateOf(profile.currentUnitEnum()) }
        var selectedPot by remember { mutableStateOf(profile.potentialUnitEnum()) }
        var selectedRef by remember { mutableStateOf(profile.refElectrodeEnum()) }

        AlertDialog(
            onDismissRequest = { showMetadataDialog = false },
            title = { Text("Scan & Electrode Parameters", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = rateStr,
                            onValueChange = { rateStr = it },
                            label = { Text("ν (mV/s)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = nStr,
                            onValueChange = { nStr = it.filter { ch -> ch.isDigit() }.take(1) },
                            label = { Text("Electrons n") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = massStr,
                            onValueChange = { massStr = it },
                            label = { Text("Mass m (mg)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = areaStr,
                            onValueChange = { areaStr = it },
                            label = { Text("Area (cm²)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("Current Unit", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CvCurrentUnit.entries.forEach { u ->
                            FilterChip(
                                selected = selectedCur == u,
                                onClick = { selectedCur = u },
                                label = { Text(u.label) }
                            )
                        }
                    }
                    Text("Potential Unit", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CvPotentialUnit.entries.forEach { u ->
                            FilterChip(
                                selected = selectedPot == u,
                                onClick = { selectedPot = u },
                                label = { Text(u.label) }
                            )
                        }
                    }
                    Text("Reference Electrode", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CvRefElectrode.entries.forEach { r ->
                            FilterChip(
                                selected = selectedRef == r,
                                onClick = { selectedRef = r },
                                label = { Text(r.label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val massVal = VoltammetryMathEngine.parseDouble(massStr)
                        val areaVal = VoltammetryMathEngine.parseDouble(areaStr)
                        val parsedN = nStr.toIntOrNull()?.coerceIn(1, 8)
                        onUpdateScanMetadata(
                            VoltammetryMathEngine.parseDouble(rateStr),
                            parsedN,
                            selectedCur,
                            selectedPot,
                            selectedRef,
                            massVal,
                            massStr.isBlank(),
                            areaVal,
                            areaStr.isBlank()
                        )
                        showMetadataDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMetadataDialog = false }) { Text("Cancel") }
            }
        )
    }

    editingBoundField?.let { field ->
        val currentVal = when (field) {
            CvAxisBoundField.E_MIN -> profile.calibration.eMin
            CvAxisBoundField.E_MAX -> profile.calibration.eMax
            CvAxisBoundField.I_MIN -> profile.calibration.iMin
            CvAxisBoundField.I_MAX -> profile.calibration.iMax
        }
        var text by remember(field) { mutableStateOf(VoltammetryMathEngine.formatCompact(currentVal, 4)) }
        AlertDialog(
            onDismissRequest = { editingBoundField = null },
            title = { Text("Set ${field.label}", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = {
                        val u = if (field == CvAxisBoundField.E_MIN || field == CvAxisBoundField.E_MAX) potUnit else curUnit
                        Text("${field.label} ($u)")
                    },
                    supportingText = { Text("Negative values supported (e.g., -0.2, -80)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        VoltammetryMathEngine.parseDouble(text)?.let { onUpdateAxisBound(field, it) }
                        editingBoundField = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) {
                    Text("Update")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingBoundField = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun RedoxPeakAnalysisCard(
    profile: VoltammetryScanProfile,
    metrics: CvMetricsSummary,
    potUnit: String,
    curUnit: String,
    onElectronCountChanged: (Int) -> Unit,
    onAddToRandles: () -> Unit,
    onConvertEHalfToRef: () -> Unit
) {
    val n = profile.safeElectronCount()
    val revStatus = metrics.reversibilityStatus
    val (badgeBg, badgeFg) = when (revStatus) {
        CvReversibilityStatus.REVERSIBLE -> ScienceEmerald.copy(alpha = 0.14f) to ScienceEmerald
        CvReversibilityStatus.QUASI_REVERSIBLE -> AmberColor.copy(alpha = 0.15f) to AmberColor
        CvReversibilityStatus.IRREVERSIBLE -> RoseColor.copy(alpha = 0.14f) to RoseColor
        null -> Color(0xFFF1F5F9) to Color(0xFF64748B)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cv_redox_analysis_card")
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
                    text = "Redox Peak & Reversibility",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                revStatus?.let { st ->
                    Surface(color = badgeBg, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = st.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Inline electron count selector (n)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Electrons (n) · Ideal ΔEp = ${VoltammetryMathEngine.formatCompact(metrics.theoreticalDeltaEpMv, 1)} mV",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(1, 2, 3, 4).forEach { count ->
                        FilterChip(
                            selected = n == count,
                            onClick = { onElectronCountChanged(count) },
                            label = { Text("$count", fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            ),
                            modifier = Modifier.testTag("cv_electron_n_$count")
                        )
                    }
                }
            }

            // Peak Tiles: Epa/Ipa & Epc/Ipc
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "Anodic (Epa, Ipa)",
                    value = if (metrics.epa != null && metrics.ipaEffective != null) {
                        "${VoltammetryMathEngine.formatCompact(metrics.epa, 3)} $potUnit\n${VoltammetryMathEngine.formatCompact(metrics.ipaEffective, 2)} $curUnit"
                    } else "—",
                    accent = Color(0xFFEA580C),
                    sub = if (metrics.ipaEffective != null) {
                        if (metrics.ipaIsBaselineCorrected) "baseline-corrected" else "from I = 0"
                    } else "Place Epa pin",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Cathodic (Epc, Ipc)",
                    value = if (metrics.epc != null && metrics.ipcEffective != null) {
                        "${VoltammetryMathEngine.formatCompact(metrics.epc, 3)} $potUnit\n${VoltammetryMathEngine.formatCompact(metrics.ipcEffective, 2)} $curUnit"
                    } else "—",
                    accent = Color(0xFF0284C7),
                    sub = if (metrics.ipcEffective != null) {
                        if (metrics.ipcIsBaselineCorrected) "baseline-corrected" else "from I = 0"
                    } else "Place Epc pin",
                    modifier = Modifier.weight(1f)
                )
            }

            // ΔEp, E½, and |Ipa/Ipc|
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = "ΔEp = |Epa−Epc|",
                    value = metrics.deltaEpMv?.let { "${VoltammetryMathEngine.formatCompact(it, 1)} mV" } ?: "—",
                    accent = badgeFg,
                    sub = "vs ${VoltammetryMathEngine.formatCompact(metrics.theoreticalDeltaEpMv, 1)} mV",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "E½ (Formal)",
                    value = metrics.eHalfVolts?.let { "${VoltammetryMathEngine.formatCompact(it, 3)} V" } ?: "—",
                    accent = ScienceTeal,
                    sub = "vs. ${profile.refElectrodeEnum().label}",
                    modifier = Modifier.weight(1f)
                )
                val ratio = metrics.peakCurrentRatio
                val ratioIdeal = ratio != null && ratio in 0.85..1.15
                MetricTile(
                    label = "|Ipa / Ipc|",
                    value = ratio?.let { VoltammetryMathEngine.formatCompact(it, 2) } ?: "—",
                    accent = when {
                        ratio == null -> Color(0xFF64748B)
                        ratioIdeal -> ScienceEmerald
                        else -> AmberColor
                    },
                    sub = when {
                        ratio == null -> "Ideal ≈ 1.0"
                        ratioIdeal -> "Reversible ≈ 1"
                        else -> "Asymmetric"
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // 1-Click Handoff Buttons
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onAddToRandles,
                    enabled = metrics.ipaEffective != null || metrics.ipcEffective != null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cv_add_to_randles_button")
                ) {
                    Text(
                        text = "+ Add (ν, Ip) to Randles–Ševčík →",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onConvertEHalfToRef,
                    enabled = metrics.eHalfVolts != null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cv_convert_ehalf_button")
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Convert E₁/₂ to RHE / SHE →",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LoopAreaCapacitanceCard(
    profile: VoltammetryScanProfile,
    metrics: CvMetricsSummary,
    onEditMassOrArea: () -> Unit,
    onSendLoopToSupercap: () -> Unit
) {
    val hasLoop = metrics.loopAreaMaV != null
    val areaText = when {
        metrics.loopAreaAV != null && metrics.loopAreaAV >= 1.0 ->
            "${VoltammetryMathEngine.formatCompact(metrics.loopAreaAV, 3)} A·V"
        metrics.loopAreaMaV != null ->
            "${VoltammetryMathEngine.formatCompact(metrics.loopAreaMaV, 3)} ${if (metrics.isLoopAreaPerCm2) "mA·V/cm²" else "mA·V"}"
        else -> "—"
    }
    val chargeText = metrics.integratedChargeC?.let { q ->
        if (q >= 1.0) "${VoltammetryMathEngine.formatCompact(q, 3)} C"
        else "${VoltammetryMathEngine.formatCompact(q * 1000.0, 2)} mC"
    } ?: "—"

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cv_loop_integral_card")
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
                        text = "CV Loop Area Integral (∮ I dE)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Text(
                        text = if (hasLoop) {
                            val labelPrefix = if (profile.traceNodes.size >= 6) "Closed spline (240 pts)" else "Polygon"
                            "$labelPrefix · ${profile.traceNodes.size} nodes · ΔV = ${metrics.deltaVVolts?.let { VoltammetryMathEngine.formatCompact(it, 2) } ?: "—"} V"
                        } else {
                            "Trace closed CV loop or paste CSV to compute charge & Cs"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onEditMassOrArea) {
                    Text("Mass/Area", fontWeight = FontWeight.SemiBold)
                }
            }

            if (hasLoop) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile(
                        label = "Loop Area (∮ I dE)",
                        value = areaText,
                        accent = Color(0xFF4338CA),
                        sub = "ν = ${VoltammetryMathEngine.formatCompact(profile.scanRateMvS, 1)} mV/s",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Charge Q = A / 2ν",
                        value = chargeText,
                        accent = PrimaryPurple,
                        sub = "Half-cycle stored charge",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (metrics.specificCapacitanceFg != null || metrics.arealCapacitanceMfCm2 != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        metrics.specificCapacitanceFg?.let { cs ->
                            MetricTile(
                                label = "Specific Cap (Cs)",
                                value = "${VoltammetryMathEngine.formatCompact(cs, 1)} F/g",
                                accent = ScienceEmerald,
                                sub = "m = ${VoltammetryMathEngine.formatCompact(profile.activeMassMg ?: 0.0, 2)} mg",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        metrics.arealCapacitanceMfCm2?.let { ca ->
                            MetricTile(
                                label = "Areal Cap (Ca)",
                                value = "${VoltammetryMathEngine.formatCompact(ca, 2)} mF/cm²",
                                accent = ScienceTeal,
                                sub = profile.electrodeAreaCm2?.let { "A = ${VoltammetryMathEngine.formatCompact(it, 2)} cm²" } ?: "from mA/cm²",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onEditMassOrArea)
                    ) {
                        Text(
                            text = "Tap to enter active mass m (mg) for F/g or area (cm²) for mF/cm² capacitance preview.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF475569),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = onSendLoopToSupercap,
                    enabled = metrics.loopAreaAV != null,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cv_send_to_supercap_button")
                ) {
                    Text(
                        text = "Send Loop Area to Supercap Tab →",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaValueChip(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Surface(
        color = Color(0xFFF8FAFC),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "$label:",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = PrimaryPurple
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Edit $label",
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun AxisBoundPill(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Surface(
        color = Color(0xFFF1F5F9),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF64748B)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = TextDark,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    sub: String?,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.06f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.18f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )
            if (!sub.isNullOrBlank()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
