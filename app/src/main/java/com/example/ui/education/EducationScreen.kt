package com.example.ui.education

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalLabThemeExtras
import com.example.ui.theme.labSurfaceTexture

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EducationScreen(
    viewModel: EducationViewModel,
    onBack: () -> Unit,
    onOpenLinkedTool: (String) -> Unit
) {
    BackHandler { onBack() }

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val progressState by viewModel.progressState.collectAsStateWithLifecycle()
    val filteredVideos by viewModel.filteredVideos.collectAsStateWithLifecycle()

    var activeVideo by remember { mutableStateOf<EducationVideo?>(null) }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    val totalCount = viewModel.allVideos.size
    val completedCount = progressState.watchedVideoIds.count { id ->
        viewModel.allVideos.any { it.id == id }
    }
    val progressFraction = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = tween(durationMillis = 320),
        label = "educationProgress"
    )

    val isDark = LocalIsDarkTheme.current
    val themeExtras = LocalLabThemeExtras.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Education",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("education_back_button")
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
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("education_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("education_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "About LabRAC Education"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .labSurfaceTexture(
                    textureType = themeExtras.surfaceTexture,
                    isDark = isDark,
                    tintColor = MaterialTheme.colorScheme.primary
                ),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .navigationBarsPadding()
                    .testTag("education_video_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Compact Progress Summary Pill
                item {
                    EducationProgressCard(
                        completedCount = completedCount,
                        totalCount = totalCount,
                        bookmarkedCount = progressState.bookmarkedVideoIds.size,
                        animatedProgress = animatedProgress
                    )
                }

                // Search bar + single-row category chips
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = viewModel::onSearchQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("education_search_input"),
                            placeholder = {
                                Text(
                                    text = "Search video tutorials...",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { viewModel.onSearchQueryChange("") },
                                        modifier = Modifier.testTag("education_search_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Clear search"
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                        )

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(EducationFilter.entries) { filter ->
                                val isSelected = selectedFilter == filter
                                val chipLabel = if (filter == EducationFilter.BOOKMARKED &&
                                    progressState.bookmarkedVideoIds.isNotEmpty()
                                ) {
                                    "${filter.label} (${progressState.bookmarkedVideoIds.size})"
                                } else {
                                    filter.label
                                }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.onSelectFilter(filter) },
                                    label = {
                                        Text(
                                            text = chipLabel,
                                            maxLines = 1,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                fontFeatureSettings = "tnum"
                                            )
                                        )
                                    },
                                    leadingIcon = if (filter == EducationFilter.BOOKMARKED) {
                                        {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("education_filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Video Cards or Empty State
                if (filteredVideos.isEmpty()) {
                    item {
                        EducationEmptyState(
                            isBookmarkedFilter = selectedFilter == EducationFilter.BOOKMARKED,
                            hasSearchQuery = searchQuery.isNotBlank(),
                            onResetFilters = {
                                viewModel.onSearchQueryChange("")
                                viewModel.onSelectFilter(EducationFilter.ALL)
                            }
                        )
                    }
                } else {
                    items(filteredVideos, key = { it.id }) { video ->
                        val isWatched = video.id in progressState.watchedVideoIds
                        val isBookmarked = video.id in progressState.bookmarkedVideoIds
                        EducationVideoCard(
                            video = video,
                            isWatched = isWatched,
                            isBookmarked = isBookmarked,
                            onPlay = { activeVideo = video },
                            onToggleBookmark = { viewModel.toggleBookmarked(video.id) },
                            onToggleWatched = { viewModel.toggleWatched(video.id) },
                            onOpenLinkedTool = video.linkedToolId?.let { toolId ->
                                { onOpenLinkedTool(toolId) }
                            }
                        )
                    }
                }
            }
        }
    }

    activeVideo?.let { video ->
        EducationPlayerDialog(
            video = video,
            isWatched = video.id in progressState.watchedVideoIds,
            onMarkWatched = { viewModel.markWatched(video.id) },
            onToggleWatched = { viewModel.toggleWatched(video.id) },
            onOpenLinkedTool = { route -> onOpenLinkedTool(route) },
            onDismiss = { activeVideo = null }
        )
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Education Hub",
            title = "Audio Guide — Education Hub",
            subtitle = "Voice overview coming soon",
            accentColor = MaterialTheme.colorScheme.primary,
            onDismiss = { showAudioGuideSheet = false }
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "About LabRAC Education",
            accentColor = MaterialTheme.colorScheme.primary,
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Structured Video Guides" to
                    "Short, task-focused walkthroughs covering LabRAC digitizers, spectroscopy workflows, kinetic stability modeling, and practical bench calculations.",
                "Track Your Progress Locally" to
                    "Watched tutorials and bookmarks are saved privately on your device so you can revisit key steps at the bench anytime.",
                "Direct Tool Deep-Links" to
                    "Many tutorials link straight to the matching analyzer or calculator so you can practice immediately after watching."
            )
        )
    }
}

