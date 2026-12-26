package com.example.ui.calculators.unitconverter

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark

@Composable
fun MultiUnitConverterSection(
    category: UnitCategory,
    sets: List<MultiUnitSet>,
    activeSet: MultiUnitSet?,
    activeUnitSymbol: String,
    displayValues: Map<String, String>,
    baseReference: String,
    onSelectSet: (String) -> Unit,
    onInputChanged: (unitSymbol: String, value: String) -> Unit,
    onCreateSetClick: () -> Unit,
    onEditSetClick: (MultiUnitSet) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    val copyUnitValue: (String, String) -> Unit = { value, symbol ->
        val payload = value.ifEmpty { "0" }
        clipboardManager.setText(AnnotatedString("$payload $symbol"))
        Toast.makeText(context, "Copied $payload $symbol", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("multi_unit_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Preset Chips Row + "+ New Set"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            sets.forEach { set ->
                val isSelected = activeSet?.id == set.id
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectSet(set.id) },
                    label = {
                        Text(
                            text = set.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = PrimaryPurple
                    ),
                    modifier = Modifier.testTag("multi_set_chip_${set.id}")
                )
            }

            AssistChip(
                onClick = onCreateSetClick,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = PrimaryPurple
                    )
                },
                label = {
                    Text(
                        text = "New Set",
                        color = PrimaryPurple,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                },
                border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.5f)),
                modifier = Modifier.testTag("multi_set_new_button")
            )
        }

        if (activeSet == null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "No Multi-Unit Sets Yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Text(
                        text = "Create a custom set of units for ${category.categoryName} to convert them all simultaneously.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = onCreateSetClick,
                        modifier = Modifier.testTag("empty_state_new_set_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create New Set")
                    }
                }
            }
        } else {
            // Active Set Header + Edit Set Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeSet.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Edit any unit below to convert all ${activeSet.unitSymbols.size} simultaneously",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = { onEditSetClick(activeSet) },
                    modifier = Modifier.testTag("edit_active_set_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = PrimaryPurple
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Edit Set",
                        color = PrimaryPurple,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            // Simultaneous Bidirectional Unit Cards
            val unitsBySymbol = remember(category) { category.units.associateBy { it.symbol } }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                activeSet.unitSymbols.forEach { symbol ->
                    val unit = unitsBySymbol[symbol] ?: return@forEach
                    val isActive = unit.symbol == activeUnitSymbol
                    val valueText = displayValues[unit.symbol].orEmpty()

                    MultiUnitCard(
                        unit = unit,
                        valueText = valueText,
                        isActive = isActive,
                        onValueChange = { onInputChanged(unit.symbol, it) },
                        onCopyClick = { copyUnitValue(valueText, unit.symbol) }
                    )
                }
            }

            // Base Unit Reference Card (consistent with Standard mode)
            if (baseReference.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Base Unit Reference",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryPurple
                        )
                        Text(
                            text = baseReference,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiUnitCard(
    unit: ConversionUnit,
    valueText: String,
    isActive: Boolean,
    onValueChange: (String) -> Unit,
    onCopyClick: () -> Unit
) {
    val containerColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = if (isActive) {
        BorderStroke(1.5.dp, PrimaryPurple)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("multi_unit_card_${unit.symbol}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.widthIn(min = 78.dp, max = 108.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = unit.symbol,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isActive) PrimaryPurple else TextDark,
                        maxLines = 1
                    )
                    if (isActive) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = PrimaryPurple.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Active",
                                style = MaterialTheme.typography.labelSmall,
                                color = PrimaryPurple,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = unit.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedTextField(
                value = valueText,
                onValueChange = onValueChange,
                placeholder = { Text("0") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    color = TextDark
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("multi_unit_input_${unit.symbol}")
            )

            IconButton(
                onClick = onCopyClick,
                modifier = Modifier.testTag("multi_unit_copy_${unit.symbol}")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy ${unit.symbol} value",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MultiUnitSetEditorSheet(
    category: UnitCategory,
    existingSet: MultiUnitSet?,
    onDismiss: () -> Unit,
    onSave: (name: String, unitSymbols: List<String>) -> Unit,
    onDelete: ((setId: String) -> Unit)? = null
) {
    val isEditing = existingSet != null
    var setName by remember(existingSet) { mutableStateOf(existingSet?.name.orEmpty()) }
    var selectedSymbols by remember(existingSet, category) {
        mutableStateOf(
            existingSet?.unitSymbols ?: category.units.take(3).map { it.symbol }
        )
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val canSave = setName.isNotBlank() && selectedSymbols.size >= 2

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (isEditing) "Edit Unit Set" else "New Unit Set",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextDark
            )

            OutlinedTextField(
                value = setName,
                onValueChange = { setName = it },
                label = { Text("Set Name") },
                placeholder = { Text("e.g., Metric & Imperial Length") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("unit_set_name_input")
            )

            // Unit selection chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Select Units (${selectedSymbols.size} selected • min 2)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryPurple
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    category.units.forEach { unit ->
                        val selected = unit.symbol in selectedSymbols
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedSymbols = if (selected) {
                                    selectedSymbols.filterNot { it == unit.symbol }
                                } else {
                                    selectedSymbols + unit.symbol
                                }
                            },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = { Text("${unit.symbol} (${unit.name})", maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = PrimaryPurple
                            ),
                            modifier = Modifier.testTag("editor_unit_chip_${unit.symbol}")
                        )
                    }
                }
            }

            // Reorder & remove selected units
            if (selectedSymbols.isNotEmpty()) {
                val unitsBySymbol = remember(category) { category.units.associateBy { it.symbol } }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Display Order",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = TextDark
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            selectedSymbols.forEachIndexed { index, symbol ->
                                val unit = unitsBySymbol[symbol]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${index + 1}. ${unit?.symbol ?: symbol}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextDark,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (index > 0) {
                                                val mutable = selectedSymbols.toMutableList()
                                                val item = mutable.removeAt(index)
                                                mutable.add(index - 1, item)
                                                selectedSymbols = mutable
                                            }
                                        },
                                        enabled = index > 0
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowUpward,
                                            contentDescription = "Move $symbol up",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (index < selectedSymbols.lastIndex) {
                                                val mutable = selectedSymbols.toMutableList()
                                                val item = mutable.removeAt(index)
                                                mutable.add(index + 1, item)
                                                selectedSymbols = mutable
                                            }
                                        },
                                        enabled = index < selectedSymbols.lastIndex
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDownward,
                                            contentDescription = "Move $symbol down",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            selectedSymbols = selectedSymbols.filterNot { it == symbol }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove $symbol",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (index < selectedSymbols.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                }
                            }
                        }
                    }
                }
            }

            if (!canSave) {
                Text(
                    text = "Enter a set name and select at least 2 units.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isEditing && onDelete != null) {
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("editor_delete_set_button")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Delete")
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { onSave(setName.trim(), selectedSymbols) },
                        enabled = canSave,
                        modifier = Modifier.testTag("editor_save_set_button")
                    ) {
                        Text("Save Set")
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && existingSet != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Unit Set?") },
            text = { Text("Remove \"${existingSet.name}\" from ${category.categoryName}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existingSet.id)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_set_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
