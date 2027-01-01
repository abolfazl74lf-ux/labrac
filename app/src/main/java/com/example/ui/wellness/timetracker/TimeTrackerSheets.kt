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
import com.example.ui.wellness.timetracker.data.SavedTaskEntity
import com.example.ui.wellness.timetracker.data.TimeSessionEntity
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProjectSwitcherBottomSheet(
    projects: List<ResearchProjectEntity>,
    tasks: List<SavedTaskEntity>,
    activeProjectId: Long?,
    activeTaskId: Long?,
    onDismiss: () -> Unit,
    onSelect: (ResearchProjectEntity, SavedTaskEntity?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tasksByProject = remember(tasks) { tasks.groupBy { it.projectId } }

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Switch Active Project / Task",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Switching while the timer runs saves your current session (if ≥ 5s) and starts the new one immediately.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            projects.forEach { proj ->
                val accent = parseProjectColor(proj.colorHex)
                val isCurrentProject = activeProjectId == proj.id && activeTaskId == null
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCurrentProject) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(
                        if (isCurrentProject) 1.5.dp else 1.dp,
                        if (isCurrentProject) accent else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(proj, null) }
                        .testTag("switcher_project_${proj.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = proj.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = proj.category + if (proj.isCompleted) " • Completed" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                tasksByProject[proj.id].orEmpty().forEach { task ->
                    val isCurrentTask = activeTaskId == task.id
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCurrentTask) TimeTrackerPalette.PurpleSoftBg else Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (isCurrentTask) TimeTrackerPalette.PurplePrimary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(proj, task) }
                            .testTag("switcher_task_${task.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            task.estimatedMinutes?.let { mins ->
                                Text(
                                    text = "${mins}m",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.heightIn(min = 8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EditProjectBottomSheet(
    project: ResearchProjectEntity,
    onDismiss: () -> Unit,
    onSave: (ResearchProjectEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(project.id) { mutableStateOf(project.title) }
    var category by remember(project.id) { mutableStateOf(project.category) }
    var targetHoursText by remember(project.id) { mutableStateOf(project.targetHours.toString().removeSuffix(".0")) }
    val initialDaysLeft = remember(project.id) {
        project.deadlineMillis?.let { dl ->
            val days = ((dl - System.currentTimeMillis()) / TimeUnit.DAYS.toMillis(1)).coerceAtLeast(0L)
            days.toString()
        } ?: ""
    }
    var deadlineDaysText by remember(project.id) { mutableStateOf(initialDaysLeft) }
    var colorHex by remember(project.id) { mutableStateOf(project.colorHex) }
    var isCompleted by remember(project.id) { mutableStateOf(project.isCompleted) }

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
            Text(
                text = "Edit Project",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Project Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_project_title_input")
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
                        selected = category == cat,
                        onClick = { category = cat },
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
                    label = { Text("Days Left") },
                    placeholder = { Text("No deadline") },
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
                    val isSelected = colorHex == hex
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
                            .clickable { colorHex = hex }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mark Completed", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text("Archives project from active switcher chips", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = isCompleted, onCheckedChange = { isCompleted = it })
            }

            Button(
                onClick = {
                    val targetHrs = targetHoursText.trim().replace(',', '.').toFloatOrNull() ?: project.targetHours
                    val deadlineMillis = deadlineDaysText.toLongOrNull()?.let { days ->
                        System.currentTimeMillis() + TimeUnit.DAYS.toMillis(days.coerceAtLeast(0L))
                    }
                    if (title.isNotBlank()) {
                        onSave(
                            project.copy(
                                title = title.trim(),
                                category = category,
                                targetHours = targetHrs.coerceAtLeast(0.5f),
                                deadlineMillis = deadlineMillis,
                                colorHex = colorHex,
                                isCompleted = isCompleted
                            )
                        )
                    }
                },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TimeTrackerPalette.PurplePrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("edit_project_save_btn")
            ) {
                Text("Save Changes", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.heightIn(min = 8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ManualOrEditSessionBottomSheet(
    projects: List<ResearchProjectEntity>,
    tasks: List<SavedTaskEntity>,
    editingSession: com.example.ui.wellness.timetracker.data.TimeSessionEntity?,
    onDismiss: () -> Unit,
    onSaveNew: (
        projectId: Long,
        taskId: Long?,
        startTimeMillis: Long,
        endTimeMillis: Long,
        isWastedTime: Boolean,
        pauseReason: String?,
        note: String?
    ) -> Unit,
    onUpdateExisting: (
        original: com.example.ui.wellness.timetracker.data.TimeSessionEntity,
        projectId: Long,
        taskId: Long?,
        startTimeMillis: Long,
        durationSeconds: Long,
        isWastedTime: Boolean,
        pauseReason: String?,
        note: String?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedProjectId by remember(editingSession, projects) {
        mutableStateOf(editingSession?.projectId ?: projects.firstOrNull()?.id ?: -1L)
    }
    var selectedTaskId by remember(editingSession) { mutableStateOf<Long?>(editingSession?.taskId) }
    var isWastedTime by remember(editingSession) { mutableStateOf(editingSession?.isWastedTime ?: false) }
    var pauseReason by remember(editingSession) {
        mutableStateOf(editingSession?.pauseReason ?: TimeTrackerConstants.REASON_DISTRACTION)
    }
    val initialMinutes = remember(editingSession) {
        editingSession?.let { (it.durationSeconds / 60L).coerceAtLeast(1L) } ?: 30L
    }
    var hoursText by remember(editingSession) { mutableStateOf((initialMinutes / 60L).toString()) }
    var minutesText by remember(editingSession) { mutableStateOf((initialMinutes % 60L).toString()) }
    var noteText by remember(editingSession) { mutableStateOf(editingSession?.note.orEmpty()) }
    var daysAgo by remember(editingSession) {
        mutableStateOf(
            if (editingSession != null) {
                ((System.currentTimeMillis() - editingSession.startTimeMillis) / TimeUnit.DAYS.toMillis(1))
                    .toInt()
                    .coerceIn(0, 7)
            } else 0
        )
    }

    val projectTasks = remember(tasks, selectedProjectId) {
        tasks.filter { it.projectId == selectedProjectId }
    }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (editingSession == null) "Log Manual Time" else "Edit Session",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            // Focus vs Distraction toggle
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
                    listOf(false to "Focus", true to "Distraction / Idle").forEach { (wasted, label) ->
                        val selected = isWastedTime == wasted
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    when {
                                        selected && wasted -> TimeTrackerPalette.Rose
                                        selected -> TimeTrackerPalette.Emerald
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable(role = Role.Tab) { isWastedTime = wasted }
                                .testTag(if (wasted) "manual_type_wasted" else "manual_type_focus"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (isWastedTime) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TimeTrackerConstants.PAUSE_REASONS.forEach { reason ->
                        FilterChip(
                            selected = pauseReason == reason,
                            onClick = { pauseReason = reason },
                            label = { Text(reason) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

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
                        onClick = {
                            selectedProjectId = proj.id
                            if (selectedTaskId != null && tasks.none { it.id == selectedTaskId && it.projectId == proj.id }) {
                                selectedTaskId = null
                            }
                        },
                        label = { Text(proj.title, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            if (projectTasks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTaskId == null,
                        onClick = { selectedTaskId = null },
                        label = { Text("General") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    projectTasks.forEach { task ->
                        FilterChip(
                            selected = selectedTaskId == task.id,
                            onClick = { selectedTaskId = task.id },
                            label = { Text(task.title, maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { hoursText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Hours") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("manual_hours_input")
                )
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Minutes") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("manual_minutes_input")
                )
            }

            if (editingSession == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Today", 1 to "Yesterday", 2 to "2d ago").forEach { (d, label) ->
                        FilterChip(
                            selected = daysAgo == d,
                            onClick = { daysAgo = d },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Short note (optional)") },
                placeholder = { Text("e.g., XRD data fitting") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("manual_note_input")
            )

            val parsedHours = hoursText.toLongOrNull() ?: 0L
            val parsedMinutes = minutesText.toLongOrNull() ?: 0L
            val totalSeconds = (parsedHours * 3600L) + (parsedMinutes * 60L)
            val canSave = selectedProjectId > 0L && totalSeconds >= 60L

            Button(
                onClick = {
                    val now = System.currentTimeMillis()
                    if (editingSession == null) {
                        val endMillis = now - TimeUnit.DAYS.toMillis(daysAgo.toLong())
                        val startMillis = endMillis - (totalSeconds * 1000L)
                        onSaveNew(
                            selectedProjectId,
                            selectedTaskId,
                            startMillis,
                            endMillis,
                            isWastedTime,
                            if (isWastedTime) pauseReason else null,
                            noteText.trim().takeIf { it.isNotEmpty() }
                        )
                    } else {
                        onUpdateExisting(
                            editingSession,
                            selectedProjectId,
                            selectedTaskId,
                            editingSession.startTimeMillis,
                            totalSeconds,
                            isWastedTime,
                            if (isWastedTime) pauseReason else null,
                            noteText.trim().takeIf { it.isNotEmpty() }
                        )
                    }
                },
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(
                    containerColor = TimeTrackerPalette.PurplePrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("manual_session_save_btn")
            ) {
                Text(if (editingSession == null) "Save Session" else "Update Session", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.heightIn(min = 8.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DailyGoalDialog(
    currentGoalMinutes: Int,
    onDismiss: () -> Unit,
    onSaveGoalMinutes: (Int) -> Unit
) {
    var selectedHours by remember(currentGoalMinutes) {
        mutableStateOf((currentGoalMinutes / 60).coerceIn(1, 12))
    }
    val presetHours = listOf(1, 2, 3, 4, 6, 8, 10, 12)

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Daily Focus Goal",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Set your target daily focused study and research time (1h–12h).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${selectedHours}h 00m / day",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Black,
                        fontFeatureSettings = "tnum"
                    ),
                    color = TimeTrackerPalette.PurplePrimary
                )
                androidx.compose.material3.Slider(
                    value = selectedHours.toFloat(),
                    onValueChange = { selectedHours = kotlin.math.round(it).toInt().coerceIn(1, 12) },
                    valueRange = 1f..12f,
                    steps = 10
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presetHours.forEach { hrs ->
                        FilterChip(
                            selected = selectedHours == hrs,
                            onClick = { selectedHours = hrs },
                            label = {
                                Text(
                                    "${hrs}h",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveGoalMinutes(selectedHours * 60) },
                colors = ButtonDefaults.buttonColors(containerColor = TimeTrackerPalette.PurplePrimary),
                modifier = Modifier.testTag("daily_goal_save_btn")
            ) {
                Text("Save", fontWeight = FontWeight.Bold, color = Color.White)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun CustomPomodoroDialog(
    initialFocusMinutes: Int,
    initialBreakMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (focusMinutes: Int, breakMinutes: Int) -> Unit
) {
    var focusText by remember(initialFocusMinutes) { mutableStateOf(initialFocusMinutes.toString()) }
    var breakText by remember(initialBreakMinutes) { mutableStateOf(initialBreakMinutes.toString()) }
    val focusMin = focusText.toIntOrNull()?.coerceIn(1, 180)
    val breakMin = breakText.toIntOrNull()?.coerceIn(1, 60)

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Pomodoro", fontWeight = FontWeight.Bold) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = focusText,
                    onValueChange = { focusText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Focus (min)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = breakText,
                    onValueChange = { breakText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Break (min)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (focusMin != null && breakMin != null) onSave(focusMin, breakMin) },
                enabled = focusMin != null && breakMin != null,
                colors = ButtonDefaults.buttonColors(containerColor = TimeTrackerPalette.PurplePrimary)
            ) {
                Text("Apply", fontWeight = FontWeight.Bold, color = Color.White)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun CustomCountdownDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (minutes: Int) -> Unit
) {
    var minutesText by remember(initialMinutes) { mutableStateOf(initialMinutes.toString()) }
    val mins = minutesText.toIntOrNull()?.coerceIn(1, 480)

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Countdown", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = minutesText,
                onValueChange = { minutesText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Duration (minutes)") },
                placeholder = { Text("e.g., 45 or 120") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (mins != null) onSave(mins) },
                enabled = mins != null,
                colors = ButtonDefaults.buttonColors(containerColor = TimeTrackerPalette.PurplePrimary)
            ) {
                Text("Apply", fontWeight = FontWeight.Bold, color = Color.White)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
