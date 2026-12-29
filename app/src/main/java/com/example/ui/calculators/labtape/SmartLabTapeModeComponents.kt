package com.example.ui.calculators.labtape

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.data.calctape.CalcTapeEntity
import com.example.data.db.DatabaseProvider
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
 * Uses scientific notation strictly for magnitudes `< 0.001` or `>= 1e5`.
 */
fun formatTapePreviewValue(value: Double): String =
    SmartLabTapeCoordinator.formatTapeNumber(value)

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
 * Writes a [TapeImportResult] into the active Smart Lab Tape back stack entry's
 * [androidx.lifecycle.SavedStateHandle] (supporting both `lab_tape_detail` and
 * `smart_lab_tape_calculator` routes) and pops straight back.
 */
fun returnTapeImportResult(
    navController: NavController?,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null,
    result: TapeImportResult
) {
    val cleanLabel = TapeUnitConverter.cleanImportedStepTitle(result.label)
    val resolvedUnit = resolveTapeUnit(result.unit, result.label)
    val tapeEntry = navController?.let { nc ->
        runCatching {
            nc.getBackStackEntry("lab_tape_detail/{tapeId}?stepLabel={stepLabel}&formula={formula}&toolName={toolName}&paramsJson={paramsJson}&finalResult={finalResult}")
        }.getOrNull()
            ?: runCatching { nc.getBackStackEntry("smart_lab_tape_calculator?tapeId={tapeId}") }.getOrNull()
            ?: runCatching { nc.getBackStackEntry("smart_lab_tape_calculator/{tapeId}") }.getOrNull()
            ?: runCatching { nc.getBackStackEntry("smart_tape_calculator?tapeId={tapeId}") }.getOrNull()
    }
    if (tapeEntry != null && navController != null) {
        val handle = tapeEntry.savedStateHandle
        handle["importedLabel"] = cleanLabel
        handle["importedUnit"] = resolvedUnit
        if (result.value != null && result.value.isFinite()) {
            handle["importedValue"] = result.value
        } else {
            handle.remove<Double>("importedValue")
        }
        // Set importedFormula last so the SavedStateHandle collector sees label, unit, and value ready.
        handle["importedFormula"] = result.expression
        navController.popBackStack(tapeEntry.destination.id, inclusive = false)
    } else if (navController?.previousBackStackEntry != null &&
        navController.previousBackStackEntry?.destination?.route?.let {
            it.startsWith("lab_tape_detail") || it.startsWith("smart_lab_tape_calculator") || it.startsWith("smart_tape_calculator")
        } == true
    ) {
        val handle = navController.previousBackStackEntry?.savedStateHandle
        handle?.set("importedLabel", cleanLabel)
        handle?.set("importedUnit", resolvedUnit)
        if (result.value != null && result.value.isFinite()) {
            handle?.set("importedValue", result.value)
        } else {
            handle?.remove<Double>("importedValue")
        }
        handle?.set("importedFormula", result.expression)
        navController.popBackStack()
    } else if (onSendToTape != null) {
        onSendToTape(cleanLabel, result.expression)
    }
}

/**
 * Resolves whether the current screen was launched in Smart Lab Tape Mode (`importMode=true`).
 */
