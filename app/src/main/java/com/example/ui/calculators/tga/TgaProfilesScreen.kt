package com.example.ui.calculators.tga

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Whatshot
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
import androidx.compose.ui.text.input.KeyboardType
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
 * Dedicated landing list screen for the standalone TGA / DTG Analyzer: "TGA Analyses".
 * Mirrors the Material 3 architecture, search bar, cards, Extended FAB, and Lab Pomodoro
 * TopAppBar standard used by "XRD Patterns" and "UV-Vis Spectra".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TgaProfilesScreen(
    profiles: List<TgaAnalysisProfile>,
    onBack: () -> Unit,
    onSelectProfile: (TgaAnalysisProfile) -> Unit,
    onCreateProfile: (
        title: String,
        atmosphere: TgaAtmosphere,
        heatingRateCPerMin: Double,
        initialMassMg: Double,
        notes: String
    ) -> Unit,
    onUpdateProfileMetadata: (
        id: String,
        title: String,
        atmosphere: TgaAtmosphere,
        heatingRateCPerMin: Double,
        initialMassMg: Double,
        notes: String
    ) -> Unit,
    onDeleteProfile: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceInfoSheet by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<TgaAnalysisProfile?>(null) }
    var profilePendingDelete by remember { mutableStateOf<TgaAnalysisProfile?>(null) }

    val filteredProfiles = remember(profiles, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) profiles
        else profiles.filter { p ->
            val atmo = p.resolveAtmosphere()
            p.title.lowercase(Locale.US).contains(q) ||
                p.notes.lowercase(Locale.US).contains(q) ||
                atmo.label.lowercase(Locale.US).contains(q) ||
                atmo.name.lowercase(Locale.US).contains(q)
        }
    }

    Scaffold(
        containerColor = BackgroundLight,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "TGA Analyses",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("tga_profiles_back_button")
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
                            modifier = Modifier.testTag("tga_profiles_audio_guide_button")
                        ) {
                            Icon(Icons.Outlined.HelpOutline, contentDescription = "Audio Guide")
                        }
                        IconButton(
                            onClick = { showScienceInfoSheet = true },
                            modifier = Modifier.testTag("tga_profiles_science_info_button")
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
                text = { Text("New TGA Analysis", fontWeight = FontWeight.SemiBold) },
                containerColor = PrimaryPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("tga_new_analysis_fab")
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
                            text = "Search saved TGA runs, polymers, or annotations...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                        .testTag("tga_profiles_search_bar")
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
                                    imageVector = Icons.Default.Whatshot,
                                    contentDescription = null,
                                    tint = PrimaryPurple,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Text(
                                text = if (profiles.isEmpty()) "No saved TGA analyses yet" else "No matching TGA analyses",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextDark
                            )
                            Text(
                                text = if (profiles.isEmpty()) {
                                    "Tap + New TGA Analysis to digitize a thermogram photo or import raw .csv / .txt data."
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
                            .testTag("tga_profiles_list")
                    ) {
                        items(filteredProfiles, key = { it.id }) { profile ->
                            TgaAnalysisCard(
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
        TgaAnalysisMetadataDialog(
            title = "New TGA Analysis",
            confirmLabel = "Create",
            initialTitle = "",
            initialAtmosphere = TgaAtmosphere.N2,
            initialHeatingRate = 10.0,
            initialMassMg = 10.0,
            initialNotes = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, atmo, rate, mass, notes ->
                showCreateDialog = false
                onCreateProfile(name, atmo, rate, mass, notes)
            }
        )
    }

    editingProfile?.let { target ->
        TgaAnalysisMetadataDialog(
            title = "Edit TGA Analysis",
            confirmLabel = "Save",
            initialTitle = target.title,
            initialAtmosphere = target.resolveAtmosphere(),
            initialHeatingRate = target.heatingRateCPerMin,
            initialMassMg = target.initialMassMg,
            initialNotes = target.notes,
            onDismiss = { editingProfile = null },
            onConfirm = { name, atmo, rate, mass, notes ->
                editingProfile = null
                onUpdateProfileMetadata(target.id, name, atmo, rate, mass, notes)
            }
        )
    }

    profilePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { profilePendingDelete = null },
            title = { Text("Delete TGA Analysis?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove \"${target.title}\" and its saved calibration, trace data, and photo?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProfile(target.id)
                        profilePendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("tga_confirm_delete_button")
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
            toolName = "TGA / DTG Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for thermogram digitization, DTG steps & ash analysis coming soon"
        )
    }

    if (showScienceInfoSheet) {
        ToolScienceSheet(
            title = "Science Behind TGA / DTG",
            onDismiss = { showScienceInfoSheet = false },
            sections = listOf(
                "Thermogravimetric Analysis (TGA)" to
                    "Measures sample mass (%) or mg continuously as temperature ramps at a controlled heating rate β (°C/min) under an inert (N₂, Ar) or oxidative (Air, O₂) atmosphere.",
                "Derivative Thermogravimetry (DTG)" to
                    "The first derivative dW/dT resolves overlapping decomposition events into distinct peaks, making T_peak, onset/endset, and individual step mass losses unambiguous.",
                "Residue, Char & Ash" to
                    "Final stabilized mass at high temperature quantifies inorganic fillers (e.g., TiO₂, SiO₂), carbonaceous char yield under N₂, or stoichiometric oxide products such as CaO."
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TgaAnalysisCard(
    profile: TgaAnalysisProfile,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val atmo = profile.resolveAtmosphere()
    val rateStr = "${TgaDtgEngine.formatCompact(profile.heatingRateCPerMin, 1)} °C/min"
    val stepText = if (profile.stepCount == 1) "1 Step" else "${profile.stepCount} Steps"

    val thermalSummaryBadge = remember(profile.t5PctC, profile.ashPct) {
        val parts = mutableListOf<String>()
        profile.t5PctC?.let { parts.add("T5% ${TgaDtgEngine.formatCompact(it, 0)} °C") }
        profile.ashPct?.let { parts.add("Ash ${TgaDtgEngine.formatCompact(it, 1)}%") }
        if (parts.isEmpty()) null else parts.joinToString(" · ")
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("tga_analysis_card_${profile.id}")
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
                    modifier = Modifier.testTag("tga_edit_profile_${profile.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit ${profile.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("tga_delete_profile_${profile.id}")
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
                TgaMetaPill(
                    text = atmo.label,
                    containerColor = PrimaryPurple.copy(alpha = 0.11f),
                    contentColor = PrimaryPurple
                )
                TgaMetaPill(
                    text = rateStr,
                    containerColor = ScienceBlue.copy(alpha = 0.11f),
                    contentColor = ScienceBlue
                )
                TgaMetaPill(
                    text = stepText,
                    containerColor = ScienceTeal.copy(alpha = 0.12f),
                    contentColor = ScienceTeal
                )
                if (thermalSummaryBadge != null) {
                    TgaMetaPill(
                        text = thermalSummaryBadge,
                        containerColor = Color(0xFFECFDF5),
                        contentColor = Color(0xFF065F46)
                    )
                }
            }
        }
    }
}

@Composable
private fun TgaMetaPill(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun TgaAnalysisMetadataDialog(
    title: String,
    confirmLabel: String,
    initialTitle: String,
    initialAtmosphere: TgaAtmosphere,
    initialHeatingRate: Double,
    initialMassMg: Double,
    initialNotes: String,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        atmosphere: TgaAtmosphere,
        heatingRateCPerMin: Double,
        initialMassMg: Double,
        notes: String
    ) -> Unit
) {
    var name by remember { mutableStateOf(initialTitle) }
    var atmosphere by remember { mutableStateOf(initialAtmosphere) }
    var rateText by remember { mutableStateOf(TgaDtgEngine.formatCompact(initialHeatingRate, 1)) }
    var massText by remember { mutableStateOf(TgaDtgEngine.formatCompact(initialMassMg, 2)) }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Sample Name") },
                    placeholder = { Text("e.g., Chitosan / TiO₂ Hydrogel") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tga_analysis_name_input")
                )
                Text(
                    text = "Atmosphere",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TgaAtmosphere.entries.forEach { atmo ->
                        FilterChip(
                            selected = atmosphere == atmo,
                            onClick = { atmosphere = atmo },
                            label = { Text(atmo.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.16f),
                                selectedLabelColor = PrimaryPurple
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it },
                        label = { Text("β (°C/min)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = massText,
                        onValueChange = { massText = it },
                        label = { Text("m₀ (mg)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Annotations (optional)") },
                    placeholder = { Text("Pan material, purge flow, batch...") },
                    maxLines = 2,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rate = rateText.replace(",", ".").toDoubleOrNull() ?: 10.0
                    val mass = massText.replace(",", ".").toDoubleOrNull() ?: 10.0
                    onConfirm(name, atmosphere, rate, mass, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.testTag("tga_analysis_dialog_confirm_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
