package com.example.ui.calculators.tlc

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import java.util.Calendar
import java.util.Locale

private val TlcCyanAccent = Color(0xFF0284C7)

/**
 * Shared scientific background sections rendered inside the standardized `ToolScienceSheet`
 * (`!` button) across TLC Analyzer screens.
 */
val TlcScienceInfoSections: List<Pair<String, String>> = listOf(
    "1. Retention Factor (Rf)" to
        "Rf = (BaselineY − SpotY) / (BaselineY − SolventFrontY)\n\n" +
        "The Retention Factor (Rf) is the ratio of the distance traveled by a compound spot from the spotting baseline to the total distance traveled by the solvent front. Valid values span 0.00 to 1.00.",
    "2. Baseline & Solvent Front Calibration" to
        "Solvent Front (top, Rf = 1.00) < Spot < Baseline (bottom, Rf = 0.00)\n\n" +
        "Align the Baseline guide to the pencil spotting line near the bottom of your TLC plate and the Solvent Front guide to the top wetting edge before marking spots.",
    "3. Normal vs. Reverse Phase Polarity" to
        "Silica (Normal, SiO₂): Lower Rf = More Polar\nC18 (Reverse): Higher Rf = More Polar\n\n" +
        "On Normal-Phase Silica (SiO₂), polar compounds hydrogen-bond strongly with surface silanol (–SiOH) groups and travel slower (lower Rf). On Reverse-Phase C18, polar compounds elute faster with polar mobile phases (higher Rf).",
    "4. 3-Tier Densitometry & Conversion Tracking" to
        "Tier 1 (Ref-Calibrated): 1 − [I(SM_mix) / I(SM_ref)]\n" +
        "Tier 2 (t = 0m Baseline): 1 − [I(SM_t) / I(SM_t₀)]\n" +
        "Tier 3 (Approx. Ratio): I(Prod) / [I(Prod) + I(SM)]\n\n" +
        "Spotting a Reactant Ref lane on the same TLC plate with the same capillary volume enables calibrated conversion tracking by comparing integrated optical density (darkness × area) directly against the unconsumed reference.",
    "5. Automatic Elapsed Time Calculation" to
        "Each reaction profile stores a Reaction Start Time (t = 0m). Picking a plate's clock time and day offset (Same Day, +1d, +2d, or custom date) automatically calculates elapsed reaction time (e.g., t = 5h 56m) and keeps plates sorted chronologically."
)

/**
 * Interactive editor card for choosing a reaction profile's start date and clock time (`t = 0m`).
 */
