package com.example.ui.calculators.physical.kinetics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.AutoGraph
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.calculators.labtape.SmartLabTapeModeBanner
import com.example.ui.calculators.labtape.SmartLabTapeTopBarBadge
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark

/**
 * Screen 1 of the Chemical Kinetics & Model Fitter suite: "Kinetic Experiments" landing list.
 * Matches the layout, TopAppBar typography, search bar, cards, and Extended FAB standard of
 * "TLC Reaction Profiles" and "Lab Pomodoro".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KineticExperimentsListScreen(
    viewModel: KineticExperimentsViewModel,
    onBack: () -> Unit,
    onOpenExperiment: (KineticExperiment) -> Unit,
    importMode: Boolean = false
) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        viewModel.initialize(context)
    }

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filteredExperiments by viewModel.filteredExperiments.collectAsStateWithLifecycle()

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var experimentPendingRename by remember { mutableStateOf<KineticExperiment?>(null) }
    var experimentPendingDelete by remember { mutableStateOf<KineticExperiment?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Kinetic Experiments",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("kinetic_experiments_back_button")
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
                        if (importMode) {
                            SmartLabTapeTopBarBadge(modifier = Modifier.padding(end = 2.dp))
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Kinetics Model Fitter
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("kinetic_experiments_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Kinetics Model Fitter
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("kinetic_experiments_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Info"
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
                onClick = {
                    val created = viewModel.createExperiment()
                    onOpenExperiment(created)
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New Experiment", fontWeight = FontWeight.SemiBold) },
                containerColor = PrimaryPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_kinetic_experiment_fab")
            )
        },
        containerColor = BackgroundLight
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (importMode) {
                    SmartLabTapeModeBanner(
                        hint = "Open or create an experiment, fit a model, then return k, t₁/₂, t₉₀%, or R² directly to Tape."
                    )
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = "Search experiments, reactions, or best-fit models...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.setSearchQuery("") },
                                modifier = Modifier.testTag("clear_kinetic_search_button")
                            ) {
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
                        .testTag("kinetic_experiments_search_bar")
                )

                if (filteredExperiments.isEmpty()) {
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
                                imageVector = Icons.Default.Speed,
                                contentDescription = null,
                                tint = PrimaryPurple.copy(alpha = 0.6f),
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = if (searchQuery.isBlank()) {
                                    "No kinetic experiments yet"
                                } else {
                                    "No matching experiments"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                            Text(
                                text = "Create an experiment to enter decay, adsorption uptake, or fraction conversion data and compare kinetic models.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    val created = viewModel.createExperiment()
                                    onOpenExperiment(created)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                                modifier = Modifier.testTag("empty_new_kinetic_experiment_button")
                            ) {
                                Text("+ New Experiment")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("kinetic_experiments_list"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        items(filteredExperiments, key = { it.id }) { experiment ->
                            KineticExperimentCard(
                                experiment = experiment,
                                onSelect = {
                                    viewModel.openExperiment(experiment.id)
                                    onOpenExperiment(experiment)
                                },
                                onRename = { experimentPendingRename = experiment },
                                onRequestDelete = { experimentPendingDelete = experiment }
                            )
                        }
                    }
                }
            }
        }
    }

    val renameTarget = experimentPendingRename
    if (renameTarget != null) {
        RenameKineticExperimentDialog(
            initialName = renameTarget.name,
            onDismiss = { experimentPendingRename = null },
            onSave = { updatedName ->
                viewModel.renameExperiment(renameTarget.id, updatedName)
                experimentPendingRename = null
            }
        )
    }

    val deleteTarget = experimentPendingDelete
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { experimentPendingDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = "Delete Warning",
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = "Delete Experiment?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to delete \"${deleteTarget.name}\"? All saved (${deleteTarget.validPointCount}) data points and settings will be removed.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteExperiment(deleteTarget.id)
                        experimentPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_kinetic_experiment_button")
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { experimentPendingDelete = null },
                    modifier = Modifier.testTag("cancel_delete_kinetic_experiment_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Kinetics Model Fitter",
            title = "Audio Guide — Kinetic Experiments",
            subtitle = "Voice walkthrough for dataset entry, model fitting & AIC ranking coming soon",
            onDismiss = { showAudioGuideSheet = false }
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Kinetics Model Fitter",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = KineticScienceInfoSections
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KineticExperimentCard(
    experiment: KineticExperiment,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val modeBadgeColors = when (experiment.mode) {
        KineticDataMode.DECAY -> PrimaryPurple.copy(alpha = 0.12f) to PrimaryPurple
        KineticDataMode.UPTAKE -> Color(0xFFCCFBF1) to ScienceTeal
        KineticDataMode.FRACTION -> Color(0xFFFEF3C7) to Color(0xFFB45309)
    }
    val modeIcon = when (experiment.mode) {
        KineticDataMode.DECAY -> Icons.Default.TrendingDown
        KineticDataMode.UPTAKE -> Icons.Default.TrendingUp
        KineticDataMode.FRACTION -> Icons.Outlined.AutoGraph
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .testTag("kinetic_experiment_card_${experiment.id}")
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = experiment.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRename,
                        modifier = Modifier.testTag("edit_kinetic_experiment_${experiment.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Experiment Name",
                            tint = PrimaryPurple,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.testTag("delete_kinetic_experiment_${experiment.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete Experiment",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Data mode badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = modeBadgeColors.first
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = modeIcon,
                            contentDescription = null,
                            tint = modeBadgeColors.second,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = experiment.mode.badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = modeBadgeColors.second,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Point count pill
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = BackgroundLight
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timeline,
                            contentDescription = null,
                            tint = TextDark,
                            modifier = Modifier.size(13.dp)
                        )
                        val pts = experiment.validPointCount
                        Text(
                            text = if (pts == 1) "1 pt" else "$pts pts",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = TextDark,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Optional temperature pill
                experiment.formattedTemperaturePill?.let { tempLabel ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFFF7ED)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Thermostat,
                                contentDescription = null,
                                tint = Color(0xFFC2410C),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = tempLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFC2410C),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Winning model pill once fitted
                experiment.formattedBestModelPill?.let { bestLabel ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFDCFCE7)
                    ) {
                        Text(
                            text = bestLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ScienceEmerald,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Winning model half-life pill once fitted
                experiment.formattedBestHalfLifePill?.let { halfLifeLabel ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PrimaryPurple.copy(alpha = 0.10f)
                    ) {
                        Text(
                            text = halfLifeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryPurple,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenameKineticExperimentDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Rename Experiment",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Experiment Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_kinetic_experiment_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                enabled = text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                modifier = Modifier.testTag("confirm_rename_kinetic_experiment_button")
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

internal val KineticScienceInfoSections: List<Pair<String, String>> = listOf(
    "Data Direction Modes" to
        "Use Decay C(t) / Abs for decreasing species concentration or absorbance, Uptake q(t) for adsorption/sorption rising toward equilibrium qₑ, and Fraction α(t) for normalized conversion or drug release (0 → 1 or 0 → 100%).",
    "Units & Optional Temperature" to
        "Keeping consistent time and Y units ensures physically interpretable rate constants k and half-lives t₁/₂. Recording reaction temperature T lets you bridge fitted rate constants directly into Arrhenius & Activation Energy.",
    "Model Fitting Roadmap" to
        "The full suite compares 12 classical, adsorption, drug-release, and autocatalytic kinetic models using nonlinear regression and corrected Akaike Information Criterion (AICc)."
)
