package com.example.ui.education

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import java.io.File

private val PLAYBACK_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

/**
 * Full-screen Media3 ExoPlayer dialog streaming AES-128-CTR `.enc` lesson videos purely in RAM
 * with instant random-access seeking, switchable English / فارسی WebVTT subtitles,
 * speed control (0.75x–2.0x), fullscreen orientation toggle, and Previous/Next navigation.
 */
@OptIn(UnstableApi::class)
@Composable
fun EducationVideoPlayerScreen(
    courseTitle: String,
    lessons: List<LessonItem>,
    activeLesson: LessonItem,
    installedPack: InstalledCoursePack,
    isWatched: Boolean,
    preferredSubtitleLang: String,
    onPreferredSubtitleLangChange: (String) -> Unit,
    onSelectLesson: (LessonItem) -> Unit,
    onMarkWatched: (String) -> Unit,
    onToggleWatched: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }

    val currentIndex = remember(lessons, activeLesson.id) {
        lessons.indexOfFirst { it.id == activeLesson.id }
    }
    val previousLesson = if (currentIndex > 0) lessons[currentIndex - 1] else null
    val nextLesson = if (currentIndex >= 0 && currentIndex < lessons.lastIndex) lessons[currentIndex + 1] else null

    val videoFile = remember(installedPack.directoryPath, activeLesson.videoFileName) {
        CoursePackImporter.resolveCourseFile(installedPack, activeLesson.videoFileName)
            ?: CoursePackManager.resolveLessonFile(installedPack, activeLesson.videoFileName)
    }
    val enSubtitleFile = remember(installedPack.directoryPath, activeLesson.effectiveEnSubtitle) {
        CoursePackImporter.resolveCourseFile(installedPack, activeLesson.effectiveEnSubtitle)
            ?: CoursePackManager.resolveLessonFile(installedPack, activeLesson.effectiveEnSubtitle)
    }
    val faSubtitleFile = remember(installedPack.directoryPath, activeLesson.effectiveFaSubtitle) {
        CoursePackImporter.resolveCourseFile(installedPack, activeLesson.effectiveFaSubtitle)
            ?: CoursePackManager.resolveLessonFile(installedPack, activeLesson.effectiveFaSubtitle)
    }

    val hasEn = enSubtitleFile != null
    val hasFa = faSubtitleFile != null

    // Effective active language falls back gracefully when a single lesson misses the preferred track.
    var activeSubtitleLang by remember(activeLesson.id, preferredSubtitleLang, hasEn, hasFa) {
        val resolved = when (preferredSubtitleLang) {
            EducationProgressState.SUBTITLE_LANG_EN -> when {
                hasEn -> EducationProgressState.SUBTITLE_LANG_EN
                hasFa -> EducationProgressState.SUBTITLE_LANG_FA
                else -> EducationProgressState.SUBTITLE_LANG_OFF
            }
            EducationProgressState.SUBTITLE_LANG_FA -> when {
                hasFa -> EducationProgressState.SUBTITLE_LANG_FA
                hasEn -> EducationProgressState.SUBTITLE_LANG_EN
                else -> EducationProgressState.SUBTITLE_LANG_OFF
            }
            else -> EducationProgressState.SUBTITLE_LANG_OFF
        }
        mutableStateOf(resolved)
    }

    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1.0f) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var playbackError by remember(activeLesson.id) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(context) {
        val routingFactory = EncryptedAwareDataSourceFactory(context)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(routingFactory))
            .build()
            .apply {
                playWhenReady = true
            }
    }

    // Load the active lesson media item and attach available WebVTT subtitle tracks.
    LaunchedEffect(videoFile?.absolutePath, enSubtitleFile?.absolutePath, faSubtitleFile?.absolutePath) {
        playbackError = null
        if (videoFile == null || !videoFile.exists()) {
            playbackError = "This lesson file is missing. Try re-importing the course pack."
            exoPlayer.clearMediaItems()
            return@LaunchedEffect
        }

        val subtitleConfigs = buildList {
            if (enSubtitleFile != null) {
                add(
                    MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(enSubtitleFile))
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage("en")
                        .setLabel("English")
                        .setSelectionFlags(
                            if (activeSubtitleLang == EducationProgressState.SUBTITLE_LANG_EN) C.SELECTION_FLAG_DEFAULT else 0
                        )
                        .build()
                )
            }
            if (faSubtitleFile != null) {
                add(
                    MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(faSubtitleFile))
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage("fa")
                        .setLabel("فارسی")
                        .setSelectionFlags(
                            if (activeSubtitleLang == EducationProgressState.SUBTITLE_LANG_FA) C.SELECTION_FLAG_DEFAULT else 0
                        )
                        .build()
                )
            }
        }

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(videoFile))
            .setMimeType(MimeTypes.VIDEO_MP4)
            .setSubtitleConfigurations(subtitleConfigs)
            .build()

        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.setPlaybackSpeed(playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    // Apply live subtitle track selection whenever the user switches EN / FA / Off.
    LaunchedEffect(activeSubtitleLang, activeLesson.id) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        when (activeSubtitleLang) {
            EducationProgressState.SUBTITLE_LANG_EN -> {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setPreferredTextLanguage("en")
            }
            EducationProgressState.SUBTITLE_LANG_FA -> {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setPreferredTextLanguage("fa")
            }
            else -> {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            }
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    LaunchedEffect(playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed)
    }

    DisposableEffect(exoPlayer, activeLesson.id) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    onMarkWatched(activeLesson.id)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = "Unable to play this encrypted lesson (${error.errorCodeName})."
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // Pause on background and release player + restore orientation cleanly on exit.
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    DisposableEffect(isFullscreen, activity) {
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (isFullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            activity?.requestedOrientation = previousOrientation
        }
    }

    val closePlayer: () -> Unit = {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDismiss()
    }

    BackHandler {
        if (isFullscreen) isFullscreen = false else closePlayer()
    }

    Dialog(
        onDismissRequest = closePlayer,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0D12))
                .systemBarsPadding()
                .testTag("education_video_player_screen"),
            color = Color(0xFF0A0D12)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header bar (compact in fullscreen mode)
                if (!isFullscreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = closePlayer,
                            modifier = Modifier.testTag("player_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close player",
                                tint = Color.White
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = "Lesson ${activeLesson.order} • ${activeLesson.title}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeLesson.persianTitle?.takeIf { it.isNotBlank() } ?: courseTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { onToggleWatched(activeLesson.id) },
                            modifier = Modifier.testTag("player_watched_toggle")
                        ) {
                            Icon(
                                imageVector = if (isWatched) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                                contentDescription = if (isWatched) "Marked watched" else "Mark watched",
                                tint = if (isWatched) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.78f)
                            )
                        }

                        IconButton(
                            onClick = { isFullscreen = true },
                            modifier = Modifier.testTag("player_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fullscreen,
                                contentDescription = "Enter fullscreen",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Video surface
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isFullscreen) Modifier.weight(1f)
                            else Modifier
                                .weight(1f, fill = false)
                                .aspectRatio(16f / 9f)
                        )
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (playbackError != null) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = playbackError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    useController = true
                                    controllerShowTimeoutMs = 3000
                                    setShowSubtitleButton(false)
                                    subtitleView?.apply {
                                        setApplyEmbeddedStyles(false)
                                        setApplyEmbeddedFontSizes(false)
                                        setStyle(
                                            CaptionStyleCompat(
                                                AndroidColor.WHITE,
                                                AndroidColor.argb(195, 12, 16, 24),
                                                AndroidColor.TRANSPARENT,
                                                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                                AndroidColor.BLACK,
                                                Typeface.SANS_SERIF
                                            )
                                        )
                                        setFractionalTextSize(0.055f)
                                        setBottomPaddingFraction(0.06f)
                                    }
                                    player = exoPlayer
                                }
                            },
                            update = { view ->
                                if (view.player !== exoPlayer) {
                                    view.player = exoPlayer
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (isFullscreen) {
                        IconButton(
                            onClick = { isFullscreen = false },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .testTag("player_exit_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FullscreenExit,
                                contentDescription = "Exit fullscreen",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Controls below the video frame (Subtitles selector, Speed selector, Prev/Next)
                if (!isFullscreen) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Subtitles selector bar
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF151B26),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ClosedCaption,
                                        contentDescription = null,
                                        tint = Color(0xFF93C5FD),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Subtitles",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White
                                    )
                                    if (!hasEn && hasFa) {
                                        Text(
                                            text = "• فارسی only for this lesson",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.6f)
                                        )
                                    } else if (hasEn && !hasFa) {
                                        Text(
                                            text = "• English only for this lesson",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.6f)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SubtitleChip(
                                        label = "English",
                                        selected = activeSubtitleLang == EducationProgressState.SUBTITLE_LANG_EN,
                                        enabled = hasEn,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("subtitle_chip_en"),
                                        onClick = {
                                            activeSubtitleLang = EducationProgressState.SUBTITLE_LANG_EN
                                            onPreferredSubtitleLangChange(EducationProgressState.SUBTITLE_LANG_EN)
                                        }
                                    )
                                    SubtitleChip(
                                        label = "فارسی",
                                        selected = activeSubtitleLang == EducationProgressState.SUBTITLE_LANG_FA,
                                        enabled = hasFa,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("subtitle_chip_fa"),
                                        onClick = {
                                            activeSubtitleLang = EducationProgressState.SUBTITLE_LANG_FA
                                            onPreferredSubtitleLangChange(EducationProgressState.SUBTITLE_LANG_FA)
                                        }
                                    )
                                    SubtitleChip(
                                        label = "Off",
                                        selected = activeSubtitleLang == EducationProgressState.SUBTITLE_LANG_OFF,
                                        enabled = true,
                                        modifier = Modifier
                                            .weight(0.8f)
                                            .testTag("subtitle_chip_off"),
                                        onClick = {
                                            activeSubtitleLang = EducationProgressState.SUBTITLE_LANG_OFF
                                            onPreferredSubtitleLangChange(EducationProgressState.SUBTITLE_LANG_OFF)
                                        }
                                    )
                                }
                            }
                        }

                        // Playback speed bar
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF151B26),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Speed,
                                        contentDescription = null,
                                        tint = Color(0xFF93C5FD),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Playback Speed",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PLAYBACK_SPEEDS.forEach { speed ->
                                        val isSelected = playbackSpeed == speed
                                        val label = if (speed == 1.0f) "1.0x" else "${speed}x"
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { playbackSpeed = speed },
                                            label = {
                                                Text(
                                                    text = label,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = Color(0xFF1E2636),
                                                labelColor = Color.White.copy(alpha = 0.85f),
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("speed_chip_${label.replace('.', '_')}")
                                        )
                                    }
                                }
                            }
                        }

                        // Encryption status hint
                        if (activeLesson.isEncrypted) {
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = Color(0xFF4ADE80),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Encrypted offline lesson — decrypted securely in RAM only",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Previous / Next Lesson bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { previousLesson?.let(onSelectLesson) },
                                enabled = previousLesson != null,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("player_previous_lesson_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (previousLesson != null) Color.White else Color.White.copy(alpha = 0.3f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Previous",
                                    color = if (previousLesson != null) Color.White else Color.White.copy(alpha = 0.3f),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Text(
                                text = "${if (currentIndex >= 0) currentIndex + 1 else activeLesson.order} / ${lessons.size}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = Color.White.copy(alpha = 0.7f)
                            )

                            TextButton(
                                onClick = { nextLesson?.let(onSelectLesson) },
                                enabled = nextLesson != null,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("player_next_lesson_button")
                            ) {
                                Text(
                                    text = "Next",
                                    color = if (nextLesson != null) Color.White else Color.White.copy(alpha = 0.3f),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (nextLesson != null) Color.White else Color.White.copy(alpha = 0.3f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubtitleChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color(0xFF1E2636),
            labelColor = Color.White.copy(alpha = 0.88f),
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = Color(0xFF131822),
            disabledLabelColor = Color.White.copy(alpha = 0.3f)
        ),
        modifier = modifier.heightIn(min = 48.dp)
    )
}

/**
 * Routes `.enc` video URIs through [EncryptedFileDataSource] while allowing plain `.vtt` subtitle
 * tracks and non-encrypted media to load directly via [FileDataSource] / [DefaultDataSource].
 */
@OptIn(UnstableApi::class)
private class EncryptedAwareDataSourceFactory(context: Context) : DataSource.Factory {
    private val encryptedFactory = EncryptedFileDataSource.Factory()
    private val plainFactory = DefaultDataSource.Factory(context, FileDataSource.Factory())

    override fun createDataSource(): DataSource = RoutingDataSource(
        encryptedSource = encryptedFactory.createDataSource(),
        plainSource = plainFactory.createDataSource()
    )

    private class RoutingDataSource(
        private val encryptedSource: DataSource,
        private val plainSource: DataSource
    ) : DataSource {
        private var active: DataSource? = null

        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            encryptedSource.addTransferListener(transferListener)
            plainSource.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val isEncrypted = dataSpec.uri.path?.endsWith(".enc", ignoreCase = true) == true
            val chosen = if (isEncrypted) encryptedSource else plainSource
            active = chosen
            return chosen.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

        override fun getUri(): Uri? = active?.uri

        override fun close() {
            val toClose = active
            active = null
            toClose?.close()
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
