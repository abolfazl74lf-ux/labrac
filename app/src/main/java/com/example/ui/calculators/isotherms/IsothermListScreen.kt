package com.example.ui.calculators.isotherms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ScatterPlot
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.TextDark
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IsothermListScreen(
    experiments: List<IsothermExperiment>,
    onBack: () -> Unit,
    onSelectExperiment: (IsothermExperiment) -> Unit,
    onCreateExperiment: (title: String, mode: IsothermInputMode, tempText: String, tempUnit: IsothermTempUnit, notes: String) -> Unit,
    onUpdateMetadata: (id: String, title: String, mode: IsothermInputMode, tempText: String, tempUnit: IsothermTempUnit, notes: String) -> Unit,
    onDeleteExperiment: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingExperiment by remember { mutableStateOf<IsothermExperiment?>(null) }
    var pendingDelete by remember { mutableStateOf<IsothermExperiment?>(null) }

    val filtered = remember(experiments, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) experiments
        else experiments.filter { exp ->
            exp.title.lowercase(Locale.US).contains(q) ||
                exp.notes.lowercase(Locale.US).contains(q) ||
                exp.bestModelSummary.orEmpty().lowercase(Locale.US).contains(q) ||
                exp.inputModeEnum().badgeLabel.lowercase(Locale.US).contains(q)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Adsorption Isotherms",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Saved Equilibrium Workspaces",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("isotherms_list_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextDark)
                    }
                },
                actions = {
                    // TODO: Connect audio guide for Adsorption Isotherm Fitter
                    IconButton(
                        onClick = { showAudioGuideSheet = true },
                        modifier = Modifier.testTag("isotherms_list_help_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = "Audio guide", tint = TextDark)
                    }
                    // TODO: Connect science info dialog/sheet for Adsorption Isotherm Fitter
                    IconButton(
                        onClick = { showScienceSheet = true },
                        modifier = Modifier.testTag("isotherms_list_info_button")
                    ) {
                        Icon(Icons.Outlined.ErrorOutline, contentDescription = "Science info", tint = TextDark)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White,
                    scrolledContainerColor = Color.White
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New Isotherm", fontWeight = FontWeight.SemiBold) },
                containerColor = PrimaryPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_isotherm_fab")
            )
        },
        containerColor = BackgroundLight
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Search isotherms, adsorbents, or best-fit models...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("isotherms_search_bar")
            )

            if (filtered.isEmpty()) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ScatterPlot,
                            contentDescription = null,
                            tint = PrimaryPurple.copy(alpha = 0.65f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = if (searchQuery.isBlank()) "No saved isotherms yet" else "No matching isotherms",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Text(
                            text = "Create an isotherm workspace to enter batch C₀/Ce or direct Ce/qe data, auto-calculate qe and removal %, and fit 8 non-linear equilibrium models.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                        ) { Text("+ New Isotherm") }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { exp ->
                        IsothermExperimentCard(
                            experiment = exp,
                            onSelect = { onSelectExperiment(exp) },
                            onEdit = { editingExperiment = exp },
                            onRequestDelete = { pendingDelete = exp }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        IsothermMetadataDialog(
            dialogTitle = "New Isotherm Experiment",
            confirmLabel = "Create & Open",
            initialTitle = "",
            initialMode = IsothermInputMode.BATCH,
            initialTemp = "25",
            initialTempUnit = IsothermTempUnit.CELSIUS,
            initialNotes = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, mode, temp, tUnit, notes ->
                showCreateDialog = false
                onCreateExperiment(title, mode, temp, tUnit, notes)
            }
        )
    }

    editingExperiment?.let { target ->
        IsothermMetadataDialog(
            dialogTitle = "Edit Experiment Details",
            confirmLabel = "Save",
            initialTitle = target.title,
            initialMode = target.inputModeEnum(),
            initialTemp = target.tempText,
            initialTempUnit = target.tempUnitEnum(),
            initialNotes = target.notes,
            onDismiss = { editingExperiment = null },
            onConfirm = { title, mode, temp, tUnit, notes ->
                editingExperiment = null
                onUpdateMetadata(target.id, title, mode, temp, tUnit, notes)
            }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Isotherm?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Are you sure you want to delete \"${target.title}\"? All entered data rows and settings will be removed.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteExperiment(target.id)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_isotherm_button")
                ) { Text("Delete", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Adsorption Isotherm Fitter",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple,
            title = "Audio Guide — Adsorption Isotherm Fitter",
            subtitle = "Voice walkthrough covering batch equilibrium entry, 8-model NLLS fitting & Van 't Hoff"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Adsorption Isotherms",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = IsothermScienceInfoSections
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IsothermExperimentCard(
    experiment: IsothermExperiment,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val validPts = remember(experiment) { IsothermMath.validPointCount(experiment) }
    val modeBadge = experiment.inputModeEnum().badgeLabel

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("isotherm_card_${experiment.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = experiment.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (experiment.notes.isNotBlank()) {
                        Text(
                            text = experiment.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_isotherm_${experiment.id}")) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit experiment", tint = PrimaryPurple)
                    }
                    IconButton(onClick = onRequestDelete, modifier = Modifier.testTag("delete_isotherm_${experiment.id}")) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete experiment", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IsoPill(modeBadge, Color(0xFFEDE9FE), PrimaryPurple)
                IsoPill("$validPts pts", Color(0xFFE0F2FE), Color(0xFF0369A1))
                IsoPill(experiment.temperatureDisplay(), Color(0xFFF1F5F9), Color(0xFF334155))
                experiment.bestModelSummary?.let { best ->
                    IsoPill(best, ScienceEmerald.copy(alpha = 0.14f), ScienceEmerald)
                }
            }
        }
    }
}

@Composable
private fun IsoPill(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
            Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IsothermMetadataDialog(
    dialogTitle: String,
    confirmLabel: String,
    initialTitle: String,
    initialMode: IsothermInputMode,
    initialTemp: String,
    initialTempUnit: IsothermTempUnit,
    initialNotes: String,
    onDismiss: () -> Unit,
    onConfirm: (title: String, mode: IsothermInputMode, tempText: String, tempUnit: IsothermTempUnit, notes: String) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var mode by remember { mutableStateOf(initialMode) }
    var tempText by remember { mutableStateOf(initialTemp) }
    var tempUnit by remember { mutableStateOf(initialTempUnit) }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    label = { Text("Experiment / Adsorbent Name") },
                    placeholder = { Text("e.g., Chitosan Hydrogel · Methylene Blue") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Text("Input Mode", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IsothermInputMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.badgeLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            )
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = tempText, onValueChange = { tempText = it },
                        label = { Text("Temp (${tempUnit.label})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IsothermTempUnit.entries.forEach { u ->
                            FilterChip(selected = tempUnit == u, onClick = { tempUnit = u }, label = { Text(u.label) })
                        }
                    }
                }
                OutlinedTextField(
                    value = notes, onValueChange = { notes = it },
                    label = { Text("Conditions / Notes (optional)") },
                    singleLine = false, maxLines = 2, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, mode, tempText, tempUnit, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
