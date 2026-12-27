package com.example.ui.education

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Handles tutorial playback or displays a polite "Coming Soon" dialog when [video.videoUrl] is blank.
 */
@Composable
fun EducationPlayerDialog(
    video: EducationVideo,
    isWatched: Boolean,
    onMarkWatched: () -> Unit,
    onToggleWatched: () -> Unit,
    onOpenLinkedTool: ((String) -> Unit)?,
    onDismiss: () -> Unit
) {
    if (video.videoUrl.isBlank()) {
        EducationComingSoonDialog(
            video = video,
            onOpenLinkedTool = onOpenLinkedTool,
            onDismiss = onDismiss
        )
        return
    }

    val context = LocalContext.current
    val linkedToolLabel = remember(video.linkedToolId) {
        EducationCatalog.resolveLinkedToolLabel(video.linkedToolId)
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
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${video.category.label} · ${video.durationLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (video.sourceType == VideoSourceType.WEB_EMBED || video.sourceType == VideoSourceType.DIRECT_MP4) {
                    val safeUrl = isSafeHttpUrl(video.videoUrl)
                    if (safeUrl) {
                        TextButton(
                            onClick = { openExternalVideoUrl(context, video.videoUrl) },
                            modifier = Modifier.testTag("education_open_external_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open Externally",
                                tint = Color(0xFF93C5FD),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "External",
                                color = Color(0xFF93C5FD),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
            }

            // Player Surface
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                when (video.sourceType) {
                    VideoSourceType.DIRECT_MP4 -> {
                        if (isSafeHttpUrl(video.videoUrl)) {
                            NativeVideoPlayerView(
                                videoUri = Uri.parse(video.videoUrl),
                                onCompleted = onMarkWatched
                            )
                        } else {
                            PlayerErrorFallback(
                                message = "This tutorial link is not a valid streaming URL.",
                                externalUrl = null
                            )
                        }
                    }

                    VideoSourceType.LOCAL_RAW -> {
                        val rawResId = remember(video.videoUrl) {
                            resolveRawResourceId(context, video.videoUrl)
                        }
                        if (rawResId != 0) {
                            val localUri = Uri.parse("android.resource://${context.packageName}/$rawResId")
                            NativeVideoPlayerView(
                                videoUri = localUri,
                                onCompleted = onMarkWatched
                            )
                        } else {
                            PlayerErrorFallback(
                                message = "Offline tutorial video file was not found in this build.",
                                externalUrl = null
                            )
                        }
                    }

                    VideoSourceType.WEB_EMBED -> {
                        val embedUrl = remember(video.videoUrl) {
                            toEmbeddableVideoUrl(video.videoUrl)
                        }
                        if (isSafeHttpUrl(embedUrl)) {
                            EmbeddedWebVideoPlayer(
                                embedUrl = embedUrl,
                                originalUrl = video.videoUrl
                            )
                        } else {
                            PlayerErrorFallback(
                                message = "Unable to embed this URL. Please check the tutorial link.",
                                externalUrl = video.videoUrl.takeIf { isSafeHttpUrl(it) }
                            )
                        }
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

                    if (video.linkedToolId != null && onOpenLinkedTool != null && linkedToolLabel != null) {
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenLinkedTool(video.linkedToolId)
                            },
                            modifier = Modifier.testTag("education_player_open_tool_button")
                        ) {
                            Text(
                                text = linkedToolLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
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
private fun EducationComingSoonDialog(
    video: EducationVideo,
    onOpenLinkedTool: ((String) -> Unit)?,
    onDismiss: () -> Unit
) {
    val linkedToolLabel = remember(video.linkedToolId) {
        EducationCatalog.resolveLinkedToolLabel(video.linkedToolId)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.VideoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = "Coming Soon",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This tutorial video will be available shortly.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${video.category.label} · ${video.level} · ${video.durationLabel}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (video.linkedToolId != null && onOpenLinkedTool != null && linkedToolLabel != null) {
                Button(
                    onClick = {
                        onDismiss()
                        onOpenLinkedTool(video.linkedToolId)
                    },
                    modifier = Modifier.testTag("coming_soon_open_tool_button")
                ) {
                    Text("Open $linkedToolLabel")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else {
                Button(onClick = onDismiss) {
                    Text("Got It")
                }
            }
        },
        dismissButton = {
            if (video.linkedToolId != null && onOpenLinkedTool != null) {
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}

@Composable
private fun NativeVideoPlayerView(
    videoUri: Uri,
    onCompleted: () -> Unit
) {
    var isBuffering by remember { mutableStateOf(true) }
    var hasError by remember { mutableStateOf(false) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                videoViewRef?.stopPlayback()
            }
            videoViewRef = null
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (!hasError) {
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
                            onCompleted()
                        }
                        setOnErrorListener { _, _, _ ->
                            isBuffering = false
                            hasError = true
                            true
                        }
                        setVideoURI(videoUri)
                        videoViewRef = this
                    }
                }
            )
        } else {
            PlayerErrorFallback(
                message = "Could not play this video stream. Try opening it externally.",
                externalUrl = videoUri.toString().takeIf { isSafeHttpUrl(it) }
            )
        }

        if (isBuffering && !hasError) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(color = Color.White)
                Text(
                    text = "Loading video...",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EmbeddedWebVideoPlayer(
    embedUrl: String,
    originalUrl: String
) {
    var isLoading by remember { mutableStateOf(true) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.loadUrl("about:blank")
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val uri = request?.url ?: return true
                            val scheme = uri.scheme?.lowercase().orEmpty()
                            return if (scheme == "http" || scheme == "https") {
                                false
                            } else {
                                true
                            }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            isLoading = false
                        }
                    }
                    loadUrl(embedUrl)
                    webViewRef = this
                }
            }
        )

        if (isLoading) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(color = Color.White)
                Text(
                    text = "Loading embedded player...",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }
    }

    // Keep unused warning quiet if caller wants fallback in future
    @Suppress("UNUSED_EXPRESSION")
    originalUrl
}

@Composable
private fun PlayerErrorFallback(
    message: String,
    externalUrl: String?
) {
    val context = LocalContext.current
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
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.9f)
        )
        if (externalUrl != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = { openExternalVideoUrl(context, externalUrl) }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open Externally")
            }
        }
    }
}

private fun resolveRawResourceId(context: Context, resourceName: String): Int {
    val sanitized = resourceName.trim().substringBeforeLast('.')
    if (sanitized.isBlank()) return 0
    return context.resources.getIdentifier(sanitized, "raw", context.packageName)
}

internal fun isSafeHttpUrl(url: String): Boolean {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return false
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
}

internal fun toEmbeddableVideoUrl(rawUrl: String): String {
    val url = rawUrl.trim()
    if (url.isEmpty()) return ""
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return url
    val host = uri.host?.lowercase().orEmpty()

    // YouTube watch / short links -> /embed/ID
    if (host.contains("youtube.com")) {
        val vParam = uri.getQueryParameter("v")
        if (!vParam.isNullOrBlank()) {
            return "https://www.youtube.com/embed/$vParam?rel=0"
        }
    }
    if (host == "youtu.be") {
        val id = uri.lastPathSegment
        if (!id.isNullOrBlank()) {
            return "https://www.youtube.com/embed/$id?rel=0"
        }
    }

    // Aparat links -> videohash embed frame
    if (host.contains("aparat.com") && uri.path?.startsWith("/v/") == true) {
        val hash = uri.lastPathSegment
        if (!hash.isNullOrBlank()) {
            return "https://www.aparat.com/video/video/embed/videohash/$hash/vt/frame"
        }
    }

    // Vimeo links -> player.vimeo.com/video/ID
    if (host.contains("vimeo.com") && !host.startsWith("player.")) {
        val id = uri.lastPathSegment
        if (!id.isNullOrBlank() && id.all { it.isDigit() }) {
            return "https://player.vimeo.com/video/$id"
        }
    }

    return url
}

private fun openExternalVideoUrl(context: Context, url: String) {
    if (!isSafeHttpUrl(url)) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
