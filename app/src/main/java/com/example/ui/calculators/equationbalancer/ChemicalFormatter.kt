package com.example.ui.calculators.equationbalancer

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure Kotlin formatter producing:
 * 1. Unicode chemical equations (Word / PowerPoint ready) with subscripts, superscripts, and nice fractions.
 * 2. LaTeX (`mhchem`) output wrapped in `\ce{...}`.
 * 3. Clean plain ASCII text output for backward-compatible parsing/clipboard.
 */
object ChemicalFormatter {

    private val SUBSCRIPT_DIGITS = arrayOf('₀', '₁', '₂', '₃', '₄', '₅', '₆', '₇', '₈', '₉')
    private val SUPERSCRIPT_DIGITS = arrayOf('⁰', '¹', '²', '³', '⁴', '⁵', '⁶', '⁷', '⁸', '⁹')

    fun toSubscript(text: String): String = buildString(text.length) {
        for (c in text) {
            if (c in '0'..'9') append(SUBSCRIPT_DIGITS[c - '0']) else append(c)
        }
    }

    fun toSuperscript(text: String): String = buildString(text.length) {
        for (c in text) {
            when {
                c in '0'..'9' -> append(SUPERSCRIPT_DIGITS[c - '0'])
                c == '+' -> append('⁺')
                c == '-' -> append('⁻')
                else -> append(c)
            }
        }
    }

    fun formatChargeSuperscript(charge: Int): String = when {
        charge == 0 -> ""
        charge == 1 -> "⁺"
        charge == -1 -> "⁻"
        charge > 1 -> toSuperscript("$charge+")
        else -> toSuperscript("${abs(charge)}-")
    }

    fun formatChargeSigned(charge: Int): String = when {
        charge > 0 -> "+$charge"
        charge < 0 -> "$charge"
        else -> "0"
    }

    fun formatChargePlain(charge: Int): String = when {
        charge == 0 -> ""
        charge == 1 -> "+"
        charge == -1 -> "-"
        charge > 1 -> "^$charge+"
        else -> "^${abs(charge)}-"
    }

    fun formatChargeLatex(charge: Int): String = when {
        charge == 0 -> ""
        charge == 1 -> "^+"
        charge == -1 -> "^-"
        charge > 1 -> "^$charge+"
        else -> "^${abs(charge)}-"
    }

    /**
     * Formats a stoichiometric coefficient using clean integers and common Unicode fractions
     * (`½`, `¼`, `¾`, `⅓`, `⅔`) suitable for lab reports and slides.
     */
    fun formatCoefficientUnicode(coeff: Double, omitOne: Boolean = true): String {
        val rounded = coeff.roundToInt()
        if (abs(coeff - rounded) < 1e-6) {
            if (omitOne && rounded == 1) return ""
            return rounded.toString()
        }
        val whole = coeff.toInt()
        val frac = coeff - whole
        val unicodeFrac = when {
            abs(frac - 0.5) < 1e-4 -> "½"
            abs(frac - 0.25) < 1e-4 -> "¼"
            abs(frac - 0.75) < 1e-4 -> "¾"
            abs(frac - 1.0 / 3.0) < 1e-3 -> "⅓"
            abs(frac - 2.0 / 3.0) < 1e-3 -> "⅔"
            else -> null
        }
        if (unicodeFrac != null) {
            return if (whole == 0) unicodeFrac else "$whole$unicodeFrac"
        }
        return formatTrimmedDecimal(coeff)
    }

    fun formatCoefficientLatex(coeff: Double, omitOne: Boolean = true): String {
        val rounded = coeff.roundToInt()
        if (abs(coeff - rounded) < 1e-6) {
            if (omitOne && rounded == 1) return ""
            return rounded.toString()
        }
        // Represent simple halves/quarters/thirds as exact fractions inside \ce{}
        for (den in listOf(2, 4, 3)) {
            val num = (coeff * den).roundToInt()
            if (abs(coeff - num.toDouble() / den.toDouble()) < 1e-4) {
                return "$num/$den"
            }
        }
        return formatTrimmedDecimal(coeff)
    }

    fun formatCoefficientPlain(coeff: Double, omitOne: Boolean = true): String {
        val rounded = coeff.roundToInt()
        if (abs(coeff - rounded) < 1e-6) {
            if (omitOne && rounded == 1) return ""
            return rounded.toString()
        }
        return formatTrimmedDecimal(coeff)
    }

    private fun formatTrimmedDecimal(value: Double): String {
        val formatted = String.format(java.util.Locale.US, "%.4f", value)
        return formatted.trimEnd('0').trimEnd('.')
    }

