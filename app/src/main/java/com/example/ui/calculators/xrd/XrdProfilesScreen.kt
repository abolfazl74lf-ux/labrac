package com.example.ui.calculators.xrd

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale

/**
 * Dedicated landing list screen for XRD Phase Analyzer: "XRD Patterns".
 * Mirrors the Material 3 architecture, search bar, cards, Extended FAB, and Lab Pomodoro
 * TopAppBar standard used by "UV-Vis Spectra" and "FT-IR Spectra".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XrdProfilesScreen(
    profiles: List<XrdPatternProfile>,
    onBack: () -> Unit,
    onSelectProfile: (XrdPatternProfile) -> Unit,
    onCreateProfile: (title: String, anode: XrdAnode, notes: String) -> Unit,
    onUpdateProfileMetadata: (id: String, title: String, anode: XrdAnode, notes: String) -> Unit,
    onDeleteProfile: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceInfoSheet by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<XrdPatternProfile?>(null) }
    var profilePendingDelete by remember { mutableStateOf<XrdPatternProfile?>(null) }

    val filteredProfiles = remember(profiles, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) profiles
        else profiles.filter { p ->
            val anode = p.resolveAnode()
            p.title.lowercase(Locale.US).contains(q) ||
                p.notes.lowercase(Locale.US).contains(q) ||
                anode.shortLabel.lowercase(Locale.US).contains(q) ||
                anode.displayLabel.lowercase(Locale.US).contains(q) ||
                (p.topPhaseLabel?.lowercase(Locale.US)?.contains(q) == true)
        }
    }

    Scaffold(
        containerColor = BackgroundLight,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "XRD Patterns",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("xrd_profiles_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("xrd_profiles_audio_guide_button")
                        ) {
                            Icon(Icons.Outlined.HelpOutline, contentDescription = "Audio Guide")
                        }
                        IconButton(
                            onClick = { showScienceInfoSheet = true },
                            modifier = Modifier.testTag("xrd_profiles_science_info_button")
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, contentDescription = "Science Info")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New XRD Pattern", fontWeight = FontWeight.SemiBold) },
                containerColor = PrimaryPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("xrd_new_pattern_fab")
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search saved XRD patterns, samples, or matched phases...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = PrimaryPurple,
                        unfocusedBorderColor = OutlineColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("xrd_profiles_search_bar")
                )

                if (filteredProfiles.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(PrimaryPurple.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Grain,
                                    contentDescription = null,
                                    tint = PrimaryPurple,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Text(
                                text = if (profiles.isEmpty()) "No saved XRD patterns yet" else "No matching XRD patterns",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextDark
                            )
                            Text(
                                text = if (profiles.isEmpty()) {
                                    "Create a new XRD session to digitize a photo or import a raw .xy / .csv diffractogram."
                                } else {
                                    "Try clearing your search filter."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("xrd_profiles_list")
                    ) {
                        items(filteredProfiles, key = { it.id }) { profile ->
                            XrdPatternCard(
                                profile = profile,
                                onClick = { onSelectProfile(profile) },
                                onEdit = { editingProfile = profile },
                                onDelete = { profilePendingDelete = profile }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        XrdPatternMetadataDialog(
            title = "New XRD Pattern",
            confirmLabel = "Create",
            initialTitle = "",
            initialAnode = XrdAnode.CU_KA,
            initialNotes = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, anode, notes ->
                showCreateDialog = false
                onCreateProfile(name, anode, notes)
            }
        )
    }

    editingProfile?.let { target ->
        XrdPatternMetadataDialog(
            title = "Edit XRD Pattern",
            confirmLabel = "Save",
            initialTitle = target.title,
            initialAnode = target.resolveAnode(),
            initialNotes = target.notes,
            onDismiss = { editingProfile = null },
            onConfirm = { name, anode, notes ->
                editingProfile = null
                onUpdateProfileMetadata(target.id, name, anode, notes)
            }
        )
    }

    profilePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { profilePendingDelete = null },
            title = { Text("Delete XRD Pattern?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove \"${target.title}\" and its saved calibration, peaks, and image?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProfile(target.id)
                        profilePendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("xrd_confirm_delete_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { profilePendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "XRD Phase Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for XRD pattern digitization & phase ID coming soon"
        )
    }

    if (showScienceInfoSheet) {
        ToolScienceSheet(
            title = "Science Behind Powder XRD",
            onDismiss = { showScienceInfoSheet = false },
            sections = listOf(
                "Bragg's Law" to
                    "nλ = 2d sin(θ), relating diffraction angle 2θ and X-ray wavelength λ (e.g., Cu Kα = 1.5406 Å) directly to crystal interplanar spacing d (Å).",
                "Anode Wavelength Independence" to
                    "Converting 2θ peak positions into d-spacings allows patterns measured with Cu, Co, Mo, Fe, or Cr anodes to be matched against the same crystallographic reference database.",
                "Peak Broadening & FWHM" to
                    "Full Width at Half Maximum (β) encodes nanocrystallite size (Scherrer) and microstrain (Williamson–Hall), extracted cleanly from raw XY profiles or photo calipers."
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun XrdPatternCard(
    profile: XrdPatternProfile,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val anode = profile.resolveAnode()
    val sourceMode = profile.resolveSourceMode()
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("xrd_pattern_card_${profile.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 14.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (profile.notes.isNotBlank()) {
                        Text(
                            text = profile.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("xrd_edit_profile_${profile.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit ${profile.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("xrd_delete_profile_${profile.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete ${profile.title}",
                        tint = Color(0xFFDC2626)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(end = 10.dp)
            ) {
                XrdMetaPill(
                    text = anode.shortLabel,
                    containerColor = PrimaryPurple.copy(alpha = 0.11f),
                    contentColor = PrimaryPurple
                )
                XrdMetaPill(
                    text = "${profile.peakCount} Peaks",
                    containerColor = ScienceTeal.copy(alpha = 0.12f),
                    contentColor = ScienceTeal
                )
                XrdMetaPill(
                    text = sourceMode.label,
                    containerColor = ScienceBlue.copy(alpha = 0.11f),
                    contentColor = ScienceBlue,
                    icon = if (sourceMode == XrdSourceMode.PHOTO) Icons.Default.Image else Icons.Default.ShowChart
                )
                profile.topPhaseLabel?.let { phase ->
                    val scoreText = profile.topPhaseScorePct?.let { " · $it%" }.orEmpty()
                    XrdMetaPill(
                        text = "$phase$scoreText",
                        containerColor = Color(0xFFECFDF5),
                        contentColor = Color(0xFF065F46)
                    )
                }
            }
        }
    }
}

@Composable
private fun XrdMetaPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(13.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun XrdPatternMetadataDialog(
    title: String,
    confirmLabel: String,
    initialTitle: String,
    initialAnode: XrdAnode,
    initialNotes: String,
    onDismiss: () -> Unit,
    onConfirm: (title: String, anode: XrdAnode, notes: String) -> Unit
) {
    var name by remember { mutableStateOf(initialTitle) }
    var notes by remember { mutableStateOf(initialNotes) }
    var selectedAnode by remember { mutableStateOf(initialAnode) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Sample Name") },
                    placeholder = { Text("e.g., ZnO Thin Film #3") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("xrd_pattern_name_input")
                )
                Text(
                    text = "X-Ray Anode Source",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    XrdAnode.entries.forEach { anode ->
                        FilterChip(
                            selected = selectedAnode == anode,
                            onClick = { selectedAnode = anode },
                            label = { Text(anode.shortLabel, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.16f),
                                selectedLabelColor = PrimaryPurple
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    placeholder = { Text("Calcination temp, substrate, slit width...") },
                    maxLines = 2,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, selectedAnode, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.testTag("xrd_pattern_dialog_confirm_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
