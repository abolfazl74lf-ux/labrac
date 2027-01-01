package com.example.ui.wellness.timetracker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import com.example.ui.wellness.timetracker.data.TimeTrackerConstants
import java.util.concurrent.TimeUnit

internal enum class AddSheetMode(val label: String) {
    TASK("New Task"),
    PROJECT("New Project")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddTaskOrProjectBottomSheet(
    initialMode: AddSheetMode,
    projects: List<ResearchProjectEntity>,
    onDismiss: () -> Unit,
    onCreateTask: (projectId: Long, title: String, estimatedMinutes: Int?, pinned: Boolean) -> Unit,
    onCreateProject: (title: String, category: String, targetHours: Float, deadlineMillis: Long?, colorHex: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mode by remember { mutableStateOf(if (projects.isEmpty()) AddSheetMode.PROJECT else initialMode) }

    // Task fields
    var taskTitle by remember { mutableStateOf("") }
    var selectedProjectId by remember(projects) { mutableStateOf(projects.firstOrNull()?.id ?: -1L) }
    var estimatedMinutesText by remember { mutableStateOf("") }
    var pinForQuickAccess by remember { mutableStateOf(true) }

    // Project fields
    var projectTitle by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(TimeTrackerConstants.PROJECT_CATEGORIES.first()) }
    var targetHoursText by remember { mutableStateOf("20") }
    var deadlineDaysText by remember { mutableStateOf("14") }
    var selectedColorHex by remember { mutableStateOf(TimeTrackerPalette.ProjectColorOptions.first()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Segmented mode toggle inside the sheet
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AddSheetMode.entries.forEach { option ->
                        val selected = mode == option
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) TimeTrackerPalette.PurplePrimary else Color.Transparent)
                                .clickable(role = Role.Tab) { mode = option }
                                .testTag("add_sheet_mode_${option.name}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (mode == AddSheetMode.TASK) {
                if (projects.isEmpty()) {
                    Text(
                        text = "Create a project first so your tasks can be tracked and forecasted under it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { mode = AddSheetMode.PROJECT },
                        colors = ButtonDefaults.buttonColors(containerColor = TimeTrackerPalette.PurplePrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Create First Project", fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedTextField(
                        value = taskTitle,
                        onValueChange = { taskTitle = it },
                        label = { Text("Task Name") },
                        placeholder = { Text("e.g., Literature Review, XRD Peak Fitting") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_task_title_input")
                    )

                    Text(
                        text = "Project",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        projects.forEach { proj ->
                            FilterChip(
                                selected = selectedProjectId == proj.id,
                                onClick = { selectedProjectId = proj.id },
                                label = { Text(proj.title, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = estimatedMinutesText,
                        onValueChange = { estimatedMinutesText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Estimated Minutes (optional)") },
                        placeholder = { Text("e.g., 45") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pin for Quick-Log",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                            )
                            Text(
                                text = "Shows in Quick Settings overlay & home widget",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = pinForQuickAccess,
                            onCheckedChange = { pinForQuickAccess = it }
                        )
                    }

                    Button(
                        onClick = {
                            if (taskTitle.isNotBlank() && selectedProjectId > 0L) {
                                onCreateTask(
                                    selectedProjectId,
                                    taskTitle.trim(),
                                    estimatedMinutesText.toIntOrNull(),
                                    pinForQuickAccess
                                )
                            }
                        },
                        enabled = taskTitle.isNotBlank() && selectedProjectId > 0L,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TimeTrackerPalette.PurplePrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("add_task_submit_btn")
                    ) {
                        Text("Save Task", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                OutlinedTextField(
                    value = projectTitle,
                    onValueChange = { projectTitle = it },
                    label = { Text("Project Title") },
                    placeholder = { Text("e.g., Thesis Chapter 2, Catalyst Synthesis") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_project_title_input")
                )

                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TimeTrackerConstants.PROJECT_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = targetHoursText,
                        onValueChange = { targetHoursText = it },
                        label = { Text("Target Hours") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = deadlineDaysText,
                        onValueChange = { deadlineDaysText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Deadline (days)") },
                        placeholder = { Text("Optional") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "Accent Color",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TimeTrackerPalette.ProjectColorOptions.forEach { hex ->
                        val color = parseProjectColor(hex)
                        val isSelected = selectedColorHex == hex
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { selectedColorHex = hex }
                        )
                    }
                }

                Button(
                    onClick = {
                        val targetHrs = targetHoursText.trim().replace(',', '.').toFloatOrNull() ?: 10f
                        val deadlineDays = deadlineDaysText.toLongOrNull()?.takeIf { it > 0L }
                        val deadlineMillis = deadlineDays?.let {
                            System.currentTimeMillis() + TimeUnit.DAYS.toMillis(it)
                        }
                        if (projectTitle.isNotBlank()) {
                            onCreateProject(
                                projectTitle.trim(),
                                selectedCategory,
                                targetHrs.coerceAtLeast(0.5f),
                                deadlineMillis,
                                selectedColorHex
                            )
                        }
                    },
                    enabled = projectTitle.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TimeTrackerPalette.PurplePrimary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("add_project_submit_btn")
                ) {
                    Text("Create Project", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.heightIn(min = 8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DistractionReasonBottomSheet(
    currentReason: String?,
    onDismiss: () -> Unit,
    onSelectReason: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Log Distraction / Idle Time",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Choose a reason so your Focus Efficiency % and Excel report stay accurate.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            TimeTrackerConstants.PAUSE_REASONS.forEach { reason ->
                val isSelected = currentReason == reason
                OutlinedButton(
                    onClick = { onSelectReason(reason) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) TimeTrackerPalette.Rose else MaterialTheme.colorScheme.outlineVariant
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isSelected) TimeTrackerPalette.Rose.copy(alpha = 0.12f) else Color.Transparent,
                        contentColor = if (isSelected) TimeTrackerPalette.Rose else MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("distraction_reason_$reason")
                ) {
                    Text(reason, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(4.dp))
                }
            }
            Spacer(modifier = Modifier.heightIn(min = 8.dp))
        }
    }
}