    /**
     * Converts a core chemical formula into Unicode with subscripted atom counts
     * (preserving normal digits for hydrate water multipliers after `·`), plus superscripted charge.
     */
    fun formatFormulaUnicode(formula: String, charge: Int = 0, isElectron: Boolean = false): String {
        if (isElectron || (formula == "e" && charge == -1)) return "e⁻"

        val sb = StringBuilder(formula.length + 4)
        var afterHydrateDot = false
        for (c in formula) {
            when {
                c == '.' || c == '*' || c == '·' -> {
                    sb.append('·')
                    afterHydrateDot = true
                }
                c.isDigit() -> {
                    if (afterHydrateDot) {
                        sb.append(c)
                    } else {
                        sb.append(SUBSCRIPT_DIGITS[c - '0'])
                    }
                }
                else -> {
                    afterHydrateDot = false
                    sb.append(c)
                }
            }
        }
        sb.append(formatChargeSuperscript(charge))
        return sb.toString()
    }

    fun formatSpeciesUnicode(term: SpeciesTerm, omitUnitCoeff: Boolean = true): String {
        val coeffStr = formatCoefficientUnicode(term.coefficient, omitOne = omitUnitCoeff)
        val formulaStr = formatFormulaUnicode(term.formula, term.charge, term.isElectron)
        val stateStr = if (!term.isElectron && !term.state.isNullOrBlank()) "(${term.state})" else ""
        return if (coeffStr.isEmpty()) "$formulaStr$stateStr" else "$coeffStr $formulaStr$stateStr"
    }

    fun formatSpeciesUnicode(species: BalancedSpecies, omitUnitCoeff: Boolean = true): String =
        formatSpeciesUnicode(
            SpeciesTerm(
                formula = species.formula,
                coefficient = species.coefficient.toDouble(),
                state = species.state,
                charge = species.charge,
                isElectron = species.formula == "e" && species.charge == -1
            ),
            omitUnitCoeff = omitUnitCoeff
        )

    fun formatSideUnicode(terms: List<SpeciesTerm>, omitUnitCoeff: Boolean = true): String =
        terms.joinToString(" + ") { formatSpeciesUnicode(it, omitUnitCoeff) }

    fun formatEquationUnicode(
        reactants: List<SpeciesTerm>,
        products: List<SpeciesTerm>,
        arrow: String = "→"
    ): String {
        if (reactants.isEmpty() && products.isEmpty()) return ""
        return "${formatSideUnicode(reactants)} $arrow ${formatSideUnicode(products)}"
    }

    fun formatEquationUnicodeFromBalanced(
        reactants: List<BalancedSpecies>,
        products: List<BalancedSpecies>,
        arrow: String = "→"
    ): String {
        val rTerms = reactants.map {
            SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
        }
        val pTerms = products.map {
            SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
        }
        return formatEquationUnicode(rTerms, pTerms, arrow)
    }

    fun formatSpeciesPlain(term: SpeciesTerm, omitUnitCoeff: Boolean = true): String {
        val coeffStr = formatCoefficientPlain(term.coefficient, omitOne = omitUnitCoeff)
        val body = if (term.isElectron || (term.formula == "e" && term.charge == -1)) {
            "e-"
        } else {
            "${term.formula}${formatChargePlain(term.charge)}"
        }
        val stateStr = if (!term.isElectron && !term.state.isNullOrBlank()) "(${term.state})" else ""
        return if (coeffStr.isEmpty()) "$body$stateStr" else "$coeffStr $body$stateStr"
    }

    fun formatEquationPlain(
        reactants: List<SpeciesTerm>,
        products: List<SpeciesTerm>,
        arrow: String = "->"
    ): String {
        val rStr = reactants.joinToString(" + ") { formatSpeciesPlain(it) }
        val pStr = products.joinToString(" + ") { formatSpeciesPlain(it) }
        return "$rStr $arrow $pStr"
    }

    fun formatSpeciesLatex(term: SpeciesTerm, omitUnitCoeff: Boolean = true): String {
        val coeffStr = formatCoefficientLatex(term.coefficient, omitOne = omitUnitCoeff)
        val body = if (term.isElectron || (term.formula == "e" && term.charge == -1)) {
            "e^-"
        } else {
            "${term.formula}${formatChargeLatex(term.charge)}"
        }
        val stateStr = if (!term.isElectron && !term.state.isNullOrBlank()) "(${term.state})" else ""
        return if (coeffStr.isEmpty()) "$body$stateStr" else "$coeffStr $body$stateStr"
    }

    fun formatEquationLatex(
        reactants: List<SpeciesTerm>,
        products: List<SpeciesTerm>,
        arrow: String = "->"
    ): String {
        if (reactants.isEmpty() && products.isEmpty()) return ""
        val latexArrow = if (arrow == "⇌" || arrow == "<=>") "<=>" else "->"
        val rStr = reactants.joinToString(" + ") { formatSpeciesLatex(it) }
        val pStr = products.joinToString(" + ") { formatSpeciesLatex(it) }
        return "\\ce{$rStr $latexArrow $pStr}"
    }

    fun formatEquationLatexFromBalanced(
        reactants: List<BalancedSpecies>,
        products: List<BalancedSpecies>,
        arrow: String = "->"
    ): String {
        val rTerms = reactants.map {
            SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
        }
        val pTerms = products.map {
            SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
        }
        return formatEquationLatex(rTerms, pTerms, arrow)
    }
}
