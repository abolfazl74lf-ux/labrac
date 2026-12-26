package com.example.ui.calculators.uvvis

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import java.util.Locale

/**
 * Dedicated landing list screen for the UV-Vis Analyzer tool: "UV-Vis Spectra".
 * Mirrors the Material 3 architecture, search bar, profile cards, Extended FAB, and Lab Pomodoro
 * TopAppBar standard used by "TLC Reaction Profiles", "FT-IR Spectra", "Raman Spectra",
 * and the NMR spectra list screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UvVisProfilesScreen(
    profiles: List<UvVisSpectrumProfile>,
    onBack: () -> Unit,
    onSelectProfile: (UvVisSpectrumProfile) -> Unit,
    onCreateProfile: (title: String, quantity: YAxisQuantity, medium: String, notes: String) -> Unit,
    onUpdateProfileMetadata: (id: String, title: String, quantity: YAxisQuantity, medium: String, notes: String) -> Unit,
    onDeleteProfile: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceInfoSheet by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<UvVisSpectrumProfile?>(null) }
    var profilePendingDelete by remember { mutableStateOf<UvVisSpectrumProfile?>(null) }

    val filteredProfiles = remember(profiles, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) {
            profiles
        } else {
            profiles.filter { profile ->
                val qtyLabel = runCatching { YAxisQuantity.valueOf(profile.yAxisQuantity) }
                    .getOrNull()?.let { "${it.shortSymbol} ${it.chipLabel}" }.orEmpty()
                profile.title.lowercase(Locale.US).contains(q) ||
                    profile.mediumOrSolvent.lowercase(Locale.US).contains(q) ||
                    profile.yAxisQuantity.lowercase(Locale.US).contains(q) ||
                    qtyLabel.lowercase(Locale.US).contains(q) ||
                    profile.notes.lowercase(Locale.US).contains(q)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "UV-Vis Spectra",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Saved UV-Vis Spectra & Tauc Workspaces",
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
                        modifier = Modifier.testTag("uvvis_profiles_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("uvvis_profiles_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceInfoSheet = true },
                            modifier = Modifier.testTag("uvvis_profiles_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind UV-Vis Spectroscopy"
                            )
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
                text = { Text("New UV-Vis Spectrum", fontWeight = FontWeight.SemiBold) },
                containerColor = PrimaryPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_uvvis_spectrum_fab")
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
                    Text("Search saved UV-Vis spectra, samples, or modes...")
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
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
                    .testTag("uvvis_profiles_search_bar")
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
                            imageVector = Icons.Default.ShowChart,
                            contentDescription = null,
                            tint = PrimaryPurple.copy(alpha = 0.6f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = if (searchQuery.isBlank()) {
                                "No saved UV-Vis spectra yet"
                            } else {
                                "No matching UV-Vis spectra"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Text(
                            text = "Create a spectrum workspace to calibrate axes, trace curves, detect λmax peaks, and extract optical band gaps (Eg).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                        ) {
                            Text("+ New UV-Vis Spectrum")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("uvvis_profiles_list"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(filteredProfiles, key = { it.id }) { profile ->
                        UvVisProfileCard(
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
        UvVisSpectrumMetadataDialog(
            isCreatingNew = true,
            initialTitle = "",
            initialQuantity = YAxisQuantity.ABSORBANCE,
            initialMedium = "Water",
            initialNotes = "",
            onConfirm = { title, qty, medium, notes ->
                showCreateDialog = false
                onCreateProfile(title, qty, medium, notes)
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    editingProfile?.let { target ->
        val qty = runCatching { YAxisQuantity.valueOf(target.yAxisQuantity) }
            .getOrDefault(YAxisQuantity.ABSORBANCE)
        UvVisSpectrumMetadataDialog(
            isCreatingNew = false,
            initialTitle = target.title,
            initialQuantity = qty,
            initialMedium = target.mediumOrSolvent,
            initialNotes = target.notes,
            onConfirm = { title, newQty, medium, notes ->
                onUpdateProfileMetadata(target.id, title, newQty, medium, notes)
                editingProfile = null
            },
            onDismiss = { editingProfile = null }
        )
    }

    profilePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { profilePendingDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = "Delete Warning",
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = "Delete UV-Vis Spectrum?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to delete \"${target.title}\"? Its saved image, calibration, traced curve, peaks, and Tauc fit will be permanently removed.",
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
                    modifier = Modifier.testTag("confirm_delete_uvvis_profile_button")
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { profilePendingDelete = null },
                    modifier = Modifier.testTag("cancel_delete_uvvis_profile_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "UV-Vis Analyzer",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple,
            title = "Audio Guide — UV-Vis Analyzer",
            subtitle = "Voice walkthrough covering calibration, peaks, Kubelka–Munk & Tauc plots"
        )
    }

    if (showScienceInfoSheet) {
        ToolScienceSheet(
            title = "Science Behind UV-Vis Spectroscopy",
            onDismiss = { showScienceInfoSheet = false },
            accentColor = PrimaryPurple,
            sections = UvVisScienceInfoSections
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UvVisProfileCard(
    profile: UvVisSpectrumProfile,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val yQty = remember(profile.yAxisQuantity) {
        runCatching { YAxisQuantity.valueOf(profile.yAxisQuantity) }
            .getOrDefault(YAxisQuantity.ABSORBANCE)
    }
    val modeLabel = when (yQty) {
        YAxisQuantity.ABSORBANCE -> "A"
        YAxisQuantity.TRANSMITTANCE -> "%T"
        YAxisQuantity.REFLECTANCE -> "%R (KM)"
    }
    val mediumText = profile.mediumOrSolvent.takeIf { it.isNotBlank() }
    val modePillText = if (mediumText != null) "$modeLabel · $mediumText" else modeLabel
    val nodeCount = profile.controlNodes.size
    val peakCount = profile.peaks.size

    val calculatedEgEv = remember(
        profile.controlNodes,
        profile.calibration,
        profile.yAxisQuantity,
        profile.transitionType,
        profile.fitWindowLowEv,
        profile.fitWindowHighEv
    ) {
        computeProfileBandGapEv(profile, yQty)
    }

    val (statusLabel, statusBgColor, statusTextColor) = when {
        profile.isSampleChart -> Triple("Sample", Color(0xFFE0E7FF), Color(0xFF4338CA))
        nodeCount >= 4 -> Triple("Digitized", Color(0xFFDCFCE7), Color(0xFF15803D))
        peakCount > 0 -> Triple("Peaks Pinned", Color(0xFFDCFCE7), Color(0xFF15803D))
        else -> Triple("Draft", Color(0xFFF1F5F9), Color(0xFF475569))
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("uvvis_profile_card_${profile.id}")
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
                        modifier = Modifier.testTag("edit_uvvis_profile_${profile.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Spectrum",
                            tint = PrimaryPurple,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.testTag("delete_uvvis_profile_${profile.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete Spectrum",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Measurement mode & sample form pill
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = PrimaryPurple.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = null,
                            tint = PrimaryPurple,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = modePillText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryPurple,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Point & peak count pill
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = BackgroundLight
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timeline,
                            contentDescription = null,
                            tint = TextDark,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "$nodeCount pts · $peakCount peaks",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Medium,
                            color = TextDark,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Calculated optical band gap Eg pill (when fitted)
                if (calculatedEgEv != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFDCFCE7)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoGraph,
                                contentDescription = null,
                                tint = Color(0xFF15803D),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "Eg %.2f eV", calculatedEgEv),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF15803D),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    // Status badge when no Eg fit is computed yet
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusBgColor
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(statusTextColor)
                            )
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = statusTextColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun computeProfileBandGapEv(
    profile: UvVisSpectrumProfile,
    yQty: YAxisQuantity
): Double? {
    if (profile.controlNodes.size < 4) return null
    val lo = profile.fitWindowLowEv?.toDouble() ?: return null
    val hi = profile.fitWindowHighEv?.toDouble() ?: return null
    val transition = runCatching { TaucTransitionType.valueOf(profile.transitionType) }
        .getOrDefault(TaucTransitionType.DIRECT_ALLOWED)
    val sampled = UvVisSplineEngine.sampleCalibratedCurve(
        nodes = profile.controlNodes,
        calibration = profile.calibration,
        targetPointCount = 120
    )
    if (sampled.size < 4) return null
    val taucPoints = UvVisTaucEngine.computeTaucCurve(
        sampledPoints = sampled,
        yAxisQuantity = yQty,
        transitionType = transition
    )
    if (taucPoints.size < 2) return null
    val fit = UvVisTaucEngine.fitLinearRegion(taucPoints, lo, hi) ?: return null
    return fit.bandGapEv?.takeIf { it.isFinite() && it > 0.0 && it < 15.0 }
}
