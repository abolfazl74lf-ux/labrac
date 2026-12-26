package com.example.ui.safety.sds

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import java.net.URLEncoder
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineSdsScreen(
    onBack: () -> Unit,
    viewModel: OfflineSdsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var selectedPdfFile by remember { mutableStateOf<SdsFile?>(null) }
    var fileToRename by remember { mutableStateOf<SdsFile?>(null) }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris: List<Uri> ->
            if (uris.isNotEmpty()) {
                viewModel.importPdfs(uris)
            }
        }
    )

    BackHandler(enabled = selectedPdfFile != null) {
        selectedPdfFile = null
    }

    if (fileToRename != null) {
        RenamePdfDialog(
            currentName = fileToRename!!.displayTitle,
            onDismiss = { fileToRename = null },
            onConfirm = { newTitle ->
                val success = viewModel.renamePdf(fileToRename!!, newTitle)
                if (!success) {
                    Toast.makeText(context, "Rename failed or file exists", Toast.LENGTH_SHORT).show()
                }
                fileToRename = null
            }
        )
    }

    if (selectedPdfFile != null) {
        PdfViewerScreen(
            file = selectedPdfFile!!.file,
            displayTitle = selectedPdfFile!!.displayTitle,
            onBack = { selectedPdfFile = null }
        )
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (uiState.isOnlineSearchMode) "Online SDS Search" else "Saved SDS PDFs",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("sds_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    // TODO: Connect audio guide for Offline SDS Library
                                },
                                modifier = Modifier.testTag("sds_audio_guide_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.HelpOutline,
                                    contentDescription = "Audio Guide"
                                )
                            }
                            IconButton(
                                onClick = {
                                    // TODO: Connect science info dialog/sheet for Offline SDS Library
                                },
                                modifier = Modifier.testTag("sds_science_info_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = "Science Behind Offline SDS Library"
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
                if (!uiState.isOnlineSearchMode) {
                    FloatingActionButton(
                        onClick = {
                            documentLauncher.launch(arrayOf("application/pdf"))
                        },
                        modifier = Modifier.testTag("sds_import_fab")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Import SDS PDFs")
                    }
                }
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
                        .widthIn(max = 640.dp)
                ) {
                    TabRow(selectedTabIndex = if (uiState.isOnlineSearchMode) 0 else 1) {
                        Tab(
                            selected = uiState.isOnlineSearchMode,
                            onClick = { viewModel.setOnlineSearchMode(true) },
                            text = { Text("Search Online") },
                            modifier = Modifier.testTag("sds_tab_online")
                        )
                        Tab(
                            selected = !uiState.isOnlineSearchMode,
                            onClick = { viewModel.setOnlineSearchMode(false) },
                            text = { Text("Saved Offline") },
                            modifier = Modifier.testTag("sds_tab_offline")
                        )
                    }

                    Crossfade(targetState = uiState.isOnlineSearchMode, label = "TabSwitch") { isOnline ->
                        if (isOnline) {
                            OnlineSearchTab(
                                query = uiState.query,
                                onQueryChanged = viewModel::onQueryChanged,
                                onSearch = { url ->
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Unable to open browser", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        } else {
                            SavedOfflineTab(
                                savedFiles = uiState.savedFiles,
                                filterQuery = uiState.offlineFilterQuery,
                                onFilterQueryChanged = viewModel::onOfflineFilterQueryChanged,
                                importProgress = uiState.importProgress,
                                isUpgradingMetadata = uiState.isUpgradingMetadata,
                                onFileClick = { sdsFile ->
                                    selectedPdfFile = sdsFile
                                },
                                onShareClick = { sdsFile ->
                                    shareSdsPdf(context, sdsFile)
                                },
                                onDeleteClick = { sdsFile ->
                                    viewModel.deletePdf(sdsFile.file)
                                },
                                onRenameClick = { sdsFile ->
                                    fileToRename = sdsFile
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OnlineSearchTab(
    query: String,
    onQueryChanged: (String) -> Unit,
    onSearch: (String) -> Unit
) {
    val context = LocalContext.current

    val handleSearch = { urlTemplate: (String) -> String ->
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) {
            Toast.makeText(context, "Please enter a chemical name or CAS number", Toast.LENGTH_SHORT).show()
        } else {
            val encodedQuery = URLEncoder.encode(trimmedQuery, "UTF-8")
            onSearch(urlTemplate(encodedQuery))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChanged,
                label = { Text("Chemical Name or CAS") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sds_online_search_input"),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Tip",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Tip: The Direct PDF Search will directly return manufacturer .pdf files for instant download.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text("Search External Databases", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    handleSearch { encodedQuery ->
                        "https://www.google.com/search?q=${encodedQuery}+Safety+Data+Sheet+SDS+filetype:pdf"
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sds_direct_pdf_search_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text("Direct SDS PDF Search (Google Docs)")
                    Text(
                        text = "Direct 1-click PDF download from major manufacturers",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            FilledTonalButton(
                onClick = {
                    handleSearch { encodedQuery ->
                        "https://www.fishersci.com/us/en/catalog/search/sds?keyword=${encodedQuery}"
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sds_fisher_search_button")
            ) {
                Text("Search Fisher Scientific SDS")
            }

            Spacer(modifier = Modifier.height(12.dp))

            FilledTonalButton(
                onClick = {
                    handleSearch { encodedQuery ->
                        "https://pubchem.ncbi.nlm.nih.gov/#query=${encodedQuery}"
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sds_pubchem_search_button")
            ) {
                Text("Search PubChem (NIH)")
            }

            Spacer(modifier = Modifier.height(12.dp))

            FilledTonalButton(
                onClick = {
                    handleSearch { encodedQuery ->
                        "https://www.sigmaaldrich.com/US/en/search/${encodedQuery}?focus=documents"
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sds_sigma_search_button")
            ) {
                Text("Search Sigma-Aldrich Documents")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedOfflineTab(
    savedFiles: List<SdsFile>,
    filterQuery: String,
    onFilterQueryChanged: (String) -> Unit,
    importProgress: SdsImportProgress?,
    isUpgradingMetadata: Boolean,
    onFileClick: (SdsFile) -> Unit,
    onShareClick: (SdsFile) -> Unit,
    onDeleteClick: (SdsFile) -> Unit,
    onRenameClick: (SdsFile) -> Unit
) {
    val filteredFiles = remember(savedFiles, filterQuery) {
        val needle = filterQuery.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) {
            savedFiles
        } else {
            savedFiles.filter { sds ->
                sds.displayTitle.lowercase(Locale.ROOT).contains(needle) ||
                    (sds.casNumber?.lowercase(Locale.ROOT)?.contains(needle) == true) ||
                    sds.originalFileName.lowercase(Locale.ROOT).contains(needle) ||
                    sds.name.lowercase(Locale.ROOT).contains(needle)
            }
        }
    }

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(modifier = Modifier.fillMaxSize()) {
        if (savedFiles.isNotEmpty() || filterQuery.isNotEmpty()) {
            OutlinedTextField(
                value = filterQuery,
                onValueChange = onFilterQueryChanged,
                placeholder = { Text("Filter by chemical, CAS, or filename") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    if (filterQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onFilterQueryChanged("") },
                            modifier = Modifier.testTag("sds_offline_filter_clear")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Clear Filter")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("sds_offline_filter_input")
            )
        }

        AnimatedVisibility(visible = importProgress != null || isUpgradingMetadata) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("sds_import_progress_banner")
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    val statusText = when {
                        importProgress != null -> {
                            val currentIdx = (importProgress.processedCount + 1)
                                .coerceAtMost(importProgress.totalCount)
                            "Importing SDS $currentIdx of ${importProgress.totalCount}: ${importProgress.currentFileName}"
                        }
                        else -> "Reading chemical names & CAS numbers from saved SDS PDFs..."
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (importProgress != null && importProgress.totalCount > 0) {
                        LinearProgressIndicator(
                            progress = {
                                (importProgress.processedCount.toFloat() / importProgress.totalCount.toFloat())
                                    .coerceIn(0.05f, 1f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        if (savedFiles.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Icon(
                        Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("No offline SDS PDFs saved.")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap the + button to import one or more downloaded PDFs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (filteredFiles.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("No matching SDS PDFs")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Try another chemical name, CAS number, or filename.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("sds_saved_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = 88.dp + navBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredFiles, key = { it.file.absolutePath }) { sdsFile ->
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = {
                            if (it == SwipeToDismissBoxValue.EndToStart || it == SwipeToDismissBoxValue.StartToEnd) {
                                onDeleteClick(sdsFile)
                                true
                            } else {
                                false
                            }
                        }
                    )

                    SwipeToDismissBox(
                        state = dismissState,
                        backgroundContent = {
                            val color by animateColorAsState(
                                targetValue = if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    Color.Transparent
                                },
                                label = "SwipeBgColor"
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(color, shape = MaterialTheme.shapes.medium)
                                    .padding(horizontal = 20.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        },
                        content = {
                            SdsSavedCard(
                                sdsFile = sdsFile,
                                onClick = { onFileClick(sdsFile) },
                                onShareClick = { onShareClick(sdsFile) },
                                onRenameClick = { onRenameClick(sdsFile) },
                                onDeleteClick = { onDeleteClick(sdsFile) }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SdsSavedCard(
    sdsFile: SdsFile,
    onClick: () -> Unit,
    onShareClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sds_card_${sdsFile.name}"),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.PictureAsPdf,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sdsFile.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val subtitle = if (!sdsFile.casNumber.isNullOrBlank()) {
                        "CAS ${sdsFile.casNumber} • ${sdsFile.sizeFormatted}"
                    } else {
                        sdsFile.sizeFormatted
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    sdsFile.signalWord?.let { signal ->
                        SignalWordBadge(signalWord = signal)
                    }
                }
            }
            Box {
                IconButton(
                    onClick = { expanded = true },
                    modifier = Modifier.testTag("sds_card_menu_${sdsFile.name}")
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More Options")
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Open") },
                        onClick = {
                            expanded = false
                            onClick()
                        },
                        leadingIcon = {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = "Open")
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Share") },
                        onClick = {
                            expanded = false
                            onShareClick()
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Share, contentDescription = "Share")
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = {
                            expanded = false
                            onRenameClick()
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Edit, contentDescription = "Rename")
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            expanded = false
                            onDeleteClick()
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SignalWordBadge(signalWord: String) {
    val isDanger = signalWord.equals("Danger", ignoreCase = true)
    val bgColor = if (isDanger) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        Color(0xFFFEF3C7)
    }
    val textColor = if (isDanger) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        Color(0xFF92400E)
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = if (isDanger) "Danger" else "Warning",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = textColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private fun shareSdsPdf(context: Context, sdsFile: SdsFile) {
    try {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            sdsFile.file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "${sdsFile.displayTitle} SDS")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share ${sdsFile.displayTitle} SDS"))
    } catch (e: Exception) {
        Toast.makeText(context, "Unable to share SDS PDF", Toast.LENGTH_SHORT).show()
    }
}