@Composable
fun TlcReactionStartTimeField(
    reactionStartMillis: Long,
    onChange: (Long) -> Unit,
    firstPlateMillis: Long? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    fun openTimePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = reactionStartMillis }
        TimePickerDialog(
            context,
            { _, hour, minute ->
                val updated = TlcTimeUtils.buildTimestamp(
                    year = cal.get(Calendar.YEAR),
                    monthZeroBased = cal.get(Calendar.MONTH),
                    dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
                    hourOfDay = hour,
                    minute = minute
                )
                onChange(updated)
            },
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            true
        ).show()
    }

    fun openDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = reactionStartMillis }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val updated = TlcTimeUtils.buildTimestamp(
                    year = year,
                    monthZeroBased = month,
                    dayOfMonth = dayOfMonth,
                    hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                    minute = cal.get(Calendar.MINUTE)
                )
                onChange(updated)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = BackgroundLight,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = PrimaryPurple,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Reaction Start Time (t = 0m)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextDark
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = false,
                    onClick = { openDatePicker() },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = {
                        Text(
                            text = TlcTimeUtils.formatDateShort(reactionStartMillis),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("reaction_start_date_chip")
                )

                FilterChip(
                    selected = true,
                    onClick = { openTimePicker() },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = {
                        Text(
                            text = TlcTimeUtils.formatClockTime(reactionStartMillis),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                        selectedLabelColor = PrimaryPurple,
                        selectedLeadingIconColor = PrimaryPurple
                    ),
                    modifier = Modifier.testTag("reaction_start_time_chip")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TextButton(
                    onClick = {
                        onChange(TlcTimeUtils.truncateToMinute(System.currentTimeMillis()))
                    }
                ) {
                    Text(
                        text = "Set to Now",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryPurple
                    )
                }

                if (firstPlateMillis != null && firstPlateMillis > 0L) {
                    TextButton(
                        onClick = {
                            onChange(TlcTimeUtils.truncateToMinute(firstPlateMillis))
                        }
                    ) {
                        Text(
                            text = "Match 1st Plate (${TlcTimeUtils.formatClockTime(firstPlateMillis)})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = TlcCyanAccent
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dialog for setting or editing a TLC plate's clock time and day offset,
 * displaying live auto-calculated elapsed reaction time (`t = ...`) relative to [reactionStartMillis].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TlcPlateTimeEditorDialog(
    reactionStartMillis: Long,
    initialPlateMillis: Long,
    isEarliestPlate: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (newPlateMillis: Long, syncAsReactionStart: Boolean) -> Unit
) {
    val context = LocalContext.current
    val safeInitial = if (initialPlateMillis > 0L) initialPlateMillis else reactionStartMillis

    val initialCal = remember(safeInitial) {
        Calendar.getInstance().apply { timeInMillis = safeInitial }
    }
    var clockText by remember(safeInitial) {
        mutableStateOf(
            String.format(
                Locale.US,
                "%02d:%02d",
                initialCal.get(Calendar.HOUR_OF_DAY),
                initialCal.get(Calendar.MINUTE)
            )
        )
    }
    var selectedHour by remember(safeInitial) { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by remember(safeInitial) { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }
    var dayOffset by remember(reactionStartMillis, safeInitial) {
        mutableIntStateOf(TlcTimeUtils.computeDayOffset(reactionStartMillis, safeInitial))
    }
    var autoShiftedToNextDay by remember { mutableStateOf(false) }
    var syncAsStart by remember { mutableStateOf(false) }

    val parsedPair = remember(clockText) { TlcTimeUtils.parseClockTime(clockText) }
    val activeHour = parsedPair?.first ?: selectedHour
    val activeMinute = parsedPair?.second ?: selectedMinute

    val previewMillis = remember(reactionStartMillis, activeHour, activeMinute, dayOffset, syncAsStart) {
        if (syncAsStart) {
            TlcTimeUtils.resolvePlateTimestampWithDayOffset(
                startMillis = reactionStartMillis,
                hourOfDay = activeHour,
                minute = activeMinute,
                dayOffset = 0
            )
        } else {
            TlcTimeUtils.resolvePlateTimestampWithDayOffset(
                startMillis = reactionStartMillis,
                hourOfDay = activeHour,
                minute = activeMinute,
                dayOffset = dayOffset
            )
        }
    }

    val startClockLabel = remember(reactionStartMillis) {
        TlcTimeUtils.formatClockTime(reactionStartMillis)
    }
    val elapsedPreview = remember(reactionStartMillis, previewMillis, syncAsStart) {
        if (syncAsStart) {
            "t = 0m"
        } else {
            TlcTimeUtils.formatElapsedReactionTime(reactionStartMillis, previewMillis)
        }
    }
    val isInputInvalid = parsedPair == null

    fun applyPickedClockTime(hour: Int, minute: Int) {
        selectedHour = hour
        selectedMinute = minute
        clockText = String.format(Locale.US, "%02d:%02d", hour, minute)
        if (!syncAsStart && dayOffset == 0 && TlcTimeUtils.shouldSuggestNextDay(reactionStartMillis, hour, minute)) {
            dayOffset = 1
            autoShiftedToNextDay = true
        } else if (!TlcTimeUtils.shouldSuggestNextDay(reactionStartMillis, hour, minute)) {
            autoShiftedToNextDay = false
        }
    }

    fun openSystemTimePicker() {
        TimePickerDialog(
            context,
            { _, hour, minute -> applyPickedClockTime(hour, minute) },
            activeHour,
            activeMinute,
            true
        ).show()
    }

    fun openSystemDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = previewMillis }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val chosen = TlcTimeUtils.buildTimestamp(year, month, dayOfMonth, activeHour, activeMinute)
                dayOffset = TlcTimeUtils.computeDayOffset(reactionStartMillis, chosen)
                autoShiftedToNextDay = false
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Plate Sampling Time",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = clockText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isDigit() || it == ':' }.take(5)
                        clockText = filtered
                        val parsed = TlcTimeUtils.parseClockTime(filtered)
                        if (parsed != null) {
                            selectedHour = parsed.first
                            selectedMinute = parsed.second
                            if (!syncAsStart && dayOffset == 0 &&
                                TlcTimeUtils.shouldSuggestNextDay(reactionStartMillis, parsed.first, parsed.second)
                            ) {
                                dayOffset = 1
                                autoShiftedToNextDay = true
                            } else if (!TlcTimeUtils.shouldSuggestNextDay(reactionStartMillis, parsed.first, parsed.second)) {
                                autoShiftedToNextDay = false
                            }
                        }
                    },
                    label = { Text("Clock Time (24-hour HH:mm)") },
                    placeholder = { Text("e.g., 15:26") },
                    isError = isInputInvalid,
                    supportingText = if (isInputInvalid) {
                        { Text("Enter time as HH:mm (00:00–23:59)") }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    trailingIcon = {
                        IconButton(
                            onClick = { openSystemTimePicker() },
                            modifier = Modifier.testTag("plate_time_dialog_picker_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccessTime,
                                contentDescription = "Open Clock Time Picker",
                                tint = TlcCyanAccent
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plate_time_dialog_input")
                )

                // Compact Day-Offset selector (Same Day, +1d, +2d, or Date picker chip)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Sampling Day",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextDark
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0 to "Same Day", 1 to "+1d", 2 to "+2d").forEach { (offset, label) ->
                            FilterChip(
                                selected = !syncAsStart && dayOffset == offset,
                                enabled = !syncAsStart,
                                onClick = {
                                    dayOffset = offset
                                    autoShiftedToNextDay = false
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                )
                            )
                        }
                        FilterChip(
                            selected = !syncAsStart && dayOffset > 2,
                            enabled = !syncAsStart,
                            onClick = { openSystemDatePicker() },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = if (dayOffset > 2) "+${dayOffset}d" else "Date",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }

                // Live auto-calculated elapsed time readout
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TlcCyanAccent.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, TlcCyanAccent.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Auto-calculated: $elapsedPreview (from $startClockLabel start)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = TlcCyanAccent
                        )
                        Text(
                            text = TlcTimeUtils.formatDateAndTime(previewMillis),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (autoShiftedToNextDay && !syncAsStart) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEF3C7),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Selected +1d (next day) because ${String.format(Locale.US, "%02d:%02d", activeHour, activeMinute)} is earlier than the $startClockLabel start.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF92400E)
                            )
                        }
                    }
                }

                if (isEarliestPlate) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = syncAsStart,
                            onCheckedChange = { checked ->
                                syncAsStart = checked
                                if (checked) {
                                    dayOffset = 0
                                    autoShiftedToNextDay = false
                                }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = PrimaryPurple)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Update reaction start (t = 0m) to match & recalculate all plates",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(previewMillis, syncAsStart) },
                enabled = !isInputInvalid,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.testTag("plate_time_dialog_confirm_button")
            ) {
                Text("Apply Time", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
