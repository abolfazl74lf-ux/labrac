package com.example.ui.calculators.physical.shelflife

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale

const val ROUTE_KINETIC_SHELF_LIFE = "kinetic_shelf_life_stability"

private val SHELF_LIFE_TABS = listOf("Isothermal", "Arrhenius", "Q₁₀ & ASAP", "Applied")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfLifeScreen(
    viewModel: ShelfLifeViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showShareMenu by remember { mutableStateOf(false) }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var showStudiesSheet by remember { mutableStateOf(false) }
    var showNewStudyDialog by remember { mutableStateOf(false) }
    var editingStudy by remember { mutableStateOf<ShelfLifeStudyProfile?>(null) }
    var showSamplesMenu by remember { mutableStateOf(false) }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.generateCsvExport().toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("Could not open output stream")
            }.onSuccess {
                Toast.makeText(context, "CSV exported successfully.", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Failed to export CSV file.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(context) {
        viewModel.initialize(context)
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.saveNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.saveNow()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun launchShare(subject: String, body: String, chooserTitle: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }.onFailure {
            Toast.makeText(context, "No share app available.", Toast.LENGTH_SHORT).show()
        }
    }

    val activeAccent = domainAccentColor(state.domain)

    Scaffold(
        containerColor = BackgroundLight,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Shelf-Life & Stability",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.saveNow()
                            onBack()
                        },
                        modifier = Modifier.testTag("shelf_life_back_button")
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
                        Box {
                            IconButton(
                                onClick = { showShareMenu = true },
                                modifier = Modifier.testTag("shelf_life_share_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share or export study")
                            }
                            DropdownMenu(
                                expanded = showShareMenu,
                                onDismissRequest = { showShareMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Share Stability Report (Text)") },
                                    leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                                    onClick = {
                                        showShareMenu = false
                                        launchShare(
                                            subject = "${state.studyTitle} — Stability Report",
                                            body = viewModel.generateShareReportText(),
                                            chooserTitle = "Share Stability Report"
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Export Study Data (CSV)") },
                                    leadingIcon = { Icon(Icons.Outlined.TableChart, contentDescription = null) },
                                    onClick = {
                                        showShareMenu = false
                                        val safeName = state.studyTitle
                                            .lowercase(Locale.US)
                                            .replace(Regex("[^a-z0-9]+"), "_")
                                            .trim('_')
                                            .ifBlank { "shelf_life_study" }
                                        csvExportLauncher.launch("${safeName}.csv")
                                    }
                                )
                            }
                        }
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("shelf_life_audio_guide_button")
                        ) {
                            Icon(Icons.Outlined.HelpOutline, contentDescription = "Audio Guide")
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("shelf_life_science_info_button")
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, contentDescription = "Science Info")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // 1. Compact Active Study Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = state.studyTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = activeAccent.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = state.domain.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = activeAccent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = ScienceTeal,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (state.isSavedIndicatorVisible) "Saved" else "Saving…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (state.isSavedIndicatorVisible) ScienceTeal else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { showStudiesSheet = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("shelf_life_my_studies_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "My Studies (${state.studies.size})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        FilledTonalButton(
                            onClick = { showNewStudyDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("shelf_life_new_study_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = "New",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // 2. Compact Domain Mode Bar + Samples Dropdown
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StabilityDomain.entries.forEach { domain ->
                                val selected = state.domain == domain
                                val accent = domainAccentColor(domain)
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setDomain(domain) },
                                    label = {
                                        Text(
                                            text = domain.label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.copy(alpha = 0.14f),
                                        selectedLabelColor = accent
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("shelf_life_domain_${domain.name.lowercase()}")
                                )
                            }
                        }

                        Box {
                            OutlinedButton(
                                onClick = { showSamplesMenu = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("shelf_life_samples_button")
                            ) {
                                Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Samples",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(
                                expanded = showSamplesMenu,
                                onDismissRequest = { showSamplesMenu = false }
                            ) {
                                val domainPresets = ShelfLifePresets.presetsForDomain(state.domain)
                                val otherPresets = ShelfLifePresets.allPresets.filterNot { it.domain == state.domain }

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${state.domain.label} Samples",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = activeAccent
                                        )
                                    },
                                    enabled = false,
                                    onClick = {}
                                )
                                domainPresets.forEach { preset ->
                                    DropdownMenuItem(
                                        text = {
                                            Column(modifier = Modifier.widthIn(max = 270.dp)) {
                                                Text(preset.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                                Text(
                                                    preset.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2
                                                )
                                            }
                                        },
                                        onClick = {
                                            showSamplesMenu = false
                                            viewModel.loadPreset(preset)
                                        }
                                    )
                                }
                                if (otherPresets.isNotEmpty()) {
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Other Domains",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        enabled = false,
                                        onClick = {}
                                    )
                                    otherPresets.forEach { preset ->
                                        DropdownMenuItem(
                                            text = {
                                                Column(modifier = Modifier.widthIn(max = 270.dp)) {
                                                    Text(
                                                        text = "[${preset.domain.label}] ${preset.title}",
                                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                                    )
                                                    Text(
                                                        preset.subtitle,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            },
                                            onClick = {
                                                showSamplesMenu = false
                                                viewModel.loadPreset(preset)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. 4-Tab Fixed Row
            PrimaryTabRow(
                selectedTabIndex = state.selectedTab.coerceIn(0, SHELF_LIFE_TABS.lastIndex),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = PrimaryPurple
            ) {
                SHELF_LIFE_TABS.forEachIndexed { idx, label ->
                    Tab(
                        selected = state.selectedTab == idx,
                        onClick = { viewModel.selectTab(idx) },
                        text = {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (state.selectedTab == idx) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("shelf_life_tab_$idx")
                    )
                }
            }

            // 4. Complete Tab Content (Tabs 1–4)
            when (state.selectedTab) {
                0 -> IsothermalTabContent(state = state, viewModel = viewModel)
                1 -> ArrheniusTabContent(state = state, viewModel = viewModel)
                2 -> Q10AsapTabContent(state = state, viewModel = viewModel)
                else -> AppliedTabContent(state = state, viewModel = viewModel)
            }
        }
    }

    if (showStudiesSheet) {
        ShelfLifeStudiesBottomSheet(
            studies = state.studies,
            activeStudyId = state.activeStudyId,
            onDismiss = { showStudiesSheet = false },
            onSelectStudy = viewModel::selectStudy,
            onNewStudyClick = { showNewStudyDialog = true },
            onEditStudyClick = { editingStudy = it },
            onDeleteStudyConfirm = viewModel::deleteStudy
        )
    }

    if (showNewStudyDialog) {
        ShelfLifeStudyFormDialog(
            dialogTitle = "New Stability Study",
            confirmLabel = "Create",
            initialDomain = state.domain,
            onDismiss = { showNewStudyDialog = false },
            onConfirm = { title, domain, notes ->
                showNewStudyDialog = false
                viewModel.createStudy(title, domain, notes)
            }
        )
    }

    editingStudy?.let { study ->
        ShelfLifeStudyFormDialog(
            dialogTitle = "Edit Study Details",
            confirmLabel = "Save",
            initialTitle = study.title,
            initialDomain = study.resolveDomain(),
            initialNotes = study.notes,
            onDismiss = { editingStudy = null },
            onConfirm = { title, domain, notes ->
                editingStudy = null
                viewModel.renameOrUpdateStudy(study.id, title, domain, notes)
            }
        )
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Kinetic Shelf-Life & Stability",
            title = "Audio Guide — Kinetic Shelf-Life & Stability",
            subtitle = "Voice walkthrough for ICH Q1E shelf-life, Arrhenius extrapolation, Q₁₀, ASAP & WVTR coming soon",
            onDismiss = { showAudioGuideSheet = false }
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Kinetic Shelf-Life",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "ICH Q1E & CLSI EP25" to
                    "0th, 1st, and 2nd order linearizations are compared on the original response scale using AICc. Shelf-life uses the one-sided 95% lower confidence bound (ICH Q1E) for potency or two-sided 95% drift limits (CLSI EP25) for sensors and assay kits.",
                "Arrhenius Extrapolation" to
                    "Temperature dependence follows ln k = ln A − Eₐ/(RT), yielding activation energy Eₐ (kJ/mol and kcal/mol), pre-exponential factor A, effective Q₁₀, and storage-temperature shelf-life predictions across 4–40 °C.",
                "ASTM F1980 Q₁₀ & ASAP" to
                    "Q₁₀ accelerated aging scales test time via AF = Q₁₀^((T_accel − T_storage)/10). Waterman's ASAP model adds a humidity term (B·RH%) to capture moisture-sensitive solid formulations.",
                "USP <1079> MKT, WVTR, Weibull & Microbial" to
                    "Weighted Mean Kinetic Temperature quantifies thermal excursions via log-sum-exp integration. Labuza WVTR models moisture ingress through barrier packaging, Weibull analyzes sensory/failure survival (B₁₀, B₅₀), and microbial spoilage combines lag phase with log-linear growth."
            )
        )
    }
}
