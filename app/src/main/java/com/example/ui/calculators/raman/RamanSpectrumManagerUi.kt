package com.example.ui.calculators.raman

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Migrated Raman spectroscopy theory content formatted for ToolScienceSheet.
 */
val RamanScienceInfoSections: List<Pair<String, String>> = listOf(
    "Polarizability & Selection Rules" to
        "Raman spectroscopy relies on the inelastic scattering of monochromatic light (Stokes and Anti-Stokes). Unlike FT-IR, which requires a change in dipole moment, a molecular vibration is Raman active when it causes a change in polarizability (the electron cloud must deform during the vibration). By the mutual exclusion principle, in centrosymmetric molecules vibrations are either IR active or Raman active — making the two techniques strongly complementary.",
    "Stokes Raman Shift Formula" to
        "Δν = (1 / λₑₓ) − (1 / λₛ)\n\n" +
        "• Δν = Raman shift in wavenumbers (cm⁻¹)\n" +
        "• λₑₓ = Incident laser excitation wavelength (cm)\n" +
        "• λₛ = Inelastically scattered light wavelength (cm)\n\n" +
        "Stokes lines appear at lower energy (longer wavelength) than the excitation laser and are far more intense than Anti-Stokes lines at room temperature. Because Δν measures an energy difference, peak positions in cm⁻¹ are independent of the laser wavelength used.",
    "Choosing Laser Excitation" to
        "• 532 nm (Green): High scattering efficiency (∝ λ⁻⁴); ideal for carbon materials (sp²/sp³), inorganic oxides (TiO₂, Fe₃O₄), and non-fluorescent samples.\n" +
        "• 633 nm (Red): Balanced signal vs fluorescence rejection for polymers and pigments.\n" +
        "• 785 nm (NIR): Standard lab choice to suppress fluorescence in organics, pharmaceuticals, and biological samples.\n" +
        "• 1064 nm (FT-Raman): Strongest fluorescence suppression for dark, colored, or complex matrices.",
    "Practical Lab Tip" to
        "Baseline fluorescence is the biggest obstacle in Raman spectroscopy. If weak vibrational bands (such as PO₄³⁻, SO₄²⁻, or C–H stretches) are buried beneath a broad curved background, switch to a longer excitation wavelength (785 nm or 1064 nm) or reduce laser power to avoid sample heating and photodegradation.",
    "Offline Library Attribution" to
        "Reference Raman spectra derived from ROD (CC0) and Open Specy (CC BY 4.0) — Labrac Offline Library."
)

/**
 * Compact active spectrum switcher bar displayed at the top of the Raman Digitizer tab.
 */
