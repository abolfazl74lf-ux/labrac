package com.example.ui.calculators.equationbalancer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.lifecycle.ViewModel

data class BalancedSpecies(
    val formula: String,
    val coefficient: Int,
    val state: String? = null,
    val charge: Int = 0
)

data class ElementBalanceCheck(
    val element: String,
    val reactantAtoms: Int,
    val productAtoms: Int,
    val isBalanced: Boolean
)

/**
 * Conservation audit entry for total ionic charge on reactants vs products.
 */
data class ChargeBalanceCheck(
    val reactantCharge: Int,
    val productCharge: Int,
    val isBalanced: Boolean
) {
    val reactantDisplay: String get() = ChemicalFormatter.formatChargeSigned(reactantCharge)
    val productDisplay: String get() = ChemicalFormatter.formatChargeSigned(productCharge)
}

/**
 * Unified conservation audit row supporting both element atoms and net ionic `Charge`.
 */
data class ConservationAuditEntry(
    val label: String,
    val reactantValue: Int,
    val productValue: Int,
    val isBalanced: Boolean,
    val isCharge: Boolean = false
) {
    val reactantDisplay: String
        get() = if (isCharge) ChemicalFormatter.formatChargeSigned(reactantValue) else reactantValue.toString()
    val productDisplay: String
        get() = if (isCharge) ChemicalFormatter.formatChargeSigned(productValue) else productValue.toString()
}

data class ReactionPreset(
    val name: String,
    val category: String,
    val rawEquation: String,
    val description: String
)

data class ReactionAlgebraUiState(
    val steps: List<AlgebraReactionStep> = ReactionAlgebraEngine.presets.first().steps,
    val normalizeToIntegers: Boolean = false,
    val result: AlgebraReactionResult? = ReactionAlgebraEngine.combine(
        ReactionAlgebraEngine.presets.first().steps,
        normalizeToIntegers = false
    ),
    val activePresetName: String? = ReactionAlgebraEngine.presets.first().name
)

data class BalancerUiState(
    val inputEquation: String = "C6H12O6 + O2 -> CO2 + H2O",
    val balancedEquation: String = "C6H12O6 + 6 O2 -> 6 CO2 + 6 H2O",
    val reactants: List<BalancedSpecies> = listOf(
        BalancedSpecies("C6H12O6", 1),
        BalancedSpecies("O2", 6)
    ),
    val products: List<BalancedSpecies> = listOf(
        BalancedSpecies("CO2", 6),
        BalancedSpecies("H2O", 6)
    ),
    val elementChecks: List<ElementBalanceCheck> = listOf(
        ElementBalanceCheck("C", 6, 6, true),
        ElementBalanceCheck("H", 12, 12, true),
        ElementBalanceCheck("O", 18, 18, true)
    ),
    val isBalanced: Boolean = true,
    val errorMessage: String? = null,
    // Step 1 extended fields (defaulted for 100% backward compatibility with existing UI)
    val chargeCheck: ChargeBalanceCheck? = null,
    val conservationAudit: List<ConservationAuditEntry> = listOf(
        ConservationAuditEntry("C", 6, 6, true),
        ConservationAuditEntry("H", 12, 12, true),
        ConservationAuditEntry("O", 18, 18, true)
    ),
    val hasIonicSpecies: Boolean = false,
    val arrow: String = "→",
    val balancedUnicode: String = "C₆H₁₂O₆ + 6 O₂ → 6 CO₂ + 6 H₂O",
    val balancedLatex: String = "\\ce{C6H12O6 + 6 O2 -> 6 CO2 + 6 H2O}",
    // Step 2 UI fields
    val arrowCondition: String = "",
    val ionicResult: IonicEquationResult? = null,
    val algebraState: ReactionAlgebraUiState = ReactionAlgebraUiState()
)

/**
 * Pure Kotlin balanced-equation result returned by [balanceChemicalEquation]
 * so the ionic engine, algebra engine, and unit tests can share identical logic.
 */
data class BalancedEquationResult(
    val isSuccess: Boolean,
    val arrow: String = "→",
    val reactants: List<BalancedSpecies> = emptyList(),
    val products: List<BalancedSpecies> = emptyList(),
    val elementChecks: List<ElementBalanceCheck> = emptyList(),
    val chargeCheck: ChargeBalanceCheck? = null,
    val conservationAudit: List<ConservationAuditEntry> = emptyList(),
    val hasIonicSpecies: Boolean = false,
    val balancedPlain: String = "",
    val balancedUnicode: String = "",
    val balancedLatex: String = "",
    val errorMessage: String? = null
) {
    val isBalanced: Boolean
        get() = isSuccess &&
            elementChecks.all { it.isBalanced } &&
            (chargeCheck == null || chargeCheck.isBalanced)
}

