package com.example.ui.wellness.labflow

/**
 * Deterministic BFS fluid & vapor flow simulation engine for LabFlow.
 *
 * Enforces mutual port connections (`dir in A.openPorts()` and `dir.opposite() in B.openPorts()`),
 * non-mixing independent lanes for `CROSS_BRIDGE` (`LEFT<->RIGHT` vs `TOP<->BOTTOM`),
 * phase-selective barriers (`VAPOR_GATE`, `LIQUID_SEAL`), separation units (`DECANTER`,
 * `FRACTIONATING_COLUMN`), synthesis (`REACTOR`), thermal transformations (`HEATER`, `CONDENSER`),
 * strict leak detection, and tile-level diagnostic flow errors.
 */
object LabFlowEngine {

    private enum class FlowLane {
        MAIN,
        BRIDGE_HORIZONTAL,
        BRIDGE_VERTICAL
    }

    private data class FlowNode(
        val row: Int,
        val col: Int,
        val lane: FlowLane,
        val stream: FlowStream,
        val step: Int,
        val incomingDir: Direction? = null
    )

    fun simulateFlow(
        grid: List<List<Tile>>,
        requiresCondenser: Boolean = grid.flatten().any {
            it.type == PieceType.CONDENSER || it.type == PieceType.VAPOR_GATE || it.type == PieceType.FRACTIONATING_COLUMN
        },
        reactorOutputFluid: FluidState = FluidState.SYNTHESIS_PRODUCT
    ): FlowSimulationResult {
        val rows = grid.size
        val cols = grid.firstOrNull()?.size ?: 0
        if (rows == 0 || cols == 0) {
            return FlowSimulationResult(
                cellFluids = emptyList(),
                cellPhases = emptyList(),
                cellSteps = emptyList(),
                cellFlowDirections = emptyMap(),
                bridgeHorizontalStreams = emptyMap(),
                bridgeVerticalStreams = emptyMap(),
                leaks = emptyList(),
                flowErrors = emptyList(),
                targetStatuses = emptyMap(),
                maxStep = 0,
                isSolved = false,
                feedbackMessage = "Bench grid is empty."
            )
        }

        val cellFluids = MutableList(rows) { MutableList(cols) { FluidState.EMPTY } }
        val cellPhases = MutableList(rows) { MutableList(cols) { FlowPhase.LIQUID } }
        val cellSteps = MutableList(rows) { MutableList(cols) { -1 } }
        val cellFlowDirections = mutableMapOf<Pair<Int, Int>, Direction>()
        val bridgeHStreams = mutableMapOf<Pair<Int, Int>, FlowStream>()
        val bridgeVStreams = mutableMapOf<Pair<Int, Int>, FlowStream>()
        val leaks = LinkedHashSet<Leak>()
        val flowErrors = ArrayList<FlowError>()
        val visitedLaneStreams = mutableSetOf<Triple<Int, Int, FlowLane>>()
        val reactorInputs = mutableMapOf<Pair<Int, Int>, MutableMap<Direction, FlowStream>>()
        val firedReactors = mutableSetOf<Pair<Int, Int>>()
        val queue = ArrayDeque<FlowNode>()

        var hasSource = false
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val tile = grid[r][c]
                if (tile.type == PieceType.SOURCE) {
                    hasSource = true
                    val startStream = FlowStream(tile.emittedFluid, tile.emittedPhase)
                    cellFluids[r][c] = startStream.fluid
                    cellPhases[r][c] = startStream.phase
                    cellSteps[r][c] = 0
                    tile.openPorts().firstOrNull()?.let { cellFlowDirections[r to c] = it }
                    visitedLaneStreams.add(Triple(r, c, FlowLane.MAIN))
                    queue.addLast(FlowNode(r, c, FlowLane.MAIN, startStream, 0, incomingDir = null))
                }
            }
        }

        var maxStep = 0

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val tile = grid[current.row][current.col]
            if (current.step > maxStep) {
                maxStep = current.step
            }

            // TARGET flasks accept flow and do not emit downstream
            if (tile.type == PieceType.TARGET) {
                continue
            }

            // Determine outgoing (Direction, FlowStream) pairs for this tile
            val outgoingBranches: List<Pair<Direction, FlowStream>> = when (tile.type) {
                PieceType.CROSS_BRIDGE -> {
                    val dirs = if (current.lane == FlowLane.BRIDGE_HORIZONTAL) {
                        listOf(Direction.LEFT, Direction.RIGHT)
                    } else {
                        listOf(Direction.TOP, Direction.BOTTOM)
                    }
                    dirs.filter { it != current.incomingDir }.map { it to current.stream }
                }

                PieceType.DECANTER -> {
                    val (inletPort, organicPort, aqueousPort) = tile.decanterPorts()
                    if (current.incomingDir != inletPort) {
                        flowErrors.add(
                            FlowError(
                                row = tile.row,
                                col = tile.col,
                                direction = current.incomingDir,
                                kind = FlowErrorKind.UNIT_PORT_MISMATCH,
                                message = "Separatory Funnel expects feed into its top inlet port."
                            )
                        )
                        emptyList()
                    } else if (current.stream.fluid != FluidState.IMMISCIBLE_MIX || current.stream.phase != FlowPhase.LIQUID) {
                        flowErrors.add(
                            FlowError(
                                row = tile.row,
                                col = tile.col,
                                direction = current.incomingDir,
                                kind = FlowErrorKind.UNIT_PORT_MISMATCH,
                                message = "Separatory Funnel separates an Immiscible Liquid Mix (Organic + Aqueous)."
                            )
                        )
                        emptyList()
                    } else {
                        listOf(
                            organicPort to FlowStream(FluidState.ORGANIC_LAYER, FlowPhase.LIQUID),
                            aqueousPort to FlowStream(FluidState.AQUEOUS_LAYER, FlowPhase.LIQUID)
                        )
                    }
                }

                PieceType.FRACTIONATING_COLUMN -> {
                    val (inletPort, volatilePort, heavyPort) = tile.columnPorts()
                    if (current.incomingDir != inletPort) {
                        flowErrors.add(
                            FlowError(
                                row = tile.row,
                                col = tile.col,
                                direction = current.incomingDir,
                                kind = FlowErrorKind.UNIT_PORT_MISMATCH,
                                message = "Fractionating Column expects feed at its side inlet port."
                            )
                        )
                        emptyList()
                    } else if (current.stream.fluid != FluidState.BINARY_DISTILL_MIX) {
                        flowErrors.add(
                            FlowError(
                                row = tile.row,
                                col = tile.col,
                                direction = current.incomingDir,
                                kind = FlowErrorKind.UNIT_PORT_MISMATCH,
                                message = "Fractionating Column requires a Binary Distillation Mix."
                            )
                        )
                        emptyList()
                    } else if (current.stream.phase != FlowPhase.VAPOR) {
                        flowErrors.add(
                            FlowError(
                                row = tile.row,
                                col = tile.col,
                                direction = current.incomingDir,
                                kind = FlowErrorKind.UNIT_PORT_MISMATCH,
                                message = "Heat the Binary Mix through Heat Flask BEFORE entering the Fractionating Column!"
                            )
                        )
                        emptyList()
                    } else {
                        listOf(
                            volatilePort to FlowStream(FluidState.VOLATILE_FRACTION, FlowPhase.VAPOR),
                            heavyPort to FlowStream(FluidState.HEAVY_FRACTION, FlowPhase.LIQUID)
                        )
                    }
                }

                PieceType.REACTOR -> {
                    val (inA, inB, outPort) = tile.reactorPorts()
                    if (current.incomingDir != inA && current.incomingDir != inB) {
                        flowErrors.add(
                            FlowError(
                                row = tile.row,
                                col = tile.col,
                                direction = current.incomingDir,
                                kind = FlowErrorKind.UNIT_PORT_MISMATCH,
                                message = "Synthesis Reactor output port cannot accept reverse flow."
                            )
                        )
                        emptyList()
                    } else if (current.stream.phase != FlowPhase.LIQUID) {
                        flowErrors.add(
                            FlowError(
                                row = tile.row,
                                col = tile.col,
                                direction = current.incomingDir,
                                kind = FlowErrorKind.REACTOR_NEEDS_TWO_REAGENTS,
                                message = "Synthesis Reactor requires condensed LIQUID reagents."
                            )
                        )
                        emptyList()
                    } else {
                        val pos = tile.row to tile.col
                        val inputs = reactorInputs.getOrPut(pos) { mutableMapOf() }
                        inputs[current.incomingDir] = current.stream
                        val sA = inputs[inA]
                        val sB = inputs[inB]
                        if (sA != null && sB != null && pos !in firedReactors) {
                            if (sA.fluid == sB.fluid) {
                                flowErrors.add(
                                    FlowError(
                                        row = tile.row,
                                        col = tile.col,
                                        kind = FlowErrorKind.REACTOR_NEEDS_TWO_REAGENTS,
                                        message = "Synthesis Reactor needs two distinct reagents (A + B)."
                                    )
                                )
                                emptyList()
                            } else {
                                firedReactors.add(pos)
                                val outStream = FlowStream(reactorOutputFluid, FlowPhase.LIQUID)
                                cellFluids[tile.row][tile.col] = outStream.fluid
                                cellPhases[tile.row][tile.col] = outStream.phase
                                cellFlowDirections[pos] = outPort
                                listOf(outPort to outStream)
                            }
                        } else {
                            emptyList()
                        }
                    }
                }

                else -> {
                    val outPorts = tile.openPorts().filter { it != current.incomingDir }
                    outPorts.map { it to current.stream }
                }
            }

            if (outgoingBranches.isNotEmpty() && (tile.row to tile.col) !in cellFlowDirections) {
                cellFlowDirections[tile.row to tile.col] = outgoingBranches.first().first
            }

            for ((dir, outgoingStream) in outgoingBranches) {
                val nr = current.row + dir.dRow
                val nc = current.col + dir.dCol
                if (nr !in 0 until rows || nc !in 0 until cols) {
                    val leak = Leak(current.row, current.col, dir)
                    leaks.add(leak)
                    flowErrors.add(
                        FlowError(
                            row = current.row,
                            col = current.col,
                            direction = dir,
                            kind = FlowErrorKind.LEAK,
                            message = "Open port leak at row ${current.row + 1}, col ${current.col + 1}!"
                        )
                    )
                    continue
                }

                val neighbor = grid[nr][nc]
                val incomingPort = dir.opposite()
                if (incomingPort !in neighbor.openPorts()) {
                    val leak = Leak(current.row, current.col, dir)
                    leaks.add(leak)
                    flowErrors.add(
                        FlowError(
                            row = current.row,
                            col = current.col,
                            direction = dir,
                            kind = FlowErrorKind.LEAK,
                            message = "Leak at row ${current.row + 1}, col ${current.col + 1} (${dir.name.lowercase()}) — seal open ports!"
                        )
                    )
                    continue
                }

                // Enforce phase-selective barrier rules BEFORE advancing through the barrier
                if (neighbor.type == PieceType.VAPOR_GATE && outgoingStream.phase != FlowPhase.VAPOR) {
                    if (cellSteps[nr][nc] == -1 || current.step + 1 < cellSteps[nr][nc]) {
                        cellSteps[nr][nc] = current.step + 1
                    }
                    flowErrors.add(
                        FlowError(
                            row = nr,
                            col = nc,
                            direction = incomingPort,
                            kind = FlowErrorKind.VAPOR_GATE_BLOCKED_LIQUID,
                            message = "Vapor Membrane blocked LIQUID — heat stream into VAPOR first!"
                        )
                    )
                    continue
                }

                if (neighbor.type == PieceType.LIQUID_SEAL && outgoingStream.phase != FlowPhase.LIQUID) {
                    if (cellSteps[nr][nc] == -1 || current.step + 1 < cellSteps[nr][nc]) {
                        cellSteps[nr][nc] = current.step + 1
                    }
                    flowErrors.add(
                        FlowError(
                            row = nr,
                            col = nc,
                            direction = incomingPort,
                            kind = FlowErrorKind.LIQUID_SEAL_BLOCKED_VAPOR,
                            message = "Liquid Trap blocked VAPOR — condense into LIQUID first!"
                        )
                    )
                    continue
                }

                val nextLane = when (neighbor.type) {
                    PieceType.CROSS_BRIDGE -> {
                        if (incomingPort == Direction.LEFT || incomingPort == Direction.RIGHT) {
                            FlowLane.BRIDGE_HORIZONTAL
                        } else {
                            FlowLane.BRIDGE_VERTICAL
                        }
                    }
                    else -> FlowLane.MAIN
                }

                val transformedStream = transformStreamForTile(
                    incomingStream = outgoingStream,
                    tileType = neighbor.type,
                    requiresCondenser = requiresCondenser
                )

                val nextStep = current.step + 1
                if (cellSteps[nr][nc] == -1 || nextStep < cellSteps[nr][nc]) {
                    cellSteps[nr][nc] = nextStep
                }

                // Record visual state for neighbor cell
                val shouldUpdateCell = cellFluids[nr][nc] == FluidState.EMPTY ||
                    transformedStream.fluid.rank > cellFluids[nr][nc].rank ||
                    (neighbor.type == PieceType.CONDENSER && transformedStream.phase == FlowPhase.LIQUID)

                if (shouldUpdateCell) {
                    cellFluids[nr][nc] = transformedStream.fluid
                    cellPhases[nr][nc] = transformedStream.phase
                }
                if ((nr to nc) !in cellFlowDirections) {
                    val outDir = neighbor.openPorts().firstOrNull { it != incomingPort } ?: dir
                    cellFlowDirections[nr to nc] = outDir
                }

                if (neighbor.type == PieceType.CROSS_BRIDGE) {
                    val pos = nr to nc
                    if (nextLane == FlowLane.BRIDGE_HORIZONTAL) {
                        bridgeHStreams[pos] = transformedStream
                    } else if (nextLane == FlowLane.BRIDGE_VERTICAL) {
                        bridgeVStreams[pos] = transformedStream
                    }
                }

                // Reactor may be visited twice (once from each input port), other tiles once per lane
                val visitKey = Triple(nr, nc, nextLane)
                val allowVisit = if (neighbor.type == PieceType.REACTOR) {
                    (nr to nc) !in firedReactors
                } else {
                    visitedLaneStreams.add(visitKey)
                }

                if (allowVisit) {
                    queue.addLast(
                        FlowNode(
                            row = nr,
                            col = nc,
                            lane = nextLane,
                            stream = transformedStream,
                            step = nextStep,
                            incomingDir = incomingPort
                        )
                    )
                }
            }
        }

        // Check any Reactor that only received 1 reagent input
        for ((pos, inputs) in reactorInputs) {
            if (pos !in firedReactors && inputs.size == 1) {
                flowErrors.add(
                    FlowError(
                        row = pos.first,
                        col = pos.second,
                        kind = FlowErrorKind.REACTOR_NEEDS_TWO_REAGENTS,
                        message = "Synthesis Reactor received only 1 reagent — connect both inputs!"
                    )
                )
            }
        }

        val targetStatuses = linkedMapOf<Pair<Int, Int>, TargetStatus>()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val tile = grid[r][c]
                if (tile.type == PieceType.TARGET) {
                    val reachedFluid = cellFluids[r][c]
                    val reachedPhase = cellPhases[r][c]
                    val satisfied = reachedFluid == tile.requiredFluid && reachedPhase == tile.requiredPhase
                    targetStatuses[r to c] = TargetStatus(
                        row = r,
                        col = c,
                        requiredFluid = tile.requiredFluid,
                        requiredPhase = tile.requiredPhase,
                        reachedFluid = reachedFluid,
                        reachedPhase = reachedPhase,
                        isSatisfied = satisfied
                    )
                    if (!satisfied && reachedFluid != FluidState.EMPTY) {
                        if (reachedPhase == FlowPhase.VAPOR && tile.requiredPhase == FlowPhase.LIQUID) {
                            flowErrors.add(
                                FlowError(
                                    row = r,
                                    col = c,
                                    kind = FlowErrorKind.UNCONDENSED_VAPOR_AT_TARGET,
                                    message = if (reachedFluid == FluidState.HEATED_INTERMEDIATE) {
                                        "Heated intermediate needs cooling — route through Condenser!"
                                    } else {
                                        "Uncondensed VAPOR reached receiver — pass through Condenser first!"
                                    }
                                )
                            )
                        } else {
                            flowErrors.add(
                                FlowError(
                                    row = r,
                                    col = c,
                                    kind = FlowErrorKind.WRONG_FLUID_AT_TARGET,
                                    message = "Target expected ${tile.requiredFluid.displayLabel} (${tile.requiredPhase.displayLabel}), received ${reachedFluid.displayLabel}."
                                )
                            )
                        }
                    }
                }
            }
        }

        val hasTargets = targetStatuses.isNotEmpty()
        val allTargetsSatisfied = hasTargets && targetStatuses.values.all { it.isSatisfied }
        val blockingErrors = flowErrors.filter { it.kind != FlowErrorKind.WRONG_FLUID_AT_TARGET && it.kind != FlowErrorKind.UNCONDENSED_VAPOR_AT_TARGET }
        val isSolved = hasSource && hasTargets && leaks.isEmpty() && blockingErrors.isEmpty() && allTargetsSatisfied

        val feedbackMessage = buildFeedbackMessage(
            hasSource = hasSource,
            leaks = leaks.toList(),
            flowErrors = flowErrors,
            targetStatuses = targetStatuses.values.toList(),
            isSolved = isSolved
        )

        return FlowSimulationResult(
            cellFluids = cellFluids.map { it.toList() },
            cellPhases = cellPhases.map { it.toList() },
            cellSteps = cellSteps.map { it.toList() },
            cellFlowDirections = cellFlowDirections.toMap(),
            bridgeHorizontalStreams = bridgeHStreams.toMap(),
            bridgeVerticalStreams = bridgeVStreams.toMap(),
            leaks = leaks.toList(),
            flowErrors = flowErrors.distinctBy { Triple(it.row, it.col, it.kind) },
            targetStatuses = targetStatuses,
            maxStep = maxStep,
            isSolved = isSolved,
            feedbackMessage = feedbackMessage
        )
    }

    private fun transformStreamForTile(
        incomingStream: FlowStream,
        tileType: PieceType,
        requiresCondenser: Boolean
    ): FlowStream {
        return when (tileType) {
            PieceType.HEATER -> {
                when (incomingStream.fluid) {
                    FluidState.RAW_REACTANT -> {
                        if (requiresCondenser) {
                            FlowStream(FluidState.HEATED_INTERMEDIATE, FlowPhase.VAPOR)
                        } else {
                            FlowStream(FluidState.PRODUCT, FlowPhase.LIQUID)
                        }
                    }
                    FluidState.EMPTY -> incomingStream
                    else -> FlowStream(incomingStream.fluid, FlowPhase.VAPOR)
                }
            }
            PieceType.CONDENSER -> {
                when {
                    incomingStream.fluid == FluidState.HEATED_INTERMEDIATE ->
                        FlowStream(FluidState.PRODUCT, FlowPhase.LIQUID)
                    incomingStream.phase == FlowPhase.VAPOR ->
                        FlowStream(incomingStream.fluid, FlowPhase.LIQUID)
                    else -> incomingStream
                }
            }
            else -> incomingStream
        }
    }

    private fun buildFeedbackMessage(
        hasSource: Boolean,
        leaks: List<Leak>,
        flowErrors: List<FlowError>,
        targetStatuses: List<TargetStatus>,
        isSolved: Boolean
    ): String {
        if (!hasSource) {
            return "Place a Feed Flask (Source) on the bench to begin flow."
        }
        if (targetStatuses.isEmpty()) {
            return "Place at least one Target Flask on the bench."
        }
        if (leaks.isNotEmpty()) {
            val first = leaks.first()
            return "Leak at row ${first.row + 1}, col ${first.col + 1} (${first.direction.name.lowercase()}) — seal open ports!"
        }
        if (isSolved) {
            return "Synthesis complete! Pure yield collected with zero leaks."
        }

        val unitOrBarrierError = flowErrors.firstOrNull {
            it.kind == FlowErrorKind.VAPOR_GATE_BLOCKED_LIQUID ||
                it.kind == FlowErrorKind.LIQUID_SEAL_BLOCKED_VAPOR ||
                it.kind == FlowErrorKind.UNIT_PORT_MISMATCH ||
                it.kind == FlowErrorKind.REACTOR_NEEDS_TWO_REAGENTS
        }
        if (unitOrBarrierError != null) {
            return unitOrBarrierError.message
        }

        val unheatedTarget = targetStatuses.firstOrNull {
            it.reachedFluid == FluidState.RAW_REACTANT &&
                (it.requiredFluid == FluidState.PRODUCT || it.requiredFluid == FluidState.HEATED_INTERMEDIATE)
        }
        if (unheatedTarget != null) {
            return "Reactant reached flask unheated — route through Heat Flask first!"
        }

        val uncooledTarget = targetStatuses.firstOrNull {
            it.reachedFluid == FluidState.HEATED_INTERMEDIATE && it.requiredFluid == FluidState.PRODUCT
        }
        if (uncooledTarget != null) {
            return "Heated intermediate needs cooling — route through Condenser!"
        }

        val vaporTarget = flowErrors.firstOrNull { it.kind == FlowErrorKind.UNCONDENSED_VAPOR_AT_TARGET }
        if (vaporTarget != null) {
            return vaporTarget.message
        }

        val wrongTarget = targetStatuses.firstOrNull {
            it.reachedFluid != FluidState.EMPTY &&
                (it.reachedFluid != it.requiredFluid || it.reachedPhase != it.requiredPhase)
        }
        if (wrongTarget != null) {
            return "Target expected ${wrongTarget.requiredFluid.displayLabel}, received ${wrongTarget.reachedFluid.displayLabel}."
        }

        return "Flow stopped short — connect tubing to all target flasks."
    }
}