@Composable
private fun EducationProgressCard(
    completedCount: Int,
    totalCount: Int,
    bookmarkedCount: Int,
    animatedProgress: Float
) {
    val pct = (animatedProgress * 100f).toInt()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("education_progress_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Completed $completedCount of $totalCount tutorials",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            if (bookmarkedCount > 0) {
                Text(
                    text = "$bookmarkedCount saved for quick bench review",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EducationVideoCard(
    video: EducationVideo,
    isWatched: Boolean,
    isBookmarked: Boolean,
    onPlay: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleWatched: () -> Unit,
    onOpenLinkedTool: (() -> Unit)?
) {
    val palette = categoryVisualColors(video.category)
    val linkedToolLabel = remember(video.linkedToolId) {
        EducationCatalog.resolveLinkedToolLabel(video.linkedToolId)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("education_video_card_${video.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 16:9 Thumbnail Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .clickable(onClick = onPlay)
                    .testTag("education_play_${video.id}")
            ) {
                // Vector-drawn gradient base (always shown underneath AsyncImage as instant placeholder/fallback)
                CategoryThumbnailArtwork(
                    category = video.category,
                    gradientColors = palette
                )

                if (!video.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Subtle scrim so overlays stay legible over real thumbnails
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.22f))
                    )
                }

                // Centered Play Button Overlay
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.92f),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(56.dp)
                        .align(Alignment.Center)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play ${video.title}",
                            tint = palette.first(),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Top-left Watched badge
                if (isWatched) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF059669),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Watched",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                } else if (video.isFeatured) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.45f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "Featured",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                // Bottom-right duration pill
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = video.durationLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                // Bottom-left Coming Soon pill when URL is empty
                if (video.videoUrl.isBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.22f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "Coming Soon",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Card Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = video.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(end = 8.dp)
                )

                // Metadata pills row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = palette.first().copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = video.category.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.first(),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = video.level,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Bottom action row (48.dp touch targets on icon buttons)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleBookmark,
                            modifier = Modifier.testTag("education_bookmark_${video.id}")
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (isBookmarked) "Remove bookmark" else "Bookmark tutorial",
                                tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = onToggleWatched,
                            modifier = Modifier.testTag("education_watched_${video.id}")
                        ) {
                            Icon(
                                imageVector = if (isWatched) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                                contentDescription = if (isWatched) "Mark unwatched" else "Mark as watched",
                                tint = if (isWatched) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (onOpenLinkedTool != null && linkedToolLabel != null) {
                        TextButton(
                            onClick = onOpenLinkedTool,
                            modifier = Modifier.testTag("education_open_tool_${video.id}")
                        ) {
                            Text(
                                text = "Open Tool",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Open $linkedToolLabel",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryThumbnailArtwork(
    category: EducationCategory,
    gradientColors: List<Color>
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(gradientColors))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val subtle = Color.White.copy(alpha = 0.14f)
            val accent = Color.White.copy(alpha = 0.24f)

            // Soft diagonal glow circle
            drawCircle(
                color = Color.White.copy(alpha = 0.10f),
                radius = h * 0.65f,
                center = Offset(w * 0.85f, h * 0.15f)
            )

            when (category) {
                EducationCategory.SPECTROSCOPY -> {
                    // Clean FT-IR / UV-Vis stylized spectral curve
                    val path = Path().apply {
                        moveTo(0f, h * 0.72f)
                        lineTo(w * 0.16f, h * 0.70f)
                        quadraticTo(w * 0.22f, h * 0.22f, w * 0.27f, h * 0.71f)
                        lineTo(w * 0.42f, h * 0.70f)
                        quadraticTo(w * 0.47f, h * 0.36f, w * 0.52f, h * 0.72f)
                        lineTo(w * 0.66f, h * 0.70f)
                        quadraticTo(w * 0.73f, h * 0.18f, w * 0.80f, h * 0.71f)
                        lineTo(w, h * 0.69f)
                    }
                    drawPath(path, color = accent, style = Stroke(width = 4f, cap = StrokeCap.Round))
                    drawLine(subtle, Offset(0f, h * 0.76f), Offset(w, h * 0.76f), strokeWidth = 2f)
                }

                EducationCategory.KINETICS_STABILITY -> {
                    // Exponential decay & Arrhenius trendline
                    val curve = Path().apply {
                        moveTo(w * 0.08f, h * 0.22f)
                        cubicTo(w * 0.28f, h * 0.25f, w * 0.42f, h * 0.68f, w * 0.92f, h * 0.76f)
                    }
                    drawPath(curve, color = accent, style = Stroke(width = 4.5f, cap = StrokeCap.Round))
                    drawLine(subtle, Offset(w * 0.08f, h * 0.80f), Offset(w * 0.92f, h * 0.80f), strokeWidth = 2f)
                    drawLine(subtle, Offset(w * 0.08f, h * 0.18f), Offset(w * 0.08f, h * 0.80f), strokeWidth = 2f)
                }

                EducationCategory.LAB_TECHNIQUES -> {
                    // Nanoparticle size distribution dots & caliper ticks
                    val centers = listOf(
                        Offset(w * 0.18f, h * 0.38f) to h * 0.09f,
                        Offset(w * 0.29f, h * 0.62f) to h * 0.06f,
                        Offset(w * 0.76f, h * 0.36f) to h * 0.11f,
                        Offset(w * 0.85f, h * 0.60f) to h * 0.07f,
                        Offset(w * 0.64f, h * 0.68f) to h * 0.05f
                    )
                    centers.forEach { (center, radius) ->
                        drawCircle(color = accent, radius = radius, center = center, style = Stroke(width = 3f))
                    }
                    for (step in 1..10) {
                        val x = w * (0.08f + step * 0.084f)
                        val tickH = if (step % 2 == 0) h * 0.08f else h * 0.045f
                        drawLine(subtle, Offset(x, h * 0.86f), Offset(x, h * 0.86f - tickH), strokeWidth = 2f)
                    }
                }

                EducationCategory.SOLUTIONS_MATH -> {
                    val path = Path().apply {
                        moveTo(w * 0.08f, h * 0.78f)
                        cubicTo(w * 0.35f, h * 0.76f, w * 0.45f, h * 0.26f, w * 0.92f, h * 0.24f)
                    }
                    drawPath(path, color = accent, style = Stroke(width = 4f, cap = StrokeCap.Round))
                }

                EducationCategory.GETTING_STARTED,
                EducationCategory.ALL -> {
                    // Clean geometric lab guide arcs
                    drawCircle(
                        color = subtle,
                        radius = h * 0.48f,
                        center = Offset(w * 0.15f, h * 0.82f),
                        style = Stroke(width = 3f)
                    )
                    drawCircle(
                        color = accent,
                        radius = h * 0.30f,
                        center = Offset(w * 0.82f, h * 0.24f),
                        style = Stroke(width = 3f)
                    )
                    drawLine(subtle, Offset(w * 0.08f, h * 0.22f), Offset(w * 0.34f, h * 0.22f), strokeWidth = 4f)
                    drawLine(subtle, Offset(w * 0.08f, h * 0.30f), Offset(w * 0.24f, h * 0.30f), strokeWidth = 4f)
                }
            }
        }
    }
}

@Composable
private fun EducationEmptyState(
    isBookmarkedFilter: Boolean,
    hasSearchQuery: Boolean,
    onResetFilters: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .testTag("education_empty_state")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isBookmarkedFilter) Icons.Outlined.BookmarkBorder else Icons.Outlined.VideoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = when {
                    isBookmarkedFilter && !hasSearchQuery -> "No bookmarked tutorials yet"
                    else -> "No matching tutorials"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = when {
                    isBookmarkedFilter && !hasSearchQuery -> "Tap the bookmark icon on any video card to save it here for quick review."
                    else -> "Try clearing your search term or switching to a different category."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = onResetFilters) {
                Text("Show All Tutorials")
            }
        }
    }
}

private fun categoryVisualColors(category: EducationCategory): List<Color> {
    return when (category) {
        EducationCategory.GETTING_STARTED -> listOf(Color(0xFF4F46E5), Color(0xFF7C3AED))
        EducationCategory.SPECTROSCOPY -> listOf(Color(0xFF0E7490), Color(0xFF2563EB))
        EducationCategory.SOLUTIONS_MATH -> listOf(Color(0xFF0F766E), Color(0xFF059669))
        EducationCategory.KINETICS_STABILITY -> listOf(Color(0xFF9333EA), Color(0xFFC026D3))
        EducationCategory.LAB_TECHNIQUES -> listOf(Color(0xFF1D4ED8), Color(0xFF6366F1))
        EducationCategory.ALL -> listOf(Color(0xFF4F46E5), Color(0xFF9333EA))
    }
}
