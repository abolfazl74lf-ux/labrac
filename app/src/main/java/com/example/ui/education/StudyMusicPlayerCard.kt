package com.example.ui.education

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.VolumeMute
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Represents a user-picked local audio track (`.mp3` / `.m4a` / `.wav`) for background study playback.
 */
data class StudyMusicTrack(
    val uri: Uri,
    val title: String
)

/**
 * Attempts to persist read access for a SAF document URI so playlists stay readable across lessons.
 */
internal fun persistAudioReadPermission(context: Context, uri: Uri) {
    runCatching {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    }
}

/**
 * Resolves a human-friendly track title from a content URI using [OpenableColumns.DISPLAY_NAME].
 */
internal fun resolveAudioTrackTitle(context: Context, uri: Uri): String {
    val queried = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }.getOrNull()

    val raw = queried?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')
        ?: "Study Track"

    return raw
        .substringBeforeLast('.')
        .replace('_', ' ')
        .trim()
        .ifBlank { "Study Track" }
}

/**
 * Sleek compact background MP3 / music player allowing learners to play local music
 * simultaneously with silent subtitled course videos.
 */
@Composable
fun StudyMusicPlayerCard(
    playlist: List<StudyMusicTrack>,
    currentTrackIndex: Int,
    isPlaying: Boolean,
    isLoopEnabled: Boolean,
    volume: Float,
    modifier: Modifier = Modifier,
    onPickMusic: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onToggleLoop: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onClearPlaylist: () -> Unit
) {
    if (playlist.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF172030),
            border = BorderStroke(1.dp, Color(0xFF93C5FD).copy(alpha = 0.25f)),
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onPickMusic)
                .testTag("study_music_add_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = null,
                    tint = Color(0xFF93C5FD),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Add Study Music (MP3 from device)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }

    val safeIndex = currentTrackIndex.coerceIn(0, playlist.lastIndex)
    val currentTrack = playlist[safeIndex]

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF151C28),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("study_music_player_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Top Row: Track info + transport controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MusicNote,
                        contentDescription = null,
                        tint = Color(0xFF93C5FD),
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentTrack.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                    Text(
                        text = if (playlist.size > 1) "Track ${safeIndex + 1} of ${playlist.size} • Study Music"
                        else "Study Music",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.testTag("study_music_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause music" else "Play music",
                        tint = Color.White
                    )
                }

                if (playlist.size > 1) {
                    IconButton(
                        onClick = onNextTrack,
                        modifier = Modifier.testTag("study_music_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Next track",
                            tint = Color.White
                        )
                    }
                }

                IconButton(
                    onClick = onToggleLoop,
                    modifier = Modifier.testTag("study_music_loop_button")
                ) {
                    Icon(
                        imageVector = if (playlist.size == 1 && isLoopEnabled) Icons.Filled.RepeatOne
                        else Icons.Filled.Repeat,
                        contentDescription = if (isLoopEnabled) "Loop enabled" else "Loop disabled",
                        tint = if (isLoopEnabled) Color(0xFF93C5FD) else Color.White.copy(alpha = 0.42f)
                    )
                }
            }

            // Bottom Row: Volume slider + Change / Clear controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (volume <= 0.01f) Icons.Outlined.VolumeMute else Icons.Outlined.VolumeUp,
                    contentDescription = "Music volume",
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )

                Slider(
                    value = volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF93C5FD),
                        activeTrackColor = Color(0xFF93C5FD),
                        inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                        .testTag("study_music_volume_slider")
                )

                IconButton(
                    onClick = onPickMusic,
                    modifier = Modifier.testTag("study_music_change_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LibraryMusic,
                        contentDescription = "Change music tracks",
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onClearPlaylist,
                    modifier = Modifier.testTag("study_music_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear study music",
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
