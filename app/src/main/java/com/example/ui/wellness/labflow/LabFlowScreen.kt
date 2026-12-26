package com.example.ui.wellness.labflow

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import kotlinx.coroutines.delay

private val LabFlowSurfaceDark = Color(0xFF0A121E)
private val LabFlowCardDark = Color(0xFF111B2B)
private val LabFlowBorderDark = Color(0xFF22334D)
private val LabFlowTextPrimary = Color(0xFFF8FAFC)
private val LabFlowTextMuted = Color(0xFF94A3B8)
private val LabFlowTealActive = Color(0xFF0F766E)
private val LabFlowEmerald = Color(0xFF10B981)
private val LabFlowErrorBg = Color(0xFF3F151A)
private val LabFlowErrorFg = Color(0xFFFCA5A5)
private val LabFlowWarnBg = Color(0xFF3B240E)
private val LabFlowWarnFg = Color(0xFFFCD34D)
private val LabFlowInspectBg = Color(0xFF0F293A)
private val LabFlowInspectBorder = Color(0xFF38BDF8)
private val LabFlowInspectFg = Color(0xFFBAE6FD)

private enum class StatusBannerMode {
    ERROR,
    INSPECT,
    MISSION
}

private data class LegendEntry(
    val color: Color,
    val label: String,
    val secondaryColor: Color? = null
)

