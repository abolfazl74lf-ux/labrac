package com.example.ui.wellness.labflow

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class LabFlowMode(val label: String) {
    CAMPAIGN("Campaign"),
    DAILY("Daily"),
    RUSH("Rush 60s"),
    ARCHITECT("Architect")
}

enum class LabFlowTool(val label: String, val pieceType: PieceType? = null) {
    PIPE("Pipe", PieceType.STRAIGHT),
    CORNER("Corner", PieceType.CORNER),
    T_SPLIT("T-Split", PieceType.T_SPLIT),
    BRIDGE("Bridge", PieceType.CROSS_BRIDGE),
    HEATER("Heater", PieceType.HEATER),
    CONDENSER("Condenser", PieceType.CONDENSER),
    DECANTER("Decanter", PieceType.DECANTER),
    COLUMN("Column", PieceType.FRACTIONATING_COLUMN),
    REACTOR("Reactor", PieceType.REACTOR),
    ERASER("Eraser", null),
    ROTATE("Rotate", null),
    // Architect-only placement tools
    SOURCE("Source", PieceType.SOURCE),
    TARGET_RECEIVER("Target", PieceType.TARGET),
    VAPOR_GATE("Vapor Gate", PieceType.VAPOR_GATE),
    LIQUID_SEAL("Liq Trap", PieceType.LIQUID_SEAL),
    OBSTACLE("Obstacle", PieceType.BLOCKED)
}

data class LabFlowUiState(
    val mode: LabFlowMode = LabFlowMode.CAMPAIGN,
    val levelNumber: Int = 1,
    val levelTitle: String = "First Transfer",
    val levelSubtitle: String = "Route raw solvent cleanly with zero leaks",
    val requiresCondenser: Boolean = false,
    val parMoves: Int = 6,
    val grid: List<List<Tile>> = emptyList(),
    val availablePieces: List<PieceType> = listOf(PieceType.STRAIGHT, PieceType.CORNER),
    val pieceLimits: Map<PieceType, Int> = emptyMap(),
    val selectedTool: LabFlowTool = LabFlowTool.PIPE,
    val moveCount: Int = 0,
    val hintsUsed: Int = 0,
    val lastHintedCell: Pair<Int, Int>? = null,
    val inspectedFixtureInfo: String? = null,
    val reactorOutputFluid: FluidState = FluidState.SYNTHESIS_PRODUCT,
    val chemistryTakeaway: String = "",
    val architectGridSize: Int = 5,
    val isFlowing: Boolean = false,
    val flowAnimationStep: Int = 0,
    val maxAnimationStep: Int = 0,
    val simulationResult: FlowSimulationResult? = null,
    val statusMessage: String = "Select glassware below and tap bench cells to route flow.",
    val soundEnabled: Boolean = true,
    // Persistent Progress
    val highestUnlockedLevel: Int = 1,
    val completedLevels: Set<Int> = emptySet(),
    val dailyCompletedToday: Boolean = false,
    val dailyStreak: Int = 0,
    // Rush Mode
    val rushSecondsRemaining: Int = 60,
    val rushScore: Int = 0,
    val rushStreak: Int = 0,
    val rushHighScore: Int = 0,
    val rushFinished: Boolean = false,
    val lastSolvedPoints: Int = 0,
    val lastBonusSeconds: Int = 0
) {
    /** Remaining placeable count for limited equipment; null means unlimited. */
    fun remainingCountFor(pieceType: PieceType?): Int? {
        if (pieceType == null) return null
        val limit = pieceLimits[pieceType] ?: return null
        val placed = grid.sumOf { row ->
            row.count { !it.isFixed && it.type == pieceType }
        }
        return (limit - placed).coerceAtLeast(0)
    }

    /** 1-3 star efficiency rating based on Par moves and hints used. */
    fun earnedStars(): Int {
        if (parMoves <= 0) return 3
        if (hintsUsed == 0 && moveCount <= parMoves) return 3
        val twoStarCeiling = (parMoves * 1.5f).toInt().coerceAtLeast(parMoves + 4)
        if (hintsUsed <= 1 && moveCount <= twoStarCeiling) return 2
        return 1
    }
}

class LabFlowViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val audio = LabFlowAudioSynthesizer()

    private val _uiState = MutableStateFlow(LabFlowUiState())
    val uiState: StateFlow<LabFlowUiState> = _uiState.asStateFlow()

    private var currentSolutionGrid: List<List<Tile>>? = null
    private var flowAnimationJob: Job? = null
    private var rushTimerJob: Job? = null

    init {
        val sound = prefs.getBoolean(KEY_SOUND_ENABLED, true)
        val unlocked = prefs.getInt(KEY_HIGHEST_UNLOCKED, 1).coerceIn(1, LabFlowLevels.campaignLevels.size)
        val completed = prefs.getStringSet(KEY_COMPLETED_LEVELS, emptySet())
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            ?: emptySet()
        val rushBest = prefs.getInt(KEY_RUSH_HIGH_SCORE, 0)
        val today = LocalDate.now().toString()
        val lastDaily = prefs.getString(KEY_LAST_DAILY_DATE, "") ?: ""
        val streak = computeActiveStreak(
            savedStreak = prefs.getInt(KEY_DAILY_STREAK, 0),
            lastDate = lastDaily,
            today = today
        )

        _uiState.update {
            it.copy(
                soundEnabled = sound,
                highestUnlockedLevel = unlocked,
                completedLevels = completed,
                dailyCompletedToday = (lastDaily == today),
                dailyStreak = streak,
                rushHighScore = rushBest
            )
        }
        loadCampaignLevel(1)
    }

    // =========================================================================
    // Mode & Level Switching
    // =========================================================================

    fun switchMode(mode: LabFlowMode) {
        stopBackgroundJobs()
        when (mode) {
            LabFlowMode.CAMPAIGN -> loadCampaignLevel(_uiState.value.levelNumber)
            LabFlowMode.DAILY -> loadDailyChallenge()
            LabFlowMode.RUSH -> startRushMode()
            LabFlowMode.ARCHITECT -> loadArchitectMode()
        }
    }

    fun loadCampaignLevel(levelNumber: Int) {
        stopBackgroundJobs()
        val clamped = levelNumber.coerceIn(1, LabFlowLevels.campaignLevels.size)
        val level = LabFlowLevels.getCampaignLevel(clamped)
        currentSolutionGrid = level.solutionGrid
        _uiState.update {
            it.copy(
                mode = LabFlowMode.CAMPAIGN,
                levelNumber = level.levelNumber,
                levelTitle = level.title,
                levelSubtitle = level.subtitle,
                requiresCondenser = level.requiresCondenser,
                parMoves = level.parMoves,
                grid = level.initialGrid,
                availablePieces = level.availablePieces,
                pieceLimits = level.pieceLimits,
                selectedTool = defaultToolForPieces(level.availablePieces),
                moveCount = 0,
                hintsUsed = 0,
                lastHintedCell = null,
                inspectedFixtureInfo = null,
                reactorOutputFluid = level.reactorOutputFluid,
                chemistryTakeaway = level.chemistryTakeaway,
                isFlowing = false,
                flowAnimationStep = 0,
                maxAnimationStep = 0,
                simulationResult = null,
                statusMessage = "Build a leak-free glassware route to the target flask.",
                rushFinished = false,
                lastSolvedPoints = 0
            )
        }
    }

    fun loadNextCampaignLevel() {
        val next = (_uiState.value.levelNumber + 1).coerceAtMost(LabFlowLevels.campaignLevels.size)
        loadCampaignLevel(next)
    }

    fun loadDailyChallenge(date: LocalDate = LocalDate.now()) {
        stopBackgroundJobs()
        val level = LabFlowLevels.generateDailyLevel(date)
        currentSolutionGrid = level.solutionGrid
        _uiState.update {
            it.copy(
                mode = LabFlowMode.DAILY,
                levelNumber = 0,
                levelTitle = level.title,
                levelSubtitle = level.subtitle,
                requiresCondenser = level.requiresCondenser,
                parMoves = level.parMoves,
                grid = level.initialGrid,
                availablePieces = level.availablePieces,
                pieceLimits = level.pieceLimits,
                selectedTool = defaultToolForPieces(level.availablePieces),
                moveCount = 0,
                hintsUsed = 0,
                lastHintedCell = null,
                inspectedFixtureInfo = null,
                reactorOutputFluid = level.reactorOutputFluid,
                chemistryTakeaway = level.chemistryTakeaway.ifBlank {
                    "Phase separation, selective barriers, and condensation deliver pure liquid with zero leaks."
                },
                isFlowing = false,
                flowAnimationStep = 0,
                maxAnimationStep = 0,
                simulationResult = null,
                statusMessage = "Solve today's seeded chemistry puzzle!",
                rushFinished = false,
                lastSolvedPoints = 0,
                lastBonusSeconds = 0
            )
        }
    }

    fun startRushMode(seedOffset: Long = System.nanoTime()) {
        stopBackgroundJobs()
        val firstLevel = LabFlowLevels.generateRushLevel(round = 1, streak = 0, seedOffset = seedOffset)
        currentSolutionGrid = firstLevel.solutionGrid
        _uiState.update {
            it.copy(
                mode = LabFlowMode.RUSH,
                levelNumber = 1,
                levelTitle = firstLevel.title,
                levelSubtitle = firstLevel.subtitle,
                requiresCondenser = firstLevel.requiresCondenser,
                parMoves = firstLevel.parMoves,
                grid = firstLevel.initialGrid,
                availablePieces = firstLevel.availablePieces,
                pieceLimits = firstLevel.pieceLimits,
                selectedTool = defaultToolForPieces(firstLevel.availablePieces),
                moveCount = 0,
                hintsUsed = 0,
                lastHintedCell = null,
                inspectedFixtureInfo = null,
                reactorOutputFluid = firstLevel.reactorOutputFluid,
                chemistryTakeaway = firstLevel.chemistryTakeaway.ifBlank {
                    "Rapid routing keeps the bench leak-free under pressure!"
                },
                isFlowing = false,
                flowAnimationStep = 0,
                maxAnimationStep = 0,
                simulationResult = null,
                rushSecondsRemaining = 60,
                rushScore = 0,
                rushStreak = 0,
                rushFinished = false,
                lastSolvedPoints = 0,
                lastBonusSeconds = 0,
                statusMessage = "60s Rush started — clean solves earn bonus time!"
            )
        }

        startRushCountdown()
    }

    private fun startRushCountdown() {
        rushTimerJob?.cancel()
        rushTimerJob = viewModelScope.launch {
            while (_uiState.value.rushSecondsRemaining > 0 && _uiState.value.mode == LabFlowMode.RUSH) {
                delay(1000L)
                val nextSec = _uiState.value.rushSecondsRemaining - 1
                if (nextSec <= 0) {
                    val finalScore = _uiState.value.rushScore
                    val best = maxOf(_uiState.value.rushHighScore, finalScore)
                    prefs.edit().putInt(KEY_RUSH_HIGH_SCORE, best).apply()
                    _uiState.update {
                        it.copy(
                            rushSecondsRemaining = 0,
                            rushFinished = true,
                            rushHighScore = best,
                            statusMessage = "Time's up! Final Rush score: $finalScore"
                        )
                    }
                    break
                } else {
                    _uiState.update { it.copy(rushSecondsRemaining = nextSec) }
                }
            }
        }
    }

    fun loadArchitectMode() {
        stopBackgroundJobs()
        currentSolutionGrid = null
        val size = _uiState.value.architectGridSize.coerceIn(5, 6)
        val starter = LabFlowLevels.createArchitectStarterGrid(size)
        _uiState.update {
            it.copy(
                mode = LabFlowMode.ARCHITECT,
                levelNumber = 0,
                levelTitle = "Architect Bench",
                levelSubtitle = "Free-build ${size}×${size} apparatus sandbox with live flow testing",
                requiresCondenser = false,
                parMoves = 0,
                grid = starter,
                availablePieces = listOf(
                    PieceType.STRAIGHT,
                    PieceType.CORNER,
                    PieceType.T_SPLIT,
                    PieceType.CROSS_BRIDGE,
                    PieceType.HEATER,
                    PieceType.CONDENSER,
                    PieceType.DECANTER,
                    PieceType.FRACTIONATING_COLUMN,
                    PieceType.REACTOR
                ),
                pieceLimits = emptyMap(),
                selectedTool = LabFlowTool.PIPE,
                moveCount = 0,
                hintsUsed = 0,
                lastHintedCell = null,
                inspectedFixtureInfo = null,
                reactorOutputFluid = FluidState.SYNTHESIS_PRODUCT,
                chemistryTakeaway = "Custom sandbox apparatus verified leak-free!",
                architectGridSize = size,
                isFlowing = false,
                flowAnimationStep = 0,
                maxAnimationStep = 0,
                simulationResult = null,
                statusMessage = "Place sources, targets, barriers & glassware freely.",
                rushFinished = false,
                lastSolvedPoints = 0,
                lastBonusSeconds = 0
            )
        }
    }

    fun setArchitectGridSize(newSize: Int) {
        val state = _uiState.value
        val clamped = newSize.coerceIn(5, 6)
        if (state.mode != LabFlowMode.ARCHITECT || clamped == state.architectGridSize) return
        clearFlowStateInternal()

        val resized = List(clamped) { r ->
            List(clamped) { c ->
                val existing = state.grid.getOrNull(r)?.getOrNull(c)
                existing?.copy(row = r, col = c) ?: Tile(row = r, col = c, type = PieceType.EMPTY, isFixed = false)
            }
        }
        _uiState.update {
            it.copy(
                architectGridSize = clamped,
                grid = resized,
                levelSubtitle = "Free-build ${clamped}×${clamped} apparatus sandbox with live flow testing",
                inspectedFixtureInfo = null,
                statusMessage = "Resized Architect bench to ${clamped}×${clamped}."
            )
        }
    }

    // =========================================================================
    // Bench Editing + Fixed Tile Inspection + Auto-Drain
    // =========================================================================

    fun selectTool(tool: LabFlowTool) {
        _uiState.update { it.copy(selectedTool = tool) }
    }

    fun dismissFixtureInspection() {
        _uiState.update { it.copy(inspectedFixtureInfo = null) }
    }

    fun onTileTapped(row: Int, col: Int) {
        val state = _uiState.value
        if (state.mode == LabFlowMode.RUSH && state.rushFinished) return
        if (row !in state.grid.indices || col !in (state.grid.firstOrNull()?.indices ?: IntRange.EMPTY)) return

        // Auto-Drain: clear any active simulation immediately before applying the edit
        val hadActiveFlow = state.isFlowing || state.simulationResult != null
        if (hadActiveFlow) {
            clearFlowStateInternal()
        }

        val currentTile = _uiState.value.grid[row][col]
        if (currentTile.isFixed && state.mode != LabFlowMode.ARCHITECT) {
            val info = describeFixedTile(currentTile, _uiState.value.grid)
            _uiState.update {
                it.copy(
                    inspectedFixtureInfo = info,
                    statusMessage = info
                )
            }
            return
        }

        val tool = state.selectedTool
        var updatedInspectInfo: String? = null
        var updatedReactorOutput: FluidState? = null

        val updatedTile: Tile? = when (tool) {
            LabFlowTool.ERASER -> {
                if (currentTile.type == PieceType.EMPTY) null
                else Tile(row = row, col = col, type = PieceType.EMPTY, isFixed = false)
            }
            LabFlowTool.ROTATE -> {
                if (currentTile.type == PieceType.EMPTY || currentTile.type == PieceType.BLOCKED) null
                else currentTile.copy(rotation = (currentTile.normalizedRotation + 1) % 4)
            }
            LabFlowTool.SOURCE -> {
                if (state.mode != LabFlowMode.ARCHITECT) null
                else if (currentTile.type == PieceType.EMPTY) {
                    val created = Tile(
                        row = row,
                        col = col,
                        type = PieceType.SOURCE,
                        rotation = 1,
                        isFixed = false,
                        emittedFluid = FluidState.RAW_SOLVENT,
                        emittedPhase = FlowPhase.LIQUID
                    )
                    updatedInspectInfo = "Feed Flask: Emits ${created.emittedFluid.displayLabel} (LIQUID)"
                    created
                } else if (currentTile.type == PieceType.SOURCE) {
                    val cycled = cycleSourceFluid(currentTile)
                    updatedInspectInfo = "Feed Flask: Emits ${cycled.emittedFluid.displayLabel} (LIQUID)"
                    cycled
                } else if (currentTile.type != PieceType.BLOCKED) {
                    currentTile.copy(rotation = (currentTile.normalizedRotation + 1) % 4)
                } else null
            }
            LabFlowTool.TARGET_RECEIVER -> {
                if (state.mode != LabFlowMode.ARCHITECT) null
                else if (currentTile.type == PieceType.EMPTY) {
                    val created = Tile(
                        row = row,
                        col = col,
                        type = PieceType.TARGET,
                        rotation = 3,
                        isFixed = false,
                        requiredFluid = FluidState.RAW_SOLVENT,
                        requiredPhase = FlowPhase.LIQUID
                    )
                    updatedInspectInfo = "Target Flask: Requires ${created.requiredFluid.displayLabel} (${created.requiredPhase.displayLabel.uppercase()})"
                    created
                } else if (currentTile.type == PieceType.TARGET) {
                    val cycled = cycleTargetSpec(currentTile)
                    updatedInspectInfo = "Target Flask: Requires ${cycled.requiredFluid.displayLabel} (${cycled.requiredPhase.displayLabel.uppercase()})"
                    cycled
                } else if (currentTile.type != PieceType.BLOCKED) {
                    currentTile.copy(rotation = (currentTile.normalizedRotation + 1) % 4)
                } else null
            }
            LabFlowTool.VAPOR_GATE -> {
                if (state.mode != LabFlowMode.ARCHITECT) null
                else if (currentTile.type == PieceType.EMPTY) {
                    Tile(row = row, col = col, type = PieceType.VAPOR_GATE, rotation = 0, isFixed = false)
                } else if (currentTile.type != PieceType.BLOCKED) {
                    currentTile.copy(rotation = (currentTile.normalizedRotation + 1) % 4)
                } else null
            }
            LabFlowTool.LIQUID_SEAL -> {
                if (state.mode != LabFlowMode.ARCHITECT) null
                else if (currentTile.type == PieceType.EMPTY) {
                    Tile(row = row, col = col, type = PieceType.LIQUID_SEAL, rotation = 0, isFixed = false)
                } else if (currentTile.type != PieceType.BLOCKED) {
                    currentTile.copy(rotation = (currentTile.normalizedRotation + 1) % 4)
                } else null
            }
            LabFlowTool.OBSTACLE -> {
                if (state.mode != LabFlowMode.ARCHITECT) null
                else if (currentTile.type == PieceType.BLOCKED) {
                    Tile(row = row, col = col, type = PieceType.EMPTY, isFixed = false)
                } else if (currentTile.type == PieceType.EMPTY) {
                    Tile(row = row, col = col, type = PieceType.BLOCKED, isFixed = false)
                } else {
                    currentTile.copy(rotation = (currentTile.normalizedRotation + 1) % 4)
                }
            }
            else -> {
                val pieceType = tool.pieceType ?: return
                if (currentTile.type == PieceType.EMPTY) {
                    val remaining = _uiState.value.remainingCountFor(pieceType)
                    if (remaining != null && remaining <= 0) {
                        _uiState.update {
                            it.copy(
                                inspectedFixtureInfo = "No ${pieceType.displayName} remaining — erase or move a placed unit.",
                                statusMessage = "No ${pieceType.displayName} remaining."
                            )
                        }
                        return
                    }
                    Tile(row = row, col = col, type = pieceType, rotation = 0, isFixed = false)
                } else if (state.mode == LabFlowMode.ARCHITECT &&
                    tool == LabFlowTool.REACTOR &&
                    currentTile.type == PieceType.REACTOR
                ) {
                    val nextOut = if (_uiState.value.reactorOutputFluid == FluidState.SYNTHESIS_PRODUCT) {
                        FluidState.IMMISCIBLE_MIX
                    } else {
                        FluidState.SYNTHESIS_PRODUCT
                    }
                    updatedReactorOutput = nextOut
                    updatedInspectInfo = "Synthesis Reactor output set to ${nextOut.displayLabel} (LIQUID)"
                    currentTile
                } else if (currentTile.type != PieceType.BLOCKED) {
                    // Tapping any non-fixed occupied cell rotates it 90 degrees CW
                    currentTile.copy(rotation = (currentTile.normalizedRotation + 1) % 4)
                } else null
            }
        }

        if (updatedTile == null) return

        val nextGrid = _uiState.value.grid.mapIndexed { r, rowList ->
            if (r == row) rowList.mapIndexed { c, t -> if (c == col) updatedTile else t } else rowList
        }

        if (_uiState.value.soundEnabled) {
            audio.playClampSnap()
        }

        _uiState.update {
            it.copy(
                grid = nextGrid,
                moveCount = it.moveCount + 1,
                lastHintedCell = null,
                inspectedFixtureInfo = updatedInspectInfo,
                reactorOutputFluid = updatedReactorOutput ?: it.reactorOutputFluid,
                statusMessage = updatedInspectInfo ?: "${updatedTile.type.displayName} updated — tap Start Flow when ready."
            )
        }
    }

    fun onTileLongPressed(row: Int, col: Int) {
        val state = _uiState.value
        if (state.mode == LabFlowMode.RUSH && state.rushFinished) return
        if (row !in state.grid.indices || col !in (state.grid.firstOrNull()?.indices ?: IntRange.EMPTY)) return

        if (state.isFlowing || state.simulationResult != null) {
            clearFlowStateInternal()
        }

        val currentTile = _uiState.value.grid[row][col]
        if (currentTile.isFixed && state.mode != LabFlowMode.ARCHITECT) return
        if (currentTile.type == PieceType.EMPTY) return

        // In Architect mode, long-pressing SOURCE / TARGET cycles its chemical & phase configuration;
        // long-pressing REACTOR toggles reactor output fluid; other tiles are removed cleanly.
        if (state.mode == LabFlowMode.ARCHITECT &&
            (currentTile.type == PieceType.SOURCE || currentTile.type == PieceType.TARGET || currentTile.type == PieceType.REACTOR)
        ) {
            if (_uiState.value.soundEnabled) {
                audio.playClampSnap()
            }
            when (currentTile.type) {
                PieceType.SOURCE -> {
                    val cycled = cycleSourceFluid(currentTile)
                    val info = "Feed Flask: Emits ${cycled.emittedFluid.displayLabel} (LIQUID)"
                    val nextGrid = _uiState.value.grid.mapIndexed { r, rowList ->
                        if (r == row) rowList.mapIndexed { c, t -> if (c == col) cycled else t } else rowList
                    }
                    _uiState.update {
                        it.copy(
                            grid = nextGrid,
                            inspectedFixtureInfo = info,
                            statusMessage = info
                        )
                    }
                }
                PieceType.TARGET -> {
                    val cycled = cycleTargetSpec(currentTile)
                    val info = "Target Flask: Requires ${cycled.requiredFluid.displayLabel} (${cycled.requiredPhase.displayLabel.uppercase()})"
                    val nextGrid = _uiState.value.grid.mapIndexed { r, rowList ->
                        if (r == row) rowList.mapIndexed { c, t -> if (c == col) cycled else t } else rowList
                    }
                    _uiState.update {
                        it.copy(
                            grid = nextGrid,
                            inspectedFixtureInfo = info,
                            statusMessage = info
                        )
                    }
                }
                PieceType.REACTOR -> {
                    val nextOut = if (_uiState.value.reactorOutputFluid == FluidState.SYNTHESIS_PRODUCT) {
                        FluidState.IMMISCIBLE_MIX
                    } else {
                        FluidState.SYNTHESIS_PRODUCT
                    }
                    val info = "Synthesis Reactor output set to ${nextOut.displayLabel} (LIQUID)"
                    _uiState.update {
                        it.copy(
                            reactorOutputFluid = nextOut,
                            inspectedFixtureInfo = info,
                            statusMessage = info
                        )
                    }
                }
                else -> Unit
            }
            return
        }

        val cleared = Tile(row = row, col = col, type = PieceType.EMPTY, isFixed = false)
        val nextGrid = _uiState.value.grid.mapIndexed { r, rowList ->
            if (r == row) rowList.mapIndexed { c, t -> if (c == col) cleared else t } else rowList
        }

        if (_uiState.value.soundEnabled) {
            audio.playClampSnap()
        }

        _uiState.update {
            it.copy(
                grid = nextGrid,
                moveCount = it.moveCount + 1,
                lastHintedCell = null,
                inspectedFixtureInfo = null,
                statusMessage = "Removed ${currentTile.type.displayName}."
            )
        }
    }

    fun clearBench() {
        clearFlowStateInternal()
        val state = _uiState.value
        val clearedGrid = if (state.mode == LabFlowMode.ARCHITECT) {
            LabFlowLevels.createArchitectStarterGrid(state.architectGridSize)
        } else {
            state.grid.map { row ->
                row.map { tile ->
                    if (tile.isFixed) tile else Tile(row = tile.row, col = tile.col, type = PieceType.EMPTY, isFixed = false)
                }
            }
        }
        _uiState.update {
            it.copy(
                grid = clearedGrid,
                moveCount = 0,
                inspectedFixtureInfo = null,
                statusMessage = "Bench cleared."
            )
        }
    }

    // =========================================================================
    // Flow Simulation & Animation
    // =========================================================================

    fun runFlow() {
        val state = _uiState.value
        if (state.mode == LabFlowMode.RUSH && state.rushFinished) return

        flowAnimationJob?.cancel()
        val requiresCond = if (state.mode == LabFlowMode.ARCHITECT) {
            state.grid.flatten().any {
                it.type == PieceType.CONDENSER ||
                    it.type == PieceType.VAPOR_GATE ||
                    it.type == PieceType.FRACTIONATING_COLUMN ||
                    it.requiredFluid == FluidState.PRODUCT
            }
        } else {
            state.requiresCondenser
        }

        val result = LabFlowEngine.simulateFlow(
            grid = state.grid,
            requiresCondenser = requiresCond,
            reactorOutputFluid = state.reactorOutputFluid
        )
        if (state.soundEnabled) {
            audio.playLiquidDrip()
        }

        _uiState.update {
            it.copy(
                isFlowing = true,
                flowAnimationStep = 0,
                maxAnimationStep = result.maxStep,
                simulationResult = result,
                inspectedFixtureInfo = null,
                statusMessage = "Flowing reactant through apparatus..."
            )
        }

        flowAnimationJob = viewModelScope.launch {
            for (step in 0..result.maxStep) {
                _uiState.update { it.copy(flowAnimationStep = step) }
                if (step < result.maxStep) {
                    delay(110L)
                }
            }
            _uiState.update {
                it.copy(
                    isFlowing = false,
                    flowAnimationStep = result.maxStep,
                    statusMessage = result.feedbackMessage
                )
            }

            if (result.isSolved) {
                if (_uiState.value.soundEnabled) {
                    audio.playSuccessChime()
                }
                handlePuzzleSolved()
            } else if (_uiState.value.soundEnabled && result.leaks.isNotEmpty()) {
                audio.playLeakWarning()
            }
        }
    }

    fun drainFlow() {
        clearFlowStateInternal()
        _uiState.update { it.copy(statusMessage = "Apparatus drained. Ready to edit.") }
    }

    private fun clearFlowStateInternal() {
        flowAnimationJob?.cancel()
        flowAnimationJob = null
        _uiState.update {
            it.copy(
                isFlowing = false,
                flowAnimationStep = 0,
                maxAnimationStep = 0,
                simulationResult = null
            )
        }
    }

    private fun handlePuzzleSolved() {
        val state = _uiState.value
        when (state.mode) {
            LabFlowMode.CAMPAIGN -> {
                val updatedCompleted = state.completedLevels + state.levelNumber
                val nextUnlocked = maxOf(
                    state.highestUnlockedLevel,
                    (state.levelNumber + 1).coerceAtMost(LabFlowLevels.campaignLevels.size)
                )
                prefs.edit()
                    .putInt(KEY_HIGHEST_UNLOCKED, nextUnlocked)
                    .putStringSet(KEY_COMPLETED_LEVELS, updatedCompleted.map { it.toString() }.toSet())
                    .apply()
                _uiState.update {
                    it.copy(
                        completedLevels = updatedCompleted,
                        highestUnlockedLevel = nextUnlocked
                    )
                }
            }
            LabFlowMode.DAILY -> {
                val today = LocalDate.now()
                val todayStr = today.toString()
                val yesterdayStr = today.minusDays(1).toString()
                val lastDate = prefs.getString(KEY_LAST_DAILY_DATE, "") ?: ""
                val newStreak = when (lastDate) {
                    todayStr -> state.dailyStreak.coerceAtLeast(1)
                    yesterdayStr -> state.dailyStreak + 1
                    else -> 1
                }
                prefs.edit()
                    .putString(KEY_LAST_DAILY_DATE, todayStr)
                    .putInt(KEY_DAILY_STREAK, newStreak)
                    .apply()
                _uiState.update {
                    it.copy(
                        dailyCompletedToday = true,
                        dailyStreak = newStreak
                    )
                }
            }
            LabFlowMode.RUSH -> {
                if (state.rushSecondsRemaining <= 0) return
                rushTimerJob?.cancel()
                val newStreak = state.rushStreak + 1
                val points = 100 + (newStreak * 25)
                val bonusSeconds = when {
                    newStreak >= 6 -> 8
                    newStreak >= 3 -> 6
                    else -> 4
                }
                val newSeconds = state.rushSecondsRemaining + bonusSeconds
                val newScore = state.rushScore + points
                val best = maxOf(state.rushHighScore, newScore)
                prefs.edit().putInt(KEY_RUSH_HIGH_SCORE, best).apply()

                _uiState.update {
                    it.copy(
                        rushSecondsRemaining = newSeconds,
                        rushScore = newScore,
                        rushStreak = newStreak,
                        rushHighScore = best,
                        lastSolvedPoints = points,
                        lastBonusSeconds = bonusSeconds,
                        statusMessage = "+$points pts & +${bonusSeconds}s bonus! Tap Next Puzzle to continue."
                    )
                }
            }
            LabFlowMode.ARCHITECT -> Unit
        }
    }

    fun loadNextRushPuzzle(seedOffset: Long = System.nanoTime()) {
        val state = _uiState.value
        if (state.mode != LabFlowMode.RUSH) return
        if (state.rushSecondsRemaining <= 0) {
            startRushMode(seedOffset)
            return
        }
        val nextRound = state.levelNumber + 1
        val nextLevel = LabFlowLevels.generateRushLevel(
            round = nextRound,
            streak = state.rushStreak,
            seedOffset = seedOffset
        )
        currentSolutionGrid = nextLevel.solutionGrid
        _uiState.update {
            it.copy(
                levelNumber = nextRound,
                levelTitle = nextLevel.title,
                levelSubtitle = nextLevel.subtitle,
                requiresCondenser = nextLevel.requiresCondenser,
                parMoves = nextLevel.parMoves,
                grid = nextLevel.initialGrid,
                availablePieces = nextLevel.availablePieces,
                pieceLimits = nextLevel.pieceLimits,
                selectedTool = defaultToolForPieces(nextLevel.availablePieces),
                moveCount = 0,
                hintsUsed = 0,
                lastHintedCell = null,
                inspectedFixtureInfo = null,
                reactorOutputFluid = nextLevel.reactorOutputFluid,
                chemistryTakeaway = nextLevel.chemistryTakeaway.ifBlank {
                    "Rapid routing keeps the bench leak-free under pressure!"
                },
                isFlowing = false,
                flowAnimationStep = 0,
                maxAnimationStep = 0,
                simulationResult = null,
                lastSolvedPoints = 0,
                lastBonusSeconds = 0,
                statusMessage = "Round $nextRound ready — route fast!"
            )
        }
        startRushCountdown()
    }

    // =========================================================================
    // Hint & Audio Preferences
    // =========================================================================

    fun applyHint(): Boolean {
        val solution = currentSolutionGrid ?: return false
        clearFlowStateInternal()
        val grid = _uiState.value.grid
        val basicPipes = setOf(PieceType.EMPTY, PieceType.STRAIGHT, PieceType.CORNER)

        var hintTarget: Tile? = null
        // Pass 1: prioritize key chemical units & crosses (Heater, Condenser, Decanter, Column, Reactor, Bridge, T-Split)
        outerKey@ for (r in grid.indices) {
            for (c in grid[r].indices) {
                val current = grid[r][c]
                val expected = solution[r][c]
                if (expected.isFixed || expected.type in basicPipes) continue
                if (current.type != expected.type || current.normalizedRotation != expected.normalizedRotation) {
                    hintTarget = expected
                    break@outerKey
                }
            }
        }

        // Pass 2: next missing or misaligned pipe / elbow along the verified path
        if (hintTarget == null) {
            outerPipe@ for (r in grid.indices) {
                for (c in grid[r].indices) {
                    val current = grid[r][c]
                    val expected = solution[r][c]
                    if (expected.isFixed) continue
                    if (expected.type != PieceType.EMPTY &&
                        (current.type != expected.type || current.normalizedRotation != expected.normalizedRotation)
                    ) {
                        hintTarget = expected
                        break@outerPipe
                    }
                }
            }
        }

        // Pass 3: clear any extra misplaced piece blocking an empty cell
        if (hintTarget == null) {
            outerClear@ for (r in grid.indices) {
                for (c in grid[r].indices) {
                    val current = grid[r][c]
                    val expected = solution[r][c]
                    if (!current.isFixed && expected.type == PieceType.EMPTY && current.type != PieceType.EMPTY) {
                        hintTarget = expected
                        break@outerClear
                    }
                }
            }
        }

        val resolved = hintTarget ?: return false
        val nextGrid = grid.mapIndexed { r, rowList ->
            if (r == resolved.row) {
                rowList.mapIndexed { c, tile ->
                    if (c == resolved.col) resolved else tile
                }
            } else {
                rowList
            }
        }

        if (_uiState.value.soundEnabled) {
            audio.playClampSnap()
        }

        val hintedPos = resolved.row to resolved.col
        val verb = if (resolved.type == PieceType.EMPTY) "cleared" else "placed"
        _uiState.update {
            it.copy(
                grid = nextGrid,
                hintsUsed = it.hintsUsed + 1,
                lastHintedCell = hintedPos,
                inspectedFixtureInfo = null,
                statusMessage = "Hint $verb ${resolved.type.displayName} at row ${resolved.row + 1}, col ${resolved.col + 1}."
            )
        }
        viewModelScope.launch {
            delay(1800L)
            _uiState.update {
                if (it.lastHintedCell == hintedPos) it.copy(lastHintedCell = null) else it
            }
        }
        return true
    }

    fun toggleSound() {
        val next = !_uiState.value.soundEnabled
        prefs.edit().putBoolean(KEY_SOUND_ENABLED, next).apply()
        _uiState.update { it.copy(soundEnabled = next) }
    }

    private fun describeFixedTile(tile: Tile, grid: List<List<Tile>>): String = when (tile.type) {
        PieceType.SOURCE ->
            "Feed Flask: Emits ${tile.emittedFluid.displayLabel} (${tile.emittedPhase.displayLabel.uppercase()})"
        PieceType.TARGET -> {
            val targets = grid.flatten().filter { it.type == PieceType.TARGET }
            val label = if (targets.size > 1) {
                val idx = targets.indexOfFirst { it.row == tile.row && it.col == tile.col }
                "Target ${('A' + idx.coerceAtLeast(0))}"
            } else {
                "Target"
            }
            "$label: Requires ${tile.requiredFluid.displayLabel} (${tile.requiredPhase.displayLabel.uppercase()})"
        }
        PieceType.VAPOR_GATE -> "Vapor Membrane: Only VAPOR can pass (blocks LIQUID)"
        PieceType.LIQUID_SEAL -> "Liquid Trap: Only LIQUID can pass (blocks VAPOR)"
        PieceType.BLOCKED -> "Bench Obstacle: Fixed partition cannot be crossed"
        else -> "${tile.type.displayName}: Fixed bench apparatus"
    }

    private fun defaultToolForPieces(pieces: List<PieceType>): LabFlowTool {
        val first = pieces.firstOrNull() ?: PieceType.STRAIGHT
        return LabFlowTool.entries.firstOrNull { it.pieceType == first } ?: LabFlowTool.PIPE
    }

    private fun computeActiveStreak(savedStreak: Int, lastDate: String, today: String): Int {
        if (lastDate.isBlank()) return 0
        val yesterday = LocalDate.now().minusDays(1).toString()
        return if (lastDate == today || lastDate == yesterday) savedStreak else 0
    }

    private fun stopBackgroundJobs() {
        flowAnimationJob?.cancel()
        flowAnimationJob = null
        rushTimerJob?.cancel()
        rushTimerJob = null
    }

    override fun onCleared() {
        super.onCleared()
        stopBackgroundJobs()
    }

    private fun cycleSourceFluid(tile: Tile): Tile {
        val idx = ARCHITECT_SOURCE_FLUIDS.indexOf(tile.emittedFluid)
        val nextFluid = ARCHITECT_SOURCE_FLUIDS[(idx + 1) % ARCHITECT_SOURCE_FLUIDS.size]
        return tile.copy(emittedFluid = nextFluid, emittedPhase = FlowPhase.LIQUID)
    }

    private fun cycleTargetSpec(tile: Tile): Tile {
        val currentSpec = tile.requiredFluid to tile.requiredPhase
        val idx = ARCHITECT_TARGET_SPECS.indexOf(currentSpec)
        val (nextFluid, nextPhase) = ARCHITECT_TARGET_SPECS[(idx + 1) % ARCHITECT_TARGET_SPECS.size]
        return tile.copy(requiredFluid = nextFluid, requiredPhase = nextPhase)
    }

    companion object {
        const val PREFS_NAME = "lab_flow_prefs"
        private const val KEY_SOUND_ENABLED = "lab_flow_sound_enabled"
        private const val KEY_HIGHEST_UNLOCKED = "lab_flow_highest_unlocked"
        private const val KEY_COMPLETED_LEVELS = "lab_flow_completed_levels"
        private const val KEY_LAST_DAILY_DATE = "lab_flow_last_date"
        private const val KEY_DAILY_STREAK = "lab_flow_streak"
        private const val KEY_RUSH_HIGH_SCORE = "lab_flow_rush_high_score"

        val ARCHITECT_SOURCE_FLUIDS: List<FluidState> = listOf(
            FluidState.RAW_SOLVENT,
            FluidState.IMMISCIBLE_MIX,
            FluidState.BINARY_DISTILL_MIX,
            FluidState.REAGENT_A,
            FluidState.REAGENT_B
        )

        val ARCHITECT_TARGET_SPECS: List<Pair<FluidState, FlowPhase>> = listOf(
            FluidState.RAW_SOLVENT to FlowPhase.LIQUID,
            FluidState.ORGANIC_LAYER to FlowPhase.LIQUID,
            FluidState.AQUEOUS_LAYER to FlowPhase.LIQUID,
            FluidState.VOLATILE_FRACTION to FlowPhase.LIQUID,
            FluidState.VOLATILE_FRACTION to FlowPhase.VAPOR,
            FluidState.HEAVY_FRACTION to FlowPhase.LIQUID,
            FluidState.SYNTHESIS_PRODUCT to FlowPhase.LIQUID,
            FluidState.RAW_REACTANT to FlowPhase.LIQUID,
            FluidState.PRODUCT to FlowPhase.LIQUID
        )
    }
}
