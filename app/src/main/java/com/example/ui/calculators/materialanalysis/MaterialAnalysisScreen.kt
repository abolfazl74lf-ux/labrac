package com.example.ui.calculators.materialanalysis

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Biotech
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material.icons.outlined.LinearScale
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ShareAction
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import kotlinx.coroutines.launch

// Category visual accents
private val ColorMorphology = Color(0xFF0284C7) // Sky blue
private val ColorStructure = Color(0xFF7C3AED)  // Violet
private val ColorCrystal = Color(0xFF0D9488)    // Teal
private val ColorThermal = Color(0xFFEA580C)    // Deep orange
private val ColorSurface = Color(0xFF2563EB)    // Cobalt blue
private val ColorMechanical = Color(0xFFDB2777) // Rose magenta
private val ColorElectrochem = Color(0xFFCA8A04)// Warm amber-gold

// Destructiveness semantic colors
private val SafeGreen = Color(0xFF15803D)
private val SemiAmber = Color(0xFFB45309)
private val DestructiveRed = Color(0xFFB91C1C)

// Sample prep highlight surface
private val PrepAmberBg = Color(0xFFFFF8E1)
private val PrepAmberBorder = Color(0xFFF59E0B)
private val PrepAmberAccent = Color(0xFFB45309)

private fun AnalysisCategory.iconAndColor(): Pair<ImageVector, Color> = when (this) {
    AnalysisCategory.ALL -> Icons.Outlined.Science to PrimaryPurple
    AnalysisCategory.MORPHOLOGY -> Icons.Outlined.Biotech to ColorMorphology
    AnalysisCategory.STRUCTURE -> Icons.Outlined.GraphicEq to ColorStructure
    AnalysisCategory.CRYSTAL -> Icons.Outlined.Hexagon to ColorCrystal
    AnalysisCategory.THERMAL_ELEMENTAL -> Icons.Outlined.Whatshot to ColorThermal
    AnalysisCategory.SURFACE_POROSITY -> Icons.Outlined.BlurOn to ColorSurface
    AnalysisCategory.MECHANICAL_HYDROGEL -> Icons.Outlined.LinearScale to ColorMechanical
    AnalysisCategory.ELECTROCHEM_MAGNETIC -> Icons.Outlined.Bolt to ColorElectrochem
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaterialAnalysisScreen(
    viewModel: MaterialAnalysisViewModel,
    onBack: () -> Unit
) {
    val selectedMaterial by viewModel.selectedMaterial.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val nonDestructiveOnly by viewModel.nonDestructiveOnly.collectAsStateWithLifecycle()
    val expandedIds by viewModel.expandedIds.collectAsStateWithLifecycle()
    val filteredTechniques by viewModel.filteredTechniques.collectAsStateWithLifecycle()

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val shareText = remember(filteredTechniques, selectedMaterial, selectedCategory, searchQuery, nonDestructiveOnly) {
        viewModel.buildShareChecklist()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Material Analysis Recommender",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Characterization & Sample Prep Guide",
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
                        modifier = Modifier.testTag("material_analysis_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (filteredTechniques.isNotEmpty()) {
                            ShareAction(text = shareText)
                        }
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("material_analysis_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("material_analysis_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind Characterization Planning"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = BackgroundLight
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Compact Search + Two-Layer Recommender Filtering Header
                item {
                    RecommenderFilterHeader(
                        searchQuery = searchQuery,
                        onSearchQueryChange = { viewModel.setSearchQuery(it) },
                        onClearSearch = { viewModel.clearSearch() },
                        selectedMaterial = selectedMaterial,
                        onSelectMaterial = { viewModel.setMaterial(it) },
                        selectedCategory = selectedCategory,
                        onSelectCategory = { viewModel.setCategory(it) },
                        nonDestructiveOnly = nonDestructiveOnly,
                        onToggleNonDestructive = { viewModel.toggleNonDestructiveOnly() },
                        resultCount = filteredTechniques.size
                    )
                }

                if (filteredTechniques.isEmpty()) {
                    item {
                        EmptySearchState(
                            onReset = { viewModel.resetFilters() },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                        )
                    }
                } else {
                    items(
                        items = filteredTechniques,
                        key = { it.id }
                    ) { technique ->
                        val isExpanded = expandedIds.contains(technique.id)
                        AnalysisTechniqueCard(
                            technique = technique,
                            isExpanded = isExpanded,
                            onToggleExpand = { viewModel.toggleExpanded(technique.id) },
                            onPairedChipClick = { pairedLabel ->
                                val jumped = viewModel.jumpToTechniqueByLabel(pairedLabel)
                                if (jumped != null) {
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(0)
                                    }
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Material Analysis Recommender",
            title = "Audio Guide — Material Analysis Recommender",
            accentColor = PrimaryPurple,
            onDismiss = { showAudioGuideSheet = false }
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Characterization Planning",
            accentColor = PrimaryPurple,
            placeholderText = "Orthogonal characterization & non-destructive testing order",
            sections = CHARACTERIZATION_SCIENCE_SECTIONS,
            onDismiss = { showScienceSheet = false }
        )
    }
}

// -------------------------------------------------------------
// Compact Search + Two-Layer Filter Header
// -------------------------------------------------------------
@Composable
private fun RecommenderFilterHeader(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    selectedMaterial: MaterialType,
    onSelectMaterial: (MaterialType) -> Unit,
    selectedCategory: AnalysisCategory,
    onSelectCategory: (AnalysisCategory) -> Unit,
    nonDestructiveOnly: Boolean,
    onToggleNonDestructive: () -> Unit,
    resultCount: Int
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "Search technique, property, or prep (e.g., XPS, pore size, hydrogel)...",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = onClearSearch,
                            modifier = Modifier.testTag("material_search_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryPurple,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("material_analysis_search_input")
            )

            // Row 1: What did you synthesize? (Material / Sample Type)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "What did you synthesize?",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(MaterialType.entries) { mat ->
                        val selected = selectedMaterial == mat
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectMaterial(mat) },
                            label = {
                                Text(
                                    text = mat.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("material_chip_${mat.name.lowercase()}")
                        )
                    }
                }
            }

            // Row 2: What do you want to measure? (Goal Category)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "What do you want to measure?",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(AnalysisCategory.entries) { cat ->
                        val selected = selectedCategory == cat
                        val (catIcon, catColor) = cat.iconAndColor()
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCategory(cat) },
                            leadingIcon = {
                                Icon(
                                    imageVector = catIcon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = catColor.copy(alpha = 0.14f),
                                selectedLabelColor = catColor,
                                selectedLeadingIconColor = catColor
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("goal_chip_${cat.name.lowercase()}")
                        )
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            // Crisp Result Count + Non-Destructive Only quick chip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Showing $resultCount recommended ${if (resultCount == 1) "technique" else "techniques"} • Non-destructive first",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .testTag("material_result_count")
                )

                FilterChip(
                    selected = nonDestructiveOnly,
                    onClick = onToggleNonDestructive,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "Non-Destructive Only",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SafeGreen.copy(alpha = 0.14f),
                        selectedLabelColor = SafeGreen,
                        selectedLeadingIconColor = SafeGreen
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("material_nondestructive_chip")
                )
            }
        }
    }
}