@Composable
fun RamanActiveSpectrumBar(
    activeProfile: RamanSpectrumProfile?,
    totalProfilesCount: Int,
    peakCount: Int,
    saveStatus: String,
    onOpenLibrary: () -> Unit,
    onCreateNew: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSaving = saveStatus.startsWith("Saving")
    val displayTitle = activeProfile?.title ?: "Polystyrene Std"
    val conditionsText = if (activeProfile != null) {
        "${activeProfile.laserWavelengthNm} nm • ${activeProfile.sampleState}"
    } else {
        "532 nm • Film"
    }
    val peakLabel = if (peakCount == 1) "1 Peak" else "$peakCount Peaks"

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.16f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("raman_active_spectrum_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = PrimaryPurple.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = conditionsText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = PrimaryPurple,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = peakLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isSaving) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isSaving) Icons.Outlined.Sync else Icons.Outlined.CloudDone,
                            contentDescription = saveStatus,
                            tint = if (isSaving) MaterialTheme.colorScheme.onTertiaryContainer else Color(0xFF2E7D32),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = saveStatus,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = if (isSaving) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onOpenLibrary,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("raman_open_saved_spectra_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "My Spectra ($totalProfilesCount)",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onCreateNew,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("raman_new_spectrum_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "New",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Saved Raman Spectra modal bottom sheet with search, mini spectrum thumbnails, active highlight,
 * metadata editing, and deletion with confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RamanSavedSpectraBottomSheet(
    profiles: List<RamanSpectrumProfile>,
    activeProfileId: String?,
    thumbnailCacheVersion: Int,
    loadThumbnail: suspend (RamanSpectrumProfile) -> Bitmap?,
    onSelectSpectrum: (String) -> Unit,
    onEditSpectrum: (RamanSpectrumProfile) -> Unit,
    onDeleteSpectrum: (String) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var spectrumPendingDelete by remember { mutableStateOf<RamanSpectrumProfile?>(null) }

    val filteredProfiles = remember(profiles, searchQuery) {
        val q = RamanAnalyzerViewModel.normalizeChemicalText(searchQuery.trim())
        if (q.isEmpty()) profiles
        else profiles.filter {
            RamanAnalyzerViewModel.normalizeChemicalText(it.title).contains(q) ||
                it.laserWavelengthNm.toString().contains(q) ||
                RamanAnalyzerViewModel.normalizeChemicalText(it.sampleState).contains(q) ||
                RamanAnalyzerViewModel.normalizeChemicalText(it.notes).contains(q)
        }
    }

    if (spectrumPendingDelete != null) {
        val target = spectrumPendingDelete!!
        AlertDialog(
            onDismissRequest = { spectrumPendingDelete = null },
            title = { Text("Delete Spectrum?") },
            text = {
                Text(
                    "\"${target.title}\" and its saved spectrum image will be permanently removed from this device."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSpectrum(target.id)
                        spectrumPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { spectrumPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("raman_saved_spectra_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Saved Raman Spectra",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextDark
                    )
                    Text(
                        text = "${profiles.size} saved locally • tap any card to load",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close Saved Spectra")
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search title, laser (nm), state, or notes…") },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = PrimaryPurple)
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("raman_saved_spectra_search_field")
            )

            if (filteredProfiles.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No matching spectra found",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextDark
                        )
                        Text(
                            text = "Try another keyword or create a new spectrum.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(filteredProfiles, key = { it.id }) { profile ->
                        RamanSavedSpectrumProfileCard(
                            profile = profile,
                            isActive = profile.id == activeProfileId,
                            thumbnailCacheVersion = thumbnailCacheVersion,
                            loadThumbnail = loadThumbnail,
                            onSelect = {
                                onSelectSpectrum(profile.id)
                                onDismiss()
                            },
                            onEdit = { onEditSpectrum(profile) },
                            onDelete = { spectrumPendingDelete = profile }
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onDismiss()
                    onCreateNew()
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("raman_sheet_create_new_spectrum_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Raman Spectrum", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun RamanSavedSpectrumProfileCard(
    profile: RamanSpectrumProfile,
    isActive: Boolean,
    thumbnailCacheVersion: Int,
    loadThumbnail: suspend (RamanSpectrumProfile) -> Bitmap?,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var thumbnail by remember(profile.id, profile.imageFileName, thumbnailCacheVersion) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(profile.id, profile.imageFileName, thumbnailCacheVersion) {
        thumbnail = loadThumbnail(profile)
    }

    val updatedLabel = remember(profile.updatedAtMillis) {
        val formatter = SimpleDateFormat("MMM d, h:mm a", Locale.US)
        formatter.format(Date(profile.updatedAtMillis))
    }
    val peakLabel = if (profile.peaks.size == 1) "1 Peak" else "${profile.peaks.size} Peaks"

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                PrimaryPurple.copy(alpha = 0.08f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = if (isActive) {
            BorderStroke(1.5.dp, PrimaryPurple)
        } else {
            BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("raman_saved_spectrum_card_${profile.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 72.dp, height = 52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbnail
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Preview of ${profile.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Timeline,
                        contentDescription = null,
                        tint = PrimaryPurple.copy(alpha = 0.6f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = profile.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isActive) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Active spectrum",
                            tint = PrimaryPurple,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = PrimaryPurple.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${profile.laserWavelengthNm} nm • ${profile.sampleState}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = PrimaryPurple,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = peakLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "Updated $updatedLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit spectrum metadata",
                        tint = PrimaryPurple,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete spectrum",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Reusable dialog for creating a new Raman spectrum or editing an existing spectrum's metadata.
 */
@Composable
fun RamanSpectrumMetadataDialog(
    isEditMode: Boolean,
    initialTitle: String = "",
    initialLaserWavelengthNm: Int = 532,
    initialSampleState: String = "Powder",
    initialNotes: String = "",
    onConfirm: (title: String, laserWavelengthNm: Int, sampleState: String, notes: String) -> Unit,
    onDismiss: () -> Unit
) {
    val isPresetState = RamanWorkspaceStore.SAMPLE_STATE_PRESETS.contains(initialSampleState) &&
        initialSampleState != "Other"
    var title by remember { mutableStateOf(initialTitle) }
    var selectedLaser by remember { mutableIntStateOf(initialLaserWavelengthNm) }
    var selectedStateChip by remember {
        mutableStateOf(if (isPresetState) initialSampleState else "Other")
    }
    var customState by remember {
        mutableStateOf(if (isPresetState) "" else initialSampleState)
    }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditMode) "Edit Spectrum Details" else "New Raman Spectrum",
                fontWeight = FontWeight.Bold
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
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Spectrum Title") },
                    placeholder = { Text("e.g., Graphene Oxide") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("raman_spectrum_title_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Excitation Laser",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = TextDark
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RamanWorkspaceStore.LASER_PRESETS.forEach { wavelength ->
                            FilterChip(
                                selected = selectedLaser == wavelength,
                                onClick = { selectedLaser = wavelength },
                                label = {
                                    Text(
                                        text = "$wavelength nm",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Sample State",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = TextDark
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RamanWorkspaceStore.SAMPLE_STATE_PRESETS.forEach { state ->
                            FilterChip(
                                selected = selectedStateChip == state,
                                onClick = { selectedStateChip = state },
                                label = { Text(state) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                    if (selectedStateChip == "Other") {
                        OutlinedTextField(
                            value = customState,
                            onValueChange = { customState = it },
                            label = { Text("Custom Sample State") },
                            placeholder = { Text("e.g., Suspension") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    placeholder = { Text("Laser power, integration time, substrate…") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resolvedState = if (selectedStateChip == "Other") {
                        customState.trim().ifBlank { "Powder" }
                    } else {
                        selectedStateChip
                    }
                    onConfirm(title, selectedLaser, resolvedState, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.testTag("raman_spectrum_dialog_confirm_button")
            ) {
                Text(if (isEditMode) "Save" else "Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
