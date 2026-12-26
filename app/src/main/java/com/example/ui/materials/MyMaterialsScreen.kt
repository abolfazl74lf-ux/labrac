package com.example.ui.materials

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.materials.ChemicalMaterial
import com.example.data.materials.PubChemNetworkClient
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.cos
import kotlin.math.sin

val INVENTORY_UNITS = listOf("g", "mg", "mL", "L", "pcs")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyMaterialsScreen(
    modifier: Modifier = Modifier,
    viewModel: MyMaterialsViewModel = run {
        val app = LocalContext.current.applicationContext as android.app.Application
        viewModel(factory = MyMaterialsViewModel.provideFactory(app))
    },
    onBack: (() -> Unit)? = null
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    val context = LocalContext.current
    val materials by viewModel.materials.collectAsState()
    val totalMaterialCount by viewModel.totalMaterialCount.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val sortOption by viewModel.sortOption.collectAsState()
    val isAscending by viewModel.isAscending.collectAsState()
    val fetchState by viewModel.fetchState.collectAsState()

    var sortMenuExpanded by remember { mutableStateOf(false) }
    var materialToEdit by remember { mutableStateOf<ChemicalMaterial?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var previewMaterial by remember { mutableStateOf<ChemicalMaterial?>(null) }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collectLatest { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = "My Materials",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "My Materials",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Chemical Inventory & CAS Lookup",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (materials.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    val csvBuilder = StringBuilder()
                                    csvBuilder.appendLine("Name,CAS,Molar Mass (g/mol),Quantity,Unit,Manufacturer,SMILES")
                                    materials.forEach { item ->
                                        val safeName = item.name.replace("\"", "\"\"")
                                        val safeMfg = item.manufacturer.replace("\"", "\"\"")
                                        val safeSmiles = item.structureSmiles.replace("\"", "\"\"")
                                        csvBuilder.appendLine(
                                            "\"$safeName\",\"${item.casNumber}\",${item.molarMass},\"${item.quantity}\",\"${item.unit}\",\"$safeMfg\",\"$safeSmiles\""
                                        )
                                    }
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Chemical Inventory Export")
                                        putExtra(Intent.EXTRA_TEXT, csvBuilder.toString())
                                    }
                                    context.startActivity(
                                        Intent.createChooser(sendIntent, "Export Chemical Inventory")
                                    )
                                },
                                modifier = Modifier.testTag("export_materials_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Export Inventory"
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for My Materials
                            },
                            modifier = Modifier.testTag("my_materials_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for My Materials
                            },
                            modifier = Modifier.testTag("my_materials_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind My Materials"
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
            FloatingActionButton(
                onClick = {
                    viewModel.resetFetchState()
                    materialToEdit = null
                    showAddDialog = true
                },
                modifier = Modifier.testTag("add_material_fab"),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "Add Chemical")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.onSearchQueryChanged(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 0.dp)
                    .testTag("search_materials_input"),
                placeholder = {
                    Text(
                        text = "Search name, CAS, stock, supplier...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(imageVector = Icons.Default.Search, contentDescription = "Search")
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                            Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Utility Row: Item count on left + Compact Sort Dropdown & Direction toggle on right
            val shownCount = materials.size
            val countLabel = if (searchQuery.isNotBlank() && totalMaterialCount > 0) {
                "$shownCount of $totalMaterialCount ${if (totalMaterialCount == 1) "material" else "materials"}"
            } else {
                "$shownCount ${if (shownCount == 1) "material" else "materials"}"
            }
            val chevronRotation by animateFloatAsState(
                targetValue = if (sortMenuExpanded) 180f else 0f,
                label = "sort_chevron_rotation"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("materials_count_label")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { sortMenuExpanded = true }
                                .testTag("sort_dropdown_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    width = 0.8.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Sort: ${sortOption.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Choose sort option",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .rotate(chevronRotation)
                                    )
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                            modifier = Modifier.testTag("sort_dropdown_menu")
                        ) {
                            MaterialSortOption.entries.forEach { option ->
                                val isSelected = sortOption == option
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        viewModel.onSortOptionSelected(option)
                                        sortMenuExpanded = false
                                    },
                                    modifier = Modifier.testTag("sort_menu_item_${option.name.lowercase()}")
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { viewModel.toggleSortDirection() },
                        modifier = Modifier.testTag("sort_direction_button")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                width = 0.8.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                        ) {
                            Box(
                                modifier = Modifier.size(30.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isAscending) {
                                        Icons.Rounded.ArrowUpward
                                    } else {
                                        Icons.Rounded.ArrowDownward
                                    },
                                    contentDescription = if (isAscending) {
                                        "Sorted ascending. Tap to sort descending."
                                    } else {
                                        "Sorted descending. Tap to sort ascending."
                                    },
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (materials.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(80.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Science,
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = if (searchQuery.isBlank()) "No Chemicals Saved Yet" else "No matching chemicals found",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (searchQuery.isBlank())
                                "Tap the + button to add reagents or lookup via CAS number from PubChem."
                            else
                                "Try searching by a different term or clear the filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(materials, key = { it.id }) { material ->
                        ChemicalMaterialCard(
                            material = material,
                            modifier = Modifier.animateItem(),
                            onStructureClick = { previewMaterial = material },
                            onEdit = {
                                viewModel.resetFetchState()
                                materialToEdit = material
                                showAddDialog = true
                            },
                            onDelete = {
                                viewModel.deleteMaterial(material)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddEditMaterialDialog(
            initialMaterial = materialToEdit,
            fetchState = fetchState,
            onFetchByCas = { cas -> viewModel.fetchByCasNumber(cas) },
            onDismiss = {
                showAddDialog = false
                materialToEdit = null
                viewModel.resetFetchState()
            },
            onSave = { updatedMaterial ->
                viewModel.saveMaterial(updatedMaterial)
                showAddDialog = false
                materialToEdit = null
                viewModel.resetFetchState()
            }
        )
    }

    previewMaterial?.let { item ->
        StructurePreviewDialog(
            material = item,
            onDismiss = { previewMaterial = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChemicalMaterialCard(
    material: ChemicalMaterial,
    onStructureClick: () -> Unit = {},
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val stockDisplay = material.formattedStock()
    val structureUrl = remember(material.structureSmiles, material.casNumber) {
        PubChemNetworkClient.buildStructureImageUrl(
            smiles = material.structureSmiles,
            casNumber = material.casNumber
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("chemical_card_${material.id}"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Compact 2D Molecular Structure Thumbnail (70.dp square)
            MolecularStructureThumbnail(
                imageUrl = structureUrl,
                chemicalName = material.name,
                modifier = Modifier
                    .size(70.dp)
                    .clickable(enabled = structureUrl != null) { onStructureClick() }
                    .testTag("chemical_structure_image_${material.id}")
            )

            // Right: Tightly balanced Info Column
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. Header Row: Material Name + Compact Edit/Delete Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = material.name.ifBlank { "Unnamed Chemical" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactIconAction(
                            onClick = onEdit,
                            contentDescription = "Edit ${material.name.ifBlank { "chemical" }}",
                            icon = Icons.Default.Edit,
                            tint = MaterialTheme.colorScheme.primary,
                            actionModifier = Modifier.testTag("edit_material_${material.id}")
                        )
                        CompactIconAction(
                            onClick = onDelete,
                            contentDescription = "Delete ${material.name.ifBlank { "chemical" }}",
                            icon = Icons.Default.Delete,
                            tint = MaterialTheme.colorScheme.error,
                            actionModifier = Modifier.testTag("delete_material_${material.id}")
                        )
                    }
                }

                // 2. Sleek Side-by-Side Metadata Pills: CAS, MW, Stock, Supplier
                val hasMetadata = material.casNumber.isNotBlank() ||
                    material.molarMass > 0.0 ||
                    stockDisplay.isNotBlank() ||
                    material.manufacturer.isNotBlank()

                if (hasMetadata) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (material.casNumber.isNotBlank()) {
                            CompactClickablePill(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(material.casNumber))
                                    Toast.makeText(
                                        context,
                                        "Copied CAS: ${material.casNumber}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                actionModifier = Modifier.testTag("cas_chip_${material.id}")
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    border = BorderStroke(
                                        width = 0.8.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                    )
                                ) {
                                    Text(
                                        text = "CAS: ${material.casNumber}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        if (material.molarMass > 0.0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                border = BorderStroke(
                                    width = 0.8.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            ) {
                                Text(
                                    text = "MW: ${"%.2f".format(material.molarMass)} g/mol",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (stockDisplay.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                                border = BorderStroke(
                                    width = 0.8.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                ),
                                modifier = Modifier.testTag("stock_chip_${material.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Inventory2,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Stock: $stockDisplay",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (material.manufacturer.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = 0.8.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            ) {
                                Text(
                                    text = material.manufacturer,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                // 3. Compact Single-Line SMILES Caption
                if (material.structureSmiles.isNotBlank()) {
                    Text(
                        text = "SMILES: ${material.structureSmiles}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            lineHeight = 14.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactIconAction(
    onClick: () -> Unit,
    contentDescription: String,
    icon: ImageVector,
    tint: Color,
    actionModifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Layout(
        content = {
            Box(
                modifier = actionModifier
                    .minimumInteractiveComponentSize()
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = false, radius = 18.dp),
                        role = Role.Button,
                        onClick = onClick
                    )
                    .semantics { this.contentDescription = contentDescription },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val visualSize = 34.dp.roundToPx()
        layout(visualSize, visualSize) {
            placeable.placeRelative(
                x = (visualSize - placeable.width) / 2,
                y = (visualSize - placeable.height) / 2
            )
        }
    }
}

@Composable
private fun CompactClickablePill(
    onClick: () -> Unit,
    actionModifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(
        content = {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
            Box(
                modifier = actionModifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onClick)
            )
        }
    ) { measurables, constraints ->
        val visualPlaceable = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val touchW = maxOf(visualPlaceable.width, 48.dp.roundToPx())
        val touchH = maxOf(visualPlaceable.height, 48.dp.roundToPx())
        val touchPlaceable = measurables[1].measure(
            Constraints.fixed(touchW, touchH)
        )
        layout(visualPlaceable.width, visualPlaceable.height) {
            visualPlaceable.placeRelative(0, 0)
            touchPlaceable.placeRelative(
                x = (visualPlaceable.width - touchPlaceable.width) / 2,
                y = (visualPlaceable.height - touchPlaceable.height) / 2
            )
        }
    }
}

@Composable
fun MolecularStructureThumbnail(
    imageUrl: String?,
    chemicalName: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        if (imageUrl.isNullOrBlank()) {
            FallbackMoleculeGraphic(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
            )
        } else {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "2D Molecular structure of $chemicalName",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp),
                loading = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                error = {
                    FallbackMoleculeGraphic(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp)
                    )
                }
            )
        }
    }
}

@Composable
fun FallbackMoleculeGraphic(modifier: Modifier = Modifier) {
    val primaryColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = size.minDimension * 0.42f
        val path = Path()
        val vertices = (0 until 6).map { i ->
            val angle = Math.toRadians((60.0 * i) - 30.0)
            Offset(
                x = cx + (radius * cos(angle)).toFloat(),
                y = cy + (radius * sin(angle)).toFloat()
            )
        }
        vertices.forEachIndexed { idx, pt ->
            if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        path.close()
        drawPath(
            path = path,
            color = primaryColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
        drawCircle(
            color = primaryColor,
            radius = radius * 0.55f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5.dp.toPx())
        )
    }
}

@Composable
fun StructurePreviewDialog(
    material: ChemicalMaterial,
    onDismiss: () -> Unit
) {
    val structureUrl = remember(material.structureSmiles, material.casNumber) {
        PubChemNetworkClient.buildStructureImageUrl(
            smiles = material.structureSmiles,
            casNumber = material.casNumber
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = material.name.ifBlank { "Molecular Structure" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (material.casNumber.isNotBlank()) {
                    Text(
                        text = "CAS: ${material.casNumber}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MolecularStructureThumbnail(
                    imageUrl = structureUrl,
                    chemicalName = material.name,
                    modifier = Modifier.size(220.dp)
                )
                if (material.structureSmiles.isNotBlank()) {
                    Text(
                        text = "SMILES: ${material.structureSmiles}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditMaterialDialog(
    initialMaterial: ChemicalMaterial?,
    fetchState: PubChemFetchState,
    onFetchByCas: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ChemicalMaterial) -> Unit
) {
    var name by remember { mutableStateOf(initialMaterial?.name ?: "") }
    var manufacturer by remember { mutableStateOf(initialMaterial?.manufacturer ?: "") }
    var molarMassText by remember {
        mutableStateOf(
            if (initialMaterial != null && initialMaterial.molarMass > 0.0)
                initialMaterial.molarMass.toString()
            else ""
        )
    }
    var casNumber by remember { mutableStateOf(initialMaterial?.casNumber ?: "") }
    var structureSmiles by remember { mutableStateOf(initialMaterial?.structureSmiles ?: "") }
    var quantityText by remember { mutableStateOf(initialMaterial?.quantity ?: "") }
    var selectedUnit by remember {
        mutableStateOf(
            initialMaterial?.unit?.takeIf { it.isNotBlank() } ?: INVENTORY_UNITS.first()
        )
    }
    var unitMenuExpanded by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(fetchState) {
        when (fetchState) {
            is PubChemFetchState.Success -> {
                if (fetchState.title.isNotBlank() && (name.isBlank() || name == initialMaterial?.name)) {
                    name = fetchState.title
                }
                if (fetchState.molarMass > 0.0) {
                    molarMassText = "%.2f".format(fetchState.molarMass)
                }
                if (fetchState.smiles.isNotBlank()) {
                    structureSmiles = fetchState.smiles
                }
                errorMessage = null
            }
            is PubChemFetchState.Error -> {
                errorMessage = fetchState.message
            }
            else -> {}
        }
    }

    val liveStructureUrl = remember(structureSmiles, casNumber) {
        PubChemNetworkClient.buildStructureImageUrl(
            smiles = structureSmiles,
            casNumber = casNumber
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialMaterial == null) "Add Chemical Material" else "Edit Chemical Material",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // CAS Number field with online PubChem Lookup button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = casNumber,
                        onValueChange = {
                            casNumber = it
                            errorMessage = null
                        },
                        label = { Text("CAS Number") },
                        placeholder = { Text("e.g. 7647-14-5") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("material_cas_input"),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Search
                        ),
                        keyboardActions = KeyboardActions(
                            onSearch = { onFetchByCas(casNumber) }
                        )
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    IconButton(
                        onClick = { onFetchByCas(casNumber) },
                        enabled = fetchState !is PubChemFetchState.Loading && casNumber.isNotBlank(),
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .testTag("fetch_cas_button")
                    ) {
                        if (fetchState is PubChemFetchState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = "Fetch via CAS",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = errorMessage != null) {
                    errorMessage?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .testTag("material_dialog_error")
                        )
                    }
                }

                // Chemical Name (Always editable)
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (errorMessage == "Chemical name is required.") {
                            errorMessage = null
                        }
                    },
                    label = { Text("Chemical Name *") },
                    placeholder = { Text("e.g. Sodium Chloride") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("material_name_input"),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    )
                )

                // Quantity & Unit Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { quantityText = it },
                        label = { Text("Quantity") },
                        placeholder = { Text("e.g. 500") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("material_quantity_input"),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        )
                    )

                    ExposedDropdownMenuBox(
                        expanded = unitMenuExpanded,
                        onExpandedChange = { unitMenuExpanded = !unitMenuExpanded },
                        modifier = Modifier.width(116.dp)
                    ) {
                        OutlinedTextField(
                            value = selectedUnit,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Unit") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitMenuExpanded)
                            },
                            singleLine = true,
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("material_unit_selector")
                        )
                        ExposedDropdownMenu(
                            expanded = unitMenuExpanded,
                            onDismissRequest = { unitMenuExpanded = false }
                        ) {
                            INVENTORY_UNITS.forEach { unitOption ->
                                DropdownMenuItem(
                                    text = { Text(unitOption) },
                                    onClick = {
                                        selectedUnit = unitOption
                                        unitMenuExpanded = false
                                    },
                                    modifier = Modifier.testTag("unit_option_$unitOption")
                                )
                            }
                        }
                    }
                }

                // Manufacturer / Supplier
                OutlinedTextField(
                    value = manufacturer,
                    onValueChange = { manufacturer = it },
                    label = { Text("Manufacturer / Supplier") },
                    placeholder = { Text("e.g. Sigma-Aldrich, Fisher") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("material_manufacturer_input"),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    )
                )

                // Molar Mass
                OutlinedTextField(
                    value = molarMassText,
                    onValueChange = { molarMassText = it },
                    label = { Text("Molar Mass (g/mol)") },
                    placeholder = { Text("e.g. 58.44") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("material_molarmass_input"),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    )
                )

                // SMILES Structure + Live 2D Structure Preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = structureSmiles,
                        onValueChange = { structureSmiles = it },
                        label = { Text("Structure (SMILES)") },
                        placeholder = { Text("e.g. [Na+].[Cl-]") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("material_smiles_input"),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done
                        )
                    )

                    if (structureSmiles.isNotBlank() || casNumber.isNotBlank()) {
                        MolecularStructureThumbnail(
                            imageUrl = liveStructureUrl,
                            chemicalName = name.ifBlank { "Preview" },
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMessage = "Chemical name is required."
                        return@Button
                    }
                    val mm = molarMassText.toDoubleOrNull() ?: 0.0
                    val material = ChemicalMaterial(
                        id = initialMaterial?.id ?: 0L,
                        name = name.trim(),
                        manufacturer = manufacturer.trim(),
                        molarMass = mm,
                        casNumber = casNumber.trim(),
                        structureSmiles = structureSmiles.trim(),
                        quantity = quantityText.trim(),
                        unit = selectedUnit,
                        notes = initialMaterial?.notes ?: "",
                        createdAt = initialMaterial?.createdAt ?: System.currentTimeMillis()
                    )
                    onSave(material)
                },
                modifier = Modifier.testTag("save_material_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_material_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
