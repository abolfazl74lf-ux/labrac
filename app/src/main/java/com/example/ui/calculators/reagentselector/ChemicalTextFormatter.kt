package com.example.ui.calculators.reagentselector

/**
 * Pure render-time chemical notation formatter for Reagent Selector & Transformations.
 * Converts plain ASCII chemical formulas, charges, reaction arrows, and mechanism symbols
 * into proper Unicode typography without modifying repository/search strings.
 */
object ChemicalTextFormatter {

    private val SUBSCRIPT_DIGITS = mapOf(
        '0' to '₀',
        '1' to '₁',
        '2' to '₂',
        '3' to '₃',
        '4' to '₄',
        '5' to '₅',
        '6' to '₆',
        '7' to '₇',
        '8' to '₈',
        '9' to '₉'
    )

    private val SUPERSCRIPT_CHARS = mapOf(
        '0' to '⁰',
        '1' to '¹',
        '2' to '²',
        '3' to '³',
        '4' to '⁴',
        '5' to '⁵',
        '6' to '⁶',
        '7' to '⁷',
        '8' to '⁸',
        '9' to '⁹',
        '+' to '⁺',
        '-' to '⁻'
    )

    private val CHEMICAL_TOKENS = setOf(
        // Common organic substituent abbreviations
        "Ac", "Et", "Me", "Bu", "Ph", "Pr", "Ar", "Bn", "Bz", "Ts", "Ms", "Tf", "Cp", "Cy",
        // 2-letter elements
        "He", "Li", "Be", "Ne", "Na", "Mg", "Al", "Si", "Cl", "Ar", "Ca", "Sc", "Ti", "Cr",
        "Mn", "Fe", "Co", "Ni", "Cu", "Zn", "Ga", "Ge", "As", "Se", "Br", "Kr", "Rb", "Sr",
        "Zr", "Nb", "Mo", "Tc", "Ru", "Rh", "Pd", "Ag", "Cd", "In", "Sn", "Sb", "Te", "Xe",
        "Cs", "Ba", "La", "Ce", "Pr", "Nd", "Sm", "Eu", "Gd", "Tb", "Dy", "Ho", "Er", "Tm",
        "Yb", "Lu", "Hf", "Ta", "Re", "Os", "Ir", "Pt", "Au", "Hg", "Tl", "Pb", "Bi",
        // 1-letter elements
        "H", "B", "C", "N", "O", "F", "P", "S", "K", "V", "Y", "I", "W", "U"
    )

    // Excluded single-prefix tokens when followed by standalone `-` (e.g., N-alkyl, o-xylene)
    private val NON_CHARGE_HYPHEN_PREFIXES = setOf(
        "p", "o", "m", "n", "s", "t", "c", "i", "d", "l", "R", "S", "E", "Z", "N", "O"
    )

    private val EQUILIBRIUM_REGEX = Regex("""<=>|<->""")
    private val ARROW_REGEX = Regex("""->""")
    private val SN_REGEX = Regex("""\bSN([12])\b""")
    private val PI_CONTEXT_REGEX = Regex(
        """\bpi(?=\s*[-–]?\s*(?:bond|bonds|system|systems|orbital|orbitals|electron|electrons|complex|stacking|donation|acceptor|donor|cloud|acid|base|\*))""",
        RegexOption.IGNORE_CASE
    )
    private val CARET_CHARGE_REGEX = Regex("""(?<=[A-Za-z0-9\)\]])\^(\d*)([+-])""")
    private val MULTI_CHARGE_REGEX = Regex("""(?<=[A-Za-z\)\]])([2-9])([+-])(?=$|[\s,;:\)\]/•·])""")
    private val SINGLE_CHARGE_REGEX = Regex("""(?<=[A-Za-z0-9\)\]])([+-])(?=$|[\s,;:\)\]/•·])""")
    private val BRACKET_SUB_REGEX = Regex("""(?<=[\)\]])(\d+)""")
    private val TOKEN_SUB_REGEX = Regex("""([A-Z][a-z]?)(\d+)""")

