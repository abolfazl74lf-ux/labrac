package com.example.ui.calculators.equationbalancer

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Single reaction step inside Reaction Algebra / Hess's Law combination.
 */
data class AlgebraReactionStep(
    val id: String,
    val equationText: String,
    val multiplier: Double = 1.0,
    val isReversed: Boolean = false,
    val deltaHKj: Double? = null,
    val equilibriumK: Double? = null
)

/**
 * Step after parsing/scaling, ready for transparent display.
 */
data class ScaledAlgebraStep(
    val id: String,
    val reactants: List<SpeciesTerm>,
    val products: List<SpeciesTerm>,
    val signedMultiplier: Double,
    val scaledDeltaHKj: Double?,
    val scaledEquilibriumK: Double?,
    val autoBalanced: Boolean,
    val arrow: String = "→"
) {
    val unicodeEquation: String
        get() = ChemicalFormatter.formatEquationUnicode(reactants, products, arrow)
}

/**
 * Species whose net stoichiometric contribution across all combined steps canceled to zero.
 */
data class CanceledIntermediate(
    val term: SpeciesTerm,
    val canceledAmount: Double
) {
    val unicodeFormula: String
        get() = ChemicalFormatter.formatFormulaUnicode(term.formula, term.charge, term.isElectron)
}

/**
 * Combined result of Reaction Algebra / Hess's Law addition.
 */
data class AlgebraReactionResult(
    val isSuccess: Boolean,
    val errorMessage: String? = null,
    val scaledSteps: List<ScaledAlgebraStep> = emptyList(),
    val netReactants: List<SpeciesTerm> = emptyList(),
    val netProducts: List<SpeciesTerm> = emptyList(),
    val canceledIntermediates: List<CanceledIntermediate> = emptyList(),
    val netDeltaHKj: Double? = null,
    val netEquilibriumK: Double? = null,
    val integerScaleFactor: Int = 1,
    val arrow: String = "→"
) {
    val netEquationUnicode: String
        get() = ChemicalFormatter.formatEquationUnicode(netReactants, netProducts, arrow)

    val netEquationLatex: String
        get() = ChemicalFormatter.formatEquationLatex(
            netReactants,
            netProducts,
            if (arrow == "⇌") "<=>" else "->"
        )
}

data class AlgebraPreset(
    val name: String,
    val description: String,
    val steps: List<AlgebraReactionStep>
)

/**
 * Pure Kotlin Reaction Algebra & Hess's Law engine.
 * Combines weighted / reversed chemical equations by canonical species key (`formula|charge|state`),
 * tracks canceled intermediates, and calculates combined `ΔH_net` and `K_net`.
 */
object ReactionAlgebraEngine {

    private const val EPS = 1e-6

    val presets: List<AlgebraPreset> = listOf(
        AlgebraPreset(
            name = "Hess's Law: CO Formation (C + ½ O₂ → CO)",
            description = "Cancel CO₂(g) by reversing the CO combustion step to obtain ΔH_net = −110.5 kJ/mol.",
            steps = listOf(
                AlgebraReactionStep(
                    id = "step_1",
                    equationText = "C(s) + O2(g) -> CO2(g)",
                    multiplier = 1.0,
                    isReversed = false,
                    deltaHKj = -393.5
                ),
                AlgebraReactionStep(
                    id = "step_2",
                    equationText = "CO(g) + 0.5 O2(g) -> CO2(g)",
                    multiplier = 1.0,
                    isReversed = true,
                    deltaHKj = -283.0
                )
            )
        ),
        AlgebraPreset(
            name = "Two-Step Acid/Redox Coupling",
            description = "Couple MnO₄⁻/Fe²⁺ redox with water auto-protolysis neutralization.",
            steps = listOf(
                AlgebraReactionStep(
                    id = "step_1",
                    equationText = "MnO4-(aq) + 5 Fe2+(aq) + 8 H+(aq) -> Mn2+(aq) + 5 Fe3+(aq) + 4 H2O(l)",
                    multiplier = 1.0,
                    isReversed = false
                ),
                AlgebraReactionStep(
                    id = "step_2",
                    equationText = "H2O(l) -> H+(aq) + OH-(aq)",
                    multiplier = 4.0,
                    isReversed = false
                )
            )
        ),
        AlgebraPreset(
            name = "Equilibrium Constant Combination (K₁ × K₂)",
            description = "Add two coupled equilibria to cancel B(aq) and compute K_net = K₁ · K₂.",
            steps = listOf(
                AlgebraReactionStep(
                    id = "step_1",
                    equationText = "A(aq) <=> B(aq)",
                    multiplier = 1.0,
                    isReversed = false,
                    equilibriumK = 4.0
                ),
                AlgebraReactionStep(
                    id = "step_2",
                    equationText = "B(aq) <=> C(aq)",
                    multiplier = 1.0,
                    isReversed = false,
                    equilibriumK = 2.5
                )
            )
        )
    )

