package com.example.ui.calculators.equationbalancer

/**
 * Shared representation of a chemical species term across the balancer,
 * complete/net ionic engine, reaction algebra engine, and formatters.
 */
data class SpeciesTerm(
    val formula: String,
    val coefficient: Double,
    val state: String? = null,
    val charge: Int = 0,
    val isElectron: Boolean = false
) {
    /** Canonical key combining formula, charge, and physical state. */
    val canonicalKey: String
        get() = buildString {
            append(if (isElectron) "e" else formula)
            append("|")
            append(charge)
            append("|")
            append(state?.lowercase() ?: "")
        }

    /** Key ignoring physical state (useful for comparing aqueous ions). */
    val ionKey: String
        get() = if (isElectron) "e|-1" else "$formula|$charge"

    val isIntegerCoefficient: Boolean
        get() = kotlin.math.abs(coefficient - kotlin.math.round(coefficient)) < 1e-6

    val intCoefficient: Int
        get() = kotlin.math.round(coefficient).toInt()
}

/**
 * Parsed single chemical species with extracted state, ionic charge, and atom stoichiometry.
 */
data class ParsedSpecies(
    val rawText: String,
    val coreFormula: String,
    val state: String?,
    val charge: Int,
    val atomCounts: Map<String, Int>,
    val isElectron: Boolean = false
) {
    fun toSpeciesTerm(coefficient: Double = 1.0): SpeciesTerm = SpeciesTerm(
        formula = if (isElectron) "e" else coreFormula,
        coefficient = coefficient,
        state = state,
        charge = charge,
        isElectron = isElectron
    )
}

data class EquationSplitResult(
    val reactants: List<String>,
    val products: List<String>,
    val arrow: String
)

object ChemicalSpeciesParser {

    private val VALID_STATES = setOf("s", "l", "g", "aq")
    private val ARROW_REGEX = Regex("""<=>|<->|==>|->|⇌|→|=""")
    private val TRAILING_STATE_REGEX = Regex("""\s*\(\s*(aq|s|l|g)\s*\)\s*$""", RegexOption.IGNORE_CASE)
    private val CARET_CHARGE_NUM_SIGN_REGEX = Regex("""\^(\d*)([+-])$""")
    private val CARET_CHARGE_SIGN_NUM_REGEX = Regex("""\^([+-])(\d*)$""")
    private val LEADING_FRACTION_REGEX = Regex("""^(\d+(?:\.\d+)?)\s*/\s*(\d+(?:\.\d+)?)\s+""")
    private val LEADING_DECIMAL_REGEX = Regex("""^(\d+(?:\.\d+)?)\s*(?=[A-Za-z(\[])""")
    private val SINGLE_ELEMENT_REGEX = Regex("""^[A-Z][a-z]?$""")

    private val SUBSCRIPT_MAP = mapOf(
        '₀' to '0', '₁' to '1', '₂' to '2', '₃' to '3', '₄' to '4',
        '₅' to '5', '₆' to '6', '₇' to '7', '₈' to '8', '₉' to '9'
    )

    private val SUPERSCRIPT_MAP = mapOf(
        '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
        '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9',
        '⁺' to '+', '⁻' to '-'
    )

    private val UNICODE_FRACTIONS = mapOf(
        '½' to 0.5,
        '¼' to 0.25,
        '¾' to 0.75,
        '⅓' to 1.0 / 3.0,
        '⅔' to 2.0 / 3.0,
        '⅕' to 0.2,
        '⅖' to 0.4,
        '⅗' to 0.6,
        '⅘' to 0.8
    )

