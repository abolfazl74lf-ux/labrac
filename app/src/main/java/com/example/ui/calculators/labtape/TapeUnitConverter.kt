package com.example.ui.calculators.labtape

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs

/**
 * Dimensional conversion engine for compatible laboratory unit families inside Smart Lab Tape.
 */
object TapeUnitConverter {

    /**
     * Each unit maps to its multiplier relative to the family's reference unit (value_in_unit = value_in_base * factor).
     */
    data class UnitFamily(
        val name: String,
        val unitsToFactorFromBase: Map<String, Double>
    )

    val FAMILIES: List<UnitFamily> = listOf(
        UnitFamily(
            name = "Molarity",
            unitsToFactorFromBase = linkedMapOf(
                "M" to 1.0,
                "mM" to 1e3,
                "µM" to 1e6,
                "nM" to 1e9,
                "pM" to 1e12
            )
        ),
        UnitFamily(
            name = "Mass",
            unitsToFactorFromBase = linkedMapOf(
                "kg" to 1e-3,
                "g" to 1.0,
                "mg" to 1e3,
                "µg" to 1e6,
                "ng" to 1e9
            )
        ),
        UnitFamily(
            name = "Amount",
            unitsToFactorFromBase = linkedMapOf(
                "kmol" to 1e-3,
                "mol" to 1.0,
                "mmol" to 1e3,
                "µmol" to 1e6,
                "nmol" to 1e9,
                "pmol" to 1e12
            )
        ),
        UnitFamily(
            name = "Volume",
            unitsToFactorFromBase = linkedMapOf(
                "L" to 1.0,
                "mL" to 1e3,
                "cm³" to 1e3,
                "µL" to 1e6
            )
        ),
        UnitFamily(
            name = "Mass Concentration",
            unitsToFactorFromBase = linkedMapOf(
                "g/L" to 1.0,
                "mg/L" to 1e3,
                "ppm" to 1e3,
                "ppb" to 1e6
            )
        ),
        UnitFamily(
            name = "Energy",
            unitsToFactorFromBase = linkedMapOf(
                "kJ" to 1.0,
                "J" to 1e3
            )
        ),
        UnitFamily(
            name = "Voltage",
            unitsToFactorFromBase = linkedMapOf(
                "V" to 1.0,
                "mV" to 1e3
            )
        ),
        UnitFamily(
            name = "Time",
            unitsToFactorFromBase = linkedMapOf(
                "h" to 1.0,
                "min" to 60.0,
                "s" to 3600.0
            )
        )
    )

    private fun canonicalize(unit: String): String {
        val trimmed = unit.trim()
        return when (trimmed) {
            "uM" -> "µM"
            "ug" -> "µg"
            "uL" -> "µL"
            "umol" -> "µmol"
            "cm^3" -> "cm³"
            else -> trimmed
        }
    }

    fun findUnitFamily(unit: String?): UnitFamily? {
        if (unit.isNullOrBlank() || unit.equals("none", ignoreCase = true)) return null
        val key = canonicalize(unit)
        return FAMILIES.firstOrNull { key in it.unitsToFactorFromBase }
    }

    fun areUnitsCompatible(fromUnit: String?, toUnit: String?): Boolean {
        if (fromUnit.isNullOrBlank() || toUnit.isNullOrBlank()) return false
        if (fromUnit.equals("none", ignoreCase = true) || toUnit.equals("none", ignoreCase = true)) return false
        val fromCanon = canonicalize(fromUnit)
        val toCanon = canonicalize(toUnit)
        if (fromCanon == toCanon) return false
        val fromFamily = findUnitFamily(fromCanon) ?: return false
        val toFamily = findUnitFamily(toCanon) ?: return false
        return fromFamily === toFamily
    }

    /**
     * Returns the exact multiplicative factor to convert a numeric value from [fromUnit] into [toUnit].
     * Returns `null` if the units belong to different dimensions or either is "none".
     */
    fun conversionFactor(fromUnit: String?, toUnit: String?): Double? {
        if (fromUnit.isNullOrBlank() || toUnit.isNullOrBlank()) return null
        val fromCanon = canonicalize(fromUnit)
        val toCanon = canonicalize(toUnit)
        val fromFamily = findUnitFamily(fromCanon) ?: return null
        val toFamily = findUnitFamily(toCanon) ?: return null
        if (fromFamily !== toFamily) return null
        val fromFactor = fromFamily.unitsToFactorFromBase[fromCanon] ?: return null
        val toFactor = toFamily.unitsToFactorFromBase[toCanon] ?: return null
        return toFactor / fromFactor
    }

