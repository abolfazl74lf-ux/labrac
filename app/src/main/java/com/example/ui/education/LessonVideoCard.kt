package com.example.ui.education

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * Modern YouTube/Coursera-style 16:9 lesson card displaying an asynchronously extracted,
 * RAM-decrypted first-frame thumbnail, duration pill, watched checkmark, bilingual titles,
 * and CC language badges.
 */
@Composable
fun LessonVideoCard(
    courseId: String,
    lesson: LessonItem,
    installedPack: InstalledCoursePack,
    isWatched: Boolean,
    successFg: Color,
    modifier: Modifier = Modifier,
    onPlay: () -> Unit,
    onToggleWatched: () -> Unit
) {
    val context = LocalContext.current
    val videoFile = remember(installedPack.directoryPath, lesson.videoFileName) {
        CoursePackImporter.resolveCourseFile(installedPack, lesson.videoFileName)
            ?: CoursePackManager.resolveLessonFile(installedPack, lesson.videoFileName)
    }

    var thumbState by remember(courseId, lesson.id, videoFile?.absolutePath) {
        mutableStateOf<LessonThumbnailResult?>(null)
    }

    LaunchedEffect(courseId, lesson.id, videoFile?.absolutePath) {
        thumbState = EncryptedThumbnailExtractor.loadOrExtract(
            context = context,
            courseId = courseId,
            lessonId = lesson.id,
            videoFile = videoFile,
            isEncrypted = lesson.isEncrypted,
            fallbackDurationLabel = lesson.durationLabel
        )
    }

    val durationText = thumbState?.durationLabel?.takeIf { it.isNotBlank() } ?: lesson.durationLabel
    val hasEn = !lesson.effectiveEnSubtitle.isNullOrBlank()
    val hasFa = !lesson.effectiveFaSubtitle.isNullOrBlank()
    val lessonBadge = remember(lesson.order) {
        String.format(Locale.US, "Lesson %02d", lesson.order)
    }

    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .testTag("course_lesson_row_${lesson.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top 16:9 Thumbnail Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color(0xFF131822))
            ) {
                Crossfade(
                    targetState = thumbState,
                    animationSpec = tween(durationMillis = 320),
                    label = "lesson_thumbnail_fade"
                ) { loaded ->
                    val bitmap = loaded?.bitmap
                    when {
                        loaded == null -> {
                            ThumbnailShimmerPlaceholder(modifier = Modifier.fillMaxSize())
                        }
                        bitmap != null -> {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Preview for ${lesson.title}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            ThumbnailFallbackBackdrop(modifier = Modifier.fillMaxSize())
                        }
                    }
                }

                // Subtle bottom dark scrim for legible duration pill & depth
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 4.2f)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.62f)
                                )
                            )
                        )
                )

                // Top-left "Lesson 01" pill
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = lessonBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // Top-right watched checkmark badge (48.dp touch target)
                IconButton(
                    onClick = onToggleWatched,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .testTag("course_lesson_watched_${lesson.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                if (isWatched) Color.Black.copy(alpha = 0.72f)
                                else Color.Black.copy(alpha = 0.44f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (isWatched) successFg.copy(alpha = 0.85f)
                                else Color.White.copy(alpha = 0.35f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isWatched) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                            contentDescription = if (isWatched) "Completed — tap to mark unwatched" else "Mark as watched",
                            tint = if (isWatched) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Center translucent Play overlay
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.78f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play ${lesson.title}",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                // Bottom-right duration pill
                if (durationText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.76f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .testTag("course_lesson_duration_${lesson.id}")
                    ) {
                        Text(
                            text = durationText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Bottom Info Area
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = lesson.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (!lesson.persianTitle.isNullOrBlank()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = lesson.persianTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (hasEn || hasFa) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasEn) {
                            LessonCardCaptionChip("CC EN")
                        }
                        if (hasFa) {
                            LessonCardCaptionChip("CC فارسی")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonCardCaptionChip(label: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun ThumbnailShimmerPlaceholder(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "thumb_shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_shift"
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF1A2230),
            Color(0xFF283347),
            Color(0xFF1A2230)
        ),
        start = Offset(shift - 300f, 0f),
        end = Offset(shift, 220f)
    )
    Box(modifier = modifier.background(brush))
}

@Composable
private fun ThumbnailFallbackBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF1B2433),
                    Color(0xFF0F172A)
                )
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.VideoLibrary,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.14f),
            modifier = Modifier
                .size(64.dp)
                .align(Alignment.BottomStart)
                .padding(14.dp)
        )
    }
}