@Composable
fun LabFlowScreen(
    viewModel: LabFlowViewModel,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val view = LocalView.current

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var showWinDialog by remember { mutableStateOf(false) }

    // Ensure white status bar icons over the dark LabFlow top bar and restore cleanly on exit
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        val previousLightStatus = controller?.isAppearanceLightStatusBars ?: true
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = previousLightStatus
        }
    }

    // Trigger celebration dialog cleanly right after the liquid flow finishes filling Target flask(s)
    LaunchedEffect(uiState.simulationResult, uiState.isFlowing) {
        val result = uiState.simulationResult
        if (result != null && result.isSolved && !uiState.isFlowing) {
            delay(260L)
            showWinDialog = true
        } else if (result == null) {
            showWinDialog = false
        }
    }

    val paletteTools = remember(uiState.mode, uiState.availablePieces) {
        if (uiState.mode == LabFlowMode.ARCHITECT) {
            listOf(
                LabFlowTool.PIPE,
                LabFlowTool.CORNER,
                LabFlowTool.T_SPLIT,
                LabFlowTool.BRIDGE,
                LabFlowTool.HEATER,
                LabFlowTool.CONDENSER,
                LabFlowTool.DECANTER,
                LabFlowTool.COLUMN,
                LabFlowTool.REACTOR,
                LabFlowTool.SOURCE,
                LabFlowTool.TARGET_RECEIVER,
                LabFlowTool.VAPOR_GATE,
                LabFlowTool.LIQUID_SEAL,
                LabFlowTool.OBSTACLE,
                LabFlowTool.ROTATE,
                LabFlowTool.ERASER
            )
        } else {
            buildList {
                uiState.availablePieces.forEach { piece ->
                    LabFlowTool.entries.firstOrNull { it.pieceType == piece }?.let(::add)
                }
                add(LabFlowTool.ERASER)
            }
        }
    }

    val legendEntries = remember(uiState.grid, uiState.availablePieces, uiState.requiresCondenser, uiState.mode) {
        buildDynamicLegendItems(uiState)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = LabFlowSurfaceDark
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(bottom = 6.dp)
            ) {
                // 1. Compact Single-Line Top App Bar
                LabFlowTopBar(
                    isHintEnabled = uiState.mode != LabFlowMode.ARCHITECT && !uiState.isFlowing,
                    soundEnabled = uiState.soundEnabled,
                    onBack = onBack,
                    onHint = { viewModel.applyHint() },
                    onToggleSound = { viewModel.toggleSound() },
                    onOpenAudioGuide = { showAudioGuideSheet = true },
                    onOpenScience = { showScienceSheet = true }
                )

                // 2. Slim Mode Switcher Row
                LabFlowModeBar(
                    selectedMode = uiState.mode,
                    onSelectMode = viewModel::switchMode,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                Spacer(Modifier.height(6.dp))

                // 3. Multi-Mode Mission / Inspector / Diagnostic Banner (full 2-line readability)
                LabFlowStatusStrip(
                    uiState = uiState,
                    onPrevLevel = {
                        if (uiState.levelNumber > 1) {
                            viewModel.loadCampaignLevel(uiState.levelNumber - 1)
                        }
                    },
                    onNextLevel = {
                        if (uiState.levelNumber < LabFlowLevels.campaignLevels.size) {
                            viewModel.loadCampaignLevel(uiState.levelNumber + 1)
                        }
                    },
                    onSelectArchitectSize = viewModel::setArchitectGridSize,
                    onDismissInspection = viewModel::dismissFixtureInspection,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                // 4. Centered Square Apparatus Board (maximizes without clipping controls)
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val boardSize = minOf(maxWidth, maxHeight)
                    LabFlowBoardCanvas(
                        grid = uiState.grid,
                        simulationResult = uiState.simulationResult,
                        lastHintedCell = uiState.lastHintedCell,
                        onTileTapped = viewModel::onTileTapped,
                        onTileLongPressed = viewModel::onTileLongPressed,
                        boardResetKey = "${uiState.mode}-${uiState.levelNumber}-${uiState.levelTitle}-${uiState.architectGridSize}",
                        modifier = Modifier.size(boardSize)
                    )
                }

                // 5. Horizontally Scrollable Glassware Palette with Edge Fade & Count Badges
                LabFlowPaletteBar(
                    tools = paletteTools,
                    uiState = uiState,
                    onSelectTool = viewModel::selectTool,
                    onClear = viewModel::clearBench,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                Spacer(Modifier.height(6.dp))

                // 6. Bottom Primary Action Bar + Dynamic Level-Aware Fluid/Phase Legend
                LabFlowBottomActions(
                    isFlowing = uiState.isFlowing,
                    hasSimulation = uiState.simulationResult != null,
                    onStartFlow = viewModel::runFlow,
                    onDrain = viewModel::drainFlow,
                    onReset = viewModel::clearBench,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                LabFlowMiniLegend(
                    entries = legendEntries,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 5.dp, start = 12.dp, end = 12.dp)
                )
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Glassware synthesis puzzle & fluid flow challenge",
            title = "Audio Guide — LabFlow",
            accentColor = LabFlowEmerald,
            onDismiss = { showAudioGuideSheet = false },
            extraContent = { LabFlowHowToPlayContent() }
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind LabFlow",
            accentColor = LabFlowEmerald,
            sections = labFlowScienceSections(),
            onDismiss = { showScienceSheet = false }
        )
    }

    if (showWinDialog && uiState.simulationResult?.isSolved == true) {
        LabFlowCelebrationDialog(
            uiState = uiState,
            onPrimaryAction = {
                showWinDialog = false
                when (uiState.mode) {
                    LabFlowMode.CAMPAIGN -> {
                        if (uiState.levelNumber < LabFlowLevels.campaignLevels.size) {
                            viewModel.loadNextCampaignLevel()
                        } else {
                            viewModel.loadCampaignLevel(1)
                        }
                    }
                    LabFlowMode.RUSH -> viewModel.loadNextRushPuzzle()
                    LabFlowMode.DAILY, LabFlowMode.ARCHITECT -> viewModel.clearBench()
                }
            },
            onDismiss = { showWinDialog = false }
        )
    }

    if (uiState.mode == LabFlowMode.RUSH && uiState.rushFinished) {
        LabFlowRushFinishedDialog(
            uiState = uiState,
            onPlayAgain = { viewModel.startRushMode() },
            onSwitchToCampaign = { viewModel.switchMode(LabFlowMode.CAMPAIGN) }
        )
    }
}