    /**
     * Common polyatomic ions keyed by exact core formula -> standard charge.
     * Used when users omit `^` (e.g., `SO42-`, `MnO4-`, `NH4+`, `Cr2O72-`, `PO43-`).
     */
    private val KNOWN_POLYATOMIC_CHARGES: Map<String, Int> = mapOf(
        // Anions -3
        "PO4" to -3,
        "AsO4" to -3,
        "BO3" to -3,
        // Anions -2
        "SO4" to -2,
        "SO3" to -2,
        "S2O3" to -2,
        "CO3" to -2,
        "C2O4" to -2,
        "CrO4" to -2,
        "Cr2O7" to -2,
        "HPO4" to -2,
        "SiO3" to -2,
        "SeO4" to -2,
        "O2" to -2,
        // Anions -1
        "MnO4" to -1,
        "OH" to -1,
        "NO3" to -1,
        "NO2" to -1,
        "ClO4" to -1,
        "ClO3" to -1,
        "ClO2" to -1,
        "ClO" to -1,
        "BrO3" to -1,
        "IO3" to -1,
        "HCO3" to -1,
        "HSO4" to -1,
        "HSO3" to -1,
        "H2PO4" to -1,
        "CH3COO" to -1,
        "C2H3O2" to -1,
        "CN" to -1,
        "SCN" to -1,
        "OCN" to -1,
        "F" to -1,
        "Cl" to -1,
        "Br" to -1,
        "I" to -1,
        "H" to -1,
        // Cations +2
        "Hg2" to +2,
        "VO" to +2,
        // Cations +1
        "NH4" to +1,
        "H3O" to +1
    )

