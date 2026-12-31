package com.example.ui.education

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ClosedCaptionOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Full-screen in-app offline video player for imported course pack lessons,
 * supporting synchronized English `.srt` / `.vtt` subtitles with a `CC` toggle.
 */
@Composable
fun LessonPlaybackDialog(
    courseTitle: String,
    lesson: LessonItem,
    videoFile: File?,
    subtitleFile: File?,
    isWatched: Boolean,
    onMarkWatched: () -> Unit,
    onToggleWatched: () -> Unit,
    onDismiss: () -> Unit
) {
    val hasSubtitleTrack = subtitleFile != null && subtitleFile.exists()
    var subtitlesEnabled by remember(lesson.id, hasSubtitleTrack) { mutableStateOf(hasSubtitleTrack) }
    var subtitleCues by remember(lesson.id) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var activeSubtitleText by remember(lesson.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(subtitleFile) {
        subtitleCues = if (subtitleFile != null && subtitleFile.exists()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    CoursePackManager.parseSubtitles(subtitleFile.readText(Charsets.UTF_8))
                }.getOrDefault(emptyList())
            }
        } else {
            emptyList()
        }
    }

    var isBuffering by remember(lesson.id) { mutableStateOf(true) }
    var hasError by remember(lesson.id) { mutableStateOf(videoFile == null || !videoFile.exists()) }
    var videoViewRef by remember(lesson.id) { mutableStateOf<VideoView?>(null) }

    LaunchedEffect(videoViewRef, subtitleCues, subtitlesEnabled) {
        if (!subtitlesEnabled || subtitleCues.isEmpty()) {
            activeSubtitleText = null
            return@LaunchedEffect
        }
        while (true) {
            val view = videoViewRef
            if (view != null) {
                val posMs = runCatching { view.currentPosition.toLong() }.getOrDefault(-1L)
                activeSubtitleText = CoursePackManager.findActiveSubtitleCue(subtitleCues, posMs)
            }
            delay(200L)
        }
    }

    DisposableEffect(lesson.id) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            videoViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090D16))
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("education_player_dialog")
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("education_player_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Player",
                        tint = Color.White
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                ) {
                    Text(
                        text = lesson.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaText = if (lesson.durationLabel.isNotBlank()) {
                        "$courseTitle · ${lesson.durationLabel}"
                    } else {
                        courseTitle
                    }
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (hasSubtitleTrack) {
                    IconButton(
                        onClick = { subtitlesEnabled = !subtitlesEnabled },
                        modifier = Modifier.testTag("education_player_cc_toggle")
                    ) {
                        Icon(
                            imageVector = if (subtitlesEnabled) Icons.Outlined.ClosedCaption else Icons.Outlined.ClosedCaptionOff,
                            contentDescription = if (subtitlesEnabled) "Disable English subtitles" else "Enable English subtitles",
                            tint = if (subtitlesEnabled) Color(0xFF93C5FD) else Color.White.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            // Video + Subtitle Overlay Surface
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (!hasError && videoFile != null) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                val controller = MediaController(ctx).apply {
                                    setAnchorView(this@apply)
                                }
                                setMediaController(controller)
                                setOnPreparedListener { mp ->
                                    isBuffering = false
                                    mp.isLooping = false
                                    start()
                                }
                                setOnCompletionListener {
                                    onMarkWatched()
                                }
                                setOnErrorListener { _, _, _ ->
                                    isBuffering = false
                                    hasError = true
                                    true
                                }
                                setVideoURI(Uri.fromFile(videoFile))
                                videoViewRef = this
                            }
                        }
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFFCA5A5),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "This lesson video file could not be played. Try re-importing the course pack.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (isBuffering && !hasError) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(color = Color.White)
                        Text(
                            text = "Loading lesson...",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }

                // English CC Subtitle Overlay
                androidx.compose.animation.AnimatedVisibility(
                    visible = subtitlesEnabled && !activeSubtitleText.isNullOrBlank(),
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 20.dp, end = 20.dp, bottom = 76.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.78f),
                        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Text(
                            text = activeSubtitleText.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                                lineHeight = 20.sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                .testTag("education_player_subtitle_text")
                        )
                    }
                }
            }

            // Bottom action bar
            Surface(
                color = Color(0xFF111827),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onToggleWatched,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (isWatched) Color(0xFF065F46) else Color(0xFF1F2937),
                            contentColor = if (isWatched) Color(0xFFD1FAE5) else Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("education_player_mark_completed_button")
                    ) {
                        Icon(
                            imageVector = if (isWatched) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isWatched) "Completed" else "Mark Completed",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (hasSubtitleTrack) {
                        FilledTonalButton(
                            onClick = { subtitlesEnabled = !subtitlesEnabled },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (subtitlesEnabled) Color(0xFF1E3A8A) else Color(0xFF1F2937),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("education_player_cc_button")
                        ) {
                            Icon(
                                imageVector = if (subtitlesEnabled) Icons.Outlined.ClosedCaption else Icons.Outlined.ClosedCaptionOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (subtitlesEnabled) "EN CC On" else "EN CC Off",
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun isSafeHttpUrl(url: String): Boolean {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return false
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
}

internal fun openExternalCourseUrl(context: Context, url: String): Boolean {
    if (!isSafeHttpUrl(url)) return false
    return try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}
