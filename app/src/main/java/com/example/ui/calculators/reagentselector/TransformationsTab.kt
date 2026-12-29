package com.example.ui.calculators.reagentselector

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.reagents.ChemicalReagent
import com.example.data.reagents.SyntheticTransformation

@Composable
fun TransformationsTab(
    transformations: List<SyntheticTransformation>,
    allTransformations: List<SyntheticTransformation>,
    reagentsMap: Map<String, ChemicalReagent>,
    allReagents: List<ChemicalReagent>,
    availableSourceGroups: List<String>,
    fromGroup: String?,
    toGroup: String?,
    onSelectFromGroup: (String?) -> Unit,
    onSelectToGroup: (String?) -> Unit,
    onClearFromTo: () -> Unit,
    onShowAllFromSource: () -> Unit,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    expandedTransformationId: String?,
    onToggleTransformation: (String) -> Unit,
    onOpenReagent: (ChemicalReagent) -> Unit,
    onAddTransformationToNotebook: (SyntheticTransformation) -> Unit = {},
    onExportScheme: (String, ReactionSchemeSpec) -> Unit = { _, _ -> },
    pendingScrollId: String?,
    onScrollConsumed: () -> Unit,
    onResetFilters: () -> Unit
) {
    val categories = remember {
        listOf("Reduction", "Oxidation", "CC Coupling", "Protection", "Acid/Base")
    }
    val reachableTargets = remember(allTransformations, fromGroup) {
        ReagentDiscoveryEngine.reachableTargetGroups(allTransformations, fromGroup)
    }
    val allTargetGroups = remember(allTransformations) {
        ReagentDiscoveryEngine.reachableTargetGroups(allTransformations, null)
    }
    val listState = rememberLazyListState()

    LaunchedEffect(pendingScrollId, transformations) {
        if (pendingScrollId != null) {
            val idx = transformations.indexOfFirst { it.id == pendingScrollId }
            if (idx >= 0) {
                listState.animateScrollToItem(idx)
                onScrollConsumed()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Exact From -> To Synthesis Finder Card
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (fromGroup != null || toGroup != null) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("from_to_finder_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FROM → TO SYNTHESIS FINDER",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.6.sp
                    )
                    if (fromGroup != null || toGroup != null) {
                        TextButton(
                            onClick = onClearFromTo,
                            modifier = Modifier.testTag("btn_clear_from_to")
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Clear", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GroupDropdownField(
                        label = "Starting Group",
                        selected = fromGroup,
                        options = availableSourceGroups,
                        onSelect = onSelectFromGroup,
                        modifier = Modifier.weight(1f).testTag("dropdown_from_group")
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "to",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    GroupDropdownField(
                        label = "Target Product",
                        selected = toGroup,
                        options = if (fromGroup != null) reachableTargets else allTargetGroups,
                        onSelect = onSelectToGroup,
                        modifier = Modifier.weight(1f).testTag("dropdown_to_group")
                    )
                }

                Text(
                    text = "Showing ${transformations.size} curated ${if (transformations.size == 1) "transformation" else "transformations"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Category Chips
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) },
                    label = { Text("All", maxLines = 1, softWrap = false) }
                )
            }
            items(categories) { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { onSelectCategory(if (selectedCategory == category) null else category) },
                    label = { Text(category.replace("CC Coupling", "C–C Coupling"), maxLines = 1, softWrap = false) }
                )
            }
        }

        if (transformations.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Outlined.SearchOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                val emptyTitle = if (fromGroup != null && toGroup != null) {
                    "No direct 1-step transformation in database for $fromGroup → $toGroup"
                } else {
                    "No transformations match your filters"
                }
                Text(
                    text = emptyTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (fromGroup != null && toGroup != null) {
                    OutlinedButton(
                        onClick = onShowAllFromSource,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Show all from $fromGroup")
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                TextButton(onClick = onResetFilters) {
                    Text("Reset All Filters")
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(transformations, key = { it.id }) { transformation ->
                    TransformationCard(
                        transformation = transformation,
                        reagentsMap = reagentsMap,
                        allReagents = allReagents,
                        expanded = expandedTransformationId == transformation.id,
                        onToggleExpand = { onToggleTransformation(transformation.id) },
                        onOpenReagent = onOpenReagent,
                        onAddToNotebook = { onAddTransformationToNotebook(transformation) },
                        onExportScheme = { spec -> onExportScheme(transformation.title, spec) }
                    )
                }
            }
        }
    }
}

@Composable
fun GroupDropdownField(
    label: String,
    selected: String?,
    options: List<String>,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = if (selected != null) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (selected != null) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = selected ?: "Any",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (selected != null) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Choose $label",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp)
        ) {
            DropdownMenuItem(
                text = { Text("Any", fontWeight = if (selected == null) FontWeight.Bold else FontWeight.Normal) },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            fontWeight = if (selected == option) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected == option) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
