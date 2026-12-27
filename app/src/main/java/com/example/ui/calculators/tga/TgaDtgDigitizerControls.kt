package com.example.ui.calculators.tga

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.dp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import java.util.Locale

/**
 * Clean 2×2 Axis Bound tile ensuring label and numeric value never clip with ellipsis.
 */
@Composable
fun TgaBoundFieldTile(
    label: String,
    valueText: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, OutlineColor),
        modifier = modifier
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = TextDark,
                    maxLines = 1
                )
            }
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Edit $label",
                tint = PrimaryPurple.copy(alpha = 0.78f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Compact bar displaying the currently selected traced node with edit/delete/dismiss actions.
 */
@Composable
fun TgaSelectedPointBar(
    point: TgaDtgPoint,
    yUnit: TgaDtgYUnit,
    initialMassMg: Double,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = PrimaryPurple.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tga_selected_point_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Selected Trace Point",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = PrimaryPurple
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "T = %.1f °C · %.2f %s",
                        point.temperatureC,
                        point.displayY(yUnit, initialMassMg),
                        yUnit.unitSuffix
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = TextDark
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.testTag("tga_edit_selected_point")) {
                Icon(Icons.Default.Edit, contentDescription = "Edit point", tint = PrimaryPurple)
            }
            IconButton(onClick = onDelete, modifier = Modifier.testTag("tga_delete_selected_point")) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete point", tint = Color(0xFFDC2626))
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Dismiss selection")
            }
        }
    }
}

@Composable
fun TgaAxisBoundDialog(
    field: TgaAxisBoundField,
    yUnit: TgaDtgYUnit,
    currentValue: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    var input by remember(field, currentValue) {
        mutableStateOf(TgaDtgEngine.formatCompact(currentValue, 2))
    }
    val parsed = input.replace(",", ".").toDoubleOrNull()
    val isValid = parsed != null && parsed.isFinite()
    val unitLabel = if (field == TgaAxisBoundField.T_MIN || field == TgaAxisBoundField.T_MAX) {
        "°C"
    } else {
        yUnit.unitSuffix
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${field.title}", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("${field.title} ($unitLabel)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = input.isNotBlank() && !isValid,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tga_bound_dialog_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { parsed?.let(onConfirm) },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.testTag("tga_bound_dialog_save")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun TgaCsvImportDialog(
    yUnit: TgaDtgYUnit,
    onDismiss: () -> Unit,
    onPickFile: () -> Unit,
    onImportText: (String) -> Unit
) {
    var pasted by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import / Paste TGA Data", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste two-column Temperature (°C) & ${yUnit.label} data. Headers are auto-skipped; comma, tab, semicolon, or space delimiters are supported.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onPickFile,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tga_pick_csv_file_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Choose .csv / .txt / .xy File")
                }
                OutlinedTextField(
                    value = pasted,
                    onValueChange = { pasted = it },
                    label = { Text("Or paste raw rows here") },
                    placeholder = { Text("Temp_C, Weight_Pct\n25, 100.0\n100, 96.4\n350, 62.1") },
                    minLines = 5,
                    maxLines = 8,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tga_paste_csv_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImportText(pasted) },
                enabled = pasted.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.testTag("tga_import_csv_confirm_button")
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun TgaPointEditDialog(
    point: TgaDtgPoint,
    yUnit: TgaDtgYUnit,
    initialMassMg: Double,
    onDismiss: () -> Unit,
    onSave: (temperatureC: Double, displayY: Double) -> Unit,
    onDelete: () -> Unit
) {
    var tempText by remember(point.id) { mutableStateOf(String.format(Locale.US, "%.2f", point.temperatureC)) }
    var yText by remember(point.id) { mutableStateOf(String.format(Locale.US, "%.2f", point.displayY(yUnit, initialMassMg))) }
    val tVal = tempText.replace(",", ".").toDoubleOrNull()
    val yVal = yText.replace(",", ".").toDoubleOrNull()
    val valid = tVal != null && yVal != null && tVal.isFinite() && yVal.isFinite()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Thermogram Point", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = tempText,
                    onValueChange = { tempText = it },
                    label = { Text("Temperature (°C)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = yText,
                    onValueChange = { yText = it },
                    label = { Text("${yUnit.label} (${yUnit.unitSuffix})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(2.dp))
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFDC2626))
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete Point")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (tVal != null && yVal != null) onSave(tVal, yVal) },
                enabled = valid,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
