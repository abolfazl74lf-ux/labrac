package com.example.ui.calculators.equationbalancer

import kotlin.math.abs

/**
 * Result of Complete & Net Ionic Equation analysis for a chemical reaction.
 */
data class IonicEquationResult(
    val isApplicable: Boolean,
    val reasonIfNotApplicable: String? = null,
    val statesAutoInferred: Boolean = false,
    val arrow: String = "→",
    val molecularWithStatesReactants: List<SpeciesTerm> = emptyList(),
    val molecularWithStatesProducts: List<SpeciesTerm> = emptyList(),
    val completeIonicReactants: List<SpeciesTerm> = emptyList(),
    val completeIonicProducts: List<SpeciesTerm> = emptyList(),
    val spectatorIons: List<SpeciesTerm> = emptyList(),
    val netIonicReactants: List<SpeciesTerm> = emptyList(),
    val netIonicProducts: List<SpeciesTerm> = emptyList()
) {
    val molecularUnicode: String
        get() = ChemicalFormatter.formatEquationUnicode(molecularWithStatesReactants, molecularWithStatesProducts, arrow)

    val molecularLatex: String
        get() = ChemicalFormatter.formatEquationLatex(
            molecularWithStatesReactants,
            molecularWithStatesProducts,
            if (arrow == "⇌") "<=>" else "->"
        )

    val completeIonicUnicode: String
        get() = ChemicalFormatter.formatEquationUnicode(completeIonicReactants, completeIonicProducts, arrow)

    val completeIonicLatex: String
        get() = ChemicalFormatter.formatEquationLatex(
            completeIonicReactants,
            completeIonicProducts,
            if (arrow == "⇌") "<=>" else "->"
        )

    val netIonicUnicode: String
        get() = ChemicalFormatter.formatEquationUnicode(netIonicReactants, netIonicProducts, arrow)

    val netIonicLatex: String
        get() = ChemicalFormatter.formatEquationLatex(
            netIonicReactants,
            netIonicProducts,
            if (arrow == "⇌") "<=>" else "->"
        )

    val spectatorIonsUnicode: List<String>
        get() = spectatorIons.map { ChemicalFormatter.formatFormulaUnicode(it.formula, it.charge, it.isElectron) }
}

/**
 * Pure Kotlin Complete & Net Ionic Equation Engine using standard aqueous solubility rules,
 * strong acid / strong base tables, and smart physical-state auto-inference.
 */
object IonicEquationEngine {

    val STRONG_ACIDS = setOf("HCl", "HBr", "HI", "HNO3", "HClO4", "HClO3", "H2SO4")

    val STRONG_BASES = setOf("LiOH", "NaOH", "KOH", "RbOH", "CsOH", "Ca(OH)2", "Sr(OH)2", "Ba(OH)2")

    private val WEAK_ACIDS = setOf("CH3COOH", "HC2H3O2", "HF", "HCN", "H2CO3", "H3PO4", "HNO2", "H2SO3", "HClO")

    private val LIQUID_SPECIES = setOf("H2O", "Br2", "Hg")

    private val GAS_SPECIES = setOf("CO2", "H2", "O2", "N2", "NH3", "H2S", "SO2", "SO3", "NO", "NO2", "CO", "Cl2", "F2", "CH4", "C2H6", "C2H4", "C2H2", "C3H8", "C4H10")

    private val GROUP_1_CATIONS = setOf("Li", "Na", "K", "Rb", "Cs", "Fr")
    private val ALWAYS_SOLUBLE_CATIONS = GROUP_1_CATIONS + "NH4"
    private val ALWAYS_SOLUBLE_ANIONS = setOf("NO3", "CH3COO", "C2H3O2", "ClO4", "ClO3")
    private val HALIDE_ANIONS = setOf("Cl", "Br", "I")
    private val HALIDE_INSOLUBLE_CATIONS = setOf("Ag", "Pb", "Hg2")
    private val SULFATE_INSOLUBLE_CATIONS = setOf("Ba", "Sr", "Pb", "Ca")
    private val INSOLUBLE_CLASS_ANIONS = setOf("CO3", "PO4", "OH", "S", "CrO4", "SO3", "C2O4")
    private val SOLUBLE_HEAVY_G2_HYDROXIDES = setOf("Ca", "Sr", "Ba")

