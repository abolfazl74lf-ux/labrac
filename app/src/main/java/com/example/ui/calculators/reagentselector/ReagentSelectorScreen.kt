package com.example.ui.calculators.reagentselector

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.reagents.ChemicalReagent
import com.example.data.reagents.ReagentCategory
import com.example.data.reagents.SyntheticTransformation
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch

private fun ReagentCategory.displayLabel(): String = when (this) {
    ReagentCategory.Reduction -> "Reductant"
    ReagentCategory.Oxidation -> "Oxidant"
    ReagentCategory.CC_Coupling -> "C–C Coupling"
    ReagentCategory.Protection -> "Protection"
    ReagentCategory.Acylation -> "Acylation"
    ReagentCategory.Halogenation -> "Halogenation"
    ReagentCategory.Substitution -> "Substitution"
    ReagentCategory.Base -> "Base"
    ReagentCategory.Radical_Initiator -> "Radical Initiator"
    ReagentCategory.Lewis_Acid -> "Lewis Acid"
    ReagentCategory.Hydroboration -> "Hydroboration"
    ReagentCategory.Activation -> "Activation"
    ReagentCategory.Miscellaneous -> "Misc."
}

private fun formatReagentShareText(reagent: ChemicalReagent): String = buildString {
    appendLine("${formatChemicalText(reagent.name)} (${formatChemicalText(reagent.formula)})")
    if (!reagent.commonName.isNullOrBlank()) appendLine("Also known as: ${formatChemicalText(reagent.commonName)}")
    appendLine("Category: ${reagent.category.displayLabel()}")
    appendLine("Primary Function: ${formatChemicalText(reagent.primaryFunction)}")
    appendLine()
    appendLine("Active Species: ${formatChemicalText(reagent.activeSpecies)}")
    appendLine("Mechanism: ${formatChemicalText(reagent.reactionMechanism)}")
    if (reagent.recommendedSolvents.isNotEmpty()) {
        appendLine("Solvents: ${reagent.recommendedSolvents.joinToString(", ") { formatChemicalText(it) }}")
    }
    if (reagent.compatibleTargetGroups.isNotEmpty()) {
        appendLine("Compatible Groups: ${ChemicalTextFormatter.splitGroupChips(reagent.compatibleTargetGroups).joinToString(", ")}")
    }
    if (reagent.unreactiveGroups.isNotEmpty()) {
        appendLine("Selective Against: ${ChemicalTextFormatter.splitGroupChips(reagent.unreactiveGroups).joinToString(", ")}")
    }
    if (reagent.labConditions.isNotEmpty()) {
        appendLine("Lab Conditions:")
        reagent.labConditions.forEach { appendLine("• ${formatChemicalText(it)}") }
    }
    if (reagent.typicalReactions.isNotEmpty()) {
        appendLine("Typical Reactions:")
        reagent.typicalReactions.forEach { appendLine("• ${formatChemicalText(it)}") }
    }
    if (reagent.keyAdvantages.isNotBlank()) {
        appendLine("Key Advantages: ${formatChemicalText(reagent.keyAdvantages)}")
    }
    if (reagent.safetyHazards.isNotEmpty()) {
        appendLine("Safety Warnings:")
        reagent.safetyHazards.forEach { appendLine("⚠ ${formatChemicalText(it)}") }
    }
}