/**
 * Pure Kotlin entry point for balancing molecular, ionic, and redox chemical equations.
 */
fun balanceChemicalEquation(raw: String): BalancedEquationResult {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) {
        return BalancedEquationResult(
            isSuccess = false,
            errorMessage = "Please enter a chemical equation (e.g., H2 + O2 -> H2O)"
        )
    }

    val split = ChemicalSpeciesParser.splitEquationSides(trimmed)
        ?: return BalancedEquationResult(
            isSuccess = false,
            errorMessage = "Equation must contain one reaction arrow (e.g. '->' or '=') separating reactants and products."
        )

    if (split.reactants.isEmpty() || split.products.isEmpty()) {
        return BalancedEquationResult(
            isSuccess = false,
            arrow = split.arrow,
            errorMessage = "Both sides must have at least one chemical species."
        )
    }

    return try {
        val parsedReactants = split.reactants.map { ChemicalSpeciesParser.parseSpecies(it) }
        val parsedProducts = split.products.map { ChemicalSpeciesParser.parseSpecies(it) }

        val allElements = (parsedReactants.flatMap { it.atomCounts.keys } + parsedProducts.flatMap { it.atomCounts.keys })
            .distinct()
            .sorted()

        val rElements = parsedReactants.flatMap { it.atomCounts.keys }.toSet()
        val pElements = parsedProducts.flatMap { it.atomCounts.keys }.toSet()
        val missingInP = rElements - pElements
        val missingInR = pElements - rElements

        if (missingInP.isNotEmpty() || missingInR.isNotEmpty()) {
            val err = buildString {
                if (missingInP.isNotEmpty()) {
                    append("Elements present in reactants but missing in products: ${missingInP.joinToString(", ")}. ")
                }
                if (missingInR.isNotEmpty()) {
                    append("Elements present in products but missing in reactants: ${missingInR.joinToString(", ")}.")
                }
            }.trim()
            return BalancedEquationResult(
                isSuccess = false,
                arrow = split.arrow,
                reactants = parsedReactants.map { BalancedSpecies(it.coreFormula, 1, it.state, it.charge) },
                products = parsedProducts.map { BalancedSpecies(it.coreFormula, 1, it.state, it.charge) },
                errorMessage = err
            )
        }

        val coeffs = ChemicalMatrixSolver.solveBalancedCoefficients(parsedReactants, parsedProducts)
        if (coeffs == null || coeffs.any { it <= 0 }) {
            return BalancedEquationResult(
                isSuccess = false,
                arrow = split.arrow,
                reactants = parsedReactants.map { BalancedSpecies(it.coreFormula, 1, it.state, it.charge) },
                products = parsedProducts.map { BalancedSpecies(it.coreFormula, 1, it.state, it.charge) },
                errorMessage = "Could not balance equation. Ensure chemical formulas, states, and ionic charges are valid."
            )
        }

        val rCoeffs = coeffs.subList(0, parsedReactants.size)
        val pCoeffs = coeffs.subList(parsedReactants.size, parsedReactants.size + parsedProducts.size)

        val rTerms = parsedReactants.zip(rCoeffs).map { (sp, c) -> sp.toSpeciesTerm(c.toDouble()) }
        val pTerms = parsedProducts.zip(pCoeffs).map { (sp, c) -> sp.toSpeciesTerm(c.toDouble()) }

        val rSpecies = parsedReactants.zip(rCoeffs).map { (sp, c) ->
            BalancedSpecies(sp.coreFormula, c, sp.state, sp.charge)
        }
        val pSpecies = parsedProducts.zip(pCoeffs).map { (sp, c) ->
            BalancedSpecies(sp.coreFormula, c, sp.state, sp.charge)
        }

        val checks = allElements.map { elem ->
            val rCount = parsedReactants.zip(rCoeffs).sumOf { (sp, c) -> (sp.atomCounts[elem] ?: 0) * c }
            val pCount = parsedProducts.zip(pCoeffs).sumOf { (sp, c) -> (sp.atomCounts[elem] ?: 0) * c }
            ElementBalanceCheck(elem, rCount, pCount, rCount == pCount)
        }

        val hasIonic = parsedReactants.any { it.charge != 0 } || parsedProducts.any { it.charge != 0 }
        val chargeCheck = if (hasIonic) {
            val rCharge = parsedReactants.zip(rCoeffs).sumOf { (sp, c) -> sp.charge * c }
            val pCharge = parsedProducts.zip(pCoeffs).sumOf { (sp, c) -> sp.charge * c }
            ChargeBalanceCheck(rCharge, pCharge, rCharge == pCharge)
        } else {
            null
        }

        val audit = buildList {
            checks.forEach { ch ->
                add(ConservationAuditEntry(ch.element, ch.reactantAtoms, ch.productAtoms, ch.isBalanced, isCharge = false))
            }
            if (chargeCheck != null) {
                add(
                    ConservationAuditEntry(
                        label = "Charge",
                        reactantValue = chargeCheck.reactantCharge,
                        productValue = chargeCheck.productCharge,
                        isBalanced = chargeCheck.isBalanced,
                        isCharge = true
                    )
                )
            }
        }

        val plainArrow = if (split.arrow == "⇌") "<=>" else "->"
        val balancedPlain = ChemicalFormatter.formatEquationPlain(rTerms, pTerms, plainArrow)
        val balancedUnicode = ChemicalFormatter.formatEquationUnicode(rTerms, pTerms, split.arrow)
        val balancedLatex = ChemicalFormatter.formatEquationLatex(rTerms, pTerms, plainArrow)

        BalancedEquationResult(
            isSuccess = true,
            arrow = split.arrow,
            reactants = rSpecies,
            products = pSpecies,
            elementChecks = checks,
            chargeCheck = chargeCheck,
            conservationAudit = audit,
            hasIonicSpecies = hasIonic,
            balancedPlain = balancedPlain,
            balancedUnicode = balancedUnicode,
            balancedLatex = balancedLatex,
            errorMessage = null
        )
    } catch (e: Exception) {
        BalancedEquationResult(
            isSuccess = false,
            arrow = split.arrow,
            errorMessage = e.message ?: "Failed to parse formula."
        )
    }
}

class ChemicalEquationBalancerViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(BalancerUiState())
    val uiState: StateFlow<BalancerUiState> = _uiState.asStateFlow()

    val presets = listOf(
        ReactionPreset("Precipitation (AgCl)", "Precipitation", "AgNO3 + CaCl2 -> AgCl + Ca(NO3)2", "Double displacement precipitation"),
        ReactionPreset("Acid-Base Neutralization", "Neutralization", "HCl + NaOH -> NaCl + H2O", "Strong acid-base neutralization"),
        ReactionPreset("Cellular Respiration", "Combustion", "C6H12O6 + O2 -> CO2 + H2O", "Complete aerobic oxidation of glucose"),
        ReactionPreset("Permanganate Redox (Ionic)", "Ionic Redox", "MnO4- + Fe2+ + H+ -> Mn2+ + Fe3+ + H2O", "Balanced by both atoms and net charge (+17 = +17)"),
        ReactionPreset("Combustion of Methane", "Combustion", "CH4 + O2 -> CO2 + H2O", "Clean hydrocarbon combustion"),
        ReactionPreset("Dichromate Redox (Ionic)", "Ionic Redox", "Cr2O7^2- + Fe2+ + H+ -> Cr3+ + Fe3+ + H2O", "Acidic dichromate redox titration"),
        ReactionPreset("Haber-Bosch Process", "Synthesis", "N2 + H2 <=> NH3", "Industrial equilibrium ammonia synthesis"),
        ReactionPreset("Potassium Permanganate Redox", "Redox", "KMnO4 + HCl -> KCl + MnCl2 + Cl2 + H2O", "Strong oxidative reduction in acid"),
        ReactionPreset("Photosynthesis", "Redox", "CO2 + H2O -> C6H12O6 + O2", "Solar carbohydrate generation"),
        ReactionPreset("Thermite Reaction", "Redox", "Fe2O3 + Al -> Al2O3 + Fe", "Exothermic pyrotechnic displacement")
    )

    private var nextStepId = 10

    init {
        balanceEquation(_uiState.value.inputEquation)
    }

    fun onEquationChanged(newEquation: String) {
        _uiState.value = _uiState.value.copy(inputEquation = newEquation)
        balanceEquation(newEquation)
    }

    fun onArrowConditionChanged(condition: String) {
        _uiState.value = _uiState.value.copy(arrowCondition = condition)
    }

    fun selectPreset(preset: ReactionPreset) {
        onEquationChanged(preset.rawEquation)
    }

    fun balanceEquation(raw: String) {
        val result = balanceChemicalEquation(raw)
        if (!result.isSuccess) {
            _uiState.value = _uiState.value.copy(
                balancedEquation = "",
                reactants = result.reactants,
                products = result.products,
                elementChecks = emptyList(),
                isBalanced = false,
                errorMessage = result.errorMessage,
                chargeCheck = null,
                conservationAudit = emptyList(),
                hasIonicSpecies = false,
                arrow = result.arrow,
                balancedUnicode = "",
                balancedLatex = "",
                ionicResult = null
            )
            return
        }

        val ionicResult = IonicEquationEngine.generateFromBalanced(result)

        _uiState.value = _uiState.value.copy(
            balancedEquation = result.balancedPlain,
            reactants = result.reactants,
            products = result.products,
            elementChecks = result.elementChecks,
            isBalanced = result.isBalanced,
            errorMessage = null,
            chargeCheck = result.chargeCheck,
            conservationAudit = result.conservationAudit,
            hasIonicSpecies = result.hasIonicSpecies,
            arrow = result.arrow,
            balancedUnicode = result.balancedUnicode,
            balancedLatex = result.balancedLatex,
            ionicResult = ionicResult
        )
    }

    // -----------------------------------------------------------------------
    // Reaction Algebra / Hess's Law Actions
    // -----------------------------------------------------------------------

    fun selectAlgebraPreset(preset: AlgebraPreset) {
        val freshSteps = preset.steps.mapIndexed { idx, s -> s.copy(id = "step_${idx + 1}") }
        recomputeAlgebra(
            steps = freshSteps,
            normalize = _uiState.value.algebraState.normalizeToIntegers,
            activePresetName = preset.name
        )
    }

    fun addAlgebraStep() {
        val current = _uiState.value.algebraState.steps
        if (current.size >= 6) return
        val newStep = AlgebraReactionStep(
            id = "step_${nextStepId++}",
            equationText = "",
            multiplier = 1.0,
            isReversed = false
        )
        recomputeAlgebra(
            steps = current + newStep,
            normalize = _uiState.value.algebraState.normalizeToIntegers,
            activePresetName = null
        )
    }

    fun removeAlgebraStep(stepId: String) {
        val current = _uiState.value.algebraState.steps
        if (current.size <= 2) return
        recomputeAlgebra(
            steps = current.filterNot { it.id == stepId },
            normalize = _uiState.value.algebraState.normalizeToIntegers,
            activePresetName = null
        )
    }

    fun updateAlgebraStepEquation(stepId: String, newEquation: String) {
        val updated = _uiState.value.algebraState.steps.map {
            if (it.id == stepId) it.copy(equationText = newEquation) else it
        }
        recomputeAlgebra(updated, _uiState.value.algebraState.normalizeToIntegers, activePresetName = null)
    }

    fun updateAlgebraStepMultiplier(stepId: String, multiplier: Double) {
        if (!multiplier.isFinite() || multiplier <= 0.0) return
        val updated = _uiState.value.algebraState.steps.map {
            if (it.id == stepId) it.copy(multiplier = multiplier) else it
        }
        recomputeAlgebra(updated, _uiState.value.algebraState.normalizeToIntegers, activePresetName = null)
    }

    fun toggleAlgebraStepReverse(stepId: String) {
        val updated = _uiState.value.algebraState.steps.map {
            if (it.id == stepId) it.copy(isReversed = !it.isReversed) else it
        }
        recomputeAlgebra(updated, _uiState.value.algebraState.normalizeToIntegers, activePresetName = null)
    }

    fun updateAlgebraStepDeltaH(stepId: String, rawText: String) {
        val parsed = rawText.trim().replace("−", "-").toDoubleOrNull()
        val updated = _uiState.value.algebraState.steps.map {
            if (it.id == stepId) it.copy(deltaHKj = if (rawText.isBlank()) null else parsed) else it
        }
        recomputeAlgebra(updated, _uiState.value.algebraState.normalizeToIntegers, activePresetName = null)
    }

    fun updateAlgebraStepEquilibriumK(stepId: String, rawText: String) {
        val parsed = rawText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
        val updated = _uiState.value.algebraState.steps.map {
            if (it.id == stepId) it.copy(equilibriumK = if (rawText.isBlank()) null else parsed) else it
        }
        recomputeAlgebra(updated, _uiState.value.algebraState.normalizeToIntegers, activePresetName = null)
    }

    fun toggleNormalizeToIntegers(enabled: Boolean) {
        recomputeAlgebra(
            steps = _uiState.value.algebraState.steps,
            normalize = enabled,
            activePresetName = _uiState.value.algebraState.activePresetName
        )
    }

    private fun recomputeAlgebra(
        steps: List<AlgebraReactionStep>,
        normalize: Boolean,
        activePresetName: String?
    ) {
        val combined = ReactionAlgebraEngine.combine(steps, normalizeToIntegers = normalize)
        _uiState.value = _uiState.value.copy(
            algebraState = ReactionAlgebraUiState(
                steps = steps,
                normalizeToIntegers = normalize,
                result = combined,
                activePresetName = activePresetName
            )
        )
    }
}