    /** Standard cation oxidation states ordered by most common aqueous state. */
    private val CATION_CHARGES: Map<String, List<Int>> = mapOf(
        "Li" to listOf(1),
        "Na" to listOf(1),
        "K" to listOf(1),
        "Rb" to listOf(1),
        "Cs" to listOf(1),
        "NH4" to listOf(1),
        "H" to listOf(1),
        "Ag" to listOf(1),
        "Mg" to listOf(2),
        "Ca" to listOf(2),
        "Sr" to listOf(2),
        "Ba" to listOf(2),
        "Zn" to listOf(2),
        "Cu" to listOf(2, 1),
        "Fe" to listOf(2, 3),
        "Al" to listOf(3),
        "Pb" to listOf(2, 4),
        "Hg2" to listOf(2),
        "Hg" to listOf(2),
        "Ni" to listOf(2),
        "Co" to listOf(2),
        "Mn" to listOf(2),
        "Cr" to listOf(3)
    )

    /** Standard anions mapped to ionic charge. Ordered longest-first during matching. */
    private val ANION_CHARGES: List<Pair<String, Int>> = listOf(
        "CH3COO" to -1,
        "C2H3O2" to -1,
        "H2PO4" to -1,
        "HCO3" to -1,
        "HSO4" to -1,
        "HSO3" to -1,
        "HPO4" to -2,
        "Cr2O7" to -2,
        "C2O4" to -2,
        "CrO4" to -2,
        "ClO4" to -1,
        "ClO3" to -1,
        "ClO2" to -1,
        "MnO4" to -1,
        "S2O3" to -2,
        "NO3" to -1,
        "NO2" to -1,
        "SO4" to -2,
        "SO3" to -2,
        "CO3" to -2,
        "PO4" to -3,
        "ClO" to -1,
        "OH" to -1,
        "CN" to -1,
        "SCN" to -1,
        "Cl" to -1,
        "Br" to -1,
        "I" to -1,
        "F" to -1,
        "S" to -2
    )

    private data class IonicSalt(
        val cation: String,
        val cationCount: Int,
        val cationCharge: Int,
        val anion: String,
        val anionCount: Int,
        val anionCharge: Int
    )

    /**
     * Generates Complete Ionic, Spectator Ions, and Net Ionic equations from a raw equation string.
     */
    fun generate(rawEquation: String): IonicEquationResult {
        val balanced = balanceChemicalEquation(rawEquation)
        if (!balanced.isSuccess) {
            return IonicEquationResult(
                isApplicable = false,
                reasonIfNotApplicable = balanced.errorMessage ?: "Unable to balance equation."
            )
        }
        return generateFromBalanced(balanced)
    }

