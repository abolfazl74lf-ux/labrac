package com.example.ui.calculators.xrd

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale

@Composable
fun XrdPeakNudgePill(
    peak: XrdPeak,
    wavelengthA: Double,
    onNudge: (Double) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dStr = XrdMathEngine.dSpacingAngstrom(peak.twoThetaDeg, wavelengthA)
        ?.let { String.format(Locale.US, "d=%.3fÅ", it) } ?: ""
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF1E1B4B),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("xrd_peak_nudge_pill")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(Locale.US, "2θ = %.2f°  %s  I=%.0f%%", peak.twoThetaDeg, dStr, peak.relIntensity),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = Color.White
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("xrd_nudge_delete_button")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete peak", tint = Color(0xFFFCA5A5))
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("xrd_nudge_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White.copy(alpha = 0.85f))
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(-0.5 to "-0.5°", -0.05 to "-0.05°", 0.05 to "+0.05°", 0.5 to "+0.5°").forEach { (delta, lbl) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { onNudge(delta) }
                            .testTag("xrd_nudge_${lbl}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = lbl,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun XrdPeakTableCard(
    peaks: List<XrdPeak>,
    selectedPeakId: String?,
    assignedPeakIds: Set<String> = emptySet(),
    sortMode: XrdPeakSortMode,
    wavelengthA: Double,
    onSelectSortMode: (XrdPeakSortMode) -> Unit,
    onSelectPeak: (String) -> Unit,
    onEditPeak: (XrdPeak) -> Unit,
    onDeletePeak: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("xrd_peak_table_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Extracted Peaks (${peaks.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark
                    )
                    Text(
                        text = String.format(Locale.US, "Bragg d-spacing @ λ = %.4f Å", wavelengthA),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    XrdPeakSortMode.entries.forEach { sm ->
                        FilterChip(
                            selected = sortMode == sm,
                            onClick = { onSelectSortMode(sm) },
                            label = { Text(sm.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            ),
                            modifier = Modifier.testTag("xrd_sort_${sm.name.lowercase()}")
                        )
                    }
                }
            }

            if (peaks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No peaks picked yet. Switch to Pick Peaks and tap diffraction tips, or import Raw XY data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("#", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(24.dp))
                    Text("2θ (°)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(0.95f))
                    Text("d (Å)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                    Text("I/I₀", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                    Text("FWHM", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.8f))
                    Spacer(Modifier.width(72.dp))
                }

                peaks.forEachIndexed { idx, pk ->
                    val isSel = pk.id == selectedPeakId
                    val isAssigned = pk.id in assignedPeakIds
                    val dVal = XrdMathEngine.dSpacingAngstrom(pk.twoThetaDeg, wavelengthA)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                when {
                                    isSel -> PrimaryPurple.copy(alpha = 0.09f)
                                    isAssigned -> Color(0xFFECFDF5).copy(alpha = 0.65f)
                                    else -> Color.Transparent
                                },
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onSelectPeak(pk.id) }
                            .padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isAssigned) "${idx + 1}•" else "${idx + 1}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                            color = if (isAssigned) Color(0xFF065F46) else PrimaryPurple,
                            modifier = Modifier.width(24.dp)
                        )
                        Text(
                            String.format(Locale.US, "%.2f", pk.twoThetaDeg),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                            color = TextDark,
                            modifier = Modifier.weight(0.95f)
                        )
                        Text(
                            dVal?.let { String.format(Locale.US, "%.3f", it) } ?: "—",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = ScienceTeal,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.9f)
                        )
                        Text(
                            String.format(Locale.US, "%.0f%%", pk.relIntensity),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.75f)
                        )
                        Text(
                            pk.fwhmDeg?.let { String.format(Locale.US, "%.2f°", it) } ?: "—",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (pk.fwhmDeg != null) Color(0xFFD81B60) else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.8f)
                        )
                        IconButton(
                            onClick = { onEditPeak(pk) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit peak ${idx + 1}", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(
                            onClick = { onDeletePeak(pk.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete peak ${idx + 1}", modifier = Modifier.size(16.dp), tint = Color(0xFFDC2626))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun XrdAxisBoundDialog(
    field: XrdAxisBoundField,
    currentValue: Double,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(XrdMathEngine.formatCompact(currentValue, if (currentValue % 1.0 == 0.0) 0 else 2)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${field.label} (${field.unit})", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(text)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun XrdCustomLambdaDialog(
    currentLambdaA: Double,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(String.format(Locale.US, "%.4f", currentLambdaA)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom X-Ray Wavelength (λ)", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Wavelength λ (Å)") },
                placeholder = { Text("e.g., 1.5406") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(text)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) { Text("Set λ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun XrdEditPeakDialog(
    peak: XrdPeak,
    onDismiss: () -> Unit,
    onConfirm: (twoTheta: Double, relI: Double, fwhm: Double?) -> Unit
) {
    var ttText by remember { mutableStateOf(String.format(Locale.US, "%.2f", peak.twoThetaDeg)) }
    var iText by remember { mutableStateOf(String.format(Locale.US, "%.1f", peak.relIntensity)) }
    var fwhmText by remember { mutableStateOf(peak.fwhmDeg?.let { String.format(Locale.US, "%.2f", it) }.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Diffraction Peak", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ttText,
                    onValueChange = { ttText = it },
                    label = { Text("2θ Position (°)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = iText,
                    onValueChange = { iText = it },
                    label = { Text("Relative Intensity I/I₀ (%)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fwhmText,
                    onValueChange = { fwhmText = it },
                    label = { Text("FWHM β (°) — optional") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val tt = XrdMathEngine.parseDouble(ttText) ?: peak.twoThetaDeg
                    val rel = XrdMathEngine.parseDouble(iText) ?: peak.relIntensity
                    val fw = XrdMathEngine.parseDouble(fwhmText)
                    onConfirm(tt, rel, fw)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun XrdImportXyDialog(
    onDismiss: () -> Unit,
    onPickFile: () -> Unit,
    onPasteImport: (String) -> Unit
) {
    var pasteText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import / Paste Raw XY Data", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onPickFile()
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("xrd_pick_xy_file_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick .xy / .txt / .csv File")
                }
                Text(
                    text = "Or paste two-column 2θ, Intensity data below:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pasteText,
                    onValueChange = { pasteText = it },
                    placeholder = { Text("10.0, 12.5\n25.28, 100.0\n37.80, 20.4\n48.05, 35.1") },
                    minLines = 5,
                    maxLines = 9,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("xrd_paste_xy_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onPasteImport(pasteText)
                    onDismiss()
                },
                enabled = pasteText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.testTag("xrd_paste_xy_confirm_button")
            ) { Text("Plot & Find Peaks") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