@Composable
private fun LabFlowTopBar(
    isHintEnabled: Boolean,
    soundEnabled: Boolean,
    onBack: () -> Unit,
    onHint: () -> Unit,
    onToggleSound: () -> Unit,
    onOpenAudioGuide: () -> Unit,
    onOpenScience: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("lab_flow_back_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = LabFlowTextPrimary
            )
        }

        Text(
            text = "LabFlow",
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            ),
            color = LabFlowTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp)
                .testTag("lab_flow_title")
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onHint,
                enabled = isHintEnabled,
                modifier = Modifier.testTag("lab_flow_hint_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lightbulb,
                    contentDescription = "Hint",
                    tint = if (isHintEnabled) LabFlowPalette.HintGold else LabFlowTextMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(21.dp)
                )
            }

            IconButton(
                onClick = onToggleSound,
                modifier = Modifier.testTag("lab_flow_sound_btn")
            ) {
                Icon(
                    imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = if (soundEnabled) "Mute sound effects" else "Enable sound effects",
                    tint = if (soundEnabled) LabFlowTextPrimary else LabFlowTextMuted,
                    modifier = Modifier.size(21.dp)
                )
            }

            IconButton(
                onClick = onOpenAudioGuide,
                modifier = Modifier.testTag("lab_flow_audio_guide_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = "Audio Guide and How to Play",
                    tint = LabFlowTextPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }

            IconButton(
                onClick = onOpenScience,
                modifier = Modifier.testTag("lab_flow_science_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = "Science Behind LabFlow",
                    tint = LabFlowTextPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun LabFlowModeBar(
    selectedMode: LabFlowMode,
    onSelectMode: (LabFlowMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LabFlowCardDark)
            .border(1.dp, LabFlowBorderDark, RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LabFlowMode.entries.forEach { mode ->
            val isSelected = mode == selectedMode
            val label = when (mode) {
                LabFlowMode.CAMPAIGN -> "Campaign"
                LabFlowMode.DAILY -> "Daily"
                LabFlowMode.RUSH -> "Rush"
                LabFlowMode.ARCHITECT -> "Architect"
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isSelected) LabFlowTealActive else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelectMode(mode) }
                    .testTag("lab_flow_mode_${mode.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isSelected) Color.White else LabFlowTextMuted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LabFlowStatusStrip(
    uiState: LabFlowUiState,
    onPrevLevel: () -> Unit,
    onNextLevel: () -> Unit,
    onSelectArchitectSize: (Int) -> Unit,
    onDismissInspection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sim = uiState.simulationResult
    val hasFlowError = sim != null && !sim.isSolved && !uiState.isFlowing
    val bannerMode = when {
        hasFlowError -> StatusBannerMode.ERROR
        uiState.inspectedFixtureInfo != null -> StatusBannerMode.INSPECT
        else -> StatusBannerMode.MISSION
    }

    AnimatedContent(
        targetState = bannerMode,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "lab_flow_status_strip",
        modifier = modifier.fillMaxWidth()
    ) { mode ->
        when (mode) {
            StatusBannerMode.ERROR -> {
                val safeSim = sim ?: return@AnimatedContent
                val isCritical = safeSim.leaks.isNotEmpty() || safeSim.flowErrors.any {
                    it.kind == FlowErrorKind.VAPOR_GATE_BLOCKED_LIQUID ||
                        it.kind == FlowErrorKind.LIQUID_SEAL_BLOCKED_VAPOR ||
                        it.kind == FlowErrorKind.UNCONDENSED_VAPOR_AT_TARGET ||
                        it.kind == FlowErrorKind.REACTOR_NEEDS_TWO_REAGENTS ||
                        it.kind == FlowErrorKind.UNIT_PORT_MISMATCH
                }
                val errorText = safeSim.feedbackMessage
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isCritical) LabFlowErrorBg else LabFlowWarnBg)
                        .border(
                            width = 1.dp,
                            color = (if (isCritical) LabFlowPalette.LeakRed else LabFlowPalette.FluidRawAmber).copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("lab_flow_error_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = if (isCritical) LabFlowErrorFg else LabFlowWarnFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 16.sp
                        ),
                        color = if (isCritical) LabFlowErrorFg else LabFlowWarnFg,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            StatusBannerMode.INSPECT -> {
                val info = uiState.inspectedFixtureInfo.orEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(LabFlowInspectBg)
                        .border(1.dp, LabFlowInspectBorder.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                        .testTag("lab_flow_inspect_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = LabFlowInspectBorder,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = info,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 16.sp
                        ),
                        color = LabFlowInspectFg,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismissInspection,
                        modifier = Modifier.testTag("lab_flow_inspect_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss fixture details",
                            tint = LabFlowInspectFg,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            StatusBannerMode.MISSION -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(LabFlowCardDark)
                        .border(1.dp, LabFlowBorderDark, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    when (uiState.mode) {
                        LabFlowMode.CAMPAIGN -> {
                            val canPrev = uiState.levelNumber > 1
                            val canNext = uiState.levelNumber < LabFlowLevels.campaignLevels.size
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = onPrevLevel,
                                    enabled = canPrev,
                                    modifier = Modifier.testTag("lab_flow_prev_level_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ChevronLeft,
                                        contentDescription = "Previous Level",
                                        tint = if (canPrev) LabFlowTextPrimary else LabFlowTextMuted.copy(alpha = 0.35f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = "Level ${uiState.levelNumber}/${LabFlowLevels.campaignLevels.size}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LabFlowEmerald,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (uiState.levelNumber in uiState.completedLevels) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Level Completed",
                                        tint = LabFlowEmerald,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = "• ${uiState.levelTitle}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LabFlowTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onNextLevel,
                                    enabled = canNext,
                                    modifier = Modifier.testTag("lab_flow_next_level_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = "Next Level",
                                        tint = if (canNext) LabFlowTextPrimary else LabFlowTextMuted.copy(alpha = 0.35f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = uiState.levelSubtitle,
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 15.sp),
                                color = LabFlowTextMuted,
                                maxLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp)
                                    .testTag("lab_flow_mission_subtitle")
                            )
                        }

                        LabFlowMode.RUSH -> {
                            val timerUrgent = uiState.rushSecondsRemaining <= 15
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (timerUrgent) LabFlowErrorBg else Color(0xFF0E2A33)
                                ) {
                                    Text(
                                        text = "${uiState.rushSecondsRemaining}s",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (timerUrgent) LabFlowErrorFg else LabFlowPalette.CondenserJacket,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = "Score: ${uiState.rushScore}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LabFlowEmerald,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "Round ${uiState.levelNumber} • Streak ${uiState.rushStreak} • Best ${uiState.rushHighScore}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LabFlowTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = uiState.levelSubtitle,
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 15.sp),
                                color = LabFlowTextMuted,
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        LabFlowMode.DAILY -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (uiState.dailyCompletedToday) LabFlowEmerald.copy(alpha = 0.18f) else Color(0xFF1E293B)
                                ) {
                                    Text(
                                        text = if (uiState.dailyCompletedToday) "Solved ✓" else "Today",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (uiState.dailyCompletedToday) LabFlowEmerald else LabFlowPalette.FluidRawHighlight,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = uiState.levelTitle,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LabFlowTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (uiState.dailyStreak > 0) {
                                    Text(
                                        text = "${uiState.dailyStreak}d",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = LabFlowPalette.FluidRawAmber,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Text(
                                text = uiState.levelSubtitle,
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 15.sp),
                                color = LabFlowTextMuted,
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        LabFlowMode.ARCHITECT -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Architect Sandbox",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LabFlowEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(5, 6).forEach { dim ->
                                        val selected = uiState.architectGridSize == dim
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable(role = Role.Tab) { onSelectArchitectSize(dim) }
                                                .testTag("lab_flow_architect_size_$dim"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .height(26.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (selected) LabFlowTealActive else Color(0xFF1A283D))
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (selected) LabFlowEmerald else LabFlowBorderDark,
                                                        shape = RoundedCornerShape(8.dp)
                                                    )
                                                    .padding(horizontal = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${dim}×${dim}",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    ),
                                                    color = if (selected) Color.White else LabFlowTextMuted,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Text(
                                text = "Tap Source, Target or Reactor again (or long-press) to cycle chemistry • Rotate turns ports",
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 15.sp),
                                color = LabFlowTextMuted,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LabFlowPaletteBar(
    tools: List<LabFlowTool>,
    uiState: LabFlowUiState,
    onSelectTool: (LabFlowTool) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            LazyRow(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lab_flow_palette_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(tools, key = { it.name }) { tool ->
                    val isSelected = tool == uiState.selectedTool
                    val remaining = uiState.remainingCountFor(tool.pieceType)
                    val isDepleted = remaining != null && remaining <= 0
                    val chipLabel = when (tool) {
                        LabFlowTool.HEATER -> "Heat"
                        else -> tool.label
                    }
                    val chipIcon = iconForLabFlowTool(tool)

                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(38.dp)
                            .alpha(if (isDepleted) 0.45f else 1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                when {
                                    isSelected && !isDepleted -> LabFlowTealActive
                                    isSelected && isDepleted -> Color(0xFF1A293A)
                                    else -> LabFlowCardDark
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = when {
                                    isDepleted -> LabFlowBorderDark
                                    isSelected -> LabFlowEmerald
                                    else -> LabFlowBorderDark
                                },
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable(
                                enabled = !isDepleted,
                                role = Role.Button
                            ) { onSelectTool(tool) }
                            .padding(horizontal = 10.dp)
                            .testTag("lab_flow_tool_${tool.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = chipIcon,
                            contentDescription = null,
                            tint = if (isSelected && !isDepleted) Color.White else LabFlowTextMuted,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = chipLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected && !isDepleted) Color.White else LabFlowTextPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (remaining != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = when {
                                    isDepleted -> LabFlowErrorBg
                                    isSelected -> Color(0x33FFFFFF)
                                    else -> Color(0xFF1C2D42)
                                }
                            ) {
                                Text(
                                    text = "×$remaining",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    ),
                                    color = when {
                                        isDepleted -> LabFlowErrorFg
                                        isSelected -> Color.White
                                        else -> LabFlowPalette.FluidProductGlow
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                        .testTag("lab_flow_tool_count_${tool.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            if (listState.canScrollBackward) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(18.dp)
                        .height(42.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(LabFlowSurfaceDark, LabFlowSurfaceDark.copy(alpha = 0f))
                            )
                        )
                )
            }
            if (listState.canScrollForward) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(20.dp)
                        .height(42.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(LabFlowSurfaceDark.copy(alpha = 0f), LabFlowSurfaceDark)
                            )
                        )
                )
            }
        }

        // Pinned single-line Clear button with no vertical wrapping
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(LabFlowCardDark)
                .border(1.dp, LabFlowBorderDark, RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onClear)
                .padding(horizontal = 10.dp)
                .testTag("lab_flow_clear_btn"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Clear Bench",
                tint = LabFlowErrorFg,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Clear",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = LabFlowErrorFg,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun LabFlowBottomActions(
    isFlowing: Boolean,
    hasSimulation: Boolean,
    onStartFlow: () -> Unit,
    onDrain: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onStartFlow,
            enabled = !isFlowing,
            colors = ButtonDefaults.buttonColors(
                containerColor = LabFlowEmerald,
                contentColor = Color(0xFF03231D),
                disabledContainerColor = LabFlowEmerald.copy(alpha = 0.45f),
                disabledContentColor = Color(0xFF03231D)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1.35f)
                .height(48.dp)
                .testTag("lab_flow_run_btn")
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isFlowing) "Flowing..." else "Start Flow",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false
            )
        }

        OutlinedButton(
            onClick = if (hasSimulation) onDrain else onReset,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = LabFlowTextPrimary
            ),
            border = androidx.compose.foundation.BorderStroke(1.dp, LabFlowBorderDark),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag(if (hasSimulation) "lab_flow_drain_btn" else "lab_flow_reset_btn")
        ) {
            Icon(
                imageVector = if (hasSimulation) Icons.Default.WaterDrop else Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (hasSimulation) "Drain" else "Reset",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabFlowMiniLegend(
    entries: List<LegendEntry>,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.testTag("lab_flow_mini_legend"),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        entries.forEach { entry ->
            MiniLegendDot(
                color = entry.color,
                secondaryColor = entry.secondaryColor,
                label = entry.label
            )
        }
    }
}

@Composable
private fun MiniLegendDot(
    color: Color,
    secondaryColor: Color? = null,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (secondaryColor != null) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(listOf(color, secondaryColor))
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LabFlowTextMuted,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun buildDynamicLegendItems(uiState: LabFlowUiState): List<LegendEntry> {
    val allTiles = uiState.grid.flatten()
    val sourceFluids = allTiles.filter { it.type == PieceType.SOURCE }.map { it.emittedFluid }.toSet()
    val targetSpecs = allTiles.filter { it.type == PieceType.TARGET }.map { it.requiredFluid to it.requiredPhase }.toSet()
    val hasHeater = PieceType.HEATER in uiState.availablePieces || allTiles.any { it.type == PieceType.HEATER }
    val hasCondenser = PieceType.CONDENSER in uiState.availablePieces || allTiles.any { it.type == PieceType.CONDENSER }
    val hasDecanter = PieceType.DECANTER in uiState.availablePieces || allTiles.any { it.type == PieceType.DECANTER }
    val hasColumn = PieceType.FRACTIONATING_COLUMN in uiState.availablePieces || allTiles.any { it.type == PieceType.FRACTIONATING_COLUMN }
    val hasReactor = PieceType.REACTOR in uiState.availablePieces || allTiles.any { it.type == PieceType.REACTOR }
    val hasVaporGate = allTiles.any { it.type == PieceType.VAPOR_GATE }
    val hasLiquidSeal = allTiles.any { it.type == PieceType.LIQUID_SEAL }

    val items = ArrayList<LegendEntry>()

    if (FluidState.RAW_SOLVENT in sourceFluids || targetSpecs.any { it.first == FluidState.RAW_SOLVENT }) {
        items.add(LegendEntry(LabFlowPalette.FluidRawAmber, "Solvent (Liq/Vap)"))
    }
    if (FluidState.RAW_REACTANT in sourceFluids || targetSpecs.any { it.first == FluidState.RAW_REACTANT }) {
        items.add(LegendEntry(LabFlowPalette.FluidRawAmber, "Raw (Liq)"))
    }
    if (FluidState.REAGENT_A in sourceFluids) {
        items.add(LegendEntry(LabFlowPalette.ReagentABlue, "Reagent A (Liq)"))
    }
    if (FluidState.REAGENT_B in sourceFluids) {
        items.add(LegendEntry(LabFlowPalette.ReagentBRose, "Reagent B (Liq)"))
    }
    if (hasHeater && (uiState.requiresCondenser || hasCondenser || hasVaporGate) && FluidState.RAW_REACTANT in sourceFluids) {
        items.add(LegendEntry(LabFlowPalette.FluidHeatedOrange, "Heated (Vapor ~)"))
    } else if (hasHeater && FluidState.RAW_REACTANT in sourceFluids) {
        items.add(LegendEntry(LabFlowPalette.FluidHeatedOrange, "Heated (Liq)"))
    }
    if ((hasCondenser && FluidState.RAW_REACTANT in sourceFluids) || targetSpecs.any { it.first == FluidState.PRODUCT }) {
        items.add(LegendEntry(LabFlowPalette.FluidProductEmerald, "Product (Liq)"))
    }

    if (FluidState.IMMISCIBLE_MIX in sourceFluids || uiState.reactorOutputFluid == FluidState.IMMISCIBLE_MIX) {
        items.add(LegendEntry(LabFlowPalette.OrganicGreen, "Mix (2-Phase)", LabFlowPalette.AqueousCyan))
    }
    if (hasDecanter || targetSpecs.any { it.first == FluidState.ORGANIC_LAYER }) {
        items.add(LegendEntry(LabFlowPalette.OrganicGreen, "Organic (Liq)"))
    }
    if (hasDecanter || targetSpecs.any { it.first == FluidState.AQUEOUS_LAYER }) {
        items.add(LegendEntry(LabFlowPalette.AqueousCyan, "Aqueous (Liq)"))
    }

    if (FluidState.BINARY_DISTILL_MIX in sourceFluids) {
        items.add(LegendEntry(LabFlowPalette.VolatileSky, "Distill Mix", LabFlowPalette.HeavyGold))
    }
    if (hasColumn || targetSpecs.any { it.first == FluidState.VOLATILE_FRACTION }) {
        val volatileLabel = if (hasCondenser || targetSpecs.any { it.first == FluidState.VOLATILE_FRACTION && it.second == FlowPhase.LIQUID }) {
            "Volatile (Vapor→Liq)"
        } else {
            "Volatile (Vapor ~)"
        }
        items.add(LegendEntry(LabFlowPalette.VolatileSky, volatileLabel))
    }
    if (hasColumn || targetSpecs.any { it.first == FluidState.HEAVY_FRACTION }) {
        items.add(LegendEntry(LabFlowPalette.HeavyGold, "Heavy (Liq)"))
    }

    if (targetSpecs.any { it.first == FluidState.SYNTHESIS_PRODUCT } ||
        (hasReactor && uiState.reactorOutputFluid == FluidState.SYNTHESIS_PRODUCT)
    ) {
        items.add(LegendEntry(LabFlowPalette.SynthesisViolet, "Synth Product (Liq)"))
    }

    if (hasVaporGate && !hasHeater && !hasColumn) {
        items.add(LegendEntry(LabFlowPalette.VaporMembraneCyan, "Vapor Gate (~)"))
    }
    if (hasLiquidSeal && !hasCondenser && !hasReactor) {
        items.add(LegendEntry(LabFlowPalette.LiquidTrapBlue, "Liquid Trap"))
    }

    if (items.isEmpty()) {
        items.add(LegendEntry(LabFlowPalette.FluidRawAmber, "Raw (Liq)"))
        items.add(LegendEntry(LabFlowPalette.FluidProductEmerald, "Product (Liq)"))
    }

    return items.distinctBy { it.label }
}

private fun iconForLabFlowTool(tool: LabFlowTool): ImageVector = when (tool) {
    LabFlowTool.HEATER -> Icons.Outlined.LocalFireDepartment
    LabFlowTool.CONDENSER -> Icons.Outlined.AcUnit
    LabFlowTool.DECANTER -> Icons.Outlined.FilterAlt
    LabFlowTool.COLUMN -> Icons.Outlined.Layers
    LabFlowTool.REACTOR -> Icons.Outlined.Hub
    LabFlowTool.VAPOR_GATE -> Icons.Outlined.Air
    LabFlowTool.LIQUID_SEAL -> Icons.Outlined.WaterDrop
    LabFlowTool.T_SPLIT -> Icons.AutoMirrored.Outlined.CallSplit
    LabFlowTool.BRIDGE -> Icons.AutoMirrored.Outlined.CompareArrows
    LabFlowTool.SOURCE -> Icons.Outlined.Science
    LabFlowTool.TARGET_RECEIVER -> Icons.Outlined.Flag
    LabFlowTool.ROTATE -> Icons.AutoMirrored.Outlined.RotateRight
    LabFlowTool.ERASER -> Icons.Outlined.AutoFixHigh
    LabFlowTool.OBSTACLE -> Icons.Outlined.Block
    else -> Icons.Outlined.Science
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