    /**
     * Generates Complete Ionic, Spectator Ions, and Net Ionic equations from an already balanced result.
     */
    fun generateFromBalanced(balanced: BalancedEquationResult): IonicEquationResult {
        val rInput = balanced.reactants.map {
            SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
        }
        val pInput = balanced.products.map {
            SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
        }

        val anyExplicitCharge = rInput.any { it.charge != 0 } || pInput.any { it.charge != 0 }
        val anyElectrolyte = (rInput + pInput).any { isStrongElectrolyteFormula(it.formula) }

        if (!anyExplicitCharge && !anyElectrolyte) {
            return IonicEquationResult(
                isApplicable = false,
                arrow = balanced.arrow,
                reasonIfNotApplicable = "Non-ionic / molecular reaction — no aqueous electrolyte dissociation."
            )
        }

        var inferredAny = false

        fun resolveState(term: SpeciesTerm): SpeciesTerm {
            if (term.isElectron) return term
            if (!term.state.isNullOrBlank()) return term
            val inferred = inferState(term.formula, term.charge)
            if (inferred != null) {
                inferredAny = true
                return term.copy(state = inferred)
            }
            return term
        }

        val rWithStates = rInput.map(::resolveState)
        val pWithStates = pInput.map(::resolveState)

        // Ensure at least one aqueous electrolyte or ionic species actually exists in (aq)
        val hasAqueousIonicActivity = (rWithStates + pWithStates).any { term ->
            term.state == "aq" && (term.charge != 0 || isStrongElectrolyteFormula(term.formula))
        }
        if (!hasAqueousIonicActivity) {
            return IonicEquationResult(
                isApplicable = false,
                arrow = balanced.arrow,
                statesAutoInferred = inferredAny,
                molecularWithStatesReactants = rWithStates,
                molecularWithStatesProducts = pWithStates,
                reasonIfNotApplicable = "Non-ionic / molecular reaction — no aqueous electrolyte dissociation."
            )
        }

        val completeReactants = mergeTerms(rWithStates.flatMap(::dissociateIfAqueousStrongElectrolyte))
        val completeProducts = mergeTerms(pWithStates.flatMap(::dissociateIfAqueousStrongElectrolyte))

        // Identify spectator ions (matching canonical formula + charge + state appearing on both sides)
        val rMap = completeReactants.associateBy { it.canonicalKey }.toMutableMap()
        val pMap = completeProducts.associateBy { it.canonicalKey }.toMutableMap()

        val spectators = mutableListOf<SpeciesTerm>()
        val netReactants = mutableListOf<SpeciesTerm>()
        val netProducts = mutableListOf<SpeciesTerm>()

        for (term in completeReactants) {
            val counterpart = pMap[term.canonicalKey]
            if (counterpart != null && (term.charge != 0 || term.isElectron)) {
                val canceled = minOf(term.coefficient, counterpart.coefficient)
                if (canceled > 1e-6) {
                    spectators.add(term.copy(coefficient = canceled))
                }
                val remR = term.coefficient - canceled
                if (remR > 1e-6) {
                    netReactants.add(term.copy(coefficient = remR))
                }
            } else {
                netReactants.add(term)
            }
        }

        for (term in completeProducts) {
            val counterpart = rMap[term.canonicalKey]
            if (counterpart != null && (term.charge != 0 || term.isElectron)) {
                val canceled = minOf(counterpart.coefficient, term.coefficient)
                val remP = term.coefficient - canceled
                if (remP > 1e-6) {
                    netProducts.add(term.copy(coefficient = remP))
                }
            } else {
                netProducts.add(term)
            }
        }

        // Reduce net ionic coefficients by GCD if all are integers
        val (reducedNetR, reducedNetP) = reduceByGcd(netReactants, netProducts)

        return IonicEquationResult(
            isApplicable = true,
            statesAutoInferred = inferredAny,
            arrow = balanced.arrow,
            molecularWithStatesReactants = rWithStates,
            molecularWithStatesProducts = pWithStates,
            completeIonicReactants = completeReactants,
            completeIonicProducts = completeProducts,
            spectatorIons = spectators,
            netIonicReactants = reducedNetR,
            netIonicProducts = reducedNetP
        )
    }

    /**
     * Checks solubility of a formula (neutral ionic salt, strong acid, or strong base).
     * Returns `true` if soluble `(aq)`, `false` if insoluble precipitate `(s)`, or `null` if unknown/molecular.
     */
    fun isSolubleInWater(formula: String): Boolean? {
        if (formula in STRONG_ACIDS) return true
        if (formula in STRONG_BASES) return true
        if (formula in WEAK_ACIDS) return true

        val salt = parseIonicSalt(formula) ?: return null
        val cat = salt.cation
        val an = salt.anion

        // Rule 1: Group 1 cations, NH4+, nitrates, acetates, perchlorates, chlorates are soluble
        if (cat in ALWAYS_SOLUBLE_CATIONS || an in ALWAYS_SOLUBLE_ANIONS) return true

        // Rule 2: Halides (Cl-, Br-, I-) soluble except Ag+, Pb2+, Hg2^2+
        if (an in HALIDE_ANIONS) return cat !in HALIDE_INSOLUBLE_CATIONS

        // Rule 3: Sulfates (SO4^2-) soluble except Ba2+, Sr2+, Pb2+, Ca2+
        if (an == "SO4") return cat !in SULFATE_INSOLUBLE_CATIONS

        // Rule 4: Hydroxides insoluble except Group 1, NH4+, and Ca2+, Sr2+, Ba2+
        if (an == "OH") return cat in SOLUBLE_HEAVY_G2_HYDROXIDES

        // Rule 5: Carbonates, phosphates, sulfides, chromates, sulfites, oxalates insoluble except Group 1 & NH4+
        if (an in INSOLUBLE_CLASS_ANIONS) return false

        // Rule 6: Fluorides generally insoluble with Ca2+, Mg2+, Sr2+, Ba2+, Pb2+
        if (an == "F") return cat !in setOf("Ca", "Mg", "Sr", "Ba", "Pb")

        return null
    }

