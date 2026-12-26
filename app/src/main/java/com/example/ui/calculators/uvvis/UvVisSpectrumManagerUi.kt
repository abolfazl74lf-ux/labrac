package com.example.ui.calculators.uvvis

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
import androidx.compose.material.icons.filled.ShowChart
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
 * Science behind UV-Vis spectroscopy, electronic transitions, LSPR, Kubelka–Munk & Tauc plots.
 */
val UvVisScienceInfoSections: List<Pair<String, String>> = listOf(
    "Beer–Lambert Law & Absorbance" to
        "UV-Visible spectroscopy measures the absorption of photons (190–1100 nm) that promote valence electrons to higher energy orbitals.\n\n" +
        "A = −log₁₀(T) = ε · b · c\n\n" +
        "• A = Absorbance (unitless)\n" +
        "• T = Transmittance (%T / 100)\n" +
        "• ε = Molar absorptivity (M⁻¹cm⁻¹)\n" +
        "• b = Optical path length (typically 1.0 cm quartz cuvette)\n" +
        "• c = Molar concentration (mol/L)",
    "Electronic Transitions & Color" to
        "• π→π* (strong, ε ≈ 10³–10⁵): Alkenes, conjugated dienes/polyenes, aromatics, and dyes. Extended conjugation lowers the HOMO–LUMO gap, red-shifting λmax toward visible light.\n" +
        "• n→π* (weak, ε ≈ 10–100): Carbonyls (C=O), nitro, and azo groups.\n" +
        "• d–d & Charge Transfer (CT): Transition-metal complexes and oxide semiconductors.\n" +
        "• LSPR: Collective free-electron oscillation in metallic nanoparticles (Au ~520 nm, Ag ~405 nm).\n\n" +
        "A substance appears the complementary color of the visible wavelength it absorbs most strongly.",
    "Kubelka–Munk Reflectance (DRS)" to
        "For opaque powders and solid catalysts measured in Diffuse Reflectance mode (%R), absorbance is approximated via the Kubelka–Munk remission function:\n\n" +
        "F(R) = (1 − R)² / (2R)\n\n" +
        "where R = %R / 100. This transforms diffuse reflectance spectra into a quantity proportional to the absorption coefficient α for band gap extraction.",
    "Tauc Plot & Optical Band Gap (Eg)" to
        "The optical band gap Eg is estimated by plotting (α·hν)ⁿ (or (F(R)·hν)ⁿ) versus photon energy hν and extrapolating the steepest linear onset back to the baseline (y = 0):\n\n" +
        "hν (eV) = 1239.84 / λ (nm)\n" +
        "(α·hν)ⁿ = B · (hν − Eg)\n\n" +
        "• Direct Allowed: n = 2 (e.g., ZnO, CdS, BiVO₄)\n" +
        "• Indirect Allowed: n = ½ (e.g., anatase TiO₂, g-C₃N₄, WO₃)\n" +
        "• Direct Forbidden: n = ⅔   |   Indirect Forbidden: n = ⅓\n\n" +
        "Absorption edge wavelength: λ_edge = 1239.84 / Eg (nm).",
    "Practical Lab Tip" to
        "Always match your blank cuvette solvent to your sample and keep measurements well above the solvent's UV cutoff (e.g., Water/ACN 190 nm, EtOH/MeOH 205 nm, DCM 233 nm, DMSO/DMF 268 nm, Acetone 330 nm). Avoid fitting Tauc slopes inside the low-energy Urbach tail or flat saturated UV plateau."
)

/**
 * Compact active spectrum switcher bar displayed at the top of Tab 1 (UV-Vis Digitizer).
 */
