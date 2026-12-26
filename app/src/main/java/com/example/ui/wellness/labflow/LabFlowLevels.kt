package com.example.ui.wellness.labflow

import java.time.LocalDate
import kotlin.math.abs
import kotlin.random.Random

data class LabFlowLevel(
    val levelNumber: Int,
    val title: String,
    val subtitle: String,
    val requiresCondenser: Boolean,
    val parMoves: Int,
    val availablePieces: List<PieceType>,
    val pieceLimits: Map<PieceType, Int> = emptyMap(),
    val initialGrid: List<List<Tile>>,
    val solutionGrid: List<List<Tile>>,
    val gridSize: Int = 5,
    val reactorOutputFluid: FluidState = FluidState.SYNTHESIS_PRODUCT,
    val chemistryTakeaway: String = ""
)

object LabFlowLevels {

    const val GRID_SIZE = 5

    val campaignLevels: List<LabFlowLevel> by lazy { buildCampaignLevels() }

    fun getCampaignLevel(levelNumber: Int): LabFlowLevel {
        return campaignLevels.getOrNull(levelNumber - 1) ?: campaignLevels.first()
    }

    fun verifyAllCampaignLevels(): Boolean {
        return campaignLevels.all { level ->
            val res = LabFlowEngine.simulateFlow(
                grid = level.solutionGrid,
                requiresCondenser = level.requiresCondenser,
                reactorOutputFluid = level.reactorOutputFluid
            )
            res.isSolved && res.leaks.isEmpty() && res.flowErrors.isEmpty()
        }
    }

    fun generateDailyLevel(date: LocalDate = LocalDate.now()): LabFlowLevel {
        val epochDay = date.toEpochDay()
        val seed = epochDay * 31_337L + 17L
        val rng = Random(seed)
        val templateIdx = (((epochDay % 4L) + 4L) % 4L).toInt()
        val gridSize = if ((((epochDay / 4L) + templateIdx) % 2L + 2L) % 2L == 0L) 5 else 6

        return when (templateIdx) {
            0 -> generateDistillBarrierLevel(
                seed = seed,
                levelNumber = 0,
                title = "Daily Distillation ($date)",
                subtitle = "Vaporize solvent to cross the Vapor Membrane, then condense before the Liquid Trap",
                gridSize = gridSize,
                includeLiquidSeal = true,
                rng = rng,
                chemistryTakeaway = "Daily Synthesis: vapor crosses hydrophobic membranes while condensed liquid passes traps."
            )
            1 -> generateDecanterProceduralLevel(
                seed = seed,
                levelNumber = 0,
                title = "Daily Extraction ($date)",
                subtitle = "Split Immiscible Mix in the Separatory Funnel and route Organic & Aqueous cleanly",
                gridSize = gridSize,
                includeBridgeOrGate = true,
                rng = rng,
                chemistryTakeaway = "Daily Extraction: density separation isolates organic and aqueous phases without mixing."
            )
            2 -> generateFractionalProceduralLevel(
                seed = seed,
                levelNumber = 0,
                title = "Daily Fractionation ($date)",
                subtitle = "Heat Binary Mix before the Column, condense Volatile Vapor, and seal Heavy liquid",
                gridSize = gridSize,
                includeBarriers = true,
                rng = rng,
                chemistryTakeaway = "Daily Fractionation: overhead volatile vapor condenses separately from heavy bottoms."
            )
            else -> generateSynthesisProceduralLevel(
                seed = seed,
                levelNumber = 0,
                title = "Daily Synthesis ($date)",
                subtitle = "Combine Reagent A & B in the Reactor and pass phase-selective containment",
                gridSize = gridSize,
                rng = rng,
                chemistryTakeaway = "Daily Synthesis: controlled two-reagent mixing yields pure product behind phase barriers."
            )
        }
    }

    fun generateRushLevel(
        round: Int,
        streak: Int = (round - 1).coerceAtLeast(0),
        seedOffset: Long = System.nanoTime()
    ): LabFlowLevel {
        val effectiveTier = maxOf(round, streak + 1)
        val seed = seedOffset + round * 997L + streak * 313L
        val rng = Random(seed)

        return when {
            effectiveTier <= 2 -> {
                generateDistillBarrierLevel(
                    seed = seed,
                    levelNumber = round,
                    title = "Rush Round $round",
                    subtitle = "Quick Distillation: vaporize past the Vapor Membrane, then condense to collect",
                    gridSize = 5,
                    includeLiquidSeal = false,
                    rng = rng,
                    chemistryTakeaway = "Rapid distillation keeps vapor above membranes and liquid at the flask."
                )
            }
            effectiveTier <= 5 -> {
                if (effectiveTier % 2 == 1) {
                    generateDecanterProceduralLevel(
                        seed = seed,
                        levelNumber = round,
                        title = "Rush Round $round",
                        subtitle = "Fast Extraction: orient the Separatory Funnel for Organic & Aqueous receivers",
                        gridSize = 5,
                        includeBridgeOrGate = false,
                        rng = rng,
                        chemistryTakeaway = "Fast decantation routes organic and aqueous phases to matched receivers."
                    )
                } else {
                    generateFractionalProceduralLevel(
                        seed = seed,
                        levelNumber = round,
                        title = "Rush Round $round",
                        subtitle = "Fractional Rush: heat Binary Mix before the Column and condense Volatile cut",
                        gridSize = 5,
                        includeBarriers = false,
                        rng = rng,
                        chemistryTakeaway = "Preheating feedstock before the column splits volatile vapor from heavy liquid."
                    )
                }
            }
            else -> {
                when (effectiveTier % 3) {
                    0 -> generateSynthesisProceduralLevel(
                        seed = seed,
                        levelNumber = round,
                        title = "Rush Round $round",
                        subtitle = "Synthesis Rush: feed Reagent A & B into the Reactor and clear the barrier",
                        gridSize = 5,
                        rng = rng,
                        chemistryTakeaway = "Dual-stream synthesis demands clean routing into both reactor ports."
                    )
                    1 -> generateDecanterProceduralLevel(
                        seed = seed,
                        levelNumber = round,
                        title = "Rush Round $round",
                        subtitle = "Advanced Extraction: separate phases cleanly across bridges or phase barriers",
                        gridSize = 5,
                        includeBridgeOrGate = true,
                        rng = rng,
                        chemistryTakeaway = "Combining decantation with bridges or vapor gates prevents cross-contamination."
                    )
                    else -> generateFractionalProceduralLevel(
                        seed = seed,
                        levelNumber = round,
                        title = "Rush Round $round",
                        subtitle = "Dual-Barrier Column: heat, fractionate, and match both Vapor & Liquid barriers",
                        gridSize = 5,
                        includeBarriers = true,
                        rng = rng,
                        chemistryTakeaway = "Keeping volatile overhead as vapor until past the membrane maximizes separation."
                    )
                }
            }
        }
    }

    fun createArchitectStarterGrid(gridSize: Int = GRID_SIZE): List<List<Tile>> {
        val clampedSize = gridSize.coerceIn(5, 6)
        val grid = MutableList(clampedSize) { r ->
            MutableList(clampedSize) { c ->
                Tile(row = r, col = c, type = PieceType.EMPTY, isFixed = false)
            }
        }
        grid[2][0] = Tile(
            row = 2,
            col = 0,
            type = PieceType.SOURCE,
            rotation = 1,
            isFixed = false,
            emittedFluid = FluidState.RAW_SOLVENT,
            emittedPhase = FlowPhase.LIQUID
        )
        grid[2][clampedSize - 1] = Tile(
            row = 2,
            col = clampedSize - 1,
            type = PieceType.TARGET,
            rotation = 3,
            isFixed = false,
            requiredFluid = FluidState.RAW_SOLVENT,
            requiredPhase = FlowPhase.LIQUID
        )
        return grid.map { it.toList() }
    }