    private val UNIT_FOLLOWERS = setOf(
        "°", "%", "h", "hr", "min", "sec", "s", "d", "g", "mg", "kg", "L", "mL", "M", "mM",
        "V", "W", "K", "nm", "cm", "mm", "µm", "Å", "atm", "bar", "psi", "Torr", "eq", "equiv"
    )

    private fun toSubscript(digits: String): String =
        digits.map { SUBSCRIPT_DIGITS[it] ?: it }.joinToString("")

    private fun toSuperscript(text: String): String =
        text.map { SUPERSCRIPT_CHARS[it] ?: it }.joinToString("")

    /**
     * Formats plain ASCII chemistry strings into clean Unicode typography
     * while preserving temperatures, percentages, pKa, E1/E2, and regular English prose.
     */
    fun format(raw: String): String {
        if (raw.isBlank()) return raw

        var text = raw
        // 1. Reaction arrows
        text = EQUILIBRIUM_REGEX.replace(text, "⇌")
        text = ARROW_REGEX.replace(text, "→")

        // 2. Mechanism & pi orbital notation
        text = SN_REGEX.replace(text) { "Sₙ${it.groupValues[1]}" }
        text = PI_CONTEXT_REGEX.replace(text, "π")

        // 3. Explicit caret ionic charges (e.g., SO4^2- -> SO4²⁻, Fe^3+ -> Fe³⁺)
        text = CARET_CHARGE_REGEX.replace(text) { m ->
            toSuperscript(m.groupValues[1] + m.groupValues[2])
        }

        // 4. Multi-charge ions without caret (e.g., Zn2+ -> Zn²⁺, Al3+ -> Al³⁺)
        text = MULTI_CHARGE_REGEX.replace(text) { m ->
            val matchStart = m.range.first
            val prefixStart = (matchStart - 2).coerceAtLeast(0)
            val before = text.substring(prefixStart, matchStart)
            // Keep E1/E2 untouched
            if (before.endsWith("E") && (matchStart < 2 || !text[matchStart - 2].isLetter())) {
                m.value
            } else {
                toSuperscript(m.groupValues[1] + m.groupValues[2])
            }
        }

        // 5. Subscripts after closing parentheses or brackets (e.g., (CH3)2 -> (CH3)₂)
        text = BRACKET_SUB_REGEX.replace(text) { m ->
            // Skip if directly followed by a superscript charge or degree/percent
            val end = m.range.last + 1
            val nextChar = text.getOrNull(end)
            if (nextChar == '°' || nextChar == '%') m.value else toSubscript(m.groupValues[1])
        }

        // 6. Element/group token subscripts (e.g., NaBH3CN -> NaBH₃CN, C13H13IO8 -> C₁₃H₁₃IO₈)
        text = TOKEN_SUB_REGEX.replace(text) { m ->
            val token = m.groupValues[1]
            val digits = m.groupValues[2]
            val start = m.range.first
            val end = m.range.last + 1
            val prevChar = text.getOrNull(start - 1)
            val nextChar = text.getOrNull(end)

            // Skip if not a known chemical token / substituent abbreviation
            if (token !in CHEMICAL_TOKENS) return@replace m.value

            // Skip standalone E1 / E2 elimination mechanism notation
            if (token == "E" && (digits == "1" || digits == "2") &&
                (prevChar == null || !prevChar.isLetterOrDigit()) &&
                (nextChar == null || !nextChar.isLetterOrDigit())
            ) {
                return@replace m.value
            }

            // Skip S1/S2, pKa, or words where token is embedded inside lowercase word (e.g., "step2", "H2o" handled below)
            if (prevChar != null && prevChar.isLowerCase() && token.length == 1 && token != "H" && token != "B" && token != "C" && token != "N" && token != "O" && token != "F" && token != "P" && token != "S" && token != "I") {
                return@replace m.value
            }

            // Skip if preceded by lowercase inside an English word (e.g., "Phase2")
            if (prevChar != null && prevChar.isLowerCase() && token.length == 2) {
                return@replace m.value
            }

            // Skip if directly followed by degree or percent (e.g., "0 °C", "C10%")
            if (nextChar == '°' || nextChar == '%' || nextChar == '⁰' || nextChar == '¹' || nextChar == '²' || nextChar == '³') {
                return@replace m.value
            }

            // Skip standalone carbon numbering like "C1-C2", "C1 ", "C2,", "C3)" when not part of a molecular formula
            if (token == "C" && digits.length == 1 &&
                (prevChar == null || prevChar == ' ' || prevChar == '(' || prevChar == '[' || prevChar == '-' || prevChar == '–') &&
                (nextChar == null || nextChar == ' ' || nextChar == '-' || nextChar == '–' || nextChar == ',' || nextChar == ')' || nextChar == '/' || nextChar == '\'')
            ) {
                return@replace m.value
            }

            // Skip if digits are immediately followed by a unit suffix after a single letter (e.g., "K100", "V5")
            if (nextChar != null && nextChar.isLowerCase()) {
                val tail = text.substring(end)
                val isChemicalSub = nextChar == 'x' || nextChar == 'n'
                val followedByUnit = UNIT_FOLLOWERS.any { tail.startsWith(it) && (tail.length == it.length || !tail[it.length].isLetter()) }
                if (followedByUnit && !isChemicalSub) return@replace m.value
            }

            "$token${toSubscript(digits)}"
        }

        // 7. Single ionic charges at end of chemical species (e.g., H+ -> H⁺, OH- -> OH⁻, e- -> e⁻)
        text = SINGLE_CHARGE_REGEX.replace(text) { m ->
            val sign = m.groupValues[1]
            val start = m.range.first
            val prevChar = text.getOrNull(start - 1) ?: return@replace m.value

            // Ignore standalone math/punctuation
            if (prevChar.isWhitespace()) return@replace m.value

            // Ignore common hyphenated chemical locant prefixes if followed by end-of-token dash
            if (sign == "-") {
                val tokenStart = text.substring(0, start).indexOfLast { it.isWhitespace() || it == '(' || it == '[' || it == '/' } + 1
                val tokenBefore = text.substring(tokenStart, start)
                if (tokenBefore in NON_CHARGE_HYPHEN_PREFIXES) {
                    return@replace m.value
                }
                // Avoid turning normal numbers like "10-" (range) into superscript minus
                if (prevChar.isDigit() && tokenBefore.all { it.isDigit() }) {
                    return@replace m.value
                }
            }

            toSuperscript(sign)
        }

        return text
    }

    /**
     * Splits lists of comma/semicolon-separated functional group descriptions into clean individual chips
     * while avoiding splits inside parentheses such as "(1°, 2°)" or "(e.g., THF)".
     */
    fun splitGroupChips(items: List<String>): List<String> {
        val result = mutableListOf<String>()
        for (item in items) {
            val trimmed = item.trim()
            if (trimmed.isEmpty()) continue
            val current = StringBuilder()
            var depth = 0
            for (ch in trimmed) {
                when (ch) {
                    '(', '[' -> {
                        depth++
                        current.append(ch)
                    }
                    ')', ']' -> {
                        if (depth > 0) depth--
                        current.append(ch)
                    }
                    ',', ';' -> {
                        if (depth == 0) {
                            val chip = current.toString().trim()
                            if (chip.isNotEmpty()) result.add(format(chip))
                            current.clear()
                        } else {
                            current.append(ch)
                        }
                    }
                    else -> current.append(ch)
                }
            }
            val last = current.toString().trim()
            if (last.isNotEmpty()) result.add(format(last))
        }
        return result.distinct()
    }
}

/** Convenience top-level function for Compose rendering. */
fun formatChemicalText(raw: String): String = ChemicalTextFormatter.format(raw)