@Composable
fun UvVisActiveSpectrumBar(
    activeProfile: UvVisSpectrumProfile?,
    totalProfilesCount: Int,
    yAxisQuantity: YAxisQuantity,
    nodeCount: Int,
    peakCount: Int,
    saveStatus: String,
    onOpenLibrary: () -> Unit,
    onCreateNew: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSaving = saveStatus.startsWith("Saving")
    val displayTitle = activeProfile?.title ?: "TiO₂ Reference (Sample)"
    val mediumText = activeProfile?.mediumOrSolvent?.takeIf { it.isNotBlank() }
        ?: if (yAxisQuantity == YAxisQuantity.REFLECTANCE) "Powder / DRS" else "Water"
    val modePill = "${yAxisQuantity.shortSymbol} • $mediumText"
    val statsLabel = "$nodeCount pts • $peakCount peaks"

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PrimaryPurple.copy(alpha = 0.12f),
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ShowChart,
                                contentDescription = null,
                                tint = PrimaryPurple,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = modePill,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = PrimaryPurple,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                            Text(
                                text = statsLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Auto-save indicator
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isSaving) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color(0xFFE8F5E9)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isSaving) Icons.Outlined.Sync else Icons.Outlined.CloudDone,
                            contentDescription = saveStatus,
                            tint = if (isSaving) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                Color(0xFF2E7D32)
                            },
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = saveStatus,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = if (isSaving) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                Color(0xFF1B5E20)
                            },
                            maxLines = 1
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenLibrary,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("uvvis_my_spectra_button"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = PrimaryPurple
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "My Spectra ($totalProfilesCount)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = onCreateNew,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("uvvis_new_spectrum_button"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = PrimaryPurple.copy(alpha = 0.14f),
                        contentColor = PrimaryPurple
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "New",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Bottom sheet displaying all saved UV-Vis spectrum profiles with search, thumbnails, switch, edit, and delete.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UvVisSavedSpectraBottomSheet(
    profiles: List<UvVisSpectrumProfile>,
    activeProfileId: String?,
    loadThumbnail: suspend (UvVisSpectrumProfile) -> Bitmap?,
    onSelectProfile: (String) -> Unit,
    onRequestCreateNew: () -> Unit,
    onRequestEdit: (UvVisSpectrumProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<UvVisSpectrumProfile?>(null) }

    val filteredProfiles = remember(profiles, searchQuery) {
        val q = normalizeUvVisText(searchQuery)
        if (q.isEmpty()) profiles
        else profiles.filter { p ->
            val hay = normalizeUvVisText("${p.title} ${p.mediumOrSolvent} ${p.yAxisQuantity} ${p.notes}")
            hay.contains(q)
        }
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
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "My UV-Vis Spectra (${profiles.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextDark
                    )
                    Text(
                        text = "Saved locally with calibration, traced curves, peaks & Tauc fits",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close saved spectra")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Search title, solvent, mode…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                )
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onRequestCreateNew()
                    },
                    modifier = Modifier.heightIn(min = 52.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }

            if (filteredProfiles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching saved UV-Vis spectra.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredProfiles, key = { it.id }) { profile ->
                        UvVisSavedSpectrumRow(
                            profile = profile,
                            isActive = profile.id == activeProfileId,
                            loadThumbnail = loadThumbnail,
                            onSelect = {
                                onSelectProfile(profile.id)
                                onDismiss()
                            },
                            onEdit = { onRequestEdit(profile) },
                            onDelete = { pendingDelete = profile }
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Spectrum?") },
            text = {
                Text("Remove \"${target.title}\" along with its saved image, calibration, traced curve, peaks, and Tauc fit?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProfile(target.id)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun UvVisSavedSpectrumRow(
    profile: UvVisSpectrumProfile,
    isActive: Boolean,
    loadThumbnail: suspend (UvVisSpectrumProfile) -> Bitmap?,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var thumbnail by remember(profile.id, profile.imageFileName, profile.isSampleChart) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(profile.id, profile.imageFileName, profile.isSampleChart) {
        thumbnail = loadThumbnail(profile)
    }

    val yQty = remember(profile.yAxisQuantity) {
        runCatching { YAxisQuantity.valueOf(profile.yAxisQuantity) }.getOrDefault(YAxisQuantity.ABSORBANCE)
    }
    val dateText = remember(profile.updatedAtMillis) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(profile.updatedAtMillis))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                PrimaryPurple.copy(alpha = 0.08f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) PrimaryPurple else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 62.dp, height = 46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbnail
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Thumbnail for ${profile.title}",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.ShowChart,
                        contentDescription = null,
                        tint = PrimaryPurple.copy(alpha = 0.45f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = profile.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
                Text(
                    text = "${yQty.shortSymbol} • ${profile.mediumOrSolvent} • ${profile.controlNodes.size} pts • ${profile.peaks.size} peaks",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = PrimaryPurple,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (profile.notes.isNotBlank()) "${profile.notes} · $dateText" else "Updated $dateText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit ${profile.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete ${profile.title}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

/**
 * Dialog for creating a new UV-Vis spectrum profile or editing an existing profile's metadata.
 */
@Composable
fun UvVisSpectrumMetadataDialog(
    isCreatingNew: Boolean,
    initialTitle: String,
    initialQuantity: YAxisQuantity,
    initialMedium: String,
    initialNotes: String,
    onConfirm: (title: String, quantity: YAxisQuantity, medium: String, notes: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var quantity by remember { mutableStateOf(initialQuantity) }
    var medium by remember { mutableStateOf(initialMedium.ifBlank { "Water" }) }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isCreatingNew) "New UV-Vis Spectrum" else "Edit Spectrum Details",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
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
                    placeholder = { Text("e.g., ZnO Thin Film, Au NPs 20 nm") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("uvvis_meta_title_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Y-Axis Data Mode",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        YAxisQuantity.entries.forEach { option ->
                            val selected = quantity == option
                            FilterChip(
                                selected = selected,
                                onClick = { quantity = option },
                                label = { Text(option.shortSymbol, maxLines = 1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.16f),
                                    selectedLabelColor = PrimaryPurple
                                )
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Solvent / Medium",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UvVisWorkspaceStore.MEDIUM_PRESETS.forEach { preset ->
                            val selected = medium.equals(preset, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { medium = preset },
                                label = { Text(preset, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.16f),
                                    selectedLabelColor = PrimaryPurple
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = medium,
                        onValueChange = { medium = it },
                        label = { Text("Custom Solvent / Matrix") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    placeholder = { Text("Concentration, path length, synthesis batch…") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim().ifBlank { "Untitled UV-Vis Spectrum" }
                    val cleanMedium = medium.trim().ifBlank {
                        if (quantity == YAxisQuantity.REFLECTANCE) "Powder / DRS" else "Water"
                    }
                    onConfirm(cleanTitle, quantity, cleanMedium, notes.trim())
                },
                modifier = Modifier.testTag("uvvis_meta_save_button")
            ) {
                Text(if (isCreatingNew) "Create" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