@Composable
private fun rememberEffectiveTapeMode(explicitTapeMode: Boolean?): Boolean {
    val navController = LocalLabNavController.current
    if (explicitTapeMode != null) return explicitTapeMode
    return navController?.currentBackStackEntry?.arguments?.getBoolean("importMode") == true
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
 * Sticky bottom CTA bar for returning or sending a single computed output to Smart Lab Tape.
 * - When `isTapeMode == true`: instant 1-tap return (`"← Return ... to Tape"`).
 * - When `isTapeMode == false`: opens [SendToTapeBottomSheet] to start a new Tape or append to a saved/active session.
 */
@Composable
fun SmartLabTapeReturnBar(
    enabled: Boolean,
    previewText: String,
    onReturn: () -> Unit,
    modifier: Modifier = Modifier,
    buttonText: String = "Calculate & Return to Tape",
    standaloneButtonText: String? = null,
    isTapeMode: Boolean? = null,
    importResult: TapeImportResult? = null,
    navController: NavController? = null
) {
    val effectiveTapeMode = rememberEffectiveTapeMode(isTapeMode)
    val effectiveNavController = navController ?: LocalLabNavController.current
    var showSendSheet by remember { mutableStateOf(false) }

    val displayButtonText = if (effectiveTapeMode) {
        buttonText
    } else if (standaloneButtonText != null) {
        standaloneButtonText
    } else if (importResult != null && enabled) {
        val cleanName = TapeUnitConverter.cleanImportedStepTitle(importResult.label)
        val valText = importResult.value?.let { formatTapePreviewValue(it) } ?: ""
        val unitSuffix = formatTapeUnitSuffix(importResult.unit)
        if (valText.isNotEmpty()) {
            "Send $cleanName ($valText$unitSuffix) to Smart Lab Tape"
        } else {
            "Send $cleanName to Smart Lab Tape"
        }
    } else {
        buttonText
            .replace(Regex("""^Return\s+"""), "Send ")
            .replace(Regex("""\s+to Tape$"""), " to Smart Lab Tape")
            .replace("Calculate & Return to Tape", "Send to Smart Lab Tape")
    }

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
                            text = if (enabled) {
                                if (effectiveTapeMode) "Ready to import" else "Ready to send"
                            } else {
                                "Enter valid inputs"
                            },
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
                    onClick = {
                        if (effectiveTapeMode) {
                            onReturn()
                        } else if (importResult != null) {
                            showSendSheet = true
                        } else {
                            onReturn()
                        }
                    },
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
                        imageVector = if (effectiveTapeMode) {
                            Icons.AutoMirrored.Filled.ArrowBack
                        } else {
                            Icons.AutoMirrored.Filled.Send
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = displayButtonText,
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

    if (showSendSheet && importResult != null) {
        SendToTapeBottomSheet(
            result = importResult,
            navController = effectiveNavController,
            onDismiss = { showSendSheet = false }
        )
    }
}

/**
 * Sticky bottom CTA bar supporting 1+ distinct physical outputs from the active calculator tab.
 * Works identically in both Tape Mode (instant return) and Standalone Mode (opens [SendToTapeBottomSheet]).
 */
@Composable
fun SmartLabTapeReturnBar(
    options: List<TapeOutputOption>,
    onReturn: (TapeOutputOption) -> Unit,
    modifier: Modifier = Modifier,
    selectionKey: Any = options.map { it.label },
    emptyHint: String = "Enter valid inputs to return a value",
    isTapeMode: Boolean? = null,
    navController: NavController? = null
) {
    val effectiveTapeMode = rememberEffectiveTapeMode(isTapeMode)
    val effectiveNavController = navController ?: LocalLabNavController.current
    var showSendSheet by remember { mutableStateOf(false) }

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
                            val chipLabel = TapeUnitConverter.cleanImportedStepTitle(option.label)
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
                                        text = "$chipLabel: $chipValue",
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
                        val cleanLabel = TapeUnitConverter.cleanImportedStepTitle(selected.label)
                        "$cleanLabel = ${formatTapePreviewValue(selected.value)}${formatTapeUnitSuffix(selected.unit)}"
                    } else {
                        emptyHint
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (selected != null) {
                                if (effectiveTapeMode) "Ready to import" else "Ready to send"
                            } else {
                                "Incomplete"
                            },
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
                    val cleanLabel = TapeUnitConverter.cleanImportedStepTitle(selected.label)
                    val formattedVal = formatTapePreviewValue(selected.value)
                    val unitSuffix = formatTapeUnitSuffix(selected.unit)
                    if (effectiveTapeMode) {
                        "Return $cleanLabel ($formattedVal$unitSuffix) to Tape"
                    } else {
                        "Send $cleanLabel ($formattedVal$unitSuffix) to Smart Lab Tape"
                    }
                } else {
                    if (effectiveTapeMode) "Calculate & Return to Tape" else "Send to Smart Lab Tape"
                }

                Button(
                    onClick = {
                        if (selected != null) {
                            if (effectiveTapeMode) {
                                onReturn(selected)
                            } else {
                                showSendSheet = true
                            }
                        }
                    },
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
                        imageVector = if (effectiveTapeMode) {
                            Icons.AutoMirrored.Filled.ArrowBack
                        } else {
                            Icons.AutoMirrored.Filled.Send
                        },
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

    if (showSendSheet && selected != null) {
        SendToTapeBottomSheet(
            result = selected.toImportResult(),
            navController = effectiveNavController,
            onDismiss = { showSendSheet = false }
        )
    }
}

/**
 * Material 3 bottom sheet shown when sending a standalone calculator result to Smart Lab Tape,
 * letting the user start a new Tape session (as R1) or append to an active/saved Tape (as Rn).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendToTapeBottomSheet(
    result: TapeImportResult,
    navController: NavController?,
    onDismiss: () -> Unit,
    onSent: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember(context) { DatabaseProvider.getDatabase(context.applicationContext).calcTapeDao() }
    val savedTapes by remember(dao) { dao.getAllTapes() }.collectAsState(initial = emptyList())
    val activeSession by SmartLabTapeCoordinator.activeUnsavedSession.collectAsState()
    var isWorking by remember { mutableStateOf(false) }

    val cleanLabel = TapeUnitConverter.cleanImportedStepTitle(result.label)
    val resolvedUnit = resolveTapeUnit(result.unit, result.label)
    val previewVal = result.value?.takeIf { it.isFinite() }?.let { formatTapePreviewValue(it) } ?: "—"
    val unitSuffix = formatTapeUnitSuffix(resolvedUnit)
    val dateFormatter = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = { if (!isWorking) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("send_to_tape_bottom_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Send to Smart Lab Tape",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Choose a calculation tape to store this step",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isWorking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            // Preview pill of exact value & unit being sent
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = cleanLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "$previewVal$unitSuffix",
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 1. Primary Action: Start New Calculation Tape
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(enabled = !isWorking) {
                        isWorking = true
                        scope.launch {
                            val newId = SmartLabTapeCoordinator.createNewTapeWithResult(context, result)
                            isWorking = false
                            onDismiss()
                            onSent?.invoke(newId)
                            navController?.navigate("lab_tape_detail/$newId")
                        }
                    }
                    .testTag("send_to_new_tape_button")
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
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "+ Start New Calculation Tape",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Saves this step as R1 and opens Smart Lab Tape",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // 2. Optional Current Active Unsaved Session
            activeSession?.let { active ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(enabled = !isWorking) {
                            isWorking = true
                            scope.launch {
                                val tapeId = SmartLabTapeCoordinator.appendToActiveSessionAndSave(context, result)
                                isWorking = false
                                onDismiss()
                                onSent?.invoke(tapeId)
                                navController?.navigate("lab_tape_detail/$tapeId")
                            }
                        }
                        .testTag("send_to_active_tape_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Current Active Session (${active.stepCount} ${if (active.stepCount == 1) "step" else "steps"})",
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Append as R${active.stepCount + 1}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // 3. Archived / Saved Calculation Tapes Section
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = "Append to Saved Calculation Tape",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            if (savedTapes.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No saved calculation tapes yet. Start a new tape above to begin your workflow.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 4.dp)
                ) {
                    items(savedTapes, key = { it.id }) { tape ->
                        SavedTapeTargetRow(
                            tape = tape,
                            dateLabel = dateFormatter.format(Date(tape.timestamp)),
                            enabled = !isWorking,
                            onClick = {
                                isWorking = true
                                scope.launch {
                                    val targetId = SmartLabTapeCoordinator.appendToSavedTapeWithResult(
                                        context = context,
                                        tapeId = tape.id,
                                        result = result
                                    )
                                    isWorking = false
                                    onDismiss()
                                    onSent?.invoke(targetId)
                                    navController?.navigate("lab_tape_detail/$targetId")
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedTapeTargetRow(
    tape: CalcTapeEntity,
    dateLabel: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val count = tape.steps.size
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("send_to_saved_tape_${tape.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tape.title.ifBlank { "Untitled Session" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$count ${if (count == 1) "step" else "steps"} · $dateLabel · Append as R${count + 1}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
