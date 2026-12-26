package com.example.ui.wellness.labflow

enum class Direction(val dRow: Int, val dCol: Int) {
    TOP(-1, 0),
    RIGHT(0, 1),
    BOTTOM(1, 0),
    LEFT(0, -1);

    fun opposite(): Direction = when (this) {
        TOP -> BOTTOM
        RIGHT -> LEFT
        BOTTOM -> TOP
        LEFT -> RIGHT
    }

    fun rotateCW(steps: Int): Direction {
        val norm = ((steps % 4) + 4) % 4
        val order = entries
        return order[(ordinal + norm) % 4]
    }
}

enum class FlowPhase(val displayLabel: String) {
    LIQUID("Liquid"),
    VAPOR("Vapor")
}

enum class FluidState(val rank: Int, val displayLabel: String) {
    EMPTY(0, "Empty"),
    RAW_REACTANT(1, "Raw Reactant"),
    RAW_SOLVENT(2, "Raw Solvent"),
    HEATED_INTERMEDIATE(3, "Heated Vapor"),
    PRODUCT(4, "Purified Product"),
    REAGENT_A(5, "Reagent A"),
    REAGENT_B(6, "Reagent B"),
    IMMISCIBLE_MIX(7, "Immiscible Mix"),
    ORGANIC_LAYER(8, "Organic Layer"),
    AQUEOUS_LAYER(9, "Aqueous Layer"),
    BINARY_DISTILL_MIX(10, "Distillation Mix"),
    VOLATILE_FRACTION(11, "Volatile Fraction"),
    HEAVY_FRACTION(12, "Heavy Fraction"),
    SYNTHESIS_PRODUCT(13, "Synthesis Product");

    val isMixture: Boolean
        get() = this == IMMISCIBLE_MIX || this == BINARY_DISTILL_MIX
}

data class FlowStream(
    val fluid: FluidState = FluidState.EMPTY,
    val phase: FlowPhase = FlowPhase.LIQUID
) {
    val isEmpty: Boolean get() = fluid == FluidState.EMPTY
}

enum class PieceType(
    val displayName: String,
    val basePorts: Set<Direction>
) {
    EMPTY("Empty", emptySet()),
    BLOCKED("Lab Bench Obstacle", emptySet()),
    SOURCE("Feed Flask", setOf(Direction.TOP)),
    TARGET("Target Flask", setOf(Direction.TOP)),
    STRAIGHT("Straight Tube", setOf(Direction.LEFT, Direction.RIGHT)),
    CORNER("90° Elbow", setOf(Direction.TOP, Direction.RIGHT)),
    T_SPLIT("T-Junction", setOf(Direction.LEFT, Direction.RIGHT, Direction.BOTTOM)),
    CROSS_BRIDGE("Overpass Bridge", setOf(Direction.TOP, Direction.RIGHT, Direction.BOTTOM, Direction.LEFT)),
    HEATER("Heat Flask", setOf(Direction.LEFT, Direction.RIGHT)),
    CONDENSER("Liebig Condenser", setOf(Direction.LEFT, Direction.RIGHT)),
    DECANTER("Separatory Funnel", setOf(Direction.TOP, Direction.RIGHT, Direction.BOTTOM)),
    FRACTIONATING_COLUMN("Fractionating Column", setOf(Direction.LEFT, Direction.TOP, Direction.BOTTOM)),
    REACTOR("Synthesis Reactor", setOf(Direction.TOP, Direction.BOTTOM, Direction.RIGHT)),
    VAPOR_GATE("Vapor Membrane", setOf(Direction.LEFT, Direction.RIGHT)),
    LIQUID_SEAL("Liquid Trap", setOf(Direction.LEFT, Direction.RIGHT))
}