    fun convertValue(value: Double, fromUnit: String?, toUnit: String?): Double? {
        val factor = conversionFactor(fromUnit, toUnit) ?: return null
        val converted = value * factor
        return converted.takeIf { it.isFinite() }
    }

    /**
     * Formats a positive conversion multiplier/divisor cleanly for math expressions (e.g. `1000`, `1e6`, `60`, `3600`).
     */
    fun formatFactorLiteral(value: Double): String {
        val absVal = abs(value)
        return when {
            abs(absVal - 1.0) < 1e-12 -> "1"
            abs(absVal - 60.0) < 1e-9 -> "60"
            abs(absVal - 3600.0) < 1e-9 -> "3600"
            abs(absVal - 10.0) < 1e-9 -> "10"
            abs(absVal - 100.0) < 1e-9 -> "100"
            abs(absVal - 1000.0) < 1e-9 -> "1000"
            abs(absVal - 1e6) < 1e-3 -> "1e6"
            abs(absVal - 1e9) < 1.0 -> "1e9"
            abs(absVal - 1e12) < 1e3 -> "1e12"
            abs(absVal - 1e15) < 1e6 -> "1e15"
            absVal >= 1e6 || absVal < 1e-3 -> {
                String.format(Locale.US, "%.4g", absVal)
                    .replace("e+0", "e")
                    .replace("e+", "e")
            }
            else -> {
                BigDecimal.valueOf(absVal)
                    .stripTrailingZeros()
                    .toPlainString()
            }
        }
    }

    private val trailingScalingRegex = Regex("""^\((.+)\)\s*([*/])\s*([0-9]+(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?)$""")
    private val simpleTrailingScalingRegex = Regex("""^([0-9]+(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?|[A-Za-z][A-Za-z0-9_]*)\s*([*/])\s*([0-9]+(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?)$""")

    private data class UnwrappedExpr(val baseExpr: String, val multiplierFromBase: Double)

    private fun unwrapTrailingScale(expression: String): UnwrappedExpr {
        val trimmed = expression.trim()
        val match = trailingScalingRegex.matchEntire(trimmed)
            ?: simpleTrailingScalingRegex.matchEntire(trimmed)
            ?: return UnwrappedExpr(trimmed, 1.0)
        val inner = match.groupValues[1].trim()
        val op = match.groupValues[2]
        val num = match.groupValues[3].toDoubleOrNull() ?: return UnwrappedExpr(trimmed, 1.0)
        if (!num.isFinite() || num <= 0.0) return UnwrappedExpr(trimmed, 1.0)

        // Guard against unbalanced parentheses inside `inner` (e.g., `(1+2) * (3+4)`)
        if (!hasBalancedParens(inner)) return UnwrappedExpr(trimmed, 1.0)

        // Only fold known unit-conversion factors so we never alter arbitrary user equations like `(a + b) * 7`
        val isKnownScaleFactor = KNOWN_SCALE_FACTORS.any { abs(num - it) <= it * 1e-9 }
        if (!isKnownScaleFactor) return UnwrappedExpr(trimmed, 1.0)

        val factor = if (op == "*") num else 1.0 / num
        return UnwrappedExpr(inner, factor)
    }

    private val KNOWN_SCALE_FACTORS = listOf(
        10.0, 60.0, 100.0, 1000.0, 3600.0, 1e6, 1e9, 1e12, 1e15,
        0.1, 0.01, 0.001, 1e-6, 1e-9, 1e-12
    )

    private fun hasBalancedParens(text: String): Boolean {
        var depth = 0
        for (ch in text) {
            if (ch == '(') depth++
            else if (ch == ')') {
                depth--
                if (depth < 0) return false
            }
        }
        return depth == 0
    }

    /**
     * Scales an expression cleanly from [fromUnit] to [toUnit] without stacking repeated `* 1000 * 1000 / 1e6` chains.
     * Example: `convertExpression("2 / (552 * 5)", "M", "mM")` -> `"(2 / (552 * 5)) * 1000"`.
     * Example: `convertExpression("(2 / (552 * 5)) * 1000", "mM", "M")` -> `"2 / (552 * 5)"`.
     */
    fun convertExpression(expression: String, fromUnit: String?, toUnit: String?): String {
        val stepFactor = conversionFactor(fromUnit, toUnit) ?: return expression
        val unwrapped = unwrapTrailingScale(expression)
        val netFactor = unwrapped.multiplierFromBase * stepFactor
        val base = unwrapped.baseExpr

        return applyNetFactor(base, netFactor)
    }