    fun combine(
        steps: List<AlgebraReactionStep>,
        normalizeToIntegers: Boolean = false
    ): AlgebraReactionResult {
        val activeSteps = steps.filter { it.equationText.isNotBlank() && abs(it.multiplier) > EPS }
        if (activeSteps.isEmpty()) {
            return AlgebraReactionResult(
                isSuccess = false,
                errorMessage = "Add at least one reaction step with a non-zero multiplier."
            )
        }

        val scaledSteps = mutableListOf<ScaledAlgebraStep>()
        // Track net signed amounts (reactants negative, products positive)
        val netMap = LinkedHashMap<String, Pair<SpeciesTerm, Double>>()
        // Track total positive & negative contributions to detect canceled intermediates accurately
        val posContrib = mutableMapOf<String, Double>()
        val negContrib = mutableMapOf<String, Double>()

        var allHaveDeltaH = true
        var netDeltaH = 0.0
        var allHaveValidK = true
        var netK = 1.0
        var anyEquilibriumArrow = false

        for (step in activeSteps) {
            if (step.multiplier <= 0.0) {
                return AlgebraReactionResult(
                    isSuccess = false,
                    errorMessage = "Multiplier for step '${step.id}' must be greater than 0. Use the Reverse toggle to flip a reaction."
                )
            }

            val parsedStep = try {
                parseStep(step)
            } catch (e: Exception) {
                return AlgebraReactionResult(
                    isSuccess = false,
                    errorMessage = "Step '${step.id}': ${e.message ?: "Unable to parse equation."}"
                )
            }

            if (parsedStep.arrow == "⇌") anyEquilibriumArrow = true
            val signedMult = if (step.isReversed) -step.multiplier else step.multiplier

            // Orient reactants & products for display after reversal & scaling
            val effectiveReactants = (if (step.isReversed) parsedStep.products else parsedStep.reactants)
                .map { it.copy(coefficient = it.coefficient * step.multiplier) }
            val effectiveProducts = (if (step.isReversed) parsedStep.reactants else parsedStep.products)
                .map { it.copy(coefficient = it.coefficient * step.multiplier) }

            // Accumulate into net stoichiometry: reactants contribute -coeff * signedMult, products +coeff * signedMult
            for (term in parsedStep.reactants) {
                val delta = -term.coefficient * signedMult
                accumulate(netMap, posContrib, negContrib, term, delta)
            }
            for (term in parsedStep.products) {
                val delta = +term.coefficient * signedMult
                accumulate(netMap, posContrib, negContrib, term, delta)
            }

            val scaledDH = step.deltaHKj?.let { signedMult * it }
            if (step.deltaHKj != null) {
                netDeltaH += scaledDH!!
            } else {
                allHaveDeltaH = false
            }

            val scaledK = step.equilibriumK?.takeIf { it > 0.0 }?.pow(signedMult)
            if (scaledK != null && scaledK.isFinite()) {
                netK *= scaledK
            } else {
                allHaveValidK = false
            }

            scaledSteps.add(
                ScaledAlgebraStep(
                    id = step.id,
                    reactants = effectiveReactants,
                    products = effectiveProducts,
                    signedMultiplier = signedMult,
                    scaledDeltaHKj = scaledDH,
                    scaledEquilibriumK = scaledK,
                    autoBalanced = parsedStep.autoBalanced,
                    arrow = parsedStep.arrow
                )
            )
        }

        val netReactants = mutableListOf<SpeciesTerm>()
        val netProducts = mutableListOf<SpeciesTerm>()
        val canceled = mutableListOf<CanceledIntermediate>()

        for ((key, entry) in netMap) {
            val (template, netCoeff) = entry
            val p = posContrib[key] ?: 0.0
            val n = negContrib[key] ?: 0.0
            when {
                abs(netCoeff) < EPS -> {
                    val amt = minOf(p, n)
                    if (amt > EPS) {
                        canceled.add(CanceledIntermediate(template.copy(coefficient = amt), amt))
                    }
                }
                netCoeff < 0.0 -> {
                    netReactants.add(template.copy(coefficient = -netCoeff))
                }
                else -> {
                    netProducts.add(template.copy(coefficient = netCoeff))
                }
            }
        }

        var scaleFactor = 1
        var finalReactants = netReactants.toList()
        var finalProducts = netProducts.toList()
        var finalDeltaH: Double? = if (allHaveDeltaH) netDeltaH else null
        var finalK: Double? = if (allHaveValidK) netK else null

        if (normalizeToIntegers) {
            val allCoeffs = (finalReactants + finalProducts).map { it.coefficient }
            val computed = findIntegerScaleFactor(allCoeffs)
            if (computed != null && computed > 1) {
                scaleFactor = computed
                finalReactants = finalReactants.map { it.copy(coefficient = (it.coefficient * scaleFactor).roundToInt().toDouble()) }
                finalProducts = finalProducts.map { it.copy(coefficient = (it.coefficient * scaleFactor).roundToInt().toDouble()) }
                finalDeltaH = finalDeltaH?.let { it * scaleFactor }
                finalK = finalK?.pow(scaleFactor.toDouble())
            } else if (computed == 1) {
                // Also reduce common integer GCD if already all integers (e.g., 2, 2, 2 -> 1, 1, 1)
                val ints = allCoeffs.map { it.roundToInt() }
                if (ints.isNotEmpty() && allCoeffs.all { abs(it - it.roundToInt()) < 1e-4 }) {
                    val g = ints.reduce { acc, v -> ChemicalMatrixSolver.gcd(acc, v) }
                    if (g > 1) {
                        finalReactants = finalReactants.map { it.copy(coefficient = (it.coefficient / g).roundToInt().toDouble()) }
                        finalProducts = finalProducts.map { it.copy(coefficient = (it.coefficient / g).roundToInt().toDouble()) }
                        finalDeltaH = finalDeltaH?.let { it / g }
                        finalK = finalK?.pow(1.0 / g)
                    }
                }
            }
        }

        return AlgebraReactionResult(
            isSuccess = true,
            scaledSteps = scaledSteps,
            netReactants = finalReactants,
            netProducts = finalProducts,
            canceledIntermediates = canceled,
            netDeltaHKj = finalDeltaH,
            netEquilibriumK = finalK,
            integerScaleFactor = scaleFactor,
            arrow = if (anyEquilibriumArrow) "⇌" else "→"
        )
    }

