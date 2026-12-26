package com.example.ui.calculators.periodictable

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Shared periodic table layout constants (single source of truth for viewport fit calculations)
private val TABLE_CELL_SIZE = 64.dp
private val TABLE_GROUP_HEADER_HEIGHT = 40.dp
private val TABLE_PERIOD_HEADER_WIDTH = 48.dp
private val TABLE_SPACING = 4.dp
private val TABLE_CONTENT_PADDING = 16.dp
private const val TABLE_TOTAL_COLUMNS = 18
private const val TABLE_TOTAL_ROWS = 10 // Rows 0..6 = Periods 1..7, Row 7 = spacer, Row 8 = La-Lu, Row 9 = Ac-Lr
private val TABLE_GRID_WIDTH_DP =
    TABLE_PERIOD_HEADER_WIDTH + TABLE_SPACING +
        (TABLE_CELL_SIZE * TABLE_TOTAL_COLUMNS) +
        (TABLE_SPACING * (TABLE_TOTAL_COLUMNS - 1))
private val TABLE_GRID_HEIGHT_DP =
    TABLE_GROUP_HEADER_HEIGHT + TABLE_SPACING +
        (TABLE_CELL_SIZE * TABLE_TOTAL_ROWS) +
        (TABLE_SPACING * (TABLE_TOTAL_ROWS - 1))
private val TABLE_TOTAL_WIDTH_DP = TABLE_GRID_WIDTH_DP + (TABLE_CONTENT_PADDING * 2)
private val TABLE_TOTAL_HEIGHT_DP = TABLE_GRID_HEIGHT_DP + (TABLE_CONTENT_PADDING * 2)

private fun computeCenteredPan(
    scale: Float,
    vpW: Float,
    vpH: Float,
    contentW: Float,
    contentH: Float
): Offset {
    val scaledW = contentW * scale
    val scaledH = contentH * scale
    return Offset(
        x = (vpW - scaledW) / 2f,
        y = (vpH - scaledH) / 2f
    )
}

private fun clampTablePan(
    pan: Offset,
    scale: Float,
    vpW: Float,
    vpH: Float,
    contentW: Float,
    contentH: Float
): Offset {
    val scaledW = contentW * scale
    val scaledH = contentH * scale
    val marginX = minOf(vpW * 0.15f, 48f)
    val marginY = minOf(vpH * 0.15f, 48f)
    val clampedX = if (scaledW <= vpW) {
        val slack = (vpW - scaledW) / 2f
        pan.x.coerceIn(0f, slack * 2f)
    } else {
        pan.x.coerceIn(vpW - scaledW - marginX, marginX)
    }
    val clampedY = if (scaledH <= vpH) {
        val slack = (vpH - scaledH) / 2f
        pan.y.coerceIn(0f, slack * 2f)
    } else {
        pan.y.coerceIn(vpH - scaledH - marginY, marginY)
    }
    return Offset(clampedX, clampedY)
}

private val GROUP_IUPAC_LABELS = mapOf(
    1 to "IA",
    2 to "IIA",
    3 to "IIIB",
    4 to "IVB",
    5 to "VB",
    6 to "VIB",
    7 to "VIIB",
    8 to "VIIIB",
    9 to "VIIIB",
    10 to "VIIIB",
    11 to "IB",
    12 to "IIB",
    13 to "IIIA",
    14 to "IVA",
    15 to "VA",
    16 to "VIA",
    17 to "VIIA",
    18 to "VIIIA"
)

private val FAMOUS_MOLECULE_PRESETS = listOf(
    "O" to "Water",
    "[Na+][Cl-]" to "Salt",
    "C(C1C(C(C(O1)O)O)O)O" to "Glucose",
    "CN1C=NC2=C1C(=O)N(C(=O)N2C)C" to "Caffeine",
    "CC(=O)OC1=CC=CC=C1C(=O)O" to "Aspirin"
)

private val TWO_LETTER_ELEMENTS = setOf(
    "He", "Li", "Be", "Ne", "Na", "Mg", "Al", "Si", "Cl", "Ar",
    "Ca", "Sc", "Ti", "Cr", "Mn", "Fe", "Co", "Ni", "Cu", "Zn",
    "Ga", "Ge", "As", "Se", "Br", "Kr", "Rb", "Sr", "Zr", "Nb",
    "Mo", "Tc", "Ru", "Rh", "Pd", "Ag", "Cd", "In", "Sn", "Sb",
    "Te", "Xe", "Cs", "Ba", "La", "Ce", "Pr", "Nd", "Pm", "Sm",
    "Eu", "Gd", "Tb", "Dy", "Ho", "Er", "Tm", "Yb", "Lu", "Hf",
    "Ta", "Re", "Os", "Ir", "Pt", "Au", "Hg", "Tl", "Pb", "Bi",
    "Po", "At", "Rn", "Fr", "Ra", "Ac", "Th", "Pa", "Np", "Pu",
    "Am", "Cm", "Bk", "Cf", "Es", "Fm", "Md", "No", "Lr", "Rf",
    "Db", "Sg", "Bh", "Hs", "Mt", "Ds", "Rg", "Cn", "Nh", "Fl",
    "Mc", "Lv", "Ts", "Og"
)