    private fun isStrongElectrolyteFormula(formula: String): Boolean {
        if (formula in STRONG_ACIDS || formula in STRONG_BASES) return true
        val salt = parseIonicSalt(formula) ?: return false
        return isSolubleInWater(formula) == true && salt.cation != "H"
    }

    private fun inferState(formula: String, charge: Int): String? {
        if (charge != 0) return "aq"
        if (formula in LIQUID_SPECIES) return "l"
        if (formula in GAS_SPECIES) return "g"
        if (formula in STRONG_ACIDS || formula in STRONG_BASES || formula in WEAK_ACIDS) return "aq"
        return when (isSolubleInWater(formula)) {
            true -> "aq"
            false -> "s"
            null -> null
        }
    }

    private fun dissociateIfAqueousStrongElectrolyte(term: SpeciesTerm): List<SpeciesTerm> {
        if (term.isElectron || term.charge != 0) return listOf(term)
        if (term.state != "aq") return listOf(term)
        if (term.formula in WEAK_ACIDS) return listOf(term)

        // Strong acids
        if (term.formula in STRONG_ACIDS) {
            return dissociateStrongAcid(term)
        }

        // Strong bases & soluble ionic salts
        val salt = parseIonicSalt(term.formula) ?: return listOf(term)
        if (isSolubleInWater(term.formula) != true) return listOf(term)

        return listOf(
            SpeciesTerm(
                formula = salt.cation,
                coefficient = term.coefficient * salt.cationCount,
                state = "aq",
                charge = salt.cationCharge
            ),
            SpeciesTerm(
                formula = salt.anion,
                coefficient = term.coefficient * salt.anionCount,
                state = "aq",
                charge = salt.anionCharge
            )
        )
    }

    private fun dissociateStrongAcid(term: SpeciesTerm): List<SpeciesTerm> {
        val (hCount, anion, anionCharge) = when (term.formula) {
            "HCl" -> Triple(1, "Cl", -1)
            "HBr" -> Triple(1, "Br", -1)
            "HI" -> Triple(1, "I", -1)
            "HNO3" -> Triple(1, "NO3", -1)
            "HClO4" -> Triple(1, "ClO4", -1)
            "HClO3" -> Triple(1, "ClO3", -1)
            "H2SO4" -> Triple(2, "SO4", -2)
            else -> return listOf(term)
        }
        return listOf(
            SpeciesTerm("H", term.coefficient * hCount, "aq", +1),
            SpeciesTerm(anion, term.coefficient, "aq", anionCharge)
        )
    }

