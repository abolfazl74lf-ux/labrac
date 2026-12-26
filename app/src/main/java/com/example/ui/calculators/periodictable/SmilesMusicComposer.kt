package com.example.ui.calculators.periodictable

import kotlin.math.abs

/**
 * A single polyphonic musical event produced by [SmilesMusicComposer].
 */
data class MusicalEvent(
    val melodyNotes: List<Int>,
    val accompanimentNotes: List<Int> = emptyList(),
    val durationMs: Long,
    val sustainMs: Long = durationMs,
    val velocity: Float = 0.78f,
    val accompanimentVelocity: Float = 0.32f,
    val elementSymbol: String? = null,
    val isRest: Boolean = false,
    val isChordEvent: Boolean = false,
    val isLegato: Boolean = false,
    val strumSpreadMs: Long = 0L,
    val label: String = ""
)

/**
 * Captures a single manual Periodic Table tap in Music Mode so playback can
 * reproduce the user's exact played pitches and natural tap timing.
 */
data class RecordedElementTap(
    val symbol: String,
    val midiNote: Int,
    val frequencyHz: Float,
    val gapBeforeMs: Long,
    val recordedScale: MusicalScale = MusicalScale.PENTATONIC
)

/**
 * Clamps elapsed time between manual Periodic Table taps into a natural musical range.
 */
fun clampRecordedTapGapMs(elapsedMs: Long, hasPreviousTap: Boolean): Long {
    if (!hasPreviousTap) return 0L
    return elapsedMs.coerceIn(140L, 1100L)
}

/**
 * Resolves the MIDI note to play for a [RecordedElementTap]:
 * preserves the exact recorded MIDI note when [currentScale] matches [tap.recordedScale],
 * and adapts cleanly via [ElementPitchMapper] if the user switched scales before playback.
 */
fun resolveRecordedTapMidi(
    tap: RecordedElementTap,
    currentScale: MusicalScale,
    element: Element?
): Int {
    if (currentScale == tap.recordedScale || element == null) {
        return tap.midiNote
    }
    return ElementPitchMapper.getMidiNote(element, currentScale)
}

/**
 * Removes the trailing [symbol] (or last element/character token) from [formula] when Backspace is pressed.
 */
fun removeLastElementFromFormula(
    formula: String,
    symbol: String?,
    twoLetterElements: Set<String> = SmilesMusicComposer.TWO_LETTER_ELEMENT_SYMBOLS
): String {
    if (formula.isEmpty()) return ""
    if (!symbol.isNullOrEmpty() && formula.endsWith(symbol)) {
        return formula.dropLast(symbol.length)
    }
    if (formula.length >= 2) {
        val lastTwo = formula.takeLast(2)
        if (lastTwo in twoLetterElements) {
            return formula.dropLast(2)
        }
    }
    return formula.dropLast(1)
}

/**
 * Structured token parsed from a SMILES string.
 */
sealed interface SmilesMusicToken {
    data class Atom(
        val symbol: String,
        val isAromatic: Boolean = false,
        val charge: Int = 0,
        val inBracket: Boolean = false
    ) : SmilesMusicToken

    data class Bond(val kind: BondKind) : SmilesMusicToken
    data object BranchOpen : SmilesMusicToken
    data object BranchClose : SmilesMusicToken
    data class RingClosure(val number: Int) : SmilesMusicToken
    data object FragmentSeparator : SmilesMusicToken
}

enum class BondKind { SINGLE, DOUBLE, TRIPLE, AROMATIC }

/**
 * Composes calm, lyrical, unhurried melodies from SMILES strings
 * strictly quantized to the active [MusicalScale] (Pentatonic or Major).
 */
object SmilesMusicComposer {

    private const val MIN_ACCOMP_MIDI = 48 // C3
    private const val MAX_ACCOMP_MIDI = 57 // A3
    private const val MIN_MELODY_MIDI = 55 // G3
    private const val MAX_MELODY_MIDI = 76 // E5

