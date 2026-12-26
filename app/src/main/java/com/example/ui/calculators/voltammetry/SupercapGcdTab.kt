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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Remove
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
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
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupercapGcdTab(
    incomingCvLoop: SupercapLoopHandoff?,
    onShareExportChanged: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var cellConfig by remember { mutableStateOf(CellConfig.THREE_ELECTRODE) }
    var inputSource by remember { mutableStateOf(GcdInputSource.FROM_GCD) }

    // GCD numeric inputs
    var currentText by remember { mutableStateOf("1.0") }
    var currentUnit by remember { mutableStateOf(GcdCurrentUnit.A_G) }
    var dischargeTimeText by remember { mutableStateOf("115") }
    var chargeTimeText by remember { mutableStateOf("120") }
    var timeUnit by remember { mutableStateOf(GcdTimeUnit.SECONDS) }
    var deltaVText by remember { mutableStateOf("1.00") }
    var irDropText by remember { mutableStateOf("40") }
    var irUnit by remember { mutableStateOf(GcdIrUnit.MV) }
    var activeMassMgText by remember { mutableStateOf("2.0") }
    var areaCm2Text by remember { mutableStateOf("1.0") }

    // CV Loop Area inputs
    var loopAreaMaVText by remember { mutableStateOf("18.5") }
    var cvScanRateMvSText by remember { mutableStateOf("50") }

    // Photo Digitizer state
    var showDigitizer by remember { mutableStateOf(false) }
    var gcdBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var gcdCalibration by remember { mutableStateOf(GcdSampleGenerator.sampleCalibration()) }
    var gcdPins by remember { mutableStateOf<Map<GcdPinKind, CvNormPoint>>(emptyMap()) }
    var isCalMode by remember { mutableStateOf(false) }
    var activePinKind by remember { mutableStateOf(GcdPinKind.T_START) }
    val viewport = rememberCvViewportState()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var isZoomLocked by remember { mutableStateOf(false) }
    var editingBound by remember { mutableStateOf<CvAxisBoundField?>(null) }

    // Retention / Ragone table
    var ragonePoints by remember { mutableStateOf(SupercapGcdEngine.sampleRagonePoints()) }
    var showEquations by remember { mutableStateOf(false) }

    // Auto-populate when receiving handoff from Tab 1 (CV Digitizer)
    LaunchedEffect(incomingCvLoop) {
        incomingCvLoop?.let { h ->
            inputSource = GcdInputSource.FROM_CV_LOOP
            loopAreaMaVText = VoltammetryMathEngine.formatCompact(h.loopAreaAV * 1000.0, 3)
            cvScanRateMvSText = VoltammetryMathEngine.formatCompact(h.scanRateMvS, 1)
            deltaVText = VoltammetryMathEngine.formatCompact(h.deltaVV, 3)
            h.activeMassMg?.let { activeMassMgText = VoltammetryMathEngine.formatCompact(it, 2) }
            h.electrodeAreaCm2?.let { areaCm2Text = VoltammetryMathEngine.formatCompact(it, 2) }
        }
    }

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
                    gcdBitmap = bmp
                    gcdPins = emptyMap()
                    isCalMode = true
                }
            }
        }
    }

    val result = remember(
        cellConfig, inputSource, currentText, currentUnit, dischargeTimeText, chargeTimeText,
        timeUnit, deltaVText, irDropText, irUnit, activeMassMgText, areaCm2Text,
        loopAreaMaVText, cvScanRateMvSText
    ) {
        val massMg = VoltammetryMathEngine.parseDouble(activeMassMgText) ?: 0.0
        val areaCm2 = VoltammetryMathEngine.parseDouble(areaCm2Text)
        val deltaV = VoltammetryMathEngine.parseDouble(deltaVText) ?: 0.0
        if (inputSource == GcdInputSource.FROM_GCD) {
            val cur = VoltammetryMathEngine.parseDouble(currentText) ?: 0.0
            val tdS = VoltammetryMathEngine.parseDouble(dischargeTimeText)?.let { timeUnit.toSeconds(it) } ?: 0.0
            val tcS = VoltammetryMathEngine.parseDouble(chargeTimeText)?.let { timeUnit.toSeconds(it) }
            val irV = VoltammetryMathEngine.parseDouble(irDropText)?.let { irUnit.toVolts(it) } ?: 0.0
            SupercapGcdEngine.calculateFromGcd(cellConfig, cur, currentUnit, tdS, tcS, deltaV, irV, massMg, areaCm2)
        } else {
            val areaAV = VoltammetryMathEngine.parseDouble(loopAreaMaVText)?.div(1000.0) ?: 0.0
            val nu = VoltammetryMathEngine.parseDouble(cvScanRateMvSText) ?: 0.0
            SupercapGcdEngine.calculateFromCvLoop(cellConfig, areaAV, nu, deltaV, massMg, areaCm2)
        }
    }

    // Push live Share/CSV text upward for the TopAppBar Share action
    LaunchedEffect(result, ragonePoints, cellConfig, inputSource) {
        val shareText = buildString {
            appendLine("Voltammetry Digitizer — Supercap & Battery GCD")
            appendLine("Configuration: ${cellConfig.label} | Source: ${inputSource.label}")
            if (result != null) {
                appendLine("Specific Capacitance (Cs): ${VoltammetryMathEngine.formatCompact(result.specificCapacitanceFg, 1)} F/g")
                result.arealCapacitanceMfCm2?.let {
                    appendLine("Areal Capacitance (Ca): ${VoltammetryMathEngine.formatCompact(it, 2)} mF/cm²")
                }
                appendLine("Specific Capacity (Qs): ${VoltammetryMathEngine.formatCompact(result.specificCapacityMahG, 2)} mAh/g (${VoltammetryMathEngine.formatCompact(result.specificCapacityCG, 1)} C/g)")
                appendLine("Energy Density (E): ${VoltammetryMathEngine.formatCompact(result.energyDensityWhKg, 2)} Wh/kg")
                appendLine("Power Density (P): ${VoltammetryMathEngine.formatCompact(result.powerDensityWKg, 1)} W/kg")
                appendLine("ΔV_eff: ${VoltammetryMathEngine.formatCompact(result.deltaVEffV, 3)} V (IR drop = ${VoltammetryMathEngine.formatCompact(result.irDropV * 1000.0, 1)} mV)")
                result.esrOhm?.let { appendLine("ESR (ΔV_IR / 2I): ${VoltammetryMathEngine.formatCompact(it, 2)} Ω") }
                result.coulombicEfficiencyPct?.let { appendLine("Coulombic Efficiency: ${VoltammetryMathEngine.formatCompact(it, 1)} %") }
            }
            if (ragonePoints.isNotEmpty()) {
                val baseCs = ragonePoints.first().csFg.coerceAtLeast(1e-9)
                appendLine()
                appendLine("Rate,CurrentDensity_A_g,Cs_F_g,Retention_pct,E_Wh_kg,P_W_kg")
                ragonePoints.forEach { pt ->
                    val ret = (pt.csFg / baseCs) * 100.0
                    appendLine("${pt.rateLabel},${VoltammetryMathEngine.formatCompact(pt.currentDensityAG, 2)},${VoltammetryMathEngine.formatCompact(pt.csFg, 1)},${VoltammetryMathEngine.formatCompact(ret, 1)},${VoltammetryMathEngine.formatCompact(pt.energyWhKg, 2)},${VoltammetryMathEngine.formatCompact(pt.powerWKg, 1)}")
                }
            }
        }
        onShareExportChanged(shareText)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Cell Config & Input Source Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Cell Configuration", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TextDark)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CellConfig.entries.forEach { cfg ->
                            FilterChip(
                                selected = cellConfig == cfg,
                                onClick = { cellConfig = cfg },
                                label = { Text(cfg.shortLabel, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                ),
                                modifier = Modifier.testTag("gcd_config_${cfg.name.lowercase()}")
                            )
                        }
                    }

                    Text("Input Source", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TextDark)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GcdInputSource.entries.forEach { src ->
                            FilterChip(
                                selected = inputSource == src,
                                onClick = { inputSource = src },
                                label = { Text(src.label, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ScienceTeal.copy(alpha = 0.16f),
                                    selectedLabelColor = ScienceTeal
                                )
                            )
                        }
                    }
                }
            }
        }

        // 2. Collapsible Digitize GCD Photo Card (in GCD mode)
        if (inputSource == GcdInputSource.FROM_GCD) {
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
                                .clickable { showDigitizer = !showDigitizer }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Digitize GCD Photo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                                Text("Drop 4 pins (t₀, Vmax, IR, t_end) to auto-extract Δt & IR drop", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(if (showDigitizer) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = "Toggle GCD digitizer")
                        }

                        AnimatedVisibility(visible = showDigitizer) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            gcdBitmap = GcdSampleGenerator.generateSampleGcdBitmap()
                                            gcdCalibration = GcdSampleGenerator.sampleCalibration()
                                            gcdPins = GcdSampleGenerator.samplePins()
                                            isCalMode = false
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Sample GCD")
                                    }
                                    OutlinedButton(
                                        onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Import Image")
                                    }
                                    OutlinedButton(
                                        onClick = { gcdPins = emptyMap() },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) { Text("Clear Pins") }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = isCalMode, onClick = { isCalMode = true }, label = { Text("Calibrate") })
                                    FilterChip(selected = !isCalMode, onClick = { isCalMode = false }, label = { Text("Pick 4 Pins") })
                                }

                                if (!isCalMode) {
                                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        GcdPinKind.entries.forEach { pk ->
                                            val c = gcdPinColor(pk)
                                            FilterChip(
                                                selected = activePinKind == pk,
                                                onClick = { activePinKind = pk },
                                                label = { Text(pk.shortLabel, fontWeight = FontWeight.SemiBold) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = c.copy(alpha = 0.16f),
                                                    selectedLabelColor = c
                                                )
                                            )
                                        }
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GcdBoundPill("t Min (s)", VoltammetryMathEngine.formatCompact(gcdCalibration.eMin, 1)) { editingBound = CvAxisBoundField.E_MIN }
                                    GcdBoundPill("t Max (s)", VoltammetryMathEngine.formatCompact(gcdCalibration.eMax, 1)) { editingBound = CvAxisBoundField.E_MAX }
                                    GcdBoundPill("V Min (V)", VoltammetryMathEngine.formatCompact(gcdCalibration.iMin, 2)) { editingBound = CvAxisBoundField.I_MIN }
                                    GcdBoundPill("V Max (V)", VoltammetryMathEngine.formatCompact(gcdCalibration.iMax, 2)) { editingBound = CvAxisBoundField.I_MAX }
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${gcdPins.size}/4 pins placed", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = PrimaryPurple)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { viewport.zoomBy(1f / 1.35f, canvasSize) }) { Icon(Icons.Default.Remove, contentDescription = "Zoom out") }
                                        Text("${(viewport.scale * 100f).roundToInt()}%", style = MaterialTheme.typography.labelMedium, modifier = Modifier.clickable { viewport.reset() }.padding(4.dp))
                                        IconButton(onClick = { viewport.zoomBy(1.35f, canvasSize) }) { Icon(Icons.Default.Add, contentDescription = "Zoom in") }
                                        IconButton(onClick = { isZoomLocked = !isZoomLocked }) {
                                            Icon(if (isZoomLocked) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription = "Lock zoom")
                                        }
                                    }
                                }

                                GcdDigitizerCanvas(
                                    bitmap = gcdBitmap,
                                    calibration = gcdCalibration,
                                    pins = gcdPins,
                                    isCalibrateMode = isCalMode,
                                    activePinKind = activePinKind,
                                    viewport = viewport,
                                    isZoomLocked = isZoomLocked,
                                    onCanvasSizeChanged = { canvasSize = it },
                                    onUpdateCorner = { c, norm ->
                                        gcdCalibration = when (c) {
                                            CvCalibrationCorner.ORIGIN -> gcdCalibration.copy(origin = norm)
                                            CvCalibrationCorner.X_MAX -> gcdCalibration.copy(xMax = norm)
                                            CvCalibrationCorner.Y_MAX -> gcdCalibration.copy(yMax = norm)
                                        }
                                    },
                                    onPlacePin = { k, norm -> gcdPins = gcdPins + (k to norm) }
                                )

                                Button(
                                    onClick = {
                                        val t0 = gcdPins[GcdPinKind.T_START]?.let { gcdCalibration.normToData(it) }
                                        val vp = gcdPins[GcdPinKind.V_PEAK]?.let { gcdCalibration.normToData(it) }
                                        val ir = gcdPins[GcdPinKind.V_IR_DROP]?.let { gcdCalibration.normToData(it) }
                                        val te = gcdPins[GcdPinKind.T_END]?.let { gcdCalibration.normToData(it) }
                                        if (t0 != null && vp != null) {
                                            chargeTimeText = VoltammetryMathEngine.formatCompact(abs(vp.e - t0.e), 1)
                                            deltaVText = VoltammetryMathEngine.formatCompact(abs(vp.i - t0.i), 3)
                                            timeUnit = GcdTimeUnit.SECONDS
                                        }
                                        if (vp != null && ir != null) {
                                            irDropText = VoltammetryMathEngine.formatCompact(abs(vp.i - ir.i) * 1000.0, 1)
                                            irUnit = GcdIrUnit.MV
                                        }
                                        if (vp != null && te != null) {
                                            dischargeTimeText = VoltammetryMathEngine.formatCompact(abs(te.e - vp.e), 1)
                                            timeUnit = GcdTimeUnit.SECONDS
                                        }
                                    },
                                    enabled = gcdPins.size >= 2,
                                    colors = ButtonDefaults.buttonColors(containerColor = ScienceTeal),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Extract Δt, ΔV & IR Drop to Form")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Direct Numeric Inputs Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (inputSource == GcdInputSource.FROM_GCD) "GCD Parameters" else "CV Loop Parameters",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        TextButton(onClick = {
                            if (inputSource == GcdInputSource.FROM_GCD) {
                                currentText = "1.0"; currentUnit = GcdCurrentUnit.A_G
                                dischargeTimeText = "115"; chargeTimeText = "120"; timeUnit = GcdTimeUnit.SECONDS
                                deltaVText = "1.00"; irDropText = "40"; irUnit = GcdIrUnit.MV
                                activeMassMgText = "2.0"; areaCm2Text = "1.0"
                            } else {
                                loopAreaMaVText = "24.8"; cvScanRateMvSText = "50"; deltaVText = "1.00"; activeMassMgText = "2.0"
                            }
                        }) {
                            Text("Load Sample")
                        }
                    }

                    if (inputSource == GcdInputSource.FROM_GCD) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = currentText, onValueChange = { currentText = it },
                                label = { Text("Current (${currentUnit.label})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                GcdCurrentUnit.entries.forEach { u ->
                                    FilterChip(selected = currentUnit == u, onClick = { currentUnit = u }, label = { Text(u.label) })
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = dischargeTimeText, onValueChange = { dischargeTimeText = it },
                                label = { Text("Discharge Δtd (${timeUnit.label})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = chargeTimeText, onValueChange = { chargeTimeText = it },
                                label = { Text("Charge Δtc (opt)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GcdTimeUnit.entries.forEach { u ->
                                FilterChip(selected = timeUnit == u, onClick = { timeUnit = u }, label = { Text(u.label) })
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = deltaVText, onValueChange = { deltaVText = it },
                                label = { Text("Window ΔV (V)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = irDropText, onValueChange = { irDropText = it },
                                label = { Text("IR Drop (${irUnit.label})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GcdIrUnit.entries.forEach { u ->
                                FilterChip(selected = irUnit == u, onClick = { irUnit = u }, label = { Text(u.label) })
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = loopAreaMaVText, onValueChange = { loopAreaMaVText = it },
                                label = { Text("∮ I dE (mA·V)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = cvScanRateMvSText, onValueChange = { cvScanRateMvSText = it },
                                label = { Text("Scan Rate ν (mV/s)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = deltaVText, onValueChange = { deltaVText = it },
                            label = { Text("Potential Window ΔV (V)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = activeMassMgText, onValueChange = { activeMassMgText = it },
                            label = { Text(if (cellConfig == CellConfig.TWO_ELECTRODE) "Total Mass (mg)" else "Electrode Mass (mg)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = areaCm2Text, onValueChange = { areaCm2Text = it },
                            label = { Text("Area (cm², opt)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 4. Comprehensive Energy Storage Results Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("gcd_results_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Energy Storage Metrics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                        result?.coulombicEfficiencyPct?.let { ce ->
                            val (bg, fg) = when {
                                ce in 90.0..105.0 -> ScienceEmerald.copy(alpha = 0.14f) to ScienceEmerald
                                ce >= 75.0 -> Color(0xFFD97706).copy(alpha = 0.16f) to Color(0xFFD97706)
                                else -> Color(0xFFE11D48).copy(alpha = 0.14f) to Color(0xFFE11D48)
                            }
                            Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
                                Text("ηc ${VoltammetryMathEngine.formatCompact(ce, 1)}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = fg, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                    }

                    if (result == null) {
                        Text("Enter positive mass, window ΔV, and current/time or loop area values to calculate device metrics.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            GcdMetricTile("Specific Cap (Cs)", "${VoltammetryMathEngine.formatCompact(result.specificCapacitanceFg, 1)} F/g", PrimaryPurple, result.arealCapacitanceMfCm2?.let { "${VoltammetryMathEngine.formatCompact(it, 1)} mF/cm²" } ?: "ΔVeff ${VoltammetryMathEngine.formatCompact(result.deltaVEffV, 3)} V", Modifier.weight(1f))
                            GcdMetricTile("Capacity (Qs)", "${VoltammetryMathEngine.formatCompact(result.specificCapacityMahG, 2)} mAh/g", ScienceTeal, "${VoltammetryMathEngine.formatCompact(result.specificCapacityCG, 1)} C/g", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            GcdMetricTile(if (cellConfig == CellConfig.TWO_ELECTRODE) "Energy (E_cell)" else "Est. Sym Energy (E)", "${VoltammetryMathEngine.formatCompact(result.energyDensityWhKg, 2)} Wh/kg", ScienceEmerald, if (cellConfig == CellConfig.TWO_ELECTRODE) "½ C ΔV² / 3.6" else "Cs ΔV² / (8×3.6)", Modifier.weight(1f))
                            GcdMetricTile("Power Density (P)", "${VoltammetryMathEngine.formatCompact(result.powerDensityWKg, 1)} W/kg", ScienceBlue, "3600·E / Δtd", Modifier.weight(1f))
                        }
                        result.esrOhm?.let { esr ->
                            Surface(color = Color(0xFFFEF2F2), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("ESR (ΔV_IR / 2I, full reversal)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFFB91C1C))
                                    Text("${VoltammetryMathEngine.formatCompact(esr, 2)} Ω", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                                }
                            }
                        }
                        if (cellConfig == CellConfig.THREE_ELECTRODE) {
                            Text(
                                text = "Note: 3-electrode half-cell energy uses the symmetric 2-electrode equivalent factor (1/8 instead of 1/2) because symmetric cell mass doubles and capacitance halves per pair.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = {
                                val j = result.currentDensityAG ?: 0.0
                                val label = "${VoltammetryMathEngine.formatCompact(j, 1)} A/g"
                                ragonePoints = (ragonePoints + RagoneRecord(
                                    rateLabel = label,
                                    currentDensityAG = j,
                                    csFg = result.specificCapacitanceFg,
                                    energyWhKg = result.energyDensityWhKg,
                                    powerWKg = result.powerDensityWKg
                                )).sortedBy { it.currentDensityAG }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                            modifier = Modifier.fillMaxWidth().testTag("gcd_record_ragone_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Record Point to Retention & Ragone Plot")
                        }
                    }
                }
            }
        }

        // 5. Multi-Rate Retention Mini-Table & Mini Ragone Plot
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Rate Retention & Ragone Plot", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                        if (ragonePoints.isNotEmpty()) {
                            TextButton(onClick = { ragonePoints = emptyList() }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
                        }
                    }

                    if (ragonePoints.isNotEmpty()) {
                        RagonePlotCanvas(points = ragonePoints, modifier = Modifier.fillMaxWidth().height(190.dp))
                        val baseCs = ragonePoints.first().csFg.coerceAtLeast(1e-9)
                        HorizontalDivider(color = Color(0xFFF1F5F9))
                        ragonePoints.forEach { pt ->
                            val retPct = (pt.csFg / baseCs) * 100.0
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(pt.rateLabel, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f))
                                Text("${VoltammetryMathEngine.formatCompact(pt.csFg, 0)} F/g", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.9f))
                                Text("${VoltammetryMathEngine.formatCompact(retPct, 0)}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (retPct >= 75) ScienceEmerald else Color(0xFFD97706), modifier = Modifier.weight(0.7f))
                                Text("${VoltammetryMathEngine.formatCompact(pt.energyWhKg, 1)} Wh/kg", style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569), modifier = Modifier.weight(1.1f))
                                IconButton(onClick = { ragonePoints = ragonePoints.filterNot { it.id == pt.id } }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove point", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    } else {
                        Text("Tap \"Record Point\" at different current densities (e.g., 1, 2, 5, 10 A/g) to plot capacitance retention and a log P vs log E Ragone curve.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // 6. Collapsible Show Equations Accordion
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showEquations = !showEquations }.padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show Equations", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                        Icon(if (showEquations) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = "Toggle equations")
                    }
                    AnimatedVisibility(visible = showEquations) {
                        Text(
                            text = "ΔV_eff = max(0.001, ΔV − ΔV_IR)\n" +
                                "Cs (GCD) = (I · Δt_d) / (m · ΔV_eff)  [F/g]\n" +
                                "Cs (CV)  = (∮ I dE) / (2 · m · ν · ΔV)  [F/g]\n" +
                                "Qs       = (I · Δt_d) / (3.6 · m)  [mAh/g]\n" +
                                "E (2-el) = ½ · C_cell · ΔV_eff² / 3.6  [Wh/kg]\n" +
                                "E (3-el) = Cs · ΔV_eff² / (8 · 3.6)  [Wh/kg]\n" +
                                "P        = 3600 · E / Δt_d  [W/kg]\n" +
                                "R_ESR    = ΔV_IR / (2I)  [Ω]\n" +
                                "η_C      = (Δt_d / Δt_c) × 100%",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = Color(0xFF334155),
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }
    }

    editingBound?.let { field ->
        val cur = when (field) {
            CvAxisBoundField.E_MIN -> gcdCalibration.eMin
            CvAxisBoundField.E_MAX -> gcdCalibration.eMax
            CvAxisBoundField.I_MIN -> gcdCalibration.iMin
            CvAxisBoundField.I_MAX -> gcdCalibration.iMax
        }
        var txt by remember(field) { mutableStateOf(VoltammetryMathEngine.formatCompact(cur, 3)) }
        AlertDialog(
            onDismissRequest = { editingBound = null },
            title = { Text("Set GCD Axis Bound", fontWeight = FontWeight.Bold) },
            text = { OutlinedTextField(value = txt, onValueChange = { txt = it }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii), singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                Button(onClick = {
                    VoltammetryMathEngine.parseDouble(txt)?.let { v ->
                        gcdCalibration = when (field) {
                            CvAxisBoundField.E_MIN -> gcdCalibration.copy(eMin = v)
                            CvAxisBoundField.E_MAX -> gcdCalibration.copy(eMax = v)
                            CvAxisBoundField.I_MIN -> gcdCalibration.copy(iMin = v)
                            CvAxisBoundField.I_MAX -> gcdCalibration.copy(iMax = v)
                        }
                    }
                    editingBound = null
                }, colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)) { Text("Update") }
            },
            dismissButton = { TextButton(onClick = { editingBound = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun RagonePlotCanvas(points: List<RagoneRecord>, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val valid = points.filter { it.energyWhKg > 0.0 && it.powerWKg > 0.0 }
            .map { log10(it.energyWhKg) to log10(it.powerWKg) }
            .sortedBy { it.first }
        if (valid.isEmpty()) return@Canvas

        val padL = 48.dp.toPx(); val padR = 16.dp.toPx(); val padT = 14.dp.toPx(); val padB = 30.dp.toPx()
        val w = (size.width - padL - padR).coerceAtLeast(10f); val h = (size.height - padT - padB).coerceAtLeast(10f)
        val xMin = min(valid.minOf { it.first }, 0.0) - 0.15
        val xMax = max(valid.maxOf { it.first }, 1.2) + 0.15
        val yMin = min(valid.minOf { it.second }, 2.0) - 0.2
        val yMax = max(valid.maxOf { it.second }, 3.5) + 0.2

        fun px(x: Double) = padL + (((x - xMin) / (xMax - xMin)).toFloat()) * w
        fun py(y: Double) = padT + h - (((y - yMin) / (yMax - yMin)).toFloat()) * h

        for (k in 0..4) {
            val f = k / 4f
            drawLine(Color(0xFFE2E8F0), Offset(padL + f * w, padT), Offset(padL + f * w, padT + h), 1f)
            drawLine(Color(0xFFE2E8F0), Offset(padL, padT + f * h), Offset(padL + w, padT + f * h), 1f)
        }
        drawLine(Color(0xFF334155), Offset(padL, padT + h), Offset(padL + w, padT + h), 2f)
        drawLine(Color(0xFF334155), Offset(padL, padT), Offset(padL, padT + h), 2f)

        if (valid.size >= 2) {
            val p = Path().apply {
                moveTo(px(valid.first().first), py(valid.first().second))
                valid.drop(1).forEach { lineTo(px(it.first), py(it.second)) }
            }
            drawPath(p, PrimaryPurple, style = Stroke(width = 2.4.dp.toPx()))
        }
        valid.forEach { (lx, ly) ->
            drawCircle(Color.White, 6.dp.toPx(), Offset(px(lx), py(ly)))
            drawCircle(ScienceEmerald, 4.4.dp.toPx(), Offset(px(lx), py(ly)))
        }

        val tp = android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(71, 85, 105); textSize = 9.sp.toPx(); isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER
        }
        drawContext.canvas.nativeCanvas.drawText("log₁₀ E (Wh/kg)", padL + w / 2f, size.height - 4.dp.toPx(), tp)
        drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.1f", xMin), padL, padT + h + 13.dp.toPx(), tp)
        drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.1f", xMax), padL + w, padT + h + 13.dp.toPx(), tp)
        tp.textAlign = android.graphics.Paint.Align.RIGHT
        drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.1f", yMin), padL - 5.dp.toPx(), padT + h, tp)
        drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.1f", yMax), padL - 5.dp.toPx(), padT + 8.dp.toPx(), tp)
    }
}

@Composable
private fun GcdBoundPill(label: String, value: String, onClick: () -> Unit) {
    Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(10.dp), modifier = Modifier.clickable(onClick = onClick)) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TextDark)
        }
    }
}

@Composable
private fun GcdMetricTile(label: String, value: String, accent: Color, sub: String, modifier: Modifier = Modifier) {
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
