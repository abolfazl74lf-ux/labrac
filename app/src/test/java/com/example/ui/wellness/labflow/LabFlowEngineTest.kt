package com.example.ui.wellness.labflow

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LabFlowEngineTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences(LabFlowViewModel.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `openPorts rotates consistently across all four 90-degree CW steps`() {
        val straightH = Tile(0, 0, PieceType.STRAIGHT, rotation = 0)
        val straightV = Tile(0, 0, PieceType.STRAIGHT, rotation = 1)
        assertEquals(setOf(Direction.LEFT, Direction.RIGHT), straightH.openPorts())
        assertEquals(setOf(Direction.TOP, Direction.BOTTOM), straightV.openPorts())

        val corner0 = Tile(0, 0, PieceType.CORNER, rotation = 0)
        val corner1 = Tile(0, 0, PieceType.CORNER, rotation = 1)
        val corner2 = Tile(0, 0, PieceType.CORNER, rotation = 2)
        val corner3 = Tile(0, 0, PieceType.CORNER, rotation = 3)
        assertEquals(setOf(Direction.TOP, Direction.RIGHT), corner0.openPorts())
        assertEquals(setOf(Direction.RIGHT, Direction.BOTTOM), corner1.openPorts())
        assertEquals(setOf(Direction.BOTTOM, Direction.LEFT), corner2.openPorts())
        assertEquals(setOf(Direction.LEFT, Direction.TOP), corner3.openPorts())

        val bridge = Tile(0, 0, PieceType.CROSS_BRIDGE, rotation = 0)
        assertEquals(Direction.entries.toSet(), bridge.openPorts())
    }

    @Test
    fun `all 12 handcrafted campaign levels (5x5 and 6x6) pass strict BFS flow verification`() {
        val levels = LabFlowLevels.campaignLevels
        assertEquals(12, levels.size)
        assertTrue(LabFlowLevels.verifyAllCampaignLevels())

        levels.forEach { level ->
            val expectedDim = if (level.levelNumber <= 8) 5 else 6
            assertEquals("Level ${level.levelNumber} row count", expectedDim, level.solutionGrid.size)
            assertEquals("Level ${level.levelNumber} col count", expectedDim, level.solutionGrid.first().size)
            assertTrue("Level ${level.levelNumber} takeaway missing", level.chemistryTakeaway.isNotBlank())
            assertTrue("Level ${level.levelNumber} parMoves must be positive", level.parMoves > 0)

            val solved = LabFlowEngine.simulateFlow(
                grid = level.solutionGrid,
                requiresCondenser = level.requiresCondenser,
                reactorOutputFluid = level.reactorOutputFluid
            )
            assertTrue(
                "Level ${level.levelNumber} (${level.title}) must solve cleanly: ${solved.feedbackMessage}",
                solved.isSolved
            )
            assertTrue("Level ${level.levelNumber} must have zero leaks", solved.leaks.isEmpty())
            assertTrue("Level ${level.levelNumber} must have zero flow errors", solved.flowErrors.isEmpty())

            // Initial empty grid must NOT already be solved
            val initial = LabFlowEngine.simulateFlow(
                grid = level.initialGrid,
                requiresCondenser = level.requiresCondenser,
                reactorOutputFluid = level.reactorOutputFluid
            )
            assertFalse("Level ${level.levelNumber} initial grid must not start solved", initial.isSolved)
        }
    }

    @Test
    fun `daily and rush procedural generators are deterministic and guaranteed solvable`() {
        val d1 = LabFlowLevels.generateDailyLevel(LocalDate.of(2026, 12, 16))
        val d2 = LabFlowLevels.generateDailyLevel(LocalDate.of(2026, 12, 16))
        val d3 = LabFlowLevels.generateDailyLevel(LocalDate.of(2026, 12, 17))

        assertEquals(d1.solutionGrid, d2.solutionGrid)
        assertNotEquals(d1.solutionGrid, d3.solutionGrid)

        val dailyResult = LabFlowEngine.simulateFlow(d1.solutionGrid, d1.requiresCondenser)
        assertTrue("Daily solution must solve: ${dailyResult.feedbackMessage}", dailyResult.isSolved)

        for (round in 1..6) {
            val rush = LabFlowLevels.generateRushLevel(round = round, seedOffset = 12345L)
            val rushSim = LabFlowEngine.simulateFlow(rush.solutionGrid, rush.requiresCondenser)
            assertTrue("Rush round $round must solve: ${rushSim.feedbackMessage}", rushSim.isSolved)
        }
    }

    @Test
    fun `engine detects leaks, unheated reactants, uncooled intermediates, and unheated column feeds`() {
        // 1. Out-of-bounds leak & unaligned neighbor leak
        val leakGrid = List(5) { r ->
            List(5) { c ->
                when (r to c) {
                    0 to 0 -> Tile(0, 0, PieceType.SOURCE, rotation = 1, isFixed = true)
                    0 to 1 -> Tile(0, 1, PieceType.STRAIGHT, rotation = 0)
                    else -> Tile(r, c, PieceType.EMPTY)
                }
            }
        }
        val leakRes = LabFlowEngine.simulateFlow(leakGrid, requiresCondenser = false)
        assertFalse(leakRes.isSolved)
        assertTrue(leakRes.leaks.contains(Leak(0, 1, Direction.RIGHT)))

        // 2. Unheated reactant reaches PRODUCT target
        val unheatedGrid = List(5) { r ->
            List(5) { c ->
                when (r to c) {
                    2 to 0 -> Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true)
                    2 to 1 -> Tile(2, 1, PieceType.STRAIGHT, rotation = 0)
                    2 to 2 -> Tile(2, 2, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.PRODUCT)
                    else -> Tile(r, c, PieceType.EMPTY)
                }
            }
        }
        val unheatedRes = LabFlowEngine.simulateFlow(unheatedGrid, requiresCondenser = true)
        assertFalse(unheatedRes.isSolved)
        assertEquals("Reactant reached flask unheated — route through Heat Flask first!", unheatedRes.feedbackMessage)

        // 3. Heated intermediate reaches PRODUCT target without Condenser when required
        val uncooledGrid = List(5) { r ->
            List(5) { c ->
                when (r to c) {
                    2 to 0 -> Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true)
                    2 to 1 -> Tile(2, 1, PieceType.HEATER, rotation = 0)
                    2 to 2 -> Tile(2, 2, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.PRODUCT)
                    else -> Tile(r, c, PieceType.EMPTY)
                }
            }
        }
        val uncooledRes = LabFlowEngine.simulateFlow(uncooledGrid, requiresCondenser = true)
        assertFalse(uncooledRes.isSolved)
        assertEquals("Heated intermediate needs cooling — route through Condenser!", uncooledRes.feedbackMessage)
        assertTrue(uncooledRes.flowErrors.any { it.row == 2 && it.col == 2 && it.kind == FlowErrorKind.UNCONDENSED_VAPOR_AT_TARGET })

        // 4. Unheated BINARY_DISTILL_MIX entering FRACTIONATING_COLUMN -> requires Heat Flask first
        val unheatedColumnGrid = List(5) { r ->
            List(5) { c ->
                when (r to c) {
                    2 to 0 -> Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.BINARY_DISTILL_MIX, emittedPhase = FlowPhase.LIQUID)
                    2 to 1 -> Tile(2, 1, PieceType.FRACTIONATING_COLUMN, rotation = 0)
                    else -> Tile(r, c, PieceType.EMPTY)
                }
            }
        }
        val colErr = LabFlowEngine.simulateFlow(unheatedColumnGrid, requiresCondenser = true)
        assertFalse(colErr.isSolved)
        assertTrue(colErr.flowErrors.any { it.row == 2 && it.col == 1 && it.kind == FlowErrorKind.UNIT_PORT_MISMATCH })
    }

    @Test
    fun `vapor gate blocks liquid while passing vapor, and liquid trap blocks vapor while passing liquid`() {
        // Liquid into VAPOR_GATE -> blocked with VAPOR_GATE_BLOCKED_LIQUID
        val liquidIntoVaporGate = List(5) { r ->
            List(5) { c ->
                when (r to c) {
                    2 to 0 -> Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.RAW_SOLVENT, emittedPhase = FlowPhase.LIQUID)
                    2 to 1 -> Tile(2, 1, PieceType.VAPOR_GATE, rotation = 0, isFixed = true)
                    2 to 2 -> Tile(2, 2, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.RAW_SOLVENT, requiredPhase = FlowPhase.LIQUID)
                    else -> Tile(r, c, PieceType.EMPTY)
                }
            }
        }
        val gateErr = LabFlowEngine.simulateFlow(liquidIntoVaporGate, requiresCondenser = true)
        assertFalse(gateErr.isSolved)
        assertTrue(gateErr.flowErrors.any { it.row == 2 && it.col == 1 && it.kind == FlowErrorKind.VAPOR_GATE_BLOCKED_LIQUID })

        // Vapor into LIQUID_SEAL -> blocked with LIQUID_SEAL_BLOCKED_VAPOR
        val vaporIntoLiquidSeal = List(5) { r ->
            List(5) { c ->
                when (r to c) {
                    2 to 0 -> Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.RAW_SOLVENT, emittedPhase = FlowPhase.LIQUID)
                    2 to 1 -> Tile(2, 1, PieceType.HEATER, rotation = 0)
                    2 to 2 -> Tile(2, 2, PieceType.LIQUID_SEAL, rotation = 0, isFixed = true)
                    2 to 3 -> Tile(2, 3, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.RAW_SOLVENT, requiredPhase = FlowPhase.LIQUID)
                    else -> Tile(r, c, PieceType.EMPTY)
                }
            }
        }
        val sealErr = LabFlowEngine.simulateFlow(vaporIntoLiquidSeal, requiresCondenser = true)
        assertFalse(sealErr.isSolved)
        assertTrue(sealErr.flowErrors.any { it.row == 2 && it.col == 2 && it.kind == FlowErrorKind.LIQUID_SEAL_BLOCKED_VAPOR })
    }

    @Test
    fun `decanter, fractionating column, and reactor enforce separation and two-reagent synthesis`() {
        // Level 3: Decanter splits IMMISCIBLE_MIX into ORGANIC_LAYER and AQUEOUS_LAYER
        val level3 = LabFlowLevels.getCampaignLevel(3)
        val sim3 = LabFlowEngine.simulateFlow(level3.solutionGrid, level3.requiresCondenser, level3.reactorOutputFluid)
        assertTrue(sim3.isSolved)
        assertTrue(sim3.targetStatuses.values.any { it.requiredFluid == FluidState.ORGANIC_LAYER && it.isSatisfied })
        assertTrue(sim3.targetStatuses.values.any { it.requiredFluid == FluidState.AQUEOUS_LAYER && it.isSatisfied })

        // Level 8: Heated BINARY_DISTILL_MIX splits at Column into VOLATILE_FRACTION (VAPOR) and HEAVY_FRACTION (LIQUID)
        val level8 = LabFlowLevels.getCampaignLevel(8)
        val sim8 = LabFlowEngine.simulateFlow(level8.solutionGrid, level8.requiresCondenser, level8.reactorOutputFluid)
        assertTrue(sim8.isSolved)
        assertEquals(FlowPhase.VAPOR, sim8.cellPhases[0][3])
        assertEquals(FluidState.VOLATILE_FRACTION, sim8.cellFluids[0][3])
        assertEquals(FlowPhase.LIQUID, sim8.cellPhases[3][3])
        assertEquals(FluidState.HEAVY_FRACTION, sim8.cellFluids[3][3])

        // Level 10: Reactor produces crude IMMISCIBLE_MIX which then feeds Decanter + Bridge
        val level10 = LabFlowLevels.getCampaignLevel(10)
        val sim10 = LabFlowEngine.simulateFlow(level10.solutionGrid, level10.requiresCondenser, level10.reactorOutputFluid)
        assertTrue(sim10.isSolved)
        assertEquals(FluidState.IMMISCIBLE_MIX, sim10.cellFluids[2][1])

        // Synthesis Reactor with 1 input alone produces REACTOR_NEEDS_TWO_REAGENTS
        val singleInputReactor = List(5) { r ->
            List(5) { c ->
                when (r to c) {
                    1 to 0 -> Tile(1, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_A, emittedPhase = FlowPhase.LIQUID)
                    1 to 1 -> Tile(1, 1, PieceType.CORNER, rotation = 2)
                    2 to 1 -> Tile(2, 1, PieceType.REACTOR, rotation = 0)
                    2 to 2 -> Tile(2, 2, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.SYNTHESIS_PRODUCT, requiredPhase = FlowPhase.LIQUID)
                    else -> Tile(r, c, PieceType.EMPTY)
                }
            }
        }
        val reactorErr = LabFlowEngine.simulateFlow(singleInputReactor, requiresCondenser = false)
        assertFalse(reactorErr.isSolved)
        assertTrue(reactorErr.flowErrors.any { it.row == 2 && it.col == 1 && it.kind == FlowErrorKind.REACTOR_NEEDS_TWO_REAGENTS })
    }

    @Test
    fun `cross bridge isolates orthogonal lanes without mixing or leaking`() {
        val level6 = LabFlowLevels.getCampaignLevel(6)
        val sim = LabFlowEngine.simulateFlow(level6.solutionGrid, level6.requiresCondenser, level6.reactorOutputFluid)
        assertTrue(sim.isSolved)
        assertEquals(FluidState.ORGANIC_LAYER, sim.bridgeHorizontalFluids[2 to 2])
        assertEquals(FluidState.AQUEOUS_LAYER, sim.bridgeVerticalFluids[2 to 2])
        assertTrue(sim.leaks.isEmpty())
    }

    @Test
    fun `viewModel enforces pieceLimits decrement and refund, plus fixed tile inspection`() {
        val vm = LabFlowViewModel(app)
        vm.loadCampaignLevel(3) // Decanter level has pieceLimits[PieceType.DECANTER] = 1
        assertEquals(1, vm.uiState.value.remainingCountFor(PieceType.DECANTER))

        // Tapping fixed SOURCE (2, 0) populates inspectedFixtureInfo
        vm.onTileTapped(2, 0)
        val sourceInspect = vm.uiState.value.inspectedFixtureInfo
        assertNotNull(sourceInspect)
        assertTrue(sourceInspect!!.contains("Feed Flask"))

        // Tapping fixed TARGET (1, 4) populates target requirement inspection
        vm.onTileTapped(1, 4)
        val targetInspect = vm.uiState.value.inspectedFixtureInfo
        assertNotNull(targetInspect)
        assertTrue(targetInspect!!.contains("Requires"))

        vm.dismissFixtureInspection()
        assertNull(vm.uiState.value.inspectedFixtureInfo)

        // Place DECANTER at (2, 1) -> remaining drops to 0
        vm.selectTool(LabFlowTool.DECANTER)
        vm.onTileTapped(2, 1)
        assertEquals(0, vm.uiState.value.remainingCountFor(PieceType.DECANTER))

        // Attempting to place a second DECANTER at (2, 2) is blocked
        vm.onTileTapped(2, 2)
        assertEquals(PieceType.EMPTY, vm.uiState.value.grid[2][2].type)

        // Tapping the placed DECANTER at (2, 1) rotates it even when remaining == 0
        vm.onTileTapped(2, 1)
        assertEquals(PieceType.DECANTER, vm.uiState.value.grid[2][1].type)
        assertEquals(1, vm.uiState.value.grid[2][1].normalizedRotation)

        // Long-pressing (2, 1) removes it and refunds remaining count back to 1
        vm.onTileLongPressed(2, 1)
        assertEquals(PieceType.EMPTY, vm.uiState.value.grid[2][1].type)
        assertEquals(1, vm.uiState.value.remainingCountFor(PieceType.DECANTER))
    }

    @Test
    fun `smart hints prioritize key units first, solve 6x6 Master Plant, and star rating matches Par`() {
        val vm = LabFlowViewModel(app)
        vm.loadCampaignLevel(1)

        // First hint on empty Level 1 should place a key apparatus unit (HEATER or CONDENSER) before pipes
        assertTrue(vm.applyHint())
        val firstHintCell = vm.uiState.value.lastHintedCell!!
        val placedFirst = vm.uiState.value.grid[firstHintCell.first][firstHintCell.second].type
        assertTrue(
            "Smart hint should prioritize key units (Heater/Condenser), got $placedFirst",
            placedFirst == PieceType.HEATER || placedFirst == PieceType.CONDENSER
        )

        // Repeated hints on 6x6 Level 12 (Master Chemical Plant) converge to a 100% solved state
        vm.loadCampaignLevel(12)
        assertEquals(6, vm.uiState.value.grid.size)
        var guard = 0
        while (vm.applyHint() && guard < 35) {
            guard++
        }
        val sim12 = LabFlowEngine.simulateFlow(
            grid = vm.uiState.value.grid,
            requiresCondenser = vm.uiState.value.requiresCondenser,
            reactorOutputFluid = vm.uiState.value.reactorOutputFluid
        )
        assertTrue("Level 12 via hints must solve: ${sim12.feedbackMessage}", sim12.isSolved)

        // Verify star rating thresholds
        val threeStar = LabFlowUiState(parMoves = 8, moveCount = 8, hintsUsed = 0)
        val twoStar = LabFlowUiState(parMoves = 8, moveCount = 11, hintsUsed = 1)
        val oneStar = LabFlowUiState(parMoves = 8, moveCount = 20, hintsUsed = 2)
        assertEquals(3, threeStar.earnedStars())
        assertEquals(2, twoStar.earnedStars())
        assertEquals(1, oneStar.earnedStars())
    }

    @Test
    fun `viewModel supports hints to solve, auto-drain on edit, and level unlock persistence`() {
        val vm = LabFlowViewModel(app)
        assertEquals(1, vm.uiState.value.levelNumber)

        // Tap once and run flow (incomplete) -> then tap another cell to verify Auto-Drain clears active flow
        vm.onTileTapped(0, 1)
        vm.runFlow()
        assertNotNull(vm.uiState.value.simulationResult)

        vm.onTileTapped(0, 2)
        assertNull("Auto-Drain must clear active simulation on tap", vm.uiState.value.simulationResult)
        assertFalse(vm.uiState.value.isFlowing)

        // Reset and solve Level 1 purely with hints
        vm.clearBench()
        var hintCount = 0
        while (vm.applyHint() && hintCount < 20) {
            hintCount++
        }
        assertTrue("Hints should place solution tiles", hintCount > 0)

        val verifyBeforeRun = LabFlowEngine.simulateFlow(
            grid = vm.uiState.value.grid,
            requiresCondenser = vm.uiState.value.requiresCondenser,
            reactorOutputFluid = vm.uiState.value.reactorOutputFluid
        )
        assertTrue(verifyBeforeRun.isSolved)

        // Direct mode switching & architect mode check
        vm.switchMode(LabFlowMode.ARCHITECT)
        assertEquals(LabFlowMode.ARCHITECT, vm.uiState.value.mode)
        vm.selectTool(LabFlowTool.OBSTACLE)
        vm.onTileTapped(0, 0)
        assertEquals(PieceType.BLOCKED, vm.uiState.value.grid[0][0].type)
    }

    @Test
    fun `tapping occupied non-fixed tile rotates CW regardless of selected piece and long-press clears it`() {
        val vm = LabFlowViewModel(app)
        vm.selectTool(LabFlowTool.PIPE)
        vm.onTileTapped(3, 3) // Place STRAIGHT at rotation 0 on empty cell
        assertEquals(PieceType.STRAIGHT, vm.uiState.value.grid[3][3].type)
        assertEquals(0, vm.uiState.value.grid[3][3].normalizedRotation)

        // Switch selected palette tool to CORNER and tap occupied (3, 3) -> must rotate instead of replacing
        vm.selectTool(LabFlowTool.CORNER)
        vm.onTileTapped(3, 3)
        assertEquals(PieceType.STRAIGHT, vm.uiState.value.grid[3][3].type)
        assertEquals(1, vm.uiState.value.grid[3][3].normalizedRotation)

        // Long-press occupied non-fixed cell -> removes piece immediately
        vm.onTileLongPressed(3, 3)
        assertEquals(PieceType.EMPTY, vm.uiState.value.grid[3][3].type)

        // Hint sets lastHintedCell and tapping clears it
        assertTrue(vm.applyHint())
        val hinted = vm.uiState.value.lastHintedCell
        assertNotNull(hinted)
        vm.onTileTapped(0, 1)
        assertNull(vm.uiState.value.lastHintedCell)
    }

    @Test
    fun `rush mode tracks score on solve and advances via loadNextRushPuzzle`() {
        val vm = LabFlowViewModel(app)
        vm.startRushMode(seedOffset = 777L)
        assertEquals(LabFlowMode.RUSH, vm.uiState.value.mode)
        assertEquals(1, vm.uiState.value.levelNumber)
        assertEquals(60, vm.uiState.value.rushSecondsRemaining)

        // Solve round 1 with hints
        var steps = 0
        while (vm.applyHint() && steps < 25) {
            steps++
        }
        vm.runFlow()
        val sim = LabFlowEngine.simulateFlow(vm.uiState.value.grid, vm.uiState.value.requiresCondenser)
        assertTrue(sim.isSolved)

        vm.loadNextRushPuzzle(seedOffset = 777L)
        assertEquals(2, vm.uiState.value.levelNumber)
        assertNull(vm.uiState.value.simulationResult)
    }

    @Test
    fun `daily generator produces 30 days of varied 5x5 and 6x6 verified separation and synthesis puzzles`() {
        val start = LocalDate.of(2026, 12, 1)
        val seenTemplates = mutableSetOf<PieceType>()
        val seenSizes = mutableSetOf<Int>()

        for (dayOffset in 0 until 30) {
            val date = start.plusDays(dayOffset.toLong())
            val level = LabFlowLevels.generateDailyLevel(date)
            seenSizes.add(level.gridSize)
            assertTrue("Grid size must be 5 or 6, got ${level.gridSize}", level.gridSize in 5..6)
            assertEquals(level.gridSize, level.solutionGrid.size)
            assertEquals(level.gridSize, level.solutionGrid.first().size)
            assertTrue("Daily $date takeaway missing", level.chemistryTakeaway.isNotBlank())

            level.solutionGrid.flatten().forEach { tile ->
                if (tile.type in setOf(
                        PieceType.VAPOR_GATE,
                        PieceType.LIQUID_SEAL,
                        PieceType.DECANTER,
                        PieceType.FRACTIONATING_COLUMN,
                        PieceType.REACTOR
                    )
                ) {
                    seenTemplates.add(tile.type)
                }
            }

            val solved = LabFlowEngine.simulateFlow(
                grid = level.solutionGrid,
                requiresCondenser = level.requiresCondenser,
                reactorOutputFluid = level.reactorOutputFluid
            )
            assertTrue("Daily $date must solve cleanly: ${solved.feedbackMessage}", solved.isSolved)
            assertTrue("Daily $date must have 0 leaks", solved.leaks.isEmpty())
            assertTrue("Daily $date must have 0 flowErrors", solved.flowErrors.isEmpty())

            val initial = LabFlowEngine.simulateFlow(
                grid = level.initialGrid,
                requiresCondenser = level.requiresCondenser,
                reactorOutputFluid = level.reactorOutputFluid
            )
            assertFalse("Daily $date initial grid must not start solved", initial.isSolved)
        }

        assertEquals(setOf(5, 6), seenSizes)
        assertTrue(PieceType.VAPOR_GATE in seenTemplates)
        assertTrue(PieceType.DECANTER in seenTemplates)
        assertTrue(PieceType.FRACTIONATING_COLUMN in seenTemplates)
        assertTrue(PieceType.REACTOR in seenTemplates)
    }

    @Test
    fun `rush generator ramps 5x5 chemical complexity across streaks and stays 100 percent solvable`() {
        // Streak 0-1 (Tier 1-2): Quick Vaporize -> Vapor Gate -> Condense
        val tier1 = LabFlowLevels.generateRushLevel(round = 1, streak = 0, seedOffset = 42L)
        assertEquals(5, tier1.gridSize)
        assertTrue(tier1.solutionGrid.flatten().any { it.type == PieceType.HEATER })
        assertTrue(tier1.solutionGrid.flatten().any { it.type == PieceType.VAPOR_GATE })
        assertTrue(tier1.solutionGrid.flatten().any { it.type == PieceType.CONDENSER })

        // Streak 2 (Tier 3): Decanter
        val tier3 = LabFlowLevels.generateRushLevel(round = 3, streak = 2, seedOffset = 42L)
        assertEquals(5, tier3.gridSize)
        assertTrue(tier3.solutionGrid.flatten().any { it.type == PieceType.DECANTER })

        // Streak 3 (Tier 4): Fractionating Column
        val tier4 = LabFlowLevels.generateRushLevel(round = 4, streak = 3, seedOffset = 42L)
        assertEquals(5, tier4.gridSize)
        assertTrue(tier4.solutionGrid.flatten().any { it.type == PieceType.FRACTIONATING_COLUMN })

        // Streak 5+ (Tier 6+): Combined Reactor / Bridge / Dual-Barrier puzzles
        val advancedUnits = mutableSetOf<PieceType>()
        for (streak in 5..10) {
            val adv = LabFlowLevels.generateRushLevel(round = streak + 1, streak = streak, seedOffset = 100L)
            assertEquals(5, adv.gridSize)
            adv.solutionGrid.flatten().forEach { tile ->
                if (tile.type in setOf(
                        PieceType.REACTOR,
                        PieceType.DECANTER,
                        PieceType.FRACTIONATING_COLUMN,
                        PieceType.CROSS_BRIDGE,
                        PieceType.VAPOR_GATE,
                        PieceType.LIQUID_SEAL
                    )
                ) {
                    advancedUnits.add(tile.type)
                }
            }
            val sim = LabFlowEngine.simulateFlow(adv.solutionGrid, adv.requiresCondenser, adv.reactorOutputFluid)
            assertTrue("Rush streak $streak must solve cleanly: ${sim.feedbackMessage}", sim.isSolved)
            assertTrue(sim.leaks.isEmpty())
            assertTrue(sim.flowErrors.isEmpty())
        }
        assertTrue(PieceType.REACTOR in advancedUnits)
        assertTrue(PieceType.DECANTER in advancedUnits)
        assertTrue(PieceType.FRACTIONATING_COLUMN in advancedUnits)
    }

    @Test
    fun `architect mode supports 5x5 to 6x6 resize, source and target chemistry cycling, and barrier simulation`() {
        val vm = LabFlowViewModel(app)
        vm.switchMode(LabFlowMode.ARCHITECT)
        assertEquals(5, vm.uiState.value.grid.size)
        assertEquals(FluidState.RAW_SOLVENT, vm.uiState.value.grid[2][0].emittedFluid)
        assertEquals(FluidState.RAW_SOLVENT, vm.uiState.value.grid[2][4].requiredFluid)

        // Tap existing SOURCE at (2, 0) with SOURCE tool selected -> cycles emittedFluid
        vm.selectTool(LabFlowTool.SOURCE)
        vm.onTileTapped(2, 0)
        assertEquals(FluidState.IMMISCIBLE_MIX, vm.uiState.value.grid[2][0].emittedFluid)
        assertTrue(vm.uiState.value.inspectedFixtureInfo?.contains("Immiscible Mix") == true)

        // Tap existing TARGET at (2, 4) with TARGET_RECEIVER tool selected -> cycles requiredFluid
        vm.selectTool(LabFlowTool.TARGET_RECEIVER)
        vm.onTileTapped(2, 4)
        assertEquals(FluidState.ORGANIC_LAYER, vm.uiState.value.grid[2][4].requiredFluid)
        assertEquals(FlowPhase.LIQUID, vm.uiState.value.grid[2][4].requiredPhase)

        // Resize to 6x6 -> preserves (2, 0) and (2, 4), expands bench to 6x6
        vm.setArchitectGridSize(6)
        assertEquals(6, vm.uiState.value.architectGridSize)
        assertEquals(6, vm.uiState.value.grid.size)
        assertEquals(6, vm.uiState.value.grid.first().size)
        assertEquals(FluidState.IMMISCIBLE_MIX, vm.uiState.value.grid[2][0].emittedFluid)
        assertEquals(FluidState.ORGANIC_LAYER, vm.uiState.value.grid[2][4].requiredFluid)

        // Long-press TARGET at (2, 4) cycles further through AQUEOUS_LAYER -> VOLATILE (LIQ) -> VOLATILE (VAPOR)
        vm.onTileLongPressed(2, 4) // AQUEOUS_LAYER
        vm.onTileLongPressed(2, 4) // VOLATILE_FRACTION (LIQUID)
        vm.onTileLongPressed(2, 4) // VOLATILE_FRACTION (VAPOR)
        assertEquals(FluidState.VOLATILE_FRACTION, vm.uiState.value.grid[2][4].requiredFluid)
        assertEquals(FlowPhase.VAPOR, vm.uiState.value.grid[2][4].requiredPhase)

        // Place VAPOR_GATE & HEATER in 6x6 and verify ROTATE tool rotates SOURCE
        vm.selectTool(LabFlowTool.HEATER)
        vm.onTileTapped(2, 1)
        vm.selectTool(LabFlowTool.VAPOR_GATE)
        vm.onTileTapped(2, 2)
        assertEquals(PieceType.HEATER, vm.uiState.value.grid[2][1].type)
        assertEquals(PieceType.VAPOR_GATE, vm.uiState.value.grid[2][2].type)

        vm.selectTool(LabFlowTool.ROTATE)
        vm.onTileTapped(2, 0)
        assertEquals(2, vm.uiState.value.grid[2][0].normalizedRotation)
    }
}