// -------------------------------------------------------------
// Clean Scannable Expandable Technique Card
// -------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnalysisTechniqueCard(
    technique: AnalysisTechnique,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onPairedChipClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val (catIcon, catColor) = technique.category.iconAndColor()
    val destColor = when (technique.destructiveness) {
        Destructiveness.NON_DESTRUCTIVE -> SafeGreen
        Destructiveness.SEMI_DESTRUCTIVE -> SemiAmber
        Destructiveness.DESTRUCTIVE -> DestructiveRed
    }
    val destIcon = when (technique.destructiveness) {
        Destructiveness.NON_DESTRUCTIVE -> Icons.Outlined.CheckCircle
        Destructiveness.SEMI_DESTRUCTIVE -> Icons.Outlined.WarningAmber
        Destructiveness.DESTRUCTIVE -> Icons.Outlined.Whatshot
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("technique_card_${technique.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isExpanded) catColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isExpanded) 2.dp else 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: Category Icon Badge + Title/Acronym + Expand Chevron
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(catColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = catIcon,
                        contentDescription = technique.category.label,
                        tint = catColor,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = technique.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 19.sp
                        ),
                        color = TextDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = catColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = technique.acronym,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = catColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = technique.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse details" else "Expand sample prep",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Compact Metadata Pill Row: Sample Amount + Destructiveness
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "Sample: ${technique.typicalSampleAmount}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextDark,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = destColor.copy(alpha = 0.12f),
                    border = BorderStroke(0.5.dp, destColor.copy(alpha = 0.35f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = destIcon,
                            contentDescription = null,
                            tint = destColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = technique.destructivenessNote,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = destColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Crisp 1–2 line Measures Summary
            Text(
                text = technique.measures,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                color = TextDark.copy(alpha = 0.88f),
                maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis
            )

            // Compatible Sample State Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                technique.compatibleStates.forEach { stateLabel ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Text(
                            text = stateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Expanded View: Sample Prep Protocol + Limitations + Paired With Chips
            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // Soft-amber Sample Preparation Protocol Box
                    Surface(
                        color = PrepAmberBg,
                        border = BorderStroke(1.dp, PrepAmberBorder.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Science,
                                    contentDescription = null,
                                    tint = PrepAmberAccent,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = "Sample Preparation Protocol",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = PrepAmberAccent
                                )
                            }

                            technique.samplePrepSteps.forEachIndexed { idx, step ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "${idx + 1}.",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 19.sp
                                        ),
                                        color = PrepAmberAccent
                                    )
                                    Text(
                                        text = step,
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                        color = TextDark.copy(alpha = 0.9f),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Limitations & Common Pitfalls
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Limitations & Common Pitfalls",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextDark
                        )
                        Text(
                            text = technique.limitations,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Commonly Paired With clickable chips
                    if (technique.pairedWith.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Link,
                                    contentDescription = null,
                                    tint = PrimaryPurple,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Commonly Paired With",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = PrimaryPurple
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                technique.pairedWith.forEach { pairedLabel ->
                                    AssistChip(
                                        onClick = { onPairedChipClick(pairedLabel) },
                                        label = {
                                            Text(
                                                text = pairedLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("paired_chip_${technique.id}_${pairedLabel.lowercase().replace(" ", "_")}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!isExpanded) {
                Text(
                    text = "Tap for sample prep protocol & paired methods",
                    style = MaterialTheme.typography.labelSmall,
                    color = PrimaryPurple.copy(alpha = 0.85f)
                )
            }
        }
    }
}

// -------------------------------------------------------------
// Empty Filter State
// -------------------------------------------------------------
@Composable
private fun EmptySearchState(
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "No matching techniques",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextDark
            )
            Text(
                text = "Try broadening your search, switching sample type, or disabling Non-Destructive Only.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            FilledTonalButton(
                onClick = onReset,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("material_reset_filters_button")
            ) {
                Text("Reset Filters")
            }
        }
    }
}
