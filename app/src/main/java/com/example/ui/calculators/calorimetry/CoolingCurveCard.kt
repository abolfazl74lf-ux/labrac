package com.example.ui.calculators.calorimetry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

private val PreColor = Color(0xFF0284C7)
private val PostColor = Color(0xFFEA580C)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoolingCurveCard(
    mixingTimeText: String,
    rows: List<ThermogramPointRow>,
    coolingResult: CoolingCurveResult?,
    coolingError: String?,
    onUpdateMixingTime: (String) -> Unit,
    onLoadSample: () -> Unit,
    onImportCsv: (String) -> Boolean,
    onAddRow: () -> Unit,
    onUpdateRow: (id: String, timeText: String?, tempText: String?, skipped: Boolean?) -> Unit,
    onDeleteRow: (String) -> Unit,
    onClearRows: () -> Unit,
    onApplyCorrectedDeltaT: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var showCsvDialog by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .testTag("cooling_curve_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cooling-Curve ΔT Correction",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Text(
                        text = coolingResult?.let {
                            "Extrapolated ΔT_corr = ${CalorimetryEngine.formatSigned(it.deltaTCorr, 3)} °C at t₀ = ${CalorimetryEngine.formatNum(it.mixingTimeT0, 1)}"
                        } ?: "Heat-loss linear extrapolation to mixing time t₀",
                        fontSize = 11.sp,
                        color = if (coolingResult != null) ScienceEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Toggle cooling curve",
                    tint = PrimaryPurple
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = mixingTimeText,
                            onValueChange = onUpdateMixingTime,
                            label = { Text("Mixing time t₀ (s)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("curve_t0_input")
                        )
                        OutlinedButton(
                            onClick = onLoadSample,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("curve_load_sample_button")
                        ) {
                            Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sample", fontSize = 12.sp)
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = { showCsvDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("curve_paste_csv_button")
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste CSV", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onAddRow,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Point", fontSize = 12.sp)
                        }
                        if (rows.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onClearRows,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626))
                            ) {
                                Text("Clear", fontSize = 12.sp)
                            }
                        }
                    }

                    if (coolingResult != null) {
                        ThermogramCanvas(
                            result = coolingResult,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ScienceEmerald.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, ScienceEmerald.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "ΔT_corr = ${CalorimetryEngine.formatSigned(coolingResult.deltaTCorr, 3)} °C",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = ScienceEmerald
                                )
                                Text(
                                    text = "Pre @ t₀: ${CalorimetryEngine.formatNum(coolingResult.tPreAtT0, 3)} °C (R²=${String.format(Locale.US, "%.3f", coolingResult.preLine.r2)}) · Post @ t₀: ${CalorimetryEngine.formatNum(coolingResult.tPostAtT0, 3)} °C (R²=${String.format(Locale.US, "%.3f", coolingResult.postLine.r2)})",
                                    fontSize = 11.sp,
                                    color = TextDark
                                )
                            }
                        }
                        Button(
                            onClick = onApplyCorrectedDeltaT,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("use_corrected_deltat_button")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Use Corrected ΔT (${CalorimetryEngine.formatNum(coolingResult.deltaTCorr, 3)} °C)")
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(BackgroundLight, RoundedCornerShape(10.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = coolingError ?: "Tap Sample or Paste CSV to add a (time, T) trace.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Compact editable trace rows
                    if (rows.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Time (s)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text("T (°C)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text("Fit", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(62.dp))
                            Spacer(Modifier.width(48.dp))
                        }
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = row.timeText,
                                    onValueChange = { onUpdateRow(row.id, it, null, null) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = row.tempText,
                                    onValueChange = { onUpdateRow(row.id, null, it, null) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = row.skipped,
                                    onClick = { onUpdateRow(row.id, null, null, !row.skipped) },
                                    label = { Text(if (row.skipped) "Skip" else "Use", fontSize = 11.sp) },
                                    modifier = Modifier.width(62.dp)
                                )
                                IconButton(onClick = { onDeleteRow(row.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete point", tint = Color(0xFFDC2626))
                                }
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
            title = { Text("Paste Thermogram CSV (time, T)") },
            text = {
                OutlinedTextField(
                    value = csv,
                    onValueChange = { csv = it },
                    placeholder = { Text("0, 22.00\n30, 22.03\n180, 28.90\n240, 28.60") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { if (onImportCsv(csv)) showCsvDialog = false }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showCsvDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ThermogramCanvas(
    result: CoolingCurveResult,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val textPx = with(density) { 10.sp.toPx() }

    Canvas(modifier = modifier) {
        val padL = 46.dp.toPx()
        val padR = 14.dp.toPx()
        val padT = 14.dp.toPx()
        val padB = 30.dp.toPx()
        val w = (size.width - padL - padR).coerceAtLeast(1f)
        val h = (size.height - padT - padB).coerceAtLeast(1f)

        val times = result.allPoints.map { it.time } + result.mixingTimeT0
        val temps = result.allPoints.map { it.temp } + listOf(result.tPreAtT0, result.tPostAtT0)
        val xMin = times.minOrNull() ?: 0.0
        val xMax = max((times.maxOrNull() ?: 10.0), xMin + 1.0)
        val tLow = temps.minOrNull() ?: 0.0
        val tHigh = temps.maxOrNull() ?: 1.0
        val tPad = max((tHigh - tLow) * 0.14, 0.2)
        val yMin = tLow - tPad
        val yMax = tHigh + tPad

        fun mapX(x: Double) = padL + (((x - xMin) / (xMax - xMin)).toFloat() * w)
        fun mapY(y: Double) = padT + h - (((y - yMin) / (yMax - yMin)).toFloat() * h)

        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.rgb(100, 116, 139)
            textSize = textPx
        }
        val labelPaint = android.graphics.Paint(paint).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            color = android.graphics.Color.rgb(51, 65, 85)
        }

        // Grid
        for (i in 0..4) {
            val frac = i / 4f
            val gx = padL + frac * w
            val gy = padT + frac * h
            drawLine(Color(0xFFE2E8F0), Offset(gx, padT), Offset(gx, padT + h), 1f)
            drawLine(Color(0xFFE2E8F0), Offset(padL, gy), Offset(padL + w, gy), 1f)
            paint.textAlign = android.graphics.Paint.Align.CENTER
            drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.0f", xMin + frac * (xMax - xMin)), gx, padT + h + 14.dp.toPx(), paint)
            paint.textAlign = android.graphics.Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.1f", yMax - frac * (yMax - yMin)), padL - 6.dp.toPx(), gy + textPx * 0.35f, paint)
        }
        drawLine(Color(0xFF64748B), Offset(padL, padT + h), Offset(padL + w, padT + h), 2f)
        drawLine(Color(0xFF64748B), Offset(padL, padT), Offset(padL, padT + h), 2f)

        val dash = PathEffect.dashPathEffect(floatArrayOf(9f, 6f))
        val x0 = mapX(result.mixingTimeT0)

        // Vertical mixing guide t0
        drawLine(Color(0xFF94A3B8), Offset(x0, padT), Offset(x0, padT + h), strokeWidth = 1.4.dp.toPx(), pathEffect = dash)

        // Pre-mixing OLS solid + dashed extrapolation to t0
        val prePts = result.allPoints.filter { it.isPre && !it.skipped }
        val preStart = prePts.minOfOrNull { it.time } ?: xMin
        val preEnd = prePts.maxOfOrNull { it.time } ?: result.mixingTimeT0
        drawLine(
            PreColor,
            Offset(mapX(preStart), mapY(result.preLine.eval(preStart))),
            Offset(mapX(preEnd), mapY(result.preLine.eval(preEnd))),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            PreColor,
            Offset(mapX(preEnd), mapY(result.preLine.eval(preEnd))),
            Offset(x0, mapY(result.tPreAtT0)),
            strokeWidth = 2.0.dp.toPx(),
            pathEffect = dash
        )

        // Post-mixing OLS solid + dashed extrapolation back to t0
        val postPts = result.allPoints.filter { !it.isPre && !it.skipped }
        val postStart = postPts.minOfOrNull { it.time } ?: result.mixingTimeT0
        val postEnd = postPts.maxOfOrNull { it.time } ?: xMax
        drawLine(
            PostColor,
            Offset(mapX(postStart), mapY(result.postLine.eval(postStart))),
            Offset(mapX(postEnd), mapY(result.postLine.eval(postEnd))),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            PostColor,
            Offset(x0, mapY(result.tPostAtT0)),
            Offset(mapX(postStart), mapY(result.postLine.eval(postStart))),
            strokeWidth = 2.0.dp.toPx(),
            pathEffect = dash
        )

        // Vertical ΔT_corr bracket line & endpoints at t0
        val yPre0 = mapY(result.tPreAtT0)
        val yPost0 = mapY(result.tPostAtT0)
        drawLine(ScienceEmerald, Offset(x0, yPre0), Offset(x0, yPost0), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(Color.White, 5.dp.toPx(), Offset(x0, yPre0))
        drawCircle(PreColor, 3.5.dp.toPx(), Offset(x0, yPre0))
        drawCircle(Color.White, 5.dp.toPx(), Offset(x0, yPost0))
        drawCircle(PostColor, 3.5.dp.toPx(), Offset(x0, yPost0))

        // Arrow heads on ΔT_corr
        if (abs(yPost0 - yPre0) > 14f) {
            val dirTop = if (yPost0 < yPre0) 1f else -1f
            drawLine(ScienceEmerald, Offset(x0, yPost0), Offset(x0 - 4.dp.toPx(), yPost0 + dirTop * 6.dp.toPx()), 2.dp.toPx())
            drawLine(ScienceEmerald, Offset(x0, yPost0), Offset(x0 + 4.dp.toPx(), yPost0 + dirTop * 6.dp.toPx()), 2.dp.toPx())
        }

        // Data points
        result.allPoints.forEach { pt ->
            val color = when {
                pt.skipped -> Color(0xFF94A3B8)
                pt.isPre -> PreColor
                else -> PostColor
            }
            drawCircle(color, if (pt.skipped) 3.dp.toPx() else 4.dp.toPx(), Offset(mapX(pt.time), mapY(pt.temp)))
        }

        drawContext.canvas.nativeCanvas.drawText("time (s)", padL + w * 0.5f, size.height - 4.dp.toPx(), labelPaint)
        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(-90f, 12.dp.toPx(), padT + h * 0.5f)
        drawContext.canvas.nativeCanvas.drawText("T (°C)", 12.dp.toPx(), padT + h * 0.5f, labelPaint)
        drawContext.canvas.nativeCanvas.restore()
    }
}