    private data class ParsedStep(
        val reactants: List<SpeciesTerm>,
        val products: List<SpeciesTerm>,
        val arrow: String,
        val autoBalanced: Boolean
    )

    private fun parseStep(step: AlgebraReactionStep): ParsedStep {
        val split = ChemicalSpeciesParser.splitEquationSides(step.equationText)
            ?: throw IllegalArgumentException("Equation must contain one reaction arrow (e.g. '->' or '<=>').")
        if (split.reactants.isEmpty() || split.products.isEmpty()) {
            throw IllegalArgumentException("Both sides must contain at least one species.")
        }

        val rPairs = split.reactants.map { ChemicalSpeciesParser.parseTermWithCoefficient(it) }
        val pPairs = split.products.map { ChemicalSpeciesParser.parseTermWithCoefficient(it) }

        val allImplicitOne = (rPairs + pPairs).all { abs(it.first - 1.0) < EPS }
        val isAlreadyBalanced = isBalanced(rPairs, pPairs)

        // Respect explicit coefficients (like `0.5 O2(g)`); only auto-balance when all coeffs are implicit 1 and unbalanced
        if (allImplicitOne && !isAlreadyBalanced) {
            val balanced = balanceChemicalEquation(step.equationText)
            if (balanced.isSuccess) {
                return ParsedStep(
                    reactants = balanced.reactants.map {
                        SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
                    },
                    products = balanced.products.map {
                        SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
                    },
                    arrow = split.arrow,
                    autoBalanced = true
                )
            }
        }

        return ParsedStep(
            reactants = rPairs.map { (c, sp) -> sp.toSpeciesTerm(c) },
            products = pPairs.map { (c, sp) -> sp.toSpeciesTerm(c) },
            arrow = split.arrow,
            autoBalanced = false
        )
    }

    private fun isBalanced(
        rPairs: List<Pair<Double, ParsedSpecies>>,
        pPairs: List<Pair<Double, ParsedSpecies>>
    ): Boolean {
        val allElements = (rPairs.flatMap { it.second.atomCounts.keys } + pPairs.flatMap { it.second.atomCounts.keys }).distinct()
        for (elem in allElements) {
            val rCount = rPairs.sumOf { (c, sp) -> c * (sp.atomCounts[elem] ?: 0) }
            val pCount = pPairs.sumOf { (c, sp) -> c * (sp.atomCounts[elem] ?: 0) }
            if (abs(rCount - pCount) > 1e-4) return false
        }
        val rCharge = rPairs.sumOf { (c, sp) -> c * sp.charge }
        val pCharge = pPairs.sumOf { (c, sp) -> c * sp.charge }
        return abs(rCharge - pCharge) < 1e-4
    }

    private fun accumulate(
        netMap: LinkedHashMap<String, Pair<SpeciesTerm, Double>>,
        posContrib: MutableMap<String, Double>,
        negContrib: MutableMap<String, Double>,
        term: SpeciesTerm,
        delta: Double
    ) {
        val key = term.canonicalKey
        val existing = netMap[key]
        if (existing == null) {
            netMap[key] = term.copy(coefficient = 1.0) to delta
        } else {
            netMap[key] = existing.first to (existing.second + delta)
        }
        if (delta > 0) {
            posContrib[key] = (posContrib[key] ?: 0.0) + delta
        } else if (delta < 0) {
            negContrib[key] = (negContrib[key] ?: 0.0) + (-delta)
        }
    }

    private fun findIntegerScaleFactor(coeffs: List<Double>): Int? {
        if (coeffs.isEmpty()) return null
        for (mult in 1..24) {
            if (coeffs.all { abs(it * mult - (it * mult).roundToInt()) < 1e-4 }) {
                return mult
            }
        }
        return null
    }
}