/**
 * Appends an element symbol to the active SMILES sequence string.
 */
fun appendElementToFormula(currentFormula: String, symbol: String): String {
    return "${currentFormula.trim()}$symbol"
}

/**
 * Parses a SMILES string character-by-character into an ordered list of structural
 * and atomic tokens (handling 2-letter elements like Na, Cl, branches '(' and ')',
 * double/triple bonds '=' and '#', ring closures '1'-'9', and ionic tokens '+', '-', '[', ']').
 */
fun parseFormulaToSequence(smiles: String): List<String> {
    if (smiles.isBlank()) return emptyList()
    val tokens = mutableListOf<String>()
    var i = 0
    val input = smiles.trim()

    while (i < input.length) {
        val ch = input[i]
        when {
            ch.isUpperCase() -> {
                if (i + 1 < input.length && input[i + 1].isLowerCase()) {
                    val candidate = "${ch}${input[i + 1]}"
                    if (candidate in TWO_LETTER_ELEMENTS) {
                        tokens.add(candidate)
                        i += 2
                        continue
                    }
                }
                tokens.add(ch.toString())
                i++
            }
            ch.isLowerCase() -> {
                // Support lowercase aromatic SMILES atoms (e.g. c, n, o, s, p, b)
                tokens.add(ch.uppercaseChar().toString())
                i++
            }
            ch == '(' || ch == ')' || ch == '=' || ch == '#' ||
                ch == '+' || ch == '-' || ch == '[' || ch == ']' -> {
                tokens.add(ch.toString())
                i++
            }
            ch in '1'..'9' -> {
                tokens.add(ch.toString())
                i++
            }
            else -> {
                i++
            }
        }
    }
    return tokens
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodicTableScreen(
    viewModel: PeriodicTableViewModel,
    onBack: () -> Unit
) {
    val elements by viewModel.elements.collectAsStateWithLifecycle()
    val selectedElement by viewModel.selectedElement.collectAsStateWithLifecycle()
    var showBottomSheet by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // 1. Viewport State Variables for Pinch-to-Zoom and Panning
    var tableScale by remember { mutableFloatStateOf(1f) }
    var tablePan by remember { mutableStateOf(Offset.Zero) }
    var fitToScreenScale by remember { mutableFloatStateOf(0.28f) }
    var minScale by remember { mutableFloatStateOf(0.15f) }
    val maxScale = 2.8f
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    var hasInitializedFit by remember { mutableStateOf(false) }

    val contentWidthPx = with(density) { TABLE_TOTAL_WIDTH_DP.toPx() }
    val contentHeightPx = with(density) { TABLE_TOTAL_HEIGHT_DP.toPx() }

    val resetScaleAnim = remember { Animatable(1f) }
    val resetPanXAnim = remember { Animatable(0f) }
    val resetPanYAnim = remember { Animatable(0f) }

    val animateFitToScreen: () -> Unit = {
        if (viewportWidthPx > 0f && viewportHeightPx > 0f) {
            val targetScale = fitToScreenScale
            val targetPan = computeCenteredPan(
                scale = targetScale,
                vpW = viewportWidthPx,
                vpH = viewportHeightPx,
                contentW = contentWidthPx,
                contentH = contentHeightPx
            )
            scope.launch {
                val startScale = tableScale
                val startPan = tablePan
                resetScaleAnim.snapTo(startScale)
                resetPanXAnim.snapTo(startPan.x)
                resetPanYAnim.snapTo(startPan.y)
                val tweenSpec = tween<Float>(durationMillis = 280, easing = FastOutSlowInEasing)
                launch {
                    resetScaleAnim.animateTo(targetScale, tweenSpec) {
                        tableScale = value
                    }
                }
                launch {
                    resetPanXAnim.animateTo(targetPan.x, tweenSpec) {
                        tablePan = Offset(value, tablePan.y)
                    }
                }
                launch {
                    resetPanYAnim.animateTo(targetPan.y, tweenSpec) {
                        tablePan = Offset(tablePan.x, value)
                    }
                }
            }
        }
    }

    // 2. Music Mode State & Polyphonic Audio Engine
    var isMusicModeActive by remember { mutableStateOf(false) }
    var selectedInstrument by remember { mutableStateOf(ElementInstrument.PIANO) }
    var selectedScale by remember { mutableStateOf(MusicalScale.PENTATONIC) }
    var formulaInput by remember { mutableStateOf("O") }
    var isPlayingSequence by remember { mutableStateOf(false) }
    var playbackGeneration by remember { mutableIntStateOf(0) }
    var activePlayingElementAtomicNumber by remember { mutableStateOf<Int?>(null) }
    var lastPlayedNoteInfo by remember { mutableStateOf<String?>(null) }
    val notePulseMap = remember { mutableStateMapOf<Int, Long>() }

    val recordedTaps = remember { mutableStateListOf<RecordedElementTap>() }
    var lastTapWallClockMs by remember { mutableStateOf<Long?>(null) }
    var suppressSilenceOnCancel by remember { mutableStateOf(false) }

    val polySynth = remember { PolyphonicElementSynth() }
    DisposableEffect(isMusicModeActive) {
        if (isMusicModeActive) {
            polySynth.start()
        } else {
            polySynth.stopAndRelease()
        }
        onDispose {
            polySynth.stopAndRelease()
        }
    }

    val latestInstrument by rememberUpdatedState(selectedInstrument)
    val latestScale by rememberUpdatedState(selectedScale)

    // Element / SMILES Sequencer coroutine driven by `isPlayingSequence`
    LaunchedEffect(isPlayingSequence, isMusicModeActive, playbackGeneration) {
        if (isPlayingSequence && isMusicModeActive) {
            val elementBySymbol = elements.associateBy { it.symbol }
            val tapsToPlay = recordedTaps.toList()
            var completedNaturally = false

            try {
                if (tapsToPlay.isNotEmpty()) {
                    // Play back manually tapped elements with their exact pitches & natural tap rhythm
                    var tapIndex = 0
                    while (tapIndex < tapsToPlay.size && isPlayingSequence && isMusicModeActive) {
                        val tap = tapsToPlay[tapIndex]
                        val instrument = latestInstrument
                        val currentScale = latestScale
                        val element = elementBySymbol[tap.symbol]
                        val playbackMidi = resolveRecordedTapMidi(
                            tap = tap,
                            currentScale = currentScale,
                            element = element
                        )

                        if (element != null) {
                            activePlayingElementAtomicNumber = element.atomicNumber
                            notePulseMap[element.atomicNumber] = System.nanoTime()
                        } else {
                            activePlayingElementAtomicNumber = null
                        }
                        lastPlayedNoteInfo = ElementPitchMapper.getMidiNoteSummary(
                            symbol = tap.symbol,
                            midi = playbackMidi,
                            instrument = instrument
                        )

                        // Clean solo notes (no auto-generated chords or forced cadence)
                        polySynth.triggerMidiNote(
                            midi = playbackMidi,
                            instrument = instrument,
                            velocity = 0.88f,
                            sustainMs = 1100L
                        )

                        val waitMs = if (tapIndex < tapsToPlay.lastIndex) {
                            tapsToPlay[tapIndex + 1].gapBeforeMs.coerceIn(140L, 1100L)
                        } else {
                            450L
                        }
                        delay(waitMs)
                        tapIndex++
                    }
                    completedNaturally = tapIndex >= tapsToPlay.size && isPlayingSequence && isMusicModeActive
                } else {
                    var activeScale = latestScale
                    var score = SmilesMusicComposer.compose(
                        smiles = formulaInput,
                        scale = activeScale,
                        elementBySymbol = elementBySymbol
                    )

                    if (score.isEmpty()) {
                        lastPlayedNoteInfo = "No valid SMILES tokens found in \"$formulaInput\""
                        isPlayingSequence = false
                        activePlayingElementAtomicNumber = null
                        return@LaunchedEffect
                    }

                    var eventIndex = 0
                    while (eventIndex < score.size && isPlayingSequence && isMusicModeActive) {
                        // Apply scale changes live during playback
                        val desiredScale = latestScale
                        if (desiredScale != activeScale) {
                            activeScale = desiredScale
                            val recomposed = SmilesMusicComposer.compose(
                                smiles = formulaInput,
                                scale = activeScale,
                                elementBySymbol = elementBySymbol
                            )
                            if (recomposed.isNotEmpty()) {
                                score = recomposed
                                if (eventIndex >= score.size) break
                            }
                        }

                        val event = score[eventIndex]
                        val instrument = latestInstrument

                        if (event.isRest) {
                            activePlayingElementAtomicNumber = null
                            lastPlayedNoteInfo = "♪ ${event.label.ifBlank { "Breath" }} • ${instrument.label}"
                            delay(event.durationMs)
                            eventIndex++
                            continue
                        }

                        // Sync Periodic Table highlight pulse & status header with melody atom
                        val element = event.elementSymbol?.let { elementBySymbol[it] }
                        if (element != null) {
                            activePlayingElementAtomicNumber = element.atomicNumber
                            notePulseMap[element.atomicNumber] = System.nanoTime()
                            val leadMidi = event.melodyNotes.firstOrNull()
                            if (leadMidi != null) {
                                lastPlayedNoteInfo = ElementPitchMapper.getMidiNoteSummary(
                                    symbol = element.symbol,
                                    midi = leadMidi,
                                    instrument = instrument,
                                    tag = event.label
                                )
                            }
                        } else {
                            activePlayingElementAtomicNumber = null
                            val leadMidi = event.melodyNotes.firstOrNull()
                            if (leadMidi != null && event.label.isNotBlank()) {
                                lastPlayedNoteInfo =
                                    "♪ ${event.label} • ${ElementPitchMapper.getMidiNoteName(leadMidi)} • ${instrument.label}"
                            }
                        }

                        // Trigger soft bass root at beat onset
                        val accompSustain = maxOf(event.sustainMs, 900L)
                        for (bassMidi in event.accompanimentNotes) {
                            polySynth.triggerMidiNote(
                                midi = bassMidi,
                                instrument = instrument,
                                velocity = event.accompanimentVelocity,
                                sustainMs = accompSustain
                            )
                        }

                        // Preserve exact melodyNotes ordering (e.g. root -> 5th -> 3rd on final tonic chord)
                        // and apply gentle roll/arpeggio spread on both Piano and Guitar when specified
                        val shouldRoll = event.strumSpreadMs > 0L && event.melodyNotes.size > 1
                        var spentMs = 0L

                        if (shouldRoll) {
                            val perVoiceDelayMs = event.strumSpreadMs.coerceIn(15L, 55L)
                            for ((voiceIdx, melMidi) in event.melodyNotes.withIndex()) {
                                polySynth.triggerMidiNote(
                                    midi = melMidi,
                                    instrument = instrument,
                                    velocity = event.velocity,
                                    sustainMs = event.sustainMs
                                )
                                if (voiceIdx < event.melodyNotes.lastIndex &&
                                    spentMs + perVoiceDelayMs < event.durationMs
                                ) {
                                    delay(perVoiceDelayMs)
                                    spentMs += perVoiceDelayMs
                                }
                            }
                        } else {
                            for (melMidi in event.melodyNotes) {
                                polySynth.triggerMidiNote(
                                    midi = melMidi,
                                    instrument = instrument,
                                    velocity = event.velocity,
                                    sustainMs = event.sustainMs
                                )
                            }
                        }

                        val remainingMs = (event.durationMs - spentMs).coerceAtLeast(16L)
                        delay(remainingMs)
                        eventIndex++
                    }
                    completedNaturally = eventIndex >= score.size && isPlayingSequence && isMusicModeActive
                }
            } finally {
                if (!completedNaturally && !suppressSilenceOnCancel) {
                    polySynth.silenceAll()
                }
                suppressSilenceOnCancel = false
                activePlayingElementAtomicNumber = null
                if (completedNaturally) {
                    isPlayingSequence = false
                }
            }
        } else if (!isPlayingSequence) {
            activePlayingElementAtomicNumber = null
        }
    }

    val centeredFitPan = remember(fitToScreenScale, viewportWidthPx, viewportHeightPx, contentWidthPx, contentHeightPx) {
        if (viewportWidthPx > 0f && viewportHeightPx > 0f) {
            computeCenteredPan(fitToScreenScale, viewportWidthPx, viewportHeightPx, contentWidthPx, contentHeightPx)
        } else {
            Offset.Zero
        }
    }
    val isAtFitView = abs(tableScale - fitToScreenScale) < 0.01f &&
        (tablePan - centeredFitPan).getDistance() < 6f

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Periodic Table",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("periodic_table_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.padding(end = 2.dp)
                        ) {
                            Text(
                                text = "${(tableScale * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Periodic Table
                            },
                            modifier = Modifier.testTag("periodic_table_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Periodic Table
                            },
                            modifier = Modifier.testTag("periodic_table_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind Periodic Table"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isAtFitView && hasInitializedFit) {
                    SmallFloatingActionButton(
                        onClick = animateFitToScreen,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("periodic_table_floating_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomOutMap,
                            contentDescription = "Fit Entire Table to Screen"
                        )
                    }
                }

                FloatingActionButton(
                    onClick = {
                        isMusicModeActive = !isMusicModeActive
                        if (!isMusicModeActive) {
                            isPlayingSequence = false
                            activePlayingElementAtomicNumber = null
                            lastPlayedNoteInfo = null
                            notePulseMap.clear()
                            recordedTaps.clear()
                            lastTapWallClockMs = null
                        }
                    },
                    containerColor = if (isMusicModeActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = if (isMusicModeActive) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.testTag("musical_synth_fab")
                ) {
                    Icon(
                        imageVector = if (isMusicModeActive) Icons.Default.MusicNote else Icons.Default.MusicOff,
                        contentDescription = if (isMusicModeActive) {
                            "Disable Musical Synth Mode"
                        } else {
                            "Enable Musical Synth Mode"
                        }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // 1. Two-Way SMILES Chemical Structure Sequencer & Player Bar
            AnimatedVisibility(
                visible = isMusicModeActive,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                FormulaSequencerBar(
                    formulaInput = formulaInput,
                    onFormulaChange = { newFormula ->
                        recordedTaps.clear()
                        lastTapWallClockMs = null
                        formulaInput = newFormula
                        if (isPlayingSequence) {
                            isPlayingSequence = false
                        }
                    },
                    isPlayingSequence = isPlayingSequence,
                    onTogglePlayStop = {
                        if (isPlayingSequence) {
                            isPlayingSequence = false
                            activePlayingElementAtomicNumber = null
                            polySynth.silenceAll()
                        } else if (recordedTaps.isNotEmpty() || formulaInput.isNotBlank()) {
                            playbackGeneration++
                            isPlayingSequence = true
                        }
                    },
                    onClearFormula = {
                        isPlayingSequence = false
                        activePlayingElementAtomicNumber = null
                        polySynth.silenceAll()
                        recordedTaps.clear()
                        lastTapWallClockMs = null
                        formulaInput = ""
                        lastPlayedNoteInfo = "SMILES cleared — type SMILES, paste from MolSketch, or tap elements"
                    },
                    onBackspaceFormula = {
                        if (isPlayingSequence) {
                            isPlayingSequence = false
                            activePlayingElementAtomicNumber = null
                            polySynth.silenceAll()
                        }
                        val removedTap = if (recordedTaps.isNotEmpty()) {
                            recordedTaps.removeAt(recordedTaps.lastIndex)
                        } else {
                            null
                        }
                        if (recordedTaps.isEmpty()) {
                            lastTapWallClockMs = null
                        }
                        formulaInput = removeLastElementFromFormula(formulaInput, removedTap?.symbol)
                        if (formulaInput.isEmpty()) {
                            lastPlayedNoteInfo = "SMILES cleared — type SMILES, paste from MolSketch, or tap elements"
                        }
                    },
                    onSelectPreset = { presetFormula ->
                        recordedTaps.clear()
                        lastTapWallClockMs = null
                        formulaInput = presetFormula
                        playbackGeneration++
                        isPlayingSequence = true
                    },
                    lastPlayedNoteInfo = lastPlayedNoteInfo
                )
            }

            // 2. Interactive Pinch-to-Zoom & Panning Periodic Table Viewport
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .testTag("periodic_table_viewport")
            ) {
                val vpW = constraints.maxWidth.toFloat()
                val vpH = constraints.maxHeight.toFloat()
                val horizontalMarginPx = with(density) { 16.dp.toPx() }

                val computedFitScale = if (vpW > 0f && vpH > 0f && contentWidthPx > 0f && contentHeightPx > 0f) {
                    val sx = ((vpW - horizontalMarginPx) / contentWidthPx).coerceAtLeast(0.10f)
                    val sy = ((vpH - horizontalMarginPx) / contentHeightPx).coerceAtLeast(0.10f)
                    minOf(sx, sy).coerceIn(0.15f, 1.5f)
                } else {
                    0.28f
                }
                val computedMinScale = minOf(0.15f, computedFitScale * 0.9f)

                LaunchedEffect(vpW, vpH, computedFitScale, computedMinScale) {
                    val wasAtFit = hasInitializedFit && abs(tableScale - fitToScreenScale) < 0.015f
                    viewportWidthPx = vpW
                    viewportHeightPx = vpH
                    fitToScreenScale = computedFitScale
                    minScale = computedMinScale
                    if (vpW > 0f && vpH > 0f) {
                        if (!hasInitializedFit || wasAtFit) {
                            tableScale = computedFitScale
                            tablePan = computeCenteredPan(
                                scale = computedFitScale,
                                vpW = vpW,
                                vpH = vpH,
                                contentW = contentWidthPx,
                                contentH = contentHeightPx
                            )
                            hasInitializedFit = true
                        } else {
                            tableScale = tableScale.coerceIn(computedMinScale, maxScale)
                            tablePan = clampTablePan(
                                pan = tablePan,
                                scale = tableScale,
                                vpW = vpW,
                                vpH = vpH,
                                contentW = contentWidthPx,
                                contentH = contentHeightPx
                            )
                        }
                    }
                }

                val latestMinScale by rememberUpdatedState(minScale)
                val latestVpW by rememberUpdatedState(vpW)
                val latestVpH by rememberUpdatedState(vpH)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(contentWidthPx, contentHeightPx) {
                            detectTransformGestures { centroid, panChange, zoom, _ ->
                                val oldScale = tableScale
                                val newScale = (oldScale * zoom).coerceIn(latestMinScale, maxScale)
                                val effectiveZoom = if (oldScale > 0f) newScale / oldScale else 1f
                                val rawPan = if (effectiveZoom != 1f) {
                                    (tablePan - centroid) * effectiveZoom + centroid + panChange
                                } else {
                                    tablePan + panChange
                                }
                                tableScale = newScale
                                tablePan = clampTablePan(
                                    pan = rawPan,
                                    scale = newScale,
                                    vpW = latestVpW,
                                    vpH = latestVpH,
                                    contentW = contentWidthPx,
                                    contentH = contentHeightPx
                                )
                            }
                        }
                ) {
                    PeriodicTableGrid(
                        elements = elements,
                        tableScale = tableScale,
                        tablePan = tablePan,
                        activePlayingElementAtomicNumber = if (isMusicModeActive) activePlayingElementAtomicNumber else null,
                        notePulseMap = if (isMusicModeActive) notePulseMap else emptyMap(),
                        onElementClick = { element ->
                            if (isMusicModeActive) {
                                if (isPlayingSequence) {
                                    suppressSilenceOnCancel = true
                                    isPlayingSequence = false
                                }
                                val nowMs = android.os.SystemClock.elapsedRealtime()
                                val gapBeforeMs = clampRecordedTapGapMs(
                                    elapsedMs = lastTapWallClockMs?.let { nowMs - it } ?: 0L,
                                    hasPreviousTap = recordedTaps.isNotEmpty()
                                )
                                lastTapWallClockMs = nowMs

                                val tapMidi = ElementPitchMapper.getMidiNote(element, selectedScale)
                                val tapFreqHz = ElementPitchMapper.midiToFrequencyHz(tapMidi).toFloat()
                                recordedTaps.add(
                                    RecordedElementTap(
                                        symbol = element.symbol,
                                        midiNote = tapMidi,
                                        frequencyHz = tapFreqHz,
                                        gapBeforeMs = gapBeforeMs,
                                        recordedScale = selectedScale
                                    )
                                )

                                formulaInput = appendElementToFormula(formulaInput, element.symbol)
                                notePulseMap[element.atomicNumber] = System.nanoTime()
                                lastPlayedNoteInfo = ElementPitchMapper.getMidiNoteSummary(
                                    symbol = element.symbol,
                                    midi = tapMidi,
                                    instrument = selectedInstrument
                                )
                                polySynth.triggerMidiNote(
                                    midi = tapMidi,
                                    instrument = selectedInstrument,
                                    velocity = if (selectedInstrument == ElementInstrument.GUITAR) 0.94f else 0.92f
                                )
                            } else {
                                viewModel.selectElement(element)
                                showBottomSheet = true
                            }
                        }
                    )
                }

                // Compact floating Instrument & Scale selector pill bar (shown only in Music Mode)
                androidx.compose.animation.AnimatedVisibility(
                    visible = isMusicModeActive,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 12.dp, end = 12.dp, bottom = 84.dp)
                ) {
                    ElementMusicControlPill(
                        selectedInstrument = selectedInstrument,
                        selectedScale = selectedScale,
                        onInstrumentSelected = { selectedInstrument = it },
                        onToggleScale = {
                            selectedScale = if (selectedScale == MusicalScale.PENTATONIC) {
                                MusicalScale.MAJOR
                            } else {
                                MusicalScale.PENTATONIC
                            }
                        }
                    )
                }
            }
        }

        if (showBottomSheet && selectedElement != null) {
            ModalBottomSheet(
                onDismissRequest = { showBottomSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                ElementDetailSheet(
                    element = selectedElement!!,
                    instrument = selectedInstrument,
                    scale = selectedScale
                )
            }
        }
    }
}

