package com.example.ui.wellness.timetracker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.wellness.timetracker.data.ProjectTimeTotal
import com.example.ui.wellness.timetracker.data.ResearchProjectEntity
import java.util.Locale

@Composable
internal fun TimeTrackerProjectsTab(
    uiState: TimeTrackerUiState,
    isExporting: Boolean,
    onExportExcelSave: () -> Unit,
    onExportExcelShare: () -> Unit,
    onAddProject: () -> Unit,
    onStartProject: (ResearchProjectEntity) -> Unit,
    onEditProject: (ResearchProjectEntity) -> Unit,
    onToggleCompleteProject: (ResearchProjectEntity) -> Unit,
    onDeleteProject: (ResearchProjectEntity) -> Unit
) {
    val totalsMap: Map<Long, ProjectTimeTotal> = uiState.projectTotals.associateBy { it.projectId }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("time_tracker_projects_tab_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Prominent "Export Report to Excel" Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("excel_export_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = TimeTrackerPalette.HeroNavy),
                border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(TimeTrackerPalette.EmeraldDeep),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.TableChart,
                                contentDescription = null,
                                tint = TimeTrackerPalette.Emerald,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Export Report to Excel",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = "UTF-8 CSV with BOM for Persian & English — sessions, tasks, wasted time & forecasts",
                                style = MaterialTheme.typography.bodySmall,
                                color = TimeTrackerPalette.HeroMuted
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onExportExcelSave,
                            enabled = !isExporting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TimeTrackerPalette.Emerald,
                                contentColor = Color(0xFF052E16)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_excel_save_btn")
                        ) {
                            if (isExporting) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF052E16),
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Save CSV", fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = onExportExcelShare,
                            enabled = !isExporting,
                            border = BorderStroke(1.dp, TimeTrackerPalette.HeroBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_excel_share_btn")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }

        // 2. Projects Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Projects (${uiState.projects.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onAddProject,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_project_inline_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Project", color = TimeTrackerPalette.PurplePrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (uiState.projects.isEmpty()) {
            item {
                EmptyTimeTrackerCard(
                    title = "No research projects yet",
                    subtitle = "Add a project with a target hour goal and deadline to track velocity and export clean Excel summaries."
                )
            }
        } else {
            items(uiState.projects, key = { "project_${it.id}" }) { project ->
                val totals = totalsMap[project.id]
                val loggedHours = (totals?.productiveSeconds ?: 0L) / 3600.0
                val wastedHours = (totals?.wastedSeconds ?: 0L) / 3600.0
                val progress = if (project.targetHours > 0f) {
                    (loggedHours.toFloat() / project.targetHours).coerceIn(0f, 1f)
                } else 0f
                val accent = parseProjectColor(project.colorHex)

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_card_${project.id}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(if (project.isCompleted) TimeTrackerPalette.Emerald else accent)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = project.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (project.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (project.isCompleted) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = TimeTrackerPalette.Emerald.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "Done",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = TimeTrackerPalette.EmeraldDeep,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = project.category,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = accent
                                    )
                                    project.deadlineMillis?.let { dl ->
                                        Text(
                                            text = "Due ${formatShortDate(dl)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (!project.isCompleted) {
                                IconButton(
                                    onClick = { onStartProject(project) },
                                    modifier = Modifier.testTag("project_start_btn_${project.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Start ${project.title}",
                                        tint = TimeTrackerPalette.Emerald
                                    )
                                }
                            }
                        }

                        LinearProgressIndicator(
                            progress = { if (project.isCompleted) 1f else progress },
                            color = if (project.isCompleted) TimeTrackerPalette.Emerald else accent,
                            trackColor = accent.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${String.format(Locale.US, "%.1f", loggedHours)}h / ${String.format(Locale.US, "%.1f", project.targetHours)}h" +
                                    if (wastedHours > 0.01) " • ${String.format(Locale.US, "%.1f", wastedHours)}h wasted" else " • ${(progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onToggleCompleteProject(project) },
                                    modifier = Modifier.testTag("project_complete_btn_${project.id}")
                                ) {
                                    Icon(
                                        imageVector = if (project.isCompleted) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircleOutline,
                                        contentDescription = if (project.isCompleted) "Reopen ${project.title}" else "Mark ${project.title} completed",
                                        tint = if (project.isCompleted) TimeTrackerPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onEditProject(project) },
                                    modifier = Modifier.testTag("project_edit_btn_${project.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Edit ${project.title}",
                                        tint = TimeTrackerPalette.PurplePrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteProject(project) },
                                    modifier = Modifier.testTag("project_delete_btn_${project.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete ${project.title}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
