package com.example.ui.education

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalLabThemeExtras
import com.example.ui.theme.labSurfaceTexture
import kotlinx.coroutines.launch

/**
 * Level 2 — Dedicated detail screen for a single LabRAC Education course,
 * supporting external pCloud pack download, secure encrypted `.zip` import with auto-delete prompt,
 * bilingual English/فارسی subtitle badges, overflow data removal, and Media3 video playback.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CourseDetailScreen(
    courseId: String,
    viewModel: EducationViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val course = remember(courseId) { viewModel.getCourse(courseId) }
    val progressState by viewModel.progressState.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showComingSoonDialog by remember { mutableStateOf(false) }
    var showRemovePackDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var activeLesson by remember { mutableStateOf<LessonItem?>(null) }

    var pendingDeletePrompt by remember { mutableStateOf<CoursePackImportState.Success?>(null) }

    val installedPack = course?.let { progressState.installedPacks[it.id] }
    val lessons = installedPack?.lessons ?: course?.lessons.orEmpty()
    val importingState = (importState as? CoursePackImportState.Importing)?.takeIf { it.courseId == courseId }
    val isImportingThisCourse = importingState != null

    val importPackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null && course != null) {
            viewModel.importCoursePack(course.id, uri)
        }
    }

    LaunchedEffect(importState, courseId) {
        when (val state = importState) {
            is CoursePackImportState.Success -> if (state.courseId == courseId) {
                pendingDeletePrompt = state
                viewModel.clearImportState()
            }
            is CoursePackImportState.Error -> if (state.courseId == courseId) {
                snackbarHostState.showSnackbar(state.message)
                viewModel.clearImportState()
            }
            else -> Unit
        }
    }

    val isDark = LocalIsDarkTheme.current
    val themeExtras = LocalLabThemeExtras.current
    val iconContainerColor = if (isDark) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
    } else {
        lerp(Color(0xFFEDE7F6), themeExtras.cardTintBlend, 0.10f)
    }
    val successBg = if (isDark) Color(0xFF064E3B) else Color(0xFFE8F5E9)
    val successFg = if (isDark) Color(0xFFA7F3D0) else Color(0xFF2E7D32)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = course?.title ?: "Course",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("course_detail_back_button")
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
                            modifier = Modifier.testTag("course_detail_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("course_detail_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "About this Course"
                            )
                        }
                        if (installedPack != null) {
                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    modifier = Modifier.testTag("course_detail_more_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "Course options"
                                    )
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Remove Course Data",
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            showRemovePackDialog = true
                                        },
                                        modifier = Modifier.testTag("course_remove_data_menu_item")
                                    )
                                }
                            }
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
            if (course == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Course not found",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    TextButton(onClick = onBack) {
                        Text("Back to Education")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .navigationBarsPadding()
                        .testTag("course_detail_content"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Course Overview & Action Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("course_overview_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = iconContainerColor,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = course.icon,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = course.title,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = course.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 20.sp
                                        )
                                    }
                                }

                                // Compact Metadata Pills
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (course.isSilentVideo) {
                                        CourseMetaPill(
                                            label = "Silent Video",
                                            icon = Icons.Outlined.VolumeOff,
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        CourseMetaPill(
                                            label = "CC English & فارسی",
                                            icon = Icons.Outlined.ClosedCaption,
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        CourseMetaPill(
                                            label = "Persian Audio",
                                            icon = Icons.Outlined.Language,
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        CourseMetaPill(
                                            label = "CC English Subtitles",
                                            icon = Icons.Outlined.ClosedCaption,
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    when {
                                        installedPack != null -> {
                                            val count = installedPack.lessons.size
                                            CourseMetaPill(
                                                label = "$count ${if (count == 1) "Lesson" else "Lessons"} • Imported",
                                                icon = Icons.Filled.CheckCircle,
                                                containerColor = successBg,
                                                contentColor = successFg,
                                                bold = true
                                            )
                                        }
                                        course.isComingSoon -> {
                                            CourseMetaPill(
                                                label = "Coming Soon",
                                                icon = null,
                                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                bold = true
                                            )
                                        }
                                        course.expectedLessonCount > 0 -> {
                                            CourseMetaPill(
                                                label = "${course.expectedLessonCount} Lessons • Not Imported",
                                                icon = null,
                                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                bold = true
                                            )
                                        }
                                    }
                                }

                                // Clean non-truncating action buttons
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            when {
                                                isSafeHttpUrl(course.downloadPageUrl) -> {
                                                    openExternalCourseUrl(context, course.downloadPageUrl)
                                                }
                                                !course.isComingSoon -> {
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar(
                                                            "Download link not configured yet — tap Import Pack if you already have the ZIP."
                                                        )
                                                    }
                                                }
                                                else -> {
                                                    showComingSoonDialog = true
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("course_download_pack_button"),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Download",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            importPackLauncher.launch(
                                                arrayOf(
                                                    "application/zip",
                                                    "application/x-zip-compressed",
                                                    "application/octet-stream"
                                                )
                                            )
                                        },
                                        enabled = !isImportingThisCourse,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("course_import_pack_button"),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        if (isImportingThisCourse) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.FolderZip,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isImportingThisCourse) "Importing..." else "Import Pack",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Lessons Section Header
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = "Lessons",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (lessons.isNotEmpty() && installedPack != null) {
                                val completedCount = lessons.count { it.id in progressState.watchedLessonIds }
                                Text(
                                    text = "$completedCount of ${lessons.size} completed",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Lessons List or Clean Empty State
                    if (lessons.isEmpty() || installedPack == null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("course_lessons_empty_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(iconContainerColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.VideoLibrary,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Text(
                                        text = "No lessons imported yet",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    val subText = if (course.isSilentVideo) {
                                        "Download the encrypted course pack ZIP and tap Import Pack to watch offline with English and فارسی subtitles."
                                    } else {
                                        "Download and import this course pack to watch all lessons offline with subtitles."
                                    }
                                    Text(
                                        text = subText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 20.sp
                                    )
                                }
                            }
                        }
                    } else {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    lessons.forEachIndexed { index, lesson ->
                                        val isWatched = lesson.id in progressState.watchedLessonIds
                                        val hasEn = !lesson.effectiveEnSubtitle.isNullOrBlank()
                                        val hasFa = !lesson.effectiveFaSubtitle.isNullOrBlank()

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 68.dp)
                                                .clickable { activeLesson = lesson }
                                                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
                                                .testTag("course_lesson_row_${lesson.id}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isWatched) successBg else iconContainerColor
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isWatched) {
                                                    Icon(
                                                        imageVector = Icons.Filled.CheckCircle,
                                                        contentDescription = "Completed",
                                                        tint = successFg,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                } else {
                                                    Text(
                                                        text = lesson.order.toString(),
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontWeight = FontWeight.Bold,
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }

                                            Spacer(modifier = Modifier.width(12.dp))

                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = lesson.title,
                                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (!lesson.persianTitle.isNullOrBlank()) {
                                                    Text(
                                                        text = lesson.persianTitle,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (lesson.durationLabel.isNotBlank()) {
                                                        Text(
                                                            text = lesson.durationLabel,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontFeatureSettings = "tnum"
                                                            ),
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    if (hasEn) {
                                                        SubtitleBadgePill("CC EN")
                                                    }
                                                    if (hasFa) {
                                                        SubtitleBadgePill("CC فارسی")
                                                    }
                                                }
                                            }

                                            IconButton(
                                                onClick = { viewModel.toggleLessonWatched(lesson.id) },
                                                modifier = Modifier.testTag("course_lesson_watched_${lesson.id}")
                                            ) {
                                                Icon(
                                                    imageVector = if (isWatched) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                                                    contentDescription = if (isWatched) "Mark unwatched" else "Mark as watched",
                                                    tint = if (isWatched) successFg else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }

                                            IconButton(
                                                onClick = { activeLesson = lesson },
                                                modifier = Modifier.testTag("course_lesson_play_${lesson.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.PlayCircleOutline,
                                                    contentDescription = "Play ${lesson.title}",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }

                                        if (index < lessons.lastIndex) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }
            }
        }
    }

    // Live Extraction Progress Dialog
    if (importingState != null) {
        val progressFraction = if (importingState.totalLessons > 0) {
            (importingState.currentLesson.toFloat() / importingState.totalLessons.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
        AlertDialog(
            onDismissRequest = { /* Keep non-dismissable while writing files */ },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.FolderZip,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = "Importing Course Pack",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = importingState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (progressFraction != null) {
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {}
        )
    }

    // Post-Import "Delete Source ZIP?" Dialog
    val deletePrompt = pendingDeletePrompt
    if (deletePrompt != null) {
        AlertDialog(
            onDismissRequest = { pendingDeletePrompt = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = successFg
                )
            },
            title = {
                Text(
                    text = "Import Complete (${deletePrompt.lessonCount} ${if (deletePrompt.lessonCount == 1) "Lesson" else "Lessons"})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = "Delete the original ZIP file to free up storage space?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeletePrompt = null
                        val uriString = deletePrompt.sourceZipUri
                        if (!uriString.isNullOrBlank()) {
                            scope.launch {
                                val deleted = viewModel.deleteSourceZip(Uri.parse(uriString))
                                snackbarHostState.showSnackbar(
                                    if (deleted) {
                                        "Original ZIP deleted — space freed"
                                    } else {
                                        "Course imported! You can now safely delete the ZIP from Downloads."
                                    }
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("import_delete_zip_button")
                ) {
                    Text("Delete ZIP")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingDeletePrompt = null
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "Imported ${deletePrompt.lessonCount} lessons offline."
                            )
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("import_keep_zip_button")
                ) {
                    Text("Keep ZIP")
                }
            }
        )
    }

    // Active Media3 Encrypted Video Player
    if (course != null && installedPack != null && activeLesson != null) {
        EducationVideoPlayerScreen(
            courseTitle = course.title,
            lessons = lessons,
            activeLesson = activeLesson!!,
            installedPack = installedPack,
            isWatched = activeLesson!!.id in progressState.watchedLessonIds,
            preferredSubtitleLang = progressState.preferredSubtitleLang,
            onPreferredSubtitleLangChange = { viewModel.setPreferredSubtitleLang(it) },
            onSelectLesson = { activeLesson = it },
            onMarkWatched = { viewModel.markLessonWatched(it) },
            onToggleWatched = { viewModel.toggleLessonWatched(it) },
            onDismiss = { activeLesson = null }
        )
    }

    if (showComingSoonDialog && course != null) {
        AlertDialog(
            onDismissRequest = { showComingSoonDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VideoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            },
            title = {
                Text(
                    text = "Course Pack Coming Soon",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = "This encrypted video pack with subtitles is currently being prepared.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { showComingSoonDialog = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("course_coming_soon_ok_button")
                ) {
                    Text("Got It")
                }
            }
        )
    }

    if (showRemovePackDialog && course != null) {
        AlertDialog(
            onDismissRequest = { showRemovePackDialog = false },
            title = { Text("Remove Course Data?") },
            text = {
                Text("This deletes the imported encrypted lessons and subtitles for ${course.title} from internal storage to free up space.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRemovePackDialog = false
                        viewModel.removeCoursePack(course.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("course_confirm_remove_button")
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRemovePackDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAudioGuideSheet && course != null) {
        AudioGuidePlaceholderSheet(
            toolName = course.title,
            title = "Audio Guide — ${course.title}",
            subtitle = "Voice overview coming soon",
            accentColor = MaterialTheme.colorScheme.primary,
            onDismiss = { showAudioGuideSheet = false }
        )
    }

    if (showScienceSheet && course != null) {
        val formatCopy = if (course.isSilentVideo) {
            "Encrypted offline silent video lessons (.enc) decrypted purely in RAM during playback, paired with switchable English and فارسی WebVTT subtitles."
        } else {
            "Offline video lessons with synchronized CC subtitles (.vtt / .srt)."
        }
        ToolScienceSheet(
            title = "About ${course.title}",
            accentColor = MaterialTheme.colorScheme.primary,
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Course Format" to formatCopy,
                "How to Import a Pack" to
                    "Tap Download to fetch the external course ZIP, then tap Import Pack and select the ZIP archive. LabRAC safely extracts lessons into private storage and offers to delete the original ZIP.",
                "Offline Privacy" to
                    "No unencrypted videos are written to disk. All lessons, subtitle choices, and watch progress stay strictly on your device."
            )
        )
    }
}

@Composable
private fun SubtitleBadgePill(label: String) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun CourseMetaPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    containerColor: Color,
    contentColor: Color,
    bold: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