@Composable
private fun ElementMusicControlPill(
    selectedInstrument: ElementInstrument,
    selectedScale: MusicalScale,
    onInstrumentSelected: (ElementInstrument) -> Unit,
    onToggleScale: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shadowElevation = 6.dp,
        tonalElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.testTag("music_instrument_scale_pill")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ElementInstrument.entries.forEach { instrument ->
                val isSelected = selectedInstrument == instrument
                val icon = if (instrument == ElementInstrument.PIANO) {
                    Icons.Default.MusicNote
                } else {
                    Icons.Default.GraphicEq
                }
                Surface(
                    onClick = { onInstrumentSelected(instrument) },
                    shape = RoundedCornerShape(22.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("instrument_pill_${instrument.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = instrument.label,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = instrument.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(24.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            Surface(
                onClick = onToggleScale,
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("scale_toggle_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = selectedScale.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun FormulaSequencerBar(
    formulaInput: String,
    onFormulaChange: (String) -> Unit,
    isPlayingSequence: Boolean,
    onTogglePlayStop: () -> Unit,
    onClearFormula: () -> Unit,
    onBackspaceFormula: () -> Unit,
    onSelectPreset: (String) -> Unit,
    lastPlayedNoteInfo: String?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("formula_sequencer_bar"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Status Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = lastPlayedNoteInfo
                            ?: "SMILES Structural Sequencer — Type SMILES, select a preset, or press Play",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Formula Input + Play/Stop + Backspace Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = formulaInput,
                    onValueChange = onFormulaChange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("formula_sequencer_input"),
                    placeholder = {
                        Text(
                            text = "Type SMILES (e.g. C=CC, O) or paste from MolSketch...",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        if (formulaInput.isNotEmpty()) {
                            IconButton(
                                onClick = onClearFormula,
                                modifier = Modifier.testTag("formula_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear SMILES"
                                )
                            }
                        }
                    }
                )

                // Play / Stop Button
                FilledIconButton(
                    onClick = onTogglePlayStop,
                    enabled = formulaInput.isNotBlank() || isPlayingSequence,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isPlayingSequence) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (isPlayingSequence) {
                            MaterialTheme.colorScheme.onError
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("formula_play_stop_button")
                ) {
                    Icon(
                        imageVector = if (isPlayingSequence) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (isPlayingSequence) "Stop Sequence" else "Play SMILES Sequence"
                    )
                }

                // Backspace Button (pops last tapped element / token)
                FilledTonalIconButton(
                    onClick = onBackspaceFormula,
                    enabled = formulaInput.isNotEmpty(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("formula_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Backspace SMILES"
                    )
                }
            }

            // Quick-Preset Chips for Famous SMILES Molecules
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FAMOUS_MOLECULE_PRESETS.forEach { (smiles, label) ->
                    val isSelected = formulaInput.trim() == smiles
                    AssistChip(
                        onClick = { onSelectPreset(smiles) },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            labelColor = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        ),
                        modifier = Modifier.testTag("preset_chip_$label")
                    )
                }
            }
        }
    }
}

@Composable
fun PeriodicTableGrid(
    elements: List<Element>,
    onElementClick: (Element) -> Unit,
    tableScale: Float = 1f,
    tablePan: Offset = Offset.Zero,
    activePlayingElementAtomicNumber: Int? = null,
    notePulseMap: Map<Int, Long> = emptyMap()
) {
    val cellSize = TABLE_CELL_SIZE
    val groupHeaderHeight = TABLE_GROUP_HEADER_HEIGHT
    val periodHeaderWidth = TABLE_PERIOD_HEADER_WIDTH
    val spacing = TABLE_SPACING

    val gridWidth = TABLE_GRID_WIDTH_DP
    val gridHeight = TABLE_GRID_HEIGHT_DP

    Box(
        modifier = Modifier
            .fillMaxSize()
            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
            .graphicsLayer(
                scaleX = tableScale,
                scaleY = tableScale,
                translationX = tablePan.x,
                translationY = tablePan.y,
                transformOrigin = TransformOrigin(0f, 0f)
            )
            .padding(TABLE_CONTENT_PADDING)
    ) {
        Box(
            modifier = Modifier
                .width(gridWidth)
                .height(gridHeight)
        ) {
            // Top-Left Corner Legend Cell (Period \ Group)
            Box(
                modifier = Modifier
                    .size(width = periodHeaderWidth, height = groupHeaderHeight)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        RoundedCornerShape(6.dp)
                    )
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(6.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "P \\ G",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            // Top Header Row: Groups 1 through 18 with IUPAC names
            for (group in 1..18) {
                val colIndex = group - 1
                val xOffset = periodHeaderWidth + spacing + ((cellSize + spacing) * colIndex)
                val iupac = GROUP_IUPAC_LABELS[group].orEmpty()

                Box(
                    modifier = Modifier
                        .offset(x = xOffset, y = 0.dp)
                        .size(width = cellSize, height = groupHeaderHeight)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                            RoundedCornerShape(6.dp)
                        )
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(6.dp)
                        )
                        .testTag("group_header_$group"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = group.toString(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 13.sp
                        )
                        if (iupac.isNotEmpty()) {
                            Text(
                                text = iupac,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                lineHeight = 10.sp
                            )
                        }
                    }
                }
            }

            // Left Header Column: Periods 1 through 7
            for (period in 1..7) {
                val rowIndex = period - 1
                val yOffset = groupHeaderHeight + spacing + ((cellSize + spacing) * rowIndex)

                Box(
                    modifier = Modifier
                        .offset(x = 0.dp, y = yOffset)
                        .size(width = periodHeaderWidth, height = cellSize)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                            RoundedCornerShape(6.dp)
                        )
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(6.dp)
                        )
                        .testTag("period_header_$period"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = period.toString(),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Left Header Labels for Lanthanides (Row 8: La-Lu) and Actinides (Row 9: Ac-Lr)
            val fBlockHeaders = listOf(
                8 to "La-Lu",
                9 to "Ac-Lr"
            )
            fBlockHeaders.forEach { (rowIndex, label) ->
                val yOffset = groupHeaderHeight + spacing + ((cellSize + spacing) * rowIndex)
                Box(
                    modifier = Modifier
                        .offset(x = 0.dp, y = yOffset)
                        .size(width = periodHeaderWidth, height = cellSize)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                            RoundedCornerShape(6.dp)
                        )
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(6.dp)
                        )
                        .testTag("period_header_$label"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Element Cells
            elements.forEach { element ->
                val col = element.group - 1
                val row = when (element.category) {
                    "Lanthanide" -> 8
                    "Actinide" -> 9
                    else -> element.period - 1
                }

                val actualCol = if (element.category == "Lanthanide" || element.category == "Actinide") {
                    when (element.atomicNumber) {
                        in 57..71 -> element.atomicNumber - 57 + 2
                        in 89..103 -> element.atomicNumber - 89 + 2
                        else -> col
                    }
                } else {
                    col
                }

                if (actualCol >= 0) {
                    val xOffset = periodHeaderWidth + spacing + ((cellSize + spacing) * actualCol)
                    val yOffset = groupHeaderHeight + spacing + ((cellSize + spacing) * row)

                    Box(
                        modifier = Modifier.offset(x = xOffset, y = yOffset)
                    ) {
                        ElementCell(
                            element = element,
                            size = cellSize,
                            isHighlighted = activePlayingElementAtomicNumber == element.atomicNumber,
                            pulseTimestamp = notePulseMap[element.atomicNumber] ?: 0L,
                            onClick = { onElementClick(element) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ElementCell(
    element: Element,
    size: Dp,
    isHighlighted: Boolean = false,
    pulseTimestamp: Long = 0L,
    onClick: () -> Unit
) {
    val baseColor = getCategoryColor(element.category)
    var isPulsing by remember(element.atomicNumber) { mutableStateOf(false) }

    LaunchedEffect(pulseTimestamp) {
        if (pulseTimestamp > 0L) {
            isPulsing = true
            delay(360L)
            isPulsing = false
        }
    }

    val activeVisual = isHighlighted || isPulsing
    val animatedBgColor by animateColorAsState(
        targetValue = if (activeVisual) MaterialTheme.colorScheme.primary else baseColor,
        animationSpec = tween(durationMillis = if (activeVisual) 90 else 280),
        label = "element_bg_color"
    )
    val animatedScale by animateFloatAsState(
        targetValue = if (activeVisual) 1.12f else 1.0f,
        animationSpec = tween(durationMillis = if (activeVisual) 90 else 280),
        label = "element_scale"
    )
    val contentColor = if (activeVisual) MaterialTheme.colorScheme.onPrimary else Color.Black
    val secondaryContentColor = if (activeVisual) {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
    } else {
        Color.Black.copy(alpha = 0.7f)
    }
    val borderColor = if (activeVisual) {
        MaterialTheme.colorScheme.tertiary
    } else {
        Color.Black.copy(alpha = 0.1f)
    }
    val borderWidth = if (activeVisual) 3.dp else 1.dp

    Box(
        modifier = Modifier
            .size(size)
            .scale(animatedScale)
            .shadow(if (activeVisual) 10.dp else 0.dp, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .background(animatedBgColor, RoundedCornerShape(6.dp))
            .border(borderWidth, borderColor, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
            .testTag("element_cell_${element.symbol}"),
    ) {
        Text(
            text = element.atomicNumber.toString(),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart),
            color = secondaryContentColor
        )

        Text(
            text = element.symbol,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center),
            color = contentColor
        )

        Text(
            text = element.atomicMass.toString(),
            fontSize = 9.sp,
            modifier = Modifier.align(Alignment.BottomCenter),
            color = secondaryContentColor
        )
    }
}

fun getCategoryColor(category: String): Color {
    return when (category) {
        "Nonmetal" -> Color(0xFFA0E6FF)
        "Alkali Metal" -> Color(0xFFFF9999)
        "Alkaline Earth Metal" -> Color(0xFFFFDAB9)
        "Transition Metal" -> Color(0xFFFFC0C0)
        "Post-Transition Metal" -> Color(0xFFCCCCCC)
        "Metalloid" -> Color(0xFFCCCC99)
        "Halogen" -> Color(0xFFFFFF99)
        "Noble Gas" -> Color(0xFFE6E6FA)
        "Lanthanide" -> Color(0xFFFFB3E6)
        "Actinide" -> Color(0xFFFF99CC)
        else -> Color(0xFFE0E0E0)
    }
}

@Composable
fun ElementDetailSheet(
    element: Element,
    instrument: ElementInstrument = ElementInstrument.PIANO,
    scale: MusicalScale = MusicalScale.PENTATONIC
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
            .padding(bottom = 24.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(getCategoryColor(element.category), RoundedCornerShape(12.dp))
                    .border(1.dp, Color.Black.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = element.symbol,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black
                )
            }
            Spacer(modifier = Modifier.width(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = element.name,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = element.category,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Harmonic Note: ${ElementPitchMapper.getNoteName(element, scale)} (${String.format(Locale.US, "%.1f", ElementPitchMapper.getFrequencyHz(element, scale))} Hz)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            FilledTonalIconButton(
                onClick = { ElementPreviewPlayer.playOneShot(element, instrument, scale) },
                modifier = Modifier.testTag("play_element_sound_button")
            ) {
                Icon(
                    imageVector = Icons.Default.VolumeUp,
                    contentDescription = "Play Element Harmonic Tone"
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        HorizontalDivider()

        Spacer(modifier = Modifier.height(16.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            DetailItem("Atomic Number", element.atomicNumber.toString(), Modifier.weight(1f))
            DetailItem("Atomic Mass", "${element.atomicMass} u", Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            DetailItem("Group / Period", "${element.group} / ${element.period}", Modifier.weight(1f))
            DetailItem("Electron Config", element.electronConfiguration, Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Applications",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Text(
            text = element.applications,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun DetailItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}
