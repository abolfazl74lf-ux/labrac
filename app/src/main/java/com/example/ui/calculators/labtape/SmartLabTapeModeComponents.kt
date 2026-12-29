package com.example.ui.calculators.labtape

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs

/**
 * Represents a selectable physical output exported from a calculator back to Smart Lab Tape.
 */
data class TapeOutputOption(
    val label: String,
    val expression: String,
    val value: Double,
    val unit: String = "none"
) {
    fun toImportResult(): TapeImportResult = TapeImportResult(
        label = label,
        expression = expression,
        value = value,
        unit = unit
    )
}

/**
 * Compact numeric formatter with clean precision for Tape Mode previews and CTA labels.
 */
fun formatTapePreviewValue(value: Double): String {
    if (!value.isFinite()) return if (value.isNaN()) "—" else if (value > 0) "∞" else "-∞"
    if (value == 0.0) return "0"
    val absVal = abs(value)
    return if (absVal >= 1e6 || absVal < 1e-3) {
        String.format(Locale.US, "%.4e", value)
            .replace("e+0", "e")
            .replace("e+", "e")
    } else {
        BigDecimal.valueOf(value)
            .setScale(4, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }
}

/**
 * Formats a unit suffix for display (omits empty or "none").
 */
fun formatTapeUnitSuffix(unit: String?): String {
    val clean = unit?.trim().orEmpty()
    return if (clean.isEmpty() || clean.equals("none", ignoreCase = true) || clean.equals("null", ignoreCase = true)) {
        ""
    } else {
        " $clean"
    }
}

/**
 * Writes a [TapeImportResult] into the previous back stack entry's [androidx.lifecycle.SavedStateHandle]
 * (or navigates to Smart Lab Tape if opened standalone) and pops back.
 */
fun returnTapeImportResult(
    navController: NavController?,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null,
    result: TapeImportResult
) {
    val resolvedUnit = resolveTapeUnit(result.unit, result.label)
    val tapeEntry = navController?.let { nc ->
        runCatching { nc.getBackStackEntry("smart_lab_tape_calculator?tapeId={tapeId}") }.getOrNull()
            ?: runCatching { nc.getBackStackEntry("smart_lab_tape_calculator/{tapeId}") }.getOrNull()
    }
    if (tapeEntry != null && navController != null) {
        val handle = tapeEntry.savedStateHandle
        handle["importedLabel"] = result.label
        handle["importedUnit"] = resolvedUnit
        if (result.value != null && result.value.isFinite()) {
            handle["importedValue"] = result.value
        } else {
            handle.remove<Double>("importedValue")
        }
        // Set importedFormula last so the SavedStateHandle collector sees label, unit, and value ready.
        handle["importedFormula"] = result.expression
        navController.popBackStack(tapeEntry.destination.id, inclusive = false)
    } else if (navController?.previousBackStackEntry != null) {
        val handle = navController.previousBackStackEntry?.savedStateHandle
        handle?.set("importedLabel", result.label)
        handle?.set("importedUnit", resolvedUnit)
        if (result.value != null && result.value.isFinite()) {
            handle?.set("importedValue", result.value)
        } else {
            handle?.remove<Double>("importedValue")
        }
        // Set importedFormula last so the SavedStateHandle collector sees label, unit, and value ready.
        handle?.set("importedFormula", result.expression)
        navController.popBackStack()
    } else if (navController != null) {
        val handle = navController.currentBackStackEntry?.savedStateHandle
        handle?.set("importedLabel", result.label)
        handle?.set("importedUnit", resolvedUnit)
        if (result.value != null && result.value.isFinite()) {
            handle?.set("importedValue", result.value)
        } else {
            handle?.remove<Double>("importedValue")
        }
        handle?.set("importedFormula", result.expression)
        navController.navigate("smart_lab_tape_calculator")
    } else {
        onSendToTape?.invoke(result.label, result.expression)
    }
}

/**
 * Compact badge placed in a calculator TopAppBar when opened from Smart Lab Tape
 * so titles stay crisp without truncating.
 */
@Composable
fun SmartLabTapeTopBarBadge(
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.testTag("tape_mode_topbar_badge"),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Text(
            text = "Tape",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

/**
 * Compact Material 3 banner shown at the top of a calculator when launched in Smart Lab Tape Mode.
 */
@Composable
fun SmartLabTapeModeBanner(
    hint: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("smart_lab_tape_mode_banner"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Calculate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Smart Lab Tape Mode",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    lineHeight = 16.sp
                )
            }
        }
    }
}

/**
 * Sticky bottom CTA bar for returning a single computed output back to Smart Lab Tape.
 */
@Composable
fun SmartLabTapeReturnBar(
    enabled: Boolean,
    previewText: String,
    onReturn: () -> Unit,
    modifier: Modifier = Modifier,
    buttonText: String = "Calculate & Return to Tape"
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (previewText.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (enabled) "Ready to import" else "Enter valid inputs",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = if (enabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = if (enabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
                Button(
                    onClick = onReturn,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("action_return_to_tape"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = buttonText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Sticky bottom CTA bar supporting 1+ distinct physical outputs from the active calculator tab.
 * When 2 or more outputs are provided, a compact 1-row horizontally scrollable chip strip lets
 * the user pick exactly which value (with matching unit) to import into Smart Lab Tape.
 */
@Composable
fun SmartLabTapeReturnBar(
    options: List<TapeOutputOption>,
    onReturn: (TapeOutputOption) -> Unit,
    modifier: Modifier = Modifier,
    selectionKey: Any = options.map { it.label },
    emptyHint: String = "Enter valid inputs to return a value"
) {
    val validOptions = remember(options) {
        options.filter { it.value.isFinite() }
    }
    var selectedIndex by remember(selectionKey) { mutableIntStateOf(0) }
    val safeIndex = if (validOptions.isEmpty()) 0 else selectedIndex.coerceIn(0, validOptions.lastIndex)
    val selected = validOptions.getOrNull(safeIndex)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (validOptions.size >= 2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        validOptions.forEachIndexed { idx, option ->
                            val isSelected = idx == safeIndex
                            val chipValue = formatTapePreviewValue(option.value) + formatTapeUnitSuffix(option.unit)
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedIndex = idx },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tape_output_chip_$idx"),
                                leadingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                label = {
                                    Text(
                                        text = "${option.label}: $chipValue",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                } else {
                    val previewText = if (selected != null) {
                        "${selected.label} = ${formatTapePreviewValue(selected.value)}${formatTapeUnitSuffix(selected.unit)}"
                    } else {
                        emptyHint
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (selected != null) "Ready to import" else "Incomplete",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = if (selected != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }

                val ctaLabel = if (selected != null) {
                    val formattedVal = formatTapePreviewValue(selected.value)
                    val unitSuffix = formatTapeUnitSuffix(selected.unit)
                    "Return ${selected.label} ($formattedVal$unitSuffix) to Tape"
                } else {
                    "Calculate & Return to Tape"
                }

                Button(
                    onClick = { if (selected != null) onReturn(selected) },
                    enabled = selected != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("action_return_to_tape"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = ctaLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
