package com.example.ui.education

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView

private val PLAYBACK_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

/**
 * Sleek, distraction-free fullscreen-capable Media3 video player with:
 * - True landscape fullscreen with transient system bars and rotation-safe playback
 * - Compact `⋮` settings `ModalBottomSheet` (Subtitles EN/FA/Off, Speed, Completed toggle)
 * - Independent background MP3 Study Music player (`handleAudioFocus = false` on silent video)
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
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
    onFullscreenChange: (Boolean) -> Unit = {},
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
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isEffectivelyFullscreen = isFullscreen || isLandscape
    var controlsVisible by remember { mutableStateOf(true) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showLandscapeMusicSheet by remember { mutableStateOf(false) }
    var playbackError by remember(activeLesson.id) { mutableStateOf<String?>(null) }
    var subtitleAppearance by remember(context) { mutableStateOf(SubtitleAppearanceStore.load(context)) }
    var activeSubtitleCues by remember(activeLesson.id) { mutableStateOf<List<String>>(emptyList()) }
    val subtitlesEnabled = activeSubtitleLang != EducationProgressState.SUBTITLE_LANG_OFF

    // Tell parent screen to hide underlying UI completely while fullscreen is active.
    LaunchedEffect(isEffectivelyFullscreen) {
        onFullscreenChange(isEffectivelyFullscreen)
    }
    DisposableEffect(Unit) {
        onDispose { onFullscreenChange(false) }
    }

    // Background Study Music state (survives Previous/Next lesson switches)
    var musicPlaylist by remember { mutableStateOf<List<StudyMusicTrack>>(emptyList()) }
    var currentTrackIndex by remember { mutableIntStateOf(0) }
    var isMusicPlaying by remember { mutableStateOf(false) }
    var isMusicLoopEnabled by rememberSaveable { mutableStateOf(true) }
    var musicVolume by rememberSaveable { mutableFloatStateOf(0.75f) }

    // Silent Video ExoPlayer — NEVER grabs audio focus so background music keeps playing uninterrupted.
    val videoPlayer = remember(context) {
        val routingFactory = EncryptedAwareDataSourceFactory(context)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(routingFactory))
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
            .build()
            .apply {
                volume = 0f
                playWhenReady = true
            }
    }

    // Independent Background Music ExoPlayer
    val musicPlayer = remember(context) {
        val musicAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        ExoPlayer.Builder(context)
            .setAudioAttributes(musicAttrs, /* handleAudioFocus = */ true)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ALL
                volume = 0.75f
            }
    }

    val musicPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val tracks = uris.map { uri ->
                persistAudioReadPermission(context, uri)
                StudyMusicTrack(uri = uri, title = resolveAudioTrackTitle(context, uri))
            }
            musicPlaylist = tracks
            currentTrackIndex = 0
            musicPlayer.setMediaItems(tracks.map { MediaItem.fromUri(it.uri) }, 0, 0L)
            musicPlayer.repeatMode = when {
                !isMusicLoopEnabled -> Player.REPEAT_MODE_OFF
                tracks.size == 1 -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_ALL
            }
            musicPlayer.volume = musicVolume
            musicPlayer.prepare()
            musicPlayer.playWhenReady = true
        }
    }

    // Load active lesson video and attach available WebVTT tracks
    LaunchedEffect(videoFile?.absolutePath, enSubtitleFile?.absolutePath, faSubtitleFile?.absolutePath) {
        playbackError = null
        if (videoFile == null || !videoFile.exists()) {
            playbackError = "This lesson file is missing. Try re-importing the course pack."
            videoPlayer.clearMediaItems()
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

        videoPlayer.setMediaItem(mediaItem)
        videoPlayer.volume = 0f
        videoPlayer.setPlaybackSpeed(playbackSpeed)
        videoPlayer.prepare()
        videoPlayer.playWhenReady = true
    }

    // Live subtitle track switch
    LaunchedEffect(activeSubtitleLang, activeLesson.id) {
        val builder = videoPlayer.trackSelectionParameters.buildUpon()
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
                activeSubtitleCues = emptyList()
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            }
        }
        videoPlayer.trackSelectionParameters = builder.build()
    }

    LaunchedEffect(playbackSpeed) {
        videoPlayer.setPlaybackSpeed(playbackSpeed)
    }

    LaunchedEffect(musicVolume) {
        musicPlayer.volume = musicVolume
    }

    LaunchedEffect(isMusicLoopEnabled, musicPlaylist.size) {
        musicPlayer.repeatMode = when {
            !isMusicLoopEnabled -> Player.REPEAT_MODE_OFF
            musicPlaylist.size == 1 -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_ALL
        }
    }

    // Listeners for video & music players
    DisposableEffect(videoPlayer, activeLesson.id) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    onMarkWatched(activeLesson.id)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = "Unable to play this encrypted lesson (${error.errorCodeName})."
            }

            override fun onCues(cueGroup: CueGroup) {
                activeSubtitleCues = cueGroup.cues.mapNotNull { cue ->
                    cue.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                }
            }
        }
        videoPlayer.addListener(listener)
        onDispose { videoPlayer.removeListener(listener) }
    }

    DisposableEffect(musicPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isMusicPlaying = isPlaying
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val idx = musicPlayer.currentMediaItemIndex
                if (idx >= 0) currentTrackIndex = idx
            }
        }
        musicPlayer.addListener(listener)
        onDispose { musicPlayer.removeListener(listener) }
    }

    // Pause both players when app goes to background; release cleanly when leaving screen
    DisposableEffect(lifecycleOwner, videoPlayer, musicPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                videoPlayer.pause()
                musicPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            videoPlayer.release()
            musicPlayer.release()
        }
    }

    val closePlayer: () -> Unit = {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onFullscreenChange(false)
        onDismiss()
    }

    val exitFullscreen: () -> Unit = {
        isFullscreen = false
        if (isLandscape) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Release portrait lock once rotation has settled back to portrait.
    LaunchedEffect(isFullscreen, isLandscape) {
        if (isFullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else if (!isLandscape) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    BackHandler {
        if (isEffectivelyFullscreen) exitFullscreen() else closePlayer()
    }

    Dialog(
        onDismissRequest = closePlayer,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window

        // Always keep the dialog window strictly MATCH_PARENT with an opaque black backdrop
        // so zero underlying Activity UI can ever bleed through edges or camera cutouts.
        DisposableEffect(dialogWindow) {
            dialogWindow?.let { win ->
                win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                win.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
                win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                WindowCompat.setDecorFitsSystemWindows(win, false)
            }
            onDispose { }
        }

        // Manage display cutouts, system bar colors, and immersive transient bars cleanly.
        DisposableEffect(isEffectivelyFullscreen, activity, dialogWindow) {
            val activityWin = activity?.window
            @Suppress("DEPRECATION")
            val prevActStatusColor = activityWin?.statusBarColor
            @Suppress("DEPRECATION")
            val prevActNavColor = activityWin?.navigationBarColor
            val prevActCutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                activityWin?.attributes?.layoutInDisplayCutoutMode
            } else null

            if (isEffectivelyFullscreen) {
                dialogWindow?.let { applyFullscreenWindowStyle(it, fullscreen = true) }
                activityWin?.let { applyFullscreenWindowStyle(it, fullscreen = true) }
            } else {
                dialogWindow?.let { applyFullscreenWindowStyle(it, fullscreen = false) }
                activityWin?.let { applyFullscreenWindowStyle(it, fullscreen = false) }
                controlsVisible = true
            }

            onDispose {
                dialogWindow?.let { applyFullscreenWindowStyle(it, fullscreen = false) }
                activityWin?.let { win ->
                    setSystemBarsVisible(win, visible = true)
                    @Suppress("DEPRECATION")
                    if (prevActStatusColor != null) win.statusBarColor = prevActStatusColor
                    @Suppress("DEPRECATION")
                    if (prevActNavColor != null) win.navigationBarColor = prevActNavColor
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && prevActCutout != null) {
                        val lp = win.attributes
                        lp.layoutInDisplayCutoutMode = prevActCutout
                        win.attributes = lp
                    }
                }
            }
        }

        // Restore activity orientation when leaving the player screen completely.
        DisposableEffect(activity) {
            val initialOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            onDispose {
                activity?.requestedOrientation = initialOrientation
            }
        }

        val ccBadgeText = when (activeSubtitleLang) {
            EducationProgressState.SUBTITLE_LANG_EN -> "EN"
            EducationProgressState.SUBTITLE_LANG_FA -> "فا"
            else -> "CC"
        }

        // Solid opaque full-screen backdrop eliminates any bleed-through during rotation or layout changes.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isEffectivelyFullscreen) Color.Black else Color(0xFF0A0D12))
                .then(if (isEffectivelyFullscreen) Modifier else Modifier.systemBarsPadding())
                .testTag("education_video_player_screen")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Portrait compact top bar
                if (!isEffectivelyFullscreen) {
                    PlayerOverlayBar(
                        lessonTitle = "Lesson ${activeLesson.order} • ${activeLesson.title}",
                        ccBadgeText = ccBadgeText,
                        ccActive = activeSubtitleLang != EducationProgressState.SUBTITLE_LANG_OFF,
                        isFullscreen = false,
                        showMusicButton = false,
                        musicPlaying = isMusicPlaying,
                        useScrim = false,
                        onBack = closePlayer,
                        onOpenMusic = { showLandscapeMusicSheet = true },
                        onOpenSettings = { showSettingsSheet = true },
                        onToggleFullscreen = { isFullscreen = true }
                    )
                }

                // Video frame (16:9 in Portrait, 100% fillMaxSize in Landscape Fullscreen)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isEffectivelyFullscreen) Modifier.fillMaxSize()
                            else Modifier.aspectRatio(16f / 9f)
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
                                    color = Color.White,
                                    textAlign = TextAlign.Center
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
                                        setShutterBackgroundColor(AndroidColor.BLACK)
                                        setShowSubtitleButton(false)
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        setControllerVisibilityListener(
                                            PlayerView.ControllerVisibilityListener { visibility ->
                                                controlsVisible = visibility == android.view.View.VISIBLE
                                            }
                                        )
                                        hideBuiltInSubtitleView(subtitleView)
                                        player = videoPlayer
                                    }
                                },
                                update = { view ->
                                    if (view.player !== videoPlayer) {
                                        view.player = videoPlayer
                                    }
                                    if (view.resizeMode != AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                                        view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    hideBuiltInSubtitleView(view.subtitleView)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Draggable Compose subtitle overlay (portrait & fullscreen, zero video shrinking)
                        if (playbackError == null && subtitlesEnabled) {
                            val currentSubtitleText = remember(activeSubtitleCues) {
                                activeSubtitleCues.joinToString("\n")
                            }
                            if (currentSubtitleText.isNotBlank()) {
                                DraggableSubtitleOverlay(
                                    cueText = currentSubtitleText,
                                    isRtl = activeSubtitleLang == EducationProgressState.SUBTITLE_LANG_FA,
                                    appearance = subtitleAppearance,
                                    onYFractionChange = { nextFraction ->
                                        subtitleAppearance = subtitleAppearance.copy(subtitleYFraction = nextFraction)
                                    },
                                    onYFractionCommit = { finalFraction ->
                                        val updated = subtitleAppearance.copy(subtitleYFraction = finalFraction)
                                        subtitleAppearance = updated
                                        SubtitleAppearanceStore.save(context, updated)
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        // Auto-hiding top overlay bar in Landscape Fullscreen
                        if (isEffectivelyFullscreen) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = controlsVisible,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                            ) {
                                PlayerOverlayBar(
                                    lessonTitle = "Lesson ${activeLesson.order} • ${activeLesson.title}",
                                    ccBadgeText = ccBadgeText,
                                    ccActive = activeSubtitleLang != EducationProgressState.SUBTITLE_LANG_OFF,
                                    isFullscreen = true,
                                    showMusicButton = true,
                                    musicPlaying = isMusicPlaying,
                                    useScrim = true,
                                    onBack = exitFullscreen,
                                    onOpenMusic = { showLandscapeMusicSheet = true },
                                    onOpenSettings = { showSettingsSheet = true },
                                    onToggleFullscreen = exitFullscreen
                                )
                            }
                        }
                    }

                    // Clean distraction-free Portrait area below video: lesson context + Study Music Player + Prev/Next
                    if (!isEffectivelyFullscreen) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Compact lesson info header (clean, minimal)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = activeLesson.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!activeLesson.persianTitle.isNullOrBlank()) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = activeLesson.persianTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.68f),
                                            textAlign = TextAlign.Start,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                Text(
                                    text = courseTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.45f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Built-in Background MP3 Study Music Player
                            StudyMusicPlayerCard(
                                playlist = musicPlaylist,
                                currentTrackIndex = currentTrackIndex,
                                isPlaying = isMusicPlaying,
                                isLoopEnabled = isMusicLoopEnabled,
                                volume = musicVolume,
                                onPickMusic = { musicPickerLauncher.launch(arrayOf("audio/*")) },
                                onTogglePlayPause = {
                                    if (musicPlayer.isPlaying) musicPlayer.pause() else musicPlayer.play()
                                },
                                onNextTrack = {
                                    if (musicPlaylist.size > 1) {
                                        val nextIdx = (currentTrackIndex + 1) % musicPlaylist.size
                                        musicPlayer.seekToDefaultPosition(nextIdx)
                                        currentTrackIndex = nextIdx
                                        musicPlayer.play()
                                    }
                                },
                                onToggleLoop = { isMusicLoopEnabled = !isMusicLoopEnabled },
                                onVolumeChange = { musicVolume = it },
                                onClearPlaylist = {
                                    musicPlayer.stop()
                                    musicPlayer.clearMediaItems()
                                    musicPlaylist = emptyList()
                                    currentTrackIndex = 0
                                    isMusicPlaying = false
                                }
                            )

                            Spacer(modifier = Modifier.weight(1f))

                            // Compact Bottom Navigation Row: <- Previous | 8 / 9 | Next ->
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
                                        tint = if (previousLesson != null) Color.White else Color.White.copy(alpha = 0.28f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Previous",
                                        color = if (previousLesson != null) Color.White else Color.White.copy(alpha = 0.28f),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Text(
                                    text = "${if (currentIndex >= 0) currentIndex + 1 else activeLesson.order} / ${lessons.size}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = Color.White.copy(alpha = 0.72f)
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
                                        color = if (nextLesson != null) Color.White else Color.White.copy(alpha = 0.28f),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (nextLesson != null) Color.White else Color.White.copy(alpha = 0.28f)
                                    )
                                }
                            }
                        }
                    }
            }
        }
    }

    // Sleek `⋮` Player Settings ModalBottomSheet
    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = sheetState,
            containerColor = Color(0xFF151C28),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(
                    text = "Player Settings",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )

                // 1. Subtitles
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SheetSubtitleChip(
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
                        SheetSubtitleChip(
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
                        SheetSubtitleChip(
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

                // 2. Playback Speed
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PLAYBACK_SPEEDS) { speed ->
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
                                    containerColor = Color(0xFF1E2736),
                                    labelColor = Color.White.copy(alpha = 0.88f),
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

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // 3. Subtitle Appearance (live color, opacity, font size, edge style + reset position)
                SubtitleAppearanceSection(
                    appearance = subtitleAppearance,
                    onAppearanceChange = { updated ->
                        subtitleAppearance = updated
                        SubtitleAppearanceStore.save(context, updated)
                    },
                    onResetPosition = {
                        val updated = subtitleAppearance.copy(
                            subtitleYFraction = SubtitleAppearance.DEFAULT_Y_FRACTION
                        )
                        subtitleAppearance = updated
                        SubtitleAppearanceStore.save(context, updated)
                    },
                    onReset = {
                        val defaults = SubtitleAppearance.DEFAULT
                        subtitleAppearance = defaults
                        SubtitleAppearanceStore.save(context, defaults)
                    }
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // 4. Lesson Completed Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isWatched) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = if (isWatched) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Mark Lesson as Completed",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = Color.White
                        )
                    }
                    Switch(
                        checked = isWatched,
                        onCheckedChange = { onToggleWatched(activeLesson.id) },
                        modifier = Modifier.testTag("player_watched_toggle")
                    )
                }

                // 4. Subtle footer note
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = Color(0xFF4ADE80).copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Encrypted offline lesson • Decrypted in RAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.56f)
                    )
                }
            }
        }
    }

    // Landscape Fullscreen quick Study Music sheet
    if (showLandscapeMusicSheet) {
        val musicSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showLandscapeMusicSheet = false },
            sheetState = musicSheetState,
            containerColor = Color(0xFF101622),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Study Music",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                StudyMusicPlayerCard(
                    playlist = musicPlaylist,
                    currentTrackIndex = currentTrackIndex,
                    isPlaying = isMusicPlaying,
                    isLoopEnabled = isMusicLoopEnabled,
                    volume = musicVolume,
                    onPickMusic = { musicPickerLauncher.launch(arrayOf("audio/*")) },
                    onTogglePlayPause = {
                        if (musicPlayer.isPlaying) musicPlayer.pause() else musicPlayer.play()
                    },
                    onNextTrack = {
                        if (musicPlaylist.size > 1) {
                            val nextIdx = (currentTrackIndex + 1) % musicPlaylist.size
                            musicPlayer.seekToDefaultPosition(nextIdx)
                            currentTrackIndex = nextIdx
                            musicPlayer.play()
                        }
                    },
                    onToggleLoop = { isMusicLoopEnabled = !isMusicLoopEnabled },
                    onVolumeChange = { musicVolume = it },
                    onClearPlaylist = {
                        musicPlayer.stop()
                        musicPlayer.clearMediaItems()
                        musicPlaylist = emptyList()
                        currentTrackIndex = 0
                        isMusicPlaying = false
                    }
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun PlayerOverlayBar(
    lessonTitle: String,
    ccBadgeText: String,
    ccActive: Boolean,
    isFullscreen: Boolean,
    showMusicButton: Boolean,
    musicPlaying: Boolean,
    useScrim: Boolean,
    onBack: () -> Unit,
    onOpenMusic: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleFullscreen: () -> Unit
) {
    val bgModifier = if (useScrim) {
        Modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.78f),
                    Color.Transparent
                )
            )
        )
    } else {
        Modifier
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(bgModifier)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("player_close_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = if (isFullscreen) "Exit fullscreen" else "Close player",
                tint = Color.White
            )
        }

        Text(
            text = lessonTitle,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
        )

        if (showMusicButton) {
            IconButton(
                onClick = onOpenMusic,
                modifier = Modifier.testTag("player_landscape_music_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = "Study music",
                    tint = if (musicPlaying) Color(0xFF93C5FD) else Color.White.copy(alpha = 0.85f)
                )
            }
        }

        // Compact quick CC status pill (tapping opens settings sheet)
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .clickable(onClick = onOpenSettings)
                .testTag("player_cc_badge"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (ccActive) Color(0xFF93C5FD).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.12f),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (ccActive) Color(0xFF93C5FD).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.24f)
                )
            ) {
                Text(
                    text = ccBadgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (ccActive) Color(0xFFBFDBFE) else Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("player_settings_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "Player settings",
                tint = Color.White
            )
        }

        IconButton(
            onClick = onToggleFullscreen,
            modifier = Modifier.testTag("player_fullscreen_button")
        ) {
            Icon(
                imageVector = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                contentDescription = if (isFullscreen) "Exit fullscreen" else "Enter fullscreen",
                tint = Color.White
            )
        }
    }
}

@Composable
private fun SheetSubtitleChip(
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
            containerColor = Color(0xFF1E2736),
            labelColor = Color.White.copy(alpha = 0.88f),
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = Color(0xFF121822),
            disabledLabelColor = Color.White.copy(alpha = 0.28f)
        ),
        modifier = modifier.heightIn(min = 48.dp)
    )
}

private fun applyFullscreenWindowStyle(window: Window, fullscreen: Boolean) {
    WindowCompat.setDecorFitsSystemWindows(window, !fullscreen)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val lp = window.attributes
        lp.layoutInDisplayCutoutMode = if (fullscreen) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
        }
        window.attributes = lp
    }
    if (fullscreen) {
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
        @Suppress("DEPRECATION")
        window.statusBarColor = AndroidColor.BLACK
        @Suppress("DEPRECATION")
        window.navigationBarColor = AndroidColor.BLACK
    }
    setSystemBarsVisible(window, visible = !fullscreen)
}

private fun setSystemBarsVisible(window: Window, visible: Boolean) {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (visible) {
        controller.show(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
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