    /**
     * Converts Unicode subscripts (`₀–₉`) to ASCII digits, normalizes Unicode minus signs,
     * and converts trailing Unicode superscript blocks (`²⁻`, `⁺`, `⁻`) into caret notation (`^2-`, `^+`, `^-`).
     */
    fun normalizeUnicode(input: String): String {
        val sb = StringBuilder(input.length + 4)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c in SUBSCRIPT_MAP -> sb.append(SUBSCRIPT_MAP.getValue(c))
                c in SUPERSCRIPT_MAP -> {
                    val start = i
                    while (i < input.length && input[i] in SUPERSCRIPT_MAP) {
                        i++
                    }
                    if (sb.isNotEmpty() && sb.last() != '^') {
                        sb.append('^')
                    }
                    for (k in start until i) {
                        sb.append(SUPERSCRIPT_MAP.getValue(input[k]))
                    }
                    continue
                }
                c == '−' || c == '–' || c == '—' -> sb.append('-')
                c == '·' || c == '•' -> sb.append('.')
                else -> sb.append(c)
            }
            i++
        }
        return sb.toString()
    }

    /**
     * Splits a full chemical equation string into reactant terms, product terms, and normalized arrow.
     * Safely preserves ionic charge signs like `MnO4-`, `Fe2+`, `H+`, `SO4^2-`, and `e-`.
     */
    fun splitEquationSides(raw: String): EquationSplitResult? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val matches = ARROW_REGEX.findAll(trimmed).toList()
        if (matches.size != 1) return null

        val match = matches.first()
        val arrow = when (match.value) {
            "⇌", "<=>", "<->" -> "⇌"
            else -> "→"
        }
        val left = trimmed.substring(0, match.range.first).trim()
        val right = trimmed.substring(match.range.last + 1).trim()
        val reactants = splitTermsOnPlus(left)
        val products = splitTermsOnPlus(right)
        return EquationSplitResult(reactants, products, arrow)
    }

    /**
     * Splits one side of a chemical equation on `+` separators without breaking ionic charges.
     */
    fun splitTermsOnPlus(side: String): List<String> {
        val trimmed = side.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Primary split: whitespace-delimited " + "
        val wsParts = trimmed.split(Regex("""\s+\+\s+""")).map { it.trim() }.filter { it.isNotEmpty() }
        val result = mutableListOf<String>()

        for (part in wsParts) {
            result.addAll(splitCompactPlus(part))
        }
        return result.filter { it.isNotEmpty() }
    }

    private fun splitCompactPlus(segment: String): List<String> {
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0

        while (i < segment.length) {
            val c = segment[i]
            if (c == '+') {
                val prev = if (current.isNotEmpty()) current.last() else null
                val next = if (i + 1 < segment.length) segment[i + 1] else null

                // Check if `+` is part of an explicit caret charge like `^2+` or `^+`
                val prevTwo = if (current.length >= 2) current[current.length - 2] else null
                val isAfterCaret = prev == '^' ||
                    (prev != null && prev.isDigit() && hasCaretBeforeDigits(current))

                // Look ahead to see if this `+` is immediately followed by a physical state tag like `(aq)`
                val rest = segment.substring(i + 1)
                val followedByStateTag = Regex("""^\((?:aq|s|l|g)\)(?:$|\s|\+)""", RegexOption.IGNORE_CASE).containsMatchIn(rest)

                // A `+` is a term separator if:
                // - we already have content in current
                // - it is NOT inside a caret charge
                // - it is NOT trailing at end of string
                // - it is NOT immediately followed by a state tag `(aq)/(s)/(l)/(g)`
                // - AND (it's followed by whitespace, another term start, OR preceded by `+`/`-` charge sign)
                val isSeparator = current.isNotEmpty() &&
                    !isAfterCaret &&
                    next != null &&
                    !followedByStateTag &&
                    (prev == '+' || prev == '-' || prev == ')' || prev == '⁺' || prev == '⁻' ||
                        next.isUpperCase() || next == '(' || next == '[' ||
                        (next.isDigit() && prev != '^' && prevTwo != '^') ||
                        (next.isWhitespace()) ||
                        (next == 'e' && rest.startsWith("e-")) ||
                        (next == 'e' && rest.startsWith("e^-")))

                // Protect compact single-ion forms where user writes `Fe2+` followed immediately by nothing
                if (isSeparator) {
                    val term = current.toString().trim()
                    if (term.isNotEmpty()) parts.add(term)
                    current.clear()
                    i++
                    while (i < segment.length && segment[i].isWhitespace()) i++
                    continue
                }
            }
            current.append(c)
            i++
        }

        val last = current.toString().trim()
        if (last.isNotEmpty()) parts.add(last)
        return parts
    }

    private fun hasCaretBeforeDigits(sb: StringBuilder): Boolean {
        var idx = sb.length - 1
        while (idx >= 0 && sb[idx].isDigit()) idx--
        return idx >= 0 && sb[idx] == '^'
    }

    /**
     * Parses a term that may include a leading stoichiometric coefficient (integer, decimal,
     * fraction like `3/2`, or Unicode fraction like `½`).
     */
    fun parseTermWithCoefficient(raw: String): Pair<Double, ParsedSpecies> {
        val normalized = normalizeUnicode(raw.trim())
        if (normalized.isEmpty()) {
            throw IllegalArgumentException("Empty chemical species.")
        }

        var coeff = 1.0
        var remainder = normalized

        // 1. Leading Unicode fraction: `½ O2(g)` or `½O2`
        val firstChar = remainder.first()
        if (firstChar in UNICODE_FRACTIONS) {
            coeff = UNICODE_FRACTIONS.getValue(firstChar)
            remainder = remainder.substring(1).trim()
        } else {
            // 2. Leading ASCII fraction with space: `3/2 O2(g)` or `1/2 O2`
            val fracMatch = LEADING_FRACTION_REGEX.find(remainder)
            if (fracMatch != null) {
                val num = fracMatch.groupValues[1].toDouble()
                val den = fracMatch.groupValues[2].toDouble()
                if (den <= 0.0) throw IllegalArgumentException("Invalid fractional coefficient in '$raw'.")
                coeff = num / den
                remainder = remainder.substring(fracMatch.range.last + 1).trim()
            } else {
                // 3. Leading decimal or integer: `0.5 O2(g)`, `2 H2O`, `3O2`
                val decMatch = LEADING_DECIMAL_REGEX.find(remainder)
                if (decMatch != null) {
                    val value = decMatch.groupValues[1].toDoubleOrNull()
                    if (value != null && value > 0.0) {
                        coeff = value
                        remainder = remainder.substring(decMatch.range.last + 1).trim()
                    }
                }
            }
        }

        if (remainder.isEmpty()) {
            throw IllegalArgumentException("Missing formula after coefficient in '$raw'.")
        }

        return coeff to parseSpecies(remainder)
    }

    /**
     * Parses a single chemical species (stripping any leading coefficient if present).
     * Extracts state tag `(s)/(l)/(g)/(aq)`, ionic charge, electron flag, and atom counts.
     */
    fun parseSpecies(raw: String): ParsedSpecies {
        val original = raw.trim()
        if (original.isEmpty()) {
            throw IllegalArgumentException("Empty chemical species.")
        }

        var s = normalizeUnicode(original).trim()

        // Strip any leading numeric/fraction coefficient so callers like `parseSpecies("2 H2O")` work cleanly
        if (s.isNotEmpty() && s.first() in UNICODE_FRACTIONS) {
            s = s.substring(1).trim()
        } else {
            val fracMatch = LEADING_FRACTION_REGEX.find(s)
            if (fracMatch != null) {
                s = s.substring(fracMatch.range.last + 1).trim()
            } else {
                val decMatch = LEADING_DECIMAL_REGEX.find(s)
                if (decMatch != null) {
                    s = s.substring(decMatch.range.last + 1).trim()
                }
            }
        }

        // 1. Extract trailing physical state tag `(s)`, `(l)`, `(g)`, `(aq)`
        var state: String? = null
        val stateMatch = TRAILING_STATE_REGEX.find(s)
        if (stateMatch != null) {
            val candidate = stateMatch.groupValues[1].lowercase()
            if (candidate in VALID_STATES) {
                state = candidate
                s = s.substring(0, stateMatch.range.first).trim()
            }
        }

        // Handle whitespace inside formula around charge (e.g. `SO4 2-` -> `SO42-`, keep compact)
        s = s.replace(" ", "")
        if (s.isEmpty()) {
            throw IllegalArgumentException("Missing formula in '$original'.")
        }

        // 2. Check electron species: `e-`, `e^-`, `e1-`, `e`
        if (s == "e-" || s == "e^-" || s == "e1-" || s == "e^1-") {
            return ParsedSpecies(
                rawText = original,
                coreFormula = "e",
                state = null,
                charge = -1,
                atomCounts = emptyMap(),
                isElectron = true
            )
        }

        // 3. Extract ionic charge
        val (coreFormula, charge) = extractFormulaAndCharge(s)
        if (coreFormula.isEmpty()) {
            throw IllegalArgumentException("Invalid chemical formula '$original'.")
        }

        // Strip outer wrapping parentheses ONLY if the whole core is wrapped like `(NH4)+` -> `NH4`
        val cleanCore = unwrapOuterParensIfWhole(coreFormula)

        // 4. Parse atom counts
        val atomCounts = parseAtomCounts(cleanCore, original)
        if (atomCounts.isEmpty()) {
            throw IllegalArgumentException("No valid elements found in '$original'.")
        }

        return ParsedSpecies(
            rawText = original,
            coreFormula = cleanCore,
            state = state,
            charge = charge,
            atomCounts = atomCounts,
            isElectron = false
        )
    }

    private fun extractFormulaAndCharge(s: String): Pair<String, Int> {
        // Explicit caret notation: `Fe^2+`, `SO4^2-`, `H^+`, `OH^-`, `PO4^3-`
        val caretNumSign = CARET_CHARGE_NUM_SIGN_REGEX.find(s)
        if (caretNumSign != null) {
            val mag = caretNumSign.groupValues[1].toIntOrNull() ?: 1
            val sign = if (caretNumSign.groupValues[2] == "-") -1 else 1
            return s.substring(0, caretNumSign.range.first) to (mag * sign)
        }

        val caretSignNum = CARET_CHARGE_SIGN_NUM_REGEX.find(s)
        if (caretSignNum != null) {
            val sign = if (caretSignNum.groupValues[1] == "-") -1 else 1
            val mag = caretSignNum.groupValues[2].toIntOrNull() ?: 1
            return s.substring(0, caretSignNum.range.first) to (mag * sign)
        }

        // Implicit trailing `+` or `-` (without caret)
        val last = s.last()
        if (last != '+' && last != '-') {
            return s to 0
        }

        val sign = if (last == '-') -1 else 1
        val withoutSign = s.substring(0, s.length - 1)
        if (withoutSign.isEmpty()) return "" to 0

        // Check if `withoutSign` ends with a digit that represents charge magnitude
        val trailingDigits = withoutSign.takeLastWhile { it.isDigit() }
        if (trailingDigits.isNotEmpty()) {
            val prefixBeforeAllDigits = withoutSign.dropLast(trailingDigits.length)

            // Case A: Exact match on full `withoutSign` with unit charge (`MnO4-`, `NH4+`, `NO3-`, `ClO4-`, `H3O+`, `HCO3-`, `HSO4-`, `H2PO4-`)
            if (KNOWN_POLYATOMIC_CHARGES[withoutSign] == sign) {
                return withoutSign to sign
            }

            // Case B: Try splitting off 1-digit trailing charge magnitude (`SO42-`, `Cr2O72-`, `PO43-`, `Hg22+`, `S2O32-`)
            val lastDigit = trailingDigits.last().digitToInt()
            val candidatePoly = withoutSign.dropLast(1)
            if (lastDigit in 1..6 && KNOWN_POLYATOMIC_CHARGES[candidatePoly] == lastDigit * sign) {
                return candidatePoly to (lastDigit * sign)
            }

            // Case C: Single element followed by charge magnitude (`Fe2+`, `Fe3+`, `Ca2+`, `Al3+`, `S2-`, `O2-`, `Mn2+`)
            if (lastDigit in 1..7 && SINGLE_ELEMENT_REGEX.matches(prefixBeforeAllDigits)) {
                val mag = trailingDigits.toIntOrNull() ?: 1
                if (mag in 1..7) {
                    return prefixBeforeAllDigits to (mag * sign)
                }
            }

            // Case D: Wrapped group followed by digit (`(SO4)2-` or `(NH4)1+`)
            if (candidatePoly.endsWith(")") && lastDigit in 1..6) {
                return candidatePoly to (lastDigit * sign)
            }
        }

        // Default: unit charge +1 or -1 keeping all formula digits
        return withoutSign to sign
    }

    private fun unwrapOuterParensIfWhole(core: String): String {
        if (core.length < 3 || core.first() != '(' || core.last() != ')') return core
        var depth = 0
        for (i in core.indices) {
            when (core[i]) {
                '(' -> depth++
                ')' -> depth--
            }
            if (depth == 0 && i < core.lastIndex) return core
        }
        return if (depth == 0) core.substring(1, core.lastIndex) else core
    }

    /**
     * Parses element atom counts from a charge-free, state-free core formula.
     * Supports nested brackets `()`, `[]`, `{}`, and hydrate separators `.` / `*`.
     */
    fun parseAtomCounts(coreFormula: String, originalForError: String = coreFormula): Map<String, Int> {
        val parts = coreFormula.replace(" ", "").split('.', '*')
        val totalCounts = mutableMapOf<String, Int>()

        for (part in parts) {
            if (part.isEmpty()) continue
            var i = 0
            while (i < part.length && part[i].isDigit()) i++
            val leadingMultiplier = if (i > 0) part.substring(0, i).toInt() else 1
            val subFormula = part.substring(i)

            val stack = ArrayDeque<MutableMap<String, Int>>()
            stack.addLast(mutableMapOf())

            var j = 0
            while (j < subFormula.length) {
                val c = subFormula[j]
                when {
                    c == '(' || c == '[' || c == '{' -> {
                        stack.addLast(mutableMapOf())
                        j++
                    }
                    c == ')' || c == ']' || c == '}' -> {
                        if (stack.size < 2) {
                            throw IllegalArgumentException("Unbalanced brackets in $originalForError")
                        }
                        val topMap = stack.removeLast()
                        j++
                        var multStr = ""
                        while (j < subFormula.length && subFormula[j].isDigit()) {
                            multStr += subFormula[j]
                            j++
                        }
                        val mult = if (multStr.isNotEmpty()) multStr.toInt() else 1
                        val peekMap = stack.last()
                        for ((elem, count) in topMap) {
                            peekMap[elem] = peekMap.getOrDefault(elem, 0) + count * mult
                        }
                    }
                    c.isUpperCase() -> {
                        var elem = c.toString()
                        j++
                        while (j < subFormula.length && subFormula[j].isLowerCase()) {
                            elem += subFormula[j]
                            j++
                        }
                        var countStr = ""
                        while (j < subFormula.length && subFormula[j].isDigit()) {
                            countStr += subFormula[j]
                            j++
                        }
                        val count = if (countStr.isNotEmpty()) countStr.toInt() else 1
                        val peekMap = stack.last()
                        peekMap[elem] = peekMap.getOrDefault(elem, 0) + count
                    }
                    else -> {
                        throw IllegalArgumentException("Unexpected character '$c' in $originalForError")
                    }
                }
            }

            if (stack.size != 1) {
                throw IllegalArgumentException("Unbalanced brackets in $originalForError")
            }
            for ((elem, count) in stack.last()) {
                totalCounts[elem] = totalCounts.getOrDefault(elem, 0) + count * leadingMultiplier
            }
        }
        return totalCounts
    }
}
