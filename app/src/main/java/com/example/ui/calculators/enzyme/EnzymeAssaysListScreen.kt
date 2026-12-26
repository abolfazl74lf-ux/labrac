package com.example.ui.calculators.enzyme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.TextDark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnzymeAssaysListScreen(
    assays: List<EnzymeAssay>,
    onBack: () -> Unit,
    onSelectAssay: (EnzymeAssay) -> Unit,
    onCreateAssay: (title: String, substrate: String, inhibitor: String, notes: String) -> Unit,
    onUpdateMetadata: (id: String, title: String, substrate: String, inhibitor: String, notes: String) -> Unit,
    onDeleteAssay: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingAssay by remember { mutableStateOf<EnzymeAssay?>(null) }
    var pendingDelete by remember { mutableStateOf<EnzymeAssay?>(null) }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    val filtered = remember(assays, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) assays
        else assays.filter {
            it.title.lowercase().contains(q) ||
                it.substrateName.lowercase().contains(q) ||
                it.inhibitorName.lowercase().contains(q) ||
                it.notes.lowercase().contains(q) ||
                (it.bestModelSummary?.lowercase()?.contains(q) == true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Enzyme Assays",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Saved Kinetic & Inhibition Assays",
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
                        modifier = Modifier.testTag("enzyme_list_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextDark)
                    }
                },
                actions = {
                    // TODO: Connect audio guide for Enzyme Kinetics
                    IconButton(
                        onClick = { showAudioGuideSheet = true },
                        modifier = Modifier.testTag("enzyme_list_help_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = "Audio guide", tint = TextDark)
                    }
                    // TODO: Connect science info dialog/sheet for Enzyme Kinetics
                    IconButton(
                        onClick = { showScienceSheet = true },
                        modifier = Modifier.testTag("enzyme_list_info_button")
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
                text = { Text("New Assay", fontWeight = FontWeight.SemiBold) },
                containerColor = PrimaryPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_enzyme_assay_fab")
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
                        text = "Search enzymes, substrates, or inhibitors...",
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
                    .testTag("enzyme_search_bar")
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
                            imageVector = Icons.Default.Biotech,
                            contentDescription = null,
                            tint = PrimaryPurple.copy(alpha = 0.65f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = if (searchQuery.isBlank()) "No saved enzyme assays yet" else "No matching assays",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Text(
                            text = "Create an assay workspace to fit Michaelis–Menten, Hill, and Haldane models and compute kcat / Km.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                        ) { Text("+ New Assay") }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { assay ->
                        EnzymeAssayCard(
                            assay = assay,
                            onSelect = { onSelectAssay(assay) },
                            onEdit = { editingAssay = assay },
                            onRequestDelete = { pendingDelete = assay }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AssayMetadataDialog(
            titleLabel = "New Enzyme Assay",
            initialTitle = "",
            initialSubstrate = "",
            initialInhibitor = "",
            initialNotes = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, sub, inh, notes ->
                showCreateDialog = false
                onCreateAssay(title, sub, inh, notes)
            }
        )
    }

    editingAssay?.let { assay ->
        AssayMetadataDialog(
            titleLabel = "Edit Assay Details",
            initialTitle = assay.title,
            initialSubstrate = assay.substrateName,
            initialInhibitor = assay.inhibitorName,
            initialNotes = assay.notes,
            onDismiss = { editingAssay = null },
            onConfirm = { title, sub, inh, notes ->
                editingAssay = null
                onUpdateMetadata(assay.id, title, sub, inh, notes)
            }
        )
    }

    pendingDelete?.let { assay ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Assay?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove \"${assay.title}\" and all saved velocity data? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDeleteAssay(assay.id)
                    }
                ) { Text("Delete", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Enzyme Kinetics",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple,
            title = "Audio Guide — Enzyme Kinetics",
            subtitle = "Voice walkthrough covering Michaelis–Menten, Hill cooperativity, inhibition & IC50 ⇌ Ki"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Enzyme Kinetics",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = EnzymeScienceInfoSections
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnzymeAssayCard(
    assay: EnzymeAssay,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val validPts = remember(assay) { EnzymeMath.validPointCount(assay) }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("enzyme_assay_card_${assay.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = assay.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (assay.substrateName.isNotBlank() || assay.inhibitorName.isNotBlank()) {
                        val sub = buildList {
                            if (assay.substrateName.isNotBlank()) add("S: ${assay.substrateName}")
                            if (assay.inhibitorName.isNotBlank()) add("I: ${assay.inhibitorName}")
                        }.joinToString(" · ")
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit assay",
                        tint = PrimaryPurple,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onRequestDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete assay",
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(end = 10.dp)
            ) {
                MetaPill("$validPts pts", Color(0xFFF3F4F6), TextDark)
                MetaPill(
                    "${assay.substrateUnitEnum().label}, ${assay.velocityUnitEnum().label}",
                    PrimaryPurple.copy(alpha = 0.1f),
                    PrimaryPurple
                )
                assay.bestModelSummary?.let { summary ->
                    MetaPill(summary, ScienceEmerald.copy(alpha = 0.14f), Color(0xFF065F46))
                }
            }
        }
    }
}

@Composable
private fun MetaPill(text: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(8.dp), color = bg) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun AssayMetadataDialog(
    titleLabel: String,
    initialTitle: String,
    initialSubstrate: String,
    initialInhibitor: String,
    initialNotes: String,
    onDismiss: () -> Unit,
    onConfirm: (title: String, substrate: String, inhibitor: String, notes: String) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var substrate by remember { mutableStateOf(initialSubstrate) }
    var inhibitor by remember { mutableStateOf(initialInhibitor) }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(titleLabel, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Assay / Enzyme Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = substrate,
                    onValueChange = { substrate = it },
                    label = { Text("Substrate (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = inhibitor,
                    onValueChange = { inhibitor = it },
                    label = { Text("Inhibitor (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Buffer / pH") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, substrate, inhibitor, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