    val TWO_LETTER_ELEMENT_SYMBOLS = setOf(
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

    private val HALOGENS = setOf("F", "Cl", "Br", "I", "At", "Ts")
    private val METALS = setOf(
        "Li", "Be", "Na", "Mg", "Al", "K", "Ca", "Sc", "Ti", "V", "Cr", "Mn",
        "Fe", "Co", "Ni", "Cu", "Zn", "Ga", "Rb", "Sr", "Y", "Zr", "Nb", "Mo",
        "Tc", "Ru", "Rh", "Pd", "Ag", "Cd", "In", "Sn", "Cs", "Ba", "Pt", "Au", "Hg", "Pb"
    )

    // Gentle lyrical contour wave within ±1..±2 scale degrees
    private val CARBON_WAVE_STEPS = intArrayOf(1, 2, -1, 1, -2, 1)
    private val AROMATIC_WAVE_STEPS = intArrayOf(1, -1, 2, -1, 1, -2)

    // Calm ~76-86 BPM rhythmic feel (360ms–440ms standard backbone; 280ms–320ms passing)
    private val BACKBONE_DURATIONS_MS = longArrayOf(400L, 420L, 410L, 440L)
    private val PASSING_DURATIONS_MS = longArrayOf(295L, 315L, 285L, 310L)

    // Single warm bass root per 4-note phrase (C3..A3, MIDI 48..57): I → vi → IV → V
    private val BASS_ROOT_PROGRESSION = intArrayOf(48, 57, 53, 55)
    private val BASS_CHORD_LABELS = listOf("I", "vi", "IV", "V")

    /**
     * Parses a SMILES string into structured [SmilesMusicToken] items, handling two-letter atoms,
     * bracketed ions (`[Na+]`, `[Cl-]`, `[NH4+]`), lowercase aromatic atoms, bonds, branches,
     * ring closures, and fragment separators (`.`).
     */
    fun tokenize(smiles: String): List<SmilesMusicToken> {
        if (smiles.isBlank()) return emptyList()
        val input = smiles.trim()
        val tokens = ArrayList<SmilesMusicToken>(input.length)
        var i = 0

        while (i < input.length) {
            val ch = input[i]
            when {
                ch == '[' -> {
                    val end = input.indexOf(']', startIndex = i + 1)
                    if (end == -1) {
                        i++
                    } else {
                        val content = input.substring(i + 1, end)
                        tokens.addAll(parseBracketAtom(content))
                        i = end + 1
                    }
                }
                ch == '(' -> {
                    tokens.add(SmilesMusicToken.BranchOpen)
                    i++
                }
                ch == ')' -> {
                    tokens.add(SmilesMusicToken.BranchClose)
                    i++
                }
                ch == '=' -> {
                    tokens.add(SmilesMusicToken.Bond(BondKind.DOUBLE))
                    i++
                }
                ch == '#' -> {
                    tokens.add(SmilesMusicToken.Bond(BondKind.TRIPLE))
                    i++
                }
                ch == '-' -> {
                    tokens.add(SmilesMusicToken.Bond(BondKind.SINGLE))
                    i++
                }
                ch == ':' -> {
                    tokens.add(SmilesMusicToken.Bond(BondKind.AROMATIC))
                    i++
                }
                ch == '.' -> {
                    tokens.add(SmilesMusicToken.FragmentSeparator)
                    i++
                }
                ch == '%' && i + 2 < input.length &&
                    input[i + 1].isDigit() && input[i + 2].isDigit() -> {
                    val num = input.substring(i + 1, i + 3).toIntOrNull() ?: 10
                    tokens.add(SmilesMusicToken.RingClosure(num))
                    i += 3
                }
                ch in '1'..'9' -> {
                    tokens.add(SmilesMusicToken.RingClosure(ch - '0'))
                    i++
                }
                ch.isUpperCase() -> {
                    if (i + 1 < input.length && input[i + 1].isLowerCase()) {
                        val candidate = "${ch}${input[i + 1]}"
                        if (candidate in TWO_LETTER_ELEMENT_SYMBOLS) {
                            tokens.add(SmilesMusicToken.Atom(symbol = candidate, isAromatic = false))
                            i += 2
                            continue
                        }
                    }
                    tokens.add(SmilesMusicToken.Atom(symbol = ch.toString(), isAromatic = false))
                    i++
                }
                ch.isLowerCase() -> {
                    val twoChar = if (i + 1 < input.length && input[i + 1].isLowerCase()) {
                        val candidate = "${ch.uppercaseChar()}${input[i + 1]}"
                        if (candidate in setOf("Se", "As")) candidate else null
                    } else null
                    if (twoChar != null) {
                        tokens.add(SmilesMusicToken.Atom(symbol = twoChar, isAromatic = true))
                        i += 2
                    } else {
                        val sym = ch.uppercaseChar().toString()
                        if (sym in setOf("B", "C", "N", "O", "P", "S")) {
                            tokens.add(SmilesMusicToken.Atom(symbol = sym, isAromatic = true))
                        }
                        i++
                    }
                }
                else -> i++
            }
        }
        return tokens
    }

    private fun parseBracketAtom(content: String): List<SmilesMusicToken> {
        var j = 0
        while (j < content.length && content[j].isDigit()) j++
        if (j >= content.length) return emptyList()

        val first = content[j]
        val isAromatic = first.isLowerCase()
        val symbol: String
        if (j + 1 < content.length && content[j + 1].isLowerCase()) {
            val candidate = "${first.uppercaseChar()}${content[j + 1]}"
            if (candidate in TWO_LETTER_ELEMENT_SYMBOLS) {
                symbol = candidate
                j += 2
            } else {
                symbol = first.uppercaseChar().toString()
                j++
            }
        } else {
            symbol = first.uppercaseChar().toString()
            j++
        }

        var charge = 0
        var k = j
        while (k < content.length) {
            when (content[k]) {
                '+' -> {
                    val digit = if (k + 1 < content.length && content[k + 1].isDigit()) {
                        val d = content[k + 1] - '0'
                        k++
                        d
                    } else 1
                    charge += digit
                }
                '-' -> {
                    val digit = if (k + 1 < content.length && content[k + 1].isDigit()) {
                        val d = content[k + 1] - '0'
                        k++
                        d
                    } else 1
                    charge -= digit
                }
            }
            k++
        }

        return listOf(
            SmilesMusicToken.Atom(
                symbol = symbol,
                isAromatic = isAromatic,
                charge = charge,
                inBracket = true
            )
        )
    }

    /**
     * Composes a calm, lyrical, unhurried musical piece for [smiles] in [scale].
     */
    fun compose(
        smiles: String,
        scale: MusicalScale,
        elementBySymbol: Map<String, Element>
    ): List<MusicalEvent> {
        val tokens = tokenize(smiles)
        if (tokens.isEmpty()) return emptyList()

        val melodyScale = buildScalePitches(scale, MIN_MELODY_MIDI, MAX_MELODY_MIDI)
        if (melodyScale.isEmpty()) return emptyList()

        val validAtoms = tokens.filterIsInstance<SmilesMusicToken.Atom>()
            .filter { it.symbol in elementBySymbol || it.symbol == "H" }
        if (validAtoms.isEmpty()) return emptyList()

        // Expand very short molecules (<= 3 atoms, e.g. Water "O", Salt "[Na+][Cl-]")
        // into calm, gentle 5-note motifs.
        if (validAtoms.size <= 3) {
            val shortPiece = composeShortMoleculeMotif(
                smiles = smiles.trim(),
                atoms = validAtoms,
                tokens = tokens,
                scale = scale,
                melodyScale = melodyScale,
                elementBySymbol = elementBySymbol
            )
            return applyFinalRitardandoAndCadence(shortPiece, scale, melodyScale, validAtoms.last().symbol)
        }

        val events = ArrayList<MusicalEvent>(validAtoms.size + 8)
        val c4Idx = melodyScale.indexOfFirst { it >= 60 }.coerceIn(0, melodyScale.lastIndex)

        var cursor = c4Idx
        var branchDepth = 0
        var branchBias = 0
        var pendingBond = BondKind.SINGLE
        var ringClosurePending = false
        var pendingPhraseBreath = false
        var pendingBranchBreath = false
        var beatIndex = 0
        var consecutiveSymbol: String? = null
        var consecutiveCount = 0
        var lastMelodyMidi: Int? = null
        var lastAtomSymbol: String? = null
        var atomSeenCount = 0

        for (token in tokens) {
            when (token) {
                is SmilesMusicToken.BranchOpen -> {
                    branchDepth++
                    branchBias = 1
                }

                is SmilesMusicToken.BranchClose -> {
                    branchDepth = (branchDepth - 1).coerceAtLeast(0)
                    branchBias = -1
                    if (atomSeenCount > 0) {
                        pendingBranchBreath = true
                    }
                }

                is SmilesMusicToken.Bond -> {
                    pendingBond = token.kind
                }

                is SmilesMusicToken.RingClosure -> {
                    ringClosurePending = true
                }

                is SmilesMusicToken.FragmentSeparator -> {
                    if (events.lastOrNull()?.isRest != true) {
                        events.add(createBreathRest(durationMs = 240L, label = "Breath"))
                    }
                    pendingPhraseBreath = false
                    pendingBranchBreath = false
                    consecutiveSymbol = null
                    consecutiveCount = 0
                    pendingBond = BondKind.SINGLE
                }

                is SmilesMusicToken.Atom -> {
                    if (token.symbol !in elementBySymbol && token.symbol != "H") {
                        pendingBond = BondKind.SINGLE
                        continue
                    }

                    // Insert a soft breathing micro-rest (180ms–260ms) before the next atom
                    // at phrase boundaries (every 4 notes) or after closing a branch ')'
                    if ((pendingPhraseBreath || pendingBranchBreath) && events.lastOrNull()?.isRest != true) {
                        val breathMs = if (pendingPhraseBreath) 250L else 225L
                        events.add(createBreathRest(durationMs = breathMs, label = "Breath"))
                    }
                    pendingPhraseBreath = false
                    pendingBranchBreath = false

                    if (token.symbol == consecutiveSymbol) {
                        consecutiveCount++
                    } else {
                        consecutiveSymbol = token.symbol
                        consecutiveCount = 0
                    }

                    val isFirstAtom = atomSeenCount == 0
                    val isNearEnd = atomSeenCount >= validAtoms.size - 2
                    val isPhraseBeatOne = beatIndex % 4 == 0
                    val phraseIndex = beatIndex / 4

                    cursor = nextMelodyCursor(
                        atom = token,
                        currentCursor = cursor,
                        c4Idx = c4Idx,
                        melodyScale = melodyScale,
                        scale = scale,
                        branchDepth = branchDepth,
                        branchBias = branchBias,
                        consecutiveCount = consecutiveCount,
                        beatIndex = beatIndex,
                        isFirstAtom = isFirstAtom,
                        isNearEnd = isNearEnd
                    )
                    branchBias = 0

                    var primaryMidi = melodyScale[cursor]

                    // Anti-repetition guard: always step cleanly by ±1 degree rather than repeating static pitch
                    if (lastMelodyMidi != null && primaryMidi == lastMelodyMidi) {
                        val nudge = when {
                            cursor >= melodyScale.lastIndex -> -1
                            cursor <= 0 -> 1
                            beatIndex % 2 == 0 -> 1
                            else -> -1
                        }
                        cursor = (cursor + nudge).coerceIn(0, melodyScale.lastIndex)
                        primaryMidi = melodyScale[cursor]
                    }

                    // Light 2-note harmonic dyad ONLY on prominent double/triple bonds (=, #)
                    val isProminentBond = pendingBond == BondKind.DOUBLE || pendingBond == BondKind.TRIPLE
                    val melodyNotes = if (isProminentBond) {
                        buildScaleDyad(melodyScale, cursor)
                    } else {
                        listOf(primaryMidi)
                    }

                    // Single warm bass root (C3–A3, 48..57) ONLY on beat 1 of each 4-note phrase
                    val bassIdx = phraseIndex % BASS_ROOT_PROGRESSION.size
                    val accompNotes = if (isPhraseBeatOne) {
                        listOf(BASS_ROOT_PROGRESSION[bassIdx].coerceIn(MIN_ACCOMP_MIDI, MAX_ACCOMP_MIDI))
                    } else {
                        emptyList()
                    }

                    // Calm unhurried durations:
                    // - 500..640ms on heteroatoms (O, N, S, P), double/triple bonds, and ring closures
                    // - 280..320ms passing notes on consecutive/aromatic carbons off downbeats
                    // - 360..440ms standard backbone notes
                    val isSingingHeteroatom = token.symbol in setOf("O", "N")
                    val isOtherHeteroatom = token.symbol in setOf("S", "P")
                    val isPassingCarbon = !isPhraseBeatOne &&
                        !isProminentBond &&
                        !ringClosurePending &&
                        atomSeenCount < validAtoms.size - 1 &&
                        ((token.isAromatic && token.symbol == "C") ||
                            (token.symbol == "C" && consecutiveCount >= 1 && beatIndex % 2 == 1))

                    val durationMs = when {
                        pendingBond == BondKind.TRIPLE -> 640L
                        pendingBond == BondKind.DOUBLE -> 620L
                        ringClosurePending -> 600L
                        isSingingHeteroatom -> if (beatIndex % 2 == 0) 600L else 580L
                        isOtherHeteroatom -> 540L
                        isPassingCarbon -> PASSING_DURATIONS_MS[beatIndex % PASSING_DURATIONS_MS.size]
                        else -> BACKBONE_DURATIONS_MS[beatIndex % BACKBONE_DURATIONS_MS.size]
                    }

                    val sustainMs = when {
                        isProminentBond -> (durationMs * 1.45).toLong()
                        ringClosurePending || isSingingHeteroatom -> (durationMs * 1.32).toLong()
                        else -> (durationMs * 1.18).toLong()
                    }

                    // Gentle lyrical melody dynamics (0.72f..0.85f) and soft bass (0.28f..0.36f)
                    val baseVelocity = when {
                        isProminentBond -> 0.84f
                        isPhraseBeatOne || isFirstAtom -> 0.82f
                        ringClosurePending -> 0.80f
                        isSingingHeteroatom -> 0.79f
                        isPassingCarbon -> 0.73f
                        branchDepth > 0 -> 0.74f
                        else -> 0.76f + ((beatIndex % 3) * 0.02f)
                    }
                    val microHumanize = when (beatIndex % 4) {
                        0 -> 0.01f
                        1 -> -0.01f
                        2 -> 0.01f
                        else -> -0.01f
                    }
                    val velocity = (baseVelocity + microHumanize).coerceIn(0.72f, 0.85f)
                    val accompVelocity = when (bassIdx) {
                        0 -> 0.34f
                        1 -> 0.30f
                        2 -> 0.32f
                        else -> 0.33f
                    }.coerceIn(0.28f, 0.36f)

                    val bondTag = when (pendingBond) {
                        BondKind.DOUBLE -> if (lastAtomSymbol != null) "$lastAtomSymbol=${token.symbol}" else "=${token.symbol}"
                        BondKind.TRIPLE -> if (lastAtomSymbol != null) "$lastAtomSymbol#${token.symbol}" else "#${token.symbol}"
                        else -> if (isPhraseBeatOne) BASS_CHORD_LABELS[bassIdx] else ""
                    }

                    val strumSpread = if (isProminentBond && melodyNotes.size >= 2) {
                        if (pendingBond == BondKind.TRIPLE) 45L else 40L
                    } else {
                        0L
                    }

                    events.add(
                        MusicalEvent(
                            melodyNotes = melodyNotes,
                            accompanimentNotes = accompNotes,
                            durationMs = durationMs,
                            sustainMs = sustainMs,
                            velocity = velocity,
                            accompanimentVelocity = accompVelocity,
                            elementSymbol = token.symbol,
                            isRest = false,
                            isChordEvent = isProminentBond,
                            isLegato = token.isAromatic || isSingingHeteroatom,
                            strumSpreadMs = strumSpread,
                            label = bondTag
                        )
                    )

                    lastMelodyMidi = primaryMidi
                    lastAtomSymbol = token.symbol
                    pendingBond = BondKind.SINGLE
                    ringClosurePending = false
                    beatIndex++
                    atomSeenCount++

                    if (beatIndex % 4 == 0) {
                        pendingPhraseBreath = true
                    }
                }
            }
        }

        if (events.isEmpty()) return emptyList()
        return applyFinalRitardandoAndCadence(events, scale, melodyScale, lastAtomSymbol)
    }

    private fun createBreathRest(durationMs: Long, label: String): MusicalEvent =
        MusicalEvent(
            melodyNotes = emptyList(),
            accompanimentNotes = emptyList(),
            durationMs = durationMs.coerceIn(180L, 260L),
            sustainMs = 80L,
            velocity = 0f,
            accompanimentVelocity = 0f,
            elementSymbol = null,
            isRest = true,
            label = label
        )

    private fun nextMelodyCursor(
        atom: SmilesMusicToken.Atom,
        currentCursor: Int,
        c4Idx: Int,
        melodyScale: IntArray,
        scale: MusicalScale,
        branchDepth: Int,
        branchBias: Int,
        consecutiveCount: Int,
        beatIndex: Int,
        isFirstAtom: Boolean,
        isNearEnd: Boolean
    ): Int {
        val n = melodyScale.size
        val degPerOctave = scale.semitoneOffsets.size

        if (isFirstAtom) {
            return when {
                atom.symbol in METALS -> 0
                atom.symbol == "O" -> (c4Idx + 2).coerceIn(0, n - 1)
                atom.symbol == "N" -> (c4Idx + 1).coerceIn(0, n - 1)
                else -> c4Idx
            }
        }

        val rawTarget = when {
            isNearEnd -> {
                // Smoothly guide the final couple of melody notes back toward the tonic region
                c4Idx + (if (beatIndex % 2 == 0) 1 else -1)
            }

            atom.isAromatic && (atom.symbol == "C" || atom.symbol == "N") -> {
                val wave = AROMATIC_WAVE_STEPS[(beatIndex + consecutiveCount) % AROMATIC_WAVE_STEPS.size]
                currentCursor + wave + (if (atom.symbol == "N") 1 else 0)
            }

            atom.symbol == "C" -> {
                val step = CARBON_WAVE_STEPS[(consecutiveCount + beatIndex) % CARBON_WAVE_STEPS.size]
                currentCursor + step
            }

            atom.symbol == "O" -> {
                val desiredOffset = intArrayOf(2, 3, 4, 2)[(consecutiveCount + beatIndex) % 4]
                c4Idx + desiredOffset + (if (branchDepth >= 2) 1 else 0)
            }

            atom.symbol == "N" -> {
                val desiredOffset = intArrayOf(1, 2, 3, 1)[(consecutiveCount + beatIndex) % 4]
                c4Idx + desiredOffset
            }

            atom.symbol == "S" || atom.symbol == "P" -> {
                val desiredOffset = intArrayOf(-1, 1, 2)[(consecutiveCount + beatIndex) % 3]
                c4Idx + desiredOffset
            }

            atom.symbol in HALOGENS -> {
                val desiredOffset = (degPerOctave / 2) + ((consecutiveCount + beatIndex) % 3)
                c4Idx + desiredOffset
            }

            atom.symbol in METALS -> {
                if (beatIndex % 2 == 0) c4Idx - 2 else c4Idx - 1
            }

            atom.symbol == "H" -> {
                c4Idx + (if (beatIndex % 2 == 0) 2 else 1)
            }

            else -> {
                val offset = (abs(atom.symbol.hashCode()) % 5) - 2
                currentCursor + (if (offset == 0) 1 else offset)
            }
        } + branchBias

        val clampedTarget = rawTarget.coerceIn(0, n - 1)
        // Strict voice-leading constraint: consecutive melody notes only move by ±1 or ±2 scale degrees
        val stepDelta = (clampedTarget - currentCursor).coerceIn(-2, 2)
        val nonZeroDelta = if (stepDelta == 0) {
            when {
                currentCursor >= n - 1 -> -1
                currentCursor <= 0 -> 1
                beatIndex % 2 == 0 -> 1
                else -> -1
            }
        } else {
            stepDelta
        }
        return (currentCursor + nonZeroDelta).coerceIn(0, n - 1)
    }

    private fun composeShortMoleculeMotif(
        smiles: String,
        atoms: List<SmilesMusicToken.Atom>,
        tokens: List<SmilesMusicToken>,
        scale: MusicalScale,
        melodyScale: IntArray,
        elementBySymbol: Map<String, Element>
    ): MutableList<MusicalEvent> {
        val uniqueSymbols = atoms.map { it.symbol }
        val hasNa = "Na" in uniqueSymbols
        val hasCl = "Cl" in uniqueSymbols
        val isWater = uniqueSymbols.size == 1 && uniqueSymbols[0] == "O"
        val isSalt = hasNa && hasCl

        val c4Idx = melodyScale.indexOfFirst { it >= 60 }.coerceIn(0, melodyScale.lastIndex)
        fun idxAt(offset: Int): Int = (c4Idx + offset).coerceIn(0, melodyScale.lastIndex)

        val result = ArrayList<MusicalEvent>()

        when {
            isWater -> {
                // Gentle stepwise water arpeggio within G3..E5, calm pacing, single bass on beat 1
                val motif = listOf(
                    Triple("H", idxAt(0), 400L to 0.74f),
                    Triple("O", idxAt(2), 540L to 0.80f),
                    Triple("H", idxAt(3), 420L to 0.82f),
                    Triple("O", idxAt(2), 560L to 0.78f),
                    Triple("H", idxAt(1), 440L to 0.75f)
                )
                motif.forEachIndexed { idx, (sym, scaleIdx, durVel) ->
                    if (idx == 4) {
                        result.add(createBreathRest(durationMs = 220L, label = "Breath"))
                    }
                    val (dur, vel) = durVel
                    val accomp = if (idx == 0) listOf(48) else if (idx == 4) listOf(55) else emptyList()
                    result.add(
                        MusicalEvent(
                            melodyNotes = listOf(melodyScale[scaleIdx]),
                            accompanimentNotes = accomp,
                            durationMs = dur,
                            sustainMs = (dur * 1.38).toLong(),
                            velocity = vel.coerceIn(0.72f, 0.85f),
                            accompanimentVelocity = 0.32f,
                            elementSymbol = sym,
                            isLegato = true,
                            strumSpreadMs = 0L,
                            label = if (idx == 0) "H–O–H" else ""
                        )
                    )
                }
            }

            isSalt -> {
                // Calm ionic call-and-response with single bass root and rolled 2-note dyad
                result.add(
                    MusicalEvent(
                        melodyNotes = listOf(melodyScale[idxAt(0)]),
                        accompanimentNotes = listOf(48),
                        durationMs = 440L,
                        sustainMs = 620L,
                        velocity = 0.80f,
                        accompanimentVelocity = 0.33f,
                        elementSymbol = "Na",
                        label = "Na+ Call"
                    )
                )
                result.add(
                    MusicalEvent(
                        melodyNotes = listOf(melodyScale[idxAt(2)]),
                        accompanimentNotes = emptyList(),
                        durationMs = 520L,
                        sustainMs = 680L,
                        velocity = 0.78f,
                        elementSymbol = "Cl",
                        label = "Cl- Response"
                    )
                )
                result.add(createBreathRest(durationMs = 220L, label = "Breath"))
                result.add(
                    MusicalEvent(
                        melodyNotes = buildScaleDyad(melodyScale, idxAt(1)),
                        accompanimentNotes = emptyList(),
                        durationMs = 560L,
                        sustainMs = 760L,
                        velocity = 0.80f,
                        elementSymbol = "Na",
                        isChordEvent = true,
                        strumSpreadMs = 40L,
                        label = "Na+ Lattice"
                    )
                )
                result.add(
                    MusicalEvent(
                        melodyNotes = listOf(melodyScale[idxAt(2)]),
                        accompanimentNotes = listOf(55),
                        durationMs = 520L,
                        sustainMs = 700L,
                        velocity = 0.76f,
                        accompanimentVelocity = 0.30f,
                        elementSymbol = "Cl",
                        label = "Cl- Bell"
                    )
                )
            }

            else -> {
                val validSymbols = atoms.map { it.symbol }
                    .filter { it in elementBySymbol || it == "H" }
                    .ifEmpty { listOf("C") }
                val palette = if (validSymbols.size == 1 && validSymbols[0] != "H") {
                    listOf(validSymbols[0], "H", validSymbols[0], "H", validSymbols[0])
                } else {
                    List(5) { idx -> validSymbols[idx % validSymbols.size] }
                }
                // Consecutive steps are strictly ±1 or ±2 scale degrees
                val contourOffsets = intArrayOf(0, 1, 3, 2, 1)
                val hasDoubleOrTriple = tokens.any {
                    it is SmilesMusicToken.Bond && (it.kind == BondKind.DOUBLE || it.kind == BondKind.TRIPLE)
                }

                palette.forEachIndexed { idx, sym ->
                    if (idx == 4) {
                        result.add(createBreathRest(durationMs = 220L, label = "Breath"))
                    }
                    val cursor = idxAt(contourOffsets[idx])
                    val isDyad = hasDoubleOrTriple && idx == 2
                    val notes = if (isDyad) {
                        buildScaleDyad(melodyScale, cursor)
                    } else {
                        listOf(melodyScale[cursor])
                    }
                    val accomp = when (idx) {
                        0 -> listOf(48)
                        4 -> listOf(55)
                        else -> emptyList()
                    }
                    val dur = when {
                        isDyad -> 600L
                        sym in setOf("O", "N") -> 560L
                        else -> 410L
                    }
                    result.add(
                        MusicalEvent(
                            melodyNotes = notes,
                            accompanimentNotes = accomp,
                            durationMs = dur,
                            sustainMs = (dur * 1.32).toLong(),
                            velocity = if (idx == 0 || idx == 2) 0.82f else 0.75f,
                            accompanimentVelocity = 0.32f,
                            elementSymbol = sym,
                            isChordEvent = isDyad,
                            strumSpreadMs = if (isDyad && notes.size >= 2) 40L else 0L,
                            label = if (idx == 0) smiles.take(10) else ""
                        )
                    )
                }
            }
        }

        return result
    }

    private fun applyFinalRitardandoAndCadence(
        source: List<MusicalEvent>,
        scale: MusicalScale,
        melodyScale: IntArray,
        lastSymbol: String?
    ): List<MusicalEvent> {
        val out = source.toMutableList()

        // Graceful ritardando across the last 3 non-rest notes: +20%, +40%, +65% slower
        val ritFactors = doubleArrayOf(1.65, 1.40, 1.20)
        val velScales = floatArrayOf(0.92f, 0.95f, 0.98f)
        var slowedCount = 0
        for (i in out.lastIndex downTo 0) {
            val ev = out[i]
            if (!ev.isRest && ev.melodyNotes.isNotEmpty()) {
                val factor = ritFactors[slowedCount]
                val velScale = velScales[slowedCount]
                out[i] = ev.copy(
                    durationMs = (ev.durationMs * factor).toLong().coerceAtMost(1200L),
                    sustainMs = (ev.sustainMs * factor).toLong().coerceAtMost(1650L),
                    velocity = (ev.velocity * velScale).coerceIn(0.70f, 0.85f)
                )
                slowedCount++
                if (slowedCount >= 3) break
            }
        }

        // Warmly rolled tonic chord in exact root -> 5th -> 3rd order, spaced 45ms apart,
        // letting it ring out peacefully for ~1000ms+
        val c4Idx = melodyScale.indexOfFirst { it >= 60 }.coerceIn(0, melodyScale.lastIndex)
        val thirdIdx = (c4Idx + 2).coerceAtMost(melodyScale.lastIndex)
        val fifthIdx = (c4Idx + if (scale == MusicalScale.MAJOR) 4 else 3).coerceAtMost(melodyScale.lastIndex)
        val tonicRoot = melodyScale[c4Idx]
        val tonicFifth = melodyScale[fifthIdx]
        val tonicThird = melodyScale[thirdIdx]
        val tonicChord = listOf(tonicRoot, tonicFifth, tonicThird).distinct()

        out.add(
            MusicalEvent(
                melodyNotes = tonicChord,
                accompanimentNotes = listOf(MIN_ACCOMP_MIDI), // single gentle C3 bass root
                durationMs = 1200L,
                sustainMs = 1800L,
                velocity = 0.76f,
                accompanimentVelocity = 0.30f,
                elementSymbol = lastSymbol,
                isRest = false,
                isChordEvent = true,
                isLegato = true,
                strumSpreadMs = 45L,
                label = "Cadence I"
            )
        )
        return out
    }

    private fun buildScalePitches(scale: MusicalScale, minMidi: Int, maxMidi: Int): IntArray {
        val list = ArrayList<Int>()
        for (midi in minMidi..maxMidi) {
            if ((midi % 12) in scale.semitoneOffsets) {
                list.add(midi)
            }
        }
        return list.toIntArray()
    }

    private fun buildScaleDyad(
        melodyScale: IntArray,
        rootIdx: Int
    ): List<Int> {
        val safeRoot = rootIdx.coerceIn(0, melodyScale.lastIndex)
        val notes = ArrayList<Int>(2)
        notes.add(melodyScale[safeRoot])

        val thirdStep = 2
        val thirdIdx = safeRoot + thirdStep
        if (thirdIdx <= melodyScale.lastIndex) {
            notes.add(melodyScale[thirdIdx])
        } else if (safeRoot - thirdStep >= 0) {
            notes.add(melodyScale[safeRoot - thirdStep])
        }
        return notes.distinct().sorted()
    }
}