data class Tile(
    val row: Int,
    val col: Int,
    val type: PieceType = PieceType.EMPTY,
    val rotation: Int = 0,
    val isFixed: Boolean = false,
    val requiredFluid: FluidState = FluidState.RAW_REACTANT,
    val requiredPhase: FlowPhase = FlowPhase.LIQUID,
    val emittedFluid: FluidState = FluidState.RAW_REACTANT,
    val emittedPhase: FlowPhase = FlowPhase.LIQUID
) {
    val normalizedRotation: Int
        get() = ((rotation % 4) + 4) % 4
}

/**
 * Single source of truth for tile port orientations.
 * BOTH LabFlowEngine and the Canvas Renderer MUST use this exact function.
 */
fun Tile.openPorts(): Set<Direction> {
    if (type.basePorts.isEmpty()) return emptySet()
    val steps = normalizedRotation
    return type.basePorts.map { it.rotateCW(steps) }.toSet()
}

fun Tile.decanterPorts(): Triple<Direction, Direction, Direction> {
    val rot = normalizedRotation
    // Base: TOP = inlet, RIGHT = organic (green), BOTTOM = aqueous (cyan)
    return Triple(
        Direction.TOP.rotateCW(rot),
        Direction.RIGHT.rotateCW(rot),
        Direction.BOTTOM.rotateCW(rot)
    )
}

fun Tile.columnPorts(): Triple<Direction, Direction, Direction> {
    val rot = normalizedRotation
    // Base: LEFT = inlet, TOP = volatile vapor (sky-cyan), BOTTOM = heavy liquid (gold)
    return Triple(
        Direction.LEFT.rotateCW(rot),
        Direction.TOP.rotateCW(rot),
        Direction.BOTTOM.rotateCW(rot)
    )
}

fun Tile.reactorPorts(): Triple<Direction, Direction, Direction> {
    val rot = normalizedRotation
    // Base: TOP + BOTTOM = inputs, RIGHT = output
    return Triple(
        Direction.TOP.rotateCW(rot),
        Direction.BOTTOM.rotateCW(rot),
        Direction.RIGHT.rotateCW(rot)
    )
}

data class Leak(
    val row: Int,
    val col: Int,
    val direction: Direction
)

enum class FlowErrorKind {
    LEAK,
    VAPOR_GATE_BLOCKED_LIQUID,
    LIQUID_SEAL_BLOCKED_VAPOR,
    UNCONDENSED_VAPOR_AT_TARGET,
    WRONG_FLUID_AT_TARGET,
    UNIT_PORT_MISMATCH,
    REACTOR_NEEDS_TWO_REAGENTS
}

data class FlowError(
    val row: Int,
    val col: Int,
    val direction: Direction? = null,
    val kind: FlowErrorKind,
    val message: String
)

data class TargetStatus(
    val row: Int,
    val col: Int,
    val requiredFluid: FluidState,
    val requiredPhase: FlowPhase,
    val reachedFluid: FluidState,
    val reachedPhase: FlowPhase,
    val isSatisfied: Boolean
)

data class FlowSimulationResult(
    val cellFluids: List<List<FluidState>>,
    val cellPhases: List<List<FlowPhase>>,
    val cellSteps: List<List<Int>>,
    val cellFlowDirections: Map<Pair<Int, Int>, Direction>,
    val bridgeHorizontalStreams: Map<Pair<Int, Int>, FlowStream>,
    val bridgeVerticalStreams: Map<Pair<Int, Int>, FlowStream>,
    val leaks: List<Leak>,
    val flowErrors: List<FlowError>,
    val targetStatuses: Map<Pair<Int, Int>, TargetStatus>,
    val maxStep: Int,
    val isSolved: Boolean,
    val feedbackMessage: String
) {
    val bridgeHorizontalFluids: Map<Pair<Int, Int>, FluidState>
        get() = bridgeHorizontalStreams.mapValues { it.value.fluid }

    val bridgeVerticalFluids: Map<Pair<Int, Int>, FluidState>
        get() = bridgeVerticalStreams.mapValues { it.value.fluid }
}
