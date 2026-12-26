package com.example.ui.databases

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.databases.ChemicalDatabaseItem
import com.example.data.databases.DatabaseAccessType
import com.example.data.databases.DatabaseCategory
import com.example.data.databases.isValidHttpUrl
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChemicalDatabasesScreen(
    viewModel: ChemicalDatabasesViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var searchDialogDatabase by remember { mutableStateOf<ChemicalDatabaseItem?>(null) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var editingCustomDatabase by remember { mutableStateOf<ChemicalDatabaseItem?>(null) }
    var deletingCustomDatabase by remember { mutableStateOf<ChemicalDatabaseItem?>(null) }

    LaunchedEffect(context) {
        viewModel.initialize(context)
    }

    val openExternalUrl: (String) -> Unit = { url ->
        if (!isValidHttpUrl(url)) {
            scope.launch {
                snackbarHostState.showSnackbar("Invalid link URL.")
            }
        } else {
            val opened = runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(intent)
            }.isSuccess
            if (!opened) {
                scope.launch {
                    snackbarHostState.showSnackbar("No browser app found to open this link.")
                }
            }
        }
    }

    val copyUrlToClipboard: (ChemicalDatabaseItem) -> Unit = { db ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(db.name, db.mainUrl))
            scope.launch {
                snackbarHostState.showSnackbar("Copied ${db.domain} link")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Reference Databases",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Trusted Chemistry, Spectra & Materials Portals",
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
                        modifier = Modifier.testTag("databases_back_button")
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
                            onClick = {
                                // TODO: Connect audio guide for Reference Databases
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("databases_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Reference Databases
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("databases_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "About Reference Databases"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingCustomDatabase = null
                    showCustomDialog = true
                },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null
                    )
                },
                text = { Text("Add Custom") },
                modifier = Modifier.testTag("add_custom_database_fab")
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                // Single-line Search Bar
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("databases_search_input"),
                    placeholder = {
                        Text(
                            text = "Search databases, tags, or domains...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.onSearchQueryChange("") },
                                modifier = Modifier.testTag("databases_search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )

                // Filter Chips: All, Pinned, and Categories
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = uiState.selectedCategory == null && !uiState.pinnedOnly,
                            onClick = {
                                viewModel.onCategorySelected(null)
                                if (uiState.pinnedOnly) viewModel.togglePinnedOnly()
                            },
                            label = { Text("All") },
                            modifier = Modifier.testTag("filter_chip_all")
                        )
                    }
                    item {
                        val pinCount = uiState.pinnedIds.size
                        FilterChip(
                            selected = uiState.pinnedOnly,
                            onClick = viewModel::togglePinnedOnly,
                            label = {
                                Text(if (pinCount > 0) "Pinned ($pinCount)" else "Pinned")
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (uiState.pinnedOnly) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("filter_chip_pinned")
                        )
                    }
                    items(DatabaseCategory.entries, key = { it.name }) { category ->
                        FilterChip(
                            selected = uiState.selectedCategory == category,
                            onClick = {
                                val next = if (uiState.selectedCategory == category) null else category
                                viewModel.onCategorySelected(next)
                            },
                            label = { Text(category.displayName) },
                            modifier = Modifier.testTag("filter_chip_${category.name.lowercase()}")
                        )
                    }
                }

                if (uiState.databases.isEmpty()) {
                    EmptyDatabasesState(
                        pinnedOnly = uiState.pinnedOnly,
                        searchQuery = uiState.searchQuery,
                        onClearFilters = viewModel::clearFilters
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("databases_list"),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(uiState.databases, key = { it.id }) { database ->
                            val isPinned = database.id in uiState.pinnedIds
                            DatabaseCard(
                                database = database,
                                isPinned = isPinned,
                                activeQuery = uiState.searchQuery,
                                onOpenUrl = { openExternalUrl(database.mainUrl) },
                                onCopyUrl = { copyUrlToClipboard(database) },
                                onTogglePin = { viewModel.togglePin(database.id) },
                                onQuickSearch = { searchDialogDatabase = database },
                                onTagClick = { tag -> viewModel.onTagClicked(tag) },
                                onEdit = if (database.isCustom) {
                                    {
                                        editingCustomDatabase = database
                                        showCustomDialog = true
                                    }
                                } else {
                                    null
                                },
                                onDelete = if (database.isCustom) {
                                    { deletingCustomDatabase = database }
                                } else {
                                    null
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Reference Databases",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for chemical & spectral portals coming soon"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "About Reference Databases",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Cross-Referencing Best Practices" to
                    "Always verify chemical identity with at least two identifiers (name, formula, CAS number, or InChIKey) when pulling physical properties, spectra, or GHS safety classifications.",
                "Spectroscopy & Materials Portals" to
                    "Compare experimental FT-IR, Raman, NMR, UV-Vis, and XRD data against primary reference archives such as NIST WebBook, SDBS, MassBank, RRUFF, COD, and Materials Project.",
                "Direct Search & Custom Links" to
                    "Databases supporting URL query parameters display a Search button to look up compounds directly. Use + Add Custom to pin institutional libraries, ELNs, or internal SDS portals locally on your device.",
                "Safety & Regulatory Data" to
                    "For hazardous handling, consult CAMEO Chemicals, ECHA Substance Infocards, ILO-WHO ICSC, and the NIOSH Pocket Guide alongside your institution's current supplier SDS."
            )
        )
    }

    searchDialogDatabase?.let { db ->
        DirectCompoundSearchDialog(
            database = db,
            onDismiss = { searchDialogDatabase = null },
            onLaunchSearch = { searchUrl ->
                searchDialogDatabase = null
                openExternalUrl(searchUrl)
            }
        )
    }

    if (showCustomDialog) {
        CustomDatabaseDialog(
            initialItem = editingCustomDatabase,
            onDismiss = {
                showCustomDialog = false
                editingCustomDatabase = null
            },
            onSave = { existingId, name, url, category, tagsRaw, description, accessType, searchTemplate ->
                val ok = viewModel.saveCustomDatabase(
                    existingId = existingId,
                    name = name,
                    url = url,
                    category = category,
                    tagsRaw = tagsRaw,
                    description = description,
                    accessType = accessType,
                    searchUrlTemplateRaw = searchTemplate
                )
                if (ok) {
                    scope.launch {
                        val message = if (existingId != null) {
                            "Updated \"$name\""
                        } else {
                            "Added \"$name\""
                        }
                        snackbarHostState.showSnackbar(message)
                    }
                }
                ok
            }
        )
    }

    deletingCustomDatabase?.let { db ->
        DeleteCustomDatabaseDialog(
            database = db,
            onDismiss = { deletingCustomDatabase = null },
            onConfirmDelete = {
                viewModel.deleteCustomDatabase(db.id)
                deletingCustomDatabase = null
                scope.launch {
                    snackbarHostState.showSnackbar("Removed \"${db.name}\"")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun DatabaseCard(
    database: ChemicalDatabaseItem,
    isPinned: Boolean,
    activeQuery: String,
    onOpenUrl: () -> Unit,
    onCopyUrl: () -> Unit,
    onTogglePin: () -> Unit,
    onQuickSearch: () -> Unit,
    onTagClick: (String) -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val borderColor = if (isPinned) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onOpenUrl,
                onLongClick = onCopyUrl,
                onLongClickLabel = "Copy database URL"
            )
            .testTag("database_card_${database.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isPinned) 2.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp)
        ) {
            // Header row: Name + Pin + Open
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = database.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text(
                        text = database.domain,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onTogglePin,
                    modifier = Modifier.testTag("pin_button_${database.id}")
                ) {
                    Icon(
                        imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (isPinned) "Unpin ${database.name}" else "Pin ${database.name} to top",
                        tint = if (isPinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onOpenUrl,
                    modifier = Modifier.testTag("open_button_${database.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInNew,
                        contentDescription = "Open ${database.name}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Category + Access + Custom pills
            FlowRow(
                modifier = Modifier.padding(top = 4.dp, end = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = database.category.displayName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )

                val accessBg = if (database.accessType == DatabaseAccessType.OPEN) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
                }
                val accessFg = if (database.accessType == DatabaseAccessType.OPEN) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onTertiaryContainer
                }
                Surface(
                    color = accessBg,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = database.accessType.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = accessFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                if (database.isCustom) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "Custom",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Description
            Text(
                text = database.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp, bottom = 8.dp)
            )

            // Interactive Tag Pills
            FlowRow(
                modifier = Modifier.padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                database.supportTags.forEach { tag ->
                    val isMatchedTag = activeQuery.trim().equals(tag, ignoreCase = true)
                    Surface(
                        onClick = { onTagClick(tag) },
                        color = if (isMatchedTag) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("database_tag_${database.id}_${tag.lowercase().replace(' ', '_')}")
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = if (isMatchedTag) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 6.dp, end = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            // Compact Action Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (database.supportsDirectSearch) {
                    TextButton(
                        onClick = onQuickSearch,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("quick_search_button_${database.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "  Search compound",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
                    Text(
                        text = "Direct search unavailable",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onEdit != null) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("edit_custom_db_${database.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit ${database.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (onDelete != null) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_custom_db_${database.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete ${database.name}",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onCopyUrl,
                        modifier = Modifier.testTag("copy_url_button_${database.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy ${database.name} link",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDatabasesState(
    pinnedOnly: Boolean,
    searchQuery: String,
    onClearFilters: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = if (pinnedOnly) Icons.Outlined.StarOutline else Icons.Default.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (pinnedOnly && searchQuery.isBlank()) {
                "No pinned databases yet"
            } else {
                "No matching databases found"
            },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (pinnedOnly && searchQuery.isBlank()) {
                "Tap the pin icon on any database card to keep your go-to references at the top."
            } else {
                "Try a different keyword, tag, domain, or clear active filters."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        TextButton(
            onClick = onClearFilters,
            modifier = Modifier.testTag("clear_database_filters_button")
        ) {
            Text("Clear Filters")
        }
    }
}