    /**
     * Wraps a base-unit formula with a target-unit conversion factor (used by calculators like Molarity).
     */
    fun wrapWithFactor(baseExpression: String, factorFromBase: Double): String {
        val base = baseExpression.trim()
        if (base.isEmpty()) return ""
        return applyNetFactor(base, factorFromBase)
    }

    private fun applyNetFactor(baseExpr: String, netFactor: Double): String {
        if (!netFactor.isFinite() || netFactor <= 0.0) return baseExpr
        if (abs(netFactor - 1.0) <= 1e-11) return baseExpr

        val wrappedBase = if (needsOuterParens(baseExpr)) "($baseExpr)" else baseExpr
        return if (netFactor >= 1.0) {
            "$wrappedBase * ${formatFactorLiteral(netFactor)}"
        } else {
            val inverse = 1.0 / netFactor
            "$wrappedBase / ${formatFactorLiteral(inverse)}"
        }
    }

    private fun needsOuterParens(expr: String): Boolean {
        val trimmed = expr.trim()
        if (trimmed.isEmpty()) return false
        // Simple number or single variable doesn't need extra parentheses
        if (trimmed.matches(Regex("""^[0-9]+(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?$"""))) return false
        if (trimmed.matches(Regex("""^[A-Za-z][A-Za-z0-9_]*$"""))) return false
        // Already wrapped in a single matching outer pair of parentheses
        if (trimmed.startsWith("(") && trimmed.endsWith(")")) {
            var depth = 0
            var enclosesAll = true
            for (i in 0 until trimmed.lastIndex) {
                val ch = trimmed[i]
                if (ch == '(') depth++
                else if (ch == ')') depth--
                if (depth == 0) {
                    enclosesAll = false
                    break
                }
            }
            if (enclosesAll) return false
        }
        return true
    }

    /**
     * Strips redundant `"R1 | "` prefixes and trailing hardcoded known-unit parentheses like `"(M)"` or `"(g/mol)"`
     * so the left `R1` badge and right dynamic unit pill are never duplicated or contradicted when units change.
     */
    fun cleanImportedStepTitle(rawTitle: String?): String {
        var title = rawTitle?.trim().orEmpty()
        if (title.isEmpty()) return "Calculation"

        // Strip leading "R1 | ", "R12 | ", etc.
        title = title.replace(Regex("""^R\d+\s*\|\s*""", RegexOption.IGNORE_CASE), "").trim()

        // Strip trailing parenthesized known unit suffix, e.g. "Molarity (M)" -> "Molarity"
        val trailingParen = Regex("""\s*\(([^()]+)\)\s*$""").find(title)
        if (trailingParen != null) {
            val inner = trailingParen.groupValues[1].trim()
            if (isKnownStandaloneUnit(inner)) {
                val stripped = title.removeRange(trailingParen.range).trim()
                if (stripped.isNotEmpty()) {
                    title = stripped
                }
            }
        }
        return title.ifBlank { "Calculation" }
    }

    private fun isKnownStandaloneUnit(token: String): Boolean {
        if (token.isBlank()) return false
        val resolved = resolveTapeUnit(token, null)
        if (resolved == "none") return false
        // resolveTapeUnit echoes back unknown strings verbatim, so verify against known unit set
        return KNOWN_UNIT_TOKENS.contains(resolved) || KNOWN_UNIT_TOKENS.contains(token.trim())
    }

    private val KNOWN_UNIT_TOKENS = setOf(
        "% (w/v)", "% w/v", "% (w/w)", "% (v/v)", "g/mol", "kJ/mol", "J/mol",
        "kJ/(mol·K)", "J/(mol·K)", "L/(mol·cm)", "M⁻¹·cm⁻¹", "mg/mL", "µg/mL",
        "ng/mL", "mg/L", "g/L", "g/cm³", "g/mL", "kg/L", "mol/kg", "mol/L",
        "mol/s", "L/mol", "cm³", "mmHg", "torr", "kcal", "kmol", "mmol", "µmol", "nmol", "pmol",
        "mM", "µM", "uM", "nM", "pM", "ppm", "ppb", "kPa", "mV", "µg", "ug", "ng",
        "mg", "kg", "µL", "uL", "mL", "min", "pKa", "pOH", "pH", "atm", "bar",
        "psi", "Pa", "°C", "°F", "mol", "kJ", "cal", "eV", "Hz", "nm", "µm",
        "cm", "mm", "s⁻¹", "min⁻¹", "h⁻¹", "eq", "M", "N", "g", "L", "J", "V",
        "K", "s", "h", "m", "C", "W", "A", "%", "Da", "kDa", "kg/mol", "mOsm/L"
    )
}