    private fun buildCampaignLevels(): List<LabFlowLevel> {
        val distillPieces = listOf(PieceType.STRAIGHT, PieceType.CORNER, PieceType.HEATER, PieceType.CONDENSER)
        val decanterPieces = listOf(PieceType.STRAIGHT, PieceType.CORNER, PieceType.DECANTER)
        val extractDistillPieces = listOf(
            PieceType.STRAIGHT,
            PieceType.CORNER,
            PieceType.DECANTER,
            PieceType.HEATER,
            PieceType.CONDENSER
        )
        val columnPieces = listOf(
            PieceType.STRAIGHT,
            PieceType.CORNER,
            PieceType.HEATER,
            PieceType.FRACTIONATING_COLUMN,
            PieceType.CONDENSER
        )
        val decanterBridgePieces = listOf(
            PieceType.STRAIGHT,
            PieceType.CORNER,
            PieceType.DECANTER,
            PieceType.CROSS_BRIDGE
        )
        val reactorDistillPieces = listOf(
            PieceType.STRAIGHT,
            PieceType.CORNER,
            PieceType.REACTOR,
            PieceType.HEATER,
            PieceType.CONDENSER
        )
        val columnBridgePieces = listOf(
            PieceType.STRAIGHT,
            PieceType.CORNER,
            PieceType.HEATER,
            PieceType.FRACTIONATING_COLUMN,
            PieceType.CROSS_BRIDGE,
            PieceType.CONDENSER
        )
        val workupPieces = listOf(
            PieceType.STRAIGHT,
            PieceType.CORNER,
            PieceType.REACTOR,
            PieceType.DECANTER,
            PieceType.CROSS_BRIDGE
        )
        val grandPlantPieces = listOf(
            PieceType.STRAIGHT,
            PieceType.CORNER,
            PieceType.HEATER,
            PieceType.FRACTIONATING_COLUMN,
            PieceType.CONDENSER,
            PieceType.CROSS_BRIDGE,
            PieceType.REACTOR
        )

        val levels = listOf(
            // Level 1: Simple Distillation (5x5) — Vaporize -> Vapor Gate -> Condense
            makeCampaignLevel(
                number = 1,
                title = "Simple Distillation",
                subtitle = "Heat raw solvent into vapor to cross the Vapor Membrane, then condense back to liquid",
                requiresCondenser = true,
                parMoves = 7,
                gridSize = 5,
                pieces = distillPieces,
                chemistryTakeaway = "Vaporization lets solvent cross a vapor-only membrane before condensation recovers pure liquid.",
                solutionTiles = listOf(
                    Tile(1, 0, PieceType.SOURCE, rotation = 2, isFixed = true, emittedFluid = FluidState.RAW_SOLVENT, emittedPhase = FlowPhase.LIQUID),
                    Tile(2, 0, PieceType.CORNER, rotation = 0),
                    Tile(2, 1, PieceType.HEATER, rotation = 0),
                    Tile(2, 2, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                    Tile(2, 3, PieceType.CONDENSER, rotation = 0),
                    Tile(2, 4, PieceType.CORNER, rotation = 2),
                    Tile(3, 4, PieceType.TARGET, rotation = 0, isFixed = true, requiredFluid = FluidState.RAW_SOLVENT, requiredPhase = FlowPhase.LIQUID),
                    Tile(0, 2, PieceType.BLOCKED, isFixed = true),
                    Tile(1, 2, PieceType.BLOCKED, isFixed = true),
                    Tile(3, 2, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 2, PieceType.BLOCKED, isFixed = true)
                )
            ),

            // Level 2: Thermal Detour (5x5) — Vapor Gate + Liquid Seal in series
            makeCampaignLevel(
                number = 2,
                title = "Thermal Detour",
                subtitle = "Vaporize for the Vapor Membrane, then condense BEFORE crossing the Liquid Trap",
                requiresCondenser = true,
                parMoves = 11,
                gridSize = 5,
                pieces = distillPieces,
                chemistryTakeaway = "Phase barriers work in series: vapor crosses membranes, while condensed liquid passes traps.",
                solutionTiles = listOf(
                    Tile(0, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.RAW_SOLVENT, emittedPhase = FlowPhase.LIQUID),
                    Tile(0, 1, PieceType.HEATER, rotation = 0),
                    Tile(0, 2, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                    Tile(0, 3, PieceType.CORNER, rotation = 2),
                    Tile(1, 3, PieceType.CONDENSER, rotation = 1),
                    Tile(2, 3, PieceType.CORNER, rotation = 3),
                    Tile(2, 2, PieceType.CORNER, rotation = 1),
                    Tile(3, 2, PieceType.LIQUID_SEAL, rotation = 1, isFixed = true),
                    Tile(4, 2, PieceType.CORNER, rotation = 0),
                    Tile(4, 3, PieceType.STRAIGHT, rotation = 0),
                    Tile(4, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.RAW_SOLVENT, requiredPhase = FlowPhase.LIQUID),
                    Tile(1, 2, PieceType.BLOCKED, isFixed = true),
                    Tile(3, 0, PieceType.BLOCKED, isFixed = true),
                    Tile(3, 1, PieceType.BLOCKED, isFixed = true),
                    Tile(3, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(3, 4, PieceType.BLOCKED, isFixed = true)
                )
            ),

            // Level 3: Liquid-Liquid Decantation (5x5)
            makeCampaignLevel(
                number = 3,
                title = "Liquid-Liquid Decantation",
                subtitle = "Orient the Separatory Funnel to deliver Organic (green) and Aqueous (cyan) layers",
                requiresCondenser = false,
                parMoves = 11,
                gridSize = 5,
                pieces = decanterPieces,
                chemistryTakeaway = "Immiscible organic and aqueous phases separate cleanly by density in a separatory funnel.",
                solutionTiles = listOf(
                    Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.IMMISCIBLE_MIX, emittedPhase = FlowPhase.LIQUID),
                    Tile(2, 1, PieceType.DECANTER, rotation = 3),
                    // Organic branch (TOP of 2,1) -> Target A
                    Tile(1, 1, PieceType.CORNER, rotation = 1),
                    Tile(1, 2, PieceType.STRAIGHT, rotation = 0),
                    Tile(1, 3, PieceType.STRAIGHT, rotation = 0),
                    Tile(1, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.ORGANIC_LAYER, requiredPhase = FlowPhase.LIQUID),
                    // Aqueous branch (RIGHT of 2,1) -> Target B
                    Tile(2, 2, PieceType.CORNER, rotation = 2),
                    Tile(3, 2, PieceType.CORNER, rotation = 0),
                    Tile(3, 3, PieceType.STRAIGHT, rotation = 0),
                    Tile(3, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.AQUEOUS_LAYER, requiredPhase = FlowPhase.LIQUID),
                    Tile(0, 1, PieceType.BLOCKED, isFixed = true),
                    Tile(2, 4, PieceType.BLOCKED, isFixed = true),
                    Tile(3, 1, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 3, PieceType.BLOCKED, isFixed = true)
                )
            ),

            // Level 4: Extract & Distill (5x5) — Decant + Selective Vaporization of Organic branch
            makeCampaignLevel(
                number = 4,
                title = "Extract & Distill",
                subtitle = "Route Aqueous directly, and vaporize then condense only the Organic branch past the Membrane",
                requiresCondenser = true,
                parMoves = 10,
                gridSize = 5,
                pieces = extractDistillPieces,
                chemistryTakeaway = "Liquid extraction lets you isolate and selectively distill a single organic phase.",
                solutionTiles = listOf(
                    Tile(0, 1, PieceType.SOURCE, rotation = 2, isFixed = true, emittedFluid = FluidState.IMMISCIBLE_MIX, emittedPhase = FlowPhase.LIQUID),
                    Tile(1, 1, PieceType.DECANTER, rotation = 0),
                    // Aqueous branch (BOTTOM of 1,1) -> direct to Target A
                    Tile(2, 1, PieceType.STRAIGHT, rotation = 1),
                    Tile(3, 1, PieceType.CORNER, rotation = 0),
                    Tile(3, 2, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.AQUEOUS_LAYER, requiredPhase = FlowPhase.LIQUID),
                    // Organic branch (RIGHT of 1,1) -> Heater -> Vapor Gate -> Condenser -> Target B
                    Tile(1, 2, PieceType.HEATER, rotation = 0),
                    Tile(1, 3, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                    Tile(1, 4, PieceType.CORNER, rotation = 2),
                    Tile(2, 4, PieceType.CONDENSER, rotation = 1),
                    Tile(3, 4, PieceType.TARGET, rotation = 0, isFixed = true, requiredFluid = FluidState.ORGANIC_LAYER, requiredPhase = FlowPhase.LIQUID),
                    Tile(0, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(2, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 3, PieceType.BLOCKED, isFixed = true)
                )
            ),

            // Level 5: Fractional Distillation (5x5) — Heat BEFORE Column -> Condense Volatile, route Heavy
            makeCampaignLevel(
                number = 5,
                title = "Fractional Distillation",
                subtitle = "Heat the Binary Mix BEFORE entering the Column, then condense Volatile Vapor overhead",
                requiresCondenser = true,
                parMoves = 9,
                gridSize = 5,
                pieces = columnPieces,
                chemistryTakeaway = "Fractional distillation separates volatile overhead vapor and heavy bottoms by boiling point.",
                solutionTiles = listOf(
                    Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.BINARY_DISTILL_MIX, emittedPhase = FlowPhase.LIQUID),
                    Tile(2, 1, PieceType.HEATER, rotation = 0),
                    Tile(2, 2, PieceType.FRACTIONATING_COLUMN, rotation = 0),
                    // Volatile vapor (TOP of 2,2) -> Condenser -> Target A
                    Tile(1, 2, PieceType.CORNER, rotation = 1),
                    Tile(1, 3, PieceType.CONDENSER, rotation = 0),
                    Tile(1, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.VOLATILE_FRACTION, requiredPhase = FlowPhase.LIQUID),
                    // Heavy liquid (BOTTOM of 2,2) -> Target B
                    Tile(3, 2, PieceType.CORNER, rotation = 0),
                    Tile(3, 3, PieceType.STRAIGHT, rotation = 0),
                    Tile(3, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.HEAVY_FRACTION, requiredPhase = FlowPhase.LIQUID),
                    Tile(0, 1, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 1, PieceType.BLOCKED, isFixed = true),
                    Tile(2, 4, PieceType.BLOCKED, isFixed = true)
                )
            ),

            // Level 6: Overpass Crossover (5x5) — Separated phases cross cleanly via Bridge
            makeCampaignLevel(
                number = 6,
                title = "Overpass Crossover",
                subtitle = "Decant the mixture and cross Organic & Aqueous streams via an Overpass Bridge without mixing",
                requiresCondenser = false,
                parMoves = 12,
                gridSize = 5,
                pieces = decanterBridgePieces,
                chemistryTakeaway = "Overpass glass bridges route separated phases across one another with zero cross-contamination.",
                solutionTiles = listOf(
                    Tile(0, 2, PieceType.SOURCE, rotation = 2, isFixed = true, emittedFluid = FluidState.IMMISCIBLE_MIX, emittedPhase = FlowPhase.LIQUID),
                    Tile(1, 2, PieceType.DECANTER, rotation = 0),
                    // Aqueous vertical lane (BOTTOM of 1,2 -> Bridge V -> Target B on right)
                    Tile(2, 2, PieceType.CROSS_BRIDGE, rotation = 0),
                    Tile(3, 2, PieceType.CORNER, rotation = 0),
                    Tile(3, 3, PieceType.STRAIGHT, rotation = 0),
                    Tile(3, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.AQUEOUS_LAYER, requiredPhase = FlowPhase.LIQUID),
                    // Organic horizontal lane (RIGHT of 1,2 -> curves under -> Bridge H -> Target A on left)
                    Tile(1, 3, PieceType.CORNER, rotation = 2),
                    Tile(2, 3, PieceType.CORNER, rotation = 3),
                    Tile(2, 1, PieceType.STRAIGHT, rotation = 0),
                    Tile(2, 0, PieceType.TARGET, rotation = 1, isFixed = true, requiredFluid = FluidState.ORGANIC_LAYER, requiredPhase = FlowPhase.LIQUID),
                    Tile(0, 0, PieceType.BLOCKED, isFixed = true),
                    Tile(0, 4, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 2, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 4, PieceType.BLOCKED, isFixed = true)
                )
            ),

            // Level 7: Bimolecular Synthesis (5x5) — Reagent A + B -> Reactor -> Heater -> Vapor Gate -> Condenser
            makeCampaignLevel(
                number = 7,
                title = "Bimolecular Synthesis",
                subtitle = "Combine Reagent A & Reagent B in the Reactor, then vapor-distill past the Membrane",
                requiresCondenser = true,
                parMoves = 14,
                gridSize = 5,
                pieces = reactorDistillPieces,
                chemistryTakeaway = "Synthesizing two reagents in a reactor creates a new product ready for downstream distillation.",
                solutionTiles = listOf(
                    Tile(0, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_A, emittedPhase = FlowPhase.LIQUID),
                    Tile(4, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_B, emittedPhase = FlowPhase.LIQUID),
                    Tile(0, 1, PieceType.CORNER, rotation = 2),
                    Tile(1, 1, PieceType.STRAIGHT, rotation = 1),
                    Tile(4, 1, PieceType.CORNER, rotation = 3),
                    Tile(3, 1, PieceType.STRAIGHT, rotation = 1),
                    Tile(2, 1, PieceType.REACTOR, rotation = 0),
                    Tile(2, 2, PieceType.HEATER, rotation = 0),
                    Tile(2, 3, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                    Tile(2, 4, PieceType.CORNER, rotation = 2),
                    Tile(3, 4, PieceType.CONDENSER, rotation = 1),
                    Tile(4, 4, PieceType.TARGET, rotation = 0, isFixed = true, requiredFluid = FluidState.SYNTHESIS_PRODUCT, requiredPhase = FlowPhase.LIQUID),
                    Tile(0, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(1, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(3, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 3, PieceType.BLOCKED, isFixed = true)
                )
            ),

            // Level 8: Double Phase-Shift (5x5) — Keep Volatile as VAPOR through Gate BEFORE Condenser while Heavy crosses Trap
            makeCampaignLevel(
                number = 8,
                title = "Double Phase-Shift",
                subtitle = "Keep Volatile Vapor uncondensed across the Membrane before cooling, and send Heavy through the Trap",
                requiresCondenser = true,
                parMoves = 14,
                gridSize = 5,
                pieces = columnPieces,
                chemistryTakeaway = "Placement order matters: always keep distillate as vapor until after passing a vapor membrane.",
                solutionTiles = listOf(
                    Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.BINARY_DISTILL_MIX, emittedPhase = FlowPhase.LIQUID),
                    Tile(2, 1, PieceType.HEATER, rotation = 0),
                    Tile(2, 2, PieceType.FRACTIONATING_COLUMN, rotation = 0),
                    // Volatile vapor (TOP of 2,2) -> Vapor Gate -> Condenser -> Target A
                    Tile(1, 2, PieceType.STRAIGHT, rotation = 1),
                    Tile(0, 2, PieceType.CORNER, rotation = 1),
                    Tile(0, 3, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                    Tile(0, 4, PieceType.CORNER, rotation = 2),
                    Tile(1, 4, PieceType.CONDENSER, rotation = 1),
                    Tile(2, 4, PieceType.TARGET, rotation = 0, isFixed = true, requiredFluid = FluidState.VOLATILE_FRACTION, requiredPhase = FlowPhase.LIQUID),
                    // Heavy liquid (BOTTOM of 2,2) -> Liquid Seal -> Target B
                    Tile(3, 2, PieceType.CORNER, rotation = 0),
                    Tile(3, 3, PieceType.LIQUID_SEAL, rotation = 0, isFixed = true),
                    Tile(3, 4, PieceType.CORNER, rotation = 2),
                    Tile(4, 4, PieceType.TARGET, rotation = 0, isFixed = true, requiredFluid = FluidState.HEAVY_FRACTION, requiredPhase = FlowPhase.LIQUID),
                    Tile(1, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(2, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(0, 0, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 0, PieceType.BLOCKED, isFixed = true)
                )
            ),

            // Level 9: Heated Fractional Crossover (6x6)
            makeCampaignLevel(
                number = 9,
                title = "Fractional Crossover",
                subtitle = "Heat & fractionate, cross Volatile Vapor over Heavy Liquid via Bridge, then condense to collect",
                requiresCondenser = true,
                parMoves = 18,
                gridSize = 6,
                pieces = columnBridgePieces,
                chemistryTakeaway = "An overpass bridge lets vapor and liquid streams cross safely while preserving their distinct phases.",
                solutionTiles = listOf(
                    Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.BINARY_DISTILL_MIX, emittedPhase = FlowPhase.LIQUID),
                    Tile(2, 1, PieceType.HEATER, rotation = 0),
                    Tile(2, 2, PieceType.FRACTIONATING_COLUMN, rotation = 0),
                    // Volatile vapor (TOP of 2,2) -> Vapor Gate -> Bridge V -> Condenser -> Target A (bottom-right)
                    Tile(1, 2, PieceType.STRAIGHT, rotation = 1),
                    Tile(0, 2, PieceType.CORNER, rotation = 1),
                    Tile(0, 3, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                    Tile(0, 4, PieceType.CORNER, rotation = 2),
                    Tile(1, 4, PieceType.STRAIGHT, rotation = 1),
                    Tile(2, 4, PieceType.STRAIGHT, rotation = 1),
                    Tile(3, 4, PieceType.CROSS_BRIDGE, rotation = 0),
                    Tile(4, 4, PieceType.CONDENSER, rotation = 1),
                    Tile(5, 4, PieceType.CORNER, rotation = 0),
                    Tile(5, 5, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.VOLATILE_FRACTION, requiredPhase = FlowPhase.LIQUID),
                    // Heavy liquid (BOTTOM of 2,2) -> Liquid Trap -> Bridge H -> Target B (top-right)
                    Tile(3, 2, PieceType.CORNER, rotation = 0),
                    Tile(3, 3, PieceType.LIQUID_SEAL, rotation = 0, isFixed = true),
                    Tile(3, 5, PieceType.CORNER, rotation = 3),
                    Tile(2, 5, PieceType.STRAIGHT, rotation = 1),
                    Tile(1, 5, PieceType.TARGET, rotation = 2, isFixed = true, requiredFluid = FluidState.HEAVY_FRACTION, requiredPhase = FlowPhase.LIQUID),
                    Tile(1, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(2, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(5, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(0, 0, PieceType.BLOCKED, isFixed = true),
                    Tile(5, 0, PieceType.BLOCKED, isFixed = true)
                )
            ),

            // Level 10: Reaction Workup & Decant (6x6)
            makeCampaignLevel(
                number = 10,
                title = "Reaction Workup & Decant",
                subtitle = "Synthesize Reagents A & B into crude mix, decant layers, and cross over to opposite receivers",
                requiresCondenser = false,
                parMoves = 20,
                gridSize = 6,
                pieces = workupPieces,
                reactorOutputFluid = FluidState.IMMISCIBLE_MIX,
                chemistryTakeaway = "Post-reaction extraction isolates desired organic products from aqueous salt byproducts.",
                solutionTiles = listOf(
                    Tile(1, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_A, emittedPhase = FlowPhase.LIQUID),
                    Tile(3, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_B, emittedPhase = FlowPhase.LIQUID),
                    Tile(1, 1, PieceType.CORNER, rotation = 2),
                    Tile(3, 1, PieceType.CORNER, rotation = 3),
                    Tile(2, 1, PieceType.REACTOR, rotation = 0),
                    Tile(2, 2, PieceType.DECANTER, rotation = 3),
                    // Aqueous (RIGHT of 2,2) -> Bridge V -> Target B (bottom-right)
                    Tile(2, 3, PieceType.CORNER, rotation = 2),
                    Tile(3, 3, PieceType.CROSS_BRIDGE, rotation = 0),
                    Tile(4, 3, PieceType.CORNER, rotation = 0),
                    Tile(4, 4, PieceType.STRAIGHT, rotation = 0),
                    Tile(4, 5, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.AQUEOUS_LAYER, requiredPhase = FlowPhase.LIQUID),
                    // Organic (TOP of 2,2) -> loops around -> Bridge H -> Target A (bottom-left)
                    Tile(1, 2, PieceType.CORNER, rotation = 1),
                    Tile(1, 3, PieceType.STRAIGHT, rotation = 0),
                    Tile(1, 4, PieceType.CORNER, rotation = 2),
                    Tile(2, 4, PieceType.STRAIGHT, rotation = 1),
                    Tile(3, 4, PieceType.CORNER, rotation = 3),
                    Tile(3, 2, PieceType.CORNER, rotation = 1),
                    Tile(4, 2, PieceType.CORNER, rotation = 3),
                    Tile(4, 1, PieceType.TARGET, rotation = 1, isFixed = true, requiredFluid = FluidState.ORGANIC_LAYER, requiredPhase = FlowPhase.LIQUID),
                    Tile(0, 2, PieceType.BLOCKED, isFixed = true),
                    Tile(2, 0, PieceType.BLOCKED, isFixed = true),
                    Tile(5, 2, PieceType.BLOCKED, isFixed = true),
                    Tile(5, 3, PieceType.BLOCKED, isFixed = true),
                    Tile(2, 5, PieceType.BLOCKED, isFixed = true)
                )
            ),

            // Level 11: Vapor-Phase Feed Synthesis (6x6)
            makeCampaignLevel(
                number = 11,
                title = "Vapor-Feed Synthesis",
                subtitle = "Distill Reagent A past the Vapor Membrane, react with Reagent B, and exit via the Liquid Trap",
                requiresCondenser = true,
                parMoves = 16,
                gridSize = 6,
                pieces = reactorDistillPieces,
                chemistryTakeaway = "Volatile reactants moved across vapor membranes must condense before liquid-phase synthesis.",
                solutionTiles = listOf(
                    Tile(0, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_A, emittedPhase = FlowPhase.LIQUID),
                    Tile(0, 1, PieceType.HEATER, rotation = 0),
                    Tile(0, 2, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                    Tile(0, 3, PieceType.CONDENSER, rotation = 0),
                    Tile(0, 4, PieceType.CORNER, rotation = 2),
                    Tile(1, 4, PieceType.CORNER, rotation = 3),
                    Tile(1, 3, PieceType.CORNER, rotation = 1),
                    // Reagent B -> Reactor BOTTOM
                    Tile(4, 1, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_B, emittedPhase = FlowPhase.LIQUID),
                    Tile(4, 2, PieceType.STRAIGHT, rotation = 0),
                    Tile(4, 3, PieceType.CORNER, rotation = 3),
                    Tile(3, 3, PieceType.STRAIGHT, rotation = 1),
                    // Reactor -> Liquid Seal -> Target
                    Tile(2, 3, PieceType.REACTOR, rotation = 0),
                    Tile(2, 4, PieceType.LIQUID_SEAL, rotation = 0, isFixed = true),
                    Tile(2, 5, PieceType.CORNER, rotation = 2),
                    Tile(3, 5, PieceType.TARGET, rotation = 0, isFixed = true, requiredFluid = FluidState.SYNTHESIS_PRODUCT, requiredPhase = FlowPhase.LIQUID),
                    Tile(1, 1, PieceType.BLOCKED, isFixed = true),
                    Tile(2, 1, PieceType.BLOCKED, isFixed = true),
                    Tile(1, 2, PieceType.BLOCKED, isFixed = true),
                    Tile(2, 2, PieceType.BLOCKED, isFixed = true),
                    Tile(3, 2, PieceType.BLOCKED, isFixed = true),
                    Tile(5, 2, PieceType.BLOCKED, isFixed = true),
                    Tile(3, 4, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 4, PieceType.BLOCKED, isFixed = true),
                    Tile(0, 5, PieceType.BLOCKED, isFixed = true),
                    Tile(1, 5, PieceType.BLOCKED, isFixed = true)
                )
            ),

            // Level 12: Master Chemical Plant (6x6) — Grand Finale
            makeCampaignLevel(
                number = 12,
                title = "Master Chemical Plant",
                subtitle = "Distill Binary Mix, react condensed Volatile cut with Reagent B, and bridge Heavy cut via Trap",
                requiresCondenser = true,
                parMoves = 22,
                gridSize = 6,
                pieces = grandPlantPieces,
                chemistryTakeaway = "Integrated plants combine fractionation, phase barriers, crossovers, and synthesis in one continuous train.",
                solutionTiles = listOf(
                    // Source 1: Binary Distill Mix -> Heater -> Column
                    Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.BINARY_DISTILL_MIX, emittedPhase = FlowPhase.LIQUID),
                    Tile(2, 1, PieceType.HEATER, rotation = 0),
                    Tile(2, 2, PieceType.FRACTIONATING_COLUMN, rotation = 0),
                    // Volatile Vapor -> Vapor Gate -> Condenser -> Reactor RIGHT
                    Tile(1, 2, PieceType.STRAIGHT, rotation = 1),
                    Tile(0, 2, PieceType.CORNER, rotation = 1),
                    Tile(0, 3, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                    Tile(0, 4, PieceType.CONDENSER, rotation = 0),
                    Tile(0, 5, PieceType.CORNER, rotation = 2),
                    Tile(1, 5, PieceType.CORNER, rotation = 3),
                    // Heavy Liquid -> Bridge H -> Liquid Trap -> Target B
                    Tile(3, 2, PieceType.CORNER, rotation = 0),
                    Tile(3, 3, PieceType.CROSS_BRIDGE, rotation = 0),
                    Tile(3, 4, PieceType.LIQUID_SEAL, rotation = 0, isFixed = true),
                    Tile(3, 5, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.HEAVY_FRACTION, requiredPhase = FlowPhase.LIQUID),
                    // Source 2: Reagent B -> Bridge V -> Reactor LEFT
                    Tile(5, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_B, emittedPhase = FlowPhase.LIQUID),
                    Tile(5, 1, PieceType.STRAIGHT, rotation = 0),
                    Tile(5, 2, PieceType.STRAIGHT, rotation = 0),
                    Tile(5, 3, PieceType.CORNER, rotation = 3),
                    Tile(4, 3, PieceType.STRAIGHT, rotation = 1),
                    Tile(2, 3, PieceType.STRAIGHT, rotation = 1),
                    Tile(1, 3, PieceType.CORNER, rotation = 1),
                    // Reactor -> Target A
                    Tile(1, 4, PieceType.REACTOR, rotation = 1),
                    Tile(2, 4, PieceType.CORNER, rotation = 0),
                    Tile(2, 5, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.SYNTHESIS_PRODUCT, requiredPhase = FlowPhase.LIQUID),
                    Tile(0, 0, PieceType.BLOCKED, isFixed = true),
                    Tile(1, 0, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 1, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 4, PieceType.BLOCKED, isFixed = true),
                    Tile(4, 5, PieceType.BLOCKED, isFixed = true),
                    Tile(5, 5, PieceType.BLOCKED, isFixed = true)
                )
            )
        )

        levels.forEach { level ->
            val check = LabFlowEngine.simulateFlow(
                grid = level.solutionGrid,
                requiresCondenser = level.requiresCondenser,
                reactorOutputFluid = level.reactorOutputFluid
            )
            require(check.isSolved && check.leaks.isEmpty() && check.flowErrors.isEmpty()) {
                "Campaign level ${level.levelNumber} (${level.title}) failed verification: ${check.feedbackMessage}"
            }
        }
        return levels
    }

    private fun makeCampaignLevel(
        number: Int,
        title: String,
        subtitle: String,
        requiresCondenser: Boolean,
        parMoves: Int,
        pieces: List<PieceType>,
        solutionTiles: List<Tile>,
        gridSize: Int = 5,
        reactorOutputFluid: FluidState = FluidState.SYNTHESIS_PRODUCT,
        chemistryTakeaway: String = ""
    ): LabFlowLevel {
        val solutionGrid = MutableList(gridSize) { r ->
            MutableList(gridSize) { c ->
                Tile(row = r, col = c, type = PieceType.EMPTY, isFixed = false)
            }
        }
        for (tile in solutionTiles) {
            solutionGrid[tile.row][tile.col] = tile
        }

        val initialGrid = solutionGrid.map { row ->
            row.map { tile ->
                if (tile.isFixed) tile else Tile(row = tile.row, col = tile.col, type = PieceType.EMPTY, isFixed = false)
            }
        }

        // Compute curated equipment counts for specialized units (Pipe & Corner stay unlimited)
        val unlimitedTypes = setOf(PieceType.STRAIGHT, PieceType.CORNER)
        val limits = buildMap {
            for (piece in pieces) {
                if (piece !in unlimitedTypes) {
                    val count = solutionTiles.count { !it.isFixed && it.type == piece }
                    put(piece, count.coerceAtLeast(1))
                }
            }
        }

        return LabFlowLevel(
            levelNumber = number,
            title = title,
            subtitle = subtitle,
            requiresCondenser = requiresCondenser,
            parMoves = parMoves,
            availablePieces = pieces,
            pieceLimits = limits,
            initialGrid = initialGrid,
            solutionGrid = solutionGrid.map { it.toList() },
            gridSize = gridSize,
            reactorOutputFluid = reactorOutputFluid,
            chemistryTakeaway = chemistryTakeaway
        )
    }

    private fun generateDistillBarrierLevel(
        seed: Long,
        levelNumber: Int,
        title: String,
        subtitle: String,
        gridSize: Int,
        includeLiquidSeal: Boolean,
        rng: Random,
        chemistryTakeaway: String
    ): LabFlowLevel {
        val minPathLength = if (includeLiquidSeal) 9 else 6
        val maxPathLength = if (gridSize >= 6) 18 else 14
        val requiredStraights = if (includeLiquidSeal) 4 else 3
        val obstacleTarget = if (gridSize >= 6) 5 else 3

        for (attempt in 0 until 140) {
            val start = rng.nextInt(gridSize) to rng.nextInt(gridSize)
            val target = rng.nextInt(gridSize) to rng.nextInt(gridSize)
            val dist = abs(start.first - target.first) + abs(start.second - target.second)
            if (dist < gridSize - 1) continue

            val path = carvePath(
                gridSize = gridSize,
                start = start,
                target = target,
                blocked = emptySet(),
                minLength = minPathLength,
                maxLength = maxPathLength,
                rng = rng
            ) ?: continue

            val straights = findStraightIndices(path)
            if (straights.size < requiredStraights) continue

            val heaterIdx = straights.first()
            val gateIdx = straights[1]
            val condenserIdx = if (includeLiquidSeal) straights[2] else straights.last()
            val sealIdx = if (includeLiquidSeal) straights.last() else -1

            val tiles = mutableListOf<Tile>()
            tiles.add(
                Tile(
                    row = path[0].first,
                    col = path[0].second,
                    type = PieceType.SOURCE,
                    rotation = rotationForSinglePort(directionBetween(path[0], path[1])),
                    isFixed = true,
                    emittedFluid = FluidState.RAW_SOLVENT,
                    emittedPhase = FlowPhase.LIQUID
                )
            )
            tiles.add(
                Tile(
                    row = path.last().first,
                    col = path.last().second,
                    type = PieceType.TARGET,
                    rotation = rotationForSinglePort(directionBetween(path.last(), path[path.size - 2])),
                    isFixed = true,
                    requiredFluid = FluidState.RAW_SOLVENT,
                    requiredPhase = FlowPhase.LIQUID
                )
            )

            for (i in 1 until path.size - 1) {
                val pieceType = when (i) {
                    heaterIdx -> PieceType.HEATER
                    gateIdx -> PieceType.VAPOR_GATE
                    condenserIdx -> PieceType.CONDENSER
                    sealIdx -> PieceType.LIQUID_SEAL
                    else -> null
                }
                tiles.add(buildTileAlongPath(path, i, pieceType))
            }

            addOffPathObstacles(
                tiles = tiles,
                usedCells = path.toSet(),
                gridSize = gridSize,
                obstacleCount = obstacleTarget,
                rng = rng
            )

            buildVerifiedProceduralLevel(
                levelNumber = levelNumber,
                title = title,
                subtitle = subtitle,
                requiresCondenser = true,
                gridSize = gridSize,
                solutionTiles = tiles,
                chemistryTakeaway = chemistryTakeaway
            )?.let { return it }
        }

        // Rotated curated fallback
        val baseTiles = when {
            gridSize >= 6 && includeLiquidSeal -> listOf(
                Tile(1, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.RAW_SOLVENT, emittedPhase = FlowPhase.LIQUID),
                Tile(1, 1, PieceType.HEATER, rotation = 0),
                Tile(1, 2, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                Tile(1, 3, PieceType.CORNER, rotation = 2),
                Tile(2, 3, PieceType.CONDENSER, rotation = 1),
                Tile(3, 3, PieceType.STRAIGHT, rotation = 1),
                Tile(4, 3, PieceType.CORNER, rotation = 3),
                Tile(4, 2, PieceType.CORNER, rotation = 1),
                Tile(5, 2, PieceType.CORNER, rotation = 0),
                Tile(5, 3, PieceType.LIQUID_SEAL, rotation = 0, isFixed = true),
                Tile(5, 4, PieceType.STRAIGHT, rotation = 0),
                Tile(5, 5, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.RAW_SOLVENT, requiredPhase = FlowPhase.LIQUID)
            )
            includeLiquidSeal -> listOf(
                Tile(0, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.RAW_SOLVENT, emittedPhase = FlowPhase.LIQUID),
                Tile(0, 1, PieceType.HEATER, rotation = 0),
                Tile(0, 2, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                Tile(0, 3, PieceType.CORNER, rotation = 2),
                Tile(1, 3, PieceType.CONDENSER, rotation = 1),
                Tile(2, 3, PieceType.CORNER, rotation = 3),
                Tile(2, 2, PieceType.CORNER, rotation = 1),
                Tile(3, 2, PieceType.LIQUID_SEAL, rotation = 1, isFixed = true),
                Tile(4, 2, PieceType.CORNER, rotation = 0),
                Tile(4, 3, PieceType.STRAIGHT, rotation = 0),
                Tile(4, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.RAW_SOLVENT, requiredPhase = FlowPhase.LIQUID)
            )
            else -> listOf(
                Tile(1, 0, PieceType.SOURCE, rotation = 2, isFixed = true, emittedFluid = FluidState.RAW_SOLVENT, emittedPhase = FlowPhase.LIQUID),
                Tile(2, 0, PieceType.CORNER, rotation = 0),
                Tile(2, 1, PieceType.HEATER, rotation = 0),
                Tile(2, 2, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                Tile(2, 3, PieceType.CONDENSER, rotation = 0),
                Tile(2, 4, PieceType.CORNER, rotation = 2),
                Tile(3, 4, PieceType.TARGET, rotation = 0, isFixed = true, requiredFluid = FluidState.RAW_SOLVENT, requiredPhase = FlowPhase.LIQUID)
            )
        }
        return finalizeRotatedFallback(
            baseTiles = baseTiles,
            gridSize = gridSize,
            cwSteps = rng.nextInt(4),
            obstacleCount = obstacleTarget,
            rng = rng,
            levelNumber = levelNumber,
            title = title,
            subtitle = subtitle,
            requiresCondenser = true,
            chemistryTakeaway = chemistryTakeaway
        )
    }

    private fun generateDecanterProceduralLevel(
        seed: Long,
        levelNumber: Int,
        title: String,
        subtitle: String,
        gridSize: Int,
        includeBridgeOrGate: Boolean,
        rng: Random,
        chemistryTakeaway: String
    ): LabFlowLevel {
        val obstacleTarget = if (gridSize >= 6) 5 else 3

        for (attempt in 0 until 140) {
            val dr = 1 + rng.nextInt(gridSize - 2)
            val dc = 1 + rng.nextInt(gridSize - 2)
            val decPos = dr to dc
            val rot = rng.nextInt(4)
            val decTile = Tile(dr, dc, PieceType.DECANTER, rotation = rot, isFixed = false)
            val (inPort, orgPort, aqPort) = decTile.decanterPorts()

            val inCell = (dr + inPort.dRow) to (dc + inPort.dCol)
            val orgCell = (dr + orgPort.dRow) to (dc + orgPort.dCol)
            val aqCell = (dr + aqPort.dRow) to (dc + aqPort.dCol)
            val reservedBase = setOf(decPos, inCell, orgCell, aqCell)

            val sourceCandidates = allCells(gridSize).filter { it !in reservedBase }.shuffled(rng)
            val sourcePos = sourceCandidates.firstOrNull {
                abs(it.first - inCell.first) + abs(it.second - inCell.second) >= 1
            } ?: continue

            val sourcePath = if (sourcePos == inCell) {
                listOf(inCell)
            } else {
                carvePath(
                    gridSize = gridSize,
                    start = sourcePos,
                    target = inCell,
                    blocked = setOf(decPos, orgCell, aqCell),
                    minLength = 2,
                    maxLength = gridSize + 2,
                    rng = rng
                ) ?: continue
            }
            if (sourcePath.size < 2) continue

            val usedAfterSource = sourcePath.toSet() + decPos
            val orgTargetCandidates = allCells(gridSize)
                .filter { it !in usedAfterSource && it != orgCell && it != aqCell }
                .shuffled(rng)
            val orgTarget = orgTargetCandidates.firstOrNull {
                abs(it.first - orgCell.first) + abs(it.second - orgCell.second) >= 2
            } ?: continue

            val orgPath = carvePath(
                gridSize = gridSize,
                start = orgCell,
                target = orgTarget,
                blocked = usedAfterSource + aqCell,
                minLength = if (includeBridgeOrGate) 4 else 3,
                maxLength = gridSize * 2,
                rng = rng
            ) ?: continue

            val usedAfterOrg = usedAfterSource + orgPath.toSet()
            val aqTargetCandidates = allCells(gridSize)
                .filter { it !in usedAfterOrg && it != aqCell }
                .shuffled(rng)
            val aqTarget = aqTargetCandidates.firstOrNull {
                abs(it.first - aqCell.first) + abs(it.second - aqCell.second) >= 1
            } ?: continue

            val aqPath = carvePath(
                gridSize = gridSize,
                start = aqCell,
                target = aqTarget,
                blocked = usedAfterOrg,
                minLength = 2,
                maxLength = gridSize * 2,
                rng = rng
            ) ?: continue

            val fullSourcePath = sourcePath + decPos
            val fullOrgPath = listOf(decPos) + orgPath
            val fullAqPath = listOf(decPos) + aqPath

            val orgStraights = findStraightIndices(fullOrgPath)
            val aqStraights = findStraightIndices(fullAqPath)
            val addVaporGateOnOrg = includeBridgeOrGate && orgStraights.size >= 3

            val tiles = mutableListOf<Tile>()
            tiles.add(
                Tile(
                    row = fullSourcePath.first().first,
                    col = fullSourcePath.first().second,
                    type = PieceType.SOURCE,
                    rotation = rotationForSinglePort(directionBetween(fullSourcePath[0], fullSourcePath[1])),
                    isFixed = true,
                    emittedFluid = FluidState.IMMISCIBLE_MIX,
                    emittedPhase = FlowPhase.LIQUID
                )
            )
            for (i in 1 until sourcePath.size) {
                tiles.add(buildTileAlongPath(fullSourcePath, i, null))
            }
            tiles.add(decTile)

            // Organic branch
            val orgHeaterIdx = if (addVaporGateOnOrg) orgStraights.first() else -1
            val orgGateIdx = if (addVaporGateOnOrg) orgStraights[1] else -1
            val orgCondIdx = if (addVaporGateOnOrg) orgStraights.last() else -1
            for (i in 1 until fullOrgPath.size - 1) {
                val overrideType = when (i) {
                    orgHeaterIdx -> PieceType.HEATER
                    orgGateIdx -> PieceType.VAPOR_GATE
                    orgCondIdx -> PieceType.CONDENSER
                    else -> null
                }
                tiles.add(buildTileAlongPath(fullOrgPath, i, overrideType))
            }
            tiles.add(
                Tile(
                    row = fullOrgPath.last().first,
                    col = fullOrgPath.last().second,
                    type = PieceType.TARGET,
                    rotation = rotationForSinglePort(
                        directionBetween(fullOrgPath.last(), fullOrgPath[fullOrgPath.size - 2])
                    ),
                    isFixed = true,
                    requiredFluid = FluidState.ORGANIC_LAYER,
                    requiredPhase = FlowPhase.LIQUID
                )
            )

            // Aqueous branch
            val aqSealIdx = if (includeBridgeOrGate && !addVaporGateOnOrg && aqStraights.isNotEmpty()) {
                aqStraights.first()
            } else -1
            for (i in 1 until fullAqPath.size - 1) {
                val overrideType = if (i == aqSealIdx) PieceType.LIQUID_SEAL else null
                tiles.add(buildTileAlongPath(fullAqPath, i, overrideType))
            }
            tiles.add(
                Tile(
                    row = fullAqPath.last().first,
                    col = fullAqPath.last().second,
                    type = PieceType.TARGET,
                    rotation = rotationForSinglePort(
                        directionBetween(fullAqPath.last(), fullAqPath[fullAqPath.size - 2])
                    ),
                    isFixed = true,
                    requiredFluid = FluidState.AQUEOUS_LAYER,
                    requiredPhase = FlowPhase.LIQUID
                )
            )

            val allUsed = usedAfterOrg + aqPath.toSet()
            addOffPathObstacles(
                tiles = tiles,
                usedCells = allUsed,
                gridSize = gridSize,
                obstacleCount = obstacleTarget,
                rng = rng
            )

            buildVerifiedProceduralLevel(
                levelNumber = levelNumber,
                title = title,
                subtitle = subtitle,
                requiresCondenser = addVaporGateOnOrg,
                gridSize = gridSize,
                solutionTiles = tiles,
                chemistryTakeaway = chemistryTakeaway
            )?.let { return it }
        }

        // Rotated curated fallback (supports Bridge crossover & Vapor Gate on 5x5 / 6x6)
        val baseTiles = if (gridSize >= 6 && includeBridgeOrGate) {
            listOf(
                Tile(0, 2, PieceType.SOURCE, rotation = 2, isFixed = true, emittedFluid = FluidState.IMMISCIBLE_MIX, emittedPhase = FlowPhase.LIQUID),
                Tile(1, 2, PieceType.DECANTER, rotation = 0),
                // Aqueous vertical across Bridge (2,2) -> bottom-right
                Tile(2, 2, PieceType.CROSS_BRIDGE, rotation = 0),
                Tile(3, 2, PieceType.STRAIGHT, rotation = 1),
                Tile(4, 2, PieceType.CORNER, rotation = 0),
                Tile(4, 3, PieceType.LIQUID_SEAL, rotation = 0, isFixed = true),
                Tile(4, 4, PieceType.STRAIGHT, rotation = 0),
                Tile(4, 5, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.AQUEOUS_LAYER, requiredPhase = FlowPhase.LIQUID),
                // Organic loops across Bridge H (2,2) -> left target
                Tile(1, 3, PieceType.HEATER, rotation = 0),
                Tile(1, 4, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                Tile(1, 5, PieceType.CORNER, rotation = 2),
                Tile(2, 5, PieceType.CORNER, rotation = 3),
                Tile(2, 4, PieceType.CONDENSER, rotation = 0),
                Tile(2, 3, PieceType.STRAIGHT, rotation = 0),
                Tile(2, 1, PieceType.STRAIGHT, rotation = 0),
                Tile(2, 0, PieceType.TARGET, rotation = 1, isFixed = true, requiredFluid = FluidState.ORGANIC_LAYER, requiredPhase = FlowPhase.LIQUID)
            )
        } else if (includeBridgeOrGate) {
            listOf(
                Tile(0, 2, PieceType.SOURCE, rotation = 2, isFixed = true, emittedFluid = FluidState.IMMISCIBLE_MIX, emittedPhase = FlowPhase.LIQUID),
                Tile(1, 2, PieceType.DECANTER, rotation = 0),
                Tile(2, 2, PieceType.CROSS_BRIDGE, rotation = 0),
                Tile(3, 2, PieceType.CORNER, rotation = 0),
                Tile(3, 3, PieceType.STRAIGHT, rotation = 0),
                Tile(3, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.AQUEOUS_LAYER, requiredPhase = FlowPhase.LIQUID),
                Tile(1, 3, PieceType.CORNER, rotation = 2),
                Tile(2, 3, PieceType.CORNER, rotation = 3),
                Tile(2, 1, PieceType.STRAIGHT, rotation = 0),
                Tile(2, 0, PieceType.TARGET, rotation = 1, isFixed = true, requiredFluid = FluidState.ORGANIC_LAYER, requiredPhase = FlowPhase.LIQUID)
            )
        } else {
            listOf(
                Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.IMMISCIBLE_MIX, emittedPhase = FlowPhase.LIQUID),
                Tile(2, 1, PieceType.DECANTER, rotation = 3),
                Tile(1, 1, PieceType.CORNER, rotation = 1),
                Tile(1, 2, PieceType.STRAIGHT, rotation = 0),
                Tile(1, 3, PieceType.STRAIGHT, rotation = 0),
                Tile(1, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.ORGANIC_LAYER, requiredPhase = FlowPhase.LIQUID),
                Tile(2, 2, PieceType.CORNER, rotation = 2),
                Tile(3, 2, PieceType.CORNER, rotation = 0),
                Tile(3, 3, PieceType.STRAIGHT, rotation = 0),
                Tile(3, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.AQUEOUS_LAYER, requiredPhase = FlowPhase.LIQUID)
            )
        }
        return finalizeRotatedFallback(
            baseTiles = baseTiles,
            gridSize = gridSize,
            cwSteps = rng.nextInt(4),
            obstacleCount = obstacleTarget,
            rng = rng,
            levelNumber = levelNumber,
            title = title,
            subtitle = subtitle,
            requiresCondenser = gridSize >= 6 && includeBridgeOrGate,
            chemistryTakeaway = chemistryTakeaway
        )
    }

    private fun generateFractionalProceduralLevel(
        seed: Long,
        levelNumber: Int,
        title: String,
        subtitle: String,
        gridSize: Int,
        includeBarriers: Boolean,
        rng: Random,
        chemistryTakeaway: String
    ): LabFlowLevel {
        val obstacleTarget = if (gridSize >= 6) 5 else 3

        for (attempt in 0 until 140) {
            val cr = 1 + rng.nextInt(gridSize - 2)
            val cc = 1 + rng.nextInt(gridSize - 2)
            val colPos = cr to cc
            val rot = rng.nextInt(4)
            val colTile = Tile(cr, cc, PieceType.FRACTIONATING_COLUMN, rotation = rot, isFixed = false)
            val (inPort, volPort, heavyPort) = colTile.columnPorts()

            val inCell = (cr + inPort.dRow) to (cc + inPort.dCol)
            val volCell = (cr + volPort.dRow) to (cc + volPort.dCol)
            val heavyCell = (cr + heavyPort.dRow) to (cc + heavyPort.dCol)
            val reserved = setOf(colPos, inCell, volCell, heavyCell)

            val sourcePos = allCells(gridSize)
                .filter { it !in reserved }
                .shuffled(rng)
                .firstOrNull { abs(it.first - inCell.first) + abs(it.second - inCell.second) >= 1 }
                ?: continue

            val feedPath = carvePath(
                gridSize = gridSize,
                start = sourcePos,
                target = inCell,
                blocked = setOf(colPos, volCell, heavyCell),
                minLength = 2,
                maxLength = gridSize + 2,
                rng = rng
            ) ?: continue
            val fullFeedPath = feedPath + colPos
            val feedStraights = findStraightIndices(fullFeedPath)
            if (feedStraights.isEmpty()) continue
            val heaterIdx = feedStraights.last()

            val usedAfterFeed = feedPath.toSet() + colPos
            val volTarget = allCells(gridSize)
                .filter { it !in usedAfterFeed && it != volCell && it != heavyCell }
                .shuffled(rng)
                .firstOrNull { abs(it.first - volCell.first) + abs(it.second - volCell.second) >= 2 }
                ?: continue

            val volPath = carvePath(
                gridSize = gridSize,
                start = volCell,
                target = volTarget,
                blocked = usedAfterFeed + heavyCell,
                minLength = if (includeBarriers) 4 else 3,
                maxLength = gridSize * 2,
                rng = rng
            ) ?: continue
            val fullVolPath = listOf(colPos) + volPath
            val volStraights = findStraightIndices(fullVolPath)
            if (includeBarriers && volStraights.size < 2) continue
            if (!includeBarriers && volStraights.isEmpty()) continue

            val usedAfterVol = usedAfterFeed + volPath.toSet()
            val heavyTarget = allCells(gridSize)
                .filter { it !in usedAfterVol && it != heavyCell }
                .shuffled(rng)
                .firstOrNull { abs(it.first - heavyCell.first) + abs(it.second - heavyCell.second) >= 2 }
                ?: continue

            val heavyPath = carvePath(
                gridSize = gridSize,
                start = heavyCell,
                target = heavyTarget,
                blocked = usedAfterVol,
                minLength = if (includeBarriers) 3 else 2,
                maxLength = gridSize * 2,
                rng = rng
            ) ?: continue
            val fullHeavyPath = listOf(colPos) + heavyPath
            val heavyStraights = findStraightIndices(fullHeavyPath)
            if (includeBarriers && heavyStraights.isEmpty()) continue

            val tiles = mutableListOf<Tile>()
            tiles.add(
                Tile(
                    row = fullFeedPath.first().first,
                    col = fullFeedPath.first().second,
                    type = PieceType.SOURCE,
                    rotation = rotationForSinglePort(directionBetween(fullFeedPath[0], fullFeedPath[1])),
                    isFixed = true,
                    emittedFluid = FluidState.BINARY_DISTILL_MIX,
                    emittedPhase = FlowPhase.LIQUID
                )
            )
            for (i in 1 until feedPath.size) {
                val overrideType = if (i == heaterIdx) PieceType.HEATER else null
                tiles.add(buildTileAlongPath(fullFeedPath, i, overrideType))
            }
            tiles.add(colTile)

            val gateIdx = if (includeBarriers) volStraights.first() else -1
            val condIdx = volStraights.last()
            for (i in 1 until fullVolPath.size - 1) {
                val overrideType = when (i) {
                    gateIdx -> PieceType.VAPOR_GATE
                    condIdx -> PieceType.CONDENSER
                    else -> null
                }
                tiles.add(buildTileAlongPath(fullVolPath, i, overrideType))
            }
            tiles.add(
                Tile(
                    row = fullVolPath.last().first,
                    col = fullVolPath.last().second,
                    type = PieceType.TARGET,
                    rotation = rotationForSinglePort(
                        directionBetween(fullVolPath.last(), fullVolPath[fullVolPath.size - 2])
                    ),
                    isFixed = true,
                    requiredFluid = FluidState.VOLATILE_FRACTION,
                    requiredPhase = FlowPhase.LIQUID
                )
            )

            val sealIdx = if (includeBarriers) heavyStraights.first() else -1
            for (i in 1 until fullHeavyPath.size - 1) {
                val overrideType = if (i == sealIdx) PieceType.LIQUID_SEAL else null
                tiles.add(buildTileAlongPath(fullHeavyPath, i, overrideType))
            }
            tiles.add(
                Tile(
                    row = fullHeavyPath.last().first,
                    col = fullHeavyPath.last().second,
                    type = PieceType.TARGET,
                    rotation = rotationForSinglePort(
                        directionBetween(fullHeavyPath.last(), fullHeavyPath[fullHeavyPath.size - 2])
                    ),
                    isFixed = true,
                    requiredFluid = FluidState.HEAVY_FRACTION,
                    requiredPhase = FlowPhase.LIQUID
                )
            )

            val allUsed = usedAfterVol + heavyPath.toSet()
            addOffPathObstacles(
                tiles = tiles,
                usedCells = allUsed,
                gridSize = gridSize,
                obstacleCount = obstacleTarget,
                rng = rng
            )

            buildVerifiedProceduralLevel(
                levelNumber = levelNumber,
                title = title,
                subtitle = subtitle,
                requiresCondenser = true,
                gridSize = gridSize,
                solutionTiles = tiles,
                chemistryTakeaway = chemistryTakeaway
            )?.let { return it }
        }

        val baseTiles = when {
            gridSize >= 6 -> listOf(
                Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.BINARY_DISTILL_MIX, emittedPhase = FlowPhase.LIQUID),
                Tile(2, 1, PieceType.HEATER, rotation = 0),
                Tile(2, 2, PieceType.FRACTIONATING_COLUMN, rotation = 0),
                Tile(1, 2, PieceType.STRAIGHT, rotation = 1),
                Tile(0, 2, PieceType.CORNER, rotation = 1),
                Tile(0, 3, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                Tile(0, 4, PieceType.CONDENSER, rotation = 0),
                Tile(0, 5, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.VOLATILE_FRACTION, requiredPhase = FlowPhase.LIQUID),
                Tile(3, 2, PieceType.CORNER, rotation = 0),
                Tile(3, 3, PieceType.LIQUID_SEAL, rotation = 0, isFixed = true),
                Tile(3, 4, PieceType.STRAIGHT, rotation = 0),
                Tile(3, 5, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.HEAVY_FRACTION, requiredPhase = FlowPhase.LIQUID)
            )
            includeBarriers -> listOf(
                Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.BINARY_DISTILL_MIX, emittedPhase = FlowPhase.LIQUID),
                Tile(2, 1, PieceType.HEATER, rotation = 0),
                Tile(2, 2, PieceType.FRACTIONATING_COLUMN, rotation = 0),
                Tile(1, 2, PieceType.STRAIGHT, rotation = 1),
                Tile(0, 2, PieceType.CORNER, rotation = 1),
                Tile(0, 3, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                Tile(0, 4, PieceType.CORNER, rotation = 2),
                Tile(1, 4, PieceType.CONDENSER, rotation = 1),
                Tile(2, 4, PieceType.TARGET, rotation = 0, isFixed = true, requiredFluid = FluidState.VOLATILE_FRACTION, requiredPhase = FlowPhase.LIQUID),
                Tile(3, 2, PieceType.CORNER, rotation = 0),
                Tile(3, 3, PieceType.LIQUID_SEAL, rotation = 0, isFixed = true),
                Tile(3, 4, PieceType.CORNER, rotation = 2),
                Tile(4, 4, PieceType.TARGET, rotation = 0, isFixed = true, requiredFluid = FluidState.HEAVY_FRACTION, requiredPhase = FlowPhase.LIQUID)
            )
            else -> listOf(
                Tile(2, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.BINARY_DISTILL_MIX, emittedPhase = FlowPhase.LIQUID),
                Tile(2, 1, PieceType.HEATER, rotation = 0),
                Tile(2, 2, PieceType.FRACTIONATING_COLUMN, rotation = 0),
                Tile(1, 2, PieceType.CORNER, rotation = 1),
                Tile(1, 3, PieceType.CONDENSER, rotation = 0),
                Tile(1, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.VOLATILE_FRACTION, requiredPhase = FlowPhase.LIQUID),
                Tile(3, 2, PieceType.CORNER, rotation = 0),
                Tile(3, 3, PieceType.STRAIGHT, rotation = 0),
                Tile(3, 4, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.HEAVY_FRACTION, requiredPhase = FlowPhase.LIQUID)
            )
        }
        return finalizeRotatedFallback(
            baseTiles = baseTiles,
            gridSize = gridSize,
            cwSteps = rng.nextInt(4),
            obstacleCount = obstacleTarget,
            rng = rng,
            levelNumber = levelNumber,
            title = title,
            subtitle = subtitle,
            requiresCondenser = true,
            chemistryTakeaway = chemistryTakeaway
        )
    }

    private fun generateSynthesisProceduralLevel(
        seed: Long,
        levelNumber: Int,
        title: String,
        subtitle: String,
        gridSize: Int,
        rng: Random,
        chemistryTakeaway: String
    ): LabFlowLevel {
        val obstacleTarget = if (gridSize >= 6) 5 else 3

        for (attempt in 0 until 140) {
            val rr = 1 + rng.nextInt(gridSize - 2)
            val rc = 1 + rng.nextInt(gridSize - 2)
            val reactorPos = rr to rc
            val rot = rng.nextInt(4)
            val reactorTile = Tile(rr, rc, PieceType.REACTOR, rotation = rot, isFixed = false)
            val (inA, inB, outPort) = reactorTile.reactorPorts()

            val inACell = (rr + inA.dRow) to (rc + inA.dCol)
            val inBCell = (rr + inB.dRow) to (rc + inB.dCol)
            val outCell = (rr + outPort.dRow) to (rc + outPort.dCol)
            val reserved = setOf(reactorPos, inACell, inBCell, outCell)

            val sourceA = allCells(gridSize)
                .filter { it !in reserved }
                .shuffled(rng)
                .firstOrNull { abs(it.first - inACell.first) + abs(it.second - inACell.second) >= 1 }
                ?: continue

            val pathA = carvePath(
                gridSize = gridSize,
                start = sourceA,
                target = inACell,
                blocked = setOf(reactorPos, inBCell, outCell),
                minLength = 2,
                maxLength = gridSize + 2,
                rng = rng
            ) ?: continue

            val usedAfterA = pathA.toSet() + reactorPos
            val sourceB = allCells(gridSize)
                .filter { it !in usedAfterA && it != inBCell && it != outCell }
                .shuffled(rng)
                .firstOrNull { abs(it.first - inBCell.first) + abs(it.second - inBCell.second) >= 1 }
                ?: continue

            val pathB = carvePath(
                gridSize = gridSize,
                start = sourceB,
                target = inBCell,
                blocked = usedAfterA + outCell,
                minLength = 2,
                maxLength = gridSize + 2,
                rng = rng
            ) ?: continue

            val usedAfterB = usedAfterA + pathB.toSet()
            val targetPos = allCells(gridSize)
                .filter { it !in usedAfterB && it != outCell }
                .shuffled(rng)
                .firstOrNull { abs(it.first - outCell.first) + abs(it.second - outCell.second) >= 2 }
                ?: continue

            val outPath = carvePath(
                gridSize = gridSize,
                start = outCell,
                target = targetPos,
                blocked = usedAfterB,
                minLength = 3,
                maxLength = gridSize * 2,
                rng = rng
            ) ?: continue

            val fullPathA = pathA + reactorPos
            val fullPathB = pathB + reactorPos
            val fullOutPath = listOf(reactorPos) + outPath

            val outStraights = findStraightIndices(fullOutPath)
            val aStraights = findStraightIndices(fullPathA)

            val useVaporDistillOut = outStraights.size >= 3
            val useVaporDistillA = !useVaporDistillOut && aStraights.size >= 3
            val useLiquidSealOut = !useVaporDistillOut && !useVaporDistillA && outStraights.isNotEmpty()
            if (!useVaporDistillOut && !useVaporDistillA && !useLiquidSealOut) continue

            val tiles = mutableListOf<Tile>()
            tiles.add(
                Tile(
                    row = fullPathA.first().first,
                    col = fullPathA.first().second,
                    type = PieceType.SOURCE,
                    rotation = rotationForSinglePort(directionBetween(fullPathA[0], fullPathA[1])),
                    isFixed = true,
                    emittedFluid = FluidState.REAGENT_A,
                    emittedPhase = FlowPhase.LIQUID
                )
            )
            for (i in 1 until pathA.size) {
                val overrideType = if (useVaporDistillA) {
                    when (i) {
                        aStraights.first() -> PieceType.HEATER
                        aStraights[1] -> PieceType.VAPOR_GATE
                        aStraights.last() -> PieceType.CONDENSER
                        else -> null
                    }
                } else null
                tiles.add(buildTileAlongPath(fullPathA, i, overrideType))
            }

            tiles.add(
                Tile(
                    row = fullPathB.first().first,
                    col = fullPathB.first().second,
                    type = PieceType.SOURCE,
                    rotation = rotationForSinglePort(directionBetween(fullPathB[0], fullPathB[1])),
                    isFixed = true,
                    emittedFluid = FluidState.REAGENT_B,
                    emittedPhase = FlowPhase.LIQUID
                )
            )
            for (i in 1 until pathB.size) {
                tiles.add(buildTileAlongPath(fullPathB, i, null))
            }

            tiles.add(reactorTile)

            for (i in 1 until fullOutPath.size - 1) {
                val overrideType = when {
                    useVaporDistillOut && i == outStraights.first() -> PieceType.HEATER
                    useVaporDistillOut && i == outStraights[1] -> PieceType.VAPOR_GATE
                    useVaporDistillOut && i == outStraights.last() -> PieceType.CONDENSER
                    useLiquidSealOut && i == outStraights.first() -> PieceType.LIQUID_SEAL
                    else -> null
                }
                tiles.add(buildTileAlongPath(fullOutPath, i, overrideType))
            }
            tiles.add(
                Tile(
                    row = fullOutPath.last().first,
                    col = fullOutPath.last().second,
                    type = PieceType.TARGET,
                    rotation = rotationForSinglePort(
                        directionBetween(fullOutPath.last(), fullOutPath[fullOutPath.size - 2])
                    ),
                    isFixed = true,
                    requiredFluid = FluidState.SYNTHESIS_PRODUCT,
                    requiredPhase = FlowPhase.LIQUID
                )
            )

            val allUsed = usedAfterB + outPath.toSet()
            addOffPathObstacles(
                tiles = tiles,
                usedCells = allUsed,
                gridSize = gridSize,
                obstacleCount = obstacleTarget,
                rng = rng
            )

            buildVerifiedProceduralLevel(
                levelNumber = levelNumber,
                title = title,
                subtitle = subtitle,
                requiresCondenser = useVaporDistillOut || useVaporDistillA,
                gridSize = gridSize,
                solutionTiles = tiles,
                chemistryTakeaway = chemistryTakeaway
            )?.let { return it }
        }

        val baseTiles = if (gridSize >= 6) {
            listOf(
                Tile(1, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_A, emittedPhase = FlowPhase.LIQUID),
                Tile(1, 1, PieceType.CORNER, rotation = 2),
                Tile(3, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_B, emittedPhase = FlowPhase.LIQUID),
                Tile(3, 1, PieceType.CORNER, rotation = 3),
                Tile(2, 1, PieceType.REACTOR, rotation = 0),
                Tile(2, 2, PieceType.HEATER, rotation = 0),
                Tile(2, 3, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                Tile(2, 4, PieceType.CONDENSER, rotation = 0),
                Tile(2, 5, PieceType.TARGET, rotation = 3, isFixed = true, requiredFluid = FluidState.SYNTHESIS_PRODUCT, requiredPhase = FlowPhase.LIQUID)
            )
        } else {
            listOf(
                Tile(0, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_A, emittedPhase = FlowPhase.LIQUID),
                Tile(0, 1, PieceType.CORNER, rotation = 2),
                Tile(1, 1, PieceType.STRAIGHT, rotation = 1),
                Tile(4, 0, PieceType.SOURCE, rotation = 1, isFixed = true, emittedFluid = FluidState.REAGENT_B, emittedPhase = FlowPhase.LIQUID),
                Tile(4, 1, PieceType.CORNER, rotation = 3),
                Tile(3, 1, PieceType.STRAIGHT, rotation = 1),
                Tile(2, 1, PieceType.REACTOR, rotation = 0),
                Tile(2, 2, PieceType.HEATER, rotation = 0),
                Tile(2, 3, PieceType.VAPOR_GATE, rotation = 0, isFixed = true),
                Tile(2, 4, PieceType.CORNER, rotation = 2),
                Tile(3, 4, PieceType.CONDENSER, rotation = 1),
                Tile(4, 4, PieceType.TARGET, rotation = 0, isFixed = true, requiredFluid = FluidState.SYNTHESIS_PRODUCT, requiredPhase = FlowPhase.LIQUID)
            )
        }
        return finalizeRotatedFallback(
            baseTiles = baseTiles,
            gridSize = gridSize,
            cwSteps = rng.nextInt(4),
            obstacleCount = obstacleTarget,
            rng = rng,
            levelNumber = levelNumber,
            title = title,
            subtitle = subtitle,
            requiresCondenser = true,
            chemistryTakeaway = chemistryTakeaway
        )
    }

    private fun buildVerifiedProceduralLevel(
        levelNumber: Int,
        title: String,
        subtitle: String,
        requiresCondenser: Boolean,
        gridSize: Int,
        solutionTiles: List<Tile>,
        chemistryTakeaway: String
    ): LabFlowLevel? {
        val solutionGrid = MutableList(gridSize) { r ->
            MutableList(gridSize) { c ->
                Tile(row = r, col = c, type = PieceType.EMPTY, isFixed = false)
            }
        }
        for (tile in solutionTiles) {
            if (tile.row !in 0 until gridSize || tile.col !in 0 until gridSize) return null
            if (solutionGrid[tile.row][tile.col].type != PieceType.EMPTY) return null
            solutionGrid[tile.row][tile.col] = tile
        }

        val sim = LabFlowEngine.simulateFlow(
            grid = solutionGrid,
            requiresCondenser = requiresCondenser,
            reactorOutputFluid = FluidState.SYNTHESIS_PRODUCT
        )
        if (!sim.isSolved || sim.leaks.isNotEmpty() || sim.flowErrors.isNotEmpty()) return null

        val initialGrid = solutionGrid.map { row ->
            row.map { tile ->
                if (tile.isFixed) tile else Tile(row = tile.row, col = tile.col, type = PieceType.EMPTY, isFixed = false)
            }
        }
        val initialSim = LabFlowEngine.simulateFlow(
            grid = initialGrid,
            requiresCondenser = requiresCondenser,
            reactorOutputFluid = FluidState.SYNTHESIS_PRODUCT
        )
        if (initialSim.isSolved) return null

        val placeableTiles = solutionTiles.filter { !it.isFixed && it.type != PieceType.EMPTY }
        val specializedOrder = listOf(
            PieceType.CROSS_BRIDGE,
            PieceType.HEATER,
            PieceType.CONDENSER,
            PieceType.DECANTER,
            PieceType.FRACTIONATING_COLUMN,
            PieceType.REACTOR
        )
        val presentTypes = placeableTiles.map { it.type }.toSet()
        val pieces = buildList {
            add(PieceType.STRAIGHT)
            add(PieceType.CORNER)
            specializedOrder.filter { it in presentTypes }.forEach(::add)
        }
        val unlimitedTypes = setOf(PieceType.STRAIGHT, PieceType.CORNER)
        val limits = buildMap {
            for (piece in pieces) {
                if (piece !in unlimitedTypes) {
                    put(piece, placeableTiles.count { it.type == piece }.coerceAtLeast(1))
                }
            }
        }
        val parMoves = (placeableTiles.size + placeableTiles.count {
            it.type !in unlimitedTypes && it.normalizedRotation != 0
        }).coerceAtLeast(placeableTiles.size)

        return LabFlowLevel(
            levelNumber = levelNumber,
            title = title,
            subtitle = subtitle,
            requiresCondenser = requiresCondenser,
            parMoves = parMoves,
            availablePieces = pieces,
            pieceLimits = limits,
            initialGrid = initialGrid,
            solutionGrid = solutionGrid.map { it.toList() },
            gridSize = gridSize,
            reactorOutputFluid = FluidState.SYNTHESIS_PRODUCT,
            chemistryTakeaway = chemistryTakeaway
        )
    }

    private fun finalizeRotatedFallback(
        baseTiles: List<Tile>,
        gridSize: Int,
        cwSteps: Int,
        obstacleCount: Int,
        rng: Random,
        levelNumber: Int,
        title: String,
        subtitle: String,
        requiresCondenser: Boolean,
        chemistryTakeaway: String
    ): LabFlowLevel {
        val steps = ((cwSteps % 4) + 4) % 4
        val rotatedTiles = baseTiles.map { tile ->
            var r = tile.row
            var c = tile.col
            repeat(steps) {
                val nextR = c
                val nextC = gridSize - 1 - r
                r = nextR
                c = nextC
            }
            tile.copy(
                row = r,
                col = c,
                rotation = (tile.normalizedRotation + steps) % 4
            )
        }.toMutableList()

        val used = rotatedTiles.map { it.row to it.col }.toSet()
        addOffPathObstacles(
            tiles = rotatedTiles,
            usedCells = used,
            gridSize = gridSize,
            obstacleCount = obstacleCount,
            rng = rng
        )

        return buildVerifiedProceduralLevel(
            levelNumber = levelNumber,
            title = title,
            subtitle = subtitle,
            requiresCondenser = requiresCondenser,
            gridSize = gridSize,
            solutionTiles = rotatedTiles,
            chemistryTakeaway = chemistryTakeaway
        ) ?: makeCampaignLevel(
            number = levelNumber,
            title = title,
            subtitle = subtitle,
            requiresCondenser = requiresCondenser,
            parMoves = baseTiles.count { !it.isFixed },
            pieces = listOf(PieceType.STRAIGHT, PieceType.CORNER, PieceType.HEATER, PieceType.CONDENSER),
            solutionTiles = baseTiles,
            gridSize = gridSize,
            chemistryTakeaway = chemistryTakeaway
        )
    }

    private fun addOffPathObstacles(
        tiles: MutableList<Tile>,
        usedCells: Set<Pair<Int, Int>>,
        gridSize: Int,
        obstacleCount: Int,
        rng: Random
    ) {
        val freeCells = allCells(gridSize).filter { it !in usedCells }.shuffled(rng)
        freeCells.take(obstacleCount).forEach { (r, c) ->
            tiles.add(Tile(row = r, col = c, type = PieceType.BLOCKED, isFixed = true))
        }
    }

    private fun allCells(gridSize: Int): List<Pair<Int, Int>> = buildList(gridSize * gridSize) {
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                add(r to c)
            }
        }
    }

    private fun findStraightIndices(path: List<Pair<Int, Int>>): List<Int> {
        val result = mutableListOf<Int>()
        for (i in 1 until path.size - 1) {
            val inDir = directionBetween(path[i], path[i - 1])
            val outDir = directionBetween(path[i], path[i + 1])
            if (inDir.opposite() == outDir) {
                result.add(i)
            }
        }
        return result
    }

    private fun buildTileAlongPath(
        path: List<Pair<Int, Int>>,
        index: Int,
        overrideType: PieceType?
    ): Tile {
        val (r, c) = path[index]
        val dirA = directionBetween(path[index], path[index - 1])
        val dirB = directionBetween(path[index], path[index + 1])
        val pieceType = overrideType ?: if (dirA.opposite() == dirB) PieceType.STRAIGHT else PieceType.CORNER
        val isFixed = pieceType == PieceType.VAPOR_GATE || pieceType == PieceType.LIQUID_SEAL
        val rot = rotationForTwoPorts(pieceType, dirA, dirB)
        return Tile(
            row = r,
            col = c,
            type = pieceType,
            rotation = rot,
            isFixed = isFixed
        )
    }

    private fun carvePath(
        gridSize: Int,
        start: Pair<Int, Int>,
        target: Pair<Int, Int>,
        blocked: Set<Pair<Int, Int>>,
        minLength: Int,
        maxLength: Int,
        rng: Random
    ): List<Pair<Int, Int>>? {
        if (start in blocked || target in blocked) return null
        val visited = HashSet<Pair<Int, Int>>(blocked.size + maxLength + 4)
        visited.addAll(blocked)
        visited.add(start)
        val path = ArrayList<Pair<Int, Int>>(maxLength)
        path.add(start)
        var ops = 0

        fun dfs(curr: Pair<Int, Int>): Boolean {
            if (++ops > 450) return false
            if (curr == target) {
                return path.size >= minLength
            }
            if (path.size >= maxLength) return false

            val neighbors = Direction.entries
                .map { (curr.first + it.dRow) to (curr.second + it.dCol) }
                .filter { (r, c) -> r in 0 until gridSize && c in 0 until gridSize && (r to c) !in visited }
                .shuffled(rng)

            for (next in neighbors) {
                visited.add(next)
                path.add(next)
                if (dfs(next)) return true
                path.removeAt(path.lastIndex)
                visited.remove(next)
            }
            return false
        }

        return if (dfs(start)) path.toList() else null
    }

    private fun directionBetween(from: Pair<Int, Int>, to: Pair<Int, Int>): Direction {
        val dr = to.first - from.first
        val dc = to.second - from.second
        return Direction.entries.first { it.dRow == dr && it.dCol == dc }
    }

    private fun rotationForSinglePort(targetDir: Direction): Int {
        return targetDir.ordinal
    }

    private fun rotationForTwoPorts(pieceType: PieceType, dirA: Direction, dirB: Direction): Int {
        val wanted = setOf(dirA, dirB)
        for (rot in 0..3) {
            val ports = pieceType.basePorts.map { it.rotateCW(rot) }.toSet()
            if (ports == wanted) return rot
        }
        return 0
    }
}
