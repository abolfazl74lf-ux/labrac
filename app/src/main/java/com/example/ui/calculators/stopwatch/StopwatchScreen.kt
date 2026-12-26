package com.example.ui.calculators.stopwatch

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopwatchScreen(
    viewModel: StopwatchViewModel,
    onBack: () -> Unit
) {
    val isRunning by viewModel.isRunning.collectAsStateWithLifecycle()
    val globalTickState = viewModel.globalTick.collectAsStateWithLifecycle()
    val subTimers by viewModel.subTimers.collectAsStateWithLifecycle()
    val laps by viewModel.laps.collectAsStateWithLifecycle()
    val mainElapsedTime by viewModel.mainElapsedTime.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf(StopwatchTab.LAPS) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Multi-Step Lab Stopwatch",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            val reportText = viewModel.generateStopwatchReport(mainElapsedTime, subTimers, laps)
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Lab Stopwatch - Sample Timing Report")
                                putExtra(Intent.EXTRA_TEXT, reportText)
                            }
                            val chooser = Intent.createChooser(sendIntent, "Export Stopwatch Report")
                            context.startActivity(chooser)
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share Timer Report")
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Multi-Step Lab Stopwatch
                            },
                            modifier = Modifier.testTag("stopwatch_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Multi-Step Lab Stopwatch
                            },
                            modifier = Modifier.testTag("stopwatch_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind Multi-Step Lab Stopwatch"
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(20.dp))

            // Main Timer Display
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White)
                    .padding(vertical = 40.dp, horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                MainTimerDisplay(viewModel = viewModel)
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Controls: Play/Pause | Lap | + Timer | Stop/Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FloatingActionButton(
                    onClick = { if (isRunning) viewModel.pause() else viewModel.start() },
                    containerColor = PrimaryPurple,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("stopwatch_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isRunning) "Pause" else "Start"
                    )
                }

                FilledTonalButton(
                    onClick = {
                        viewModel.recordLap()
                        if (selectedTab != StopwatchTab.LAPS && subTimers.isEmpty()) {
                            selectedTab = StopwatchTab.LAPS
                        }
                    },
                    enabled = isRunning || mainElapsedTime > 0L,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("stopwatch_record_lap_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Lap",
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                FilledTonalButton(
                    onClick = {
                        viewModel.addConcurrentTimer()
                        if (selectedTab != StopwatchTab.CONCURRENT_TIMERS && laps.isEmpty()) {
                            selectedTab = StopwatchTab.CONCURRENT_TIMERS
                        }
                    },
                    enabled = isRunning && subTimers.size < 45,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("stopwatch_add_timer_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "+ Timer",
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedIconButton(
                    onClick = { viewModel.reset() },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("stopwatch_reset_button")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = "Reset", tint = TextDark)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Two-Tab Segmented Switcher: Laps | Concurrent Timers
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stopwatch_tab_switcher")
            ) {
                SegmentedButton(
                    selected = selectedTab == StopwatchTab.LAPS,
                    onClick = { selectedTab = StopwatchTab.LAPS },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        activeContentColor = PrimaryPurple
                    ),
                    label = {
                        Text(
                            text = "Laps (${laps.size})",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (selectedTab == StopwatchTab.LAPS) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier.testTag("stopwatch_tab_laps")
                )
                SegmentedButton(
                    selected = selectedTab == StopwatchTab.CONCURRENT_TIMERS,
                    onClick = { selectedTab = StopwatchTab.CONCURRENT_TIMERS },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        activeContentColor = PrimaryPurple
                    ),
                    label = {
                        Text(
                            text = "Concurrent (${subTimers.size}/45)",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (selectedTab == StopwatchTab.CONCURRENT_TIMERS) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier.testTag("stopwatch_tab_concurrent")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Active Tab Content
            when (selectedTab) {
                StopwatchTab.LAPS -> {
                    if (laps.isEmpty()) {
                        EmptyStopwatchTabCard(
                            message = "Tap Lap while running to record split times"
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(laps, key = { it.id }) { lap ->
                                LapRow(
                                    lap = lap,
                                    onLabelChange = { newLabel -> viewModel.updateLapLabel(lap.id, newLabel) },
                                    onRemove = { viewModel.removeLap(lap.id) }
                                )
                            }
                        }
                    }
                }
                StopwatchTab.CONCURRENT_TIMERS -> {
                    if (subTimers.isEmpty()) {
                        EmptyStopwatchTabCard(
                            message = "Tap + Timer while running to track independent samples"
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(subTimers, key = { it.id }) { subTimer ->
                                SubTimerRow(
                                    subTimer = subTimer,
                                    globalTickState = globalTickState,
                                    formatTimeSeconds = ::formatConcurrentTimerSeconds,
                                    onNameChange = { newName -> viewModel.updateSubTimerName(subTimer.id, newName) },
                                    onToggle = { viewModel.toggleSubTimer(subTimer.id) },
                                    onRemove = { viewModel.removeSubTimer(subTimer.id) }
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
private fun EmptyStopwatchTabCard(message: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp)
        )
    }
}

@Composable
private fun LapRow(
    lap: StopwatchLap,
    onLabelChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stopwatch_lap_row_${lap.lapNumber}"),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "Lap ${lap.lapNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                OutlinedTextField(
                    value = lap.label,
                    onValueChange = onLabelChange,
                    placeholder = {
                        Text(
                            text = "Note (optional)",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 12.sp, color = TextDark),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = PrimaryPurple.copy(alpha = 0.45f),
                        unfocusedContainerColor = BackgroundLight,
                        focusedContainerColor = BackgroundLight
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "+${formatMainStopwatchTime(lap.lapSplitTimeMs)}",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    color = PrimaryPurple
                )
                Text(
                    text = formatMainStopwatchTime(lap.totalElapsedTimeMs),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextDark.copy(alpha = 0.65f)
                )
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("delete_lap_${lap.lapNumber}")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Lap ${lap.lapNumber}",
                    tint = Color.Red.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
fun MainTimerDisplay(viewModel: StopwatchViewModel) {
    val mainElapsedTime by viewModel.mainElapsedTime.collectAsStateWithLifecycle()
    Text(
        text = formatMainStopwatchTime(mainElapsedTime),
        fontSize = 64.sp,
        fontWeight = FontWeight.Light,
        fontFamily = FontFamily.Monospace,
        color = PrimaryPurple,
        textAlign = TextAlign.Center
    )
}

fun formatMainStopwatchTime(millis: Long): String {
    val totalSeconds = millis / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatConcurrentTimerSeconds(seconds: Long): String {
    val minutes = seconds / 60
    val remainingSeconds = seconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, remainingSeconds)
}

@Composable
fun SubTimerRow(
    subTimer: SubTimer,
    globalTickState: State<Long>,
    formatTimeSeconds: (Long) -> String,
    onNameChange: (String) -> Unit,
    onToggle: () -> Unit,
    onRemove: () -> Unit
) {
    val elapsedSeconds by remember(subTimer) {
        derivedStateOf {
            val currentTick = globalTickState.value
            val totalMillis = subTimer.accumulatedTime + if (subTimer.isRunning) {
                (currentTick - subTimer.lastStartTime).coerceAtLeast(0L)
            } else {
                0L
            }
            totalMillis / 1000
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = subTimer.name,
                onValueChange = onNameChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = PrimaryPurple.copy(alpha = 0.5f),
                    unfocusedContainerColor = BackgroundLight,
                    focusedContainerColor = BackgroundLight
                ),
                shape = RoundedCornerShape(8.dp)
            )

            Spacer(modifier = Modifier.width(16.dp))

            Text(
                text = formatTimeSeconds(elapsedSeconds),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = PrimaryPurple
            )

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(onClick = onToggle) {
                Icon(
                    imageVector = if (subTimer.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (subTimer.isRunning) "Pause" else "Resume",
                    tint = PrimaryPurple
                )
            }

            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = Color.Red.copy(alpha = 0.8f)
                )
            }
        }
    }
}