    /**
     * Parses a neutral ionic compound formula into its cation and anion units with charge-neutral counts.
     * Supports wrapped groups (e.g., `Ca(NO3)2`, `(NH4)2SO4`, `Al2(SO4)3`, `Ca(OH)2`) and acetate variants (`NaCH3COO`, `CH3COONa`).
     */
    private fun parseIonicSalt(formula: String): IonicSalt? {
        // Special organic acetate written anion-first: `CH3COONa`, `CH3COOK`, `CH3COOLi`, `CH3COONH4`
        if (formula.startsWith("CH3COO") && formula.length > 6) {
            val catPart = formula.removePrefix("CH3COO")
            val parsedCat = parseGroupWithCount(catPart) ?: return null
            val catCharges = CATION_CHARGES[parsedCat.first] ?: return null
            if (catCharges.any { it * parsedCat.second - 1 == 0 }) {
                return IonicSalt(parsedCat.first, parsedCat.second, 1, "CH3COO", 1, -1)
            }
        }

        // Try matching known cation prefix + known anion suffix
        for ((cat, possibleCharges) in CATION_CHARGES.entries.sortedByDescending { it.key.length }) {
            val catResult = consumeLeadingGroup(formula, cat) ?: continue
            val (catCount, remainder) = catResult
            if (remainder.isEmpty()) continue

            for ((an, anCharge) in ANION_CHARGES) {
                val anCount = consumeExactGroup(remainder, an) ?: continue
                val matchingCatCharge = possibleCharges.firstOrNull { catCharge ->
                    catCharge * catCount + anCharge * anCount == 0
                }
                if (matchingCatCharge != null) {
                    return IonicSalt(cat, catCount, matchingCatCharge, an, anCount, anCharge)
                }
            }
        }
        return null
    }

    private fun consumeLeadingGroup(formula: String, group: String): Pair<Int, String>? {
        val patterns = listOf("($group)", "[$group]", group)
        for (pat in patterns) {
            if (formula.startsWith(pat)) {
                var idx = pat.length
                val digitStart = idx
                while (idx < formula.length && formula[idx].isDigit()) idx++
                val count = if (idx > digitStart) formula.substring(digitStart, idx).toIntOrNull() ?: return null else 1
                // Ensure we didn't match `C` inside `Ca` or `Cl` when unparenthesized
                if (pat == group && count == 1 && idx < formula.length && formula[idx].isLowerCase()) {
                    continue
                }
                return count to formula.substring(idx)
            }
        }
        return null
    }

    private fun consumeExactGroup(text: String, group: String): Int? {
        val patterns = listOf("($group)", "[$group]", group)
        for (pat in patterns) {
            if (text == pat) return 1
            if (text.startsWith(pat)) {
                val suffix = text.substring(pat.length)
                if (suffix.isNotEmpty() && suffix.all { it.isDigit() }) {
                    // Only allow bare trailing digits on parenthesized groups or single-element anions
                    // (avoid misreading `SO42` as 2 sulfates if unparenthesized)
                    if (pat.startsWith("(") || pat.startsWith("[") || group.length <= 2) {
                        return suffix.toIntOrNull()
                    }
                }
            }
        }
        return null
    }

    private fun parseGroupWithCount(text: String): Pair<String, Int>? {
        val wrapped = Regex("""^\(([A-Za-z0-9]+)\)(\d*)$""").find(text)
        if (wrapped != null) {
            return wrapped.groupValues[1] to (wrapped.groupValues[2].toIntOrNull() ?: 1)
        }
        val bare = Regex("""^([A-Za-z0-9]+)$""").find(text)
        return bare?.groupValues?.get(1)?.to(1)
    }

    private fun mergeTerms(terms: List<SpeciesTerm>): List<SpeciesTerm> {
        val map = LinkedHashMap<String, SpeciesTerm>()
        for (t in terms) {
            val existing = map[t.canonicalKey]
            if (existing == null) {
                map[t.canonicalKey] = t
            } else {
                map[t.canonicalKey] = existing.copy(coefficient = existing.coefficient + t.coefficient)
            }
        }
        return map.values.filter { it.coefficient > 1e-6 }
    }

    private fun reduceByGcd(
        reactants: List<SpeciesTerm>,
        products: List<SpeciesTerm>
    ): Pair<List<SpeciesTerm>, List<SpeciesTerm>> {
        val all = reactants + products
        if (all.isEmpty() || all.any { !it.isIntegerCoefficient }) {
            return reactants to products
        }
        val ints = all.map { it.intCoefficient }.filter { it > 0 }
        if (ints.isEmpty()) return reactants to products
        val g = ints.reduce { acc, v -> ChemicalMatrixSolver.gcd(acc, v) }
        if (g <= 1) return reactants to products
        return reactants.map { it.copy(coefficient = (it.intCoefficient / g).toDouble()) } to
            products.map { it.copy(coefficient = (it.intCoefficient / g).toDouble()) }
    }
}