private fun formatTransformationShareText(
    transformation: SyntheticTransformation,
    reagentsMap: Map<String, ChemicalReagent>
): String = buildString {
    appendLine(formatChemicalText(transformation.title))
    appendLine("${formatChemicalText(transformation.sourceFunctionalGroup)} → ${formatChemicalText(transformation.targetFunctionalGroup)}")
    appendLine()
    appendLine(formatChemicalText(transformation.description))
    appendLine()
    transformation.recommendedReagents.forEach { choice ->
        val reagent = reagentsMap[choice.reagentId]
        val rank = if (choice.isFirstChoice) "1st Choice" else "Alternative"
        val rName = reagent?.let { "${formatChemicalText(it.name)} (${formatChemicalText(it.formula)})" } ?: choice.reagentId
        appendLine("[$rank] $rName")
        if (choice.recommendedConditions.isNotBlank()) {
            appendLine("  Conditions: ${formatChemicalText(choice.recommendedConditions)}")
        }
        if (choice.selectivityNotes.isNotBlank()) {
            appendLine("  Selectivity: ${formatChemicalText(choice.selectivityNotes)}")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReagentSelectorScreen(
    viewModel: ReagentSelectorViewModel,
    onBack: () -> Unit,
    onOpenNotebook: (() -> Unit)? = null,
    onOpenSynthesisExplorer: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val reagentsMap = remember(viewModel.repository) {
        viewModel.repository.reagents.associateBy { it.id }
    }

    var showAudioGuide by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showChemoFilter by remember { mutableStateOf(false) }
    var showCompareSheet by remember { mutableStateOf(false) }
    var exportSchemeRequest by remember { mutableStateOf<Pair<String, ReactionSchemeSpec>?>(null) }
    var quickViewReagent by remember { mutableStateOf<ChemicalReagent?>(null) }
    var expandedReagentId by remember { mutableStateOf<String?>(null) }
    var expandedReagentKey by remember { mutableStateOf<String?>(null) }
    var expandedTransformationId by remember { mutableStateOf<String?>(null) }

    val reagentsListState = rememberLazyListState()
    val isFabExpanded by remember {
        derivedStateOf {
            reagentsListState.firstVisibleItemIndex == 0 &&
                reagentsListState.firstVisibleItemScrollOffset < 64
        }
    }
    val activeTabIndex = uiState.selectedTabIndex.coerceIn(0, 1)
    val selectedCompareKeySet = remember(uiState.compareSelections) {
        uiState.compareSelections.map { it.itemKey }.toSet()
    }

    val handleSaveFeedback: (Boolean) -> Unit = { saved ->
        scope.launch {
            if (saved) {
                val res = snackbarHostState.showSnackbar(
                    message = "Saved to Lab Notebook",
                    actionLabel = if (onOpenNotebook != null) "View" else null,
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    onOpenNotebook?.invoke()
                }
            } else {
                snackbarHostState.showSnackbar("Could not save to Lab Notebook.")
            }
        }
    }

    LaunchedEffect(uiState.pendingJumpReagentId, uiState.reagents) {
        val targetId = uiState.pendingJumpReagentId ?: return@LaunchedEffect
        val idx = uiState.reagents.indexOfFirst { it.id.equals(targetId, ignoreCase = true) }
        if (idx >= 0) {
            val matched = uiState.reagents[idx]
            expandedReagentId = matched.id
            expandedReagentKey = "${matched.id}_$idx"
            reagentsListState.animateScrollToItem(idx)
            viewModel.consumePendingJumpReagent()
        }
    }

    LaunchedEffect(uiState.pendingJumpTransformationId) {
        val targetId = uiState.pendingJumpTransformationId ?: return@LaunchedEffect
        expandedTransformationId = targetId
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = if (uiState.compareSelections.isNotEmpty()) 76.dp else 0.dp)
            )
        },
        floatingActionButton = {
            if (onOpenSynthesisExplorer != null) {
                ExtendedFloatingActionButton(
                    onClick = onOpenSynthesisExplorer,
                    expanded = if (activeTabIndex == 0) isFabExpanded else true,
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Hub,
                            contentDescription = "Open Synthesis Explorer"
                        )
                    },
                    text = {
                        Text(
                            text = "Synthesis Lab",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .padding(bottom = if (uiState.compareSelections.isNotEmpty()) 74.dp else 0.dp)
                        .testTag("fab_open_synthesis_lab")
                )
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Reagent Selector",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("reagent_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showAudioGuide = true },
                            modifier = Modifier.testTag("reagent_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = "Audio Guide",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("reagent_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Info",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.testTag("reagent_overflow_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Reset All Filters") },
                                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.resetAllFilters()
                                    },
                                    modifier = Modifier.testTag("reagent_menu_reset_filters")
                                )
                                DropdownMenuItem(
                                    text = { Text("Share Active Entry") },
                                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        val shareText = when (activeTabIndex) {
                                            0 -> expandedReagentId?.let { id -> reagentsMap[id]?.let(::formatReagentShareText) }
                                            else -> expandedTransformationId?.let { id ->
                                                viewModel.repository.transformations
                                                    .find { it.id == id }
                                                    ?.let { formatTransformationShareText(it, reagentsMap) }
                                            }
                                        }
                                        if (shareText != null) {
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                                type = "text/plain"
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Share Reagent Entry"))
                                        } else {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Expand a reagent or transformation card to share")
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("reagent_menu_share_active")
                                )
                            }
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
            // Clean 2-Tab layout: Reagents | Transformations
            PrimaryTabRow(
                selectedTabIndex = activeTabIndex,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = activeTabIndex == 0,
                    onClick = { viewModel.onTabSelected(0) },
                    text = {
                        Text(
                            text = "Reagents",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (activeTabIndex == 0) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier.testTag("tab_reagents")
                )
                Tab(
                    selected = activeTabIndex == 1,
                    onClick = { viewModel.onTabSelected(1) },
                    text = {
                        Text(
                            text = "Transformations",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (activeTabIndex == 1) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier.testTag("tab_transformations")
                )
            }

            // Search Bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("reagent_search_input"),
                placeholder = {
                    Text(
                        text = if (activeTabIndex == 0) {
                            "Search reagents, formulas, or mechanisms..."
                        } else {
                            "Search transformations or functional groups..."
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            when (activeTabIndex) {
                0 -> {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = uiState.selectedCategory == null,
                                onClick = { viewModel.onCategorySelected(null) },
                                label = { Text("All (${uiState.reagents.size})", maxLines = 1, softWrap = false) }
                            )
                        }
                        items(ReagentCategory.entries) { category ->
                            FilterChip(
                                selected = uiState.selectedCategory == category,
                                onClick = {
                                    viewModel.onCategorySelected(
                                        if (uiState.selectedCategory == category) null else category
                                    )
                                },
                                label = { Text(category.displayLabel(), maxLines = 1, softWrap = false) }
                            )
                        }
                    }

                    // Expandable Chemoselectivity Filter Card
                    val isChemoExpanded = showChemoFilter || uiState.activeChemoselectivityCount > 0
                    val chemoChevronRotation by animateFloatAsState(
                        targetValue = if (isChemoExpanded) 180f else 0f,
                        label = "ChemoFilterChevron"
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (uiState.activeChemoselectivityCount > 0) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .animateContentSize()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        showChemoFilter = !isChemoExpanded
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("chemo_filter_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Chemoselectivity Filter",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (uiState.activeChemoselectivityCount > 0) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = uiState.activeChemoselectivityCount.toString(),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (uiState.activeChemoselectivityCount > 0) {
                                        TextButton(
                                            onClick = {
                                                viewModel.clearChemoselectivityFilter()
                                            },
                                            modifier = Modifier.testTag("btn_clear_chemo_filter")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Clear,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "Clear",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (isChemoExpanded) "Collapse filter" else "Expand filter",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .rotate(chemoChevronRotation)
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isChemoExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        GroupDropdownField(
                                            label = "Must React With",
                                            selected = uiState.mustReactWith,
                                            options = viewModel.availableCompatibleGroups,
                                            onSelect = viewModel::onMustReactWithSelected,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("dropdown_must_react")
                                        )
                                        GroupDropdownField(
                                            label = "Must Leave Untouched",
                                            selected = uiState.mustLeaveUntouched,
                                            options = viewModel.availableUnreactiveGroups,
                                            onSelect = viewModel::onMustLeaveUntouchedSelected,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("dropdown_must_leave_untouched")
                                        )
                                    }
                                    Text(
                                        text = "Showing ${uiState.reagents.size} matching ${if (uiState.reagents.size == 1) "reagent" else "reagents"}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.reagents.isEmpty()) {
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
                            val emptyMessage = if (uiState.mustReactWith != null && uiState.mustLeaveUntouched != null) {
                                "No reagent in database reacts with ${uiState.mustReactWith} while leaving ${uiState.mustLeaveUntouched} untouched"
                            } else {
                                "No reagents match your filters"
                            }
                            Text(
                                text = emptyMessage,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (uiState.activeChemoselectivityCount > 0) {
                                TextButton(onClick = { viewModel.clearChemoselectivityFilter() }) {
                                    Text("Clear Chemoselectivity Filter")
                                }
                            }
                            TextButton(onClick = { viewModel.resetAllFilters() }) {
                                Text("Reset All Filters")
                            }
                        }
                    } else {
                        LazyColumn(
                            state = reagentsListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = if (uiState.compareSelections.isNotEmpty()) 96.dp else 16.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = uiState.reagents,
                                key = { index, reagent -> "${reagent.id}_$index" }
                            ) { index, reagent ->
                                val itemKey = "${reagent.id}_$index"
                                val linkedTransformations = remember(reagent.id, viewModel.repository.transformations) {
                                    ReagentLinker.findTransformationsUsingReagent(reagent, viewModel.repository.transformations)
                                }
                                ReagentCard(
                                    reagent = reagent,
                                    expanded = expandedReagentKey == itemKey,
                                    onToggleExpand = {
                                        if (expandedReagentKey == itemKey) {
                                            expandedReagentKey = null
                                            expandedReagentId = null
                                        } else {
                                            expandedReagentKey = itemKey
                                            expandedReagentId = reagent.id
                                        }
                                    },
                                    highlightReactGroup = uiState.mustReactWith,
                                    highlightUnreactGroup = uiState.mustLeaveUntouched,
                                    usedInTransformations = linkedTransformations,
                                    onJumpToTransformation = { txId -> viewModel.jumpToTransformation(txId) },
                                    isComparing = itemKey in selectedCompareKeySet,
                                    onToggleCompare = {
                                        val ok = viewModel.toggleCompareReagent(itemKey, reagent)
                                        if (!ok) {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("You can compare up to 3 reagents at once")
                                            }
                                        }
                                    },
                                    onAddToNotebook = {
                                        viewModel.saveReagentToNotebook(
                                            reagent = reagent,
                                            categoryLabel = reagent.category.displayLabel(),
                                            onDone = handleSaveFeedback
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
                1 -> {
                    TransformationsTab(
                        transformations = uiState.transformations,
                        allTransformations = viewModel.repository.transformations,
                        reagentsMap = reagentsMap,
                        allReagents = viewModel.repository.reagents,
                        availableSourceGroups = viewModel.availableSourceGroups,
                        fromGroup = uiState.fromGroup,
                        toGroup = uiState.toGroup,
                        onSelectFromGroup = viewModel::onFromGroupSelected,
                        onSelectToGroup = viewModel::onToGroupSelected,
                        onClearFromTo = viewModel::clearFromToFilter,
                        onShowAllFromSource = viewModel::showAllFromSelectedSource,
                        selectedCategory = uiState.selectedTransformationCategory,
                        onSelectCategory = viewModel::onTransformationCategorySelected,
                        expandedTransformationId = expandedTransformationId,
                        onToggleTransformation = { id ->
                            expandedTransformationId = if (expandedTransformationId == id) null else id
                        },
                        onOpenReagent = { reagent -> quickViewReagent = reagent },
                        onAddTransformationToNotebook = { tx ->
                            viewModel.saveTransformationToNotebook(
                                transformation = tx,
                                onDone = handleSaveFeedback
                            )
                        },
                        onExportScheme = { title, spec -> exportSchemeRequest = title to spec },
                        pendingScrollId = uiState.pendingJumpTransformationId,
                        onScrollConsumed = viewModel::consumePendingJumpTransformation,
                        onResetFilters = { viewModel.resetAllFilters() }
                    )
                }
            }
        }

        // Floating Material 3 bottom action pill for Side-by-Side Reagent Comparator
        if (uiState.compareSelections.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shape = RoundedCornerShape(28.dp),
                    shadowElevation = 6.dp,
                    modifier = Modifier.testTag("compare_floating_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Compare Reagents (${uiState.compareSelections.size}/3)",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        IconButton(
                            onClick = { viewModel.clearCompareSelections() },
                            modifier = Modifier.testTag("btn_clear_compare_pill")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear comparison selection",
                                tint = MaterialTheme.colorScheme.inverseOnSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Button(
                            onClick = { showCompareSheet = true },
                            enabled = uiState.compareSelections.size >= 2,
                            shape = RoundedCornerShape(20.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                disabledContainerColor = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.16f),
                                disabledContentColor = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_compare_now")
                        ) {
                            Text("Compare Now", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    // Side-by-Side Reagent Comparator Sheet
    if (showCompareSheet && uiState.compareSelections.size >= 2) {
        CompareReagentsSheet(
            reagents = uiState.compareSelections.map { it.reagent },
            categoryLabel = { it.displayLabel() },
            onDismiss = { showCompareSheet = false }
        )
    }

    // High-DPI Reaction Scheme PNG Export Sheet
    exportSchemeRequest?.let { (schemeTitle, schemeSpec) ->
        SchemeExportSheet(
            title = schemeTitle,
            spec = schemeSpec,
            onDismiss = { exportSchemeRequest = null },
            onShowMessage = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
    }

    // Reagent Quick-View Bottom Sheet (opened from Transformations cards)
    quickViewReagent?.let { reagent ->
        ReagentQuickViewSheet(
            reagent = reagent,
            categoryLabel = reagent.category.displayLabel(),
            onDismiss = { quickViewReagent = null },
            onJumpToReagentsTab = { reagentId ->
                quickViewReagent = null
                viewModel.jumpToReagent(reagentId)
            },
            onAddToNotebook = { r ->
                viewModel.saveReagentToNotebook(
                    reagent = r,
                    categoryLabel = r.category.displayLabel(),
                    onDone = handleSaveFeedback
                )
            }
        )
    }

    // Audio Guide Placeholder Sheet (?)
    if (showAudioGuide) {
        AudioGuidePlaceholderSheet(
            toolName = "Reagent Selector",
            title = "Audio Guide — Reagent Selector",
            subtitle = "Chemoselectivity, functional group interconversions & safety walkthrough",
            onDismiss = { showAudioGuide = false }
        )
    }

    // Science Info Sheet (!)
    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Organic Reagents & Chemoselectivity",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Chemoselectivity in Synthesis" to
                    "Chemoselectivity governs which functional group reacts when multiple reactive sites exist in the same molecule. Choosing between mild reagents (e.g., NaBH₄, NaBH₃CN) and strong reagents (e.g., LiAlH₄) enables selective reductions without over-reducing esters, nitriles, or protecting groups.",
                "Functional Group Interconversions" to
                    "Organic synthesis relies on reliable interconversions—oxidations, reductions, halogenations, acylations, C–C couplings, and protecting-group strategies. Conditions such as solvent polarity, temperature, stoichiometry, and Lewis-acid activation frequently invert or tune reactivity.",
                "Benchtop Safety First" to
                    "Always verify pyrophoric, moisture-sensitive, toxic, or peroxide-forming hazards before weighing reagents. Many organometallic bases (e.g., R-Li, R-MgX), hydrides (LiAlH₄), and acyl/sulfonyl halides require anhydrous solvents, inert atmosphere (N₂/Ar), and controlled quench protocols inside a certified fume hood.",
                "Using the Reagents & Transformations Tabs" to
                    "• Reagents Tab: Browse by reaction role or search by name, formula, active species, or compatible group. Expanded cards separate reactive sites (green), unreactive sites (amber), benchtop conditions, and red safety alerts.\n\n" +
                    "• Transformations Tab: Look up a desired source → target conversion to compare ranked 1st Choice reagents against practical alternatives, along with solvents and selectivity notes."
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReagentCard(
    reagent: ChemicalReagent,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    highlightReactGroup: String? = null,
    highlightUnreactGroup: String? = null,
    usedInTransformations: List<SyntheticTransformation> = emptyList(),
    onJumpToTransformation: (String) -> Unit = {},
    isComparing: Boolean = false,
    onToggleCompare: () -> Unit = {},
    onAddToNotebook: () -> Unit = {}
) {
    val isDark = LocalIsDarkTheme.current
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "ReagentExpandRotation"
    )

    val formattedName = remember(reagent.name) { formatChemicalText(reagent.name) }
    val formattedCommon = remember(reagent.commonName) { reagent.commonName?.let(::formatChemicalText) }
    val formattedFormula = remember(reagent.formula) { formatChemicalText(reagent.formula) }
    val formattedFunction = remember(reagent.primaryFunction) { formatChemicalText(reagent.primaryFunction) }
    val formattedActive = remember(reagent.activeSpecies) { formatChemicalText(reagent.activeSpecies) }
    val formattedMechanism = remember(reagent.reactionMechanism) { formatChemicalText(reagent.reactionMechanism) }
    val formattedAdvantages = remember(reagent.keyAdvantages) { formatChemicalText(reagent.keyAdvantages) }
    val compatibleChips = remember(reagent.compatibleTargetGroups) {
        ChemicalTextFormatter.splitGroupChips(reagent.compatibleTargetGroups)
    }
    val unreactiveChips = remember(reagent.unreactiveGroups) {
        ChemicalTextFormatter.splitGroupChips(reagent.unreactiveGroups)
    }

    // Adaptive soft chip palettes for crisp Light & Dark legibility
    val greenChipBg = if (isDark) Color(0xFF143524) else Color(0xFFE7F6EC)
    val greenChipFg = if (isDark) Color(0xFF8BE2AE) else Color(0xFF1B5E3A)
    val greenChipBorder = if (isDark) Color(0xFF286344) else Color(0xFFB7E1C4)

    val amberChipBg = if (isDark) Color(0xFF3A2D14) else Color(0xFFFFF6E5)
    val amberChipFg = if (isDark) Color(0xFFF6CB7B) else Color(0xFF7A4F01)
    val amberChipBorder = if (isDark) Color(0xFF6B5220) else Color(0xFFEFD6A3)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable { onToggleExpand() }
            .testTag("reagent_card_${reagent.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (expanded) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Compact Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                    Text(
                        text = formattedName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!formattedCommon.isNullOrBlank()) {
                        Text(
                            text = formattedCommon,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Formatted chemical formula pill
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = formattedFormula,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        // Category badge
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = reagent.category.displayLabel(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                IconButton(onClick = onToggleExpand) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(rotation)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = formattedFunction,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )

            // Compact Compare toggle chip (+ Compare / ✓ Comparing)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isComparing,
                    onClick = onToggleCompare,
                    leadingIcon = {
                        Icon(
                            imageVector = if (isComparing) Icons.Default.Check else Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                        )
                    },
                    label = {
                        Text(
                            text = if (isComparing) "Comparing" else "Compare",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("btn_compare_${reagent.id}")
                )
            }

            // Expanded structured sections
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Mechanism & Active Species structured box
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ReagentDetailSection(
                                title = "Active Species",
                                content = formattedActive
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ReagentDetailSection(
                                title = "Reaction Mechanism",
                                content = formattedMechanism
                            )
                        }
                    }

                    // Benchtop Conditions (Solvents + Lab Conditions + Typical Reactions)
                    if (reagent.recommendedSolvents.isNotEmpty() || reagent.labConditions.isNotEmpty() || reagent.typicalReactions.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Science,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "BENCHTOP CONDITIONS",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        letterSpacing = 0.6.sp
                                    )
                                }
                                if (reagent.recommendedSolvents.isNotEmpty()) {
                                    Text(
                                        text = "Solvents: ${reagent.recommendedSolvents.joinToString(", ") { formatChemicalText(it) }}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (reagent.labConditions.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = "Conditions & Workup:",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        reagent.labConditions.forEach { cond ->
                                            Text(
                                                text = "• ${formatChemicalText(cond)}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                lineHeight = 17.sp
                                            )
                                        }
                                    }
                                }
                                if (reagent.typicalReactions.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = "Typical Reactions:",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        reagent.typicalReactions.forEach { rxn ->
                                            Text(
                                                text = "• ${formatChemicalText(rxn)}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                lineHeight = 17.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Compatible Groups (Soft green rounded chips)
                    if (compatibleChips.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = greenChipFg,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "COMPATIBLE GROUPS (REACTS WITH)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = greenChipFg,
                                    letterSpacing = 0.5.sp
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                compatibleChips.forEach { group ->
                                    val isMatched = highlightReactGroup != null &&
                                        ReagentDiscoveryEngine.chipMatchesGroup(group, highlightReactGroup)
                                    Surface(
                                        color = if (isMatched) {
                                            if (isDark) Color(0xFF1D4F35) else Color(0xFFC8EBD5)
                                        } else {
                                            greenChipBg
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(
                                            width = if (isMatched) 1.8.dp else 1.dp,
                                            color = if (isMatched) greenChipFg else greenChipBorder
                                        )
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            if (isMatched) {
                                                Icon(
                                                    imageVector = Icons.Outlined.CheckCircle,
                                                    contentDescription = "Matches filter",
                                                    tint = greenChipFg,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            Text(
                                                text = group,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (isMatched) FontWeight.Bold else FontWeight.Medium,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = greenChipFg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Unreactive / Selective Against (Soft amber rounded chips)
                    if (unreactiveChips.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.DoNotDisturbOn,
                                    contentDescription = null,
                                    tint = amberChipFg,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "UNREACTIVE / SELECTIVE AGAINST",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = amberChipFg,
                                    letterSpacing = 0.5.sp
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                unreactiveChips.forEach { group ->
                                    val isMatched = highlightUnreactGroup != null &&
                                        ReagentDiscoveryEngine.chipMatchesGroup(group, highlightUnreactGroup)
                                    Surface(
                                        color = if (isMatched) {
                                            if (isDark) Color(0xFF523E18) else Color(0xFFFDE6B8)
                                        } else {
                                            amberChipBg
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(
                                            width = if (isMatched) 1.8.dp else 1.dp,
                                            color = if (isMatched) amberChipFg else amberChipBorder
                                        )
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            if (isMatched) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DoNotDisturbOn,
                                                    contentDescription = "Matches filter",
                                                    tint = amberChipFg,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            Text(
                                                text = group,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (isMatched) FontWeight.Bold else FontWeight.Medium,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = amberChipFg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Reverse Bidirectional Links: Used in Transformations (N)
                    if (usedInTransformations.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "USED IN TRANSFORMATIONS (${usedInTransformations.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 0.5.sp
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(usedInTransformations, key = { it.id }) { tx ->
                                    Surface(
                                        onClick = { onJumpToTransformation(tx.id) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("reagent_tx_link_${tx.id}")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = formatChemicalText(tx.title),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                contentDescription = "Open transformation",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Key Advantages
                    if (formattedAdvantages.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lightbulb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp).padding(top = 1.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Key Advantages",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = formattedAdvantages,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }
                    }

                    // Safety Warnings (Soft red-tinted alert card)
                    if (reagent.safetyHazards.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = if (isDark) 0.45f else 0.65f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = "Safety Warning",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp).padding(top = 1.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "SAFETY WARNINGS",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.error,
                                        letterSpacing = 0.5.sp
                                    )
                                    reagent.safetyHazards.forEach { hazard ->
                                        Text(
                                            text = "• ${formatChemicalText(hazard)}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            lineHeight = 17.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Direct Add to Lab Notebook action
                    OutlinedButton(
                        onClick = onAddToNotebook,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_reagent_add_notebook_${reagent.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add to Lab Notebook",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ReagentDetailSection(title: String, content: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 0.5.sp
        )
        Text(
            text = content,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 18.sp
        )
    }
}
