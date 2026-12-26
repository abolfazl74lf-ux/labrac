package com.example.ui.calculators.voltammetry

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.ElectricBolt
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
import com.example.ui.theme.TextDark
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoltammetryProfilesScreen(
    profiles: List<VoltammetryScanProfile>,
    onBack: () -> Unit,
    onSelectProfile: (VoltammetryScanProfile) -> Unit,
    onCreateProfile: (title: String, scanType: CvScanType, scanRateMvS: Double, refElectrode: CvRefElectrode, notes: String) -> Unit,
    onUpdateProfileMetadata: (id: String, title: String, scanType: CvScanType, scanRateMvS: Double, refElectrode: CvRefElectrode, notes: String) -> Unit,
    onDeleteProfile: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceInfoSheet by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<VoltammetryScanProfile?>(null) }
    var profilePendingDelete by remember { mutableStateOf<VoltammetryScanProfile?>(null) }

    val filteredProfiles = remember(profiles, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) profiles
        else profiles.filter { profile ->
            val typeLabel = profile.scanTypeEnum().shortLabel.lowercase(Locale.US)
            val refLabel = profile.refElectrodeEnum().label.lowercase(Locale.US)
            profile.title.lowercase(Locale.US).contains(q) ||
                typeLabel.contains(q) ||
                refLabel.contains(q) ||
                profile.notes.lowercase(Locale.US).contains(q)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Voltammetry & Cell Scans",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Saved CV, Tafel & GCD Workspaces",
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
                        modifier = Modifier.testTag("voltammetry_list_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = TextDark
                        )
                    }
                },
                actions = {
                    // TODO: Connect audio guide for Voltammetry Digitizer
                    IconButton(
                        onClick = { showAudioGuideSheet = true },
                        modifier = Modifier.testTag("voltammetry_list_help_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = "Audio guide",
                            tint = TextDark
                        )
                    }
                    // TODO: Connect science info dialog/sheet for Voltammetry Digitizer
                    IconButton(
                        onClick = { showScienceInfoSheet = true },
                        modifier = Modifier.testTag("voltammetry_list_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = "Science info",
                            tint = TextDark
                        )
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
                text = { Text("New Scan", fontWeight = FontWeight.SemiBold) },
                containerColor = PrimaryPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_voltammetry_scan_fab")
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
                        text = "Search saved CV, Tafel, or GCD scans...",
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
                    .testTag("voltammetry_profiles_search_bar")
            )

            if (filteredProfiles.isEmpty()) {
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
                            imageVector = Icons.Default.ElectricBolt,
                            contentDescription = null,
                            tint = PrimaryPurple.copy(alpha = 0.65f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = if (searchQuery.isBlank()) "No saved scans yet" else "No matching scans",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Text(
                            text = "Create a workspace to calibrate CV plots, digitize loops, pin Epa/Epc peaks, and prepare Randles–Ševčík, Tafel, or GCD analysis.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                        ) {
                            Text("+ New Scan")
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredProfiles, key = { it.id }) { profile ->
                        VoltammetryProfileCard(
                            profile = profile,
                            onSelect = { onSelectProfile(profile) },
                            onEdit = { editingProfile = profile },
                            onRequestDelete = { profilePendingDelete = profile }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        ScanProfileDialog(
            dialogTitle = "New Voltammetry Scan",
            confirmLabel = "Create & Open",
            initialTitle = "",
            initialScanType = CvScanType.CV,
            initialScanRate = "50",
            initialRefElectrode = CvRefElectrode.AG_AGCL,
            initialNotes = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, type, rate, ref, notes ->
                showCreateDialog = false
                onCreateProfile(title, type, rate, ref, notes)
            }
        )
    }

    editingProfile?.let { target ->
        ScanProfileDialog(
            dialogTitle = "Edit Scan Details",
            confirmLabel = "Save",
            initialTitle = target.title,
            initialScanType = target.scanTypeEnum(),
            initialScanRate = VoltammetryMathEngine.formatCompact(target.scanRateMvS, 2),
            initialRefElectrode = target.refElectrodeEnum(),
            initialNotes = target.notes,
            onDismiss = { editingProfile = null },
            onConfirm = { title, type, rate, ref, notes ->
                editingProfile = null
                onUpdateProfileMetadata(target.id, title, type, rate, ref, notes)
            }
        )
    }

    profilePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { profilePendingDelete = null },
            title = { Text("Delete Scan?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Are you sure you want to delete \"${target.title}\"? Its saved image, calibration, traced loop, and peaks will be permanently removed.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProfile(target.id)
                        profilePendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_voltammetry_button")
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { profilePendingDelete = null },
                    modifier = Modifier.testTag("cancel_delete_voltammetry_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Voltammetry Digitizer",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple,
            title = "Audio Guide — Voltammetry Digitizer",
            subtitle = "Voice walkthrough covering CV calibration, loop tracing, Epa/Epc peaks & cell metrics"
        )
    }

    if (showScienceInfoSheet) {
        ToolScienceSheet(
            title = "Science Behind Voltammetry & Cell Analysis",
            onDismiss = { showScienceInfoSheet = false },
            accentColor = PrimaryPurple,
            sections = VoltammetryScienceInfoSections
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoltammetryProfileCard(
    profile: VoltammetryScanProfile,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val scanType = profile.scanTypeEnum()
    val refLabel = profile.refElectrodeEnum().label
    val rateText = if (scanType == CvScanType.GCD) {
        "${VoltammetryMathEngine.formatCompact(profile.scanRateMvS, 1)} A/g"
    } else {
        "${VoltammetryMathEngine.formatCompact(profile.scanRateMvS, 1)} mV/s"
    }
    val summaryText = remember(profile) { VoltammetryMathEngine.summaryBadgeText(profile) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("voltammetry_profile_card_${profile.id}")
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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = profile.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (profile.notes.isNotBlank()) {
                        Text(
                            text = profile.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_voltammetry_profile_${profile.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit scan",
                            tint = PrimaryPurple
                        )
                    }
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.testTag("delete_voltammetry_profile_${profile.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete scan",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetadataPill(
                    text = scanType.shortLabel,
                    bgColor = Color(0xFFEDE9FE),
                    textColor = PrimaryPurple
                )
                MetadataPill(
                    text = rateText,
                    bgColor = Color(0xFFE0F2FE),
                    textColor = Color(0xFF0369A1)
                )
                MetadataPill(
                    text = "vs. $refLabel",
                    bgColor = Color(0xFFF1F5F9),
                    textColor = Color(0xFF334155)
                )
                MetadataPill(
                    text = summaryText,
                    bgColor = if (profile.isSampleChart) Color(0xFFE0E7FF) else Color(0xFFDCFCE7),
                    textColor = if (profile.isSampleChart) Color(0xFF4338CA) else Color(0xFF15803D)
                )
            }
        }
    }
}

@Composable
private fun MetadataPill(
    text: String,
    bgColor: Color,
    textColor: Color
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanProfileDialog(
    dialogTitle: String,
    confirmLabel: String,
    initialTitle: String,
    initialScanType: CvScanType,
    initialScanRate: String,
    initialRefElectrode: CvRefElectrode,
    initialNotes: String,
    onDismiss: () -> Unit,
    onConfirm: (title: String, scanType: CvScanType, scanRateMvS: Double, refElectrode: CvRefElectrode, notes: String) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var scanType by remember { mutableStateOf(initialScanType) }
    var scanRateText by remember { mutableStateOf(initialScanRate) }
    var refElectrode by remember { mutableStateOf(initialRefElectrode) }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Sample / Electrode Name") },
                    placeholder = { Text("e.g., GCE · 5 mM K₃[Fe(CN)₆]") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Scan Type",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CvScanType.entries.forEach { t ->
                        FilterChip(
                            selected = scanType == t,
                            onClick = { scanType = t },
                            label = { Text(t.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = scanRateText,
                    onValueChange = { scanRateText = it },
                    label = { Text(if (scanType == CvScanType.GCD) "Current Density (A/g)" else "Scan Rate ν (mV/s)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Reference Electrode",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CvRefElectrode.entries.forEach { ref ->
                        FilterChip(
                            selected = refElectrode == ref,
                            onClick = { refElectrode = ref },
                            label = { Text(ref.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Electrolyte / Notes (optional)") },
                    singleLine = false,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rate = VoltammetryMathEngine.parseDouble(scanRateText)?.takeIf { it > 0 } ?: 50.0
                    onConfirm(title, scanType, rate, refElectrode, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
